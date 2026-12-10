#!/usr/bin/env bash
set -euo pipefail
PACKAGE=app.aokuvue.android
OUT=android/runtime-diagnostics
mkdir -p "$OUT"
trap 'adb logcat -d > "$OUT/logcat.txt" || true; adb exec-out screencap -p > "$OUT/screen.png" || true' EXIT
adb shell input keyevent 82
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
adb logcat -c
adb shell am start -W -n "$PACKAGE/.MainActivity" | tee "$OUT/launch.txt"
grep -q 'Status: ok' "$OUT/launch.txt"
adb shell pidof "$PACKAGE"
# Use UI hierarchy, not device-specific fixed coordinates.
dump_ui() {
  adb shell uiautomator dump /sdcard/aokuvue-smoke.xml >/dev/null
  adb pull /sdcard/aokuvue-smoke.xml "$OUT/ui.xml" >/dev/null
}
tap_label() {
  dump_ui
  read -r x y < <(python3 - "$OUT/ui.xml" "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
root = ET.parse(sys.argv[1]).getroot()
for node in root.iter("node"):
    if node.get("text") == sys.argv[2] and node.get("enabled") == "true":
        x1,y1,x2,y2 = map(int,re.findall(r"\d+",node.get("bounds","")))
        print((x1+x2)//2,(y1+y2)//2)
        break
else:
    raise SystemExit("Missing UI label: " + sys.argv[2])
PY
  )
  adb shell input tap "$x" "$y"
}
assert_label() {
  dump_ui
  python3 - "$OUT/ui.xml" "$1" <<'PY'
import sys, xml.etree.ElementTree as ET
assert any(n.get("text") == sys.argv[2] for n in ET.parse(sys.argv[1]).iter("node")), "Missing label: "+sys.argv[2]
PY
}
sleep 3
assert_label AOKUVUE
assert_label "● AniList"
assert_label "● Anikoto"
assert_label "● MangaDex"
tap_label "● Anikoto"
assert_label "Refresh sources"
adb shell input keyevent 4
tap_label Library
assert_label "Your library"
tap_label Settings
assert_label "Check for updates"
assert_label "Automatically check for updates"
assert_label "Global playback preferences"
tap_label "Global playback preferences"
assert_label "Global playback preferences"
adb shell input keyevent 4
tap_label Anime
adb shell input keyevent 3
adb shell am start -W -n "$PACKAGE/.MainActivity"
assert_label AOKUVUE
adb shell pidof "$PACKAGE"
adb logcat -d -s AndroidRuntime:E > "$OUT/runtime-errors.txt"
if grep -q "Process: $PACKAGE" "$OUT/runtime-errors.txt"; then
  cat "$OUT/runtime-errors.txt"
  exit 1
fi
echo "Android launch, navigation, settings and foreground return passed."
