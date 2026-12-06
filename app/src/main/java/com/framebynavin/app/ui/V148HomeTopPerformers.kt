package com.framebynavin.app.ui

import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.framebynavin.app.ui.theme.CinemaLine
import com.framebynavin.app.ui.theme.CinemaSurface
import com.framebynavin.app.ui.theme.MutedGold
import com.framebynavin.app.ui.theme.MutedText
import com.framebynavin.app.ui.theme.ProjectorIvory
import com.framebynavin.app.ui.theme.SuccessGreen
import com.framebynavin.app.youtube.YouTubeVideoPerformance
import java.util.Locale
import kotlin.math.abs

/**
 * Calm, user-driven Top 3 carousel for Home. Ranking is supplied by the same
 * YouTubeInsightEngine.videoPerformance source used by Insights.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun V148HomeTopPerformers(
    performances: List<YouTubeVideoPerformance>,
    onOpenVideo: (String) -> Unit,
) {
    val top = performances.take(3)
    if (top.isEmpty()) return

    val pager = rememberPagerState(pageCount = { top.size })
    Column(Modifier.fillMaxWidth()) {
        Text("TOP PERFORMERS", color = MutedGold, fontSize = 11.sp, fontWeight = FontWeight.Black, letterSpacing = 1.1.sp)
        Spacer(Modifier.height(8.dp))
        HorizontalPager(
            state = pager,
            key = { page -> top[page].video.videoId },
            modifier = Modifier.fillMaxWidth(),
            pageSpacing = 10.dp,
            userScrollEnabled = top.size > 1,
        ) { page ->
            val performance = top[page]
            V148HomePerformerCard(
                rank = page + 1,
                performance = performance,
                onClick = { onOpenVideo(performance.video.videoId) },
            )
        }
        if (top.size > 1) {
            Spacer(Modifier.height(7.dp))
            P6HomePagerDots(pager.currentPage, top.size)
        }
    }
}

@Composable
private fun V148HomePerformerCard(
    rank: Int,
    performance: YouTubeVideoPerformance,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(17.dp),
        color = CinemaSurface,
        border = BorderStroke(1.dp, CinemaLine),
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            V148YouTubeThumbnail(
                videoId = performance.video.videoId,
                rank = rank,
                modifier = Modifier.width(126.dp).aspectRatio(16f / 9f),
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    performance.video.title,
                    color = ProjectorIvory,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(5.dp))
                Text(
                    "${v148HomeCompact(performance.video.periodViews)} views · ${v148HomeSigned(performance.video.netSubscribers)} subs",
                    color = MutedText,
                    fontSize = 10.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val baseline = when {
                    performance.baselineMultiple <= 0 -> "Learning your usual"
                    performance.baselineMultiple >= 1.0 -> "${((performance.baselineMultiple - 1.0) * 100).toInt()}% above usual"
                    else -> "${abs(((performance.baselineMultiple - 1.0) * 100).toInt())}% below usual"
                }
                Text(
                    baseline,
                    color = if (performance.baselineMultiple >= 1.05) SuccessGreen else MutedGold,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            }
        }
    }
}

private fun v148HomeCompact(value: Long): String = when {
    abs(value) >= 1_000_000_000L -> String.format(Locale.US, "%.1fB", value / 1_000_000_000.0)
    abs(value) >= 1_000_000L -> String.format(Locale.US, "%.1fM", value / 1_000_000.0)
    abs(value) >= 1_000L -> String.format(Locale.US, "%.1fK", value / 1_000.0)
    else -> value.toString()
}

private fun v148HomeSigned(value: Long): String = if (value > 0) "+${v148HomeCompact(value)}" else v148HomeCompact(value)
