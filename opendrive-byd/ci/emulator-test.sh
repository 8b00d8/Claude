#!/usr/bin/env bash
# Installs the APK on a running emulator, drives the UI and saves screenshots to shots/.
set -u
APK="$1"; OUT=shots; mkdir -p "$OUT"
PKG=io.github.opendrive.byd

adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
# Car-like screen: 1920x1080 landscape at 240 dpi
adb shell wm size 1920x1080
adb shell wm density 240
adb install -r -g "$APK"
adb logcat -c

show() { echo "IMG $1"; base64 -w 0 "$OUT/$1.png"; echo; echo "END $1"; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "captured $1"; }

# Taps the centre of the first element whose content-desc or text matches $1.
tap() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  local b
  b=$(python3 - "$@" <<'PY'
import re, sys, xml.etree.ElementTree as ET
want = sys.argv[1]
hits = [n for n in ET.parse("ui.xml").iter("node") if want in (n.get("content-desc"), n.get("text"))]
if hits:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", hits[0].get("bounds")))
    print((x1 + x2) // 2, (y1 + y2) // 2)
PY
)
  if [ -n "$b" ]; then adb shell input tap $b; echo "tapped $1 at $b"; else echo "NOT FOUND: $1"; fi
}
# Presses and holds the first element whose content-desc or text matches $1.
hold() {
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1
  adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  local b
  b=$(python3 - "$1" <<'PY'
import re, sys, xml.etree.ElementTree as ET
hits = [n for n in ET.parse("ui.xml").iter("node") if sys.argv[1] in (n.get("content-desc"), n.get("text"))]
if hits:
    x1, y1, x2, y2 = map(int, re.findall(r"\d+", hits[0].get("bounds")))
    print((x1 + x2) // 2, (y1 + y2) // 2)
PY
)
  if [ -n "$b" ]; then set -- $b; adb shell input swipe $1 $2 $1 $2 900; echo "held at $b"; else echo "NOT FOUND (hold): $1"; fi
}
top() { adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -1 | tee -a "$OUT/opened.txt"; }
home() { adb shell am start -n $PKG/.MainActivity --es page home >/dev/null; sleep 2; }

# Permissions a driver grants once: overlay (Home button), notification access (music, messages)
adb shell appops set $PKG SYSTEM_ALERT_WINDOW allow
adb shell cmd notification allow_listener $PKG/$PKG.phone.NotificationListener

# the same as OpenDrive's car connection does: no "Viewing full screen" note over the pictures
adb shell settings put secure immersive_mode_confirmations confirmed
adb shell am start -n $PKG/.MainActivity
shot 00-first-launch-setup 10
tap "Start"
shot 01-home 3
# the automatic test runs without the idle screensaver (it would cover the pictures)
adb shell am start -n $PKG/.MainActivity --ei saver_min 0 >/dev/null; sleep 1
# the car's bars are hidden on home; the screensaver comes up and a tap takes it away
adb shell dumpsys window | grep -iE "mStatusBar|mNavigationBar|isVisible|immersive" | head -8
adb shell am start -n $PKG/.MainActivity --ez saver true >/dev/null; shot 01s-screensaver 3
adb shell input tap 900 500; shot 01t-after-wake 2
show 01-home; show 01s-screensaver; show 01t-after-wake
# ---- the car's own system connection (CarShell): DiLink's adbd listens inside on 5555; here the
# emulator's adbd is switched to the same, then OpenDrive's Choose path must make OpenDrive Home
# the home app through it (answering the "Allow USB debugging?" question if the emulator asks)
echo "=== car connection test"
adb install -r "$(dirname "$1")/OpenDriveHome.apk" && echo "home add-on installed"
adb logcat -d >> "$OUT/logcat-before-sizes.txt"; adb logcat -c
adb shell cmd role remove-role-holder android.app.role.HOME io.github.opendrive.byd.home 2>&1
echo "home before:"; adb shell cmd role get-role-holders android.app.role.HOME
adb tcpip 5555 2>&1; sleep 5; timeout 60 adb wait-for-device; sleep 5
adb devices
adb shell am start -n $PKG/.MainActivity --ez link true >/dev/null 2>&1; sleep 6
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
echo "screen texts:"; python3 -c "import xml.etree.ElementTree as E;print([n.get('text') for n in E.parse('ui.xml').iter('node') if n.get('text')])" 2>/dev/null
tap "Always allow from this computer" 2>/dev/null; sleep 1; tap "Allow" 2>/dev/null; sleep 8
echo "home after:"; adb shell cmd role get-role-holders android.app.role.HOME
shot 30-car-report 1; show 30-car-report
adb logcat -d -s OpenDriveCar:I | grep -v "^-" | cut -c 33- | tail -40
echo "secure settings permission:"; adb shell dumpsys package $PKG | grep -i "WRITE_SECURE_SETTINGS"
tap "OK" 2>/dev/null; sleep 2
echo "bars on OpenDrive home (want immersive.full=*):"; adb shell settings get global policy_control
adb shell am start -a android.intent.action.SHOW_ALARMS >/dev/null; sleep 3
echo "bars inside another app (want null):"; adb shell settings get global policy_control
adb shell input keyevent KEYCODE_HOME; sleep 4
echo "after Home button:"; top
echo "bars back on home (want immersive.full=*):"; adb shell settings get global policy_control
shot 31-home-after-link 1; show 31-home-after-link
# one-tap update: OpenDrive downloads the published version and the car's connection installs it;
# OpenDrive must close and open again by itself
echo "=== update test"
echo "pid before: $(adb shell pidof $PKG)"; echo "installed: $(adb shell dumpsys package $PKG | grep -m1 lastUpdateTime)"
adb shell am start -n $PKG/.MainActivity --es page launcher --ez force_update true >/dev/null; sleep 4
for k in 1 2 3 4 5 6 7 8 9 10 11 12; do sleep 5; done
echo "pid after: $(adb shell pidof $PKG)"; echo "installed: $(adb shell dumpsys package $PKG | grep -m1 lastUpdateTime)"
echo "install log: $(adb shell cat /data/local/tmp/opendrive-update.log 2>&1)"
top
adb logcat -d -s OpenDriveCar:I | grep "update" | tail -3
shot 33-after-update 1; show 33-after-update
# the Simple style, by night and by day
adb shell am start -n $PKG/.MainActivity --es page home --ei style 1 >/dev/null; shot 34-simple-night 3; show 34-simple-night
adb shell cmd uimode night no; sleep 2; shot 35-simple-day 3; show 35-simple-day
adb shell cmd uimode night yes; adb shell am start -n $PKG/.MainActivity --ei style 0 >/dev/null; sleep 2
# the car starting: its own home comes up; OpenDrive must take its place by itself
echo "usage access:"; adb shell appops get $PKG GET_USAGE_STATS
adb shell am start -n com.google.android.apps.nexuslauncher/.NexusLauncherActivity >/dev/null 2>&1; sleep 6
echo "after the stock home came up:"; top
adb logcat -d -s OpenDriveCar:I | grep "takes its place" | tail -2
shot 32-bottom-menu-bar 1; show 32-bottom-menu-bar

adb shell "cmd notification post -S bigtext -t 'Mom' msg1 'Are you on the way? Dinner is at 7'"
shot 02-home-message 3

tap "Apps";              shot 03-apps 3
tap "Launcher settings"; shot 04-launcher-settings 3
adb shell input swipe 700 900 700 300 400; shot 05-launcher-settings-more 2

# customizing: accent colour, pin anything to a home tile and to the side bar, twelve tiles without the cards
home; adb shell am start -n $PKG/.MainActivity --es page launcher; sleep 2
tap "Purple"; shot 05a-accent-purple 2
home; hold "Display"; shot 05b-tile-picker 2
tap "Phone"; shot 05c-tile-now-phone 2
tap "Pin to side bar"; sleep 2; tap "Climate"; shot 05d-climate-pinned-to-side-bar 2
home; adb shell am start -n $PKG/.MainActivity --es page launcher; sleep 2
tap "Now playing card"; tap "Messages card"
home; shot 05e-twelve-tiles 2
home; adb shell am start -n $PKG/.MainActivity --es page launcher; sleep 2
tap "Now playing card"; tap "Messages card"

# the door alert, tried from Launcher settings (in the car a door opening brings it up)
adb shell am start -n $PKG/.MainActivity --es page door_test
shot 06-door-alert-open 4
shot 07-door-alert-closing 6.5
shot 07b-door-alert-closed 1.5

# every button opens the car's own software: on the emulator that is Android's own Settings
echo "--- what each button opened" > "$OUT/opened.txt"
home; tap "Wi-Fi";     shot 08-wifi-opens-car-settings 4;  echo "Wi-Fi:" >> "$OUT/opened.txt"; top
home; tap "Bluetooth"; shot 09-bluetooth-opens-car-settings 4; echo "Bluetooth:" >> "$OUT/opened.txt"; top
home; tap "Sound";     shot 10-sound-opens-car-settings 4; echo "Sound:" >> "$OUT/opened.txt"; top
home; tap "Settings";  shot 11-settings-opens-car-settings 4; echo "Settings:" >> "$OUT/opened.txt"; top
# no climate app on the emulator: OpenDrive asks which of the car's apps to use
home; tap "Climate";   shot 12-climate-not-on-emulator 4; echo "Climate:" >> "$OUT/opened.txt"; top
adb shell input keyevent KEYCODE_BACK
# another app in front: the floating Home button is there and brings OpenDrive back
adb shell am start -a android.intent.action.SHOW_ALARMS
shot 13-other-app-with-home-button 4
d=$(adb shell wm density | grep -oE "[0-9]+" | tail -1); c=$((24 + 34 * d / 160)); cy=$((300 + 34 * d / 160))
adb shell input tap $c $cy; echo "tapped floating Home at $c,$cy"
shot 14-home-button-back 3
# the AC line at the bottom
home; tap "Driver warmer"; tap "Driver warmer"; tap "Fan up"; shot 15-climate-bar 2
# day and night: the car's night mode switches the system to dark; by day OpenDrive is light
adb shell cmd uimode night no; home; shot 16-day-light-theme 4
adb shell am start -n $PKG/.MainActivity --es page launcher; shot 16b-day-launcher-settings 3
adb shell cmd uimode night yes; home; shot 17-night-dark-theme 4
# Home button without the add-on: OpenDrive catches the press and comes to the front
adb shell am start -a android.intent.action.SHOW_ALARMS; sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 3
echo "Home button (no add-on):" >> "$OUT/opened.txt"; top
shot 17c-home-key-without-addon 1
# the full climate screen and the app pages
adb shell am start -n $PKG/.MainActivity --es page climate >/dev/null; shot 19-climate 3
adb shell am start -n $PKG/.MainActivity --es page home >/dev/null; sleep 2
adb shell input swipe 1500 600 400 600 300; shot 20-home-apps-page 2
# the OpenDrive Home add-on: chosen as the home app, the Home button must bring up OpenDrive
HOMEAPK="$(dirname "$1")/OpenDriveHome.apk"
if [ -f "$HOMEAPK" ]; then
  adb install -r "$HOMEAPK" && echo "home add-on installed"
  # the same request the Choose button makes: Android's own "default home app" question
  adb shell am start -n io.github.opendrive.byd.home/.SetDefault
  shot 17b-android-asks-default-home 4
  adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
  echo "dialog texts:"; python3 -c "import xml.etree.ElementTree as E;print([ (n.get('text'),n.get('resource-id'),n.get('clickable')) for n in E.parse('ui.xml').iter('node') if n.get('text')])"
  tap "OpenDrive Home"; sleep 1
  tap "Set as default"
  sleep 3
  echo "role holders after tap:"; adb shell cmd role get-role-holders android.app.role.HOME
  adb shell dumpsys activity activities | grep -E "topResumedActivity" | head -1
  adb shell am start -a android.intent.action.SHOW_ALARMS; sleep 3
  adb shell input keyevent KEYCODE_HOME
  shot 18-home-button-opens-opendrive 4
  echo "Home button:" >> "$OUT/opened.txt"; top
  echo "crash log after Home button:"; timeout 20 adb logcat -d -b crash | tail -40
  timeout 20 adb logcat -d | grep -iE "FATAL|ANR in|Watchdog|system_server|lowmemorykiller" | tail -25
fi
cat "$OUT/opened.txt"

# ---- screen sizes: every page at each size; the app logs each text that does not fit (OpenDriveCut)
adb logcat -d > "$OUT/logcat-before-sizes.txt"
for sz in 0 2 4; do
  adb logcat -d >> "$OUT/logcat-before-sizes.txt"; adb logcat -c
  adb shell am start -n $PKG/.MainActivity --es page home --ei size $sz >/dev/null; sleep 3
  shot size$sz-home 2
  adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; shot size$sz-apps 3
  adb shell am start -n $PKG/.MainActivity --es page launcher >/dev/null; shot size$sz-launcher 3
  for k in 1 2 3 4; do adb shell input swipe 700 900 700 300 400; sleep 1; done; shot size$sz-launcher-end 2
  adb shell am start -n $PKG/.MainActivity --es page home >/dev/null; sleep 2
  hold "Wi-Fi"; shot size$sz-picker 2; adb shell input keyevent KEYCODE_BACK; sleep 1
  adb shell am start -n $PKG/.MainActivity --es page climate >/dev/null; shot size$sz-climate 3
  adb shell am start -n $PKG/.MainActivity --es page door_test >/dev/null; shot size$sz-doors 3
  sleep 8
  echo "=== cut texts at size $sz:"; adb logcat -d -s OpenDriveCut:W | grep -v "^-" | sed 's/^.*OpenDriveCut: //' | sort -u
done
adb shell am start -n $PKG/.MainActivity --es page home --ei size 2 >/dev/null; sleep 2
for f in size2-home size4-home size4-launcher size2-launcher 19-climate 20-home-apps-page; do show $f; done

adb logcat -d > "$OUT/logcat.txt"
cat "$OUT/logcat-before-sizes.txt" >> "$OUT/logcat.txt"
grep OpenDriveDoorArt "$OUT/logcat.txt" > "$OUT/door-art.txt" || true
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "CRASH DETECTED"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60
  echo crash > "$OUT/RESULT.txt"
else
  echo "no crashes"; echo ok > "$OUT/RESULT.txt"
fi
