package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class WritingFocusPolicyTest {
    private fun project(mode: String = "", type: String = "", platform: String = "YouTube",
        format: String = "Long-form") = CreatorTask(
        id = "project", title = "Project", platform = platform, contentType = format,
        dueLabel = "Later", contentDna = CreatorContentDna(creatorModeId = mode,
            archetypeId = type, platform = platform, deliveryFormat = format),
    )

    @Test fun artAndOriginalMusicPrioritizeDirectionWithoutForcingNarration() {
        val art = WritingFocusPolicy.guidance(project("art_design", "process"))
        val music = WritingFocusPolicy.guidance(project("music_audio", "original_work"))
        assertTrue(art.emphasizeDirection)
        assertTrue(music.emphasizeDirection)
        assertTrue(art.primaryLabel.contains("optional"))
        assertTrue(music.primaryLabel.contains("optional"))
        assertTrue(music.cueLabel.contains("Arrangement"))
    }

    @Test fun spokenTeachingPodcastAndFilmKeepUsefulWritingLabels() {
        assertEquals("Lesson explanation", WritingFocusPolicy.guidance(project("education", "lesson")).primaryLabel)
        assertEquals("Talking points", WritingFocusPolicy.guidance(project("music_audio", "podcast")).primaryLabel)
        assertEquals("Narration (optional)", WritingFocusPolicy.guidance(project("film_entertainment", "analysis")).primaryLabel)
    }

    @Test fun writtenReportRetainsAttributionGuidance() {
        val guide = WritingFocusPolicy.guidance(project("gaming", "news_update", "Blog / Newsletter", "Article"))
        assertEquals("Draft body", guide.primaryLabel)
        assertTrue(guide.prompt.contains("attributed"))
        assertFalse(guide.emphasizeDirection)
        assertEquals("Story text", WritingFocusPolicy.guidance(project("gaming", "news_update")).primaryLabel)
    }

    @Test fun incompleteIdentityUsesNeutralFocus() {
        val guide = WritingFocusPolicy.guidance(project())
        assertEquals("Primary text (optional)", guide.primaryLabel)
        assertFalse(guide.emphasizeDirection)
    }

    @Test fun selectionUsesStableIdentityAndFollowsCurrentOrder() {
        val a = CreatorScriptBeat(id = "a", label = "Opening")
        val b = CreatorScriptBeat(id = "b", label = "Middle")
        val c = CreatorScriptBeat(id = "c", label = "Closing", status = CreatorScriptBeatStatus.LOCKED)
        val reordered = listOf(c, a, b)
        assertEquals("a", WritingFocusPolicy.selectedId(reordered, "a"))
        assertEquals("c", WritingFocusPolicy.adjacentId(reordered, "a", -1))
        assertEquals("b", WritingFocusPolicy.adjacentId(reordered, "a", 1))
        assertNull(WritingFocusPolicy.adjacentId(reordered, "b", 1))
        assertEquals("c", WritingFocusPolicy.selectedId(reordered, "removed"))
    }

    @Test fun ambiguousAndBlankIdentitiesNeverBecomeWritingTargets() {
        val invalid = listOf(CreatorScriptBeat(id = "dup"), CreatorScriptBeat(id = "dup"),
            CreatorScriptBeat(id = ""))
        assertEquals("", WritingFocusPolicy.selectedId(invalid, "dup"))
        assertNull(WritingFocusPolicy.adjacentId(invalid, "dup", 1))
        assertEquals("valid", WritingFocusPolicy.selectedId(invalid + CreatorScriptBeat(id = "valid"), "dup"))
        assertEquals("", WritingFocusPolicy.selectedId(emptyList(), "missing"))
    }
}
