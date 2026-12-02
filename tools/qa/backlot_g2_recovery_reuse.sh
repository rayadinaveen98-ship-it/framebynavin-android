#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g2-recovery/runtime
trap 'adb logcat -d > output/g2-recovery/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
adb install output/g2-recovery/apks/app.apk
adb install output/g2-recovery/apks/test.apk
adb shell pm list instrumentation | tee output/g2-recovery/runtime/instrumentation.txt
grep -Fq 'com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner (target=com.framebynavin.app.lab)' output/g2-recovery/runtime/instrumentation.txt
run_class() {
  local class="$1" count="$2" log="$3"
  adb shell pm clear com.framebynavin.app.lab | grep -Fq Success
  adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
    -e class "$class" com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner | tee "$log"
  grep -Eq "^OK \($count tests?\)" "$log"
  if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then return 1; fi
}
run_class com.framebynavin.app.personal.Phase1HabitArchiveCoverageGuardDeviceTest 1 output/g2-recovery/runtime/v2-archive-coverage-and-legacy-guard.txt
run_class com.framebynavin.app.personal.Phase1V2OwnerRestoreDeviceTest 1 output/g2-recovery/runtime/v2-owner-restore.txt
echo 'PASS: 2 expected version-aware Personal archive and restore tests' | tee output/g2-recovery/runtime/result.txt
