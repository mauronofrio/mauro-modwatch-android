package it.mauronofrio.modwatch.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WatchMenuTest {
    @Test
    fun readsAndWritesTheMenu() {
        val m = parseMenu("""[["hr","Battito",1,0],["timer","Timer",0,1]]""")!!
        assertEquals(listOf(MenuEntry("hr", "Battito", true, false), MenuEntry("timer", "Timer", false, true)), m)
        assertEquals("""(menuSet([["timer",1],["hr",0]]),1)""",
            menuSetCommand(listOf(m[1].copy(page = true), m[0].copy(page = false))))
        assertNull(parseMenu("null"))
        assertNull(parseMenu(null))
    }
}
