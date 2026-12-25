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

    /** Il lettore di musica scelto per quando nessuno è aperto (null: automatico) e l'ultimo usato. */
    fun player(ctx: Context): String? = prefs(ctx).getString("player", null)
    fun setPlayer(ctx: Context, pkg: String?) = prefs(ctx).edit().putString("player", pkg).apply()
    fun lastPlayer(ctx: Context): String? = prefs(ctx).getString("lastPlayer", null)
    fun setLastPlayer(ctx: Context, pkg: String) = prefs(ctx).edit().putString("lastPlayer", pkg).apply()

    // Meteo: acceso di serie; il luogo è una città scelta o la posizione del telefono
    data class Place(val name: String?, val lat: Double, val lon: Double, val fromLocation: Boolean)
    fun weather(ctx: Context) = prefs(ctx).getBoolean("weather", true)
    fun setWeather(ctx: Context, on: Boolean) = prefs(ctx).edit().putBoolean("weather", on).apply()
    fun weatherPlace(ctx: Context): Place? {
        val p = prefs(ctx)
        if (!p.contains("lat")) return null
        return Place(p.getString("place", null), p.getFloat("lat", 0f).toDouble(), p.getFloat("lon", 0f).toDouble(), p.getBoolean("fromLocation", false))
    }
    fun setWeatherPlace(ctx: Context, name: String?, lat: Double, lon: Double, fromLocation: Boolean) = prefs(ctx).edit()
        .putString("place", name).putFloat("lat", lat.toFloat()).putFloat("lon", lon.toFloat()).putBoolean("fromLocation", fromLocation).apply()
    /** L'ultimo messaggio meteo mandato: si rimanda subito a un orologio che lo chiede. */
    fun weatherMessage(ctx: Context): String? = prefs(ctx).getString("weatherMessage", null)
    fun setWeatherMessage(ctx: Context, js: String) = prefs(ctx).edit().putString("weatherMessage", js).apply()

    /** Obiettivo dei passi di ogni orologio: il suo, ricordato per quando è scollegato. */
    fun stepGoal(ctx: Context, address: String) = prefs(ctx).getInt("stepGoal:$address", prefs(ctx).getInt("stepGoal", 8000))
    fun setStepGoal(ctx: Context, address: String, goal: Int) = prefs(ctx).edit().putInt("stepGoal:$address", goal).apply()

    /** Quando l'orologio ha mandato l'ultima volta tutti i blocchi di salute (ms). */
    fun healthSynced(ctx: Context, address: String): Long? = prefs(ctx).getLong("healthSynced:$address", 0).takeIf { it > 0 }
    fun setHealthSynced(ctx: Context, address: String, at: Long) = prefs(ctx).edit().putLong("healthSynced:$address", at).apply()

    /** Le notifiche inoltrate agli orologi e i loro numeri (NotificationRelay.save): servono dopo un riavvio dell'app. */
    fun sentNotifications(ctx: Context): String? = prefs(ctx).getString("sentNotifications", null)
    fun setSentNotifications(ctx: Context, s: String) = prefs(ctx).edit().putString("sentNotifications", s).apply()

    /** L'avviso su Gadgetbridge è già stato visto. */
    fun gadgetbridgeSeen(ctx: Context) = prefs(ctx).getBoolean("gbSeen", false)
    fun setGadgetbridgeSeen(ctx: Context) = prefs(ctx).edit().putBoolean("gbSeen", true).apply()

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
