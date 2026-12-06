package com.framebynavin.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import java.io.File
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray
import org.json.JSONObject

private val Context.ideaVaultDataStore by preferencesDataStore(name = "idea_vault_v09")

private val ideaVaultMutationMutex = Mutex()
class IdeaVaultStore(private val context: Context) {
    private val mutationMutex = ideaVaultMutationMutex

    private val ideasKey = stringPreferencesKey("ideas_json")
    private val backupKey = stringPreferencesKey("ideas_json_last_good")

    private suspend fun saveUnlocked(ideas: List<CreatorIdea>) {
        val encoded = encode(ideas)
        context.ideaVaultDataStore.edit { prefs ->
            prefs[ideasKey]?.let { previous ->
                if (runCatching { decode(previous) }.isSuccess) prefs[backupKey] = previous
            }
            prefs[ideasKey] = encoded
        }
    }

    val ideasFlow: Flow<List<CreatorIdea>> = context.ideaVaultDataStore.data.map { prefs ->
        val raw = prefs[ideasKey] ?: return@map emptyList()
        runCatching { decode(raw) }.getOrElse { cause ->
            val backup = prefs[backupKey] ?: throw IllegalStateException("Idea data is unreadable. The original has been retained.", cause)
            runCatching { decode(backup) }.getOrElse { throw IllegalStateException("Both idea copies are unreadable.", it) }
        }
    }

    suspend fun load(): List<CreatorIdea> = ideasFlow.first()

    suspend fun save(ideas: List<CreatorIdea>)= CreatorDataGate.transaction {
        mutationMutex.withLock {
            saveUnlocked(ideas)
        }
    }

    suspend fun mutate(transform: (List<CreatorIdea>) -> List<CreatorIdea>): List<CreatorIdea> = CreatorDataGate.transaction {
        mutationMutex.withLock {
            val latest = load()
            val updated = transform(latest)
            if (updated != latest) {
                saveUnlocked(updated)
                cleanupRemovedOrReplacedRecordings(latest, updated)
            }
            updated
        }
    }

    /** Remove only obsolete project references from both stored revisions.
     * Do not run audio cleanup or rewrite unrelated idea fields.
     */
    internal suspend fun unlinkDeletedProjects(projectIds: Set<String>) =
        CreatorDataGate.transaction {
            mutationMutex.withLock {
                if (projectIds.isEmpty()) return@withLock
                context.ideaVaultDataStore.edit { prefs ->
                    val raw = prefs[ideasKey]
                    check(raw != null || prefs[backupKey] == null) {
                        "Idea primary missing; preserve existing recovery evidence"
                    }
                    fun redact(value: String): String {
                        decode(value)
                        val rows = JSONArray(value)
                        var changed = false
                        for (i in 0 until rows.length()) {
                            val idea = rows.getJSONObject(i)
                            if (idea.optString("projectTaskId") in projectIds) {
                                idea.put("projectTaskId", "")
                                changed = true
                            }
                        }
                        return if (changed) rows.toString() else value
                    }
                    raw?.let { prefs[ideasKey] = redact(it) }
                    prefs[backupKey]?.let { prefs[backupKey] = redact(it) }
                }
            }
        }

    /** Append a quick capture against the latest vault, never a previously loaded list.
     * The caller captures the epoch before queuing work so a restore cannot replay an old edit.
     */
    suspend fun capture(idea: CreatorIdea, expectedGeneration: Long): CreatorIdea =
        CreatorDataGate.readyTransaction(context) {
            CreatorDataGate.checkGeneration(context, expectedGeneration)
            val normalized = idea.copy(
                title = idea.title.trim(),
                tags = idea.tags.map { it.trim() }.filter { it.isNotBlank() }.distinct(),
            )
            require(normalized.id.isNotBlank() && normalized.title.isNotBlank()) {
                "An idea needs an id and title"
            }
            mutate { current ->
                if (current.any { it.id == normalized.id }) {
                    throw CreatorWriteConflict("This idea was already saved. Review the latest vault before retrying.")
                }
                listOf(normalized) + current
            }
            normalized
        }

    suspend fun applyDelta(base: List<CreatorIdea>, desired: List<CreatorIdea>, expectedGeneration: Long): List<CreatorIdea> = CreatorDataGate.transaction {
        mutationMutex.withLock {
            if (CreatorDataGate.generation(context) != expectedGeneration)
                throw CreatorWriteConflict("An older idea edit was cancelled after restore")
            val latest = load()
            val updated = CreatorDeltaEngine.merge(base, desired, latest) { it.id }
            saveUnlocked(updated)
            cleanupRemovedOrReplacedRecordings(latest, updated)
            updated
        }
    }

    suspend fun exportJson(): String = encode(load())

    suspend fun importJson(raw: String): List<CreatorIdea> {
        val decoded = decode(raw)
        save(decoded)
        return decoded
    }

    fun validateJson(raw: String): Int = decode(raw).size

    /**
     * Removes only recordings owned by Backlot after the new vault state is durably written.
     * Import/restore uses save() directly and intentionally never destroys local audio as a side effect.
     */
    private fun cleanupRemovedOrReplacedRecordings(before: List<CreatorIdea>, after: List<CreatorIdea>) {
        val afterById = after.associateBy { it.id }
        before.forEach { previous ->
            val oldPath = previous.audioLocalPath.takeIf { it.isNotBlank() } ?: return@forEach
            val currentPath = afterById[previous.id]?.audioLocalPath.orEmpty()
            if (oldPath != currentPath) deleteOwnedFinalRecording(oldPath)
        }
    }

    private fun deleteOwnedFinalRecording(path: String) {
        runCatching {
            val root = File(context.filesDir, VOICE_IDEA_DIRECTORY).canonicalFile
            val target = File(path).canonicalFile
            val isOwnedFinalRecording = target.parentFile == root &&
                target.isFile &&
                target.name.startsWith(VOICE_IDEA_FILE_PREFIX) &&
                target.name.endsWith(VOICE_IDEA_FINAL_SUFFIX, ignoreCase = true) &&
                !target.name.endsWith(VOICE_IDEA_WORKING_SUFFIX, ignoreCase = true)
            if (isOwnedFinalRecording) target.delete()
        }
    }

    internal fun revisionFingerprint(idea: CreatorIdea): String =
        java.security.MessageDigest.getInstance("SHA-256")
            .digest(encode(listOf(idea)).toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private fun encode(ideas: List<CreatorIdea>): String {
        val array = JSONArray()
        ideas.forEach { idea ->
            array.put(
                JSONObject()
                    .put("id", idea.id)
                    .put("title", idea.title)
                    .put("topic", idea.topic)
                    .put("category", idea.category.name)
                    .put("status", idea.status.name)
                    .put("potential", idea.potential.name)
                    .put("platformHint", idea.platformHint)
                    .put("formatHint", idea.formatHint)
                    .put("notes", idea.notes)
                    .put("createdAtMillis", idea.createdAtMillis)
                    .put("updatedAtMillis", idea.updatedAtMillis)
                    .put("projectTaskId", idea.projectTaskId)
                    .put("sourceRefId", idea.sourceRefId)
                    .put("reminderAtMillis", idea.reminderAtMillis)
                    .put("reminderCadence", idea.reminderCadence.name)
                    .put("captureType", idea.captureType.name)
                    .put("audioLocalPath", idea.audioLocalPath)
                    .put("audioRemoteUrl", idea.audioRemoteUrl)
                    .put("audioDurationMillis", idea.audioDurationMillis)
                    .put("audioMimeType", idea.audioMimeType)
                    .put("audioSyncState", idea.audioSyncState.name)
                    .put("transcript", idea.transcript)
                    .put("transcriptionState", idea.transcriptionState.name)
                    .put("transcriptionError", idea.transcriptionError)
                    .put("tags", JSONArray().apply { idea.tags.forEach { put(it) } })
                    .put("trashedAtMillis", idea.trashedAtMillis)
            )
        }
        return array.toString()
    }

    private fun decode(raw: String): List<CreatorIdea> {
        val array = JSONArray(raw)
        return buildList {
            for (i in 0 until array.length()) {
                val item = array.getJSONObject(i)
                val id = item.optString("id").trim()
                val title = item.optString("title").trim()
                require(id.isNotBlank()) { "Idea $i has no id" }
                require(title.isNotBlank()) { "Idea $i has no title" }
                val transcript = item.optString("transcript", "")
                val legacyTranscriptionState = if (transcript.isNotBlank()) {
                    IdeaTranscriptionState.COMPLETED
                } else {
                    IdeaTranscriptionState.NOT_REQUESTED
                }
                val transcriptionState = item.optString("transcriptionState", "")
                    .trim()
                    .takeIf { it.isNotBlank() }
                    ?.let { rawState ->
                        runCatching { IdeaTranscriptionState.valueOf(rawState) }
                            .getOrDefault(legacyTranscriptionState)
                    }
                    ?: legacyTranscriptionState
                add(
                    CreatorIdea(
                        id = id,
                        title = title,
                        topic = item.optString("topic", ""),
                        category = runCatching {
                            IdeaCategory.valueOf(item.optString("category", IdeaCategory.CINEMATIC_ANALYSIS.name))
                        }.getOrDefault(IdeaCategory.CINEMATIC_ANALYSIS),
                        status = runCatching {
                            IdeaStatus.valueOf(item.optString("status", IdeaStatus.INBOX.name))
                        }.getOrDefault(IdeaStatus.INBOX),
                        potential = runCatching {
                            IdeaPotential.valueOf(item.optString("potential", IdeaPotential.MEDIUM.name))
                        }.getOrDefault(IdeaPotential.MEDIUM),
                        platformHint = item.optString("platformHint", "YouTube"),
                        formatHint = item.optString("formatHint", "Long-form"),
                        notes = item.optString("notes", ""),
                        createdAtMillis = item.optLong("createdAtMillis", System.currentTimeMillis()),
                        updatedAtMillis = item.optLong("updatedAtMillis", System.currentTimeMillis()),
                        projectTaskId = item.optString("projectTaskId", ""),
                        sourceRefId = item.optString("sourceRefId", ""),
                        reminderAtMillis = item.optLong("reminderAtMillis", 0L),
                        reminderCadence = runCatching {
                            IdeaReminderCadence.valueOf(item.optString("reminderCadence", IdeaReminderCadence.ONCE.name))
                        }.getOrDefault(IdeaReminderCadence.ONCE),
                        captureType = runCatching {
                            IdeaCaptureType.valueOf(item.optString("captureType", IdeaCaptureType.TEXT.name))
                        }.getOrDefault(IdeaCaptureType.TEXT),
                        audioLocalPath = item.optString("audioLocalPath", ""),
                        audioRemoteUrl = item.optString("audioRemoteUrl", ""),
                        audioDurationMillis = item.optLong("audioDurationMillis", 0L),
                        audioMimeType = item.optString("audioMimeType", ""),
                        audioSyncState = runCatching {
                            IdeaAudioSyncState.valueOf(item.optString("audioSyncState", IdeaAudioSyncState.NONE.name))
                        }.getOrDefault(IdeaAudioSyncState.NONE),
                        transcript = transcript,
                        transcriptionState = transcriptionState,
                        transcriptionError = item.optString("transcriptionError", ""),
                        trashedAtMillis = item.optLong("trashedAtMillis", 0L).coerceAtLeast(0L),
                        tags = item.optJSONArray("tags")?.let { tags ->
                            buildList {
                                for (index in 0 until tags.length()) {
                                    tags.optString(index).trim().takeIf { it.isNotBlank() }?.let(::add)
                                }
                            }
                        } ?: emptyList(),
                    )
                )
            }
        }
    }

    companion object {
        private const val VOICE_IDEA_DIRECTORY = "voice_ideas"
        private const val VOICE_IDEA_FILE_PREFIX = "voice_idea_"
        private const val VOICE_IDEA_WORKING_SUFFIX = ".recording.m4a"
        private const val VOICE_IDEA_FINAL_SUFFIX = ".m4a"
    }
}
