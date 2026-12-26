package com.my3dstudio.input;

import android.content.Context;
import android.view.GestureDetector;
import android.view.MotionEvent;

import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.HistoryManager;
import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Ray;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.core.math.Vec4;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.scene.SceneManager;
import com.my3dstudio.sculpt.SculptingEngine;
import com.my3dstudio.transform.GizmoController;

/**
 * Multi-touch viewport gesture handler tuned specifically for Android phones:
 *  - Gizmo axis drag (when Move/Rotate/Scale tool is active and user touches X/Y/Z handle)
 *  - Sculpt brush dab/drag (when Sculpt mode is active and user drags over the selected mesh)
 *  - 1-finger drag: smooth camera orbit
 *  - 2-finger pinch/drag: zoom & pan
 *  - Single-tap: raycast object selection
 *  - Double-tap: reset camera framing
 */
public final class TouchInputManager {
    private static final float ORBIT_SENSITIVITY = 0.28f;
    private static final float MIN_PINCH_SPAN = 12.0f;

    public interface Listener {
        void onSingleTap(float x, float y, int viewWidth, int viewHeight);
        void onSceneChanged();
    }

    private final CoreEngine engine;
    private final CameraManager camera;
    private final Runnable requestRender;
    private final Listener listener;
    private final GestureDetector gestureDetector;

    private int lastViewWidth = 1;
    private int lastViewHeight = 1;
    private float lastX, lastY;
    private boolean orbiting = false;
    private boolean multiTouchActive = false;
    private float prevSpan = 0f, prevMidX = 0f, prevMidY = 0f;

    // Active gizmo drag state
    private boolean draggingGizmo = false;
    private GizmoController.Axis dragAxis = GizmoController.Axis.NONE;
    private float dragStartParam = 0f;
    private Vec3 dragStartPos, dragStartRot, dragStartScale;
    private float dragAccumDx = 0f;

    // Active sculpt drag state
    private boolean sculptingStroke = false;
    private MeshData preSculptMesh = null;
    private Vec3 lastSculptLocal = null;

    public TouchInputManager(Context context, CoreEngine engine, Runnable requestRender, Listener listener) {
        this.engine = engine;
        this.camera = engine.getCameraManager();
        this.requestRender = requestRender;
        this.listener = listener;
        this.gestureDetector = new GestureDetector(context, new GestureDetector.SimpleOnGestureListener() {
            @Override
            public boolean onSingleTapConfirmed(MotionEvent e) {
                if (TouchInputManager.this.listener != null && !draggingGizmo) {
                    TouchInputManager.this.listener.onSingleTap(
                            e.getX(), e.getY(), lastViewWidth, lastViewHeight);
                }
                return true;
            }

            @Override
            public boolean onDoubleTap(MotionEvent e) {
                camera.reset();
                requestRender.run();
                return true;
            }
        });
    }

    public boolean onTouchEvent(MotionEvent event, int viewWidth, int viewHeight) {
        lastViewWidth = Math.max(1, viewWidth);
        lastViewHeight = Math.max(1, viewHeight);
        gestureDetector.onTouchEvent(event);

        int action = event.getActionMasked();
        int pointers = event.getPointerCount();

        switch (action) {
            case MotionEvent.ACTION_DOWN:
                lastX = event.getX(0);
                lastY = event.getY(0);
                multiTouchActive = false;
                draggingGizmo = false;
                sculptingStroke = false;

                // 1. Check Sculpt mode brush stroke first
                if (engine.getSculptingEngine().isSculptMode() && tryBeginSculpt(lastX, lastY)) {
                    sculptingStroke = true;
                    orbiting = false;
                    return true;
                }
                // 2. Check active 3D Transform Gizmo handle
                if (tryBeginGizmoDrag(lastX, lastY)) {
                    draggingGizmo = true;
                    orbiting = false;
                    return true;
                }
                orbiting = true;
                return true;

            case MotionEvent.ACTION_POINTER_DOWN:
                if (pointers >= 2) {
                    finishActiveToolDrag();
                    orbiting = false;
                    multiTouchActive = true;
                    prevSpan = computeSpan(event);
                    prevMidX = (event.getX(0) + event.getX(1)) * 0.5f;
                    prevMidY = (event.getY(0) + event.getY(1)) * 0.5f;
                }
                return true;

            case MotionEvent.ACTION_MOVE:
                if (pointers >= 2 && multiTouchActive) {
                    float span = computeSpan(event);
                    float midX = (event.getX(0) + event.getX(1)) * 0.5f;
                    float midY = (event.getY(0) + event.getY(1)) * 0.5f;
                    if (prevSpan > MIN_PINCH_SPAN && span > MIN_PINCH_SPAN) {
                        camera.zoom(prevSpan / span);
                    }
                    float safeW = Math.max(1f, viewWidth);
                    float safeH = Math.max(1f, viewHeight);
                    camera.pan((midX - prevMidX) / safeW, (midY - prevMidY) / safeH);
                    prevSpan = span;
                    prevMidX = midX;
                    prevMidY = midY;
                    requestRender.run();
                } else if (pointers == 1 && sculptingStroke) {
                    float x = event.getX(0), y = event.getY(0);
                    applySculptDabAt(x, y);
                    lastX = x; lastY = y;
                } else if (pointers == 1 && draggingGizmo) {
                    float x = event.getX(0), y = event.getY(0);
                    updateGizmoDrag(x, y, x - lastX);
                    lastX = x; lastY = y;
                } else if (pointers == 1 && orbiting) {
                    float x = event.getX(0), y = event.getY(0);
                    camera.orbit(-(x - lastX) * ORBIT_SENSITIVITY, (y - lastY) * ORBIT_SENSITIVITY);
                    lastX = x; lastY = y;
                    requestRender.run();
                }
                return true;

            case MotionEvent.ACTION_POINTER_UP:
                if (pointers <= 2) {
                    multiTouchActive = false;
                    int remaining = (event.getActionIndex() == 0) ? 1 : 0;
                    if (remaining < pointers) {
                        lastX = event.getX(remaining);
                        lastY = event.getY(remaining);
                        orbiting = true;
                    }
                }
                return true;

            case MotionEvent.ACTION_UP:
            case MotionEvent.ACTION_CANCEL:
                finishActiveToolDrag();
                orbiting = false;
                multiTouchActive = false;
                return true;

            default:
                return false;
        }
    }

    private boolean tryBeginGizmoDrag(float x, float y) {
        SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
        GizmoController gizmo = engine.getGizmoController();
        if (sel == null || gizmo.getActiveTool() == GizmoController.Tool.SELECT) return false;

        Ray ray = camera.screenToWorldRay(x, y, lastViewWidth, lastViewHeight);
        Vec3 origin = sel.transform.getPosition();
        float dist = camera.getEyePosition().distanceTo(origin);
        float size = Math.max(1.2f, Math.min(4.5f, dist * 0.24f));

        GizmoController.Axis hit = gizmo.pickAxis(ray, origin, size);
        if (hit == GizmoController.Axis.NONE) return false;

        gizmo.setActiveAxis(hit);
        dragAxis = hit;
        dragStartPos = sel.transform.getPosition();
        dragStartRot = sel.transform.getRotationEulerDeg();
        dragStartScale = sel.transform.getScale();
        dragStartParam = GizmoController.projectRayOntoAxis(ray, origin, GizmoController.axisVector(hit));
        dragAccumDx = 0f;
        requestRender.run();
        return true;
    }

    private void updateGizmoDrag(float x, float y, float dx) {
        SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
        GizmoController gizmo = engine.getGizmoController();
        if (sel == null || dragAxis == GizmoController.Axis.NONE) return;

        GizmoController.Tool tool = gizmo.getActiveTool();
        Vec3 axisDir = GizmoController.axisVector(dragAxis);

        if (tool == GizmoController.Tool.MOVE) {
            Ray ray = camera.screenToWorldRay(x, y, lastViewWidth, lastViewHeight);
            float param = GizmoController.projectRayOntoAxis(ray, dragStartPos, axisDir);
            float delta = param - dragStartParam;
            sel.transform.setPosition(dragStartPos.addScaled(axisDir, delta));
        } else if (tool == GizmoController.Tool.ROTATE) {
            dragAccumDx += dx * 0.45f;
            float rx = dragStartRot.x + (dragAxis == GizmoController.Axis.X ? dragAccumDx : 0f);
            float ry = dragStartRot.y + (dragAxis == GizmoController.Axis.Y ? dragAccumDx : 0f);
            float rz = dragStartRot.z + (dragAxis == GizmoController.Axis.Z ? dragAccumDx : 0f);
            sel.transform.setRotationEulerDeg(rx, ry, rz);
        } else if (tool == GizmoController.Tool.SCALE) {
            dragAccumDx += dx * 0.008f;
            float factor = Math.max(0.1f, 1.0f + dragAccumDx);
            float sx = dragStartScale.x * (dragAxis == GizmoController.Axis.X ? factor : 1f);
            float sy = dragStartScale.y * (dragAxis == GizmoController.Axis.Y ? factor : 1f);
            float sz = dragStartScale.z * (dragAxis == GizmoController.Axis.Z ? factor : 1f);
            sel.transform.setScale(sx, sy, sz);
        }
        requestRender.run();
    }

    private boolean tryBeginSculpt(float x, float y) {
        SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
        if (sel == null || sel.mesh == null) return false;
        Ray ray = camera.screenToWorldRay(x, y, lastViewWidth, lastViewHeight);
        Vec3[] hit = intersectLocalAabb(sel, ray);
        if (hit == null) return false;
        preSculptMesh = sel.mesh;
        lastSculptLocal = hit[0];
        applySculptDabAt(x, y);
        return true;
    }

    private void applySculptDabAt(float x, float y) {
        SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
        if (sel == null || sel.mesh == null) return;
        Ray ray = camera.screenToWorldRay(x, y, lastViewWidth, lastViewHeight);
        Vec3[] hit = intersectLocalAabb(sel, ray);
        if (hit == null) return;

        Vec3 delta = (lastSculptLocal != null) ? hit[0].sub(lastSculptLocal) : new Vec3(0, 0, 0);
        lastSculptLocal = hit[0];
        SculptingEngine sculpt = engine.getSculptingEngine();
        MeshData next = sculpt.applyBrushDab(sel.mesh, hit[0], hit[1], delta);
        if (next != null && next != sel.mesh) {
            sel.setMesh(next);
            requestRender.run();
        }
    }

    private void finishActiveToolDrag() {
        SceneManager.SceneObject sel = engine.getSceneManager().getSelectedObject();
        if (draggingGizmo && sel != null) {
            final Vec3 oldP = dragStartPos, newP = sel.transform.getPosition();
            final Vec3 oldR = dragStartRot, newR = sel.transform.getRotationEulerDeg();
            final Vec3 oldS = dragStartScale, newS = sel.transform.getScale();
            engine.getHistoryManager().pushExecuted(new HistoryManager.Command() {
                @Override public String getLabel() { return "Transform " + sel.name; }
                @Override public void execute() {
                    sel.transform.setPosition(newP);
                    sel.transform.setRotationEulerDeg(newR.x, newR.y, newR.z);
                    sel.transform.setScale(newS.x, newS.y, newS.z);
                }
                @Override public void undo() {
                    sel.transform.setPosition(oldP);
                    sel.transform.setRotationEulerDeg(oldR.x, oldR.y, oldR.z);
                    sel.transform.setScale(oldS.x, oldS.y, oldS.z);
                }
            });
            engine.getGizmoController().setActiveAxis(GizmoController.Axis.NONE);
            draggingGizmo = false;
            if (listener != null) listener.onSceneChanged();
        }
        if (sculptingStroke && sel != null && preSculptMesh != null && sel.mesh != preSculptMesh) {
            final MeshData before = preSculptMesh;
            final MeshData after = sel.mesh;
            engine.getHistoryManager().pushExecuted(new HistoryManager.Command() {
                @Override public String getLabel() { return "Sculpt " + sel.name; }
                @Override public void execute() { sel.setMesh(after); }
                @Override public void undo() { sel.setMesh(before); }
            });
            if (listener != null) listener.onSceneChanged();
        }
        sculptingStroke = false;
        preSculptMesh = null;
        lastSculptLocal = null;
    }

    private static Vec3[] intersectLocalAabb(SceneManager.SceneObject obj, Ray worldRay) {
        Mat4 inv = obj.transform.computeWorldMatrix(null).inverted();
        if (inv == null) return null;
        Vec3 lo = inv.transformPoint(worldRay.origin);
        Vec4 d4 = inv.transform(new Vec4(worldRay.direction.x, worldRay.direction.y, worldRay.direction.z, 0f));
        Vec3 ld = new Vec3(d4.x, d4.y, d4.z);
        if (ld.lengthSq() < 1e-8f) return null;
        Ray localRay = new Ray(lo, ld);
        float t = obj.mesh.bounds.intersect(localRay);
        if (t < 0f) return null;
        Vec3 hit = localRay.pointAt(t);
        Vec3 center = obj.mesh.bounds.center();
        Vec3 n = hit.sub(center).normalized();
        if (n.lengthSq() < 1e-6f) n = new Vec3(0, 1, 0);
        return new Vec3[]{hit, n};
    }

    private static float computeSpan(MotionEvent e) {
        float dx = e.getX(0) - e.getX(1);
        float dy = e.getY(0) - e.getY(1);
        return (float) Math.sqrt(dx * dx + dy * dy);
    }
}
