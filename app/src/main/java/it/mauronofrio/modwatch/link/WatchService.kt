package it.mauronofrio.modwatch.link

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import it.mauronofrio.modwatch.MainActivity
import it.mauronofrio.modwatch.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Servizio in primo piano che tiene il collegamento con l'orologio, con una notifica fissa.
 * Si avvia con l'indirizzo dell'orologio: startForegroundService(WatchService.intent(ctx, address)).
 */
class WatchService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var address: String? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        // Importanza minima: niente icona in alto né suono. L'utente può spegnerla del tutto
        // (dall'app: "Nascondi la notifica fissa") e il collegamento continua a funzionare.
        nm.deleteNotificationChannel("link")      // canale della prima versione, più invadente
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL, getString(R.string.channel_link), NotificationManager.IMPORTANCE_MIN)
        )
        startForeground(ID, notification(getString(R.string.link_waiting)), ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        scope.launch {
            WatchHub.state.map { it.connection == Connection.CONNECTED }.distinctUntilChanged().collect { on ->
                nm.notify(ID, notification(getString(if (on) R.string.link_connected else R.string.link_waiting)))
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val a = intent?.getStringExtra(EXTRA_ADDRESS) ?: address
        if (a == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (a != address || WatchHub.link == null) {
            WatchHub.link?.close()
            address = a
            WatchHub.link = WatchLink(applicationContext, a).also { it.start() }
        }
        return START_REDELIVER_INTENT
    }

    override fun onDestroy() {
        WatchHub.link?.close()
        WatchHub.link = null
        scope.cancel()
        super.onDestroy()
    }

    private fun notification(text: String): Notification {
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_watch)
            .setContentTitle(getString(R.string.app_name))
            .setContentText(text)
            .setContentIntent(open)
            .setOngoing(true)
            .build()
    }

    companion object {
        const val CHANNEL = "collegamento"
        private const val ID = 1
        private const val EXTRA_ADDRESS = "address"

        fun intent(ctx: Context, address: String): Intent =
            Intent(ctx, WatchService::class.java).putExtra(EXTRA_ADDRESS, address)

        fun stop(ctx: Context) = ctx.stopService(Intent(ctx, WatchService::class.java))
    }
}
