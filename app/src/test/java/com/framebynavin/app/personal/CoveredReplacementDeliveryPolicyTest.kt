package com.framebynavin.app.personal

import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

class CoveredReplacementDeliveryPolicyTest {
    private val day = LocalDate.of(2027, 1, 1)
    private fun reminder(id: String) = PersonalReminder(
        id = id, title = "Reminder", startDate = day, time = LocalTime.of(9, 0),
        createdAtMillis = 100L, updatedAtMillis = 100L)
    private fun habit(id: String) = Phase1HabitChallenge(
        id = id, activity = "Read", startDate = day, zoneId = "Asia/Kolkata")

    @Test fun cleanupTargetsOnlyRemovedEditedOrHistoryChangedExistingIdentities() {
        val unchanged = reminder("unchanged")
        val removed = reminder("removed")
        val edited = reminder("edited")
        val history = reminder("history")
        val old = PersonalCompletionBackupSnapshot(listOf(unchanged, removed, edited, history),
            listOf(PersonalCompletionEvent("history", 100L, 200L)))
        val target = PersonalCompletionBackupSnapshot(
            listOf(unchanged, edited.copy(title = "Edited"), history, reminder("new")),
            listOf(PersonalCompletionEvent("history", 100L, 201L)))
        val unchangedHabit = habit("unchanged-habit")
        val removedHabit = habit("removed-habit")
        val editedHabit = habit("edited-habit")
        val plan = CoveredReplacementDeliveryPolicy.plan(old, target,
            listOf(unchangedHabit, removedHabit, editedHabit),
            listOf(unchangedHabit, editedHabit.copy(startDate = day.plusDays(1)), habit("new-habit")))
        assertEquals(setOf("removed", "edited", "history"), plan.reminderIds)
        assertEquals(listOf(removedHabit, editedHabit), plan.previousChallenges)
    }

    @Test fun unchangedRecordsNeedNoCancellation() {
        val snapshot = PersonalCompletionBackupSnapshot(listOf(reminder("unchanged")), emptyList())
        val challenges = listOf(habit("unchanged"))
        val plan = CoveredReplacementDeliveryPolicy.plan(snapshot, snapshot, challenges, challenges)
        assertEquals(emptySet<String>(), plan.reminderIds)
        assertEquals(emptyList<Phase1HabitChallenge>(), plan.previousChallenges)
    }
}
