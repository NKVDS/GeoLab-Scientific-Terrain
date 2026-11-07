package com.geolab.worldgen.v5;

import java.util.function.BooleanSupplier;

/** Finite modern runoff incision on inherited high-cold bare rock, not a glacier,
 * cirque, horn or primary-valley origin model. */
public final class S2MaterialAwareRunoffHistory {
    public static final String VERSION="s2-material-aware-headwater-incision-v15";
    private final S2BedrockRunoffHistory history;

    public S2MaterialAwareRunoffHistory(S2TalusRedistribution source,S2InheritedRelief inherited,
                                       S2InheritedRockMass materials) {
        history=new S2BedrockRunoffHistory(source,inherited,materials,true,true,true);
    }

    // Explicit uncalibrated cohesion hypothesis, not lithology. Only detachment
    // capacity receives this dimensionless factor; routing and transport do not.
    static double erodibilityMultiplier(double cohesionPa) {
        if(!Double.isFinite(cohesionPa)||cohesionPa<=0)
            throw new IllegalArgumentException("Invalid cohesion");
        return Math.max(.75,Math.min(1.35,StrictMath.sqrt(10000.0/cohesionPa)));
    }

    public S2RockfallHistory.Column sample(int x,int z) {return history.sample(x,z);}
    public S2RockfallHistory.Column sample(int x,int z,BooleanSupplier cancelled) {
        return history.sample(x,z,cancelled);
    }
    public S2RockfallHistory.Column sampleSupport(int x,int z,BooleanSupplier cancelled) {
        return history.sampleSupport(x,z,cancelled);
    }
}
