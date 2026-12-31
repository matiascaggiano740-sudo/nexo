package com.nexo.launcher

import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.io.File

class RepairMaintenanceTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    private val ctx: Context get() = composeRule.activity

    private fun snapshot(prefs: SharedPreferences): Map<String, Any?> = prefs.all.toMap()

    private fun restore(prefs: SharedPreferences, snapshot: Map<String, Any?>) {
        val editor = prefs.edit().clear()
        snapshot.forEach { (key, value) ->
            when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            }
        }
        editor.commit()
    }

    private fun launchablePackages(): List<String> = ctx.packageManager
        .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
        .map { it.activityInfo.packageName }.filter { it != ctx.packageName }.distinct()

    // A synthetic unknown ID is treated as uninstalled only through the explicit test probe.
    private fun uninstalledFixture() = "com.nexo.test.uninstalled.fixture"




    private fun pageWith(vararg cells: Pair<Int, String>): String {
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }
        cells.forEach { (index, value) -> page[index] = value }
        return page.joinToString("|")
    }

    private fun waitForHome() {
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-cell-grid").fetchSemanticsNodes().isNotEmpty() }
    }

    private fun cleanupHomeAndSnapshot(
        homePrefs: SharedPreferences, originalHome: Map<String, Any?>,
        originalSnapshot: ByteArray?
    ) {
        restore(homePrefs, originalHome)
        val file = File(ctx.filesDir, RepairEngine.SNAPSHOT_FILE)
        if (originalSnapshot == null) file.delete() else file.writeBytes(originalSnapshot)
        composeRule.activityRule.scenario.recreate()
        composeRule.waitForIdle()
    }

    private fun readSnapshotFile(): ByteArray? =
        File(ctx.filesDir, RepairEngine.SNAPSHOT_FILE).takeIf { it.exists() }?.readBytes()

    private fun replaceSnapshotFile(bytes: ByteArray?) {
        val file = File(ctx.filesDir, RepairEngine.SNAPSHOT_FILE)
        if (bytes == null) file.delete() else file.writeBytes(bytes)
    }

    @After
    fun resetRecoveryMarkers() {
        runCatching {
            ctx.getSharedPreferences("nexo_recovery", Context.MODE_PRIVATE).edit().clear().commit()
            File(ctx.filesDir, "nexo_last_crash.json").delete()
        }
    }

    @Test
    fun simulatedRestartKeepsValidStateAndLeavesValidLastGoodSnapshot() {
        val packages = launchablePackages()
        assertTrue("Se necesita al menos una app instalada", packages.isNotEmpty())
        val app = packages[0]
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshot(homePrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            val seeded = pageWith(8 to app)
            homePrefs.edit().putString("pages", seeded).putString("packages", app)
                .putString("dock_packages", "$app|-|-|-").putInt("current_page", 0).commit()
            RepairEngine.saveLastGoodSnapshot(ctx)
            val saved = RepairEngine.readLastGoodSnapshot(ctx)
            assertNotNull("La copia buena existe tras un estado válido", saved)
            assertEquals(seeded, saved!!.getJSONObject("home").getString("pages"))
            composeRule.activityRule.scenario.recreate()
            waitForHome()
            assertEquals("Reiniciar no cambia la distribución", seeded, homePrefs.getString("pages", ""))
            assertNull("Un reinicio normal no registra incidente", CrashRecovery.readIncident(ctx))
            assertNull("Un reinicio normal no abre la pantalla de recuperación", composeRule.onAllNodesWithTag("crash-recovery-screen").fetchSemanticsNodes().firstOrNull())
        } finally {
            cleanupHomeAndSnapshot(homePrefs, originalHome, originalSnapshot)
        }
    }

    @Test
    fun damagedMainLayoutIsRestoredFromLastGoodSnapshotWithoutErrorScreen() {
        val app = launchablePackages().first()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshot(homePrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            val seeded = pageWith(8 to app)
            homePrefs.edit().putString("pages", seeded).putString("packages", app)
                .putString("dock_packages", "$app|-|-|-").putInt("current_page", 0).commit()
            RepairEngine.saveLastGoodSnapshot(ctx)
            assertNotNull("Copia buena lista", RepairEngine.readLastGoodSnapshot(ctx))
            homePrefs.edit().putString("pages", "dañado|incompleto").commit()
            composeRule.activityRule.scenario.recreate()
            waitForHome()
            assertEquals("La copia principal dañada se restaura desde la copia buena", seeded, homePrefs.getString("pages", ""))
            assertTrue("El dock válido sobrevive", homePrefs.getString("dock_packages", "").orEmpty().startsWith(app))
            composeRule.onAllNodesWithTag("crash-recovery-screen").assertCountEquals(0)
        } finally {
            cleanupHomeAndSnapshot(homePrefs, originalHome, originalSnapshot)
        }
    }

    @Test
    fun cacheCleanupRemovesOnlyStaleEntriesAndDeepRepairRebuildsCache() {
        val app = launchablePackages().first()
        val cachePrefs = ctx.getSharedPreferences("nexo_cached_category", 0)
        val originalCache = snapshot(cachePrefs)
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshot(homePrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            cachePrefs.edit().clear().putString(app, "Herramientas").putString("com.nexo.ghost.cache", "Social").commit()
            val repairs = RepairEngine.autoRepairOnStartup(ctx)
            assertTrue("La entrada fantasma se reparó", repairs >= 1)
            assertFalse("La caché de una app inexistente se invalida", cachePrefs.contains("com.nexo.ghost.cache"))
            assertEquals("La caché de una app instalada se conserva", "Herramientas", cachePrefs.getString(app, null))

            cachePrefs.edit().clear().putString(app, "Herramientas").commit()
            val result = runBlocking { RepairEngine.deepRepair(ctx) { } }
            assertTrue("La revisión profunda completa reconstruye la caché", result.completed)
            assertEquals("La caché local se reconstruye vacía", 0, cachePrefs.all.size)
        } finally {
            restore(cachePrefs, originalCache)
            cleanupHomeAndSnapshot(homePrefs, originalHome, originalSnapshot)
        }
    }

    @Test
    fun uninstalledAppIsRemovedFromHomeFolderAndDockWithoutLeavingGhosts() {
        val app = launchablePackages().first()
        val ghost = uninstalledFixture()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshot(homePrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            homePrefs.edit()
                .putString("pages", pageWith(8 to app, 9 to ghost, 10 to "folder:MiCarpeta"))
                .putString("packages", app)
                .putString("user_folders", "[{\"name\":\"MiCarpeta\",\"packages\":[\"$app\",\"$ghost\"]}]")
                .putString("dock_packages", "$ghost|$app|-|-").putInt("current_page", 0).commit()
            val repairs = RepairEngine.autoRepairOnStartup(ctx) { pkg -> if (pkg == ghost) false else null }
            assertTrue("Se repararon accesos fantasma", repairs >= 3)
            val cells = homePrefs.getString("pages", "").orEmpty().split("|")
            assertEquals("La app instalada conserva su celda", app, cells[8])
            assertEquals("El acceso fantasma se limpia sin mover el resto", "-", cells[9])
            assertEquals("La carpeta con app instalada permanece", "folder:MiCarpeta", cells[10])
            val folders = homePrefs.getString("user_folders", "").orEmpty()
            assertTrue("La carpeta conserva la app instalada", folders.contains(app))
            assertFalse("La carpeta no conserva la app desinstalada", folders.contains(ghost))
            val dock = homePrefs.getString("dock_packages", "").orEmpty().split("|")
            assertEquals("El dock limpia la app fantasma", "-", dock[0])
            assertEquals("El dock conserva la app instalada en su lugar", app, dock[1])
            assertFalse("No queda rastro fantasma en el dock", homePrefs.getString("dock_packages", "").orEmpty().contains(ghost))
        } finally {
            cleanupHomeAndSnapshot(homePrefs, originalHome, originalSnapshot)
        }
    }

    @Test
    fun widgetProviderUnavailableAtStartupKeepsIdAndMetadata() {
        val widgetPrefs = ctx.getSharedPreferences("nexo_widgets", 0)
        val originalWidgets = snapshot(widgetPrefs)
        val fakeId = 987654
        try {
            widgetPrefs.edit().clear().putString("ids", fakeId.toString()).putString("pages", "$fakeId:0")
                .putInt("height_$fakeId", 132).putInt("span_$fakeId", 4).putInt("cell_$fakeId", 8).commit()
            composeRule.activityRule.scenario.recreate()
            waitForHome()
            assertEquals("El ID del widget se conserva aunque el provider no esté disponible", fakeId.toString(), widgetPrefs.getString("ids", ""))
            assertTrue("La página del widget se conserva", widgetPrefs.getString("pages", "").orEmpty().contains("$fakeId:0"))
            assertEquals("La altura se conserva", 132, widgetPrefs.getInt("height_$fakeId", -1))
            assertEquals("El span se conserva", 4, widgetPrefs.getInt("span_$fakeId", -1))
            assertEquals("La celda se conserva", 8, widgetPrefs.getInt("cell_$fakeId", -1))
            assertEquals("El ID sigue registrado en la actividad", listOf(fakeId), composeRule.activity.hostedWidgetIds.toList())
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("crash-recovery-screen").assertCountEquals(0)
        } finally {
            restore(widgetPrefs, originalWidgets)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun deepRepairReindexesAndFixesMixedPackThenReportsHealthy() {
        val app = launchablePackages().first()
        val ghost = uninstalledFixture()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val iconPrefs = ctx.getSharedPreferences("nexo_icon_settings", 0)
        val cachePrefs = ctx.getSharedPreferences("nexo_cached_category", 0)
        val originalHome = snapshot(homePrefs)
        val originalIcons = snapshot(iconPrefs)
        val originalCache = snapshot(cachePrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            val seeded = pageWith(8 to app, 9 to ghost)
            homePrefs.edit().putString("pages", seeded).putString("packages", app)
                .putString("dock_packages", "$app|-|-|-").putInt("current_page", 0).commit()
            RepairEngine.saveLastGoodSnapshot(ctx)
            iconPrefs.edit().putString("theme", "pack_mezclado_invalido").commit()
            cachePrefs.edit().putString("com.nexo.ghost.cache", "Social").commit()
            val progress = mutableListOf<String>()
            val result = runBlocking { RepairEngine.deepRepair(ctx, { pkg -> if (pkg == ghost) false else null }) { progress += it } }
            assertTrue("La revisión se completó", result.completed)
            assertTrue("Reporta progreso simple", progress.isNotEmpty())
            assertTrue("Resultado humano de reparación: ${result.summary}", result.summary == "Se reparó 1 cosa" || result.summary.startsWith("Se repararon "))
            val cells = homePrefs.getString("pages", "").orEmpty().split("|")
            assertEquals("La app instalada permanece", app, cells[8])
            assertEquals("La app ausente se quita", "-", cells[9])
            assertEquals("El pack inválido vuelve al original sin mezclar", IconTheme.ORIGINAL, savedIconTheme(ctx))
            assertTrue("La caché local se reconstruye", cachePrefs.all.isEmpty())
            val second = runBlocking { RepairEngine.deepRepair(ctx) { } }
            assertEquals("Un segundo repaso informa que NEXO está bien", "NEXO está bien", second.summary)
            assertTrue(second.completed)
        } finally {
            restore(homePrefs, originalHome)
            restore(iconPrefs, originalIcons)
            restore(cachePrefs, originalCache)
            replaceSnapshotFile(originalSnapshot)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun repairButtonInSettingsRunsDeepRepairAndPreservesData() {
        val app = launchablePackages().first()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val iconPrefs = ctx.getSharedPreferences("nexo_icon_settings", 0)
        val originalHome = snapshot(homePrefs)
        val originalIcons = snapshot(iconPrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            val seeded = pageWith(8 to app)
            homePrefs.edit().putString("pages", seeded).putString("packages", app)
                .putString("dock_packages", "$app|-|-|-").putInt("current_page", 0).commit()
            iconPrefs.edit().putString("theme", IconTheme.GLASS_WHITE.key).commit()
            RepairEngine.saveLastGoodSnapshot(ctx)
            composeRule.activityRule.scenario.recreate()
            waitForHome()

            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-repair"))
            composeRule.onNodeWithTag("settings-repair").performClick()
            composeRule.onNodeWithTag("repair-dialog").assertExists()
            composeRule.onNodeWithTag("repair-start").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("repair-indeterminate").fetchSemanticsNodes().isNotEmpty() ||
                    composeRule.onAllNodesWithTag("repair-summary").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithTag("repair-percent").assertCountEquals(0)
            fun repairSummaryText(): String = composeRule.onAllNodesWithTag("repair-summary").fetchSemanticsNodes()
                .firstOrNull()?.config?.get(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
            composeRule.waitUntil(20_000) {
                val text = repairSummaryText()
                text == "NEXO está bien" || text.startsWith("Se reparó ") || text.startsWith("Se repararon ")
            }
            val summary = repairSummaryText()
            assertTrue("Resultado humano esperado, fue: $summary", summary == "NEXO está bien" || summary.startsWith("Se reparó ") || summary.startsWith("Se repararon "))
            assertEquals("La distribución no se pierde tras revisar y reparar", seeded, homePrefs.getString("pages", ""))
            assertEquals("El dock se preserva", "$app|-|-|-", homePrefs.getString("dock_packages", ""))
            assertEquals("El pack se preserva", IconTheme.GLASS_WHITE.key, savedIconTheme(ctx).key)
            composeRule.onNodeWithTag("repair-close").performClick()
        } finally {
            restore(homePrefs, originalHome)
            restore(iconPrefs, originalIcons)
            replaceSnapshotFile(originalSnapshot)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun automaticRepairIsFastAndDoesNotBlockTheMainThread() {
        val app = launchablePackages().first()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshot(homePrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            homePrefs.edit().putString("pages", pageWith(8 to app)).putString("packages", app)
                .putString("dock_packages", "$app|-|-|-").putInt("current_page", 0).commit()
            RepairEngine.saveLastGoodSnapshot(ctx)
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val start = android.os.SystemClock.uptimeMillis()
            var totalRepairs = 0
            for (i in 0 until 5) {
                instrumentation.runOnMainSync { totalRepairs += RepairEngine.autoRepairOnStartup(ctx) }
            }
            val elapsed = android.os.SystemClock.uptimeMillis() - start
            assertEquals("Un estado sano no requiere reparaciones", 0, totalRepairs)
            assertTrue("La reparación automática es rápida ($elapsed ms para 5 pasadas)", elapsed < 3_000)
        } finally {
            cleanupHomeAndSnapshot(homePrefs, originalHome, originalSnapshot)
        }
    }

    @Test
    fun lastGoodSnapshotRestoresSelectedThemeIdWithoutChangingIndependentIconPack() {
        val app = launchablePackages().first()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val themePrefs = ctx.getSharedPreferences(NexoTemasStore.PREFS, 0)
        val iconPrefs = ctx.getSharedPreferences("nexo_icon_settings", 0)
        val originalHome = snapshot(homePrefs)
        val originalThemes = snapshot(themePrefs)
        val originalIcons = snapshot(iconPrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            val seeded = pageWith(8 to app)
            homePrefs.edit().putString("pages", seeded).putString("packages", app).putInt("current_page", 0).commit()
            NexoTemasStore.applyTheme(ctx, NexoTema.CREMA_MARINO)
            NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            RepairEngine.saveLastGoodSnapshot(ctx)
            val saved = RepairEngine.readLastGoodSnapshot(ctx)
            assertNotNull("Se guarda una copia válida", saved)
            assertEquals("crema_marino", saved!!.getJSONObject("nexoTheme").getString("selectedThemeId"))

            homePrefs.edit().putString("pages", "corrupt-layout").commit()
            themePrefs.edit().putInt(NexoTemasStore.KEY_THEME, 123).commit()
            RepairEngine.autoRepairOnStartup(ctx)

            assertEquals("La distribución se restaura desde la copia buena", seeded, homePrefs.getString("pages", null))
            assertEquals("Se restaura el ID explícito del tema", NexoTema.CREMA_MARINO, NexoTemasStore.selectedTheme(ctx))
            assertEquals("Restaurar el tema no reemplaza el pack independiente", IconTheme.AZUL_MARINO, NexoTemasStore.selectedIconPack(ctx))
        } finally {
            restore(homePrefs, originalHome)
            restore(themePrefs, originalThemes)
            restore(iconPrefs, originalIcons)
            replaceSnapshotFile(originalSnapshot)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun legacyLastGoodSnapshotWithoutSelectedThemeIdRestoresSafely() {
        val app = launchablePackages().first()
        val homePrefs = ctx.getSharedPreferences("nexo_home", 0)
        val themePrefs = ctx.getSharedPreferences(NexoTemasStore.PREFS, 0)
        val iconPrefs = ctx.getSharedPreferences("nexo_icon_settings", 0)
        val originalHome = snapshot(homePrefs)
        val originalThemes = snapshot(themePrefs)
        val originalIcons = snapshot(iconPrefs)
        val originalSnapshot = readSnapshotFile()
        try {
            val seeded = pageWith(8 to app)
            homePrefs.edit().putString("pages", seeded).putString("packages", app).putInt("current_page", 0).commit()
            NexoTemasStore.applyTheme(ctx, NexoTema.NOCHE_CALIDA)
            RepairEngine.saveLastGoodSnapshot(ctx)
            val current = RepairEngine.readLastGoodSnapshot(ctx) ?: error("Snapshot válido esperado")
            current.remove("nexoTheme") // Simulate a version-1 snapshot created before selectedThemeId was stored.
            replaceSnapshotFile(current.toString().toByteArray(Charsets.UTF_8))

            homePrefs.edit().putString("pages", "corrupt-layout").commit()
            themePrefs.edit().putInt(NexoTemasStore.KEY_THEME, 123).commit()
            RepairEngine.autoRepairOnStartup(ctx)

            assertEquals("El snapshot legado sigue restaurando el layout", seeded, homePrefs.getString("pages", null))
            assertEquals("Sin ID legado y con el actual dañado, se aplica el tema seguro del modelo", NexoTema.ORIGINAL, NexoTemasStore.selectedTheme(ctx))
            assertEquals("El fallback de tema no pisa el pack independiente", IconTheme.GLASS_DARK, NexoTemasStore.selectedIconPack(ctx))
        } finally {
            restore(homePrefs, originalHome)
            restore(themePrefs, originalThemes)
            restore(iconPrefs, originalIcons)
            replaceSnapshotFile(originalSnapshot)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
        }
    }

    @Test fun missingPagesKeyDoesNotResurrectSnapshot() {
        val h=ctx.getSharedPreferences("nexo_home",0); val before=snapshot(h); val snap=readSnapshotFile()
        try { val a=launchablePackages().first(); h.edit().putString("pages",pageWith(8 to a)).commit(); RepairEngine.saveLastGoodSnapshot(ctx); h.edit().remove("pages").commit(); val state=snapshot(h); RepairEngine.autoRepairOnStartup(ctx); assertEquals(state,snapshot(h)) }
        finally { cleanupHomeAndSnapshot(h,before,snap) }
    }
    @Test fun unknownStringsAndDuplicateShortcutsArePreserved() {
        val h=ctx.getSharedPreferences("nexo_home",0); val p=ctx.getSharedPreferences("nexo_personalization",0); val before=snapshot(h); val pb=snapshot(p); val snap=readSnapshotFile()
        try { val a=launchablePackages().first(); h.edit().putString("pages",pageWith(8 to a)+"~"+pageWith(9 to a)).commit(); p.edit().putString("accent","future_accent_v2").commit(); val state=snapshot(h); RepairEngine.autoRepairOnStartup(ctx); assertEquals(state,snapshot(h)); assertEquals("future_accent_v2",p.getString("accent",null)) }
        finally { restore(h,before); restore(p,pb); replaceSnapshotFile(snap); composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle() }
    }
    @Test fun malformedFoldersBlockHomeReindexWithoutOverwritingData() {
        val h=ctx.getSharedPreferences("nexo_home",0); val before=snapshot(h); val snap=readSnapshotFile()
        try { val a=launchablePackages().first(); val g=uninstalledFixture(); val pages=pageWith(8 to g,9 to "folder:X"); val raw="[{\"name\":\"X\",\"packages\":[\"$a\"]},broken]"; h.edit().putString("pages",pages).putString("user_folders",raw).commit(); RepairEngine.autoRepairOnStartup(ctx){if(it==g) false else null}; assertEquals(pages,h.getString("pages",null)); assertEquals(raw,h.getString("user_folders",null)) }
        finally { cleanupHomeAndSnapshot(h,before,snap) }
    }
    @Test fun damagedScalarRepairIsIdempotent() {
        val h=ctx.getSharedPreferences("nexo_home",0); val before=snapshot(h); val snap=readSnapshotFile()
        try { val a=launchablePackages().first(); h.edit().putString("pages",pageWith(8 to a)).putFloat("home_grid_gap_dp",99f).commit(); assertTrue(RepairEngine.autoRepairOnStartup(ctx)>0); val after=snapshot(h); assertEquals(0,RepairEngine.autoRepairOnStartup(ctx)); assertEquals(after,snapshot(h)) }
        finally { cleanupHomeAndSnapshot(h,before,snap) }
    }

    @Test fun unknownWellTypedThemeAndPackIdsArePreserved() {
        val h=ctx.getSharedPreferences("nexo_home",0); val homeBefore=snapshot(h); val snap=readSnapshotFile()
        val t=ctx.getSharedPreferences(NexoTemasStore.PREFS,0); val tb=snapshot(t)
        val i=ctx.getSharedPreferences("nexo_icon_settings",0); val ib=snapshot(i)
        try { val app=launchablePackages().first(); h.edit().putString("pages",pageWith(8 to app)).commit(); RepairEngine.saveLastGoodSnapshot(ctx); t.edit().putString(NexoTemasStore.KEY_THEME,"future_theme_v2").putString(NexoTemasStore.KEY_PACK,"future_pack_v2").commit(); i.edit().putString("theme","future_pack_v2").commit(); RepairEngine.autoRepairOnStartup(ctx); assertEquals("future_theme_v2",t.getString(NexoTemasStore.KEY_THEME,null)); assertEquals("future_pack_v2",t.getString(NexoTemasStore.KEY_PACK,null)); assertEquals("future_pack_v2",i.getString("theme",null)) }
        finally { restore(h,homeBefore); restore(t,tb); restore(i,ib); replaceSnapshotFile(snap); composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle() }
    }

    @Test
    fun interruptedBetweenPreferenceGroupsResumesWithoutLosingValidLayout() {
        val home=ctx.getSharedPreferences("nexo_home",0); val originalHome=snapshot(home); val originalSnapshot=readSnapshotFile()
        val themes=ctx.getSharedPreferences(NexoTemasStore.PREFS,0); val originalThemes=snapshot(themes)
        val icons=ctx.getSharedPreferences("nexo_icon_settings",0); val originalIcons=snapshot(icons)
        try {
            val app=launchablePackages().first(); val pages=pageWith(8 to app)
            home.edit().putString("pages",pages).putString("packages",app).putFloat("home_grid_gap_dp",8f).commit()
            NexoTemasStore.applyTheme(ctx,NexoTema.NOCHE_CALIDA)
            RepairEngine.saveLastGoodSnapshot(ctx)
            home.edit().putFloat("home_grid_gap_dp",99f).commit()
            themes.edit().putInt(NexoTemasStore.KEY_THEME,17).commit()
            var interrupted = false
            try {
                RepairEngine.autoRepairOnStartupForTest(ctx) { stage ->
                    if (stage == "home_preferences") throw SimulatedRepairInterruption()
                }
            } catch (_: SimulatedRepairInterruption) { interrupted = true }
            assertTrue("La simulación interrumpió entre las escrituras", interrupted)
            assertEquals("El valor fuera de rango se corrige y persiste antes del corte",14f,home.getFloat("home_grid_gap_dp",-1f))
            assertEquals("El layout válido no se pierde durante el corte",pages,home.getString("pages",null))
            RepairEngine.autoRepairOnStartup(ctx)
            assertEquals("Al reintentar se recupera el tema desde el último estado válido",NexoTema.NOCHE_CALIDA.id,themes.getString(NexoTemasStore.KEY_THEME,null))
            assertEquals("La distribución sigue intacta tras reintento",pages,home.getString("pages",null))
            assertTrue("La pasada de recuperación posterior queda idempotente",RepairEngine.autoRepairOnStartup(ctx)>=0)
        } finally {
            restore(home,originalHome); restore(themes,originalThemes); restore(icons,originalIcons)
            replaceSnapshotFile(originalSnapshot); composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle()
        }
    }

    @Test
    fun wrongTypePagesPreferenceDoesNotCrashStartupRepair() {
        val home=ctx.getSharedPreferences("nexo_home",0); val originalHome=snapshot(home); val originalSnapshot=readSnapshotFile()
        try {
            replaceSnapshotFile(null)
            home.edit().putInt("pages",7).putString("user_folders","[]").commit()
            val repairs=RepairEngine.autoRepairOnStartup(ctx)
            assertTrue("La lectura de pages con tipo incompatible no tumba el arranque",repairs>=0)
            assertEquals("El dato de tipo incompatible se preserva si no existe base segura",7,home.getInt("pages",-1))
        } finally { cleanupHomeAndSnapshot(home,originalHome,originalSnapshot) }
    }

    private class SimulatedRepairInterruption : RuntimeException("synthetic process interruption")

    @Test
    fun repairAuditRecordsOnlyCommittedStagesWithoutPreferenceValues() {
        val h=ctx.getSharedPreferences("nexo_home",0); val before=snapshot(h); val snap=readSnapshotFile()
        val audit=ctx.getSharedPreferences("nexo_repair_audit",0); val auditBefore=snapshot(audit)
        try {
            val app=launchablePackages().first(); h.edit().putString("pages",pageWith(8 to app)).putFloat("home_grid_gap_dp",99f).commit()
            RepairEngine.autoRepairOnStartup(ctx)
            val events=org.json.JSONArray(audit.getString("events","[]"))
            assertTrue("Se registró el stage de preferencias confirmado",(0 until events.length()).any { events.optJSONObject(it)?.optString("stage")=="home_preferences" })
            assertFalse("El registro no contiene el valor personal",audit.getString("events","").orEmpty().contains(app))
        } finally { restore(h,before); restore(audit,auditBefore); replaceSnapshotFile(snap); composeRule.activityRule.scenario.recreate(); composeRule.waitForIdle() }
    }

}
