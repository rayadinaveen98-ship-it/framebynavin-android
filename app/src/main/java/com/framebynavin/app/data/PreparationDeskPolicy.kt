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

    /** Only actual preparation-focus stages may be edited from this route.
     * Related and historical records remain saved context, not alternate editors. */
    fun canEditStage(task: CreatorTask, key: ResearchDeskPolicy.StageKey): Boolean =
        !AdaptiveCreativeBrief.readOnly(task) &&
            stages(task).count { it.key == key && it.preparationFocus && !it.ambiguous } == 1

    data class Guidance(val heading: String, val prompt: String, val tasks: List<String>)

    fun guidance(task: CreatorTask, key: ResearchDeskPolicy.StageKey): Guidance? {
        if (!canEditStage(task, key)) return null
        return when (key.stageId) {
            "structure" -> Guidance("Argument preparation", "Order the claims and examples before writing or recording.", listOf("Outline the argument and evidence order", "Identify gaps in the planned sequence"))
            "spoiler_plan" -> Guidance("Spoiler boundaries", "Decide which examples can be discussed without revealing the story.", listOf("Mark spoiler boundaries", "Prepare a clear spoiler warning"))
            "select", "sequence" -> Guidance("Selection and sequence", "Plan usable material, order and transitions before the cut.", listOf("Review material usage permissions", "Identify essential moments and sequence"))
            "session_plan" -> Guidance("Session preparation", "Set the objective, capture settings and moments worth recording.", listOf("Confirm session objective", "Check capture and audio settings"))
            "steps" -> Guidance("Guide preparation", "Order the verified steps and decide what proof each needs.", listOf("Outline verified steps", "Plan supporting demonstrations"))
            "test_plan", "setup" -> if (key.templateId == "v150_music_performance")
                Guidance("Performance setup", "Prepare monitoring, sound and performance conditions.", listOf("Check monitoring and levels", "Confirm the performance setup"))
                else Guidance("Test preparation", "Define the baseline, conditions and repeatable measurement method.", listOf("Record comparison baseline", "Prepare repeatable test conditions"))
            "prerequisites", "example" -> Guidance("Lesson preparation", "Identify what learners need and examples that demonstrate the outcome.", listOf("Check learner prerequisites", "Prepare a worked example"))
            "arrange" -> Guidance("Arrangement desk", "Plan musical structure, instrumentation and dynamics before recording.", listOf("Outline arrangement sections", "Confirm instruments or sound sources"))
            "rehearse" -> Guidance("Rehearsal plan", "Identify difficult passages, timing and performance choices.", listOf("Identify rehearsal priorities", "Check timing and transitions"))
            "outline" -> if (key.templateId in setOf("v150_podcast", "podcast_episode"))
                Guidance("Run of show", "Plan episode segments, prompts and transitions.", listOf("Prepare conversation prompts", "Outline opening and closing"))
                else Guidance("Editorial outline", "Order the written argument, examples and supporting references.", listOf("Prepare section order", "Identify missing supporting references"))
            "ingredients", "method" -> Guidance("Recipe preparation", "Confirm quantities, tools, sequence and relevant safety conditions.", listOf("Confirm ingredient quantities", "Review method and timings"))
            "shot_plan" -> Guidance("Capture preparation", "Identify the essential shots before capture, not completed takes.", listOf("Plan essential shots", "Check capture constraints"))
            "trip_plan", "locations", "route" -> Guidance("Route and location plan", "Confirm access, practical constraints and essential locations.", listOf("Review route and access", "Check applicable location permissions"))
            "safety", "plan" -> if (key.templateId == "v150_fitness")
                Guidance("Demonstration preparation", "Review suitability, technique, limitations and safe demonstration conditions.", listOf("Review suitability and limitations", "Prepare demonstration space"))
                else Guidance("Story preparation", "Identify key moments and practical constraints without forcing a script.", listOf("Identify essential story moments", "Review privacy and availability"))
            "framework", "criteria" -> Guidance("Evaluation preparation", "Define the evidence, comparison criteria and assumptions before drawing conclusions.", listOf("Define evaluation criteria", "Identify evidence still needed"))
            else -> null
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
