# Embroidery Studio Native (Android) — Agent Operating Guide

This file is the entry point for any AI coding agent (Hermes, Claude Code, Codex, etc.) or developer continuing work on the native Android version of Embroidery Studio.

## 1. Project Identity & Goal

- **Project Path**: `/home/chintu/projects/embroidery-studio-native/`
- **Legacy PWA Source (Reference Only, DO NOT MODIFY)**: `/home/chintu/projects/embroidery-studio/`
- **Legacy TWA Wrapper (Reference Only, DO NOT MODIFY)**: `/home/chintu/projects/embroidery-studio-apk/`
- **Target**: True offline-first **native Kotlin + Jetpack Compose** Android app compiled to a signed `.apk`.
- **Hard Constraint**: Zero browser, zero Chrome Custom Tabs, zero WebView. Must run 100% offline with native Android UI, Storage Access Framework (SAF), native Intents, and native ZIP I/O.
- **Data Compatibility**: Must read/write the **exact same folder structure and `design.json` / `.zip` format** used by the PWA so existing embroidery folders and backups on the user's phone work out-of-the-box.

## 2. Environment & Target Hardware

- **Host OS**: Linux (`x86_64`)
- **Java**: OpenJDK 17 (`/usr/bin/java`)
- **Android SDK**: `/home/chintu/Android/Sdk`
  - `adb`: `/home/chintu/Android/Sdk/platform-tools/adb`
  - Installed platforms: `android-34`, `android-36`
  - Installed build-tools: `34.0.0`, `35.0.0`, `36.1.0`
  - Cached Gradle distribution: `gradle-8.11.1-bin` (`~/.gradle/wrapper/dists/`)
- **Connected Physical Test Device**:
  - Model: Samsung Galaxy J5 Prime (`SM_G570F`)
  - Serial: `4210ff1bd8766465`
  - Android Version: **8.0.0 (API 26)**
  - Therefore `minSdk` **must be <= 26** (use `minSdk = 24`).
- **Signing Keystore (Existing)**:
  - Path: `/home/chintu/projects/embroidery-studio-apk/android.keystore`
  - Alias: `embroidery`
  - Package / `applicationId`: `com.chintu.embroidery` (confirm before release install if upgrading over TWA or using a new ID like `com.chintu.embroidery.native` if keeping both side-by-side).

## 3. Handoff Protocol (Read This First Every Session)

1. Read `agent.md` (this file), `architecture.md`, and `tracker.md`.
2. Check `tracker.md` for the first unchecked task (`[ ]`) or in-progress task (`[~]`).
3. Verify connected phone & repo state:
   ```bash
   adb devices -l
   git -C /home/chintu/projects/embroidery-studio-native status
   ```
4. Work on **one coherent phase/task at a time**.
5. After completing a task:
   - Run unit tests (`./gradlew testDebugUnitTest`).
   - Build debug APK (`./gradlew assembleDebug`).
   - Install & smoke-test on `SM_G570F` (`adb install -r ...` + `adb logcat` check for crashes).
   - Update `tracker.md` checkboxes and append a concise entry to the **Session Handoff Log** at the bottom of `tracker.md`.

## 4. Essential Commands

```bash
# Build debug APK
./gradlew assembleDebug

# Run JVM unit tests
./gradlew testDebugUnitTest

# Check connected physical phone
adb devices -l

# Install & launch on connected phone
adb install -r app/build/outputs/apk/debug/app-debug.apk
adb shell am start -n com.chintu.embroidery/.MainActivity

# Watch app logs / crashes
adb logcat -s AndroidRuntime:E EmbroideryStudio:D

# Take screenshot from phone for visual verification
adb exec-out screencap -p > /tmp/phone_screen.png
```

## 5. Non-Negotiable Engineering Rules

1. **Never compress original photos on save or ZIP export**: Copy raw bytes untouched (`original-reference.<ext>`, `completed-<N>.<ext>`). Only thumbnails (`thumbnail.webp`/`thumbnail.jpg`, max 320px) and Instagram-normalized share copies (JPEG quality 100 with EXIF orientation baked in) are re-encoded.
2. **Preserve `design.json` schema parity**: See `architecture.md` Section 4. Do not rename or drop JSON keys.
3. **Never block the main thread**: All SAF (`DocumentFile`), bitmap decoding, thumbnail generation, ZIP read/write, and file copies must run on `Dispatchers.IO`.
4. **Reset selection state on navigation**: Switching screens/tabs or deleting a design must clear/update `selectedCodes` cleanly.
5. **Validate ZIP paths on import**: Reject path traversal (`..`, leading `/`) and folders missing valid `design.json` with a `code` field.
6. **Keep UI faithful to the design system**: Exact light/dark color tokens from `architecture.md` Section 6, no horizontal overflow on narrow 360dp screens (`SM_G570F` is 720x1280px / ~360dp wide).
7. **Always test on the physical phone (`SM_G570F`, API 26)**: Never assume Compose/SAF/FileProvider behavior without verifying on API 26.
