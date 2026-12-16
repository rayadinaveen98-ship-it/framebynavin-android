#!/usr/bin/env bash
set -euo pipefail
target=com.framebynavin.app.lab
runner="$target.test/androidx.test.runner.AndroidJUnitRunner"
out=output/d33/runtime
pair=output/d33/apks
mkdir -p "$out/screens"
# Refuse a non-disposable device or a non-Lab install before resetting any state.
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = 1
hardware="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hardware" == ranchu || "$hardware" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
test "$(adb shell settings get global airplane_mode_on | tr -d '\r')" = 1
finish() {
  adb logcat -d > "$out/logcat.txt" 2>&1 || true
  adb shell wm size reset >/dev/null 2>&1 || true
  adb shell wm density reset >/dev/null 2>&1 || true
}
trap finish EXIT
(cd "$pair" && sha256sum -c SHA256SUMS)
adb install -r "$pair/app.apk"
adb install -r "$pair/test.apk"
adb shell pm list instrumentation | tee "$out/instrumentation.txt"
grep -Fq "$runner (target=$target)" "$out/instrumentation.txt"

failed=0
visual_profile=default
run_one() {
  local cls="$1" method="$2" directory="${3:-}" images="${4:-}" scene
  local name="${cls##*.}-$method" log
  log="$out/$name.txt"
  if adb shell pm clear "$target" | grep -Fq Success &&
    timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
      -e backlotVisualProfile "$visual_profile" -e class "$cls#$method" "$runner" | tee "$log" &&
    grep -Eq '^OK \(1 test\)[[:space:]]*$' "$log" &&
    ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then
    echo "PASS: $cls#$method" | tee -a "$out/result.txt"
    if [[ -n "$images" ]]; then
      IFS=, read -r -a scenes <<< "$images"
      for scene in "${scenes[@]}"; do
        if ! adb pull "/sdcard/Android/data/$target/files/$directory/$scene.png" "$out/screens/$scene.png" ||
           ! python3 -c 'import pathlib,sys; b=pathlib.Path(sys.argv[1]).read_bytes(); assert len(b)>10000 and b.startswith(b"\x89PNG\r\n\x1a\n")' "$out/screens/$scene.png"; then
          echo "FAIL: native screenshot $scene missing or invalid" | tee -a "$out/result.txt"
          failed=1
        fi
      done
    fi
  else
    echo "FAIL: $cls#$method" | tee -a "$out/result.txt"
    adb exec-out screencap -p > "$out/$name-failure.png" || true
    failed=1
  fi
}

case "${1:-}" in
  phase4-phone)
    adb shell wm size | tee "$out/phone-size.txt"
    adb shell wm density | tee "$out/phone-density.txt"
    run_one 'com.framebynavin.app.ui.V145GuideAssetDecodeTest' 'everyActiveGuidePose_decodesOnAndroid'
    run_one 'com.framebynavin.app.ui.V145GuideAssetDecodeTest' 'phase4DisplayPosesKeepDistinctIdentityAndTransparentFullSize'
    run_one 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest' 'localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding' 'phase4-native' 'spark-companion,spark-setup,spark-home'
    run_one 'com.framebynavin.app.ui.V294VisualAuditDeviceTest' 'personalMyDayEmpty' 'v294-visual-audit' '02-personal-my-day-empty,02b-personal-my-day-single-spaces'
    run_one 'com.framebynavin.app.ui.V190InsightsUiTest' 'connectedReportingPrecedesProgressAndPeriodRemainsInteractive' 'phase4-native' 'insights-channel-periods-overview,insights-progress-below-analytics'
    ;;
  phase4-tablet)
    adb shell wm size 1600x2200
    adb shell wm density 240
    adb shell wm size | tee "$out/tablet-size.txt"
    adb shell wm density | tee "$out/tablet-density.txt"
    grep -Fxq "Override size: 1600x2200" "$out/tablet-size.txt"
    grep -Fxq "Override density: 240" "$out/tablet-density.txt"
    run_one 'com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest' 'phase4MiraSetupAndHomeKeepTheSameIdentity' 'phase4-native' 'mira-companion,mira-setup,mira-home,mira-home-companion'
    sheet_window="$out/screens/mira-home-companion-window.png"
    adb pull "/sdcard/Android/data/$target/files/phase4-native/mira-home-companion-window.png" "$sheet_window" || failed=1
    python3 -c 'import pathlib,sys,struct; b=pathlib.Path(sys.argv[1]).read_bytes(); assert b.startswith(b"\x89PNG\r\n\x1a\n") and min(struct.unpack(">II",b[16:24]))>=200' "$sheet_window" || failed=1
    run_one 'com.framebynavin.app.ui.V197BottomNavigationUiTest' 'navigationBarIsOnscreenWithLargeAccessibilityFont'
    run_one 'com.framebynavin.app.ui.V197AdaptiveWorkspaceUiTest' 'scriptFooterActionsAreFullyInsideViewport'
    run_one 'com.framebynavin.app.ui.V190InsightsUiTest' 'connectedReportingPrecedesProgressAndPeriodRemainsInteractive' 'phase4-native' 'insights-channel-periods-overview,insights-progress-below-analytics'
    ;;
  phase4-adaptive)
    visual_profile=compact
    adb shell wm size 945x2050
    adb shell wm size | tee "$out/compact-size.txt"
    adb shell wm density | tee "$out/compact-density.txt"
    grep -Fxq "Override size: 945x2050" "$out/compact-size.txt"
    # This shard uses existing in-app double-font fixtures; do not globally stack font scaling.
    run_one 'com.framebynavin.app.ui.Phase3HomeCompositionReviewTest' 'bilingualWorkingProjectAtDoubleFontRetainsPrimaryActionsAndHub' 'phase4-native' 'phase4-bilingual-200-up-next-collapsed,phase4-bilingual-200-up-next-expanded'
    run_one 'com.framebynavin.app.ui.Phase3SmartNextMoveUiTest' 'manualProjectChoiceSurvivesRankChangeAndContinueNeverStartsIt'
    run_one 'com.framebynavin.app.ui.V220HomeConsolidationUiTest' 'nextMoveHasNoDuplicateStartAndContinueOpensSelectedProject'
    run_one 'com.framebynavin.app.ui.V197SettingsOnboardingUiTest' 'enlargedOnboardingFooterStacksActionsAndPreservesCallbacks'
    run_one 'com.framebynavin.app.ui.V2215CompanionAccessibilityUiTest' 'accessibleCardAlwaysKeepsAllActionsAndExplanationReachable'
    ;;
  phase4-reminders)
    run_one 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest' 'creatorRespondedCannotReplayPreviouslyQueuedAudibleRetry'
    run_one 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest' 'creatorCancelledOrStaleTokenCannotRearmAudio'
    run_one 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest' 'personalSnoozeRotatesTokenAndCancelsOldAutomaticRetry'
    run_one 'com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest' 'failedCreatorRecoveryCannotBlockPersonalOrIdeas'
    run_one 'com.framebynavin.app.personal.V282PersonalAutomaticRetryDeviceTest' 'doneCancelsPendingAutoRetryAndOldTokenCannotRingAgain'
    run_one 'com.framebynavin.app.personal.V279PersonalFullScreenNotificationTest' 'alarmHasFullScreenIntentOnlyWhenGrantedAndNotFollowUp'
    run_one 'com.framebynavin.app.personal.V279LockedPersonalAlertUiTest' 'lockedScreenShowsOnlyGenericAlarmAndNoActions'
    run_one 'com.framebynavin.app.personal.V279LockedPersonalAlertUiTest' 'unlockedScreenRestoresSecureTitleAndActions'
    run_one 'com.framebynavin.app.reminders.V277VoiceMusicPreviewDeviceTest' 'musicPreviewStartsAndStopsWithoutReminderSideEffects'
    run_one 'com.framebynavin.app.reminders.V277VoiceMusicPreviewDeviceTest' 'voicePreviewIsShortGenericTextWithHardStop'
    run_one 'com.framebynavin.app.personal.V281PersonalPlaybackBackupTest' 'portableCodecPreservesPerReminderPlaybackConfiguration'
    ;;
  phase4-integrity)
    run_one 'com.framebynavin.app.data.V208PortableBackupIntegrityTest' 'freshPortableExportPreviewsAllMediaBeforeClaimingValid'
    run_one 'com.framebynavin.app.data.V208PortableBackupIntegrityTest' 'tamperedMediaChecksumFailsBeforeAnyRestore'
    run_one 'com.framebynavin.app.personal.V226PersonalBackupTransferTest' 'verifiedRestoreResetsOldActionTokensAndLeavesCreatorProjectsUntouched'
    run_one 'com.framebynavin.app.data.V344UnifiedRestoreJournalAndroidTest' 'durableCheckpointsClassifyPartialCreatorAndPersonalWrites'
    run_one 'com.framebynavin.app.data.V390ReviewedCreatorDeletionDeviceTest' 'exactRemovalPersistsCleanupIntentAndRejectsIdReuseUntilReplay'
    run_one 'com.framebynavin.app.personal.V389PersonalDeletionReferencesDeviceTest' 'retainsJournalAndUnlinksOnlyAbsentReviewedReminder'
    run_one 'com.framebynavin.app.data.V367UnifiedCreatorOriginalVoiceSafetyAndroidTest' 'originalLocalVoiceMustExactlyMatchEncryptedOriginalArchive'
    run_one 'com.framebynavin.app.ui.V294FirstRunEmptyStateDeviceTest' 'newInstallAndCreatorStartupDoNotCreateExampleWork'
    ;;
  *) echo "Unknown Phase 4 shard" >&2; exit 2 ;;
esac
find "$out/screens" -type f -name '*.png' -print | sort | tee "$out/screen-inventory.txt"
exit "$failed"
