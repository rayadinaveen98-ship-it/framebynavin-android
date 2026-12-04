package com.framebynavin.app.cloud

import java.security.MessageDigest

/** Version-aware working-record sync decision. No write authority is granted
 * by this policy. A reviewed native recovery and the server CAS remain required.
 */
internal enum class PersonalCloudV2Action {
    EMPTY, NO_CHANGE, CREATE_V2, UPGRADE_LEGACY, PUBLISH_LOCAL_V2,
    REVIEW_REMOTE_V2, REVIEW_DIVERGENCE, REVIEW_LEGACY, MISSING_KNOWN_HEAD,
    FOREIGN_WORKSPACE,
}

internal object PersonalCloudV2Reconciliation {
    fun decide(
        local: PersonalCloudV2Snapshot,
        remote: PersonalCloudHead?,
        lastSyncedHash: String?,
        workspaceOwner: String?,
        currentOwner: String,
    ): PersonalCloudV2Action {
        require(currentOwner.isNotBlank())
        require(lastSyncedHash == null || lastSyncedHash.matches(Regex("[a-f0-9]{64}")))
        require(local.sha256 == hash(local.payload))
        val localBundle = PersonalCloudPortableSnapshotCodec.decode(local.payload)
        require(!localBundle.legacyPersonalOnly)
        val personal = com.framebynavin.app.personal.PersonalCompletionBackupCodec.decode(localBundle.personalJson)
        val habits = localBundle.singleActivityChallenges()
        require(local.reminderCount == personal.reminders.size &&
            local.completionCount == personal.completions.size &&
            local.challengeCount == habits.size &&
            local.challengeDoneCount == habits.sumOf { it.confirmations.size } &&
            local.linkedChallengeCount == habits.count { it.linkedSpaceId != null || it.linkedGroupId != null })
        if (workspaceOwner != null && workspaceOwner != currentOwner)
            return PersonalCloudV2Action.FOREIGN_WORKSPACE
        if (remote == null) return when {
            lastSyncedHash != null -> PersonalCloudV2Action.MISSING_KNOWN_HEAD
            local.isEmpty -> PersonalCloudV2Action.EMPTY
            else -> PersonalCloudV2Action.CREATE_V2
        }
        require(remote.revision > 0 && remote.payloadSha256 == hash(remote.payload))
        val remoteBundle = PersonalCloudPortableSnapshotCodec.decode(remote.payload)
        if (remoteBundle.legacyPersonalOnly) {
            // A legacy copy NEVER proves remote challenge coverage. Upgrade
            // only if its reminder/history bytes match the local inner copy,
            // or the prior confirmed cursor proves no remote changes.
            return if (remoteBundle.personalJson == localBundle.personalJson ||
                lastSyncedHash == remote.payloadSha256)
                PersonalCloudV2Action.UPGRADE_LEGACY
            else PersonalCloudV2Action.REVIEW_LEGACY
        }
        return when {
            local.sha256 == remote.payloadSha256 -> PersonalCloudV2Action.NO_CHANGE
            lastSyncedHash == remote.payloadSha256 -> PersonalCloudV2Action.PUBLISH_LOCAL_V2
            // Neither fresh phone nor known unchanged local is permission
            // for unattended replacement: use the reviewed native adapter.
            local.isEmpty && lastSyncedHash == null -> PersonalCloudV2Action.REVIEW_REMOTE_V2
            lastSyncedHash == local.sha256 -> PersonalCloudV2Action.REVIEW_REMOTE_V2
            else -> PersonalCloudV2Action.REVIEW_DIVERGENCE
        }
    }

    private fun hash(raw: String): String = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
