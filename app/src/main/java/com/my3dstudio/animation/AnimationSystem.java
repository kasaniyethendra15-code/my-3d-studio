package com.my3dstudio.animation;

/**
 * AnimationSystem contract (PLANNED — Milestone 7).
 * Keyframe insertion/deletion, TRS tracks, Linear/Constant/Bezier interpolation, camera animation.
 */
public interface AnimationSystem {
    enum Interpolation {
        CONSTANT,
        LINEAR,
        BEZIER
    }
}
