package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.personal.PersonalReminder
import com.framebynavin.app.personal.PersonalReminderStore
import com.framebynavin.app.personal.Phase1HabitChallenge
import com.framebynavin.app.personal.Phase1HabitStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Offline synthetic data only; does not contact or modify a cloud account. */
@RunWith(AndroidJUnit4::class)
class PersonalCloudV2SnapshotDeviceTest {
    @Test fun stableCapturePreservesChallengeOnlyWorkspaceAndExactProgress() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val habits = Phase1HabitStore(app)
        val reminders = PersonalReminderStore(app)
        check(habits.load().isEmpty() && reminders.load().isEmpty())
        val source = PersonalCloudV2SnapshotSource(app)
        assertTrue(source.capture().isEmpty)
        val day = LocalDate.of(2026, 11, 7)
        val receipt = Instant.parse("2026-11-07T04:00:00Z")
        val habit = Phase1HabitChallenge(
            id = "ci-cloud-v2-habit", activity = "Read screenplay",
            startDate = day, zoneId = "Asia/Kolkata",
        ).confirmToday(receipt).noteForDay(day, "First scene")
        habits.create(habit)
        val onlyHabit = source.capture()
        assertFalse(onlyHabit.isEmpty)
        assertEquals(0, onlyHabit.reminderCount)
        assertEquals(1, onlyHabit.challengeCount)
        assertEquals(1, onlyHabit.challengeDoneCount)
        assertEquals(onlyHabit, source.capture())
        val restored = PersonalCloudPortableSnapshotCodec.decode(onlyHabit.payload)
        assertFalse(restored.legacyPersonalOnly)
        assertEquals(habit, restored.singleActivityChallenges().single())
        assertEquals(receipt, restored.singleActivityChallenges().single().confirmations[day])
        reminders.create(PersonalReminder(
            id = "ci-cloud-v2-reminder", title = "Synthetic reminder",
            startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            createdAtMillis = 100L, updatedAtMillis = 100L,
        ))
        val combined = source.capture()
        assertEquals(1, combined.reminderCount)
        assertEquals(1, combined.challengeCount)
        assertNotEquals(onlyHabit.sha256, combined.sha256)
        assertEquals(listOf(habit), habits.load())
        assertEquals(listOf("ci-cloud-v2-reminder"), reminders.load().map { it.id })
        assertEquals(habit, PersonalCloudPortableSnapshotCodec.decode(combined.payload)
            .singleActivityChallenges().single())
    }

    @Test fun coveredReplacementInterruptsThenResumesExactTargetWithoutReplayingAdditiveImport() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val habits = Phase1HabitStore(app)
        val reminders = PersonalReminderStore(app)
        check(habits.load().isEmpty() && reminders.load().isEmpty())
        val day = LocalDate.of(2026, 11, 7)
        val old = Phase1HabitChallenge(
            id = "ci-cloud-replace-habit", activity = "Read screenplay",
            startDate = day, zoneId = "Asia/Kolkata",
        ).confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
        habits.create(old)
        reminders.create(PersonalReminder(
            id = "ci-cloud-replace-delete", title = "Remove after review",
            startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            createdAtMillis = 100L, updatedAtMillis = 100L,
        ))
        val changed = old.noteForDay(day, "Completed chapter")
        val payload = PersonalCloudPortableSnapshotCodec.encode(
            com.framebynavin.app.personal.PersonalCompletionBackupCodec.encode(emptyList(), emptyList()),
            com.framebynavin.app.personal.Phase1HabitCodec.encode(listOf(changed)))
        val head = PersonalCloudHead(2L, java.security.MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }, payload)
        val reader = com.framebynavin.app.personal.V301LocalRecoveryReader(app)
        val original = reader.readV2()
        val reviewed = PersonalCloudV2ReplacementPolicy.propose(original, head)
        val password = "ci-reviewed-replacement-password".toCharArray()
        val wrong = "ci-wrong-recovery-password".toCharArray()
        val normal = com.framebynavin.app.personal.Phase1V2OwnerRestoreCoordinator(app)
        try {
            assertTrue(runCatching {
                normal.replaceCoveredCloudReviewed(head, reviewed, password, false, true) {}
            }.isFailure)
            assertEquals(original, reader.readV2())
            assertTrue(runCatching {
                normal.replaceCoveredCloudReviewed(head, reviewed, password, true, true) {
                    error("synthetic stale identity")
                }
            }.isFailure)
            assertEquals(original, reader.readV2())
            val interrupted = com.framebynavin.app.personal.Phase1V2OwnerRestoreCoordinator(app) { step ->
                if (step == com.framebynavin.app.personal.Phase1V2RestoreStep.BEFORE_PERSONAL)
                    error("synthetic interruption after atomic reminder write")
            }
            assertTrue(runCatching {
                interrupted.replaceCoveredCloudReviewed(head, reviewed, password, true, true) {}
            }.isFailure)
            assertTrue(normal.hasPendingOwnerRecovery())
            assertTrue(runCatching { normal.resumeOwnerApproved(password, password, true) }.isFailure)
            assertTrue(runCatching { normal.resumeCoveredCloudReplacement(wrong, true) }.isFailure)
            assertTrue(runCatching { normal.resumeCoveredCloudReplacement(password, false) }.isFailure)
            assertTrue(normal.hasPendingOwnerRecovery())
            val result = normal.resumeCoveredCloudReplacement(password, true)
            assertTrue(result.completedAndJournalArchived)
            assertFalse(normal.hasPendingOwnerRecovery())
            val after = reader.readV2()
            assertEquals(reviewed.components, after.components)
            assertEquals(original.photos, after.photos)
            assertEquals(listOf(changed), habits.load())
            assertTrue(reminders.load().isEmpty())
            assertEquals(listOf(changed), habits.validatedPreviousRevision())
            assertTrue(reminders.validatedPreviousRevision().orEmpty().isEmpty())
        } finally {
            password.fill('\u0000')
            wrong.fill('\u0000')
        }
    }

    @Test fun coveredRollbackDecisionSurvivesInterruptionAndRestoresOriginalHistory() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val habits = Phase1HabitStore(app)
        val reminders = PersonalReminderStore(app)
        check(habits.load().isEmpty() && reminders.load().isEmpty())
        val day = LocalDate.of(2026, 11, 7)
        val old = Phase1HabitChallenge(id = "ci-rollback-original", activity = "Read",
            startDate = day, zoneId = "Asia/Kolkata")
            .confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
        habits.create(old)
        val changed = old.noteForDay(day, "Target only")
        val payload = PersonalCloudPortableSnapshotCodec.encode(
            com.framebynavin.app.personal.PersonalCompletionBackupCodec.encode(emptyList(), emptyList()),
            com.framebynavin.app.personal.Phase1HabitCodec.encode(listOf(changed)))
        val head = PersonalCloudHead(2L, java.security.MessageDigest.getInstance("SHA-256")
            .digest(payload.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }, payload)
        val reader = com.framebynavin.app.personal.V301LocalRecoveryReader(app)
        val original = reader.readV2()
        val review = PersonalCloudV2ReplacementPolicy.propose(original, head)
        val password = "ci-original-rollback-password".toCharArray()
        val wrong = "ci-incorrect-rollback-password".toCharArray()
        val normal = com.framebynavin.app.personal.Phase1V2OwnerRestoreCoordinator(app)
        val interrupted = com.framebynavin.app.personal.Phase1V2OwnerRestoreCoordinator(app) { step ->
            if (step == com.framebynavin.app.personal.Phase1V2RestoreStep.BEFORE_SINGLE_ACTIVITY)
                error("synthetic interruption after challenge write")
        }
        try {
            assertTrue(runCatching {
                interrupted.replaceCoveredCloudReviewed(head, review, password, true, true) {}
            }.isFailure)
            assertTrue(normal.hasPendingOwnerRecovery())
            assertTrue(runCatching { normal.rollbackCoveredCloudReplacement(wrong, true) }.isFailure)
            assertTrue(runCatching { normal.rollbackCoveredCloudReplacement(password, false) }.isFailure)
            assertTrue(runCatching { interrupted.rollbackCoveredCloudReplacement(password, true) }.isFailure)
            assertTrue(normal.hasPendingOwnerRecovery())
            assertEquals(com.framebynavin.app.personal.Phase1V2RestoreMode.COVERED_CLOUD_ROLLBACK,
                CoveredCloudRecoveryRoute.mode(app))
            assertTrue(runCatching { normal.resumeCoveredCloudReplacement(password, true) }.isFailure)
            val result = normal.rollbackCoveredCloudReplacement(password, true)
            assertEquals(review.originalDigest, result.installedDigest)
            assertFalse(normal.hasPendingOwnerRecovery())
            assertEquals(original.components, reader.readV2().components)
            assertEquals(listOf(old), habits.load())
            assertEquals(listOf(old), habits.validatedPreviousRevision())
        } finally {
            password.fill('\u0000')
            wrong.fill('\u0000')
        }
    }

    @Test fun reviewedV2AdditionsUseNativeJournalAndPreserveOriginalHistory() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val habits = Phase1HabitStore(app)
        val reminders = PersonalReminderStore(app)
        check(habits.load().isEmpty() && reminders.load().isEmpty())
        val day = LocalDate.of(2026, 11, 7)
        val old = Phase1HabitChallenge(
            id = "ci-v2-original", activity = "Read screenplay", startDate = day,
            zoneId = "Asia/Kolkata",
        ).confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
        habits.create(old)
        val incoming = old.copy(id = "ci-v2-incoming", activity = "Practice editing",
            confirmations = emptyMap()).confirmToday(Instant.parse("2026-11-07T05:00:00Z"))
            .noteForDay(day, "Completed exercise")
        val personal = com.framebynavin.app.personal.PersonalCompletionBackupCodec.encode(
            listOf(PersonalReminder(id = "ci-v2-incoming-reminder", title = "Read script",
                startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
                createdAtMillis = 100L, updatedAtMillis = 100L)), emptyList())
        fun head(raw: String) = PersonalCloudHead(1L, java.security.MessageDigest.getInstance("SHA-256")
            .digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }, raw)
        fun bundle(habit: Phase1HabitChallenge) = head(PersonalCloudPortableSnapshotCodec.encode(
            personal, com.framebynavin.app.personal.Phase1HabitCodec.encode(listOf(habit))))
        val selected = bundle(incoming)
        val adapter = PersonalCloudV2RestoreAdapter(app)
        val password = "ci-v2-local-recovery-password".toCharArray()
        try {
            assertTrue(runCatching { adapter.review(head(personal)) }.isFailure)
            assertTrue(runCatching { adapter.review(selected.copy(payloadSha256 = "0".repeat(64))) }.isFailure)
            assertTrue(runCatching { adapter.review(bundle(incoming.copy(linkedSpaceId = "missing-space"))) }.isFailure)
            assertTrue(runCatching { adapter.review(bundle(old.copy(activity = "Conflicting edit"))) }.isFailure)
            val review = adapter.review(selected)
            assertTrue(review.additions >= 2)
            assertTrue(runCatching {
                adapter.restoreReviewed(selected, review, password, false, true)
            }.isFailure)
            assertTrue(runCatching {
                adapter.restoreReviewed(selected, review.copy(targetDigest = "0".repeat(64)), password, true, true)
            }.isFailure)
            assertEquals(listOf(old), habits.load())
            assertTrue(reminders.load().isEmpty())
            val result = adapter.restoreReviewed(selected, review, password, true, true)
            assertTrue(result.completedAndJournalArchived)
            assertEquals(setOf(old, incoming), habits.load().toSet())
            assertEquals(listOf("ci-v2-incoming-reminder"), reminders.load().map { it.id })
        } finally { password.fill('\u0000') }
    }
}
