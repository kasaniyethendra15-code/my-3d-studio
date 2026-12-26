# Build & Test Guide — MY 3D STUDIO

## Prerequisites (100% Free)

- OpenJDK 17 or 21 (`java`, `javac`, `keytool`)
- Android SDK (`ANDROID_HOME=/opt/android-sdk`) with:
  - `platforms/android-35`
  - `build-tools/35.0.0` (`aapt2`, `d8`, `zipalign`, `apksigner`)
  - `platform-tools` (`adb` for device testing)

No paid APIs, no Maven Central dependency downloads required for Milestone 1.

## Build Debug APK

```bash
cd /home/antigravity/my-3d-studio
./scripts/build_apk.sh
```

The script:
1. Compiles Android resources (`res/`, `AndroidManifest.xml`) with `aapt2`.
2. Compiles Java sources (`app/src/main/java`) against `android.jar` (`--release 17`, strict lint).
3. Converts `.class` bytecode into `classes.dex` via `d8` (`--min-api 26`).
4. Packages resources + `classes.dex` into an unsigned APK.
5. Runs `zipalign -f -p 4`.
6. Generates a local debug keystore (`build/debug.keystore`) if absent and signs with `apksigner` (APK Signature Scheme v2 + v3).
7. Verifies the signature with `apksigner verify --verbose`.

Output: `build/my-3d-studio-v1.2.0-debug.apk`.

## Run JVM Unit Tests

```bash
./scripts/run_tests.sh
```

Tests run directly against the compiled engine classes (zero Android device required) covering:
- `Vec3`, `Mat4`, `Quat`, `Ray` math accuracy & inverse/transpose properties
- `TransformSystem` local/world hierarchy & dirty-flag caching
- `SceneManager` collection hierarchy, rename, hide, delete, unique IDs
- `CameraManager` orbit/pan/zoom clamping, perspective & orthographic matrices, ray generation
- `ObjectManager` / `MeshTopologyValidator` Cube geometry (vertex count, index bounds, unit normals, Euler characteristic `V - E + F = 2` on unique positions, positive outward winding)

## Install & Test on an Android Device

```bash
adb install -r build/my-3d-studio-v1.2.0-debug.apk
adb shell am start -n com.my3dstudio/.MainActivity
adb logcat -s My3DStudio:*
```

## Milestone 1 Verification Checklist

- [ ] App launches cleanly to dark charcoal **MY 3D STUDIO** workspace on Android 8.0+ (API 26+)
- [ ] Real OpenGL ES 3.0 hardware viewport displays lit 3D Cube, distance-faded ground grid, and RGB XYZ axes
- [ ] 1-finger drag orbits camera smoothly around target
- [ ] 2-finger pinch zooms smoothly; 2-finger drag pans camera
- [ ] Double-tap resets camera to isometric 3/4 view
- [ ] `PERSP` / `ORTHO` button switches real camera projection matrix
- [ ] `SOLID` / `WIRE` button toggles real mesh rendering mode
- [ ] `GRID` button toggles real grid & axes overlay
- [ ] `RESET` button resets camera to default framing
- [ ] Backgrounding and resuming the app rebuilds GL resources cleanly with zero crash
- [ ] Landscape & portrait rotation preserves scene state & camera
