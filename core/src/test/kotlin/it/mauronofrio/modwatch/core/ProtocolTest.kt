package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Test

class ProtocolTest {
    @Test
    fun uuidsAreNordicUart() {
        assertEquals("6e400001-b5a3-f393-e0a9-e50e24dcca9e", Protocol.SERVICE)
        assertEquals("6e400002-b5a3-f393-e0a9-e50e24dcca9e", Protocol.RX)
        assertEquals("6e400003-b5a3-f393-e0a9-e50e24dcca9e", Protocol.TX)
    }
}
