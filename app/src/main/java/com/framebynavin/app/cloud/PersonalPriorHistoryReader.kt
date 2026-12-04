package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.data.V382RecoveryEvidenceGuard

/** A retained historical revision is never a PersonalCloudHead. In particular
 * it must not be fed into current-head reconciliation or cursor recording. */
internal data class PersonalPriorRevision(
    val revision: Long, val sha256: String, val bytes: Long,
    val updatedAt: String, val retainedAt: String,
) {
    init {
        require(revision > 0L && sha256.matches(Regex("[a-f0-9]{64}")))
        require(bytes in 1L..8_000_000L)
        require(updatedAt.isNotBlank() && retainedAt.isNotBlank())
    }
}

/** Read-only history comparison; no UI, restore writer, or enabled release path.
 * Owner authorization and exact review are still necessary for any future recovery. */
internal class PersonalPriorHistoryReader(context: Context) {
    private val app = context.applicationContext
    private val account = CloudSyncManager(app)
    private val api = CloudApiClient()
    private val cursor = PersonalCloudCursor(app)
    private val source = PersonalCloudV2SnapshotSource(app)

    private fun requireEligible(identity: CloudWorkIdentity) {
        check(PersonalPriorHistoryReleaseGate.CERTIFIED && PersonalCloudV2ReleaseGate.CERTIFIED)
        account.requireWorkIdentity(identity)
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        check(cursor.ownerUserId().let { it == null || it == identity.userId })
    }

    internal data class Selection(val identity: CloudWorkIdentity, val item: PersonalPriorRevision)
    internal data class Comparison(val selection: Selection, val localSha256: String,
        val details: PersonalCloudConflictDetails.Review)

    suspend fun list(identity: CloudWorkIdentity, beforeRevision: Long? = null, limit: Int = 16):
        List<Selection> = account.withWorkSession(identity) { session ->
        requireEligible(identity)
        val items = api.listPersonalPriorHeads(session, beforeRevision, limit)
        requireEligible(identity)
        items.map { Selection(identity,it) }
    }

    suspend fun compare(selected: Selection): Comparison = account.withWorkSession(selected.identity) { session ->
        val identity = selected.identity
        requireEligible(identity)
        val local = source.capture()
        val prior = requireNotNull(api.fetchPersonalPriorHead(session,selected.item)) {
            "Selected retained copy no longer available"
        }
        requireEligible(identity)
        val details = PersonalCloudConflictDetails.compare(local.payload,prior)
        check(source.capture() == local) { "Phone copy changed during history review" }
        requireEligible(identity)
        Comparison(selected,local.sha256,details)
    }
}

internal object PersonalPriorHistoryReleaseGate { const val CERTIFIED = false }
