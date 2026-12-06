package com.framebynavin.app.data

/** Read-only review projection. No normalization, mutation or workflow transition. */
internal object WritingReviewPolicy {
    data class Readiness(val draft: Int, val ready: Int, val locked: Int) {
        val total: Int get() = draft + ready + locked
        val markedReadyOrLocked: Int get() = ready + locked
    }

    fun readiness(studio: CreatorScriptStudio): Readiness = Readiness(
        studio.beats.count { it.status == CreatorScriptBeatStatus.DRAFT },
        studio.beats.count { it.status == CreatorScriptBeatStatus.READY },
        studio.beats.count { it.status == CreatorScriptBeatStatus.LOCKED },
    )

    fun statusLabel(task: CreatorTask, status: CreatorScriptStatus): String {
        val dna = task.contentDna.normalized()
        val guidance = WritingFocusPolicy.guidance(task)
        val neutral = guidance.emphasizeDirection ||
            dna.deliveryFormat.lowercase() in setOf("article", "newsletter") ||
            dna.creatorModeId.isBlank() || dna.archetypeId.isBlank() ||
            dna.creatorModeId == "other_hybrid"
        return when (status) {
            CreatorScriptStatus.IDEA -> "Idea"
            CreatorScriptStatus.DRAFTING -> "Drafting"
            CreatorScriptStatus.REVIEW -> "In review"
            CreatorScriptStatus.READY_TO_RECORD -> if (neutral) "Marked ready (recording status)" else "Ready to record"
            CreatorScriptStatus.RECORDED -> if (neutral) "Marked recorded (existing status)" else "Recorded"
        }
    }

    fun body(studio: CreatorScriptStudio): String = studio.compiledNarration()

    fun hasDirection(beat: CreatorScriptBeat): Boolean =
        listOf(beat.purpose, beat.visualNotes, beat.bRollNotes, beat.onScreenText).any { it.isNotBlank() }

    fun canOpenSection(studio: CreatorScriptStudio, id: String): Boolean =
        id.isNotBlank() && studio.beats.count { it.id == id } == 1
}
