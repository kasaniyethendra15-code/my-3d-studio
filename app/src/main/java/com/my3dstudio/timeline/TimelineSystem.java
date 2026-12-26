package com.my3dstudio.timeline;

/**
 * TimelineSystem contract (PLANNED — Milestone 7).
 * Frame range, current frame scrubbing, FPS settings, and playback state.
 */
public interface TimelineSystem {
    int getStartFrame();
    int getEndFrame();
    int getCurrentFrame();
    float getFps();
    boolean isPlaying();
}
