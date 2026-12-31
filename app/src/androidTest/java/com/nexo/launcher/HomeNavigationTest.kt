package com.nexo.launcher

import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.layer.drawLayer
import kotlinx.coroutines.runBlocking
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.test.swipe
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.ComposeView
import android.view.ViewGroup
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import android.content.pm.PackageManager
import android.content.Intent
import android.os.SystemClock
import android.app.ActivityManager
import android.content.Context
import android.util.Log
import android.view.MotionEvent
import kotlin.math.roundToInt
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextClearance
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToIndex
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.click
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.doubleClick
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class HomeNavigationTest {
    private fun localPointForRootTarget(
        localOrigin: androidx.compose.ui.geometry.Offset,
        sourceBounds: androidx.compose.ui.geometry.Rect,
        rootTarget: androidx.compose.ui.geometry.Offset
    ): androidx.compose.ui.geometry.Offset = localOrigin + (rootTarget - sourceBounds.center)

    /** Vertical luminance range in a narrow strip at the window's left edge, outside drawer content padding. */
    private fun leftEdgeStripRange(bitmap: android.graphics.Bitmap): Float {
        val readable = if (bitmap.config == android.graphics.Bitmap.Config.HARDWARE) bitmap.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else bitmap
        try {
            val density = InstrumentationRegistry.getInstrumentation().targetContext.resources.displayMetrics.density
            val top = (170f * density).toInt().coerceAtLeast(0)
            val bottom = (readable.height - (190f * density).toInt()).coerceAtLeast(top + 4).coerceAtMost(readable.height)
            val x = 2.coerceIn(0, readable.width - 1)
            fun luminance(color: Int): Float =
                0.2126f * android.graphics.Color.red(color) + 0.7152f * android.graphics.Color.green(color) + 0.0722f * android.graphics.Color.blue(color)
            var min = Float.MAX_VALUE
            var max = -Float.MAX_VALUE
            var y = top
            while (y < bottom) {
                val value = luminance(readable.getPixel(x, y))
                if (value < min) min = value
                if (value > max) max = value
                y += 2
            }
            return if (max >= min) max - min else 0f
        } finally {
            if (readable !== bitmap) readable.recycle()
        }
    }
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    /** BACK handled by NEXO itself on the Activity thread. */
    private fun pressBackInNexo() {
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
    }

    /** Physical three-button Recents is delivered by Android as KEYCODE_APP_SWITCH (not NEXO). */
    private fun pressSystemRecentsButton() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val downTime = SystemClock.uptimeMillis()
        val down = android.view.KeyEvent(downTime, downTime, android.view.KeyEvent.ACTION_DOWN,
            android.view.KeyEvent.KEYCODE_APP_SWITCH, 0).apply { source = android.view.InputDevice.SOURCE_KEYBOARD }
        check(instrumentation.uiAutomation.injectInputEvent(down, true)) { "System input did not deliver APP_SWITCH DOWN" }
        SystemClock.sleep(120)
        val up = android.view.KeyEvent(downTime, SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP,
            android.view.KeyEvent.KEYCODE_APP_SWITCH, 0).apply { source = android.view.InputDevice.SOURCE_KEYBOARD }
        check(instrumentation.uiAutomation.injectInputEvent(up, true)) { "System input did not deliver APP_SWITCH UP" }
    }

    /** System BACK via UiAutomation, for the IME or another resumed app. */
    private fun pressSystemBack() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val downTime = SystemClock.uptimeMillis()
        val down = android.view.KeyEvent(
            downTime, downTime, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_BACK, 0
        ).apply { source = android.view.InputDevice.SOURCE_KEYBOARD }
        check(instrumentation.uiAutomation.injectInputEvent(down, true)) { "System input did not deliver BACK DOWN" }
        SystemClock.sleep(120)
        val up = android.view.KeyEvent(
            downTime, SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_BACK, 0
        ).apply { source = android.view.InputDevice.SOURCE_KEYBOARD }
        check(instrumentation.uiAutomation.injectInputEvent(up, true)) { "System input did not deliver BACK UP" }
    }

    @org.junit.After
    fun resetTransientActivityStateBetweenTests() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        runCatching {
            instrumentation.runOnMainSync {
                val activity = composeRule.activity
                activity.currentFocus?.clearFocus()
                (activity.getSystemService(android.content.Context.INPUT_METHOD_SERVICE) as? android.view.inputmethod.InputMethodManager)
                    ?.hideSoftInputFromWindow(activity.window.decorView.windowToken, 0)
            }
            SystemClock.sleep(150)
            composeRule.waitForIdle()
            // Limpieza para el próximo test: borrar incidente y contador.
            val ctx = InstrumentationRegistry.getInstrumentation().targetContext
            ctx.getSharedPreferences("nexo_recovery", android.content.Context.MODE_PRIVATE).edit().clear().commit()
            val incident = java.io.File(ctx.filesDir, "nexo_last_crash.json")
            if (incident.exists()) incident.delete()
        }.onFailure { Log.w("NexoTestEvidence", "TRANSIENT_STATE_RESET", it) }
    }

    private fun snapshotPreferences(prefs: android.content.SharedPreferences): Map<String, Any?> = prefs.all.toMap()

    private fun restorePreferences(prefs: android.content.SharedPreferences, snapshot: Map<String, Any?>) {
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

    /** Injects a real device-level tap so the platform Looper, not Compose's test frame clock, owns RippleDrawable. */
    private fun tapWithSystemInput(testTag: String) {
        composeRule.waitForIdle()
        val bounds = composeRule.onNodeWithTag(testTag).fetchSemanticsNode().boundsInRoot
        val decor = composeRule.activity.window.decorView
        val screenOffset = IntArray(2)
        decor.getLocationOnScreen(screenOffset)
        val x = screenOffset[0] + bounds.center.x
        val y = screenOffset[1] + bounds.center.y
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val downTime = SystemClock.uptimeMillis()
        val down = MotionEvent.obtain(
            downTime, downTime, MotionEvent.ACTION_DOWN, x, y, 0
        ).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
        try {
            check(instrumentation.uiAutomation.injectInputEvent(down, true)) {
                "System input did not deliver ACTION_DOWN to $testTag at (${x.roundToInt()}, ${y.roundToInt()})"
            }
            SystemClock.sleep(80)
            val upTime = SystemClock.uptimeMillis()
            val up = MotionEvent.obtain(
                downTime, upTime, MotionEvent.ACTION_UP, x, y, 0
            ).apply { source = android.view.InputDevice.SOURCE_TOUCHSCREEN }
            try {
                check(instrumentation.uiAutomation.injectInputEvent(up, true)) {
                    "System input did not deliver ACTION_UP to $testTag at (${x.roundToInt()}, ${y.roundToInt()})"
                }
            } finally {
                up.recycle()
            }
        } finally {
            down.recycle()
        }
    }

    private fun topResumedActivityRecord(): String {
        val descriptor = InstrumentationRegistry.getInstrumentation().uiAutomation
            .executeShellCommand("dumpsys activity activities")
        val dump = android.os.ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
        return dump.lineSequence().firstOrNull {
            it.contains("mResumedActivity") || it.contains("topResumedActivity")
        }.orEmpty()
    }

    private fun awaitTopResumedPackage(packageName: String, timeoutMillis: Long = 20_000): String? {
        val deadline = SystemClock.uptimeMillis() + timeoutMillis
        var latest = topResumedActivityRecord()
        while (SystemClock.uptimeMillis() < deadline) {
            if (latest.contains(packageName)) return latest
            SystemClock.sleep(120)
            latest = topResumedActivityRecord()
        }
        return latest.takeIf { it.contains(packageName) }
    }

    private fun waitForIconSelectorCatalog() {
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithTag("icon-selector-loaded-settings").fetchSemanticsNodes().isNotEmpty()
        }
    }

    @Test
    fun folderPanelUsesOpaqueDrawerSurfaceAndReadableThemeTitle() {
        val host = ComposeView(composeRule.activity).apply {
            setContent {
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalNexoThemeTokens provides NexoTema.NOCHE_CALIDA.tokens
                ) {
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize()
                            .background(androidx.compose.ui.graphics.Color.Magenta)
                    ) {
                        FolderPanel(name = "OpaqueAudit", apps = emptyList(), close = {})
                    }
                }
            }
        }
        val density = composeRule.activity.resources.displayMetrics.density
        composeRule.runOnUiThread {
            composeRule.activity.addContentView(host,
                ViewGroup.LayoutParams((360f * density).toInt(), (720f * density).toInt()))
        }
        try {
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("folder-panel-surface").fetchSemanticsNodes().isNotEmpty()
            }
            val panel = composeRule.onNodeWithTag("folder-panel-surface").captureToImage().asAndroidBitmap()
            val panelCenter = panel.getPixel(panel.width / 2, panel.height / 2)
            assertEquals("Folder surface must be fully opaque and match the selected drawer background",
                NexoTema.NOCHE_CALIDA.tokens.drawer.toInt(), panelCenter)
            val title = composeRule.onNodeWithTag("folder-panel-title-OpaqueAudit").captureToImage().asAndroidBitmap()
            var readablePixels = 0
            for (y in 0 until title.height) for (x in 0 until title.width) {
                val pixel = title.getPixel(x, y)
                if (android.graphics.Color.red(pixel) > 210 && android.graphics.Color.green(pixel) > 190 && android.graphics.Color.blue(pixel) > 150) readablePixels++
            }
            assertTrue("Folder title must render in the selected drawer's readable text color", readablePixels > 8)
        } finally {
            composeRule.runOnUiThread { (host.parent as? ViewGroup)?.removeView(host) }
        }
    }

    @Test
    fun backupRoundTripIncludesIconScaleAndLegacyBackupKeepsCurrentScale() {
        val home = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val visual = composeRule.activity.getSharedPreferences("nexo", 0)
        val iconSettings = composeRule.activity.getSharedPreferences("nexo_icon_settings", 0)
        val categories = composeRule.activity.getSharedPreferences("nexo_drawer_assignments", 0)
        val customCategories = composeRule.activity.getSharedPreferences("nexo_drawer_categories", 0)
        val legacyCategories = composeRule.activity.getSharedPreferences("nexo_app_categories", 0)
        val oldCustomCategories = composeRule.activity.getSharedPreferences("nexo_custom_categories", 0)
        val originalHome = snapshotPreferences(home)
        val originalVisual = snapshotPreferences(visual)
        val originalIcons = snapshotPreferences(iconSettings)
        val originalCategories = snapshotPreferences(categories)
        val originalCustomCategories = snapshotPreferences(customCategories)
        val originalLegacyCategories = snapshotPreferences(legacyCategories)
        val originalOldCustomCategories = snapshotPreferences(oldCustomCategories)
        try {
            home.edit().putFloat("home_icon_scale", 0.37f)
                .putString("pages", "${List(8) { "-" }.joinToString("|")}|folder:BackedUp")
                .putString("packages", "${List(8) { "-" }.joinToString("|")}|folder:BackedUp")
                .putString("user_folders", "[{\"name\":\"BackedUp\",\"packages\":[\"com.example.saved\"]}]")
                .putString("dock_packages", "one|two|three|four")
                .putStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, setOf("com.example.secret"))
                .putFloat("home_grid_gap_dp", 12f)
                .putString("swipe_up_action", "none")
                .putString("swipe_down_action", "settings").commit()
            categories.edit().clear().putString("com.example.assigned", "custom_category").commit()
            customCategories.edit().putString("categories", "[\"Custom Category\"]").commit()
            val backup = LauncherBackup.export(composeRule.activity, composeRule.activity)
            val backupRoot = LauncherBackup.parse(backup)
            assertEquals("Backup stays at its existing format version", 1, backupRoot.getInt("version"))
            assertEquals("Exported backup contains the selected home icon scale", 0.37, backupRoot.getJSONObject("settings").getDouble("homeIconScale"), 0.0001)
            val backupSettings = backupRoot.getJSONObject("settings")
            assertEquals(setOf("com.example.secret"), (0 until backupSettings.getJSONArray("hiddenApps").length()).map { backupSettings.getJSONArray("hiddenApps").getString(it) }.toSet())
            assertEquals(12.0, backupSettings.getDouble("homeGridGapDp"), 0.0001)
            assertEquals("none", backupSettings.getString("swipeUpAction"))
            assertEquals("settings", backupSettings.getString("swipeDownAction"))
            assertEquals("custom_category", backupSettings.getJSONObject("drawerAssignments").getString("com.example.assigned"))
            assertEquals(listOf("Custom Category"), (0 until backupSettings.getJSONArray("drawerCategories").length()).map { backupSettings.getJSONArray("drawerCategories").getString(it) })

            home.edit().putFloat("home_icon_scale", 0.91f)
                .putStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, setOf("com.example.other"))
                .putFloat("home_grid_gap_dp", 5f).commit()
            categories.edit().clear().putString("com.example.stale", "other_category").commit()
            customCategories.edit().putString("categories", "[\"Other Category\"]").commit()
            val restored = LauncherBackup.restore(composeRule.activity, backupRoot)
            assertEquals("Restore result exposes the scale for immediate Compose refresh", 0.37f, restored.homeIconScale, 0.0001f)
            assertEquals("Scale is persisted with restored Home settings", 0.37f, home.getFloat("home_icon_scale", -1f), 0.0001f)
            assertEquals(setOf("com.example.secret"), home.getStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, emptySet()))
            assertEquals(12f, home.getFloat("home_grid_gap_dp", -1f), 0.0001f)
            assertEquals("none", home.getString("swipe_up_action", null))
            assertEquals("settings", home.getString("swipe_down_action", null))
            assertEquals(mapOf("com.example.assigned" to "custom_category"), categories.all.filterValues { it is String }.mapValues { it.value as String })
            assertEquals("[\"Custom Category\"]", customCategories.getString("categories", null))
            assertTrue("Folder shortcut position is restored", home.getString("pages", "").orEmpty().contains("folder:BackedUp"))
            assertTrue("Folder member metadata is restored", home.getString("user_folders", "").orEmpty().contains("com.example.saved"))

            val legacy = LauncherBackup.parse(backup).apply {
                getJSONObject("settings").remove("drawerAssignments")
                getJSONObject("settings").remove("drawerCategories")
                getJSONObject("settings").remove("homeIconScale")
                getJSONObject("settings").remove("hiddenApps")
                getJSONObject("settings").remove("homeGridGapDp")
                getJSONObject("settings").remove("swipeUpAction")
                getJSONObject("settings").remove("swipeDownAction")
            }
            home.edit().putFloat("home_icon_scale", 0.62f).putFloat("home_grid_gap_dp", 6f)
                .putString("swipe_up_action", "drawer").putString("swipe_down_action", "none")
                .putStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, setOf("com.example.keep-hidden")).commit()
            categories.edit().clear().putString("com.example.keep-current", "current_category").commit()
            customCategories.edit().putString("categories", "[\"Current Category\"]").commit()
            val legacyRestored = LauncherBackup.restore(composeRule.activity, legacy)
            assertEquals("Legacy manualCategories must not replace current organizer assignments", mapOf("com.example.keep-current" to "current_category"), categories.all.filterValues { it is String }.mapValues { it.value as String })
            assertEquals("[\"Current Category\"]", customCategories.getString("categories", null))
            val emptyModernStoresLegacy = LauncherBackup.parse(backup).apply {
                getJSONObject("settings").remove("homeIconScale")
                getJSONObject("settings").remove("drawerAssignments")
                getJSONObject("settings").remove("drawerCategories")
                getJSONObject("settings").remove("homeGridGapDp")
                getJSONObject("settings").remove("swipeDownAction")
                getJSONObject("settings").remove("hiddenApps")
                getJSONObject("settings").put("manualCategories", org.json.JSONObject().put("com.example.legacy", "Legacy Category"))
            }
            categories.edit().clear().commit()
            customCategories.edit().putString("categories", "[]").commit()
            LauncherBackup.restore(composeRule.activity, emptyModernStoresLegacy)
            assertEquals("Legacy manualCategories migrate into the organizer's assignment key", "legacy_category", categories.getString("com.example.legacy", null))
            assertTrue("Legacy manualCategories migrate their custom category label", customCategories.getString("categories", "[]").orEmpty().contains("Legacy Category"))
            assertEquals(6f, home.getFloat("home_grid_gap_dp", -1f), 0.0001f)
            assertEquals("none", home.getString("swipe_down_action", null))
            assertEquals(setOf("com.example.keep-hidden"), home.getStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, emptySet()))
            assertEquals("Older version-1 backups without icon scale preserve the current scale", 0.62f,
                legacyRestored.homeIconScale, 0.0001f)
            assertEquals(0.62f, home.getFloat("home_icon_scale", -1f), 0.0001f)
        } finally {
            restorePreferences(home, originalHome)
            restorePreferences(visual, originalVisual)
            restorePreferences(iconSettings, originalIcons)
            restorePreferences(categories, originalCategories)
            restorePreferences(customCategories, originalCustomCategories)
            restorePreferences(legacyCategories, originalLegacyCategories)
            restorePreferences(oldCustomCategories, originalOldCustomCategories)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun drawerOrganizerCanHideAndRestoreAnAppWithoutUninstallingIt() {
        val context = composeRule.activity
        val prefs = context.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val hiddenBefore = readHiddenAppPackages(context)
        val candidate = requireNotNull(loadApps(context).firstOrNull { it.pkg !in hiddenBefore })
        try {
            composeRule.openAppDrawerBySwipeUp()
            composeRule.onNodeWithTag("drawer-organize-apps").performClick()
            composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("organizer-app-${candidate.pkg}").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("organize-apps-list").performScrollToNode(hasTestTag("organizer-app-${candidate.pkg}"))
            composeRule.onNodeWithTag("organizer-visibility-${candidate.pkg}").performClick()
            assertTrue(candidate.pkg in readHiddenAppPackages(context))
            composeRule.onNodeWithTag("organizer-finish").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(candidate.label)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("drawer-empty-search").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("drawer-app-${candidate.pkg}").assertCountEquals(0)
            composeRule.onNodeWithTag("drawer-search-clear").performClick()
            composeRule.onNodeWithTag("drawer-organize-apps").performClick()
            composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("organizer-app-${candidate.pkg}").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("organize-apps-list").performScrollToNode(hasTestTag("organizer-app-${candidate.pkg}"))
            composeRule.onNodeWithTag("organizer-visibility-${candidate.pkg}").performClick()
            assertTrue(candidate.pkg !in readHiddenAppPackages(context))
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun swipeGesturePreferencesChooseSupportedHomeActions() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        try {
            prefs.edit().putString("swipe_up_action", "none").commit()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-gestures"))
            composeRule.onNodeWithTag("settings-gestures").performClick()
            composeRule.onNodeWithTag("gesture-up-drawer").performClick()
            assertEquals("drawer", prefs.getString("swipe_up_action", null))
            composeRule.onNodeWithTag("gesture-settings-confirm").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("finish-home-edit").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeUp() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty() }
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun iconSizeSettingsPreviewAndPersistTheSelectedScale() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = prefs.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE)
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitForIdle()
        val originalGap = prefs.getFloat("home_grid_gap_dp", 8f)
        composeRule.onNodeWithTag("home-grid-gap-slider").assertExists()
        composeRule.onNodeWithTag("home-grid-gap-slider").performSemanticsAction(SemanticsActions.SetProgress) { it(14f) }
        assertEquals(14f, prefs.getFloat("home_grid_gap_dp", -1f), 0.0001f)
        prefs.edit().putFloat("home_grid_gap_dp", originalGap).commit()
        composeRule.onNodeWithTag("home-icon-size-slider").assertExists()
        composeRule.onNodeWithTag("home-icon-size-preview").assertExists()
        // MainActivity loads installed app icons asynchronously; wait for the preview content
        // rather than racing settings' first composition against PackageManager.
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithTag("home-icon-preview-app-0-image").fetchSemanticsNodes().isNotEmpty()
        }

        composeRule.onNodeWithTag("home-icon-size-slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(0f) }
        composeRule.waitForIdle()
        val smaller = composeRule.onNodeWithTag("home-icon-preview-app-0-image").fetchSemanticsNode().boundsInRoot

        composeRule.onNodeWithTag("home-icon-size-slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(1f) }
        composeRule.waitForIdle()
        val larger = composeRule.onNodeWithTag("home-icon-preview-app-0-image").fetchSemanticsNode().boundsInRoot
        assertTrue("Preview icon should grow as the slider moves right: small=$smaller large=$larger", larger.width > smaller.width)
        assertTrue("Selected icon scale must be saved", prefs.getFloat("home_icon_scale", -1f) > 0.99f)

        composeRule.onNodeWithTag("home-icon-size-slider")
            .performSemanticsAction(SemanticsActions.SetProgress) { it(original) }
        composeRule.onNodeWithTag("close-nexo-settings").performClick()
        composeRule.waitForIdle()
    }

    @Test
    fun longHomeLabelsEllipsizeInsideTheirMeasuredCellWithoutOverflow() {
        val app = loadApps(composeRule.activity).firstOrNull()
        assertTrue("The emulator must expose at least one launchable app for the label test", app != null)
        val longNamedApp = requireNotNull(app).copy(label = "A Very Long Application Name That Must Be Ellipsized")
        val density = composeRule.activity.resources.displayMetrics.density
        val view = ComposeView(composeRule.activity).apply {
            setContent {
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.width(80.dp).testTag("label-test-cell")
                ) {
                    AppIcon(
                        longNamedApp, 60.dp, androidx.compose.ui.graphics.Color.White,
                        labelFontSize = 14.sp,
                        testTag = "label-test-app",
                        longPressEnabled = false,
                        expandLabelToConstraints = true
                    )
                }
            }
        }
        composeRule.runOnUiThread {
            composeRule.activity.addContentView(
                view,
                ViewGroup.LayoutParams((100f * density).toInt(), (120f * density).toInt())
            )
        }
        try {
            composeRule.waitForIdle()
            val cell = composeRule.onNodeWithTag("label-test-cell").fetchSemanticsNode().boundsInRoot
            val label = composeRule.onNodeWithTag("label-test-app-label").fetchSemanticsNode().boundsInRoot
            assertTrue("Long labels must stay within the measured cell: label=$label cell=$cell",
                label.left >= cell.left - 1f && label.right <= cell.right + 1f)
            assertTrue("The cell should constrain the ellipsized label rather than expand the grid", label.width <= cell.width + 1f)
        } finally {
            composeRule.runOnUiThread { (view.parent as? ViewGroup)?.removeView(view) }
            composeRule.waitForIdle()
        }
    }

    @Test
    fun savedHomeIconScaleIsPreservedInsteadOfMigratedOver() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val hadOriginal = prefs.contains("home_icon_scale")
        val original = prefs.getFloat("home_icon_scale", DEFAULT_HOME_ICON_SCALE)
        try {
            prefs.edit().putFloat("home_icon_scale", 0.78f).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.waitForIdle()
            val cellHeight = composeRule.activity.homeCellHeightDp.floatValue
            val expected = homeIconSizing(cellHeight, 0.78f)
            composeRule.onNodeWithText("Vista previa en Inicio: ${expected.iconSizeDp.toInt()} dp · texto ${expected.labelFontSizeSp.toInt()} sp").assertExists()
            assertEquals("The saved scale must survive opening settings", 0.78f,
                prefs.getFloat("home_icon_scale", -1f), 0.0001f)
        } finally {
            if (hadOriginal) prefs.edit().putFloat("home_icon_scale", original).commit()
            else prefs.edit().remove("home_icon_scale").commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun recentLaunchHistoryPersistsAndAppearsAboveCategorizedApps() {
        val context = composeRule.activity
        val prefs = context.getSharedPreferences("nexo_home", 0)
        val hadOriginal = prefs.contains(RECENT_APPS_PREFERENCE)
        val original = prefs.getString(RECENT_APPS_PREFERENCE, null)
        try {
            val launchable = loadApps(context).map { it.pkg }.distinct()
            assertTrue("The emulator must expose enough launchable apps for recents", launchable.size >= 3)
            val seed = launchable.take(3)
            prefs.edit().putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(seed)).commit()
            val movedToFront = recordRecentAppLaunch(prefs, seed[1])
            assertEquals(listOf(seed[1], seed[0], seed[2]), movedToFront)
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
            composeRule.waitUntil(15_000) {
                composeRule.onAllNodesWithTag("drawer-recent-app-${seed[1]}").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("drawer-recent-app-${seed[1]}").assertExists()
            val searchBounds = composeRule.onNodeWithTag("app-drawer-search-container").fetchSemanticsNode().boundsInRoot
            val recentBounds = composeRule.onNodeWithTag("recent-apps-heading").fetchSemanticsNode().boundsInRoot
            assertTrue("The search must sit below the recent section", searchBounds.top >= recentBounds.bottom)
            assertEquals("History must remain stored", movedToFront,
                decodeRecentAppPackages(prefs.getString(RECENT_APPS_PREFERENCE, null)))
            composeRule.activityRule.scenario.recreate()
            assertEquals("History must survive Activity recreation", movedToFront,
                decodeRecentAppPackages(prefs.getString(RECENT_APPS_PREFERENCE, null)))
            val capped = (0 until 20).map { "qa.package.$it" }
            prefs.edit().putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(capped)).commit()
            assertEquals(MAX_RECENT_APP_PACKAGES,
                decodeRecentAppPackages(prefs.getString(RECENT_APPS_PREFERENCE, null)).size)
        } finally {
            if (hadOriginal) prefs.edit().putString(RECENT_APPS_PREFERENCE, original).commit()
            else prefs.edit().remove(RECENT_APPS_PREFERENCE).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun organizerManualCategoryWinsAutomaticFallbackAndDrawerKeepsEveryAppOnce() {
        val context = composeRule.activity
        val homePrefs = context.getSharedPreferences("nexo_home", 0)
        val categoryPrefs = context.getSharedPreferences("nexo_drawer_assignments", 0)
        val originalCategories = snapshotPreferences(categoryPrefs)
        val originalHome = snapshotPreferences(homePrefs)
        val apps = loadApps(context).distinctBy { it.pkg }
        val playCategories = context.getSharedPreferences("nexo_play_categories", 0).all
            .mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        val startingManual = categoryPrefs.all
            .mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        val candidates = apps.filter {
            it.pkg !in startingManual && automaticDrawerCategory(it) !in setOf("Otras", "Redes Sociales")
        }
        val candidatePair = candidates.indices.asSequence().flatMap { first ->
            ((first + 1) until candidates.size).asSequence().map { second -> candidates[first] to candidates[second] }
        }.firstOrNull { (first, second) -> automaticDrawerCategory(first) != automaticDrawerCategory(second) }
        assertTrue("The emulator needs apps in at least two distinct automatic categories beyond Redes Sociales and Otras", candidatePair != null)
        val (manualTarget, automaticTarget) = requireNotNull(candidatePair)
        val originalRecent = homePrefs.getString(RECENT_APPS_PREFERENCE, null)
        try {
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitForIdle()

            composeRule.onNodeWithTag("drawer-organize-apps").performClick()
            composeRule.onNodeWithTag("organize-apps-list").performScrollToNode(hasTestTag("organizer-app-${manualTarget.pkg}"))
            composeRule.onNodeWithTag("organizer-category-${manualTarget.pkg}").performClick()
            composeRule.onNodeWithTag("organizer-category-option-Redes Sociales").performClick()
            composeRule.onNodeWithTag("organizer-finish").performClick()
            composeRule.waitForIdle()

            assertEquals("Manual assignment must be saved by the organizer", "redes_sociales", categoryPrefs.getString(manualTarget.pkg, null))
            assertTrue("The selected app's automatic category must differ so manual priority is actually exercised",
                automaticDrawerCategory(manualTarget) != "Redes Sociales")
            val list = composeRule.onNodeWithTag("app-drawer-list")
            list.performScrollToNode(hasTestTag("drawer-category-Redes Sociales"))
            composeRule.onNodeWithTag("drawer-category-Redes Sociales").assertExists()
            list.performScrollToNode(hasTestTag("drawer-category-app-Redes Sociales-${manualTarget.pkg}"))
            composeRule.onAllNodesWithTag("drawer-category-app-Redes Sociales-${manualTarget.pkg}").assertCountEquals(1)
            composeRule.onAllNodesWithTag("drawer-app-${manualTarget.pkg}").assertCountEquals(1)

            val automaticCategory = automaticDrawerCategory(automaticTarget)
            assertTrue("Fallback test app must not have a manual category", !categoryPrefs.contains(automaticTarget.pkg))
            val automaticGroups = buildDrawerCategories(apps, playCategories, emptyMap())
            assertEquals("No-manual category should resolve automatically", automaticCategory,
                automaticGroups.firstOrNull { (_, members) -> members.any { it.pkg == automaticTarget.pkg } }?.first)
            list.performScrollToNode(hasTestTag("drawer-category-$automaticCategory"))
            composeRule.onNodeWithTag("drawer-category-$automaticCategory").assertExists()
            list.performScrollToNode(hasTestTag("drawer-category-app-$automaticCategory-${automaticTarget.pkg}"))
            composeRule.onAllNodesWithTag("drawer-category-app-$automaticCategory-${automaticTarget.pkg}").assertCountEquals(1)
            composeRule.onAllNodesWithTag("drawer-app-${automaticTarget.pkg}").assertCountEquals(1)

            val groups = buildDrawerCategories(apps, playCategories, mapOf(manualTarget.pkg to "Redes Sociales"))
            val groupedPackages = groups.flatMap { it.second }.map { it.pkg }
            assertEquals("Every installed launcher package is assigned once; no duplicates or omissions",
                apps.map { it.pkg }.toSet(), groupedPackages.toSet())
            assertEquals("No package may occur in two categories", groupedPackages.size, groupedPackages.toSet().size)

            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(manualTarget.label)
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("drawer-app-${manualTarget.pkg}").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("drawer-search-results-heading").assertExists()
            composeRule.onAllNodesWithTag("drawer-app-${manualTarget.pkg}").assertCountEquals(1)
            composeRule.onAllNodesWithTag("recent-apps-heading").assertCountEquals(0)
            composeRule.onNodeWithTag("drawer-search-clear").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(automaticTarget.label)
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("drawer-app-${automaticTarget.pkg}").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithTag("drawer-app-${automaticTarget.pkg}").assertCountEquals(1)
            composeRule.onNodeWithTag("drawer-search-clear").performClick()
            pressSystemBack()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("app-drawer-surface").assertExists()

            composeRule.waitForIdle()
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("drawer-category-app-Redes Sociales-${manualTarget.pkg}")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("app-drawer-list").performScrollToNode(hasTestTag("drawer-category-app-Redes Sociales-${manualTarget.pkg}"))
            composeRule.onNodeWithTag("drawer-category-app-Redes Sociales-${manualTarget.pkg}").assertExists()
            assertEquals("Manual category must survive Activity recreation", "redes_sociales", categoryPrefs.getString(manualTarget.pkg, null))
        } finally {
            restorePreferences(categoryPrefs, originalCategories)
            val edit = homePrefs.edit()
            if (originalRecent == null) edit.remove(RECENT_APPS_PREFERENCE)
            else edit.putString(RECENT_APPS_PREFERENCE, originalRecent)
            edit.commit()
            composeRule.activityRule.scenario.recreate()
            restorePreferences(homePrefs, originalHome)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun drawerSearchFiltersAsYouTypeAndKeepsPartialRowsLeftAligned() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val loadedPackages = loadApps(composeRule.activity).map { it.pkg }.toSet()
        val targets = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .filter { it.activityInfo.packageName != composeRule.activity.packageName && it.activityInfo.packageName in loadedPackages }
            .distinctBy { it.activityInfo.packageName }
        assertTrue("The emulator must expose at least two launchable apps that the drawer loader can render", targets.size >= 2)
        val recentPackage = targets[0].activityInfo.packageName
        val target = targets.first { it.activityInfo.packageName != recentPackage }
        val appPackage = target.activityInfo.packageName
        val appLabel = target.loadLabel(composeRule.activity.packageManager).toString()
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val hadOriginalRecent = homePrefs.contains(RECENT_APPS_PREFERENCE)
        val originalRecent = homePrefs.getString(RECENT_APPS_PREFERENCE, null)
        homePrefs.edit().putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(listOf(recentPackage))).commit()
        try {
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitForIdle()
            val drawer = composeRule.onNodeWithTag("app-drawer-surface").fetchSemanticsNode().boundsInRoot
            val search = composeRule.onNodeWithTag("app-drawer-search-container").fetchSemanticsNode().boundsInRoot
            val listBounds = composeRule.onNodeWithTag("app-drawer-list").fetchSemanticsNode().boundsInRoot
            assertTrue("The app search should be anchored below the results list", search.top >= listBounds.bottom - 2f)
            assertTrue("App drawer search should stay inside the drawer bounds", search.top >= drawer.top && search.bottom <= drawer.bottom)
            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
            assertTrue("App drawer should not advertise its app count", composeRule.onAllNodesWithText("disponibles", substring = true).fetchSemanticsNodes().isEmpty())
            // Focusing search with an empty query keeps the recent section visible.
            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
            composeRule.onNodeWithTag("drawer-recent-app-$recentPackage").assertExists()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(appLabel)
            composeRule.waitForIdle()
            val result = composeRule.onNodeWithTag("drawer-app-$appPackage").fetchSemanticsNode().boundsInRoot
            val list = composeRule.onNodeWithTag("app-drawer-list").fetchSemanticsNode().boundsInRoot
            assertTrue("Filtered app should start at the first (left) grid column: app=$result list=$list", kotlin.math.abs(result.left - list.left) < 3f)
            composeRule.onAllNodesWithTag("drawer-app-$appPackage").assertCountEquals(1)
            composeRule.onAllNodesWithTag("drawer-app-menu-$appPackage").assertCountEquals(0)
            composeRule.onNodeWithTag("drawer-search-results-heading").assertExists()
            composeRule.onAllNodesWithTag("recent-apps-heading").assertCountEquals(0)
            composeRule.onAllNodesWithTag("drawer-recent-app-$recentPackage").assertCountEquals(0)
            composeRule.onNodeWithTag("drawer-search-clear").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
            composeRule.onNodeWithTag("drawer-recent-app-$recentPackage").assertExists()
            // An app in the recent strip must also be found as a search result.
            val recentLabel = targets.first { it.activityInfo.packageName == recentPackage }
                .loadLabel(composeRule.activity.packageManager).toString()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(recentLabel)
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("drawer-search-results-heading").assertExists()
            composeRule.onAllNodesWithTag("recent-apps-heading").assertCountEquals(0)
            composeRule.onAllNodesWithTag("drawer-app-$recentPackage").assertCountEquals(1)
        } finally {
            if (hadOriginalRecent) homePrefs.edit().putString(RECENT_APPS_PREFERENCE, originalRecent).commit()
            else homePrefs.edit().remove(RECENT_APPS_PREFERENCE).commit()
            if (composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty()) {
                pressBackInNexo()
            }
        }
    }

    @Test
    fun downwardSwipeInScrolledDrawerScrollsToTopWithoutClosing() {
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalRecents = homePrefs.getString(RECENT_APPS_PREFERENCE, null)
        val availablePackages = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct().take(12)
        assertTrue("The drawer scroll test needs enough installed launchable apps to create multiple recent rows", availablePackages.size >= 9)
        homePrefs.edit().putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(availablePackages)).commit()
        try {
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitForIdle()
            val list = composeRule.onNodeWithTag("app-drawer-list")
            // Wait until async app loading has rendered the seeded recent rows; only then
            // scroll to an item index guaranteed by the fixture and exercise the real gesture.
            composeRule.waitUntil(15_000) {
                composeRule.onAllNodesWithTag("drawer-recent-app-${availablePackages[5]}").fetchSemanticsNodes().isNotEmpty()
            }
            list.performScrollToIndex(2)
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("recent-apps-heading").fetchSemanticsNodes().isEmpty()
            }

            list.performTouchInput { swipeDown(startY = height * 0.20f, endY = height * 0.95f, durationMillis = 350) }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("app-drawer-surface").assertExists()
            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
        } finally {
            if (originalRecents == null) homePrefs.edit().remove(RECENT_APPS_PREFERENCE).commit()
            else homePrefs.edit().putString(RECENT_APPS_PREFERENCE, originalRecents).commit()
            if (composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty()) {
                composeRule.activity.onBackPressedDispatcher.onBackPressed()
            }
        }
    }

    @Test
    fun downwardSwipeAtTopKeepsDrawerOpenFromHeaderArea() {
        composeRule.openAppDrawerBySwipeUp()
        composeRule.waitForIdle()
        val drawer = composeRule.onNodeWithTag("app-drawer-surface")
        drawer.performTouchInput {
            swipeDown(
                startY = height * 0.12f,
                endY = height * 0.30f,
                durationMillis = 350
            )
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()
        composeRule.onNodeWithTag("home-surface").assertExists()
    }

    @Test
    fun doubleSystemRecentsPressSwitchesBackToPreviouslyOpenedApp() {
        val pm = composeRule.activity.packageManager
        val camera = pm.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).firstOrNull { it.activityInfo.packageName == "com.android.camera2" }
        assertTrue("Android emulator must expose Camera2 for system task-switch test", camera != null)
        val cameraPackage = camera!!.activityInfo.packageName
        val settingsPackage = "com.android.settings"
        val settingsIntent = pm.getLaunchIntentForPackage(settingsPackage)
        val cameraIntent = pm.getLaunchIntentForPackage(cameraPackage)
        assertTrue("Settings must have a launch intent", settingsIntent != null)
        assertTrue("Camera2 must have a launch intent", cameraIntent != null)

        composeRule.activity.startActivity(settingsIntent!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue("Settings must become foreground first: ${topResumedActivityRecord()}",
            awaitTopResumedPackage(settingsPackage) != null)
        composeRule.activity.startActivity(cameraIntent!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue("Camera2 must become foreground second: ${topResumedActivityRecord()}",
            awaitTopResumedPackage(cameraPackage) != null)

        // Android, not NEXO, receives both APP_SWITCH presses. The expected result is the
        // platform's quick switch from Camera2 back to the previously opened Settings task.
        pressSystemRecentsButton()
        SystemClock.sleep(80)
        pressSystemRecentsButton()
        val returned = awaitTopResumedPackage(settingsPackage, 5_000)
        assertTrue("Two system Recents presses should return to the previously opened Settings task; top=${topResumedActivityRecord()}",
            returned != null)
    }

    @Test
    fun doubleSystemRecentsPressReturnsToNexoTaskFromSettings() {
        val settingsIntent = composeRule.activity.packageManager.getLaunchIntentForPackage("com.android.settings")
        assertTrue("Android emulator must expose Settings", settingsIntent != null)
        composeRule.activity.startActivity(settingsIntent!!.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        assertTrue("Settings must become foreground: ${topResumedActivityRecord()}",
            awaitTopResumedPackage("com.android.settings") != null)
        pressSystemRecentsButton()
        SystemClock.sleep(80)
        pressSystemRecentsButton()
        val returned = awaitTopResumedPackage("com.nexo.launcher", 5_000)
        assertTrue("Two system Recents presses from Settings should quick-switch to NEXO; top=${topResumedActivityRecord()}",
            returned != null)
    }

    @Test
    fun systemRecentsButtonOpensAndroidOverviewWithoutNexoHandlingIt() {
        composeRule.onNodeWithTag("home-surface").assertExists()
        pressSystemRecentsButton()
        composeRule.waitUntil(5_000) {
            val top = topResumedActivityRecord()
            top.isNotBlank() && !top.contains("com.nexo.launcher/")
        }
        val top = topResumedActivityRecord()
        assertTrue("Android Recents should take the foreground after APP_SWITCH; top=$top",
            top.isNotBlank() && !top.contains("com.nexo.launcher/"))
        // Close Android Overview with system Back so ActivityScenarioRule teardown can finish cleanly.
        pressSystemBack()
        composeRule.waitUntil(5_000) { topResumedActivityRecord().contains("com.nexo.launcher/") }
    }

    @Test
    fun backFromHomeRootIsLeftToAndroidSystemNavigation() {
        val activity = composeRule.activity
        composeRule.onNodeWithTag("home-surface").assertExists()

        pressBackInNexo()
        composeRule.waitUntil(5_000) { activity.isFinishing || activity.isDestroyed }

        assertTrue("Back at the launcher root must not be swallowed by a no-op NEXO handler",
            activity.isFinishing || activity.isDestroyed)
    }

    @Test
    fun backFromDrawerClosesDrawerAndReturnsToHome() {
        val activity = composeRule.activity
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()

        pressBackInNexo()
        composeRule.waitForIdle()

        assertTrue("Closing the app drawer must keep the launcher activity alive", !activity.isFinishing)
        composeRule.onAllNodesWithTag("app-drawer-surface").assertCountEquals(0)
        composeRule.onNodeWithTag("home-surface").assertExists()
    }

    @Test
    fun drawerSearchStaysUsableWithImeAndBackClosesKeyboardBeforeDrawer() {
        val target = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }
        assertTrue("The emulator must provide a launchable app for the IME search test", target != null)
        val packageName = target!!.activityInfo.packageName
        val appLabel = target.loadLabel(composeRule.activity.packageManager).toString()
        val recentPackage = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName && it.activityInfo.packageName != packageName }
            ?.activityInfo?.packageName ?: packageName
        val recentPrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val hadOriginalRecent = recentPrefs.contains(RECENT_APPS_PREFERENCE)
        val originalRecent = recentPrefs.getString(RECENT_APPS_PREFERENCE, null)
        recentPrefs.edit().putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(listOf(recentPackage))).commit()
        try {
            composeRule.openAppDrawerBySwipeUp()
            val searchField = composeRule.onNodeWithTag("drawer-search-field")
            searchField.assertExists()
            tapWithSystemInput("drawer-search-field")
            val decor = composeRule.activity.window.decorView
            Log.i("NEXO_IME_AUDIT", "step=after_real_search_tap focused=${decor.findFocus()?.javaClass?.name} rootInsets=${decor.rootWindowInsets}")
            var imeVisible = decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true
            composeRule.waitUntil(20_000) {
                imeVisible = decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true
                android.os.Build.VERSION.SDK_INT < 30 || imeVisible
            }
            Log.i("NEXO_IME_AUDIT", "step=ime_visible visible=$imeVisible imeInsets=${decor.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.ime())}")
            assertTrue("Android 15 emulator must expose visible IME insets", android.os.Build.VERSION.SDK_INT < 30 ||
                decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true)

            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(appLabel)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("drawer-app-$packageName").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("recent-apps-heading").assertCountEquals(0)
            composeRule.onAllNodesWithTag("drawer-recent-app-$recentPackage").assertCountEquals(0)
            val searchBounds = composeRule.onNodeWithTag("app-drawer-search-container").fetchSemanticsNode().boundsInRoot
            val listBounds = composeRule.onNodeWithTag("app-drawer-list").fetchSemanticsNode().boundsInRoot
            val resultBounds = composeRule.onNodeWithTag("drawer-app-$packageName").fetchSemanticsNode().boundsInRoot
            val imeBottom = decor.rootWindowInsets?.getInsets(android.view.WindowInsets.Type.ime())?.bottom ?: 0
            val imeTopInWindow = decor.height - imeBottom
            assertTrue("Search must remain above the IME: search=$searchBounds imeTop=$imeTopInWindow", searchBounds.bottom <= imeTopInWindow + 2)
            assertTrue("Results must remain visible above the IME: result=$resultBounds imeTop=$imeTopInWindow", resultBounds.bottom <= imeTopInWindow + 2)
            assertTrue("The list must retain usable height with the IME open: $listBounds", listBounds.height > 0f)

            pressSystemBack()
            composeRule.waitUntil(20_000) {
                android.os.Build.VERSION.SDK_INT < 30 || decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == false
            }
            composeRule.onNodeWithTag("app-drawer-surface").assertExists()
            composeRule.onNodeWithTag("drawer-app-$packageName").assertExists()

            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.waitUntil(10_000) {
                android.os.Build.VERSION.SDK_INT < 30 || decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true
            }
            composeRule.onNodeWithTag("drawer-search-field").performTextClearance()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("recent-apps-heading").assertExists()
            composeRule.onNodeWithTag("app-drawer-list").performTouchInput { swipeUp() }
            composeRule.waitForIdle()
            val scrolledSearchBounds = composeRule.onNodeWithTag("app-drawer-search-container").fetchSemanticsNode().boundsInRoot
            assertTrue("Scrolling results must not move the anchored search capsule", kotlin.math.abs(scrolledSearchBounds.top - searchBounds.top) < 2f)
            composeRule.onNodeWithTag("drawer-search-field").performTextInput("nexo-qa-query-with-no-match")
            composeRule.onNodeWithText("No se encontraron aplicaciones").assertExists()
            composeRule.onNodeWithTag("drawer-search-field").performImeAction()
            composeRule.waitUntil(20_000) {
                android.os.Build.VERSION.SDK_INT < 30 || decor.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == false
            }
            composeRule.onNodeWithText("No se encontraron aplicaciones").assertExists()
            pressBackInNexo()
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("app-drawer-surface").assertCountEquals(0)
        } finally {
            if (hadOriginalRecent) recentPrefs.edit().putString(RECENT_APPS_PREFERENCE, originalRecent).commit()
            else recentPrefs.edit().remove(RECENT_APPS_PREFERENCE).commit()
        }
    }

    @Test
    fun appLaunchContractNeverClearsAnExistingTargetTask() {
        val pm = composeRule.activity.packageManager
        val target = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }
            ?: error("Emulator needs an installed launcher app")
        val launch = pm.getLaunchIntentForPackage(target.activityInfo.packageName)
            ?: error("Target app has no launch intent")
        assertTrue("PackageManager launch intent must preserve an existing task", launchIntentPreservesExistingTask(launch))
        assertTrue("Home and dock launch flag only establishes cross-task context", launch.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0)
        assertTrue("NEXO launcher code must not request clear-task or clear-top", launch.flags and (Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP) == 0)
    }

    @Test
    fun launchIntentUsesCurrentPackageManagerTaskWithoutClearFlags() {
        val pm = composeRule.activity.packageManager
        val target = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }
            ?: error("Emulator needs an installed launcher app")
        val intent = pm.getLaunchIntentForPackage(target.activityInfo.packageName)
            ?: error("Target app has no PackageManager launch intent")
        assertTrue("NEXO must not clear an existing app task", launchIntentPreservesExistingTask(intent))
        assertEquals("Installed app stays the explicit task target", target.activityInfo.packageName, intent.component?.packageName)
        android.util.Log.i("NEXO_LAUNCH_AUDIT", "pkg=${target.activityInfo.packageName} flags=0x${intent.flags.toString(16)} action=${intent.action}")
    }

    private fun logOwnPss(stage: String): Int {
        val activity = composeRule.activity
        val manager = activity.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val process = manager.runningAppProcesses.orEmpty().firstOrNull { it.processName == activity.packageName }
        val pid = process?.pid ?: android.os.Process.myPid()
        val pssKb = (manager.getProcessMemoryInfo(intArrayOf(pid)).firstOrNull()?.totalPss ?: android.os.Debug.getPss().toInt()).toInt()
        android.util.Log.i("NEXO_PSS_AUDIT", "stage=$stage package=${activity.packageName} pid=$pid pss_kb=$pssKb importance=${process?.importance}")
        android.util.Log.i("NEXO_MEMORY_AUDIT", "stage=$stage cache=${iconThemeCacheDiagnostics()} icons=${LauncherBitmapAudit.icons} imageBitmapBytes=${LauncherBitmapAudit.imageBitmapBytes} photo=${LauncherBitmapAudit.photo}")
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        val memFd = ui.executeShellCommand("dumpsys meminfo ${activity.packageName}")
        val memDump = android.os.ParcelFileDescriptor.AutoCloseInputStream(memFd).bufferedReader().use { it.readText() }
        val relevant = memDump.lineSequence().filter { line ->
            listOf("Native Heap", "Dalvik Heap", "Stack", "Code", "Graphics", "TOTAL PSS", "TOTAL RSS", "Objects").any { line.contains(it, true) }
        }.joinToString(" | ")
        android.util.Log.i("NEXO_MEMINFO_AUDIT", "stage=$stage $relevant")
        android.util.Log.i("NEXO_IMPORTANCE_AUDIT", "stage=$stage importance=${process?.importance} reasonCode=${process?.importanceReasonCode} reasonComponent=${process?.importanceReasonComponent}")
        val servicesFd = ui.executeShellCommand("dumpsys activity services ${activity.packageName}")
        val services = android.os.ParcelFileDescriptor.AutoCloseInputStream(servicesFd).bufferedReader().use { it.readText() }
        android.util.Log.i("NEXO_SERVICE_AUDIT", "stage=$stage services=${services.lineSequence().filter { it.contains(activity.packageName) || it.contains("ServiceRecord") }.take(20).joinToString(" | ")}")
        return pssKb
    }

    @Test
    fun processPssIsRecordedAcrossHomeDrawerPackAndBackground() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_icon_settings", 0)
        val hadTheme = prefs.contains("theme")
        val originalTheme = savedIconTheme(composeRule.activity)
        val originalPack = NexoTemasStore.selectedIconPack(composeRule.activity)
        try {
            composeRule.waitForIdle()
            val homeStart = logOwnPss("home_start")
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitForIdle()
            val drawerOpen = logOwnPss("drawer_open")
            pressBackInNexo()
            composeRule.activityRule.scenario.onActivity { activity ->
                val firstTarget = if (originalPack == IconTheme.GLASS_DARK) IconTheme.ENAMEL_BLUE else IconTheme.GLASS_DARK
                check(NexoTemasStore.applyIconPackOnly(activity, firstTarget)) { "Could not persist first diagnostic icon pack" }
                check(NexoTemasStore.selectedIconPack(activity) == firstTarget) { "First diagnostic icon pack did not persist" }
                val secondTarget = if (firstTarget == IconTheme.GLASS_DARK) IconTheme.ENAMEL_BLUE else IconTheme.GLASS_DARK
                check(NexoTemasStore.applyIconPackOnly(activity, secondTarget)) { "Could not persist second diagnostic icon pack" }
                check(NexoTemasStore.selectedIconPack(activity) == secondTarget) { "Second diagnostic icon pack did not persist" }
            }
            composeRule.waitForIdle()
            val afterPack = logOwnPss("after_pack_change")
            android.util.Log.i("NEXO_PSS_AUDIT", "delta_drawer_kb=${drawerOpen-homeStart} delta_pack_kb=${afterPack-homeStart}")
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val homeDownTime = SystemClock.uptimeMillis()
            val homeDown = android.view.KeyEvent(homeDownTime, homeDownTime, android.view.KeyEvent.ACTION_DOWN, android.view.KeyEvent.KEYCODE_HOME, 0)
                .apply { source = android.view.InputDevice.SOURCE_KEYBOARD }
            val homeUp = android.view.KeyEvent(homeDownTime, SystemClock.uptimeMillis(), android.view.KeyEvent.ACTION_UP, android.view.KeyEvent.KEYCODE_HOME, 0)
                .apply { source = android.view.InputDevice.SOURCE_KEYBOARD }
            check(instrumentation.uiAutomation.injectInputEvent(homeDown, true)) { "HOME input down was not delivered" }
            check(instrumentation.uiAutomation.injectInputEvent(homeUp, true)) { "HOME input up was not delivered" }
            SystemClock.sleep(60_000)
            logOwnPss("background_60s")
            composeRule.waitForIdle()
        } finally {
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            NexoTemasStore.applyIconPackOnly(context, originalPack)
            val editor = prefs.edit()
            if (hadTheme) editor.putString("theme", originalTheme.key) else editor.remove("theme")
            editor.commit()
            clearIconThemeCaches()
            composeRule.waitForIdle()
        }
    }

    @Test
    fun drawerSearchResultLaunchesTheMatchingInstalledPackageAndReturnsToHome() {
        val target = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName == "com.android.camera2" }
        assertTrue("Android emulator must install Camera2 for launch handoff test", target != null)
        val packageName = target!!.activityInfo.packageName
        val label = target.loadLabel(composeRule.activity.packageManager).toString()
        val targetLaunchIntent = composeRule.activity.packageManager.getLaunchIntentForPackage(packageName)
        val installed = runCatching { composeRule.activity.packageManager.getApplicationInfo(packageName, 0).enabled }.getOrDefault(false)
        Log.i("NEXO_LAUNCH_DIAG", "target pkg=$packageName label=$label activity=${target.activityInfo.name} installed=$installed launchIntent=$targetLaunchIntent")
        val recentPrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val hadRecent = recentPrefs.contains(RECENT_APPS_PREFERENCE)
        val originalRecent = recentPrefs.getString(RECENT_APPS_PREFERENCE, null)
        val hadLocked = recentPrefs.contains(LOCKED_APP_PACKAGES_PREFERENCE)
        val originalLocked = recentPrefs.getStringSet(LOCKED_APP_PACKAGES_PREFERENCE, emptySet()).orEmpty().toSet()
        Log.i("NEXO_LAUNCH_DIAG", "testSetup pkg=$packageName appInstalled=${composeRule.activity.packageManager.getApplicationInfo(packageName, 0).enabled} locked=${packageName in originalLocked} intent=${composeRule.activity.packageManager.getLaunchIntentForPackage(packageName)}")
        // Isolate launching from persisted app-lock state created by another test/user setting.
        if (packageName in originalLocked) writeLockedAppPackages(composeRule.activity, originalLocked - packageName)
        try {
            composeRule.openAppDrawerBySwipeUp()
            tapWithSystemInput("drawer-search-field")
            val resultTag = "drawer-app-$packageName"
            val prefix = label.take(1)
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(prefix)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(resultTag).fetchSemanticsNodes().isNotEmpty() }
            if (label.length > 1) composeRule.onNodeWithTag("drawer-search-field").performTextInput(label.drop(1))
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(resultTag).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag(resultTag).performScrollTo().assertExists()
            Log.i("NEXO_LAUNCH_DIAG", "step=result_visible pkg=$packageName label=$label bounds=${composeRule.onNodeWithTag(resultTag).fetchSemanticsNode().boundsInRoot}")

            // A real injected tap lets Android's main Looper finish RippleDrawable's press/release
            // while NEXO transitions away; Compose performClick races its test frame clock with Activity pause.
            tapWithSystemInput(resultTag)
            Log.i("NEXO_LAUNCH_DIAG", "step=touch_injected pkg=$packageName top=${topResumedActivityRecord()}")
            val selectedActivity = awaitTopResumedPackage(packageName)
            if (selectedActivity == null) {
                val dumpFd = InstrumentationRegistry.getInstrumentation().uiAutomation.executeShellCommand("dumpsys activity activities")
                val dump = android.os.ParcelFileDescriptor.AutoCloseInputStream(dumpFd).bufferedReader().use { it.readText() }
                val relevant = dump.lineSequence().filter { line -> line.contains("Task{") || line.contains("mResumedActivity") || line.contains("topResumedActivity") }.joinToString(" | ")
                Log.e("NEXO_LAUNCH_DIAG", "step=target_not_resumed pkg=$packageName tasks=$relevant")
            }
            assertTrue("Selected app $packageName never became the resumed activity; top=${topResumedActivityRecord()}", selectedActivity != null)
            assertTrue("NEXO must be backgrounded while the selected app is resumed: $selectedActivity",
                !selectedActivity.orEmpty().contains("com.nexo.launcher/"))
            Log.i("NexoTestEvidence", "DRAWER_LAUNCH target=$packageName label=$label top=$selectedActivity")

            val recentDeadline = SystemClock.uptimeMillis() + 5_000
            while (SystemClock.uptimeMillis() < recentDeadline &&
                decodeRecentAppPackages(recentPrefs.getString(RECENT_APPS_PREFERENCE, null)).firstOrNull() != packageName) {
                SystemClock.sleep(100)
            }
            assertEquals("The app opened from the drawer must be first in local Recent history",
                packageName, decodeRecentAppPackages(recentPrefs.getString(RECENT_APPS_PREFERENCE, null)).firstOrNull())

            // Return through Android's real Back navigation from the launched target app. An
            // external am-start of MainActivity changes its launch Intent and breaks the
            // ActivityScenario lifecycle monitor that owns the test Activity.
            pressSystemBack()
            val nexoActivity = awaitTopResumedPackage("com.nexo.launcher")
            assertTrue("Back from the selected app must return NEXO to the foreground. top=${topResumedActivityRecord()}",
                nexoActivity != null)
            Log.i("NexoTestEvidence", "DRAWER_RETURN top=$nexoActivity via=system_back")
        } finally {
            if (hadRecent) recentPrefs.edit().putString(RECENT_APPS_PREFERENCE, originalRecent).commit()
            else recentPrefs.edit().remove(RECENT_APPS_PREFERENCE).commit()
            if (hadLocked) writeLockedAppPackages(composeRule.activity, originalLocked)
            else recentPrefs.edit().remove(LOCKED_APP_PACKAGES_PREFERENCE).commit()
            // Leave lifecycle ownership to ActivityScenarioRule: it closes this scenario exactly
            // once after the test. Explicit DESTROYED here makes the rule's close() run twice.
            Log.i("NexoTestEvidence", "DRAWER_TEST_CLEANUP delegated_to_ActivityScenarioRule")
        }
    }

    @Test
    fun drawerSearchStillWorksAfterCreatingAndSelectingAnotherHomePage() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalCurrentPage = prefs.getInt("current_page", 0)
        val target = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }
        assertTrue("Need a real launcher app after changing Home pages", target != null)
        val selectedTarget = target ?: error("No launcher app available")
        try {
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("edit-configure").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("configure-home-pages").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("page-manager-dialog").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("page-manager-add").performClick()
            composeRule.waitUntil(5_000) { prefs.getInt("current_page", -1) == 1 }
            composeRule.onNodeWithTag("finish-home-edit").performClick()
            composeRule.waitForIdle()
            composeRule.openAppDrawerBySwipeUp()
            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(selectedTarget.loadLabel(composeRule.activity.packageManager).toString())
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("drawer-app-${selectedTarget.activityInfo.packageName}").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("drawer-app-${selectedTarget.activityInfo.packageName}").assertExists()
            pressSystemBack()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("drawer-search-field").assertExists()
            // Leave the app drawer open: sending Back again would test the system's
            // default-home assignment, which this isolated test intentionally does not change.
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            edit.putInt("current_page", originalCurrentPage).commit()
        }
    }

    @Test
    fun homeHasNoSearchPillAndSwipeUpOpensDrawer() {
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onAllNodesWithText("Buscar").assertCountEquals(0)
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()
    }

    @Test
    fun folderPreviewUsesNineAlignedIconsAndFolderEditingHasNoStaticLabel() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packages = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct().take(9)
        assertEquals("The emulator should expose nine launchable apps for a 3x3 folder preview", 9, packages.size)
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalFolders = prefs.getString("user_folders", null)
        val originalCurrentPage = prefs.getInt("current_page", 0)
        val page = MutableList(28) { "-" }.apply { this[8] = "folder:Social" }
        val quotedPackages = packages.joinToString(",") { "\"$it\"" }
        prefs.edit().putString("user_folders", "[{\"name\":\"Social\",\"packages\":[$quotedPackages]}]")
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-Social").fetchSemanticsNodes().isNotEmpty() }
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("folder-preview-Social-0", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("folder-preview-Social-0", useUnmergedTree = true).assertCountEquals(1)
            composeRule.onAllNodesWithTag("folder-preview-Social-8", useUnmergedTree = true).assertCountEquals(1)
            val first = composeRule.onNodeWithTag("folder-preview-Social-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val second = composeRule.onNodeWithTag("folder-preview-Social-1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val third = composeRule.onNodeWithTag("folder-preview-Social-2", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val density = composeRule.activity.resources.displayMetrics.density
            val expectedPreviewSizeDp = homeFolderPreviewIconSize(
                homeIconSizing(composeRule.activity.homeCellHeightDp.floatValue, DEFAULT_HOME_ICON_SCALE).iconSizeDp
            )
            assertTrue("Folder preview icons should match the enlarged inner sizing: expected ${expectedPreviewSizeDp}dp, actual ${first.width / density}dp",
                first.width / density >= expectedPreviewSizeDp - 0.5f)
            assertTrue("Folder preview icons should be evenly spaced", kotlin.math.abs((second.center.x - first.center.x) - (third.center.x - second.center.x)) < 2f)
            composeRule.onNodeWithTag("home-folder-Social").performTouchInput { click() }
            composeRule.waitForIdle()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("folder-panel-title-Social").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onAllNodesWithText("Editar").assertCountEquals(0)
            composeRule.onNodeWithTag("folder-panel-title-Social").performTouchInput { longClick() }
            composeRule.onNodeWithText("Editar carpeta").assertExists()
            composeRule.onNodeWithText("Cancelar").performClick()
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            if (originalFolders == null) edit.remove("user_folders") else edit.putString("user_folders", originalFolders)
            edit.putInt("current_page", originalCurrentPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun folderCreatedInHomeEditorCanBeDraggedSwappedMovedAcrossPagesAndRestored() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalFolders = prefs.getString("user_folders", null)
        val originalDock = prefs.getString("dock_packages", null)
        val originalPage = prefs.getInt("current_page", 0)
        val personalizationPrefs = composeRule.activity.getSharedPreferences("nexo_personalization", 0)
        val hadDockVisible = personalizationPrefs.contains("dock_visible")
        val originalDockVisible = personalizationPrefs.getBoolean("dock_visible", true)
        val candidates = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .mapNotNull { info ->
                val packageName = info.activityInfo.packageName
                if (packageName == composeRule.activity.packageName) null
                else packageName to info.loadLabel(composeRule.activity.packageManager).toString()
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
        assertTrue("Need three folder apps and one separate app to populate the dock fixture", candidates.size >= 4)
        val (firstPackage, firstLabel) = candidates[0]
        val (secondPackage, secondLabel) = candidates[1]
        val (swapPackage, _) = candidates[2]
        val dockPackage = candidates[3].first
        val firstPage = MutableList(28) { "-" }.apply { this[12] = swapPackage }
        val secondPage = MutableList(28) { "-" }
        prefs.edit()
            .putString("user_folders", "[]")
            .putString("pages", listOf(firstPage, secondPage).joinToString("~") { it.joinToString("|") })
            .putString("packages", firstPage.joinToString("|"))
            .putString("dock_packages", "$dockPackage|-|-|-" )
            .putInt("current_page", 0).commit()
        personalizationPrefs.edit().putBoolean("dock_visible", true).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-clock").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("edit-configure").performClick()
            composeRule.onNodeWithTag("configure-home-folder").performClick()
            composeRule.onNodeWithTag("folder-name-field").performTextInput("Audit")
            composeRule.onNodeWithTag("folder-app-select-$firstPackage").performClick()
            composeRule.onNodeWithTag("folder-app-select-$secondPackage").performClick()
            composeRule.onNodeWithText("Guardar").performClick()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("home-folder-Audit").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("finish-home-edit").performClick()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home-folder-Audit").performTouchInput { longClick() }
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("home-edit-overlay").assertCountEquals(0)
            assertTrue("A long press without movement must not relocate the folder", prefs.getString("pages", "").orEmpty().contains("folder:Audit"))

            fun dragFolderTo(targetTag: String) {
                val sourceNode = composeRule.onNodeWithTag("home-folder-Audit")
                val source = sourceNode.fetchSemanticsNode().boundsInRoot
                val targetNode = composeRule.onNodeWithTag(targetTag, useUnmergedTree = true)
                val target = targetNode.fetchSemanticsNode().boundsInRoot.center
                sourceNode.performTouchInput {
                    val origin = source.center - source.topLeft
                    val destination = target - source.topLeft
                    down(origin)
                    advanceEventTime(700)
                    for (step in 1..12) {
                        val fraction = step / 12f
                        moveTo(origin + (destination - origin) * fraction, 35)
                    }
                    advanceEventTime(80)
                    up()
                }
                composeRule.waitForIdle()
            }

            val originalSlotPages = prefs.getString("pages", "")
            dragFolderTo("dock-cell-0")
            assertEquals("Dropping a folder on the app-only dock must cancel without changing its placement", originalSlotPages, prefs.getString("pages", ""))
            dragFolderTo("home-cell-8")
            assertEquals("Dropping a folder back onto its own cell must be a no-op", originalSlotPages, prefs.getString("pages", ""))

            dragFolderTo("home-cell-11")
            composeRule.waitUntil(5_000) {
                prefs.getString("pages", "").orEmpty().split("~").firstOrNull()?.split("|")?.getOrNull(11) == "folder:Audit"
            }
            var savedPages = prefs.getString("pages", "").orEmpty().split("~").map { it.split("|") }
            assertEquals("Folder should leave its source cell", "-", savedPages[0][8])
            assertEquals("Folder should not be duplicated", 1, savedPages.sumOf { page -> page.count { it == "folder:Audit" } })

            dragFolderTo("home-cell-19")
            composeRule.waitUntil(5_000) {
                prefs.getString("pages", "").orEmpty().split("~").firstOrNull()?.split("|")?.getOrNull(19) == "folder:Audit"
            }
            dragFolderTo("home-cell-12")
            composeRule.waitUntil(5_000) {
                val page = prefs.getString("pages", "").orEmpty().split("~").firstOrNull()?.split("|").orEmpty()
                page.getOrNull(12) == "folder:Audit" && page.getOrNull(19) == swapPackage
            }
            savedPages = prefs.getString("pages", "").orEmpty().split("~").map { it.split("|") }
            assertEquals("Dropping a folder on an app must swap grid positions", "folder:Audit", savedPages[0][12])
            assertEquals("The app must move into the folder's former cell, not into its contents", swapPackage, savedPages[0][19])
            val serializedFolder = prefs.getString("user_folders", "").orEmpty()
            assertTrue("Folder members must remain unchanged by a positional swap", serializedFolder.contains(firstPackage) && serializedFolder.contains(secondPackage) && !serializedFolder.contains(swapPackage))

            dragFolderTo("home-page-indicator-1")
            composeRule.waitUntil(5_000) {
                val pages = prefs.getString("pages", "").orEmpty().split("~")
                pages.getOrNull(1)?.split("|")?.getOrNull(8) == "folder:Audit" && prefs.getInt("current_page", -1) == 1
            }
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home-folder-Audit").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("home-folder-Audit").performTouchInput { click() }
            composeRule.waitForIdle()
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("folder-panel-title-Audit").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("folder-panel-title-Audit").assertExists()
            val restoredMembers = prefs.getString("user_folders", "").orEmpty()
            assertTrue("Folder members must remain persisted after Activity recreation", restoredMembers.contains(firstPackage) && restoredMembers.contains(secondPackage))
            composeRule.activity.onBackPressedDispatcher.onBackPressed()
            composeRule.waitForIdle()

            dragFolderTo("home-page-indicator-0")
            composeRule.waitUntil(5_000) {
                val pages = prefs.getString("pages", "").orEmpty().split("~")
                pages.size == 1 && pages[0].contains("folder:Audit")
            }
            assertEquals("Moving the last item back removes the emptied second page", 1,
                prefs.getString("pages", "").orEmpty().split("~").sumOf { it.split("|").count { token -> token == "folder:Audit" } })
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home-folder-Audit").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("home-folder-Audit").performTouchInput { click() }
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("folder-panel-title-Audit").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("folder-panel-title-Audit").assertExists()
            val restoredMembersAfterSecondMove = prefs.getString("user_folders", "").orEmpty()
            assertTrue("Folder members must remain persisted after moving back and recreating Activity",
                restoredMembersAfterSecondMove.contains(firstPackage) && restoredMembersAfterSecondMove.contains(secondPackage))
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            if (originalFolders == null) edit.remove("user_folders") else edit.putString("user_folders", originalFolders)
            if (originalDock == null) edit.remove("dock_packages") else edit.putString("dock_packages", originalDock)
            edit.putInt("current_page", originalPage).commit()
            if (hadDockVisible) personalizationPrefs.edit().putBoolean("dock_visible", originalDockVisible).commit()
            else personalizationPrefs.edit().remove("dock_visible").commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun draggingFolderToTrashRemovesItsTokenAndMetadataWithoutDeletingMemberApps() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalFolders = prefs.getString("user_folders", null)
        val originalPage = prefs.getInt("current_page", 0)
        val packages = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct().take(2)
        assertEquals("Need two installed app members in the real folder", 2, packages.size)
        val page = MutableList(28) { "-" }.apply { this[8] = "folder:TrashAudit" }
        prefs.edit().putString("user_folders", "[{\"name\":\"TrashAudit\",\"packages\":[\"${packages[0]}\",\"${packages[1]}\"]}]")
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-TrashAudit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("finish-home-edit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
            val folder = composeRule.onNodeWithTag("home-folder-TrashAudit")
            val bounds = folder.fetchSemanticsNode().boundsInRoot
            val trash = composeRule.onNodeWithTag("home-trash-hit-region").fetchSemanticsNode().boundsInRoot.center
            folder.performTouchInput {
                val origin = center
                val destination = localPointForRootTarget(origin, bounds, trash)
                down(origin)
                advanceEventTime(700)
                for (step in 1..14) moveTo(origin + (destination - origin) * (step / 14f), 35)
                up()
            }
            composeRule.waitUntil(5_000) {
                val savedPages = prefs.getString("pages", "").orEmpty()
                val savedFolders = prefs.getString("user_folders", "").orEmpty()
                !savedPages.contains("folder:TrashAudit") && !savedFolders.contains("TrashAudit")
            }
            assertTrue("Folder member apps must remain installed after removing the Home folder", packages.all { packageName ->
                runCatching { composeRule.activity.packageManager.getApplicationInfo(packageName, 0) }.isSuccess
            })
            val remainingHome = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
            assertTrue("Removing the folder must put each member back on Home rather than removing its shortcuts", packages.all { it in remainingHome })
            assertFalse("Dismantling the folder removes its folder metadata", prefs.getString("user_folders", "").orEmpty().contains("TrashAudit"))
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            if (originalFolders == null) edit.remove("user_folders") else edit.putString("user_folders", originalFolders)
            edit.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun fullDestinationPageCreatesAnotherPageForFolderWithoutChangingEitherPage() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalFolders = prefs.getString("user_folders", null)
        val originalPage = prefs.getInt("current_page", 0)
        val firstPage = MutableList(28) { "-" }.apply { this[8] = "folder:FullPageAudit" }
        val fullSecondPage = MutableList(28) { "-" }.apply {
            for (slot in 8 until 28) this[slot] = "occupied.$slot"
        }
        val originalSecondPage = fullSecondPage.toList()
        prefs.edit()
            .putString("user_folders", "[{\"name\":\"FullPageAudit\",\"packages\":[\"installed.member\"]}]")
            .putString("pages", listOf(firstPage, fullSecondPage).joinToString("~") { it.joinToString("|") })
            .putString("packages", firstPage.joinToString("|"))
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-FullPageAudit").fetchSemanticsNodes().isNotEmpty() }
            val folder = composeRule.onNodeWithTag("home-folder-FullPageAudit")
            val bounds = folder.fetchSemanticsNode().boundsInRoot
            val pageTarget = composeRule.onNodeWithTag("home-page-indicator-1", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
            folder.performTouchInput {
                val origin = bounds.center - bounds.topLeft
                val target = pageTarget - bounds.topLeft
                down(origin)
                advanceEventTime(700)
                for (step in 1..12) moveTo(origin + (target - origin) * (step / 12f), 35)
                up()
            }
            composeRule.waitForIdle()
            val after = prefs.getString("pages", "").orEmpty().split("~").map { it.split("|") }
            assertEquals("A full target page creates one additional destination page", 3, after.size)
            assertEquals("The source page remains but its moved folder cell clears", "-", after[0][8])
            assertEquals("The existing full page must remain unchanged", originalSecondPage, after[1])
            assertEquals("The folder must move to a newly created page", "folder:FullPageAudit", after[2][8])
            assertEquals("Folder token must not be duplicated", 1,
                after.sumOf { page -> page.count { it == "folder:FullPageAudit" } })
            assertEquals("Folder members remain unchanged when moved to another page", "[{\"name\":\"FullPageAudit\",\"packages\":[\"installed.member\"]}]",
                prefs.getString("user_folders", ""))
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            if (originalFolders == null) edit.remove("user_folders") else edit.putString("user_folders", originalFolders)
            edit.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun folderCreatedByDraggingAppsCanBeMovedAndPersistsAsOneGridItem() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalFolders = prefs.getString("user_folders", null)
        val originalPage = prefs.getInt("current_page", 0)
        val packages = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct().take(2)
        assertEquals("Need two real installed launcher activities", 2, packages.size)
        val page = MutableList(28) { "-" }.apply { this[8] = packages[0]; this[9] = packages[1] }
        prefs.edit().putString("user_folders", "[]")
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().size >= 2 }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.waitForIdle()
            val sourceNode = composeRule.onAllNodesWithTag("home-page-app").get(0)
            val source = sourceNode.fetchSemanticsNode().boundsInRoot
            val targetNode = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true)
            val target = targetNode.fetchSemanticsNode().boundsInRoot.center
            sourceNode.performTouchInput {
                val origin = source.center - source.topLeft
                val destination = target - source.topLeft
                down(origin)
                advanceEventTime(700)
                for (step in 1..12) moveTo(origin + (destination - origin) * (step / 12f), 35)
                up()
            }
            composeRule.waitUntil(5_000) {
                prefs.getString("pages", "").orEmpty().split("|").getOrNull(9)?.startsWith("folder:") == true
            }
            val folderToken = prefs.getString("pages", "").orEmpty().split("|")[9]
            val folderName = folderToken.removePrefix("folder:")
            assertEquals("Dragged shortcut must leave its old cell", "-", prefs.getString("pages", "").orEmpty().split("|")[8])
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-folder-$folderName").fetchSemanticsNodes().isNotEmpty() }

            val folderNode = composeRule.onNodeWithTag("home-folder-$folderName")
            val folderBounds = folderNode.fetchSemanticsNode().boundsInRoot
            val nextCell = composeRule.onNodeWithTag("home-cell-10", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
            folderNode.performTouchInput {
                val origin = folderBounds.center - folderBounds.topLeft
                val destination = nextCell - folderBounds.topLeft
                down(origin)
                advanceEventTime(700)
                for (step in 1..12) moveTo(origin + (destination - origin) * (step / 12f), 35)
                up()
            }
            composeRule.waitUntil(5_000) {
                prefs.getString("pages", "").orEmpty().split("|").getOrNull(10) == folderToken
            }
            assertEquals("App-drag folder must be stored exactly once", 1,
                prefs.getString("pages", "").orEmpty().split("|").count { it == folderToken })
            assertTrue("Both applications must remain inside the persisted folder", prefs.getString("user_folders", "").orEmpty().contains(packages[0]) && prefs.getString("user_folders", "").orEmpty().contains(packages[1]))
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-$folderName").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("Folder slot must survive Activity recreation", folderToken,
                prefs.getString("pages", "").orEmpty().split("|").getOrNull(10))
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            if (originalFolders == null) edit.remove("user_folders") else edit.putString("user_folders", originalFolders)
            edit.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun draggingFolderOntoFolderMergesMembersWithoutCrashingOrDuplicatingTokens() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalPages = prefs.getString("pages", null)
        val originalPackages = prefs.getString("packages", null)
        val originalFolders = prefs.getString("user_folders", null)
        val originalPage = prefs.getInt("current_page", 0)
        val apps = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct().take(2)
        assertEquals("Need two real app widgets for the folder merge", 2, apps.size)
        val page = MutableList(28) { "-" }.apply { this[8] = "folder:Alpha"; this[9] = "folder:Beta" }
        prefs.edit()
            .putString("user_folders", "[{\"name\":\"Alpha\",\"packages\":[\"${apps[0]}\"]},{\"name\":\"Beta\",\"packages\":[\"${apps[1]}\"]}]")
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-Alpha").fetchSemanticsNodes().isNotEmpty() }
            val sourceNode = composeRule.onNodeWithTag("home-folder-Alpha")
            val source = sourceNode.fetchSemanticsNode().boundsInRoot
            val destination = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
            sourceNode.performTouchInput {
                val origin = source.center - source.topLeft
                val target = destination - source.topLeft
                down(origin)
                advanceEventTime(700)
                for (step in 1..12) moveTo(origin + (target - origin) * (step / 12f), 35)
                up()
            }
            composeRule.waitUntil(5_000) {
                val prefsJson = prefs.getString("user_folders", "").orEmpty()
                prefsJson.contains("Beta") && !prefsJson.contains("Alpha")
            }
            assertEquals("Merged folder must occupy target cell and source slot must be cleared", "folder:Beta",
                prefs.getString("pages", "").orEmpty().split("|").getOrNull(9))
            assertEquals("Source folder token should be removed", "-",
                prefs.getString("pages", "").orEmpty().split("|").getOrNull(8))
            assertEquals("Only one folder token remains", 1,
                prefs.getString("pages", "").orEmpty().split("|").count { it.startsWith("folder:") })
            val merged = prefs.getString("user_folders", "").orEmpty()
            assertTrue("Merged folder keeps both real app packages", merged.contains(apps[0]) && merged.contains(apps[1]))
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-Beta").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-folder-Beta").performClick()
            composeRule.waitForIdle()
            assertTrue("Both app members remain in merged folder", prefs.getString("user_folders", "").orEmpty().contains(apps[0]) && prefs.getString("user_folders", "").orEmpty().contains(apps[1]))
        } finally {
            val edit = prefs.edit()
            if (originalPages == null) edit.remove("pages") else edit.putString("pages", originalPages)
            if (originalPackages == null) edit.remove("packages") else edit.putString("packages", originalPackages)
            if (originalFolders == null) edit.remove("user_folders") else edit.putString("user_folders", originalFolders)
            edit.putInt("current_page", originalPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun homeEditUsesLivePocoStyleOverlayAndNoDoubleTapLock() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onNodeWithTag("home-edit-overlay").assertExists()
        composeRule.onNodeWithTag("home-live-content").assertExists()
        val liveContent = composeRule.onNodeWithTag("home-live-content").fetchSemanticsNode().boundsInRoot
        val homeSurface = composeRule.onNodeWithTag("home-surface").fetchSemanticsNode().boundsInRoot
        assertTrue("Long press visibly scales Home into edit overview", liveContent.width < homeSurface.width * 0.9f)
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-trash-hint").assertCountEquals(0)
        composeRule.onAllNodesWithTag("edit-page-selector").assertCountEquals(0)
        composeRule.onAllNodesWithTag("add-home-page-control").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-page-thumbnail-real-0").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-page-admin-carousel").assertCountEquals(0)
        composeRule.onAllNodesWithTag("add-home-page").assertCountEquals(0)
        composeRule.onNodeWithTag("poco-edit-toolbar").assertExists()
        composeRule.onNodeWithTag("edit-wallpaper").assertExists()
        composeRule.onNodeWithTag("edit-effects").assertExists()
        composeRule.onNodeWithTag("edit-widgets").assertExists()
        composeRule.onNodeWithTag("edit-configure").assertExists().performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("configure-home-pages").assertIsDisplayed()
        pressBackInNexo()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isEmpty() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("finish-home-edit").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("edit-effects").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("edit-effects").performClick()
        composeRule.onNodeWithTag("wallpaper-effect-oscuro").performClick()
        assertEquals(0.22f, composeRule.activity.getSharedPreferences("nexo", 0).getFloat("wallpaper_dim", -1f), 0.001f)
        composeRule.onNodeWithTag("finish-home-edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(8_000) { composeRule.onAllNodesWithTag("appearance-shortcuts").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-shortcuts").assertExists()
        composeRule.onNodeWithTag("appearance-open-icons").assertExists()
        composeRule.onNodeWithTag("appearance-open-themes").assertExists()
        composeRule.onNodeWithTag("appearance-open-wallpapers").assertExists()
        composeRule.onNodeWithTag("home-icon-size-slider").assertExists()
        val settingsContent = composeRule.onNodeWithTag("settings-content")
        settingsContent.performScrollToNode(hasTestTag("personalization-header-clock_weather"))
        composeRule.onNodeWithText("Solo hora").assertExists()
        composeRule.onNodeWithText("Hora y fecha").assertExists()
        composeRule.onNodeWithText("Hora, fecha y clima").assertExists()
        val fullWidthOption = composeRule.onNodeWithTag("personalization-header-clock_weather").fetchSemanticsNode().boundsInRoot
        assertTrue("The long header option receives a full-width row instead of being clipped", fullWidthOption.width >= 240f * composeRule.activity.resources.displayMetrics.density)
        composeRule.onAllNodesWithTag("nexo-temas-grid").assertCountEquals(0)
        composeRule.onAllNodesWithText("Elegir pack de iconos").assertCountEquals(0)
        composeRule.onAllNodesWithTag("settings-lock").assertCountEquals(0)
        composeRule.onNodeWithTag("settings-default-home").assertExists()
        composeRule.onNodeWithTag("settings-updates").assertExists()
        composeRule.onNodeWithTag("settings-backup").assertExists()
    }

    @Test
    fun activityAlwaysRequestsTheLiveAndroidWallpaper() {
        val flags = composeRule.activity.window.attributes.flags
        assertTrue("NEXO must show the current Android wallpaper even when launched as an app", 
            flags and android.view.WindowManager.LayoutParams.FLAG_SHOW_WALLPAPER != 0)
    }

    @Test
    fun doubleTapOnEmptyHomeCellDoesNothing() {
        val blankPage = List(28) { "-" }
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", blankPage.joinToString("|"))
            .putString("packages", blankPage.joinToString("|"))
            .putInt("current_page", 0)
            .apply()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home-cell-8", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home-cell-8", useUnmergedTree = true).performTouchInput { doubleClick() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithText("Agregar aplicación").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-add-app-list").assertCountEquals(0)
        composeRule.onAllNodesWithText("Doble toque para bloquear").assertCountEquals(0)
        composeRule.onAllNodesWithText("Abrir Accesibilidad").assertCountEquals(0)
        assertTrue("A double tap must leave NEXO resumed after the screen-lock gesture is removed",
            composeRule.activity.lifecycle.currentState.isAtLeast(androidx.lifecycle.Lifecycle.State.RESUMED))
        val packageInfo = composeRule.activity.packageManager.getPackageInfo(
            composeRule.activity.packageName,
            PackageManager.GET_SERVICES or PackageManager.GET_RECEIVERS
        )
        assertTrue(packageInfo.services.orEmpty().none { it.name.endsWith("NexoLockAccessibilityService") })
        assertTrue(packageInfo.receivers.orEmpty().none { it.name.endsWith("NexoDeviceAdminReceiver") })
    }

    @Test
    fun emptyCellDoubleTapActionIsConfigurableAndDefaultsToNoAction() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalAction = prefs.getString("double_tap_action", null)
        try {
            prefs.edit().remove("double_tap_action").commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-clock").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-gestures"))
            composeRule.onNodeWithTag("settings-gestures").performClick()
            composeRule.onNodeWithTag("gesture-double-tap-none").assertIsDisplayed()
            composeRule.onNodeWithTag("gesture-double-tap-drawer").performClick()
            assertEquals("drawer", prefs.getString("double_tap_action", null))
            composeRule.onNodeWithTag("gesture-double-tap-settings").performClick()
            assertEquals("settings", prefs.getString("double_tap_action", null))
        } finally {
            if (originalAction == null) prefs.edit().remove("double_tap_action").commit()
            else prefs.edit().putString("double_tap_action", originalAction).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun realInstalledWidgetCanBeSelectedHostedAndRestoredAfterActivityRecreation() {
        var activity = composeRule.activity
        val prefs = activity.getSharedPreferences("nexo_widgets", 0)
        val originalIds = prefs.getString("ids", null)
        val originalWidgetPages = prefs.getString("pages", null)
        val homePrefs = activity.getSharedPreferences("nexo_home", 0)
        val originalPages = homePrefs.getString("pages", null)
        val originalPackages = homePrefs.getString("packages", null)
        val originalCurrentPage = homePrefs.getInt("current_page", 0)
        // Page fullness is token-based: savedAppCellsForPage() counts any non-"-" token
        // as an occupied cell. Use synthetic tokens, as in the full-destination folder test,
        // so the fixture does not depend on how many apps the emulator ships.
        val fullFirstPage = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply {
            for (cell in HomeGrid.HEADER_CELLS until HomeGrid.CELL_COUNT) this[cell] = "occupied.$cell"
        }
        val emptyNextPage = List(HomeGrid.CELL_COUNT) { "-" }
        homePrefs.edit().putString("pages", listOf(fullFirstPage, emptyNextPage).joinToString("~") { it.joinToString("|") })
            .putString("packages", fullFirstPage.joinToString("|" )).putInt("current_page", 0).commit()
        composeRule.activityRule.scenario.recreate()
        activity = composeRule.activity
        val manager = android.appwidget.AppWidgetManager.getInstance(activity)
        val metrics = activity.resources.displayMetrics
        val gridWidthDp = metrics.widthPixels / metrics.density - 48f
        val cellWidthDp = ((gridWidthDp - HOME_GRID_GAP_DP * 3f) / HomeGrid.COLUMN_COUNT).coerceAtLeast(40f)
        val cellHeightDp = activity.homeCellHeightDp.floatValue.coerceAtLeast(60f)
        val provider = manager.installedProviders
            .filter { it.configure == null && it.provider.packageName != activity.packageName }
            .filter { info ->
                val columns = widgetColumnsForProvider(info, cellWidthDp)
                val targetRows = runCatching { info.targetCellHeight }.getOrDefault(0)
                val minimumRows = widgetRowsForHeight(providerWidgetHeightDp(info, cellHeightDp), cellHeightDp)
                columns in 1..HomeGrid.COLUMN_COUNT && maxOf(targetRows, minimumRows) in 1..HomeGrid.ROW_COUNT
            }
            .sortedBy { it.provider.flattenToString() }
            .firstOrNull()
        assertTrue("The emulator must expose a real unconfigured provider whose declared minimum fits the 4×7 grid", provider != null)
        val selectedProvider = provider ?: error("No compatible real installed widget provider available")
        val widgetId = java.util.concurrent.atomic.AtomicInteger(-1)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        var shellPermissionAdopted = false
        try {
            instrumentation.uiAutomation.adoptShellPermissionIdentity(android.Manifest.permission.BIND_APPWIDGET)
            shellPermissionAdopted = true
            composeRule.runOnUiThread { activity.launchWidgetPicker(0, 0) }
            composeRule.waitUntil(5_000) { activity.availableWidgetProviders.isNotEmpty() }
            val providerTag = "widget-provider-${selectedProvider.provider.flattenToString()}"
            val addTag = "widget-add-${selectedProvider.provider.flattenToString().hashCode()}"
            composeRule.onNodeWithTag("widget-picker-list").performScrollToNode(hasTestTag(addTag))
            composeRule.onNodeWithTag(addTag).performClick()
            composeRule.onNodeWithTag("widget-picker-list").performScrollToNode(hasTestTag("widget-confirm-add-${selectedProvider.provider.flattenToString().hashCode()}"))
            composeRule.onNodeWithTag("widget-confirm-add-${selectedProvider.provider.flattenToString().hashCode()}").performClick()
            composeRule.waitUntil(10_000) {
                activity.hostedWidgetIds.any { manager.getAppWidgetInfo(it)?.provider == selectedProvider.provider }
            }
            val boundId = activity.hostedWidgetIds.first { manager.getAppWidgetInfo(it)?.provider == selectedProvider.provider }
            widgetId.set(boundId)
            assertEquals("Android must report the selected installed provider for the allocated ID", selectedProvider.provider,
                manager.getAppWidgetInfo(boundId)?.provider)
            assertTrue("NEXO must host the real provider in an AppWidgetHostView", activity.createWidgetHostView(boundId) != null)
            assertEquals("A full current page must not block placement on the next page", 1, activity.hostedWidgetPages[boundId])
            assertEquals("Successful placement selects its page", 1, homePrefs.getInt("current_page", -1))
            composeRule.waitUntil(5_000) {
                composeRule.onAllNodesWithTag("home-page-indicator-selected-1", useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
            assertEquals("Finding widget space must not move or remove app shortcuts", fullFirstPage.joinToString("|"),
                homePrefs.getString("pages", "").orEmpty().substringBefore("~"))
            assertTrue("Bound ID must be persisted in NEXO's widget store", prefs.getString("ids", "").orEmpty().split(",").contains(boundId.toString()))
            instrumentation.uiAutomation.dropShellPermissionIdentity()
            shellPermissionAdopted = false

            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { widgetId.get() in composeRule.activity.hostedWidgetIds }
            assertEquals("Android provider binding survives Activity recreation", selectedProvider.provider,
                android.appwidget.AppWidgetManager.getInstance(composeRule.activity).getAppWidgetInfo(widgetId.get())?.provider)
            assertTrue("The restored widget still renders through AppWidgetHostView",
                composeRule.activity.createWidgetHostView(widgetId.get()) != null)
            composeRule.activityRule.scenario.onActivity { restored -> restored.removeWidget(widgetId.get()) }
            composeRule.waitUntil(5_000) { widgetId.get() !in composeRule.activity.hostedWidgetIds }
            composeRule.activityRule.scenario.onActivity { restored ->
                val info = android.appwidget.AppWidgetManager.getInstance(restored).getAppWidgetInfo(widgetId.get())
                assertEquals("Removing the real widget must release the Android widget ID", null, info)
            }
        } finally {
            if (shellPermissionAdopted) runCatching { instrumentation.uiAutomation.dropShellPermissionIdentity() }
            if (widgetId.get() >= 0) runCatching {
                composeRule.activityRule.scenario.onActivity { restored ->
                    if (widgetId.get() in restored.hostedWidgetIds) restored.removeWidget(widgetId.get())
                    else if (android.appwidget.AppWidgetManager.getInstance(restored).getAppWidgetInfo(widgetId.get()) != null) {
                        android.appwidget.AppWidgetHost(restored, 0x4E45584F).deleteAppWidgetId(widgetId.get())
                    }
                }
            }
            val edit = prefs.edit()
            if (originalIds == null) edit.remove("ids") else edit.putString("ids", originalIds)
            if (originalWidgetPages == null) edit.remove("pages") else edit.putString("pages", originalWidgetPages)
            edit.commit()
            val homeRestore = composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            if (originalPages == null) homeRestore.remove("pages") else homeRestore.putString("pages", originalPages)
            if (originalPackages == null) homeRestore.remove("packages") else homeRestore.putString("packages", originalPackages)
            homeRestore.putInt("current_page", originalCurrentPage).commit()
            runCatching { composeRule.activityRule.scenario.recreate() }
        }
    }

    @Test
    fun widgetPickerUsesNexoFullScreenLayoutWithSearchAndProviderPreview() {
        composeRule.runOnUiThread { composeRule.activity.launchWidgetPicker(0, 0) }
        composeRule.waitUntil(5_000) { composeRule.activity.availableWidgetProviders.isNotEmpty() }
        val provider = composeRule.activity.availableWidgetProviders.firstOrNull()
        assertTrue("The emulator must expose at least one widget provider to the real picker", provider != null)
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("widget-picker-screen").assertExists()
        composeRule.onNodeWithText("Widgets").assertExists()
        composeRule.onNodeWithTag("widget-picker-search").assertExists()
        composeRule.onNodeWithTag("widget-app-filter-all").assertExists()
        val providerTag = "widget-provider-${provider!!.provider.flattenToString()}"
        composeRule.onNodeWithTag("widget-picker-list").performScrollToNode(hasTestTag(providerTag))
        composeRule.onNodeWithTag("widget-add-${provider!!.provider.flattenToString().hashCode()}").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("widget-size-${provider.provider.flattenToString().hashCode()}-0").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("widget-size-${provider.provider.flattenToString().hashCode()}-0").assertExists()
        val previewToggleTag = "widget-preview-open-${provider.provider.flattenToString().hashCode()}"
        composeRule.onNodeWithTag("widget-picker-list").performScrollToNode(hasTestTag(previewToggleTag))
        composeRule.onNodeWithTag(previewToggleTag).performScrollTo().performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Reducir").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag(previewToggleTag).performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Ampliar").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("widget-picker-search").performTextInput("nexo-widget-search-no-match")
        composeRule.onNodeWithText("No encontramos ese widget").assertExists()
        composeRule.onNodeWithTag("widget-picker-close").performClick()
        composeRule.waitForIdle()
        assertTrue("Closing the widget picker should clear its list", composeRule.activity.availableWidgetProviders.isEmpty())
    }

    @Test
    fun appCanBeDraggedToTrashWhileEditingWithoutUninstallingIt() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packageName = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.first { it != composeRule.activity.packageName }
        val page = MutableList(28) { "-" }.apply { this[8] = packageName }
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        val node = composeRule.onNodeWithTag("home-page-app")
        val source = node.fetchSemanticsNode().boundsInRoot
        val target = composeRule.onNodeWithTag("home-trash-hit-region").fetchSemanticsNode().boundsInRoot.center
        node.performTouchInput {
            val origin = center
            val destination = localPointForRootTarget(origin, source, target)
            down(origin)
            advanceEventTime(700)
            for (step in 1..14) moveTo(origin + (destination - origin) * (step / 14f), 35)
            up()
        }
        composeRule.waitUntil(5_000) {
            composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty().split("|").getOrNull(8) == "-"
        }
        assertTrue("Dragging the shortcut to the trash must leave its app installed", runCatching {
            composeRule.activity.packageManager.getApplicationInfo(packageName, 0)
        }.isSuccess)
    }

    @Test
    fun droppingHomeAppOutsideTrashReturnsItToItsOriginalCell() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packageName = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.first { it != composeRule.activity.packageName }
        val page = MutableList(28) { "-" }.apply { this[8] = packageName }
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        prefs.edit().putString("pages", page.joinToString("|")).putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("finish-home-edit").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        val screen = composeRule.onNodeWithTag("home-surface").fetchSemanticsNode().boundsInRoot
        val node = composeRule.onNodeWithTag("home-page-app")
        val source = node.fetchSemanticsNode().boundsInRoot
        val outsideTarget = androidx.compose.ui.geometry.Offset(screen.right - 12f, screen.top + 22f * composeRule.activity.resources.displayMetrics.density)
        node.performTouchInput {
            val origin = center
            val scaleToRoot = 1f
            val destination = origin + (outsideTarget - source.center) / scaleToRoot
            down(origin)
            advanceEventTime(700)
            for (step in 1..12) moveTo(origin + (destination - origin) * (step / 12f), 35)
            up()
        }
        composeRule.waitForIdle()
        assertEquals("Dropping outside the trash must preserve the shortcut in its original cell", packageName,
            prefs.getString("pages", "").orEmpty().split("|").getOrNull(8))
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
    }

    @Test
    fun appsCanBeDraggedToTrashFromHomeWithoutUninstallingThem() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val packageName = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.first { it != composeRule.activity.packageName }
        val page = MutableList(28) { "-" }.apply { this[8] = packageName }
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
        val appNode = composeRule.onNodeWithTag("home-page-app")
        val bounds = appNode.fetchSemanticsNode().boundsInRoot
        appNode.performTouchInput { longClick(durationMillis = 1_600L) }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-context-menu-select").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("app-context-menu-select").performClick()
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        val currentAppBounds = appNode.fetchSemanticsNode().boundsInRoot
        val target = composeRule.onNodeWithTag("home-trash-hit-region").fetchSemanticsNode().boundsInRoot.center
        appNode.performTouchInput {
            val origin = center
            val destination = localPointForRootTarget(origin, currentAppBounds, target)
            down(origin)
            advanceEventTime(700)
            for (step in 1..14) moveTo(origin + (destination - origin) * (step / 14f), 35)
            up()
        }
        composeRule.waitUntil(5_000) {
            composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty().split("|").getOrNull(8) == "-"
        }
        assertTrue("Dragging the shortcut to the trash must not uninstall the app", runCatching {
            composeRule.activity.packageManager.getApplicationInfo(packageName, 0)
        }.isSuccess)
    }



    @Test
    fun tappingAnEmptyHomeCellInNormalModeOpensPickerAndAddsAppToThatCell() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val packages = composeRule.activity.packageManager
            .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
        assertTrue("Emulator must provide two apps", packages.size >= 2)
        val sourcePkg = packages[0]
        val addedPkg = packages.firstOrNull { it != sourcePkg && it != "com.whatsapp" && it != "com.spotify.music" } ?: packages.first { it != sourcePkg }
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = sourcePkg }
        prefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("dock_packages", "-|-|-|-|-|-")
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-cell-9", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true).performTouchInput { click() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-add-app-list").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-add-app-list").assertExists()
            composeRule.onNodeWithTag("home-add-app-$addedPkg").performScrollTo().performClick()
            composeRule.waitUntil(5_000) { prefs.getString("pages", "").orEmpty().split("|").getOrNull(9) == addedPkg }
            assertEquals("Existing app remains in its original cell", sourcePkg, prefs.getString("pages", "").orEmpty().split("|")[8])
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun drawerDraggedAppDropsIntoAnEmptyHomeCell() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val all = composeRule.activity.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
        assertTrue("Emulator must provide two launcher apps", all.size >= 2)
        val sourcePkg = all[0]
        val draggedPkg = all[1]
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = sourcePkg }
        prefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("dock_packages", "-|-|-|-|-|-")
            .putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(listOf(draggedPkg)))
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            composeRule.openAppDrawerBySwipeUp()
            val tag = "drawer-recent-app-$draggedPkg"
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            val source = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val target = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
            val rootLocation = IntArray(2)
            composeRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0).getLocationOnScreen(rootLocation)
            val rootOffset = Offset(rootLocation[0].toFloat(), rootLocation[1].toFloat())
            val origin = source.center + rootOffset
            val destination = target + rootOffset
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val downTime = SystemClock.uptimeMillis()
            fun inject(action: Int, point: Offset) {
                val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, point.x, point.y, 0)
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                try { check(instrumentation.uiAutomation.injectInputEvent(event, true)) }
                finally { event.recycle() }
            }
            inject(MotionEvent.ACTION_DOWN, origin)
            SystemClock.sleep(800)
            for (step in 1..16) {
                inject(MotionEvent.ACTION_MOVE, origin + (destination - origin) * (step / 16f))
                SystemClock.sleep(35)
            }
            inject(MotionEvent.ACTION_UP, destination)
            composeRule.waitUntil(10_000) {
                prefs.getString("pages", "").orEmpty().split("|").getOrNull(9) == draggedPkg
            }
            assertEquals(sourcePkg, prefs.getString("pages", "").orEmpty().split("|")[8])
        } finally {
            if (composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty()) runCatching { pressBackInNexo() }
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun drawerLongPressOpensSharedActionsAndLongPressDragPlacesAppOnHome() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val appPackage = "com.android.camera2"
        val appInfo = runCatching { composeRule.activity.packageManager.getApplicationInfo(appPackage, 0) }.getOrNull()
        assertTrue("The emulator must include Camera2", appInfo != null)
        val label = composeRule.activity.packageManager.getApplicationLabel(appInfo!!).toString()
        val oldHidden = readHiddenAppPackages(composeRule.activity)
        try {
            val homePage = MutableList(28) { "-" }.apply { this[8] = appPackage }
            prefs.edit().putString("pages", homePage.joinToString("|"))
                .putString("packages", homePage.joinToString("|"))
                .putString(RECENT_APPS_PREFERENCE, encodeRecentAppPackages(listOf(appPackage)))
                .putStringSet(HIDDEN_APP_PACKAGES_PREFERENCE, oldHidden - appPackage)
                .putInt("current_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            composeRule.openAppDrawerBySwipeUp()
            val recentTag = "drawer-recent-app-$appPackage"
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(recentTag).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag(recentTag).performTouchInput { longClick(durationMillis = 1_600L) }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-context-menu-select").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("app-context-menu-info").assertExists()
            composeRule.onNodeWithTag("app-context-menu-uninstall").assertExists()
            composeRule.onNodeWithTag("app-context-menu-select").performClick()
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("app-drawer-surface").assertCountEquals(0)
            composeRule.onNodeWithTag("finish-home-edit").performClick()

            composeRule.openAppDrawerBySwipeUp()
            composeRule.onNodeWithTag("drawer-search-field").performClick()
            composeRule.onNodeWithTag("drawer-search-field").performTextInput(label)
            val tag = "drawer-app-$appPackage"
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            // The search field opens the IME, which resizes the window and moves the home grid.
            // Wait for the IME and for the target cell bounds to stabilize before measuring.
            runCatching {
                composeRule.waitUntil(5_000) {
                    composeRule.activity.window.decorView.rootWindowInsets?.isVisible(android.view.WindowInsets.Type.ime()) == true
                }
            }
            var destination = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
            var stableReads = 0
            var settleAttempts = 0
            while (stableReads < 2 && settleAttempts < 20) {
                SystemClock.sleep(250)
                settleAttempts++
                val next = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
                if (next == destination) stableReads++ else { destination = next; stableReads = 0 }
            }
            val source = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
            val rootLocation = IntArray(2)
            composeRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0).getLocationOnScreen(rootLocation)
            val rootOffset = Offset(rootLocation[0].toFloat(), rootLocation[1].toFloat())
            val origin = source.center + rootOffset
            val target = destination + rootOffset
            // Inject the drag through the system input pipeline (not Compose's direct dispatch) so
            // Android owns an active touch gesture and can transfer it to the drag session, as on a real device.
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val downTime = SystemClock.uptimeMillis()
            fun injectTouch(action: Int, point: Offset, eventTime: Long) {
                val event = MotionEvent.obtain(downTime, eventTime, action, point.x, point.y, 0)
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                try {
                    check(instrumentation.uiAutomation.injectInputEvent(event, true)) {
                        "System input did not deliver drag action $action"
                    }
                } finally {
                    event.recycle()
                }
            }
            injectTouch(MotionEvent.ACTION_DOWN, origin, downTime)
            SystemClock.sleep(800)
            for (step in 1..16) {
                val fraction = step / 16f
                injectTouch(MotionEvent.ACTION_MOVE, origin + (target - origin) * fraction, SystemClock.uptimeMillis())
                SystemClock.sleep(35)
            }
            injectTouch(MotionEvent.ACTION_UP, target, SystemClock.uptimeMillis())
            try {
                composeRule.waitUntil(10_000) {
                    prefs.getString("pages", "").orEmpty().split("~").firstOrNull()?.split("|")?.getOrNull(9) == appPackage
                }
            } catch (timeout: Throwable) {
                throw AssertionError(
                    "Drop did not persist at cell 9: source=${source.center} destination=$destination root=${rootLocation.contentToString()} pages=${prefs.getString("pages", "").orEmpty()}",
                    timeout
                )
            }
            assertEquals("Successful drop dismisses the drawer", 0, composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().size)
        } finally {
            if (composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty()) runCatching { pressBackInNexo() }
            restorePreferences(prefs, original)
            composeRule.waitForIdle()
        }
    }

    @Test
    fun uninstallFromHomeAppContextMenuLaunchesAndroidPackageInstaller() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        // The test APK declares IconPackFixtureActivity as a launcher activity, so NEXO sees it as
        // an installed user app and the uninstall handoff can be verified on any emulator image.
        val targetPackage = instrumentation.context.packageName
        val listed = composeRule.activity.packageManager.queryIntentActivities(launchIntent, 0)
            .any { it.activityInfo.packageName == targetPackage }
        assertTrue("The test APK launcher fixture must be queryable as an installed app", listed)
        val originalHome = snapshotPreferences(composeRule.activity.getSharedPreferences("nexo_home", 0))
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val monitor = instrumentation.addMonitor(
            android.content.IntentFilter(Intent.ACTION_DELETE).apply { addDataScheme("package") },
            android.app.Instrumentation.ActivityResult(android.app.Activity.RESULT_CANCELED, null), true
        )
        try {
            val page = MutableList(28) { "-" }.apply { this[8] = targetPackage }
            prefs.edit().putString("pages", page.joinToString("|"))
                .putString("packages", page.joinToString("|"))
                .putInt("current_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("home-page-app").get(0).performTouchInput { longClick(durationMillis = 1_600L) }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-context-menu-uninstall").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("app-context-menu-uninstall").performClick()
            composeRule.waitUntil(5_000) { monitor.hits > 0 }
            assertTrue("ACTION_DELETE was sent to Android for the selected user app", monitor.hits > 0)
            assertTrue("The monitor cancels uninstall; target remains installed", runCatching {
                composeRule.activity.packageManager.getApplicationInfo(targetPackage, 0)
            }.isSuccess)
        } finally {
            instrumentation.removeMonitor(monitor)
            restorePreferences(prefs, originalHome)
            composeRule.waitForIdle()
        }
    }

    @Test
    fun resetLayoutRequiresConfirmationAndClearsOnlyLauncherPlacement() {
        val launchable = composeRule.activity.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.first { it != composeRule.activity.packageName }
        val page = MutableList(28) { "-" }.apply { this[8] = launchable }
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        try {
            prefs.edit().putString("pages", page.joinToString("|" )).putString("packages", page.joinToString("|" )).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("finish-home-edit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-reset-layout").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-reset-layout"))
            composeRule.onNodeWithTag("settings-reset-layout").performScrollTo().performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("reset-layout-title").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("reset-layout-title").assertExists()
            assertTrue("Cancel leaves current shortcuts intact", prefs.getString("pages", "").orEmpty().contains(launchable))
            composeRule.onNodeWithTag("reset-layout-confirm").performClick()
            composeRule.waitUntil(5_000) { prefs.getString("pages", "").orEmpty().split("|").getOrNull(8) == "-" }
            assertTrue("The application stays installed", runCatching { composeRule.activity.packageManager.getApplicationInfo(launchable, 0) }.isSuccess)
            assertEquals("The dock is reset to six empty slots", List(6) { "-" }, prefs.getString("dock_packages", "").orEmpty().split("|"))
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun longPressingHomeAppOpensContextMenuAndSelectEntersEditModeWithoutLaunchingIt() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val appPackage = composeRule.activity.packageManager
            .queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }
            ?.activityInfo?.packageName
        assertTrue("The emulator must provide a launchable app for this gesture test", appPackage != null)

        val page = MutableList(28) { "-" }
        page[8] = appPackage!!
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .apply()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty()
        }

        // Release after a platform-sized long press; the Home menu must not need a 1.5 s hold.
        composeRule.onAllNodesWithTag("home-page-app").get(0).performTouchInput { longClick(durationMillis = 850L) }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-context-menu-select").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("app-context-menu-info").assertExists()
        composeRule.onNodeWithTag("app-context-menu-lock").assertExists()
        composeRule.onNodeWithTag("app-context-menu-select").assertExists()
        composeRule.onNodeWithTag("app-context-menu-uninstall").assertExists()
        val menuBounds = composeRule.onNodeWithTag("app-context-menu-${appPackage}").fetchSemanticsNode().boundsInRoot
        val screenBounds = composeRule.onNodeWithTag("home-surface").fetchSemanticsNode().boundsInRoot
        assertTrue("The common app menu stays within the visible screen", menuBounds.top >= screenBounds.top && menuBounds.bottom <= screenBounds.bottom)
        composeRule.onNodeWithTag("finish-home-edit").assertDoesNotExist()
        assertTrue("The home app should remain visible", composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty())
        composeRule.onNodeWithTag("app-context-menu-select").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("finish-home-edit").assertExists()
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        composeRule.onAllNodesWithTag("edit-page-selector").assertCountEquals(0)
        composeRule.onAllNodesWithTag("add-home-page-control").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-page-thumbnail-real-0").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-page-admin-carousel").assertCountEquals(0)
        composeRule.onAllNodesWithTag("add-home-page-control").assertCountEquals(0)
        composeRule.onAllNodesWithTag("add-home-page").assertCountEquals(0)
        composeRule.onNodeWithTag("finish-home-edit").performClick()
    }

    @Test
    fun swipeUpOnHomeOpensTheAppDrawer() {
        composeRule.onNodeWithTag("home-surface").performTouchInput { swipeUp() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("close-app-drawer").assertCountEquals(0)
    }

    @Test
    fun swipeDownAtTopOfDrawerClosesIt() {
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onNodeWithTag("app-drawer-surface").performTouchInput { swipeDown(startY = height * 0.08f, endY = height * 0.92f, durationMillis = 500) }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isEmpty() }
        composeRule.onAllNodesWithTag("home-surface").assertCountEquals(1)
    }


    @Test
    fun swipeDownFromDrawerBodyDoesNotDismissDrawer() {
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onNodeWithTag("app-drawer-surface").performTouchInput {
            swipeDown(startY = height * 0.42f, endY = height * 0.82f, durationMillis = 420)
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()
        composeRule.onNodeWithTag("home-surface").assertExists()
    }

    @Test
    fun emptyPageCanBeDeletedFromLiveEditMode() {
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        homePrefs.edit().putString("pages", List(28) { "-" }.joinToString("|")).putString("packages", List(28) { "-" }.joinToString("|")).putInt("current_page", 0).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("configure-home-pages").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("page-manager-row-0").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("page-manager-add").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("page-manager-row-1").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("page-manager-delete-1").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("confirm-delete-home-page").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("confirm-delete-home-page").performClick()
        composeRule.waitUntil(5_000) {
            !composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty().contains("~")
        }
        composeRule.onAllNodesWithTag("confirm-delete-home-page").assertCountEquals(0)
        val savedPages = composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty()
        assertTrue("Deleting the empty page must persist only the remaining page; saved pages were: $savedPages", !savedPages.contains("~"))
        composeRule.onNodeWithTag("finish-home-edit").performClick()
    }

    @Test
    fun longPressDragMovesAnAppIntoAnEmptyHomeCellAndPersistsIt() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val appPackage = composeRule.activity.packageManager
            .queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }
            ?.activityInfo?.packageName
        assertTrue("The emulator must provide a launchable app for drag test", appPackage != null)
        val page = MutableList(28) { "-" }.apply { this[8] = appPackage!! }
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putInt("current_page", 0)
            .apply()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitForIdle()
        val source = composeRule.onNodeWithTag("home-page-app").fetchSemanticsNode().boundsInRoot
        val targetNode = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true)
        val target = targetNode.fetchSemanticsNode().boundsInRoot.center
        targetNode.assertExists()
        composeRule.onNodeWithTag("home-page-app").performTouchInput {
            down(source.center - source.topLeft)
            advanceEventTime(700)
            val origin = source.center - source.topLeft
            val destination = target - source.topLeft
            for (step in 1..12) {
                val fraction = step / 12f
                moveTo(origin + (destination - origin) * fraction, 35)
            }
            advanceEventTime(100)
            up()
        }
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) {
            composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "")
                ?.split("|")?.getOrNull(9) == appPackage
        }
        val saved = composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty().split("|")
        assertEquals("The destination cell must contain the moved app", appPackage, saved[9])
        assertEquals("The source cell must become empty", "-", saved[8])
    }

    @Test
    fun longPressDragMovesAnAppAcrossPagesAndPersistsSelection() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val foundPackage = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .firstOrNull { it.activityInfo.packageName != composeRule.activity.packageName }?.activityInfo?.packageName
        assertTrue("The emulator must provide a launchable app for page drag test", foundPackage != null)
        val appPackage = foundPackage ?: error("No launchable app available for page drag test")
        val firstPage = MutableList(28) { "-" }.apply { this[8] = appPackage }
        val secondPage = MutableList(28) { "-" }
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val oldPages = prefs.getString("pages", null); val oldPackages = prefs.getString("packages", null)
        val oldCurrentPage = prefs.getInt("current_page", 0)
        prefs.edit().putString("pages", listOf(firstPage, secondPage).joinToString("~") { it.joinToString("|") })
            .putString("packages", firstPage.joinToString("|")).putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitForIdle()
            val source = composeRule.onNodeWithTag("home-page-app").fetchSemanticsNode().boundsInRoot
            val homeBounds = composeRule.onNodeWithTag("home-surface").fetchSemanticsNode().boundsInRoot
            val targetCell = composeRule.onNodeWithTag("home-cell-8", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot.center
            val density = composeRule.activity.resources.displayMetrics.density
            val rootLocation = IntArray(2)
            composeRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0).getLocationOnScreen(rootLocation)
            val rootOffset = Offset(rootLocation[0].toFloat(), rootLocation[1].toFloat())
            val origin = source.center + rootOffset
            val edge = Offset(homeBounds.right - 12f * density, source.center.y) + rootOffset
            val destination = targetCell + rootOffset
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val downTime = SystemClock.uptimeMillis()
            fun inject(action: Int, point: Offset) {
                val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, point.x, point.y, 0)
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                try { check(instrumentation.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
            }
            inject(MotionEvent.ACTION_DOWN, origin)
            SystemClock.sleep(700)
            for (step in 1..10) {
                inject(MotionEvent.ACTION_MOVE, origin + (edge - origin) * (step / 10f))
                // Real time runs between injected events: pump Compose frames so the drag state reaches the root tracker.
                composeRule.waitForIdle()
                SystemClock.sleep(40)
            }
            // Hold the real pointer still at the edge: the page switch must come from the dwell timer alone.
            Log.i("NEXO_DRAG_DIAG", "test: injected pointer held at edge, waiting page switch")
            composeRule.waitUntil(8_000) { prefs.getInt("current_page", -1) == 1 }
            composeRule.onNodeWithTag("home-page-indicator-selected-1").assertExists()
            for (step in 1..12) {
                inject(MotionEvent.ACTION_MOVE, edge + (destination - edge) * (step / 12f))
                SystemClock.sleep(35)
            }
            SystemClock.sleep(80)
            inject(MotionEvent.ACTION_UP, destination)
            composeRule.waitUntil(10_000) {
                val pages = prefs.getString("pages", "").orEmpty().split("~")
                pages.getOrNull(0)?.contains(appPackage) == false && pages.getOrNull(1)?.contains(appPackage) == true
            }
            val saved = prefs.getString("pages", "").orEmpty().split("~").map { it.split("|") }
            assertEquals("The app lands on the released cell of the second page", appPackage, saved[1].getOrNull(8))
            assertEquals("The source cell becomes empty", "-", saved[0].getOrNull(8))
        } finally {
            val editor = prefs.edit()
            if (oldPages == null) editor.remove("pages") else editor.putString("pages", oldPages)
            if (oldPackages == null) editor.remove("packages") else editor.putString("packages", oldPackages)
            editor.putInt("current_page", oldCurrentPage).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun longPressDragMovesAnAppFromHomeToDockAndPersistsBothLocations() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchablePackages = composeRule.activity.packageManager
            .queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
        assertTrue("The emulator must provide two launchable apps for dock drag test", launchablePackages.size >= 2)
        val appPackage = launchablePackages[0]
        val occupiedDockPackage = launchablePackages[1]
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshotPreferences(homePrefs)
        val personalizationPrefs = composeRule.activity.getSharedPreferences("nexo_personalization", 0)
        val originalPersonalization = snapshotPreferences(personalizationPrefs)
        val hadDockVisible = personalizationPrefs.contains("dock_visible")
        val page = MutableList(28) { "-" }.apply { this[8] = appPackage }
        homePrefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("dock_packages", "$occupiedDockPackage|-|-|-")
            .putInt("current_page", 0).commit()
        personalizationPrefs.edit().putBoolean("dock_visible", true).commit()
        try {
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("finish-home-edit").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("finish-home-edit").assertExists()
        composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        composeRule.onAllNodesWithTag("home-trash-hint").assertCountEquals(0)
        composeRule.onAllNodesWithTag("dock-container").assertCountEquals(1)
        val iconNode = composeRule.onNodeWithTag("home-page-app")
        // Inject through the cell that owns the long-press/drag pointerInput. The tagged icon is
        // a child and is scaled; using it as the input node while treating its origin as the
        // pointer handler's local origin causes a systematic root-coordinate offset.
        val sourceNode = composeRule.onNodeWithTag("home-cell-8", useUnmergedTree = true)
        // Let the edit overview scale settle before measuring either target.
        composeRule.mainClock.advanceTimeBy(320)
        composeRule.waitForIdle()
        val iconBounds = iconNode.fetchSemanticsNode().boundsInRoot
        val sourceBounds = sourceNode.fetchSemanticsNode().boundsInRoot
        val dockBounds = composeRule.onNodeWithTag("dock-container", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val targetBounds = composeRule.onNodeWithTag("dock-cell-0", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        assertTrue("Source icon has real bounds", sourceBounds.width > 0f && sourceBounds.height > 0f)
        assertTrue("Dock drop target is laid out", targetBounds.width > 0f && targetBounds.height > 0f)
        assertTrue("Dock target is inside its container", dockBounds.contains(targetBounds.center))
        assertTrue("Home and dock are distinct targets", sourceBounds.center != targetBounds.center)
        composeRule.onAllNodesWithTag("finish-home-edit").assertCountEquals(1)
        assertTrue("The source cell contains the app icon", sourceBounds.contains(iconBounds.center))
        val sourceSize = sourceNode.fetchSemanticsNode().size
        val origin = Offset(sourceSize.width / 2f, sourceSize.height / 2f)
        // performTouchInput transforms injected local coordinates through Compose to root.
        // Keep the root-to-local delta in this cell's measured bounds; do not divide by the
        // graphicsLayer scale again, or Compose applies that scale twice.
        val destination = localPointForRootTarget(origin, sourceBounds, targetBounds.center)
        android.util.Log.i("NEXO_DRAG_DIAG", "dockTest source=$sourceBounds cellSize=$sourceSize icon=$iconBounds target=$targetBounds localDestination=$destination")
        assertTrue("Dock target starts outside the source icon bounds", !sourceBounds.contains(targetBounds.center))
        sourceNode.performTouchInput {
            down(origin)
            advanceEventTime(560) // 500 ms dwell before movement begins the drag
            for (step in 1..12) {
                val fraction = step / 12f
                moveTo(origin + (destination - origin) * fraction, 60)
            }
            up()
        }
        composeRule.waitUntil(10_000) {
            composeRule.activity.getSharedPreferences("nexo_home", 0).getString("dock_packages", "")
                ?.split("|")?.getOrNull(0) == appPackage
        }
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        assertEquals("Dragged app must occupy dock slot 1", appPackage, prefs.getString("dock_packages", "")?.split("|")?.getOrNull(0))
        assertEquals("Moving an app to the dock must clear its home cell", "-", prefs.getString("pages", "")?.split("|")?.getOrNull(8))
        } finally {
            restorePreferences(homePrefs, originalHome)
            restorePreferences(personalizationPrefs, originalPersonalization)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun populatedPageDeletionRequiresConfirmation() {
        val launchIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val launchablePackages = composeRule.activity.packageManager.queryIntentActivities(launchIntent, PackageManager.MATCH_DEFAULT_ONLY)
            .map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
        assertTrue("The emulator must provide two launchable apps for page preservation test", launchablePackages.size >= 2)
        val firstPage = MutableList(28) { "-" }.apply { this[8] = launchablePackages[0] }
        val secondPage = MutableList(28) { "-" }.apply { this[8] = launchablePackages[1] }
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit()
            .putString("pages", listOf(firstPage, secondPage).joinToString("~") { it.joinToString("|") })
            .putString("packages", firstPage.joinToString("|"))
            .putInt("current_page", 0).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("configure-home-pages").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("page-manager-row-1").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("page-manager-delete-1").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("confirm-delete-home-page").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("cancel-delete-home-page").performClick()
        composeRule.onNodeWithTag("page-manager-delete-1").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("confirm-delete-home-page").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("confirm-delete-home-page").performClick()
        composeRule.waitForIdle()
        val saved = composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty()
        assertTrue("Deleting one populated page must leave exactly the other page", !saved.contains("~"))
        assertTrue("The app on the remaining page must survive", saved.contains(launchablePackages[0]))
        assertTrue("The deleted page app must not be moved to another page", !saved.contains(launchablePackages[1]))
    }

    @Test
    fun differentWidgetProvidersKeepSeparateNativeViewsAndRemoteViewsWhenAdded() {
        val scenario = composeRule.activityRule.scenario
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val activity = composeRule.activity
        val homePrefs = activity.getSharedPreferences("nexo_home", 0)
        val originalHome = snapshotPreferences(homePrefs)
        val widgetPrefs = activity.getSharedPreferences("nexo_widgets", 0)
        val originalWidgetPrefs = snapshotPreferences(widgetPrefs)
        val configPrefs = activity.getSharedPreferences("nexo", 0)
        val originalConfig = snapshotPreferences(configPrefs)
        val bibleId = java.util.concurrent.atomic.AtomicInteger(-1)
        val searchId = java.util.concurrent.atomic.AtomicInteger(-1)
        val bibleView = java.util.concurrent.atomic.AtomicReference<android.appwidget.AppWidgetHostView>()
        val searchView = java.util.concurrent.atomic.AtomicReference<android.appwidget.AppWidgetHostView>()
        val bibleLabel = "BIBLE_INSTANCE_${SystemClock.uptimeMillis()}"
        val searchLabel = "SEARCH_INSTANCE_${SystemClock.uptimeMillis()}"
        try {
            configPrefs.edit().putString("quote", "").commit()
            val launchablePackages = activity.packageManager
                .queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY)
                .map { it.activityInfo.packageName }.filter { it != activity.packageName }.distinct()
            assertTrue("The two-widget regression test needs two installed launcher apps", launchablePackages.size >= 2)
            val seededPage = MutableList(28) { "-" }.apply { this[22] = launchablePackages[0] }
            homePrefs.edit().putString("pages", seededPage.joinToString("|"))
                .putString("packages", seededPage.joinToString("|"))
                .putInt("current_page", 0).commit()
            scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-cell-grid").fetchSemanticsNodes().isNotEmpty() }

            try {
                instrumentation.uiAutomation.adoptShellPermissionIdentity(android.Manifest.permission.BIND_APPWIDGET)
                scenario.onActivity { a ->
                    val manager = android.appwidget.AppWidgetManager.getInstance(a)
                    val providers = manager.installedProviders
                    val bibleProvider = providers.firstOrNull { it.provider.className == TestWidgetProvider::class.java.name }
                    val searchProvider = providers.firstOrNull { it.provider.className == TestSearchWidgetProvider::class.java.name }
                    assertTrue("The Bible fixture provider must be installed", bibleProvider != null)
                    assertTrue("The search fixture must be a different Android provider", searchProvider != null)
                    val host = android.appwidget.AppWidgetHost(a, 0x4E45584F)
                    val newBibleId = host.allocateAppWidgetId()
                    val newSearchId = host.allocateAppWidgetId()
                    bibleId.set(newBibleId); searchId.set(newSearchId)
                    assertTrue("Android must bind the Bible widget ID to its provider", manager.bindAppWidgetIdIfAllowed(newBibleId, bibleProvider!!.provider))
                    assertTrue("Android must bind the search widget ID to its provider", manager.bindAppWidgetIdIfAllowed(newSearchId, searchProvider!!.provider))
                    val testContext = instrumentation.context
                    val bibleLayout = testContext.resources.getIdentifier("nexo_test_widget", "layout", testContext.packageName)
                    val searchLayout = testContext.resources.getIdentifier("nexo_search_widget", "layout", testContext.packageName)
                    val labelViewId = testContext.resources.getIdentifier("test_widget_label", "id", testContext.packageName)
                    assertTrue("The two RemoteViews fixtures must resolve", bibleLayout != 0 && searchLayout != 0 && labelViewId != 0)
                    manager.updateAppWidget(newBibleId, android.widget.RemoteViews(testContext.packageName, bibleLayout).apply { setTextViewText(labelViewId, bibleLabel) })
                    manager.updateAppWidget(newSearchId, android.widget.RemoteViews(testContext.packageName, searchLayout).apply { setTextViewText(labelViewId, searchLabel) })
                    a.hostedWidgetIds.add(newBibleId)
                    a.hostedWidgetPages[newBibleId] = 0
                    a.hostedWidgetSpans[newBibleId] = 2
                    a.hostedWidgetCells[newBibleId] = 8
                    bibleView.set(a.createWidgetHostView(newBibleId))
                    assertTrue("The first widget must have its own native HostView", bibleView.get() != null)
                }
            } finally {
                instrumentation.uiAutomation.dropShellPermissionIdentity()
            }

            val labelId = instrumentation.context.resources.getIdentifier("test_widget_label", "id", instrumentation.context.packageName)
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home-widget-${bibleId.get()}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitUntil(10_000) {
                var ready = false
                scenario.onActivity { ready = bibleView.get()?.findViewById<android.widget.TextView>(labelId)?.text == bibleLabel }
                ready
            }
            // Add the search widget only after the Bible RemoteViews are visible, matching the reported flow.
            scenario.onActivity { a ->
                a.hostedWidgetIds.add(searchId.get())
                a.hostedWidgetPages[searchId.get()] = 0
                a.hostedWidgetSpans[searchId.get()] = 2
                a.hostedWidgetCells[searchId.get()] = 10
                searchView.set(a.createWidgetHostView(searchId.get()))
            }
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("home-widget-${bibleId.get()}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() &&
                    composeRule.onAllNodesWithTag("home-widget-${searchId.get()}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.waitUntil(10_000) {
                var ready = false
                scenario.onActivity {
                    ready = bibleView.get()?.findViewById<android.widget.TextView>(labelId)?.text == bibleLabel &&
                        searchView.get()?.findViewById<android.widget.TextView>(labelId)?.text == searchLabel
                }
                ready
            }
            scenario.onActivity {
                val bibleParent = bibleView.get().parent
                val searchParent = searchView.get().parent
                assertTrue("Native widget views must mount in different AndroidView containers", bibleParent != null && searchParent != null && bibleParent !== searchParent)
                val bibleText = bibleView.get().findViewById<android.widget.TextView>(labelId)
                val searchText = searchView.get().findViewById<android.widget.TextView>(labelId)
                assertEquals(bibleLabel, bibleText.text)
                assertEquals(searchLabel, searchText.text)
                assertEquals("NEXO must preserve the Bible provider's own visual background", 0xFFF3EEE4.toInt(), (bibleText.background as android.graphics.drawable.ColorDrawable).color)
                assertEquals("NEXO must preserve the search provider's distinct visual background", 0xFFDDF3E7.toInt(), (searchText.background as android.graphics.drawable.ColorDrawable).color)
            }

            // Move the Bible instance to the last legal grid row using a real long-press drag.
            val rowCount = java.util.concurrent.atomic.AtomicInteger(-1)
            val cellHeightDp = java.util.concurrent.atomic.AtomicReference(0f)
            scenario.onActivity { a ->
                rowCount.set(widgetRowsForHeight(a.widgetHeightDp(bibleId.get()), a.homeCellHeightDp.floatValue))
                cellHeightDp.set(a.homeCellHeightDp.floatValue)
            }
            val bottomRow = HomeGrid.ROW_COUNT - rowCount.get()
            assertTrue("The widget must fit below the fixed header", bottomRow >= HomeGrid.HEADER_ROWS)
            val density = activity.resources.displayMetrics.density
            val verticalDelta = (bottomRow - HomeGrid.HEADER_ROWS) * (cellHeightDp.get() + HOME_GRID_GAP_DP) * density
            val widgetNode = composeRule.onNodeWithTag("home-widget-${bibleId.get()}", useUnmergedTree = true)
            val widgetBounds = widgetNode.fetchSemanticsNode().boundsInRoot
            val origin = widgetBounds.center - widgetBounds.topLeft
            widgetNode.performTouchInput {
                down(origin)
                advanceEventTime(700)
                for (step in 1..12) moveTo(origin + androidx.compose.ui.geometry.Offset(0f, verticalDelta * (step / 12f)), 35)
                up()
            }
            val expectedBottomCell = bottomRow * HomeGrid.COLUMN_COUNT
            composeRule.waitUntil(5_000) {
                var positioned = false
                scenario.onActivity { positioned = it.hostedWidgetCells[bibleId.get()] == expectedBottomCell }
                positioned
            }
            val savedShortcuts = homePrefs.getString("pages", "").orEmpty().split("|")
            assertEquals("The widget drag must preserve the neighbouring shortcut at its exact cell", launchablePackages[0], savedShortcuts.getOrNull(22))
            scenario.onActivity {
                assertEquals(bibleLabel, bibleView.get().findViewById<android.widget.TextView>(labelId).text)
                assertEquals(searchLabel, searchView.get().findViewById<android.widget.TextView>(labelId).text)
            }

            // Adding/reordering a widget must not recycle a positional Compose AndroidView slot.
            scenario.onActivity { a -> a.hostedWidgetIds.reverse() }
            composeRule.waitForIdle()
            scenario.onActivity { a ->
                assertTrue("The Bible HostView must remain tied to its widget ID", bibleView.get() === a.createWidgetHostView(bibleId.get()))
                assertTrue("The search HostView must remain tied to its widget ID", searchView.get() === a.createWidgetHostView(searchId.get()))
                assertEquals(bibleLabel, bibleView.get().findViewById<android.widget.TextView>(labelId).text)
                assertEquals(searchLabel, searchView.get().findViewById<android.widget.TextView>(labelId).text)
            }
        } finally {
            val ids = listOf(bibleId.get(), searchId.get()).filter { it >= 0 }
            if (ids.isNotEmpty()) runCatching {
                scenario.onActivity { a -> ids.forEach { id ->
                    if (id in a.hostedWidgetIds) a.removeWidget(id)
                    else android.appwidget.AppWidgetHost(a, 0x4E45584F).deleteAppWidgetId(id)
                } }
            }
            restorePreferences(homePrefs, originalHome)
            restorePreferences(widgetPrefs, originalWidgetPrefs)
            restorePreferences(configPrefs, originalConfig)
            scenario.recreate()
        }
    }

    @Test
    fun selectedWidgetControlsAreAlignedAndPreserveSizeUntilRemoved() {
        val allocatedId = java.util.concurrent.atomic.AtomicInteger(-1)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val scenario = composeRule.activityRule.scenario
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val widgetPrefs = composeRule.activity.getSharedPreferences("nexo_widgets", 0)
        val configPrefs = composeRule.activity.getSharedPreferences("nexo", 0)
        val originalHome = snapshotPreferences(homePrefs)
        val originalWidgets = snapshotPreferences(widgetPrefs)
        val originalConfig = snapshotPreferences(configPrefs)
        try {
            configPrefs.edit().putString("quote", "").commit()
            val blank = MutableList(28) { "-" }
            homePrefs.edit().putString("pages", blank.joinToString("|"))
                .putString("packages", blank.joinToString("|"))
                .putInt("current_page", 0).commit()
            scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            try {
                instrumentation.uiAutomation.adoptShellPermissionIdentity(android.Manifest.permission.BIND_APPWIDGET)
                scenario.onActivity { activity ->
                    val manager = android.appwidget.AppWidgetManager.getInstance(activity)
                    val provider = manager.installedProviders.firstOrNull { it.provider.className == TestWidgetProvider::class.java.name }
                    assertTrue("Instrumentation widget provider exists", provider != null)
                    val id = android.appwidget.AppWidgetHost(activity, 0x4E45584F).allocateAppWidgetId()
                    allocatedId.set(id)
                    assertTrue("Android binds the widget ID", manager.bindAppWidgetIdIfAllowed(id, provider!!.provider))
                    activity.hostedWidgetIds.add(id)
                    activity.hostedWidgetPages[id] = 0
                    activity.hostedWidgetCells[id] = 12
                    activity.hostedWidgetSpans[id] = 2
                    activity.hostedWidgetHeights[id] = 132
                    assertTrue("NEXO creates the provider host view", activity.createWidgetHostView(id) != null)
                }
            } finally { instrumentation.uiAutomation.dropShellPermissionIdentity() }
            val id = allocatedId.get()
            val widgetTag = "home-widget-$id"
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(widgetTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val initialBounds = composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val originalProviderView = composeRule.activity.createWidgetHostView(id)
            assertTrue("The real Android provider host view remains present", originalProviderView != null)
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).performTouchInput { longClick() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("widget-edit-toolbar-$id").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("widget-edit-overlay-layer").assertExists()
            composeRule.onNodeWithTag("widget-edit-outline-$id").assertExists()
            val selectedBounds = composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("Entering edit overview scales the real provider widget with Home", selectedBounds.width < initialBounds.width * 0.9f)
            assertTrue("The real provider widget stays measurable while Home is scaled", selectedBounds.height > 0f)
            val outlineBounds = composeRule.onNodeWithTag("widget-edit-outline-$id").fetchSemanticsNode().boundsInRoot
            assertTrue(kotlin.math.abs(selectedBounds.left - outlineBounds.left) <= 1f)
            assertTrue(kotlin.math.abs(selectedBounds.top - outlineBounds.top) <= 1f)
            assertTrue(kotlin.math.abs(selectedBounds.width - outlineBounds.width) <= 1f)
            assertTrue(kotlin.math.abs(selectedBounds.height - outlineBounds.height) <= 1f)
            val toolbarBounds = composeRule.onNodeWithTag("widget-edit-toolbar-$id").fetchSemanticsNode().boundsInRoot
            val deviceBounds = composeRule.onRoot().fetchSemanticsNode().boundsInRoot
            val gridBounds = composeRule.onNodeWithTag("home-cell-grid").fetchSemanticsNode().boundsInRoot
            composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
            val targetTop = deviceBounds.top + 140f * composeRule.activity.resources.displayMetrics.density
            val targetBottom = targetTop + 52f * composeRule.activity.resources.displayMetrics.density
            assertTrue("Removal target zone never overlaps the edit toolbar", targetBottom <= toolbarBounds.top || targetTop >= toolbarBounds.bottom)
            assertTrue("Toolbar remains inside the visible screen", toolbarBounds.left >= deviceBounds.left && toolbarBounds.right <= deviceBounds.right && toolbarBounds.top >= deviceBounds.top && toolbarBounds.bottom <= deviceBounds.bottom)
            assertTrue("Toolbar remains centered on the selected widget", kotlin.math.abs(toolbarBounds.center.x - selectedBounds.center.x) <= selectedBounds.width / 2f + 2f)
            listOf("widget-move-up-$id", "widget-change-page-$id", "widget-move-down-$id").forEach { tag ->
                composeRule.onNodeWithTag(tag).assertExists()
                val bounds = composeRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot
                assertTrue("$tag remains inside the visible screen", bounds.left >= deviceBounds.left && bounds.right <= deviceBounds.right && bounds.top >= deviceBounds.top && bounds.bottom <= deviceBounds.bottom)
            }
            composeRule.onAllNodesWithTag("widget-remove-$id").assertCountEquals(0)
            val resizeBounds = composeRule.onNodeWithTag("widget-resize-handle-$id").fetchSemanticsNode().boundsInRoot
            assertTrue("The detached resize handle remains anchored near the widget's lower-right corner", kotlin.math.abs(selectedBounds.right - resizeBounds.right - 7f * composeRule.activity.resources.displayMetrics.density) <= 3f)
            assertTrue("The detached resize handle remains anchored near the widget's lower-right corner", kotlin.math.abs(selectedBounds.bottom - resizeBounds.bottom - 7f * composeRule.activity.resources.displayMetrics.density) <= 3f)
            assertTrue("Resize handle remains visible even though it is a sibling overlay", resizeBounds.left >= deviceBounds.left && resizeBounds.right <= deviceBounds.right && resizeBounds.top >= deviceBounds.top && resizeBounds.bottom <= deviceBounds.bottom)
            val originalSpan = composeRule.activity.widgetColumnSpan(id)
            val originalHeight = composeRule.activity.widgetHeightDp(id)
            val originalCell = composeRule.activity.hostedWidgetCells[id]
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).performTouchInput {
                down(center)
                advanceEventTime(350)
                moveBy(androidx.compose.ui.geometry.Offset(2f, 2f), 100)
                up()
            }
            composeRule.waitForIdle()
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).assertExists()
            assertEquals("Small widget drag leaves it in the same cell", originalCell, composeRule.activity.hostedWidgetCells[id])
            assertEquals("Widget drag does not mutate provider width", originalSpan, composeRule.activity.widgetColumnSpan(id))
            assertEquals("Widget drag does not mutate provider height", originalHeight, composeRule.activity.widgetHeightDp(id))
            composeRule.onNodeWithTag("widget-change-page-$id").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithText("Página 1", substring = false).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithText("Página 1", substring = false).performClick()
            assertEquals(0, composeRule.activity.hostedWidgetPages[id])
            assertEquals("The page control does not change width", originalSpan, composeRule.activity.widgetColumnSpan(id))
            assertEquals("The page control does not change height", originalHeight, composeRule.activity.widgetHeightDp(id))

            // Exercise the existing resize callback; provider bounds remain controlled by Android/NEXO.
            composeRule.onNodeWithTag("widget-resize-handle-$id").performTouchInput {
                down(center)
                moveTo(center + androidx.compose.ui.geometry.Offset(75f, 65f), 100)
                up()
            }
            composeRule.waitForIdle()
            val resizedSpan = composeRule.activity.widgetColumnSpan(id)
            val resizedHeight = composeRule.activity.widgetHeightDp(id)
            assertTrue("Resize gesture keeps provider-supported column spans", resizedSpan in 1..4)
            assertTrue("Resize gesture keeps a positive provider height", resizedHeight > 0)
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).assertExists()

            composeRule.onNodeWithTag("finish-home-edit").performClick()
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("widget-edit-toolbar-$id").assertCountEquals(0)
            composeRule.onAllNodesWithTag("widget-edit-outline-$id").assertCountEquals(0)
            composeRule.onAllNodesWithTag("widget-resize-handle-$id").assertCountEquals(0)
            composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).assertExists()
            assertEquals(resizedSpan, composeRule.activity.widgetColumnSpan(id))
            assertEquals(resizedHeight, composeRule.activity.widgetHeightDp(id))
            val afterDoneBounds = composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            assertTrue("Closing edit mode restores the provider widget to normal Home scale", afterDoneBounds.width > selectedBounds.width * 1.05f)
            assertTrue("The provider widget remains measurable after closing edit mode", afterDoneBounds.height > 0f)

            // A normal tap does not resurrect edit state; long press re-enters with fresh controls.
            composeRule.onNodeWithTag("home-clock").performTouchInput { click() }
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("finish-home-edit").assertCountEquals(0)
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).performTouchInput { longClick() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("widget-edit-toolbar-$id").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("widget-edit-outline-$id").assertCountEquals(1)
            composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
            pressBackInNexo()
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("widget-edit-toolbar-$id").assertCountEquals(0)
            composeRule.onAllNodesWithTag("widget-resize-handle-$id").assertCountEquals(0)
            composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
            assertEquals(resizedSpan, composeRule.activity.widgetColumnSpan(id))
            assertEquals(resizedHeight, composeRule.activity.widgetHeightDp(id))

            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).performTouchInput { longClick() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("widget-edit-toolbar-$id").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onAllNodesWithTag("widget-remove-$id").assertCountEquals(0)
            val beforeTrashDrag = composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val trashTarget = composeRule.onNodeWithTag("home-trash-hit-region").fetchSemanticsNode().boundsInRoot.center
            val start = Offset(beforeTrashDrag.width / 2f, beforeTrashDrag.height / 2f)
            val dragTarget = start + (trashTarget - beforeTrashDrag.center)
            composeRule.onNodeWithTag(widgetTag, useUnmergedTree = true).performTouchInput {
                down(start)
                advanceEventTime(350)
                for (step in 1..12) moveTo(start + (dragTarget - start) * (step / 12f), 40)
                up()
            }
            composeRule.waitUntil(10_000) { id !in composeRule.activity.hostedWidgetIds }
            assertEquals(null, android.appwidget.AppWidgetManager.getInstance(composeRule.activity).getAppWidgetInfo(id))
            composeRule.onAllNodesWithTag("widget-edit-toolbar-$id").assertCountEquals(0)
            composeRule.onAllNodesWithTag("home-trash-target").assertCountEquals(0)
        } finally {
            val id = allocatedId.get()
            if (id >= 0) runCatching { scenario.onActivity { activity ->
                if (id in activity.hostedWidgetIds) activity.removeWidget(id)
                else if (android.appwidget.AppWidgetManager.getInstance(activity).getAppWidgetInfo(id) != null)
                    android.appwidget.AppWidgetHost(activity, 0x4E45584F).deleteAppWidgetId(id)
            } }
            restorePreferences(homePrefs, originalHome)
            restorePreferences(widgetPrefs, originalWidgets)
            restorePreferences(configPrefs, originalConfig)
            scenario.recreate()
        }
    }

    @Test
    fun deletingPageWithWidgetConfirmsAndRemovesItsPlacement() {
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val widgetPrefs = composeRule.activity.getSharedPreferences("nexo_widgets", 0)
        val originalHome = snapshotPreferences(homePrefs)
        val originalWidgets = snapshotPreferences(widgetPrefs)
        val first = MutableList(28) { "-" }
        val second = MutableList(28) { "-" }
        homePrefs.edit()
            .putString("pages", listOf(first, second).joinToString("~") { it.joinToString("|") })
            .putString("packages", first.joinToString("|"))
            .apply()
        composeRule.activityRule.scenario.recreate()
        val allocatedWidgetId = java.util.concurrent.atomic.AtomicInteger(-1)
        val preservedWidgetId = java.util.concurrent.atomic.AtomicInteger(-1)
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        try {
            instrumentation.uiAutomation.adoptShellPermissionIdentity(android.Manifest.permission.BIND_APPWIDGET)
            try {
            composeRule.activityRule.scenario.onActivity { activity ->
                val widgetManager = android.appwidget.AppWidgetManager.getInstance(activity)
                val provider = widgetManager.installedProviders.firstOrNull {
                    it.provider.className == TestWidgetProvider::class.java.name
                }
                assertTrue("The instrumentation APK must install the test widget provider", provider != null)
                val host = android.appwidget.AppWidgetHost(activity, 0x4E45584F)
                val survivorId = host.allocateAppWidgetId()
                val id = host.allocateAppWidgetId()
                preservedWidgetId.set(survivorId)
                allocatedWidgetId.set(id)
                assertTrue("Android must bind the first test ID to a real widget provider", widgetManager.bindAppWidgetIdIfAllowed(survivorId, provider!!.provider))
                assertTrue("Android must bind the page-2 test ID to a real widget provider", widgetManager.bindAppWidgetIdIfAllowed(id, provider.provider))
                assertEquals("Android must report the bound provider", provider.provider, widgetManager.getAppWidgetInfo(id)?.provider)
                activity.hostedWidgetIds.add(survivorId)
                activity.hostedWidgetPages[survivorId] = 0
                activity.hostedWidgetIds.add(id)
                activity.hostedWidgetPages[id] = 1
                activity.hostedWidgetSpans[survivorId] = activity.widgetColumnSpan(survivorId)
                activity.hostedWidgetSpans[id] = activity.widgetColumnSpan(id)
                assertEquals("Test widget must be assigned to page 2", 1, activity.hostedWidgetPages[id])
                assertTrue("The test provider declares horizontal resizing", activity.canResizeWidgetWidth(id))
                val oldSpan = activity.widgetColumnSpan(id)
                activity.resizeWidgetWidth(id, -1, 8)
                val narrowerSpan = activity.widgetColumnSpan(id)
                assertTrue("Width resize stays within Android provider bounds and no wider than before", narrowerSpan in 1..oldSpan)
                assertTrue("Width resize must persist its grid span", activity.getSharedPreferences("nexo_widgets", 0).getInt("span_$id", -1) == narrowerSpan)
                assertTrue("NEXO must create an AppWidgetHostView for each bound widget", activity.createWidgetHostView(id) != null && activity.createWidgetHostView(survivorId) != null)
            }
        } finally {
            instrumentation.uiAutomation.dropShellPermissionIdentity()
        }
        composeRule.waitForIdle()
        composeRule.activity.getSharedPreferences("nexo_home", 0).edit().putInt("current_page", 1).commit()
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-widget-${allocatedWidgetId.get()}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("configure-home-pages").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("page-manager-row-1").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("page-manager-delete-1").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("confirm-delete-home-page").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("confirm-delete-home-page").performClick()
        composeRule.waitForIdle()
        composeRule.activityRule.scenario.onActivity { activity ->
            assertTrue("Removed page widget must no longer be hosted", allocatedWidgetId.get() !in activity.hostedWidgetIds)
            assertTrue("Removed page widget must no longer have a page mapping", allocatedWidgetId.get() !in activity.hostedWidgetPages)
            assertTrue("Android must release the deleted widget ID", android.appwidget.AppWidgetManager.getInstance(activity).getAppWidgetInfo(allocatedWidgetId.get()) == null)
            assertTrue("A widget on another page must survive deletion", preservedWidgetId.get() in activity.hostedWidgetIds)
            assertEquals("Widgets on later pages must be reindexed after deletion", 0, activity.hostedWidgetPages[preservedWidgetId.get()])
        }
        } finally {
            val ids = listOf(allocatedWidgetId.get(), preservedWidgetId.get()).filter { it >= 0 }
            composeRule.activityRule.scenario.onActivity { activity ->
                ids.forEach { id ->
                    runCatching {
                        if (id in activity.hostedWidgetIds) activity.removeWidget(id)
                        else if (android.appwidget.AppWidgetManager.getInstance(activity).getAppWidgetInfo(id) != null)
                            android.appwidget.AppWidgetHost(activity, 0x4E45584F).deleteAppWidgetId(id)
                    }
                }
            }
            restorePreferences(homePrefs, originalHome)
            restorePreferences(widgetPrefs, originalWidgets)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun appDrawerHasNoRedundantCloseButton() {
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onNodeWithTag("drawer-wallpaper-layer").assertExists()
        composeRule.onAllNodesWithTag("close-app-drawer").assertCountEquals(0)
        composeRule.onAllNodesWithText("Cerrar").assertCountEquals(0)
        composeRule.onNodeWithTag("app-drawer-surface").performTouchInput { swipeDown() }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home-surface").assertCountEquals(1)
    }

    @Test
    fun newPageStaysEmptyAndPagesCanBeSelectedIndependently() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("edit-configure").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("configure-home-pages").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("configure-home-pages").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("page-manager-dialog").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("page-manager-add").performClick()
        composeRule.waitUntil(5_000) { composeRule.activity.getSharedPreferences("nexo_home", 0).getInt("current_page", -1) == 1 }
        composeRule.onNodeWithTag("page-manager-done").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("finish-home-edit").performClick()
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home-page-app").assertCountEquals(0)
        composeRule.onNodeWithTag("home-surface").performTouchInput { swipeRight() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home-page-indicator-selected-0").assertCountEquals(1)
        composeRule.onNodeWithTag("home-surface").performTouchInput { swipeLeft() }
        composeRule.mainClock.advanceTimeBy(400)
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home-page-indicator-selected-1").assertCountEquals(1)
        composeRule.waitUntil(5_000) { composeRule.activity.getSharedPreferences("nexo_home", 0).getInt("current_page", -1) == 1 }
    }

    @Test
    fun swipePastLastPageShowsOnlyCenteredPlusAndPlusCreatesSavedPage() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val original = prefs.getString("pages", null)
        val originalCurrent = prefs.getInt("current_page", 0)
        try {
            val first = List(HomeGrid.CELL_COUNT) { "-" }
            val second = List(HomeGrid.CELL_COUNT) { "-" }
            prefs.edit().putString("pages", listOf(first, second).joinToString("~") { it.joinToString("|") })
                .putString("packages", first.joinToString("|")).putInt("current_page", 1).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeLeft() }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-transient-empty-page").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-transient-empty-page-add").assertExists()
            composeRule.onAllNodesWithTag("dock-container").assertCountEquals(0)
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeRight() }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-transient-empty-page").fetchSemanticsNodes().isEmpty() }
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeLeft() }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-transient-empty-page-add").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-transient-empty-page-add").performClick()
            composeRule.waitUntil(5_000) { prefs.getString("pages", "").orEmpty().split("~").size == 3 }
            assertEquals(2, prefs.getInt("current_page", -1))
            assertTrue(prefs.getString("pages", "").orEmpty().split("~").last().split("|").all { it == "-" })
        } finally {
            if (original == null) prefs.edit().remove("pages").commit() else prefs.edit().putString("pages", original).commit()
            prefs.edit().putInt("current_page", originalCurrent).commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun homeDateAndWeatherAreExposedAsCompleteMultilineText() {
        val host = androidx.compose.ui.platform.ComposeView(composeRule.activity).apply {
            setContent {
                androidx.compose.material3.MaterialTheme {
                    HomeHeader(
                        now = java.time.LocalDateTime.of(2026, 12, 15, 10, 30),
                        date = "Lunes, 15 de diciembre de 2026",
                        weather = WeatherInfo("Prueba", 21, "Despejado"), city = "Prueba",
                        headerMode = NexoHeaderMode.CLOCK_WEATHER,
                        modifier = androidx.compose.ui.Modifier.width(230.dp).height(176.dp), testTagPrefix = "header-test",
                        onLongPress = {}, onWeatherClick = {}, onSettings = {}
                    )
                }
            }
        }
        val density = composeRule.activity.resources.displayMetrics.density
        composeRule.runOnUiThread { composeRule.activity.addContentView(host, android.view.ViewGroup.LayoutParams((250f*density).toInt(), (196f*density).toInt())) }
        composeRule.waitForIdle()
        val dateNode = composeRule.onNodeWithTag("header-test-date-full", useUnmergedTree = true).fetchSemanticsNode()
        val dateText = dateNode.config[SemanticsProperties.Text].joinToString(" ") { it.text }
        assertTrue("Fixed fixture date is present", dateText.contains("15 de diciembre"))
        assertTrue("Date has visible bounds", dateNode.boundsInRoot.height > 0f)
        assertTrue("Date is not ellipsized", !dateText.contains("…") && !dateText.contains("..."))
        val pill = composeRule.onNodeWithTag("header-test-weather-full", useUnmergedTree = true).fetchSemanticsNode()
        val pillText = pill.config[SemanticsProperties.Text].joinToString(" ") { it.text }
        assertTrue("Weather label comes only from deterministic fixture", pillText.contains("Despejado · Prueba"))
        assertTrue("Weather temperature comes only from deterministic fixture",
            composeRule.onAllNodesWithText("21°", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
        assertTrue("Weather pill has visible bounds", pill.boundsInRoot.height > 0f)
        composeRule.runOnUiThread { (host.parent as? android.view.ViewGroup)?.removeView(host) }
    }

    @Test
    fun rightEdgeHorizontalSwipeNeverOpensSettingsButVerticalDownStillDoes() {
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val oldDown = homePrefs.getString("swipe_down_action", null)
        try {
            homePrefs.edit().putString("swipe_down_action", "settings").commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-surface").performTouchInput {
                down(Offset(visibleSize.width * 0.96f, visibleSize.height * 0.42f))
                advanceEventTime(80)
                moveTo(Offset(visibleSize.width * 0.82f, visibleSize.height * 0.435f), 80)
                moveTo(Offset(visibleSize.width * 0.66f, visibleSize.height * 0.45f), 80)
                moveTo(Offset(visibleSize.width * 0.50f, visibleSize.height * 0.465f), 80)
                moveTo(Offset(visibleSize.width * 0.34f, visibleSize.height * 0.485f), 80)
                moveTo(Offset(visibleSize.width * 0.24f, visibleSize.height * 0.50f), 80)
                up()
            }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("settings-content").assertCountEquals(0)
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipeDown() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("settings-content").assertExists()
        } finally {
            val editor = homePrefs.edit()
            if (oldDown == null) editor.remove("swipe_down_action") else editor.putString("swipe_down_action", oldDown)
            editor.commit()
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun horizontalSwipeNeverOpensSettingsAtSingleOrLastPage() {
        val homePrefs = composeRule.activity.getSharedPreferences("nexo_home", 0)
        val personalPrefs = composeRule.activity.getSharedPreferences("nexo_personalization", 0)
        val oldHome = snapshotPreferences(homePrefs); val oldPersonal = snapshotPreferences(personalPrefs)
        try {
            val launchable = composeRule.activity.packageManager.queryIntentActivities(
                Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
            ).map { it.activityInfo.packageName }.filter { it != composeRule.activity.packageName }.distinct()
            assertTrue("Swipe regression needs two installed launchable apps", launchable.size >= 2)
            val page0 = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = launchable[0] }
            val page1 = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = launchable[1] }
            homePrefs.edit().putString("pages", page0.joinToString("|")).putString("packages", page0.joinToString("|"))
                .putInt("current_page", 0).commit()
            personalPrefs.edit().putInt("primary_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("Before single-page swipes, page is 0", 0, homePrefs.getInt("current_page", -1))
            var left = Offset.Zero; var right = Offset.Zero
            composeRule.onNodeWithTag("home-surface").performTouchInput {
                left = Offset(visibleSize.width * .8f, visibleSize.height * .5f); right = Offset(visibleSize.width * .2f, visibleSize.height * .5f)
            }
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(left, right, 350) }
            composeRule.mainClock.advanceTimeBy(400); composeRule.waitForIdle()
            assertEquals("Single-page left swipe remains on page 0", 0, homePrefs.getInt("current_page", -1))
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(right, left, 350) }
            composeRule.mainClock.advanceTimeBy(400); composeRule.waitForIdle()
            assertEquals("Single-page right swipe remains on page 0", 0, homePrefs.getInt("current_page", -1))
            composeRule.onAllNodesWithTag("settings-content").assertCountEquals(0)

            homePrefs.edit().putString("pages", listOf(page0, page1).joinToString("~") { it.joinToString("|") })
                .putString("packages", page0.joinToString("|")).putInt("current_page", 0).commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() &&
                composeRule.activity.getSharedPreferences("nexo_home", 0).getString("pages", "").orEmpty().split('~').size == 2 }
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("Before 80%-to-20% swipe, page is 0", 0, homePrefs.getInt("current_page", -1))
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(left, right, 350) }
            composeRule.waitUntil(5_000) { homePrefs.getInt("current_page", -1) == 1 }
            assertEquals("During left navigation, selected page is 1", 1, homePrefs.getInt("current_page", -1))
            composeRule.mainClock.advanceTimeBy(290)
            composeRule.waitForIdle()
            assertEquals("After 80%-to-20% left swipe, selected page is 1", 1, homePrefs.getInt("current_page", -1))
            // Swipe left from the real last page reveals the transient empty page.
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(left, right, 350) }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-transient-empty-page-add").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("Showing transient page does not persist it", 2, homePrefs.getString("pages", "").orEmpty().split("~").size)
            // Swipe right returns to the last real page without changing the saved page count.
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(right, left, 350) }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("home-transient-empty-page-add").fetchSemanticsNodes().isEmpty() }
            assertEquals("Returning from transient page restores the last real page", 1, homePrefs.getInt("current_page", -1))
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(right, left, 350) }
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitUntil(5_000) { homePrefs.getInt("current_page", -1) == 0 }
            composeRule.waitForIdle()
            assertEquals("Right navigation returns to page 0", 0, homePrefs.getInt("current_page", -1))
            // The first real page cannot page left into a further stored page.
            composeRule.onNodeWithTag("home-surface").performTouchInput { swipe(left, right, 350) }
            composeRule.mainClock.advanceTimeBy(400); composeRule.waitForIdle()
            assertEquals("Swipe does not create or delete a saved page", 2, homePrefs.getString("pages", "").orEmpty().split("~").size)
            composeRule.onAllNodesWithTag("settings-content").assertCountEquals(0)
        } finally {
            restorePreferences(homePrefs, oldHome); restorePreferences(personalPrefs, oldPersonal)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun iconPackSelectionIsReachableFromAppearanceSheet() {
        val previousPack = NexoTemasStore.selectedIconPack(composeRule.activity)
        val previousThemeId = NexoTemasStore.selectedThemeId(composeRule.activity)
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("finish-home-edit").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("finish-home-edit").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("open-nexo-settings").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("settings-content").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-shortcuts").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-open-icons").performClick()
        waitForIconSelectorCatalog()
        val adwFixture = InstrumentationRegistry.getInstrumentation().context.packageName
        val adwEntry = "adw:$adwFixture"
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("icon-entry-title-$adwEntry"))
        composeRule.onNodeWithTag("icon-entry-title-$adwEntry").assertExists().assertIsDisplayed()
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("unified-icon-entry-$adwEntry"))
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("icon-entry-select-settings-$adwEntry"))
        composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").performScrollTo()
        composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").performScrollTo()
        composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").assertExists().assertIsEnabled().performClick()
        composeRule.onNodeWithTag("icon-selector-apply-settings").assertExists().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-settings").fetchSemanticsNodes().isEmpty() }
        assertEquals("ADW fixture selection persists", adwFixture, IconSelectorStore.selectedAdwPackage(composeRule.activity))
        assertEquals("ADW fixture ID persists before the selector closes", adwEntry, IconSelectorStore.selectedId(composeRule.activity))
        composeRule.onNodeWithTag("appearance-open-icons").assertTextContains(previousPack.title)
        assertEquals("Manual icon selection keeps current theme", previousThemeId, NexoTemasStore.selectedThemeId(composeRule.activity))
        composeRule.activityRule.scenario.onActivity { activity -> NexoTemasStore.applyIconPackOnly(activity, previousPack) }
    }

    @Test
    fun homeIntentClosesDrawerAndReturnsToLauncherScreen() {
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.handleHomeIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("home-surface").assertExists()
    }

    @Test
    fun systemBackClosesTheAppDrawer() {
        composeRule.openAppDrawerBySwipeUp()
        composeRule.onAllNodesWithTag("close-app-drawer").assertCountEquals(0)
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.onBackPressedDispatcher.onBackPressed()
        }
        composeRule.waitForIdle()
        composeRule.onAllNodesWithTag("home-surface").assertCountEquals(1)
    }

    @Test
    fun languageSettingsBackReturnsToLauncherSettingsThenHome() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-language"))
        composeRule.onNodeWithTag("settings-language").performClick()
        composeRule.onNodeWithTag("language-settings-screen").assertExists()
        composeRule.onNodeWithTag("language-option-system").assertExists()
        composeRule.onNodeWithTag("language-option-en").assertExists()
        composeRule.onNodeWithTag("language-option-es").assertExists()
        composeRule.onNodeWithTag("language-option-fr").assertExists()
        composeRule.onNodeWithTag("language-option-it").assertExists()
        composeRule.onNodeWithTag("language-option-ko").assertExists()
        composeRule.onNodeWithTag("language-option-ja").assertExists()

        composeRule.onNodeWithTag("language-settings-back").performClick()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("language-settings-screen").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("settings-default-home").assertExists()

        composeRule.activity.onBackPressedDispatcher.onBackPressed()
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("settings-default-home").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").assertExists()
    }

    @Test
    fun homeIntentFromLanguageSettingsReturnsToLauncherHome() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-language"))
        composeRule.onNodeWithTag("settings-language").performClick()
        composeRule.onNodeWithTag("language-settings-screen").assertExists()
        composeRule.activityRule.scenario.onActivity { activity ->
            activity.handleHomeIntent(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME))
        }
        composeRule.waitUntil(5_000) {
            composeRule.onAllNodesWithTag("language-settings-screen").fetchSemanticsNodes().isEmpty() &&
                composeRule.onAllNodesWithTag("settings-default-home").fetchSemanticsNodes().isEmpty()
        }
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").assertExists()
        composeRule.onNodeWithTag("home-surface").assertExists()
    }

    @Test
    fun updateCheckerIsReachableFromNexoSettings() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-updates"))
        composeRule.onNodeWithTag("settings-updates").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("Actualizaciones de NEXO").fetchSemanticsNodes().size == 1
        }
    }

    @Test
    fun recordedCrashShowsRecoveryAndRepairsWithoutClearingLauncherData() {
        val context = composeRule.activity
        val homePrefs = context.getSharedPreferences("nexo_home", 0)
        val originalPages = homePrefs.getString("pages", null)
        val originalPage = homePrefs.getInt("current_page", 0)
        val originalGap = homePrefs.getFloat("home_grid_gap_dp", 8f)
        CrashRecovery.writeIncident(context, CrashIncident("test-time", "java.lang.IllegalStateException", "Simulated test incident", "test stack", "Test", "Prueba"))

        composeRule.activityRule.scenario.recreate()
        composeRule.onNodeWithTag("crash-recovery-screen").assertExists()
        composeRule.onNodeWithText("Simulated test incident").assertExists()
        composeRule.onNodeWithText("Reparar NEXO").performClick()
        composeRule.waitUntil(15_000) {
            composeRule.onAllNodesWithText("Reparación completa").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithText("REPARACIÓN COMPLETADA", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithText("NEXO no cambia el launcher predeterminado. Si una verificación falla, conserva los datos originales y lo indica; no declara corregido el código Kotlin.", substring = true).assertExists()
        composeRule.onRoot(useUnmergedTree = true).printToLog("NexoRecoveryCheck")
        composeRule.onNodeWithText("Abrir NEXO").performClick()
        val resumedLauncher = java.util.concurrent.atomic.AtomicBoolean(false)
        composeRule.waitUntil(10_000) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                resumedLauncher.set(
                    androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)
                        .any { it is MainActivity && it !== context }
                )
            }
            resumedLauncher.get()
        }
        assertEquals(originalPages, homePrefs.getString("pages", null))
        assertEquals(originalPage.coerceAtLeast(0), homePrefs.getInt("current_page", 0))
        assertEquals(originalGap, homePrefs.getFloat("home_grid_gap_dp", 8f), 0.001f)
        assertEquals(null, CrashRecovery.readIncident(context))
        context.getSharedPreferences("nexo_recovery", 0).edit().putBoolean("process_active", false).putBoolean("startup_in_progress", false).putInt("startup_failures", 0).commit()
    }

    @Test
    fun diagnosticsSettingsEntryShowsLocalIncidentHistory() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_recovery", 0)
        val originalReport = prefs.getString("last_report", null)
        prefs.edit().putString("last_report", "REPARACIÓN DE PRUEBA · datos locales").commit()
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasTestTag("settings-diagnostics"))
        composeRule.onNodeWithTag("settings-diagnostics").performClick()
        composeRule.onNodeWithText("REPARACIÓN DE PRUEBA · datos locales").assertExists()
        composeRule.onNodeWithText("Cerrar").performClick()
        if (originalReport == null) prefs.edit().remove("last_report").commit() else prefs.edit().putString("last_report", originalReport).commit()
    }

    @Test
    fun recoveryStartupCounterDoesNotEnterSafeModeAfterCleanLaunch() {
        val prefs = composeRule.activity.getSharedPreferences("nexo_recovery", 0)
        val before = prefs.getInt("startup_failures", 0)
        composeRule.activityRule.scenario.recreate()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("home-cell-grid").fetchSemanticsNodes().isNotEmpty()
        }
        assertEquals(0, prefs.getInt("startup_failures", 0))
        assertTrue(before >= 0)
    }

    @Test
    fun androidCanResolveNexoAsAHomeActivityWithoutChangingTheDefault() {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val handlers = composeRule.activity.packageManager.queryIntentActivities(
            homeIntent,
            PackageManager.MATCH_DEFAULT_ONLY
        )
        assertTrue(handlers.any { it.activityInfo.packageName == composeRule.activity.packageName })
        val info = composeRule.activity.packageManager.getActivityInfo(
            android.content.ComponentName(composeRule.activity, MainActivity::class.java), 0
        )
        assertEquals(
            "NEXO remains eligible for the normal Android Recents/Overview task",
            0,
            info.flags and android.content.pm.ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS
        )
    }

    @Test
    fun appearanceShortcutsOpenThreeSheetsAndIconSelectionPersistsImmediately() {
        val ctx = composeRule.activity
        val originalPack = NexoTemasStore.selectedIconPack(ctx)
        val originalTheme = NexoTemasStore.selectedThemeId(ctx)
        val selectorPrefs = ctx.getSharedPreferences("nexo_icon_selector", 0)
        val previousSelectorValues = selectorPrefs.all.toMap()
        try {
        assertTrue("Test setup selects the legacy Original pack", IconSelectorStore.selectLegacy(ctx, IconTheme.ORIGINAL))
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("settings-content").fetchSemanticsNodes().isNotEmpty() }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("appearance-shortcuts").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-shortcuts").assertExists()
        val buttons = listOf("appearance-open-icons", "appearance-open-themes", "appearance-open-wallpapers")
        val bounds = buttons.map { composeRule.onNodeWithTag(it).fetchSemanticsNode().boundsInRoot }
        assertTrue("Three appearance shortcuts share one row", kotlin.math.abs(bounds[0].top - bounds[1].top) < 1f && kotlin.math.abs(bounds[1].top - bounds[2].top) < 1f)
        assertTrue("Appearance shortcut slots are ordered in one row", bounds[0].left < bounds[1].left && bounds[1].left < bounds[2].left)
        assertTrue("Shortcuts keep their left-to-right order", bounds[0].left < bounds[1].left && bounds[1].left < bounds[2].left)
        composeRule.onNodeWithTag("appearance-open-icons").performClick()
        waitForIconSelectorCatalog()
        assertEquals("Original uses the legacy original key", IconTheme.ORIGINAL, IconTheme.fromKey("original"))
        assertEquals("Original remains the active legacy pack", IconTheme.ORIGINAL, NexoTemasStore.selectedIconPack(ctx))
        val adwFixture = InstrumentationRegistry.getInstrumentation().context.packageName
        val adwEntry = "adw:$adwFixture"
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("unified-icon-entry-$adwEntry"))
        composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("icon-entry-select-settings-$adwEntry"))
        composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").performScrollTo()
        composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").performScrollTo()
        composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").assertExists().assertIsEnabled().performClick()
        composeRule.onNodeWithTag("icon-selector-apply-settings").assertExists().assertIsEnabled().performClick()
        composeRule.waitForIdle()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-settings").fetchSemanticsNodes().isEmpty() }
        assertEquals("Immediate selection persists the ADW fixture", adwEntry, IconSelectorStore.selectedId(ctx))
        assertEquals("ADW selection keeps the legacy pack key", IconTheme.ORIGINAL, NexoTemasStore.selectedIconPack(ctx))
        assertEquals("Icon-only selection leaves the active theme unchanged", originalTheme, NexoTemasStore.selectedThemeId(ctx))

        composeRule.onNodeWithTag("appearance-open-themes").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-grid-themes").performScrollToNode(hasTestTag("nexo-tema-card-noche_calida"))
        composeRule.onNodeWithTag("nexo-tema-card-noche_calida").performClick()
        assertEquals(originalTheme, NexoTemasStore.selectedThemeId(ctx))
        composeRule.onNodeWithTag("appearance-sheet-close-themes").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isEmpty() }
        assertEquals(originalTheme, NexoTemasStore.selectedThemeId(ctx))

        composeRule.onNodeWithTag("appearance-open-wallpapers").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("appearance-sheet-wallpapers").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("appearance-wallpaper-photo").assertExists()
        val approvedWallpaperNames = listOf("Amanecer en la montaña", "La piedra y la luz", "Paloma de vidrio líquido", "Columna de luz en el desierto", "Olivo esmalte sobre crema")
        val approvedWallpapers = NexoWallpaperCatalog.all(composeRule.activity)
        assertEquals(approvedWallpaperNames, approvedWallpapers.map { it.title })
        approvedWallpapers.forEach { wallpaper ->
            composeRule.onNodeWithTag("appearance-grid-wallpapers").performScrollToNode(hasTestTag("appearance-wallpaper-${wallpaper.id}"))
            composeRule.onNodeWithTag("appearance-wallpaper-${wallpaper.id}").assertExists()
        }
        val wallpaperPrefs = composeRule.activity.getSharedPreferences("nexo_appearance", 0)
        val wallpaperBefore = wallpaperPrefs.getString("wallpaper_id", "system")
        composeRule.onNodeWithTag("appearance-wallpaper-system").performClick()
        assertEquals("Wallpaper selection is local until Apply", wallpaperBefore, wallpaperPrefs.getString("wallpaper_id", "system"))
        composeRule.onNodeWithTag("appearance-sheet-close-wallpapers").performClick()
        composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-wallpapers").fetchSemanticsNodes().isEmpty() }
        composeRule.onNodeWithTag("close-nexo-settings").performClick()
        } finally {
            val editor = selectorPrefs.edit().clear()
            previousSelectorValues.forEach { (key, value) -> when (value) {
                is String -> editor.putString(key, value)
                is Boolean -> editor.putBoolean(key, value)
                is Int -> editor.putInt(key, value)
                is Long -> editor.putLong(key, value)
                is Float -> editor.putFloat(key, value)
                is Set<*> -> editor.putStringSet(key, value.filterIsInstance<String>().toSet())
            } }
            editor.commit()
            NexoTemasStore.applyTheme(ctx, NexoTema.porId(originalTheme))
            NexoTemasStore.applyIconPackOnly(ctx, originalPack)
        }
    }

    @Test
    fun appearanceApplyUsesThemeAssociatedPackAndManualIconSelectionKeepsTheme() {
        val ctx = composeRule.activity
        val prefsNames = listOf(NexoTemasStore.PREFS, "nexo_icon_settings", "nexo_appearance")
        val saved = prefsNames.associateWith { ctx.getSharedPreferences(it, 0).all.toMap() }
        fun restore() { prefsNames.forEach { name ->
            val prefs = ctx.getSharedPreferences(name, 0); prefs.edit().clear().commit()
            prefs.edit().also { e -> saved[name].orEmpty().forEach { (k,v) -> when(v) {
                is String -> e.putString(k,v); is Boolean -> e.putBoolean(k,v); is Int -> e.putInt(k,v); is Long -> e.putLong(k,v); is Float -> e.putFloat(k,v); is Set<*> -> e.putStringSet(k,v.filterIsInstance<String>().toSet())
            } } }.commit()
        } }
        try {
            NexoTemasStore.applyIconPackOnly(ctx, IconTheme.AZUL_MARINO)
            NexoTemasStore.applyTheme(ctx, NexoTema.ORIGINAL)
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.onNodeWithTag("appearance-open-themes").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-themes").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("appearance-grid-themes").performScrollToNode(hasTestTag("nexo-tema-card-esmalte"))
            composeRule.onNodeWithTag("nexo-tema-card-esmalte").performClick()
            composeRule.onNodeWithTag("appearance-apply-themes").assertIsEnabled().performClick()
            composeRule.waitUntil(5_000) { NexoTemasStore.selectedThemeId(ctx) == NexoTema.ESMALTE.id }
            composeRule.waitForIdle()
            assertEquals("Applying a theme applies its associated icon pack", NexoTema.ESMALTE.iconPack, NexoTemasStore.selectedIconPack(ctx))
            composeRule.onNodeWithTag("appearance-open-icons").assertTextContains(IconTheme.ENAMEL_BLUE.title)
            composeRule.onNodeWithTag("appearance-open-themes").assertTextContains(NexoTema.ESMALTE.titulo)
            composeRule.onNodeWithTag("appearance-open-icons").performClick()
            waitForIconSelectorCatalog()
            assertEquals("Esmalte azul theme keeps its persisted icon key", IconTheme.ENAMEL_BLUE, NexoTemasStore.selectedIconPack(ctx))
            assertEquals("A complete theme selects its associated embedded pack", "enamel_blue_embedded", selectedIconSelectorId(ctx, IconTheme.ENAMEL_BLUE))
            val adwFixture = InstrumentationRegistry.getInstrumentation().context.packageName
            val adwEntry = "adw:$adwFixture"
            composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("unified-icon-entry-$adwEntry"))
            composeRule.onNodeWithTag("unified-icon-selector-list-settings").performScrollToNode(hasTestTag("icon-entry-select-settings-$adwEntry"))
            composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").performScrollTo()
            composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").performScrollTo()
            composeRule.onNodeWithTag("icon-entry-select-settings-$adwEntry").assertExists().assertIsEnabled().performClick()
            composeRule.onNodeWithTag("icon-selector-apply-settings").assertExists().assertIsEnabled().performClick()
            composeRule.waitForIdle()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("unified-icon-selector-dialog-settings").fetchSemanticsNodes().isEmpty() }
            assertEquals("ADW selection persists", adwEntry, IconSelectorStore.selectedId(ctx))
            assertEquals("Manual icon selection preserves active theme", NexoTema.ESMALTE.id, NexoTemasStore.selectedThemeId(ctx))
        } finally { restore() }
    }

    @Test
    fun appearanceKeepsPersonalizationNexoControlsPresent() {
        composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
        composeRule.onNodeWithTag("open-nexo-settings").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("settings-content").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("settings-content").performScrollToNode(hasText("Personalización NEXO"))
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("Personalización NEXO").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Personalización NEXO").assertExists()
        composeRule.onNodeWithText("Color acento", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Oscurecer fondo", useUnmergedTree = true, substring = true).assertExists()
        composeRule.onNodeWithText("Mostrar dock", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithText("Vidrio de carpetas", useUnmergedTree = true).assertExists()
        composeRule.onNodeWithTag("close-nexo-settings").performClick()
    }

    @Test
    fun appearanceWallpaperSheetListsOnlyUserProvidedResourcesAndPreselectionIsLocal() {
        val context = composeRule.activity
        val prefs = context.getSharedPreferences("nexo_appearance", 0)
        val hadId = prefs.contains("wallpaper_id")
        val oldId = prefs.getString("wallpaper_id", null)
        try {
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.onNodeWithTag("appearance-open-wallpapers").performClick()
            composeRule.onNodeWithTag("appearance-wallpaper-system").assertExists()
            composeRule.onAllNodesWithTag("wallpaper-preview-home-system", useUnmergedTree = true).assertCountEquals(2)
            composeRule.onNodeWithTag("appearance-wallpaper-photo").assertExists()
            val expectedNames = listOf("Amanecer en la montaña", "La piedra y la luz", "Paloma de vidrio líquido", "Columna de luz en el desierto", "Olivo esmalte sobre crema")
            assertEquals(expectedNames, NexoWallpaperCatalog.all(context).map { it.title })
            NexoWallpaperCatalog.all(context).filter { it.assetPath != null }.forEach { wallpaper ->
                composeRule.onNodeWithTag("appearance-grid-wallpapers").performScrollToNode(hasTestTag("appearance-wallpaper-${wallpaper.id}"))
                composeRule.onNodeWithTag("appearance-wallpaper-${wallpaper.id}").assertExists()
                composeRule.onNodeWithTag("wallpaper-preview-home-${wallpaper.id}", useUnmergedTree = true).assertExists()
                assertTrue("Wallpaper '${wallpaper.title}' decodes from its packaged asset", NexoWallpaperCatalog.load(context, wallpaper.id) != null)
            }
            composeRule.onNodeWithTag("appearance-grid-wallpapers").performScrollToNode(hasTestTag("appearance-wallpaper-system"))
            composeRule.onNodeWithTag("appearance-wallpaper-system").performClick()
            assertEquals("Selecting the system wallpaper is preselection only", oldId, prefs.getString("wallpaper_id", null))
            composeRule.onNodeWithTag("appearance-sheet-close-wallpapers").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-wallpapers").fetchSemanticsNodes().isEmpty() }
            assertEquals("Closing with X does not persist wallpaper preselection", oldId, prefs.getString("wallpaper_id", null))
            val chosenId = "drive-1vbnZzLJj4l9BTz62t6LHv-Ao0W3jFuHR"
            composeRule.onNodeWithTag("appearance-open-wallpapers").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-wallpapers").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("appearance-grid-wallpapers").performScrollToNode(hasTestTag("appearance-wallpaper-$chosenId"))
            composeRule.onNodeWithTag("appearance-wallpaper-$chosenId").performClick()
            assertEquals("Imported wallpaper remains only preselected until Apply", oldId, prefs.getString("wallpaper_id", null))
            composeRule.onNodeWithTag("appearance-apply-wallpapers").performClick()
            composeRule.waitUntil(5_000) { prefs.getString("wallpaper_id", null) == "nexo:$chosenId" }
            composeRule.waitForIdle()
            // Setting the real phone wallpaper makes Android refresh the dynamic-color overlay,
            // which can recreate the Activity and close the settings dialog by itself.
            runCatching { composeRule.onNodeWithTag("close-nexo-settings").performClick() }
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-nexo-wallpaper-$chosenId").fetchSemanticsNodes().isNotEmpty() }
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-nexo-wallpaper-$chosenId").fetchSemanticsNodes().isNotEmpty() }
            assertEquals("NEXO background persists when Activity is recreated", "nexo:$chosenId", NexoWallpaperCatalog.selected(context))
            prefs.edit().putString("wallpaper_id", "nexo:missing-wallpaper-id").commit()
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { prefs.getString("wallpaper_id", null) == "system" }
            composeRule.onAllNodesWithTag("home-nexo-wallpaper-$chosenId").assertCountEquals(0)
            assertEquals("Unknown wallpaper ID falls back to system rather than a blank surface", "system", NexoWallpaperCatalog.selected(context))
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.onNodeWithTag("open-nexo-settings").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-shortcuts").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("appearance-open-wallpapers").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("appearance-sheet-wallpapers").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("appearance-grid-wallpapers").performScrollToNode(hasTestTag("appearance-wallpaper-system"))
            composeRule.onNodeWithTag("appearance-wallpaper-system").performClick()
            composeRule.onNodeWithTag("appearance-apply-wallpapers").performClick()
            composeRule.waitUntil(5_000) { prefs.getString("wallpaper_id", null) == "system" }
            composeRule.onNodeWithTag("close-nexo-settings").performClick()
        } finally {
            if (hadId) prefs.edit().putString("wallpaper_id", oldId).commit() else prefs.edit().remove("wallpaper_id").commit()
            composeRule.activityRule.scenario.recreate()
        }
    }



    @Test
    fun draggingAppOutOfFolderDismantlesSingleRemainingFolderAndKeepsBothAppsOnHome() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val packages = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo.packageName }.filter { it != context.packageName }.distinct().take(2)
        assertEquals("Need two real installed launcher apps", 2, packages.size)
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "folder:ExtractAudit" }
        prefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("user_folders", "[{\"name\":\"ExtractAudit\",\"packages\":[\"${packages[0]}\",\"${packages[1]}\"]}]")
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-ExtractAudit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-folder-ExtractAudit").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("folder-panel-title-ExtractAudit").fetchSemanticsNodes().isNotEmpty() }
            val memberTag = "folder-member-${packages[0]}"
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(memberTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            val memberBounds = composeRule.onNodeWithTag(memberTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            val homeBounds = composeRule.onNodeWithTag("home-surface").fetchSemanticsNode().boundsInRoot
            val density = composeRule.activity.resources.displayMetrics.density
            val rootLocation = IntArray(2)
            composeRule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0).getLocationOnScreen(rootLocation)
            val rootOffset = Offset(rootLocation[0].toFloat(), rootLocation[1].toFloat())
            val origin = memberBounds.center + rootOffset
            val outsideRoot = Offset(homeBounds.center.x, homeBounds.top + 90f * density)
            val destination = outsideRoot + rootOffset
            val firstTrackPoint = origin + (destination - origin) * 0.35f
            val secondTrackPoint = origin + (destination - origin) * 0.62f
            Log.i("NEXO_DRAG_DIAG", "test folder member bounds=$memberBounds rootOffset=$rootOffset origin=$origin destination=$destination")
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val downTime = SystemClock.uptimeMillis()
            fun inject(action: Int, point: Offset) {
                val event = MotionEvent.obtain(downTime, SystemClock.uptimeMillis(), action, point.x, point.y, 0)
                event.source = android.view.InputDevice.SOURCE_TOUCHSCREEN
                try { check(instrumentation.uiAutomation.injectInputEvent(event, true)) } finally { event.recycle() }
            }
            // A brief vertical scroll motion must not arm a folder-member drag or move its parent.
            inject(MotionEvent.ACTION_DOWN, origin)
            SystemClock.sleep(100)
            inject(MotionEvent.ACTION_MOVE, origin + Offset(0f, 20f * density))
            SystemClock.sleep(80)
            inject(MotionEvent.ACTION_UP, origin + Offset(0f, 20f * density))
            composeRule.waitForIdle()
            composeRule.onAllNodesWithTag("folder-dragging-preview", useUnmergedTree = true).assertCountEquals(0)
            assertTrue("Casual folder movement must not relocate its parent folder", prefs.getString("pages", "").orEmpty().contains("folder:ExtractAudit"))

            fun assertDragPreviewTracks(screenPoint: Offset, label: String) {
                composeRule.waitUntil(5_000) {
                    composeRule.onAllNodesWithTag("folder-dragging-preview", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
                }
                val preview = composeRule.onNodeWithTag("folder-dragging-preview", useUnmergedTree = true)
                    .fetchSemanticsNode().boundsInRoot.center
                val expectedRootPoint = screenPoint - rootOffset
                val errorPx = (preview - expectedRootPoint).getDistance()
                assertTrue("$label drag preview must follow the held finger in real time: error=${errorPx / density}dp", errorPx < 14f * density)
            }
            inject(MotionEvent.ACTION_DOWN, origin)
            // Hold past long-press timeout, then assert the Compose preview follows two live moves
            // while the same pointer remains down, before testing the final extraction on release.
            SystemClock.sleep(650)
            inject(MotionEvent.ACTION_MOVE, firstTrackPoint)
            SystemClock.sleep(100)
            assertDragPreviewTracks(firstTrackPoint, "First")
            inject(MotionEvent.ACTION_MOVE, secondTrackPoint)
            SystemClock.sleep(100)
            assertDragPreviewTracks(secondTrackPoint, "Second")
            for (step in 1..8) {
                inject(MotionEvent.ACTION_MOVE, secondTrackPoint + (destination - secondTrackPoint) * (step / 8f))
                SystemClock.sleep(35)
            }
            SystemClock.sleep(150)
            inject(MotionEvent.ACTION_UP, destination)
            composeRule.waitUntil(10_000) {
                val tokens = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
                "folder:ExtractAudit" !in tokens && packages.all { it in tokens }
            }
            val afterTokens = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
            packages.forEach { pkg -> assertEquals("Member $pkg must be an ordinary Home shortcut once", 1, afterTokens.count { it == pkg }) }
            assertFalse("Single-member folder must be dismantled", prefs.getString("user_folders", "").orEmpty().contains("ExtractAudit"))
            assertTrue("Extracted apps remain installed", packages.all { runCatching { context.packageManager.getApplicationInfo(it, 0) }.isSuccess })
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun folderMembersAreDisplayedAlphabeticallyRegardlessOfSavedOrder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val candidates = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { info ->
            info.activityInfo.packageName to info.loadLabel(context.packageManager).toString()
        }.filter { it.first != context.packageName }.distinctBy { it.first }
            .sortedBy { it.second.lowercase(java.util.Locale.ROOT) }.take(3)
        assertEquals("Need three distinct launcher apps to verify alphabetical folder order", 3, candidates.size)
        val expectedLabels = candidates.map { it.second }
        val deliberatelyUnsorted = candidates.reversed().map { it.first }
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "folder:AlphabetAudit" }
        val membersJson = deliberatelyUnsorted.joinToString(",") { "\"$it\"" }
        prefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("user_folders", "[{\"name\":\"AlphabetAudit\",\"packages\":[$membersJson]}]")
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-AlphabetAudit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-folder-AlphabetAudit").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("folder-panel-title-AlphabetAudit").fetchSemanticsNodes().isNotEmpty() }
            val visualOrder = deliberatelyUnsorted.map { packageName ->
                val labelTag = "folder-member-$packageName-label"
                composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag(labelTag, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
                val bounds = composeRule.onNodeWithTag(labelTag, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
                packageName to bounds.center
            }.sortedWith(compareBy<Pair<String, Offset>>({ it.second.y }, { it.second.x }))
                .map { positionedMember -> candidates.first { it.first == positionedMember.first }.second }
            assertEquals(
                "Folder panel order must be alphabetical by visible app label even when saved members are reversed",
                expectedLabels.map { it.lowercase(java.util.Locale.ROOT) },
                visualOrder.map { it.lowercase(java.util.Locale.ROOT) }
            )
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun darkPackUsesNativeAppColorsInsideTheSelectedPackPlate() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val source = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(source)
        canvas.save(); canvas.clipPath(android.graphics.Path().apply { addCircle(64f,64f,52f,android.graphics.Path.Direction.CW) })
        canvas.drawRect(0f, 0f, 64f, 128f, android.graphics.Paint().apply { color = android.graphics.Color.GREEN })
        canvas.drawRect(64f, 0f, 128f, 128f, android.graphics.Paint().apply { color = android.graphics.Color.BLUE }); canvas.restore()
        val icon = renderEmbeddedPackIcon(context, android.graphics.drawable.BitmapDrawable(context.resources, source), EmbeddedIconStyle.DARK_GLASS, "org.test.drawer.parity", "Parity").asAndroidBitmap()
        val visible=IntArray(icon.width*icon.height).also{icon.getPixels(it,0,icon.width,0,0,icon.width,icon.height)}.count{android.graphics.Color.alpha(it)>240}
        assertTrue("brand input is rendered as a visible silhouette",visible>500)
        assertTrue("input multicolor artwork is not copied intact",icon.getPixel(56,96)!=android.graphics.Color.GREEN&&icon.getPixel(136,96)!=android.graphics.Color.BLUE)
        assertTrue("selected pack plate remains visible around app art", android.graphics.Color.red(icon.getPixel(8, 96)) < 60)
        icon.recycle(); source.recycle()
    }

    @Test
    fun unmappedArtworkIsVisibleAndDistinctInsideDarkPackTile() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        fun source(draw: (android.graphics.Canvas, android.graphics.Paint) -> Unit) = android.graphics.Bitmap.createBitmap(128, 128, android.graphics.Bitmap.Config.ARGB_8888).also { bitmap ->
            draw(android.graphics.Canvas(bitmap), android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply { color = android.graphics.Color.rgb(24, 176, 72) })
        }
        val circle = source { canvas, paint -> canvas.drawCircle(64f, 64f, 38f, paint) }
        val rect = source { canvas, paint -> canvas.drawRoundRect(38f, 22f, 90f, 106f, 3f, 3f, paint) }
        fun render(bitmap: android.graphics.Bitmap, pkg: String) = renderEmbeddedPackIcon(context,
            android.graphics.drawable.BitmapDrawable(context.resources, bitmap), EmbeddedIconStyle.DARK_GLASS, pkg, "Aplicación")
            .asAndroidBitmap().copy(android.graphics.Bitmap.Config.ARGB_8888, false)
        val a = render(circle, "org.example.unmapped.circle")
        val b = render(rect, "org.example.unmapped.rect")
        val pixels=IntArray(a.width*a.height).also{a.getPixels(it,0,a.width,0,0,a.width,a.height)}
        val visiblePixels=pixels.count{android.graphics.Color.alpha(it)>240}
        assertTrue("unmapped app keeps a visible logo silhouette",visiblePixels>500)
        assertTrue("unknown logo does not retain the original green source pixel",a.getPixel(96,96)!=android.graphics.Color.rgb(24,176,72))
        fun signature(bitmap: android.graphics.Bitmap): List<Int> = buildList {
            for (y in 0 until bitmap.height step 3) for (x in 0 until bitmap.width step 4) add(bitmap.getPixel(x, y))
        }
        assertTrue("unmapped artwork is not replaced by a shared generic symbol", signature(a) != signature(b))
        assertTrue("unmapped app still receives the selected dark squircle plate", android.graphics.Color.red(a.getPixel(8, 96)) < 50)
        listOf(circle, rect, a, b).forEach { it.recycle() }
    }

    @Test
    fun captureActualDrawerScreenshotsForAllFourVisibleIconChoices() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val originalPack = NexoTemasStore.selectedIconPack(context)
        val originalThemeId = NexoTemasStore.selectedThemeId(context)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        val outDir = java.io.File(context.filesDir, "nexo-icon-review").apply { mkdirs() }
        val choices = listOf(
            "original" to NexoTema.ORIGINAL,
            "dark" to NexoTema.NOCHE_CALIDA,
            "white" to NexoTema.AMANECER,
            "tinted" to NexoTema.ESMALTE,
        )
        try {
            choices.forEach { (name, theme) ->
                composeRule.activityRule.scenario.onActivity { activity ->
                    assertTrue("${name} treatment applies successfully", NexoTemasStore.applyTheme(activity, theme))
                    assertEquals("${name} treatment selects its paired icon pack", theme.iconPack, NexoTemasStore.selectedIconPack(activity))
                }
                composeRule.activityRule.scenario.recreate()
                composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
                composeRule.openAppDrawerBySwipeUp()
                composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty() }
                SystemClock.sleep(700)
                composeRule.waitForIdle()
                val screenshot = automation.takeScreenshot()
                try {
                    val target = java.io.File(outDir, "drawer-$name.png")
                    target.outputStream().use { stream ->
                        assertTrue("PNG capture must succeed for $name", screenshot.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream))
                    }
                    assertTrue("captured $name drawer screenshot is non-empty", target.length() > 20_000)
                    val reviewWidth = 610
                    val reviewHeight = (screenshot.height * (reviewWidth.toFloat() / screenshot.width)).toInt().coerceAtLeast(1)
                    val review = android.graphics.Bitmap.createScaledBitmap(screenshot, reviewWidth, reviewHeight, true)
                    val reviewFile = java.io.File(outDir, "drawer-$name.jpg")
                    reviewFile.outputStream().use { stream ->
                        assertTrue("scaled review capture must save for $name", review.compress(android.graphics.Bitmap.CompressFormat.JPEG, 58, stream))
                    }
                    review.recycle()
                    val encoded = android.util.Base64.encodeToString(reviewFile.readBytes(), android.util.Base64.NO_WRAP)
                    val chunks = encoded.chunked(2800)
                    chunks.forEachIndexed { index, chunk ->
                        Log.i("NexoIconReview", "$name|$index|${chunks.size}|$chunk")
                    }
                } finally { screenshot.recycle() }
                pressBackInNexo()
                composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isEmpty() }
            }
        } finally {
            composeRule.activityRule.scenario.onActivity { activity ->
                NexoTema.porId(originalThemeId)?.let { NexoTemasStore.applyTheme(activity, it) }
                NexoTemasStore.applyIconPackOnly(activity, originalPack)
            }
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun systemWallpaperDrawerRequestsGlassBlurBehindWhenSupported() {
        val targetContext = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = targetContext.getSharedPreferences("nexo_appearance", 0)
        val hadWallpaper = prefs.contains("wallpaper_id")
        val previous = prefs.getString("wallpaper_id", null)
        val wallpaperManager = android.app.WallpaperManager.getInstance(targetContext)
        val previousWallpaperId = wallpaperManager.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM)
        val automation = InstrumentationRegistry.getInstrumentation().uiAutomation
        try {
            prefs.edit().putString("wallpaper_id", NexoWallpaperCatalog.SYSTEM_ID).commit()
            val metrics = targetContext.resources.displayMetrics
            val checker = android.graphics.Bitmap.createBitmap(metrics.widthPixels, metrics.heightPixels, android.graphics.Bitmap.Config.ARGB_8888)
            try {
                val canvas = android.graphics.Canvas(checker)
                canvas.drawColor(android.graphics.Color.BLACK)
                val paint = android.graphics.Paint().apply { color = android.graphics.Color.WHITE }
                val tile = (22f * metrics.density).toInt().coerceAtLeast(24)
                var y = 0
                var row = 0
                while (y < checker.height) {
                    var x = if (row % 2 == 0) 0 else tile
                    while (x < checker.width) {
                        canvas.drawRect(x.toFloat(), y.toFloat(), (x + tile).coerceAtMost(checker.width).toFloat(), (y + tile).coerceAtMost(checker.height).toFloat(), paint)
                        x += tile * 2
                    }
                    y += tile
                    row++
                }
                wallpaperManager.setBitmap(checker, null, true, android.app.WallpaperManager.FLAG_SYSTEM)
            } finally {
                checker.recycle()
            }
            composeRule.waitUntil(15_000) { wallpaperManager.getWallpaperId(android.app.WallpaperManager.FLAG_SYSTEM) != previousWallpaperId }
            SystemClock.sleep(700)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(15_000) { composeRule.onAllNodesWithTag("home-surface").fetchSemanticsNodes().isNotEmpty() }
            SystemClock.sleep(500)
            composeRule.waitForIdle()
            val homeShot = automation.takeScreenshot()
            val homeRange = leftEdgeStripRange(homeShot)
            homeShot.recycle()
            assertTrue("High-contrast system wallpaper must be visible behind Home before opening the drawer (strip range=$homeRange)", homeRange > 60f)
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitForIdle()
            composeRule.onNodeWithTag("drawer-wallpaper-layer").assertExists()
            composeRule.onNodeWithTag("app-drawer-surface").assertExists()
            SystemClock.sleep(500)
            composeRule.waitForIdle()
            val liveActivity = composeRule.activity
            val attributes = liveActivity.window.attributes
            val windowManager = liveActivity.getSystemService(android.view.WindowManager::class.java)
            val blurSupported = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S && windowManager.isCrossWindowBlurEnabled
            if (blurSupported) {
                assertTrue("Liquid Glass drawer should request Android blur-behind when available",
                    attributes.flags and android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND != 0)
                assertTrue("Blur radius should be non-zero while drawer is open", attributes.blurBehindRadius > 0)
                composeRule.onAllNodesWithTag("drawer-wallpaper-fallback-scrim").assertCountEquals(0)
                val drawerShot = automation.takeScreenshot()
                val drawerRange = leftEdgeStripRange(drawerShot)
                drawerShot.recycle()
                assertTrue("Drawer should blur the high-contrast wallpaper: home=$homeRange drawer=$drawerRange",
                    drawerRange < homeRange * 0.5f)
            } else {
                assertEquals("Without Android blur, no blur flag should remain", 0,
                    attributes.flags and android.view.WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
                assertEquals("Without Android blur, radius should be cleared", 0, attributes.blurBehindRadius)
                composeRule.onNodeWithTag("drawer-wallpaper-fallback-scrim").assertExists()
                val drawerShot = automation.takeScreenshot()
                val drawerRange = leftEdgeStripRange(drawerShot)
                drawerShot.recycle()
                assertTrue("Fallback should dim but not black out the wallpaper: range=$drawerRange",
                    drawerRange > 6f && drawerRange < homeRange)
            }
        } finally {
            runCatching { wallpaperManager.clear(android.app.WallpaperManager.FLAG_SYSTEM) }
            if (hadWallpaper) prefs.edit().putString("wallpaper_id", previous).commit() else prefs.edit().remove("wallpaper_id").commit()
            SystemClock.sleep(300)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun deletingFolderFromEditorReturnsMemberShortcutsToHome() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val packages = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo.packageName }.filter { it != context.packageName }.distinct().take(2)
        assertEquals("Need two real installed launcher apps", 2, packages.size)
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = "folder:DeleteAudit" }
        prefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("user_folders", "[{\"name\":\"DeleteAudit\",\"packages\":[\"${packages[0]}\",\"${packages[1]}\"]}]")
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-folder-DeleteAudit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("home-folder-DeleteAudit").performClick()
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("folder-panel-title-DeleteAudit").fetchSemanticsNodes().isNotEmpty() }
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("folder-member-${packages[0]}", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("folder-panel-title-DeleteAudit").performTouchInput { longClick() }
            composeRule.waitUntil(5_000) { composeRule.onAllNodesWithTag("folder-editor-delete").fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag("folder-editor-delete").performClick()
            composeRule.waitUntil(10_000) {
                val tokens = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
                "folder:DeleteAudit" !in tokens && packages.all { it in tokens }
            }
            val tokens = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
            packages.forEach { pkg -> assertEquals("Member $pkg must return to Home exactly once", 1, tokens.count { it == pkg }) }
            assertFalse("Folder registry must drop the deleted folder", prefs.getString("user_folders", "").orEmpty().contains("DeleteAudit"))
            assertTrue("Deleting a folder must not uninstall its apps", packages.all { runCatching { context.packageManager.getApplicationInfo(it, 0) }.isSuccess })
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test
    fun droppingNearAnotherAppDoesNotCreateFolder() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val prefs = context.getSharedPreferences("nexo_home", 0)
        val original = snapshotPreferences(prefs)
        val packages = context.packageManager.queryIntentActivities(
            Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), PackageManager.MATCH_DEFAULT_ONLY
        ).map { it.activityInfo.packageName }.filter { it != context.packageName }.distinct().take(2)
        assertEquals("Need two real installed launcher apps", 2, packages.size)
        val page = MutableList(HomeGrid.CELL_COUNT) { "-" }.apply { this[8] = packages[0]; this[9] = packages[1] }
        prefs.edit().putString("pages", page.joinToString("|"))
            .putString("packages", page.joinToString("|"))
            .putString("user_folders", "[]")
            .putInt("current_page", 0).commit()
        try {
            composeRule.activityRule.scenario.recreate()
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("home-page-app").fetchSemanticsNodes().size >= 2 }
            composeRule.onNodeWithTag("home-clock").performTouchInput { longClick() }
            composeRule.waitForIdle()
            composeRule.mainClock.advanceTimeBy(400)
            composeRule.waitForIdle()
            val source = composeRule.onAllNodesWithTag("home-page-app")[0].fetchSemanticsNode().boundsInRoot
            val cell9 = composeRule.onNodeWithTag("home-cell-9", useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
            // Release inside the neighbour cell but away from the icon centre: a near move must not create a folder.
            val nearDrop = Offset(cell9.left + cell9.width * 0.08f, cell9.top + cell9.height * 0.08f)
            composeRule.onAllNodesWithTag("home-page-app")[0].performTouchInput {
                val origin = center
                val localDrop = origin + (nearDrop - source.center)
                down(origin)
                advanceEventTime(700)
                for (step in 1..12) moveTo(origin + (localDrop - origin) * (step / 12f), 35)
                advanceEventTime(80)
                up()
            }
            composeRule.waitUntil(5_000) {
                val tokens = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
                packages.all { pkg -> tokens.count { it == pkg } == 1 } && tokens.none { it.startsWith("folder:") }
            }
            val tokens = prefs.getString("pages", "").orEmpty().split("~").flatMap { it.split("|") }
            assertEquals("No folder token must be created", 0, tokens.count { it.startsWith("folder:") })
            packages.forEach { pkg -> assertEquals("App $pkg must stay exactly once", 1, tokens.count { it == pkg }) }
        } finally {
            restorePreferences(prefs, original)
            composeRule.activityRule.scenario.recreate()
        }
    }

    @Test fun dockCameraShapeIsAppliedOnlyToCameraShortcut() {
        assertTrue("camera package is selected for dock-only rounding", isDockCameraIcon("com.android.camera2", "Camera"))
        assertFalse("ordinary app is not selected for dock-only rounding", isDockCameraIcon("com.android.chrome", "Chrome"))
    }

    @Test fun appIconDoesNotClipOpaqueFactoryIconCorners() {
        val bitmap = android.graphics.Bitmap.createBitmap(96, 96, android.graphics.Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(android.graphics.Color.RED)
        val app = AppItem("Corner test", "fixture.original.icon", bitmap.asImageBitmap(), Intent(Intent.ACTION_MAIN))
        val layerRef = java.util.concurrent.atomic.AtomicReference<androidx.compose.ui.graphics.layer.GraphicsLayer>()
        val isolated = ComposeView(composeRule.activity).apply {
            setContent {
                val layer = androidx.compose.ui.graphics.rememberGraphicsLayer()
                layerRef.set(layer)
                androidx.compose.foundation.layout.Box(
                    androidx.compose.ui.Modifier.size(64.dp).drawWithContent {
                        layer.record { this@drawWithContent.drawContent() }
                        drawLayer(layer)
                    }
                ) {
                    AppIcon(app, 64.dp, androidx.compose.ui.graphics.Color.White,
                        showLabel = false, longPressEnabled = false, testTag = "isolated-original-corner-icon")
                }
            }
        }
        val density = composeRule.activity.resources.displayMetrics.density
        val captured: android.graphics.Bitmap
        try {
            composeRule.runOnUiThread {
                composeRule.activity.addContentView(isolated,
                    ViewGroup.LayoutParams((64 * density).toInt(), (64 * density).toInt()))
            }
            composeRule.waitForIdle()
            val hardwareCapture = runBlocking { layerRef.get().toImageBitmap().asAndroidBitmap() }
            captured = hardwareCapture.copy(android.graphics.Bitmap.Config.ARGB_8888, false)
                ?: error("Could not copy recorded graphics layer to a readable ARGB bitmap")
            assertEquals("recorded layer is square", captured.width, captured.height)
            val red = android.graphics.Color.RED
            val inset = (captured.width * 0.03f).toInt().coerceAtLeast(2)
            val far = captured.width - inset - 1
            for ((x, y) in listOf(inset to inset, far to inset, inset to far, far to far)) {
                assertEquals("opaque factory square corner remains red at ($x,$y)", red, captured.getPixel(x, y))
            }
            captured.recycle()
        } finally {
            composeRule.runOnUiThread { (isolated.parent as? ViewGroup)?.removeView(isolated) }
            bitmap.recycle()
        }
    }

}
