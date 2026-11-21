package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import com.geolab.worldgen.v5.dag.S2BedrockLithologyField;

/** Samples the saved regional host, not a seed-specific test mountain. */
public final class SeededCirqueHistory {
    public record Window(int minNodeX, int minNodeZ, CirqueWallHistory.Input input, CirqueWallHistory.Result result) {}

    /** Necessary ice-supply condition at the spawn meridian's upper regional bound, not a summit search. */
    public static boolean permitsIceAtSpawnHighland(S2WorldNbt.Identity identity) {
        double latitude = PlanetaryCoordinateSystem.effectiveLatitude(0, 0, identity.equatorZ(), identity.planetWaveSeed());
        return coldSupply(identity, latitude, identity.regionalMaxY()) > 0;
    }

    private static double coldSupply(S2WorldNbt.Identity identity, double latitude, double bedY) {
        double t = L7ClimateFields.calculateSeaLevelTemp(latitude, identity.climateThermalCode())
                - L7ClimateFields.LAPSE_RATE*(bedY-L7ClimateFields.SEA_LEVEL_Y);
        double amp = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
        return coldSupply(identity, latitude, t, amp);
    }

    private static double coldSupply(S2WorldNbt.Identity identity, double latitude, double mean, double amplitude) {
        return RetreatGroundOperator.accumulatedIce(mean, amplitude,
                L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass()));
    }

    public static CirqueWallHistory.Input sample(S2InheritedRelief relief, S2WorldNbt.Identity identity,
                                                S2BedrockLithologyField rock, int minNodeX, int minNodeZ,
                                                int side, Runnable checkpoint) {
        if (side < 5 || side > 256) throw new IllegalArgumentException("cirque support size");
        int n = side*side;
        double[] bed = new double[n], floor = new double[n], skin = new double[n],
                supply = new double[n], frost = new double[n];
        for (int z = 0; z < side; z++) {
            checkpoint.run();
            int wz = Math.multiplyExact(minNodeZ+z, CirqueWallHistory.SPACING);
            for (int x = 0; x < side; x++) {
                int i = z*side+x, wx = Math.multiplyExact(minNodeX+x, CirqueWallHistory.SPACING);
                bed[i] = relief.spectralSplitElevation1m(wx, wz);
                var strata = rock.sampleColumn(wx, wz, bed[i]);
                skin[i] = strata.weakZoneThicknessMetres();
                floor[i] = bed[i] - skin[i];
                double latitude = PlanetaryCoordinateSystem.effectiveLatitude(wx, wz, identity.equatorZ(), identity.planetWaveSeed());
                double t = L7ClimateFields.calculateSeaLevelTemp(latitude, identity.climateThermalCode())
                        - L7ClimateFields.LAPSE_RATE*(bed[i]-L7ClimateFields.SEA_LEVEL_Y);
                double amp = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
                supply[i] = coldSupply(identity,latitude,t,amp);
                // Fraction of a sinusoidal cold-stage year in a prescribed frost-cracking
                // window [-8,-3] C. No exact frost susceptibility is claimed for individual lithologies.
                frost[i] = (Math.asin(Math.clamp((-3-(t-6))/amp,-1,1))
                        - Math.asin(Math.clamp((-8-(t-6))/amp,-1,1)))/Math.PI;
            }
        }
        return new CirqueWallHistory.Input(side,bed,floor,skin,supply,frost);
    }

    private SeededCirqueHistory() {}

    public static CirqueWallHistory.Input occupationStock(CirqueWallHistory.Input in, S2WorldNbt.Identity identity) {
        double[] floor = new double[in.floor().length];
        for (int i=0;i<floor.length;i++)
            floor[i] = Math.min(in.bed()[i],identity.regionalMinY());
        return new CirqueWallHistory.Input(in.side(),in.bed(),floor,in.fractureDepth(),in.coldIce(),in.frostActivity());
    }
}
