#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g3restart/runtime
trap 'adb logcat -d > output/g3restart/runtime/logcat.txt 2>&1 || true' EXIT
test "$(adb shell getprop ro.kernel.qemu | tr -d '\r')" = "1"
hw="$(adb shell getprop ro.hardware | tr -d '\r')"
[[ "$hw" == ranchu || "$hw" == goldfish ]]
adb shell cmd connectivity airplane-mode enable
adb shell svc wifi disable
adb shell svc data disable
adb install -r output/g3restart/apks/app.apk
adb install -r output/g3restart/apks/test.apk
pkg=com.framebynavin.app.lab
runner="$pkg.test/androidx.test.runner.AndroidJUnitRunner"
cls=com.framebynavin.app.cloud.CoveredCloudProcessDeathDeviceTest
adb shell pm list instrumentation | tee output/g3restart/runtime/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/g3restart/runtime/instrumentation.txt
run_one() {
  local label="$1" boundary="$2" method="$3"
  local log="output/g3restart/runtime/$label.txt"
  timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
    -e boundary "$boundary" -e class "$cls#$method" "$runner" | tee "$log"
  grep -Eq '^OK \(1 test\)' "$log"
  ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"
}
stop_process() {
  adb shell am force-stop "$pkg"
  # A new instrumentation invocation verifies a different PID against a fsynced marker.
  if adb shell pidof "$pkg" | grep -q '[0-9]'; then
    echo 'Target process remains alive after force-stop' >&2
    exit 1
  fi
}
for boundary in BEFORE_PERSONAL BEFORE_SINGLE_ACTIVITY; do
  adb shell pm clear "$pkg" | grep -Fq Success
  run_one "$boundary-forward-prepare" "$boundary" prepareForwardInterrupted
  stop_process
  run_one "$boundary-forward-resume" "$boundary" resumeForwardAfterForceStop
  echo "PASS: forward $boundary across force-stop" | tee -a output/g3restart/runtime/result.txt

  adb shell pm clear "$pkg" | grep -Fq Success
  run_one "$boundary-inverse-forward-prepare" "$boundary" prepareForwardInterrupted
  stop_process
  run_one "$boundary-inverse-prepare" "$boundary" prepareOriginalRollbackInterruptedAfterForceStop
  stop_process
  run_one "$boundary-inverse-resume" "$boundary" resumeOriginalAfterSecondForceStop
  echo "PASS: original rollback $boundary across two force-stops" | tee -a output/g3restart/runtime/result.txt
done
echo 'PASS: all four covered recovery restart cases' | tee -a output/g3restart/runtime/result.txt
