#!/usr/bin/env bash
set -euo pipefail
(
#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g2/runtime/creator
trap 'adb logcat -d > output/g2/runtime/creator/logcat.txt 2>&1 || true' EXIT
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
cls=com.framebynavin.app.data.V377CombinedForwardRehearsalDeviceTest
adb shell pm clear "$pkg" | grep -Fq Success
adb shell pm list instrumentation | tee output/g2/runtime/creator/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/g2/runtime/creator/instrumentation.txt
adb logcat -c
(
  set +e
  timeout 5m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
    -e ciInterruptNativeCreator true -e ciCreatorMedia true \
    -e class "$cls#authenticatedCreatorReplacementAndPersonalAdditionsReachVerifiedOutcome" "$runner"
  echo "FIRST_INSTRUMENTATION_EXIT=$?"
) > output/g2/runtime/creator/before-kill.txt 2>&1 &
first_job=$!
pid=""
for i in {1..90}; do
  adb logcat -d -v brief -s BacklotCiInterruption:I '*:S' > output/g2/runtime/creator/checkpoint-marker.txt
  pid="$(sed -n 's/.*READY_NATIVE_CREATOR_PID=\([0-9][0-9]*\).*/\1/p' output/g2/runtime/creator/checkpoint-marker.txt | tail -n 1)"
  if [[ -n "$pid" ]]; then break; fi
  kill -0 "$first_job" 2>/dev/null || { cat output/g2/runtime/creator/before-kill.txt; exit 1; }
  sleep 2
done
[[ "$pid" =~ ^[0-9]+$ ]]
adb shell pidof "$pkg" | tr -d '\r' | tee output/g2/runtime/creator/pid-before.txt
grep -Eq "(^| )$pid( |$)" output/g2/runtime/creator/pid-before.txt
kill -0 "$first_job"
echo "FORCE_STOP_BEFORE_NATIVE_CREATOR_CLEAR_PID=$pid" | tee output/g2/runtime/creator/interruption.txt
adb shell am force-stop "$pkg"
for i in {1..20}; do
  active="$(adb shell pidof "$pkg" 2>/dev/null | tr -d '\r' || true)"
  if [[ " $active " != *" $pid "* ]]; then break; fi
  sleep 1
done
[[ " $active " != *" $pid "* ]]
echo "ORIGINAL_PROCESS_TERMINATED=$pid" | tee -a output/g2/runtime/creator/interruption.txt
wait "$first_job"
cat output/g2/runtime/creator/before-kill.txt
! grep -Eq '^OK \(1 test\)' output/g2/runtime/creator/before-kill.txt
# NO pm clear, uninstall, test fixture reset, or APK reinstall after force-stop.
timeout 25m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
  -e ciOwnerRecoveryRoute true -e class "$cls#reverseNativeCreatorAfterExternallyForcedProcessDeath" "$runner" | tee output/g2/runtime/creator/after-restart.txt
grep -Eq '^OK \(1 test\)' output/g2/runtime/creator/after-restart.txt
! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' output/g2/runtime/creator/after-restart.txt
echo 'PASS: external process stop before native Creator marker clear; authenticated original rollback and finalization, original media and both retained archives verified' | tee output/g2/runtime/creator/result.txt

)
(
#!/usr/bin/env bash
set -euo pipefail
mkdir -p output/g2/runtime/personal
trap 'adb logcat -d > output/g2/runtime/personal/logcat.txt 2>&1 || true' EXIT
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
cls=com.framebynavin.app.data.V377CombinedForwardRehearsalDeviceTest
adb shell pm clear "$pkg" | grep -Fq Success
adb shell pm list instrumentation | tee output/g2/runtime/personal/instrumentation.txt
grep -Fq "$runner (target=$pkg)" output/g2/runtime/personal/instrumentation.txt
adb logcat -c
(
  set +e
  timeout 5m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
    -e ciInterruptNativePersonal true \
    -e class "$cls#authenticatedCreatorReplacementAndPersonalAdditionsReachVerifiedOutcome" "$runner"
  echo "FIRST_INSTRUMENTATION_EXIT=$?"
) > output/g2/runtime/personal/before-kill.txt 2>&1 &
first_job=$!
pid=""
for i in {1..90}; do
  adb logcat -d -v brief -s BacklotCiInterruption:I '*:S' > output/g2/runtime/personal/checkpoint-marker.txt
  pid="$(sed -n 's/.*READY_NATIVE_PERSONAL_PID=\([0-9][0-9]*\).*/\1/p' output/g2/runtime/personal/checkpoint-marker.txt | tail -n 1)"
  if [[ -n "$pid" ]]; then break; fi
  kill -0 "$first_job" 2>/dev/null || { cat output/g2/runtime/personal/before-kill.txt; exit 1; }
  sleep 2
done
[[ "$pid" =~ ^[0-9]+$ ]]
adb shell pidof "$pkg" | tr -d '\r' | tee output/g2/runtime/personal/pid-before.txt
grep -Eq "(^| )$pid( |$)" output/g2/runtime/personal/pid-before.txt
kill -0 "$first_job"
echo "FORCE_STOP_AFTER_NATIVE_PERSONAL_WRITE_PID=$pid" | tee output/g2/runtime/personal/interruption.txt
adb shell am force-stop "$pkg"
for i in {1..20}; do
  active="$(adb shell pidof "$pkg" 2>/dev/null | tr -d '\r' || true)"
  if [[ " $active " != *" $pid "* ]]; then break; fi
  sleep 1
done
[[ " $active " != *" $pid "* ]]
echo "ORIGINAL_PROCESS_TERMINATED=$pid" | tee -a output/g2/runtime/personal/interruption.txt
wait "$first_job"
cat output/g2/runtime/personal/before-kill.txt
! grep -Eq '^OK \(1 test\)' output/g2/runtime/personal/before-kill.txt
# NO pm clear, uninstall, test fixture reset, or APK reinstall after force-stop.
timeout 25m adb shell am instrument -w -r -e hardeningTestEnvironment ci-emulator \
  -e ciOwnerRecoveryRoute true -e class "$cls#resumeNativePersonalAfterExternallyForcedProcessDeath" "$runner" | tee output/g2/runtime/personal/after-restart.txt
grep -Eq '^OK \(1 test\)' output/g2/runtime/personal/after-restart.txt
! grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|INSTRUMENTATION_ABORTED|shortMsg=' output/g2/runtime/personal/after-restart.txt
echo 'PASS: external process stop after native reminder write before WRITTEN marker, authenticated same native and combined transaction resume and both fingerprints' | tee output/g2/runtime/personal/result.txt

)
echo 'PASS: both actual native process interruption routes through owner restore controller' | tee output/g2/runtime/result.txt
