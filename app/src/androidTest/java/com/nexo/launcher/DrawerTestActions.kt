package com.nexo.launcher

import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp

/** Open the drawer through the real home gesture; the removed search pill is not a UI control. */
internal fun ComposeTestRule.openAppDrawerBySwipeUp() {
    onNodeWithTag("home-surface").performTouchInput { swipeUp() }
    waitUntil(5_000) { onAllNodesWithTag("app-drawer-surface").fetchSemanticsNodes().isNotEmpty() }
}
