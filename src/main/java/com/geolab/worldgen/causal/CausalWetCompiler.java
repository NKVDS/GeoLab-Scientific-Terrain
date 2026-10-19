package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.ResolvedRecipe;
import com.geolab.worldgen.contract.WorldScope;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** QA-only geological node source -> fixed PL bed -> finite standing water.
 * PL interpolation is an explicit NEW model, not exact sinusoidal-bed reuse.
 * This chain grants neither rock/deposit provenance nor native publication.
 * Boundary producers must supply evidence; a work rectangle is not a divide. */
public final class CausalWetCompiler {
    public static final String MODEL = "causal-geological-pl-finite-water-v1";
    public static final String EXECUTOR = "causal-geological-sparse-compiler-v1";
    public static final String EVIDENCE = "causal-geological-sparse-water-closure-v1";
    private CausalWetCompiler() { }

    /** Homogeneous prescribed climate; all bed-changing operators are excluded.
     * The existing solver treats detached bedrock volume as solid volume and
     * cannot yet close a porous geological-rock/mass history for this model. */
    public record Forcing(double rainfallMetresPerYear, double runoffFraction,
                          SparseLandscapeEvolution.Parameters parameters) {
        public Forcing {
            Objects.requireNonNull(parameters);
            if (!Double.isFinite(rainfallMetresPerYear) || rainfallMetresPerYear < 0
                    || !Double.isFinite(runoffFraction) || runoffFraction < 0 || runoffFraction > 1)
                throw new IllegalArgumentException("Invalid causal water forcing");
            if (parameters.diffusivitySquareMetresPerYear() != 0 || parameters.streamErodibility() != 0
                    || parameters.transportConcentration() != 0)
                throw new IllegalArgumentException("Causal wet v1 is fixed-bed; porous rock erosion/transport is unproved");
        }
    }

    /** Invoked only during preparation; never retained by a completed program. */
    public interface Exterior {
        String fingerprint();
        NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery query);
    }

    public record Declaration(CausalDryProgram geology, String epoch, long approvalEpoch,
                              StagedMetrePatch.Bounds supportRequest, Forcing forcing,
                              SparseLandscapeEvolution.Plan evolution,
                              NaturalSparseParentPlan.Limits parentLimits,
                              SparseFinalHydrology.Limits waterLimits, long maximumCombinedWork) {
        public Declaration {
            Objects.requireNonNull(geology); text(epoch); Objects.requireNonNull(supportRequest);
            Objects.requireNonNull(forcing); Objects.requireNonNull(evolution);
            Objects.requireNonNull(parentLimits); Objects.requireNonNull(waterLimits);
            if (approvalEpoch < 0 || maximumCombinedWork < 1)
                throw new IllegalArgumentException("Invalid causal wet identity/budget");
            var domain = geology.declaration().outputDomain();
            if (!domain.contains(supportRequest.minX(), supportRequest.minZ())
                    || !domain.contains((long) supportRequest.minX() + supportRequest.width(),
                            (long) supportRequest.minZ() + supportRequest.depth()))
                throw new IllegalArgumentException("Requested water output lacks geological support");
        }
    }

    /** Stage-local diagnostic owner. Caller releases this after finish; it is
     * deliberately not a field of Program, an observation, or a global cache. */
    public static final class Prepared {
        private final ResolvedRecipe recipe;
        private final NaturalSparseParentPlan.Result parent;
        private final StagedMetrePatch.Bounds output;
        private final SparseFinalHydrology.Limits limits;
        private final long maximumCombinedWork;
        private Prepared(ResolvedRecipe recipe, NaturalSparseParentPlan.Result parent, Declaration d) {
            this.recipe = recipe; this.parent = parent; output = d.supportRequest();
            limits = d.waterLimits(); maximumCombinedWork = d.maximumCombinedWork();
        }
        public ResolvedRecipe recipe() { return recipe; }
        public NaturalSparseParentPlan.Result parent() { return parent; }
    }

    public static Prepared prepare(Declaration d, Exterior exterior) {
        Objects.requireNonNull(d); Objects.requireNonNull(exterior); text(exterior.fingerprint());
        PlanningCancellation.checkpoint();
        var modules = new TreeMap<>(d.geology().approval().recipe().modules());
        modules.put("standing-water", SparseFinalHydrology.VERSION);
        modules.put("finite-runoff-routing", SparseLandscapeEvolution.VERSION);
        var recipe = ResolvedRecipe.resolve(WorldScope.REGIONAL_ALPINE, d.geology().declaration().seed(), MODEL,
                "qa-only/" + EXECUTOR, modules, Map.of("geology", d.geology().fingerprint(), "epoch", d.epoch(),
                        "approval-epoch", Long.toString(d.approvalEpoch()), "output", d.supportRequest().toString(),
                        "forcing", d.forcing().toString(), "evolution", d.evolution().fingerprint(),
                        "parent-limits", d.parentLimits().toString(), "water-limits", d.waterLimits().toString(),
                        "combined-work", Long.toString(d.maximumCombinedWork()), "exterior", exterior.fingerprint()));
        var identity = new NaturalSparseParentPlan.Identity(d.geology().declaration().seed(), MODEL,
                recipe.fingerprint().hex(), d.geology().fingerprint(), d.approvalEpoch());
        int spacing = d.parentLimits().spacingMetres();
        var source = new NaturalSparseParentPlan.Source() {
            @Override public String fingerprint() { return recipe.fingerprint().hex(); }
            @Override public String hostFingerprint() { return d.geology().fingerprint(); }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
                PlanningCancellation.checkpoint();
                double x = key.xMetres(spacing), z = key.zMetres(spacing);
                double bed = d.geology().surfaceY(x, z);
                var rock = d.geology().declaration().history().sample(x, Math.nextDown(bed), z);
                return new NaturalSparseParentPlan.NodeData(bed, 0, rock.properties().porosity(),
                        d.forcing().rainfallMetresPerYear(), d.forcing().runoffFraction(), d.forcing().parameters());
            }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
                PlanningCancellation.checkpoint();
                return Objects.requireNonNull(exterior.witness(query));
            }
        };
        var l = d.parentLimits();
        var limits = new NaturalSparseParentPlan.Limits(spacing, l.maximumNodes(),
                Math.min(l.maximumWork(), d.maximumCombinedWork()), l.maximumExpansions());
        // Demand windows do not participate in physical support or its identity.
        var parent = NaturalSparseParentPlan.compile(identity,
                List.of(new NaturalSparseParentPlan.Window("physical-support-request", d.supportRequest())),
                source, d.evolution(), limits);
        PlanningCancellation.checkpoint();
        return new Prepared(recipe, parent, d);
    }

    public record Outcome(Optional<Program> program, String reason, String detail, long workConsumed) {
        public Outcome { program = Objects.requireNonNull(program); text(reason); text(detail); }
        public boolean complete() { return program.isPresent(); }
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN causal water: " + reason + ": " + detail));
        }
    }

    public static Outcome finish(Prepared prepared, List<SparseFinalHydrology.WaterReceipt> additionalWater,
                                 List<SparseFinalHydrology.BoundarySupport> finalBoundary) {
        Objects.requireNonNull(prepared); Objects.requireNonNull(additionalWater);
        Objects.requireNonNull(finalBoundary); PlanningCancellation.checkpoint();
        var parent = prepared.parent;
        if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE)
            return new Outcome(Optional.empty(), "PARENT_" + parent.reason(), parent.detail(), parent.workConsumed());
        long remaining = prepared.maximumCombinedWork - parent.workConsumed();
        if (remaining <= 0)
            return new Outcome(Optional.empty(), "COMBINED_WORK_EXHAUSTED", "No water-stage allowance remains", parent.workConsumed());
        var l = prepared.limits;
        if ((long) additionalWater.size() + finalBoundary.size() > Math.min(l.maximumWork(), remaining))
            return new Outcome(Optional.empty(), "WATER_WORK_EXHAUSTED", "Input ownership exceeds the remaining allowance before copying", parent.workConsumed());
        var limits = new SparseFinalHydrology.Limits(l.maximumNodes(), l.maximumTriangles(),
                Math.min(l.maximumWork(), remaining), l.maximumHeadIterations(),
                l.relativeVolumeTolerance(), l.maximumHeadMetres());
        var water = SparseFinalHydrology.solve(parent, additionalWater, finalBoundary, limits);
        PlanningCancellation.checkpoint();
        long work = Math.addExact(parent.workConsumed(), water.workConsumed());
        if (water.status() != SparseFinalHydrology.Status.COMPLETE)
            return new Outcome(Optional.empty(), "WATER_" + water.reason(), water.detail(), work);
        var program = new Program(prepared.recipe, prepared.output, parent.reconstruction().finalField(), water,
                parent.reconstruction().materialLedger(), parent.reconstruction().waterLedger(),
                parent.evolution().fingerprint(), work);
        PlanningCancellation.checkpoint();
        return new Outcome(Optional.of(program), "NONE", "QA water/bed queries only; no native/material publication", work);
    }

    public record Sample(SparseHistoryReconstruction.Column terrain, SparseFinalHydrology.WaterColumn water) { }
    public record ChunkView(int chunkX, int chunkZ, String programFingerprint, List<Sample> columns) {
        public ChunkView { columns = List.copyOf(columns); if (columns.size() != 256) throw new IllegalArgumentException("Incomplete QA chunk"); }
    }

    /** No mesh, execution, historical node arrays, source, declaration or callback
     * survives here. The water result shares this immutable final field. */
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final StagedMetrePatch.Bounds output;
        private final SparseHistoryReconstruction.FrozenField field;
        private final SparseFinalHydrology.Result water;
        private final SparseHistoryReconstruction.MaterialLedger solids;
        private final SparseHistoryReconstruction.WaterLedger historicalWater;
        private final String executionFingerprint, fingerprint;
        private final long workConsumed;
        private Program(ResolvedRecipe recipe, StagedMetrePatch.Bounds output,
                        SparseHistoryReconstruction.FrozenField field, SparseFinalHydrology.Result water,
                        SparseHistoryReconstruction.MaterialLedger solids,
                        SparseHistoryReconstruction.WaterLedger historicalWater, String executionFingerprint, long work) {
            this.recipe = recipe; this.output = output; this.field = field; this.water = water;
            this.solids = solids; this.historicalWater = historicalWater;
            this.executionFingerprint = executionFingerprint; workConsumed = work;
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, EVIDENCE, recipe.fingerprint().hex(),
                    field.fingerprint(), water.fingerprint(), solids.toString(), historicalWater.toString(),
                    executionFingerprint, Long.toString(work));
        }
        public ResolvedRecipe recipe() { return recipe; }
        public String fingerprint() { return fingerprint; }
        public String finalGeometryFingerprint() { return field.fingerprint(); }
        public String executionFingerprint() { return executionFingerprint; }
        public long workConsumed() { return workConsumed; }
        public SparseHistoryReconstruction.MaterialLedger solids() { return solids; }
        public SparseHistoryReconstruction.WaterLedger historicalWater() { return historicalWater; }
        public SparseFinalHydrology.Ledger finalWater() { return water.ledger(); }
        public List<SparseFinalHydrology.Lake> lakes() { return water.lakes(); }
        public List<SparseFinalHydrology.Export> exports() { return water.exports(); }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public Sample sample(double x, double z) {
            checkSupport(x, z); PlanningCancellation.checkpoint();
            return new Sample(field.sample(x, z), water.sample(x, z));
        }
        public ChunkView realize(int chunkX, int chunkZ) {
            PlanningCancellation.checkpoint();
            int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
            checkSupport(minX + .5, minZ + .5); checkSupport(minX + 15.5, minZ + 15.5);
            var columns = new ArrayList<Sample>(256);
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                columns.add(sample(minX + x + .5, minZ + z + .5));
            PlanningCancellation.checkpoint();
            return new ChunkView(chunkX, chunkZ, fingerprint, columns);
        }
        private void checkSupport(double x, double z) {
            if (!Double.isFinite(x) || !Double.isFinite(z) || x < output.minX() || z < output.minZ()
                    || x >= (long) output.minX() + output.width() || z >= (long) output.minZ() + output.depth())
                throw new IllegalArgumentException("Outside causal water output; no extrapolation");
        }
    }

    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing causal water identity/evidence");
    }
}
