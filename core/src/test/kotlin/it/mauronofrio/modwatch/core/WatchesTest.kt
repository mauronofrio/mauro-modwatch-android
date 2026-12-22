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

    @Test
    fun byDefaultOnlyWellKnownAppsAreOn() {
        assertEquals(true, a.notifications)
        assertEquals(true, a.wants("com.whatsapp"))
        assertEquals(true, a.wants("com.google.android.gm"))
        assertFalse(a.wants("com.qualunque.gioco"))
    }

    @Test
    fun anAppTurnedOnByHandIsOn() =
        assertEquals(true, Watches.setMuted(listOf(a), a.address, "com.qualunque.gioco", false)[0].wants("com.qualunque.gioco"))

    @Test
    fun allOnThenAllOff() {
        val pkgs = listOf("com.whatsapp", "com.qualunque.gioco", "com.altra.app")
        val on = Watches.setAll(listOf(a), a.address, pkgs, true)[0]
        assertEquals(true, pkgs.all { on.wants(it) })
        val off = Watches.setAll(listOf(on), a.address, pkgs, false)[0]
        assertFalse(pkgs.any { off.wants(it) })
        assertFalse(off.wants("org.telegram.messenger"))     // anche le note non presenti nell'elenco
    }

    @Test
    fun eachWatchHasItsOwnMutedApps() {
        val l = Watches.setMuted(listOf(a, b), a.address, "com.whatsapp", true)
        assertFalse(l[0].wants("com.whatsapp"))
        assertEquals(true, l[1].wants("com.whatsapp"))
        assertEquals(true, Watches.setMuted(l, a.address, "com.whatsapp", false)[0].wants("com.whatsapp"))
    }

    @Test
    fun notificationsOffMeansNothing() =
        assertFalse(Watches.setNotifications(listOf(a), a.address, false)[0].wants("com.whatsapp"))

    @Test
    fun listsSavedBeforeNotificationsStillLoad() = assertEquals(
        listOf(a), Watches.decode("[{\"address\":\"CD:B5:24:15:6E:53\",\"associationId\":17,\"name\":\"Bangle.js 6e53\"}]", null, -1)
    )

    @Test
    fun mutedAppsSurviveSaving() {
        val l = Watches.setMuted(listOf(a), a.address, "com.whatsapp", true)
        assertEquals(l, Watches.decode(Watches.encode(l), null, -1))
    }

    @Test
    fun byDefaultOnlyWithThePhoneLocked() {
        assertEquals(true, a.onlyWhenLocked)
        assertEquals(true, a.wants("com.whatsapp", phoneLocked = true))
        assertFalse(a.wants("com.whatsapp", phoneLocked = false))
    }

    @Test
    fun alsoWithThePhoneUnlockedWhenChosen() =
        assertEquals(true, Watches.setOnlyWhenLocked(listOf(a), a.address, false)[0].wants("com.whatsapp", phoneLocked = false))

    @Test
    fun plusMessengerIsWellKnown() = assertEquals(true, a.wants("org.telegram.plus"))

    @Test
    fun callsAreOnByDefaultAndPerWatch() {
        assertEquals(true, a.calls)
        val l = Watches.setCalls(listOf(a, b), a.address, false)
        assertFalse(l[0].calls)
        assertEquals(true, l[1].calls)
    }

    @Test
    fun deletingOnTheWatchDeletesOnThePhoneByDefault() {
        assertEquals(true, a.dismissOnPhone)
        assertFalse(Watches.setDismissOnPhone(listOf(a), a.address, false)[0].dismissOnPhone)
    }
}
