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
adb install output/g2/apks/app.apk
adb install output/g2/apks/test.apk
adb shell pm clear com.framebynavin.app.lab
adb shell pm list instrumentation | tee output/g2/runtime/instrumentation.txt
grep -Fq 'com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner (target=com.framebynavin.app.lab)' output/g2/runtime/instrumentation.txt
run_class() {
  local class="$1" count="$2" log="output/g2/runtime/$1.txt"
  adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
    -e class "com.framebynavin.app.data.$class" \
    com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner | tee "$log"
  grep -Eq "^OK \\($count tests?\\)" "$log"
  if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then return 1; fi
}
run_class V341UnifiedOwnerArchiveAndroidTest 5
run_class V209BackupCoverageTest 2
run_class V379UnifiedReleaseJournalAndroidTest 3
run_class V379H4ArchiveLastAndroidTest 1
run_class V351UnifiedDecisionCancelRaceAndroidTest 3
echo 'PASS: 14 expected synthetic Android tests' | tee output/g2/runtime/result.txt
