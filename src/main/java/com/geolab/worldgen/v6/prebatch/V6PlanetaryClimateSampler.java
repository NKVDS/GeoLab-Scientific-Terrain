package com.geolab.worldgen.v6.prebatch;

import com.geolab.worldgen.v6.core.V6DeterministicHash;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;

/**
 * Single-pass 90,000m planetary 3-cell atmospheric circulation, Rossby wave perturbation,
 * Thornthwaite moisture index, and baseline Equilibrium Line Altitude (ELA) sampler.
 *
 * <p>Operates purely in V6 without calling legacy V5 glacier evolution operators.</p>
 */
public final class V6PlanetaryClimateSampler {
    private final V6WorldIdentity identity;
    private final long waveSeed;

    public V6PlanetaryClimateSampler(V6WorldIdentity identity) {
        this.identity = identity;
        this.waveSeed = identity.planetWaveSeed();
    }

    public FoundationFieldBus.PlanetaryClimateSample sampleAt(int worldX, int worldZ) {
        // 1000 blocks = 1 deg latitude (poleDistanceMetres = 90,000 m)
        double rawLatDeg = (identity.equatorZ() - (double) worldZ) / 1000.0;
        double latDeg = V6DeterministicHash.clamp(rawLatDeg, -89.5, 89.5);
        double absLat = Math.abs(latDeg);

        // Planetary stationary Rossby wave (wavelength ~18,000 m & ~9,500 m)
        double rossbyPhase = (worldX / 18000.0) * Math.PI * 2.0
                + 0.65 * V6DeterministicHash.gradientNoise2D(waveSeed ^ 0x11A7L, worldX / 12000.0, worldZ / 12000.0);
        double midLatWeight = Math.sin(Math.toRadians(V6DeterministicHash.clamp(absLat, 0.0, 90.0) * 2.0));
        double rossbyLatShiftDeg = 3.2 * Math.sin(rossbyPhase) * (midLatWeight * midLatWeight);
        double effectiveAbsLat = V6DeterministicHash.clamp(absLat + rossbyLatShiftDeg, 0.0, 89.5);

        // 3-cell prevailing wind vector (Hadley 0..30, Ferrel 30..60, Polar 60..90)
        double windU;
        double windV;
        double signHem = latDeg >= 0.0 ? 1.0 : -1.0;
        if (effectiveAbsLat < 30.0) {
            // Trade winds: easterly (-X) and equatorward
            double t = effectiveAbsLat / 30.0;
            windU = -0.82 + 0.25 * t;
            windV = signHem * (0.45 * (1.0 - t));
        } else if (effectiveAbsLat < 60.0) {
            // Westerlies: strong westerly (+X) and poleward
            double t = (effectiveAbsLat - 30.0) / 30.0;
            windU = 0.92 * Math.sin(t * Math.PI) + 0.25;
            windV = -signHem * 0.35 * Math.sin(t * Math.PI);
        } else {
            // Polar easterlies
            double t = (effectiveAbsLat - 60.0) / 30.0;
            windU = -0.65 * V6DeterministicHash.clamp(t + 0.2, 0.0, 1.0);
            windV = signHem * 0.30;
        }
        // Subtle mesoscale deflection
        windU += 0.14 * V6DeterministicHash.gradientNoise2D(waveSeed ^ 0x22B8L, worldX / 6400.0, worldZ / 6400.0);
        windV += 0.14 * V6DeterministicHash.gradientNoise2D(waveSeed ^ 0x33C9L, worldX / 6400.0, worldZ / 6400.0);

        // Sea-level reference temperature & seasonality anchored to selected thermal belt + latitude gradient
        double baseSeaTempC = switch (identity.climateThermalCode()) {
            case "A" -> 27.5;
            case "B" -> 24.5;
            case "C" -> 21.0;
            case "Do" -> 13.5;
            case "Dc" -> 14.5;
            case "E" -> 4.0;
            case "F" -> -4.5;
            default -> 14.0;
        };
        double latDeltaDeg = effectiveAbsLat - Math.abs(identity.spawnLatitudeDeg());
        double meanSeaLevelTempC = baseSeaTempC - 0.42 * latDeltaDeg
                + 0.9 * V6DeterministicHash.gradientNoise2D(waveSeed ^ 0x44DAL, worldX / 9000.0, worldZ / 9000.0);

        double seasonalAmpC = switch (identity.climateThermalCode()) {
            case "A" -> 2.2;
            case "B" -> 13.5;
            case "C" -> 9.5;
            case "Do" -> 7.5;
            case "Dc" -> 17.5;
            case "E" -> 21.0;
            case "F" -> 18.0;
            default -> 14.0;
        } + 0.12 * effectiveAbsLat;
        if (identity.usesRegionalLandforms()) {
            // Reference lowlands, before the elevation adjustment. Preserve a
            // short subarctic summer and a polar warmest month below 10 C.
            switch (identity.climateThermalCode()) {
                case "F" -> seasonalAmpC = 10.5;
                case "E" -> {
                    meanSeaLevelTempC -= 9.0;
                    seasonalAmpC = 20.0;
                }
                case "Do" -> seasonalAmpC = 10.0;
                case "Dc" -> seasonalAmpC = 17.5;
            }
        }

        double baseIm = switch (identity.moistureClass()) {
            case "Im-A" -> 125.0;
            case "Im-B" -> 55.0;
            case "Im-C" -> -6.0;
            case "Im-D_E", "Im-D/E" -> -52.0;
            default -> 30.0;
        };
        double localIm = baseIm + 16.0 * V6DeterministicHash.fbm2D(
                waveSeed ^ 0x55EBL, worldX / 5200.0, worldZ / 5200.0, 3, 2.0, 0.5);
        double annualPrecipMm = V6DeterministicHash.clamp(950.0 + localIm * 8.5, 180.0, 3600.0);

        // Moist adiabatic lapse rate (wetter -> lower ~0.0056 C/m; drier -> higher ~0.0069 C/m)
        double dryness01 = V6DeterministicHash.clamp((80.0 - localIm) / 160.0, 0.0, 1.0);
        double lapseRate = 0.00555 + dryness01 * 0.00145;

        // Scientific Equilibrium Line Altitude (ELA_0) consistent with V6 Spec 06 §1
        double zoneBaseElaM = climateBeltElaM(identity.climateThermalCode());
        double moistureElaShiftM = switch (identity.moistureClass()) {
            case "Im-A" -> -280.0;
            case "Im-B" -> -60.0;
            case "Im-C" -> +190.0;
            case "Im-D_E", "Im-D/E" -> +410.0;
            default -> 0.0;
        };
        double seasonElaShiftM = switch (identity.seasonCode()) {
            case "f" -> -65.0;
            case "s" -> -25.0;
            case "w" -> +85.0;
            default -> 0.0;
        };
        double baselineElaM = V6DeterministicHash.clamp(
                zoneBaseElaM + moistureElaShiftM + seasonElaShiftM - latDeltaDeg * 48.0
                        + 75.0 * V6DeterministicHash.gradientNoise2D(waveSeed ^ 0x66FCL, worldX / 7500.0, worldZ / 7500.0),
                750.0, identity.usesRegionalLandforms() ? 6400.0 : 4880.0);

        return new FoundationFieldBus.PlanetaryClimateSample(
                latDeg,
                meanSeaLevelTempC,
                seasonalAmpC,
                localIm,
                annualPrecipMm,
                windU,
                windV,
                lapseRate,
                baselineElaM,
                identity.climateThermalCode(),
                identity.moistureClass(),
                identity.seasonCode()
        );
    }

    static double climateBeltElaM(String belt) {
        return switch (belt) {
            case "A" -> 4620.0;
            case "B" -> 4550.0;
            case "C" -> 4180.0;
            case "Do" -> 2720.0;
            case "Dc" -> 3520.0;
            case "E" -> 2050.0;
            case "F" -> 1080.0;
            default -> 3500.0;
        };
    }
}
