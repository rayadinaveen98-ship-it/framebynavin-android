package com.framebynavin.app.data

/** Read-only projection of saved project records for Script Studio.
 * No duplicated evidence, inferred links or changes to the working draft.
 */
internal object WritingContextPolicy {
    data class LinkedObservation(
        val record: ResearchDeskPolicy.Observation,
        val ownerLabel: String,
        val source: CreatorProjectReference?,
        val material: CreatorProjectAsset?,
        val identityAvailable: Boolean,
    )

    fun brief(task: CreatorTask): List<CreatorPlanBriefField> {
        val w = task.workspace
        val guidance = AdaptiveCreativeBrief.forTask(task)
        return listOf(
            CreatorPlanBriefField(guidance.intention.label, w.promise),
            CreatorPlanBriefField(guidance.audience.label, w.audience),
            CreatorPlanBriefField(guidance.context.label, w.viewerProblem),
            CreatorPlanBriefField(guidance.approach.label, w.angle),
            CreatorPlanBriefField("Objective", w.objective),
            CreatorPlanBriefField("Success criteria", w.successCriteria),
            CreatorPlanBriefField("Constraints", w.constraints),
        ).filter { it.value.isNotBlank() }
    }

    fun observations(task: CreatorTask, draftBeats: List<CreatorScriptBeat>, beatId: String): List<LinkedObservation> {
        if (beatId.isBlank() || draftBeats.count { it.id == beatId } != 1) return emptyList()
        // A new draft section must not inherit a deleted/historical beat pointer.
        if (task.workspace.scriptStudio?.beats.orEmpty().count { it.id == beatId } != 1) return emptyList()
        val template = CreatorWorkflowEngine.templateFor(task)
        val w = task.workspace
        return ResearchDeskPolicy.observations(task).filter { it.evidence.scriptBeatId == beatId }.map { record ->
            val e = record.evidence
            LinkedObservation(
                record = record,
                ownerLabel = if (record.stageAvailable)
                    template.stages.firstOrNull { it.id == record.owner.stageId }?.label.orEmpty()
                else "Historical stage",
                source = source(w, e.referenceId),
                material = material(w, e.assetId),
                identityAvailable = ResearchDeskPolicy.findObservation(task, record.owner, e.id) != null,
            )
        }
    }

    fun source(workspace: CreatorContentWorkspace, id: String): CreatorProjectReference? =
        id.takeIf { it.isNotBlank() }?.let { key -> workspace.references.singleOrNull { it.id == key } }

    fun material(workspace: CreatorContentWorkspace, id: String): CreatorProjectAsset? =
        id.takeIf { it.isNotBlank() }?.let { key -> workspace.assets.singleOrNull { it.id == key } }
}
