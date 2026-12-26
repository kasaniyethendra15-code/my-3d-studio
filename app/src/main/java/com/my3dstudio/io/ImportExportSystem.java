package com.my3dstudio.io;

/**
 * ImportExportSystem contract (PLANNED — Milestone 8).
 * Interchange formats: GLB, glTF 2.0, OBJ.
 * Optional isolated GPL-compliant .blend bridge boundary documented in FEASIBILITY_AND_ARCHITECTURE.md.
 */
public interface ImportExportSystem {
    enum Format {
        GLB,
        GLTF,
        OBJ,
        BLEND_EXTERNAL
    }
}
