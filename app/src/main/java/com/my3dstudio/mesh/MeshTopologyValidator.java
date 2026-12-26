package com.my3dstudio.mesh;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Validates mesh topology invariants (array alignment, index bounds, finite coords,
 * unit normals, positive outward signed volume, and welded edge manifoldness).
 */
public final class MeshTopologyValidator {
    public static final class ValidationResult {
        public final boolean valid;
        public final String message;
        public final int uniqueVertices;
        public final int uniqueEdges;
        public final int triangles;
        public final boolean closedManifold;

        public ValidationResult(boolean valid, String message, int uniqueVertices, int uniqueEdges, int triangles, boolean closedManifold) {
            this.valid = valid;
            this.message = message;
            this.uniqueVertices = uniqueVertices;
            this.uniqueEdges = uniqueEdges;
            this.triangles = triangles;
            this.closedManifold = closedManifold;
        }
    }

    private MeshTopologyValidator() {}

    public static ValidationResult validate(MeshData mesh) {
        if (mesh == null) {
            return new ValidationResult(false, "Mesh is null", 0, 0, 0, false);
        }
        if (mesh.positions.length % 3 != 0 || mesh.normals.length != mesh.positions.length) {
            return new ValidationResult(false, "Position/normal buffer size mismatch", 0, 0, 0, false);
        }
        int vertCount = mesh.getVertexCount();
        if (mesh.uvs.length != vertCount * 2) {
            return new ValidationResult(false, "UV buffer size mismatch", 0, 0, 0, false);
        }
        if (mesh.indices.length % 3 != 0 || mesh.indices.length == 0) {
            return new ValidationResult(false, "Invalid triangle index count", 0, 0, 0, false);
        }

        for (int i = 0; i < mesh.positions.length; i++) {
            if (!Float.isFinite(mesh.positions[i]) || !Float.isFinite(mesh.normals[i])) {
                return new ValidationResult(false, "Non-finite vertex coordinate or normal", 0, 0, 0, false);
            }
        }
        for (int v = 0; v < vertCount; v++) {
            float nx = mesh.normals[v * 3];
            float ny = mesh.normals[v * 3 + 1];
            float nz = mesh.normals[v * 3 + 2];
            float lenSq = nx * nx + ny * ny + nz * nz;
            if (Math.abs(lenSq - 1f) > 0.01f) {
                return new ValidationResult(false, "Normal is not unit length at vertex " + v, 0, 0, 0, false);
            }
        }
        for (int idx : mesh.indices) {
            if (idx < 0 || idx >= vertCount) {
                return new ValidationResult(false, "Triangle index out of bounds: " + idx, 0, 0, 0, false);
            }
        }
        for (int idx : mesh.wireIndices) {
            if (idx < 0 || idx >= vertCount) {
                return new ValidationResult(false, "Wireframe index out of bounds: " + idx, 0, 0, 0, false);
            }
        }

        // Weld vertices by quantized position to check closed-manifold invariants
        Map<String, Integer> weldMap = new HashMap<>();
        int[] welded = new int[vertCount];
        for (int v = 0; v < vertCount; v++) {
            String key = quantKey(mesh.positions[v * 3], mesh.positions[v * 3 + 1], mesh.positions[v * 3 + 2]);
            Integer existing = weldMap.get(key);
            if (existing == null) {
                existing = weldMap.size();
                weldMap.put(key, existing);
            }
            welded[v] = existing;
        }

        Map<Long, Integer> edgeCounts = new HashMap<>();
        Set<Long> directedEdges = new HashSet<>();
        double signedVolume = 0.0;
        int triCount = mesh.getTriangleCount();

        for (int t = 0; t < triCount; t++) {
            int i0 = mesh.indices[t * 3];
            int i1 = mesh.indices[t * 3 + 1];
            int i2 = mesh.indices[t * 3 + 2];

            // Signed tetrahedron volume contribution
            double ax = mesh.positions[i0 * 3], ay = mesh.positions[i0 * 3 + 1], az = mesh.positions[i0 * 3 + 2];
            double bx = mesh.positions[i1 * 3], by = mesh.positions[i1 * 3 + 1], bz = mesh.positions[i1 * 3 + 2];
            double cx = mesh.positions[i2 * 3], cy = mesh.positions[i2 * 3 + 1], cz = mesh.positions[i2 * 3 + 2];
            signedVolume += (ax * (by * cz - bz * cy) + ay * (bz * cx - bx * cz) + az * (bx * cy - by * cx)) / 6.0;

            int w0 = welded[i0];
            int w1 = welded[i1];
            int w2 = welded[i2];
            if (w0 == w1 || w1 == w2 || w2 == w0) {
                return new ValidationResult(false, "Degenerate triangle " + t, weldMap.size(), edgeCounts.size(), triCount, false);
            }

            addEdge(edgeCounts, directedEdges, w0, w1);
            addEdge(edgeCounts, directedEdges, w1, w2);
            addEdge(edgeCounts, directedEdges, w2, w0);
        }

        boolean closedManifold = true;
        for (int count : edgeCounts.values()) {
            if (count != 2) {
                closedManifold = false;
                break;
            }
        }

        if (closedManifold && signedVolume <= 0.0) {
            return new ValidationResult(false, "Closed mesh has inverted (negative) signed volume", weldMap.size(), edgeCounts.size(), triCount, false);
        }

        return new ValidationResult(true, "OK", weldMap.size(), edgeCounts.size(), triCount, closedManifold);
    }

    private static String quantKey(float x, float y, float z) {
        return Math.round(x * 10000f) + "_" + Math.round(y * 10000f) + "_" + Math.round(z * 10000f);
    }

    private static void addEdge(Map<Long, Integer> undirected, Set<Long> directed, int a, int b) {
        int lo = Math.min(a, b);
        int hi = Math.max(a, b);
        long uKey = (((long) lo) << 32) | (hi & 0xffffffffL);
        undirected.put(uKey, undirected.getOrDefault(uKey, 0) + 1);
        long dKey = (((long) a) << 32) | (b & 0xffffffffL);
        directed.add(dKey);
    }
}
