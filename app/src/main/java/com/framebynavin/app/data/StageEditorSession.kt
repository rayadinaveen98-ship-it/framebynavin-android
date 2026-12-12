package com.framebynavin.app.data

import android.content.Context
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One editable Stage Desk session, bound to the actual workflow and revision. */
internal class StageEditorSession private constructor(
    val projectId: String,
    val revision: Long,
    val templateId: String,
    val stageId: String,
    val journal: CreatorStageDraftStore,
    val recovered: CreatorStageWork?,
    val earlierDraftCount: Int,
) {
    private val mutex = Mutex()
    private var closed = false

    fun matches(task: CreatorTask, selectedId: String, generation: Long): Boolean =
        projectId == task.id && revision == task.workspace.revision &&
            templateId == CreatorWorkflowEngine.templateFor(task).id &&
            stageId == selectedId && journal.generationAtOpen == generation

    suspend fun autosave(snapshot: CreatorStageWork, canonical: CreatorStageWork): Boolean = mutex.withLock {
        if (closed) false else {
            require(snapshot.workflowTemplateId == templateId && snapshot.stageId == stageId &&
                canonical.workflowTemplateId == templateId && canonical.stageId == stageId)
            if (snapshot == canonical) journal.clearClaimed(projectId, revision, templateId, stageId)
            else journal.saveClaimed(projectId, revision, snapshot)
            true
        }
    }

    suspend fun <T> finish(action: suspend () -> T): T = mutex.withLock {
        check(!closed) { "This stage editor has already closed." }
        val result = action()
        closed = true
        result
    }

    companion object {
        fun open(context: Context, task: CreatorTask, stageId: String, generation: Long): StageEditorSession {
            require(!AdaptiveCreativeBrief.readOnly(task)) { "This project is read only." }
            val template = CreatorWorkflowEngine.templateFor(task)
            require(template.stages.count { it.id == stageId } == 1) { "Selected stage is unavailable." }
            require(task.workspace.stageWork.count { it.workflowTemplateId == template.id && it.stageId == stageId } <= 1) {
                "Saved stage identity is ambiguous."
            }
            CreatorDataGate.checkGeneration(context, generation)
            val journal = CreatorStageDraftStore(context)
            check(journal.generationAtOpen == generation) { "Project data changed before stage opened." }
            val recovered = journal.prepare(task.id, task.workspace.revision, template.id, stageId)
            return StageEditorSession(task.id, task.workspace.revision, template.id, stageId,
                journal, recovered, journal.heldCount(task.id, template.id, stageId))
        }
    }
}
