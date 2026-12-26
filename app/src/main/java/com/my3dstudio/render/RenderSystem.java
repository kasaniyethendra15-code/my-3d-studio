package com.my3dstudio.render;

import android.graphics.Bitmap;
import android.opengl.GLES30;
import android.opengl.GLSurfaceView;
import android.opengl.GLUtils;
import android.util.Log;

import com.my3dstudio.camera.CameraManager;
import com.my3dstudio.core.CoreEngine;
import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.lighting.LightingSystem;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.material.TextureManager;
import com.my3dstudio.scene.SceneManager;
import com.my3dstudio.transform.GizmoController;
import com.my3dstudio.viewport.ViewportManager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import javax.microedition.khronos.egl.EGLConfig;
import javax.microedition.khronos.opengles.GL10;

/**
 * Hardware-accelerated OpenGL ES 3.0 RenderSystem (v1.1.0):
 *  - Real-time Key Sun FBO depth-texture shadow pass + 3x3 PCF soft filtering
 *  - Subtle ground shadow-catcher plane at y = 0
 *  - Studio vertical gradient sky, distance-faded grid + RGB XYZ axes
 *  - Metallic-Roughness PBR shader with UV albedo texture mapping (procedural + gallery images),
 *    Key Sun, Rim Fill, Hemisphere bounce, Emission & Alpha blending
 *  - Solid / Solid+Wire / Wireframe modes + amber selection highlight
 *  - Live 3D Transform Gizmos (Move / Rotate / Scale)
 *  - Context-loss recovery, stale GPU buffer/texture pruning, and telemetry
 */
public final class RenderSystem implements GLSurfaceView.Renderer {
    private static final String TAG = "My3DStudio";

    public interface StatsListener {
        void onStatsUpdated(CoreEngine.Stats stats);
    }

    private static final String BG_VERT =
            "#version 300 es\n" +
            "out vec2 vUv;\n" +
            "void main() {\n" +
            "  vec2 pos = vec2((gl_VertexID == 1) ? 3.0 : -1.0, (gl_VertexID == 2) ? 3.0 : -1.0);\n" +
            "  vUv = pos * 0.5 + 0.5;\n" +
            "  gl_Position = vec4(pos, 0.9999, 1.0);\n" +
            "}\n";

    private static final String BG_FRAG =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec2 vUv;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "  vec3 bottom = vec3(0.075, 0.082, 0.098);\n" +
            "  vec3 horizon = vec3(0.118, 0.128, 0.152);\n" +
            "  vec3 top = vec3(0.090, 0.098, 0.118);\n" +
            "  float t = clamp(vUv.y, 0.0, 1.0);\n" +
            "  vec3 col = t < 0.45 ? mix(bottom, horizon, t / 0.45) : mix(horizon, top, (t - 0.45) / 0.55);\n" +
            "  fragColor = vec4(col, 1.0);\n" +
            "}\n";

    private static final String LINE_VERT =
            "#version 300 es\n" +
            "layout(location = 0) in vec3 aPos;\n" +
            "layout(location = 1) in vec4 aColor;\n" +
            "uniform mat4 uVP;\n" +
            "out vec4 vColor;\n" +
            "out float vDist;\n" +
            "void main() {\n" +
            "  vColor = aColor;\n" +
            "  vDist = length(aPos.xz);\n" +
            "  gl_Position = uVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String LINE_FRAG =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "in vec4 vColor;\n" +
            "in float vDist;\n" +
            "uniform float uFadeDist;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "  float fade = 1.0 - smoothstep(uFadeDist * 0.42, uFadeDist, vDist);\n" +
            "  float alpha = vColor.a * fade;\n" +
            "  if (alpha < 0.01) discard;\n" +
            "  fragColor = vec4(vColor.rgb, alpha);\n" +
            "}\n";

    private static final String SHADOW_FLOOR_VERT =
            "#version 300 es\n" +
            "layout(location = 0) in vec3 aPos;\n" +
            "uniform mat4 uVP;\n" +
            "uniform mat4 uLightVP;\n" +
            "out vec4 vLightPos;\n" +
            "out float vDist;\n" +
            "void main() {\n" +
            "  vec4 wp = vec4(aPos, 1.0);\n" +
            "  vLightPos = uLightVP * wp;\n" +
            "  vDist = length(aPos.xz);\n" +
            "  gl_Position = uVP * wp;\n" +
            "}\n";

    private static final String SHADOW_FLOOR_FRAG =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec4 vLightPos;\n" +
            "in float vDist;\n" +
            "uniform sampler2D uShadowMap;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "  vec3 proj = vLightPos.xyz / max(vLightPos.w, 0.0001) * 0.5 + 0.5;\n" +
            "  if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) discard;\n" +
            "  vec2 texel = vec2(1.0 / 1024.0);\n" +
            "  float shadow = 0.0;\n" +
            "  float bias = 0.004;\n" +
            "  for (int x = -1; x <= 1; x++) {\n" +
            "    for (int y = -1; y <= 1; y++) {\n" +
            "      float depth = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel).r;\n" +
            "      shadow += (proj.z - bias > depth) ? 1.0 : 0.0;\n" +
            "    }\n" +
            "  }\n" +
            "  shadow /= 9.0;\n" +
            "  float fade = 1.0 - smoothstep(8.0, 18.0, vDist);\n" +
            "  float alpha = shadow * 0.42 * fade;\n" +
            "  if (alpha < 0.01) discard;\n" +
            "  fragColor = vec4(0.02, 0.025, 0.04, alpha);\n" +
            "}\n";

    private static final String PBR_VERT =
            "#version 300 es\n" +
            "layout(location = 0) in vec3 aPos;\n" +
            "layout(location = 1) in vec3 aNormal;\n" +
            "layout(location = 2) in vec2 aUv;\n" +
            "uniform mat4 uModel;\n" +
            "uniform mat4 uVP;\n" +
            "uniform mat4 uLightVP;\n" +
            "uniform mat3 uNormalMatrix;\n" +
            "out vec3 vWorldPos;\n" +
            "out vec3 vNormal;\n" +
            "out vec2 vUv;\n" +
            "out vec4 vLightPos;\n" +
            "void main() {\n" +
            "  vec4 world = uModel * vec4(aPos, 1.0);\n" +
            "  vWorldPos = world.xyz;\n" +
            "  vNormal = normalize(uNormalMatrix * aNormal);\n" +
            "  vUv = aUv;\n" +
            "  vLightPos = uLightVP * world;\n" +
            "  gl_Position = uVP * world;\n" +
            "}\n";

    private static final String PBR_FRAG =
            "#version 300 es\n" +
            "precision highp float;\n" +
            "in vec3 vWorldPos;\n" +
            "in vec3 vNormal;\n" +
            "in vec2 vUv;\n" +
            "in vec4 vLightPos;\n" +
            "uniform vec3 uCamPos;\n" +
            "uniform vec3 uBaseColor;\n" +
            "uniform float uMetallic;\n" +
            "uniform float uRoughness;\n" +
            "uniform float uAlpha;\n" +
            "uniform vec3 uEmission;\n" +
            "uniform int uUseTexture;\n" +
            "uniform sampler2D uAlbedoMap;\n" +
            "uniform int uUseShadows;\n" +
            "uniform sampler2D uShadowMap;\n" +
            "uniform vec3 uKeyDir;\n" +
            "uniform vec3 uKeyColor;\n" +
            "uniform vec3 uFillDir;\n" +
            "uniform vec3 uFillColor;\n" +
            "uniform int uPointCount;\n" +
            "uniform vec3 uPointPos[2];\n" +
            "uniform vec3 uPointColor[2];\n" +
            "uniform vec3 uSkyColor;\n" +
            "uniform vec3 uGroundColor;\n" +
            "uniform float uSelected;\n" +
            "out vec4 fragColor;\n" +
            "const float PI = 3.14159265359;\n" +
            "float distGGX(vec3 N, vec3 H, float roughness) {\n" +
            "  float a = roughness * roughness;\n" +
            "  float a2 = a * a;\n" +
            "  float ndh = max(dot(N, H), 0.0);\n" +
            "  float denom = (ndh * ndh * (a2 - 1.0) + 1.0);\n" +
            "  return a2 / max(PI * denom * denom, 0.0001);\n" +
            "}\n" +
            "vec3 fresnelSchlick(float cosTheta, vec3 F0) {\n" +
            "  return F0 + (1.0 - F0) * pow(max(clamp(1.0 - cosTheta, 0.0, 1.0), 0.0001), 5.0);\n" +
            "}\n" +
            "float geomSchlick(float ndv, float roughness) {\n" +
            "  float r = roughness + 1.0;\n" +
            "  float k = (r * r) / 8.0;\n" +
            "  return ndv / max(ndv * (1.0 - k) + k, 0.0001);\n" +
            "}\n" +
            "float sampleShadow(vec3 N, vec3 L) {\n" +
            "  if (uUseShadows == 0) return 1.0;\n" +
            "  vec3 proj = vLightPos.xyz / max(vLightPos.w, 0.0001) * 0.5 + 0.5;\n" +
            "  if (proj.x < 0.0 || proj.x > 1.0 || proj.y < 0.0 || proj.y > 1.0 || proj.z > 1.0) return 1.0;\n" +
            "  float bias = max(0.008 * (1.0 - max(dot(N, L), 0.0)), 0.0025);\n" +
            "  vec2 texel = vec2(1.0 / 1024.0);\n" +
            "  float occ = 0.0;\n" +
            "  for (int x = -1; x <= 1; x++) {\n" +
            "    for (int y = -1; y <= 1; y++) {\n" +
            "      float d = texture(uShadowMap, proj.xy + vec2(float(x), float(y)) * texel).r;\n" +
            "      occ += (proj.z - bias > d) ? 1.0 : 0.0;\n" +
            "    }\n" +
            "  }\n" +
            "  return 1.0 - (occ / 9.0) * 0.72;\n" +
            "}\n" +
            "vec3 evalLight(vec3 N, vec3 V, vec3 L, vec3 radiance, vec3 albedo, float metallic, float roughness, vec3 F0) {\n" +
            "  vec3 H = normalize(V + L);\n" +
            "  float ndl = max(dot(N, L), 0.0);\n" +
            "  float ndv = max(dot(N, V), 0.0);\n" +
            "  float D = distGGX(N, H, roughness);\n" +
            "  float G = geomSchlick(ndv, roughness) * geomSchlick(ndl, roughness);\n" +
            "  vec3 F = fresnelSchlick(max(dot(H, V), 0.0), F0);\n" +
            "  vec3 spec = (D * G * F) / max(4.0 * ndv * ndl, 0.001);\n" +
            "  vec3 kD = (vec3(1.0) - F) * (1.0 - metallic);\n" +
            "  return (kD * albedo / PI + spec) * radiance * ndl;\n" +
            "}\n" +
            "void main() {\n" +
            "  vec3 N = normalize(vNormal);\n" +
            "  vec3 V = normalize(uCamPos - vWorldPos);\n" +
            "  vec3 albedo = uBaseColor;\n" +
            "  if (uUseTexture != 0) {\n" +
            "    vec3 texCol = pow(max(texture(uAlbedoMap, vUv).rgb, vec3(0.0001)), vec3(2.2));\n" +
            "    albedo *= texCol;\n" +
            "  }\n" +
            "  vec3 F0 = mix(vec3(0.04), albedo, uMetallic);\n" +
            "  vec3 Lkey = normalize(-uKeyDir);\n" +
            "  float shadowVis = sampleShadow(N, Lkey);\n" +
            "  vec3 color = vec3(0.0);\n" +
            "  color += evalLight(N, V, Lkey, uKeyColor * shadowVis, albedo, uMetallic, uRoughness, F0);\n" +
            "  color += evalLight(N, V, normalize(-uFillDir), uFillColor, albedo, uMetallic, uRoughness, F0);\n" +
            "  for (int i = 0; i < 2; i++) {\n" +
            "    if (i < uPointCount) {\n" +
            "      vec3 toL = uPointPos[i] - vWorldPos;\n" +
            "      float d = max(length(toL), 0.25);\n" +
            "      float atten = 12.0 / (1.0 + d * d);\n" +
            "      color += evalLight(N, V, toL / d, uPointColor[i] * atten, albedo, uMetallic, uRoughness, F0);\n" +
            "    }\n" +
            "  }\n" +
            "  float hemi = N.y * 0.5 + 0.5;\n" +
            "  vec3 ambient = mix(uGroundColor, uSkyColor, hemi) * albedo * (1.0 - uMetallic * 0.55);\n" +
            "  float rim = pow(max(1.0 - max(dot(N, V), 0.0), 0.0001), 3.0) * 0.20 * uSelected;\n" +
            "  color += ambient + uEmission + vec3(0.95, 0.56, 0.22) * rim;\n" +
            "  color = color / (color + vec3(1.0));\n" +
            "  color = pow(max(color, vec3(0.0001)), vec3(1.0 / 2.2));\n" +
            "  fragColor = vec4(color, clamp(uAlpha, 0.05, 1.0));\n" +
            "}\n";

    private static final String WIRE_VERT =
            "#version 300 es\n" +
            "layout(location = 0) in vec3 aPos;\n" +
            "uniform mat4 uMVP;\n" +
            "void main() {\n" +
            "  gl_Position = uMVP * vec4(aPos, 1.0);\n" +
            "}\n";

    private static final String WIRE_FRAG =
            "#version 300 es\n" +
            "precision mediump float;\n" +
            "uniform vec4 uColor;\n" +
            "out vec4 fragColor;\n" +
            "void main() {\n" +
            "  fragColor = uColor;\n" +
            "}\n";

    private static final class GpuTex {
        final int glId;
        final int version;
        GpuTex(int glId, int version) { this.glId = glId; this.version = version; }
    }

    private final CoreEngine engine;
    private final StatsListener statsListener;

    private ShaderProgram bgShader;
    private ShaderProgram lineShader;
    private ShaderProgram shadowFloorShader;
    private ShaderProgram pbrShader;
    private ShaderProgram wireShader;
    private int emptyVao;
    private int floorVao;
    private int floorVbo;
    private GridRenderer gridRenderer;
    private GizmoRenderer gizmoRenderer;
    private ShadowMapRenderer shadowMapRenderer;

    private final Map<String, GpuMesh> gpuMeshes = new HashMap<>();
    private final Map<String, GpuTex> gpuTextures = new HashMap<>();
    private final Mat4 mvpScratch = Mat4.identity();

    private long fpsWindowStartNs = System.nanoTime();
    private int frameCounter = 0;

    public RenderSystem(CoreEngine engine, StatsListener statsListener) {
        this.engine = engine;
        this.statsListener = statsListener;
    }

    @Override
    public void onSurfaceCreated(GL10 unused, EGLConfig config) {
        bgShader = null; lineShader = null; shadowFloorShader = null;
        pbrShader = null; wireShader = null;
        gridRenderer = null; gizmoRenderer = null; shadowMapRenderer = null;
        gpuMeshes.clear();
        gpuTextures.clear();

        CoreEngine.Stats stats = engine.getStats();
        stats.glRenderer = safeGlString(GLES30.GL_RENDERER);
        stats.glVersion = safeGlString(GLES30.GL_VERSION);
        Log.i(TAG, "GL Surface Created: " + stats.glRenderer + " | " + stats.glVersion);

        bgShader = new ShaderProgram(BG_VERT, BG_FRAG);
        lineShader = new ShaderProgram(LINE_VERT, LINE_FRAG);
        shadowFloorShader = new ShaderProgram(SHADOW_FLOOR_VERT, SHADOW_FLOOR_FRAG);
        pbrShader = new ShaderProgram(PBR_VERT, PBR_FRAG);
        wireShader = new ShaderProgram(WIRE_VERT, WIRE_FRAG);

        int[] vaos = new int[2];
        GLES30.glGenVertexArrays(2, vaos, 0);
        emptyVao = vaos[0];
        floorVao = vaos[1];

        // Shadow-catcher studio floor quad at y = -0.002
        float s = 20.0f;
        float[] floorVerts = {
                -s, -0.002f,  s,   s, -0.002f,  s,   s, -0.002f, -s,
                -s, -0.002f,  s,   s, -0.002f, -s,  -s, -0.002f, -s
        };
        FloatBuffer fb = ByteBuffer.allocateDirect(floorVerts.length * 4).order(ByteOrder.nativeOrder()).asFloatBuffer();
        fb.put(floorVerts).position(0);
        int[] vbos = new int[1];
        GLES30.glGenBuffers(1, vbos, 0);
        floorVbo = vbos[0];
        GLES30.glBindVertexArray(floorVao);
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, floorVbo);
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, floorVerts.length * 4, fb, GLES30.GL_STATIC_DRAW);
        GLES30.glEnableVertexAttribArray(0);
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 0, 0);
        GLES30.glBindVertexArray(0);

        gridRenderer = new GridRenderer();
        gizmoRenderer = new GizmoRenderer();
        shadowMapRenderer = new ShadowMapRenderer();

        GLES30.glClearColor(0.085f, 0.092f, 0.110f, 1.0f);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthFunc(GLES30.GL_LEQUAL);
        GLES30.glEnable(GLES30.GL_CULL_FACE);
        GLES30.glCullFace(GLES30.GL_BACK);
        GLES30.glFrontFace(GLES30.GL_CCW);
    }

    @Override
    public void onSurfaceChanged(GL10 unused, int width, int height) {
        GLES30.glViewport(0, 0, width, height);
        engine.getViewportManager().setSize(width, height);
        engine.getCameraManager().setViewportSize(width, height);
    }

    @Override
    public void onDrawFrame(GL10 unused) {
        long startNs = System.nanoTime();

        SceneManager scene = engine.getSceneManager();
        if (engine.consumeLowMemoryWarning() || gpuMeshes.size() > scene.getAllObjects().size() + 4) {
            pruneUnusedGpuMeshes();
        }
        scene.updateWorldMatrices();

        ViewportManager viewport = engine.getViewportManager();
        LightingSystem lighting = engine.getLightingSystem();
        LightingSystem.Light key = lighting.getKeyLight();
        boolean useShadows = engine.isShadowsEnabled()
                && shadowMapRenderer != null
                && shadowMapRenderer.isReady()
                && key != null
                && viewport.getShadingMode() != ViewportManager.ShadingMode.WIREFRAME;

        int drawCalls = 0;

        // 0. Real-time Shadow Map depth pass
        if (useShadows) {
            shadowMapRenderer.beginShadowPass(key.direction);
            for (SceneManager.SceneObject obj : scene.getAllObjects()) {
                if (!scene.isEffectivelyVisible(obj) || obj.mesh == null) continue;
                GpuMesh gpu = ensureGpuMesh(obj);
                shadowMapRenderer.setModelMatrix(obj.transform.getCachedWorldMatrix());
                gpu.drawTriangles();
                drawCalls++;
            }
            shadowMapRenderer.endShadowPass(viewport.getWidth(), viewport.getHeight());
        }

        GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT | GLES30.GL_DEPTH_BUFFER_BIT);

        // 1. Studio gradient background
        GLES30.glDisable(GLES30.GL_DEPTH_TEST);
        GLES30.glDepthMask(false);
        bgShader.use();
        GLES30.glBindVertexArray(emptyVao);
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 3);
        GLES30.glBindVertexArray(0);
        GLES30.glDepthMask(true);
        GLES30.glEnable(GLES30.GL_DEPTH_TEST);
        drawCalls++;

        CameraManager camera = engine.getCameraManager();
        MaterialSystem materials = engine.getMaterialSystem();
        Mat4 vp = camera.getViewProjectionMatrix();
        Mat4 lightVP = useShadows ? shadowMapRenderer.getLightViewProjection() : Mat4.identity();
        Vec3 camPos = camera.getEyePosition();

        // 2. Shadow-catcher floor
        if (useShadows && viewport.isShowGrid()) {
            GLES30.glEnable(GLES30.GL_BLEND);
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
            GLES30.glDepthMask(false);
            shadowFloorShader.use();
            GLES30.glUniformMatrix4fv(shadowFloorShader.getUniform("uVP"), 1, false, vp.m, 0);
            GLES30.glUniformMatrix4fv(shadowFloorShader.getUniform("uLightVP"), 1, false, lightVP.m, 0);
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowMapRenderer.getDepthTextureId());
            GLES30.glUniform1i(shadowFloorShader.getUniform("uShadowMap"), 1);
            GLES30.glBindVertexArray(floorVao);
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6);
            GLES30.glBindVertexArray(0);
            GLES30.glDepthMask(true);
            GLES30.glDisable(GLES30.GL_BLEND);
            drawCalls++;
        }

        // 3. Ground grid + XYZ axes
        if (viewport.isShowGrid() && gridRenderer != null) {
            gridRenderer.draw(lineShader, vp.m);
            drawCalls += 2;
        }

        // 4. Scene objects
        String selectedId = scene.getSelectedObjectId();
        ViewportManager.ShadingMode shadingMode = viewport.getShadingMode();
        boolean wireOnly = shadingMode == ViewportManager.ShadingMode.WIREFRAME;
        boolean drawAllWires = shadingMode != ViewportManager.ShadingMode.SOLID;
        LightingSystem.Light fill = lighting.getFillLight();
        Vec3 sky = lighting.getAmbientSky();
        Vec3 ground = lighting.getAmbientGround();

        for (SceneManager.SceneObject obj : scene.getAllObjects()) {
            if (!scene.isEffectivelyVisible(obj) || obj.mesh == null) continue;
            GpuMesh gpu = ensureGpuMesh(obj);
            Mat4 model = obj.transform.getCachedWorldMatrix();
            boolean selected = obj.id.equals(selectedId);

            if (!wireOnly) {
                MaterialSystem.Material mat = materials.getMaterial(obj.materialId);
                boolean translucent = mat.alpha < 0.99f;
                if (translucent) {
                    GLES30.glEnable(GLES30.GL_BLEND);
                    GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA);
                }

                pbrShader.use();
                GLES30.glUniformMatrix4fv(pbrShader.getUniform("uModel"), 1, false, model.m, 0);
                GLES30.glUniformMatrix4fv(pbrShader.getUniform("uVP"), 1, false, vp.m, 0);
                GLES30.glUniformMatrix4fv(pbrShader.getUniform("uLightVP"), 1, false, lightVP.m, 0);
                GLES30.glUniformMatrix3fv(pbrShader.getUniform("uNormalMatrix"), 1, false, model.normalMatrix3(), 0);
                GLES30.glUniform3f(pbrShader.getUniform("uCamPos"), camPos.x, camPos.y, camPos.z);
                GLES30.glUniform3f(pbrShader.getUniform("uBaseColor"), mat.baseColor.x, mat.baseColor.y, mat.baseColor.z);
                GLES30.glUniform1f(pbrShader.getUniform("uMetallic"), mat.metallic);
                GLES30.glUniform1f(pbrShader.getUniform("uRoughness"), mat.roughness);
                GLES30.glUniform1f(pbrShader.getUniform("uAlpha"), mat.alpha);
                GLES30.glUniform3f(pbrShader.getUniform("uEmission"),
                        mat.emission.x * mat.emissionStrength,
                        mat.emission.y * mat.emissionStrength,
                        mat.emission.z * mat.emissionStrength);

                // Texture unit 0: albedo map
                int glTexId = ensureGpuTexture(mat.albedoTextureId);
                GLES30.glUniform1i(pbrShader.getUniform("uUseTexture"), glTexId != 0 ? 1 : 0);
                if (glTexId != 0) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE0);
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glTexId);
                    GLES30.glUniform1i(pbrShader.getUniform("uAlbedoMap"), 0);
                }

                // Texture unit 1: shadow map
                GLES30.glUniform1i(pbrShader.getUniform("uUseShadows"), useShadows ? 1 : 0);
                if (useShadows) {
                    GLES30.glActiveTexture(GLES30.GL_TEXTURE1);
                    GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, shadowMapRenderer.getDepthTextureId());
                    GLES30.glUniform1i(pbrShader.getUniform("uShadowMap"), 1);
                }

                if (key != null) {
                    GLES30.glUniform3f(pbrShader.getUniform("uKeyDir"), key.direction.x, key.direction.y, key.direction.z);
                    GLES30.glUniform3f(pbrShader.getUniform("uKeyColor"),
                            key.color.x * key.intensity, key.color.y * key.intensity, key.color.z * key.intensity);
                }
                if (fill != null) {
                    GLES30.glUniform3f(pbrShader.getUniform("uFillDir"), fill.direction.x, fill.direction.y, fill.direction.z);
                    GLES30.glUniform3f(pbrShader.getUniform("uFillColor"),
                            fill.color.x * fill.intensity, fill.color.y * fill.intensity, fill.color.z * fill.intensity);
                }
                int ptCount = 0;
                float[] ptPos = new float[6];
                float[] ptCol = new float[6];
                for (LightingSystem.Light l : lighting.getLights()) {
                    if (l.type != LightingSystem.LightType.SUN && ptCount < 2) {
                        ptPos[ptCount * 3]     = l.position.x;
                        ptPos[ptCount * 3 + 1] = l.position.y;
                        ptPos[ptCount * 3 + 2] = l.position.z;
                        ptCol[ptCount * 3]     = l.color.x * l.intensity;
                        ptCol[ptCount * 3 + 1] = l.color.y * l.intensity;
                        ptCol[ptCount * 3 + 2] = l.color.z * l.intensity;
                        ptCount++;
                    }
                }
                GLES30.glUniform1i(pbrShader.getUniform("uPointCount"), ptCount);
                GLES30.glUniform3fv(pbrShader.getUniform("uPointPos"), 2, ptPos, 0);
                GLES30.glUniform3fv(pbrShader.getUniform("uPointColor"), 2, ptCol, 0);
                GLES30.glUniform3f(pbrShader.getUniform("uSkyColor"), sky.x, sky.y, sky.z);
                GLES30.glUniform3f(pbrShader.getUniform("uGroundColor"), ground.x, ground.y, ground.z);
                GLES30.glUniform1f(pbrShader.getUniform("uSelected"), selected ? 1.0f : 0.0f);

                GLES30.glEnable(GLES30.GL_POLYGON_OFFSET_FILL);
                GLES30.glPolygonOffset(1.0f, 1.0f);
                gpu.drawTriangles();
                GLES30.glDisable(GLES30.GL_POLYGON_OFFSET_FILL);
                if (translucent) {
                    GLES30.glDisable(GLES30.GL_BLEND);
                }
                drawCalls++;
            }

            if (drawAllWires || selected) {
                Mat4.multiply(vp, model, mvpScratch);
                wireShader.use();
                GLES30.glUniformMatrix4fv(wireShader.getUniform("uMVP"), 1, false, mvpScratch.m, 0);
                if (selected) {
                    GLES30.glUniform4f(wireShader.getUniform("uColor"), 0.94f, 0.56f, 0.23f, 0.95f);
                } else {
                    GLES30.glUniform4f(wireShader.getUniform("uColor"), 0.72f, 0.76f, 0.84f, 0.70f);
                }
                gpu.drawWireframe();
                drawCalls++;
            }
        }

        // 5. Interactive 3D Transform Gizmo overlay
        SceneManager.SceneObject sel = scene.getSelectedObject();
        GizmoController gizmo = engine.getGizmoController();
        if (sel != null && scene.isEffectivelyVisible(sel) && gizmo.getActiveTool() != GizmoController.Tool.SELECT
                && gizmoRenderer != null) {
            Vec3 origin = sel.transform.getPosition();
            float dist = camPos.distanceTo(origin);
            float gizmoSize = Math.max(1.2f, Math.min(4.5f, dist * 0.24f));
            gizmoRenderer.draw(wireShader, vp, origin, gizmoSize, gizmo.getActiveTool(), gizmo.getActiveAxis());
            drawCalls += 3;
        }

        long elapsedNs = System.nanoTime() - startNs;
        CoreEngine.Stats stats = engine.getStats();
        stats.frameTimeMs = elapsedNs / 1_000_000.0f;
        stats.drawCalls = drawCalls;
        stats.triangles = scene.getTotalVisibleTriangles();

        frameCounter++;
        long nowNs = System.nanoTime();
        long windowNs = nowNs - fpsWindowStartNs;
        if (windowNs >= 350_000_000L) {
            stats.fps = (float) (frameCounter * 1_000_000_000.0 / windowNs);
            frameCounter = 0;
            fpsWindowStartNs = nowNs;
            if (statsListener != null) {
                statsListener.onStatsUpdated(stats);
            }
        }
    }

    private int ensureGpuTexture(String textureId) {
        if (textureId == null || TextureManager.TEX_NONE.equals(textureId)) {
            return 0;
        }
        TextureManager.TextureAsset asset = engine.getTextureManager().get(textureId);
        if (asset == null) return 0;

        GpuTex existing = gpuTextures.get(textureId);
        if (existing != null && existing.version == asset.version) {
            return existing.glId;
        }
        if (existing != null) {
            GLES30.glDeleteTextures(1, new int[]{existing.glId}, 0);
        }

        int[] ids = new int[1];
        GLES30.glGenTextures(1, ids, 0);
        int glId = ids[0];
        Bitmap bmp = Bitmap.createBitmap(asset.argbPixels, asset.width, asset.height, Bitmap.Config.ARGB_8888);

        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, glId);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, GLES30.GL_REPEAT);
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, GLES30.GL_REPEAT);
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bmp, 0);
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D);
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0);
        bmp.recycle();

        gpuTextures.put(textureId, new GpuTex(glId, asset.version));
        return glId;
    }

    private GpuMesh ensureGpuMesh(SceneManager.SceneObject obj) {
        GpuMesh existing = gpuMeshes.get(obj.id);
        if (existing != null && existing.meshVersion == obj.getMeshVersion()) {
            return existing;
        }
        if (existing != null) existing.dispose();
        GpuMesh created = new GpuMesh(obj.mesh, obj.getMeshVersion());
        gpuMeshes.put(obj.id, created);
        return created;
    }

    private void pruneUnusedGpuMeshes() {
        Set<String> active = new HashSet<>();
        for (SceneManager.SceneObject obj : engine.getSceneManager().getAllObjects()) {
            active.add(obj.id);
        }
        gpuMeshes.entrySet().removeIf(entry -> {
            if (!active.contains(entry.getKey())) {
                entry.getValue().dispose();
                return true;
            }
            return false;
        });
    }

    public void dispose() {
        for (GpuMesh gm : gpuMeshes.values()) gm.dispose();
        gpuMeshes.clear();
        for (GpuTex gt : gpuTextures.values()) {
            GLES30.glDeleteTextures(1, new int[]{gt.glId}, 0);
        }
        gpuTextures.clear();
        if (shadowMapRenderer != null) { shadowMapRenderer.dispose(); shadowMapRenderer = null; }
        if (gridRenderer != null) { gridRenderer.dispose(); gridRenderer = null; }
        if (gizmoRenderer != null) { gizmoRenderer.dispose(); gizmoRenderer = null; }
        if (bgShader != null) { bgShader.dispose(); bgShader = null; }
        if (lineShader != null) { lineShader.dispose(); lineShader = null; }
        if (shadowFloorShader != null) { shadowFloorShader.dispose(); shadowFloorShader = null; }
        if (pbrShader != null) { pbrShader.dispose(); pbrShader = null; }
        if (wireShader != null) { wireShader.dispose(); wireShader = null; }
        if (emptyVao != 0 || floorVao != 0) {
            GLES30.glDeleteVertexArrays(2, new int[]{emptyVao, floorVao}, 0);
            emptyVao = floorVao = 0;
        }
        if (floorVbo != 0) {
            GLES30.glDeleteBuffers(1, new int[]{floorVbo}, 0);
            floorVbo = 0;
        }
    }

    private static String safeGlString(int name) {
        String s = GLES30.glGetString(name);
        return s != null ? s : "Unknown";
    }
}
