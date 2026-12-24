package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AppCallsTest {
    private fun n(callType: Int = 0, fullScreen: Boolean = true, category: String? = "call", actions: List<String> = listOf("Rifiuta", "Rispondi")) =
        CallNotification("k", "com.whatsapp", "WhatsApp", "Giulia", category, callType, fullScreen, actions)

    @Test
    fun anIncomingCallStyleNotificationRings() = assertEquals(CallKind.INCOMING, kindOf(n(callType = 1, fullScreen = false)))

    @Test
    fun anOngoingCallIsNotIncoming() = assertEquals(CallKind.ONGOING, kindOf(n(callType = 2)))

    @Test
    fun withoutCallStyleAFullScreenCallIsIncoming() = assertEquals(CallKind.INCOMING, kindOf(n()))

    @Test
    fun withoutCallStyleOrFullScreenItIsOngoing() = assertEquals(CallKind.ONGOING, kindOf(n(fullScreen = false)))

    @Test
    fun otherNotificationsAreNotCalls() = assertNull(kindOf(n(category = "msg")))

    @Test
    fun theDeclineButtonIsFoundByItsWords() {
        assertEquals(0, declineAction(listOf("Rifiuta", "Rispondi")))
        assertEquals(1, declineAction(listOf("Answer", "Decline")))
        assertEquals(0, declineAction(listOf("Ignora", "Rispondi")))
        assertEquals(1, declineAction(listOf("Accetta", "Riaggancia")))
        assertNull(declineAction(listOf("Rispondi")))
    }

    @Test
    fun ringingOnTheWatchShowsTheApp() {
        val r = AppCalls()
        assertEquals(mapOf("t" to "call", "cmd" to "incoming", "name" to "Giulia", "src" to "WhatsApp"), r.posted(n(callType = 1)))
        assertNull(r.posted(n(callType = 1)))                 // ripubblicata: niente di nuovo
        assertEquals(mapOf("t" to "call", "cmd" to "end"), r.posted(n(callType = 2)))   // risposta: si chiude
        assertNull(r.removed("k"))                            // già chiusa
    }

    @Test
    fun aCallRemovedWhileRingingEnds() {
        val r = AppCalls()
        r.posted(n())
        assertEquals("k", r.ringingKey)
        assertEquals(mapOf("t" to "call", "cmd" to "end"), r.removed("k"))
        assertNull(r.ringingKey)
    }

    @Test
    fun theDeclineButtonIsFoundInEveryLanguageOfTheApp() {
        for ((answer, decline) in listOf("Contestar" to "Rechazar", "Répondre" to "Refuser", "Accepter" to "Décliner", "Annehmen" to "Ablehnen",
            "Atender" to "Recusar", "Aceitar" to "Rejeitar", "Ответить" to "Отклонить", "接听" to "拒绝", "応答" to "拒否", "応答する" to "応答拒否"))
            assertEquals(decline, 1, declineAction(listOf(answer, decline)))
    }

    @Test
    fun buttonsThatAnswerAreNeverPressed() {
        assertNull(declineAction(listOf("Termina e rispondi")))
        assertEquals(1, declineAction(listOf("End call & answer", "Decline")))
    }
}
