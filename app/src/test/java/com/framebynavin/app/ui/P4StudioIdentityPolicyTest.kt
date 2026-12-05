package com.framebynavin.app.ui

import org.junit.Assert.*
import org.junit.Test

/** Source-staged only, to be executed in consolidated QA. */
class P4StudioIdentityPolicyTest {
    @Test fun compactLogoHasExactApprovedEndpoints() {
        val a = P4StudioIdentityPolicy.geometry(0f)
        val b = P4StudioIdentityPolicy.geometry(1f)
        assertEquals(130f, a.markDp, .0001f)
        assertEquals(156f, a.centerY, .0001f)
        assertEquals(.36f, a.headerFraction, .0001f)
        assertEquals(86f, b.markDp, .0001f)
        assertEquals(85.8f, b.centerY, .0001f)
        assertEquals(.21f, b.headerFraction, .0001f)
        assertEquals(a, P4StudioIdentityPolicy.geometry(-1f))
        assertEquals(b, P4StudioIdentityPolicy.geometry(2f))
    }

    @Test fun livePreviewDoesNotClaimAccountOrModifyInput() {
        assertEquals(P4StudioIdentityPolicy.Preview("C", "Your name", "@yourusername"),
            P4StudioIdentityPolicy.preview("", ""))
        assertEquals(P4StudioIdentityPolicy.Preview("A", "Alex Morgan", "@alexcreates"),
            P4StudioIdentityPolicy.preview(" Alex Morgan ", "alexcreates"))
        assertEquals("🎬", P4StudioIdentityPolicy.preview("🎬 Creator", "creator").initial)
    }

    @Test fun claimRequiresSessionValidNameAndUsernameAndNotBusy() {
        val p = P4StudioIdentityPolicy
        assertTrue(p.canClaim(true, false, true, "Alex", "abc_123"))
        assertFalse(p.canClaim(true, false, false, "Alex", "abc_123"))
        assertFalse(p.canClaim(true, true, true, "Alex", "abc_123"))
        assertFalse(p.canClaim(false, false, true, "Alex", "abc_123"))
        assertFalse(p.canClaim(true, false, true, " ", "abc_123"))
        for (id in listOf("ab", "ABC", "a-b", "a b", "a".repeat(25))) {
            assertFalse(p.canClaim(true, false, true, "Alex", id))
        }
    }

    @Test fun registrationStatusReflectsRealFlags() {
        assertEquals("Continue with Google", P4StudioIdentityPolicy.googleLabel(false, false))
        assertEquals("Connecting…", P4StudioIdentityPolicy.googleLabel(true, false))
        assertEquals("Verifying account…", P4StudioIdentityPolicy.googleLabel(true, true))
    }
}
