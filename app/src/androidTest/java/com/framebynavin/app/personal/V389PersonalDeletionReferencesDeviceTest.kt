package com.framebynavin.app.personal

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.personal.spaces.*
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Fresh offline CI emulator only. Group and Room cleanup use actual stores. */
@RunWith(AndroidJUnit4::class)
class V389PersonalDeletionReferencesDeviceTest {
    @Test fun retainsJournalAndUnlinksOnlyAbsentReviewedReminder() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val store = PersonalReminderStore(app)
        val groups = V298ReminderGroupStore(app)
        check(store.load().isEmpty() && groups.load().isEmpty())
        check(!app.getDatabasePath(V289SpacesDatabase.FILE_NAME).exists())
        val remove = PersonalReminder(
            id = "v389-remove", title = "Remove selected",
            startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            createdAtMillis = 100L, updatedAtMillis = 100L,
        )
        val keep = remove.copy(id = "v389-keep", title = "Keep selected")
        val receipt = PersonalCompletionEvent(keep.id, 1000L, 1100L)
        store.mutate(replacementHistory = listOf(receipt)) { listOf(remove, keep) }
        val group = V298ReminderGroup(id = "v389-group", name = "Reading",
            reminderIds = listOf(remove.id, keep.id), createdAtMillis = 100L)
        groups.create(group)
        groups.update(group.id) { it.copy(name = "Current reading", updatedAtMillis = 200L) }
        val space = V289PersonalSpacePolicy.newSpace(V289SpaceType.READING, 300L)
        val db = V289SpacesDatabase.open(app)
        try {
            val repo = V289SpacesRepository(app, db.spaces())
            repo.createSpace(space)
            val allIds = setOf(remove.id, keep.id)
            repo.linkExistingReminder(V289SpaceReminderLink(space.id, remove.id, 400L), allIds)
            repo.linkExistingReminder(V289SpaceReminderLink(space.id, keep.id, 401L), allIds)
            val note = V289SpaceEntry(
                id = V289PersonalSpacePolicy.canonicalUuid(), spaceId = space.id,
                kind = V289SpaceEntryKind.NOTE, source = V289SpaceEntrySource.MANUAL,
                occurredAtMillis = 500L, createdAtMillis = 500L, note = "Keep this note",
            )
            repo.logManualEntry(note)
            val done = V289SpaceEntryEntity(
                id = V289PersonalSpacePolicy.canonicalUuid(), spaceId = space.id,
                kind = V289SpaceEntryKind.CHECK_IN.name,
                source = V289SpaceEntrySource.CONFIRMED_REMINDER_DONE.name,
                occurredAtMillis = receipt.doneAtMillis, createdAtMillis = receipt.doneAtMillis,
                note = "", metricName = null, metricValue = null, metricUnit = null,
                reminderId = keep.id, originalOccurrenceMillis = receipt.occurrenceMillis,
            )
            assertTrue(db.spaces().insertEntry(done) != -1L)
            val beforeEntries = db.spaces().allEntries()
            val beforeLinks = db.spaces().allLinks()
            val tickets = listOf(remove, keep).map(PersonalBulkDeletePolicy::ticket)
            assertTrue(runCatching { store.deleteManyReviewed(tickets) }.isFailure)
            assertEquals(allIds, store.load().map { it.id }.toSet())
            assertTrue(store.pendingDeletionCleanupIds().isEmpty())
            assertEquals(beforeLinks, db.spaces().allLinks())
            store.deleteManyReviewed(listOf(PersonalBulkDeletePolicy.ticket(remove)))
            assertEquals(setOf(remove.id), store.pendingDeletionCleanupIds())
            // Simulate a second cleanup attempt before acknowledging the intent.
            repeat(2) {
                StabilizationPersonalMutationGate.withOwnerMutation(app) {
                    V389PersonalDeletionReferences(app).removeLinks(setOf(remove.id))
                }
            }
            assertEquals(listOf(keep.id), groups.load().single().reminderIds)
            assertEquals("Current reading", groups.load().single().name)
            val prior = requireNotNull(groups.validatedPreviousRevision()).single()
            assertEquals("Reading", prior.name)
            assertEquals(listOf(keep.id), prior.reminderIds)
            assertEquals(listOf(keep.id), db.spaces().allLinks().map { it.reminderId })
            assertEquals(beforeEntries, db.spaces().allEntries())
            assertEquals(space.id, db.spaces().loadSpaces().single().id)
            assertEquals(listOf(receipt), store.loadCompletionHistory())
            assertEquals(setOf(remove.id), store.pendingDeletionCleanupIds())
        } finally { db.close() }
    }
}
