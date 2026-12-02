package com.framebynavin.app.data

import android.content.ContentValues
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.personal.PersonalReminder
import com.framebynavin.app.personal.PersonalReminderStore
import com.framebynavin.app.personal.Phase1HabitChallenge
import com.framebynavin.app.personal.Phase1HabitStore
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.util.UUID
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Real content-provider roundtrip; only synthetic data in cleared Android CI.
 * MediaStore exercises writable content:// streams, not the SAF picker UI.
 */
@RunWith(AndroidJUnit4::class)
class V380VerifiedBackupExportDeviceTest {
    @Test fun verifiesBothDomainsThroughContentUriAndRejectsInvalidDestination() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        check(Build.VERSION.SDK_INT >= 29)
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val tasks = TaskStore(app)
        val reminders = PersonalReminderStore(app)
        val habits = Phase1HabitStore(app)
        check(tasks.load().isEmpty() && reminders.load().isEmpty() && habits.load().isEmpty())
        val project = CreatorTask(
            id = "v380-ci-project", title = "Synthetic film project", platform = "YouTube",
            contentType = "Long-form", dueLabel = "Tomorrow",
        )
        val reminder = PersonalReminder(
            id = "v380-ci-personal", title = "Synthetic reading reminder",
            startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            createdAtMillis = 100L, updatedAtMillis = 100L,
        )
        val habit = Phase1HabitChallenge(
            id = "v380-ci-habit", activity = "Read screenplay",
            startDate = LocalDate.of(2026, 11, 7), zoneId = "Asia/Kolkata",
        ).confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
        tasks.mutate { it + project }
        reminders.create(reminder)
        habits.create(habit)

        val resolver = app.contentResolver
        val uri = requireNotNull(resolver.insert(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, "backlot-ci-" + UUID.randomUUID() + ".backlot")
                put(MediaStore.MediaColumns.MIME_TYPE, "application/octet-stream")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "Download/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            },
        ))
        val pass = "synthetic-ci-archive-passphrase".toCharArray()
        try {
            val exporter = V380VerifiedBackupExport(app)
            val saved = exporter.save(uri, pass)
            assertEquals(1, saved.creator.projectCount)
            assertEquals(1, saved.personal.reminders)
            assertEquals(1, saved.personal.singleActivityChallenges)
            assertEquals(1, saved.personal.singleActivityDoneReceipts)
            val readback = requireNotNull(resolver.openInputStream(uri)).use {
                V341UnifiedBackupManager(app).verify(pass, it)
            }
            assertEquals(saved, readback)
            assertTrue(runCatching {
                requireNotNull(resolver.openInputStream(uri)).use {
                    V341UnifiedBackupManager(app).verify("wrong-ci-passphrase".toCharArray(), it)
                }
            }.isFailure)
            assertTrue(runCatching {
                exporter.save(Uri.parse("file:///not-an-approved-content-destination"), pass)
            }.isFailure)
            assertTrue(runCatching {
                exporter.save(Uri.parse("content://com.example.backlot.ci.invalid/missing"), pass)
            }.isFailure)
            assertEquals(listOf(project.id), tasks.load().map { it.id })
            assertEquals(listOf(reminder.id), reminders.load().map { it.id })
            assertEquals(listOf(habit), habits.load())
            assertEquals(saved, requireNotNull(resolver.openInputStream(uri)).use {
                V341UnifiedBackupManager(app).verify(pass, it)
            })
        } finally {
            pass.fill('\u0000')
            // Delete only the test-created MediaStore row, never owner data.
            resolver.delete(uri, null, null)
        }
    }
}
