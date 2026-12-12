package com.framebynavin.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.framebynavin.app.MainActivity
import com.framebynavin.app.data.*
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import org.junit.Assert.assertEquals
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test

class V196ScriptPublishHandoffUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()


    private val scriptSession = ScriptEditorSession()
    private val scriptDraftStore by lazy {
        CreatorEditorDraftStore(InstrumentationRegistry.getInstrumentation().targetContext)
    }

    private fun setFixture(content: @Composable () -> Unit) {
        rule.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }
    }

    private fun task(output: CreatorDeliverable = CreatorDeliverable(
        id = "out", platform = "YouTube", format = "Long video", title = "Existing output title",
    )) = CreatorTask(
        id = "p196-3b", title = "Cinematic Analysis",
        platform = "YouTube", contentType = "Long video", dueLabel = "Today",
        workspace = CreatorContentWorkspace(
            revision = 8L,
            scriptStudio = CreatorScriptStudio(
                projectId = "p196-3b", revision = 2L,
                titles = listOf(CreatorTitleIdea(text = "Selected analysis title", selected = true)),
            ),
            deliverables = listOf(output),
        ),
    )

    @Test fun scriptSaveAndPublishCallsExistingSaveContractWithCurrentDraft() {
        val project = task()
        var requestedRevision = -1L
        var title = ""
        setFixture {
            FrameByNavinTheme {
                V19ScriptStudioAlpha4Dialog(
                    task = project,
                    studio = project.workspace.scriptStudio!!,
                    onDismiss = {},
                    session = scriptSession,
                    draftStore = scriptDraftStore,
                    saveInFlight = false,
                    onAuthorizedSave = { studioRevision, workspaceRevision, draft, _, publish ->
                        check(publish) { "Script must request the explicit Publish Studio handoff" }
                        assertEquals(2L, studioRevision)
                        requestedRevision = workspaceRevision
                        title = draft.selectedTitle()
                    },
                )
            }
        }
        rule.onNodeWithText("SAVE & OPEN PUBLISH STUDIO").performClick()
        rule.runOnIdle {
            assertEquals(8L, requestedRevision)
            assertEquals("Selected analysis title", title)
        }
    }

    @Test fun publishRequiresExplicitTargetTitleConfirmationAndKeepsDraftSaveSeparate() {
        val project = task()
        var savedWorkspace: CreatorContentWorkspace? = null
        setFixture {
            FrameByNavinTheme {
                V19PublishStudioAlpha5Dialog(
                    task = project,
                    onDismiss = {},
                    onSave = { _, _, value -> savedWorkspace = value },
                )
            }
        }
        rule.onNodeWithText("USE SCRIPT TITLE").performScrollTo().performClick()
        rule.onNodeWithText("Use script title?").assertExists()
        rule.onNodeWithText("CURRENT TITLE").assertExists()
        rule.onAllNodesWithText("Existing output title").onFirst().assertExists()
        rule.onNodeWithText("Selected analysis title").assertExists()
        rule.onNodeWithText("USE TITLE").performClick()
        rule.onNodeWithText("USE SCRIPT TITLE").assertDoesNotExist()
        rule.onNodeWithText("SAVE PUBLISH DETAILS").performClick()
        rule.runOnIdle {
            assertEquals("Selected analysis title", savedWorkspace?.deliverables?.single()?.title)
            assertEquals(0, savedWorkspace?.deliverables?.single()?.publicationHistory?.size)
        }
    }

    @Test fun invalidPublicationUpdateShowsErrorInsideDialogAndAllowsCorrection() {
        val published = CreatorDeliverable(
            id = "out", platform = "YouTube", format = "Long video",
            title = "Live title", status = CreatorDeliverableStatus.PUBLISHED,
            publishedAtMillis = 2000L,
            publicationHistory = listOf(CreatorPublicationEvent(atMillis = 2000L, titleSnapshot = "Live title")),
        )
        check(!CreatorPublishWorkflow.hasUnrecordedPublishedChanges(published))
        var saved: CreatorContentWorkspace? = null
        setFixture {
            FrameByNavinTheme {
                V19PublishStudioAlpha5Dialog(task = task(published), onDismiss = {},
                    onSave = { _, _, value -> saved = value })
            }
        }
        rule.onNodeWithText("RECORD UPDATE").performScrollTo().performClick()
        rule.onNodeWithText("Record publication update").assertExists()
        rule.onNodeWithTag("publish-action-url").performScrollTo().performTextReplacement("http://example.org")
        rule.onNodeWithText("CONFIRM").performClick()
        rule.onNodeWithTag("publish-action-error").assertIsDisplayed()
        rule.onNodeWithTag("publish-action-error").assertTextContains("Use an HTTPS publication link.")
        rule.onNodeWithText("Record publication update").assertExists()
        rule.runOnIdle { assertEquals(null, saved) }
        rule.onNodeWithTag("publish-action-url").performScrollTo().performTextReplacement("https://example.org/video")
        rule.onNodeWithTag("publish-action-error").assertDoesNotExist()
        rule.onNodeWithText("CANCEL").performClick()
        rule.onNodeWithText("SAVE PUBLISH DETAILS").assertIsEnabled().performClick()
        rule.runOnIdle {
            assertEquals(published.publicationHistory, saved?.deliverables?.single()?.publicationHistory)
        }
    }

    @Test fun releasedOutputNeverOffersScriptTitleReplacement() {
        val published = CreatorDeliverable(
            id = "out", platform = "YouTube", format = "Long video",
            title = "Live title", status = CreatorDeliverableStatus.PUBLISHED,
            publishedAtMillis = 2000L,
            publicationHistory = listOf(CreatorPublicationEvent(atMillis = 2000L)),
        )
        setFixture {
            FrameByNavinTheme {
                V19PublishStudioAlpha5Dialog(task = task(published), onDismiss = {}, onSave = { _, _, _ -> })
            }
        }
        rule.onNodeWithText("USE SCRIPT TITLE").assertDoesNotExist()
    }
}
