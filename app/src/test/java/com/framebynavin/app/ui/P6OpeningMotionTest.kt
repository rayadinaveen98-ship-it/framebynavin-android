package com.framebynavin.app.ui

import org.junit.Assert.*
import org.junit.Test

/** Source-staged tests. No native build or test execution in the design package. */
class P6OpeningMotionTest {
    @Test fun approvedOpeningTimingsStayStable() {
        assertEquals(4000L, P3SignatureTimeline.DURATION_MS)
        assertEquals(5650L, P4ContinuityTimeline.TOTAL_MS)
        assertEquals(700, P6OpeningMotion.HANDOFF_MS)
        assertEquals(465, P6OpeningMotion.PAGE_MS)
        assertEquals(350, P6OpeningMotion.PROGRESS_MS)
    }
    @Test fun pageTransitionDirectionAndProgress() {
        assertEquals(1, P6OpeningMotion.direction(0, 1))
        assertEquals(-1, P6OpeningMotion.direction(4, 3))
        assertEquals("01 / 05", P6OpeningMotion.stepLabel(0))
        assertEquals("05 / 05", P6OpeningMotion.stepLabel(4))
    }
}
