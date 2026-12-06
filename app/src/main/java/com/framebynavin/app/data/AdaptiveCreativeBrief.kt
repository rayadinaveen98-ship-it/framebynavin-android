package com.framebynavin.app.data

/** Presentation only. Canonical brief fields, revision and workflow identities never change. */
internal object AdaptiveCreativeBrief {
    data class Field(val label: String, val prompt: String)
    data class Guidance(
        val identity: String,
        val intention: Field,
        val audience: Field,
        val context: Field,
        val approach: Field,
    )

    fun forTask(task: CreatorTask): Guidance {
        val dna = task.contentDna.normalized()
        val type = ContentArchetypeRegistry.definition(dna.archetypeId)
        if (type == null) return Guidance(
            "General guidance",
            Field("Creative intention", "What do you want to make or express?"),
            Field("Audience (optional)", "Who might connect with this work?"),
            Field("Context", "What situation, need or inspiration led to this project?"),
            Field("Creative direction", "What approach feels right for this project?"),
        )
        val blueprint = CreatorContentBlueprintEngine.forDna(dna)
        val prompts = blueprint.workspacePrompts.associate { it.label to it.prompt }
        val intention = when (type.intent) {
            CreatorArchetypeIntent.REVIEW -> "Audience decision"
            CreatorArchetypeIntent.ANALYZE -> "Central thesis"
            CreatorArchetypeIntent.TEACH -> "Learning outcome"
            CreatorArchetypeIntent.EXPLAIN -> "Understanding to deliver"
            CreatorArchetypeIntent.REPORT -> "Story focus"
            CreatorArchetypeIntent.GUIDE -> "Practical outcome"
            CreatorArchetypeIntent.ENTERTAIN -> "Experience and goal"
            CreatorArchetypeIntent.DOCUMENT -> "Story intention"
            CreatorArchetypeIntent.PERFORM -> "Performance intention"
            CreatorArchetypeIntent.CREATE -> "Artistic intention"
            CreatorArchetypeIntent.CONVERSE -> "Conversation purpose"
            CreatorArchetypeIntent.PUBLISH -> "Creative intention"
        }
        val personalArt = type.intent == CreatorArchetypeIntent.CREATE || type.intent == CreatorArchetypeIntent.PERFORM
        return Guidance(
            listOf(blueprint.modeLabel.takeUnless { dna.creatorModeId.isBlank() }.orEmpty(), blueprint.archetypeLabel)
                .filter { it.isNotBlank() }.joinToString(" · "),
            Field(intention, prompts["Promise"] ?: "What should this project achieve?"),
            Field("Audience (optional)", if (personalArt) "Who might connect with this work, if anyone?"
                else prompts["Audience"] ?: "Who might benefit from this work?"),
            Field(if (type.intent == CreatorArchetypeIntent.TEACH) "Learner context" else "Context",
                prompts["Viewer problem"] ?: "What led to this project?"),
            Field("Creative direction", prompts["Angle"] ?: "What approach feels right?"),
        )
    }

    fun readOnly(task: CreatorTask): Boolean =
        task.status == TaskStatus.DONE || task.status == TaskStatus.SKIPPED || task.archivedAtMillis != 0L
}
