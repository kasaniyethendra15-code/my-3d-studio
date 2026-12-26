package com.my3dstudio.camera;

import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Ray;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.core.math.Vec4;

/**
 * CameraManager manages the interactive viewport orbit camera, perspective/orthographic projections,
 * pan/zoom clamping, framing reset, and screen-to-world picking rays.
 */
public final class CameraManager {
    public enum ProjectionMode {
        PERSPECTIVE,
        ORTHOGRAPHIC
    }

    private static final float MIN_DISTANCE = 1.0f;
    private static final float MAX_DISTANCE = 120.0f;
    private static final float MIN_PITCH_DEG = -88.0f;
    private static final float MAX_PITCH_DEG = 88.0f;

    private static final float DEFAULT_YAW_DEG = 42.0f;
    private static final float DEFAULT_PITCH_DEG = 26.0f;
    private static final float DEFAULT_DISTANCE = 6.2f;
    private static final Vec3 DEFAULT_TARGET = new Vec3(0f, 1.0f, 0f);

    private ProjectionMode projectionMode = ProjectionMode.PERSPECTIVE;
    private float fovYDeg = 45.0f;
    private float nearClip = 0.05f;
    private float farClip = 300.0f;
    private float aspect = 16f / 9f;

    private float yawDeg = DEFAULT_YAW_DEG;
    private float pitchDeg = DEFAULT_PITCH_DEG;
    private float distance = DEFAULT_DISTANCE;
    private final Vec3 target = DEFAULT_TARGET.copy();

    private final Mat4 viewMatrix = Mat4.identity();
    private final Mat4 projectionMatrix = Mat4.identity();
    private final Mat4 viewProjectionMatrix = Mat4.identity();
    private boolean dirty = true;

    public ProjectionMode getProjectionMode() {
        return projectionMode;
    }

    public void setProjectionMode(ProjectionMode mode) {
        if (mode != null && mode != this.projectionMode) {
            this.projectionMode = mode;
            dirty = true;
        }
    }

    public ProjectionMode toggleProjectionMode() {
        projectionMode = (projectionMode == ProjectionMode.PERSPECTIVE)
                ? ProjectionMode.ORTHOGRAPHIC
                : ProjectionMode.PERSPECTIVE;
        dirty = true;
        return projectionMode;
    }

    public void setViewportSize(int width, int height) {
        if (width > 0 && height > 0) {
            aspect = (float) width / (float) height;
            dirty = true;
        }
    }

    public float getAspect() {
        return aspect;
    }

    public float getFovYDeg() {
        return fovYDeg;
    }

    public void setFovYDeg(float fovDeg) {
        if (!Float.isFinite(fovDeg)) {
            return;
        }
        float clamped = clamp(fovDeg, 15.0f, 110.0f);
        if (Math.abs(clamped - this.fovYDeg) > 1e-4f) {
            this.fovYDeg = clamped;
            dirty = true;
        }
    }

    public float getYawDeg() {
        return yawDeg;
    }

    public float getPitchDeg() {
        return pitchDeg;
    }

    public float getDistance() {
        return distance;
    }

    public Vec3 getTarget() {
        return target.copy();
    }

    public void orbit(float deltaYawDeg, float deltaPitchDeg) {
        yawDeg = normalizeAngle(yawDeg + deltaYawDeg);
        pitchDeg = clamp(pitchDeg + deltaPitchDeg, MIN_PITCH_DEG, MAX_PITCH_DEG);
        dirty = true;
    }

    public void zoom(float scaleFactor) {
        if (scaleFactor <= 0f || !Float.isFinite(scaleFactor)) {
            return;
        }
        distance = clamp(distance * scaleFactor, MIN_DISTANCE, MAX_DISTANCE);
        dirty = true;
    }

    public void pan(float deltaRightNormalized, float deltaUpNormalized) {
        Vec3 eye = getEyePosition();
        Vec3 forward = target.sub(eye).normalized();
        Vec3 right = forward.cross(new Vec3(0f, 1f, 0f)).normalized();
        if (right.lengthSq() < 1e-6f) {
            right = new Vec3(1f, 0f, 0f);
        }
        Vec3 up = right.cross(forward).normalized();
        float panScale = distance * 0.9f;
        target.set(
                target.addScaled(right, -deltaRightNormalized * panScale)
                      .addScaled(up, deltaUpNormalized * panScale)
        );
        dirty = true;
    }

    public void reset() {
        yawDeg = DEFAULT_YAW_DEG;
        pitchDeg = DEFAULT_PITCH_DEG;
        distance = DEFAULT_DISTANCE;
        target.set(DEFAULT_TARGET);
        dirty = true;
    }

    public Vec3 getEyePosition() {
        double yawRad = Math.toRadians(yawDeg);
        double pitchRad = Math.toRadians(pitchDeg);
        float cosPitch = (float) Math.cos(pitchRad);
        float x = target.x + distance * cosPitch * (float) Math.sin(yawRad);
        float y = target.y + distance * (float) Math.sin(pitchRad);
        float z = target.z + distance * cosPitch * (float) Math.cos(yawRad);
        return new Vec3(x, y, z);
    }

    private void rebuildIfDirty() {
        if (!dirty) {
            return;
        }
        Vec3 eye = getEyePosition();
        viewMatrix.set(Mat4.lookAt(eye, target, new Vec3(0f, 1f, 0f)));
        if (projectionMode == ProjectionMode.PERSPECTIVE) {
            projectionMatrix.set(Mat4.perspective(fovYDeg, aspect, nearClip, farClip));
        } else {
            float halfH = distance * (float) Math.tan(Math.toRadians(fovYDeg) * 0.5);
            float halfW = halfH * aspect;
            projectionMatrix.set(Mat4.ortho(-halfW, halfW, -halfH, halfH, -farClip, farClip));
        }
        Mat4.multiply(projectionMatrix, viewMatrix, viewProjectionMatrix);
        dirty = false;
    }

    public Mat4 getViewMatrix() {
        rebuildIfDirty();
        return viewMatrix;
    }

    public Mat4 getProjectionMatrix() {
        rebuildIfDirty();
        return projectionMatrix;
    }

    public Mat4 getViewProjectionMatrix() {
        rebuildIfDirty();
        return viewProjectionMatrix;
    }

    /**
     * Generates a world-space picking ray from screen pixel coordinates (origin top-left).
     */
    public Ray screenToWorldRay(float screenX, float screenY, float viewWidth, float viewHeight) {
        if (viewWidth <= 0f || viewHeight <= 0f) {
            return new Ray(getEyePosition(), new Vec3(0f, 0f, -1f));
        }
        float ndcX = (2f * screenX) / viewWidth - 1f;
        float ndcY = 1f - (2f * screenY) / viewHeight;

        Mat4 invVP = getViewProjectionMatrix().inverted();
        if (invVP == null) {
            return new Ray(getEyePosition(), target.sub(getEyePosition()).normalized());
        }
        Vec4 nearClipPt = invVP.transform(new Vec4(ndcX, ndcY, -1f, 1f));
        Vec4 farClipPt = invVP.transform(new Vec4(ndcX, ndcY, 1f, 1f));

        Vec3 nearWorld = new Vec3(nearClipPt.x / nearClipPt.w, nearClipPt.y / nearClipPt.w, nearClipPt.z / nearClipPt.w);
        Vec3 farWorld = new Vec3(farClipPt.x / farClipPt.w, farClipPt.y / farClipPt.w, farClipPt.z / farClipPt.w);
        return new Ray(nearWorld, farWorld.sub(nearWorld));
    }

    private static float clamp(float v, float lo, float hi) {
        return Math.max(lo, Math.min(hi, v));
    }

    private static float normalizeAngle(float deg) {
        float r = deg % 360f;
        if (r > 180f) r -= 360f;
        if (r < -180f) r += 360f;
        return r;
    }
}
