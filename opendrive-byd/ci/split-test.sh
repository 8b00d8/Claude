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
adb install -r -g "$APK"
adb logcat -c
show() { echo "IMG $1"; base64 -w 0 "$OUT/$1.png"; echo; echo "END $1"; }
shot() { sleep "${2:-3}"; adb exec-out screencap -p > "$OUT/$1.png"; echo "captured $1"; }
echo "Android $(adb shell getprop ro.build.version.release)"
adb shell am start -n $PKG/.MainActivity >/dev/null; sleep 8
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
