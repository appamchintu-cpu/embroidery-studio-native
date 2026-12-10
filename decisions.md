# Embroidery Studio Native — Architecture Decisions Log

## ADR-001: Kotlin + Jetpack Compose (Pure Native) vs WebView/Capacitor vs Flutter
- **Decision**: Kotlin + Jetpack Compose (Material 3).
- **Why**:
  - Meets user requirement: zero browser, zero WebView, 100% offline native APK.
  - Android SDK, OpenJDK 17, and Gradle 8.11.1 are already installed on host; Flutter is not installed.
  - Direct access to Android Storage Access Framework (`DocumentFile`), `FileProvider`, `ExifInterface`, and `ZipOutputStream` without JS-bridge limitations.

## ADR-002: Minimum SDK 24 (Android 7.0)
- **Decision**: Set `minSdk = 24`, `targetSdk = 35`, `compileSdk = 36`.
- **Why**: Connected test phone (`SM_G570F`, Samsung Galaxy J5 Prime) runs Android 8.0.0 (API 26). Setting `minSdk = 24` matches the existing TWA config and covers Android 7.0 through Android 15+.

## ADR-003: Storage Access Framework (`OPEN_DOCUMENT_TREE`) + Existing `design.json` Format
- **Decision**: Keep the exact folder hierarchy (`<CODE>/design.json`, `original-reference.<ext>`, `completed-<N>.<ext>`, `thumbnail.<ext>`) via Android SAF instead of migrating into a private SQLite/Room-only database.
- **Why**:
  - User already has design folders and backups created by the PWA.
  - Files remain user-owned, uncompressed, and browsable outside the app.
  - Persistent URI permission (`takePersistableUriPermission`) eliminates the browser limitation where users had to reconnect the folder on every reload.

## ADR-004: Local JSON Index Cache (`designs_cache.json`)
- **Decision**: Cache scanned `DesignRecord` metadata inside `context.filesDir/designs_cache.json` and refresh via SAF rescan in the background.
- **Why**: SAF directory listing on Android 8.0 can take 1–3 seconds for large catalogs; caching gives instant cold-start UI rendering.

## ADR-005: Uncompressed (`STORED`) ZIP Export
- **Decision**: Write ZIP entries using `ZipEntry.STORED` (method 0) with `Embroidery/<CODE>/<file>` paths.
- **Why**: Preserves original embroidery photos bit-for-bit and stays 100% compatible with backups exported by the PWA (`js/zip.js`).

## ADR-006: Drop PWA YouTube Stub
- **Decision**: Omit the PWA's unimplemented YouTube button unless explicitly requested later.
- **Why**: In `embroidery-studio/js/app.js`, `shareToYouTube` only displays a placeholder `alert()` and requires Google OAuth + video encoding; offline native release should have no dead stub buttons.
