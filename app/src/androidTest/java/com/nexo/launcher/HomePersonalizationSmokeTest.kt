package com.nexo.launcher

import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToString
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
class HomePersonalizationSmokeTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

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
            android.os.SystemClock.sleep(150)
            composeRule.activityRule.scenario.recreate()
            composeRule.waitForIdle()
            val ctx = instrumentation.targetContext
            ctx.getSharedPreferences("nexo_recovery", android.content.Context.MODE_PRIVATE).edit().clear().commit()
            val incident = java.io.File(ctx.filesDir, "nexo_last_crash.json")
            if (incident.exists()) incident.delete()
        }.onFailure { android.util.Log.w("NexoTestEvidence", "TRANSIENT_STATE_RESET", it) }
    }

    @Test fun startupShowsLiveHomeRatherThanRecoveryOrBlankSurface() {
        composeRule.waitForIdle()
        val tree = composeRule.onRoot(useUnmergedTree = true).printToString()
        Log.i("NexoPersonalizationSmoke", tree.take(12_000))
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onNodeWithTag("home-clock").assertExists()
        composeRule.onNodeWithTag("open-app-drawer").assertExists()
    }
}
