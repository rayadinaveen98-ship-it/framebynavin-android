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
adb shell pm list instrumentation | tee output/g2/runtime/instrumentation.txt
grep -Fq 'com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner (target=com.framebynavin.app.lab)' output/g2/runtime/instrumentation.txt
failed=0
total=0
run_class() {
  local class="$1" count="$2" log="output/g2/runtime/$1.txt"
  if ! adb shell pm clear com.framebynavin.app.lab | grep -Fq Success; then
    echo "FAIL: clear before $class" | tee -a output/g2/runtime/result.txt
    failed=1
    return 0
  fi
  if timeout 15m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
      -e class "com.framebynavin.app.$class" \
      com.framebynavin.app.lab.test/androidx.test.runner.AndroidJUnitRunner | tee "$log" \
      && grep -Eq "^OK \($count tests?\)" "$log" \
      && ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "$log"; then
    total=$((total+count))
    echo "PASS: $class ($count)" | tee -a output/g2/runtime/result.txt
  else
    failed=1
    echo "FAIL: $class" | tee -a output/g2/runtime/result.txt
  fi
}
run_class data.V341UnifiedOwnerArchiveAndroidTest 5
run_class data.V209BackupCoverageTest 2
run_class data.V379UnifiedReleaseJournalAndroidTest 3
run_class data.V379H4ArchiveLastAndroidTest 1
run_class data.V351UnifiedDecisionCancelRaceAndroidTest 3
run_class data.V345UnifiedCrashSimulationAndroidTest 2
run_class personal.Phase1HabitArchiveCoverageGuardDeviceTest 1
run_class personal.Phase1V2OwnerRestoreDeviceTest 1
run_class data.V380VerifiedBackupExportDeviceTest 1
run_class personal.V388ReviewedPersonalDeletionDeviceTest 1
run_class data.V387ReviewedRecoveryCopyDeletionDeviceTest 1
run_class personal.V389PersonalDeletionReferencesDeviceTest 1
run_class data.V390ReviewedCreatorDeletionDeviceTest 1
run_class data.V391ReviewedCreatorDeletionDeviceTest 1
run_class data.V391DeletionRevisionSafetyDeviceTest 1
echo "Passed $total of 25 expected Android fixture methods" | tee -a output/g2/runtime/result.txt
test "$failed" = 0
test "$total" = 25
