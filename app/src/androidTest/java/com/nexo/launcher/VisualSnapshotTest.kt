package com.nexo.launcher

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import android.util.Base64
import android.util.Log
import org.junit.Rule
import org.junit.Test

/** CI-only screenshots for an exact before/after comparison; this test never installs an APK. */
class VisualSnapshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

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

    @Test
    fun capturesHomeAndDrawerForVisualComparison() {
        composeRule.waitForIdle()
        val label = InstrumentationRegistry.getArguments().getString("snapshotLabel", "after")
            .replace(Regex("[^A-Za-z0-9_-]"), "")
            .ifBlank { "after" }
        val externalFiles = requireNotNull(composeRule.activity.getExternalFilesDir(null))
        val output = File(externalFiles, "nexo-visual-review")
        check(output.mkdirs() || output.isDirectory) { "Could not create screenshot output directory" }
        capture(output, "nexo-$label-home.png")
        composeRule.onNodeWithTag("open-app-drawer").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("app-drawer-surface").assertExists()
        capture(output, "nexo-$label-drawer.png")
    }

    private fun capture(directory: File, name: String) {
        val bitmap = InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot()
        try {
            FileOutputStream(File(directory, name)).use { stream ->
                check(bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, stream)) {
                    "Could not encode $name"
                }
            }
            val bytes = java.io.ByteArrayOutputStream().use { output ->
                bitmap.compress(android.graphics.Bitmap.CompressFormat.JPEG, 55, output)
                output.toByteArray()
            }
            Base64.encodeToString(bytes, Base64.NO_WRAP).chunked(1_500).forEachIndexed { index, part ->
                Log.i("NexoVisualSnapshot", "$name:$index:$part")
            }
        } finally {
            bitmap.recycle()
        }
    }
}
