package com.framebynavin.app.personal

/** Only old delivery identities whose covered records/receipts changed.
 * Pure planning; unrelated active alarms and device-local leases survive.
 */
internal object CoveredReplacementDeliveryPolicy {
    data class Plan(
        val reminderIds: Set<String>,
        val previousChallenges: List<Phase1HabitChallenge>,
    )

    fun plan(
        original: PersonalCompletionBackupSnapshot,
        target: PersonalCompletionBackupSnapshot,
        oldChallenges: List<Phase1HabitChallenge>,
        newChallenges: List<Phase1HabitChallenge>,
    ): Plan {
        val next = target.reminders.associateBy { it.id }
        val oldHistory = original.completions.groupBy { it.reminderId }
        val nextHistory = target.completions.groupBy { it.reminderId }
        val habits = newChallenges.associateBy { it.id }
        require(next.size == target.reminders.size && habits.size == newChallenges.size)
        val changed = original.reminders.filter { old ->
            next[old.id] != old ||
                oldHistory[old.id].orEmpty().sortedBy { it.stableKey } !=
                nextHistory[old.id].orEmpty().sortedBy { it.stableKey }
        }.mapTo(linkedSetOf()) { it.id }
        return Plan(changed, oldChallenges.filter { habits[it.id] != it })
    }
}
