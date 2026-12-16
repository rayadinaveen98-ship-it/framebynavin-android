package com.framebynavin.app.ui

import androidx.compose.ui.test.*
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.test.platform.app.InstrumentationRegistry
import java.io.File
import androidx.compose.ui.test.junit4.createComposeRule
import com.framebynavin.app.ui.theme.FrameByNavinTheme
import com.framebynavin.app.youtube.*
import com.framebynavin.app.data.HardeningTestEnvironment
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class V190InsightsUiTest {
    @get:Rule val rule = createComposeRule()

    private fun channel() = YouTubeAnalyticsSnapshot(
        channel = YouTubeChannelSnapshot("v190-ci-channel", "Channel", 22, 1000, 4, "uploads"),
        windowDays = 28, startDate = "2026-09-01", endDate = "2026-09-28",
        views = 100, watchMinutes = 40, averageViewDurationSeconds = 24,
        subscribersGained = 2, subscribersLost = 0, likes = 4, comments = 1,
        topVideos = emptyList(), recentVideos = emptyList(), trend = emptyList(),
        fetchedAtMillis = 100L,
        reportEvidence = YouTubeReportEvidence(
            true, true, setOf("views", "estimatedMinutesWatched",
                "subscribersGained", "subscribersLost", "averageViewDuration"),
            setOf("views", "estimatedMinutesWatched", "subscribersGained",
                "subscribersLost", "averageViewDuration"), emptyList()),
    )

    @Test fun connectedReportingPrecedesProgressAndPeriodRemainsInteractive() {
        HardeningTestEnvironment.requireCiEmulator()
        var journeyOpens = 0
        rule.setContent {
            FrameByNavinTheme {
                var days by remember { mutableIntStateOf(28) }
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    P4InsightsSections(onOpenProgressJourney = { journeyOpens++ }) {
                        YTChannelHeader(channel(), syncing = false, onSync = {},
                            onSwitchAccount = {}, onDisconnect = {})
                        P4InsightsPeriodPicker(days) { days = it }
                        V172InsightsBody(channel().copy(windowDays = days), emptyList(),
                            emptyList(), emptyMap(), onLinkVideo = {})
                    }
                }
            }
        }
        val channel = rule.onNodeWithTag("p4-insights-channel").getUnclippedBoundsInRoot()
        val periods = rule.onNodeWithTag("p4-insights-periods").getUnclippedBoundsInRoot()
        val overview = rule.onNode(hasText("Overview") and hasClickAction())
            .getUnclippedBoundsInRoot()
        val journey = rule.onNodeWithTag("p4-insights-progress").getUnclippedBoundsInRoot()
        assertTrue("Channel and reporting period should precede analytics tabs",
            channel.bottom <= periods.top && periods.bottom <= overview.top)
        assertTrue("Progress Journey should follow the primary analytics", overview.bottom < journey.top)
        rule.onNodeWithText("Content").assertExists()
        rule.onNodeWithText("Revenue").assertExists()
        rule.onNodeWithTag("p4-insights-period-28").assertIsSelected()
        savePhase4InsightsVisual("insights-channel-periods-overview")
        rule.onNodeWithTag("p4-insights-period-7").performScrollTo().performClick().assertIsSelected()
        rule.onNodeWithTag("p4-insights-period-28").assertIsNotSelected()
        val progress = rule.onNodeWithTag("p4-insights-progress").performScrollTo().assertIsDisplayed()
        savePhase4InsightsVisual("insights-progress-below-analytics")
        progress.performClick()
        rule.runOnIdle { assertEquals(1, journeyOpens) }
    }

    private fun savePhase4InsightsVisual(name: String) {
        val app = InstrumentationRegistry.getInstrumentation().targetContext
        val folder = checkNotNull(app.getExternalFilesDir("phase4-native"))
        val bitmap = rule.onRoot().captureToImage().asAndroidBitmap()
        try {
            assertTrue(bitmap.width >= 200 && bitmap.height >= 200)
            val file = File(folder, "$name.png")
            file.outputStream().use { assertTrue(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it)) }
            assertTrue(file.length() > 10_000)
        } finally { bitmap.recycle() }
    }

    @Test fun defaultOverviewShowsMetricsAndExpandableDetailsWithoutNarrative() {
        HardeningTestEnvironment.requireCiEmulator()
        rule.setContent {
            FrameByNavinTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    V172InsightsBody(channel(), emptyList(), emptyList(), emptyMap(),
                        onLinkVideo = {})
                }
            }
        }
        rule.onNodeWithText("Daily Views").assertExists()
        rule.onNodeWithText("Top Videos").assertExists()
        rule.onNodeWithText("YOUR RESULTS").assertDoesNotExist()
        rule.onNodeWithTag("v190-disclosure-audience-opportunities").assertExists()
        rule.onNodeWithTag("v190-disclosure-audience-opportunities").performScrollTo().performClick()
        rule.onNodeWithText("Audience").assertExists()
    }

    @Test fun creatorMetricsKeepDeepToolsBehindDisclosure() {
        HardeningTestEnvironment.requireCiEmulator()
        rule.setContent {
            FrameByNavinTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    V172InsightsBody(channel(), emptyList(), emptyList(), emptyMap(),
                        onLinkVideo = {})
                }
            }
        }
        rule.onNodeWithText("Creator").performClick()
        rule.onNodeWithText("Creator Progress").assertExists()
        rule.onNodeWithTag("v190-disclosure-workflow-patterns").assertExists()
        rule.onNodeWithText("See how your work and channel results connect.").assertDoesNotExist()
    }

    @Test fun revenueShowsCompactMetricsWithoutRedundantShoppingPanel() {
        HardeningTestEnvironment.requireCiEmulator()
        val data = YouTubeRevenueSnapshot(
            period = YouTubeRevenuePeriod.TWENTY_EIGHT_DAYS,
            startDate = "2026-09-01", endDate = "2026-09-28", currencyCode = "INR",
            views = 100, estimatedRevenue = 50.0, estimatedAdRevenue = 10.0,
            playbackBasedCpm = 0.0, impressionCpm = 0.0,
            monetizedPlaybacks = 0, adImpressions = 0,
            trend = emptyList(), fetchedAtMillis = 100L, channelId = "v190-ci-channel",
            evidence = YouTubeRevenueEvidence(
                true, setOf("views", "estimatedRevenue", "estimatedAdRevenue"),
                emptySet(), YouTubeDatasetState.EMPTY, YouTubeDatasetState.EMPTY, emptyList()),
        )
        rule.setContent {
            FrameByNavinTheme {
                V144YouTubeRevenueCard(data, YouTubeRevenuePeriod.TWENTY_EIGHT_DAYS,
                    accessEnabled = true, loading = false, error = null,
                    onPeriod = {}, onRefresh = {})
            }
        }
        // V207-E now emphasizes the channel-wide evidenced summary rather than
        // two equally weighted old metrics. Preserve both revenue transparency
        // and the original anti-clutter assertion.
        rule.onNodeWithText("ESTIMATED REVENUE").assertExists()
        rule.onNodeWithText("Revenue / 1K views").assertExists()
        rule.onNodeWithText("Not an AdSense payout", substring = true).assertExists()
        rule.onNodeWithText("More ad metrics").assertExists()
        rule.onNodeWithText("SHOPPING").assertDoesNotExist()
    }
}
