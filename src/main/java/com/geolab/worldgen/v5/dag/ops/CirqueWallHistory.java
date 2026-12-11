package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.S2DrySlabHistory;
import com.geolab.worldgen.v5.dag.S2BedrockLithologyField;
import java.util.Arrays;
import java.util.function.IntFunction;

/**
 * Reduced cold-stage model on equal 24 m columns. An occupied hollow can evacuate
 * debris from exposed neighbouring walls while it discharges ice. A retreating
 * toe can instead retain rockfall on the ground. Hollows share the same rock column.
 * This is not a shallow-ice stress solver or a prescribed cirque outline.
 */
public final class CirqueWallHistory {
    public static final int SPACING = 24;
    public static final int STAGES = 8;
    public static final double SOLID_FRACTION = .65;
    // A stage reads one ring for occupation, one for the outlet, one for wall demand,
    // one for the shared donor limit and one to gather the load at its outlet.
    public static final int HALO = 5 * STAGES + 1;
    private static final int FEEDER_LINKS = 3;
    public static final int CATCHMENT_HALO = (5 + FEEDER_LINKS) * STAGES + 1;
    public static final int SLIDING_HALO = CATCHMENT_HALO + 2 * STAGES;
    // The conservative stage reads at most eleven rings: five for supplied ice,
    // one for outlets, two for shared source limits, one for competing receiver
    // loads, then two to gather admitted cuts. Twelve per stage includes a reserve.
    public static final int CONSERVATIVE_HALO = SLIDING_HALO + 2 * STAGES;
    private static final int DEBRIS_HOPS = 2;
    // Each hop reads the donor gradient, competing deliveries and receiver admission.
    public static final int DEBRIS_TRANSPORT_HALO = CONSERVATIVE_HALO + 3 * DEBRIS_HOPS * STAGES;
    // Each ice substep reads one ring. Twelve rings cover shared rock/receiver
    // admission and six cover the two debris hops, including a conservative reserve.
    public static final int ICE_TRANSPORT_HALO = (CirqueIceTransport.STEPS + 12 + 3 * DEBRIS_HOPS) * STAGES + 1;
    public static final int SNOW_REDISTRIBUTION_HALO = ICE_TRANSPORT_HALO + CirqueSnowRedistribution.HALO * STAGES;
    // Two passes per axis extend the square stencil by two rings per ice step.
    public static final int SPLIT_ICE_HALO = (2 * CirqueIceTransport.STEPS + 12 + 3 * DEBRIS_HOPS
            + CirqueSnowRedistribution.HALO) * STAGES + 1;
    public static final int VECTOR_ICE_HALO = SPLIT_ICE_HALO + CirqueIceTransport.STEPS * STAGES;
    // Start-of-step snowfall travels HOPS=3 rings in parallel with vector flux.
    // Local melt reads at most one ring of that same ice state. Snow routing
    // weights read the fixed stage bed through HALO=4, outside those substeps.
    // Evolving ground adds snow-routing geometry to each substep's causal stencil.
    public static final int DYNAMIC_BED_HALO = (4 * CirqueIceTransport.STEPS + 12 + 3 * DEBRIS_HOPS) * STAGES + 1;
    public static final int MAX_SIDE = 896;
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final double[] DIST = {1, Math.sqrt(2), 1, Math.sqrt(2), 1, Math.sqrt(2), 1, Math.sqrt(2)};
    private static final double MIN_HEADWALL_GRADE = Math.tan(Math.toRadians(31));
    // Scenario bound informed by Sanders et al.'s observation of the 9 m deep bergschrund interior.
    private static final double MARGINAL_GAP_DEPTH_METRES = 9.0;
    // The sustained scenario represents at most four 5 kyr cold periods. Refresh the
    // transport field after a resolved change in the bed, even if the ice is near steady.
    private static final double MAX_COLD_PHASE_YEARS = 5_000;
    private static final double MAX_EQUILIBRIUM_BED_CHANGE = .1 * SPACING;
    private static final double ICE_DENSITY_KG_PER_M3 = 917;
    private static final double GRAVITY_M_PER_S2 = 9.8;
    private static final double ICE_CONDUCTIVITY_W_PER_M_K = 2.1;
    private static final double CLAPEYRON_K_PER_PA = 7.9e-8;
    // Uniform scenario flux, not a measured field for the generated terrain.
    private static final double GEOTHERMAL_FLUX_W_PER_M2 = .065;

    /** Arrays are unmodified inputs; lengths and volumes use metres over one support area. */
    public record Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                        double[] coldIce, double[] frostActivity, double[] meltSeason, double[] coldMeanAtInitialBedC,
                        double[] cohesionPa, double[] initialAlluvialSolid, double[] coldAblation,
                        double[] annualSnowWater, double[] annualSnowMeltWater) {
        public Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                     double[] coldIce, double[] frostActivity, double[] meltSeason, double[] coldMeanAtInitialBedC,
                     double[] cohesionPa, double[] initialAlluvialSolid, double[] coldAblation) {
            this(side, bed, floor, fractureDepth, coldIce, frostActivity, meltSeason, coldMeanAtInitialBedC,
                    cohesionPa, initialAlluvialSolid, coldAblation, null, null);
        }
        public Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                     double[] coldIce, double[] frostActivity, double[] meltSeason, double[] coldMeanAtInitialBedC,
                     double[] cohesionPa, double[] initialAlluvialSolid) {
            this(side, bed, floor, fractureDepth, coldIce, frostActivity, meltSeason, coldMeanAtInitialBedC,
                    cohesionPa, initialAlluvialSolid, null);
        }
        public Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                     double[] coldIce, double[] frostActivity, double[] meltSeason, double[] coldMeanAtInitialBedC,
                     double[] cohesionPa) {
            this(side,bed,floor,fractureDepth,coldIce,frostActivity,meltSeason,coldMeanAtInitialBedC,cohesionPa,null);
        }
        public Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                     double[] coldIce, double[] frostActivity, double[] meltSeason, double[] coldMeanAtInitialBedC) {
            this(side,bed,floor,fractureDepth,coldIce,frostActivity,meltSeason,coldMeanAtInitialBedC,null);
        }
        public Input(int side, double[] bed, double[] floor, double[] fractureDepth,
                     double[] coldIce, double[] frostActivity, double[] meltSeason) {
            this(side, bed, floor, fractureDepth, coldIce, frostActivity, meltSeason, null);
        }
        public Input(int side, double[] bed, double[] floor, double[] fractureDepth, double[] coldIce, double[] frostActivity) {
            this(side, bed, floor, fractureDepth, coldIce, frostActivity, new double[bed.length]);
        }
    }
    public record Result(double[] wallCut, double[] bedCut, double[] depositedSolid,
                         double[] peakIce, double[] transportedIce, double[] retreatX, double[] retreatZ,
                         double[] wallByToeDirection, int[] occupiedStages, int[] temperateStages,
                         double[] maxBasalMarginC, double[] remainingAlluvialSolid, CirqueFlowEvidence flowEvidence,
                         double[] retreatTalusSolid) {
        public Result(double[] wallCut, double[] bedCut, double[] depositedSolid,
                      double[] peakIce, double[] transportedIce, double[] retreatX, double[] retreatZ,
                      double[] wallByToeDirection, int[] occupiedStages, int[] temperateStages,
                      double[] maxBasalMarginC, double[] remainingAlluvialSolid, CirqueFlowEvidence flowEvidence) {
            this(wallCut, bedCut, depositedSolid, peakIce, transportedIce, retreatX, retreatZ, wallByToeDirection,
                    occupiedStages, temperateStages, maxBasalMarginC, remainingAlluvialSolid, flowEvidence, null);
        }
        public Result(double[] wallCut, double[] bedCut, double[] depositedSolid,
                      double[] peakIce, double[] transportedIce, double[] retreatX, double[] retreatZ,
                      double[] wallByToeDirection, int[] occupiedStages, int[] temperateStages,
                      double[] maxBasalMarginC, double[] remainingAlluvialSolid) {
            this(wallCut, bedCut, depositedSolid, peakIce, transportedIce, retreatX, retreatZ,
                    wallByToeDirection, occupiedStages, temperateStages, maxBasalMarginC, remainingAlluvialSolid, null);
        }

        /** For a particular occupied toe, recover the actual cut on each neighbouring rock column. */
        public double wallFromToe(int toe, int dx, int dz) {
            for (int d = 0; d < 8; d++) if (DX[d] == dx && DZ[d] == dz)
                return wallByToeDirection[8*toe+d];
            throw new IllegalArgumentException("wall must neighbour the ice toe");
        }
    }

    private enum History {
        STORED_ICE, CATCHMENT, LONG_OCCUPATION, SLIDING, THERMAL_SLIDING, COUPLED_HEADWALL,
        CONSERVATIVE_HEADWALL, DEBRIS_TRANSPORT, EXPOSED_HEADWALL, THERMAL_BASAL_SEDIMENT, EXPOSED_FACE_RECESSION,
        LOCAL_FACE_EXPOSURE, FINITE_ICE_TRANSPORT, CONTINUOUS_ICE_TRANSPORT, SYNCHRONOUS_ICE_ROCK
    }
    /** Hypothetical integrated occupation, not the age of this seeded landform. */
    public static final int OCCUPATION_YEARS = 20_000;
    static final double STEP_YEARS = (double)OCCUPATION_YEARS/STAGES;

    public static Result evolve(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.STORED_ICE);
    }

    /**
     * Same cold supply, duration, fracture limit and sediment concentration as the
     * stored-ice control. Unstored supply from upslope is delivered along a bounded
     * descending path; it is counted as throughflow only where a hollow is occupied.
     */
    public static Result evolveCatchment(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.CATCHMENT);
    }

    /** Uses an absolute rock floor supplied by the regional host, not a replenished mobile skin. */
    public static Result evolveOccupation(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.LONG_OCCUPATION);
    }

    public static Result evolveSliding(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.SLIDING);
    }

    public static Result evolveThermalSliding(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.THERMAL_SLIDING);
    }

    public static Result evolveCoupledHeadwalls(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.COUPLED_HEADWALL);
    }

    public static Result evolveConservativeHeadwalls(Input in, Runnable checkpoint, double occupationYears) {
        if (!Double.isFinite(occupationYears) || occupationYears <= 0 || occupationYears > 1_000_000)
            throw new IllegalArgumentException("effective occupation years");
        return evolve(in, checkpoint, History.CONSERVATIVE_HEADWALL, occupationYears / STAGES);
    }

    public static Result evolveDebrisTransport(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.DEBRIS_TRANSPORT);
    }

    public static Result evolveExposedHeadwalls(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.EXPOSED_HEADWALL);
    }

    public static Result evolveThermalBasalSediment(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.THERMAL_BASAL_SEDIMENT);
    }

    public static Result evolveExposedFaceRecession(Input in, Runnable checkpoint) {
        return evolve(in, checkpoint, History.EXPOSED_FACE_RECESSION);
    }

    @FunctionalInterface
    interface ExposedRock {
        S2BedrockLithologyField.Sample sample(int x, int z, double elevation);
    }

    static Result evolveStratigraphicHeadwalls(Input in, Runnable checkpoint, ExposedRock exposedRock) {
        return evolve(in, checkpoint, History.EXPOSED_FACE_RECESSION, STEP_YEARS, exposedRock);
    }

    static Result evolveLocalFaceExposure(Input in, Runnable checkpoint, ExposedRock exposedRock) {
        return evolve(in, checkpoint, History.LOCAL_FACE_EXPOSURE, STEP_YEARS, exposedRock);
    }

    static Result evolveIceTransport(Input in, Runnable checkpoint, ExposedRock exposedRock) {
        return evolve(in, checkpoint, History.FINITE_ICE_TRANSPORT, STEP_YEARS, exposedRock);
    }

    static Result evolveContinuousIceTransport(Input in, Runnable checkpoint, ExposedRock exposedRock) {
        return evolve(in, checkpoint, History.CONTINUOUS_ICE_TRANSPORT, STEP_YEARS, exposedRock);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, null, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                false, false, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, heatHistory, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory, boolean iceCargo) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory, boolean iceCargo, boolean strainHeating) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo, strainHeating, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory, boolean iceCargo, boolean strainHeating,
                                          boolean temperatureDependentFlow) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo, strainHeating,
                temperatureDependentFlow, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory, boolean iceCargo, boolean strainHeating,
                                          boolean temperatureDependentFlow, boolean recordFlowEvidence) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo, strainHeating,
                temperatureDependentFlow, recordFlowEvidence, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory, boolean iceCargo, boolean strainHeating,
                                          boolean temperatureDependentFlow, boolean recordFlowEvidence, boolean retreatTalus) {
        return evolveSynchronousIceRock(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate, vectorFlux,
                marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo, strainHeating,
                temperatureDependentFlow, recordFlowEvidence, retreatTalus, false);
    }

    static Result evolveSynchronousIceRock(Input in, Runnable checkpoint, ExposedRock exposedRock,
                                          int minNodeX, int minNodeZ, IntFunction<Input> climate, boolean vectorFlux,
                                          boolean marginalGap, boolean sustainedOccupation, boolean transientMargin,
                                          boolean heatHistory, boolean iceCargo, boolean strainHeating,
                                          boolean temperatureDependentFlow, boolean recordFlowEvidence,
                                          boolean retreatTalus, boolean warmBedWork) {
        return evolveSynchronousIceRockWithClimate(in, checkpoint, exposedRock, minNodeX, minNodeZ,
                climate == null ? null : (epoch, surface, ice) -> climate.apply(epoch), vectorFlux, marginalGap,
                sustainedOccupation, transientMargin, heatHistory, iceCargo, strainHeating, temperatureDependentFlow,
                recordFlowEvidence, retreatTalus, warmBedWork);
    }

    @FunctionalInterface
    interface IcePulseObserver {
        void observe(int pulse, double[] previousIce, CirqueIceTransport.Result result);
        // Borrowed cumulative channels; consume synchronously, never retain or mutate.
        default void afterRock(int pulse, Result history) {}
        default void wallLimits(int pulse,double[] requested,double[] demand,double[] basalLoad,double[] scale) {}
        default void localTalusLimit(int pulse, int toe, int limitingWall, double heightGap,
                                    double requested, double admitted) {}
        default void localTalusLayers(int pulse, int toe, double[] requests, double[] rooms, double[] accepted) {}
    }

    @FunctionalInterface
    interface WallVisibility {
        double maxExposedHeight(int toe, int wall, int direction, double[] rock, double toeGround);
    }

    interface StageClimate {
        default boolean layersLocalTalus() { return false; }
        default WallVisibility wallVisibility() { return null; }
        default boolean sharesExposureByDepth() { return false; }
        default boolean routesSnowOnIceSurface() { return false; }
        default IcePulseObserver pulseObserver() { return null; }
        default int precedingColdStages() { return 0; }
        default double iceStepYears() { return CirqueIceTransport.STEP_YEARS; }
        Input at(int epoch, double[] groundSurface, double[] inheritedIce);
        default Input beginStage(int epoch, double[] rockSurface, double[] groundSurface, double[] inheritedIce) {
            return at(epoch, groundSurface, inheritedIce);
        }
        default boolean updatesEachIceStep() { return false; }
        default boolean updatesBedEachIceStep() { return false; }
        default boolean limitsWallLossToCurrentExposure() { return false; }
        default Input beginIceStep(int epoch, double[] rockSurface, double[] groundSurface, double[] inheritedIce) {
            return at(epoch, groundSurface, inheritedIce);
        }
        default boolean sustainedColdStage(int epoch) { return false; }
        default boolean usesElapsedRockTime() { return false; }
    }

    static Result evolveSynchronousIceRockWithClimate(Input in, Runnable checkpoint, ExposedRock exposedRock,
            int minNodeX, int minNodeZ, StageClimate climate, boolean vectorFlux, boolean marginalGap,
            boolean sustainedOccupation, boolean transientMargin, boolean heatHistory, boolean iceCargo,
            boolean strainHeating, boolean temperatureDependentFlow, boolean recordFlowEvidence,
            boolean retreatTalus, boolean warmBedWork) {
        return evolveSynchronousIceRockWithClimate(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate,
                vectorFlux, marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo,
                strainHeating, temperatureDependentFlow, recordFlowEvidence, retreatTalus, warmBedWork, false);
    }

    static Result evolveSynchronousIceRockWithClimate(Input in, Runnable checkpoint, ExposedRock exposedRock,
            int minNodeX, int minNodeZ, StageClimate climate, boolean vectorFlux, boolean marginalGap,
            boolean sustainedOccupation, boolean transientMargin, boolean heatHistory, boolean iceCargo,
            boolean strainHeating, boolean temperatureDependentFlow, boolean recordFlowEvidence,
            boolean retreatTalus, boolean warmBedWork, boolean totalDischarge) {
        return evolveSynchronousIceRockWithClimate(in, checkpoint, exposedRock, minNodeX, minNodeZ, climate,
                vectorFlux, marginalGap, sustainedOccupation, transientMargin, heatHistory, iceCargo,
                strainHeating, temperatureDependentFlow, recordFlowEvidence, retreatTalus, warmBedWork,
                totalDischarge, false);
    }

    static Result evolveSynchronousIceRockWithClimate(Input in, Runnable checkpoint, ExposedRock exposedRock,
            int minNodeX, int minNodeZ, StageClimate climate, boolean vectorFlux, boolean marginalGap,
            boolean sustainedOccupation, boolean transientMargin, boolean heatHistory, boolean iceCargo,
            boolean strainHeating, boolean temperatureDependentFlow, boolean recordFlowEvidence,
            boolean retreatTalus, boolean warmBedWork, boolean totalDischarge, boolean causalBasalWork) {
        return evolve(in, checkpoint, History.SYNCHRONOUS_ICE_ROCK,
                RetreatGroundOperator.COLD_PULSE_YEARS, exposedRock, minNodeX, minNodeZ, climate, vectorFlux, marginalGap,
                sustainedOccupation, transientMargin, heatHistory, iceCargo, strainHeating, temperatureDependentFlow,
                recordFlowEvidence, retreatTalus, warmBedWork, totalDischarge, causalBasalWork);
    }

    static Result evolveThermalBasalSediment(Input in, Runnable checkpoint, double occupationYears) {
        if (!Double.isFinite(occupationYears) || occupationYears <= 0 || occupationYears > 1_000_000)
            throw new IllegalArgumentException("effective occupation years");
        return evolve(in, checkpoint, History.THERMAL_BASAL_SEDIMENT, occupationYears / STAGES);
    }

    /** Sensitivity experiment with unchanged ice, rock and transport laws. */
    public static Result evolveThermalSliding(Input in, Runnable checkpoint, double occupationYears) {
        if (!Double.isFinite(occupationYears) || occupationYears <= 0 || occupationYears > 1_000_000)
            throw new IllegalArgumentException("effective occupation years");
        return evolve(in, checkpoint, History.THERMAL_SLIDING, occupationYears / STAGES);
    }

    static double basalMarginC(double coldMeanAtInitialBedC, double surfaceRiseMetres, double iceThicknessMetres) {
        // Steady one-dimensional conduction: omit advection, strain heat and subglacial hydrology.
        // https://www.pism.io/doxygen/energy_2utilities_8cc_source.html
        double iceSurfaceC = Math.min(0, coldMeanAtInitialBedC - L7ClimateFields.LAPSE_RATE * surfaceRiseMetres);
        double unconstrainedBaseC = iceSurfaceC + GEOTHERMAL_FLUX_W_PER_M2 * iceThicknessMetres / ICE_CONDUCTIVITY_W_PER_M_K;
        double pressureMeltingC = -CLAPEYRON_K_PER_PA * ICE_DENSITY_KG_PER_M3 * GRAVITY_M_PER_S2 * iceThicknessMetres;
        return unconstrainedBaseC - pressureMeltingC;
    }

    static double normalRecessionColumnLoss(double normalDistance, double slope) {
        return normalDistance * Math.hypot(1, slope);
    }

    private static Result evolve(Input in, Runnable checkpoint, History history) {
        return evolve(in, checkpoint, history, STEP_YEARS);
    }

    private static Result evolve(Input in, Runnable checkpoint, History history, double stepYears) {
        return evolve(in, checkpoint, history, stepYears, null);
    }

    private static Result evolve(Input in, Runnable checkpoint, History history, double stepYears, ExposedRock exposedRock) {
        return evolve(in, checkpoint, history, stepYears, exposedRock, 0, 0, null,
                false, false, false, false, false, false, false, false, false, false, false, false, false);
    }

    private static Result evolve(Input in, Runnable checkpoint, History history, double stepYears,
                                  ExposedRock exposedRock, int minNodeX, int minNodeZ, StageClimate climate,
                                  boolean vectorFlux, boolean marginalGap, boolean sustainedOccupation,
                                  boolean transientMargin, boolean heatHistory, boolean iceCargo, boolean strainHeating,
                                  boolean temperatureDependentFlow, boolean recordFlowEvidence, boolean retreatTalus,
                                  boolean warmBedWork, boolean totalDischarge, boolean causalBasalWork) {
        boolean synchronous = history == History.SYNCHRONOUS_ICE_ROCK;
        boolean dynamicBed = climate != null && climate.updatesBedEachIceStep();
        boolean currentWallStock = climate != null && climate.limitsWallLossToCurrentExposure();
        if (currentWallStock && !dynamicBed)
            throw new IllegalArgumentException("current wall stock requires dynamic bed geometry");
        if (dynamicBed && !(causalBasalWork && climate.updatesEachIceStep()))
            throw new IllegalArgumentException("dynamic bed requires causal basal work and substep climate");
        if (causalBasalWork && !(synchronous && heatHistory && iceCargo && warmBedWork && sustainedOccupation))
            throw new IllegalArgumentException("causal basal work requires synchronous warm-bed heat and cargo history");
        boolean continuousIce = history == History.CONTINUOUS_ICE_TRANSPORT || synchronous;
        boolean finiteIceTransport = history == History.FINITE_ICE_TRANSPORT || continuousIce;
        boolean localFaceExposure = history == History.LOCAL_FACE_EXPOSURE || finiteIceTransport;
        boolean exposedFaceRecession = history == History.EXPOSED_FACE_RECESSION || localFaceExposure;
        boolean thermalBasalSediment = history == History.THERMAL_BASAL_SEDIMENT || exposedFaceRecession;
        boolean exposedHeadwalls = history == History.EXPOSED_HEADWALL || thermalBasalSediment;
        boolean routesDebris = history == History.DEBRIS_TRANSPORT || exposedHeadwalls;
        boolean conservative = history == History.CONSERVATIVE_HEADWALL || routesDebris;
        boolean groundAdmission = conservative && !iceCargo;
        boolean layeredTalus = climate != null && climate.layersLocalTalus();
        if (layeredTalus && (!dynamicBed || !retreatTalus))
            throw new IllegalArgumentException("Layered talus requires updated basal geometry and ice cargo");
        double[] talusRequests = layeredTalus ? new double[8] : null;
        double[] talusRooms = layeredTalus ? new double[8] : null;
        double[] talusAccepted = layeredTalus ? new double[8] : null;
        boolean groundHops = routesDebris && !iceCargo;
        boolean coupled = history == History.COUPLED_HEADWALL || conservative;
        boolean thermal = history == History.THERMAL_SLIDING || coupled;
        boolean sliding = history == History.SLIDING || thermal;
        boolean catchment = history != History.STORED_ICE, prolonged = history == History.LONG_OCCUPATION || sliding;
        int s = in.side, n = Math.multiplyExact(s, s);
        if (s < 5 || s > MAX_SIDE) throw new IllegalArgumentException("cirque support size");
        for (var a : new double[][] {in.bed, in.floor, in.fractureDepth, in.coldIce, in.frostActivity, in.meltSeason})
            if (a.length != n) throw new IllegalArgumentException("cirque support extent");
        if (thermal && (in.coldMeanAtInitialBedC == null || in.coldMeanAtInitialBedC.length != n))
            throw new IllegalArgumentException("basal thermal forcing extent");
        if (coupled && (in.cohesionPa == null || in.cohesionPa.length != n))
            throw new IllegalArgumentException("headwall rock strength extent");
        if (in.initialAlluvialSolid != null && in.initialAlluvialSolid.length != n)
            throw new IllegalArgumentException("initial alluvial extent");
        if (in.coldAblation != null && (!sliding || in.coldAblation.length != n))
            throw new IllegalArgumentException("cirque ablation forcing extent or history");
        boolean redistributedSnow = in.annualSnowWater != null;
        if ((in.annualSnowWater == null) != (in.annualSnowMeltWater == null)
                || (redistributedSnow && (!finiteIceTransport || in.annualSnowWater.length != n
                        || in.annualSnowMeltWater.length != n)))
            throw new IllegalArgumentException("cirque gross snow forcing extent or history");
        boolean anyIce = false;
        for (int i = 0; i < n; i++) {
            if (!Double.isFinite(in.bed[i]) || !Double.isFinite(in.floor[i]) || in.floor[i] > in.bed[i]
                    || !Double.isFinite(in.fractureDepth[i]) || in.fractureDepth[i] < 0
                    || !Double.isFinite(in.coldIce[i]) || in.coldIce[i] < 0
                    || (in.coldAblation != null && (!Double.isFinite(in.coldAblation[i]) || in.coldAblation[i] < 0
                            || (in.coldIce[i] > 0 && in.coldAblation[i] > 0)))
                    || (redistributedSnow && (!Double.isFinite(in.annualSnowWater[i]) || in.annualSnowWater[i] < 0
                            || !Double.isFinite(in.annualSnowMeltWater[i]) || in.annualSnowMeltWater[i] < 0))
                    || !(in.frostActivity[i] >= 0 && in.frostActivity[i] <= 1)
                    || !(in.meltSeason[i] >= 0 && in.meltSeason[i] <= 1)
                    || (thermal && !Double.isFinite(in.coldMeanAtInitialBedC[i]))
                    || (coupled && (!Double.isFinite(in.cohesionPa[i]) || in.cohesionPa[i]<0)))
                throw new IllegalArgumentException("invalid cirque forcing at " + i);
            anyIce |= redistributedSnow ? in.annualSnowWater[i] > 0 : in.coldIce[i] > 0;
        }
        double[] wall = new double[n], basal = new double[n], deposit = new double[n], peak = new double[n],
                throughput = new double[n], retreatX = new double[n], retreatZ = new double[n],
                wallByToeDirection = new double[8*n];
        double[] alluvial = in.initialAlluvialSolid == null ? new double[n] : in.initialAlluvialSolid.clone();
        for (double solid : alluvial) if (!Double.isFinite(solid) || solid < 0)
            throw new IllegalArgumentException("initial alluvial solid");
        int[] occupiedStages = new int[n], temperateStages = new int[n];
        double[] maxBasalMarginC = new double[n];
        Arrays.fill(maxBasalMarginC, Double.NaN);
        var flowEvidence = recordFlowEvidence ? new CirqueFlowEvidence(n) : null;
        // Untransported talus is a subset of total ground deposit, never an extra solid source.
        double[] talus = retreatTalus ? new double[n] : null;
        var result = new Result(wall, basal, deposit, peak, throughput, retreatX, retreatZ, wallByToeDirection,
                occupiedStages, temperateStages, maxBasalMarginC, alluvial, flowEvidence, talus);
        if (!anyIce) return result;
        var heat = heatHistory ? new CirqueIceHeat(n, strainHeating, temperatureDependentFlow) : null;
        var debris = iceCargo ? new CirqueIceDebris(n) : null;
        var basalWork = causalBasalWork ? new CirqueBasalWork(s, in.floor, alluvial, deposit, talus,
                basal, MAX_EQUILIBRIUM_BED_CHANGE) : null;
        double[] bed = in.bed.clone(), surface = new double[n], ice = new double[n], flux = new double[n],
                demand = new double[n], scale = new double[n], edges = new double[n*8], load = new double[n];
        int[] outlet = new int[n], offset = new int[8], slopeOutlet = new int[n];
        double[] feeder = new double[n], nextFeed = new double[n], delivered = new double[n];
        double[] remobilized = sliding ? new double[n] : null;
        boolean[] temperateBed = thermal ? new boolean[n] : null;
        double[] incoming = groundAdmission ? new double[n] : null;
        double[] receiverCeiling = groundAdmission ? new double[n] : null;
        double[] admission = groundAdmission ? new double[n] : null;
        double[] mobileDebris = groundHops ? new double[n] : null;
        double[] spareCapacity = groundHops ? new double[n] : null;
        double[] wallDemand = exposedFaceRecession ? new double[n] : null;
        double[] wallExposureFloor = exposedFaceRecession ? new double[n] : null;
        boolean endOfStageGap = marginalGap && !transientMargin;
        double[] effectiveExposure = endOfStageGap || currentWallStock ? new double[8 * n] : null;
        double[] fractureDepth = exposedRock == null ? in.fractureDepth : in.fractureDepth.clone();
        double[] cohesionPa = exposedRock == null ? in.cohesionPa : in.cohesionPa.clone();
        for (int d = 0; d < 8; d++) offset[d] = DZ[d]*s + DX[d];
        int preceding = climate == null ? 0 : climate.precedingColdStages();
        if (preceding < 0 || preceding > 256 || preceding > 0 && (!synchronous || recordFlowEvidence || !climate.usesElapsedRockTime()))
            throw new IllegalArgumentException("Extended history requires elapsed time and no packed phase receipts");
        for (int pulse = 0; pulse < preceding + STAGES; pulse++) {
            int epoch = Math.max(0, pulse - preceding);
            checkpoint.run();
            if (basalWork != null) basalWork.beginStage();
            Arrays.fill(demand, 0); Arrays.fill(load, 0); Arrays.fill(edges, 0);
            if (sliding) Arrays.fill(remobilized, 0);
            if (groundHops) {
                Arrays.fill(mobileDebris, 0);
                Arrays.fill(spareCapacity, 0);
            }
            if (exposedFaceRecession) {
                Arrays.fill(wallDemand, 0);
                Arrays.fill(wallExposureFloor, Double.NEGATIVE_INFINITY);
            }
            for (int i = 0; i < n; i++) surface[i] = bed[i] + (deposit[i]+alluvial[i])/SOLID_FRACTION;
            Input stage = climate == null ? in : climate.beginStage(epoch, bed, surface, ice);
            boolean substepClimate = climate != null && climate.updatesEachIceStep();
            // Archived histories used input identity as their cold-phase marker.
            boolean sustainedCold = substepClimate ? climate.sustainedColdStage(epoch) : stage == in;
            CirqueIceTransport.Result transported = null;
            double[] previousIce = ice;
            if (finiteIceTransport) {
                if (heat != null) heat.beginPhase();
                // The continuous history preserves the surviving ice inventory as
                // the substrate changes. Ice advances 40 years per rock stage.
                // Archived versions retain their 62.5x morphological acceleration.
                transported = synchronous
                        ? CirqueIceTransport.evolveSplitMobility(stage, surface, ice,
                                climate == null ? CirqueIceTransport.STEP_YEARS : climate.iceStepYears(),
                                minNodeX, minNodeZ, bed, vectorFlux, transientMargin, heat, debris,
                                substepClimate ? climate : null, epoch, basalWork, checkpoint)
                        : continuousIce
                        ? CirqueIceTransport.evolve(in, surface, ice, CirqueIceTransport.STEP_YEARS, checkpoint)
                        : CirqueIceTransport.evolve(in, surface, checkpoint);
                ice = transported.ice();
                if (climate != null && climate.pulseObserver() != null)
                    climate.pulseObserver().observe(pulse, previousIce, transported);
                if (dynamicBed) {
                    double[] changedRock = transported.rockSurface();
                    if (exposedRock != null) for (int i = 0; i < n; i++) {
                        if (changedRock[i] >= bed[i]) continue;
                        var layer = exposedRock.sample(i % s, i / s, changedRock[i]);
                        fractureDepth[i] = layer.weakZoneThicknessMetres();
                        cohesionPa[i] = layer.cohesionPa();
                    }
                    bed = changedRock;
                    surface = transported.groundSurface();
                }
                if (flowEvidence != null) flowEvidence.recordIce(s, epoch, transported);
                if (debris != null) debris.settle(deposit, false);
                for (int i = 0; i < n; i++) peak[i] = Math.max(peak[i], transported.peakIce()[i]);
            } else {
                // Snow retained between opposing higher flanks. Convex divides and
                // planar faces are not cirque accumulation sites, even in cold climates.
                if (catchment) Arrays.fill(delivered, 0);
                for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                    int i = z*s+x;
                    double shelter = 0;
                    for (int d = 0; d < 4; d++)
                        shelter = Math.max(shelter, Math.min(surface[i+offset[d]], surface[i-offset[d]]) - surface[i]);
                    ice[i] = Math.min(in.coldIce[i], Math.max(0, shelter));
                    if (!thermal) peak[i] = Math.max(peak[i], ice[i]);
                    if (catchment) {
                        // Keep the hollow stock and the supply that passes through it
                        // separate. Snow stranded on planar divides has no inward path.
                        feeder[i] = Math.max(0, in.coldIce[i] - ice[i]);
                        slopeOutlet[i] = i;
                        double downhill = 0;
                        for (int d = 0; d < 8; d++) {
                            double gradient = (surface[i]-surface[i+offset[d]])/(SPACING*DIST[d]);
                            if (gradient > downhill) { downhill = gradient; slopeOutlet[i] = i+offset[d]; }
                        }
                    }
                }
                if (catchment) {
                    for (int link = 0; link <= FEEDER_LINKS; link++) {
                        Arrays.fill(nextFeed,0);
                        for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                            int i = z*s+x;
                            if (ice[i] > 0) delivered[i] += feeder[i];
                            else if (slopeOutlet[i] != i) nextFeed[slopeOutlet[i]] += feeder[i];
                        }
                        double[] tmp = feeder; feeder = nextFeed; nextFeed = tmp;
                    }
                }
                if (sliding) {
                    for (int i=0; i<n; i++) ice[i] += delivered[i];
                    distributeIcePulse(s, surface, ice, nextFeed, offset);
                    // Use the same finite pulse for supply and melt. Ice that melts cannot drive erosion.
                    if (in.coldAblation != null)
                        for (int i = 0; i < n; i++) ice[i] -= Math.min(ice[i], in.coldAblation[i]);
                    for (int i=0; i<n; i++) peak[i] = Math.max(peak[i], ice[i]);
                }
            }
            if (thermal) {
                Arrays.fill(temperateBed, false);
                for (int i = 0; i < n; i++) {
                    double margin = finiteIceTransport ? transported.maxBasalMarginC()[i]
                            : ice[i] > 0 ? basalMarginC(in.coldMeanAtInitialBedC[i], surface[i] + ice[i] - in.bed[i], ice[i])
                            : Double.NaN;
                    if (Double.isNaN(margin)) continue;
                    maxBasalMarginC[i] = occupiedStages[i]++ == 0 ? margin : Math.max(maxBasalMarginC[i], margin);
                    if (margin >= 0) {
                        temperateBed[i] = true;
                        temperateStages[i]++;
                    }
                }
            }
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x, dest = i;
                double steepest = 0, discharge = 0;
                for (int d = 0; d < 8; d++) {
                    if (finiteIceTransport && d % 2 != 0) continue;
                    int j = i+offset[d];
                    double grad = (surface[i] + ice[i] - surface[j] - ice[j]) / (SPACING*DIST[d]);
                    double moved = finiteIceTransport ? transported.outgoing()[4*i+d/2] : 0;
                    if (finiteIceTransport ? (transientMargin || grad > 0) && moved > discharge : grad > steepest) {
                        steepest = grad; dest = j; discharge = moved;
                    }
                }
                outlet[i] = dest;
                // This is a finite displacement of part of the stage's ice stock,
                // not a velocity law extrapolated to an exposed rock cliff.
                flux[i] = finiteIceTransport ? discharge
                        : (ice[i] + (catchment && !sliding ? delivered[i] : 0)) * Math.min(.75, steepest);
                // Sediment capacity follows accepted outflow over every face, not
                // the one dominant edge retained for wall orientation diagnostics.
                if (totalDischarge) flux[i] = sumFaceDischarge(transported.outgoing(), 4 * i);
                throughput[i] += flux[i];
            }
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x;
                if (flux[i] <= 0) continue;
                boolean iceStable = phaseIceStable(previousIce[i], ice[i])
                        && phaseIceStable(previousIce[outlet[i]], ice[outlet[i]]);
                boolean heatStable = heat == null || heat.stable(i) && heat.stable(outlet[i]);
                // Short-term stability does not establish millennial occupation.
                // https://esurf.copernicus.org/articles/8/753/2020/
                boolean sustained = sustainedOccupation && sustainedCold && iceStable && heatStable
                        && (climate == null || !climate.usesElapsedRockTime());
                if (flowEvidence != null)
                    flowEvidence.recordOccupation(i, epoch, sustainedCold, iceStable, heatStable, sustained);
                double rockYears = sustained ? MAX_COLD_PHASE_YEARS : stepYears;
                double phaseMultiplier = rockYears / stepYears;
                double sum = 0;
                for (int d = 0; d < 8; d++) {
                    int j = i+offset[d];
                    if (j == outlet[i] || (exposedHeadwalls && !localFaceExposure && ice[j] >= 1.0)) continue;
                    // Upwind finite difference of wall elevation: a horizontal
                    // recession distance maps to vertical rock loss by the face slope.
                    // In the column model, crest ice lies above bed[j]; toe ice can bury the face below it.
                    double exposedHeight = synchronous
                            ? transported.exposedFaceMetreYears()[8*i+d] / stepYears
                            : bed[j] - surface[i] - ice[i];
                    if (endOfStageGap) {
                        int downX = outlet[i] % s - x, downZ = outlet[i] / s - z;
                        boolean pullsAway = DX[d] * downX + DZ[d] * downZ < 0;
                        exposedHeight = effectiveExposure[8*i+d] = marginalFaceHeight(exposedHeight,
                                bed[j] - surface[i], ice[i], ice[j], SPACING * DIST[d], pullsAway);
                    }
                    // Substep exposure can outlive a face buried by later meltout.
                    // Only the rock still above the current toe can fail or recede.
                    if (dynamicBed) exposedHeight = Math.min(exposedHeight, Math.max(0, bed[j] - surface[i]));
                    if (currentWallStock) effectiveExposure[8*i+d] = Math.max(0, exposedHeight);
                    double exposedSlope = exposedHeight / (SPACING*DIST[d]);
                    // A scenario rate of one metre per thousand effective exposure years.
                    // Thermal histories can detach successive blocks during one stage.
                    // The shared rock floor and finite ice load bound cumulative loss.
                    double horizontal = prolonged ? Math.min(fractureDepth[j],.001*stepYears)
                            : fractureDepth[j];
                    if (thermal) horizontal = fractureDepth[j] > 0 ? .001*rockYears : 0;
                    if (!dynamicBed)
                        horizontal *= prolonged ? Math.min(1, stage.frostActivity[j]*4) : stage.frostActivity[j];
                    double exposedFraction = Math.exp(-(deposit[j]+alluvial[j])/SOLID_FRACTION);
                    horizontal *= exposedFraction;
                    double frostSlope = dynamicBed
                            ? transported.frostWeightedFaceMetreYears()[8*i+d] / (stepYears * SPACING * DIST[d])
                            : exposedSlope;
                    double loss = Math.max(0, frostSlope) * horizontal;
                    if (exposedFaceRecession) {
                        loss = recedingWallLoss(loss, exposedHeight, bed[j] - surface[i], SPACING * DIST[d],
                                fractureDepth[j], bed[j] - in.floor[j], cohesionPa[j], exposedFraction, currentWallStock);
                    } else if (coupled && exposedSlope > 0) {
                        // Convert prescribed face-normal recession to a vertical column loss.
                        // Structural slab failure also acts when seasonal frost cracking is absent.
                        loss = normalRecessionColumnLoss(horizontal,exposedSlope);
                        double release = Math.min(in.fractureDepth[j],Math.max(0,bed[j]-in.floor[j]));
                        if (release>0 && S2DrySlabHistory.factorOfSafety(exposedSlope,release,in.cohesionPa[j])<1)
                            loss = Math.max(loss,exposedHeadwalls ? release*exposedFraction : release);
                        loss = Math.min(loss,bed[j]-surface[i]-ice[i]);
                    }
                    edges[i*8+d] = loss;
                    sum += edges[i*8+d];
                }
                // Teaching scenario: at most 5% solid/ice by transport volume.
                // Basal abrasion and wall evacuation draw on one finite load.
                // Supply is a 40-year balance; storage/ice-surface geometry is
                // instantaneous. Integrated export counts repeated replacements,
                // never puts millennia of ice thickness on the bed simultaneously.
                double capacity = CirqueIceDebris.SOLID_LOAD_FRACTION * flux[i]
                        * (prolonged ? stepYears/RetreatGroundOperator.COLD_PULSE_YEARS : 1);
                capacity *= phaseMultiplier;
                if (debris != null) capacity = Math.min(capacity, debris.freeCapacity(i, ice[i]));
                if (groundHops) spareCapacity[i] = capacity;
                double basalDemand = causalBasalWork ? 0 : prolonged ? Math.min(.1*capacity, .00025*stepYears) : .1*capacity;
                if (sliding && !causalBasalWork) {
                    int j = outlet[i];
                    double distance = SPACING * Math.hypot(j%s-x, j/s-z);
                    double gradient = (surface[i]+ice[i]-surface[j]-ice[j])/distance;
                    if (transientMargin) gradient = Math.max(0, gradient);
                    double stressPa = ICE_DENSITY_KG_PER_M3 * GRAVITY_M_PER_S2 * ice[i] * gradient/Math.hypot(1,gradient);
                    double slidingFraction = thermal ? (temperateBed[i] ? 1 : 0) : in.meltSeason[i];
                    double slipMetresPerYear = heat == null ? Math.pow(stressPa/1500, 2.0/3) * slidingFraction : 0;
                    double slipDistance = 0;
                    double basalCapacity = capacity;
                    if (warmBedWork) {
                        int edge = 4 * i;
                        double warmFlux = totalDischarge ? sumFaceDischarge(transported.temperateOutgoing(), edge)
                                : orthogonalWork(transported.temperateOutgoing(), edge);
                        basalCapacity = Math.min(capacity, CirqueIceDebris.SOLID_LOAD_FRACTION * warmFlux);
                        slipDistance = orthogonalWork(transported.warmSlideMetres(), edge);
                    } else if (finiteIceTransport) {
                        int direction = j == i+1 ? 0 : j == i+s ? 1 : j == i-1 ? 2 : 3;
                        // v50 credits only sliding resolved during the ice pulse.
                        double basalYears = heat == null ? rockYears : stepYears;
                        basalCapacity = Math.min(capacity, .05 * transported.temperateOutgoing()[4*i+direction]
                                * basalYears / RetreatGroundOperator.COLD_PULSE_YEARS);
                        if (heat != null) slipDistance = transported.warmSlideMetres()[4*i+direction];
                    }
                    // Only modeled basal sliding can pick up settled sediment.
                    // Fresh wall debris can still move with flowing cold ice.
                    if (warmBedWork ? slipDistance > 0 : !thermalBasalSediment || slidingFraction > 0)
                        remobilized[i] = Math.min(deposit[i]+alluvial[i], basalCapacity);
                    capacity -= remobilized[i];
                    basalDemand = Math.min(basalCapacity-remobilized[i], heat == null
                            ? 1e-4 * rockYears * slipMetresPerYear
                            : 1e-4 * slipDistance);
                }
                double cover = deposit[i] + alluvial[i];
                double bedExposure = warmBedWork ? meanExposedBed(cover, remobilized[i])
                        : Math.exp(-cover / SOLID_FRACTION);
                load[i] = Math.min(basalDemand, Math.max(0, bed[i]-in.floor[i])) * bedExposure;
                demand[i] += load[i];
                // A deglaciated toe can retain rockfall without an ice load. This
                // does not grant additional basal work or retroactive ice transport.
                double share = locallySettledTalus(retreatTalus, transported, i, flux[i]) ? 1
                        : sum > 0 ? Math.min(1, (capacity-load[i])/sum) : 0;
                for (int d = 0; d < 8; d++) {
                    edges[i*8+d] *= share;
                    int donor = i+offset[d];
                    double loss = edges[i*8+d];
                    demand[donor] += loss;
                    if (exposedFaceRecession && loss > 0) {
                        wallDemand[donor] += loss;
                        double exposureFloor = synchronous ? bed[donor]
                                - (effectiveExposure != null ? effectiveExposure[8*i+d]
                                        : transported.exposedFaceMetreYears()[8*i+d] / stepYears)
                                : surface[i]+ice[i];
                        wallExposureFloor[donor] = Math.max(wallExposureFloor[donor], exposureFloor);
                    }
                }
            }
            if (climate != null && climate.sharesExposureByDepth()) {
                limitByFaceDepth(effectiveExposure, wallDemand, demand, load, edges, offset);
            } else if (exposedFaceRecession) {
                limitSharedWallStock(bed, wallExposureFloor, wallDemand, demand, load, edges,
                        offset, basalWork, dynamicBed);
            }
            for (int i = 0; i < n; i++) {
                double stock = Math.max(0, bed[i] - in.floor[i]);
                if (dynamicBed) stock = Math.min(stock, Math.max(0, MAX_EQUILIBRIUM_BED_CHANGE - basalWork.cut(i)));
                else {
                    if (sustainedOccupation) stock = Math.min(stock, MAX_EQUILIBRIUM_BED_CHANGE);
                    if (basalWork != null) stock = Math.max(0, stock - basalWork.cut(i));
                }
                scale[i] = demand[i] > 0 ? Math.min(1, stock / demand[i]) : 0;
            }
            if(climate!=null && climate.sharesExposureByDepth() && climate.pulseObserver()!=null)
                climate.pulseObserver().wallLimits(pulse,wallDemand,demand,load,scale);
            if (groundAdmission) {
                // Reserve half of each source/receiver height gap for source loss.
                // All outlets drawing on one source share that allowance.
                Arrays.fill(receiverCeiling, Double.NEGATIVE_INFINITY);
                for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                    int i = z*s+x;
                    if (flux[i] <= 0) continue;
                    double target = surface[outlet[i]];
                    if (load[i]*scale[i]+remobilized[i] > 0)
                        receiverCeiling[i] = Math.max(receiverCeiling[i], target);
                    for (int d = 0; d < 8; d++) {
                        int j = i+offset[d];
                        if (edges[i*8+d]*scale[j] > 0)
                            receiverCeiling[j] = Math.max(receiverCeiling[j], target);
                    }
                }
                for (int i = 0; i < n; i++) {
                    double loss = demand[i]*scale[i]+remobilized[i]/SOLID_FRACTION;
                    if (loss <= 0) continue;
                    double room = Math.max(0, surface[i]-receiverCeiling[i])*.5;
                    double fraction = Math.min(1, room/loss);
                    scale[i] *= fraction;
                    remobilized[i] *= fraction;
                }
                Arrays.fill(incoming, 0);
                Arrays.fill(receiverCeiling, Double.POSITIVE_INFINITY);
                for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                    int i = z*s+x;
                    if (flux[i] <= 0) continue;
                    double cargo = load[i]*scale[i] + remobilized[i];
                    double ceiling = cargo > 0 ? surface[i]-demand[i]*scale[i]-remobilized[i]/SOLID_FRACTION
                            : Double.NEGATIVE_INFINITY;
                    for (int d = 0; d < 8; d++) {
                        int j = i+offset[d];
                        double loss = edges[i*8+d]*scale[j];
                        if (loss <= 0) continue;
                        cargo += loss;
                        ceiling = Math.max(ceiling, surface[j]-demand[j]*scale[j]-remobilized[j]/SOLID_FRACTION);
                    }
                    if (cargo <= 0) continue;
                    int receiver = outlet[i];
                    incoming[receiver] += cargo;
                    receiverCeiling[receiver] = Math.min(receiverCeiling[receiver], ceiling);
                }
                for (int i = 0; i < n; i++) {
                    admission[i] = 0;
                    if (incoming[i] <= 0) continue;
                    double reserve = 128*Math.ulp(Math.max(Math.abs(receiverCeiling[i]), Math.abs(surface[i])));
                    double room = Math.max(0, receiverCeiling[i]-surface[i]-reserve)*SOLID_FRACTION;
                    admission[i] = Math.min(1, room/incoming[i]);
                }
            }
            for (int z = 1; z < s-1; z++) for (int x = 1; x < s-1; x++) {
                int i = z*s+x;
                if (flux[i] <= 0) continue;
                double admitted = groundAdmission ? admission[outlet[i]] : 1;
                boolean localTalus = locallySettledTalus(retreatTalus, transported, i, flux[i]);
                if (localTalus && layeredTalus) {
                    double toeSurface = bed[i] + (deposit[i] + alluvial[i]) / SOLID_FRACTION;
                    for (int d = 0; d < 8; d++) {
                        int j = i + offset[d];
                        talusRequests[d] = edges[8*i+d]*scale[j];
                        talusRooms[d] = .5 * SOLID_FRACTION * Math.max(0,bed[j]-demand[j]*scale[j]-toeSurface);
                    }
                    double filled = CirqueTalusAdmission.fill(talusRequests,talusRooms,talusAccepted);
                    if (climate.pulseObserver() != null)
                        climate.pulseObserver().localTalusLayers(pulse,i,talusRequests,talusRooms,talusAccepted);
                    if (filled == 0) continue;
                }
                if (localTalus && !layeredTalus) {
                    // Competing falls share the finite room at the toe. Even with
                    // all proposed source cuts, retain relief above the new talus.
                    double lowestSource = Double.POSITIVE_INFINITY, incomingTalus = 0;
                    int lowestWall = -1;
                    for (int d = 0; d < 8; d++) {
                        int j = i + offset[d];
                        double loss = edges[8*i+d] * scale[j];
                        if (loss <= 0) continue;
                        incomingTalus += loss;
                        double bottom = bed[j] - demand[j] * scale[j]
                                - (basalWork == null || dynamicBed ? 0 : basalWork.cut(j));
                        if (bottom < lowestSource) {
                            lowestSource = bottom;
                            lowestWall = j;
                        }
                    }
                    if (incomingTalus <= 0) continue;
                    double toeSurface = bed[i] - (basalWork == null || dynamicBed ? 0 : basalWork.cut(i))
                            + (deposit[i] + alluvial[i]) / SOLID_FRACTION;
                    double room = .5 * SOLID_FRACTION * Math.max(0, lowestSource - toeSurface);
                    admitted = Math.min(1, room / incomingTalus);
                    if (climate != null && climate.pulseObserver() != null)
                        climate.pulseObserver().localTalusLimit(pulse,i,lowestWall,lowestSource-toeSurface,incomingTalus,admitted);
                }
                double cargo = load[i]*scale[i]*admitted;
                basal[i] += cargo;
                if (sliding) {
                    double moved = remobilized[i]*admitted;
                    double riverLoad = Math.min(alluvial[i],moved);
                    // The rounded combined stock can exceed the two available debits.
                    double groundLoad = Math.min(deposit[i],moved-riverLoad);
                    if (talus != null) talus[i] = Math.min(talus[i], deposit[i]-groundLoad);
                    alluvial[i] -= riverLoad;
                    deposit[i] -= groundLoad;
                    cargo += riverLoad+groundLoad;
                }
                for (int d = 0; d < 8; d++) {
                    int j = i+offset[d];
                    double loss = localTalus && layeredTalus ? talusAccepted[d] : edges[i*8+d]*scale[j]*admitted;
                    result.wallByToeDirection[i*8+d] += loss;
                    if (flowEvidence != null && loss > 0) flowEvidence.wallStages()[8 * i + d] |= (byte) (1 << epoch);
                    wall[j] += loss; cargo += loss;
                    retreatX[j] += loss*DX[d]/DIST[d]; retreatZ[j] += loss*DZ[d]/DIST[d];
                }
                // Fresh debris enters the ice at the toe. It can only cross a
                // bed sill in a later pulse if the resolved ice flux crosses it.
                if (localTalus) {
                    deposit[i] += cargo;
                    talus[i] += cargo;
                } else if (debris != null) debris.load(i, cargo);
                else deposit[outlet[i]] += cargo;
                if (groundHops) {
                    mobileDebris[outlet[i]] += cargo;
                    spareCapacity[i] = Math.max(0, spareCapacity[i]-cargo);
                }
            }
            for (int i = 0; i < n; i++) {
                double nextBed = in.bed[i] - wall[i] - basal[i];
                if (exposedRock != null && pulse+1 < preceding + STAGES && nextBed < bed[i]) {
                    var layer = exposedRock.sample(i%s,i/s,nextBed);
                    fractureDepth[i] = layer.weakZoneThicknessMetres();
                    cohesionPa[i] = layer.cohesionPa();
                }
                bed[i] = nextBed;
            }
            if (groundHops) routeDebris(bed, alluvial, deposit, outlet, mobileDebris, spareCapacity,
                    surface, demand, incoming, receiverCeiling, admission, checkpoint);
            if(climate!=null && climate.pulseObserver()!=null) climate.pulseObserver().afterRock(pulse,result);
        }
        // The ancient ice is not part of the final bed. Its remaining cargo
        // melts out in place instead of being silently lost.
        if (debris != null) debris.settle(deposit, true);
        return result;
    }

    static double recedingWallLoss(double frostLoss, double exposedHeight, double faceHeight, double run,
                                   double fractureDepth, double rockStock, double cohesionPa,
                                   double exposedFraction, boolean currentWallStock) {
        double loss = frostLoss;
        if (exposedHeight > 0) {
            double release = Math.min(fractureDepth, Math.max(0, rockStock));
            if (release > 0 && S2DrySlabHistory.factorOfSafety(faceHeight / run, release, cohesionPa) < 1)
                loss = Math.max(loss, release * exposedFraction * (exposedHeight / faceHeight));
            loss = Math.min(loss, exposedHeight);
        }
        // Historical frost work can remain positive after meltout buries the face.
        // Stage-end settlement can only draw on the currently exposed column.
        return currentWallStock ? Math.min(loss, Math.max(0, exposedHeight)) : loss;
    }

    static void limitByFaceDepth(double[] exposure, double[] wallDemand, double[] demand, double[] load,
                                 double[] edges, int[] offset) {
        double[] pending = new double[8];
        int[] incident = new int[8];
        for (int donor=0; donor<demand.length; donor++) {
            if (wallDemand[donor]<=0) continue;
            for (int d=0; d<8; d++) {
                int toe=donor-offset[d];
                incident[d]=8*toe+d;
                pending[d]=toe>=0 && toe<demand.length ? edges[incident[d]] : 0;
                if (pending[d]>0) edges[incident[d]]=0;
            }
            double used=0;
            // Settle a layer only once. Deeper toes may continue after the
            // shared rock surface drops below a shallower toe's exposure limit.
            for (int layer=0; layer<8; layer++) {
                double total=0, ceiling=Double.POSITIVE_INFINITY;
                for (int d=0; d<8; d++) if (pending[d]>0 && exposure[incident[d]]>used) {
                    total+=pending[d];
                    ceiling=Math.min(ceiling,exposure[incident[d]]);
                }
                if (total<=0) break;
                double grant=Math.min(total,ceiling-used), scale=grant/total;
                for (int d=0; d<8; d++) if (pending[d]>0 && exposure[incident[d]]>used) {
                    double amount=pending[d]*scale;
                    edges[incident[d]]+=amount;
                    pending[d]-=amount;
                }
                if (grant==total) { used+=grant; break; }
                used=ceiling;
            }
            demand[donor]=load[donor]+used;
        }
    }

    static void limitSharedWallStock(double[] bed, double[] exposureFloor, double[] wallDemand,
                                     double[] demand, double[] load, double[] edges, int[] offset,
                                     CirqueBasalWork basalWork, boolean dynamicBed) {
        // All incident toes draw on the same column. Dynamic geometry already
        // contains this stage's basal cut, so that debit must only occur once.
        for (int i = 0; i < bed.length; i++) {
            if (wallDemand[i] <= 0) continue;
            double exposedStock = Math.max(0, bed[i] - exposureFloor[i]
                    - (basalWork == null || dynamicBed ? 0 : basalWork.cut(i)));
            wallDemand[i] = Math.min(1, exposedStock / wallDemand[i]);
            demand[i] = load[i];
        }
        for (int i = 0; i < bed.length; i++) for (int d = 0; d < 8; d++) {
            double loss = edges[i * 8 + d];
            if (loss <= 0) continue;
            int donor = i + offset[d];
            edges[i * 8 + d] = loss * wallDemand[donor];
            demand[donor] += edges[i * 8 + d];
        }
    }

    private static boolean locallySettledTalus(boolean enabled, CirqueIceTransport.Result pulse, int toe, double flux) {
        return enabled && pulse.ice()[toe] == 0 && pulse.peakIce()[toe] >= 1 && flux > 1e-9;
    }

    static boolean phaseIceStable(double previous, double current) {
        return Math.min(previous, current) >= 1 && Math.abs(current - previous) <= .02 * Math.min(previous, current);
    }

    static double marginalFaceHeight(double exposed, double faceHeight, double toeIce, double crestIce,
                                     double run, boolean pullsAway) {
        if (!pullsAway || toeIce < 1 || crestIce >= 1 || faceHeight < run * MIN_HEADWALL_GRADE) return exposed;
        double iceContact = Math.min(faceHeight, toeIce);
        double gap = Math.min(iceContact, MARGINAL_GAP_DEPTH_METRES);
        return Math.max(exposed, faceHeight - toeIce + gap);
    }

    private static double sumFaceDischarge(double[] edges, int offset) {
        return edges[offset] + edges[offset + 1] + edges[offset + 2] + edges[offset + 3];
    }

    static double orthogonalWork(double[] edges, int offset) {
        // Sliding distance is cumulative wear, not net displacement. Combine
        // the two axes without double-counting a diagonal as two full paths.
        return Math.hypot(edges[offset] + edges[offset + 2], edges[offset + 1] + edges[offset + 3]);
    }

    static double meanExposedBed(double initialCover, double removedCover) {
        double removedDepth = removedCover / SOLID_FRACTION;
        double endExposure = Math.exp(-(initialCover - removedCover) / SOLID_FRACTION);
        // Integrate existing cover attenuation over linear evacuation within
        // the pulse instead of treating the bed as bare for the whole pulse.
        return removedDepth == 0 ? endExposure : endExposure * -Math.expm1(-removedDepth) / removedDepth;
    }

    static void accumulateFaceExposure(int side, double[] wallBed, double[] surface,
                                       double[] beforeIce, double[] afterIce, boolean[] flowing,
                                       double years, double[] exposure, double[] departure) {
        accumulateFaceExposure(side, wallBed, surface, beforeIce, afterIce, flowing, years,
                exposure, departure, null, null);
    }

    static void accumulateFaceExposure(int side, double[] wallBed, double[] surface,
                                       double[] beforeIce, double[] afterIce, boolean[] flowing,
                                       double years, double[] exposure, double[] departure,
                                       double[] frost, double[] frostExposure) {
        accumulateFaceExposure(side, wallBed, surface, beforeIce, afterIce, flowing, years, exposure,
                departure, frost, frostExposure, null);
    }

    static void accumulateFaceExposure(int side, double[] wallBed, double[] surface,
                                       double[] beforeIce, double[] afterIce, boolean[] flowing,
                                       double years, double[] exposure, double[] departure,
                                       double[] frost, double[] frostExposure, WallVisibility visibility) {
        for (int z = 1; z < side - 1; z++) for (int x = 1; x < side - 1; x++) {
            int toe = z * side + x;
            if (!flowing[toe]) continue;
            for (int d = 0; d < 8; d++) {
                int wall = toe + DZ[d] * side + DX[d];
                double crest = wallBed[wall] - surface[toe];
                double before = crest - beforeIce[toe], after = crest - afterIce[toe];
                // Integrate the positive part of the linearly sampled exposure.
                double ordinary = 0;
                if (before >= 0 && after >= 0) ordinary = .5 * (before + after) * years;
                else if (before > 0) ordinary = .5 * before * (before / (before - after)) * years;
                else if (after > 0) ordinary = .5 * after * (after / (after - before)) * years;
                double gap = 0;
                if (departure != null && DX[d] * departure[2 * toe] + DZ[d] * departure[2 * toe + 1] < 0
                        && crest >= SPACING * DIST[d] * MIN_HEADWALL_GRADE) {
                    gap = meanMarginalGap(crest, beforeIce[toe], afterIce[toe], beforeIce[wall], afterIce[wall]) * years;
                }
                if (visibility != null && ordinary + gap > 0) {
                    double limit = visibility.maxExposedHeight(toe, wall, d, wallBed, surface[toe]);
                    if (limit < Double.POSITIVE_INFINITY) {
                        ordinary = Math.clamp(ordinary - positiveMean(before - limit, after - limit) * years, 0, limit * years);
                        // The gap is a substep mean; together with the direct term it
                        // cannot expose more than the remaining visible wall stock.
                        gap = Math.min(gap, Math.max(0, limit * years - ordinary));
                    }
                }
                exposure[8 * toe + d] += ordinary;
                if (frostExposure != null) frostExposure[8 * toe + d] += ordinary * Math.min(1, frost[wall] * 4);
                if (gap > 0) {
                    exposure[8 * toe + d] += gap;
                    if (frostExposure != null) frostExposure[8 * toe + d] += gap * Math.min(1, frost[wall] * 4);
                }
            }
        }
    }

    private static double meanMarginalGap(double wall, double toeBefore, double toeAfter,
                                          double crestBefore, double crestAfter) {
        if (Math.max(toeBefore, toeAfter) < 1 || Math.min(crestBefore, crestAfter) >= 1) return 0;
        // Intersect the part of the step with occupied toe and unburied crest.
        double start = 0, end = 1;
        if (toeBefore < 1) start = (1 - toeBefore) / (toeAfter - toeBefore);
        if (toeAfter < 1) end = (toeBefore - 1) / (toeBefore - toeAfter);
        if (crestBefore >= 1) start = Math.max(start, (crestBefore - 1) / (crestBefore - crestAfter));
        if (crestAfter >= 1) end = Math.min(end, (1 - crestBefore) / (crestAfter - crestBefore));
        if (end <= start) return 0;
        double lo = Math.fma(toeAfter - toeBefore, start, toeBefore);
        double hi = Math.fma(toeAfter - toeBefore, end, toeBefore);
        double cap = Math.min(wall, MARGINAL_GAP_DEPTH_METRES);
        // The extra exposed height rises to cap, stays there up to wall height,
        // and closes at wall + cap. Integrate its three slope changes.
        double mean = .5 * (lo + hi) - positiveMean(lo - cap, hi - cap)
                - positiveMean(lo - wall, hi - wall) + positiveMean(lo - wall - cap, hi - wall - cap);
        return (end - start) * Math.clamp(mean, 0, cap);
    }

    private static double positiveMean(double a, double b) {
        if (a >= 0 && b >= 0) return .5 * (a + b);
        if (a <= 0 && b <= 0) return 0;
        double positive = Math.max(a, b);
        return .5 * positive * (positive / Math.abs(a - b));
    }

    /** Recent in-transit debris can follow occupied outlets before settling as till. */
    static void routeDebris(double[] bed, double[] alluvial, double[] deposit, int[] outlet,
                            double[] mobile, double[] spareCapacity, double[] surface, double[] proposal,
                            double[] incoming, double[] ceiling, double[] admission, Runnable checkpoint) {
        int n = bed.length;
        for (int hop = 0; hop < DEBRIS_HOPS; hop++) {
            checkpoint.run();
            for (int i = 0; i < n; i++) surface[i] = bed[i] + (deposit[i]+alluvial[i])/SOLID_FRACTION;
            Arrays.fill(incoming, 0);
            Arrays.fill(ceiling, Double.POSITIVE_INFINITY);
            for (int i = 0; i < n; i++) {
                proposal[i] = 0;
                if (spareCapacity[i] <= 0 || mobile[i] <= 0) continue;
                int j = outlet[i];
                double room = Math.max(0, surface[i]-surface[j]) * (.5*SOLID_FRACTION);
                double solid = Math.min(room, Math.min(Math.min(mobile[i],deposit[i]),spareCapacity[i]));
                if (solid <= 0) continue;
                proposal[i] = solid;
                incoming[j] += solid;
                ceiling[j] = Math.min(ceiling[j], surface[i]-solid/SOLID_FRACTION);
            }
            for (int i = 0; i < n; i++) {
                admission[i] = 0;
                if (incoming[i] <= 0) continue;
                double reserve = 128*Math.ulp(Math.max(Math.abs(ceiling[i]), Math.abs(surface[i])));
                double room = Math.max(0,ceiling[i]-surface[i]-reserve)*SOLID_FRACTION;
                admission[i] = Math.min(1, room/incoming[i]);
            }
            Arrays.fill(incoming, 0);
            for (int i = 0; i < n; i++) {
                if (proposal[i] <= 0) continue;
                int j = outlet[i];
                double moved = proposal[i]*admission[j];
                deposit[i] -= moved;
                mobile[i] -= moved;
                spareCapacity[i] -= moved;
                incoming[j] += moved;
            }
            for (int i = 0; i < n; i++) {
                deposit[i] += incoming[i];
                mobile[i] += incoming[i];
            }
        }
    }

    private static void distributeIcePulse(int side, double[] bed, double[] ice, double[] change, int[] offset) {
        Arrays.fill(change, 0);
        for (int z=1; z<side-1; z++) for (int x=1; x<side-1; x++) {
            int source = z*side+x;
            if (ice[source]<=0) continue;
            for (int delta : offset) {
                int receiver = source+delta;
                double drop = bed[source]+ice[source]-bed[receiver]-ice[receiver];
                // Simultaneous flux on eight equal-area neighbours, bounded by the source stock.
                double moved = Math.min(ice[source], Math.max(0,drop)) / 16;
                change[source] -= moved;
                change[receiver] += moved;
            }
        }
        for (int i=0; i<ice.length; i++) ice[i] += change[i];
    }

    private CirqueWallHistory() {}
}
