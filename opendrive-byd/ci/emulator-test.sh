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
tap "Continue"
shot 01-home 3
# the automatic test runs without the idle screensaver (it would cover the pictures)
adb shell am start -n $PKG/.MainActivity --ei saver_min 0 --ei theme 3 >/dev/null; sleep 1
# the car's bars are hidden on home; the screensaver comes up and a tap takes it away
adb shell dumpsys window | grep -iE "mStatusBar|mNavigationBar|isVisible|immersive" | head -8
adb shell am start -n $PKG/.MainActivity --ez saver true >/dev/null; shot 01s-screensaver 3
adb shell input tap 900 500; shot 01t-after-wake 2
show 01-home; show 01s-screensaver; show 01t-after-wake
# the Clean look: its icons, its dashboard and its apps page, then back to Standard
adb shell am start -n $PKG/.MainActivity --es page home --ei style 2 >/dev/null; shot 02-clean-home 3
adb shell am start -n $PKG/.MainActivity --es open dashboard >/dev/null; shot 02-clean-dashboard 3
adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; shot 02-clean-apps 3
adb shell am start -n $PKG/.MainActivity --es page home --ei style 0 >/dev/null; shot 02-standard-again 3
# ---- the car's own system connection (CarShell): DiLink's adbd listens inside on 5555; here the
# emulator's adbd is switched to the same, then OpenDrive's Choose path must make OpenDrive Home
# the home app through it (answering the "Allow USB debugging?" question if the emulator asks)
echo "=== car connection test"
# the old add-on is installed first: Allow everything must remove it and make OpenDrive itself the Home
adb install -r "$(dirname "$1")/OpenDriveHome.apk" && echo "old home add-on installed"
adb logcat -d >> "$OUT/logcat-before-sizes.txt"; adb logcat -c
adb shell cmd role remove-role-holder android.app.role.HOME io.github.opendrive.byd 2>&1
echo "home before:"; adb shell cmd role get-role-holders android.app.role.HOME
adb tcpip 5555 2>&1; sleep 5; timeout 60 adb wait-for-device; sleep 5
adb devices
adb shell am start -n $PKG/.MainActivity --ez link true >/dev/null 2>&1; sleep 6
echo "add-on still installed: $(adb shell pm list packages io.github.opendrive.byd.home)"
adb shell uiautomator dump /sdcard/ui.xml >/dev/null 2>&1; adb pull /sdcard/ui.xml ui.xml >/dev/null 2>&1
echo "screen texts:"; python3 -c "import xml.etree.ElementTree as E;print([n.get('text') for n in E.parse('ui.xml').iter('node') if n.get('text')])" 2>/dev/null
tap "Always allow from this computer" 2>/dev/null; sleep 1; tap "Allow" 2>/dev/null; sleep 8
echo "home after:"; adb shell cmd role get-role-holders android.app.role.HOME
shot 30-car-report 1; show 30-car-report
echo "add-on after: [$(adb shell pm list packages io.github.opendrive.byd.home)] (want empty)"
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
adb shell am start -n $PKG/.MainActivity --es page permissions >/dev/null; shot 31p-permissions 3; show 31p-permissions
adb shell input keyevent KEYCODE_BACK; sleep 1

# ---- the new dock, the Apps page and every settings page
echo "=== dock and settings"
home; shot 40-dock 2; show 40-dock
echo "weather (from the internet, not the car):"; adb logcat -d -s OpenDriveWeather:I | grep -v "^-" | tail -3
# pin one of the car's windows (Wi-Fi) to the dock from the apps button
hold "Apps"; sleep 2; shot 40p-dock-picker 1; show 40p-dock-picker
tap "Wi-Fi"; sleep 2; shot 40w-dock-with-wifi 1; show 40w-dock-with-wifi
adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; shot 41-apps 3; show 41-apps
for c in 0 1 2 3 4 5 6; do
  adb shell am start -n $PKG/.MainActivity --ei settings_cat $c >/dev/null; shot 42-settings-$c 3; show 42-settings-$c
done
# the screensaver, in each of its looks
for st in 0 1 2 3; do
  adb shell am start -n $PKG/.MainActivity --ei saver_style $st --ez saver true >/dev/null; shot 47-saver-$st 3; show 47-saver-$st
  adb shell input tap 960 540; sleep 1
done
adb shell am start -n $PKG/.MainActivity --ei saver_style 0 >/dev/null; sleep 1
adb shell am start -n $PKG/.MainActivity --es page home --ei style 1 >/dev/null; shot 43-simple-dock 3; show 43-simple-dock
adb shell am start -n $PKG/.MainActivity --ei settings_cat 1 >/dev/null; shot 43s-simple-settings 3; show 43s-simple-settings
adb shell am start -n $PKG/.MainActivity --es page home --ei style 0 >/dev/null; sleep 2

# ---- a door opens: the car's 360 camera comes up, and closes again after the doors shut
# (the emulator has no BYD camera: Android's camera app stands in for it)
echo "=== door camera test"
adb shell am start -n $PKG/.MainActivity --es page home --es camera_pkg com.android.camera2 --ei door_mode 2 >/dev/null; sleep 4
adb logcat -c
adb shell am start -n $PKG/.MainActivity --ez door_camera_test true >/dev/null; sleep 3
echo "door open (want the camera):"; top
shot 44-door-camera 1; show 44-door-camera
sleep 9
echo "doors shut + 4 s (want OpenDrive):"; top
adb logcat -d -s OpenDriveCar:I | grep "door\|camera" | tail -5
adb shell am force-stop com.android.camera2

# ---- BYD Home: the car's own home stays up until the Home button
echo "=== BYD Home test"
home; adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; sleep 3
tap "BYD Home"; sleep 6
echo "after BYD Home + 6 s (want the stock launcher, not OpenDrive):"; top
adb logcat -d -s OpenDriveCar:I | grep "BYD Home\|takes its place" | tail -3
shot 45-byd-home 1; show 45-byd-home
adb shell input keyevent KEYCODE_HOME; sleep 4
echo "after the Home button (want OpenDrive):"; top

# ---- widgets: one from another app, placed on the home screen through the car's permission
echo "=== car page and wallpapers"
adb shell am start -n $PKG/.MainActivity --es open car >/dev/null; shot 48-car-page 3; show 48-car-page
adb shell am start -n $PKG/.MainActivity --es open wallpaper >/dev/null; shot 49-wallpapers 12; show 49-wallpapers
adb shell am start -n $PKG/.MainActivity --ez first_wallpaper true >/dev/null; sleep 20
adb logcat -d -s OpenDriveWallpaper | tail -8
home; shot 49h-home-wallpaper 2; show 49h-home-wallpaper
adb shell am start -n $PKG/.MainActivity --ei settings_cat 0 >/dev/null; shot 49s-look-settings 3; show 49s-look-settings
echo "=== widget picker"
adb shell am start -n $PKG/.MainActivity --ez add_menu true >/dev/null; shot 50-widget-picker 4; show 50-widget-picker
adb logcat -d -s OpenDriveWidgetList:I | sed 's/.*OpenDriveWidgetList: //' | sort -u
adb shell input swipe 1300 850 1300 250 600; shot 50b-widget-picker-more 2; show 50b-widget-picker-more
adb shell input swipe 1300 850 1300 250 600; shot 50c-widget-picker-more 2; show 50c-widget-picker-more
adb shell input keyevent KEYCODE_BACK; sleep 1; home
echo "=== new home cards"
adb shell am start -n $PKG/.MainActivity --ez cards_board true >/dev/null; shot 52-home-cards 4; show 52-home-cards
adb shell am start -n $PKG/.MainActivity --es fake_nav "Turn right onto Main Street" >/dev/null; shot 52n-home-navigating 3; show 52n-home-navigating
adb shell am start -n $PKG/.MainActivity --es fake_nav "" >/dev/null; sleep 1
adb shell am start -n $PKG/.MainActivity --ez add_menu true >/dev/null; shot 52p-add-menu 3; show 52p-add-menu
adb shell input keyevent KEYCODE_BACK; sleep 1
echo "=== app pages and music"
adb shell am start -n $PKG/.MainActivity --ez media_board true >/dev/null; sleep 2; adb shell input swipe 300 500 1600 500 400; shot 52b-music 3; show 52b-music
echo "=== driving view and moving pieces between pages"
adb shell am start -n $PKG/.MainActivity --es page home --ez drive_test true >/dev/null; shot 53-drive-view 8; show 53-drive-view
adb shell am start -n $PKG/.MainActivity --es page home --ez drive_test false >/dev/null; sleep 24
adb shell am start -n $PKG/.MainActivity --ez map_board true --es page home >/dev/null; sleep 3
adb shell input swipe 1300 500 1300 500 1200; shot 54-hold-to-edit 2; show 54-hold-to-edit
tap "To page 2"; shot 54c-moved 3; show 54c-moved
tap "Done"; sleep 1
echo "=== an achievement while in another app"
adb shell am start -n $PKG/.MainActivity --ez award_test true >/dev/null; sleep 1
adb shell am start -a android.settings.SETTINGS >/dev/null; shot 57-award-popup 5; show 57-award-popup
# routines: a made-up week of car starts, what OpenDrive learned, then a routine counting down
adb shell am start -n $PKG/.MainActivity --ez routine_test true >/dev/null; shot 58-routines-learned 4; show 58-routines-learned
adb shell am start -n $PKG/.MainActivity --ez routine_keep true >/dev/null; shot 58b-routines-kept 3; show 58b-routines-kept
home; adb shell am start -n $PKG/.MainActivity --ez routine_banner true >/dev/null; shot 58c-routine-countdown 3; show 58c-routine-countdown
sleep 12; adb logcat -d -s OpenDriveRoutine | tail -5; home
adb shell dumpsys notification --noredact | grep -A3 "opendrive_awards" | head -8
echo "=== the new default home: page 2 (utilities) and Apps"
adb shell am start -n $PKG/.MainActivity --es page home --ez default_board true >/dev/null; sleep 3
adb shell input swipe 1600 500 300 500 400; shot 55-page2 3; show 55-page2
adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; sleep 2; adb shell input swipe 900 900 900 300 500; shot 56-apps-list 2; show 56-apps-list
adb shell pm grant $PKG android.permission.ACCESS_FINE_LOCATION 2>/dev/null
adb emu geo fix -122.0312 37.3318 >/dev/null 2>&1
adb shell am start -n $PKG/.MainActivity --ez map_board true >/dev/null; shot 52m-live-map 25; show 52m-live-map; adb logcat -d -s OpenDriveMap | tail -20
adb shell input swipe 1600 500 300 500 400; shot 52a-app-page 3; show 52a-app-page
adb shell input keyevent KEYCODE_BACK; sleep 1
echo "=== energy, charging, trips, achievements"
adb shell am start -n $PKG/.MainActivity --ez seed_trips true --es open energy >/dev/null; shot 53-energy-flow 4; show 53-energy-flow
adb shell am start -n $PKG/.MainActivity --ez demo_charging true --es open energy >/dev/null; shot 53c-charging 40; show 53c-charging
adb shell am start -n $PKG/.MainActivity --ez demo_charging false >/dev/null; sleep 1
adb shell am start -n $PKG/.MainActivity --es open trips >/dev/null; shot 54-trips 3; show 54-trips
adb shell am start -n $PKG/.MainActivity --es open awards >/dev/null; shot 55-awards 3; show 55-awards
echo "=== car page looks"
adb shell am start -n $PKG/.MainActivity --es open car >/dev/null; shot 51-car-night 4; show 51-car-night
adb shell cmd uimode night no; sleep 3; shot 51d-car-day 1; show 51d-car-day
adb shell am start -n $PKG/.MainActivity --ei style 1 >/dev/null; shot 51s-car-simple 3; show 51s-car-simple
adb shell cmd uimode night yes; adb shell am start -n $PKG/.MainActivity --ei style 0 >/dev/null; sleep 2; home
echo "=== widget test"
adb shell am start -n $PKG/.MainActivity --es page home --ez add_widget true >/dev/null; sleep 6
# the widget's own setup screen (the clock asks which face): pick one, then it lands on the home screen
shot 46a-widget-setup 1
tap "Numeral"; sleep 5
shot 46-widget-added 1; show 46-widget-added
adb logcat -d -s OpenDriveWidget:I | tail -3
adb shell input keyevent KEYCODE_BACK; sleep 1
home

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

# customizing: accent colour, pin anything to a home tile and to the side bar, twelve tiles without the cards
adb shell am start -n $PKG/.MainActivity --ei settings_cat 0 >/dev/null; sleep 2
tap "Purple"; shot 05a-accent-purple 2
home; hold "Display"; shot 05b-tile-picker 2
tap "Phone"; shot 05c-tile-now-phone 2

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
# no climate app on the emulator: OpenDrive asks which of the car's apps to use
home; tap "Climate";   shot 12-climate-not-on-emulator 4; echo "Climate:" >> "$OUT/opened.txt"; top
adb shell input keyevent KEYCODE_BACK
# another app in front: the floating Home button is there and brings OpenDrive back
adb shell am start -a android.intent.action.SHOW_ALARMS
shot 13-other-app-with-home-button 4
d=$(adb shell wm density | grep -oE "[0-9]+" | tail -1); c=$((24 + 34 * d / 160)); cy=$((300 + 34 * d / 160))
adb shell input tap $c $cy; echo "tapped floating Home at $c,$cy"
shot 14-home-button-back 3
# day and night: the car's night mode switches the system to dark; by day OpenDrive is light
# Auto follows the sun: morning light (with the daylight wallpaper), night dark (with dusk)
adb shell am start -n $PKG/.MainActivity --ei theme 0 --ei sun_test 9 --es page home >/dev/null; shot 16-day-light-theme 4
adb shell am start -n $PKG/.MainActivity --es page launcher; shot 16b-day-launcher-settings 3
adb shell am start -n $PKG/.MainActivity --ei sun_test 22 --es page home >/dev/null; shot 17-night-dark-theme 4
adb shell am start -n $PKG/.MainActivity --ei theme 3 >/dev/null; adb shell cmd uimode night yes; sleep 1
show 16-day-light-theme; show 17-night-dark-theme
# the colour themes: Ocean at night, Sunset by day, then back to Graphite
adb shell am start -n $PKG/.MainActivity --ei theme 2 --ei palette 1 --es page home >/dev/null; shot 17b-ocean-night 4; show 17b-ocean-night
adb shell am start -n $PKG/.MainActivity --ei theme 1 --ei palette 4 --es page home >/dev/null; shot 17c-sunset-day 4; show 17c-sunset-day
adb shell am start -n $PKG/.MainActivity --ei theme 2 --ei palette 0 --es page home >/dev/null; shot 17d-graphite-night 4; show 17d-graphite-night
adb shell am start -n $PKG/.MainActivity --ei theme 3 --ei palette 0 >/dev/null; sleep 1
# Home button without the add-on: OpenDrive catches the press and comes to the front
adb shell am start -a android.intent.action.SHOW_ALARMS; sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 3
echo "Home button (no add-on):" >> "$OUT/opened.txt"; top
shot 17c-home-key-without-addon 1
adb shell am start -n $PKG/.MainActivity --es page home >/dev/null; sleep 2
adb shell input swipe 1500 600 400 600 300; shot 20-home-apps-page 2
# the car's Home button opens OpenDrive itself (OpenDrive is the Home, no add-on)
adb shell am start -a android.intent.action.SHOW_ALARMS; sleep 3
adb shell input keyevent KEYCODE_HOME; sleep 4
echo "Home button:" >> "$OUT/opened.txt"; top
shot 18-home-button-opens-opendrive 1
cat "$OUT/opened.txt"

# ---- screen sizes: every page at each size; the app logs each text that does not fit (OpenDriveCut)
adb logcat -d > "$OUT/logcat-before-sizes.txt"
for sz in 0 2 4; do
  adb logcat -d >> "$OUT/logcat-before-sizes.txt"; adb logcat -c
  adb shell am start -n $PKG/.MainActivity --es page home --ei size $sz >/dev/null; sleep 3
  shot size$sz-home 2
  adb shell am start -n $PKG/.MainActivity --es page apps >/dev/null; shot size$sz-apps 3
  for c in 0 1 2 3 4 5 6; do adb shell am start -n $PKG/.MainActivity --ei settings_cat $c >/dev/null; shot size$sz-settings-$c 2; done
  adb shell am start -n $PKG/.MainActivity --es page home >/dev/null; sleep 2
  hold "Wi-Fi"; shot size$sz-picker 2; adb shell input keyevent KEYCODE_BACK; sleep 1
  adb shell am start -n $PKG/.MainActivity --es page door_test >/dev/null; shot size$sz-doors 3
  sleep 8
  echo "=== cut texts at size $sz:"; adb logcat -d -s OpenDriveCut:W | grep -v "^-" | sed 's/^.*OpenDriveCut: //' | sort -u
done
adb shell am start -n $PKG/.MainActivity --es page home --ei size 2 >/dev/null; sleep 2
for f in size4-home size4-settings-1 size4-settings-3 size0-home 20-home-apps-page; do show $f; done

echo "=== Home question like any launcher: another home chosen, then OpenDrive opened by hand"
OTHER=$(adb shell cmd package query-activities --brief -a android.intent.action.MAIN -c android.intent.category.HOME | tr -d '\r' | grep "/" | grep -v "$PKG" | grep -vi "fallback\|settings" | head -1 | tr -d ' ')
echo "other home: $OTHER"
adb shell cmd package set-home-activity "$OTHER" || adb shell cmd role add-role-holder android.app.role.HOME "${OTHER%%/*}"
adb shell am force-stop $PKG; adb logcat -c
adb shell am start -n $PKG/.MainActivity >/dev/null
shot 60-home-question 6; show 60-home-question
adb logcat -d -s OpenDriveHome | tail -5
adb shell cmd package set-home-activity $PKG/.Home >/dev/null 2>&1 || true

adb logcat -d > "$OUT/logcat.txt"
cat "$OUT/logcat-before-sizes.txt" >> "$OUT/logcat.txt"
grep OpenDriveDoorArt "$OUT/logcat.txt" > "$OUT/door-art.txt" || true
if grep -q "FATAL EXCEPTION" "$OUT/logcat.txt"; then
  echo "CRASH DETECTED"; grep -A30 "FATAL EXCEPTION" "$OUT/logcat.txt" | head -60
  echo crash > "$OUT/RESULT.txt"
else
  echo "no crashes"; echo ok > "$OUT/RESULT.txt"
fi
