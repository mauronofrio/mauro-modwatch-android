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
}
