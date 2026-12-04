package com.framebynavin.app.cloud

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.framebynavin.app.data.HardeningTestEnvironment
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

/** Disposable emulator only; uses synthetic cursor IDs and no network. */
@RunWith(AndroidJUnit4::class)
class PersonalCloudRecoveryReviewFenceDeviceTest {
    @Test fun durableFenceRejectsOtherAccountStaleReviewAndOrdinarySyncReceipt() {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val owner = "11111111-1111-4111-8111-111111111111"
        val other = "22222222-2222-4222-8222-222222222222"
        val a = "a".repeat(64)
        val b = "b".repeat(64)
        val cursor = PersonalCloudCursor(app)
        check(cursor.ownerUserId() == null && cursor.pendingReviewToken() == null)
        cursor.record(owner, a, 1L)
        val token = cursor.beginReviewedReplacement(owner, null)
        val restarted = PersonalCloudCursor(app)
        assertEquals(owner, restarted.ownerUserId())
        assertEquals(token, restarted.pendingReviewToken())
        assertEquals(a, restarted.lastHash(owner))
        assertEquals(1L, restarted.lastRevision(owner))
        assertTrue(runCatching { restarted.record(owner, b, 2L) }.isFailure)
        assertTrue(runCatching { restarted.beginReviewedReplacement(other, token) }.isFailure)
        assertTrue(runCatching { restarted.beginReviewedReplacement(owner, null) }.isFailure)
        assertTrue(runCatching { restarted.record(owner, b, 2L, "stale") }.isFailure)
        val fresh = restarted.beginReviewedReplacement(owner, token)
        assertNotEquals(token, fresh)
        assertTrue(runCatching { cursor.record(owner, b, 2L, token) }.isFailure)
        assertEquals(fresh, cursor.pendingReviewToken())
        restarted.record(owner, b, 2L, fresh)
        assertNull(cursor.pendingReviewToken())
        assertEquals(b, cursor.lastHash(owner))
        assertEquals(2L, cursor.lastRevision(owner))
        assertEquals(owner, cursor.ownerUserId())
    }

    @Test fun firstApprovedReplacementBindsPreviouslyUnboundWorkspaceBeforeNativeWrites() {
        HardeningTestEnvironment.requireCiEmulator()
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext
        val cursor = PersonalCloudCursor(app)
        check(cursor.ownerUserId() == null && cursor.pendingReviewToken() == null)
        val owner = "33333333-3333-4333-8333-333333333333"
        val token = cursor.beginReviewedReplacement(owner, null)
        assertEquals(owner, PersonalCloudCursor(app).ownerUserId())
        assertEquals(token, PersonalCloudCursor(app).pendingReviewToken())
        assertNull(cursor.lastHash(owner))
        assertNull(cursor.lastRevision(owner))
        assertTrue(runCatching { cursor.record(owner, "a".repeat(64), null, token) }.isFailure)
        assertEquals(token, cursor.pendingReviewToken())
    }
}
