package com.framebynavin.app.data

import android.content.Context
import com.framebynavin.app.voice.VoiceIdeaRecording
import org.json.JSONObject
import java.io.File
import java.util.UUID

data class QuickCaptureDraft(
    val id: String = UUID.randomUUID().toString(),
    val generation: Long,
    val title: String = "",
    val notes: String = "",
    val recording: VoiceIdeaRecording? = null,
    val organization: QuickCaptureOrganization? = null,
) {
    val hasContent: Boolean get() = title.isNotBlank() || notes.isNotBlank() || recording != null
}

/** Optional metadata from the full New Idea editor. */
data class QuickCaptureOrganization(
    val topic: String,
    val category: IdeaCategory,
    val status: IdeaStatus,
    val potential: IdeaPotential,
    val platform: String,
    val format: String,
    val reminderAtMillis: Long,
    val reminderCadence: IdeaReminderCadence,
) {
    fun applyTo(idea: CreatorIdea): CreatorIdea = idea.copy(
        topic = topic.trim(), category = category, status = status, potential = potential,
        platformHint = platform, formatHint = format, reminderAtMillis = reminderAtMillis,
        reminderCadence = reminderCadence,
    )
    internal fun json(): JSONObject = JSONObject()
        .put("topic", topic).put("category", category.name).put("status", status.name)
        .put("potential", potential.name).put("platform", platform).put("format", format)
        .put("reminderAt", reminderAtMillis).put("cadence", reminderCadence.name)

    companion object {
        internal fun read(value: JSONObject): QuickCaptureOrganization = QuickCaptureOrganization(
            value.getString("topic"), IdeaCategory.valueOf(value.getString("category")),
            IdeaStatus.valueOf(value.getString("status")), IdeaPotential.valueOf(value.getString("potential")),
            value.getString("platform"), value.getString("format"), value.getLong("reminderAt"),
            IdeaReminderCadence.valueOf(value.getString("cadence")),
        )
    }
}

/** Device-local scratch work, deliberately excluded from portable/cloud creator backups.
 * Finalized audio stays in voice_ideas and is protected from orphan cleanup while referenced here.
 * A restore invalidates this journal; it can never become an edit in the restored generation.
 */
class QuickCaptureDraftStore(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("quick_capture_draft_v184", Context.MODE_PRIVATE)

    fun load(): QuickCaptureDraft? = synchronized(lock) {
        val raw = prefs.getString("draft", null) ?: return@synchronized null
        runCatching {
            val root = JSONObject(raw)
            require(root.getInt("version") == 1)
            val generation = root.getLong("generation")
            require(generation == CreatorDataGate.generation(context))
            val path = root.optString("audioPath")
            val recording = if (path.isBlank()) null else ownedRecording(path)?.let {
                VoiceIdeaRecording(it.absolutePath, root.optLong("audioDuration"), root.optString("audioMime", VoiceIdeaRecording.MIME_TYPE))
            }
            QuickCaptureDraft(root.getString("id"), generation, root.optString("title"), root.optString("notes"), recording,
                root.optJSONObject("organization")?.let { QuickCaptureOrganization.read(it) })
        }.getOrNull()
    }

    fun save(draft: QuickCaptureDraft) = synchronized(lock) {
        CreatorDataGate.checkGeneration(context, draft.generation)
        val root = JSONObject().put("version", 1).put("id", draft.id)
            .put("generation", draft.generation).put("title", draft.title).put("notes", draft.notes)
            .put("audioPath", draft.recording?.localPath.orEmpty())
            .put("audioDuration", draft.recording?.durationMillis ?: 0L)
            .put("audioMime", draft.recording?.mimeType ?: VoiceIdeaRecording.MIME_TYPE)
        draft.organization?.let { root.put("organization", it.json()) }
        // Small synchronous journal: closing immediately after typing must not lose a debounced edit.
        CreatorDataGate.withGeneration(context, draft.generation) {
            check(prefs.edit().putString("draft", root.toString()).commit()) { "Could not keep this draft. Keep the editor open and retry." }
        }
    }

    fun clear(draft: QuickCaptureDraft) = synchronized(lock) {
        val root = prefs.getString("draft", null)?.let { runCatching { JSONObject(it) }.getOrNull() }
        if (root != null && root.optString("id") == draft.id && root.optLong("generation", -1L) == draft.generation) {
            check(prefs.edit().remove("draft").commit()) { "Could not clear the saved draft." }
        }
    }

    /** Never delete an external path, another idea's saved audio, or audio after a restore. */
    fun discard(draft: QuickCaptureDraft, savedAudioPaths: Set<String>) {
        CreatorDataGate.checkGeneration(context, draft.generation)
        clear(draft)
        val savedCanonicalPaths = savedAudioPaths.mapNotNull {
            runCatching { File(it).canonicalPath }.getOrNull()
        }.toSet()
        draft.recording?.localPath?.let { path ->
            ownedRecording(path)?.takeIf { it.canonicalPath !in savedCanonicalPaths }?.delete()
        }
    }

    private fun ownedRecording(path: String): File? = runCatching {
        val file = File(path).canonicalFile
        file.takeIf { it.parentFile == File(context.filesDir, "voice_ideas").canonicalFile &&
            it.name.startsWith("voice_idea_") && it.extension == "m4a" &&
            !it.name.endsWith(".recording.m4a") && it.isFile && it.length() > 0L }
    }.getOrNull()

    companion object { private val lock = Any() }
}

/** Draft of an already saved idea. The immutable base fingerprint prevents
 * applying an interrupted edit to a different canonical revision. */
internal data class SavedIdeaEditDraft(
    val ideaId: String,
    val generation: Long,
    val baseFingerprint: String,
    val title: String,
    val notes: String,
    val organization: QuickCaptureOrganization,
) {
    fun applyTo(base: CreatorIdea): CreatorIdea = organization.applyTo(
        base.copy(title = title.trim().ifBlank { notes.trim().lineSequence().firstOrNull { it.isNotBlank() }?.take(120).orEmpty() },
            notes = notes.trim())
    ).let { if (base.projectTaskId.isNotBlank()) it.copy(status = base.status) else it }
}

internal class SavedIdeaEditDraftStore(context: Context) {
    private val context = context.applicationContext
    private val prefs = this.context.getSharedPreferences("quick_capture_draft_v184", Context.MODE_PRIVATE)
    private fun key(id: String) = "saved_idea_edit:" + id

    fun load(id: String): SavedIdeaEditDraft? = CreatorDataGate.withGeneration(context, CreatorDataGate.generation(context)) {
        val raw = prefs.getString(key(id), null) ?: return@withGeneration null
        val row = JSONObject(raw)
        check(row.getInt("version") == 1 && row.getString("id") == id) { "Unrecognized idea draft. Saved idea is unchanged." }
        if (row.getLong("generation") != CreatorDataGate.generation(context)) return@withGeneration null
        SavedIdeaEditDraft(id, row.getLong("generation"), row.getString("base"),
            row.getString("title"), row.getString("notes"), QuickCaptureOrganization.read(row.getJSONObject("organization")))
    }

    fun save(draft: SavedIdeaEditDraft) = CreatorDataGate.withGeneration(context, draft.generation) {
        val row = JSONObject().put("version", 1).put("id", draft.ideaId)
            .put("generation", draft.generation).put("base", draft.baseFingerprint)
            .put("title", draft.title).put("notes", draft.notes).put("organization", draft.organization.json())
        val previous = load(draft.ideaId)
        check(previous == null || previous.baseFingerprint == draft.baseFingerprint) {
            "An earlier draft is kept. Review it before writing a new draft."
        }
        check(prefs.edit().putString(key(draft.ideaId), row.toString()).commit()) { "Could not keep your edit. Keep the editor open." }
    }

    fun clear(draft: SavedIdeaEditDraft) = CreatorDataGate.withGeneration(context, draft.generation) {
        if (load(draft.ideaId) == draft)
            check(prefs.edit().remove(key(draft.ideaId)).commit()) { "Could not clear the saved edit." }
    }
}
