package com.my3dstudio.render;

import android.opengl.GLES30;
import com.my3dstudio.mesh.MeshData;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.nio.IntBuffer;

/**
 * GPU-resident VAO/VBO/IBO representation of a {@link MeshData} object,
 * including positions (location 0), normals (location 1), and UVs (location 2).
 */
public final class GpuMesh {
    public final int meshVersion;
    private int vao;
    private int wireVao;
    private int posVbo;
    private int normVbo;
    private int uvVbo;
    private int triIbo;
    private int wireIbo;
    private int triIndexCount;
    private int wireIndexCount;

    public GpuMesh(MeshData data, int meshVersion) {
        this.meshVersion = meshVersion;
        upload(data);
    }

    private void upload(MeshData data) {
        int[] vaos = new int[2];
        int[] bufs = new int[5];
        GLES30.glGenVertexArrays(2, vaos, 0);
        GLES30.glGenBuffers(5, bufs, 0);
        vao = vaos[0];
        wireVao = vaos[1];
        posVbo = bufs[0];
        normVbo = bufs[1];
        uvVbo = bufs[2];
        triIbo = bufs[3];
        wireIbo = bufs[4];

        FloatBuffer posBuf = toFloatBuffer(data.positions);
        FloatBuffer normBuf = toFloatBuffer(data.normals);
        FloatBuffer uvBuf = toFloatBuffer(data.uvs);
        IntBuffer triBuf = toIntBuffer(data.indices);
        IntBuffer wireBuf = toIntBuffer(data.wireIndices);

        triIndexCount = data.indices.length;
        wireIndexCount = data.wireIndices.length;

        // Solid triangle VAO
        GLES30.glBindVertexArray(vao);

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, posVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, posBuf.capacity() * 4, posBuf, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0);

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, normVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, normBuf.capacity() * 4, normBuf, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(1);
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 0, 0);

        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, uvVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, uvBuf.capacity() * 4, uvBuf, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(2);
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 0, 0);

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, triIbo);
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, triBuf.capacity() * 4, triBuf, GLES30.GL_STATIC_DRAW);

        // Wireframe edge VAO (reuses posVbo)
        GLES30.glBindVertexArray(wireVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, posVbo);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0);

        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, wireIbo);
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, wireBuf.capacity() * 4, wireBuf, GLES30.GL_STATIC_DRAW);

        GLES30.glBindVertexArray(0);
    }

    public void drawTriangles() {
        if (vao == 0 || triIndexCount == 0) return;
        GLES30.glBindVertexArray(vao);
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, triIndexCount, GLES30.GL_UNSIGNED_INT, 0);
        GLES30.glBindVertexArray(0);
    }

    public void drawWireframe() {
        if (wireVao == 0 || wireIndexCount == 0) return;
        GLES30.glBindVertexArray(wireVao);
        GLES30.glDrawElements(GLES30.GL_LINES, wireIndexCount, GLES30.GL_UNSIGNED_INT, 0);
        GLES30.glBindVertexArray(0);
    }

    public void dispose() {
        if (vao != 0 || wireVao != 0) {
            GLES30.glDeleteVertexArrays(2, new int[]{vao, wireVao}, 0);
            vao = 0;
            wireVao = 0;
        }
        int[] bufs = {posVbo, normVbo, uvVbo, triIbo, wireIbo};
        GLES30.glDeleteBuffers(5, bufs, 0);
        posVbo = normVbo = uvVbo = triIbo = wireIbo = 0;
        triIndexCount = 0;
        wireIndexCount = 0;
    }

    private static FloatBuffer toFloatBuffer(float[] data) {
        FloatBuffer fb = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer();
        fb.put(data).position(0);
        return fb;
    }

    private static IntBuffer toIntBuffer(int[] data) {
        IntBuffer ib = ByteBuffer.allocateDirect(data.length * 4)
                .order(ByteOrder.nativeOrder())
                .asIntBuffer();
        ib.put(data).position(0);
        return ib;
    }
}
