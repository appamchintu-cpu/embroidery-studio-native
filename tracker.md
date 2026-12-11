# Embroidery Studio Native — Implementation Tracker

Legend: `[ ]` Todo | `[~]` In Progress | `[x]` Done | `[!]` Blocked

---

## Phase 0 — Planning & Project Setup
- [x] Inspect legacy PWA (`/home/chintu/projects/embroidery-studio/`) and TWA (`/home/chintu/projects/embroidery-studio-apk/`)
- [x] Verify connected physical phone via ADB (`SM_G570F`, serial `4210ff1bd8766465`, Android 8.0 / API 26)
- [x] Create separate project folder `/home/chintu/projects/embroidery-studio-native/`
- [x] Draft `agent.md`, `architecture.md`, `tracker.md`, and `decisions.md`

## Phase 1 — Android Project Skeleton & Theme
- [x] Scaffold Gradle Kotlin DSL project (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, Gradle wrapper `8.11.1`)
- [x] Configure `AndroidManifest.xml` (`minSdk = 24`, `targetSdk = 35`, `compileSdk = 36`, `FileProvider`, app icons from `embroidery-studio/icons/`)
- [x] Implement `Color.kt` and `Theme.kt` with exact light/dark tokens + persisted theme preference
- [x] Implement `MainActivity.kt` shell with `AppHeader` and `StudioBottomNavBar`
- [x] **Gate 1**: `./gradlew assembleDebug` succeeds and app installs/launches cleanly on `SM_G570F`

## Phase 2 — SAF Folder Storage & Data Layer
- [x] Implement `DesignRecord.kt` (`kotlinx.serialization`) matching PWA `design.json` 1:1
- [x] Implement `SafDesignStorage.kt`: `ACTION_OPEN_DOCUMENT_TREE`, `takePersistableUriPermission`, `scanRootFolder`, `readDesignFile`, `saveDesign`, `deleteDesignFolder`
- [x] Implement `LocalIndexCache.kt` (`SharedPreferences` JSON cache) for instant startup
- [x] Implement `ImageProcessor.kt`: untouched byte copy, `thumbnail.webp`/`jpg` generation (max 320px), EXIF orientation normalization
- [x] Write JVM unit tests (`DesignUtilsTest.kt`) for `sanitizeCode`, `design.json` round-trip serialization, and `filterAndSort`
- [~] **Gate 2**: Folder connected on `SM_G570F` (`Connected: emb`); restart persistence to be verified after user adds designs

## Phase 3 — Browse Screen & Multi-Select
- [x] Implement `SetupScreen.kt` (Connect Folder card + status dot)
- [x] Implement `BrowseScreen.kt`: live search (code + name), category chips, count + `Newest`/`Oldest` chips, responsive grid (`LazyVerticalGrid`)
- [x] Implement `DesignCard` with Coil thumbnail loading, long-press selection mode, haptic feedback, and circular checkmark badge
- [x] Implement selection bar (`N selected`, `Clear`, `Instagram`, `WhatsApp`) and reset selection on navigation/delete
- [x] **Gate 3**: Verified on `SM_G570F` in both Light and Dark themes (zero overflow, zero crashes)

## Phase 4 — Upload / Edit Design Form & Camera/Gallery
- [x] Implement `UploadEditScreen.kt`: `Design Code` (locked on edit), `Name`, `Category 1` & `2` with suggestion chips, `Notes`
- [x] Wire Camera (`ActivityResultContracts.TakePicture` + `FileProvider`) and Gallery (`GetContent` / `GetMultipleContents`) for reference and completed photos
- [x] Support preview strips with remove (`×`) for both pending photos and existing completed photos on edit
- [x] Save original photos bit-for-bit without compression
- [~] **Gate 4**: Form verified rendered on `SM_G570F`; full camera + gallery round-trip ready for user test

## Phase 5 — Design Detail Screen & Full-Screen Photo Viewer
- [x] Implement `DetailScreen.kt` with `HorizontalPager` for swipe between filtered/sorted designs
- [x] Display metadata card, dates, and photo groups with exact file size (`B` / `KB` / `MB`)
- [x] Implement `PhotoViewerDialog`: full-screen dark modal, pinch-to-zoom (`1x`–`4x`), drag/pan, double-tap, `-` / `Fit` / `+` / `×` controls
- [x] Implement Delete confirmation dialog + folder/index cleanup
- [x] **Gate 5**: Swipe through designs and swipe Reference -> Completed photos in full-screen `PhotoViewerDialog` verified on `SM_G570F` (`1/3 Reference` -> `2/3 Completed`)

## Phase 6 — Native Sharing (WhatsApp & Instagram)
- [x] Implement `NativeShareManager.kt` using `FileProvider` (`content://` URIs) + `ClipboardManager`
- [x] Implement WhatsApp / General Share (`ACTION_SEND` / `ACTION_SEND_MULTIPLE`, up to 10 photos single / 1 per design multi-select)
- [x] Implement Instagram Share (JPEG quality 100 EXIF-upright normalization + toast `"Caption copied — paste in Instagram"` + Share Intent)
- [x] **Gate 6**: Share Sheet & Instagram Share (`ChooserActivity` + custom `InstagramIcon`, zero background-thread Toast crash) verified on `SM_G570F`

## Phase 7 — Settings & ZIP Backup / Restore
- [x] Implement `SettingsScreen.kt` (`Change Folder`, `Rescan`, `Export Full Catalog ZIP`, `Select Backup ZIP File`)
- [x] Implement `ZipBackupManager.kt`: uncompressed `ZipEntry.STORED` export (`Embroidery/<CODE>/<file>`) and STORE/DEFLATE import with path-traversal guard + overwrite prompt
- [x] Wire `Export Single Design ZIP` button on `DetailScreen`
- [ ] **Gate 7**: Export catalog ZIP, delete a design, re-import ZIP on `SM_G570F`, verify 100% byte-for-byte photo restoration

## Phase 8 — Release Signing & Final QA
- [x] Build signed release APK (`./gradlew assembleRelease` with `release.jks` -> signed APK at `apk/embroidery-studio-native-v2.2.1.apk`)
- [x] Implement single-button in-app self-update via GitHub Releases + Android standard APK installer + `ACTION_MY_PACKAGE_REPLACED` auto-relaunch (`AppUpdater.kt`, `UpdateReceivers.kt`, `SettingsScreen.kt`)
- [x] Replace custom `PackageInstaller` session after Samsung/Play Protect rejected it with `INSTALL_FAILED_VERIFICATION_FAILURE (-22)`
- [x] Add blank `Social Section` navigation destination for update-flow testing
- [ ] Full end-to-end manual QA pass on `SM_G570F` (airplane mode enabled)
- [ ] Deliver final signed release APK and update `tracker.md`

---

## Session Handoff Log

- **2026-12-10**: Initialized `/home/chintu/projects/embroidery-studio-native/` planning docs (`agent.md`, `architecture.md`, `tracker.md`, `decisions.md`). Verified physical phone `SM_G570F` (Android 8.0, SDK 26) via ADB and audited existing PWA + TWA projects.
- **2026-12-10 (Build 2)**: Fixed bottom navigation bar rising above the soft keyboard when typing (`rememberKeyboardOpen()` using `ViewTreeObserver.OnGlobalLayoutListener` in `MainActivity.kt` hides `StudioBottomNavBar` while the IME is open, preserving `adjustResize` scrolling). Rebuilt `testDebugUnitTest`, `assembleDebug`, and `assembleRelease` cleanly; reinstalled `app-debug.apk` on `SM_G570F` and verified with screenshot (`phone_upload_kbd.png`) that the bottom bar no longer floats above the keyboard.
- **2026-12-10 (Build 3 & 4)**:
  1. **PhotoViewerDialog gallery swiping** (`CommonComponents.kt`, `DetailScreen.kt`): Added `HorizontalPager` inside `PhotoViewerDialog` backed by `[Reference, Completed 1, ...]` (`ViewerPhoto` list) so clicking the reference photo opens `1/N` and swiping reveals all completed photos with `1x`–`4x` zoom/pan/double-tap.
  2. **Share & Instagram icon + crash fix** (`NativeShareManager.kt`, `StudioViewModel.kt`, `CommonComponents.kt`, `DetailScreen.kt`, `ImageProcessor.kt`): Replaced `Icons.Default.PhotoCamera` on `DetailScreen` with a custom `InstagramIcon` glyph; moved `Toast.makeText` and `ClipboardManager.setPrimaryClip` off `Dispatchers.IO` onto Main (`Looper.prepare()` crash fixed); treated `ORIENTATION_UNDEFINED` JPEGs as direct stream-copy in `normalizeToJpegFile` (avoids full-res bitmap decode/OOM on share); used `"image/*"` for Instagram fallback chooser.
  3. **Startup / open-close friction fixes** (`MainActivity.kt`, `StudioViewModel.kt`, `SafDesignStorage.kt`, `AndroidManifest.xml`, `UploadEditScreen.kt`): Removed blocking `DocumentFile.exists()` / JSON file reads from `StudioViewModel.init` (moved to `Dispatchers.IO` via `hasPersistedPermissionEntry`), added `stateAlwaysHidden` to `windowSoftInputMode` so the Search field does not pop the keyboard on app launch, added `BackHandler` to navigate back to Browse/clear selection before exiting, added `rememberSaveable` on `UploadEditScreen` drafts, and added `detailPhotoCache` in `StudioViewModel` so detail swiping avoids re-querying SAF. Rebuilt `testDebugUnitTest`, `assembleDebug`, `assembleRelease` (0 warnings) and verified on `SM_G570F`.
