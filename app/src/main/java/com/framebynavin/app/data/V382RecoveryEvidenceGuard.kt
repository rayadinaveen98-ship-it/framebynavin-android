package com.framebynavin.app.data

import android.content.Context
import com.framebynavin.app.personal.Phase1V2RecoveryRoots
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/**
 * Presence-only safety check. Never opens, mutates or deletes recovery evidence.
 * Combined or standalone active restore evidence blocks in-app reset and new
 * unified operations. Retained, completed backup history does not. Not a
 * restore permit or a substitute for the transaction mutexes.
 */
internal object V382RecoveryEvidenceGuard {
    private val roots = listOf(
        "backlot-unified-owner-restore-preparation-v1",
        "backlot-unified-owner-recovery-escrow-v1",
        V344UnifiedRestoreJournal.ROOT_NAME,
        "backlot-unified-owner-recovery-decision-v1",
        "backlot-personal-active-restore-transaction",
        Phase1V2RecoveryRoots.ACTIVE_NAME,
    )

    fun blocksNewOperations(context: Context): Boolean =
        blocksNewOperations(context.applicationContext.filesDir)

    internal fun blocksNewOperations(filesDir: File): Boolean {
        if (roots.any { name -> presentOrUnknown(File(filesDir, name)) }) return true
        val creator = File(filesDir, "creator_restore_recovery_v181")
        if (!presentOrUnknown(creator)) return false
        // This directory also holds ordinary historical copies. Only active
        // journal evidence (or an unsafe/unreadable directory) blocks.
        if (!Files.isDirectory(creator.toPath(), LinkOption.NOFOLLOW_LINKS)) return true
        return listOf("pending.json", "pending.json.bak", "pending.json.new").any {
            presentOrUnknown(File(creator, it))
        }
    }

    private fun presentOrUnknown(file: File): Boolean =
        !Files.notExists(file.toPath(), LinkOption.NOFOLLOW_LINKS)
}
