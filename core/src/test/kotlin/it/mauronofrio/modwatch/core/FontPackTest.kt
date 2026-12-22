package it.mauronofrio.modwatch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals(255, fontLastChar(16)); assertEquals(127, fontLastChar(56))
    }
}
