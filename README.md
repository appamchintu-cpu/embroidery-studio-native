# Embroidery Studio

An offline-first Android app for cataloging embroidery designs, storing reference and completed work photos in a user-selected phone folder, and sharing designs directly to WhatsApp, Instagram, or the Android share sheet.

Built in Kotlin and Jetpack Compose with zero cloud backend and no `INTERNET` permission required.

## Download & Install

Grab the prebuilt APK directly from this repository or the Releases page:

- Repo APK: [`apk/embroidery-studio-native-v2.3.0.apk`](apk/embroidery-studio-native-v2.3.0.apk)
- GitHub Releases: [v2.3.0 Stable](https://github.com/appamchintu-cpu/embroidery-studio-native/releases/tag/v2.3.0)

Install on Android 7.0+ (API 24+): download the APK onto your phone and open it (allow "Install unknown apps" if prompted). On first launch, choose or create a folder on your device storage — permissions persist across restarts and reboots.

## Features

- **Folder-first offline storage (SAF)**: Pick any folder on your phone via Android's Storage Access Framework. Every design lives in its own subfolder (`<CODE>/design.json`, `original-reference.<ext>`, `completed-1.<ext>`, `thumbnail.<webp|jpg>`) so your files stay portable and readable outside the app.
- **Fast local catalog**: Search by design code/name/notes, filter by category chips, sort (newest, oldest, A-Z), and toggle light/dark theme.
- **Add & edit designs**: Capture photos with the camera or pick multiple images from the gallery for both Supplier/Reference and Completed Embroidery sections.
- **Continuous detail feed & zoom**: Open a design and scroll down through its Reference and Completed photos; the next designs continue automatically in the same feed. Tap any photo to open the full-screen viewer with pinch-to-zoom (`1x`-`4x`), pan, and double-tap zoom.
- **Multi-select & sharing**: Long-press design cards to select multiple designs, or share from a design's detail view to Instagram, WhatsApp, or the system share sheet (with caption auto-copied to clipboard).
- **ZIP backup & restore**: Export single designs or the entire catalog as uncompressed ZIP backups and import them back with overwrite or skip-existing options.
- **In-app self-update**: One-tap **Update** button in Settings checks GitHub Releases, downloads the signed APK with progress, installs via Android `PackageInstaller`, and reopens automatically.

## Folder Structure on Phone

```text
<Connected Root Folder>/
└── JC001/
    ├── design.json
    ├── original-reference.jpg
    ├── completed-1.jpg
    ├── completed-2.jpg
    └── thumbnail.jpg
```

## Tech Stack

- **Language**: Kotlin
- **UI**: Jetpack Compose + Material 3
- **Image loading & EXIF**: Coil + `androidx.exifinterface`
- **Storage**: Android SAF (`androidx.documentfile`) + `kotlinx.serialization`
- **Min SDK**: 24 (Android 7.0) | **Target SDK**: 35 | **Compile SDK**: 36

## Project Structure

```text
app/src/main/java/com/chintu/embroidery/
├── EmbroideryApp.kt
├── MainActivity.kt
├── data/
│   ├── model/DesignRecord.kt
│   ├── share/NativeShareManager.kt
│   └── storage/
│       ├── ImageProcessor.kt
│       ├── LocalIndexCache.kt
│       ├── SafDesignStorage.kt
│       └── ZipBackupManager.kt
└── ui/
    ├── components/CommonComponents.kt
    ├── screens/
    │   ├── BrowseScreen.kt
    │   ├── DetailScreen.kt
    │   ├── SettingsScreen.kt
    │   ├── SetupScreen.kt
    │   └── UploadEditScreen.kt
    ├── state/StudioViewModel.kt
    └── theme/
```

## Build from Source

Requires JDK 17 and an Android SDK matching `compileSdk = 36` (configured via `local.properties` or `ANDROID_HOME`).

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK outputs to `app/build/outputs/apk/debug/app-debug.apk`.
