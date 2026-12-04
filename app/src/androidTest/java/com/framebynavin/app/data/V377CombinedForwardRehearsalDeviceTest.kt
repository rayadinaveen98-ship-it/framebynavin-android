package com.framebynavin.app.data

import android.graphics.Bitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.personal.*
import com.framebynavin.app.personal.spaces.*
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Actual combined restore rehearsal on a separately cleared offline CI emulator.
 * Real writers, reverified adjacent H4 markers and internal release only.
 * No production UI activation; both authenticated archives retained.
 */
@RunWith(AndroidJUnit4::class)
class V377CombinedForwardRehearsalDeviceTest {
    @Test fun authenticatedCreatorReplacementAndPersonalAdditionsReachVerifiedOutcome() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        CreatorDataGate.installUnifiedRecoveryFence(app)
        val tasks = TaskStore(app)
        val reminders = PersonalReminderStore(app)
        val habits = Phase1HabitStore(app)
        check(tasks.load().isEmpty() && reminders.load().isEmpty() && habits.load().isEmpty())
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        val sourceDir = File(app.cacheDir, "ci-combined-forward-fixture")
        check(sourceDir.mkdir())
        val pass = "ci-combined-forward-only-2026".toCharArray()
        val secondPass = "ci-distinct-repeat-archive-2026".toCharArray()
        try {
            // Synthetic malformed cached identity must fail closed, not clear credentials.
            val cloudPrefs = app.getSharedPreferences("creator_cloud_v13", android.content.Context.MODE_PRIVATE)
            check(!cloudPrefs.contains("session"))
            check(cloudPrefs.edit().putString("session", "ci-malformed-session").commit())
            try {
                assertTrue(runCatching {
                    com.framebynavin.app.cloud.CloudLocalStore(app).readSessionForUnifiedSnapshot()
                }.isFailure)
                assertEquals("ci-malformed-session", cloudPrefs.getString("session", null))
            } finally {
                check(cloudPrefs.edit().remove("session").commit())
            }
            val readOnlySettings = CreatorOsSettingsStore(app, initializeLegacyState = false)
                .exportJsonForUnifiedReadOnlyBaseline()
            assertEquals(CreatorOsSettingsStore(app).exportJson(), readOnlySettings)
            val weekly = WeeklyScheduleStore(app)
            val emptyWeekly = weekly.exportJsonForUnifiedReadOnlyBaseline()
            assertEquals(emptyWeekly, weekly.exportJson())
            val sourceSlot = WeeklyScheduleSlot(
                id = "ci-combined-incoming-slot", title = "Incoming production",
                dayOfWeek = java.time.DayOfWeek.MONDAY, hour = 12, minute = 0,
                platform = "YouTube", contentType = "Long-form",
                enabled = false,
            )
            weekly.save(listOf(sourceSlot))
            val incomingProject = CreatorTask(
                id = "ci-combined-incoming-project", title = "Incoming screenplay",
                platform = "YouTube", contentType = "Long-form", dueLabel = "Tomorrow",
            )
            val originalProject = incomingProject.copy(
                id = "ci-combined-original-project", title = "Original screenplay")
            tasks.mutate { listOf(incomingProject) }
            val withCreatorMedia = InstrumentationRegistry.getArguments()
                .getString("ciCreatorMedia") == "true"
            val ideas = IdeaVaultStore(app)
            val voiceRoot = File(app.filesDir, "voice_ideas")
            val incomingVoice = File(voiceRoot, "voice_idea_045ba519-8686-4d74-8d38-98c8b95c0041.m4a")
            val originalVoice = File(voiceRoot, "voice_idea_045ba519-8686-4d74-8d38-98c8b95c0042.m4a")
            // Synthetic nonempty payloads exercise media ownership and
            // checksums, not audio decoding or playback.
            val incomingAudio = "ci-selected-voice-bytes".toByteArray()
            val originalAudio = "ci-original-voice-bytes".toByteArray()
            fun digest(bytes: ByteArray) = MessageDigest.getInstance("SHA-256")
                .digest(bytes).joinToString("") { "%02x".format(it) }
            fun frame(color: Int): ByteArray {
                val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
                return try {
                    bitmap.eraseColor(color)
                    ByteArrayOutputStream().also {
                        check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
                    }.toByteArray()
                } finally { bitmap.recycle() }
            }
            val incomingFrame = frame(0xFF1166CC.toInt())
            val originalFrame = frame(0xFFCC6611.toInt())
            fun installFrame(bytes: ByteArray, name: String) {
                CreatorHeroArchive.import(app, org.json.JSONArray().put(org.json.JSONObject()
                    .put("name", name).put("sha256", digest(bytes))
                    .put("data", android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)))
                    .toString())
            }
            fun voiceIdea(id: String, file: File) = CreatorIdea(
                id = id, title = id, captureType = IdeaCaptureType.VOICE,
                audioLocalPath = file.absolutePath, audioDurationMillis = 1000,
                audioMimeType = "audio/mp4", audioSyncState = IdeaAudioSyncState.LOCAL_ONLY,
            )
            suspend fun verifyCreatorMedia(originalOutcome: Boolean) {
                if (!withCreatorMedia) return
                val expectedIdeaId = if (originalOutcome) "ci-original-voice" else "ci-selected-voice"
                val expectedAudio = if (originalOutcome) originalAudio else incomingAudio
                val expectedFrame = if (originalOutcome) originalFrame else incomingFrame
                val live = ideas.load().single()
                assertEquals(expectedIdeaId, live.id)
                val installed = File(live.audioLocalPath)
                assertEquals(voiceRoot.canonicalFile, installed.canonicalFile.parentFile)
                assertArrayEquals(expectedAudio, installed.readBytes())
                assertArrayEquals(originalAudio, originalVoice.readBytes())
                val frames = org.json.JSONArray(CreatorHeroArchive.captureOriginalOrder(app))
                assertEquals(1, frames.length())
                assertEquals(digest(expectedFrame), frames.getJSONObject(0).getString("sha256"))
                assertArrayEquals(expectedFrame, File(app.filesDir,
                    "best_frames_original/" + frames.getJSONObject(0).getString("name")).readBytes())
            }
            if (withCreatorMedia) {
                check(voiceRoot.mkdirs() || voiceRoot.isDirectory)
                incomingVoice.writeBytes(incomingAudio)
                ideas.save(listOf(voiceIdea("ci-selected-voice", incomingVoice)))
                installFrame(incomingFrame, "ci-selected-frame.png")
            }
            val creatorFile = File(sourceDir, "creator.fbnbackup")
            creatorFile.outputStream().buffered().use {
                PortableCreatorBackupManager(app).writeBackup(it)
            }
            // Synthetic CI setup only; simulate selecting a different device's archive.
            tasks.mutate { listOf(originalProject) }
            if (withCreatorMedia) {
                originalVoice.writeBytes(originalAudio)
                ideas.save(listOf(voiceIdea("ci-original-voice", originalVoice)))
                check(incomingVoice.delete())
                installFrame(originalFrame, "ci-original-frame.png")
                verifyCreatorMedia(true)
            }
            weekly.save(listOf(sourceSlot.copy(
                id = "ci-combined-original-slot", title = "Original production",
            )))
            val originalWeekly = weekly.exportJson()
            assertEquals(originalWeekly, weekly.exportJsonForUnifiedReadOnlyBaseline())
            val originalReminder = PersonalReminder(
                id = "ci-combined-original-reminder", title = "Original reading",
                startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
                createdAtMillis = 100L, updatedAtMillis = 100L,
            )
            val incomingReminder = originalReminder.copy(
                id = "ci-combined-incoming-reminder", title = "Incoming reading")
            val originalDone = Instant.parse("2026-11-07T04:00:00Z")
            val incomingDone = Instant.parse("2026-11-08T04:00:00Z")
            val originalHabit = Phase1HabitChallenge(
                id = "ci-combined-original-habit", activity = "Read original",
                startDate = LocalDate.of(2026, 11, 7), zoneId = "Asia/Kolkata",
            ).confirmToday(originalDone)
            val incomingHabit = originalHabit.copy(
                id = "ci-combined-incoming-habit", activity = "Read incoming",
                confirmations = emptyMap(),
            ).confirmToday(incomingDone)
            reminders.create(originalReminder)
            habits.create(originalHabit)
            val spaceId = "045ba519-8686-4d74-8d38-98c8b95c0011"
            val photoId = "045ba519-8686-4d74-8d38-98c8b95c0012"
            val space = V289PersonalSpace(
                id = spaceId, title = "Incoming reading", type = V289SpaceType.READING,
                createdAtMillis = 1700000000000L,
            )
            val link = V289SpaceReminderLink(spaceId, incomingReminder.id, 1700000000001L)
            val bitmap = Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888)
            val image = ByteArrayOutputStream()
            try { assertTrue(bitmap.compress(Bitmap.CompressFormat.JPEG, 90, image)) }
            finally { bitmap.recycle() }
            val jpeg = image.toByteArray()
            val photo = V290SpacePhotoEntity(
                id = photoId, spaceId = spaceId, takenAtMillis = 1700000000002L,
                addedAtMillis = 1700000000002L, fileName = photoId + ".jpg",
                sha256Hex = MessageDigest.getInstance("SHA-256").digest(jpeg)
                    .joinToString("") { "%02x".format(it) },
                widthPx = 4, heightPx = 4, note = "Synthetic selected private image",
            )
            val group = V298ReminderGroup(
                id = "ci-combined-incoming-group", name = "Incoming group",
                reminderIds = listOf(incomingReminder.id), createdAtMillis = 100L,
            )
            val personalFile = File(sourceDir, "personal-encrypted.zip")
            personalFile.outputStream().buffered().use {
                V300EncryptedPersonalArchive.write(
                    V300PersonalComponents(
                        personal = PersonalCompletionBackupCodec.encode(listOf(incomingReminder), emptyList()),
                        challenges = V297ChallengeCodec.encode(emptyList()),
                        groups = V298ReminderGroupCodec.encode(listOf(group)),
                        spaces = V289SpacesMetadataCodec.encode(V289SpaceState(listOf(space), listOf(link), emptyList())),
                        singleActivityChallenges = Phase1HabitCodec.encode(listOf(incomingHabit)),
                    ),
                    listOf(V300PhotoSource(photo, jpeg.size.toLong()) { ByteArrayInputStream(jpeg) }),
                    pass, it,
                )
            }
            val selected = File(sourceDir, "selected-unified.zip")
            selected.outputStream().buffered().use {
                V341UnifiedOwnerArchive.write(creatorFile, personalFile, pass, it)
            }
            val differentPasswordRepeat = InstrumentationRegistry.getArguments()
                .getString("ciDifferentPasswordRepeat") == "true"
            val historicalVoicePreflight = InstrumentationRegistry.getArguments()
                .getString("ciHistoricalVoicePreflight") == "true"
            check(!historicalVoicePreflight || differentPasswordRepeat)
            val secondSelected = File(sourceDir, "second-portable-unified.zip")
            if (differentPasswordRepeat) {
                check(withCreatorMedia)
                check(InstrumentationRegistry.getArguments().getString("ciOwnerRestoreFlow") == "true")
                check(InstrumentationRegistry.getArguments().getString("ciRepeatOwnerRestore") == "true")
                check(!pass.contentEquals(secondPass))
                // A separate real portable backup of the original live state,
                // created BEFORE the first restore using an independent passphrase.
                if (historicalVoicePreflight) {
                    // Third distinct Creator state C, with no Voice Idea references.
                    // A and B recordings are distinct and A must be preserved after A->B.
                    tasks.mutate { listOf(originalProject.copy(
                        id = "ci-third-project", title = "Third screenplay")) }
                    ideas.save(emptyList())
                }
                try {
                    secondSelected.outputStream().buffered().use {
                        V341UnifiedBackupManager(app).export(secondPass, it)
                    }
                } finally {
                    if (historicalVoicePreflight) {
                        tasks.mutate { listOf(originalProject) }
                        ideas.save(listOf(voiceIdea("ci-original-voice", originalVoice)))
                    }
                }
                secondSelected.inputStream().buffered().use {
                    V341UnifiedBackupManager(app).verify(secondPass, it)
                }
                assertTrue(runCatching {
                    secondSelected.inputStream().buffered().use {
                        V341UnifiedBackupManager(app).verify(pass, it)
                    }
                }.isFailure)
                assertEquals(listOf(originalProject.id), tasks.load().map { it.id })
                verifyCreatorMedia(true)
            }
            val prepared = selected.inputStream().buffered().use {
                V342UnifiedRestorePreparationStore(app).prepare(it, pass, ownerRequested = true)
            }
            assertFalse(prepared.canCommitUnifiedRestore)
            if (InstrumentationRegistry.getArguments().getString("ciOwnerRestoreFlow") == "true") {
                val flow = V392OwnerRestoreFlow(app)
                val reviewed = flow.reviewPrepared(pass)
                val consent = V392OwnerRestoreFlow.Consent(true, true, true, true)
                assertTrue(runCatching {
                    flow.protectOriginalAndReserve(reviewed.source, pass,
                        consent.copy(creatorReplacement = false))
                }.isFailure)
                assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                assertEquals(listOf(originalProject.id), tasks.load().map { it.id })
                val cp = flow.protectOriginalAndReserve(reviewed.source, pass, consent)
                assertEquals(V344UnifiedRestoreStep.PREPARED_NO_WRITES, cp.step)
                assertEquals(listOf(originalProject.id), tasks.load().map { it.id })
                assertTrue(runCatching {
                    flow.executeReserved(cp, pass, consent.copy(personalAdditions = false))
                }.isFailure)
                assertEquals(cp, V344UnifiedRestoreJournal(app).requireCheckpointReadOnly())
                val receipt = flow.executeReserved(cp, pass, consent)
                assertEquals(V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED, receipt.outcome)
                assertEquals(cp.transactionId, receipt.transactionId)
                assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
                assertTrue(runCatching {
                    flow.finalizeVerified(cp.transactionId, pass, false)
                }.isFailure)
                val released = flow.finalizeVerified(cp.transactionId, pass, true)
                assertEquals(cp.transactionId, released.transactionId)
                assertTrue(released.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal)
                assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                assertEquals(listOf(incomingProject.id), tasks.load().map { it.id })
                assertEquals(setOf(originalReminder.id, incomingReminder.id), reminders.load().map { it.id }.toSet())
                verifyCreatorMedia(false)
                assertTrue(runCatching { flow.reviewPrepared(pass) }.isFailure)
                if (InstrumentationRegistry.getArguments().getString("ciRepeatOwnerRestore") == "true") {
                    check(withCreatorMedia)
                    val releaseJournal = V379UnifiedReleaseJournal(app)
                    val terminal = kotlinx.coroutines.withTimeout(120_000L) {
                        var state = releaseJournal.inspect()
                        while (state?.step != V379ReleaseStep.ALARMS_RECONCILED) {
                            kotlinx.coroutines.delay(500)
                            state = releaseJournal.inspect()
                        }
                        requireNotNull(state)
                    }
                    assertEquals(cp.transactionId, terminal.transactionId)
                    val history = File(app.filesDir,
                        "backlot-unified-retained-recovery-history-v1/" + cp.transactionId)
                    val priorOriginal = File(history,
                        "backlot-unified-owner-recovery-escrow-v1/original-owner-encrypted-unified.zip")
                    val priorSelected = File(history,
                        "backlot-unified-owner-restore-preparation-v1/incoming-unified-encrypted.zip")
                    assertEquals(cp.escrowSha256, digest(priorOriginal.readBytes()))
                    assertEquals(cp.sourceSha256, digest(priorSelected.readBytes()))
                    assertTrue(runCatching { flow.retainCompletedHistory(false) }.isFailure)
                    // Simulate a death between the two atomic directory moves.
                    // No live writes or artificially advanced alarm receipt.
                    V379AtomicOwnerHistory.retain(app, cp.transactionId,
                        "backlot-unified-verified-outcome-v1", true)
                    assertFalse(V378UnifiedVerifiedEvidenceJournal(app).hasEvidence())
                    assertEquals(receipt,
                        V378UnifiedVerifiedEvidenceJournal(app).inspectRetained(cp.transactionId))
                    assertEquals(terminal, releaseJournal.inspect())
                    assertEquals(cp.transactionId, V392OwnerRestoreFlow(app).retainCompletedHistory(true))
                    assertFalse(releaseJournal.hasEvidence())
                    assertEquals(terminal, releaseJournal.inspectRetained(cp.transactionId))
                    assertEquals(null, flow.retainCompletedHistory(true))
                    if (InstrumentationRegistry.getArguments()
                            .getString("ciHistoricalVoiceProof") == "true") {
                        check(differentPasswordRepeat && historicalVoicePreflight)
                        val provenance = V394HistoricalVoiceProvenance(app)
                        val expected = setOf(
                            V366VoiceBytes(originalAudio.size.toLong(), digest(originalAudio)),
                            V366VoiceBytes(incomingAudio.size.toLong(), digest(incomingAudio)),
                        )
                        val baseline = V343UnifiedBaselineReader(app).capture()
                        assertTrue(baseline.valid)
                        assertEquals(expected, provenance.authenticate(cp.transactionId, pass, true))
                        assertTrue(runCatching {
                            provenance.authenticate(cp.transactionId, secondPass, true)
                        }.isFailure)
                        assertTrue(runCatching {
                            provenance.authenticate(cp.transactionId, pass, false)
                        }.isFailure)
                        assertTrue(runCatching {
                            provenance.authenticate("../invalid", pass, true)
                        }.isFailure)
                        // Disposable CI archive only: deterministic temporary corruption.
                        val originalLength = priorOriginal.length()
                        try {
                            priorOriginal.appendBytes(byteArrayOf(1))
                            assertTrue(runCatching {
                                provenance.authenticate(cp.transactionId, pass, true)
                            }.isFailure)
                        } finally {
                            java.io.RandomAccessFile(priorOriginal, "rw").use {
                                it.setLength(originalLength)
                                it.fd.sync()
                            }
                        }
                        assertEquals(cp.escrowSha256, digest(priorOriginal.readBytes()))
                        assertEquals(expected, provenance.authenticate(cp.transactionId, pass, true))
                        assertEquals(baseline, V343UnifiedBaselineReader(app).capture())
                        assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                        assertEquals(receipt,
                            V378UnifiedVerifiedEvidenceJournal(app).inspectRetained(cp.transactionId))
                        assertEquals(terminal, releaseJournal.inspectRetained(cp.transactionId))
                    }
                    // Real second restore: first transaction's independently
                    // verified original becomes the selected source. Personal
                    // additions from the first restore remain on the device.
                    val nextSource = if (differentPasswordRepeat) secondSelected else priorOriginal
                    val nextPass = if (differentPasswordRepeat) secondPass else pass
                    val nextSourceSha = digest(nextSource.readBytes())
                    nextSource.inputStream().buffered().use {
                        V342UnifiedRestorePreparationStore(app).prepare(it, nextPass, ownerRequested = true)
                    }
                    if (differentPasswordRepeat) {
                        assertTrue(runCatching { flow.reviewPrepared(pass) }.isFailure)
                        assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                        assertEquals(listOf(incomingProject.id), tasks.load().map { it.id })
                        verifyCreatorMedia(false)
                    }
                    val nextReview = flow.reviewPrepared(nextPass)
                    if (historicalVoicePreflight) {
                        // A is now unreferenced and absent from both B and C.
                        // Reject BEFORE H4 reservation, not at final verification.
                        val before = V343UnifiedBaselineReader(app).capture()
                        assertTrue(before.valid)
                        val rejection = runCatching {
                            flow.protectOriginalAndReserve(nextReview.source, nextPass, consent)
                        }.exceptionOrNull()
                        assertNotNull(rejection)
                        assertTrue(rejection?.message.orEmpty().contains(
                            "Unknown, altered or partial Voice Idea copy"))
                        assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                        assertEquals(before, V343UnifiedBaselineReader(app).capture())
                        assertEquals(nextReview.source,
                            V342UnifiedRestorePreparationStore(app).status())
                        assertTrue(V343UnifiedRecoveryEscrow(app).status() is
                            V343UnifiedRecoveryEscrow.Status.BaselineRetained)
                        assertEquals(listOf(incomingProject.id), tasks.load().map { it.id })
                        assertEquals(setOf(originalReminder.id, incomingReminder.id),
                            reminders.load().map { it.id }.toSet())
                        verifyCreatorMedia(false)
                        assertArrayEquals(originalAudio, originalVoice.readBytes())
                        assertEquals(cp.escrowSha256, digest(priorOriginal.readBytes()))
                        assertEquals(cp.sourceSha256, digest(priorSelected.readBytes()))
                        assertEquals(receipt,
                            V378UnifiedVerifiedEvidenceJournal(app).inspectRetained(cp.transactionId))
                        assertEquals(terminal, releaseJournal.inspectRetained(cp.transactionId))
                        return@runBlocking
                    }
                    val next = flow.protectOriginalAndReserve(nextReview.source, nextPass, consent)
                    assertNotEquals(cp.transactionId, next.transactionId)
                    assertEquals(nextSourceSha, next.sourceSha256)
                    val second = flow.executeReserved(next, nextPass, consent)
                    assertEquals(next.transactionId, second.transactionId)
                    assertEquals(V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED, second.outcome)
                    val secondRelease = flow.finalizeVerified(next.transactionId, nextPass, true)
                    assertEquals(next.transactionId, secondRelease.transactionId)
                    assertTrue(secondRelease.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal)
                    assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                    assertEquals(listOf(originalProject.id), tasks.load().map { it.id })
                    assertEquals(setOf(originalReminder.id, incomingReminder.id), reminders.load().map { it.id }.toSet())
                    verifyCreatorMedia(true)
                    assertEquals(receipt,
                        V378UnifiedVerifiedEvidenceJournal(app).inspectRetained(cp.transactionId))
                    assertEquals(terminal, releaseJournal.inspectRetained(cp.transactionId))
                    assertEquals(cp.escrowSha256, digest(priorOriginal.readBytes()))
                    assertEquals(cp.sourceSha256, digest(priorSelected.readBytes()))
                    if (differentPasswordRepeat) {
                        val secondHistory = File(app.filesDir,
                            "backlot-unified-retained-recovery-history-v1/" + next.transactionId)
                        val secondOriginal = File(secondHistory,
                            "backlot-unified-owner-recovery-escrow-v1/original-owner-encrypted-unified.zip")
                        assertEquals(next.escrowSha256, digest(secondOriginal.readBytes()))
                        secondOriginal.inputStream().buffered().use {
                            V341UnifiedOwnerArchive.stageAndVerify(it, secondPass, app.cacheDir).use { _ -> }
                        }
                        assertTrue(runCatching {
                            secondOriginal.inputStream().buffered().use {
                                V341UnifiedOwnerArchive.stageAndVerify(it, pass, app.cacheDir).use { _ -> }
                            }
                        }.isFailure)
                    }
                }
                return@runBlocking
            }
            val original = V343UnifiedRecoveryEscrow(app).retainOriginal(true, pass)
            val reserved = V349UnifiedRestoreReservation(app).reserveOnly(pass, true)
            val journal = V344UnifiedRestoreJournal(app)
            assertEquals(V344UnifiedRestoreStep.PREPARED_NO_WRITES, reserved.step)
            assertFalse(reserved.liveCreatorWrites)
            assertFalse(reserved.livePersonalWrites)
            val reservedCheckpoint = journal.requireCheckpointReadOnly()
            StabilizationPersonalMutationGate.withPendingCombinedReadInspection(app, reservedCheckpoint) {
                CreatorDataGate.withPendingCombinedReadInspection(app, reservedCheckpoint) {
                    assertEquals(originalWeekly, weekly.exportJsonForUnifiedReadOnlyBaseline())
                    assertTrue(runCatching { weekly.exportJson() }.isFailure)
                }
            }
            assertTrue(runCatching { tasks.mutate { emptyList() } }.isFailure)
            assertTrue(runCatching { reminders.create(incomingReminder) }.isFailure)
            assertTrue(runCatching {
                V357UnifiedCreatorForwardStage(app).executeInternalOnly(false, pass)
            }.isFailure)
            assertEquals(V344UnifiedRestoreStep.PREPARED_NO_WRITES, journal.requireCheckpointReadOnly().step)
            val nativeCreatorObserver: (() -> Unit)? =
                if (InstrumentationRegistry.getArguments()
                    .getString("ciInterruptNativeCreator") != "true") null else {
                    {
                        check(withCreatorMedia)
                        val pending = File(app.filesDir, "creator_restore_recovery_v181/pending.json")
                        check(pending.isFile)
                        val frames = org.json.JSONArray(CreatorHeroArchive.captureOriginalOrder(app))
                        check(frames.length() == 1)
                        check(frames.getJSONObject(0).getString("sha256") == digest(incomingFrame))
                        val marker = File(app.cacheDir, "ci-native-creator-interruption-ready")
                        check(!marker.exists())
                        marker.outputStream().use { out ->
                            out.write(listOf(android.os.Process.myPid().toString(),
                                reservedCheckpoint.transactionId, reservedCheckpoint.sourceSha256,
                                reservedCheckpoint.escrowSha256, digest(originalAudio),
                                digest(originalFrame)).joinToString("\n").toByteArray(Charsets.UTF_8))
                            out.fd.sync()
                        }
                        android.util.Log.i("BacklotCiInterruption",
                            "READY_NATIVE_CREATOR_PID=" + android.os.Process.myPid())
                        Thread.sleep(180_000L)
                        error("CI must force-stop after Creator images committed before native marker clear")
                    }
                }
            val creator = V357UnifiedCreatorForwardStage(app, nativeCreatorObserver)
                .executeInternalOnly(true, pass)
            assertEquals(V344UnifiedRestoreStep.CREATOR_WRITTEN, creator.checkpointReached)
            assertEquals(1, creator.restoredCreatorProjects)
            assertFalse(creator.combinedRestoreComplete)
            assertEquals(V344UnifiedRestoreStep.CREATOR_WRITTEN, journal.requireCheckpointReadOnly().step)
            if (InstrumentationRegistry.getArguments().getString("ciInterruptAfterCreator") == "true") {
                // Deliberately remain alive at the REAL durable inter-domain checkpoint.
                // Only the offline CI shell may force-stop this disposable process.
                val marker = File(app.cacheDir, "ci-combined-interruption-ready")
                check(!marker.exists())
                marker.outputStream().use { out ->
                    out.write(android.os.Process.myPid().toString().toByteArray(Charsets.UTF_8))
                    out.fd.sync()
                }
                android.util.Log.i("BacklotCiInterruption",
                    "READY_CREATOR_WRITTEN_PID=" + android.os.Process.myPid())
                kotlinx.coroutines.delay(180_000L)
                error("CI must force-stop the live process before Personal restoration")
            }
            val interruptNative = InstrumentationRegistry.getArguments()
                .getString("ciInterruptNativePersonal") == "true"
            val observer: (suspend (Phase1V2RestoreStep) -> Unit)? =
                if (!interruptNative) null else { step ->
                    if (step == Phase1V2RestoreStep.BEFORE_PERSONAL) {
                        val native = V360UnifiedPersonalV2RecoveryInspector(app)
                            .inspectReadOnly() as V360UnifiedPersonalV2RecoveryInspector.Assessment.NativeV2Active
                        val cp = journal.requireCheckpointReadOnly()
                        check(cp.step == V344UnifiedRestoreStep.BEFORE_PERSONAL)
                        check(native.checkpoint == Phase1V2RestoreStep.BEFORE_PERSONAL)
                        check(reminders.load().map { it.id }.toSet() ==
                            setOf(originalReminder.id, incomingReminder.id))
                        check(habits.load().map { it.id } == listOf(originalHabit.id))
                        val marker = File(app.cacheDir, "ci-native-personal-interruption-ready")
                        check(!marker.exists())
                        marker.outputStream().use { out ->
                            out.write(listOf(android.os.Process.myPid().toString(),
                                cp.transactionId, native.v2TransactionId,
                                cp.sourceSha256, cp.escrowSha256).joinToString("\n")
                                .toByteArray(Charsets.UTF_8))
                            out.fd.sync()
                        }
                        android.util.Log.i("BacklotCiInterruption",
                            "READY_NATIVE_PERSONAL_PID=" + android.os.Process.myPid())
                        kotlinx.coroutines.delay(180_000L)
                        error("CI must force-stop after native write and before WRITTEN checkpoint")
                    }
                }
            val personal = V358UnifiedPersonalForwardStage(app, observer)
                .executeInternalOnly(pass, true, true)
            assertEquals(V344UnifiedRestoreStep.PERSONAL_WRITTEN, personal.checkpointReached)
            assertTrue(personal.personalJournalArchived)
            assertFalse(personal.combinedRestoreComplete)
            verifyCreatorMedia(false)
            if (InstrumentationRegistry.getArguments().getString("ciReverseAfterPersonal") == "true") {
                val originalCheckpoint = journal.requireCheckpointReadOnly()
                val recoveryProof = V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
                V347OwnerRecoveryDecisionJournal(app).recordChoice(
                    recoveryProof, V347OwnerRecoveryChoice.REQUEST_REVERSE_ORIGINAL, true,
                )
                val reversePersonal = V375UnifiedPersonalOriginalRollbackExecutor(app)
                val reverseCreator = V368UnifiedCreatorNativeReverseStage(app)
                // Creator must not reverse while imported Personal records are still installed.
                assertTrue(runCatching {
                    reverseCreator.restoreBothOriginalFromCommittedCreatorInternalOnly(true, pass)
                }.isFailure)
                assertTrue(runCatching {
                    reversePersonal.restorePersonalOriginalInternalOnly(false, pass)
                }.isFailure)
                val inverse = reversePersonal.restorePersonalOriginalInternalOnly(true, pass)
                assertEquals(originalCheckpoint.transactionId, inverse.transactionId)
                assertEquals(Phase1V2ReverseStep.ORIGINAL_RECORDS_VERIFIED, inverse.reverseStage)
                assertEquals(1, inverse.reversedReminderCount)
                assertEquals(1, inverse.reversedHabitCount)
                assertEquals(1, inverse.reversedSpaceCount)
                assertEquals(1, inverse.importedPhotoRowsRemoved)
                assertTrue(inverse.importedJpegFilesPreserved)
                assertFalse(inverse.mayReleaseH4OrEscrow)
                // Regression: unchanged, previously absent legacy collection
                // must have a readable empty primary AND matching last-good.
                val legacy = V297ChallengeStore(app)
                assertEquals(V297ChallengeCodec.encode(emptyList()), legacy.exportJson())
                assertEquals(emptyList<V297Challenge>(), legacy.validatedPreviousRevision())
                val groups = V298ReminderGroupStore(app)
                assertEquals(emptyList<V298ReminderGroup>(), groups.load())
                assertEquals(emptyList<V298ReminderGroup>(), groups.validatedPreviousRevision())
                assertEquals(habits.load(), habits.validatedPreviousRevision())
                assertEquals(reminders.load(), reminders.validatedPreviousRevision())
                val creatorInverse = reverseCreator
                    .restoreBothOriginalFromCommittedCreatorInternalOnly(true, pass)
                assertEquals(originalCheckpoint.transactionId, creatorInverse.transactionId)
                assertEquals(originalCheckpoint.creatorOriginalSha256, creatorInverse.originalCreatorFingerprint)
                assertEquals(originalCheckpoint.personalOriginalSha256, creatorInverse.originalPersonalFingerprint)
                assertTrue(creatorInverse.bothOriginalsVerified)
                assertFalse(creatorInverse.mayReleaseH4OrEscrow)
                if (withCreatorMedia) {
                    // A retained incoming copy is permitted only by its
                    // authenticated bytes; an unrelated copy must still block.
                    val retainedTarget = requireNotNull(voiceRoot.listFiles()).filter {
                        it.isFile && it.readBytes().contentEquals(incomingAudio)
                    }
                    assertTrue(retainedTarget.isNotEmpty())
                    val unknown = File(voiceRoot, "ci-unknown-retained-copy.m4a")
                    check(!unknown.exists())
                    unknown.writeBytes("ci-unapproved-media".toByteArray())
                    try {
                        val denied = runCatching {
                            V377UnifiedFinalVerification(app).inspectOwnerApproved(true, pass)
                        }
                        assertTrue(denied.isFailure)
                        assertTrue(denied.exceptionOrNull()?.message.orEmpty().contains("Unknown, altered or partial Voice Idea copy"))
                        assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
                        assertArrayEquals("ci-unapproved-media".toByteArray(), unknown.readBytes())
                    } finally { check(unknown.delete()) }
                }
                val originalVerified = V377UnifiedFinalVerification(app).inspectOwnerApproved(true, pass)
                assertEquals(V377VerifiedOwnerOutcome.ORIGINAL_RESTORED, originalVerified.outcome)
                if (withCreatorMedia) {
                    assertEquals(1, originalVerified.voiceIdeaCount)
                    assertEquals(1, originalVerified.bestFrameCount)
                    verifyCreatorMedia(true)
                }
                assertEquals(originalVerified.expectedCreatorRecordSha256, originalVerified.liveCreatorRecordSha256)
                assertEquals(originalVerified.expectedPersonalSha256, originalVerified.livePersonalSha256)
                assertEquals(inverse.originalPersonalDigest, originalVerified.expectedPersonalSha256)
                assertEquals(inverse.originalPersonalDigest, originalVerified.livePersonalSha256)
                assertEquals(originalCheckpoint.personalOriginalSha256, creatorInverse.originalPersonalFingerprint)
                assertEquals(1, originalVerified.preservedImportedJpegFiles)
                assertArrayEquals(jpeg, File(app.filesDir,
                    "backlot-personal-space-photos/$spaceId/${photo.fileName}").readBytes())
                assertEquals(originalCheckpoint, journal.requireCheckpointReadOnly())
                assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
                assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(app))
                assertTrue(runCatching { tasks.mutate { emptyList() } }.isFailure)
                if (InstrumentationRegistry.getArguments().getString("ciFinalizeOriginal") == "true") {
                    // Original outcome is bound to the EXACT existing H4
                    // checkpoint; never advance forward-only markers.
                    val verifier = V377UnifiedFinalVerification(app)
                    val release = V379UnifiedReleaseCoordinator(app)
                    assertTrue(runCatching {
                        release.releaseOwnerVerifiedInternalOnly(true, pass)
                    }.isFailure)
                    assertTrue(runCatching {
                        verifier.recordVerifiedOwnerOutcomeInternalOnly(false, pass)
                    }.isFailure)
                    val receipt = verifier.recordVerifiedOwnerOutcomeInternalOnly(true, pass)
                    assertEquals(originalVerified, receipt)
                    assertEquals(receipt, V378UnifiedVerifiedEvidenceJournal(app).inspect())
                    assertEquals(originalCheckpoint, journal.requireCheckpointReadOnly())
                    assertTrue(runCatching {
                        release.releaseOwnerVerifiedInternalOnly(false, pass)
                    }.isFailure)
                    assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
                    val finalized = release.releaseOwnerVerifiedInternalOnly(true, pass)
                    assertEquals(V377VerifiedOwnerOutcome.ORIGINAL_RESTORED, finalized.outcome)
                    assertEquals(originalCheckpoint.transactionId, finalized.transactionId)
                    assertTrue(finalized.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal)
                    assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                    val history = File(app.filesDir,
                        "backlot-unified-retained-recovery-history-v1/${originalCheckpoint.transactionId}")
                    fun retainedSha(relative: String): String {
                        val file = File(history, relative)
                        assertTrue(file.isFile)
                        return MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                            .joinToString("") { "%02x".format(it) }
                    }
                    val oldZip = "backlot-unified-owner-recovery-escrow-v1/original-owner-encrypted-unified.zip"
                    val selectedZip = "backlot-unified-owner-restore-preparation-v1/incoming-unified-encrypted.zip"
                    assertEquals(originalCheckpoint.escrowSha256, retainedSha(oldZip))
                    assertEquals(originalCheckpoint.sourceSha256, retainedSha(selectedZip))
                    assertTrue(File(history, V344UnifiedRestoreJournal.ROOT_NAME).isDirectory)
                    assertTrue(File(history, "backlot-unified-owner-recovery-decision-v1/owner-choice.json").isFile)
                    assertTrue(File(history, "backlot-unified-creator-original-inverse-v1/original-witness.json").isFile)
                    assertTrue(File(history, "backlot-unified-personal-v2-reverse-actions-v1").isDirectory)
                    assertEquals(listOf(originalProject.id), tasks.load().map { it.id })
                    assertEquals(listOf(originalReminder.id), reminders.load().map { it.id })
                    assertEquals(listOf(originalHabit.id), habits.load().map { it.id })
                    assertEquals(originalDone, habits.load().single().confirmations.values.single())
                    assertEquals(originalWeekly, weekly.exportJson())
                    verifyCreatorMedia(true)
                    assertArrayEquals(jpeg, File(app.filesDir,
                        "backlot-personal-space-photos/$spaceId/${photo.fileName}").readBytes())
                    val repeated = release.releaseOwnerVerifiedInternalOnly(true, pass)
                    assertEquals(finalized.transactionId, repeated.transactionId)
                    assertEquals(finalized.outcome, repeated.outcome)
                    assertEquals(originalCheckpoint.escrowSha256, retainedSha(oldZip))
                    assertEquals(originalCheckpoint.sourceSha256, retainedSha(selectedZip))
                }
                return@runBlocking
            }
            val proof = V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
            V347OwnerRecoveryDecisionJournal(app).recordChoice(
                proof, V347OwnerRecoveryChoice.REQUEST_FORWARD_TARGET, true,
            )
            val verified = V377UnifiedFinalVerification(app).inspectOwnerApproved(true, pass)
            assertEquals(V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED, verified.outcome)
            if (withCreatorMedia) {
                assertEquals(1, verified.voiceIdeaCount)
                assertEquals(1, verified.bestFrameCount)
                verifyCreatorMedia(false)
            }
            assertEquals(verified.expectedCreatorRecordSha256, verified.liveCreatorRecordSha256)
            assertEquals(verified.expectedPersonalSha256, verified.livePersonalSha256)
            assertTrue(verified.archivedNativePersonalVerified)
            assertEquals(1, verified.selectedPhotoCount)
            assertFalse(verified.mayReleaseJournal)
            val checkpoint = journal.requireCheckpointReadOnly()
            assertEquals(V344UnifiedRestoreStep.PERSONAL_WRITTEN, checkpoint.step)
            assertEquals(original.rollbackSha256, checkpoint.escrowSha256)
            assertTrue(File(app.filesDir, "backlot-unified-owner-recovery-escrow-v1/original-owner-encrypted-unified.zip").isFile)
            assertArrayEquals(jpeg, File(app.filesDir,
                "backlot-personal-space-photos/$spaceId/${photo.fileName}").readBytes())
            assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
            assertTrue(runCatching { tasks.mutate { emptyList() } }.isFailure)

            // Test-only orchestration: never advance a synthetic checkpoint
            // without re-authenticating the actual installed outcome. The
            // production UI remains disabled. Separate consent is required.
            val verifier = V377UnifiedFinalVerification(app)
            val releaser = V379UnifiedReleaseCoordinator(app)
            assertTrue(runCatching {
                releaser.releaseOwnerVerifiedInternalOnly(true, pass)
            }.isFailure) // no durable outcome receipt
            var current = checkpoint
            for (next in listOf(V344UnifiedRestoreStep.VERIFYING_BOTH,
                V344UnifiedRestoreStep.BOTH_VERIFIED)) {
                val before = verifier.inspectOwnerApproved(true, pass)
                assertEquals(verified.expectedCreatorRecordSha256, before.liveCreatorRecordSha256)
                assertEquals(verified.expectedPersonalSha256, before.livePersonalSha256)
                val expected = current
                current = StabilizationPersonalMutationGate.withCombinedFinalCheckpointFence(app, expected, next) {
                    CreatorDataGate.withCombinedFinalCheckpointFence(app, expected, next) {
                        journal.checkpoint(expected, next,
                            maxOf(System.currentTimeMillis(), expected.updatedAtMillis + 1))
                    }
                }
                val after = verifier.inspectOwnerApproved(true, pass)
                assertEquals(verified.expectedCreatorRecordSha256, after.liveCreatorRecordSha256)
                assertEquals(verified.expectedPersonalSha256, after.livePersonalSha256)
                assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
            }
            val receipt = verifier.recordVerifiedOwnerOutcomeInternalOnly(true, pass)
            assertEquals(V344UnifiedRestoreStep.BOTH_VERIFIED, current.step)
            assertEquals(receipt, V378UnifiedVerifiedEvidenceJournal(app).inspect())
            assertTrue(runCatching {
                releaser.releaseOwnerVerifiedInternalOnly(false, pass)
            }.isFailure)
            assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
            val released = releaser.releaseOwnerVerifiedInternalOnly(true, pass)
            assertTrue(released.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal)
            assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
            val history = File(app.filesDir,
                "backlot-unified-retained-recovery-history-v1/${checkpoint.transactionId}")
            fun digest(file: File): String {
                assertTrue(file.isFile)
                return MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                    .joinToString("") { "%02x".format(it) }
            }
            val originalFile = File(history,
                "backlot-unified-owner-recovery-escrow-v1/original-owner-encrypted-unified.zip")
            val targetFile = File(history,
                "backlot-unified-owner-restore-preparation-v1/incoming-unified-encrypted.zip")
            assertEquals(checkpoint.escrowSha256, digest(originalFile))
            assertEquals(checkpoint.sourceSha256, digest(targetFile))
            assertTrue(File(history, V344UnifiedRestoreJournal.ROOT_NAME).isDirectory)
            assertTrue(File(history, "backlot-unified-owner-recovery-decision-v1/owner-choice.json").isFile)
            assertEquals(listOf(incomingProject.id), tasks.load().map { it.id })
            verifyCreatorMedia(false)
            assertEquals(setOf(originalReminder.id, incomingReminder.id),
                reminders.load().map { it.id }.toSet())
            assertEquals(originalDone, habits.load().single { it.id == originalHabit.id }.confirmations.values.single())
            assertEquals(incomingDone, habits.load().single { it.id == incomingHabit.id }.confirmations.values.single())
            assertArrayEquals(jpeg, File(app.filesDir,
                "backlot-personal-space-photos/$spaceId/${photo.fileName}").readBytes())
            // Idempotent release must not repeat data restoration.
            val repeated = releaser.releaseOwnerVerifiedInternalOnly(true, pass)
            assertEquals(released.transactionId, repeated.transactionId)
            assertEquals(checkpoint.escrowSha256, digest(originalFile))
            assertEquals(checkpoint.sourceSha256, digest(targetFile))
        } finally {
            pass.fill('\u0000')
            secondPass.fill('\u0000')
            // Only the synthetic input files; NEVER delete retained recovery evidence.
            sourceDir.deleteRecursively()
        }
    }

    /** Separate instrumentation invocation, no pm clear: real process death at CREATOR_WRITTEN. */
    @Test fun reverseNativeCreatorAfterExternallyForcedProcessDeath() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        CreatorDataGate.installUnifiedRecoveryFence(app)
        val recorded = File(app.cacheDir, "ci-native-creator-interruption-ready").readLines()
        assertEquals(6, recorded.size)
        assertNotEquals(recorded[0].toInt(), android.os.Process.myPid())
        val pass = "ci-combined-forward-only-2026".toCharArray()
        try {
            val journal = V344UnifiedRestoreJournal(app)
            val cp = journal.requireCheckpointReadOnly()
            assertEquals(V344UnifiedRestoreStep.BEFORE_CREATOR, cp.step)
            assertEquals(recorded[1], cp.transactionId)
            assertEquals(recorded[2], cp.sourceSha256)
            assertEquals(recorded[3], cp.escrowSha256)
            val native = V364UnifiedCreatorPendingRecoveryProof(app).inspectReadOnly()
                as V364UnifiedCreatorPendingRecoveryProof.Assessment.BoundOriginal
            assertEquals(cp.creatorOriginalSha256, native.originalCreatorFingerprint)
            assertEquals(cp.transactionId, native.combinedTransactionId)
            assertEquals(1, native.verifiedOriginalBestFrameCount)
            assertTrue(File(app.filesDir, "creator_restore_recovery_v181/pending.json").isFile)
            assertEquals(listOf("ci-combined-incoming-project"), TaskStore(app).load().map { it.id })
            assertEquals(listOf("ci-combined-original-reminder"), PersonalReminderStore(app).load().map { it.id })
            assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(app))
            assertTrue(runCatching { TaskStore(app).mutate { emptyList() } }.isFailure)
            val routed = InstrumentationRegistry.getArguments().getString("ciOwnerRecoveryRoute") == "true"
            val flow = V392OwnerRestoreFlow(app)
            val verified = if (routed) {
                assertTrue(runCatching {
                    flow.recoverInterrupted(cp, pass,
                        V392OwnerRestoreFlow.RecoveryDirection.RESTORE_ORIGINAL, false)
                }.isFailure)
                assertTrue(runCatching {
                    flow.recoverInterrupted(cp, pass,
                        V392OwnerRestoreFlow.RecoveryDirection.CONTINUE_SELECTED, true,
                        V392OwnerRestoreFlow.Consent(true, true, true, true))
                }.isFailure)
                assertEquals(cp, journal.requireCheckpointReadOnly())
                flow.recoverInterrupted(cp, pass,
                    V392OwnerRestoreFlow.RecoveryDirection.RESTORE_ORIGINAL, true)
            } else {
                val proof = V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
                V347OwnerRecoveryDecisionJournal(app).recordChoice(
                    proof, V347OwnerRecoveryChoice.REQUEST_REVERSE_ORIGINAL, true,
                )
                val reverse = V368UnifiedCreatorNativeReverseStage(app)
                assertTrue(runCatching {
                    reverse.restoreBothOriginalBeforePersonalWritesInternalOnly(false, pass)
                }.isFailure)
                val restored = reverse.restoreBothOriginalBeforePersonalWritesInternalOnly(true, pass)
                assertEquals(cp.transactionId, restored.transactionId)
                assertEquals(cp.creatorOriginalSha256, restored.originalCreatorFingerprint)
                assertEquals(cp.personalOriginalSha256, restored.originalPersonalFingerprint)
                assertTrue(restored.nativeCreatorRewound)
                assertEquals(1, restored.originalVoiceCount)
                assertEquals(1, restored.originalBestFrames)
                assertFalse(File(app.filesDir, "creator_restore_recovery_v181/pending.json").exists())
                V377UnifiedFinalVerification(app).inspectOwnerApproved(true, pass)
            }
            assertFalse(File(app.filesDir, "creator_restore_recovery_v181/pending.json").exists())
            assertEquals(V377VerifiedOwnerOutcome.ORIGINAL_RESTORED, verified.outcome)
            assertEquals(verified.expectedCreatorRecordSha256, verified.liveCreatorRecordSha256)
            assertEquals(verified.expectedPersonalSha256, verified.livePersonalSha256)
            assertEquals(1, verified.voiceIdeaCount)
            assertEquals(1, verified.bestFrameCount)
            assertEquals(cp, journal.requireCheckpointReadOnly())
            val receipt = if (routed) V378UnifiedVerifiedEvidenceJournal(app).inspect()
                else V377UnifiedFinalVerification(app).recordVerifiedOwnerOutcomeInternalOnly(true, pass)
            assertEquals(verified, receipt)
            val finalized = if (routed) {
                assertTrue(runCatching { flow.finalizeVerified(cp.transactionId, pass, false) }.isFailure)
                flow.finalizeVerified(cp.transactionId, pass, true)
            } else V379UnifiedReleaseCoordinator(app).releaseOwnerVerifiedInternalOnly(true, pass)
            assertEquals(V377VerifiedOwnerOutcome.ORIGINAL_RESTORED, finalized.outcome)
            assertTrue(finalized.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal)
            assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
            assertEquals(listOf("ci-combined-original-project"), TaskStore(app).load().map { it.id })
            assertEquals(listOf("ci-combined-original-reminder"), PersonalReminderStore(app).load().map { it.id })
            val voice = IdeaVaultStore(app).load().single()
            assertEquals("ci-original-voice", voice.id)
            fun digest(file: File) = MessageDigest.getInstance("SHA-256").digest(file.readBytes())
                .joinToString("") { "%02x".format(it) }
            assertEquals(recorded[4], digest(File(voice.audioLocalPath)))
            val frame = org.json.JSONArray(CreatorHeroArchive.captureOriginalOrder(app)).getJSONObject(0)
            assertEquals(recorded[5], frame.getString("sha256"))
            assertEquals(recorded[5], digest(File(app.filesDir, "best_frames_original/" + frame.getString("name"))))
            val history = File(app.filesDir, "backlot-unified-retained-recovery-history-v1/" + cp.transactionId)
            assertEquals(cp.escrowSha256, digest(File(history,
                "backlot-unified-owner-recovery-escrow-v1/original-owner-encrypted-unified.zip")))
            assertEquals(cp.sourceSha256, digest(File(history,
                "backlot-unified-owner-restore-preparation-v1/incoming-unified-encrypted.zip")))
        } finally { pass.fill('\u0000') }
    }

    @Test fun resumeNativePersonalAfterExternallyForcedProcessDeath() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        CreatorDataGate.installUnifiedRecoveryFence(app)
        val marker = File(app.cacheDir, "ci-native-personal-interruption-ready")
        val recorded = marker.readLines()
        assertEquals(5, recorded.size)
        assertNotEquals(recorded[0].toInt(), android.os.Process.myPid())
        val pass = "ci-combined-forward-only-2026".toCharArray()
        try {
            val journal = V344UnifiedRestoreJournal(app)
            val cp = journal.requireCheckpointReadOnly()
            assertEquals(V344UnifiedRestoreStep.BEFORE_PERSONAL, cp.step)
            assertEquals(recorded[1], cp.transactionId)
            assertEquals(recorded[3], cp.sourceSha256)
            assertEquals(recorded[4], cp.escrowSha256)
            val native = V360UnifiedPersonalV2RecoveryInspector(app).inspectReadOnly()
                as V360UnifiedPersonalV2RecoveryInspector.Assessment.NativeV2Active
            assertEquals(recorded[2], native.v2TransactionId)
            assertEquals(Phase1V2RestoreStep.BEFORE_PERSONAL, native.checkpoint)
            assertEquals(setOf("ci-combined-original-reminder", "ci-combined-incoming-reminder"),
                PersonalReminderStore(app).load().map { it.id }.toSet())
            assertEquals(listOf("ci-combined-original-habit"),
                Phase1HabitStore(app).load().map { it.id })
            assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(app))
            assertTrue(runCatching { TaskStore(app).mutate { emptyList() } }.isFailure)
            assertTrue(runCatching {
                V362UnifiedActivePersonalResume(app).ownerApproveInternalOnly(pass, false)
            }.isFailure)
            if (InstrumentationRegistry.getArguments().getString("ciOwnerRecoveryRoute") == "true") {
                val flow = V392OwnerRestoreFlow(app)
                val consent = V392OwnerRestoreFlow.Consent(true, true, true, true)
                assertTrue(runCatching {
                    flow.recoverInterrupted(cp, pass,
                        V392OwnerRestoreFlow.RecoveryDirection.CONTINUE_SELECTED, true,
                        consent.copy(personalAdditions = false))
                }.isFailure)
                assertEquals(cp, journal.requireCheckpointReadOnly())
                val verified = flow.recoverInterrupted(cp, pass,
                    V392OwnerRestoreFlow.RecoveryDirection.CONTINUE_SELECTED, true, consent)
                assertEquals(cp.transactionId, verified.transactionId)
                assertEquals(V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED, verified.outcome)
                assertEquals(verified.expectedCreatorRecordSha256, verified.liveCreatorRecordSha256)
                assertEquals(verified.expectedPersonalSha256, verified.livePersonalSha256)
                assertTrue(verified.archivedNativePersonalVerified)
                assertEquals(1, verified.selectedPhotoCount)
                assertEquals(V344UnifiedRestoreStep.BOTH_VERIFIED, journal.requireCheckpointReadOnly().step)
                assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
                val finalized = flow.finalizeVerified(cp.transactionId, pass, true)
                assertTrue(finalized.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal)
                assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
                return@runBlocking
            }
            V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
            val resumed = V362UnifiedActivePersonalResume(app).ownerApproveInternalOnly(pass, true)
            assertEquals(cp.transactionId, resumed.combinedTransactionId)
            assertEquals(native.v2TransactionId, resumed.nativeTransactionId)
            assertEquals(V344UnifiedRestoreStep.PERSONAL_WRITTEN, resumed.stage)
            assertFalse(resumed.combinedRestoreComplete)
            val proof = V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
            V347OwnerRecoveryDecisionJournal(app).recordChoice(
                proof, V347OwnerRecoveryChoice.REQUEST_FORWARD_TARGET, true,
            )
            val verified = V377UnifiedFinalVerification(app).inspectOwnerApproved(true, pass)
            assertEquals(V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED, verified.outcome)
            assertEquals(verified.expectedCreatorRecordSha256, verified.liveCreatorRecordSha256)
            assertEquals(resumed.installedPersonalDigest, verified.livePersonalSha256)
            assertTrue(verified.archivedNativePersonalVerified)
            assertEquals(1, verified.selectedPhotoCount)
            assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
            assertEquals(cp.transactionId, journal.requireCheckpointReadOnly().transactionId)
        } finally { pass.fill('\u0000') }
    }

    @Test fun resumeAfterExternallyForcedProcessDeath() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        CreatorDataGate.installUnifiedRecoveryFence(app)
        val marker = File(app.cacheDir, "ci-combined-interruption-ready")
        check(marker.isFile)
        val previousPid = marker.readText().trim().toInt()
        check(previousPid > 0 && previousPid != android.os.Process.myPid()) {
            "Fresh process required; cannot certify an in-process simulation"
        }
        val pass = "ci-combined-forward-only-2026".toCharArray()
        try {
            val journal = V344UnifiedRestoreJournal(app)
            val cp = journal.requireCheckpointReadOnly()
            assertEquals(V344UnifiedRestoreStep.CREATOR_WRITTEN, cp.step)
            assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(app))
            val tasks = TaskStore(app)
            val reminders = PersonalReminderStore(app)
            assertTrue(runCatching { tasks.mutate { emptyList() } }.isFailure)
            assertTrue(runCatching { reminders.create(PersonalReminder(
                id = "ci-interruption-forbidden", title = "Must not write",
                startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            )) }.isFailure)
            // Authenticate retained sources in the NEW process before proceeding.
            V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
            val restored = V358UnifiedPersonalForwardStage(app).executeInternalOnly(pass, true, true)
            assertEquals(V344UnifiedRestoreStep.PERSONAL_WRITTEN, restored.checkpointReached)
            assertTrue(restored.personalJournalArchived)
            val proof = V346UnifiedInterruptedRecoveryReview(app).inspect(true, pass)
            V347OwnerRecoveryDecisionJournal(app).recordChoice(
                proof, V347OwnerRecoveryChoice.REQUEST_FORWARD_TARGET, true,
            )
            val verified = V377UnifiedFinalVerification(app).inspectOwnerApproved(true, pass)
            assertEquals(V377VerifiedOwnerOutcome.SELECTED_TARGET_RESTORED, verified.outcome)
            assertEquals(verified.expectedCreatorRecordSha256, verified.liveCreatorRecordSha256)
            assertEquals(verified.expectedPersonalSha256, verified.livePersonalSha256)
            assertTrue(verified.archivedNativePersonalVerified)
            assertEquals(1, verified.selectedPhotoCount)
            val after = journal.requireCheckpointReadOnly()
            assertEquals(cp.transactionId, after.transactionId)
            assertEquals(cp.sourceSha256, after.sourceSha256)
            assertEquals(cp.escrowSha256, after.escrowSha256)
            assertEquals(V344UnifiedRestoreStep.PERSONAL_WRITTEN, after.step)
            assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
        } finally {
            pass.fill('\u0000')
        }
    }
}
