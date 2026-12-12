package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class PreparationTaskPolicyTest {
    private fun project(mode: String = "film_entertainment", archetype: String = "analysis",
        platform: String = "YouTube", format: String = "Long-form") =
        CreatorTask(id = "project", title = "Project", platform = platform, contentType = format,
            dueLabel = "", contentDna = CreatorContentDna(creatorModeId = mode,
                archetypeId = archetype, platform = platform, deliveryFormat = format))

    @Test fun suggestionsFollowIdentityAndWrittenDelivery() {
        assertTrue(PreparationTaskPolicy.suggestions(project()).contains("Identify essential scene examples"))
        assertTrue(PreparationTaskPolicy.suggestions(project("music_audio", "original_work")).contains("Review arrangement"))
        assertTrue(PreparationTaskPolicy.suggestions(project("art_design", "process")).contains("Choose materials"))
        assertTrue(PreparationTaskPolicy.suggestions(project("education", "lesson")).contains("Review learner prerequisites"))
        assertTrue(PreparationTaskPolicy.suggestions(project("gaming", "news_update", "Blog / Newsletter", "Article")).contains("Prepare attribution"))
        assertFalse(PreparationTaskPolicy.suggestions(project("music_audio", "original_work", "Blog / Newsletter", "Article")).contains("Review arrangement"))
    }

    @Test fun legacyFallbackDoesNotAssumeCreatorNiche() {
        val legacy = project().let { it.copy(contentDna = it.contentDna.copy(inferredFromLegacy = true)) }
        assertEquals(listOf("Review creative constraints", "Identify required materials", "Identify outstanding checks"),
            PreparationTaskPolicy.suggestions(legacy))
    }

    @Test fun selectionIsOptionalAndPreservesExistingOrderAndStatus() {
        val task = project()
        val suggestions = PreparationTaskPolicy.suggestions(task)
        val old = listOf(CreatorChecklistItem(id = "a", title = "  " + suggestions.first().uppercase() + "  ",
            status = CreatorChecklistStatus.SKIPPED), CreatorChecklistItem(id = "b", title = "Custom",
            status = CreatorChecklistStatus.DONE))
        assertEquals(old, PreparationTaskPolicy.insert(task, old, emptySet()))
        val inserted = PreparationTaskPolicy.insert(task, old, setOf(suggestions.first(), suggestions[1], "unavailable"))
        assertEquals(old, inserted.take(2))
        assertEquals(suggestions[1], inserted.last().title)
        assertEquals(CreatorChecklistStatus.TODO, inserted.last().status)
        assertEquals(3, inserted.map { it.id }.toSet().size)
        assertEquals(inserted, PreparationTaskPolicy.insert(task, inserted, setOf(suggestions[1])))
    }

    @Test fun validationRejectsBlankAndDuplicateBeforeNormalization() {
        val task = project()
        val a = CreatorChecklistItem(id = "a", title = "Task")
        assertTrue(runCatching { PreparationTaskPolicy.prepare(task, listOf(a.copy(title = "  "))) }.isFailure)
        assertTrue(runCatching { PreparationTaskPolicy.prepare(task, listOf(a, a)) }.isFailure)
        assertTrue(runCatching { PreparationTaskPolicy.prepare(task, listOf(a.copy(id = " "))) }.isFailure)
    }

    @Test fun unchangedHistoricalIdentityIsPreservedButAmbiguousEditsBlocked() {
        val a = CreatorChecklistItem(id = "a", title = "Task")
        val historical = listOf(a, a.copy(title = "Other"))
        val task = project().copy(workspace = CreatorContentWorkspace(checklist = historical))
        assertEquals(historical, PreparationTaskPolicy.prepare(task, historical))
        assertTrue(runCatching { PreparationTaskPolicy.prepare(task, listOf(a)) }.isFailure)
    }

    @Test fun closedProjectsRejectChecklistChangesAndSuggestions() {
        val task = project().copy(status = TaskStatus.DONE)
        val item = CreatorChecklistItem(id = "a", title = "New")
        assertTrue(runCatching { PreparationTaskPolicy.prepare(task, listOf(item)) }.isFailure)
        assertTrue(runCatching { PreparationTaskPolicy.insert(task, emptyList(), setOf("New")) }.isFailure)
    }

    @Test fun unchangedTasksAreNotNormalizedAndExplicitRemovalKeepsOrder() {
        val a = CreatorChecklistItem(id = "a", title = "  Existing  ", status = CreatorChecklistStatus.DONE)
        val b = CreatorChecklistItem(id = "b", title = "Remove")
        val task = project().copy(workspace = CreatorContentWorkspace(checklist = listOf(a, b)))
        val next = PreparationTaskPolicy.prepare(task, listOf(a, CreatorChecklistItem(id = "c", title = "  New  ")))
        assertEquals(a, next.first())
        assertEquals("New", next.last().title)
        assertEquals(listOf("a", "c"), next.map { it.id })
    }

    @Test fun taskOnlyCommitChangesOnlyChecklistAndRevision() {
        val current = project().copy(workspace = CreatorContentWorkspace(
            revision = 4, audience = "Audience", promise = "Saved direction",
            assets = listOf(CreatorProjectAsset(id = "asset", location = "content://test/item")),
            deliverables = listOf(CreatorDeliverable(id = "output", platform = "YouTube", format = "Long-form")),
            stageWork = listOf(CreatorStageWork("template", "stage", notes = "Stage notes")),
            learnings = "Saved learning"))
        val item = CreatorChecklistItem(id = "new", title = "Prepare")
        val saved = PreparationTaskPolicy.commitTasks(current, current.workspace.copy(checklist = listOf(item)))
        assertEquals(current.copy(workspace = current.workspace.copy(revision = 5, checklist = listOf(item))), saved)
        assertEquals(current, PreparationTaskPolicy.commitTasks(current, current.workspace))
    }

    @Test fun taskOnlyRouteRejectsMixedPlanAndStaleRevision() {
        val current = project().copy(workspace = CreatorContentWorkspace(revision = 4, promise = "Saved"))
        assertFalse(PreparationTaskPolicy.taskOnly(current.workspace, current.workspace.copy(promise = "Unsaved")))
        assertTrue(runCatching { PreparationTaskPolicy.commitTasks(current, current.workspace.copy(promise = "Unsaved")) }.isFailure)
        assertTrue(runCatching { PreparationTaskPolicy.commitTasks(current, current.workspace.copy(revision = 3)) }.isFailure)
    }
}
