package com.my3dstudio.core;

import com.my3dstudio.animation.AnimationEngine;
import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.lighting.LightingSystem;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.material.TextureManager;
import com.my3dstudio.mesh.MeshEditorEngine;
import com.my3dstudio.nodes.NodeGraph;
import com.my3dstudio.scene.SceneManager;
import com.my3dstudio.sculpt.SculptingEngine;
import com.my3dstudio.timeline.TimelineEngine;
import com.my3dstudio.transform.GizmoController;
import com.my3dstudio.viewport.ViewportManager;

/**
 * CoreEngine coordinates all MY 3D STUDIO subsystems, lifecycle state,
 * low-memory signals, undo/redo history, animation playback, textures, nodes, and runtime telemetry.
 */
public final class CoreEngine {
    public static final String APP_NAME = "MY 3D STUDIO";
    public static final String APP_TAGLINE = "CREATE WITHOUT LIMITS.";
    public static final String ENGINE_VERSION = "1.2.0";

    public static final class Stats {
        public volatile float fps = 0f;
        public volatile float frameTimeMs = 0f;
        public volatile int triangles = 0;
        public volatile int drawCalls = 0;
        public volatile String glRenderer = "Initializing...";
        public volatile String glVersion = "GLES 3.0";
    }

    private final SceneManager sceneManager;
    private final CameraManager cameraManager;
    private final ViewportManager viewportManager;
    private final MaterialSystem materialSystem;
    private final TextureManager textureManager;
    private final LightingSystem lightingSystem;
    private final GizmoController gizmoController;
    private final HistoryManager historyManager;
    private final MeshEditorEngine meshEditor;
    private final SculptingEngine sculptingEngine;
    private final AnimationEngine animationEngine;
    private final TimelineEngine timelineEngine;
    private final NodeGraph nodeGraph;
    private final Stats stats = new Stats();

    private volatile boolean initialized = false;
    private volatile boolean paused = false;
    private volatile boolean lowMemoryWarning = false;
    private volatile boolean shadowsEnabled = true;
    private volatile float renderScale = 1.0f;

    public CoreEngine() {
        this.sceneManager = new SceneManager();
        this.cameraManager = new CameraManager();
        this.viewportManager = new ViewportManager();
        this.materialSystem = new MaterialSystem();
        this.textureManager = new TextureManager();
        this.lightingSystem = new LightingSystem();
        this.gizmoController = new GizmoController();
        this.historyManager = new HistoryManager();
        this.meshEditor = new MeshEditorEngine();
        this.sculptingEngine = new SculptingEngine();
        this.animationEngine = new AnimationEngine();
        this.timelineEngine = new TimelineEngine();
        this.nodeGraph = NodeGraph.createDefaultPreset();
    }

    public synchronized void initializeDefaultScene() {
        if (initialized) {
            return;
        }
        sceneManager.createDefaultSceneCube();
        sceneManager.updateWorldMatrices();
        stats.triangles = sceneManager.getTotalVisibleTriangles();
        initialized = true;
    }

    public synchronized void resetToNewScene() {
        historyManager.clear();
        animationEngine.clearAll();
        timelineEngine.setPlaying(false);
        timelineEngine.setCurrentFrame(1);
        for (SceneManager.SceneObject obj : sceneManager.getAllObjects()) {
            sceneManager.deleteObject(obj.id);
        }
        sceneManager.createDefaultSceneCube();
        sceneManager.updateWorldMatrices();
        cameraManager.reset();
        gizmoController.setActiveTool(GizmoController.Tool.SELECT);
        sculptingEngine.setSculptMode(false);
        meshEditor.setMode(MeshEditorEngine.EditMode.OBJECT);
    }

    public SceneManager getSceneManager() { return sceneManager; }
    public CameraManager getCameraManager() { return cameraManager; }
    public ViewportManager getViewportManager() { return viewportManager; }
    public MaterialSystem getMaterialSystem() { return materialSystem; }
    public TextureManager getTextureManager() { return textureManager; }
    public LightingSystem getLightingSystem() { return lightingSystem; }
    public GizmoController getGizmoController() { return gizmoController; }
    public HistoryManager getHistoryManager() { return historyManager; }
    public MeshEditorEngine getMeshEditor() { return meshEditor; }
    public SculptingEngine getSculptingEngine() { return sculptingEngine; }
    public AnimationEngine getAnimationEngine() { return animationEngine; }
    public TimelineEngine getTimelineEngine() { return timelineEngine; }
    public NodeGraph getNodeGraph() { return nodeGraph; }
    public Stats getStats() { return stats; }

    public boolean isShadowsEnabled() { return shadowsEnabled; }
    public void setShadowsEnabled(boolean enabled) { this.shadowsEnabled = enabled; }

    public float getRenderScale() { return renderScale; }
    public void setRenderScale(float scale) {
        this.renderScale = Math.max(0.5f, Math.min(1.0f, scale));
    }

    public void onPause() { paused = true; timelineEngine.setPlaying(false); }
    public void onResume() { paused = false; }
    public boolean isPaused() { return paused; }

    public void onTrimMemory() { lowMemoryWarning = true; }
    public boolean consumeLowMemoryWarning() {
        if (lowMemoryWarning) {
            lowMemoryWarning = false;
            return true;
        }
        return false;
    }
}
