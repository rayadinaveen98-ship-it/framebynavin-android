package com.framebynavin.app.data

import org.junit.Assert.*
import org.junit.Test

class WritingStudioPolicyTest {
    private val locked = CreatorScriptBeat(id = "locked", label = "Opening",
        narration = "Opening text", status = CreatorScriptBeatStatus.LOCKED)
    private val plain = CreatorScriptBeat(id = "plain", label = "Development")
    private val original = CreatorScriptStudio("project", revision = 4L, beats = listOf(locked, plain))

    private fun task(studio: CreatorScriptStudio = original, work: List<CreatorStageWork> = emptyList()) =
        CreatorTask(id = "project", title = "Project", platform = "YouTube",
            contentType = "Long-form", dueLabel = "Later",
            workspace = CreatorContentWorkspace(revision = 8L, scriptStudio = studio, stageWork = work))

    private fun auth(unlocked: Set<String> = emptySet(), removed: Set<String> = emptySet()) =
        WritingStudioPolicy.EditAuthorization("project", 8L, 4L, unlocked, removed)

    private fun rejected(action: () -> Unit) { assertTrue(runCatching(action).isFailure) }

    @Test fun lockedContentCanBeReorderedWithoutUnlocking() {
        val next = WritingStudioPolicy.prepareSave(task(), original.copy(beats = listOf(plain, locked)))
        assertEquals(listOf(plain, locked), next.beats)
        assertEquals(5L, next.revision)
    }

    @Test fun lockedContentChangeRequiresExactUnlockAuthorization() {
        val draft = original.copy(beats = listOf(locked.copy(narration = "Revised"), plain))
        rejected { WritingStudioPolicy.prepareSave(task(), draft) }
        rejected { WritingStudioPolicy.prepareSave(task(), draft, auth(setOf("locked")).copy(workspaceRevision = 7L)) }
        rejected { WritingStudioPolicy.prepareSave(task(), draft, auth(setOf("locked")).copy(projectId = "other")) }
        assertEquals("Revised", WritingStudioPolicy.prepareSave(task(), draft, auth(setOf("locked"))).beats.first().narration)
    }

    @Test fun savedRemovalRequiresConfirmationAndLockedRemovalAlsoRequiresUnlock() {
        val draft = original.copy(beats = listOf(plain))
        rejected { WritingStudioPolicy.prepareSave(task(), draft) }
        rejected { WritingStudioPolicy.prepareSave(task(), draft, auth(removed = setOf("locked"))) }
        assertEquals(listOf(plain), WritingStudioPolicy.prepareSave(task(), draft,
            auth(setOf("locked"), setOf("locked"))).beats)
    }

    @Test fun linkedHistoricalObservationsRemainAndNewSectionCannotReuseTheirId() {
        val work = listOf(
            CreatorStageWork("old", "research", evidence = listOf(CreatorStageEvidence(id = "a", claim = "A", scriptBeatId = "plain"))),
            CreatorStageWork("new", "research", evidence = listOf(CreatorStageEvidence(id = "b", claim = "B", scriptBeatId = "plain"))),
        )
        val current = task(work = work)
        val usage = WritingStudioPolicy.usage(current.workspace, "plain")
        assertEquals(2, usage.observations)
        assertEquals(2, usage.owners.size)
        val saved = WritingStudioPolicy.prepareSave(current, original.copy(beats = listOf(locked)), auth(removed = setOf("plain")))
        val updated = current.copy(workspace = current.workspace.copy(scriptStudio = saved, revision = 9L))
        assertEquals(work, updated.workspace.stageWork)
        rejected { WritingStudioPolicy.prepareSave(updated, saved.copy(beats = saved.beats + plain)) }
    }

    @Test fun blankOrDuplicateSectionsCannotSilentlyDisappear() {
        rejected { WritingStudioPolicy.prepareSave(task(), original.copy(beats = listOf(locked, plain.copy(label = "")))) }
        rejected { WritingStudioPolicy.prepareSave(task(), original.copy(beats = listOf(locked, plain, plain))) }
        rejected { WritingStudioPolicy.prepareSave(task(), original.copy(beats = listOf(locked, plain, CreatorScriptBeat(id = "")))) }
    }

    @Test fun outlineOnlyAndVisualOnlySectionsAreValidWithoutNarration() {
        val visual = CreatorScriptBeat(id = "visual", visualNotes = "Warm negative space")
        val draft = original.copy(beats = original.beats + visual)
        assertTrue(WritingStudioPolicy.prepareSave(task(), draft).beats.contains(visual))
        assertTrue(WritingStudioPolicy.hasContent(plain))
        assertFalse(WritingStudioPolicy.hasContent(CreatorScriptBeat()))
    }

    @Test fun closedProjectsAndWrongDraftIdentityAreRejected() {
        listOf(task().copy(status = TaskStatus.DONE), task().copy(status = TaskStatus.SKIPPED),
            task().copy(archivedAtMillis = 1L)).forEach { closed ->
            rejected { WritingStudioPolicy.prepareSave(closed, original) }
        }
        rejected { WritingStudioPolicy.prepareSave(task(), original.copy(projectId = "other")) }
        rejected { WritingStudioPolicy.prepareSave(task(), original.copy(revision = 3L)) }
    }

    @Test fun alternativesDistinguishFallbackAndExplicitSelectionWithoutChangingLegacyOutput() {
        val studio = original.copy(hooks = listOf(CreatorHookIdea("h", "First")),
            titles = listOf(CreatorTitleIdea("t", "Title", selected = true)))
        assertEquals(WritingStudioPolicy.Alternative("First", false), WritingStudioPolicy.opening(studio))
        assertEquals(WritingStudioPolicy.Alternative("Title", true), WritingStudioPolicy.title(studio))
        assertEquals("Opening text", studio.compiledNarration())
    }

    @Test fun editingReadyContentReturnsItToDraftAndLockedContentRejectsEdits() {
        val ready = plain.copy(status = CreatorScriptBeatStatus.READY)
        assertEquals(CreatorScriptBeatStatus.DRAFT, WritingStudioPolicy.editBeat(ready, ready.copy(label = "New")).status)
        assertEquals(ready, WritingStudioPolicy.editBeat(ready, ready))
        rejected { WritingStudioPolicy.editBeat(locked, locked.copy(narration = "New")) }
    }

    @Test fun normalizationCannotModifyAnUnchangedLockedSection() {
        val old = locked.copy(label = " Opening ", narration = "Opening text  ")
        val studio = original.copy(beats = listOf(old, plain))
        assertEquals(old, WritingStudioPolicy.prepareSave(task(studio), studio).beats.first())
    }

    @Test fun recoveredDestructiveChangesRequireFreshConfirmation() {
        val draft = original.copy(beats = emptyList())
        val pending = WritingStudioPolicy.pendingConfirmations(original, draft, auth())
        assertEquals(setOf("locked"), pending.unlocked)
        assertEquals(setOf("locked", "plain"), pending.removed)
        val confirmed = WritingStudioPolicy.pendingConfirmations(original, draft,
            auth(pending.unlocked, pending.removed))
        assertTrue(confirmed.unlocked.isEmpty())
        assertTrue(confirmed.removed.isEmpty())
    }

    @Test fun reorderingLockedSectionsNeedsNoConfirmation() {
        val pending = WritingStudioPolicy.pendingConfirmations(original,
            original.copy(beats = listOf(plain, locked)), auth())
        assertTrue(pending.unlocked.isEmpty())
        assertTrue(pending.removed.isEmpty())
    }

    @Test fun startersUseExplicitContentIntentWithoutChangingSavedScript() {
        val film = task().copy(contentDna = CreatorContentDna(creatorModeId = "film_entertainment", archetypeId = "analysis"))
        val music = task().copy(contentDna = CreatorContentDna(creatorModeId = "music_audio", archetypeId = "original_work"))
        val report = task().copy(contentDna = CreatorContentDna(creatorModeId = "gaming", archetypeId = "news_update"))
        assertEquals("Central thesis", WritingStudioPolicy.starterSections(film).first().label)
        assertEquals("Opening motif", WritingStudioPolicy.starterSections(music).first().label)
        assertEquals("Lead", WritingStudioPolicy.starterSections(report).first().label)
        assertEquals(original, film.workspace.scriptStudio)
        assertEquals(original, music.workspace.scriptStudio)
        assertEquals("Opening", WritingStudioPolicy.starterSections(task()).first().label)
    }

    @Test fun proposedStarterSectionsContainUsefulPurposeAndNoMandatoryNarration() {
        val project = task().copy(contentDna = CreatorContentDna(creatorModeId = "art_design", archetypeId = "process"))
        val sections = WritingStudioPolicy.starterSections(project)
        assertEquals("Creative intention", sections.first().label)
        assertTrue(sections.all { it.label.isNotBlank() && it.purpose.isNotBlank() })
        val added = sections.map { CreatorScriptBeat(label = it.label, purpose = it.purpose) }
        assertTrue(added.all { WritingStudioPolicy.hasContent(it) && it.narration.isBlank() })
    }

}
