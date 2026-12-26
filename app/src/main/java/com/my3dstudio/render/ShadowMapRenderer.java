package com.my3dstudio.render;

import android.opengl.GLES30;
import android.util.Log;

import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Vec3;

/**
 * Hardware-accelerated OpenGL ES 3.0 depth-texture shadow map (1024x1024)
 * driven by the active Key Sun directional light, using GL_DEPTH_COMPONENT16
 * for broad Adreno / Mali / PowerVR driver compatibility.
 */
public final class ShadowMapRenderer {
    private static final String TAG = "My3DStudio";
    public static final int SHADOW_SIZE = 1024;

    private static final String DEPTH_VERT =
            "#version 300 es\n" +
            "layout(location = 0) in vec3 aPos;\n" +
            "uniform mat4 uLightMVP;\n" +
            "void main() {\n" +
            "  gl_Position = uLightMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String DEPTH_FRAG =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "void main() {\n" +
            "  // Depth written automatically to GL_DEPTH_ATTACHMENT\n" +
            "}\n";

    private int fbo;
    private int depthTex;
    private ShaderProgram depthShader;
    private boolean ready = false;
    private final Mat4 lightVP = Mat4.identity();

    public ShadowMapRenderer() {
        init();
    }

    private void init() {
        depthShader = new ShaderProgram(DEPTH_VERT, DEPTH_FRAG);

        int[] fbos = new int[1];
        int[] texs = new int[1];
        GLES30.glGenFramebuffers(1, fbos, 0);
        GLES30.glGenTextures(1, texs, 0);
        fbo = fbos[0];
        depthTex = texs[0];

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, depthTex);
        GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_DEPTH_COMPONENT16,
                SHADOW_SIZE, SHADOW_SIZE, 0, GLES30.GL_DEPTH_COMPONENT, GLES30.GL_UNSIGNED_SHORT, null);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_NEAREST);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_NEAREST);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_CLAMP_TO_EDGE);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_CLAMP_TO_EDGE);

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo);
        GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_TEXTURE_2D, depthTex, 0);
        GLES30.glDrawBuffers(1, new int[]{GLES30.GL_NONE}, 0);
        GLES30.glReadBuffer(GLES30.GL_NONE);

        int status = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER);
        ready = (status == GLES30.GL_FRAMEBUFFER_COMPLETE);
        if (!ready) {
            Log.w(TAG, "Shadow FBO incomplete (status=" + status + "); shadows disabled gracefully.");
        }

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);
    }

    public boolean isReady() {
        return ready;
    }

    public int getDepthTextureId() {
        return depthTex;
    }

    public Mat4 getLightViewProjection() {
        return lightVP;
    }

    public void beginShadowPass(Vec3 lightDir) {
        if (!ready) return;
        Vec3 dir = lightDir.normalized();
        Vec3 lightPos = dir.scale(-18.0f);
        Vec3 up = Math.abs(dir.y) > 0.92f ? new Vec3(0f, 0f, 1f) : new Vec3(0f, 1f, 0f);
        Mat4 view = Mat4.lookAt(lightPos, new Vec3(0f, 0.5f, 0f), up);
        Mat4 proj = Mat4.ortho(-10.5f, 10.5f, -10.5f, 10.5f, 1.0f, 42.0f);
        Mat4.multiply(proj, view, lightVP);

        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo);
        GLES30.glViewport(0, 0, SHADOW_SIZE, SHADOW_SIZE);
        GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        // Cull front faces during shadow pass to greatly reduce self-shadow acne
        GLES30.glCullFace(GLES30.GL_FRONT);
        depthShader.use();
    }

    public void setModelMatrix(Mat4 model) {
        if (!ready) return;
        Mat4 lightMvp = Mat4.identity();
        Mat4.multiply(lightVP, model, lightMvp);
        GLES30.glUniformMatrix4fv(depthShader.getUniform("uLightMVP"), 1, false, lightMvp.m, 0);
    }

    public void endShadowPass(int viewportW, int viewportH) {
        if (!ready) return;
        GLES30.glCullFace(GLES30.GL_BACK);
        GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0);
        GLES30.glViewport(0, 0, viewportW, viewportH);
    }

    public void dispose() {
        if (depthShader != null) {
            depthShader.dispose();
            depthShader = null;
        }
        if (fbo != 0) {
            GLES30.glDeleteFramebuffers(1, new int[]{fbo}, 0);
            fbo = 0;
        }
        if (depthTex != 0) {
            GLES30.glDeleteTextures(1, new int[]{depthTex}, 0);
            depthTex = 0;
        }
        ready = false;
    }
}
