package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseGlacialHistory.*;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryPort;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Context;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Edge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Endpoint;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;

/** Isolated glacier physics/accounting tests, not a native/game acceptance claim. */
public final class SparseGlacialHistoryTest {
    private static int checks;
    private static final Physics PHYSICS = new Physics(917, 1000, 9.81, .3, .1,
            "survey-v1:grounded-isothermal-small-aspect", "survey-v1:mixed-generated-debris-ablation-settlement");
    public static void main(String[] args) {
        actualColdWarmAndNoIce();
        parameterSensitivityAndFrozenBed();
        ablationReleasesRealRock();
        iceFreeMarginContractAndExport();
        independentIceBoundaryAndFiniteSupply();
        sharedEpochBudgetsAndAtomicFailure();
        versionBindingAndPriorLandscape();
        canonicalOrderAndImmutability();
        unresolvedPhysicsAndRepresentability();
        underflowAndExteriorEnvelope();
        postStepIncomingThickening();
        System.out.println("SPARSE_GLACIAL_HISTORY_OK assertions=" + checks);
    }
    private static void actualColdWarmAndNoIce() {
        Mesh mesh = mesh(.2, 0);
        Result cold = evolve(mesh, plan(mesh, 5, parameters(), List.of(epoch("cold", 4, -5)), noFlux(), limits(100000, 1000)));
        Result warm = evolve(mesh, plan(mesh, 5, parameters(), List.of(epoch("warm", 4, 10)), noFlux(), limits(100000, 1000)));
        complete(cold); complete(warm); balance(cold); balance(warm);
        check(cold.iceBalance().finalIceCubicMetres() > warm.iceBalance().finalIceCubicMetres(), "climate actually changes ice geometry");
        check(cold.solidBalance().detachedRockCubicMetres() > warm.solidBalance().detachedRockCubicMetres(), "shorter warm ice residence changes executed erosion");
        check(cold.node("a").bedrockYMetres() < 100, "bedrock is actually debited, not a valley template");
        check(cold.transfers().stream().anyMatch(t -> t.kind() == TransferKind.ICE_FLOW), "actual ice flows across supported inherited face");
        check(close(cold.iceBalance().accumulatedIceCubicMetres(), 3 * 10000 * .2 * 4 * 1000 / 917), "snow water-equivalent becomes ice with explicit density ratio");
        check(close(cold.waterEquivalentBalance().snowfallCubicMetres(), 24000), "water-equivalent snow ledger remains separate");
        check(warm.iceBalance().finalIceCubicMetres() == 0, "warm finite stock is exhausted without negative ice");
        check(warm.waterEquivalentBalance().liquidPrecipitationCubicMetres() > 0, "warm liquid precipitation is not invented ice");
        check(close(warm.waterEquivalentBalance().meltwaterCubicMetres(), warm.iceBalance().ablatedIceCubicMetres() * .917), "meltwater uses ice-to-water density conversion");
        Result noIce = evolve(mesh(0, 0), plan(mesh(0, 0), 0, parameters(), List.of(epoch("dry-cold", 2, -5)), noFlux(), limits(100000, 1000)));
        complete(noIce); balance(noIce);
        check(noIce.iceBalance().finalIceCubicMetres() == 0 && noIce.solidBalance().detachedRockCubicMetres() == 0,
                "no initial ice, snow or source means no glacier and no glacial rock credit");
        check(noIce.nodes().equals(noIce.initialNodes()), "dry ice-free landscape remains actual no-op");
    }
    private static void parameterSensitivityAndFrozenBed() {
        Mesh mesh = mesh(0, 0); List<Epoch> epochs = List.of(epoch("ice", 2, -5));
        Result base = evolve(mesh, plan(mesh, 5, parameters(), epochs, noFlux(), limits(100000, 1000)));
        Result soft = evolve(mesh, plan(mesh, 5, new Parameters(1e-18, 1e-17, .002), epochs, noFlux(), limits(100000, 1000)));
        Result sliding = evolve(mesh, plan(mesh, 5, new Parameters(2.4e-24, 2e-17, .002), epochs, noFlux(), limits(100000, 1000)));
        Result erosion = evolve(mesh, plan(mesh, 5, new Parameters(2.4e-24, 1e-17, .004), epochs, noFlux(), limits(100000, 1000)));
        Result frozen = evolve(mesh, plan(mesh, 5, new Parameters(1e-18, 0, .1), epochs, noFlux(), limits(100000, 1000)));
        for (Result r : List.of(base, soft, sliding, erosion, frozen)) { complete(r); balance(r); }
        check(soft.node("a").iceThicknessMetres() < base.node("a").iceThicknessMetres(), "Glen coefficient is consumed in executed ice transport");
        check(sliding.solidBalance().detachedRockCubicMetres() > base.solidBalance().detachedRockCubicMetres(), "separate basal sliding changes rock removal");
        check(erosion.solidBalance().detachedRockCubicMetres() > base.solidBalance().detachedRockCubicMetres(), "private erodibility changes geometry and ledger");
        check(frozen.transfers().stream().anyMatch(t -> t.kind() == TransferKind.ICE_FLOW), "frozen bed can deform ice");
        check(frozen.solidBalance().detachedRockCubicMetres() == 0, "deformation velocity cannot masquerade as basal sliding erosion");
        Mesh covered = mesh(0, .2);
        Result protectedBed = evolve(covered, plan(covered, 5, parameters(), epochs, noFlux(), limits(100000, 1000)));
        complete(protectedBed); balance(protectedBed);
        check(protectedBed.solidBalance().detachedRockCubicMetres() == 0, "sediment-covered bedrock is not double-mined without an entrainment solver");
    }
    private static void ablationReleasesRealRock() {
        Mesh mesh = mesh(0, 0);
        Result result = evolve(mesh, plan(mesh, 5, parameters(), List.of(epoch("ice", 2, -5), epoch("retreat", 3, 10)), noFlux(), limits(100000, 1000)));
        complete(result); balance(result);
        check(result.history().size() == 2, "two actual epochs executed");
        check(result.history().get(0).after().equals(result.history().get(1).before()), "later epoch starts from actual previous bed/ice/debris state");
        check(result.history().get(0).afterFingerprint().equals(result.history().get(1).beforeFingerprint()), "history version chain is consecutive");
        check(result.history().get(0).sourcesAfter().equals(result.history().get(1).sourcesBefore()), "source inventories are inherited between epochs");
        check(result.solidBalance().depositedCubicMetres() > 0 && result.node("b").sedimentBulkThicknessMetres() > 0,
                "retreat deposits transported actual erosion debris");
        check(result.solidBalance().debrisStorageCubicMetres() == 0, "complete retreat releases every debris solid volume");
        double cut = 0, finalDeposit = 0;
        for (Node n : mesh.nodes()) {
            cut += (n.bedrockYMetres() - result.node(n.id()).bedrockYMetres()) * n.areaSquareMetres();
            finalDeposit += result.node(n.id()).sedimentSolidCubicMetres();
        }
        check(close(cut, result.solidBalance().detachedRockCubicMetres()), "only measured representable bedrock changes fund the removal ledger");
        check(close(finalDeposit, cut), "melted glacier deposits are funded, not free material credits");
        check(close(result.node("b").sedimentSolidCubicMetres(), result.node("b").sedimentBulkThicknessMetres() * 10000 * .65), "deposit porosity expands bulk without creating solid");
    }
    private static void iceFreeMarginContractAndExport() {
        IceBoundary margin = IceBoundary.iceFreeMargin("margin", 85, 100,
                "hypothesis-only:explicit-absorbing-ice-free-margin;not-real-field-evidence");
        check(margin.mode() == IceBoundaryMode.ICE_FREE_MARGIN && margin.allowIceAndDebrisExport(),
                "ice-free margin factory creates an explicit export boundary");
        check(margin.faceWidthMetres() == 100 && margin.sourceIceCubicMetres() == 0
                        && margin.deliveryIceCubicMetresPerYear() == 0,
                "ice-free margin has positive width and cannot invent imported ice");
        rejects(() -> IceBoundary.iceFreeMargin("margin", 85, 0, "hypothesis-only:margin"),
                "ice-free margin requires positive measured face width");
        rejects(() -> new IceBoundary("margin", IceBoundaryMode.ICE_FREE_MARGIN, "hypothesis-only:margin",
                        85, 100, 0, 0, false),
                "ice-free margin cannot disable its defining export condition");
        rejects(() -> new IceBoundary("margin", IceBoundaryMode.ICE_FREE_MARGIN, "hypothesis-only:margin",
                        85, 100, 1, 1, true),
                "ice-free margin cannot import prescribed ice");

        Mesh mesh = meshWithExteriorBedDatum(85);
        List<Epoch> cold = List.of(epoch("cold-margin", 2, -5));
        Result exported = evolve(mesh, plan(mesh, 5, parameters(), cold, List.of(margin), limits(100000, 1000)));
        Result closed = evolve(mesh, plan(mesh, 5, parameters(), cold, noFlux(), limits(100000, 1000)));
        complete(exported); complete(closed); balance(exported); balance(closed);
        check(exported.iceBalance().exportedIceCubicMetres() > 0,
                "explicit lower ice-free margin exports finite cold-history ice under this hypothesis");
        double advectedDebris = exported.transfers().stream()
                .filter(t -> t.kind() == TransferKind.DEBRIS_EXPORT)
                .mapToDouble(Transfer::solidCubicMetres).sum();
        check(advectedDebris > 0 && close(exported.solidBalance().exportedCubicMetres(), advectedDebris),
                "solid export is exactly actual funded debris advected across the margin");
        check(exported.transfers().stream()
                        .filter(t -> t.kind() == TransferKind.ICE_EXPORT || t.kind() == TransferKind.DEBRIS_EXPORT)
                        .allMatch(t -> t.toId().equals("margin")),
                "every exterior ice/debris transfer retains the canonical destination port identity");
        check(exported.transfers().stream().filter(t -> t.kind() == TransferKind.ICE_IMPORT)
                        .allMatch(t -> t.iceCubicMetres() == 0),
                "ice-free margin records no positive imported ice, including any zero-volume trace entries");
        check(closed.iceBalance().exportedIceCubicMetres() == 0
                        && closed.solidBalance().exportedCubicMetres() == 0,
                "the same finite history exports nothing under the distinct explicit no-flux hypothesis");
    }
    private static void independentIceBoundaryAndFiniteSupply() {
        Mesh mesh = mesh(0, 0);
        Plan missing = plan(mesh, 5, parameters(), List.of(epoch("ice", 1, -5)), List.of(), limits(100000, 1000));
        Result unresolved = evolve(mesh, missing);
        check(unresolved.status() == Status.UNKNOWN && unresolved.workConsumed() == 0, "closed river/ground ports do not imply a glacier boundary");
        check(unresolved.nodes().equals(unresolved.initialNodes()), "missing ice boundary cannot mutate geometry");
        Result fakeDivide = evolve(mesh, plan(mesh, 5, parameters(), List.of(epoch("ice", 1, -5)),
                List.of(IceBoundary.noFlux("margin", 100, "")), limits(100000, 1000)));
        check(fakeDivide.status() == Status.UNKNOWN && fakeDivide.workConsumed() == 0, "no-flux without actual ice-divide evidence is unknown");
        var supplied = List.of(new IceBoundary("margin", IceBoundaryMode.SUPPORTED, "survey-v1:upstream-finite-pure-ice-and-receiver",
                85, 100, 750, 200, false));
        Result source = evolve(mesh, plan(mesh, 0, parameters(), List.of(epoch("first", 2, -5), epoch("next", 4, -5)), supplied, limits(100000, 1000)));
        complete(source); balance(source);
        check(source.iceBalance().suppliedIceCubicMetres() == 750 && source.remainingIceSources().get("margin") == 0,
                "finite glacier source is not reset by the next climate epoch");
        check(source.solidBalance().detachedRockCubicMetres() == 0, "pure-ice import cannot produce unsupported rock credit at a no-outflow sink");
        var exported = List.of(new IceBoundary("margin", IceBoundaryMode.SUPPORTED, "survey-v1:measured-downstream-ice-and-debris-receiver",
                85, 100, 0, 0, true));
        Result export = evolve(mesh, plan(mesh, 5, parameters(), List.of(epoch("ice", 2, -5)), exported, limits(100000, 1000)));
        complete(export); balance(export);
        check(export.iceBalance().exportedIceCubicMetres() > 0 && export.solidBalance().exportedCubicMetres() > 0,
                "explicit supported receiver exports real ice and its funded debris");
        check(export.transfers().stream().anyMatch(t -> t.kind() == TransferKind.DEBRIS_EXPORT && t.toId().equals("margin")), "canonical exterior identity is retained");
        rejects(() -> evolve(mesh, plan(mesh, 0, parameters(), List.of(epoch("ice", 1, -5)),
                List.of(IceBoundary.noFlux("foreign-face", 100, "evidence")), limits(100000, 1000))), "foreign ice boundary cannot invent a face");
    }
    private static void sharedEpochBudgetsAndAtomicFailure() {
        Mesh mesh = mesh(0, 0);
        List<Epoch> epochs = List.of(epoch("one", .25, -5), epoch("two", .5, -5));
        Result steps = evolve(mesh, plan(mesh, 5, parameters(), epochs, noFlux(), limits(100000, 2)));
        check(steps.status() == Status.UNKNOWN && steps.unknownReason() == UnknownReason.STEP_EXHAUSTED && steps.acceptedSteps() == 2,
                "global accepted-step budget persists across epochs");
        check(steps.history().get(0).complete() && !steps.history().get(1).complete(), "budget retains an honest completed prefix and partial next epoch");
        balance(steps);
        Result tiny = evolve(mesh, plan(mesh, 5, parameters(), epochs, noFlux(), limits(1, 1000)));
        check(tiny.unknownReason() == UnknownReason.WORK_EXHAUSTED && tiny.workConsumed() == 1 && tiny.acceptedSteps() == 0,
                "visit budget exhaustion is exact and shared");
        check(tiny.nodes().equals(tiny.initialNodes()), "incomplete trial is atomic without rock or source debit");
        rejects(tiny::requireComplete, "partial physical history cannot be advertised as complete");
        Result one = evolve(mesh, plan(mesh, 5, parameters(), List.of(epoch("one", .25, -5)), noFlux(), limits(100000, 1000)));
        complete(one);
        Result work = evolve(mesh, plan(mesh, 5, parameters(), epochs, noFlux(), limits(one.workConsumed() + 1, 1000)));
        check(work.status() == Status.UNKNOWN && work.history().get(0).complete() && work.history().get(1).acceptedSteps() == 0,
                "work budget is not regenerated at epoch transition");
        check(work.nodes().equals(one.nodes()), "exhausted second trial preserves first executed state exactly");
        balance(work);
    }
    private static void versionBindingAndPriorLandscape() {
        Mesh mesh = mesh(.2, .2);
        var priorPlan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("rain", .25, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), limits(100000, 1000));
        var prior = SparseLandscapeEvolution.evolve(mesh, priorPlan); prior.requireComplete();
        Plan raw = plan(mesh, 2, parameters(), List.of(epoch("ice", .25, -5)), noFlux(), limits(100000, 1000));
        rejects(() -> evolve(mesh, prior, priorPlan, raw), "mesh-bound ice survey cannot be replayed on a different prior-result version");
        InitialConditions rebound = new InitialConditions(prior.fingerprint(), "survey-v2-after-river-stage", raw.initialConditions().cells());
        Plan inherited = new Plan(rebound, raw.physics(), raw.boundaries(), raw.epochs(), raw.limits());
        Result result = evolve(mesh, prior, priorPlan, inherited); complete(result); balance(result);
        check(result.sourceFingerprint().equals(prior.fingerprint()), "prior executed result version remains explicit");
        for (var n : prior.nodes()) {
            check(result.initialNodes().stream().filter(i -> i.id().equals(n.id())).findFirst().orElseThrow().bedrockYMetres() == n.bedrockYMetres(), "actual prior bedrock is inherited");
            check(result.node(n.id()).inheritedMobileSolidCubicMetres() == n.mobileSolidCubicMetres(), "prior mobile solids are not magically entrained or lost");
            check(result.node(n.id()).inheritedRunoffCubicMetres() == n.retainedRunoffCubicMetres(), "prior water does not become an invented glacier supply");
        }
        check(result.inheritedUnspentLandscapeSourceSolidCubicMetres() == prior.solidBalance().remainingSourceCubicMetres(), "unspent unrelated source stock remains recorded and unconsumed");
        var wrongPlan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("rain", .5, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), limits(100000, 1000));
        rejects(() -> evolve(mesh, prior, wrongPlan, inherited), "wrong prior plan cannot masquerade as completed support");
        Plan stale = new Plan(new InitialConditions("stale", "survey", raw.initialConditions().cells()), PHYSICS,
                raw.boundaries(), raw.epochs(), raw.limits());
        rejects(() -> evolve(mesh, stale), "initial survey needs exact source version");
    }
    private static void canonicalOrderAndImmutability() {
        Mesh mesh = mesh(0, 0); Plan plan = plan(mesh, 5, parameters(), List.of(epoch("ice", 1, -5)), noFlux(), limits(100000, 1000));
        var nodes = new ArrayList<>(mesh.nodes()); var edges = new ArrayList<>(mesh.edges());
        var cells = new ArrayList<>(plan.initialConditions().cells()); Collections.reverse(nodes); Collections.reverse(edges); Collections.reverse(cells);
        Mesh reversed = new Mesh(mesh.context(), nodes, edges, mesh.boundaryNodeIds(), mesh.ports(), mesh.disjointAreaEvidence(), true, mesh.completeBoundaryEvidence());
        Plan reordered = new Plan(new InitialConditions(reversed.fingerprint(), "survey-v1", cells), PHYSICS, plan.boundaries(), plan.epochs(), plan.limits());
        Result a = evolve(mesh, plan), b = evolve(reversed, reordered); complete(a); complete(b);
        check(a.fingerprint().equals(b.fingerprint()), "canonical input ordering does not change physics or history fingerprint");
        check(mesh.nodes().get(0).bedrockYMetres() == 100, "successful execution never mutates the inherited host");
        rejects(() -> a.nodes().clear(), "result state is immutable");
        rejects(() -> a.history().get(0).sourcesAfter().clear(), "finite source history is immutable");
        rejects(() -> a.requireContext(new Context("foreign", "host-v1", "history", "contract", TallWorldSpec.scientificBareRock())), "physical history cannot cross parent context");
    }
    private static void unresolvedPhysicsAndRepresentability() {
        Mesh mesh = mesh(0, 0); List<Epoch> epochs = List.of(epoch("ice", 1, -5));
        Result thick = evolve(mesh, plan(mesh, 20, parameters(), epochs, noFlux(), limits(100000, 1000)));
        check(thick.unknownReason() == UnknownReason.SHALLOW_ICE_SUPPORT_EXCEEDED && thick.acceptedSteps() == 0,
                "unsupported thick ice returns UNKNOWN rather than claimed alpine geometry");
        var coarse = new Limits(20, 20, 1000, 100000, .25, .249, .2, 1e-10);
        Result fast = evolve(mesh, plan(mesh, 5, new Parameters(1e-12, 0, .002), epochs, noFlux(), coarse));
        check(fast.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED && fast.nodes().equals(fast.initialNodes()), "CFL below declared time resolution never fakes accepted time");
        Result microscopic = evolve(mesh, plan(mesh, 5, new Parameters(2.4e-24, 1e-17, 1e-300), epochs, noFlux(), limits(100000, 1000)));
        check(microscopic.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED && microscopic.acceptedSteps() == 0,
                "positive but unrepresentable bedrock debit cannot be silently accepted");
        var unknownMesh = new Mesh(mesh.context(), mesh.nodes(), mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(), "survey-areas", false, "");
        Result unsupported = evolve(unknownMesh, plan(unknownMesh, 5, parameters(), epochs, noFlux(), limits(100000, 1000)));
        check(unsupported.status() == Status.UNKNOWN && unsupported.workConsumed() == 0, "missing inherited exterior support stops before execution");
        rejects(() -> new Climate(0, 0, 0, 1, 2, 0, 0, 1, "evidence"), "invalid temperature phase transition rejected");
        rejects(() -> new Parameters(-1, 0, 0), "negative physical coefficient rejected");
        rejects(() -> IceBoundary.noFlux("margin", 0, "surveyed-divide"), "even no-flux exterior support needs measured face width");
        rejects(() -> new Physics(Double.MIN_VALUE, Double.MAX_VALUE, 9.81, .3, .1, "survey", "debris"), "nonfinite density conversion rejected");
    }
    private static void underflowAndExteriorEnvelope() {
        Mesh mesh = mesh(0, 0); List<Epoch> epochs = List.of(epoch("ice", 1, -5));
        Result erosion = evolve(mesh, plan(mesh, 5, new Parameters(2.4e-24, 1e-17, Double.MIN_VALUE),
                epochs, noFlux(), limits(100000, 1000)));
        check(erosion.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED && erosion.acceptedSteps() == 0,
                "positive erosion-rate product cannot underflow into falsely accepted zero erosion");
        Mesh rainfall = mesh(Double.MIN_VALUE, 0);
        Climate microscopic = new Climate(-5, 100, 0, Double.MIN_VALUE, 0, 2, 0, 0, "survey");
        Result snow = evolve(rainfall, plan(rainfall, 0, parameters(), List.of(new Epoch("snow", 1, microscopic)), noFlux(), limits(100000, 1000)));
        check(snow.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED && snow.nodes().equals(snow.initialNodes()),
                "positive precipitation cannot disappear through underflow or a partial trial");
        var source = List.of(new IceBoundary("margin", IceBoundaryMode.SUPPORTED, "finite-pure-ice", 85, 100,
                Double.MIN_VALUE, Double.MIN_VALUE, false));
        Result supply = evolve(mesh, plan(mesh, 0, parameters(), epochs, source, limits(100000, 1000)));
        check(supply.unknownReason() == UnknownReason.TIME_STEP_UNRESOLVED && supply.remainingIceSources().get("margin") == Double.MIN_VALUE,
                "unrepresentable delivery preserves the actual finite boundary stock");
        var exterior = List.of(new IceBoundary("margin", IceBoundaryMode.SUPPORTED, "ice-datum", mesh.context().world().naturalMaxY() + 1,
                100, 0, 0, false));
        Result invalidDatum = evolve(mesh, plan(mesh, 0, parameters(), epochs, exterior, limits(100000, 1000)));
        check(invalidDatum.unknownReason() == UnknownReason.ENVELOPE_EXCEEDED && invalidDatum.acceptedSteps() == 0,
                "out-of-envelope measured exterior ice cannot become COMPLETE even without export");
        var smallAreaNodes = new ArrayList<>(mesh.nodes()); Node a = smallAreaNodes.get(0);
        smallAreaNodes.set(0, new Node(a.id(), a.xMetres(), a.zMetres(), .01, a.bedrockYMetres(), 0, a.porosity(),
                0, a.runoffFraction(), a.parameters()));
        Mesh smallArea = new Mesh(mesh.context(), smallAreaNodes, mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(),
                mesh.disjointAreaEvidence(), true, mesh.completeBoundaryEvidence());
        rejects(() -> evolve(smallArea, plan(smallArea, Double.MIN_VALUE, parameters(), epochs, noFlux(), limits(100000, 1000))),
                "positive surveyed ice cannot disappear while constructing the initial finite inventory");
        rejects(() -> new Climate(0, 0, 0, 1, -Double.MAX_VALUE, Double.MAX_VALUE, 0, 1, "survey"),
                "overflowed snow/rain transition interval is not accepted as a physical phase split");
    }
    private static void postStepIncomingThickening() {
        Mesh template = mesh(0, 0);
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var a = new Node("a", 0, 0, 10000, 100, 0, .25, 0, 1, p);
        var b = new Node("b", 100, 0, 10000, 95, 0, .35, 0, 1, p);
        var port = BoundaryPort.noFlux("margin", "contract", b.endpoint(), new Endpoint("outside", 200, 0));
        Mesh mesh = new Mesh(template.context(), List.of(a, b), List.of(new Edge("ab", "a", "b", 100, 100)),
                Set.of("b"), List.of(port), "survey-areas", true, "all-exterior-ground-faces");
        var dynamics = new Parameters(0, 1e-16, 0);
        var cells = List.of(new Cell("a", 9, 1, dynamics, "ice-survey"), new Cell("b", 9.99, 1, dynamics, "ice-survey"));
        Plan plan = new Plan(new InitialConditions(mesh.fingerprint(), "ice-survey", cells), PHYSICS, noFlux(),
                List.of(epoch("single-final-step", .25, -5)), limits(100000, 1000));
        Result result = evolve(mesh, plan);
        check(result.unknownReason() == UnknownReason.SHALLOW_ICE_SUPPORT_EXCEEDED && result.acceptedSteps() == 0,
                "incoming final-step ice cannot silently thicken its receiver beyond supported shallow aspect");
        check(result.nodes().equals(result.initialNodes()) && result.transfers().isEmpty(), "rejected post-step support trial is atomic");
        check(result.history().size() == 1 && result.history().get(0).executedYears() == 0 && !result.history().get(0).complete(),
                "final single-step failure has no forged accepted time");
        Result replay = evolve(mesh, plan);
        check(replay.fingerprint().equals(result.fingerprint()) && replay.workConsumed() == result.workConsumed(),
                "post-step validation charges deterministic work on repeated atomic failures");
        balance(result);
    }
    private static Mesh mesh(double precipitation, double sediment) {
        var p = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var nodes = List.of(new Node("a", 0, 0, 10000, 100, sediment, .25, precipitation, 1, p),
                new Node("b", 100, 0, 10000, 95, sediment, .35, precipitation, 1, p),
                new Node("c", 200, 0, 10000, 90, sediment, .4, precipitation, 1, p));
        var port = BoundaryPort.noFlux("margin", "contract", nodes.get(2).endpoint(), new Endpoint("outside", 300, 0));
        return new Mesh(new Context("parent", "host-v1", "history", "contract", TallWorldSpec.scientificBareRock()), nodes,
                List.of(new Edge("ab", "a", "b", 100, 100), new Edge("bc", "b", "c", 100, 100)), Set.of("c"), List.of(port),
                "survey-v1:disjoint-metre-control-volumes-and-faces", true, "survey-v1:all-exterior-ground-faces-accounted");
    }
    private static Mesh meshWithExteriorBedDatum(double exteriorBedY) {
        Mesh mesh = mesh(0, 0);
        BoundaryPort port = mesh.ports().get(0);
        BoundaryPort measured = new BoundaryPort(port.id(), port.canonicalContractId(), port.supportEvidence(),
                port.inside(), port.outside(), port.mode(), exteriorBedY, 0, false, false, 0, 0, 0);
        return new Mesh(mesh.context(), mesh.nodes(), mesh.edges(), mesh.boundaryNodeIds(), List.of(measured),
                mesh.disjointAreaEvidence(), mesh.completeExteriorSupport(), mesh.completeBoundaryEvidence());
    }
    private static Parameters parameters() { return new Parameters(2.4e-24, 1e-17, .002); }
    private static List<IceBoundary> noFlux() { return List.of(IceBoundary.noFlux("margin", 100, "survey-v1:actual-ice-divide-closed-boundary")); }
    private static Epoch epoch(String id, double years, double temperature) {
        return new Epoch(id, years, new Climate(temperature, 100, 0, 1, 0, 2, 0, .8, "climate-survey-v1:" + id));
    }
    private static Limits limits(long work, int steps) { return new Limits(20, 20, steps, work, .25, 1e-8, .2, 1e-10); }
    private static Plan plan(Mesh mesh, double ice, Parameters p, List<Epoch> epochs, List<IceBoundary> boundaries, Limits limits) {
        var cells = new ArrayList<Cell>();
        for (Node n : mesh.nodes()) cells.add(new Cell(n.id(), ice, 1, p, "survey-v1:actual-ice-and-erodible-layer:" + n.id()));
        return new Plan(new InitialConditions(mesh.fingerprint(), "survey-v1", cells), PHYSICS, boundaries, epochs, limits);
    }
    private static void complete(Result result) { check(result.status() == Status.COMPLETE, result.detail()); result.requireComplete(); }
    private static void balance(Result r) {
        var ice = r.iceBalance(); var rock = r.solidBalance(); var water = r.waterEquivalentBalance();
        check(close(ice.residualIceCubicMetres(), 0), "ice mass closes");
        check(close(rock.residualCubicMetres(), 0), "rock/debris mass closes");
        check(close(water.precipitationResidualCubicMetres(), 0), "snow/rain water-equivalent phase split closes");
        double remaining = r.nodes().stream().mapToDouble(NodeState::remainingErodibleRockCubicMetres).sum();
        double initial = r.initialNodes().stream().mapToDouble(NodeState::remainingErodibleRockCubicMetres).sum();
        check(close(initial, remaining + rock.detachedRockCubicMetres()), "finite erodible layer is consumed, never reissued");
        double geometry = 0;
        for (NodeState before : r.initialNodes()) geometry += (before.bedrockYMetres() - r.node(before.id()).bedrockYMetres()) * before.areaSquareMetres();
        check(close(geometry, rock.detachedRockCubicMetres()), "detached rock ledger remains tied to actual bedrock geometry");
        for (NodeState n : r.nodes()) check(n.iceThicknessMetres() >= 0 && n.debrisSolidCubicMetres() >= 0 && n.remainingErodibleRockCubicMetres() >= 0, "actual physical inventories remain nonnegative");
    }
    private static boolean close(double a, double b) { return Math.abs(a - b) <= 1e-7 + 1e-10 * Math.max(Math.abs(a), Math.abs(b)); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException | UnsupportedOperationException exception) { checks++; return; }
        throw new AssertionError(message);
    }
}
