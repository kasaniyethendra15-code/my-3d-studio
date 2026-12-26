# MY 3D STUDIO

**CREATE WITHOUT LIMITS.**

MY 3D STUDIO is an independent, mobile-first professional 3D modelling, sculpting, animation, procedural nodes, and rendering application for Android phones (`v1.2.0`).

> **Disclaimer:** MY 3D STUDIO is an independent project inspired by desktop DCC workflows. It is **not** affiliated with, endorsed by, or officially supported by the Blender Foundation, and does not use Blender branding, logos, or trademarks.

## What's Included in v1.2.0

- **Real OpenGL ES 3.0 Viewport + Real-Time PCF Shadows + Multi-Light PBR:** `1024×1024` Key Sun FBO depth-texture shadow map (`GL_DEPTH_COMPONENT16`), 3×3 PCF soft filtering, shadow-catcher floor, dynamic evaluation of up to **2 user-added Point Lights** alongside Key Sun & Rim Fill, vertical sky gradient, distance-faded grid + RGB XYZ axes, `SOLID` / `S+WIRE` / `WIRE` shading, and EGL context-loss recovery.
- **Visual Touch Geometry Nodes Canvas (`NodeGraphCanvasView` + `NodeGraph`):** Interactive dotted canvas with cubic Bezier noodle links, 1-finger node drag/canvas pan, 2-finger pinch zoom, tap-to-toggle bypass, cycle detection, memoized dirty evaluation, and live `EVALUATE` to scene mesh.
- **UV Textures & Mapping (`TextureManager` + `UvProjector`):** 4 built-in 256×256 procedural textures (**Checkerboard, UV Grid, Marble, Carbon Weave**), **real Android image picker** (`ACTION_OPEN_DOCUMENT`, capped at `512×512`), and **Box / Planar Y / Spherical UV projection**.
- **Full glTF 2.0 (`.glb`) & Wavefront OBJ Roundtrip IO:** Spec-compliant binary `.glb` **importer & exporter** (with PBR metallic-roughness material factors) + `.obj` import/export via Android `ACTION_OPEN_DOCUMENT`.
- **Responsive Dark Charcoal Mobile Workspace:** 8 live tabs (`XFORM`, `EDIT`, `MOD`, `NODES`, `SCULPT`, `MAT`, `OBJ`, `SCENE`) + Tool Rail + Undo/Redo + collapsible Timeline.
- **9 Procedural Primitives:** Cube, UV Sphere, Icosphere, Cylinder, Cone, Torus, Plane, Circle, and stylized procedural Monkey head bust.
- **Animation & Camera Tracks:** Per-object TRS keyframes **and** dedicated **Camera Keyframe Track** (`+CAM`: yaw, pitch, distance, FOV) with `CONSTANT`/`LINEAR`/`BEZIER` interpolation, scrubber, and `12/24/30/60 FPS` playback loop.
- **Offline Raytraced Rendering & Storage:** `OfflineRenderer` CPU raytracer (`360×240` / `640×360` PNG export with shadows & dynamic Point Lights), versioned `.m3ds` Save/Load + automatic `onPause()` autosave, and `1.0× / 0.75× / 0.5×` render scale.

## Build & Test

```bash
./scripts/run_tests.sh
./scripts/build_apk.sh
```

Output APK: `build/my-3d-studio-v1.2.0-debug.apk`.
