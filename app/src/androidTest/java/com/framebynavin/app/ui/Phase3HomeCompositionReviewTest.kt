package com.framebynavin.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.*
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.CreatorProfile
import com.framebynavin.app.data.CreatorTask
import com.framebynavin.app.data.HardeningTestEnvironment
import com.framebynavin.app.data.TaskStatus
import com.framebynavin.app.ui.theme.CinemaBlack
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Real Home and navigation in the current sibling dock layout, using synthetic project fixtures. */
@RunWith(AndroidJUnit4::class)
class Phase3HomeCompositionReviewTest {
    @get:Rule val rule = createBacklotComponentRule()
    private val profile = CreatorProfile(
        displayName = "Demo Creator",
        primaryCreatorMode = "Filmmaker",
        platforms = setOf("YouTube"),
        primaryGoal = "Make an original short film",
        weeklyPublishingTarget = 2,
    )

    private fun project() = CreatorTask(
        id = "phase3e-mixed-script",
        title = "ఆలోచనలు · Why This Scene Works — Long English and Telugu cinema analysis",
        platform = "YouTube",
        contentType = "Long-form",
        dueLabel = "Today", // stale text must not be treated as a real deadline
        dueAtMillis = 0L,
        status = TaskStatus.WORKING,
    )

    private fun render(projects: List<CreatorTask>, fontScale: Float) {
        rule.mountBacklotComponent {
            val ambientDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(ambientDensity.density, fontScale),
            ) {
                FrameByNavinTheme {
                    Column(Modifier.fillMaxSize().background(CinemaBlack)) {
                        Box(Modifier.weight(1f).fillMaxWidth().clipToBounds().testTag("phase4e-home-viewport")) {
                            PTodayScreen(
                                creatorProfile = profile,
                                tasks = projects,
                                onAdd = {}, onStart = {}, onAdvance = {},
                                onViewAllReminders = {}, onFocus = {},
                                bottomNavigationClearance = 12.dp,
                            )
                        }
                        Column(Modifier.fillMaxWidth().navigationBarsPadding().testTag("phase4e-dock")) {
                            // Reserve the real shell's 48 dp Quick Actions band plus its top inset.
                            Spacer(Modifier.height(52.dp))
                            PBottomNav(
                                selected = PTab.TODAY,
                                onSelect = {}, onCapture = {},
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                            )
                        }
                    }
                }
            }
        }
        rule.waitForIdle()
    }

    private fun assertScrollableHubAboveDock() {
        val hub = rule.onNodeWithTag("v219-reminder-home-entry")
        hub.performScrollTo()
        rule.waitForIdle()
        val navTop = rule.onNodeWithTag("phase4e-dock").getUnclippedBoundsInRoot().top
        repeat(5) {
            if (hub.getUnclippedBoundsInRoot().bottom + 4.dp < navTop) return@repeat
            rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp() }
            rule.waitForIdle()
        }
        hub.assertIsDisplayed()
        val actual = hub.getUnclippedBoundsInRoot()
        assertTrue("Reminder Hub overlaps navigation at this font scale: ${actual.bottom} >= $navTop",
            actual.bottom + 4.dp < navTop)
    }

    @Test fun emptyHomeAtLargeFontShowsHonestCreateAndReminderEntry() {
        HardeningTestEnvironment.requireCiEmulator()
        render(emptyList(), fontScale = 1.5f)
        rule.onNodeWithText("CREATE PROJECT").assertExists()
        rule.onNodeWithTag("phase3-home-continue").assertDoesNotExist()
        rule.onNodeWithTag("v215-project-entry").assertDoesNotExist()
        assertScrollableHubAboveDock()
        capture("empty-150")
    }

    @Test fun bilingualWorkingProjectAtDoubleFontRetainsPrimaryActionsAndHub() {
        HardeningTestEnvironment.requireCiEmulator()
        render(listOf(project()), fontScale = 2f)
        rule.onNodeWithTag("v215-project-entry").performScrollTo().assertExists()
        rule.onNodeWithTag("phase3-home-continue").performScrollTo().assertExists()
        rule.onNodeWithText("CONTINUE WORK", useUnmergedTree = true).assertIsDisplayed()
        rule.onNodeWithTag("v2202-next-move").assertDoesNotExist()
        rule.onNodeWithTag("phase3-home-focus").assertDoesNotExist()
        assertActionAboveDock("phase3-home-continue")
        capture("phase4-bilingual-200-up-next-collapsed")
        rule.onNodeWithContentDescription(
            "Continue work on ఆలోచనలు · Why This Scene Works — Long English and Telugu cinema analysis",
        ).assertExists()
        rule.onNodeWithTag("p4-up-next-details").performScrollTo().performClick()
        rule.onNodeWithTag("phase3-home-focus").performScrollTo().assertIsDisplayed()
        assertActionAboveDock("phase3-home-focus")
        capture("phase4-bilingual-200-up-next-expanded")
        rule.onNodeWithText("START THIS MOVE", useUnmergedTree = true).assertDoesNotExist()
        rule.onNodeWithText("NO DEADLINE", useUnmergedTree = true).assertExists()
        assertScrollableHubAboveDock()
        capture("bilingual-200")
    }

    private fun assertActionAboveDock(tag: String) {
        val action = rule.onNodeWithTag(tag).assertIsDisplayed().getUnclippedBoundsInRoot()
        val dock = rule.onNodeWithTag("phase4e-dock").getUnclippedBoundsInRoot()
        val viewport = rule.onNodeWithTag("phase4e-home-viewport").getUnclippedBoundsInRoot()
        assertTrue("Home viewport reaches behind its dock: $viewport / $dock", viewport.bottom <= dock.top + 1.dp)
        assertTrue("$tag is clipped or reaches behind the dock: $action / $viewport",
            action.top >= viewport.top - 1.dp && action.bottom <= viewport.bottom + 1.dp)
    }

    private fun capture(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        rule.waitForIdle()
        val dir = if (name.startsWith("phase4-")) {
            checkNotNull(context.getExternalFilesDir("phase4-native"))
        } else File(context.filesDir, "phase3e-composition").apply { mkdirs() }
        val file = File(dir, "$name.png")
        file.outputStream().use { stream ->
            assertTrue(rule.onRoot().captureToImage().asAndroidBitmap()
                .compress(Bitmap.CompressFormat.PNG, 100, stream))
        }
        assertTrue(file.length() > 10_000L)
    }
}
