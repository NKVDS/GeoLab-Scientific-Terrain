// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;

/**
 * One local opening episode on a warm bed. The regional glacier profile already
 * accounts for broad thermal weakening. The aperture includes both water and air.
 * See docs/v6/PLAYTEST-0.4.0-v6.10.md for the field analogue and limitations.
 */
public final class AlpineBasalMelt {
    static final double APERTURE_M = 3.0;
    static final double PIT_SCALE_M = 19.0;
    static final int MIN_ROOF_M = 4;
    private static final double ICE_KG_M3 = 910.0;
    private static final double FUSION_J_KG = 335_000.0;
    private static final double SECONDS_PER_YEAR = 365.25 * 86_400.0;

    private AlpineBasalMelt() {}

    /** Upper bound if all geothermal heat goes into fusion at the pressure melting point. */
    public static double geothermalIceMmPerYear(double milliWattsPerSquareMetre) {
        // The conversions from mW to W and m to mm cancel.
        return milliWattsPerSquareMetre * SECONDS_PER_YEAR / (ICE_KG_M3 * FUSION_J_KG);
    }

    record Opening(int grossM, int cavityM) {}

    static Opening open(double iceM, double runnel, double pit) {
        // Keep the onset of the inherited collapse-margin band (centre 0.27,
        // inner half-width 0.10). After full opening let closure, not a second
        // fading mask, account for the loss of air beneath the sagging roof.
        double onset = smoothRamp(0, 0.27 - 0.10, pit);
        double excavated = Math.min(iceM, APERTURE_M * Math.max(runnel, onset));
        // Local proxy for bridging, not a constitutive law. Thick ice transmits less
        // short-scale basal relief. Closure lowers the surface and consumes the opening.
        double ratio = iceM / PIT_SCALE_M;
        double closure = excavated * pit / (1.0 + ratio * ratio);
        int net = (int) Math.round(iceM - excavated);
        int gross = (int) Math.round(iceM - closure);
        // If a roof cannot be supported, let it settle. Never add ice to prop it up.
        if (net < MIN_ROOF_M) return new Opening(net, 0);
        return new Opening(gross, gross - net);
    }
}
