package com.framebynavin.app.personal

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Group membership stores only Personal reminder IDs. No reminder is copied,
 * rescheduled, changed or deleted by group operations. Fail closed on corruption.
 */
private val Context.v298GroupsDataStore by preferencesDataStore(
    name = "backlot_personal_reminder_groups_v1",
)
private val groupMutationMutex = Mutex()

internal class V298ReminderGroupStore(context: Context) {
    private val app = context.applicationContext
    private val data = app.v298GroupsDataStore
    private val primary = stringPreferencesKey("groups_v1")
    private val lastGood = stringPreferencesKey("groups_last_good_v1")

    val groupsFlow: Flow<List<V298ReminderGroup>> = data.data.map { prefs ->
        val raw = prefs[primary]
        if (raw == null) {
            check(prefs[lastGood] == null) {
                "Group primary missing while recovery copy exists; refusing empty replacement"
            }
            emptyList()
        } else readChecked(raw)
    }
    suspend fun load(): List<V298ReminderGroup> = groupsFlow.first()

    suspend fun create(group: V298ReminderGroup): List<V298ReminderGroup> =
        mutate { current ->
            val checked = group.checked()
            require(current.none { it.id == checked.id }) { "Group ID already exists" }
            current + checked
        }

    suspend fun update(
        id: String,
        transform: (V298ReminderGroup) -> V298ReminderGroup,
    ): List<V298ReminderGroup> = mutate { current ->
        val index = current.indexOfFirst { it.id == id }
        require(index >= 0) { "Group was not found" }
        val replacement = transform(current[index]).checked()
        require(replacement.id == id) { "Group ID may not change" }
        current.toMutableList().also { it[index] = replacement }
    }

    /** Removes the group only; the linked Personal reminders remain in their store. */
    suspend fun deleteGroup(id: String): List<V298ReminderGroup> = mutate { current ->
        require(current.any { it.id == id }) { "Group was not found" }
        current.filterNot { it.id == id }
    }

    suspend fun mutate(
        preservePreviousForRecovery: Boolean = true,
        change: (List<V298ReminderGroup>) -> List<V298ReminderGroup>,
    ): List<V298ReminderGroup> = StabilizationPersonalMutationGate.withOwnerMutation(app) {
        groupMutationMutex.withLock {
        var result = emptyList<V298ReminderGroup>()
        data.edit { prefs ->
            val oldRaw = prefs[primary]
            val current = if (oldRaw == null) {
                check(prefs[lastGood] == null) {
                    "Group recovery copy exists. Refusing to replace a missing primary."
                }
                emptyList()
            } else readChecked(oldRaw)
            val updated = change(current)
            val serialized = V298ReminderGroupCodec.encode(updated)
            if (updated != current) {
                prefs[lastGood] = if (preservePreviousForRecovery)
                    oldRaw ?: V298ReminderGroupCodec.encode(emptyList())
                else serialized
                prefs[primary] = serialized
            }
            if (!preservePreviousForRecovery) {
                // The stored original must also be the recovery copy after
                // an idempotent owner inverse; never retain imported target.
                // Even an unchanged empty collection must materialize both
                // revisions together. Never create an orphan recovery copy.
                prefs[primary] = serialized
                prefs[lastGood] = serialized
            }
            result = updated
        }
        result
        }
    }

    /** Idempotent deletion cleanup. Filter both revisions independently;
     * keep unrelated previous group history and never remove an entire group.
     */
    internal suspend fun removeDeletedReminderLinks(ids: Set<String>) =
        StabilizationPersonalMutationGate.withOwnerMutation(app) {
            groupMutationMutex.withLock {
                data.edit { prefs ->
                    val raw = prefs[primary]
                    check(raw != null || prefs[lastGood] == null) {
                        "Group primary missing; preserve recovery evidence"
                    }
                    fun filtered(value: String): String {
                        val old = readChecked(value)
                        val next = old.map { group ->
                            val remaining = group.reminderIds.filterNot { it in ids }
                            if (remaining == group.reminderIds) group else group.copy(
                                reminderIds = remaining,
                                updatedAtMillis = maxOf(group.updatedAtMillis, System.currentTimeMillis()),
                            ).checked()
                        }
                        return if (next == old) value else V298ReminderGroupCodec.encode(next)
                    }
                    raw?.let { prefs[primary] = filtered(it) }
                    prefs[lastGood]?.let { prefs[lastGood] = filtered(it) }
                }
                check(load().none { group -> group.reminderIds.any { it in ids } })
            }
        }

    /** An explicit owner export of groups/IDs only, NOT a complete reminder backup. */
    suspend fun exportJson(): String = groupMutationMutex.withLock {
        val prefs = data.data.first()
        val raw = prefs[primary]
        V298ReminderGroupCodec.encode(if (raw == null) {
            check(prefs[lastGood] == null) {
                "Incomplete group data; cannot export"
            }
            emptyList()
        } else readChecked(raw))
    }

    fun validateImport(raw: String): List<V298ReminderGroup> =
        V298ReminderGroupCodec.decode(raw)

    /** Owner must approve the import preview; never overwrite existing IDs. */
    suspend fun importMissingAfterApproval(raw: String): List<V298ReminderGroup> {
        val incoming = validateImport(raw)
        return mutate { current -> V298ReminderGroupMergePolicy.addMissing(current, incoming) }
    }

    /** Only the separately journaled original Personal v2 inverse may call. */
    internal suspend fun replaceFromApprovedV2OriginalRollback(
        authenticatedOriginal: String,
    ): List<V298ReminderGroup> {
        StabilizationPersonalMutationGate.requireActiveRecovery(app)
        val verified = validateImport(authenticatedOriginal)
        return mutate(preservePreviousForRecovery = false) { verified }
    }

    suspend fun validatedPreviousRevision(): List<V298ReminderGroup>? =
        data.data.first()[lastGood]?.let { readChecked(it) }

    private fun readChecked(raw: String): List<V298ReminderGroup> =
        try { V298ReminderGroupCodec.decode(raw) }
        catch (e: Exception) {
            throw IllegalStateException(
                "Reminder groups could not be read. Nothing was changed; an earlier revision may exist.",
                e,
            )
        }
}
