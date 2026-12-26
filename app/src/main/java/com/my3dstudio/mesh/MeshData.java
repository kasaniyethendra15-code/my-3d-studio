package com.my3dstudio.mesh;

import com.my3dstudio.core.math.AABB;

/**
 * Indexed triangle mesh data container shared between CPU topology tools and GPU buffers.
 * Vertex layout: tightly packed separate arrays (positions, normals, UVs) for clean editing.
 */
public final class MeshData {
    public final float[] positions;  // 3 floats per vertex
    public final float[] normals;    // 3 floats per vertex
    public final float[] uvs;        // 2 floats per vertex
    public final int[] indices;      // 3 ints per triangle (CCW front-facing)
    public final int[] wireIndices;  // 2 ints per unique quad/feature edge
    public final AABB bounds;

    public MeshData(float[] positions, float[] normals, float[] uvs, int[] indices, int[] wireIndices) {
        this.positions = positions;
        this.normals = normals;
        this.uvs = uvs;
        this.indices = indices;
        this.wireIndices = wireIndices;
        this.bounds = AABB.fromPositions(positions);
    }

    public int getVertexCount() {
        return positions.length / 3;
    }

    public int getTriangleCount() {
        return indices.length / 3;
    }

    public int getWireEdgeCount() {
        return wireIndices.length / 2;
    }
}
