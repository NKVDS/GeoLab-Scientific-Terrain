package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalFrame;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.NaturalSparseParentPlan;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Natural closure of the admitted STATIC routed graph only. Not natural
 * hydraulic containment, evolving rock closure, or a production speed test. */
public final class CausalFixedBedCatchmentsTest {
    private static long checks;
    private static final int SPACING = 16;
    private static final NodeKey SEED = new NodeKey(-2, -2, NodeKind.CORNER);
    private static final CausalFixedBedCatchments.Limits LIMITS = new CausalFixedBedCatchments.Limits(8000, 30_000, 4_000_000);
    private static final CausalRockEvolutionCompiler.Forcing FORCING = forcing(.5, 0, 0, 0);
    private static final SparseLandscapeEvolution.Plan HISTORY = new SparseLandscapeEvolution.Plan(List.of(
            new SparseLandscapeEvolution.Epoch("wet", 2, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)),
            new SparseLandscapeEvolution.Epoch("dry", 3, .25, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))),
            new SparseLandscapeEvolution.Limits(8000, 32_000, 32, 4_000_000, 1, 1e-8, .2, 1e-8));

    public static void main(String[] args) throws Exception {
        var geology = geology(true);
        long start = System.nanoTime();
        var outcome = discover(geology, List.of(SEED), LIMITS);
        var component = outcome.requireComplete().getFirst();
        double diagnosticMillis = (System.nanoTime() - start) / 1_000_000.0;
        check(outcome.components().size() == 1 && component.nodes().size() > 20, "real nontrivial natural routed component");
        denseOracle(geology, component);
        executeActualSolver(component);
        observerOrderAndOverlap(geology, component);
        forcingReuse(geology, component);
        selectiveProcesses(geology);
        refusals(geology, outcome);
        flatAndDry();
        cancellation(geology, component);
        ownership(component, Collections.newSetFromMap(new IdentityHashMap<>()));
        System.out.println("CAUSAL_FIXED_BED_CATCHMENTS_OK checks=" + checks + " members=" + component.nodes().size()
                + " cut_faces=" + component.cut().size() + " sampled_nodes=" + outcome.sampledNodes()
                + " logical_work=" + outcome.workConsumed() + " diagnostic_ms=" + diagnosticMillis
                + " fixed_bed_routed_closure=true full_dual_areas=true laboratory_walls=false"
                + " changing_bed_closure=false hydraulic_closure=false triangulation=false"
                + " native_authority=false full_mc_chunks_per_second=UNMEASURED");
    }

    private static void denseOracle(CausalDryProgram geology, CausalFixedBedCatchments.Component component) {
        var heights = new TreeMap<NodeKey, Double>();
        for (long x = -14; x <= 14; x++) for (long z = -14; z <= 14; z++) for (var kind : NodeKind.values()) {
            var key = new NodeKey(x, z, kind);
            double px = (x + (kind == NodeKind.CENTRE ? .5 : 0)) * SPACING;
            double pz = (z + (kind == NodeKind.CENTRE ? .5 : 0)) * SPACING;
            double y = 1600 + 16 * Math.sin(2 * Math.PI * px / 128)
                    + 16 * Math.sin(2 * Math.PI * (px * Math.cos(Math.PI / 2) + pz * Math.sin(Math.PI / 2)) / 128);
            check(bits(y) == bits(geology.surfaceY(px, pz)), "independent actual history roof");
            heights.put(key, y);
        }
        var receivers = new TreeMap<NodeKey, Optional<NodeKey>>();
        for (var key : heights.keySet()) {
            var adjacent = adjacent(key);
            if (!heights.keySet().containsAll(adjacent)) continue;
            // All four distances agree. Compare actual drops; compute the
            // stable name independently instead of calling product helpers.
            NodeKey best = null; double drop = 0;
            for (NodeKey other : adjacent) {
                double d = heights.get(key) - heights.get(other);
                if (d > 0 && (d > drop || d == drop && name(other).compareTo(name(best)) < 0)) { drop = d; best = other; }
            }
            receivers.put(key, Optional.ofNullable(best));
        }
        var expected = new TreeSet<NodeKey>();
        for (NodeKey key : receivers.keySet()) {
            NodeKey terminal = key; var seen = new HashSet<NodeKey>();
            while (receivers.containsKey(terminal) && receivers.get(terminal).isPresent()) {
                check(seen.add(terminal), "dense oracle strict descent is acyclic");
                terminal = receivers.get(terminal).orElseThrow();
            }
            if (terminal.equals(component.sink())) expected.add(key);
        }
        var actual = new TreeSet<NodeKey>();
        var runoff = new TreeMap<NodeKey, Double>();
        double area = 0, rain = 0;
        for (var node : component.nodes()) {
            check(actual.add(node.key()), "each full control volume occurs once");
            check(bits(node.surfaceYMetres()) == bits(heights.get(node.key())), "real geological node, not an invented basin");
            check(node.receiver().equals(receivers.get(node.key())), "full-neighbour routing oracle");
            // Integrate triangle thirds from ALL adjacent primal squares,
            // including squares that straddle the routed catchment cut.
            int adjacentTriangles = node.key().kind() == NodeKind.CORNER ? 8 : 4;
            double independentArea = adjacentTriangles * (SPACING * SPACING / 4.0) / 3;
            close(node.areaSquareMetres(), independentArea, "complete dual area, no rectangular truncation");
            area += independentArea; rain += independentArea * .5;
            runoff.put(node.key(), independentArea * .5 * .6);
        }
        check(actual.equals(expected), "dense full-domain oracle proves no omitted or extra upstream member");
        var order = new ArrayList<>(actual);
        order.sort(Comparator.<NodeKey>comparingDouble(heights::get).reversed().thenComparing(CausalFixedBedCatchmentsTest::name));
        for (var key : order) if (receivers.get(key).isPresent()) {
            var receiver = receivers.get(key).orElseThrow(); runoff.put(receiver, runoff.get(receiver) + runoff.get(key));
        }
        for (var node : component.nodes()) close(node.upstreamRunoffCubicMetresPerYear(), runoff.get(node.key()), "all upstream rain accumulated once");
        close(component.areaSquareMetres(), area, "whole physical area");
        close(component.rainfallCubicMetresPerYear(), rain, "whole physical rainfall rate");
        close(component.runoffCubicMetresPerYear(), rain * .6, "whole physical runoff rate");
        close(runoff.get(component.sink()), rain * .6, "one terminal owns all routed runoff");
        var expectedCut = new TreeSet<String>();
        for (var key : actual) for (var outside : adjacent(key)) if (!actual.contains(outside))
            expectedCut.add(name(key) + "|" + name(outside));
        var actualCut = new TreeSet<String>();
        for (var face : component.cut()) {
            check(actualCut.add(name(face.inside()) + "|" + name(face.outside())), "no duplicate directed cut face");
            check(!receivers.get(face.inside()).filter(face.outside()::equals).isPresent(), "no outward routed export");
            check(face.outsideReceiver().equals(receivers.get(face.outside())), "exterior route really checked on all neighbours");
            check(!face.outsideReceiver().filter(face.inside()::equals).isPresent(), "no omitted inward upstream supply");
        }
        check(actualCut.equals(expectedCut), "every exterior graph face accounted");
        check(!component.publicationAuthorized(), "routed support alone has no publication authority");
    }

    private static void executeActualSolver(CausalFixedBedCatchments.Component component) {
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        var byKey = new TreeMap<NodeKey, SparseLandscapeEvolution.Node>();
        for (var n : component.nodes()) {
            var node = new SparseLandscapeEvolution.Node(n.key().id(), n.key().xMetres(SPACING), n.key().zMetres(SPACING),
                    n.areaSquareMetres(), n.surfaceYMetres(), 0, .2, .5, .6, FORCING.parameters());
            nodes.add(node); byKey.put(n.key(), node);
        }
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        for (var n : component.nodes()) for (var other : adjacent(n.key())) if (byKey.containsKey(other) && n.key().compareTo(other) < 0) {
            double d = SPACING / Math.sqrt(2);
            edges.add(new SparseLandscapeEvolution.Edge(name(n.key()) + "|" + name(other), n.key().id(), other.id(), d, d));
        }
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        var boundary = new TreeSet<String>();
        for (var cut : component.cut()) {
            boundary.add(cut.inside().id());
            ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux(name(cut.inside()) + "|" + name(cut.outside()),
                    component.fingerprint(), byKey.get(cut.inside()).endpoint(), new SparseLandscapeEvolution.Endpoint(
                            cut.outside().id(), cut.outside().xMetres(SPACING), cut.outside().zMetres(SPACING))));
        }
        var context = new SparseLandscapeEvolution.Context("full-dual-qa", component.sourceFingerprint(), HISTORY.fingerprint(),
                component.fingerprint(), TallWorldSpec.scientificBareRock());
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, boundary, ports,
                "Complete disjoint barycentric dual volumes on global square-centre lattice", true,
                "Actual all-neighbour routed cut; global D=K=C=0; no head feedback; not a continuous divide");
        var execution = SparseLandscapeEvolution.evolve(mesh, HISTORY);
        check(execution.status() == SparseLandscapeEvolution.Status.COMPLETE, "real solver accepts fixed-bed closed routed support: " + execution.detail());
        close(execution.waterBalance().rainfallCubicMetres(), component.rainfallCubicMetresPerYear() * (2 + 3 * .25), "actual ordered epochs consume whole rain area");
        close(execution.waterBalance().retainedRunoffCubicMetres(), component.runoffCubicMetresPerYear() * (2 + 3 * .25), "actual solver retains sourced finite runoff");
        close(execution.waterBalance().outletExportCubicMetres(), 0, "no artificial receiver/export");
        for (var n : component.nodes()) {
            var state = execution.node(n.key().id());
            check(bits(state.bedrockYMetres()) == bits(n.surfaceYMetres()), "actual full history preserves fixed bed");
            if (!n.key().equals(component.sink())) close(state.retainedRunoffCubicMetres(), 0, "no hidden secondary sink");
        }
    }

    private static void observerOrderAndOverlap(CausalDryProgram geology, CausalFixedBedCatchments.Component component) throws Exception {
        var all = component.nodes().stream().map(CausalFixedBedCatchments.Node::key).toList();
        var probes = List.of(all.getFirst(), all.get(all.size() / 2), all.getLast());
        for (var seed : probes) {
            var c = discover(geology, List.of(seed), LIMITS).requireComplete().getFirst();
            check(c.fingerprint().equals(component.fingerprint()) && c.nodes().equals(component.nodes()) && c.cut().equals(component.cut()),
                    "different observation seeds discover same physical component");
        }
        var reverse = new ArrayList<>(probes); Collections.reverse(reverse); reverse.add(probes.getFirst());
        var overlap = discover(geology, reverse, LIMITS).requireComplete();
        check(overlap.size() == 1 && overlap.getFirst().fingerprint().equals(component.fingerprint()), "overlapping closure seeds merge without spending rainfall twice");
        NodeKey other = new NodeKey(6, -2, NodeKind.CORNER);
        var separate = discover(geology, List.of(other), LIMITS).requireComplete().getFirst();
        check(!separate.fingerprint().equals(component.fingerprint()), "adjacent independent catchment retains separate identity");
        var together = discover(geology, List.of(other, SEED), LIMITS).requireComplete();
        check(together.size() == 2 && together.stream().anyMatch(c -> c.fingerprint().equals(component.fingerprint()))
                && together.stream().anyMatch(c -> c.fingerprint().equals(separate.fingerprint())), "independent closures do not merge by rectangular overlap");
        try (var pool = Executors.newFixedThreadPool(3)) {
            var jobs = probes.stream().<java.util.concurrent.Callable<String>>map(seed ->
                    () -> discover(geology, List.of(seed), LIMITS).requireComplete().getFirst().fingerprint()).toList();
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(component.fingerprint()), "no access-order or shared mutable search state");
        }
        var largerBudget = new CausalFixedBedCatchments.Limits(16_000, 60_000, 8_000_000);
        check(discover(geology, List.of(SEED), largerBudget).requireComplete().getFirst().fingerprint().equals(component.fingerprint()), "observation work budgets are not physical identity");
    }

    private static void refusals(CausalDryProgram geology, CausalFixedBedCatchments.Outcome baseline) {
        for (var f : List.of(forcing(.5, 1e-9, 0, 0), forcing(.5, 0, 1e-9, 0), forcing(.5, 0, 0, 1e-9))) {
            var refused = CausalFixedBedCatchments.discover(geology, f, HISTORY, SPACING, List.of(SEED), LIMITS);
            check(refused.reason() == CausalFixedBedCatchments.Reason.CHANGING_BED_UNSUPPORTED
                    && refused.components().isEmpty() && refused.sampledNodes() == 0, "nonzero morphology cannot borrow static closure");
        }
        var sample = discover(geology, List.of(SEED), new CausalFixedBedCatchments.Limits(8000, 1, 4_000_000));
        check(sample.reason() == CausalFixedBedCatchments.Reason.SAMPLE_LIMIT && sample.sampledNodes() == 1, "fringe samples admitted before allocation");
        var selected = discover(geology, List.of(SEED), new CausalFixedBedCatchments.Limits(1, 30_000, 4_000_000));
        check(selected.reason() == CausalFixedBedCatchments.Reason.SELECTED_NODE_LIMIT, "no partial fixed-radius catchment");
        for (long work : List.of(1L, baseline.workConsumed() / 2, baseline.workConsumed() - 1)) {
            var limited = discover(geology, List.of(SEED), new CausalFixedBedCatchments.Limits(8000, 30_000, work));
            check(limited.reason() == CausalFixedBedCatchments.Reason.WORK_EXHAUSTED && limited.workConsumed() <= work
                    && limited.components().isEmpty(), "combined allowance does not reset during freeze");
            rejects(IllegalStateException.class, limited::requireComplete, "unknown never exposes partial evidence");
        }
        for (NodeKey key : List.of(new NodeKey(-64, 0, NodeKind.CORNER), new NodeKey(Long.MAX_VALUE, Long.MIN_VALUE, NodeKind.CENTRE))) {
            var unknown = discover(geology, List.of(key), LIMITS);
            check(unknown.reason() == CausalFixedBedCatchments.Reason.SOURCE_SUPPORT_UNKNOWN && unknown.components().isEmpty(), "source border/overflow is unknown, not wall");
        }
        var hugeSeeds = new java.util.AbstractList<NodeKey>() {
            @Override public int size() { return 4097; }
            @Override public NodeKey get(int index) { throw new AssertionError("No oversized input iteration"); }
        };
        rejects(IllegalArgumentException.class, () -> discover(geology, hugeSeeds, LIMITS), "seed admission before input copy/iteration");
        rejects(IllegalArgumentException.class, () -> discover(geology, List.of(), LIMITS), "no empty observation");
        var overflow = CausalFixedBedCatchments.discover(geology, forcing(Double.MAX_VALUE, 0, 0, 0), HISTORY, SPACING, List.of(SEED), LIMITS);
        check(overflow.reason() == CausalFixedBedCatchments.Reason.NONFINITE_INPUT && overflow.components().isEmpty(), "nonfinite accumulated rates refuse");
    }

    private static void forcingReuse(CausalDryProgram geology, CausalFixedBedCatchments.Component component) {
        for (double rain : List.of(0.0, .125, .5, 1.0, 100.0)) {
            var f = forcing(rain, 0, 0, 0);
            var reused = CausalFixedBedCatchments.recomputeRunoff(component, f, 100_000);
            var independent = CausalFixedBedCatchments.discover(geology, f, HISTORY, SPACING, List.of(SEED), LIMITS);
            var a = reused.requireComplete(); var b = independent.requireComplete().getFirst();
            check(a.fingerprint().equals(b.fingerprint()) && a.nodes().equals(b.nodes()) && a.cut().equals(b.cut()),
                    "changed forcing on shared topology exactly matches full independent discovery");
            check(a.topologyFingerprint().equals(component.topologyFingerprint()), "forcing does not reinterpret static topology");
            check(reused.workConsumed() == 3L * component.nodes().size() + 1 && reused.workConsumed() < independent.workConsumed(),
                    "rate-only path executes bounded node passes instead of source/fringe discovery");
        }
        var changed = new CausalRockEvolutionCompiler.Forcing(.5, .3, .2, FORCING.parameters());
        var reused = CausalFixedBedCatchments.recomputeRunoff(component, changed, 100_000).requireComplete();
        var rebuilt = CausalFixedBedCatchments.discover(geology, changed, HISTORY, SPACING, List.of(SEED), LIMITS).requireComplete().getFirst();
        check(reused.fingerprint().equals(rebuilt.fingerprint()) && !reused.fingerprint().equals(component.fingerprint()),
                "new runoff fraction changes physical rates/identity, not topology");
        check(!CausalFixedBedCatchments.recomputeRunoff(component, forcing(.5, 0, 1e-9, 0), 100_000).component().isPresent(),
                "changed erodibility cannot borrow a prior fixed topology");
        var limited = CausalFixedBedCatchments.recomputeRunoff(component, FORCING, 3L * component.nodes().size() - 1);
        check(limited.reason() == CausalFixedBedCatchments.Reason.WORK_EXHAUSTED && limited.component().isEmpty(),
                "rate freeze cannot reset allowance or expose partial output");
        check(CausalFixedBedCatchments.recomputeRunoff(component, forcing(Double.MAX_VALUE, 0, 0, 0), 100_000).reason()
                == CausalFixedBedCatchments.Reason.NONFINITE_INPUT, "reused topology still checks nonfinite forcing");
        rejects(UnsupportedOperationException.class, () -> component.nodes().clear(), "frozen nodes immutable");
        rejects(UnsupportedOperationException.class, () -> component.cut().clear(), "frozen cut immutable");
        var sites = new AtomicInteger();
        PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; },
                () -> CausalFixedBedCatchments.recomputeRunoff(component, FORCING, 100_000));
        for (int site : List.of(1, sites.get() / 2, sites.get() - 2)) {
            var count = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> count.incrementAndGet() >= site,
                    () -> CausalFixedBedCatchments.recomputeRunoff(component, FORCING, 100_000)), "rate reuse internal cancellation");
        }
    }

    private static void flatAndDry() {
        var flat = geology(false);
        var c = discover(flat, List.of(new NodeKey(0, 0, NodeKind.CORNER)), LIMITS).requireComplete().getFirst();
        check(c.nodes().size() == 1 && c.cut().size() == 4, "flat strict-downhill graph has a local sink, not an invented flat escape");
        close(c.areaSquareMetres(), 2 * SPACING * SPACING / 3.0, "flat sink owns full corner volume");
        var dry = CausalFixedBedCatchments.discover(geology(true), forcing(0, 0, 0, 0), HISTORY, SPACING, List.of(SEED), LIMITS).requireComplete().getFirst();
        check(dry.nodes().size() > 20 && dry.runoffCubicMetresPerYear() == 0 && dry.rainfallCubicMetresPerYear() == 0,
                "dry climate neither invents rain nor erases physical topology");
    }

    private static void selectiveProcesses(CausalDryProgram geology) {
        for (var process : SparseLandscapeEvolution.Process.values()) {
            if (process != SparseLandscapeEvolution.Process.STREAM_EROSION && process != SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION) continue;
            var history = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("only-" + process,
                    1, 1, Set.of(process))), HISTORY.limits());
            var f = process == SparseLandscapeEvolution.Process.STREAM_EROSION ? forcing(.5, 99, 0, 0) : forcing(.5, 0, 99, 99);
            var c = CausalFixedBedCatchments.discover(geology, f, history, SPACING, List.of(SEED), LIMITS).requireComplete().getFirst();
            var changed = process == SparseLandscapeEvolution.Process.STREAM_EROSION ? forcing(.25, 123, 0, 0) : forcing(.25, 0, 123, 456);
            var reused = CausalFixedBedCatchments.recomputeRunoff(c, changed, 100_000).requireComplete();
            var rebuilt = CausalFixedBedCatchments.discover(geology, changed, history, SPACING, List.of(SEED), LIMITS).requireComplete().getFirst();
            check(reused.fingerprint().equals(rebuilt.fingerprint()) && reused.topologyFingerprint().equals(c.topologyFingerprint()),
                    "inactive process coefficients do not trigger irrelevant dependencies/refusal");
            var activeChanged = process == SparseLandscapeEvolution.Process.STREAM_EROSION ? forcing(.5, 0, 1, 0) : forcing(.5, 1, 0, 0);
            check(CausalFixedBedCatchments.recomputeRunoff(c, activeChanged, 100_000).reason()
                    == CausalFixedBedCatchments.Reason.CHANGING_BED_UNSUPPORTED, "active process cannot smuggle changing bed into reuse");
        }
        var extremeHistory = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("extreme-climate",
                1, Double.MAX_VALUE, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), HISTORY.limits());
        var original = CausalFixedBedCatchments.discover(geology, forcing(0, 0, 0, 0), extremeHistory, SPACING, List.of(SEED), LIMITS).requireComplete().getFirst();
        check(CausalFixedBedCatchments.recomputeRunoff(original, forcing(2, 0, 0, 0), 100_000).reason()
                == CausalFixedBedCatchments.Reason.NONFINITE_INPUT, "rate reuse retains actual historical multiplier admission");
    }

    private static void cancellation(CausalDryProgram geology, CausalFixedBedCatchments.Component component) {
        var sites = new AtomicInteger();
        PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> discover(geology, List.of(SEED), LIMITS));
        int total = sites.get(); check(total > 100, "real internal cancellation sites observed");
        for (int site : List.of(1, total / 2, total - 2)) {
            var visited = new AtomicInteger();
            rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> visited.incrementAndGet() >= site,
                    () -> discover(geology, List.of(SEED), LIMITS)), "early/middle/late cancellation propagates");
        }
        check(discover(geology, List.of(SEED), LIMITS).requireComplete().getFirst().fingerprint().equals(component.fingerprint()), "clean deterministic retry after cancellation");
    }

    private static CausalFixedBedCatchments.Outcome discover(CausalDryProgram geology, List<NodeKey> seeds, CausalFixedBedCatchments.Limits limits) {
        return CausalFixedBedCatchments.discover(geology, FORCING, HISTORY, SPACING, seeds, limits);
    }
    private static CausalRockEvolutionCompiler.Forcing forcing(double rain, double d, double k, double c) {
        return new CausalRockEvolutionCompiler.Forcing(rain, .6, .2, new SparseLandscapeEvolution.Parameters(d, k, c, 0));
    }
    private static CausalDryProgram geology(boolean folded) {
        var base = CausalDryProgramTest.fixture(73, true, false); var h = base.history();
        var frame = folded ? new GeologicalFrame(List.of(new GeologicalFrame.Fold("fold-x", 40, 16, 128, 0),
                new GeologicalFrame.Fold("fold-z", 42, 16, 128, Math.PI / 2))) : GeologicalFrame.unchanged();
        var history = new GeologicalHistory(h.parent(), h.layers(), h.intrusions(), h.paleoSurfaceY(), frame, List.of(), List.of());
        return CausalDryCompiler.compile(new CausalDryCompiler.Declaration(base.seed(), base.epoch(), history,
                base.historicalSupport(), base.outputDomain(), base.stripping(), base.requiredCapabilities()));
    }
    private static List<NodeKey> adjacent(NodeKey key) {
        var result = new ArrayList<NodeKey>();
        if (key.kind() == NodeKind.CORNER) {
            for (long dx = -1; dx <= 0; dx++) for (long dz = -1; dz <= 0; dz++)
                result.add(new NodeKey(key.x() + dx, key.z() + dz, NodeKind.CENTRE));
        } else {
            for (long dx = 0; dx <= 1; dx++) for (long dz = 0; dz <= 1; dz++)
                result.add(new NodeKey(key.x() + dx, key.z() + dz, NodeKind.CORNER));
        }
        return result;
    }
    private static String name(NodeKey key) { return "global/" + key.kind().name().toLowerCase(java.util.Locale.ROOT) + "/" + key.x() + "/" + key.z(); }
    private static long bits(double value) { return Double.doubleToLongBits(value); }
    private static void close(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= 1e-11 * Math.max(1, Math.abs(expected)), message + ": " + actual + " != " + expected);
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), message + ": " + failure); return; }
        throw new AssertionError(message);
    }
    private static void ownership(Object value, Set<Object> seen) throws Exception {
        if (value == null || !seen.add(value)) return;
        if (value instanceof Optional<?> o) { if (o.isPresent()) ownership(o.orElseThrow(), seen); return; }
        if (value instanceof Iterable<?> items) { for (Object item : items) ownership(item, seen); return; }
        Class<?> type = value.getClass();
        check(!(value instanceof CausalDryProgram) && !(value instanceof CausalDryCompiler.Declaration)
                && !(value instanceof GeologicalHistory) && !(value instanceof NaturalSparseParentPlan.Source)
                && !(value instanceof CausalWetCompiler.Exterior) && !type.getSimpleName().equals("Search"), "no source/history/search retained");
        if (!type.getName().startsWith("com.geolab")) return;
        for (var field : type.getDeclaredFields()) if (!Modifier.isStatic(field.getModifiers())) {
            field.setAccessible(true); ownership(field.get(value), seen);
        }
    }
}
