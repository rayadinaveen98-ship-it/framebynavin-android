package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class ResearchDeskPolicyTest {
    private fun evidence(id: String, source: String = "", asset: String = "", beat: String = "") =
        CreatorStageEvidence(id = id, claim = "Observation", referenceId = source, assetId = asset, scriptBeatId = beat)

    @Test fun usageCountsDistinctStageOwnersAndObservationsIncludingHistoricalWork() {
        val ws = CreatorContentWorkspace(stageWork = listOf(
            CreatorStageWork("current", "research", linkedReferenceIds = listOf("s"),
                evidence = listOf(evidence("a", "s"), evidence("b", "s"))),
            CreatorStageWork("old", "research", evidence = listOf(evidence("c", "s"))),
            CreatorStageWork("current", "script", linkedReferenceIds = listOf("s")),
        ))
        val usage = ResearchDeskPolicy.sourceUsage(ws, "s")
        assertEquals(3, usage.observationCount)
        assertEquals(3, usage.stages.size)
        assertEquals(0, ResearchDeskPolicy.sourceUsage(ws, "").observationCount)
        assertEquals(0, ResearchDeskPolicy.sourceUsage(ws, "unused").stages.size)
    }

    @Test fun originalMissingPointersSurviveButCannotTransferToAnotherObservation() {
        val previous = CreatorStageWork("t", "s", evidence = listOf(evidence("a", "missing-source", "missing-asset", "missing-beat")))
        val ws = CreatorContentWorkspace()
        ResearchDeskPolicy.validateEvidenceLinks(ws, previous,
            previous.copy(evidence = previous.evidence.map { it.copy(notes = "New context") }))
        listOf(evidence("b", source = "missing-source"), evidence("b", asset = "missing-asset"),
            evidence("b", beat = "missing-beat")).forEach { invalid ->
            assertTrue(runCatching {
                ResearchDeskPolicy.validateEvidenceLinks(ws, previous,
                    previous.copy(evidence = previous.evidence + invalid))
            }.isFailure)
        }
    }

    @Test fun standaloneObservationAndOwnedSourceAreValid() {
        val ws = CreatorContentWorkspace(references = listOf(CreatorProjectReference("s", "Source", "https://example.com")))
        ResearchDeskPolicy.validateEvidenceLinks(ws, null, CreatorStageWork("t", "s",
            evidence = listOf(evidence("a"), evidence("b", "s"))))
    }

    @Test fun sourceRequiresStableIdAndSafeWebUrl() {
        assertTrue(ResearchDeskPolicy.validNewSource(CreatorProjectReference("s", "", "https://example.com")))
        assertFalse(ResearchDeskPolicy.validNewSource(CreatorProjectReference("s", "Title", "")))
        assertFalse(ResearchDeskPolicy.validNewSource(CreatorProjectReference("s", "Title", "file:///private/file")))
        assertFalse(ResearchDeskPolicy.validNewSource(CreatorProjectReference("", "Title", "https://example.com")))
    }

    private fun researchTask(sources: List<CreatorProjectReference> = emptyList()) = CreatorTask(
        id = "research", title = "Research project", platform = "YouTube",
        contentType = "Long-form", dueLabel = "Later",
        workspace = CreatorContentWorkspace(references = sources),
    )

    @Test fun localSourceSearchUsesLabelAndUrlWithoutChangingRecords() {
        val sources = listOf(CreatorProjectReference("a", "Interview", "https://example.com/a"),
            CreatorProjectReference("b", "Notes", "https://example.org/report"))
        assertEquals(listOf(sources[0]), ResearchDeskPolicy.searchSources(sources, "INTERVIEW"))
        assertEquals(listOf(sources[1]), ResearchDeskPolicy.searchSources(sources, "example.org"))
        assertEquals(sources, ResearchDeskPolicy.searchSources(sources, " "))
        assertTrue(ResearchDeskPolicy.searchSources(sources, "missing").isEmpty())
    }

    @Test fun untouchedHistoricalInvalidSourcesSurviveAndNewValidSourcesAreNormalized() {
        val historical = CreatorProjectReference("old", "Legacy", "")
        val task = researchTask(listOf(historical))
        assertEquals(listOf(historical), ResearchDeskPolicy.prepareSources(task, task.workspace.references))
        val fresh = CreatorProjectReference("new", "  Report  ", " https://example.com/report ")
        val saved = ResearchDeskPolicy.prepareSources(task, listOf(historical, fresh))
        assertEquals(historical, saved.first())
        assertEquals(fresh.copy(label = "Report", url = "https://example.com/report"), saved.last())
    }

    @Test fun invalidChangedOrDuplicateSourcesAreRejected() {
        val source = CreatorProjectReference("a", "Reference", "https://example.com")
        val task = researchTask(listOf(source))
        listOf(listOf(source.copy(url = "")), listOf(source, source),
            listOf(source, CreatorProjectReference("b", "Bad", "file:///tmp/private"))).forEach { proposed ->
            assertTrue(runCatching { ResearchDeskPolicy.prepareSources(task, proposed) }.isFailure)
        }
        assertEquals(listOf(source), task.workspace.references)
    }

    @Test fun removingSourceDoesNotDeleteOrRewriteHistoricalEvidence() {
        val source = CreatorProjectReference("a", "Reference", "https://example.com")
        val stage = CreatorStageWork("historical", "research", evidence = listOf(evidence("e", source = "a")))
        val task = researchTask(listOf(source)).let { it.copy(workspace = it.workspace.copy(stageWork = listOf(stage))) }
        val saved = task.workspace.copy(references = ResearchDeskPolicy.prepareSources(task, emptyList()))
        assertTrue(saved.references.isEmpty())
        assertEquals(listOf(stage), saved.stageWork)
        assertEquals("a", saved.stageWork.single().evidence.single().referenceId)
    }

    @Test fun readOnlyProjectsRejectSourceChanges() {
        val source = CreatorProjectReference("a", "Reference", "https://example.com")
        val base = researchTask(listOf(source))
        listOf(base.copy(status = TaskStatus.DONE), base.copy(status = TaskStatus.SKIPPED),
            base.copy(archivedAtMillis = 1L)).forEach { task ->
            assertEquals(listOf(source), ResearchDeskPolicy.prepareSources(task, task.workspace.references))
            assertTrue(runCatching { ResearchDeskPolicy.prepareSources(task, emptyList()) }.isFailure)
        }
    }


    @Test fun materialUsageIncludesDirectStageLinksAndHistoricalObservations() {
        val ws = CreatorContentWorkspace(stageWork = listOf(
            CreatorStageWork("t", "research", linkedAssetIds = listOf("a"),
                evidence = listOf(evidence("one", asset = "a"))),
            CreatorStageWork("old", "research", evidence = listOf(evidence("two", asset = "a"))),
            CreatorStageWork("t", "script", linkedAssetIds = listOf("a")),
        ))
        val usage = ResearchDeskPolicy.assetUsage(ws, "a")
        assertEquals(2, usage.observationCount)
        assertEquals(3, usage.stages.size)
        assertTrue(ResearchDeskPolicy.assetUsage(ws, "").stages.isEmpty())
    }

    @Test fun observationLookupRequiresExactOwnerAndUniqueRecord() {
        val base = researchTask()
        val owner = ResearchDeskPolicy.StageKey("historical", "research")
        val first = CreatorStageWork(owner.templateId, owner.stageId, evidence = listOf(evidence("same")))
        val second = CreatorStageWork("different", "research", evidence = listOf(evidence("same")))
        val task = base.copy(workspace = base.workspace.copy(stageWork = listOf(first, second)))
        assertEquals(owner, ResearchDeskPolicy.findObservation(task, owner, "same")?.owner)
        assertFalse(ResearchDeskPolicy.findObservation(task, owner, "same")!!.stageAvailable)
        assertNull(ResearchDeskPolicy.findObservation(task, owner.copy(stageId = "missing"), "same"))
        assertNull(ResearchDeskPolicy.findObservation(task.copy(workspace = task.workspace.copy(stageWork = listOf(first, first))), owner, "same"))
        assertNull(ResearchDeskPolicy.findObservation(task.copy(workspace = task.workspace.copy(stageWork =
            listOf(first.copy(evidence = first.evidence + first.evidence)))), owner, "same"))
    }

    @Test fun searchObservationsIncludesContextAndHistoricalRecords() {
        val base = researchTask()
        val item = evidence("e").copy(claim = "Frame choice", notes = "Lighting context", timecode = "01:12")
        val work = CreatorStageWork("historical", "research", evidence = listOf(item))
        val task = base.copy(workspace = base.workspace.copy(stageWork = listOf(work)))
        listOf("frame", "LIGHTING", "01:12", "research").forEach {
            assertEquals(item, ResearchDeskPolicy.searchObservations(task, it).single().evidence)
        }
        assertTrue(ResearchDeskPolicy.searchObservations(task, "no match").isEmpty())
    }

    @Test fun materialSearchMatchesKindNotesAndLocationWithoutMutation() {
        val asset = CreatorProjectAsset(id = "a", label = "Reference", location = "content://documents/a",
            kind = CreatorAssetKind.DOCUMENT, notes = "Lighting")
        val assets = listOf(asset)
        listOf("reference", "document", "lighting", "documents/a").forEach {
            assertEquals(assets, ResearchDeskPolicy.searchMaterials(assets, it))
        }
        assertTrue(ResearchDeskPolicy.searchMaterials(assets, "no match").isEmpty())
    }


    @Test fun exactObservationTargetRejectsUnavailableTemplateStageOrRecord() {
        val base = researchTask()
        val template = CreatorWorkflowEngine.templateFor(base)
        val stage = template.stages.first()
        val owner = ResearchDeskPolicy.StageKey(template.id, stage.id)
        val work = CreatorStageWork(template.id, stage.id, evidence = listOf(evidence("valid")))
        val task = base.copy(workspace = base.workspace.copy(stageWork = listOf(work)))
        assertTrue(ResearchDeskPolicy.canOpenObservation(task, ResearchDeskPolicy.ObservationTarget(owner)))
        assertTrue(ResearchDeskPolicy.canOpenObservation(task, ResearchDeskPolicy.ObservationTarget(owner, "valid")))
        assertFalse(ResearchDeskPolicy.canOpenObservation(task, ResearchDeskPolicy.ObservationTarget(owner, "absent")))
        assertFalse(ResearchDeskPolicy.canOpenObservation(task, ResearchDeskPolicy.ObservationTarget(owner.copy(templateId = "other"))))
        assertFalse(ResearchDeskPolicy.canOpenObservation(task, ResearchDeskPolicy.ObservationTarget(owner.copy(stageId = "absent"))))
    }

    @Test fun observationTargetRejectsClosedAndAmbiguousOwners() {
        val base = researchTask()
        val template = CreatorWorkflowEngine.templateFor(base)
        val stage = template.stages.first()
        val target = ResearchDeskPolicy.ObservationTarget(ResearchDeskPolicy.StageKey(template.id, stage.id))
        val work = CreatorStageWork(template.id, stage.id)
        assertFalse(ResearchDeskPolicy.canOpenObservation(base.copy(status = TaskStatus.DONE), target))
        assertFalse(ResearchDeskPolicy.canOpenObservation(base.copy(status = TaskStatus.SKIPPED), target))
        assertFalse(ResearchDeskPolicy.canOpenObservation(base.copy(archivedAtMillis = 1L), target))
        assertFalse(ResearchDeskPolicy.canOpenObservation(base.copy(workspace = base.workspace.copy(stageWork = listOf(work, work))), target))
    }


    @Test fun closedResearchEntrySelectsSavedCollectionWithoutRedirectingOtherPlanTools() {
        val base = researchTask()
        listOf(base.copy(status = TaskStatus.DONE), base.copy(status = TaskStatus.SKIPPED),
            base.copy(archivedAtMillis = 1L)).forEach { task ->
            assertEquals("Sources", ResearchDeskPolicy.savedCollection(task, "RESEARCH"))
            assertEquals("Materials", ResearchDeskPolicy.savedCollection(task, "ASSETS"))
            assertNull(ResearchDeskPolicy.savedCollection(task, "BRIEF"))
            assertNull(ResearchDeskPolicy.savedCollection(task, "DELIVERABLES"))
            assertNull(ResearchDeskPolicy.savedCollection(task, ""))
        }
    }

    @Test fun activeResearchEntryRetainsExistingPlanEditor() {
        val base = researchTask()
        assertTrue(ResearchDeskPolicy.editable(base))
        assertNull(ResearchDeskPolicy.savedCollection(base, "RESEARCH"))
        assertNull(ResearchDeskPolicy.savedCollection(base, "ASSETS"))
    }

}
