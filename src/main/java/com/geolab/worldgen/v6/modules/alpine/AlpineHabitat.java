// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.Cover;
import com.geolab.worldgen.v6.spi.V6ColumnProfile.Plant;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.gradientNoise2D;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.hashCoords;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.unitDouble;
import static com.geolab.worldgen.v6.core.V6DeterministicHash.smoothRamp;

/** Substrate, disturbance, available water and length of the thaw season gate vegetation.
 * The soil horizon replaces an existing mineral layer and cannot lift a bank. */
public final class AlpineHabitat {
    private AlpineHabitat() {}

    static Cover moistureLimit(Cover cover,double moisture,boolean supplied) {
        if (supplied || moisture>=-15 || cover==Cover.NONE || cover==Cover.SKELETAL) return cover;
        return moisture<-40 ? Cover.SKELETAL : Cover.STEPPE;
    }

    static Plant plant(long seed,int x,int z,Cover soil,int depth,double grade,
                       AlpineSlopeTransfers.Cover climate,int snow,boolean disturbed) {
        if (soil==Cover.NONE || snow>0 || grade>0.51 || climate.soilIce()>0.32 || disturbed
                || climate.avalancheMm()>420 || climate.heat()<78) return Plant.NONE;
        double shelter=1-smoothRamp(0.09,0.37,grade)
                -smoothRamp(0.13,0.43,climate.windLossMm()/Math.max(5,climate.snowfallMm()));
        double patch=gradientNoise2D(seed^0x735a31L,x/14.0,z/11.0)
                +0.55*gradientNoise2D(seed^0x735a32L,x/4.5,z/5.5);
        double gap=unitDouble(hashCoords(seed^0xf17eL,x,z))-0.38*patch;
        if (soil==Cover.SKELETAL || soil==Cover.STEPPE)
            return gap<(soil==Cover.STEPPE ? 0.085 : 0.015) && patch>0.06 ? Plant.DRY_GRASS : Plant.NONE;
        if (soil==Cover.SNOWBED || climate.heat()<175)
            return gap<0.16 ? Plant.MOSS : Plant.NONE;
        boolean moist=soil==Cover.WET_SOIL || climate.rainMm()+climate.meltMm()>550;
        if (depth>=2 && shelter>0.48 && climate.heat()>320 && moist
                && climate.persistedMm()<30 && patch>0.14 && gap<0.38) return Plant.SHRUB;
        if (soil==Cover.WET_SOIL && gap<0.32) return climate.heat()>230 ? Plant.FERN : Plant.MOSS;
        if (soil==Cover.TUNDRA && gap<0.15) return Plant.MOSS;
        return gap<(soil==Cover.MEADOW ? 0.38 : 0.18) ? Plant.GRASS : Plant.NONE;
    }

    static int groundIce(AlpineSlopeTransfers.Cover climate,AlpineSurface.Soil soil,
                         ScientificDepositType material,int depth,double grade) {
        if (depth<2 || material==null || material.gravityFalling() || grade>0.33
                || soil.ground()!=AlpineSurface.Ground.LIKELY_PERMAFROST
                || climate.soilIce()<0.17 || !Double.isFinite(soil.thawDepth())) return 0;
        int depthM=Math.max(1,(int)Math.ceil(soil.thawDepth()));
        return depthM<depth ? depthM : 0;
    }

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
