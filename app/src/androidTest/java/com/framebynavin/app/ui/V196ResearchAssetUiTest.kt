package com.framebynavin.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import com.framebynavin.app.MainActivity
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class V196ResearchAssetUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun project(url: String, location: String) = CreatorTask(
        id = "project-link-ui", title = "Research project",
        platform = "YouTube", contentType = "Analysis", dueLabel = "Today",
        workspace = CreatorContentWorkspace(
            revision = 2L,
            references = listOf(CreatorProjectReference(id = "ref", label = "Film interview", url = url)),
            assets = listOf(CreatorProjectAsset(id = "asset", label = "Saved footage", location = location)),
        ),
    )

    private fun render(task: CreatorTask) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val planSession = PlanEditorSession.open(context, task, CreatorDataGate.generation(context))
        rule.activityRule.scenario.onActivity { activity ->
            activity.setContent {
                FrameByNavinTheme {
                    V19ContentWorkspaceAlpha3Dialog(
                        task = task, session = planSession, onDismiss = {},
                        onSave = { _, _, _ -> }, onSaveAndScript = { _, _, _ -> },
                    )
                }
            }
        }
    }

    private fun openSourceDetails() {
        rule.onNodeWithTag("d31-source-ref").performScrollTo().performClick()
        rule.onNodeWithText("Connected work").assertExists()
    }

    @Test fun validSourceGetsOpenActionButLocalPathDoesNot() {
        render(project("https://example.org/interview", "/sdcard/missing.mp4"))
        rule.onNode(hasText("Sources") and hasClickAction()).performClick()
        openSourceDetails()
        rule.onNode(hasText("Open original link") and hasClickAction()).assertExists()
        rule.onNodeWithText("Close").performClick()
        rule.onNode(hasText("Assets") and hasClickAction()).performClick()
        rule.onNodeWithText("Saved footage").assertExists()
        rule.onNodeWithText("OPEN").assertDoesNotExist()
    }

    @Test fun unsafeSourceHiddenButPersistedDocumentCanOpen() {
        render(project("javascript:alert(1)", "content://com.android.providers.media.documents/document/video%3A3"))
        rule.onNode(hasText("Sources") and hasClickAction()).performClick()
        openSourceDetails()
        rule.onNodeWithText("This link cannot be opened. Correct it to use it.").assertExists()
        rule.onNodeWithText("Open original link").assertDoesNotExist()
        rule.onNodeWithText("Close").performClick()
        rule.onNode(hasText("Assets") and hasClickAction()).performClick()
        rule.onNodeWithText("Saved footage").assertExists()
        rule.onNode(hasText("OPEN") and hasClickAction()).assertExists()
    }
}
