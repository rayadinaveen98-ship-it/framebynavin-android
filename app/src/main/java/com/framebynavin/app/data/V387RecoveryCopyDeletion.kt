package com.framebynavin.app.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Only a selected completed Creator recovery copy; never a live record or combined escrow. */
internal data class V387RecoveryCopyTicket(val name: String, val bytes: Long, val modified: Long)

internal object V387RecoveryCopyDeletionPolicy {
    private val namePattern = Regex("pre-restore-[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}\\.fbnbackup")

    fun ticket(file: File): V387RecoveryCopyTicket =
        V387RecoveryCopyTicket(file.name, file.length(), file.lastModified())

    fun resolve(root: File, selected: V387RecoveryCopyTicket): File {
        require(namePattern.matches(selected.name) && selected.bytes > 0 && selected.modified > 0)
        check(Files.isDirectory(root.toPath(), LinkOption.NOFOLLOW_LINKS))
        val file = File(root, selected.name)
        check(Files.isRegularFile(file.toPath(), LinkOption.NOFOLLOW_LINKS))
        check(file.canonicalFile.parentFile == root.canonicalFile && ticket(file) == selected)
        check(listOf("pending.json", "pending.json.bak", "pending.json.new",
            selected.name + ".bak", selected.name + ".new").all {
            Files.notExists(File(root, it).toPath(), LinkOption.NOFOLLOW_LINKS)
        }) { "Recovery evidence requires review" }
        return file
    }
}

internal class V387RecoveryCopyDeletion(context: Context) {
    private val app = context.applicationContext

    suspend fun deleteReviewed(selected: V387RecoveryCopyTicket, confirmed: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            require(confirmed)
            CreatorDataGate.transaction {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                val root = File(app.filesDir, "creator_restore_recovery_v181")
                val target = V387RecoveryCopyDeletionPolicy.resolve(root, selected)
                check(root.canonicalFile.parentFile == app.filesDir.canonicalFile)
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                Files.delete(target.toPath())
                Files.notExists(target.toPath(), LinkOption.NOFOLLOW_LINKS)
            }
        }
}
