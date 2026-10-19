package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.ResolvedRecipe;
import com.geolab.worldgen.contract.WorldScope;
import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalCubeMaterialQuery;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.geology.GeologicalMaterialQueryProgram;
import com.geolab.worldgen.geology.GeologicalSourcePartition;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseRockModel;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseSedimentStratigraphy;
import com.geolab.worldgen.natural.SparseFinalSedimentQuery;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** QA-only causal rock -> nodal-prism incision -> source-particle closure.
 * PL geometry and nodal prisms are explicit discretizations, not exact 3D
 * polygon integration. Uniform stream-power forcing is a teaching proxy,
 * not material-dependent weathering or a final hydraulic/grain-size model.
 * Neither final water levels nor native/world publication is authorized. */
public final class CausalRockEvolutionCompiler {
    public static final String MODEL = "causal-geological-pl-rock-evolution-v1";
    public static final String EXECUTOR = "causal-layered-rock-sparse-compiler-v1";
    public static final String EVIDENCE = "causal-source-particle-closure-v1";
    public static final String STRATIFIED_MODEL = "causal-geological-pl-surface-stratified-evolution-v1";
    public static final String ROCK_QUERY_VERSION = "evolved-bed-source-material-query-v1";
    public static final String ROCK_COLUMN_VERSION = "compiled-final-rock-footprint-envelope-v1";
    private CausalRockEvolutionCompiler() { }

    /** Receiver packing is declared separately from geological bedrock pores. */
    public record Forcing(double rainfallMetresPerYear, double runoffFraction, double sedimentPorosity,
                          SparseLandscapeEvolution.Parameters parameters) {
        public Forcing {
            Objects.requireNonNull(parameters);
            if (!Double.isFinite(rainfallMetresPerYear) || rainfallMetresPerYear < 0
                    || !Double.isFinite(runoffFraction) || runoffFraction < 0 || runoffFraction > 1
                    || !Double.isFinite(sedimentPorosity) || sedimentPorosity < 0 || sedimentPorosity >= 1)
                throw new IllegalArgumentException("Invalid finite rock-evolution forcing/packing");
        }
    }
    public record Declaration(CausalDryProgram geology, String epoch, long approvalEpoch,
                              StagedMetrePatch.Bounds output, double minimumSourcedY, Forcing forcing,
                              SparseLandscapeEvolution.Plan evolution, NaturalSparseParentPlan.Limits parentLimits,
                              int maximumSegments, SparseRockProvenance.Limits particleLimits, long maximumCombinedWork) {
        public Declaration {
            Objects.requireNonNull(geology); text(epoch); Objects.requireNonNull(output);
            Objects.requireNonNull(forcing); Objects.requireNonNull(evolution);
            Objects.requireNonNull(parentLimits); Objects.requireNonNull(particleLimits);
            if (approvalEpoch < 0 || maximumCombinedWork < 1 || maximumSegments < 1 || maximumSegments > 1_000_000
                    || !Double.isFinite(minimumSourcedY) || minimumSourcedY < -1_000_000
                    || minimumSourcedY >= geology.minimumSurface())
                throw new IllegalArgumentException("Invalid rock-evolution identity/support/budget");
            var domain = geology.declaration().outputDomain();
            if (!domain.contains(output.minX(), output.minZ())
                    || !domain.contains((long) output.minX() + output.width() - 1,
                            (long) output.minZ() + output.depth() - 1))
                throw new IllegalArgumentException("Rock-evolution output lacks geological support");
        }
    }

    /** Preparation diagnostics are caller-owned and released after finish. */
    public static final class Prepared {
        private final ResolvedRecipe recipe;
        private final NaturalSparseParentPlan.Result parent;
        private final StagedMetrePatch.Bounds output;
        private final SparseRockProvenance.Limits particleLimits;
        private final long maximumCombinedWork;
        private final double maximumSourceBoundaryGuardMetres;
        private final GeologicalHistory materialHistory;
        private final double minimumSourcedY;
        private final Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits;
        private Prepared(ResolvedRecipe recipe, NaturalSparseParentPlan.Result parent, Declaration d, double guard) {
            this(recipe, parent, d, guard, Optional.empty());
        }
        private Prepared(ResolvedRecipe recipe, NaturalSparseParentPlan.Result parent, Declaration d, double guard,
                         Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits) {
            this.recipe = recipe; this.parent = parent; output = d.output(); particleLimits = d.particleLimits();
            maximumCombinedWork = d.maximumCombinedWork(); maximumSourceBoundaryGuardMetres = guard;
            materialHistory = d.geology().declaration().history(); minimumSourcedY = d.minimumSourcedY();
            this.stratigraphyLimits = stratigraphyLimits;
        }
        public ResolvedRecipe recipe() { return recipe; }
        public NaturalSparseParentPlan.Result parent() { return parent; }
    }

    public static Prepared prepare(Declaration d, CausalWetCompiler.Exterior exterior) {
        var recipe = recipe(d, exterior);
        var identity = new NaturalSparseParentPlan.Identity(d.geology().declaration().seed(), MODEL,
                recipe.fingerprint().hex(), d.geology().fingerprint(), d.approvalEpoch());
        return prepareParent(d, exterior, recipe, identity);
    }
    /** Explicit new tracer law. Old declarations/archives never select it. */
    public static Prepared prepareSurfaceStratified(Declaration d, CausalWetCompiler.Exterior exterior, SparseSedimentStratigraphy.Limits limits) {
        Objects.requireNonNull(limits); var original = recipe(d, exterior);
        var modules = new TreeMap<>(original.modules());
        modules.put("source-particles", SparseSedimentStratigraphy.MODEL);
        modules.put("nodal-sediment-stratigraphy", SparseSedimentStratigraphy.EXECUTOR);
        var inputs = new TreeMap<>(original.options()); inputs.remove("particle-limits"); inputs.put("stratigraphy-limits", limits.toString());
        var recipe = ResolvedRecipe.resolve(original.scope(), original.seed(), STRATIFIED_MODEL, "qa-only/" + SparseSedimentStratigraphy.EXECUTOR, modules, inputs);
        var identity = new NaturalSparseParentPlan.Identity(recipe.seed(), STRATIFIED_MODEL, recipe.fingerprint().hex(), d.geology().fingerprint(), d.approvalEpoch());
        return prepareParent(d, exterior, recipe, identity, Optional.of(limits));
    }
    private static ResolvedRecipe recipe(Declaration d, CausalWetCompiler.Exterior exterior) {
        Objects.requireNonNull(d); Objects.requireNonNull(exterior); text(exterior.fingerprint());
        PlanningCancellation.checkpoint();
        var modules = new TreeMap<>(d.geology().approval().recipe().modules());
        modules.put("continuous-rock-source", GeologicalContinuousProfile.VERSION);
        modules.put("nodal-geological-prisms", SparseRockModel.VERSION);
        modules.put("finite-stream-power-proxy", SparseLandscapeEvolution.VERSION);
        modules.put("source-particles", SparseRockProvenance.VERSION);
        modules.put("metered-reconstruction", SparseHistoryReconstruction.METERED_PREPARATION_VERSION);
        modules.put("evolved-rock-material-query", ROCK_QUERY_VERSION + "/" + GeologicalMaterialQueryProgram.VERSION);
        modules.put("final-sediment-source-query", SparseFinalSedimentQuery.VERSION);
        modules.put("executed-sediment-packing", SparseFinalSedimentQuery.PACKING_VERSION);
        modules.put("whole-cube-source-properties", GeologicalCubeMaterialQuery.VERSION);
        modules.put("compiled-rock-column-envelope", ROCK_COLUMN_VERSION);
        var inputs = new TreeMap<String, String>();
        inputs.put("geology", d.geology().fingerprint()); inputs.put("epoch", d.epoch());
        inputs.put("approval-epoch", Long.toString(d.approvalEpoch())); inputs.put("output", d.output().toString());
        inputs.put("minimum-sourced-y", Double.toString(d.minimumSourcedY())); inputs.put("forcing", d.forcing().toString());
        inputs.put("evolution", d.evolution().fingerprint()); inputs.put("parent-limits", d.parentLimits().toString());
        inputs.put("maximum-segments", Integer.toString(d.maximumSegments())); inputs.put("particle-limits", d.particleLimits().toString());
        inputs.put("combined-work", Long.toString(d.maximumCombinedWork())); inputs.put("exterior", exterior.fingerprint());
        return ResolvedRecipe.resolve(WorldScope.REGIONAL_ALPINE, d.geology().declaration().seed(), MODEL,
                "qa-only/" + EXECUTOR, modules, inputs);
    }

    /** Package-owned new-model route. The component compiler constructs a
     * complete shared physical manifest; legacy per-output recipes stay intact. */
    static Prepared prepareShared(Declaration d, CausalWetCompiler.Exterior exterior, ResolvedRecipe sharedRecipe) {
        return prepareShared(d, exterior, sharedRecipe, Optional.empty());
    }
    static Prepared prepareShared(Declaration d, CausalWetCompiler.Exterior exterior, ResolvedRecipe sharedRecipe,
                                  Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits) {
        Objects.requireNonNull(d); Objects.requireNonNull(exterior); Objects.requireNonNull(sharedRecipe);
        Objects.requireNonNull(stratigraphyLimits);
        PlanningCancellation.checkpoint();
        boolean conservativeWater = sharedRecipe.algorithmVersion().equals(CausalRockComponentCompiler.CONSERVATIVE_WATER_MODEL);
        boolean primal = CausalRockComponentCompiler.primalModel(sharedRecipe.algorithmVersion());
        boolean stock = CausalRockComponentCompiler.stockModel(sharedRecipe.algorithmVersion());
        boolean spatial = stock || sharedRecipe.algorithmVersion().equals(CausalRockComponentCompiler.SPATIAL_STRATIFIED_MODEL);
        String model = conservativeWater && stratigraphyLimits.isPresent() ? CausalRockComponentCompiler.CONSERVATIVE_WATER_MODEL
                : primal && stratigraphyLimits.isPresent() ? CausalRockComponentCompiler.PRIMAL_STOCK_MODEL
                : stock && stratigraphyLimits.isPresent() ? CausalRockComponentCompiler.SPATIAL_STOCK_MODEL
                : spatial && stratigraphyLimits.isPresent() ? CausalRockComponentCompiler.SPATIAL_STRATIFIED_MODEL
                : stratigraphyLimits.isPresent() ? CausalRockComponentCompiler.STRATIFIED_MODEL : CausalRockComponentCompiler.MODEL;
        if (!sharedRecipe.algorithmVersion().equals(model)
                || sharedRecipe.seed() != d.geology().declaration().seed())
            throw new IllegalArgumentException("Shared physical recipe belongs to another model/seed");
        if (primal ? !SparseLandscapeEvolution.PRIMAL_ROUTING.equals(sharedRecipe.modules().get("surface-routing"))
                : sharedRecipe.modules().containsKey("surface-routing"))
            throw new IllegalArgumentException("Surface routing requires its explicit model/executor identity");
        if (conservativeWater) {
            for (int i=0;i<CausalConservativeWaterCompiler.VERSIONS.size();i++)
                if (!CausalConservativeWaterCompiler.VERSIONS.get(i).equals(sharedRecipe.modules().get("conservative-water/"+i)))
                    throw new IllegalArgumentException("Missing selected conservative water executor");
            if (!sharedRecipe.options().containsKey("conservative-water-limits") || sharedRecipe.modules().containsKey("standing-water"))
                throw new IllegalArgumentException("Selected conservative water must not acquire legacy water dispatch");
        } else if (sharedRecipe.options().containsKey("conservative-water-limits")
                || sharedRecipe.modules().keySet().stream().anyMatch(k -> k.startsWith("conservative-water/")))
            throw new IllegalArgumentException("Conservative water requires explicit model selection");
        if (stratigraphyLimits.isPresent()
                && (!SparseSedimentStratigraphy.MODEL.equals(sharedRecipe.modules().get("source-particles"))
                || !(stock ? SparseSedimentStratigraphy.STOCK_EXECUTOR.equals(sharedRecipe.modules().get("sediment-stock-trace"))
                        && !sharedRecipe.modules().containsKey("nodal-sediment-stratigraphy")
                        : SparseSedimentStratigraphy.EXECUTOR.equals(sharedRecipe.modules().get("nodal-sediment-stratigraphy"))
                        && !sharedRecipe.modules().containsKey("sediment-stock-trace"))
                || !stratigraphyLimits.orElseThrow().toString().equals(sharedRecipe.options().get("stratigraphy-limits"))
                || sharedRecipe.options().containsKey("particle-limits")))
            throw new IllegalArgumentException("Shared stratigraphy recipe does not select its actual executor/allowance");
        if (spatial && (!(com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy.MODEL + "/"
                + (stock ? com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR
                        : com.geolab.worldgen.natural.SparseSpatialSedimentStratigraphy.EXECUTOR)).equals(sharedRecipe.modules().get("spatial-sediment-stratigraphy"))
                || !sharedRecipe.options().containsKey("spatial-stratigraphy-limits")))
            throw new IllegalArgumentException("Shared spatial recipe is missing its selected model/allowance");
        var identity = new NaturalSparseParentPlan.Identity(sharedRecipe.seed(), sharedRecipe.algorithmVersion(),
                sharedRecipe.fingerprint().hex(), d.geology().fingerprint(), d.approvalEpoch());
        return prepareParent(d, exterior, sharedRecipe, identity, stratigraphyLimits);
    }

    private static Prepared prepareParent(Declaration d, CausalWetCompiler.Exterior exterior, ResolvedRecipe recipe,
                                          NaturalSparseParentPlan.Identity identity) {
        return prepareParent(d, exterior, recipe, identity, Optional.empty());
    }
    private static Prepared prepareParent(Declaration d, CausalWetCompiler.Exterior exterior, ResolvedRecipe recipe,
                                          NaturalSparseParentPlan.Identity identity, Optional<SparseSedimentStratigraphy.Limits> stratigraphyLimits) {
        int spacing = d.parentLimits().spacingMetres();
        var history = d.geology().declaration().history(); double[] guard = {0};
        var source = new NaturalSparseParentPlan.GeologicalSource() {
            @Override public String fingerprint() { return recipe.fingerprint().hex(); }
            @Override public String hostFingerprint() { return d.geology().fingerprint(); }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key,
                                                                   java.util.function.LongConsumer work) {
                PlanningCancellation.checkpoint();
                work.accept(1L + history.frame().changes().size());
                double bed = d.geology().surfaceY(key.xMetres(spacing), key.zMetres(spacing));
                return new NaturalSparseParentPlan.NodeData(bed, 0, d.forcing().sedimentPorosity(),
                        d.forcing().rainfallMetresPerYear(), d.forcing().runoffFraction(), d.forcing().parameters());
            }
            @Override public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node, int allowance,
                                                                  java.util.function.LongConsumer work) {
                GeologicalContinuousProfile.Profile profile;
                try {
                    profile = GeologicalContinuousProfile.compile(history, node.xMetres(), node.zMetres(),
                            d.minimumSourcedY(), node.bedrockYMetres(), Math.min(allowance, d.maximumSegments()), work);
                } catch (GeologicalContinuousProfile.IntervalLimitExceeded exhausted) {
                    throw new NaturalSparseParentPlan.SourceAllowanceExhausted(exhausted.getMessage());
                }
                guard[0] = Math.max(guard[0], profile.boundaryRoundoffMetres());
                work.accept(profile.intervals().size());
                return new SparseRockModel.Profile(node.id(), profile.intervals().stream()
                        .map(i -> new SparseRockModel.Segment(i.lowY(), i.highY(), i.rock())).toList());
            }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
                PlanningCancellation.checkpoint(); return Objects.requireNonNull(exterior.witness(query));
            }
        };
        var l = d.parentLimits();
        var limits = new NaturalSparseParentPlan.Limits(spacing, l.maximumNodes(),
                Math.min(l.maximumWork(), d.maximumCombinedWork()), l.maximumExpansions());
        var requests = List.of(new NaturalSparseParentPlan.Window("physical-support-request", d.output()));
        var parent = CausalRockComponentCompiler.primalModel(recipe.algorithmVersion())
                ? NaturalSparseParentPlan.compileGeologicalPrimalRouting(identity, requests, source, d.evolution(), limits, d.maximumSegments())
                : NaturalSparseParentPlan.compileGeological(identity, requests, source, d.evolution(), limits, d.maximumSegments());
        PlanningCancellation.checkpoint();
        return new Prepared(recipe, parent, d, guard[0], stratigraphyLimits);
    }

    public record Outcome(Optional<Program> program, String reason, String detail, long workConsumed) {
        public Outcome { program = Objects.requireNonNull(program); text(reason); text(detail); }
        public boolean complete() { return program.isPresent(); }
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN causal rock: " + reason + ": " + detail));
        }
    }
    public static Outcome finish(Prepared p) {
        Objects.requireNonNull(p); PlanningCancellation.checkpoint();
        var parent = p.parent;
        if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE)
            return new Outcome(Optional.empty(), "PARENT_" + parent.reason(), parent.detail(), parent.workConsumed());
        long remaining = p.maximumCombinedWork - parent.workConsumed();
        if (remaining <= 0) return new Outcome(Optional.empty(), "COMBINED_WORK_EXHAUSTED",
                "No particle-audit allowance remains", parent.workConsumed());
        Optional<SparseSedimentStratigraphy.Program> stratigraphy = Optional.empty();
        Optional<SparseSedimentStratigraphy.StockProgram> stocks = Optional.empty();
        SparseRockProvenance.Evidence particles; long used;
        if (CausalRockComponentCompiler.stockModel(p.recipe.algorithmVersion())) {
            var l = p.stratigraphyLimits.orElseThrow();
            var audited = SparseSedimentStratigraphy.compileStocks(parent.evolution(), parent.plan(), new SparseSedimentStratigraphy.Limits(
                    l.maximumNodes(), l.maximumLayers(), l.maximumComponents(), Math.min(remaining, l.maximumWork())));
            used = Math.addExact(parent.workConsumed(), audited.workConsumed());
            if (audited.program().isEmpty()) return new Outcome(Optional.empty(), "STOCK_TRACE_" + audited.reason(), audited.detail(), used);
            stocks = audited.program(); particles = audited.requireComplete().sourceInventoryEvidence();
        } else if (p.stratigraphyLimits.isPresent()) {
            var l = p.stratigraphyLimits.orElseThrow();
            var audited = SparseSedimentStratigraphy.compile(parent.evolution(), parent.plan(), new SparseSedimentStratigraphy.Limits(
                    l.maximumNodes(), l.maximumLayers(), l.maximumComponents(), Math.min(remaining, l.maximumWork())));
            used = Math.addExact(parent.workConsumed(), audited.workConsumed());
            if (audited.program().isEmpty()) return new Outcome(Optional.empty(), "STRATIGRAPHY_" + audited.reason(), audited.detail(), used);
            stratigraphy = audited.program(); particles = audited.requireComplete().sourceInventoryEvidence();
        } else {
            var audit = SparseRockProvenance.verify(parent.evolution(), parent.plan(),
                    new SparseRockProvenance.Limits(p.particleLimits.maximumComponents(), Math.min(remaining, p.particleLimits.maximumWork())));
            used = Math.addExact(parent.workConsumed(), audit.workConsumed());
            if (audit.evidence().isEmpty()) return new Outcome(Optional.empty(), "PARTICLE_" + audit.reason(), audit.detail(), used);
            particles = audit.requireComplete();
        }
        remaining = p.maximumCombinedWork - used;
        if (remaining < 1) return new Outcome(Optional.empty(), "SEDIMENT_WORK_EXHAUSTED", "No sediment-program ownership allowance remains", used);
        var sediment = SparseFinalSedimentQuery.compile(parent, particles, remaining);
        used = Math.addExact(used, sediment.workConsumed());
        if (sediment.program().isEmpty()) return new Outcome(Optional.empty(), "SEDIMENT_" + sediment.reason(), sediment.detail(), used);
        remaining = p.maximumCombinedWork - used;
        if (remaining < 1) return new Outcome(Optional.empty(), "MATERIAL_WORK_EXHAUSTED", "No material-program ownership allowance remains", used);
        var material = GeologicalMaterialQueryProgram.compile(p.materialHistory, remaining);
        used = Math.addExact(used, material.workConsumed());
        if (material.program().isEmpty()) return new Outcome(Optional.empty(), "MATERIAL_WORK_EXHAUSTED", "Material program exceeds remaining shared allowance", used);
        remaining = p.maximumCombinedWork - used;
        if (remaining < 1) return new Outcome(Optional.empty(), "CUBE_WORK_EXHAUSTED", "No cube-source preparation allowance remains", used);
        var cubes = GeologicalCubeMaterialQuery.compile(material.requireComplete(), remaining);
        used = Math.addExact(used, cubes.workConsumed());
        if (cubes.program().isEmpty()) return new Outcome(Optional.empty(), "CUBE_" + cubes.reason(), "Cube-source preparation refused", used);
        var rockQuery = new RockQuery(material.requireComplete(), cubes.requireComplete(), parent.reconstruction().finalField(), p.minimumSourcedY);
        var program = new Program(p.recipe, p.output, parent.reconstruction().finalField(), particles,
                parent.reconstruction().materialLedger(), parent.reconstruction().waterLedger(), rockQuery, sediment.requireComplete(), p.maximumSourceBoundaryGuardMetres, used, stratigraphy, stocks);
        PlanningCancellation.checkpoint();
        return new Outcome(Optional.of(program), "NONE", "QA nodal-prism solid/mass closure only; no final water/native authority", used);
    }
    static RockQuery freezeRockQuery(GeologicalMaterialQueryProgram source, GeologicalCubeMaterialQuery.Program cubes,
                                    SparseHistoryReconstruction.FrozenField field, double minimumSourcedY) {
        Objects.requireNonNull(source); Objects.requireNonNull(cubes); Objects.requireNonNull(field);
        PlanningCancellation.checkpoint();
        if (!source.historyFingerprint().equals(cubes.historyFingerprint()) || !Double.isFinite(minimumSourcedY)
                || minimumSourcedY < -1_000_000 || minimumSourcedY >= 1_000_000)
            throw new IllegalArgumentException("Foreign or unsupported remaining-rock source");
        return new RockQuery(source, cubes, field, minimumSourcedY);
    }
    public record RockPoint(double x, double y, double z, String finalGeometryFingerprint,
                            String queryFingerprint, GeologicalMaterial material) { }
    public record RockProfile(String finalGeometryFingerprint, String queryFingerprint, GeologicalContinuousProfile.Profile profile) { }
    public record CubeLimits(int maximumCandidates, long maximumWork) {
        public CubeLimits {
            if (maximumCandidates < 1 || maximumCandidates > 1_000_000 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid final-rock cube allowance");
        }
    }
    public record RockCubeOutcome(Optional<RockCube> cube, String reason, long workConsumed) {
        public RockCube requireComplete() { return cube.orElseThrow(() -> new IllegalStateException("UNKNOWN final rock cube: " + reason)); }
    }
    public record RockColumnOutcome(Optional<RockColumn> column, String reason, long workConsumed) {
        public RockColumn requireComplete() { return column.orElseThrow(() -> new IllegalStateException("UNKNOWN final rock column: " + reason)); }
    }
    public static final class RockCube {
        private final String finalGeometryFingerprint, queryFingerprint;
        private final GeologicalCubeMaterialQuery.Properties properties;
        private RockCube(RockQuery query, GeologicalCubeMaterialQuery.Properties properties) {
            this(query.field.fingerprint(), query.fingerprint, properties);
        }
        private RockCube(String geometry, String query, GeologicalCubeMaterialQuery.Properties properties) {
            finalGeometryFingerprint = geometry; queryFingerprint = query;
            this.properties = properties;
        }
        public String finalGeometryFingerprint() { return finalGeometryFingerprint; }
        public String queryFingerprint() { return queryFingerprint; }
        public GeologicalCubeMaterialQuery.Properties properties() { return properties; }
        public double rockBulkCubicMetres() { return 1; }
        public double solidCubicMetres() { return properties.solidFraction(); }
        public double massKg() { return properties.massPerBulkCubicMetreKg(); }
        public boolean wholeHistoryMassClosureProved() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    /** One admitted footprint, not a field/solver owner. Only the scalar bed
     * envelope and immutable source reader survive preparation. A column is
     * not a cube result: each height still needs its own source-boundary test. */
    public static final class RockColumn {
        private final int x, z;
        private final double minimumBedrockY, minimumSourcedY;
        private final String geometryFingerprint, queryFingerprint, fingerprint;
        private final GeologicalCubeMaterialQuery.Program source;
        private RockColumn(RockQuery query, int x, int z, double minimumBedrockY) {
            this.x = x; this.z = z; this.minimumBedrockY = minimumBedrockY;
            minimumSourcedY = query.minimumSourcedY; source = query.cubes;
            geometryFingerprint = query.field.fingerprint(); queryFingerprint = query.fingerprint;
            fingerprint = GeologicalHistory.digest(ROCK_COLUMN_VERSION, geometryFingerprint, queryFingerprint,
                    Integer.toString(x), Integer.toString(z), Double.toHexString(minimumBedrockY), Double.toHexString(minimumSourcedY));
        }
        public int x() { return x; }
        public int z() { return z; }
        public String fingerprint() { return fingerprint; }
        public String queryFingerprint() { return queryFingerprint; }
        public String finalGeometryFingerprint() { return geometryFingerprint; }
        public double conservativeMinimumBedrockY() { return minimumBedrockY; }
        public double minimumSourcedY() { return minimumSourcedY; }
        public boolean publicationAuthorized() { return false; }
        /** Demand-driven heterogeneous sources inside a proved WHOLE-ROCK
         * cube. This never substitutes a dominant rock or authorizes native
         * quantization; positive unresolved boundary volume is retained. */
        public RockPartitionOutcome sourcePartition(int y, GeologicalSourcePartition.Limits limits) {
            return sourcePartition(y, limits, 0);
        }
        public RockPartitionOutcome contactSourcePartition(int y, GeologicalSourcePartition.ContactLimits limits) {
            Objects.requireNonNull(limits);
            return sourcePartition(y, limits.refinement(), limits.maximumRationalBits());
        }
        private RockPartitionOutcome sourcePartition(int y, GeologicalSourcePartition.Limits limits, int contactBits) {
            Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (y < -1_000_000 || (long) y + 1 > 1_000_000) throw new IllegalArgumentException("Invalid column source partition");
            if (y < minimumSourcedY) return new RockPartitionOutcome(Optional.empty(), "UNSOURCED_DEPTH", 0);
            if (y + 1d > minimumBedrockY) return new RockPartitionOutcome(Optional.empty(), "ROCK_ENVELOPE_UNRESOLVED", 1);
            if (limits.maximumWork() <= 2) return new RockPartitionOutcome(Optional.empty(), "WORK_EXHAUSTED", 1);
            var remaining = new GeologicalSourcePartition.Limits(limits.maximumDepth(), limits.maximumLeaves(), limits.maximumWork() - 2);
            var split = contactBits == 0 ? GeologicalSourcePartition.partition(source, x, y, z, remaining)
                    : GeologicalSourcePartition.partitionContacts(source, x, y, z, new GeologicalSourcePartition.ContactLimits(remaining, contactBits));
            if (split.partition().isEmpty()) return new RockPartitionOutcome(Optional.empty(), split.reason(), 1 + split.workConsumed());
            var result = new RockPartition(geometryFingerprint, queryFingerprint, split.requireComplete());
            PlanningCancellation.checkpoint(); return new RockPartitionOutcome(Optional.of(result), "NONE", 2 + split.workConsumed());
        }
        public RockCubeOutcome cube(int y, long maximumWork) {
            PlanningCancellation.checkpoint();
            if (maximumWork < 1 || y < -1_000_000 || (long) y + 1 > 1_000_000)
                throw new IllegalArgumentException("Invalid column cube coordinates/allowance");
            if (y < minimumSourcedY) return new RockCubeOutcome(Optional.empty(), "UNSOURCED_DEPTH", 0);
            if (y + 1d > minimumBedrockY) return new RockCubeOutcome(Optional.empty(), "ROCK_ENVELOPE_UNRESOLVED", 1);
            if (maximumWork <= 2) return new RockCubeOutcome(Optional.empty(), "WORK_EXHAUSTED", 1);
            var material = source.cube(x, y, z, maximumWork - 2);
            long used = 1 + material.workConsumed();
            if (material.properties().isEmpty()) return new RockCubeOutcome(Optional.empty(), "MATERIAL_" + material.reason(), used);
            var cube = new RockCube(geometryFingerprint, queryFingerprint, material.requireComplete());
            PlanningCancellation.checkpoint();
            return new RockCubeOutcome(Optional.of(cube), "NONE", used + 1);
        }
    }
    public static final class RockPartition {
        private final String geometryFingerprint, queryFingerprint;
        private final GeologicalSourcePartition.Partition sources;
        private RockPartition(String geometryFingerprint, String queryFingerprint, GeologicalSourcePartition.Partition sources) {
            this.geometryFingerprint = geometryFingerprint; this.queryFingerprint = queryFingerprint; this.sources = sources;
        }
        public String finalGeometryFingerprint() { return geometryFingerprint; }
        public String queryFingerprint() { return queryFingerprint; }
        public GeologicalSourcePartition.Partition sources() { return sources; }
        public boolean wholeCubeRockOccupancyProved() { return true; }
        public boolean wholeHistoryMassClosureProved() { return false; }
        public boolean nativeQuantizationPerformed() { return false; }
        public boolean publicationAuthorized() { return false; }
    }
    public record RockPartitionOutcome(Optional<RockPartition> partition, String reason, long workConsumed) {
        public RockPartition requireComplete() { return partition.orElseThrow(() -> new IllegalStateException("UNKNOWN rock source partition: " + reason)); }
    }
    private static final class CubeQueryHalt extends RuntimeException {
        final String reason;
        CubeQueryHalt(String reason) { this.reason = reason; }
    }
    /** Executable source identity clipped to evolved BEDROCK, not loose cover.
     * Separate cube/column operations conservatively admit local homogeneous
     * source properties, not whole-history mass closure or native authority. */
    public static final class RockQuery {
        private final GeologicalMaterialQueryProgram source;
        private final GeologicalCubeMaterialQuery.Program cubes;
        private final SparseHistoryReconstruction.FrozenField field;
        private final double minimumSourcedY;
        private final String fingerprint;
        private RockQuery(GeologicalMaterialQueryProgram source, GeologicalCubeMaterialQuery.Program cubes,
                          SparseHistoryReconstruction.FrozenField field, double minimumSourcedY) {
            this.source = source; this.cubes = cubes; this.field = field; this.minimumSourcedY = minimumSourcedY;
            fingerprint = GeologicalHistory.digest(ROCK_QUERY_VERSION, ROCK_COLUMN_VERSION, source.fingerprint(), cubes.fingerprint(), field.fingerprint(), Double.toString(minimumSourcedY));
        }
        public String fingerprint() { return fingerprint; }
        public String sourceHistoryFingerprint() { return source.historyFingerprint(); }
        public String finalGeometryFingerprint() { return field.fingerprint(); }
        public double minimumSourcedY() { return minimumSourcedY; }
        public boolean publicationAuthorized() { return false; }
        /** Consume the already-admitted immutable phase footprint, not another
         * clipping traversal. Integer cube tops need only floor(minimumBed).
         * The phase constructor is private; matching hashes alone are not the
         * origin of this geometry fact. */
        RockColumnOutcome columnFromPhases(SparseFinalPhaseColumnPlan.Plan phases, long maximumWork) {
            Objects.requireNonNull(phases); PlanningCancellation.checkpoint();
            if (maximumWork < 1) throw new IllegalArgumentException("Positive shared-footprint allowance required");
            if (!field.fingerprint().equals(phases.finalGeometryFingerprint()))
                return new RockColumnOutcome(Optional.empty(), "SOURCE_MISMATCH", 0);
            long work = 1L + phases.pureIntervals().size();
            if (work > maximumWork) return new RockColumnOutcome(Optional.empty(), "WORK_EXHAUSTED", 0);
            double minimum = com.geolab.worldgen.height.TallWorldSpec.MIN_Y;
            for (var interval : phases.pureIntervals())
                if (interval.phase() == SparseFinalPhaseColumnPlan.Phase.ROCK) minimum = interval.maxYExclusive();
            var column = new RockColumn(this, phases.x(), phases.z(), minimum); PlanningCancellation.checkpoint();
            return new RockColumnOutcome(Optional.of(column), "NONE", work);
        }
        /** Source-property proof ONLY. The joint owner supplies exact cut
         * occupancy; bypassing the whole-rock envelope grants no occupancy. */
        GeologicalCubeMaterialQuery.Outcome cutCubeSourceProperties(int x,int y,int z,long maximumWork) {
            PlanningCancellation.checkpoint();
            if(maximumWork<1)throw new IllegalArgumentException("Positive source-property allowance required");
            if(y<minimumSourcedY)return new GeologicalCubeMaterialQuery.Outcome(Optional.empty(),GeologicalCubeMaterialQuery.Reason.SOURCE_UNKNOWN,0);
            return cubes.cube(x,y,z,maximumWork);
        }
        /** Source partition ONLY; the selected stock-roof observer must
         * intersect these boxes with its independently proved occupancy. */
        GeologicalSourcePartition.Outcome cutCubeSourcePartition(int x,int y,int z,GeologicalSourcePartition.ContactLimits limits) {
            Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
            if(y<minimumSourcedY)return new GeologicalSourcePartition.Outcome(Optional.empty(),"UNSOURCED_DEPTH",0);
            return GeologicalSourcePartition.partitionContacts(cubes,x,y,z,limits);
        }
        RockColumnOutcome columnFromCertifiedPhases(com.geolab.worldgen.natural.SparseCertifiedPhaseColumnPlan.Plan phases,long maximumWork) {
            Objects.requireNonNull(phases);PlanningCancellation.checkpoint();
            if(maximumWork<1)throw new IllegalArgumentException("Positive shared exact-footprint allowance required");
            if(!field.fingerprint().equals(phases.finalGeometryFingerprint()))return new RockColumnOutcome(Optional.empty(),"SOURCE_MISMATCH",0);
            var column=new RockColumn(this,phases.x(),phases.z(),phases.conservativePureRockTopExclusive());
            PlanningCancellation.checkpoint();return new RockColumnOutcome(Optional.of(column),"NONE",1);
        }
        public RockColumnOutcome column(int x, int z, CubeLimits limits) {
            Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (x < -30_000_000 || (long) x + 1 > 30_000_000 || z < -30_000_000 || (long) z + 1 > 30_000_000)
                throw new IllegalArgumentException("Final rock column exceeds source coordinates");
            long[] used = {0};
            java.util.function.LongConsumer work = n -> {
                PlanningCancellation.checkpoint();
                if (n < 0 || n > limits.maximumWork() - used[0]) throw new CubeQueryHalt("WORK_EXHAUSTED");
                used[0] += n;
            };
            try {
                var patches = field.surfaceFootprint(x, z, work, count -> {
                    if (count > limits.maximumCandidates()) throw new CubeQueryHalt("STRUCTURE_LIMIT");
                });
                double minimumBed = Double.POSITIVE_INFINITY;
                for (var patch : patches) { work.accept(1); minimumBed = Math.min(minimumBed, patch.sourceTriangleMinimumBedrockYMetres()); }
                if (!Double.isFinite(minimumBed)) return new RockColumnOutcome(Optional.empty(), "SUPPORT_UNKNOWN", used[0]);
                work.accept(1);
                var column = new RockColumn(this, x, z, minimumBed); PlanningCancellation.checkpoint();
                return new RockColumnOutcome(Optional.of(column), "NONE", used[0]);
            } catch (CubeQueryHalt halt) { return new RockColumnOutcome(Optional.empty(), halt.reason, used[0]); }
            catch (IllegalArgumentException unsupported) { return new RockColumnOutcome(Optional.empty(), "SUPPORT_UNKNOWN", used[0]); }
        }
        /** Geometry and source-property tests share ONE query allowance. The
         * original-triangle bed minimum is conservative, not a centre sample. */
        public RockCubeOutcome cube(int x, int y, int z, CubeLimits limits) {
            Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
            if (x < -30_000_000 || (long) x + 1 > 30_000_000 || z < -30_000_000 || (long) z + 1 > 30_000_000
                    || y < -1_000_000 || (long) y + 1 > 1_000_000)
                throw new IllegalArgumentException("Final rock cube exceeds source coordinates");
            if (y < minimumSourcedY) return new RockCubeOutcome(Optional.empty(), "UNSOURCED_DEPTH", 0);
            long[] used = {0};
            java.util.function.LongConsumer work = n -> {
                PlanningCancellation.checkpoint();
                if (n < 0 || n > limits.maximumWork() - used[0]) throw new CubeQueryHalt("WORK_EXHAUSTED");
                used[0] += n;
            };
            try {
                var patches = field.surfaceFootprint(x, z, work, count -> {
                    if (count > limits.maximumCandidates()) throw new CubeQueryHalt("STRUCTURE_LIMIT");
                });
                for (var patch : patches) {
                    work.accept(1);
                    if (y + 1d > patch.sourceTriangleMinimumBedrockYMetres())
                        return new RockCubeOutcome(Optional.empty(), "ROCK_ENVELOPE_UNRESOLVED", used[0]);
                }
                if (limits.maximumWork() - used[0] <= 1) throw new CubeQueryHalt("WORK_EXHAUSTED");
                var material = cubes.cube(x, y, z, limits.maximumWork() - used[0] - 1);
                used[0] = Math.addExact(used[0], material.workConsumed());
                if (material.properties().isEmpty()) return new RockCubeOutcome(Optional.empty(), "MATERIAL_" + material.reason(), used[0]);
                work.accept(1);
                var cube = new RockCube(this, material.requireComplete()); PlanningCancellation.checkpoint();
                return new RockCubeOutcome(Optional.of(cube), "NONE", used[0]);
            } catch (CubeQueryHalt halted) { return new RockCubeOutcome(Optional.empty(), halted.reason, used[0]); }
            catch (IllegalArgumentException unsupported) { return new RockCubeOutcome(Optional.empty(), "SUPPORT_UNKNOWN", used[0]); }
        }
        public RockPoint at(double x, double y, double z) {
            PlanningCancellation.checkpoint(); var bed = field.sample(x, z);
            if (!Double.isFinite(y) || y < minimumSourcedY || y >= bed.bedrockYMetres())
                throw new IllegalArgumentException("Point is not within sourced remaining bedrock; no cover/air/unsourced rock fallback");
            return new RockPoint(x, y, z, field.fingerprint(), fingerprint, source.sample(x, y, z));
        }
        public RockProfile profile(double x, double z, double lowY, int maximumIntervals, java.util.function.LongConsumer work) {
            PlanningCancellation.checkpoint(); var bed = field.sample(x, z);
            if (!Double.isFinite(lowY) || lowY < minimumSourcedY || lowY >= bed.bedrockYMetres())
                throw new IllegalArgumentException("Remaining profile exceeds sourced bedrock support");
            var profile = source.profile(x, z, lowY, bed.bedrockYMetres(), maximumIntervals, work);
            return new RockProfile(field.fingerprint(), fingerprint, profile);
        }
    }

    /** No declaration, source, history, mesh, transfers or solver state is retained. */
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final StagedMetrePatch.Bounds output;
        private final SparseHistoryReconstruction.FrozenField field;
        private final SparseRockProvenance.Evidence particles;
        private final SparseHistoryReconstruction.MaterialLedger solids;
        private final SparseHistoryReconstruction.WaterLedger historicalWater;
        private final RockQuery rockQuery;
        private final SparseFinalSedimentQuery.Program sedimentQuery;
        private final Optional<SparseSedimentStratigraphy.Program> sedimentStratigraphy;
        private final Optional<SparseSedimentStratigraphy.StockProgram> sedimentStocks;
        private final double maximumSourceBoundaryGuardMetres;
        private final long workConsumed;
        private final String fingerprint;
        private Program(ResolvedRecipe recipe, StagedMetrePatch.Bounds output, SparseHistoryReconstruction.FrozenField field,
                        SparseRockProvenance.Evidence particles, SparseHistoryReconstruction.MaterialLedger solids,
                        SparseHistoryReconstruction.WaterLedger historicalWater, RockQuery rockQuery,
                        SparseFinalSedimentQuery.Program sedimentQuery, double guard, long work,
                        Optional<SparseSedimentStratigraphy.Program> sedimentStratigraphy, Optional<SparseSedimentStratigraphy.StockProgram> sedimentStocks) {
            this.recipe = recipe; this.output = output; this.field = field; this.particles = particles; this.solids = solids;
            this.historicalWater = historicalWater; maximumSourceBoundaryGuardMetres = guard; workConsumed = work;
            this.rockQuery = rockQuery;
            this.sedimentQuery = sedimentQuery;
            this.sedimentStratigraphy = sedimentStratigraphy;
            this.sedimentStocks = sedimentStocks;
            var originalFingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, EVIDENCE, recipe.fingerprint().hex(), field.fingerprint(),
                    particles.fingerprint(), solids.toString(), historicalWater.toString(), rockQuery.fingerprint(), sedimentQuery.fingerprint(), Double.toString(guard), Long.toString(work));
            var stratifiedFingerprint = sedimentStratigraphy.map(s -> GeologicalHistory.digest(STRATIFIED_MODEL, SparseSedimentStratigraphy.EXECUTOR,
                    originalFingerprint, s.fingerprint())).orElse(originalFingerprint);
            fingerprint = sedimentStocks.map(s -> GeologicalHistory.digest(recipe.algorithmVersion(), SparseSedimentStratigraphy.STOCK_EXECUTOR,
                    stratifiedFingerprint, s.fingerprint())).orElse(stratifiedFingerprint);
        }
        public ResolvedRecipe recipe() { return recipe; }
        public String fingerprint() { return fingerprint; }
        public SparseRockProvenance.Evidence particles() { return particles; }
        public Optional<SparseSedimentStratigraphy.Program> sedimentStratigraphy() { return sedimentStratigraphy; }
        public Optional<SparseSedimentStratigraphy.StockProgram> sedimentStocks() { return sedimentStocks; }
        public SparseHistoryReconstruction.MaterialLedger solids() { return solids; }
        public SparseHistoryReconstruction.WaterLedger historicalWater() { return historicalWater; }
        public long workConsumed() { return workConsumed; }
        public double maximumSourceBoundaryGuardMetres() { return maximumSourceBoundaryGuardMetres; }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public RockQuery rockQuery() { return rockQuery; }
        public RockColumnOutcome rockColumn(int x, int z, CubeLimits limits) {
            sample(x, z); sample(Math.nextDown(x + 1d), Math.nextDown(z + 1d));
            return rockQuery.column(x, z, limits);
        }
        public RockCubeOutcome rockCube(int x, int y, int z, CubeLimits limits) {
            sample(x, z); sample(Math.nextDown(x + 1d), Math.nextDown(z + 1d));
            return rockQuery.cube(x, y, z, limits);
        }
        public SparseFinalSedimentQuery.Program sedimentQuery() { return sedimentQuery; }
        public SparseFinalSedimentQuery.Outcome sedimentInventory(int minX, int minZ, int width, int depth, SparseFinalSedimentQuery.Limits limits) {
            if (width < 1 || depth < 1) throw new IllegalArgumentException("Positive sediment footprint required");
            double maxX = (double) minX + width, maxZ = (double) minZ + depth;
            sample(minX, minZ); sample(Math.nextDown(maxX), Math.nextDown(maxZ));
            return sedimentQuery.inventory(minX, minZ, maxX, maxZ, limits);
        }
        public RockPoint rockAt(double x, double y, double z) {
            sample(x, z); return rockQuery.at(x, y, z);
        }
        public RockProfile rockProfile(double x, double z, double lowY, int maximumIntervals, java.util.function.LongConsumer work) {
            sample(x, z); return rockQuery.profile(x, z, lowY, maximumIntervals, work);
        }
        public SparseHistoryReconstruction.Column sample(double x, double z) {
            PlanningCancellation.checkpoint();
            if (!Double.isFinite(x) || !Double.isFinite(z) || x < output.minX() || z < output.minZ()
                    || x >= (long) output.minX() + output.width() || z >= (long) output.minZ() + output.depth())
                throw new IllegalArgumentException("Outside causal rock output; no extrapolation");
            return field.sample(x, z);
        }
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing causal rock identity/evidence");
    }
}
