#!/usr/bin/env bash
set -euo pipefail
PACKAGE=app.aokuvue.android
OUT=android/runtime-diagnostics
mkdir -p "$OUT"
trap 'adb logcat -d > "$OUT/logcat.txt" || true; adb exec-out screencap -p > "$OUT/screen.png" || true' EXIT
adb shell input keyevent 82
adb install -r android/app/build/outputs/apk/debug/app-debug.apk
# API 26 logd can reject buffer clearing even when the device is online.
# Capture a device-clock boundary instead; preserve crash detection without
# depending on destructive log clearing.
LOG_START=$(adb shell "date '+%m-%d %H:%M:%S.000'" | tr -d '\r')
if [[ ! "$LOG_START" =~ ^[0-9]{2}-[0-9]{2}[[:space:]][0-9]{2}:[0-9]{2}:[0-9]{2}\.[0-9]{3}$ ]]; then
  echo "Unable to establish device log timestamp: $LOG_START" >&2
  exit 1
fi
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
# Emulator launcher can show an unrelated ANR dialog during boot.
# Dismiss only an explicitly identified Pixel Launcher ANR, never an app ANR.
wait_for_main() {
  for attempt in $(seq 1 12); do
    dump_ui
    if python3 - "$OUT/ui.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
nodes = list(ET.parse(sys.argv[1]).iter("node"))
sys.exit(0 if any(n.get("text") == "AOKUVUE" and n.get("package") == "app.aokuvue.android" for n in nodes) else 1)
PY
    then return 0; fi
    if python3 - "$OUT/ui.xml" <<'PY'
import sys, xml.etree.ElementTree as ET
nodes = list(ET.parse(sys.argv[1]).iter("node"))
sys.exit(0 if any(n.get("package") == "android" and n.get("text") == "Pixel Launcher isn't responding" for n in nodes) else 1)
PY
    then
      tap_label "Close app"
      adb shell am start -W -n "$PACKAGE/.MainActivity" >> "$OUT/launch.txt"
    fi
    sleep 2
  done
  assert_label AOKUVUE
}
wait_for_main
assert_label AOKUVUE
assert_label "● AniList"
assert_label "● Anikoto"
assert_label "● MangaDex"
tap_label "● Anikoto"
assert_label "REFRESH SOURCES"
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
wait_for_main
assert_label AOKUVUE
adb shell pidof "$PACKAGE"
adb logcat -d -T "$LOG_START" -s AndroidRuntime:E > "$OUT/runtime-errors.txt"
if grep -q "Process: $PACKAGE" "$OUT/runtime-errors.txt"; then
  cat "$OUT/runtime-errors.txt"
  exit 1
fi
echo "Android launch, navigation, settings and foreground return passed."
