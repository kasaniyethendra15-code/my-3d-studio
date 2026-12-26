package com.my3dstudio.objects;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.mesh.MeshData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * ObjectManager generates verified 3D primitive meshes with unit normals, UVs,
 * CCW outward winding, and clean wireframe edge indices.
 */
public final class ObjectManager {
    public enum ObjectType {
        MESH,
        CAMERA,
        LIGHT,
        EMPTY
    }

    public enum PrimitiveType {
        CUBE("Cube"),
        UV_SPHERE("UV Sphere"),
        ICOSPHERE("Icosphere"),
        CYLINDER("Cylinder"),
        CONE("Cone"),
        TORUS("Torus"),
        PLANE("Plane"),
        CIRCLE("Circle"),
        MONKEY("Monkey");

        public final String displayName;

        PrimitiveType(String displayName) {
            this.displayName = displayName;
        }
    }

    private ObjectManager() {}

    public static MeshData createPrimitive(PrimitiveType type) {
        switch (type) {
            case CUBE:      return createCube(2.0f);
            case UV_SPHERE: return createUvSphere(1.0f, 24, 16);
            case ICOSPHERE: return createIcosphere(1.0f, 2);
            case CYLINDER:  return createCylinder(0.85f, 2.0f, 24);
            case CONE:      return createCone(1.0f, 2.0f, 24);
            case TORUS:     return createTorus(1.0f, 0.35f, 28, 16);
            case PLANE:     return createPlane(3.0f, 3.0f);
            case CIRCLE:    return createCircle(1.2f, 28);
            case MONKEY:    return createMonkeyHead();
            default:        return createCube(2.0f);
        }
    }

    public static MeshData createCube(float size) {
        float h = size * 0.5f;
        float[] positions = {
                -h, -h,  h,   h, -h,  h,   h,  h,  h,  -h,  h,  h,
                 h, -h, -h,  -h, -h, -h,  -h,  h, -h,   h,  h, -h,
                 h, -h,  h,   h, -h, -h,   h,  h, -h,   h,  h,  h,
                -h, -h, -h,  -h, -h,  h,  -h,  h,  h,  -h,  h, -h,
                -h,  h,  h,   h,  h,  h,   h,  h, -h,  -h,  h, -h,
                -h, -h, -h,   h, -h, -h,   h, -h,  h,  -h, -h,  h
        };
        float[] normals = {
                 0,  0,  1,   0,  0,  1,   0,  0,  1,   0,  0,  1,
                 0,  0, -1,   0,  0, -1,   0,  0, -1,   0,  0, -1,
                 1,  0,  0,   1,  0,  0,   1,  0,  0,   1,  0,  0,
                -1,  0,  0,  -1,  0,  0,  -1,  0,  0,  -1,  0,  0,
                 0,  1,  0,   0,  1,  0,   0,  1,  0,   0,  1,  0,
                 0, -1,  0,   0, -1,  0,   0, -1,  0,   0, -1,  0
        };
        float[] uvs = {
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1,
                0, 0, 1, 0, 1, 1, 0, 1
        };
        int[] indices = new int[36];
        for (int face = 0; face < 6; face++) {
            int v = face * 4;
            int i = face * 6;
            indices[i]     = v;
            indices[i + 1] = v + 1;
            indices[i + 2] = v + 2;
            indices[i + 3] = v;
            indices[i + 4] = v + 2;
            indices[i + 5] = v + 3;
        }
        int[] wireIndices = {
                0, 1,  1, 2,  2, 3,  3, 0,
                4, 5,  5, 6,  6, 7,  7, 4,
                0, 5,  1, 4,  2, 7,  3, 6
        };
        return new MeshData(positions, normals, uvs, indices, wireIndices);
    }

    public static MeshData createUvSphere(float radius, int segments, int rings) {
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        List<Integer> wire = new ArrayList<>();

        int stride = segments + 1;
        for (int r = 0; r <= rings; r++) {
            float v = (float) r / rings;
            double phi = v * Math.PI;
            float sp = (float) Math.sin(phi);
            float cp = (float) Math.cos(phi);
            for (int s = 0; s <= segments; s++) {
                float u = (float) s / segments;
                double theta = u * Math.PI * 2.0;
                float nx = sp * (float) Math.cos(theta);
                float ny = cp;
                float nz = sp * (float) Math.sin(theta);
                addV(pos, norm, uv, nx * radius, ny * radius, nz * radius, nx, ny, nz, u, 1f - v);
            }
        }
        for (int r = 0; r < rings; r++) {
            for (int s = 0; s < segments; s++) {
                int a = r * stride + s;
                int b = a + 1;
                int c = a + stride;
                int d = c + 1;
                if (r > 0) {
                    idx.add(a); idx.add(b); idx.add(c);
                }
                if (r < rings - 1) {
                    idx.add(b); idx.add(d); idx.add(c);
                }
                wire.add(a); wire.add(c);
                if (r > 0) {
                    wire.add(a); wire.add(b);
                }
            }
        }
        return buildMesh(pos, norm, uv, idx, wire);
    }

    public static MeshData createIcosphere(float radius, int subdivisions) {
        float t = (float) ((1.0 + Math.sqrt(5.0)) * 0.5);
        List<Vec3> verts = new ArrayList<>();
        addNormVert(verts, -1,  t,  0);
        addNormVert(verts,  1,  t,  0);
        addNormVert(verts, -1, -t,  0);
        addNormVert(verts,  1, -t,  0);
        addNormVert(verts,  0, -1,  t);
        addNormVert(verts,  0,  1,  t);
        addNormVert(verts,  0, -1, -t);
        addNormVert(verts,  0,  1, -t);
        addNormVert(verts,  t,  0, -1);
        addNormVert(verts,  t,  0,  1);
        addNormVert(verts, -t,  0, -1);
        addNormVert(verts, -t,  0,  1);

        int[] base = {
                0, 11, 5,   0, 5, 1,    0, 1, 7,    0, 7, 10,   0, 10, 11,
                1, 5, 9,    5, 11, 4,   11, 10, 2,  10, 7, 6,   7, 1, 8,
                3, 9, 4,    3, 4, 2,    3, 2, 6,    3, 6, 8,    3, 8, 9,
                4, 9, 5,    2, 4, 11,   6, 2, 10,   8, 6, 7,    9, 8, 1
        };
        List<Integer> tris = new ArrayList<>();
        for (int i : base) tris.add(i);

        for (int s = 0; s < subdivisions; s++) {
            Map<Long, Integer> cache = new HashMap<>();
            List<Integer> next = new ArrayList<>(tris.size() * 4);
            for (int i = 0; i < tris.size(); i += 3) {
                int a = tris.get(i), b = tris.get(i + 1), c = tris.get(i + 2);
                int ab = midpoint(verts, cache, a, b);
                int bc = midpoint(verts, cache, b, c);
                int ca = midpoint(verts, cache, c, a);
                next.add(a);  next.add(ab); next.add(ca);
                next.add(b);  next.add(bc); next.add(ab);
                next.add(c);  next.add(ca); next.add(bc);
                next.add(ab); next.add(bc); next.add(ca);
            }
            tris = next;
        }

        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        for (Vec3 v : verts) {
            float u = (float) (0.5 + Math.atan2(v.z, v.x) / (2.0 * Math.PI));
            float w = (float) (0.5 - Math.asin(Math.max(-1f, Math.min(1f, v.y))) / Math.PI);
            addV(pos, norm, uv, v.x * radius, v.y * radius, v.z * radius, v.x, v.y, v.z, u, w);
        }
        return buildMesh(pos, norm, uv, tris, extractUniqueEdges(tris));
    }

    public static MeshData createCylinder(float radius, float height, int segments) {
        float hh = height * 0.5f;
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        List<Integer> wire = new ArrayList<>();

        // Side wall vertices
        for (int i = 0; i <= segments; i++) {
            float u = (float) i / segments;
            double a = u * Math.PI * 2.0;
            float nx = (float) Math.cos(a);
            float nz = (float) Math.sin(a);
            addV(pos, norm, uv, nx * radius, -hh, nz * radius, nx, 0f, nz, u, 0f);
            addV(pos, norm, uv, nx * radius,  hh, nz * radius, nx, 0f, nz, u, 1f);
        }
        for (int i = 0; i < segments; i++) {
            int b0 = i * 2;
            int t0 = b0 + 1;
            int b1 = b0 + 2;
            int t1 = b0 + 3;
            idx.add(b0); idx.add(t0); idx.add(b1);
            idx.add(b1); idx.add(t0); idx.add(t1);
            wire.add(b0); wire.add(t0);
            wire.add(b0); wire.add(b1);
            wire.add(t0); wire.add(t1);
        }

        // Top cap (+Y)
        int topCenter = pos.size() / 3;
        addV(pos, norm, uv, 0f, hh, 0f, 0f, 1f, 0f, 0.5f, 0.5f);
        int topRing = pos.size() / 3;
        for (int i = 0; i < segments; i++) {
            double a = (double) i / segments * Math.PI * 2.0;
            float cx = (float) Math.cos(a), cz = (float) Math.sin(a);
            addV(pos, norm, uv, cx * radius, hh, cz * radius, 0f, 1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f);
        }
        for (int i = 0; i < segments; i++) {
            int cur = topRing + i;
            int nxt = topRing + (i + 1) % segments;
            idx.add(topCenter); idx.add(nxt); idx.add(cur);
        }

        // Bottom cap (-Y)
        int botCenter = pos.size() / 3;
        addV(pos, norm, uv, 0f, -hh, 0f, 0f, -1f, 0f, 0.5f, 0.5f);
        int botRing = pos.size() / 3;
        for (int i = 0; i < segments; i++) {
            double a = (double) i / segments * Math.PI * 2.0;
            float cx = (float) Math.cos(a), cz = (float) Math.sin(a);
            addV(pos, norm, uv, cx * radius, -hh, cz * radius, 0f, -1f, 0f, 0.5f + cx * 0.5f, 0.5f + cz * 0.5f);
        }
        for (int i = 0; i < segments; i++) {
            int cur = botRing + i;
            int nxt = botRing + (i + 1) % segments;
            idx.add(botCenter); idx.add(cur); idx.add(nxt);
        }

        return buildMesh(pos, norm, uv, idx, wire);
    }

    public static MeshData createCone(float radius, float height, int segments) {
        float hh = height * 0.5f;
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        List<Integer> wire = new ArrayList<>();

        float slopeLen = (float) Math.sqrt(radius * radius + height * height);
        float ny = radius / slopeLen;
        float nr = height / slopeLen;

        for (int i = 0; i < segments; i++) {
            double a0 = (double) i / segments * Math.PI * 2.0;
            double a1 = (double) (i + 1) / segments * Math.PI * 2.0;
            double am = (a0 + a1) * 0.5;
            float c0 = (float) Math.cos(a0), s0 = (float) Math.sin(a0);
            float c1 = (float) Math.cos(a1), s1 = (float) Math.sin(a1);
            float cm = (float) Math.cos(am), sm = (float) Math.sin(am);

            int base = pos.size() / 3;
            addV(pos, norm, uv, c0 * radius, -hh, s0 * radius, c0 * nr, ny, s0 * nr, (float) i / segments, 0f);
            addV(pos, norm, uv, 0f, hh, 0f, cm * nr, ny, sm * nr, (i + 0.5f) / segments, 1f);
            addV(pos, norm, uv, c1 * radius, -hh, s1 * radius, c1 * nr, ny, s1 * nr, (float) (i + 1) / segments, 0f);
            idx.add(base); idx.add(base + 1); idx.add(base + 2);
            wire.add(base); wire.add(base + 1);
            wire.add(base); wire.add(base + 2);
        }

        // Bottom cap (-Y)
        int botCenter = pos.size() / 3;
        addV(pos, norm, uv, 0f, -hh, 0f, 0f, -1f, 0f, 0.5f, 0.5f);
        int botRing = pos.size() / 3;
        for (int i = 0; i < segments; i++) {
            double a = (double) i / segments * Math.PI * 2.0;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            addV(pos, norm, uv, c * radius, -hh, s * radius, 0f, -1f, 0f, 0.5f + c * 0.5f, 0.5f + s * 0.5f);
        }
        for (int i = 0; i < segments; i++) {
            int cur = botRing + i;
            int nxt = botRing + (i + 1) % segments;
            idx.add(botCenter); idx.add(cur); idx.add(nxt);
        }

        return buildMesh(pos, norm, uv, idx, wire);
    }

    public static MeshData createTorus(float majorR, float minorR, int majorSegs, int minorSegs) {
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        List<Integer> wire = new ArrayList<>();

        int stride = minorSegs + 1;
        for (int i = 0; i <= majorSegs; i++) {
            float u = (float) i / majorSegs;
            double theta = u * Math.PI * 2.0;
            float ct = (float) Math.cos(theta), st = (float) Math.sin(theta);
            for (int j = 0; j <= minorSegs; j++) {
                float v = (float) j / minorSegs;
                double phi = v * Math.PI * 2.0;
                float cp = (float) Math.cos(phi), sp = (float) Math.sin(phi);
                float r = majorR + minorR * cp;
                float x = r * ct;
                float y = minorR * sp;
                float z = r * st;
                float nx = cp * ct;
                float ny = sp;
                float nz = cp * st;
                addV(pos, norm, uv, x, y, z, nx, ny, nz, u, v);
            }
        }
        for (int i = 0; i < majorSegs; i++) {
            for (int j = 0; j < minorSegs; j++) {
                int a = i * stride + j;
                int b = a + 1;
                int c = a + stride;
                int d = c + 1;
                idx.add(a); idx.add(b); idx.add(c);
                idx.add(b); idx.add(d); idx.add(c);
                wire.add(a); wire.add(b);
                wire.add(a); wire.add(c);
            }
        }
        return buildMesh(pos, norm, uv, idx, wire);
    }

    public static MeshData createPlane(float width, float depth) {
        float hw = width * 0.5f, hd = depth * 0.5f;
        float[] pos = {-hw, 0f, hd,  hw, 0f, hd,  hw, 0f, -hd,  -hw, 0f, -hd};
        float[] norm = {0f, 1f, 0f,  0f, 1f, 0f,  0f, 1f, 0f,  0f, 1f, 0f};
        float[] uv = {0f, 0f,  1f, 0f,  1f, 1f,  0f, 1f};
        int[] idx = {0, 1, 2,  0, 2, 3};
        int[] wire = {0, 1,  1, 2,  2, 3,  3, 0};
        return new MeshData(pos, norm, uv, idx, wire);
    }

    public static MeshData createCircle(float radius, int segments) {
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        List<Integer> wire = new ArrayList<>();

        addV(pos, norm, uv, 0f, 0f, 0f, 0f, 1f, 0f, 0.5f, 0.5f);
        for (int i = 0; i < segments; i++) {
            double a = (double) i / segments * Math.PI * 2.0;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            addV(pos, norm, uv, c * radius, 0f, s * radius, 0f, 1f, 0f, 0.5f + c * 0.5f, 0.5f + s * 0.5f);
        }
        for (int i = 0; i < segments; i++) {
            int cur = 1 + i;
            int nxt = 1 + (i + 1) % segments;
            idx.add(0); idx.add(nxt); idx.add(cur);
            wire.add(cur); wire.add(nxt);
        }
        return buildMesh(pos, norm, uv, idx, wire);
    }

    /**
     * Independent procedural stylized Monkey head bust (cranium + snout + brow + ears),
     * composed cleanly from transformed icosphere sub-parts merged into one valid mesh.
     */
    public static MeshData createMonkeyHead() {
        List<Float> pos = new ArrayList<>();
        List<Float> norm = new ArrayList<>();
        List<Float> uv = new ArrayList<>();
        List<Integer> idx = new ArrayList<>();
        List<Integer> wire = new ArrayList<>();

        appendEllipsoidPart(pos, norm, uv, idx, wire,  0.00f,  0.10f,  0.00f, 0.72f, 0.68f, 0.66f, 2); // Cranium
        appendEllipsoidPart(pos, norm, uv, idx, wire,  0.00f, -0.22f,  0.48f, 0.44f, 0.32f, 0.36f, 2); // Snout
        appendEllipsoidPart(pos, norm, uv, idx, wire, -0.24f,  0.22f,  0.52f, 0.24f, 0.16f, 0.16f, 1); // Left brow
        appendEllipsoidPart(pos, norm, uv, idx, wire,  0.24f,  0.22f,  0.52f, 0.24f, 0.16f, 0.16f, 1); // Right brow
        appendEllipsoidPart(pos, norm, uv, idx, wire, -0.78f,  0.14f, -0.05f, 0.14f, 0.30f, 0.26f, 1); // Left ear
        appendEllipsoidPart(pos, norm, uv, idx, wire,  0.78f,  0.14f, -0.05f, 0.14f, 0.30f, 0.26f, 1); // Right ear

        return buildMesh(pos, norm, uv, idx, wire);
    }

    private static void appendEllipsoidPart(
            List<Float> pos, List<Float> norm, List<Float> uv, List<Integer> idx, List<Integer> wire,
            float ox, float oy, float oz, float sx, float sy, float sz, int subdiv
    ) {
        MeshData part = createIcosphere(1.0f, subdiv);
        int baseVert = pos.size() / 3;
        for (int i = 0; i < part.getVertexCount(); i++) {
            float px = part.positions[i * 3];
            float py = part.positions[i * 3 + 1];
            float pz = part.positions[i * 3 + 2];
            Vec3 n = new Vec3(px / sx, py / sy, pz / sz).normalized();
            addV(pos, norm, uv,
                    ox + px * sx, oy + py * sy, oz + pz * sz,
                    n.x, n.y, n.z,
                    part.uvs[i * 2], part.uvs[i * 2 + 1]);
        }
        for (int i : part.indices) idx.add(baseVert + i);
        for (int i : part.wireIndices) wire.add(baseVert + i);
    }

    private static void addNormVert(List<Vec3> verts, float x, float y, float z) {
        verts.add(new Vec3(x, y, z).normalized());
    }

    private static int midpoint(List<Vec3> verts, Map<Long, Integer> cache, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        long key = (((long) lo) << 32) | (hi & 0xffffffffL);
        Integer existing = cache.get(key);
        if (existing != null) return existing;
        Vec3 va = verts.get(a), vb = verts.get(b);
        Vec3 mid = new Vec3((va.x + vb.x) * 0.5f, (va.y + vb.y) * 0.5f, (va.z + vb.z) * 0.5f).normalized();
        int idx = verts.size();
        verts.add(mid);
        cache.put(key, idx);
        return idx;
    }

    public static List<Integer> extractUniqueEdges(List<Integer> tris) {
        Set<Long> seen = new HashSet<>();
        List<Integer> edges = new ArrayList<>();
        for (int i = 0; i < tris.size(); i += 3) {
            int a = tris.get(i), b = tris.get(i + 1), c = tris.get(i + 2);
            addUniqueEdge(seen, edges, a, b);
            addUniqueEdge(seen, edges, b, c);
            addUniqueEdge(seen, edges, c, a);
        }
        return edges;
    }

    private static void addUniqueEdge(Set<Long> seen, List<Integer> edges, int a, int b) {
        int lo = Math.min(a, b), hi = Math.max(a, b);
        long key = (((long) lo) << 32) | (hi & 0xffffffffL);
        if (seen.add(key)) {
            edges.add(lo);
            edges.add(hi);
        }
    }

    private static void addV(List<Float> p, List<Float> n, List<Float> u,
                             float x, float y, float z, float nx, float ny, float nz, float s, float t) {
        p.add(x); p.add(y); p.add(z);
        n.add(nx); n.add(ny); n.add(nz);
        u.add(s); u.add(t);
    }

    public static MeshData buildMesh(List<Float> p, List<Float> n, List<Float> u, List<Integer> idx, List<Integer> wire) {
        float[] pa = toFloatArr(p);
        float[] na = toFloatArr(n);
        float[] ua = toFloatArr(u);
        int[] ia = toIntArr(idx);
        int[] wa = toIntArr(wire);
        return new MeshData(pa, na, ua, ia, wa);
    }

    private static float[] toFloatArr(List<Float> list) {
        float[] arr = new float[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        return arr;
    }

    private static int[] toIntArr(List<Integer> list) {
        int[] arr = new int[list.size()];
        for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
        return arr;
    }
}
