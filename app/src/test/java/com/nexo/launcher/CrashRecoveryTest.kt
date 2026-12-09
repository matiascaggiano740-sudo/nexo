package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRecoveryTest {
    @Test
    fun validHomePagesAreLeftUntouched() {
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[HomeGrid.HEADER_CELLS] = "com.example.app" }.joinToString("|")
        assertNull(RecoveryMaintenance.repairSavedPages(page))
    }

    @Test
    fun malformedAndDuplicateEntriesAreMovedWithoutLosingUniqueApps() {
        val fixed = requireNotNull(RecoveryMaintenance.repairSavedPages("top-app|com.example.a|com.example.a|com.example.b"))
        val slots = fixed.split('~').flatMap { it.split('|') }
        assertEquals(1, slots.count { it == "com.example.a" })
        assertEquals(1, slots.count { it == "com.example.b" })
        assertTrue(slots.size % HomeGrid.CELL_COUNT == 0)
    }

    @Test
    fun oversizedOrExcessiveLayoutIsNeverRewrittenAutomatically() {
        assertNull(RecoveryMaintenance.repairSavedPages("x".repeat(80_001)))
        val pages = List(257) { List(HomeGrid.CELL_COUNT) { "-" }.joinToString("|") }.joinToString("~")
        assertNull(RecoveryMaintenance.repairSavedPages(pages))
    }
}
