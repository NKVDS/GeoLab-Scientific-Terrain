// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;

/** Local climate-normal and material decisions. Water is in mm water equivalent
 * per unit area. All months describe the same reference year, with no evolving state. */
public final class AlpineSurface {
    private AlpineSurface() {}

    public enum Ground { LIKELY_PERMAFROST, UNCERTAIN, SEASONAL_FROST, UNFROZEN }
    public enum DebrisMotion { CREEP_CANDIDATE, TRANSITIONAL_CANDIDATE, RELICT_CANDIDATE, UNKNOWN }
    public record Season(double snow, double rain, double winterSnow, double meltDemand,
                         double thawIndex, double freezeThaw, double radiation, double meanC,
                         double referenceZeroM, double referenceSnowM) {}
    public record Water(double supply, double melt, double residual, double iceDemand, double sublimation) {
        public double accounted() { return melt + residual + sublimation; }
    }
    public record Soil(Ground ground, double temperatureC, double uncertaintyC, double thawDepth,
                       double iceFraction, double cracking) {}
    public record Basal(double pressureMeltingC, double potentialBedC, double meltLimitMm, boolean temperate) {}

    /** Noon incidence on a sloping facet. A blocked horizon retains diffuse light. */
    static double radiation(double latitude, int month, double eastRise, double southRise, double horizon) {
        double declination = 23.44 * Math.cos((month - 6.5) * Math.PI / 6);
        double zenith = Math.toRadians(latitude - declination);
        double altitude = Math.cos(zenith);
        if (altitude <= 0) return 0;
        double direct = (altitude - southRise * Math.sin(zenith))
                / Math.sqrt(1 + eastRise * eastRise + southRise * southRise);
        double visibility = smoothRamp(-0.1, 0.12, altitude - horizon * Math.abs(Math.sin(zenith)));
        return 0.17 * altitude + 0.83 * visibility * Math.max(0, direct);
    }

    static Season season(PlanetaryClimateSample climate, double h, double eastRise, double southRise,
                         double northHorizon, double southHorizon) {
        double snow = 0, winter = 0, heat = 0, thaw = 0, cycles = 0, solar = 0;
        for (int month = 1; month <= 12; month++) {
            var normal = RegionalLandscape.normal(climate, h, month);
            double solid = normal.precipitationMm() * normal.snowFraction();
            snow += solid;
            boolean northernWinter = month <= 3 || month >= 10;
            if (northernWinter == (climate.latitudeDeg() >= 0)) winter += solid;
            double subsolar = 23.44 * Math.cos((month - 6.5) * Math.PI / 6);
            double light = radiation(climate.latitudeDeg(), month, eastRise, southRise,
                    climate.latitudeDeg() > subsolar ? southHorizon : northHorizon);
            solar += light;
            double degreeDays = (Math.max(0, normal.daytimeC()) + Math.max(0, normal.freezingNightC())
                    + 2 * Math.max(0, normal.meanC())) * (365.25 / 48);
            thaw += degreeDays;
            heat += degreeDays * (1.55 + 2.25 * light);
            if (normal.freezingNightC() < 0 && normal.daytimeC() > 0) cycles++;
        }
        var ref = RegionalLandscape.normal(climate, h, RegionalLandscape.referenceMonth(climate));
        return new Season(snow, Math.max(0, climate.annualPrecipMm() - snow), winter, heat,
                thaw, cycles / 12, solar / 12, climate.meanSeaLevelTempC() - climate.lapseRateCPerM() * h,
                h + ref.meanC() / climate.lapseRateCPerM(), h + (ref.meanC() - 1) / climate.lapseRateCPerM());
    }

    static Water balance(Season s, double windOut, double windIn, double slideOut, double slideIn,
                         double exposureLoss) {
        double available = s.snow - windOut - slideOut + windIn + slideIn;
        if (available < -1e-7 || Math.min(windOut, slideOut) < 0 || windOut + slideOut > s.snow + 1e-7)
            throw new IllegalArgumentException("Snow export exceeds local supply");
        double sublimated = Math.max(0, available) * clamp(exposureLoss, 0, 1);
        double stored = Math.max(0, available - sublimated);
        double melt = Math.min(stored, s.meltDemand);
        return new Water(available, melt, Math.max(0, stored - melt), s.meltDemand - melt, sublimated);
    }

    // A thin dark veneer enhances ablation. A thick mantle insulates the ice.
    public static double debrisMeltFactor(double depthM) {
        if (depthM <= 0) return 1;
        return (1 + 0.36 * smoothRamp(0, 0.018, depthM)) / (1 + depthM / 0.13);
    }

    static Soil soil(Season s, double retainedSnow, double permeability, double joints) {
        double moisture = smoothRamp(120, 1050, s.snow + s.rain)
                * (1 - 0.76 * smoothRamp(-14, -10, permeability));
        double insulation = smoothRamp(40, 540, s.winterSnow + 0.25 * retainedSnow);
        double temperature = s.meanC + 2.6 * (s.radiation - 0.32) + 1.9 * insulation;
        double uncertainty = 1.2 + 0.6 * insulation;
        Ground ground = temperature < -uncertainty ? Ground.LIKELY_PERMAFROST
                : temperature <= uncertainty ? Ground.UNCERTAIN
                : s.freezeThaw > 0 || s.snow > 10 ? Ground.SEASONAL_FROST : Ground.UNFROZEN;
        double depth = ground == Ground.LIKELY_PERMAFROST
                ? Math.min(4, 0.052 * Math.sqrt(s.thawIndex / (1 + 2.5 * moisture))) : Double.NaN;
        double ice = ground == Ground.LIKELY_PERMAFROST ? 0.48 * moisture * smoothRamp(0, 6, -temperature) : 0;
        return new Soil(ground, temperature, uncertainty, depth, ice,
                moisture * s.freezeThaw * (0.25 + 0.75 * joints));
    }

    public static DebrisMotion debrisMotion(Soil ground, int ice, double slope, double relief) {
        if (ice == 0 && ground.ground != Ground.UNCERTAIN && ground.temperatureC > ground.uncertaintyC)
            return DebrisMotion.RELICT_CANDIDATE;
        if (ice < 1 || ground.iceFraction <= 0 || relief <= 0) return DebrisMotion.UNKNOWN;
        return ice >= 3 && slope >= 0.08 && slope <= 0.70 && relief >= 2
                ? DebrisMotion.CREEP_CANDIDATE : DebrisMotion.TRANSITIONAL_CANDIDATE;
    }

    /** Pressure melting depression and a conductive upper-bound screen, not a flow solver. */
    public static Basal basal(double temperatureC, double fluxMw, double thicknessM) {
        double pressure = -7.4e-8 * 910 * 9.81 * thicknessM;
        double conductive = temperatureC + fluxMw * 0.001 * thicknessM / 2.2;
        boolean warm = thicknessM > 0 && conductive >= pressure;
        double loss = thicknessM <= 0 ? 0 : Math.max(0, pressure - temperatureC) * 2200 / thicknessM;
        double limit = warm ? AlpineBasalMelt.geothermalIceMmPerYear(Math.max(0, fluxMw - loss)) : 0;
        return new Basal(pressure, conductive, limit, warm);
    }
}
