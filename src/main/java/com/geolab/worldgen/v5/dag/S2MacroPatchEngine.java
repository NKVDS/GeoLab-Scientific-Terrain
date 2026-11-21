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
    public static final String VERSION = "s2-cirque-horn-family-v20";
    public static final String RETREAT_VERSION = "s2-retreat-ground-v18";
    public static final String RIDGE_VERSION = "s2-ridge-snow-drift-v17";
    public static final String LEGACY_DAG_VERSION = "s2-layered-field-dag-v16";

    public static boolean supportsModel(String model) {
        return hasRidgeDrift(model) || LEGACY_DAG_VERSION.equals(model);
    }
    public static boolean hasRetreat(String model) { return VERSION.equals(model) || RETREAT_VERSION.equals(model); }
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
        this.seed = seed;
        this.worldIdentity = Objects.requireNonNull(worldIdentity, "worldIdentity");
        this.inheritedRelief = new S2InheritedRelief(
                seed,
                worldIdentity.regionalMinY(),
                worldIdentity.regionalMaxY(),
                worldIdentity.landformSkeleton());
        this.lithologyField = new S2BedrockLithologyField(seed);
        var stages = new ArrayList<GeoOperator>();
        stages.add(new InitialSubstrateOperator(this.inheritedRelief, this.lithologyField));
        if (VERSION.equals(worldIdentity.model())) {
            var cirques=new CirquePatchOperator(inheritedRelief,worldIdentity,lithologyField);
            stages.add(cirques);
            horns=new CirqueHornObservations(this,cirques);
        } else horns=null;
        stages.addAll(List.of(
                new HillslopeWeatheringCreepOperator(hasRetreat(worldIdentity.model())),
                new RockfallReleaseOperator(),
                new ShallowSlabFailureOperator(),
                new TalusRelaxationOperator()));
        if (hasRetreat(worldIdentity.model())) stages.add(new RetreatGroundOperator());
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
