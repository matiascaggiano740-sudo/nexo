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
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class NexoTemasBloqueCTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()
    private val ctx: Context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private val prefsNames = listOf("nexo_temas", "nexo_icon_settings", "nexo_icon_selector", "nexo_home", "nexo_personalization", "nexo", "nexo_widgets")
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
        ctx.getSharedPreferences("nexo_icon_selector", 0).edit().clear().commit()
        NexoTemasStore.applyTheme(ctx, NexoTema.ORIGINAL)
    }
    private fun openSettings() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun openThemes() {
        composeRule.onNodeWithTag("appearance-open-themes").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun selectTheme(id: String) {
        composeRule.onNodeWithTag("appearance-grid-themes").performScrollToNode(hasTestTag("nexo-tema-card-$id"))
        composeRule.onNodeWithTag("nexo-tema-card-$id").performScrollTo().performClick()
    }
    private fun applyTheme(id: String) {
        selectTheme(id)
        composeRule.onNodeWithTag("appearance-apply-themes").assertIsEnabled().performClick()
    }
    private fun waitForIconSelectorCatalog() {
        composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("icon-selector-loaded-settings").fetchSemanticsNodes().isNotEmpty() }
    }
    private fun openIcons() {
        composeRule.onNodeWithTag("appearance-open-icons").performClick()
        waitForIconSelectorCatalog()
    }
    private fun scrollToIconEntry(entryId: String, actionTag: String) {
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("unified-icon-entry-$entryId"))
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag(actionTag))
        composeRule.onNodeWithTag(actionTag).assertExists()
        composeRule.onNodeWithTag(actionTag).performScrollTo()
        composeRule.onNodeWithTag(actionTag).performScrollTo()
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
            openSettings(); openThemes(); applyTheme("esmalte")
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == "esmalte" && NexoTemasStore.selectedIconPack(ctx) == IconTheme.ENAMEL_BLUE }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-applied-theme-esmalte").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("La misma actividad permanece viva", activity, composeRule.activity)
            assertEquals("No se reinicia/relanza Home", generation, activity.homeIntentGeneration.intValue)
            assertEquals("El pack va asociado al tema", IconTheme.ENAMEL_BLUE, savedIconTheme(ctx))
            assertEquals("La preferencia de compatibilidad se mantiene sincronizada", IconTheme.ENAMEL_BLUE.key, ctx.getSharedPreferences("nexo_icon_settings", 0).getString("theme", null))
            assertEquals("Tema no mueve páginas, fondo ni widgets", homeBefore, snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets")))
            assertEquals("La colocación de widgets no cambia", widgetIdsBefore, activity.hostedWidgetIds.toList())
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
            assertTrue("La hoja de temas se cierra tras aplicar", composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun aplicarSoloIconosConservaTemaYTokensActuales() {
        val original = snapshot()
        try {
            resetStore()
            openSettings(); openThemes(); applyTheme("esmalte")
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == "esmalte" }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
            closeSettings()
            val beforeHome = snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets"))
            openSettings(); openIcons()
            val fixture = InstrumentationRegistry.getInstrumentation().context.packageName
            val adwEntry = "adw:$fixture"
            scrollToIconEntry(adwEntry, "icon-entry-select-settings-$adwEntry")
            composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").assertExists().assertIsEnabled().performClick()
            composeRule.onNodeWithTag("icon-selector-apply-settings").assertExists().assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-settings").fetchSemanticsNodes().isEmpty() }
            composeRule.waitUntil(5_000) { IconSelectorStore.selectedAdwPackage(ctx) == fixture }
            assertEquals("No cambia tema aplicado", "esmalte", NexoTemasStore.selectedThemeId(ctx))
            assertEquals("No cambia tokens/layout/fondo", beforeHome, snapshot(listOf("nexo_home", "nexo_personalization", "nexo", "nexo_widgets")))
            assertTrue(composeRule.onAllNodesWithTag("home-applied-theme-esmalte").fetchSemanticsNodes().isNotEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun selectorDeIconosNuncaInfiereNiModificaLaPaletaNexo() {
        val original = snapshot()
        try {
            resetStore()
            val themes = ctx.getSharedPreferences(NexoTemasStore.PREFS, 0)
            val legacy = ctx.getSharedPreferences("nexo_icon_settings", 0)
            // Simula una instalación antigua donde solo quedó el key del pack Blanco.
            themes.edit().clear().commit()
            legacy.edit().clear().putString("theme", IconTheme.GLASS_WHITE.key).commit()
            assertEquals("Una preferencia legacy de icono no elige Amanecer", NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))
            assertTrue(IconSelectorStore.selectEmbedded(ctx, EmbeddedIconStyle.WHITE_GLASS, IconTheme.GLASS_WHITE))
            assertEquals(NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(NexoTema.ORIGINAL.tokens, NexoTema.porId(NexoTemasStore.selectedThemeId(ctx)).tokens)

            NexoTemasStore.applyTheme(ctx, NexoTema.ORIGINAL)
            val iconSelections = listOf(
                EmbeddedIconStyle.WHITE_GLASS to IconTheme.GLASS_WHITE,
                EmbeddedIconStyle.DARK_GLASS to IconTheme.GLASS_DARK,
                EmbeddedIconStyle.ENAMEL_BLUE to IconTheme.ENAMEL_BLUE,
                EmbeddedIconStyle.WHITE_GLASS to IconTheme.GLASS_WHITE,
            )
            iconSelections.forEach { (style, pack) ->
                assertTrue("$style selection succeeds", IconSelectorStore.selectEmbedded(ctx, style, pack))
                assertEquals("Pack $style leaves Original palette intact", NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))
                assertEquals(NexoTema.ORIGINAL.tokens, NexoTema.porId(NexoTemasStore.selectedThemeId(ctx)).tokens)
            }
            assertTrue("Selecting Original icons succeeds", IconSelectorStore.selectSystem(ctx))
            assertEquals("Original icons also leave palette intact", NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))

            NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO)
            val configuredTheme = NexoTemasStore.selectedThemeId(ctx)
            val configuredTokens = NexoTema.porId(configuredTheme).tokens
            iconSelections.forEach { (style, pack) ->
                assertTrue("$style selection succeeds with an existing palette", IconSelectorStore.selectEmbedded(ctx, style, pack))
                assertEquals("Pack $style preserves existing palette", configuredTheme, NexoTemasStore.selectedThemeId(ctx))
                assertEquals(configuredTokens, NexoTema.porId(NexoTemasStore.selectedThemeId(ctx)).tokens)
            }
            assertTrue(IconSelectorStore.selectSystem(ctx))
            assertEquals("Original icons preserve the configured palette", configuredTheme, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(configuredTokens, NexoTema.porId(NexoTemasStore.selectedThemeId(ctx)).tokens)
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun volverOriginalDesdeIconosRestaurasTemaYPackEnUnToque() {
        val original = snapshot()
        try {
            resetStore(); NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO)
            openSettings(); openIcons()
            scrollToIconEntry("system", "icon-entry-select-settings-system")
            composeRule.onNodeWithTag("icon-entry-select-settings-system").performClick()
            composeRule.onNodeWithTag("icon-selector-apply-settings").assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-settings").fetchSemanticsNodes().isEmpty() }
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedTheme(ctx) == NexoTema.ORIGINAL && NexoTemasStore.selectedIconPack(ctx) == IconTheme.ORIGINAL }
            assertTrue(composeRule.onAllNodesWithTag("home-applied-theme-original").fetchSemanticsNodes().isNotEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun volverOriginalEnUnToqueRestaurasTemaYPackSistema() {
        val original = snapshot()
        try {
            resetStore(); NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO)
            openSettings(); openThemes(); applyTheme("original")
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedTheme(ctx) == NexoTema.ORIGINAL && NexoTemasStore.selectedIconPack(ctx) == IconTheme.ORIGINAL }
            assertTrue(composeRule.onAllNodesWithTag("home-applied-theme-original").fetchSemanticsNodes().isNotEmpty())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun cancelarVistaPreviaNoCambiaTemaPackLayoutPaginasWidgetsNiFondor() {
        val original = snapshot()
        try {
            val theme = NexoTemasStore.selectedThemeId(ctx); val pack = NexoTemasStore.selectedIconPack(ctx)
            val before = snapshot(); val widgetIds = composeRule.activity.hostedWidgetIds.toList(); openSettings(); openThemes(); selectTheme("amanecer")
            composeRule.onNodeWithTag("appearance-sheet-close-themes").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
            assertEquals(theme, NexoTemasStore.selectedThemeId(ctx)); assertEquals(pack, NexoTemasStore.selectedIconPack(ctx))
            assertEquals(before, snapshot())
            assertEquals("Cancelar no desplaza ni quita widgets", widgetIds, composeRule.activity.hostedWidgetIds.toList())
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun packAdwInstaladoSeMuestraYAplicaSinCambiarTema() {
        val original = snapshot()
        try {
            resetStore(); openSettings(); openIcons()
            val fixture = InstrumentationRegistry.getInstrumentation().context.packageName
            val adwEntry = "adw:$fixture"
            composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("unified-icon-entry-$adwEntry"))
            assertTrue(composeRule.onAllNodesWithTag("icon-entry-title-$adwEntry").fetchSemanticsNodes().isNotEmpty())
            scrollToIconEntry(adwEntry, "icon-entry-select-settings-$adwEntry")
            composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").assertExists().assertIsEnabled().performClick()
            composeRule.onNodeWithTag("icon-selector-apply-settings").assertExists().assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-settings").fetchSemanticsNodes().isEmpty() }
            composeRule.waitUntil(5_000) { IconSelectorStore.selectedAdwPackage(ctx) == fixture }
            assertEquals("Aplicar pack no cambia el tema", NexoTema.ORIGINAL.id, NexoTemasStore.selectedThemeId(ctx))
            closeSettings()
        } finally { restore(original); composeRule.activityRule.scenario.recreate() }
    }

    @Test fun temaYPackPersistenTrasRecreacionYRepararSinMoverLayoutNiWidgets() {
        val original = snapshot(); val homeBefore = ctx.getSharedPreferences("nexo_home", 0).all.toMap()
        val activity = composeRule.activity
        try {
            resetStore(); NexoTemasStore.applyTheme(ctx, NexoTema.AMANECER); NexoTemasStore.applyIconPackOnly(ctx, IconTheme.GLASS_DARK)
            RepairEngine.saveLastGoodSnapshot(ctx)
            composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle()
            assertEquals(NexoTema.AMANECER.id, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(IconTheme.GLASS_DARK, NexoTemasStore.selectedIconPack(ctx))
            val result = runBlocking { RepairEngine.deepRepair(ctx) { } }
            assertTrue("Reparación debe terminar saludable", result.completed)
            assertEquals(NexoTema.AMANECER.id, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(IconTheme.GLASS_DARK, NexoTemasStore.selectedIconPack(ctx))
            assertEquals("Reparar no mueve páginas, dock ni widgets", homeBefore, ctx.getSharedPreferences("nexo_home", 0).all.toMap())
            assertTrue("La instancia probada existe", activity.packageName == ctx.packageName)
        } finally { restore(original); composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle() }
    }
}
