package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Process;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Standalone deterministic physical-model tests; no Minecraft/publication claim. */
public final class SparseLandscapeEvolutionTest {
    private static int checks;
    public static void main(String[] args) {
        rainfallAndDurationDriveActualValleys();
        streamUnitsAndStepConvergence();
        diffusionAndPorosity();
        actualCutFundsSettlementAndExport();
        finiteExplicitInventories();
        waterClosureAndNoInventedDrain();
        contemporaryReroutingAndHistory();
        canonicalSupportAndIdentity();
        unknownAndBoundedAtomicTrials();
        orderAndContextIsolation();
        unsupportedProcessesAndEnvelope();
        System.out.println("SPARSE_LANDSCAPE_EVOLUTION_TEST_OK checks=" + checks);
    }

    private static void streamUnitsAndStepConvergence() {
        var input = channel(1, 100, 1e6, 1e6);
        var epoch = new Epoch("rain", 10, 1, Set.of(Process.STREAM_EROSION));
        var coarse = evolve(input, new Plan(List.of(epoch), new Limits(100, 100, 10000, 1000000, 1, 1e-8, .2, 1e-10)));
        var medium = evolve(input, new Plan(List.of(epoch), new Limits(100, 100, 10000, 1000000, .5, 1e-8, .2, 1e-10)));
        var fine = evolve(input, new Plan(List.of(epoch), new Limits(100, 100, 10000, 1000000, .25, 1e-8, .2, 1e-10)));
        complete(coarse); complete(medium); complete(fine);
        double exact = 60 + 40 * Math.exp(-100 * Math.sqrt(100 / SECONDS_PER_YEAR) / 10 * 10);
        check(Math.abs(fine.node("a").surfaceYMetres() - exact) < Math.abs(medium.node("a").surfaceYMetres() - exact), "halving timestep converges toward stream-power ODE with documented discharge units");
        check(Math.abs(medium.node("a").surfaceYMetres() - exact) < Math.abs(coarse.node("a").surfaceYMetres() - exact), "first-order explicit steps converge rather than duration-dependent clipping");
        double measuredCut = 0;
        for (Node n : input.nodes()) measuredCut += (n.bedrockYMetres() - fine.node(n.id()).bedrockYMetres()) * n.areaSquareMetres();
        check(close(measuredCut, fine.solidBalance().detachedBedrockCubicMetres()), "detachment ledger measures executed representable bedrock geometry");
        var thresholdNodes = new ArrayList<Node>();
        for (Node n : input.nodes()) thresholdNodes.add(new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(),
                n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(),
                new Parameters(0, 100, 1e6, 1)));
        var belowThreshold = evolve(new Mesh(input.context(), thresholdNodes, input.edges(), input.boundaryNodeIds(), input.ports(), "areas", true, "closed"), streamPlan(10, 1));
        complete(belowThreshold);
        check(belowThreshold.solidBalance().detachedBedrockCubicMetres() == 0, "explicit discharge threshold disables unsupported channel cutting");
    }

    private static void rainfallAndDurationDriveActualValleys() {
        var dry = evolve(channel(0, 100, 10, 0), streamPlan(10, 1));
        complete(dry);
        check(dry.solidBalance().detachedBedrockCubicMetres() == 0, "zero rain disables channel cut without supplied inflow");
        check(dry.node("a").bedrockYMetres() == 100, "zero rain leaves actual bedrock unchanged");
        var low = evolve(channel(1, 100, 10, 0), streamPlan(10, 1));
        var high = evolve(channel(4, 100, 10, 0), streamPlan(10, 1));
        var shortRun = evolve(channel(1, 100, 10, 0), streamPlan(2, 1));
        complete(low); complete(high); complete(shortRun);
        check(low.node("a").surfaceYMetres() < 100, "physical valley is cut into supplied host");
        check(high.node("a").surfaceYMetres() < low.node("a").surfaceYMetres(), "increased runoff changes physical valley depth");
        check(low.node("a").surfaceYMetres() < shortRun.node("a").surfaceYMetres(), "history duration changes physical valley depth");
        check(low.history().size() == 1 && !low.history().get(0).before().isEmpty(), "nonempty actual history snapshots");
        check(!low.history().get(0).beforeFingerprint().equals(low.history().get(0).afterFingerprint()), "physical execution changes geometry fingerprint");
        balance(low); balance(high);
    }

    private static void diffusionAndPorosity() {
        var quiet = evolve(diffusion(0), diffusionPlan(5));
        var slow = evolve(diffusion(1), diffusionPlan(5));
        var fast = evolve(diffusion(10), diffusionPlan(5));
        complete(quiet); complete(slow); complete(fast);
        check(quiet.node("a").surfaceYMetres() == 20, "zero diffusivity is a physical no-op");
        check(slow.node("a").surfaceYMetres() < quiet.node("a").surfaceYMetres(), "diffusion lowers actual high sediment surface");
        check(fast.node("a").surfaceYMetres() < slow.node("a").surfaceYMetres(), "diffusivity controls hillslope relaxation");
        check(slow.node("b").surfaceYMetres() > 0, "paired transfer builds lower slope from real stock");
        check(slow.solidBalance().detachedBedrockCubicMetres() == 0, "soil diffusion does not manufacture bedrock weathering");
        check(close(slow.solidBalance().initialSedimentCubicMetres(), 1500), "initial porous bulk converts to solid volume");
        double transferred = slow.transfers().stream().filter(t -> t.kind() == TransferKind.HILLSLOPE).mapToDouble(Transfer::solidCubicMetres).sum();
        check(close(slow.node("b").sedimentBulkThicknessMetres() * 100 * .5, transferred), "receiver porosity expands bulk without adding solid");
        check(close(slow.node("a").sedimentSolidCubicMetres() + slow.node("b").sedimentSolidCubicMetres(), 1500), "hillslope donor/receiver solid closes");
        balance(slow); balance(fast);
        var highD = evolve(diffusion(1000), diffusionPlan(1));
        complete(highD);
        check(highD.acceptedSteps() > 1, "diffusion CFL bound produces deterministic substeps");
        check(highD.node("a").sedimentBulkThicknessMetres() >= 0, "bounded transfer cannot overdraw donor soil");
    }

    private static void actualCutFundsSettlementAndExport() {
        var deposition = evolve(channel(2, 100, 10, 0), streamPlan(5, 1));
        complete(deposition); balance(deposition);
        double cut = deposition.solidBalance().detachedBedrockCubicMetres();
        check(cut > 0 && deposition.solidBalance().depositedCubicMetres() > 0, "real channel cut funds real deposits");
        check(deposition.node("b").sedimentBulkThicknessMetres() > 0, "limited capacity settles at actual downstream control volume");
        check(close(cut, deposition.solidBalance().finalSedimentCubicMetres()
                + deposition.solidBalance().exportedCubicMetres() + deposition.solidBalance().mobileStorageCubicMetres()), "all generated stock resides or exports");
        check(close(deposition.node("b").sedimentBulkThicknessMetres() * 100 * .6,
                deposition.node("b").sedimentSolidCubicMetres()), "deposit bulk honours destination porosity");
        var export = evolve(channel(2, 100, 1000, 1000), streamPlan(5, 1));
        complete(export); balance(export);
        check(export.solidBalance().exportedCubicMetres() > 0, "supported capacity exports actual detached solid");
        check(export.transfers().stream().anyMatch(t -> t.kind() == TransferKind.BOUNDARY_EXPORT && t.toId().equals("outlet")), "canonical port retained in export transfers");
    }

    private static void finiteExplicitInventories() {
        var base = channel(0, 0, 100, 100);
        var p = base.ports().get(0);
        var source = new BoundaryPort(p.id(), p.canonicalContractId(), p.supportEvidence(), p.inside(), p.outside(),
                p.mode(), p.externalSurfaceYMetres(), 1, true, true, 75, 20, 100);
        var supplied = new Mesh(base.context(), base.nodes(), base.edges(), base.boundaryNodeIds(), List.of(source),
                base.disjointAreaEvidence(), true, base.completeBoundaryEvidence());
        var result = evolve(supplied, new Plan(List.of(new Epoch("first", 2, 1, Set.of(Process.STREAM_EROSION)),
                new Epoch("second", 8, 1, Set.of(Process.STREAM_EROSION))), limits(100000, 1000)));
        complete(result); balance(result);
        check(close(result.solidBalance().suppliedSourceCubicMetres(), 75), "finite boundary inventory drawn only once across epochs");
        check(result.solidBalance().remainingSourceCubicMetres() == 0, "source inventory reaches zero without reset");
        check(close(result.solidBalance().exportedCubicMetres(), 75), "prescribed water and real inventory permit funded export");
        check(result.solidBalance().detachedBedrockCubicMetres() == 0, "external supply is not mislabeled as cut");
        check(close(result.waterBalance().boundaryInflowCubicMetres(), 10 * SECONDS_PER_YEAR), "seconds and years consistently convert boundary water");
        check(result.history().size() == 2 && result.history().get(1).before().equals(result.history().get(0).after()), "next epoch begins from actual previous physical state");
    }

    private static void waterClosureAndNoInventedDrain() {
        var base = channel(1, 0, 0, 0);
        var outlet = base.ports().get(0);
        var closedPort = BoundaryPort.noFlux("outlet", "ports", outlet.inside(), outlet.outside());
        var closed = new Mesh(base.context(), base.nodes(), base.edges(), base.boundaryNodeIds(), List.of(closedPort), "areas", true, "all exterior no-flux");
        var result = evolve(closed, streamPlan(3, 1));
        complete(result); balance(result);
        check(result.waterBalance().outletExportCubicMetres() == 0, "no-flux exterior cannot acquire an invented drain");
        check(close(result.waterBalance().rainfallCubicMetres(), 1200), "rain is credited only supplied disjoint physical area");
        check(close(result.waterBalance().retainedRunoffCubicMetres(), 1200), "closed sink retains every runoff volume explicitly");
        var mixed = new ArrayList<Node>();
        for (Node n : base.nodes()) mixed.add(new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), n.bedrockYMetres(),
                n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), .25, n.parameters()));
        var partial = evolve(new Mesh(base.context(), mixed, base.edges(), base.boundaryNodeIds(), base.ports(), "areas", true, "closed"), streamPlan(3, 1));
        complete(partial); balance(partial);
        check(close(partial.waterBalance().nonRunoffCubicMetres(), 900), "uncredited infiltration/evaporation fraction remains explicit");
        check(close(partial.waterBalance().outletExportCubicMetres(), 300), "outlet receives only runoff, not all rainfall");
    }

    private static void contemporaryReroutingAndHistory() {
        var nodes = List.of(node("a", 0, 0, 100, 0, 0, 1, 0, 500, 100),
                node("b", 10, 0, 60, 0, .4, 0, 0, 0, 0),
                node("c", 0, 10, 65, 0, .4, 0, 0, 0, 100),
                node("d", 10, 10, 0, 0, .3, 0, 0, 0, 100));
        var edges = List.of(edge("ab", nodes.get(0), nodes.get(1)), edge("ac", nodes.get(0), nodes.get(2)),
                edge("bd", nodes.get(1), nodes.get(3)), edge("cd", nodes.get(2), nodes.get(3)));
        var mesh = mesh(nodes, edges, List.of(outlet(nodes.get(3), 100)), Set.of("d"));
        var result = evolve(mesh, streamPlan(30, 1)); complete(result); balance(result);
        var ab = result.transfers().stream().filter(t -> t.kind() == TransferKind.STREAM_TRANSPORT && t.fromId().equals("a") && t.toId().equals("b")).toList();
        var ac = result.transfers().stream().filter(t -> t.kind() == TransferKind.STREAM_TRANSPORT && t.fromId().equals("a") && t.toId().equals("c")).toList();
        check(!ab.isEmpty() && !ac.isEmpty(), "growing funded deposit changes contemporary downstream route");
        check(ab.get(0).step() < ac.get(0).step(), "route change follows actual deposition rather than fixed template");
        check(result.history().get(0).acceptedSteps() == result.acceptedSteps(), "epoch records actual accepted work, not a history label");
    }

    private static void canonicalSupportAndIdentity() {
        var base = channel(1, 100, 10, 0); var port = base.ports().get(0);
        var reverse = new BoundaryPort(port.id(), port.canonicalContractId(), port.supportEvidence(), port.outside(), port.inside(),
                BoundaryMode.SUPPORTED, base.nodes().get(3).surfaceYMetres(), 0, false, false, 0, 0, 0);
        requireSharedPortIdentity(port, reverse); check(true, "canonical shared port reversed endpoint identity accepts");
        var wrong = new BoundaryPort("foreign-outlet", reverse.canonicalContractId(), reverse.supportEvidence(), reverse.inside(), reverse.outside(),
                reverse.mode(), reverse.externalSurfaceYMetres(), 0, false, false, 0, 0, 0);
        rejects(() -> requireSharedPortIdentity(port, wrong), "different canonical ID cannot masquerade as same seam");
        var wrongEndpoint = new BoundaryPort(port.id(), "ports", "supported", new Endpoint("d", 30, 1), port.outside(),
                BoundaryMode.SUPPORTED, -10, 0, true, false, 0, 0, 0);
        rejects(() -> new Mesh(base.context(), base.nodes(), base.edges(), base.boundaryNodeIds(), List.of(wrongEndpoint), "areas", true, "closed"), "physical boundary endpoints validated");
        var wrongContract = new BoundaryPort(port.id(), "foreign-ports", "supported", port.inside(), port.outside(),
                BoundaryMode.SUPPORTED, -10, 0, true, false, 0, 0, 0);
        rejects(() -> new Mesh(base.context(), base.nodes(), base.edges(), base.boundaryNodeIds(), List.of(wrongContract), "areas", true, "closed"), "boundary support binds exact context");
        var duplicateFace = new BoundaryPort("alias", "ports", "supported", port.inside(), port.outside(), BoundaryMode.SUPPORTED, -10, 0, true, false, 0, 0, 0);
        rejects(() -> new Mesh(base.context(), base.nodes(), base.edges(), base.boundaryNodeIds(), List.of(port, duplicateFace), "areas", true, "closed"), "alias cannot duplicate exterior flow credit");
        var unknown = new BoundaryPort(port.id(), "ports", "", port.inside(), port.outside(), BoundaryMode.UNKNOWN, 0, 0, false, false, 0, 0, 0);
        var unresolved = evolve(new Mesh(base.context(), base.nodes(), base.edges(), base.boundaryNodeIds(), List.of(unknown), "areas", true, "closed"), streamPlan(1, 1));
        check(unresolved.status() == Status.UNKNOWN && unresolved.unknownReason() == UnknownReason.EXTERIOR_SUPPORT_UNKNOWN, "unknown canonical support stays explicitly UNKNOWN");
        var missing = evolve(new Mesh(base.context(), base.nodes(), base.edges(), Set.of("a", "d"), base.ports(), "areas", true, "claimed closed"), streamPlan(1, 1));
        check(missing.status() == Status.UNKNOWN && missing.workConsumed() == 0, "missing boundary condition does not invent closure");
    }

    private static void unknownAndBoundedAtomicTrials() {
        var input = channel(1, 100, 10, 0); String original = input.fingerprint();
        var unclosed = new Mesh(input.context(), input.nodes(), input.edges(), input.boundaryNodeIds(), input.ports(), "areas", false, "");
        var unknown = evolve(unclosed, streamPlan(10, 1));
        check(unknown.status() == Status.UNKNOWN && unknown.nodes().equals(unknown.initialNodes()), "unclosed support fails before physical execution");
        var tiny = evolve(input, new Plan(List.of(new Epoch("rain", 10, 1, Set.of(Process.STREAM_EROSION))), limits(1, 1000)));
        check(tiny.status() == Status.UNKNOWN && tiny.unknownReason() == UnknownReason.WORK_EXHAUSTED, "work exhaustion is unknown, not infeasible");
        check(tiny.workConsumed() == 1 && tiny.nodes().equals(tiny.initialNodes()), "exhausted trial is discarded with exact consumed work");
        check(input.fingerprint().equals(original), "immutable supplied mesh is never mutated by failures");
        var steps = evolve(input, new Plan(List.of(new Epoch("rain", 10, 1, Set.of(Process.STREAM_EROSION))), limits(100000, 1)));
        check(steps.status() == Status.UNKNOWN && steps.acceptedSteps() == 1, "step budget preserves bounded executed prefix");
        check(steps.history().size() == 1 && !steps.history().get(0).complete(), "partial physical history remains explicit"); balance(steps);
        var repeated = evolve(input, new Plan(List.of(new Epoch("rain", 10, 1, Set.of(Process.STREAM_EROSION))), limits(1, 1000)));
        check(tiny.fingerprint().equals(repeated.fingerprint()), "budget result is deterministic independent of timing or cache eviction");
        var tinyTime = new Limits(100, 100, 1000, 100000, 1, .99, .2, 1e-10);
        var unresolved = evolve(diffusion(100000), new Plan(List.of(new Epoch("soil", 1, 1, Set.of(Process.HILLSLOPE_DIFFUSION))), tinyTime));
        check(unresolved.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED && unresolved.nodes().equals(unresolved.initialNodes()), "unresolved CFL cannot silently skip or reset physical history");
    }

    private static void orderAndContextIsolation() {
        var input = channel(1, 100, 10, 0); var nodes = new ArrayList<>(input.nodes()); var edges = new ArrayList<>(input.edges());
        var ports = new ArrayList<>(input.ports()); Collections.reverse(nodes); Collections.reverse(edges); Collections.reverse(ports);
        var reordered = new Mesh(input.context(), nodes, edges, input.boundaryNodeIds(), ports, "areas", true, "closed");
        var a = evolve(input, streamPlan(5, 1)); var b = evolve(reordered, streamPlan(5, 1));
        check(a.fingerprint().equals(b.fingerprint()) && a.transfers().equals(b.transfers()), "input list order does not alter physical history or work");
        var foreign = new Context("other-parent", "host", "history", "ports", TallWorldSpec.scientificBareRock());
        rejects(() -> a.requireContext(foreign), "result cannot cross parent context");
        var foreignHost = new Context("parent", "changed-host", "history", "ports", TallWorldSpec.scientificBareRock());
        rejects(() -> a.requireContext(foreignHost), "result cannot cross host identity");
        var foreignStage = new Context("parent", "host", "other-stage", "ports", TallWorldSpec.scientificBareRock());
        rejects(() -> a.requireContext(foreignStage), "result cannot cross history stage");
        var other = evolve(new Mesh(foreign, input.nodes(), input.edges(), input.boundaryNodeIds(), input.ports(), "areas", true, "closed"), streamPlan(5, 1));
        check(!a.fingerprint().equals(other.fingerprint()), "content-equal different contexts retain separate identities without global cache");
        rejects(() -> a.nodes().add(a.node("a")), "result node list is immutable");
        rejects(() -> a.history().get(0).before().clear(), "actual history snapshot is immutable");
        check(input.nodes().get(0).bedrockYMetres() == 100, "successful evolution also preserves immutable host");
    }

    private static void unsupportedProcessesAndEnvelope() {
        rejects(() -> new Epoch("ice", 1, 1, Set.of(Process.GLACIER)), "unsupported glacier has no false completion");
        rejects(() -> new Epoch("relict", 1, 1, Set.of(Process.RELICT, Process.STREAM_EROSION)), "unsupported relict cannot acquire stream evidence");
        var input = channel(0, 0, 0, 0); var port = input.ports().get(0);
        var source = new BoundaryPort("outlet", "ports", "supported", port.inside(), port.outside(), BoundaryMode.SUPPORTED,
                -10, 0, false, false, 1e7, 1e7, 0);
        var overfilled = evolve(new Mesh(input.context(), input.nodes(), input.edges(), input.boundaryNodeIds(), List.of(source), "areas", true, "closed"), streamPlan(1, 1));
        check(overfilled.status() == Status.UNKNOWN && overfilled.unknownReason() == UnknownReason.ENVELOPE_EXCEEDED, "over-envelope settlement fails rather than clips geometry");
        check(overfilled.nodes().equals(overfilled.initialNodes()), "failed over-envelope trial neither spends inventory nor mutates geometry");
        var disconnected = List.of(input.edges().get(0));
        rejects(() -> new Mesh(input.context(), input.nodes(), disconnected, input.boundaryNodeIds(), input.ports(), "areas", true, "closed"), "mesh connectivity is validated");
        var falseDistance = List.of(new Edge("ab", "a", "b", 1, 10), input.edges().get(1), input.edges().get(2));
        rejects(() -> new Mesh(input.context(), input.nodes(), falseDistance, input.boundaryNodeIds(), input.ports(), "areas", true, "closed"), "mesh spacing must retain actual physical length");
    }

    private static Mesh channel(double rain, double erodibility, double upstreamCapacity, double downstreamCapacity) {
        var nodes = List.of(node("a", 0, 0, 100, 0, 0, rain, 0, erodibility, upstreamCapacity),
                node("b", 10, 0, 60, 0, .4, rain, 0, 0, downstreamCapacity),
                node("c", 20, 0, 30, 0, .2, rain, 0, 0, downstreamCapacity),
                node("d", 30, 0, 0, 0, .3, rain, 0, 0, downstreamCapacity));
        return mesh(nodes, List.of(edge("ab", nodes.get(0), nodes.get(1)), edge("bc", nodes.get(1), nodes.get(2)),
                edge("cd", nodes.get(2), nodes.get(3))), List.of(outlet(nodes.get(3), downstreamCapacity)), Set.of("d"));
    }
    private static Mesh diffusion(double d) {
        var nodes = List.of(node("a", 0, 0, 0, 20, .25, 0, d, 0, 0), node("b", 10, 0, 0, 0, .5, 0, d, 0, 0));
        return mesh(nodes, List.of(edge("ab", nodes.get(0), nodes.get(1))),
                List.of(BoundaryPort.noFlux("left", "ports", nodes.get(0).endpoint(), new Endpoint("external-left", -10, 0)),
                        BoundaryPort.noFlux("right", "ports", nodes.get(1).endpoint(), new Endpoint("external-right", 20, 0))), Set.of("a", "b"));
    }
    private static Mesh mesh(List<Node> nodes, List<Edge> edges, List<BoundaryPort> ports, Set<String> boundary) {
        return new Mesh(new Context("parent", "host", "history", "ports", TallWorldSpec.scientificBareRock()),
                nodes, edges, boundary, ports, "areas", true, "closed");
    }
    private static Node node(String id, double x, double z, double rock, double sediment, double porosity,
                             double rain, double diffusion, double erodibility, double capacity) {
        return new Node(id, x, z, 100, rock, sediment, porosity, rain, 1, new Parameters(diffusion, erodibility, capacity, 0));
    }
    private static Edge edge(String id, Node a, Node b) {
        return new Edge(id, a.id(), b.id(), Math.hypot(a.xMetres() - b.xMetres(), a.zMetres() - b.zMetres()), 10);
    }
    private static BoundaryPort outlet(Node node, double capacity) {
        return new BoundaryPort("outlet", "ports", "supported", node.endpoint(),
                new Endpoint("external-outlet", node.xMetres() + 10, node.zMetres()), BoundaryMode.SUPPORTED,
                -10, 0, true, true, 0, 0, capacity);
    }
    private static Plan streamPlan(double years, double rainMultiplier) {
        return new Plan(List.of(new Epoch("rain", years, rainMultiplier, Set.of(Process.STREAM_EROSION))), limits(1000000, 10000));
    }
    private static Plan diffusionPlan(double years) {
        return new Plan(List.of(new Epoch("soil", years, 1, Set.of(Process.HILLSLOPE_DIFFUSION))), limits(1000000, 10000));
    }
    private static Limits limits(long work, int steps) { return new Limits(100, 100, steps, work, 1, 1e-8, .2, 1e-10); }
    private static void complete(Result result) { check(result.status() == Status.COMPLETE, "completed physical solver: " + result.unknownReason() + ": " + result.detail()); }
    private static void balance(Result result) {
        var s = result.solidBalance(); var w = result.waterBalance();
        check(Math.abs(s.residualCubicMetres()) < 1e-6, "solid inventory closes");
        check(Math.abs(w.residualCubicMetres()) < Math.max(1e-6, (w.rainfallCubicMetres() + w.boundaryInflowCubicMetres()) * 1e-10), "water inventory closes");
        for (NodeState n : result.nodes()) check(Double.isFinite(n.surfaceYMetres()) && Double.isFinite(n.sedimentSolidCubicMetres())
                && n.sedimentBulkThicknessMetres() >= 0 && n.retainedRunoffCubicMetres() >= 0, "finite nonnegative final inventories");
    }
    private static boolean close(double a, double b) { return Math.abs(a - b) <= 1e-8 * Math.max(1, Math.max(Math.abs(a), Math.abs(b))); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException expected) { return; }
        throw new AssertionError(message);
    }
}
