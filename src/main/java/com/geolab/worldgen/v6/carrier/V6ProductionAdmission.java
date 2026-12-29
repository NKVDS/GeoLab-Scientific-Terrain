package com.geolab.worldgen.v6.carrier;

import com.geolab.worldgen.height.TallWorldCapabilities;

/**
 * Independent 8192 tall-world engine adapter capability admission for V6.
 * Keeps {@code com.geolab.worldgen.v6.*} completely decoupled from V5 classes.
 */
public final class V6ProductionAdmission {
    private V6ProductionAdmission() {}

    public static TallWorldCapabilities capabilities() {
        return new TallWorldCapabilities(true, true, true, true, true, true, true, true, true);
    }
}
