package com.my3dstudio.ui;

import android.app.AlertDialog;
import android.content.Context;
import android.graphics.Typeface;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.HistoryManager;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.lighting.LightingSystem;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.objects.ObjectManager;
import com.my3dstudio.scene.SceneManager;

/**
 * Interactive Scene Hierarchy (Outliner) panel with all 9 procedural primitives (+ ADD picker),
 * collection/object visibility toggles, Camera & Lights entries, and selection sync.
 */
public final class OutlinerPanel {
    public interface Listener {
        void onSceneModified(boolean requestRender);
        void onOpenSceneTab();
        void onCloseRequested();
    }

    private final Context ctx;
    private final CoreEngine engine;
    private final Listener listener;
    private final LinearLayout root;
    private final LinearLayout listContainer;
    private boolean collectionExpanded = true;

    public OutlinerPanel(Context ctx, CoreEngine engine, Listener listener) {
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
        title.setText("OUTLINER");
        title.setTextColor(UIManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        title.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        title.setLetterSpacing(0.08f);
        header.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView addBtn = UIManager.createChipButton(ctx, "+ ADD", false);
        addBtn.setMinHeight(UIManager.dp(ctx, 32f));
        addBtn.setMinWidth(UIManager.dp(ctx, 60f));
        addBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        addBtn.setOnClickListener(v -> showAddPrimitiveDialog());
        header.addView(addBtn);

        TextView closeBtn = UIManager.createChipButton(ctx, "✕", false);
        closeBtn.setMinHeight(UIManager.dp(ctx, 32f));
        closeBtn.setMinWidth(UIManager.dp(ctx, 34f));
        closeBtn.setPadding(0, 0, 0, 0);
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                UIManager.dp(ctx, 34f), UIManager.dp(ctx, 32f));
        cLp.leftMargin = UIManager.dp(ctx, 6f);
        closeBtn.setOnClickListener(v -> listener.onCloseRequested());
        header.addView(closeBtn, cLp);

        root.addView(header);
        root.addView(UIManager.createDivider(ctx));

        ScrollView scroll = new ScrollView(ctx);
        listContainer = new LinearLayout(ctx);
        listContainer.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(listContainer);
        root.addView(scroll, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        refresh();
    }

    public View getView() {
        return root;
    }

    public void showAddPrimitiveDialog() {
        ObjectManager.PrimitiveType[] types = ObjectManager.PrimitiveType.values();
        String[] labels = new String[types.length + 1];
        for (int i = 0; i < types.length; i++) {
            labels[i] = types[i].displayName;
        }
        labels[types.length] = "Light (Point)";

        new AlertDialog.Builder(ctx, android.R.style.Theme_DeviceDefault_Dialog_Alert)
                .setTitle("Add to Scene")
                .setItems(labels, (d, which) -> {
                    if (which < types.length) {
                        addPrimitive(types[which]);
                    } else {
                        engine.getLightingSystem().addLight(
                                LightingSystem.LightType.POINT,
                                "Point." + (engine.getLightingSystem().getLights().size() + 1),
                                new Vec3(2f, 4f, 2f),
                                new Vec3(0f, -1f, 0f),
                                new Vec3(1f, 0.92f, 0.80f),
                                1.5f
                        );
                        refresh();
                        listener.onOpenSceneTab();
                    }
                })
                .setNegativeButton("Cancel", null)
                .show();
    }

    private void addPrimitive(ObjectManager.PrimitiveType type) {
        SceneManager scene = engine.getSceneManager();
        int count = scene.getAllObjects().size() + 1;
        MaterialSystem.Material mat = engine.getMaterialSystem().duplicateMaterial(
                "mat_default", type.displayName + " Mat");
        SceneManager.SceneObject obj = scene.createMeshObject(
                type.displayName + "." + String.format("%02d", count),
                ObjectManager.createPrimitive(type),
                scene.getDefaultCollection().id
        );
        float offset = ((count - 1) % 4) * 2.4f - (count > 2 ? 1.2f : 0f);
        float yPos = (type == ObjectManager.PrimitiveType.PLANE || type == ObjectManager.PrimitiveType.CIRCLE) ? 0.02f : 1.0f;
        obj.transform.setPosition(offset, yPos, (count - 1) / 4 * 2.4f);
        obj.materialId = mat.id;
        scene.setSelectedObjectId(obj.id);

        engine.getHistoryManager().pushExecuted(new HistoryManager.Command() {
            @Override public String getLabel() { return "Add " + obj.name; }
            @Override public void execute() { scene.restoreObject(obj); }
            @Override public void undo() { scene.deleteObject(obj.id); }
        });
        refresh();
        listener.onSceneModified(true);
    }

    public void refresh() {
        listContainer.removeAllViews();
        SceneManager scene = engine.getSceneManager();
        String selectedId = scene.getSelectedObjectId();

        for (SceneManager.SceneCollection col : scene.getCollections()) {
            listContainer.addView(buildCollectionRow(col));
            if (!collectionExpanded) continue;
            for (SceneManager.SceneObject obj : scene.getObjectsInCollection(col.id)) {
                listContainer.addView(buildObjectRow(obj, obj.id.equals(selectedId)));
            }
        }

        listContainer.addView(UIManager.createDivider(ctx));
        listContainer.addView(UIManager.createSectionLabel(ctx, "Camera & Lights"));

        String camMode = engine.getCameraManager().getProjectionMode().name();
        listContainer.addView(buildSystemRow("Camera (" + camMode + ")", "CAM", listener::onOpenSceneTab));
        for (LightingSystem.Light light : engine.getLightingSystem().getLights()) {
            listContainer.addView(buildSystemRow(light.name, light.type.name(), listener::onOpenSceneTab));
        }
    }

    private View buildCollectionRow(SceneManager.SceneCollection col) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UIManager.dp(ctx, 4f), UIManager.dp(ctx, 6f), UIManager.dp(ctx, 4f), UIManager.dp(ctx, 6f));
        row.setBackground(UIManager.panelBackground(ctx, UIManager.COLOR_PANEL_ELEVATED, UIManager.COLOR_DIVIDER, 8f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UIManager.dp(ctx, 4f);
        row.setLayoutParams(lp);

        TextView label = new TextView(ctx);
        label.setText((collectionExpanded ? "▾ " : "▸ ") + col.name);
        label.setTextColor(UIManager.COLOR_TEXT_PRIMARY);
        label.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        label.setTypeface(Typeface.create("sans-serif-medium", Typeface.BOLD));
        label.setPadding(UIManager.dp(ctx, 4f), UIManager.dp(ctx, 4f), 0, UIManager.dp(ctx, 4f));
        label.setOnClickListener(v -> {
            collectionExpanded = !collectionExpanded;
            refresh();
        });
        row.addView(label, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView visBtn = UIManager.createChipButton(ctx, col.visible ? "HIDE" : "SHOW", !col.visible);
        visBtn.setMinHeight(UIManager.dp(ctx, 28f));
        visBtn.setMinWidth(UIManager.dp(ctx, 48f));
        visBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        visBtn.setOnClickListener(v -> {
            engine.getSceneManager().setCollectionVisible(col.id, !col.visible);
            refresh();
            listener.onSceneModified(true);
        });
        row.addView(visBtn);
        return row;
    }

    private View buildObjectRow(SceneManager.SceneObject obj, boolean selected) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UIManager.dp(ctx, 12f), UIManager.dp(ctx, 5f), UIManager.dp(ctx, 4f), UIManager.dp(ctx, 5f));
        row.setBackground(UIManager.panelBackground(ctx,
                selected ? UIManager.COLOR_ACCENT_BG : UIManager.COLOR_BTN_IDLE,
                selected ? UIManager.COLOR_ACCENT_AMBER : UIManager.COLOR_DIVIDER, 8f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UIManager.dp(ctx, 4f);
        lp.leftMargin = UIManager.dp(ctx, 6f);
        row.setLayoutParams(lp);

        TextView nameTv = new TextView(ctx);
        nameTv.setText("◇ " + obj.name);
        nameTv.setTextColor(selected ? UIManager.COLOR_ACCENT_AMBER : UIManager.COLOR_TEXT_PRIMARY);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 12f);
        nameTv.setAlpha(obj.visible ? 1.0f : 0.45f);
        nameTv.setPadding(0, UIManager.dp(ctx, 6f), 0, UIManager.dp(ctx, 6f));
        nameTv.setOnClickListener(v -> {
            engine.getSceneManager().setSelectedObjectId(obj.id);
            refresh();
            listener.onSceneModified(true);
        });
        row.addView(nameTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView eyeBtn = UIManager.createChipButton(ctx, obj.visible ? "ON" : "OFF", !obj.visible);
        eyeBtn.setMinHeight(UIManager.dp(ctx, 28f));
        eyeBtn.setMinWidth(UIManager.dp(ctx, 42f));
        eyeBtn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        eyeBtn.setOnClickListener(v -> {
            engine.getSceneManager().setObjectVisible(obj.id, !obj.visible);
            refresh();
            listener.onSceneModified(true);
        });
        row.addView(eyeBtn);
        return row;
    }

    private View buildSystemRow(String label, String kind, Runnable onClick) {
        LinearLayout row = new LinearLayout(ctx);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(UIManager.dp(ctx, 10f), UIManager.dp(ctx, 7f), UIManager.dp(ctx, 8f), UIManager.dp(ctx, 7f));
        row.setBackground(UIManager.panelBackground(ctx, UIManager.COLOR_PANEL_ELEVATED, UIManager.COLOR_DIVIDER, 8f));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin = UIManager.dp(ctx, 4f);
        row.setLayoutParams(lp);
        row.setOnClickListener(v -> onClick.run());

        TextView nameTv = new TextView(ctx);
        nameTv.setText(label);
        nameTv.setTextColor(UIManager.COLOR_TEXT_PRIMARY);
        nameTv.setTextSize(TypedValue.COMPLEX_UNIT_SP, 11.5f);
        row.addView(nameTv, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView badge = new TextView(ctx);
        badge.setText(kind);
        badge.setTextColor(UIManager.COLOR_TEXT_SECONDARY);
        badge.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.5f);
        row.addView(badge);
        return row;
    }
}
