#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

VERSION="$(grep -E '^\s*versionName\s*=' app/build.gradle.kts | head -n1 | sed -E 's/.*"([^"]+)".*/\1/')"
if [[ -z "$VERSION" ]]; then
  echo "Could not read versionName from app/build.gradle.kts" >&2
  exit 1
fi

echo "Building and testing Embroidery Studio v$VERSION..."
./gradlew testDebugUnitTest assembleRelease

OUT_APK="apk/embroidery-studio-native-v${VERSION}.apk"
mkdir -p apk
cp -f app/build/outputs/apk/release/app-release.apk "$OUT_APK"

echo "Built signed release APK: $OUT_APK ($(du -h "$OUT_APK" | cut -f1))"

if [[ "${1:-}" == "--publish" ]]; then
  TAG="v${VERSION}"
  if gh release view "$TAG" >/dev/null 2>&1; then
    gh release upload "$TAG" "$OUT_APK" --clobber
  else
    gh release create "$TAG" "$OUT_APK" --title "Embroidery Studio $TAG" --notes "Release $TAG"
  fi
  echo "Published $TAG to GitHub Releases."
else
  echo "To publish to GitHub Releases, run: ./scripts/release.sh --publish"
fi
