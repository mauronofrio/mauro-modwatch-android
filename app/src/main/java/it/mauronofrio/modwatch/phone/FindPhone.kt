package it.mauronofrio.modwatch.phone

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.Ringtone
import android.media.RingtoneManager
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.VibratorManager
import it.mauronofrio.modwatch.R

/**
 * "Trova il telefono" dall'orologio: suona come una sveglia (quindi anche in silenzioso) e vibra,
 * finché non lo si ferma dalla notifica o dall'orologio, al massimo [LIMIT_MS] (l'orologio può scollegarsi prima
 * di dire basta).
 */
object FindPhone {
    private const val CHANNEL = "trova"
    private const val ID = 3000
    private const val LIMIT_MS = 2 * 60_000L
    private var ringtone: Ringtone? = null
    private val main = Handler(Looper.getMainLooper())

    @Synchronized
    fun set(ctx: Context, on: Boolean) = if (on) start(ctx.applicationContext) else stop(ctx.applicationContext)

    private fun start(ctx: Context) {
        main.removeCallbacksAndMessages(null)
        main.postDelayed({ set(ctx, false) }, LIMIT_MS)
        if (ringtone?.isPlaying == true) return
        val uri = RingtoneManager.getActualDefaultRingtoneUri(ctx, RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        ringtone = RingtoneManager.getRingtone(ctx, uri)?.apply {
            audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
            isLooping = true
            play()
        }
        ctx.getSystemService(VibratorManager::class.java).defaultVibrator
            .vibrate(VibrationEffect.createWaveform(longArrayOf(0, 600, 400), 0))
        val nm = ctx.getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.channel_find), NotificationManager.IMPORTANCE_HIGH))
        val stop = PendingIntent.getBroadcast(ctx, 0, Intent(ctx, StopReceiver::class.java), PendingIntent.FLAG_IMMUTABLE)
        nm.notify(ID, Notification.Builder(ctx, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_watch)
            .setContentTitle(ctx.getString(R.string.find_title))
            .setContentText(ctx.getString(R.string.find_text))
            .setOngoing(true)
            .setContentIntent(stop)
            .addAction(Notification.Action.Builder(null, ctx.getString(R.string.find_stop), stop).build())
            .build())
    }

    private fun stop(ctx: Context) {
        main.removeCallbacksAndMessages(null)
        ringtone?.stop()
        ringtone = null
        ctx.getSystemService(VibratorManager::class.java).defaultVibrator.cancel()
        ctx.getSystemService(NotificationManager::class.java).cancel(ID)
    }

    /** "Trovato" nella notifica. */
    class StopReceiver : BroadcastReceiver() {
        override fun onReceive(ctx: Context, intent: Intent) { set(ctx, false) }
    }
}
