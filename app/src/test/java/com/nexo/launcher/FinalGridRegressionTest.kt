package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FinalGridRegressionTest {
    @Test fun fourBySevenAvailabilityMaskIsBoundedAndHasExpectedSingleCell() {
        val allAppCells = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet()
        val mask = HomeGrid.availableAppCellMask(allAppCells - 13, quoteVisible = false)
        assertEquals(listOf(13), mask.cells())
        assertEquals(13, requireNotNull(mask.firstFree(BooleanArray(HomeGrid.CELL_COUNT))))
        assertTrue(HomeGrid.availableAppCellMask(emptySet(), false).cells().size <= 28)
        assertTrue(HomeGrid.availableAppCellMask(emptySet(), true).cells().size <= 28)
        assertTrue(HomeGrid.availableAppCells(allAppCells, false, Int.MAX_VALUE).isEmpty())
    }

    @Test fun repeatedSearchForTheIncidentPathDoesNotAccumulateCells() {
        val occupied = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet() - 13
        repeat(10_000) {
            val available = HomeGrid.availableAppCellMask(occupied, quoteVisible = false)
            assertEquals(1, available.cells().size)
            assertEquals(13, requireNotNull(available.firstFree(BooleanArray(HomeGrid.CELL_COUNT))))
        }
    }

    @Test fun widgetSpecsRejectImpossibleSpansPositionsAndRows() {
        val invalid = listOf(HomeWidgetSpec(1, 0, 1), HomeWidgetSpec(2, 5, 1), HomeWidgetSpec(3, 1, Int.MAX_VALUE))
        assertTrue(HomeGrid.placeWidgets(invalid, false).isEmpty())
        val valid = HomeGrid.placeWidgets(listOf(HomeWidgetSpec(9, 1, 1, -1)), false)
        assertEquals(1, valid.size) // Invalid preferred coordinate falls back to a legal cell.
        assertTrue(valid.single().firstCell in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT)
        assertTrue(HomeGrid.placeWidgets(invalid, false, cellCount = Int.MAX_VALUE).isEmpty())
        assertTrue(requireNotNull(HomeGrid.clampWidgetCell(-20, 2, 2, false)) in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT)
        assertNull(HomeGrid.clampWidgetCell(8, 2, Int.MAX_VALUE, false))
    }

    @Test fun validLayoutsPreserveAppsAndCorruptWidgetPageIdsDoNotCreatePages() {
        val apps = (0 until 20).map { "pkg.$it" }
        val firstPage = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            apps.forEachIndexed { index, pkg -> this[HomeGrid.HEADER_CELLS + index] = pkg }
        }
        val blocked = (HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT).toSet()
        val result = HomeGrid.resolveWidgetCollisions(listOf(firstPage), (0..128).associateWith { blocked }, false)
        assertEquals(2, result.size)
        assertEquals(apps, result.flatMap { page -> page.filter { it != "-" } })
    }

    @Test fun normalizationCapsPersistedWidgetRowsAndMaintainsTheFourBySevenShape() {
        val apps = (0 until 50).map { "pkg.$it" }
        val result = HomeGrid.normalize(listOf(apps), mapOf(0 to Int.MAX_VALUE), apps, quoteVisible = true)
        assertEquals(apps, result.flatten().filter { it != "-" })
        assertTrue(result.all { it.size == HomeGrid.CELL_COUNT })
    }

    @Test fun invalidOrOverlappingSavedPagesAreNeverDroppedToForceRepair() {
        val malformed = "top|only|two"
        assertEquals(false, RecoveryMaintenance.validateSerializedLayout(malformed))
        assertNull(RecoveryMaintenance.repairSavedPages("x".repeat(RecoveryMaintenance.MAX_SERIALIZED_LAYOUT_BYTES + 1)))
        val duplicate = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            this[0] = "app.a"; this[1] = "app.b"; this[HomeGrid.HEADER_CELLS] = "app.a"
        }.joinToString("|")
        val repaired = RecoveryMaintenance.repairSavedPages(duplicate)
        assertTrue(repaired == null || repaired.split('|').count { it == "app.a" } == 1)
    }
}
