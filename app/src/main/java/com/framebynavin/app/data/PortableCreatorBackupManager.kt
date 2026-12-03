package com.framebynavin.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import java.nio.channels.Channels
import java.nio.channels.FileChannel
import java.nio.file.StandardOpenOption
import java.util.UUID

/**
 * Portable file facade around CreatorBackupManager.
 *
 * CreatorBackupManager remains responsible for schema validation, restore journaling and rollback.
 * This layer only packages/restores app-owned Voice Idea recordings and rewrites their device-local
 * paths after the media has been verified on the destination device.
 */
class PortableCreatorBackupManager(context: Context) {
    private val appContext = context.applicationContext
    private val creatorBackup = CreatorBackupManager(appContext)

    suspend fun writeBackup(output: OutputStream) {
        // The core snapshot remains schema v9; the PORTABLE representation
        // is built compactly while holding the same creator-data transaction.
        // Never reparse the massive Base64 canonical JSON just to split images.
        val packed = creatorBackup.createPortableBackup()
        PortableBackupArchive.write(
            packed.compactJson,
            exportableVoiceMedia(packed.compactJson),
            output,
            packed.frames,
        )
    }

    /**
     * A restore preview must verify the ENTIRE portable archive, including
     * voice-media manifest, sizes and SHA-256 checksums. The older preview
     * stopped at the first ZIP entry (backlot.json), falsely showing a safe
     * restore even when later voice entries were truncated or corrupted.
     */
    fun validate(input: InputStream): CreatorBackupManager.BackupPreview {
        val staged = PortableBackupArchive.stage(input, appContext.cacheDir)
        try {
            // Preview does not need to materialize the full Base64 canonical
            // JSON. Validate the original compact envelope, staged media, exact
            // original-frame hash, and every regular creator-data section.
            creatorBackup.verifyPortableJsonEnvelope(staged.backupJson)
            val verifiedFrames = PortableBestFrameMedia.verifyCompactPreview(
                staged.backupJson, staged.bestFrames, staged.hasFrameManifest,
            )
            val preview = if (verifiedFrames == null) {
                creatorBackup.validate(staged.backupJson) // legacy raw JSON / ZIP
            } else {
                creatorBackup.validatePortableCompact(staged.backupJson, verifiedFrames)
            }
            verifyArchiveVoiceReferences(staged)
            return preview
        } finally {
            staged.cleanup()
        }
    }

    suspend fun restore(input: InputStream): CreatorBackupManager.BackupPreview =
        restoreWithNativeCheckpointObserver(input, null)

    // Existing compact native restore QA seam, forwarded only by internal
    // disposable instrumentation. Normal public restore always passes null.
    internal suspend fun restoreWithNativeCheckpointObserver(
        input: InputStream,
        afterImagesCommittedForTest: (() -> Unit)?,
    ): CreatorBackupManager.BackupPreview {
        val staged = PortableBackupArchive.stage(input, appContext.cacheDir)
        try {
            creatorBackup.verifyPortableJsonEnvelope(staged.backupJson)
            // Compact ZIP images stay on disk. Legacy backups still take
            // their well-tested canonical JSON restore path.
            val frameCount = PortableBestFrameMedia.verifyCompactPreview(
                staged.backupJson, staged.bestFrames, staged.hasFrameManifest,
            )
            val original = if (frameCount == null) fullyHydratedBackup(staged)
                else staged.backupJson
            if (frameCount == null) creatorBackup.validate(original)
            else creatorBackup.validatePortableCompact(original, frameCount)
            verifyArchiveVoiceReferences(staged)
            if (!staged.isArchive) {
                check(!V344UnifiedRestoreJournal.hasPendingFor(appContext)) {
                    "Combined Creator restore requires a portable media archive, not raw JSON"
                }
                return creatorBackup.restore(original)
            }

            // A combined Creator restore may crash AFTER a Voice Idea copy but
            // BEFORE CreatorBackupManager writes its native recovery journal.
            // Reserve the entire immutable SHA-bound destination plan BEFORE
            // copying a single byte. Standalone imports are unchanged.
            val combinedPlan = if (V344UnifiedRestoreJournal.hasPendingFor(appContext)) {
                V365UnifiedCreatorVoiceInstallJournal(appContext)
                    .reserveForCurrentCreatorWriter(staged.mediaByIdeaId)
            } else null
            val installed = installVoiceMedia(
                original, staged.mediaByIdeaId, combinedPlan,
            )
            return try {
                val rewritten = rewritePortableVoicePaths(original, installed, frameCount)
                if (frameCount == null) creatorBackup.restore(rewritten)
                else creatorBackup.restorePortableCompact(rewritten, staged.bestFrames, afterImagesCommittedForTest)
            } catch (error: Throwable) {
                // During combined H4 recovery, preserve planned files even
                // after an in-process error. Original escrow and journal-bound
                // media reconciliation (Task 2/3) must decide their fate.
                // Existing standalone restore keeps its cleanup semantics.
                if (combinedPlan == null) {
                    installed.values.forEach { runCatching { it.delete() } }
                }
                throw error
            }
        } finally {
            staged.cleanup()
        }
    }

    /**
     * H3 Task 2: read-only Creator recovery payload preview, NOT an import.
     *
     * Reuses the existing portable envelope/Best Frames validation and
     * checksum-rewriting logic. Selects original V365 recordings only when
     * byte-matching; damaged V365 recordings must instead have distinct,
     * fully verified V371 shadow recordings. Thus a target Creator Idea
     * never references a known partial or tampered recording.
     *
     * No Creator/Personal store, Hero archive or live audio is written.
     * The caller must separately authenticate both owner ZIPs, obtain a
     * fresh owner FORWARD_TARGET direction, and recheck the original live
     * cross-domain state under both exclusive recovery fences.
     */
    internal suspend fun previewRecoveredCreatorPortable(
        staged: StagedPortableBackup,
        allocation: V365VoiceCopyPlan,
        shadow: V371VoiceShadowPlan? = null,
    ): V373RecoveredCreatorPayload {
        val checkpoint = V344UnifiedRestoreJournal(appContext)
            .requireCheckpointReadOnly()
        require(checkpoint.step == V344UnifiedRestoreStep.BEFORE_CREATOR &&
            allocation.transactionId == checkpoint.transactionId &&
            allocation.sourceSha256 == checkpoint.sourceSha256 &&
            allocation.escrowSha256 == checkpoint.escrowSha256) {
            "Creator replay payload is not bound to the exact H4 checkpoint"
        }
        require(staged.isArchive) {
            "Creator recovery requires an authenticated portable Creator ZIP"
        }
        creatorBackup.verifyPortableJsonEnvelope(staged.backupJson)
        val frames = PortableBestFrameMedia.verifyCompactPreview(
            staged.backupJson, staged.bestFrames, staged.hasFrameManifest,
        )
        if (frames == null) creatorBackup.validate(staged.backupJson)
        else creatorBackup.validatePortableCompact(staged.backupJson, frames)
        verifyArchiveVoiceReferences(staged)
        val voiceJournal = V365UnifiedCreatorVoiceInstallJournal(appContext)
        require(voiceJournal.inspectReadOnly() == allocation) {
            "Original Voice Idea allocation differs from durable owner evidence"
        }
        val shadowJournal = V371UnifiedCreatorVoiceShadowJournal(appContext)
        require(if (shadow == null) !shadowJournal.hasBlockingEvidence()
            else shadowJournal.inspectReadOnly() == shadow) {
            "Unreviewed Voice Idea shadow evidence blocks Creator replay"
        }
        require(V366CreatorVoiceRecoveryPolicy.matchesTarget(
            allocation, staged.mediaByIdeaId.mapValues { (_, file) ->
                require(java.nio.file.Files.isRegularFile(
                    file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS,
                ) && !java.nio.file.Files.isSymbolicLink(file.toPath()) &&
                    file.length() in 1L..(512L * 1024L * 1024L)) {
                    "Untrusted staged Creator Voice media"
                }
                V366VoiceBytes(file.length(), sha256File(file))
            },
        )) {
            "Staged portable audio differs from the authenticated allocation"
        }
        val originalAudit = voiceJournal.auditReadOnly(allocation)
        val shadowAudit = shadow?.let { shadowJournal.auditShadowReadOnly(it) }
        val selectedNames = V373RecoveredCreatorMediaPolicy.selectNames(
            allocation, originalAudit, shadow, shadowAudit,
        )
        val ownedFolder = File(appContext.filesDir, VOICE_IDEA_DIRECTORY)
        if (selectedNames.isNotEmpty()) {
            require(ownedFolder.isDirectory &&
                !java.nio.file.Files.isSymbolicLink(ownedFolder.toPath()) &&
                ownedFolder.canonicalFile.parentFile ==
                    appContext.filesDir.canonicalFile) {
                "Recovered Voice Idea directory is unsafe"
            }
        }
        val originalById = allocation.entries.associateBy { it.ideaId }
        val installed = selectedNames.mapValues { (ideaId, selected) ->
            val reference = requireNotNull(originalById[ideaId])
            val file = File(ownedFolder, selected)
            require(java.nio.file.Files.isRegularFile(
                file.toPath(), java.nio.file.LinkOption.NOFOLLOW_LINKS,
            ) && !java.nio.file.Files.isSymbolicLink(file.toPath()) &&
                file.canonicalFile.parentFile == ownedFolder.canonicalFile &&
                file.length() == reference.sizeBytes &&
                sha256File(file) == reference.sha256) {
                "Recovered Voice Idea audio is missing, changed or outside private storage"
            }
            file
        }
        val raw = rewritePortableVoicePaths(staged.backupJson, installed, frames)
        require(V344UnifiedRestoreJournal(appContext)
            .requireCheckpointReadOnly() == checkpoint &&
            voiceJournal.inspectReadOnly() == allocation &&
            (if (shadow == null) !shadowJournal.hasBlockingEvidence()
                else shadowJournal.inspectReadOnly() == shadow &&
                    shadowJournal.auditShadowReadOnly(shadow).allVerified) &&
            voiceJournal.auditReadOnly(allocation) == originalAudit) {
            "Creator portable recovery evidence changed during payload preparation"
        }
        return V373RecoveredCreatorPayload(
            transactionId = checkpoint.transactionId,
            rewrittenCreatorJson = raw,
            restoredVoiceIdeaCount = installed.size,
            shadowVoiceIdeaCount = shadow?.entries?.size ?: 0,
            verifiedPortableFrameCount = frames,
        )
    }

    private fun sha256File(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { stream ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val n = stream.read(buffer)
                if (n < 0) break
                if (n > 0) digest.update(buffer, 0, n)
            }
        }
        return digest.digest().joinToString("") {
            "%02x".format(it.toInt() and 255)
        }
    }

    private fun fullyHydratedBackup(staged: StagedPortableBackup): String {
        // Verify the ORIGINAL portable envelope before any frame hydration
        // recomputes its checksum. Corrupted project/idea JSON must fail closed.
        creatorBackup.verifyPortableJsonEnvelope(staged.backupJson)
        return PortableBestFrameMedia.expand(
            staged.backupJson,
            staged.bestFrames,
            staged.hasFrameManifest,
            creatorBackup::rewritePortablePersonalFrames,
        )
    }

    /**
     * A portable ZIP must contain exactly one verified media item per idea
     * that references an owned local Voice Idea recording. Do not erase valid
     * local recording references merely because an archive silently omitted
     * them. Legacy raw-JSON backups retain their existing compatibility path.
     */
    private fun verifyArchiveVoiceReferences(staged: StagedPortableBackup) {
        if (!staged.isArchive) return
        val ideas = JSONArray(JSONObject(staged.backupJson).getString("ideas"))
        val expectedIds = linkedSetOf<String>()
        for (index in 0 until ideas.length()) {
            val idea = ideas.getJSONObject(index)
            if (idea.optString("audioLocalPath", "").isBlank()) continue
            val id = idea.optString("id", "").trim()
            require(id.isNotBlank() && expectedIds.add(id)) {
                "Backup has an invalid or repeated Voice Idea reference"
            }
        }
        require(expectedIds == staged.mediaByIdeaId.keys) {
            "Backup voice recordings are missing or do not match saved ideas. No data was restored."
        }
    }

    private fun exportableVoiceMedia(raw: String): List<PortableBackupMedia> {
        val ideas = JSONArray(JSONObject(raw).getString("ideas"))
        val result = mutableListOf<PortableBackupMedia>()
        val seenIdeaIds = mutableSetOf<String>()
        for (index in 0 until ideas.length()) {
            val idea = ideas.getJSONObject(index)
            val ideaId = idea.optString("id", "").trim()
            val path = idea.optString("audioLocalPath", "").trim()
            if (ideaId.isBlank() || path.isBlank()) continue
            // Refuse an apparently successful backup if it would silently omit a
            // referenced, but missing or corrupt, original voice recording.
            val file = PortableVoiceExportPolicy.requireReadableOwnedRecording(
                File(appContext.filesDir, VOICE_IDEA_DIRECTORY), path,
            )
            require(seenIdeaIds.add(ideaId)) { "Duplicate Voice Idea id in backup" }
            result += PortableBackupMedia(ideaId, file)
        }
        return result
    }

    private fun installVoiceMedia(
        raw: String,
        stagedByIdeaId: Map<String, File>,
        combinedPlan: V365VoiceCopyPlan? = null,
    ): Map<String, File> {
        val ideas = JSONArray(JSONObject(raw).getString("ideas"))
        val expectedIds = buildSet {
            for (index in 0 until ideas.length()) {
                val idea = ideas.getJSONObject(index)
                if (idea.optString("audioLocalPath", "").isNotBlank()) {
                    idea.optString("id", "").trim().takeIf { it.isNotBlank() }?.let(::add)
                }
            }
        }
        require(stagedByIdeaId.keys.all { it in expectedIds }) { "Voice media does not match backup ideas" }

        val voiceDir = File(appContext.filesDir, VOICE_IDEA_DIRECTORY).apply { mkdirs() }.canonicalFile
        require(voiceDir.parentFile == appContext.filesDir.canonicalFile &&
            voiceDir.isDirectory && !java.nio.file.Files.isSymbolicLink(voiceDir.toPath())) {
            "Voice Idea import directory is not an app-private regular folder"
        }
        val destinations = combinedPlan?.entries?.associate { it.ideaId to it.fileName }
        require(destinations == null || destinations.keys == stagedByIdeaId.keys) {
            "Durable Voice Idea allocation does not match the staged portable archive"
        }
        val installed = linkedMapOf<String, File>()
        try {
            stagedByIdeaId.forEach { (ideaId, staged) ->
                val destination = if (destinations != null) {
                    File(voiceDir, requireNotNull(destinations[ideaId]))
                } else uniqueVoiceDestination(voiceDir)
                check(!destination.exists() &&
                    destination.canonicalFile.parentFile == voiceDir) {
                    "Reserved Voice Idea path already contains owner data"
                }
                // Track the destination before any bytes are written so a partial write or a
                // post-copy integrity failure is removed by the common rollback path below.
                installed[ideaId] = destination
                // CREATE_NEW is atomic: neither an unrelated older recording
                // nor another reserved owner file can ever be truncated.
                // Flush the completed byte copy before making its path
                // visible in the rewritten Creator records.
                FileChannel.open(
                    destination.toPath(),
                    StandardOpenOption.CREATE_NEW,
                    StandardOpenOption.WRITE,
                ).use { channel ->
                    staged.inputStream().buffered().use { input ->
                        val output = Channels.newOutputStream(channel)
                        input.copyTo(output, 64 * 1024)
                    }
                    channel.force(true)
                }
                PortableVoiceMediaIntegrity.verifyInstalledCopy(staged, destination)
            }
            return installed
        } catch (error: Throwable) {
            // For an H4 restore preserve partial/complete copies together
            // with V365's pre-copy manifest for owner-reviewed repair.
            if (combinedPlan == null) {
                installed.values.forEach { runCatching { it.delete() } }
            }
            throw error
        }
    }

    private fun rewritePortableVoicePaths(
        raw: String,
        installed: Map<String, File>,
        compactFrameCount: Int? = null,
    ): String {
        val root = JSONObject(raw)
        require(root.optInt("schemaVersion", -1) in 8..CreatorBackupManager.SCHEMA_VERSION) {
            "Portable voice media requires a supported Backlot backup schema"
        }
        val ideas = JSONArray(root.getString("ideas"))
        val consumed = mutableSetOf<String>()
        for (index in 0 until ideas.length()) {
            val idea = ideas.getJSONObject(index)
            val oldPath = idea.optString("audioLocalPath", "")
            if (oldPath.isBlank()) continue
            val ideaId = idea.optString("id", "").trim()
            val restored = installed[ideaId]
            if (restored != null) {
                idea.put("audioLocalPath", restored.absolutePath)
                consumed += ideaId
            } else {
                // The exporting device did not have a readable app-owned recording. Never retain
                // its absolute path on another device because it would become a dead reference.
                idea.put("audioLocalPath", "")
                if (idea.optString("audioRemoteUrl", "").isBlank()) {
                    idea.put("audioSyncState", IdeaAudioSyncState.NONE.name)
                }
            }
        }
        require(consumed == installed.keys) { "Not all restored Voice Idea media was referenced" }
        root.put("ideas", ideas.toString())
        root.put("payloadSha256", sha256(fingerprintSupportedSchema(root)))
        return root.toString().also {
            if (compactFrameCount == null) creatorBackup.validate(it)
            else creatorBackup.validatePortableCompact(it, compactFrameCount)
        }
    }

    private fun uniqueVoiceDestination(root: File): File {
        repeat(20) {
            val candidate = File(root, "$VOICE_IDEA_FILE_PREFIX${UUID.randomUUID()}$VOICE_IDEA_FINAL_SUFFIX")
            if (!candidate.exists()) return candidate
        }
        error("Could not allocate Voice Idea recording path")
    }

    /** Re-sign the imported schema *without* changing its version or legacy fields. */
    private fun fingerprintSupportedSchema(root: JSONObject): String = buildString {
        val schema = root.getInt("schemaVersion")
        val keys = when {
            schema >= 10 -> CURRENT_FINGERPRINT_KEYS
            schema >= 9 -> CURRENT_FINGERPRINT_KEYS.filterNot { it == "creatorFocusSessions" }
            else -> CURRENT_FINGERPRINT_KEYS.filterNot {
                it == "creatorFocusSessions" || it == "automationPreferences"
            }
        }
        keys.forEach { key ->
            val value = root.optString(key, "")
            append(key.length).append(':').append(key).append(value.length).append(':').append(value)
        }
    }

    private fun sha256(raw: String): String = MessageDigest.getInstance("SHA-256")
        .digest(raw.toByteArray(Charsets.UTF_8))
        .joinToString("") { "%02x".format(it) }

    companion object {
        private const val VOICE_IDEA_DIRECTORY = "voice_ideas"
        private const val VOICE_IDEA_FILE_PREFIX = "voice_idea_"
        private const val VOICE_IDEA_WORKING_SUFFIX = ".recording.m4a"
        private const val VOICE_IDEA_FINAL_SUFFIX = ".m4a"
        private val CURRENT_FINGERPRINT_KEYS = listOf(
            "format",
            "schemaVersion",
            "createdAtMillis",
            "tasks",
            "ideas",
            "weeklySchedule",
            "settings",
            "smartEscalationConfig",
            "postPublish",
            "rewards",
            "personalFrames",
            "youtubeProjectLinks",
            "youtubeMilestones",
            "youtubePublishCheckpoints",
            "projectPulseHistory",
            "workflowStageTimeline",
            "automationPreferences",
            "creatorFocusSessions",
            "manifest",
        )
    }
}

/**
 * Fail closed during export: neither foreign paths nor missing/empty original
 * recordings may be silently omitted from a successful portable backup.
 */
internal object PortableVoiceExportPolicy {
    fun requireReadableOwnedRecording(root: File, rawPath: String): File {
        val target = runCatching { File(rawPath).canonicalFile }.getOrNull()
        val safeRoot = runCatching { root.canonicalFile }.getOrNull()
        require(
            target != null &&
                safeRoot != null &&
                target.parentFile == safeRoot &&
                target.isFile &&
                target.canRead() &&
                target.length() > 0L &&
                target.name.startsWith("voice_idea_") &&
                target.name.endsWith(".m4a", ignoreCase = true) &&
                !target.name.endsWith(".recording.m4a", ignoreCase = true)
        ) {
            "A saved Voice Idea recording is missing or unavailable. The backup was not marked complete."
        }
        return target
    }
}

/**
 * Verifies the final app-owned copy, not only the staged archive entry. A filesystem or write-path
 * fault can preserve byte length while changing content, so length alone is not an integrity check.
 */
internal object PortableVoiceMediaIntegrity {
    fun verifyInstalledCopy(staged: File, installed: File) {
        require(staged.isFile && installed.isFile && installed.length() == staged.length()) {
            "Could not restore Voice Idea recording"
        }
        require(sha256(installed) == sha256(staged)) {
            "Restored Voice Idea recording failed integrity check"
        }
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().buffered().use { input ->
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val read = input.read(buffer)
                if (read < 0) break
                digest.update(buffer, 0, read)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }
}
