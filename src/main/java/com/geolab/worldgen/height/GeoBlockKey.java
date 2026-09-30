package com.geolab.worldgen.height;

/**
 * Lossless block identity for the scientific tall-world path.
 *
 * <p>Vanilla's packed block position is intentionally not used here: its
 * twelve Y bits alias distinct blocks in the 8192-block recipe. Keeping this
 * as a value type makes accidental conversion back to a packed {@code long}
 * visible at the boundary.</p>
 */
public record GeoBlockKey(int x, int y, int z) {
}
