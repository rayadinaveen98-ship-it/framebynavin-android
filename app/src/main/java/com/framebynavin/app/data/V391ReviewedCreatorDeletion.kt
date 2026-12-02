package com.framebynavin.app.data

import android.content.Context
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first

/** Shared reviewed removal rules for workspace and Data & Privacy entry points. */
internal object V391ReviewedCreatorDeletionPolicy {
    fun desired(current: List<CreatorTask>, ids: Set<String>): List<CreatorTask> {
        require(ids.isNotEmpty() && ids.size <= 500)
        require(current.filter { it.id in ids && it.archivedAtMillis >= 0L }.map { it.id }.toSet() == ids)
        return current.mapNotNull { task ->
            if (task.id !in ids) task
            else if (task.origin == CreatorTaskOrigin.WEEKLY && task.scheduleOccurrenceKey.isNotBlank()) {
                task.copy(
                    status = TaskStatus.SKIPPED,
                    reminderEnabled = false,
                    reminderAtMillis = 0L,
                    smartEscalationEnabled = false,
                    voiceEnabled = false,
                    reminderMode = ReminderMode.NONE,
                    workingUntilMillis = 0L,
                    autoStageReminder = false,
                    archivedAtMillis = -1L,
                    workspace = CreatorContentWorkspace(),
                )
            } else null
        }
    }
}

internal data class V391CreatorDeletionSelection(
    val generation: Long,
    val projects: List<CreatorTask>,
)

internal data class V391CreatorDeletionOutcome(
    val removedCount: Int,
    val cleanupPending: Boolean,
)

/** Data & Privacy uses the same atomic TaskStore receipt and cleanup service. */
internal class V391ReviewedCreatorDeletion(context: Context) {
    private val app = context.applicationContext
    private val store = TaskStore(app)

    suspend fun pendingCount(): Int = store.pendingReviewedProjectDeletionIds().size

    suspend fun selection(): V391CreatorDeletionSelection = CreatorDataGate.transaction {
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        check(store.pendingReviewedProjectDeletionIds().isEmpty())
        check(!IdeaProjectConversion(app).hasPendingRecovery())
        V391CreatorDeletionSelection(
            CreatorDataGate.generation(app),
            store.tasksFlow.first().filter { it.archivedAtMillis >= 0L },
        )
    }

    suspend fun deleteReviewed(
        selection: V391CreatorDeletionSelection,
        confirmed: Boolean,
    ): V391CreatorDeletionOutcome = CreatorDataGate.transaction {
        require(confirmed)
        val reviewed = selection.projects
        val ids = reviewed.map { it.id }.toSet()
        require(ids.size == reviewed.size && ids.isNotEmpty() && ids.size <= 500)
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        check(store.pendingReviewedProjectDeletionIds().isEmpty())
        check(!IdeaProjectConversion(app).hasPendingRecovery())
        CreatorDataGate.checkGeneration(app, selection.generation)
        val live = store.tasksFlow.first()
        val byId = live.associateBy { it.id }
        check(reviewed.all { byId[it.id] == it }) {
            "A selected project has changed. Review the current list."
        }
        val desired = V391ReviewedCreatorDeletionPolicy.desired(live, ids)
        store.applyDelta(live, desired, selection.generation, reviewed)
        // Removal is already durable. A cleanup failure is not a failed removal.
        try {
            V390CreatorProjectDeletionCleanup(app).reconcile()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            return@transaction V391CreatorDeletionOutcome(ids.size, true)
        }
        V391CreatorDeletionOutcome(ids.size, store.pendingReviewedProjectDeletionIds().isNotEmpty())
    }

    suspend fun retryPendingCleanup(): Int = CreatorDataGate.transaction {
        V390CreatorProjectDeletionCleanup(app).reconcile()
        pendingCount()
    }
}
