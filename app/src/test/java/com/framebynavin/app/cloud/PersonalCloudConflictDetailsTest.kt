package com.framebynavin.app.cloud

import com.framebynavin.app.personal.*
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.*
import org.junit.Test

class PersonalCloudConflictDetailsTest {
    private val day = LocalDate.of(2026,11,7)
    private val reminder = PersonalReminder(id = "review-reminder", title = "Read",
        startDate = day, time = LocalTime.of(9,0), createdAtMillis = 100L, updatedAtMillis = 100L)
    private val habit = Phase1HabitChallenge(id = "review-habit", activity = "Read",
        startDate = day, zoneId = "Asia/Kolkata")
        .confirmToday(Instant.parse("2026-11-07T04:00:00Z"))
    private fun bundle(reminders: List<PersonalReminder>, history: List<PersonalCompletionEvent>,
        habits: List<Phase1HabitChallenge>) = PersonalCloudPortableSnapshotCodec.encode(
        PersonalCompletionBackupCodec.encode(reminders, history), Phase1HabitCodec.encode(habits))

    @Test fun exactBeforeAfterDetailsIncludeSameKeyChangedDoneReceiptAndNotes() {
        val old = bundle(listOf(reminder), listOf(PersonalCompletionEvent(reminder.id,100L,200L)), listOf(habit))
        val next = bundle(listOf(reminder.copy(title = "Write")),
            listOf(PersonalCompletionEvent(reminder.id,100L,300L)),
            listOf(habit.copy(dayNotes = mapOf(day to "Chapter one"))))
        val review = PersonalCloudConflictDetails.compare(old,next)
        assertFalse(review.legacyCloud)
        assertEquals(3,review.records.size)
        val fields = review.records.single { it.domain == "Reminder" }.fields
        assertEquals(PersonalCloudConflictDetails.Field("title","Read","Write"),
            fields.single { it.name == "title" })
        assertTrue(review.records.single { it.domain == "Done receipt" }.fields.any {
            it.name == "Confirmed at (UTC)" && it.phone != it.cloud
        })
        assertTrue(review.records.single { it.domain == "21-day challenge" }.fields.any {
            it.name == "dayNotes" && it.cloud.orEmpty().contains("Chapter one")
        })
    }

    @Test fun legacyDoesNotInventMissingChallengeHistory() {
        val phone = bundle(listOf(reminder),emptyList(),listOf(habit))
        val legacy = PersonalCompletionBackupCodec.encode(listOf(reminder),emptyList())
        val review = PersonalCloudConflictDetails.compare(phone,legacy)
        assertTrue(review.legacyCloud)
        assertTrue(review.records.isEmpty())
    }

    @Test fun recordOnlyInOneCopyIsExplicit() {
        val phone = bundle(listOf(reminder),emptyList(),emptyList())
        val remote = bundle(emptyList(),emptyList(),listOf(habit))
        val records = PersonalCloudConflictDetails.compare(phone,remote).records
        assertEquals("Phone only",records.single { it.domain == "Reminder" }.change)
        assertEquals("Cloud only",records.single { it.domain == "21-day challenge" }.change)
    }
}
