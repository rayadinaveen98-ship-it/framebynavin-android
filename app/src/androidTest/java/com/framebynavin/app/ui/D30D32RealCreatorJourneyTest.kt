package com.framebynavin.app.ui

import android.content.Intent
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.*
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.json.JSONObject
import java.util.UUID

/** Real signed-Lab Activity, not a replacement Compose screen. Synthetic projects only. */
class D30D32RealCreatorJourneyTest {
    @get:Rule val compose = createEmptyComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private data class Journey(val name: String, val mode: String, val archetype: String,
        val briefLabel: String, val researchLabel: String, val format: String = "Long-form",
        val platform: String = "YouTube")

    private val journeys = listOf(
        Journey("Filmmaker", "film_entertainment", "analysis", "Central thesis", "Scene and craft observations"),
        Journey("Educator", "education", "lesson", "Learning outcome", "Learning references"),
        Journey("Gamer", "gaming", "gameplay", "Experience and goal", "Gameplay discoveries"),
        Journey("Musician", "music_audio", "original_work", "Artistic intention", "Listening and creative references"),
        Journey("Artist", "art_design", "original_work", "Artistic intention", "Visual exploration"),
        Journey("Podcaster", "music_audio", "podcast", "Conversation purpose", "Research and observations"),
        Journey("Tech creator", "tech", "review", "Audience decision", "Test and comparison notes"),
        Journey("Writer", "", "article", "Creative intention", "Research and observations", "Article", "Blog / Newsletter"),
    )

    private fun project(journey: Journey, status: TaskStatus = TaskStatus.WORKING): CreatorTask {
        val id = "qa-native-" + UUID.randomUUID().toString()
        return CreatorTask(id = id, title = "QA " + journey.name, platform = journey.platform,
            contentType = journey.format, dueLabel = "Later", status = status,
            contentDna = CreatorContentDna(creatorModeId = journey.mode, archetypeId = journey.archetype,
                platform = journey.platform, deliveryFormat = journey.format),
            workspace = CreatorContentWorkspace(revision = 3, promise = "Original intention",
                audience = "QA audience", references = listOf(CreatorProjectReference(
                    id = "qa-source", label = "Saved QA reference", url = "https://example.org/source")),
                scriptStudio = CreatorScriptStudio(projectId = id, revision = 1,
                    beats = listOf(CreatorScriptBeat(id = "qa-section", label = "QA section", narration = "Original script body")))))
    }

    private fun open(task: CreatorTask, block: (ActivityScenario<ContentWorkspaceActivity>) -> Unit) {
        val intent = Intent(context, ContentWorkspaceActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(ContentWorkspaceActivity.EXTRA_PROJECT_ID, task.id)
        ActivityScenario.launch<ContentWorkspaceActivity>(intent).use { scenario ->
            await(hasTestTag("d31-research-entry"))
            block(scenario)
        }
    }

    private fun await(node: SemanticsMatcher) {
        compose.waitUntil(12_000L) { compose.onAllNodes(node).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun click(node: SemanticsMatcher) {
        await(node)
        compose.onNode(node).performScrollTo().performClick()
    }

    private fun brief() {
        click(hasTestTag("ux051-brief-toggle"))
        click(hasTestTag("ux051-edit-brief"))
    }

    private fun script() = click(hasText("Script") and hasClickAction())

    @Test fun eightActualCreatorVariantsOpenBriefResearchAndSharedScript() {
        HardeningTestEnvironment.requireCiEmulator()
        val tasks = journeys.map { project(it) }
        runBlocking { TaskStore(context).save(tasks) }
        for ((journey, task) in journeys.zip(tasks)) {
            try {
                open(task) {
                    brief()
                    await(hasText(journey.briefLabel))
                    compose.onNodeWithTag("brief-promise").assertTextContains("Original intention")
                }
                open(task) {
                    click(hasTestTag("d31-research-entry"))
                    await(hasText("Saved QA reference"))
                    click(hasText("Observations") and hasClickAction())
                    await(hasText(journey.researchLabel))
                }
                open(task) {
                    script()
                    click(hasTestTag("d32-project-context"))
                    await(hasText("Original intention"))
                    val close = hasText("Close", ignoreCase = true) and hasClickAction()
                    await(close)
                    compose.onNode(close).performClick()
                    click(hasText("Write") and hasClickAction())
                    if (journey.name in setOf("Musician", "Artist")) {
                        val optional = hasText("Add or view optional text") and hasClickAction()
                        if (compose.onAllNodes(optional).fetchSemanticsNodes().isNotEmpty()) click(optional)
                    }
                    await(hasTestTag("d32-write-primary"))
                    compose.onNodeWithTag("d32-write-primary").assertTextContains("Original script body")
                    click(hasText("Review") and hasClickAction())
                    await(hasTestTag("d32-review-body"))
                    compose.onNodeWithTag("d32-review-body").assertTextContains("Original script body")
                }
            } catch (error: AssertionError) {
                throw AssertionError("Native " + journey.name + " journey: " + error.message, error)
            }
        }
        val after = runBlocking { TaskStore(context).load() }
        assertEquals(tasks.size, after.size)
        for (task in tasks) {
            val loaded = after.single { it.id == task.id }
            assertEquals(task.contentDna.normalized(), loaded.contentDna.normalized())
            assertEquals(task.workspace, loaded.workspace)
            assertEquals(task.workflowStageIndex, loaded.workflowStageIndex)
        }
    }

    @Test fun realClosedWorkspaceShowsSavedBriefResearchAndScriptWithoutEditing() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(journeys.first(), TaskStatus.DONE)
        runBlocking { TaskStore(context).save(listOf(task)) }
        open(task) {
            brief()
            await(hasText("CREATIVE BRIEF · SAVED RECORD"))
            compose.onNodeWithTag("brief-save").assertDoesNotExist()
        }
        open(task) {
            click(hasTestTag("d31-research-entry"))
            await(hasTestTag("d31-saved-research"))
            compose.onNodeWithTag("d31-save-sources").assertDoesNotExist()
        }
        open(task) {
            script()
            await(hasText("SCRIPT STUDIO · SAVED RECORD"))
            compose.onNodeWithTag("d32-add-section").assertDoesNotExist()
            compose.onNodeWithText("SAVE & OPEN PUBLISH STUDIO").assertDoesNotExist()
        }
        val loaded = runBlocking { TaskStore(context).load().single() }
        assertEquals(task.workspace, loaded.workspace)
        assertEquals(task.workflowStageIndex, loaded.workflowStageIndex)
    }

    @Test fun independentSameBaseScriptEditorsCannotOverwriteOrEraseEachOther() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(journeys.first())
        val saved = checkNotNull(task.workspace.scriptStudio)
        val revision = task.workspace.revision
        val first = CreatorEditorDraftStore(context)
        val second = CreatorEditorDraftStore(context)
        first.prepareScriptJournal(task.id, revision, saved.revision)
        second.prepareScriptJournal(task.id, revision, saved.revision)
        val winner = saved.copy(creatorNotes = "First editor draft · తెలుగు")
        val contender = saved.copy(creatorNotes = "Independent conflicting draft")
        first.saveScript(task.id, revision, saved.revision, winner)
        val failure = runCatching { second.saveScript(task.id, revision, saved.revision, contender) }
        val reopened = CreatorEditorDraftStore(context)
        assertEquals("A stale same-base writer must never replace the active journal",
            winner, reopened.loadScript(task.id, revision, saved.revision))
        assertTrue("The writer must see the conflict rather than a successful save", failure.isFailure)
        val held = reopened.heldDrafts(task.id, "script").single { record ->
            record.fields.any { it.value == contender.creatorNotes }
        }
        val raw = checkNotNull(reopened.heldRawSnapshotForExport(task.id, "script", held.sourceId))
        val json = JSONObject(raw.rawJson)
        assertEquals(revision, json.getLong("baseWorkspaceRevision"))
        assertEquals(saved.revision, json.getLong("baseStudioRevision"))
        val heldStudio = json.getJSONObject("studio")
        assertEquals(contender.creatorNotes, heldStudio.getString("creatorNotes"))
        assertEquals(contender.beats.single().narration, heldStudio.getJSONArray("beats")
            .getJSONObject(0).getString("narration"))
        runCatching { second.clearScript(task.id, revision, saved.revision) }
        assertEquals("The stale writer must not be able to discard another editor's work",
            winner, reopened.loadScript(task.id, revision, saved.revision))
    }

    @Test fun lateSameBaseWriterCannotResurrectAJournalAfterItWasSavedAndCleared() {
        HardeningTestEnvironment.requireCiEmulator()
        val task = project(journeys.first())
        val saved = checkNotNull(task.workspace.scriptStudio)
        val rev = task.workspace.revision
        val first = CreatorEditorDraftStore(context)
        val delayed = CreatorEditorDraftStore(context)
        first.prepareScriptJournal(task.id, rev, saved.revision)
        delayed.prepareScriptJournal(task.id, rev, saved.revision)
        first.saveScript(task.id, rev, saved.revision, saved.copy(creatorNotes = "Committed draft"))
        first.clearScript(task.id, rev, saved.revision)
        val late = saved.copy(creatorNotes = "Late draft that still matters")
        assertTrue(runCatching { delayed.saveScript(task.id, rev, saved.revision, late) }.isFailure)
        val reopened = CreatorEditorDraftStore(context)
        assertNull(reopened.loadScript(task.id, rev, saved.revision))
        assertTrue(reopened.heldDrafts(task.id, "script").any { held ->
            held.fields.any { it.value == late.creatorNotes }
        })
        reopened.prepareScriptJournal(task.id, rev + 1, saved.revision + 1)
        val fresh = saved.copy(revision = saved.revision + 1, creatorNotes = "New revision draft")
        reopened.saveScript(task.id, rev + 1, fresh.revision, fresh)
        assertEquals(fresh, reopened.loadScript(task.id, rev + 1, fresh.revision))
    }

    private fun replacePrimary(value: String) {
        click(hasText("Write") and hasClickAction())
        await(hasTestTag("d32-write-primary"))
        compose.onNodeWithTag("d32-write-primary").performScrollTo().performTextReplacement(value)
    }

    private fun currentTask(id: String): CreatorTask =
        runBlocking { TaskStore(context).load().single { it.id == id } }

    @Test fun scriptEditsRecoverAfterRealActivityRecreationThenSaveExactlyOnce() {
        HardeningTestEnvironment.requireCiEmulator()
        val original = project(journeys.first())
        val originalStudio = checkNotNull(original.workspace.scriptStudio)
        val edited = "Recovered exact script body · తెలుగు"
        runBlocking { TaskStore(context).save(listOf(original)) }
        val drafts = CreatorEditorDraftStore(context)
        open(original) { scenario ->
            script()
            replacePrimary(edited)
            compose.waitUntil(15_000L) {
                drafts.loadScript(original.id, original.workspace.revision, originalStudio.revision)
                    ?.beats?.singleOrNull()?.narration == edited
            }
            assertEquals(original.workspace, currentTask(original.id).workspace)
            scenario.recreate()
            await(hasText("Your unsaved script was recovered"))
            click(hasText("Review") and hasClickAction())
            await(hasTestTag("d32-review-body"))
            compose.onNodeWithTag("d32-review-body").assertTextContains(edited)
            val save = hasText("SAVE") and hasClickAction()
            await(save)
            compose.onNode(save).performClick()
            await(hasTestTag("d31-research-entry"))
        }
        val stored = currentTask(original.id)
        val storedStudio = checkNotNull(stored.workspace.scriptStudio)
        assertEquals(edited, storedStudio.beats.single().narration)
        assertEquals(original.workspace.revision + 1, stored.workspace.revision)
        assertEquals(originalStudio.revision + 1, storedStudio.revision)
        assertEquals(original.workflowStageIndex, stored.workflowStageIndex)
        assertEquals(original.publishedAtMillis, stored.publishedAtMillis)
        assertEquals(original.workspace.deliverables, stored.workspace.deliverables)
        assertEquals(original.workspace.stageWork, stored.workspace.stageWork)
        assertNull(drafts.loadScript(original.id, original.workspace.revision, originalStudio.revision))
    }

    @Test fun staleNativeScriptSaveKeepsSubmittedDraftAndDoesNotOverwriteNewerProject() {
        HardeningTestEnvironment.requireCiEmulator()
        val original = project(journeys.first())
        val originalStudio = checkNotNull(original.workspace.scriptStudio)
        val edited = "Safe unsaved script after a save conflict"
        val drafts = CreatorEditorDraftStore(context)
        val preferences = context.getSharedPreferences("creator_editor_drafts_v19", 0)
        val mutationKey = "mutation:script:" + original.id
        runBlocking { TaskStore(context).save(listOf(original)) }
        open(original) { scenario ->
            script()
            replacePrimary(edited)
            compose.waitUntil(15_000L) {
                drafts.loadScript(original.id, original.workspace.revision, originalStudio.revision)
                    ?.beats?.singleOrNull()?.narration == edited
            }
            val firstMutation = checkNotNull(preferences.getString(mutationKey, null))
            val newer = runBlocking {
                checkNotNull(TaskStore(context).updateTask(original.id) { task ->
                    task.copy(workspace = task.workspace.copy(promise = "Updated in another workspace",
                        revision = task.workspace.revision + 1))
                })
            }
            val save = hasText("SAVE") and hasClickAction()
            await(save)
            compose.onNode(save).performClick()
            compose.waitUntil(15_000L) {
                preferences.getString(mutationKey, null) != firstMutation
            }
            assertEquals(newer.workspace, currentTask(original.id).workspace)
            assertEquals(edited, drafts.loadScript(original.id, original.workspace.revision, originalStudio.revision)
                ?.beats?.singleOrNull()?.narration)
            // Returning to the live editor after failure must not auto-apply to the new base.
            await(hasTestTag("d32-project-context"))
            scenario.recreate()
            await(hasTestTag("d32-project-context"))
            val held = drafts.heldDrafts(original.id, "script").single { entry ->
                entry.fields.any { it.value == edited }
            }
            assertEquals(original.workspace.revision, held.baseWorkspaceRevision)
            assertEquals(newer.workspace, currentTask(original.id).workspace)
            assertNull(drafts.loadScript(original.id, newer.workspace.revision, originalStudio.revision))
        }
    }
}
