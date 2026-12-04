#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g3sync/runtime
trap 'adb logcat -d > output/g3sync/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
adb install -r output/g3sync/apks/app.apk
adb install -r output/g3sync/apks/test.apk
pkg=com.framebynavin.app.lab
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
adb shell pm list instrumentation | tee output/g3sync/runtime/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/g3sync/runtime/instrumentation.txt
run_one() {
  local name="$1" cls="$2"
  adb shell pm clear "$pkg" | grep -Fq Success
  timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator -e class "$cls" "$runner" | tee "output/g3sync/runtime/$name.txt"
  grep -Eq '^OK \(1 test\)' "output/g3sync/runtime/$name.txt"
  ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "output/g3sync/runtime/$name.txt"
  echo "PASS: $name" | tee -a output/g3sync/runtime/result.txt
}
run_one capture com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#stableCapturePreservesChallengeOnlyWorkspaceAndExactProgress
run_one restore com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#reviewedV2AdditionsUseNativeJournalAndPreserveOriginalHistory
run_one native-reviewed com.framebynavin.app.personal.Phase1V2OwnerRestoreDeviceTest#ownerApprovedEncryptedArchiveRestoresAllPortableDomainsWithoutLosingOwnerHistory
run_one replacement com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#coveredReplacementInterruptsThenResumesExactTargetWithoutReplayingAdditiveImport
run_one rollback com.framebynavin.app.cloud.PersonalCloudV2SnapshotDeviceTest#coveredRollbackDecisionSurvivesInterruptionAndRestoresOriginalHistory
echo 'PASS: focused offline G3.02 synchronization batch' | tee -a output/g3sync/runtime/result.txt
