package com.my3dstudio.io;

import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.mesh.MeshEditorEngine;
import com.my3dstudio.objects.ObjectManager;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Pure-Java binary glTF 2.0 (.glb) importer with zero external JSON dependencies.
 * Reads header, JSON chunk, BIN chunk, first mesh primitive (POSITION, NORMAL, TEXCOORD_0,
 * UNSIGNED_INT/UNSIGNED_SHORT indices), and optional PBR metallic-roughness material factors.
 */
public final class GlbImporter {
    private static final int GLB_MAGIC = 0x46546C67; // "glTF"
    private static final int CHUNK_JSON = 0x4E4F534A;
    private static final int CHUNK_BIN = 0x004E4942;

    public static final class ImportedAsset {
        public final String name;
        public final MeshData mesh;
        public final Vec3 baseColor;
        public final float metallic;
        public final float roughness;

        public ImportedAsset(String name, MeshData mesh, Vec3 baseColor, float metallic, float roughness) {
            this.name = name;
            this.mesh = mesh;
            this.baseColor = baseColor;
            this.metallic = metallic;
            this.roughness = roughness;
        }
    }

    private GlbImporter() {}

    @SuppressWarnings("unchecked")
    public static ImportedAsset importGlb(byte[] glbBytes) {
        if (glbBytes == null || glbBytes.length < 20) {
            throw new IllegalArgumentException("GLB too small");
        }
        ByteBuffer buf = ByteBuffer.wrap(glbBytes).order(ByteOrder.LITTLE_ENDIAN);
        int magic = buf.getInt();
        int version = buf.getInt();
        int length = buf.getInt();
        if (magic != GLB_MAGIC || version != 2) {
            throw new IllegalArgumentException("Unsupported GLB header (expected glTF v2)");
        }
        int safeLen = Math.min(length, glbBytes.length);

        String jsonText = null;
        byte[] binBytes = null;
        while (buf.position() + 8 <= safeLen) {
            int chunkLen = buf.getInt();
            int chunkType = buf.getInt();
            if (chunkLen < 0 || buf.position() + chunkLen > safeLen) break;
            byte[] data = new byte[chunkLen];
            buf.get(data);
            if (chunkType == CHUNK_JSON) {
                jsonText = new String(data, StandardCharsets.UTF_8);
            } else if (chunkType == CHUNK_BIN) {
                binBytes = data;
            }
        }
        if (jsonText == null || binBytes == null) {
            throw new IllegalArgumentException("GLB missing JSON or BIN chunk");
        }

        Map<String, Object> root = (Map<String, Object>) new MiniJson(jsonText).parse();
        List<Object> bufferViews = (List<Object>) root.get("bufferViews");
        List<Object> accessors = (List<Object>) root.get("accessors");
        List<Object> meshes = (List<Object>) root.get("meshes");
        if (meshes == null || meshes.isEmpty() || bufferViews == null || accessors == null) {
            throw new IllegalArgumentException("GLB missing meshes/accessors/bufferViews");
        }

        Map<String, Object> meshObj = (Map<String, Object>) meshes.get(0);
        String name = meshObj.get("name") instanceof String ? (String) meshObj.get("name") : "ImportedGLB";
        List<Object> primitives = (List<Object>) meshObj.get("primitives");
        if (primitives == null || primitives.isEmpty()) {
            throw new IllegalArgumentException("GLB mesh has no primitives");
        }
        Map<String, Object> prim = (Map<String, Object>) primitives.get(0);
        Map<String, Object> attrs = (Map<String, Object>) prim.get("attributes");
        if (attrs == null || !attrs.containsKey("POSITION")) {
            throw new IllegalArgumentException("GLB primitive missing POSITION");
        }

        ByteBuffer bin = ByteBuffer.wrap(binBytes).order(ByteOrder.LITTLE_ENDIAN);
        float[] positions = readFloatAccessor(bin, bufferViews, accessors, asInt(attrs.get("POSITION")), 3);
        int vertCount = positions.length / 3;

        float[] normals = attrs.containsKey("NORMAL")
                ? readFloatAccessor(bin, bufferViews, accessors, asInt(attrs.get("NORMAL")), 3)
                : new float[vertCount * 3];
        float[] uvs = attrs.containsKey("TEXCOORD_0")
                ? readFloatAccessor(bin, bufferViews, accessors, asInt(attrs.get("TEXCOORD_0")), 2)
                : new float[vertCount * 2];

        int[] indices;
        if (prim.containsKey("indices")) {
            indices = readIndexAccessor(bin, bufferViews, accessors, asInt(prim.get("indices")));
        } else {
            indices = new int[vertCount];
            for (int i = 0; i < vertCount; i++) indices[i] = i;
        }

        List<Integer> idxList = new ArrayList<>(indices.length);
        for (int i : indices) idxList.add(i);
        List<Integer> wireList = ObjectManager.extractUniqueEdges(idxList);
        int[] wire = new int[wireList.size()];
        for (int i = 0; i < wireList.size(); i++) wire[i] = wireList.get(i);

        MeshData mesh = new MeshData(positions, normals, uvs, indices, wire);
        if (!attrs.containsKey("NORMAL")) {
            mesh = MeshEditorEngine.recomputeSmoothNormals(mesh);
        }

        // Optional PBR material factors
        Vec3 baseColor = new Vec3(0.72f, 0.74f, 0.78f);
        float metallic = 0.08f;
        float roughness = 0.42f;
        List<Object> materials = (List<Object>) root.get("materials");
        if (prim.containsKey("material") && materials != null) {
            int matIdx = asInt(prim.get("material"));
            if (matIdx >= 0 && matIdx < materials.size()) {
                Map<String, Object> mat = (Map<String, Object>) materials.get(matIdx);
                Map<String, Object> pbr = (Map<String, Object>) mat.get("pbrMetallicRoughness");
                if (pbr != null) {
                    if (pbr.get("baseColorFactor") instanceof List) {
                        List<Object> bc = (List<Object>) pbr.get("baseColorFactor");
                        if (bc.size() >= 3) {
                            baseColor = new Vec3(asFloat(bc.get(0)), asFloat(bc.get(1)), asFloat(bc.get(2)));
                        }
                    }
                    if (pbr.containsKey("metallicFactor")) metallic = asFloat(pbr.get("metallicFactor"));
                    if (pbr.containsKey("roughnessFactor")) roughness = asFloat(pbr.get("roughnessFactor"));
                }
            }
        }
        return new ImportedAsset(name, mesh, baseColor, metallic, roughness);
    }

    @SuppressWarnings("unchecked")
    private static float[] readFloatAccessor(ByteBuffer bin, List<Object> bufferViews, List<Object> accessors,
                                             int accIdx, int comps) {
        Map<String, Object> acc = (Map<String, Object>) accessors.get(accIdx);
        Map<String, Object> bv = (Map<String, Object>) bufferViews.get(asInt(acc.get("bufferView")));
        int offset = asInt(bv.get("byteOffset")) + asInt(acc.get("byteOffset"));
        int count = asInt(acc.get("count"));
        int stride = bv.containsKey("byteStride") ? asInt(bv.get("byteStride")) : comps * 4;

        float[] out = new float[count * comps];
        for (int i = 0; i < count; i++) {
            int base = offset + i * stride;
            for (int c = 0; c < comps; c++) {
                out[i * comps + c] = bin.getFloat(base + c * 4);
            }
        }
        return out;
    }

    @SuppressWarnings("unchecked")
    private static int[] readIndexAccessor(ByteBuffer bin, List<Object> bufferViews, List<Object> accessors,
                                           int accIdx) {
        Map<String, Object> acc = (Map<String, Object>) accessors.get(accIdx);
        Map<String, Object> bv = (Map<String, Object>) bufferViews.get(asInt(acc.get("bufferView")));
        int offset = asInt(bv.get("byteOffset")) + asInt(acc.get("byteOffset"));
        int count = asInt(acc.get("count"));
        int compType = asInt(acc.get("componentType"));

        int[] out = new int[count];
        for (int i = 0; i < count; i++) {
            if (compType == 5125) { // UNSIGNED_INT
                out[i] = bin.getInt(offset + i * 4);
            } else if (compType == 5123) { // UNSIGNED_SHORT
                out[i] = bin.getShort(offset + i * 2) & 0xFFFF;
            } else if (compType == 5121) { // UNSIGNED_BYTE
                out[i] = bin.get(offset + i) & 0xFF;
            } else {
                throw new IllegalArgumentException("Unsupported GLB index componentType: " + compType);
            }
        }
        return out;
    }

    private static int asInt(Object o) {
        if (o instanceof Number) return ((Number) o).intValue();
        return 0;
    }

    private static float asFloat(Object o) {
        if (o instanceof Number) return ((Number) o).floatValue();
        return 0f;
    }

    /** Minimal recursive-descent JSON parser (objects, arrays, strings, numbers, booleans, null). */
    private static final class MiniJson {
        private final String s;
        private int i = 0;

        MiniJson(String s) { this.s = s; }

        Object parse() {
            skipWs();
            char c = s.charAt(i);
            if (c == '{') return parseObj();
            if (c == '[') return parseArr();
            if (c == '"') return parseStr();
            if (c == 't') { i += 4; return Boolean.TRUE; }
            if (c == 'f') { i += 5; return Boolean.FALSE; }
            if (c == 'n') { i += 4; return null; }
            return parseNum();
        }

        private Map<String, Object> parseObj() {
            Map<String, Object> m = new HashMap<>();
            i++; // '{'
            skipWs();
            if (s.charAt(i) == '}') { i++; return m; }
            while (true) {
                skipWs();
                String k = parseStr();
                skipWs();
                i++; // ':'
                Object v = parse();
                m.put(k, v);
                skipWs();
                char c = s.charAt(i++);
                if (c == '}') break;
            }
            return m;
        }

        private List<Object> parseArr() {
            List<Object> l = new ArrayList<>();
            i++; // '['
            skipWs();
            if (s.charAt(i) == ']') { i++; return l; }
            while (true) {
                l.add(parse());
                skipWs();
                char c = s.charAt(i++);
                if (c == ']') break;
            }
            return l;
        }

        private String parseStr() {
            i++; // '"'
            StringBuilder sb = new StringBuilder();
            while (i < s.length()) {
                char c = s.charAt(i++);
                if (c == '"') break;
                if (c == '\\' && i < s.length()) {
                    char esc = s.charAt(i++);
                    if (esc == 'n') sb.append('\n');
                    else if (esc == 't') sb.append('\t');
                    else sb.append(esc);
                } else {
                    sb.append(c);
                }
            }
            return sb.toString();
        }

        private Double parseNum() {
            int start = i;
            while (i < s.length()) {
                char c = s.charAt(i);
                if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') i++;
                else break;
            }
            return Double.parseDouble(s.substring(start, i));
        }

        private void skipWs() {
            while (i < s.length() && s.charAt(i) <= ' ') i++;
        }
    }
}
