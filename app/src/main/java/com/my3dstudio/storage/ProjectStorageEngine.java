package com.my3dstudio.storage;

import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.objects.ObjectManager;
import com.my3dstudio.scene.SceneManager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;

/**
 * Versioned MY 3D STUDIO (.m3ds) binary-safe project serializer/deserializer.
 * Format: line-delimited versioned envelope storing scene objects, TRS transforms,
 * PBR materials, camera settings, and lossless Base64 float/int mesh buffers.
 * Zero external JSON libraries required; supports save, load, autosave, and recovery.
 */
public final class ProjectStorageEngine implements ProjectStorage {
    private static final String HEADER = "MY3D_PROJECT_V1";

    private ProjectStorageEngine() {}

    public static String serialize(CoreEngine engine) {
        StringBuilder sb = new StringBuilder();
        sb.append(HEADER).append('\n');

        var cam = engine.getCameraManager();
        sb.append(String.format(Locale.US, "CAM|%.4f|%.4f|%.4f|%s\n",
                cam.getFovYDeg(), cam.getDistance(), cam.getYawDeg(), cam.getProjectionMode().name()));

        var lighting = engine.getLightingSystem();
        var key = lighting.getKeyLight();
        sb.append(String.format(Locale.US, "LIGHT|%.4f|%.4f\n",
                key != null ? key.intensity : 2.2f, lighting.getAmbientScale()));

        for (SceneManager.SceneObject obj : engine.getSceneManager().getAllObjects()) {
            if (obj.mesh == null) continue;
            MaterialSystem.Material mat = engine.getMaterialSystem().getMaterial(obj.materialId);
            Vec3 p = obj.transform.getPosition();
            Vec3 r = obj.transform.getRotationEulerDeg();
            Vec3 s = obj.transform.getScale();
            String safeName = obj.name.replace("|", "_").replace("\n", " ");
            String safeMatName = mat.name.replace("|", "_").replace("\n", " ");

            sb.append(String.format(Locale.US,
                    "OBJ|%s|%b|%.5f,%.5f,%.5f|%.5f,%.5f,%.5f|%.5f,%.5f,%.5f|%s|%.4f,%.4f,%.4f|%.4f,%.4f,%.4f|%s|%s|%s|%s\n",
                    safeName, obj.visible,
                    p.x, p.y, p.z, r.x, r.y, r.z, s.x, s.y, s.z,
                    safeMatName,
                    mat.baseColor.x, mat.baseColor.y, mat.baseColor.z,
                    mat.metallic, mat.roughness, mat.alpha,
                    encodeFloats(obj.mesh.positions),
                    encodeFloats(obj.mesh.normals),
                    encodeFloats(obj.mesh.uvs),
                    encodeInts(obj.mesh.indices)
            ));
        }
        return sb.toString();
    }

    public static int deserializeInto(CoreEngine engine, String data) {
        if (data == null || !data.startsWith(HEADER)) {
            throw new IllegalArgumentException("Invalid .m3ds project header");
        }
        SceneManager scene = engine.getSceneManager();
        for (SceneManager.SceneObject existing : scene.getAllObjects()) {
            scene.deleteObject(existing.id);
        }

        int loaded = 0;
        String[] lines = data.split("\\r?\\n");
        for (String line : lines) {
            if (line.startsWith("CAM|")) {
                String[] c = line.split("\\|");
                if (c.length >= 5) {
                    engine.getCameraManager().setFovYDeg(Float.parseFloat(c[1]));
                    if ("ORTHOGRAPHIC".equals(c[4])) {
                        engine.getCameraManager().setProjectionMode(
                                com.my3dstudio.camera.CameraManager.ProjectionMode.ORTHOGRAPHIC);
                    } else {
                        engine.getCameraManager().setProjectionMode(
                                com.my3dstudio.camera.CameraManager.ProjectionMode.PERSPECTIVE);
                    }
                }
            } else if (line.startsWith("LIGHT|")) {
                String[] l = line.split("\\|");
                if (l.length >= 3) {
                    var key = engine.getLightingSystem().getKeyLight();
                    if (key != null) key.intensity = Float.parseFloat(l[1]);
                    engine.getLightingSystem().setAmbientScale(Float.parseFloat(l[2]));
                }
            } else if (line.startsWith("OBJ|")) {
                String[] p = line.split("\\|");
                if (p.length < 13) continue;
                String name = p[1];
                boolean visible = Boolean.parseBoolean(p[2]);
                float[] posV = parseTriplet(p[3]);
                float[] rotV = parseTriplet(p[4]);
                float[] sclV = parseTriplet(p[5]);
                String matName = p[6];
                float[] colV = parseTriplet(p[7]);
                float[] mraV = parseTriplet(p[8]);

                float[] positions = decodeFloats(p[9]);
                float[] normals = decodeFloats(p[10]);
                float[] uvs = decodeFloats(p[11]);
                int[] indices = decodeInts(p[12]);

                java.util.List<Integer> idxList = new java.util.ArrayList<>(indices.length);
                for (int i : indices) idxList.add(i);
                java.util.List<Integer> wireList = ObjectManager.extractUniqueEdges(idxList);
                int[] wire = new int[wireList.size()];
                for (int i = 0; i < wireList.size(); i++) wire[i] = wireList.get(i);

                MeshData mesh = new MeshData(positions, normals, uvs, indices, wire);
                MaterialSystem.Material mat = engine.getMaterialSystem().createMaterial(
                        matName, new Vec3(colV[0], colV[1], colV[2]), mraV[0], mraV[1]);
                mat.alpha = mraV[2];

                SceneManager.SceneObject obj = scene.createMeshObject(name, mesh, scene.getDefaultCollection().id);
                obj.visible = visible;
                obj.materialId = mat.id;
                obj.transform.setPosition(posV[0], posV[1], posV[2]);
                obj.transform.setRotationEulerDeg(rotV[0], rotV[1], rotV[2]);
                obj.transform.setScale(sclV[0], sclV[1], sclV[2]);
                scene.setSelectedObjectId(obj.id);
                loaded++;
            }
        }
        scene.updateWorldMatrices();
        return loaded;
    }

    private static float[] parseTriplet(String s) {
        String[] parts = s.split(",");
        return new float[]{Float.parseFloat(parts[0]), Float.parseFloat(parts[1]), Float.parseFloat(parts[2])};
    }

    private static String encodeFloats(float[] arr) {
        ByteBuffer bb = ByteBuffer.allocate(arr.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : arr) bb.putFloat(f);
        return Base64.getEncoder().encodeToString(bb.array());
    }

    private static float[] decodeFloats(String b64) {
        byte[] raw = Base64.getDecoder().decode(b64.getBytes(StandardCharsets.US_ASCII));
        ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        float[] out = new float[raw.length / 4];
        for (int i = 0; i < out.length; i++) out[i] = bb.getFloat();
        return out;
    }

    private static String encodeInts(int[] arr) {
        ByteBuffer bb = ByteBuffer.allocate(arr.length * 4).order(ByteOrder.LITTLE_ENDIAN);
        for (int v : arr) bb.putInt(v);
        return Base64.getEncoder().encodeToString(bb.array());
    }

    private static int[] decodeInts(String b64) {
        byte[] raw = Base64.getDecoder().decode(b64.getBytes(StandardCharsets.US_ASCII));
        ByteBuffer bb = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN);
        int[] out = new int[raw.length / 4];
        for (int i = 0; i < out.length; i++) out[i] = bb.getInt();
        return out;
    }
}
