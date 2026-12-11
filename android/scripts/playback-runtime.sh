#!/usr/bin/env bash
set -euo pipefail
OUT=android/runtime-diagnostics
mkdir -p "$OUT"
# The emulator can briefly disconnect between the UI smoke test and instrumentation.
# Recover the transport before installing; never retry or suppress test failures.
wait_for_device() {
  for attempt in $(seq 1 12); do
    if [ "$(adb get-state 2>/dev/null || true)" = "device" ] &&
       [ "$(timeout 10s adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r' || true)" = "1" ]; then
      return 0
    fi
    echo "Waiting for emulator transport (attempt $attempt/12)"
    adb reconnect offline >/dev/null 2>&1 || true
    sleep 5
  done
  adb devices -l
  echo "Emulator did not reconnect" >&2
  return 1
}
wait_for_device
for attempt in $(seq 1 3); do
  if output=$(adb install -r android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk 2>&1); then
    printf '%s\n' "$output"
    break
  fi
  printf '%s\n' "$output" >&2
  if [ "$attempt" -eq 3 ] || ! grep -Eiq 'device offline|device not found|no devices/emulators found|closed|transport error' <<< "$output"; then
    exit 1
  fi
  wait_for_device
done
wait_for_device
adb shell am instrument -w -r -e class app.aokuvue.android.PlaybackRuntimeTest,app.aokuvue.android.DeletionQueueTest,app.aokuvue.android.PlayerActivityRuntimeTest,app.aokuvue.android.SubtitleRuntimeTest,app.aokuvue.android.ExternalSubtitleRuntimeTest,app.aokuvue.android.MediaPreferencesRuntimeTest,app.aokuvue.android.SyncReconciliationTest,app.aokuvue.android.AccountSessionRuntimeTest,app.aokuvue.android.SourcePreferencesRuntimeTest,app.aokuvue.android.ProviderDiagnosticsRuntimeTest app.aokuvue.android.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/playback-instrumentation.txt"
grep -Eq 'OK \(23 tests\)' "$OUT/playback-instrumentation.txt"
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed' "$OUT/playback-instrumentation.txt"; then exit 1; fi
