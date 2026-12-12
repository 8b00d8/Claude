# OpenDrive Launcher

A modern, open-source (MIT) home-screen launcher for BYD DiLink head units, made for a
**BYD Seal 05** whose stock home screen is hard to use. It runs on top of BYD's own system,
so you rarely need the stock home screen. It shows live car data, including speed, battery,
fuel and climate, in the same way as launchers such as Dudu. It has no Chinese SDKs, no
trackers, no ads and no internet permission.

## What's inside

| Page | What it does |
|---|---|
| Dashboard | Speedometer, gear, battery / EV range, fuel range, music, iPhone messages, climate, quick car tiles (lock, windows, boot, mirrors, defrost) |
| Main menu (Home button) | Every installed app, the car's own apps included, plus search. Long-press an app to add it to the dock |
| Car | Each window up / down, close all / vent / open all, sunroof and sunshade, lock, boot, mirrors, heated and cooled seats, heated wheel, defrost, EV / HEV, Eco / Normal / Sport, regenerative braking, odometer, 12 V, tyres |
| Climate | Both temperatures, fan, A/C, recirculation, auto, defrost, seats |
| Phone | The phone connected to the car's Bluetooth, calls and messages, incoming-call banner with Answer / Decline, iPhone link |
| Settings | Setup checklist, themes, screens, behaviour switches, vehicle diagnostics |

**Welcome, door and reverse screens.** Each one is drawn in the current theme:
- **Welcome screen** when the car starts: the theme's speedometer sweeps up and back, with a greeting, charge and range.
- **Door screen** when a door, the boot or the bonnet opens: the car from above with the open parts swung out.
- **Rear camera** in R: the live camera with red / yellow / green guide lines and the parking sensors. OpenDrive comes to the front in R even when another app is open. If the head unit does not share its camera with other apps, OpenDrive says so and the car's own camera screen is used instead.
- **Its own Wi-Fi, Bluetooth and Sound & display pages.** Pick a network and type the password, pair phones and speakers, set the media / call / ringtone / alert volumes and the screen brightness, all in OpenDrive's style.
- **Its own phone**: keypad, recent calls and contacts (from the phone paired with the car), instead of the car's phone app.
- **The car's settings app opens in OpenDrive.** When something opens BYD's settings (Wi-Fi, Bluetooth, sound, display), OpenDrive shows its own page instead. Settings → "Open the car's own settings" lets them through for 10 minutes when you really need them.
  Android limits: on Android 10+ only the system may switch Wi-Fi on or off (OpenDrive still lists, saves and joins networks; on Android 11+ Android shows a one-tap "Save network?" confirmation). On Android 13+ switching Bluetooth on shows a small system "Allow?" box. Brightness needs a one-time "Modify system settings" permission. Contacts and recent calls appear only if the head unit shares them with apps.

Each can be turned off, and tried, in **Settings → Screens** (the camera choice and mirror switch are there too).

**20 themes.** 10 in an Apple-like Liquid Glass style: the wallpaper is blurred and bent at the
panel edges by a real refraction shader (Android 13+; older Android versions get frosted glass
without refraction). The other 10 each have their own look: Synthwave, Carbon Racing, Grand
Tourer, Terminal, Paper, Aurora, Retro LCD, Cyber HUD, Candy Pop, Evergreen. The theme list is
generated from `tools/themes.py`, which updates both the app and the web preview.

## Install on the car

1. Download `OpenDriveLauncher.apk` from this repository's **Releases**.
2. Copy it to a USB stick and install it with BYD's file manager (or download it in the car's
   browser). Allow "install unknown apps" if asked.
3. Open **OpenDrive → Settings** and finish the three setup steps (each has a **Fix** button that
   opens the right Android screen):
   1. **Home button over apps**: allow "display over other apps". A round Home button floats over
      every app; tap it for the main menu, drag it anywhere.
   2. **Replace the stock home screen**: turn on **OpenDrive** under **Accessibility**. Whenever
      BYD's home screen appears (Home key, after a call, after the reversing camera), OpenDrive
      comes back on top straight away.
   3. **Messages, calls and music**: allow notification access.
4. Leave **Open when the car starts** on: OpenDrive opens at boot and every time the screen wakes.

### iPhone messages

Two ways, and both can run at once:

- **Through the car's Bluetooth (works on every car).** Pair the iPhone with the car as usual and
  turn on *Show notifications* for the car in the iPhone's Bluetooth settings. Messages and calls
  that the car's phone app receives are shown in OpenDrive.
- **iPhone link (direct, Android 12+ head units).** Turn on **iPhone link** in Settings. On the
  iPhone: *Settings → Bluetooth → OpenDrive* under Other Devices *→ Pair → Allow notifications*.
  This uses Apple's public notification service for Bluetooth accessories (ANCS), the same one
  smart watches use, so OpenDrive gets messages from every app (iMessage, LINE, WhatsApp...) and
  can answer or decline calls. Replying to messages is not possible with this service.

## Car data: how it works

DiLink firmware contains an unpublished vehicle API in `android.hardware.bydauto.*`, for example
`BYDAutoSpeedDevice`, `BYDAutoStatisticDevice` and `BYDAutoAcDevice`. Car launchers read speed,
battery and climate from it. OpenDrive calls this API at runtime through reflection, so the same
APK also runs on a phone or tablet. On those devices it falls back to **demo data**.

The class and method names come from community reverse engineering and **can change between
firmware versions**. To see exactly what your car exposes, open **Settings → Vehicle diagnostics**.
It lists every BYD interface it finds and the raw value of each getter. If a tile shows `--`, use
that screen to find the right method, then add its name to the candidate lists in
`app/src/main/java/io/github/opendrive/launcher/vehicle/BydAutoSource.kt`.

Some firmwares only let apps on BYD's whitelist use the vehicle API, or only apps that hold the
`BYDAUTO_*` permissions. If diagnostics shows the interfaces but their values throw
`SecurityException`, your firmware is blocking third-party access. The launcher, apps and media
still work; only the car tiles stay empty.

**Car and climate controls change real car settings.** OpenDrive finds the set-methods for
windows, locks, seats and so on by matching names in the BYD API, because BYD does not publish
them. Boot and mirrors are refused while the car is moving. **Settings → Vehicle diagnostics**
shows which control was matched to which method; **Share report** sends that list so mappings can
be corrected for your firmware. Use the controls at your own risk.

## Try it on an iPhone (or any browser)

`web-preview/index.html` is the same interface drawn at car-screen size, with simulated data,
all 20 themes, the welcome, door and reverse screens, and the floating Home button. Open it in Safari; it always shows the car's sideways screen.

## Build it yourself

Every push builds the APK with GitHub Actions (`.github/workflows/opendrive-launcher.yml`). To build
locally with Android Studio or the Android SDK:

```bash
cd opendrive-launcher
./gradlew assembleRelease   # → app/build/outputs/apk/release/app-release.apk
```

Stack: Kotlin, Jetpack Compose and Material 3. minSdk 26 (Android 8), targetSdk 34.

## Project layout

```
vehicle/  VehicleState and controls, BydAutoSource + BydControls (BYD API through reflection), DemoSource
apps/     installed apps and pinned apps
media/    now playing, using Android MediaSession
phone/    notification listener, iPhone link (ANCS), notice hub
service/  HubService (floating Home button, iPhone link), HomeGuardService, boot receiver
ui/       skins, wallpapers, Liquid Glass, dashboard, menu, car, climate, phone, settings, themes
tools/    themes.py: the 20 themes
```

Not affiliated with or endorsed by BYD or Apple. "BYD", "DiLink", "Seal" and "iPhone" are trademarks of their owners.
