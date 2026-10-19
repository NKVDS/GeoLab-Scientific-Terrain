package com.geolab.worldgen.contract;

/** Detection timing is independent of the L7-L1 causal planning layers. */
public enum DetectorPhase {
    D0_BUDGET(0),
    D1_COARSE(1),
    D2_TOPOLOGY(2),
    D3_PHYSICS(3),
    D4_EXACT(4),
    D5_FREEZE(5);

    private final int ordinal;

    DetectorPhase(int ordinal) { this.ordinal = ordinal; }

    public int ordinalValue() { return ordinal; }
}
