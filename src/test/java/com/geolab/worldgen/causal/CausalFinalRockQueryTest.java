package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

/** Original full history as identity oracle, clipped to executed final bed. */
public final class CausalFinalRockQueryTest {
    private static long checks;
    private static final AtomicInteger BOUNDARIES = new AtomicInteger();
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "final-rock-query-explicit-laboratory-exterior"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            BOUNDARIES.incrementAndGet(); return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed laboratory history boundary only");
        }
    };
    public static void main(String[] args) throws Exception {
        var declaration = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var prepared = CausalRockEvolutionCompiler.prepare(declaration, LAB);
        var outcome = CausalRockEvolutionCompiler.finish(prepared); var program = outcome.requireComplete();
        var history = declaration.geology().declaration().history();
        check(program.recipe().modules().containsKey("evolved-rock-material-query"), "new executable capability has explicit recipe version");
        check(program.rockQuery().sourceHistoryFingerprint().equals(history.fingerprint()) && !program.rockQuery().publicationAuthorized(), "real source identity, no authority shortcut");
        int profiles = 0, deposits = 0, changed = 0;
        int boundaries = BOUNDARIES.get();
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            double px = x + .5, pz = z + .5; var terrain = program.sample(px, pz);
            var work = new AtomicLong();
            var result = program.rockProfile(px, pz, declaration.minimumSourcedY(), 1000, work::addAndGet);
            var reference = GeologicalContinuousProfile.compile(history, px, pz, declaration.minimumSourcedY(), terrain.bedrockYMetres(), 1000);
            check(result.profile().equals(reference) && work.get() == reference.workConsumed(), "entire final clipped material profile equals original full-history oracle");
            check(result.finalGeometryFingerprint().equals(prepared.parent().reconstruction().finalField().fingerprint())
                    && result.queryFingerprint().equals(program.rockQuery().fingerprint()), "source profile binds this exact executed bed/query");
            for (var interval : result.profile().intervals()) for (double f : new double[]{.125, .5, .875}) {
                double y = interval.lowY() + f * (interval.highY() - interval.lowY());
                var point = program.rockAt(px, y, pz);
                check(point.material().equals(history.sample(px, y, pz)) && point.material().equals(interval.rock()), "full dense interval material/properties/orientation oracle");
                check(point.finalGeometryFingerprint().equals(result.finalGeometryFingerprint()) && point.queryFingerprint().equals(result.queryFingerprint()), "point and profile share evolved geometry binding");
            }
            rejects(IllegalArgumentException.class, () -> program.rockAt(px, terrain.bedrockYMetres(), pz));
            if (terrain.surfaceYMetres() > terrain.bedrockYMetres()) {
                double y = terrain.bedrockYMetres() + (terrain.surfaceYMetres() - terrain.bedrockYMetres()) / 2;
                rejects(IllegalArgumentException.class, () -> program.rockAt(px, y, pz)); deposits++;
            }
            profiles++;
        }
        for (var node : prepared.parent().mesh().nodes()) {
            if (node.xMetres() < -48 || node.xMetres() >= 16 || node.zMetres() < -48 || node.zMetres() >= 16) continue;
            double bed = prepared.parent().evolution().node(node.id()).bedrockYMetres();
            if (bed < node.bedrockYMetres()) {
                double removedY = bed + (node.bedrockYMetres() - bed) / 2;
                history.sample(node.xMetres(), removedY, node.zMetres());
                rejects(IllegalArgumentException.class, () -> program.rockAt(node.xMetres(), removedY, node.zMetres())); changed++;
            }
        }
        check(deposits > 0 && changed > 0, "positive deposited and removed regions, not inert geometry");
        check(BOUNDARIES.get() == boundaries, "demanded material does not rerun boundary/source generation");
        double x = -15.5, z = -15.5, low = declaration.minimumSourcedY();
        var reference = program.rockProfile(x, z, low, 1000, n -> { });
        program.rockProfile(.5, .5, low, 1000, n -> { });
        check(reference.equals(program.rockProfile(x, z, low, 1000, n -> { })), "A-B-A read-only material query");
        rejects(IllegalArgumentException.class, () -> program.rockProfile(x, z, low - 1, 1000, n -> { }));
        rejects(IllegalArgumentException.class, () -> program.rockAt(x, low - 1, z));
        rejects(IllegalArgumentException.class, () -> program.rockAt(16, low + 1, 0));
        rejects(IllegalArgumentException.class, () -> program.rockProfile(16, 0, low, 1000, n -> { }));
        var checkpoints = new AtomicInteger();
        PlanningCancellation.run(() -> { checkpoints.incrementAndGet(); return false; }, () -> program.rockProfile(x, z, low, 1000, n -> { }));
        for (int at : new int[]{1, checkpoints.get() / 2, checkpoints.get() - 1}) {
            var sites = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                    () -> program.rockProfile(x, z, low, 1000, n -> { })));
        }
        check(reference.equals(program.rockProfile(x, z, low, 1000, n -> { })), "cancelled source queries leave no partial or mutable program state");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<CausalRockEvolutionCompiler.RockProfile>>of(
                    () -> program.rockProfile(x, z, low, 1000, n -> { }), () -> program.rockProfile(x, z, low, 1000, n -> { }));
            for (var value : pool.invokeAll(jobs)) check(value.get().equals(reference), "concurrent immutable material identity");
        }
        var exact = CausalRockEvolutionTest.fixture(outcome.workConsumed(), 10_000_000, 4096);
        check(CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(exact, LAB)).complete(), "exact full combined source/evolution/audit/material allowance");
        var lowBudget = CausalRockEvolutionTest.fixture(outcome.workConsumed() - 1, 10_000_000, 4096);
        var refused = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(lowBudget, LAB));
        check(!refused.complete() && refused.reason().equals("CUBE_WORK_EXHAUSTED") && refused.workConsumed() <= lowBudget.maximumCombinedWork(), "cube-source ownership is not extra off-budget preparation");
        var wet = CausalRockWaterCompiler.finish(CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(declaration,
                new com.geolab.worldgen.natural.SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800)), LAB), List.of(), List.of()).requireComplete();
        check(wet.rockProfile(x, z, low, 1000, n -> { }).profile().equals(reference.profile()), "wet program retains same evolved rock instead of treating water bed as lithology");
        var manifest = CausalRockComponentCompiler.Manifest.from(declaration, Optional.empty());
        var component = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, declaration.output(), LAB), List.of()).requireComplete();
        check(component.rockProfile(x, z, low, 1000, n -> { }).profile().equals(reference.profile()), "shared component retains source material capability");
        System.out.println("CAUSAL_FINAL_ROCK_QUERY_OK checks=" + checks + " profiles=" + profiles + " deposit_columns=" + deposits
                + " removed_nodes=" + changed + " source_full_identity=true evolved_bed=true sediment_not_intact_rock=true"
                + " combined_budget=true original_history_retained=false native=false cube_mass_closure=false full_chunk_throughput=UNMEASURED");
    }
    private static void check(boolean condition, String detail) { checks++; if (!condition) throw new AssertionError(detail); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), "Expected " + type + ", got " + failure); return; }
        throw new AssertionError("Expected " + type);
    }
}
