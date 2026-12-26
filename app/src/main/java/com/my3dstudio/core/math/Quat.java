package com.my3dstudio.core.math;

/**
 * Unit quaternion for gimbal-free 3D rotations.
 */
public final class Quat {
    public float x;
    public float y;
    public float z;
    public float w;

    public Quat() {
        this(0f, 0f, 0f, 1f);
    }

    public Quat(float x, float y, float z, float w) {
        this.x = x;
        this.y = y;
        this.z = z;
        this.w = w;
    }

    public static Quat identity() {
        return new Quat(0f, 0f, 0f, 1f);
    }

    public static Quat fromEulerDegrees(float pitchDeg, float yawDeg, float rollDeg) {
        double p = Math.toRadians(pitchDeg) * 0.5;
        double y = Math.toRadians(yawDeg) * 0.5;
        double r = Math.toRadians(rollDeg) * 0.5;

        double cp = Math.cos(p), sp = Math.sin(p);
        double cy = Math.cos(y), sy = Math.sin(y);
        double cr = Math.cos(r), sr = Math.sin(r);

        // YXZ rotation order (yaw around Y, pitch around X, roll around Z)
        float qw = (float) (cy * cp * cr + sy * sp * sr);
        float qx = (float) (cy * sp * cr + sy * cp * sr);
        float qy = (float) (sy * cp * cr - cy * sp * sr);
        float qz = (float) (cy * cp * sr - sy * sp * cr);
        return new Quat(qx, qy, qz, qw).normalized();
    }

    public static Quat fromAxisAngle(Vec3 axis, float angleDeg) {
        Vec3 n = axis.normalized();
        double half = Math.toRadians(angleDeg) * 0.5;
        float s = (float) Math.sin(half);
        float c = (float) Math.cos(half);
        return new Quat(n.x * s, n.y * s, n.z * s, c);
    }

    public Quat normalized() {
        float len = (float) Math.sqrt(x * x + y * y + z * z + w * w);
        if (len < 1e-6f) {
            return identity();
        }
        float inv = 1f / len;
        return new Quat(x * inv, y * inv, z * inv, w * inv);
    }

    public Quat multiply(Quat o) {
        return new Quat(
                w * o.x + x * o.w + y * o.z - z * o.y,
                w * o.y - x * o.z + y * o.w + z * o.x,
                w * o.z + x * o.y - y * o.x + z * o.w,
                w * o.w - x * o.x - y * o.y - z * o.z
        );
    }

    public Vec3 rotate(Vec3 v) {
        float ux = x, uy = y, uz = z;
        float dotUV = ux * v.x + uy * v.y + uz * v.z;
        float dotUU = ux * ux + uy * uy + uz * uz;
        float cx = uy * v.z - uz * v.y;
        float cy = uz * v.x - ux * v.z;
        float cz = ux * v.y - uy * v.x;
        float s = w * w - dotUU;
        return new Vec3(
                2f * dotUV * ux + s * v.x + 2f * w * cx,
                2f * dotUV * uy + s * v.y + 2f * w * cy,
                2f * dotUV * uz + s * v.z + 2f * w * cz
        );
    }

    public Mat4 toMat4() {
        Quat q = normalized();
        float xx = q.x * q.x, yy = q.y * q.y, zz = q.z * q.z;
        float xy = q.x * q.y, xz = q.x * q.z, yz = q.y * q.z;
        float wx = q.w * q.x, wy = q.w * q.y, wz = q.w * q.z;

        Mat4 m = new Mat4();
        float[] d = m.m;
        d[0] = 1f - 2f * (yy + zz);
        d[1] = 2f * (xy + wz);
        d[2] = 2f * (xz - wy);
        d[3] = 0f;

        d[4] = 2f * (xy - wz);
        d[5] = 1f - 2f * (xx + zz);
        d[6] = 2f * (yz + wx);
        d[7] = 0f;

        d[8] = 2f * (xz + wy);
        d[9] = 2f * (yz - wx);
        d[10] = 1f - 2f * (xx + yy);
        d[11] = 0f;

        d[12] = 0f;
        d[13] = 0f;
        d[14] = 0f;
        d[15] = 1f;
        return m;
    }
}
