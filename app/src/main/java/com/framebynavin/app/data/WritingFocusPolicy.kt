package com.framebynavin.app.data

/** Presentation guidance only: existing beat fields retain their canonical meaning. */
internal object WritingFocusPolicy {
    data class Guidance(
        val primaryLabel: String,
        val prompt: String,
        val visualLabel: String = "Visual notes",
        val cueLabel: String = "Supporting cues",
        val emphasizeDirection: Boolean = false,
    )

    fun guidance(task: CreatorTask): Guidance {
        val dna = task.contentDna.normalized()
        val type = ContentArchetypeRegistry.definition(dna.archetypeId)
        val mode = dna.creatorModeId
        val written = dna.deliveryFormat.lowercase() in setOf("article", "newsletter")
        if (written) return Guidance("Draft body", when (type?.intent) {
            CreatorArchetypeIntent.REPORT -> "Separate attributed information from interpretation and uncertainty."
            CreatorArchetypeIntent.TEACH -> "Explain one idea clearly, with a useful written example."
            else -> "Develop the written section in your own voice."
        }, "Illustration or layout notes", "Editorial notes")
        if (type == null || mode.isBlank()) return Guidance("Primary text (optional)",
            "Write the section, or leave it empty and use supporting direction.")
        return when {
            type.intent == CreatorArchetypeIntent.REPORT -> Guidance("Story text",
                "Separate attributed information from interpretation and uncertainty.", "Visual context", "Attribution and context cues")
            type.id == "podcast" -> Guidance("Talking points", "Develop questions, discussion points or a spoken passage.",
                "Optional visual notes", "Guest and transition cues")
            type.intent == CreatorArchetypeIntent.TEACH -> Guidance("Lesson explanation",
                "Explain one idea clearly, with a useful example or demonstration.", "Demonstration notes", "Examples and teaching cues")
            mode == "music_audio" && type.intent == CreatorArchetypeIntent.CREATE -> Guidance("Lyrics or spoken text (optional)",
                "Instrumental work does not need lyrics. Use the intention and supporting cues for musical direction.",
                "Visual or artwork notes", "Arrangement and performance cues", true)
            mode == "art_design" -> Guidance("Process description (optional)",
                "Describe the creative process if useful. Visual work does not require narration.",
                "Composition and visual direction", "Material and technique cues", true)
            mode == "film_entertainment" -> Guidance("Narration (optional)",
                "Develop the argument, story or spoken passage around the section purpose.",
                "Shot and visual direction", "B-roll and insert cues")
            mode == "gaming" -> Guidance("Commentary (optional)", "Explain useful moments, steps or reactions.",
                "Gameplay footage notes", "Session and capture cues")
            mode == "tech" -> Guidance("Review or explanation text", "Connect the reasoning to observations and limitations.",
                "Demo and visual notes", "Test conditions and supporting cues")
            mode == "food" -> Guidance("Recipe explanation", "Develop practical steps, quantities or tips.",
                "Preparation and capture notes", "Ingredients and technique cues")
            mode == "health_fitness" -> Guidance("Training guidance", "Explain the movement, intended audience and limitations.",
                "Demonstration notes", "Technique and suitability cues")
            mode == "travel_outdoors" -> Guidance("Guide content", "Develop the experience, context or practical information.",
                "Location and visual notes", "Access and route cues")
            mode == "business_career" -> Guidance("Case explanation", "Develop the decision, reasoning and practical takeaway.",
                "Example and visual notes", "Evidence and limitation cues")
            mode == "lifestyle" -> Guidance("Story text (optional)", "Describe meaningful moments and your perspective.",
                "Visual notes", "Experience and privacy cues")
            else -> Guidance("Primary text (optional)", "Develop the section or use its supporting notes.")
        }
    }

    /** Never route to ambiguous or blank IDs; a missing selection falls back
     * to the first unambiguous existing section, not a newly created record. */
    fun selectedId(beats: List<CreatorScriptBeat>, requested: String): String {
        val valid = beats.filter { it.id.isNotBlank() && beats.count { other -> other.id == it.id } == 1 }
        return valid.firstOrNull { it.id == requested }?.id ?: valid.firstOrNull()?.id.orEmpty()
    }

    fun adjacentId(beats: List<CreatorScriptBeat>, selected: String, delta: Int): String? {
        if (delta != -1 && delta != 1) return null
        val valid = beats.filter { it.id.isNotBlank() && beats.count { other -> other.id == it.id } == 1 }
        val index = valid.indexOfFirst { it.id == selected }
        return if (index < 0) null else valid.getOrNull(index + delta)?.id
    }
}
