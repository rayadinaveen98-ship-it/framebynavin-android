package com.framebynavin.app.data

import android.content.Context
import org.json.JSONObject
import java.util.UUID

/** Shared claim protocol for the two output-specific journals. Storage keys,
 * payload format and restore epoch remain compatible with existing records.
 * All claim mutations are serialized by CreatorDataGate in this process. */
internal class ScopedOutputDraftJournal(
    context: Context,
    preferenceName: String,
    private val prefix: String,
    val generation: Long,
) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences(preferenceName, Context.MODE_PRIVATE)
    private data class Base(val key: String, val revision: Long)
    private data class Claim(val raw: String?, val marker: String?, var conflictKey: String? = null)
    private val claims = mutableMapOf<Base, Claim>()
    private fun key(project: String, output: String) =
        "$prefix:${project.length}:$project:${output.length}:$output"
    private fun marker(key: String) = "mutation:$key"
    private fun identity(root: JSONObject, project: String, output: String) =
        root.optString("projectId") == project && root.optString("outputId") == output
    private fun matches(root: JSONObject, project: String, output: String, revision: Long) =
        identity(root, project, output) && root.optLong("revision", -1L) == revision &&
            root.optLong("generation", -1L) == generation && root.optJSONObject("payload") != null
    private fun parse(raw: String?) = raw?.let { runCatching { JSONObject(it) }.getOrNull() }
    private fun validate(project: String, output: String, revision: Long) {
        require(project.isNotBlank() && output.isNotBlank() && revision >= 0L)
    }

    fun <T: Any> prepare(project: String, output: String, revision: Long, decode: (JSONObject) -> T?): T? {
        validate(project, output, revision)
        val key = key(project, output)
        return CreatorDataGate.withGeneration(app, generation, project) {
            val base = Base(key, revision)
            val raw = prefs.getString(key, null)
            val root = parse(raw)
            val recovered = if (root != null && matches(root, project, output, revision))
                runCatching { decode(root.getJSONObject("payload")) }.getOrNull() else null
            if (raw == null || recovered != null) {
                claims[base] = Claim(raw, prefs.getString(marker(key), null))
                return@withGeneration recovered
            }
            rejectNewer(root, project, output, revision)
            val next = UUID.randomUUID().toString()
            check(prefs.edit().putString("held:$key:${UUID.randomUUID()}", raw)
                .remove(key).putString(marker(key), next).commit()) { "Could not retain the earlier output draft." }
            claims[base] = Claim(null, next)
            null
        }
    }

    private fun rejectNewer(root: JSONObject?, project: String, output: String, revision: Long) {
        if (root != null && identity(root, project, output)) {
            val epoch = root.optLong("generation", -1L)
            check(epoch <= generation && (epoch != generation || root.optLong("revision", -1L) <= revision)) {
                "A newer output draft exists. Reopen the latest project."
            }
        }
    }

    fun save(project: String, output: String, revision: Long, root: JSONObject, claimed: Boolean) {
        validate(project, output, revision)
        check(matches(root, project, output, revision))
        val key = key(project, output)
        val submitted = root.toString()
        CreatorDataGate.withGeneration(app, generation, project) {
            val base = Base(key, revision)
            val raw = prefs.getString(key, null)
            val previous = parse(raw)
            val edit = prefs.edit()
            if (claimed) {
                val claim = checkNotNull(claims[base]) { "Open the exact output draft before editing." }
                if (claim.raw != raw || claim.marker != prefs.getString(marker(key), null)) {
                    val conflict = claim.conflictKey ?: "held:$key:conflict-${UUID.randomUUID()}"
                    check(edit.putString(conflict, submitted).commit()) { "Could not retain competing output draft." }
                    claim.conflictKey = conflict
                    error("Another editor changed this draft. Your submitted work was retained separately.")
                }
            } else if (raw != null && (previous == null || !matches(previous, project, output, revision))) {
                rejectNewer(previous, project, output, revision)
                edit.putString("held:$key:${UUID.randomUUID()}", raw)
            }
            val next = UUID.randomUUID().toString()
            check(edit.putString(key, submitted).putString(marker(key), next).commit()) {
                "Could not retain the output draft."
            }
            if (claimed) claims[base] = Claim(submitted, next)
        }
    }

    private fun verify(key: String, revision: Long, raw: String?): Claim {
        val claim = checkNotNull(claims[Base(key, revision)]) { "Output draft claim is unavailable." }
        check(claim.raw == raw && claim.marker == prefs.getString(marker(key), null)) {
            "Another editor changed this output draft."
        }
        return claim
    }

    fun requireClaimed(project: String, output: String, revision: Long) {
        val key = key(project, output)
        CreatorDataGate.withGeneration(app, generation, project) {
            val raw = prefs.getString(key, null)
            verify(key, revision, raw)
            check(raw != null && matches(JSONObject(raw), project, output, revision)) {
                "Submitted output draft no longer matches this editor."
            }
        }
    }

    fun clearClaimed(project: String, output: String, revision: Long, hold: Boolean = false) {
        val key = key(project, output)
        CreatorDataGate.withGeneration(app, generation, project) {
            val raw = prefs.getString(key, null)
            verify(key, revision, raw)
            if (raw == null) {
                check(!hold) { "No submitted draft to retain." }
                return@withGeneration
            }
            check(matches(JSONObject(raw), project, output, revision)) { "Draft identity changed." }
            val next = UUID.randomUUID().toString()
            val edit = prefs.edit()
            if (hold) edit.putString("held:$key:owner-${UUID.randomUUID()}", raw)
            check(edit.remove(key).putString(marker(key), next).commit()) {
                "Could not finish the exact output draft."
            }
            claims[Base(key, revision)] = Claim(null, next)
        }
    }

    /** Compatibility clears must invalidate independent claims, including
     * write-then-clear, while preserving incompatible earlier records. */
    fun clearLegacy(project: String, output: String, revision: Long? = null, strict: Boolean = false) {
        val key = key(project, output)
        CreatorDataGate.withGeneration(app, generation, project) {
            val raw = prefs.getString(key, null) ?: return@withGeneration
            val root = parse(raw)
            if (revision != null) {
                check(root != null && identity(root, project, output)) {
                    "Output draft identity changed. Keep the existing record."
                }
            }
            val same = root != null && identity(root, project, output) &&
                root.optLong("generation", -1L) == generation &&
                (revision == null || matches(root, project, output, revision))
            if (!same) {
                check(!strict) { "Draft changed or belongs to another workspace revision." }
                return@withGeneration
            }
            check(prefs.edit().remove(key).putString(marker(key), UUID.randomUUID().toString()).commit()) {
                "Could not clear the output draft."
            }
        }
    }

    fun heldRecords(project: String, output: String): Map<String, String> =
        CreatorDataGate.withGeneration(app, generation, project) {
            val prefix = "held:" + key(project, output) + ":"
            prefs.all.entries.mapNotNull { (source, value) ->
                val suffix = source.removePrefix(prefix)
                val raw = value as? String ?: return@mapNotNull null
                val root = parse(raw) ?: return@mapNotNull null
                if (source.startsWith(prefix) && suffix.isNotBlank() && ':' !in suffix &&
                    identity(root, project, output)) source to raw else null
            }.toMap()
        }
}
