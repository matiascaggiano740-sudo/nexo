package com.nexo.launcher

import android.content.Context
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
        assertEquals(0xFF2477D6, e.accent); assertEquals(0xCC1E3A5F, e.dock); assertEquals(0xFFDCE6F2, e.divider)
        val m = NexoTema.MARINO_PROFUNDO.tokens
        assertEquals(0xFF2F4672, m.primary); assertEquals(0xE62F4672, m.dock); assertEquals(0xFFD8DEE9, m.divider)
        val c = NexoTema.CREMA_MARINO.tokens
        assertEquals(0xD92F4672, c.dock); assertEquals(0xFF7FA6D9, c.stripeLight)
        assertEquals(0xFF3E639F, c.stripeMid); assertEquals(0xFF22365A, c.stripeDark)
    }

    @Test fun ordenEIdsEstables() {
        assertEquals(listOf("original", "amanecer", "noche_calida", "esmalte", "marino_profundo", "crema_marino"), NexoTema.orden.map { it.id })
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
