package com.framebynavin.app.data

import android.content.Context
import com.framebynavin.app.reminders.IdeaReminderScheduler
import com.framebynavin.app.reminders.ReminderNotifications
import com.framebynavin.app.reminders.ReminderScheduler
import com.framebynavin.app.reminders.SmartEscalationScheduler
import com.framebynavin.app.reminders.V179ReminderFollowUps
import com.framebynavin.app.reminders.V283CreatorAutoRetry
import kotlinx.coroutines.flow.first

/**
 * Replay only cleanup authorized by an atomic reviewed TaskStore deletion.
 * Never infer deletion from an absent project alone; never delete idea/audio
 * or external attachments. Keep the intent until all scoped work succeeds.
 */
internal class V390CreatorProjectDeletionCleanup(context: Context) {
    private val app = context.applicationContext

    suspend fun reconcile() = CreatorDataGate.transaction {
        val store = TaskStore(app)
        val pending = store.pendingReviewedProjectDeletionIds()
        if (pending.isEmpty()) return@transaction
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
            "Resolve active restore recovery before project deletion cleanup"
        }
        check(store.tasksFlow.first().none { it.id in pending && it.archivedAtMillis >= 0L }) {
            "A project deletion ID is live again; owner review is required"
        }
        IdeaVaultStore(app).mutate { ideas ->
            ideas.map { idea ->
                if (idea.projectTaskId in pending) idea.copy(
                    projectTaskId = "", updatedAtMillis = System.currentTimeMillis(),
                ) else idea
            }
        }
        CreatorPostPublishStore(app).deleteForProjects(pending)
        ScriptStudioStore(app).deleteForProjects(pending)
        for (id in pending) {
            V283CreatorAutoRetry.cancel(app, id)
            ReminderScheduler(app).cancel(id)
            SmartEscalationScheduler(app).cancel(id)
            V179ReminderFollowUps.cancel(app, id)
            ReminderNotifications.cancel(app, id)
        }
        IdeaReminderScheduler(app).reconcile()
        store.acknowledgeReviewedProjectDeletion(pending)
    }
}
