package it.mauronofrio.modwatch.core

import java.util.Base64
import kotlin.math.roundToInt

// Meteo per ModWatch, nel formato compatto che l'orologio legge già (lo stesso di Gadgetbridge recente)

/** Un giorno delle previsioni: massima e minima in °C, codice WMO di Open-Meteo, probabilità di pioggia in %. */
data class Day(val hi: Double, val lo: Double, val code: Int, val rain: Int)

/** Il tempo di adesso (°C, %, km/h, codice WMO) e le previsioni da domani in poi. */
data class Weather(
    val temp: Double, val hi: Double, val lo: Double, val humidity: Int, val code: Int, val wind: Double,
    val place: String?, val days: List<Day>,
)

/**
 * Il cielo come lo codifica l'orologio: gruppo nei 3 bit alti (0 temporale, 1 pioggerella, 3 pioggia,
 * 4 neve, 5 nebbia, 6 nuvole), quantità di nuvole nei bit bassi (0 sereno, 1-2 poco nuvoloso, 3 coperto).
 */
fun skyByte(wmo: Int): Int = when (wmo) {
    0 -> 6 shl 5
    1, 2 -> (6 shl 5) or 1
    3 -> (6 shl 5) or 3
    45, 48 -> 5 shl 5
    in 51..57 -> 1 shl 5
    in 61..67, in 80..82 -> 3 shl 5
    in 71..77, 85, 86 -> 4 shl 5
    in 95..99 -> 0
    else -> (6 shl 5) or 3
}

/** La lingua dei nomi dei luoghi: quella dell'app, o l'inglese se le sue lettere l'orologio non sa disegnarle. */
fun placeLanguage(app: String): String = if (app in setOf("it", "en", "es", "fr", "de", "pt")) app else "en"

/** Descrizione in italiano del codice WMO: ModWatch la traduce nella lingua dell'orologio. */
fun skyText(wmo: Int): String = when (wmo) {
    0 -> "Sereno"
    1 -> "Quasi sereno"
    2 -> "Poco nuvoloso"
    3 -> "Coperto"
    45, 48 -> "Nebbia"
    in 51..57 -> "Pioggerella"
    in 61..67 -> "Pioggia"
    in 80..82 -> "Rovesci"
    in 71..77, 85, 86 -> "Neve"
    in 95..99 -> "Temporale"
    else -> "Nuvoloso"
}

private fun sbyte(v: Double) = v.roundToInt().coerceIn(-128, 127).toByte()

/** Il messaggio meteo per l'orologio: {t:"weather", v:2, d: blocco in base64, l: luogo, c: descrizione}. */
fun weatherMessage(w: Weather): Map<String, Any?> {
    val days = w.days.take(7)
    val n = days.size
    val b = ByteArray(40 + 6 * n)
    b[0] = sbyte(w.temp); b[1] = sbyte(w.hi); b[2] = sbyte(w.lo)
    b[3] = w.humidity.coerceIn(0, 100).toByte()
    b[6] = skyByte(w.code).toByte()
    val wind = (w.wind * 100).roundToInt().coerceIn(0, 65535)
    b[7] = (wind and 0xFF).toByte(); b[8] = (wind shr 8).toByte()
    b[38] = 0                       // previsioni orarie: ModWatch non le usa
    b[39] = n.toByte()
    val o = 40
    days.forEachIndexed { i, d ->
        b[o + i] = sbyte(d.hi)
        b[o + n + i] = sbyte(d.lo)
        b[o + 2 * n + i] = skyByte(d.code).toByte()
        b[o + 5 * n + i] = d.rain.coerceIn(0, 100).toByte()
    }
    return linkedMapOf("t" to "weather", "v" to 2, "d" to Base64.getEncoder().encodeToString(b), "l" to w.place, "c" to skyText(w.code))
}
