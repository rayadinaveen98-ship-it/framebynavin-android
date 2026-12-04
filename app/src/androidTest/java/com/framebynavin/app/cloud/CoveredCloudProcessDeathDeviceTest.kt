package com.framebynavin.app.cloud

import android.os.Process
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.personal.*
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** CI-only multi-process fixture. Shell must force-stop between methods,
 * never clear the workspace between prepare and recovery. */
@RunWith(AndroidJUnit4::class)
class CoveredCloudProcessDeathDeviceTest {
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val marker get() = File(app.filesDir, "ci-covered-cloud-process-checkpoint.txt")
    private val password get() = "Synthetic-covered-cloud-restart-2026".toCharArray()
    private val boundary get() = Phase1V2RestoreStep.valueOf(
        requireNotNull(InstrumentationRegistry.getArguments().getString("boundary"))
    ).also { require(it in setOf(Phase1V2RestoreStep.BEFORE_PERSONAL, Phase1V2RestoreStep.BEFORE_SINGLE_ACTIVITY)) }
    private val journal get() = Phase1V2RestoreWriteAheadJournal(
        Phase1V2RecoveryRoots.alongsideLegacy(StabilizationPersonalMutationGate.journalRootFor(app)))
    private val day = LocalDate.of(2026, 11, 7)
    private val receipt = Instant.parse("2026-11-07T04:00:00Z")
    private fun reminder(id: String, title: String) = PersonalReminder(
        id = id, title = title, startDate = LocalDate.of(2027,1,1), time = LocalTime.of(9,0),
        paused = true, createdAtMillis = 100L, updatedAtMillis = 100L)
    private fun originalReminder() = reminder("ci-kill-old","Original")
    private fun targetReminder() = reminder("ci-kill-new","Cloud")
    private fun originalHabit() = Phase1HabitChallenge(
        id = "ci-kill-habit", activity = "Read", startDate = day, zoneId = "Asia/Kolkata")
        .confirmToday(receipt).noteForDay(day,"Original note")
    private fun targetHabit() = originalHabit().noteForDay(day,"Cloud note")
    private fun originalDone() = PersonalCompletionEvent(originalReminder().id,100L,200L)
    private fun targetDone() = PersonalCompletionEvent(targetReminder().id,100L,300L)
    private class InterruptedAtBoundary : RuntimeException()

    private fun saveMarker(original: String, target: String) {
        FileOutputStream(marker).use { out ->
            out.write(listOf(Process.myPid().toString(), boundary.name, original, target)
                .joinToString("\n").toByteArray(Charsets.UTF_8))
            out.fd.sync()
        }
    }
    private fun verifyRestart(): List<String> {
        val parts = marker.readLines()
        assertEquals(4,parts.size)
        assertNotEquals("New Android process required",parts[0].toInt(),Process.myPid())
        assertEquals(boundary.name,parts[1])
        return parts
    }
    private fun interruptedCoordinator() = Phase1V2OwnerRestoreCoordinator(app) { step ->
        if (step == boundary) throw InterruptedAtBoundary()
    }
    private fun verifyCheckpoint(mode: Phase1V2RestoreMode, original: String, target: String) {
        val active = requireNotNull(journal.inspectAfterRestart())
        assertEquals(mode,active.mode)
        assertEquals(boundary,active.step)
        assertEquals(original,active.originalDigest)
        assertEquals(target,active.targetDigest)
    }
    private suspend fun verifyInstalled(original: Boolean, expected: String) {
        assertNull(journal.inspectAfterRestart())
        val state = V301LocalRecoveryReader(app).readV2()
        assertEquals(expected,Phase1V2RestoreFingerprint.calculate(state.components,state.photos))
        val personal = PersonalCompletionBackupCodec.decode(state.components.personal)
        assertEquals(listOf(if (original) originalReminder() else targetReminder()),personal.reminders)
        assertEquals(listOf(if (original) originalDone() else targetDone()),personal.completions)
        assertEquals(listOf(if (original) originalHabit() else targetHabit()),
            Phase1HabitCodec.decode(requireNotNull(state.components.singleActivityChallenges)))
        assertTrue(marker.delete())
    }

    @Test fun prepareForwardInterrupted() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        assertFalse(marker.exists())
        assertNull(journal.inspectAfterRestart())
        val reminders = PersonalReminderStore(app)
        val habits = Phase1HabitStore(app)
        assertTrue(reminders.load().isEmpty() && habits.load().isEmpty())
        reminders.mutate(replacementHistory = listOf(originalDone())) { listOf(originalReminder()) }
        habits.create(originalHabit())
        val original = V301LocalRecoveryReader(app).readV2()
        val payload = PersonalCloudPortableSnapshotCodec.encode(
            PersonalCompletionBackupCodec.encode(listOf(targetReminder()),listOf(targetDone())),
            Phase1HabitCodec.encode(listOf(targetHabit())))
        val hash = MessageDigest.getInstance("SHA-256").digest(payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val head = PersonalCloudHead(2L,hash,payload)
        val review = PersonalCloudV2ReplacementPolicy.propose(original,head)
        val secret = password
        try {
            val failure = runCatching {
                interruptedCoordinator().replaceCoveredCloudReviewed(head,review,secret,true,true) {}
            }.exceptionOrNull()
            assertTrue("Expected exact injected boundary, got ${failure?.javaClass?.simpleName}",
                failure is InterruptedAtBoundary)
            verifyCheckpoint(Phase1V2RestoreMode.COVERED_CLOUD_REPLACEMENT,review.originalDigest,review.targetDigest)
            saveMarker(review.originalDigest,review.targetDigest)
        } finally { secret.fill('\u0000') }
        Unit
    }

    @Test fun resumeForwardAfterForceStop() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val parts = verifyRestart()
        verifyCheckpoint(Phase1V2RestoreMode.COVERED_CLOUD_REPLACEMENT,parts[2],parts[3])
        val secret = password
        try {
            val result = Phase1V2OwnerRestoreCoordinator(app).resumeCoveredCloudReplacement(secret,true)
            assertEquals(parts[3],result.installedDigest)
            verifyInstalled(false,parts[3])
        } finally { secret.fill('\u0000') }
        Unit
    }

    @Test fun prepareOriginalRollbackInterruptedAfterForceStop() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val parts = verifyRestart()
        verifyCheckpoint(Phase1V2RestoreMode.COVERED_CLOUD_REPLACEMENT,parts[2],parts[3])
        val secret = password
        try {
            val failure = runCatching {
                interruptedCoordinator().rollbackCoveredCloudReplacement(secret,true)
            }.exceptionOrNull()
            assertTrue("Expected exact inverse boundary, got ${failure?.javaClass?.simpleName}",
                failure is InterruptedAtBoundary)
            verifyCheckpoint(Phase1V2RestoreMode.COVERED_CLOUD_ROLLBACK,parts[2],parts[3])
            assertEquals(boundary,requireNotNull(journal.inspectAfterRestart()).rollbackFromStep)
            saveMarker(parts[2],parts[3])
        } finally { secret.fill('\u0000') }
        Unit
    }

    @Test fun resumeOriginalAfterSecondForceStop() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val parts = verifyRestart()
        verifyCheckpoint(Phase1V2RestoreMode.COVERED_CLOUD_ROLLBACK,parts[2],parts[3])
        val secret = password
        try {
            val coordinator = Phase1V2OwnerRestoreCoordinator(app)
            assertTrue(runCatching { coordinator.resumeCoveredCloudReplacement(secret,true) }.isFailure)
            val result = coordinator.rollbackCoveredCloudReplacement(secret,true)
            assertEquals(parts[2],result.installedDigest)
            verifyInstalled(true,parts[2])
        } finally { secret.fill('\u0000') }
        Unit
    }
}
