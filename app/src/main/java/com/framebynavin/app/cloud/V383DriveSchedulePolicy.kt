package com.framebynavin.app.cloud

/** Future scheduler contract, not an active WorkManager schedule. */
internal enum class V383DriveCadence(val intervalHours: Long?) {
    OFF(null), DAILY(24L), WEEKLY(168L),
}

internal enum class V383DriveScheduleReadiness {
    OFF, RECOVERY_BLOCKED, ACCOUNT_REQUIRED, ACCOUNT_MISMATCH,
    AUTHORIZATION_REQUIRED, KEY_REQUIRED, NOT_CERTIFIED, READY,
}

internal object V383DriveSchedulePolicy {
    fun evaluate(
        cadence: V383DriveCadence,
        currentUserId: String?,
        optedInUserId: String?,
        identityVerified: Boolean,
        wrappedKeyAvailable: Boolean,
        recoveryBlocked: Boolean,
        implementationCertified: Boolean,
    ): V383DriveScheduleReadiness = when {
        cadence == V383DriveCadence.OFF -> V383DriveScheduleReadiness.OFF
        recoveryBlocked -> V383DriveScheduleReadiness.RECOVERY_BLOCKED
        currentUserId.isNullOrBlank() || optedInUserId.isNullOrBlank() ->
            V383DriveScheduleReadiness.ACCOUNT_REQUIRED
        currentUserId != optedInUserId -> V383DriveScheduleReadiness.ACCOUNT_MISMATCH
        !identityVerified -> V383DriveScheduleReadiness.AUTHORIZATION_REQUIRED
        !wrappedKeyAvailable -> V383DriveScheduleReadiness.KEY_REQUIRED
        !implementationCertified -> V383DriveScheduleReadiness.NOT_CERTIFIED
        else -> V383DriveScheduleReadiness.READY
    }
}
