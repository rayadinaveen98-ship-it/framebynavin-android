#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g3continuity/runtime
trap 'adb logcat -d > output/g3continuity/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
adb install -r output/g3continuity/apks/app.apk
adb install -r output/g3continuity/apks/test.apk
pkg=com.framebynavin.app.lab
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
adb shell pm list instrumentation | tee output/g3continuity/runtime/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/g3continuity/runtime/instrumentation.txt
failed=0
run_one() {
  local name="$1" cls="$2" log="output/g3continuity/runtime/$1.txt"
  if adb shell pm clear "$pkg" | grep -Fq Success &&
    timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator -e class "$cls" "$runner" | tee "$log" &&
    grep -Eq '^OK \(1 test\)' "$log" &&
    ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then
    echo "PASS: $name" | tee -a output/g3continuity/runtime/result.txt
  else
    failed=1
    echo "FAIL: $name" | tee -a output/g3continuity/runtime/result.txt
  fi
  adb exec-out screencap -p > "output/g3continuity/runtime/$name-post-test.png" || true
}

case "${1:-}" in
  opening)
    run_one first-run com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#localFirstRunThroughCreatorSetupAndReminderHubStaysOutOfOnboarding
    run_one setup-options com.framebynavin.app.ui.V207FirstRunUiTest#fivePageSetupRetainsAllCreatorChoicesAndOptionalPermissions
    run_one setup-back com.framebynavin.app.ui.V207FirstRunUiTest#restoredBackNavigationKeepsSelections
    run_one studio-tour-targets com.framebynavin.app.ui.V207GuidedTourUiTest#guideNavTargetsAreMeasuredInRootOnCurrentLayout
    run_one studio-tour-exit com.framebynavin.app.ui.V207GuidedTourUiTest#optionalCoachHasSixProgressSegmentsAndExplicitExit
    run_one offline-empty com.framebynavin.app.ui.V294FirstRunEmptyStateDeviceTest#newInstallAndCreatorStartupDoNotCreateExampleWork
    ;;
  creator)
    run_one returning-home com.framebynavin.app.ui.V222ColdStartProjectsUiTest#coldStartMutableTaskListLoadsHomeWithoutSwitchingTabs
    run_one idea-project com.framebynavin.app.data.V185IdeaProjectConversionTest#interruptionAtEveryWriteRecoversOneProjectLinkAndRewardWithOriginalAudio
    run_one workspace com.framebynavin.app.data.CW6IntegratedWorkspaceLifecycleAndroidTest#twoProjectsCanRoundTripWithoutStageScriptOrPublicationCrossContamination
    run_one workspace-backup com.framebynavin.app.data.CW6IntegratedWorkspaceLifecycleAndroidTest#trueBackupRestoreRetainsBothProjectsAndRejectsPreRestoreEpoch
    run_one reminder-creator com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest#creatorRespondedCannotReplayPreviouslyQueuedAudibleRetry
    run_one reminder-personal com.framebynavin.app.reminders.V283Phase2ReminderSafetyDeviceTest#personalSnoozeRotatesTokenAndCancelsOldAutomaticRetry
    ;;
  g3)
    run_one drive-exact com.framebynavin.app.cloud.G3EncryptedDriveReadbackDeviceTest#exactReadbackProducesVerifiedReceipt
    run_one drive-corrupt com.framebynavin.app.cloud.G3EncryptedDriveReadbackDeviceTest#corruptedReadbackDoesNotProduceReceipt
    run_one drive-account-switch com.framebynavin.app.cloud.G3EncryptedDriveReadbackDeviceTest#accountSwitchDoesNotProduceReceipt
    run_one drive-history com.framebynavin.app.cloud.G3EncryptedDriveHistoryDeviceTest#selectedReceiptSupportsReadOnlyInspection
    run_one drive-inventory com.framebynavin.app.cloud.G3DriveInventoryDeviceTest#boundedPrivateBackupInventoryParsesAndRefusesIncompletePages
    run_one recovery-fence com.framebynavin.app.cloud.PersonalCloudRecoveryReviewFenceDeviceTest#durableFenceRejectsOtherAccountStaleReviewAndOrdinarySyncReceipt
    run_one first-owner-binding com.framebynavin.app.cloud.PersonalCloudRecoveryReviewFenceDeviceTest#firstApprovedReplacementBindsPreviouslyUnboundWorkspaceBeforeNativeWrites
    run_one capture com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#stableCapturePreservesChallengeOnlyWorkspaceAndExactProgress
    run_one restore com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#reviewedV2AdditionsUseNativeJournalAndPreserveOriginalHistory
    run_one native-reviewed com.framebynavin.app.personal.Phase1V2OwnerRestoreDeviceTest#ownerApprovedEncryptedArchiveRestoresAllPortableDomainsWithoutLosingOwnerHistory
    run_one replacement com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#coveredReplacementInterruptsThenResumesExactTargetWithoutReplayingAdditiveImport
    run_one rollback com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#coveredRollbackDecisionSurvivesInterruptionAndRestoresOriginalHistory
    run_one drive-inventory-owner com.framebynavin.app.cloud.G3DriveInventoryReviewDeviceTest#reviewRequiresExplicitOpenAndRefusesChangedAccountDuringRead
    ;;
  extended)
    run_one full-opening-replay com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#signedSetupAndSixChapterTourReplayWorkOffline
    run_one external-route-contracts com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#widgetAndReminderIntentsReachExistingLabActivity
    ;;
  *) echo 'Expected opening, creator, g3, or extended' >&2; exit 2 ;;
esac

exit "$failed"
