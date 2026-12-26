package com.my3dstudio.render;

import android.opengl.GLES30;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.ArrayList;
import java.util.List;

/**
 * Renders the studio reference ground grid (minor 1m lines, major 5m lines, smooth distance fade)
 * and RGB world axes (X red, Y green, Z blue).
 */
public final class GridRenderer {
    private static final float HALF_EXTENT = 20.0f;
    private static final float STEP = 1.0f;

    private int gridVao;
    private int gridVbo;
    private int gridVertexCount;

    private int axisVao;
    private int axisVbo;
    private int axisVertexCount;

    public GridRenderer() {
        buildGrid();
        buildAxes();
    }

    private void buildGrid() {
        // Interleaved: pos (x, y, z) + rgba (r, g, b, a)
        List<Float> verts = new ArrayList<>();
        int count = (int) (HALF_EXTENT / STEP);
        for (int i = -count; i <= count; i++) {
            float pos = i * STEP;
            if (i == 0) {
                // Skip main center lines; drawn explicitly as colored XYZ axes
                continue;
            }
            boolean major = (i % 5 == 0);
            float c = major ? 0.36f : 0.23f;
            float a = major ? 0.65f : 0.40f;

            // Parallel to Z
            addVertex(verts, pos, 0f, -HALF_EXTENT, c, c + 0.01f, c + 0.04f, a);
            addVertex(verts, pos, 0f,  HALF_EXTENT, c, c + 0.01f, c + 0.04f, a);
            // Parallel to X
            addVertex(verts, -HALF_EXTENT, 0f, pos, c, c + 0.01f, c + 0.04f, a);
            addVertex(verts,  HALF_EXTENT, 0f, pos, c, c + 0.01f, c + 0.04f, a);
        }

        gridVertexCount = verts.size() / 7;
        FloatBuffer buf = toBuffer(verts);

        int[] vaos = new int[1];
        int[] vbos = new int[1];
        GLES30.glGenVertexArrays(1, vaos, 0);
        GLES30.glGenBuffers(1, vbos, 0);
        gridVao = vaos[0];
        gridVbo = vbos[0];

        GLES30.glBindVertexArray(gridVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, gridVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, buf.capacity() * 4, buf, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 7 * 4, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 7 * 4, 3 * 4);
        GLES30.glBindVertexArray(0);
    }

    private void buildAxes() {
        List<Float> verts = new ArrayList<>();
        // X axis (Red)
        addVertex(verts, -HALF_EXTENT, 0.002f, 0f, 0.88f, 0.30f, 0.30f, 0.88f);
        addVertex(verts,  HALF_EXTENT, 0.002f, 0f, 0.88f, 0.30f, 0.30f, 0.88f);
        // Z axis (Blue)
        addVertex(verts, 0f, 0.002f, -HALF_EXTENT, 0.29f, 0.56f, 0.90f, 0.88f);
        addVertex(verts, 0f, 0.002f,  HALF_EXTENT, 0.29f, 0.56f, 0.90f, 0.88f);
        // +Y Up indicator (Green, subtle height marker at origin)
        addVertex(verts, 0f, 0f, 0f, 0.32f, 0.78f, 0.45f, 0.95f);
        addVertex(verts, 0f, 2.2f, 0f, 0.32f, 0.78f, 0.45f, 0.20f);

        axisVertexCount = verts.size() / 7;
        FloatBuffer buf = toBuffer(verts);

        int[] vaos = new int[1];
        int[] vbos = new int[1];
        GLES30.glGenVertexArrays(1, vaos, 0);
        GLES30.glGenBuffers(1, vbos, 0);
        axisVao = vaos[0];
        axisVbo = vbos[0];

        GLES30.glBindVertexArray(axisVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, axisVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, buf.capacity() * 4, buf, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 7 * 4, 0);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 4, GLES30.GL_FLOAT, false, 7 * 4, 3 * 4);
        GLES30.glBindVertexArray(0);
    }

    public void draw(ShaderProgram lineShader, float[] vpMatrix) {
        lineShader.use();
        GLES30.glUniformMatrix4fv(lineShader.getUniform("uVP"), 1, false, vpMatrix, 0);
        GLES30.glUniform1f(lineShader.getUniform("uFadeDist"), HALF_EXTENT);

        GLES30.glEnable(GLES30.GL_BLEND);
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
        GLES30.glDepthMask(false);

        GLES30.glBindVertexArray(gridVao);
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, gridVertexCount);

        GLES30.glBindVertexArray(axisVao);
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, axisVertexCount);

        GLES30.glBindVertexArray(0);
        GLES30.glDepthMask(true);
        GLES30.glDisable(GLES30.GL_BLEND);
    }

    public void dispose() {
        GLES30.glDeleteVertexArrays(2, new int[]{gridVao, axisVao}, 0);
        GLES30.glDeleteBuffers(2, new int[]{gridVbo, axisVbo}, 0);
        gridVao = axisVao = gridVbo = axisVbo = 0;
    }

    private static void addVertex(List<Float> list, float x, float y, float z, float r, float g, float b, float a) {
        list.add(x); list.add(y); list.add(z);
        list.add(r); list.add(g); list.add(b); list.add(a);
    }

    private static FloatBuffer toBuffer(List<Float> list) {
        FloatBuffer fb = ByteBuffer.allocateDirect(list.size() * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        for (float v : list) fb.put(v);
        fb.position(0);
        return fb;
    }
}
