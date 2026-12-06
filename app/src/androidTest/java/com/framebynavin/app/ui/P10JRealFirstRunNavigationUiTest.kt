package com.framebynavin.app.ui

import android.content.Intent
import android.provider.Settings
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.platform.app.InstrumentationRegistry
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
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
        rule.onNodeWithText("What do you create most?").assertDoesNotExist()
    }

    private fun finishLocalSetup(guide: V144GuideIdentity, interrupt: Boolean = false) {
        // Let real startup recovery and welcome finish naturally; no test-only
        // substitution for Backlot routing and no fake destination state.
        awaitTag("p4-continue-without-account")
        rule.onNodeWithTag("p4-continue-without-account").performClick()

        awaitTag("p5-first-run-companion-choice")
        rule.onNodeWithTag("v217-choice-" + guide.name).performScrollTo().performClick()
        rule.onNodeWithTag("v217-choose-button-" + guide.name)
            .performScrollTo().performClick()

        awaitTag("v197-onboarding-primary")
        rule.onNodeWithText("What do you create most?").assertExists()
        rule.onNodeWithText(CreatorModeRegistry.labels.first()).performScrollTo().performClick()
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        if (interrupt) {
            rule.activityRule.scenario.recreate()
            awaitTag("v197-onboarding-primary")
            rule.onNodeWithTag("p4-account-entry").assertDoesNotExist()
            rule.onNodeWithTag("p5-first-run-companion-choice").assertDoesNotExist()
        }
        rule.onNodeWithText("Where do you publish?").assertExists()
        rule.onNodeWithText(CreatorPlatformRegistry.supportedPlatforms.first())
            .performScrollTo().performClick()
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        rule.onNodeWithText("How do you usually create?").assertExists()
        // Style is optional; no expensive media permission or decoder here.
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        rule.onNodeWithText("What matters most right now?").assertExists()
        rule.onNodeWithText("Publish consistently").performScrollTo().performClick()
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        rule.onNodeWithText("Reminders & alerts").assertExists()
        rule.onNodeWithText("05 / 05").assertExists()
        if (interrupt) {
            rule.activityRule.scenario.recreate()
            awaitText("05 / 05")
            rule.onNodeWithTag("v197-onboarding-primary").assertExists()
        }
        // No OS permission is requested by the test; permission setup is optional.
        rule.onNodeWithTag("v197-onboarding-primary").performClick()

        finishCreatorEntryHandoff()
        awaitTag("p6-studio-tour-invitation")
    }

    @Test fun localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding() {
        HardeningTestEnvironment.requireCiEmulator()
        finishLocalSetup(V145SelectableGuides.first())
        rule.onNodeWithTag("p6-tour-maybe-later").performClick()
        awaitHomeReminderHub()
        noOnboardingLoop()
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
