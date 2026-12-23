package it.mauronofrio.modwatch

import android.app.Application
import android.content.Context
import androidx.annotation.StringRes

/**
 * L'app: tiene il contesto per i testi tradotti (res/values-*), usati anche fuori dalle schermate
 * (servizio, notifiche, messaggi per l'orologio). La lingua è quella di Android, o quella scelta per
 * l'app nelle impostazioni di Android (Android 13 e successivi).
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        ctx = this
    }

    companion object {
        lateinit var ctx: Context
            private set
    }
}

/** Un testo nella lingua dell'app, con i suoi valori (%1$s, %2$s...). */
fun tr(@StringRes id: Int, vararg args: Any?): String =
    if (args.isEmpty()) App.ctx.getString(id) else App.ctx.getString(id, *args)

/** Il tempo atmosferico in parole, dal codice WMO di Open-Meteo. */
fun skyName(wmo: Int): String = tr(when (wmo) {
    0 -> R.string.sky_0
    1 -> R.string.sky_1
    2 -> R.string.sky_2
    3 -> R.string.sky_3
    45, 48 -> R.string.sky_fog
    in 51..57 -> R.string.sky_drizzle
    in 61..67 -> R.string.sky_rain
    in 80..82 -> R.string.sky_showers
    in 71..77, 85, 86 -> R.string.sky_snow
    in 95..99 -> R.string.sky_storm
    else -> R.string.sky_cloudy
})
