package com.framebynavin.app.data

/** Derived research navigation and usage; never a second persisted library. */
internal object ResearchDeskPolicy {
    data class StageKey(val templateId: String, val stageId: String)
    data class Usage(val stages: Set<StageKey>, val observationCount: Int)
    data class Observation(val owner: StageKey, val evidence: CreatorStageEvidence, val stageAvailable: Boolean)

    fun editable(task: CreatorTask): Boolean =
        task.archivedAtMillis == 0L && task.status != TaskStatus.DONE && task.status != TaskStatus.SKIPPED

    /** Direct research entry for closed projects never mounts the Plan editor. */
    fun savedCollection(task: CreatorTask, planSection: String): String? {
        if (editable(task)) return null
        return when (planSection) {
            "RESEARCH" -> "Sources"
            "ASSETS" -> "Materials"
            else -> null
        }
    }

    fun stageAvailable(task: CreatorTask, key: StageKey): Boolean {
        val template = CreatorWorkflowEngine.templateFor(task)
        return key.templateId == template.id && template.stages.any { it.id == key.stageId }
    }

    fun observations(task: CreatorTask): List<Observation> {
        val template = CreatorWorkflowEngine.templateFor(task)
        val stageIds = template.stages.map { it.id }.toSet()
        return task.workspace.stageWork.flatMap { work ->
            val key = StageKey(work.workflowTemplateId, work.stageId)
            work.evidence.map { Observation(key, it, key.templateId == template.id && key.stageId in stageIds) }
        }
    }

    fun sourceUsage(workspace: CreatorContentWorkspace, sourceId: String): Usage {
        if (sourceId.isBlank()) return Usage(emptySet(), 0)
        val stages = linkedSetOf<StageKey>()
        var count = 0
        workspace.stageWork.forEach { work ->
            val matches = work.evidence.count { it.referenceId == sourceId }
            if (matches > 0 || sourceId in work.linkedReferenceIds)
                stages += StageKey(work.workflowTemplateId, work.stageId)
            count += matches
        }
        return Usage(stages, count)
    }

    data class ObservationTarget(val owner: StageKey, val evidenceId: String = "")

    fun canOpenObservation(task: CreatorTask, target: ObservationTarget): Boolean {
        if (!editable(task) || !stageAvailable(task, target.owner)) return false
        val matching = task.workspace.stageWork.filter {
            it.workflowTemplateId == target.owner.templateId && it.stageId == target.owner.stageId
        }
        if (matching.size > 1) return false
        if (target.evidenceId.isBlank()) return true
        return findObservation(task, target.owner, target.evidenceId)?.stageAvailable == true
    }

    fun assetUsage(workspace: CreatorContentWorkspace, assetId: String): Usage {
        if (assetId.isBlank()) return Usage(emptySet(), 0)
        val stages = linkedSetOf<StageKey>()
        var count = 0
        workspace.stageWork.forEach { work ->
            val matches = work.evidence.count { it.assetId == assetId }
            if (matches > 0 || assetId in work.linkedAssetIds)
                stages += StageKey(work.workflowTemplateId, work.stageId)
            count += matches
        }
        return Usage(stages, count)
    }

    fun findObservation(task: CreatorTask, owner: StageKey, evidenceId: String): Observation? {
        if (evidenceId.isBlank()) return null
        val work = task.workspace.stageWork.singleOrNull {
            it.workflowTemplateId == owner.templateId && it.stageId == owner.stageId
        } ?: return null
        val evidence = work.evidence.singleOrNull { it.id == evidenceId } ?: return null
        return Observation(owner, evidence, stageAvailable(task, owner))
    }

    fun searchObservations(task: CreatorTask, query: String): List<Observation> {
        val needle = query.trim()
        val template = CreatorWorkflowEngine.templateFor(task)
        val stages = template.stages.associateBy { it.id }
        val all = observations(task)
        return if (needle.isEmpty()) all else all.filter { record ->
            val item = record.evidence
            val stageLabel = if (record.stageAvailable) stages[record.owner.stageId]?.label.orEmpty() else ""
            listOf(item.claim, item.notes, item.timecode, stageLabel, record.owner.stageId)
                .any { it.contains(needle, ignoreCase = true) }
        }
    }

    fun searchMaterials(assets: List<CreatorProjectAsset>, query: String): List<CreatorProjectAsset> {
        val needle = query.trim()
        return if (needle.isEmpty()) assets else assets.filter { asset ->
            listOf(asset.label, asset.kind.name, asset.notes, asset.location)
                .any { it.contains(needle, ignoreCase = true) }
        }
    }

    fun validNewSource(source: CreatorProjectReference): Boolean =
        source.id.isNotBlank() && CreatorWorkspaceLinkRules.isWebUrl(source.url)

    fun searchSources(sources: List<CreatorProjectReference>, query: String): List<CreatorProjectReference> {
        val needle = query.trim()
        return if (needle.isEmpty()) sources else sources.filter {
            it.label.contains(needle, ignoreCase = true) || it.url.contains(needle, ignoreCase = true)
        }
    }

    /** Do not silently drop old malformed records during unrelated Plan saves. */
    fun prepareSources(current: CreatorTask, proposed: List<CreatorProjectReference>): List<CreatorProjectReference> {
        val existing = current.workspace.references
        if (proposed == existing) return existing
        require(editable(current)) { "This project's saved sources are read only." }
        require(proposed.all { it.id.isNotBlank() } && proposed.map { it.id }.distinct().size == proposed.size) {
            "Sources have ambiguous identities. Review the original collection before saving."
        }
        require(existing.map { it.id }.distinct().size == existing.size) {
            "Existing source identities are ambiguous. Original records were retained."
        }
        val oldById = existing.associateBy { it.id }
        return proposed.map { candidate ->
            val old = oldById[candidate.id]
            if (candidate == old) candidate else {
                val normalized = candidate.copy(label = candidate.label.trim(), url = candidate.url.trim())
                require(validNewSource(normalized)) { "Enter a valid HTTP or HTTPS source link before saving." }
                normalized
            }
        }
    }

    /** A missing historical pointer may survive only on the exact evidence that owned it. */
    fun validateEvidenceLinks(workspace: CreatorContentWorkspace, previous: CreatorStageWork?, next: CreatorStageWork) {
        val oldById = previous?.evidence.orEmpty().associateBy { it.id }
        fun uniqueIds(ids: List<String>) = ids.groupingBy { it }.eachCount()
            .filter { (id, count) -> id.isNotBlank() && count == 1 }.keys
        val sourceIds = uniqueIds(workspace.references.map { it.id })
        val assetIds = uniqueIds(workspace.assets.map { it.id })
        val beatIds = uniqueIds(workspace.scriptStudio?.beats.orEmpty().map { it.id })
        fun checkLink(id: String, allowed: Set<String>, old: String?, label: String) {
            require(id.isBlank() || id in allowed || id == old) {
                "Observation references an unavailable or ambiguous $label. Keep its original link or choose saved project material."
            }
        }
        next.evidence.forEach { item ->
            val old = oldById[item.id]
            checkLink(item.referenceId, sourceIds, old?.referenceId, "source")
            checkLink(item.assetId, assetIds, old?.assetId, "asset")
            checkLink(item.scriptBeatId, beatIds, old?.scriptBeatId, "script beat")
        }
    }
}
