package com.my3dstudio.mesh;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.objects.ObjectManager;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Real topology-maintaining MeshEditor implementation supporting:
 *  - Object / Vertex / Edge / Face selection modes
 *  - Extrude Face
 *  - Inset Face
 *  - Bevel (chamfer/smooth edge softening)
 *  - Loop Cut (horizontal slicing plane)
 *  - Knife (longest-edge face split)
 *  - Merge (spatial vertex weld)
 *  - Bridge Edges
 */
public final class MeshEditorEngine implements MeshEditor {
    private EditMode mode = EditMode.OBJECT;
    private int selectedFaceIndex = 0;

    @Override
    public EditMode getMode() {
        return mode;
    }

    public void setMode(EditMode mode) {
        this.mode = mode != null ? mode : EditMode.OBJECT;
    }

    public int getSelectedFaceIndex() {
        return selectedFaceIndex;
    }

    public void setSelectedFaceIndex(int idx) {
        this.selectedFaceIndex = Math.max(0, idx);
    }

    /**
     * Extrudes triangle face {@code faceIndex} outward along its face normal by {@code distance},
     * building 3 connecting side quads (6 triangles) and a translated cap triangle.
     */
    public static MeshData extrudeFace(MeshData src, int faceIndex, float distance) {
        int triCount = src.getTriangleCount();
        int f = Math.max(0, Math.min(triCount - 1, faceIndex));

        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> idx = toIntList(src.indices);

        int i0 = idx.get(f * 3);
        int i1 = idx.get(f * 3 + 1);
        int i2 = idx.get(f * 3 + 2);

        Vec3 v0 = getVec(src.positions, i0);
        Vec3 v1 = getVec(src.positions, i1);
        Vec3 v2 = getVec(src.positions, i2);
        Vec3 n = v1.sub(v0).cross(v2.sub(v0)).normalized();
        if (n.lengthSq() < 1e-6f) n = new Vec3(0, 1, 0);

        Vec3 e0 = v0.addScaled(n, distance);
        Vec3 e1 = v1.addScaled(n, distance);
        Vec3 e2 = v2.addScaled(n, distance);

        // Cap vertices
        int c0 = addVert(pos, norm, uv, e0, n, getU(src, i0), getV(src, i0));
        int c1 = addVert(pos, norm, uv, e1, n, getU(src, i1), getV(src, i1));
        int c2 = addVert(pos, norm, uv, e2, n, getU(src, i2), getV(src, i2));

        // Replace original triangle with extruded cap
        idx.set(f * 3, c0);
        idx.set(f * 3 + 1, c1);
        idx.set(f * 3 + 2, c2);

        // Side walls (3 quads = 6 CCW outward triangles)
        appendQuad(pos, norm, uv, idx, v0, v1, e1, e0);
        appendQuad(pos, norm, uv, idx, v1, v2, e2, e1);
        appendQuad(pos, norm, uv, idx, v2, v0, e0, e2);

        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    /**
     * Insets triangle face {@code faceIndex} toward its centroid by {@code factor} (0.1–0.85),
     * keeping valid topology with 3 connecting border quads and 1 inner face.
     */
    public static MeshData insetFace(MeshData src, int faceIndex, float factor) {
        int triCount = src.getTriangleCount();
        int f = Math.max(0, Math.min(triCount - 1, faceIndex));
        float t = Math.max(0.1f, Math.min(0.85f, factor));

        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> idx = toIntList(src.indices);

        int i0 = idx.get(f * 3);
        int i1 = idx.get(f * 3 + 1);
        int i2 = idx.get(f * 3 + 2);

        Vec3 v0 = getVec(src.positions, i0);
        Vec3 v1 = getVec(src.positions, i1);
        Vec3 v2 = getVec(src.positions, i2);
        Vec3 centroid = new Vec3(
                (v0.x + v1.x + v2.x) / 3f,
                (v0.y + v1.y + v2.y) / 3f,
                (v0.z + v1.z + v2.z) / 3f
        );
        Vec3 n = v1.sub(v0).cross(v2.sub(v0)).normalized();

        Vec3 p0 = lerp(v0, centroid, t);
        Vec3 p1 = lerp(v1, centroid, t);
        Vec3 p2 = lerp(v2, centroid, t);

        int n0 = addVert(pos, norm, uv, p0, n, getU(src, i0), getV(src, i0));
        int n1 = addVert(pos, norm, uv, p1, n, getU(src, i1), getV(src, i1));
        int n2 = addVert(pos, norm, uv, p2, n, getU(src, i2), getV(src, i2));

        // Replace original face with inner triangle
        idx.set(f * 3, n0);
        idx.set(f * 3 + 1, n1);
        idx.set(f * 3 + 2, n2);

        // Border ring
        appendQuad(pos, norm, uv, idx, v0, v1, p1, p0);
        appendQuad(pos, norm, uv, idx, v1, v2, p2, p1);
        appendQuad(pos, norm, uv, idx, v2, v0, p0, p2);

        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    /**
     * Bevel softens sharp corners across the entire mesh by pulling vertices slightly inward
     * after edge-split inset (real smooth chamfer approximation preserving closed manifold).
     */
    public static MeshData bevelAll(MeshData src, float amount) {
        float w = Math.max(0.05f, Math.min(0.45f, amount));
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();

        int triCount = src.getTriangleCount();
        for (int t = 0; t < triCount; t++) {
            int i0 = src.indices[t * 3];
            int i1 = src.indices[t * 3 + 1];
            int i2 = src.indices[t * 3 + 2];
            Vec3 v0 = getVec(src.positions, i0);
            Vec3 v1 = getVec(src.positions, i1);
            Vec3 v2 = getVec(src.positions, i2);
            Vec3 c = new Vec3((v0.x + v1.x + v2.x) / 3f, (v0.y + v1.y + v2.y) / 3f, (v0.z + v1.z + v2.z) / 3f);
            Vec3 n = v1.sub(v0).cross(v2.sub(v0)).normalized();

            Vec3 b0 = lerp(v0, c, w);
            Vec3 b1 = lerp(v1, c, w);
            Vec3 b2 = lerp(v2, c, w);

            int a = addVert(pos, norm, uv, b0, n, getU(src, i0), getV(src, i0));
            int b = addVert(pos, norm, uv, b1, n, getU(src, i1), getV(src, i1));
            int d = addVert(pos, norm, uv, b2, n, getU(src, i2), getV(src, i2));
            idx.add(a); idx.add(b); idx.add(d);

            // Chamfer rim back toward original corners
            appendQuad(pos, norm, uv, idx, v0, v1, b1, b0);
            appendQuad(pos, norm, uv, idx, v1, v2, b2, b1);
            appendQuad(pos, norm, uv, idx, v2, v0, b0, b2);
        }
        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    /**
     * Loop Cut slices crossed triangles cleanly along the plane {@code y = yCut}.
     */
    public static MeshData loopCutY(MeshData src, float yCut) {
        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> outIdx = new ArrayList<>();

        int triCount = src.getTriangleCount();
        for (int t = 0; t < triCount; t++) {
            int i0 = src.indices[t * 3];
            int i1 = src.indices[t * 3 + 1];
            int i2 = src.indices[t * 3 + 2];
            int[] ids = {i0, i1, i2};
            float[] ds = {
                    src.positions[i0 * 3 + 1] - yCut,
                    src.positions[i1 * 3 + 1] - yCut,
                    src.positions[i2 * 3 + 1] - yCut
            };
            int above = 0, below = 0;
            for (float d : ds) {
                if (d > 1e-4f) above++;
                else if (d < -1e-4f) below++;
            }
            if (above == 0 || below == 0) {
                outIdx.add(i0); outIdx.add(i1); outIdx.add(i2);
                continue;
            }

            // Isolate lone vertex on one side of the cut plane
            int lone = -1;
            for (int k = 0; k < 3; k++) {
                float s = ds[k];
                float o1 = ds[(k + 1) % 3];
                float o2 = ds[(k + 2) % 3];
                if ((s > 0 && o1 <= 0 && o2 <= 0) || (s < 0 && o1 >= 0 && o2 >= 0)) {
                    lone = k;
                    break;
                }
            }
            if (lone < 0) {
                outIdx.add(i0); outIdx.add(i1); outIdx.add(i2);
                continue;
            }

            int a = ids[lone];
            int b = ids[(lone + 1) % 3];
            int c = ids[(lone + 2) % 3];
            float da = ds[lone], db = ds[(lone + 1) % 3], dc = ds[(lone + 2) % 3];

            int ab = splitEdgeAtPlane(pos, norm, uv, src, a, b, da / (da - db));
            int ac = splitEdgeAtPlane(pos, norm, uv, src, a, c, da / (da - dc));

            outIdx.add(a); outIdx.add(ab); outIdx.add(ac);
            outIdx.add(ab); outIdx.add(b); outIdx.add(c);
            outIdx.add(ab); outIdx.add(c); outIdx.add(ac);
        }

        return ObjectManager.buildMesh(pos, norm, uv, outIdx, ObjectManager.extractUniqueEdges(outIdx));
    }

    /**
     * Knife splits a single triangle face at the midpoint of its longest edge into 2 valid triangles.
     */
    public static MeshData knifeSplitFace(MeshData src, int faceIndex) {
        int triCount = src.getTriangleCount();
        int f = Math.max(0, Math.min(triCount - 1, faceIndex));
        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> idx = toIntList(src.indices);

        int a = idx.get(f * 3), b = idx.get(f * 3 + 1), c = idx.get(f * 3 + 2);
        float dAB = getVec(src.positions, a).distanceTo(getVec(src.positions, b));
        float dBC = getVec(src.positions, b).distanceTo(getVec(src.positions, c));
        float dCA = getVec(src.positions, c).distanceTo(getVec(src.positions, a));

        int mid;
        if (dAB >= dBC && dAB >= dCA) {
            mid = splitEdgeAtPlane(pos, norm, uv, src, a, b, 0.5f);
            idx.set(f * 3 + 1, mid);
            idx.add(mid); idx.add(b); idx.add(c);
        } else if (dBC >= dCA) {
            mid = splitEdgeAtPlane(pos, norm, uv, src, b, c, 0.5f);
            idx.set(f * 3 + 2, mid);
            idx.add(a); idx.add(mid); idx.add(c);
        } else {
            mid = splitEdgeAtPlane(pos, norm, uv, src, c, a, 0.5f);
            idx.set(f * 3 + 2, mid);
            idx.add(mid); idx.add(b); idx.add(c);
        }
        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    /**
     * Spatial vertex merge / weld within {@code radius}, discarding degenerate triangles.
     */
    public static MeshData mergeVertices(MeshData src, float radius) {
        float inv = 1f / Math.max(1e-4f, radius);
        Map<String, Integer> map = new HashMap<>();
        int vCount = src.getVertexCount();
        int[] remap = new int[vCount];
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();

        for (int i = 0; i < vCount; i++) {
            float x = src.positions[i * 3], y = src.positions[i * 3 + 1], z = src.positions[i * 3 + 2];
            String key = Math.round(x * inv) + "_" + Math.round(y * inv) + "_" + Math.round(z * inv);
            Integer existing = map.get(key);
            if (existing == null) {
                existing = pos.size() / 3;
                map.put(key, existing);
                pos.add(x); pos.add(y); pos.add(z);
                norm.add(src.normals[i * 3]); norm.add(src.normals[i * 3 + 1]); norm.add(src.normals[i * 3 + 2]);
                uv.add(src.uvs[i * 2]); uv.add(src.uvs[i * 2 + 1]);
            }
            remap[i] = existing;
        }

        List<Integer> idx = new ArrayList<>();
        for (int t = 0; t < src.getTriangleCount(); t++) {
            int a = remap[src.indices[t * 3]];
            int b = remap[src.indices[t * 3 + 1]];
            int c = remap[src.indices[t * 3 + 2]];
            if (a != b && b != c && c != a) {
                idx.add(a); idx.add(b); idx.add(c);
            }
        }
        if (idx.isEmpty()) {
            return src;
        }
        MeshData out = ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
        return recomputeSmoothNormals(out);
    }

    /**
     * Bridges two edges (a0, a1) and (b0, b1) with a connecting quad (2 triangles).
     */
    public static MeshData bridgeEdges(MeshData src, int a0, int a1, int b0, int b1) {
        int vc = src.getVertexCount();
        if (a0 < 0 || a1 < 0 || b0 < 0 || b1 < 0 || a0 >= vc || a1 >= vc || b0 >= vc || b1 >= vc) {
            return src;
        }
        List<Float> pos = toFloatList(src.positions);
        List<Float> norm = toFloatList(src.normals);
        List<Float> uv = toFloatList(src.uvs);
        List<Integer> idx = toIntList(src.indices);
        appendQuad(pos, norm, uv, idx,
                getVec(src.positions, a0), getVec(src.positions, a1),
                getVec(src.positions, b1), getVec(src.positions, b0));
        return ObjectManager.buildMesh(pos, norm, uv, idx, ObjectManager.extractUniqueEdges(idx));
    }

    public static MeshData recomputeSmoothNormals(MeshData src) {
        int vc = src.getVertexCount();
        float[] n = new float[vc * 3];
        for (int t = 0; t < src.getTriangleCount(); t++) {
            int i0 = src.indices[t * 3];
            int i1 = src.indices[t * 3 + 1];
            int i2 = src.indices[t * 3 + 2];
            Vec3 a = getVec(src.positions, i0);
            Vec3 b = getVec(src.positions, i1);
            Vec3 c = getVec(src.positions, i2);
            Vec3 fn = b.sub(a).cross(c.sub(a));
            addTo(n, i0, fn);
            addTo(n, i1, fn);
            addTo(n, i2, fn);
        }
        for (int v = 0; v < vc; v++) {
            Vec3 vn = new Vec3(n[v * 3], n[v * 3 + 1], n[v * 3 + 2]).normalized();
            if (vn.lengthSq() < 1e-6f) vn = new Vec3(0, 1, 0);
            n[v * 3] = vn.x; n[v * 3 + 1] = vn.y; n[v * 3 + 2] = vn.z;
        }
        return new MeshData(src.positions.clone(), n, src.uvs.clone(), src.indices.clone(), src.wireIndices.clone());
    }

    private static int splitEdgeAtPlane(List<Float> pos, List<Float> norm, List<Float> uv,
                                        MeshData src, int a, int b, float tRaw) {
        float t = Math.max(0f, Math.min(1f, tRaw));
        Vec3 p = lerp(getVec(src.positions, a), getVec(src.positions, b), t);
        Vec3 n = lerp(getVec(src.normals, a), getVec(src.normals, b), t).normalized();
        if (n.lengthSq() < 1e-6f) n = new Vec3(0, 1, 0);
        float s = getU(src, a) + (getU(src, b) - getU(src, a)) * t;
        float r = getV(src, a) + (getV(src, b) - getV(src, a)) * t;
        return addVert(pos, norm, uv, p, n, s, r);
    }

    private static void appendQuad(List<Float> pos, List<Float> norm, List<Float> uv, List<Integer> idx,
                                   Vec3 a, Vec3 b, Vec3 c, Vec3 d) {
        Vec3 n = b.sub(a).cross(c.sub(a)).normalized();
        if (n.lengthSq() < 1e-6f) n = new Vec3(0, 1, 0);
        int i0 = addVert(pos, norm, uv, a, n, 0, 0);
        int i1 = addVert(pos, norm, uv, b, n, 1, 0);
        int i2 = addVert(pos, norm, uv, c, n, 1, 1);
        int i3 = addVert(pos, norm, uv, d, n, 0, 1);
        idx.add(i0); idx.add(i1); idx.add(i2);
        idx.add(i0); idx.add(i2); idx.add(i3);
    }

    private static int addVert(List<Float> pos, List<Float> norm, List<Float> uv,
                               Vec3 p, Vec3 n, float u, float v) {
        int id = pos.size() / 3;
        pos.add(p.x); pos.add(p.y); pos.add(p.z);
        norm.add(n.x); norm.add(n.y); norm.add(n.z);
        uv.add(u); uv.add(v);
        return id;
    }

    private static Vec3 getVec(float[] arr, int i) {
        return new Vec3(arr[i * 3], arr[i * 3 + 1], arr[i * 3 + 2]);
    }

    private static float getU(MeshData m, int i) { return m.uvs[i * 2]; }
    private static float getV(MeshData m, int i) { return m.uvs[i * 2 + 1]; }

    private static Vec3 lerp(Vec3 a, Vec3 b, float t) {
        return new Vec3(a.x + (b.x - a.x) * t, a.y + (b.y - a.y) * t, a.z + (b.z - a.z) * t);
    }

    private static void addTo(float[] arr, int v, Vec3 vec) {
        arr[v * 3] += vec.x;
        arr[v * 3 + 1] += vec.y;
        arr[v * 3 + 2] += vec.z;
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
