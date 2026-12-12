package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class PreparationMaterialPolicyTest {
    private val source = CreatorProjectReference(id = "shared", label = "Scene reference", url = "https://example.com/scene")
    private val asset = CreatorProjectAsset(id = "shared", label = "Audio cue", location = "content://example/audio/1")
    private val sourcePointer = PreparationMaterialPolicy.Pointer(PreparationMaterialPolicy.Kind.SOURCE, "shared")
    private val assetPointer = PreparationMaterialPolicy.Pointer(PreparationMaterialPolicy.Kind.ASSET, "shared")

    @Test fun exactKindAndIdentityResolveWithoutCollapsingSharedIds() {
        val workspace = CreatorContentWorkspace(references = listOf(source), assets = listOf(asset))
        assertEquals("Scene reference", PreparationMaterialPolicy.resolve(workspace, sourcePointer).label)
        assertEquals("Audio cue", PreparationMaterialPolicy.resolve(workspace, assetPointer).label)
        assertEquals(source.url, PreparationMaterialPolicy.openLocation(workspace, sourcePointer))
        assertEquals(asset.location, PreparationMaterialPolicy.openLocation(workspace, assetPointer))
    }

    @Test fun missingAmbiguousAndUnsupportedPointersCannotOpen() {
        val missing = CreatorContentWorkspace()
        val ambiguous = CreatorContentWorkspace(references = listOf(source, source.copy(label = "Other")))
        val unsupported = CreatorContentWorkspace(assets = listOf(asset.copy(location = "file:///private/local")))
        assertEquals(PreparationDeskPolicy.LinkState.MISSING, PreparationMaterialPolicy.resolve(missing, sourcePointer).state)
        assertEquals(PreparationDeskPolicy.LinkState.AMBIGUOUS, PreparationMaterialPolicy.resolve(ambiguous, sourcePointer).state)
        assertEquals(PreparationDeskPolicy.LinkState.UNSUPPORTED, PreparationMaterialPolicy.resolve(unsupported, assetPointer).state)
        assertNull(PreparationMaterialPolicy.openLocation(missing, sourcePointer))
        assertNull(PreparationMaterialPolicy.openLocation(ambiguous, sourcePointer))
        assertNull(PreparationMaterialPolicy.openLocation(unsupported, assetPointer))
    }

    @Test fun evidenceAndDirectLinksShareOneConnectionPerExactKindAndId() {
        val stage = CreatorStageWork("template", "stage", linkedReferenceIds = listOf("shared"),
            evidence = listOf(CreatorStageEvidence(id = "evidence", claim = "Observation", referenceId = "shared",
                assetId = "shared", scriptBeatId = "beat")))
        val workspace = CreatorContentWorkspace(references = listOf(source), assets = listOf(asset), stageWork = listOf(stage))
        val connections = PreparationMaterialPolicy.stages(workspace).single()
        assertEquals(3, connections.connections.size)
        assertEquals(listOf(ResearchDeskPolicy.StageKey("template", "stage")), PreparationMaterialPolicy.usage(workspace, sourcePointer))
        assertEquals(PreparationDeskPolicy.LinkState.MISSING, connections.connections.single {
            it.pointer.kind == PreparationMaterialPolicy.Kind.SCRIPT_SECTION
        }.state)
        assertEquals(stage, workspace.stageWork.single())
    }

    @Test fun ambiguousOwnerIsReportedButNotPresentedAsVerifiedUsage() {
        val stage = CreatorStageWork("old-template", "stage", linkedReferenceIds = listOf("shared"))
        val workspace = CreatorContentWorkspace(references = listOf(source), stageWork = listOf(stage, stage.copy(notes = "Other")))
        assertTrue(PreparationMaterialPolicy.stages(workspace).single().ambiguousOwner)
        assertTrue(PreparationMaterialPolicy.usage(workspace, sourcePointer).isEmpty())
    }

    @Test fun outputPointerIsMetadataOnlyAndHistoricalOwnerRemainsExact() {
        val output = CreatorDeliverable(id = "out", platform = "YouTube", format = "Long-form")
        val stage = CreatorStageWork("historical-template", "stage", linkedDeliverableIds = listOf("out"))
        val workspace = CreatorContentWorkspace(deliverables = listOf(output), stageWork = listOf(stage))
        val pointer = PreparationMaterialPolicy.Pointer(PreparationMaterialPolicy.Kind.OUTPUT, "out")
        assertEquals(PreparationDeskPolicy.LinkState.RESOLVED, PreparationMaterialPolicy.resolve(workspace, pointer).state)
        assertNull(PreparationMaterialPolicy.openLocation(workspace, pointer))
        assertEquals(listOf(ResearchDeskPolicy.StageKey("historical-template", "stage")), PreparationMaterialPolicy.usage(workspace, pointer))
    }

    private fun task(assets: List<CreatorProjectAsset>) = CreatorTask(
        id = "material-test", title = "Materials", platform = "YouTube", contentType = "Long-form",
        dueLabel = "", workspace = CreatorContentWorkspace(assets = assets))

    @Test fun unchangedLegacyAssetsArePreservedAndMetadataCanBeEditedWithoutChangingLocation() {
        val legacy = CreatorProjectAsset(id = "old", label = "Earlier", location = "file:///legacy")
        val current = task(listOf(legacy))
        assertEquals(listOf(legacy), PreparationMaterialPolicy.prepareAssets(current, listOf(legacy)))
        assertEquals(listOf(legacy.copy(label = "Edited")), PreparationMaterialPolicy.prepareAssets(current,
            listOf(legacy.copy(label = "  Edited  "))))
    }

    @Test fun invalidNewLocationAndDuplicateIdentityAreRejectedRatherThanDropped() {
        val current = task(listOf(asset))
        listOf(listOf(asset.copy(location = "")), listOf(asset.copy(location = "file:///private")),
            listOf(asset, asset), listOf(asset, asset.copy(id = ""))).forEach { proposed ->
            assertTrue(runCatching { PreparationMaterialPolicy.prepareAssets(current, proposed) }.isFailure)
        }
        assertEquals(listOf(asset), current.workspace.assets)
    }

    @Test fun explicitAssetRemovalLeavesStageEvidenceAndLinksIntact() {
        val current = task(listOf(asset)).let {
            it.copy(workspace = it.workspace.copy(stageWork = listOf(CreatorStageWork("template", "stage",
                linkedAssetIds = listOf(asset.id), evidence = listOf(CreatorStageEvidence(claim = "Observation", assetId = asset.id))))))
        }
        val saved = current.workspace.copy(assets = PreparationMaterialPolicy.prepareAssets(current, emptyList()))
        assertTrue(saved.assets.isEmpty())
        assertEquals(current.workspace.stageWork, saved.stageWork)
        assertEquals(PreparationDeskPolicy.LinkState.MISSING, PreparationMaterialPolicy.resolve(saved, assetPointer).state)
    }

    @Test fun closedAssetCollectionCannotBeChanged() {
        val current = task(listOf(asset)).copy(status = TaskStatus.DONE)
        assertEquals(listOf(asset), PreparationMaterialPolicy.prepareAssets(current, listOf(asset)))
        assertTrue(runCatching { PreparationMaterialPolicy.prepareAssets(current, emptyList()) }.isFailure)
    }
}
