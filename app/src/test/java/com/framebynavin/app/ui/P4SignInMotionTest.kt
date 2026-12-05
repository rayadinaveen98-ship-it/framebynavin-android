package com.framebynavin.app.ui

import org.junit.Assert.*
import org.junit.Test

/** Source-stage only. Native visual and credential flow checks are separate. */
class P4SignInMotionTest {
    @Test fun contentOnlyTimingFitsApproved360ms() {
        assertEquals(360, P4SignInMotion.DURATION_MS)
        assertEquals(P4SignInMotion.DURATION_MS, P4SignInMotion.IN_DELAY_MS + P4SignInMotion.IN_MS)
        assertEquals(234, P4SignInMotion.OUT_MS)
        assertEquals(0f, P4SignInMotion.easing.transform(0f), .0001f)
        assertEquals(1f, P4SignInMotion.easing.transform(1f), .0001f)
    }

    @Test fun statusReflectsRealBusyAndVerificationFlags() {
        assertEquals("Sign in with Google", P4SignInMotion.label(false, false))
        assertEquals("Sign in with Google", P4SignInMotion.label(false, true))
        assertEquals("Connecting…", P4SignInMotion.label(true, false))
        assertEquals("Verifying account…", P4SignInMotion.label(true, true))
    }

    @Test fun cancellationAndBackendErrorAreNotFalseSuccess() {
        assertEquals("Sign-in cancelled", P4SignInMotion.feedback("Google authentication cancelled.").title)
        val error = "Google connected, but we couldn't check your Backlot profile. Retry when the connection is available."
        assertEquals(error, P4SignInMotion.feedback(error).detail)
        assertEquals(P4AccountEntryStep.CHOICE, P4AccountEntryPolicy.backFrom(P4AccountEntryStep.SIGN_IN))
    }
}
