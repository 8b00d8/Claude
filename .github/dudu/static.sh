#!/usr/bin/env bash
# What Dudu declares and which system pages / commands its code uses for Home and permissions.
set -u
APK="$1"
AAPT=$(ls $ANDROID_HOME/build-tools/*/aapt | tail -1)
echo "===== BADGING"; $AAPT dump badging "$APK" | grep -vE "^(application-label-|locales|densities)" | head -80
echo "===== MANIFEST"; $AAPT dump xmltree "$APK" AndroidManifest.xml | grep -E "E: (activity|activity-alias|service|receiver|provider|uses-permission|intent-filter|action|category|meta-data)|A: android:(name|enabled|exported|permission|value|priority)" | sed 's/(Raw: [^)]*)//' | head -700
curl -fsSL -o jadx.zip https://github.com/skylot/jadx/releases/download/v1.5.1/jadx-1.5.1.zip
mkdir -p jadx && (cd jadx && unzip -q ../jadx.zip)
timeout 900 jadx/bin/jadx -d src --no-res --show-bad-code -j 4 "$APK" >/dev/null 2>&1
echo "files: $(find src -name '*.java' | wc -l)"
g() { echo "===== $1"; grep -rnE "$2" src --include=*.java | grep -vE "/(androidx|android/support|com/google|kotlin|kotlinx|okhttp3|okio|retrofit2|com/tencent|com/amap|com/autonavi|com/baidu|org/greenrobot|io/reactivex|com/bumptech)/" | cut -c1-260 | head -${3:-60}; }
g "HOME category / default launcher" 'CATEGORY_HOME|category.HOME|ResolverActivity|ChooserActivity|HOME_SETTINGS|clearPackagePreferredActivities|addPreferredActivity|replacePreferredActivity|setDefaultLauncher|set-home-activity|ROLE_HOME' 80
g "component enable/disable" 'setComponentEnabledSetting' 40
g "settings pages" 'android\.settings\.[A-Z_]+|Settings\.ACTION_[A-Z_]+' 120
g "accessibility" 'enabled_accessibility_services|accessibility_enabled|AccessibilityService' 40
g "notification access" 'enabled_notification_listeners|NotificationListenerService|allow_listener' 40
g "overlay" 'canDrawOverlays|SYSTEM_ALERT_WINDOW|MANAGE_OVERLAY' 40
g "shell / adb / root" '"su"|"/system/bin/sh"|Runtime\.getRuntime\(\)\.exec|pm grant|appops|settings put|5555|adbkey|"adb |dadb|libadb' 80
g "secure settings writes" 'Settings\.(Secure|Global|System)\.put' 60
g "BYD" 'BYDAUTO|android\.hardware\.bydauto|BYDAuto[A-Za-z]*Device|com\.byd\.' 80
g "usage / foreground app" 'UsageStatsManager|PACKAGE_USAGE_STATS|getRunningTasks|getRunningAppProcesses' 40
g "widgets" 'bindAppWidgetIdIfAllowed|ACTION_APPWIDGET_BIND|AppWidgetHost' 30
g "boot / keep alive" 'BOOT_COMPLETED|ACC_ON|acc_on|SCREEN_ON|startForeground' 40
# the exact code behind Home and the permissions, file by file
show() { f=$(find src -path "*$1" | head -1); [ -z "$f" ] && { echo "##### missing $1"; return; }; echo "##### FILE $f ($(wc -l <"$f") lines)"; sed -n "${2:-1},${3:-400}p" "$f"; }
show com/dudu/autoui/manage/music/plugin/m0.java 1 400
show com/dudu/autoui/manage/i/h/e/w0.java
show com/dudu/autoui/manage/shellManage/bydSdk/DDBYDAutoDevice.java
show com/dudu/autoui/ui/activity/nset/content/byd/s0.java 1 260
show com/dudu/autoui/common/f1/r.java 1 300
show com/dudu/autoui/manage/i/h/e/n0.java 730 790
show com/dudu/autoui/manage/i/h/e/i0.java
show com/dudu/autoui/manage/i/h/e/j0.java 60 140
echo "##### overlay request (AndPermission)"; grep -rln "MANAGE_OVERLAY_PERMISSION\|canDrawOverlays" src/sources/com/yanzhenjie | head
for f in $(grep -rl "MANAGE_OVERLAY_PERMISSION" src/sources/com/yanzhenjie | head -3); do echo "##### FILE $f"; grep -n "Intent\|startActivity\|setPackage\|setClassName\|setComponent" "$f" | head -30; done
echo "##### who calls AndPermission overlay / notification pages in dudu"; grep -rn "a(9876)\|9876\|8897\|8898" src/sources/com/dudu | cut -c1-220 | head -20
echo "##### BYD hardware classes used"; grep -rhoE "android\.hardware\.bydauto\.[A-Za-z.]+" src/sources | sort | uniq -c | sort -rn | head -60
echo "##### BYD intents and packages"; grep -rhoE "\"(com\.byd|byd\.intent|android\.byd)[A-Za-z0-9_.]*\"" src/sources | sort | uniq -c | sort -rn | head -80
echo "##### permission-related strings (zh and en)"
timeout 600 jadx/bin/jadx -d res --no-src "$APK" >/dev/null 2>&1
for f in res/resources/res/values/strings.xml res/resources/res/values-en/strings.xml res/resources/res/values-zh-rCN/strings.xml; do [ -f "$f" ] && { echo "== $f"; grep -E "辅助|悬浮|通知使用|使用权|默认桌面|权限|保活|ADB|adb|Accessib|overlay|Overlay|permission|Permission|default launcher|Default launcher|notification access|Notification access" "$f" | cut -c1-260 | head -120; }; done
