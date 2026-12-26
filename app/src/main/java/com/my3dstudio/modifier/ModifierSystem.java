package com.my3dstudio.modifier;

/**
 * ModifierSystem contract (PLANNED — Milestone 6).
 * Non-destructive stack: Subdivision (Catmull-Clark), Mirror, Array, Solidify.
 */
public interface ModifierSystem {
    enum ModifierType {
        SUBDIVISION,
        MIRROR,
        ARRAY,
        SOLIDIFY
    }
}
