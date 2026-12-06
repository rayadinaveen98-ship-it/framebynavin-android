package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class AdaptiveResearchGuidanceTest {
    private fun task(mode: String = "", type: String = "") = CreatorTask(
        id = "research", title = "Project", platform = "YouTube", contentType = "Long-form",
        dueLabel = "Later", contentDna = CreatorContentDna(creatorModeId = mode, archetypeId = type),
    )

    @Test fun legacyRemainsNeutral() {
        val legacy = task()
        assertEquals("Observation", AdaptiveResearchGuidance.forTask(legacy).observationLabel)
        assertTrue(legacy.contentDna.isEmpty)
    }

    @Test fun domainAndIntentProduceMeaningfullyDifferentPrompts() {
        val cases = listOf(
            Triple("film_entertainment", "analysis", "Scene or craft observation"),
            Triple("tech", "benchmark", "Test result or comparison"),
            Triple("education", "tutorial", "Teaching example or discovery"),
            Triple("gaming", "gameplay", "Gameplay observation"),
            Triple("music_audio", "original_work", "Listening note or musical discovery"),
            Triple("art_design", "process", "Visual or material discovery"),
            Triple("news_commentary", "news_update", "Reported claim or fact"),
            Triple("food", "recipe", "Recipe trial or discovery"),
            Triple("travel_outdoors", "guide", "Location or journey discovery"),
            Triple("health_fitness", "workout", "Technique or guidance observation"),
            Triple("business_career", "case_study", "Case or decision observation"),
            Triple("lifestyle", "story", "Personal observation or story moment"),
            Triple("other_hybrid", "article", "Observation"),
        )
        cases.forEach { (mode, type, expected) ->
            val guidance = AdaptiveResearchGuidance.forTask(task(mode, type))
            assertEquals("$mode/$type", expected, guidance.observationLabel)
            assertTrue(guidance.notesLabel.endsWith("(optional)"))
            assertTrue(guidance.locatorLabel.endsWith("(optional)"))
        }
    }

    @Test fun reportingAndTeachingIntentTakePrecedenceOverGamingMode() {
        assertEquals("Reported claim or fact", AdaptiveResearchGuidance.forTask(task("gaming", "news_update")).observationLabel)
        assertEquals("Teaching example or discovery", AdaptiveResearchGuidance.forTask(task("gaming", "tutorial")).observationLabel)
    }

    @Test fun guidanceOnlyOverridesRealRelevantStages() {
        val project = task("film_entertainment", "analysis")
        val stages = CreatorWorkflowEngine.templateFor(project).stages
        assertNotNull(AdaptiveResearchGuidance.forStage(project, stages.first { it.id == "scene_evidence" }))
        assertNull(AdaptiveResearchGuidance.forStage(project, stages.first { it.id == "published" }))
        assertNull(AdaptiveResearchGuidance.forStage(project, WorkflowStage("benchmarks", "Benchmarks", "Test")))
    }

    @Test fun musicCanResearchWithinExistingCompositionStages() {
        val project = task("music_audio", "original_work")
        val stages = CreatorWorkflowEngine.templateFor(project).stages
        assertEquals("Listening note or musical discovery",
            AdaptiveResearchGuidance.forStage(project, stages.first { it.id == "arrange" })?.observationLabel)
        assertNull(AdaptiveResearchGuidance.forStage(project, stages.first { it.id == "mix" }))
    }
}
