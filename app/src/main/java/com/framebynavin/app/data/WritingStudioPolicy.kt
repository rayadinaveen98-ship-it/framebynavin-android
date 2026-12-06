package com.framebynavin.app.data

/** Script-only, derived policy. No new persisted fields or independent script store. */
internal object WritingStudioPolicy {
    data class BeatUsage(val observations: Int, val owners: Set<ResearchDeskPolicy.StageKey>)
    data class Alternative(val text: String, val explicitlySelected: Boolean)
    /** Confirmation is scoped to the exact canonical record and base revisions.
     * The editor must issue it on explicit user action, never infer it from a recovered draft.
     */
    data class EditAuthorization(
        val projectId: String,
        val workspaceRevision: Long,
        val studioRevision: Long,
        val unlockedIds: Set<String> = emptySet(),
        val removedIds: Set<String> = emptySet(),
    )

    fun editable(task: CreatorTask): Boolean =
        task.archivedAtMillis == 0L && task.status != TaskStatus.DONE && task.status != TaskStatus.SKIPPED

    fun usage(workspace: CreatorContentWorkspace, beatId: String): BeatUsage {
        if (beatId.isBlank()) return BeatUsage(0, emptySet())
        val owners = linkedSetOf<ResearchDeskPolicy.StageKey>()
        var count = 0
        workspace.stageWork.forEach { work ->
            val matching = work.evidence.count { it.scriptBeatId == beatId }
            if (matching > 0) owners += ResearchDeskPolicy.StageKey(work.workflowTemplateId, work.stageId)
            count += matching
        }
        return BeatUsage(count, owners)
    }

    fun opening(studio: CreatorScriptStudio): Alternative = Alternative(
        studio.selectedHook(), studio.hooks.firstOrNull { it.selected }?.text?.isNotBlank() == true,
    )

    fun title(studio: CreatorScriptStudio): Alternative = Alternative(
        studio.selectedTitle(), studio.titles.firstOrNull { it.selected }?.text?.isNotBlank() == true,
    )

    fun hasContent(beat: CreatorScriptBeat): Boolean =
        listOf(beat.label, beat.purpose, beat.narration, beat.visualNotes,
            beat.bRollNotes, beat.onScreenText).any { it.isNotBlank() }

    fun editBeat(previous: CreatorScriptBeat, proposed: CreatorScriptBeat): CreatorScriptBeat {
        require(previous.id == proposed.id && previous.id.isNotBlank()) { "Section identity changed." }
        require(previous.status != CreatorScriptBeatStatus.LOCKED || previous == proposed) {
            "Unlock the section before editing."
        }
        val changed = previous.copy(status = proposed.status) != proposed
        return if (changed && previous.status == CreatorScriptBeatStatus.READY)
            proposed.copy(status = CreatorScriptBeatStatus.DRAFT)
        else proposed
    }

    /** Validate before lossy legacy normalization. This contract is ready for
     * the new editor integration, not a replacement for the transaction gate.
     */
    fun prepareSave(task: CreatorTask, draft: CreatorScriptStudio,
        authorization: EditAuthorization? = null): CreatorScriptStudio {
        require(editable(task)) { "This project's saved script is read only." }
        val saved = task.workspace.scriptStudio ?: CreatorScriptStudio(projectId = task.id)
        require(draft.projectId == task.id && saved.projectId == task.id) { "Wrong project script." }
        require(draft.revision == saved.revision) { "This script changed. Reopen the latest version." }
        fun unique(ids: List<String>) {
            require(ids.all { it.isNotBlank() } && ids.toSet().size == ids.size) {
                "Ambiguous script record identities. Original records were retained."
            }
        }
        listOf(saved, draft).forEach { studio ->
            unique(studio.beats.map { it.id })
            unique(studio.hooks.map { it.id })
            unique(studio.titles.map { it.id })
        }
        val scoped = authorization?.takeIf {
            it.projectId == task.id && it.workspaceRevision == task.workspace.revision &&
                it.studioRevision == saved.revision
        }
        val before = saved.beats.associateBy { it.id }
        val after = draft.beats.associateBy { it.id }
        saved.beats.forEach { old ->
            val next = after[old.id]
            if (next == null) require(old.id in scoped?.removedIds.orEmpty()) {
                "Confirm removal of this saved section."
            }
            if (old.status == CreatorScriptBeatStatus.LOCKED && next != old)
                require(old.id in scoped?.unlockedIds.orEmpty()) { "Confirm unlock of this saved section." }
        }
        draft.beats.forEach { beat ->
            require(hasContent(beat)) { "Give this section a label or content, or explicitly remove it." }
            if (beat.id !in before) require(usage(task.workspace, beat.id).observations == 0) {
                "A new section cannot reuse a historical observation pointer."
            }
        }
        val normalized = draft.normalized(projectId = task.id, revision = saved.revision + 1L)
        require(normalized.beats.map { it.id } == draft.beats.map { it.id }) {
            "A section would be lost during normalization. Review it first."
        }
        // Unchanged locked records must not be modified just by normalization.
        return normalized.copy(beats = normalized.beats.map { beat ->
            val original = before[beat.id]
            if (original?.status == CreatorScriptBeatStatus.LOCKED && after[beat.id] == original) original else beat
        })
    }
}
