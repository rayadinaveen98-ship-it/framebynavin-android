package com.framebynavin.app.cloud

/** Remote metadata only. An entry never represents a verified archive or permission to restore. */
internal data class V383DriveInventoryEntry(
    val fileId: String,
    val createdAtMillis: Long,
    val encryptedBytes: Long,
)

internal data class V383DriveInventoryPage(
    val entries: List<V383DriveInventoryEntry>,
    val nextPageToken: String?,
)

/** Exposed only by the existing OAuth proof bound to the current Backlot login generation. */
internal interface V386DriveInventoryTransport : V383AccountBoundDriveTransport {
    suspend fun listEncryptedCopies(pageToken: String?): V383DriveInventoryPage
}
