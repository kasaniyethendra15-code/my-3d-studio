package com.my3dstudio.mesh;

import com.my3dstudio.core.math.Vec3;

/**
 * Real UV projection utilities (Box/Triplanar, Planar Y, Spherical) for texture mapping.
 */
public final class UvProjector {
    public enum Projection {
        BOX("Box UV"),
        PLANAR_Y("Planar Y"),
        SPHERICAL("Spherical UV");

        public final String displayName;
        Projection(String displayName) { this.displayName = displayName; }
    }

    private UvProjector() {}

    public static MeshData project(MeshData src, Projection mode) {
        int vc = src.getVertexCount();
        float[] uvs = new float[vc * 2];
        Vec3 min = src.bounds.min;
        Vec3 size = src.bounds.max.sub(min);
        float sx = Math.max(1e-4f, size.x);
        float sy = Math.max(1e-4f, size.y);
        float sz = Math.max(1e-4f, size.z);
        Vec3 center = src.bounds.center();

        for (int i = 0; i < vc; i++) {
            float x = src.positions[i * 3];
            float y = src.positions[i * 3 + 1];
            float z = src.positions[i * 3 + 2];
            float u, v;
            switch (mode) {
                case PLANAR_Y:
                    u = (x - min.x) / sx;
                    v = (z - min.z) / sz;
                    break;
                case SPHERICAL: {
                    Vec3 d = new Vec3(x - center.x, y - center.y, z - center.z).normalized();
                    u = (float) (0.5 + Math.atan2(d.z, d.x) / (2.0 * Math.PI));
                    v = (float) (0.5 - Math.asin(Math.max(-1f, Math.min(1f, d.y))) / Math.PI);
                    break;
                }
                case BOX:
                default: {
                    float ax = Math.abs(src.normals[i * 3]);
                    float ay = Math.abs(src.normals[i * 3 + 1]);
                    float az = Math.abs(src.normals[i * 3 + 2]);
                    if (ax >= ay && ax >= az) {
                        u = (z - min.z) / sz;
                        v = (y - min.y) / sy;
                    } else if (ay >= az) {
                        u = (x - min.x) / sx;
                        v = (z - min.z) / sz;
                    } else {
                        u = (x - min.x) / sx;
                        v = (y - min.y) / sy;
                    }
                    break;
                }
            }
            uvs[i * 2] = u;
            uvs[i * 2 + 1] = v;
        }
        return new MeshData(src.positions.clone(), src.normals.clone(), uvs, src.indices.clone(), src.wireIndices.clone());
    }
}
