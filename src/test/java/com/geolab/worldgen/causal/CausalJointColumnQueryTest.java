package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalPhaseColumnPlan;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;
import java.util.Optional;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Joint facts from independently compiled original phases/rock/source stocks;
 * all unknown vertical sediment allocations remain explicit constraints. */
public final class CausalJointColumnQueryTest {
    private static long checks;
    private static final AtomicInteger BOUNDARIES = new AtomicInteger();
    private static final CausalJointColumnQuery.Limits LIMITS = new CausalJointColumnQuery.Limits(4000, 4000, 4_000_000);
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(1000, 4000, 4_000_000, 96, 1e-10, 1800);
    private static final CausalWetCompiler.Exterior LAB = new CausalWetCompiler.Exterior() {
        @Override public String fingerprint() { return "joint-source-explicit-laboratory-history"; }
        @Override public NaturalSparseParentPlan.BoundaryWitness witness(NaturalSparseParentPlan.BoundaryQuery q) {
            BOUNDARIES.incrementAndGet(); return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed test history, not a natural divide");
        }
    };
    public static void main(String[] args) throws Exception {
        var d = CausalRockEvolutionTest.fixture(10_000_000, 10_000_000, 4096);
        var prepared = CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(d, WATER), LAB);
        var wet = CausalRockWaterCompiler.finish(prepared, List.of(), List.of()).requireComplete();
        var field = prepared.parent().reconstruction().finalField();
        int before = BOUNDARIES.get(), rock = 0, air = 0, water = 0, mixed = 0, sediment = 0, sourceUnresolved = 0, rawRefusals = 0;
        CausalJointColumnQuery.Plan deposited = null; int depositedY = 0;
        for (int z = -48; z < 16; z++) for (int x = -48; x < 16; x++) {
            var result = wet.jointColumn(x, z, LIMITS); var plan = result.requireComplete();
            var phases = wet.phaseColumn(x, z, new SparseFinalPhaseColumnPlan.Limits(4000, 4_000_000)).requireComplete();
            check(plan.finalGeometryFingerprint().equals(wet.finalGeometryFingerprint()) && plan.phaseAccounting().equals(phases.accounting()), "one actual changed final bed; no independent rock/water overlay");
            check(!plan.publicationAuthorized(), "joint facts are not world approval");
            for (var interval : phases.pureIntervals()) {
                if (interval.phase() != SparseFinalPhaseColumnPlan.Phase.AIR && interval.phase() != SparseFinalPhaseColumnPlan.Phase.WATER) continue;
                int high = Math.min(interval.maxYExclusive(), interval.minY() + 17);
                var run = plan.fluidAirRange(interval.minY(), high, 100000);
                var range = run.range().orElseThrow();
                check(range.minY() == interval.minY() && range.maxYExclusive() == high && range.planFingerprint().equals(plan.fingerprint())
                        && range.executionRecipe().equals(CausalJointColumnQuery.RANGE_EXECUTOR)
                        && !range.publicationAuthorized(), "whole-range original-triangle containment and source ownership");
                for (int y = interval.minY(); y < high; y++) {
                    var reference = plan.cell(y, 100000).requireComplete(); var first = range.firstCube(); var actual = reference.phases();
                    check(range.materialResolution() == reference.materialResolution() && reference.unresolvedObligations().isEmpty()
                            && first.coveredAreaSquareMetres() == actual.coveredAreaSquareMetres()
                            && first.rockBulkCubicMetres() == actual.rockBulkCubicMetres() && first.sedimentBulkCubicMetres() == actual.sedimentBulkCubicMetres()
                            && first.waterByLakeCubicMetres().equals(actual.waterByLakeCubicMetres()) && first.airCubicMetres() == actual.airCubicMetres(),
                            "pure interval facts match every original per-cell raw volume bitwise; not a sampled admission");
                }
                check(plan.fluidAirRange(interval.minY(), high, run.workConsumed()).range().isPresent(), "exact range allowance");
                check(plan.fluidAirRange(interval.minY(), high, run.workConsumed() - 1).range().isEmpty(), "one-short range exposes no partial proof");
            }
            var heights = new TreeSet<Integer>(List.of(999, 1001, 1100, 1500));
            int surface = (int) Math.floor(wet.sample(x + .5, z + .5).terrain().bedrockYMetres());
            for (int y = surface - 2; y <= surface + 2; y++) heights.add(y);
            for (var interval : phases.pureIntervals())
                if (interval.phase() == SparseFinalPhaseColumnPlan.Phase.WATER || interval.phase() == SparseFinalPhaseColumnPlan.Phase.AIR) heights.add(interval.minY());
            for (int y : heights) {
                var expected = phases.measureCube(y, 100000).requireComplete();
                var observed = plan.cell(y, 100000);
                if (negative(expected)) {
                    rawRefusals++;
                    check(observed.cell().isEmpty() && observed.reason().equals("NEGATIVE_RAW_PHASE"), "raw negative phases refuse; no clamping or tolerance-based material authority");
                    continue;
                }
                var actual = observed.requireComplete();
                check(actual.phases().equals(expected), "all raw four-phase cube facts unchanged");
                check(!actual.publicationAuthorized() && !actual.nativeBlockQuantizationPerformed(), "uncertain phases never become native blocks");
                switch (actual.materialResolution()) {
                    case INTACT_ROCK -> {
                        rock++; var reference = wet.rockCube(x, y, z, new CausalRockEvolutionCompiler.CubeLimits(4000, 100000)).requireComplete();
                        var r = actual.intactRock().orElseThrow();
                        check(r.properties().referenceMaterial().equals(reference.properties().referenceMaterial())
                                && r.properties().normalEnvelope().equals(reference.properties().normalEnvelope())
                                && r.massKg() == reference.massKg() && r.queryFingerprint().equals(reference.queryFingerprint()), "reused phase footprint has original full source and local mass");
                    }
                    case AIR -> air++;
                    case WATER -> water++;
                    case UNRESOLVED -> sourceUnresolved++;
                }
                if (expected.completePhase().isEmpty()) {
                    mixed++; check(actual.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.MIXED_NATIVE_REPRESENTATION), "mixed cut cells retain their native obligation");
                }
                if (expected.rockBulkCubicMetres() > 0 && expected.completePhase().orElse(null) != SparseFinalPhaseColumnPlan.Phase.ROCK)
                    check(actual.intactRock().isEmpty(), "mixed rock fractions cannot borrow a whole-cube source");
                if (actual.sediment().isPresent()) {
                    deposited = plan; depositedY = y;
                    sediment++; validateSediment(actual.sediment().orElseThrow(), plan.wholeColumnSedimentInventory().orElseThrow());
                    check(actual.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_VERTICAL_SOURCES)
                            && actual.unresolvedObligations().contains(CausalJointColumnQuery.Obligation.SEDIMENT_GRAINS), "packing and mass cannot manufacture grains or vertical sources");
                    close(actual.sediment().orElseThrow().nominalSolidCubicMetres(), expected.sedimentBulkCubicMetres() * .65, "declared uniform packing is separate from source mixing");
                }
            }
            if (x % 16 == 0 && z % 16 == 0) slicedMass(plan, wet, field, x, z);
        }
        check(rock > 3000 && water > 0 && air > 3000 && mixed > 0 && sediment > 0 && sourceUnresolved > 0,
                "positive rock/water/air/mixed/sediment/unknown coverage: " + rock + "/" + water + "/" + air + "/" + mixed + "/" + sediment + "/" + sourceUnresolved);
        check(rawRefusals > 0, "real underwater roundoff refusal is covered instead of hidden");
        check(BOUNDARIES.get() == before, "joint observations never rerun history or exterior closure");
        var baseline = wet.jointColumn(-20, -20, LIMITS); var plan = baseline.requireComplete();
        check(plan.fluidAirRange(1100, 1116, 100000).reason().equals("NO_PURE_FLUID_AIR_RANGE"), "rock occupancy is never fluid-air range authority");
        cancellation(() -> plan.fluidAirRange(2000, 2016, 100000));
        rejects(IllegalArgumentException.class, () -> plan.fluidAirRange(2000, 2000, 100000));
        check(wet.jointColumn(-20, -20, new CausalJointColumnQuery.Limits(4000, 4000, baseline.workConsumed())).plan().isPresent(), "exact shared phase/source/inventory preparation allowance");
        check(wet.jointColumn(-20, -20, new CausalJointColumnQuery.Limits(4000, 4000, baseline.workConsumed() - 1)).plan().isEmpty(), "one-short preparation exposes no partially joint plan");
        check(wet.jointColumn(-20, -20, new CausalJointColumnQuery.Limits(1, 4000, 4_000_000)).plan().isEmpty(), "indexed candidate cap before retention");
        var cell = plan.cell(1100, 100000);
        check(reference(cell.requireComplete()).equals(reference(plan.cell(1100, cell.workConsumed()).requireComplete())), "exact cell allowance");
        check(plan.cell(1100, cell.workConsumed() - 1).cell().isEmpty(), "one-short cell returns no partial facts");
        cancellation(() -> wet.jointColumn(-20, -20, LIMITS)); cancellation(() -> plan.cell(1100, 100000));
        var sedimentPlan = java.util.Objects.requireNonNull(deposited); int sedimentY = depositedY;
        cancellation(() -> wet.jointColumn(sedimentPlan.x(), sedimentPlan.z(), LIMITS));
        cancellation(() -> sedimentPlan.cell(sedimentY, 100000));
        var deposit = sedimentPlan.cell(sedimentY, 100000);
        check(reference(deposit.requireComplete()).equals(reference(sedimentPlan.cell(sedimentY, deposit.workConsumed()).requireComplete())), "exact sediment-component query allowance");
        check(sedimentPlan.cell(sedimentY, deposit.workConsumed() - 1).cell().isEmpty(), "one-short sediment query does not expose partial constraints");
        rejects(UnsupportedOperationException.class, () -> deposit.requireComplete().sediment().orElseThrow().sourceConstraints().clear());
        check(plan.fingerprint().equals(wet.jointColumn(-20, -20, LIMITS).requireComplete().fingerprint()), "cancelled preparation/query retries preserve identity");
        wet.jointColumn(0, 0, LIMITS);
        check(plan.fingerprint().equals(wet.jointColumn(-20, -20, LIMITS).requireComplete().fingerprint()), "A-B-A observation order independence");
        try (var pool = Executors.newFixedThreadPool(2)) {
            for (var value : pool.invokeAll(List.<java.util.concurrent.Callable<String>>of(
                    () -> reference(plan.cell(1100, 100000).requireComplete()), () -> reference(plan.cell(1100, 100000).requireComplete()))))
                check(value.get().equals(reference(cell.requireComplete())), "concurrent immutable joint observations");
        }
        rejects(UnsupportedOperationException.class, () -> cell.requireComplete().unresolvedObligations().clear());
        var manifest = CausalRockComponentCompiler.Manifest.from(d, Optional.of(WATER));
        var shared = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(manifest, d.output(), LAB), List.of()).requireComplete();
        check(shared.jointColumn(-20, -20, LIMITS).requireComplete().cell(1100, 100000).requireComplete().materialResolution() == CausalJointColumnQuery.MaterialResolution.INTACT_ROCK, "shared component exposes actual joint query");
        var disabled = CausalRockComponentCompiler.Manifest.from(d, Optional.empty());
        var dry = CausalRockComponentCompiler.finish(CausalRockComponentCompiler.prepare(disabled, d.output(), LAB), List.of()).requireComplete();
        check(dry.jointColumn(-20, -20, LIMITS).reason().equals("WATER_CAPABILITY_UNAVAILABLE")
                && !dry.recipe().modules().containsKey("joint-phase-source-query"), "inactive water capability is not fabricated dry water or active joint work");
        var foreign = new CausalRockEvolutionCompiler.Declaration(d.geology(), d.epoch(), d.approvalEpoch(), d.output(), d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(0, d.forcing().runoffFraction(), d.forcing().sedimentPorosity(), d.forcing().parameters()),
                d.evolution(), d.parentLimits(), d.maximumSegments(), d.particleLimits(), d.maximumCombinedWork());
        var other = CausalRockEvolutionCompiler.finish(CausalRockEvolutionCompiler.prepare(foreign, LAB)).requireComplete();
        var actualWater = SparseFinalHydrology.solve(prepared.parent(), List.of(), List.of(), WATER);
        check(CausalJointColumnQuery.compile(actualWater, other.rockQuery(), other.sedimentQuery(), -20, -20, LIMITS).reason().equals("SOURCE_MISMATCH"), "foreign changed bed and source cannot join via matching coordinates");
        mixedDensity(d);
        System.out.println("CAUSAL_JOINT_COLUMN_QUERY_OK checks=" + checks + " columns=4096 intact_rock=" + rock + " air=" + air + " water=" + water
                + " mixed=" + mixed + " sediment_cells=" + sediment + " source_unresolved=" + sourceUnresolved
                + " negative_raw_refusals=" + rawRefusals
                + " same_footprint=true actual_packing=true source_allocations_known=false grains=false native=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void validateSediment(CausalJointColumnQuery.SedimentConstraints facts, com.geolab.worldgen.natural.SparseFinalSedimentQuery.Inventory column) {
        check(!facts.sourceAllocationsKnown() && !facts.intactSourceFabricInherited() && !facts.spendableInventory()
                && !facts.formalFloatingPointEnclosure(), "constraints are not vertical lithification, extra stock or a formal numeric proof");
        double q = facts.nominalSolidCubicMetres(), total = column.sourcedSolidCubicMetres();
        for (var range : facts.sourceConstraints()) {
            var original = column.components().stream().filter(s -> s.id().equals(range.componentId())).findFirst().orElseThrow();
            // This independently chosen proportional allocation is just ONE
            // feasible arrangement; it is not the production vertical law.
            double part = Math.min(q, total) * original.solidCubicMetres() / total;
            check(range.minimumSolidCubicMetres() <= part && range.maximumSolidCubicMetres() >= part, "real source stock permits this independent feasible allocation");
            check(range.sourceRock().equals(original.sourceRock()), "source rock is provenance, not loose fabric");
        }
        check(facts.nominalMinimumMassKg() <= facts.nominalMaximumMassKg(), "density-based mass interval remains ordered");
    }
    private static void slicedMass(CausalJointColumnQuery.Plan plan, CausalRockWaterCompiler.Program wet,
                                   SparseHistoryReconstruction.FrozenField field, int x, int z) {
        // Original triangle height extrema, not a centre-height window.
        var phases = wet.phaseColumn(x, z, new SparseFinalPhaseColumnPlan.Limits(4000, 4_000_000)).requireComplete();
        double minimum = Double.POSITIVE_INFINITY, maximum = Double.NEGATIVE_INFINITY;
        for (var patch : field.surfaceFootprint(x, z, n -> { })) {
            minimum = Math.min(minimum, patch.sourceTriangleMinimumBedrockYMetres());
            maximum = Math.max(maximum, patch.sourceTriangleMaximumSurfaceYMetres());
        }
        int low = (int) Math.floor(minimum), high = (int) Math.ceil(maximum);
        double solid = 0, knownMass = 0; boolean allAdmitted = true;
        for (int y = low; y < high; y++) {
            var observed = plan.cell(y, 100000);
            if (observed.cell().isEmpty()) {
                check(negative(phases.measureCube(y, 100000).requireComplete()) && observed.reason().equals("NEGATIVE_RAW_PHASE"), "unknown sliced cell is explicitly withheld, never fabricated");
                allAdmitted = false; continue;
            }
            var cell = observed.requireComplete();
            if (cell.sediment().isPresent()) {
                var facts = cell.sediment().orElseThrow(); solid += facts.nominalSolidCubicMetres();
                knownMass += facts.densityIndependentOfVerticalSourcesMassKg().orElseThrow();
            }
        }
        if (!allAdmitted) return;
        close(solid, phases.accounting().sedimentSolidCubicMetres(), "fully admitted sliced cells preserve whole-column geometric solid, not stock per cell");
        if (plan.wholeColumnSedimentInventory().isPresent())
            close(knownMass, plan.wholeColumnSedimentInventory().orElseThrow().sourcedMassKg(), "common density makes local mass independent of unknown vertical sources");
    }
    private static void mixedDensity(CausalRockEvolutionCompiler.Declaration d) {
        var declaration = d.geology().declaration(); var h = declaration.history(); var old = h.intrusions().getFirst();
        var r = old.rock(); var p = r.properties();
        var rock = new GeologicalMaterial(r.unitId(), r.lithology(), r.origin(), new GeologicalMaterial.Properties(2700, p.porosity(), p.conductivityMPerS(), p.resistance(), p.jointDensity(), p.calibration()), r.structure(), r.alteration());
        var intrusion = new GeologicalHistory.Intrusion(old.id(), old.body(), old.supply(), old.accommodation(), old.cooling(), old.emplacementOrder(), old.coolingOrder(), rock);
        var history = new GeologicalHistory(h.parent(), h.layers(), List.of(intrusion), h.paleoSurfaceY(), h.frame(), List.of(), List.of());
        var s = declaration.stripping();
        var geology = CausalDryCompiler.compile(new CausalDryCompiler.Declaration(declaration.seed(), declaration.epoch(), history, declaration.historicalSupport(), declaration.outputDomain(),
                new CausalDryCompiler.Stripping(s.id(), s.order(), .099875, s.years(), s.receiverId(), s.receiverCapacityKg()), declaration.requiredCapabilities()));
        var strong = new CausalRockEvolutionCompiler.Declaration(geology, d.epoch(), d.approvalEpoch(), d.output(), d.minimumSourcedY(),
                new CausalRockEvolutionCompiler.Forcing(1, .8, .35, new SparseLandscapeEvolution.Parameters(0, 1000, .1, 0)),
                d.evolution(), d.parentLimits(), d.maximumSegments(), d.particleLimits(), d.maximumCombinedWork());
        var wet = CausalRockWaterCompiler.finish(CausalRockWaterCompiler.prepare(new CausalRockWaterCompiler.Declaration(strong, WATER), LAB), List.of(), List.of()).requireComplete();
        int found = 0;
        for (int z = -48; z < 16 && found < 8; z++) for (int x = -48; x < 16 && found < 8; x++) {
            var plan = wet.jointColumn(x, z, LIMITS).requireComplete();
            if (plan.wholeColumnSedimentInventory().isEmpty()) continue;
            var stock = plan.wholeColumnSedimentInventory().orElseThrow();
            if (stock.components().stream().map(c -> c.sourceRock().properties().grainDensityKgM3()).distinct().count() < 2) continue;
            int top = (int) Math.floor(wet.sample(x + .5, z + .5).terrain().bedrockYMetres());
            for (int y = top - 2; y <= top + 2; y++) {
                var observed = plan.cell(y, 100000);
                if (observed.cell().isEmpty()) {
                    check(observed.reason().equals("NEGATIVE_RAW_PHASE"), "mixed-density cell uncertainty stays explicit"); continue;
                }
                var cell = observed.requireComplete();
                if (cell.sediment().isEmpty()) continue;
                var facts = cell.sediment().orElseThrow(); validateSediment(facts, stock);
                check(facts.densityIndependentOfVerticalSourcesMassKg().isEmpty() && facts.nominalMinimumMassKg() < facts.nominalMaximumMassKg(), "mixed source densities cannot invent a unique per-height mass"); found++;
            }
        }
        check(found > 0, "positive mixed-density partial-height deposit constraints");
        System.out.println("CAUSAL_JOINT_MIXED_DENSITY_OK cells=" + found + " vertical_sources_assumed=false exact_mass_fabricated=false");
    }
    static String reference(CausalJointColumnQuery.Cell cell) {
        return cell.phases() + "/" + cell.materialResolution() + "/" + cell.unresolvedObligations()
                + "/" + cell.intactRock().map(r -> r.properties().referenceMaterial() + "/" + Double.toHexString(r.massKg())).orElse("NO_ROCK")
                + "/" + cell.sediment().map(s -> Double.toHexString(s.nominalSolidCubicMetres()) + "/" + Double.toHexString(s.nominalMinimumMassKg())
                + "/" + Double.toHexString(s.nominalMaximumMassKg()) + "/" + s.densityIndependentOfVerticalSourcesMassKg()
                + "/" + Double.toHexString(s.numericalSlackSolidCubicMetres()) + "/" + s.sourceConstraints()).orElse("NO_SEDIMENT");
    }
    private static boolean negative(SparseFinalPhaseColumnPlan.Cube cube) {
        return cube.rockBulkCubicMetres() < 0 || cube.sedimentBulkCubicMetres() < 0 || cube.waterCubicMetres() < 0 || cube.airCubicMetres() < 0
                || cube.waterByLakeCubicMetres().values().stream().anyMatch(v -> v < 0);
    }
    private static void cancellation(java.util.function.Supplier<?> action) {
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, action);
        for (int at : new int[]{1, Math.max(1, sites.get() / 2), sites.get() - 1}) {
            var count = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= at, action));
        }
    }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + " / " + b); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), "Expected " + type + ", got " + e); return; } throw new AssertionError("Expected " + type);
    }
}
