package com.framebynavin.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.framebynavin.app.MainActivity
import com.framebynavin.app.data.CreatorProfile
import com.framebynavin.app.data.CreatorTask
import com.framebynavin.app.data.TaskStatus
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class P6HomeContinuityUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun setFixture(content: @Composable () -> Unit) {
        rule.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }
    }
    private val profile = CreatorProfile(displayName = "Demo Creator", primaryCreatorMode = "Filmmaker",
        platforms = setOf("YouTube"), primaryGoal = "Publish consistently")
    private fun project(id: String, title: String) = CreatorTask(id = id, title = title, platform = "YouTube",
        contentType = "Long-form", dueLabel = "Today", status = TaskStatus.PLANNED)
    @Test fun swipeChangesContinuationTargetWithoutPageCounter() {
        var opened: String? = null
        setFixture {
            FrameByNavinTheme {
                PTodayScreen(creatorProfile = profile,
                    tasks = listOf(project("a", "First film"), project("b", "Second film")),
                    onAdd = {}, onStart = {}, onAdvance = {}, onViewAllReminders = {}, onFocus = {},
                    onContinueWork = { opened = it })
            }
        }
        rule.onNodeWithText("1 / 2").assertDoesNotExist()
        rule.onNodeWithTag("v215-project-entry").performScrollTo().performTouchInput { swipeLeft() }
        rule.waitForIdle()
        rule.onNodeWithTag("phase3-home-continue").performScrollTo().performClick()
        rule.runOnIdle { assertEquals("b", opened) }
    }

    @Test fun freshHomeOffersCaptureWithoutCreatingProject() {
        var captures = 0
        setFixture {
            FrameByNavinTheme {
                PTodayScreen(creatorProfile = profile, tasks = emptyList(),
                    onAdd = {}, onStart = {}, onAdvance = {}, onViewAllReminders = {}, onFocus = {},
                    onCaptureIdea = { captures++ })
            }
        }
        rule.onNodeWithTag("p6-home-secondary-start").performScrollTo().performClick()
        rule.runOnIdle { assertEquals(1, captures) }
        rule.onNodeWithTag("v215-project-entry").assertDoesNotExist()
    }
}
