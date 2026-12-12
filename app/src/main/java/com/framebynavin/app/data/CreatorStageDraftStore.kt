package com.framebynavin.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/** Non-authoritative stage journal. Exact owner, revision and generation are
 * required. Claimed APIs fence independent editors in this process; canonical
 * TaskStore validation is still required. */
class CreatorStageDraftStore(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("creator_stage_drafts_cw3", Context.MODE_PRIVATE)
    private val store = TaskStore(appContext)
    val generationAtOpen = CreatorDataGate.generation(appContext)
    private data class Base(val key: String, val revision: Long)
    private data class Claim(val raw: String?, val mutation: String?, var conflictKey: String? = null)
    private val claims = mutableMapOf<Base, Claim>()

    private fun key(projectId: String, templateId: String, stageId: String): String =
        "stage:${projectId.length}:$projectId:${templateId.length}:$templateId:${stageId.length}:$stageId"

    private fun mutation(key: String) = "mutation:$key"

    private fun matches(root: JSONObject, projectId: String, revision: Long, templateId: String, stageId: String) =
        root.optString("projectId") == projectId && root.optString("templateId") == templateId &&
            root.optString("stageId") == stageId && root.optLong("revision", -1L) == revision &&
            root.optLong("generation", -1L) == generationAtOpen

    private fun decode(root: JSONObject, templateId: String, stageId: String): CreatorStageWork? {
        val payload = root.optJSONObject("payload") ?: return null
        return store.decodeStageWork(JSONArray().put(payload)).singleOrNull()
            ?.takeIf { it.workflowTemplateId == templateId && it.stageId == stageId }
    }

    private fun encode(projectId: String, revision: Long, stage: CreatorStageWork): String =
        JSONObject().put("projectId", projectId).put("templateId", stage.workflowTemplateId)
            .put("stageId", stage.stageId).put("revision", revision)
            .put("generation", generationAtOpen)
            .put("payload", store.encodeStageWork(listOf(stage)).getJSONObject(0)).toString()

    /** Read-only exact-base lookup; never moves or deletes a journal. */
    fun load(projectId: String, revision: Long, templateId: String, stageId: String): CreatorStageWork? =
        runCatching {
            CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
                val raw = prefs.getString(key(projectId, templateId, stageId), null)
                    ?: return@withGeneration null
                val root = JSONObject(raw)
                if (!matches(root, projectId, revision, templateId, stageId)) return@withGeneration null
                decode(root, templateId, stageId)
            }
        }.getOrNull()

    /** Claim once when an editable stage opens. Never call on a saved-only route.
     * Preserve incompatible records as exact raw bytes rather than rebase them. */
    fun prepare(projectId: String, revision: Long, templateId: String, stageId: String): CreatorStageWork? {
        require(projectId.isNotBlank() && templateId.isNotBlank() && stageId.isNotBlank() && revision >= 0)
        val key = key(projectId, templateId, stageId)
        val base = Base(key, revision)
        return CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val raw = prefs.getString(key, null)
            if (raw == null) {
                claims[base] = Claim(null, prefs.getString(mutation(key), null))
                return@withGeneration null
            }
            val root = runCatching { JSONObject(raw) }.getOrNull()
            val recovered = if (root != null && matches(root, projectId, revision, templateId, stageId))
                runCatching { decode(root, templateId, stageId) }.getOrNull() else null
            if (recovered != null) {
                claims[base] = Claim(raw, prefs.getString(mutation(key), null))
                return@withGeneration recovered
            }
            if (root != null && root.optLong("generation", -1L) == generationAtOpen &&
                root.optString("projectId") == projectId && root.optString("templateId") == templateId &&
                root.optString("stageId") == stageId) {
                check(root.optLong("revision", -1L) <= revision) { "A newer stage draft exists. Reopen the latest project." }
            }
            val marker = UUID.randomUUID().toString()
            check(prefs.edit().putString("held:$key:${UUID.randomUUID()}", raw).remove(key)
                .putString(mutation(key), marker).commit()) { "Could not retain an earlier stage draft." }
            claims[base] = Claim(null, marker)
            null
        }
    }

    fun saveClaimed(projectId: String, revision: Long, stage: CreatorStageWork) {
        val key = key(projectId, stage.workflowTemplateId, stage.stageId)
        val base = Base(key, revision)
        val submitted = encode(projectId, revision, stage)
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val claim = checkNotNull(claims[base]) { "Open the exact stage journal before editing." }
            val raw = prefs.getString(key, null)
            val marker = prefs.getString(mutation(key), null)
            if (claim.raw != raw || claim.mutation != marker) {
                val conflict = claim.conflictKey ?: "held:$key:conflict-${UUID.randomUUID()}"
                check(prefs.edit().putString(conflict, submitted).commit()) { "Could not retain the competing stage draft." }
                claim.conflictKey = conflict
                error("Another editor changed this stage draft. Your submitted draft was retained separately.")
            }
            val next = UUID.randomUUID().toString()
            check(prefs.edit().putString(key, submitted).putString(mutation(key), next).commit()) {
                "Could not retain the current stage draft."
            }
            claims[base] = Claim(submitted, next)
        }
    }

    fun clearClaimed(projectId: String, revision: Long, templateId: String, stageId: String) {
        val key = key(projectId, templateId, stageId)
        val base = Base(key, revision)
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val claim = checkNotNull(claims[base]) { "Open the exact stage journal before clearing it." }
            val raw = prefs.getString(key, null)
            val marker = prefs.getString(mutation(key), null)
            check(claim.raw == raw && claim.mutation == marker) { "Another editor changed this stage draft." }
            if (raw == null) return@withGeneration
            check(matches(JSONObject(raw), projectId, revision, templateId, stageId)) { "Stage draft identity changed." }
            val next = UUID.randomUUID().toString()
            check(prefs.edit().remove(key).putString(mutation(key), next).commit()) { "Could not clear the stage draft." }
            claims[base] = Claim(null, next)
        }
    }

    fun requireClaimed(projectId: String, revision: Long, templateId: String, stageId: String) {
        val key = key(projectId, templateId, stageId)
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val claim = checkNotNull(claims[Base(key, revision)]) { "Stage claim is unavailable." }
            val raw = prefs.getString(key, null)
            check(raw != null && raw == claim.raw && prefs.getString(mutation(key), null) == claim.mutation &&
                matches(JSONObject(raw), projectId, revision, templateId, stageId)) {
                "The submitted stage draft changed. Reopen the latest project."
            }
        }
    }

    /** Explicit owner choice: retain exact submitted bytes and release the active claim. */
    fun holdClaimed(projectId: String, revision: Long, templateId: String, stageId: String) {
        val key = key(projectId, templateId, stageId)
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            requireClaimed(projectId, revision, templateId, stageId)
            val raw = checkNotNull(prefs.getString(key, null))
            val marker = UUID.randomUUID().toString()
            check(prefs.edit().putString("held:$key:owner-${UUID.randomUUID()}", raw)
                .remove(key).putString(mutation(key), marker).commit()) {
                "Could not retain this stage draft. Keep the editor open."
            }
            claims[Base(key, revision)] = Claim(null, marker)
        }
    }

    data class HeldStagePreview(
        val sourceId: String, val revision: Long, val generation: Long,
        val work: CreatorStageWork?,
    )

    private fun heldRoot(projectId: String, templateId: String, stageId: String,
        sourceId: String): Pair<String, JSONObject>? {
        if (!sourceId.startsWith("held:" + key(projectId, templateId, stageId) + ":")) return null
        val raw = prefs.getString(sourceId, null) ?: return null
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        if (root.optString("projectId") != projectId || root.optString("templateId") != templateId ||
            root.optString("stageId") != stageId) return null
        return raw to root
    }

    /** No active journal, cross-project or cross-stage preview. Malformed owner
     * records are counted but not rendered or applied. */
    fun heldPreviews(projectId: String, templateId: String, stageId: String): List<HeldStagePreview> =
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            prefs.all.keys.sorted().mapNotNull { sourceId ->
                val (_, root) = heldRoot(projectId, templateId, stageId, sourceId) ?: return@mapNotNull null
                HeldStagePreview(sourceId, root.optLong("revision", -1L), root.optLong("generation", -1L),
                    runCatching { decode(root, templateId, stageId) }.getOrNull())
            }
        }

    /** Obtain original bytes only for an explicitly selected, owner-verified
     * held record. Export is non-destructive; never clear or rebase on export. */
    fun heldRawForExport(projectId: String, templateId: String, stageId: String, sourceId: String): String? =
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            heldRoot(projectId, templateId, stageId, sourceId)?.first
        }

    /** Evidence of retained earlier content, not a recovery or rebase operation. */
    fun heldCount(projectId: String, templateId: String, stageId: String): Int =
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val prefix = "held:" + key(projectId, templateId, stageId) + ":"
            prefs.all.keys.count { it.startsWith(prefix) }
        }

    /** Legacy callers remain until Activity/session migration. They advance the
     * marker and preserve incompatible records, but do not own a same-base claim. */
    fun save(projectId: String, revision: Long, stage: CreatorStageWork) {
        val key = key(projectId, stage.workflowTemplateId, stage.stageId)
        val submitted = encode(projectId, revision, stage)
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val raw = prefs.getString(key, null)
            val root = raw?.let { runCatching { JSONObject(it) }.getOrNull() }
            val edit = prefs.edit()
            if (raw != null && (root == null || !matches(root, projectId, revision, stage.workflowTemplateId, stage.stageId))) {
                if (root != null && root.optLong("generation", -1L) == generationAtOpen &&
                    root.optString("projectId") == projectId && root.optString("templateId") == stage.workflowTemplateId &&
                    root.optString("stageId") == stage.stageId) {
                    check(root.optLong("revision", -1L) <= revision) { "A newer stage draft exists." }
                }
                edit.putString("held:$key:${UUID.randomUUID()}", raw)
            }
            check(edit.putString(key, submitted).putString(mutation(key), UUID.randomUUID().toString()).commit()) {
                "Could not retain the current stage draft."
            }
        }
    }

    /** Compatibility cleanup. Never remove an incompatible-generation record,
     * even on explicit discard. New editor routes must use clearClaimed. */
    fun clear(projectId: String, templateId: String, stageId: String, explicitDiscard: Boolean = false) {
        val key = key(projectId, templateId, stageId)
        CreatorDataGate.withGeneration(appContext, generationAtOpen, projectId) {
            val raw = prefs.getString(key, null) ?: return@withGeneration
            val root = runCatching { JSONObject(raw) }.getOrNull() ?: return@withGeneration
            if (root.optLong("generation", -1L) != generationAtOpen ||
                root.optString("projectId") != projectId || root.optString("templateId") != templateId ||
                root.optString("stageId") != stageId) return@withGeneration
            check(prefs.edit().remove(key).putString(mutation(key), UUID.randomUUID().toString()).commit()) {
                "Could not clear the saved stage draft."
            }
        }
    }
}
