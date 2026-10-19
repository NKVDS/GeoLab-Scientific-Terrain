package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.ResolvedRecipe;
import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalCubeMaterialQuery;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterialQueryProgram;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRockModel;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseSedimentSourcePartition;
import com.geolab.worldgen.natural.SparseSedimentStockProjection;
import com.geolab.worldgen.natural.SparseConservativeSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** QA physical manifest -> supported geological component -> detached views.
 * Support requests seed physical closure, never act as observation-dependent
 * recipes or certify a natural divide. Overlapping closures must not be
 * published/composed independently; general canonical closure discovery is
 * still required. No cache, worker, world route or publication authority. */
public final class CausalRockComponentCompiler {
    public static final String MODEL = "causal-shared-geological-component-v1";
    public static final String STRATIFIED_MODEL = "causal-shared-surface-stratified-component-v1";
    public static final String SPATIAL_STRATIFIED_MODEL = "causal-shared-pl-sediment-wedges-component-v1";
    public static final String SPATIAL_STOCK_MODEL = "causal-shared-pl-sediment-stock-wedges-component-v1";
    public static final String PRIMAL_STOCK_MODEL = "causal-shared-primal-routing-stock-wedges-component-v1";
    public static final String CONSERVATIVE_WATER_MODEL = "causal-shared-primal-conservative-stock-water-component-v1";
    public static final String EXECUTOR = "causal-component-query-compiler-v1";
    public static final String EVIDENCE = "causal-supported-component-closure-v1";
    private CausalRockComponentCompiler() { }

    /** All physical inputs, no output/request/window coordinates. A missing
     * final-water capability skips that solver, not historical runoff/erosion. */
    public record Manifest(CausalDryProgram geology, String epoch, long approvalEpoch,
                           double minimumSourcedY, CausalRockEvolutionCompiler.Forcing forcing,
                           SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                           int maximumSegments, SparseRockProvenance.Limits particleLimits,
                           Optional<SparseFinalHydrology.Limits> finalWater, long maximumCombinedWork) {
        public Manifest {
            Objects.requireNonNull(geology); Objects.requireNonNull(epoch); Objects.requireNonNull(forcing);
            Objects.requireNonNull(evolution); Objects.requireNonNull(parentLimits); Objects.requireNonNull(particleLimits);
            finalWater = Objects.requireNonNull(finalWater);
            if (epoch.isBlank() || approvalEpoch < 0 || !Double.isFinite(minimumSourcedY) || minimumSourcedY < -1_000_000
                    || minimumSourcedY >= geology.minimumSurface() || maximumSegments < 1 || maximumSegments > 1_000_000
                    || maximumCombinedWork < 1)
                throw new IllegalArgumentException("Invalid shared physical manifest");
        }
        public static Manifest from(CausalRockEvolutionCompiler.Declaration d, Optional<SparseFinalHydrology.Limits> finalWater) {
            Objects.requireNonNull(d);
            return new Manifest(d.geology(), d.epoch(), d.approvalEpoch(), d.minimumSourcedY(), d.forcing(), d.evolution(),
                    d.parentLimits(), d.maximumSegments(), d.particleLimits(), finalWater, d.maximumCombinedWork());
        }
        private CausalRockEvolutionCompiler.Declaration request(StagedMetrePatch.Bounds supportRequest) {
            return new CausalRockEvolutionCompiler.Declaration(geology, epoch, approvalEpoch, supportRequest, minimumSourcedY,
                    forcing, evolution, parentLimits, maximumSegments, particleLimits, maximumCombinedWork);
        }
        public ResolvedRecipe recipe(String exteriorFingerprint) {
            if (exteriorFingerprint == null || exteriorFingerprint.isBlank()) throw new IllegalArgumentException("Missing physical exterior producer");
            var base = geology.approval().recipe(); var modules = new TreeMap<>(base.modules());
            modules.put("continuous-rock-source", GeologicalContinuousProfile.VERSION);
            modules.put("nodal-geological-prisms", SparseRockModel.VERSION);
            modules.put("finite-stream-power-proxy", SparseLandscapeEvolution.VERSION);
            modules.put("source-particles", SparseRockProvenance.VERSION);
            modules.put("metered-reconstruction", SparseHistoryReconstruction.METERED_PREPARATION_VERSION);
            modules.put("evolved-rock-material-query", CausalRockEvolutionCompiler.ROCK_QUERY_VERSION + "/" + GeologicalMaterialQueryProgram.VERSION);
            modules.put("final-sediment-source-query", SparseFinalSedimentQuery.VERSION);
            modules.put("executed-sediment-packing", SparseFinalSedimentQuery.PACKING_VERSION);
            modules.put("whole-cube-source-properties", GeologicalCubeMaterialQuery.VERSION);
            modules.put("compiled-rock-column-envelope", CausalRockEvolutionCompiler.ROCK_COLUMN_VERSION);
            modules.put("component-queries", EXECUTOR);
            if (finalWater.isPresent()) {
                modules.put("standing-water", SparseFinalHydrology.VERSION);
                modules.put("joint-phase-source-query", CausalJointColumnQuery.VERSION);
            }
            var inputs = new TreeMap<String, String>();
            inputs.put("geology", geology.fingerprint()); inputs.put("epoch", epoch);
            inputs.put("approval-epoch", Long.toString(approvalEpoch));
            inputs.put("minimum-sourced-y", Double.toString(minimumSourcedY)); inputs.put("forcing", forcing.toString());
            inputs.put("evolution", evolution.fingerprint()); inputs.put("parent-limits", parentLimits.toString());
            inputs.put("maximum-segments", Integer.toString(maximumSegments)); inputs.put("particle-limits", particleLimits.toString());
            inputs.put("final-water", finalWater.map(Object::toString).orElse("UNAVAILABLE"));
            inputs.put("combined-work", Long.toString(maximumCombinedWork)); inputs.put("exterior", exteriorFingerprint);
            return ResolvedRecipe.resolve(base.scope(), base.seed(), MODEL, "qa-only/" + EXECUTOR, modules, inputs);
        }
        public ResolvedRecipe surfaceStratifiedRecipe(String exteriorFingerprint, SparseSedimentStratigraphy.Limits limits) {
            Objects.requireNonNull(limits);
            var original = recipe(exteriorFingerprint); var modules = new TreeMap<>(original.modules());
            modules.put("source-particles", SparseSedimentStratigraphy.MODEL);
            modules.put("nodal-sediment-stratigraphy", SparseSedimentStratigraphy.EXECUTOR);
            var inputs = new TreeMap<>(original.options()); inputs.remove("particle-limits"); inputs.put("stratigraphy-limits", limits.toString());
            return ResolvedRecipe.resolve(original.scope(), original.seed(), STRATIFIED_MODEL, "qa-only/" + EXECUTOR, modules, inputs);
        }
        public ResolvedRecipe spatialStratifiedRecipe(String exteriorFingerprint, SparseSedimentStratigraphy.Limits limits,
                                                     SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
            Objects.requireNonNull(spatialLimits); var original = surfaceStratifiedRecipe(exteriorFingerprint, limits);
            var modules = new TreeMap<>(original.modules()); var inputs = new TreeMap<>(original.options());
            modules.put("spatial-sediment-stratigraphy", SparseSpatialSedimentStratigraphy.MODEL + "/" + SparseSpatialSedimentStratigraphy.EXECUTOR);
            inputs.put("spatial-stratigraphy-limits", spatialLimits.toString());
            return ResolvedRecipe.resolve(original.scope(), original.seed(), SPATIAL_STRATIFIED_MODEL, "qa-only/" + EXECUTOR, modules, inputs);
        }
        public ResolvedRecipe spatialStockRecipe(String exteriorFingerprint, SparseSedimentStratigraphy.Limits limits,
                                                 SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
            var original = spatialStratifiedRecipe(exteriorFingerprint, limits, spatialLimits);
            var modules = new TreeMap<>(original.modules());
            modules.remove("nodal-sediment-stratigraphy");
            modules.put("sediment-stock-trace", SparseSedimentStratigraphy.STOCK_EXECUTOR);
            modules.put("spatial-sediment-stratigraphy", SparseSpatialSedimentStratigraphy.MODEL + "/" + SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR);
            return ResolvedRecipe.resolve(original.scope(), original.seed(), SPATIAL_STOCK_MODEL, "qa-only/" + EXECUTOR, modules, original.options());
        }
        public ResolvedRecipe primalStockRecipe(String exteriorFingerprint, SparseSedimentStratigraphy.Limits limits,
                                                 SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
            var original = spatialStockRecipe(exteriorFingerprint, limits, spatialLimits);
            var modules = new TreeMap<>(original.modules());
            modules.put("surface-routing", SparseLandscapeEvolution.PRIMAL_ROUTING);
            return ResolvedRecipe.resolve(original.scope(), original.seed(), PRIMAL_STOCK_MODEL, "qa-only/" + EXECUTOR, modules, original.options());
        }
        public ResolvedRecipe conservativeWaterRecipe(String exteriorFingerprint, SparseSedimentStratigraphy.Limits limits,
                SparseSpatialSedimentStratigraphy.Limits spatialLimits, CausalConservativeWaterCompiler.Limits waterLimits) {
            Objects.requireNonNull(waterLimits);
            if (finalWater.isPresent()) throw new IllegalArgumentException("Distinct final-water laws cannot be selected together");
            var original = primalStockRecipe(exteriorFingerprint, limits, spatialLimits);
            var modules = new TreeMap<>(original.modules());
            for (int i=0;i<CausalConservativeWaterCompiler.VERSIONS.size();i++)
                modules.put("conservative-water/"+i, CausalConservativeWaterCompiler.VERSIONS.get(i));
            var inputs = new TreeMap<>(original.options()); inputs.put("conservative-water-limits", waterLimits.toString());
            return ResolvedRecipe.resolve(original.scope(), original.seed(), CONSERVATIVE_WATER_MODEL, "qa-only/"+EXECUTOR, modules, inputs);
        }
    }

    /** Preparation-only owner; do not retain it in an observation/cache output. */
    public static final class Prepared {
        private final CausalRockEvolutionCompiler.Prepared rock;
        private final Optional<SparseFinalHydrology.Limits> waterLimits;
        private final long maximumCombinedWork;
        private final Optional<SparseSpatialSedimentStratigraphy.Limits> spatialLimits;
        private final Optional<CausalConservativeWaterCompiler.Limits> conservativeWaterLimits;
        private Prepared(CausalRockEvolutionCompiler.Prepared rock, Manifest manifest) {
            this(rock, manifest, Optional.empty());
        }
        private Prepared(CausalRockEvolutionCompiler.Prepared rock, Manifest manifest, Optional<SparseSpatialSedimentStratigraphy.Limits> spatialLimits) {
            this(rock, manifest, spatialLimits, Optional.empty());
        }
        private Prepared(CausalRockEvolutionCompiler.Prepared rock, Manifest manifest, Optional<SparseSpatialSedimentStratigraphy.Limits> spatialLimits,
                         Optional<CausalConservativeWaterCompiler.Limits> conservativeWaterLimits) {
            this.rock = rock; waterLimits = manifest.finalWater(); maximumCombinedWork = manifest.maximumCombinedWork();
            this.spatialLimits = spatialLimits; this.conservativeWaterLimits = conservativeWaterLimits;
        }
        public ResolvedRecipe recipe() { return rock.recipe(); }
        public NaturalSparseParentPlan.Result parent() { return rock.parent(); }
    }
    public static Prepared prepare(Manifest manifest, StagedMetrePatch.Bounds supportRequest, CausalWetCompiler.Exterior exterior) {
        Objects.requireNonNull(manifest); Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior);
        PlanningCancellation.checkpoint();
        var declaration = manifest.request(supportRequest);
        var recipe = manifest.recipe(exterior.fingerprint());
        return new Prepared(CausalRockEvolutionCompiler.prepareShared(declaration, exterior, recipe), manifest);
    }
    /** Explicit new source law shared by all views and the optional final-water
     * solver. Nodal layers do not authorize arbitrary spatial layer queries. */
    public static Prepared prepareSurfaceStratified(Manifest manifest, StagedMetrePatch.Bounds supportRequest,
                                                   CausalWetCompiler.Exterior exterior, SparseSedimentStratigraphy.Limits limits) {
        Objects.requireNonNull(manifest); Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior);
        Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        var recipe = manifest.surfaceStratifiedRecipe(exterior.fingerprint(), limits);
        return new Prepared(CausalRockEvolutionCompiler.prepareShared(manifest.request(supportRequest), exterior, recipe, Optional.of(limits)), manifest);
    }
    public static Prepared prepareSpatialStratified(Manifest manifest, StagedMetrePatch.Bounds supportRequest,
                                                   CausalWetCompiler.Exterior exterior, SparseSedimentStratigraphy.Limits limits,
                                                   SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
        Objects.requireNonNull(manifest); Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior);
        Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits); PlanningCancellation.checkpoint();
        var recipe = manifest.spatialStratifiedRecipe(exterior.fingerprint(), limits, spatialLimits);
        return new Prepared(CausalRockEvolutionCompiler.prepareShared(manifest.request(supportRequest), exterior, recipe, Optional.of(limits)), manifest, Optional.of(spatialLimits));
    }
    /** New explicit recipe; old nodal/spatial declarations never select this as a fallback. */
    public static Prepared prepareSpatialStock(Manifest manifest, StagedMetrePatch.Bounds supportRequest,
                                               CausalWetCompiler.Exterior exterior, SparseSedimentStratigraphy.Limits limits,
                                               SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
        Objects.requireNonNull(manifest); Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior);
        Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits); PlanningCancellation.checkpoint();
        var recipe = manifest.spatialStockRecipe(exterior.fingerprint(), limits, spatialLimits);
        return new Prepared(CausalRockEvolutionCompiler.prepareShared(manifest.request(supportRequest), exterior, recipe, Optional.of(limits)), manifest, Optional.of(spatialLimits));
    }
    /** Changes historical stream routes, not diffusion. Never a legacy fallback. */
    public static Prepared preparePrimalSpatialStock(Manifest manifest, StagedMetrePatch.Bounds supportRequest,
                                               CausalWetCompiler.Exterior exterior, SparseSedimentStratigraphy.Limits limits,
                                               SparseSpatialSedimentStratigraphy.Limits spatialLimits) {
        Objects.requireNonNull(manifest); Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior);
        Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits); PlanningCancellation.checkpoint();
        var recipe = manifest.primalStockRecipe(exterior.fingerprint(), limits, spatialLimits);
        return new Prepared(CausalRockEvolutionCompiler.prepareShared(manifest.request(supportRequest), exterior, recipe, Optional.of(limits)), manifest, Optional.of(spatialLimits));
    }
    public static Prepared preparePrimalConservativeWater(Manifest manifest, StagedMetrePatch.Bounds supportRequest,
            CausalWetCompiler.Exterior exterior, SparseSedimentStratigraphy.Limits limits,
            SparseSpatialSedimentStratigraphy.Limits spatialLimits, CausalConservativeWaterCompiler.Limits waterLimits) {
        Objects.requireNonNull(manifest); Objects.requireNonNull(supportRequest); Objects.requireNonNull(exterior);
        Objects.requireNonNull(limits); Objects.requireNonNull(spatialLimits); Objects.requireNonNull(waterLimits);
        PlanningCancellation.checkpoint();
        var recipe = manifest.conservativeWaterRecipe(exterior.fingerprint(), limits, spatialLimits, waterLimits);
        return new Prepared(CausalRockEvolutionCompiler.prepareShared(manifest.request(supportRequest), exterior, recipe, Optional.of(limits)),
                manifest, Optional.of(spatialLimits), Optional.of(waterLimits));
    }
    static boolean primalModel(String model) { return model.equals(PRIMAL_STOCK_MODEL) || model.equals(CONSERVATIVE_WATER_MODEL); }
    static boolean stockModel(String model) { return model.equals(SPATIAL_STOCK_MODEL) || primalModel(model); }
    public record Outcome(Optional<Program> program, String reason, String detail, long workConsumed) {
        public Outcome { Objects.requireNonNull(program); Objects.requireNonNull(reason); Objects.requireNonNull(detail); }
        public boolean complete() { return program.isPresent(); }
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN physical component: " + reason + ": " + detail));
        }
    }
    public static Outcome finish(Prepared p, List<SparseFinalHydrology.BoundarySupport> finalBoundary) {
        Objects.requireNonNull(p); Objects.requireNonNull(finalBoundary); PlanningCancellation.checkpoint();
        if (p.waterLimits.isEmpty() && !finalBoundary.isEmpty())
            throw new IllegalArgumentException("Final-water evidence cannot be ignored in a rock-only declaration");
        var rock = CausalRockEvolutionCompiler.finish(p.rock);
        if (!rock.complete()) return new Outcome(Optional.empty(), "ROCK_" + rock.reason(), rock.detail(), rock.workConsumed());
        long work = rock.workConsumed(); Optional<SparseFinalHydrology.Result> water = Optional.empty();
        Optional<SparseSpatialSedimentStratigraphy.Program> spatial = Optional.empty();
        Optional<CausalConservativeWaterCompiler.Program> conservativeWater = Optional.empty();
        if (p.spatialLimits.isPresent()) {
            long remaining = p.maximumCombinedWork - work; var l = p.spatialLimits.orElseThrow();
            if (remaining < 1) return new Outcome(Optional.empty(), "SPATIAL_WORK_EXHAUSTED", "No remaining spatial-strata allowance", work);
            var allowance = new SparseSpatialSedimentStratigraphy.Limits(l.maximumNodes(), l.maximumLayers(), l.maximumEntries(), Math.min(remaining, l.maximumWork()));
            var compiled = stockModel(p.recipe().algorithmVersion())
                    ? SparseSpatialSedimentStratigraphy.compileStocks(p.parent(), rock.requireComplete().sedimentStocks().orElseThrow(), allowance)
                    : SparseSpatialSedimentStratigraphy.compile(p.parent(), rock.requireComplete().sedimentStratigraphy().orElseThrow(), allowance);
            work = Math.addExact(work, compiled.workConsumed());
            if (compiled.value().isEmpty()) return new Outcome(Optional.empty(), "SPATIAL_" + compiled.reason(), "Selected spatial strata refused; no nodal/legacy fallback", work);
            spatial = compiled.value();
        }
        if (p.conservativeWaterLimits.isPresent()) {
            var compiled = CausalConservativeWaterCompiler.compile(spatial.orElseThrow(), rock.requireComplete().sedimentStocks().orElseThrow(),
                    p.parent().evolution(), p.conservativeWaterLimits.orElseThrow(), p.maximumCombinedWork-work);
            work = Math.addExact(work, compiled.workConsumed());
            if (compiled.program().isEmpty()) return new Outcome(Optional.empty(), "CONSERVATIVE_WATER_"+compiled.reason(),
                    "Selected stock-roof law refused; no legacy water or geometry fallback", work);
            conservativeWater = compiled.program();
        }
        if (p.waterLimits.isPresent()) {
            long remaining = p.maximumCombinedWork - work; var l = p.waterLimits.orElseThrow();
            if (remaining < 1 || finalBoundary.size() > Math.min(remaining, l.maximumWork()))
                return new Outcome(Optional.empty(), "WATER_WORK_EXHAUSTED", "No remaining final-water/input ownership allowance", work);
            var limits = new SparseFinalHydrology.Limits(l.maximumNodes(), l.maximumTriangles(), Math.min(remaining, l.maximumWork()),
                    l.maximumHeadIterations(), l.relativeVolumeTolerance(), l.maximumHeadMetres());
            var solved = SparseFinalHydrology.solve(p.parent(), List.of(), finalBoundary, limits);
            work = Math.addExact(work, solved.workConsumed());
            if (solved.status() != SparseFinalHydrology.Status.COMPLETE)
                return new Outcome(Optional.empty(), "WATER_" + solved.reason(), solved.detail(), work);
            water = Optional.of(solved);
        }
        var parent = p.parent();
        var program = new Program(p.recipe(), parent.fingerprint(), parent.reconstruction().finalField(), rock.requireComplete(), water, work, spatial, conservativeWater);
        PlanningCancellation.checkpoint();
        return new Outcome(Optional.of(program), "NONE", "Shared physical recipe and detached observations; no native/publication authority", work);
    }

    public record Sample(SparseHistoryReconstruction.Column terrain, Optional<SparseFinalHydrology.WaterColumn> water) {
        public Sample { Objects.requireNonNull(terrain); Objects.requireNonNull(water); }
    }
    public record ChunkView(int chunkX, int chunkZ, String programFingerprint, List<Sample> columns) {
        public ChunkView {
            columns = List.copyOf(columns);
            if (columns.size() != 256) throw new IllegalArgumentException("Incomplete component chunk query");
        }
    }
    /** Completed ownership excludes all geological declarations/history,
     * physical parent, mesh, solver states and exterior callbacks. */
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final String parentFingerprint, fingerprint;
        private final SparseHistoryReconstruction.FrozenField field;
        private final SparseRockProvenance.Evidence particles;
        private final SparseHistoryReconstruction.MaterialLedger solids;
        private final SparseHistoryReconstruction.WaterLedger historicalWater;
        private final Optional<SparseFinalHydrology.Result> water;
        private final Optional<CausalConservativeWaterCompiler.Program> conservativeWater;
        private final CausalRockEvolutionCompiler.RockQuery rockQuery;
        private final SparseFinalSedimentQuery.Program sedimentQuery;
        private final Optional<SparseSedimentStratigraphy.Program> sedimentStratigraphy;
        private final Optional<SparseSedimentStratigraphy.StockProgram> sedimentStocks;
        private final Optional<SparseSpatialSedimentStratigraphy.Program> spatialSedimentStratigraphy;
        private final long workConsumed;
        private final double sourceBoundaryGuardMetres;
        private Program(ResolvedRecipe recipe, String parentFingerprint, SparseHistoryReconstruction.FrozenField field,
                        CausalRockEvolutionCompiler.Program rock, Optional<SparseFinalHydrology.Result> water, long work,
                        Optional<SparseSpatialSedimentStratigraphy.Program> spatial, Optional<CausalConservativeWaterCompiler.Program> conservativeWater) {
            this.recipe = recipe; this.parentFingerprint = parentFingerprint; this.field = field;
            particles = rock.particles(); solids = rock.solids(); historicalWater = rock.historicalWater();
            sourceBoundaryGuardMetres = rock.maximumSourceBoundaryGuardMetres(); this.water = water; workConsumed = work;
            rockQuery = rock.rockQuery();
            sedimentQuery = rock.sedimentQuery();
            sedimentStratigraphy = rock.sedimentStratigraphy();
            sedimentStocks = rock.sedimentStocks();
            spatialSedimentStratigraphy = spatial; this.conservativeWater = conservativeWater;
            String legacyFingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, EVIDENCE, recipe.fingerprint().hex(), parentFingerprint,
                    field.fingerprint(), particles.fingerprint(), solids.toString(), historicalWater.toString(),
                    water.map(SparseFinalHydrology.Result::fingerprint).orElse("UNAVAILABLE"),
                    rockQuery.fingerprint(), sedimentQuery.fingerprint(), Double.toString(sourceBoundaryGuardMetres), Long.toString(work));
            String stratifiedFingerprint = sedimentStratigraphy.map(s -> GeologicalHistory.digest(STRATIFIED_MODEL, SparseSedimentStratigraphy.EXECUTOR,
                    legacyFingerprint, s.fingerprint())).orElse(legacyFingerprint);
            String sourceFingerprint = sedimentStocks.map(s -> GeologicalHistory.digest(recipe.algorithmVersion(), SparseSedimentStratigraphy.STOCK_EXECUTOR,
                    stratifiedFingerprint, s.fingerprint())).orElse(stratifiedFingerprint);
            String spatialFingerprint = spatial.map(s -> GeologicalHistory.digest(sedimentStocks.isPresent() ? recipe.algorithmVersion() : SPATIAL_STRATIFIED_MODEL, s.executor(),
                    sourceFingerprint, s.fingerprint())).orElse(sourceFingerprint);
            fingerprint = conservativeWater.map(w -> GeologicalHistory.digest(CONSERVATIVE_WATER_MODEL, spatialFingerprint, w.fingerprint())).orElse(spatialFingerprint);
        }
        public ResolvedRecipe recipe() { return recipe; }
        public String fingerprint() { return fingerprint; }
        public String parentFingerprint() { return parentFingerprint; }
        public String finalGeometryFingerprint() { return conservativeWater.map(w -> w.domain().geometryFingerprint()).orElse(field.fingerprint()); }
        public long workConsumed() { return workConsumed; }
        public SparseRockProvenance.Evidence particles() { return particles; }
        public Optional<SparseSedimentStratigraphy.Program> sedimentStratigraphy() { return sedimentStratigraphy; }
        public Optional<SparseSedimentStratigraphy.StockProgram> sedimentStocks() { return sedimentStocks; }
        public Optional<SparseSpatialSedimentStratigraphy.Program> spatialSedimentStratigraphy() { return spatialSedimentStratigraphy; }
        public SparseHistoryReconstruction.MaterialLedger solids() { return solids; }
        public SparseHistoryReconstruction.WaterLedger historicalWater() { return historicalWater; }
        public Optional<SparseFinalHydrology.Result> finalWater() { return water; }
        public Optional<CausalConservativeWaterCompiler.Program> conservativeWater() { return conservativeWater; }
        public double maximumSourceBoundaryGuardMetres() { return sourceBoundaryGuardMetres; }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public CausalRockEvolutionCompiler.RockQuery rockQuery() { return rockQuery; }
        public CausalRockEvolutionCompiler.RockCubeOutcome rockCube(int x, int y, int z, CausalRockEvolutionCompiler.CubeLimits limits) {
            return rockQuery.cube(x, y, z, limits);
        }
        public CausalRockEvolutionCompiler.RockColumnOutcome rockColumn(int x, int z, CausalRockEvolutionCompiler.CubeLimits limits) {
            return rockQuery.column(x, z, limits);
        }
        public CausalJointColumnQuery.Outcome jointColumn(int x, int z, CausalJointColumnQuery.Limits limits) {
            Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (water.isEmpty()) return new CausalJointColumnQuery.Outcome(Optional.empty(), "WATER_CAPABILITY_UNAVAILABLE", 0);
            return CausalJointColumnQuery.compile(water.orElseThrow(), rockQuery, sedimentQuery, x, z, limits);
        }
        public SparseFinalSedimentQuery.Program sedimentQuery() {
            if (conservativeWater.isPresent()) throw new IllegalStateException("Selected exact stock roof requires conservativeWater source queries, not legacy sediment geometry");
            return sedimentQuery;
        }
        CausalJointColumnQuery.Outcome spatialJointPhaseColumn(int x, int z, CausalJointColumnQuery.Limits limits) {
            Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (spatialSedimentStratigraphy.isEmpty()) return new CausalJointColumnQuery.Outcome(Optional.empty(), "SPATIAL_STRATA_CAPABILITY_UNAVAILABLE", 0);
            if (water.isEmpty()) return new CausalJointColumnQuery.Outcome(Optional.empty(), "WATER_CAPABILITY_UNAVAILABLE", 0);
            return CausalJointColumnQuery.compileForSpatialSources(water.orElseThrow(), rockQuery, sedimentQuery, x, z, limits);
        }
        public CausalSpatialJointColumnQuery.Outcome spatialJointCells(int x, int z, List<Integer> heights,
                                                                      CausalSpatialJointColumnQuery.Limits limits) {
            return CausalSpatialJointColumnQuery.query(this, x, z, heights, limits);
        }
        public CausalSpatialJointColumnQuery.Outcome spatialJointCellsMoments(int x, int z, List<Integer> heights,
                                                                             CausalSpatialJointColumnQuery.Limits limits) {
            return CausalSpatialJointColumnQuery.queryMoments(this, x, z, heights, limits);
        }
        public CausalSpatialJointColumnQuery.Outcome spatialJointCellsPreparedMoments(int x, int z, List<Integer> heights,
                                                                                     CausalSpatialJointColumnQuery.Limits limits) {
            return CausalSpatialJointColumnQuery.queryPreparedMoments(this,x,z,heights,limits);
        }
        public CausalExactSpatialJointColumnQuery.Outcome exactSpatialJointCells(int x,int z,List<Integer> heights,
                                                                              CausalSpatialJointColumnQuery.Limits limits) {
            return CausalExactSpatialJointColumnQuery.query(this,x,z,heights,limits);
        }
        public CausalExactSpatialJointColumnQuery.Outcome exactSpatialJointCellsCompiledSources(int x,int z,List<Integer> heights,
                                                                                             CausalSpatialJointColumnQuery.Limits limits) {
            return CausalExactSpatialJointColumnQuery.queryCompiledSources(this,x,z,heights,limits);
        }
        public CausalExactSpatialJointColumnQuery.Outcome exactSpatialJointCellsAlignedSources(int x,int z,List<Integer> heights,
                                                                                            CausalSpatialJointColumnQuery.Limits limits) {
            return CausalExactSpatialJointColumnQuery.queryAlignedSources(this,x,z,heights,limits);
        }
        public CausalExactSpatialJointColumnQuery.Outcome exactSpatialJointCellsReducedAlignedSources(int x,int z,List<Integer> heights,
                CausalSpatialJointColumnQuery.Limits limits) {
            return CausalExactSpatialJointColumnQuery.queryReducedAlignedSources(this,x,z,heights,limits);
        }
        public SparseSedimentSourcePartition.Outcome partitionSedimentSources(int x,int z,int firstY,int count,
                SparseSedimentSourcePartition.Limits limits,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
            Objects.requireNonNull(limits);Objects.requireNonNull(policy);PlanningCancellation.checkpoint();
            if(conservativeWater.isPresent())
                return new SparseSedimentSourcePartition.Outcome(Optional.empty(),"SELECTED_CONSERVATIVE_SOURCE_QUERY_REQUIRED",0);
            if(spatialSedimentStratigraphy.isEmpty())
                return new SparseSedimentSourcePartition.Outcome(Optional.empty(),"SPATIAL_STRATA_CAPABILITY_UNAVAILABLE",0);
            return SparseSedimentSourcePartition.compile(spatialSedimentStratigraphy.orElseThrow(),x,z,x+1d,z+1d,firstY,count,limits,policy);
        }
        public CausalExactSpatialJointColumnQuery.Outcome partitionedSpatialJointCells(int x,int z,int firstY,int count,CausalSpatialJointColumnQuery.Limits limits) {
            return CausalExactSpatialJointColumnQuery.queryPartitionedSources(this,x,z,firstY,count,limits);
        }
        public SparseSedimentStockProjection.Outcome sedimentStockProjection(SparseSedimentStockProjection.Limits limits) {
            Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
            if(spatialSedimentStratigraphy.isEmpty()||sedimentStocks.isEmpty())
                return new SparseSedimentStockProjection.Outcome(Optional.empty(),"SPATIAL_STOCK_CAPABILITY_UNAVAILABLE",0);
            return spatialSedimentStratigraphy.orElseThrow().auditStockProjection(sedimentStocks.orElseThrow(),limits);
        }
        public SparseSedimentStockProjection.ConservationOutcome conservedSedimentStockProjection(SparseSedimentStockProjection.Limits limits) {
            Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
            if(spatialSedimentStratigraphy.isEmpty()||sedimentStocks.isEmpty())
                return new SparseSedimentStockProjection.ConservationOutcome(Optional.empty(),"SPATIAL_STOCK_CAPABILITY_UNAVAILABLE",0);
            return spatialSedimentStratigraphy.orElseThrow().conserveStockProjection(sedimentStocks.orElseThrow(),limits);
        }
        public SparseConservativeSedimentStratigraphy.Outcome conservativeSedimentReconstruction(SparseSedimentStockProjection.Limits limits) {
            Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
            if(spatialSedimentStratigraphy.isEmpty()||sedimentStocks.isEmpty())
                return new SparseConservativeSedimentStratigraphy.Outcome(Optional.empty(),"SPATIAL_STOCK_CAPABILITY_UNAVAILABLE",0);
            return spatialSedimentStratigraphy.orElseThrow().reconstructConservativeStocks(sedimentStocks.orElseThrow(),limits);
        }
        public CausalRockEvolutionCompiler.RockPoint rockAt(double x, double y, double z) { return rockQuery.at(x, y, z); }
        public CausalRockEvolutionCompiler.RockProfile rockProfile(double x, double z, double lowY, int maximumIntervals,
                                                                  java.util.function.LongConsumer work) {
            return rockQuery.profile(x, z, lowY, maximumIntervals, work);
        }
        public Sample sample(double x, double z) {
            PlanningCancellation.checkpoint();
            if (conservativeWater.isPresent()) throw new IllegalStateException("Selected exact stock roof requires conservativeWater footprint queries, not legacy point geometry");
            return new Sample(field.sample(x, z), water.map(w -> w.sample(x, z)));
        }
        public Observation observe(NaturalSparseParentPlan.Window window) { return new Observation(this, window); }
        public ChunkView realize(int chunkX, int chunkZ) {
            int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
            field.sample(minX + .5, minZ + .5); field.sample((double) minX + 15.5, (double) minZ + 15.5);
            var columns = new ArrayList<Sample>(256);
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) columns.add(sample(minX + x + .5, minZ + z + .5));
            PlanningCancellation.checkpoint(); return new ChunkView(chunkX, chunkZ, fingerprint, columns);
        }
    }
    public static final class Observation {
        private final Program program;
        private final NaturalSparseParentPlan.Window window;
        private Observation(Program program, NaturalSparseParentPlan.Window window) {
            this.program = program; this.window = Objects.requireNonNull(window);
            PlanningCancellation.checkpoint(); var b = window.bounds();
            double maxX = Math.nextDown((double) b.minX() + b.width()), maxZ = Math.nextDown((double) b.minZ() + b.depth());
            // Parent supports are rectangular square-centre meshes; all four
            // corners prove containment of this half-open rectangular view.
            program.field.sample(b.minX(), b.minZ()); program.field.sample(maxX, b.minZ());
            program.field.sample(b.minX(), maxZ); program.field.sample(maxX, maxZ);
        }
        public String programFingerprint() { return program.fingerprint(); }
        public NaturalSparseParentPlan.Window window() { return window; }
        public Sample sample(double x, double z) { check(x, z); return program.sample(x, z); }
        public ChunkView realize(int chunkX, int chunkZ) {
            int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
            check(minX + .5, minZ + .5); check((double) minX + 15.5, (double) minZ + 15.5);
            return program.realize(chunkX, chunkZ);
        }
        private void check(double x, double z) {
            var b = window.bounds();
            if (!Double.isFinite(x) || !Double.isFinite(z) || x < b.minX() || z < b.minZ()
                    || x >= (long) b.minX() + b.width() || z >= (long) b.minZ() + b.depth())
                throw new IllegalArgumentException("Outside component observation");
        }
    }
}
