# Minalog

**Your Personal Thought Space.**  
*Offline-first personal notes, journals, and daily affirmations for Android — no accounts, no cloud, no tracking.*

**Current Version:** `3.0.2` (`versionCode 2`) • **Android:** 5.0+ (`minSdk 21`, `targetSdk 36`)  
See [`RELEASE_NOTES.md`](RELEASE_NOTES.md) for the full v3.0.2 changelog.

---

## For Users

### What You Can Do
- **Notes & Multi-Page Journals**: Write freely with optional spiral ring binding, ruled paper (**Exercise Book**, **Jotter**, **Diary**), offline auto-lists, standalone `i` auto-capitalisation, and offline spell/grammar suggestions with a personal dictionary.
- **48 Curated Offline Covers**: Four artwork collections across 11 colour categories that extend behind the full editor interface with frosted badges and smart contrast checks.
- **Custom Text Colours & Typography**: Curated palettes (*Minalog Signature*, *Coffee & Parchment*, *Cover Harmonies*, *Complementary Accents*), HSV colour wheel picker with HEX input, **Rainbow Pop** multi-colour mode, custom font weight slider, and optional decorative leaf typography (always stored as plain standard text).
- **200 Built-In Daily Affirmations & Widgets**: *Inspire Me* affirmation library with shuffle-bag rotation, **Daily** / **Scheduled** / **Weekly** / **Random** modes, and customisable home-screen widgets.
- **Themes That Fit Your Mood**: **Light**, **Paper-White**, **Dark**, **AMOLED Black**, **No Background** (your own offline wallpaper), and **Follow System**.
- **Voice Notes & Audio Journals**: Record and play back audio locally on your device.
- **Private Encryption & Backups**: Lock individual notes or journals with Argon2id + AES-256-GCM encryption (PIN, pattern, or fingerprint), recover deleted items from Trash, back up everything to a password-encrypted `.mmbackup` file, or export readable copies (PDF, TXT, Markdown, and media).

### Privacy & Permissions
Minalog declares **no `INTERNET` permission** — your writing never leaves your device unless you explicitly share or export it.

| Permission | Why It Is Used | Required? |
| :--- | :--- | :--- |
| `RECORD_AUDIO` | Record local voice notes and audio journals. | Optional (requested only when recording) |
| `RECEIVE_BOOT_COMPLETED` | Reschedule daily/rotating affirmation widgets after device restart. | Install-time |

### How to Download & Install on Android
1. Go to the **Releases** page of this GitHub repository and open **`v3.0.2`**.
2. Download the attached `.apk` file to your Android phone or tablet.
3. Tap the downloaded APK in your notifications or Files app.
4. If prompted, enable **Install unknown apps** for your browser or file manager, then tap **Install**.
5. Launch **Minalog** and start writing immediately — no sign-up required.

> **Switching between Debug and Release APKs?**  
> Export a password-encrypted backup in **Settings → Backup & Data** before uninstalling an older build signed with a different key, then restore it after installing the new APK.

---

## For Developers

### Tech Stack
- **Language & UI:** Kotlin `2.4.21`, Jetpack Compose (BOM `2024.09.00`), Material 3, Navigation Compose `2.8.9`
- **Persistence & Security:** Room `2.7.0` (KSP `2.3.5`), DataStore Preferences `1.1.7`, AndroidX Biometric `1.1.0`, BouncyCastle `1.81` (Argon2id + AES-256-GCM)
- **Build System:** Android Gradle Plugin `9.1.1`, Gradle `9.3.1`, JDK `21`, `compileSdk 36` (`minorApiLevel = 1`), `minSdk 21`, `targetSdk 36`
- **Application ID:** `com.aistudio.mandms.kqmxzp`

### Local Build & Test Commands
Build an installable debug APK:
```bash
./gradlew :app:assembleDebug
```
Output: `app/build/outputs/apk/debug/app-debug.apk`

Run JVM & Robolectric unit/Compose tests:
```bash
./gradlew :app:testDebugUnitTest
```

Run a specific test class (faster iteration):
```bash
./gradlew :app:testDebugUnitTest --tests "com.example.EditorCursorStabilityTest"
```

### Release Signing (Local)
Release builds in `app/build.gradle.kts` read signing credentials from environment variables (never commit keystores or passwords):
- `KEYSTORE_PATH` (defaults to `./my-upload-key.jks`)
- `STORE_PASSWORD`
- `KEY_PASSWORD`
- Key alias: `upload`

Build a signed release APK locally:
```bash
KEYSTORE_PATH=/path/to/my-upload-key.jks \
STORE_PASSWORD=your_store_password \
KEY_PASSWORD=your_key_password \
./gradlew :app:assembleRelease
```
Output: `app/build/outputs/apk/release/app-release.apk`

### Automated Builds & Releases (GitHub Actions)
This repository includes `.github/workflows/build-minalog.yml` (**Build Minalog**), which automatically runs tests, builds the APK, generates a SHA-256 checksum, writes a build summary, and uploads downloadable artifacts on every:
- **Push to `main`** and **Pull Request targeting `main`** (safe debug APK with short commit SHA in the filename; no release secrets exposed)
- **Version tag push (`v*`)** (publishes a **GitHub Release** using `RELEASE_NOTES.md`)
- **Manual run** via **Actions → Build Minalog → Run workflow** (optional toggles for tests and publishing a Release)

#### Option A: Quick Installable Debug Release (no setup required)
Push a version tag matching `v*`:
```bash
git tag v3.0.2
git push origin v3.0.2
```
Or open the **Actions** tab on GitHub → **Build Minalog** → **Run workflow** (enable **Publish a GitHub Release** to attach it to a release).  
When release signing secrets are not set, the workflow automatically builds `minalog-3.0.2-debug.apk` so users can download and sideload immediately.

#### Option B: Signed Release APK (recommended for public distribution)
Encode your upload keystore (alias `upload`) as base64 and add these three secrets under **GitHub Repository → Settings → Secrets and variables → Actions**:
1. `KEYSTORE_BASE64` — base64-encoded contents of your `.jks` keystore (`base64 -w 0 my-upload-key.jks`)
2. `STORE_PASSWORD` — keystore password
3. `KEY_PASSWORD` — key password for alias `upload`

With those secrets configured, non-PR builds (including `v3.0.2` tags and manual release runs) build and attach `minalog-3.0.2-release.apk` signed with your release key, and delete the temporary keystore file after the build finishes.

### Verification Scope
- Builds and tests are verified in a headless container via `:app:assembleDebug` and local JVM/Robolectric test suites.
- Run a quick physical-device smoke test (keyboard IME typing, audio recording, widget placement, and biometric unlock) prior to wide release.
