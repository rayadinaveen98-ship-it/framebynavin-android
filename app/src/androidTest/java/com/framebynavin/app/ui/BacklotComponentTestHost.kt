package com.framebynavin.app.ui

import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.framebynavin.app.data.HardeningTestEnvironment

/**
 * Signed instrumentation runs inside the verified Lab app process. Mount the
 * existing test composable on a non-exported app activity whose default screen
 * only lists local recovery copies. No production entry point or permission
 * is added; no recovery action is invoked by the host.
 */
internal fun createBacklotComponentRule() = createAndroidComposeRule<RecoveryCopiesActivity>()

internal fun AndroidComposeTestRule<ActivityScenarioRule<RecoveryCopiesActivity>, RecoveryCopiesActivity>
    .mountBacklotComponent(content: @Composable () -> Unit) {
    HardeningTestEnvironment.requireCiEmulator()
    val host = activity
    runOnUiThread { host.setContent(content = content) }
    waitForIdle()
}
