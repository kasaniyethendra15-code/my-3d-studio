package com.my3dstudio;

import android.app.Activity;
import android.app.ActivityManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ConfigurationInfo;
import android.content.res.Configuration;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.opengl.GLSurfaceView;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.HistoryManager;
import com.my3dstudio.core.math.Ray;
import com.my3dstudio.input.TouchInputManager;
import com.my3dstudio.io.GlbImporter;
import com.my3dstudio.io.ObjIO;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.material.TextureManager;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.render.RenderSystem;
import com.my3dstudio.scene.SceneManager;
import com.my3dstudio.storage.ProjectStorageEngine;
import com.my3dstudio.transform.GizmoController;
import com.my3dstudio.ui.NodeGraphCanvasView;
import com.my3dstudio.ui.OutlinerPanel;
import com.my3dstudio.ui.PropertiesPanel;
import com.my3dstudio.ui.TimelinePanel;
import com.my3dstudio.ui.UIManager;
import com.my3dstudio.viewport.ViewportManager;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Locale;

/**
 * MY 3D STUDIO — v1.2.0 Full Mobile 3D Creation Workspace.
 */
public final class MainActivity extends Activity {
    private static final int REQ_PICK_TEXTURE = 1001;
    private static final int REQ_IMPORT_OBJ = 1002;
    private static final int REQ_IMPORT_GLB = 1003;
    private static CoreEngine sharedEngine;

    private CoreEngine engine;
    private FrameLayout root;
    private GLSurfaceView glSurfaceView;
    private RenderSystem renderSystem;
    private TouchInputManager touchInput;

    private OutlinerPanel outlinerPanel;
    private PropertiesPanel propertiesPanel;
    private TimelinePanel timelinePanel;
    private boolean outlinerOpen = false;
    private boolean propertiesOpen = false;
    private boolean timelineOpen = false;

    private TextView telemetryView;
    private TextView undoBtn, redoBtn;
    private TextView selToolBtn, moveToolBtn, rotToolBtn, scaleToolBtn;
    private TextView outlinerBtn, propsBtn, timeBtn, projBtn, shadeBtn, gridBtn;

    private final Handler playbackHandler = new Handler(Looper.getMainLooper());
    private long lastTickNs = 0L;
    private final Runnable playbackTick = new Runnable() {
        @Override
        public void run() {
            if (engine == null || !engine.getTimelineEngine().isPlaying()) {
                return;
            }
            long now = System.nanoTime();
            float dt = (lastTickNs == 0L) ? 0.016f : Math.min(0.1f, (now - lastTickNs) / 1_000_000_000f);
            lastTickNs = now;
            if (engine.getTimelineEngine().advance(dt)) {
                int f = engine.getTimelineEngine().getCurrentFrame();
                engine.getAnimationEngine().evaluate(engine.getSceneManager(), f);
                engine.getAnimationEngine().evaluateCamera(engine.getCameraManager(), f);
                if (timelinePanel != null && timelineOpen) timelinePanel.refresh();
                if (glSurfaceView != null) glSurfaceView.requestRender();
            }
            playbackHandler.postDelayed(this, 16L);
        }
    };

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        requestWindowFeature(Window.FEATURE_NO_TITLE);

        if (sharedEngine == null) {
            sharedEngine = new CoreEngine();
            sharedEngine.initializeDefaultScene();
        }
        engine = sharedEngine;

        if (!supportsOpenGLES3()) {
            showUnsupportedGlesView();
            return;
        }

        root = new FrameLayout(this);
        root.setBackgroundColor(UIManager.COLOR_BG_CHARCOAL);
        int margin = UIManager.dp(this, 10f);

        // 1. Live OpenGL ES 3.0 Viewport
        glSurfaceView = new GLSurfaceView(this);
        glSurfaceView.setEGLContextClientVersion(3);
        glSurfaceView.setPreserveEGLContextOnPause(true);

        renderSystem = new RenderSystem(engine, stats -> runOnUiThread(() -> updateTelemetry(stats)));
        glSurfaceView.setRenderer(renderSystem);
        glSurfaceView.setRenderMode(GLSurfaceView.RENDERMODE_WHEN_DIRTY);

        touchInput = new TouchInputManager(this, engine, glSurfaceView::requestRender, new TouchInputManager.Listener() {
            @Override
            public void onSingleTap(float x, float y, int width, int height) {
                Ray ray = engine.getCameraManager().screenToWorldRay(x, y, width, height);
                SceneManager.SceneObject hit = engine.getSceneManager().pickObject(ray);
                engine.getSceneManager().setSelectedObjectId(hit != null ? hit.id : null);
                syncAllUI(true);
            }

            @Override
            public void onSceneChanged() {
                syncAllUI(true);
            }
        });
        glSurfaceView.setOnTouchListener((v, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_UP) v.performClick();
            return touchInput.onTouchEvent(event, v.getWidth(), v.getHeight());
        });
        root.addView(glSurfaceView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        // 2. Top Brand Header + Undo/Redo + Telemetry
        View header = UIManager.createBrandHeader(
                this, CoreEngine.APP_NAME, CoreEngine.APP_TAGLINE, "v1.2 • GLES 3.0");
        FrameLayout.LayoutParams headerLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.START);
        headerLp.setMargins(margin, margin, margin, margin);
        root.addView(header, headerLp);

        LinearLayout topRight = new LinearLayout(this);
        topRight.setOrientation(LinearLayout.HORIZONTAL);
        topRight.setGravity(Gravity.CENTER_VERTICAL);

        undoBtn = smallHeaderBtn("↶");
        undoBtn.setOnClickListener(v -> {
            if (engine.getHistoryManager().undo()) syncAllUI(true);
        });
        redoBtn = smallHeaderBtn("↷");
        redoBtn.setOnClickListener(v -> {
            if (engine.getHistoryManager().redo()) syncAllUI(true);
        });

        telemetryView = new TextView(this);
        telemetryView.setTextColor(UIManager.COLOR_TEXT_SECONDARY);
        telemetryView.setTextSize(TypedValue.COMPLEX_UNIT_SP, 9.8f);
        telemetryView.setPadding(UIManager.dp(this, 8f), UIManager.dp(this, 6f),
                UIManager.dp(this, 8f), UIManager.dp(this, 6f));
        telemetryView.setBackground(UIManager.panelBackground(
                this, UIManager.COLOR_PANEL_SURFACE, UIManager.COLOR_PANEL_BORDER, 9f));
        telemetryView.setText(formatTelemetry(engine.getStats()));

        topRight.addView(undoBtn);
        LinearLayout.LayoutParams rLp = new LinearLayout.LayoutParams(
                UIManager.dp(this, 36f), UIManager.dp(this, 34f));
        rLp.leftMargin = UIManager.dp(this, 4f);
        rLp.rightMargin = UIManager.dp(this, 6f);
        topRight.addView(redoBtn, rLp);
        topRight.addView(telemetryView);

        FrameLayout.LayoutParams trLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.TOP | Gravity.END);
        trLp.setMargins(margin, margin, margin, margin);
        root.addView(topRight, trLp);

        // 3. Left Floating Tool Rail (Select / Move / Rotate / Scale / +Add)
        LinearLayout rail = new LinearLayout(this);
        rail.setOrientation(LinearLayout.VERTICAL);
        rail.setBackground(UIManager.panelBackground(
                this, UIManager.COLOR_PANEL_SURFACE, UIManager.COLOR_PANEL_BORDER, 12f));
        int rp = UIManager.dp(this, 5f);
        rail.setPadding(rp, rp, rp, rp);

        selToolBtn = railBtn("SEL", () -> setGizmoTool(GizmoController.Tool.SELECT));
        moveToolBtn = railBtn("MOV", () -> setGizmoTool(GizmoController.Tool.MOVE));
        rotToolBtn = railBtn("ROT", () -> setGizmoTool(GizmoController.Tool.ROTATE));
        scaleToolBtn = railBtn("SCL", () -> setGizmoTool(GizmoController.Tool.SCALE));
        TextView addRailBtn = railBtn("+ADD", () -> outlinerPanel.showAddPrimitiveDialog());

        addVertical(rail, selToolBtn, false);
        addVertical(rail, moveToolBtn, true);
        addVertical(rail, rotToolBtn, true);
        addVertical(rail, scaleToolBtn, true);
        addVertical(rail, addRailBtn, true);

        FrameLayout.LayoutParams railLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.START | Gravity.CENTER_VERTICAL);
        railLp.setMargins(margin, 0, 0, 0);
        root.addView(rail, railLp);

        // 4. Outliner, Properties & Timeline Panels
        outlinerPanel = new OutlinerPanel(this, engine, new OutlinerPanel.Listener() {
            @Override public void onSceneModified(boolean requestRender) { syncAllUI(requestRender); }
            @Override public void onOpenSceneTab() {
                propertiesOpen = true;
                if (isPortrait()) outlinerOpen = false;
                propertiesPanel.setActiveTab(PropertiesPanel.Tab.SCENE);
                applyResponsivePanelLayouts();
                syncToggleChips();
            }
            @Override public void onCloseRequested() {
                outlinerOpen = false; applyResponsivePanelLayouts(); syncToggleChips();
            }
        });
        root.addView(outlinerPanel.getView());

        propertiesPanel = new PropertiesPanel(this, engine, new PropertiesPanel.Listener() {
            @Override public void onSceneModified(boolean requestRender) { syncAllUI(requestRender); }
            @Override public void onRequestPickTexture() { openDocumentPicker("image/*", REQ_PICK_TEXTURE); }
            @Override public void onRequestImportObj() { openDocumentPicker("*/*", REQ_IMPORT_OBJ); }
            @Override public void onRequestImportGlb() { openDocumentPicker("*/*", REQ_IMPORT_GLB); }
            @Override public void onRequestOpenNodeCanvas() { showNodeCanvasOverlay(); }
            @Override public void onRenderScaleChanged(float scale) { applyRenderScale(scale); }
            @Override public void onCloseRequested() {
                propertiesOpen = false; applyResponsivePanelLayouts(); syncToggleChips();
            }
        });
        root.addView(propertiesPanel.getView());

        timelinePanel = new TimelinePanel(this, engine, new TimelinePanel.Listener() {
            @Override public void onFrameChanged(int frame) { syncAllUI(true); }
            @Override public void onPlaybackToggled(boolean playing) {
                playbackHandler.removeCallbacks(playbackTick);
                if (playing) {
                    lastTickNs = 0L;
                    playbackHandler.post(playbackTick);
                }
            }
            @Override public void onCloseRequested() {
                timelineOpen = false;
                engine.getTimelineEngine().setPlaying(false);
                playbackHandler.removeCallbacks(playbackTick);
                applyResponsivePanelLayouts();
                syncToggleChips();
            }
        });
        root.addView(timelinePanel.getView());

        // 5. Bottom Workspace Quick Bar (100% real working controls)
        HorizontalScrollView bottomScroll = new HorizontalScrollView(this);
        bottomScroll.setHorizontalScrollBarEnabled(false);
        bottomScroll.setBackground(UIManager.panelBackground(
                this, UIManager.COLOR_PANEL_SURFACE, UIManager.COLOR_PANEL_BORDER, 13f));
        int barPad = UIManager.dp(this, 6f);
        bottomScroll.setPadding(barPad, barPad, barPad, barPad);

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);

        outlinerBtn = UIManager.createChipButton(this, "OUTLINER", outlinerOpen);
        outlinerBtn.setOnClickListener(v -> {
            outlinerOpen = !outlinerOpen;
            if (isPortrait() && outlinerOpen) propertiesOpen = false;
            outlinerPanel.refresh();
            applyResponsivePanelLayouts();
            syncToggleChips();
        });

        propsBtn = UIManager.createChipButton(this, "PROPS", propertiesOpen);
        propsBtn.setOnClickListener(v -> {
            propertiesOpen = !propertiesOpen;
            if (isPortrait() && propertiesOpen) outlinerOpen = false;
            propertiesPanel.refresh();
            applyResponsivePanelLayouts();
            syncToggleChips();
        });

        timeBtn = UIManager.createChipButton(this, "TIME", timelineOpen);
        timeBtn.setOnClickListener(v -> {
            timelineOpen = !timelineOpen;
            timelinePanel.refresh();
            applyResponsivePanelLayouts();
            syncToggleChips();
        });

        projBtn = UIManager.createChipButton(this, currentProjLabel(),
                engine.getCameraManager().getProjectionMode() == CameraManager.ProjectionMode.ORTHOGRAPHIC);
        projBtn.setOnClickListener(v -> {
            engine.getCameraManager().toggleProjectionMode();
            syncAllUI(true);
        });

        shadeBtn = UIManager.createChipButton(this, currentShadeLabel(),
                engine.getViewportManager().getShadingMode() != ViewportManager.ShadingMode.SOLID);
        shadeBtn.setOnClickListener(v -> {
            engine.getViewportManager().toggleShadingMode();
            syncAllUI(true);
        });

        gridBtn = UIManager.createChipButton(this, "GRID", engine.getViewportManager().isShowGrid());
        gridBtn.setOnClickListener(v -> {
            engine.getViewportManager().toggleGrid();
            syncAllUI(true);
        });

        TextView resetBtn = UIManager.createChipButton(this, "RESET", false);
        resetBtn.setOnClickListener(v -> {
            engine.getCameraManager().reset();
            glSurfaceView.requestRender();
        });

        addWithGap(bar, outlinerBtn, false);
        addWithGap(bar, propsBtn, true);
        addWithGap(bar, timeBtn, true);
        addWithGap(bar, projBtn, true);
        addWithGap(bar, shadeBtn, true);
        addWithGap(bar, gridBtn, true);
        addWithGap(bar, resetBtn, true);
        bottomScroll.addView(bar);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.WRAP_CONTENT, FrameLayout.LayoutParams.WRAP_CONTENT,
                Gravity.BOTTOM | Gravity.CENTER_HORIZONTAL);
        barLp.setMargins(margin, margin, margin, UIManager.dp(this, 10f));
        root.addView(bottomScroll, barLp);

        applyResponsivePanelLayouts();
        syncToggleChips();
        setContentView(root);
    }

    private void setGizmoTool(GizmoController.Tool tool) {
        engine.getSculptingEngine().setSculptMode(false);
        engine.getGizmoController().setActiveTool(tool);
        syncAllUI(true);
    }

    @Override
    public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (root != null) applyResponsivePanelLayouts();
    }

    private boolean isPortrait() {
        return getResources().getConfiguration().orientation != Configuration.ORIENTATION_LANDSCAPE;
    }

    private void applyResponsivePanelLayouts() {
        int margin = UIManager.dp(this, 10f);
        int topClearance = UIManager.dp(this, 64f);
        int barClearance = UIManager.dp(this, 64f);
        int timelineHeight = timelineOpen ? UIManager.dp(this, 96f) : 0;
        int bottomClearance = barClearance + timelineHeight;
        int screenH = getResources().getDisplayMetrics().heightPixels;
        boolean portrait = isPortrait();

        // Timeline strip
        View tView = timelinePanel.getView();
        tView.setVisibility(timelineOpen ? View.VISIBLE : View.GONE);
        FrameLayout.LayoutParams tLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.BOTTOM);
        tLp.setMargins(margin, 0, margin, barClearance);
        tView.setLayoutParams(tLp);

        // Outliner panel
        View oView = outlinerPanel.getView();
        oView.setVisibility(outlinerOpen ? View.VISIBLE : View.GONE);
        if (portrait) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, Math.round(screenH * 0.34f), Gravity.BOTTOM);
            lp.setMargins(margin, topClearance, margin, bottomClearance);
            oView.setLayoutParams(lp);
        } else {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    UIManager.dp(this, 240f), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.START | Gravity.TOP);
            lp.setMargins(UIManager.dp(this, 74f), topClearance, margin, bottomClearance);
            oView.setLayoutParams(lp);
        }

        // Properties panel
        View pView = propertiesPanel.getView();
        pView.setVisibility(propertiesOpen ? View.VISIBLE : View.GONE);
        if (portrait) {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    FrameLayout.LayoutParams.MATCH_PARENT, Math.round(screenH * 0.42f), Gravity.BOTTOM);
            lp.setMargins(margin, topClearance, margin, bottomClearance);
            pView.setLayoutParams(lp);
        } else {
            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(
                    UIManager.dp(this, 276f), FrameLayout.LayoutParams.MATCH_PARENT, Gravity.END | Gravity.TOP);
            lp.setMargins(margin, topClearance, margin, bottomClearance);
            pView.setLayoutParams(lp);
        }
    }

    private void syncAllUI(boolean requestRender) {
        if (outlinerPanel != null && outlinerOpen) outlinerPanel.refresh();
        if (propertiesPanel != null && propertiesOpen) propertiesPanel.refresh();
        if (timelinePanel != null && timelineOpen) timelinePanel.refresh();
        syncToggleChips();
        updateTelemetry(engine.getStats());
        if (requestRender && glSurfaceView != null) glSurfaceView.requestRender();
    }

    private void syncToggleChips() {
        GizmoController.Tool tool = engine.getGizmoController().getActiveTool();
        boolean sculpt = engine.getSculptingEngine().isSculptMode();
        if (selToolBtn != null) UIManager.styleChip(this, selToolBtn, !sculpt && tool == GizmoController.Tool.SELECT);
        if (moveToolBtn != null) UIManager.styleChip(this, moveToolBtn, !sculpt && tool == GizmoController.Tool.MOVE);
        if (rotToolBtn != null) UIManager.styleChip(this, rotToolBtn, !sculpt && tool == GizmoController.Tool.ROTATE);
        if (scaleToolBtn != null) UIManager.styleChip(this, scaleToolBtn, !sculpt && tool == GizmoController.Tool.SCALE);

        if (undoBtn != null) undoBtn.setAlpha(engine.getHistoryManager().canUndo() ? 1.0f : 0.4f);
        if (redoBtn != null) redoBtn.setAlpha(engine.getHistoryManager().canRedo() ? 1.0f : 0.4f);

        if (outlinerBtn != null) UIManager.styleChip(this, outlinerBtn, outlinerOpen);
        if (propsBtn != null) UIManager.styleChip(this, propsBtn, propertiesOpen);
        if (timeBtn != null) UIManager.styleChip(this, timeBtn, timelineOpen);
        if (projBtn != null) {
            projBtn.setText(currentProjLabel());
            UIManager.styleChip(this, projBtn,
                    engine.getCameraManager().getProjectionMode() == CameraManager.ProjectionMode.ORTHOGRAPHIC);
        }
        if (shadeBtn != null) {
            shadeBtn.setText(currentShadeLabel());
            UIManager.styleChip(this, shadeBtn,
                    engine.getViewportManager().getShadingMode() != ViewportManager.ShadingMode.SOLID);
        }
        if (gridBtn != null) UIManager.styleChip(this, gridBtn, engine.getViewportManager().isShowGrid());
    }

    private TextView smallHeaderBtn(String label) {
        TextView btn = UIManager.createChipButton(this, label, false);
        btn.setMinWidth(UIManager.dp(this, 36f));
        btn.setMinHeight(UIManager.dp(this, 34f));
        btn.setPadding(0, 0, 0, 0);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 15f);
        return btn;
    }

    private TextView railBtn(String label, Runnable onClick) {
        TextView btn = UIManager.createChipButton(this, label, false);
        btn.setMinWidth(UIManager.dp(this, 48f));
        btn.setMinHeight(UIManager.dp(this, 38f));
        int h = UIManager.dp(this, 6f);
        btn.setPadding(h, 0, h, 0);
        btn.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10f);
        btn.setOnClickListener(v -> onClick.run());
        return btn;
    }

    private void addVertical(LinearLayout col, View child, boolean gapTop) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (gapTop) lp.topMargin = UIManager.dp(this, 5f);
        col.addView(child, lp);
    }

    private void addWithGap(LinearLayout parent, View child, boolean gapLeft) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        if (gapLeft) lp.leftMargin = UIManager.dp(this, 5f);
        parent.addView(child, lp);
    }

    private String currentProjLabel() {
        return engine.getCameraManager().getProjectionMode() == CameraManager.ProjectionMode.PERSPECTIVE ? "PERSP" : "ORTHO";
    }

    private String currentShadeLabel() {
        switch (engine.getViewportManager().getShadingMode()) {
            case SOLID_WIRE: return "S+WIRE";
            case WIREFRAME: return "WIRE";
            default: return "SOLID";
        }
    }

    private void updateTelemetry(CoreEngine.Stats stats) {
        if (telemetryView != null) telemetryView.setText(formatTelemetry(stats));
    }

    private String formatTelemetry(CoreEngine.Stats stats) {
        return String.format(Locale.US, "%d tris • %.1f ms",
                engine.getSceneManager().getTotalVisibleTriangles(), stats.frameTimeMs);
    }

    private boolean supportsOpenGLES3() {
        ActivityManager am = (ActivityManager) getSystemService(Context.ACTIVITY_SERVICE);
        if (am == null) return false;
        ConfigurationInfo info = am.getDeviceConfigurationInfo();
        return info != null && info.reqGlEsVersion >= 0x30000;
    }

    private void showUnsupportedGlesView() {
        TextView msg = new TextView(this);
        msg.setBackgroundColor(UIManager.COLOR_BG_CHARCOAL);
        msg.setTextColor(UIManager.COLOR_TEXT_PRIMARY);
        msg.setGravity(Gravity.CENTER);
        msg.setPadding(UIManager.dp(this, 24f), UIManager.dp(this, 24f),
                UIManager.dp(this, 24f), UIManager.dp(this, 24f));
        msg.setText(CoreEngine.APP_NAME + "\n\nOpenGL ES 3.0 hardware support is required on this device.");
        setContentView(msg);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (engine != null) engine.onResume();
        if (glSurfaceView != null) { glSurfaceView.onResume(); glSurfaceView.requestRender(); }
    }

    @Override
    protected void onPause() {
        playbackHandler.removeCallbacks(playbackTick);
        // Silent autosave for crash/background recovery
        if (engine != null) {
            try {
                File f = new File(getFilesDir(), "autosave.m3ds");
                Files.write(f.toPath(), ProjectStorageEngine.serialize(engine).getBytes(StandardCharsets.UTF_8));
            } catch (Exception ignored) {}
        }
        if (glSurfaceView != null) glSurfaceView.onPause();
        if (engine != null) engine.onPause();
        super.onPause();
    }

    @Override
    public void onTrimMemory(int level) {
        super.onTrimMemory(level);
        if (engine != null) engine.onTrimMemory();
    }

    private void openDocumentPicker(String mimeType, int requestCode) {
        try {
            Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
            intent.addCategory(Intent.CATEGORY_OPENABLE);
            intent.setType(mimeType);
            startActivityForResult(intent, requestCode);
        } catch (Exception e) {
            Toast.makeText(this, "No file picker available: " + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void applyRenderScale(float scale) {
        if (glSurfaceView == null) return;
        if (scale >= 0.99f) {
            glSurfaceView.getHolder().setSizeFromLayout();
        } else {
            int w = Math.max(320, Math.round(glSurfaceView.getWidth() * scale));
            int h = Math.max(240, Math.round(glSurfaceView.getHeight() * scale));
            glSurfaceView.getHolder().setFixedSize(w, h);
        }
        glSurfaceView.requestRender();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (resultCode != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();

        if (requestCode == REQ_PICK_TEXTURE) {
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                Bitmap raw = BitmapFactory.decodeStream(is);
                if (raw == null) {
                    Toast.makeText(this, "Could not decode image", Toast.LENGTH_SHORT).show();
                    return;
                }
                // Cap texture dimensions at 512x512 for mid-range mobile VRAM safety
                int maxDim = 512;
                Bitmap scaled = raw;
                if (raw.getWidth() > maxDim || raw.getHeight() > maxDim) {
                    float f = (float) maxDim / Math.max(raw.getWidth(), raw.getHeight());
                    scaled = Bitmap.createScaledBitmap(raw,
                            Math.max(1, Math.round(raw.getWidth() * f)),
                            Math.max(1, Math.round(raw.getHeight() * f)), true);
                    raw.recycle();
                }
                int w = scaled.getWidth(), h = scaled.getHeight();
                int[] pixels = new int[w * h];
                scaled.getPixels(pixels, 0, w, 0, 0, w, h);
                scaled.recycle();

                TextureManager.TextureAsset asset = engine.getTextureManager().registerCustomImage(
                        "Custom Image", w, h, pixels);
                SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
                if (sel != null) {
                    MaterialSystem.Material mat = engine.getMaterialSystem().getMaterial(sel.materialId);
                    mat.albedoTextureId = asset.id;
                }
                syncAllUI(true);
                Toast.makeText(this, "Applied texture (" + w + "×" + h + ")", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "Texture load failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_IMPORT_OBJ) {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                String text = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                MeshData mesh = ObjIO.importObj(text);
                SceneManager scene = engine.getSceneManager();
                final SceneManager.SceneObject obj = scene.createMeshObject(
                        "Imported." + (scene.getAllObjects().size() + 1), mesh, scene.getDefaultCollection().id);
                obj.transform.setPosition(0f, 1.0f, 0f);
                scene.setSelectedObjectId(obj.id);
                engine.getHistoryManager().pushExecuted(new HistoryManager.Command() {
                    @Override public String getLabel() { return "Import " + obj.name; }
                    @Override public void execute() { scene.restoreObject(obj); }
                    @Override public void undo() { scene.deleteObject(obj.id); }
                });
                syncAllUI(true);
                Toast.makeText(this, "Imported OBJ (" + mesh.getTriangleCount() + " tris)", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "OBJ import failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        } else if (requestCode == REQ_IMPORT_GLB) {
            try (InputStream is = getContentResolver().openInputStream(uri);
                 ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                byte[] buf = new byte[4096];
                int n;
                while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
                GlbImporter.ImportedAsset asset = GlbImporter.importGlb(bos.toByteArray());
                MaterialSystem.Material mat = engine.getMaterialSystem().createMaterial(
                        asset.name + " Mat", asset.baseColor, asset.metallic, asset.roughness);
                SceneManager scene = engine.getSceneManager();
                final SceneManager.SceneObject obj = scene.createMeshObject(
                        asset.name, asset.mesh, scene.getDefaultCollection().id);
                obj.materialId = mat.id;
                obj.transform.setPosition(0f, 1.0f, 0f);
                scene.setSelectedObjectId(obj.id);
                engine.getHistoryManager().pushExecuted(new HistoryManager.Command() {
                    @Override public String getLabel() { return "Import " + obj.name; }
                    @Override public void execute() { scene.restoreObject(obj); }
                    @Override public void undo() { scene.deleteObject(obj.id); }
                });
                syncAllUI(true);
                Toast.makeText(this, "Imported GLB (" + asset.mesh.getTriangleCount() + " tris)", Toast.LENGTH_SHORT).show();
            } catch (Exception e) {
                Toast.makeText(this, "GLB import failed: " + e.getMessage(), Toast.LENGTH_SHORT).show();
            }
        }
    }

    private void showNodeCanvasOverlay() {
        FrameLayout overlay = new FrameLayout(this);
        NodeGraphCanvasView canvas = new NodeGraphCanvasView(this, engine.getNodeGraph(), () -> {
            if (propertiesPanel != null && propertiesOpen) propertiesPanel.refresh();
        });
        overlay.addView(canvas, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));

        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setBackground(UIManager.panelBackground(
                this, UIManager.COLOR_PANEL_SURFACE, UIManager.COLOR_PANEL_BORDER, 11f));
        int p = UIManager.dp(this, 8f);
        bar.setPadding(p, p, p, p);

        TextView title = new TextView(this);
        title.setText("GEOMETRY NODES  •  Drag node / pan / pinch  •  Tap toggles bypass");
        title.setTextColor(UIManager.COLOR_TEXT_PRIMARY);
        title.setTextSize(TypedValue.COMPLEX_UNIT_SP, 10.5f);
        bar.addView(title, new LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f));

        TextView evalBtn = UIManager.createChipButton(this, "EVALUATE", true);
        evalBtn.setMinHeight(UIManager.dp(this, 34f));
        evalBtn.setOnClickListener(v -> {
            MeshData generated = engine.getNodeGraph().evaluate();
            SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
            if (generated != null && sel != null) {
                final MeshData prev = sel.mesh;
                engine.getHistoryManager().execute(new HistoryManager.Command() {
                    @Override public String getLabel() { return "Evaluate Nodes"; }
                    @Override public void execute() { sel.setMesh(generated); }
                    @Override public void undo() { sel.setMesh(prev); }
                });
                syncAllUI(true);
                Toast.makeText(this, "Applied " + generated.getTriangleCount() + " tris", Toast.LENGTH_SHORT).show();
            }
        });
        bar.addView(evalBtn);

        TextView closeBtn = UIManager.createChipButton(this, "DONE", false);
        closeBtn.setMinHeight(UIManager.dp(this, 34f));
        LinearLayout.LayoutParams cLp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT);
        cLp.leftMargin = UIManager.dp(this, 6f);
        closeBtn.setOnClickListener(v -> root.removeView(overlay));
        bar.addView(closeBtn, cLp);

        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.WRAP_CONTENT, Gravity.TOP);
        int m = UIManager.dp(this, 10f);
        barLp.setMargins(m, m, m, 0);
        overlay.addView(bar, barLp);

        root.addView(overlay, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
    }

    @Override
    protected void onDestroy() {
        playbackHandler.removeCallbacks(playbackTick);
        if (glSurfaceView != null && renderSystem != null) {
            glSurfaceView.queueEvent(renderSystem::dispose);
        }
        super.onDestroy();
    }
}
