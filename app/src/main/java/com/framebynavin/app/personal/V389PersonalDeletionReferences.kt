package com.framebynavin.app.personal

import android.content.Context
import androidx.room.withTransaction
import com.framebynavin.app.personal.spaces.V289SpacesDatabase

/**
 * Reviewed reminder deletion never erases independently durable Space entries.
 * Confirmed Done entries need their exact source receipt; until an explicit
 * retention/detach policy exists, refuse that reminder's deletion before commit.
 * All callers hold the same Personal owner mutation gate as the store/Room.
 */
internal class V389PersonalDeletionReferences(context: Context) {
    private val app = context.applicationContext

    suspend fun requireNoDependentJournalEntries(ids: Set<String>) {
        if (ids.isEmpty()) return
        if (!app.getDatabasePath(V289SpacesDatabase.FILE_NAME).exists()) return
        val db = V289SpacesDatabase.open(app)
        try {
            check(db.spaces().allEntries().none { it.reminderId in ids }) {
                "A selected reminder has a saved Space journal entry. Keep the reminder to preserve that entry."
            }
        } finally { db.close() }
    }

    /** Idempotent post-commit replay for exactly the absent reviewed IDs.
     * A partial group/Room cleanup leaves the original durable tombstones.
     */
    suspend fun removeLinks(ids: Set<String>) {
        if (ids.isEmpty()) return
        check(PersonalReminderStore(app).load().none { it.id in ids }) {
            "A selected reminder is live again; do not remove its links"
        }
        requireNoDependentJournalEntries(ids)
        V298ReminderGroupStore(app).removeDeletedReminderLinks(ids)
        if (!app.getDatabasePath(V289SpacesDatabase.FILE_NAME).exists()) return
        val db = V289SpacesDatabase.open(app)
        try {
            db.withTransaction {
                val dao = db.spaces()
                dao.allLinks().filter { it.reminderId in ids }.forEach {
                    dao.unlinkReminder(it.spaceId, it.reminderId)
                }
                check(dao.allLinks().none { it.reminderId in ids })
            }
        } finally { db.close() }
    }
}
