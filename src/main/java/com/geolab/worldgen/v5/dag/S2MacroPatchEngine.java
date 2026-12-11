package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.v5.S2InheritedRelief;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.ops.CascadingExnerRunoffOperator;
import com.geolab.worldgen.v5.dag.ops.HillslopeWeatheringCreepOperator;
import com.geolab.worldgen.v5.dag.ops.InitialSubstrateOperator;
import com.geolab.worldgen.v5.dag.ops.RockfallReleaseOperator;
import com.geolab.worldgen.v5.dag.ops.RetreatGroundOperator;
import com.geolab.worldgen.v5.dag.ops.CirquePatchOperator;
import com.geolab.worldgen.v5.dag.ops.AntecedentValleyOperator;
import com.geolab.worldgen.v5.dag.ops.CirqueHornObservations;
import java.util.ArrayList;
import com.geolab.worldgen.v5.dag.ops.SeasonalSnowOperator;
import com.geolab.worldgen.v5.dag.ops.ShallowSlabFailureOperator;
import com.geolab.worldgen.v5.dag.ops.TalusRelaxationOperator;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Semaphore;
import net.minecraft.core.Direction;

/**
 * Top-level single-flight worldgen engine for V5 Wave-1 {@code 128m x 128m} {@code MacroPatch}es.
 *
 * <p>Eliminates all nested per-stage patch caches and {@code O(N^2)} inter-operator coupling:
 * one {@link FrozenMacroPatch} (~44 KB) serves {@code 8 x 8 = 64} Minecraft chunks with
 * lock-free spectral-split 1m projection and full geological provenance tracing.</p>
 */
public final class S2MacroPatchEngine {
    public static final String HORN_FAMILY_VERSION = "s2-cirque-horn-family-v20";
    public static final String FRACTURE_VERSION = "s2-fractured-rock-mass-v21";
    public static final String SLIDING_VERSION = "s2-sliding-cirque-v22";
    public static final String VALLEY_VERSION = "s2-dissected-cirque-v23";
    public static final String BASAL_THERMAL_VERSION = "s2-basal-thermal-cirque-v24";
    public static final String COUPLED_HEADWALL_VERSION = "s2-coupled-headwall-v25";
    public static final String CONSERVATIVE_HEADWATER_VERSION = "s2-conservative-headwaters-v26";
    public static final String DEBRIS_TRANSPORT_VERSION = "s2-cirque-debris-transport-v27";
    public static final String EXPOSED_HEADWALL_VERSION = "s2-exposed-cirque-headwalls-v28";
    public static final String BASAL_SEDIMENT_VERSION = "s2-thermal-basal-sediment-v29";
    public static final String FACE_RECESSION_VERSION = "s2-exposed-face-recession-v30";
    public static final String STRATIGRAPHIC_HEADWALL_VERSION = "s2-stratigraphic-headwalls-v31";
    public static final String DEGREE_DAY_SNOW_VERSION = "s2-degree-day-snow-v32";
    public static final String CIRQUE_ABLATION_VERSION = "s2-cirque-ablation-v33";
    public static final String CIRQUE_FACE_EXPOSURE_VERSION = "s2-cirque-face-exposure-v34";
    public static final String CIRQUE_ICE_TRANSPORT_VERSION = "s2-cirque-ice-transport-v35";
    public static final String CIRQUE_SNOW_REDISTRIBUTION_VERSION = "s2-cirque-snow-redistribution-v36";
    public static final String CONTINUOUS_CIRQUE_ICE_VERSION = "s2-continuous-cirque-ice-v37";
    public static final String COUPLED_FLUVIAL_VERSION = "s2-coupled-fluvial-history-v38";
    public static final String SYNCHRONOUS_ICE_ROCK_VERSION = "s2-synchronous-ice-rock-v39";
    public static final String TRANSIENT_CIRQUE_CLIMATE_VERSION = "s2-transient-cirque-climate-v40";
    public static final String EVOLVING_FLUVIAL_COVER_VERSION = "s2-evolving-fluvial-cover-v41";
    public static final String ELA_MASS_BALANCE_VERSION = "s2-ela-mass-balance-v42";
    public static final String VECTOR_ICE_FLUX_VERSION = "s2-vector-ice-flux-v43";
    public static final String LITHOLOGIC_HEADWATERS_VERSION = "s2-lithologic-headwaters-v44";
    public static final String ASPECT_MELT_VERSION = "s2-aspect-melt-v45";
    public static final String DISSECTED_HOST_VERSION = "s2-dissected-host-v46";
    public static final String MARGINAL_HEADWALL_VERSION = "s2-marginal-headwall-v47";
    public static final String SUSTAINED_CIRQUE_VERSION = "s2-sustained-cirque-v48";
    public static final String TRANSIENT_MARGIN_VERSION = "s2-transient-margin-v49";
    public static final String ICE_HEAT_HISTORY_VERSION = "s2-ice-heat-history-v50";
    public static final String ICE_CARGO_VERSION = "s2-ice-cargo-v51";
    public static final String CONVERGENT_HEADWATER_VERSION = "s2-convergent-headwaters-v52";
    public static final String ICE_STRAIN_HEAT_VERSION = "s2-ice-strain-heat-v53";
    public static final String CIRQUE_DRAINAGE_BASIN_VERSION = "s2-cirque-drainage-basins-v54";
    public static final String THERMAL_ICE_FLOW_VERSION = "s2-thermal-ice-flow-v55";
    public static final String CIRQUE_FLOW_EVIDENCE_VERSION = "s2-cirque-flow-evidence-v56";
    public static final String RETREAT_TALUS_VERSION = "s2-retreat-talus-v57";
    public static final String WARM_BED_WORK_VERSION = "s2-warm-bed-work-v58";
    public static final String ICE_SURFACE_BALANCE_VERSION = "s2-ice-surface-balance-v59";
    public static final String SUBSTEP_SURFACE_BALANCE_VERSION = "s2-substep-surface-balance-v60";
    public static final String ELAPSED_ROCK_TIME_VERSION = "s2-elapsed-rock-time-v61";
    public static final String EVOLVING_SURFACE_CLIMATE_VERSION = "s2-evolving-surface-climate-v62";
    public static final String CIRQUE_TOTAL_DISCHARGE_VERSION = "s2-cirque-total-discharge-v63";
    public static final String CAUSAL_BASAL_ABRASION_VERSION = "s2-causal-basal-abrasion-v64";
    public static final String DYNAMIC_ICE_BED_VERSION = "s2-dynamic-ice-bed-v65";
    public static final String EXPOSED_WALL_STOCK_VERSION = "s2-exposed-wall-stock-v66";
    public static final String INHERITED_ALPINE_RIDGES_VERSION = "s2-inherited-alpine-ridges-v67";
    public static final String INHERITED_RANGE_RIDGES_VERSION = "s2-inherited-range-ridges-v68";
    public static final String RESOLVED_INHERITED_RIDGES_VERSION = "s2-resolved-inherited-ridges-v69";
    public static final String INTERSECTING_INHERITED_RIDGES_VERSION = "s2-intersecting-inherited-ridges-v70";
    public static final String AFFINE_INHERITED_RIDGES_VERSION = "s2-affine-inherited-ridges-v71";
    public static final String SEASONAL_CIRQUE_SNOW_VERSION = "s2-seasonal-cirque-snow-v72";
    public static final String CONSISTENT_GLACIAL_CLIMATE_VERSION = "s2-consistent-glacial-climate-v73";
    public static final String DIRECTED_WALL_PROJECTION_VERSION = "s2-directed-wall-projection-v74";
    public static final String SHARED_EXPOSURE_VERSION = "s2-shared-face-exposure-v75";
    public static final String FACE_ALIGNED_WALL_VERSION = "s2-face-aligned-wall-v76";
    public static final String LAYERED_RETREAT_TALUS_VERSION = "s2-layered-retreat-talus-v77";
    public static boolean hasLayeredRetreatTalus(String model) {
        return LAYERED_RETREAT_TALUS_VERSION.equals(model);
    }
    public static boolean hasFaceAlignedWalls(String model) {
        return FACE_ALIGNED_WALL_VERSION.equals(model) || hasLayeredRetreatTalus(model);
    }
    public static boolean hasSharedFaceExposure(String model) {
        return SHARED_EXPOSURE_VERSION.equals(model) || hasFaceAlignedWalls(model);
    }
    public static boolean hasDirectedWallProjection(String model) {
        return DIRECTED_WALL_PROJECTION_VERSION.equals(model) || hasSharedFaceExposure(model);
    }
    public static final String VERSION = EXPOSED_WALL_STOCK_VERSION;
    public static final String RETREAT_VERSION = "s2-retreat-ground-v18";
    public static final String RIDGE_VERSION = "s2-ridge-snow-drift-v17";
    public static final String LEGACY_DAG_VERSION = "s2-layered-field-dag-v16";

    public static boolean supportsModel(String model) {
        return hasRidgeDrift(model) || LEGACY_DAG_VERSION.equals(model);
    }
    public static boolean hasDebrisTransport(String model) {
        return DEBRIS_TRANSPORT_VERSION.equals(model) || EXPOSED_HEADWALL_VERSION.equals(model)
                || BASAL_SEDIMENT_VERSION.equals(model) || FACE_RECESSION_VERSION.equals(model)
                || STRATIGRAPHIC_HEADWALL_VERSION.equals(model) || hasDegreeDaySnow(model);
    }
    public static boolean hasDegreeDaySnow(String model) {
        return DEGREE_DAY_SNOW_VERSION.equals(model) || hasCirqueAblation(model);
    }
    public static boolean hasCirqueAblation(String model) {
        return CIRQUE_ABLATION_VERSION.equals(model) || CIRQUE_FACE_EXPOSURE_VERSION.equals(model)
                || hasFiniteIceTransport(model);
    }
    public static boolean hasFiniteIceTransport(String model) {
        return CIRQUE_ICE_TRANSPORT_VERSION.equals(model) || hasCirqueSnowRedistribution(model);
    }
    public static boolean hasCirqueSnowRedistribution(String model) {
        return CIRQUE_SNOW_REDISTRIBUTION_VERSION.equals(model) || hasContinuousCirqueIce(model);
    }
    public static boolean hasContinuousCirqueIce(String model) {
        return CONTINUOUS_CIRQUE_ICE_VERSION.equals(model) || hasCoupledFluvialSteps(model);
    }
    public static boolean hasCoupledFluvialSteps(String model) {
        return COUPLED_FLUVIAL_VERSION.equals(model) || hasSynchronousIceRock(model);
    }
    public static boolean hasSynchronousIceRock(String model) {
        return SYNCHRONOUS_ICE_ROCK_VERSION.equals(model) || hasTransientCirqueClimate(model);
    }
    public static boolean hasTransientCirqueClimate(String model) {
        return TRANSIENT_CIRQUE_CLIMATE_VERSION.equals(model) || hasEvolvingFluvialCover(model);
    }
    public static boolean hasEvolvingFluvialCover(String model) {
        return EVOLVING_FLUVIAL_COVER_VERSION.equals(model) || hasElaMassBalance(model);
    }
    public static boolean hasElaMassBalance(String model) {
        return ELA_MASS_BALANCE_VERSION.equals(model) || hasVectorIceFlux(model);
    }
    public static boolean hasVectorIceFlux(String model) {
        return VECTOR_ICE_FLUX_VERSION.equals(model) || hasLithologicHeadwaters(model);
    }
    public static boolean hasLithologicHeadwaters(String model) {
        return LITHOLOGIC_HEADWATERS_VERSION.equals(model) || hasAspectMelt(model);
    }
    public static boolean hasAspectMelt(String model) {
        return ASPECT_MELT_VERSION.equals(model) || hasDissectedHost(model);
    }
    public static boolean hasDissectedHost(String model) {
        return DISSECTED_HOST_VERSION.equals(model) || hasMarginalHeadwalls(model);
    }
    public static boolean hasMarginalHeadwalls(String model) {
        return MARGINAL_HEADWALL_VERSION.equals(model) || hasSustainedCirques(model);
    }
    public static boolean hasSustainedCirques(String model) {
        return SUSTAINED_CIRQUE_VERSION.equals(model) || hasTransientMargins(model);
    }
    public static boolean hasTransientMargins(String model) {
        return TRANSIENT_MARGIN_VERSION.equals(model) || hasIceHeatHistory(model);
    }
    public static boolean hasIceHeatHistory(String model) { return ICE_HEAT_HISTORY_VERSION.equals(model) || hasIceCargo(model); }
    public static boolean hasIceCargo(String model) {
        return ICE_CARGO_VERSION.equals(model) || hasConvergentHeadwaters(model);
    }
    public static boolean hasConvergentHeadwaters(String model) {
        return CONVERGENT_HEADWATER_VERSION.equals(model) || hasIceStrainHeating(model);
    }
    public static boolean hasIceStrainHeating(String model) {
        return ICE_STRAIN_HEAT_VERSION.equals(model) || hasCirqueDrainageBasins(model);
    }
    public static boolean hasCirqueDrainageBasins(String model) {
        return CIRQUE_DRAINAGE_BASIN_VERSION.equals(model) || hasThermalIceFlow(model);
    }
    public static boolean hasThermalIceFlow(String model) {
        return THERMAL_ICE_FLOW_VERSION.equals(model) || hasCirqueFlowEvidence(model);
    }
    public static boolean hasCirqueFlowEvidence(String model) {
        return CIRQUE_FLOW_EVIDENCE_VERSION.equals(model) || hasRetreatTalus(model);
    }
    public static boolean hasRetreatTalus(String model) {
        return RETREAT_TALUS_VERSION.equals(model) || hasWarmBedWork(model);
    }
    public static boolean hasWarmBedWork(String model) {
        return WARM_BED_WORK_VERSION.equals(model) || hasIceSurfaceBalance(model);
    }
    public static boolean hasIceSurfaceBalance(String model) {
        return ICE_SURFACE_BALANCE_VERSION.equals(model) || hasSubstepSurfaceBalance(model);
    }
    public static boolean hasSubstepSurfaceBalance(String model) {
        return SUBSTEP_SURFACE_BALANCE_VERSION.equals(model) || hasElapsedRockTime(model);
    }
    public static boolean hasElapsedRockTime(String model) {
        return ELAPSED_ROCK_TIME_VERSION.equals(model) || hasEvolvingSurfaceClimate(model);
    }
    public static boolean hasEvolvingSurfaceClimate(String model) {
        return EVOLVING_SURFACE_CLIMATE_VERSION.equals(model) || hasCirqueTotalDischarge(model);
    }
    public static boolean hasCirqueTotalDischarge(String model) {
        return CIRQUE_TOTAL_DISCHARGE_VERSION.equals(model) || hasCausalBasalAbrasion(model);
    }
    public static boolean hasCausalBasalAbrasion(String model) {
        return CAUSAL_BASAL_ABRASION_VERSION.equals(model) || hasDynamicIceBed(model);
    }
    public static boolean hasDynamicIceBed(String model) {
        return DYNAMIC_ICE_BED_VERSION.equals(model) || hasExposedWallStock(model);
    }
    public static boolean hasExposedWallStock(String model) {
        return EXPOSED_WALL_STOCK_VERSION.equals(model) || hasInheritedAlpineRidges(model);
    }
    public static boolean hasInheritedAlpineRidges(String model) {
        return INHERITED_ALPINE_RIDGES_VERSION.equals(model) || INHERITED_RANGE_RIDGES_VERSION.equals(model)
                || hasFineInheritedRidges(model);
    }
    public static boolean hasFineInheritedRidges(String model) {
        return RESOLVED_INHERITED_RIDGES_VERSION.equals(model) || INTERSECTING_INHERITED_RIDGES_VERSION.equals(model)
                || hasAffineInheritedRidges(model);
    }
    private static boolean hasAffineInheritedRidges(String model) {
        return AFFINE_INHERITED_RIDGES_VERSION.equals(model) || hasSeasonalCirqueSnow(model);
    }
    public static boolean hasSeasonalCirqueSnow(String model) {
        return SEASONAL_CIRQUE_SNOW_VERSION.equals(model) || hasConsistentGlacialClimate(model);
    }
    public static boolean hasConsistentGlacialClimate(String model) {
        return CONSISTENT_GLACIAL_CLIMATE_VERSION.equals(model) || hasDirectedWallProjection(model);
    }
    public static boolean hasConservativeHeadwaters(String model) {
        return CONSERVATIVE_HEADWATER_VERSION.equals(model) || hasDebrisTransport(model);
    }
    public static boolean hasCoupledHeadwalls(String model) {
        return COUPLED_HEADWALL_VERSION.equals(model) || hasConservativeHeadwaters(model);
    }
    public static boolean hasBasalThermalGate(String model) {
        return BASAL_THERMAL_VERSION.equals(model) || hasCoupledHeadwalls(model);
    }
    public static boolean hasAntecedentValleys(String model) {
        return VALLEY_VERSION.equals(model) || hasBasalThermalGate(model);
    }
    public static boolean hasSliding(String model) { return SLIDING_VERSION.equals(model) || hasAntecedentValleys(model); }
    public static boolean hasFractures(String model) { return FRACTURE_VERSION.equals(model) || hasSliding(model); }
    public static boolean hasCirques(String model) { return HORN_FAMILY_VERSION.equals(model) || hasFractures(model); }
    public static boolean hasRetreat(String model) { return hasCirques(model) || RETREAT_VERSION.equals(model); }
    public static boolean hasRidgeDrift(String model) { return hasRetreat(model) || RIDGE_VERSION.equals(model); }
    /** 64 MiB cache budget (~1,450 MacroPatches = ~92,800 chunks retained simultaneously). */
    public static final long DEFAULT_CACHE_BUDGET_BYTES = 64L * 1024L * 1024L;

    public record PatchKey(int patchX, int patchZ) {}

    /** Structured scientific teaching provenance ledger for any world (wx, wz) column. */
    public record CellExplanation(
            int worldX,
            int worldZ,
            int patchX,
            int patchZ,
            ScientificRockType bedrockRock,
            Direction.Axis bedrockAxis,
            double initialElevationY,
            double evolvedBedrockY,
            double cutMassWastingMetres,
            double cutFluvialMetres,
            double regolithMetres,
            double talusMetres,
            double glacialTillMetres,
            double cirqueFloorElevationMetres,
            double cirqueThresholdElevationMetres,
            double cirqueWallAsymmetry,
            double cirqueOpeningDropMetres,
            double cirqueEccentricity,
            double cirqueDepositMouthMetres,
            double alluvialGravelMetres,
            double alluvialSiltMetres,
            double annualDischargeM3,
            double snowWaterEquivalentMetres,
            boolean spillwayKeepout,
            ColumnHorizons columnHorizons
    ) {}

    private final long seed;
    private final S2WorldNbt.Identity worldIdentity;
    private final S2InheritedRelief inheritedRelief;
    private final S2BedrockLithologyField lithologyField;
    private final MacroPatchSolver solver;
    private final CirqueHornObservations horns;
    public java.util.Optional<CirqueHornObservations> horns() { return java.util.Optional.ofNullable(horns); }
    private final ByteBudgetSingleFlightCache<PatchKey, FrozenMacroPatch> cache;
    private final Semaphore flightBackpressure;

    public S2MacroPatchEngine(long seed, S2WorldNbt.Identity worldIdentity) {
        this(seed, worldIdentity, true, true, true, null);
    }

    private final boolean includeCirques,includeSlabFailure,fractureDamage;
    private final AntecedentValleyOperator valleys;

    /** Counterfactual mechanics only: preserve rock strata, structural relief, climate and seed. */
    public S2MacroPatchEngine withoutFractureDamage() {
        return new S2MacroPatchEngine(seed,worldIdentity,includeCirques,includeSlabFailure,false,null);
    }

    public S2MacroPatchEngine withoutCirqueOccupation() {
        return new S2MacroPatchEngine(seed, worldIdentity, false, includeSlabFailure, fractureDamage,valleys);
    }

    public S2MacroPatchEngine withoutShallowSlabFailure() {
        return new S2MacroPatchEngine(seed, worldIdentity, includeCirques, false, fractureDamage,valleys);
    }

    private S2MacroPatchEngine(long seed, S2WorldNbt.Identity worldIdentity, boolean includeCirques,
                               boolean includeSlabFailure, boolean fractureDamage,AntecedentValleyOperator inheritedValleys) {
        this.includeCirques=includeCirques;
        this.includeSlabFailure=includeSlabFailure;
        this.fractureDamage=fractureDamage;
        this.seed = seed;
        this.worldIdentity = Objects.requireNonNull(worldIdentity, "worldIdentity");
        this.inheritedRelief = new S2InheritedRelief(
                seed,
                worldIdentity.regionalMinY(),
                worldIdentity.regionalMaxY(),
                worldIdentity.landformSkeleton(), hasAffineInheritedRidges(worldIdentity.model())
                        ? S2InheritedRelief.HostRelief.AFFINE_RIDGES
                        : INTERSECTING_INHERITED_RIDGES_VERSION.equals(worldIdentity.model())
                        ? S2InheritedRelief.HostRelief.INTERSECTING_RIDGES
                        : RESOLVED_INHERITED_RIDGES_VERSION.equals(worldIdentity.model())
                        ? S2InheritedRelief.HostRelief.RESOLVED_RIDGES
                        : INHERITED_RANGE_RIDGES_VERSION.equals(worldIdentity.model())
                        ? S2InheritedRelief.HostRelief.RANGE_RIDGES
                        : hasInheritedAlpineRidges(worldIdentity.model()) ? S2InheritedRelief.HostRelief.LOCAL_RIDGES
                        : hasDissectedHost(worldIdentity.model()) ? S2InheritedRelief.HostRelief.DISSECTED
                        : S2InheritedRelief.HostRelief.BASELINE);
        this.lithologyField = new S2BedrockLithologyField(seed,fractureDamage);
        var stages = new ArrayList<GeoOperator>();
        boolean fractured = hasFractures(worldIdentity.model());
        stages.add(new InitialSubstrateOperator(this.inheritedRelief, this.lithologyField, fractured));
        // Downstream process controls may share upstream tiles, never their evolved macro patches.
        valleys = inheritedValleys!=null ? inheritedValleys : hasAntecedentValleys(worldIdentity.model())
                ? new AntecedentValleyOperator(inheritedRelief,lithologyField,worldIdentity) : null;
        if (valleys!=null) stages.add(valleys);
        if (includeCirques && hasCirques(worldIdentity.model())) {
            var cirques=new CirquePatchOperator(inheritedRelief,worldIdentity,lithologyField,valleys);
            stages.add(cirques);
            horns=new CirqueHornObservations(this,cirques);
        } else horns=null;
        stages.addAll(List.of(
                new HillslopeWeatheringCreepOperator(hasRetreat(worldIdentity.model())),
                new RockfallReleaseOperator()));
        if (includeSlabFailure) stages.add(new ShallowSlabFailureOperator(fractured));
        stages.add(new TalusRelaxationOperator());
        if (hasRetreat(worldIdentity.model()))
            stages.add(new RetreatGroundOperator(hasCirqueSnowRedistribution(worldIdentity.model()),
                    hasAspectMelt(worldIdentity.model())));
        stages.add(new CascadingExnerRunoffOperator());
        stages.add(new SeasonalSnowOperator(hasRidgeDrift(worldIdentity.model())));
        this.solver = new MacroPatchSolver(stages);
        int cpus = Math.max(4, Runtime.getRuntime().availableProcessors());
        int maxFlights = Math.max(64, cpus * 8);
        this.cache = new ByteBudgetSingleFlightCache<>(
                DEFAULT_CACHE_BUDGET_BYTES,
                maxFlights,
                false,
                FrozenMacroPatch::estimatedBytes);
        this.flightBackpressure = new Semaphore(maxFlights);
    }

    public static S2MacroPatchEngine createDefault(long seed) {
        S2WorldNbt.Identity defaultIdentity = S2WorldNbt.prepare(
                seed, VERSION, S2WorldNbt.generationIdentity(VERSION));
        return new S2MacroPatchEngine(seed, defaultIdentity);
    }

    public long seed() { return seed; }
    public S2WorldNbt.Identity worldIdentity() { return worldIdentity; }
    public S2InheritedRelief inheritedRelief() { return inheritedRelief; }
    public S2BedrockLithologyField lithologyField() { return lithologyField; }
    public MacroPatchSolver solver() { return solver; }
    public ByteBudgetSingleFlightCache.Metrics cacheMetrics() { return cache.metrics(); }

    public static int patchCoordFromBlock(int worldBlockCoord) {
        return Math.floorDiv(worldBlockCoord, FrozenMacroPatch.PATCH_METRES);
    }

    public FrozenMacroPatch macroPatch(int patchX, int patchZ) {
        PatchKey key = new PatchKey(patchX, patchZ);
        long gen = cache.generation();
        var ready = cache.getIfReady(key, gen);
        if (ready.isPresent()) {
            return ready.get();
        }
        PlanningCancellation.checkpoint();
        boolean acquired = false;
        try {
            flightBackpressure.acquire();
            acquired = true;
            return cache.get(key, () -> {
                GeoOperator.Context ctx = new GeoOperator.Context(
                        seed,
                        worldIdentity,
                        () -> Thread.currentThread().isInterrupted());
                return solver.solve(patchX, patchZ, ctx, inheritedRelief, lithologyField);
            });
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new CancellationException("Interrupted while awaiting MacroPatch slot");
        } finally {
            if (acquired) {
                flightBackpressure.release();
            }
        }
    }

    /** Non-blocking lookup returning the MacroPatch only if already hot in cache. */
    public java.util.Optional<FrozenMacroPatch> cachedMacroPatch(int patchX, int patchZ) {
        return cache.getIfReady(new PatchKey(patchX, patchZ), cache.generation());
    }

    /** Projects a single 1m world column (wx, wz) into monotonic multi-horizon geological strata. */
    public ColumnHorizons projectColumn(int wx, int wz) {
        int px = patchCoordFromBlock(wx);
        int pz = patchCoordFromBlock(wz);
        FrozenMacroPatch patch = macroPatch(px, pz);
        double exactInit1m = inheritedRelief.spectralSplitElevation1m(wx, wz);
        int gx = Math.floorDiv(wx, 4);
        int gz = Math.floorDiv(wz, 4);
        int nodeIdx = patch.nodeIndex(gx, gz);
        double approxBedY = exactInit1m - Math.max(0.0, patch.zInitial(nodeIdx) - patch.zBedrock(nodeIdx));
        var lith = lithologyField.sampleColumn(wx, wz, approxBedY);
        return patch.projectColumn(wx, wz, exactInit1m, lith.rock(), lith.axis());
    }

    /** Metre-column observation before rounding to the top rock block. */
    public double continuousBedrock(int wx, int wz) {
        return macroPatch(patchCoordFromBlock(wx), patchCoordFromBlock(wz))
                .continuousBedrock(wx, wz, inheritedRelief.spectralSplitElevation1m(wx, wz));
    }

    /**
     * High-throughput batch chunk projector for {@code G2a} ({@code fillFromNoise}):
     * fetches the single owning {@link FrozenMacroPatch} once and uses spectral-split
     * {@link S2InheritedRelief#fillChunkInitial1m(int, int, double[])} for all 256 columns!
     */
    public ColumnHorizons[] projectChunkColumns(int chunkX, int chunkZ) {
        int minWx = chunkX * 16;
        int minWz = chunkZ * 16;
        int px = Math.floorDiv(chunkX, 8);
        int pz = Math.floorDiv(chunkZ, 8);
        FrozenMacroPatch patch = macroPatch(px, pz);

        double[] init256 = new double[256];
        inheritedRelief.fillChunkInitial1m(chunkX, chunkZ, init256);

        ColumnHorizons[] out = new ColumnHorizons[256];
        for (int z = 0; z < 16; z++) {
            int wz = minWz + z;
            int row = z * 16;
            for (int x = 0; x < 16; x++) {
                int wx = minWx + x;
                double exactInit = init256[row + x];
                // Sample lithology at actual evolved bedrock elevation so incised canyons expose deeper strata!
                int gx = Math.floorDiv(wx, 4);
                int gz = Math.floorDiv(wz, 4);
                int nodeIdx = patch.nodeIndex(gx, gz);
                double approxBedY = exactInit - Math.max(0.0, patch.zInitial(nodeIdx) - patch.zBedrock(nodeIdx));
                var lith = lithologyField.sampleColumn(wx, wz, approxBedY);
                out[row + x] = patch.projectColumn(wx, wz, exactInit, lith.rock(), lith.axis());
            }
        }
        return out;
    }

    /** Produces a complete physical provenance explanation for teaching HUDs, probes, and tests. */
    public CellExplanation explainCell(int wx, int wz) {
        int px = patchCoordFromBlock(wx);
        int pz = patchCoordFromBlock(wz);
        FrozenMacroPatch patch = macroPatch(px, pz);

        int gx = Math.floorDiv(wx, 4);
        int gz = Math.floorDiv(wz, 4);
        int idx = patch.nodeIndex(gx, gz);

        double exactInit1m = inheritedRelief.spectralSplitElevation1m(wx, wz);
        double approxBedY = exactInit1m - Math.max(0.0, patch.zInitial(idx) - patch.zBedrock(idx));
        var lith = lithologyField.sampleColumn(wx, wz, approxBedY);
        ColumnHorizons horizons = patch.projectColumn(wx, wz, exactInit1m, lith.rock(), lith.axis());

        return new CellExplanation(
                wx,
                wz,
                px,
                pz,
                lith.rock(),
                lith.axis(),
                exactInit1m,
                approxBedY,
                patch.cutMassWasting(idx),
                patch.cutFluvial(idx),
                patch.hRegolith(idx),
                patch.hTalus(idx),
                patch.hGlacialTill(idx),
                patch.cirqueFloorElevation(idx),
                patch.cirqueThresholdElevation(idx),
                patch.cirqueWallAsymmetry(idx),
                patch.cirqueOpeningDrop(idx),
                patch.cirqueEccentricity(idx),
                patch.cirqueDepositMouth(idx),
                patch.hAlluvialGravel(idx),
                patch.hAlluvialSilt(idx),
                patch.qDischarge(idx),
                patch.wSnow(idx),
                patch.isSpillwayKeepout(gx, gz),
                horizons
        );
    }
}
