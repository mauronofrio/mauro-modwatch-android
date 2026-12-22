package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class WatchesTest {
    private val a = WatchInfo("CD:B5:24:15:6E:53", 17, "Bangle.js 6e53")
    private val b = WatchInfo("AA:00:00:00:00:01", 18, "Bangle.js 0001")
    private val c = WatchInfo("AA:00:00:00:00:02", 19, "Bangle.js 0002")

    @Test
    fun addKeepsOrder() = assertEquals(listOf(a, b), Watches.add(Watches.add(emptyList(), a), b))

    @Test
    fun sameWatchAddedAgainTakesOnePlace() =
        assertEquals(listOf(a.copy(associationId = 30)), Watches.add(listOf(a), a.copy(associationId = 30)))

    @Test(expected = IllegalStateException::class)
    fun aThirdWatchIsRefused() { Watches.add(listOf(a, b), c) }

    @Test
    fun replacingWhenFullIsAllowed() = assertEquals(2, Watches.add(listOf(a, b), b.copy(name = "x")).size)

    @Test
    fun remove() = assertEquals(listOf(b), Watches.remove(listOf(a, b), a.address))

    @Test
    fun rename() = assertEquals("Polso", Watches.rename(listOf(a), a.address, "  Polso ")[0].name)

    @Test
    fun emptyNameGoesBackToTheWatchName() =
        assertEquals("Bangle.js 6e53", Watches.rename(listOf(a.copy(name = "Polso")), a.address, "   ")[0].name)

    @Test
    fun disable() = assertFalse(Watches.setEnabled(listOf(a), a.address, false)[0].enabled)

    @Test
    fun encodeDecode() = assertEquals(listOf(a, b.copy(enabled = false)), Watches.decode(Watches.encode(listOf(a, b.copy(enabled = false))), null, -1))

    @Test
    fun theWatchOfTheFirstVersionIsKept() =
        assertEquals(listOf(a), Watches.decode(null, "CD:B5:24:15:6E:53", 17))

    @Test
    fun brokenDataFallsBackToTheOldWatch() =
        assertEquals(listOf(a), Watches.decode("{rotto", "CD:B5:24:15:6E:53", 17))

    @Test
    fun nothingSaved() = assertEquals(emptyList<WatchInfo>(), Watches.decode(null, null, -1))
}
