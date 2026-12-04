#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g2/runtime
trap 'adb logcat -d > output/g2/runtime/logcat.txt 2>&1 || true; adb shell run-as com.framebynavin.app.lab ls -l files > output/g2/runtime/private-root-inventory.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
adb install output/g2/apks/app.apk
adb install output/g2/apks/test.apk
adb shell pm clear com.framebynavin.app.lab | grep -Fq Success
adb shell pm list instrumentation | tee output/g2/runtime/instrumentation.txt
grep -Fq 'com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner (target=com.framebynavin.app.lab)' output/g2/runtime/instrumentation.txt
run_media() {
  local mode="$1"
  shift
  adb shell pm clear com.framebynavin.app.lab | grep -Fq Success
  timeout 25m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator -e ciCreatorMedia true "$@" \
    -e class "com.framebynavin.app.data.V377CombinedForwardRehearsalDeviceTest#authenticatedCreatorReplacementAndPersonalAdditionsReachVerifiedOutcome" \
    com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner | tee "output/g2/runtime/$mode.txt"
  grep -Eq '^OK \(1 test\)' "output/g2/runtime/$mode.txt"
  ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "output/g2/runtime/$mode.txt"
  echo "PASS: $mode historical voice rejection before reservation and preservation of live data and archives" | tee -a output/g2/runtime/result.txt
}
run_media historical-voice-preflight -e ciOwnerRestoreFlow true -e ciRepeatOwnerRestore true -e ciDifferentPasswordRepeat true -e ciHistoricalVoicePreflight true
