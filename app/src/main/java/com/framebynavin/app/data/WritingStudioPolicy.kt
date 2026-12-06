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

    data class StartingSection(val label: String, val purpose: String)
    data class PendingConfirmations(val unlocked: Set<String>, val removed: Set<String>)

    fun pendingConfirmations(saved: CreatorScriptStudio, draft: CreatorScriptStudio,
        authorization: EditAuthorization): PendingConfirmations {
        val after = draft.beats.associateBy { it.id }
        return PendingConfirmations(
            saved.beats.filter { it.status == CreatorScriptBeatStatus.LOCKED && after[it.id] != it }
                .map { it.id }.toSet() - authorization.unlockedIds,
            saved.beats.filter { it.id !in after }.map { it.id }.toSet() - authorization.removedIds,
        )
    }

    fun starterSections(task: CreatorTask): List<StartingSection> {
        val dna = task.contentDna.normalized()
        val type = ContentArchetypeRegistry.definition(dna.archetypeId)
        val mode = dna.creatorModeId
        fun sections(vararg entries: Pair<String, String>) = entries.map { StartingSection(it.first, it.second) }
        if (mode.isBlank() || type == null) return sections(
            "Opening" to "Introduce the idea or intention.", "Development" to "Develop the main content.",
            "Conclusion" to "Bring the work to a useful close.")
        return when {
            type.intent == CreatorArchetypeIntent.REPORT -> sections(
                "Lead" to "State the important development.", "Attributed information" to "Identify the source of each claim.",
                "Context" to "Explain why it matters.", "Uncertainty" to "Separate what remains unknown.")
            type.id == "podcast" -> sections(
                "Opening" to "Introduce the episode.", "Discussion" to "Organize topics or guest questions.",
                "Transitions" to "Connect the conversation.", "Closing" to "Wrap up naturally.")
            type.intent == CreatorArchetypeIntent.TEACH -> sections(
                "Learning outcome" to "Identify what the learner should understand.",
                "Explanation" to "Develop the concept.", "Example" to "Demonstrate it.",
                "Practice" to "Offer a useful learning check.")
            mode == "music_audio" && type.intent == CreatorArchetypeIntent.CREATE -> sections(
                "Opening motif" to "Set the musical intention.", "Development" to "Explore form and texture.",
                "Transition" to "Consider dynamics or contrast.", "Resolution" to "Choose how the piece closes.")
            mode == "art_design" -> sections(
                "Creative intention" to "Establish the visual direction.", "Composition" to "Explore form and arrangement.",
                "Process" to "Record materials and technique.", "Presentation" to "Plan the final presentation.")
            mode == "film_entertainment" && type.intent == CreatorArchetypeIntent.ANALYZE -> sections(
                "Central thesis" to "Establish the interpretation.", "Scene evidence" to "Develop specific examples.",
                "Interpretation" to "Explain their significance.", "Conclusion" to "Return to the central argument.")
            mode == "tech" && type.intent == CreatorArchetypeIntent.REVIEW -> sections(
                "Criteria" to "Define what matters.", "Testing" to "Describe test conditions.",
                "Findings" to "Present observations.", "Verdict" to "Explain the trade-offs.")
            mode == "gaming" -> sections(
                "Session goal" to "Set up the gameplay context.", "Key moments" to "Identify useful footage or steps.",
                "Commentary" to "Add explanation where it helps.", "Closing" to "Summarize the result.")
            mode == "food" -> sections(
                "Preparation" to "Establish ingredients and context.", "Method" to "Organize the steps.",
                "Result" to "Describe the outcome.", "Tips" to "Record practical limitations.")
            mode == "health_fitness" -> sections(
                "Audience scope" to "State relevant prerequisites.", "Technique" to "Explain or demonstrate the movement.",
                "Instructions" to "Organize the guidance.", "Modifications" to "Note suitability and limitations.")
            mode == "travel_outdoors" -> sections(
                "Place" to "Introduce the destination.", "Journey" to "Provide relevant context.",
                "Experience" to "Describe firsthand details.", "Practical advice" to "Record access and constraints.")
            mode == "business_career" -> sections(
                "Situation" to "Define the case.", "Decision" to "Explain the approach.",
                "Outcome" to "Separate observations from assumptions.", "Takeaway" to "State the practical implications.")
            mode == "lifestyle" -> sections(
                "Opening moment" to "Introduce the experience.", "Development" to "Organize meaningful moments.",
                "Reflection" to "Describe what the experience meant.")
            type.intent == CreatorArchetypeIntent.REVIEW || type.intent == CreatorArchetypeIntent.ANALYZE -> sections(
                "Question" to "Introduce the subject.", "Examples" to "Develop relevant observations.",
                "Interpretation" to "Explain the reasoning.", "Conclusion" to "Summarize the result.")
            else -> sections("Opening" to "Introduce the idea or intention.",
                "Development" to "Develop the main content.", "Conclusion" to "Bring the work to a useful close.")
        }
    }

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
