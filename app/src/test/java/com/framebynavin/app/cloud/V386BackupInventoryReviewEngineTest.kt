package com.framebynavin.app.cloud

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class V386BackupInventoryReviewEngineTest {
    private fun row(id: String, bytes: Long = 20, time: Long = 100) =
        V383DriveInventoryEntry(id, time, bytes)
    private fun page(vararg rows: V383DriveInventoryEntry, next: String? = null) =
        V383DriveInventoryPage(rows.toList(), next)

    @Test fun reviewDistinguishesSizeMatchesRemoteOnlyAndNotObserved() = runBlocking {
        val calls = mutableListOf<String?>()
        val result = V386BackupInventoryReviewEngine.scan(
            mapOf("same" to 20L, "changed" to 10L, "not-seen" to 20L),
            requireCurrent = {},
        ) {
            calls.add(it)
            if (it == null) page(row("changed"), next = "page-2")
            else page(row("same", time = 200), row("remote-only"))
        }
        assertEquals(listOf(null, "page-2"), calls)
        assertFalse(result.pageLimitReached)
        assertEquals(listOf("not-seen"), result.localReceiptIdsNotObserved)
        assertEquals(listOf("same", "changed", "remote-only"), result.remote.map { it.remote.fileId })
        assertEquals(listOf(V386InventoryMatch.RECEIPT_SIZE_MATCH,
            V386InventoryMatch.RECEIPT_SIZE_CHANGED, V386InventoryMatch.NO_LOCAL_RECEIPT),
            result.remote.map { it.match })
    }

    @Test fun capDoesNotReportAbsenceAndDoesNotFetchFifthPage() = runBlocking {
        var pages = 0
        val result = V386BackupInventoryReviewEngine.scan(mapOf("not-seen" to 10L), {}) {
            pages++
            page(row("file-$pages"), next = "cursor-$pages")
        }
        assertEquals(4, pages)
        assertTrue(result.pageLimitReached)
        assertTrue(result.localReceiptIdsNotObserved.isEmpty())
    }

    @Test fun repeatedCursorAndDuplicateEntryNeverYieldAPartialResult() = runBlocking {
        val cursorLoop = runCatching {
            V386BackupInventoryReviewEngine.scan(emptyMap(), {}) { page(next = "same-cursor") }
        }
        val duplicate = runCatching {
            V386BackupInventoryReviewEngine.scan(emptyMap(), {}) {
                page(row("same-file"), next = if (it == null) "page-2" else null)
            }
        }
        assertTrue(cursorLoop.isFailure)
        assertTrue(duplicate.isFailure)
    }

    @Test fun accountOrReceiptDriftAfterReadDoesNotReturnTheInventory() = runBlocking {
        var current = true
        val changed = runCatching {
            V386BackupInventoryReviewEngine.scan(emptyMap(), { check(current) }) {
                current = false
                page(row("not-returned"))
            }
        }
        assertTrue(changed.isFailure)
    }
}
