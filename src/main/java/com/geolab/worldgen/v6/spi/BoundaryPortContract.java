package com.geolab.worldgen.v6.spi;

import java.util.Objects;

/**
 * Universal O(1) physical boundary port contract decoupling landform situations and macro modules.
 *
 * <p>Eliminates O(N^2) pairwise adjacency tables: modules never name or import one another.
 * Instead, every upstream boundary emits a {@link PortState} and every downstream receiver
 * declares a {@link PortAcceptanceSpec} in pure physical quantities (potential/grade,
 * hydro-cryo phase, sediment grain & provenance, and base-level regime).</p>
 */
public final class BoundaryPortContract {
    private BoundaryPortContract() {}

    public enum HydroCryoPhase {
        SOLID_ACTIVE_ICE(1),
        ABLATING_ICE_MELTWATER_MIX(1 << 1),
        COLD_CHANNEL_RUNOFF(1 << 2),
        LOWLAND_ALLUVIAL_RIVER(1 << 3),
        DRY_EPHEMERAL(1 << 4),
        STANDING_WATER_BODY(1 << 5);

        private final int bit;
        HydroCryoPhase(int bit) { this.bit = bit; }
        public int bit() { return bit; }
    }

    public enum GrainClass {
        BEDROCK_MONOLITH(1),
        ANGULAR_BOULDER_TALUS(1 << 1),
        DIAMICTON_TILL(1 << 2),
        COARSE_BRAIDED_GRAVEL(1 << 3),
        MEDIUM_ALLUVIAL_SAND(1 << 4),
        FINE_SUSPENDED_SILT_CLAY(1 << 5);

        private final int bit;
        GrainClass(int bit) { this.bit = bit; }
        public int bit() { return bit; }
    }

    public enum BaseLevelRegime {
        OROGENIC_HIGH_RELIEF(1),
        GLACIAL_VALLEY_FLOOR(1 << 1),
        PIEDMONT_TRANSITION_BREAK(1 << 2),
        LOW_GRADIENT_ALLUVIAL_PLAIN(1 << 3),
        MARINE_OR_DELTAIC_BASE_LEVEL(1 << 4);

        private final int bit;
        BaseLevelRegime(int bit) { this.bit = bit; }
        public int bit() { return bit; }
    }

    public record ElevationGradePort(
            double elevationM,
            double longitudinalSlope,
            double crossFloorWidthM
    ) {}

    public record HydroCryoPhasePort(
            int phaseMask,
            double specificDischargeM2S,
            int supplyGrade
    ) {
        public HydroCryoPhasePort(int phaseMask,double specificDischargeM2S) {
            this(phaseMask,specificDischargeM2S,-1);
        }
        /** Graded supply carries no numerical discharge estimate. */
        public static HydroCryoPhasePort graded(int mask,int grade) {
            if (grade<0 || grade>4) throw new IllegalArgumentException("Invalid supply grade");
            return new HydroCryoPhasePort(mask,0,grade);
        }
    }

    public record SedimentCargoPort(
            int grainMask,
            LithologyProvenanceVector provenance
    ) {
        public SedimentCargoPort {
            Objects.requireNonNull(provenance, "provenance");
        }
    }

    public record PortState(
            String emitterId,
            ElevationGradePort grade,
            HydroCryoPhasePort phase,
            SedimentCargoPort cargo,
            BaseLevelRegime baseLevel
    ) {
        public PortState {
            Objects.requireNonNull(emitterId, "emitterId");
            Objects.requireNonNull(grade, "grade");
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(cargo, "cargo");
            Objects.requireNonNull(baseLevel, "baseLevel");
        }
    }

    public record PortAcceptanceSpec(
            String receiverId,
            double minIncomingSlope,
            double maxIncomingSlope,
            double maxAllowedElevationDropM,
            int acceptedPhaseMask,
            int acceptedGrainMask,
            int acceptedUpstreamBaseLevelMask
    ) {
        public PortAcceptanceSpec {
            Objects.requireNonNull(receiverId, "receiverId");
        }
    }

    public record CompatibilityResult(
            boolean compatible,
            String rejectionCode,
            String detail
    ) {
        public static CompatibilityResult ok() {
            return new CompatibilityResult(true, "OK", "");
        }
        public static CompatibilityResult veto(String code, String detail) {
            return new CompatibilityResult(false, code, detail);
        }
    }

    public static int maskOf(HydroCryoPhase... phases) {
        int m = 0;
        for (HydroCryoPhase p : phases) m |= p.bit();
        return m;
    }

    public static int maskOf(GrainClass... grains) {
        int m = 0;
        for (GrainClass g : grains) m |= g.bit();
        return m;
    }

    public static int maskOf(BaseLevelRegime... regimes) {
        int m = 0;
        for (BaseLevelRegime r : regimes) m |= r.bit();
        return m;
    }

    /**
     * Evaluates strictly physical port compatibility between an upstream emitted state and a
     * downstream receiver specification.
     *
     * <p>For example, an active glacial U-trough emitting {@code SOLID_ACTIVE_ICE} / {@code DIAMICTON_TILL}
     * in {@code GLACIAL_VALLEY_FLOOR} regime is automatically vetoed against a river delta or tidal flat
     * receiver requiring {@code LOW_GRADIENT_ALLUVIAL_PLAIN} / {@code MARINE_OR_DELTAIC_BASE_LEVEL},
     * {@code LOWLAND_ALLUVIAL_RIVER}, {@code slope <= 0.005}, and {@code FINE_SUSPENDED_SILT_CLAY}
     * — with zero hardcoded name pairs!</p>
     */
    public static CompatibilityResult verifyTransition(
            PortState upstream,
            PortAcceptanceSpec downstream,
            double downstreamEntryElevationM,
            LithologyProvenanceVector downstreamObservedProvenance
    ) {
        Objects.requireNonNull(upstream, "upstream");
        Objects.requireNonNull(downstream, "downstream");

        double drop = upstream.grade().elevationM() - downstreamEntryElevationM;
        if (drop < -0.75) {
            return CompatibilityResult.veto("MC-01-REVERSE-POTENTIAL",
                    upstream.emitterId() + " -> " + downstream.receiverId()
                            + " reverses gravitational potential (drop=" + String.format("%.2fm", drop) + ")");
        }
        if (drop > downstream.maxAllowedElevationDropM()) {
            return CompatibilityResult.veto("MC-01-UNSUPPORTED-KNICKPOINT",
                    upstream.emitterId() + " -> " + downstream.receiverId()
                            + " exceeds receiver max elevation step (" + String.format("%.1fm > %.1fm",
                            drop, downstream.maxAllowedElevationDropM()) + ")");
        }
        double slope = upstream.grade().longitudinalSlope();
        if (slope < downstream.minIncomingSlope() || slope > downstream.maxIncomingSlope()) {
            return CompatibilityResult.veto("MC-01-GRADE-REGIME-CLASH",
                    upstream.emitterId() + " slope " + String.format("%.4f", slope)
                            + " incompatible with " + downstream.receiverId()
                            + " accepted [" + downstream.minIncomingSlope() + ", " + downstream.maxIncomingSlope() + "]");
        }
        if ((upstream.phase().phaseMask() & downstream.acceptedPhaseMask()) == 0) {
            return CompatibilityResult.veto("MC-01-HYDRO-CRYO-PHASE-CLASH",
                    upstream.emitterId() + " hydro-cryo phase mask " + upstream.phase().phaseMask()
                            + " cannot enter " + downstream.receiverId()
                            + " (accepted=" + downstream.acceptedPhaseMask() + ")");
        }
        if ((upstream.cargo().grainMask() & downstream.acceptedGrainMask()) == 0) {
            return CompatibilityResult.veto("MC-01-SEDIMENT-GRAIN-CLASH",
                    upstream.emitterId() + " sediment cargo mask " + upstream.cargo().grainMask()
                            + " incompatible with " + downstream.receiverId()
                            + " (accepted=" + downstream.acceptedGrainMask() + ")");
        }
        if ((upstream.baseLevel().bit() & downstream.acceptedUpstreamBaseLevelMask()) == 0) {
            return CompatibilityResult.veto("MC-01-BASE-LEVEL-COLLAGE",
                    upstream.emitterId() + " base-level regime " + upstream.baseLevel()
                            + " forbidden upstream of " + downstream.receiverId());
        }
        if (downstreamObservedProvenance != null
                && downstreamObservedProvenance.hasUnexplainedForeignLithology(upstream.cargo().provenance(), 0.03)) {
            return CompatibilityResult.veto("MC-04-FOREIGN-LITHOLOGY-PROVENANCE",
                    downstream.receiverId() + " contains foreign rock species absent from upstream "
                            + upstream.emitterId());
        }
        return CompatibilityResult.ok();
    }
}
