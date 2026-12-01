package com.framebynavin.app.cloud

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class V383DriveSchedulePolicyTest {
    private fun evaluate(
        cadence: V383DriveCadence = V383DriveCadence.DAILY,
        current: String? = "a",
        opted: String? = "a",
        identity: Boolean = true,
        key: Boolean = true,
        recovery: Boolean = false,
        certified: Boolean = true,
    ) = V383DriveSchedulePolicy.evaluate(cadence, current, opted, identity, key, recovery, certified)

    @Test fun offAndIntervals() {
        assertEquals(V383DriveScheduleReadiness.OFF, evaluate(cadence = V383DriveCadence.OFF))
        assertEquals(24L, V383DriveCadence.DAILY.intervalHours)
        assertEquals(168L, V383DriveCadence.WEEKLY.intervalHours)
    }

    @Test fun failClosedUntilAllRequirementsPass() {
        assertEquals(V383DriveScheduleReadiness.RECOVERY_BLOCKED, evaluate(recovery = true))
        assertEquals(V383DriveScheduleReadiness.ACCOUNT_REQUIRED, evaluate(current = null))
        assertEquals(V383DriveScheduleReadiness.ACCOUNT_MISMATCH, evaluate(current = "b"))
        assertEquals(V383DriveScheduleReadiness.AUTHORIZATION_REQUIRED, evaluate(identity = false))
        assertEquals(V383DriveScheduleReadiness.KEY_REQUIRED, evaluate(key = false))
        assertEquals(V383DriveScheduleReadiness.NOT_CERTIFIED, evaluate(certified = false))
        assertEquals(V383DriveScheduleReadiness.READY, evaluate())
    }

    @Test fun onlyTrustedUploadLocation() {
        V383DriveBinaryApi.requireUploadLocation("https://www.googleapis.com/upload/drive/v3/files?upload_id=abc")
        listOf(
            "http://www.googleapis.com/upload/drive/v3/files?upload_id=abc",
            "https://www.googleapis.com.evil.example/upload/drive/v3/files?upload_id=abc",
            "https://www.googleapis.com@evil.example/upload/drive/v3/files?upload_id=abc",
            "https://www.googleapis.com/other?upload_id=abc",
            "https://www.googleapis.com:444/upload/drive/v3/files?upload_id=abc"
        ).forEach { assertTrue(runCatching { V383DriveBinaryApi.requireUploadLocation(it) }.isFailure) }
    }
}
