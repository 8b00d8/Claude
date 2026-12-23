# OpenDrive for BYD

A clean, single-theme home screen for BYD DiLink head units (made on a Seal 05), built so that
**everything it opens is the car's own BYD software**.

It installs next to the older OpenDrive Launcher (`opendrive-launcher/`); the two have different
package names (`io.github.opendrive.byd` here).

## What it does

- **Home**: speed, gear, battery, fuel and range read from the car; what is playing; messages;
  eight buttons for the car's own windows: Wi-Fi, Bluetooth, Sound, Display, Climate,
  Energy and Vehicle.
- **Apps** (the main menu): two settings at the top:
  - **Settings**: the car's own BYD settings.
  - **Launcher settings**: OpenDrive's own settings (home screen, Home button, door alert,
    shortcuts, vehicle data).
  Below them are the car's apps (phone, climate, energy...) and every installed app. Press and
  hold an app to pin it to the side bar.
- **Reverse**: OpenDrive draws nothing. The car's own reverse camera shows, and the floating
  Home button hides while the car is in R.
- **Door alert**: when a door, the boot or the bonnet opens while parked, OpenDrive shows the
  car's own BYD drawings of the car with that door open, and animates them closed again. The
  pictures are read at run time from the BYD apps already on the head unit. OpenDrive contains
  no car pictures and draws none. If no BYD pictures are found, the alert lists what is open.

## Looks

Settings → Look → Style changes the whole app at any time:

- **Standard** (the one it starts with): cards you arrange yourself, with a dock.
- **Simple**: the same, flat and without outlines.
- **Clean**: a side bar, large icons and one dashboard with the map, music, speed and temperature.

## Installing

The car's installer refuses apps it considers risky, so OpenDrive itself does not register as a
home-screen app and does not request BYD's vehicle permissions. Two downloads:

- **OpenDriveBYD.apk**: the app.
- **OpenDriveHome.apk**: a tiny add-on whose only job is to be the home app; the car's Home button
  lands there and it opens OpenDrive. Choose it as the home app when Android asks (or under
  Settings → Apps → Default apps → Home app). If the car refuses this add-on, OpenDrive still
  works; it opens when the car starts and the floating Home button brings it back.

Climate and car data use BYD's `android.hardware.bydauto` classes through a Context wrapper that
answers BYD's in-process permission checks (the approach the open-source byd-thaivoice project
measured working on BYD units). Music buttons send media keys, which needs no permission; song
names need notification access, which some cars hide.

## How "open the car's own window" works

- Wi-Fi, Bluetooth, Sound, Display and Settings use Android's standard settings actions
  (`Settings.ACTION_WIFI_SETTINGS` and so on). The head unit answers them with its own settings app.
- Phone, Climate, Energy, Vehicle, Music, Radio and Maps are found among the
  installed apps by package and app name, preferring BYD/DiLink apps.
- If a button opens the wrong thing, or nothing, choose the right app in
  **Launcher settings → Shortcuts**. Your choice always wins.

## Not yet checked on a real car

This was built and tested on the Android emulator only. On the car, check:

- that each settings action opens BYD's page (some firmware may open a generic page);
- that the automatic app matching finds the right BYD apps;
- that BYD door pictures are found. **Launcher settings → Door alert** shows where they were
  found and which picture names matched; **Try it** shows the alert.

## Build

GitHub Actions builds the APK (`.github/workflows/opendrive-byd.yml`) and publishes it as the
release `opendrive-byd-<branch>`, with emulator screenshots in `opendrive-byd-screenshots-<branch>`.
