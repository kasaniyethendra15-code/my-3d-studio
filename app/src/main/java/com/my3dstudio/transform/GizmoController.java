package com.my3dstudio.transform;

import com.my3dstudio.core.math.Ray;
import com.my3dstudio.core.math.Vec3;

/**
 * Interactive 3D Transform Gizmo state & ray-axis picking math (Move / Rotate / Scale).
 * Zero Android dependencies so axis picking is fully unit-tested on JVM.
 */
public final class GizmoController {
    public enum Tool {
        SELECT,
        MOVE,
        ROTATE,
        SCALE
    }

    public enum Axis {
        NONE,
        X,
        Y,
        Z
    }

    private Tool activeTool = Tool.SELECT;
    private Axis activeAxis = Axis.NONE;

    public Tool getActiveTool() {
        return activeTool;
    }

    public void setActiveTool(Tool tool) {
        this.activeTool = tool != null ? tool : Tool.SELECT;
        this.activeAxis = Axis.NONE;
    }

    public Axis getActiveAxis() {
        return activeAxis;
    }

    public void setActiveAxis(Axis axis) {
        this.activeAxis = axis != null ? axis : Axis.NONE;
    }

    public static Vec3 axisVector(Axis axis) {
        switch (axis) {
            case X: return new Vec3(1f, 0f, 0f);
            case Y: return new Vec3(0f, 1f, 0f);
            case Z: return new Vec3(0f, 0f, 1f);
            default: return new Vec3(0f, 0f, 0f);
        }
    }

    /**
     * Picks the closest axis handle (X, Y, Z) relative to gizmo origin within a generous touch threshold.
     */
    public Axis pickAxis(Ray ray, Vec3 origin, float gizmoLength) {
        if (activeTool == Tool.SELECT) return Axis.NONE;

        float bestDist = gizmoLength * 0.24f; // generous mobile touch hit radius
        Axis best = Axis.NONE;

        Axis[] axes = {Axis.X, Axis.Y, Axis.Z};
        for (Axis ax : axes) {
            Vec3 dir = axisVector(ax);
            if (activeTool == Tool.ROTATE) {
                float d = distanceToCircle(ray, origin, dir, gizmoLength * 0.85f);
                if (d < bestDist) {
                    bestDist = d;
                    best = ax;
                }
            } else {
                float d = distanceRayToSegment(ray, origin, origin.addScaled(dir, gizmoLength));
                if (d < bestDist) {
                    bestDist = d;
                    best = ax;
                }
            }
        }
        return best;
    }

    /**
     * Computes closest point parameter along world axis for dragging Move/Scale handles.
     */
    public static float projectRayOntoAxis(Ray ray, Vec3 origin, Vec3 axisDir) {
        Vec3 u = axisDir.normalized();
        Vec3 v = ray.direction.normalized();
        Vec3 w0 = origin.sub(ray.origin);
        float a = u.dot(u);
        float b = u.dot(v);
        float c = v.dot(v);
        float d = u.dot(w0);
        float e = v.dot(w0);
        float denom = a * c - b * b;
        if (Math.abs(denom) < 1e-5f) {
            return 0f;
        }
        return (b * e - c * d) / denom;
    }

    private static float distanceRayToSegment(Ray ray, Vec3 a, Vec3 b) {
        Vec3 seg = b.sub(a);
        float segLen = seg.length();
        if (segLen < 1e-5f) return Float.POSITIVE_INFINITY;
        Vec3 u = seg.scale(1f / segLen);
        Vec3 v = ray.direction;
        Vec3 w0 = a.sub(ray.origin);
        float bDot = u.dot(v);
        float dDot = u.dot(w0);
        float eDot = v.dot(w0);
        float denom = 1f - bDot * bDot;
        float sc;
        float tc;
        if (Math.abs(denom) < 1e-5f) {
            sc = 0f;
            tc = eDot;
        } else {
            sc = (bDot * eDot - dDot) / denom;
            sc = Math.max(0f, Math.min(segLen, sc));
            tc = Math.max(0f, eDot + bDot * sc);
        }
        Vec3 pSeg = a.addScaled(u, sc);
        Vec3 pRay = ray.pointAt(tc);
        return pSeg.distanceTo(pRay);
    }

    private static float distanceToCircle(Ray ray, Vec3 center, Vec3 normal, float radius) {
        float denom = ray.direction.dot(normal);
        if (Math.abs(denom) < 1e-4f) return Float.POSITIVE_INFINITY;
        float t = center.sub(ray.origin).dot(normal) / denom;
        if (t < 0f) return Float.POSITIVE_INFINITY;
        Vec3 hit = ray.pointAt(t);
        float r = hit.distanceTo(center);
        return Math.abs(r - radius);
    }
}
