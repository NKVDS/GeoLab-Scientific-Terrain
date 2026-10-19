package com.geolab.worldgen.contract;

import java.util.Arrays;
import java.util.Comparator;

/** The seven causal planning layers; layer numbers describe responsibilities. */
public enum PlanningLayer {
    L7(7, "world_framework"),
    L6(6, "macro_region"),
    L5(5, "regional_structure"),
    L4(4, "coupled_process"),
    L3(3, "assemblage_network"),
    L2(2, "landform_entity"),
    L1(1, "continuous_field");

    private final int number;
    private final String id;

    PlanningLayer(int number, String id) {
        this.number = number;
        this.id = id;
    }

    public int number() { return number; }
    public String id() { return id; }

    public static PlanningLayer fromNumber(int number) {
        return Arrays.stream(values()).filter(layer -> layer.number == number).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("Unknown planning layer: L" + number));
    }

    public static Comparator<PlanningLayer> ascending() { return Comparator.comparingInt(PlanningLayer::number); }
    public static Comparator<PlanningLayer> descending() { return ascending().reversed(); }
}
