# Minalog — Version 3.0.2

Minalog is an offline-first personal journaling, notes, and daily affirmation Android application built with Kotlin, Jetpack Compose, Material 3, Room, and DataStore.

## What's New in Version 3.0.2
- **Curated Cover Library (48 Covers)**: Four offline cover collections organized across colour categories with an optional runtime-rendered spiral notebook binding.
- **Minalog Brand & Theme Refinements**: Updated Minalog visual identity, Coffee Brown, true Blue rendering, Light / Dark / AMOLED themes, and custom adaptive launcher icon.
- **Affirmation Scheduling & Widgets**: Daily, scheduled time-slot, and timed rotation modes with home-screen widgets supporting cover backgrounds, typography, and accent colours.
- **Writing Experience & Contrast Helpers**: Optional ruled paper, offline auto-list & typo correction, cover-contrast legibility checks, and Argon2id-encrypted `.mmbackup` archives.
- **Advanced Text Colour Customisation**:
  - Named curated palettes inspired by Minalog themes, parchment tones, and the 48 covers.
  - Custom HSV colour wheel picker with live cover preview, HEX (`#RRGGBB`) entry, and reusable saved custom colours.
  - Optional **Rainbow Pop** expressive multi-colour text mode across notes, journals, affirmations, and widgets.
  - Full persistence of manual text colours and Rainbow Pop across restarts and encrypted backups without silent auto-overwrites.

## Build & Test Commands
Build the debug APK:
```bash
./gradlew :app:assembleDebug
```
Output APK: `app/build/outputs/apk/debug/app-debug.apk`

Run JVM & Robolectric unit tests:
```bash
./gradlew :app:testDebugUnitTest
```

## Release Signing Requirements
Release builds in `app/build.gradle.kts` require an upload keystore configured via environment variables (never committed to source control):
- `KEYSTORE_PATH` (defaults to `./my-upload-key.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- Key alias: `upload`

Once configured, build a signed release APK or bundle with:
```bash
./gradlew :app:assembleRelease
```

## Verification Scope
- Verified in this build environment via Kotlin compilation (`assembleDebug`) and local JVM/Robolectric unit & UI test suites.
- Physical device or Android emulator installation and interactive device smoke tests were not executed in the headless build container and should be run on target hardware prior to store distribution.
