package com.my3dstudio.modifier;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.mesh.MeshEditorEngine;
import com.my3dstudio.objects.ObjectManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Real mesh ModifierEngine implementing Subdivision (midpoint + Laplacian smooth),
 * Mirror (X/Y/Z with inverted winding), Array (linear copies), and Solidify (shell thickness).
 */
public final class ModifierEngine implements ModifierSystem {
    private ModifierEngine() {}

    /**
     * Subdivides every triangle into 4 triangles with gentle vertex smoothing (1 level).
     */
    public static MeshData applySubdivision(MeshData src, int levels) {
        MeshData current = src;
        int safeLevels = Math.max(1, Math.min(2, levels));
        for (int lv = 0; lv < safeLevels; lv++) {
            List<Float> pos = toFloatList(current.positions);
            List<Float> norm = toFloatList(current.normals);
            List<Float> uv = toFloatList(current.uvs);
            List<Integer> nextIdx = new ArrayList<>(current.indices.length * 4);
            Map<Long, Integer> midCache = new HashMap<>();

            for (int t = 0; t < current.getTriangleCount(); t++) {
                int a = current.indices[t * 3];
                int b = current.indices[t * 3 + 1];
                int c = current.indices[t * 3 + 2];
                int ab = midpoint(pos, norm, uv, current, midCache, a, b);
                int bc = midpoint(pos, norm, uv, current, midCache, b, c);
                int ca = midpoint(pos, norm, uv, current, midCache, c, a);

                nextIdx.add(a);  nextIdx.add(ab); nextIdx.add(ca);
                nextIdx.add(b);  nextIdx.add(bc); nextIdx.add(ab);
                nextIdx.add(c);  nextIdx.add(ca); nextIdx.add(bc);
                nextIdx.add(ab); nextIdx.add(bc); nextIdx.add(ca);
            }
            MeshData sub = ObjectManager.buildMesh(pos, norm, uv, nextIdx, ObjectManager.extractUniqueEdges(nextIdx));
            // Smooth pass pulls sharp corners gracefully inward
            current = smoothPositions(sub, 0.35f);
        }
        return MeshEditorEngine.recomputeSmoothNormals(current);
    }

    /**
     * Mirrors mesh across X, Y, or Z axis, flipping winding on the mirrored copy so normals stay outward.
     */
    public static MeshData applyMirror(MeshData src, int axis) {
        // axis: 0=X, 1=Y, 2=Z
        float sx = (axis == 0) ? -1f : 1f;
        float sy = (axis == 1) ? -1f : 1f;
        float sz = (axis == 2) ? -1f : 1f;

        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> idx = toIntList(src.indices);

        int base = src.getVertexCount();
        for (int v = 0; v < base; v++) {
            pos.add(src.positions[v * 3] * sx);
            pos.add(src.positions[v * 3 + 1] * sy);
            pos.add(src.positions[v * 3 + 2] * sz);
            norm.add(src.normals[v * 3] * sx);
            norm.add(src.normals[v * 3 + 1] * sy);
            norm.add(src.normals[v * 3 + 2] * sz);
            uv.add(src.uvs[v * 2]);
            uv.add(src.uvs[v * 2 + 1]);
        }
        for (int t = 0; t < src.getTriangleCount(); t++) {
            // Flip winding order to compensate negative mirror determinant
            idx.add(base + src.indices[t * 3]);
            idx.add(base + src.indices[t * 3 + 2]);
            idx.add(base + src.indices[t * 3 + 1]);
        }
        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    /**
     * Duplicates mesh {@code count} times along constant offset {@code (dx, dy, dz)}.
     */
    public static MeshData applyArray(MeshData src, int count, float dx, float dy, float dz) {
        int safeCount = Math.max(2, Math.min(8, count));
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();

        int vc = src.getVertexCount();
        for (int c = 0; c < safeCount; c++) {
            int base = c * vc;
            float ox = c * dx, oy = c * dy, oz = c * dz;
            for (int v = 0; v < vc; v++) {
                pos.add(src.positions[v * 3] + ox);
                pos.add(src.positions[v * 3 + 1] + oy);
                pos.add(src.positions[v * 3 + 2] + oz);
                norm.add(src.normals[v * 3]);
                norm.add(src.normals[v * 3 + 1]);
                norm.add(src.normals[v * 3 + 2]);
                uv.add(src.uvs[v * 2]);
                uv.add(src.uvs[v * 2 + 1]);
            }
            for (int i : src.indices) idx.add(base + i);
        }
        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    /**
     * Solidifies a mesh by adding an inset back shell shifted along vertex normals by {@code -thickness}.
     */
    public static MeshData applySolidify(MeshData src, float thickness) {
        float th = Math.max(0.02f, Math.min(1.0f, thickness));
        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> idx = toIntList(src.indices);

        int base = src.getVertexCount();
        for (int v = 0; v < base; v++) {
            float nx = src.normals[v * 3], ny = src.normals[v * 3 + 1], nz = src.normals[v * 3 + 2];
            pos.add(src.positions[v * 3] - nx * th);
            pos.add(src.positions[v * 3 + 1] - ny * th);
            pos.add(src.positions[v * 3 + 2] - nz * th);
            norm.add(-nx); norm.add(-ny); norm.add(-nz);
            uv.add(src.uvs[v * 2]); uv.add(src.uvs[v * 2 + 1]);
        }
        for (int t = 0; t < src.getTriangleCount(); t++) {
            idx.add(base + src.indices[t * 3]);
            idx.add(base + src.indices[t * 3 + 2]);
            idx.add(base + src.indices[t * 3 + 1]);
        }
        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    private static MeshData smoothPositions(MeshData src, float factor) {
        int vc = src.getVertexCount();
        float[] sum = new float[vc * 3];
        int[] cnt = new int[vc];
        for (int t = 0; t < src.getTriangleCount(); t++) {
            int a = src.indices[t * 3], b = src.indices[t * 3 + 1], c = src.indices[t * 3 + 2];
            accum(sum, cnt, src.positions, a, b);
            accum(sum, cnt, src.positions, b, c);
            accum(sum, cnt, src.positions, c, a);
        }
        float[] out = src.positions.clone();
        for (int v = 0; v < vc; v++) {
            if (cnt[v] == 0) continue;
            float ax = sum[v * 3] / cnt[v];
            float ay = sum[v * 3 + 1] / cnt[v];
            float az = sum[v * 3 + 2] / cnt[v];
            out[v * 3] += (ax - out[v * 3]) * factor;
            out[v * 3 + 1] += (ay - out[v * 3 + 1]) * factor;
            out[v * 3 + 2] += (az - out[v * 3 + 2]) * factor;
        }
        return new MeshData(out, src.normals.clone(), src.uvs.clone(), src.indices.clone(), src.wireIndices.clone());
    }

    private static void accum(float[] sum, int[] cnt, float[] pos, int a, int b) {
        sum[a * 3] += pos[b * 3]; sum[a * 3 + 1] += pos[b * 3 + 1]; sum[a * 3 + 2] += pos[b * 3 + 2]; cnt[a]++;
        sum[b * 3] += pos[a * 3]; sum[b * 3 + 1] += pos[a * 3 + 1]; sum[b * 3 + 2] += pos[a * 3 + 2]; cnt[b]++;
    }

    private static int midpoint(List<Float> pos, List<Float> norm, List<Float> uv,
                                MeshData src, Map<Long, Integer> cache, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        long key = (((long) lo) << 32) | (hi & 0xffffffffL);
        Integer existing = cache.get(key);
        if (existing != null) return existing;

        int id = pos.size() / 3;
        pos.add((src.positions[a * 3] + src.positions[b * 3]) * 0.5f);
        pos.add((src.positions[a * 3 + 1] + src.positions[b * 3 + 1]) * 0.5f);
        pos.add((src.positions[a * 3 + 2] + src.positions[b * 3 + 2]) * 0.5f);
        Vec3 n = new Vec3(
                src.normals[a * 3] + src.normals[b * 3],
                src.normals[a * 3 + 1] + src.normals[b * 3 + 1],
                src.normals[a * 3 + 2] + src.normals[b * 3 + 2]
        ).normalized();
        if (n.lengthSq() < 1e-6f) n = new Vec3(0, 1, 0);
        norm.add(n.x); norm.add(n.y); norm.add(n.z);
        uv.add((src.uvs[a * 2] + src.uvs[b * 2]) * 0.5f);
        uv.add((src.uvs[a * 2 + 1] + src.uvs[b * 2 + 1]) * 0.5f);
        cache.put(key, id);
        return id;
    }

    private static List<Float> toFloatList(float[] arr) {
        List<Float> list = new ArrayList<>(arr.length);
        for (float f : arr) list.add(f);
        return list;
    }

    private static List<Integer> toIntList(int[] arr) {
        List<Integer> list = new ArrayList<>(arr.length);
        for (int i : arr) list.add(i);
        return list;
    }
}
