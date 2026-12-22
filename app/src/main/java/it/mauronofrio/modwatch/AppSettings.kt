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

    // Notifiche: di serie tutte le app sono accese, si spengono una per una
    fun notifications(ctx: Context) = prefs(ctx).getBoolean("notifications", true)
    fun setNotifications(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("notifications", on).apply()
    fun mutedApps(ctx: Context): Set<String> = prefs(ctx).getStringSet("muted", emptySet())!!
    fun setMuted(ctx: Context, pkg: String, muted: Boolean) =
        prefs(ctx).edit().putStringSet("muted", mutedApps(ctx).let { if (muted) it + pkg else it - pkg }).apply()

    /** App che hanno mandato notifiche: in cima all'elenco della schermata Notifiche. */
    fun seenApps(ctx: Context): Set<String> = prefs(ctx).getStringSet("seen", emptySet())!!
    fun markSeen(ctx: Context, pkg: String) {
        val seen = seenApps(ctx)
        if (pkg !in seen) prefs(ctx).edit().putStringSet("seen", seen + pkg).apply()
    }
}
