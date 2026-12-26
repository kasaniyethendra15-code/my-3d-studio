# MY 3D STUDIO — Milestone Plan

Strict development rule: build real, tested functionality milestone by milestone. Never claim unfinished features are complete, and never add fake UI buttons.

| Milestone | Title | Core Deliverables | Status |
|---|---|---|---|
| **0** | Research & Architecture | Blender Android feasibility report (upstream PR #164188, BCON26, community ports, GPL & hardware constraints), 18-module architecture, build dependencies, milestone plan. | **Done** |
| **1** | Foundation Engine & Viewport | New standalone project, **MY 3D STUDIO** dark HUD, real **OpenGL ES 3.0** viewport, `CoreEngine`, `SceneManager`, `CameraManager`, `TransformSystem`, `ObjectManager` (Cube + topology validator), `ViewportManager`, `TouchInputManager`, `RenderSystem`, unit tests, verified APK. | **Done** |
| **2** | Branding & Mobile Workspace | Complete dark charcoal design system, portrait & landscape responsive layouts, Outliner Scene Hierarchy panel, slide-up/side Properties panel, `SOLID`/`S+WIRE`/`WIRE` shading, tap raycast selection. | **Done** |
| **3** | Viewport & Object Manipulation | All 9 procedural primitives (Cube, UV Sphere, Icosphere, Cylinder, Cone, Torus, Plane, Circle, Monkey head), interactive 3D Move/Rotate/Scale gizmos (`GizmoRenderer` + `GizmoController`), Undo/Redo command stack (`HistoryManager`), `+ADD` menu. | **Done** |
| **4** | Professional Mesh Editing | Real `MeshEditorEngine`: Extrude, Inset, Bevel, Loop Cut Y, Knife Split, Merge Weld, Bridge Edges, all undoable with valid normals & unique wireframe edges. | **Done** |
| **5** | Materials, Textures & Lighting | PBR Base Color swatches, Metallic, Roughness, Alpha blending, Emission, multi-light `LightingSystem` (`SUN`, `POINT`, `SPOT`, `AREA` add/remove), Key Sun & Ambient Fill live controls. *(Device image-picker texture loading remains planned for v1.1.)* | **Core Done** |
| **6** | Modifiers & Sculpting | `ModifierEngine` (Subdivision, Mirror X/Z, Array, Solidify), `SculptingEngine` (`Draw`, `Smooth`, `Grab`, `Inflate`, `Flatten`, radius & strength sliders, interactive mesh drag deformation + Undo). | **Done** |
| **7** | Animation & Timeline | `AnimationEngine` (TRS keyframes, Constant/Linear/Bezier interpolation), `TimelineEngine` (frame range, FPS 12/24/30/60, playback clock), collapsible `TimelinePanel` with live scrubber & playback loop. | **Done** |
| **8** | Rendering & Project Management | Separate `OfflineRenderer` CPU raytracer with shadows & PNG export preview, versioned `.m3ds` `ProjectStorageEngine` (Save/Load/Autosave/New Scene), `ObjIO` (import/export), spec-compliant binary `GlbExporter` (glTF 2.0 `.glb`). | **Done** |
| **9** | Performance & Release Package | `RENDERMODE_WHEN_DIRTY`, stale GPU buffer pruning, `onTrimMemory()` recovery, GLSL ES 300 `pow()` Adreno/Mali guards, autosave on `onPause()`, comprehensive JVM tests, signed & verified `my-3d-studio-v1.0.0-debug.apk`. *(Physical Android device testing pending attached device.)* | **Packaged** |

## Completed in v1.1.0

- **Geometry Nodes DAG Engine ([`NodeGraph.java`](../app/src/main/java/com/my3dstudio/nodes/NodeGraph.java)):** Cycle detection, memoized dirty evaluation, `PRIMITIVE → SUBDIVIDE → NOISE DISPLACE → TRANSFORM → ARRAY INSTANCE → GROUP OUTPUT`, wired to the **`NODES`** Properties tab.
- **UV Textures & Mapping ([`TextureManager.java`](../app/src/main/java/com/my3dstudio/material/TextureManager.java), [`UvProjector.java`](../app/src/main/java/com/my3dstudio/mesh/UvProjector.java)):** Procedural Checkerboard, UV Grid, Marble, Carbon Weave + Android SAF image picker (`ACTION_OPEN_DOCUMENT`, capped at `512×512`) + Box / Planar Y / Spherical UV projection.
- **Real-Time Shadow Mapping ([`ShadowMapRenderer.java`](../app/src/main/java/com/my3dstudio/render/ShadowMapRenderer.java)):** `1024×1024` Key Sun FBO depth-texture pass (`GL_DEPTH_COMPONENT16`), 3×3 PCF soft shadow filtering, and studio shadow-catcher floor plane.
- **Import OBJ Picker & Performance Render Scale:** Android `ACTION_OPEN_DOCUMENT` `.obj` importer + `1.0× / 0.75× / 0.5×` viewport render scaling + `640×360` offline raytraced PNG render option.

## Completed in v1.2.0

- **Visual Touch Geometry Nodes Canvas ([`NodeGraphCanvasView.java`](../app/src/main/java/com/my3dstudio/ui/NodeGraphCanvasView.java)):** Dotted dark canvas, smooth cubic Bezier noodle links, 1-finger node drag/pan, 2-finger pinch zoom, tap-to-toggle bypass, and live `EVALUATE` to scene mesh.
- **Full Binary glTF 2.0 Importer ([`GlbImporter.java`](../app/src/main/java/com/my3dstudio/io/GlbImporter.java)):** Zero-dependency JSON/BIN parser reading `POSITION`, `NORMAL`, `TEXCOORD_0`, `indices` (`u8`/`u16`/`u32`), and PBR metallic-roughness material factors via Android `ACTION_OPEN_DOCUMENT`.
- **Dynamic Multi-Light PBR ([`RenderSystem.java`](../app/src/main/java/com/my3dstudio/render/RenderSystem.java), [`OfflineRenderer.java`](../app/src/main/java/com/my3dstudio/render/OfflineRenderer.java)):** Evaluates up to 2 user-added `POINT` lights with distance attenuation alongside Key Sun & Rim Fill in both real-time GLES 3.0 and offline raytraced renders.
- **Camera Animation Track ([`AnimationEngine.java`](../app/src/main/java/com/my3dstudio/animation/AnimationEngine.java), [`TimelinePanel.java`](../app/src/main/java/com/my3dstudio/ui/TimelinePanel.java)):** `+CAM` keyframes interpolating yaw, pitch, distance, and FOV during scrubbing & playback.

## Remaining Hardware / Future Items

- **Physical Android Device GPU & Touch Verification** (no device/emulator attached in this VM)
- **Optional C++17 NDK / Vulkan 1.1 Acceleration Backend** behind `NativeEngineBridge`


