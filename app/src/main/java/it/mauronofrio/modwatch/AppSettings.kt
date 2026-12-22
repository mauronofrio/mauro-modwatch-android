package it.mauronofrio.modwatch

import android.content.Context

/** Impostazioni dell'app (non dell'orologio). */
object AppSettings {
    val THRESHOLDS = listOf(10, 15, 20)
    private fun prefs(ctx: Context) = ctx.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun lowBattery(ctx: Context) = prefs(ctx).getBoolean("lowBattery", true)
    fun setLowBattery(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("lowBattery", on).apply()
    fun threshold(ctx: Context) = prefs(ctx).getInt("threshold", 15)
    fun setThreshold(ctx: Context, t: Int) = prefs(ctx).edit().putInt("threshold", t).apply()

    /** Collegamento in pausa per lo sviluppo (DevReceiver): si azzera al riavvio del telefono. */
    fun paused(ctx: Context) = prefs(ctx).getBoolean("paused", false)
    fun setPaused(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("paused", on).apply()

    /** App che hanno mandato notifiche: in cima all'elenco della schermata Notifiche. */
    fun seenApps(ctx: Context): Set<String> = prefs(ctx).getStringSet("seen", emptySet())!!
    fun markSeen(ctx: Context, pkg: String) {
        val seen = seenApps(ctx)
        if (pkg !in seen) prefs(ctx).edit().putStringSet("seen", seen + pkg).apply()
    }
}
