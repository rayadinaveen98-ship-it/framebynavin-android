package com.framebynavin.app.cloud

import org.junit.Assert.*
import org.junit.Test

class CreatorExactContinuityPolicyTest {
    private val a = "a".repeat(64)
    private val b = "b".repeat(64)
    private val c = "c".repeat(64)

    @Test fun knownMissingOrRegressedHeadCannotBeRecreatedOrRestored() {
        assertThrows(IllegalStateException::class.java) {
            CreatorExactContinuityPolicy.decide(b,null,null,a,2)
        }
        assertThrows(IllegalStateException::class.java) {
            CreatorExactContinuityPolicy.decide(b,a,1,a,2)
        }
        assertThrows(IllegalStateException::class.java) {
            CreatorExactContinuityPolicy.decide(b,c,2,a,2)
        }
    }

    @Test fun sameHashNewerRevisionDoesNotAuthorizeAutomaticOverwrite() {
        assertEquals(CreatorCloudReconciliationAction.REQUIRE_CHOICE,
            CreatorExactContinuityPolicy.decide(b,a,3,a,1))
        assertEquals(CreatorCloudReconciliationAction.UPLOAD_LOCAL,
            CreatorExactContinuityPolicy.decide(b,a,1,a,1))
    }

    @Test fun incomingCloudChangesRequireReviewEvenOnUnboundPhone() {
        assertEquals(CreatorCloudReconciliationAction.REQUIRE_CHOICE,
            CreatorExactContinuityPolicy.decide(a,b,1,"",0))
        assertEquals(CreatorCloudReconciliationAction.REQUIRE_CHOICE,
            CreatorExactContinuityPolicy.decide(a,b,2,a,1))
        assertEquals(CreatorCloudReconciliationAction.NO_CHANGE,
            CreatorExactContinuityPolicy.decide(a,a,3,a,1))
        assertEquals(CreatorCloudReconciliationAction.UPLOAD_LOCAL,
            CreatorExactContinuityPolicy.decide(a,null,null,"",0))
    }
}
