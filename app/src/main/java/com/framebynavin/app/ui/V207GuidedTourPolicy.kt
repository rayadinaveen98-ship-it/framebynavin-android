package com.framebynavin.app.ui

import com.framebynavin.app.data.CreatorGuidedTourStep

/**
 * Six guided lessons using the existing stable enum IDs and real app surfaces.
 * Completed legacy tours are not restarted by this change.
 */
internal object V207GuidedTourPolicy {
    val lessons = listOf(
        CreatorGuidedTourStep.TODAY,
        CreatorGuidedTourStep.IDEAS,
        CreatorGuidedTourStep.PROJECT,
        CreatorGuidedTourStep.WORKSPACE,
        CreatorGuidedTourStep.INSIGHTS,
        CreatorGuidedTourStep.CONTROL,
    )

    /** Invitation is only from a newly committed setup event, never startup or update. */
    fun offerAfterSetup(wasSetupComplete: Boolean, saved: Boolean, accountComplete: Boolean, previousTourVersion: Int, externalLaunch: Boolean): Boolean =
        !wasSetupComplete && saved && accountComplete && !externalLaunch &&
            previousTourVersion < com.framebynavin.app.data.CreatorGuidedTourPolicy.CURRENT_VERSION

    fun indexOf(step: CreatorGuidedTourStep): Int = lessons.indexOf(step).coerceAtLeast(0)

    fun next(step: CreatorGuidedTourStep): CreatorGuidedTourStep? =
        lessons.getOrNull(indexOf(step) + 1)

    fun previous(step: CreatorGuidedTourStep): CreatorGuidedTourStep? =
        lessons.getOrNull(indexOf(step) - 1)

    fun isLast(step: CreatorGuidedTourStep) = indexOf(step) == lessons.lastIndex
}
