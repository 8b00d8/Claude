# OpenDrive Launcher

A modern, open-source (MIT) home-screen launcher for BYD DiLink head units, made for a
**BYD Seal 05** whose stock home screen is hard to use. It runs on top of BYD's own system,
so you rarely need the stock home screen. It shows live car data, including speed, battery,
fuel and climate, in the same way as launchers such as Dudu. It has no Chinese SDKs, no
trackers, no ads and no internet permission.

UI language follows the system: **English** and **ไทย (Thai)** are included.

## What's on the home screen

| Area | Shows |
|---|---|
| Drive gauge | Speed (animated arc), gear P / R / N / D |
| Energy | Battery %, EV range, fuel % and fuel range (Seal 05 DM-i is a plug-in hybrid), total range, odometer |
| Media | Now playing from any music app (Spotify, JOOX, YouTube Music, radio…), with artwork and controls |
| Apps | 8 pinned apps. Long-press any app to pin or unpin it. The **All apps** button opens a searchable drawer |
| Climate bar | Power, driver and passenger temperature, fan speed, A/C compressor, recirculation |
| Status | Clock, date, outside temperature, and whether data is live from the car |

## Install on the car

1. Open the **Actions** tab (or **Releases**) of this repository and download `OpenDriveLauncher.apk`.
2. Copy it to a USB stick and install it on the head unit with BYD's file manager. You can also
   download it in the car's browser. Allow "install unknown apps" if the car asks.
3. Open **OpenDrive** and go to **Settings**:
   - **Floating home button**: turn it on and allow "display over other apps". A small button then
     floats above every app and takes you back to OpenDrive. This is the most reliable way to avoid
     the stock home screen, because many DiLink firmwares lock the Home key to BYD's launcher.
   - **Set as home app**: if your firmware allows it, the Home key will open OpenDrive.
   - **Open on start-up**: OpenDrive opens by itself when the car boots.
   - **Media controls**: give notification access so the player card works.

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

**Climate controls change real car settings.** They only send commands while the BYD API is
available, and they use the same set-methods as the car's own UI. Use them at your own risk.

## Try it on an iPhone (or any browser)

`web-preview/index.html` is a web version of the launcher UI with demo data. Open it in Safari, or add it to the home screen and rotate the phone sideways. It does not read a real car.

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
vehicle/  VehicleState, BydAutoSource (BYD API through reflection), DemoSource, VehicleRepository
apps/     installed apps and pinned apps
media/    now playing, using Android MediaSession
service/  floating home button and boot receiver
ui/       theme, home screen, app drawer, settings, diagnostics
```

Not affiliated with or endorsed by BYD. "BYD", "DiLink" and "Seal" are trademarks of their owners.
