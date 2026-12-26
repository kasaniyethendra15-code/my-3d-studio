package com.my3dstudio.storage;

/**
 * ProjectStorage contract (PLANNED — Milestone 8).
 * Versioned MY 3D Studio project format (.m3ds): new, open, save, save-as, autosave, recovery.
 */
public interface ProjectStorage {
    int FORMAT_VERSION = 1;
    String FILE_EXTENSION = ".m3ds";
}
