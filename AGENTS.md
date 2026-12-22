# AGENTS.md

Yeet Health is an Android app that shows the health data in Health Connect: heart, sleep, workouts, steps and body signals. It was made for a Fitbit Air, and works with any band or watch, or just a phone. The [README](README.md) explains what it does for the people who use it.

## Setup

- JDK 21 and the Android SDK with API level 37.
- One module, `:app`: Kotlin 2.4, the Android Gradle plugin 9 with its built-in Kotlin, Jetpack Compose, Room through KSP, and WorkManager.
- Versions live in `gradle/libs.versions.toml`. Add dependencies there, not in the build files.
- Git hooks run through [Lefthook](https://lefthook.dev). Set them up once per clone with `brew install lefthook && lefthook install`.

## Commands

| Command | What it does |
| --- | --- |
| `./gradlew check` | Formatting, Android Lint and every unit test. Work isn't done until this passes. |
| `./gradlew spotlessApply` | Fixes formatting. |
| `./gradlew :app:testDebugUnitTest --tests 'top.yeetfactory.health.data.StoreTest'` | Runs one test class. |
| `./gradlew :app:assembleDebug` | Builds a debug APK. |
| `adb shell am broadcast -n top.yeetfactory.health/.SampleReceiver` | Debug builds only: adds 90 invented days and skips setup. Use it on an emulator without Health Connect access, or the next read replaces today. |
| `adb shell am start -n top.yeetfactory.health/.MainActivity --es screen sleep` | Opens any screen by its route. |

Tests run on the JVM, with Robolectric for Android code. They don't need a phone or an emulator.

## Layout

The code is in `app/src/main/java/top/yeetfactory/health/`.

- `core/` holds the rules, in plain Kotlin with no Android in them. `Health` is one snapshot of everything, and every screen, widget and notification reads from it. Readiness, usual ranges, zones, duplicate workouts, insights, notices and all text made from numbers live here. New logic goes here, with a test.
- `data/` reads Health Connect (`HealthConnect`), keeps a copy in Room (`Database`) and joins the two (`Repository`). Days are stored as 288 five-minute slots.
- `live/` is the Bluetooth link to the band (`HeartLink`), the live state (`Live`) and the service behind its notification.
- `notify/` holds the background read and the notifications. `core/Notices.kt` decides what's worth saying.
- `draw/` draws every chart on Android's own canvas, so screens and widgets share them. `Inks` holds the colours and `Faces` the two fonts: Fraunces from 20 sp up, Bricolage Grotesque below.
- `ui/` holds the Compose screens. `Kit.kt` has the shared parts and `Main.kt` the tabs and routes. `Setup.kt` is the first run.
- `widget/` holds the widgets. Each is a `WidgetKind`, drawn by `WidgetArt` as one picture.
- `app/src/debug/` holds the sample data receiver. It never ships in a release build.

To add a widget: a `WidgetKind` with its own receiver class, a drawing in `WidgetArt`, two strings, a file in `res/xml/`, and a receiver in the manifest. The tests check that each has a receiver and draws at every size.

## Rules that must not break

- **No internet.** The app never gets the INTERNET permission, directly or through a library. The manifest strips it, and `ManifestTest` fails if it comes back.
- **Read only.** The app never asks to write to Health Connect.
- **Data stays on the phone.** Android backup and device transfer stay off.
- **Every chart answers a question.** It shows a value at the moment you touch, or how today compares with your usual. No decoration, and no 3D for now.
- **Missing isn't zero.** A night without the band is left out of averages, never counted as no sleep.
- **Never assume a band.** Someone may only have a phone.
- **No medical advice.** Say what's higher or lower than usual, never what it means for someone's health.
- **No manual logging.** Nobody types in nights, weights or workouts. The data comes from Health Connect, and goals are the only numbers people set.
- **The clock is the phone's.** Show times in its 12 or 24 hour format.
- **No "·" separators.** Use words.

## Things Health Connect does

- An answer over about 500 KB is refused, so five-minute readings are asked for three days at a time.
- Reads fail while the phone is locked, unless the person allows reading in the background.
- History older than 30 days needs its own permission.
- After someone turns a permission down twice, Android stops asking. The app then opens Health Connect's own page.
- Strava and Google Health can both write the same workout, so `Workouts.distinct` keeps the one with more detail.

## Database changes

Room exports each schema version to `app/schemas/`. To change an entity, bump the version, write a migration that keeps every row, commit the new schema and add a test that upgrades real rows. Never use a destructive migration, because history older than Health Connect keeps would be lost.

## Code style

- Formatting and lint are enforced: ktlint in its `ktlint_official` style with compose-rules, strict Android Lint, and Kotlin warnings as errors.
- Fix the code. Don't suppress a rule, add a baseline or loosen a setting, unless an older Android version leaves no other way.
- In Compose, every composable that draws takes `modifier: Modifier = Modifier` and applies it to its root. Callbacks are named in the present tense.
- Colours come from `LocalPalette.current`. Don't create other CompositionLocals.
- Test names are sentences in backticks. Comments explain why, in plain sentences.
- Screenshots come from the sample data, never from someone's real health data.

## Releases

- Never commit `keystore.properties`, `*.jks` or `local.properties`. Release builds read the signing key from `keystore.properties`.
- Keep using the key that signed 0.0.1. Android refuses to update an app signed with a different one.
- Raise `versionCode` and `versionName`, run `./gradlew check` and `./gradlew :app:assembleRelease`, and try that APK on an emulator, because release builds are shrunk.
- Attach it to a GitHub release tagged `vX.Y.Z` as `YeetHealth-X.Y.Z.apk`, and update the download link in the README.
