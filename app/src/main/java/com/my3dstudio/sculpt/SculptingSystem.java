package com.my3dstudio.sculpt;

/**
 * SculptingSystem contract (PLANNED — Milestone 6).
 * Brushes: Draw, Smooth, Grab, Inflate, Flatten with brush size, strength, and subdivision support.
 */
public interface SculptingSystem {
    enum BrushType {
        DRAW,
        SMOOTH,
        GRAB,
        INFLATE,
        FLATTEN
    }
}
