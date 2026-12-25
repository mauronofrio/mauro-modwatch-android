package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PlayersTest {
    private val pdf = Player("com.adobe.reader", isMusicPlayer("com.adobe.reader", false))
    private val spotify = Player("com.spotify.music", isMusicPlayer("com.spotify.music", false))
    private val phone = Player("com.example.brandmusic", isMusicPlayer("com.example.brandmusic", true))

    @Test
    fun aPdfReaderIsNeverStartedByItself() {
        assertNull(playerToStart(null, null, listOf(pdf)))
        assertNull(playerToStart(null, "com.adobe.reader", listOf(pdf)))
        assertEquals("com.spotify.music", playerToStart(null, "com.adobe.reader", listOf(pdf, spotify)))
    }

    @Test
    fun theChosenPlayerWinsThenTheLastUsed() {
        val all = listOf(pdf, spotify, phone)
        assertEquals("com.adobe.reader", playerToStart("com.adobe.reader", "com.spotify.music", all))
        assertEquals(phone.pkg, playerToStart(null, phone.pkg, all))
        assertEquals(phone.pkg, playerToStart("com.removed.app", phone.pkg, all))
        assertNull(playerToStart(null, null, all))
    }

    @Test
    fun anIdleAppThatIsNotAPlayerDoesNotGetTheCommands() {
        val trusted = { p: String -> p == "com.spotify.music" }
        assertEquals(1, playerToControl(listOf(OpenPlayer("com.adobe.reader", false), OpenPlayer("com.spotify.music", false)), trusted))
        assertEquals(-1, playerToControl(listOf(OpenPlayer("com.adobe.reader", false)), trusted))
        assertEquals(0, playerToControl(listOf(OpenPlayer("com.adobe.reader", true), OpenPlayer("com.spotify.music", false)), trusted))
    }
}
