package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class PreparationDeskPolicyTest {
    private fun task(mode: String = "", archetype: String = "", platform: String = "YouTube",
        format: String = "Long-form", workspace: CreatorContentWorkspace = CreatorContentWorkspace()) =
        CreatorTask(id = "project", title = "Project", platform = platform, contentType = format,
            dueLabel = "", contentDna = CreatorContentDna(creatorModeId = mode, archetypeId = archetype,
                platform = platform, deliveryFormat = format), workspace = workspace)

    @Test fun countsNeverTreatSkippedAsDone() {
        val counts = PreparationDeskPolicy.counts(listOf(CreatorChecklistStatus.TODO,
            CreatorChecklistStatus.DONE, CreatorChecklistStatus.SKIPPED, CreatorChecklistStatus.SKIPPED))
        assertEquals(1, counts.todo)
        assertEquals(1, counts.done)
        assertEquals(2, counts.skipped)
        assertEquals(4, counts.total)
        assertEquals(0, PreparationDeskPolicy.counts(emptyList()).total)
    }

    @Test fun preparationUsesActualTemplateAndKeepsExecutionSeparate() {
        val film = task("film_entertainment", "analysis")
        val stages = PreparationDeskPolicy.stages(film)
        assertEquals(listOf("structure"), stages.filter { it.preparationFocus }.map { it.stage.id })
        assertTrue(stages.any { it.stage.id == "voice" && !it.preparationFocus })
        assertTrue(stages.all { it.key.templateId == CreatorWorkflowEngine.templateFor(film).id })
        assertFalse(stages.any { it.stage.id == "shot_plan" })
        val gaming = task("gaming", "gameplay")
        assertEquals(listOf("session_plan"), PreparationDeskPolicy.stages(gaming)
            .filter { it.preparationFocus }.map { it.stage.id })
    }

    @Test fun musicalAndWrittenWorkflowsDoNotInventVideoStages() {
        val music = task("music_audio", "original_work")
        assertEquals(listOf("arrange"), PreparationDeskPolicy.stages(music)
            .filter { it.preparationFocus }.map { it.stage.id })
        val newsletter = task(platform = "Blog / Newsletter", format = "Newsletter")
        assertEquals(listOf("outline"), PreparationDeskPolicy.stages(newsletter)
            .filter { it.preparationFocus }.map { it.stage.id })
        val unknown = task(platform = "Other", format = "Unknown")
        assertTrue(PreparationDeskPolicy.stages(unknown).isEmpty())
    }

    @Test fun ambiguousStageRecordsAreNotSilentlySelectedAndHistoricalOwnerIsKept() {
        val film = task("film_entertainment", "analysis")
        val template = CreatorWorkflowEngine.templateFor(film)
        val a = CreatorStageWork(template.id, "structure", notes = "First")
        val other = CreatorStageWork("historical-template", "structure", notes = "Earlier")
        val workspace = film.workspace.copy(stageWork = listOf(a, a.copy(notes = "Second"), other))
        val project = film.copy(workspace = workspace)
        val context = PreparationDeskPolicy.stages(project).single { it.stage.id == "structure" }
        assertTrue(context.ambiguous)
        assertNull(context.work)
        assertEquals(listOf(other), PreparationDeskPolicy.historical(project))
        assertEquals(workspace, project.workspace)
    }

    @Test fun linkResolutionDistinguishesIdentityAndSupportedLocation() {
        val workspace = CreatorContentWorkspace(
            references = listOf(CreatorProjectReference("source", "Source", "https://example.com"),
                CreatorProjectReference("dup", "A", "https://example.com"),
                CreatorProjectReference("dup", "B", "https://example.org")),
            assets = listOf(CreatorProjectAsset(id = "file", location = "file:///tmp/image.jpg"),
                CreatorProjectAsset(id = "doc", location = "content://example/document/1")))
        assertEquals(PreparationDeskPolicy.LinkState.RESOLVED, PreparationDeskPolicy.sourceState(workspace, "source"))
        assertEquals(PreparationDeskPolicy.LinkState.AMBIGUOUS, PreparationDeskPolicy.sourceState(workspace, "dup"))
        assertEquals(PreparationDeskPolicy.LinkState.MISSING, PreparationDeskPolicy.sourceState(workspace, "absent"))
        assertEquals(PreparationDeskPolicy.LinkState.UNSUPPORTED, PreparationDeskPolicy.assetState(workspace, "file"))
        assertEquals(PreparationDeskPolicy.LinkState.RESOLVED, PreparationDeskPolicy.assetState(workspace, "doc"))
    }

    @Test fun preparationRouteRejectsRelatedHistoricalAndClosedStages() {
        val project = task("film_entertainment", "analysis")
        val template = CreatorWorkflowEngine.templateFor(project)
        val key = ResearchDeskPolicy.StageKey(template.id, "structure")
        assertTrue(PreparationDeskPolicy.canEditStage(project, key))
        assertFalse(PreparationDeskPolicy.canEditStage(project, ResearchDeskPolicy.StageKey(template.id, "voice")))
        assertFalse(PreparationDeskPolicy.canEditStage(project, ResearchDeskPolicy.StageKey("previous", "structure")))
        assertFalse(PreparationDeskPolicy.canEditStage(project.copy(status = TaskStatus.DONE), key))
        assertFalse(PreparationDeskPolicy.canEditStage(project.copy(archivedAtMillis = 1L), key))
    }

    @Test fun preparationRouteRejectsAmbiguousSavedStage() {
        val project = task("film_entertainment", "analysis")
        val template = CreatorWorkflowEngine.templateFor(project)
        val stage = CreatorStageWork(template.id, "structure")
        val ambiguous = project.copy(workspace = project.workspace.copy(stageWork = listOf(stage, stage.copy(notes = "Other"))))
        val key = ResearchDeskPolicy.StageKey(template.id, stage.stageId)
        assertFalse(PreparationDeskPolicy.canEditStage(ambiguous, key))
        assertNull(PreparationDeskPolicy.guidance(ambiguous, key))
    }

    @Test fun guidanceIsPreparationSpecificAndDoesNotAssumeCompletedCapture() {
        val project = task("gaming", "gameplay")
        val key = ResearchDeskPolicy.StageKey(CreatorWorkflowEngine.templateFor(project).id, "session_plan")
        val guide = checkNotNull(PreparationDeskPolicy.guidance(project, key))
        assertEquals("Session preparation", guide.heading)
        assertTrue(guide.tasks.contains("Check capture and audio settings"))
        assertNull(PreparationDeskPolicy.guidance(project, key.copy(stageId = "capture")))
    }

    @Test fun musicArrangementUsesAudioPreparationNotVideoCapture() {
        val project = task("music_audio", "original_work")
        val key = ResearchDeskPolicy.StageKey(CreatorWorkflowEngine.templateFor(project).id, "arrange")
        val guide = checkNotNull(PreparationDeskPolicy.guidance(project, key))
        assertEquals("Arrangement desk", guide.heading)
        assertTrue(guide.tasks.contains("Confirm instruments or sound sources"))
    }
}
