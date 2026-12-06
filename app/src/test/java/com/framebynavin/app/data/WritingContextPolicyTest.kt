package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class WritingContextPolicyTest {
    private val beat = CreatorScriptBeat(id = "section", label = "Evidence")
    private val studio = CreatorScriptStudio("project", beats = listOf(beat))
    private val source = CreatorProjectReference(id = "source", label = "Reference", url = "https://example.com")
    private val material = CreatorProjectAsset(id = "material", label = "Notes",
        location = "content://documents/example", kind = CreatorAssetKind.DOCUMENT)
    private fun project() = CreatorTask(
        id = "project", title = "Context", platform = "YouTube", contentType = "Long-form",
        dueLabel = "Later", contentDna = CreatorContentDna(creatorModeId = "film_entertainment",
            archetypeId = "analysis", platform = "YouTube", deliveryFormat = "Long-form"),
        workspace = CreatorContentWorkspace(scriptStudio = studio,
            references = listOf(source), assets = listOf(material)),
    )
    private fun linkedTask(): CreatorTask {
        val task = project()
        val template = CreatorWorkflowEngine.templateFor(task)
        val stage = template.stages.first()
        val linked = CreatorStageEvidence(id = "observation", claim = "Saved observation", notes = "Context",
            timecode = "01:12", referenceId = source.id, assetId = material.id, scriptBeatId = beat.id)
        return task.copy(workspace = task.workspace.copy(stageWork = listOf(
            CreatorStageWork(template.id, stage.id, evidence = listOf(linked,
                linked.copy(id = "unrelated", scriptBeatId = "different"))),
            CreatorStageWork("historical-template", "old-stage",
                evidence = listOf(linked.copy(id = "historical", referenceId = "missing", assetId = ""))),
        )))
    }

    @Test fun allSevenSavedBriefFieldsAreProjectedWithAdaptiveLabels() {
        val task = project()
        val saved = task.workspace.copy(promise = "Thesis", audience = "Viewers", viewerProblem = "Context",
            angle = "Direction", objective = "Objective", successCriteria = "Criteria", constraints = "Constraints")
        val fields = WritingContextPolicy.brief(task.copy(workspace = saved))
        assertEquals(7, fields.size)
        assertEquals("Central thesis", fields.first().label)
        assertEquals(setOf("Thesis", "Viewers", "Context", "Direction", "Objective", "Criteria", "Constraints"),
            fields.map { it.value }.toSet())
        assertTrue(WritingContextPolicy.brief(task).isEmpty())
    }

    @Test fun exactSectionContextIncludesHistoricalRecordsWithoutGuessingLinks() {
        val task = linkedTask()
        val records = WritingContextPolicy.observations(task, studio.beats, beat.id)
        assertEquals(2, records.size)
        assertEquals(source, records.first().source)
        assertEquals(material, records.first().material)
        assertTrue(records.first().record.stageAvailable)
        assertEquals("Historical stage", records.last().ownerLabel)
        assertNull(records.last().source)
        assertNull(records.last().material)
        assertEquals("missing", records.last().record.evidence.referenceId)
        assertEquals("Context", records.first().record.evidence.notes)
    }

    @Test fun contextNeverFollowsBlankAmbiguousOrUnsavedSectionIdentity() {
        val task = linkedTask()
        assertTrue(WritingContextPolicy.observations(task, studio.beats, "").isEmpty())
        assertTrue(WritingContextPolicy.observations(task, listOf(beat, beat), beat.id).isEmpty())
        assertTrue(WritingContextPolicy.observations(task, emptyList(), beat.id).isEmpty())
        val removed = task.copy(workspace = task.workspace.copy(scriptStudio = studio.copy(beats = emptyList())))
        assertTrue(WritingContextPolicy.observations(removed, studio.beats, beat.id).isEmpty())
    }

    @Test fun missingDuplicateAndBlankSourceOrMaterialPointersDoNotResolve() {
        val w = project().workspace.copy(references = listOf(source, source, source.copy(id = "")),
            assets = listOf(material, material, material.copy(id = "")))
        assertNull(WritingContextPolicy.source(w, source.id))
        assertNull(WritingContextPolicy.source(w, ""))
        assertNull(WritingContextPolicy.source(w, "unknown"))
        assertNull(WritingContextPolicy.material(w, material.id))
        assertNull(WritingContextPolicy.material(w, ""))
    }

    @Test fun duplicateObservationIdentityRemainsReadOnlyAndIsFlagged() {
        val task = linkedTask()
        val first = task.workspace.stageWork.first()
        val duplicate = first.copy(evidence = first.evidence + first.evidence.first())
        val ambiguous = task.copy(workspace = task.workspace.copy(stageWork = listOf(duplicate)))
        val records = WritingContextPolicy.observations(ambiguous, studio.beats, beat.id)
        assertEquals(2, records.size)
        assertTrue(records.none { it.identityAvailable })
    }

    @Test fun closedProjectUsesSameSavedProjectionWithoutChangingRecords() {
        val closed = linkedTask().copy(status = TaskStatus.DONE, archivedAtMillis = 1L)
        val before = closed.workspace
        assertEquals(2, WritingContextPolicy.observations(closed, studio.beats, beat.id).size)
        assertEquals(before, closed.workspace)
    }
}
