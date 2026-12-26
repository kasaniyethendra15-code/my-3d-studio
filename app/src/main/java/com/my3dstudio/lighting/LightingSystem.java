package com.my3dstudio.lighting;

import com.my3dstudio.core.math.Vec3;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LightingSystem holds scene light descriptors (Sun, Point, Spot, Area).
 * M1 drives the studio key/fill lighting uniforms in RenderSystem.
 * Interactive light creation, properties panel, and shadow maps arrive in Milestone 5.
 */
public final class LightingSystem {
    public enum LightType {
        SUN,
        POINT,
        SPOT,
        AREA
    }

    public static final class Light {
        public final String id;
        public String name;
        public LightType type;
        public final Vec3 position;
        public final Vec3 direction;
        public final Vec3 color;
        public float intensity;
        public boolean castShadows;

        public Light(String id, String name, LightType type, Vec3 position, Vec3 direction, Vec3 color, float intensity) {
            this.id = id;
            this.name = name;
            this.type = type;
            this.position = position.copy();
            this.direction = direction.normalized();
            this.color = color.copy();
            this.intensity = intensity;
            this.castShadows = false;
        }
    }

    private final List<Light> lights = new ArrayList<>();
    private final Vec3 ambientSky = new Vec3(0.24f, 0.27f, 0.34f);
    private final Vec3 ambientGround = new Vec3(0.11f, 0.11f, 0.13f);
    private float ambientScale = 1.0f;

    public LightingSystem() {
        // Default neutral studio 2-light setup (Key Sun + Cool Rim/Fill)
        lights.add(new Light(
                "light_key",
                "Key Sun",
                LightType.SUN,
                new Vec3(6f, 9f, 7f),
                new Vec3(-0.55f, -0.75f, -0.60f),
                new Vec3(1.0f, 0.96f, 0.90f),
                2.2f
        ));
        lights.add(new Light(
                "light_fill",
                "Rim Fill",
                LightType.SUN,
                new Vec3(-6f, 4f, -6f),
                new Vec3(0.60f, -0.30f, 0.70f),
                new Vec3(0.62f, 0.76f, 1.0f),
                0.85f
        ));
    }

    public List<Light> getLights() {
        return Collections.unmodifiableList(lights);
    }

    public Light addLight(LightType type, String name, Vec3 position, Vec3 direction, Vec3 color, float intensity) {
        String id = "light_" + (lights.size() + 1) + "_" + System.nanoTime();
        Light l = new Light(id, name, type, position, direction, color, intensity);
        lights.add(l);
        return l;
    }

    public boolean removeLight(String id) {
        return lights.removeIf(l -> l.id.equals(id));
    }

    public Light getKeyLight() {
        return lights.isEmpty() ? null : lights.get(0);
    }

    public Light getFillLight() {
        return lights.size() < 2 ? null : lights.get(1);
    }

    public float getAmbientScale() {
        return ambientScale;
    }

    public void setAmbientScale(float scale) {
        if (Float.isFinite(scale)) {
            this.ambientScale = Math.max(0.0f, Math.min(3.0f, scale));
        }
    }

    public Vec3 getAmbientSky() {
        return ambientSky.scale(ambientScale);
    }

    public Vec3 getAmbientGround() {
        return ambientGround.scale(ambientScale);
    }
}
