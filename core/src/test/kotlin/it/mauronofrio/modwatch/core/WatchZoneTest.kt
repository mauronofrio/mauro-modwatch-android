package it.mauronofrio.modwatch.core

import java.time.Instant
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WatchZoneTest {
    private val now = Instant.parse("2026-12-24T12:00:00Z")
    private fun zone(id: String, at: Instant = now) = watchZone(ZoneId.of(id), at)

    @Test
    fun italyIsTheRuleTheWatchAlreadyUsed() = assertEquals("{d:[60,60,4,0,2,0,120,4,0,9,0,180]}", zone("Europe/Rome"))

    @Test
    fun theRuleDoesNotDependOnTheSeason() = assertEquals(zone("Europe/Rome"), zone("Europe/Rome", Instant.parse("2027-07-01T12:00:00Z")))

    @Test
    fun rulesOfOtherCountries() {
        assertEquals("{d:[60,0,4,0,2,0,60,4,0,9,0,120]}", zone("Europe/London"))
        assertEquals("{d:[60,-300,1,0,2,0,120,0,0,10,0,120]}", zone("America/New_York"))
        assertEquals("{d:[60,600,0,0,9,0,120,0,0,3,0,180]}", zone("Australia/Sydney"))
        assertEquals("{d:[30,630,0,0,9,0,120,0,0,3,0,120]}", zone("Australia/Lord_Howe"))
        // Il venerdì prima dell'ultima domenica (dal 23 in poi): il quarto giovedì più un giorno
        assertEquals("{d:[60,120,3,4,2,1,120,4,0,9,0,120]}", zone("Asia/Jerusalem"))
    }

    @Test
    fun withoutDaylightSavingTheOffsetIsFixed() {
        assertEquals("{z:5.5}", zone("Asia/Kolkata"))
        assertEquals("{z:9.0}", zone("Asia/Tokyo"))
        assertEquals("{z:0.0}", zone("UTC"))
    }

    @Test
    fun theCommandSetsTheZoneNowAndStoresItForTheNextStart() {
        val js = setTime(now.toEpochMilli(), ZoneId.of("Europe/Rome"))
        assertTrue(js, js.startsWith("setTime(${now.epochSecond});"))
        assertTrue(js, js.contains("{d:[60,60,4,0,2,0,120,4,0,9,0,180]}"))
        assertTrue(js, js.contains("s.timezone=1.0"))
        assertTrue(js, js.contains("\"modwatch.tz.json\""))
        assertFalse(js, js.contains("\n"))
    }
}
