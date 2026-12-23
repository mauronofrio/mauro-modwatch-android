package it.mauronofrio.modwatch.link

import it.mauronofrio.modwatch.tr
import it.mauronofrio.modwatch.R
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.mauronofrio.modwatch.AppSettings

/**
 * Per lo sviluppo: mette in pausa il collegamento con gli orologi, così il PC può installare
 * ModWatch, e poi lo riprende. Solo da adb: il ricevitore chiede il permesso DUMP, che le app non hanno.
 *   adb shell am broadcast -a it.mauronofrio.modwatch.PAUSE  -p it.mauronofrio.modwatch
 *   adb shell am broadcast -a it.mauronofrio.modwatch.RESUME -p it.mauronofrio.modwatch
 * e manda agli orologi collegati una notifica di prova (per esempio con le emoji):
 *   adb shell am broadcast -a it.mauronofrio.modwatch.TEST_NOTIFY -p it.mauronofrio.modwatch --es title "..." --es body "..."
 */
class DevReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        when (intent.action) {
            ACTION_PAUSE -> AppSettings.setPaused(ctx, true)
            ACTION_RESUME -> AppSettings.setPaused(ctx, false)
            ACTION_TEST_NOTIFY -> {
                val cmds = EmojiText.commands(linkedMapOf("t" to "notify", "id" to 999_999, "src" to "Mauro ModWatch",
                    "title" to (intent.getStringExtra("title") ?: tr(R.string.test_title)), "body" to (intent.getStringExtra("body") ?: "")))
                cmds.forEach { WatchHub.send(it) }
                return
            }
            else -> return
        }
        WatchService.refresh(ctx)
    }

    companion object {
        const val ACTION_PAUSE = "it.mauronofrio.modwatch.PAUSE"
        const val ACTION_RESUME = "it.mauronofrio.modwatch.RESUME"
        const val ACTION_TEST_NOTIFY = "it.mauronofrio.modwatch.TEST_NOTIFY"
    }
}
