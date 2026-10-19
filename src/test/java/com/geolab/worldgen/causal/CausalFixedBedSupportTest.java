package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Array;
import java.lang.reflect.Modifier;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual two-valley geological bed; no synthetic final hydraulic seam. */
public final class CausalFixedBedSupportTest {
    private static long checks;
    private static final int S = 16;
    private static final CausalFixedBedCatchments.Limits DISCOVERY = new CausalFixedBedCatchments.Limits(8000, 30_000, 4_000_000);
    private static final CausalFixedBedGeometry.Limits GEOMETRY = new CausalFixedBedGeometry.Limits(8000, 100_000, 150_000, 30_000, 20_000_000);
    private static final CausalFixedBedRunoffHistory.Limits HISTORY = new CausalFixedBedRunoffHistory.Limits(8000, 32_000, 8_000_000);
    private static final CausalFixedBedSupport.Limits SUPPORT = new CausalFixedBedSupport.Limits(32, 8000, 1_000_000);
    private static final SparseFinalHydrology.Limits WATER = SparseFinalHydrology.Limits.conservative();
    private static final List<NodeKey> SEEDS = List.of(new NodeKey(-10, -2, NodeKind.CORNER), new NodeKey(-2, -2, NodeKind.CORNER));
    private static final CausalFixedBedWaterClosure.Limits EXPANSION = new CausalFixedBedWaterClosure.Limits(
            16, 100_000_000, DISCOVERY, GEOMETRY, HISTORY, SUPPORT, WATER);
    private static final SparseLandscapeEvolution.Plan PLAN = new SparseLandscapeEvolution.Plan(List.of(
            new SparseLandscapeEvolution.Epoch("rain", 2, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)),
            new SparseLandscapeEvolution.Epoch("later", 3, .25, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
            new SparseLandscapeEvolution.Limits(8000, 32_000, 32, 4_000_000, 1, 1e-8, .2, 1e-8));

    public static void main(String[] args) throws Exception {
        var geology = geology(); var forcing = forcing(1);
        var components = CausalFixedBedCatchments.discover(geology, forcing, PLAN, S,
                SEEDS, DISCOVERY).requireComplete();
        check(components.size() == 2, "two actual distinct naturally routed valleys");
        var support = CausalFixedBedSupport.assemble(geology, forcing, PLAN, S, components, SUPPORT).requireComplete();
        var geometry = CausalFixedBedGeometry.fromSupport(geology, PLAN, S, support, GEOMETRY).requireComplete();
        var leafGeometry = components.stream().map(c -> CausalFixedBedGeometry.fromComponent(geology, PLAN, S, c, GEOMETRY).requireComplete()).toList();
        System.out.println("JOINT_FIXED_BED_GEOMETRY nodes=" + support.cells().size() + " triangles=" + geometry.pieces().size()
                + " cuts=" + support.cut().size() + " leaf_cuts=" + components.stream().mapToInt(c -> c.cut().size()).sum()
                + " sinks=" + components.stream().map(CausalFixedBedCatchments.Component::sink).toList());
        for (double rain : List.of(.1, .5, 1.0, 2.0, 4.0, 8.0, 16.0)) {
            var f = forcing(rain); var selected = components.stream().map(c -> CausalFixedBedCatchments.recomputeRunoff(c, f, 100_000).requireComplete()).toList();
            var union = CausalFixedBedSupport.assemble(geology, f, PLAN, S, selected, SUPPORT).requireComplete();
            var histories = new ArrayList<CausalFixedBedRunoffHistory.History>(); var separate = new ArrayList<SparseFinalHydrology.Result>();
            for (int i = 0; i < selected.size(); i++) {
                var h = CausalFixedBedRunoffHistory.execute(geology, f, PLAN, S, selected.get(i), leafGeometry.get(i), HISTORY).requireComplete();
                histories.add(h); separate.add(SparseFinalHydrology.solveFixedBedInventory(h, WATER));
            }
            var merged = CausalFixedBedSupport.mergeHistories(union, geometry, histories, 1_000_000).requireComplete();
            var water = SparseFinalHydrology.solveFixedBedInventory(merged, WATER);
            System.out.println("JOINT_FIXED_BED_RAIN rain=" + rain + " stock=" + merged.ledger().retainedRunoffCubicMetres()
                    + " separate=" + separate.stream().map(r -> r.status() + "/" + r.reason()).toList()
                    + " joint=" + water.status() + "/" + water.reason()
                    + " heads=" + (water.status() == SparseFinalHydrology.Status.COMPLETE ? water.lakes().stream().map(SparseFinalHydrology.Lake::surfaceYMetres).toList() : water.detail()));
            check(water.status() == SparseFinalHydrology.Status.UNKNOWN && !water.boundaryGaps().isEmpty(), "open union exposes real missing edges");
            for (var gap : water.boundaryGaps()) check(geometry.exteriorEdges().stream().anyMatch(e ->
                    Set.of(e.a().id(), e.b().id()).equals(Set.of(gap.a(), gap.b()))), "gap is actual full-dual exterior");
            rejects(IllegalStateException.class, water::lakes, "unknown cannot leak partial lake approval");
            rejects(UnsupportedOperationException.class, () -> water.boundaryGaps().clear(), "gap feedback immutable");
        }
        supportContracts(geology, components, geometry);
        CausalFixedBedWaterClosure.Outcome reference = null;
        for (double rain : List.of(.0001, .1, 1.0)) {
            var expanded = CausalFixedBedWaterClosure.solve(geology, forcing(rain), PLAN, S, SEEDS, EXPANSION);
            System.out.println("JOINT_FIXED_BED_EXPANSION rain=" + rain + " status=" + expanded.reason()
                    + " rounds=" + expanded.rounds() + " executions=" + expanded.executedHistories() + " cells=" + expanded.selectedCells()
                    + " work=" + expanded.workConsumed() + " detail=" + expanded.detail());
            var solution = expanded.requireComplete();
            check(expanded.boundaryGaps().isEmpty(), "complete finite inventory has no unresolved reached edge");
            check(expanded.executedHistories() == solution.support().components().size(), "one execution per unique physical component");
            check(expanded.rounds() == (rain == .0001 ? 1 : 2), "actual reached-edge-driven rounds");
            check(expanded.executedHistories() == (rain == .0001 ? 2 : 3), "only necessary whole adjacent component activated");
            check(expanded.selectedCells() == (rain == .0001 ? 249 : 270), "no rectangular halo or truncated adjacent basin");
            physicalOracle(solution, rain);
            footprintOracle(solution);
            if (rain == .1) reference = expanded;
        }
        expansionContracts(geology, reference);
        System.out.println("CAUSAL_FIXED_BED_SUPPORT_OK checks=" + checks + " real_dual_edge_feedback=true"
                + " whole_adjacent_components=true executed_once=true finite_inventory_only=true exterior_inputs_closed=false"
                + " production=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static void supportContracts(CausalDryProgram geology, List<CausalFixedBedCatchments.Component> components,
                                         CausalFixedBedGeometry.Geometry geometry) {
        var first = components.getFirst(); var second = components.getLast(); var f = forcing(1);
        var normal = CausalFixedBedSupport.assemble(geology, f, PLAN, S, components, SUPPORT).requireComplete();
        var mutable = new ArrayList<>(List.of(second, first, first));
        var coalesced = CausalFixedBedSupport.assemble(geology, f, PLAN, S, mutable, SUPPORT).requireComplete(); mutable.clear();
        check(coalesced.fingerprint().equals(normal.fingerprint()), "canonical order and identical discovery coalescing");
        close(normal.areaSquareMetres(), components.stream().mapToDouble(CausalFixedBedCatchments.Component::areaSquareMetres).sum(), 1e-13, "disjoint full areas counted once");
        check(normal.cells().size() == components.stream().mapToInt(c -> c.nodes().size()).sum(), "distinct original areas");
        check(normal.cut().size() < components.stream().mapToInt(c -> c.cut().size()).sum(), "real internal cuts removed");
        check(!normal.publicationAuthorized(), "union is not approval");
        check(CausalFixedBedSupport.assemble(geology, forcing(.1), PLAN, S, components, SUPPORT).reason()
                == CausalFixedBedSupport.Reason.FOREIGN_INPUT, "changed climate cannot reuse old credits");
        check(CausalFixedBedSupport.assemble(geology, f, PLAN, S + 1, components, SUPPORT).reason()
                == CausalFixedBedSupport.Reason.FOREIGN_INPUT, "foreign lattice refused");
        check(CausalFixedBedSupport.assemble(geology, f, PLAN, S, components, new CausalFixedBedSupport.Limits(1, 8000, 1_000_000)).support().isEmpty(), "component count admission");
        check(CausalFixedBedSupport.assemble(geology, f, PLAN, S, components, new CausalFixedBedSupport.Limits(32, 1, 1_000_000)).support().isEmpty(), "joint cell admission");
        check(CausalFixedBedSupport.assemble(geology, f, PLAN, S, components, new CausalFixedBedSupport.Limits(32, 8000, 1)).support().isEmpty(), "joint work admission");
        var histories = components.stream().map(c -> CausalFixedBedRunoffHistory.execute(geology, f, PLAN, S, c,
                CausalFixedBedGeometry.fromComponent(geology, PLAN, S, c, GEOMETRY).requireComplete(), HISTORY).requireComplete()).toList();
        var inventory = CausalFixedBedSupport.mergeHistories(normal, geometry, histories, 1_000_000).requireComplete();
        var reversed = new ArrayList<>(histories); Collections.reverse(reversed);
        check(CausalFixedBedSupport.mergeHistories(normal, geometry, reversed, 1_000_000).requireComplete().fingerprint().equals(inventory.fingerprint()), "canonical real execution ledger composition");
        close(inventory.ledger().retainedRunoffCubicMetres(), normal.areaSquareMetres() * .6 * 2.75, 1e-12, "actual epoch-integrated stock");
        check(CausalFixedBedSupport.mergeHistories(normal, geometry, List.of(histories.getFirst(), histories.getFirst()), 1_000_000).inventory().isEmpty(), "replayed history refused");
        check(CausalFixedBedSupport.mergeHistories(normal, geometry, List.of(histories.getFirst()), 1_000_000).inventory().isEmpty(), "missing history refused");
        check(CausalFixedBedSupport.mergeHistories(normal, histories.getFirst().geometry(), histories, 1_000_000).inventory().isEmpty(), "foreign support geometry refused");
        check(CausalFixedBedSupport.mergeHistories(normal, geometry, histories, 1).inventory().isEmpty(), "merge work exhaustion refuses all inventory");
        rejects(UnsupportedOperationException.class, () -> inventory.retainedByGeometryVertex().clear(), "merged inventory immutable");
        rejects(UnsupportedOperationException.class, () -> normal.cells().clear(), "union cells immutable");
        rejects(UnsupportedOperationException.class, () -> geometry.exteriorEdges().clear(), "actual neighbour addresses immutable");
        for (var edge : geometry.exteriorEdges()) {
            check(normal.cells().contains(edge.inside()) && !normal.cells().contains(edge.outside()), "exterior edge separates actual present/absent control areas");
            var a = geometry.vertices().get(edge.a()); var b = geometry.vertices().get(edge.b());
            double inside = side(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), edge.inside().xMetres(S), edge.inside().zMetres(S));
            double outside = side(a.xMetres(), a.zMetres(), b.xMetres(), b.zMetres(), edge.outside().xMetres(S), edge.outside().zMetres(S));
            check(inside > 0 && outside < 0, "oriented real dual face, including holes, separates actual owners");
        }
    }
    /** Independent sublevel flood + clipped polygon integration, not solver
     * lower-star trees or the analytical scalar hypsometry implementation. */
    private static void physicalOracle(CausalFixedBedWaterClosure.Solution solution, double rain) {
        var g = solution.inventory().geometry(); var water = solution.water();
        close(solution.inventory().ledger().rainfallCubicMetres(), g.areaSquareMetres() * rain * 2.75, 1e-12, "all activated whole-source rainfall once");
        double stock = g.areaSquareMetres() * rain * .6 * 2.75;
        close(water.ledger().retainedFiniteVolumeInputCubicMetres(), stock, 1e-12, "finite water gets actual newly included watershed stock");
        check(water.exports().isEmpty() && water.ledger().newReceiptInputCubicMetres() == 0, "no invented outlets/receipts");
        check(!solution.hydraulicExteriorClosed() && !solution.publicationAuthorized(), "finite support never proves absent external supply");
        var vertices = new TreeMap<String, CausalFixedBedGeometry.Vertex>();
        var adjacent = new TreeMap<String, Set<String>>();
        for (var v : g.vertices().values()) { vertices.put(v.key().id(), v); adjacent.put(v.key().id(), new TreeSet<>()); }
        for (var t : g.pieces()) for (var pair : List.of(List.of(t.a().id(), t.b().id()), List.of(t.b().id(), t.c().id()), List.of(t.c().id(), t.a().id()))) {
            adjacent.get(pair.getFirst()).add(pair.getLast()); adjacent.get(pair.getLast()).add(pair.getFirst());
        }
        var allWet = new TreeSet<String>(); double total = 0;
        for (var lake : water.lakes()) {
            double head = lake.surfaceYMetres(); var reached = new TreeSet<String>(); var pending = new ArrayDeque<String>();
            reached.add(lake.focus().nodeId()); pending.add(lake.focus().nodeId());
            while (!pending.isEmpty()) for (String id : adjacent.get(pending.removeFirst()))
                if (vertices.get(id).bedYMetres() < head && reached.add(id)) pending.add(id);
            var wet = new TreeSet<String>(); double volume = 0;
            for (var t : g.pieces()) if (List.of(t.a(), t.b(), t.c()).stream().anyMatch(k -> reached.contains(k.id()))) {
                wet.add(t.id()); check(allWet.add(t.id()), "independent distinct sublevel pools cannot overlap");
                volume += clippedVolume(g, t, head);
            }
            check(wet.equals(new TreeSet<>(lake.triangleIds())), "all and only continuously connected submerged triangles");
            for (var edge : g.exteriorEdges()) check(!reached.contains(edge.a().id()) && !reached.contains(edge.b().id()), "independent water flood never reaches unwitnessed exterior");
            close(volume, lake.waterCubicMetres(), 1e-10, "independent clipped triangle storage"); total += volume;
        }
        close(total, stock, 1e-10, "independent total geometry closes actual full-support rainfall");
        check(Math.abs(water.ledger().residualCubicMetres()) <= WATER.relativeVolumeTolerance() * Math.max(1, stock), "unchanged global conservation precision");
    }
    private record P(double x, double z, double y) { }
    private static void footprintOracle(CausalFixedBedWaterClosure.Solution solution) {
        var geometry = solution.inventory().geometry(); var water = solution.water();
        var limits = new SparseFinalWaterVoxelPlan.Limits(1, 10_000, 1_000_000);
        var lakeByPiece = new TreeMap<String, SparseFinalHydrology.Lake>();
        for (var lake : water.lakes()) for (var id : lake.triangleIds()) lakeByPiece.put(id, lake);
        var requests = new TreeSet<String>(); boolean positive = false; int admitted = 0;
        for (var lake : water.lakes()) for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) {
            int x = (int) Math.floor(lake.focus().xMetres()) + dx, z = (int) Math.floor(lake.focus().zMetres()) + dz;
            if (!requests.add(x + "/" + z)) continue;
            double covered = 0; var volume = new TreeMap<String, Double>(); double maximumClippedBed = Double.NEGATIVE_INFINITY;
            for (var piece : geometry.pieces()) {
                List<P> polygon = List.of(piece.a(), piece.b(), piece.c()).stream().map(geometry.vertices()::get)
                        .map(v -> new P(v.xMetres(), v.zMetres(), v.bedYMetres())).toList();
                polygon = footprintClip(polygon, 0, x, true); polygon = footprintClip(polygon, 0, x + 1, false);
                polygon = footprintClip(polygon, 1, z, true); polygon = footprintClip(polygon, 1, z + 1, false);
                double area = polygonArea(polygon); covered += area;
                if (area > 0) for (var point : polygon) maximumClippedBed = Math.max(maximumClippedBed, point.y);
                var wet = lakeByPiece.get(piece.id()); if (wet == null) continue;
                polygon = footprintClip(polygon, 2, wet.surfaceYMetres(), false); double amount = 0;
                for (int i = 1; i + 1 < polygon.size(); i++) {
                    var a = polygon.getFirst(); var b = polygon.get(i); var c = polygon.get(i + 1);
                    amount += Math.abs(side(a.x, a.z, b.x, b.z, c.x, c.z)) / 2
                            * ((wet.surfaceYMetres() - a.y) + (wet.surfaceYMetres() - b.y) + (wet.surfaceYMetres() - c.y)) / 3;
                }
                if (amount > 0) volume.merge(wet.id(), amount, Double::sum);
            }
            var result = SparseFinalWaterVoxelPlan.compile(water, new StagedMetrePatch.Bounds(x, z, 1, 1), limits);
            if (Math.abs(covered - 1) > 1e-9) {
                check(result.reason() == SparseFinalWaterVoxelPlan.Reason.SUPPORT_UNKNOWN && result.plan().isEmpty(),
                        "actual fractional exterior footprint refuses instead of filling an enclosing rectangle");
                continue;
            }
            admitted++; var plan = result.requireComplete(); var column = plan.columns().getFirst();
            check(plan.finalGeometryFingerprint().equals(geometry.field().fingerprint()) && plan.waterFingerprint().equals(water.fingerprint()),
                    "real closed finite inventory, not a laboratory containment or foreign geology");
            check(column.physical().waterByLakeCubicMetres().keySet().equals(volume.keySet()), "independent real dual footprint lake attribution");
            for (var entry : volume.entrySet()) close(column.physical().waterByLakeCubicMetres().get(entry.getKey()), entry.getValue(), 1e-9,
                    "independent triangle/rectangle/head clipping on actual multi-component lake bed");
            double total = volume.values().stream().mapToDouble(Double::doubleValue).sum(); positive |= total > 0;
            close(plan.accounting().observedContinuousWaterCubicMetres(), total, 1e-9, "physical one-metre water volume, not centre depth or whole source stock");
            close(column.unrepresentedWaterCubicMetres() + plan.accounting().fullUnitVoxelCubes(), total, 1e-9, "actual natural-bed voxel remainder closes");
            if (column.range().isPresent()) check(column.range().orElseThrow().minY() >= maximumClippedBed,
                    "admitted unit cube above independently clipped complete true bed");
            check(!plan.publicationAuthorized(), "fixed-bed inventory does not authorize native production publication");
        }
        check(positive && admitted > 0, "nonempty independently checked real finite-lake footprints");
        System.out.println("JOINT_FIXED_BED_WATER_FOOTPRINTS_OK requests=" + requests.size() + " admitted=" + admitted
                + " independent_dual_clip=true hydraulic_walls=false whole_history_natural_closure=false native=false");
    }
    private static double polygonArea(List<P> polygon) {
        double sum = 0;
        for (int i = 1; i + 1 < polygon.size(); i++) {
            var a = polygon.getFirst(); var b = polygon.get(i); var c = polygon.get(i + 1);
            sum += Math.abs(side(a.x, a.z, b.x, b.z, c.x, c.z)) / 2;
        }
        return sum;
    }
    private static List<P> footprintClip(List<P> input, int axis, double plane, boolean greater) {
        var out = new ArrayList<P>();
        for (int i = 0; i < input.size(); i++) {
            var a = input.get(i); var b = input.get((i + 1) % input.size());
            double av = axis == 0 ? a.x : axis == 1 ? a.z : a.y, bv = axis == 0 ? b.x : axis == 1 ? b.z : b.y;
            boolean ai = greater ? av >= plane : av <= plane, bi = greater ? bv >= plane : bv <= plane;
            if (ai) out.add(a);
            if (ai != bi) { double f = (plane - av) / (bv - av); out.add(new P(a.x + f * (b.x - a.x), a.z + f * (b.z - a.z), a.y + f * (b.y - a.y))); }
        }
        return out;
    }
    private static double clippedVolume(CausalFixedBedGeometry.Geometry g, CausalFixedBedGeometry.Piece t, double head) {
        var input = List.of(t.a(), t.b(), t.c()).stream().map(k -> g.vertices().get(k))
                .map(v -> new P(v.xMetres(), v.zMetres(), v.bedYMetres())).toList();
        var polygon = new ArrayList<P>();
        for (int i = 0; i < 3; i++) {
            var a = input.get(i); var b = input.get((i + 1) % 3);
            if (a.y < head) polygon.add(a);
            if ((a.y < head) != (b.y < head)) {
                double f = (head - a.y) / (b.y - a.y); polygon.add(new P(a.x + f * (b.x - a.x), a.z + f * (b.z - a.z), head));
            }
        }
        double volume = 0;
        for (int i = 1; i + 1 < polygon.size(); i++) {
            var a = polygon.getFirst(); var b = polygon.get(i); var c = polygon.get(i + 1);
            volume += Math.abs(side(a.x, a.z, b.x, b.z, c.x, c.z)) / 2 * ((head - a.y) + (head - b.y) + (head - c.y)) / 3;
        }
        return volume;
    }
    private static double side(double ax, double az, double bx, double bz, double x, double z) {
        return (bx - ax) * (z - az) - (bz - az) * (x - ax);
    }
    private static void expansionContracts(CausalDryProgram geology, CausalFixedBedWaterClosure.Outcome reference) throws Exception {
        var f = forcing(.1); var expected = reference.requireComplete();
        var reordered = new ArrayList<>(List.of(SEEDS.getLast(), SEEDS.getFirst(), SEEDS.getFirst()));
        var repeat = CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, reordered, EXPANSION); reordered.clear();
        check(repeat.requireComplete().water().fingerprint().equals(expected.water().fingerprint()), "seed order/duplicates do not alter joint finite solution");
        var finalSeeds = expected.support().components().stream().map(CausalFixedBedCatchments.Component::sink).toList();
        var direct = CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, finalSeeds, EXPANSION);
        check(direct.rounds() == 1 && direct.requireComplete().water().fingerprint().equals(expected.water().fingerprint()), "direct whole-support solve equals demand expansion");
        var oneRound = CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS,
                new CausalFixedBedWaterClosure.Limits(1, EXPANSION.maximumWork(), DISCOVERY, GEOMETRY, HISTORY, SUPPORT, WATER));
        check(oneRound.reason() == CausalFixedBedWaterClosure.Reason.ROUND_LIMIT && oneRound.solution().isEmpty() && !oneRound.boundaryGaps().isEmpty(), "round exhaustion leaks no partial finite approval");
        for (long budget : List.of(1L, 100L, 1000L, 10_000L, 100_000L)) {
            var stopped = CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS,
                    new CausalFixedBedWaterClosure.Limits(16, budget, DISCOVERY, GEOMETRY, HISTORY, SUPPORT, WATER));
            check(stopped.solution().isEmpty() && stopped.workConsumed() <= budget, "single total allowance enforced across stages: " + budget);
        }
        var twoComponents = CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS,
                new CausalFixedBedWaterClosure.Limits(16, EXPANSION.maximumWork(), DISCOVERY, GEOMETRY, HISTORY,
                        new CausalFixedBedSupport.Limits(2, 8000, 1_000_000), WATER));
        check(twoComponents.reason() == CausalFixedBedWaterClosure.Reason.STRUCTURE_LIMIT && twoComponents.solution().isEmpty(), "third complete component cannot bypass union count budget");
        var changed = new CausalRockEvolutionCompiler.Forcing(.1, .6, .2, new SparseLandscapeEvolution.Parameters(1, 0, 0, 0));
        check(CausalFixedBedWaterClosure.solve(geology, changed, PLAN, S, SEEDS, EXPANSION).reason() == CausalFixedBedWaterClosure.Reason.DISCOVERY_UNKNOWN, "changing-bed history cannot borrow fixed-bed proof");
        var tooSmall = new CausalFixedBedGeometry.Limits(1, 100_000, 150_000, 30_000, 20_000_000);
        check(CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS,
                new CausalFixedBedWaterClosure.Limits(16, EXPANSION.maximumWork(), DISCOVERY, tooSmall, HISTORY, SUPPORT, WATER)).reason()
                == CausalFixedBedWaterClosure.Reason.GEOMETRY_UNKNOWN, "geometry admission propagated without fallback");
        var count = new AtomicInteger();
        PlanningCancellation.run(() -> { count.incrementAndGet(); return false; },
                () -> CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS, EXPANSION));
        int checkpoints = count.get(); check(checkpoints > 100, "observed internal expansion checkpoints");
        for (int at : List.of(1, checkpoints / 2, checkpoints - 2)) {
            var sites = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> sites.incrementAndGet() >= at,
                    () -> CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS, EXPANSION)), "early/middle/late cancellation is not a scientific refusal");
        }
        try (var pool = Executors.newFixedThreadPool(2)) {
            var jobs = List.<java.util.concurrent.Callable<String>>of(
                    () -> CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS, EXPANSION).requireComplete().water().fingerprint(),
                    () -> CausalFixedBedWaterClosure.solve(geology, f, PLAN, S, SEEDS, EXPANSION).requireComplete().water().fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(expected.water().fingerprint()), "concurrent retries retain no cancelled or shared mutable scratch");
        }
        ownership(expected, Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("JOINT_FIXED_BED_EXPANSION_CHECKPOINTS count=" + checkpoints);
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        if (value instanceof Map<?, ?> map) { for (var e : map.entrySet()) { ownership(e.getKey(), seen); ownership(e.getValue(), seen); } return; }
        if (value instanceof Iterable<?> it) { for (Object e : it) ownership(e, seen); return; }
        if (value instanceof java.util.Optional<?> o) { if (o.isPresent()) ownership(o.orElseThrow(), seen); return; }
        var type = value.getClass();
        if (type.isArray()) {
            if (!type.componentType().isPrimitive()) for (int i = 0; i < Array.getLength(value); i++) ownership(Array.get(value, i), seen);
            return;
        }
        check(!(value instanceof CausalDryProgram) && !(value instanceof GeologicalHistory)
                && !(value instanceof SparseLandscapeEvolution.Result) && !(value instanceof SparseLandscapeEvolution.Mesh)
                && !(value instanceof CausalFixedBedRunoffHistory.History)
                && !Set.of("Search", "Builder", "Solver", "Work").contains(type.getSimpleName()), "no source, execution, leaf geometry cache or mutable search scratch escapes");
        if (type.getName().startsWith("com.geolab")) for (var field : type.getDeclaredFields()) if (!Modifier.isStatic(field.getModifiers())) {
            field.setAccessible(true); ownership(field.get(value), seen);
        }
    }
    private static void close(double actual, double expected, double tolerance, String message) {
        check(Math.abs(actual - expected) <= tolerance * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable e) { check(type.isInstance(e), message + ": " + e); return; }
        throw new AssertionError(message);
    }
    private static CausalRockEvolutionCompiler.Forcing forcing(double rain) {
        return new CausalRockEvolutionCompiler.Forcing(rain, .6, .2, new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
    }
    private static CausalDryProgram geology() {
        var base = CausalDryProgramTest.fixture(73, true, false); var h = base.history();
        var frame = new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 16, 128, 0),
                new GeologicalFrame.Fold("fold-long-x", 41, 6, 256, 0), new GeologicalFrame.Fold("fold-z", 42, 32, 128, Math.PI / 2)));
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(), frame, List.of(), List.of());
        return CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), base.outputDomain(), base.stripping(), base.requiredCapabilities()));
    }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
}
