package com.geolab.worldgen.v5.dag;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Open physical field channel registry for the V5 Layered Field Evolution DAG.
 *
 * <p>Core alpine channels occupy fixed indices {@code 0..13} for zero-overhead array indexing,
 * while future regional packages (fluvial deltas, phreatic seepage, karst, permafrost) can
 * declare domain-specific keys via {@link #register(String, ConservationGroup, double, boolean)}
 * without modifying existing operators or core data structures.</p>
 */
public final class FieldKey {

    public enum ConservationGroup {
        /** Non-conserved diagnostic, forcing, or geometric reference field. */
        NONE,
        /** Conserved solid mineral volume per unit horizontal area (solid m3 / m2). */
        SOLID_MASS,
        /** Conserved liquid/frozen water equivalent depth (m water equivalent). */
        WATER_EQUIVALENT
    }

    private static final AtomicInteger NEXT_SLOT = new AtomicInteger(0);
    private static final Map<String, FieldKey> BY_ID = new ConcurrentHashMap<>();
    private static final List<FieldKey> ALL_KEYS = new CopyOnWriteArrayList<>();

    // --- Core Wave-1..4 Geological, Geomorphic & Cryospheric Channels ---

    /** Initial un-eroded inherited bedrock elevation z_0 (m). */
    public static final FieldKey Z_INITIAL = register("z_initial", ConservationGroup.NONE, 0.0, false);

    /** Current evolved consolidated bedrock top elevation z_b (m). */
    public static final FieldKey Z_BEDROCK = register("z_bedrock", ConservationGroup.NONE, 0.0, false);

    /** Lower floor of the weathered/weakened detachable rock zone (m). */
    public static final FieldKey Z_ROCK_FLOOR = register("z_rock_floor", ConservationGroup.NONE, 0.0, false);

    /** Effective rock-mass cohesion proxy (Pa). */
    public static final FieldKey COHESION_PA = register("cohesion_pa", ConservationGroup.NONE, 10_000.0, true);

    /** Dimensionless bedrock detachment erodibility multiplier. */
    public static final FieldKey ERODIBILITY = register("erodibility", ConservationGroup.NONE, 1.0, true);

    /** In-situ frost/chemically weathered regolith bulk thickness h_regolith >= 0 (m). */
    public static final FieldKey H_REGOLITH = register("h_regolith", ConservationGroup.SOLID_MASS, 0.0, true);

    /** Foot-slope rockfall/slab angular talus bulk thickness h_talus >= 0 (m). */
    public static final FieldKey H_TALUS = register("h_talus", ConservationGroup.SOLID_MASS, 0.0, true);

    /** Subglacial/moraine cohesive diamicton bulk thickness h_glacial_till >= 0 (m). */
    public static final FieldKey H_GLACIAL_TILL = register("h_glacial_till", ConservationGroup.SOLID_MASS, 0.0, true);
    public static final FieldKey CUT_GLACIAL = register("cut_glacial", ConservationGroup.SOLID_MASS, 0.0, true);

    /** S01 final cirque floor elevation derived from post-occupation bedrock (m). */
    public static final FieldKey CIRQUE_FLOOR_ELEVATION = register(
            "cirque_floor_elevation", ConservationGroup.NONE, 0.0, false);

    /** S01 lowest preserved outlet threshold elevation around an occupied cirque (m). */
    public static final FieldKey CIRQUE_THRESHOLD_ELEVATION = register(
            "cirque_threshold_elevation", ConservationGroup.NONE, 0.0, false);

    /** S01 wall-height asymmetry ratio, derived from directional wall evacuation [0, 1]. */
    public static final FieldKey CIRQUE_WALL_ASYMMETRY = register(
            "cirque_wall_asymmetry", ConservationGroup.NONE, 0.0, true);

    /** S01 outlet opening drop: lowest outlet threshold minus floor elevation (m). */
    public static final FieldKey CIRQUE_OPENING_DROP = register(
            "cirque_opening_drop", ConservationGroup.NONE, 0.0, true);

    /** S01 eccentricity ratio from the vector sum of directional wall retreat [0, 1]. */
    public static final FieldKey CIRQUE_ECCENTRICITY = register(
            "cirque_eccentricity", ConservationGroup.NONE, 0.0, true);

    /** S01 solid material bulk thickness arriving at the generated cirque outlet (m). */
    public static final FieldKey CIRQUE_DEPOSIT_MOUTH = register(
            "cirque_deposit_mouth", ConservationGroup.SOLID_MASS, 0.0, true);

    /** High-energy channel/fan rounded bedload gravel bulk thickness h_alluvial_gravel >= 0 (m). */
    public static final FieldKey H_ALLUVIAL_GRAVEL = register("h_alluvial_gravel", ConservationGroup.SOLID_MASS, 0.0, true);

    /** Low-energy valley-floor/basin suspended-load silt bulk thickness h_alluvial_silt >= 0 (m). */
    public static final FieldKey H_ALLUVIAL_SILT = register("h_alluvial_silt", ConservationGroup.SOLID_MASS, 0.0, true);

    /** Cumulative bedrock lowering by mass-wasting (rockfall + slab failure) >= 0 (m). */
    public static final FieldKey CUT_MASS_WASTING = register("cut_mass_wasting", ConservationGroup.NONE, 0.0, true);

    /** Cumulative bedrock lowering by fluvial/runoff detachment >= 0 (m). */
    public static final FieldKey CUT_FLUVIAL = register("cut_fluvial", ConservationGroup.NONE, 0.0, true);

    /** Local routed annual water discharge Q_w >= 0 (m3 / year). */
    public static final FieldKey Q_DISCHARGE = register("q_discharge", ConservationGroup.NONE, 0.0, true);

    /** Seasonal snowpack water-equivalent depth w_snow >= 0 (m water equivalent). */
    public static final FieldKey W_SNOW = register("w_snow", ConservationGroup.WATER_EQUIVALENT, 0.0, true);

    /** Four-epoch wind-only imports minus exports (m water equivalent), separate from final SWE. */
    public static final FieldKey NET_SNOW_DRIFT = register("net_snow_drift", ConservationGroup.NONE, 0.0, false);

    private final int slot;
    private final String id;
    private final ConservationGroup conservationGroup;
    private final double defaultValue;
    private final boolean nonNegative;

    private FieldKey(int slot, String id, ConservationGroup conservationGroup,
                     double defaultValue, boolean nonNegative) {
        this.slot = slot;
        this.id = id;
        this.conservationGroup = conservationGroup;
        this.defaultValue = defaultValue;
        this.nonNegative = nonNegative;
    }

    public static synchronized FieldKey register(String id, ConservationGroup group,
                                                 double defaultValue, boolean nonNegative) {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(group, "group");
        if (!id.matches("[a-z][a-z0-9_]*"))
            throw new IllegalArgumentException("Invalid FieldKey identifier: " + id);
        if (!Double.isFinite(defaultValue) || (nonNegative && defaultValue < 0.0))
            throw new IllegalArgumentException("Invalid default value for " + id + ": " + defaultValue);
        FieldKey existing = BY_ID.get(id);
        if (existing != null) {
            if (existing.conservationGroup != group
                    || Double.compare(existing.defaultValue, defaultValue) != 0
                    || existing.nonNegative != nonNegative) {
                throw new IllegalStateException("Conflicting FieldKey registration for " + id);
            }
            return existing;
        }
        int slot = NEXT_SLOT.getAndIncrement();
        FieldKey created = new FieldKey(slot, id, group, defaultValue, nonNegative);
        BY_ID.put(id, created);
        ALL_KEYS.add(created);
        return created;
    }

    public static int registeredCount() { return ALL_KEYS.size(); }

    public static List<FieldKey> registeredKeys() { return Collections.unmodifiableList(ALL_KEYS); }

    public int slot() { return slot; }
    public String id() { return id; }
    public ConservationGroup conservationGroup() { return conservationGroup; }
    public double defaultValue() { return defaultValue; }
    public boolean nonNegative() { return nonNegative; }

    @Override public String toString() { return "FieldKey[" + slot + ":" + id + "]"; }
}
