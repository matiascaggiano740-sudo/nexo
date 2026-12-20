package com.nexo.launcher

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NexoTemasBloqueATest {
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun reset() {
        ctx.getSharedPreferences(NexoTemasStore.PREFS, 0).edit().clear().commit()
        ctx.getSharedPreferences("nexo_icon_settings", 0).edit().clear().commit()
    }

    @Test fun tokensExactosDeLosSeisTemas() {
        val t = NexoTema.ORIGINAL.tokens
        assertEquals(0xFFD6AE70L, t.accent); assertEquals(0xFF2B2118L, t.onAccent)
        assertEquals(0xFF1E1712L, t.drawer); assertEquals(0xFFF7EBD7L, t.drawerText)
        assertEquals(0xCC2A2018L, t.dock); assertEquals(0xB32A2018L, t.headerPill)
        assertEquals(0xB33A2C20L, t.folder); assertEquals(0x33D6AE70L, t.folderBorder)
        assertEquals(0xFF2C2119L, t.card); assertEquals(0x33F7EBD7L, t.divider)
        val a = NexoTema.AMANECER.tokens
        assertEquals(0xFFC99A4A, a.accent); assertEquals(0xFFFBF6EE, a.drawer); assertEquals(0xB8FFFFFF, a.dock)
        val n = NexoTema.NOCHE_CALIDA.tokens
        assertEquals(0xFF14110F, n.drawer); assertEquals(0xCC0E0C0A, n.dock)
        val e = NexoTema.ESMALTE.tokens
        assertEquals(0xFF2374D0, e.accent); assertEquals(0xCC1E3A5F, e.dock); assertEquals(0xFFDCE6F2, e.divider)
        val m = NexoTema.MARINO_PROFUNDO.tokens
        assertEquals(0xFF2F4672, m.primary); assertEquals(0xE62F4672, m.dock); assertEquals(0xFFD8DEE9, m.divider)
        val c = NexoTema.CREMA_MARINO.tokens
        assertEquals(0xD92F4672, c.dock); assertEquals(0xFF7FA6D9, c.stripeLight)
        assertEquals(0xFF3E639F, c.stripeMid); assertEquals(0xFF22365A, c.stripeDark)
    }

    private fun opaqueRgb(argb: Long): IntArray = intArrayOf(
        ((argb shr 16) and 0xFF).toInt(), ((argb shr 8) and 0xFF).toInt(), (argb and 0xFF).toInt()
    )

    private fun composite(foreground: Long, background: Long): IntArray {
        val fg = opaqueRgb(foreground)
        val bg = opaqueRgb(background)
        val alpha = ((foreground ushr 24) and 0xFF).toDouble() / 255.0
        return IntArray(3) { i -> kotlin.math.round(fg[i] * alpha + bg[i] * (1.0 - alpha)).toInt() }
    }

    private fun blend(rgb: IntArray, background: IntArray, alpha: Double): IntArray = IntArray(3) { i ->
        kotlin.math.round(rgb[i] * alpha + background[i] * (1.0 - alpha)).toInt()
    }

    private fun luminance(rgb: IntArray): Double {
        fun linear(channel: Int): Double {
            val value = channel / 255.0
            return if (value <= 0.04045) value / 12.92 else Math.pow((value + 0.055) / 1.055, 2.4)
        }
        return 0.2126 * linear(rgb[0]) + 0.7152 * linear(rgb[1]) + 0.0722 * linear(rgb[2])
    }

    private fun contrastRatio(foreground: IntArray, background: IntArray): Double {
        val l1 = luminance(foreground)
        val l2 = luminance(background)
        return (maxOf(l1, l2) + 0.05) / (minOf(l1, l2) + 0.05)
    }

    // Calculates WCAG AA ratios from production tokens, including alpha compositing on actual preview surfaces. Expanded-block validation rerun.
    @Test fun allThemePreviewTextCombinationsMeetWcagAaAgainstRealTokens() {
        NexoTema.orden.forEach { theme ->
            val t = theme.tokens
            val card = opaqueRgb(t.card)
            val drawer = opaqueRgb(t.drawer)
            val title = opaqueRgb(t.drawerText)
            val context = "${theme.id}"

            assertTrue("$context card title on card must meet WCAG AA", contrastRatio(title, card) >= 4.5)
            val subtitle = blend(title, card, 0.72)
            assertTrue("$context 72%-opacity card subtitle on card must meet WCAG AA", contrastRatio(subtitle, card) >= 4.5)

            val headerText = opaqueRgb(t.headerText)
            val headerSurface = composite(t.headerPill, t.drawer)
            assertTrue("$context mini-preview header text on its translucent header over drawer must meet WCAG AA",
                contrastRatio(headerText, headerSurface) >= 4.5)

            val widgetSurface = composite(0x8C000000L or (t.card and 0x00FFFFFFL), t.drawer)
            val widgetText = blend(title, widgetSurface, 0.72)
            assertTrue("$context widget label on preview widget surface must meet WCAG AA",
                contrastRatio(widgetText, widgetSurface) >= 4.5)
            assertTrue("$context selected-control text on accent must meet WCAG AA",
                contrastRatio(opaqueRgb(t.onAccent), opaqueRgb(t.accent)) >= 4.5)
        }
    }

    @Test fun ordenEIdsEstables() {
        assertEquals(listOf("original", "amanecer", "noche_calida", "esmalte", "marino_profundo", "crema_marino", "vector_geometric", "color_original", "color_porcelana", "color_crema", "color_hielo", "color_vidrio", "color_fondo"), NexoTema.orden.map { it.id })
    }

    @Test fun instalacionNuevaQuedaEnOriginal() {
        reset()
        assertEquals(NexoTema.ORIGINAL, NexoTemasStore.selectedTheme(ctx))
        assertEquals(IconTheme.ORIGINAL, NexoTemasStore.selectedIconPack(ctx))
    }

    @Test fun temaAplicaPackAsociadoYPackManualConservaTema() {
        reset()
        NexoTemasStore.applyIconPackOnly(ctx, IconTheme.GLASS_DARK)
        assertEquals(NexoTema.ORIGINAL, NexoTemasStore.selectedTheme(ctx))
        assertEquals(IconTheme.GLASS_DARK, NexoTemasStore.selectedIconPack(ctx))
        NexoTemasStore.applyTheme(ctx, NexoTema.ESMALTE)
        assertEquals(NexoTema.ESMALTE, NexoTemasStore.selectedTheme(ctx))
        assertEquals("Applying a theme applies its associated icon pack", IconTheme.ENAMEL_BLUE, NexoTemasStore.selectedIconPack(ctx))
        NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
        assertEquals("Manual icon selection preserves the active theme", NexoTema.ESMALTE, NexoTemasStore.selectedTheme(ctx))
        assertEquals(IconTheme.AZUL_MARINO, NexoTemasStore.selectedIconPack(ctx))
        reset()
    }

    @Test fun idDanadoRestauraOriginalSinPerderLayoutNiConfiguracion() {
        reset()
        val home = ctx.getSharedPreferences("nexo_home", 0)
        val oldPages = home.getString("pages", null)
        val oldDock = home.getString("dock_packages", null)
        home.edit().putString("pages", "tema-test").putString("dock_packages", "dock-test").commit()
        ctx.getSharedPreferences(NexoTemasStore.PREFS, 0).edit().putString(NexoTemasStore.KEY_THEME, "tema_inexistente").commit()
        assertEquals(NexoTema.ORIGINAL, NexoTemasStore.normalize(ctx))
        assertEquals("original", NexoTemasStore.selectedThemeId(ctx))
        assertEquals("tema-test", home.getString("pages", null))
        assertEquals("dock-test", home.getString("dock_packages", null))
        home.edit().clear().commit()
        if (oldPages != null) home.edit().putString("pages", oldPages).commit()
        if (oldDock != null) home.edit().putString("dock_packages", oldDock).commit()
        reset()
    }

    @Test fun reparacionNoCambiaTemaNiPackValidos() {
        reset()
        NexoTemasStore.applyTheme(ctx, NexoTema.NOCHE_CALIDA)
        NexoTemasStore.applyIconPackOnly(ctx, IconTheme.CREMA_MARINO)
        RepairEngine.autoRepairOnStartup(ctx)
        assertEquals(NexoTema.NOCHE_CALIDA, NexoTemasStore.selectedTheme(ctx))
        assertEquals(IconTheme.CREMA_MARINO, NexoTemasStore.selectedIconPack(ctx))
        assertNotEquals(NexoTema.ORIGINAL, NexoTemasStore.selectedTheme(ctx))
        reset()
    }
}
