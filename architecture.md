# Embroidery Studio Native — Architecture Blueprint

## 1. Overview

Native offline-first Android application replacing the PWA (`/home/chintu/projects/embroidery-studio/`) and TWA (`/home/chintu/projects/embroidery-studio-apk/`).

- **Language**: Kotlin 2.x
- **UI Toolkit**: Jetpack Compose + Material 3
- **Minimum SDK**: API 24 (Android 7.0) — supports test device `SM_G570F` (Android 8.0 / API 26)
- **Compile SDK**: 35 or 36 (installed locally: `android-34`, `android-36`)
- **Target SDK**: 35
- **Build System**: Gradle 8.11.1 (Kotlin DSL `build.gradle.kts`)
- **Offline Requirement**: 100% offline. No network permissions (`INTERNET` not required). Zero WebView, zero browser redirects.

## 2. Package & Module Layout

Single Gradle module (`:app`) to minimize build complexity:

```
com.chintu.embroidery/
├── EmbroideryApp.kt                 # Application singleton / dependency container
├── MainActivity.kt                  # Single-activity Compose host, Intent/SAF launchers
├── data/
│   ├── model/
│   │   ├── DesignRecord.kt          # @Serializable data class matching design.json
│   │   └── AppSettings.kt           # Theme mode, root SAF tree URI, sort order
│   ├── storage/
│   │   ├── SafDesignStorage.kt      # DocumentFile/DocumentsContract folder scanner & writer
│   │   ├── LocalIndexCache.kt       # Fast local JSON cache in filesDir for instant startup
│   │   ├── ImageProcessor.kt        # Thumbnail (320px), EXIF orientation, Instagram JPEG norm
│   │   └── ZipBackupManager.kt      # STORE-mode ZIP export & STORE/DEFLATE ZIP import
│   └── share/
│       └── NativeShareManager.kt    # Clipboard + FileProvider + WhatsApp / Instagram Intents
└── ui/
    ├── theme/
    │   ├── Color.kt                 # Exact light/dark tokens from PWA styles.css
    │   └── Theme.kt                 # MaterialTheme wrapper + status bar styling
    ├── state/
    │   └── StudioViewModel.kt       # Unidirectional state + Coroutines (Dispatchers.IO)
    ├── components/
    │   ├── AppHeader.kt             # Brand title, folder status dot, theme & settings icons
    │   ├── BottomNavBar.kt          # All Designs / Upload tabs
    │   ├── DesignCard.kt            # 1:1 thumbnail, long-press select, checkmark badge
    │   └── PhotoViewerDialog.kt     # Full-screen pinch-to-zoom, pan, Fit/100%-300% controls
    └── screens/
        ├── SetupScreen.kt           # Connect Embroidery Folder onboarding card
        ├── BrowseScreen.kt          # Search, selection bar, category chips, sort, 2+ col grid
        ├── UploadEditScreen.kt      # Create/Edit design form, Camera + Gallery pickers
        ├── DetailScreen.kt          # HorizontalPager swipe between designs, metadata, photos
        └── SettingsScreen.kt        # Change Folder, Rescan, Full ZIP Export, ZIP Import
```

## 3. Core Dependencies

- `androidx.core:core-ktx`
- `androidx.activity:activity-compose`
- `androidx.compose.ui:ui`, `androidx.compose.material3:material3`, `androidx.compose.material:material-icons-extended`
- `androidx.lifecycle:lifecycle-viewmodel-compose`, `androidx.lifecycle:lifecycle-runtime-compose`
- `androidx.documentfile:documentfile` (SAF directory traversal & creation)
- `androidx.exifinterface:exifinterface` (EXIF orientation handling without recompressing originals)
- `io.coil-kt:coil-compose` (async disk/SAF `content://` image & thumbnail loading with memory/disk cache)
- `org.jetbrains.kotlinx:kotlinx-serialization-json` (fast `design.json` & index cache parsing)
- Test: `junit:junit`, `org.jetbrains.kotlinx:kotlinx-coroutines-test`

## 4. Storage & Data Schema Compatibility

### 4.1 Folder Selection & Persistence (SAF)
- Use `ActivityResultContracts.OpenDocumentTree()`.
- Immediately persist grant via `contentResolver.takePersistableUriPermission(uri, FLAG_GRANT_READ_URI_PERMISSION or FLAG_GRANT_WRITE_URI_PERMISSION)`.
- Store `rootTreeUri` string in `SharedPreferences` (`embroidery_prefs`).
- Validate grant on app launch via `contentResolver.persistedUriPermissions`; if revoked/missing, show `SetupScreen`.
- Unlike the browser PWA (`showDirectoryPicker`), permission survives app restarts and device reboots.

### 4.2 On-Disk Folder Structure (100% PWA-Compatible)
```
<Connected Root Folder>/
└── <CODE>/                          # Sanitized uppercase code (e.g., JC001)
    ├── design.json                  # Design metadata
    ├── original-reference.<ext>     # Optional untouched supplier/reference photo
    ├── completed-1.<ext>            # Optional untouched completed photo(s)
    ├── completed-2.<ext>
    └── thumbnail.<webp|jpg>         # Generated <=320px preview for fast grid rendering
```

### 4.3 `design.json` Schema
```json
{
  "code": "JC001",
  "name": "Floral Peacock",
  "categories": ["Bridal", "Blouse"],
  "notes": "Gold zari border",
  "referenceFile": "original-reference.jpg",
  "completedFiles": ["completed-1.jpg", "completed-2.jpg"],
  "thumbnailFile": "thumbnail.webp",
  "socialPosted": false,
  "socialPostedAt": null,
  "createdAt": "2026-12-06T11:30:00.000Z",
  "updatedAt": "2026-12-06T11:30:00.000Z"
}
```
- **Code sanitization**: `raw.trim().uppercase()`, replace `[\\/:*?"<>|]` and `..+` with `-`.
- **Validation on scan**: Directories without `design.json` are skipped silently (non-design folders). Directories with malformed `design.json` or missing `code` increment `skippedInvalidCount` shown in header status: `Connected: <folder> (<N> invalid folder(s))`.

### 4.4 Fast Startup Index Cache
- Scanning hundreds of SAF folders over `DocumentFile` can take 1–3 seconds on Android 8.0.
- Cache the last scanned `List<DesignRecord>` in `context.filesDir/designs_cache.json`.
- On launch: load `designs_cache.json` immediately for instant grid render, then run SAF rescan in the background and refresh state.

## 5. Feature Specifications

### 5.1 Browse Screen
- **Search**: Live filter matching `code` or `name` (case-insensitive substring).
- **Category Chips**: Horizontal scrollable row (`All` + distinct sorted categories from `designs`).
- **Sort & Count**: `<N> design(s)` + `Newest` / `Oldest` toggle. Sort key: `updatedAt.ifBlank { createdAt }`, deterministic tie-breaker `code.compareTo(other.code)`.
- **Grid**: Adaptive 2 columns on phones (`<600dp`), 3 on `600dp+`, 4 on `900dp+`.
- **Long-Press Multi-Select**:
  - Long-press card (~450ms + haptic feedback) enters selection mode and selects card.
  - Tap toggles selection when selection mode is active; circular badge (`✓` or empty ring) visible on all cards during selection mode.
  - Contextual `SelectionBar` appears above chips: `<N> selected`, `Clear`, `Instagram`, `WhatsApp`.
  - Tap when not in selection mode opens `DetailScreen` for that design.

### 5.2 Upload / Edit Screen
- **Create vs Edit**: When editing, `code` field is read-only; existing reference & completed photos load into preview strips. Unlike the PWA stub, allow removing existing completed photos (`removeCompNames`) cleanly.
- **Camera Capture**: Launch `ActivityResultContracts.TakePicture()` writing to a temporary file inside `cacheDir` via `FileProvider` so full-resolution camera images are saved untouched without compression.
- **Gallery Picker**: `ActivityResultContracts.GetContent()` (`image/*`) for reference photo and `ActivityResultContracts.GetMultipleContents()` (`image/*`) for completed photos.
- **Save Rules**:
  - `code` and `category1` required.
  - At least 1 photo required when creating a new design.
  - Copy bytes directly from input URI to SAF `DocumentFile` output stream (no re-encoding).
  - Generate `thumbnail.webp` (or `.jpg`, max dimension 320px, quality 80/82).

### 5.3 Design Detail & Full-Screen Photo Viewer
- **Horizontal Swipe**: Use Compose `HorizontalPager` backed by the currently filtered/sorted `designs` list so swiping left/right smoothly navigates between designs (matching the PWA's Pinterest-style swipe).
- **Header Actions**: Back, Instagram Share, WhatsApp/General Share, Export Single ZIP, Edit, Delete (with confirmation dialog). *(Note: YouTube button in PWA `app.js` was an unimplemented stub alert; omit or mark optional in Phase 7 rather than shipping a dead button.)*
- **Photo List**: Grouped into `Supplier / Reference Photo` and `Completed Embroidery Photos`, displaying filename and exact byte size (`B` / `KB` / `MB`).
- **Full-Screen Photo Viewer**:
  - Opens on tapping any photo card.
  - Supports pinch-to-zoom (`1f..3f`), drag/pan when zoomed, double-tap toggle, plus `-` / `Fit` / `+` / `×` toolbar buttons.
  - Coil respects EXIF orientation automatically and displays full image quality.

### 5.4 Native Sharing (WhatsApp & Instagram)
- **File Extraction**: Copy requested design photos into `cacheDir/share_temp/` and expose via `androidx.core.content.FileProvider` (`${applicationId}.fileprovider`).
  - Single design share: up to 10 photos (`completedFiles + referenceFile`).
  - Multi-design share: 1st photo per selected design (`completedFiles.firstOrNull() ?: referenceFile`).
- **WhatsApp / General Share**:
  - Assemble caption: `Embroidery Design(s):\n• CODE (Name)`.
  - Copy caption to `ClipboardManager` silently as backup.
  - Fire `Intent.ACTION_SEND` (1 photo) or `Intent.ACTION_SEND_MULTIPLE` (2+ photos) with `EXTRA_STREAM`, `EXTRA_TEXT`, `FLAG_GRANT_READ_URI_PERMISSION`.
  - Prefer `com.whatsapp` chooser / `Intent.createChooser` so user can pick WhatsApp or WhatsApp Business reliably.
- **Instagram Share**:
  - Normalize non-JPEG or EXIF-rotated photos to upright JPEG at quality `100` in `cacheDir/share_temp/`.
  - Copy caption to `ClipboardManager` and show Toast `"Caption copied — paste in Instagram"`.
  - Fire `Intent.ACTION_SEND` / `ACTION_SEND_MULTIPLE` (`image/jpeg`), setting package `com.instagram.android` if installed, else falling back to `Intent.createChooser`.

### 5.5 ZIP Backup & Restore
- **Export Single / Full Catalog ZIP**:
  - Use `java.util.zip.ZipOutputStream` with `ZipEntry.STORED` (method 0, CRC32 + size precomputed) so photos are archived **bit-for-bit uncompressed**, matching PWA `zip.js`.
  - Path format inside ZIP: `Embroidery/<CODE>/<filename>`.
  - Prompt save location via `ActivityResultContracts.CreateDocument("application/zip")` (default filename `embroidery-catalog-YYYY-MM-DD.zip` or `embroidery-<CODE>.zip`).
- **Import Backup ZIP**:
  - Open file via `ActivityResultContracts.OpenDocument()`.
  - Stream via `ZipInputStream` (supports both STORED and DEFLATED entries).
  - Group by `<CODE>` folder (`Embroidery/<CODE>/<file>` or `<CODE>/<file>`), validate `design.json` and `code`, guard against `..` path traversal.
  - Prompt user with Material AlertDialog if matching codes exist: **Overwrite** vs **Skip Existing**.
  - Write files into SAF root folder and trigger full rescan.

## 6. Design System Tokens (Exact PWA Parity)

| Token | Light | Dark |
|---|---|---|
| Background (`bg`) | `#FFF9FB` | `#17151A` |
| Surface (`surface`) | `#FFFFFF` | `#242129` |
| Surface Subtle | `#FDF2F6` | `#2E2933` |
| Primary Accent | `#E83E78` | `#F05A91` |
| Primary Hover/Pressed | `#D72F69` | `#E04880` |
| Text | `#262129` | `#F8F4F6` |
| Muted Text | `#817782` | `#B8AEB7` |
| Border | `#F0DFE6` | `#39323B` |
| Success Bg / Text | `#ECFDF5` / `#047857` | `#064E3B` / `#A7F3D0` |
| Warn Bg / Text | `#FFFBEB` / `#92400E` | `#451A03` / `#FDE68A` |
| Danger | `#DC2626` | `#EF4444` |
| Status Connected Dot | `#10B981` | `#10B981` |
| Status Pending Dot | `#F59E0B` | `#F59E0B` |

- Card corner radius: `14.dp`, input/preview radius: `10.dp`, chips/buttons: pill (`CircleShape`).
- Narrow screen target: `SM_G570F` is `360dp` wide — header action buttons, selection bar, and detail icon row must wrap or size cleanly with zero horizontal clipping.
