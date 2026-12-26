package com.my3dstudio.mesh;

/**
 * MeshEditor contract (PLANNED — Milestone 4).
 * Will host half-edge topology editing: Object/Edit mode switching, vertex/edge/face selection,
 * Extrude, Inset, Bevel, Loop Cut, Knife, Merge, and Bridge Edges.
 */
public interface MeshEditor {
    enum EditMode {
        OBJECT,
        EDIT_VERTEX,
        EDIT_EDGE,
        EDIT_FACE
    }

    EditMode getMode();
}
