package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.math.BigDecimal;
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
        continuationDiffusionFundedMultiEdge();
        continuationDiffusionScaleUnderflow();
        continuationExactDiagnosticCounters();
        regolithProductionAndAtomicCoupling();
        talusConservationAndAtomicFailure();
        dryBedrockSlopeFailure();
        dryFailureReceiverRounding();
        dryFailureCoveredSource();
        dryFailureUnresolvedCoverRetention();
        dryFailureReceiverStorageCapacity();
        dryFailureRejectedTrialRollback();
        dryFailureNodewiseStrengths();
        dryFailureContemporarySourceSweep();
        dryFailureFiniteLayerInventory();
        dryFailureFiniteLayerIdentity();
        dryFailureFiniteLayerRollback();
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

    private static void continuationDiffusionFundedMultiEdge() {
        double scale = 1.0 / (3 + 7);
        BigDecimal roundedAllocation = new BigDecimal(3 * scale).add(new BigDecimal(7 * scale));
        check(roundedAllocation.compareTo(BigDecimal.ONE) > 0,
                "raw 3/7 proportional allocation has a genuine exact represented-volume overdraw");
        for (boolean incoming : List.of(false, true)) {
            var forward = fundedDiffusionContinuation(incoming, false);
            var reversed = fundedDiffusionContinuation(incoming, true);
            double tolerance = 4 * Math.ulp(incoming ? 3.0 : 1.0);
            for (var n : forward.nodes())
                check(Math.abs(n.sedimentSolidCubicMetres() - reversed.node(n.id()).sedimentSolidCubicMetres()) <= tolerance,
                        "changing physical face order preserves funded diffusion inventories within roundoff");
        }
    }

    private static Result fundedDiffusionContinuation(boolean incoming, boolean reverseFaceOrder) {
        var nodes = new ArrayList<Node>(List.of(
                node("a", 0, 0, 9.99, .01, 0, 0, 1, 0, 0),
                node("b", 10, 0, 7, 0, 0, 0, 1, 0, 0),
                node("c", 0, 10, 3, 0, 0, 0, 1, 0, 0)));
        var edges = new ArrayList<Edge>(List.of(
                edge(reverseFaceOrder ? "face/2" : "face/1", nodes.get(0), nodes.get(1)),
                edge(reverseFaceOrder ? "face/1" : "face/2", nodes.get(0), nodes.get(2))));
        if (incoming) {
            nodes.add(node("d", 0, -10, 11.98, .02, 0, 0, 1, 0, 0));
            edges.add(edge(reverseFaceOrder ? "face/9" : "face/0", nodes.get(0), nodes.get(3)));
        }
        var ports = new ArrayList<BoundaryPort>(); var boundary = new java.util.TreeSet<String>();
        for (var n : nodes) {
            boundary.add(n.id());
            ports.add(BoundaryPort.noFlux("wall/" + n.id(), "ports", n.endpoint(),
                    new Endpoint("outside/" + n.id(), n.xMetres() + 20, n.zMetres() + 20)));
        }
        var input = mesh(nodes, edges, ports, boundary);
        var outgoingFaces = input.edges().stream().filter(e -> !e.b().equals("d")).toList();
        check(outgoingFaces.get(0).b().equals(reverseFaceOrder ? "c" : "b"),
                "fixture actually reverses the canonical physical order of the unequal outgoing faces");
        if (incoming)
            check(input.edges().get(reverseFaceOrder ? input.edges().size() - 1 : 0).b().equals("d"),
                    "mixed fixture places incoming transfer before or after both outgoing faces");

        var bootstrap = evolve(input, new Plan(List.of(new Epoch("funded-dry-checkpoint", .25, 0,
                Set.of(Process.STREAM_EROSION))), limits(1000000, 10000)));
        complete(bootstrap);
        var checkpoint = bootstrap.checkpoint(); String fingerprint = checkpoint.fingerprint();
        var before = List.copyOf(checkpoint.nodes());
        check(checkpoint.node("a").sedimentSolidCubicMetres() == 1 && bootstrap.node("a").surfaceYMetres() == 10,
                "actual public checkpoint contains exactly one cubic metre at the three/seven-gradient donor");
        if (incoming)
            check(checkpoint.node("d").sedimentSolidCubicMetres() == 2 && bootstrap.node("d").surfaceYMetres() == 12,
                    "mixed fixture has a separately funded two-cubic-metre upstream donor");
        var plan = new Plan(List.of(new Epoch("finite-two-face-diffusion", 1, 0,
                Set.of(Process.HILLSLOPE_DIFFUSION))), limits(1000000, 10000));
        var result = evolve(input, checkpoint, fingerprint, plan);
        check(checkpoint.fingerprint().equals(fingerprint) && checkpoint.nodes().equals(before),
                "successful or refused diffusion never mutates the public input checkpoint");
        complete(result);
        check(result.acceptedSteps() == 1, "CFL permits the bounded whole-year multi-edge diffusion step");
        var donorMoves = result.transfers().stream().filter(t -> t.kind() == TransferKind.HILLSLOPE && t.fromId().equals("a")).toList();
        check(donorMoves.size() == 2 && donorMoves.stream().allMatch(t -> t.solidCubicMetres() > 0)
                && donorMoves.stream().map(Transfer::toId).collect(java.util.stream.Collectors.toSet()).equals(Set.of("b", "c")),
                "both unequal physical faces carry positive funded donor sediment");
        // Exact decimal sums of the represented doubles expose overdraw that a rounded double sum can conceal.
        for (var n : checkpoint.nodes()) {
            BigDecimal debits = result.transfers().stream().filter(t -> t.kind() == TransferKind.HILLSLOPE && t.fromId().equals(n.id()))
                    .map(t -> new BigDecimal(t.solidCubicMetres())).reduce(BigDecimal.ZERO, BigDecimal::add);
            check(debits.compareTo(new BigDecimal(n.sedimentSolidCubicMetres())) <= 0,
                    "exact gross represented face allocations cannot spend incoming sediment or exceed snapshot donor stock");
        }
        if (incoming)
            check(result.transfers().stream().anyMatch(t -> t.kind() == TransferKind.HILLSLOPE
                    && t.fromId().equals("d") && t.toId().equals("a") && t.solidCubicMetres() > 0),
                    "mixed path executes real incoming stock without increasing a's same-step spending budget");
        check(result.nodes().stream().allMatch(n -> n.sedimentSolidCubicMetres() >= 0),
                "strict checkpoint diffusion leaves every actual solid inventory nonnegative");
        double total = incoming ? 3 : 1;
        BigDecimal finalStock = result.nodes().stream().map(n -> new BigDecimal(n.sedimentSolidCubicMetres()))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        check(finalStock.subtract(new BigDecimal(total)).abs().compareTo(new BigDecimal(4 * Math.ulp(total))) <= 0,
                "exact represented final inventories conserve finite sediment within a bounded rounding allowance");
        check(result.solidBalance().detachedBedrockCubicMetres() == 0 && result.solidBalance().exportedCubicMetres() == 0,
                "dry finite diffusion cannot manufacture bedrock stock or export through closed walls");
        check(Math.abs(result.solidBalance().residualCubicMetres()) <= 4 * Math.ulp(total),
                "multi-edge continuation solid balance closes at floating-point resolution");
        check(result.solidBalance().hillslopeTransferredCubicMetres() == exactDiagnosticSum(result, TransferKind.HILLSLOPE),
                "strict hillslope diagnostic equals the rounded exact represented transfer ledger");
        balance(result);
        return result;
    }

    private static void continuationDiffusionScaleUnderflow() {
        var parameters = new Parameters(1, 0, 0, 0);
        var nodes = List.of(
                new Node("a", 0, 0, 1, 20, Double.MIN_VALUE, 0, 0, 1, parameters),
                new Node("b", 1, 0, 1, 0, 0, 0, 0, 1, parameters));
        var input = mesh(nodes, List.of(new Edge("ab", "a", "b", 1, 1)),
                List.of(BoundaryPort.noFlux("left", "ports", nodes.get(0).endpoint(), new Endpoint("outside-left", -1, 0)),
                        BoundaryPort.noFlux("right", "ports", nodes.get(1).endpoint(), new Endpoint("outside-right", 2, 0))),
                Set.of("a", "b"));
        var bootstrap = evolve(input, new Plan(List.of(new Epoch("scale-dry-checkpoint", .25, 0,
                Set.of(Process.STREAM_EROSION))), limits(1000000, 10000)));
        complete(bootstrap);
        var checkpoint = bootstrap.checkpoint(); String fingerprint = checkpoint.fingerprint();
        var before = List.copyOf(checkpoint.nodes());
        check(checkpoint.node("a").sedimentSolidCubicMetres() == Double.MIN_VALUE
                        && Double.MIN_VALUE / 4.0 == 0,
                "positive finite donor stock divided by the four-cubic-metre raw outflow underflows the scale");
        var plan = new Plan(List.of(new Epoch("unrepresentable-diffusion-scale", .2, 0,
                Set.of(Process.HILLSLOPE_DIFFUSION))), limits(1000000, 10000));
        var legacy = evolve(input, plan);
        complete(legacy);
        check(legacy.transfers().isEmpty() && legacy.node("a").sedimentSolidCubicMetres() == Double.MIN_VALUE,
                "legacy diffusion retains its established scale-underflow behavior");
        var result = evolve(input, checkpoint, fingerprint, plan);
        check(result.status() == Status.UNKNOWN && result.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED,
                "strict diffusion refuses positive donor funding whose proportional scale underflows");
        check(result.acceptedSteps() == 0 && result.transfers().isEmpty() && result.nodes().equals(result.initialNodes()),
                "scale-underflow refusal atomically preserves the entire physical trial");
        check(checkpoint.fingerprint().equals(fingerprint) && checkpoint.nodes().equals(before),
                "scale-underflow refusal leaves the public checkpoint unchanged");
    }

    private static void continuationExactDiagnosticCounters() {
        var parameters = new Parameters(0, 1, 0, 0);
        var nodes = new ArrayList<Node>(); var edges = new ArrayList<Edge>();
        var ports = new ArrayList<BoundaryPort>(); var boundary = new java.util.TreeSet<String>();
        for (int i = 0; i < 5; i++) {
            String id = i == 0 ? "a-large" : "tiny/" + i;
            var n = new Node(id, i * 10, 0, i == 0 ? 1 : 0x1.0p-54, 0, 1, 0, 0, 1, parameters);
            nodes.add(n); boundary.add(id);
            if (i > 0) edges.add(new Edge("face/" + i, nodes.get(i - 1).id(), id, 10, 1));
            ports.add(new BoundaryPort("outlet/" + i, "ports", "independently prescribed test inflow", n.endpoint(),
                    new Endpoint("outside/" + i, n.xMetres(), 1), BoundaryMode.SUPPORTED,
                    0, 1, true, false, 0, 0, 0));
        }
        var input = mesh(nodes, edges, ports, boundary);
        var bootstrap = evolve(input, new Plan(List.of(new Epoch("diagnostic-checkpoint", .25, 0,
                Set.of(Process.HILLSLOPE_DIFFUSION))), limits(1000000, 10000)));
        complete(bootstrap);
        var checkpoint = bootstrap.checkpoint(); String fingerprint = checkpoint.fingerprint();
        var before = List.copyOf(checkpoint.nodes());
        var first = new Epoch("diagnostic-first", .2, 0, Set.of(Process.STREAM_EROSION));
        var second = new Epoch("diagnostic-second", .2, 0, Set.of(Process.STREAM_EROSION));
        var one = evolve(input, checkpoint, fingerprint, new Plan(List.of(first), limits(1000000, 10000)));
        complete(one);
        check(one.transfers().stream().filter(t -> t.kind() == TransferKind.SEDIMENT_ENTRAINMENT).count() == 5,
                "every independently funded local donor executes positive entrainment");
        double sequential = 0;
        for (var t : one.transfers()) if (t.kind() == TransferKind.SEDIMENT_ENTRAINMENT) sequential += t.solidCubicMetres();
        check(sequential != exactDiagnosticSum(one, TransferKind.SEDIMENT_ENTRAINMENT),
                "fixture loses individually sub-ULP diagnostic increments whose exact sum changes rounded reporting");
        var full = evolve(input, checkpoint, fingerprint, new Plan(List.of(first, second), limits(1000000, 10000)));
        complete(full);
        check(full.acceptedSteps() == 2 && full.transfers().stream().allMatch(t -> t.step() < 2),
                "exact diagnostic state survives accepted trial copies across physical steps");
        for (var result : List.of(one, full)) {
            check(result.solidBalance().entrainedSedimentCubicMetres() == exactDiagnosticSum(result, TransferKind.SEDIMENT_ENTRAINMENT)
                            && result.solidBalance().depositedCubicMetres() == exactDiagnosticSum(result, TransferKind.DEPOSITION),
                    "strict entrainment and deposition diagnostics equal rounded exact represented source ledgers");
            check(result.nodes().equals(result.initialNodes()) && result.solidBalance().detachedBedrockCubicMetres() == 0,
                    "each positive tiny local withdrawal and redeposit is representable without bedrock detachment");
            balance(result);
        }
        var partial = evolve(input, checkpoint, fingerprint,
                new Plan(List.of(first, second), limits(full.workConsumed() - 1, 10000)));
        check(partial.status() == Status.UNKNOWN && partial.unknownReason() == UnknownReason.WORK_EXHAUSTED
                        && partial.acceptedSteps() == 1 && partial.transfers().equals(one.transfers()) && partial.nodes().equals(one.nodes()),
                "late rejected trial rolls back all local changes and transfer records after one accepted step");
        check(partial.solidBalance().entrainedSedimentCubicMetres() == one.solidBalance().entrainedSedimentCubicMetres()
                        && partial.solidBalance().depositedCubicMetres() == one.solidBalance().depositedCubicMetres(),
                "late rejection cannot mutate the accepted state's immutable exact diagnostic totals");
        check(checkpoint.fingerprint().equals(fingerprint) && checkpoint.nodes().equals(before),
                "diagnostic accumulation never mutates the public input checkpoint");
    }

    private static double exactDiagnosticSum(Result result, TransferKind kind) {
        return result.transfers().stream().filter(t -> t.kind() == kind)
                .map(t -> new BigDecimal(t.solidCubicMetres())).reduce(BigDecimal.ZERO, BigDecimal::add).doubleValue();
    }

    private static void regolithProductionAndAtomicCoupling() {
        var nodes = List.of(node("a", 0, 0, 100, 0, 0, 0, 0, 0, 0),
                node("b", 10, 0, 100, 0, .5, 0, 0, 0, 0),
                node("c", 20, 0, 100, 1, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("ab", nodes.get(0), nodes.get(1)),
                edge("bc", nodes.get(1), nodes.get(2))), List.of(), Set.of());
        var p = new SparseRegolithProduction.Parameters(.01, .5);
        var parameters = new java.util.TreeMap<String, SparseRegolithProduction.Parameters>();
        nodes.forEach(n -> parameters.put(n.id(), p));
        var model = new SparseRegolithProduction(input, parameters, "analytic test assumptions");
        var epoch = new Epoch("production", 10, 0, Set.of(Process.REGOLITH_PRODUCTION));
        var coarsePlan = new Plan(List.of(epoch), new Limits(100, 100, 10000, 1000000, 10, 1e-8, .2, 1e-10));
        var finePlan = new Plan(List.of(epoch), limits(1000000, 10000));
        var coarse = evolveWithRegolith(input, coarsePlan, model);
        var fine = evolveWithRegolith(input, finePlan, model);
        complete(coarse); complete(fine); balance(coarse); balance(fine);
        for (Node n : input.nodes()) {
            double bulkDelta = .5 * Math.log1p(.01 * 10 / ((1 - n.porosity()) * .5)
                    * Math.exp(-n.sedimentBulkThicknessMetres() / .5));
            double rockLoss = (1 - n.porosity()) * bulkDelta;
            check(close(coarse.node(n.id()).bedrockYMetres(), 100 - rockLoss), "analytic integrated bedrock loss");
            check(close(coarse.node(n.id()).sedimentBulkThicknessMetres(), n.sedimentBulkThicknessMetres() + bulkDelta),
                    "porous bulk growth follows solid-conserving expansion");
            check(close(coarse.node(n.id()).bedrockYMetres(), fine.node(n.id()).bedrockYMetres())
                            && close(coarse.node(n.id()).sedimentBulkThicknessMetres(), fine.node(n.id()).sedimentBulkThicknessMetres()),
                    "isolated production integrates independently of timestep");
        }
        check(100 - coarse.node("c").bedrockYMetres() < 100 - coarse.node("b").bedrockYMetres(),
                "thicker cover suppresses otherwise identical production");
        double produced = coarse.transfers().stream().filter(t -> t.kind() == TransferKind.REGOLITH_PRODUCTION)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        check(close(produced, coarse.solidBalance().detachedBedrockCubicMetres())
                        && close(produced + coarse.solidBalance().initialSedimentCubicMetres(),
                                coarse.solidBalance().finalSedimentCubicMetres()),
                "production ledger debits measured rock and credits equal solid sediment");
        check(coarse.transfers().stream().noneMatch(t -> t.kind() == TransferKind.BEDROCK_DETACHMENT)
                        && coarse.solidBalance().depositedCubicMetres() == 0,
                "regolith production is distinct from stream incision and mobile deposition");
        rejects(() -> evolve(input, coarsePlan), "production cannot silently run without a constitutive model");
        rejects(coarse::checkpoint, "legacy continuation cannot discard production model identity");
        var disabledPlan = new Plan(List.of(new Epoch("disabled", 10, 0, Set.of(Process.STREAM_EROSION))), coarsePlan.limits());
        var disabled = evolveWithRegolith(input, disabledPlan, model);
        var legacy = evolve(input, disabledPlan);
        complete(disabled); complete(legacy);
        check(disabled.nodes().equals(disabled.initialNodes()) && disabled.transfers().isEmpty(),
                "disabled operator has no material effect even with supplied model");
        check(!disabled.fingerprint().equals(legacy.fingerprint()), "constitutive identity is bound even for no-op model");
        parameters.replaceAll((id, value) -> new SparseRegolithProduction.Parameters(0, .5));
        var zero = evolveWithRegolith(input, coarsePlan, new SparseRegolithProduction(input, parameters, "zero rate"));
        complete(zero);
        check(zero.nodes().equals(zero.initialNodes()) && zero.transfers().isEmpty(), "zero production leaves all stock unchanged");
        check(model.parameters("a").bareRockRateMetresPerYear() == .01, "model freezes caller parameter map");
        var budgetPlan = new Plan(List.of(epoch), new Limits(100, 100, 10000, 2, 10, 1e-8, .2, 1e-10));
        var exhausted = evolveWithRegolith(input, budgetPlan, model);
        check(exhausted.unknownReason() == UnknownReason.WORK_EXHAUSTED && exhausted.acceptedSteps() == 0
                        && exhausted.nodes().equals(exhausted.initialNodes()) && exhausted.transfers().isEmpty()
                        && exhausted.solidBalance().detachedBedrockCubicMetres() == 0 && exhausted.workConsumed() == 2,
                "partially weathered trial rolls back all geometry, stock and transfers on budget exhaustion");
        parameters.replaceAll((id, value) -> new SparseRegolithProduction.Parameters(1e-300, .5));
        var unresolved = evolveWithRegolith(input, coarsePlan, new SparseRegolithProduction(input, parameters, "subresolution"));
        check(unresolved.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED
                        && unresolved.nodes().equals(unresolved.initialNodes()), "unrepresentable production cannot create unbacked sediment");
        rejects(() -> new SparseRegolithProduction.Parameters(-1, .5), "negative production rate rejected");
        rejects(() -> new SparseRegolithProduction.Parameters(.01, 0), "zero decay length rejected");
        rejects(() -> new SparseRegolithProduction(input, java.util.Map.of("a", p), "incomplete"), "missing node parameters rejected");
        rejects(() -> model.requireMesh(channel(0, 0, 0, 0)), "foreign initial mesh rejected");

        var dry = channel(0, 0, 0, 0);
        var dryNodes = dry.nodes().stream().map(n -> new Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(),
                n.bedrockYMetres(), 0, n.porosity(), 0, 1, new Parameters(.1, 0, 0, 0))).toList();
        var slope = new Mesh(dry.context(), dryNodes, dry.edges(), dry.boundaryNodeIds(), dry.ports(), "areas", true, "closed");
        var slopeParameters = new java.util.TreeMap<String, SparseRegolithProduction.Parameters>();
        slope.nodes().forEach(n -> slopeParameters.put(n.id(), p));
        var coupled = evolveWithRegolith(slope, new Plan(List.of(new Epoch("dry-slope", 10, 0,
                Set.of(Process.REGOLITH_PRODUCTION, Process.HILLSLOPE_DIFFUSION))), limits(1000000, 10000)),
                new SparseRegolithProduction(slope, slopeParameters, "coupled dry slope"));
        complete(coupled); balance(coupled);
        check(coupled.solidBalance().hillslopeTransferredCubicMetres() > 0,
                "dry bare slopes acquire and transport regolith in the same accepted physical history");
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

    private static void talusConservationAndAtomicFailure() {
        var input = diffusion(0);
        var plan = new Plan(List.of(new Epoch("gravity", 1, 0, Set.of(Process.TALUS_RELAXATION))), limits(100000, 10));
        var model = new SparseTalusRelaxation(input, .7, 1e-9, 256, "test dry closed exterior");
        var result = evolveWithTalus(input, plan, model); complete(result); balance(result);
        double exact = (20 - .7 * 10) / (1 / 75.0 + 1 / 50.0);
        check(close(result.node("b").sedimentSolidCubicMetres(), exact), "two-cell repose solution with unequal porosity");
        check(close(result.node("a").surfaceYMetres() - result.node("b").surfaceYMetres(), 7), "stable critical edge drop");
        check(result.solidBalance().detachedBedrockCubicMetres() == 0 && result.solidBalance().exportedCubicMetres() == 0,
                "gravity neither mines rock nor exports across closed boundary");
        check(close(result.transfers().stream().filter(t -> t.kind() == TransferKind.TALUS)
                .mapToDouble(Transfer::solidCubicMetres).sum(), exact), "actual gravity transfers fund receiver");
        rejects(result::checkpoint, "legacy checkpoint cannot erase talus constitutive identity");
        rejects(() -> evolve(input, plan), "missing talus parameters rejected");
        var nodes = List.of(node("a", 0, 0, 50, .01, .25, 0, 0, 0, 0),
                node("b", 10, 0, 0, 0, .5, 0, 0, 0, 0));
        var thin = mesh(nodes, List.of(edge("ab", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var exhausted = evolveWithTalus(thin, plan, new SparseTalusRelaxation(thin, .7, 1e-9, 256, "closed"));
        complete(exhausted); balance(exhausted);
        check(exhausted.node("a").sedimentSolidCubicMetres() == 0 && exhausted.node("a").bedrockYMetres() == 50,
                "exhausted veneer leaves steep bare bedrock untouched");
        var stable = evolveWithTalus(input, plan, new SparseTalusRelaxation(input, 3, 1e-9, 256, "closed"));
        complete(stable); check(stable.transfers().isEmpty() && stable.nodes().equals(stable.initialNodes()), "subcritical no-op");
        var noWork = new Plan(plan.epochs(), limits(1, 10));
        var failed = evolveWithTalus(input, noWork, model);
        check(failed.status() == Status.UNKNOWN && failed.unknownReason() == UnknownReason.WORK_EXHAUSTED
                && failed.nodes().equals(failed.initialNodes()) && failed.transfers().isEmpty(), "failed trial spends no stock");
        var reordered = new Mesh(input.context(), input.nodes().reversed(), input.edges().reversed(),
                input.boundaryNodeIds(), input.ports().reversed(), input.disjointAreaEvidence(), true, input.completeBoundaryEvidence());
        check(evolveWithTalus(reordered, plan, model).fingerprint().equals(result.fingerprint()), "canonical gravity order");
        rejects(() -> new SparseTalusRelaxation(input, 0, 1e-9, 2, "closed"), "zero slope rejected");
        rejects(() -> new SparseTalusRelaxation(input, .7, 0, 2, "closed"), "zero tolerance rejected");
        var chainNodes = List.of(node("a", 0, 0, 0, 100, .25, 0, 0, 0, 0),
                node("b", 10, 0, 0, 0, .5, 0, 0, 0, 0),
                node("c", 20, 0, 0, 0, .2, 0, 0, 0, 0));
        var chain = mesh(chainNodes, List.of(edge("ab", chainNodes.get(0), chainNodes.get(1)),
                edge("bc", chainNodes.get(1), chainNodes.get(2))), List.of(), Set.of());
        var unresolved = evolveWithTalus(chain, plan, new SparseTalusRelaxation(chain, .7, 1e-9, 1, "closed"));
        check(unresolved.status() == Status.UNKNOWN && unresolved.unknownReason() == UnknownReason.STEP_EXHAUSTED
                && unresolved.transfers().isEmpty() && unresolved.nodes().equals(unresolved.initialNodes()),
                "insufficient sweeps roll back all moves in the trial");
        var resolved = evolveWithTalus(chain, plan, new SparseTalusRelaxation(chain, .7, 1e-9, 256, "closed"));
        complete(resolved); balance(resolved);
        check(resolved.node("c").sedimentSolidCubicMetres() > 0, "funded multi-edge path reaches a toe");
        var routingOnly = new Mesh(chain.context(), chain.nodes(), List.of(chain.edges().getFirst(),
                edge("ac", chainNodes.get(0), chainNodes.get(2))),
                chain.boundaryNodeIds(), chain.ports(), "areas", true, "closed",
                List.of(new RoutingEdge("bc", "b", "c", 10)));
        var routeResult = evolveWithTalus(routingOnly, plan, new SparseTalusRelaxation(routingOnly, .7, 1e-9, 256, "closed"));
        complete(routeResult); check(routeResult.node("c").sedimentSolidCubicMetres() > 0,
                "zero-cotangent primal edge is still a gravity path");
        var dustNodes = List.of(node("a", 0, 0, 50, 1e-12, .25, 0, 0, 0, 0),
                node("b", 10, 0, 0, 0, .5, 0, 0, 0, 0));
        var dust = mesh(dustNodes, List.of(edge("ab", dustNodes.get(0), dustNodes.get(1))), List.of(), Set.of());
        var dustResult = evolveWithTalus(dust, plan, new SparseTalusRelaxation(dust, .7, 1e-9, 256, "closed"));
        complete(dustResult); check(dustResult.nodes().equals(dustResult.initialNodes()) && dustResult.transfers().isEmpty(),
                "sub-tolerance veneer remains in inventory, never rounded out of existence");
        var production = new java.util.TreeMap<String, SparseRegolithProduction.Parameters>();
        input.nodes().forEach(n -> production.put(n.id(), new SparseRegolithProduction.Parameters(1e-300, .5)));
        var truncatedModel = new SparseRegolithProduction(input, production, "explicit test bound", 1e-12);
        var productionPlan = new Plan(List.of(new Epoch("production", 1, 0, Set.of(Process.REGOLITH_PRODUCTION))), limits(10000, 10));
        var truncated = evolveWithRegolith(input, productionPlan, truncatedModel);
        complete(truncated); check(truncated.nodes().equals(truncated.initialNodes()) && truncated.transfers().isEmpty(),
                "explicit truncation creates neither bedrock cut nor sediment credit");
        check(!truncatedModel.fingerprint().equals(new SparseRegolithProduction(input, production, "explicit test bound").fingerprint()),
                "truncation is part of constitutive identity; legacy behavior remains strict");
        rejects(() -> new SparseRegolithProduction(input, production, "bad bound", -1), "negative truncation rejected");
    }

    private static void dryBedrockSlopeFailure() {
        var nodes = List.of(node("source", 0, 0, 100, 0, .25, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var model = new SparseDryBedrockSlopeFailure(input,
                SparseDryBedrockSlopeFailure.Parameters.engineeringScenario(), "uncalibrated dry wedge test");
        var plan = new Plan(List.of(new Epoch("dry-failure", 1, 0,
                Set.of(Process.BEDROCK_SLOPE_FAILURE))), limits(10000, 10));
        var result = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(input, plan,
                new SparseRegolithProduction(input, java.util.Map.of(
                        "source", new SparseRegolithProduction.Parameters(0, .5),
                        "toe", new SparseRegolithProduction.Parameters(0, .5)), "zero rate"),
                new SparseTalusRelaxation(input, .7, 1e-7, 256, "closed exterior"), model);
        complete(result); balance(result);
        check(result.node("source").bedrockYMetres() < 100
                        && result.node("toe").sedimentSolidCubicMetres() > 0,
                "screened dry wedge changes source bedrock and funds downhill toe sediment");
        check(result.transfers().stream().anyMatch(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE
                        && t.fromId().equals("source") && t.toId().equals("toe")),
                "failure source-toe transfer has its own accountable kind");
        double loss = (100 - result.node("source").bedrockYMetres()) * nodes.getFirst().areaSquareMetres();
        check(close(loss, result.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(Transfer::solidCubicMetres).sum()),
                "bedrock loss equals independently identified failure source solid");
        rejects(result::checkpoint, "legacy continuation cannot discard dry failure model identity");
        var noFailureNodes = nodes.stream().map(n -> node(n.id(), n.xMetres(), n.zMetres(), n.bedrockYMetres(),
                0, n.porosity(), 0, 0, 0, 0)).toList();
        var noFailure = mesh(noFailureNodes, List.of(edge("source-toe", noFailureNodes.get(0), noFailureNodes.get(1))),
                List.of(), Set.of());
        var highStrength = new SparseDryBedrockSlopeFailure(noFailure,
                SparseDryBedrockSlopeFailure.Parameters.highStrengthControl(), "high-strength negative control");
        var quiet = SparseLandscapeEvolution.evolveWithRegolithTalusAndDryFailure(noFailure, plan,
                new SparseRegolithProduction(noFailure, java.util.Map.of(
                        "source", new SparseRegolithProduction.Parameters(0, .5),
                        "toe", new SparseRegolithProduction.Parameters(0, .5)), "zero rate"),
                new SparseTalusRelaxation(noFailure, .7, 1e-7, 256, "closed exterior"), highStrength);
        complete(quiet);
        check(quiet.transfers().isEmpty() && quiet.nodes().equals(quiet.initialNodes()),
                "high-strength control has no release and no geometry mutation");
        rejects(() -> evolve(input, plan), "legacy entrypoint rejects missing failure constitutive identity");
    }

    private static void dryFailureReceiverRounding() {
        var nodes = List.of(node("source", 0, 0, 100, 0, .25, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 5.1, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        double before = nodes.get(1).sedimentSolidCubicMetres();
        double depth = 100 - (100 - (100 - (80 + 5.1)) * .2);
        double requestedSolid = depth * nodes.getFirst().areaSquareMetres();
        check(before > 0 && (before + requestedSolid) - before < requestedSolid,
                "fixture exercises an ordinary receiver addition whose recovered increment rounds downward");
        // Zero cohesion isolates inventory rounding from the engineering threshold.
        var parameters = new SparseDryBedrockSlopeFailure.Parameters(0, 2700, Math.toRadians(35), 9.81, .2, 1);
        var result = evolveDryFailure(input, limits(10000, 10), parameters);
        complete(result); balance(result);
        var releases = result.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE).toList();
        check(releases.size() == 1 && releases.getFirst().fromId().equals("source")
                        && releases.getFirst().toId().equals("toe"),
                "nonzero receiver accepts exactly one funded dry release despite harmless addition rounding");
        check(close(releases.getFirst().solidCubicMetres(), requestedSolid)
                        && close(result.node("toe").sedimentSolidCubicMetres(), before + requestedSolid)
                        && result.node("source").sedimentSolidCubicMetres() == 0,
                "rounded receiver credit retains existing stock and the measured bedrock release");
    }

    private static void dryFailureCoveredSource() {
        var nodes = List.of(node("source", 0, 0, 100, 10, .25, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var result = evolveDryFailure(input, limits(10000, 10),
                SparseDryBedrockSlopeFailure.Parameters.engineeringScenario());
        complete(result); balance(result);
        double depth = 100 - result.node("source").bedrockYMetres();
        double rockSolid = depth * nodes.getFirst().areaSquareMetres();
        double strippedCover = depth * nodes.getFirst().areaSquareMetres() * (1 - nodes.getFirst().porosity());
        var releases = result.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE).toList();
        var coverTransfers = result.transfers().stream().filter(t -> t.kind() == TransferKind.HILLSLOPE).toList();
        check(depth > 0 && strippedCover > 0 && strippedCover < nodes.getFirst().sedimentSolidCubicMetres(),
                "covered fixture releases rock and only part of its finite source veneer");
        check(releases.size() == 1 && coverTransfers.size() == 1
                        && close(releases.getFirst().solidCubicMetres(), rockSolid)
                        && close(coverTransfers.getFirst().solidCubicMetres(), strippedCover)
                        && coverTransfers.getFirst().fromId().equals("source")
                        && coverTransfers.getFirst().toId().equals("toe"),
                "rock release and stripped cover retain distinct accountable source-to-toe transfers");
        check(close(coverTransfers.stream().mapToDouble(Transfer::solidCubicMetres).sum(),
                        result.solidBalance().hillslopeTransferredCubicMetres()),
                "stripped-cover hillslope transfer is included in aggregate hillslope accounting");
        check(close(result.node("source").sedimentSolidCubicMetres(),
                            nodes.getFirst().sedimentSolidCubicMetres() - strippedCover)
                        && close(result.node("toe").sedimentSolidCubicMetres(), rockSolid + strippedCover)
                        && close(result.solidBalance().detachedBedrockCubicMetres(), rockSolid),
                "source cover debit and porous receiver credit close without counting cover as new rock");
        check(result.transfers().size() == 2 && result.solidBalance().exportedCubicMetres() == 0,
                "isolated covered release has no hidden transport, external source, or export");
    }

    private static void dryFailureUnresolvedCoverRetention() {
        double tinyCover = Math.scalb(1.0, -55);
        var nodes = List.of(node("source", 0, 0, 100, tinyCover, .25, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var result = evolveDryFailure(input, limits(10000, 10),
                SparseDryBedrockSlopeFailure.Parameters.engineeringScenario());
        complete(result); balance(result);
        double rockSolid = (100 - result.node("source").bedrockYMetres()) * nodes.getFirst().areaSquareMetres();
        double initialCoverSolid = result.initialNodes().stream().filter(n -> n.id().equals("source"))
                .findFirst().orElseThrow().sedimentSolidCubicMetres();
        check(initialCoverSolid > 0 && rockSolid > 0 && rockSolid + initialCoverSolid == rockSolid,
                "fixture cover would produce no representable receiver credit after rock deposition");
        check(result.node("source").sedimentSolidCubicMetres() == initialCoverSolid
                        && result.node("toe").sedimentSolidCubicMetres() == rockSolid
                        && result.transfers().size() == 1
                        && result.transfers().getFirst().kind() == TransferKind.BEDROCK_SLOPE_FAILURE
                        && result.solidBalance().hillslopeTransferredCubicMetres() == 0,
                "unresolved cover stays in source inventory rather than disappearing or inventing a hillslope credit");
        check(result.node("source").surfaceYMetres() >= result.node("toe").surfaceYMetres(),
                "retained-cover release preserves contemporary surface ordering");
    }

    private static void dryFailureReceiverStorageCapacity() {
        for (double sourceCover : new double[]{10, .1}) {
            var source = new Node("source", 0, 0, 400, 100, sourceCover, .25, 0, 1, new Parameters(0, 0, 0, 0));
            var toe = new Node("toe", 10, 0, 20, 80, 0, .5, 0, 1, new Parameters(0, 0, 0, 0));
            var input = mesh(List.of(source, toe), List.of(edge("source-toe", source, toe)), List.of(), Set.of());
            var result = evolveDryFailure(input, limits(10000, 10),
                    SparseDryBedrockSlopeFailure.Parameters.engineeringScenario());
            complete(result); balance(result);
            double depth = source.bedrockYMetres() - result.node("source").bedrockYMetres();
            double sourceSolidArea = source.areaSquareMetres() * (1 - source.porosity());
            double receiverSolidArea = toe.areaSquareMetres() * (1 - toe.porosity());
            double cover = Math.min(source.sedimentSolidCubicMetres(), depth * sourceSolidArea);
            double expectedCapacity = sourceCover == 10 ? 30.0 / 72
                    : (20.1 - .1 - source.sedimentSolidCubicMetres() / receiverSolidArea) / 41;
            check(depth > 0 && depth < (source.surfaceYMetres() - toe.surfaceYMetres()) * .2
                            && close(depth, expectedCapacity),
                    "unequal porous storage caps the scenario release at the appropriate cover branch equality");
            check(result.node("source").surfaceYMetres() >= result.node("toe").surfaceYMetres(),
                    "one dry release cannot reverse the contemporaneous source-to-receiver surface order");
            check(close(result.node("source").sedimentSolidCubicMetres(), source.sedimentSolidCubicMetres() - cover)
                            && close(result.node("toe").sedimentSolidCubicMetres(), depth * source.areaSquareMetres() + cover)
                            && close(result.solidBalance().detachedBedrockCubicMetres(), depth * source.areaSquareMetres()),
                    "storage-bounded release conserves measured rock, stripped cover, and unequal-area receiver stock");
            check(sourceCover == 10 ? result.node("source").sedimentSolidCubicMetres() > 0
                            : result.node("source").sedimentSolidCubicMetres() == 0,
                    "capacity regression covers both retained veneer and complete cover exhaustion");
        }
    }

    private static void dryFailureRejectedTrialRollback() {
        var nodes = List.of(node("source", 0, 0, 100, 1, .25, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var parameters = SparseDryBedrockSlopeFailure.Parameters.engineeringScenario();
        var model = new SparseDryBedrockSlopeFailure(input, parameters, "post-release rollback fixture");
        double[] rock = input.nodes().stream().mapToDouble(Node::bedrockYMetres).toArray();
        double[] sediment = input.nodes().stream().mapToDouble(Node::sedimentSolidCubicMetres).toArray();
        int[] releaseWork = {0};
        var events = model.apply(input, rock, sediment, () -> releaseWork[0]++);
        check(events.size() == 1 && releaseWork[0] >= 2 && rock[0] < 100
                        && sediment[0] < nodes.getFirst().sedimentSolidCubicMetres() && sediment[1] > 0,
                "counted release work actually mutates source rock, source cover, and receiver before later flow work");
        var failed = evolveDryFailure(input, limits(releaseWork[0], 10), parameters);
        check(failed.status() == Status.UNKNOWN && failed.unknownReason() == UnknownReason.WORK_EXHAUSTED
                        && failed.acceptedSteps() == 0 && failed.workConsumed() == releaseWork[0],
                "work exhaustion after the release rejects the entire trial");
        check(failed.nodes().equals(failed.initialNodes()) && failed.transfers().isEmpty()
                        && failed.solidBalance().detachedBedrockCubicMetres() == 0
                        && failed.solidBalance().finalSedimentCubicMetres() == failed.solidBalance().initialSedimentCubicMetres(),
                "rejected post-release trial leaks neither scar, cover debit, receiver deposit, detachment nor transfer");
        check(failed.history().size() == 1 && !failed.history().getFirst().complete()
                        && failed.history().getFirst().before().equals(failed.history().getFirst().after())
                        && failed.history().getFirst().executedYears() == 0,
                "failed epoch records an unchanged executed prefix rather than the abandoned release");
        balance(failed);
    }

    private static void dryFailureNodewiseStrengths() {
        var nodes = List.of(node("left", -10, 0, 100, 0, 0, 0, 0, 0, 0),
                node("right", 10, 0, 100, 0, 0, 0, 0, 0, 0),
                node("toe", 0, 0, 80, 0, 0, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("left-toe", nodes.get(0), nodes.get(2)),
                edge("right-toe", nodes.get(1), nodes.get(2))), List.of(), Set.of());
        var controls = new SparseDryBedrockSlopeFailure.Parameters(10_000, 2700, Math.toRadians(35), 9.81, .2, 3);
        var weak = new SparseDryBedrockSlopeFailure.Strength(0, 2700, Math.toRadians(35));
        var strong = new SparseDryBedrockSlopeFailure.Strength(1e9, 2700, Math.toRadians(35));
        var strengths = new java.util.LinkedHashMap<String, SparseDryBedrockSlopeFailure.Strength>();
        strengths.put("toe", strong); strengths.put("right", strong); strengths.put("left", weak);
        var model = new SparseDryBedrockSlopeFailure(input, controls, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "material sweep");
        var result = evolveDryFailure(input, limits(10000, 10), model);
        complete(result); balance(result);
        check(result.transfers().size() == 1 && result.transfers().getFirst().fromId().equals("left")
                        && result.node("right").bedrockYMetres() == 100,
                "identical slopes release weak source but preserve strong source");
        strengths.put("left", strong); strengths.put("right", weak);
        check(model.strengthsByNodeId().get("left").equals(weak), "strength input map is defensively copied");
        rejects(() -> model.strengthsByNodeId().put("left", strong), "strength accessor is immutable");
        var swappedModel = new SparseDryBedrockSlopeFailure(input, controls, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "material sweep");
        var swapped = evolveDryFailure(input, limits(10000, 10), swappedModel);
        complete(swapped); balance(swapped);
        check(swapped.transfers().size() == 1 && swapped.transfers().getFirst().fromId().equals("right")
                        && swapped.node("left").bedrockYMetres() == 100
                        && !model.fingerprint().equals(swappedModel.fingerprint()),
                "swapping only materials swaps actual source and constitutive identity");
        var reordered = new java.util.TreeMap<>(strengths);
        check(swappedModel.fingerprint().equals(new SparseDryBedrockSlopeFailure(input, controls, reordered,
                        SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "material sweep").fingerprint()),
                "strength map identity is canonical rather than insertion ordered");
        reordered.remove("toe");
        rejects(() -> new SparseDryBedrockSlopeFailure(input, controls, reordered, "missing"),
                "missing node strength cannot inherit a global default");
        reordered.put("foreign", strong);
        rejects(() -> new SparseDryBedrockSlopeFailure(input, controls, reordered, "foreign"),
                "same-size foreign strength entry is rejected");
        strengths.put("left", weak); strengths.put("right", weak); strengths.put("toe", weak);
        var homogeneous = new SparseDryBedrockSlopeFailure.Parameters(0, 2700, Math.toRadians(35), 9.81, .2, 3);
        var legacy = new SparseDryBedrockSlopeFailure(input, homogeneous, "homogeneous");
        var mapped = new SparseDryBedrockSlopeFailure(input, homogeneous, strengths, "homogeneous");
        check(legacy.fingerprint().equals(mapped.fingerprint()), "homogeneous overload has identical physical identity");
        var legacyResult = evolveDryFailure(input, limits(10000, 10), legacy);
        var mappedResult = evolveDryFailure(input, limits(10000, 10), mapped);
        complete(legacyResult); complete(mappedResult); balance(mappedResult);
        check(legacyResult.nodes().equals(mappedResult.nodes()) && legacyResult.transfers().equals(mappedResult.transfers()),
                "homogeneous map reproduces bounded legacy geometry and transfers");
        var all = evolveDryFailure(input, limits(10000, 10), new SparseDryBedrockSlopeFailure(input, controls, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "two weak sources"));
        complete(all); balance(all);
        check(all.transfers().size() == 2 && all.transfers().stream().map(Transfer::fromId).distinct().count() == 2,
                "all-eligible policy releases both material-supported sources once without a source quota");
    }

    private static void dryFailureContemporarySourceSweep() {
        var nodes = List.of(node("a", 0, 0, 100, 0, 0, 0, 0, 0, 0),
                node("b", 10, 0, 80, 0, 0, 0, 0, 0, 0),
                node("c", 20, 0, 75, 0, 0, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("ab", nodes.get(0), nodes.get(1)),
                edge("bc", nodes.get(1), nodes.get(2))), List.of(), Set.of());
        var strengths = new java.util.TreeMap<String, SparseDryBedrockSlopeFailure.Strength>();
        nodes.forEach(n -> strengths.put(n.id(), new SparseDryBedrockSlopeFailure.Strength(0, 2700, Math.toRadians(35))));
        var controls = new SparseDryBedrockSlopeFailure.Parameters(1e9, 1, 0, 9.81, .2, 3);
        var model = new SparseDryBedrockSlopeFailure(input, controls, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "contemporary sweep");
        var result = evolveDryFailure(input, limits(10000, 10), model);
        complete(result); balance(result);
        var releases = result.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE).toList();
        check(Math.atan2(5, 10) < strengths.get("b").frictionAngleRadians()
                        && releases.size() == 2
                        && releases.get(0).fromId().equals("a")
                        && releases.get(1).fromId().equals("b"),
                "deposition activates an initially ineligible source found only by contemporary rescan");
        check(result.node("a").surfaceYMetres() >= result.node("b").surfaceYMetres()
                        && result.node("b").surfaceYMetres() >= result.node("c").surfaceYMetres(),
                "multiple release sweep retains non-reversed surfaces");
        var capped = new SparseDryBedrockSlopeFailure.Parameters(0, 2700, Math.toRadians(35), 9.81, .2, 1);
        var failed = evolveDryFailure(input, limits(10000, 10), new SparseDryBedrockSlopeFailure(input, capped, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "exhausted source sweep"));
        check(failed.status() == Status.UNKNOWN && failed.unknownReason() == UnknownReason.STEP_EXHAUSTED
                        && failed.detail().contains("eligible-source sweep") && failed.acceptedSteps() == 0
                        && failed.nodes().equals(failed.initialNodes()) && failed.transfers().isEmpty()
                        && failed.solidBalance().detachedBedrockCubicMetres() == 0,
                "event cap with an eligible unused source rejects and rolls back the entire trial");
        balance(failed);
        var bounded = evolveDryFailure(input, limits(10000, 10), new SparseDryBedrockSlopeFailure(input, capped, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.BOUNDED_SCENARIO, "legacy bounded scenario"));
        complete(bounded); balance(bounded);
        check(bounded.transfers().size() == 1, "explicit bounded scenario preserves legacy event-cap completion");
        var singleNodes = nodes.subList(0, 2);
        var single = mesh(singleNodes, List.of(edge("ab", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var singleStrengths = java.util.Map.of("a", strengths.get("a"), "b", strengths.get("b"));
        var exactBudget = evolveDryFailure(single, limits(10000, 10), new SparseDryBedrockSlopeFailure(single, capped, singleStrengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES, "exact budget"));
        complete(exactBudget); balance(exactBudget);
        check(exactBudget.transfers().size() == 1, "exact event cap completes when no unused eligible source remains");
        rejects(() -> model.requireMesh(single), "nodewise strength identity remains bound to its original mesh");
    }

    private static void dryFailureFiniteLayerInventory() {
        var nodes = List.of(node("source", 0, 0, 100, 0, 0, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, 0, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var parameters = new SparseDryBedrockSlopeFailure.Parameters(0, 2700, 0, 9.81, 1, 2);
        var strengths = java.util.Map.of("source", new SparseDryBedrockSlopeFailure.Strength(0, 2700, 0),
                "toe", new SparseDryBedrockSlopeFailure.Strength(0, 2700, 0));
        var zero = new SparseDryBedrockSlopeFailure(input, parameters, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES,
                java.util.Map.of("source", 100.0, "toe", 80.0), "finite stock test");
        double[] rock = {100, 80}, sediment = {0, 0};
        check(zero.apply(input, rock, sediment, () -> {}).isEmpty()
                        && rock[0] == 100 && rock[1] == 80 && sediment[0] == 0 && sediment[1] == 0,
                "zero-thickness layer completes without a release or invented debris despite an unstable slope");
        var finite = new SparseDryBedrockSlopeFailure(input, parameters, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES,
                java.util.Map.of("source", 99.0, "toe", 80.0), "finite stock test");
        var first = finite.apply(input, rock, sediment, () -> {});
        check(first.size() == 1 && first.getFirst().releaseDepthMetres() == 1
                        && first.getFirst().bedrockSolidCubicMetres() == 100
                        && rock[0] == 99 && rock[1] == 80 && sediment[1] == 100,
                "finite source debits only its one-metre layer and transfers the exact solid volume");
        for (int sweep = 0; sweep < 4; sweep++)
            check(finite.apply(input, rock, sediment, () -> {}).isEmpty()
                            && rock[0] == 99 && rock[1] == 80 && sediment[1] == 100,
                    "later sweeps neither replenish exhausted bedrock nor deposit extra debris");
        double[] atBase = {99, 80}, bare = {0, 0};
        check(finite.apply(input, atBase, bare, () -> {}).isEmpty() && bare[1] == 0,
                "already-at-base trial is a no-op even with a still-steep bare source");
        var result = evolveDryFailure(input, limits(10000, 10), finite);
        complete(result); balance(result);
        check(result.node("source").bedrockYMetres() == 99
                        && result.solidBalance().detachedBedrockCubicMetres() == 100,
                "direct trial sweeps do not consume hidden model stock before an independent solver execution");
    }

    private static void dryFailureFiniteLayerIdentity() {
        var nodes = List.of(node("source", 0, 0, 100, 0, 0, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, 0, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var parameters = SparseDryBedrockSlopeFailure.Parameters.engineeringScenario();
        var legacy = new SparseDryBedrockSlopeFailure(input, parameters, "finite identity test");
        var basal = new java.util.LinkedHashMap<String, Double>();
        basal.put("toe", 80.0); basal.put("source", 99.0);
        var finite = new SparseDryBedrockSlopeFailure(input, parameters, legacy.strengthsByNodeId(),
                legacy.releasePolicy(), basal, "finite identity test");
        var reordered = new java.util.TreeMap<>(basal);
        check(finite.fingerprint().equals(new SparseDryBedrockSlopeFailure(input, parameters,
                        legacy.strengthsByNodeId(), legacy.releasePolicy(), reordered, "finite identity test").fingerprint()),
                "absolute layer bases have canonical node ordering in constitutive identity");
        basal.put("source", 98.0);
        check(finite.basalYByNodeId().get("source") == 99
                        && !finite.fingerprint().equals(new SparseDryBedrockSlopeFailure(input, parameters,
                        legacy.strengthsByNodeId(), legacy.releasePolicy(), basal, "finite identity test").fingerprint()),
                "layer bases are defensively copied and a changed stock changes identity");
        rejects(() -> finite.basalYByNodeId().put("source", 98.0), "layer-base accessor is immutable");
        check(legacy.basalYByNodeId().isEmpty() && !legacy.fingerprint().equals(finite.fingerprint()),
                "legacy and finite inventory models retain distinct explicit identities");
        reordered.remove("toe");
        rejects(() -> new SparseDryBedrockSlopeFailure(input, parameters, legacy.strengthsByNodeId(),
                        legacy.releasePolicy(), reordered, "finite identity test"), "missing layer base has no world-floor fallback");
        reordered.put("foreign", 80.0);
        rejects(() -> new SparseDryBedrockSlopeFailure(input, parameters, legacy.strengthsByNodeId(),
                        legacy.releasePolicy(), reordered, "finite identity test"), "same-size foreign layer-base map is rejected");
        for (double invalid : new double[]{Double.NaN, Double.POSITIVE_INFINITY, 101,
                input.context().world().naturalMinY() - 1})
            rejects(() -> new SparseDryBedrockSlopeFailure(input, parameters, legacy.strengthsByNodeId(),
                            legacy.releasePolicy(), java.util.Map.of("source", invalid, "toe", 80.0), "finite identity test"),
                    "nonfinite, above-initial, and outside-world layer bases cannot authorize a stock");
    }

    private static void dryFailureFiniteLayerRollback() {
        var nodes = List.of(node("source", 0, 0, 100, 1, .25, 0, 0, 0, 0),
                node("toe", 10, 0, 80, 0, .5, 0, 0, 0, 0));
        var input = mesh(nodes, List.of(edge("source-toe", nodes.get(0), nodes.get(1))), List.of(), Set.of());
        var parameters = SparseDryBedrockSlopeFailure.Parameters.engineeringScenario();
        var strengths = new SparseDryBedrockSlopeFailure(input, parameters, "finite rollback test").strengthsByNodeId();
        var model = new SparseDryBedrockSlopeFailure(input, parameters, strengths,
                SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES,
                java.util.Map.of("source", 99.0, "toe", 80.0), "finite rollback test");
        double[] rock = input.nodes().stream().mapToDouble(Node::bedrockYMetres).toArray();
        double[] sediment = input.nodes().stream().mapToDouble(Node::sedimentSolidCubicMetres).toArray();
        int[] work = {0};
        check(model.apply(input, rock, sediment, () -> work[0]++).size() == 1 && rock[0] == 99 && sediment[1] > 0,
                "finite rollback fixture reaches its layer base and credits the receiver before failure");
        var failed = evolveDryFailure(input, limits(work[0], 10), model);
        check(failed.status() == Status.UNKNOWN && failed.unknownReason() == UnknownReason.WORK_EXHAUSTED
                        && failed.acceptedSteps() == 0 && failed.nodes().equals(failed.initialNodes())
                        && failed.transfers().isEmpty() && failed.solidBalance().detachedBedrockCubicMetres() == 0
                        && failed.history().getFirst().before().equals(failed.history().getFirst().after()),
                "failure after finite release rolls back scar, cover, receipt, detachment and transfer history atomically");
        balance(failed);
        var retry = evolveDryFailure(input, limits(10000, 10), model);
        var fresh = evolveDryFailure(input, limits(10000, 10), new SparseDryBedrockSlopeFailure(input,
                parameters, strengths, SparseDryBedrockSlopeFailure.ReleasePolicy.ALL_ELIGIBLE_SOURCES,
                java.util.Map.of("source", 99.0, "toe", 80.0), "finite rollback test"));
        complete(retry); balance(retry); complete(fresh);
        check(retry.fingerprint().equals(fresh.fingerprint()) && retry.transfers().equals(fresh.transfers())
                        && retry.node("source").bedrockYMetres() == 99,
                "rejected trials leave no hidden spent layer inventory when the same model is retried");
    }

    private static Result evolveDryFailure(Mesh input, Limits limits, SparseDryBedrockSlopeFailure.Parameters parameters) {
        return evolveDryFailure(input, limits, new SparseDryBedrockSlopeFailure(input, parameters, "focused dry release regressions"));
    }

    private static Result evolveDryFailure(Mesh input, Limits limits, SparseDryBedrockSlopeFailure model) {
        var production = new java.util.TreeMap<String, SparseRegolithProduction.Parameters>();
        input.nodes().forEach(n -> production.put(n.id(), new SparseRegolithProduction.Parameters(0, .5)));
        var plan = new Plan(List.of(new Epoch("dry-failure", 1, 0, Set.of(Process.BEDROCK_SLOPE_FAILURE))), limits);
        return evolveWithRegolithTalusAndDryFailure(input, plan,
                new SparseRegolithProduction(input, production, "zero rate"),
                new SparseTalusRelaxation(input, .7, 1e-7, 256, "closed exterior"),
                model);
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
