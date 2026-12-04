package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import com.framebynavin.app.personal.PersonalBackupTransfer
import com.framebynavin.app.personal.PersonalCompletionBackupCodec
import com.framebynavin.app.personal.Phase1HabitChallenge
import com.framebynavin.app.personal.Phase1HabitCodec
import com.framebynavin.app.personal.Phase1HabitStore
import com.framebynavin.app.personal.StabilizationPersonalMutationGate
import com.framebynavin.app.reminders.ReminderMusicMode
import java.security.MessageDigest

/**
 * Capture the existing v2 JSON sync bundle from a single stable Personal
 * snapshot. This is NOT the complete encrypted archive and must not be
 * advertised as including Spaces, Groups, legacy challenges or photo bytes.
 *
 * No network, cursor update, restore or automatic activation here. The
 * legacy sync guard remains until server/version and restore safety gates.
 */
internal class PersonalCloudV2SnapshotSource(context: Context) {
    private val app = context.applicationContext

    internal suspend fun capture(): PersonalCloudV2Snapshot =
        StabilizationPersonalMutationGate.withStableSnapshot(app) {
            check(!V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
                "Resolve existing recovery before capturing Personal cloud data"
            }
            val personal = PersonalBackupTransfer(app).exportForCloud()
            val habits = Phase1HabitCodec.decode(Phase1HabitStore(app).exportJson())
            val portableHabits = Phase1HabitCodec.encode(
                habits.map(PersonalCloudHabitPortablePolicy::project),
            )
            val payload = PersonalCloudPortableSnapshotCodec.encode(personal, portableHabits)
            val decoded = PersonalCloudPortableSnapshotCodec.decode(payload)
            val reminders = PersonalCompletionBackupCodec.decode(decoded.personalJson)
            val verifiedHabits = decoded.singleActivityChallenges()
            check(!decoded.legacyPersonalOnly &&
                verifiedHabits == habits.map(PersonalCloudHabitPortablePolicy::project))
            PersonalCloudV2Snapshot(
                payload = payload,
                sha256 = MessageDigest.getInstance("SHA-256")
                    .digest(payload.toByteArray(Charsets.UTF_8))
                    .joinToString("") { "%02x".format(it) },
                reminderCount = reminders.reminders.size,
                completionCount = reminders.completions.size,
                challengeCount = verifiedHabits.size,
                challengeDoneCount = verifiedHabits.sumOf { it.confirmations.size },
                linkedChallengeCount = verifiedHabits.count {
                    it.linkedSpaceId != null || it.linkedGroupId != null
                },
            )
        }
}

internal data class PersonalCloudV2Snapshot(
    val payload: String,
    val sha256: String,
    val reminderCount: Int,
    val completionCount: Int,
    val challengeCount: Int,
    val challengeDoneCount: Int,
    val linkedChallengeCount: Int,
) {
    val isEmpty: Boolean get() =
        reminderCount == 0 && completionCount == 0 && challengeCount == 0
}

/** Preserve exact Done receipts and notes. Device-only grants and occurrence
 * snooze are not portable sync state. Retain Space/Group references, never
 * silently detach them; restore must validate their destination dependencies.
 * This projection is not used for native rollback escrow.
 */
internal object PersonalCloudHabitPortablePolicy {
    fun project(record: Phase1HabitChallenge): Phase1HabitChallenge {
        val checked = record.checked()
        return checked.copy(
            snoozedDay = null,
            snoozedUntil = null,
            voiceMusicMode = if (checked.voiceMusicMode == ReminderMusicMode.CUSTOM)
                ReminderMusicMode.OFF else checked.voiceMusicMode,
            voiceMusicUri = "",
        ).checked()
    }
}
