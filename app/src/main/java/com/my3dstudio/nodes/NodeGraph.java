package com.my3dstudio.nodes;

import com.my3dstudio.core.math.Mat4;
import com.my3dstudio.core.math.Quat;
import com.my3dstudio.core.math.Vec3;
import com.my3dstudio.mesh.MeshData;
import com.my3dstudio.mesh.MeshEditorEngine;
import com.my3dstudio.modifier.ModifierEngine;
import com.my3dstudio.objects.ObjectManager;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Real procedural Geometry Nodes Directed Acyclic Graph (DAG) engine.
 * Supports cycle detection, topological ordering, memoized evaluation, and live mesh output.
 */
public final class NodeGraph {
    public enum NodeType {
        PRIMITIVE("Primitive"),
        TRANSFORM("Transform"),
        SUBDIVIDE("Subdivide"),
        DISPLACE("Noise Displace"),
        ARRAY_INSTANCE("Array Instance"),
        OUTPUT("Group Output");

        public final String displayName;
        NodeType(String displayName) { this.displayName = displayName; }
    }

    public static final class Node {
        public final String id;
        public final NodeType type;
        public String label;
        public final List<String> inputNodeIds = new ArrayList<>();
        public final Map<String, Float> floatParams = new HashMap<>();
        public ObjectManager.PrimitiveType primitiveType = ObjectManager.PrimitiveType.ICOSPHERE;
        public boolean enabled = true;
        public float canvasX = 40f;
        public float canvasY = 120f;

        public Node(String id, NodeType type, String label) {
            this.id = id;
            this.type = type;
            this.label = label;
        }

        public float getFloat(String key, float def) {
            Float v = floatParams.get(key);
            return v != null ? v : def;
        }

        public void setFloat(String key, float val) {
            floatParams.put(key, val);
        }
    }

    private final Map<String, Node> nodes = new LinkedHashMap<>();
    private final Map<String, MeshData> cache = new HashMap<>();
    private String outputNodeId;
    private int nextId = 1;

    public Node addNode(NodeType type, String label) {
        String id = "node_" + (nextId++);
        Node n = new Node(id, type, label);
        nodes.put(id, n);
        if (type == NodeType.OUTPUT) {
            outputNodeId = id;
        }
        cache.clear();
        return n;
    }

    public boolean connect(String fromNodeId, String toNodeId) {
        if (!nodes.containsKey(fromNodeId) || !nodes.containsKey(toNodeId)) return false;
        if (fromNodeId.equals(toNodeId)) return false;
        Node target = nodes.get(toNodeId);
        if (target.inputNodeIds.contains(fromNodeId)) return true;

        target.inputNodeIds.add(fromNodeId);
        if (hasCycle()) {
            target.inputNodeIds.remove(fromNodeId);
            return false;
        }
        cache.clear();
        return true;
    }

    public void disconnectAllInputs(String nodeId) {
        Node n = nodes.get(nodeId);
        if (n != null) {
            n.inputNodeIds.clear();
            cache.clear();
        }
    }

    public void invalidate() {
        cache.clear();
    }

    public Node getNode(String id) {
        return nodes.get(id);
    }

    public List<Node> getNodes() {
        return Collections.unmodifiableList(new ArrayList<>(nodes.values()));
    }

    public String getOutputNodeId() {
        return outputNodeId;
    }

    /**
     * Detects any cycle in the node graph using Kahn's topological in-degree check.
     */
    public boolean hasCycle() {
        Map<String, Integer> inDegree = new HashMap<>();
        Map<String, List<String>> adj = new HashMap<>();
        for (String id : nodes.keySet()) {
            inDegree.put(id, 0);
            adj.put(id, new ArrayList<>());
        }
        for (Node n : nodes.values()) {
            for (String src : n.inputNodeIds) {
                if (adj.containsKey(src)) {
                    adj.get(src).add(n.id);
                    inDegree.put(n.id, inDegree.get(n.id) + 1);
                }
            }
        }
        Deque<String> q = new ArrayDeque<>();
        for (Map.Entry<String, Integer> e : inDegree.entrySet()) {
            if (e.getValue() == 0) q.add(e.getKey());
        }
        int visited = 0;
        while (!q.isEmpty()) {
            String cur = q.removeFirst();
            visited++;
            for (String nxt : adj.get(cur)) {
                int d = inDegree.get(nxt) - 1;
                inDegree.put(nxt, d);
                if (d == 0) q.addLast(nxt);
            }
        }
        return visited != nodes.size();
    }

    /**
     * Evaluates the DAG up to the Group Output node.
     */
    public MeshData evaluate() {
        if (outputNodeId == null || !nodes.containsKey(outputNodeId) || hasCycle()) {
            return null;
        }
        return evalNode(outputNodeId, new HashSet<>());
    }

    private MeshData evalNode(String id, Set<String> stack) {
        if (cache.containsKey(id)) {
            return cache.get(id);
        }
        Node n = nodes.get(id);
        if (n == null || !stack.add(id)) {
            return null;
        }

        MeshData inputMesh = null;
        if (!n.inputNodeIds.isEmpty()) {
            inputMesh = evalNode(n.inputNodeIds.get(0), stack);
        }

        MeshData result;
        if (!n.enabled && inputMesh != null && n.type != NodeType.PRIMITIVE) {
            result = inputMesh;
        } else {
            switch (n.type) {
                case PRIMITIVE:
                    result = ObjectManager.createPrimitive(n.primitiveType);
                    break;
                case TRANSFORM:
                    result = (inputMesh == null) ? null : applyTransform(
                            inputMesh,
                            n.getFloat("tx", 0f),
                            n.getFloat("ty", 0f),
                            n.getFloat("tz", 0f),
                            n.getFloat("rotY", 0f),
                            n.getFloat("scale", 1f)
                    );
                    break;
                case SUBDIVIDE:
                    if (inputMesh == null) {
                        result = null;
                    } else {
                        int lv = Math.max(1, Math.min(2, Math.round(n.getFloat("levels", 1f))));
                        result = ModifierEngine.applySubdivision(inputMesh, lv);
                    }
                    break;
                case DISPLACE:
                    result = (inputMesh == null) ? null : applyNoiseDisplace(
                            inputMesh,
                            n.getFloat("strength", 0.15f),
                            n.getFloat("frequency", 2.2f),
                            n.getFloat("seed", 0.0f)
                    );
                    break;
                case ARRAY_INSTANCE:
                    if (inputMesh == null) {
                        result = null;
                    } else {
                        int count = Math.max(1, Math.min(6, Math.round(n.getFloat("count", 1f))));
                        float stepX = n.getFloat("stepX", 2.2f);
                        result = (count <= 1) ? inputMesh : ModifierEngine.applyArray(inputMesh, count, stepX, 0f, 0f);
                    }
                    break;
                case OUTPUT:
                default:
                    result = inputMesh;
                    break;
            }
        }

        stack.remove(id);
        if (result != null) {
            cache.put(id, result);
        }
        return result;
    }

    /**
     * Builds the default ready-to-tweak Geometry Nodes preset graph:
     * Primitive -> Subdivide -> Noise Displace -> Transform -> Array Instance -> Output
     */
    public static NodeGraph createDefaultPreset() {
        NodeGraph g = new NodeGraph();
        Node prim = g.addNode(NodeType.PRIMITIVE, "Base Primitive");
        prim.primitiveType = ObjectManager.PrimitiveType.ICOSPHERE;
        prim.canvasX = 40f; prim.canvasY = 180f;

        Node sub = g.addNode(NodeType.SUBDIVIDE, "Subdivide");
        sub.setFloat("levels", 1f);
        sub.enabled = false;
        sub.canvasX = 280f; sub.canvasY = 110f;

        Node disp = g.addNode(NodeType.DISPLACE, "Noise Displace");
        disp.setFloat("strength", 0.18f);
        disp.setFloat("frequency", 2.6f);
        disp.setFloat("seed", 0.0f);
        disp.canvasX = 520f; disp.canvasY = 200f;

        Node xform = g.addNode(NodeType.TRANSFORM, "Transform");
        xform.setFloat("scale", 1.0f);
        xform.setFloat("rotY", 0.0f);
        xform.setFloat("ty", 0.0f);
        xform.canvasX = 760f; xform.canvasY = 130f;

        Node arr = g.addNode(NodeType.ARRAY_INSTANCE, "Instances");
        arr.setFloat("count", 1f);
        arr.setFloat("stepX", 2.4f);
        arr.enabled = false;
        arr.canvasX = 1000f; arr.canvasY = 210f;

        Node out = g.addNode(NodeType.OUTPUT, "Group Output");
        out.canvasX = 1240f; out.canvasY = 160f;

        g.connect(prim.id, sub.id);
        g.connect(sub.id, disp.id);
        g.connect(disp.id, xform.id);
        g.connect(xform.id, arr.id);
        g.connect(arr.id, out.id);
        return g;
    }

    private static MeshData applyTransform(MeshData src, float tx, float ty, float tz, float rotYDeg, float scale) {
        float s = Math.max(0.05f, scale);
        Mat4 m = Mat4.composeTRS(
                new Vec3(tx, ty, tz),
                Quat.fromAxisAngle(new Vec3(0f, 1f, 0f), rotYDeg),
                new Vec3(s, s, s)
        );
        float[] nm = m.normalMatrix3();
        int vc = src.getVertexCount();
        float[] pos = new float[src.positions.length];
        float[] norm = new float[src.normals.length];
        for (int i = 0; i < vc; i++) {
            Vec3 p = m.transformPoint(new Vec3(src.positions[i * 3], src.positions[i * 3 + 1], src.positions[i * 3 + 2]));
            pos[i * 3] = p.x; pos[i * 3 + 1] = p.y; pos[i * 3 + 2] = p.z;
            float nx = src.normals[i * 3], ny = src.normals[i * 3 + 1], nz = src.normals[i * 3 + 2];
            Vec3 rn = new Vec3(
                    nm[0] * nx + nm[3] * ny + nm[6] * nz,
                    nm[1] * nx + nm[4] * ny + nm[7] * nz,
                    nm[2] * nx + nm[5] * ny + nm[8] * nz
            ).normalized();
            if (rn.lengthSq() < 1e-6f) rn = new Vec3(0, 1, 0);
            norm[i * 3] = rn.x; norm[i * 3 + 1] = rn.y; norm[i * 3 + 2] = rn.z;
        }
        return new MeshData(pos, norm, src.uvs.clone(), src.indices.clone(), src.wireIndices.clone());
    }

    private static MeshData applyNoiseDisplace(MeshData src, float strength, float freq, float seed) {
        if (Math.abs(strength) < 1e-4f) return src;
        int vc = src.getVertexCount();
        float[] pos = src.positions.clone();
        for (int i = 0; i < vc; i++) {
            float x = pos[i * 3], y = pos[i * 3 + 1], z = pos[i * 3 + 2];
            double n = Math.sin(x * freq + seed) * Math.cos(y * freq + seed * 0.7)
                    + 0.5 * Math.sin((z * freq * 1.37) + x * freq * 0.63 + seed * 1.3);
            float disp = (float) (n * 0.66 * strength);
            pos[i * 3]     += src.normals[i * 3] * disp;
            pos[i * 3 + 1] += src.normals[i * 3 + 1] * disp;
            pos[i * 3 + 2] += src.normals[i * 3 + 2] * disp;
        }
        MeshData out = new MeshData(pos, src.normals.clone(), src.uvs.clone(), src.indices.clone(), src.wireIndices.clone());
        return MeshEditorEngine.recomputeSmoothNormals(out);
    }
}
