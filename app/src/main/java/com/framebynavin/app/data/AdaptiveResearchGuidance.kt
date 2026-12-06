package com.framebynavin.app.data

/** Deterministic presentation guidance only; never creates evidence or verifies a claim. */
internal object AdaptiveResearchGuidance {
    data class Guidance(
        val heading: String,
        val prompt: String,
        val observationLabel: String,
        val notesLabel: String,
        val locatorLabel: String,
        val suggestions: List<String>,
    )

    private val neutral = Guidance(
        "Research and observations", "What did you discover, and how might it help this project?",
        "Observation", "Context or interpretation (optional)", "Timecode / version (optional)",
        listOf("Record a useful discovery", "Connect relevant saved material"),
    )

    fun forTask(task: CreatorTask): Guidance {
        val dna = task.contentDna.normalized()
        val type = ContentArchetypeRegistry.definition(dna.archetypeId) ?: return neutral
        val mode = dna.creatorModeId
        fun guide(heading: String, prompt: String, label: String, notes: String, locator: String,
            first: String, second: String) = Guidance(heading, prompt, label, "$notes (optional)",
                "$locator (optional)", listOf(first, second))

        // Intent takes priority over mode: a gaming news report is not a gameplay journal.
        return when {
            type.intent == CreatorArchetypeIntent.REPORT ||
                (mode == "news_commentary" && type.intent in setOf(CreatorArchetypeIntent.EXPLAIN, CreatorArchetypeIntent.ANALYZE)) ->
                guide("Source and verification notes", "Record what the source actually says. Separate confirmed details, attribution and remaining uncertainty.",
                    "Reported claim or fact", "Attribution, uncertainty or conflicting accounts", "Date / source location",
                    "Check the original statement", "Record what remains unknown")
            type.intent == CreatorArchetypeIntent.TEACH && mode != "food" ->
                guide("Learning references", "Collect examples and explanations that help the learner reach the intended outcome.",
                    "Teaching example or discovery", "Prerequisites, explanation or common mistakes", "Page / example / version",
                    "Check the explanation against a reliable reference", "Choose an example that demonstrates the outcome")
            mode == "tech" && type.intent == CreatorArchetypeIntent.REVIEW ->
                guide("Test and comparison notes", "Distinguish documented specifications, observed measurements and your interpretation.",
                    "Test result or comparison", "Test conditions, baseline and limitations", "Test run / version",
                    "Record repeatable test conditions", "Compare results against the same criteria")
            mode == "film_entertainment" && type.intent in setOf(CreatorArchetypeIntent.ANALYZE, CreatorArchetypeIntent.REVIEW) ->
                guide("Scene and craft observations", "Record the scene or craft choice, then explain how it supports your interpretation.",
                    "Scene or craft observation", "Interpretation and context", "Scene timecode / version",
                    "Identify a relevant scene", "Separate what is shown from interpretation")
            mode == "gaming" && type.intent in setOf(CreatorArchetypeIntent.GUIDE, CreatorArchetypeIntent.REVIEW, CreatorArchetypeIntent.ENTERTAIN) ->
                guide("Gameplay discoveries", "Capture mechanics, memorable moments or tested steps and the conditions that matter.",
                    "Gameplay observation", "Game conditions, steps or limitations", "Session timecode / patch",
                    "Record the relevant gameplay conditions", "Choose a useful example or moment")
            mode == "music_audio" && type.intent in setOf(CreatorArchetypeIntent.CREATE, CreatorArchetypeIntent.PERFORM, CreatorArchetypeIntent.ANALYZE) ->
                guide("Listening and creative references", "Explore mood, rhythm, instrumentation and arrangement without requiring factual proof for artistic choices.",
                    "Listening note or musical discovery", "Mood, arrangement or creative possibilities", "Track timecode / take",
                    "Identify a musical quality worth exploring", "Record your own creative response")
            mode == "art_design" && (type.intent in setOf(CreatorArchetypeIntent.CREATE, CreatorArchetypeIntent.PUBLISH, CreatorArchetypeIntent.ANALYZE) || type.id in setOf("process", "speed_process")) ->
                guide("Visual exploration", "Collect visual inspiration and note how it informs your own composition, materials or technique.",
                    "Visual or material discovery", "Composition, technique or creative direction", "Reference / iteration",
                    "Identify a visual quality worth exploring", "Record how your own work will differ")
            mode == "food" && (type.intent == CreatorArchetypeIntent.GUIDE || type.intent == CreatorArchetypeIntent.TEACH) ->
                guide("Recipe and trial notes", "Record ingredient choices, trial results and preparation details, including relevant safety limits.",
                    "Recipe trial or discovery", "Quantities, substitutions, timing or limitations", "Trial / recipe version",
                    "Record the conditions of a recipe trial", "Check relevant preparation and safety details")
            mode == "travel_outdoors" ->
                guide("Place and journey notes", "Distinguish firsthand experience from researched details. Note dates, access and practical limits.",
                    "Location or journey discovery", "Access, costs, date or practical constraints", "Visit date / location reference",
                    "Record when practical details were observed", "Check important access information")
            mode == "health_fitness" ->
                guide("Technique and context notes", "Record guidance, demonstration observations and suitability limits; do not treat personal results as universal evidence.",
                    "Technique or guidance observation", "Prerequisites, safety or limitations", "Reference / demonstration",
                    "Identify relevant audience limitations", "Check the basis for any factual claim")
            mode == "business_career" ->
                guide("Case and decision notes", "Collect relevant examples and distinguish observed outcomes from assumptions or generalizations.",
                    "Case or decision observation", "Conditions, evidence and limitations", "Report / date / example",
                    "Record the context of the case", "Check the basis for the conclusion")
            mode == "lifestyle" && type.intent == CreatorArchetypeIntent.DOCUMENT ->
                guide("Experience and story notes", "Capture meaningful personal details while respecting privacy and other people's boundaries.",
                    "Personal observation or story moment", "Context, feeling or privacy boundaries", "Moment / date",
                    "Identify a meaningful story moment", "Review privacy boundaries")
            type.intent in setOf(CreatorArchetypeIntent.CREATE, CreatorArchetypeIntent.PERFORM) ->
                guide("Creative references", "Capture inspiration and possibilities without forcing a factual claim or audience target.",
                    "Creative discovery", "Inspiration or creative direction", "Reference / iteration",
                    "Collect a useful creative reference", "Record your own response")
            type.intent in setOf(CreatorArchetypeIntent.REVIEW, CreatorArchetypeIntent.ANALYZE) ->
                guide("Evidence and interpretation", "Record relevant examples and distinguish observations from your conclusions.",
                    "Example or observation", "Context, interpretation or limitations", "Reference / version",
                    "Record a specific example", "Check what supports your conclusion")
            else -> neutral
        }
    }

    /** Only actual stages where research guidance is appropriate receive the override. */
    fun forStage(task: CreatorTask, stage: WorkflowStage): Guidance? {
        val template = CreatorWorkflowEngine.templateFor(task)
        if (template.stages.none { it.id == stage.id }) return null
        val dna = task.contentDna.normalized()
        val common = setOf("research", "evidence", "scene_evidence", "proof", "test", "benchmarks",
            "test_plan", "verify", "sources", "source", "context", "known_unknown", "references", "watch_notes")
        val extra = when (dna.creatorModeId) {
            "education" -> setOf("prerequisites", "example")
            "music_audio" -> if (dna.archetypeId == "original_work") setOf("concept", "write", "arrange") else emptySet()
            "art_design" -> setOf("create")
            "food" -> setOf("ingredients", "method")
            "travel_outdoors" -> setOf("locations")
            "health_fitness" -> setOf("safety", "demo")
            else -> emptySet()
        }
        return if (stage.id in common || stage.id in extra) forTask(task) else null
    }
}
