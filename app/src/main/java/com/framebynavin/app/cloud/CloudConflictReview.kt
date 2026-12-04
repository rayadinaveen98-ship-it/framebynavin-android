package com.framebynavin.app.cloud

/** Non-secret, ephemeral identity of the two copies actually shown to owner.
 * Never persisted as authorization, and never substitutes for server CAS/RLS.
 */
data class CloudConflictReview internal constructor(
    val accountId: String,
    val loginGeneration: Long,
    val localSha256: String,
    val remoteRevision: Long,
    val remoteSha256: String?,
    val workspaceOwnerId: String?,
    val domain: String,
) {
    init {
        require(accountId.isNotBlank() && loginGeneration >= 0 && remoteRevision >= 0)
        require(localSha256.matches(Regex("[a-f0-9]{64}")))
        require((remoteRevision == 0L) == (remoteSha256 == null))
        require(remoteSha256 == null || remoteSha256.matches(Regex("[a-f0-9]{64}")))
        require(domain == "personal" || domain == "creator")
    }

    internal fun identity() = CloudWorkIdentity(accountId, loginGeneration)

    internal fun requireCurrent(
        identity: CloudWorkIdentity,
        localHash: String,
        revision: Long,
        remoteHash: String?,
        owner: String?,
        expectedDomain: String,
    ) {
        check(this.identity() == identity && localSha256 == localHash &&
            remoteRevision == revision && remoteSha256 == remoteHash &&
            workspaceOwnerId == owner && domain == expectedDomain) {
            "The reviewed copies or account changed. Sync again before choosing."
        }
    }
}
