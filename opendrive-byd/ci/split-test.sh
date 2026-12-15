#!/usr/bin/env bash
# Split screen on Android 9 (the car's Android): the car test, the picker, two apps side by side.
set -u
APK="$1"; OUT=shots9; mkdir -p "$OUT"
PKG=io.github.opendrive.byd
adb wait-for-device
adb shell settings put global window_animation_scale 0
adb shell settings put global transition_animation_scale 0
adb shell settings put global animator_duration_scale 0
adb shell wm size 1920x1080
adb shell wm density 240
adb shell settings put system accelerometer_rotation 0
adb shell settings put system user_rotation 1
# like the car: its own home was chosen with Always before OpenDrive is installed
L3=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1 | tr -d '\r')
echo "home before: $L3"; adb shell cmd package set-home-activity "$L3"
adb install -r -g "$APK"
adb logcat -c
# installing does not ask (the file is not a Home app); opening OpenDrive asks Android's Home question
adb shell input keyevent KEYCODE_HOME; sleep 2
adb shell am start -n $PKG/.MainActivity >/dev/null
sleep 5; adb exec-out screencap -p > "$OUT/69-home-question.png"
echo "IMG 69-home-question"; base64 -w 0 "$OUT/69-home-question.png"; echo; echo "END 69-home-question"
adb logcat -d -s OpenDriveHome | tail -5
adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -2
# choose OpenDrive with Always, as the driver does, then press Home
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
for w in OpenDrive ALWAYS Always; do
  B=$(python3 - "$w" <<'PY'
import re, sys, xml.etree.ElementTree as ET
h=[n for n in ET.parse("ui.xml").iter("node") if n.get("text")==sys.argv[1]]
if h:
    x1,y1,x2,y2=map(int,re.findall(r"\d+",h[0].get("bounds"))); print((x1+x2)//2,(y1+y2)//2)
PY
)
  [ -n "$B" ] && adb shell input tap $B && echo "tapped $w" && sleep 1 && adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1 && adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
done
adb shell input keyevent KEYCODE_HOME; sleep 3
echo "home after: $(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
adb exec-out screencap -p > "$OUT/69b-home-button.png"; echo "IMG 69b-home-button"; base64 -w 0 "$OUT/69b-home-button.png"; echo; echo "END 69b-home-button"
# the Home check, as the driver reaches it: the car's own home chosen again, then Home in OpenDrive's setup
adb shell cmd package set-home-activity "$L3" >/dev/null 2>&1
echo "home reset to: $(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
adb shell am start -n $PKG/.MainActivity --ez home_fix true >/dev/null; sleep 4
adb exec-out screencap -p > "$OUT/73-home-question.png"; echo "IMG 73-home-question"; base64 -w 0 "$OUT/73-home-question.png"; echo; echo "END 73-home-question"
adb shell input keyevent KEYCODE_BACK; sleep 3
adb exec-out screencap -p > "$OUT/74-home-check.png"; echo "IMG 74-home-check"; base64 -w 0 "$OUT/74-home-check.png"; echo; echo "END 74-home-check"
adb logcat -d -s OpenDriveHome | tail -15
# Dudu's BYD way: Android's chooser opened directly for BYD's own Home category (HOME_ONLY)
adb shell cmd package set-home-activity "$L3" >/dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --ez byd_home true --ez home_fix true >/dev/null; sleep 4
adb exec-out screencap -p > "$OUT/75-byd-home-question.png"; echo "IMG 75-byd-home-question"; base64 -w 0 "$OUT/75-byd-home-question.png"; echo; echo "END 75-byd-home-question"
adb shell dumpsys activity activities | grep -E "mResumedActivity" | head -1
adb logcat -d -s OpenDriveHome | tail -6
adb shell input keyevent KEYCODE_BACK; sleep 2
show() { echo "IMG $1"; base64 -w 0 "$OUT/$1.png"; echo; echo "END $1"; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "captured $1"; }
echo "Android $(adb shell getprop ro.build.version.release)"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 8
# past the first-start screen, as the driver does
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
B=$(python3 - <<'PY'
import re, xml.etree.ElementTree as ET
h=[n for n in ET.parse("ui.xml").iter("node") if n.get("text")=="Continue"]
if h:
    x1,y1,x2,y2=map(int,re.findall(r"\d+",h[0].get("bounds"))); print((x1+x2)//2,(y1+y2)//2)
PY
)
[ -n "$B" ] && adb shell input tap $B && echo "tapped Continue"; sleep 3
adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; sleep 3
adb shell am start -n $PKG/.MainActivity --ez split_test true >/dev/null
shot 70-split-probe 1; show 70-split-probe
sleep 5
adb shell am start -n $PKG/.MainActivity --ez split_picker true >/dev/null; shot 71-split-picker 3; show 71-split-picker
adb shell input keyevent KEYCODE_BACK
# two of the emulator's own apps: Settings on the left, Clock on the right
L=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.android.settings | tail -1 | tr -d '\r')
R=$(adb shell cmd package resolve-activity --brief -c android.intent.category.LAUNCHER com.android.deskclock | tail -1 | tr -d '\r')
echo "apps: $L | $R"
adb shell am start -n $PKG/.MainActivity --es split_open "$L,$R" >/dev/null; shot 72-split-open 5; show 72-split-open
adb shell dumpsys activity activities | grep -iE "mode=split|windowingMode|stack #" | head -20
adb logcat -d -s OpenDriveSplit | tail -20
adb logcat -d | grep -E "FATAL EXCEPTION|AndroidRuntime" -A5 | head -30
echo "=== Home button speed (from another app back to OpenDrive)"
adb shell pm enable $PKG/.Home >/dev/null 2>&1
adb shell cmd package set-home-activity $PKG/.Home; adb shell input keyevent KEYCODE_HOME; sleep 4
adb shell am start -n com.android.settings/.Settings >/dev/null; sleep 4
adb logcat -c
adb shell input keyevent KEYCODE_HOME; sleep 0.3; adb exec-out screencap -p > "$OUT/76-home-fast.png"; show 76-home-fast
sleep 3; adb logcat -d -s OpenDriveSpeed OpenDriveHome | tail -8
adb shell input keyevent KEYCODE_HOME; sleep 2; adb logcat -d -s OpenDriveHome | tail -3
