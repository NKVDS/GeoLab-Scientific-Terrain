package com.geolab.worldgen.causal;

import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import com.geolab.worldgen.natural.ExactRational;
import com.geolab.worldgen.natural.SparseConservativeBasinPhaseFootprint;
import com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import java.math.BigInteger;
import java.util.HashSet;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** One source-owned joint program -> complete detached native section. Every
 * cell must be independently resolved before native storage is allocated.
 * Mixed cut cells, deposits and unsourced rock refuse the ENTIRE request.
 * No existing section/world can be supplied; this is never a terrain overlay. */
public final class CausalJointNativeSection {
    public static final String EXECUTOR = "joint-source-preflight-detached-native-section-v1";
    public static final String ORIENTATION = "visual-centre-normal-axis-quantization-v1";
    public static final String BATCH_EXECUTOR = "joint-column-reuse-fluid-air-ranges-uniform-storage-v2";
    public static final String SELECTED_EXECUTOR = "selected-stock-roof-exact-pure-range-detached-native-batch-v2";
    public static final String SELECTED_REFERENCE = "selected-stock-roof-whole-cell-detached-native-batch-v1";
    private CausalJointNativeSection() { }

    /** Candidate/component caps are per column stage; work covers ALL256
     * preparations,4096 source queries, state ownership and native writes. */
    public record Limits(int maximumCandidatesPerColumnStage, int maximumComponentsPerColumn,
                         int maximumDistinctStates, long maximumWork) {
        public Limits {
            if (maximumCandidatesPerColumnStage < 1 || maximumCandidatesPerColumnStage > 1_000_000
                    || maximumComponentsPerColumn < 1 || maximumComponentsPerColumn > 1_000_000
                    || maximumDistinctStates < 1 || maximumDistinctStates > 4096 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid joint native allowance");
        }
    }
    /** One outer allowance covers every current-owner query, retained state
     * plan and native write. The query allowance remains a per-call ceiling. */
    public record SelectedLimits(CausalConservativeJointColumnQuery.Limits query,
                                 int maximumDistinctStates, long maximumWork) {
        public SelectedLimits {
            Objects.requireNonNull(query);
            if (maximumDistinctStates < 1 || maximumDistinctStates > 4096 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid selected native allowance");
        }
    }
    public record Accounting(int rockBlocks, int waterBlocks, int airBlocks, int distinctStates,
                             double rawRockBulkCubicMetres, double rawWaterCubicMetres,
                             double rawAirCubicMetres, double nominalLocalRockSolidCubicMetres,
                             double nominalLocalRockMassKg) {
        public double rockQuantizationResidualCubicMetres() { return rockBlocks - rawRockBulkCubicMetres; }
        public double waterQuantizationResidualCubicMetres() { return waterBlocks - rawWaterCubicMetres; }
        public double airQuantizationResidualCubicMetres() { return airBlocks - rawAirCubicMetres; }
    }
    public record Outcome(Optional<Realization> realization, String reason, long workConsumed) {
        public Realization requireComplete() { return realization.orElseThrow(() -> new IllegalStateException("UNKNOWN joint native section: " + reason)); }
    }
    public record BatchOutcome(Optional<List<Realization>> realizations, String reason, long workConsumed) {
        public BatchOutcome { realizations = realizations.map(List::copyOf); }
        public List<Realization> requireComplete() { return realizations.orElseThrow(() -> new IllegalStateException("UNKNOWN joint native batch: " + reason)); }
    }
    public static final class Realization {
        private final LevelChunkSection section;
        private final String program, geometry, water, fingerprint, executionRecipe;
        private final int chunkX, sectionY, chunkZ;
        private final Accounting accounting;
        private Realization(LevelChunkSection section, CausalRockComponentCompiler.Program source,
                            int chunkX, int sectionY, int chunkZ, CausalDryNativeSection.Palette palette, Accounting accounting,
                            String executionRecipe) {
            this(section, source.fingerprint(), source.finalGeometryFingerprint(), source.finalWater().orElseThrow().fingerprint(),
                    chunkX, sectionY, chunkZ, palette, accounting, executionRecipe, EXECUTOR);
        }
        private Realization(LevelChunkSection section, String program, String geometry, String water,
                            int chunkX, int sectionY, int chunkZ, CausalDryNativeSection.Palette palette, Accounting accounting,
                            String executionRecipe, String resultExecutor) {
            this.section = section; this.program = program; this.geometry = geometry; this.water = water;
            this.chunkX = chunkX; this.sectionY = sectionY; this.chunkZ = chunkZ; this.accounting = accounting;
            this.executionRecipe = executionRecipe;
            fingerprint = GeologicalHistory.digest(resultExecutor, ORIENTATION, program, geometry, water,
                    Integer.toString(chunkX), Integer.toString(sectionY), Integer.toString(chunkZ), palette.name(), accounting.toString());
        }
        /** Fresh mutable native storage, exclusively caller-owned, NOT live-world storage. */
        public LevelChunkSection section() { return section; }
        public String programFingerprint() { return program; }
        public String finalGeometryFingerprint() { return geometry; }
        public String finalWaterFingerprint() { return water; }
        /** Source/executor identity, not a hash of later caller mutations. */
        public String fingerprint() { return fingerprint; }
        /** Diagnostic implementation identity; equivalent storage paths share the source/result fingerprint. */
        public String executionRecipe() { return executionRecipe; }
        public int chunkX() { return chunkX; }
        public int sectionY() { return sectionY; }
        public int chunkZ() { return chunkZ; }
        public Accounting accounting() { return accounting; }
        public boolean sameBedSolidWaterCompatibilityProved() { return true; }
        public boolean continuousOrientationPreserved() { return false; }
        public boolean wholeHistoryRockMassClosureProved() { return false; }
        public boolean fluidDynamicsVolumeConserved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    private static final class Halt extends RuntimeException {
        final String reason;
        Halt(String reason) { this.reason = reason; }
    }
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void add(long n) {
            PlanningCancellation.checkpoint();
            if (n < 0 || n > maximum - used) throw new Halt("WORK_EXHAUSTED");
            used += n;
        }
        long remaining() { if (used == maximum) throw new Halt("WORK_EXHAUSTED"); return maximum - used; }
    }
    public static Outcome realize(CausalRockComponentCompiler.Program source, int chunkX, int sectionY, int chunkZ,
                                  CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, Limits limits) {
        var result = realizeBatch(source, chunkX, new int[]{sectionY}, chunkZ, palette, factory, limits);
        return new Outcome(result.realizations().map(List::getFirst), result.reason(), result.workConsumed());
    }
    /** Transactional request-local batch, at most the512 distinct native
     * sections. Column preparation executes once, regardless of section count.
     * All sections preflight before ANY native storage is allocated. A late
     * unsupported section/budget/cancellation exposes NO partial result. */
    public static BatchOutcome realizeBatch(CausalRockComponentCompiler.Program source, int chunkX, int[] sectionYs, int chunkZ,
                                            CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, Limits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(sectionYs); Objects.requireNonNull(palette); Objects.requireNonNull(factory); Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        if (sectionYs.length < 1 || sectionYs.length > TallWorldSpec.HEIGHT / 16)
            throw new IllegalArgumentException("Native batch requires1..512 distinct sections");
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        Math.addExact(minX, 16); Math.addExact(minZ, 16);
        if (source.finalWater().isEmpty()) return new BatchOutcome(Optional.empty(), "WATER_CAPABILITY_UNAVAILABLE", 0);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1L + sectionYs.length);
            int[] requested = sectionYs.clone(); var seen = new boolean[TallWorldSpec.HEIGHT / 16];
            for (int sectionY : requested) {
                work.add(1); long low = (long) sectionY * 16;
                if (low < TallWorldSpec.MIN_Y || low + 16 > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                    throw new IllegalArgumentException("Joint native section exceeds supported envelope");
                int index = sectionY - Math.floorDiv(TallWorldSpec.MIN_Y, 16);
                if (seen[index]) throw new IllegalArgumentException("Duplicate native section in batch");
                seen[index] = true;
            }
            work.add(256L + requested.length);
            var preflights = new Preflight[requested.length];
            for (int i = 0; i < requested.length; i++) preflights[i] = new Preflight(requested[i], limits.maximumDistinctStates());
            for (int column = 0; column < 256; column++) {
                work.add(1);
                var prepared = source.jointColumn(minX + column % 16, minZ + column / 16,
                        new CausalJointColumnQuery.Limits(limits.maximumCandidatesPerColumnStage(), limits.maximumComponentsPerColumn(), work.remaining()));
                work.add(prepared.workConsumed());
                if (prepared.plan().isEmpty()) throw new Halt("COLUMN_" + prepared.reason());
                var plan = prepared.requireComplete();
                for (var preflight : preflights) {
                    int y = preflight.sectionY * 16, high = y + 16;
                    while (y < high) {
                        var range = plan.fluidAirRange(y, high, work.remaining()); work.add(range.workConsumed());
                        if (range.range().isPresent()) {
                            var pure = range.range().orElseThrow();
                            var state = pure.materialResolution() == CausalJointColumnQuery.MaterialResolution.AIR
                                    ? Blocks.AIR.defaultBlockState() : Blocks.WATER.defaultBlockState();
                            validateState(state, pure.materialResolution());
                            // Preserve the reference's column/Y FP addition order,
                            // not multiplication by range length or normalization.
                            for (; y < pure.maxYExclusive(); y++)
                                preflight.add(column, y, pure.materialResolution(), state, pure.firstCube(), null, work);
                        } else {
                            if (!range.reason().equals("NO_PURE_FLUID_AIR_RANGE")) throw new Halt("RANGE_" + range.reason());
                            var observed = plan.cell(y, work.remaining()); work.add(observed.workConsumed());
                            if (observed.cell().isEmpty()) throw new Halt("CELL_" + observed.reason());
                            var cell = observed.requireComplete();
                            if (!cell.unresolvedObligations().isEmpty()) throw new Halt("UNRESOLVED_" + cell.unresolvedObligations());
                            BlockState state;
                            switch (cell.materialResolution()) {
                                case AIR -> state = Blocks.AIR.defaultBlockState();
                                case WATER -> state = Blocks.WATER.defaultBlockState();
                                case INTACT_ROCK -> {
                                    var material = cell.intactRock().orElseThrow().properties().referenceMaterial();
                                    if (palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS && ScientificRockType.forLithology(material.lithology()).isEmpty())
                                        throw new Halt("DEDICATED_ROCK_UNAVAILABLE");
                                    state = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS ? DedicatedRockBlockStates.state(material) : NativeRockBlockStates.state(material);
                                }
                                case UNRESOLVED -> throw new Halt("MATERIAL_UNRESOLVED");
                                default -> throw new IllegalStateException("Unsupported joint material");
                            }
                            validateState(state, cell.materialResolution());
                            preflight.add(column, y++, cell.materialResolution(), state, cell.phases(), cell.intactRock().orElse(null), work);
                        }
                    }
                }
            }
            var results = writePreflights(preflights, source.fingerprint(), source.finalGeometryFingerprint(),
                    source.finalWater().orElseThrow().fingerprint(), chunkX, chunkZ, palette, factory, work, BATCH_EXECUTOR, EXECUTOR);
            PlanningCancellation.checkpoint(); return new BatchOutcome(Optional.of(results), "NONE", work.used);
        } catch (Halt halted) { return new BatchOutcome(Optional.empty(), halted.reason, work.used); }
    }
    /** Current capability-selected stock roof, not the legacy projected-strata
     * owner. Unresolved mixed cells withhold the ENTIRE batch; no old owner,
     * centre sample, default rock or independent water layer is substituted. */
    public static BatchOutcome realizeBatch(CausalJointCapabilityCompiler.Program source, int chunkX, int[] sectionYs, int chunkZ,
                                            CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, SelectedLimits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(sectionYs); Objects.requireNonNull(palette);
        Objects.requireNonNull(factory); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (sectionYs.length < 1 || sectionYs.length > TallWorldSpec.HEIGHT / 16)
            throw new IllegalArgumentException("Native batch requires1..512 distinct sections");
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        Math.addExact(minX, 16); Math.addExact(minZ, 16);
        if (source.finiteWater().isEmpty()) return new BatchOutcome(Optional.empty(), "WATER_CAPABILITY_UNAVAILABLE", 0);
        if (source.intactRock().isEmpty()) return new BatchOutcome(Optional.empty(), "INTACT_ROCK_CAPABILITY_UNAVAILABLE", 0);
        if (source.requireWater().source() != source.surface()) return new BatchOutcome(Optional.empty(), "SOURCE_MISMATCH", 0);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1L + sectionYs.length);
            int[] requested = sectionYs.clone(); var seen = new boolean[TallWorldSpec.HEIGHT / 16];
            for (int sectionY : requested) {
                work.add(1); long low = (long) sectionY * 16;
                if (low < TallWorldSpec.MIN_Y || low + 16 > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                    throw new IllegalArgumentException("Selected native section exceeds supported envelope");
                int index = sectionY - Math.floorDiv(TallWorldSpec.MIN_Y, 16);
                if (seen[index]) throw new IllegalArgumentException("Duplicate native section in batch");
                seen[index] = true;
            }
            var q = limits.query().cells();
            work.add(256L + requested.length);
            var preflights = new Preflight[requested.length];
            for (int i = 0; i < requested.length; i++) preflights[i] = new Preflight(requested[i], limits.maximumDistinctStates());
            for (int column = 0; column < 256; column++) {
                work.add(1); int x = minX + column % 16, z = minZ + column / 16;
                var prepared = source.surface().prepareDemandSourceFootprint(x, z, x + 1d, z + 1d,
                        new SparseSpatialSedimentStratigraphy.QueryLimits(q.maximumCandidatesPerStage(), q.maximumLayers(), q.maximumEntries(),
                                Math.min(q.maximumWork(), work.remaining())), q.policy());
                work.add(prepared.workConsumed());
                if (prepared.footprint().isEmpty()) throw new Halt("FOOTPRINT_" + prepared.reason());
                var w = limits.query().water();
                var bound = source.requireWater().bindFootprint(prepared.requireComplete(), new SparseConservativeBasinPhaseFootprint.Limits(
                        w.maximumBasins(), w.maximumFaces(), w.maximumPools(), Math.min(w.maximumWork(), work.remaining())));
                work.add(bound.workConsumed());
                if (bound.bound().isEmpty()) throw new Halt("WATER_BIND_" + bound.reason());
                var query = new SelectedColumn(source, bound.requireComplete(), x, z, column, palette, q, work);
                for (var preflight : preflights) query.fill(preflight, preflight.sectionY * 16, preflight.sectionY * 16 + 16);
            }
            var results = writePreflights(preflights, source.fingerprint(), source.surface().fingerprint(), source.requireWater().fingerprint(),
                    chunkX, chunkZ, palette, factory, work, SELECTED_EXECUTOR, SELECTED_EXECUTOR);
            PlanningCancellation.checkpoint(); return new BatchOutcome(Optional.of(results), "NONE", work.used);
        } catch (Halt halted) { return new BatchOutcome(Optional.empty(), halted.reason, work.used); }
    }
    /** A nonnegative phase fills an entire slab iff its exact measure equals
     * the slab volume. Otherwise bisect to unit cells; no sampling, tolerance
     * widening or source integration is needed for PROVED zero sediment. */
    private static final class SelectedColumn {
        final CausalJointCapabilityCompiler.Program source;
        final SparseConservativeBasinPhaseFootprint.Bound bound;
        final int x, z, column;
        final CausalDryNativeSection.Palette palette;
        final CausalSpatialJointColumnQuery.Limits limits;
        final Work work;
        CausalRockEvolutionCompiler.RockColumn rock;
        SelectedColumn(CausalJointCapabilityCompiler.Program source, SparseConservativeBasinPhaseFootprint.Bound bound,
                       int x, int z, int column, CausalDryNativeSection.Palette palette, CausalSpatialJointColumnQuery.Limits limits, Work work) {
            this.source = source; this.bound = bound; this.x = x; this.z = z; this.column = column;
            this.palette = palette; this.limits = limits; this.work = work;
        }
        void fill(Preflight target, int low, int high) {
            work.add(1);
            if (high - low > limits.maximumCells()) { split(target, low, high); return; }
            var result = bound.measureGeometry(List.of(new SparseConservativeSedimentStratigraphy.Slab(low, high)), 1,
                    Math.min(limits.maximumWork(), work.remaining()));
            work.add(result.workConsumed());
            if (result.batch().isEmpty()) throw new Halt("RANGE_" + result.reason());
            var phase = result.requireComplete().slices().getFirst(); var geometry = phase.geometry();
            var volume = new ExactRational(BigInteger.valueOf(high - low), BigInteger.ONE);
            if (!geometry.totalM3().equals(volume)) throw new Halt("RANGE_GEOMETRY_MISMATCH");
            CausalJointColumnQuery.MaterialResolution material;
            if (geometry.substrateBulkM3().equals(volume)) material = CausalJointColumnQuery.MaterialResolution.INTACT_ROCK;
            else if (phase.open().lowerWaterM3().equals(volume)) material = CausalJointColumnQuery.MaterialResolution.WATER;
            else if (phase.open().lowerAirM3().equals(volume)) material = CausalJointColumnQuery.MaterialResolution.AIR;
            else {
                if (high - low == 1 || geometry.sedimentBulkM3().equals(volume)) throw new Halt("UNRESOLVED_MIXED_OR_SEDIMENT_RANGE");
                split(target, low, high); return;
            }
            if (!geometry.sedimentBulkM3().isZero()) throw new Halt("RANGE_SOURCE_GEOMETRY_MISMATCH");
            if (material == CausalJointColumnQuery.MaterialResolution.INTACT_ROCK && rock == null) {
                var compiled = source.requireIntactRock().column(x, z,
                        new CausalRockEvolutionCompiler.CubeLimits(limits.maximumCandidatesPerStage(), Math.min(limits.maximumWork(), work.remaining())));
                work.add(compiled.workConsumed());
                if (compiled.column().isEmpty()) throw new Halt("ROCK_COLUMN_" + compiled.reason());
                rock = compiled.requireComplete();
            }
            for (int y = low; y < high; y++) {
                CausalRockEvolutionCompiler.RockCube cube = null; BlockState state;
                if (material == CausalJointColumnQuery.MaterialResolution.INTACT_ROCK) {
                    var resolved = rock.cube(y, Math.min(limits.maximumWork(), work.remaining())); work.add(resolved.workConsumed());
                    if (resolved.cube().isEmpty()) throw new Halt("ROCK_CELL_" + resolved.reason());
                    cube = resolved.requireComplete(); var reference = cube.properties().referenceMaterial();
                    if (palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS && ScientificRockType.forLithology(reference.lithology()).isEmpty())
                        throw new Halt("DEDICATED_ROCK_UNAVAILABLE");
                    state = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                            ? DedicatedRockBlockStates.state(reference) : NativeRockBlockStates.state(reference);
                } else state = material == CausalJointColumnQuery.MaterialResolution.WATER ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState();
                validateState(state, material); target.addWhole(column, y, material, state, cube, work);
            }
        }
        void split(Preflight target, int low, int high) {
            int middle = low + (high - low) / 2;
            fill(target, low, middle); fill(target, middle, high);
        }
    }
    /** Independent original current-owner per-cell source integration for
     * differential and cost controls, never a production fallback. */
    public static BatchOutcome realizeSelectedPerCellReference(CausalJointCapabilityCompiler.Program source, int chunkX, int[] sectionYs, int chunkZ,
                                            CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, SelectedLimits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(sectionYs); Objects.requireNonNull(palette);
        Objects.requireNonNull(factory); Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (sectionYs.length < 1 || sectionYs.length > TallWorldSpec.HEIGHT / 16)
            throw new IllegalArgumentException("Native batch requires1..512 distinct sections");
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        Math.addExact(minX, 16); Math.addExact(minZ, 16);
        if (source.finiteWater().isEmpty()) return new BatchOutcome(Optional.empty(), "WATER_CAPABILITY_UNAVAILABLE", 0);
        if (source.intactRock().isEmpty()) return new BatchOutcome(Optional.empty(), "INTACT_ROCK_CAPABILITY_UNAVAILABLE", 0);
        var work = new Work(limits.maximumWork());
        try {
            work.add(1L + sectionYs.length);
            int[] requested = sectionYs.clone(); var seen = new boolean[TallWorldSpec.HEIGHT / 16];
            for (int sectionY : requested) {
                work.add(1); long low = (long) sectionY * 16;
                if (low < TallWorldSpec.MIN_Y || low + 16 > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
                    throw new IllegalArgumentException("Selected native section exceeds supported envelope");
                int index = sectionY - Math.floorDiv(TallWorldSpec.MIN_Y, 16);
                if (seen[index]) throw new IllegalArgumentException("Duplicate native section in batch");
                seen[index] = true;
            }
            var q = limits.query().cells();
            work.add(256L + requested.length + 16L * requested.length);
            var heights = new ArrayList<Integer>(16 * requested.length);
            var preflights = new Preflight[requested.length];
            for (int i = 0; i < requested.length; i++) {
                preflights[i] = new Preflight(requested[i], limits.maximumDistinctStates());
                for (int dy = 0; dy < 16; dy++) heights.add(requested[i] * 16 + dy);
            }
            for (int column = 0; column < 256; column++) {
                work.add(1);
                // The existing cell API caps one observation at1024 heights.
                // Split only the demand, not the model, total allowance or
                // final all-or-none native publication boundary.
                for (int first = 0; first < heights.size(); first += q.maximumCells()) {
                    int last = Math.min(heights.size(), first + q.maximumCells());
                    work.add(1);
                    var bounded = new CausalSpatialJointColumnQuery.Limits(q.maximumCells(), q.maximumCandidatesPerStage(),
                            q.maximumComponents(), q.maximumLayers(), q.maximumEntries(), q.policy(),
                            Math.min(q.maximumWork(), work.remaining()));
                    var observed = source.conservativeJointCells(minX + column % 16, minZ + column / 16,
                            heights.subList(first, last), new CausalConservativeJointColumnQuery.Limits(bounded, limits.query().water()));
                    work.add(observed.workConsumed());
                    if (observed.batch().isEmpty()) throw new Halt("SELECTED_CELLS_" + observed.reason());
                    var cells = observed.requireComplete().cells();
                    if (cells.size() != last - first) throw new IllegalStateException("Selected native cell count mismatch");
                    for (int i = 0; i < cells.size(); i++) {
                        var cell = cells.get(i); int demand = first + i;
                        if (cell.y() != heights.get(demand)) throw new IllegalStateException("Selected native cell order mismatch");
                        if (!cell.unresolvedObligations().isEmpty()) throw new Halt("UNRESOLVED_" + cell.unresolvedObligations());
                        var material = cell.materialResolution(); BlockState state;
                        switch (material) {
                            case AIR -> state = Blocks.AIR.defaultBlockState();
                            case WATER -> state = Blocks.WATER.defaultBlockState();
                            case INTACT_ROCK -> {
                                var rock = cell.intactRock().orElseThrow().properties().referenceMaterial();
                                if (palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS && ScientificRockType.forLithology(rock.lithology()).isEmpty())
                                    throw new Halt("DEDICATED_ROCK_UNAVAILABLE");
                                state = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS ? DedicatedRockBlockStates.state(rock) : NativeRockBlockStates.state(rock);
                            }
                            case UNRESOLVED -> throw new Halt("MATERIAL_UNRESOLVED");
                            default -> throw new IllegalStateException("Unsupported selected material");
                        }
                        validateState(state, material);
                        preflights[demand / 16].addWhole(column, cell.y(), material, state, cell.intactRock().orElse(null), work);
                    }
                }
            }
            var results = writePreflights(preflights, source.fingerprint(), source.surface().fingerprint(), source.requireWater().fingerprint(),
                    chunkX, chunkZ, palette, factory, work, SELECTED_REFERENCE, SELECTED_EXECUTOR);
            PlanningCancellation.checkpoint(); return new BatchOutcome(Optional.of(results), "NONE", work.used);
        } catch (Halt halted) { return new BatchOutcome(Optional.empty(), halted.reason, work.used); }
    }
    private static List<Realization> writePreflights(Preflight[] preflights, String program, String geometry, String water,
            int chunkX, int chunkZ, CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, Work work,
            String executionRecipe, String resultExecutor) {
        // Admit ALL native writes/result ownership before the first mutable allocation.
        for (var preflight : preflights) work.add((preflight.states == null ? 2L : 4097L) + preflight.distinct.size());
        work.add(1L + preflights.length);
        var results = new ArrayList<Realization>(preflights.length);
        for (var preflight : preflights) {
            if (preflight.rock + preflight.water + preflight.air != 4096)
                throw new IllegalStateException("Incomplete native preflight");
            PlanningCancellation.checkpoint(); LevelChunkSection section;
            if (preflight.states == null) section = uniformSection(preflight.first, factory);
            else {
                section = new LevelChunkSection(factory); section.acquire();
                try {
                    for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                        PlanningCancellation.checkpoint(); var state = preflight.states[(y * 16 + z) * 16 + x];
                        if (!state.isEmpty()) section.setBlockState(x, y, z, state, false);
                    }
                } finally { section.release(); }
            }
            if (section.hasOnlyAir() != (preflight.air == 4096) || section.hasFluid() != (preflight.water > 0) || section.isRandomlyTicking())
                throw new IllegalStateException("Native joint batch counters disagree with preflight");
            results.add(new Realization(section, program, geometry, water, chunkX, preflight.sectionY, chunkZ, palette,
                    preflight.accounting(), executionRecipe, resultExecutor));
        }
        return results;
    }
    /** Only called after all4096 states were resolved and proved identical. */
    private static LevelChunkSection uniformSection(BlockState state, PalettedContainerFactory factory) {
        PlanningCancellation.checkpoint(); var section = new LevelChunkSection(factory);
        if (!state.isEmpty()) {
            section.acquire();
            try {
                @SuppressWarnings("unchecked")
                var access = (ScientificUniformPaletteAccess<BlockState>) (Object) section.getStates();
                access.geolab$fillUniformUnchecked(state);
                section.recalcBlockCounts();
                PlanningCancellation.checkpoint();
            } finally { section.release(); }
        }
        PlanningCancellation.checkpoint(); return section;
    }
    private static final class Preflight {
        final int sectionY, maximumStates;
        BlockState first;
        BlockState[] states;
        final HashSet<BlockState> distinct = new HashSet<>();
        int rock, water, air;
        double rockBulk, waterBulk, airBulk, rockSolid, rockMass;
        Preflight(int sectionY, int maximumStates) { this.sectionY = sectionY; this.maximumStates = maximumStates; }
        void addWhole(int column, int y, CausalJointColumnQuery.MaterialResolution material, BlockState state,
                      CausalRockEvolutionCompiler.RockCube source, Work work) {
            addState(column, y, material, state, source, work);
            // No rational-to-double conversion or centre quantization: these
            // cells were proved wholly occupied by exactly ONE phase.
            switch (material) {
                case INTACT_ROCK -> rockBulk += 1;
                case WATER -> waterBulk += 1;
                case AIR -> airBulk += 1;
                default -> throw new IllegalStateException("Unresolved whole-cell measure");
            }
        }
        void add(int column, int y, CausalJointColumnQuery.MaterialResolution material, BlockState state,
                 com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan.Cube phases,
                 CausalRockEvolutionCompiler.RockCube source, Work work) {
            addState(column, y, material, state, source, work);
            rockBulk += phases.rockBulkCubicMetres(); waterBulk += phases.waterCubicMetres(); airBulk += phases.airCubicMetres();
        }
        private void addState(int column, int y, CausalJointColumnQuery.MaterialResolution material, BlockState state,
                              CausalRockEvolutionCompiler.RockCube source, Work work) {
            work.add(1);
            if (!distinct.contains(state)) {
                if (distinct.size() == maximumStates) throw new Halt("STATE_LIMIT");
                distinct.add(state);
            }
            if (first == null) first = state;
            else if (states == null && state != first) {
                work.add(4096);
                states = new BlockState[4096]; Arrays.fill(states, first);
            }
            switch (material) {
                case INTACT_ROCK -> { rock++; rockSolid += Objects.requireNonNull(source).solidCubicMetres(); rockMass += source.massKg(); }
                case WATER -> water++;
                case AIR -> air++;
                default -> throw new IllegalStateException("Unresolved preflight state");
            }
            if (states != null) states[((y - sectionY * 16) * 16 + column / 16) * 16 + column % 16] = state;
        }
        Accounting accounting() { return new Accounting(rock, water, air, distinct.size(), rockBulk, waterBulk, airBulk, rockSolid, rockMass); }
    }
    /** Deliberately independent original per-cell/preparation reference for
     * QA differential/cost controls, not a runtime performance switch. */
    public static Outcome realizePerCellReference(CausalRockComponentCompiler.Program source, int chunkX, int sectionY, int chunkZ,
                                  CausalDryNativeSection.Palette palette, PalettedContainerFactory factory, Limits limits) {
        Objects.requireNonNull(source); Objects.requireNonNull(palette); Objects.requireNonNull(factory); Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
        Math.addExact(minX, 16); Math.addExact(minZ, 16);
        long low = (long) sectionY * 16;
        if (low < TallWorldSpec.MIN_Y || low + 16 > TallWorldSpec.MIN_Y + TallWorldSpec.HEIGHT)
            throw new IllegalArgumentException("Joint native section exceeds supported envelope");
        if (source.finalWater().isEmpty()) return new Outcome(Optional.empty(), "WATER_CAPABILITY_UNAVAILABLE", 0);
        var work = new Work(limits.maximumWork());
        try {
            work.add(4097);
            var states = new BlockState[4096]; var distinct = new HashSet<BlockState>();
            int rockBlocks = 0, waterBlocks = 0, airBlocks = 0;
            double rockBulk = 0, waterBulk = 0, airBulk = 0, rockSolid = 0, rockMass = 0;
            for (int column = 0; column < 256; column++) {
                work.add(1);
                var prepared = source.jointColumn(minX + column % 16, minZ + column / 16,
                        new CausalJointColumnQuery.Limits(limits.maximumCandidatesPerColumnStage(), limits.maximumComponentsPerColumn(), work.remaining()));
                work.add(prepared.workConsumed());
                if (prepared.plan().isEmpty()) throw new Halt("COLUMN_" + prepared.reason());
                var plan = prepared.requireComplete();
                for (int y = 0; y < 16; y++) {
                    var observed = plan.cell((int) low + y, work.remaining()); work.add(observed.workConsumed());
                    if (observed.cell().isEmpty()) throw new Halt("CELL_" + observed.reason());
                    var cell = observed.requireComplete();
                    if (!cell.unresolvedObligations().isEmpty()) throw new Halt("UNRESOLVED_" + cell.unresolvedObligations());
                    BlockState state;
                    switch (cell.materialResolution()) {
                        case AIR -> { state = Blocks.AIR.defaultBlockState(); airBlocks++; }
                        case WATER -> { state = Blocks.WATER.defaultBlockState(); waterBlocks++; }
                        case INTACT_ROCK -> {
                            var rock = cell.intactRock().orElseThrow(); var material = rock.properties().referenceMaterial();
                            if (palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS && ScientificRockType.forLithology(material.lithology()).isEmpty())
                                throw new Halt("DEDICATED_ROCK_UNAVAILABLE");
                            state = palette == CausalDryNativeSection.Palette.DEDICATED_ROCKS
                                    ? DedicatedRockBlockStates.state(material) : NativeRockBlockStates.state(material);
                            rockBlocks++; rockSolid += rock.solidCubicMetres(); rockMass += rock.massKg();
                        }
                        case UNRESOLVED -> throw new Halt("MATERIAL_UNRESOLVED");
                        default -> throw new IllegalStateException("Unsupported joint material");
                    }
                    validateState(state, cell.materialResolution());
                    if (!distinct.contains(state)) {
                        if (distinct.size() == limits.maximumDistinctStates()) throw new Halt("STATE_LIMIT");
                        distinct.add(state);
                    }
                    rockBulk += cell.phases().rockBulkCubicMetres(); waterBulk += cell.phases().waterCubicMetres(); airBulk += cell.phases().airCubicMetres();
                    work.add(1); states[(y * 16 + column / 16) * 16 + column % 16] = state;
                }
            }
            // Reserve ALL writes/final ownership before allocating mutable storage.
            work.add(4097L + distinct.size());
            var section = new LevelChunkSection(factory);
            section.acquire();
            try {
                for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    PlanningCancellation.checkpoint(); var state = states[(y * 16 + z) * 16 + x];
                    if (!state.isEmpty()) section.setBlockState(x, y, z, state, false);
                }
            } finally { section.release(); }
            if (section.hasOnlyAir() != (airBlocks == 4096) || section.hasFluid() != (waterBlocks > 0) || section.isRandomlyTicking())
                throw new IllegalStateException("Native joint counters disagree with complete preflight");
            var accounting = new Accounting(rockBlocks, waterBlocks, airBlocks, distinct.size(), rockBulk, waterBulk, airBulk, rockSolid, rockMass);
            var result = new Realization(section, source, chunkX, sectionY, chunkZ, palette, accounting, EXECUTOR);
            PlanningCancellation.checkpoint(); return new Outcome(Optional.of(result), "NONE", work.used);
        } catch (Halt halted) { return new Outcome(Optional.empty(), halted.reason, work.used); }
    }
    private static void validateState(BlockState state, CausalJointColumnQuery.MaterialResolution material) {
        if (state.hasBlockEntity() || state.isRandomlyTicking()) throw new Halt("STATE_SEMANTICS_UNSUPPORTED");
        boolean air = material == CausalJointColumnQuery.MaterialResolution.AIR, water = material == CausalJointColumnQuery.MaterialResolution.WATER;
        if (state.isEmpty() != air || state.getFluidState().isEmpty() == water
                || water && (!state.getFluidState().isSource() || state.getFluidState().getAmount() != 8)
                || material == CausalJointColumnQuery.MaterialResolution.INTACT_ROCK && !state.blocksMotion())
            throw new Halt("STATE_PHASE_MISMATCH");
    }
}
