package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.ResolvedRecipe;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseRockProvenance;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeMap;

/** QA-only sequence: accepted sourced-rock evolution, particle closure, then
 * quasi-static finite water on the exact changed final PL bed. Water is not
 * fed back into historical erosion; no transient/grain hydraulics are implied. */
public final class CausalRockWaterCompiler {
    public static final String MODEL = "causal-geological-eroded-pl-finite-water-v1";
    public static final String EXECUTOR = "causal-rock-final-water-compiler-v1";
    public static final String EVIDENCE = "causal-rock-particle-final-water-closure-v1";
    private CausalRockWaterCompiler() { }

    public record Declaration(CausalRockEvolutionCompiler.Declaration rock, SparseFinalHydrology.Limits waterLimits) {
        public Declaration { Objects.requireNonNull(rock); Objects.requireNonNull(waterLimits); }
    }
    public static final class Prepared {
        private final ResolvedRecipe recipe;
        private final CausalRockEvolutionCompiler.Prepared rock;
        private final SparseFinalHydrology.Limits limits;
        private final long maximumCombinedWork;
        private Prepared(ResolvedRecipe recipe, CausalRockEvolutionCompiler.Prepared rock, Declaration d) {
            this.recipe = recipe; this.rock = rock; limits = d.waterLimits(); maximumCombinedWork = d.rock().maximumCombinedWork();
        }
        public ResolvedRecipe recipe() { return recipe; }
        public NaturalSparseParentPlan.Result parent() { return rock.parent(); }
    }
    public static Prepared prepare(Declaration d, CausalWetCompiler.Exterior exterior) {
        Objects.requireNonNull(d); PlanningCancellation.checkpoint();
        var rock = CausalRockEvolutionCompiler.prepare(d.rock(), exterior);
        var r = rock.recipe(); var modules = new TreeMap<>(r.modules());
        modules.put("standing-water", SparseFinalHydrology.VERSION);
        modules.put("joint-phase-source-query", CausalJointColumnQuery.VERSION);
        var recipe = ResolvedRecipe.resolve(r.scope(), r.seed(), MODEL, "qa-only/" + EXECUTOR, modules,
                Map.of("rock-recipe", r.fingerprint().hex(), "water-limits", d.waterLimits().toString(),
                        "combined-work", Long.toString(d.rock().maximumCombinedWork())));
        return new Prepared(recipe, rock, d);
    }
    public record Outcome(Optional<Program> program, String reason, String detail, long workConsumed) {
        public Outcome { program = Objects.requireNonNull(program); Objects.requireNonNull(reason); Objects.requireNonNull(detail); }
        public boolean complete() { return program.isPresent(); }
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN causal rock/water: " + reason + ": " + detail));
        }
    }
    public static Outcome finish(Prepared p, List<SparseFinalHydrology.WaterReceipt> additionalWater,
                                 List<SparseFinalHydrology.BoundarySupport> finalBoundary) {
        Objects.requireNonNull(p); Objects.requireNonNull(additionalWater); Objects.requireNonNull(finalBoundary);
        PlanningCancellation.checkpoint();
        var rock = CausalRockEvolutionCompiler.finish(p.rock);
        if (!rock.complete()) return new Outcome(Optional.empty(), "ROCK_" + rock.reason(), rock.detail(), rock.workConsumed());
        long remaining = p.maximumCombinedWork - rock.workConsumed();
        if (remaining <= 0) return new Outcome(Optional.empty(), "COMBINED_WORK_EXHAUSTED", "No final-water allowance remains", rock.workConsumed());
        var l = p.limits;
        if ((long) additionalWater.size() + finalBoundary.size() > Math.min(remaining, l.maximumWork()))
            return new Outcome(Optional.empty(), "WATER_WORK_EXHAUSTED", "Input exceeds remaining allowance before ownership copy", rock.workConsumed());
        var limits = new SparseFinalHydrology.Limits(l.maximumNodes(), l.maximumTriangles(), Math.min(remaining, l.maximumWork()),
                l.maximumHeadIterations(), l.relativeVolumeTolerance(), l.maximumHeadMetres());
        var water = SparseFinalHydrology.solve(p.parent(), additionalWater, finalBoundary, limits);
        long used = Math.addExact(rock.workConsumed(), water.workConsumed());
        if (water.status() != SparseFinalHydrology.Status.COMPLETE)
            return new Outcome(Optional.empty(), "WATER_" + water.reason(), water.detail(), used);
        var program = new Program(p.recipe, rock.requireComplete(), water, used);
        PlanningCancellation.checkpoint();
        return new Outcome(Optional.of(program), "NONE", "Sourced-rock history and final finite water; no feedback/native publication", used);
    }

    public record Sample(SparseHistoryReconstruction.Column terrain, SparseFinalHydrology.WaterColumn water) { }
    public record ChunkView(int chunkX, int chunkZ, String programFingerprint, List<Sample> columns) {
        public ChunkView { columns = List.copyOf(columns); if (columns.size() != 256) throw new IllegalArgumentException("Incomplete QA chunk"); }
    }
    /** Rock and water share the same immutable final field; neither owns solver scratch. */
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final CausalRockEvolutionCompiler.Program rock;
        private final SparseFinalHydrology.Result water;
        private final long workConsumed;
        private final String fingerprint;
        private Program(ResolvedRecipe recipe, CausalRockEvolutionCompiler.Program rock, SparseFinalHydrology.Result water, long work) {
            this.recipe = recipe; this.rock = rock; this.water = water; workConsumed = work;
            fingerprint = GeologicalHistory.digest(MODEL, EXECUTOR, EVIDENCE, recipe.fingerprint().hex(), rock.fingerprint(),
                    water.fingerprint(), Long.toString(work));
        }
        public ResolvedRecipe recipe() { return recipe; }
        public String fingerprint() { return fingerprint; }
        public long workConsumed() { return workConsumed; }
        public double maximumSourceBoundaryGuardMetres() { return rock.maximumSourceBoundaryGuardMetres(); }
        public String finalGeometryFingerprint() { return water.finalGeometryFingerprint(); }
        public SparseRockProvenance.Evidence particles() { return rock.particles(); }
        public SparseHistoryReconstruction.MaterialLedger solids() { return rock.solids(); }
        public SparseHistoryReconstruction.WaterLedger historicalWater() { return rock.historicalWater(); }
        public SparseFinalHydrology.Ledger finalWater() { return water.ledger(); }
        public List<SparseFinalHydrology.Lake> lakes() { return water.lakes(); }
        public List<SparseFinalHydrology.Export> exports() { return water.exports(); }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeBlockQuantizationPerformed() { return false; }
        public CausalRockEvolutionCompiler.RockCubeOutcome rockCube(int x, int y, int z, CausalRockEvolutionCompiler.CubeLimits limits) {
            return rock.rockCube(x, y, z, limits);
        }
        public CausalRockEvolutionCompiler.RockColumnOutcome rockColumn(int x, int z, CausalRockEvolutionCompiler.CubeLimits limits) {
            return rock.rockColumn(x, z, limits);
        }
        public com.geolab.worldgen.natural.SparseFinalSedimentQuery.Outcome sedimentInventory(int minX, int minZ, int width, int depth,
                com.geolab.worldgen.natural.SparseFinalSedimentQuery.Limits limits) {
            return rock.sedimentInventory(minX, minZ, width, depth, limits);
        }
        public CausalRockEvolutionCompiler.RockPoint rockAt(double x, double y, double z) { return rock.rockAt(x, y, z); }
        public CausalRockEvolutionCompiler.RockProfile rockProfile(double x, double z, double lowY, int maximumIntervals,
                                                                  java.util.function.LongConsumer work) {
            return rock.rockProfile(x, z, lowY, maximumIntervals, work);
        }
        public Sample sample(double x, double z) {
            return new Sample(rock.sample(x, z), water.sample(x, z));
        }
        public ChunkView realize(int chunkX, int chunkZ) {
            PlanningCancellation.checkpoint();
            int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
            rock.sample(minX + .5, minZ + .5); rock.sample(minX + 15.5, minZ + 15.5);
            var columns = new ArrayList<Sample>(256);
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) columns.add(sample(minX + x + .5, minZ + z + .5));
            PlanningCancellation.checkpoint(); return new ChunkView(chunkX, chunkZ, fingerprint, columns);
        }
        /** Request-local water intents bind the SAME changed final bed. Rock
         * and sediment voxel compatibility still needs a separate joint gate. */
        public SparseFinalWaterVoxelPlan.Outcome waterIntents(int chunkX, int chunkZ, SparseFinalWaterVoxelPlan.Limits limits) {
            PlanningCancellation.checkpoint();
            int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
            int lastX = Math.addExact(minX, 15), lastZ = Math.addExact(minZ, 15);
            rock.sample(minX + .5, minZ + .5); rock.sample(lastX + .5, lastZ + .5);
            return SparseFinalWaterVoxelPlan.compile(water,
                    new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(minX, minZ, 16, 16), limits);
        }
        /** Physical unit-footprint phases, not a native block or a new water
         * inventory. The output bound remains distinct from parent support. */
        public SparseFinalPhaseColumnPlan.Outcome phaseColumn(int x, int z, SparseFinalPhaseColumnPlan.Limits limits) {
            PlanningCancellation.checkpoint();
            rock.sample(x + .5, z + .5);
            return SparseFinalPhaseColumnPlan.compile(water, x, z, limits);
        }
        public CausalJointColumnQuery.Outcome jointColumn(int x, int z, CausalJointColumnQuery.Limits limits) {
            PlanningCancellation.checkpoint();
            rock.sample(x, z); rock.sample(Math.nextDown(x + 1d), Math.nextDown(z + 1d));
            return CausalJointColumnQuery.compile(water, rock.rockQuery(), rock.sedimentQuery(), x, z, limits);
        }
        public SparseFinalPhaseColumnPlan.ChunkOutcome phaseChunk(int chunkX, int chunkZ, SparseFinalPhaseColumnPlan.Limits limits) {
            PlanningCancellation.checkpoint();
            int minX = Math.multiplyExact(chunkX, 16), minZ = Math.multiplyExact(chunkZ, 16);
            int lastX = Math.addExact(minX, 15), lastZ = Math.addExact(minZ, 15);
            rock.sample(minX + .5, minZ + .5); rock.sample(lastX + .5, lastZ + .5);
            return SparseFinalPhaseColumnPlan.compileChunk(water, chunkX, chunkZ, limits);
        }
    }
}
