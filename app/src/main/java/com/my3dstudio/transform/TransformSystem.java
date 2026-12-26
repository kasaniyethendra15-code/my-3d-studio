package com.my3dstudio.transform;

import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Quat;
import com.my3dstudio.core.math.Vec3;

/**
 * TransformSystem component storing local TRS and cached local/world matrices with dirty-flag updates.
 */
public final class TransformSystem {
    private final Vec3 position = new Vec3(0f, 0f, 0f);
    private Quat rotation = Quat.identity();
    private final Vec3 rotationEulerDeg = new Vec3(0f, 0f, 0f);
    private final Vec3 scale = new Vec3(1f, 1f, 1f);

    private final Mat4 localMatrix = Mat4.identity();
    private final Mat4 worldMatrix = Mat4.identity();
    private boolean localDirty = true;

    public Vec3 getPosition() {
        return position.copy();
    }

    public void setPosition(float x, float y, float z) {
        position.set(x, y, z);
        localDirty = true;
    }

    public void setPosition(Vec3 p) {
        setPosition(p.x, p.y, p.z);
    }

    public Quat getRotation() {
        return rotation;
    }

    public Vec3 getRotationEulerDeg() {
        return rotationEulerDeg.copy();
    }

    public void setRotationEulerDeg(float pitchDeg, float yawDeg, float rollDeg) {
        rotationEulerDeg.set(pitchDeg, yawDeg, rollDeg);
        rotation = Quat.fromEulerDegrees(pitchDeg, yawDeg, rollDeg);
        localDirty = true;
    }

    public void setRotation(Quat q) {
        rotation = q.normalized();
        localDirty = true;
    }

    public Vec3 getScale() {
        return scale.copy();
    }

    public void setScale(float sx, float sy, float sz) {
        scale.set(sx, sy, sz);
        localDirty = true;
    }

    public void setScale(float uniform) {
        setScale(uniform, uniform, uniform);
    }

    public boolean isDirty() {
        return localDirty;
    }

    public Mat4 getLocalMatrix() {
        if (localDirty) {
            localMatrix.set(Mat4.composeTRS(position, rotation, scale));
            localDirty = false;
        }
        return localMatrix;
    }

    public Mat4 computeWorldMatrix(Mat4 parentWorld) {
        Mat4 local = getLocalMatrix();
        if (parentWorld == null) {
            worldMatrix.set(local);
        } else {
            Mat4.multiply(parentWorld, local, worldMatrix);
        }
        return worldMatrix;
    }

    public Mat4 getCachedWorldMatrix() {
        return worldMatrix;
    }
}
