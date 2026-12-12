package com.nexo.launcher

import android.util.Base64
import android.util.Log
import android.os.ParcelFileDescriptor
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

    private fun countTag(tag: String, unmerged: Boolean): Int =
        composeRule.onAllNodesWithTag(tag, useUnmergedTree = unmerged).fetchSemanticsNodes().size

    @Test fun diagnosticDumpsUnmergedTreeAndState() {
        composeRule.waitForIdle()
        val homeContentAppeared = try {
            composeRule.waitUntil(5_000) {
                countTag("home-cell-grid", true) > 0 || countTag("crash-recovery-screen", true) > 0
            }
            true
        } catch (error: Throwable) {
            Log.e("NEXO_DIAG", "REQUIRED_CONTENT_WAIT_FAILED: ${error.javaClass.name}: ${error.message}", error)
            false
        }
        composeRule.waitForIdle()
        composeRule.onRoot(useUnmergedTree = true).printToLog("NEXO_DIAG_UNMERGED")
        composeRule.onRoot(useUnmergedTree = false).printToLog("NEXO_DIAG_MERGED")

        val tags = listOf("home-surface", "home-cell-grid", "home-clock", "open-app-drawer", "crash-recovery-screen")
        tags.forEach { tag ->
            val merged = countTag(tag, false)
            val unmerged = countTag(tag, true)
            Log.i("NEXO_DIAG", "tag=$tag merged=$merged unmerged=$unmerged")
        }

        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val recoveryPrefs = context.getSharedPreferences("nexo_recovery", 0)
        val incidentFile = java.io.File(context.filesDir, "nexo_last_crash.json")
        Log.i("NEXO_DIAG", """RECOVERY:
startupFailures=${recoveryPrefs.getInt("startup_failures", -1)}
startupInProgress=${recoveryPrefs.getBoolean("startup_in_progress", false)}
processActive=${recoveryPrefs.getBoolean("process_active", false)}
incidentExists=${incidentFile.exists()}
incidentBytes=${incidentFile.length()}
incidentReadable=${CrashRecovery.readIncident(context) != null}""")

        instrumentation.runOnMainSync {
            val activity = composeRule.activity
            val decor = activity.window.decorView
            Log.i(
                "NEXO_VIEW_TREE",
                """DECOR:
class=${decor.javaClass.name}
attached=${decor.isAttachedToWindow}
shown=${decor.isShown}
visibility=${decor.visibility}
alpha=${decor.alpha}
width=${decor.width}
height=${decor.height}
children=${(decor as? android.view.ViewGroup)?.childCount}"""
            )

            fun dumpView(view: android.view.View, depth: Int) {
                Log.i(
                    "NEXO_VIEW_TREE",
                    "${" ".repeat(depth)}${view.javaClass.name} " +
                        "attached=${view.isAttachedToWindow} " +
                        "shown=${view.isShown} " +
                        "visibility=${view.visibility} " +
                        "alpha=${view.alpha} " +
                        "size=${view.width}x${view.height} " +
                        "measured=${view.measuredWidth}x${view.measuredHeight}"
                )
                if (view is android.view.ViewGroup) {
                    for (i in 0 until view.childCount) {
                        dumpView(view.getChildAt(i), depth + 1)
                    }
                }
            }
            dumpView(decor, 0)
        }

        instrumentation.uiAutomation.windows?.forEachIndexed { index, window ->
            val bounds = android.graphics.Rect()
            window.getBoundsInScreen(bounds)
            Log.i(
                "NEXO_DIAG_WINDOW",
                "WINDOW[$index] type=${window.type} title=${window.title} " +
                    "bounds=$bounds active=${window.isActive} " +
                    "focused=${window.isFocused}"
            )
        }

        val activeWindow = instrumentation.uiAutomation.rootInActiveWindow
        Log.i("NEXO_DIAG_WINDOW", "package=${activeWindow?.packageName}, class=${activeWindow?.className}, text=${activeWindow?.text}")
        val descriptor = instrumentation.uiAutomation.executeShellCommand("dumpsys activity activities")
        val activityDump = ParcelFileDescriptor.AutoCloseInputStream(descriptor).bufferedReader().use { it.readText() }
        val resumedLines = activityDump.lineSequence()
            .filter { it.contains("mResumedActivity") || it.contains("topResumedActivity") }
            .take(5).joinToString("\n")
        Log.i("NEXO_DIAG_WINDOW", "RESUMED_ACTIVITY=$resumedLines")

        val bitmap = instrumentation.uiAutomation.takeScreenshot()
        try {
            val bytes = java.io.ByteArrayOutputStream().use { output ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, output)
                output.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NEXO_DIAG_SCREEN", "$index:$part")
            }
        } finally { bitmap.recycle() }

        org.junit.Assert.assertTrue(
            "Home must render home-cell-grid or crash-recovery-screen within 5000 ms; see NEXO_TRACE and NEXO_DIAG logs.",
            homeContentAppeared
        )
    }
}
