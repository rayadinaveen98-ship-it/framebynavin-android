package com.framebynavin.app.cloud

import android.content.Context
import com.framebynavin.app.BuildConfig
import com.framebynavin.app.data.CreatorBackupManager
import com.framebynavin.app.data.CreatorDataGate
import kotlinx.coroutines.CancellationException
import org.json.JSONObject
import java.security.MessageDigest
import java.util.UUID

sealed interface CreatorCloudSyncResult {
    data class Synced(val revision: Long, val message: String) : CreatorCloudSyncResult
    data class Restored(val revision: Long, val projectCount: Int, val ideaCount: Int) : CreatorCloudSyncResult
    data class Conflict(
        val localProjectCount: Int,
        val localIdeaCount: Int,
        val cloudProjectCount: Int,
        val cloudIdeaCount: Int,
        val cloudRevision: Long,
        val review: CloudConflictReview? = null,
    ) : CreatorCloudSyncResult
    data class PersonalConflict(
        val localCount: Int, val cloudCount: Int, val cloudRevision: Long,
        val review: CloudConflictReview? = null,
    ) : CreatorCloudSyncResult
    data class Skipped(val message: String) : CreatorCloudSyncResult
    data class Failure(val message: String, val retryable: Boolean) : CreatorCloudSyncResult
}

data class CreatorCloudSyncStatus(
    val signedIn: Boolean,
    val email: String,
    val revision: Long,
    val lastSuccessMillis: Long,
    val needsResolution: Boolean,
    val lastError: String?,
)

internal object CreatorCloudFailurePolicy {
    fun shouldRecord(
        expectedUserId: String?,
        currentUserId: String?,
        error: Throwable,
    ): Boolean =
        !expectedUserId.isNullOrBlank() &&
            expectedUserId == currentUserId &&
            error !is CloudAccountChanged
}

/**
 * Local-first creator backup/sync. Supabase stores versioned private snapshots; local files remain
 * the immediate working copy. Automatic sync never resolves a two-device/account divergence by
 * overwriting either side. Explicit keep/restore actions are required for conflicts.
 */
class CreatorCloudSyncManager(context: Context) {
    private val app = context.applicationContext
    private val account = CloudSyncManager(app)
    private val api = CloudApiClient()
    private val backup = CreatorBackupManager(app)
    private val state = CreatorCloudSyncStateStore(app)
    private val voiceMedia = CreatorCloudVoiceMediaManager(app)
    private val personal = PersonalCloudSyncManager(app)

    fun status(): CreatorCloudSyncStatus {
        val session = account.localState().session
        if (session == null) return CreatorCloudSyncStatus(false, "", 0L, 0L, false, null)
        val saved = state.load(session.userId)
        return CreatorCloudSyncStatus(
            signedIn = true,
            email = session.email,
            revision = saved.revision,
            lastSuccessMillis = saved.lastSuccessMillis,
            needsResolution = saved.needsResolution,
            lastError = saved.lastError,
        )
    }

    suspend fun syncNow(): CreatorCloudSyncResult {
        val expected = account.workIdentity()
            ?: return CreatorCloudSyncResult.Skipped("Sign in with Google to enable automatic creator backup.")
        return syncForIdentity(expected)
    }

    internal suspend fun syncForIdentity(expected: CloudWorkIdentity): CreatorCloudSyncResult {
        if (com.framebynavin.app.data.V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
            return CreatorCloudSyncResult.Skipped("Cloud sync paused: combined recovery evidence requires review.")
        }
        return try {
            val creator = account.withWorkSession(expected) { session ->
                syncAuthenticated(session, expected)
            }
            withPersonal(creator, expected.userId, expected)
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            failure(e, expected.userId)
        }
    }

    /** Both choices require the exact review actually displayed to the owner. */
    suspend fun keepThisPhone(review: CloudConflictReview? = null): CreatorCloudSyncResult =
        resolveReviewed(review, useCloud = false)

    suspend fun restoreCloud(review: CloudConflictReview? = null): CreatorCloudSyncResult =
        resolveReviewed(review, useCloud = true)

    private suspend fun resolveReviewed(
        review: CloudConflictReview?,
        useCloud: Boolean,
    ): CreatorCloudSyncResult {
        val selected = review ?: return CreatorCloudSyncResult.Failure(
            "Sync again to review both Creator copies.", false)
        val identity = selected.identity()
        return try {
            account.withWorkSession(identity) { session ->
                requireCreatorWrite(identity)
                val local = prepare(session, protectVoice = false)
                val remote = api.fetchCreatorSyncHead(session)
                remote?.let(::verifyRemote)
                if (CreatorExactCasReleaseGate.CERTIFIED) {
                    val saved = state.load(identity.userId)
                    CreatorExactContinuityPolicy.requireKnownHead(saved.revision,
                        saved.lastContentSha256, remote?.revision, remote?.contentSha256)
                }
                selected.requireCurrent(identity, local.contentSha256,
                    remote?.revision ?: 0L, remote?.contentSha256,
                    state.workspaceOwnerUserId(), "creator")
                if (useCloud) restoreSnapshot(session, identity, local.contentSha256,
                    requireNotNull(remote) { "No Creator cloud copy to restore." })
                else pushReviewedLocal(session, identity, local, remote)
            }.let { withPersonal(it, identity.userId, identity) }
        } catch (e: Throwable) {
            if (e is CancellationException) throw e
            failure(e, identity.userId)
        }
    }

    private fun requireCreatorWrite(identity: CloudWorkIdentity) {
        account.requireWorkIdentity(identity)
        check(!com.framebynavin.app.data.V382RecoveryEvidenceGuard.blocksNewOperations(app)) {
            "Resolve recovery before syncing Creator records."
        }
        check(state.workspaceOwnerUserId().let { it == null || it == identity.userId }) {
            "Different Creator workspace owner. Sign in to the original account first."
        }
    }

    private fun verifyRemote(cloud: CloudCreatorSnapshot) {
        require(sha256(cloud.payload) == cloud.payloadSha256) { "Cloud backup integrity check failed" }
        require(contentSha256(cloud.payload) == cloud.contentSha256) { "Cloud backup content check failed" }
        backup.validateCloud(cloud.payload)
    }

    /** Resolve only a Personal conflict; never overwrite Creator work as a side effect. */
    suspend fun resolvePersonalConflict(
        useCloud: Boolean, review: CloudConflictReview? = null,
    ): CreatorCloudSyncResult =
        withPersonalResult(if (useCloud) personal.useCloudCopy(review) else personal.keepThisPhone(review),
            "Creator work was not changed.")

    private suspend fun withPersonal(
        creator: CreatorCloudSyncResult,
        expectedUserId: String?,
        expectedIdentity: CloudWorkIdentity? = null,
    ): CreatorCloudSyncResult {
        if (creator is CreatorCloudSyncResult.Conflict ||
            creator is CreatorCloudSyncResult.Failure ||
            creator is CreatorCloudSyncResult.Skipped ||
            creator is CreatorCloudSyncResult.PersonalConflict) return creator
        val note = when (creator) {
            is CreatorCloudSyncResult.Synced -> creator.message
            is CreatorCloudSyncResult.Restored ->
                "Creator restored: ${creator.projectCount} projects and ${creator.ideaCount} ideas."
            else -> "Creator sync completed."
        }
        if (expectedUserId == null || account.localState().session?.userId != expectedUserId) {
            return CreatorCloudSyncResult.Failure("$note Account changed; Personal sync skipped.", false)
        }
        if (expectedIdentity != null && account.workIdentity() != expectedIdentity) {
            return CreatorCloudSyncResult.Failure("$note Login changed; Personal sync skipped.", false)
        }
        return withPersonalResult(personal.syncNow(expectedUserId, expectedIdentity), note)
    }

    private fun withPersonalResult(personalResult: PersonalCloudResult, prefix: String): CreatorCloudSyncResult =
        when (personalResult) {
            is PersonalCloudResult.Synced -> CreatorCloudSyncResult.Synced(
                status().revision, "$prefix ${personalResult.message}")
            is PersonalCloudResult.Restored -> CreatorCloudSyncResult.Synced(
                status().revision,
                "$prefix ${personalResult.count} Personal Reminders restored." +
                    if (personalResult.needsAttention) " Check alarm permissions and next alert." else "")
            is PersonalCloudResult.Conflict -> CreatorCloudSyncResult.PersonalConflict(
                personalResult.localCount, personalResult.cloudCount, personalResult.revision, personalResult.review)
            is PersonalCloudResult.Failure -> CreatorCloudSyncResult.Failure(
                "$prefix ${personalResult.message}", personalResult.retryable)
        }

    private suspend fun syncAuthenticated(session: CloudSession, identity: CloudWorkIdentity): CreatorCloudSyncResult {
        // Check workspace ownership BEFORE preparing voice media (which can upload).
        val owner = state.workspaceOwnerUserId()
        if (!owner.isNullOrBlank() && owner != session.userId) {
            val local = prepare(session, protectVoice = false)
            return conflict(identity, local, api.fetchCreatorSyncHead(session))
        }
        val prepared = prepare(session, protectVoice = false)
        val cloud = api.fetchCreatorSyncHead(session)
        cloud?.let(::verifyRemote)
        val saved = state.load(session.userId)

        val action = if (CreatorExactCasReleaseGate.CERTIFIED) {
            CreatorExactContinuityPolicy.decide(prepared.contentSha256, cloud?.contentSha256,
                cloud?.revision, saved.lastContentSha256, saved.revision)
        } else CreatorCloudReconciliationPolicy.decide(
            localContentSha256 = prepared.contentSha256,
            cloudContentSha256 = cloud?.contentSha256,
            lastSyncedContentSha256 = saved.lastContentSha256,
            localIsFresh = isFreshLocal(prepared.preview),
        )
        return when (action) {
            CreatorCloudReconciliationAction.UPLOAD_LOCAL ->
                pushReviewedLocal(session, identity, prepared, cloud)
            CreatorCloudReconciliationAction.RESTORE_CLOUD ->
                restoreSnapshot(session, identity, prepared.contentSha256, requireNotNull(cloud))
            CreatorCloudReconciliationAction.NO_CHANGE -> {
                val current = requireNotNull(cloud)
                requireCreatorWrite(identity)
                check(prepare(session, protectVoice = false).contentSha256 == prepared.contentSha256) {
                    "Creator phone copy changed; sync again."
                }
                val media = voiceMedia.restoreMissing(session) { requireCreatorWrite(identity) }
                check(media.failed == 0) { "Creator voice recovery incomplete; retry sync." }
                requireCreatorWrite(identity)
                state.bindWorkspace(session.userId)
                state.recordSuccess(session.userId, current.contentSha256, current.revision)
                CreatorCloudSyncResult.Synced(current.revision, "Creator backup is up to date.")
            }
            CreatorCloudReconciliationAction.REQUIRE_CHOICE ->
                conflict(identity, prepared, cloud)
        }
    }

    private suspend fun pushReviewedLocal(
        session: CloudSession,
        identity: CloudWorkIdentity,
        reviewed: PreparedCreatorSnapshot,
        cloud: CloudCreatorSnapshot?,
    ): CreatorCloudSyncResult {
        val prepared = CreatorDataGate.transaction {
            requireCreatorWrite(identity)
            check(prepare(session, protectVoice = false).contentSha256 == reviewed.contentSha256) {
                "Creator phone copy changed; sync again."
            }
            voiceMedia.protectLocal(session) { requireCreatorWrite(identity) }
            requireCreatorWrite(identity)
            prepare(session, protectVoice = false)
        }
        requireCreatorWrite(identity)
        val current = api.fetchCreatorSyncHead(session)
        current?.let(::verifyRemote)
        if (current?.revision != cloud?.revision ||
            current?.contentSha256 != cloud?.contentSha256) {
            return conflict(identity, prepared, current)
        }
        return pushPrepared(session, identity, prepared, cloud?.contentSha256, true, cloud?.revision)
    }

    private suspend fun pushPrepared(
        session: CloudSession,
        identity: CloudWorkIdentity,
        prepared: PreparedCreatorSnapshot,
        expectedContentSha256: String?,
        bindWorkspace: Boolean,
        expectedRevision: Long? = null,
    ): CreatorCloudSyncResult {
        requireCreatorWrite(identity)
        val pushed = api.pushCreatorSyncSnapshot(
            session = session,
            expectedContentSha256 = expectedContentSha256,
            contentSha256 = prepared.contentSha256,
            payloadSha256 = prepared.payloadSha256,
            schemaVersion = prepared.preview.schemaVersion,
            payload = prepared.payload,
            capturedAtMillis = prepared.preview.createdAtMillis,
            appVersion = BuildConfig.VERSION_NAME,
            projectCount = prepared.preview.projectCount,
            ideaCount = prepared.preview.ideaCount,
            deviceId = state.deviceId(),
            expectedRevision = expectedRevision,
            exactCas = CreatorExactCasReleaseGate.CERTIFIED,
        )
        return when (pushed.status) {
            "accepted", "unchanged" -> {
                requireCreatorWrite(identity)
                if (CreatorExactCasReleaseGate.CERTIFIED) {
                    val confirmed = requireNotNull(api.fetchCreatorSyncHead(session))
                    verifyRemote(confirmed)
                    val revision = if (pushed.status == "accepted")
                        Math.addExact(expectedRevision ?: 0L, 1L) else requireNotNull(expectedRevision)
                    check(confirmed.revision == revision && pushed.revision == revision &&
                        confirmed.contentSha256 == prepared.contentSha256 &&
                        (pushed.status == "unchanged" || confirmed.payloadSha256 == prepared.payloadSha256))
                    requireCreatorWrite(identity)
                }
                if (bindWorkspace) state.bindWorkspace(session.userId)
                state.recordSuccess(session.userId, pushed.contentSha256.ifBlank { prepared.contentSha256 }, pushed.revision)
                CreatorCloudSyncResult.Synced(pushed.revision, if (pushed.status == "accepted") "Creator records synced. Original Best Frames stay on this phone; export a separate Creator backup for photos." else "Creator records are up to date. Original Best Frames are not included in new cloud copies.")
            }
            "conflict" -> {
                val cloud = api.fetchCreatorSyncHead(session)
                conflict(identity, prepared, cloud)
            }
            else -> throw IllegalStateException("Cloud returned an unknown sync status")
        }
    }

    private suspend fun restoreSnapshot(
        session: CloudSession, identity: CloudWorkIdentity,
        expectedLocalHash: String, cloud: CloudCreatorSnapshot,
    ): CreatorCloudSyncResult {
        verifyRemote(cloud)
        val preview = backup.validateCloud(cloud.payload)
        CreatorDataGate.transaction {
            requireCreatorWrite(identity)
            check(prepare(session, protectVoice = false).contentSha256 == expectedLocalHash) {
                "Creator phone copy changed; sync again before restoring."
            }
            requireCreatorWrite(identity)
            backup.restoreCloud(cloud.payload)
        }
        requireCreatorWrite(identity)
        state.bindWorkspace(session.userId)
        val media = voiceMedia.restoreMissing(session) { requireCreatorWrite(identity) }
        requireCreatorWrite(identity)
        check(media.failed == 0) { "Creator records restored, but voice recovery is incomplete. Sync again." }
        state.recordSuccess(session.userId, cloud.contentSha256, cloud.revision)
        return CreatorCloudSyncResult.Restored(cloud.revision, preview.projectCount, preview.ideaCount)
    }

    private fun conflict(
        identity: CloudWorkIdentity,
        prepared: PreparedCreatorSnapshot,
        cloud: CloudCreatorSnapshot?,
    ): CreatorCloudSyncResult {
        account.requireWorkIdentity(identity)
        cloud?.let(::verifyRemote)
        state.recordConflict(identity.userId, "This phone and cloud both contain different creator work. Choose which workspace to keep.")
        return CreatorCloudSyncResult.Conflict(
            localProjectCount = prepared.preview.projectCount,
            localIdeaCount = prepared.preview.ideaCount,
            cloudProjectCount = cloud?.projectCount ?: 0,
            cloudIdeaCount = cloud?.ideaCount ?: 0,
            cloudRevision = cloud?.revision ?: 0L,
            review = CloudConflictReview(identity.userId, identity.generation,
                prepared.contentSha256, cloud?.revision ?: 0L, cloud?.contentSha256,
                state.workspaceOwnerUserId(), "creator"),
        )
    }

    private suspend fun prepare(session: CloudSession, protectVoice: Boolean = false): PreparedCreatorSnapshot {
        check(!protectVoice) { "Voice upload must follow reviewed reconciliation" }
        val payload = CreatorCloudPayloadSanitizer.sanitize(backup.createCloudBackup(), backup)
        val preview = backup.validateCloud(payload)
        return PreparedCreatorSnapshot(
            payload = payload,
            preview = preview,
            payloadSha256 = sha256(payload),
            contentSha256 = contentSha256(payload),
        )
    }

    private fun contentSha256(payload: String): String {
        val root = JSONObject(payload)
        val keys = root.keys().asSequence()
            .filterNot { it == "createdAtMillis" || it == "payloadSha256" }
            .sorted()
            .toList()
        val canonical = buildString {
            keys.forEach { key ->
                val value = root.get(key).toString()
                append(key.length).append(':').append(key)
                append(value.length).append(':').append(value)
            }
        }
        return sha256(canonical)
    }

    private fun sha256(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    private fun isFreshLocal(preview: CreatorBackupManager.BackupPreview): Boolean =
        preview.projectCount == 0 && preview.ideaCount == 0

    private fun failure(error: Throwable, expectedUserId: String?): CreatorCloudSyncResult.Failure {
        val retryable = when (error) {
            is CloudHttpException -> error.statusCode == 408 || error.statusCode == 429 || error.statusCode >= 500
            is IllegalArgumentException, is IllegalStateException -> false
            else -> true
        }
        val message = when (error) {
            is CloudHttpException -> when (error.statusCode) {
                401 -> "Google account session expired. Sign in again."
                403 -> "Creator cloud access was denied for this account."
                else -> error.message.ifBlank { "Creator cloud is temporarily unavailable." }
            }
            else -> error.message ?: "Creator cloud is temporarily unavailable."
        }
        val currentUserId = account.localState().session?.userId
        if (CreatorCloudFailurePolicy.shouldRecord(expectedUserId, currentUserId, error)) {
            state.recordError(requireNotNull(expectedUserId), message)
        }
        return CreatorCloudSyncResult.Failure(message, retryable)
    }

    private data class PreparedCreatorSnapshot(
        val payload: String,
        val preview: CreatorBackupManager.BackupPreview,
        val payloadSha256: String,
        val contentSha256: String,
    )
}

private class CreatorCloudSyncStateStore(context: Context) {
    data class AccountState(
        val lastContentSha256: String,
        val revision: Long,
        val lastSuccessMillis: Long,
        val needsResolution: Boolean,
        val lastError: String?,
    )

    private val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(userId: String): AccountState = AccountState(
        lastContentSha256 = prefs.getString(key(userId, "sha"), "").orEmpty(),
        revision = prefs.getLong(key(userId, "revision"), 0L),
        lastSuccessMillis = prefs.getLong(key(userId, "success"), 0L),
        needsResolution = prefs.getBoolean(key(userId, "conflict"), false),
        lastError = prefs.getString(key(userId, "error"), null),
    )

    fun recordSuccess(userId: String, contentSha256: String, revision: Long) {
        check(prefs.edit()
            .putString(key(userId, "sha"), contentSha256)
            .putLong(key(userId, "revision"), revision)
            .putLong(key(userId, "success"), System.currentTimeMillis())
            .putBoolean(key(userId, "conflict"), false)
            .remove(key(userId, "error"))
            .commit()) { "Could not save creator cloud sync state" }
    }

    fun recordConflict(userId: String, message: String) {
        prefs.edit().putBoolean(key(userId, "conflict"), true).putString(key(userId, "error"), message).apply()
    }

    fun recordError(userId: String, message: String) {
        prefs.edit().putString(key(userId, "error"), message).apply()
    }

    fun workspaceOwnerUserId(): String? = prefs.getString(KEY_WORKSPACE_OWNER, null)

    fun bindWorkspace(userId: String) {
        check(prefs.edit().putString(KEY_WORKSPACE_OWNER, userId).commit()) { "Could not bind creator workspace to account" }
    }

    fun deviceId(): String {
        prefs.getString(KEY_DEVICE_ID, null)?.takeIf { it.isNotBlank() }?.let { return it }
        val created = UUID.randomUUID().toString()
        check(prefs.edit().putString(KEY_DEVICE_ID, created).commit()) { "Could not create creator sync device id" }
        return created
    }

    private fun key(userId: String, suffix: String) = "account_${userId}_$suffix"

    companion object {
        private const val PREFS = "creator_cloud_sync_v123"
        private const val KEY_DEVICE_ID = "device_id"
        private const val KEY_WORKSPACE_OWNER = "workspace_owner_user_id"
    }
}

/** Closed until exact server CAS and compatible rollout are certified. */
internal object CreatorExactCasReleaseGate { const val CERTIFIED = false }
