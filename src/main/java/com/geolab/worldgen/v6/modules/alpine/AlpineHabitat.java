// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.Cover;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;

/** Substrate, disturbance, available water and length of the thaw season gate vegetation.
 * The soil horizon replaces an existing mineral layer and cannot lift a bank. */
public final class AlpineHabitat {
    private AlpineHabitat() {}

    static boolean sharpCrest(AlpineSituation site) {
        return switch (site) {
            case KNIFE_EDGED_ARETE, SYMMETRIC_PYRAMIDAL_HORN, ASYMMETRIC_SKEWED_HORN,
                    TALL_NARROW_MONOLITH_HORN, LOW_STOCKY_POLYHEDRAL_HORN -> true;
            default -> false;
        };
    }

    static boolean retainsSoil(AlpineSituation site, int depth, double grade, double crest,
                               double summitDistance, double windLoss, double snowSupply) {
        if (sharpCrest(site) || site == AlpineSituation.ROCK_WALL
                || site == AlpineSituation.STRUCTURAL_SUMMIT && summitDistance < 20) return false;
        // Sheltered benches can retain fines at the same elevation as scoured ridges.
        double exposure = Math.max(crest, windLoss / Math.max(1, snowSupply));
        if (site == AlpineSituation.ASYMMETRIC_STRUCTURAL_RIDGE || site == AlpineSituation.BEDROCK_SPUR
                || site == AlpineSituation.STRUCTURAL_SUMMIT) {
            if (grade > 0.32 || depth < 2 || exposure > 0.25) return false;
        }
        return exposure < 0.48 && (depth > 1 || grade < 0.44 && exposure < 0.28);
    }

    static Cover choose(AlpineSituation site, ScientificDepositType material, double grade,
                        AlpineSlopeTransfers.Cover cover, int snowEighths,
                        double formerIce, double retreat, boolean riparian) {
        if (material==null || material.gravityFalling() || grade>=0.74 || snowEighths>=8
                || site==AlpineSituation.EXPOSED_SHORE || site==AlpineSituation.CIRQUE_MARGIN
                || site==AlpineSituation.GRAVEL_BAR) return Cover.NONE;
        double heat = cover.heat();
        double available = cover.rainMm()+cover.meltMm();
        double wetness = available/(120 + 0.34*heat) * (1-0.6*smoothRamp(0.1,0.75,grade));
        boolean fresh = formerIce>0.18 && retreat<0.20 && material==ScientificDepositType.GLACIAL_TILL;
        if (heat<60 || available<110 || cover.soilIce()>0.38) return Cover.NONE;
        if (fresh || grade>0.52 || wetness<0.40) return Cover.SKELETAL;
        if (riparian && grade<0.14 && snowEighths==0 && wetness>0.75) return Cover.WET_SOIL;
        if (heat<220 || snowEighths>0 || cover.persistedMm()>75)
            return wetness>0.64 ? Cover.SNOWBED : Cover.SKELETAL;
        if (wetness<0.68) return Cover.STEPPE;
        return grade<0.41 && heat>315 ? Cover.MEADOW : Cover.TUNDRA;
    }
}
