package com.geolab.worldgen.v5;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Result;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Canonical v35 numerical generation, snow, water and archive checks; no game-world claim. */
public final class V5S1HeterogeneousSnowSceneTest {
    private static int checks;

    private V5S1HeterogeneousSnowSceneTest() {}

    public static void main(String[] args) throws Exception {
        var request = V5S1SceneRequest.defaultScene(73);
        String model = V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION;
        var prototype = V5S1HeterogeneousFailureLayer.generate(request);
        var scene = V5S1SceneGenerator.generateHeterogeneousSnow(request);
        var old = V5S1SceneGenerator.generateShelteredSnow(request);
        Mesh mesh = V5S1SceneGenerator.initialMeshForModel(model, request);
        Mesh experimentalMesh = V5S1HeterogeneousFailureLayer.initialMesh(request);
        check(mesh.context().parentId().equals(model) && !mesh.context().equals(experimentalMesh.context()),
                "canonical model has its own generation context");
        check(mesh.nodes().equals(experimentalMesh.nodes()) && mesh.edges().equals(experimentalMesh.edges())
                        && mesh.routingOnlyEdges().equals(experimentalMesh.routingOnlyEdges())
                        && mesh.boundaryNodeIds().equals(experimentalMesh.boundaryNodeIds()),
                "solid initial physics exactly matches the v34 canonical prototype");
        requireSamePhysicalHistory(scene.history(), prototype.history());
        var expectedFailure = V5S1HeterogeneousFailureLayer.failure(request, mesh,
                V5S1HeterogeneousFailureLayer.Layer.INHERITED_LITHOLOGY);
        check(V5S1SceneGenerator.dryFailureForModel(model, request, mesh).fingerprint()
                        .equals(expectedFailure.fingerprint()), "canonical source layer uses the declared inventory");
        check(expectedFailure.parameters().maximumEventsPerSweep() == 256, "existing finite event budget is unchanged");
        V5S1Checks.requireC1(scene);
        V5S1Checks.requireC1(scene, mesh, V5S1SceneGenerator.plan(request), expectedFailure);
        var mapped = V5S1BlockMapper.map(scene);
        check(mapped.size() == 66_049, "complete inclusive one-metre solid lattice");
        V5S1Checks.requireC2(scene, mapped);
        requireWarmDebitedInventories(request, mesh, scene.history());
        requireDrainageHistory(mesh, scene.history());

        check(scene.snow().modelVersion().equals(V5S1SnowSnapshot.SHELTERED_MODEL)
                        && scene.snow().forcing().equals(V5S1SnowSnapshot.Forcing.development(request)),
                "canonical sheltered snow model and reconstructible forcing");
        var independentSnow = V5S1SnowSnapshot.compileSheltered(request, scene.history().fingerprint(),
                scene.reconstruction().finalField(), V5S1SnowSnapshot.Forcing.development(request),
                V5S1SnowSnapshot.Limits.development());
        check(independentSnow.fingerprint().equals(scene.snow().fingerprint())
                        && independentSnow.cells().equals(scene.snow().cells()),
                "snow is recomputed from the new frozen history and terrain");
        scene.snow().requireBound(request, scene.history().fingerprint(),
                scene.reconstruction().finalField().fingerprint());
        rejects(() -> old.snow().requireBound(request, scene.history().fingerprint(),
                scene.reconstruction().finalField().fingerprint()), "v33 snow cannot bind to changed source terrain");
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, scene.columns(), scene.history(),
                scene.reconstruction(), old.snow())), "foreign terrain's snow rejected by public C1");
        var legacySnow = V5S1SnowSnapshot.compile(request, scene.history().fingerprint(),
                scene.reconstruction().finalField(), scene.snow().forcing(), V5S1SnowSnapshot.Limits.development());
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, scene.columns(), scene.history(),
                scene.reconstruction(), legacySnow)), "v2 snow rejected on canonical v35");
        var forcing = scene.snow().forcing();
        var foreignForcing = new V5S1SnowSnapshot.Forcing(0, forcing.stormTemperatureCelsius(),
                forcing.thawTemperatureCelsius(), forcing.referenceElevationMetres(), forcing.lapseKelvinPerMetre(),
                forcing.thawDays(), forcing.meltWaterEquivalentMetresPerKelvinDay(), forcing.snowDensityKilogramsPerCubicMetre(),
                forcing.windAzimuthRadians(), forcing.mobileFraction(), forcing.fetchMetres(),
                forcing.solarAzimuthRadians(), forcing.solarElevationRadians(), forcing.horizonDistanceMetres());
        var foreignSnow = V5S1SnowSnapshot.compileSheltered(request, scene.history().fingerprint(),
                scene.reconstruction().finalField(), foreignForcing, V5S1SnowSnapshot.Limits.development());
        var foreignScene = new V5S1Scene(request, scene.columns(), scene.history(), scene.reconstruction(), foreignSnow);
        rejects(() -> V5S1Checks.requireC1(foreignScene), "changed snow forcing is outside the reconstructible identity");
        rejects(() -> V5S1Archive.write(foreignScene), "non-reconstructible forcing cannot enter an archive");
        SnowObservation observation = requireSnowLedger(scene);
        int snowChanged = 0;
        for (int i = 0; i < scene.snow().cells().size(); i++)
            if (!scene.snow().cells().get(i).equals(old.snow().cells().get(i))) snowChanged++;
        check(snowChanged > 0, "new terrain has an independently observed snow response");

        var water = V5S1FinalWater.solve(scene);
        water.requireComplete();
        check(water.parentFingerprint().equals(scene.fingerprint())
                        && water.finalGeometryFingerprint().equals(scene.reconstruction().finalField().fingerprint()),
                "modern-water solve follows the canonical scene and final terrain");
        check(V5S1FinalWater.snowRunoffReceipts(scene).isEmpty()
                        && water.lakes().isEmpty() && water.wetTriangles().isEmpty() && water.exports().isEmpty()
                        && water.ledger().retainedFiniteVolumeInputCubicMetres() == 0
                        && water.ledger().newReceiptInputCubicMetres() == 0
                        && water.ledger().continuousTriangleStorageCubicMetres() == 0
                        && water.ledger().finalExportCubicMetres() == 0
                        && water.ledger().residualCubicMetres() == 0,
                "cold development storm produces a complete dry modern-water result");
        var dryOutcome = V5S1FinalWater.compile(scene, List.of(), new StagedMetrePatch.Bounds(112, 128, 16, 16),
                new SparseFinalWaterVoxelPlan.Limits(256, 1, 1_000_000));
        var dryPlan = dryOutcome.plan().orElseThrow(() -> new AssertionError("dry water plan: " + dryOutcome.detail()));
        check(dryOutcome.reason() == SparseFinalWaterVoxelPlan.Reason.NONE
                        && dryPlan.parentFingerprint().equals(scene.fingerprint())
                        && dryPlan.finalGeometryFingerprint().equals(scene.reconstruction().finalField().fingerprint())
                        && dryPlan.accounting().fullUnitVoxelCubes() == 0
                        && dryPlan.accounting().observedContinuousWaterCubicMetres() == 0
                        && dryPlan.columns().stream().allMatch(c -> c.range().isEmpty()),
                "finite final-water quantization produces a bound, empty dry plan");

        var before = old.reconstruction().finalField().sample(120, 136);
        var after = scene.reconstruction().finalField().sample(120, 136);
        var nativeBefore = V5S1BlockMapper.column(old, 120, 136);
        var nativeAfter = V5S1BlockMapper.column(scene, 120, 136);
        check(Math.abs(after.bedrockYMetres() - before.bedrockYMetres()) > 1
                        && nativeBefore.bedrockTopY() != nativeAfter.bedrockTopY(),
                "declared same-coordinate continuous and integer bedrock witness remains visible");

        byte[] bytes = V5S1Archive.write(scene);
        var reopened = V5S1Archive.read(bytes, model);
        requireIdenticalScene(scene, reopened);
        var prepared = V5S1Archive.prepare(scene);
        check(prepared.sceneFingerprint().equals(scene.fingerprint()) && prepared.sizeBytes() == bytes.length,
                "prepared archive owns the canonical scene identity");
        byte[] damagedCopy = prepared.copyBytes(); damagedCopy[0] ^= 1;
        check(Arrays.equals(prepared.copyBytes(), bytes), "caller mutation cannot corrupt the owned recipe");
        requireIdenticalScene(scene, V5S1Archive.read(prepared.copyBytes(), model));
        rejects(() -> V5S1Archive.read(bytes, V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION),
                "outer generation identity cannot claim a v35 archive as v33");
        byte[] wrongHash = bytes.clone();
        wrongHash[wrongHash.length - 1] = (byte) (wrongHash[wrongHash.length - 1] == '0' ? '1' : '0');
        rejects(() -> V5S1Archive.read(wrongHash, model), "well-formed wrong hash rejected after reconstruction");
        rejects(() -> V5S1Archive.read(encodedWithModel(scene, V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION)),
                "supported foreign header cannot silently migrate the recipe");
        check(V5S1SceneGenerator.isSupportedModel(model), "only the canonical new identity is dispatchable");
        check(!V5S1SceneGenerator.isSupportedModel(V5S1HeterogeneousFailureLayer.MODEL),
                "prototype and its counterfactual controls remain outside saved-model support");
        rejects(() -> V5S1Archive.write(prototype), "v34 prototype is still not serializable");
        rejects(() -> V5S1SceneGenerator.generateModel(V5S1HeterogeneousFailureLayer.MODEL, request),
                "v34 controls cannot be reached by canonical dispatch");

        cancelled(() -> V5S1SceneGenerator.generateHeterogeneousSnow(request, () -> true),
                "entry cancellation cannot publish a scene");
        var sawEvolution = new AtomicBoolean();
        cancelled(() -> PlanningCancellation.run(() -> {
            boolean insideEvolution = Arrays.stream(Thread.currentThread().getStackTrace())
                    .anyMatch(frame -> frame.getClassName().equals(
                            "com.geolab.worldgen.natural.SparseLandscapeEvolution"));
            if (insideEvolution) sawEvolution.set(true);
            return insideEvolution;
        }, () -> {
            try { return V5S1Archive.read(bytes, model); }
            catch (IOException impossible) { throw new IllegalStateException(impossible); }
        }), "cancellation inside actual archive reconstruction propagates");
        check(sawEvolution.get(), "archive cancellation reaches real terrain evolution");
        requireIdenticalScene(scene, V5S1Archive.read(bytes, model));
        requireIdenticalScene(scene, V5S1SceneGenerator.generateModel(model, request));
        check(old.fingerprint().equals("a7ef52032aae4ee8eac9f08c663e79d8706f2cca571a45c3289aae950879815e")
                        && old.snow().fingerprint().equals("9a1ee8986066629d85e23ab42c54d8aa2f302ed7b4e1288ec2b05a889663db39"),
                "installed-v33 numerical fingerprints remain unchanged");

        System.out.println("V35_SCENE scene=" + scene.fingerprint() + " snow=" + scene.snow().fingerprint()
                + " source_model=" + expectedFailure.fingerprint() + " archive_bytes=" + bytes.length
                + " failure_m3=" + failureVolume(scene.history()) + " event_budget=" + expectedFailure.parameters().maximumEventsPerSweep()
                + " positive_snow_columns=" + observation.positive() + " bare_snow_columns=" + observation.bare()
                + " changed_snow_cells_vs_v33=" + snowChanged + " final_water=" + water.status());
        System.out.println("V35_WITNESS local=120:136 bedrock_m=" + before.bedrockYMetres() + "->" + after.bedrockYMetres()
                + " surface_m=" + before.surfaceYMetres() + "->" + after.surfaceYMetres()
                + " bedrock_top_y=" + nativeBefore.bedrockTopY() + "->" + nativeAfter.bedrockTopY()
                + " snow_layers=" + nativeBefore.snowLayers() + "->" + nativeAfter.snowLayers());
        System.out.println("V35_NUMERIC_OK checks=" + checks + " supported_model=true actual_world=false client=false calibrated=false");
    }

    private static void requireSamePhysicalHistory(Result actual, Result expected) {
        check(actual.initialNodes().equals(expected.initialNodes()) && actual.nodes().equals(expected.nodes())
                        && actual.transfers().equals(expected.transfers()) && actual.waterTransfers().equals(expected.waterTransfers())
                        && actual.solidBalance().equals(expected.solidBalance()) && actual.waterBalance().equals(expected.waterBalance())
                        && actual.planFingerprint().equals(expected.planFingerprint()),
                "canonical v35 preserves the complete v34 physical history");
    }

    private static void requireIdenticalScene(V5S1Scene expected, V5S1Scene actual) {
        check(actual.fingerprint().equals(expected.fingerprint()) && actual.history().fingerprint().equals(expected.history().fingerprint())
                        && actual.columns().equals(expected.columns()) && actual.snow().cells().equals(expected.snow().cells())
                        && actual.snow().fingerprint().equals(expected.snow().fingerprint()),
                "reconstruction reproduces source terrain, physical history and sheltered snow");
    }

    private record SnowObservation(int positive, int bare) {}

    private static SnowObservation requireSnowLedger(V5S1Scene scene) {
        var snow = scene.snow(); int positive = 0, bare = 0;
        double snowfall = 0, melt = 0, retained = 0, realized = 0, remainder = 0;
        check(snow.cells().size() == 65_536, "complete half-open snow footprint lattice");
        for (int i = 0; i < snow.cells().size(); i++) {
            var cell = snow.cells().get(i);
            check(cell.x() == i % 256 && cell.z() == i / 256 && cell.layers() >= 0 && cell.layers() <= 8
                            && cell.retainedWaterEquivalentMetres() >= 0 && cell.unrepresentedSnowDepthMetres() >= 0
                            && Math.abs(cell.localWaterEquivalentMetres() + cell.receivedWaterEquivalentMetres()
                                    - cell.meltWaterEquivalentMetres() - cell.retainedWaterEquivalentMetres()) < 1e-12,
                    "snow footprint stock funded by finite local and incoming inventory");
            if (cell.layers() > 0) positive++; else bare++;
            snowfall += cell.snowfallWaterEquivalentMetres(); melt += cell.meltWaterEquivalentMetres();
            retained += cell.retainedWaterEquivalentMetres(); realized += cell.layers() / 8.0;
            remainder += cell.unrepresentedSnowDepthMetres();
        }
        var ledger = snow.ledger(); double p = snow.forcing().precipitationWaterEquivalentMetres() * snow.cells().size();
        double tolerance = Math.max(1e-9, p * 1e-9);
        check(positive > 0 && bare > 0 && positive + bare == snow.cells().size(), "positive and bare snow controls coexist");
        check(Math.abs(ledger.precipitationWaterEquivalentCubicMetres() - p) <= tolerance
                        && Math.abs(ledger.rainWaterEquivalentCubicMetres() - (p - snowfall)) <= tolerance
                        && Math.abs(ledger.meltWaterEquivalentCubicMetres() - melt) <= tolerance
                        && Math.abs(ledger.retainedWaterEquivalentCubicMetres() - retained) <= tolerance
                        && Math.abs(ledger.realizedSnowCubicMetres() - realized) <= tolerance
                        && Math.abs(ledger.unrepresentedSnowCubicMetres() - remainder) <= tolerance
                        && Math.abs(retained * 1000 / snow.forcing().snowDensityKilogramsPerCubicMetre()
                                - realized - remainder) <= tolerance,
                "independent footprint and integer snow inventories match the global ledger");
        check(Math.abs(p - ledger.rainWaterEquivalentCubicMetres() - melt - retained
                        - ledger.boundaryWindExportWaterEquivalentCubicMetres()
                        - ledger.suspendedWaterEquivalentCubicMetres()) <= tolerance,
                "finite storm water inventory closes independently");
        return new SnowObservation(positive, bare);
    }

    private static void requireWarmDebitedInventories(V5S1SceneRequest request, Mesh mesh, Result history) {
        var initial = new HashMap<String, com.geolab.worldgen.natural.SparseLandscapeEvolution.Node>();
        mesh.nodes().forEach(n -> initial.put(n.id(), n));
        var dry = history.history().stream().filter(e -> e.epochId().equals("terminal-dry-debris-adjustment")).findFirst().orElseThrow();
        var before = new HashMap<String, NodeState>(); dry.before().forEach(n -> before.put(n.id(), n));
        var released = new HashMap<String, Double>();
        for (Transfer t : history.transfers()) if (t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE) {
            check(t.epochId().equals(dry.epochId()), "source debit belongs to the declared dry epoch");
            released.merge(t.fromId(), t.solidCubicMetres(), Double::sum);
        }
        check(!released.isEmpty(), "canonical finite sources participate in actual evolution");
        for (NodeState after : dry.after()) {
            var n = initial.get(after.id());
            double thickness = V5S1Lithology.at(request.seed(), n.xMetres(), n.zMetres())
                    == V5S1Lithology.RESISTANT_GRANITE ? 1 : 4;
            double basal = n.bedrockYMetres() - thickness;
            double amount = released.getOrDefault(n.id(), 0.0);
            check(amount / n.areaSquareMetres() <= Math.max(0, before.get(n.id()).bedrockYMetres() - basal) + 1e-9,
                    "warm-period loss is debited before dry failure can spend a fixed source inventory");
            check(Math.abs((before.get(n.id()).bedrockYMetres() - after.bedrockYMetres()) * n.areaSquareMetres() - amount)
                            <= Math.max(1e-7, amount * 1e-8), "dry rock geometry equals the observed source debit");
        }
    }

    private static void requireDrainageHistory(Mesh mesh, Result history) {
        check(history.history().size() == 4, "four fixed physical epochs");
        var neighbors = new HashMap<String, Set<String>>();
        for (var e : mesh.edges()) connect(neighbors, e.a(), e.b());
        for (var e : mesh.routingOnlyEdges()) connect(neighbors, e.a(), e.b());
        for (var epoch : history.history()) {
            check(epoch.complete(), "each physical epoch is complete");
            for (var states : List.of(epoch.before(), epoch.after())) {
                var drained = new HashSet<String>();
                var ordered = new ArrayList<>(states);
                var byId = new HashMap<String, NodeState>(); states.forEach(n -> byId.put(n.id(), n));
                ordered.sort(Comparator.comparingDouble(NodeState::surfaceYMetres).thenComparing(NodeState::id));
                for (var n : ordered) {
                    boolean outlet = mesh.ports().stream().anyMatch(p -> p.allowWaterExport()
                            && p.inside().nodeId().equals(n.id()) && p.externalSurfaceYMetres() < n.surfaceYMetres());
                    boolean downstream = neighbors.getOrDefault(n.id(), Set.of()).stream()
                            .anyMatch(id -> drained.contains(id) && byId.get(id).surfaceYMetres() < n.surfaceYMetres());
                    check(n.retainedRunoffCubicMetres() == 0 && (outlet || downstream),
                            "epoch endpoint drains strictly downhill without retained runoff");
                    drained.add(n.id());
                }
            }
        }
    }

    private static void connect(Map<String, Set<String>> graph, String a, String b) {
        graph.computeIfAbsent(a, ignored -> new HashSet<>()).add(b);
        graph.computeIfAbsent(b, ignored -> new HashSet<>()).add(a);
    }

    private static double failureVolume(Result history) {
        return history.transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(Transfer::solidCubicMetres).sum();
    }

    private static byte[] encodedWithModel(V5S1Scene scene, String model) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            var r = scene.request();
            out.writeInt(0x47563531); out.writeUTF(model);
            out.writeLong(r.seed()); out.writeInt(r.width()); out.writeInt(r.depth()); out.writeDouble(r.cellSizeMetres());
            out.writeDouble(r.baseElevationMetres()); out.writeDouble(r.rainfallMetresPerYear()); out.writeDouble(r.durationYears());
            out.writeInt(r.outletX()); out.writeInt(r.outletZ()); out.writeUTF(scene.fingerprint());
        }
        return bytes.toByteArray();
    }

    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }
    private static void cancelled(CheckedAction action, String message) throws Exception {
        try { action.run(); } catch (PlanningCancellation.Cancelled expected) { checks++; return; }
        throw new AssertionError("v35 cancellation failed: " + message);
    }
    private static void rejects(CheckedAction action, String message) throws Exception {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | IOException expected) { checks++; return; }
        throw new AssertionError("v35 expected rejection: " + message);
    }
    private static void check(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError("v35 NO_GO: " + message);
    }
}
