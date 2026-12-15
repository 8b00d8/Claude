#!/usr/bin/env bash
# Runs Dudu like a driver on a car-size screen: taps through what it asks, records every page it opens.
set -u
APK="$1"; TAG="a$2"; OUT=shots-$TAG; mkdir -p "$OUT"
adb wait-for-device
for k in window_animation_scale transition_animation_scale animator_duration_scale; do adb shell settings put global $k 0; done
adb shell wm size 720x1280; adb shell wm density 160
adb shell settings put system accelerometer_rotation 0; adb shell settings put system user_rotation 1
echo "Android $(adb shell getprop ro.build.version.release) abi $(adb shell getprop ro.product.cpu.abilist)"
L3=$(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1 | tr -d '\r')
echo "home before: $L3"; adb shell cmd package set-home-activity "$L3"
R=$(adb install -r "$APK" 2>&1); echo "install: $R"
echo "$R" | grep -q Success || exit 0
PKG=com.dudu.autoui
adb shell pm list packages | grep -i dudu
echo "home after install: $(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
adb logcat -c
adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1
show() { echo "IMG $TAG-$1"; base64 -w 0 "$OUT/$1.png"; echo; echo "END $TAG-$1"; }
top() { adb shell dumpsys activity activities | grep -E "mResumedActivity|topResumedActivity" | head -1 | tr -s ' '; }
dump() { adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1; }
WORDS='Agree and continue|同意并继续|同意|我已阅读并同意|允许|始终允许|仅在使用中允许|确定|确认|下一步|知道了|我知道了|跳过|去设置|去开启|去授权|开启|立即开启|授权|设为默认|设置为默认桌面|始终|ALLOW|Allow|ALWAYS|Always|OK|Agree|AGREE|Continue|Next|Skip|Set as default|Go to settings|Go to Settings|Enable|Grant|Authorize|Open|Confirm|Got it|Allow display over other apps|Permit drawing over other apps|Dudu|嘟嘟桌面|嘟嘟桌面PRO'
last=""; same=0
for i in $(seq -w 1 40); do
  sleep 4; dump
  adb exec-out screencap -p > "$OUT/$i.png"
  echo "---- step $i  top: $(top)"
  python3 - <<'PY'
import xml.etree.ElementTree as ET
try:
    t=[(n.get("text") or n.get("content-desc") or "").strip() for n in ET.parse("ui.xml").iter("node")]
    print("texts:", " | ".join(x for x in t if x)[:900])
except Exception as e: print("no ui", e)
PY
  show $i
  B=$(WORDS="$WORDS" python3 - <<'PY'
import os, re, xml.etree.ElementTree as ET
words=os.environ["WORDS"].split("|")
try: nodes=list(ET.parse("ui.xml").iter("node"))
except Exception: nodes=[]
for w in words:
    for n in nodes:
        t=(n.get("text") or n.get("content-desc") or "").strip()
        if t==w or (len(w)>=4 and t.startswith(w) and len(t)<=len(w)+16):
            x1,y1,x2,y2=map(int,re.findall(r"\d+",n.get("bounds"))); print(f"{(x1+x2)//2} {(y1+y2)//2} {w}"); raise SystemExit
# a settings switch that is off (overlay, notification access, usage access pages)
for n in nodes:
    if n.get("class","").endswith("Switch") and n.get("checked")=="false" and n.get("enabled")=="true":
        x1,y1,x2,y2=map(int,re.findall(r"\d+",n.get("bounds"))); print(f"{(x1+x2)//2} {(y1+y2)//2} <switch>"); raise SystemExit
PY
)
  sig=$(md5sum ui.xml | cut -c1-8)
  if [ "$sig" = "$last" ]; then same=$((same+1)); else same=0; fi; last=$sig
  if [ -n "$B" ] && [ $same -lt 3 ]; then set -- $B; adb shell input tap $1 $2; echo "tapped: ${*:3}"
  elif [ $same -ge 3 ]; then adb shell input keyevent KEYCODE_BACK; echo "pressed Back (screen unchanged)"; same=0
  fi
  case "$(top)" in *autoui*|*settings*|*Settings*|*resolver*|*Resolver*|*permissioncontroller*) : ;; *) [ -z "$B" ] && { adb shell am start -n $PKG/.ui.activity.launcher.LauncherActivity >/dev/null 2>&1 || adb shell monkey -p $PKG -c android.intent.category.LAUNCHER 1 >/dev/null 2>&1; echo "reopened Dudu (another app was in front)"; } ;; esac
done
echo "===== pages Dudu opened (ActivityManager START lines)"
adb logcat -d | grep -E "START u0|ActivityTaskManager: START|Displayed " | cut -c1-400 | head -150
echo "===== Home press"
adb shell input keyevent KEYCODE_HOME; sleep 4
echo "top after Home: $(top)"; adb exec-out screencap -p > "$OUT/home.png"; show home
echo "home now: $(adb shell cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tail -1)"
echo "===== what Dudu holds now"
adb shell dumpsys package $PKG | grep -E "granted=true|android.permission.SYSTEM_ALERT|enabled=" | head -60
adb shell appops get $PKG | head -40
echo "notif listeners: $(adb shell settings get secure enabled_notification_listeners)"
echo "accessibility: $(adb shell settings get secure enabled_accessibility_services)"
adb shell dumpsys package preferred-activities | grep -iA3 dudu | head -20
echo "===== Dudu log lines"
adb logcat -d | grep -iE "dudu|autoui" | grep -viE "ResourceType|OpenGL|EGL" | cut -c1-300 | tail -120
