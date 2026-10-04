package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryPort;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Context;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Edge;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Endpoint;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseProcessChronology.Checkpoint;

/** Executed stock-carrying chronology tests, not native/game acceptance. */
public final class SparseProcessChronologyTest {
    private static int checks;
    private static final SparseGlacialHistory.Physics PHYSICS = new SparseGlacialHistory.Physics(917, 1000, 9.81, .3, .1,
            "grounded-isothermal-small-aspect-survey", "mixed-generated-debris-ablation-settlement-survey");
    public static void main(String[] args) throws Exception {
        glacierFluvialGlacierWithActualMeltwaterRelease();
        finiteSourcesAndErodibleSurveyNeverReset();
        liquidRainAndParkedWaterAreSpatial();
        bindingsIncompleteAndAtomicity();
        continuationRejectsUnrepresentableTransfers();
        exactStoredReleaseAvoidsRateRoundtrip();
        legacyOneWayResultCannotMintImplicitChronology();
        if (args.length == 1 && args[0].equals("--compare-baseline")) compareCompiledStandaloneBaseline();
        System.out.println("SPARSE_PROCESS_CHRONOLOGY_OK checks=" + checks);
    }

    private static void glacierFluvialGlacierWithActualMeltwaterRelease() {
        Mesh mesh = mesh(0, 0);
        var first = SparseGlacialHistory.evolve(mesh, glacierPlan(mesh, null, 5, 0, 0,
                List.of(glacierEpoch("advance", .5, -5), glacierEpoch("retreat", 1, 10)), limits(100000, 1000)));
        first.requireComplete(); Checkpoint iceFree = first.checkpoint(); balance(iceFree);
        check(iceFree.nodes().stream().allMatch(n -> n.iceCubicMetres() == 0 && n.iceDebrisSolidCubicMetres() == 0), "complete physical retreat is ice-free");
        check(first.solidBalance().detachedRockCubicMetres() > 0 && iceFree.node("b").sedimentSolidCubicMetres() > 0,
                "executed glacier actually transfers/deposits funded rock before fluvial process");
        check(close(iceFree.node("a").liquidWaterCubicMetres(), first.liquidWaterCubicMetres("a")), "checkpoint uses actual spatial meltwater, not historical runoff total");
        var plan = landscapePlan("meltwater-stream", .5, 0, limits(100000, 1000));
        var parked = SparseLandscapeEvolution.evolve(mesh, iceFree, iceFree.fingerprint(), plan);
        parked.requireComplete();
        check(parked.solidBalance().detachedBedrockCubicMetres() == 0, "default parked meltwater is not invented channel discharge");
        check(parked.nodes().stream().allMatch(n -> n.retainedRunoffCubicMetres() == iceFree.node(n.id()).liquidWaterCubicMetres()),
                "default process handoff preserves every parked liquid-water stock");
        var released = SparseLandscapeEvolution.evolve(mesh, iceFree, iceFree.fingerprint(), plan,
                new SparseLandscapeEvolution.ContinuationWaterRelease(Map.of("a", 10000.0), "measured-finite-meltwater-channel-release"));
        released.requireComplete(); Checkpoint fluvial = released.checkpoint(); balance(fluvial);
        check(released.solidBalance().detachedBedrockCubicMetres() > 0 && released.node("a").bedrockYMetres() < iceFree.node("a").bedrockYMetres(),
                "funded stored-water withdrawal drives actual stream incision with no new rain/inflow");
        check(close(released.continuationWaterBalance().releasedStoredCubicMetres(), 5000), "observed rate times actual accepted durations debits finite water");
        check(released.node("a").retainedRunoffCubicMetres() < iceFree.node("a").liquidWaterCubicMetres(), "donor's spatial meltwater is actually debited");
        check(close(fluvial.node("c").liquidWaterCubicMetres() - iceFree.node("c").liquidWaterCubicMetres(), 5000), "real downhill sink receives released liquid water");
        check(released.waterTransfers().stream().filter(t -> t.kind() == SparseLandscapeEvolution.WaterTransferKind.STORED_RELEASE)
                .mapToDouble(t -> t.waterCubicMetres()).sum() == 5000, "finite withdrawals have auditable accepted-step transfers");
        check(close(released.continuationWaterBalance().residualCubicMetres(), 0), "new stream-water ledger includes inherited storage without duplication");
        var last = SparseGlacialHistory.evolve(mesh, fluvial, glacierPlan(mesh, fluvial, 0, 0, 0,
                List.of(glacierEpoch("later-cold-dry", .5, -5)), limits(100000, 1000)));
        last.requireComplete(); Checkpoint finalState = last.checkpoint(); balance(finalState);
        check(finalState.stages().size() == 3 && finalState.stages().get(0).process() == SparseProcessChronology.Process.GLACIER
                && finalState.stages().get(1).process() == SparseProcessChronology.Process.LANDSCAPE
                && finalState.stages().get(2).process() == SparseProcessChronology.Process.GLACIER, "actual process order remains explicit");
        check(finalState.stages().get(1).sourceFingerprint().equals(iceFree.fingerprint())
                && finalState.stages().get(2).sourceFingerprint().equals(fluvial.fingerprint()), "each process starts from exact preceding receipt");
        check(last.iceBalance().initialIceCubicMetres() == 0 && last.iceBalance().finalIceCubicMetres() == 0, "restarting a dry glacier cannot remint original survey ice");
        for (var n : fluvial.nodes()) {
            var q = finalState.node(n.id());
            check(q.bedrockYMetres() == n.bedrockYMetres() && q.sedimentSolidCubicMetres() == n.sedimentSolidCubicMetres(), "later glacier inherits actual post-fluvial geometry and materials");
            check(q.liquidWaterCubicMetres() == n.liquidWaterCubicMetres() && q.mobileSolidCubicMetres() == n.mobileSolidCubicMetres(), "later glacier inherits liquid water and mobile solid exactly");
            check(q.remainingErodibleRockCubicMetres() == n.remainingErodibleRockCubicMetres(), "post-fluvial surveyed rock capacity is not reset");
        }
        check(first.checkpoint().fingerprint().equals(iceFree.fingerprint()), "downstream execution never mutates preceding receipt");
        check(finalState.totalWorkConsumed() == first.workConsumed() + released.workConsumed() + last.workConsumed()
                && finalState.totalAcceptedSteps() == first.acceptedSteps() + released.acceptedSteps() + last.acceptedSteps(),
                "chronology reports all executed process work and steps without hiding restarts");
        var oldRouteSurvey = new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions(released.fingerprint(), "attempted-new-survey",
                glacierPlan(mesh, fluvial, 0, 0, 0, List.of(glacierEpoch("old-overload", 1, -5)), limits(100000, 1000)).initialConditions().cells()),
                PHYSICS, glacierPlan(mesh, fluvial, 0, 0, 0, List.of(glacierEpoch("old-overload", 1, -5)), limits(100000, 1000)).boundaries(),
                List.of(glacierEpoch("old-overload", 1, -5)), limits(100000, 1000));
        rejects(() -> SparseGlacialHistory.evolve(mesh, released, plan, oldRouteSurvey), "legacy one-way overload cannot bypass established shared chronology survey/source constraints");
    }

    private static void finiteSourcesAndErodibleSurveyNeverReset() {
        Mesh mesh = mesh(0, 75);
        var first = SparseGlacialHistory.evolve(mesh, glacierPlan(mesh, null, 0, 100, 80,
                List.of(glacierEpoch("source-and-retreat", 1, 10)), limits(100000, 1000)));
        first.requireComplete(); Checkpoint cp1 = first.checkpoint(); balance(cp1);
        check(close(cp1.remainingIceSources().get("margin"), 20), "first glacier spends actual ice source only once");
        check(cp1.remainingSolidSources().get("margin") == 75, "glacier cannot spend unrelated solid boundary source");
        var next = SparseGlacialHistory.evolve(mesh, cp1, glacierPlan(mesh, cp1, 0, 100, 80,
                List.of(glacierEpoch("restart-consume-rest", 1, 10)), limits(100000, 1000)));
        next.requireComplete(); Checkpoint cp2 = next.checkpoint(); balance(cp2);
        check(close(next.iceBalance().suppliedIceCubicMetres(), 20) && cp2.remainingIceSources().get("margin") == 0,
                "glacier continuation inherits remaining source instead of replaying original100");
        var retreat = SparseGlacialHistory.evolve(mesh, cp2, glacierPlan(mesh, cp2, 0, 100, 80,
                List.of(glacierEpoch("full-ice-free", 1, 10)), limits(100000, 1000)));
        retreat.requireComplete(); Checkpoint iceFree = retreat.checkpoint();
        check(iceFree.nodes().stream().allMatch(n -> n.iceCubicMetres() == 0), "finite source eventually permits full retreat");
        var land = SparseLandscapeEvolution.evolve(mesh, iceFree, iceFree.fingerprint(), landscapePlan("solid-source-one", 1, 0, limits(100000, 1000)));
        land.requireComplete(); Checkpoint cp3 = land.checkpoint(); balance(cp3);
        check(close(land.solidBalance().suppliedSourceCubicMetres(), 20) && close(cp3.remainingSolidSources().get("margin"), 55), "fluvial process receives original unused solid source by canonical port");
        var land2 = SparseLandscapeEvolution.evolve(mesh, cp3, cp3.fingerprint(), landscapePlan("solid-source-two", 3, 0, limits(100000, 1000)));
        land2.requireComplete(); Checkpoint cp4 = land2.checkpoint(); balance(cp4);
        check(close(land2.solidBalance().suppliedSourceCubicMetres(), 55) && cp4.remainingSolidSources().get("margin") == 0,
                "landscape continuation cannot reset remaining source to75");
        var iceAgain = SparseGlacialHistory.evolve(mesh, cp4, glacierPlan(mesh, cp4, 0, 100, 80,
                List.of(glacierEpoch("spent-source", 1, -5)), limits(100000, 1000)));
        iceAgain.requireComplete(); balance(iceAgain.checkpoint());
        check(iceAgain.iceBalance().suppliedIceCubicMetres() == 0 && iceAgain.iceBalance().finalIceCubicMetres() == 0,
                "glacier→landscape→glacier cannot resurrect a consumed ice source");
        rejects(() -> SparseGlacialHistory.evolve(mesh, cp4, glacierPlan(mesh, cp4, 0, 101, 80,
                List.of(glacierEpoch("forge-source", 1, -5)), limits(100000, 1000))), "changed original ice-source inventory is rejected");
        var cells = new ArrayList<>(glacierPlan(mesh, cp4, 0, 100, 80, List.of(glacierEpoch("x", 1, -5)), limits(100000, 1000)).initialConditions().cells());
        var n = cells.get(0); cells.set(0, new SparseGlacialHistory.Cell(n.nodeId(), n.surveyedIceThicknessMetres(),
                n.surveyedErodibleBedrockThicknessMetres() + 1, n.parameters(), n.supportEvidence()));
        var seedPlan = glacierPlan(mesh, cp4, 0, 100, 80, List.of(glacierEpoch("x", 1, -5)), limits(100000, 1000));
        rejects(() -> SparseGlacialHistory.evolve(mesh, cp4, new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions(cp4.fingerprint(), "survey", cells),
                PHYSICS, seedPlan.boundaries(), seedPlan.epochs(), seedPlan.limits())), "established native erodible-rock survey cannot be reissued");
    }

    private static void liquidRainAndParkedWaterAreSpatial() {
        Mesh mesh = mesh(.2, 0);
        var first = SparseGlacialHistory.evolve(mesh, glacierPlan(mesh, null, 0, 0, 0,
                List.of(glacierEpoch("liquid-rain", 1, 10)), limits(100000, 1000)));
        first.requireComplete(); Checkpoint cp = first.checkpoint(); balance(cp);
        for (var n : cp.nodes()) check(close(n.liquidWaterCubicMetres(), 2000), "liquid rain is retained once in its supplied disjoint node area");
        check(close(first.liquidWaterBalance().residualCubicMetres(), 0) && first.liquidWaterBalance().initialCubicMetres() == 0,
                "liquid precipitation has an independent executed spatial storage ledger");
        var land = SparseLandscapeEvolution.evolve(mesh, cp, cp.fingerprint(), landscapePlan("no-new-rain", 1, 0, limits(100000, 1000)));
        land.requireComplete(); balance(land.checkpoint());
        check(land.waterBalance().outletExportCubicMetres() == 0 && land.waterBalance().rainfallCubicMetres() == 0, "inherited rain storage is not recredited as new precipitation or exported without release");
        check(close(land.continuationWaterBalance().initialStoredCubicMetres(), 6000)
                && close(land.continuationWaterBalance().finalStoredCubicMetres(), 6000), "parked liquid rain remains conserved through a no-op process");
        var drained = SparseLandscapeEvolution.evolve(mesh, cp, cp.fingerprint(), landscapePlan("finite-empty-donor", 1, 0, limits(100000, 1000)),
                new SparseLandscapeEvolution.ContinuationWaterRelease(Map.of("a", 1000000.0), "measured-bounded-release"));
        drained.requireComplete(); balance(drained.checkpoint());
        check(drained.continuationWaterBalance().releasedStoredCubicMetres() == 2000 && drained.node("a").retainedRunoffCubicMetres() == 0,
                "explicit high release rate cannot withdraw more than actual finite donor stock");
    }

    private static void bindingsIncompleteAndAtomicity() {
        Mesh mesh = mesh(0, 0);
        var glacial = SparseGlacialHistory.evolve(mesh, glacierPlan(mesh, null, 5, 0, 0,
                List.of(glacierEpoch("still-ice", .25, -5)), limits(100000, 1000)));
        glacial.requireComplete(); Checkpoint cp = glacial.checkpoint(); String saved = cp.fingerprint();
        var landPlan = landscapePlan("illegal-ice-free", .25, 0, limits(100000, 1000));
        rejects(() -> SparseLandscapeEvolution.evolve(mesh, cp, cp.fingerprint(), landPlan), "ice-free process refuses residual ice/carried debris instead of erasing them");
        rejects(() -> SparseLandscapeEvolution.evolve(mesh, cp, "stale", landPlan), "stale checkpoint fingerprint is rejected before mutation");
        var foreign = new Mesh(new Context("foreign", "host-v1", "history", "contract", TallWorldSpec.scientificBareRock()),
                mesh.nodes(), mesh.edges(), mesh.boundaryNodeIds(), mesh.ports(), mesh.disjointAreaEvidence(), true, mesh.completeBoundaryEvidence());
        rejects(() -> SparseGlacialHistory.evolve(foreign, cp, glacierPlan(foreign, cp, 0, 0, 0,
                List.of(glacierEpoch("foreign", 1, -5)), limits(100000, 1000))), "same-shaped inventory cannot cross parent context");
        var unsupported = SparseGlacialHistory.evolve(mesh, cp, glacierPlan(mesh, cp, 0, 0, 0,
                List.of(glacierEpoch("budget", 1, -5)), limits(1, 1000)));
        check(unsupported.status() == SparseGlacialHistory.Status.UNKNOWN && unsupported.acceptedSteps() == 0,
                "failed continuation is honest UNKNOWN");
        rejects(unsupported::checkpoint, "UNKNOWN glacier cannot mint a shared continuation receipt");
        check(cp.fingerprint().equals(saved) && cp.nodes().equals(glacial.checkpoint().nodes()), "failed glacier leaves preceding immutable checkpoint unchanged");
        var retreat = SparseGlacialHistory.evolve(mesh, cp, glacierPlan(mesh, cp, 0, 0, 0,
                List.of(glacierEpoch("retreat", 1, 10)), limits(100000, 1000)));
        retreat.requireComplete(); Checkpoint dry = retreat.checkpoint();
        var failedLand = SparseLandscapeEvolution.evolve(mesh, dry, dry.fingerprint(), landscapePlan("budget", 1, 0, limits(1, 1000)),
                new SparseLandscapeEvolution.ContinuationWaterRelease(Map.of("a", 1000.0), "finite-release"));
        check(failedLand.status() == SparseLandscapeEvolution.Status.UNKNOWN && failedLand.acceptedSteps() == 0,
                "failed finite-water trial cannot accept stock debits");
        rejects(failedLand::checkpoint, "UNKNOWN landscape cannot mint a shared receipt");
        check(failedLand.node("a").retainedRunoffCubicMetres() == dry.node("a").liquidWaterCubicMetres(), "failed landscape leaves spatial stock unchanged");
        rejects(() -> new SparseLandscapeEvolution.ContinuationWaterRelease(Map.of("a", 1.0), ""), "stored-water withdrawal needs explicit support evidence");
        rejects(() -> dry.remainingIceSources().clear(), "checkpoint inventory maps are immutable");
        rejects(() -> dry.nodes().clear(), "checkpoint spatial state is immutable");
    }

    private static void continuationRejectsUnrepresentableTransfers() {
        var p = new SparseLandscapeEvolution.Parameters(.001, 0, 0, 0);
        Mesh hugeSediment = modifiedMesh(1e20, 1e20, 0, Map.of(), p);
        var dry = SparseGlacialHistory.evolve(hugeSediment, glacierPlan(hugeSediment, null, 0, 0, 0,
                List.of(glacierEpoch("funded-large-sediment", 1, 10)), limits(100000, 1000)));
        dry.requireComplete(); Checkpoint cp = dry.checkpoint();
        var diffusion = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("tiny-diffusion", .25, 0,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(100000, 1000));
        var failedDiffusion = SparseLandscapeEvolution.evolve(hugeSediment, cp, cp.fingerprint(), diffusion);
        check(failedDiffusion.status() == SparseLandscapeEvolution.Status.UNKNOWN
                && failedDiffusion.unknownReason() == SparseLandscapeEvolution.UnknownReason.TIME_STEP_UNRESOLVED
                && failedDiffusion.acceptedSteps() == 0, "tiny diffusion cannot create a transfer that does not debit or credit large finite sediment stock");
        check(failedDiffusion.transfers().isEmpty() && failedDiffusion.sedimentSolidCubicMetres("a") == cp.node("a").sedimentSolidCubicMetres(),
                "unrepresentable diffusion trial is atomic");
        rejects(failedDiffusion::checkpoint, "unrepresentable diffusion cannot mint a continuation receipt");

        Mesh largeInflow = modifiedMesh(10000, 0, 1e16, Map.of("a", .2), new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
        var wet = SparseGlacialHistory.evolve(largeInflow, glacierPlan(largeInflow, null, 0, 0, 0,
                List.of(glacierEpoch("finite-small-stock", 1, 10)), limits(100000, 1000)));
        wet.requireComplete(); Checkpoint water = wet.checkpoint();
        var noErosion = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("small-release-large-flow", .25, 0,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), limits(100000, 1000));
        var failedFlow = SparseLandscapeEvolution.evolve(largeInflow, water, water.fingerprint(), noErosion,
                new SparseLandscapeEvolution.ContinuationWaterRelease(Map.of("a", 1.0), "finite-measured-water-release"));
        check(failedFlow.status() == SparseLandscapeEvolution.Status.UNKNOWN
                && failedFlow.unknownReason() == SparseLandscapeEvolution.UnknownReason.TIME_STEP_UNRESOLVED && failedFlow.acceptedSteps() == 0,
                "tiny routed finite-water discharge cannot disappear into much larger boundary inflow");
        check(failedFlow.waterTransfers().isEmpty() && failedFlow.node("a").retainedRunoffCubicMetres() == water.node("a").liquidWaterCubicMetres(),
                "unrepresentable routed flow cannot debit the preceding spatial water stock");
        rejects(failedFlow::checkpoint, "unrepresentable routed flow cannot mint a continuation receipt");
    }

    private static void exactStoredReleaseAvoidsRateRoundtrip() {
        double rain = 0;
        double seconds = .25 * SparseLandscapeEvolution.SECONDS_PER_YEAR;
        for (double candidate : new double[] { .01, .03, 1.23456789, Math.PI, .12345678912345678 }) {
            double volume = candidate * 10000;
            if (volume / seconds * seconds != volume) { rain = candidate; break; }
        }
        check(rain > 0, "fixture exercises an inexact volume-to-discharge-to-volume roundtrip");
        Mesh mesh = modifiedMesh(10000, 0, 0, Map.of("a", rain), new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
        var glacier = SparseGlacialHistory.evolve(mesh, glacierPlan(mesh, null, 0, 0, 0,
                List.of(glacierEpoch("native-liquid-stock", 1, 10)), limits(100000, 1000)));
        glacier.requireComplete(); Checkpoint before = glacier.checkpoint();
        double stock = before.node("a").liquidWaterCubicMetres();
        check(stock / seconds * seconds != stock, "executed native stock retains the non-roundtripping fixture value");
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("exact-finite-routing", .25, 0,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), limits(100000, 1000));
        var result = SparseLandscapeEvolution.evolve(mesh, before, before.fingerprint(), plan,
                new SparseLandscapeEvolution.ContinuationWaterRelease(Map.of("a", stock * 4), "complete-measured-finite-donor-release"));
        result.requireComplete();
        check(result.node("a").retainedRunoffCubicMetres() == 0 && result.node("c").retainedRunoffCubicMetres() == stock,
                "finite routing carries exact released cubic metres rather than reminting from rounded discharge");
        check(result.continuationWaterBalance().residualCubicMetres() == 0 && result.continuationWaterBalance().releasedStoredCubicMetres() == stock,
                "exact finite release and final storage close without a rate roundtrip residual");
        balance(result.checkpoint());
    }

    private static Mesh modifiedMesh(double area, double sediment, double inflow, Map<String, Double> rainfall,
                                     SparseLandscapeEvolution.Parameters parameters) {
        Mesh original = mesh(0, 0);
        var nodes = original.nodes().stream().map(n -> new Node(n.id(), n.xMetres(), n.zMetres(), area,
                n.bedrockYMetres(), sediment / (area * (1 - n.porosity())), n.porosity(), rainfall.getOrDefault(n.id(), 0.0), 1, parameters)).toList();
        var p = original.ports().get(0);
        var port = new BoundaryPort(p.id(), p.canonicalContractId(), p.supportEvidence(), p.inside(), p.outside(), p.mode(),
                p.externalSurfaceYMetres(), inflow, p.allowWaterExport(), p.allowSolidExport(), p.sourceSolidCubicMetres(),
                p.sourceDeliveryCubicMetresPerYear(), p.exportTransportConcentration());
        return new Mesh(original.context(), nodes, original.edges(), original.boundaryNodeIds(), List.of(port),
                original.disjointAreaEvidence(), original.completeExteriorSupport(), original.completeBoundaryEvidence());
    }

    private static void legacyOneWayResultCannotMintImplicitChronology() {
        Mesh mesh = mesh(0, 75);
        var landscapePlan = landscapePlan("first-solid-source", 1, 0, limits(100000, 1000));
        var landscape = SparseLandscapeEvolution.evolve(mesh, landscapePlan);
        landscape.requireComplete();
        var seedPlan = glacierPlan(mesh, null, 0, 0, 0, List.of(glacierEpoch("legacy-glacier", 1, -5)), limits(100000, 1000));
        var legacyPlan = new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions(landscape.fingerprint(),
                seedPlan.initialConditions().surveyEvidence(), seedPlan.initialConditions().cells()), seedPlan.physics(), seedPlan.boundaries(),
                seedPlan.epochs(), seedPlan.limits());
        var legacy = SparseGlacialHistory.evolve(mesh, landscape, landscapePlan, legacyPlan);
        legacy.requireComplete();
        rejects(legacy::checkpoint, "legacy one-way result cannot manufacture an omitted shared history prefix or replay initial source inventory");
        Checkpoint explicit = landscape.checkpoint();
        var shared = SparseGlacialHistory.evolve(mesh, explicit, glacierPlan(mesh, explicit, 0, 0, 0,
                seedPlan.epochs(), seedPlan.limits()));
        shared.requireComplete(); Checkpoint completed = shared.checkpoint(); balance(completed);
        check(completed.stages().size() == 2 && completed.remainingSolidSources().get("margin").equals(explicit.remainingSolidSources().get("margin")),
                "explicit completed landscape checkpoint supplies the complete prefix and actual remaining source inventory");
    }

    private static Mesh mesh(double rainfall, double solidSource) {
        var p = new SparseLandscapeEvolution.Parameters(0, 1000, 1000, 0);
        var nodes = List.of(new Node("a", 0, 0, 10000, 100, 0, .25, rainfall, 1, p),
                new Node("b", 100, 0, 10000, 95, 0, .35, rainfall, 1, p),
                new Node("c", 200, 0, 10000, 90, 0, .4, rainfall, 1, p));
        var port = new BoundaryPort("margin", "contract", "surveyed-finite-solid-port", nodes.get(2).endpoint(), new Endpoint("outside", 300, 0),
                SparseLandscapeEvolution.BoundaryMode.SUPPORTED, 90, 0, false, false, solidSource, solidSource == 0 ? 0 : 20, 0);
        return new Mesh(new Context("parent", "host-v1", "history", "contract", TallWorldSpec.scientificBareRock()), nodes,
                List.of(new Edge("ab", "a", "b", 100, 100), new Edge("bc", "b", "c", 100, 100)), Set.of("c"), List.of(port),
                "surveyed-disjoint-control-volumes", true, "surveyed-complete-boundary");
    }
    private static void compareCompiledStandaloneBaseline() throws Exception {
        var urls = new java.net.URL[] { java.nio.file.Path.of("build/classes/java/main").toUri().toURL(),
                java.nio.file.Path.of("build/classes/java/test").toUri().toURL() };
        try (var baseline = new java.net.URLClassLoader(urls, ClassLoader.getPlatformClassLoader())) {
            for (boolean glacier : List.of(false, true)) {
                String before = standaloneFingerprint(baseline, glacier);
                String after = standaloneFingerprint(SparseProcessChronologyTest.class.getClassLoader(), glacier);
                check(before.equals(after), "standalone v1 fingerprint matches pre-continuation compiled baseline: glacier=" + glacier);
            }
        }
    }
    private static String standaloneFingerprint(ClassLoader loader, boolean glacier) throws Exception {
        String root = "com.geolab.worldgen.natural.";
        Class<?> tests = loader.loadClass(root + (glacier ? "SparseGlacialHistoryTest" : "SparseLandscapeEvolutionTest"));
        Object mesh, plan;
        if (glacier) {
            var createMesh = tests.getDeclaredMethod("mesh", double.class, double.class); createMesh.setAccessible(true);
            mesh = createMesh.invoke(null, .2, 0);
            var parameters = tests.getDeclaredMethod("parameters"); parameters.setAccessible(true);
            var boundary = tests.getDeclaredMethod("noFlux"); boundary.setAccessible(true);
            var epoch = tests.getDeclaredMethod("epoch", String.class, double.class, double.class); epoch.setAccessible(true);
            var limits = tests.getDeclaredMethod("limits", long.class, int.class); limits.setAccessible(true);
            var createPlan = tests.getDeclaredMethod("plan", mesh.getClass(), double.class,
                    loader.loadClass(root + "SparseGlacialHistory$Parameters"), List.class, List.class,
                    loader.loadClass(root + "SparseLandscapeEvolution$Limits")); createPlan.setAccessible(true);
            plan = createPlan.invoke(null, mesh, 5.0, parameters.invoke(null), List.of(epoch.invoke(null, "cold", 4.0, -5.0)),
                    boundary.invoke(null), limits.invoke(null, 100000L, 1000));
        } else {
            var createMesh = tests.getDeclaredMethod("channel", double.class, double.class, double.class, double.class); createMesh.setAccessible(true);
            mesh = createMesh.invoke(null, 1.0, 100.0, 10.0, 0.0);
            var createPlan = tests.getDeclaredMethod("streamPlan", double.class, double.class); createPlan.setAccessible(true);
            plan = createPlan.invoke(null, 10.0, 1.0);
        }
        Class<?> solver = loader.loadClass(root + (glacier ? "SparseGlacialHistory" : "SparseLandscapeEvolution"));
        Object result = solver.getMethod("evolve", mesh.getClass(), plan.getClass()).invoke(null, mesh, plan);
        return (String) result.getClass().getMethod("fingerprint").invoke(result);
    }
    private static SparseGlacialHistory.Plan glacierPlan(Mesh mesh, Checkpoint previous, double seedIce, double originalIceSource,
                                                         double delivery, List<SparseGlacialHistory.Epoch> epochs, Limits limits) {
        var p = new SparseGlacialHistory.Parameters(2.4e-24, 1e-17, .002);
        var cells = new ArrayList<SparseGlacialHistory.Cell>();
        for (Node n : mesh.nodes()) {
            var q = previous == null ? null : previous.node(n.id());
            boolean established = previous != null && previous.glacialInventoryEstablished();
            cells.add(new SparseGlacialHistory.Cell(n.id(), established ? q.iceThicknessMetres() : seedIce,
                    established ? q.remainingErodibleThicknessMetres() : 1, p, "source-bound-native-ice-and-rock-survey"));
        }
        var boundaries = List.of(new SparseGlacialHistory.IceBoundary("margin", SparseGlacialHistory.IceBoundaryMode.SUPPORTED,
                "finite-pure-ice-source-no-export", 85, 100, originalIceSource, delivery, false));
        return new SparseGlacialHistory.Plan(new SparseGlacialHistory.InitialConditions(previous == null ? mesh.fingerprint() : previous.fingerprint(),
                "source-bound-survey", cells), PHYSICS, boundaries, epochs, limits);
    }
    private static SparseGlacialHistory.Epoch glacierEpoch(String id, double years, double temperature) {
        return new SparseGlacialHistory.Epoch(id, years, new SparseGlacialHistory.Climate(temperature, 100, 0, 1, 0, 2, 0, .8, "measured-climate"));
    }
    private static SparseLandscapeEvolution.Plan landscapePlan(String id, double years, double rain, Limits limits) {
        return new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch(id, years, rain,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), limits);
    }
    private static Limits limits(long work, int steps) { return new Limits(20, 20, steps, work, .25, 1e-8, .2, 1e-10); }
    private static void balance(Checkpoint cp) {
        check(close(cp.materialBalance().residualCubicMetres(), 0), "unified material and finite-source ledger closes across all processes");
        check(close(cp.waterBalance().residualCubicMetres(), 0), "unified liquid/ice/finite-source water-equivalent ledger closes across all processes");
        for (var n : cp.nodes()) check(n.sedimentSolidCubicMetres() >= 0 && n.mobileSolidCubicMetres() >= 0 && n.iceDebrisSolidCubicMetres() >= 0
                && n.liquidWaterCubicMetres() >= 0 && n.iceCubicMetres() >= 0 && n.remainingErodibleRockCubicMetres() >= 0, "checkpoint inventory is finite and nonnegative");
    }
    private static boolean close(double a, double b) { return Math.abs(a - b) <= 1e-7 + 1e-10 * Math.max(Math.abs(a), Math.abs(b)); }
    private static void check(boolean condition, String message) { checks++; if (!condition) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException exception) { checks++; return; }
        throw new AssertionError(message);
    }
}
