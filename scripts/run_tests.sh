#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
OUT="$ROOT_DIR/build/test-classes"

rm -rf "$OUT"
mkdir -p "$OUT"

echo "=== Compiling Pure-JVM CoreEngine & All Subsystems ==="
javac --release 17 -Xlint:all -d "$OUT" \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/core/math/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/core/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/transform/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/material/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/lighting/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/mesh/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/objects/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/scene/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/camera/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/viewport/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/modifier/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/sculpt/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/animation/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/timeline/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/io/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/storage/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/nodes/"*.java \
  "$ROOT_DIR/app/src/main/java/com/my3dstudio/render/OfflineRenderer.java" \
  "$ROOT_DIR/app/src/test/java/com/my3dstudio/CoreEngineTest.java"

echo "=== Running CoreEngineTest ==="
java -ea -cp "$OUT" com.my3dstudio.CoreEngineTest
