package com.geolab.worldgen.v5;

import com.geolab.worldgen.height.TallWorldCapabilities;

/**
 * V5 S1 uses its own generator, scene archive, and save/reopen identity path.
 * It must not borrow the V4 native-publication admission decision.
 *
 * <p>The capability tuple records the reviewed tall-engine adapter evidence
 * already exercised by the V5 fresh/reopen probes. It does not certify the
 * terrain model, scientific calibration, long-flight performance, or shaders.</p>
 */
public final class V5S1ProductionAdmission {
    private V5S1ProductionAdmission() {}

    public static TallWorldCapabilities capabilities() {
        return new TallWorldCapabilities(true, true, true, true, true, true, true, true, true);
    }
}
