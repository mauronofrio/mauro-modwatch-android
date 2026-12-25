package it.mauronofrio.modwatch.core

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.YearMonth
import java.util.Base64
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HealthTest {
    private val day = LocalDate.of(2026, 12, 21)

    /** Un record HEALTH2 da 10 byte, come lo scrive il sistema del Bangle. */
    private fun rec(steps: Int, min: Int, max: Int, act: Int = 2) =
        byteArrayOf((steps shr 8).toByte(), steps.toByte(), min.toByte(), max.toByte(), 3, 80, 40, (act shl 5).toByte(), 0, 0)
    private val empty = ByteArray(10) { 0xFF.toByte() }

    private fun block(t: LocalDateTime, steps: Int = 0, bpm: Int = 0, act: Int = 2) = HealthBlock(t, steps, bpm, bpm, 3, act)

    @Test
    fun readsHealthMessages() {
        val b = Base64.getEncoder().encodeToString(rec(120, 60, 70) + empty + rec(5, 0, 0))
        val m = parseLine("""{"t":"mwh","y":2026,"m":12,"d":21,"k":132,"b":"$b"}""") as WatchMessage.HealthDay
        assertEquals(day, m.date)
        assertEquals(132, m.first)
        assertEquals(30, m.data.size)
        assertEquals(WatchMessage.HealthEnd(false), parseLine("""{"t":"mwh","end":1}"""))
        assertEquals(WatchMessage.HealthEnd(true), parseLine("""{"t":"mwh","end":1,"off":1}"""))
        // Dati rovinati dal collegamento: la riga si scarta
        assertNull(parseLine("""{"t":"mwh","y":2026,"m":12,"d":21,"k":132,"b":"%%%"}"""))
        assertNull(parseLine("""{"t":"mwh","y":2026,"m":2,"d":30,"k":0,"b":""}"""))
        assertNull(parseLine("""{"t":"mwh","y":2026,"m":12,"d":21,"k":144,"b":""}"""))
    }

    @Test
    fun decodesBlocks() {
        val l = decodeDay(day, 132, rec(120, 60, 70) + empty + rec(5, 0, 0) + rec(9, 20, 80, 5) + byteArrayOf(1, 2, 3))
        assertEquals(listOf(
            HealthBlock(day.atTime(22, 0), 120, 60, 70, 3, 2),
            HealthBlock(day.atTime(22, 20), 5, 0, 0, 3, 2),
            HealthBlock(day.atTime(22, 30), 9, 80, 80, 3, 5),
        ), l)
        // Oltre l'ultimo blocco del giorno non si va
        assertEquals(1, decodeDay(day, 143, rec(1, 0, 0) + rec(2, 0, 0)).size)
    }

    @Test
    fun requestsAndHeartRateCommands() {
        // L'istante lo calcola l'orologio, con il suo fuso: i mesi di JavaScript partono da 0
        assertEquals("""GB({t:"mwhealth",from:+new Date(2026,11,21,22,10)})""", healthRequest(day.atTime(22, 10)))
        assertEquals("hrSet(20)", hrSetCommand(20))
        assertEquals(listOf(0, 5, 10, 20, 30, 60), HR_CHOICES)
        assertEquals("goalSet(10500)", goalSetCommand(10500))
        assertEquals(listOf(1000, 30000, 500), listOf(GOAL_MIN, GOAL_MAX, GOAL_STEP))
        assertEquals(1000, clampGoal(200)); assertEquals(30000, clampGoal(99999)); assertEquals(8500, clampGoal(8400))
    }

    @Test
    fun findsTheNightLikeTheWatch() {
        // 23:00-07:00 con mezz'ora sveglio alle 3, e un pisolino alle 19 del giorno prima (come daily.test.mjs)
        val start = LocalDate.of(2026, 12, 20).atTime(23, 0)
        val l = (0 until 48).map { k ->
            block(start.plusMinutes(10L * k), act = if (k in 24..26) 0 else if (k % 4 != 0) 4 else 5)
        } + (0 until 6).map { block(LocalDate.of(2026, 12, 20).atTime(19, 0).plusMinutes(10L * it), act = 4) }
        val n = night(l, day)!!
        assertEquals(450, n.light + n.deep)
        assertEquals(30, n.awake)
        assertEquals(day.minusDays(1).atTime(23, 0), n.start)
        assertEquals(day.atTime(7, 0), n.end)
        assertEquals(48, n.stages.size)
        assertEquals(450, sleepByDay(l, YearMonth.of(2026, 12))[20])
        // Meno di due ore: non è una notte
        assertNull(night(l.take(10), day))
    }

    @Test
    fun daylightSavingDayKeepsHours() {
        val d = LocalDate.of(2026, 3, 29)
        val l = listOf(block(d.atTime(1, 50), 10), block(d.atTime(3, 0), 20), block(d.atTime(23, 50), 30))
        val h = stepsByHour(l, d)
        assertEquals(24, h.size)
        assertEquals(10, h[1]); assertEquals(20, h[3]); assertEquals(30, h[23])
    }

    @Test
    fun totalsAndAverages() {
        val l = listOf(
            block(day.atTime(9, 0), 1000, 60), block(day.atTime(10, 0), 500, 80),
            block(day.plusDays(1).atTime(9, 0), 3000, 70),
            block(LocalDate.of(2026, 11, 3).atTime(9, 0), 4000, 50),
        )
        assertEquals(1500, stepsByDay(l, YearMonth.of(2026, 12))[20])
        assertEquals(31, stepsByDay(l, YearMonth.of(2026, 12)).size)
        // Media giornaliera sui soli giorni con dati
        val y = stepsByMonth(l, 2026)
        assertEquals(2250, y[11]); assertEquals(4000, y[10]); assertEquals(0, y[0])
        val hr = hrDay(l, day)!!
        assertEquals(70, hr.avg); assertEquals(60, hr.min); assertEquals(80, hr.max)
        assertEquals(60, hr.byHour[9])
        assertNull(hrDay(l, day.minusDays(5)))
        assertEquals(70, hrByDay(l, YearMonth.of(2026, 12))[21])
        assertArrayEquals(intArrayOf(0, 0), hrByMonth(l, 2026).copyOfRange(0, 2))
        assertEquals(50, hrByMonth(l, 2026)[10])
    }

    @Test
    fun twoWatchesKeepTheBlockWithMoreSteps() {
        val a = block(day.atTime(9, 0), 100); val b = block(day.atTime(9, 0), 40)
        assertEquals(a, merge(a, b))
        assertEquals(a, merge(b, a))
        assertEquals(b, merge(null, b))
        assertTrue(merge(a, a.copy(bpmMin = 1)).bpmMin == 1)
    }

    @Test
    fun asksFromTheBlockAfterTheLastOne() {
        val now = day.atTime(14, 25)
        assertEquals(day.atTime(14, 10), healthFrom(day.atTime(14, 0), day.atTime(14, 15), now))
        assertEquals(day.atTime(14, 10), healthFrom(day.atTime(14, 0), null, now))
        assertEquals(now.minusDays(7), healthFrom(null, null, now))
    }

    @Test
    fun afterTravellingWestTheRepeatedHoursAreAskedAgain() {
        // Ultimo blocco alle 15:00 di Roma; atterrando a New York l'ultima richiesta riuscita era alle 9:15 locali
        assertEquals(day.atTime(9, 10), healthFrom(day.atTime(15, 0), day.atTime(9, 15), day.atTime(17, 0)))
    }

    @Test
    fun healthTravelsWithTheWatchStatusUnlessJustAsked() {
        assertEquals(false, healthDue(60_000L))
        assertEquals(true, healthDue(20 * 60_000L - 10_000))
    }
}
