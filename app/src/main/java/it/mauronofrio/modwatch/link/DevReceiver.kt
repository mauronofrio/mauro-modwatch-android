package it.mauronofrio.modwatch.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.mauronofrio.modwatch.AppSettings

/**
 * Per lo sviluppo: mette in pausa il collegamento con gli orologi, così il PC può installare
 * ModWatch, e poi lo riprende. Solo da adb: il ricevitore chiede il permesso DUMP, che le app non hanno.
 *   adb shell am broadcast -a it.mauronofrio.modwatch.PAUSE  -p it.mauronofrio.modwatch
 *   adb shell am broadcast -a it.mauronofrio.modwatch.RESUME -p it.mauronofrio.modwatch
 */
class DevReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PAUSE -> AppSettings.setPaused(ctx, true)
            ACTION_RESUME -> AppSettings.setPaused(ctx, false)
            else -> return
        }
        WatchService.refresh(ctx)
    }

    companion object {
        const val ACTION_PAUSE = "it.mauronofrio.modwatch.PAUSE"
        const val ACTION_RESUME = "it.mauronofrio.modwatch.RESUME"
    }
}
