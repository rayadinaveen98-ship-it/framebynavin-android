package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class WritingReviewPolicyTest {
    private fun project(mode: String = "", type: String = "", platform: String = "YouTube",
        format: String = "Long-form") = CreatorTask(
        id = "project", title = "Review project", platform = platform, contentType = format,
        dueLabel = "Later", contentDna = CreatorContentDna(creatorModeId = mode, archetypeId = type,
            platform = platform, deliveryFormat = format),
    )

    @Test fun reviewBodyPreservesOrderAndExcludesSeparateOpening() {
        val first = CreatorScriptBeat(id = "first", narration = "First paragraph")
        val second = CreatorScriptBeat(id = "second", narration = "Second paragraph")
        val outline = CreatorScriptBeat(id = "outline", label = "Outline only")
        val studio = CreatorScriptStudio("project", hooks = listOf(CreatorHookIdea("hook", "Opening", true)),
            beats = listOf(second, outline, first))
        assertEquals("Second paragraph\n\nFirst paragraph", WritingReviewPolicy.body(studio))
        assertEquals("Opening", WritingStudioPolicy.opening(studio).text)
        assertEquals(4, studio.wordCount())
        assertEquals(listOf(second, outline, first), studio.beats)
    }

    @Test fun creatorDeclaredReadinessKeepsReadyAndLockedSeparate() {
        val studio = CreatorScriptStudio("project", beats = listOf(
            CreatorScriptBeat(status = CreatorScriptBeatStatus.DRAFT),
            CreatorScriptBeat(status = CreatorScriptBeatStatus.READY),
            CreatorScriptBeat(status = CreatorScriptBeatStatus.LOCKED),
        ))
        val result = WritingReviewPolicy.readiness(studio)
        assertEquals(1, result.draft)
        assertEquals(1, result.ready)
        assertEquals(1, result.locked)
        assertEquals(3, result.total)
        assertEquals(2, result.markedReadyOrLocked)
        assertEquals(0, WritingReviewPolicy.readiness(CreatorScriptStudio("empty")).total)
    }

    @Test fun directionOnlyWorkHasNoRequiredPrimaryText() {
        val music = CreatorScriptBeat(id = "music", label = "Motif", bRollNotes = "Sparse arrangement")
        val art = CreatorScriptBeat(id = "art", visualNotes = "Negative space")
        val studio = CreatorScriptStudio("project", beats = listOf(music, art))
        assertEquals("", WritingReviewPolicy.body(studio))
        assertTrue(WritingReviewPolicy.hasDirection(music))
        assertTrue(WritingReviewPolicy.hasDirection(art))
        assertFalse(WritingReviewPolicy.hasDirection(CreatorScriptBeat(label = "Outline")))
        assertEquals(2, WritingReviewPolicy.readiness(studio).draft)
    }

    @Test fun legacyRecordingStatusDoesNotImplyWrittenOrVisualCompletion() {
        val article = project("business_career", "article", "Blog / Newsletter", "Article")
        val art = project("art_design", "process")
        val film = project("film_entertainment", "analysis")
        assertEquals("Marked ready (recording status)", WritingReviewPolicy.statusLabel(article, CreatorScriptStatus.READY_TO_RECORD))
        assertEquals("Marked recorded (existing status)", WritingReviewPolicy.statusLabel(art, CreatorScriptStatus.RECORDED))
        assertEquals("Ready to record", WritingReviewPolicy.statusLabel(film, CreatorScriptStatus.READY_TO_RECORD))
        assertEquals("In review", WritingReviewPolicy.statusLabel(project(), CreatorScriptStatus.REVIEW))
    }

    @Test fun reviewRefinementRoutesOnlyToUniqueExistingSectionIds() {
        val studio = CreatorScriptStudio("project", beats = listOf(
            CreatorScriptBeat(id = "valid"), CreatorScriptBeat(id = "duplicate"),
            CreatorScriptBeat(id = "duplicate"), CreatorScriptBeat(id = ""),
        ))
        assertTrue(WritingReviewPolicy.canOpenSection(studio, "valid"))
        assertFalse(WritingReviewPolicy.canOpenSection(studio, "duplicate"))
        assertFalse(WritingReviewPolicy.canOpenSection(studio, ""))
        assertFalse(WritingReviewPolicy.canOpenSection(studio, "missing"))
    }
}
