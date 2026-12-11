package com.nexo.launcher

import android.util.Log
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

    @Test fun startupShowsLiveHomeRatherThanRecoveryOrBlankSurface() {
        composeRule.waitForIdle()
        val tree = composeRule.onRoot(useUnmergedTree = true).printToString()
        Log.i("NexoPersonalizationSmoke", tree.take(12_000))
        composeRule.onNodeWithTag("home-surface").assertExists()
        composeRule.onNodeWithTag("home-clock").assertExists()
        composeRule.onNodeWithTag("open-app-drawer").assertExists()
    }
}
