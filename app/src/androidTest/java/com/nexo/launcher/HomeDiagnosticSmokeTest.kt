package com.nexo.launcher

import android.util.Base64
import android.util.Log
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.printToLog
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

/** One-run diagnostic: compare merged/unmerged Compose semantics and preserve a startup screenshot. */
class HomeDiagnosticSmokeTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()

    @Test fun diagnosticDumpsUnmergedTreeAndState() {
        composeRule.waitForIdle()
        composeRule.onRoot(useUnmergedTree = true).printToLog("NEXO_DIAG_UNMERGED")
        composeRule.onRoot(useUnmergedTree = false).printToLog("NEXO_DIAG_MERGED")
        val unmerged = composeRule.onAllNodesWithTag("home-clock", useUnmergedTree = true).fetchSemanticsNodes().size
        val merged = composeRule.onAllNodesWithTag("home-clock", useUnmergedTree = false).fetchSemanticsNodes().size
        val home = composeRule.onAllNodesWithTag("home-surface", useUnmergedTree = true).fetchSemanticsNodes().size
        val loading = composeRule.onAllNodesWithTag("home-loading", useUnmergedTree = true).fetchSemanticsNodes().size
        val placeholder = composeRule.onAllNodesWithTag("home-placeholder", useUnmergedTree = true).fetchSemanticsNodes().size
        val recovery = composeRule.onAllNodesWithTag("crash-recovery-screen", useUnmergedTree = true).fetchSemanticsNodes().size
        val drawer = composeRule.onAllNodesWithTag("open-app-drawer", useUnmergedTree = true).fetchSemanticsNodes().size
        Log.d("NEXO_DIAG", "home-clock unmerged=$unmerged merged=$merged")
        Log.d("NEXO_DIAG", "home-surface unmerged=$home")
        Log.d("NEXO_DIAG", "open-app-drawer unmerged=$drawer")
        Log.d("NEXO_DIAG", "home-loading=$loading home-placeholder=$placeholder recovery=$recovery")
        val prefs = InstrumentationRegistry.getInstrumentation().targetContext.getSharedPreferences("nexo_recovery", 0)
        Log.d("NEXO_DIAG", "startupFailures=${prefs.getInt("startup_failures", -1)} startupInProgress=${prefs.getBoolean("startup_in_progress", false)} incident=${CrashRecovery.readIncident(InstrumentationRegistry.getInstrumentation().targetContext) != null}")
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, output)
                output.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NEXO_DIAG_SCREEN", "$index:$part")
            }
        } finally { bitmap.recycle() }
    }
}
