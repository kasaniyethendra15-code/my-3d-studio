package com.my3dstudio.render;

import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Ray;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.core.math.Vec4;
import com.my3dstudio.lighting.LightingSystem;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.scene.SceneManager;

/**
 * Final Offline Raytraced Renderer (distinct from real-time OpenGL ES viewport preview).
 * Produces clean ARGB pixel buffers with hard raytraced shadows against the active scene,
 * PBR shading (key + fill + hemisphere bounce), filmic tone mapping, and sRGB gamma.
 */
public final class OfflineRenderer {
    private OfflineRenderer() {}

    public static int[] renderScene(CoreEngine engine, int width, int height) {
        int[] pixels = new int[width * height];
        SceneManager scene = engine.getSceneManager();
        CameraManager cam = engine.getCameraManager();
        LightingSystem lighting = engine.getLightingSystem();
        MaterialSystem materials = engine.getMaterialSystem();
        scene.updateWorldMatrices();

        LightingSystem.Light key = lighting.getKeyLight();
        LightingSystem.Light fill = lighting.getFillLight();
        Vec3 keyL = (key != null) ? key.direction.scale(-1f).normalized() : new Vec3(0.5f, 0.8f, 0.5f).normalized();
        Vec3 fillL = (fill != null) ? fill.direction.scale(-1f).normalized() : new Vec3(-0.6f, 0.4f, -0.5f).normalized();
        Vec3 sky = lighting.getAmbientSky();
        Vec3 ground = lighting.getAmbientGround();

        float prevAspect = cam.getAspect();
        cam.setViewportSize(width, height);
        Vec3 eye = cam.getEyePosition();

        for (int py = 0; py < height; py++) {
            float v = 1f - (float) py / Math.max(1, height - 1);
            for (int px = 0; px < width; px++) {
                Ray ray = cam.screenToWorldRay(px + 0.5f, py + 0.5f, width, height);
                Hit hit = traceScene(scene, ray, Float.POSITIVE_INFINITY);

                float r, g, b;
                if (hit == null) {
                    // Ground plane shadow check at y = 0
                    if (ray.direction.y < -1e-4f) {
                        float tGround = -ray.origin.y / ray.direction.y;
                        if (tGround > 0f && tGround < 45f) {
                            Vec3 gp = ray.pointAt(tGround);
                            Ray shadowRay = new Ray(gp.addScaled(new Vec3(0, 1, 0), 0.01f), keyL);
                            boolean inShadow = traceScene(scene, shadowRay, 40f) != null;
                            float fade = 1f - Math.min(1f, (float) Math.sqrt(gp.x * gp.x + gp.z * gp.z) / 35f);
                            float shade = inShadow ? 0.35f : 1.0f;
                            float base = 0.085f + 0.045f * fade;
                            r = base * shade; g = (base + 0.006f) * shade; b = (base + 0.016f) * shade;
                        } else {
                            float[] bg = evalBg(v); r = bg[0]; g = bg[1]; b = bg[2];
                        }
                    } else {
                        float[] bg = evalBg(v); r = bg[0]; g = bg[1]; b = bg[2];
                    }
                } else {
                    MaterialSystem.Material mat = materials.getMaterial(hit.obj.materialId);
                    Vec3 N = hit.normal;
                    Vec3 V = eye.sub(hit.point).normalized();

                    // Shadow ray toward key sun
                    Ray sRay = new Ray(hit.point.addScaled(N, 0.015f), keyL);
                    float shadow = (traceScene(scene, sRay, 40f) != null) ? 0.18f : 1.0f;

                    float ndlKey = Math.max(0f, N.dot(keyL));
                    float ndlFill = Math.max(0f, N.dot(fillL));
                    Vec3 H = V.add(keyL).normalized();
                    float specPow = Math.max(4f, (1f - mat.roughness) * 96f);
                    float spec = (float) Math.pow(Math.max(0.0001f, N.dot(H)), specPow) * (0.2f + mat.metallic * 0.8f);
                    float hemi = N.y * 0.5f + 0.5f;

                    Vec3 keyCol = (key != null) ? key.color.scale(key.intensity * shadow) : new Vec3(1, 1, 1);
                    Vec3 fillCol = (fill != null) ? fill.color.scale(fill.intensity) : new Vec3(0.5f, 0.6f, 0.8f);
                    Vec3 amb = new Vec3(
                            ground.x + (sky.x - ground.x) * hemi,
                            ground.y + (sky.y - ground.y) * hemi,
                            ground.z + (sky.z - ground.z) * hemi
                    );

                    float diffScale = (1f - mat.metallic * 0.65f);
                    r = mat.baseColor.x * (amb.x + keyCol.x * ndlKey * 0.45f * diffScale + fillCol.x * ndlFill * 0.35f * diffScale)
                            + keyCol.x * spec * 0.35f + mat.emission.x * mat.emissionStrength;
                    g = mat.baseColor.y * (amb.y + keyCol.y * ndlKey * 0.45f * diffScale + fillCol.y * ndlFill * 0.35f * diffScale)
                            + keyCol.y * spec * 0.35f + mat.emission.y * mat.emissionStrength;
                    b = mat.baseColor.z * (amb.z + keyCol.z * ndlKey * 0.45f * diffScale + fillCol.z * ndlFill * 0.35f * diffScale)
                            + keyCol.z * spec * 0.35f + mat.emission.z * mat.emissionStrength;

                    for (LightingSystem.Light l : lighting.getLights()) {
                        if (l.type != LightingSystem.LightType.SUN) {
                            Vec3 toL = l.position.sub(hit.point);
                            float dist = Math.max(0.25f, toL.length());
                            Vec3 pL = toL.scale(1f / dist);
                            float ndlP = Math.max(0f, N.dot(pL));
                            float atten = (12.0f / (1f + dist * dist)) * l.intensity * ndlP * 0.4f * diffScale;
                            r += mat.baseColor.x * l.color.x * atten;
                            g += mat.baseColor.y * l.color.y * atten;
                            b += mat.baseColor.z * l.color.z * atten;
                        }
                    }

                    // Soft filmic tone map + gamma
                    r = (float) Math.pow(Math.max(0.0001f, r / (r + 1f)), 1.0 / 2.2);
                    g = (float) Math.pow(Math.max(0.0001f, g / (g + 1f)), 1.0 / 2.2);
                    b = (float) Math.pow(Math.max(0.0001f, b / (b + 1f)), 1.0 / 2.2);
                }

                int ir = Math.max(0, Math.min(255, Math.round(r * 255f)));
                int ig = Math.max(0, Math.min(255, Math.round(g * 255f)));
                int ib = Math.max(0, Math.min(255, Math.round(b * 255f)));
                pixels[py * width + px] = (0xFF << 24) | (ir << 16) | (ig << 8) | ib;
            }
        }
        cam.setViewportSize(Math.round(prevAspect * 1000f), 1000);
        return pixels;
    }

    private static float[] evalBg(float v) {
        float r = 0.075f + 0.045f * v;
        float g = 0.082f + 0.048f * v;
        float b = 0.098f + 0.056f * v;
        return new float[]{r, g, b};
    }

    private static final class Hit {
        final SceneManager.SceneObject obj;
        final float dist;
        final Vec3 point;
        final Vec3 normal;

        Hit(SceneManager.SceneObject obj, float dist, Vec3 point, Vec3 normal) {
            this.obj = obj;
            this.dist = dist;
            this.point = point;
            this.normal = normal;
        }
    }

    private static Hit traceScene(SceneManager scene, Ray ray, float maxDist) {
        Hit best = null;
        float bestT = maxDist;
        for (SceneManager.SceneObject obj : scene.getAllObjects()) {
            if (!scene.isEffectivelyVisible(obj) || obj.mesh == null) continue;
            Mat4 world = obj.transform.getCachedWorldMatrix();
            Mat4 inv = world.inverted();
            if (inv == null) continue;

            Vec3 lo = inv.transformPoint(ray.origin);
            Vec4 ld4 = inv.transform(new Vec4(ray.direction.x, ray.direction.y, ray.direction.z, 0f));
            Vec3 ld = new Vec3(ld4.x, ld4.y, ld4.z).normalized();
            Ray localRay = new Ray(lo, ld);

            if (obj.mesh.bounds.intersect(localRay) < 0f) continue;

            float[] pos = obj.mesh.positions;
            int[] idx = obj.mesh.indices;
            for (int t = 0; t < obj.mesh.getTriangleCount(); t++) {
                int i0 = idx[t * 3], i1 = idx[t * 3 + 1], i2 = idx[t * 3 + 2];
                Vec3 v0 = new Vec3(pos[i0 * 3], pos[i0 * 3 + 1], pos[i0 * 3 + 2]);
                Vec3 v1 = new Vec3(pos[i1 * 3], pos[i1 * 3 + 1], pos[i1 * 3 + 2]);
                Vec3 v2 = new Vec3(pos[i2 * 3], pos[i2 * 3 + 1], pos[i2 * 3 + 2]);
                float hitLocal = mollerTrumbore(localRay, v0, v1, v2);
                if (hitLocal > 1e-4f) {
                    Vec3 wp = world.transformPoint(localRay.pointAt(hitLocal));
                    float wd = ray.origin.distanceTo(wp);
                    if (wd < bestT) {
                        Vec3 ln = v1.sub(v0).cross(v2.sub(v0)).normalized();
                        float[] nm = world.normalMatrix3();
                        Vec3 wn = new Vec3(
                                nm[0] * ln.x + nm[3] * ln.y + nm[6] * ln.z,
                                nm[1] * ln.x + nm[4] * ln.y + nm[7] * ln.z,
                                nm[2] * ln.x + nm[5] * ln.y + nm[8] * ln.z
                        ).normalized();
                        if (wn.dot(ray.direction) > 0f) wn = wn.scale(-1f);
                        bestT = wd;
                        best = new Hit(obj, wd, wp, wn);
                    }
                }
            }
        }
        return best;
    }

    private static float mollerTrumbore(Ray ray, Vec3 v0, Vec3 v1, Vec3 v2) {
        Vec3 e1 = v1.sub(v0);
        Vec3 e2 = v2.sub(v0);
        Vec3 h = ray.direction.cross(e2);
        float a = e1.dot(h);
        if (Math.abs(a) < 1e-6f) return -1f;
        float f = 1f / a;
        Vec3 s = ray.origin.sub(v0);
        float u = f * s.dot(h);
        if (u < 0f || u > 1f) return -1f;
        Vec3 q = s.cross(e1);
        float v = f * ray.direction.dot(q);
        if (v < 0f || u + v > 1f) return -1f;
        float t = f * e2.dot(q);
        return t > 1e-4f ? t : -1f;
    }
}
