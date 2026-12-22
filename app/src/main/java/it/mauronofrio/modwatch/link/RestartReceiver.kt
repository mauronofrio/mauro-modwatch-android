package it.mauronofrio.modwatch.link

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import it.mauronofrio.modwatch.AppSettings

/**
 * Riaccende il collegamento dopo un aggiornamento dell'app (Android la chiude per installarla)
 * e dopo il riavvio del telefono, senza dover riaprire l'app.
 */
class RestartReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) AppSettings.setPaused(ctx, false)
        if (intent.action == Intent.ACTION_MY_PACKAGE_REPLACED || intent.action == Intent.ACTION_BOOT_COMPLETED) {
            runCatching { WatchService.refresh(ctx) }
        }
    }
}
