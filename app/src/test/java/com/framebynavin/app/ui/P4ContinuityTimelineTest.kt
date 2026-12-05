package com.framebynavin.app.ui

import org.junit.Assert.*
import org.junit.Test
import kotlin.math.abs

/** Source staged; run with the consolidated Android/JVM acceptance campaign. */
class P4ContinuityTimelineTest {
    @Test fun eligibilityPreservesExistingFirstRunRules() {
        for (external in listOf(false, true))
            for (account in listOf(false, true))
                for (setup in listOf(false, true))
                    for (profile in listOf(false, true))
                        for (session in listOf(false, true))
                            assertEquals(!external && !session && !account && !(setup && profile),
                                P4LivingContinuityPolicy.eligible(external, account, setup, profile, session))
    }
    @Test fun approvedTransferUsesThreeContinuousIndependentPaths() {
        val t = P4ContinuityTimeline
        assertEquals(4000L, t.TRANSFER_START_MS)
        assertEquals(5650L, t.TOTAL_MS)
        assertEquals(listOf(4000L, 4080L, 4160L), t.specs.map { it.start })
        assertEquals(listOf(5210L, 5340L, 5440L), t.specs.map { it.end })
        for (i in t.specs.indices) {
            val start = t.panel(4000L, i)
            val end = t.panel(5650L, i)
            assertEquals(P4ContinuityTimeline.Frame(0f, 0f, 0f, 0f, 1f, 0f), start)
            assertEquals(P4ContinuityTimeline.Frame(1f, 0f, 0f, 0f, 1f, 0f), end)
            var previous = start
            for (ms in 4001L..5650L) {
                val next = t.panel(ms, i)
                assertTrue(next.progress >= previous.progress)
                assertTrue(abs(next.x - previous.x) < .3f)
                assertTrue(abs(next.y - previous.y) < .3f)
                assertTrue(abs(next.rotation - previous.rotation) < .1f)
                previous = next
            }
        }
        assertTrue(t.panel(4650L, 0).x < 0f)
        assertTrue(t.panel(4650L, 1).x > 0f)
        assertTrue(t.panel(4650L, 2).x < 0f)
        assertEquals(1f, t.spine(4000L), 0f)
        assertEquals(1f, t.spine(5440L), 0f)
        assertEquals(0f, t.wordmark(4470L), 0f)
        assertEquals(0f, t.tagline(4340L), 0f)
        assertEquals(0f, t.headline(4600L), 0f)
        assertEquals(1f, t.headline(5380L), 0f)
        assertEquals(0f, t.actions(4820L), 0f)
        assertEquals(1f, t.actions(5650L), 0f)
    }
}
