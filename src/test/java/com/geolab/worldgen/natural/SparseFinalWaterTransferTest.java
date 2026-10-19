package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.AbstractList;
import java.util.ArrayList;
import java.util.List;

/** Actual solved exporter -> actual separate finite sink; no natural-boundary claim. */
public final class SparseFinalWaterTransferTest {
    private static final SparseFinalHydrology.Limits WATER = new SparseFinalHydrology.Limits(2_000, 4_000, 2_000_000, 96, 1e-10, 100);
    private static final SparseFinalWaterTransfer.Limits LIMITS = new SparseFinalWaterTransfer.Limits(4_000_000, 20, WATER);
    private static final String PORT = "port/v/1/0";
    private static final double SOURCE_VOLUME = 16.0 / 3 + .001;
    private static final NaturalSparseParentPlan.Identity IDENTITY = new NaturalSparseParentPlan.Identity(27,
            "finite-terminal-test", "shared-physical-fixture-v1", "fixture-host", 0);
    private static final List<SparseFinalWaterTransfer.Route> ROUTES = List.of(new SparseFinalWaterTransfer.Route(PORT, "c/0/0"));
    private static int checks;
    private SparseFinalWaterTransferTest() { }

    public static void main(String[] args) {
        var donor = donor(SOURCE_VOLUME, .5, "c/0/0"); var receiver = receiver();
        var positive = compile(donor, receiver, ROUTES, List.of(), LIMITS).requireComplete();
        check(positive.transfers().size() == 1, "one actual finite transfer");
        var transfer = positive.transfers().getFirst();
        check(transfer.cubicMetres() > 0, "positive source export reaches receiver");
        close(positive.donor().ledger().continuousTriangleStorageCubicMetres(), 16.0 / 3, "analytic square-pyramid source spill capacity");
        close(transfer.cubicMetres(), .001, "analytic input less source capacity becomes actual export");
        check(transfer.cubicMetres() == positive.donor().exports().getFirst().cubicMetres(), "entire export spent exactly once");
        check(transfer.cubicMetres() == positive.receiver().ledger().newReceiptInputCubicMetres(), "exact receiver receipt quantity");
        check(transfer.sourceWaterFingerprint().equals(positive.donor().fingerprint()), "receipt account binds actual source solve");
        check(positive.sharedIdentityFingerprint().equals(IDENTITY.fingerprint()) && positive.sourceFingerprint().equals("shared-source"), "detached program retains shared scientific source identity");
        close(positive.ledger().retainedInputCubicMetres(), SOURCE_VOLUME, "rain counted once over disjoint support");
        close(positive.ledger().finalStorageCubicMetres(), SOURCE_VOLUME, "two-support total finite storage");
        close(integral(donor, positive.donor()) + integral(receiver, positive.receiver()), SOURCE_VOLUME, "independent full-triangle storage integration");
        check(positive.receiver().sample(5, 1).depthMetres() == 0, "actual entry node above final receiver lake");
        check(positive.receiver().lakes().getFirst().surfaceYMetres() < .25, "receiver stays below its unprescribed exterior spill");
        check(!positive.publicationAuthorized() && !positive.streamDischargeJustified(), "no native/transient authority");
        check(positive.fingerprint().equals(compile(donor, receiver, ROUTES, List.of(), LIMITS).requireComplete().fingerprint()), "same inputs deterministic");
        rejects(() -> positive.transfers().clear(), "detached transfer list immutable");

        unknown(compile(donor, receiver, List.of(), List.of(), LIMITS), SparseFinalWaterTransfer.Reason.UNASSIGNED_EXPORT);
        unknown(compile(donor, receiver, List.of(ROUTES.getFirst(), ROUTES.getFirst()), List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        unknown(compile(donor, receiver, List.of(new SparseFinalWaterTransfer.Route("missing", "c/0/0")), List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        unknown(compile(donor, receiver, List.of(new SparseFinalWaterTransfer.Route(PORT, "c/1/0")), List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        unknown(compile(donor(SOURCE_VOLUME, .75, "c/0/0"), receiver, ROUTES, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        unknown(compile(donor(SOURCE_VOLUME, .5, "renamed-endpoint"), receiver, ROUTES, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        unknown(compile(donor(SOURCE_VOLUME, .5, "c/0/0", 6), receiver(1), ROUTES, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        var badSeam = receiver.mesh().nodes().stream().map(n -> new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.xMetres() == 4 ? 3.5 : n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(),
                n.rainfallMetresPerYear(), n.runoffFraction(), n.parameters())).toList();
        unknown(compile(donor, rebuild(receiver, badSeam, receiver.mesh().ports()), ROUTES, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.INVALID_ROUTE);
        unknown(compile(donor, donor, ROUTES, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.OVERLAPPING_SUPPORT);
        var high = donor(20, .5, "c/0/0");
        unknown(compile(high, receiver, ROUTES, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.RECEIVER_UNKNOWN);
        unknown(compile(high, receiver, ROUTES, SparseFinalHydrologyTest.walls(receiver, 20), LIMITS), SparseFinalWaterTransfer.Reason.BACKWATER_UNRESOLVED);
        var rainyNodes = receiver.mesh().nodes().stream().map(n -> new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(), 1, 1, n.parameters())).toList();
        var rainyReceiver = rebuild(receiver, rainyNodes, receiver.mesh().ports());
        unknown(compile(donor(1, .5, "c/0/0"), rainyReceiver, ROUTES, SparseFinalHydrologyTest.walls(rainyReceiver, 20), LIMITS),
                SparseFinalWaterTransfer.Reason.BACKWATER_UNRESOLVED);
        var exportingReceiver = exportingReceiver(receiver);
        var sinkBoundary = SparseFinalHydrologyTest.supportedBoundary(exportingReceiver,
                List.of(SparseFinalHydrologyTest.outlet(exportingReceiver, "v/1/0", "v/2/0", "port/v/1/0")), 20);
        unknown(compile(high, exportingReceiver, ROUTES, sinkBoundary, LIMITS), SparseFinalWaterTransfer.Reason.RECEIVER_EXPORT);
        unknown(SparseFinalWaterTransfer.compile(parent(donor), List.of(), parent(receiver), List.of(), ROUTES, LIMITS), SparseFinalWaterTransfer.Reason.DONOR_UNKNOWN);

        var shifted = new SparseFinalWaterTransfer.Parent(IDENTITY, "shared-source", "foreign", receiver.mesh(),
                new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("different", 2, 1,
                        java.util.Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), receiver.plan().limits()),
                receiver.execution(), receiver.frozen());
        unknown(SparseFinalWaterTransfer.compile(parent(donor), boundary(donor), shifted, List.of(), ROUTES, LIMITS), SparseFinalWaterTransfer.Reason.FOREIGN_CONTEXT);
        var corrupt = new SparseFinalWaterTransfer.Parent(IDENTITY, "shared-source", receiver.id(), receiver.mesh(), receiver.plan(), donor.execution(), receiver.frozen());
        unknown(SparseFinalWaterTransfer.compile(parent(donor), boundary(donor), corrupt, List.of(), ROUTES, LIMITS), SparseFinalWaterTransfer.Reason.UNSUPPORTED_HISTORY);
        var foreignSeed = new NaturalSparseParentPlan.Identity(28, IDENTITY.modelId(), IDENTITY.recipeSignature(), IDENTITY.hostFingerprint(), 0);
        var foreignReceiver = new SparseFinalWaterTransfer.Parent(foreignSeed, "shared-source", receiver.id(), receiver.mesh(), receiver.plan(), receiver.execution(), receiver.frozen());
        unknown(SparseFinalWaterTransfer.compile(parent(donor), boundary(donor), foreignReceiver, List.of(), ROUTES, LIMITS), SparseFinalWaterTransfer.Reason.FOREIGN_CONTEXT);
        var foreignSource = new SparseFinalWaterTransfer.Parent(IDENTITY, "foreign-source", receiver.id(), receiver.mesh(), receiver.plan(), receiver.execution(), receiver.frozen());
        unknown(SparseFinalWaterTransfer.compile(parent(donor), boundary(donor), foreignSource, List.of(), ROUTES, LIMITS), SparseFinalWaterTransfer.Reason.FOREIGN_CONTEXT);
        budgetsAndCancellation(donor, receiver);
        actualParentIntegration(donor.plan());
        finiteSupplySweep(receiver);
        System.out.println("SPARSE_FINAL_WATER_TRANSFER_OK checks=" + checks + " transferred_m3=" + transfer.cubicMetres()
                + " storage_m3=" + positive.ledger().finalStorageCubicMetres() + " natural_history_closed=false publication=false");
    }

    private static void finiteSupplySweep(SparseFinalHydrologyTest.Fixture receiver) {
        for (double extra : new double[] {0, 1e-5, 1e-4, .001, .005, .01}) {
            double input = 16.0 / 3 + extra; var source = donor(input, .5, "c/0/0");
            var outcome = compile(source, receiver, ROUTES, List.of(), LIMITS); var p = outcome.requireComplete();
            close(p.ledger().internalTransferCubicMetres(), extra, "finite extra inventory follows analytic source capacity");
            close(p.ledger().finalStorageCubicMetres(), input, "sweep closes whole component");
            close(integral(source, p.donor()) + integral(receiver, p.receiver()), input, "sweep independent geometry integration");
            check(extra == 0 ? p.transfers().isEmpty() : p.transfers().size() == 1, "no fabricated zero-source transfer");
        }
    }

    private static void actualParentIntegration(SparseLandscapeEvolution.Plan plan) {
        var source = new NaturalSparseParentPlan.Source() {
            @Override public String fingerprint() { return "shared-global-laboratory-rain-bed-source-v1"; }
            @Override public String hostFingerprint() { return IDENTITY.hostFingerprint(); }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
                double x = key.xMetres(2), z = key.zMetres(2), bed = 4;
                if (x == 3 && z == 1 || x == 7 && z == 1) bed = 0;
                else if (x == 5 && z == 1) bed = .5;
                else if (x == 6 && (z == 0 || z == 2)) bed = .25;
                return new NaturalSparseParentPlan.NodeData(bed, 0, .25, x < 4 ? SOURCE_VOLUME / 32 : 0, 1,
                        new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
            }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q) {
                if (q.inside().x() == 2 && q.inside().z() == 0 && q.outside().x() == 2 && q.outside().z() == 0)
                    return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.SUPPORTED_PORT,
                            q.fingerprint(), "Explicit laboratory final-transfer port; no inferred natural divide", true, 0, true, false, 0, 0, 0);
                return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed laboratory history boundary, not a natural divide certificate");
            }
        };
        var limits = new NaturalSparseParentPlan.Limits(2, 2_000, 2_000_000, 0);
        var left = NaturalSparseParentPlan.compile(IDENTITY, List.of(new NaturalSparseParentPlan.Window("left",
                new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(0, 0, 1, 1))), source, plan, limits);
        var right = NaturalSparseParentPlan.compile(IDENTITY, List.of(new NaturalSparseParentPlan.Window("right",
                new com.geolab.worldgen.metre.StagedMetrePatch.Bounds(6, 0, 1, 1))), source, plan, limits);
        left.requireComplete(); right.requireComplete();
        check(!left.mesh().context().parentId().equals(right.mesh().context().parentId()), "real adjacent parents retain distinct domain identities");
        check(left.identity().equals(right.identity()) && left.sourceFingerprint().equals(source.fingerprint()), "retained shared identity/source binding");
        String port = left.mesh().ports().stream().filter(p -> p.mode() == SparseLandscapeEvolution.BoundaryMode.SUPPORTED).findFirst().orElseThrow().id();
        var f = new SparseFinalHydrologyTest.Fixture(left.fingerprint(), left.mesh(), left.plan(), left.evolution(), left.reconstruction());
        var supports = SparseFinalHydrologyTest.supportedBoundary(f,
                List.of(SparseFinalHydrologyTest.outlet(f, "global/corner/2/0", "global/corner/2/1", port)), 20);
        var outcome = SparseFinalWaterTransfer.compile(SparseFinalWaterTransfer.Parent.of(left), supports,
                SparseFinalWaterTransfer.Parent.of(right), List.of(), List.of(new SparseFinalWaterTransfer.Route(port, "global/centre/2/0")), LIMITS);
        var program = outcome.requireComplete();
        check(program.transfers().size() == 1 && program.transfers().getFirst().cubicMetres() > 0, "real parent path transfers positive finite inventory");
        close(program.ledger().retainedInputCubicMetres(), SOURCE_VOLUME, "real global rainfall is counted on disjoint area shares");
        close(program.ledger().finalStorageCubicMetres(), SOURCE_VOLUME, "real parent finite storage closure");
        var rightFixture = new SparseFinalHydrologyTest.Fixture(right.fingerprint(), right.mesh(), right.plan(), right.evolution(), right.reconstruction());
        close(integral(f, program.donor()) + integral(rightFixture, program.receiver()), SOURCE_VOLUME, "real parents independent triangle-volume oracle");
        var retry = SparseFinalWaterTransfer.compile(SparseFinalWaterTransfer.Parent.of(left), supports,
                SparseFinalWaterTransfer.Parent.of(right), List.of(), List.of(new SparseFinalWaterTransfer.Route(port, "global/centre/2/0")), LIMITS);
        check(retry.requireComplete().fingerprint().equals(program.fingerprint()), "real parents deterministic without rewriting their context");
    }

    private static void budgetsAndCancellation(SparseFinalHydrologyTest.Fixture d, SparseFinalHydrologyTest.Fixture r) {
        var exact = compile(d, r, ROUTES, List.of(), LIMITS);
        var tight = new SparseFinalWaterTransfer.Limits(exact.workConsumed(), 20, WATER);
        var tightResult = compile(d, r, ROUTES, List.of(), tight);
        check(tightResult.requireComplete().ledger().equals(exact.requireComplete().ledger())
                && tightResult.workConsumed() == exact.workConsumed(), "exact combined allowance reproduces physical ledger and work");
        var shortBudget = new SparseFinalWaterTransfer.Limits(exact.workConsumed() - 1, 20, WATER);
        var shortResult = compile(d, r, ROUTES, List.of(), shortBudget);
        unknown(shortResult, SparseFinalWaterTransfer.Reason.WORK_EXHAUSTED);
        check(shortResult.workConsumed() <= shortBudget.maximumWork(), "no budget overrun/partial products");
        var unreadable = new AbstractList<SparseFinalWaterTransfer.Route>() {
            @Override public int size() { return Integer.MAX_VALUE; }
            @Override public SparseFinalWaterTransfer.Route get(int i) { throw new AssertionError("Oversized external inventory inspected/copied"); }
        };
        unknown(compile(d, r, unreadable, List.of(), LIMITS), SparseFinalWaterTransfer.Reason.WORK_EXHAUSTED);
        var unreadableBoundary = new AbstractList<SparseFinalHydrology.BoundarySupport>() {
            @Override public int size() { return Integer.MAX_VALUE; }
            @Override public SparseFinalHydrology.BoundarySupport get(int i) { throw new AssertionError("Oversized boundary inspected/copied"); }
        };
        unknown(SparseFinalWaterTransfer.compile(parent(d), unreadableBoundary, parent(r), unreadableBoundary, ROUTES, LIMITS), SparseFinalWaterTransfer.Reason.WORK_EXHAUSTED);
        int[] totalCheckpoints = {0};
        PlanningCancellation.run(() -> { totalCheckpoints[0]++; return false; }, () -> compile(d, r, ROUTES, List.of(), LIMITS));
        for (int allowance : new int[] {0, 12, 50, 100, 200, totalCheckpoints[0] - 2}) {
            int[] visited = {0};
            try {
                PlanningCancellation.run(() -> ++visited[0] > allowance, () -> compile(d, r, ROUTES, List.of(), LIMITS));
                throw new AssertionError("Cancellation did not interrupt bounded transfer stage " + allowance);
            } catch (PlanningCancellation.Cancelled expected) { checks++; }
            check(compile(d, r, ROUTES, List.of(), LIMITS).requireComplete().fingerprint().equals(exact.requireComplete().fingerprint()), "cancelled attempt does not spend/cache source stock");
        }
    }
    private static SparseFinalHydrologyTest.Fixture donor(double rainVolume, double datum, String endpoint) {
        return donor(rainVolume, datum, endpoint, 5);
    }
    private static SparseFinalHydrologyTest.Fixture donor(double rainVolume, double datum, String endpoint, double outsideX) {
        var f = SparseFinalHydrologyTest.square(2, 0, 4, rainVolume, 0, false);
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var p : f.mesh().ports()) {
            if (!p.id().equals(PORT)) ports.add(p);
            else ports.add(new SparseLandscapeEvolution.BoundaryPort(p.id(), p.canonicalContractId(),
                    "Prescribed laboratory conduit to actual separate finite receiver; not natural-history closure",
                    p.inside(), new SparseLandscapeEvolution.Endpoint(endpoint, outsideX, 1), SparseLandscapeEvolution.BoundaryMode.SUPPORTED,
                    datum, 0, true, false, 0, 0, 0));
        }
        return rebuild(f, f.mesh().nodes(), ports, "c/0/0", "donor/c/0/0");
    }
    private static SparseFinalHydrologyTest.Fixture receiver() {
        return receiver(0);
    }
    private static SparseFinalHydrologyTest.Fixture receiver(int shiftX) {
        var f = SparseFinalHydrologyTest.doubleBowl(); var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : f.mesh().nodes()) {
            double bed = n.id().equals("c/0/0") ? .5 : n.id().equals("c/1/0") ? 0 : n.id().startsWith("v/1/") ? .25 : 4;
            nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres() + 8 + shiftX, n.zMetres() + 2, n.areaSquareMetres(),
                    bed, 0, n.porosity(), 0, 1, n.parameters()));
        }
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var p : f.mesh().ports()) ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux(p.id(), p.canonicalContractId(),
                new SparseLandscapeEvolution.Endpoint(p.inside().nodeId(), p.inside().xMetres() + 8 + shiftX, p.inside().zMetres() + 2),
                new SparseLandscapeEvolution.Endpoint(p.outside().nodeId(), p.outside().xMetres() + 8 + shiftX, p.outside().zMetres() + 2)));
        return rebuild(f, nodes, ports);
    }
    private static SparseFinalHydrologyTest.Fixture exportingReceiver(SparseFinalHydrologyTest.Fixture receiver) {
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var p : receiver.mesh().ports()) {
            if (!p.id().equals("port/v/1/0")) ports.add(p);
            else ports.add(new SparseLandscapeEvolution.BoundaryPort(p.id(), p.canonicalContractId(), "Prescribed receiver-export negative control",
                    p.inside(), new SparseLandscapeEvolution.Endpoint("sink-outside", 7, -1), SparseLandscapeEvolution.BoundaryMode.SUPPORTED,
                    -1, 0, true, false, 0, 0, 0));
        }
        return rebuild(receiver, receiver.mesh().nodes(), ports);
    }
    private static SparseFinalHydrologyTest.Fixture rebuild(SparseFinalHydrologyTest.Fixture f, List<SparseLandscapeEvolution.Node> nodes,
                                                            List<SparseLandscapeEvolution.BoundaryPort> ports) {
        return rebuild(f, nodes, ports, "", "");
    }
    private static SparseFinalHydrologyTest.Fixture rebuild(SparseFinalHydrologyTest.Fixture f, List<SparseLandscapeEvolution.Node> nodes,
                                                            List<SparseLandscapeEvolution.BoundaryPort> ports, String from, String to) {
        java.util.function.UnaryOperator<String> rename = id -> id.equals(from) ? to : id;
        nodes = nodes.stream().map(n -> new SparseLandscapeEvolution.Node(rename.apply(n.id()), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(),
                n.runoffFraction(), n.parameters())).toList();
        var m = f.mesh();
        var edges = m.edges().stream().map(e -> new SparseLandscapeEvolution.Edge(e.id(), rename.apply(e.a()), rename.apply(e.b()),
                e.distanceMetres(), e.faceWidthMetres())).toList();
        var triangles = f.frozen().triangles().stream().map(t -> new SparseHistoryReconstruction.Triangle(t.id(), rename.apply(t.a()),
                rename.apply(t.b()), rename.apply(t.c()))).toList();
        var mesh = new SparseLandscapeEvolution.Mesh(m.context(), nodes, edges, m.boundaryNodeIds(), ports,
                m.disjointAreaEvidence(), m.completeExteriorSupport(), m.completeBoundaryEvidence());
        var execution = SparseLandscapeEvolution.evolve(mesh, f.plan());
        check(execution.status() == SparseLandscapeEvolution.Status.COMPLETE, "rebuilt physical history complete");
        var frozen = SparseHistoryReconstruction.freeze(mesh, f.plan(), execution, triangles);
        return new SparseFinalHydrologyTest.Fixture(NaturalDigests.digest("transfer-test", mesh.fingerprint(), execution.fingerprint(), frozen.fingerprint()),
                mesh, f.plan(), execution, frozen);
    }
    private static List<SparseFinalHydrology.BoundarySupport> boundary(SparseFinalHydrologyTest.Fixture f) {
        return SparseFinalHydrologyTest.supportedBoundary(f, List.of(SparseFinalHydrologyTest.outlet(f, "v/1/0", "v/1/1", PORT)), 20);
    }
    private static SparseFinalWaterTransfer.Parent parent(SparseFinalHydrologyTest.Fixture f) {
        return new SparseFinalWaterTransfer.Parent(IDENTITY, "shared-source", f.id(), f.mesh(), f.plan(), f.execution(), f.frozen());
    }
    private static SparseFinalWaterTransfer.Outcome compile(SparseFinalHydrologyTest.Fixture d, SparseFinalHydrologyTest.Fixture r,
            List<SparseFinalWaterTransfer.Route> routes, List<SparseFinalHydrology.BoundarySupport> receiverBoundary, SparseFinalWaterTransfer.Limits limits) {
        return SparseFinalWaterTransfer.compile(parent(d), boundary(d), parent(r), receiverBoundary, routes, limits);
    }
    private static double integral(SparseFinalHydrologyTest.Fixture f, SparseFinalHydrology.Result water) {
        double total = 0;
        for (var lake : water.lakes()) for (var t : f.frozen().triangles()) if (lake.triangleIds().contains(t.id())) {
            var a = f.execution().node(t.a()); var b = f.execution().node(t.b()); var c = f.execution().node(t.c());
            total += SparseFinalHydrology.triangleWaterVolume(new SparseFinalHydrology.Point(a.xMetres(), a.zMetres(), a.surfaceYMetres()),
                    new SparseFinalHydrology.Point(b.xMetres(), b.zMetres(), b.surfaceYMetres()),
                    new SparseFinalHydrology.Point(c.xMetres(), c.zMetres(), c.surfaceYMetres()), lake.surfaceYMetres());
        }
        return total;
    }
    private static void unknown(SparseFinalWaterTransfer.Outcome outcome, SparseFinalWaterTransfer.Reason reason) {
        check(!outcome.complete() && outcome.reason() == reason, "Expected " + reason + ", got " + outcome.reason() + ": " + outcome.detail());
        rejects(outcome::requireComplete, "failure publishes no partial stock/program");
    }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 2e-8 * Math.max(1, Math.abs(b)), message + ": " + a + " != " + b); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++; try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException expected) { }
    }
}
