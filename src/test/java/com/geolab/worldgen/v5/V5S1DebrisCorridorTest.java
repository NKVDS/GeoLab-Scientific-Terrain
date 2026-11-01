package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/** Actual source-account routes and G2 stations; this does not certify safe walking or native blocks. */
public final class V5S1DebrisCorridorTest {
    private static int checks;

    private V5S1DebrisCorridorTest() {}

    public static void main(String[] args) {
        var request = V5S1SceneRequest.defaultScene(73);
        var scene = V5S1SceneGenerator.generateHeterogeneousSnow(request);
        String before = scene.fingerprint();
        var provenance = V5S1FailureProvenance.compile(scene);
        var guide = V5S1DebrisCorridor.compile(scene, V5S1DebrisCorridor.Limits.development());
        check(guide.sceneFingerprint().equals(before)
                && guide.historyFingerprint().equals(scene.history().fingerprint())
                && guide.provenanceFingerprint().equals(provenance.fingerprint()), "guide is bound to this scene and source replay");
        check(!guide.routes().isEmpty(), "v35 has a complete observable source-account route");
        var sourceNodes = new HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState>();
        scene.history().nodes().forEach(n -> sourceNodes.put(n.id(), n));
        var actualMoves = new HashMap<Integer, V5S1FailureProvenance.Move>();
        provenance.moves().forEach(m -> actualMoves.put(m.transferIndex(), m));
        var beforeNodes = new HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState>();
        scene.history().history().stream().filter(e -> e.epochId().equals("terminal-dry-debris-adjustment"))
                .findFirst().orElseThrow().before().forEach(n -> beforeNodes.put(n.id(), n));
        var routeIds = new HashSet<String>();
        int transportRoutes = 0;
        for (var route : guide.routes()) {
            check(routeIds.add(route.id()), "route identifiers are unique");
            check(route.releasedSolidCubicMetres() > 0 && route.retainedSourceSolidCubicMetres() > 0,
                    "each route has an actual released source and a final own-source recipient");
            near(route.releasedSolidCubicMetres(), provenance.releasedBySource().get(route.sourceNodeId()),
                    "released amount is the source's actual ledger");
            near(route.retainedSourceSolidCubicMetres(), provenance.retainedByNode().get(route.receiverNodeId())
                    .get(route.sourceNodeId()), "retained amount belongs to this source at this receiver");
            check(!route.legs().isEmpty(), "route exposes its executed-event receipts");
            check(route.legs().getFirst().kind() == TransferKind.BEDROCK_SLOPE_FAILURE
                    && route.legs().getFirst().fromAccount().equals(route.sourceNodeId() + "/bedrock")
                    && route.legs().getLast().toAccount().equals(route.receiverNodeId() + "/sediment"),
                    "ordered path starts at the released rock and ends in the actual final sediment account");
            int previousIndex = -1;
            String account = route.sourceNodeId() + "/bedrock";
            boolean transport = false;
            for (var leg : route.legs()) {
                check(leg.transferIndex() > previousIndex && leg.fromAccount().equals(account),
                        "causal path respects event order and reservoir continuity");
                var original = actualMoves.get(leg.transferIndex());
                check(original != null && original.kind() == leg.kind()
                        && original.fromAccount().equals(leg.fromAccount()) && original.toAccount().equals(leg.toAccount()),
                        "each leg is an exact receipt from this history");
                near(leg.sourceSolidCubicMetres(), original.sourceSolidCubicMetres().get(route.sourceNodeId()),
                        "each leg carries this source's positive well-mixed share");
                check(leg.sourceSolidCubicMetres() > 0, "unrelated origins cannot form a leg");
                previousIndex = leg.transferIndex(); account = leg.toAccount();
                transport |= leg.kind() == TransferKind.TALUS || leg.kind() == TransferKind.HILLSLOPE
                        || leg.kind() == TransferKind.STREAM_TRANSPORT;
            }
            if (transport) transportRoutes++;
            check(route.stations().size() >= 2
                    && route.stations().getFirst().kind().name().equals("SOURCE")
                    && route.stations().getLast().kind().name().equals("DEPOSIT"),
                    "guide exposes ordered source and deposit observation stations");
            check(route.stations().getFirst().nodeId().equals(route.sourceNodeId())
                    && route.stations().getLast().nodeId().equals(route.receiverNodeId()),
                    "station endpoint labels agree with source and receiving accounts");
            check(!route.profile().isEmpty(), "observation route includes an actual continuous-field section");
            check(route.profile().getFirst().localX() == route.stations().getFirst().localX()
                    && route.profile().getFirst().localZ() == route.stations().getFirst().localZ()
                    && route.profile().getLast().localX() == route.stations().getLast().localX()
                    && route.profile().getLast().localZ() == route.stations().getLast().localZ(),
                    "actual sampled section spans both observed endpoints");
            for (var sample : route.profile()) {
                check(sample.localX() == sample.worldX() + 128 && sample.localZ() == sample.worldZ() + 128,
                        "profile local/world coordinates share the finite scene offset");
                var field = scene.reconstruction().finalField().sample(sample.localX(), sample.localZ());
                near(sample.surfaceElevationMetres(), field.surfaceYMetres(), "section uses actual continuous final surface");
                near(sample.bedrockElevationMetres(), field.bedrockYMetres(), "section uses actual continuous final rock");
                near(sample.sedimentThicknessMetres(), field.bulkSedimentThicknessMetres(), "section uses actual loose cover");
                var basis = scene.reconstruction().finalField().pointBasis(sample.localX(), sample.localZ(), count -> {});
                double prior = basis.weights().stream().mapToDouble(w -> w.weight() * beforeNodes.get(w.nodeId()).surfaceYMetres()).sum();
                near(sample.beforeSurfaceElevationMetres(), prior, "pre-failure section is independently interpolated from the frozen basis");
                check(sample.surfaceY() == (int) Math.floor(field.surfaceYMetres())
                        && sample.snowLayers() == scene.snow().layers(sample.localX(), sample.localZ()),
                        "profile metre projection retains actual integer height and snow");
            }
            for (var station : route.stations()) {
                check(sourceNodes.containsKey(station.nodeId()), "all observation stations belong to actual solver control volumes");
                var column = V5S1BlockMapper.worldColumn(scene, station.worldX(), station.worldZ()).orElseThrow();
                check(column.surfaceY() == station.surfaceY() && column.snowLayers() == station.snowLayers(),
                        "station G2 height and snow match the frozen one-metre projection");
                var field = scene.reconstruction().finalField().sample(station.worldX() + 128, station.worldZ() + 128);
                check((int) Math.floor(field.surfaceYMetres()) == station.surfaceY(),
                        "station integer height is funded by its actual continuous final surface");
                if (station.kind().name().equals("SOURCE")) check(column.surfaceMaterial() == V5S1Scene.Material.BARE_ROCK
                        && column.snowLayers() == 0, "source observation is visible bare native-projected rock");
                if (station.kind().name().equals("DEPOSIT")) check(column.surfaceMaterial() == V5S1Scene.Material.SEDIMENT,
                        "deposit observation has a full projected sediment layer");
            }
        }
        check(transportRoutes > 0, "a real transport event connects at least one source to its final observed deposit");
        var repeated = V5S1DebrisCorridor.compile(scene, V5S1DebrisCorridor.Limits.development());
        check(guide.routes().equals(repeated.routes()), "stable route identifiers and station order survive independent recompilation");
        immutable(() -> guide.routes().clear(), "route collection is immutable");
        immutable(() -> guide.routes().getFirst().stations().clear(), "station collection is immutable");
        immutable(() -> guide.routes().getFirst().legs().clear(), "leg collection is immutable");
        immutable(() -> guide.routes().getFirst().profile().clear(), "continuous-field section collection is immutable");
        rejects(() -> V5S1DebrisCorridor.compile(scene, new V5S1DebrisCorridor.Limits(1, 64, 250_000, 1)),
                "budget exhaustion cannot expose a partly compiled route");
        rejects(() -> V5S1DebrisCorridor.compile(scene, new V5S1DebrisCorridor.Limits(8, 64, 1, 5_000_000)),
                "temporal-state exhaustion cannot expose a partly compiled route");
        cancelled(() -> PlanningCancellation.run(() -> true,
                () -> V5S1DebrisCorridor.compile(scene, V5S1DebrisCorridor.Limits.development())),
                "cancelled preparation publishes no guide");
        check(before.equals(scene.fingerprint()) && before.equals(
                "7201a6c69dd954c6ccd19868d4174125261997df44358cb73c6f7876dc90699a"),
                "route observation leaves existing terrain/archive identity untouched");
        var foreign = V5S1SceneGenerator.generateShelteredSnow(request);
        rejects(() -> V5S1DebrisCorridor.compile(new V5S1Scene(request, scene.columns(), scene.history(),
                scene.reconstruction(), foreign.snow()), V5S1DebrisCorridor.Limits.development()),
                "foreign final snapshot cannot certify a source route");
        String model = V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION;
        var expanded = V5S1SceneGenerator.generateExpandedDrainingSnow(V5S1SceneGenerator.defaultRequestForModel(model, 73));
        var empty = V5S1DebrisCorridor.compile(expanded, V5S1DebrisCorridor.Limits.development());
        check(empty.routes().isEmpty() && empty.sceneFingerprint().equals(expanded.fingerprint()),
                "zero-failure v36 returns an explicit empty source-route set");
        check(expanded.fingerprint().equals("a3cf00d45e443a3735d8f37659a36f807bbe4fcc6811279f77da95f80ba60d69"),
                "negative-control observation does not mutate v36");
        System.out.println("V5_DEBRIS_CORRIDOR_OK checks=" + checks + " routes=" + guide.routes().size()
                + " transport_routes=" + transportRoutes + " actual_world=false client=false particle_trajectories=false");
    }

    private static void near(double actual, double expected, String reason) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-7 + Math.abs(expected) * 1e-9, reason);
    }
    private static void check(boolean value, String reason) { checks++; if (!value) throw new AssertionError(reason); }
    @FunctionalInterface private interface Action { void run(); }
    private static void rejects(Action action, String reason) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { checks++; return; }
        throw new AssertionError(reason);
    }
    private static void immutable(Action action, String reason) {
        try { action.run(); } catch (UnsupportedOperationException expected) { checks++; return; }
        throw new AssertionError(reason);
    }
    private static void cancelled(Action action, String reason) {
        try { action.run(); } catch (PlanningCancellation.Cancelled expected) { checks++; return; }
        throw new AssertionError(reason);
    }
}
