package com.my3dstudio.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.HistoryManager;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.io.GlbExporter;
import com.my3dstudio.io.ObjIO;
import com.my3dstudio.lighting.LightingSystem;
import com.my3dstudio.material.MaterialSystem;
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

import java.io.File;
import java.io.FileOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * Full MY 3D STUDIO v1.1.0 Properties Panel (8 real working tabs):
 *  - XFORM: Location / Rotation / Scale / Reset
 *  - EDIT: Extrude, Inset, Bevel, Loop Cut Y, Knife Split, Merge Weld, Bridge Edges
 *  - MOD: Subdivision, Mirror X/Z, Array, Solidify (undoable)
 *  - NODES: Real Geometry Nodes DAG pipeline (Primitive -> Subdivide -> Noise Displace -> Transform -> Array -> Output)
 *  - SCULPT: Mode toggle, Draw/Smooth/Grab/Inflate/Flatten brushes, Radius & Strength
 *  - MAT: Base color swatches, Procedural + Gallery Image Textures, UV Projection, Metallic, Roughness, Alpha, Emission
 *  - OBJ: Rename, Visibility, Duplicate, Delete, live Topology Validation stats
 *  - SCENE: Camera, Lights, Real-time Shadows toggle, Render Scale, Offline Raytraced PNG Render, .m3ds Save/Load, Import OBJ, Export GLB/OBJ
 */
public final class PropertiesPanel {
    public enum Tab {
        TRANSFORM,
        EDIT,
        MOD,
        NODES,
        SCULPT,
        MATERIAL,
        OBJECT,
        SCENE
    }

    public interface Listener {
        void onSceneModified(boolean requestRender);
        void onRequestPickTexture();
        void onRequestImportObj();
        void onRequestImportGlb();
        void onRequestOpenNodeCanvas();
        void onRenderScaleChanged(float scale);
        void onCloseRequested();
    }

    private static final Object[][] MATERIAL_SWATCHES = {
            {"Studio Grey",   0.72f, 0.74f, 0.78f},
            {"Terracotta",    0.78f, 0.36f, 0.24f},
            {"Amber Gold",    0.92f, 0.66f, 0.22f},
            {"Sage Green",    0.34f, 0.66f, 0.45f},
            {"Cobalt Blue",   0.26f, 0.48f, 0.85f},
            {"Slate Steel",   0.52f, 0.57f, 0.64f},
            {"Obsidian",      0.14f, 0.15f, 0.18f},
            {"Ivory",         0.92f, 0.90f, 0.85f}
    };

    private final Context ctx;
    private final CoreEngine engine;
    private final Listener listener;
    private final LinearLayout root;
    private final LinearLayout tabBar;
    private final LinearLayout content;
    private Tab activeTab = Tab.TRANSFORM;

    public PropertiesPanel(Context ctx, CoreEngine engine, Listener listener) {
        this.ctx = ctx;
        this.engine = engine;
        this.listener = listener;

        root = new LinearLayout(ctx);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackground(UIManager.panelBackground(
                ctx, UIManager.COLOR_PANEL_SURFACE, UIManager.COLOR_PANEL_BORDER, 14f));
        int pad = UIManager.dp(ctx, 10f);
        root.setPadding(pad, pad, pad, pad);

        LinearLayout header = new LinearLayout(ctx);
        header.setOrientation(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);

        TextView title = new TextView(ctx);
        title.setText("PROPERTIES");
        title.setTextColor(UIManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.08f);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView closeBtn = UIManager.createChipButton(ctx, "✕", false);
        closeBtn.setMinHeight(UIManager.dp(ctx, 32f));
        closeBtn.setMinWidth(UIManager.dp(ctx, 34f));
        closeBtn.setPadding(0, 0, 0, 0);
        closeBtn.setOnClickListener(v -> listener.onCloseRequested());
        header.addView(closeBtn, new LinearLayout.LayoutParams(UIManager.dp(ctx, 34f), UIManager.dp(ctx, 32f)));
        root.addView(header);

        HorizontalScrollView tabScroll = new HorizontalScrollView(ctx);
        tabScroll.setHorizontalScrollBarEnabled(false);
        tabBar = new LinearLayout(ctx);
        tabBar.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams tsLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        tsLp.topMargin = UIManager.dp(ctx, 7f);
        tabScroll.addView(tabBar);
        root.addView(tabScroll, tsLp);

        root.addView(UIManager.createDivider(ctx));

        ScrollView scroll = new ScrollView(ctx);
        content = new LinearLayout(ctx);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
    }

    public View getView() { return root; }

    public void setActiveTab(Tab tab) {
        this.activeTab = tab;
        refresh();
    }

    public void refresh() {
        rebuildTabs();
        content.removeAllViews();

        if (activeTab == Tab.SCENE) {
            buildSceneTab();
            return;
        }
        SceneManager.SceneObject selected = engine.getSceneManager().getSelectedObject();
        if (selected == null && activeTab != Tab.NODES) {
            TextView empty = new TextView(ctx);
            empty.setText("No object selected.\nTap an object in the viewport or Outliner.");
            empty.setTextColor(UIManager.COLOR_TEXT_SECONDARY);
            empty.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
            empty.setGravity(Gravity.CENTER);
            empty.setPadding(0, UIManager.dp(ctx, 20f), 0, UIManager.dp(ctx, 20f));
            content.addView(empty);
            return;
        }

        switch (activeTab) {
            case TRANSFORM: buildTransformTab(selected); break;
            case EDIT:      buildEditTab(selected); break;
            case MOD:       buildModifierTab(selected); break;
            case NODES:     buildNodesTab(selected); break;
            case SCULPT:    buildSculptTab(); break;
            case MATERIAL:  buildMaterialTab(selected); break;
            case OBJECT:    buildObjectTab(selected); break;
            default:        break;
        }
    }

    private void rebuildTabs() {
        tabBar.removeAllViews();
        addTabChip("XFORM", Tab.TRANSFORM, false);
        addTabChip("EDIT", Tab.EDIT, true);
        addTabChip("MOD", Tab.MOD, true);
        addTabChip("NODES", Tab.NODES, true);
        addTabChip("SCULPT", Tab.SCULPT, true);
        addTabChip("MAT", Tab.MATERIAL, true);
        addTabChip("OBJ", Tab.OBJECT, true);
        addTabChip("SCENE", Tab.SCENE, true);
    }

    private void addTabChip(String label, Tab tab, boolean gapLeft) {
        TextView chip = UIManager.createChipButton(ctx, label, activeTab == tab);
        chip.setMinHeight(UIManager.dp(ctx, 30f));
        chip.setMinWidth(UIManager.dp(ctx, 46f));
        chip.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.6f);
        chip.setOnClickListener(v -> setActiveTab(tab));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (gapLeft) lp.leftMargin = UIManager.dp(ctx, 4f);
        tabBar.addView(chip, lp);
    }

    private void applyMeshOp(SceneManager.SceneObject obj, String label, MeshData next) {
        if (obj == null || obj.mesh == null || next == null) return;
        final MeshData prev = obj.mesh;
        engine.getHistoryManager().execute(new HistoryManager.Command() {
            @Override public String getLabel() { return label; }
            @Override public void execute() { obj.setMesh(next); }
            @Override public void undo() { obj.setMesh(prev); }
        });
        refresh();
        listener.onSceneModified(true);
    }

    private void buildTransformTab(SceneManager.SceneObject obj) {
        content.addView(titleText("Selected: " + obj.name));

        content.addView(UIManager.createSectionLabel(ctx, "Location (m)"));
        Vec3 pos = obj.transform.getPosition();
        content.addView(UIManager.createAxisStepperRow(ctx, "X", UIManager.COLOR_AXIS_X, pos.x, 0.25f, "", v -> {
            Vec3 p = obj.transform.getPosition(); obj.transform.setPosition(v, p.y, p.z); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createAxisStepperRow(ctx, "Y", UIManager.COLOR_AXIS_Y, pos.y, 0.25f, "", v -> {
            Vec3 p = obj.transform.getPosition(); obj.transform.setPosition(p.x, v, p.z); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createAxisStepperRow(ctx, "Z", UIManager.COLOR_AXIS_Z, pos.z, 0.25f, "", v -> {
            Vec3 p = obj.transform.getPosition(); obj.transform.setPosition(p.x, p.y, v); listener.onSceneModified(true);
        }));

        content.addView(UIManager.createSectionLabel(ctx, "Rotation (deg)"));
        Vec3 rot = obj.transform.getRotationEulerDeg();
        content.addView(UIManager.createAxisStepperRow(ctx, "X", UIManager.COLOR_AXIS_X, rot.x, 15f, "°", v -> {
            Vec3 r = obj.transform.getRotationEulerDeg(); obj.transform.setRotationEulerDeg(v, r.y, r.z); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createAxisStepperRow(ctx, "Y", UIManager.COLOR_AXIS_Y, rot.y, 15f, "°", v -> {
            Vec3 r = obj.transform.getRotationEulerDeg(); obj.transform.setRotationEulerDeg(r.x, v, r.z); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createAxisStepperRow(ctx, "Z", UIManager.COLOR_AXIS_Z, rot.z, 15f, "°", v -> {
            Vec3 r = obj.transform.getRotationEulerDeg(); obj.transform.setRotationEulerDeg(r.x, r.y, v); listener.onSceneModified(true);
        }));

        content.addView(UIManager.createSectionLabel(ctx, "Scale"));
        Vec3 scl = obj.transform.getScale();
        content.addView(UIManager.createAxisStepperRow(ctx, "X", UIManager.COLOR_AXIS_X, scl.x, 0.1f, "", v -> {
            Vec3 s = obj.transform.getScale(); obj.transform.setScale(Math.max(0.05f, v), s.y, s.z); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createAxisStepperRow(ctx, "Y", UIManager.COLOR_AXIS_Y, scl.y, 0.1f, "", v -> {
            Vec3 s = obj.transform.getScale(); obj.transform.setScale(s.x, Math.max(0.05f, v), s.z); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createAxisStepperRow(ctx, "Z", UIManager.COLOR_AXIS_Z, scl.z, 0.1f, "", v -> {
            Vec3 s = obj.transform.getScale(); obj.transform.setScale(s.x, s.y, Math.max(0.05f, v)); listener.onSceneModified(true);
        }));

        TextView resetBtn = UIManager.createChipButton(ctx, "RESET TRANSFORM", false);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        rLp.topMargin = UIManager.dp(ctx, 6f);
        resetBtn.setOnClickListener(v -> {
            obj.transform.setPosition(0f, 1.0f, 0f);
            obj.transform.setRotationEulerDeg(0f, 0f, 0f);
            obj.transform.setScale(1f, 1f, 1f);
            refresh();
            listener.onSceneModified(true);
        });
        content.addView(resetBtn, rLp);
    }

    private void buildEditTab(SceneManager.SceneObject obj) {
        if (obj.mesh == null) return;
        content.addView(titleText("Mesh Editing: " + obj.name + " (" + obj.mesh.getTriangleCount() + " tris)"));
        MeshEditorEngine ed = engine.getMeshEditor();

        content.addView(UIManager.createSectionLabel(ctx, "Target Face Index"));
        content.addView(UIManager.createAxisStepperRow(
                ctx, "F", UIManager.COLOR_ACCENT_AMBER, ed.getSelectedFaceIndex(), 1f, "", v -> {
                    int clamped = Math.max(0, Math.min(obj.mesh.getTriangleCount() - 1, Math.round(v)));
                    ed.setSelectedFaceIndex(clamped);
                }));

        content.addView(UIManager.createSectionLabel(ctx, "Topology Operations (Undoable)"));
        content.addView(pairRow("EXTRUDE", () ->
                applyMeshOp(obj, "Extrude Face", MeshEditorEngine.extrudeFace(obj.mesh, ed.getSelectedFaceIndex(), 0.45f)),
                "INSET", () ->
                applyMeshOp(obj, "Inset Face", MeshEditorEngine.insetFace(obj.mesh, ed.getSelectedFaceIndex(), 0.35f))));
        content.addView(pairRow("BEVEL ALL", () ->
                applyMeshOp(obj, "Bevel", MeshEditorEngine.bevelAll(obj.mesh, 0.20f)),
                "LOOP CUT Y", () ->
                applyMeshOp(obj, "Loop Cut", MeshEditorEngine.loopCutY(obj.mesh, obj.mesh.bounds.center().y))));
        content.addView(pairRow("KNIFE SPLIT", () ->
                applyMeshOp(obj, "Knife", MeshEditorEngine.knifeSplitFace(obj.mesh, ed.getSelectedFaceIndex())),
                "MERGE WELD", () ->
                applyMeshOp(obj, "Merge", MeshEditorEngine.mergeVertices(obj.mesh, 0.02f))));

        TextView bridgeBtn = UIManager.createChipButton(ctx, "BRIDGE EDGES (0-1 ↔ 2-3)", false);
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        bLp.topMargin = UIManager.dp(ctx, 6f);
        bridgeBtn.setOnClickListener(v ->
                applyMeshOp(obj, "Bridge", MeshEditorEngine.bridgeEdges(obj.mesh, 0, 1, 2, 3)));
        content.addView(bridgeBtn, bLp);
    }

    private void buildModifierTab(SceneManager.SceneObject obj) {
        if (obj.mesh == null) return;
        content.addView(titleText("Modifiers: " + obj.name));
        content.addView(UIManager.createSectionLabel(ctx, "Apply Modifier (Undoable)"));

        content.addView(pairRow("SUBDIVIDE ×1", () ->
                applyMeshOp(obj, "Subdivide", ModifierEngine.applySubdivision(obj.mesh, 1)),
                "SOLIDIFY", () ->
                applyMeshOp(obj, "Solidify", ModifierEngine.applySolidify(obj.mesh, 0.14f))));
        content.addView(pairRow("MIRROR X", () ->
                applyMeshOp(obj, "Mirror X", ModifierEngine.applyMirror(obj.mesh, 0)),
                "MIRROR Z", () ->
                applyMeshOp(obj, "Mirror Z", ModifierEngine.applyMirror(obj.mesh, 2))));
        content.addView(pairRow("ARRAY ×2 (+X)", () ->
                applyMeshOp(obj, "Array 2", ModifierEngine.applyArray(obj.mesh, 2, 2.3f, 0f, 0f)),
                "ARRAY ×3 (+X)", () ->
                applyMeshOp(obj, "Array 3", ModifierEngine.applyArray(obj.mesh, 3, 2.3f, 0f, 0f))));
    }

    private void buildNodesTab(SceneManager.SceneObject obj) {
        NodeGraph g = engine.getNodeGraph();
        content.addView(titleText("Geometry Nodes DAG (Live Pipeline)"));

        TextView chain = new TextView(ctx);
        chain.setText("Primitive → Subdivide → Noise Displace → Transform → Instances → Output");
        chain.setTextColor(UIManager.COLOR_TEXT_SECONDARY);
        chain.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        chain.setTypeface(Typeface.MONOSPACE);
        chain.setPadding(UIManager.dp(ctx, 8f), UIManager.dp(ctx, 6f), UIManager.dp(ctx, 8f), UIManager.dp(ctx, 6f));
        chain.setBackground(UIManager.panelBackground(ctx, UIManager.COLOR_PANEL_ELEVATED, UIManager.COLOR_DIVIDER, 8f));
        content.addView(chain);

        NodeGraph.Node primNode = findNode(g, NodeGraph.NodeType.PRIMITIVE);
        NodeGraph.Node subNode = findNode(g, NodeGraph.NodeType.SUBDIVIDE);
        NodeGraph.Node dispNode = findNode(g, NodeGraph.NodeType.DISPLACE);
        NodeGraph.Node xformNode = findNode(g, NodeGraph.NodeType.TRANSFORM);
        NodeGraph.Node arrNode = findNode(g, NodeGraph.NodeType.ARRAY_INSTANCE);

        if (primNode != null) {
            content.addView(UIManager.createSectionLabel(ctx, "Base Primitive Node"));
            TextView primBtn = UIManager.createChipButton(ctx, "SHAPE: " + primNode.primitiveType.displayName, false);
            primBtn.setOnClickListener(v -> {
                ObjectManager.PrimitiveType[] all = ObjectManager.PrimitiveType.values();
                String[] names = new String[all.length];
                for (int i = 0; i < all.length; i++) names[i] = all[i].displayName;
                new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Geometry Node Primitive")
                        .setItems(names, (d, which) -> {
                            primNode.primitiveType = all[which];
                            g.invalidate();
                            refresh();
                        })
                        .show();
            });
            content.addView(primBtn, new LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));
        }

        if (subNode != null && arrNode != null) {
            content.addView(UIManager.createSectionLabel(ctx, "Optional Nodes"));
            content.addView(pairRow(
                    subNode.enabled ? "SUBDIV: ON" : "SUBDIV: OFF", () -> {
                        subNode.enabled = !subNode.enabled; g.invalidate(); refresh();
                    },
                    arrNode.enabled ? "ARRAY: ON" : "ARRAY: OFF", () -> {
                        arrNode.enabled = !arrNode.enabled;
                        if (arrNode.enabled && arrNode.getFloat("count", 1f) < 2f) arrNode.setFloat("count", 2f);
                        g.invalidate(); refresh();
                    }));
        }

        if (dispNode != null) {
            content.addView(UIManager.createSectionLabel(ctx, "Noise Displace Node"));
            content.addView(UIManager.createSliderRow(ctx, "Strength", 0f, 0.8f,
                    dispNode.getFloat("strength", 0.18f), "%.2f", v -> {
                        dispNode.setFloat("strength", v); g.invalidate();
                    }));
            content.addView(UIManager.createSliderRow(ctx, "Frequency", 0.5f, 8.0f,
                    dispNode.getFloat("frequency", 2.6f), "%.2f", v -> {
                        dispNode.setFloat("frequency", v); g.invalidate();
                    }));
            content.addView(UIManager.createSliderRow(ctx, "Seed", 0f, 20f,
                    dispNode.getFloat("seed", 0f), "%.1f", v -> {
                        dispNode.setFloat("seed", v); g.invalidate();
                    }));
        }

        if (xformNode != null) {
            content.addView(UIManager.createSectionLabel(ctx, "Transform Node"));
            content.addView(UIManager.createSliderRow(ctx, "Scale", 0.3f, 2.5f,
                    xformNode.getFloat("scale", 1f), "%.2f", v -> {
                        xformNode.setFloat("scale", v); g.invalidate();
                    }));
        }

        if (arrNode != null && arrNode.enabled) {
            content.addView(UIManager.createSliderRow(ctx, "Instance Count", 2f, 5f,
                    arrNode.getFloat("count", 2f), "%.0f", v -> {
                        arrNode.setFloat("count", Math.round(v)); g.invalidate();
                    }));
        }

        TextView canvasBtn = UIManager.createChipButton(ctx, "OPEN VISUAL NODE CANVAS", false);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.topMargin = UIManager.dp(ctx, 8f);
        canvasBtn.setOnClickListener(v -> listener.onRequestOpenNodeCanvas());
        content.addView(canvasBtn, cLp);

        TextView evalBtn = UIManager.createChipButton(ctx, "EVALUATE TO SCENE", true);
        LinearLayout.LayoutParams eLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        eLp.topMargin = UIManager.dp(ctx, 6f);
        evalBtn.setOnClickListener(v -> {
            MeshData generated = g.evaluate();
            if (generated == null) { toast("Graph evaluation failed"); return; }
            if (obj != null) {
                applyMeshOp(obj, "Evaluate Geometry Nodes", generated);
                toast("Evaluated " + generated.getTriangleCount() + " tris into " + obj.name);
            } else {
                SceneManager s = engine.getSceneManager();
                SceneManager.SceneObject nObj = s.createMeshObject("NodeMesh", generated, s.getDefaultCollection().id);
                nObj.transform.setPosition(0f, 1.0f, 0f);
                s.setSelectedObjectId(nObj.id);
                refresh();
                listener.onSceneModified(true);
            }
        });
        content.addView(evalBtn, eLp);
    }

    private NodeGraph.Node findNode(NodeGraph g, NodeGraph.NodeType t) {
        for (NodeGraph.Node n : g.getNodes()) {
            if (n.type == t) return n;
        }
        return null;
    }

    private void buildSculptTab() {
        SculptingEngine sculpt = engine.getSculptingEngine();
        content.addView(titleText("Sculpting Studio"));

        TextView toggle = UIManager.createChipButton(ctx,
                sculpt.isSculptMode() ? "SCULPT MODE: ON (drag mesh)" : "ENABLE SCULPT MODE",
                sculpt.isSculptMode());
        toggle.setOnClickListener(v -> {
            sculpt.setSculptMode(!sculpt.isSculptMode());
            refresh();
            listener.onSceneModified(false);
        });
        content.addView(toggle, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        content.addView(UIManager.createSectionLabel(ctx, "Brush"));
        LinearLayout bRow1 = new LinearLayout(ctx);
        bRow1.setOrientation(LinearLayout.HORIZONTAL);
        for (SculptingSystem.BrushType bt : new SculptingSystem.BrushType[]{
                SculptingSystem.BrushType.DRAW, SculptingSystem.BrushType.SMOOTH, SculptingSystem.BrushType.INFLATE}) {
            TextView b = UIManager.createChipButton(ctx, bt.name(), sculpt.getActiveBrush() == bt);
            b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
            b.setOnClickListener(v -> { sculpt.setActiveBrush(bt); refresh(); });
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
            if (bRow1.getChildCount() > 0) lp.leftMargin = UIManager.dp(ctx, 5f);
            bRow1.addView(b, lp);
        }
        content.addView(bRow1);
        content.addView(pairRow("GRAB", () -> { sculpt.setActiveBrush(SculptingSystem.BrushType.GRAB); refresh(); },
                "FLATTEN", () -> { sculpt.setActiveBrush(SculptingSystem.BrushType.FLATTEN); refresh(); }));

        content.addView(UIManager.createSliderRow(ctx, "Brush Radius", 0.15f, 2.5f, sculpt.getBrushRadius(), "%.2f m", sculpt::setBrushRadius));
        content.addView(UIManager.createSliderRow(ctx, "Brush Strength", 0.05f, 1.0f, sculpt.getBrushStrength(), "%.2f", sculpt::setBrushStrength));
    }

    private void buildMaterialTab(SceneManager.SceneObject obj) {
        MaterialSystem.Material mat = engine.getMaterialSystem().getMaterial(obj.materialId);
        content.addView(titleText(obj.name + " • " + mat.name));

        content.addView(UIManager.createSectionLabel(ctx, "Base Color (PBR Albedo)"));
        LinearLayout row1 = new LinearLayout(ctx);
        row1.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout row2 = new LinearLayout(ctx);
        row2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams r2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        r2Lp.topMargin = UIManager.dp(ctx, 6f);
        r2Lp.bottomMargin = UIManager.dp(ctx, 8f);

        for (int i = 0; i < MATERIAL_SWATCHES.length; i++) {
            final float r = (Float) MATERIAL_SWATCHES[i][1];
            final float g = (Float) MATERIAL_SWATCHES[i][2];
            final float b = (Float) MATERIAL_SWATCHES[i][3];
            final String swatchName = (String) MATERIAL_SWATCHES[i][0];
            int argb = Color.rgb(Math.round(r * 255), Math.round(g * 255), Math.round(b * 255));
            boolean active = Math.abs(mat.baseColor.x - r) < 0.02f && Math.abs(mat.baseColor.y - g) < 0.02f;

            View swatch = new View(ctx);
            swatch.setBackground(UIManager.panelBackground(
                    ctx, argb, active ? UIManager.COLOR_ACCENT_AMBER : UIManager.COLOR_PANEL_BORDER, 8f));
            LinearLayout.LayoutParams sLp = new LinearLayout.LayoutParams(0, UIManager.dp(ctx, 32f), 1f);
            if (i % 4 != 0) sLp.leftMargin = UIManager.dp(ctx, 6f);
            swatch.setOnClickListener(v -> {
                mat.baseColor.set(r, g, b);
                mat.name = swatchName;
                refresh();
                listener.onSceneModified(true);
            });
            if (i < 4) row1.addView(swatch, sLp); else row2.addView(swatch, sLp);
        }
        content.addView(row1);
        content.addView(row2, r2Lp);

        content.addView(UIManager.createSectionLabel(ctx, "Albedo Texture Map"));
        content.addView(pairRow(
                TextureManager.TEX_NONE.equals(mat.albedoTextureId) ? "NONE ✓" : "NONE",
                () -> { mat.albedoTextureId = TextureManager.TEX_NONE; refresh(); listener.onSceneModified(true); },
                TextureManager.TEX_CHECKER.equals(mat.albedoTextureId) ? "CHECKER ✓" : "CHECKER",
                () -> { mat.albedoTextureId = TextureManager.TEX_CHECKER; refresh(); listener.onSceneModified(true); }));
        content.addView(pairRow(
                TextureManager.TEX_GRID.equals(mat.albedoTextureId) ? "UV GRID ✓" : "UV GRID",
                () -> { mat.albedoTextureId = TextureManager.TEX_GRID; refresh(); listener.onSceneModified(true); },
                TextureManager.TEX_MARBLE.equals(mat.albedoTextureId) ? "MARBLE ✓" : "MARBLE",
                () -> { mat.albedoTextureId = TextureManager.TEX_MARBLE; refresh(); listener.onSceneModified(true); }));
        content.addView(pairRow(
                TextureManager.TEX_CARBON.equals(mat.albedoTextureId) ? "CARBON ✓" : "CARBON",
                () -> { mat.albedoTextureId = TextureManager.TEX_CARBON; refresh(); listener.onSceneModified(true); },
                "LOAD IMAGE…", listener::onRequestPickTexture));

        if (obj.mesh != null) {
            content.addView(UIManager.createSectionLabel(ctx, "UV Projection"));
            LinearLayout uvRow = new LinearLayout(ctx);
            uvRow.setOrientation(LinearLayout.HORIZONTAL);
            for (UvProjector.Projection p : UvProjector.Projection.values()) {
                TextView btn = UIManager.createChipButton(ctx, p.name().replace("_Y", ""), false);
                btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
                btn.setOnClickListener(v -> applyMeshOp(obj, p.displayName, UvProjector.project(obj.mesh, p)));
                LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
                if (uvRow.getChildCount() > 0) lp.leftMargin = UIManager.dp(ctx, 5f);
                uvRow.addView(btn, lp);
            }
            content.addView(uvRow);
        }

        content.addView(UIManager.createDivider(ctx));
        content.addView(UIManager.createSliderRow(ctx, "Metallic", 0f, 1f, mat.metallic, "%.2f", v -> {
            mat.metallic = v; listener.onSceneModified(true);
        }));
        content.addView(UIManager.createSliderRow(ctx, "Roughness", 0.04f, 1f, mat.roughness, "%.2f", v -> {
            mat.roughness = v; listener.onSceneModified(true);
        }));
        content.addView(UIManager.createSliderRow(ctx, "Alpha (Opacity)", 0.1f, 1f, mat.alpha, "%.2f", v -> {
            mat.alpha = v; listener.onSceneModified(true);
        }));
        content.addView(UIManager.createSliderRow(ctx, "Emission Strength", 0f, 3f, mat.emissionStrength, "%.2f", v -> {
            mat.emission.set(mat.baseColor);
            mat.emissionStrength = v;
            listener.onSceneModified(true);
        }));
    }

    private void buildObjectTab(SceneManager.SceneObject obj) {
        content.addView(titleText(obj.name + " (" + obj.type.name() + ")"));
        content.addView(UIManager.createSectionLabel(ctx, "Actions"));
        content.addView(pairRow("RENAME", () -> UIManager.showTextInputDialog(ctx, "Rename Object", obj.name, newName -> {
            engine.getSceneManager().renameObject(obj.id, newName); refresh(); listener.onSceneModified(false);
        }), obj.visible ? "HIDE" : "SHOW", () -> {
            engine.getSceneManager().setObjectVisible(obj.id, !obj.visible); refresh(); listener.onSceneModified(true);
        }));

        LinearLayout actions2 = new LinearLayout(ctx);
        actions2.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams a2Lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        a2Lp.topMargin = UIManager.dp(ctx, 6f);
        TextView dupBtn = UIManager.createChipButton(ctx, "DUPLICATE", false);
        dupBtn.setOnClickListener(v -> {
            MaterialSystem.Material copyMat = engine.getMaterialSystem().duplicateMaterial(obj.materialId, "Material Copy");
            engine.getSceneManager().duplicateObject(obj.id, copyMat.id);
            refresh();
            listener.onSceneModified(true);
        });
        actions2.addView(dupBtn, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView delBtn = UIManager.createDangerButton(ctx, "DELETE");
        LinearLayout.LayoutParams dLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        dLp.leftMargin = UIManager.dp(ctx, 6f);
        delBtn.setOnClickListener(v -> {
            engine.getSceneManager().deleteObject(obj.id);
            refresh();
            listener.onSceneModified(true);
        });
        actions2.addView(delBtn, dLp);
        content.addView(actions2, a2Lp);

        if (obj.mesh != null) {
            content.addView(UIManager.createDivider(ctx));
            content.addView(UIManager.createSectionLabel(ctx, "Mesh Topology"));
            MeshTopologyValidator.ValidationResult res = MeshTopologyValidator.validate(obj.mesh);
            Vec3 ext = obj.mesh.bounds.max.sub(obj.mesh.bounds.min);
            TextView stats = new TextView(ctx);
            stats.setText(String.format(Locale.US,
                    "Unique Verts: %d\nTriangles: %d\nWire Edges: %d\nManifold: %s\nBounds: %.2f × %.2f × %.2f m",
                    res.uniqueVertices, res.triangles, obj.mesh.getWireEdgeCount(),
                    res.closedManifold ? "Closed" : "Open", ext.x, ext.y, ext.z));
            stats.setTextColor(res.valid ? UIManager.COLOR_TEXT_PRIMARY : UIManager.COLOR_DANGER);
            stats.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11f);
            stats.setTypeface(Typeface.MONOSPACE);
            stats.setPadding(UIManager.dp(ctx, 9f), UIManager.dp(ctx, 7f), UIManager.dp(ctx, 9f), UIManager.dp(ctx, 7f));
            stats.setBackground(UIManager.panelBackground(ctx, UIManager.COLOR_PANEL_ELEVATED, UIManager.COLOR_DIVIDER, 8f));
            content.addView(stats);
        }
    }

    private void buildSceneTab() {
        CameraManager cam = engine.getCameraManager();
        LightingSystem lighting = engine.getLightingSystem();

        content.addView(UIManager.createSectionLabel(ctx, "Camera & Viewport Performance"));
        content.addView(pairRow("PERSPECTIVE", () -> {
            cam.setProjectionMode(CameraManager.ProjectionMode.PERSPECTIVE); refresh(); listener.onSceneModified(true);
        }, "ORTHOGRAPHIC", () -> {
            cam.setProjectionMode(CameraManager.ProjectionMode.ORTHOGRAPHIC); refresh(); listener.onSceneModified(true);
        }));
        content.addView(UIManager.createSliderRow(ctx, "Field of View", 15f, 110f, cam.getFovYDeg(), "%.0f°", v -> {
            cam.setFovYDeg(v); listener.onSceneModified(true);
        }));

        content.addView(pairRow(
                engine.isShadowsEnabled() ? "SHADOWS: ON" : "SHADOWS: OFF", () -> {
                    engine.setShadowsEnabled(!engine.isShadowsEnabled()); refresh(); listener.onSceneModified(true);
                },
                String.format(Locale.US, "SCALE: %.2f×", engine.getRenderScale()), () -> {
                    float s = engine.getRenderScale();
                    float next = (s > 0.9f) ? 0.75f : (s > 0.65f) ? 0.5f : 1.0f;
                    engine.setRenderScale(next);
                    listener.onRenderScaleChanged(next);
                    refresh();
                }));

        LightingSystem.Light key = lighting.getKeyLight();
        if (key != null) {
            content.addView(UIManager.createSliderRow(ctx, "Key Sun Intensity", 0f, 5f, key.intensity, "%.2f", v -> {
                key.intensity = v; listener.onSceneModified(true);
            }));
        }
        content.addView(UIManager.createSliderRow(ctx, "Ambient Fill", 0f, 2.5f, lighting.getAmbientScale(), "%.2f", v -> {
            lighting.setAmbientScale(v); listener.onSceneModified(true);
        }));

        content.addView(UIManager.createDivider(ctx));
        content.addView(UIManager.createSectionLabel(ctx, "Final Raytrace Render (Offline)"));
        content.addView(pairRow("RENDER 360×240", () -> runFinalRender(360, 240),
                "RENDER 640×360", () -> runFinalRender(640, 360)));

        content.addView(UIManager.createDivider(ctx));
        content.addView(UIManager.createSectionLabel(ctx, "Project & Import/Export"));
        content.addView(pairRow("SAVE .M3DS", this::saveProject, "LOAD .M3DS", this::loadProject));
        content.addView(pairRow("IMPORT OBJ…", listener::onRequestImportObj, "EXPORT OBJ", this::exportSelectedObj));
        content.addView(pairRow("IMPORT GLB…", listener::onRequestImportGlb, "EXPORT GLB", this::exportSelectedGlb));

        TextView newBtn = UIManager.createDangerButton(ctx, "NEW SCENE");
        LinearLayout.LayoutParams nLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        nLp.topMargin = UIManager.dp(ctx, 6f);
        newBtn.setOnClickListener(v -> {
            engine.resetToNewScene();
            refresh();
            listener.onSceneModified(true);
            toast("New scene created");
        });
        content.addView(newBtn, nLp);

        TextView gpu = new TextView(ctx);
        gpu.setText("GPU: " + engine.getStats().glRenderer + "\n" + engine.getStats().glVersion);
        gpu.setTextColor(UIManager.COLOR_TEXT_SECONDARY);
        gpu.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        gpu.setTypeface(Typeface.MONOSPACE);
        gpu.setPadding(0, UIManager.dp(ctx, 6f), 0, 0);
        content.addView(gpu);
    }

    private void runFinalRender(int w, int h) {
        toast("Raytracing " + w + "×" + h + " frame...");
        new Thread(() -> {
            int[] pixels = OfflineRenderer.renderScene(engine, w, h);
            Bitmap bmp = Bitmap.createBitmap(pixels, w, h, Bitmap.Config.ARGB_8888);
            File out = new File(ctx.getExternalFilesDir(null), "my3d_render_" + w + "x" + h + ".png");
            try (FileOutputStream fos = new FileOutputStream(out)) {
                bmp.compress(Bitmap.CompressFormat.PNG, 100, fos);
            } catch (Exception ignored) {}
            root.post(() -> {
                ImageView iv = new ImageView(ctx);
                iv.setImageBitmap(bmp);
                iv.setAdjustViewBounds(true);
                new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                        .setTitle("Final Render (" + w + "×" + h + ")")
                        .setMessage("Saved: " + out.getName())
                        .setView(iv)
                        .setPositiveButton("Close", null)
                        .show();
            });
        }).start();
    }

    private void saveProject() {
        try {
            File f = new File(ctx.getFilesDir(), "autosave.m3ds");
            String data = ProjectStorageEngine.serialize(engine);
            Files.write(f.toPath(), data.getBytes(StandardCharsets.UTF_8));
            toast("Saved " + f.getName() + " (" + data.length() + " bytes)");
        } catch (Exception e) { toast("Save failed: " + e.getMessage()); }
    }

    private void loadProject() {
        try {
            File f = new File(ctx.getFilesDir(), "autosave.m3ds");
            if (!f.exists()) { toast("No saved .m3ds project yet"); return; }
            String data = new String(Files.readAllBytes(f.toPath()), StandardCharsets.UTF_8);
            int count = ProjectStorageEngine.deserializeInto(engine, data);
            refresh();
            listener.onSceneModified(true);
            toast("Loaded " + count + " objects from " + f.getName());
        } catch (Exception e) { toast("Load failed: " + e.getMessage()); }
    }

    private void exportSelectedGlb() {
        SceneManager.SceneObject obj = engine.getSceneManager().getSelectedObject();
        if (obj == null || obj.mesh == null) { toast("Select a mesh first"); return; }
        try {
            MaterialSystem.Material mat = engine.getMaterialSystem().getMaterial(obj.materialId);
            byte[] glb = GlbExporter.exportGlb(obj.name, obj.mesh, mat);
            File f = new File(ctx.getExternalFilesDir(null), obj.name.replace(' ', '_') + ".glb");
            try (FileOutputStream fos = new FileOutputStream(f)) { fos.write(glb); }
            toast("Exported " + f.getName() + " (" + glb.length + " bytes)");
        } catch (Exception e) { toast("GLB failed: " + e.getMessage()); }
    }

    private void exportSelectedObj() {
        SceneManager.SceneObject obj = engine.getSceneManager().getSelectedObject();
        if (obj == null || obj.mesh == null) { toast("Select a mesh first"); return; }
        try {
            String objTxt = ObjIO.exportObj(obj.name, obj.mesh);
            File f = new File(ctx.getExternalFilesDir(null), obj.name.replace(' ', '_') + ".obj");
            Files.write(f.toPath(), objTxt.getBytes(StandardCharsets.UTF_8));
            toast("Exported " + f.getName() + " (" + objTxt.length() + " bytes)");
        } catch (Exception e) { toast("OBJ failed: " + e.getMessage()); }
    }

    private View pairRow(String aLabel, Runnable aRun, String bLabel, Runnable bRun) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.topMargin = UIManager.dp(ctx, 5f);
        row.setLayoutParams(lp);

        TextView a = UIManager.createChipButton(ctx, aLabel, false);
        a.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        a.setOnClickListener(v -> aRun.run());
        row.addView(a, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView b = UIManager.createChipButton(ctx, bLabel, false);
        b.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        b.setOnClickListener(v -> bRun.run());
        LinearLayout.LayoutParams bLp = new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f);
        bLp.leftMargin = UIManager.dp(ctx, 6f);
        row.addView(b, bLp);
        return row;
    }

    private TextView titleText(String txt) {
        TextView tv = new TextView(ctx);
        tv.setText(txt);
        tv.setTextColor(UIManager.COLOR_ACCENT_AMBER);
        tv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        tv.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        return tv;
    }

    private void toast(String msg) {
        Toast.makeText(ctx, msg, Toast.LENGTH_SHORT).show();
    }
}
