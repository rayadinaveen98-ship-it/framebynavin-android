package com.framebynavin.app.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One Plan editor owns its claim and serializes draft writes and close operations.
 * A failed finish retains the session; a successful finish fences late autosave.
 * The durable journal claim additionally detects independent same-process editors. */
internal class PlanEditorSession private constructor(
    val projectId: String,
    val revision: Long,
    val journal: CreatorEditorDraftStore,
    val recovered: CreatorContentWorkspace?,
) {
    private val mutex = Mutex()
    private var closed = false

    fun matches(task: CreatorTask, generation: Long): Boolean =
        projectId == task.id && revision == task.workspace.revision &&
            journal.openedGeneration == generation

    suspend fun autosave(snapshot: CreatorContentWorkspace, canonical: CreatorContentWorkspace): Boolean =
        mutex.withLock {
            if (closed) false else {
                require(snapshot.revision == revision && canonical.revision == revision)
                if (snapshot == canonical) journal.clearClaimedProject(projectId, revision)
                else journal.saveClaimedProject(projectId, revision, snapshot)
                true
            }
        }

    suspend fun <T> finish(action: suspend () -> T): T = mutex.withLock {
        check(!closed) { "This Plan editor has already closed." }
        val result = action()
        closed = true
        result
    }

    companion object {
        fun open(context: Context, task: CreatorTask, generation: Long): PlanEditorSession {
            require(!AdaptiveCreativeBrief.readOnly(task)) { "This project is read only." }
            CreatorDataGate.checkGeneration(context, generation)
            val journal = CreatorEditorDraftStore(context)
            check(journal.openedGeneration == generation) { "Project data changed before Plan opened." }
            val recovered = journal.prepareProjectJournal(task.id, task.workspace.revision)
            return PlanEditorSession(task.id, task.workspace.revision, journal, recovered)
        }
    }
}
