package com.framebynavin.app.ui

import android.content.Intent
import android.graphics.Bitmap
import android.provider.Settings
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.inspector.WindowInspector
import androidx.compose.ui.window.DialogWindowProvider
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.*
import androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry
import androidx.test.runner.lifecycle.Stage
import com.framebynavin.app.data.CreatorTask
import com.framebynavin.app.data.CreatorStageWorkPolicy
import com.framebynavin.app.data.PreparationDeskPolicy
import com.framebynavin.app.data.CreatorPublishWorkflow
import com.framebynavin.app.data.CreatorDeliverableStatus
import com.framebynavin.app.data.CreatorPublicationEventKind
import com.framebynavin.app.data.IdeaVaultStore
import com.framebynavin.app.data.IdeaStatus
import com.framebynavin.app.data.TaskStore
import com.framebynavin.app.data.ProjectAttentionPlan
import com.framebynavin.app.data.ContentArchetypeRegistry
import kotlinx.coroutines.runBlocking
import java.io.File
import java.util.UUID
import org.junit.Assert.assertFalse
import com.framebynavin.app.MainActivity
import com.framebynavin.app.data.CreatorModeRegistry
import com.framebynavin.app.data.CreatorPlatformRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.data.CreatorOsSettingsStore
import com.framebynavin.app.widget.CreatorWidgetContract
import com.framebynavin.app.personal.PersonalDeliveryContract
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * P10J actual MainActivity / actual Compose screens, using a fresh disposable
 * CI emulator profile. Never authenticates a cloud identity or writes hosted QA
 * data. CI script pm-clears only the emulator package before this sole test.
 *
 * One journey: account choice > companion > five-page creator setup > Home
 * > reminder hub > Personal > Creator, guarding against the old onboarding loop.
 *
 * This tests one Android 15 emulator, NOT physical-phone or all permission states.
 */
class P10JRealFirstRunNavigationUiTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun awaitTag(tag: String, timeoutMs: Long = 90_000L) {
        rule.waitUntil(timeoutMs) {
            // Compose Surface/onClick may merge test tags into a parent, so
            // also inspect the unmerged semantics tree before timing out.
            rule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithTag(tag, useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitHomeReminderHub() {
        rule.waitUntil(60_000L) {
            // The user-visible "REMINDER HUB" text is the product contract;
            // the v219 test tag has intermittently vanished in merged semantics
            // on Android 15 even when the actual Home card is visible.
            rule.onAllNodesWithText(
                "REMINDER HUB", useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithTag(
                    "v219-reminder-home-entry", useUnmergedTree = true
                ).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun openHomeReminderHub() {
        if (rule.onAllNodesWithTag(
                "v219-reminder-home-entry", useUnmergedTree = true
            ).fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag(
                "v219-reminder-home-entry", useUnmergedTree = true
            ).performScrollTo().performClick()
        } else {
            rule.onNodeWithText(
                "REMINDER HUB", useUnmergedTree = true
            ).performScrollTo().performClick()
        }
    }

    /**
     * P6 is composed above the Creator shell after a committed setup.
     * The Home card can be readable in unmerged semantics while the short
     * short retained setup exit still owns touch input.
     * Dismissing it is a REAL supported on-screen action, not a route mock.
     */
    private fun finishCreatorEntryHandoff() {
        rule.waitForIdle()
        val entry = rule.onAllNodesWithTag(
            "p6-creator-entry-transition", useUnmergedTree = true
        )
        if (entry.fetchSemanticsNodes().isNotEmpty()) {
            rule.onNodeWithTag(
                "p6-creator-entry-transition", useUnmergedTree = true
            ).performClick()
        }
        rule.waitUntil(12_000L) {
            rule.onAllNodesWithTag(
                "p6-creator-entry-transition", useUnmergedTree = true
            ).fetchSemanticsNodes().isEmpty()
        }
        rule.waitForIdle()
    }

    private fun noOnboardingLoop() {
        rule.onNodeWithTag("p4-account-entry").assertDoesNotExist()
        rule.onNodeWithTag("p5-first-run-companion-choice").assertDoesNotExist()
        rule.onNodeWithText("What do you create?").assertDoesNotExist()
    }

    private fun finishLocalSetup(
        guide: V144GuideIdentity,
        interrupt: Boolean = false,
        phase4Visuals: String? = null,
    ) {
        // Let real startup recovery and welcome finish naturally; no test-only
        // substitution for Backlot routing and no fake destination state.
        awaitTag("p4-continue-without-account")
        rule.onNodeWithTag("p4-continue-without-account").performClick()

        awaitTag("p5-first-run-companion-choice")
        rule.onNodeWithTag("v217-choice-" + guide.name).performScrollTo().performClick()
        if (phase4Visuals != null) {
            rule.onNodeWithTag("p5-character-stage").performScrollTo().assertIsDisplayed()
            savePhase4Visual("$phase4Visuals-companion")
        }
        rule.onNodeWithTag("v217-choose-button-" + guide.name)
            .performScrollTo().performClick()

        awaitTag("v197-onboarding-primary")
        rule.onNodeWithText("What do you create?").assertExists()
        rule.onNodeWithText(CreatorModeRegistry.labels.first()).performScrollTo().performClick()
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        if (interrupt) {
            rule.activityRule.scenario.recreate()
            awaitTag("v197-onboarding-primary")
            rule.onNodeWithTag("p4-account-entry").assertDoesNotExist()
            rule.onNodeWithTag("p5-first-run-companion-choice").assertDoesNotExist()
        }
        rule.onNodeWithText("Where do you publish?").assertExists()
        rule.onNodeWithText("Choose at least one. This doesn't connect any accounts.").assertExists()
        rule.onNodeWithTag("v197-onboarding-primary").assertIsNotEnabled()
        val backButton = hasTestTag("v197-onboarding-back")
        rule.onNode(backButton).assertIsDisplayed().assertIsEnabled()
        val backLabel = hasText("Back") and hasAnyAncestor(backButton)
        rule.onNode(backLabel, useUnmergedTree = true).assertIsDisplayed()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult) { read ->
                val layouts = mutableListOf<androidx.compose.ui.text.TextLayoutResult>()
                assertTrue(read(layouts))
                assertEquals(1, layouts.single().lineCount)
                val layout = layouts.single()
                assertFalse("Back label is ellipsized", layout.isLineEllipsized(0))
                assertFalse("Back label overflows: size=${layout.size}, constraints=${layout.layoutInput.constraints}, " +
                    "width=${layout.didOverflowWidth}, height=${layout.didOverflowHeight}", layout.hasVisualOverflow)
            }
        rule.onNodeWithText(CreatorPlatformRegistry.supportedPlatforms.first())
            .performScrollTo().performClick()
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        rule.onNodeWithText("How do you create?").assertExists()
        if (phase4Visuals != null) savePhase4Visual("$phase4Visuals-setup")
        rule.onNodeWithText("Skip for now", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithText("Voiceover", useUnmergedTree = true).assertExists()
        // Style is optional; no expensive media permission or decoder here.
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        rule.onNodeWithText("What are your goals?").assertExists()
        rule.onNodeWithText("Publish consistently").performScrollTo().performClick()
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        rule.onNodeWithText("Reminders & alerts").assertExists()
        rule.onNodeWithText("05 / 05").assertExists()
        if (interrupt) {
            rule.activityRule.scenario.recreate()
            awaitText("05 / 05")
            rule.onNodeWithTag("v197-onboarding-primary").assertExists()
        }
        rule.onNodeWithText("All permissions are optional.").assertExists()
        repeat(4) { index ->
            rule.onNodeWithTag("p4-setup-permission-$index").performScrollTo().assertIsDisplayed()
        }
        // No OS permission is requested by the test; permission setup is optional.
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        finishCreatorEntryHandoff()
        awaitTag("p6-studio-tour-invitation")
    }

    @Test fun localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding() {
        HardeningTestEnvironment.requireCiEmulator()
        finishLocalSetup(V145SelectableGuides.first(), phase4Visuals = "spark")
        rule.onNodeWithTag("p6-tour-maybe-later").performClick()
        awaitHomeReminderHub()
        noOnboardingLoop()
        savePhase4Visual("spark-home")
        val viewport = rule.onNodeWithTag("p4-home-viewport", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val controls = rule.onNodeWithTag("p4-home-controls", useUnmergedTree = true)
            .fetchSemanticsNode().boundsInRoot
        val quick = rule.onNodeWithTag("p4-quick-actions").assertIsDisplayed()
            .fetchSemanticsNode().boundsInRoot
        assertTrue("Home can scroll under its dock: $viewport / $controls",
            viewport.bottom <= controls.top + 1f)
        assertTrue("Quick Actions obscures the Home viewport: $viewport / $quick",
            viewport.bottom <= quick.top + 1f)
        val weeklyFocus = rule.onNodeWithTag("p4-home-weekly-focus")
            .performScrollTo().assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue("Last Home action is obscured by the dock: $weeklyFocus / $controls",
            weeklyFocus.bottom <= controls.top + 1f)
        openHomeReminderHub()
        // Approved product default: Reminder Hub enters Personal first, even
        // though Backlot's main product identity/navigation is Creator OS.
        awaitTag("v2232-personal-space-switcher", timeoutMs = 20_000L)
        noOnboardingLoop()

        rule.onNodeWithTag("v2232-open-creator").performClick()
        awaitTag("v2232-reminders-space-switcher", timeoutMs = 20_000L)
        awaitTag("v2232-open-personal", timeoutMs = 15_000L)
        noOnboardingLoop()

        rule.onNodeWithTag("v2232-open-personal").performClick()
        awaitTag("v2232-personal-space-switcher")
        noOnboardingLoop()

        rule.onNodeWithTag("v2232-open-creator").performClick()
        awaitTag("v2232-open-personal")
        noOnboardingLoop()
    }

    @Test fun phase4MiraSetupAndHomeKeepTheSameIdentity() {
        HardeningTestEnvironment.requireCiEmulator()
        finishLocalSetup(V144GuideIdentity.MIRA, phase4Visuals = "mira")
        rule.onNodeWithTag("p6-tour-maybe-later").performClick()
        awaitHomeReminderHub()
        noOnboardingLoop()
        assertEquals(V144GuideIdentity.MIRA, V144GuidePrefs.currentGuide)
        savePhase4Visual("mira-home")
        rule.onNodeWithTag("v339-home-overflow-trigger").performClick()
        rule.onNodeWithTag("v339-home-menu-SPARK").performClick()
        awaitTag("v2221-companion-sheet")
        rule.onNodeWithText("ASK MIRA · OFFLINE", useUnmergedTree = true).assertExists()
        rule.onNodeWithText("ASK SPARK · OFFLINE", useUnmergedTree = true).assertDoesNotExist()
        savePhase4Visual("mira-home-companion", "v2221-companion-sheet")
    }

    @Test fun signedSetupAndSixChapterTourReplayWorkOffline() {
        HardeningTestEnvironment.requireCiEmulator()
        val context = rule.activity.applicationContext
        // This CI device has Android's reduced-motion animation scale enabled.
        assertEquals(0f, Settings.Global.getFloat(
            context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f,
        ), .001f)
        awaitTag("p4-open-sign-in")
        rule.onNodeWithTag("p4-open-sign-in").performClick()
        awaitTag("p4-sign-in-google")
        rule.onNodeWithTag("p4-sign-up-google").assertDoesNotExist()
        rule.onNodeWithTag("p4-back").performClick()
        awaitTag("p4-open-sign-up")
        rule.onNodeWithTag("p4-open-sign-up").performClick()
        awaitTag("p4-sign-up-google")
        rule.onNodeWithTag("p4-sign-in-google").assertDoesNotExist()
        rule.onNodeWithTag("p4-back").performClick()
        finishLocalSetup(V144GuideIdentity.MIRA, interrupt = true)

        // Explicit consent opens the Tour, not the invitation or completed setup alone.
        rule.onNodeWithTag("p6-studio-tour-coach").assertDoesNotExist()
        rule.onNodeWithText("Explore your studio").performScrollTo().performClick()
        val captions = listOf("HOME", "IDEAS VAULT", "CONTENT WORKSPACES", "REMINDER HUB", "INSIGHTS", "QUICK ACTIONS")
        captions.forEachIndexed { index, caption ->
            awaitText("$caption · ${index + 1}/6")
            rule.onNodeWithText(if (index == 5) "FINISH TOUR" else "NEXT")
                .performScrollTo().performClick()
        }
        awaitHomeReminderHub()
        rule.onNodeWithTag("p6-studio-tour-coach").assertDoesNotExist()
        val saved = CreatorOsSettingsStore(context).snapshot()
        assertTrue(saved.accountOnboardingComplete && saved.onboardingComplete && saved.creatorProfile.isComplete)
        assertEquals("Publish consistently", saved.creatorProfile.primaryGoal)
        assertTrue(CreatorPlatformRegistry.supportedPlatforms.first() in saved.creatorProfile.platforms)
        assertEquals(V144GuideIdentity.MIRA.name, context.getSharedPreferences(
            "backlot_character_identity_v151", android.content.Context.MODE_PRIVATE,
        ).getString("selected_character", null))

        // Settings replay opens chapter one without re-inviting or restarting onboarding.
        awaitTag("v339-home-overflow-trigger")
        rule.onNodeWithTag("v339-home-overflow-trigger").performClick()
        awaitTag("v402-menu-settings")
        rule.onNodeWithTag("v402-menu-settings").performClick()
        awaitTag("v207-settings-fullscreen")
        rule.onNodeWithText("Help & about").performScrollTo().performClick()
        awaitText("Show app tour")
        rule.onNodeWithText("Show app tour").performScrollTo().performClick()
        awaitText("HOME · 1/6")
        rule.onNodeWithText("EXIT GUIDE").performScrollTo().performClick()
        awaitHomeReminderHub()
        rule.onNodeWithTag("p6-studio-tour-coach").assertDoesNotExist()

        rule.activityRule.scenario.recreate()
        awaitHomeReminderHub()
        noOnboardingLoop()
        rule.onNodeWithTag("p6-studio-tour-invitation").assertDoesNotExist()
        rule.onNodeWithTag("p6-studio-tour-coach").assertDoesNotExist()
        assertTrue(CreatorOsSettingsStore(context).snapshot().creatorProfile.isComplete)

    }

    @Test fun widgetAndReminderIntentsReachExistingLabActivity() {
        HardeningTestEnvironment.requireCiEmulator()
        finishLocalSetup(V144GuideIdentity.MIRA)
        rule.onNodeWithTag("p6-tour-maybe-later").performClick()
        awaitHomeReminderHub()

        // Send the same actions through MainActivity's real onNewIntent callback.
        // Creating another Activity would put the scenario's controlled instance
        // in PAUSED and make ActivityScenario teardown mask the assertion result.
        openExternal(CreatorWidgetContract.ACTION_OPEN_REMINDERS)
        awaitTag("v2232-personal-space-switcher", timeoutMs = 30_000L)
        noOnboardingLoop()
        rule.onNodeWithTag("v2232-open-creator").performClick()
        awaitTag("v2232-open-personal", timeoutMs = 30_000L)
        openExternal(PersonalDeliveryContract.ACTION_OPEN_PERSONAL)
        awaitTag("v2232-personal-space-switcher", timeoutMs = 30_000L)
        noOnboardingLoop()
    }

    /** Actual local guest capture -> durable conversion -> real workspace -> reopen.
     * Separate from injected Home fixtures and store-level conversion tests.
     * CI must pm-clear the disposable Lab package before this method. */
    @Test fun localIdeaCaptureConvertsAndReopensExactWorkingStudio() = runIdeaJourney(fullCreator = false)

    @Test fun realIdeaThroughNativeCreatorWorkspacesAndLearningKeepsCanonicalProject() =
        runIdeaJourney(fullCreator = true)

    private fun runIdeaJourney(fullCreator: Boolean) {
        HardeningTestEnvironment.requireCiEmulator()
        val context = rule.activity.applicationContext
        val title = "QA film idea " + UUID.randomUUID().toString().take(8)
        val notes = "Compare two camera movements before writing the analysis."
        val mode = "film_entertainment"
        val archetype = ContentArchetypeRegistry.suggestedForMode(mode).first().id
        fun ideas() = runBlocking { IdeaVaultStore(context).load() }
        fun projects() = runBlocking { TaskStore(context).load() }
        fun clickTag(tag: String, scroll: Boolean = false) {
            awaitTag(tag)
            val node = rule.onNodeWithTag(tag)
            if (scroll) node.performScrollTo()
            node.assertIsDisplayed().assertIsEnabled().performClick()
        }
        var readerTapCount = 0
        fun clickReaderProject() {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            val reader = hasTestTag("p6-idea-reader")
            val action = hasTestTag("p6-idea-reader-project") and hasAnyAncestor(reader)
            val button = rule.onNode(action, useUnmergedTree = true)
            // Dialog semantics can register before the full-screen window is laid out.
            // Require the real visible, enabled footer before attempting the tap.
            try {
                var launcherOverlayHandled = false
                rule.waitUntil(15_000L) {
                    // The API 35 CI image can show a launcher-only ANR above
                    // Backlot. Clear only the positively identified system
                    // window; never dismiss a Backlot or unknown error.
                    if (!launcherOverlayHandled) {
                        launcherOverlayHandled = dismissCiQuickstepAnr(instrumentation)
                    }
                    instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() ==
                        instrumentation.targetContext.packageName && button.isDisplayed()
                }
                button.assertIsDisplayed().assertIsEnabled()
                val evidence = when (++readerTapCount) {
                    1 -> "idea-reader-create"
                    4 -> "idea-reader-reopen"
                    else -> null
                }
                if (evidence != null) {
                    rule.waitUntil(5_000L) {
                        instrumentation.uiAutomation.rootInActiveWindow?.packageName?.toString() ==
                            instrumentation.targetContext.packageName && button.isDisplayed()
                    }
                    rule.waitForIdle()
                    // Wait for the already-closed system overlay's exit frame.
                    android.os.SystemClock.sleep(300)
                    button.assertIsDisplayed().assertIsEnabled()
                    saveReaderScreenshot(instrumentation, evidence)
                }
                button.performTouchInput { click() }
            } catch (failure: AssertionError) {
                recordReaderFailure(instrumentation, reader)
                throw failure
            } catch (failure: androidx.compose.ui.test.ComposeTimeoutException) {
                recordReaderFailure(instrumentation, reader)
                throw failure
            }
        }
        fun openReader() {
            awaitText(title)
            rule.onNode(hasText(title) and hasClickAction()).performScrollTo().performClick()
            awaitTag("p6-idea-reader")
            rule.onNode(hasText(notes) and hasAnyAncestor(hasTestTag("p6-idea-reader"))).assertIsDisplayed()
        }
        fun assertStudio() {
            awaitText("WORKING STUDIO")
            rule.onNodeWithText(title).assertIsDisplayed()
            rule.onNodeWithContentDescription("Close project").assertIsDisplayed()
        }
        fun closeStudio() {
            rule.onNodeWithContentDescription("Close project").performClick()
            awaitTag("p6-idea-reader-project")
        }
        finishLocalSetup(V145SelectableGuides.first())
        rule.onNodeWithTag("p6-tour-maybe-later").performClick()
        awaitHomeReminderHub()
        val beforeProjects = projects().associateBy { it.id }
        val beforeIdeas = ideas().associateBy { it.id }
        try {
            rule.onNodeWithContentDescription("Ideas").performClick()
            rule.onNodeWithContentDescription("New idea").performClick()
            awaitTag("v2203-new-idea-title")
            rule.waitUntil(15_000L) {
                rule.onAllNodes(hasTestTag("v2203-new-idea-title") and isEnabled())
                    .fetchSemanticsNodes().isNotEmpty()
            }
            rule.onNodeWithTag("v2203-new-idea-title").performTextReplacement(title)
            clickTag("p6-new-idea-notes-section", scroll = true)
            rule.onNode(hasText("Notes") and hasSetTextAction()).performScrollTo()
                .performTextReplacement(notes)
            clickTag("v2203-new-idea-save")
            rule.waitUntil(30_000L) { ideas().any { it.title == title } }
            val captured = ideas().single { it.title == title }
            assertEquals(notes, captured.notes)
            assertTrue(captured.projectTaskId.isBlank())
            assertEquals(beforeProjects, projects().associateBy { it.id })
            openReader()
            clickReaderProject()
            clickTag("conversion-identity", scroll = true)
            clickTag("conversion-mode-" + mode, scroll = true)
            clickTag("conversion-type-" + archetype, scroll = true)
            clickTag("conversion-unscheduled", scroll = true)
            clickTag("conversion-cancel")
            assertEquals(beforeProjects, projects().associateBy { it.id })
            assertTrue(ideas().single { it.id == captured.id }.projectTaskId.isBlank())
            clickReaderProject()
            clickTag("conversion-identity", scroll = true)
            clickTag("conversion-mode-" + mode, scroll = true)
            clickTag("conversion-type-" + archetype, scroll = true)
            clickTag("conversion-unscheduled", scroll = true)
            clickTag("conversion-create")
            assertStudio()
            rule.waitUntil(30_000L) {
                ideas().any { it.id == captured.id && it.projectTaskId.isNotBlank() }
            }
            val linked = ideas().single { it.id == captured.id }
            val project = projects().single { it.id == linked.projectTaskId }
            assertEquals(IdeaStatus.CONVERTED, linked.status)
            assertEquals(notes, linked.notes)
            assertEquals(title, project.title)
            assertTrue(project.notes.contains(notes))
            assertEquals(mode, project.contentDna.creatorModeId)
            assertEquals(archetype, project.contentDna.archetypeId)
            assertEquals(0L, project.dueAtMillis)
            assertFalse(project.reminderEnabled)
            assertEquals(ProjectAttentionPlan.OFF, project.attentionPlan)
            assertEquals(beforeProjects, projects().filterNot { it.id == project.id }.associateBy { it.id })
            assertEquals(beforeIdeas, ideas().filterNot { it.id == captured.id }.associateBy { it.id })
            closeStudio()
            rule.onNodeWithTag("p6-idea-reader-project").assertTextContains("OPEN PROJECT")
            clickReaderProject()
            assertStudio()
            closeStudio()
            rule.onNodeWithContentDescription("Back to ideas").performClick()
            rule.activityRule.scenario.recreate()
            awaitHomeReminderHubOrIdeas()
            if (rule.onAllNodesWithContentDescription("New idea").fetchSemanticsNodes().isEmpty()) {
                rule.onNodeWithContentDescription("Ideas").performClick()
            }
            openReader()
            clickReaderProject()
            assertStudio()
            assertEquals(project.id, ideas().single { it.id == captured.id }.projectTaskId)
            assertEquals(project, projects().single { it.id == project.id })
            assertEquals(beforeProjects.size + 1, projects().size)
            if (fullCreator) {
                continueThroughCreatorWorkspaces(project)
                val finalProject = projects().single { it.id == project.id }
                assertEquals(project.sourceRefId, finalProject.sourceRefId)
                assertEquals(project.notes, finalProject.notes)
                assertEquals(project.dueAtMillis, finalProject.dueAtMillis)
                assertEquals(project.reminderEnabled, finalProject.reminderEnabled)
                assertEquals(linked, ideas().single { it.id == captured.id })
                assertEquals(beforeProjects, projects().filterNot { it.id == project.id }.associateBy { it.id })
                assertEquals(beforeIdeas, ideas().filterNot { it.id == captured.id }.associateBy { it.id })
                closeStudio()
                clickReaderProject()
                assertStudio()
                assertEquals(finalProject, projects().single { it.id == project.id })
            }
            closeStudio()
        } catch (failure: Throwable) {
            if (fullCreator) {
                // Preserve the live screen before teardown restores MainActivity.
                runCatching {
                    saveReaderScreenshot(InstrumentationRegistry.getInstrumentation(), "idea-journey-failure")
                    android.util.Log.e("BacklotIdeaQA", rule.onAllNodes(isRoot(), useUnmergedTree = true)
                        .printToString(maxDepth = 7))
                }.onFailure { android.util.Log.w("BacklotIdeaQA", "Journey diagnostics unavailable", it) }
            }
            throw failure
        } finally {
            // On failure, return to the controlled MainActivity so scenario
            // teardown cannot mask the original assertion. No user data cleanup.
            InstrumentationRegistry.getInstrumentation().runOnMainSync {
                ActivityLifecycleMonitorRegistry.getInstance().getActivitiesInStage(Stage.RESUMED)
                    .filterIsInstance<ContentWorkspaceActivity>().forEach { it.finish() }
            }
        }
    }

    private fun continueThroughCreatorWorkspaces(origin: CreatorTask) {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val store = TaskStore(instrumentation.targetContext)
        fun stored() = runBlocking { store.load().single { it.id == origin.id } }
        fun exists(matcher: SemanticsMatcher) =
            rule.onAllNodes(matcher).fetchSemanticsNodes().isNotEmpty()
        fun waitFor(matcher: SemanticsMatcher) = rule.waitUntil(15_000L) { exists(matcher) }
        fun tag(name: String) = hasTestTag(name)
        fun label(name: String) = hasText(name) and hasClickAction()
        fun tap(matcher: SemanticsMatcher, scroll: Boolean = true) {
            waitFor(matcher and isEnabled())
            val node = rule.onNode(matcher)
            if (scroll) node.performScrollTo()
            node.assertIsDisplayed().assertIsEnabled().performTouchInput { click() }
        }
        fun enter(matcher: SemanticsMatcher, value: String) {
            waitFor(matcher)
            rule.onNode(matcher).performScrollTo().assertIsDisplayed().performTextReplacement(value)
        }
        fun after(previous: CreatorTask): CreatorTask {
            rule.waitUntil(15_000L) { stored().workspace.revision > previous.workspace.revision }
            return stored().also { assertEquals(previous.workspace.revision + 1L, it.workspace.revision) }
        }
        val hub = hasText("WORKING STUDIO")
        val discard = label("DISCARD & CLOSE") and hasAnyAncestor(isDialog())
        fun hubAfterClose() {
            waitFor(discard or hub)
            if (exists(discard)) tap(discard, scroll = false)
            waitFor(hub)
            rule.onNode(hub).assertIsDisplayed()
        }
        val title = origin.title
        val premise = "A contrast in two camera movements"
        val narration = "Open on the held frame before revealing the move."
        val stageNotes = "Start with a two-shot comparison."
        val cutLabel = "QA idea route cut"
        val liveUrl = "https://example.org/watch/idea-journey"
        val reflection = "Keep the original intent visible during the next cut."

        tap(tag("ux051-brief-toggle"))
        tap(tag("ux051-edit-brief"))
        enter(tag("brief-promise"), premise)
        tap(tag("brief-save"), scroll = false)
        val brief = after(origin)
        assertEquals(premise, brief.workspace.promise)
        waitFor(hub)
        tap(tag("d31-research-entry"))
        tap(label("Observations"))
        rule.onNodeWithText("Scene and craft observations").assertIsDisplayed()
        saveReaderScreenshot(instrumentation, "idea-journey-research")
        tap(hasContentDescription("Close") and hasClickAction(), scroll = false)
        hubAfterClose()
        assertEquals(brief.workspace, stored().workspace)

        tap(label("Script"))
        tap(label("Write"))
        val primary = tag("d32-write-primary")
        val add = label("Add first section")
        val optional = label("Add or view optional text")
        waitFor(primary or add or optional)
        if (exists(add)) { tap(add); waitFor(primary or optional) }
        if (!exists(primary)) tap(optional)
        enter(primary, narration)
        tap(label("SAVE"), scroll = false)
        val script = after(brief)
        assertTrue(script.workspace.scriptStudio?.beats.orEmpty().any { it.narration == narration })
        assertEquals(premise, script.workspace.promise)
        waitFor(hub)

        tap(tag("d33-preparation-entry"))
        waitFor(tag("d33-preparation-desk"))
        // The actual selected archetype controls preparation stage identity.
        // Resolve the owning key from this project's persisted workflow, then
        // require that exact real editor to be present and save to that key.
        val stage = PreparationDeskPolicy.stages(script).firstOrNull {
            PreparationDeskPolicy.canEditStage(script, it.key)
        } ?: error("The converted project has no editable preparation stage")
        tap(tag("d33-edit-stage-" + stage.key.stageId))
        enter(tag("cw3-stage-notes"), stageNotes)
        tap(tag("cw3-save-stage"), scroll = false)
        val staged = after(script)
        assertEquals(stageNotes,
            CreatorStageWorkPolicy.find(staged.workspace, stage.key.templateId, stage.key.stageId)?.notes)
        waitFor(tag("d33-preparation-desk"))
        tap(hasContentDescription("Back to project") and hasClickAction(), scroll = false)
        waitFor(hub)

        tap(label("Publish"))
        waitFor(tag("publish-save-details"))
        val planned = if (staged.workspace.deliverables.isEmpty()) {
            tap(label("+ YT LONG"))
            tap(tag("publish-save-details"), scroll = false)
            after(staged).also { waitFor(hub) }
        } else {
            tap(hasContentDescription("Back") and hasClickAction(), scroll = false)
            hubAfterClose()
            staged
        }
        val output = planned.workspace.deliverables.single()
        assertEquals(title, output.title)
        tap(tag("cw4-output-craft-entry"))
        enter(tag("cw4-new-cut-label"), cutLabel)
        tap(tag("cw4-save-cut"), scroll = false)
        val cut = after(planned)
        assertEquals(cutLabel, cut.workspace.editVersions.single().label)
        assertEquals(planned.workspace.deliverables, cut.workspace.deliverables)
        tap(hasContentDescription("Back to project") and hasClickAction())
        hubAfterClose()

        tap(label("Publish"))
        waitFor(tag("publish-save-details"))
        val done = label("DONE")
        waitFor(done)
        val actions = rule.onAllNodes(done)
        val count = actions.fetchSemanticsNodes().size
        assertEquals(CreatorPublishWorkflow.ensureGate(output).publishGate.size, count)
        repeat(count) { index ->
            actions[index].performScrollTo().assertIsDisplayed().assertIsEnabled().performClick()
        }
        tap(label("CONFIRM PUBLICATION"))
        waitFor(tag("publish-action-url"))
        StudioAuditCapture.save("publish-confirmation", rule)
        enter(tag("publish-action-url"), liveUrl)
        tap(label("CONFIRM") and hasAnyAncestor(isDialog()), scroll = false)
        assertEquals(cut, stored())
        tap(tag("publish-save-details"), scroll = false)
        val live = after(cut)
        val published = live.workspace.deliverables.single()
        assertEquals(output.id, published.id)
        assertEquals(CreatorDeliverableStatus.PUBLISHED, published.status)
        assertEquals(liveUrl, published.publishedUrl)
        assertEquals(CreatorPublicationEventKind.PUBLISHED, published.publicationHistory.single().kind)
        assertEquals(cut.workspace.editVersions, live.workspace.editVersions)
        waitFor(hub)

        tap(tag("ux051d-open-output-learning"))
        waitFor(tag("ux051d-output-learning"))
        val learning = rule.onNodeWithTag("ux051d-output-learning")
        learning.performScrollToNode(tag("ux051d-field-what-happened"))
        rule.onNodeWithTag("ux051d-field-what-happened").performTextReplacement(reflection)
        tap(tag("ux051d-save-learning"), scroll = false)
        val learned = after(live)
        assertEquals(reflection, learned.workspace.outputLearnings.single().observedOutcome)
        assertEquals(live.workspace, learned.workspace.copy(revision = live.workspace.revision,
            outputLearnings = live.workspace.outputLearnings))
        // Reopen the reader against persisted state rather than matching
        // the outgoing editable draft during the post-save refresh.
        val backFromLearning = hasContentDescription("Back to workspace") and hasClickAction()
        tap(backFromLearning, scroll = false)
        hubAfterClose()
        assertEquals(learned, stored())
        tap(tag("ux051d-open-output-learning"))
        waitFor(tag("ux051d-output-learning"))
        val savedReflection = hasText(reflection) and !hasSetTextAction()
        learning.performScrollToNode(savedReflection)
        rule.onNode(savedReflection).assertIsDisplayed()
        StudioAuditCapture.save("idea-journey-learning", rule, savedReflection)
        tap(backFromLearning, scroll = false)
        hubAfterClose()
        assertEquals(learned, stored())
    }

    private fun dismissCiQuickstepAnr(instrumentation: android.app.Instrumentation): Boolean {
        val ui = instrumentation.uiAutomation
        val info = ui.serviceInfo
        val flags = android.accessibilityservice.AccessibilityServiceInfo.FLAG_REPORT_VIEW_IDS or
            android.accessibilityservice.AccessibilityServiceInfo.FLAG_RETRIEVE_INTERACTIVE_WINDOWS
        if ((info.flags and flags) != flags) {
            info.flags = info.flags or flags
            ui.serviceInfo = info
        }
        // The active accessibility root may still be Backlot while the
        // system ANR overlays it. Require the system package and exact title.
        val roots = listOfNotNull(ui.rootInActiveWindow) + ui.windows.mapNotNull { it.root }
        for (root in roots) {
            if (root.packageName?.toString() != "android") continue
            val title = "Quickstep isn't responding"
            if (root.findAccessibilityNodeInfosByText(title).none { it.text?.toString() == title }) continue
            val close = root.findAccessibilityNodeInfosByViewId("android:id/aerr_close").singleOrNull()
                ?: root.findAccessibilityNodeInfosByText("Close app").singleOrNull {
                    it.text?.toString() == "Close app"
                }
                ?: continue
            val clickTarget = if (close.isClickable) close else close.parent ?: continue
            if (clickTarget.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)) {
                android.util.Log.w("BacklotIdeaQA", "Closed the emulator Quickstep ANR, not Backlot")
                return true
            }
        }
        return false
    }

    private fun savePhase4Visual(scene: String, tag: String? = null) {
        rule.waitForIdle()
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = checkNotNull(app.getExternalFilesDir("phase4-native"))
        val bitmap = if (tag == null) {
            rule.onRoot().captureToImage().asAndroidBitmap()
        } else {
            val sheet = rule.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()
            // Semantics can exist while the dialog surface is still animating
            // or unfocused. Copy its own focused Android Window, not the
            // Activity's root or a screenshot guessed from semantics bounds.
            val committedSheet = captureFocusedPhase4Dialog(sheet)
            try {
                File(folder, "$scene-window.png").outputStream().use {
                    assertTrue(committedSheet.compress(Bitmap.CompressFormat.PNG, 100, it))
                }
            } finally { committedSheet.recycle() }
            checkNotNull(InstrumentationRegistry.getInstrumentation().uiAutomation.takeScreenshot())
        }
        try {
            assertTrue(bitmap.width >= 200 && bitmap.height >= 200)
            val file = File(folder, "$scene.png")
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            assertTrue(file.length() > 10_000)
        } finally { bitmap.recycle() }
    }

    private fun captureFocusedPhase4Dialog(sheet: SemanticsNodeInteraction): Bitmap {
        fun dialogWindow(view: View): Window? {
            if (view is DialogWindowProvider) return view.window
            if (view is ViewGroup) for (i in 0 until view.childCount) {
                dialogWindow(view.getChildAt(i))?.let { return it }
            }
            return null
        }
        var last = "No focused dialog root"
        repeat(12) {
            // Advance Compose animations and allow a compositor frame. The
            // checked sheet and its Android Window must still be present.
            rule.mainClock.advanceTimeBy(100)
            android.os.SystemClock.sleep(125)
            sheet.assertIsDisplayed()
            val spec = rule.runOnIdle {
                WindowInspector.getGlobalWindowViews()
                    .asSequence()
                    .filter { it.isShown && it.hasWindowFocus() }
                    .mapNotNull { dialogWindow(it) }
                    .firstOrNull()?.let { window ->
                        val decor = window.decorView
                        Triple(window, decor.width, decor.height)
                    }
            } ?: return@repeat
            val (window, width, height) = spec
            last = "Focused dialog dimensions ${width}x${height}"
            if (width < 200 || height < 200) return@repeat
            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            var retained = false
            try {
                val completed = CountDownLatch(1)
                val result = AtomicInteger(PixelCopy.ERROR_UNKNOWN)
                PixelCopy.request(window, bitmap, { code ->
                    result.set(code)
                    completed.countDown()
                }, Handler(Looper.getMainLooper()))
                // Do not recycle a bitmap while a PixelCopy request owns it.
                if (!completed.await(2, TimeUnit.SECONDS)) {
                    retained = true
                    throw AssertionError("Focused dialog PixelCopy callback did not finish")
                }
                last = "Focused dialog ${width}x${height}, PixelCopy=${result.get()}"
                if (result.get() == PixelCopy.SUCCESS) {
                    val pixels = IntArray(width * height)
                    bitmap.getPixels(pixels, 0, width, 0, 0, width, height)
                    val distinctColors = pixels.asSequence().distinct().take(33).count()
                    last += ", distinct colors=$distinctColors"
                    if (distinctColors >= 33) {
                        retained = true
                        return bitmap
                    }
                }
            } finally {
                if (!retained) bitmap.recycle()
            }
        }
        throw AssertionError("Sheet capture must contain drawn content: $last")
    }

    private fun saveReaderScreenshot(instrumentation: android.app.Instrumentation, name: String) {
        val directory = checkNotNull(instrumentation.targetContext.getExternalFilesDir("studio-audit"))
        val image = checkNotNull(instrumentation.uiAutomation.takeScreenshot())
        File(directory, "$name.png").outputStream().use {
            check(image.compress(Bitmap.CompressFormat.PNG, 100, it))
        }
    }

    private fun recordReaderFailure(
        instrumentation: android.app.Instrumentation,
        reader: SemanticsMatcher,
    ) {
        // Capture before ActivityScenario teardown dismisses the live reader.
        // Diagnostics must not replace the original failure.
        runCatching {
            saveReaderScreenshot(instrumentation, "idea-reader-failure")
        }.onFailure { android.util.Log.w("BacklotIdeaQA", "Reader screenshot unavailable", it) }
        runCatching {
            android.util.Log.e("BacklotIdeaQA", rule.onNode(reader, useUnmergedTree = true).printToString())
        }.onFailure { android.util.Log.w("BacklotIdeaQA", "Reader semantics unavailable", it) }
    }

    private fun awaitHomeReminderHubOrIdeas() {
        rule.waitUntil(60_000L) {
            rule.onAllNodesWithContentDescription("New idea").fetchSemanticsNodes().isNotEmpty() ||
                rule.onAllNodesWithText("REMINDER HUB", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
    }

    private fun awaitText(text: String) {
        rule.waitUntil(30_000L) { rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }
    }

    private fun openExternal(action: String) {
        rule.activityRule.scenario.onActivity { activity ->
            InstrumentationRegistry.getInstrumentation().callActivityOnNewIntent(
                activity, Intent(activity, MainActivity::class.java).setAction(action),
            )
        }
    }

}
