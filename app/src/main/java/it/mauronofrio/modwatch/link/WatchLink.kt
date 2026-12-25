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
import it.mauronofrio.modwatch.health.HealthSync
import it.mauronofrio.modwatch.music.MusicMonitor
import it.mauronofrio.modwatch.notify.NotifListener
import it.mauronofrio.modwatch.phone.FindPhone
import it.mauronofrio.modwatch.weather.WeatherService
import it.mauronofrio.modwatch.core.Flow
import it.mauronofrio.modwatch.core.Protocol
import it.mauronofrio.modwatch.core.RxParser
import it.mauronofrio.modwatch.core.TxQueue
import it.mauronofrio.modwatch.core.FAST_LINK
import it.mauronofrio.modwatch.core.LINK_SPEED
import it.mauronofrio.modwatch.core.isFastLink
import it.mauronofrio.modwatch.core.WatchMessage
import it.mauronofrio.modwatch.core.command
import it.mauronofrio.modwatch.core.parseLine
import it.mauronofrio.modwatch.core.requestStatus
import it.mauronofrio.modwatch.core.setTime
import it.mauronofrio.modwatch.core.watchZone
import it.mauronofrio.modwatch.core.query
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import android.bluetooth.BluetoothStatusCodes
import android.os.Looper
import java.time.Instant
import java.time.ZoneId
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
    private val main = Handler(Looper.getMainLooper())
    private var failures = 0                 // tentativi falliti di fila: l'attesa tra uno e l'altro cresce
    private val rxParser = RxParser()
    private val queue = TxQueue()

    private var gatt: BluetoothGatt? = null
    private var rx: BluetoothGattCharacteristic? = null
    private var packetSize = 20
    private var ready = false
    private var writing = false
    private var active = false
    private val health = HealthSync(context, address, this, h)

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
        WatchHub.updateIfKnown(address) { it.copy(connection = Connection.DISCONNECTED) }
        thread.quitSafely()
    }

    /** Un comando per l'orologio. Durante un'installazione si scarta: ModWatch è fermo. */
    fun send(js: String) {
        if (!installing) sendNow(js)
    }

    private fun sendNow(js: String): Boolean = h.post {
        queue.add(command(js))
        pump()
    }

    // --- Domande con risposta e installazione (vedi Installer) ---
    @Volatile var installing = false
    private val waiting = ConcurrentHashMap<Int, CompletableDeferred<String?>>()
    private val nextId = AtomicInteger(1)

    /** Comando dell'installazione: passa anche quando gli altri sono fermi. */
    internal fun sendInstall(js: String): Boolean {
        fast()
        return sendNow(js)
    }

    @Volatile private var fastAt = 0L

    /**
     * Da chiamare prima di trasferire dei file: ModWatch tiene il Bluetooth lento per consumare meno, e qui gli si
     * chiede di accelerare. L'orologio torna lento da solo dopo due minuti, quindi nei lavori lunghi si ripete.
     */
    internal fun fast() {
        val now = SystemClock.elapsedRealtime()
        if (fastAt != 0L && now - fastAt < 60_000) return
        fastAt = now
        sendNow(FAST_LINK)
        // Anche dal lato del telefono: per mezzo minuto dopo un cambio l'orologio non può chiederne un altro
        h.post { gatt?.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH) }
    }

    /**
     * Chiede all'orologio il valore di un'espressione e ne aspetta la risposta (testo JSON).
     * null se non risponde in tempo o se il collegamento è chiuso; un'eccezione se cade mentre aspetta.
     */
    suspend fun ask(expr: String, timeoutMs: Long = 15_000): String? {
        val id = nextId.getAndIncrement()
        val d = CompletableDeferred<String?>()
        waiting[id] = d
        Log.d(TAG, "Domanda $id: ${expr.take(60)}")
        try {
            if (!sendNow(query(id, expr))) return null
            return withTimeoutOrNull(timeoutMs) { d.await() }
        } finally {
            waiting.remove(id)
        }
    }

    /**
     * Come [fast], ma aspetta che la velocità sia davvero alta. Serve prima di un'installazione: azzerando
     * l'orologio i suoi nuovi tentativi andrebbero persi e resterebbe lento fino alla fine (minuti).
     */
    internal suspend fun waitFast() {
        fast()
        repeat(15) {
            if (isFastLink(ask(LINK_SPEED))) return
            delay(3000)
        }
    }

    private fun connect() {
        if (!active || gatt != null) return
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter
        if (adapter == null || !adapter.isEnabled) return retry()
        WatchHub.update(address) { it.copy(connection = Connection.CONNECTING) }
        gatt = adapter.getRemoteDevice(address)
            .connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE, 0, h)
        // Se Android non risponde più (scoperta dei servizi o MTU persi), si chiude e si riprova
        h.postDelayed(setupTimeout, 45_000)
    }

    private val setupTimeout = Runnable {
        val g = gatt ?: return@Runnable
        if (ready) return@Runnable
        Log.w(TAG, "Collegamento bloccato a metà: riprovo")
        g.disconnect(); g.close()
        gatt = null
        reset()
        WatchHub.update(address) { it.copy(connection = Connection.DISCONNECTED) }
        retry()
    }

    /**
     * Nuovo tentativo, finché il servizio è attivo: 2 s dopo il primo errore, poi sempre più distanziati fino
     * a un minuto (un orologio lontano non deve consumare la batteria). Quando torna a portata lo dice
     * comunque il sistema (PresenceService), che riprova subito.
     */
    private val retryConnect = Runnable { connect() }

    private fun retry() {
        if (!active) return
        h.removeCallbacks(retryConnect)
        h.postDelayed(retryConnect, minOf(60_000L, 2_000L shl minOf(failures, 5)))
        failures++
    }

    /** Prova subito, senza aspettare il prossimo tentativo (tocco sulla scheda, orologio di nuovo a portata). */
    fun connectNow() = h.post {
        h.removeCallbacks(retryConnect)
        failures = 0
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
        h.removeCallbacks(setupTimeout)
        h.removeCallbacks(zoneCheck)
        health.stop()
        queue.interrupt()             // i comandi non ancora inviati restano per il prossimo collegamento
        rxParser.reset()
        fastAt = 0
    }

    private fun pump() {
        val g = gatt ?: return
        val c = rx ?: return
        if (!ready || writing) return
        val packet = queue.next(SystemClock.elapsedRealtime(), packetSize) ?: return
        writing = true
        val ok = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, packet, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == BluetoothStatusCodes.SUCCESS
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
            is WatchMessage.Status -> {
                WatchHub.update(address) { it.copy(battery = m.battery, charging = m.charging) }
                health.onStatus()
            }
            // ModWatch, collegandosi, manda la sua versione senza quella dell'app: non deve cancellare quella nota
            is WatchMessage.Version -> WatchHub.update(address) { it.copy(firmware = m.firmware, modwatch = m.modwatch ?: it.modwatch, versionKnown = true) }
            is WatchMessage.Reply -> waiting.remove(m.id)?.complete(m.value)
            // Le richieste dell'orologio toccano notifiche, chiamate e musica, che il telefono aggiorna sul thread
            // principale: si eseguono lì, una alla volta
            is WatchMessage.Call -> if (m.action == "REJECT") main.post { CallMonitor.reject(context) }
            is WatchMessage.NotifyAction -> main.post { NotifListener.instance?.act(address, m.id, m.action) }
            is WatchMessage.FindPhone -> main.post { FindPhone.set(context, m.on) }
            is WatchMessage.Music -> MusicMonitor.command(context, m.command)
            is WatchMessage.WeatherRequest -> main.post { WeatherService.sendTo(context, address) }
            is WatchMessage.HealthDay -> health.onDay(m)
            is WatchMessage.HealthEnd -> health.onEnd(m)
            else -> {}
        }
    }

    private fun onReady() {
        if (ready) return                 // l'MTU può arrivare due volte
        ready = true
        failures = 0
        h.removeCallbacks(setupTimeout)
        WatchHub.update(address) { it.copy(connection = Connection.CONNECTED) }
        sendTime()
        queue.add(command(requestStatus()))
        MusicMonitor.command(context, "info")          // mentre era scollegato il lettore può essere stato chiuso
        pump()
        h.postDelayed(zoneCheck, ZONE_CHECK_MS)
        health.start()
    }

    private var sentZone = ""

    private fun sendTime() {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        sentZone = watchZone(zone, Instant.ofEpochMilli(now))
        queue.add(command(setTime(now, zone)))
        WatchHub.update(address) { it.copy(timeSynced = now) }
    }

    /** Ora o fuso del telefono cambiati (viaggio, impostazioni): l'orologio collegato lo sa subito. */
    fun timeChanged() = h.post {
        if (!ready || installing) return@post       // al collegamento, e dopo un'installazione, l'ora si manda comunque
        sendTime()
        pump()
    }

    // Dove l'ora legale non segue una regola annuale l'orologio non può cambiare da solo: glielo si dice
    private val zoneCheck = object : Runnable {
        override fun run() {
            h.postDelayed(this, ZONE_CHECK_MS)
            if (watchZone(ZoneId.systemDefault(), Instant.now()) != sentZone) timeChanged()
        }
    }

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                if (!g.discoverServices()) g.disconnect()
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
            if (status != BluetoothGatt.GATT_SUCCESS) { g.disconnect(); return }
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
            // Un pacchetto rifiutato lascerebbe un comando a metà: meglio ricollegarsi
            if (status != BluetoothGatt.GATT_SUCCESS) { Log.w(TAG, "Pacchetto non scritto (codice $status)"); g.disconnect(); return }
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

    private companion object {
        const val TAG = "WatchLink"
        const val ZONE_CHECK_MS = 20 * 60_000L
    }
}
