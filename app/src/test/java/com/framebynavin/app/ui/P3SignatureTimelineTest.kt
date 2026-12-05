package com.framebynavin.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs

/** Source-staged only; execute in the consolidated founder-approved QA campaign. */
class P3SignatureTimelineTest {
    @Test fun progressIsBoundedAndMonotonic() {
        val timeline = P3SignatureTimeline
        assertEquals(0f, timeline.smooth(-500L, 100L, 600L), 0f)
        assertEquals(0f, timeline.smooth(100L, 100L, 600L), 0f)
        assertEquals(1f, timeline.smooth(600L, 100L, 600L), 0f)
        var previous = 0f
        for (time in 0L..4000L) {
            val next = timeline.smooth(time, 100L, 600L)
            assertTrue(next >= previous)
            assertTrue(next in 0f..1f)
            previous = next
        }
    }

    @Test fun panelEntrancesUseApprovedTimingAndFinishAtOriginalGeometry() {
        val timeline = P3SignatureTimeline
        assertEquals(listOf(100L, 300L, 510L), timeline.panels.map { it.start })
        assertEquals(listOf(1690L, 1840L, 2050L), timeline.panels.map { it.end })
        assertTrue(timeline.top(450L) > timeline.middle(450L))
        assertTrue(timeline.middle(700L) > timeline.lower(700L))
        for (index in timeline.panels.indices) {
            val spec = timeline.panels[index]
            val initial = timeline.panel(spec.start, index)
            assertEquals(spec.x, initial.x, 0f)
            assertEquals(spec.y, initial.y, 0f)
            assertEquals(spec.rotation, initial.rotation, 0f)
            assertEquals(0f, initial.opacity, 0f)
            assertEquals(1f, timeline.panel(spec.start + 620L, index).opacity, 0f)
            val settled = timeline.panel(3100L, index)
            assertEquals(0f, settled.x, 0f)
            assertEquals(0f, settled.y, 0f)
            assertEquals(0f, settled.rotation, 0f)
            assertEquals(1f, settled.scale, 0f)
            assertEquals(1f, settled.opacity, 0f)
            assertEquals(0f, settled.highlight, 0f)
            var previous = timeline.panel(0L, index)
            for (time in 1L..4000L) {
                val next = timeline.panel(time, index)
                assertTrue(next.opacity >= previous.opacity)
                assertTrue(next.opacity in 0f..1f)
                assertTrue(next.highlight in 0f..1f)
                assertTrue(abs(next.x - previous.x) < .2f)
                assertTrue(abs(next.y - previous.y) < .2f)
                previous = next
            }
        }
    }

    @Test fun typographyAndStillFrameFollowFourSecondContract() {
        val t = P3SignatureTimeline
        assertEquals(0f, t.wordmark(1680L), 0f)
        assertEquals(1f, t.wordmark(2670L), 0f)
        assertEquals(0f, t.tagline(2240L), 0f)
        assertEquals(1f, t.tagline(3100L), 0f)
        assertEquals(1f, t.spine(2210L), 0f)
        assertEquals(1f, t.markScale(2520L), 0f)
        assertEquals(0f, t.compositionY(2450L), 0f)
        assertEquals(t.light(3450L), t.light(4000L), 0f)
        assertEquals(4000L, t.DURATION_MS)
        assertEquals(350L, t.REDUCED_DURATION_MS)
    }
}
