package com.nexo.launcher

import android.content.Context
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NexoTemasBloqueBTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun resetTemas() {
        ctx.getSharedPreferences(NexoTemasStore.PREFS, 0).edit().clear().commit()
        ctx.getSharedPreferences("nexo_icon_settings", 0).edit().clear().commit()
    }

    private fun snapshotHome(): Map<String, Any?> = ctx.getSharedPreferences("nexo_home", 0).all.toMap()

    private fun openSettingsTemas() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-open-themes").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openPreview(temaId: String) {
        composeRule.onNodeWithTag("nexo-tema-card-$temaId").assertExists().performClick()
    }

    @Test fun ordenYCorrespondenciaTemaPackDeLasSeisTarjetas() {
        val models = nexoTemaCardModels("original")
        assertEquals(13, models.size)
        assertEquals(listOf("original", "amanecer", "noche_calida", "esmalte", "marino_profundo", "crema_marino", "vector_geometric", "color_original", "color_porcelana", "color_crema", "color_hielo", "color_vidrio", "color_fondo"), models.map { it.tema.id })
        assertEquals(listOf("Original del teléfono", "Soft Squircle · Simple Icons", "Color Original Noche · SVG Logos", "Esmalte Azul · Arcticons", "Blanco plano · Arcticons", "Vidrio Blanco · Simple Icons", "Vector Geométrico · Arcticons", "Color Original · SVG Logos", "Color Porcelana · SVG Logos", "Color Crema · SVG Logos", "Color Hielo · SVG Logos", "Color Vidrio · SVG Logos", "Color sin Placa · SVG Logos"), models.map { it.packTitulo })
        openSettingsTemas()
        NexoTema.orden.forEach { tema ->
            composeRule.onNodeWithTag("appearance-grid-themes").performScrollToNode(hasTestTag("nexo-tema-card-${tema.id}"))
            composeRule.onNodeWithTag("nexo-tema-card-${tema.id}").assertExists()
        }
        composeRule.onNodeWithTag("appearance-grid-themes").assertExists()
        composeRule.onNodeWithTag("appearance-apply-themes").assertExists()
        composeRule.onNodeWithTag("appearance-sheet-close-themes").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("close-nexo-settings").performClick()
    }

    @Test fun marcaAplicadoYPackAsociadoSeActualizanAlAplicarTema() {
        resetTemas()
        try {
            NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            openSettingsTemas()
            composeRule.onNodeWithTag("nexo-tema-card-noche_calida").performClick()
            composeRule.onNodeWithTag("appearance-apply-themes").assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == NexoTema.NOCHE_CALIDA.id }
            assertEquals(NexoTema.NOCHE_CALIDA.iconPack, NexoTemasStore.selectedIconPack(ctx))
            composeRule.onNodeWithTag("close-nexo-settings").performClick()
        } finally { resetTemas() }
    }

    @Test fun preseleccionarTemaYCerrarXNoAplicaNiMueveLayout() {
        resetTemas()
        try {
            NexoTemasStore.applyTheme(ctx, NexoTema.AMANECER)
            val themeBefore = NexoTemasStore.selectedThemeId(ctx); val packBefore = NexoTemasStore.selectedIconPack(ctx); val homeBefore = snapshotHome()
            openSettingsTemas(); openPreview("esmalte")
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx)); assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx)); assertEquals(homeBefore, snapshotHome())
            composeRule.onNodeWithTag("appearance-sheet-close-themes").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx)); assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx)); assertEquals(homeBefore, snapshotHome())
        } finally { resetTemas() }
    }

    @Test fun volverAtrasDescartaPreseleccionDeTema() {
        resetTemas()
        try {
            NexoTemasStore.applyTheme(ctx, NexoTema.ESMALTE)
            val themeBefore = NexoTemasStore.selectedThemeId(ctx); val packBefore = NexoTemasStore.selectedIconPack(ctx)
            openSettingsTemas(); openPreview("marino_profundo")
            composeRule.activityRule.scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx)); assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx))
        } finally { resetTemas() }
    }

    @Test fun cerrarHojaConXNoCambiaTemaPackLayoutNiWidgets() {
        val names = listOf("nexo_temas", "nexo_icon_settings", "nexo_home", "nexo_personalization", "nexo_widgets", "nexo")
        fun snapshot() = names.associateWith { ctx.getSharedPreferences(it, 0).all.toMap() }
        val original = snapshot()
        try {
            resetTemas(); NexoTemasStore.applyTheme(ctx, NexoTema.NOCHE_CALIDA); NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            val before = snapshot(); val widgets = composeRule.activity.hostedWidgetIds.toList()
            openSettingsTemas(); openPreview("amanecer")
            composeRule.onNodeWithTag("appearance-apply-themes").assertIsEnabled(); assertEquals(before, snapshot())
            composeRule.onNodeWithTag("appearance-sheet-close-themes").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
            assertEquals(before, snapshot()); assertEquals(widgets, composeRule.activity.hostedWidgetIds.toList())
        } finally {
            names.forEach { name -> val prefs=ctx.getSharedPreferences(name,0); prefs.edit().clear().commit(); prefs.edit().also { e -> original[name].orEmpty().forEach { (k,v) -> when(v) { is String->e.putString(k,v); is Boolean->e.putBoolean(k,v); is Int->e.putInt(k,v); is Long->e.putLong(k,v); is Float->e.putFloat(k,v); is Set<*>->e.putStringSet(k,v.filterIsInstance<String>().toSet()) } } }.commit() }
        }
    }

    @Test fun aplicarTemaDesdeLaHojaActualizaTemaYPackAsociado() {
        val names = listOf(NexoTemasStore.PREFS, "nexo_icon_settings")
        val original = names.associateWith { ctx.getSharedPreferences(it, 0).all.toMap() }
        try {
            resetTemas(); NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            openSettingsTemas(); openPreview("amanecer")
            assertEquals("Preseleccionar no escribe", NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))
            composeRule.onNodeWithTag("appearance-apply-themes").performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == NexoTema.AMANECER.id }
            assertEquals(NexoTema.AMANECER.iconPack, NexoTemasStore.selectedIconPack(ctx))
            composeRule.onNodeWithTag("close-nexo-settings").performClick()
        } finally { names.forEach { name -> val prefs=ctx.getSharedPreferences(name,0); prefs.edit().clear().commit(); prefs.edit().also { e -> original[name].orEmpty().forEach { (k,v) -> when(v) { is String->e.putString(k,v); is Boolean->e.putBoolean(k,v); is Int->e.putInt(k,v); is Long->e.putLong(k,v); is Float->e.putFloat(k,v); is Set<*>->e.putStringSet(k,v.filterIsInstance<String>().toSet()) } } }.commit() } }
    }

}
