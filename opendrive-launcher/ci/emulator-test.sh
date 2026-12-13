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

# Permissions a user grants once in the car: overlay (home button), notification access, accessibility (stock-home guard)
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener $PKG/$PKG.phone.NotificationListener
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.service.HomeGuardService
adb shell settings put secure accessibility_enabled 1

theme() { # open the theme list and pick one by name
  tap "Home"; sleep 1; tap "Themes"; sleep 2
  for i in 1 2 3 4; do
    if tap "$1" | grep -q tapped; then break; fi
    adb shell input swipe 1100 900 1100 300 400; sleep 1
  done
  sleep 2; tap "Dashboard"
}

adb shell am start -n $PKG/.MainActivity
shot 01-dashboard-glass-dark 10
# a message arriving: shows the banner and lands in the phone card
adb shell "cmd notification post -S bigtext -t 'Mom' msg1 'Are you on the way? Dinner is at 7'"
shot 02-message-banner 3
tap "Home";      shot 03-main-menu 3
tap "Car";       shot 04-car 3
tap "Close all"; shot 05-car-windows-closed 2
tap "Climate";   shot 06-climate 3
tap "Phone";     shot 07-phone 3
tap "Settings";  shot 08-settings 3
tap "Theme";     shot 09-themes 5
adb shell input swipe 1100 900 1100 250 400
shot 10-themes-unique 3
adb shell input keyevent KEYCODE_BACK; sleep 1; adb shell input keyevent KEYCODE_BACK; sleep 1
for t in "Liquid Glass Light" "Clear Glass" "Sunset Glass" "Synthwave" "Carbon Racing" "Grand Tourer" "Terminal" "Paper" "Cyber HUD" "Candy Pop" "Evergreen" "Retro LCD" "Aurora"; do
  theme "$t"
  shot "11-theme-$(echo "$t" | tr ' A-Z' '-a-z')" 6
done
theme "Liquid Glass Dark"
tap "Settings"; sleep 1; tap "Vehicle diagnostics"; shot 12-diagnostics 6
tap "Dashboard"
# another app in front: the floating Home button must be there, and open the main menu
# (not the Settings app: Android hides every third-party overlay on top of Settings)
adb shell am start -a android.intent.action.SHOW_ALARMS
shot 13-other-app-with-home-button 4
d=$(adb shell wm density | grep -oE "[0-9]+" | tail -1); c=$((24 + 34 * d / 160)); cy=$((300 + 34 * d / 160))
adb shell input tap $c $cy; echo "tapped floating Home at $c,$cy"
shot 14-home-button-opened-menu 4
# the stock home screen must never stay: press Home and OpenDrive should be back
adb shell cmd package set-home-activity com.google.android.apps.nexuslauncher/.NexusLauncherActivity 2>/dev/null || true
adb shell input keyevent KEYCODE_HOME
shot 15-after-home-key 5
adb shell dumpsys activity activities | grep -E "topResumedActivity|mResumedActivity" | head -3 > "$OUT/top-after-home.txt"
cat "$OUT/top-after-home.txt"
# portrait
adb shell wm size 1080x1920
adb shell am start -n $PKG/.MainActivity --es page dash
shot 16-portrait 6
adb shell wm size 1920x1080
tapScroll() { # tap a label, scrolling the page down if it is not on screen yet
  for i in 1 2 3 4; do
    if tap "$1" | grep -q tapped; then echo "tapped $1"; return; fi
    adb shell input swipe 1100 900 1100 400 400; sleep 1
  done
  echo "NOT FOUND: $1"
}
# the welcome screen, as when the car starts
adb shell am force-stop $PKG; adb shell am start -n $PKG/.MainActivity --ez welcome true
shot 17-welcome 2
shot 17b-welcome-later 0.8
sleep 4
# door screen and reverse camera, tried from Settings (in the car: the doors and the R gear trigger them)
adb shell pm grant $PKG android.permission.CAMERA
tap "Settings"; sleep 2
tapScroll "Show door screen"; shot 18-door-open 3
tap "Close"; sleep 1
tap "Settings"; sleep 2
tapScroll "Show reverse camera"; shot 19-reverse-camera 6
tap "Close"; sleep 1
for t in "Synthwave" "Paper" "Cyber HUD"; do
  theme "$t"; tap "Settings"; sleep 2; tapScroll "Show reverse camera"; sleep 4
  n=$(echo "$t" | tr 'A-Z ' 'a-z-'); shot 20-reverse-$n 1; tap "Close"; sleep 1
  tap "Settings"; sleep 2; tapScroll "Show door screen"; shot 21-door-$n 3; tap "Close"; sleep 1
done
theme "Liquid Glass Dark"

# OpenDrive's own Wi-Fi, Bluetooth, sound & display pages and the phone keypad
for p in ACCESS_FINE_LOCATION NEARBY_WIFI_DEVICES BLUETOOTH_SCAN BLUETOOTH_CONNECT READ_CONTACTS READ_CALL_LOG CALL_PHONE; do
  adb shell pm grant $PKG android.permission.$p 2>/dev/null || true
done
adb shell appops set $PKG WRITE_SETTINGS allow
adb shell cmd location set-location-enabled true 2>/dev/null || true
adb shell am start -n $PKG/.MainActivity --es page wifi;      shot 22-wifi 6
adb shell am start -n $PKG/.MainActivity --es page bluetooth; shot 23-bluetooth 4
adb shell am start -n $PKG/.MainActivity --es page sound;     shot 24-sound-display 4
tap "Home"; sleep 1; tap "Phone"; sleep 2
for k in 0 8 0 1 2 3; do tap "$k" >/dev/null; done
shot 25-phone-keypad 2
tap "Recents"; shot 26-phone-recents 2
tap "Contacts"; shot 27-phone-contacts 2
# the car's (here: Android's) own settings screens are replaced by OpenDrive's pages.
# uiautomator switches accessibility services off while it dumps the screen and does not always bring
# them back, so switch OpenDrive's guard on again first (in the car nothing turns it off)
adb shell settings put secure enabled_accessibility_services null; sleep 2
adb shell settings put secure enabled_accessibility_services $PKG/$PKG.service.HomeGuardService
adb shell settings put secure accessibility_enabled 1; sleep 5
adb shell am start -a android.settings.WIFI_SETTINGS; shot 28-wifi-settings-replaced 5
adb shell dumpsys activity activities | grep -m3 -E "topResumedActivity|mResumedActivity" > "$OUT/top-after-wifi-settings.txt" || true
adb shell am start -a android.settings.BLUETOOTH_SETTINGS; shot 29-bt-settings-replaced 5
tap "Dashboard"
# energy & charging, and the car page with the new car model, lights and convenience
adb shell am start -n $PKG/.MainActivity --es page energy; shot 30-energy 4
adb shell am start -n $PKG/.MainActivity --es page car; shot 31-car-model 4
adb shell input swipe 1100 900 1100 300 400; shot 32-car-lights 2
tap "Dashboard"

adb logcat -d > "$OUT/logcat.txt"
grep OpenDriveGuard "$OUT/logcat.txt" > "$OUT/guard.txt" || true
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "CRASH DETECTED"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60
  echo crash > "$OUT/RESULT.txt"
else
  echo "no crashes"; echo ok > "$OUT/RESULT.txt"
fi
