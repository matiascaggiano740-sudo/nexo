package com.nexo.launcher

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import java.io.FileOutputStream
import org.junit.Rule
import org.junit.Test

/** CI-only screenshots for an exact before/after comparison; this test never installs an APK. */
class VisualSnapshotTest {
    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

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
        } finally {
            bitmap.recycle()
        }
    }
}
