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
}
