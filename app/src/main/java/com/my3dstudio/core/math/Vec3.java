package com.my3dstudio.core.math;

/**
 * Immutable-friendly 3D vector (right-handed Y-up convention, matching OpenGL ES & glTF 2.0).
 */
public final class Vec3 {
    public float x;
    public float y;
    public float z;

    public Vec3() {
        this(0f, 0f, 0f);
    }

    public Vec3(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
    }

    public Vec3(Vec3 other) {
        this(other.x, other.y, other.z);
    }

    public Vec3 set(float x, float y, float z) {
        this.x = x;
        this.y = y;
        this.z = z;
        return this;
    }

    public Vec3 set(Vec3 other) {
        this.x = other.x;
        this.y = other.y;
        this.z = other.z;
        return this;
    }

    public Vec3 copy() {
        return new Vec3(x, y, z);
    }

    public Vec3 add(Vec3 o) {
        return new Vec3(x + o.x, y + o.y, z + o.z);
    }

    public Vec3 addScaled(Vec3 o, float s) {
        return new Vec3(x + o.x * s, y + o.y * s, z + o.z * s);
    }

    public Vec3 sub(Vec3 o) {
        return new Vec3(x - o.x, y - o.y, z - o.z);
    }

    public Vec3 scale(float s) {
        return new Vec3(x * s, y * s, z * s);
    }

    public float dot(Vec3 o) {
        return x * o.x + y * o.y + z * o.z;
    }

    public Vec3 cross(Vec3 o) {
        return new Vec3(
                y * o.z - z * o.y,
                z * o.x - x * o.z,
                x * o.y - y * o.x
        );
    }

    public float lengthSq() {
        return x * x + y * y + z * z;
    }

    public float length() {
        return (float) Math.sqrt(lengthSq());
    }

    public Vec3 normalized() {
        float len = length();
        if (len < 1e-6f) {
            return new Vec3(0f, 0f, 0f);
        }
        float inv = 1f / len;
        return new Vec3(x * inv, y * inv, z * inv);
    }

    public void normalizeInPlace() {
        float len = length();
        if (len > 1e-6f) {
            float inv = 1f / len;
            x *= inv;
            y *= inv;
            z *= inv;
        }
    }

    public float distanceTo(Vec3 o) {
        float dx = x - o.x;
        float dy = y - o.y;
        float dz = z - o.z;
        return (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
    }

    @Override
    public String toString() {
        return "Vec3(" + x + ", " + y + ", " + z + ")";
    }
}
