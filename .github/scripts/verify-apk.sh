#!/usr/bin/env bash
set -euo pipefail

EXPECTED_PKG="com.ariful.euthopiar"
EXPECTED_VC="${1:?Expected versionCode argument missing}"
RELEASE_DIR="native-android/app/build/outputs/apk/release"
OUT_DIR="dist-apk"

mkdir -p "$OUT_DIR"

APK_SOURCE="$(find "$RELEASE_DIR" -maxdepth 2 -type f -name '*.apk' ! -name '*-unsigned.apk' | head -n 1 || true)"
if [[ -z "$APK_SOURCE" || ! -f "$APK_SOURCE" ]]; then
  echo "::error::Signed release APK not found in $RELEASE_DIR. Verify signing credentials and Gradle build output."
  ls -la "$RELEASE_DIR" || true
  exit 1
fi

cp -f "$APK_SOURCE" "$OUT_DIR/AVOPLAY.apk"
APK_FILE="$OUT_DIR/AVOPLAY.apk"

BUILD_TOOLS_DIR="$(find "$ANDROID_HOME/build-tools" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -n 1)"
if [[ -z "$BUILD_TOOLS_DIR" ]]; then
  echo "::error::Android SDK build-tools not found under $ANDROID_HOME/build-tools"
  exit 1
fi

AAPT2="$BUILD_TOOLS_DIR/aapt2"
APKSIGNER="$BUILD_TOOLS_DIR/apksigner"

echo "Inspecting APK badging with $AAPT2..."
BADGING="$("$AAPT2" dump badging "$APK_FILE")"
echo "$BADGING" | head -n 5

ACTUAL_PKG="$(echo "$BADGING" | sed -n "s/.*package: name='\([^']*\)'.*/\1/p" | head -n 1)"
ACTUAL_VC="$(echo "$BADGING" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p" | head -n 1)"
ACTUAL_VN="$(echo "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p" | head -n 1)"

if [[ "$ACTUAL_PKG" != "$EXPECTED_PKG" ]]; then
  echo "::error::APK package name mismatch! Expected '$EXPECTED_PKG', got '$ACTUAL_PKG'"
  exit 1
fi

if [[ "$ACTUAL_VC" != "$EXPECTED_VC" ]]; then
  echo "::error::APK versionCode mismatch! Expected '$EXPECTED_VC', got '$ACTUAL_VC'"
  exit 1
fi

echo "Verifying APK signature with $APKSIGNER..."
"$APKSIGNER" verify --verbose --print-certs "$APK_FILE"

SHA256_SUM="$(sha256sum "$APK_FILE" | awk '{print $1}')"
FILE_SIZE="$(stat -c%s "$APK_FILE" 2>/dev/null || wc -c < "$APK_FILE" | tr -d ' ')"

(cd "$OUT_DIR" && sha256sum "AVOPLAY.apk" > "AVOPLAY.apk.sha256")

echo "Verified APK:"
echo "  Package     : $ACTUAL_PKG"
echo "  Version     : $ACTUAL_VN ($ACTUAL_VC)"
echo "  Size (bytes): $FILE_SIZE"
echo "  SHA-256     : $SHA256_SUM"

if [[ -n "${GITHUB_OUTPUT:-}" ]]; then
  echo "apk_sha256=$SHA256_SUM" >> "$GITHUB_OUTPUT"
  echo "apk_size_bytes=$FILE_SIZE" >> "$GITHUB_OUTPUT"
  echo "apk_path=$APK_FILE" >> "$GITHUB_OUTPUT"
  echo "sha256_path=$OUT_DIR/AVOPLAY.apk.sha256" >> "$GITHUB_OUTPUT"
fi
