package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class EmojiTest {
    private fun emoji(s: String) = splitEmoji(s).filterIsInstance<TextPart.Emoji>().map { it.text }

    @Test
    fun wholeEmojiSequences() {
        assertEquals(listOf("😀"), emoji("Ciao 😀!"))
        assertEquals(listOf("👍🏽"), emoji("ok👍🏽"))
        assertEquals(listOf("👩‍💻"), emoji("👩‍💻 al lavoro"))
        assertEquals(listOf("❤️"), emoji("ti voglio bene ❤️"))
        assertEquals(listOf("🇮🇹", "🇫🇷"), emoji("🇮🇹🇫🇷"))
        assertEquals(listOf("1️⃣"), emoji("1️⃣ primo"))
        assertEquals(listOf("👨‍👩‍👧"), emoji("famiglia 👨‍👩‍👧"))
    }

    @Test
    fun plainTextStaysText() {
        assertEquals(emptyList<String>(), emoji("Perché è già tardi? © 1 # 3 → ok ™"))
        assertEquals(listOf(TextPart.Plain("a "), TextPart.Emoji("🎉"), TextPart.Plain(" b")), splitEmoji("a 🎉 b"))
    }

    @Test
    fun watchTextHasMarkers() {
        val (t, e) = textForWatch("Arrivo… “subito” 😀😀 – ok 🎉")
        assertEquals("Arrivo... \"subito\" \u0001${emojiKey("😀")}\u0001${emojiKey("😀")} - ok \u0001${emojiKey("🎉")}", t)
        assertEquals(listOf("😀", "🎉"), e)
        assertEquals(8, emojiKey("😀").length)
        assertEquals("€" to emptyList<String>(), textForWatch("€").let { "€" to it.second })
        assertEquals("EUR", textForWatch("€").first)
    }

    @Test
    fun imageFormatAndColours() {
        val px = IntArray(16 * 16) { 0 }                        // trasparente
        px[0] = 0xFFFF0000.toInt()                                // rosso
        px[1] = 0xFFFFD000.toInt()                                // giallo caldo -> giallo
        px[2] = 0xFF101010.toInt()                                // quasi nero -> nero
        px[3] = 0xFFF0F0F0.toInt()                                // quasi bianco -> bianco
        val img = emojiImage(px)
        assertEquals(4 + 32 + 128, img.size)
        assertEquals(listOf(16, 16, 4 or 64 or 128, 15), img.take(4).map { it.toInt() and 255 })
        assertEquals(0xF800, (img[4 + 2] .toInt() and 255) or (img[5 + 2].toInt() and 255 shl 8))   // tavolozza: 1 = rosso
        assertEquals(0x13, img[36].toInt() and 255)               // rosso, giallo
        assertEquals(0x07, img[37].toInt() and 255)               // nero, bianco
        assertEquals(0xFF, img[38].toInt() and 255)               // trasparenti
    }

    @Test
    fun commandWritesOnce() {
        val c = emojiCommand("😀", byteArrayOf(1, 2, 3))
        assertTrue(c.startsWith("if(!require(\"Storage\").read(\"mwe.${emojiKey("😀")}\"))"))
        assertTrue(c.endsWith("atob(\"AQID\"))"))
    }

    @Test
    fun controlCharactersAndFloodsAreDropped() {
        assertEquals("a^b", textForWatch("a\u0000^\u0001b").first)
        assertEquals("x\ny", textForWatch("x\ny").first)
        // Un'emoji unita a una lettera non diventa un'emoji nuova
        assertEquals(listOf("😀"), splitEmoji("😀\u200Da").filterIsInstance<TextPart.Emoji>().map { it.text })
        val many = (0 until 50).joinToString("") { String(Character.toChars(0x1F600 + it)) }
        val (t, e) = textForWatch(many)
        assertEquals(20, e.size)
        assertEquals(20, t.count { it == '\u0001' })
        assertEquals(30, textForWatch("😀".repeat(40)).first.count { it == '\u0001' })
    }
}
