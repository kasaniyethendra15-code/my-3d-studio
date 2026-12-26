package com.my3dstudio.core;

/**
 * Future boundary for an optional C++17 NDK / Vulkan acceleration library (libmy3dstudio_core.so)
 * planned at Milestone 6+ (high-poly sculpting BVH, Catmull-Clark subdivision, path tracing).
 * Milestone 1 runs 100% natively in Java + OpenGL ES 3.0 with zero native library requirement.
 */
public interface NativeEngineBridge {
    boolean isAvailable();
    String getBackendName();
}
