package com.framebynavin.app.ui

import org.junit.Assert.*
import org.junit.Test

class P5LivingStudioPolicyTest {
    @Test fun automaticExpressionHasBoundedThinkingAndNoEarlyCelebration() {
        val p = P5LivingStudioPolicy
        assertEquals(P5CompanionPose.WELCOME, p.pose(0L, false, false))
        assertEquals(P5CompanionPose.WELCOME, p.pose(7999L, false, false))
        assertEquals(P5CompanionPose.THINKING, p.pose(8000L, false, false))
        assertEquals(P5CompanionPose.THINKING, p.pose(10499L, false, false))
        assertEquals(P5CompanionPose.WELCOME, p.pose(10500L, false, false))
        assertEquals(P5CompanionPose.WELCOME, p.pose(8500L, false, true))
        assertEquals(P5CompanionPose.CELEBRATE, p.pose(0L, true, false))
        assertEquals(P5CompanionPose.CELEBRATE, p.pose(0L, true, true))
    }

    @Test fun celebrationDoesNotOverrideAccountOrCompletedSetupRoute() {
        val p = P5LivingStudioPolicy
        for (gate in P6aUnifiedFirstRunGate.entries) {
            assertEquals(gate == P6aUnifiedFirstRunGate.COMPANION, p.showGate(gate, false))
            assertEquals(gate == P6aUnifiedFirstRunGate.COMPANION ||
                gate == P6aUnifiedFirstRunGate.FIVE_PAGE_SETUP, p.showGate(gate, true))
        }
        assertEquals(700L, p.celebrationMs(false))
        assertEquals(350L, p.celebrationMs(true))
    }
}
