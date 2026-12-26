# Technical Feasibility & Architecture Report

**Project:** MY 3D STUDIO — *CREATE WITHOUT LIMITS.*  
**Date:** December 26, 2026  
**Milestone:** 0 (Research & Architecture)

---

## 1. Blender Android Feasibility Investigation

Official repository checked: `https://projects.blender.org/blender/blender`

### 1.1 Verified Upstream Status (as of December 2026)

| Question | Verified Finding | Evidence |
|---|---|---|
| Does Blender officially release/support Android phones? | **No.** There is no official production Android release from the Blender Foundation. | Upstream Android work remains marked Work-in-Progress (WIP). |
| Is there an upstream Android branch/PR? | **Yes (WIP).** Upstream PR #164188 (*"WIP: Android: Initial Platform Support"*) was presented by Jonas Holzman at **Blender Conference 2026 (BCON26, Sept 23–25, 2026, Amsterdam)** (*"Porting Blender to Android"*). Experimental demo branch lives at `projects.blender.org/Brainzman/blender.git` (`android-demo`). | BCON26 presentation, Blender Notes (`notes.blender.org/s/NCSKv4Bvvy`), technical write-up by Gianluca Scattarella (Sept 30, 2026). |
| Target form factor upstream | **Tablets with stylus/pen input**, not small Android phones. | BCON26 demo highlights pen hover, modifier wheel, and tablet layout. |
| Windowing backend upstream | **GHOST over SDL3** (video + windowing subsystems enabled). | Upstream migration from SDL2 → SDL3 enabled direct Android windowing. |
| Graphics backend upstream | **Vulkan only — no OpenGL ES fallback.** Devices without compatible Vulkan drivers cannot start the app. | Confirmed in both upstream PR coverage and community builds. |
| Known upstream gaps | **OIDN (Intel Open Image Denoise)** is absent from Android dependency builds; **some Python modules fail to load**; dependency cross-compilation was primarily built/tested on macOS (Linux requires extra setup/testing). | BCON26 report & build documentation. |

### 1.2 Community / Unofficial Android Ports

Notable community ports include `Wanderson-Magalhaes/blender_for_android` (continuing Simfeo's port, built on Blender 5.3 alpha/release):

- **Windowing:** Custom `GHOST_{System,Window}Android.*` + `GHOST_AndroidMain.cc` (`NativeActivity` with inverted loop) + `GHOST_ContextVK`.
- **Target floor:** `arm64-v8a` only, **Android 12+ (API 31)**, compatible Vulkan driver (tested mainly on flagship Qualcomm Adreno devices like Galaxy S24 Ultra).
- **Driver caveats:** Experimental Mesa **Turnip** builds exist for Adreno, while vendor drivers vary widely across Adreno, Mali, and Xclipse GPUs (some shaders/shading-mode switches crash specific drivers).
- **Lifecycle caveat:** Surface loss/recreation (locking screen or switching apps) has historically caused crashes/data loss in unofficial ports.
- **Maintenance status:** `blender_for_android` explicitly states it is an unmaintained study project, not a production library.

### 1.3 Native Blender Cross-Compilation Requirements

Building Blender 5.3 for Android ARM64 from source requires:

- **Disk space:** ~60 GB (dependency prefix, host tools, build trees, APK staging).
- **Dependencies:** 56–73 cross-compiled C/C++ libraries (`zlib`, `zstd`, `tbb`, `openexr`, `opencolorio`, `opensubdiv`, `openimageio`, `openvdb`, `embree`, `alembic`, `materialx`, `usd`, `llvm`, `ffmpeg`, `python 3.13`, `numpy`, `shaderc`, `vulkan_headers`, `meshoptimizer`, `manifold`, `draco`, etc.).
- **Host compiler:** GCC 14+ or Clang 17+ (this VM has Clang 18.1.3 and GCC 13.3.0), host Python 3.13 (VM ships Python 3.12), `cmake >= 3.26` (VM has 3.28.3), `meson`, `patchelf`, `git-lfs`, **Android NDK 28.x** (not preinstalled).
- **APK footprint:** `lite` ≈ **115 MB** (105 native `.so` libs); `full` ≈ **166–299 MB** (129 native `.so` libs).
- **License:** **GPLv2/GPLv3+ copyleft.** Any binary incorporating Blender source code requires distributing the full corresponding source code under compatible GPL terms. Trademarks and official Blender branding cannot be used.

### 1.4 Verdict for MY 3D STUDIO

**Embedding Blender's full native C++ binary directly as the MY 3D STUDIO phone app is NOT recommended / NOT feasible in this environment** for four concrete reasons:

1. **Phone UX mismatch:** Blender's interface assumes three mouse buttons, hover events, and two-handed keyboard shortcuts (`G`, `R`, `S`, `Tab`). Running a desktop-density UI on 6" phones creates tiny, unusable controls.
2. **Hardware exclusion:** Requiring Android 12+ and desktop-parity Vulkan excludes older and budget/mid-range Android devices with incomplete Vulkan drivers or lower RAM.
3. **Build & environment constraints:** Cross-compiling 56–73 C/C++ libraries + Blender 5.3 on a 4-core VM with Python 3.12 and no NDK preinstalled would require multi-hour builds and ~60 GB disk for an unmaintained prototype APK with surface-loss issues.
4. **Licensing & branding independence:** An independent engine avoids GPL copyleft entanglement across MY 3D STUDIO's UI/UX layer while allowing optional isolated `.blend` conversion or future GPL plugin modules if ever desired.

---

## 2. Selected Alternative Architecture

MY 3D STUDIO adopts a **clean, modular, mobile-first independent 3D engine**:

- **Language & Runtime (M1–M5):** Native Android **Java (JDK 21 toolchain targeting Java 17 bytecode, Android API 26–36)** with **zero third-party runtime dependencies** and **zero paid APIs**.
- **Graphics Backend (M1+):** **OpenGL ES 3.0** (`GLSL ES 300`) via `GLSurfaceView`, chosen because:
  - Nearly 100% support across mid-range and flagship Android 8.0+ (API 26+) phones (Adreno, Mali, PowerVR, Xclipse).
  - ANGLE maps OpenGL ES onto Vulkan automatically on newer Android 15+ devices.
  - Predictable `EGL` context loss/recreation lifecycle handling (`onSurfaceCreated` automatically rebuilds GPU buffers and shaders).
- **Future Native C++17 / Vulkan Upgrade Path (M6+):**
  - Heavy compute paths (high-poly sculpting BVH, Catmull-Clark subdivision, boolean CSG, Cycles-class offline path tracing) can plug behind a defined `NativeEngineBridge` JNI boundary as `libmy3dstudio_core.so` (C++17 + NDK + Vulkan 1.1) without altering the scene model or mobile UI.
- **APK Build Pipeline:** Dual-compatible:
  - Zero-network reproducible SDK build script (`scripts/build_apk.sh`) using `aapt2` + `javac` + `d8` + `zipalign` + `apksigner` (works reliably even when Maven Central is rate-limited).
  - Standard Gradle descriptor (`build.gradle` / `app/build.gradle`) for opening in Android Studio when online.

```mermaid
flowchart TD
    UI["UIManager (Dark Mobile Studio HUD)"]
    Input["TouchInputManager (Orbit, Pinch, Pan, Tap)"]
    Core["CoreEngine (Lifecycle, Tick, Diagnostics)"]
    Scene["SceneManager (Collections & Hierarchy)"]
    Objects["ObjectManager (Primitives & MeshData)"]
    Transform["TransformSystem (TRS & Matrix Cache)"]
    Camera["CameraManager (Persp/Ortho & Raycast)"]
    Viewport["ViewportManager (Shading & Overlays)"]
    Render["RenderSystem (OpenGL ES 3.0 / GLSL ES 300)"]
    Future["Planned Modules (M4–M8): MeshEditor, Modifier, Material, Lighting, Sculpt, Animation, Timeline, IO, Storage"]
    Native["Optional Future NativeEngineBridge (C++17 NDK / Vulkan / .blend)"]

    UI --> Viewport
    UI --> Camera
    Input --> Camera
    Input --> Scene
    Core --> Scene
    Core --> Render
    Scene --> Objects
    Scene --> Transform
    Render --> Viewport
    Render --> Camera
    Render --> Scene
    Core --> Future
    Future -.-> Native
```

---

## 3. Blender Features Requiring Independent Implementation

Because we are not linking `libblender.so`, the following Blender capabilities must be implemented independently inside MY 3D STUDIO's modules:

| Blender Subsystem | Independent MY 3D STUDIO Module | Implementation Strategy |
|---|---|---|
| `BKE` / `DNA` Scene & Collections | `SceneManager`, `ObjectManager`, `TransformSystem` | Tree-based collections, unique IDs, dirty-flag world matrices |
| `BMesh` Half-Edge Mesh Editing | `MeshEditor` (M4) | Half-edge / winged-edge topology with Euler invariants, extrude, inset, bevel, loop cut, merge, bridge |
| Modifiers (`MOD_*`) | `ModifierSystem` (M6) | Non-destructive ordered stack: Subdivision (Catmull-Clark), Mirror, Array, Solidify |
| `DRW` / `EEVEE` Viewport Shading | `RenderSystem`, `MaterialSystem`, `LightingSystem` | GLES 3.0 PBR metallic-roughness shader, shadow maps (PCF), sky/IBL studio preview |
| `Cycles` Offline Path Tracer | `RenderSystem` (M8+) | Separate final-render pipeline (explicitly distinguished from real-time viewport preview): tile-based CPU/compute raytracer or Vulkan ray query |
| `SCULPT` Brush Engine | `SculptingSystem` (M6) | Spatial hash / BVH stroke queries, Draw, Smooth, Grab, Inflate, Flatten with pressure/falloff |
| `ANIM` / `RNA` Keyframes & Timeline | `AnimationSystem`, `TimelineSystem` (M7) | TRS F-curves, Linear / Constant / Bezier interpolation, camera tracks, playback clock |
| Geometry Nodes | Planned Phase 2 (after M8) | Directed acyclic graph (DAG) evaluator with Geometry Input, Transform, Mesh Gen, Instances, Output |
| `.blend` Native File Format | `ImportExportSystem` (M8) | Native versioned `.m3ds` format (JSON + binary mesh blobs); GLB/glTF 2.0 & OBJ as primary interchange; optional GPL-isolated `.blend` bridge tool later |

---

## 4. Build Dependencies (100% Free & Inspected)

| Tool | Version in This VM | Required? | Purpose |
|---|---|---|---|
| OpenJDK (`java`/`javac`) | `21.0.13` (compiling `--release 17` / Android DEX) | Yes | Java compilation & APK signing tools |
| Android SDK Platform | `android-35` (API 35; 34 & 36 also present) | Yes | `android.jar` framework APIs |
| Android SDK Build-Tools | `35.0.0` | Yes | `aapt2`, `d8`, `zipalign`, `apksigner` |
| Android Platform-Tools | `37.0.1` (`adb`) | Device testing | Install/logcat on physical Android devices |
| Gradle | `8.8` | Optional (Android Studio) | IDE project import when Maven repos are reachable |
| Android NDK | Not yet installed (`sdkmanager` ready) | Future (M6+) | C++17 native engine / Vulkan backend |
| CMake / Clang | `3.28.3` / `18.1.3` | Future (M6+) | Native C++ builds & unit tests |
| Paid APIs / SDKs | **None** | Never | 100% free development mandate |

**Environment Note:** During verification, `repo.maven.apache.org` returned HTTP `429` (rate-limited shared egress), while `dl.google.com` returned HTTP `200`. Using the official Android SDK CLI pipeline (`scripts/build_apk.sh`) avoids external Maven Central dependency downloads entirely and guarantees fast, deterministic builds.

---

## 5. Hardware Targets & Limitations

### Target Android Tiers

| Tier | Example Specs | Target Experience |
|---|---|---|
| **Minimum (API 26+)** | Android 8.0, 3–4 GB RAM, Snapdragon 6xx / Helio G8x, GLES 3.0 | Smooth solid/wireframe modelling (< 50k tris), basic PBR preview |
| **Recommended (Mid-range)** | Android 11+, 6–8 GB RAM, Adreno 6xx/7xx or Mali-G7x, GLES 3.2 / Vulkan 1.1 | Interactive editing (100k–250k tris), shadows, sculpting, animation playback |
| **Flagship** | Android 13+, 12+ GB RAM, Adreno 7xx/8xx / Immortalis | High-poly sculpting, multi-light shadows, high-res offline renders |

### Key Mobile Limitations & Mitigations

- **Thermal throttling:** Sustained 60 FPS shading heats phones rapidly → cap/throttle redraws using `RENDERMODE_WHEN_DIRTY` (or adaptive FPS when idle/animating) and offer render-scale / shadow-quality settings.
- **Unified memory / VRAM pressure:** Low-memory kills (`onTrimMemory`) → enforce explicit GPU buffer/texture disposal (`release()`), vertex buffer reuse, and autosave/recovery.
- **Surface loss (`EGLContext` reset):** App backgrounding destroys GL context → all shaders and VBOs/VAOs store CPU-side mesh/material descriptors and rebuild cleanly inside `onSurfaceCreated()`.
- **Touch precision:** Fingers occlude small vertices → use generous hit-radii, floating transform gizmos, context-sensitive bottom sheets, and large hit targets (`>= 48dp`).
