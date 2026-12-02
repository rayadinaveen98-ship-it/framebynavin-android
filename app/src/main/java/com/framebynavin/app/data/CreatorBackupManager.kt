package com.framebynavin.app.data

import android.content.Context
import com.framebynavin.app.reminders.AlarmLedger
import com.framebynavin.app.reminders.AlarmRingingService
import com.framebynavin.app.reminders.ReminderNotifications
import com.framebynavin.app.reminders.ReminderOccurrenceStore
import com.framebynavin.app.reminders.ReminderSurfaceRegistry
import com.framebynavin.app.reminders.ReminderScheduler
import com.framebynavin.app.reminders.SmartEscalationConfigStore
import com.framebynavin.app.reminders.SmartEscalationScheduler
import com.framebynavin.app.reminders.SmartSessionStore
import com.framebynavin.app.reminders.VoiceReminderService
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import android.util.AtomicFile
import java.security.MessageDigest
import java.util.UUID

internal object CreatorRecoveryRetentionPolicy {
    const val MAX_RECOVERY_COPIES = 5

    fun filesToDelete(
        copies: List<File>,
        maxCopies: Int = MAX_RECOVERY_COPIES,
    ): List<File> {
        require(maxCopies >= 1) { "At least one recovery copy must be retained" }
        return copies
            .sortedByDescending { it.lastModified() }
            .drop(maxCopies)
    }
}

/** Versioned, offline-only backup/restore for the local Creator OS. */
class CreatorBackupManager(private val context: Context) {
    data class BackupPreview(
        val schemaVersion: Int,
        val createdAtMillis: Long,
        val projectCount: Int,
        val ideaCount: Int,
        val weeklySlotCount: Int,
        val activeReminderCount: Int,
        val settingsIncluded: Boolean,
        /** Actual image bytes embedded in the core backup (Best Frames). */
        val personalFrameCount: Int = 0,
        val personalFramesIncluded: Boolean = false,
        /** Workspace asset locations are references only; media bytes are not packaged. */
        val externalProjectAssetCount: Int = 0,
        /** Saved Creator custom ringtone URI strings are NOT backed-up sound bytes or grants. */
        val deviceOnlyAlarmSoundReferenceCount: Int = 0,
    )

    private data class Snapshot(
        val tasksJson: String,
        val ideasJson: String,
        val weeklyJson: String,
        val settingsJson: String,
        val smartConfigJson: String? = null,
        val postPublishJson: String? = null,
        val rewardsJson: String? = null,
        val heroJson: String? = null,
        val youtubeLinksJson: String? = null,
        val youtubeMilestonesJson: String? = null,
        val youtubePublishCheckpointsJson: String? = null,
        val projectPulseHistoryJson: String? = null,
        val workflowTimelineJson: String? = null,
        val automationPrefsJson: String? = null,
        val focusSessionsJson: String? = null,
    )

    private val appContext = context.applicationContext
    private val taskStore = TaskStore(appContext)
    private val ideaStore = IdeaVaultStore(appContext)
    private val weeklyStore = WeeklyScheduleStore(appContext)
    private val settingsStore by lazy { CreatorOsSettingsStore(appContext) }
    private val smartConfigStore = SmartEscalationConfigStore(appContext)
    private val postPublishStore = CreatorPostPublishStore(appContext)
    private val rewardStore = CreatorRewardStore(appContext)
    private val automationPreferencesStore = CreatorAutomationPreferencesStore(appContext)
    private val projectPulseHistoryStore = ProjectPulseHistoryStore(appContext)
    private val workflowTimelineStore = CreatorWorkflowTimelineStore(appContext)
    private val focusStore = CreatorFocusSessionStore(appContext)
    private val regularScheduler = ReminderScheduler(appContext)
    private val smartScheduler = SmartEscalationScheduler(appContext)
    private val smartSessions = SmartSessionStore(appContext)

    suspend fun createBackup(): String = CreatorDataGate.transaction {
        check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
            "Finish pending reviewed project deletion cleanup before backup or restore"
        }
        recoverPendingRestoreUnlocked()
        IdeaProjectConversion(appContext).recoverPendingUnlocked()
        encode(snapshot(), System.currentTimeMillis())
    }

    /**
     * Current-schema Supabase snapshot excluding original Best Frame media.
     * This keeps automatic cloud sync bounded regardless of photo sizes while
     * preserving all Creator records and the existing schema/checksum rules.
     *
     * Original images are NOT copied to Supabase. A clearly labeled portable
     * Creator ZIP export is required for full original-photo backup.
     */
    suspend fun createCloudBackup(): String = CreatorDataGate.transaction {
        check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
            "Finish pending reviewed project deletion cleanup before backup or restore"
        }
        recoverPendingRestoreUnlocked()
        IdeaProjectConversion(appContext).recoverPendingUnlocked()
        encode(
            snapshot(includeHero = false).copy(heroJson = CLOUD_FRAMES_OMITTED),
            System.currentTimeMillis(),
        )
    }

    /**
     * Unified recovery BASELINE forensic export, not a normal backup.
     *
     * Ordinary createCloudBackup() intentionally repairs pending Creator
     * restores and idea conversions before exporting. Those repair routines
     * can WRITE owner data. A no-write unified recovery reservation must
     * reject pending independent journals instead and capture the current
     * schema without implicit timeline seeding or legacy project replay.
     *
     * This is called under CreatorDataGate.transaction (possibly nested in
     * the combined Personal-then-Creator read lock). It intentionally has no
     * cloud upload, alarm mutation, recovery or migration side effects.
     */
    internal suspend fun createCloudBackupForUnifiedReadOnlyBaseline(): String =
        CreatorDataGate.transaction {
            createCloudBackupForUnifiedReadOnlyBaselineInsideOwnerGate()
        }

    /**
     * Only for the narrowly scoped V353 combined crash-forensics reader,
     * which ALREADY holds CreatorDataGate's mutex WITHOUT a writable
     * transaction context. No recovery, migration, timeline seeding,
     * reminder scheduling or data import is performed here.
     */
    internal suspend fun createCloudBackupForUnifiedReadOnlyBaselineInsideOwnerGate(): String {
        check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
            "Finish pending reviewed project deletion cleanup before backup or restore"
        }
        check(!File(appContext.filesDir,
            "creator_restore_recovery_v181/pending.json").exists()) {
            "Creator's separate restore must be resolved before a unified baseline"
        }
        check(!IdeaProjectConversion(appContext).hasPendingRecovery()) {
            "A pending idea-to-project conversion is not a stable unified baseline"
        }
        return encode(
            snapshot(includeHero = false, readOnlyUnifiedFingerprint = true)
                .copy(heroJson = CLOUD_FRAMES_OMITTED),
            System.currentTimeMillis(),
        )
    }

    /**
     * Portable ZIP export must never build a giant canonical root JSON only
     * to parse it again. Build the compact envelope from the same locked
     * creator-data snapshot, preserving schema and integrity semantics.
     */
    internal suspend fun createPortableBackup(): PortablePackedFrames = CreatorDataGate.transaction {
        check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
            "Finish pending reviewed project deletion cleanup before backup or restore"
        }
        recoverPendingRestoreUnlocked()
        IdeaProjectConversion(appContext).recoverPendingUnlocked()
        // Do not allocate the complete Base64 Best Frames array first.
        // Hash the legacy-canonical JSON representation from files in bounded
        // chunks, and serialize only the compact ZIP metadata in memory.
        val originalSnapshot = snapshot(includeHero = false)
        val prepared = PortableBestFrameMedia.prepareFromFiles(
            appContext.filesDir,
            CreatorHeroArchive.orderedSourceNames(appContext),
        )
        val compact = encode(
            originalSnapshot.copy(heroJson = prepared.personalFramesSection),
            System.currentTimeMillis(),
        )
        PortablePackedFrames(compact, prepared.frames)
    }

    /** Check the original compact ZIP JSON BEFORE reconstruction or re-signing.
     * Otherwise altered tasks/ideas could be silently legitimized by frame hydration.
     * This intentionally checks the envelope, not the Base64 image array, which is
     * temporarily replaced by a manifest marker in the new portable representation.
     */
    internal fun verifyPortableJsonEnvelope(raw: String) {
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "This is not a Backlot backup." }
        val schema = root.optInt("schemaVersion", -1)
        require(schema in 1..SCHEMA_VERSION) { "Unsupported portable backup version." }
        if (schema >= 5) validateManifest(root, schema)
        if (schema >= 3) {
            require(root.has("payloadSha256") &&
                fingerprintSha256(root, schema) == root.optString("payloadSha256")) {
                "Portable backup JSON integrity check failed"
            }
        }
    }

    /**
     * Used ONLY by the portable ZIP frame codec. The installed/core backup
     * schema is not migrated; the ZIP carries a marker while its image media
     * is external, and is expanded and fully validated before any restore.
     */
    internal fun rewritePortablePersonalFrames(raw: String, value: String): String {
        val root = JSONObject(raw)
        val sourceSchema = root.optInt("schemaVersion", -1)
        require(sourceSchema in 9..SCHEMA_VERSION) {
            "Best Frames portable format requires v9 or newer backup schema"
        }
        require(root.has("personalFrames")) { "Missing Best Frames backup section" }
        root.put("personalFrames", value)
        root.put("payloadSha256", fingerprintSha256(root, sourceSchema))
        return root.toString()
    }

    fun validate(raw: String): BackupPreview = validateSnapshot(raw, null)

    /** Accept the exact cloud-only omitted-media marker; portable backups do not. */
    fun validateCloud(raw: String): BackupPreview =
        validateSnapshot(raw, null, allowCloudFrameOmission = true)

    /**
     * Recalculate a cloud-sanitized copy using the SAME current-schema
     * fingerprint as export/restore. This prevents a second checksum field
     * list from silently drifting when backup sections are added.
     *
     * Called only after validate(original) by CreatorCloudPayloadSanitizer;
     * callers must validate the sealed output again before upload.
     */
    internal fun resealCloudSanitizedPayload(raw: String): String {
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT &&
            root.optInt("schemaVersion", -1) == SCHEMA_VERSION) {
            "Cloud backup format is not current"
        }
        validateManifest(root, SCHEMA_VERSION)
        return root.put("payloadSha256", fingerprintSha256(root, SCHEMA_VERSION)).toString()
    }


    /**
     * Entry only for ZIPs whose original Best Frames are fully staged,
     * individually verified and checksum-reconstructed by the media codec.
     * Never call this for an untrusted or unverified compact frame marker.
     */
    internal fun validatePortableCompact(raw: String, verifiedFrameCount: Int): BackupPreview {
        require(verifiedFrameCount in 1..10) { "Invalid verified Best Frames count" }
        return validateSnapshot(raw, verifiedFrameCount)
    }

    private fun validateSnapshot(
        raw: String,
        verifiedFrameCount: Int?,
        allowCloudFrameOmission: Boolean = false,
    ): BackupPreview {
        val root = JSONObject(raw)
        require(root.optString("format") == FORMAT) { "This is not a Backlot backup." }
        val schema = root.optInt("schemaVersion", -1)
        require(schema in 1..SCHEMA_VERSION) { "Unsupported backup version." }

        val tasksRaw = root.getString("tasks")
        val ideasRaw = root.getString("ideas")
        val weeklyRaw = root.getString("weeklySchedule")
        val settingsRaw = root.getString("settings")
        // An absent legacy section means preserve the current local value, not delete it.
        val smartRaw = optionalSection(root, "smartEscalationConfig")
        val postPublishRaw = optionalSection(root, "postPublish")
        val rewardsRaw = optionalSection(root, "rewards")
        if (schema >= 5) validateManifest(root, schema)
        if (schema >= 3) {
            require(root.has("payloadSha256")) { "Backup integrity information is missing" }
            require(fingerprintSha256(root, schema) == root.getString("payloadSha256")) { "Backup integrity check failed" }
        }
        val personalFramesRaw = optionalSection(root, "personalFrames")
        val cloudMediaOmitted = personalFramesRaw == CLOUD_FRAMES_OMITTED
        // Schema v9 introduced the explicit omitted-original-frames cloud marker.
        // A v10 app must still read legitimate v9 cloud backups (subject to the
        // separate Focus-data omission guard before any destructive restore).
        require(!cloudMediaOmitted || (allowCloudFrameOmission && schema in 9..SCHEMA_VERSION)) {
            "Original Best Frames were omitted from an unsupported cloud-only snapshot"
        }
        val personalFrameCount = if (cloudMediaOmitted) 0 else
            verifiedFrameCount ?: (personalFramesRaw?.let(CreatorHeroArchive::validate) ?: 0)
        if (verifiedFrameCount != null) require(personalFramesRaw != null) {
            "Missing portable Best Frames section"
        }
        if (schema >= 4) {
            require(root.has("youtubeProjectLinks") && root.has("youtubeMilestones")) {
                "Backup is missing YouTube project metadata"
            }
        }
        optionalSection(root, "youtubeProjectLinks")?.let { JSONObject(it) }
        optionalSection(root, "youtubeMilestones")?.let { JSONObject(it) }
        if (schema >= 6) {
            require(root.has("youtubePublishCheckpoints")) { "Backup is missing YouTube publish checkpoints" }
        }
        optionalSection(root, "youtubePublishCheckpoints")?.let { JSONArray(it) }
        if (schema >= 7) {
            require(root.has("projectPulseHistory")) { "Backup is missing Project Pulse workflow history" }
        }
        optionalSection(root, "projectPulseHistory")?.let(projectPulseHistoryStore::validateJson)
        if (schema >= 8) {
            require(root.has("workflowStageTimeline")) { "Backup is missing workflow stage timeline" }
        }
        optionalSection(root, "workflowStageTimeline")?.let(workflowTimelineStore::validateJson)
        if (schema >= 10) {
            require(root.has("creatorFocusSessions")) { "Backup is missing creator Focus history" }
            focusStore.validateJson(root.getString("creatorFocusSessions"))
        }
        if (schema >= 9) {
            require(root.has("automationPreferences")) { "Backup is missing creator automation preferences" }
            automationPreferencesStore.validateJson(root.getString("automationPreferences"))
        }

        val projectCount = taskStore.validateJson(tasksRaw)
        val ideaCount = ideaStore.validateJson(ideasRaw)
        val weeklyCount = weeklyStore.validateJson(weeklyRaw)
        settingsStore.validateJson(settingsRaw)
        smartRaw?.let { JSONObject(it) }
        postPublishRaw?.let(postPublishStore::validateJson)
        rewardsRaw?.let(rewardStore::validateJson)

        val taskArray = JSONArray(tasksRaw)
        var activeReminders = 0
        var externalProjectAssets = 0
        var deviceOnlyAlarmSoundRefs = 0
        for (i in 0 until taskArray.length()) {
            val item = taskArray.getJSONObject(i)
            // A selected Android alarm URI remains a reference only.
            // Neither the custom file bytes nor source-device SAF grants
            // are present in a portable Creator or unified ZIP.
            if (item.optString("alarmSoundUri", "").isNotBlank()) {
                deviceOnlyAlarmSoundRefs++
            }
            // TaskStore exports workspace asset LOCATION strings, not the source files.
            // Count references so backup preview cannot imply that attachments are portable.
            val assets = item.optJSONObject("workspace")?.optJSONArray("assets")
            if (assets != null) {
                for (assetIndex in 0 until assets.length()) {
                    if (assets.optJSONObject(assetIndex)?.optString("location", "").orEmpty().isNotBlank()) {
                        externalProjectAssets++
                    }
                }
            }
            if (item.optBoolean("reminderEnabled", false) &&
                item.optString("reminderMode", ReminderMode.NONE.name) != ReminderMode.NONE.name &&
                item.optString("status", TaskStatus.PLANNED.name) !in setOf(TaskStatus.DONE.name, TaskStatus.SKIPPED.name)
            ) {
                activeReminders++
            }
        }

        return BackupPreview(
            schemaVersion = schema,
            createdAtMillis = root.optLong("createdAtMillis", 0L),
            projectCount = projectCount,
            ideaCount = ideaCount,
            weeklySlotCount = weeklyCount,
            activeReminderCount = activeReminders,
            settingsIncluded = true,
            personalFrameCount = personalFrameCount,
            personalFramesIncluded = personalFramesRaw != null && !cloudMediaOmitted,
            externalProjectAssetCount = externalProjectAssets,
            deviceOnlyAlarmSoundReferenceCount = deviceOnlyAlarmSoundRefs,
        )
    }

    /**
     * An older snapshot did not carry Focus records. Once real Focus data exists,
     * don't let a v1-v9 Creator restore silently create orphaned/omitted work history.
     * The check runs before the first destructive operation in every restore path.
     */
    private fun rejectLegacyFocusOmission(raw: String) {
        val schema = JSONObject(raw).getInt("schemaVersion")
        check(schema >= 10 || !focusStore.hasOwnerData()) {
            "This backup predates Focus sessions. Export/recover current Focus history before restoring an older Creator backup."
        }
    }

    /** Restore is serialized with local writes. A durable pre-restore journal survives process death. */
    suspend fun restore(raw: String): BackupPreview = CreatorDataGate.transaction {
        check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
            "Finish pending reviewed project deletion cleanup before backup or restore"
        }
        val preview = validate(raw)
        recoverPendingRestoreUnlocked()
        IdeaProjectConversion(appContext).recoverPendingUnlocked()
        rejectLegacyFocusOmission(raw)
        val before = encode(snapshot(), System.currentTimeMillis())
        val recovery = retainRecovery(before)
        val marker = JSONObject().put("file", recovery.name).put("sha256", sha256(before))
        atomicWrite(pendingFile(), marker.toString())
        CreatorDataGate.invalidate(appContext)
        try {
            stopAndCancel(taskStore.load())
            smartSessions.clearAll()
            importSnapshot(decodeSnapshot(raw))
            scheduleAfterRestoreIfStandalone()
            clearPending()
            preview
        } catch (error: Throwable) {
            CreatorDataGate.nonCancellable {
                try {
                    stopAndCancel(taskStore.load())
                    smartSessions.clearAll()
                    importSnapshot(decodeSnapshot(before))
                    scheduleAfterRestoreIfStandalone()
                    clearPending()
                } catch (rollbackError: Throwable) {
                    error.addSuppressed(rollbackError)
                    // Do not discard the journal when recovery is incomplete.
                }
            }
            throw error
        }
    }

    /**
     * Cloud-only snapshots exclude original Best Frame files. Preserve the
     * local original-frame order and create a durable pre-restore journal,
     * without serializing the originals to huge Base64 strings.
     *
     * Older cloud snapshots retaining images keep their historical restore
     * route unchanged. The marker is accepted only by validateCloud().
     */
    suspend fun restoreCloud(raw: String): BackupPreview {
        val omitted = runCatching {
            JSONObject(raw).optString("personalFrames") == CLOUD_FRAMES_OMITTED
        }.getOrDefault(false)
        if (!omitted) return restore(raw)
        return CreatorDataGate.transaction {
            val preview = validateCloud(raw)
            check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
                "Finish pending reviewed project deletion cleanup before backup or restore"
            }
            recoverPendingRestoreUnlocked()
            IdeaProjectConversion(appContext).recoverPendingUnlocked()
            rejectLegacyFocusOmission(raw)
            val oldFrames = CreatorHeroArchive.captureOriginalOrder(appContext)
            val before = encode(snapshot(includeHero = false), System.currentTimeMillis())
            val recovery = retainRecovery(before)
            val marker = JSONObject()
                .put("file", recovery.name)
                .put("sha256", sha256(before))
                .put("originalFrames", oldFrames)
                .put("originalFramesSha256", sha256(oldFrames))
            atomicWrite(pendingFile(), marker.toString())
            CreatorDataGate.invalidate(appContext)
            try {
                stopAndCancel(taskStore.load())
                smartSessions.clearAll()
                importSnapshot(decodeSnapshot(raw).copy(heroJson = null))
                scheduleAfterRestoreIfStandalone()
                clearPending()
                preview
            } catch (error: Throwable) {
                CreatorDataGate.nonCancellable {
                    try {
                        stopAndCancel(taskStore.load())
                        smartSessions.clearAll()
                        importSnapshot(decodeSnapshot(before).copy(heroJson = null))
                        CreatorHeroArchive.restoreOriginalOrder(appContext, oldFrames)
                        scheduleAfterRestoreIfStandalone()
                        clearPending()
                    } catch (rollbackError: Throwable) {
                        error.addSuppressed(rollbackError)
                    }
                }
                throw error
            }
        }
    }

    /**
     * Dedicated ZIP restore for the verified v9 Best Frames manifest.
     * The canonical/legacy restore above is preserved as-is. Never hydrate
     * original images into a giant Base64 JSON string for this format.
     */
    internal suspend fun restorePortableCompact(
        raw: String,
        frames: List<PortableBestFrame>,
        // Only supplied by emulator QA. Null in every normal app caller.
        afterImagesCommittedForTest: (() -> Unit)? = null,
    ): BackupPreview = CreatorDataGate.transaction {
        verifyPortableJsonEnvelope(raw)
        require(PortableBestFrameMedia.verifyCompactPreview(raw, frames, true) == frames.size) {
            "Best Frames portable recovery manifest is inconsistent"
        }
        val preview = validatePortableCompact(raw, frames.size)
        check(taskStore.pendingReviewedProjectDeletionIds().isEmpty()) {
            "Finish pending reviewed project deletion cleanup before backup or restore"
        }
        recoverPendingRestoreUnlocked()
        IdeaProjectConversion(appContext).recoverPendingUnlocked()
        rejectLegacyFocusOmission(raw)

        // Old originals are retained by the Hero archive and recorded by
        // filename+hash; the pre-restore creator JSON need not Base64 them.
        val oldFrames = CreatorHeroArchive.captureOriginalOrder(appContext)
        val before = encode(snapshot(includeHero = false), System.currentTimeMillis())
        val recovery = retainRecovery(before)
        val marker = JSONObject().put("file", recovery.name)
            .put("sha256", sha256(before))
            .put("originalFrames", oldFrames)
            .put("originalFramesSha256", sha256(oldFrames))
        atomicWrite(pendingFile(), marker.toString())
        CreatorDataGate.invalidate(appContext)
        try {
            stopAndCancel(taskStore.load())
            smartSessions.clearAll()
            importSnapshot(decodeSnapshot(raw).copy(heroJson = null))
            CreatorHeroArchive.importVerifiedFiles(appContext, frames)
            // Explicit test seam AFTER the new order is visible and BEFORE the
            // durable recovery marker is cleared. Production passes null.
            afterImagesCommittedForTest?.invoke()
            scheduleAfterRestoreIfStandalone()
            clearPending()
            preview
        } catch (error: Throwable) {
            CreatorDataGate.nonCancellable {
                try {
                    stopAndCancel(taskStore.load())
                    smartSessions.clearAll()
                    importSnapshot(decodeSnapshot(before).copy(heroJson = null))
                    CreatorHeroArchive.restoreOriginalOrder(appContext, oldFrames)
                    scheduleAfterRestoreIfStandalone()
                    clearPending()
                } catch (rollbackError: Throwable) {
                    error.addSuppressed(rollbackError)
                    // Pending journal intentionally remains for crash recovery.
                }
            }
            throw error
        }
    }

    /** Called before normal app startup and by maintenance workers. Never silently discard a journal. */
    suspend fun recoverPendingRestore(): Boolean = CreatorDataGate.transaction {
        recoverPendingRestoreUnlocked()
    }

    private suspend fun recoverPendingRestoreUnlocked(): Boolean {
        // An incomplete combined Creator+Personal transaction must be
        // resolved as a whole, not silently recovered as Creator-only.
        // This guard also protects normal Creator ZIP/cloud export and
        // standalone restore entry points, which call this method first.
        if (V344UnifiedRestoreJournal.hasPendingFor(appContext)) {
            // Only the explicitly scoped Creator-stage recovery executor
            // may inspect/resolve its OWN pre-restore Creator journal. The
            // ordinary startup/cloud/standalone path remains frozen.
            check(CreatorDataGate.isJournalBoundCreatorWrite(appContext)) {
                "Cross-domain recovery is pending; standalone Creator-only " +
                    "replay cannot overwrite combined owner evidence"
            }
        }
        val pending = pendingFile()
        if (!pending.isFile) return false
        val marker = JSONObject(AtomicFile(pending).openRead().bufferedReader().use { it.readText() })
        val name = marker.getString("file")
        require(name.matches(Regex("pre-restore-[a-zA-Z0-9_-]+\\.fbnbackup"))) { "Invalid recovery filename" }
        val recovery = File(recoveryDir(), name)
        val raw = AtomicFile(recovery).openRead().bufferedReader().use { it.readText() }
        require(sha256(raw) == marker.getString("sha256")) { "Recovery integrity check failed" }
        validate(raw)
        val oldFrames = if (marker.has("originalFrames")) {
            val checkpoint = marker.getString("originalFrames")
            require(marker.optString("originalFramesSha256") == sha256(checkpoint)) {
                "Portable restore recovery frame checkpoint integrity check failed"
            }
            // This is a small, checksum-bound list of app-owned original files.
            // Reverify BEFORE changing tasks/reminders. Never trust an external path.
            CreatorHeroArchive.restoreOriginalOrder(appContext, checkpoint)
            checkpoint
        } else null
        CreatorDataGate.invalidate(appContext)
        stopAndCancel(taskStore.load())
        smartSessions.clearAll()
        val snapshot = decodeSnapshot(raw)
        importSnapshot(if (oldFrames == null) snapshot else snapshot.copy(heroJson = null))
        if (oldFrames != null) CreatorHeroArchive.restoreOriginalOrder(appContext, oldFrames)
        scheduleAfterRestoreIfStandalone()
        clearPending()
        return true
    }

    /**
     * Combined Creator replacement is only HALF of the owner transaction.
     * Do not reschedule project alarms before the Personal stage, original
     * media/receipt checks and final H4 journal release are complete.
     *
     * Standalone Creator restore retains its unchanged scheduling behavior.
     * Creator + Personal alarm reconciliation belongs to the final verified
     * cross-domain release coordinator, not to either partial writer.
     */
    private suspend fun scheduleAfterRestoreIfStandalone() {
        if (!CreatorDataGate.isJournalBoundCreatorWrite(appContext)) {
            scheduleFuture(taskStore.load())
        }
    }

    private fun recoveryDir(): File = File(appContext.filesDir, "creator_restore_recovery_v181").apply { mkdirs() }
    private fun pendingFile() = File(recoveryDir(), "pending.json")
    private fun retainRecovery(raw: String): File {
        val file = File(recoveryDir(), "pre-restore-${UUID.randomUUID()}.fbnbackup")
        atomicWrite(file, raw)
        // A completed recovery copy is useful, but an unbounded history retains deleted creator
        // data forever and can consume substantial storage. No pending journal exists on entry to
        // this method (restore recovers it first), so keeping the newest five is safe.
        CreatorRecoveryRetentionPolicy.filesToDelete(recoveryCopies()).forEach { stale ->
            runCatching { stale.delete() }
        }
        return file
    }
    private fun clearPending() { AtomicFile(pendingFile()).delete() }
    private fun atomicWrite(file: File, raw: String) {
        val atomic = AtomicFile(file)
        var output: java.io.FileOutputStream? = null
        try {
            output = atomic.startWrite()
            output.write(raw.toByteArray(Charsets.UTF_8))
            atomic.finishWrite(output)
        } catch (error: Throwable) {
            output?.let(atomic::failWrite)
            throw error
        }
    }

    fun recoveryCopies(): List<File> = recoveryDir().listFiles().orEmpty()
        .filter { it.name.startsWith("pre-restore-") && it.name.endsWith(".fbnbackup") }
        .sortedByDescending { it.lastModified() }

    private suspend fun snapshot(
        includeHero: Boolean = true,
        readOnlyUnifiedFingerprint: Boolean = false,
    ): Snapshot = Snapshot(
        tasksJson = if (readOnlyUnifiedFingerprint)
            taskStore.exportJsonForUnifiedReadOnlyBaseline()
        else taskStore.exportJson(),
        ideasJson = ideaStore.exportJson(),
        weeklyJson = if (readOnlyUnifiedFingerprint)
            weeklyStore.exportJsonForUnifiedReadOnlyBaseline()
        else weeklyStore.exportJson(),
        settingsJson = if (readOnlyUnifiedFingerprint)
            CreatorOsSettingsStore(appContext, initializeLegacyState = false)
                .exportJsonForUnifiedReadOnlyBaseline()
        else settingsStore.exportJson(),
        smartConfigJson = smartConfigStore.exportJson(),
        postPublishJson = postPublishStore.exportJson(),
        rewardsJson = rewardStore.exportJson(),
        heroJson = if (includeHero) CreatorHeroArchive.export(appContext) else "[]",
        youtubeLinksJson = youtubeLinksRaw(),
        youtubeMilestonesJson = youtubeMilestonesRaw(),
        youtubePublishCheckpointsJson = youtubePublishCheckpointsRaw(),
        projectPulseHistoryJson = projectPulseHistoryStore.exportJson(),
        workflowTimelineJson = workflowTimelineStore.exportJson(),
        automationPrefsJson = automationPreferencesStore.exportJson(),
        focusSessionsJson = focusStore.exportPortableJson(),
    )

    private fun encode(snapshot: Snapshot, createdAtMillis: Long): String {
        val root = JSONObject()
            .put("format", FORMAT)
            .put("schemaVersion", SCHEMA_VERSION)
            .put("createdAtMillis", createdAtMillis)
            .put("tasks", snapshot.tasksJson)
            .put("ideas", snapshot.ideasJson)
            .put("weeklySchedule", snapshot.weeklyJson)
            .put("settings", snapshot.settingsJson)
            .put("smartEscalationConfig", requireNotNull(snapshot.smartConfigJson))
            .put("postPublish", requireNotNull(snapshot.postPublishJson))
            .put("rewards", requireNotNull(snapshot.rewardsJson))
            .put("personalFrames", requireNotNull(snapshot.heroJson))
            .put("youtubeProjectLinks", requireNotNull(snapshot.youtubeLinksJson))
            .put("youtubeMilestones", requireNotNull(snapshot.youtubeMilestonesJson))
            .put("youtubePublishCheckpoints", requireNotNull(snapshot.youtubePublishCheckpointsJson))
            .put("projectPulseHistory", requireNotNull(snapshot.projectPulseHistoryJson))
            .put("workflowStageTimeline", requireNotNull(snapshot.workflowTimelineJson))
            .put("automationPreferences", requireNotNull(snapshot.automationPrefsJson))
            .put("creatorFocusSessions", requireNotNull(snapshot.focusSessionsJson))
            .put("manifest", backupManifest())
        return root.put("payloadSha256", fingerprintSha256(root, SCHEMA_VERSION)).toString()
    }

    /**
     * EXACT legacy fingerprint bytes without an O(payload) StringBuilder allocation:
     * <key UTF-16 length>:<key><value UTF-16 length>:<value>, in schema order.
     * Streaming the digest preserves checksums for every existing backup schema.
     */
    private fun fingerprintSha256(root: JSONObject, schema: Int): String {
        val keys = listOf("format", "schemaVersion", "createdAtMillis", "tasks", "ideas", "weeklySchedule",
            "settings", "smartEscalationConfig", "postPublish", "rewards", "personalFrames")
        val allKeys = when {
            schema >= 10 -> keys + listOf("youtubeProjectLinks", "youtubeMilestones", "youtubePublishCheckpoints", "projectPulseHistory", "workflowStageTimeline", "automationPreferences", "creatorFocusSessions")
            schema >= 9 -> keys + listOf("youtubeProjectLinks", "youtubeMilestones", "youtubePublishCheckpoints", "projectPulseHistory", "workflowStageTimeline", "automationPreferences")
            schema >= 8 -> keys + listOf("youtubeProjectLinks", "youtubeMilestones", "youtubePublishCheckpoints", "projectPulseHistory", "workflowStageTimeline")
            schema >= 7 -> keys + listOf("youtubeProjectLinks", "youtubeMilestones", "youtubePublishCheckpoints", "projectPulseHistory")
            schema >= 6 -> keys + listOf("youtubeProjectLinks", "youtubeMilestones", "youtubePublishCheckpoints")
            schema >= 4 -> keys + listOf("youtubeProjectLinks", "youtubeMilestones")
            else -> keys
        }
        val digest = MessageDigest.getInstance("SHA-256")
        (if (schema >= 5) allKeys + "manifest" else allKeys).forEach { key ->
            val value = root.optString(key, "")
            updateDigestUtf8(digest, "${key.length}:$key${value.length}:")
            updateDigestUtf8(digest, value)
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Bound transient UTF-8 encoding buffers; keep surrogate pairs intact. */
    private fun updateDigestUtf8(digest: MessageDigest, value: String) {
        var index = 0
        while (index < value.length) {
            var end = minOf(index + 4096, value.length)
            if (end < value.length && Character.isHighSurrogate(value[end - 1]) &&
                Character.isLowSurrogate(value[end])) {
                end--
            }
            digest.update(value.substring(index, end).toByteArray(Charsets.UTF_8))
            index = end
        }
    }

    private fun optionalSection(root: JSONObject, key: String): String? =
        if (root.has(key) && !root.isNull(key)) root.getString(key) else null

    private fun backupManifest(): JSONObject = JSONObject()
        .put("manifestVersion", 1)
        .put("included", JSONArray(INCLUDED_SECTIONS))
        .put("excluded", JSONArray(EXCLUDED_SECTIONS))
        .put("checksum", "SHA-256")
        .put("authenticated", false)

    private fun validateManifest(root: JSONObject, schema: Int) {
        val includedSections = includedSectionsFor(schema)
        val rootKeys = setOf("format", "schemaVersion", "createdAtMillis", "manifest", "payloadSha256") + includedSections
        require(includedSections.all { root.has(it) && !root.isNull(it) }) {
            "Backup is missing a required creator-data section"
        }
        require(root.keys().asSequence().toSet() == rootKeys) {
            "Backup contains unexpected or missing schema sections"
        }
        val manifest = root.getJSONObject("manifest")
        require(manifest.optInt("manifestVersion") == 1) { "Unsupported backup manifest" }
        val included = manifest.getJSONArray("included")
        require((0 until included.length()).map(included::getString) == includedSections) {
            "Backup inclusion manifest does not match its schema"
        }
        val excluded = manifest.getJSONArray("excluded")
        require((0 until excluded.length()).map(excluded::getString) == EXCLUDED_SECTIONS) {
            "Backup exclusion manifest does not match its schema"
        }
        require(manifest.optString("checksum") == "SHA-256" && !manifest.optBoolean("authenticated", true)) {
            "Unsupported backup integrity declaration"
        }
    }

    private fun sha256(raw: String): String = MessageDigest.getInstance("SHA-256").let { digest ->
        updateDigestUtf8(digest, raw)
        digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun decodeSnapshot(raw: String): Snapshot {
        val root = JSONObject(raw)
        val schema = root.getInt("schemaVersion")
        return Snapshot(
            tasksJson = root.getString("tasks"),
            ideasJson = root.getString("ideas"),
            weeklyJson = root.getString("weeklySchedule"),
            settingsJson = root.getString("settings"),
            smartConfigJson = optionalSection(root, "smartEscalationConfig"),
            postPublishJson = optionalSection(root, "postPublish"),
            rewardsJson = optionalSection(root, "rewards"),
            heroJson = optionalSection(root, "personalFrames"),
            youtubeLinksJson = optionalSection(root, "youtubeProjectLinks"),
            youtubeMilestonesJson = optionalSection(root, "youtubeMilestones"),
            youtubePublishCheckpointsJson = optionalSection(root, "youtubePublishCheckpoints"),
            projectPulseHistoryJson = optionalSection(root, "projectPulseHistory"),
            workflowTimelineJson = optionalSection(root, "workflowStageTimeline"),
            automationPrefsJson = optionalSection(root, "automationPreferences"),
            // Pre-v10 payload checksums never covered Focus. Ignore any such
            // untrusted extra key rather than importing unauthenticated session data.
            focusSessionsJson = if (schema >= 10) optionalSection(root, "creatorFocusSessions") else null,
        )
    }

    private suspend fun importSnapshot(snapshot: Snapshot) {
        // Each component has already been validated before this path for user-provided backups.
        taskStore.importJson(snapshot.tasksJson)
        ideaStore.importJson(snapshot.ideasJson)
        weeklyStore.importJson(snapshot.weeklyJson)
        settingsStore.importJson(snapshot.settingsJson)
        snapshot.smartConfigJson?.let { smartConfigStore.importJson(it) }
        snapshot.automationPrefsJson?.let { automationPreferencesStore.importJson(it) }
        snapshot.postPublishJson?.let { postPublishStore.importJson(it) }
        snapshot.rewardsJson?.let { rewardStore.importJson(it) }
        snapshot.heroJson?.let { CreatorHeroArchive.import(appContext, it) }
        snapshot.focusSessionsJson?.let { focusStore.importAfterApprovedRestore(it) }
        snapshot.youtubeLinksJson?.let { importYoutubeLinks(it) }
        snapshot.youtubeMilestonesJson?.let { importYoutubeMilestones(it) }
        snapshot.youtubePublishCheckpointsJson?.let { importYoutubePublishCheckpoints(it) }
        snapshot.projectPulseHistoryJson?.let { projectPulseHistoryStore.importJson(it) }
        if (snapshot.workflowTimelineJson != null) {
            workflowTimelineStore.importJson(snapshot.workflowTimelineJson)
        } else {
            // A pre-v101 restore must not retain timeline evidence from the workspace being replaced.
            workflowTimelineStore.clear()
            workflowTimelineStore.seedCurrent(taskStore.load())
        }
        // A portable restore never imports OAuth state or derived analytics. Invalidate
        // cached reports under the restored creator generation, retaining links/milestones.
        com.framebynavin.app.youtube.YouTubeAnalyticsStore(appContext).clearAnalytics()
        CreatorPublicationRecovery(appContext).reconcileRestoredState()
    }

    /** Upgrade an already validated legacy snapshot while preserving its original checksum check. */
    fun attachLegacyYoutubeData(raw: String, links: String?, milestones: String?): String {
        validate(raw)
        links?.let { JSONObject(it) }
        milestones?.let { JSONObject(it) }
        val root = JSONObject(raw)
        if (root.optInt("schemaVersion") >= 4) return raw
        // Keep the original schema: adding external metadata cannot turn a partial
        // historical snapshot into a complete current-schema backup.
        val schema = root.getInt("schemaVersion")
        if (!root.has("youtubeProjectLinks") && links != null) root.put("youtubeProjectLinks", links)
        if (!root.has("youtubeMilestones") && milestones != null) root.put("youtubeMilestones", milestones)
        if (schema >= 3) root.put("payloadSha256", fingerprintSha256(root, schema))
        return root.toString().also(::validate)
    }

    private fun youtubeLinksRaw(): String = appContext
        .getSharedPreferences("youtube_analytics_v11", Context.MODE_PRIVATE)
        .getString("video_project_links", "{}").orEmpty()

    private fun importYoutubeLinks(raw: String) {
        JSONObject(raw)
        check(appContext.getSharedPreferences("youtube_analytics_v11", Context.MODE_PRIVATE)
            .edit().putString("video_project_links", raw).commit()) {
            "Could not restore YouTube project links"
        }
    }

    private fun youtubeMilestonesRaw(): String = JSONObject().apply {
        appContext.getSharedPreferences("youtube_milestones_v12", Context.MODE_PRIVATE)
            .all.forEach { (key, value) -> if (value is String) put(key, value) }
    }.toString()

    private fun importYoutubeMilestones(raw: String) {
        val obj = JSONObject(raw)
        val editor = appContext.getSharedPreferences("youtube_milestones_v12", Context.MODE_PRIVATE)
            .edit().clear()
        obj.keys().forEach { key -> editor.putString(key, obj.getString(key)) }
        check(editor.commit()) { "Could not restore YouTube milestones" }
    }

    private fun youtubePublishCheckpointsRaw(): String =
        com.framebynavin.app.youtube.YouTubePublishCheckpointStore(appContext).exportJson().toString()

    private fun importYoutubePublishCheckpoints(raw: String) {
        com.framebynavin.app.youtube.YouTubePublishCheckpointStore(appContext).importJson(JSONArray(raw))
    }

    private fun stopAndCancel(tasks: List<CreatorTask>) {
        // Restore is the only global reset: orphaned occurrences may belong to
        // tasks absent from either snapshot. No pre-restore button may act afterward.
        val occurrences = ReminderOccurrenceStore(appContext)
        val ledger = AlarmLedger(appContext)
        val taskIds = tasks.map { it.id }.toSet() + occurrences.taskIds() + ledger.trackedTaskIds()
        occurrences.invalidateAll()
        ReminderSurfaceRegistry.closeAll()
        AlarmRingingService.stop(appContext)
        VoiceReminderService.stop(appContext)
        taskIds.forEach { taskId ->
            regularScheduler.cancel(taskId)
            smartScheduler.cancel(taskId)
            ReminderNotifications.cancel(appContext, taskId)
        }
        ledger.clearAll()
    }

    private fun scheduleFuture(tasks: List<CreatorTask>) {
        val now = System.currentTimeMillis()
        tasks.forEach { task ->
            val active = task.reminderEnabled &&
                task.reminderMode != ReminderMode.NONE &&
                task.reminderAtMillis > now &&
                task.status != TaskStatus.DONE &&
                task.status != TaskStatus.SKIPPED
            if (!active) return@forEach
            if (task.reminderMode == ReminderMode.SMART || task.smartEscalationEnabled) smartScheduler.schedule(task)
            else regularScheduler.schedule(task)
        }
    }

    companion object {
        const val FORMAT = "FrameByNavinBackup"
        const val SCHEMA_VERSION = 10
        private const val CLOUD_FRAMES_OMITTED =
            """{"format":"BacklotCloudOriginalFramesOmitted","version":1}"""
        private val INCLUDED_SECTIONS_V5 = listOf(
            "tasks", "ideas", "weeklySchedule", "settings", "smartEscalationConfig",
            "postPublish", "rewards", "personalFrames", "youtubeProjectLinks", "youtubeMilestones",
        )
        private val INCLUDED_SECTIONS_V6 = INCLUDED_SECTIONS_V5 + "youtubePublishCheckpoints"
        private val INCLUDED_SECTIONS_V7 = INCLUDED_SECTIONS_V6 + "projectPulseHistory"
        private val INCLUDED_SECTIONS_V8 = INCLUDED_SECTIONS_V7 + "workflowStageTimeline"
        private val INCLUDED_SECTIONS_V9 = INCLUDED_SECTIONS_V8 + "automationPreferences"
        private val INCLUDED_SECTIONS = INCLUDED_SECTIONS_V9 + "creatorFocusSessions"
        private val ROOT_KEYS = setOf("format", "schemaVersion", "createdAtMillis", "manifest",
            "payloadSha256") + INCLUDED_SECTIONS
        private fun includedSectionsFor(schema: Int): List<String> = when {
            schema >= 10 -> INCLUDED_SECTIONS
            schema >= 9 -> INCLUDED_SECTIONS_V9
            schema >= 8 -> INCLUDED_SECTIONS_V8
            schema >= 7 -> INCLUDED_SECTIONS_V7
            schema >= 6 -> INCLUDED_SECTIONS_V6
            else -> INCLUDED_SECTIONS_V5
        }
        private val EXCLUDED_SECTIONS = listOf(
            "accountCredentials", "oauthTokens", "cloudSessions", "youtubeAnalyticsCache",
            "reminderOccurrenceTokens", "alarmDeliveryLedger", "activeSmartSessions", "activeMediaServices",
        )
    }
}