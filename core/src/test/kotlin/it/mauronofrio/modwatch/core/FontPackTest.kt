package it.mauronofrio.modwatch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FontPackTest {
    @Test
    fun columnsBecomeConsecutiveBits() {
        val a: Glyph = listOf(booleanArrayOf(true, false, true, true), booleanArrayOf(false, false, false, true))
        val b: Glyph = listOf(booleanArrayOf(true, true, true, true))
        val (bin, w) = packFontSize(4, listOf(a, b))
        assertArrayEquals(byteArrayOf(2, 1), w)
        assertArrayEquals(byteArrayOf(0b10110001.toByte(), 0b11110000.toByte()), bin)
    }

    @Test
    fun packsRoundTripAndAreRecognised() {
        val (bin, w) = packFontSize(12, listOf(listOf(BooleanArray(12))))
        val files = linkedMapOf("mwfont.12" to bin, "mwfont.12w" to w,
            "mwfont.json" to fontMeta("u-bip", "Bip", listOf(12)).toByteArray())
        val pack = packFiles(files)
        assertEquals(files.keys, unpackFiles(pack).keys)
        assertEquals("Bip", fontPackName(pack))
        assertNull(fontPackName(packFiles(mapOf("mwfont.json" to fontMeta("x", "X", listOf(16)).toByteArray()))))
        assertNull(fontPackName("non un font".toByteArray()))
        assertEquals("u-mioarial2", fontId("Mio Arial 2!"))
        assertTrue(fontHasChar(16, 'è'.code)); assertTrue(fontHasChar(40, 'è'.code))
        assertTrue(fontHasChar(56, '°'.code)); assertTrue(!fontHasChar(56, 'è'.code))
        assertTrue(isFontFileName("mwfont.16w") && isFontFileName("mwfont.json") && !isFontFileName(".bootcde") && !isFontFileName("mwfont.16.js"))
        // Un pacchetto con un file in più (es. codice di avvio) non è un font
        assertNull(fontPackName(packFiles(files + (".bootcde" to "x".toByteArray()))))
        assertEquals("Ç?", Regex("\"name\":\"([^\"]*)\"").find(fontMeta("u-x", "Ç😀", listOf(12)))!!.groupValues[1].let { kotlinx.serialization.json.Json.decodeFromString<String>("\"$it\"") })
        assertEquals("abc-1", safeFontId("../abc-1"))
    }
}
