package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CrashRecoveryTest {
    @Test
    fun validHomePagesAreLeftUntouched() {
        val pages = List(HomeGrid.CELL_COUNT) { if (it == HomeGrid.HEADER_CELLS) "com.example.app" else "-" }.joinToString("|")
        assertNull(RecoveryMaintenance.repairSavedPages(pages))
    }

    @Test
    fun malformedAndDuplicateEntriesAreMovedWithoutLosingUniqueApps() {
        val broken = "top-app|com.example.a|com.example.a|com.example.b"
        val fixed = RecoveryMaintenance.repairSavedPages(broken)
        requireNotNull(fixed)
        val slots = fixed.split('~').flatMap { it.split('|') }
        assertEquals(2, slots.count { it == "com.example.a" || it == "com.example.b" })
        assertEquals(1, slots.count { it == "com.example.a" })
        assertEquals(1, slots.count { it == "com.example.b" })
        assertTrue(slots.size % HomeGrid.CELL_COUNT == 0)
    }

    @Test
    fun oversizedOrUnboundedHomeBackupIsNotRewritten() {
        assertNull(RecoveryMaintenance.repairSavedPages("x".repeat(120_001)))
        val pages = List(65) { List(HomeGrid.CELL_COUNT) { "-" }.joinToString("|") }.joinToString("~")
        assertNull(RecoveryMaintenance.repairSavedPages(pages))
    }
}
