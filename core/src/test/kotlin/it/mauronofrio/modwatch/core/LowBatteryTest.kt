package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Test

class LowBatteryTest {
    private fun run(vararg steps: Pair<Int, Boolean>, threshold: Int = 15): List<Boolean> {
        val lb = LowBattery()
        return steps.map { (level, charging) -> lb.update(level, charging, threshold) }
    }
    private fun off(level: Int) = level to false

    @Test
    fun aboveTheThresholdNothing() = assertEquals(listOf(false, false), run(off(20), off(16)))

    @Test
    fun onceAtTheThreshold() = assertEquals(listOf(false, true), run(off(16), off(15)))

    @Test
    fun oscillatingAroundTheThresholdWarnsOnce() =
        assertEquals(listOf(true, false, false, false), run(off(15), off(14), off(16), off(15)))

    @Test
    fun chargingRearms() = assertEquals(listOf(true, false, true), run(off(15), 15 to true, off(15)))

    @Test
    fun fivePointsAboveRearms() = assertEquals(listOf(true, false, true), run(off(15), off(20), off(15)))

    @Test
    fun fourPointsAboveDoesNot() = assertEquals(listOf(true, false, false), run(off(15), off(19), off(15)))

    @Test
    fun thresholdTen() = assertEquals(listOf(false, true), run(off(12), off(10), threshold = 10))
}
