package com.framebynavin.app.ui

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class P6StudioTourInvitationPolicyTest {
    @Test fun offerRequiresFreshSuccessfulNormalSetup() {
        assertTrue(V207GuidedTourPolicy.offerAfterSetup(false, true, true, 0, false))
        assertFalse(V207GuidedTourPolicy.offerAfterSetup(true, true, true, 0, false))
        assertFalse(V207GuidedTourPolicy.offerAfterSetup(false, false, true, 0, false))
        assertFalse(V207GuidedTourPolicy.offerAfterSetup(false, true, false, 0, false))
        assertFalse(V207GuidedTourPolicy.offerAfterSetup(false, true, true, 0, true))
        assertFalse(V207GuidedTourPolicy.offerAfterSetup(false, true, true, 1, false))
    }
}
