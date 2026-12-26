package com.my3dstudio.render;

import android.opengl.GLES30;

import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.transform.GizmoController;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders interactive 3D Transform Gizmos (Move shafts + tips, Rotate rings, Scale shafts + cubes)
 * on top of the selected object with clear X/Y/Z colors and amber active-axis feedback.
 */
public final class GizmoRenderer {
    private static final int RING_SEGMENTS = 48;

    private int lineVao;
    private int lineVbo;

    public GizmoRenderer() {
        int[] vaos = new int[1];
        int[] vbos = new int[1];
        GLES30.glGenVertexArrays(1, vaos, 0);
        GLES30.glGenBuffers(1, vbos, 0);
        lineVao = vaos[0];
        lineVbo = vbos[0];
    }

    public void draw(
            ShaderProgram wireShader,
            Mat4 vp,
            Vec3 origin,
            float size,
            GizmoController.Tool tool,
            GizmoController.Axis activeAxis
    ) {
        if (tool == GizmoController.Tool.SELECT || origin == null) return;

        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        wireShader.use();
        GLES30.glUniformMatrix4fv(wireShader.getUniform("uMVP"), 1, false, vp.m, 0);

        GLES30.glBindVertexArray(lineVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, lineVbo);
        GLES30.glEnableVertexAttribArray(0);

        GizmoController.Axis[] axes = {GizmoController.Axis.X, GizmoController.Axis.Y, GizmoController.Axis.Z};
        for (GizmoController.Axis ax : axes) {
            boolean hot = (ax == activeAxis);
            if (hot) {
                GLES30.glUniform4f(wireShader.getUniform("uColor"), 0.98f, 0.72f, 0.24f, 1.0f);
            } else if (ax == GizmoController.Axis.X) {
                GLES30.glUniform4f(wireShader.getUniform("uColor"), 0.92f, 0.32f, 0.32f, 0.98f);
            } else if (ax == GizmoController.Axis.Y) {
                GLES30.glUniform4f(wireShader.getUniform("uColor"), 0.32f, 0.82f, 0.45f, 0.98f);
            } else {
                GLES30.glUniform4f(wireShader.getUniform("uColor"), 0.32f, 0.58f, 0.95f, 0.98f);
            }

            List<Float> verts = new ArrayList<>();
            if (tool == GizmoController.Tool.ROTATE) {
                buildRing(verts, origin, ax, size * 0.85f);
            } else {
                buildAxisArrowOrHandle(verts, origin, ax, size, tool == GizmoController.Tool.SCALE);
            }
            FloatBuffer fb = toBuffer(verts);
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, fb.capacity() * 4, fb, GLES30.GL_DYNAMIC_DRAW);
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0);
            GLES30.glLineWidth(hot ? 6f : 4f);
            GLES30.glDrawArrays(GLES30.GL_LINES, 0, verts.size() / 3);
        }

        GLES30.glLineWidth(1f);
        GLES30.glBindVertexArray(0);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
    }

    private static void buildAxisArrowOrHandle(List<Float> v, Vec3 o, GizmoController.Axis ax, float len, boolean boxTip) {
        Vec3 dir = GizmoController.axisVector(ax);
        Vec3 end = o.addScaled(dir, len);
        addSeg(v, o, end);

        Vec3 perp1 = (ax == GizmoController.Axis.Y) ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0);
        Vec3 perp2 = dir.cross(perp1).normalized();
        float t = len * 0.14f;

        if (boxTip) {
            float hs = t * 0.45f;
            Vec3 c = end;
            Vec3 p0 = c.addScaled(perp1, -hs).addScaled(perp2, -hs);
            Vec3 p1 = c.addScaled(perp1,  hs).addScaled(perp2, -hs);
            Vec3 p2 = c.addScaled(perp1,  hs).addScaled(perp2,  hs);
            Vec3 p3 = c.addScaled(perp1, -hs).addScaled(perp2,  hs);
            addSeg(v, p0, p1); addSeg(v, p1, p2); addSeg(v, p2, p3); addSeg(v, p3, p0);
        } else {
            Vec3 base = o.addScaled(dir, len * 0.80f);
            addSeg(v, end, base.addScaled(perp1,  t * 0.45f));
            addSeg(v, end, base.addScaled(perp1, -t * 0.45f));
            addSeg(v, end, base.addScaled(perp2,  t * 0.45f));
            addSeg(v, end, base.addScaled(perp2, -t * 0.45f));
        }
    }

    private static void buildRing(List<Float> v, Vec3 o, GizmoController.Axis ax, float r) {
        Vec3 u = (ax == GizmoController.Axis.X) ? new Vec3(0, 1, 0) : new Vec3(1, 0, 0);
        Vec3 w = GizmoController.axisVector(ax).cross(u).normalized();
        for (int i = 0; i < RING_SEGMENTS; i++) {
            double a0 = (double) i / RING_SEGMENTS * Math.PI * 2.0;
            double a1 = (double) (i + 1) / RING_SEGMENTS * Math.PI * 2.0;
            Vec3 p0 = o.addScaled(u, (float) Math.cos(a0) * r).addScaled(w, (float) Math.sin(a0) * r);
            Vec3 p1 = o.addScaled(u, (float) Math.cos(a1) * r).addScaled(w, (float) Math.sin(a1) * r);
            addSeg(v, p0, p1);
        }
    }

    private static void addSeg(List<Float> v, Vec3 a, Vec3 b) {
        v.add(a.x); v.add(a.y); v.add(a.z);
        v.add(b.x); v.add(b.y); v.add(b.z);
    }

    private static FloatBuffer toBuffer(List<Float> list) {
        FloatBuffer fb = ByteBuffer.allocateDirect(list.size() * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        for (float f : list) fb.put(f);
        fb.position(0);
        return fb;
    }

    public void dispose() {
        GLES30.glDeleteVertexArrays(1, new int[]{lineVao}, 0);
        GLES30.glDeleteBuffers(1, new int[]{lineVbo}, 0);
        lineVao = lineVbo = 0;
    }
}
