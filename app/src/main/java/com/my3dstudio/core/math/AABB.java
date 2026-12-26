package com.my3dstudio.core.math;

/**
 * Axis-aligned bounding box for fast frustum culling, picking broadphase, and framing.
 */
public final class AABB {
    public final Vec3 min;
    public final Vec3 max;

    public AABB(Vec3 min, Vec3 max) {
        this.min = min.copy();
        this.max = max.copy();
    }

    public static AABB fromPositions(float[] positions) {
        if (positions == null || positions.length < 3) {
            return new AABB(new Vec3(0, 0, 0), new Vec3(0, 0, 0));
        }
        float minX = Float.POSITIVE_INFINITY, minY = Float.POSITIVE_INFINITY, minZ = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY, maxY = Float.NEGATIVE_INFINITY, maxZ = Float.NEGATIVE_INFINITY;
        for (int i = 0; i < positions.length; i += 3) {
            float x = positions[i];
            float y = positions[i + 1];
            float z = positions[i + 2];
            if (x < minX) minX = x;
            if (y < minY) minY = y;
            if (z < minZ) minZ = z;
            if (x > maxX) maxX = x;
            if (y > maxY) maxY = y;
            if (z > maxZ) maxZ = z;
        }
        return new AABB(new Vec3(minX, minY, minZ), new Vec3(maxX, maxY, maxZ));
    }

    public Vec3 center() {
        return new Vec3(
                (min.x + max.x) * 0.5f,
                (min.y + max.y) * 0.5f,
                (min.z + max.z) * 0.5f
        );
    }

    public float radius() {
        return max.sub(min).length() * 0.5f;
    }

    /**
     * Slab method ray-AABB intersection. Returns entry distance >= 0 or -1 on miss.
     */
    public float intersect(Ray ray) {
        float tMin = 0f;
        float tMax = Float.POSITIVE_INFINITY;

        float[] orig = {ray.origin.x, ray.origin.y, ray.origin.z};
        float[] dir = {ray.direction.x, ray.direction.y, ray.direction.z};
        float[] bMin = {min.x, min.y, min.z};
        float[] bMax = {max.x, max.y, max.z};

        for (int i = 0; i < 3; i++) {
            if (Math.abs(dir[i]) < 1e-6f) {
                if (orig[i] < bMin[i] || orig[i] > bMax[i]) {
                    return -1f;
                }
            } else {
                float invD = 1f / dir[i];
                float t1 = (bMin[i] - orig[i]) * invD;
                float t2 = (bMax[i] - orig[i]) * invD;
                if (t1 > t2) {
                    float tmp = t1;
                    t1 = t2;
                    t2 = tmp;
                }
                tMin = Math.max(tMin, t1);
                tMax = Math.min(tMax, t2);
                if (tMin > tMax) {
                    return -1f;
                }
            }
        }
        return tMin;
    }
}
