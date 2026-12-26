package com.my3dstudio.timeline;

/**
 * Real TimelineEngine managing frame range, FPS, playback clock, and current frame.
 */
public final class TimelineEngine implements TimelineSystem {
    private int startFrame = 1;
    private int endFrame = 120;
    private int currentFrame = 1;
    private float fps = 24.0f;
    private boolean playing = false;
    private float accumSec = 0f;

    @Override
    public int getStartFrame() { return startFrame; }
    @Override
    public int getEndFrame() { return endFrame; }
    @Override
    public int getCurrentFrame() { return currentFrame; }
    @Override
    public float getFps() { return fps; }
    @Override
    public boolean isPlaying() { return playing; }

    public void setFrameRange(int start, int end) {
        this.startFrame = Math.max(0, start);
        this.endFrame = Math.max(this.startFrame + 1, end);
        this.currentFrame = Math.max(this.startFrame, Math.min(this.endFrame, this.currentFrame));
    }

    public void setCurrentFrame(int frame) {
        this.currentFrame = Math.max(startFrame, Math.min(endFrame, frame));
        this.accumSec = 0f;
    }

    public void setFps(float fps) {
        this.fps = Math.max(1f, Math.min(120f, fps));
    }

    public void setPlaying(boolean playing) {
        this.playing = playing;
        this.accumSec = 0f;
    }

    public boolean togglePlaying() {
        setPlaying(!playing);
        return playing;
    }

    public void stepForward() {
        currentFrame = (currentFrame >= endFrame) ? startFrame : currentFrame + 1;
    }

    public void stepBackward() {
        currentFrame = (currentFrame <= startFrame) ? endFrame : currentFrame - 1;
    }

    /**
     * Advances playback by {@code deltaSeconds}. Returns true if frame changed.
     */
    public boolean advance(float deltaSeconds) {
        if (!playing || deltaSeconds <= 0f) return false;
        accumSec += deltaSeconds;
        float frameDur = 1f / fps;
        if (accumSec < frameDur) return false;
        int steps = (int) (accumSec / frameDur);
        accumSec -= steps * frameDur;
        int span = endFrame - startFrame + 1;
        currentFrame = startFrame + ((currentFrame - startFrame + steps) % span);
        return true;
    }
}
