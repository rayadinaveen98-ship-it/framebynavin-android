package com.framebynavin.app.data

import android.content.Context
import org.json.JSONObject

/** Non-authoritative UX05.1E local journal; no publication or project data writes. */
data class CreatorOutputLearningDraft(
    val expectation: String = "",
    val observedOutcome: String = "",
    val whatWorked: String = "",
    val improveNext: String = "",
    val nextAction: String = "",
    val metricLabel: String = "",
    val metricValue: String = "",
    val metricSource: String = "",
) {
    fun hasContent(): Boolean = listOf(
        expectation, observedOutcome, whatWorked, improveNext, nextAction,
        metricLabel, metricValue, metricSource,
    ).any { it.isNotBlank() }
}

/**
 * Mirrors the existing Stage Desk draft epoch/revision fence. Stale drafts are
 * retained in preferences, not applied to a different project revision or
 * a new restore generation. Explicit output learning snapshots are saved only
 * by TaskStore.appendOutputLearning, never by this journal.
 */
class CreatorOutputLearningDraftStore(
    context: Context,
    expectedGeneration: Long = CreatorDataGate.generation(context.applicationContext),
) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(
        "creator_output_learning_drafts_ux051e", Context.MODE_PRIVATE,
    )
    private val openedGeneration = expectedGeneration

    private fun key(projectId: String, outputId: String) =
        "learning:${projectId.length}:$projectId:${outputId.length}:$outputId"

    fun load(projectId: String, outputId: String, revision: Long): CreatorOutputLearningDraft? {
        val raw = prefs.getString(key(projectId, outputId), null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            if (root.optString("projectId") != projectId ||
                root.optString("outputId") != outputId ||
                root.optLong("revision", -1L) != revision ||
                root.optLong("generation", -1L) != openedGeneration ||
                CreatorDataGate.generation(app) != openedGeneration
            ) return@runCatching null

            val value = root.getJSONObject("payload")
            decode(value)
        }.getOrNull()
    }

    private val claims = ScopedOutputDraftJournal(app, "creator_output_learning_drafts_ux051e", "learning", openedGeneration)

    private fun decode(value: JSONObject): CreatorOutputLearningDraft =
        CreatorOutputLearningDraft(
            expectation = value.optString("expectation"),
            observedOutcome = value.optString("observedOutcome"),
            whatWorked = value.optString("whatWorked"),
            improveNext = value.optString("improveNext"),
            nextAction = value.optString("nextAction"),
            metricLabel = value.optString("metricLabel"),
            metricValue = value.optString("metricValue"),
            metricSource = value.optString("metricSource"),
        )

    private fun encode(draft: CreatorOutputLearningDraft): JSONObject =
        JSONObject()
            .put("expectation", draft.expectation)
            .put("observedOutcome", draft.observedOutcome)
            .put("whatWorked", draft.whatWorked)
            .put("improveNext", draft.improveNext)
            .put("nextAction", draft.nextAction)
            .put("metricLabel", draft.metricLabel)
            .put("metricValue", draft.metricValue)
            .put("metricSource", draft.metricSource)

    private fun root(projectId: String, outputId: String, revision: Long, draft: CreatorOutputLearningDraft): JSONObject =
        JSONObject()
            .put("projectId", projectId)
            .put("outputId", outputId)
            .put("revision", revision)
            .put("generation", openedGeneration)
            .put("payload", encode(draft))

    /** Exact claim opened only by a writable editor. Non-round-tripping records
     * are retained intact for explicit review, not silently normalized. */
    fun prepare(projectId: String, outputId: String, revision: Long): CreatorOutputLearningDraft? =
        claims.prepare(projectId, outputId, revision) { payload ->
            decode(payload).takeIf { encode(it).toString() == payload.toString() }
        }

    fun saveClaimed(projectId: String, outputId: String, revision: Long, draft: CreatorOutputLearningDraft) =
        claims.save(projectId, outputId, revision, root(projectId, outputId, revision, draft), claimed = true)

    fun requireClaimed(projectId: String, outputId: String, revision: Long) =
        claims.requireClaimed(projectId, outputId, revision)

    fun clearClaimed(projectId: String, outputId: String, revision: Long) =
        claims.clearClaimed(projectId, outputId, revision)

    fun holdClaimed(projectId: String, outputId: String, revision: Long) =
        claims.clearClaimed(projectId, outputId, revision, hold = true)

    fun heldRecords(projectId: String, outputId: String): Map<String, String> =
        claims.heldRecords(projectId, outputId)

    fun save(projectId: String, outputId: String, revision: Long, draft: CreatorOutputLearningDraft) =
        claims.save(projectId, outputId, revision, root(projectId, outputId, revision, draft), claimed = false)

    fun clear(projectId: String, outputId: String, revision: Long) =
        claims.clearLegacy(projectId, outputId, revision, strict = true)

    fun clearSaved(projectId: String, outputId: String, savedFromRevision: Long) =
        clear(projectId, outputId, savedFromRevision)
}
