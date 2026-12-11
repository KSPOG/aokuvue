#!/usr/bin/env bash
set -euo pipefail
OUT=android/runtime-diagnostics
mkdir -p "$OUT"
adb install -r android/app/build/outputs/apk/androidTest/debug/app-debug-androidTest.apk
adb shell am instrument -w -r -e class app.aokuvue.android.PlaybackRuntimeTest,app.aokuvue.android.DeletionQueueTest,app.aokuvue.android.PlayerActivityRuntimeTest,app.aokuvue.android.SubtitleRuntimeTest,app.aokuvue.android.ExternalSubtitleRuntimeTest app.aokuvue.android.test/androidx.test.runner.AndroidJUnitRunner | tee "$OUT/playback-instrumentation.txt"
grep -Eq 'OK \(13 tests\)' "$OUT/playback-instrumentation.txt"
if grep -Eq 'FAILURES!!!|INSTRUMENTATION_FAILED|Process crashed' "$OUT/playback-instrumentation.txt"; then exit 1; fi
