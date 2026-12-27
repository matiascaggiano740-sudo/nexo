package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HomeDragEdgeDwellTrackerTest {
    @Test fun requiresFullFiveHundredMillisecondDwell() {
        val tracker = HomeDragEdgeDwellTracker(48f)
        assertNull(tracker.update(20f, 400f, 1_000L))
        assertNull(tracker.update(20f, 400f, 1_499L))
        assertEquals(HomeDragEdge.LEFT, tracker.update(20f, 400f, 1_500L))
    }

    @Test fun sameEdgeTriggersOnlyOnceUntilPointerLeavesAndReenters() {
        val tracker = HomeDragEdgeDwellTracker(48f)
        assertNull(tracker.update(10f, 400f, 0L))
        assertEquals(HomeDragEdge.LEFT, tracker.update(10f, 400f, 500L))
        assertNull(tracker.update(10f, 400f, 2_000L))
        assertNull(tracker.update(200f, 400f, 2_010L))
        assertNull(tracker.update(10f, 400f, 2_020L))
        assertEquals(HomeDragEdge.LEFT, tracker.update(10f, 400f, 2_520L))
    }

    @Test fun detectsBothEdgesAndResetsOnInvalidGeometry() {
        val tracker = HomeDragEdgeDwellTracker(48f)
        assertNull(tracker.update(380f, 400f, 0L))
        assertEquals(HomeDragEdge.RIGHT, tracker.update(380f, 400f, 500L))
        assertNull(tracker.update(Float.NaN, 400f, 600L))
        assertNull(tracker.update(20f, 400f, 700L))
        assertEquals(HomeDragEdge.LEFT, tracker.update(20f, 400f, 1_200L))
    }
}
