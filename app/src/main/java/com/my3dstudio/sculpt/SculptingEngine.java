package com.my3dstudio.sculpt;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.mesh.MeshEditorEngine;

/**
 * Real mesh SculptingEngine supporting Draw, Smooth, Grab, Inflate, and Flatten brushes
 * with smooth cubic falloff, configurable radius & strength, and recomputed normals.
 */
public final class SculptingEngine implements SculptingSystem {
    private boolean sculptMode = false;
    private BrushType activeBrush = BrushType.DRAW;
    private float brushRadius = 0.65f;
    private float brushStrength = 0.25f;

    public boolean isSculptMode() { return sculptMode; }
    public void setSculptMode(boolean enabled) { this.sculptMode = enabled; }

    public BrushType getActiveBrush() { return activeBrush; }
    public void setActiveBrush(BrushType brush) { this.activeBrush = brush != null ? brush : BrushType.DRAW; }

    public float getBrushRadius() { return brushRadius; }
    public void setBrushRadius(float r) { this.brushRadius = Math.max(0.15f, Math.min(2.5f, r)); }

    public float getBrushStrength() { return brushStrength; }
    public void setBrushStrength(float s) { this.brushStrength = Math.max(0.05f, Math.min(1.0f, s)); }

    /**
     * Applies one brush dab in local mesh coordinates.
     *
     * @param mesh       source mesh
     * @param hitLocal   hit point in object local space
     * @param normalLocal surface normal at hit point (local space)
     * @param grabDelta  optional drag displacement (used for GRAB brush)
     * @return new deformed {@link MeshData} with recomputed normals
     */
    public MeshData applyBrushDab(MeshData mesh, Vec3 hitLocal, Vec3 normalLocal, Vec3 grabDelta) {
        if (mesh == null) return null;
        float[] pos = mesh.positions.clone();
        float[] norm = mesh.normals;
        int vc = mesh.getVertexCount();
        float rSq = brushRadius * brushRadius;
        Vec3 nHit = normalLocal.normalized();
        if (nHit.lengthSq() < 1e-6f) nHit = new Vec3(0, 1, 0);

        // Precompute average neighbor positions for SMOOTH brush
        float[] smoothAvg = null;
        if (activeBrush == BrushType.SMOOTH) {
            smoothAvg = computeNeighborAverages(mesh);
        }

        boolean modified = false;
        for (int v = 0; v < vc; v++) {
            float vx = pos[v * 3], vy = pos[v * 3 + 1], vz = pos[v * 3 + 2];
            float dx = vx - hitLocal.x, dy = vy - hitLocal.y, dz = vz - hitLocal.z;
            float dSq = dx * dx + dy * dy + dz * dz;
            if (dSq > rSq) continue;

            float t = (float) Math.sqrt(dSq) / brushRadius;
            // Smooth cubic falloff: 1 at center -> 0 at edge
            float falloff = (1f - t * t);
            falloff *= falloff;
            float w = falloff * brushStrength;

            switch (activeBrush) {
                case DRAW:
                    pos[v * 3]     += nHit.x * w * 0.45f;
                    pos[v * 3 + 1] += nHit.y * w * 0.45f;
                    pos[v * 3 + 2] += nHit.z * w * 0.45f;
                    break;
                case INFLATE:
                    pos[v * 3]     += norm[v * 3] * w * 0.35f;
                    pos[v * 3 + 1] += norm[v * 3 + 1] * w * 0.35f;
                    pos[v * 3 + 2] += norm[v * 3 + 2] * w * 0.35f;
                    break;
                case SMOOTH:
                    if (smoothAvg != null) {
                        pos[v * 3]     += (smoothAvg[v * 3] - vx) * w;
                        pos[v * 3 + 1] += (smoothAvg[v * 3 + 1] - vy) * w;
                        pos[v * 3 + 2] += (smoothAvg[v * 3 + 2] - vz) * w;
                    }
                    break;
                case FLATTEN: {
                    float planeDist = (vx - hitLocal.x) * nHit.x
                            + (vy - hitLocal.y) * nHit.y
                            + (vz - hitLocal.z) * nHit.z;
                    pos[v * 3]     -= nHit.x * planeDist * w;
                    pos[v * 3 + 1] -= nHit.y * planeDist * w;
                    pos[v * 3 + 2] -= nHit.z * planeDist * w;
                    break;
                }
                case GRAB:
                    if (grabDelta != null) {
                        pos[v * 3]     += grabDelta.x * w;
                        pos[v * 3 + 1] += grabDelta.y * w;
                        pos[v * 3 + 2] += grabDelta.z * w;
                    }
                    break;
            }
            modified = true;
        }

        if (!modified) return mesh;
        MeshData deformed = new MeshData(pos, norm.clone(), mesh.uvs.clone(), mesh.indices.clone(), mesh.wireIndices.clone());
        return MeshEditorEngine.recomputeSmoothNormals(deformed);
    }

    private static float[] computeNeighborAverages(MeshData mesh) {
        int vc = mesh.getVertexCount();
        float[] sum = new float[vc * 3];
        int[] cnt = new int[vc];
        for (int t = 0; t < mesh.getTriangleCount(); t++) {
            int a = mesh.indices[t * 3], b = mesh.indices[t * 3 + 1], c = mesh.indices[t * 3 + 2];
            add(sum, cnt, mesh.positions, a, b);
            add(sum, cnt, mesh.positions, b, c);
            add(sum, cnt, mesh.positions, c, a);
        }
        float[] avg = mesh.positions.clone();
        for (int v = 0; v < vc; v++) {
            if (cnt[v] > 0) {
                avg[v * 3] = sum[v * 3] / cnt[v];
                avg[v * 3 + 1] = sum[v * 3 + 1] / cnt[v];
                avg[v * 3 + 2] = sum[v * 3 + 2] / cnt[v];
            }
        }
        return avg;
    }

    private static void add(float[] sum, int[] cnt, float[] pos, int a, int b) {
        sum[a * 3] += pos[b * 3]; sum[a * 3 + 1] += pos[b * 3 + 1]; sum[a * 3 + 2] += pos[b * 3 + 2]; cnt[a]++;
        sum[b * 3] += pos[a * 3]; sum[b * 3 + 1] += pos[a * 3 + 1]; sum[b * 3 + 2] += pos[a * 3 + 2]; cnt[b]++;
    }
}
