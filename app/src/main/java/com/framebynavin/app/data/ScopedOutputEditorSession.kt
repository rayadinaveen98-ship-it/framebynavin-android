package com.framebynavin.app.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One writable output/owner/revision session. Serializes autosave and
 * explicit canonical submission; a finished session cannot write again. */
internal class ScopedOutputEditorSession<T : Any> private constructor(
    val projectId: String,
    val outputId: String,
    val revision: Long,
    val generation: Long,
    val recovered: T?,
    private val saveDraft: (T) -> Unit,
    private val clearDraft: () -> Unit,
    private val requireDraft: () -> Unit,
    private val holdDraft: () -> Unit,
    private val readHeld: () -> Map<String, String>,
) {
    private val mutex = Mutex()
    private var closed = false
    @Volatile private var submitted: T? = null

    fun matches(task: CreatorTask, output: String, epoch: Long) =
        task.id == projectId && output == outputId && task.workspace.revision == revision && epoch == generation

    /** Snapshot at the actual save tap, never infer from a debounced journal. */
    fun submit(snapshot: T) { submitted = snapshot }
    fun snapshot(): T = checkNotNull(submitted) { "No submitted output draft." }

    suspend fun autosave(snapshot: T, dirty: Boolean): Boolean = mutex.withLock {
        if (closed) false else {
            if (dirty) saveDraft(snapshot) else clearDraft()
            true
        }
    }

    suspend fun <R> finish(action: suspend () -> R): R = mutex.withLock {
        check(!closed) { "This output editor has closed." }
        val result = action()
        closed = true
        result
    }

    /** UI-only synchronous discard: if an autosave is already running,
     * stay in the editor and retry, never clear and race a late write. */
    fun tryDiscard(): Boolean {
        if (!mutex.tryLock()) return false
        try {
            if (closed) return true
            clearDraft()
            closed = true
            return true
        } finally { mutex.unlock() }
    }

    fun flushSubmitted() = saveDraft(snapshot())
    fun requireSubmitted() = requireDraft()
    fun clearSubmitted() = clearDraft()
    fun holdSubmitted() = holdDraft()
    fun heldRecords() = readHeld()

    companion object {
        fun craft(context: Context, task: CreatorTask, output: String, epoch: Long): ScopedOutputEditorSession<CreatorOutputCraftDraft> {
            require(task.status != TaskStatus.DONE && task.status != TaskStatus.SKIPPED && task.archivedAtMillis == 0L &&
                task.workspace.deliverables.any { it.id == output }) { "This output is read only." }
            val store = CreatorOutputCraftDraftStore(context, epoch)
            val id = task.id
            val rev = task.workspace.revision
            val recovered = store.prepare(id, output, rev)
            return ScopedOutputEditorSession(id, output, rev, epoch, recovered,
                { store.saveClaimed(id, output, rev, it) }, { store.clearClaimed(id, output, rev) },
                { store.requireClaimed(id, output, rev) }, { store.holdClaimed(id, output, rev) },
                { store.heldRecords(id, output) })
        }

        fun learning(context: Context, task: CreatorTask, output: String, epoch: Long): ScopedOutputEditorSession<CreatorOutputLearningDraft> {
            require(task.archivedAtMillis == 0L && task.status != TaskStatus.SKIPPED &&
                task.workspace.deliverables.any { it.id == output && it.status == CreatorDeliverableStatus.PUBLISHED && it.publishedAtMillis > 0L }) {
                "This output has no editable reflection."
            }
            val store = CreatorOutputLearningDraftStore(context, epoch)
            val id = task.id
            val rev = task.workspace.revision
            val recovered = store.prepare(id, output, rev)
            return ScopedOutputEditorSession(id, output, rev, epoch, recovered,
                { store.saveClaimed(id, output, rev, it) }, { store.clearClaimed(id, output, rev) },
                { store.requireClaimed(id, output, rev) }, { store.holdClaimed(id, output, rev) },
                { store.heldRecords(id, output) })
        }
    }
}
