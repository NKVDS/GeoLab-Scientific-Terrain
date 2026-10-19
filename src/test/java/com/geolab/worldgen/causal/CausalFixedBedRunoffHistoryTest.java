package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual inventory -> existing lower-star/finite-PL water solve, with no
 * arbitrary stock/receipt constructor and no fabricated hydraulic cut walls. */
public final class CausalFixedBedRunoffHistoryTest {
    private static long checks;
    private static int historyCheckpoints, waterCheckpoints;
    private static double lowRainResidual;
    private static final int S = 16;
    private static final NodeKey SEED = new NodeKey(-2, -2, NodeKind.CORNER);
    private static final CausalFixedBedCatchments.Limits DISCOVERY = new CausalFixedBedCatchments.Limits(8000, 30_000, 4_000_000);
    private static final CausalFixedBedGeometry.Limits GEOMETRY = new CausalFixedBedGeometry.Limits(8000, 50_000, 100_000, 30_000, 20_000_000);
    private static final CausalFixedBedRunoffHistory.Limits LIMITS = new CausalFixedBedRunoffHistory.Limits(8000, 32_000, 8_000_000);
    private static final SparseFinalHydrology.Limits WATER = SparseFinalHydrology.Limits.conservative();
    private static final SparseLandscapeEvolution.Plan PLAN = new SparseLandscapeEvolution.Plan(List.of(
            new SparseLandscapeEvolution.Epoch("rain", 2, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)),
            new SparseLandscapeEvolution.Epoch("later", 3, .25, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
            new SparseLandscapeEvolution.Limits(8000, 32_000, 32, 4_000_000, 1, 1e-8, .2, 1e-8));
    private record Fixture(CausalDryProgram geology, CausalRockEvolutionCompiler.Forcing forcing,
                           CausalFixedBedCatchments.Component component, CausalFixedBedGeometry.Geometry geometry,
                           CausalFixedBedRunoffHistory.History history) { }

    public static void main(String[] args) throws Exception {
        var f = fixture(true, .01, SEED);
        historicalOracle(f);
        var result = waterOracle(f);
        climateAndObservations(f, result);
        dryFlatAndSpill(f);
        bindingAndBudgets(f, result);
        orderAndOwnership(f, result);
        cancellation(f, result);
        System.out.println("CAUSAL_FIXED_BED_RUNOFF_HISTORY_OK checks=" + checks + " nodes=" + f.component.nodes().size()
                + " geometry_vertices=" + f.geometry.vertices().size() + " triangles=" + f.geometry.pieces().size()
                + " history_work=" + f.history.workConsumed() + " final_water_work=" + result.workConsumed()
                + " retained_m3=" + f.history.ledger().retainedRunoffCubicMetres() + " lakes=" + result.lakes().size()
                + " history_checkpoints=" + historyCheckpoints + " water_checkpoints=" + waterCheckpoints
                + " low_rain_residual_m3=" + lowRainResidual
                + " actual_history=true finite_stock=true exact_pl_storage=true hydraulic_cut_walls=false"
                + " exterior_hydraulic_inflow_closed=false native=false full_visible_chunks_per_second=UNMEASURED");
    }

    private static void historicalOracle(Fixture f) {
        double area = 0;
        for (var n : f.component.nodes()) area += (n.key().kind() == NodeKind.CORNER ? 2.0 / 3 : 1.0 / 3) * S * S;
        double rain = area * f.forcing.rainfallMetresPerYear() * (2 + 3 * .25), stock = rain * .6;
        close(f.history.ledger().rainfallCubicMetres(), rain, 1e-12, "full control-area finite rain from ordered actual epochs");
        close(f.history.ledger().nonRunoffCubicMetres(), rain * .4, 1e-12, "nonrunoff remains excluded");
        close(f.history.ledger().retainedRunoffCubicMetres(), stock, 1e-12, "finite executed runoff, not a rate credited as stock");
        check(f.history.ledger().boundaryInflowCubicMetres() == 0 && f.history.ledger().outletExportCubicMetres() == 0,
                "no invented historical import or export");
        check(f.history.retainedByGeometryVertex().size() == 1, "strict routed component has one actual stocked sink");
        var sink = f.component.sink(); long shift = sink.kind() == NodeKind.CENTRE ? 6 : 0;
        String id = "dual-vertex/" + (12 * sink.x() + shift) + "/" + (12 * sink.z() + shift);
        close(f.history.retainedByGeometryVertex().get(id), stock, 1e-12, "original sink receives actual finite inventory exactly once");
        for (var v : f.geometry.vertices().values()) {
            var sample = f.geometry.field().sample(v.xMetres(), v.zMetres());
            check(sample.retainedRunoffPerAreaMetres() == 0, "bed-only field does not duplicate inventory as interpolated stock");
        }
        check(!f.history.publicationAuthorized() && !f.history.hydraulicExteriorClosed(), "executed runoff is not hydraulic/publication authority");
    }

    private static SparseFinalHydrology.Result waterOracle(Fixture f) {
        var result = SparseFinalHydrology.solveFixedBedInventory(f.history, WATER);
        check(result.status() == SparseFinalHydrology.Status.COMPLETE, "actual full-dual inventory solves: " + result.reason() + ": " + result.detail());
        check(result.lakes().size() == 1 && !result.wetTriangles().isEmpty(), "positive actual unwalled finite lake");
        var lake = result.lakes().getFirst(); double head = lake.surfaceYMetres(), independent = 0, boundaryMin = Double.POSITIVE_INFINITY;
        for (var t : f.geometry.pieces()) independent += volume(f.geometry, t, head);
        for (var ring : f.geometry.boundary()) for (var key : ring.vertices()) boundaryMin = Math.min(boundaryMin, f.geometry.vertices().get(key).bedYMetres());
        check(head < boundaryMin, "water remains strictly below actual unwitnessed exterior, without declared walls");
        close(independent, f.history.ledger().retainedRunoffCubicMetres(), 1e-10, "independent analytical full-bed storage closes actual finite stock");
        close(result.ledger().continuousTriangleStorageCubicMetres(), independent, 1e-10, "existing lower-star scalar solver equals independent capacity");
        close(result.ledger().retainedFiniteVolumeInputCubicMetres(), f.history.ledger().retainedRunoffCubicMetres(), 1e-12, "no receipt-based duplicate spending");
        check(result.ledger().newReceiptInputCubicMetres() == 0 && result.exports().isEmpty(), "no synthesized receipt/outlet");
        check(!result.publicationAuthorized() && !result.nativeBlockQuantizationPerformed(), "conditional inventory equilibrium has no publication authority");
        check(result.modelLimits().contains("not proof of absent exterior hydraulic inputs")
                && result.detail().contains("inflow NOT closed"), "conditional hydraulic scope stays visible on returned result");
        for (var t : result.wetTriangles()) {
            var piece = f.geometry.pieces().stream().filter(p -> p.id().equals(t.triangleId())).findFirst().orElseThrow();
            close(t.waterCubicMetres(), volume(f.geometry, piece, head), 1e-9, "actual shoreline polygon volume equals independent analytical integral");
        }
        return result;
    }

    private static void climateAndObservations(Fixture f, SparseFinalHydrology.Result reference) {
        double previousHead = Double.NEGATIVE_INFINITY;
        for (double rain : List.of(.0001, .001, .01, .1)) {
            var history = changedRain(f, rain); var water = SparseFinalHydrology.solveFixedBedInventory(history, WATER);
            check(water.status() == SparseFinalHydrology.Status.COMPLETE && water.lakes().size() == 1,
                    "same detached geometry admits varied actual historical rainfall: " + rain + ": " + water.detail());
            double head = water.lakes().getFirst().surfaceYMetres(), capacity = 0;
            for (var piece : f.geometry.pieces()) capacity += volume(f.geometry, piece, head);
            close(capacity, f.geometry.areaSquareMetres() * rain * .6 * 2.75, 1e-10,
                    "independent finite rainfall and exact storage at several heads");
            double requestedGlobal = WATER.relativeVolumeTolerance() * Math.max(1, history.ledger().retainedRunoffCubicMetres());
            check(Math.abs(water.ledger().residualCubicMetres()) <= requestedGlobal,
                    "representable-endpoint fallback NEVER relaxes the requested global conservation tolerance");
            if (rain == .0001) {
                lowRainResidual = water.ledger().residualCubicMetres();
                check(lowRainResidual != 0, "actual low-rain rounding regression, not a fake exact capacity");
                var impossible = SparseFinalHydrology.solveFixedBedInventory(history,
                        new SparseFinalHydrology.Limits(100_000, 200_000, 8_000_000, 96, 1e-16, 6143));
                check(impossible.status() == SparseFinalHydrology.Status.UNKNOWN
                        && impossible.reason() == SparseFinalHydrology.UnknownReason.HEAD_UNRESOLVED
                        && impossible.detail().contains("No representable head"), "unrepresentable requested global precision still refuses");
                rejects(IllegalStateException.class, impossible::lakes, "precision refusal never publishes partial water");
            }
            check(head > previousHead, "additional actual stock raises equilibrium head without changing bed"); previousHead = head;
        }
        double head = reference.lakes().getFirst().surfaceYMetres(); int wet = 0, dry = 0;
        for (var t : f.geometry.pieces()) {
            var a = f.geometry.vertices().get(t.a()); var b = f.geometry.vertices().get(t.b()); var c = f.geometry.vertices().get(t.c());
            double x = (a.xMetres() + b.xMetres() + c.xMetres()) / 3, z = (a.zMetres() + b.zMetres() + c.zMetres()) / 3;
            double bed = (a.bedYMetres() + b.bedYMetres() + c.bedYMetres()) / 3;
            var column = reference.sample(x, z);
            close(column.bedYMetres(), bed, 1e-12, "actual per-piece observation preserves original PL bed");
            check(column.surfaceYMetres().isPresent() == (bed < head), "actual wet/dry footprint is determined by solved finite head");
            if (bed < head) { wet++; close(column.surfaceYMetres().orElseThrow(), head, 1e-12, "shared physical lake head"); }
            else dry++;
        }
        check(wet > 0 && dry > 0, "same result exposes both submerged bed and dry margins");
    }

    private static void dryFlatAndSpill(Fixture f) {
        var dry = fixture(true, 0, SEED); var dryWater = SparseFinalHydrology.solveFixedBedInventory(dry.history, WATER);
        check(dryWater.status() == SparseFinalHydrology.Status.COMPLETE && dryWater.lakes().isEmpty(), "zero finite rain produces no water on real bed");
        check(dryWater.ledger().continuousTriangleStorageCubicMetres() == 0, "no water from an available capacity");
        var flooded = changedRain(f, 1000);
        var spill = SparseFinalHydrology.solveFixedBedInventory(flooded, WATER);
        check(spill.status() == SparseFinalHydrology.Status.UNKNOWN && spill.reason() == SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN,
                "finite stock crossing real open cut refuses, not retained by a routed-divide wall: " + spill.reason());
        rejects(IllegalStateException.class, spill::lakes, "unknown overflow exposes no partial final lake");
        var flat = fixture(false, .01, new NodeKey(0, 0, NodeKind.CENTRE));
        var flatWater = SparseFinalHydrology.solveFixedBedInventory(flat.history, WATER);
        check(flatWater.status() == SparseFinalHydrology.Status.UNKNOWN && flatWater.reason() == SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN,
                "flat natural graph singleton cannot contain positive water at an unclosed exterior");
        check(flooded.geometry() == f.geometry, "climate recomputation reuses exact physical geometry without another source query");
    }

    private static void bindingAndBudgets(Fixture f, SparseFinalHydrology.Result water) {
        var other = new CausalRockEvolutionCompiler.Forcing(.02, .6, .2, f.forcing.parameters());
        check(CausalFixedBedRunoffHistory.execute(f.geology, other, PLAN, S, f.component, f.geometry, LIMITS).reason()
                == CausalFixedBedRunoffHistory.Reason.FOREIGN_INPUT, "changed forcing requires actual component rate rebinding");
        var unsigned = CausalFixedBedGeometry.forCells(f.geology, f.geometry.cells(), S, GEOMETRY).requireComplete();
        check(CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, S, f.component, unsigned, LIMITS).reason()
                == CausalFixedBedRunoffHistory.Reason.FOREIGN_INPUT, "coincident unsigned geometry cannot borrow routed closure");
        check(CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, 8, f.component, f.geometry, LIMITS).reason()
                == CausalFixedBedRunoffHistory.Reason.FOREIGN_INPUT, "lattice/area mismatch refuses");
        var foreign = geology(false);
        check(CausalFixedBedRunoffHistory.execute(foreign, f.forcing, PLAN, S, f.component, f.geometry, LIMITS).reason()
                == CausalFixedBedRunoffHistory.Reason.FOREIGN_INPUT, "foreign geological provenance refuses");
        for (var limit : List.of(new CausalFixedBedRunoffHistory.Limits(1, 32_000, 8_000_000),
                new CausalFixedBedRunoffHistory.Limits(8000, 1, 8_000_000))) {
            var out = CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, S, f.component, f.geometry, limit);
            check(out.reason() == CausalFixedBedRunoffHistory.Reason.STRUCTURE_LIMIT && out.history().isEmpty(), "no truncated history on structure refusal");
        }
        for (long budget : List.of(1L, 100L, 4_000_000L)) {
            var out = CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, S, f.component, f.geometry,
                    new CausalFixedBedRunoffHistory.Limits(8000, 32_000, budget));
            check(out.reason() == CausalFixedBedRunoffHistory.Reason.WORK_EXHAUSTED && out.history().isEmpty() && out.workConsumed() <= budget,
                    "mesh, declared executor reservation and detached stock all obey admission");
        }
        for (var limits : List.of(new SparseFinalHydrology.Limits(1, 200_000, 8_000_000, 96, 1e-10, 6143),
                new SparseFinalHydrology.Limits(100_000, 1, 8_000_000, 96, 1e-10, 6143),
                new SparseFinalHydrology.Limits(100_000, 200_000, water.workConsumed() - 1, 96, 1e-10, 6143))) {
            var out = SparseFinalHydrology.solveFixedBedInventory(f.history, limits);
            check(out.status() == SparseFinalHydrology.Status.UNKNOWN && out.reason() == SparseFinalHydrology.UnknownReason.WORK_EXHAUSTED,
                    "water geometry/topology/volume budget refuses without partial approval");
        }
        var lowHead = SparseFinalHydrology.solveFixedBedInventory(f.history,
                new SparseFinalHydrology.Limits(100_000, 200_000, 8_000_000, 96, 1e-10, 1560));
        check(lowHead.status() == SparseFinalHydrology.Status.UNKNOWN, "insufficient head support cannot be silently raised");
    }

    private static void orderAndOwnership(Fixture f, SparseFinalHydrology.Result reference) throws Exception {
        var otherSeed = f.component.nodes().getLast().key(); var other = fixture(true, .01, otherSeed);
        check(other.history.fingerprint().equals(f.history.fingerprint()), "observer seed does not define executed stock identity");
        check(SparseFinalHydrology.solveFixedBedInventory(other.history, WATER).fingerprint().equals(reference.fingerprint()), "same physical component has one reproducible finite result");
        for (int i = 0; i < 3; i++) check(SparseFinalHydrology.solveFixedBedInventory(f.history, WATER).fingerprint().equals(reference.fingerprint()),
                "re-observation does not mutate or add to frozen inventory");
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(() -> SparseFinalHydrology.solveFixedBedInventory(f.history, WATER).fingerprint(),
                    () -> SparseFinalHydrology.solveFixedBedInventory(f.history, WATER).fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(reference.fingerprint()), "concurrent observers own no mutable solver scratch");
        }
        rejects(UnsupportedOperationException.class, () -> f.history.retainedByGeometryVertex().clear(), "detached stock immutable");
        ownership(f.history, Collections.newSetFromMap(new IdentityHashMap<>()));
        ownership(reference, Collections.newSetFromMap(new IdentityHashMap<>()));
    }

    private static void cancellation(Fixture f, SparseFinalHydrology.Result reference) {
        var count = new AtomicInteger();
        PlanningCancellation.run(() -> { count.incrementAndGet(); return false; }, () ->
                CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, S, f.component, f.geometry, LIMITS));
        int n = count.get(); historyCheckpoints = n;
        check(n > 6, "observed distinct early/middle/late execution checkpoints: " + n);
        for (int at : List.of(1, n / 2, n - 2)) {
            var sites = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                    () -> CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, S, f.component, f.geometry, LIMITS)), "early/middle/late history cancellation");
        }
        count.set(0);
        PlanningCancellation.run(() -> { count.incrementAndGet(); return false; }, () -> SparseFinalHydrology.solveFixedBedInventory(f.history, WATER));
        int total = count.get(); waterCheckpoints = total;
        check(total > 6, "observed distinct early/middle/late final-water checkpoints: " + total);
        for (int at : List.of(1, total / 2, total - 2)) {
            var sites = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                    () -> SparseFinalHydrology.solveFixedBedInventory(f.history, WATER)), "early/middle/late actual water cancellation");
        }
        check(SparseFinalHydrology.solveFixedBedInventory(f.history, WATER).fingerprint().equals(reference.fingerprint()), "clean retry has no cancelled partial water state");
        check(CausalFixedBedRunoffHistory.execute(f.geology, f.forcing, PLAN, S, f.component, f.geometry, LIMITS)
                .requireComplete().fingerprint().equals(f.history.fingerprint()), "clean history retry after observed internal cancellation");
    }

    private static CausalFixedBedRunoffHistory.History changedRain(Fixture f, double rain) {
        var forcing = new CausalRockEvolutionCompiler.Forcing(rain, .6, .2, f.forcing.parameters());
        var component = CausalFixedBedCatchments.recomputeRunoff(f.component, forcing, 100_000).requireComplete();
        return CausalFixedBedRunoffHistory.execute(f.geology, forcing, PLAN, S, component, f.geometry, LIMITS).requireComplete();
    }
    private static Fixture fixture(boolean folded, double rain, NodeKey seed) {
        var geology = geology(folded); var forcing = new CausalRockEvolutionCompiler.Forcing(rain, .6, .2,
                new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
        var component = CausalFixedBedCatchments.discover(geology, forcing, PLAN, S, List.of(seed), DISCOVERY).requireComplete().getFirst();
        var geometry = CausalFixedBedGeometry.fromComponent(geology, PLAN, S, component, GEOMETRY).requireComplete();
        var history = CausalFixedBedRunoffHistory.execute(geology, forcing, PLAN, S, component, geometry, LIMITS).requireComplete();
        return new Fixture(geology, forcing, component, geometry, history);
    }
    private static CausalDryProgram geology(boolean folds) {
        var base = CausalDryProgramTest.fixture(73, true, false); var h = base.history();
        var frame = folds ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 16, 128, 0),
                new GeologicalFrame.Fold("fold-z", 42, 16, 128, Math.PI / 2))) : GeologicalFrame.unchanged();
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(), frame, List.of(), List.of());
        return CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), base.outputDomain(), base.stripping(), base.requiredCapabilities()));
    }
    private static double volume(CausalFixedBedGeometry.Geometry g, CausalFixedBedGeometry.Piece p, double head) {
        var a = g.vertices().get(p.a()); var b = g.vertices().get(p.b()); var c = g.vertices().get(p.c());
        double area = Math.abs((b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres())
                - (b.zMetres() - a.zMetres()) * (c.xMetres() - a.xMetres())) / 2;
        double[] h = {a.bedYMetres(), b.bedYMetres(), c.bedYMetres()}; java.util.Arrays.sort(h);
        if (head <= h[0]) return 0;
        if (head >= h[2]) return area * (head - (h[0] + h[1] + h[2]) / 3);
        double low = head - h[0], span = h[2] - h[0];
        if (h[0] == h[1]) return area * (low * low / span - low * low * low / (3 * span * span));
        if (h[1] == h[2]) return area * low * low * low / (3 * span * span);
        double value = low * low * low / ((h[1] - h[0]) * span);
        if (head > h[1]) { double mid = head - h[1]; value -= mid * mid * mid / ((h[1] - h[0]) * (h[2] - h[1])); }
        return area * value / 3;
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        if (value instanceof Map<?, ?> m) { for (var e : m.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); } return; }
        if (value instanceof Iterable<?> it) { for (Object e : it) ownership(e, seen); return; }
        if (value instanceof java.util.Optional<?> o) { if (o.isPresent()) ownership(o.orElseThrow(), seen); return; }
        var type = value.getClass();
        if (type.isArray()) { if (!type.componentType().isPrimitive()) for (int i = 0; i < Array.getLength(value); i++) ownership(Array.get(value, i), seen); return; }
        check(!(value instanceof CausalDryProgram) && !(value instanceof GeologicalHistory) && !(value instanceof CausalFixedBedCatchments.Component)
                && !(value instanceof SparseLandscapeEvolution.Result) && !(value instanceof SparseLandscapeEvolution.Mesh)
                && !type.getSimpleName().equals("Solver") && !type.getSimpleName().equals("Builder"), "no retained source/history/mesh/solver scratch");
        if (type.getName().startsWith("com.geolab")) for (var field : type.getDeclaredFields()) if (!Modifier.isStatic(field.getModifiers())) {
            field.setAccessible(true); ownership(field.get(value), seen);
        }
    }
    private static void close(double actual, double expected, double tolerance, String message) {
        check(Math.abs(actual - expected) <= tolerance * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), message + ": " + e); return; }
        throw new AssertionError(message);
    }
}
