package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V382RecoveryEvidenceGuard

/** Closed until backend format guard, reviewed restoration UI, complete
 * mutation semantics and signed multi-device QA are certified. */
internal object PersonalCloudV2ReleaseGate {
    const val CERTIFIED = false
}

/** Existing revision CAS and native owner-approved recovery; never restores
 * automatically, never records merged-but-different local data as synced.
 * This manager is not a full encrypted Personal archive or a deployment.
 */
internal class PersonalCloudV2SyncManager(context: Context) {
    private val app = context.applicationContext
    private val account = CloudSyncManager(app)
    private val api = CloudApiClient()
    private val cursor = PersonalCloudCursor(app)
    private val source = PersonalCloudV2SnapshotSource(app)
    private val restore = PersonalCloudV2RestoreAdapter(app)

    internal data class ReviewedRestore(
        val identity: CloudWorkIdentity,
        val localHash: String,
        val remoteRevision: Long,
        val remoteHash: String,
        val nativeReview: PersonalCloudV2RestoreAdapter.Review,
    )

    internal data class ReviewedReplacement(
        val identity: CloudWorkIdentity,
        val localHash: String,
        val remoteRevision: Long,
        val remoteHash: String,
        val nativeReview: PersonalCloudV2ReplacementPolicy.Review?,
        val details: PersonalCloudConflictDetails.Review,
        val reviewToken: String?,
    )

    /** Read-only until a distinct owner-approved replacement action. */
    suspend fun reviewReplacement(identity: CloudWorkIdentity): ReviewedReplacement =
        account.withWorkSession(identity) { session ->
            requireEligible(identity)
            val local = source.capture()
            val head = requireNotNull(api.fetchPersonalSyncHead(session))
            verifyHead(head)
            requireKnownHeadContinuity(identity, head)
            val baseline = com.framebynavin.app.personal.V301LocalRecoveryReader(app).readV2()
            val native = try {
                PersonalCloudV2ReplacementPolicy.propose(baseline, head)
            } catch (_: IllegalArgumentException) {
                null // Missing dependencies/legacy coverage prohibit phone replacement only.
            }
            val details = PersonalCloudConflictDetails.compare(local.payload, head.payload)
            requireEligible(identity)
            check(source.capture() == local && api.fetchPersonalSyncHead(session) == head)
            ReviewedReplacement(identity, local.sha256, head.revision, head.payloadSha256, native, details,
                cursor.pendingReviewToken())
        }

    suspend fun replaceReviewed(
        reviewed: ReviewedReplacement,
        passphrase: CharArray,
        ownerApprovedReplacement: Boolean,
        acknowledgedPartialCoverage: Boolean,
        acknowledgedDeviceSettings: Boolean,
    ): PersonalCloudResult = account.withWorkSession(reviewed.identity) { session ->
        require(ownerApprovedReplacement && acknowledgedPartialCoverage && acknowledgedDeviceSettings)
        val identity = reviewed.identity
        requireEligible(identity)
        val head = requireNotNull(api.fetchPersonalSyncHead(session))
        verifyHead(head)
        requireKnownHeadContinuity(identity, head)
        check(head.revision == reviewed.remoteRevision && head.payloadSha256 == reviewed.remoteHash &&
            source.capture().sha256 == reviewed.localHash) { "Reviewed copies changed" }
        val nativeReview = requireNotNull(reviewed.nativeReview)
        check(nativeReview.originalDigest != nativeReview.targetDigest)
        requireEligible(identity)
        // Persist BEFORE any native recovery write. Even a crash after journal
        // retirement or rollback cannot turn an old cursor into upload authority.
        val fence = cursor.beginReviewedReplacement(identity.userId, reviewed.reviewToken)
        val installed = com.framebynavin.app.personal.Phase1V2OwnerRestoreCoordinator(app)
            .replaceCoveredCloudReviewed(head, nativeReview, passphrase,
                ownerApprovedReplacement, acknowledgedDeviceSettings) { requireEligible(identity) }
        requireEligible(identity)
        val localAfter = source.capture()
        val remoteAfter = api.fetchPersonalSyncHead(session)
        remoteAfter?.let(::verifyHead)
        requireEligible(identity)
        if (remoteAfter == head && localAfter.sha256 == head.payloadSha256) {
            cursor.record(identity.userId, head.payloadSha256, head.revision, fence)
            PersonalCloudResult.Restored(localAfter.reminderCount, installed.deliveryAttentionNeeded)
        } else PersonalCloudResult.Failure(
            "Reviewed Personal replacement saved. Copies still differ; synchronization not confirmed.", false)
    }

    /** Explicit keep-phone authorizes overwriting ONLY the reviewed cloud head.
     * No local restore is implied. Old remote history retention is a separate
     * server release gate; this entrypoint remains disabled with v2. */
    suspend fun keepPhoneReviewed(
        reviewed: ReviewedReplacement,
        ownerApprovedCloudOverwrite: Boolean,
        acknowledgedPartialCoverage: Boolean,
    ): PersonalCloudResult = account.withWorkSession(reviewed.identity) { session ->
        require(ownerApprovedCloudOverwrite && acknowledgedPartialCoverage)
        val identity = reviewed.identity
        requireEligible(identity)
        val head = requireNotNull(api.fetchPersonalSyncHead(session))
        verifyHead(head)
        requireKnownHeadContinuity(identity, head)
        val local = source.capture()
        check(cursor.pendingReviewToken() == reviewed.reviewToken) { "Recovery review changed" }
        check(head.revision == reviewed.remoteRevision && head.payloadSha256 == reviewed.remoteHash &&
            local.sha256 == reviewed.localHash &&
            PersonalCloudConflictDetails.compare(local.payload, head.payload) == reviewed.details) {
            "Reviewed copies changed; compare again"
        }
        if (local.sha256 == head.payloadSha256) {
            requireEligible(identity)
            cursor.record(identity.userId, head.payloadSha256, head.revision, reviewed.reviewToken)
            PersonalCloudResult.Synced(local.reminderCount, "Covered copies already match.")
        } else publish(session, identity, local, head, explicitReviewedOverwrite = true,
            clearReviewedToken = reviewed.reviewToken)
    }

    private fun requireEligible(identity: CloudWorkIdentity) {
        check(PersonalCloudV2ReleaseGate.CERTIFIED) { "Personal v2 sync not certified" }
        account.requireWorkIdentity(identity)
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
            "Resolve recovery before syncing Personal records"
        }
        check(cursor.ownerUserId().let { it == null || it == identity.userId }) {
            "Different workspace owner"
        }
    }

    private fun verifyHead(head: PersonalCloudHead) {
        require(head.revision > 0)
        val hash = java.security.MessageDigest.getInstance("SHA-256")
            .digest(head.payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        require(hash == head.payloadSha256) { "Personal cloud checksum mismatch" }
        PersonalCloudPortableSnapshotCodec.decode(head.payload)
    }

    private fun requireKnownHeadContinuity(identity: CloudWorkIdentity, head: PersonalCloudHead?) {
        val priorRevision = cursor.lastRevision(identity.userId) ?: return
        check(head != null && head.revision >= priorRevision) {
            "Known Personal cloud revision is missing or older; review required"
        }
        if (head.revision == priorRevision) {
            check(head.payloadSha256 == cursor.lastHash(identity.userId)) {
                "Known Personal revision has different bytes"
            }
        }
        check(!PersonalCloudPortableSnapshotCodec.decode(head.payload).legacyPersonalOnly) {
            "Versioned Personal cloud copy was downgraded"
        }
    }

    suspend fun syncNow(identity: CloudWorkIdentity): PersonalCloudResult =
        account.withWorkSession(identity) { session ->
            requireEligible(identity)
            if (cursor.pendingReviewToken() != null) return@withWorkSession PersonalCloudResult.Failure(
                "Personal recovery needs a fresh phone/cloud review. Automatic synchronization is paused.", false)
            val local = source.capture()
            val remote = api.fetchPersonalSyncHead(session)
            remote?.let(::verifyHead)
            requireKnownHeadContinuity(identity, remote)
            val action = PersonalCloudV2Reconciliation.decide(local, remote,
                cursor.lastHash(identity.userId), cursor.ownerUserId(), identity.userId)
            when (action) {
                PersonalCloudV2Action.EMPTY -> PersonalCloudResult.Synced(0,
                    "No covered Personal records to sync.")
                PersonalCloudV2Action.NO_CHANGE -> {
                    requireEligible(identity)
                    check(source.capture().sha256 == local.sha256)
                    val exact = requireNotNull(remote)
                    cursor.record(identity.userId, exact.payloadSha256, exact.revision)
                    PersonalCloudResult.Synced(local.reminderCount,
                        "Covered Personal reminders and single-activity challenges are up to date.")
                }
                PersonalCloudV2Action.CREATE_V2,
                PersonalCloudV2Action.UPGRADE_LEGACY,
                PersonalCloudV2Action.PUBLISH_LOCAL_V2 -> publish(session, identity, local, remote)
                PersonalCloudV2Action.REVIEW_REMOTE_V2,
                PersonalCloudV2Action.REVIEW_DIVERGENCE -> PersonalCloudResult.Failure(
                    "Versioned Personal copies differ. Owner-reviewed recovery required; no automatic replacement.", false)
                PersonalCloudV2Action.REVIEW_LEGACY -> PersonalCloudResult.Failure(
                    "Legacy Personal cloud copy differs. Review before upgrading; challenge coverage is unknown.", false)
                PersonalCloudV2Action.MISSING_KNOWN_HEAD -> PersonalCloudResult.Failure(
                    "Previously confirmed Personal cloud copy is missing. No new copy created.", false)
                PersonalCloudV2Action.FOREIGN_WORKSPACE -> PersonalCloudResult.Failure(
                    "Different workspace account. No Personal data transferred.", false)
            }
        }

    private suspend fun publish(
        session: CloudSession, identity: CloudWorkIdentity,
        selected: PersonalCloudV2Snapshot, remote: PersonalCloudHead?,
        explicitReviewedOverwrite: Boolean = false,
        clearReviewedToken: String? = null,
    ): PersonalCloudResult {
        requireEligible(identity)
        check(source.capture() == selected) { "Phone copy changed before upload" }
        requireEligible(identity)
        check(cursor.pendingReviewToken() == clearReviewedToken &&
            (clearReviewedToken == null || explicitReviewedOverwrite)) { "Recovery review changed" }
        val priorRevision = cursor.lastRevision(identity.userId)
        if (!explicitReviewedOverwrite && priorRevision != null && remote?.revision != priorRevision) {
            return PersonalCloudResult.Failure(
                "Cloud revision changed since last confirmed sync. Review before publishing.", false)
        }
        val expectedNext = Math.addExact(remote?.revision ?: 0L, 1L)
        val status = api.pushPersonalSyncSnapshotExact(session, remote?.revision, remote?.payloadSha256,
            selected.payload, selected.sha256)
        requireEligible(identity)
        if (status == "retention_review_required") return PersonalCloudResult.Failure(
            "Previous cloud copies are retained. Storage retention needs review before another overwrite.", false)
        if (status != "accepted") return PersonalCloudResult.Failure(
            "Personal cloud write not confirmed. Sync again to review current copies.", false)
        // No green receipt based solely on an accepted RPC string.
        val confirmed = requireNotNull(api.fetchPersonalSyncHead(session))
        verifyHead(confirmed)
        check(confirmed.revision == expectedNext && confirmed.payloadSha256 == selected.sha256 &&
            confirmed.payload == selected.payload) { "Personal cloud readback differs from uploaded copy" }
        requireEligible(identity)
        cursor.record(identity.userId, confirmed.payloadSha256, confirmed.revision, clearReviewedToken)
        return if (source.capture().sha256 == selected.sha256)
            PersonalCloudResult.Synced(selected.reminderCount,
                "Covered Personal records and single-activity challenges backed up.")
        else PersonalCloudResult.Failure(
            "Cloud copy verified, but new phone edits remain to sync.", true)
    }

    suspend fun reviewRemote(identity: CloudWorkIdentity): ReviewedRestore =
        account.withWorkSession(identity) { session ->
            requireEligible(identity)
            val local = source.capture()
            val head = requireNotNull(api.fetchPersonalSyncHead(session))
            verifyHead(head)
            requireKnownHeadContinuity(identity, head)
            val native = restore.review(head)
            requireEligible(identity)
            check(source.capture() == local)
            check(api.fetchPersonalSyncHead(session) == head)
            ReviewedRestore(identity, local.sha256, head.revision, head.payloadSha256, native)
        }

    suspend fun restoreReviewed(
        reviewed: ReviewedRestore,
        passphrase: CharArray,
        ownerApproved: Boolean,
        acknowledgedPartialCoverage: Boolean,
    ): PersonalCloudResult = account.withWorkSession(reviewed.identity) { session ->
        require(ownerApproved && acknowledgedPartialCoverage)
        val identity = reviewed.identity
        requireEligible(identity)
        val head = requireNotNull(api.fetchPersonalSyncHead(session))
        verifyHead(head)
        requireKnownHeadContinuity(identity, head)
        check(head.revision == reviewed.remoteRevision &&
            head.payloadSha256 == reviewed.remoteHash &&
            source.capture().sha256 == reviewed.localHash) {
            "Personal copies changed since review"
        }
        requireEligible(identity)
        check(cursor.pendingReviewToken() == null) {
            "Resolve pending Personal recovery through the exact replacement review."
        }
        val fence = cursor.beginReviewedReplacement(identity.userId, null)
        restore.restoreReviewed(head, reviewed.nativeReview, passphrase,
            ownerApproved, acknowledgedPartialCoverage) { requireEligible(identity) }
        requireEligible(identity)
        val localAfter = source.capture()
        val remoteAfter = requireNotNull(api.fetchPersonalSyncHead(session))
        verifyHead(remoteAfter)
        requireEligible(identity)
        if (remoteAfter == head && localAfter.sha256 == head.payloadSha256) {
            cursor.record(identity.userId, head.payloadSha256, head.revision, fence)
            PersonalCloudResult.Restored(localAfter.reminderCount, false)
        } else PersonalCloudResult.Failure(
            "Reviewed additions restored. Copies still differ; synchronization not confirmed.", false)
    }
}
