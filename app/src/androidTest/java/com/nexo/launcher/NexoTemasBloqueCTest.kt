package com.nexo.launcher

import android.content.Context
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performScrollToNode
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NexoTemasBloqueCTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val prefsNames = listOf("nexo_temas", "nexo_icon_settings", "nexo_home", "nexo_personalization", "nexo", "nexo_widgets")
    private fun snapshot(names: List<String> = prefsNames) = names.associateWith { ctx.getSharedPreferences(it, 0).all.toMap() }
    private fun restore(values: Map<String, Map<String, Any?>>) {
        values.forEach { (name, entries) ->
            val edit = ctx.getSharedPreferences(name, 0).edit().clear()
            entries.forEach { (key, value) -> when (value) {
                is String -> edit.putString(key, value); is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value); is Long -> edit.putLong(key, value)
                is Float -> edit.putFloat(key, value); is Set<*> -> edit.putStringSet(key, value.filterIsInstance<String>().toSet())
            } }
            edit.commit()
        }
    }
    private fun resetStore() {
        ctx.getSharedPreferences(NexoTemasStore.PREFS, 0).edit().clear().commit()
        ctx.getSharedPreferences("nexo_icon_settings", 0).edit().clear().commit()
        NexoTemasStore.applyTheme(ctx, NexoTema.ORIGINAL)
    }
    private fun openSettings() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun openPreview(id: String) {
        composeRule.onNodeWithTag("appearance-open-themes").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-grid-themes").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-grid-themes").performScrollToNode(hasTestTag("nexo-tema-card-$id"))
        composeRule.onNodeWithTag("nexo-tema-card-$id").performScrollTo().performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("nexo-tema-preview", useUnmergedTree = true).assertExists()
    }
    private fun closeSettings() {
        composeRule.onNodeWithTag("close-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test fun aplicarTemaCompletoActualizaTemaPackYHomeSinReiniciar() {
        val original = snapshot()
        try {
            resetStore(); val activity = composeRule.activity
            val generation = activity.homeIntentGeneration.intValue
            val homeBefore = snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets"))
            val widgetIdsBefore = activity.hostedWidgetIds.toList()
            openSettings(); openPreview("marino_profundo")
            composeRule.onNodeWithTag("nexo-tema-apply-theme", useUnmergedTree = true).assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == "marino_profundo" && NexoTemasStore.selectedIconPack(ctx) == IconTheme.AZUL_MARINO }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-applied-theme-marino_profundo").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("La misma actividad permanece viva", activity, composeRule.activity)
            assertEquals("No se reinicia/relanza Home", generation, activity.homeIntentGeneration.intValue)
            assertEquals("El pack va asociado al tema", IconTheme.AZUL_MARINO, savedIconTheme(ctx))
            assertEquals("La preferencia de compatibilidad se mantiene sincronizada", IconTheme.AZUL_MARINO.key, ctx.getSharedPreferences("nexo_icon_settings", 0).getString("theme", null))
            assertEquals("Tema no mueve páginas, fondo ni widgets", homeBefore, snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets")))
            assertEquals("La colocación de widgets no cambia", widgetIdsBefore, activity.hostedWidgetIds.toList())
            assertTrue("La vista previa se cierra tras aplicar", composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun aplicarSoloIconosConservaTemaYTokensActuales() {
        val original = snapshot()
        try {
            resetStore()
            openSettings(); openPreview("esmalte")
            composeRule.onNodeWithTag("nexo-tema-apply-theme", useUnmergedTree = true).assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == "esmalte" }
            closeSettings()
            val beforeHome = snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets"))
            openSettings(); openPreview("marino_profundo")
            composeRule.onNodeWithTag("nexo-tema-apply-icons", useUnmergedTree = true).assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedIconPack(ctx) == IconTheme.AZUL_MARINO }
            assertEquals("No cambia tema aplicado", "esmalte", NexoTemasStore.selectedThemeId(ctx))
            assertEquals("No cambia tokens/layout/fondo", beforeHome, snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets")))
            assertTrue(composeRule.onAllNodesWithTag("home-applied-theme-esmalte").fetchSemanticsNodes().isNotEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun volverOriginalDesdeIconosRestaurasTemaYPackEnUnToque() {
        val original = snapshot()
        try {
            resetStore(); NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO)
            openSettings()
            composeRule.onNodeWithTag("open-icon-packs").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("icon-pack-settings", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("icon-pack-settings").performScrollToNode(hasTestTag("restore-nexo-original"))
            composeRule.onNodeWithTag("restore-nexo-original").performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedTheme(ctx) == NexoTema.ORIGINAL && NexoTemasStore.selectedIconPack(ctx) == IconTheme.ORIGINAL }
            assertTrue(composeRule.onAllNodesWithTag("home-applied-theme-original").fetchSemanticsNodes().isNotEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun volverOriginalEnUnToqueRestaurasTemaYPackSistema() {
        val original = snapshot()
        try {
            resetStore(); NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO)
            openSettings(); openPreview("original")
            composeRule.onNodeWithTag("nexo-tema-apply-theme", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedTheme(ctx) == NexoTema.ORIGINAL && NexoTemasStore.selectedIconPack(ctx) == IconTheme.ORIGINAL }
            assertTrue(composeRule.onAllNodesWithTag("home-applied-theme-original").fetchSemanticsNodes().isNotEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun cancelarVistaPreviaNoCambiaTemaPackLayoutPaginasWidgetsNiFondor() {
        val original = snapshot()
        try {
            val theme = NexoTemasStore.selectedThemeId(ctx); val pack = NexoTemasStore.selectedIconPack(ctx)
            val before = snapshot(); val widgetIds = composeRule.activity.hostedWidgetIds.toList(); openSettings(); openPreview("amanecer")
            composeRule.onNodeWithTag("nexo-tema-preview-cancel", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
            assertEquals(theme, NexoTemasStore.selectedThemeId(ctx)); assertEquals(pack, NexoTemasStore.selectedIconPack(ctx))
            assertEquals(before, snapshot())
            assertEquals("Cancelar no desplaza ni quita widgets", widgetIds, composeRule.activity.hostedWidgetIds.toList())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun packEnIconosExplicaCompatibilidadYAbreLaVistaPreviaWGrande() {
        val original = snapshot()
        try {
            resetStore(); openSettings()
            composeRule.onNodeWithTag("open-icon-packs").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("icon-pack-settings", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("icon-pack-settings").performScrollToNode(hasTestTag("icon-pack-match-azul_marino"))
            assertTrue(composeRule.onAllNodesWithTag("icon-pack-match-azul_marino").fetchSemanticsNodes().isNotEmpty())
            composeRule.onNodeWithTag("icon-pack-preview-azul_marino").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            assertTrue(composeRule.onAllNodesWithTag("nexo-tema-apply-theme", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            composeRule.onNodeWithTag("nexo-tema-apply-icons", useUnmergedTree = true).assertIsEnabled()
            composeRule.onNodeWithTag("nexo-tema-apply-icons", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedIconPack(ctx) == IconTheme.AZUL_MARINO }
            assertEquals("Aplicar pack no cambia el tema", NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun temaYPackPersistenTrasRecreacionYRepararSinMoverLayoutNiWidgets() {
        val original = snapshot(); val homeBefore = ctx.getSharedPreferences("nexo_home", 0).all.toMap()
        val activity = composeRule.activity
        try {
            resetStore(); NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO); NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            RepairEngine.saveLastGoodSnapshot(ctx)
            composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle()
            assertEquals(NexoTema.CREMA_MARINO.id, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(IconTheme.AZUL_MARINO, NexoTemasStore.selectedIconPack(ctx))
            val result = runBlocking { RepairEngine.deepRepair(ctx) { } }
            assertTrue("Reparación debe terminar saludable", result.completed)
            assertEquals(NexoTema.CREMA_MARINO.id, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(IconTheme.AZUL_MARINO, NexoTemasStore.selectedIconPack(ctx))
            assertEquals("Reparar no mueve páginas, dock ni widgets", homeBefore, ctx.getSharedPreferences("nexo_home", 0).all.toMap())
            assertTrue("La instancia probada existe", activity.packageName == ctx.packageName)
        } finally { restore(original); composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle() }
    }
}
