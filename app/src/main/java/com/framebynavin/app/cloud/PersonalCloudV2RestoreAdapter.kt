package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V382RecoveryEvidenceGuard
import com.framebynavin.app.personal.*
import com.framebynavin.app.personal.spaces.V289SpaceState
import com.framebynavin.app.personal.spaces.V289SpacesMetadataCodec
import java.io.ByteArrayInputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Offline adapter for an already authenticated account-bound v2 working-record
 * snapshot. NOT a full archive, automatic sync writer, or network client.
 * Uses the existing native journal for explicitly approved additive import.
 * Same-ID edits/deletions remain conflicts, not silent replacements.
 */
internal class PersonalCloudV2RestoreAdapter(context: Context) {
    private val app = context.applicationContext

    internal data class Review(
        val headRevision: Long,
        val payloadSha256: String,
        val baselineDigest: String,
        val targetDigest: String,
        val additions: Int,
    )

    suspend fun review(head: PersonalCloudHead): Review =
        StabilizationPersonalMutationGate.withStableSnapshot(app) {
            withContext(Dispatchers.IO) {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                plan(head).first
            }
        }

    /** Password is supplied by the owner solely to encrypt the local
     * recovery transaction. No cloud credential or stored password is created.
     * Caller must independently bind the head to a current account/session.
     */
    suspend fun restoreReviewed(
        head: PersonalCloudHead,
        reviewed: Review,
        recoveryPassphrase: CharArray,
        ownerApproved: Boolean,
        acknowledgedPartialCoverage: Boolean,
        beforeCloudJournalPrepare: (() -> Unit)? = null,
    ): Phase1V2OwnerRestoreCoordinator.Finished {
        require(ownerApproved && acknowledgedPartialCoverage &&
            recoveryPassphrase.size in 12..1024)
        val encrypted = StabilizationPersonalMutationGate.withStableSnapshot(app) {
            withContext(Dispatchers.IO) {
                check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
                val (fresh, components) = plan(head)
                check(fresh == reviewed) { "Personal sync review changed; review again" }
                check(fresh.additions > 0) { "No new Personal records to import" }
                val buffer = PersonalCloudBoundedArchiveBuffer()
                V300EncryptedPersonalArchive.write(
                    components, emptyList(), recoveryPassphrase, buffer)
                buffer.toByteArray()
            }
        }
        val escrowPassword = recoveryPassphrase.copyOf()
        try {
            return Phase1V2OwnerRestoreCoordinator(app).restoreOwnerApproved(
                ByteArrayInputStream(encrypted), recoveryPassphrase, escrowPassword,
                ownerConfirmedAdditions = true,
                acknowledgedNonPortableAlarmsAndSongs = true,
                expectedReviewedBaselineDigest = reviewed.baselineDigest,
                expectedReviewedTargetDigest = reviewed.targetDigest,
                beforeCloudJournalPrepare = beforeCloudJournalPrepare,
            )
        } finally {
            escrowPassword.fill('\u0000')
        }
    }

    private suspend fun plan(head: PersonalCloudHead): Pair<Review, V300PersonalComponents> {
        require(head.revision > 0)
        val hash = MessageDigest.getInstance("SHA-256")
            .digest(head.payload.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        require(hash == head.payloadSha256) { "Personal cloud payload checksum mismatch" }
        val decoded = PersonalCloudPortableSnapshotCodec.decode(head.payload)
        require(!decoded.legacyPersonalOnly) { "Legacy snapshot lacks challenge coverage" }
        val habits = decoded.singleActivityChallenges()
        require(habits.all { it == PersonalCloudHabitPortablePolicy.project(it) }) {
            "Cloud challenge includes nonportable device state"
        }
        val baseline = V301LocalRecoveryReader(app).readV2()
        val localPersonal = PersonalCompletionBackupCodec.decode(baseline.components.personal)
        val localSpaces = V303SpaceReceiptArchiveCodec.decode(
            baseline.components.spaces, localPersonal).spaces.mapTo(HashSet()) { it.id }
        val localGroups = V298ReminderGroupCodec.decode(baseline.components.groups)
            .mapTo(HashSet()) { it.id }
        require(habits.all {
            (it.linkedSpaceId == null || it.linkedSpaceId in localSpaces) &&
                (it.linkedGroupId == null || it.linkedGroupId in localGroups)
        }) { "Cloud challenge requires missing Space or Group; restore the full archive first" }
        // Empty uncovered sections mean no incoming additions, NOT deletion
        // or proof of remote coverage. Native target merges existing domains.
        val incoming = V300PersonalComponents(
            personal = decoded.personalJson,
            challenges = V297ChallengeCodec.encode(emptyList()),
            groups = V298ReminderGroupCodec.encode(emptyList()),
            spaces = V289SpacesMetadataCodec.encode(V289SpaceState()),
            singleActivityChallenges = requireNotNull(decoded.singleActivityJson),
        )
        V382UnifiedPortableSelectedPolicy.inspectSelected(incoming)
        val target = Phase1V2RestoreTargetPolicy.propose(baseline, incoming, emptyList())
        return Review(head.revision, hash, target.baselineDigest,
            target.targetDigest, target.preview.proposedAdditions) to incoming
    }
}
