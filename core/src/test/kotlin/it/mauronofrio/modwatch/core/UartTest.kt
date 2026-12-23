package it.mauronofrio.modwatch.core

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UartTest {
    private fun bytes(vararg v: Int) = ByteArray(v.size) { v[it].toByte() }
    private fun text(s: String) = s.toByteArray(Charsets.ISO_8859_1)

    @Test
    fun commandStartsWithDleAndEndsWithNewline() {
        assertArrayEquals(bytes(16, '1'.code, '+'.code, '1'.code, 10), command("1+1"))
    }

    @Test
    fun commandIsLatin1AndReplacesWhatItCannotSend() {
        assertTrue(command("é").contains(0xE9.toByte()))
        assertTrue(command("😀").contains('?'.code.toByte()))
    }

    @Test
    fun chunksSplitAtTheGivenSize() {
        assertEquals(listOf(128, 128, 44), chunks(ByteArray(300), 128).map { it.size })
    }

    @Test
    fun linesComeOutWholeAcrossPackets() {
        val rx = RxParser()
        assertEquals(emptyList<String>(), rx.feed(text("ab")).lines)
        assertEquals(listOf("abc", "de"), rx.feed(text("c\r\nde\nf")).lines)
        assertEquals(listOf("f"), rx.feed(text("\n")).lines)
    }

    @Test
    fun xoffIsRemovedAndPauses() {
        val r = RxParser().feed(bytes('a'.code, 19, 'b'.code, '\n'.code))
        assertEquals(listOf("ab"), r.lines)
        assertEquals(Flow.PAUSE, r.flow)
    }

    @Test
    fun lastFlowSignalInAPacketWins() {
        assertEquals(Flow.RESUME, RxParser().feed(bytes(19, 17)).flow)
        assertNull(RxParser().feed(text("x")).flow)
    }

    @Test
    fun resetDropsAHalfLine() {
        val rx = RxParser()
        rx.feed(text("mez"))
        rx.reset()
        assertEquals(listOf("zo"), rx.feed(text("zo\n")).lines)
    }

    @Test
    fun queueHoldsPacketsWhilePaused() {
        val q = TxQueue()
        q.add(text("1")); q.add(text("2"))
        q.pause(0)
        assertNull(q.next(0, 20))
        q.resume()
        assertArrayEquals(text("1"), q.next(0, 20))
        assertArrayEquals(text("2"), q.next(0, 20))
        assertNull(q.next(0, 20))
        assertTrue(q.isEmpty)
    }

    @Test
    fun commandsAreSplitWhenSent() {
        val q = TxQueue()
        q.add(ByteArray(300))
        assertEquals(listOf(128, 128, 44), generateSequence { q.next(0, 128) }.map { it.size }.toList())
    }

    @Test
    fun aDisconnectLosesOnlyTheHalfSentCommand() {
        val q = TxQueue()
        q.add(text("lungo comando")); q.add(text("dopo"))
        q.pause(0)
        q.resume()
        assertArrayEquals(text("lungo"), q.next(0, 5))
        q.pause(0)
        q.interrupt()
        assertArrayEquals(text("dopo"), q.next(0, 20))    // niente pausa rimasta, il resto del primo scartato
        assertTrue(q.isEmpty)
    }

    @Test
    fun theQueueKeepsTheNewestCommands() {
        val q = TxQueue()
        repeat(TxQueue.MAX + 5) { q.add(text("$it")) }
        assertEquals(TxQueue.MAX, q.size)
        assertArrayEquals(text("5"), q.next(0, 20))
    }

    @Test
    fun clearAfterDisconnectLeavesNoPause() {
        val q = TxQueue()
        q.add(text("vecchio"))
        q.pause(0)
        q.clear()
        assertTrue(q.isEmpty)
        q.add(text("nuovo"))
        assertNotNull(q.next(0, 20))
    }

    @Test
    fun aLostXonUnblocksTheQueueAfterFiveSeconds() {
        val q = TxQueue()
        q.add(text("1"))
        q.pause(0)
        assertNull(q.next(4_999, 20))
        assertArrayEquals(text("1"), q.next(5_000, 20))
    }

    @Test
    fun anEndlessLineIsDropped() {
        val rx = RxParser()
        rx.feed(ByteArray(RxParser.MAX_LINE + 10) { 'a'.code.toByte() })
        assertEquals(listOf("ok"), rx.feed(text("ok\n")).lines)
    }
}
