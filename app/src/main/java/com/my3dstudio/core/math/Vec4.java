package com.my3dstudio.core.math;

/**
 * 4D vector for homogeneous coordinates and RGBA colors.
 */
public final class Vec4 {
    public float x;
    public float y;
    public float z;
    public float w;

    public Vec4() {
        this(0f, 0f, 0f, 1f);
    }

    public Vec4(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    public Vec4 set(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
        return this;
    }

    public float[] toArray() {
        return new float[]{x, y, z, w};
    }

    @Override
    public String toString() {
        return "Vec4(" + x + ", " + y + ", " + z + ", " + w + ")";
    }
}
