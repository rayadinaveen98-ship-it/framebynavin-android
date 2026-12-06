package com.framebynavin.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.graphics.asAndroidBitmap
import android.graphics.Bitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import com.framebynavin.app.MainActivity
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.framebynavin.app.data.ScriptEditorSession
import com.framebynavin.app.data.CreatorEditorDraftStore
import com.framebynavin.app.data.CreatorContentWorkspace
import com.framebynavin.app.data.CreatorScriptBeat
import com.framebynavin.app.data.CreatorScriptStudio
import com.framebynavin.app.data.CreatorDeliverable
import com.framebynavin.app.data.CreatorDeliverableStatus
import com.framebynavin.app.data.CreatorTask
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import java.util.UUID
import java.io.StringWriter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class V211HeldDraftReviewUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<MainActivity>()


    private val scriptSession = ScriptEditorSession()
    private val scriptDraftStore by lazy {
        CreatorEditorDraftStore(InstrumentationRegistry.getInstrumentation().targetContext)
    }

    private fun setFixture(content: @Composable () -> Unit) {
        composeRule.activityRule.scenario.onActivity { activity -> activity.setContent(content = content) }
    }

    /** Real Android 11 emulator pixels from synthetic test fixtures only. */
    private fun captureVisualEvidence(fileName: String, dialog: Boolean = false) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = File(context.filesDir, "c3-visual")
        check(folder.isDirectory || folder.mkdirs()) { "Could not create screenshot evidence folder" }
        val bitmap = if (dialog) {
            composeRule.onNode(isDialog()).captureToImage().asAndroidBitmap()
        } else {
            composeRule.onRoot().captureToImage().asAndroidBitmap()
        }
        val file = File(folder, fileName)
        file.outputStream().use { output ->
            check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, output)) {
                "Could not encode screenshot evidence"
            }
        }
        check(file.isFile && file.length() > 0L) { "Screenshot evidence not written" }
    }

    @Test fun historicalDraftShowsCopyAndExportWithoutApply() {
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = "held:project:test:01",
            editor = "project",
            savedAtMillis = 1_792_904_400_000L,
            restoreGeneration = 0L,
            baseWorkspaceRevision = 1L,
            fields = listOf(
                CreatorEditorDraftStore.HeldDraftField("Learnings", "తెలుగు 🎬 visual grammar"),
            ),
        )
        setFixture {
            V211HeldDraftReviewDialog(drafts = listOf(preview), onDismiss = {}, projectId = "test")
        }
        composeRule.onNodeWithText("Earlier drafts").assertIsDisplayed()
        composeRule.onNodeWithText("COPY LEARNINGS").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SAVE TEXT").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("SAVE DRAFT TEXT").assertIsDisplayed()
        composeRule.onNodeWithText("APPLY DRAFT").assertDoesNotExist()
        composeRule.onNodeWithText("DONE").assertIsDisplayed()
        composeRule.onNodeWithText("SAVE ORIGINAL JSON").performScrollTo().assertIsDisplayed()
        captureVisualEvidence("c3-earlier-drafts-review.png", dialog = true)
    }

    @Test fun unreadableHeldRecordExplainsThatContentWasPreserved() {
        setFixture { V211HeldDraftReviewDialog(drafts = emptyList(), onDismiss = {}) }
        composeRule.onNodeWithText(
            "An older draft exists, but could not be read safely. It has not been deleted.",
        ).assertIsDisplayed()
        composeRule.onNodeWithText("DONE").assertIsDisplayed()
        composeRule.onNodeWithText("SAVE DRAFT TEXT").assertDoesNotExist()
    }
    @Test fun planFieldsRequireExplicitTapAndNeverOfferUnsupportedScriptRecovery() {
        val source = "held:project:test:plan-old"
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = source,
            editor = "project",
            savedAtMillis = 42_000L,
            restoreGeneration = 0L,
            baseWorkspaceRevision = 1L,
            fields = listOf(
                CreatorEditorDraftStore.HeldDraftField("Audience", "Earlier audience"),
                CreatorEditorDraftStore.HeldDraftField("Script", "Stale script"),
            ),
        )
        var selected: Triple<String, String, String>? = null
        setFixture {
            V211HeldDraftReviewDialog(
                drafts = listOf(preview),
                onDismiss = {},
                allowPlanFieldStaging = true,
                onStagePlanField = { id, label, value -> selected = Triple(id, label, value) },
            )
        }
        composeRule.onNodeWithText("USE IN PLAN").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            check(selected == Triple(source, "Audience", "Earlier audience"))
        }
        composeRule.onNodeWithText("APPLY DRAFT").assertDoesNotExist()
    }
    @Test fun scriptRecoveryOffersNotesOnlyWithoutAutoApplyingOldBeats() {
        val source = "held:script:test:notes"
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = source,
            editor = "script",
            savedAtMillis = 42_000L,
            restoreGeneration = 0L,
            baseWorkspaceRevision = 2L,
            fields = listOf(
                CreatorEditorDraftStore.HeldDraftField("Creator notes", "తెలుగు notes"),
                CreatorEditorDraftStore.HeldDraftField("Beat 1 · Narration", "Old scene"),
            ),
        )
        var selected: Triple<String, String, String>? = null
        setFixture {
            V211HeldDraftReviewDialog(
                drafts = listOf(preview),
                onDismiss = {},
                allowScriptNotesStaging = true,
                onStageScriptNotes = { sourceId, label, text ->
                    selected = Triple(sourceId, label, text)
                },
            )
        }
        composeRule.onNodeWithText("USE IN SCRIPT").assertIsDisplayed().performClick()
        composeRule.runOnIdle {
            check(selected == Triple(source, "Creator notes", "తెలుగు notes"))
        }
        composeRule.onNodeWithText("USE IN PLAN").assertDoesNotExist()
        composeRule.onNodeWithText("APPLY DRAFT").assertDoesNotExist()
    }

    @Test fun confirmedEarlierNotesReachUnsavedScriptWithoutReplacingBeats() {
        val projectId = "script-notes-" + UUID.randomUUID().toString()
        val existingBeat = CreatorScriptBeat(label = "Current beat", narration = "Keep current narration")
        val studio = CreatorScriptStudio(
            projectId = projectId,
            revision = 4L,
            creatorNotes = "Current notes",
            beats = listOf(existingBeat),
        )
        val project = CreatorTask(
            id = projectId, title = "Script Recovery",
            platform = "YouTube", contentType = "Long video", dueLabel = "Today",
            workspace = CreatorContentWorkspace(revision = 9L, scriptStudio = studio),
        )
        val staged = mutableStateOf<V211ScriptNotesRecovery?>(
            V211ScriptNotesRecovery(
                nonce = 1L, projectId = projectId, workspaceRevision = 9L,
                studioRevision = 4L, text = "తెలుగు 🎬 previous Creator notes",
            ),
        )
        var saved: CreatorScriptStudio? = null
        var consumed = false
        setFixture {
            FrameByNavinTheme {
                V19ScriptStudioAlpha4Dialog(
                    task = project,
                    studio = studio,
                    onDismiss = {},
                    session = scriptSession,
                    draftStore = scriptDraftStore,
                    saveInFlight = false,
                    onAuthorizedSave = { _, _, draft, _, publish ->
                        check(publish)
                        saved = draft
                    },
                    pendingNotesRecovery = staged.value,
                    onNotesRecoveryHandled = { nonce ->
                        consumed = nonce == 1L
                        staged.value = null
                    },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Write").performScrollTo().performClick()
        composeRule.onNodeWithText("Openings, titles & project notes").performScrollTo().performClick()
        composeRule.onNodeWithText("తెలుగు 🎬 previous Creator notes").performScrollTo().assertIsDisplayed()
        captureVisualEvidence("c3-script-recovered-notes.png")
        composeRule.onNodeWithText("SAVE & OPEN PUBLISH STUDIO").performClick()
        composeRule.runOnIdle {
            check(consumed)
            check(saved?.creatorNotes == "తెలుగు 🎬 previous Creator notes")
            check(saved?.beats == listOf(existingBeat))
            check(saved?.revision == 4L)
            check(staged.value == null)
        }
    }

    @Test fun staleScriptRecoveryEventDoesNotReplaceCurrentNotes() {
        val projectId = "script-stale-" + UUID.randomUUID().toString()
        val studio = CreatorScriptStudio(projectId = projectId, revision = 8L, creatorNotes = "Newer saved notes")
        val project = CreatorTask(
            id = projectId, title = "Current Script",
            platform = "YouTube", contentType = "Long video", dueLabel = "Today",
            workspace = CreatorContentWorkspace(revision = 10L, scriptStudio = studio),
        )
        var consumed = false
        var saved: CreatorScriptStudio? = null
        setFixture {
            FrameByNavinTheme {
                V19ScriptStudioAlpha4Dialog(
                    task = project,
                    studio = studio,
                    onDismiss = {},
                    session = scriptSession,
                    draftStore = scriptDraftStore,
                    saveInFlight = false,
                    onAuthorizedSave = { _, _, draft, _, publish ->
                        check(publish)
                        saved = draft
                    },
                    pendingNotesRecovery = V211ScriptNotesRecovery(
                        nonce = 7L, projectId = projectId,
                        workspaceRevision = 9L, studioRevision = 8L,
                        text = "Earlier notes must not replace current notes",
                    ),
                    onNotesRecoveryHandled = { consumed = it == 7L },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("SAVE & OPEN PUBLISH STUDIO").performClick()
        composeRule.runOnIdle {
            check(consumed)
            check(saved?.creatorNotes == "Newer saved notes")
        }
    }

    @Test fun losslessExportMustPrecedeAnyDisposalAction() {
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = "held:script:test:legacy",
            editor = "script", savedAtMillis = 10L,
            restoreGeneration = 0L, baseWorkspaceRevision = 1L,
            fields = listOf(CreatorEditorDraftStore.HeldDraftField(
                "Creator notes", "Some earlier notes",
            )),
        )
        setFixture {
            V211HeldDraftReviewDialog(
                drafts = listOf(preview), onDismiss = {},
                projectId = "test",
            )
        }
        composeRule.onNodeWithText("SAVE ORIGINAL JSON").assertIsDisplayed()
        composeRule.onNodeWithText("SAVE DRAFT TEXT").assertIsDisplayed()
        composeRule.onNodeWithText("DISCARD EARLIER DRAFT").assertDoesNotExist()
    }

    @Test fun historicalPublishDescriptionSelectionUsesStableOutputIdNotListPosition() {
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = "held:publish:project:before-restore",
            editor = "publish", savedAtMillis = 0L, restoreGeneration = 0L,
            baseWorkspaceRevision = 3L,
            fields = listOf(
                CreatorEditorDraftStore.HeldDraftField(
                    label = "Output 1 · Description", value = "Earlier long-video caption",
                    deliverableId = "long-id", deliverablePlatform = "YouTube",
                    deliverableFormat = "Long video",
                ),
                CreatorEditorDraftStore.HeldDraftField(
                    label = "Output 2 · Description", value = "Earlier short caption",
                    deliverableId = "short-id", deliverablePlatform = "YouTube",
                    deliverableFormat = "Short",
                ),
            ),
        )
        var chosen = ""
        setFixture {
            V211HeldDraftReviewDialog(
                drafts = listOf(preview), onDismiss = {},
                eligiblePublishOutputIds = setOf("short-id"),
                onStagePublishDescription = { source, id, platform, format, text ->
                    chosen = "$source|$id|$platform|$format|$text"
                },
            )
        }
        // The eligible output can be below the viewport in the lazy dialog.
        composeRule.onNodeWithText("USE IN PUBLISH").performScrollTo().performClick()
        composeRule.runOnIdle {
            check(chosen == "held:publish:project:before-restore|short-id|YouTube|Short|Earlier short caption")
        }
        composeRule.onNodeWithText("USE IN SCRIPT").assertDoesNotExist()
        composeRule.onNodeWithText("USE IN PLAN").assertDoesNotExist()
    }

    @Test fun stagedPublishDescriptionKeepsOtherOutputsAndCanonicalPublicationFields() {
        val projectId = "publish-recovery-" + UUID.randomUUID().toString()
        val long = CreatorDeliverable(
            id = "video-id", platform = "YouTube", format = "Long video",
            description = "Current video text",
        )
        val short = CreatorDeliverable(
            id = "short-id", platform = "YouTube", format = "Short",
            description = "Current short text", tags = "unchanged",
        )
        val task = CreatorTask(
            id = projectId, title = "Creator project",
            platform = "YouTube", contentType = "Long video", dueLabel = "Today",
            workspace = CreatorContentWorkspace(
                revision = 11L, deliverables = listOf(short, long),
            ),
        )
        val staged = mutableStateOf<V211PublishDescriptionRecovery?>(
            V211PublishDescriptionRecovery(
                nonce = 23L, projectId = projectId, workspaceRevision = 11L,
                deliverableId = "short-id", platform = "YouTube", format = "Short",
                text = "తెలుగు 🎬 earlier caption",
            ),
        )
        var consumed = false
        var saved: CreatorContentWorkspace? = null
        setFixture {
            FrameByNavinTheme {
                V19PublishStudioAlpha5Dialog(
                    task = task, onDismiss = {},
                    onSave = { _, _, workspace -> saved = workspace },
                    pendingDescriptionRecovery = staged.value,
                    onDescriptionRecoveryHandled = { nonce ->
                        consumed = nonce == 23L
                        staged.value = null
                    },
                )
            }
        }
        composeRule.waitForIdle()
        composeRule.onNodeWithText("తెలుగు 🎬 earlier caption").performScrollTo()
        captureVisualEvidence("c3-publish-description.png")
        composeRule.onNodeWithText("SAVE PUBLISH DETAILS").performClick()
        composeRule.runOnIdle {
            check(consumed)
            check(saved?.deliverables?.single { it.id == "short-id" }?.description ==
                "తెలుగు 🎬 earlier caption")
            check(saved?.deliverables?.single { it.id == "video-id" }?.description ==
                "Current video text")
            check(saved?.deliverables?.single { it.id == "short-id" }?.status ==
                CreatorDeliverableStatus.PLANNED)
            check(saved?.deliverables?.single { it.id == "short-id" }?.tags == "unchanged")
            check(saved?.deliverables?.all { it.publicationHistory.isEmpty() } == true)
            check(staged.value == null)
        }
    }

    @Test fun publishRecoveryRejectsReadyPublishedDeletedDuplicateAndChangedOutputs() {
        val planned = CreatorDeliverable(
            id = "same-id", platform = "YouTube", format = "Short",
            status = CreatorDeliverableStatus.PLANNED,
        )
        check(V211CanStageHistoricalPublishDescription(listOf(planned), "same-id", "YouTube", "Short"))
        check(!V211CanStageHistoricalPublishDescription(emptyList(), "same-id", "YouTube", "Short"))
        check(!V211CanStageHistoricalPublishDescription(
            listOf(planned, planned), "same-id", "YouTube", "Short",
        ))
        check(!V211CanStageHistoricalPublishDescription(
            listOf(planned), "same-id", "Instagram", "Short",
        ))
        check(!V211CanStageHistoricalPublishDescription(
            listOf(planned), "same-id", "YouTube", "Long video",
        ))
        check(!V211CanStageHistoricalPublishDescription(
            listOf(planned.copy(status = CreatorDeliverableStatus.READY)),
            "same-id", "YouTube", "Short",
        ))
        check(!V211CanStageHistoricalPublishDescription(
            listOf(planned.copy(status = CreatorDeliverableStatus.PUBLISHED)),
            "same-id", "YouTube", "Short",
        ))
    }

    @Test fun completeDraftTextExportPreservesAllLongUnicodeFieldsWithoutRestoringState() {
        val longNarration = "తెలుగు కథ 🎬\n".repeat(75_000)
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = "held:script:private:old",
            editor = "script",
            savedAtMillis = 0L,
            restoreGeneration = null,
            baseWorkspaceRevision = 5L,
            fields = listOf(
                CreatorEditorDraftStore.HeldDraftField("Creator notes", "Keep this idea"),
                CreatorEditorDraftStore.HeldDraftField("Beat 1 · Narration", longNarration),
            ),
        )
        val writer = StringWriter()
        V211HeldDraftTextExport.write(preview, writer)
        val exported = writer.toString()
        check(exported.contains("=== Creator notes ===\nKeep this idea"))
        check(exported.contains("=== Beat 1 · Narration ===\n$longNarration"))
        check(!exported.contains(preview.sourceId))
        check(!exported.contains("publishedUrl"))
        check(!exported.contains("PUBLISHED"))
        check(!exported.contains("restoreGeneration"))
    }

    @Test fun completeDraftTextExportRejectsUnreadableSnapshotWithoutWriting() {
        val preview = CreatorEditorDraftStore.HeldDraftPreview(
            sourceId = "held:publish:private:unreadable",
            editor = "publish",
            savedAtMillis = 0L,
            restoreGeneration = null,
            baseWorkspaceRevision = 7L,
            fields = emptyList(),
        )
        val writer = StringWriter()
        check(runCatching { V211HeldDraftTextExport.write(preview, writer) }
            .exceptionOrNull() is IllegalArgumentException)
        check(writer.toString().isEmpty())
    }
}
