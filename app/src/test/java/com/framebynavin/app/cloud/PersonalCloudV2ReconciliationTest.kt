package com.framebynavin.app.cloud

import com.framebynavin.app.personal.PersonalCompletionBackupCodec
import com.framebynavin.app.personal.Phase1HabitChallenge
import com.framebynavin.app.personal.Phase1HabitCodec
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PersonalCloudV2ReconciliationTest {
    private val owner = "owner-a"
    private val personal = PersonalCompletionBackupCodec.encode(emptyList(), emptyList())
    private val habit = Phase1HabitChallenge(
        id = "g3-reconcile-habit", activity = "Read a screenplay",
        startDate = LocalDate.of(2026, 11, 7), zoneId = "Asia/Kolkata",
    ).confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
    private fun hash(raw: String) = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
    private fun snapshot(habits: List<Phase1HabitChallenge>): PersonalCloudV2Snapshot {
        val payload = PersonalCloudPortableSnapshotCodec.encode(personal, Phase1HabitCodec.encode(habits))
        return PersonalCloudV2Snapshot(payload, hash(payload), 0, 0,
            habits.size, habits.sumOf { it.confirmations.size }, 0)
    }
    private fun head(raw: String) = PersonalCloudHead(4L, hash(raw), raw)
    private fun decide(local: PersonalCloudV2Snapshot, remote: PersonalCloudHead?,
        cursor: String? = null, workspace: String? = owner) =
        PersonalCloudV2Reconciliation.decide(local, remote, cursor, workspace, owner)

    @Test fun challengeOnlyIsNotEmptyAndKnownHeadCannotSilentlyReappear() {
        val local = snapshot(listOf(habit))
        assertEquals(PersonalCloudV2Action.CREATE_V2, decide(local, null))
        assertEquals(PersonalCloudV2Action.EMPTY, decide(snapshot(emptyList()), null))
        assertEquals(PersonalCloudV2Action.MISSING_KNOWN_HEAD, decide(local, null, local.sha256))
        assertEquals(PersonalCloudV2Action.FOREIGN_WORKSPACE,
            decide(snapshot(emptyList()), null, workspace = "owner-b"))
    }

    @Test fun legacyUpgradeNeverClaimsUncoveredHistoryAlreadySynced() {
        val local = snapshot(listOf(habit))
        assertEquals(PersonalCloudV2Action.UPGRADE_LEGACY, decide(local, head(personal)))
        val different = PersonalCompletionBackupCodec.encode(listOf(
            com.framebynavin.app.personal.PersonalReminder(
                id = "other-reminder", title = "Other phone",
                startDate = LocalDate.of(2027,1,1), time = java.time.LocalTime.of(9,0),
                createdAtMillis = 100L, updatedAtMillis = 100L,
            )), emptyList())
        val remote = head(different)
        assertEquals(PersonalCloudV2Action.REVIEW_LEGACY, decide(local, remote))
        assertEquals(PersonalCloudV2Action.UPGRADE_LEGACY, decide(local, remote, remote.payloadSha256))
    }

    @Test fun v2EditsAndDeletesPublishOnlyAgainstConfirmedUnchangedHead() {
        val old = snapshot(listOf(habit))
        val edited = snapshot(listOf(habit.copy(activity = "Edited screenplay task")))
        val deleted = snapshot(emptyList())
        val remote = head(old.payload)
        assertEquals(PersonalCloudV2Action.NO_CHANGE, decide(old, remote))
        assertEquals(PersonalCloudV2Action.PUBLISH_LOCAL_V2, decide(edited, remote, old.sha256))
        assertEquals(PersonalCloudV2Action.PUBLISH_LOCAL_V2, decide(deleted, remote, old.sha256))
        assertEquals(PersonalCloudV2Action.REVIEW_DIVERGENCE, decide(edited, remote))
        assertEquals(PersonalCloudV2Action.REVIEW_REMOTE_V2, decide(deleted, remote))
        assertEquals(PersonalCloudV2Action.REVIEW_REMOTE_V2, decide(edited, remote, edited.sha256))
    }

    @Test fun rejectsChecksumAndFalseCoverageCounts() {
        val local = snapshot(listOf(habit))
        assertThrows(IllegalArgumentException::class.java) {
            decide(local, head(personal).copy(payloadSha256 = "0".repeat(64)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            decide(local.copy(challengeCount = 0), null)
        }
    }
}
