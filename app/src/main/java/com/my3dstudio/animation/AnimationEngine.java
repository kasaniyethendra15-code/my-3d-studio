package com.my3dstudio.animation;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.scene.SceneManager;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Real AnimationEngine storing per-object TRS keyframes and evaluating
 * CONSTANT, LINEAR, and smooth Hermite/Bezier-style interpolation at any frame.
 */
public final class AnimationEngine implements AnimationSystem {
    public static final class Keyframe {
        public final int frame;
        public final Vec3 position;
        public final Vec3 rotationDeg;
        public final Vec3 scale;
        public Interpolation interpolation;

        public Keyframe(int frame, Vec3 position, Vec3 rotationDeg, Vec3 scale, Interpolation interpolation) {
            this.frame = frame;
            this.position = position.copy();
            this.rotationDeg = rotationDeg.copy();
            this.scale = scale.copy();
            this.interpolation = interpolation != null ? interpolation : Interpolation.BEZIER;
        }
    }

    public static final class CameraKeyframe {
        public final int frame;
        public final float yawDeg;
        public final float pitchDeg;
        public final float distance;
        public final float fovDeg;
        public Interpolation interpolation;

        public CameraKeyframe(int frame, float yawDeg, float pitchDeg, float distance, float fovDeg, Interpolation interp) {
            this.frame = frame;
            this.yawDeg = yawDeg;
            this.pitchDeg = pitchDeg;
            this.distance = distance;
            this.fovDeg = fovDeg;
            this.interpolation = interp != null ? interp : Interpolation.BEZIER;
        }
    }

    private final Map<String, List<Keyframe>> tracks = new LinkedHashMap<>();
    private final List<CameraKeyframe> cameraTrack = new ArrayList<>();
    private Interpolation defaultInterpolation = Interpolation.BEZIER;

    public Interpolation getDefaultInterpolation() {
        return defaultInterpolation;
    }

    public void setDefaultInterpolation(Interpolation interp) {
        if (interp != null) this.defaultInterpolation = interp;
    }

    public void insertKeyframe(SceneManager.SceneObject obj, int frame) {
        if (obj == null) return;
        List<Keyframe> list = tracks.computeIfAbsent(obj.id, k -> new ArrayList<>());
        list.removeIf(k -> k.frame == frame);
        list.add(new Keyframe(
                frame,
                obj.transform.getPosition(),
                obj.transform.getRotationEulerDeg(),
                obj.transform.getScale(),
                defaultInterpolation
        ));
        list.sort(Comparator.comparingInt(k -> k.frame));
    }

    public boolean deleteKeyframe(String objectId, int frame) {
        List<Keyframe> list = tracks.get(objectId);
        if (list == null) return false;
        boolean removed = list.removeIf(k -> k.frame == frame);
        if (list.isEmpty()) tracks.remove(objectId);
        return removed;
    }

    public void insertCameraKeyframe(com.my3dstudio.camera.CameraManager cam, int frame) {
        if (cam == null) return;
        cameraTrack.removeIf(k -> k.frame == frame);
        cameraTrack.add(new CameraKeyframe(
                frame, cam.getYawDeg(), cam.getPitchDeg(), cam.getDistance(), cam.getFovYDeg(), defaultInterpolation));
        cameraTrack.sort(Comparator.comparingInt(k -> k.frame));
    }

    public boolean deleteCameraKeyframe(int frame) {
        return cameraTrack.removeIf(k -> k.frame == frame);
    }

    public int getCameraKeyframeCount() {
        return cameraTrack.size();
    }

    public List<Keyframe> getKeyframes(String objectId) {
        List<Keyframe> list = tracks.get(objectId);
        return list == null ? Collections.emptyList() : Collections.unmodifiableList(list);
    }

    public int getTotalKeyframeCount() {
        int sum = cameraTrack.size();
        for (List<Keyframe> list : tracks.values()) sum += list.size();
        return sum;
    }

    public void clearAll() {
        tracks.clear();
        cameraTrack.clear();
    }

    public void evaluateCamera(com.my3dstudio.camera.CameraManager cam, float frame) {
        if (cam == null || cameraTrack.isEmpty()) return;
        CameraKeyframe first = cameraTrack.get(0);
        CameraKeyframe last = cameraTrack.get(cameraTrack.size() - 1);
        if (frame <= first.frame) {
            applyCamKeyframe(cam, first);
            return;
        }
        if (frame >= last.frame) {
            applyCamKeyframe(cam, last);
            return;
        }
        for (int i = 0; i < cameraTrack.size() - 1; i++) {
            CameraKeyframe a = cameraTrack.get(i);
            CameraKeyframe b = cameraTrack.get(i + 1);
            if (frame >= a.frame && frame <= b.frame) {
                float t = (frame - a.frame) / Math.max(1e-4f, b.frame - a.frame);
                float u = shapeInterpolation(t, a.interpolation);
                cam.reset();
                float dy = a.yawDeg + (b.yawDeg - a.yawDeg) * u - cam.getYawDeg();
                float dp = a.pitchDeg + (b.pitchDeg - a.pitchDeg) * u - cam.getPitchDeg();
                cam.orbit(dy, dp);
                float targetDist = a.distance + (b.distance - a.distance) * u;
                cam.zoom(targetDist / Math.max(0.01f, cam.getDistance()));
                cam.setFovYDeg(a.fovDeg + (b.fovDeg - a.fovDeg) * u);
                break;
            }
        }
    }

    private static void applyCamKeyframe(com.my3dstudio.camera.CameraManager cam, CameraKeyframe k) {
        cam.reset();
        cam.orbit(k.yawDeg - cam.getYawDeg(), k.pitchDeg - cam.getPitchDeg());
        cam.zoom(k.distance / Math.max(0.01f, cam.getDistance()));
        cam.setFovYDeg(k.fovDeg);
    }

    /**
     * Evaluates all object animation tracks at fractional or integer frame {@code frame}.
     */
    public void evaluate(SceneManager scene, float frame) {
        for (Map.Entry<String, List<Keyframe>> entry : tracks.entrySet()) {
            SceneManager.SceneObject obj = scene.getObject(entry.getKey());
            List<Keyframe> keys = entry.getValue();
            if (obj == null || keys.isEmpty()) continue;

            if (frame <= keys.get(0).frame) {
                applyKeyframe(obj, keys.get(0));
            } else if (frame >= keys.get(keys.size() - 1).frame) {
                applyKeyframe(obj, keys.get(keys.size() - 1));
            } else {
                for (int i = 0; i < keys.size() - 1; i++) {
                    Keyframe a = keys.get(i);
                    Keyframe b = keys.get(i + 1);
                    if (frame >= a.frame && frame <= b.frame) {
                        float t = (frame - a.frame) / Math.max(1e-4f, b.frame - a.frame);
                        float u = shapeInterpolation(t, a.interpolation);
                        obj.transform.setPosition(lerp(a.position, b.position, u));
                        Vec3 r = lerp(a.rotationDeg, b.rotationDeg, u);
                        obj.transform.setRotationEulerDeg(r.x, r.y, r.z);
                        Vec3 s = lerp(a.scale, b.scale, u);
                        obj.transform.setScale(s.x, s.y, s.z);
                        break;
                    }
                }
            }
        }
    }

    private static float shapeInterpolation(float t, Interpolation mode) {
        t = Math.max(0f, Math.min(1f, t));
        switch (mode) {
            case CONSTANT:
                return 0f;
            case LINEAR:
                return t;
            case BEZIER:
            default:
                // Smooth cubic ease-in-out Hermite curve
                return t * t * (3f - 2f * t);
        }
    }

    private static void applyKeyframe(SceneManager.SceneObject obj, Keyframe k) {
        obj.transform.setPosition(k.position);
        obj.transform.setRotationEulerDeg(k.rotationDeg.x, k.rotationDeg.y, k.rotationDeg.z);
        obj.transform.setScale(k.scale.x, k.scale.y, k.scale.z);
    }

    private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return new Vec3(
                a.x + (b.x - a.x) * t,
                a.y + (b.y - a.y) * t,
                a.z + (b.z - a.z) * t
        );
    }
}
