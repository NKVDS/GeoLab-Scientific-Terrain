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
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Conservative dual geometry, not a water-history or native approval test. */
public final class CausalFixedBedGeometryTest {
    private static long checks;
    private static final int S = 16;
    private static final CausalFixedBedGeometry.Limits LIMITS = new CausalFixedBedGeometry.Limits(5000, 50_000, 100_000, 20_000, 20_000_000);
    private static final CausalRockEvolutionCompiler.Forcing FORCING = new CausalRockEvolutionCompiler.Forcing(.5, .6, .2,
            new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
    private static final SparseLandscapeEvolution.Plan HISTORY = new SparseLandscapeEvolution.Plan(List.of(
            new SparseLandscapeEvolution.Epoch("fixed-bed", 2, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))),
            new SparseLandscapeEvolution.Limits(8000, 32_000, 32, 4_000_000, 1, 1e-8, .2, 1e-8));

    public static void main(String[] args) throws Exception {
        var geology = geology(true);
        var component = CausalFixedBedCatchments.discover(geology, FORCING, HISTORY, S,
                List.of(new NodeKey(-2, -2, NodeKind.CORNER)), new CausalFixedBedCatchments.Limits(8000, 30_000, 4_000_000))
                .requireComplete().getFirst();
        var outcome = CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, LIMITS);
        var geometry = outcome.requireComplete();
        physicalOracle(component, geometry);
        holesAndFootprints();
        orderAndSource(geology, component, geometry);
        budgets(geology, component, outcome);
        cancellation(geology, component, geometry);
        ownership(geometry, Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CAUSAL_FIXED_BED_GEOMETRY_OK checks=" + checks + " cells=" + geometry.cells().size()
                + " vertices=" + geometry.vertices().size() + " triangles=" + geometry.pieces().size()
                + " boundary_cycles=" + geometry.boundary().size() + " area_m2=" + geometry.areaSquareMetres()
                + " logical_work=" + outcome.workConsumed() + " full_dual_areas=true exact_primal_pl_subdivision=true"
                + " holes_preserved=true actual_routed_component=true hydraulic_closure=false"
                + " historical_stock_invented=false native=false full_visible_chunks_per_second=UNMEASURED");
    }

    private static void physicalOracle(CausalFixedBedCatchments.Component component, CausalFixedBedGeometry.Geometry g) {
        check(g.componentTopologyFingerprint().orElseThrow().equals(component.topologyFingerprint()), "actual routed closure binds its geometry");
        check(g.cells().equals(component.nodes().stream().map(CausalFixedBedCatchments.Node::key).toList()), "exact selected node set");
        var areas = new TreeMap<NodeKey, Double>(); var count = new TreeMap<NodeKey, Integer>();
        var grouped = new TreeMap<String, List<CausalFixedBedGeometry.Piece>>();
        double area = 0, bedIntegral = 0;
        for (var t : g.pieces()) {
            var a = g.vertices().get(t.a()); var b = g.vertices().get(t.b()); var c = g.vertices().get(t.c());
            double independentArea = cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), c.xMetres(), c.zMetres()) / 2;
            check(independentArea > 0, "actual geometric orientation");
            close(independentArea, S * S / 24.0, 1e-12, "each of six primal subdivisions owns exact one-sixth area");
            areas.merge(t.owner(), independentArea, Double::sum); count.merge(t.owner(), 1, Integer::sum);
            area += independentArea; bedIntegral += independentArea * (a.bedYMetres() + b.bedYMetres() + c.bedYMetres()) / 3;
            for (double w : List.of(.1, .25, 1.0 / 3)) {
                double x = w * a.xMetres() + w * b.xMetres() + (1 - 2 * w) * c.xMetres();
                double z = w * a.zMetres() + w * b.zMetres() + (1 - 2 * w) * c.zMetres();
                double expected = originalPlane(t.primal(), x, z);
                var sample = g.field().sample(x, z);
                close(sample.bedrockYMetres(), expected, 1e-12, "refinement preserves actual original PL plane");
                check(sample.solidPerAreaMetres() == 0 && sample.mobileSolidPerAreaMetres() == 0
                        && sample.retainedRunoffPerAreaMetres() == 0, "geometry does not invent physical stocks");
            }
            grouped.computeIfAbsent(t.primal().toString(), ignored -> new ArrayList<>()).add(t);
        }
        for (var node : component.nodes()) {
            int expectedPieces = node.key().kind() == NodeKind.CORNER ? 16 : 8;
            check(count.get(node.key()) == expectedPieces, "all incident primal triangles contribute to each full dual cell");
            close(areas.get(node.key()), node.areaSquareMetres(), 1e-12, "actual original solver control area is not truncated");
            close(g.ownerAreasSquareMetres().get(node.key()), node.areaSquareMetres(), 1e-12, "independent declared owner-area binding");
        }
        close(area, component.areaSquareMetres(), 1e-12, "no missing/duplicated rainfall support");
        close(area, g.areaSquareMetres(), 1e-12, "integer subdivision and actual coordinate area agree");
        close(bedIntegral, g.field().integratedBedrockVolumeCubicMetres(), 1e-12, "existing field consumer integrates the actual full-dual bed");
        double signedBoundary = 0; for (var ring : g.boundary()) signedBoundary += ring.signedAreaSquareMetres();
        close(signedBoundary, area, 1e-12, "outer and all holes close the physical area");
        int completePrimals = 0;
        for (var pieces : grouped.values()) if (pieces.size() == 6) {
            completePrimals++;
            var primal = primalPoints(pieces.getFirst().primal());
            for (double head : List.of(1569.0, 1580.0, 1600.0, 1610.0, 1700.0)) {
                double refined = 0;
                for (var t : pieces) refined += triangleWater(g.vertices().get(t.a()), g.vertices().get(t.b()), g.vertices().get(t.c()), head);
                double original = independentWaterVolume(primal, head);
                close(refined, original, 1e-9, "six refined triangles conserve the actual unsplit PL water capacity");
            }
        }
        check(completePrimals > 20, "positive uncut primal triangles exercise real water-capacity consumer");
        check(!g.publicationAuthorized(), "geometric completeness is not publication authority");
    }

    private static void holesAndFootprints() {
        var flat = geology(false); var ringCells = new ArrayList<NodeKey>();
        for (long x = -1; x <= 1; x++) for (long z = -1; z <= 1; z++)
            if (x != 0 || z != 0) ringCells.add(new NodeKey(x, z, NodeKind.CORNER));
        var ring = CausalFixedBedGeometry.forCells(flat, ringCells, S, LIMITS).requireComplete();
        check(ring.componentTopologyFingerprint().isEmpty(), "geometric test ring has no fabricated routed closure");
        check(ring.boundary().size() == 2 && ring.boundary().stream().filter(c -> c.signedAreaSquareMetres() < 0).count() == 1,
                "genuine central hole remains one CW boundary, not filled support");
        int edges = 0, holeEdges = 0;
        for (var cycle : ring.boundary()) for (int i = 0; i < cycle.vertices().size(); i++) {
            var a = cycle.vertices().get(i); var b = cycle.vertices().get((i + 1) % cycle.vertices().size()); edges++;
            var edge = ring.exteriorEdges().stream().filter(e -> e.a().equals(a) && e.b().equals(b)).findFirst().orElseThrow();
            check(ring.cells().contains(edge.inside()) && !ring.cells().contains(edge.outside()), "outer/hole edge has actual absent owner");
            var av = ring.vertices().get(a); var bv = ring.vertices().get(b);
            check(cross(av.xMetres(), av.zMetres(), bv.xMetres(), bv.zMetres(), edge.inside().xMetres(S), edge.inside().zMetres(S)) > 0
                    && cross(av.xMetres(), av.zMetres(), bv.xMetres(), bv.zMetres(), edge.outside().xMetres(S), edge.outside().zMetres(S)) < 0,
                    "hole direction also points to the actual missing side, never the outer rectangle");
            if (cycle.signedAreaSquareMetres() < 0) holeEdges++;
        }
        check(edges == ring.exteriorEdges().size() && holeEdges > 0, "all actual cycles covered exactly once, including hole");
        check(!ring.field().supports(0, 0) && !ring.field().supports(100, 100), "neither hole nor exterior becomes a rectangle");
        rejects(IllegalArgumentException.class, () -> ring.field().integrateFootprint(0, 0), "unsupported hole footprint cannot publish an averaged bed");
        close(ring.areaSquareMetres(), 8 * 2 * S * S / 3.0, 1e-12, "ring full-dual area excludes actual hole");
        double capacity = 0;
        for (var t : ring.pieces()) capacity += triangleWater(ring.vertices().get(t.a()), ring.vertices().get(t.b()), ring.vertices().get(t.c()), 1601);
        close(capacity, ring.areaSquareMetres(), 1e-12, "flat positive water capacity excludes hole, no rectangular inventory");
        var centre = CausalFixedBedGeometry.forCells(flat, List.of(new NodeKey(0, 0, NodeKind.CENTRE)), S, LIMITS).requireComplete();
        var footprint = centre.field().integrateFootprint(7, 7);
        close(footprint.bedrockYMetres(), 1600, 1e-12, "actual complete one-metre footprint consumer");
        check(footprint.retainedRunoffPerAreaMetres() == 0 && centre.pieces().size() == 8, "one full centre cell, no invented runoff");
        for (int spacing : List.of(2, 3, 31)) {
            var cell = CausalFixedBedGeometry.forCells(flat, List.of(new NodeKey(-3, -2, NodeKind.CORNER)), spacing, LIMITS).requireComplete();
            close(cell.areaSquareMetres(), 2.0 * spacing * spacing / 3, 1e-12, "non-power-of-two and negative-coordinate full area");
            close(cell.field().sample(-3.0 * spacing, -2.0 * spacing).surfaceYMetres(), 1600, 1e-12, "canonical original vertex remains supported");
        }
    }

    private static void orderAndSource(CausalDryProgram geology, CausalFixedBedCatchments.Component component,
                                        CausalFixedBedGeometry.Geometry g) throws Exception {
        var reverse = new ArrayList<>(g.cells()); Collections.reverse(reverse);
        var a = CausalFixedBedGeometry.forCells(geology, reverse, S, LIMITS).requireComplete();
        var b = CausalFixedBedGeometry.forCells(geology, g.cells(), S, LIMITS).requireComplete();
        check(a.fingerprint().equals(b.fingerprint()) && a.field().fingerprint().equals(b.field().fingerprint()), "cell visitation order does not determine shared geometry");
        check(a.pieces().equals(g.pieces()) && a.vertices().equals(g.vertices()) && a.boundary().equals(g.boundary()), "unsigned geometry equals actual routed geometry, without borrowing its proof");
        check(!a.fingerprint().equals(g.fingerprint()), "unsigned geometry cannot borrow routed provenance identity");
        var f = new CausalRockEvolutionCompiler.Forcing(2, .2, .2, FORCING.parameters());
        var changed = CausalFixedBedCatchments.recomputeRunoff(component, f, 100_000).requireComplete();
        var reused = CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, changed, LIMITS).requireComplete();
        check(reused.fingerprint().equals(g.fingerprint()) && reused.field().fingerprint().equals(g.field().fingerprint()), "same topology geometry is independent of climate rates");
        check(CausalFixedBedGeometry.fromComponent(geology(false), HISTORY, S, component, LIMITS).reason()
                == CausalFixedBedGeometry.Reason.FOREIGN_COMPONENT, "foreign real geology refuses before geometry");
        var otherHistory = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("foreign", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), HISTORY.limits());
        check(CausalFixedBedGeometry.fromComponent(geology, otherHistory, S, component, LIMITS).reason()
                == CausalFixedBedGeometry.Reason.FOREIGN_COMPONENT, "foreign history cannot reuse sampled surface coincidences");
        check(CausalFixedBedGeometry.fromComponent(geology, HISTORY, 8, component, LIMITS).reason()
                == CausalFixedBedGeometry.Reason.FOREIGN_COMPONENT, "foreign lattice cannot reinterpret area");
        try (var executor = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(
                    () -> CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, LIMITS).requireComplete().fingerprint(),
                    () -> CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, LIMITS).requireComplete().fingerprint());
            for (var result : executor.invokeAll(jobs)) check(result.get().equals(g.fingerprint()), "concurrent deterministic reconstruction without shared scratch");
        }
        rejects(UnsupportedOperationException.class, () -> g.vertices().clear(), "vertices detached immutable");
        rejects(UnsupportedOperationException.class, () -> g.boundary().getFirst().vertices().clear(), "nested boundary cycle immutable");
    }

    private static void budgets(CausalDryProgram geology, CausalFixedBedCatchments.Component component,
                                  CausalFixedBedGeometry.Outcome baseline) {
        for (var limit : List.of(new CausalFixedBedGeometry.Limits(1, 50_000, 100_000, 20_000, 20_000_000),
                new CausalFixedBedGeometry.Limits(5000, 1, 100_000, 20_000, 20_000_000),
                new CausalFixedBedGeometry.Limits(5000, 50_000, 1200, 20_000, 20_000_000),
                new CausalFixedBedGeometry.Limits(5000, 50_000, 100_000, 1, 20_000_000))) {
            var result = CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, limit);
            check(result.reason() == CausalFixedBedGeometry.Reason.STRUCTURE_LIMIT && result.geometry().isEmpty(), "each structural admission offers no truncated geometry");
        }
        for (long work : List.of(1L, baseline.workConsumed() / 2, baseline.workConsumed() - 1)) {
            var result = CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component,
                    new CausalFixedBedGeometry.Limits(5000, 50_000, 100_000, 20_000, work));
            check((result.reason() == CausalFixedBedGeometry.Reason.WORK_EXHAUSTED || result.reason() == CausalFixedBedGeometry.Reason.STRUCTURE_LIMIT)
                    && result.workConsumed() <= work && result.geometry().isEmpty(), "source, boundary and actual index build share a single allowance");
            rejects(IllegalStateException.class, result::requireComplete, "no partial field after late budget exhaustion");
        }
        var huge = new java.util.AbstractList<NodeKey>() {
            @Override public int size() { return 5001; }
            @Override public NodeKey get(int i) { throw new AssertionError("Oversized geometry input must not be read"); }
        };
        check(CausalFixedBedGeometry.forCells(geology, huge, S, LIMITS).reason() == CausalFixedBedGeometry.Reason.STRUCTURE_LIMIT,
                "oversized cell list admitted before iteration/copy");
        var duplicate = CausalFixedBedGeometry.forCells(geology, List.of(component.sink(), component.sink()), S, LIMITS);
        check(duplicate.reason() == CausalFixedBedGeometry.Reason.INVALID_CELLS, "duplicate full area cannot be credited twice");
        for (var key : List.of(new NodeKey(-64, 0, NodeKind.CORNER), new NodeKey(Long.MAX_VALUE, Long.MIN_VALUE, NodeKind.CENTRE)))
            check(CausalFixedBedGeometry.forCells(geology, List.of(key), S, LIMITS).reason() == CausalFixedBedGeometry.Reason.SOURCE_SUPPORT_UNKNOWN,
                    "missing source/fringe and extreme coordinate never become implicit edges");
        check(CausalFixedBedGeometry.forCells(geology, List.of(new NodeKey(-4, -4, NodeKind.CORNER), new NodeKey(4, 4, NodeKind.CORNER)), S, LIMITS).reason()
                == CausalFixedBedGeometry.Reason.INVALID_GEOMETRY, "disconnected support cannot become a single solved component");
    }

    private static void cancellation(CausalDryProgram geology, CausalFixedBedCatchments.Component component,
                                      CausalFixedBedGeometry.Geometry reference) {
        var sites = new AtomicInteger();
        PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, LIMITS));
        int total = sites.get(); check(total > 1000, "actual source/geometry/index checkpoints");
        for (int site : List.of(1, total / 2, total - 2)) {
            var count = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= site,
                    () -> CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, LIMITS)), "internal cancellation, including frozen-index construction");
        }
        check(CausalFixedBedGeometry.fromComponent(geology, HISTORY, S, component, LIMITS).requireComplete().fingerprint().equals(reference.fingerprint()),
                "clean reconstruction after cancellation has no partial mutable ownership");
    }

    private static CausalDryProgram geology(boolean folds) {
        var base = CausalDryProgramTest.fixture(73, true, false); var h = base.history();
        var frame = folds ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 16, 128, 0),
                new GeologicalFrame.Fold("fold-z", 42, 16, 128, Math.PI / 2))) : GeologicalFrame.unchanged();
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(), frame, List.of(), List.of());
        return CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), base.outputDomain(), base.stripping(), base.requiredCapabilities()));
    }
    private static List<SparseFinalHydrology.Point> primalPoints(CausalFixedBedGeometry.Primal p) {
        double x = p.squareX() * S, z = p.squareZ() * S;
        double[][] corner = {{x, z}, {x + S, z}, {x + S, z + S}, {x, z + S}};
        var a = corner[p.side()]; var b = corner[(p.side() + 1) % 4];
        return List.of(point(a[0], a[1]), point(b[0], b[1]), point(x + S / 2.0, z + S / 2.0));
    }
    private static SparseFinalHydrology.Point point(double x, double z) {
        double y = 1600 + 16 * Math.sin(2 * Math.PI * x / 128)
                + 16 * Math.sin(2 * Math.PI * (x * Math.cos(Math.PI / 2) + z * Math.sin(Math.PI / 2)) / 128);
        return new SparseFinalHydrology.Point(x, z, y);
    }
    private static double originalPlane(CausalFixedBedGeometry.Primal p, double x, double z) {
        var v = primalPoints(p); var a = v.get(0); var b = v.get(1); var c = v.get(2);
        double total = cross(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), c.xMetres(), c.zMetres());
        double wa = cross(x, z, b.xMetres(), b.zMetres(), c.xMetres(), c.zMetres()) / total;
        double wb = cross(a.xMetres(), a.zMetres(), x, z, c.xMetres(), c.zMetres()) / total;
        return wa * a.bedYMetres() + wb * b.bedYMetres() + (1 - wa - wb) * c.bedYMetres();
    }
    private static double triangleWater(CausalFixedBedGeometry.Vertex a, CausalFixedBedGeometry.Vertex b, CausalFixedBedGeometry.Vertex c, double head) {
        return SparseFinalHydrology.triangleWaterVolume(new SparseFinalHydrology.Point(a.xMetres(), a.zMetres(), a.bedYMetres()),
                new SparseFinalHydrology.Point(b.xMetres(), b.zMetres(), b.bedYMetres()),
                new SparseFinalHydrology.Point(c.xMetres(), c.zMetres(), c.bedYMetres()), head);
    }
    private static double independentWaterVolume(List<SparseFinalHydrology.Point> p, double head) {
        double area = Math.abs(cross(p.get(0).xMetres(), p.get(0).zMetres(), p.get(1).xMetres(), p.get(1).zMetres(), p.get(2).xMetres(), p.get(2).zMetres())) / 2;
        double[] h = p.stream().mapToDouble(SparseFinalHydrology.Point::bedYMetres).sorted().toArray();
        if (head <= h[0]) return 0;
        if (head >= h[2]) return area * (head - (h[0] + h[1] + h[2]) / 3);
        double low = head - h[0], span = h[2] - h[0];
        if (h[0] == h[1]) return area * (low * low / span - low * low * low / (3 * span * span));
        if (h[1] == h[2]) return area * low * low * low / (3 * span * span);
        double integral = low * low * low / ((h[1] - h[0]) * span);
        if (head > h[1]) { double mid = head - h[1]; integral -= mid * mid * mid / ((h[1] - h[0]) * (h[2] - h[1])); }
        return area * integral / 3;
    }
    private static double cross(double ax, double az, double bx, double bz, double cx, double cz) { return (bx - ax) * (cz - az) - (bz - az) * (cx - ax); }
    private static void close(double actual, double expected, double relative, String message) {
        check(Math.abs(actual - expected) <= relative * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), message + ": " + failure); return; }
        throw new AssertionError(message);
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        if (value instanceof Map<?, ?> map) { for (var e : map.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); } return; }
        if (value instanceof Iterable<?> items) { for (Object item : items) ownership(item, seen); return; }
        if (value instanceof java.util.Optional<?> optional) { if (optional.isPresent()) ownership(optional.orElseThrow(), seen); return; }
        if (value.getClass().isArray()) { if (!value.getClass().componentType().isPrimitive()) for (int i = 0; i < Array.getLength(value); i++) ownership(Array.get(value, i), seen); return; }
        Class<?> type = value.getClass();
        check(!(value instanceof CausalDryProgram) && !(value instanceof GeologicalHistory)
                && !(value instanceof CausalFixedBedCatchments.Component) && !type.getSimpleName().equals("Builder"), "completed field retains no source/component/search");
        if (!type.getName().startsWith("com.geolab")) return;
        for (var f : type.getDeclaredFields()) if (!Modifier.isStatic(f.getModifiers())) { f.setAccessible(true); ownership(f.get(value), seen); }
    }
}
