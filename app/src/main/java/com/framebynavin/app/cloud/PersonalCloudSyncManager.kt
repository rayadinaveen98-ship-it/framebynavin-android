package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.personal.PersonalBackupTransfer
import com.framebynavin.app.personal.Phase1HabitStore
import com.framebynavin.app.personal.PersonalLinkProtectionException
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.security.MessageDigest

/** Personal reminders sync separately from Creator records, using the SAME Sync Now action.
 * A different device's edits can never be overwritten without an explicit user choice.
 */
internal sealed interface PersonalCloudResult {
    data class Synced(val count: Int, val message: String) : PersonalCloudResult
    data class Restored(val count: Int, val needsAttention: Boolean) : PersonalCloudResult
    data class Conflict(val localCount: Int, val cloudCount: Int, val revision: Long,
        val review: CloudConflictReview? = null) : PersonalCloudResult
    data class Failure(val message: String, val retryable: Boolean) : PersonalCloudResult
}

internal data class PersonalCloudHead(
    val revision: Long,
    val payloadSha256: String,
    val payload: String,
)

/** Functional CAS decision shared with JVM/Android regression tests. */
internal object PersonalCloudReconciliation {
    fun decide(
        localHash: String,
        remoteHash: String?,
        lastSyncedHash: String?,
        localIsEmpty: Boolean,
    ): CreatorCloudReconciliationAction {
        if (remoteHash == null) return if (localIsEmpty)
            CreatorCloudReconciliationAction.NO_CHANGE
        else CreatorCloudReconciliationAction.UPLOAD_LOCAL
        return CreatorCloudReconciliationPolicy.decide(
            localHash, remoteHash, lastSyncedHash, localIsEmpty,
        )
    }
}

/** Only account-scoped hashes here; never cache Personal reminder notes in preferences. */
internal class PersonalCloudCursor(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(
        "backlot_personal_cloud_cursor_v279", Context.MODE_PRIVATE,
    )
    private fun key(userId: String): String {
        require(userId.matches(Regex("[a-fA-F0-9-]{36}"))) { "Invalid Personal account" }
        return "synced_hash_$userId"
    }
    fun lastHash(userId: String): String? = prefs.getString(key(userId), null)
    fun ownerUserId(): String? = prefs.getString("personal_workspace_owner", null)
    fun lastRevision(userId: String): Long? =
        prefs.getLong(key(userId) + "_revision", 0L).takeIf { it > 0L }

    /** Device-local durable review fence, not a remote synchronization receipt.
     * Set before entering a replacement transaction, retain through rollback
     * or crash, clear only after explicit reviewed exact cloud confirmation.
     * Also binds an unbound workspace to the explicitly approved account. */
    fun pendingReviewToken(): String? = prefs.getString("personal_pending_review", null)

    fun beginReviewedReplacement(userId: String, expectedToken: String?): String {
        key(userId)
        check(ownerUserId().let { it == null || it == userId }) { "Different Personal workspace owner" }
        check(pendingReviewToken() == expectedToken) { "Recovery review changed" }
        val token = java.util.UUID.randomUUID().toString()
        check(prefs.edit().putString("personal_workspace_owner", userId)
            .putString("personal_pending_review", token).commit()) {
            "Could not persist Personal recovery review fence"
        }
        return token
    }

    fun record(userId: String, hash: String, revision: Long? = null,
        clearReviewedToken: String? = null) {
        check(ownerUserId().let { it == null || it == userId }) { "Different Personal workspace owner" }
        check(pendingReviewToken() == clearReviewedToken) {
            "Explicit Personal recovery review required before confirming synchronization"
        }
        require(clearReviewedToken == null || revision != null)
        require(hash.matches(Regex("[a-f0-9]{64}"))) { "Invalid sync hash" }
        require(revision == null || revision > 0L)
        val edit = prefs.edit()
            .putString(key(userId), hash)
            .putString("personal_workspace_owner", userId)
        if (clearReviewedToken != null) edit.remove("personal_pending_review")
        if (revision == null) edit.remove(key(userId) + "_revision")
        else edit.putLong(key(userId) + "_revision", revision)
        check(edit.commit()) {
            "Could not record confirmed Personal cloud synchronization"
        }
    }
}

/** Interim release-blocker guard until cloud payload v2 carries the exact Done receipts.
 * Do not mistake this for successful backup of single-activity 21-day challenges.
 */
internal class PersonalCloudIncompleteChallengeCoverage : IllegalStateException(
    "Single-activity 21-day challenge progress is not included in Personal cloud sync yet. " +
        "No Personal cloud upload or restore was performed.",
)

internal object PersonalCloudChallengeCoveragePolicy {
    fun requireFullCoverage(singleActivityChallengeCount: Int) {
        require(singleActivityChallengeCount >= 0) { "Invalid challenge count" }
        if (singleActivityChallengeCount > 0) {
            throw PersonalCloudIncompleteChallengeCoverage()
        }
    }
}

internal class PersonalCloudSyncManager(context: Context) {
    private val app = context.applicationContext
    private val account = CloudSyncManager(app)
    private val api = CloudApiClient()
    private val transfer = PersonalBackupTransfer(app)
    private val cursor = PersonalCloudCursor(app)

    suspend fun syncNow(
        expectedUserId: String? = null,
        expectedIdentity: CloudWorkIdentity? = null,
    ): PersonalCloudResult = safely {
        val identity = expectedIdentity ?: account.workIdentity() ?: throw CloudAccountChanged()
        if (expectedUserId != null && expectedUserId != identity.userId) throw CloudAccountChanged()
        if (PersonalCloudV2ReleaseGate.CERTIFIED) {
            return@safely PersonalCloudV2SyncManager(app).syncNow(identity)
        }
        check(cursor.pendingReviewToken() == null) { "Explicit Personal recovery review required" }
        check(cursor.lastRevision(identity.userId) == null) {
            "A versioned cloud cursor exists. Legacy synchronization must not downgrade it."
        }
        requireChallengeCoverage()
        account.withWorkSession(identity) { session ->
            if (expectedUserId != null && expectedUserId != session.userId) {
                return@withWorkSession PersonalCloudResult.Failure(
                    "Account changed before Personal sync. No Personal data was transferred.", false,
                )
            }
            val local = prepareLocal()
            val remote = api.fetchPersonalSyncHead(session)
            if (remote != null) {
                check(sha256(remote.payload) == remote.payloadSha256) {
                    "Personal cloud checksum mismatch; nothing was overwritten"
                }
                transfer.preview(remote.payload) // verify inner reminders/history checksum too
            }
            // An existing Personal workspace must never silently upload to a
            // different Google identity after sign-out/account switch.
            val owner = cursor.ownerUserId()
            // Even an empty covered subset may have other Personal domains.
            // Never silently rebind an established workspace to another owner.
            if (owner != null && owner != session.userId) {
                return@withWorkSession conflict(identity, local, remote)
            }
            val last = cursor.lastHash(session.userId)
            when (PersonalCloudReconciliation.decide(
                localHash = local.hash, remoteHash = remote?.payloadSha256,
                lastSyncedHash = last, localIsEmpty = local.count == 0 && local.completions == 0,
            )) {
                CreatorCloudReconciliationAction.NO_CHANGE -> {
                    account.requireWorkIdentity(identity)
                    check(prepareLocal().hash == local.hash) { "Phone copy changed; sync again." }
                    if (remote != null) cursor.record(session.userId, local.hash)
                    PersonalCloudResult.Synced(local.count,
                        if (remote == null) "No Personal Reminders to sync yet."
                        else "Personal Reminders are up to date.")
                }
                CreatorCloudReconciliationAction.UPLOAD_LOCAL ->
                    push(session, identity, local, remote?.revision)
                CreatorCloudReconciliationAction.RESTORE_CLOUD ->
                    restore(session, identity, local.hash, requireNotNull(remote))
                CreatorCloudReconciliationAction.REQUIRE_CHOICE ->
                    conflict(identity, local, requireNotNull(remote))
            }
        }
    }

    /** A stale or missing review is never authorization to transfer data. */
    suspend fun keepThisPhone(review: CloudConflictReview? = null): PersonalCloudResult =
        resolveReviewed(review, useCloud = false)

    suspend fun useCloudCopy(review: CloudConflictReview? = null): PersonalCloudResult =
        resolveReviewed(review, useCloud = true)

    private suspend fun resolveReviewed(
        review: CloudConflictReview?,
        useCloud: Boolean,
    ): PersonalCloudResult = safely {
        val selected = requireNotNull(review) { "Sync again to review both copies." }
        val identity = selected.identity()
        check(cursor.pendingReviewToken() == null) { "Explicit Personal recovery review required" }
        check(!PersonalCloudV2ReleaseGate.CERTIFIED && cursor.lastRevision(identity.userId) == null) {
            "Legacy conflict choices cannot modify a versioned Personal cloud copy."
        }
        account.withWorkSession(identity) { session ->
            requireChallengeCoverage()
            val local = prepareLocal()
            val remote = api.fetchPersonalSyncHead(session)
            if (remote != null) {
                check(sha256(remote.payload) == remote.payloadSha256)
                transfer.preview(remote.payload)
            }
            selected.requireCurrent(identity, local.hash, remote?.revision ?: 0L,
                remote?.payloadSha256, cursor.ownerUserId(), "personal")
            check(cursor.ownerUserId().let { it == null || it == identity.userId }) {
                "Different workspace owner; sign in to the original account first."
            }
            account.requireWorkIdentity(identity)
            if (useCloud) restore(session, identity, local.hash,
                requireNotNull(remote) { "No cloud copy to restore." })
            else push(session, identity, local, remote?.revision)
        }
    }

    private suspend fun requireChallengeCoverage() {
        check(!com.framebynavin.app.data.V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
            "Resolve recovery before syncing Personal records."
        }
        PersonalCloudChallengeCoveragePolicy.requireFullCoverage(
            Phase1HabitStore(app).load().size,
        )
    }

    private suspend fun prepareLocal(): Local {
        requireChallengeCoverage()
        // Strip device-only alarm leases and non-portable custom music URIs.
        val payload = transfer.exportForCloud()
        val preview = transfer.preview(payload)
        return Local(payload, sha256(payload), preview.reminderCount, preview.completionCount)
    }

    private suspend fun restore(session: CloudSession, identity: CloudWorkIdentity,
        expectedLocalHash: String, cloud: PersonalCloudHead): PersonalCloudResult {
        check(sha256(cloud.payload) == cloud.payloadSha256) {
            "Personal cloud checksum mismatch; local reminders were not replaced"
        }
        val preview = transfer.preview(cloud.payload)
        // Final pre-restore gate: an uncovered local challenge must never be
        // omitted from what appears to be a full Personal cloud restore.
        requireChallengeCoverage()
        val receipt = transfer.restoreApproved(cloud.payload) {
            requireChallengeCoverage()
            account.requireWorkIdentity(identity)
            check(prepareLocal().hash == expectedLocalHash) {
                "Phone copy changed; sync again before restoring."
            }
        }
        account.requireWorkIdentity(identity)
        cursor.record(session.userId, cloud.payloadSha256)
        return PersonalCloudResult.Restored(preview.reminderCount, receipt.recoveryAttentionNeeded)
    }

    private suspend fun push(session: CloudSession, identity: CloudWorkIdentity,
        local: Local, expectedRevision: Long?): PersonalCloudResult {
        // This is still an interim read gate, not a multi-store cloud transaction.
        requireChallengeCoverage()
        account.requireWorkIdentity(identity)
        check(prepareLocal().hash == local.hash) { "Phone copy changed; sync again." }
        account.requireWorkIdentity(identity)
        return when (val pushed = api.pushPersonalSyncSnapshot(
            session, expectedRevision, local.payload, local.hash,
        )) {
            "accepted" -> {
                account.requireWorkIdentity(identity)
                cursor.record(session.userId, local.hash)
                PersonalCloudResult.Synced(local.count, "Personal Reminders backed up.")
            }
            "conflict" -> {
                val remote = api.fetchPersonalSyncHead(session)
                    ?: return PersonalCloudResult.Failure("Personal cloud copy changed during sync. Try again.", true)
                conflict(identity, local, remote)
            }
            else -> PersonalCloudResult.Failure("Personal cloud response was not confirmed.", true)
        }
    }

    private fun conflict(identity: CloudWorkIdentity, local: Local, cloud: PersonalCloudHead?): PersonalCloudResult {
        account.requireWorkIdentity(identity)
        val count = cloud?.let {
            check(sha256(it.payload) == it.payloadSha256)
            transfer.preview(it.payload).reminderCount
        } ?: 0
        val revision = cloud?.revision ?: 0L
        val review = CloudConflictReview(identity.userId, identity.generation, local.hash,
            revision, cloud?.payloadSha256, cursor.ownerUserId(), "personal")
        return PersonalCloudResult.Conflict(local.count, count, revision, review)
    }

    private suspend fun safely(block: suspend () -> PersonalCloudResult): PersonalCloudResult =
        try { block() } catch (cancel: CancellationException) {
            throw cancel
        } catch (error: Throwable) {
            // Do not emit private names/notes or an unbounded stacktrace into the UI.
            val retryable = error !is IllegalArgumentException && error !is IllegalStateException
            PersonalCloudResult.Failure(
                if (error is CloudHttpException && error.statusCode == 401)
                    "Personal cloud session expired; sign in again."
                else if (error is CloudHttpException && error.statusCode == 403)
                    "Personal cloud access was denied."
                else if (error is PersonalCloudIncompleteChallengeCoverage)
                    error.message ?: "Single-activity challenge progress is not included in cloud sync."
                else if (error is PersonalLinkProtectionException)
                    error.message ?: "Personal cloud replacement would remove linked reminders."
                else if (error is CloudAccountChanged || error is IllegalStateException || error is IllegalArgumentException)
                    "Personal sync was not confirmed. Review the current account and both copies again."
                else "Personal Reminders were NOT confirmed synced. Check connection and try again.",
                retryable,
            )
        }

    private data class Local(val payload: String, val hash: String, val count: Int, val completions: Int)
    private fun sha256(raw: String): String =
        MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
}
