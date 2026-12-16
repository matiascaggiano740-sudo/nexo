package com.nexo.launcher

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoStyleTest {
    @Test fun dimAndCardModesAreStableAcrossDayParts() {
        assertEquals(0.04f, nexoDimForHour(12), 0.0001f)
        assertEquals(0.10f, nexoDimForHour(19), 0.0001f)
        assertEquals(0.16f, nexoDimForHour(2), 0.0001f)
    }

    @Test fun nexoThemeTextTokensMeetReadableContrastOnTheirSurfaces() {
        fun channel(color: Long, shift: Int): Double {
            val value = ((color shr shift) and 0xFF).toDouble() / 255.0
            return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        fun luminance(color: Long): Double =
            0.2126 * channel(color, 16) + 0.7152 * channel(color, 8) + 0.0722 * channel(color, 0)
        fun composite(foreground: Long, background: Long): Long {
            val alpha = ((foreground shr 24) and 0xFF).toDouble() / 255.0
            var result = 0xFF000000L
            for (shift in intArrayOf(16, 8, 0)) {
                val fg = (foreground shr shift) and 0xFF
                val bg = (background shr shift) and 0xFF
                val component = (fg * alpha + bg * (1.0 - alpha)).toLong()
                result = result or (component shl shift)
            }
            return result
        }
        fun contrast(first: Long, second: Long): Double {
            val high = maxOf(luminance(first), luminance(second))
            val low = minOf(luminance(first), luminance(second))
            return (high + 0.05) / (low + 0.05)
        }

        NexoTema.orden.forEach { tema ->
            val tokens = tema.tokens
            val drawerBackground = tokens.drawer or 0xFF000000L
            val cardBackground = tokens.card or 0xFF000000L
            val headerBackground = composite(tokens.headerPill, drawerBackground)
            assertTrue("${tema.id}: drawer text/background contrast", contrast(tokens.drawerText, drawerBackground) >= 4.5)
            assertTrue("${tema.id}: drawer text/card contrast", contrast(tokens.drawerText, cardBackground) >= 4.5)
            assertTrue("${tema.id}: header text/pill contrast", contrast(tokens.headerText, headerBackground) >= 4.5)
        }
    }
}
