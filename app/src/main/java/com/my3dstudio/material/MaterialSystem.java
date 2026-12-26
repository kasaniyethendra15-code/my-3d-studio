package com.my3dstudio.material;

import com.my3dstudio.core.math.Vec3;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * MaterialSystem manages PBR metallic-roughness material definitions.
 * M1 activates baseColor, metallic, roughness, alpha, and emission on the viewport shader.
 * Full Material & Texture Studio UI + UV editing arrives in Milestone 5.
 */
public final class MaterialSystem {
    public static final class Material {
        public final String id;
        public String name;
        public final Vec3 baseColor;
        public float metallic;
        public float roughness;
        public float alpha;
        public final Vec3 emission;
        public float emissionStrength;
        public String albedoTextureId = TextureManager.TEX_NONE;

        public Material(String id, String name, Vec3 baseColor, float metallic, float roughness) {
            this.id = id;
            this.name = name;
            this.baseColor = baseColor.copy();
            this.metallic = clamp01(metallic);
            this.roughness = Math.max(0.04f, Math.min(1f, roughness));
            this.alpha = 1f;
            this.emission = new Vec3(0f, 0f, 0f);
            this.emissionStrength = 0f;
        }

        private static float clamp01(float v) {
            return Math.max(0f, Math.min(1f, v));
        }
    }

    private int nextMatId = 1;
    private final Map<String, Material> materials = new LinkedHashMap<>();
    private final Material defaultMaterial;

    public MaterialSystem() {
        defaultMaterial = new Material(
                "mat_default",
                "Studio Grey",
                new Vec3(0.72f, 0.74f, 0.78f),
                0.08f,
                0.42f
        );
        materials.put(defaultMaterial.id, defaultMaterial);
    }

    public Material getDefaultMaterial() {
        return defaultMaterial;
    }

    public Material getMaterial(String id) {
        Material m = materials.get(id);
        return m != null ? m : defaultMaterial;
    }

    public Material createMaterial(String name, Vec3 baseColor, float metallic, float roughness) {
        String id = "mat_" + (nextMatId++);
        Material m = new Material(id, name, baseColor, metallic, roughness);
        materials.put(id, m);
        return m;
    }

    public Material duplicateMaterial(String sourceId, String newName) {
        Material src = getMaterial(sourceId);
        Material copy = createMaterial(newName, src.baseColor, src.metallic, src.roughness);
        copy.alpha = src.alpha;
        copy.emission.set(src.emission);
        copy.emissionStrength = src.emissionStrength;
        copy.albedoTextureId = src.albedoTextureId;
        return copy;
    }

    public void register(Material mat) {
        materials.put(mat.id, mat);
    }

    public Map<String, Material> getAll() {
        return Collections.unmodifiableMap(materials);
    }
}
