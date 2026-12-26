package com.my3dstudio.viewport;

/**
 * ViewportManager tracks active viewport display options and shading modes.
 */
public final class ViewportManager {
    public enum ShadingMode {
        SOLID,
        SOLID_WIRE,
        WIREFRAME
    }

    private ShadingMode shadingMode = ShadingMode.SOLID;
    private boolean showGrid = true;
    private boolean showAxes = true;
    private int width = 1;
    private int height = 1;

    public ShadingMode getShadingMode() {
        return shadingMode;
    }

    public ShadingMode toggleShadingMode() {
        switch (shadingMode) {
            case SOLID:
                shadingMode = ShadingMode.SOLID_WIRE;
                break;
            case SOLID_WIRE:
                shadingMode = ShadingMode.WIREFRAME;
                break;
            default:
                shadingMode = ShadingMode.SOLID;
                break;
        }
        return shadingMode;
    }

    public boolean isShowGrid() {
        return showGrid;
    }

    public boolean toggleGrid() {
        showGrid = !showGrid;
        showAxes = showGrid;
        return showGrid;
    }

    public boolean isShowAxes() {
        return showAxes;
    }

    public void setSize(int width, int height) {
        this.width = Math.max(1, width);
        this.height = Math.max(1, height);
    }

    public int getWidth() {
        return width;
    }

    public int getHeight() {
        return height;
    }
}
