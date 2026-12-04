package com.framebynavin.app.cloud

internal enum class CreatorCloudReconciliationAction {
    UPLOAD_LOCAL,
    RESTORE_CLOUD,
    NO_CHANGE,
    REQUIRE_CHOICE,
}

/** Pure reconciliation policy; no I/O and deliberately no last-write-wins fallback. */
internal object CreatorCloudReconciliationPolicy {
    fun decide(
        localContentSha256: String,
        cloudContentSha256: String?,
        lastSyncedContentSha256: String?,
        localIsFresh: Boolean,
    ): CreatorCloudReconciliationAction {
        if (cloudContentSha256 == null) return CreatorCloudReconciliationAction.UPLOAD_LOCAL
        if (localContentSha256 == cloudContentSha256) return CreatorCloudReconciliationAction.NO_CHANGE

        val last = lastSyncedContentSha256.orEmpty()
        if (last.isBlank()) {
            return if (localIsFresh) CreatorCloudReconciliationAction.RESTORE_CLOUD
            else CreatorCloudReconciliationAction.REQUIRE_CHOICE
        }

        return when {
            last == cloudContentSha256 -> CreatorCloudReconciliationAction.UPLOAD_LOCAL
            last == localContentSha256 -> CreatorCloudReconciliationAction.RESTORE_CLOUD
            else -> CreatorCloudReconciliationAction.REQUIRE_CHOICE
        }
    }
}

/** Exact-mode cursor continuity. A current revision CAS alone does not
 * authorize an automatic overwrite after unseen remote revisions (ABA).
 * Never infer an empty workspace from project/idea counts. */
internal object CreatorExactContinuityPolicy {
    fun requireKnownHead(lastRevision: Long, lastHash: String, remoteRevision: Long?, remoteHash: String?) {
        require(lastRevision >= 0L)
        require((remoteRevision == null) == (remoteHash == null))
        if (lastRevision > 0L) {
            check(lastHash.matches(Regex("[a-f0-9]{64}"))) { "Creator cursor integrity requires review" }
            check(remoteRevision != null && remoteRevision >= lastRevision) {
                "Previously confirmed Creator cloud revision is missing or older; recovery review required."
            }
            if (remoteRevision == lastRevision) check(remoteHash == lastHash) {
                "Known Creator cloud revision has different content."
            }
        }
    }

    fun decide(localHash: String, remoteHash: String?, remoteRevision: Long?,
        lastHash: String, lastRevision: Long): CreatorCloudReconciliationAction {
        requireKnownHead(lastRevision, lastHash, remoteRevision, remoteHash)
        if (remoteHash == null) {
            check(lastHash.isBlank()) { "Previously confirmed Creator cloud copy is missing." }
            return CreatorCloudReconciliationAction.UPLOAD_LOCAL
        }
        if (localHash == remoteHash) return CreatorCloudReconciliationAction.NO_CHANGE
        // Explicitly review incoming replacement on a fresh or unbound phone.
        // In particular, task/project counts cannot prove an empty workspace.
        return if (lastRevision > 0L && remoteRevision == lastRevision && remoteHash == lastHash)
            CreatorCloudReconciliationAction.UPLOAD_LOCAL
        else CreatorCloudReconciliationAction.REQUIRE_CHOICE
    }
}
