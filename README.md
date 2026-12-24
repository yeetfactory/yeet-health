# Yeet Health

A better-looking home for the health data already on your Android phone. If you wear a Fitbit Air, or any band or watch that shares with Health Connect, Yeet Health shows your heart, sleep, workouts and steps on screens you'll want to open. It works with just a phone too.

Everything stays on your phone. There's no account, and the app can't reach the internet.

**[Download the latest APK](https://github.com/yeetfactory/yeet-health/releases/latest/download/YeetHealth-0.0.1.apk)** for Android 15 or newer

![Today with the heart rate line, Sleep in dark, and the widget gallery](docs/screenshots/hero.png)

## What it does

There's nothing to log. Everything comes from what your band and phone already record.

- **Today.** Your heart rate since midnight next to your usual day. Touch the line to read any moment, or pick another day.
- **Readiness.** One number for how recovered you are, with every reason and how much it counted.
- **Sleep.** Stages, bedtimes, and when to go to bed to reach your goal.
- **Fitness.** Active minutes this week, and each workout with its route, heart zones and pace. The same run from two apps is shown once.
- **Body.** HRV, resting heart rate, breathing, skin temperature and weight, each next to your own usual range, with what seems to move them.
- **Trends.** Your weeks side by side.
- **Live.** Your heartbeat straight from your band over Bluetooth, and two minutes of slow breathing.
- **26 widgets.** From one small square to everything on one card. They can match your wallpaper, or be light, dark or clear.
- **A few useful notifications.** Each has its own switch, and none of them are streaks.
- **Yours.** Light, dark, or follow the phone. Export everything to a file, or delete it all.

## Screenshots

<table>
  <tr>
    <td width="33%"><img src="docs/screenshots/workout.png" alt="A run, with its route coloured by heart zone, and the pace of each kilometre"></td>
    <td width="33%"><img src="docs/screenshots/body.png" alt="Body: each signal next to your own usual range"></td>
    <td width="33%"><img src="docs/screenshots/trends.png" alt="Trends in dark: resting heart rate, sleep and steps over the last weeks"></td>
  </tr>
  <tr>
    <td align="center">A workout</td>
    <td align="center">Body</td>
    <td align="center">Trends</td>
  </tr>
</table>

The numbers in these pictures are invented.

## Install

1. Download the APK from the [latest release](https://github.com/yeetfactory/yeet-health/releases/latest).
2. Open it and allow installing from this source. Play Protect may warn you, because the app isn't from the Play Store.
3. Open Yeet Health. It walks you through connecting your data, and every permission can be skipped.

## What it needs

- Android 15 or newer.
- For a Fitbit, keep the Google Health app installed. It syncs the band, and Yeet Health reads what it shares with Health Connect. The setup shows how to turn sharing on.
- For live heart rate, turn on Share heart rate for your band in Google Health.

## Limits

- This is an early version. Readiness hasn't been tried against many real nights yet.
- New data shows up only after Google Health syncs your band.
- Background updates run about every 30 minutes, when Android allows it.

## Disclaimer

Yeet Health isn't a medical device and doesn't give medical advice. It isn't made by or connected to Google or Fitbit.

## Building it

You need JDK 21 and the Android SDK with API level 37.

```sh
./gradlew :app:assembleDebug       # build a debug APK
./gradlew check                    # formatting, lint and tests
```

A release build needs your own signing key. Without one, it builds unsigned. Add a `keystore.properties` file to the project root, and never commit it:

```properties
storeFile=/path/to/your-release.jks
storePassword=...
keyAlias=...
keyPassword=...
```

Then run `./gradlew :app:assembleRelease`.

[AGENTS.md](AGENTS.md) explains how the code is laid out and the rules it keeps.

## License

Copyright (C) 2026 yeetfactory.

Yeet Health is open source, under the [GNU General Public License v3.0](LICENSE). You can use, change and share it. If you share a changed version, share its source code under the same license.

The license doesn't cover the Yeet Health name or logo.

Its fonts are [Fraunces](https://github.com/undercasetype/Fraunces) and [Bricolage Grotesque](https://github.com/ateliertriay/bricolage), under the SIL Open Font License. Their licences are in [third_party](third_party).
