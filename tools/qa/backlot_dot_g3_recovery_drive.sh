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
run_one() {
  local name="$1" cls="$2"
  adb shell pm clear "$pkg" | grep -Fq Success
  timeout 20m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator -e class "$cls" "$runner" | tee "output/g3continuity/runtime/$name.txt"
  grep -Eq '^OK \(1 test\)' "output/g3continuity/runtime/$name.txt"
  ! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' "output/g3continuity/runtime/$name.txt"
  echo "PASS: $name" | tee -a output/g3continuity/runtime/result.txt
}
run_one drive-exact com.framebynavin.app.cloud.G3EncryptedDriveReadbackDeviceTest#exactReadbackProducesVerifiedReceipt
run_one drive-corrupt com.framebynavin.app.cloud.G3EncryptedDriveReadbackDeviceTest#corruptedReadbackDoesNotProduceReceipt
run_one drive-account-switch com.framebynavin.app.cloud.G3EncryptedDriveReadbackDeviceTest#accountSwitchDoesNotProduceReceipt
run_one drive-history com.framebynavin.app.cloud.G3EncryptedDriveHistoryDeviceTest#selectedReceiptSupportsReadOnlyInspection
run_one drive-inventory com.framebynavin.app.cloud.G3DriveInventoryDeviceTest#boundedPrivateBackupInventoryParsesAndRefusesIncompletePages
echo 'PASS: focused G3 encrypted Drive management fixtures' | tee -a output/g3continuity/runtime/result.txt
