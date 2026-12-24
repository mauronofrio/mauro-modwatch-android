package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Base64

class GroupAndWeatherTest {
    @Test
    fun aGroupMessageShowsTheGroupAndWhoWrote() =
        assertEquals("Famiglia" to "Mario: Arrivo alle 8", messageText("Famiglia", true, "Mario", "Arrivo alle 8"))

    @Test
    fun aPrivateChatIsLeftAsItIs() = assertEquals("Giulia" to "Ciao", messageText("Giulia", false, "Giulia", "Ciao"))

    @Test
    fun withoutSenderTheGroupMessageStays() = assertEquals("Famiglia" to "Ciao", messageText("Famiglia", true, null, "Ciao"))

    @Test
    fun weatherCodesBecomeWatchSkies() {
        assertEquals(0xC0, skyByte(0))          // sereno: nuvole 0
        assertEquals(0xC1, skyByte(2))          // poco nuvoloso
        assertEquals(0xC3, skyByte(3))          // coperto
        assertEquals(0xA0, skyByte(45))         // nebbia
        assertEquals(0x20, skyByte(53))         // pioggerella
        assertEquals(0x60, skyByte(63))         // pioggia
        assertEquals(0x60, skyByte(81))         // rovesci
        assertEquals(0x80, skyByte(73))         // neve
        assertEquals(0x00, skyByte(95))         // temporale
    }

    @Test
    fun theWeatherBlockIsTheOneModWatchReads() {
        val w = Weather(temp = 12.4, hi = 15.0, lo = -3.2, humidity = 60, code = 3, wind = 10.0, place = "Roma",
            days = listOf(Day(14.0, 6.0, 61, 80), Day(9.0, 1.0, 0, 5)))
        val m = weatherMessage(w)
        assertEquals("weather", m["t"]); assertEquals(2, m["v"]); assertEquals("Roma", m["l"]); assertEquals("Coperto", m["c"])
        val b = Base64.getDecoder().decode(m["d"] as String)
        // adesso: temperatura, massima, minima (°C con segno), umidità, cielo, vento ×100
        assertEquals(listOf(12, 15, -3, 60), (0..3).map { b[it].toInt() })
        assertEquals(0xC3, b[6].toInt() and 0xFF)
        assertEquals(1000, (b[7].toInt() and 0xFF) + (b[8].toInt() and 0xFF) * 256)
        // dal byte 38: niente previsioni orarie, poi i giorni (massime, minime, cielo, ..., probabilità di pioggia)
        assertEquals(0, b[38].toInt()); assertEquals(2, b[39].toInt())
        val n = 2; val o = 40
        assertEquals(listOf(14, 9), (0 until n).map { b[o + it].toInt() })
        assertEquals(listOf(6, 1), (0 until n).map { b[o + n + it].toInt() })
        assertEquals(listOf(0x60, 0xC0), (0 until n).map { b[o + 2 * n + it].toInt() and 0xFF })
        assertEquals(listOf(80, 5), (0 until n).map { b[o + 5 * n + it].toInt() })
        assertEquals(o + 6 * n, b.size)
    }

    @Test
    fun placeNamesUseLettersTheWatchCanDraw() {
        assertEquals("de", placeLanguage("de")); assertEquals("pt", placeLanguage("pt"))
        for (l in listOf("ru", "zh", "ja", "")) assertEquals("en", placeLanguage(l))
    }
}
