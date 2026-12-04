package com.framebynavin.app.personal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.CreatorTask
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.data.TaskStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real Personal DataStore, not a mock. Cleared disposable CI emulator only.
 * Tests durable record deletion, not OS alarm delivery or group/Space cleanup.
 */
@RunWith(AndroidJUnit4::class)
class V388ReviewedPersonalDeletionDeviceTest {
    @Test fun rejectsStaleBatchAndDeletesOnlyReviewedPersonalRecordsAndHistory() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val store = PersonalReminderStore(app)
        val tasks = TaskStore(app)
        val habits = Phase1HabitStore(app)
        check(store.load().isEmpty() && tasks.load().isEmpty() && habits.load().isEmpty())
        val selected = PersonalReminder(
            id = "v388-ci-shared", title = "Synthetic selected reminder",
            startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            createdAtMillis = 100L, updatedAtMillis = 100L,
        )
        val keep = selected.copy(id = "v388-ci-keep", title = "Synthetic retained reminder")
        val project = CreatorTask(
            id = selected.id, title = "Unrelated Creator project with same ID",
            platform = "YouTube", contentType = "Long-form", dueLabel = "Tomorrow",
        )
        val habit = Phase1HabitChallenge(
            id = selected.id, activity = "Read screenplay",
            startDate = LocalDate.of(2026, 11, 7), zoneId = "Asia/Kolkata",
        ).confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
        val selectedDone = PersonalCompletionEvent(selected.id, 1000L, 1100L)
        val retainedDone = PersonalCompletionEvent(keep.id, 2000L, 2100L)
        store.mutate(replacementHistory = listOf(selectedDone, retainedDone)) {
            listOf(selected, keep)
        }
        tasks.mutate { it + project }
        habits.create(habit)
        val selection = PersonalBulkDeletePolicy.ticket(selected)
        val stale = PersonalBulkDeletePolicy.ticket(keep).copy(title = "Not the reviewed title")
        val before = store.load()
        assertTrue(runCatching { store.deleteManyReviewed(listOf(selection, stale)) }.isFailure)
        assertEquals(before, store.load())
        assertEquals(listOf(selectedDone, retainedDone), store.loadCompletionHistory())
        assertTrue(store.pendingDeletionCleanupIds().isEmpty())

        val committed = store.deleteManyReviewed(listOf(selection))
        assertEquals(listOf(keep.id), committed.map { it.id })
        val reopened = PersonalReminderStore(app)
        assertEquals(listOf(keep.id), reopened.load().map { it.id })
        assertEquals(listOf(retainedDone), reopened.loadCompletionHistory())
        assertEquals(listOf(keep.id), reopened.validatedPreviousRevision()?.map { it.id })
        assertEquals(setOf(selected.id), reopened.pendingDeletionCleanupIds())
        assertTrue(runCatching { reopened.exportPersonalJson() }.isFailure)
        assertTrue(runCatching { reopened.create(selected) }.isFailure)
        assertEquals(listOf(project.id), tasks.load().map { it.id })
        assertEquals(listOf(habit), habits.load())
        assertTrue(runCatching { reopened.deleteManyReviewed(listOf(selection)) }.isFailure)
        assertEquals(listOf(keep.id), reopened.load().map { it.id })
        assertEquals(listOf(retainedDone), reopened.loadCompletionHistory())
    }
}
