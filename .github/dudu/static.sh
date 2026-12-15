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
echo "##### Test Tool usage"
for f in $(grep -rl "byddevelopmenttools\|carsettings" src/sources/com/dudu | head -6); do echo "##### FILE $f"; n=$(grep -n "byddevelopmenttools\|carsettings" "$f" | head -1 | cut -d: -f1); sed -n "$((n>40?n-40:1)),$((n+40))p" "$f"; done
