package com.framebynavin.app.data

import android.content.Context
import org.json.JSONObject

/** Read-only inspection of existing revision-bound journals. No new storage or
 * recovery mechanism. A primary journal at the current/newer revision is
 * conservatively treated as pending even if its contents appear unchanged.
 * Unknown or malformed identity is not treated as an empty draft. */
internal object WorkspaceDraftConflictPolicy {
    enum class Owner(val label: String) {
        PLAN("Plan & Produce"), SCRIPT("Script Studio"), PUBLISH("Publish Studio"),
        STAGE("Stage Desk"), OUTPUT("Output Craft"), LEARNING("Learning & Reflection")
    }

    data class Editor(val owner: Owner, val templateId: String = "", val stageId: String = "", val outputId: String = "")
    data class Conflict(val owner: Owner, val detail: String)
    internal data class Record(val owner: Owner, val key: String, val raw: Any?)

    private const val EDITOR_PREFS = "creator_editor_drafts_v19"
    private const val STAGE_PREFS = "creator_stage_drafts_cw3"
    private const val OUTPUT_PREFS = "creator_output_craft_drafts_cw4"
    private const val LEARNING_PREFS = "creator_output_learning_drafts_ux051e"

    private fun stageKey(projectId: String, templateId: String, stageId: String) =
        "stage:${projectId.length}:$projectId:${templateId.length}:$templateId:${stageId.length}:$stageId"
    private fun outputKey(prefix: String, projectId: String, outputId: String) =
        "$prefix:${projectId.length}:$projectId:${outputId.length}:$outputId"

    private fun ownsKey(record: Record, projectId: String): Boolean = when (record.owner) {
        Owner.PLAN -> record.key == "project:$projectId"
        Owner.SCRIPT -> record.key == "script:$projectId"
        Owner.PUBLISH -> record.key == "publish:$projectId"
        Owner.STAGE -> record.key.startsWith("stage:${projectId.length}:$projectId:")
        Owner.OUTPUT -> record.key.startsWith("cw4:${projectId.length}:$projectId:")
        Owner.LEARNING -> record.key.startsWith("learning:${projectId.length}:$projectId:")
    }

    private fun isOwn(record: Record, projectId: String, editor: Editor): Boolean =
        record.owner == editor.owner && when (record.owner) {
            Owner.PLAN, Owner.SCRIPT, Owner.PUBLISH -> true
            Owner.STAGE -> record.key == stageKey(projectId, editor.templateId, editor.stageId)
            Owner.OUTPUT -> editor.outputId.isNotBlank() &&
                record.key == outputKey("cw4", projectId, editor.outputId)
            Owner.LEARNING -> editor.outputId.isNotBlank() &&
                record.key == outputKey("learning", projectId, editor.outputId)
        }

    internal fun inspectRecords(projectId: String, revision: Long, generation: Long,
        editor: Editor, records: List<Record>): List<Conflict> {
        require(projectId.isNotBlank() && revision >= 0 && generation >= 0)
        return records.filter { ownsKey(it, projectId) && !isOwn(it, projectId, editor) }.mapNotNull { entry ->
            val root = (entry.raw as? String)?.let { runCatching { JSONObject(it) }.getOrNull() }
            fun uncertain() = Conflict(entry.owner, "Unreadable or mismatched draft record")
            if (root == null || root.optString("projectId") != projectId) return@mapNotNull uncertain()
            val shared = entry.owner in setOf(Owner.PLAN, Owner.SCRIPT, Owner.PUBLISH)
            val generationField = if (shared) "restoreGeneration" else "generation"
            val storedGeneration = if (shared && !root.has(generationField) && generation == 0L) 0L
                else root.optLong(generationField, -1L)
            val storedRevision = root.optLong(if (shared) "baseWorkspaceRevision" else "revision", -1L)
            if (storedGeneration < 0 || storedRevision < 0) return@mapNotNull uncertain()
            val identityValid = when (entry.owner) {
                Owner.STAGE -> {
                    val template = root.optString("templateId")
                    val stage = root.optString("stageId")
                    template.isNotBlank() && stage.isNotBlank() && entry.key == stageKey(projectId, template, stage)
                }
                Owner.OUTPUT, Owner.LEARNING -> {
                    val output = root.optString("outputId")
                    val prefix = if (entry.owner == Owner.OUTPUT) "cw4" else "learning"
                    output.isNotBlank() && entry.key == outputKey(prefix, projectId, output)
                }
                else -> root.optInt("version", -1) == 1
            }
            if (!identityValid) return@mapNotNull uncertain()
            val payloadValid = when (entry.owner) {
                Owner.SCRIPT -> root.optJSONObject("studio") != null && root.optLong("baseStudioRevision", -1L) >= 0L
                Owner.PUBLISH -> root.optJSONArray("deliverables") != null
                else -> root.optJSONObject("payload") != null
            }
            if (!payloadValid) return@mapNotNull uncertain()
            // Older records are already ineligible for automatic recovery. Leave
            // their bytes untouched; historical recovery is a separate concern.
            if (storedGeneration < generation || (storedGeneration == generation && storedRevision < revision))
                return@mapNotNull null
            Conflict(entry.owner, if (storedGeneration > generation || storedRevision > revision)
                "Newer draft record" else "Pending draft at this project revision")
        }.distinct()
    }

    fun conflicts(context: Context, projectId: String, revision: Long, generation: Long,
        editor: Editor): List<Conflict> = CreatorDataGate.withGeneration(context, generation) {
        val app = context.applicationContext
        fun records(name: String, owner: Owner): List<Record> =
            app.getSharedPreferences(name, Context.MODE_PRIVATE).all.map { (key, raw) -> Record(owner, key, raw) }
        val shared = app.getSharedPreferences(EDITOR_PREFS, Context.MODE_PRIVATE).all
        val all = listOf(Record(Owner.PLAN, "project:$projectId", shared["project:$projectId"]),
            Record(Owner.SCRIPT, "script:$projectId", shared["script:$projectId"]),
            Record(Owner.PUBLISH, "publish:$projectId", shared["publish:$projectId"]))
            .filter { shared.containsKey(it.key) } +
            records(STAGE_PREFS, Owner.STAGE) + records(OUTPUT_PREFS, Owner.OUTPUT) + records(LEARNING_PREFS, Owner.LEARNING)
        inspectRecords(projectId, revision, generation, editor, all)
    }

    fun requireClear(context: Context, current: CreatorTask, generation: Long, editor: Editor) {
        val conflicts = conflicts(context, current.id, current.workspace.revision, generation, editor)
        if (conflicts.isNotEmpty()) throw Blocked(conflicts)
    }

    class Blocked(val conflicts: List<Conflict>) : IllegalStateException(
        "Draft attention needed in " + conflicts.map { it.owner.label }.distinct().joinToString(", ") +
            ". Your submitted draft is retained. Review the other workspace before changing this project revision."
    )
}
