package it.mauronofrio.modwatch.link

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.SystemClock
import android.util.Log
import it.mauronofrio.modwatch.call.CallMonitor
import it.mauronofrio.modwatch.music.MusicMonitor
import it.mauronofrio.modwatch.notify.NotifListener
import it.mauronofrio.modwatch.phone.FindPhone
import it.mauronofrio.modwatch.weather.WeatherService
import it.mauronofrio.modwatch.core.Flow
import it.mauronofrio.modwatch.core.Protocol
import it.mauronofrio.modwatch.core.RxParser
import it.mauronofrio.modwatch.core.TxQueue
import it.mauronofrio.modwatch.core.WatchMessage
import it.mauronofrio.modwatch.core.chunks
import it.mauronofrio.modwatch.core.command
import it.mauronofrio.modwatch.core.parseLine
import it.mauronofrio.modwatch.core.requestStatus
import it.mauronofrio.modwatch.core.setTime
import it.mauronofrio.modwatch.core.query
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.UUID

/**
 * Il collegamento con un orologio: apre la porta seriale Bluetooth, invia un pacchetto alla volta
 * rispettando XON/XOFF, ricompone le righe ricevute e si ricollega da solo finché è attivo.
 * Tutto il lavoro avviene su un solo thread, quindi niente blocchi.
 */
@SuppressLint("MissingPermission")   // il servizio parte solo con BLUETOOTH_CONNECT concesso
class WatchLink(private val context: Context, private val address: String) {
    private val thread = HandlerThread("WatchLink").apply { start() }
    private val h = Handler(thread.looper)
    private val rxParser = RxParser()
    private val queue = TxQueue()

    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var packetSize = 20
    private var ready = false
    private var writing = false
    private var active = false

    fun start() = h.post {
        active = true
        connect()
    }

    fun close() = h.post {
        active = false
        h.removeCallbacksAndMessages(null)
        gatt?.disconnect()
        gatt?.close()
        gatt = null
        reset()
        WatchHub.update(address) { it.copy(connection = Connection.DISCONNECTED) }
        thread.quitSafely()
    }

    /** Un comando per l'orologio. Durante un'installazione si scarta: ModWatch è fermo. */
    fun send(js: String) {
        if (!installing) sendNow(js)
    }

    private fun sendNow(js: String) = h.post {
        queue.add(chunks(command(js), packetSize))
        pump()
    }

    // --- Domande con risposta e installazione (vedi Installer) ---
    @Volatile var installing = false
    private val waiting = ConcurrentHashMap<Int, CompletableDeferred<String?>>()
    private val nextId = AtomicInteger(1)

    /** Comando dell'installazione: passa anche quando gli altri sono fermi. */
    internal fun sendInstall(js: String) = sendNow(js)

    /** Chiede all'orologio il valore di un'espressione e ne aspetta la risposta (testo JSON). */
    suspend fun ask(expr: String, timeoutMs: Long = 15_000): String? {
        val id = nextId.getAndIncrement()
        val d = CompletableDeferred<String?>()
        waiting[id] = d
        Log.d(TAG, "Domanda $id: ${expr.take(60)}")
        sendNow(query(id, expr))
        try {
            return withTimeout(timeoutMs) { d.await() }
        } finally {
            waiting.remove(id)
        }
    }

    private fun connect() {
        if (!active || gatt != null) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) return retry()
        WatchHub.update(address) { it.copy(connection = Connection.CONNECTING) }
        gatt = adapter.getRemoteDevice(address)
            .connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE, 0, h)
    }

    /** Nuovo tentativo tra 2 s, finché il servizio è attivo. */
    private val retryConnect = Runnable { connect() }

    private fun retry() {
        if (active) h.postDelayed(retryConnect, 2000)
    }

    /** Prova subito, senza aspettare il prossimo tentativo (tocco sulla scheda dell'orologio). */
    fun connectNow() = h.post {
        h.removeCallbacks(retryConnect)
        connect()
    }

    private fun reset() {
        // Le domande in attesa non avranno risposta: chi aspetta lo sa subito
        waiting.values.forEach { it.completeExceptionally(IllegalStateException("Orologio scollegato")) }
        waiting.clear()
        ready = false
        writing = false
        rx = null
        packetSize = 20
        queue.clear()
        rxParser.reset()
    }

    private fun pump() {
        val g = gatt ?: return
        val c = rx ?: return
        if (!ready || writing) return
        val packet = queue.next(SystemClock.elapsedRealtime()) ?: return
        writing = true
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, packet, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothGatt.GATT_SUCCESS
        } else {
            @Suppress("DEPRECATION")
            c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            @Suppress("DEPRECATION")
            c.value = packet
            @Suppress("DEPRECATION")
            g.writeCharacteristic(c)
        }
        if (!ok) {
            Log.w(TAG, "Scrittura rifiutata, chiudo il collegamento")
            g.disconnect()
        }
    }

    private fun received(bytes: ByteArray) {
        val r = rxParser.feed(bytes)
        when (r.flow) {
            Flow.PAUSE -> {
                queue.pause(SystemClock.elapsedRealtime())
                // Se l'XON si perde la coda si sblocca da sola: si riprova allo scadere del limite
                h.postDelayed({ pump() }, TxQueue.PAUSE_LIMIT_MS + 50)
            }
            Flow.RESUME -> { queue.resume(); pump() }
            null -> {}
        }
        if (installing) r.lines.forEach { Log.d(TAG, "RX $it") }
        if (installing && r.flow != null) Log.d(TAG, "Flusso ${r.flow}")
        for (line in r.lines) when (val m = parseLine(line)) {
            is WatchMessage.Status -> WatchHub.update(address) { it.copy(battery = m.battery, charging = m.charging) }
            // ModWatch, collegandosi, manda la sua versione senza quella dell'app: non deve cancellare quella nota
            is WatchMessage.Version -> WatchHub.update(address) { it.copy(firmware = m.firmware, modwatch = m.modwatch ?: it.modwatch, versionKnown = true) }
            is WatchMessage.Reply -> waiting.remove(m.id)?.complete(m.value)
            is WatchMessage.Call -> if (m.action == "REJECT") CallMonitor.reject(context)
            is WatchMessage.NotifyAction -> NotifListener.instance?.act(address, m.id, m.action, m.msg)
            is WatchMessage.FindPhone -> FindPhone.set(context, m.on)
            is WatchMessage.Music -> MusicMonitor.command(context, m.command)
            is WatchMessage.WeatherRequest -> WeatherService.sendTo(context, address)
            else -> {}
        }
    }

    private fun onReady() {
        ready = true
        WatchHub.update(address) { it.copy(connection = Connection.CONNECTED) }
        val now = System.currentTimeMillis()
        queue.add(chunks(command(setTime(now, TimeZone.getDefault().getOffset(now) / 3_600_000.0)), packetSize))
        queue.add(chunks(command(requestStatus()), packetSize))
        WatchHub.update(address) { it.copy(timeSynced = now) }
        pump()
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                g.discoverServices()
                return
            }
            Log.i(TAG, "Scollegato (stato $newState, codice $status)")
            g.close()
            if (gatt == g) gatt = null
            reset()
            WatchHub.update(address) { it.copy(connection = Connection.DISCONNECTED) }
            retry()
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val service = g.getService(UUID.fromString(Protocol.SERVICE))
            val tx = service?.getCharacteristic(UUID.fromString(Protocol.TX))
            rx = service?.getCharacteristic(UUID.fromString(Protocol.RX))
            if (tx == null || rx == null) {
                Log.w(TAG, "Porta seriale non trovata: riprovo")
                g.disconnect()
                return
            }
            g.setCharacteristicNotification(tx, true)
            val cccd = tx.getDescriptor(UUID.fromString(Protocol.CCCD))
            if (Build.VERSION.SDK_INT >= 33) {
                g.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
            } else {
                @Suppress("DEPRECATION")
                cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                @Suppress("DEPRECATION")
                g.writeDescriptor(cccd)
            }
        }

        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                Log.w(TAG, "Notifiche non attivate (codice $status): riprovo")
                g.disconnect()
                return
            }
            if (!g.requestMtu(Protocol.MTU)) onReady()
        }

        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) packetSize = mtu - 3
            onReady()
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            writing = false
            pump()
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) =
            received(value)

        @Suppress("OVERRIDE_DEPRECATION")   // serve solo fino ad Android 12
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION")
            if (Build.VERSION.SDK_INT < 33) received(c.value)
        }
    }

    private companion object { const val TAG = "WatchLink" }
}
