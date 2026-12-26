#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
SDK="${ANDROID_HOME:-/opt/android-sdk}"
PLATFORM_JAR="$SDK/platforms/android-35/android.jar"
BUILD_TOOLS="$SDK/build-tools/35.0.0"

AAPT2="$BUILD_TOOLS/aapt2"
D8="$BUILD_TOOLS/d8"
ZIPALIGN="$BUILD_TOOLS/zipalign"
APKSIGNER="$BUILD_TOOLS/apksigner"

OUT="$ROOT_DIR/build"
GEN="$OUT/gen"
CLASSES="$OUT/classes"
RES_ZIP="$OUT/res.zip"
UNSIGNED_APK="$OUT/my-3d-studio-unsigned.apk"
ALIGNED_APK="$OUT/my-3d-studio-aligned.apk"
FINAL_APK="$OUT/my-3d-studio-v1.2.0-debug.apk"
KEYSTORE="$OUT/debug.keystore"

echo "=== MY 3D STUDIO • v1.2.0 APK Build ==="
rm -rf "$GEN" "$CLASSES" "$RES_ZIP" "$UNSIGNED_APK" "$ALIGNED_APK" "$FINAL_APK"
mkdir -p "$GEN" "$CLASSES" "$OUT"

echo "[1/6] Compiling Android resources with aapt2..."
"$AAPT2" compile --dir "$ROOT_DIR/app/src/main/res" -o "$RES_ZIP"

echo "[2/6] Linking resources & generating R.java..."
"$AAPT2" link \
  -I "$PLATFORM_JAR" \
  --manifest "$ROOT_DIR/app/src/main/AndroidManifest.xml" \
  -R "$RES_ZIP" \
  --java "$GEN" \
  --auto-add-overlay \
  -o "$UNSIGNED_APK"

echo "[3/6] Compiling Java sources against android-35..."
find "$ROOT_DIR/app/src/main/java" "$GEN" -name '*.java' > "$OUT/sources.txt"
javac --release 17 -Xlint:deprecation -Xlint:unchecked \
  -cp "$PLATFORM_JAR" \
  -d "$CLASSES" \
  @"$OUT/sources.txt"

echo "[4/6] Converting bytecode to DEX with d8 (min-api 26)..."
mapfile -t CLASS_FILES < <(find "$CLASSES" -name '*.class')
"$D8" --lib "$PLATFORM_JAR" --min-api 26 --output "$OUT" "${CLASS_FILES[@]}"

echo "[5/6] Packaging & aligning APK..."
(cd "$OUT" && zip -q -u "$UNSIGNED_APK" classes.dex)
"$ZIPALIGN" -f -p 4 "$UNSIGNED_APK" "$ALIGNED_APK"

echo "[6/6] Signing & verifying debug APK..."
if [ ! -f "$KEYSTORE" ]; then
  keytool -genkeypair -v \
    -keystore "$KEYSTORE" \
    -storepass android -keypass android \
    -alias androiddebugkey \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -dname "CN=MY 3D STUDIO Debug,O=Independent,C=IN" >/dev/null 2>&1
fi
"$APKSIGNER" sign \
  --ks "$KEYSTORE" \
  --ks-pass pass:android \
  --key-pass pass:android \
  --ks-key-alias androiddebugkey \
  --out "$FINAL_APK" \
  "$ALIGNED_APK"

"$APKSIGNER" verify --print-certs "$FINAL_APK"
ls -lh "$FINAL_APK"
echo "=== BUILD SUCCEEDED: $FINAL_APK ==="
