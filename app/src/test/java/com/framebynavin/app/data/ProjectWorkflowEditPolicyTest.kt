package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class ProjectWorkflowEditPolicyTest {
    private fun film() = CreatorTask(
        id = "film", title = "Analysis", platform = "YouTube", contentType = "Long-form", dueLabel = "Later",
        status = TaskStatus.WORKING, progress = 90, workflowStageIndex = 9,
        contentDna = CreatorContentDna(creatorModeId = "film_entertainment", archetypeId = "analysis",
            platform = "YouTube", deliveryFormat = "Long-form"),
    )

    @Test fun ordinarySpecializedEditRetainsLastStage() {
        val task = film()
        val result = ProjectWorkflowEditPolicy.resolve(task, task.platform, task.contentType, task.contentDna)!!
        assertEquals(9, result.stageIndex)
        assertEquals(90, result.progress)
        assertFalse(result.templateChanged)
        assertEquals(task.contentDna, result.contentDna)
    }

    @Test fun legacyInferredHintsAreNotPersistedOnUnrelatedEdit() {
        val task = film().copy(contentDna = CreatorContentDna(), workflowStageIndex = -1, progress = 30)
        val profile = CreatorProfile(primaryCreatorMode = "Film & Entertainment", productionStyles = setOf("Voiceover"))
        val hints = CreatorContentDnaEngine.effective(task, profile)
        val dna = ProjectWorkflowEditPolicy.fromEditor(task, hints, hints.creatorModeId, hints.archetypeId,
            hints.productionStyles, task.platform, task.contentType)
        assertTrue(dna.isEmpty)
        val result = ProjectWorkflowEditPolicy.resolve(task, task.platform, task.contentType, dna)!!
        assertEquals(-1, result.stageIndex)
        assertEquals(30, result.progress)
    }

    @Test fun styleOnlyEditDoesNotMaterializeInferredModeOrArchetype() {
        val task = film().copy(contentDna = CreatorContentDna())
        val hints = CreatorContentDnaEngine.effective(task, CreatorProfile(primaryCreatorMode = "Film & Entertainment"))
        val dna = ProjectWorkflowEditPolicy.fromEditor(task, hints, hints.creatorModeId, hints.archetypeId,
            setOf("Voiceover"), task.platform, task.contentType)
        assertEquals("", dna.creatorModeId)
        assertEquals("", dna.archetypeId)
        assertNull(CreatorWorkflowV2.templateFor(task.copy(contentDna = dna)))
    }

    @Test fun startedOrMaterialBearingProjectCannotSwitchTemplate() {
        val task = film()
        val next = task.contentDna.copy(archetypeId = "review")
        assertNull(ProjectWorkflowEditPolicy.resolve(task, task.platform, task.contentType, next))
        val planned = task.copy(status = TaskStatus.PLANNED, progress = 0, workflowStageIndex = 0,
            workspace = CreatorContentWorkspace(promise = "Existing brief"))
        assertNull(ProjectWorkflowEditPolicy.resolve(planned, planned.platform, planned.contentType, next))
    }

    @Test fun pristineProjectCanExplicitlyChangeTemplateAtFirstStage() {
        val task = film().copy(status = TaskStatus.PLANNED, progress = 0, workflowStageIndex = 0)
        val next = task.contentDna.copy(archetypeId = "review")
        val result = ProjectWorkflowEditPolicy.resolve(task, task.platform, task.contentType, next)!!
        assertTrue(result.templateChanged)
        assertEquals(0, result.stageIndex)
        assertEquals(0, result.progress)
    }

    @Test fun legacyCustomFormatRemainsUnchangedOnOrdinaryEdit() {
        val task = film().copy(contentType = "Historical custom", contentDna = CreatorContentDna())
        val hints = CreatorContentDnaEngine.effective(task)
        val dna = ProjectWorkflowEditPolicy.fromEditor(task, hints, hints.creatorModeId, hints.archetypeId,
            hints.productionStyles, task.platform, task.contentType)
        val result = ProjectWorkflowEditPolicy.resolve(task, task.platform, task.contentType, dna)!!
        assertEquals("Historical custom", result.contentType)
        assertTrue(result.contentDna.isEmpty)
        assertFalse(result.templateChanged)
    }
}
