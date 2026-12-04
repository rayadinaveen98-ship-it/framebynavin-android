#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g2/runtime
trap 'adb logcat -d > output/g2/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
adb install -r output/g2/apks/app.apk
adb install -r output/g2/apks/test.apk
pkg=com.framebynavin.app.lab
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
adb shell pm list instrumentation | tee output/g2/runtime/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/g2/runtime/instrumentation.txt
run_one() {
  local name="$1" cls="$2"
  shift 2
  adb shell pm clear "$pkg" | grep -Fq Success
  timeout 30m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator "$@" \
    -e class "$cls" "$runner" | tee "output/g2/runtime/$name.txt"
  grep -Eq '^OK \(1 test\)' "output/g2/runtime/$name.txt"
  ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "output/g2/runtime/$name.txt"
  echo "PASS: $name" | tee -a output/g2/runtime/integrated-result.txt
}
ui=com.framebynavin.app.ui.V395OwnerRestoreUiTest
engine=com.framebynavin.app.data.V377CombinedForwardRehearsalDeviceTest
run_one ui-normal "$ui#authenticatedReviewConsentExecuteAndFinalize"
run_one ui-cancel "$ui#cancelBeforeWritesAndExplicitDiscardPreservesLiveData"
run_one repeat-distinct "$engine#authenticatedCreatorReplacementAndPersonalAdditionsReachVerifiedOutcome" -e ciCreatorMedia true -e ciOwnerRestoreFlow true -e ciRepeatOwnerRestore true -e ciDifferentPasswordRepeat true
run_one history-preflight "$engine#authenticatedCreatorReplacementAndPersonalAdditionsReachVerifiedOutcome" -e ciCreatorMedia true -e ciOwnerRestoreFlow true -e ciRepeatOwnerRestore true -e ciDifferentPasswordRepeat true -e ciHistoricalVoicePreflight true
run_one backup-provider "com.framebynavin.app.data.V380VerifiedBackupExportDeviceTest#verifiesBothDomainsThroughContentUriAndRejectsInvalidDestination"
bash tools/qa/backlot_g2_owner_recovery_route.sh
echo 'PASS: integrated focused restore acceptance batch' | tee -a output/g2/runtime/integrated-result.txt
