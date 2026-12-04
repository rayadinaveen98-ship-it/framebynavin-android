package com.framebynavin.app.cloud

import org.junit.Assert.assertThrows
import org.junit.Test

class CloudConflictReviewTest {
    private val identity = CloudWorkIdentity("account-a", 7L)
    private val local = "a".repeat(64)
    private val remote = "b".repeat(64)
    private val review = CloudConflictReview(identity.userId, identity.generation,
        local, 4L, remote, identity.userId, "personal")

    @Test fun exactReviewAccepted() {
        review.requireCurrent(identity, local, 4L, remote, identity.userId, "personal")
    }

    @Test fun staleAccountGenerationCopyRevisionOrDomainRejected() {
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(CloudWorkIdentity("account-b", 7L), local, 4L, remote, identity.userId, "personal")
        }
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(identity.copy(generation = 8L), local, 4L, remote, identity.userId, "personal")
        }
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(identity, "c".repeat(64), 4L, remote, identity.userId, "personal")
        }
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(identity, local, 5L, remote, identity.userId, "personal")
        }
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(identity, local, 4L, "d".repeat(64), identity.userId, "personal")
        }
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(identity, local, 4L, remote, "different-workspace", "personal")
        }
        assertThrows(IllegalStateException::class.java) {
            review.requireCurrent(identity, local, 4L, remote, identity.userId, "creator")
        }
    }

    @Test fun creatorReviewCannotAuthorizePersonalOrChangedCreatorRevision() {
        val creator = review.copy(domain = "creator")
        creator.requireCurrent(identity, local, 4L, remote, identity.userId, "creator")
        assertThrows(IllegalStateException::class.java) {
            creator.requireCurrent(identity, local, 4L, remote, identity.userId, "personal")
        }
        // Same content hash at a later revision is still a different review.
        assertThrows(IllegalStateException::class.java) {
            creator.requireCurrent(identity, local, 5L, remote, identity.userId, "creator")
        }
    }

    @Test fun absentRemoteCannotBecomeNewHeadWithoutFreshReview() {
        val absent = review.copy(remoteRevision = 0L, remoteSha256 = null)
        absent.requireCurrent(identity, local, 0L, null, identity.userId, "personal")
        assertThrows(IllegalStateException::class.java) {
            absent.requireCurrent(identity, local, 1L, remote, identity.userId, "personal")
        }
    }
}
