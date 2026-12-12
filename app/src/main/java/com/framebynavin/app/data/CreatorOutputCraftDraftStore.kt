package com.framebynavin.app.data

import android.content.Context
import org.json.JSONObject

/**
 * Non-authoritative CW4 editor draft, kept separate from canonical output
 * scripts and versions. A backup restore/revision change makes this journal
 * ineligible for automatic recovery without erasing the old draft bytes.
 */
data class CreatorOutputCraftDraft(
    val hook: String = "",
    val narration: String = "",
    val visualNotes: String = "",
    val creatorNotes: String = "",
    val startingParentRevision: Long = 0L,
    val usedParentSource: Boolean = false,
    val versionLabel: String = "",
    val versionUrl: String = "",
    val versionNotes: String = "",
)

class CreatorOutputCraftDraftStore(
    context: Context,
    expectedGeneration: Long = CreatorDataGate.generation(context.applicationContext),
) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("creator_output_craft_drafts_cw4", Context.MODE_PRIVATE)
    private val openedGeneration = expectedGeneration

    private fun key(projectId: String, outputId: String) =
        "cw4:${projectId.length}:$projectId:${outputId.length}:$outputId"

    fun load(projectId: String, outputId: String, revision: Long): CreatorOutputCraftDraft? {
        val source = prefs.getString(key(projectId, outputId), null) ?: return null
        return runCatching {
            val root = JSONObject(source)
            if (root.optString("projectId") != projectId ||
                root.optString("outputId") != outputId ||
                root.optLong("revision", -1L) != revision ||
                root.optLong("generation", -1L) != openedGeneration ||
                CreatorDataGate.generation(appContext) != openedGeneration
            ) return@runCatching null
            val payload = root.getJSONObject("payload")
            decode(payload)
        }.getOrNull()
    }

    private val claims = ScopedOutputDraftJournal(appContext, "creator_output_craft_drafts_cw4", "cw4", openedGeneration)

    private fun decode(payload: JSONObject): CreatorOutputCraftDraft =
        CreatorOutputCraftDraft(
            hook = payload.optString("hook"), narration = payload.optString("narration"),
            visualNotes = payload.optString("visualNotes"),
            creatorNotes = payload.optString("creatorNotes"),
            startingParentRevision = payload.optLong("startingParentRevision", 0L),
            usedParentSource = payload.optBoolean("usedParentSource", false),
            versionLabel = payload.optString("versionLabel"),
            versionUrl = payload.optString("versionUrl"),
            versionNotes = payload.optString("versionNotes"),
        )

    private fun encode(draft: CreatorOutputCraftDraft): JSONObject =
        JSONObject()
            .put("hook", draft.hook).put("narration", draft.narration)
            .put("visualNotes", draft.visualNotes).put("creatorNotes", draft.creatorNotes)
            .put("startingParentRevision", draft.startingParentRevision)
            .put("usedParentSource", draft.usedParentSource)
            .put("versionLabel", draft.versionLabel).put("versionUrl", draft.versionUrl)
            .put("versionNotes", draft.versionNotes)

    private fun root(projectId: String, outputId: String, revision: Long, draft: CreatorOutputCraftDraft): JSONObject =
        JSONObject()
            .put("projectId", projectId).put("outputId", outputId)
            .put("revision", revision).put("generation", openedGeneration)
            .put("payload", encode(draft))

    /** Exact claim opened only by a writable editor. Non-round-tripping records
     * are retained intact for explicit review, not silently normalized. */
    fun prepare(projectId: String, outputId: String, revision: Long): CreatorOutputCraftDraft? =
        claims.prepare(projectId, outputId, revision) { payload ->
            decode(payload).takeIf { encode(it).toString() == payload.toString() }
        }

    fun saveClaimed(projectId: String, outputId: String, revision: Long, draft: CreatorOutputCraftDraft) =
        claims.save(projectId, outputId, revision, root(projectId, outputId, revision, draft), claimed = true)

    fun requireClaimed(projectId: String, outputId: String, revision: Long) =
        claims.requireClaimed(projectId, outputId, revision)

    fun clearClaimed(projectId: String, outputId: String, revision: Long) =
        claims.clearClaimed(projectId, outputId, revision)

    fun holdClaimed(projectId: String, outputId: String, revision: Long) =
        claims.clearClaimed(projectId, outputId, revision, hold = true)

    fun heldRecords(projectId: String, outputId: String): Map<String, String> =
        claims.heldRecords(projectId, outputId)

    fun save(projectId: String, outputId: String, revision: Long, draft: CreatorOutputCraftDraft) =
        claims.save(projectId, outputId, revision, root(projectId, outputId, revision, draft), claimed = false)

    fun clearExact(projectId: String, outputId: String, revision: Long) =
        claims.clearLegacy(projectId, outputId, revision)

    @Suppress("UNUSED_PARAMETER")
    fun clear(projectId: String, outputId: String, explicitDiscard: Boolean = false) =
        claims.clearLegacy(projectId, outputId)
}
