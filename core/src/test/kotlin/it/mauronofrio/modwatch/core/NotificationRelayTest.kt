package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NotificationRelayTest {
    private val all: (String) -> Boolean = { true }
    private fun n(key: String = "k1", text: String? = "Ci vediamo alle otto?", title: String? = "Giulia", pkg: String = "com.whatsapp") =
        PhoneNotification(key, pkg, "WhatsApp", title, text)

    @Test
    fun forwardsWithAppNameTitleAndBody() = assertEquals(
        mapOf("t" to "notify", "id" to 1, "src" to "WhatsApp", "title" to "Giulia", "body" to "Ci vediamo alle otto?", "sender" to null),
        NotificationRelay("me").posted(n(), all)
    )

    @Test
    fun cutsLongTitleAndBody() {
        val m = NotificationRelay("me").posted(n(title = "t".repeat(100), text = "b".repeat(500)), all)!!
        assertEquals(80, (m["title"] as String).length)
        assertEquals(400, (m["body"] as String).length)
    }

    @Test
    fun theSameNotificationRepostedIsNotSentAgain() {
        val r = NotificationRelay("me")
        r.posted(n(), all)
        assertNull(r.posted(n(), all))
    }

    @Test
    fun anUpdatedMessageKeepsItsId() {
        val r = NotificationRelay("me")
        r.posted(n(), all)
        r.posted(n(key = "k2"), all)
        val m = r.posted(n(text = "Anzi alle nove"), all)!!
        assertEquals(1, m["id"])
        assertEquals("Anzi alle nove", m["body"])
    }

    @Test
    fun skipsWhatShouldNotReachTheWatch() {
        val r = NotificationRelay("me")
        assertNull(r.posted(n().copy(ongoing = true), all))
        assertNull(r.posted(n().copy(groupSummary = true), all))
        assertNull(r.posted(n(title = null, text = null), all))
        assertNull(r.posted(n(title = " ", text = ""), all))
        assertNull(r.posted(n().copy(category = "call"), all))
        assertNull(r.posted(n(pkg = "me"), all))
        assertNull(r.posted(n(), { it != "com.whatsapp" }))
    }

    @Test
    fun removalOfAForwardedNotification() {
        val r = NotificationRelay("me")
        r.posted(n(), all)
        assertEquals(mapOf("t" to "notify-", "id" to 1), r.removed("k1"))
        assertNull(r.removed("k1"))
    }

    @Test
    fun removalOfANotificationNeverSentIsIgnored() = assertNull(NotificationRelay("me").removed("mai"))

    @Test
    fun theWatchNumberLeadsBackToTheNotification() {
        val r = NotificationRelay("me")
        r.posted(n(), all); r.posted(n(key = "k2"), all)
        assertEquals("k2", r.keyOf(2))
        assertNull(r.keyOf(99))
    }

    @Test
    fun dismissFromTheWatch() {
        assertEquals(WatchMessage.NotifyAction(8, "DISMISS", null), parseLine("{\"t\":\"notify\",\"id\":8,\"n\":\"DISMISS\"}"))
    }

    @Test
    fun afterARestartNumbersAreNotReused() {
        val a = NotificationRelay("me", firstId = 1000)
        a.posted(n(), all); a.posted(n(key = "k2"), all)
        // Riavvio con lo stesso orologio del telefono (o spostato indietro): si va comunque avanti
        val b = NotificationRelay("me", firstId = 1000, saved = a.save())
        assertEquals("k1", b.keyOf(1000))
        assertEquals(1002, b.posted(n(key = "k3"), all)!!["id"])
        assertEquals(1000, b.posted(n(text = "Anzi alle nove"), all)!!["id"])
        assertNull(b.posted(n(key = "k2"), all))                       // ripubblicata uguale: già sull'orologio
        assertEquals(mapOf("t" to "notify-", "id" to 1001), b.removed("k2"))
    }

    @Test
    fun notificationsClosedWhileTheAppWasStoppedAreReported() {
        val a = NotificationRelay("me", firstId = 5)
        a.posted(n(), all); a.posted(n(key = "k2"), all)
        val b = NotificationRelay("me", firstId = 100, saved = a.save())
        assertEquals(listOf(mapOf("t" to "notify-", "id" to 5)), b.keepOnly(setOf("k2", "altra")))
        assertNull(b.keyOf(5)); assertEquals("k2", b.keyOf(6))
    }

    @Test
    fun aDamagedSaveStartsFromScratch() = assertEquals(7, NotificationRelay("me", 7, "{rotto").posted(n(), all)!!["id"])

    @Test
    fun theSaveDoesNotContainTheMessage() {
        val r = NotificationRelay("me"); r.posted(n(), all)
        assertEquals(false, "Giulia" in r.save() || "otto" in r.save())
    }
}
