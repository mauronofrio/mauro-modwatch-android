package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CallAppsTest {
    private val w = WatchInfo("CD:B5:24:15:6E:53", 17, "Polso")

    @Test
    fun telegramVersionsShowAsTelegram() {
        assertEquals("Telegram", watchAppName("org.telegram.plus", "Plus Messenger"))
        assertEquals("Telegram", watchAppName("org.thunderdog.challegram", "Telegram X"))
        assertEquals("Telegram", watchAppName("tw.nekomimi.nekogram", "Nekogram"))
        assertEquals("Telegram", watchAppName("org.telegram.messenger", "Telegram"))
        assertEquals("Instagram", watchAppName("com.instagram.android", "Instagram"))
        assertEquals("WhatsApp", watchAppName("com.whatsapp", "WhatsApp"))
    }

    @Test
    fun byDefaultTheBestKnownCallAppsRing() {
        for (p in listOf("com.whatsapp", "org.telegram.messenger", "org.telegram.plus", "com.instagram.android", "org.thoughtcrime.securesms"))
            assertTrue(p, w.wantsCall(p))
        assertFalse(w.wantsCall("com.qualunque.gioco"))
    }

    @Test
    fun appCallsHaveTheirOwnSwitchSeparateFromPhoneCalls() {
        val off = Watches.setAppCalls(listOf(w), w.address, false)[0]
        assertFalse(off.wantsCall("com.whatsapp"))
        assertTrue(off.calls)
    }

    @Test
    fun callAppsChosenByHand() {
        var l = Watches.setCallApp(listOf(w), w.address, "com.instagram.android", false)
        assertFalse(l[0].wantsCall("com.instagram.android"))
        l = Watches.setCallApp(l, w.address, "com.qualunque.app", true)
        assertTrue(l[0].wantsCall("com.qualunque.app"))
        val none = Watches.setAllCallApps(l, w.address, listOf("com.whatsapp"), false)[0]
        assertFalse(none.wantsCall("com.whatsapp"))
        assertFalse(none.wantsCall("org.telegram.plus"))
        assertTrue(Watches.setAllCallApps(l, w.address, listOf("com.qualunque.altra"), true)[0].wantsCall("com.qualunque.altra"))
    }

    @Test
    fun theCallSaysWhichAppItComesFrom() = assertEquals(
        mapOf("t" to "call", "cmd" to "incoming", "name" to "Giulia", "src" to "Telegram"),
        AppCalls().posted(CallNotification("k", "org.telegram.plus", "Telegram", "Giulia", "call", 1, true, emptyList()))
    )
}
