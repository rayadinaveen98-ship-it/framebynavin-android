package com.framebynavin.app.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Source staged only; run in the consolidated founder-approved QA campaign. */
class P6CreatorEntryPolicyTest {
    @Test fun onlySuccessfulSetupWithoutExternalTargetShowsTransition() {
        assertTrue(P6CreatorEntryPolicy.eligible(true, true, true, false))
        assertFalse(P6CreatorEntryPolicy.eligible(false, true, true, false))
        assertFalse(P6CreatorEntryPolicy.eligible(true, false, true, false))
        assertFalse(P6CreatorEntryPolicy.eligible(true, true, false, false))
        assertFalse(P6CreatorEntryPolicy.eligible(true, true, true, true))
    }

    @Test fun onlyCompletedProfilesOnNormalLaunchUseReturningDissolve() {
        assertTrue(P6CreatorEntryPolicy.returningEligible(true, true, false))
        assertFalse(P6CreatorEntryPolicy.returningEligible(false, true, false))
        assertFalse(P6CreatorEntryPolicy.returningEligible(true, false, false))
        assertFalse(P6CreatorEntryPolicy.returningEligible(true, true, true))
    }

    @Test fun approvedTimingAndReducedMotionAreExact() {
        assertEquals(480L, P6CreatorEntryPolicy.DURATION_MS)
        assertEquals(0L, P6CreatorEntryPolicy.REDUCED_MOTION_MS)
        assertEquals(350L, P6CreatorEntryPolicy.RETURNING_OVERLAP_MS)
        assertEquals(3650L, P6CreatorEntryPolicy.RETURNING_START_MS)
        assertEquals(1f, P6CreatorEntryPolicy.returningWelcomeAlpha(3650L), 0f)
        assertEquals(0f, P6CreatorEntryPolicy.returningWelcomeAlpha(4000L), 0f)
        var previous = 1f
        for (t in 0L..4100L) {
            val alpha = P6CreatorEntryPolicy.returningWelcomeAlpha(t)
            assertTrue(alpha in 0f..1f)
            assertTrue(alpha <= previous)
            previous = alpha
        }
    }
}
