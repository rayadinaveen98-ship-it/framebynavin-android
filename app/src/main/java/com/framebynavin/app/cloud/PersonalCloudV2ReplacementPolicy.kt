package com.framebynavin.app.cloud

import com.framebynavin.app.personal.*
import com.framebynavin.app.reminders.ReminderMusicMode
import java.security.MessageDigest

/** Exact replacement of covered working records only. Read-only proposal.
 * This deliberately does not reuse additive native journal authority.
 * Uncovered domains and photo identities must survive byte-for-byte.
 */
internal object PersonalCloudV2ReplacementPolicy {
    data class ChangeCounts(val added: Int, val edited: Int, val removed: Int)
    data class Review(
        val components: V300PersonalComponents,
        val originalDigest: String,
        val targetDigest: String,
        val reminders: ChangeCounts,
        val completions: ChangeCounts,
        val challenges: ChangeCounts,
    )

    private fun portableReminder(record: PersonalReminder): PersonalReminder {
        val clean = PersonalBackupPolicy.resetDeviceLeases(listOf(record)).single()
        return if (clean.voiceMusicMode == ReminderMusicMode.CUSTOM)
            clean.copy(voiceMusicMode = ReminderMusicMode.PIANO, voiceMusicUri = "")
        else clean.copy(voiceMusicUri = "")
    }

    private fun <T> counts(old: List<T>, new: List<T>, key: (T) -> String): ChangeCounts {
        val before = old.associateBy(key)
        val after = new.associateBy(key)
        require(before.size == old.size && after.size == new.size)
        return ChangeCounts(
            added = after.keys.count { it !in before },
            edited = after.keys.count { it in before && before[it] != after[it] },
            removed = before.keys.count { it !in after },
        )
    }

    fun propose(baseline: V301LocalRecoverySnapshot, head: PersonalCloudHead): Review {
        require(baseline.localIntegrityVerified && head.revision > 0)
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(head.payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        require(hash == head.payloadSha256)
        val incoming = PersonalCloudPortableSnapshotCodec.decode(head.payload)
        require(!incoming.legacyPersonalOnly) { "Legacy copy cannot authorize challenge deletion" }
        val old = baseline.components
        val oldPersonal = PersonalCompletionBackupCodec.decode(old.personal)
        val oldHabits = Phase1HabitCodec.decode(requireNotNull(old.singleActivityChallenges))
        val newPersonal = PersonalCompletionBackupCodec.decode(incoming.personalJson)
        val newHabits = incoming.singleActivityChallenges()
        require(newPersonal.reminders.all { portableReminder(it) == it })
        require(newHabits.all { PersonalCloudHabitPortablePolicy.project(it) == it })
        val oldReminders = oldPersonal.reminders.associateBy { it.id }
        val oldChallenges = oldHabits.associateBy { it.id }
        // Preserve device-local fields only for unchanged portable records.
        // Changed records adopt portable settings; consent must disclose this.
        val targetReminders = newPersonal.reminders.map { remote ->
            oldReminders[remote.id]?.takeIf { portableReminder(it) == remote } ?: remote
        }
        val targetHabits = newHabits.map { remote ->
            oldChallenges[remote.id]?.takeIf {
                PersonalCloudHabitPortablePolicy.project(it) == remote
            } ?: remote
        }
        val targetPersonal = PersonalCompletionBackupSnapshot(targetReminders, newPersonal.completions)
        val ids = targetReminders.mapTo(HashSet()) { it.id }
        val spaces = V303SpaceReceiptArchiveCodec.decode(old.spaces, oldPersonal)
        val groups = V298ReminderGroupCodec.decode(old.groups)
        PersonalLinkedReferencePolicy.requireRetained(ids,
            groups.flatMapTo(HashSet()) { it.reminderIds },
            spaces.links.mapTo(HashSet()) { it.reminderId })
        // Exact old Space Done entries must still have their original receipt.
        // Never erase them to make an incompatible cloud replacement fit.
        require(V303SpaceReceiptArchiveCodec.decode(old.spaces, targetPersonal) == spaces)
        val spaceIds = spaces.spaces.mapTo(HashSet()) { it.id }
        val groupIds = groups.mapTo(HashSet()) { it.id }
        require(targetHabits.all {
            (it.linkedSpaceId == null || it.linkedSpaceId in spaceIds) &&
            (it.linkedGroupId == null || it.linkedGroupId in groupIds)
        }) { "Missing local Space or Group dependency; full recovery required" }
        V297ChallengeCodec.decode(old.challenges)
        val target = old.copy(
            personal = PersonalCompletionBackupCodec.encode(targetReminders, newPersonal.completions),
            singleActivityChallenges = Phase1HabitCodec.encode(targetHabits),
        )
        return Review(
            target,
            Phase1V2RestoreFingerprint.calculate(old, baseline.photos),
            Phase1V2RestoreFingerprint.calculate(target, baseline.photos),
            counts(oldPersonal.reminders.map(::portableReminder), newPersonal.reminders) { it.id },
            counts(oldPersonal.completions, newPersonal.completions) { it.stableKey },
            counts(oldHabits.map(PersonalCloudHabitPortablePolicy::project), newHabits) { it.id },
        )
    }
}
