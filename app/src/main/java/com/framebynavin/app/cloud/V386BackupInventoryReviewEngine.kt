package com.framebynavin.app.cloud

/** Read-only inventory evidence. Matching metadata is not a verified archive or restore permission. */
internal enum class V386InventoryMatch { RECEIPT_SIZE_MATCH, RECEIPT_SIZE_CHANGED, NO_LOCAL_RECEIPT }

internal data class V386InventoryRow(
    val remote: V383DriveInventoryEntry,
    val match: V386InventoryMatch,
)

internal data class V386BackupInventoryReview(
    val remote: List<V386InventoryRow>,
    val pageLimitReached: Boolean,
    // Absence is an observation, not proof of deletion. A capped scan reports no absence.
    val localReceiptIdsNotObserved: List<String>,
)

/** Bounds a read-only foreground review. Never writes, retries a mutation, or forgets a receipt. */
internal object V386BackupInventoryReviewEngine {
    private const val MAX_PAGES = 4
    private const val MAX_PAGE_ENTRIES = 30

    suspend fun scan(
        knownReceiptSizes: Map<String, Long>,
        requireCurrent: () -> Unit,
        fetch: suspend (String?) -> V383DriveInventoryPage,
    ): V386BackupInventoryReview {
        val local = knownReceiptSizes.toMap()
        val remote = mutableMapOf<String, V383DriveInventoryEntry>()
        val cursors = mutableSetOf<String>()
        var next: String? = null
        var capped = false
        for (pageNumber in 1..MAX_PAGES) {
            requireCurrent()
            val page = fetch(next)
            requireCurrent()
            check(page.entries.size <= MAX_PAGE_ENTRIES) { "Unexpected Drive inventory page size" }
            for (entry in page.entries) {
                check(remote.put(entry.fileId, entry) == null) { "Drive inventory changed during review" }
            }
            val cursor = page.nextPageToken ?: break
            check(cursors.add(cursor)) { "Drive inventory could not be reviewed consistently" }
            next = cursor
            capped = pageNumber == MAX_PAGES
        }
        val rows = remote.values
            .sortedWith(compareByDescending<V383DriveInventoryEntry> { it.createdAtMillis }.thenBy { it.fileId })
            .map { entry ->
                val size = local[entry.fileId]
                V386InventoryRow(entry, when {
                    size == null -> V386InventoryMatch.NO_LOCAL_RECEIPT
                    size == entry.encryptedBytes -> V386InventoryMatch.RECEIPT_SIZE_MATCH
                    else -> V386InventoryMatch.RECEIPT_SIZE_CHANGED
                })
            }
        requireCurrent()
        return V386BackupInventoryReview(
            rows, capped, if (capped) emptyList() else (local.keys - remote.keys).sorted(),
        )
    }
}
