package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicInteger;

/** Same evolved bed, complete1m footprint and full source-property cube. */
public final class CausalFinalRockCubeTest {
    private static long checks;
    private static final CausalRockEvolutionCompiler.CubeLimits LIMITS = new CausalRockEvolutionCompiler.CubeLimits(1000, 10000);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "rock-cube-explicit-laboratory-history"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Test historical wall, not a natural divide");
        }
    };
    public static void main(String[] args) {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var prepared = CausalRockEvolutionCompiler.prepare(d, LAB);
        var program = CausalRockEvolutionCompiler.finish(prepared).requireComplete();
        var history = d.geology().declaration().history(); int admitted = 0, unresolved = 0;
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            var outcome = program.rockCube(x, 1100, z, LIMITS);
            if (outcome.cube().isEmpty()) { unresolved++; continue; }
            admitted++; var cube = outcome.requireComplete(); var p = cube.properties(); var reference = p.referenceMaterial();
            check(cube.finalGeometryFingerprint().equals(program.rockQuery().finalGeometryFingerprint()) && cube.queryFingerprint().equals(program.rockQuery().fingerprint()), "actual complete-cube source and SAME final field binding");
            check(!cube.publicationAuthorized() && !cube.wholeHistoryMassClosureProved(), "local continuous source mass is not a whole-history nodal-prism closure or world approval");
            for (double fz : new double[]{0, .333, .666, .999}) for (double fx : new double[]{0, .333, .666, .999}) for (double fy : new double[]{0, .333, .666, .999}) {
                check(program.sample(x + fx, z + fz).bedrockYMetres() >= 1101, "whole queried cube is below independently observed final bed");
                var actual = history.sample(x + fx, 1100 + fy, z + fz);
                check(actual.unitId().equals(reference.unitId()) && actual.properties().equals(reference.properties()) && actual.alteration().equals(reference.alteration()), "dense original-history source identity in every admitted final rock cube");
                close(cube.solidCubicMetres(), 1 - actual.properties().porosity(), "one bulk cube, source pore-adjusted solid");
                close(cube.massKg(), cube.solidCubicMetres() * actual.properties().grainDensityKgM3(), "whole-cube homogeneous property mass integral");
            }
        }
        check(admitted > 3000 && unresolved > 0, "positive whole-cube and boundary-refined coverage");
        var result = program.rockCube(-20, 1100, -20, LIMITS); var expected = result.requireComplete();
        check(program.rockCube(-20, 1100, -20, new CausalRockEvolutionCompiler.CubeLimits(1000, result.workConsumed())).cube().isPresent(), "exact shared geometry/source/output allowance");
        var shortWork = program.rockCube(-20, 1100, -20, new CausalRockEvolutionCompiler.CubeLimits(1000, result.workConsumed() - 1));
        check(shortWork.cube().isEmpty() && shortWork.reason().contains("WORK_EXHAUSTED") && shortWork.workConsumed() < result.workConsumed(), "one-short query has no partial cube authority");
        check(program.rockCube(-20, 1100, -20, new CausalRockEvolutionCompiler.CubeLimits(1, 10000)).reason().equals("STRUCTURE_LIMIT"), "footprint candidate admission remains inside same limit");
        check(program.rockCube(-20, 999, -20, LIMITS).reason().equals("UNSOURCED_DEPTH"), "native construction reserve is not sourced rock");
        int top = (int) Math.floor(program.sample(-19.5, -19.5).bedrockYMetres());
        check(program.rockCube(-20, top, -20, LIMITS).reason().equals("ROCK_ENVELOPE_UNRESOLVED"), "surface/cover cube cannot borrow a centre-point rock identity");
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> program.rockCube(-20, 1100, -20, LIMITS));
        for (int at : new int[]{1, sites.get() / 2, sites.get() - 1}) {
            var count = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= at, () -> program.rockCube(-20, 1100, -20, LIMITS)));
        }
        check(program.rockCube(-20, 1100, -20, LIMITS).requireComplete().properties().referenceMaterial().equals(expected.properties().referenceMaterial()), "cancelled whole-cube query retry");
        var waterLimits = new com.geolab.worldgen.natural.SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
        var wet = CausalRockWaterCompiler.finish(CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(d, waterLimits), LAB), List.of(), List.of()).requireComplete();
        check(wet.rockCube(-20, 1100, -20, LIMITS).requireComplete().properties().referenceMaterial().equals(expected.properties().referenceMaterial()), "water shares final-rock property cube");
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.empty());
        var component = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, d.output(), LAB), List.of()).requireComplete();
        check(component.rockCube(-20, 1100, -20, LIMITS).requireComplete().properties().referenceMaterial().equals(expected.properties().referenceMaterial()), "shared physical component retains same source cube");
        System.out.println("CAUSAL_FINAL_ROCK_CUBE_OK checks=" + checks + " admitted=" + admitted + " unresolved=" + unresolved
                + " whole_footprint=true source_property_homogeneity=true continuous_normals_preserved=true one_query_budget=true"
                + " whole_history_mass_closure=false mixed_cells=false native=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 1e-10 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message); }
    private static void check(boolean ok, String message) { checks++; if (!ok) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) { try { action.run(); } catch (Throwable e) { check(type.isInstance(e), "Expected " + type + ", got " + e); return; } throw new AssertionError("Expected " + type); }
}
