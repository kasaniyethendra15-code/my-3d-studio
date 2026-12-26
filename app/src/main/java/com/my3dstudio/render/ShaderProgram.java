package com.my3dstudio.render;

import android.opengl.GLES30;
import android.util.Log;

/**
 * Compiles, links, and cleanly disposes a GLSL ES 300 shader program.
 */
public final class ShaderProgram {
    private static final String TAG = "My3DStudio";

    private int programId;

    public ShaderProgram(String vertexSource, String fragmentSource) {
        int vs = compileShader(GLES30.GL_VERTEX_SHADER, vertexSource);
        int fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fragmentSource);
        programId = GLES30.glCreateProgram();
        GLES30.glAttachShader(programId, vs);
        GLES30.glAttachShader(programId, fs);
        GLES30.glLinkProgram(programId);

        int[] status = new int[1];
        GLES30.glGetProgramiv(programId, GLES30.GL_LINK_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES30.glGetProgramInfoLog(programId);
            GLES30.glDeleteProgram(programId);
            GLES30.glDeleteShader(vs);
            GLES30.glDeleteShader(fs);
            programId = 0;
            throw new IllegalStateException("Shader link failed: " + log);
        }
        // Shaders can be detached/deleted once linked into program
        GLES30.glDeleteShader(vs);
        GLES30.glDeleteShader(fs);
    }

    private static int compileShader(int type, String source) {
        int shader = GLES30.glCreateShader(type);
        GLES30.glShaderSource(shader, source);
        GLES30.glCompileShader(shader);
        int[] status = new int[1];
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0);
        if (status[0] == 0) {
            String log = GLES30.glGetShaderInfoLog(shader);
            Log.e(TAG, "Shader compile error: " + log);
            GLES30.glDeleteShader(shader);
            throw new IllegalStateException("Shader compile failed: " + log);
        }
        return shader;
    }

    public int getId() {
        return programId;
    }

    public void use() {
        GLES30.glUseProgram(programId);
    }

    public int getUniform(String name) {
        return GLES30.glGetUniformLocation(programId, name);
    }

    public void dispose() {
        if (programId != 0) {
            GLES30.glDeleteProgram(programId);
            programId = 0;
        }
    }
}
