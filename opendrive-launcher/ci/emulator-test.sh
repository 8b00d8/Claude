#!/usr/bin/env bash
# Installs the APK on a running emulator, drives the UI and saves screenshots to shots/.
set -u
APK="$1"; OUT=shots; mkdir -p "$OUT"
PKG=io.github.opendrive.launcher

adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# Car-like screen: 1920x1080 landscape at 240 dpi
adb shell wm size 1920x1080
adb shell wm density 240
adb install -r -g "$APK"
adb logcat -c

shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "captured $1"; }

# Taps the centre of the first element whose content-desc or text matches $1.
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  local b
  b=$(python3 - "$@" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]; last = len(sys.argv) > 2
hits = [n for n in ET.parse("ui.xml").iter("node") if want in (n.get("content-desc"), n.get("text"))]
if hits:
    n = hits[-1] if last else hits[0]
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", n.get("bounds")))
    print((x1 + x2) // 2, (y1 + y2) // 2)
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; echo "tapped $1 at $b"; else echo "NOT FOUND: $1"; fi
}

adb shell am start -n $PKG/.MainActivity
shot 01-home 8
shot 02-home-later 6
tap "Settings";  shot 03-settings
adb shell input swipe 700 900 700 200 300; sleep 1
tap "Open" last; shot 04-diagnostics
adb shell input keyevent KEYCODE_BACK; sleep 1
adb shell input keyevent KEYCODE_BACK; sleep 1
tap "All apps";  shot 05-all-apps
adb shell input keyevent KEYCODE_BACK
# climate: press driver +, fan +, A/C toggle
tap "A/C"; shot 06-after-ac-tap 2
# Portrait car screen
adb shell wm size 1080x1920
adb shell am start -n $PKG/.MainActivity
shot 07-portrait 5
# Thai language
adb shell wm size 1920x1080
adb shell "cmd locale set-app-locales $PKG --locales th-TH" 2>/dev/null || true
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity
shot 08-thai 6

adb logcat -d > "$OUT/logcat.txt"
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "CRASH DETECTED"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60
  echo crash > "$OUT/RESULT.txt"
else
  echo "no crashes"; echo ok > "$OUT/RESULT.txt"
fi
