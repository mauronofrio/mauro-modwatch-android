package it.mauronofrio.modwatch.link

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.util.Log
import android.content.IntentFilter
import android.content.BroadcastReceiver
import android.bluetooth.BluetoothAdapter
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import it.mauronofrio.modwatch.AppSettings
import it.mauronofrio.modwatch.MainActivity
import it.mauronofrio.modwatch.R
import it.mauronofrio.modwatch.WatchStore
import it.mauronofrio.modwatch.call.CallMonitor
import it.mauronofrio.modwatch.weather.WeatherService
import it.mauronofrio.modwatch.core.LowBattery
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Servizio in primo piano che tiene un collegamento per ogni orologio attivo.
 * Si avvia, si aggiorna e si ferma con refresh(): legge l'elenco degli orologi.
 */
class WatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val lowBattery = mutableMapOf<String, LowBattery>()
    private lateinit var nm: NotificationManager

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
        // Importanza minima: niente suono. L'utente può spegnerla dalle Impostazioni dell'app
        // (che aprono quelle di Android) e il collegamento continua a funzionare.
        nm.deleteNotificationChannel("link")      // canale della prima versione, più invadente
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.channel_link), NotificationManager.IMPORTANCE_MIN))
        nm.createNotificationChannel(NotificationChannel(CHANNEL_BATTERY, getString(R.string.channel_battery), NotificationManager.IMPORTANCE_DEFAULT))
        // Senza il permesso Bluetooth (revocato) Android rifiuta il servizio: ci si ferma invece di andare in errore
        try {
            startForeground(ID, fixed(0), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        } catch (e: Exception) {
            Log.w("WatchService", "Servizio non avviato", e)
            stopSelf()
            return
        }
        // Bluetooth riacceso: si riprova subito, senza aspettare il prossimo tentativo
        registerReceiver(btOn, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED), RECEIVER_NOT_EXPORTED)
        registerReceiver(timeChanged, IntentFilter(Intent.ACTION_TIMEZONE_CHANGED).apply { addAction(Intent.ACTION_TIME_CHANGED) }, RECEIVER_NOT_EXPORTED)
        scope.launch {
            WatchHub.states.map { m -> m.values.count { it.connection == Connection.CONNECTED } }.distinctUntilChanged()
                .collect { nm.notify(ID, fixed(it)) }
        }
        scope.launch { WatchHub.states.collect { checkBatteries(it) } }
        CallMonitor.start(this)
        WeatherService.start(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val wanted = if (AppSettings.paused(this)) emptySet()
            else WatchStore.all(this).filter { it.enabled }.map { it.address }.toSet()
        for (a in WatchHub.links.keys - wanted) {
            WatchHub.links.remove(a)?.close()
            lowBattery.remove(a)
        }
        for (a in wanted - WatchHub.links.keys) WatchHub.links[a] = WatchLink(applicationContext, a).also { it.start() }
        if (wanted.isEmpty()) stopSelf()
        CallMonitor.start(this)          // se il permesso è appena stato concesso
        return START_STICKY
    }

    private val btOn = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            if (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, 0) == BluetoothAdapter.STATE_ON) WatchHub.links.values.forEach { it.connectNow() }
        }
    }

    private val timeChanged = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) = WatchHub.links.values.forEach { it.timeChanged() }
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(btOn) }
        runCatching { unregisterReceiver(timeChanged) }
        WatchHub.links.values.forEach { it.close() }
        WatchHub.links.clear()
        CallMonitor.stop()
        WeatherService.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun checkBatteries(states: Map<String, WatchState>) {
        if (!AppSettings.lowBattery(this)) return
        val threshold = AppSettings.threshold(this)
        for ((address, s) in states) {
            val level = s.battery ?: continue
            if (!lowBattery.getOrPut(address) { LowBattery() }.update(level, s.charging, threshold)) continue
            val name = WatchStore.get(this, address)?.name ?: getString(R.string.app_name)
            nm.notify(BATTERY_ID + Math.floorMod(address.hashCode(), 1000), Notification.Builder(this, CHANNEL_BATTERY)
                .setSmallIcon(R.drawable.ic_stat_watch)
                .setContentTitle(getString(R.string.battery_low_title, name, level))
                .setContentText(getString(R.string.battery_low_text))
                .setContentIntent(openApp())
                .setAutoCancel(true)
                .build())
        }
    }

    private fun openApp() = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)

    private fun fixed(connected: Int): Notification =
        Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_watch)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(
                when (connected) {
                    0 -> getString(R.string.link_waiting)
                    1 -> getString(R.string.link_connected)
                    else -> getString(R.string.link_connected_many, connected)
                }
            )
            .setContentIntent(openApp())
            .setOngoing(true)
            .build()

    companion object {
        const val CHANNEL = "collegamento"
        private const val CHANNEL_BATTERY = "batteria"
        private const val ID = 1
        private const val BATTERY_ID = 2000

        /** Allinea il servizio all'elenco degli orologi: lo avvia, aggiorna i collegamenti o lo ferma. */
        fun refresh(ctx: Context) {
            val allowed = ctx.checkSelfPermission(android.Manifest.permission.BLUETOOTH_CONNECT) == android.content.pm.PackageManager.PERMISSION_GRANTED
            if (allowed && !AppSettings.paused(ctx) && WatchStore.all(ctx).any { it.enabled }) ctx.startForegroundService(Intent(ctx, WatchService::class.java))
            else ctx.stopService(Intent(ctx, WatchService::class.java))
        }
    }
}
