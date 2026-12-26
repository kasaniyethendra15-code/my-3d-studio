package com.my3dstudio.io;

import com.my3dstudio.core.math.AABB;
import com.my3dstudio.material.MaterialSystem;
import com.my3dstudio.mesh.MeshData;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Valid binary glTF 2.0 (.glb) exporter producing spec-compliant headers, JSON chunk, and BIN chunk
 * with positions, normals, UVs, indices, and metallic-roughness PBR material.
 */
public final class GlbExporter {
    private static final int GLB_MAGIC = 0x46546C67; // "glTF"
    private static final int CHUNK_JSON = 0x4E4F534A; // "JSON"
    private static final int CHUNK_BIN = 0x004E4942;  // "BIN\0"

    private GlbExporter() {}

    public static byte[] exportGlb(String name, MeshData mesh, MaterialSystem.Material mat) {
        int vc = mesh.getVertexCount();
        int ic = mesh.indices.length;

        int posBytes = vc * 3 * 4;
        int normBytes = vc * 3 * 4;
        int uvBytes = vc * 2 * 4;
        int idxBytes = ic * 4;
        int binLen = posBytes + normBytes + uvBytes + idxBytes;

        ByteBuffer bin = ByteBuffer.allocate(binLen).order(ByteOrder.LITTLE_ENDIAN);
        for (float f : mesh.positions) bin.putFloat(f);
        for (float f : mesh.normals) bin.putFloat(f);
        for (float f : mesh.uvs) bin.putFloat(f);
        for (int i : mesh.indices) bin.putInt(i);
        byte[] binBytes = bin.array();

        AABB b = mesh.bounds;
        String safeName = name.replace("\"", "").replace("\\", "");
        String json = String.format(Locale.US,
                "{\"asset\":{\"version\":\"2.0\",\"generator\":\"MY 3D STUDIO\"}," +
                "\"scene\":0,\"scenes\":[{\"nodes\":[0]}]," +
                "\"nodes\":[{\"name\":\"%s\",\"mesh\":0}]," +
                "\"materials\":[{\"name\":\"%s\",\"pbrMetallicRoughness\":{" +
                "\"baseColorFactor\":[%.4f,%.4f,%.4f,%.4f],\"metallicFactor\":%.4f,\"roughnessFactor\":%.4f}}]," +
                "\"meshes\":[{\"name\":\"%s\",\"primitives\":[{\"attributes\":" +
                "{\"POSITION\":0,\"NORMAL\":1,\"TEXCOORD_0\":2},\"indices\":3,\"material\":0}]}]," +
                "\"buffers\":[{\"byteLength\":%d}]," +
                "\"bufferViews\":[" +
                "{\"buffer\":0,\"byteOffset\":0,\"byteLength\":%d,\"target\":34962}," +
                "{\"buffer\":0,\"byteOffset\":%d,\"byteLength\":%d,\"target\":34962}," +
                "{\"buffer\":0,\"byteOffset\":%d,\"byteLength\":%d,\"target\":34962}," +
                "{\"buffer\":0,\"byteOffset\":%d,\"byteLength\":%d,\"target\":34963}]," +
                "\"accessors\":[" +
                "{\"bufferView\":0,\"componentType\":5126,\"count\":%d,\"type\":\"VEC3\"," +
                "\"min\":[%.5f,%.5f,%.5f],\"max\":[%.5f,%.5f,%.5f]}," +
                "{\"bufferView\":1,\"componentType\":5126,\"count\":%d,\"type\":\"VEC3\"}," +
                "{\"bufferView\":2,\"componentType\":5126,\"count\":%d,\"type\":\"VEC2\"}," +
                "{\"bufferView\":3,\"componentType\":5125,\"count\":%d,\"type\":\"SCALAR\"}]}",
                safeName, mat.name.replace("\"", ""),
                mat.baseColor.x, mat.baseColor.y, mat.baseColor.z, mat.alpha,
                mat.metallic, mat.roughness, safeName,
                binLen,
                posBytes,
                posBytes, normBytes,
                posBytes + normBytes, uvBytes,
                posBytes + normBytes + uvBytes, idxBytes,
                vc, b.min.x, b.min.y, b.min.z, b.max.x, b.max.y, b.max.z,
                vc, vc, ic
        );

        byte[] jsonRaw = json.getBytes(StandardCharsets.UTF_8);
        int jsonPad = (4 - (jsonRaw.length % 4)) % 4;
        int jsonChunkLen = jsonRaw.length + jsonPad;
        int totalLen = 12 + 8 + jsonChunkLen + 8 + binBytes.length;

        ByteBuffer out = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN);
        // GLB Header (12 bytes)
        out.putInt(GLB_MAGIC);
        out.putInt(2); // glTF 2.0
        out.putInt(totalLen);
        // JSON Chunk
        out.putInt(jsonChunkLen);
        out.putInt(CHUNK_JSON);
        out.put(jsonRaw);
        for (int i = 0; i < jsonPad; i++) out.put((byte) 0x20); // space padding per glTF spec
        // BIN Chunk
        out.putInt(binBytes.length);
        out.putInt(CHUNK_BIN);
        out.put(binBytes);
        return out.array();
    }
}
