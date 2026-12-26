package com.my3dstudio.material;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Pure-Java TextureManager holding procedural studio textures (Checker, UV Grid, Marble, Carbon)
 * and user-loaded image textures as raw ARGB pixel buffers for OpenGL ES 3.0 upload.
 */
public final class TextureManager {
    public static final String TEX_NONE = "none";
    public static final String TEX_CHECKER = "proc_checker";
    public static final String TEX_GRID = "proc_grid";
    public static final String TEX_MARBLE = "proc_marble";
    public static final String TEX_CARBON = "proc_carbon";

    public static final class TextureAsset {
        public final String id;
        public final String name;
        public final int width;
        public final int height;
        public final int[] argbPixels;
        public final int version;

        public TextureAsset(String id, String name, int width, int height, int[] argbPixels, int version) {
            this.id = id;
            this.name = name;
            this.width = width;
            this.height = height;
            this.argbPixels = argbPixels;
            this.version = version;
        }
    }

    private final Map<String, TextureAsset> assets = new LinkedHashMap<>();
    private int versionSeq = 1;

    public TextureManager() {
        registerProcedural(TEX_CHECKER, "Checkerboard", generateChecker(256, 8));
        registerProcedural(TEX_GRID, "UV Grid", generateUvGrid(256));
        registerProcedural(TEX_MARBLE, "Marble", generateMarble(256));
        registerProcedural(TEX_CARBON, "Carbon Weave", generateCarbon(256));
    }

    private void registerProcedural(String id, String name, int[] px) {
        assets.put(id, new TextureAsset(id, name, 256, 256, px, versionSeq++));
    }

    public TextureAsset registerCustomImage(String name, int width, int height, int[] argbPixels) {
        String id = "img_" + (versionSeq++);
        TextureAsset asset = new TextureAsset(id, name, width, height, argbPixels, versionSeq);
        assets.put(id, asset);
        return asset;
    }

    public TextureAsset get(String id) {
        return id == null ? null : assets.get(id);
    }

    public Map<String, TextureAsset> getAll() {
        return Collections.unmodifiableMap(assets);
    }

    private static int[] generateChecker(int size, int cells) {
        int[] px = new int[size * size];
        int step = Math.max(1, size / cells);
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean dark = (((x / step) + (y / step)) & 1) == 0;
                int v = dark ? 68 : 212;
                px[y * size + x] = rgb(v, v, dark ? v + 6 : v);
            }
        }
        return px;
    }

    private static int[] generateUvGrid(int size) {
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                boolean border = (x % 32 == 0 || y % 32 == 0);
                boolean major = (x % 64 == 0 || y % 64 == 0);
                if (major) {
                    px[y * size + x] = rgb(240, 140, 58);
                } else if (border) {
                    px[y * size + x] = rgb(140, 152, 174);
                } else {
                    int r = 46 + (x * 48) / size;
                    int g = 50 + (y * 48) / size;
                    int b = 64 + ((x + y) * 24) / (size * 2);
                    px[y * size + x] = rgb(r, g, b);
                }
            }
        }
        return px;
    }

    private static int[] generateMarble(int size) {
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                double fx = (double) x / size * 6.0;
                double fy = (double) y / size * 6.0;
                double turb = Math.sin(fx * 2.1 + fy * 1.4) * 0.45
                        + Math.sin(fx * 4.7 - fy * 3.3) * 0.25
                        + Math.cos(fy * 6.2 + fx * 2.5) * 0.15;
                double vein = 0.5 + 0.5 * Math.sin((fx + fy * 0.6 + turb * 2.0) * Math.PI);
                int r = (int) (170 + 68 * vein);
                int g = (int) (168 + 66 * vein);
                int b = (int) (174 + 62 * vein);
                px[y * size + x] = rgb(r, g, b);
            }
        }
        return px;
    }

    private static int[] generateCarbon(int size) {
        int[] px = new int[size * size];
        for (int y = 0; y < size; y++) {
            for (int x = 0; x < size; x++) {
                int cx = x % 16;
                int cy = y % 16;
                boolean diag = ((x / 16 + y / 16) & 1) == 0;
                double wave = diag ? Math.sin(cx / 16.0 * Math.PI) : Math.sin(cy / 16.0 * Math.PI);
                int v = (int) (26 + wave * 42);
                px[y * size + x] = rgb(v, v + 2, v + 5);
            }
        }
        return px;
    }

    private static int rgb(int r, int g, int b) {
        return (0xFF << 24)
                | (Math.max(0, Math.min(255, r)) << 16)
                | (Math.max(0, Math.min(255, g)) << 8)
                | Math.max(0, Math.min(255, b));
    }
}
