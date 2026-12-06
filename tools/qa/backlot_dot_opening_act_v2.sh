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


cold_launch() {
  local action="$1" name="$2" expected="$3"
  local xml="output/g3continuity/runtime/route-$name.xml"
  adb shell am force-stop "$pkg"
  timeout 50s adb shell am start -W -a "$action" -n "$pkg/com.framebynavin.app.MainActivity" \
      | tee "output/g3continuity/runtime/route-$name-launch.txt"
  grep -Fq 'Status: ok' "output/g3continuity/runtime/route-$name-launch.txt" || return 1
  for attempt in {1..15}; do
    if timeout 12s adb shell uiautomator dump /sdcard/backlot-opening-qa.xml >/dev/null 2>&1 &&
       adb exec-out cat /sdcard/backlot-opening-qa.xml > "$xml" &&
       grep -Fiq "$expected" "$xml"; then
      if grep -Eiq 'What do you create most|Continue without an account|Choose your companion' "$xml"; then
        echo "Unexpected onboarding on $name" >&2; return 1
      fi
      adb exec-out screencap -p > "output/g3continuity/runtime/route-$name.png"
      echo "PASS: $name" | tee -a output/g3continuity/runtime/result.txt
      return 0
    fi
    if [[ -s "$xml" ]] && grep -Fq 'Quickstep isn' "$xml"; then
      # Read coordinates only for the observed Android-system Quickstep dialog.
      point="$(python3 - "$xml" <<'PY'
import re, sys, xml.etree.ElementTree as ET
for node in ET.parse(sys.argv[1]).iter("node"):
    if node.get("package") == "android" and node.get("resource-id") == "android:id/aerr_close":
        x1,y1,x2,y2=map(int,re.findall(r'\d+',node.get("bounds","")))
        print((x1+x2)//2,(y1+y2)//2)
        break
PY
)"
      if [[ -n "$point" ]]; then
        read -r x y <<< "$point"
        adb shell input tap "$x" "$y"
        adb shell am start -W -a "$action" -n "$pkg/com.framebynavin.app.MainActivity" \
            >> "output/g3continuity/runtime/route-$name-launch.txt"
      fi
    fi
    sleep 1
  done
  adb exec-out screencap -p > "output/g3continuity/runtime/route-$name-failure.png" || true
  echo "Missing $expected on route $name" >&2
  return 1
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
  external-shell)
    # The real setup/replay test leaves a completed isolated Lab profile; subsequent
    # cold launches do not clear its data, and none run on a physical device.
    run_one full-opening-replay com.framebynavin.app.ui.P10JRealFirstRunNavigationUiTest#signedSetupAndSixChapterTourReplayWorkOffline
    test "$failed" = 0
    personal="$(git grep -h -E 'const val ACTION_OPEN_PERSONAL[[:space:]]*=' -- app/src/main \
      | sed -nE 's/.*=[[:space:]]*"([^"]+)".*/\1/p')"
    [[ "$personal" =~ ^com\.framebynavin\.app\.[A-Za-z0-9_.]+$ ]]
    # Quickstep's device-level ANR obscured the target app in the previous run.
    # Suppress system error dialogs for the emulator only and retain logcat/ANRs.
    adb shell settings put global hide_error_dialogs 1
    adb shell settings put secure anr_show_background 0
    adb shell am force-stop com.android.launcher3
    cold_launch android.intent.action.MAIN returning-cold-process 'REMINDER HUB' || failed=1
    cold_launch com.framebynavin.app.widget.OPEN_REMINDERS widget-action-cold 'My day' || failed=1
    cold_launch "$personal" reminder-action-cold 'My day' || failed=1
    ;;
  *) echo 'Expected opening, creator, g3, extended, or external-shell' >&2; exit 2 ;;
esac

exit "$failed"
