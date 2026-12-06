package com.framebynavin.app.data

/** Configuration edits must not silently migrate stable workflow/stage identities. */
internal object ProjectWorkflowEditPolicy {
    data class Result(
        val platform: String,
        val contentType: String,
        val contentDna: CreatorContentDna,
        val stageIndex: Int,
        val progress: Int,
        val templateChanged: Boolean,
    )

    // Effective profile hints are presentation defaults, not explicit stored identity.
    fun fromEditor(
        current: CreatorTask,
        initial: CreatorContentDna,
        mode: String,
        archetype: String,
        styles: Set<String>,
        platform: String,
        format: String,
    ): CreatorContentDna {
        val old = current.contentDna
        val modeChanged = mode != initial.creatorModeId
        val typeChanged = archetype != initial.archetypeId
        val stylesChanged = styles != initial.productionStyles
        val destinationChanged = platform != current.platform || format != current.contentType
        if (!modeChanged && !typeChanged && !stylesChanged && !destinationChanged) return old
        // Only changed dimensions become explicit. A style-only edit cannot specialize legacy work.
        return old.copy(
            creatorModeId = if (modeChanged) mode else old.creatorModeId,
            archetypeId = if (typeChanged) archetype else old.archetypeId,
            productionStyles = if (stylesChanged) styles else old.productionStyles,
            platform = if (destinationChanged) platform else old.platform,
            deliveryFormat = if (destinationChanged) format else old.deliveryFormat,
        ).normalized()
    }

    fun resolve(current: CreatorTask, platform: String, format: String, dna: CreatorContentDna): Result? {
        val sameDestination = platform == current.platform && format == current.contentType
        val proposedDna = if (sameDestination && dna == current.contentDna) current.contentDna
            else dna.normalized()
        val candidate = current.copy(platform = platform, contentType = format, contentDna = proposedDna)
        val before = CreatorWorkflowEngine.templateFor(current)
        val after = CreatorWorkflowEngine.templateFor(candidate)
        val changed = before.id != after.id || before.stages.map { it.id } != after.stages.map { it.id }
        if (!changed) return Result(platform, format, proposedDna,
            current.workflowStageIndex, current.progress, false)
        // No migration of a started project, historical records, or publication evidence.
        val pristine = current.status == TaskStatus.PLANNED &&
            CreatorWorkflowEngine.stageIndex(current) == 0 && current.progress == 0 &&
            current.workspace.isEmpty() && current.archivedAtMillis == 0L &&
            current.completedAtMillis == 0L && current.publishedAtMillis == 0L &&
            current.publishedUrl.isBlank() && !current.publicationIsLegacy &&
            current.checkpointStageId.isBlank() && current.acknowledgedCheckpointStageId.isBlank()
        return if (pristine) Result(platform, format, proposedDna, 0, 0, true) else null
    }
}
