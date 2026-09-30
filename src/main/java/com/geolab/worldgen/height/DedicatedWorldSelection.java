package com.geolab.worldgen.height;

/** Explicit dedicated-server creation input, not a preset inferred from height. */
public interface DedicatedWorldSelection {
    String geolab$selectedPreset();
}
