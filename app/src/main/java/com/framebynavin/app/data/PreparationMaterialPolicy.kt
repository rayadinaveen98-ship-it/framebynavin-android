package com.framebynavin.app.data

/** Read-only connections to canonical saved materials, not a second library. */
internal object PreparationMaterialPolicy {
    enum class Kind { SOURCE, ASSET, OUTPUT, SCRIPT_SECTION }
    data class Pointer(val kind: Kind, val id: String)
    data class Connection(val pointer: Pointer, val state: PreparationDeskPolicy.LinkState, val label: String)
    data class StageConnections(val owner: ResearchDeskPolicy.StageKey,
        val connections: List<Connection>, val ambiguousOwner: Boolean)

    /** Existing Plan remains the asset owner. Preserve unchanged legacy data,
     * reject lossy new edits before the old normalizer can drop a record. */
    fun prepareAssets(current: CreatorTask, proposed: List<CreatorProjectAsset>): List<CreatorProjectAsset> {
        val saved = current.workspace.assets
        if (proposed == saved) return saved
        require(!AdaptiveCreativeBrief.readOnly(current)) { "This project is read only." }
        require(saved.all { it.id.isNotBlank() } && saved.distinctBy { it.id }.size == saved.size &&
            proposed.all { it.id.isNotBlank() && it.id == it.id.trim() } &&
            proposed.distinctBy { it.id }.size == proposed.size) {
            "Asset identities are ambiguous. Review the original collection first."
        }
        val byId = saved.associateBy { it.id }
        return proposed.map { candidate ->
            val old = byId[candidate.id]
            if (old == candidate) candidate
            else {
                val normalized = candidate.copy(label = candidate.label.trim(),
                    location = candidate.location.trim(), notes = candidate.notes.trim())
                // Metadata-only edits may retain an existing legacy location;
                // changing or creating a location must use the supported opener contract.
                require(old?.location == candidate.location || CreatorWorkspaceLinkRules.isAssetLocation(normalized.location)) {
                    "Use a valid web link or attached document. Remove a material explicitly if it is no longer needed."
                }
                if (old?.location == candidate.location) normalized.copy(location = candidate.location)
                else normalized
            }
        }
    }

    fun resolve(workspace: CreatorContentWorkspace, pointer: Pointer): Connection {
        val id = pointer.id
        val labels = when (pointer.kind) {
            Kind.SOURCE -> workspace.references.filter { it.id == id }.map { it.label }
            Kind.ASSET -> workspace.assets.filter { it.id == id }.map { it.label }
            Kind.OUTPUT -> workspace.deliverables.filter { it.id == id }.map { it.title.ifBlank { it.platform + " · " + it.format } }
            Kind.SCRIPT_SECTION -> workspace.scriptStudio?.beats.orEmpty().filter { it.id == id }.map { it.label }
        }
        val state = when (pointer.kind) {
            Kind.SOURCE -> PreparationDeskPolicy.sourceState(workspace, id)
            Kind.ASSET -> PreparationDeskPolicy.assetState(workspace, id)
            else -> when {
                id.isBlank() || labels.isEmpty() -> PreparationDeskPolicy.LinkState.MISSING
                labels.size > 1 -> PreparationDeskPolicy.LinkState.AMBIGUOUS
                else -> PreparationDeskPolicy.LinkState.RESOLVED
            }
        }
        return Connection(pointer, state, if (id.isNotBlank()) labels.singleOrNull().orEmpty() else "")
    }

    fun pointers(work: CreatorStageWork): List<Pointer> =
        (work.linkedReferenceIds.map { Pointer(Kind.SOURCE, it) } +
            work.linkedAssetIds.map { Pointer(Kind.ASSET, it) } +
            work.linkedDeliverableIds.map { Pointer(Kind.OUTPUT, it) } +
            work.evidence.flatMap { evidence ->
                listOf(Pointer(Kind.SOURCE, evidence.referenceId), Pointer(Kind.ASSET, evidence.assetId),
                    Pointer(Kind.SCRIPT_SECTION, evidence.scriptBeatId)).filter { it.id.isNotBlank() }
            }).distinct()

    fun stages(workspace: CreatorContentWorkspace): List<StageConnections> {
        val groups = workspace.stageWork.groupBy { ResearchDeskPolicy.StageKey(it.workflowTemplateId, it.stageId) }
        return groups.map { (owner, records) ->
            StageConnections(owner, records.flatMap(::pointers).distinct().map { resolve(workspace, it) }, records.size != 1)
        }.filter { it.connections.isNotEmpty() || it.ambiguousOwner }
    }

    fun usage(workspace: CreatorContentWorkspace, pointer: Pointer): List<ResearchDeskPolicy.StageKey> =
        if (pointer.id.isBlank()) emptyList() else stages(workspace)
            .filter { !it.ambiguousOwner && it.connections.any { link -> link.pointer == pointer } }
            .map { it.owner }

    fun openLocation(workspace: CreatorContentWorkspace, pointer: Pointer): String? {
        if (resolve(workspace, pointer).state != PreparationDeskPolicy.LinkState.RESOLVED) return null
        return when (pointer.kind) {
            Kind.SOURCE -> workspace.references.singleOrNull { it.id == pointer.id }?.url
            Kind.ASSET -> workspace.assets.singleOrNull { it.id == pointer.id }?.location
            else -> null
        }
    }
}
