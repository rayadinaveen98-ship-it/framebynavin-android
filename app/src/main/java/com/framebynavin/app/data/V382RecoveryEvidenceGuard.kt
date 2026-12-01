package com.framebynavin.app.data

import android.content.Context
import java.io.File
import java.nio.file.Files
import java.nio.file.LinkOption

/**
 * Presence-only safety check. Never opens, mutates or deletes recovery evidence.
 * Any existing combined recovery path, including an unreadable or interrupted
 * one, blocks in-app reset and new unified operations. Not a restore permit.
 */
internal object V382RecoveryEvidenceGuard {
    private val roots = listOf(
        "backlot-unified-owner-restore-preparation-v1",
        "backlot-unified-owner-recovery-escrow-v1",
        V344UnifiedRestoreJournal.ROOT_NAME,
        "backlot-unified-owner-recovery-decision-v1",
    )

    fun blocksNewOperations(context: Context): Boolean =
        blocksNewOperations(context.applicationContext.filesDir)

    internal fun blocksNewOperations(filesDir: File): Boolean =
        roots.any { name ->
            // notExists returns false for unknown/inaccessible paths: fail closed.
            !Files.notExists(File(filesDir, name).toPath(), LinkOption.NOFOLLOW_LINKS)
        }
}
