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
}
