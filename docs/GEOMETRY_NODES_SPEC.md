# Geometry Nodes — Architecture & Implementation Plan

Per Section 11 of the MY 3D STUDIO specification, the procedural Geometry Nodes system is intentionally scheduled **after** the core modelling, sculpting, animation, rendering, and storage milestones (v1.0.0).

## Planned Node Architecture (`com.my3dstudio.nodes`)

```mermaid
flowchart LR
    Input["Geometry Input"] --> Xform["Transform Node"]
    Prim["Mesh Generator (Cube/Sphere/Torus)"] --> Inst["Instance on Points"]
    Xform --> Out["Group Output"]
    Inst --> Out
```

### Core Types
1. **`NodeGraph`**: Directed Acyclic Graph (DAG) with topological sort and cycle detection.
2. **`NodePort`**: Typed sockets (`GEOMETRY`, `VEC3`, `FLOAT`, `INT`, `BOOL`).
3. **`NodeEvaluator`**: Memoized dirty-node evaluation so moving one slider re-evaluates only downstream nodes.
4. **Planned v1.1 Node Set**:
   - `GroupInputNode` / `GroupOutputNode`
   - `TransformGeometryNode`
   - `MeshPrimitiveNode` (Cube, UV Sphere, Cylinder, Torus, Plane)
   - `JoinGeometryNode`
   - `InstanceOnPointsNode`
   - `SubdivideMeshNode`
   - `NoiseDisplaceNode`
5. **Mobile UX**: Dedicated touch canvas with 2-finger pan/pinch zoom, large socket hit targets (`>= 36dp`), and bottom inspector sheet for selected node parameters.
