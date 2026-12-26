package com.my3dstudio.core.math;

/**
 * Column-major 4x4 matrix compatible with OpenGL ES / GLSL uniforms without android.opengl dependencies,
 * allowing fast JVM unit tests.
 */
public final class Mat4 {
    public final float[] m = new float[16];

    public Mat4() {
        setIdentity();
    }

    public Mat4(float[] src) {
        System.arraycopy(src, 0, m, 0, 16);
    }

    public Mat4 setIdentity() {
        for (int i = 0; i < 16; i++) {
            m[i] = (i % 5 == 0) ? 1f : 0f;
        }
        return this;
    }

    public Mat4 copy() {
        return new Mat4(m);
    }

    public Mat4 set(Mat4 other) {
        System.arraycopy(other.m, 0, m, 0, 16);
        return this;
    }

    public static Mat4 identity() {
        return new Mat4();
    }

    public static Mat4 translation(float tx, float ty, float tz) {
        Mat4 r = new Mat4();
        r.m[12] = tx;
        r.m[13] = ty;
        r.m[14] = tz;
        return r;
    }

    public static Mat4 scale(float sx, float sy, float sz) {
        Mat4 r = new Mat4();
        r.m[0] = sx;
        r.m[5] = sy;
        r.m[10] = sz;
        return r;
    }

    public static Mat4 composeTRS(Vec3 pos, Quat rot, Vec3 scale) {
        Mat4 r = rot.toMat4();
        float[] d = r.m;
        d[0] *= scale.x;
        d[1] *= scale.x;
        d[2] *= scale.x;

        d[4] *= scale.y;
        d[5] *= scale.y;
        d[6] *= scale.y;

        d[8] *= scale.z;
        d[9] *= scale.z;
        d[10] *= scale.z;

        d[12] = pos.x;
        d[13] = pos.y;
        d[14] = pos.z;
        d[15] = 1f;
        return r;
    }

    public static Mat4 multiply(Mat4 a, Mat4 b, Mat4 out) {
        float[] am = a.m;
        float[] bm = b.m;
        float[] rm = (out == a || out == b) ? new float[16] : out.m;
        for (int col = 0; col < 4; col++) {
            int c4 = col * 4;
            float b0 = bm[c4];
            float b1 = bm[c4 + 1];
            float b2 = bm[c4 + 2];
            float b3 = bm[c4 + 3];
            rm[c4]     = am[0] * b0 + am[4] * b1 + am[8]  * b2 + am[12] * b3;
            rm[c4 + 1] = am[1] * b0 + am[5] * b1 + am[9]  * b2 + am[13] * b3;
            rm[c4 + 2] = am[2] * b0 + am[6] * b1 + am[10] * b2 + am[14] * b3;
            rm[c4 + 3] = am[3] * b0 + am[7] * b1 + am[11] * b2 + am[15] * b3;
        }
        if (rm != out.m) {
            System.arraycopy(rm, 0, out.m, 0, 16);
        }
        return out;
    }

    public Mat4 multiply(Mat4 other) {
        Mat4 out = new Mat4();
        return multiply(this, other, out);
    }

    public Vec4 transform(Vec4 v) {
        return new Vec4(
                m[0] * v.x + m[4] * v.y + m[8]  * v.z + m[12] * v.w,
                m[1] * v.x + m[5] * v.y + m[9]  * v.z + m[13] * v.w,
                m[2] * v.x + m[6] * v.y + m[10] * v.z + m[14] * v.w,
                m[3] * v.x + m[7] * v.y + m[11] * v.z + m[15] * v.w
        );
    }

    public Vec3 transformPoint(Vec3 p) {
        float w = m[3] * p.x + m[7] * p.y + m[11] * p.z + m[15];
        float invW = (Math.abs(w) > 1e-6f) ? 1f / w : 1f;
        return new Vec3(
                (m[0] * p.x + m[4] * p.y + m[8]  * p.z + m[12]) * invW,
                (m[1] * p.x + m[5] * p.y + m[9]  * p.z + m[13]) * invW,
                (m[2] * p.x + m[6] * p.y + m[10] * p.z + m[14]) * invW
        );
    }

    public static Mat4 perspective(float fovYDeg, float aspect, float near, float far) {
        float f = (float) (1.0 / Math.tan(Math.toRadians(fovYDeg) * 0.5));
        float safeAspect = Math.max(aspect, 1e-4f);
        float nf = 1f / (near - far);
        Mat4 r = new Mat4();
        float[] d = r.m;
        for (int i = 0; i < 16; i++) d[i] = 0f;
        d[0] = f / safeAspect;
        d[5] = f;
        d[10] = (far + near) * nf;
        d[11] = -1f;
        d[14] = (2f * far * near) * nf;
        return r;
    }

    public static Mat4 ortho(float left, float right, float bottom, float top, float near, float far) {
        Mat4 r = new Mat4();
        float[] d = r.m;
        for (int i = 0; i < 16; i++) d[i] = 0f;
        float rl = 1f / (right - left);
        float tb = 1f / (top - bottom);
        float fn = 1f / (far - near);
        d[0] = 2f * rl;
        d[5] = 2f * tb;
        d[10] = -2f * fn;
        d[12] = -(right + left) * rl;
        d[13] = -(top + bottom) * tb;
        d[14] = -(far + near) * fn;
        d[15] = 1f;
        return r;
    }

    public static Mat4 lookAt(Vec3 eye, Vec3 target, Vec3 up) {
        Vec3 f = target.sub(eye).normalized();
        Vec3 s = f.cross(up).normalized();
        if (s.lengthSq() < 1e-6f) {
            // Fallback up vector when looking straight along +Y / -Y
            s = f.cross(new Vec3(0f, 0f, 1f)).normalized();
        }
        Vec3 u = s.cross(f);

        Mat4 r = new Mat4();
        float[] d = r.m;
        d[0] = s.x;  d[4] = s.y;  d[8]  = s.z;  d[12] = -s.dot(eye);
        d[1] = u.x;  d[5] = u.y;  d[9]  = u.z;  d[13] = -u.dot(eye);
        d[2] = -f.x; d[6] = -f.y; d[10] = -f.z; d[14] =  f.dot(eye);
        d[3] = 0f;   d[7] = 0f;   d[11] = 0f;   d[15] = 1f;
        return r;
    }

    /**
     * Full 4x4 matrix inversion (cofactor expansion). Returns null if singular.
     */
    public Mat4 inverted() {
        float[] a = this.m;
        float[] inv = new float[16];

        inv[0] = a[5] * a[10] * a[15] - a[5] * a[11] * a[14] - a[9] * a[6] * a[15]
                + a[9] * a[7] * a[14] + a[13] * a[6] * a[11] - a[13] * a[7] * a[10];
        inv[4] = -a[4] * a[10] * a[15] + a[4] * a[11] * a[14] + a[8] * a[6] * a[15]
                - a[8] * a[7] * a[14] - a[12] * a[6] * a[11] + a[12] * a[7] * a[10];
        inv[8] = a[4] * a[9] * a[15] - a[4] * a[11] * a[13] - a[8] * a[5] * a[15]
                + a[8] * a[7] * a[13] + a[12] * a[5] * a[11] - a[12] * a[7] * a[9];
        inv[12] = -a[4] * a[9] * a[14] + a[4] * a[10] * a[13] + a[8] * a[5] * a[14]
                - a[8] * a[6] * a[13] - a[12] * a[5] * a[10] + a[12] * a[6] * a[9];

        inv[1] = -a[1] * a[10] * a[15] + a[1] * a[11] * a[14] + a[9] * a[2] * a[15]
                - a[9] * a[3] * a[14] - a[13] * a[2] * a[11] + a[13] * a[3] * a[10];
        inv[5] = a[0] * a[10] * a[15] - a[0] * a[11] * a[14] - a[8] * a[2] * a[15]
                + a[8] * a[3] * a[14] + a[12] * a[2] * a[11] - a[12] * a[3] * a[10];
        inv[9] = -a[0] * a[9] * a[15] + a[0] * a[11] * a[13] + a[8] * a[1] * a[15]
                - a[8] * a[3] * a[13] - a[12] * a[1] * a[11] + a[12] * a[3] * a[9];
        inv[13] = a[0] * a[9] * a[14] - a[0] * a[10] * a[13] - a[8] * a[1] * a[14]
                + a[8] * a[2] * a[13] + a[12] * a[1] * a[10] - a[12] * a[2] * a[9];

        inv[2] = a[1] * a[6] * a[15] - a[1] * a[7] * a[14] - a[5] * a[2] * a[15]
                + a[5] * a[3] * a[14] + a[13] * a[2] * a[7] - a[13] * a[3] * a[6];
        inv[6] = -a[0] * a[6] * a[15] + a[0] * a[7] * a[14] + a[4] * a[2] * a[15]
                - a[4] * a[3] * a[14] - a[12] * a[2] * a[7] + a[12] * a[3] * a[6];
        inv[10] = a[0] * a[5] * a[15] - a[0] * a[7] * a[13] - a[4] * a[1] * a[15]
                + a[4] * a[3] * a[13] + a[12] * a[1] * a[7] - a[12] * a[3] * a[5];
        inv[14] = -a[0] * a[5] * a[14] + a[0] * a[6] * a[13] + a[4] * a[1] * a[14]
                - a[4] * a[2] * a[13] - a[12] * a[1] * a[6] + a[12] * a[2] * a[5];

        inv[3] = -a[1] * a[6] * a[11] + a[1] * a[7] * a[10] + a[5] * a[2] * a[11]
                - a[5] * a[3] * a[10] - a[9] * a[2] * a[7] + a[9] * a[3] * a[6];
        inv[7] = a[0] * a[6] * a[11] - a[0] * a[7] * a[10] - a[4] * a[2] * a[11]
                + a[4] * a[3] * a[10] + a[8] * a[2] * a[7] - a[8] * a[3] * a[6];
        inv[11] = -a[0] * a[5] * a[11] + a[0] * a[7] * a[9] + a[4] * a[1] * a[11]
                - a[4] * a[3] * a[9] - a[8] * a[1] * a[7] + a[8] * a[3] * a[5];
        inv[15] = a[0] * a[5] * a[10] - a[0] * a[6] * a[9] - a[4] * a[1] * a[10]
                + a[4] * a[2] * a[9] + a[8] * a[1] * a[6] - a[8] * a[2] * a[5];

        float det = a[0] * inv[0] + a[1] * inv[4] + a[2] * inv[8] + a[3] * inv[12];
        if (Math.abs(det) < 1e-8f) {
            return null;
        }
        float invDet = 1f / det;
        for (int i = 0; i < 16; i++) {
            inv[i] *= invDet;
        }
        return new Mat4(inv);
    }

    /**
     * Upper-left 3x3 normal matrix (inverse transpose of model matrix), returned as float[9].
     */
    public float[] normalMatrix3() {
        Mat4 inv = inverted();
        if (inv == null) {
            return new float[]{1, 0, 0, 0, 1, 0, 0, 0, 1};
        }
        // Transpose of upper-left 3x3 of inverse
        float[] d = inv.m;
        return new float[]{
                d[0], d[4], d[8],
                d[1], d[5], d[9],
                d[2], d[6], d[10]
        };
    }
}
