package com.framebynavin.app.data

import java.util.Locale
import java.util.UUID

/** Optional preparation suggestions and validation for the existing Plan-owned checklist. */
internal object PreparationTaskPolicy {
    private fun key(title: String) = title.trim().lowercase(Locale.ROOT)

    fun suggestions(task: CreatorTask): List<String> {
        val dna = task.contentDna.normalized()
        val type = ContentArchetypeRegistry.definition(dna.archetypeId)
        val written = dna.deliveryFormat.lowercase(Locale.ROOT) in setOf("article", "newsletter")
        val neutral = listOf("Review creative constraints", "Identify required materials", "Identify outstanding checks")
        if (dna.inferredFromLegacy || type == null || dna.creatorModeId.isBlank()) {
            return if (written) listOf("Organize supporting references", "Prepare examples", "Review editorial constraints") else neutral
        }
        if (written) return when (type.intent) {
            CreatorArchetypeIntent.REPORT -> listOf("Check primary sources", "Prepare attribution", "Identify unresolved claims")
            CreatorArchetypeIntent.TEACH -> listOf("Review learner prerequisites", "Prepare written examples", "Organize supporting references")
            else -> listOf("Organize supporting references", "Prepare examples", "Review editorial constraints")
        }
        return when {
            type.intent == CreatorArchetypeIntent.REPORT -> listOf("Check primary sources", "Prepare attribution", "Identify unresolved claims")
            type.id == "podcast" -> listOf("Prepare conversation prompts", "Review episode flow", "Check guest consent if applicable", "Check audio setup")
            type.intent == CreatorArchetypeIntent.TEACH && dna.creatorModeId != "food" -> listOf("Review learner prerequisites", "Prepare examples", "Organize demonstration materials")
            dna.creatorModeId == "film_entertainment" -> listOf("Identify essential scene examples", "Review material usage permissions", "Organize supporting references")
            dna.creatorModeId == "gaming" -> listOf("Define session objective", "Review game settings", "Identify essential gameplay moments")
            dna.creatorModeId == "tech" -> listOf("Define test baseline", "Prepare repeatable test conditions", "Organize demonstration materials")
            dna.creatorModeId == "music_audio" -> listOf("Review arrangement", "Prepare instruments or sound sources", "Check listening or recording environment")
            dna.creatorModeId == "art_design" -> listOf("Choose materials", "Explore composition", "Prepare creative workspace")
            dna.creatorModeId == "food" -> listOf("Confirm ingredients and quantities", "Prepare cooking tools", "Review cooking sequence")
            dna.creatorModeId == "travel_outdoors" -> listOf("Review route and access", "Check relevant permissions", "Identify essential locations")
            dna.creatorModeId == "health_fitness" -> listOf("Review suitability and limitations", "Prepare demonstration space", "Review technique and sequence")
            dna.creatorModeId == "business_career" -> listOf("Organize case evidence", "Review data and assumptions", "Prepare practical examples")
            dna.creatorModeId == "lifestyle" -> listOf("Identify key moments", "Review availability", "Review privacy choices")
            else -> neutral
        }
    }

    fun available(task: CreatorTask, existing: List<CreatorChecklistItem>): List<String> {
        val keys = existing.map { key(it.title) }.toSet()
        return suggestions(task).distinctBy(::key).filterNot { key(it) in keys }
    }

    /** Re-evaluate at insertion time. A suggestion is not a saved task until Plan commits. */
    fun insert(task: CreatorTask, existing: List<CreatorChecklistItem>, selected: Set<String>): List<CreatorChecklistItem> {
        require(!AdaptiveCreativeBrief.readOnly(task)) { "This project is read only." }
        val selectedKeys = selected.map(::key).toSet()
        val additions = available(task, existing).filter { key(it) in selectedKeys }
            .map { CreatorChecklistItem(id = UUID.randomUUID().toString(), title = it) }
        return existing + additions
    }

    /** Compare only fields owned by Plan, not missing non-Plan records in
     * the journal codec. A task-only route must never discard a mixed draft. */
    fun taskOnly(current: CreatorContentWorkspace, draft: CreatorContentWorkspace): Boolean =
        current.revision == draft.revision &&
            current.audience == draft.audience && current.viewerProblem == draft.viewerProblem &&
            current.promise == draft.promise && current.angle == draft.angle &&
            current.objective == draft.objective && current.successCriteria == draft.successCriteria &&
            current.constraints == draft.constraints && current.references == draft.references &&
            current.assets == draft.assets && current.deliverables == draft.deliverables &&
            current.learnings == draft.learnings

    fun commitTasks(current: CreatorTask, draft: CreatorContentWorkspace): CreatorTask {
        require(!AdaptiveCreativeBrief.readOnly(current)) { "This project is read only." }
        require(taskOnly(current.workspace, draft)) { "This Plan draft also contains other changes. Open full Plan to review them." }
        val tasks = prepare(current, draft.checklist)
        if (tasks == current.workspace.checklist) return current
        return current.copy(workspace = current.workspace.copy(
            revision = current.workspace.revision + 1L, checklist = tasks,
        ))
    }

    /** Validate before the legacy normalizer can silently drop records. Unchanged
     * historical records are not rewritten here; decoded invalid IDs are blocked
     * on edits, and raw codec limitations remain outside this policy. */
    fun prepare(current: CreatorTask, proposed: List<CreatorChecklistItem>): List<CreatorChecklistItem> {
        val previous = current.workspace.checklist
        if (previous == proposed) return previous
        require(!AdaptiveCreativeBrief.readOnly(current)) { "This project is read only." }
        require(previous.all { it.id.isNotBlank() } && previous.distinctBy { it.id }.size == previous.size) {
            "Existing task identities are ambiguous. Preserve the saved tasks and review recovery first."
        }
        require(proposed.all { it.id.isNotBlank() && it.id == it.id.trim() } && proposed.distinctBy { it.id }.size == proposed.size) {
            "Task identities must be unique and nonblank."
        }
        require(proposed.all { it.title.isNotBlank() }) { "Give every task a title or explicitly remove it." }
        val byId = previous.associateBy { it.id }
        return proposed.map { item -> if (byId[item.id] == item) item else item.copy(title = item.title.trim()) }
    }
}
