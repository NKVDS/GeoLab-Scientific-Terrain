package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.TreeMap;
import java.util.Map;

public final class SparseSedimentStratigraphyTest {
    private static long checks;
    private static final SparseSedimentStratigraphy.Limits LIMITS = new SparseSedimentStratigraphy.Limits(100, 10000, 1000, 10_000_000);
    private static final SparseSedimentStratigraphy.QueryLimits QUERY = new SparseSedimentStratigraphy.QueryLimits(10000, 1000, 1_000_000);
    private record Fixture(SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Plan plan,
                           SparseRockModel rock, SparseLandscapeEvolution.Result execution) { }
    public static void main(String[] args) throws Exception {
        checks = 0;
        var snapshot = fixture(true); var compiled = SparseSedimentStratigraphy.compile(snapshot.execution(), snapshot.plan(), LIMITS);
        var program = compiled.requireComplete();
        check(program.executionFingerprint().equals(snapshot.execution().fingerprint()) && program.rockModelFingerprint().equals(snapshot.rock().fingerprint()), "same actual source execution/rock");
        check(!program.publicationAuthorized() && !program.grainSortingResolved() && !program.lateralInterpolationResolved() && !program.hydrodynamicFeedbackResolved(), "restricted tracer law is not grains/lateral/full hydrodynamics/publication");
        var columnB = program.columns().get("b"); var columnC = program.columns().get("c");
        check(!columnB.layers().isEmpty() && !columnC.layers().isEmpty(), "actual diffusion leaves positive deposited strata");
        var cSources = columnC.layers().stream().flatMap(l -> l.components().stream()).map(c -> c.sourceRock().unitId()).collect(java.util.stream.Collectors.toSet());
        check(cSources.equals(Set.of("rock/b")), "simultaneous diffusion cannot relay a's new arrival through b into c in the same step: " + cSources);
        var old = SparseRockProvenance.verify(snapshot.execution(), snapshot.plan(), new SparseRockProvenance.Limits(1000, 1_000_000)).requireComplete();
        double oldRelay = old.sedimentByNode().get("c").stream().filter(c -> c.rock().unitId().equals("rock/a")).mapToDouble(SparseRockProvenance.Endmember::solidM3).sum();
        check(oldRelay > 0, "independent existing sequential replay demonstrates actual same-step tracer relay");
        System.out.println("SEDIMENT_DIFFUSION_SNAPSHOT_COUNTEREXAMPLE old_a_stock_in_c=" + oldRelay + " new_a_stock_in_c=0.0 actual_accepted_transfers=true legacy_model_unchanged=true");
        verifyColumns(snapshot, program);
        coevalArrivals();
        var repeated = fixture(false); var layers = SparseSedimentStratigraphy.compile(repeated.execution(), repeated.plan(), LIMITS).requireComplete();
        verifyColumns(repeated, layers);
        check(layers.columns().values().stream().anyMatch(c -> c.layers().size() > 1), "successive accepted deposits retain vertical history rather than one whole-stock mixture");
        check(repeated.execution().transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.SEDIMENT_ENTRAINMENT), "positive actual re-entrainment exercises top-down layers");
        denseReference(repeated, layers);
        stockTrace(snapshot, program); stockTrace(repeated, layers);
        var stacked = layers.columns().values().stream().filter(c -> c.layers().size() > 1).findFirst().orElseThrow();
        var layerLimited = layers.slice(stacked.nodeId(), stacked.bedrockY(), stacked.representedSurfaceY(), new SparseSedimentStratigraphy.QueryLimits(1, 1000, 100000));
        check(layerLimited.slice().isEmpty() && layerLimited.reason().equals("STRUCTURE_LIMIT"), "late slab layer cap exposes no prefix");
        check(layers.slice("foreign", 0, 1, QUERY).reason().equals("OUTSIDE_SOURCED_COLUMN"), "foreign node cannot extrapolate vertical sources");
        rejects(IllegalArgumentException.class, () -> layers.slice(stacked.nodeId(), 0, 0, QUERY), "empty slab");
        rejects(IllegalArgumentException.class, () -> layers.slice(stacked.nodeId(), Double.NaN, 0, QUERY), "nonfinite slab");
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> true,
                () -> layers.slice(stacked.nodeId(), stacked.bedrockY(), stacked.representedSurfaceY(), QUERY)), "cancelled vertical query exposes no material");
        budgets(snapshot, compiled); cancellation(snapshot);
        check(SparseSedimentStratigraphy.compile(snapshot.execution(), fixture(false).plan(), LIMITS).reason().equals("INCOMPLETE_OR_FOREIGN"), "foreign physical plan refuses");
        var legacy = SparseLandscapeEvolution.evolve(snapshot.mesh(), snapshot.plan());
        check(SparseSedimentStratigraphy.compile(legacy, snapshot.plan(), LIMITS).reason().equals("INCOMPLETE_OR_FOREIGN"), "unsourced legacy execution cannot acquire strata");
        var baseline = program.fingerprint();
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs = new ArrayList<java.util.concurrent.Callable<String>>();
            for (int i = 0; i < 6; i++) jobs.add(() -> SparseSedimentStratigraphy.compile(snapshot.execution(), snapshot.plan(), LIMITS).requireComplete().fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(baseline), "concurrent immutable source compilation");
        }
        rejects(UnsupportedOperationException.class, () -> program.columns().clear(), "immutable columns");
        rejects(UnsupportedOperationException.class, () -> columnC.layers().clear(), "immutable layers");
        rejects(UnsupportedOperationException.class, () -> columnC.layers().getFirst().components().clear(), "immutable source components");
        System.out.println("SPARSE_SEDIMENT_STRATIGRAPHY_OK checks=" + checks + " nodes=" + program.columns().size()
                + " work=" + compiled.workConsumed() + " model=" + SparseSedimentStratigraphy.MODEL
                + " surface_first=true snapshot_diffusion=true actual_history=true vertical_nodes_only=true grains=false lateral=false native=false publication=false full_visible_chunks_per_second=UNMEASURED");
    }
    private static final MathContext MC = MathContext.DECIMAL128;
    private static void stockTrace(Fixture f, SparseSedimentStratigraphy.Program projected) throws Exception {
        var observed = SparseSedimentStratigraphy.compileStocks(f.execution(), f.plan(), LIMITS); var stock = observed.requireComplete();
        check(stock.executionFingerprint().equals(projected.executionFingerprint()) && stock.rockModelFingerprint().equals(projected.rockModelFingerprint()), "stock executor retains actual accepted execution and rock model");
        check(!stock.fingerprint().equals(projected.fingerprint()) && !stock.sourceInventoryEvidence().fingerprint().equals(projected.sourceInventoryEvidence().fingerprint()), "distinct stock/projection execution identities");
        check(stock.ledger().equals(projected.ledger()) && stock.mobileByNode().equals(projected.mobileByNode()) && stock.exportsByPort().equals(projected.exportsByPort()), "identical retained solid/mass/mobile/export ledgers");
        check(stock.sourceInventoryEvidence().sedimentByNode().equals(projected.sourceInventoryEvidence().sedimentByNode()), "same independently versioned aggregate inventory");
        check(!stock.absoluteHeightProjectionResolved() && !stock.grainSortingResolved() && !stock.lateralInterpolationResolved()
                && !stock.hydrodynamicFeedbackResolved() && !stock.publicationAuthorized(), "stock trace grants no height/grain/lateral/native authority");
        for (var entry : stock.columns().entrySet()) {
            var expected = projected.columns().get(entry.getKey()); var actual = entry.getValue();
            check(actual.areaSquareMetres() == expected.areaSquareMetres() && actual.porosity() == expected.porosity()
                    && actual.bedrockY() == expected.bedrockY() && actual.executedSurfaceY() == expected.executedSurfaceY(), "same source geometry metadata");
            check(actual.layers().size() == expected.layers().size(), "no merged or dropped arrivals");
            for (int i = 0; i < actual.layers().size(); i++) check(actual.layers().get(i).arrival().equals(expected.layers().get(i).arrival())
                    && actual.layers().get(i).components().equals(expected.layers().get(i).components()), "exact per-layer arrival/source/density/stock parity including surface-first erosion");
        }
        long used = observed.workConsumed();
        check(SparseSedimentStratigraphy.compileStocks(f.execution(), f.plan(), new SparseSedimentStratigraphy.Limits(100,10000,1000,used)).requireComplete().fingerprint().equals(stock.fingerprint()), "stock exact total work allowance");
        var shortWork = SparseSedimentStratigraphy.compileStocks(f.execution(), f.plan(), new SparseSedimentStratigraphy.Limits(100,10000,1000,used-1));
        check(shortWork.program().isEmpty() && shortWork.reason().equals("WORK_EXHAUSTED"), "late stock work failure publishes no prefix");
        for (var limit : List.of(new SparseSedimentStratigraphy.Limits(1,10000,1000,1_000_000),
                new SparseSedimentStratigraphy.Limits(100,1,1000,1_000_000), new SparseSedimentStratigraphy.Limits(100,10000,1,1_000_000))) {
            var failed = SparseSedimentStratigraphy.compileStocks(f.execution(), f.plan(), limit);
            check(failed.program().isEmpty() && failed.reason().equals("STRUCTURE_LIMIT"), "stock node/layer/component retention caps");
        }
        var foreign = f.plan().equals(fixture(true).plan()) ? fixture(false) : fixture(true);
        check(SparseSedimentStratigraphy.compileStocks(f.execution(), foreign.plan(), LIMITS).program().isEmpty(), "stock foreign plan refused");
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> SparseSedimentStratigraphy.compileStocks(f.execution(), f.plan(), LIMITS));
        for (int at : new int[]{1, sites.get()/2, sites.get()-2}) {
            var calls = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> calls.incrementAndGet() >= at,
                    () -> SparseSedimentStratigraphy.compileStocks(f.execution(), f.plan(), LIMITS)), "stock cancellation during replay/freeze/identity");
        }
        try (var pool = java.util.concurrent.Executors.newFixedThreadPool(3)) {
            var jobs = new ArrayList<java.util.concurrent.Callable<String>>();
            for (int i=0;i<6;i++) jobs.add(() -> SparseSedimentStratigraphy.compileStocks(f.execution(),f.plan(),LIMITS).requireComplete().fingerprint());
            for (var future : pool.invokeAll(jobs)) check(future.get().equals(stock.fingerprint()), "stock clean concurrent retry after cancellation");
        }
        rejects(UnsupportedOperationException.class, () -> stock.columns().clear(), "immutable stock columns");
        var positive = stock.columns().values().stream().filter(c -> !c.layers().isEmpty()).findFirst().orElseThrow();
        rejects(UnsupportedOperationException.class, () -> positive.layers().clear(), "immutable stock layers");
        rejects(UnsupportedOperationException.class, () -> positive.layers().getFirst().components().clear(), "immutable stock components");
        for (var field : SparseSedimentStratigraphy.StockProgram.class.getDeclaredFields())
            check(field.getType() != SparseLandscapeEvolution.Result.class && field.getType() != SparseRockModel.class, "stock program does not retain accepted solver owner");
        System.out.println("SEDIMENT_STOCK_TRACE_PARITY_OK work="+used+" projected_work="+SparseSedimentStratigraphy.compile(f.execution(),f.plan(),LIMITS).workConsumed()
                +" same_arrivals_components_ledgers=true different_executor_identity=true absolute_contacts=false publication=false");
    }
    private static BigDecimal decimal(double value) { return BigDecimal.valueOf(value); }
    private static BigDecimal total(BigDecimal[] values) {
        BigDecimal sum = BigDecimal.ZERO; for (var value : values) sum = sum.add(value, MC); return sum;
    }
    private static BigDecimal[] zeros(int size) { var values = new BigDecimal[size]; java.util.Arrays.fill(values, BigDecimal.ZERO); return values; }
    private static BigDecimal[] withdraw(BigDecimal[] source, BigDecimal requested) {
        var result = zeros(source.length); var available = total(source); var amount = requested.min(available);
        if (available.signum() == 0) return result;
        for (int i = 0; i < source.length; i++) {
            result[i] = amount.compareTo(available) == 0 ? source[i] : source[i].multiply(amount, MC).divide(available, MC);
            source[i] = source[i].subtract(result[i], MC);
        }
        return result;
    }
    private static void add(BigDecimal[] target, BigDecimal[] values) { for (int i = 0; i < target.length; i++) target[i] = target[i].add(values[i], MC); }
    private record DenseReference(List<String> components, Map<String, ArrayList<BigDecimal[]>> beds) { }
    /** High-precision independent parcel arithmetic; it does not call the
     * production replay, material aggregation, layer query or FP split helper. */
    private static DenseReference reference(Fixture f, boolean surfaceFirst) {
        var ids = f.execution().geologicalWithdrawals().stream().flatMap(w -> w.particles().stream()).map(SparseRockModel.Particle::componentId).distinct().sorted().toList();
        var beds = new TreeMap<String, ArrayList<BigDecimal[]>>(); var mobile = new TreeMap<String, BigDecimal[]>();
        f.execution().initialNodes().forEach(n -> { beds.put(n.id(), new ArrayList<>()); mobile.put(n.id(), zeros(ids.size())); });
        for (var t : f.execution().transfers()) {
            switch (t.kind()) {
                case BEDROCK_DETACHMENT -> {
                    var cut = f.execution().geologicalWithdrawals().stream().filter(w -> w.epoch().equals(t.epochId()) && w.step() == t.step() && w.nodeId().equals(t.fromId())).findFirst().orElseThrow();
                    for (var p : cut.particles()) {
                        int i = ids.indexOf(p.componentId()); mobile.get(t.fromId())[i] = mobile.get(t.fromId())[i].add(decimal(p.solidM3()), MC);
                    }
                }
                case SEDIMENT_ENTRAINMENT -> {
                    BigDecimal remaining = decimal(t.solidCubicMetres()); var bed = beds.get(t.fromId());
                    while (remaining.signum() > 0 && !bed.isEmpty()) {
                        int index = surfaceFirst ? bed.size() - 1 : 0; var layer = bed.get(index);
                        BigDecimal available = total(layer), amount = remaining.min(available);
                        add(mobile.get(t.fromId()), withdraw(layer, amount)); remaining = remaining.subtract(amount, MC);
                        if (total(layer).signum() == 0) bed.remove(index);
                    }
                    check(remaining.doubleValue() < 1e-8, "high-precision reference has funded sediment transfer");
                }
                case STREAM_TRANSPORT -> add(mobile.get(t.toId()), withdraw(mobile.get(t.fromId()), decimal(t.solidCubicMetres())));
                case DEPOSITION -> {
                    var layer = withdraw(mobile.get(t.toId()), decimal(t.solidCubicMetres()));
                    if (total(layer).signum() > 0) beds.get(t.toId()).add(layer);
                }
                default -> throw new AssertionError("Dense stream reference cannot claim another process: " + t.kind());
            }
        }
        return new DenseReference(ids, beds);
    }
    private static double[] referenceSlice(DenseReference reference, String node, double low, double high) {
        var result = new double[reference.components().size()]; BigDecimal cursor = BigDecimal.ZERO;
        for (var layer : reference.beds().get(node)) {
            BigDecimal amount = total(layer), end = cursor.add(amount, MC);
            BigDecimal overlap = end.min(decimal(high)).subtract(cursor.max(decimal(low)), MC);
            if (overlap.signum() > 0) for (int i = 0; i < result.length; i++) result[i] += layer[i].multiply(overlap, MC).divide(amount, MC).doubleValue();
            cursor = end;
        }
        return result;
    }
    private static void denseReference(Fixture f, SparseSedimentStratigraphy.Program program) {
        var expected = reference(f, true); var wrong = reference(f, false); int distinguished = 0;
        for (var column : program.columns().values()) {
            double cursor = 0;
            for (var layer : column.layers()) {
                double end = cursor + layer.solidM3();
                var reference = referenceSlice(expected, column.nodeId(), cursor, end);
                var negative = referenceSlice(wrong, column.nodeId(), cursor, end); var actual = new double[reference.length];
                for (var c : layer.components()) actual[expected.components().indexOf(c.id())] += c.solidM3();
                for (int i = 0; i < actual.length; i++) {
                    close(actual[i], reference[i], "DECIMAL128 independent vertical source allocation");
                    if (Math.abs(reference[i] - negative[i]) > 1e-8) distinguished++;
                }
                cursor = end;
            }
        }
        check(distinguished > 0, "actual history distinguishes surface-first from a buried-first negative control");
        System.out.println("SEDIMENT_STRATA_DECIMAL_REFERENCE_OK distinct_negative_cells=" + distinguished + " precision=34 actual_transfers=true per_layer_components=true legacy_oracle=false");
    }
    private static void budgets(Fixture f, SparseSedimentStratigraphy.Outcome result) {
        var exact = new SparseSedimentStratigraphy.Limits(100, 10000, 1000, result.workConsumed());
        check(SparseSedimentStratigraphy.compile(f.execution(), f.plan(), exact).requireComplete().fingerprint().equals(result.requireComplete().fingerprint()), "exact one compile allowance");
        var shortBudget = SparseSedimentStratigraphy.compile(f.execution(), f.plan(), new SparseSedimentStratigraphy.Limits(100, 10000, 1000, result.workConsumed() - 1));
        check(shortBudget.program().isEmpty() && shortBudget.reason().equals("WORK_EXHAUSTED"), "one-short returns no partial strata");
        for (var limit : List.of(new SparseSedimentStratigraphy.Limits(1, 10000, 1000, 1_000_000),
                new SparseSedimentStratigraphy.Limits(100, 1, 1000, 1_000_000), new SparseSedimentStratigraphy.Limits(100, 10000, 1, 1_000_000))) {
            var failed = SparseSedimentStratigraphy.compile(f.execution(), f.plan(), limit);
            check(failed.program().isEmpty() && failed.reason().equals("STRUCTURE_LIMIT"), "ownership cap before retention");
        }
    }
    private static void cancellation(Fixture f) {
        var sites = new AtomicInteger(); PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> SparseSedimentStratigraphy.compile(f.execution(), f.plan(), LIMITS));
        int total = sites.get();
        for (int at : new int[]{1, total / 2, total - 2}) {
            var calls = new AtomicInteger(); rejects(PlanningCancellation.Cancelled.class,
                    () -> PlanningCancellation.run(() -> calls.incrementAndGet() >= at, () -> SparseSedimentStratigraphy.compile(f.execution(), f.plan(), LIMITS)), "cancelled replay/freeze exposes no partial program");
        }
        check(SparseSedimentStratigraphy.compile(f.execution(), f.plan(), LIMITS).program().isPresent(), "clean retry after cancellation");
    }
    private static void verifyColumns(Fixture f, SparseSedimentStratigraphy.Program program) {
        double solid = 0, mass = 0;
        for (var entry : program.columns().entrySet()) {
            var column = entry.getValue(); var actual = f.execution().node(entry.getKey()); double low = column.bedrockY(), nodeSolid = 0;
            for (var layer : column.layers()) {
                check(layer.minY() == low && layer.maxY() > low, "contiguous positive actual deposit layers"); low = layer.maxY();
                check(layer.arrival().kind() == SparseLandscapeEvolution.TransferKind.DEPOSITION || layer.arrival().kind() == SparseLandscapeEvolution.TransferKind.HILLSLOPE, "actual accepted arrival metadata");
                for (var component : layer.components()) {
                    close(component.massKg(), component.solidM3() * component.sourceRock().properties().grainDensityKgM3(), "source density follows transported particles");
                    nodeSolid += component.solidM3(); solid += component.solidM3(); mass += component.massKg();
                }
                var whole = program.slice(entry.getKey(), layer.minY(), layer.maxY(), QUERY).requireComplete();
                close(whole.solidM3(), layer.solidM3(), "whole layer source query"); close(whole.massKg(), layer.massKg(), "whole layer mass query");
                double middle = layer.minY() + (layer.maxY() - layer.minY()) / 2;
                var lower = program.slice(entry.getKey(), layer.minY(), middle, QUERY).requireComplete();
                var upper = program.slice(entry.getKey(), middle, layer.maxY(), QUERY).requireComplete();
                close(lower.solidM3() + upper.solidM3(), whole.solidM3(), "disjoint vertical solid partition");
                close(lower.massKg() + upper.massKg(), whole.massKg(), "disjoint vertical mass partition");
                check(!whole.publicationAuthorized() && !whole.grainSortingResolved() && !whole.nativeRepresentationResolved(), "vertical sources do not invent grains or native material");
                var observed = program.slice(entry.getKey(), layer.minY(), layer.maxY(), QUERY);
                check(program.slice(entry.getKey(), layer.minY(), layer.maxY(), new SparseSedimentStratigraphy.QueryLimits(10000, 1000, observed.workConsumed())).slice().isPresent(), "exact indexed slab allowance");
                var shortQuery = program.slice(entry.getKey(), layer.minY(), layer.maxY(), new SparseSedimentStratigraphy.QueryLimits(10000, 1000, observed.workConsumed() - 1));
                check(shortQuery.slice().isEmpty() && shortQuery.reason().equals("WORK_EXHAUSTED"), "one-short slab exposes no partial layers");
            }
            close(nodeSolid, f.execution().sedimentSolidCubicMetres(entry.getKey()), "vertical layers equal actual scalar node stock");
            close(column.representedSurfaceY(), actual.surfaceYMetres(), "vertical packing follows actual final node geometry");
            check(program.slice(entry.getKey(), column.bedrockY() - 1, column.bedrockY() + 1, QUERY).slice().isEmpty(), "no rock or vertical extrapolation");
        }
        close(solid, program.ledger().sedimentSolidM3(), "per-layer solids equal final sediment ledger"); close(mass, program.ledger().sedimentMassKg(), "per-layer source mass equals ledger");
        close(program.ledger().solidResidualM3(), 0, "detached/mobile/export/sediment solid closure");
        close(program.ledger().massResidualKg(), 0, "density-dependent global mass closure");
    }
    private static Fixture fixture(boolean diffusion) {
        return fixture(diffusion, false);
    }
    private static Fixture fixture(boolean diffusion, boolean convergent) {
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>(); var profiles = new ArrayList<SparseRockModel.Profile>();
        for (int i = 0; i < 3; i++) {
            String id = Character.toString('a' + i); double bed = convergent && i == 2 ? 0 : -i;
            nodes.add(new SparseLandscapeEvolution.Node(id, i * 10, 0, 100, bed, 0, .25, 1, 1,
                    new SparseLandscapeEvolution.Parameters(10, 20, diffusion ? 0 : .0001, 0)));
            var material = new GeologicalMaterial("rock/" + id, i == 0 ? GeologicalMaterial.Lithology.SANDSTONE : GeologicalMaterial.Lithology.MUDSTONE,
                    "actual-source", new GeologicalMaterial.Properties(2600 + i * 200, .1, 1e-10, .7, .2, "qa-rock"),
                    new GeologicalMaterial.Structure(0, 1, 0, false, .0002, "qa"), "unmodified");
            profiles.add(new SparseRockModel.Profile(id, List.of(new SparseRockModel.Segment(-100, bed, material))));
        }
        var edges = List.of(new SparseLandscapeEvolution.Edge("ab", "a", "b", 10, 10), new SparseLandscapeEvolution.Edge("bc", "b", "c", 10, 10));
        var ports = List.of(SparseLandscapeEvolution.BoundaryPort.noFlux("left", "stratigraphy", nodes.getFirst().endpoint(), new SparseLandscapeEvolution.Endpoint("outside-left", -10, 0)),
                SparseLandscapeEvolution.BoundaryPort.noFlux("right", "stratigraphy", nodes.getLast().endpoint(), new SparseLandscapeEvolution.Endpoint("outside-right", 30, 0)));
        var mesh = new SparseLandscapeEvolution.Mesh(new SparseLandscapeEvolution.Context("stratigraphy-parent", "host", "stratigraphy-history", "stratigraphy", TallWorldSpec.scientificBareRock()),
                nodes, edges, Set.of("a", "c"), ports, "areas", true, "closed-finite-laboratory");
        var rock = new SparseRockModel(mesh, "stratigraphy-source-history", profiles, 16);
        var epochs = new ArrayList<SparseLandscapeEvolution.Epoch>();
        epochs.add(new SparseLandscapeEvolution.Epoch("rain", diffusion ? 1 : 12, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)));
        if (diffusion) epochs.add(new SparseLandscapeEvolution.Epoch("diffuse", 1, 0, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)));
        var plan = new SparseLandscapeEvolution.Plan(epochs, new SparseLandscapeEvolution.Limits(100, 100, 1000, 1_000_000, 1, 1e-8, .2, 1e-8));
        var execution = SparseLandscapeEvolution.evolveGeological(mesh, plan, rock);
        check(execution.status() == SparseLandscapeEvolution.Status.COMPLETE, "actual sourced evolution completes: " + execution.detail());
        return new Fixture(mesh, plan, rock, execution);
    }
    private static void coevalArrivals() {
        var f = fixture(true, true); var p = SparseSedimentStratigraphy.compile(f.execution(), f.plan(), LIMITS).requireComplete();
        var layer = p.columns().get("b").layers().stream().filter(l -> l.arrival().kind() == SparseLandscapeEvolution.TransferKind.HILLSLOPE
                && l.arrival().transferIndices().size() == 2).findFirst().orElseThrow();
        var expected = new TreeMap<String, Double>();
        for (int i = 0; i < f.execution().transfers().size(); i++) {
            var t = f.execution().transfers().get(i);
            if (t.kind() == SparseLandscapeEvolution.TransferKind.HILLSLOPE && t.toId().equals("b")
                    && t.epochId().equals(layer.arrival().epoch()) && t.step() == layer.arrival().step()) {
                check(layer.arrival().transferIndices().contains(i), "all simultaneous accepted faces retain actual trace indices");
                expected.merge("rock/" + t.fromId(), t.solidCubicMetres(), Double::sum);
            }
        }
        check(expected.size() == 2, "actual distinct two-slope sources, not synthetic layer input");
        check(layer.components().size() == 2, "coeval receiver deposit mixes both actual sources into one layer");
        for (var c : layer.components()) close(c.solidM3(), expected.get(c.sourceRock().unitId()), "independent uniform-donor source transfer amount");
        long coeval = p.columns().get("b").layers().stream().filter(l -> l.arrival().epoch().equals(layer.arrival().epoch()) && l.arrival().step() == layer.arrival().step()
                && l.arrival().kind() == SparseLandscapeEvolution.TransferKind.HILLSLOPE).count();
        check(coeval == 1, "face traversal order cannot invent coeval vertical layering");
        rejects(UnsupportedOperationException.class, () -> layer.arrival().transferIndices().clear(), "immutable coeval transfer lineage");
        verifyColumns(f, p);
        System.out.println("SEDIMENT_COEVAL_DIFFUSION_OK accepted_faces=2 receiver_layers=1 distinct_sources=2 actual_history=true face_order_not_chronology=true");
    }
    private static void close(double a, double b, String message) { check(Double.isFinite(a) && Double.isFinite(b) && Math.abs(a - b) <= 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))), message + ": " + a + "/" + b); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); } catch (Throwable failure) { if (!type.isInstance(failure)) throw failure; checks++; }
    }
}
