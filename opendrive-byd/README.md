# OpenDrive for BYD

A home screen for BYD DiLink head units (made on a Seal 05), built so that
**everything it opens is the car's own BYD software**.

It installs next to the older OpenDrive Launcher (`opendrive-launcher/`); the two have different
package names (`io.github.opendrive.byd` here).

## What it does

- **Home**: pages of cards you arrange yourself: speed, battery and range read from the car, a map,
  the music, energy, the trip, shortcuts to the car's own windows, apps and other apps' widgets.
- **Apps**: the car's apps and every installed app, with search and split screen. Press and hold an
  app to pin it to the dock.
- **The car's pages**: drive, energy, trips, achievements, and routines (what to open and set at
  each start of the car, by day and time).
- **OpenDrive settings**: driver profiles, look, dock, screensaver, doors and camera, permissions, updates.
- **Reverse**: OpenDrive draws nothing. The car's own reverse camera shows, and the floating
  Home button hides while the car is in R.
- **Doors**: when a door, the boot or the bonnet opens while parked, OpenDrive opens the car's own
  360 camera, or shows the car's own BYD drawings with that door open (chosen in the settings). The
  pictures are read at run time from the BYD apps on the head unit; OpenDrive contains no car
  pictures. If none are found, the alert lists what is open.

## Looks

Settings → Look → Style changes the whole app at any time:

- **Standard** (the one it starts with): cards you arrange yourself, with a dock.
- **Simple**: the same, flat and without outlines.
- **Clean**: a side bar, large icons and one dashboard with the map, music, speed and temperature.

## Installing

Install **OpenDriveBYD.apk** from the latest release and choose OpenDrive when Android asks for the
Home app. Later versions install from OpenDrive settings → Update & about. The earlier separate
"OpenDrive Home" add-on is no longer needed.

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
  **OpenDrive settings → Car**. Your choice always wins.

## Not yet checked on a real car

Changes are tested on the Android emulator and with simulated car data only. On the car, check:

- that each settings action opens BYD's page (some firmware may open a generic page);
- that the automatic app matching finds the right BYD apps;
- that BYD door pictures are found. **OpenDrive settings → Doors & camera** shows where they were
  found and which picture names matched; **Try it** shows the alert.

## Build

GitHub Actions builds the APK (`.github/workflows/opendrive-byd.yml`) and publishes it as the
release `opendrive-byd-<branch>`, then runs `ci/emulator-test.sh` on an emulator. The commands that
script sends (`--es open`, `--ez seed_trips`…) are answered on an emulator only.
