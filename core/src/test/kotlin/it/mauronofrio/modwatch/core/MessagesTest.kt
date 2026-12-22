package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MessagesTest {
    @Test
    fun plainTextIsQuoted() = assertEquals("\"ciao\"", jsString("ciao"))

    @Test
    fun quotesBackslashesAndNewlinesAreEscaped() =
        assertEquals("\"a\\\"b\\\\c\\nd\"", jsString("a\"b\\c\nd"))

    @Test
    fun dleIsEscapedSoItCannotStartACommand() = assertEquals("\"\\x10\"", jsString("\u0010"))

    @Test
    fun utf8LeadBytesAreEscaped() = assertEquals("\"\\xe9\"", jsString("é"))

    @Test
    fun charactersBeyondLatin1BecomeUnicodeEscapes() =
        assertEquals("\"\\ud83d\\ude00\"", jsString("😀"))

    @Test
    fun gbKeepsOrderAndDropsNulls() =
        assertEquals("GB({t:\"notify\",id:5})", gb(linkedMapOf("t" to "notify", "id" to 5, "body" to null)))

    @Test
    fun gbWritesBooleans() = assertEquals("GB({t:\"x\",on:true})", gb(linkedMapOf("t" to "x", "on" to true)))

    @Test
    fun setTimeSendsWholeSecondsAndTimezone() =
        assertTrue(setTime(1_700_000_000_500, 1.0).startsWith("setTime(1700000000);E.setTimeZone(1.0);"))

    @Test
    fun statusMessage() = assertEquals(WatchMessage.Status(87, true), parseLine("{\"t\":\"status\",\"bat\":87,\"chg\":1}"))

    @Test
    fun versionMessage() = assertEquals(WatchMessage.Version("2v29"), parseLine("{\"t\":\"ver\",\"fw\":\"2v29\",\"hw\":2}"))

    @Test
    fun otherMessagesKeepTheirType() = assertEquals(WatchMessage.Other("act"), parseLine("{\"t\":\"act\",\"stp\":5}"))

    @Test
    fun consoleNoiseIsIgnored() {
        for (l in listOf(">", "=undefined", "{rotto", "", "{\"n\":1}")) assertNull(l, parseLine(l))
    }

    @Test
    fun askingForStatusMakesTheWatchSendVersionAndBattery() {
        val js = requestStatus()
        assertTrue(js.contains("t:\"ver\"") && js.contains("process.env.VERSION"))
        assertTrue(js.contains("t:\"status\"") && js.contains("E.getBattery()") && js.contains("Bangle.isCharging()"))
    }

    @Test
    fun theConsolePromptBeforeAMessageIsIgnored() {
        // Dopo reset() l'orologio ristampa il prompt e lo attacca alla riga successiva
        assertEquals(WatchMessage.Reply(1, "1"), parseLine(">{\"t\":\"mwr\",\"id\":1,\"v\":1}"))
        assertEquals(WatchMessage.Status(80, false), parseLine("> {\"t\":\"status\",\"bat\":80,\"chg\":0}"))
        assertNull(parseLine("x{\"t\":\"status\",\"bat\":80}"))
    }

    @Test
    fun watchCommandsForThePhone() {
        assertEquals(WatchMessage.FindPhone(true), parseLine("{\"t\":\"findPhone\",\"n\":true}"))
        assertEquals(WatchMessage.FindPhone(false), parseLine("{\"t\":\"findPhone\",\"n\":false}"))
        assertEquals(WatchMessage.Music("next"), parseLine("{\"t\":\"music\",\"n\":\"next\"}"))
        assertEquals(WatchMessage.WeatherRequest, parseLine("{\"t\":\"weather\",\"v\":2,\"f\":true}"))
    }
}
