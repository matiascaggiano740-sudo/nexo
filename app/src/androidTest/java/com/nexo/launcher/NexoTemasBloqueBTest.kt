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
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("settings-content", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("nexo-temas-grid"))
        composeRule.onNodeWithTag("nexo-temas-grid").assertExists()
    }

    private fun openPreview(temaId: String) {
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("nexo-tema-card-$temaId"))
        composeRule.onNodeWithTag("nexo-tema-card-$temaId").performScrollTo().performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("nexo-tema-preview", useUnmergedTree = true).assertExists()
    }

    @Test fun ordenYCorrespondenciaTemaPackDeLasSeisTarjetas() {
        val models = nexoTemaCardModels("original")
        assertEquals(6, models.size)
        assertEquals(
            listOf(
                "original" to "Sistema",
                "amanecer" to "Vidrio Blanco",
                "noche_calida" to "Vidrio Negro",
                "esmalte" to "Esmalte Azul",
                "marino_profundo" to "Azul Marino",
                "crema_marino" to "Crema Marino"
            ),
            models.map { it.tema.id to it.packTitulo }
        )
        assertEquals(NexoTema.ORIGINAL, models[0].tema)
        assertEquals(NexoTema.AMANECER, models[1].tema)
        assertEquals(NexoTema.NOCHE_CALIDA, models[2].tema)
        assertEquals(NexoTema.ESMALTE, models[3].tema)
        assertEquals(NexoTema.MARINO_PROFUNDO, models[4].tema)
        assertEquals(NexoTema.CREMA_MARINO, models[5].tema)

        resetTemas()
        try {
            openSettingsTemas()
            // Las seis tarjetas existen en pantalla con su nombre visible.
            composeRule.onNodeWithTag("nexo-tema-card-original").assertExists()
            composeRule.onNodeWithTag("nexo-tema-card-amanecer").assertExists()
            composeRule.onNodeWithTag("nexo-tema-card-noche_calida", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-card-esmalte").assertExists()
            composeRule.onNodeWithTag("nexo-tema-card-marino_profundo").assertExists()
            composeRule.onNodeWithTag("nexo-tema-card-crema_marino").assertExists()
            composeRule.onNodeWithTag("nexo-tema-name-original", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-pack-original", useUnmergedTree = true).assertExists()
        } finally {
            resetTemas()
        }
    }

    @Test fun marcaAplicadoSigueASelectedThemeIdAunqueElPackSeaOtro() {
        // Modelo: aplicado depende solo de selectedThemeId.
        val models = nexoTemaCardModels(NexoTema.NOCHE_CALIDA.id)
        assertEquals(listOf(false, false, true, false, false, false), models.map { it.aplicado })

        resetTemas()
        try {
            // Tema aplicado Noche Cálida, pero pack actual distinto (Azul Marino).
            NexoTemasStore.applyTheme(ctx, NexoTema.NOCHE_CALIDA)
            NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            assertEquals(NexoTema.NOCHE_CALIDA, NexoTemasStore.selectedTheme(ctx))
            assertEquals(IconTheme.AZUL_MARINO, NexoTemasStore.selectedIconPack(ctx))

            openSettingsTemas()
            // La tilde queda en Noche Cálida, no en el tema del pack actual (Marino Profundo).
            composeRule.onNodeWithTag("nexo-tema-applied-noche_calida", useUnmergedTree = true).assertExists()
            composeRule.onAllNodesWithTag("nexo-tema-applied-marino_profundo", useUnmergedTree = true).assertCountEquals(0)
            composeRule.onAllNodesWithTag("nexo-tema-applied-amanecer", useUnmergedTree = true).assertCountEquals(0)
            // Accesibilidad: nombre, pack y estado aplicado en la descripción de la tarjeta.
            val node = composeRule.onNodeWithTag("nexo-tema-card-noche_calida", useUnmergedTree = true)
                .fetchSemanticsNode()
            val desc = node.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription]
                .joinToString(" ")
            assertTrue("La descripción debe nombrar el tema, el pack y el estado aplicado: $desc",
                desc.contains("Vidrio Negro"))
            assertTrue(desc.contains("aplicado"))
            assertTrue(desc.contains("Noche"))
        } finally {
            resetTemas()
        }
    }

    @Test fun abrirVistaPreviaYCancelarNoModificaTemaPackNiLayout() {
        resetTemas()
        try {
            NexoTemasStore.applyTheme(ctx, NexoTema.AMANECER)
            val themeBefore = NexoTemasStore.selectedThemeId(ctx)
            val packBefore = NexoTemasStore.selectedIconPack(ctx)
            val homeBefore = snapshotHome()

            openSettingsTemas()
            openPreview("esmalte")
            composeRule.onNodeWithTag("nexo-tema-preview-home-surface", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-preview-actions", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-apply-theme", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-apply-icons", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-preview-cancel", useUnmergedTree = true).assertExists()

            composeRule.onNodeWithTag("nexo-tema-preview-cancel", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx))
            assertEquals(homeBefore, snapshotHome())
        } finally {
            resetTemas()
        }
    }

    @Test fun volverAtrasCierraLaVistaPreviaSinGuardar() {
        resetTemas()
        try {
            NexoTemasStore.applyTheme(ctx, NexoTema.ESMALTE)
            val themeBefore = NexoTemasStore.selectedThemeId(ctx)
            val packBefore = NexoTemasStore.selectedIconPack(ctx)
            val homeBefore = snapshotHome()

            openSettingsTemas()
            openPreview("marino_profundo")
            composeRule.activityRule.scenario.onActivity { activity ->
                activity.onBackPressedDispatcher.onBackPressed()
            }
            composeRule.waitForIdle()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx))
            assertEquals(homeBefore, snapshotHome())
        } finally {
            resetTemas()
        }
    }

    @Test fun tocarFueraCierraSinCambiarTemaPackLayoutWidgetsNiConfiguracion() {
        val names = listOf("nexo_temas", "nexo_icon_settings", "nexo_home", "nexo_personalization", "nexo_widgets", "nexo")
        fun snapshot() = names.associateWith { ctx.getSharedPreferences(it, 0).all.toMap() }
        val original = snapshot()
        try {
            resetTemas()
            NexoTemasStore.applyTheme(ctx, NexoTema.NOCHE_CALIDA)
            NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            val before = snapshot(); val themeBefore = NexoTemasStore.selectedThemeId(ctx); val packBefore = NexoTemasStore.selectedIconPack(ctx)
            val widgetIdsBefore = composeRule.activity.hostedWidgetIds.toList()
            openSettingsTemas(); openPreview("amanecer")
            composeRule.onNodeWithTag("nexo-tema-apply-theme", useUnmergedTree = true).assertExists().assertIsEnabled()
            composeRule.onNodeWithTag("nexo-tema-apply-icons", useUnmergedTree = true).assertExists().assertIsEnabled()
            assertEquals(before, snapshot())
            composeRule.onNodeWithTag("nexo-tema-preview", useUnmergedTree = true).performTouchInput { click(androidx.compose.ui.geometry.Offset(2f, 2f)) }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isEmpty() }
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx)); assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx)); assertEquals(before, snapshot())
            assertEquals("Cerrar preview no cambia IDs/celdas de widgets", widgetIdsBefore, composeRule.activity.hostedWidgetIds.toList())
        } finally {
            names.forEach { name ->
                val prefs = ctx.getSharedPreferences(name, 0); prefs.edit().clear().commit()
                prefs.edit().also { editor -> original[name].orEmpty().forEach { (key,value) -> when(value) {
                    is String -> editor.putString(key,value); is Boolean -> editor.putBoolean(key,value); is Int -> editor.putInt(key,value); is Long -> editor.putLong(key,value); is Float -> editor.putFloat(key,value); is Set<*> -> editor.putStringSet(key,value.filterIsInstance<String>().toSet())
                } } }.commit()
            }
        }
    }

    @Test fun alternarHomeCajonEnVistaPrevia() {
        resetTemas()
        try {
            NexoTemasStore.applyTheme(ctx, NexoTema.ORIGINAL)
            val themeBefore = NexoTemasStore.selectedThemeId(ctx)
            val packBefore = NexoTemasStore.selectedIconPack(ctx)
            val homeBefore = snapshotHome()

            openSettingsTemas()
            openPreview("amanecer")
            // Arranca en Home.
            composeRule.onNodeWithTag("nexo-tema-preview-home-surface", useUnmergedTree = true).assertExists()
            composeRule.onAllNodesWithTag("nexo-tema-preview-drawer-surface", useUnmergedTree = true).assertCountEquals(0)
            composeRule.onNodeWithTag("nexo-tema-preview-header", useUnmergedTree = true).assertExists()
            composeRule.onNodeWithTag("nexo-tema-preview-grid", useUnmergedTree = true).assertExists()

            // Alterna a Cajón.
            composeRule.onNodeWithTag("nexo-tema-preview-drawer", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("nexo-tema-preview-drawer-surface", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("nexo-tema-preview-drawer-surface", useUnmergedTree = true).assertExists()
            composeRule.onAllNodesWithTag("nexo-tema-preview-home-surface", useUnmergedTree = true).assertCountEquals(0)
            composeRule.onNodeWithTag("nexo-tema-preview-drawer-title", useUnmergedTree = true).assertExists()

            // Vuelve a Home.
            composeRule.onNodeWithTag("nexo-tema-preview-home", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("nexo-tema-preview-home-surface", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("nexo-tema-preview-cancel", useUnmergedTree = true).performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("nexo-tema-preview", useUnmergedTree = true).fetchSemanticsNodes().isEmpty()
            }
            assertEquals(themeBefore, NexoTemasStore.selectedThemeId(ctx))
            assertEquals(packBefore, NexoTemasStore.selectedIconPack(ctx))
            assertEquals(homeBefore, snapshotHome())
        } finally {
            resetTemas()
        }
    }
}
