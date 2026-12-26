package com.my3dstudio.io;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.mesh.MeshEditorEngine;
import com.my3dstudio.objects.ObjectManager;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Pure-Java Wavefront OBJ importer and exporter with triangulation and normal recomputation.
 */
public final class ObjIO {
    private ObjIO() {}

    public static String exportObj(String objectName, MeshData mesh) {
        StringBuilder sb = new StringBuilder();
        sb.append("# Exported by MY 3D STUDIO\n");
        sb.append("o ").append(objectName.replace(' ', '_')).append('\n');

        int vc = mesh.getVertexCount();
        for (int i = 0; i < vc; i++) {
            sb.append(String.format(Locale.US, "v %.5f %.5f %.5f\n",
                    mesh.positions[i * 3], mesh.positions[i * 3 + 1], mesh.positions[i * 3 + 2]));
        }
        for (int i = 0; i < vc; i++) {
            sb.append(String.format(Locale.US, "vt %.5f %.5f\n",
                    mesh.uvs[i * 2], mesh.uvs[i * 2 + 1]));
        }
        for (int i = 0; i < vc; i++) {
            sb.append(String.format(Locale.US, "vn %.5f %.5f %.5f\n",
                    mesh.normals[i * 3], mesh.normals[i * 3 + 1], mesh.normals[i * 3 + 2]));
        }
        for (int t = 0; t < mesh.getTriangleCount(); t++) {
            int a = mesh.indices[t * 3] + 1;
            int b = mesh.indices[t * 3 + 1] + 1;
            int c = mesh.indices[t * 3 + 2] + 1;
            sb.append(String.format(Locale.US, "f %d/%d/%d %d/%d/%d %d/%d/%d\n",
                    a, a, a, b, b, b, c, c, c));
        }
        return sb.toString();
    }

    public static MeshData importObj(String objText) {
        if (objText == null || objText.isEmpty()) {
            throw new IllegalArgumentException("Empty OBJ text");
        }
        List<Float> rawPos = new ArrayList<>();
        List<Float> rawUv = new ArrayList<>();
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();

        String[] lines = objText.split("\\r?\\n");
        for (String raw : lines) {
            String line = raw.trim();
            if (line.startsWith("v ")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 4) {
                    rawPos.add(Float.parseFloat(parts[1]));
                    rawPos.add(Float.parseFloat(parts[2]));
                    rawPos.add(Float.parseFloat(parts[3]));
                }
            } else if (line.startsWith("vt ")) {
                String[] parts = line.split("\\s+");
                if (parts.length >= 3) {
                    rawUv.add(Float.parseFloat(parts[1]));
                    rawUv.add(Float.parseFloat(parts[2]));
                }
            } else if (line.startsWith("f ")) {
                String[] parts = line.split("\\s+");
                if (parts.length < 4) continue;
                int[] faceVerts = new int[parts.length - 1];
                for (int k = 1; k < parts.length; k++) {
                    String[] comps = parts[k].split("/");
                    int vIdx = Integer.parseInt(comps[0]) - 1;
                    if (vIdx < 0) vIdx = (rawPos.size() / 3) + vIdx + 1;
                    int vtIdx = (comps.length > 1 && !comps[1].isEmpty()) ? Integer.parseInt(comps[1]) - 1 : -1;

                    int outId = pos.size() / 3;
                    pos.add(rawPos.get(vIdx * 3));
                    pos.add(rawPos.get(vIdx * 3 + 1));
                    pos.add(rawPos.get(vIdx * 3 + 2));
                    norm.add(0f); norm.add(1f); norm.add(0f);
                    if (vtIdx >= 0 && (vtIdx * 2 + 1) < rawUv.size()) {
                        uv.add(rawUv.get(vtIdx * 2));
                        uv.add(rawUv.get(vtIdx * 2 + 1));
                    } else {
                        uv.add(0f); uv.add(0f);
                    }
                    faceVerts[k - 1] = outId;
                }
                // Fan-triangulate polygons
                for (int k = 1; k < faceVerts.length - 1; k++) {
                    idx.add(faceVerts[0]);
                    idx.add(faceVerts[k]);
                    idx.add(faceVerts[k + 1]);
                }
            }
        }
        if (idx.isEmpty()) {
            throw new IllegalArgumentException("OBJ contains no valid faces");
        }
        MeshData mesh = ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
        return MeshEditorEngine.recomputeSmoothNormals(mesh);
    }
}
