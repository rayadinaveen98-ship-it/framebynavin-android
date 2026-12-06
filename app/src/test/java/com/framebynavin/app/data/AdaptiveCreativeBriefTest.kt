package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class AdaptiveCreativeBriefTest {
    private fun task(mode: String = "", type: String = "") = CreatorTask(
        id = "brief", title = "Project", platform = "YouTube", contentType = "Long-form", dueLabel = "Later",
        contentDna = CreatorContentDna(creatorModeId = mode, archetypeId = type),
    )

    @Test fun legacyGuidanceStaysNeutral() {
        val original = task()
        val guidance = AdaptiveCreativeBrief.forTask(original)
        assertEquals("General guidance", guidance.identity)
        assertEquals("Creative intention", guidance.intention.label)
        assertTrue(original.contentDna.isEmpty)
    }

    @Test fun explicitIntentChangesPresentationNotStoredFields() {
        val original = task("education", "tutorial").copy(workspace = CreatorContentWorkspace(promise = "Teach fractions"))
        val lesson = AdaptiveCreativeBrief.forTask(original)
        assertEquals("Learning outcome", lesson.intention.label)
        assertEquals("Learner context", lesson.context.label)
        assertEquals("Teach fractions", original.workspace.promise)
        assertEquals("Audience decision", AdaptiveCreativeBrief.forTask(task("tech", "review")).intention.label)
        assertEquals("Central thesis", AdaptiveCreativeBrief.forTask(task("film_entertainment", "analysis")).intention.label)
    }

    @Test fun originalWorkHasOptionalAudience() {
        val guidance = AdaptiveCreativeBrief.forTask(task("music_audio", "original_work"))
        assertEquals("Artistic intention", guidance.intention.label)
        assertTrue(guidance.audience.label.contains("optional"))
        assertTrue(guidance.audience.prompt.contains("if anyone"))
    }

    @Test fun everyRegisteredArchetypeProducesGuidance() {
        ContentArchetypeRegistry.definitions.forEach { type ->
            val guidance = AdaptiveCreativeBrief.forTask(task("other_hybrid", type.id))
            assertTrue(guidance.intention.label.isNotBlank())
            assertTrue(guidance.intention.prompt.isNotBlank())
            assertTrue(guidance.context.prompt.isNotBlank())
            assertTrue(guidance.approach.prompt.isNotBlank())
        }
    }

    @Test fun savedProjectReadOnlyPolicy() {
        val original = task()
        assertFalse(AdaptiveCreativeBrief.readOnly(original))
        assertTrue(AdaptiveCreativeBrief.readOnly(original.copy(status = TaskStatus.DONE)))
        assertTrue(AdaptiveCreativeBrief.readOnly(original.copy(status = TaskStatus.SKIPPED)))
        assertTrue(AdaptiveCreativeBrief.readOnly(original.copy(archivedAtMillis = 1L)))
    }
}
