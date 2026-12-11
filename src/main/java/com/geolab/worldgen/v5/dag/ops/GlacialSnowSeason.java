package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;

/** Annual snowfall from a temperature cycle and a normalized precipitation season. */
final class GlacialSnowSeason {
    static final double ANNUAL_WATER_METRES = 1.2;
    private GlacialSnowSeason() {}

    static double contrast(S2WorldNbt.Identity identity) {
        if (!S2MacroPatchEngine.hasSeasonalCirqueSnow(identity.model())) return Double.NaN;
        // Scenario contrast: the wetter half-year receives .5 + .8/pi of the annual water.
        return switch (identity.seasonCode()) {
            case "s" -> .8;
            case "w" -> -.8;
            default -> 0;
        };
    }

    static double snowWater(double air, double meltIndex, double amplitude, double moisture, double contrast) {
        if (Double.isNaN(contrast))
            return RetreatGroundOperator.annualSnowWaterEquivalent(meltIndex, amplitude, moisture);
        return ANNUAL_WATER_METRES * moisture * snowFraction(air, amplitude, contrast);
    }

    /** Cold and warm halves of the same continuous annual forcing, in water metres. */
    static double halfYearSnowWater(double mean, double amplitude, double moisture, double contrast, boolean cold) {
        double annualFraction = snowFraction(mean, amplitude, contrast);
        double coldFraction;
        if (amplitude == 0) {
            coldFraction = annualFraction * (.5 + contrast / Math.PI);
        } else {
            double a = Math.min(.5 * Math.PI, Math.acos(Math.clamp(mean / amplitude, -1, 1)));
            double b = Math.min(.5 * Math.PI, Math.acos(Math.clamp((mean - 2) / amplitude, -1, 1)));
            double sine = Math.sin(b) - Math.sin(a), span = b - a;
            double squareCosine = .5 * span + .25 * (Math.sin(2 * b) - Math.sin(2 * a));
            double full = a + contrast * Math.sin(a);
            double partial = (2 - mean) * (span + contrast * sine)
                    + amplitude * (sine + contrast * squareCosine);
            coldFraction = Math.clamp((full + .5 * partial) / Math.PI, 0, annualFraction);
        }
        double water = ANNUAL_WATER_METRES * moisture * (cold ? coldFraction : annualFraction - coldFraction);
        // Independent analytic integrals can differ by an ulp when all precipitation is snow.
        return Math.clamp(water, 0, halfYearPrecipitation(moisture, contrast, cold));
    }

    static double halfYearPrecipitation(double moisture, double contrast, boolean cold) {
        return ANNUAL_WATER_METRES * moisture * (.5 + (cold ? contrast : -contrast) / Math.PI);
    }

    static double snowFraction(double mean, double amplitude, double contrast) {
        if (mean + amplitude <= 0) return 1;
        if (mean - amplitude >= 2) return 0;
        if (amplitude == 0) return (2 - mean) / 2;

        // Integrate P=(1+k cos t) and T=mean-amplitude*cos t from the coldest
        // to the warmest instant. Between 0 and 2 C the snow fraction is linear.
        double ca = Math.clamp(mean / amplitude, -1, 1), cb = Math.clamp((mean - 2) / amplitude, -1, 1);
        double a = Math.acos(ca), b = Math.acos(cb);
        double sa = Math.sqrt(1 - ca * ca), sb = Math.sqrt(1 - cb * cb), span = b - a, sine = sb - sa;
        double squareCosine = .5 * (span + sb * cb - sa * ca);
        double full = a + contrast * sa;
        double partial = (2 - mean) * (span + contrast * sine) + amplitude * (sine + contrast * squareCosine);
        return Math.clamp((full + .5 * partial) / Math.PI, 0, 1);
    }
}
