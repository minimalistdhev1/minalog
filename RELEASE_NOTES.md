# Minalog v3.0.2 — Release Notes

**Minalog — Your Personal Thought Space.**  
**Version:** `3.0.2` (`versionCode 2`)  
**Release Date:** December 24, 2026  
**Platform:** Android 5.0+ (`minSdk 21`, `targetSdk 36`)  
**Privacy:** 100% offline — no internet permission, no accounts, no cloud sync, no tracking

Minalog 3.0.2 brings together the complete curated stationery experience, daily affirmation scheduling, advanced text colour customisation, typography refinements, and critical editor and home-screen rendering fixes.

---

## Highlights in Version 3.0.2

### Visual Identity & Themes
- **Minalog brand & launcher icon**: Updated app name, tagline (*"Your Personal Thought Space."*), brand mark, and custom adaptive launcher icon.
- **Expanded theme system**: Choose between **Light**, **Paper-White**, **Dark**, **AMOLED Black**, **No Background** (custom offline wallpaper with frosted cards), and **Follow System**, paired with refined accent options including Coffee Brown and true Blue.
- **Redesigned Settings hub**: Organised into clear categories (*General*, *Themes & Appearance*, *Security & Privacy*, *Backup & Data*, *Notifications*, and *About & Updates*).

### Curated Cover Library & Writing Surface
- **48 offline stationery covers**: 4 artwork collections across 11 colour categories (*Blue*, *Green*, *Pink*, *Purple*, *Red & Burgundy*, *Brown & Coffee*, *Beige & Cream*, *Grey*, *Black*, *White*, and *Multicolour*).
- **Optional notebook binding & ruled paper**: Independent per-editor settings for Notes and Journals with spiral ring binding and **Exercise Book**, **Jotter**, and **Diary** line styles, custom line/margin colours, and line spacing controls.
- **Full-screen cover rendering**: Selected covers extend cleanly behind the entire Note and Journal interface, including top and bottom navigation areas, with frosted glass badges for readability.
- **Ring-binding & home-screen clipping fixes**: Shared safe-inset rendering keeps text cleanly separated from spiral rings, binding holes, and page edges across both editors and home-screen cards (Notes, Journals, and Affirmations), including wrapped lines and larger font sizes.
- **Grid view by default**: Streamlined library grid layout and compact collapsible daily affirmation header.

### Affirmations & Home-Screen Widgets
- **Inspire Me (200 original affirmations)**: Built-in collection of short-form affirmations organised across themes for encouragement, reflection, confidence, and growth, with non-repeating shuffle-bag playback.
- **Flexible scheduling modes**: Switch between **Daily**, **Scheduled** (time-slot schedules), **Weekly** (day-of-week assignments), and **Random** (custom display duration interval) modes.
- **Customisable home-screen widgets**: Configure widget layout, typography, accent colours, and cover backgrounds; automatically reschedules across device reboot, app updates, and time/timezone changes.

### Advanced Text Colour Customisation
- **Named curated palettes**: *Minalog Signature*, *Coffee & Parchment*, *Cover Harmonies*, and *Complementary Accents* tailored for light and dark surfaces.
- **Custom HSV colour picker**: Full colour wheel/picker with live cover preview, precise HEX (`#RRGGBB`) input, and saved reusable custom colours.
- **Cover-contrast prompt**: Alerts you when a chosen cover and text colour have low legibility, with quick access to the text colour customiser.
- **Rainbow Pop text style**: Optional multi-colour ink mode adapted automatically for light and dark backgrounds across Notes, Journals, Affirmations, and widgets.
- **Full persistence**: Manual text colours and Rainbow Pop persist across restarts and encrypted backups without silent auto-overwrites.

### Writing Experience, Typography & Bug Fixes
- **Cursor-stability fix (Notes & Journals)**: Eliminated the intermittent backwards cursor jump during rapid typing by maintaining synchronous local editor state (`EditorTextFieldState`). Typing continuously across new-note autosave ID assignment, stale asynchronous ViewModel echoes, focus flicker, and multi-keystroke IME bursts now keeps the cursor exactly at your insertion point while preserving deliberate middle-of-text edits, selection ranges, arrow navigation, and active IME composition.
- **Fixed field slot & semantic handling**: Kept the editable text field in a fixed layout slot when clearing placeholders and scoped raw semantic text overrides cleanly so screen readers and assistive tools always see the real underlying text.
- **Typography controls**: Categorised font picker and adjustable **App Font Weight** slider, plus memoised paragraph leaf-stop evaluation to avoid unnecessary per-keystroke work.
- **Non-destructive leaf typography**: Optional ornamental lowercase `i` and paragraph-ending full-stop leaves rendered purely visually — stored text, search, share, copy, and exports remain plain standard characters, and pressing Backspace on a leaf full stop restores an ordinary period first.
- **Offline writing helpers**: Auto-list formatting (numbered lists, `•` bullets from `- `, and `* ` lists with automatic renumbering and clean exit), standalone lowercase `i` auto-capitalisation, and offline spelling/grammar feedback with a personal dictionary.

### Audio, Security & Offline Backups
- **Local voice notes & audio journals**: Record and attach audio locally with zero internet access (`RECORD_AUDIO` requested only when you choose to record).
- **Protected Notes & Journals**: Local encryption using **Argon2id** key derivation and **AES-256-GCM** authenticated encryption, with biometric/PIN/pattern unlock and recovery rotation.
- **Trash & retention**: Recover accidentally deleted items before permanent removal.
- **Offline Backup & Export**: Create and restore password-encrypted `.mmbackup` archives (including notes, journals, media, and settings), or export readable unencrypted copies as PDF, TXT, Markdown, or media files.

---

## Download & Install (Android)

1. Open the **Releases** section on this GitHub repository and select **`v3.0.2`**.
2. Download the attached `.apk` file (e.g., `minalog-3.0.2-release.apk` or `minalog-3.0.2-debug.apk`).
3. On your Android device, tap the downloaded APK file.
4. If prompted, allow your browser or file manager to **Install unknown apps**, then confirm installation.
5. Open **Minalog** — no account or internet connection is required.

> **Upgrade note:** Android only allows installing an update over an existing copy signed with the *same* certificate. If you switch between a **debug** APK and a **signed release** APK, create an encrypted `.mmbackup` backup in **Settings → Backup & Data** first, uninstall the previous build, install the new APK, and restore your backup.

---

## Verification Summary
- Verified via Kotlin/Android Gradle compilation (`:app:assembleDebug`) and local JVM/Robolectric unit and Compose UI test suites covering cursor stability, auto-list formatting, home rendering & typography, ring binding, full-screen covers, pattern lock, journal feedback, and text colour customisation.
- **Note:** Automated checks run in a headless build environment. Before wide distribution, install the APK on a physical Android device (or emulator) to smoke-test soft-keyboard IME behaviour, microphone recording, widget placement, and biometric unlock.

---

## Checksums & Release Assets
When published via the included GitHub Actions workflow (`.github/workflows/android-release.yml`), each release automatically attaches:
- The installable APK (`minalog-<version>-release.apk` when signing secrets are configured, or `minalog-<version>-debug.apk` otherwise).
- A matching `.sha256` checksum file so you can verify download integrity.
