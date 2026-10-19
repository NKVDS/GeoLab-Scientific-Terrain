package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Pure final-bed/inventory tests. Laboratory walls are explicit fixtures,
 * never a claim that a natural rectangle is an impermeable catchment. */
public final class SparseFinalHydrologyTest {
    private static int checks;
    private static final SparseFinalHydrology.Limits LIMITS = new SparseFinalHydrology.Limits(2_000, 4_000, 2_000_000, 96, 1e-10, 100);
    private static final SparseLandscapeEvolution.Parameters INERT = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
    private SparseFinalHydrologyTest() {}

    public static void main(String[] args) {
        exactTriangleHypsometry();
        dryAndFiniteBowl();
        mergeAndPartialSpill();
        supportedExportAndBoundaryRejection();
        simultaneousOutletAndSaddleRejection();
        foreignIncompleteAndReplayRejection();
        continuationInventoryAndAncestorReplay();
        materialDepositionChangesWater();
        observationsAndOrder();
        fixedBudgets();
        completeParentConvenience();
        System.out.println("SPARSE_FINAL_HYDROLOGY_TEST_OK checks=" + checks
                + " exact_pl_storage=true finite_fixture_only=true stream_discharge=false natural_world_approved=false game_tested=false");
    }

    private static void exactTriangleHypsometry() {
        var a = new SparseFinalHydrology.Point(-2, -3, 0);
        var b = new SparseFinalHydrology.Point(0, -3, 4);
        var c = new SparseFinalHydrology.Point(-2, -1, 4);
        close(SparseFinalHydrology.triangleWaterVolume(a, b, c, -1), 0, "dry triangle");
        close(SparseFinalHydrology.triangleWaterVolume(a, b, c, 0), 0, "level equals low point");
        close(SparseFinalHydrology.triangleWaterVolume(a, b, c, 2), 1.0 / 3, "cubic partial triangle integral");
        close(SparseFinalHydrology.triangleWaterVolume(a, b, c, 4), 8.0 / 3, "full-edge level");
        close(SparseFinalHydrology.triangleWaterVolume(a, b, c, 5), 14.0 / 3, "above all vertices");
        var flat = new SparseFinalHydrology.Point(-2, -1, 0);
        close(SparseFinalHydrology.triangleWaterVolume(a, new SparseFinalHydrology.Point(0, -3, 0), flat, 3), 6, "flat triangle");
        var mid = new SparseFinalHydrology.Point(0, -3, 2);
        close(SparseFinalHydrology.triangleWaterVolume(a, mid, c, 3), 25.0 / 12, "two-low-corner clip");
        rejects(() -> SparseFinalHydrology.triangleWaterVolume(a, c, b, 1), "clockwise triangle rejected");
    }

    private static void dryAndFiniteBowl() {
        var dry = square(0, 0, 4, 0, 0, false);
        var empty = solve(dry, List.of(), List.of()); complete(empty);
        check(empty.lakes().isEmpty() && empty.exports().isEmpty(), "zero inventory makes no water");
        close(empty.ledger().continuousTriangleStorageCubicMetres(), 0, "dry storage");

        var wet = square(0, 0, 4, 2.0 / 3, 0, false);
        var result = solve(wet, List.of(), List.of()); complete(result);
        check(result.lakes().size() == 1, "single physical bowl has one lake");
        var lake = result.lakes().get(0);
        close(lake.surfaceYMetres(), 2, "water head inverted from finite volume");
        close(lake.waterCubicMetres(), 2.0 / 3, "bowl triangle integral");
        close(result.ledger().retainedFiniteVolumeInputCubicMetres(), 2.0 / 3, "one executed FV stock");
        close(result.ledger().residualCubicMetres(), 0, "triangle storage closes FV input without treating density as head");
        check(result.sample(1, 1).depthMetres() > 1.99, "actual centre water column");
        check(result.sample(0, 0).surfaceYMetres().isEmpty(), "dry rim does not get a lake template");
        check(result.wetTriangles().size() == 4, "all four convex clipped footprints present");
        double fvAtThisHead = wet.execution().node("c/0/0").areaSquareMetres() * lake.surfaceYMetres();
        check(Math.abs(fvAtThisHead - lake.waterCubicMetres()) > 1,
                "FV centre area times depth is not the continuous PL water volume");
        var shallow = solve(dry, List.of(receipt(dry, "small", "c/0/0", 1e-8)), List.of()); complete(shallow);
        check(shallow.lakes().size() == 1 && shallow.lakes().get(0).surfaceYMetres() < .01,
                "insufficient visible water remains honestly sub-block and does not deepen its basin");
        check(!shallow.nativeBlockQuantizationPerformed() && !shallow.publicationAuthorized() && !shallow.streamDischargeJustified(),
                "standing-water evidence cannot authorize native/world or stream claims");
    }

    private static void mergeAndPartialSpill() {
        var f = doubleBowl(); var walls = walls(f, 20);
        double leftCap = branchVolume(f, "c/0/0", 2), rightCap = branchVolume(f, "c/1/0", 2);
        check(leftCap > 0 && rightCap > 0, "two nonzero capacities below real saddle");
        var result = solve(f, List.of(receipt(f, "left", "c/0/0", leftCap + rightCap + 1)), walls);
        complete(result);
        check(result.lakes().size() == 1 && result.lakes().get(0).surfaceYMetres() > 2,
                "filled lobes merge only above their actual triangle saddle");
        close(result.ledger().newReceiptInputCubicMetres(), leftCap + rightCap + 1, "same supplied inventory is not duplicated across merged lobes");
        close(result.ledger().residualCubicMetres(), 0, "merged volume conservation");

        var partial = solve(f, List.of(receipt(f, "left", "c/0/0", leftCap + rightCap * .4)), walls);
        complete(partial);
        check(partial.lakes().size() == 2, "one lobe at its spill fills the unique neighbouring underfilled lobe");
        var left = partial.lakes().stream().filter(l -> l.focus().nodeId().equals("c/0/0")).findFirst().orElseThrow();
        var right = partial.lakes().stream().filter(l -> l.focus().nodeId().equals("c/1/0")).findFirst().orElseThrow();
        close(left.surfaceYMetres(), 2, "donor remains at physical saddle");
        check(right.surfaceYMetres() > 0 && right.surfaceYMetres() < 2, "recipient remains below connecting saddle");
        close(right.waterCubicMetres(), rightCap * .4, "only the finite donor overflow is transferred");
        close(partial.ledger().residualCubicMetres(), 0, "partial spill closes stock");

        var separate = solve(f, List.of(receipt(f, "left", "c/0/0", leftCap * .2),
                receipt(f, "right", "c/1/0", rightCap * .7)), walls);
        complete(separate);
        check(separate.lakes().size() == 2, "separate inventories do not mechanically equalize disconnected ponds");
        check(Math.abs(separate.lakes().get(0).surfaceYMetres() - separate.lakes().get(1).surfaceYMetres()) > .1,
                "unconnected lake heads stay independent");
    }

    private static void supportedExportAndBoundaryRejection() {
        var f = square(-4, -6, 4, 0, 0, true);
        double rimVolume = totalVolume(f, 4);
        var receipt = receipt(f, "finite", "c/0/0", rimVolume + 3);
        var unknown = solve(f, List.of(receipt), List.of());
        unknown(unknown, SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN);
        check(unknown.boundaryGaps().size() == 4, "all tied first unclosed physical rim edges reported, not an arbitrary one");
        check(unknown.finalGeometryFingerprint().equals(f.frozen().finalField().fingerprint()), "gap feedback binds the exact refused final geometry");
        var expectedEdges = new TreeSet<String>();
        for (var wall : walls(f, 0)) expectedEdges.add(wall.a() + "|" + wall.b());
        var actualEdges = new TreeSet<String>();
        for (var gap : unknown.boundaryGaps()) {
            actualEdges.add(gap.a() + "|" + gap.b()); close(gap.activationHeadMetres(), 4, "missing-edge lower bed endpoint threshold");
        }
        check(actualEdges.equals(expectedEdges), "structured gaps are all and only actual exterior triangle edges");
        var exit = outlet(f, "v/0/0", "v/1/0", "port/v/0/0");
        var partiallySupported = solve(f, List.of(receipt), List.of(exit));
        unknown(partiallySupported, SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN);
        check(partiallySupported.boundaryGaps().size() == 3, "real supported tied outlet not misreported as missing support");
        var result = solve(f, List.of(receipt), supportedBoundary(f, List.of(exit), 20)); complete(result);
        close(result.lakes().get(0).surfaceYMetres(), 4, "finite export sets head to the actual sill, not volume");
        close(result.ledger().continuousTriangleStorageCubicMetres(), rimVolume, "only actual sill capacity remains");
        close(result.ledger().finalExportCubicMetres(), 3, "only finite surplus is exported");
        check(result.exports().size() == 1 && result.exports().get(0).portId().equals("port/v/0/0"), "export uses a real mesh receiver");
        close(result.exports().get(0).downstreamDatumYMetres(), .5, "actual supported downstream datum retained");
        check(result.boundaryGaps().isEmpty(), "complete export result has no missing edges");
        check(!result.streamDischargeJustified(), "finite exported cubic metres do not imply final m3/s discharge");
        var wrongEdge = outlet(f, "v/1/0", "v/1/1", "port/v/0/0");
        unknown(solve(f, List.of(receipt), List.of(wrongEdge)), SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
        var finiteWalls = walls(f, 5);
        var exceeded = solve(f, List.of(receipt(f, "too-much", "c/0/0", totalVolume(f, 5) + 1)), finiteWalls);
        unknown(exceeded, SparseFinalHydrology.UnknownReason.BOUNDARY_UNKNOWN);
        check(exceeded.boundaryGaps().size() == 4, "finite containment expiry requests all real edges, never infinite walls");
        for (var gap : exceeded.boundaryGaps()) close(gap.activationHeadMetres(), 5, "expiry threshold not original bed or invented head");
    }

    private static void foreignIncompleteAndReplayRejection() {
        var f = square(0, 0, 4, 0, 0, false); var r = receipt(f, "water", "c/0/0", 1);
        var foreign = new SparseFinalHydrology.WaterReceipt(r.id(), r.sourceAccountId(), "foreign", r.finalGeometryFingerprint(),
                r.sourceExecutionFingerprint(), r.receivingNodeId(), 1, 1, "foreign fixture");
        unknown(solve(f, List.of(foreign), List.of()), SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
        unknown(solve(f, List.of(r, r), List.of()), SparseFinalHydrology.UnknownReason.REPLAYED_STOCK);
        var replay = new SparseFinalHydrology.WaterReceipt("replay", "source", f.id(), f.frozen().finalField().fingerprint(),
                f.execution().fingerprint(), "c/0/0", 1, 1, "attempt to reimport executed runoff");
        unknown(solve(f, List.of(replay), List.of()), SparseFinalHydrology.UnknownReason.REPLAYED_STOCK);
        var renamed = new SparseFinalHydrology.WaterReceipt("renamed", r.sourceAccountId(), r.parentFingerprint(), r.finalGeometryFingerprint(),
                r.sourceExecutionFingerprint(), r.receivingNodeId(), 1, 1, "same account with a renamed receipt");
        unknown(solve(f, List.of(r, renamed), List.of()), SparseFinalHydrology.UnknownReason.REPLAYED_STOCK);
        var other = square(0, 0, 5, 0, 0, false);
        unknown(SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), other.frozen(), List.of(), List.of(), LIMITS),
                SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
        var low = new SparseLandscapeEvolution.Plan(f.plan().epochs(), new SparseLandscapeEvolution.Limits(20, 20, 20, 1, 1, 1e-8, .2, 1e-8));
        var incomplete = SparseLandscapeEvolution.evolve(f.mesh(), low);
        unknown(SparseFinalHydrology.solveBound(f.id(), f.mesh(), low, incomplete, f.frozen(), List.of(), List.of(), LIMITS),
                SparseFinalHydrology.UnknownReason.INCOMPLETE_PARENT);
        var highReceipt = receipt(doubleBowl(), "high", "v/1/0", 1);
        var two = doubleBowl();
        unknown(solve(two, List.of(highReceipt), walls(two, 20)), SparseFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
        rejects(() -> new SparseFinalHydrology.WaterReceipt("id", "source", "parent", "geometry", "process", "node", 1, 2, "finite source"),
                "source inventory cannot be exceeded");
    }

    private static void simultaneousOutletAndSaddleRejection() {
        var original = square(0, 0, 4, 0, 0, true);
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var port : original.mesh().ports()) {
            if (port.inside().nodeId().equals("v/1/1")) ports.add(new SparseLandscapeEvolution.BoundaryPort(port.id(),
                    port.canonicalContractId(), "Independent supported downstream receiver", port.inside(), port.outside(),
                    SparseLandscapeEvolution.BoundaryMode.SUPPORTED, .5, 0, true, false, 0, 0, 0));
            else ports.add(port);
        }
        var mesh = new SparseLandscapeEvolution.Mesh(original.mesh().context(), original.mesh().nodes(), original.mesh().edges(),
                original.mesh().boundaryNodeIds(), ports, original.mesh().disjointAreaEvidence(), true, original.mesh().completeBoundaryEvidence());
        var execution = SparseLandscapeEvolution.evolve(mesh, original.plan());
        check(execution.status() == SparseLandscapeEvolution.Status.COMPLETE, "two supported receiver history complete");
        var frozen = SparseHistoryReconstruction.freeze(mesh, original.plan(), execution, original.frozen().triangles());
        var f = new Fixture("two-outlets", mesh, original.plan(), execution, frozen);
        var exits = List.of(outlet(f, "v/0/0", "v/1/0", "port/v/0/0"), outlet(f, "v/1/0", "v/1/1", "port/v/1/1"));
        unknown(solve(f, List.of(receipt(f, "excess", "c/0/0", totalVolume(f, 4) + 3)), supportedBoundary(f, exits, 20)),
                SparseFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
        var triple = fixture(-6, -2, 3, (x, z, centre) -> centre ? 0 : x == 1 || x == 2 ? 2 : 10, 0, 0, false);
        double leftCapacity = branchVolume(triple, "c/0/0", 2), nextCapacity = branchVolume(triple, "c/1/0", 2);
        unknown(solve(triple, List.of(receipt(triple, "partial", "c/0/0", leftCapacity + nextCapacity * .4)), walls(triple, 20)),
                SparseFinalHydrology.UnknownReason.ROUTING_AMBIGUOUS);
    }

    private static void continuationInventoryAndAncestorReplay() {
        var first = square(0, 0, 4, 2.0 / 3, 0, false);
        var firstCheckpoint = first.execution().checkpoint();
        var second = SparseLandscapeEvolution.evolve(first.mesh(), firstCheckpoint, firstCheckpoint.fingerprint(), first.plan());
        check(second.status() == SparseLandscapeEvolution.Status.COMPLETE, "second finite history complete");
        var secondCheckpoint = second.checkpoint();
        var third = SparseLandscapeEvolution.evolve(first.mesh(), secondCheckpoint, secondCheckpoint.fingerprint(), first.plan());
        check(third.status() == SparseLandscapeEvolution.Status.COMPLETE, "third finite history complete");
        var frozen = SparseHistoryReconstruction.freeze(first.mesh(), first.plan(), third, first.frozen().triangles());
        var finalFixture = new Fixture("three-stage-parent", first.mesh(), first.plan(), third, frozen);
        var water = solve(finalFixture, List.of(), List.of()); complete(water);
        close(water.ledger().retainedFiniteVolumeInputCubicMetres(), 2, "three stages carry one conserved finite water stock");
        close(water.ledger().continuousTriangleStorageCubicMetres(), 2, "inherited water is consumed only once by final lakes");
        for (String ancestor : List.of(first.execution().fingerprint(), firstCheckpoint.fingerprint(),
                second.fingerprint(), secondCheckpoint.fingerprint(), first.mesh().fingerprint())) {
            var replay = new SparseFinalHydrology.WaterReceipt("renamed-history", "renamed-source", finalFixture.id(),
                    frozen.finalField().fingerprint(), ancestor, "c/0/0", 2.0 / 3, 2.0 / 3,
                    "Attempt to reimport an ancestor's already inherited finite inventory");
            unknown(solve(finalFixture, List.of(replay), List.of()), SparseFinalHydrology.UnknownReason.REPLAYED_STOCK);
        }
    }

    private static void materialDepositionChangesWater() {
        var before = square(0, 0, 2, 1, 0, true);
        var after = square(0, 0, 2, 1, 1, true);
        check(after.execution().solidBalance().depositedCubicMetres() > .9, "fixture executes real finite material deposition");
        check(after.execution().node("v/0/0").surfaceYMetres() > before.execution().node("v/0/0").surfaceYMetres() + 1,
                "executed deposits raise the real outlet corner");
        var beforeSupports = supportedBoundary(before, List.of(outlet(before, "v/0/0", "v/1/0", "port/v/0/0")), 20);
        var afterSupports = supportedBoundary(after, List.of(outlet(after, "v/0/0", "v/1/0", "port/v/0/0")), 20);
        var a = solve(before, List.of(), beforeSupports); var b = solve(after, List.of(), afterSupports);
        complete(a); complete(b);
        check(b.lakes().get(0).surfaceYMetres() > a.lakes().get(0).surfaceYMetres(), "deposited final bed changes finite lake hypsometry");
        check(!a.finalGeometryFingerprint().equals(b.finalGeometryFingerprint()), "water evidence is invalidated by actual material change");
        check(b.lakes().get(0).nextSpillYMetres() > a.lakes().get(0).nextSpillYMetres(), "material raises actual final outlet spill");
        check(Math.abs(b.sample(.1, .1).depthMetres() - a.sample(.1, .1).depthMetres()) > .01,
                "shoreline/depth is reconstructed from deposits instead of preserving a template");
        unknown(solve(after, List.of(), beforeSupports), SparseFinalHydrology.UnknownReason.FOREIGN_EVIDENCE);
    }

    private static void observationsAndOrder() {
        var f = square(-4, -6, 4, 2.0 / 3, 0, false); var result = solve(f, List.of(), List.of()); complete(result);
        var a = result.observe(new NaturalSparseParentPlan.Window("west", new StagedMetrePatch.Bounds(-4, -6, 2, 3)));
        var b = result.observe(new NaturalSparseParentPlan.Window("east", new StagedMetrePatch.Bounds(-3, -6, 2, 3)));
        for (int z = -6; z <= -4; z++) {
            check(a.at(-3, z).equals(b.at(-3, z)), "adjacent/overlapping observers sample one exact shared water solution");
            check(a.parentFingerprint().equals(b.parentFingerprint()), "views share parent identity without duplicated stock");
        }
        rejects(() -> a.at(-2, -5), "observation cannot enlarge its window");
        rejects(() -> result.sample(-100, -100), "sampling never extrapolates beyond triangles");
        var two = doubleBowl(); var r1 = receipt(two, "one", "c/0/0", 1); var r2 = receipt(two, "two", "c/1/0", .3);
        var boundary = walls(two, 20); var reversed = new ArrayList<>(boundary); Collections.reverse(reversed);
        var first = solve(two, List.of(r1, r2), boundary); var second = solve(two, List.of(r2, r1), reversed);
        complete(first); complete(second);
        check(first.fingerprint().equals(second.fingerprint()), "receipt and boundary order do not alter result or work");
        var reverseMesh = new SparseLandscapeEvolution.Mesh(f.mesh().context(), reversed(f.mesh().nodes()), reversed(f.mesh().edges()),
                f.mesh().boundaryNodeIds(), reversed(f.mesh().ports()), f.mesh().disjointAreaEvidence(), true, f.mesh().completeBoundaryEvidence());
        var executed = SparseLandscapeEvolution.evolve(reverseMesh, f.plan());
        var frozen = SparseHistoryReconstruction.freeze(reverseMesh, f.plan(), executed, reversed(f.frozen().triangles()));
        var shuffled = SparseFinalHydrology.solveBound(f.id(), reverseMesh, f.plan(), executed, frozen, List.of(), List.of(), LIMITS);
        complete(shuffled); check(result.fingerprint().equals(shuffled.fingerprint()), "mesh/triangle input order is canonical, including negative coordinates");
    }

    private static void fixedBudgets() {
        var f = square(0, 0, 4, 2.0 / 3, 0, false);
        var minimal = new SparseFinalHydrology.Limits(20, 20, 1, 96, 1e-10, 100);
        var a = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(), List.of(), minimal);
        var b = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(), List.of(), minimal);
        unknown(a, SparseFinalHydrology.UnknownReason.WORK_EXHAUSTED); unknown(b, SparseFinalHydrology.UnknownReason.WORK_EXHAUSTED);
        check(a.workConsumed() <= 1 && a.fingerprint().equals(b.fingerprint()), "no cache reset or call-order lottery extends deterministic allowance");
        var exact = solve(f, List.of(), List.of()); complete(exact);
        var oneLess = new SparseFinalHydrology.Limits(20, 20, exact.workConsumed() - 1, 96, 1e-10, 100);
        var budget = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), List.of(), List.of(), oneLess);
        unknown(budget, SparseFinalHydrology.UnknownReason.WORK_EXHAUSTED);
        check(budget.workConsumed() <= oneLess.maximumWork(), "late footprint/export work uses the same fixed budget");
        var oneIteration = new SparseFinalHydrology.Limits(20, 20, 1_000_000, 1, 1e-12, 100);
        var unresolved = SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(),
                List.of(receipt(f, "extra", "c/0/0", .1)), List.of(), oneIteration);
        unknown(unresolved, SparseFinalHydrology.UnknownReason.HEAD_UNRESOLVED);
    }

    private static void completeParentConvenience() {
        var source = new NaturalSparseParentPlan.Source() {
            @Override public String fingerprint() { return "finite-dry-laboratory-v1"; }
            @Override public String hostFingerprint() { return "host"; }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
                return new NaturalSparseParentPlan.NodeData(-100, 0, .25, 0, 0, INERT);
            }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.divide(q, "Prescribed laboratory wall, not a natural divide inferred from a rectangle");
            }
        };
        var plan = plan(); var window = new NaturalSparseParentPlan.Window("tiny", new StagedMetrePatch.Bounds(-1, -1, 1, 1));
        var identity = new NaturalSparseParentPlan.Identity(17, "test-natural", "recipe", "host", 0);
        var parent = NaturalSparseParentPlan.compile(identity, List.of(window), source, plan, new NaturalSparseParentPlan.Limits(2, 2_000, 2_000_000, 0));
        check(parent.status() == NaturalSparseParentPlan.Status.COMPLETE, "complete sparse parent fixture");
        var water = SparseFinalHydrology.solve(parent, LIMITS); complete(water);
        check(water.parentFingerprint().equals(parent.fingerprint()), "complete parent factory preserves exact authoritative parent fingerprint");
        var unknownSource = new NaturalSparseParentPlan.Source() {
            @Override public String fingerprint() { return "unknown-exterior"; }
            @Override public String hostFingerprint() { return "host"; }
            @Override public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) { return source.node(key); }
            @Override public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q) {
                return NaturalSparseParentPlan.BoundaryWitness.unknown(q, "Missing upstream history evidence");
            }
        };
        var missing = NaturalSparseParentPlan.compile(identity, List.of(window), unknownSource, plan, new NaturalSparseParentPlan.Limits(2, 2_000, 2_000_000, 0));
        unknown(SparseFinalHydrology.solve(missing, LIMITS), SparseFinalHydrology.UnknownReason.INCOMPLETE_PARENT);
    }

    record Fixture(String id, SparseLandscapeEvolution.Mesh mesh, SparseLandscapeEvolution.Plan plan,
                           SparseLandscapeEvolution.Result execution, SparseHistoryReconstruction.Frozen frozen) {}
    static Fixture square(int x, int z, double lowRim, double runoffVolume, double solidImport, boolean port) {
        return fixture(x, z, 1, (vx, vz, centre) -> centre ? 0 : vx == 0 && vz == 0 ? lowRim : 4,
                runoffVolume, solidImport, port);
    }
    static Fixture doubleBowl() {
        return fixture(-4, -2, 2, (vx, vz, centre) -> centre ? 0 : vx == 1 ? 2 : 10, 0, 0, false);
    }
    @FunctionalInterface private interface Heights { double height(int x, int z, boolean centre); }
    private static Fixture fixture(int originX, int originZ, int width, Heights heights, double rainfallVolume, double solidImport, boolean supportedPort) {
        int spacing = 2; var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        var area = new TreeMap<String, Double>(); var positions = new TreeMap<String, double[]>();
        var triangles = new ArrayList<SparseHistoryReconstruction.Triangle>();
        var neighbourSquares = new TreeMap<String, Integer>();
        for (int x = 0; x < width; x++) {
            String a = "v/" + x + "/0", b = "v/" + (x + 1) + "/0", c = "v/" + (x + 1) + "/1", d = "v/" + x + "/1", centre = "c/" + x + "/0";
            positions.put(a, new double[] {originX + spacing * x, originZ, heights.height(x, 0, false)});
            positions.put(b, new double[] {originX + spacing * (x + 1), originZ, heights.height(x + 1, 0, false)});
            positions.put(c, new double[] {originX + spacing * (x + 1), originZ + spacing, heights.height(x + 1, 1, false)});
            positions.put(d, new double[] {originX + spacing * x, originZ + spacing, heights.height(x, 1, false)});
            positions.put(centre, new double[] {originX + spacing * x + 1, originZ + 1, heights.height(x, 0, true)});
            for (String vertex : List.of(a, b, c, d)) { area.merge(vertex, 2.0 / 3, Double::sum); neighbourSquares.merge(vertex, 1, Integer::sum); }
            area.put(centre, 4.0 / 3);
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/0", a, b, centre));
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/1", b, c, centre));
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/2", c, d, centre));
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/3", d, a, centre));
        }
        double rain = rainfallVolume / (4 * width);
        positions.forEach((id, p) -> nodes.add(new SparseLandscapeEvolution.Node(id, p[0], p[1], area.get(id), p[2], 0, .25, rain, 1, INERT)));
        var byId = new TreeMap<String, SparseLandscapeEvolution.Node>(); nodes.forEach(n -> byId.put(n.id(), n));
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        for (int x = 0; x < width; x++) {
            String centre = "c/" + x + "/0";
            for (String corner : List.of("v/" + x + "/0", "v/" + (x + 1) + "/0", "v/" + (x + 1) + "/1", "v/" + x + "/1"))
                edges.add(new SparseLandscapeEvolution.Edge("edge/" + centre + "|" + corner, centre, corner, Math.sqrt(2), Math.sqrt(2)));
        }
        var boundaryIds = new TreeSet<String>(neighbourSquares.keySet()); var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (String id : boundaryIds) {
            var n = byId.get(id); String pid = "port/" + id;
            var outside = new SparseLandscapeEvolution.Endpoint("outside/" + id,
                    n.xMetres() == originX ? n.xMetres() - 1 : n.xMetres() + 1,
                    n.zMetres() == originZ ? n.zMetres() - 1 : n.zMetres() + 1);
            if (supportedPort && id.equals("v/0/0")) ports.add(new SparseLandscapeEvolution.BoundaryPort(pid, "boundary", "Surveyed laboratory receiver and finite material bin",
                    n.endpoint(), outside, SparseLandscapeEvolution.BoundaryMode.SUPPORTED, .5, 0, true, true, solidImport, solidImport, 0));
            else ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux(pid, "boundary", n.endpoint(), outside));
        }
        var context = new SparseLandscapeEvolution.Context("fixture", "fixture-host", "finite-final", "boundary", TallWorldSpec.scientificBareRock());
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, boundaryIds, ports,
                "Disjoint barycentric triangle areas", true, "Finite laboratory history with surveyed boundary faces");
        var plan = plan(); var result = SparseLandscapeEvolution.evolve(mesh, plan);
        check(result.status() == SparseLandscapeEvolution.Status.COMPLETE, "fixture evolution complete: " + result.detail());
        var frozen = SparseHistoryReconstruction.freeze(mesh, plan, result, triangles);
        String id = NaturalDigests.digest("final-water-test", mesh.fingerprint(), result.fingerprint(), frozen.fingerprint());
        return new Fixture(id, mesh, plan, result, frozen);
    }
    private static SparseLandscapeEvolution.Plan plan() {
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("executed", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), new SparseLandscapeEvolution.Limits(2_000, 4_000, 256, 2_000_000, 1, 1e-8, .2, 1e-8));
    }
    static SparseFinalHydrology.WaterReceipt receipt(Fixture f, String id, String node, double amount) {
        return new SparseFinalHydrology.WaterReceipt(id, "external-stock/" + id, f.id(), f.frozen().finalField().fingerprint(),
                "finite-independent-process/" + id, node, amount, amount, "Prescribed finite new laboratory water inventory");
    }
    static SparseFinalHydrology.BoundarySupport outlet(Fixture f, String a, String b, String port) {
        return new SparseFinalHydrology.BoundarySupport(a, b, f.id(), f.frozen().finalField().fingerprint(),
                SparseFinalHydrology.BoundaryKind.SUPPORTED_OUTLET, 0, port, "Surveyed entire exterior edge aperture to this supported finite receiver");
    }
    static List<SparseFinalHydrology.BoundarySupport> walls(Fixture f, double head) {
        var edges = new TreeMap<String, List<String>>(); var counts = new TreeMap<String, Integer>();
        for (var t : f.frozen().triangles()) for (var pair : List.of(List.of(t.a(), t.b()), List.of(t.b(), t.c()), List.of(t.c(), t.a()))) {
            var sorted = pair.stream().sorted().toList(); String id = sorted.toString(); counts.merge(id, 1, Integer::sum); edges.put(id, sorted);
        }
        var out = new ArrayList<SparseFinalHydrology.BoundarySupport>();
        edges.forEach((id, pair) -> {
            if (counts.get(id) == 1) out.add(new SparseFinalHydrology.BoundarySupport(pair.get(0), pair.get(1), f.id(), f.frozen().finalField().fingerprint(),
                    SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD, head, "", "Prescribed laboratory containment only through the named finite head"));
        }); return List.copyOf(out);
    }
    static List<SparseFinalHydrology.BoundarySupport> supportedBoundary(Fixture f,
            List<SparseFinalHydrology.BoundarySupport> exits, double head) {
        var supports = new ArrayList<>(exits);
        for (var wall : walls(f, head)) if (exits.stream().noneMatch(e -> e.a().equals(wall.a()) && e.b().equals(wall.b())))
            supports.add(wall);
        return List.copyOf(supports);
    }
    private static double branchVolume(Fixture f, String centre, double head) {
        double volume = 0;
        for (var t : f.frozen().triangles()) if (List.of(t.a(), t.b(), t.c()).contains(centre)) volume += triangleVolume(f, t, head);
        return volume;
    }
    private static double totalVolume(Fixture f, double head) {
        double sum = 0; for (var t : f.frozen().triangles()) sum += triangleVolume(f, t, head); return sum;
    }
    private static double triangleVolume(Fixture f, SparseHistoryReconstruction.Triangle t, double head) {
        return SparseFinalHydrology.triangleWaterVolume(point(f.execution().node(t.a())), point(f.execution().node(t.b())), point(f.execution().node(t.c())), head);
    }
    private static SparseFinalHydrology.Point point(SparseLandscapeEvolution.NodeState n) {
        return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.surfaceYMetres());
    }
    private static SparseFinalHydrology.Result solve(Fixture f, List<SparseFinalHydrology.WaterReceipt> receipts, List<SparseFinalHydrology.BoundarySupport> boundary) {
        return SparseFinalHydrology.solveBound(f.id(), f.mesh(), f.plan(), f.execution(), f.frozen(), receipts, boundary, LIMITS);
    }
    private static <T> List<T> reversed(List<T> input) { var copy = new ArrayList<>(input); Collections.reverse(copy); return copy; }
    private static void complete(SparseFinalHydrology.Result r) { check(r.status() == SparseFinalHydrology.Status.COMPLETE, "Expected COMPLETE: " + r.reason() + ": " + r.detail()); }
    private static void unknown(SparseFinalHydrology.Result r, SparseFinalHydrology.UnknownReason reason) {
        check(r.status() == SparseFinalHydrology.Status.UNKNOWN && r.reason() == reason, "Expected " + reason + ", got " + r.reason() + ": " + r.detail());
        rejects(r::ledger, "unknown result offers no partial authoritative ledger");
        rejects(r::lakes, "unknown result offers no partial lake geometry");
    }
    private static void close(double a, double b, String message) { check(Math.abs(a - b) <= 2e-8 * Math.max(1, Math.abs(b)), message + ": " + a + " != " + b); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++; try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException | IllegalStateException expected) { }
    }
}
