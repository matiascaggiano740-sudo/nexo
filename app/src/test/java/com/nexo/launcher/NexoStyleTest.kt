package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Test

class NexoStyleTest {
    @Test fun dimAndCardModesAreStableAcrossDayParts() {
        assertEquals(0.04f, nexoDimForHour(12), 0.0001f)
        assertEquals(0.10f, nexoDimForHour(19), 0.0001f)
        assertEquals(0.16f, nexoDimForHour(2), 0.0001f)
    }
}
