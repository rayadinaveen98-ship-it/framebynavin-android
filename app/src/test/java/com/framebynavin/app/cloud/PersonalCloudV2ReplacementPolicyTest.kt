package com.framebynavin.app.cloud

import com.framebynavin.app.personal.*
import com.framebynavin.app.personal.spaces.V289SpaceState
import com.framebynavin.app.personal.spaces.V289SpacesMetadataCodec
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PersonalCloudV2ReplacementPolicyTest {
    private val day = LocalDate.of(2026, 11, 7)
    private val reminder = PersonalReminder(
        id = "replacement-reminder", title = "Read screenplay",
        startDate = day, time = LocalTime.of(9, 0),
        createdAtMillis = 100L, updatedAtMillis = 100L,
    )
    private val habit = Phase1HabitChallenge(
        id = "replacement-habit", activity = "Read",
        startDate = day, zoneId = "Asia/Kolkata",
    ).confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
    private val original = V300PersonalComponents(
        personal = PersonalCompletionBackupCodec.encode(listOf(reminder), emptyList()),
        challenges = V297ChallengeCodec.encode(emptyList()),
        groups = V298ReminderGroupCodec.encode(emptyList()),
        spaces = V289SpacesMetadataCodec.encode(V289SpaceState()),
        singleActivityChallenges = Phase1HabitCodec.encode(listOf(habit)),
    )
    private val baseline = V301LocalRecoverySnapshot(original, emptyList(), true)
    private fun head(raw: String) = PersonalCloudHead(2L,
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }, raw)
    private fun bundle(reminders: List<PersonalReminder>, habits: List<Phase1HabitChallenge>) =
        head(PersonalCloudPortableSnapshotCodec.encode(
            PersonalCompletionBackupCodec.encode(reminders, emptyList()),
            Phase1HabitCodec.encode(habits)))

    @Test fun reviewedEditAndDeleteAffectOnlyCoveredDomains() {
        val changed = habit.copy(activity = "Edited reading activity").noteForDay(day, "Finished")
        val review = PersonalCloudV2ReplacementPolicy.propose(baseline, bundle(emptyList(), listOf(changed)))
        assertEquals(PersonalCloudV2ReplacementPolicy.ChangeCounts(0, 0, 1), review.reminders)
        assertEquals(PersonalCloudV2ReplacementPolicy.ChangeCounts(0, 1, 0), review.challenges)
        assertEquals(listOf(changed), Phase1HabitCodec.decode(requireNotNull(review.components.singleActivityChallenges)))
        assertTrue(PersonalCompletionBackupCodec.decode(review.components.personal).reminders.isEmpty())
        assertEquals(original.challenges, review.components.challenges)
        assertEquals(original.groups, review.components.groups)
        assertEquals(original.spaces, review.components.spaces)
        assertNotEquals(review.originalDigest, review.targetDigest)
        assertEquals(listOf(habit), Phase1HabitCodec.decode(requireNotNull(baseline.components.singleActivityChallenges)))
    }

    @Test fun unchangedPortableChallengeRetainsDeviceLocalMusic() {
        val custom = habit.copy(voiceMusicMode = com.framebynavin.app.reminders.ReminderMusicMode.CUSTOM,
            voiceMusicUri = "content://ci.example/music/1").checked()
        val local = baseline.copy(components = original.copy(
            singleActivityChallenges = Phase1HabitCodec.encode(listOf(custom))))
        val review = PersonalCloudV2ReplacementPolicy.propose(local,
            bundle(listOf(reminder), listOf(PersonalCloudHabitPortablePolicy.project(custom))))
        assertEquals(listOf(custom), Phase1HabitCodec.decode(requireNotNull(review.components.singleActivityChallenges)))
        assertEquals(review.originalDigest, review.targetDigest)
    }

    @Test fun legacyCorruptAndMissingLinkedDomainFailBeforePlanning() {
        assertThrows(IllegalArgumentException::class.java) {
            PersonalCloudV2ReplacementPolicy.propose(baseline, head(original.personal))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PersonalCloudV2ReplacementPolicy.propose(baseline,
                bundle(listOf(reminder), listOf(habit)).copy(payloadSha256 = "0".repeat(64)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            PersonalCloudV2ReplacementPolicy.propose(baseline,
                bundle(listOf(reminder), listOf(habit.copy(linkedSpaceId = "missing-space"))))
        }
    }
}
