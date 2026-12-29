package com.geolab.worldgen;

/** Preserves the container and its detector; caller must already own its engine lock. */
public interface ScientificUniformPaletteAccess<T> {
    void geolab$fillUniformUnchecked(T value);
    void geolab$shareStorageUnchecked(ScientificPackedStorage.Pool pool);
    boolean geolab$sameSnapshotContents(ScientificUniformPaletteAccess<?> other);
}
