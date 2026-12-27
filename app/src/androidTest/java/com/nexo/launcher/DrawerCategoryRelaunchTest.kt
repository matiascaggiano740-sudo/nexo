package com.nexo.launcher

import android.content.Intent

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Verifies the organizer's saved choice after NEXO's Activity is closed and launched again. */
class DrawerCategoryRelaunchTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    @org.junit.Before
    fun resetRecoveryState() {
        val ctx = InstrumentationRegistry.getInstrumentation().targetContext
        ctx.getSharedPreferences("nexo_recovery", android.content.Context.MODE_PRIVATE).edit().clear().commit()
        val incident = java.io.File(ctx.filesDir, "nexo_last_crash.json")
        if (incident.exists()) incident.delete()
    }

    @Test
    fun organizerCategorySurvivesClosingAndRelaunchingNexo() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val categoryPrefs = context.getSharedPreferences("nexo_drawer_assignments", 0)
        val originalCategories = categoryPrefs.all.toMap()
        val apps = loadApps(context)
        val originalManual = categoryPrefs.all
            .mapNotNull { (key, value) -> (value as? String)?.let { key to it } }.toMap()
        val target = apps.firstOrNull {
            it.pkg !in originalManual && automaticDrawerCategory(it) != "Redes Sociales"
        } ?: error("The emulator needs an app eligible for a manual-category override")
        var scenario: ActivityScenario<MainActivity>? = null
        try {
            val launchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
            }
            scenario = ActivityScenario.launch<MainActivity>(launchIntent)
            composeRule.waitForIdle()
            composeRule.openAppDrawerBySwipeUp()
            composeRule.onNodeWithTag("drawer-organize-apps").performClick()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("organizer-app-${target.pkg}").fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("organize-apps-list")
                .performScrollToNode(hasTestTag("organizer-app-${target.pkg}"))
            composeRule.onNodeWithTag("organizer-category-${target.pkg}").performClick()
            composeRule.onNodeWithTag("organizer-category-option-Redes Sociales").performClick()
            composeRule.onNodeWithTag("organizer-finish").performClick()
            composeRule.waitForIdle()
            assertEquals("Organizer change must be committed before closing NEXO", "redes_sociales",
                categoryPrefs.getString(target.pkg, null))
            composeRule.onNodeWithTag("app-drawer-list")
                .performScrollToNode(hasTestTag("drawer-category-app-Redes Sociales-${target.pkg}"))
            composeRule.onAllNodesWithTag("drawer-category-app-Redes Sociales-${target.pkg}").assertCountEquals(1)

            scenario.close()
            scenario = null
            val relaunchIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
            }
            scenario = ActivityScenario.launch<MainActivity>(relaunchIntent)
            composeRule.waitForIdle()
            composeRule.openAppDrawerBySwipeUp()
            composeRule.waitUntil(10_000) {
                composeRule.onAllNodesWithTag("drawer-category-app-Redes Sociales-${target.pkg}")
                    .fetchSemanticsNodes().isNotEmpty()
            }
            composeRule.onNodeWithTag("app-drawer-list")
                .performScrollToNode(hasTestTag("drawer-category-app-Redes Sociales-${target.pkg}"))
            composeRule.onNodeWithTag("drawer-category-Redes Sociales").assertExists()
            composeRule.onAllNodesWithTag("drawer-category-app-Redes Sociales-${target.pkg}").assertCountEquals(1)
            composeRule.onAllNodesWithTag("drawer-app-${target.pkg}").assertCountEquals(1)
            assertEquals("Manual category remains stored after closing and relaunching NEXO", "redes_sociales",
                categoryPrefs.getString(target.pkg, null))
            assertTrue("The original automatic classification is genuinely overridden",
                automaticDrawerCategory(target) != "Redes Sociales")
        } finally {
            scenario?.close()
            val editor = categoryPrefs.edit().clear()
            originalCategories.forEach { (key, value) ->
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
    }
}
