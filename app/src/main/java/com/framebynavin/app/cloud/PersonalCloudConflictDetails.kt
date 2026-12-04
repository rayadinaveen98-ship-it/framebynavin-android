package com.framebynavin.app.cloud

import com.framebynavin.app.personal.*
import org.json.JSONObject
import java.time.Instant

/** Local-only comparison of the exact two portable copies, independent of
 * whether the cloud copy can be installed on this phone. No write authority. */
internal object PersonalCloudConflictDetails {
    data class Field(val name: String, val phone: String?, val cloud: String?)
    data class Record(val domain: String, val id: String, val label: String,
        val change: String, val fields: List<Field>)
    data class Review(val legacyCloud: Boolean, val records: List<Record>)

    private val localFields = setOf("source", "id", "voiceMusicUri", "pendingToken",
        "presentedToken", "pendingOccurrenceMillis", "pendingFireAtMillis",
        "presentedAtMillis", "followUpSentToken", "followUpSentOccurrenceMillis",
        "snoozedUntilMillis", "autoRetryCount", "autoRetryScheduledAtMillis",
        "snoozedDay", "snoozedUntil")

    private fun fields(raw: String): Map<String, String> {
        val record = JSONObject(raw).getJSONArray("items").getJSONObject(0)
        return record.keys().asSequence().filter { it !in localFields }.associateWith { key ->
            val value = record.get(key)
            if (key.endsWith("Millis") && value is Number && key in setOf(
                    "createdAtMillis", "updatedAtMillis", "lastAcknowledgedOccurrenceMillis",
                    "lastMissedOccurrenceMillis", "lastResponseAtMillis")) {
                if (value.toLong() == 0L) "None" else Instant.ofEpochMilli(value.toLong()).toString()
            } else if (value == JSONObject.NULL) "None" else value.toString()
        }
    }

    private fun <T> compare(domain: String, phone: List<T>, cloud: List<T>,
        id: (T) -> String, label: (T) -> String, values: (T) -> Map<String, String>): List<Record> {
        val left = phone.associateBy(id)
        val right = cloud.associateBy(id)
        require(left.size == phone.size && right.size == cloud.size)
        return (left.keys + right.keys).sorted().mapNotNull { key ->
            val a = left[key]
            val b = right[key]
            if (a == b) return@mapNotNull null
            val av = a?.let(values).orEmpty()
            val bv = b?.let(values).orEmpty()
            val differences = (av.keys + bv.keys).sorted().mapNotNull { name ->
                if (av[name] == bv[name]) null else Field(name, av[name], bv[name])
            }
            Record(domain, key, label(requireNotNull(a ?: b)),
                when { a == null -> "Cloud only"; b == null -> "Phone only"; else -> "Different" },
                differences)
        }
    }

    fun compare(phonePayload: String, cloudPayload: String): Review {
        val phone = PersonalCloudPortableSnapshotCodec.decode(phonePayload)
        val cloud = PersonalCloudPortableSnapshotCodec.decode(cloudPayload)
        require(!phone.legacyPersonalOnly)
        val a = PersonalCompletionBackupCodec.decode(phone.personalJson)
        val b = PersonalCompletionBackupCodec.decode(cloud.personalJson)
        val names = (b.reminders + a.reminders).associate { it.id to it.title }
        val reminders = compare("Reminder", a.reminders, b.reminders, { it.id }, { it.title }) {
            fields(PersonalReminderCodec.encode(listOf(it)))
        }
        val receipts = compare("Done receipt", a.completions, b.completions,
            { it.stableKey }, { names[it.reminderId] ?: it.reminderId }) {
            mapOf("Occurrence (UTC)" to Instant.ofEpochMilli(it.occurrenceMillis).toString(),
                "Confirmed at (UTC)" to Instant.ofEpochMilli(it.doneAtMillis).toString())
        }
        // Legacy is UNKNOWN coverage, never an empty challenge copy.
        val challenges = if (cloud.legacyPersonalOnly) emptyList() else compare(
            "21-day challenge", phone.singleActivityChallenges(), cloud.singleActivityChallenges(),
            { it.id }, { it.activity }) { fields(Phase1HabitCodec.encode(listOf(it))) }
        return Review(cloud.legacyPersonalOnly, reminders + receipts + challenges)
    }
}
