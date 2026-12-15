package com.framebynavin.app.ui

import android.content.Intent
import android.graphics.Bitmap
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import java.io.File
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import java.util.UUID

/** One continuous native downstream journey, using a synthetic prepared output.
 * Publication is a local creator-confirmed record; no platform upload occurs. */
class CreatorReleaseJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(15_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }
    private fun click(node: SemanticsMatcher, scroll: Boolean = true) {
        await(node)
        val target = compose.onNode(node)
        if (scroll) target.performScrollTo()
        target.assertIsEnabled().performClick()
    }
    private fun stored(id: String) = runBlocking { TaskStore(context).load().single { it.id == id } }
    private fun nextRevision(id: String, revision: Long): CreatorTask {
        compose.waitUntil(15_000L) { stored(id).workspace.revision > revision }
        return stored(id).also { assertEquals(revision + 1L, it.workspace.revision) }
    }

    @Test fun preparedOutputTravelsFromCutToRecordedPublicationAndLearningWithoutCrossProjectWrites() {
        HardeningTestEnvironment.requireCiEmulator()
        val output = CreatorPublishWorkflow.ensureGate(CreatorDeliverable(
            id = "out", platform = "YouTube", format = "Long video", title = "QA creative output",
            status = CreatorDeliverableStatus.READY,
        )).let { it.copy(publishGate = it.publishGate.map { gate -> gate.copy(status = CreatorPublishGateStatus.DONE) }) }
        check(CreatorPublishWorkflow.isReadyToPublish(output))
        val project = CreatorTask(id = "qa-release-" + UUID.randomUUID(), title = "QA release journey",
            platform = "YouTube", contentType = "Long video", dueLabel = "Later",
            status = TaskStatus.WORKING,
            workspace = CreatorContentWorkspace(revision = 3L, promise = "Preserve this creative promise",
                references = listOf(CreatorProjectReference(id = "source", label = "QA source", url = "https://example.org/source")),
                deliverables = listOf(output)))
        val other = CreatorTask(id = "qa-unrelated-" + UUID.randomUUID(), title = "Unrelated project",
            platform = "YouTube", contentType = "Long video", dueLabel = "Later",
            workspace = CreatorContentWorkspace(revision = 8L, promise = "Independent work"))
        runBlocking { TaskStore(context).save(listOf(project, other)) }
        val before = stored(project.id)
        val untouched = stored(other.id)
        val label = "QA final cut"
        val reflection = "QA result for the next creative decision"
        val link = "https://example.org/watch/qa"
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, project.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use { scenario ->
            await(hasText("WORKING STUDIO"))
            click(hasTestTag("cw4-output-craft-entry"))
            await(hasTestTag("cw4-new-cut-label"))
            compose.waitForIdle()
            StudioAuditCapture.save("output-craft", compose)
            val labelField = compose.onNodeWithTag("cw4-new-cut-label").performScrollTo()
            val compactLargeText = context.resources.configuration.fontScale >= 1.25f
            if (compactLargeText) {
                labelField.assertIsDisplayed().performTouchInput { click() }
                // Text replacement alone does not prove an IME was open.
                compose.waitUntil(8_000L) {
                    var open = false
                    scenario.onActivity { activity ->
                        open = ViewCompat.getRootWindowInsets(activity.window.decorView)
                            ?.isVisible(WindowInsetsCompat.Type.ime()) == true
                    }
                    open
                }
            }
            labelField.performTextReplacement(label)
            val saveCut = compose.onNodeWithTag("cw4-save-cut").assertIsDisplayed().assertIsEnabled()
            if (compactLargeText) {
                labelField.assertTextContains(label)
                compose.waitForIdle()
                android.os.SystemClock.sleep(500) // capture the painted frame, not an IME transition
                compose.waitForIdle()
                scenario.onActivity { activity ->
                    check(ViewCompat.getRootWindowInsets(activity.window.decorView)
                        ?.isVisible(WindowInsetsCompat.Type.ime()) == true) { "IME hidden before native capture" }
                }
                labelField.assertIsDisplayed().assertTextContains(label)
                saveCut.assertIsDisplayed().assertIsEnabled()
                val instrumentation = InstrumentationRegistry.getInstrumentation()
                val folder = checkNotNull(context.getExternalFilesDir("studio-audit"))
                val screenshot = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
                File(folder, "output-footer-ime.png").outputStream().use {
                    check(screenshot.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
                saveCut.performTouchInput { click() }
            } else {
                saveCut.performClick()
            }
            val cut = nextRevision(project.id, before.workspace.revision)
            assertEquals(label, cut.workspace.editVersions.single().label)
            assertEquals(before.workspace, cut.workspace.copy(revision = before.workspace.revision,
                editVersions = before.workspace.editVersions))
            await(hasText(label))
            compose.onNodeWithText(label).performScrollTo().assertIsDisplayed()
            compose.waitForIdle()
            StudioAuditCapture.save("output-saved-cut", compose)
            val back = hasContentDescription("Back to project") and hasClickAction()
            // The header is inside Output's scroll body, above the saved cut.
            await(back and isEnabled())
            compose.onNode(back).performScrollTo().assertIsDisplayed().assertIsEnabled()
                .performTouchInput { click() }
            val discard = hasText("DISCARD & CLOSE") and hasClickAction() and hasAnyAncestor(isDialog())
            val hub = hasText("WORKING STUDIO")
            // A clean save can close directly. If pending editor state
            // triggers the guard, dismiss its draft without altering the cut.
            await(discard or hub)
            if (compose.onAllNodes(discard).fetchSemanticsNodes().isNotEmpty()) {
                compose.onNode(discard).assertIsDisplayed().assertIsEnabled().performClick()
            }
            await(hub)
            compose.onNode(hub).assertIsDisplayed()
            assertEquals(cut, stored(project.id))

            click(hasText("Publish") and hasClickAction())
            await(hasTestTag("publish-save-details"))
            compose.waitForIdle()
            StudioAuditCapture.save("publish-studio", compose)
            click(hasText("CONFIRM PUBLICATION") and hasClickAction())
            await(hasTestTag("publish-action-url"))
            val cancel = hasText("CANCEL") and hasClickAction() and hasAnyAncestor(isDialog())
            compose.onNode(cancel).assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
            compose.onNodeWithTag("publish-action-url").assertDoesNotExist()
            assertEquals("Cancelling publication cannot mutate the saved project", cut, stored(project.id))
            click(hasText("CONFIRM PUBLICATION") and hasClickAction())
            await(hasTestTag("publish-action-url"))
            compose.waitForIdle()
            StudioAuditCapture.save("publish-confirmation", compose)
            compose.onNodeWithTag("publish-action-url").performScrollTo().performTextReplacement(link)
            click(hasText("CONFIRM") and hasClickAction(), scroll = false)
            assertEquals("Publication confirmation remains a draft until Save", cut.workspace, stored(project.id).workspace)
            click(hasTestTag("publish-save-details"), scroll = false)
            val live = nextRevision(project.id, cut.workspace.revision)
            await(hasText("WORKING STUDIO"))
            val published = live.workspace.deliverables.single()
            assertEquals(CreatorDeliverableStatus.PUBLISHED, published.status)
            assertEquals(link, published.publishedUrl)
            assertEquals(CreatorPublicationEventKind.PUBLISHED, published.publicationHistory.single().kind)
            assertTrue(published.publishedAtMillis > 0L)
            assertEquals(published.publishedAtMillis, live.publishedAtMillis)
            assertEquals(cut.workspace, live.workspace.copy(revision = cut.workspace.revision,
                deliverables = cut.workspace.deliverables))

            click(hasTestTag("ux051d-open-output-learning"))
            await(hasTestTag("ux051d-output-learning"))
            compose.waitForIdle()
            StudioAuditCapture.save("output-learning", compose)
            val list = compose.onNodeWithTag("ux051d-output-learning")
            list.performScrollToNode(hasTestTag("ux051d-field-what-happened"))
            compose.onNodeWithTag("ux051d-field-what-happened").performTextReplacement(reflection)
            compose.waitUntil(15_000L) {
                CreatorOutputLearningDraftStore(context).load(project.id, "out", live.workspace.revision)
                    ?.observedOutcome == reflection
            }
            click(hasTestTag("ux051d-save-learning"), scroll = false)
            val learned = nextRevision(project.id, live.workspace.revision)
            assertEquals(reflection, learned.workspace.outputLearnings.single().observedOutcome)
            assertEquals(live.workspace, learned.workspace.copy(revision = live.workspace.revision,
                outputLearnings = live.workspace.outputLearnings))
            assertEquals(before.workflowStageIndex, learned.workflowStageIndex)
            assertEquals(live.publishedAtMillis, learned.publishedAtMillis)
            assertEquals(untouched, stored(other.id))
            scenario.recreate()
            await(hasTestTag("ux051d-output-learning"))
            compose.onNodeWithTag("ux051d-output-learning").performScrollToNode(hasText(reflection))
            compose.onNodeWithText(reflection).assertExists()
            compose.waitForIdle()
            StudioAuditCapture.save("learning-saved-record", compose)
            assertEquals(learned.workspace, stored(project.id).workspace)
        }
    }
}
