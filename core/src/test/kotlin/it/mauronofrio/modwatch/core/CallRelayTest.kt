package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallRelayTest {
    private fun incoming(name: String?) = mapOf("t" to "call", "cmd" to "incoming", "name" to name)
    private val end = mapOf("t" to "call", "cmd" to "end")

    @Test
    fun ringingWithTheNameAlreadyKnown() {
        val c = CallRelay()
        assertNull(c.name("Mario Rossi"))          // la notifica arriva prima dello squillo: si ricorda il nome
        assertEquals(incoming("Mario Rossi"), c.ringing())
    }

    @Test
    fun theNameArrivingAfterTheRingUpdatesTheWatch() {
        val c = CallRelay()
        assertEquals(incoming(null), c.ringing())
        assertEquals(incoming("Mario Rossi"), c.name("Mario Rossi"))
        assertNull(c.name("Mario Rossi"))          // stesso nome: niente di nuovo
    }

    @Test
    fun answeredOnThePhoneClosesTheCallOnTheWatch() {
        val c = CallRelay()
        c.ringing()
        assertEquals(mapOf("t" to "call", "cmd" to "start"), c.answered())
        assertNull(c.ended())                      // già chiusa sull'orologio
    }

    @Test
    fun aMissedCallEndsOnce() {
        val c = CallRelay()
        c.ringing()
        assertEquals(end, c.ended())
        assertNull(c.ended())
    }

    @Test
    fun outgoingCallsSendNothing() {
        val c = CallRelay()
        assertNull(c.answered())
        assertNull(c.ended())
    }

    @Test
    fun theNameOfAnOldCallIsNotReused() {
        val c = CallRelay()
        c.name("Mario Rossi"); c.ringing(); c.ended()
        assertEquals(incoming(null), c.ringing())
    }

    @Test
    fun rejectFromTheWatch() = assertEquals(WatchMessage.Call("REJECT"), parseLine("{\"t\":\"call\",\"n\":\"REJECT\"}"))
}
