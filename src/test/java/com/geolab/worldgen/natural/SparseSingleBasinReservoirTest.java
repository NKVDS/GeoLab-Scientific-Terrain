package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Actual fresh landscape execution; no native terrain or calibrated lake claim. */
public final class SparseSingleBasinReservoirTest {
    private static final String A = "1/1", B = "2/1", S = "3/1", D = "4/1", O = "5/1";
    private static final double SOURCE_RATE = (512.0 / 3) * .25;
    private static final double RIM_RATE = (256.0 / 3) * .25;
    private static final SparseSingleBasinReservoir.Limits WATER_LIMITS = new SparseSingleBasinReservoir.Limits(64, 96, 1e-10);
    private static int checks;

    private SparseSingleBasinReservoirTest() { }

    public static void main(String[] args) {
        if (args.length > 0 && args[0].equals("--epsilon-port-mismatch")) {
            epsilonPortRouteMismatch();
            System.out.println("RESERVOIR_EPSILON_PORT_MISMATCH_REGRESSION_OK");
            return;
        }
        if (args.length > 0 && args[0].equals("--capture-membership-change")) {
            captureMembershipChangeRefusesAtomically();
            System.out.println("RESERVOIR_CAPTURE_MEMBERSHIP_REGRESSION_OK");
            return;
        }
        basinLocalRoutingIdentity();
        epsilonPortRouteMismatch();
        captureMembershipChangeRefusesAtomically();
        wetFillSpillAndControls();
        dryDualErodesWhilePartlyWetDualIsSuppressed();
        firstSpillNonlinearExposureOracle();
        timestepConvergence();
        constitutiveModelsSurviveFreshExecution();
        bindingAndBudgetRefusals();
        uniqueSteepestOutsideReceiver();
        downstreamUniqueSteepestRoute();
        capacityLossIsNotInventedRelease();
        linearCapacityKernelAnalyticalCases();
        linearCapacityDryWeatheringExportsOldStock();
        linearCapacityDryDisplacementThresholdAndConvergence();
        unrepresentableFiniteInputAndOverCapacityStockRefuse();
        System.out.println("SPARSE_SINGLE_BASIN_RESERVOIR_TEST_OK checks=" + checks
                + " integrated_landscape=true exact_pl_storage=true calibrated=false native_world=false");
    }

    private static void basinLocalRoutingIdentity() {
        var epochs = List.of(new SparseLandscapeEvolution.Epoch("finite-settlement-reroute", .2, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)));
        var p = new SparseLandscapeEvolution.Plan(epochs, limits(.1));
        var safe = routingSourceFixture(false);
        close(basinVolume(safe, 1002), basinVolume(fixture(.25, false, false), 1002), 0,
                "distant dry extension does not change exact basin storage support");
        var legacySafe = SparseLandscapeEvolution.evolve(safe.mesh(), p); legacySafe.requireComplete();
        check(receiver(safe.mesh(), legacySafe.history().get(0).before(), "-2/0").equals("-1/0")
                && receiver(safe.mesh(), legacySafe.nodes(), "-2/0").equals("-1.5/0.5"),
                "real finite settlement reroutes a distant dry corner between two dry branches");
        check(receiver(safe.mesh(), legacySafe.history().get(0).before(), "-1/0").equals("none")
                && receiver(safe.mesh(), legacySafe.nodes(), "-1/0").equals("none")
                && receiver(safe.mesh(), legacySafe.nodes(), "-1.5/0.5").equals("-1/0"),
                "both dry corner paths end at the same unforced outside sink and never enter basin or overflow route");
        close(legacySafe.node("-1/0").surfaceYMetres(), 1004, 1e-12,
                "finite boundary stock actually raises only the remote settlement node by one metre");
        check(legacySafe.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.DEPOSITION
                && t.toId().equals("-1/0") && t.solidCubicMetres() > 0), "positive real settlement drives the dry reroute");
        check(receiver(safe.mesh(), legacySafe.history().get(0).before(), "0/0").equals("0.5/0.5")
                && receiver(safe.mesh(), legacySafe.nodes(), "0/0").equals("0.5/0.5"),
                "western-to-basin interface retains the same A-entry route before and after distant settlement");
        assertSameProtectedContacts(safe, legacySafe.history().get(0).before(), legacySafe.nodes());
        var accepted = SparseLandscapeEvolution.evolveWithReservoir(safe.mesh(), p, bind(safe));
        accepted.requireComplete();
        check(accepted.acceptedSteps() == 2 && accepted.reservoirSteps().size() == 2,
                "unrelated dry reroute permits both real reservoir steps and committed water receipts");
        close(accepted.node("-1/0").surfaceYMetres(), legacySafe.node("-1/0").surfaceYMetres(), 0,
                "basin-local acceptance preserves the actual unrelated settlement");
        double expectedInput = SOURCE_RATE * .2;
        close(accepted.reservoirSteps().stream().mapToDouble(SparseLandscapeEvolution.ReservoirStep::inputCubicMetres).sum(),
                expectedInput, 1e-10, "unrelated dry reroute cannot alter finite first-contact rainfall capture");
        close(accepted.waterBalance().retainedRunoffCubicMetres(), expectedInput, 1e-10,
                "positive captured rainfall becomes actual finite reservoir stock");
        check(!accepted.waterTransfers().isEmpty(), "accepted dry reroute records actual finite water transfers");
        close(accepted.waterBalance().residualCubicMetres(), 0, 1e-10, "accepted basin-local reroute conserves water");
        close(accepted.solidBalance().residualCubicMetres(), 0, 1e-10, "accepted basin-local reroute conserves finite source solids");

        var affected = routingSourceFixture(true);
        var legacyAffected = SparseLandscapeEvolution.evolve(affected.mesh(), p); legacyAffected.requireComplete();
        check(receiver(affected.mesh(), legacyAffected.history().get(0).before(), "4/0").equals("5/0")
                && receiver(affected.mesh(), legacyAffected.history().get(0).before(), "5/0").equals(O)
                && receiver(affected.mesh(), legacyAffected.nodes(), "4/0").equals(D),
                "controlled positive-rain node changes its first overflow contact from O to D after settlement");
        check(node(affected, "4/0").rainfallMetresPerYear() > 0,
                "protected first-contact change carries actual runoff, not only a dry routing label");
        var refused = SparseLandscapeEvolution.evolveWithReservoir(affected.mesh(), p, bind(affected));
        check(refused.status() == SparseLandscapeEvolution.Status.UNKNOWN
                && refused.unknownReason() == SparseLandscapeEvolution.UnknownReason.MATERIAL_SUPPORT_UNKNOWN,
                "changed first overflow contact still refuses authoritative coupled execution");
        check(refused.acceptedSteps() == 0 && refused.transfers().isEmpty() && refused.reservoirSteps().isEmpty()
                && refused.waterTransfers().isEmpty(), "affected uncommitted material trial cannot leak source, sediment or water receipts");
        close(refused.node("5/0").surfaceYMetres(), 1000.5, 0, "affected refused trial rolls back actual settlement geometry");
        close(refused.waterBalance().rainfallCubicMetres(), 0, 0, "affected refused trial credits no rainfall");
        close(refused.waterBalance().retainedRunoffCubicMetres(), 0, 0, "affected refused trial mints no reservoir stock");
        close(refused.remainingSolidSources().get("p/5/0"), node(affected, "5/0").areaSquareMetres() * .75, 0,
                "affected refused trial preserves its entire original finite boundary solid source");
    }

    private static void epsilonPortRouteMismatch() {
        var base = fixture(.25, false, false);
        var ports = new ArrayList<>(base.mesh().ports());
        var out = new SparseLandscapeEvolution.Endpoint("epsilon-outlet", Math.nextUp(80.0), 16);
        ports.add(new SparseLandscapeEvolution.BoundaryPort("epsilon-outlet-port", "wet-lab-boundary",
                "Positive but sub-survey-tolerance aperture used only to distinguish exact routing identity",
                node(base, O).endpoint(), out, SparseLandscapeEvolution.BoundaryMode.SUPPORTED,
                Math.nextDown(node(base, O).surfaceYMetres()), 0, true, false, 0, 0, 0));
        var mesh = new SparseLandscapeEvolution.Mesh(base.mesh().context(), base.mesh().nodes(), base.mesh().edges(),
                base.mesh().boundaryNodeIds(), ports, base.mesh().disjointAreaEvidence(), true,
                base.mesh().completeBoundaryEvidence(), base.mesh().routingOnlyEdges());
        double epsilonDistance = Math.hypot(out.xMetres() - node(base, O).xMetres(), out.zMetres() - node(base, O).zMetres());
        check(epsilonDistance > 0 && epsilonDistance < 1e-12,
                "epsilon supported terminal aperture has positive representable length");
        double epsilonDrop = node(base, O).surfaceYMetres() - Math.nextDown(node(base, O).surfaceYMetres());
        check(epsilonDrop > 0 && epsilonDrop < 1e-12 && epsilonDrop / epsilonDistance > 1.0 / 16,
                "sub-survey-height-tolerance port has a larger raw positive-drop slope than the ordinary terminal outlet");
        var f = new Fixture(mesh, base.triangles());
        var configuration = bind(f);
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("epsilon-terminal-route", .1, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(.1));
        var result = SparseLandscapeEvolution.evolveWithReservoir(f.mesh(), plan, configuration);
        check(result.status() == SparseLandscapeEvolution.Status.UNKNOWN
                && result.unknownReason() == SparseLandscapeEvolution.UnknownReason.MATERIAL_SUPPORT_UNKNOWN,
                "actual epsilon port choice must refuse when the surveyed route chose the ordinary supported outlet");
        check(result.acceptedSteps() == 0 && result.transfers().isEmpty() && result.reservoirSteps().isEmpty()
                && result.waterTransfers().isEmpty(), "unmatched terminal port cannot commit any finite material or water receipt");
        close(result.waterBalance().rainfallCubicMetres(), 0, 0, "terminal route refusal credits no unaccepted rain");
        close(result.waterBalance().retainedRunoffCubicMetres(), 0, 0, "terminal route refusal creates no stock");
    }

    private static void captureMembershipChangeRefusesAtomically() {
        var base = fixture(.25, false, false, -2);
        String source = "-1/0", rainfall = "-2/0";
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : base.mesh().nodes()) {
            double bedrock = n.id().equals(source) ? 1003
                    : n.id().equals("-1.5/0.5") ? 1004.5
                    : n.id().equals("-1/1") ? 1003.5
                    : n.id().equals("0/1") ? 1002.5 : n.bedrockYMetres();
            nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), bedrock,
                    n.sedimentBulkThicknessMetres(), n.porosity(), n.id().equals(rainfall) ? .25 : n.rainfallMetresPerYear(),
                    n.runoffFraction(), n.parameters()));
        }
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        double stock = node(base, source).areaSquareMetres() * .75;
        for (var port : base.mesh().ports()) {
            if (!port.inside().nodeId().equals(source)) { ports.add(port); continue; }
            var distantOutside = new SparseLandscapeEvolution.Endpoint("finite-source-outside", -16, -160);
            ports.add(new SparseLandscapeEvolution.BoundaryPort(port.id(), port.canonicalContractId(),
                    "Finite sediment source with a long surveyed, low-gradient water aperture", port.inside(), distantOutside,
                    SparseLandscapeEvolution.BoundaryMode.SUPPORTED, 1002.9, 0, true, false, stock, stock / .1, 0));
        }
        var mesh = new SparseLandscapeEvolution.Mesh(base.mesh().context(), nodes, base.mesh().edges(), base.mesh().boundaryNodeIds(),
                ports, base.mesh().disjointAreaEvidence(), true, base.mesh().completeBoundaryEvidence(), base.mesh().routingOnlyEdges());
        var f = new Fixture(mesh, base.triangles());
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("finite-catchment-changing-settlement", .1, 1,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(.1));
        var legacy = SparseLandscapeEvolution.evolve(f.mesh(), plan); legacy.requireComplete();
        check(receiver(f.mesh(), legacy.history().get(0).before(), rainfall).equals(source)
                && receiver(f.mesh(), legacy.history().get(0).before(), source).equals("port:p/-1/0"),
                "before settlement positive rain takes the unrelated supported source outlet");
        check(receiver(f.mesh(), legacy.nodes(), rainfall).equals("-1.5/0.5")
                && receiver(f.mesh(), legacy.nodes(), "-1.5/0.5").equals("-1/1")
                && receiver(f.mesh(), legacy.nodes(), "-1/1").equals("0/1")
                && receiver(f.mesh(), legacy.nodes(), "0/1").equals(A),
                "after settlement the changed positive-rain first contact joins the declared A/B basin");
        close(legacy.node(source).surfaceYMetres(), 1004, 1e-12,
                "actual finite imported sediment makes the one-metre settlement that changes capture");
        check(legacy.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.DEPOSITION
                && t.toId().equals(source) && t.solidCubicMetres() > 0), "real imported material drives the catchment transition");
        var result = SparseLandscapeEvolution.evolveWithReservoir(f.mesh(), plan, bind(f));
        check(result.status() == SparseLandscapeEvolution.Status.UNKNOWN
                && result.unknownReason() == SparseLandscapeEvolution.UnknownReason.MATERIAL_SUPPORT_UNKNOWN,
                "changed rainfall capture membership remains unsupported");
        check(result.acceptedSteps() == 0 && result.transfers().isEmpty() && result.reservoirSteps().isEmpty()
                && result.waterTransfers().isEmpty(), "changed catchment trial commits neither material nor reservoir receipts");
        close(result.node(source).surfaceYMetres(), 1003, 0, "rejected capture transition restores the pre-settlement boundary elevation");
        close(result.waterBalance().rainfallCubicMetres(), 0, 0, "rejected capture transition credits no rain");
        close(result.remainingSolidSources().get("p/-1/0"), stock, 0,
                "rejected capture transition preserves the full finite import source");
    }

    private static Fixture routingSourceFixture(boolean affected) {
        var base = fixture(.25, false, false, affected ? 0 : -2);
        String source = affected ? "5/0" : "-1/0";
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : base.mesh().nodes()) {
            double bedrock = n.id().equals(source) ? (affected ? 1000.5 : 1003)
                    : !affected && n.id().equals("-1.5/0.5") ? 1004.5
                    : !affected && n.id().equals("0/0") ? 1009 : n.bedrockYMetres();
            nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(),
                    bedrock, n.sedimentBulkThicknessMetres(), n.porosity(), affected && n.id().equals("4/0") ? .25 : n.rainfallMetresPerYear(),
                    n.runoffFraction(), n.parameters()));
        }
        var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        double stock = node(base, source).areaSquareMetres() * .75;
        for (var port : base.mesh().ports()) {
            if (port.inside().nodeId().equals(source))
                ports.add(new SparseLandscapeEvolution.BoundaryPort(port.id(), port.canonicalContractId(),
                        "Independent finite dry boundary sediment inventory; no external water or export", port.inside(), port.outside(),
                        SparseLandscapeEvolution.BoundaryMode.SUPPORTED, affected ? 1000.5 : 1003, 0, false, false, stock, stock / .1, 0));
            else ports.add(port);
        }
        var mesh = new SparseLandscapeEvolution.Mesh(base.mesh().context(), nodes, base.mesh().edges(), base.mesh().boundaryNodeIds(),
                ports, base.mesh().disjointAreaEvidence(), true, base.mesh().completeBoundaryEvidence(), base.mesh().routingOnlyEdges());
        return new Fixture(mesh, base.triangles());
    }

    private static String receiver(SparseLandscapeEvolution.Mesh mesh, List<SparseLandscapeEvolution.NodeState> states, String from) {
        var here = at(states, from); double maximum = 0; String receiver = "none";
        var distances = new TreeMap<String, Double>();
        for (var edge : mesh.edges()) {
            if (edge.a().equals(from)) distances.put(edge.b(), edge.distanceMetres());
            if (edge.b().equals(from)) distances.put(edge.a(), edge.distanceMetres());
        }
        for (var edge : mesh.routingOnlyEdges()) {
            if (edge.a().equals(from)) distances.put(edge.b(), edge.distanceMetres());
            if (edge.b().equals(from)) distances.put(edge.a(), edge.distanceMetres());
        }
        for (var entry : distances.entrySet()) {
            double slope = (here.surfaceYMetres() - at(states, entry.getKey()).surfaceYMetres()) / entry.getValue();
            if (slope > maximum + 1e-12) { maximum = slope; receiver = entry.getKey(); }
        }
        var hereNode = mesh.nodes().stream().filter(n -> n.id().equals(from)).findFirst().orElseThrow();
        for (var port : mesh.ports()) if (port.inside().nodeId().equals(from)
                && port.mode() == SparseLandscapeEvolution.BoundaryMode.SUPPORTED && port.allowWaterExport()) {
            double distance = Math.hypot(port.outside().xMetres() - hereNode.xMetres(), port.outside().zMetres() - hereNode.zMetres());
            double slope = (here.surfaceYMetres() - port.externalSurfaceYMetres()) / distance;
            if (slope > maximum + 1e-12) { maximum = slope; receiver = "port:" + port.id(); }
        }
        return receiver;
    }

    private static void assertSameProtectedContacts(Fixture f, List<SparseLandscapeEvolution.NodeState> before,
                                                    List<SparseLandscapeEvolution.NodeState> after) {
        var configuration = bind(f);
        var first = configuration.survey(before, ignored -> { });
        var last = configuration.survey(after, ignored -> { });
        var protectedBefore = new TreeMap<String, String>();
        var protectedAfter = new TreeMap<String, String>();
        boolean[] basinBefore = first.basinNodes(), basinAfter = last.basinNodes();
        boolean[] routeBefore = first.receiverRouteNodes(), routeAfter = last.receiverRouteNodes();
        for (int i = 0; i < f.mesh().nodes().size(); i++) {
            String id = f.mesh().nodes().get(i).id();
            check(basinBefore[i] == basinAfter[i] && routeBefore[i] == routeAfter[i],
                    "dry reroute preserves surveyed basin and overflow-route membership at every node: " + id);
            if (basinBefore[i]) { protectedBefore.put(id, "basin:" + id); protectedAfter.put(id, "basin:" + id); }
            if (routeBefore[i]) { protectedBefore.put(id, "overflow:" + id); protectedAfter.put(id, "overflow:" + id); }
            if (basinBefore[i] || routeBefore[i] || id.equals(S))
                check(receiver(f.mesh(), before, id).equals(receiver(f.mesh(), after, id)),
                        "dry reroute preserves exact protected natural target at every basin/sill/overflow node: " + id);
        }
        for (var n : f.mesh().nodes()) {
            String oldTarget = receiver(f.mesh(), before, n.id()), newTarget = receiver(f.mesh(), after, n.id());
            String oldContact = firstProtectedContact(f.mesh(), before, n.id(), protectedBefore);
            String newContact = firstProtectedContact(f.mesh(), after, n.id(), protectedAfter);
            if (!oldTarget.equals(newTarget))
                System.out.println("DRY_REROUTE_NODE id=" + n.id() + " before_target=" + oldTarget + " after_target=" + newTarget
                        + " before_contact=" + oldContact + " after_contact=" + newContact);
            check(oldContact.equals(newContact), "all-node exact first basin-entry/overflow contacts survive unrelated rerouting: "
                    + n.id() + " " + oldContact + " -> " + newContact);
        }
    }

    private static String firstProtectedContact(SparseLandscapeEvolution.Mesh mesh,
                                                List<SparseLandscapeEvolution.NodeState> states, String start,
                                                TreeMap<String, String> protectedNodes) {
        String at = start; var seen = new TreeSet<String>();
        while (seen.add(at)) {
            if (protectedNodes.containsKey(at)) return protectedNodes.get(at);
            String next = receiver(mesh, states, at);
            if (next.equals("none") || next.startsWith("port:")) return "unrelated";
            at = next;
        }
        throw new AssertionError("Independent contact oracle found a routing cycle from " + start);
    }

    private static void wetFillSpillAndControls() {
        var f = fixture(.25, false, false);
        close(node(f, A).areaSquareMetres(), 512.0 / 3, 1e-12, "eight 64 m2 fan triangles determine rain-source dual area");
        close(basinVolume(f, 1001.5), 57.41156462585034, 1e-9, "fan refinement preserves the independently clipped partial-fill volume");
        close(basinVolume(f, 1002), 129.95918367346937, 1e-9, "fan refinement preserves the independently clipped sill capacity");
        double fillYears = basinVolume(f, 1001.5) / SOURCE_RATE;
        var plan = plan(fillYears, .25, 4);
        var legacy = SparseLandscapeEvolution.evolve(f.mesh(), plan); legacy.requireComplete();
        var result = run(f, plan); var repeat = run(f, plan);
        check(result.fingerprint().equals(repeat.fingerprint()), "same coupled input executes deterministically");
        check(result.reservoirModel().isPresent(), "fresh result retains bound reservoir identity");
        var filled = result.history().get(0).after();
        close(at(filled, A).bedrockYMetres(), 1001, 1e-12, "fill epoch does not manufacture shoulder incision");
        close(at(filled, B).bedrockYMetres(), 1000, 1e-12, "fill epoch does not manufacture a basin");
        close(result.node(A).bedrockYMetres(), 1001, 1e-12,
                "positive-Q sloping shoulder remains stream-protected throughout submerged erosive epoch");
        check(node(f, A).surfaceYMetres() > node(f, B).surfaceYMetres()
                && node(f, A).rainfallMetresPerYear() > 0 && node(f, A).parameters().streamErodibility() > 0,
                "suppression is not the trivial zero-gradient, zero-rain or zero-erodibility case");
        check(result.node(D).bedrockYMetres() < node(f, D).bedrockYMetres() - 1e-7,
                "finite spill causes actual downstream bedrock incision");
        check(result.node(O).bedrockYMetres() < node(f, O).bedrockYMetres() - 1e-7,
                "spill reaches the real exterior receiver and incises its approach");
        check(result.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT
                && t.fromId().equals(D) && t.solidCubicMetres() > 0), "downstream incision funds actual detached stock");
        check(result.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT
                && t.fromId().equals(D) && t.toId().equals(O) && t.solidCubicMetres() > 0), "funded solid follows the actual downstream channel");
        check(result.solidBalance().exportedCubicMetres() > 0, "some newly detached channel material exits through the real port");
        close(result.solidBalance().residualCubicMetres(), 0, 1e-8, "coupled solid budget closes");
        close(result.waterBalance().rainfallCubicMetres(), SOURCE_RATE * (fillYears + 4), 1e-8, "accepted steps credit rainfall exactly once");
        close(result.waterBalance().residualCubicMetres(), 0, 1e-8, "coupled finite water budget closes");
        check(result.waterBalance().outletExportCubicMetres() > 0, "post-fill surplus really crosses the exterior port");
        close(legacy.node(D).bedrockYMetres(), node(f, D).bedrockYMetres(), 1e-12, "disabled reservoir cannot resurrect trapped water downstream");
        close(legacy.node(O).bedrockYMetres(), node(f, O).bedrockYMetres(), 1e-12, "disabled reservoir gives no fictitious outlet flow");
        check(legacy.node(A).bedrockYMetres() < result.node(A).bedrockYMetres() - 1e-7,
                "same-climate legacy shoulder cuts without the wet mask");
        check(legacy.node(B).retainedRunoffCubicMetres() > 0, "legacy control actually parks rain in the interior sink");
        var legacyAgain = SparseLandscapeEvolution.evolve(f.mesh(), plan); legacyAgain.requireComplete();
        check(legacy.fingerprint().equals(legacyAgain.fingerprint()), "opting into coupling does not mutate the legacy fixture fingerprint");
        var dry = fixture(0, false, false); var noRain = run(dry, plan);
        close(noRain.waterBalance().rainfallCubicMetres(), 0, 1e-12, "dry control has no input");
        close(noRain.waterBalance().outletExportCubicMetres(), 0, 1e-12, "dry control has no spill");
        close(noRain.solidBalance().detachedBedrockCubicMetres(), 0, 1e-12, "dry control has no stream incision");
        assertReservoirHistory(result, fillYears, basinVolume(f, 1002));
    }

    private static void timestepConvergence() {
        var f = fixture(.25, false, false); double fillYears = basinVolume(f, 1001.5) / SOURCE_RATE;
        var coarse = run(f, plan(fillYears, .25, 4));
        var medium = run(f, plan(fillYears, .125, 4));
        var fine = run(f, plan(fillYears, .0625, 4));
        double a = coarse.node(D).bedrockYMetres(), b = medium.node(D).bedrockYMetres(), c = fine.node(D).bedrockYMetres();
        double ab = Math.abs(a - b), bc = Math.abs(b - c);
        check(ab > 1e-11 && bc < ab * .8,
                "downstream incision converges under timestep halving: coarse-medium=" + ab + " medium-fine=" + bc);
        for (var r : List.of(coarse, medium, fine)) {
            close(r.waterBalance().rainfallCubicMetres(), SOURCE_RATE * (fillYears + 4), 1e-8, "refinement cannot duplicate forcing");
            close(r.waterBalance().residualCubicMetres(), 0, 1e-8, "each refinement conserves water");
            close(r.solidBalance().residualCubicMetres(), 0, 1e-8, "each refinement conserves solids");
            check(r.node(D).bedrockYMetres() < 1001, "each refinement retains a genuine downstream signal");
        }
        System.out.println("SINGLE_BASIN_CONVERGENCE coarse_y=" + a + " medium_y=" + b + " fine_y=" + c
                + " coarse_medium=" + ab + " medium_fine=" + bc);
    }

    private static void dryDualErodesWhilePartlyWetDualIsSuppressed() {
        String rim = "2/0";
        var base = fixture(.25, false, false); var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : base.mesh().nodes()) {
            boolean extraRain = n.id().equals(rim) || n.id().equals(S);
            nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(),
                    n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(), extraRain ? .25 : n.rainfallMetresPerYear(),
                    n.runoffFraction(), extraRain ? new SparseLandscapeEvolution.Parameters(0, 10, .1, 0) : n.parameters()));
        }
        var mesh = new SparseLandscapeEvolution.Mesh(base.mesh().context(), nodes, base.mesh().edges(), base.mesh().boundaryNodeIds(),
                base.mesh().ports(), base.mesh().disjointAreaEvidence(), true, base.mesh().completeBoundaryEvidence(), base.mesh().routingOnlyEdges());
        var f = new Fixture(mesh, base.triangles());
        double head = 1001.5;
        close(basinDualWater(f, rim, head), 0, 1e-12, "high-rim barycentric dual is truly dry despite its partly wet incident triangle");
        check(incidentBasinTriangleWater(f, rim, head) > 1e-6,
                "high-rim dry-dual control would be wrongly suppressed by any-wet-incident-triangle masking");
        check(basinDualWater(f, S, head) > 1e-6 && node(f, S).surfaceYMetres() > head,
                "sill vertex is dry but its barycentric dual has positive wet support and must be conservatively suppressed");
        close(node(f, rim).areaSquareMetres(), 256.0 / 3, 1e-12,
                "four 64 m2 fan triangles determine the boundary-rim dual area");
        close(node(f, rim).areaSquareMetres() * node(f, rim).rainfallMetresPerYear(), RIM_RATE, 1e-12,
                "dry-rim independent rain follows its actual finite dual area");
        double inputRate = nodes.stream().mapToDouble(n -> n.areaSquareMetres() * n.rainfallMetresPerYear() * n.runoffFraction()).sum();
        close(inputRate, 2 * SOURCE_RATE + RIM_RATE, 1e-12, "three actual rain sources fund the lake rather than an assumed drainage area");
        var p = plan(basinVolume(f, head) / inputRate, .01, .01);
        var coupled = run(f, p); var legacy = SparseLandscapeEvolution.evolve(f.mesh(), p); legacy.requireComplete();
        var acceptedWetStep = coupled.reservoirSteps().stream().filter(s -> s.epochId().equals("actual-wet-stream-epoch")).toList();
        check(acceptedWetStep.size() == 1, "one bounded erosive step isolates dry versus partly wet dual exposure");
        check(!acceptedWetStep.get(0).wetNodeIds().contains(rim) && acceptedWetStep.get(0).wetNodeIds().contains(S),
                "accepted-step wet mask distinguishes genuinely dry dual from dry-vertex partly wet dual");
        check(coupled.node(rim).bedrockYMetres() < node(f, rim).bedrockYMetres() - 1e-7,
                "positive-K genuinely dry high-rim dual retains real stream erosion");
        double expectedRimDepth = 10 * Math.sqrt(RIM_RATE / SparseLandscapeEvolution.SECONDS_PER_YEAR) * .5 * .01;
        close(node(f, rim).bedrockYMetres() - coupled.node(rim).bedrockYMetres(), expectedRimDepth, 1e-9,
                "dry-dual erosion retains its own actual discharge and gradient, not lake-average flow");
        close(coupled.node(rim).bedrockYMetres(), legacy.node(rim).bedrockYMetres(), 1e-12,
                "wet masking leaves genuinely dry neighbour erosion identical to the uncoupled one-step control");
        check(coupled.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT
                && t.fromId().equals(rim) && t.toId().equals(B) && t.solidCubicMetres() > 0),
                "dry high-rim detachment still funds real transport into the basin");
        close(coupled.node(S).bedrockYMetres(), node(f, S).bedrockYMetres(), 1e-12,
                "positive-K partly wet sill dual is suppressed even though its representative vertex is above water");
        check(legacy.node(S).bedrockYMetres() < node(f, S).bedrockYMetres() - 1e-7,
                "partly wet dual suppression is not explained by zero rain, zero erodibility or zero downhill slope");
        close(coupled.waterBalance().rainfallCubicMetres(), inputRate * (basinVolume(f, head) / inputRate + .01),
                1e-8, "dry-neighbour regression accounts every finite water input exactly once");
        close(coupled.waterBalance().outletExportCubicMetres(), 0, 1e-12, "bounded partial fill has no downstream spill");
        close(coupled.waterBalance().residualCubicMetres(), 0, 1e-8, "dry/wet dual distinction preserves water closure");
        close(coupled.solidBalance().residualCubicMetres(), 0, 1e-8, "dry/wet dual distinction preserves funded solid closure");
    }

    private static void firstSpillNonlinearExposureOracle() {
        var f = fixture(.25, false, false);
        double initial = basinVolume(f, 1001.5), capacity = basinVolume(f, 1002);
        double remainingFillYears = (capacity - initial) / SOURCE_RATE;
        double erosionYears = 1.75;
        check(remainingFillYears > 1.5 && remainingFillYears < erosionYears,
                "the final erosive step actually contains both fill and spill subintervals");
        var result = run(f, plan(initial / SOURCE_RATE, .25, erosionYears));
        double spillingYears = erosionYears - remainingFillYears;
        double expectedDepth = 10 * Math.sqrt(SOURCE_RATE / SparseLandscapeEvolution.SECONDS_PER_YEAR) * (1.0 / 16) * spillingYears;
        close(1001 - result.node(D).bedrockYMetres(), expectedDepth, 1e-9,
                "first spill integrates sqrt(actual post-fill discharge) over only its true exposure interval");
        double wrongMeanDepth = 10 * Math.sqrt((SOURCE_RATE / SparseLandscapeEvolution.SECONDS_PER_YEAR) * spillingYears / .25)
                * (1.0 / 16) * .25;
        check(Math.abs(expectedDepth - wrongMeanDepth) > 1e-6,
                "oracle distinguishes nonlinear event exposure from applying sqrt(interval-mean Q) for the whole step");
        var beforeSpill = result.reservoirSteps().stream().filter(s -> s.epochId().equals("actual-wet-stream-epoch")
                && s.spillCubicMetres() == 0).toList();
        check(beforeSpill.size() == 6, "six complete erosive intervals fill with zero downstream exposure before first spill");
        var erosive = result.history().get(1).after();
        close(at(erosive, D).bedrockYMetres(), result.node(D).bedrockYMetres(), 1e-12,
                "subsequent dry hold adds no stream erosion to the event-exposure oracle");
    }

    private static void constitutiveModelsSurviveFreshExecution() {
        var f = fixture(.25, false, false); var parameters = new TreeMap<String, SparseRegolithProduction.Parameters>();
        for (var n : f.mesh().nodes()) parameters.put(n.id(), new SparseRegolithProduction.Parameters(n.id().equals("0/1") ? .0001 : 0, .2));
        var regolith = new SparseRegolithProduction(f.mesh(), parameters, "Bounded mechanical source on outer high ground; uncalibrated fixture");
        var talus = new SparseTalusRelaxation(f.mesh(), .7, 1e-9, 128, "Explicit dry high-threshold laboratory sediment relaxation");
        var failure = new SparseDryBedrockSlopeFailure(f.mesh(), SparseDryBedrockSlopeFailure.Parameters.highStrengthControl(),
                "Explicit strong laboratory bedrock; no failure expected on this low-relief mesh");
        var p = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("fresh-partial-fill-with-models", .1, 1,
                Set.of(SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION, SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION,
                        SparseLandscapeEvolution.Process.TALUS_RELAXATION, SparseLandscapeEvolution.Process.BEDROCK_SLOPE_FAILURE))), limits(.025));
        var r = SparseLandscapeEvolution.evolveWithRegolithTalusDryFailureAndReservoir(f.mesh(), p, regolith, talus, failure, bind(f));
        r.requireComplete();
        check(r.regolithModel().orElseThrow().fingerprint().equals(regolith.fingerprint()), "fresh reservoir execution preserves regolith constitutive identity");
        check(r.talusModel().orElseThrow().fingerprint().equals(talus.fingerprint()), "fresh reservoir execution preserves talus constitutive identity");
        check(r.dryBedrockFailureModel().orElseThrow().fingerprint().equals(failure.fingerprint()), "fresh reservoir execution preserves failure constitutive identity");
        check(r.reservoirModel().isPresent(), "fourth constitutive identity is retained alongside existing three");
        check(r.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.REGOLITH_PRODUCTION
                && t.solidCubicMetres() > 0), "model-preservation smoke executes a positive bounded source");
        close(r.waterBalance().rainfallCubicMetres(), SOURCE_RATE * .1, 1e-8, "partial-fill model smoke conserves actual rainfall");
        close(r.waterBalance().outletExportCubicMetres(), 0, 1e-12, "partial fill never invents capacity-displacement spill");
    }

    private static void bindingAndBudgetRefusals() {
        var f = fixture(.25, false, false);
        refusedNomination(f, A, D, "lower interior shoulder cannot replace the actual first saddle");
        refusedNomination(f, S, B, "basin minimum is not a downstream spill recipient");
        var backwater = fixture(.25, true, false);
        refusedNomination(backwater, S, D, "receiver above the sill cannot authorize downhill spill");
        rejects(() -> SparseSingleBasinReservoir.Configuration.bind(f.mesh(), f.triangles(), B, S, D, "Too small triangle admission",
                new SparseSingleBasinReservoir.Limits(1, 96, 1e-10)), "fixed geometry budget refuses before execution");
        var missing = fixture(.25, false, true);
        try {
            var configuration = bind(missing);
            var r = SparseLandscapeEvolution.evolveWithReservoir(missing.mesh(), plan(.1, .25, 1), configuration);
            check(r.status() == SparseLandscapeEvolution.Status.UNKNOWN, "unknown exterior support cannot complete a coupled history");
            rejects(r::requireComplete, "unknown exterior history has no authoritative complete result");
        } catch (IllegalArgumentException | IllegalStateException expected) {
            checks++;
        }
        var low = new SparseLandscapeEvolution.Plan(plan(.1, .25, 1).epochs(),
                new SparseLandscapeEvolution.Limits(64, 256, 2_000, 1, .25, 1e-8, .2, 1e-9));
        var refused = SparseLandscapeEvolution.evolveWithReservoir(f.mesh(), low, bind(f));
        check(refused.status() == SparseLandscapeEvolution.Status.UNKNOWN, "finite execution work refusal is UNKNOWN");
        rejects(refused::requireComplete, "budget exhaustion cannot publish a complete history");
    }

    private static void uniqueSteepestOutsideReceiver() {
        String alternative = "3.5/1.5";
        var base = fixture(.25, false, false);
        check(base.triangles().stream().anyMatch(t -> {
            var vertices = List.of(t.a(), t.b(), t.c());
            return vertices.contains(S) && vertices.contains(alternative) && vertices.contains(D);
        }), "alternative outside receiver shares an actual admitted triangle with sill and nominated receiver");
        check(!base.mesh().boundaryNodeIds().contains(alternative), "alternative is surveyed interior terrain, not a new exterior water source");
        double receiverSlope = (node(base, S).surfaceYMetres() - node(base, D).surfaceYMetres()) / 16;
        double alternativeDistance = Math.hypot(node(base, S).xMetres() - node(base, alternative).xMetres(),
                node(base, S).zMetres() - node(base, alternative).zMetres());
        close(alternativeDistance, 8 * Math.sqrt(2), 1e-12, "alternative slope uses its actual shorter diagonal distance");

        var shallower = withBedrock(base, alternative, 1001.7);
        double shallowerSlope = (node(shallower, S).surfaceYMetres() - node(shallower, alternative).surfaceYMetres()) / alternativeDistance;
        check(shallowerSlope > 0 && receiverSlope > shallowerSlope + 1e-12,
                "two strictly lower outside neighbours leave D the unique steepest receiver");
        close(basinVolume(shallower, 1002), basinVolume(base, 1002), 0,
                "outside-only height change leaves the A/B lower-star pool and exact capacity unchanged");
        double fillYears = basinVolume(shallower, 1001.5) / SOURCE_RATE;
        var result = run(shallower, plan(fillYears, .25, 2));
        check(result.reservoirSteps().stream().anyMatch(s -> s.spillCubicMetres() > 0),
                "multiple-outside-neighbour admission executes actual finite spill, not bind only");
        check(result.reservoirSteps().stream().allMatch(s -> s.receivingNodeId().equals(D)),
                "every accepted receipt uses the unique steepest nominated receiver");
        check(result.node(D).bedrockYMetres() < 1001 - 1e-7
                && result.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT
                        && t.fromId().equals(D) && t.solidCubicMetres() > 0),
                "admitted multiple-neighbour spill funds actual downstream erosion");
        check(result.waterBalance().outletExportCubicMetres() > 1e-6,
                "admitted multiple-neighbour spill reaches the already surveyed real outlet");
        close(result.waterBalance().rainfallCubicMetres(), SOURCE_RATE * (fillYears + 2), 1e-8,
                "multiple-neighbour execution credits the unchanged finite rainfall once");
        close(result.waterBalance().residualCubicMetres(), 0, 1e-8, "multiple-neighbour execution conserves water");
        close(result.solidBalance().residualCubicMetres(), 0, 1e-8, "multiple-neighbour execution conserves solids");
        assertReservoirHistory(result, fillYears, basinVolume(shallower, 1002));

        String secondAlternative = "3.5/0.5";
        var slowerTie = withBedrock(shallower, secondAlternative, 1001.7);
        double secondDistance = Math.hypot(node(slowerTie, S).xMetres() - node(slowerTie, secondAlternative).xMetres(),
                node(slowerTie, S).zMetres() - node(slowerTie, secondAlternative).zMetres());
        double secondSlope = (node(slowerTie, S).surfaceYMetres() - node(slowerTie, secondAlternative).surfaceYMetres()) / secondDistance;
        close(secondSlope, shallowerSlope, 1e-12, "two slower outside receivers have equal positive slopes");
        check(secondSlope > 0 && receiverSlope > secondSlope + 1e-12,
                "equal nonmaximal slopes leave D globally uniquely steepest");
        for (String slower : List.of(secondAlternative, alternative))
            check(slowerTie.mesh().edges().stream().anyMatch(e -> Set.of(e.a(), e.b()).equals(Set.of(S, slower))),
                    "each tied slower receiver is an actual physical neighbour examined before routing-only D");
        check(slowerTie.mesh().routingOnlyEdges().stream().anyMatch(e -> Set.of(e.a(), e.b()).equals(Set.of(S, D))),
                "unique steeper D occurs after both slower physical neighbours in the route inventory");
        close(basinVolume(slowerTie, 1002), basinVolume(base, 1002), 0,
                "both lower outside fan centres preserve the actual A/B storage pool");
        var slowerTieResult = run(slowerTie, plan(fillYears, .25, 2));
        check(slowerTieResult.reservoirSteps().stream().anyMatch(s -> s.spillCubicMetres() > 0),
                "nonmaximal outside slope ties permit bounded actual coupled spill");
        check(slowerTieResult.node(D).bedrockYMetres() < 1001 - 1e-7
                && slowerTieResult.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT
                        && t.fromId().equals(D) && t.solidCubicMetres() > 0),
                "globally unique D receives spill and funds real erosion despite earlier slower ties");
        check(slowerTieResult.waterBalance().outletExportCubicMetres() > 1e-6,
                "nonmaximal-tie spill reaches the real supported outlet");
        close(slowerTieResult.waterBalance().rainfallCubicMetres(), SOURCE_RATE * (fillYears + 2), 1e-8,
                "nonmaximal-tie history credits finite rain exactly once");
        close(slowerTieResult.waterBalance().residualCubicMetres(), 0, 1e-8, "nonmaximal-tie history conserves water");
        close(slowerTieResult.solidBalance().residualCubicMetres(), 0, 1e-8, "nonmaximal-tie history conserves solids");
        assertReservoirHistory(slowerTieResult, fillYears, basinVolume(slowerTie, 1002));

        var steeper = withBedrock(base, alternative, 1000.5);
        double steeperSlope = (node(steeper, S).surfaceYMetres() - node(steeper, alternative).surfaceYMetres()) / alternativeDistance;
        check(steeperSlope > receiverSlope + 1e-12, "wrong nomination has an actual strictly steeper outside neighbour");
        rejects(() -> bind(steeper), "D nomination must refuse when the other outside receiver is steeper");

        var tied = withBedrock(base, alternative, 1002 - Math.sqrt(.5));
        double tiedSlope = (node(tied, S).surfaceYMetres() - node(tied, alternative).surfaceYMetres()) / alternativeDistance;
        check(tiedSlope > 0 && Math.abs(tiedSlope - receiverSlope) <= 1e-12,
                "tie fixture has equal positive steepest slopes within the routing equality threshold");
        rejects(() -> bind(tied), "equal-steepest outside receivers cannot authorize a unique spill route");
    }

    private static void downstreamUniqueSteepestRoute() {
        String south = "4.5/0.5", north = "4.5/1.5";
        var base = fixture(.25, false, false);
        var slowerTie = withBedrock(withBedrock(base, south, 1000.7), north, 1000.7);
        double outletSlope = (node(slowerTie, D).surfaceYMetres() - node(slowerTie, O).surfaceYMetres()) / 16;
        double centreDistance = Math.hypot(node(slowerTie, D).xMetres() - node(slowerTie, south).xMetres(),
                node(slowerTie, D).zMetres() - node(slowerTie, south).zMetres());
        close(centreDistance, 8 * Math.sqrt(2), 1e-12, "downstream alternative uses its actual diagonal distance");
        double southSlope = (node(slowerTie, D).surfaceYMetres() - node(slowerTie, south).surfaceYMetres()) / centreDistance;
        double northDistance = Math.hypot(node(slowerTie, D).xMetres() - node(slowerTie, north).xMetres(),
                node(slowerTie, D).zMetres() - node(slowerTie, north).zMetres());
        double northSlope = (node(slowerTie, D).surfaceYMetres() - node(slowerTie, north).surfaceYMetres()) / northDistance;
        close(southSlope, northSlope, 1e-12, "downstream physical neighbours have equal positive slopes");
        check(southSlope > 0 && outletSlope > southSlope + 1e-12,
                "downstream tie is strictly nonmaximal because O is uniquely steeper");
        for (String slower : List.of(south, north))
            check(slowerTie.mesh().edges().stream().anyMatch(e -> Set.of(e.a(), e.b()).equals(Set.of(D, slower))),
                    "both downstream slower alternatives are physical neighbours preceding routing-only O");
        check(slowerTie.mesh().routingOnlyEdges().stream().anyMatch(e -> Set.of(e.a(), e.b()).equals(Set.of(D, O))),
                "unique steeper O is examined after the tied physical downstream alternatives");
        close(basinVolume(slowerTie, 1002), basinVolume(base, 1002), 0,
                "downstream-only height changes preserve the exact A/B storage pool");
        double fillYears = basinVolume(slowerTie, 1001.5) / SOURCE_RATE;
        var result = run(slowerTie, plan(fillYears, .25, 2));
        check(result.reservoirSteps().stream().anyMatch(s -> s.spillCubicMetres() > 0),
                "nonmaximal downstream ties admit an actual finite coupled spill history");
        check(result.node(D).bedrockYMetres() < 1001 - 1e-7
                && result.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT
                        && t.fromId().equals(D) && t.solidCubicMetres() > 0),
                "admitted downstream route funds real receiver incision");
        check(result.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT
                && t.fromId().equals(D) && t.toId().equals(O) && t.solidCubicMetres() > 0),
                "funded downstream material follows unique steepest O despite earlier slower ties");
        check(result.waterBalance().outletExportCubicMetres() > 1e-6,
                "downstream nonmaximal-tie spill crosses the actual supported outlet");
        close(result.waterBalance().rainfallCubicMetres(), SOURCE_RATE * (fillYears + 2), 1e-8,
                "downstream nonmaximal-tie execution credits actual rainfall once");
        close(result.waterBalance().residualCubicMetres(), 0, 1e-8, "downstream nonmaximal-tie execution conserves water");
        close(result.solidBalance().residualCubicMetres(), 0, 1e-8, "downstream nonmaximal-tie execution conserves solids");
        assertReservoirHistory(result, fillYears, basinVolume(slowerTie, 1002));

        double tiedHeight = 1001 - Math.sqrt(.5);
        var maximalTie = withBedrock(withBedrock(base, south, tiedHeight), north, tiedHeight);
        double tiedSouthSlope = (node(maximalTie, D).surfaceYMetres() - node(maximalTie, south).surfaceYMetres()) / centreDistance;
        double tiedNorthSlope = (node(maximalTie, D).surfaceYMetres() - node(maximalTie, north).surfaceYMetres()) / northDistance;
        check(tiedSouthSlope > 0 && Math.abs(tiedSouthSlope - outletSlope) <= 1e-12
                && Math.abs(tiedNorthSlope - outletSlope) <= 1e-12,
                "true downstream maximal tie places both physical alternatives at O's positive slope");
        rejects(() -> bind(maximalTie), "a true maximal downstream route tie cannot authorize unique export");
    }

    private static void assertReservoirHistory(SparseLandscapeEvolution.Result r, double fillYears, double capacity) {
        check(r.reservoirSteps().size() == r.acceptedSteps(), "one reservoir receipt per accepted physical step, never per rejected trial");
        double prior = 0, input = 0, spill = 0, elapsedFill = 0;
        boolean crossing = false, sawFill = false, sawDry = false;
        for (var step : r.reservoirSteps()) {
            close(step.priorStoredCubicMetres(), prior, 1e-8, "accepted reservoir records form one conserved stock chain");
            close(step.priorStoredCubicMetres() + step.inputCubicMetres(), step.storedCubicMetres() + step.spillCubicMetres(),
                    1e-8, "every accepted reservoir exchange closes finite mass");
            check(!step.geometryFingerprint().isBlank() && step.receivingNodeId().equals(D), "each step binds actual surveyed bed and downstream receiver");
            input += step.inputCubicMetres(); spill += step.spillCubicMetres(); prior = step.storedCubicMetres();
            if (step.epochId().equals("finite-fill-without-incision")) {
                close(step.spillCubicMetres(), 0, 1e-12, "partial initial fill cannot spill");
                elapsedFill += step.intervalYears(); sawFill = true;
                if (Math.abs(elapsedFill - fillYears) < 1e-9) {
                    close(step.headYMetres(), 1001.5, 2e-8, "finite rainfall independently inverts to 1001.5 m, not an imposed head");
                    check(step.wetNodeIds().contains(A), "erosive epoch begins with the real sloping shoulder wet");
                }
            }
            if (step.fillYears() > 0 && step.spillingYears() > 0 && step.spillCubicMetres() > 0) crossing = true;
            if (step.epochId().equals("dry-finite-hold")) {
                close(step.inputCubicMetres(), 0, 1e-12, "dry hold has no new captured water");
                close(step.spillCubicMetres(), 0, 1e-12, "dry hold cannot export old stock repeatedly"); sawDry = true;
            }
        }
        check(sawFill && sawDry && crossing, "history proves partial fill, a split fill/spill interval and dry hold");
        close(input, r.waterBalance().rainfallCubicMetres(), 1e-8, "accepted reservoir input equals actual rainfall once");
        close(spill, r.waterBalance().outletExportCubicMetres(), 1e-8, "in this single-route fixture every actual spill reaches the port");
        close(prior, capacity, 2e-8, "final finite stock equals independently integrated unchanged basin capacity");
        close(prior, r.waterBalance().retainedRunoffCubicMetres(), 1e-8, "continuous lake and landscape storage are one stock");
    }

    private static void capacityLossIsNotInventedRelease() {
        var f = fixture(0, false, false); var configuration = bind(f);
        var dry = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("dry-bed-control", .1, 0,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(.025));
        var original = SparseLandscapeEvolution.evolve(f.mesh(), dry); original.requireComplete();
        var first = configuration.survey(original.nodes(), ignored -> { });
        var parameters = new TreeMap<String, SparseRegolithProduction.Parameters>();
        for (var n : f.mesh().nodes()) parameters.put(n.id(), new SparseRegolithProduction.Parameters(n.id().equals(B) ? .01 : 0, .2));
        var regolith = new SparseRegolithProduction(f.mesh(), parameters, "Positive bounded dry basin-floor weathering for capacity-loss refusal");
        var weatherPlan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("actual-dry-weathered-bed", .1, 0,
                Set.of(SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION))), limits(.025));
        var weathered = SparseLandscapeEvolution.evolveWithRegolith(f.mesh(), weatherPlan, regolith); weathered.requireComplete();
        check(weathered.node(B).surfaceYMetres() > original.node(B).surfaceYMetres(), "actual finite weathering expands cover and raises the basin floor");
        var reduced = configuration.survey(weathered.nodes(), ignored -> { });
        check(reduced.capacityCubicMetres() < first.capacityCubicMetres() - 1e-8, "actual executed geometry reduces finite storage capacity");
        rejects(() -> configuration.advance(reduced, first.capacityCubicMetres(), 0, .1, ignored -> { }),
                "old stock above changed capacity requires unsupported displacement physics, not automatic spill");
    }

    private static void unrepresentableFiniteInputAndOverCapacityStockRefuse() {
        var f = fixture(0, false, false); var configuration = bind(f);
        var dry = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("dry-numerical-refusal-bed", .1, 0,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(.025));
        var executed = SparseLandscapeEvolution.evolve(f.mesh(), dry); executed.requireComplete();
        var survey = configuration.survey(executed.nodes(), ignored -> { });
        double tinyYears = Double.MIN_VALUE;
        double positiveSeconds = tinyYears * SparseLandscapeEvolution.SECONDS_PER_YEAR;
        check(positiveSeconds > 0 && Double.MIN_VALUE * positiveSeconds == 0,
                "underflow fixture has positive finite rate/time but unrepresentable positive delivered volume");
        rejects(() -> configuration.advance(survey, 0, Double.MIN_VALUE, tinyYears, ignored -> { }),
                "positive finite inflow cannot silently disappear when its delivered volume underflows");
        double prior = survey.capacityCubicMetres() * .5;
        double positiveInput = Double.MIN_VALUE * SparseLandscapeEvolution.SECONDS_PER_YEAR;
        check(positiveInput > 0 && prior + positiveInput == prior,
                "roundoff fixture has representable positive input but no representable increase in current stock");
        rejects(() -> configuration.advance(survey, prior, Double.MIN_VALUE, 1, ignored -> { }),
                "positive delivered stock cannot be accepted when candidate storage equals prior storage");
        double justAbove = Math.nextUp(survey.capacityCubicMetres());
        check(justAbove > survey.capacityCubicMetres()
                && justAbove - survey.capacityCubicMetres() < 1e-10 * Math.max(1, survey.capacityCubicMetres()),
                "one-ULP excess is real stock even though it lies inside the head-inversion volume tolerance");
        rejects(() -> configuration.advance(survey, justAbove, 0, .1, ignored -> { }),
                "one-ULP over-capacity prior stock must refuse rather than tolerance-clamp away water");
        var held = configuration.advance(survey, prior, 0, .1, ignored -> { });
        close(held.storedCubicMetres(), prior, 0, "failed numerical advances do not mutate the surveyed finite stock");
        close(held.spillCubicMetres(), 0, 0, "valid no-input hold remains usable after numerical refusals");
    }

    private static void linearCapacityKernelAnalyticalCases() {
        var f = fixture(0, false, false);
        var dry = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("linear-kernel-original", .1, 0,
                Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(.025));
        var original = SparseLandscapeEvolution.evolve(f.mesh(), dry); original.requireComplete();
        var weatherPlan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("linear-kernel-weathered", .1, 0,
                Set.of(SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION))), limits(.025));
        var weathered = SparseLandscapeEvolution.evolveWithRegolith(f.mesh(), weatherPlan, basinFloorRegolith(f));
        weathered.requireComplete();
        var configuration = bind(f).withLinearCapacityEvolution();
        var first = configuration.survey(original.nodes(), ignored -> { });
        var reduced = configuration.survey(weathered.nodes(), ignored -> { });
        double high = basinVolumeAtStates(f, original.nodes(), 1002);
        double low = basinVolumeAtStates(f, weathered.nodes(), 1002);
        double loss = high - low;
        check(loss > 1e-8 && loss < 1, "executed bounded regolith produces a resolved sub-cubic-metre capacity change");
        close(first.capacityCubicMetres(), high, 1e-11, "initial capacity independently integrates executed PL triangles");
        close(reduced.capacityCubicMetres(), low, 1e-11, "final capacity independently integrates weathered PL triangles");
        double seconds = SparseLandscapeEvolution.SECONDS_PER_YEAR;
        var fullShrink = configuration.advanceLinearCapacity(first, reduced, high, 0, 1, ignored -> { });
        assertLinearPreview(fullShrink, high, 0, high, low, low, loss, 0, 1);
        close(fullShrink.headYMetres(), 1002, 0, "full shrinking reservoir ends at its surveyed sill");
        var interiorShrink = configuration.advanceLinearCapacity(first, reduced, high - loss * .5, 0, 1, ignored -> { });
        assertLinearPreview(interiorShrink, high - loss * .5, 0, high, low, low, loss * .5, .5, .5);
        double rainRate = loss * .5 / seconds;
        double rain = rainRate * seconds;
        double stock = high - loss * .75;
        double contact = (high - stock) / (rain + loss);
        var rainyShrink = configuration.advanceLinearCapacity(first, reduced, stock, rainRate, 1, ignored -> { });
        assertLinearPreview(rainyShrink, stock, rain, high, low, low, stock + rain - low, contact, 1 - contact);
        check(rainyShrink.spillCubicMetres() > rainyShrink.inputCubicMetres(),
                "concurrent shrink and rain export both new input and displaced old stock");
        var endpoint = configuration.advanceLinearCapacity(first, reduced, low, 0, 1, ignored -> { });
        assertLinearPreview(endpoint, low, 0, high, low, low, 0, 1, 0);
        close(endpoint.headYMetres(), 1002, 1e-8, "endpoint-only capacity contact reaches sill without positive spill duration");

        var dryGrowth = configuration.advanceLinearCapacity(reduced, first, low * .5, 0, 1, ignored -> { });
        assertLinearPreview(dryGrowth, low * .5, 0, low, high, low * .5, 0, 1, 0);
        close(basinVolumeAtStates(f, original.nodes(), dryGrowth.headYMetres()), low * .5, 2e-8,
                "growth inverts the actual final geometry while preserving no-rain stock");
        var fullGrowth = configuration.advanceLinearCapacity(reduced, first, low, 0, 1, ignored -> { });
        assertLinearPreview(fullGrowth, low, 0, low, high, low, 0, 1, 0);
        check(fullGrowth.headYMetres() < 1002, "initially full growing reservoir becomes unsaturated without exporting old stock");
        var slowRefill = configuration.advanceLinearCapacity(reduced, first, low, rainRate, 1, ignored -> { });
        assertLinearPreview(slowRefill, low, rain, low, high, low + rain, 0, 1, 0);
        double fastRate = 2 * loss / seconds;
        double fastRain = fastRate * seconds;
        double growthStock = low - loss * .5;
        double growthContact = (low - growthStock) / (fastRain - loss);
        var fastRefill = configuration.advanceLinearCapacity(reduced, first, growthStock, fastRate, 1, ignored -> { });
        assertLinearPreview(fastRefill, growthStock, fastRain, low, high, high,
                growthStock + fastRain - high, growthContact, 1 - growthContact);

        var fixed = bind(f);
        var fixedSurvey = fixed.survey(original.nodes(), ignored -> { });
        check(!fixed.fingerprint().equals(configuration.fingerprint())
                && !fixedSurvey.geometryFingerprint().equals(first.geometryFingerprint()),
                "opted scalar capacity mode has a distinct constitutive and surveyed identity");
        double[][] controls = {{0, high * .25 / seconds}, {high * .5, high / seconds}, {high, high / seconds}, {high * .5, 0}};
        for (var control : controls) {
            var legacy = fixed.advance(fixedSurvey, control[0], control[1], 1, ignored -> { });
            var moving = configuration.advanceLinearCapacity(first, first, control[0], control[1], 1, ignored -> { });
            check(!legacy.geometryFingerprint().equals(moving.geometryFingerprint()),
                    "physically equal fixed and opted previews retain distinct configuration identities");
            assertSamePhysicalPreview(legacy, moving, "unchanged capacity exactly preserves legacy forcing and storage");
        }
        rejects(() -> configuration.advanceLinearCapacity(first, reduced, Math.nextUp(first.capacityCubicMetres()), 0, 1, ignored -> { }),
                "moving capacity strictly refuses one-ULP initial overcapacity even while shrinking");
        rejects(() -> configuration.advanceLinearCapacity(reduced, first, Math.nextUp(reduced.capacityCubicMetres()), 0, 1, ignored -> { }),
                "later growth cannot excuse one-ULP initial overcapacity");
        var foreign = bind(f).withLinearCapacityEvolution().survey(original.nodes(), ignored -> { });
        rejects(() -> configuration.advanceLinearCapacity(foreign, reduced, low, 0, 1, ignored -> { }),
                "linear initial survey must belong to this exact configuration");
        rejects(() -> configuration.advanceLinearCapacity(first, foreign, low, 0, 1, ignored -> { }),
                "linear final survey must belong to this exact configuration");
        var changedNodes = new ArrayList<SparseLandscapeEvolution.NodeState>();
        for (var n : original.nodes()) changedNodes.add(new SparseLandscapeEvolution.NodeState(n.id(), n.xMetres(), n.zMetres(),
                n.areaSquareMetres(), n.bedrockYMetres() + (n.id().equals(A) ? 2 : 0), n.sedimentBulkThicknessMetres(),
                n.porosity(), n.mobileSolidCubicMetres(), n.retainedRunoffCubicMetres()));
        rejects(() -> {
            var changed = configuration.survey(changedNodes, ignored -> { });
            configuration.advanceLinearCapacity(first, changed, low, 0, 1, ignored -> { });
        }, "linear approximation cannot authorize changed basin support");
        var beforeFailure = configuration.advanceLinearCapacity(first, reduced, stock, rainRate, 1, ignored -> { });
        rejects(() -> configuration.advanceLinearCapacity(first, reduced, stock, rainRate, 1,
                ignored -> { throw new IllegalStateException("deliberate finite work interruption"); }),
                "interrupted moving-capacity preview fails before committing anything");
        assertSamePreview(beforeFailure, configuration.advanceLinearCapacity(first, reduced, stock, rainRate, 1, ignored -> { }),
                "failed previews leave both surveys and subsequent forcing immutable");
        close(first.capacityCubicMetres(), high, 1e-11, "failed preview preserves initial surveyed capacity");
        close(reduced.capacityCubicMetres(), low, 1e-11, "failed preview preserves final surveyed capacity");
    }

    private static void linearCapacityDryWeatheringExportsOldStock() {
        var f = fixture(.25, false, false);
        double capacity = basinVolume(f, 1002);
        double fillYears = capacity / SOURCE_RATE + .1;
        var r = runLinearDryWeathering(f, .025, .1);
        check(r.status() == SparseLandscapeEvolution.Status.COMPLETE, "opted linear capacity completes real fill followed by dry floor production");
        r.requireComplete();
        check(r.reservoirSteps().size() == r.acceptedSteps(), "moving capacity commits exactly one water receipt per accepted material step");
        double prior = 0, input = 0, spill = 0, drySpill = 0, dryInitial = Double.NaN;
        for (var step : r.reservoirSteps()) {
            close(step.priorStoredCubicMetres(), prior, 1e-9, "linear integrated receipts preserve one continuous stock chain");
            close(step.priorStoredCubicMetres() + step.inputCubicMetres(), step.storedCubicMetres() + step.spillCubicMetres(),
                    1e-9, "linear integrated receipts conserve old stock plus real rainfall");
            if (step.epochId().equals("linear-dry-floor-production")) {
                if (Double.isNaN(dryInitial)) dryInitial = prior;
                close(step.inputCubicMetres(), 0, 0, "capacity-displacement epoch receives exactly zero rain");
                drySpill += step.spillCubicMetres();
            }
            prior = step.storedCubicMetres(); input += step.inputCubicMetres(); spill += step.spillCubicMetres();
        }
        close(dryInitial, capacity, 2e-8, "actual prior rainfall fills the initial surveyed reservoir before dry production");
        check(drySpill > 1e-8, "dry capacity reduction exports positive old-water stock without any new rain");
        check(r.transfers().stream().anyMatch(t -> t.epochId().equals("linear-dry-floor-production")
                && t.kind() == SparseLandscapeEvolution.TransferKind.BEDROCK_DETACHMENT && t.fromId().equals(D)
                && t.solidCubicMetres() > 0), "displaced old water produces actual downstream dry-epoch bedrock incision");
        double finalCapacity = basinVolumeAtStates(f, r.nodes(), 1002);
        check(finalCapacity < capacity - 1e-8 && r.node(B).surfaceYMetres() > node(f, B).surfaceYMetres(),
                "real finite regolith expansion raises the bed and independently reduces its capacity");
        close(prior, finalCapacity, 2e-8, "dry shrink ends at independently integrated final capacity");
        close(drySpill, dryInitial - finalCapacity, 2e-8, "dry exported old stock equals actual geometric capacity loss");
        close(input, SOURCE_RATE * fillYears, 1e-8, "replayed material trials cannot duplicate captured rainfall");
        close(input, r.waterBalance().rainfallCubicMetres(), 1e-8, "accepted input and rainfall ledger agree");
        close(spill, r.waterBalance().outletExportCubicMetres(), 1e-8, "every wet and dry spill reaches the actual supported outlet");
        close(r.waterTransfers().stream().filter(t -> t.kind() == SparseLandscapeEvolution.WaterTransferKind.RESERVOIR_SPILL)
                .mapToDouble(SparseLandscapeEvolution.WaterTransfer::waterCubicMetres).sum(), spill, 1e-8,
                "finite water-transfer ledger records the complete old-stock displacement");
        close(prior, r.waterBalance().retainedRunoffCubicMetres(), 1e-8, "final lake stock and landscape retained stock remain identical");
        close(r.waterBalance().residualCubicMetres(), 0, 1e-8, "integrated moving capacity conserves finite water");
        close(r.solidBalance().residualCubicMetres(), 0, 1e-8, "integrated moving capacity conserves regolith solids");
    }

    private static void linearCapacityDryDisplacementThresholdAndConvergence() {
        var base = fixture(.25, false, false);
        // Binary-exact duration and refinement steps avoid a roundoff-sized final production interval.
        double duration = .125;
        var independentPlan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("independent-floor-source", duration, 0,
                Set.of(SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION))), limits(duration));
        var independent = SparseLandscapeEvolution.evolveWithRegolith(base.mesh(), independentPlan, basinFloorRegolith(base));
        independent.requireComplete();
        double loss = basinVolume(base, 1002) - basinVolumeAtStates(base, independent.nodes(), 1002);
        double rate = loss / (duration * SparseLandscapeEvolution.SECONDS_PER_YEAR);
        check(rate > 0, "independent finite regolith geometry supplies positive dry displacement discharge");
        var activeFixture = downstreamThresholdFixture(base, rate * .5);
        var blockedFixture = downstreamThresholdFixture(base, rate * 2);
        var active = runLinearDryWeathering(activeFixture, duration, duration);
        var blocked = runLinearDryWeathering(blockedFixture, duration, duration);
        active.requireComplete(); blocked.requireComplete();
        var drySteps = active.reservoirSteps().stream().filter(s -> s.epochId().equals("linear-dry-floor-production")).toList();
        check(drySteps.size() == 1, "threshold oracle uses one complete dry displacement interval");
        close(drySteps.get(0).spillCubicMetres(), loss, 2e-8, "single-step dry spill equals independently evolved capacity loss");
        close(drySteps.get(0).spillingYears(), duration, 1e-12, "initially full shrinking basin spills throughout dry interval");
        double expectedDepth = node(activeFixture, D).parameters().streamErodibility() * Math.sqrt(rate) * (1.0 / 16) * duration;
        double actualDepth = node(activeFixture, D).bedrockYMetres() - active.node(D).bedrockYMetres();
        check(expectedDepth > 1e-8, "threshold oracle has a resolved positive downstream bedrock-cut signal");
        close(actualDepth, expectedDepth, 2e-10,
                "dry old-stock spill drives thresholded sqrt-discharge incision using its full active duration and initial slope");
        close(blocked.node(D).bedrockYMetres(), node(blockedFixture, D).bedrockYMetres(), 0,
                "channel threshold above actual displacement rate suppresses downstream incision");
        close(active.waterBalance().rainfallCubicMetres(), blocked.waterBalance().rainfallCubicMetres(), 1e-8,
                "threshold decision cannot add rainfall to the dry displacement experiment");
        close(active.waterBalance().outletExportCubicMetres(), blocked.waterBalance().outletExportCubicMetres(), 2e-8,
                "channel threshold changes erosion but preserves the same finite water export");
        var coarse = runLinearDryWeathering(activeFixture, .03125, duration);
        var medium = runLinearDryWeathering(activeFixture, .015625, duration);
        var fine = runLinearDryWeathering(activeFixture, .0078125, duration);
        double coarseMedium = Math.abs(coarse.node(D).bedrockYMetres() - medium.node(D).bedrockYMetres());
        double mediumFine = Math.abs(medium.node(D).bedrockYMetres() - fine.node(D).bedrockYMetres());
        check(mediumFine <= coarseMedium * .8 + 2e-11,
                "nonlinear dry-displacement downstream incision contracts under two successive timestep halvings");
        close(medium.node(D).bedrockYMetres(), fine.node(D).bedrockYMetres(), 1e-5,
                "refined nonlinear dry-displacement bedrock incision agrees in absolute metres");
        for (var r : List.of(coarse, medium, fine)) {
            r.requireComplete();
            close(r.waterBalance().rainfallCubicMetres(), active.waterBalance().rainfallCubicMetres(), 1e-8,
                    "coupled timestep refinement preserves actual accepted rainfall");
            close(r.waterBalance().outletExportCubicMetres(), active.waterBalance().outletExportCubicMetres(), 2e-8,
                    "coupled timestep refinement preserves geometric old-stock displacement export");
            close(r.waterBalance().residualCubicMetres(), 0, 1e-8, "coupled refined dry displacement conserves water");
            close(r.solidBalance().residualCubicMetres(), 0, 1e-8, "coupled refined dry displacement conserves solids");
        }
        var lowPlan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("interrupted-linear-coupling", duration, 1,
                Set.of(SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION, SparseLandscapeEvolution.Process.STREAM_EROSION))),
                new SparseLandscapeEvolution.Limits(64, 256, 2_000, 1, duration, 1e-8, .2, 1e-9));
        var interrupted = SparseLandscapeEvolution.evolveWithRegolithTalusDryFailureAndReservoir(activeFixture.mesh(), lowPlan,
                basinFloorRegolith(activeFixture), new SparseTalusRelaxation(activeFixture.mesh(), .7, 1e-9, 128, "Interrupted control"),
                new SparseDryBedrockSlopeFailure(activeFixture.mesh(), SparseDryBedrockSlopeFailure.Parameters.highStrengthControl(), "Interrupted control"),
                bind(activeFixture).withLinearCapacityEvolution());
        check(interrupted.status() == SparseLandscapeEvolution.Status.UNKNOWN && interrupted.acceptedSteps() == 0,
                "bounded coupled work failure cannot publish any accepted material step");
        check(interrupted.transfers().isEmpty() && interrupted.reservoirSteps().isEmpty() && interrupted.waterTransfers().isEmpty(),
                "bounded coupled work failure rolls back material, reservoir and routed water receipts together");
        close(interrupted.node(B).surfaceYMetres(), node(activeFixture, B).surfaceYMetres(), 0,
                "bounded coupled failure preserves uncommitted basin-floor geometry");
        close(interrupted.waterBalance().rainfallCubicMetres(), 0, 0, "bounded coupled failure credits no unaccepted rainfall");
        close(interrupted.waterBalance().retainedRunoffCubicMetres(), 0, 0, "bounded coupled failure mints no retained water");
    }

    private static Fixture downstreamThresholdFixture(Fixture base, double threshold) {
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : base.mesh().nodes()) nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(),
                n.bedrockYMetres(), n.sedimentBulkThicknessMetres(), n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(),
                new SparseLandscapeEvolution.Parameters(0, n.id().equals(D) ? 10 : 0, .1, n.id().equals(D) ? threshold : 0)));
        return new Fixture(new SparseLandscapeEvolution.Mesh(base.mesh().context(), nodes, base.mesh().edges(), base.mesh().boundaryNodeIds(),
                base.mesh().ports(), base.mesh().disjointAreaEvidence(), true, base.mesh().completeBoundaryEvidence(), base.mesh().routingOnlyEdges()),
                base.triangles());
    }

    private static SparseLandscapeEvolution.Result runLinearDryWeathering(Fixture f, double dt, double dryYears) {
        double fillYears = basinVolume(f, 1002) / SOURCE_RATE + .1;
        var p = new SparseLandscapeEvolution.Plan(List.of(
                new SparseLandscapeEvolution.Epoch("linear-rain-fill", fillYears, 1, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)),
                new SparseLandscapeEvolution.Epoch("linear-dry-floor-production", dryYears, 0,
                        Set.of(SparseLandscapeEvolution.Process.REGOLITH_PRODUCTION, SparseLandscapeEvolution.Process.STREAM_EROSION))), limits(dt));
        return SparseLandscapeEvolution.evolveWithRegolithTalusDryFailureAndReservoir(f.mesh(), p, basinFloorRegolith(f),
                new SparseTalusRelaxation(f.mesh(), .7, 1e-9, 128, "Inactive strong laboratory talus control"),
                new SparseDryBedrockSlopeFailure(f.mesh(), SparseDryBedrockSlopeFailure.Parameters.highStrengthControl(), "Inactive strong laboratory failure control"),
                bind(f).withLinearCapacityEvolution());
    }

    private static SparseRegolithProduction basinFloorRegolith(Fixture f) {
        var parameters = new TreeMap<String, SparseRegolithProduction.Parameters>();
        for (var n : f.mesh().nodes()) parameters.put(n.id(), new SparseRegolithProduction.Parameters(n.id().equals(B) ? .01 : 0, .2));
        return new SparseRegolithProduction(f.mesh(), parameters, "Positive bounded basin-floor weathering for moving-capacity regression");
    }

    private static double basinVolumeAtStates(Fixture f, List<SparseLandscapeEvolution.NodeState> states, double head) {
        double volume = 0;
        for (var t : f.triangles()) if (List.of(t.a(), t.b(), t.c()).stream().anyMatch(v -> v.equals(A) || v.equals(B))) {
            var a = at(states, t.a()); var b = at(states, t.b()); var c = at(states, t.c());
            volume += SparseFinalHydrology.triangleWaterVolume(
                    new SparseFinalHydrology.Point(a.xMetres(), a.zMetres(), a.surfaceYMetres()),
                    new SparseFinalHydrology.Point(b.xMetres(), b.zMetres(), b.surfaceYMetres()),
                    new SparseFinalHydrology.Point(c.xMetres(), c.zMetres(), c.surfaceYMetres()), head);
        }
        return volume;
    }

    private static void assertLinearPreview(SparseSingleBasinReservoir.Preview p, double prior, double input,
                                            double initialCapacity, double finalCapacity, double stored, double spill,
                                            double fillYears, double spillingYears) {
        close(p.priorStoredCubicMetres(), prior, 2e-11, "linear preview preserves initial stock");
        close(p.inputCubicMetres(), input, 2e-11, "linear preview integrates only actual input");
        close(p.initialCapacityCubicMetres(), initialCapacity, 2e-11, "linear preview binds initial capacity");
        close(p.finalCapacityCubicMetres(), finalCapacity, 2e-11, "linear preview binds final capacity");
        close(p.storedCubicMetres(), stored, 2e-11, "linear analytical final stock");
        close(p.spillCubicMetres(), spill, 2e-11, "linear analytical spill volume");
        close(p.fillYears(), fillYears, 2e-9, "linear analytical first-contact time");
        close(p.spillingYears(), spillingYears, 2e-9, "linear analytical active spill interval");
        close(p.spillRateCubicMetresPerSecond(), spillingYears == 0 ? 0 : spill / (spillingYears * SparseLandscapeEvolution.SECONDS_PER_YEAR),
                1e-17, "linear analytical active spill rate");
        close(p.priorStoredCubicMetres() + p.inputCubicMetres(), p.storedCubicMetres() + p.spillCubicMetres(),
                2e-11, "linear analytical preview conserves finite water");
    }

    private static void assertSamePreview(SparseSingleBasinReservoir.Preview expected, SparseSingleBasinReservoir.Preview actual, String message) {
        check(expected.geometryFingerprint().equals(actual.geometryFingerprint()), message + " preserves same-owner surveyed identity");
        assertSamePhysicalPreview(expected, actual, message);
    }

    private static void assertSamePhysicalPreview(SparseSingleBasinReservoir.Preview expected, SparseSingleBasinReservoir.Preview actual, String message) {
        check(expected.priorStoredCubicMetres() == actual.priorStoredCubicMetres()
                && expected.inputCubicMetres() == actual.inputCubicMetres() && expected.storedCubicMetres() == actual.storedCubicMetres()
                && expected.spillCubicMetres() == actual.spillCubicMetres() && expected.headYMetres() == actual.headYMetres()
                && expected.fillYears() == actual.fillYears() && expected.spillingYears() == actual.spillingYears()
                && expected.spillRateCubicMetresPerSecond() == actual.spillRateCubicMetresPerSecond()
                && expected.initialCapacityCubicMetres() == actual.initialCapacityCubicMetres()
                && expected.finalCapacityCubicMetres() == actual.finalCapacityCubicMetres()
                && java.util.Arrays.equals(expected.submergedNodes(), actual.submergedNodes()), message);
    }

    private static void refusedNomination(Fixture f, String sill, String receiver, String message) {
        try {
            var configuration = SparseSingleBasinReservoir.Configuration.bind(f.mesh(), f.triangles(), B, sill, receiver,
                    "Deliberately unsupported nomination", WATER_LIMITS);
            var r = SparseLandscapeEvolution.evolveWithReservoir(f.mesh(), plan(.1, .25, 1), configuration);
            check(r.status() == SparseLandscapeEvolution.Status.UNKNOWN, message);
            rejects(r::requireComplete, "unsupported hydraulic nomination has no authoritative complete result");
        } catch (IllegalArgumentException | IllegalStateException expected) { checks++; }
    }

    private record Fixture(SparseLandscapeEvolution.Mesh mesh, List<SparseHistoryReconstruction.Triangle> triangles) { }

    private static Fixture withBedrock(Fixture base, String changedId, double bedrockYMetres) {
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var n : base.mesh().nodes())
            nodes.add(new SparseLandscapeEvolution.Node(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(),
                    n.id().equals(changedId) ? bedrockYMetres : n.bedrockYMetres(), n.sedimentBulkThicknessMetres(),
                    n.porosity(), n.rainfallMetresPerYear(), n.runoffFraction(), n.parameters()));
        var mesh = new SparseLandscapeEvolution.Mesh(base.mesh().context(), nodes, base.mesh().edges(), base.mesh().boundaryNodeIds(),
                base.mesh().ports(), base.mesh().disjointAreaEvidence(), true, base.mesh().completeBoundaryEvidence(), base.mesh().routingOnlyEdges());
        return new Fixture(mesh, base.triangles());
    }

    private static Fixture fixture(double rain, boolean backwater, boolean unknownBoundary) {
        return fixture(rain, backwater, unknownBoundary, 0);
    }

    private static Fixture fixture(double rain, boolean backwater, boolean unknownBoundary, int minimumX) {
        var triangles = new ArrayList<SparseHistoryReconstruction.Triangle>();
        var heights = new TreeMap<String, Double>();
        double[] centre = {8, 1, 0, 2, backwater ? 3 : 1, 0};
        for (int ix = minimumX; ix <= 5; ix++) for (int iz = 0; iz <= 2; iz++)
            heights.put(id(ix, iz), 1000 + (iz == 1 && ix >= 0 ? centre[ix] : 8));
        for (int x = minimumX; x < 5; x++) for (int z = 0; z < 2; z++) {
            String a = id(x, z), b = id(x + 1, z), c = id(x + 1, z + 1), d = id(x, z + 1);
            String middle = (x + .5) + "/" + (z + .5);
            // The centre lies on the former a-c diagonal: this refines, rather than changes, the PL bed.
            heights.put(middle, (heights.get(a) + heights.get(c)) / 2);
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/0", a, b, middle));
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/1", b, c, middle));
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/2", c, d, middle));
            triangles.add(new SparseHistoryReconstruction.Triangle("t/" + x + "/" + z + "/3", d, a, middle));
        }
        var areas = new TreeMap<String, Double>(); var conductances = new TreeMap<String, Double>();
        var incidents = new TreeMap<String, Integer>(); var pairs = new TreeMap<String, List<String>>();
        for (var t : triangles) {
            var ids = List.of(t.a(), t.b(), t.c());
            for (String vertex : ids) areas.merge(vertex, 64.0 / 3, Double::sum);
            for (int i = 0; i < 3; i++) {
                var pair = List.of(ids.get(i), ids.get((i + 1) % 3)); String opposite = ids.get((i + 2) % 3);
                var sorted = pair.stream().sorted().toList(); String key = sorted.toString(); pairs.put(key, sorted);
                double ax = x(pair.get(0)) - x(opposite), az = z(pair.get(0)) - z(opposite);
                double bx = x(pair.get(1)) - x(opposite), bz = z(pair.get(1)) - z(opposite);
                conductances.merge(key, (ax * bx + az * bz) / Math.abs(ax * bz - az * bx) / 2, Double::sum);
                incidents.merge(key, 1, Integer::sum);
            }
        }
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>();
        for (var entry : heights.entrySet()) {
            String id = entry.getKey(); double k = Set.of(A, D, O).contains(id) ? 10 : 0;
            var node = new SparseLandscapeEvolution.Node(id, x(id), z(id), areas.get(id), entry.getValue(),
                    0, .25, id.equals(A) ? rain : 0, 1, new SparseLandscapeEvolution.Parameters(0, k, .1, 0));
            nodes.add(node);
        }
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>();
        var routing = new ArrayList<SparseLandscapeEvolution.RoutingEdge>();
        pairs.forEach((key, pair) -> {
            double distance = Math.hypot(x(pair.get(0)) - x(pair.get(1)), z(pair.get(0)) - z(pair.get(1)));
            if (incidents.get(key) == 2 && conductances.get(key) > 0)
                edges.add(new SparseLandscapeEvolution.Edge("e/" + key, pair.get(0), pair.get(1), distance, distance * conductances.get(key)));
            else routing.add(new SparseLandscapeEvolution.RoutingEdge("r/" + key, pair.get(0), pair.get(1), distance));
        });
        var boundary = new TreeSet<String>(); var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        for (var n : nodes) if (n.xMetres() == minimumX * 16 || n.xMetres() == 80 || n.zMetres() == 0 || n.zMetres() == 32) {
            boundary.add(n.id());
            double dx = n.xMetres() == minimumX * 16 ? -16 : n.xMetres() == 80 ? 16 : 0;
            double dz = n.zMetres() == 0 ? -16 : n.zMetres() == 32 ? 16 : 0;
            var outside = new SparseLandscapeEvolution.Endpoint("outside/" + n.id(), n.xMetres() + dx, n.zMetres() + dz);
            if (n.id().equals(O)) ports.add(new SparseLandscapeEvolution.BoundaryPort("outlet", "wet-lab-boundary", "Actual downslope open receiver",
                    n.endpoint(), outside, SparseLandscapeEvolution.BoundaryMode.SUPPORTED, 999, 0, true, true, 0, 0, .1));
            else if (unknownBoundary && n.id().equals("0/0")) ports.add(new SparseLandscapeEvolution.BoundaryPort("p/" + n.id(), "wet-lab-boundary", "Missing exterior survey",
                    n.endpoint(), outside, SparseLandscapeEvolution.BoundaryMode.UNKNOWN, 0, 0, false, false, 0, 0, 0));
            else ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux("p/" + n.id(), "wet-lab-boundary", n.endpoint(), outside));
        }
        var context = new SparseLandscapeEvolution.Context("wet-single-basin-laboratory",
                minimumX == 0 ? "initial-28-node-fan-refined-PL-bed" : "fan-refined-PL-bed-xmin/" + minimumX, "fresh-three-epoch",
                "wet-lab-boundary", TallWorldSpec.scientificBareRock());
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, boundary, ports,
                minimumX == 0 ? "Disjoint barycentric duals of the forty explicit 64 m2 fan triangles"
                        : "Disjoint barycentric duals of the fifty-six explicit 64 m2 fan triangles", true,
                "All exterior ground faces surveyed; high rim above unique interior saddle; sole real eastern outlet", routing);
        return new Fixture(mesh, List.copyOf(triangles));
    }

    private static SparseSingleBasinReservoir.Configuration bind(Fixture f) {
        return SparseSingleBasinReservoir.Configuration.bind(f.mesh(), f.triangles(), B, S, D,
                "Explicit bounded laboratory bowl, unique interior saddle and downhill receiver; no imposed water head", WATER_LIMITS);
    }
    private static SparseLandscapeEvolution.Result run(Fixture f, SparseLandscapeEvolution.Plan p) {
        var result = SparseLandscapeEvolution.evolveWithReservoir(f.mesh(), p, bind(f)); result.requireComplete(); return result;
    }
    private static SparseLandscapeEvolution.Plan plan(double fillYears, double dt, double erosionYears) {
        return new SparseLandscapeEvolution.Plan(List.of(
                new SparseLandscapeEvolution.Epoch("finite-fill-without-incision", fillYears, 1, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION)),
                new SparseLandscapeEvolution.Epoch("actual-wet-stream-epoch", erosionYears, 1, Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)),
                new SparseLandscapeEvolution.Epoch("dry-finite-hold", 1, 0, Set.of(SparseLandscapeEvolution.Process.HILLSLOPE_DIFFUSION))), limits(dt));
    }
    private static SparseLandscapeEvolution.Limits limits(double dt) {
        return new SparseLandscapeEvolution.Limits(64, 256, 10_000, 20_000_000, dt, 1e-8, .2, 1e-9);
    }
    private static double basinVolume(Fixture f, double head) {
        double sum = 0;
        for (var t : f.triangles()) if (List.of(t.a(), t.b(), t.c()).stream().anyMatch(v -> v.equals(A) || v.equals(B)))
            sum += SparseFinalHydrology.triangleWaterVolume(point(f, t.a()), point(f, t.b()), point(f, t.c()), head);
        return sum;
    }
    private static double incidentBasinTriangleWater(Fixture f, String vertex, double head) {
        double sum = 0;
        for (var t : f.triangles()) {
            var vertices = List.of(t.a(), t.b(), t.c());
            if (vertices.contains(vertex) && vertices.stream().anyMatch(v -> v.equals(A) || v.equals(B)))
                sum += SparseFinalHydrology.triangleWaterVolume(point(f, t.a()), point(f, t.b()), point(f, t.c()), head);
        }
        return sum;
    }
    private static double basinDualWater(Fixture f, String vertex, double head) {
        double sum = 0;
        for (var t : f.triangles()) {
            var vertices = List.of(t.a(), t.b(), t.c()); int at = vertices.indexOf(vertex);
            if (at < 0 || vertices.stream().noneMatch(v -> v.equals(A) || v.equals(B))) continue;
            var p = point(f, vertices.get(at)); var next = point(f, vertices.get((at + 1) % 3));
            var previous = point(f, vertices.get((at + 2) % 3));
            var centre = new SparseFinalHydrology.Point((p.xMetres() + next.xMetres() + previous.xMetres()) / 3,
                    (p.zMetres() + next.zMetres() + previous.zMetres()) / 3,
                    (p.bedYMetres() + next.bedYMetres() + previous.bedYMetres()) / 3);
            sum += SparseFinalHydrology.triangleWaterVolume(p, midpoint(p, next), centre, head);
            sum += SparseFinalHydrology.triangleWaterVolume(p, centre, midpoint(previous, p), head);
        }
        return sum;
    }
    private static SparseFinalHydrology.Point midpoint(SparseFinalHydrology.Point a, SparseFinalHydrology.Point b) {
        return new SparseFinalHydrology.Point((a.xMetres() + b.xMetres()) / 2, (a.zMetres() + b.zMetres()) / 2,
                (a.bedYMetres() + b.bedYMetres()) / 2);
    }
    private static SparseFinalHydrology.Point point(Fixture f, String id) {
        var n = node(f, id); return new SparseFinalHydrology.Point(n.xMetres(), n.zMetres(), n.surfaceYMetres());
    }
    private static SparseLandscapeEvolution.Node node(Fixture f, String id) { return f.mesh().nodes().stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow(); }
    private static SparseLandscapeEvolution.NodeState at(List<SparseLandscapeEvolution.NodeState> nodes, String id) { return nodes.stream().filter(n -> n.id().equals(id)).findFirst().orElseThrow(); }
    private static String id(int x, int z) { return x + "/" + z; }
    private static double x(String id) { return Double.parseDouble(id.split("/")[0]) * 16; }
    private static double z(String id) { return Double.parseDouble(id.split("/")[1]) * 16; }
    private static void close(double a, double b, double tolerance, String message) { check(Math.abs(a - b) <= tolerance, message + ": " + a + " != " + b); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    private static void rejects(Runnable action, String message) { checks++; try { action.run(); throw new AssertionError(message); } catch (IllegalArgumentException | IllegalStateException expected) { } }
}
