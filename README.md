# Calorie Tracker

`Calorie Tracker` is a compact Android app for tracking daily calories in versus calories out.

## What It Does

- Stores a one-time user profile with:
  - sex
  - goal
  - age
  - height
  - weight
  - body-fat percentage
  - NEAT factor
- Calculates a baseline calorie expenditure from `BMR × NEAT`
- Supports a manual override for baseline calories out
- Logs `calories in` and `calories out` as simple entries
- Reuses previous entries so common meals and activities can be added quickly
- Supports optional photos for logged items
- Shows the day as a visual calorie balance
- Displays today’s surplus or deficit and a simple body-impact interpretation
- Shows previous days in a calendar history view

## UI Notes

- High-contrast black/white design
- Separate intake and expenditure sections
- Compact single-page tracker flow

## Tech

- Kotlin
- Jetpack Compose
- DataStore
- Palette / image-assisted UI accents

## Build

Open the project in Android Studio with:

- Android SDK 35
- JDK 17

Or build from the CLI:

```bash
./gradlew :app:assembleDebug
./gradlew :app:assembleRelease
```

Debug APK output:

- `app/build/outputs/apk/debug/app-debug.apk`

Release APK output:

- `app/build/outputs/apk/release/app-release.apk`
