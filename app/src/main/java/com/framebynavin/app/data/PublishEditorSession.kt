package com.framebynavin.app.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Revision-bound Publish editor. Only the active session may save or clear
 * its own journal; a successful finish fences delayed autosave. */
internal class PublishEditorSession private constructor(
    val projectId: String,
    val revision: Long,
    val journal: CreatorEditorDraftStore,
    val recovered: List<CreatorDeliverable>?,
) {
    private val mutex = Mutex()
    private var closed = false

    fun matches(task: CreatorTask, generation: Long): Boolean =
        projectId == task.id && revision == task.workspace.revision &&
            journal.openedGeneration == generation

    suspend fun autosave(snapshot: List<CreatorDeliverable>, canonical: List<CreatorDeliverable>): Boolean =
        mutex.withLock {
            if (closed) false else {
                if (snapshot == canonical) journal.clearClaimedPublish(projectId, revision)
                else journal.saveClaimedPublish(projectId, revision, snapshot)
                true
            }
        }

    suspend fun <T> finish(action: suspend () -> T): T = mutex.withLock {
        check(!closed) { "This Publish editor has already closed." }
        val result = action()
        closed = true
        result
    }

    companion object {
        fun open(context: Context, task: CreatorTask, generation: Long): PublishEditorSession {
            // Completed published projects may still need publication corrections.
            // Archived and skipped records must never acquire a writable session.
            require(task.archivedAtMillis == 0L && task.status != TaskStatus.SKIPPED) {
                "This project's publication record is read only."
            }
            CreatorDataGate.checkGeneration(context, generation)
            val journal = CreatorEditorDraftStore(context)
            check(journal.openedGeneration == generation) { "Project data changed before Publish opened." }
            val recovered = journal.preparePublishJournal(task.id, task.workspace.revision)
            return PublishEditorSession(task.id, task.workspace.revision, journal, recovered)
        }
    }
}
