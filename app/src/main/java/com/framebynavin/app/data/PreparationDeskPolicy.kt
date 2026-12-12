package com.framebynavin.app.data

/** D33 read-only projection. Never changes a project, journal or workflow position. */
internal object PreparationDeskPolicy {
    data class Counts(val todo: Int, val done: Int, val skipped: Int) {
        val total: Int get() = todo + done + skipped
    }
    data class StageContext(val key: ResearchDeskPolicy.StageKey, val stage: WorkflowStage,
        val work: CreatorStageWork?, val ambiguous: Boolean, val preparationFocus: Boolean)
    enum class LinkState { RESOLVED, MISSING, AMBIGUOUS, UNSUPPORTED }

    fun counts(statuses: List<CreatorChecklistStatus>) = Counts(
        statuses.count { it == CreatorChecklistStatus.TODO },
        statuses.count { it == CreatorChecklistStatus.DONE },
        statuses.count { it == CreatorChecklistStatus.SKIPPED },
    )

    private fun focus(template: String): Set<String> = when {
        template in setOf("v150_film_analysis", "v150_film_essay", "v150_film_deep_dive", "v150_film_explainer") -> setOf("structure")
        template == "v150_film_review" -> setOf("spoiler_plan")
        template == "v150_film_highlights" -> setOf("select", "sequence")
        template == "v150_gaming_gameplay" -> setOf("session_plan")
        template == "v150_gaming_guide" -> setOf("steps")
        template in setOf("v150_tech_review", "v150_tech_comparison", "v150_tech_benchmark") -> setOf("test_plan", "setup")
        template.startsWith("v150_teach_") -> setOf("prerequisites", "example")
        template == "v150_music_original" -> setOf("arrange")
        template == "v150_music_performance" -> setOf("rehearse", "setup")
        template in setOf("v150_podcast", "podcast_episode", "creator_newsletter", "creator_article", "linkedin_article") -> setOf("outline")
        template == "v150_food_recipe" -> setOf("ingredients", "method", "shot_plan")
        template == "v150_travel_vlog" -> setOf("trip_plan", "locations", "shot_plan")
        template == "v150_travel_guide" -> setOf("route")
        template == "v150_lifestyle_story" -> setOf("plan")
        template == "v150_fitness" -> setOf("safety", "plan")
        template.startsWith("v150_business_") -> setOf("framework")
        template.startsWith("v150_review_") -> setOf("criteria")
        template == "youtube_cinematic_moment" -> setOf("select")
        else -> emptySet()
    }

    private fun related(template: String): Set<String> = when {
        template in setOf("v150_film_analysis", "v150_film_essay", "v150_film_deep_dive", "v150_film_explainer") -> setOf("thesis", "research", "scene_evidence", "script", "voice")
        template == "v150_film_review" -> setOf("watch_notes", "verdict", "evidence", "script")
        template == "v150_film_highlights" -> setOf("source")
        template == "v150_gaming_gameplay" -> setOf("capture")
        template == "v150_gaming_guide" -> setOf("problem", "test", "proof", "script")
        template in setOf("v150_tech_review", "v150_tech_comparison", "v150_tech_benchmark") -> setOf("evidence", "verdict", "capture")
        template.startsWith("v150_teach_") -> setOf("learning_goal", "outline", "record")
        template.startsWith("v150_report_") -> setOf("sources", "verify", "known_unknown", "context", "script")
        template == "v150_music_original" -> setOf("concept", "write", "record")
        template == "v150_music_performance" -> setOf("select", "record")
        template == "v150_podcast" -> setOf("promise", "research", "record")
        template == "podcast_episode" -> setOf("idea", "research", "record")
        template == "v150_food_recipe" -> setOf("capture")
        template == "v150_travel_vlog" -> setOf("capture")
        template == "v150_travel_guide" -> setOf("audience", "research", "capture", "script")
        template == "v150_creative_process" -> setOf("brief", "references", "create")
        template == "v150_lifestyle_story" -> setOf("intent", "capture")
        template == "v150_fitness" -> setOf("outcome", "demo")
        template.startsWith("v150_business_") -> setOf("question", "evidence", "draft", "proof")
        template.startsWith("v150_review_") -> setOf("test", "evidence", "verdict", "script")
        template == "youtube_longform" -> setOf("idea", "research", "script", "voice")
        template in setOf("creator_newsletter", "creator_article", "linkedin_article") -> setOf("idea", "angle", "research", "draft")
        else -> emptySet()
    }

    fun stages(task: CreatorTask): List<StageContext> {
        val template = CreatorWorkflowEngine.templateFor(task)
        val focus = focus(template.id)
        val related = related(template.id)
        return template.stages.filter { it.id in focus || it.id in related }.map { stage ->
            val key = ResearchDeskPolicy.StageKey(template.id, stage.id)
            val records = task.workspace.stageWork.filter { it.workflowTemplateId == key.templateId && it.stageId == key.stageId }
            StageContext(key, stage, records.singleOrNull(), records.size > 1, stage.id in focus)
        }
    }

    fun historical(task: CreatorTask): List<CreatorStageWork> {
        val template = CreatorWorkflowEngine.templateFor(task)
        return task.workspace.stageWork.filter { work ->
            work.workflowTemplateId != template.id || template.stages.none { it.id == work.stageId }
        }
    }

    fun sourceState(workspace: CreatorContentWorkspace, id: String): LinkState {
        if (id.isBlank()) return LinkState.MISSING
        val matches = workspace.references.filter { it.id == id }
        return when {
            matches.isEmpty() -> LinkState.MISSING
            matches.size > 1 -> LinkState.AMBIGUOUS
            !CreatorWorkspaceLinkRules.isWebUrl(matches.single().url) -> LinkState.UNSUPPORTED
            else -> LinkState.RESOLVED
        }
    }

    fun assetState(workspace: CreatorContentWorkspace, id: String): LinkState {
        if (id.isBlank()) return LinkState.MISSING
        val matches = workspace.assets.filter { it.id == id }
        return when {
            matches.isEmpty() -> LinkState.MISSING
            matches.size > 1 -> LinkState.AMBIGUOUS
            !CreatorWorkspaceLinkRules.isAssetLocation(matches.single().location) -> LinkState.UNSUPPORTED
            else -> LinkState.RESOLVED
        }
    }
}
