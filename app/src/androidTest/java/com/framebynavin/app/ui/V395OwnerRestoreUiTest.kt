package com.framebynavin.app.ui

import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.*
import com.framebynavin.app.personal.*
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Actual Lab privacy screen + existing restore controller, disposable offline CI only.
 * The retained source is seeded through real authenticated preparation so this
 * does not pretend to automate the Android system document picker.
 */
@RunWith(AndroidJUnit4::class)
class V395OwnerRestoreUiTest {
    @get:Rule val rule = createAndroidComposeRule<V269DataPrivacyActivity>()
    private val app get() = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
    private val password = "ci-v395-restore-passphrase"
    private val originalId = "ci-v395-original"
    private val selectedId = "ci-v395-selected"

    private fun seedPrepared() = runBlocking {
        HardeningTestEnvironment.requireCiEmulator()
        check(app.packageName == "com.framebynavin.app.lab")
        val tasks = TaskStore(app)
        val reminders = PersonalReminderStore(app)
        val habits = Phase1HabitStore(app)
        check(tasks.load().isEmpty() && reminders.load().isEmpty() && habits.load().isEmpty())
        check(!V382RecoveryEvidenceGuard.blocksNewOperations(app))
        val selected = CreatorTask(id = selectedId, title = "Selected CI project",
            platform = "YouTube", contentType = "Long-form", dueLabel = "Tomorrow")
        tasks.mutate { listOf(selected) }
        reminders.create(PersonalReminder(
            id = "ci-v395-reminder", title = "Synthetic reading",
            startDate = LocalDate.of(2027, 1, 1), time = LocalTime.of(10, 0),
            createdAtMillis = 100L, updatedAtMillis = 100L))
        habits.create(Phase1HabitChallenge(
            id = "ci-v395-habit", activity = "Read screenplay",
            startDate = LocalDate.of(2026, 11, 7), zoneId = "Asia/Kolkata")
            .confirmToday(Instant.parse("2026-11-07T04:00:00Z")))
        val file = File.createTempFile("ci-v395-source-", ".zip", app.cacheDir)
        val pass = password.toCharArray()
        try {
            file.outputStream().buffered().use { V341UnifiedBackupManager(app).export(pass, it) }
            tasks.mutate { listOf(selected.copy(id = originalId, title = "Original CI project")) }
            file.inputStream().buffered().use {
                V342UnifiedRestorePreparationStore(app).prepare(it, pass, ownerRequested = true)
            }
        } finally {
            pass.fill('\u0000')
            file.delete() // only synthetic external input; retained copy is independent
        }
    }

    private fun waitTag(tag: String) {
        rule.waitUntil(timeoutMillis = 180_000L) {
            rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun tap(tag: String) {
        rule.waitUntil(timeoutMillis = 180_000L) {
            rule.onAllNodes(hasTestTag(tag) and isEnabled()).fetchSemanticsNodes().isNotEmpty()
        }
        rule.onNodeWithTag(tag).performScrollTo().assertIsEnabled().performClick()
    }

    private fun approve(tag: String, consent: Boolean = false, secret: String = password) {
        tap(tag)
        waitTag("v395-password")
        rule.onNodeWithTag("v395-confirm").assertIsNotEnabled()
        rule.onNodeWithTag("v395-password").performTextInput(secret)
        if (consent) {
            rule.onNodeWithTag("v395-confirm").assertIsNotEnabled()
            repeat(4) { i ->
                rule.onNodeWithTag("v395-consent-$i").performScrollTo().performClick()
            }
        }
        rule.onNodeWithTag("v395-confirm").assertIsEnabled().performClick()
    }

    private fun prepareInUi() {
        seedPrepared()
        tap("v395-refresh")
        approve("v395-review-retained")
        waitTag("v395-reviewed")
        assertEquals(listOf(originalId), runBlocking { TaskStore(app).load().map { it.id } })
        approve("v395-reserve", consent = true)
        waitTag("v395-execute")
        assertEquals(V344UnifiedRestoreStep.PREPARED_NO_WRITES,
            runBlocking { V344UnifiedRestoreJournal(app).requireCheckpointReadOnly().step })
        assertEquals(listOf(originalId), runBlocking { TaskStore(app).load().map { it.id } })
    }

    @Test fun authenticatedReviewConsentExecuteAndFinalize() {
        prepareInUi()
        approve("v395-execute", consent = true)
        waitTag("v395-finalize")
        assertTrue(V344UnifiedRestoreJournal.hasPendingFor(app))
        approve("v395-finalize")
        rule.waitUntil(timeoutMillis = 180_000L) {
            val release = runCatching { V379UnifiedReleaseJournal(app).inspect() }.getOrNull()
            release != null && release.step.ordinal >= V379ReleaseStep.H4_ARCHIVED.ordinal &&
                !V344UnifiedRestoreJournal.hasPendingFor(app)
        }
        assertEquals(listOf(selectedId), runBlocking { TaskStore(app).load().map { it.id } })
        assertEquals(listOf("ci-v395-reminder"), runBlocking { PersonalReminderStore(app).load().map { it.id } })
        assertEquals(1, runBlocking { Phase1HabitStore(app).load().size })
    }

    @Test fun cancelBeforeWritesAndExplicitDiscardPreservesLiveData() {
        prepareInUi()
        approve("v395-cancel")
        waitTag("v395-discard")
        assertFalse(V344UnifiedRestoreJournal.hasPendingFor(app))
        assertTrue(V382RecoveryEvidenceGuard.blocksNewOperations(app))
        tap("v395-discard")
        rule.onNodeWithTag("v395-confirm").assertIsEnabled().performClick()
        waitTag("v395-select")
        assertFalse(V382RecoveryEvidenceGuard.blocksNewOperations(app))
        assertEquals(listOf(originalId), runBlocking { TaskStore(app).load().map { it.id } })
        assertEquals(listOf("ci-v395-reminder"), runBlocking { PersonalReminderStore(app).load().map { it.id } })
    }
}
