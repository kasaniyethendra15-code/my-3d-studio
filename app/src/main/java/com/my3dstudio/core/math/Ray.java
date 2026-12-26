package com.my3dstudio.core.math;

/**
 * 3D ray for object selection, sculpting hits, and gizmo picking.
 */
public final class Ray {
    public final Vec3 origin;
    public final Vec3 direction;

    public Ray(Vec3 origin, Vec3 direction) {
        this.origin = origin.copy();
        this.direction = direction.normalized();
    }

    public Vec3 pointAt(float t) {
        return origin.addScaled(direction, t);
    }
}
