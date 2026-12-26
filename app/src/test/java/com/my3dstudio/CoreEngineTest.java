package com.my3dstudio;

import com.my3dstudio.animation.AnimationEngine;
import com.my3dstudio.animation.AnimationSystem;
import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.HistoryManager;
import com.my3dstudio.core.math.AABB;
import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Quat;
import com.my3dstudio.core.math.Ray;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.io.GlbExporter;
import com.my3dstudio.io.GlbImporter;
import com.my3dstudio.io.ObjIO;
import com.my3dstudio.material.TextureManager;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.mesh.MeshEditorEngine;
import com.my3dstudio.mesh.MeshTopologyValidator;
import com.my3dstudio.mesh.UvProjector;
import com.my3dstudio.modifier.ModifierEngine;
import com.my3dstudio.nodes.NodeGraph;
import com.my3dstudio.objects.ObjectManager;
import com.my3dstudio.render.OfflineRenderer;
import com.my3dstudio.scene.SceneManager;
import com.my3dstudio.sculpt.SculptingEngine;
import com.my3dstudio.sculpt.SculptingSystem;
import com.my3dstudio.storage.ProjectStorageEngine;
import com.my3dstudio.timeline.TimelineEngine;
import com.my3dstudio.transform.GizmoController;
import com.my3dstudio.transform.TransformSystem;
import com.my3dstudio.viewport.ViewportManager;

/**
 * Pure JVM unit tests covering ALL MY 3D STUDIO v1.1.0 subsystems.
 */
public final class CoreEngineTest {
    private static int passed = 0;

    public static void main(String[] args) {
        testVec3AndQuat();
        testMat4InverseAndProjection();
        testRayAabbIntersection();
        testAllPrimitives();
        testTransformSystem();
        testSceneManager();
        testCameraManager();
        testCoreEngineInit();
        testMilestone2Features();
        testGizmoAndHistory();
        testMeshEditorEngine();
        testModifierEngine();
        testSculptingEngine();
        testAnimationAndTimeline();
        testObjAndGlbIO();
        testProjectStorageRoundtrip();
        testOfflineRenderer();
        testV11Features();
        System.out.println("ALL TESTS PASSED: " + passed + " checks");
    }

    private static void check(boolean condition, String msg) {
        if (!condition) throw new AssertionError("FAILED: " + msg);
        passed++;
    }

    private static void checkNear(float a, float b, float eps, String msg) {
        check(Math.abs(a - b) <= eps, msg + " (expected " + b + ", got " + a + ")");
    }

    private static void testVec3AndQuat() {
        Vec3 z = new Vec3(1, 0, 0).cross(new Vec3(0, 1, 0));
        checkNear(z.z, 1f, 1e-5f, "x cross y = z");
        Vec3 r = Quat.fromAxisAngle(new Vec3(0, 1, 0), 90f).rotate(new Vec3(1, 0, 0));
        checkNear(r.x, 0f, 1e-4f, "90deg Y rot X.x");
        checkNear(r.z, -1f, 1e-4f, "90deg Y rot X.z");
    }

    private static void testMat4InverseAndProjection() {
        Mat4 trs = Mat4.composeTRS(new Vec3(3f, -2f, 5f), Quat.fromEulerDegrees(25f, -40f, 10f), new Vec3(2f, 0.5f, 1.5f));
        Mat4 inv = trs.inverted();
        check(inv != null, "TRS matrix invertible");
        Mat4 prod = trs.multiply(inv);
        for (int r = 0; r < 4; r++) {
            for (int c = 0; c < 4; c++) {
                checkNear(prod.m[c * 4 + r], (r == c) ? 1f : 0f, 1e-4f, "M * M^-1 [" + r + "," + c + "]");
            }
        }
        check(Mat4.perspective(45f, 16f / 9f, 0.1f, 100f).inverted() != null, "Perspective invertible");
        check(Mat4.ortho(-5f, 5f, -5f, 5f, -50f, 50f).inverted() != null, "Ortho invertible");
    }

    private static void testRayAabbIntersection() {
        AABB box = new AABB(new Vec3(-1, -1, -1), new Vec3(1, 1, 1));
        checkNear(box.intersect(new Ray(new Vec3(0, 0, 5), new Vec3(0, 0, -1))), 4f, 1e-4f, "Ray hits front");
        check(box.intersect(new Ray(new Vec3(5, 5, 5), new Vec3(0, 0, -1))) < 0f, "Ray misses");
    }

    private static void testAllPrimitives() {
        for (ObjectManager.PrimitiveType type : ObjectManager.PrimitiveType.values()) {
            MeshData m = ObjectManager.createPrimitive(type);
            check(m.getVertexCount() > 0 && m.getTriangleCount() > 0, type + " has geometry");
            MeshTopologyValidator.ValidationResult res = MeshTopologyValidator.validate(m);
            check(res.valid, type + " valid mesh: " + res.message);
        }
        MeshData cube = ObjectManager.createCube(2f);
        MeshTopologyValidator.ValidationResult cr = MeshTopologyValidator.validate(cube);
        check(cr.closedManifold, "Cube closed manifold");
        check(cr.uniqueVertices - cr.uniqueEdges + cr.triangles == 2, "Cube Euler=2");
    }

    private static void testTransformSystem() {
        TransformSystem p = new TransformSystem(); p.setPosition(10f, 0f, 0f);
        TransformSystem c = new TransformSystem(); c.setPosition(0f, 2f, 0f);
        Vec3 o = c.computeWorldMatrix(p.computeWorldMatrix(null)).transformPoint(new Vec3(0, 0, 0));
        checkNear(o.x, 10f, 1e-5f, "Child inherits X");
        checkNear(o.y, 2f, 1e-5f, "Child keeps Y");
        check(!c.isDirty(), "Dirty cleared");
    }

    private static void testSceneManager() {
        SceneManager scene = new SceneManager();
        SceneManager.SceneObject cube = scene.createDefaultSceneCube();
        check(scene.getSelectedObject() == cube, "Default cube selected");
        check(scene.renameObject(cube.id, "HeroBox"), "Rename succeeds");
        check(!scene.renameObject(cube.id, "   "), "Blank rename rejected");
        scene.setObjectVisible(cube.id, false);
        check(scene.getTotalVisibleTriangles() == 0, "Hidden cube 0 tris");
        check(scene.deleteObject(cube.id), "Delete succeeds");
        check(scene.getSelectedObject() == null, "Selection cleared");
    }

    private static void testCameraManager() {
        CameraManager cam = new CameraManager();
        cam.setViewportSize(1080, 2400);
        cam.orbit(0f, 500f);
        checkNear(cam.getPitchDeg(), 88f, 1e-4f, "Pitch clamped");
        cam.zoom(0.001f); checkNear(cam.getDistance(), 1.0f, 1e-4f, "Min zoom");
        cam.zoom(1000f); checkNear(cam.getDistance(), 120.0f, 1e-4f, "Max zoom");
        cam.reset();
        cam.toggleProjectionMode();
        check(cam.getProjectionMode() == CameraManager.ProjectionMode.ORTHOGRAPHIC, "Ortho toggle");
        Ray r = cam.screenToWorldRay(540f, 1200f, 1080f, 2400f);
        check(r.direction.dot(cam.getTarget().sub(cam.getEyePosition()).normalized()) > 0.99f, "Center ray aligned");
    }

    private static void testCoreEngineInit() {
        CoreEngine e = new CoreEngine();
        e.initializeDefaultScene(); e.initializeDefaultScene();
        check(e.getSceneManager().getAllObjects().size() == 1, "Idempotent default scene");
        e.onTrimMemory();
        check(e.consumeLowMemoryWarning(), "Low mem consumed");
        check(!e.consumeLowMemoryWarning(), "Low mem cleared");
    }

    private static void testMilestone2Features() {
        CoreEngine e = new CoreEngine(); e.initializeDefaultScene();
        SceneManager s = e.getSceneManager();
        SceneManager.SceneObject c1 = s.getSelectedObject();
        var m2 = e.getMaterialSystem().duplicateMaterial(c1.materialId, "Copy");
        m2.metallic = 0.9f;
        checkNear(e.getMaterialSystem().getDefaultMaterial().metallic, 0.08f, 1e-4f, "Source mat isolated");
        SceneManager.SceneObject c2 = s.duplicateObject(c1.id, m2.id);
        check(s.pickObject(new Ray(new Vec3(-0.6f, 1f, 10f), new Vec3(0, 0, -1))) == c1, "Pick c1");
        check(s.pickObject(new Ray(new Vec3(1.9f, 1f, 10f), new Vec3(0, 0, -1))) == c2, "Pick c2");
        s.setCollectionVisible(s.getDefaultCollection().id, false);
        check(s.getTotalVisibleTriangles() == 0, "Collection hidden");
        s.setCollectionVisible(s.getDefaultCollection().id, true);
        e.getCameraManager().setFovYDeg(200f);
        checkNear(e.getCameraManager().getFovYDeg(), 110f, 1e-4f, "FOV clamped");
        e.getLightingSystem().setAmbientScale(1.8f);
        checkNear(e.getLightingSystem().getAmbientScale(), 1.8f, 1e-4f, "Ambient scale");
        ViewportManager vp = e.getViewportManager();
        check(vp.toggleShadingMode() == ViewportManager.ShadingMode.SOLID_WIRE, "SOLID_WIRE");
        check(vp.toggleShadingMode() == ViewportManager.ShadingMode.WIREFRAME, "WIREFRAME");
        check(vp.toggleShadingMode() == ViewportManager.ShadingMode.SOLID, "SOLID");
    }

    private static void testGizmoAndHistory() {
        GizmoController gizmo = new GizmoController();
        gizmo.setActiveTool(GizmoController.Tool.MOVE);
        Ray pickX = new Ray(new Vec3(1.0f, 0f, 5f), new Vec3(0f, 0f, -1f));
        check(gizmo.pickAxis(pickX, new Vec3(0, 0, 0), 2.0f) == GizmoController.Axis.X, "Gizmo picks X shaft");
        Ray pickY = new Ray(new Vec3(0f, 1.0f, 5f), new Vec3(0f, 0f, -1f));
        check(gizmo.pickAxis(pickY, new Vec3(0, 0, 0), 2.0f) == GizmoController.Axis.Y, "Gizmo picks Y shaft");

        gizmo.setActiveTool(GizmoController.Tool.ROTATE);
        Ray pickRingY = new Ray(new Vec3(1.7f, 0f, 5f), new Vec3(0f, 0f, -1f));
        check(gizmo.pickAxis(pickRingY, new Vec3(0, 0, 0), 2.0f) != GizmoController.Axis.NONE, "Rotate ring pick");

        HistoryManager h = new HistoryManager();
        final int[] val = {0};
        h.execute(new HistoryManager.Command() {
            @Override public String getLabel() { return "inc"; }
            @Override public void execute() { val[0] = 42; }
            @Override public void undo() { val[0] = 0; }
        });
        check(val[0] == 42 && h.canUndo(), "History executed");
        check(h.undo() && val[0] == 0 && h.canRedo(), "History undone");
        check(h.redo() && val[0] == 42, "History redone");
    }

    private static void testMeshEditorEngine() {
        MeshData cube = ObjectManager.createCube(2.0f);
        MeshData extruded = MeshEditorEngine.extrudeFace(cube, 0, 0.5f);
        check(extruded.getTriangleCount() == cube.getTriangleCount() + 6, "Extrude adds 3 side quads (6 tris)");

        MeshData inset = MeshEditorEngine.insetFace(cube, 0, 0.35f);
        check(inset.getTriangleCount() == cube.getTriangleCount() + 6, "Inset adds border ring (6 tris)");

        MeshData beveled = MeshEditorEngine.bevelAll(cube, 0.2f);
        check(beveled.getTriangleCount() > cube.getTriangleCount(), "Bevel adds chamfer faces");

        MeshData cut = MeshEditorEngine.loopCutY(cube, 0.0f);
        check(cut.getTriangleCount() > cube.getTriangleCount(), "Loop cut splits crossed tris");

        MeshData knifed = MeshEditorEngine.knifeSplitFace(cube, 0);
        check(knifed.getTriangleCount() == cube.getTriangleCount() + 1, "Knife adds 1 tri");

        MeshData merged = MeshEditorEngine.mergeVertices(cube, 0.01f);
        check(merged.getVertexCount() == 8, "Merge welds 24 cube corners into 8");

        MeshData bridged = MeshEditorEngine.bridgeEdges(cube, 0, 1, 2, 3);
        check(bridged.getTriangleCount() == cube.getTriangleCount() + 2, "Bridge adds quad (2 tris)");
    }

    private static void testModifierEngine() {
        MeshData cube = ObjectManager.createCube(2.0f);
        MeshData sub = ModifierEngine.applySubdivision(cube, 1);
        check(sub.getTriangleCount() == cube.getTriangleCount() * 4, "Subdiv quadruples tris");

        MeshData mir = ModifierEngine.applyMirror(cube, 0);
        check(mir.getTriangleCount() == cube.getTriangleCount() * 2, "Mirror doubles tris");

        MeshData arr = ModifierEngine.applyArray(cube, 3, 2.5f, 0f, 0f);
        check(arr.getTriangleCount() == cube.getTriangleCount() * 3, "Array x3 triples tris");

        MeshData sol = ModifierEngine.applySolidify(ObjectManager.createPlane(2f, 2f), 0.15f);
        check(sol.getTriangleCount() == 4, "Solidify plane doubles faces to 4 tris");
    }

    private static void testSculptingEngine() {
        MeshData sphere = ObjectManager.createIcosphere(1.0f, 2);
        SculptingEngine sculpt = new SculptingEngine();
        sculpt.setBrushRadius(0.8f);
        sculpt.setBrushStrength(0.4f);

        for (SculptingSystem.BrushType bt : SculptingSystem.BrushType.values()) {
            sculpt.setActiveBrush(bt);
            MeshData out = sculpt.applyBrushDab(sphere, new Vec3(0, 1, 0), new Vec3(0, 1, 0), new Vec3(0.2f, 0.1f, 0f));
            check(out != null && out.getVertexCount() == sphere.getVertexCount(), bt + " brush safe");
        }
    }

    private static void testAnimationAndTimeline() {
        CoreEngine e = new CoreEngine(); e.initializeDefaultScene();
        SceneManager.SceneObject cube = e.getSceneManager().getSelectedObject();
        AnimationEngine anim = e.getAnimationEngine();
        TimelineEngine tl = e.getTimelineEngine();

        anim.setDefaultInterpolation(AnimationSystem.Interpolation.LINEAR);
        cube.transform.setPosition(0f, 1f, 0f);
        anim.insertKeyframe(cube, 1);
        cube.transform.setPosition(10f, 1f, 0f);
        anim.insertKeyframe(cube, 11);
        check(anim.getTotalKeyframeCount() == 2, "Two keyframes inserted");

        anim.evaluate(e.getSceneManager(), 6f);
        checkNear(cube.transform.getPosition().x, 5f, 1e-3f, "Linear midpoint at frame 6");

        tl.setFps(10f);
        tl.setCurrentFrame(1);
        tl.setPlaying(true);
        check(tl.advance(0.25f) && tl.getCurrentFrame() == 3, "Timeline advances 2 frames at 10fps");
    }

    private static void testObjAndGlbIO() {
        MeshData cube = ObjectManager.createCube(2f);
        String obj = ObjIO.exportObj("TestCube", cube);
        check(obj.contains("v ") && obj.contains("f "), "OBJ exported");
        MeshData reimported = ObjIO.importObj(obj);
        check(reimported.getTriangleCount() == 12, "OBJ roundtrip preserves 12 tris");

        CoreEngine e = new CoreEngine(); e.initializeDefaultScene();
        byte[] glb = GlbExporter.exportGlb("Cube", cube, e.getMaterialSystem().getDefaultMaterial());
        check(glb.length > 100, "GLB non-empty");
        check(glb[0] == 'g' && glb[1] == 'l' && glb[2] == 'T' && glb[3] == 'F', "GLB magic header valid");
    }

    private static void testProjectStorageRoundtrip() {
        CoreEngine src = new CoreEngine(); src.initializeDefaultScene();
        var cube = src.getSceneManager().getSelectedObject();
        cube.name = "SavedHero";
        cube.transform.setPosition(3.5f, 2.0f, -1.25f);
        src.getMaterialSystem().getMaterial(cube.materialId).metallic = 0.77f;

        String data = ProjectStorageEngine.serialize(src);
        check(data.startsWith("MY3D_PROJECT_V1"), ".m3ds header valid");

        CoreEngine dst = new CoreEngine();
        int loaded = ProjectStorageEngine.deserializeInto(dst, data);
        check(loaded == 1, "Loaded 1 object from .m3ds");
        var lo = dst.getSceneManager().getSelectedObject();
        check("SavedHero".equals(lo.name), "Name preserved across save/load");
        checkNear(lo.transform.getPosition().x, 3.5f, 1e-3f, "Pos.x preserved");
        checkNear(dst.getMaterialSystem().getMaterial(lo.materialId).metallic, 0.77f, 1e-3f, "Metallic preserved");
    }

    private static void testOfflineRenderer() {
        CoreEngine e = new CoreEngine(); e.initializeDefaultScene();
        int[] px = OfflineRenderer.renderScene(e, 32, 24);
        check(px.length == 32 * 24, "Offline render dimensions match");
        // Center pixel should hit the cube (not identical to corner background)
        check(px[12 * 32 + 16] != px[0], "Raytraced center hits cube vs background corner");
    }

    private static void testV11Features() {
        // 1. Geometry Nodes DAG evaluation & cycle detection
        NodeGraph g = NodeGraph.createDefaultPreset();
        check(!g.hasCycle(), "Default node graph has no cycles");
        var nodes = g.getNodes();
        check(!g.connect(nodes.get(nodes.size() - 1).id, nodes.get(0).id), "Cycle edge rejected");
        MeshData out1 = g.evaluate();
        check(out1 != null && out1.getTriangleCount() > 0, "Default node graph evaluates mesh");
        check(MeshTopologyValidator.validate(out1).valid, "Evaluated node mesh is valid");
        check(g.evaluate() == out1, "Memoized cache returns identical mesh reference");
        g.invalidate();
        for (NodeGraph.Node n : nodes) {
            if (n.type == NodeGraph.NodeType.ARRAY_INSTANCE) {
                n.enabled = true;
                n.setFloat("count", 3f);
            }
        }
        MeshData out2 = g.evaluate();
        check(out2.getTriangleCount() == out1.getTriangleCount() * 3, "Array node triples triangle count");

        // 2. UV Projector
        MeshData cube = ObjectManager.createCube(2f);
        for (UvProjector.Projection p : UvProjector.Projection.values()) {
            MeshData proj = UvProjector.project(cube, p);
            check(proj.uvs.length == cube.getVertexCount() * 2, p + " UV buffer aligned");
            for (float uv : proj.uvs) {
                check(Float.isFinite(uv) && uv >= -0.01f && uv <= 1.01f, p + " UV in [0,1]");
            }
        }

        // 3. TextureManager procedural textures & custom image
        TextureManager tm = new TextureManager();
        check(tm.get(TextureManager.TEX_CHECKER).argbPixels.length == 256 * 256, "Checker texture 256x256");
        check(tm.get(TextureManager.TEX_GRID) != null, "UV Grid texture present");
        check(tm.get(TextureManager.TEX_MARBLE) != null, "Marble texture present");
        check(tm.get(TextureManager.TEX_CARBON) != null, "Carbon texture present");
        var custom = tm.registerCustomImage("Test", 4, 4, new int[16]);
        check(tm.get(custom.id) == custom, "Custom image registered");

        // 4. Render scale clamping
        CoreEngine e = new CoreEngine();
        e.setRenderScale(0.1f);
        checkNear(e.getRenderScale(), 0.5f, 1e-4f, "Render scale clamped min 0.5");
        e.setRenderScale(2.5f);
        checkNear(e.getRenderScale(), 1.0f, 1e-4f, "Render scale clamped max 1.0");

        testV12Features();
    }

    private static void testV12Features() {
        // 1. Binary GLB Export -> Import full roundtrip
        CoreEngine e = new CoreEngine();
        e.initializeDefaultScene();
        var cube = e.getSceneManager().getSelectedObject();
        var mat = e.getMaterialSystem().getMaterial(cube.materialId);
        mat.baseColor.set(0.8f, 0.3f, 0.2f);
        mat.metallic = 0.65f;
        mat.roughness = 0.28f;

        byte[] glb = GlbExporter.exportGlb("RoundtripHero", cube.mesh, mat);
        GlbImporter.ImportedAsset imp = GlbImporter.importGlb(glb);
        check("RoundtripHero".equals(imp.name), "GLB name roundtrip");
        check(imp.mesh.getVertexCount() == cube.mesh.getVertexCount(), "GLB vertex count roundtrip");
        check(imp.mesh.getTriangleCount() == cube.mesh.getTriangleCount(), "GLB triangle count roundtrip");
        check(MeshTopologyValidator.validate(imp.mesh).valid, "Imported GLB mesh valid");
        checkNear(imp.baseColor.x, 0.8f, 1e-3f, "GLB baseColor.r roundtrip");
        checkNear(imp.metallic, 0.65f, 1e-3f, "GLB metallic roundtrip");
        checkNear(imp.roughness, 0.28f, 1e-3f, "GLB roughness roundtrip");

        // 2. Camera animation track evaluation
        CameraManager cam = e.getCameraManager();
        AnimationEngine anim = e.getAnimationEngine();
        anim.setDefaultInterpolation(AnimationSystem.Interpolation.LINEAR);
        cam.reset();
        cam.setFovYDeg(40f);
        anim.insertCameraKeyframe(cam, 1);
        cam.orbit(40f, 0f);
        cam.setFovYDeg(80f);
        anim.insertCameraKeyframe(cam, 11);
        check(anim.getCameraKeyframeCount() == 2, "Two camera keyframes inserted");
        anim.evaluateCamera(cam, 6f);
        checkNear(cam.getFovYDeg(), 60f, 0.5f, "Camera FOV interpolated at frame 6");
        checkNear(cam.getYawDeg(), 62f, 0.5f, "Camera yaw interpolated at frame 6");

        // 3. Dynamic point light present in OfflineRenderer without error
        e.getLightingSystem().addLight(
                com.my3dstudio.lighting.LightingSystem.LightType.POINT,
                "Warm Lamp",
                new Vec3(2f, 3f, 2f),
                new Vec3(0f, -1f, 0f),
                new Vec3(1f, 0.8f, 0.5f),
                2.5f
        );
        int[] px = OfflineRenderer.renderScene(e, 24, 16);
        check(px.length == 24 * 16, "Multi-light offline render completes");
    }
}
