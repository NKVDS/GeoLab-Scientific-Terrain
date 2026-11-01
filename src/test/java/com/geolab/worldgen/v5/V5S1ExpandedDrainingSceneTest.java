package com.geolab.worldgen.v5;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Result;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/** Fixed 512 m low-supply scene. Numerical evidence only; no native-world or calibration claim. */
public final class V5S1ExpandedDrainingSceneTest {
    private static int checks;

    private V5S1ExpandedDrainingSceneTest() {}

    public static void main(String[] args) throws Exception {
        String model = V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION;
        var request = V5S1SceneGenerator.defaultRequestForModel(model, 73);
        check(request.equals(new V5S1SceneRequest(73, 33, 33, 16, 1000, .8, 1000, 32, 16)),
                "v36 owns the explicit 512 m default recipe");
        for (String oldModel : List.of(V5S1SceneGenerator.MODEL_VERSION,
                V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION,
                V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION,
                V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION)) {
            check(V5S1SceneGenerator.defaultRequestForModel(oldModel, 73).equals(V5S1SceneRequest.defaultScene(73)),
                    "old model retains its exact 17 by 17 default recipe");
        }
        rejects(() -> V5S1SceneGenerator.defaultRequestForModel("unsupported", 73),
                "unknown model cannot silently inherit a creation recipe");

        Mesh original = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        String oldDrainage = drainage(original);
        check(oldDrainage.contains("29:16"), "unmodified expanded v26 retains its reproduced initial sink");
        var profile = V5S1DrainageConstrainedMainProfile.create(request, original);
        Mesh mesh = V5S1SceneGenerator.initialMeshForModel(model, request);
        requireProfile(request, original, profile, mesh);
        var scene = V5S1SceneGenerator.generateExpandedDrainingSnow(request);
        scene.history().requireComplete();
        V5S1Checks.requireC1(scene);
        var failure = V5S1SceneGenerator.dryFailureForModel(model, request, mesh);
        V5S1Checks.requireC1(scene, mesh, V5S1SceneGenerator.plan(request), failure);
        check(failure.parameters().maximumEventsPerSweep() == 256,
                "expansion does not increase the source-event budget");
        for (Node n : mesh.nodes()) {
            double depth = V5S1Lithology.at(request.seed(), n.xMetres(), n.zMetres())
                    == V5S1Lithology.RESISTANT_GRANITE ? 1 : 4;
            check(failure.basalYByNodeId().get(n.id()) == n.bedrockYMetres() - depth,
                    "fixed absolute source inventory derives from inherited lithology");
        }
        long failureEvents = scene.history().transfers().stream()
                .filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE).count();
        check(failureEvents == 0, "fixed expanded scenario is a zero-failure negative control");
        check(scene.history().transfers().stream().filter(t -> t.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
                .mapToDouble(t -> t.solidCubicMetres()).sum() == 0,
                "no collapse supply is invented for the expanded low-supply scene");
        requireDrainageHistory(mesh, scene.history());
        requireIndependentBudgets(request, mesh, scene.history());
        for (var e : mesh.edges()) requireLooseStability(scene.history(), e.a(), e.b(), e.distanceMetres());
        for (var e : mesh.routingOnlyEdges()) requireLooseStability(scene.history(), e.a(), e.b(), e.distanceMetres());

        var mapped = V5S1BlockMapper.map(scene);
        check(mapped.size() == 263_169, "complete inclusive 513 by 513 solid lattice");
        V5S1Checks.requireC2(scene, mapped);
        int[] snowCounts = requireSnowInventory(scene);
        requireBoundaryAndSpawn(scene);
        var water = V5S1FinalWater.solve(scene);
        water.requireComplete();
        check(water.parentFingerprint().equals(scene.fingerprint())
                && water.finalGeometryFingerprint().equals(scene.reconstruction().finalField().fingerprint()),
                "modern water is bound to this expanded final field");
        check(V5S1FinalWater.snowRunoffReceipts(scene).isEmpty()
                && water.lakes().isEmpty() && water.wetTriangles().isEmpty() && water.exports().isEmpty()
                && water.ledger().retainedFiniteVolumeInputCubicMetres() == 0
                && water.ledger().newReceiptInputCubicMetres() == 0
                && water.ledger().continuousTriangleStorageCubicMetres() == 0
                && water.ledger().finalExportCubicMetres() == 0 && water.ledger().residualCubicMetres() == 0,
                "cold expanded event has no unrepresented modern liquid inventory");
        var limitedWater = SparseFinalWaterVoxelPlan.compile(water, new StagedMetrePatch.Bounds(0, 0, 512, 512),
                new SparseFinalWaterVoxelPlan.Limits(100_000, 1_000_000, 2_000_000));
        check(limitedWater.plan().isEmpty() && limitedWater.reason() == SparseFinalWaterVoxelPlan.Reason.STRUCTURE_LIMIT
                && limitedWater.workConsumed() == 1,
                "the existing wet footprint budget still rejects 512 squared before allocation");

        // The same fixed profile with the old 4 m inventory is physically identical here precisely
        // because no source failed. Do not misreport mere parameter fingerprints as a source effect.
        var uniformControl = V5S1SceneGenerator.generateExperimentalDrainageConstrainedMainProfile(request);
        check(scene.history().initialNodes().equals(uniformControl.history().initialNodes())
                && scene.history().nodes().equals(uniformControl.history().nodes())
                && scene.history().transfers().equals(uniformControl.history().transfers())
                && scene.history().waterTransfers().equals(uniformControl.history().waterTransfers()),
                "zero-failure source inventory has no invented physical effect against the v30 uniform control");

        byte[] bytes = V5S1Archive.write(scene);
        requireSameScene(scene, V5S1Archive.read(bytes, model));
        var prepared = V5S1Archive.prepare(scene);
        check(prepared.sizeBytes() == bytes.length && prepared.sceneFingerprint().equals(scene.fingerprint()),
                "prepared expanded recipe owns the correct scene");
        byte[] copy = prepared.copyBytes(); copy[0] ^= 1;
        check(Arrays.equals(bytes, prepared.copyBytes()), "expanded recipe is not aliased to caller-owned bytes");
        rejects(() -> V5S1Archive.read(bytes, V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION),
                "v35 stamp cannot claim a v36 archive");
        byte[] wrongHash = bytes.clone();
        wrongHash[wrongHash.length - 1] = (byte) (wrongHash[wrongHash.length - 1] == '0' ? '1' : '0');
        rejects(() -> V5S1Archive.read(wrongHash, model), "a well-formed wrong hash cannot bypass reconstruction");
        var small = V5S1SceneRequest.defaultScene(73);
        var changed = new V5S1SceneRequest(73, 33, 33, 16, 1001, .8, 1000, 32, 16);
        for (var foreign : List.of(small, changed)) {
            rejects(() -> V5S1SceneGenerator.generateExpandedDrainingSnow(foreign),
                    "v36 cannot generate a noncanonical creation recipe");
            rejects(() -> V5S1SceneGenerator.initialMeshForModel(model, foreign),
                    "C1 reconstruction cannot accept a noncanonical v36 mesh");
            rejects(() -> V5S1Archive.read(encoded(scene, foreign), model),
                    "archive reconstruction cannot reinterpret v36 with an old or foreign request");
        }
        cancelled(() -> V5S1SceneGenerator.generateExpandedDrainingSnow(request, () -> true),
                "entry cancellation publishes no expanded scene");
        var sawEvolution = new AtomicBoolean();
        cancelled(() -> PlanningCancellation.run(() -> {
            boolean active = Arrays.stream(Thread.currentThread().getStackTrace())
                    .anyMatch(f -> f.getClassName().equals("com.geolab.worldgen.natural.SparseLandscapeEvolution"));
            if (active) sawEvolution.set(true);
            return active;
        }, () -> {
            try { return V5S1Archive.read(bytes, model); }
            catch (IOException invalid) { throw new IllegalStateException(invalid); }
        }), "cancellation during actual expanded terrain reconstruction propagates");
        check(sawEvolution.get(), "archive retry test reaches the real 512 m evolution");
        requireSameScene(scene, V5S1Archive.read(bytes, model));
        requireSameScene(scene, V5S1SceneGenerator.generateModel(model, request));
        var old = V5S1SceneGenerator.generateHeterogeneousSnow(small);
        check(old.fingerprint().equals("7201a6c69dd954c6ccd19868d4174125261997df44358cb73c6f7876dc90699a"),
                "the existing v35 default scene remains immutable");
        if (args.length > 0) exportSection(scene, Path.of(args[0]));
        System.out.println("V36_EXPANDED scene=" + scene.fingerprint() + " snow=" + scene.snow().fingerprint()
                + " archive_bytes=" + bytes.length + " scale=" + profile.scale() + " peak_m=" + profile.peak()
                + " solver_nodes=" + mesh.nodes().size() + " mapped_columns=" + mapped.size()
                + " failure_events=" + failureEvents + " failure_m3=0.0"
                + " snow_cells=" + scene.snow().cells().size() + " positive_snow=" + snowCounts[0]
                + " bare_snow=" + snowCounts[1] + " snow_work=" + scene.snow().workConsumed()
                + " solid_residual=" + scene.history().solidBalance().residualCubicMetres()
                + " water_residual=" + scene.history().waterBalance().residualCubicMetres());
        System.out.println("V36_NUMERIC_OK checks=" + checks + " actual_world=false client=false calibrated=false");
    }

    private static void requireProfile(V5S1SceneRequest request, Mesh original,
                                       V5S1DrainageConstrainedMainProfile.Candidate profile, Mesh mesh) {
        check(Math.abs(profile.scale() - .4621776787267238) < 1e-12
                && Math.abs(profile.peak() - .43791593882720664) < 1e-10
                && profile.scale() >= .25 && profile.scale() <= 1 && profile.peak() >= .25,
                "fixed meaningful profile amplitude is unchanged from the independent feasibility case");
        check(mesh.context().parentId().equals(V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION)
                && mesh.nodes().equals(profile.mesh().nodes()) && mesh.edges().equals(original.edges())
                && mesh.routingOnlyEdges().equals(original.routingOnlyEdges())
                && mesh.boundaryNodeIds().equals(original.boundaryNodeIds()),
                "only inherited geometry and identity change; topology and control volumes are retained");
        var host = new HashMap<String, Node>(); profile.host().nodes().forEach(n -> host.put(n.id(), n));
        var result = new HashMap<String, Node>(); mesh.nodes().forEach(n -> result.put(n.id(), n));
        for (Node old : original.nodes()) {
            var h = host.get(old.id()); var n = result.get(old.id());
            double requested = V5S1InheritedMainProfile.loweringMetres(request,
                    old.xMetres() / request.cellSizeMetres(), old.zMetres() / request.cellSizeMetres());
            check(h.bedrockYMetres() == old.bedrockYMetres() + requested
                    && Math.abs(h.bedrockYMetres() - n.bedrockYMetres() - profile.scale() * requested) <= 1e-10
                    && old.areaSquareMetres() == n.areaSquareMetres() && old.parameters().equals(n.parameters())
                    && old.rainfallMetresPerYear() == n.rainfallMetresPerYear()
                    && old.runoffFraction() == n.runoffFraction() && old.porosity() == n.porosity(),
                    "bounded initial lowering retains materials, forcing and source geometry");
        }
        check(profile.witnesses().size() == mesh.nodes().size() - 1, "every non-outlet node has a profile witness");
        profile.witnesses().forEach((id, witness) -> {
            double initial = host.get(id).surfaceYMetres() - host.get(witness.receiver()).surfaceYMetres();
            double after = result.get(id).surfaceYMetres() - result.get(witness.receiver()).surfaceYMetres();
            boolean adjacent = mesh.edges().stream().anyMatch(e -> links(e.a(), e.b(), id, witness.receiver()))
                    || mesh.routingOnlyEdges().stream().anyMatch(e -> links(e.a(), e.b(), id, witness.receiver()));
            check(adjacent && initial == witness.drop() && initial > 0 && after > 0 && after + 1e-10 >= .5 * initial,
                    "actual graph edge retains at least half of its original strict descent");
        });
        check(drainage(profile.host()).equals("complete") && drainage(mesh).equals("complete"),
                "both unlowered host and capped profile drain independently");
        check(mesh.ports().size() == original.ports().size(), "no outlet was added to repair drainage");
        for (int i = 0; i < mesh.ports().size(); i++) {
            var a = original.ports().get(i); var b = mesh.ports().get(i);
            check(a.id().equals(b.id()) && a.inside().equals(b.inside()) && a.outside().equals(b.outside())
                    && a.mode() == b.mode() && a.supportEvidence().equals(b.supportEvidence())
                    && a.externalSurfaceYMetres() == b.externalSurfaceYMetres()
                    && a.allowWaterExport() == b.allowWaterExport() && a.allowSolidExport() == b.allowSolidExport()
                    && a.sourceSolidCubicMetres() == b.sourceSolidCubicMetres()
                    && a.inflowWaterCubicMetresPerSecond() == b.inflowWaterCubicMetresPerSecond(),
                    "original physical exterior is retained apart from its version contract");
        }
    }

    private static boolean links(String a, String b, String u, String v) {
        return a.equals(u) && b.equals(v) || a.equals(v) && b.equals(u);
    }

    private static String drainage(Mesh mesh) {
        try { V5S1InheritedTributaries.referenceCatchmentArea(mesh); return "complete"; }
        catch (IllegalStateException invalid) { return invalid.getMessage(); }
    }

    private static void requireDrainageHistory(Mesh mesh, Result history) {
        var graph = new HashMap<String, Set<String>>();
        for (var e : mesh.edges()) connect(graph, e.a(), e.b());
        for (var e : mesh.routingOnlyEdges()) connect(graph, e.a(), e.b());
        check(history.history().size() == 4, "unchanged four-stage chronology");
        for (var epoch : history.history()) {
            check(epoch.complete(), "each physical epoch completes under the existing budget");
            for (var states : List.of(epoch.before(), epoch.after())) {
                var byId = new HashMap<String, NodeState>(); states.forEach(n -> byId.put(n.id(), n));
                var ordered = new ArrayList<>(states);
                ordered.sort(Comparator.comparingDouble(NodeState::surfaceYMetres).thenComparing(NodeState::id));
                var drained = new HashSet<String>();
                for (var n : ordered) {
                    boolean outlet = mesh.ports().stream().anyMatch(p -> p.allowWaterExport()
                            && p.inside().nodeId().equals(n.id()) && p.externalSurfaceYMetres() < n.surfaceYMetres());
                    boolean downhill = graph.getOrDefault(n.id(), Set.of()).stream()
                            .anyMatch(id -> drained.contains(id) && byId.get(id).surfaceYMetres() < n.surfaceYMetres());
                    check(n.retainedRunoffCubicMetres() == 0 && (outlet || downhill),
                            "every epoch endpoint has a strict descending path with no retained runoff");
                    drained.add(n.id());
                }
            }
        }
    }

    private static void connect(Map<String, Set<String>> graph, String a, String b) {
        graph.computeIfAbsent(a, ignored -> new HashSet<>()).add(b);
        graph.computeIfAbsent(b, ignored -> new HashSet<>()).add(a);
    }

    private static void requireIndependentBudgets(V5S1SceneRequest request, Mesh mesh, Result history) {
        double cut = 0, stock = 0, mobile = 0, rain = 0, runoff = 0;
        for (Node n : mesh.nodes()) {
            var end = history.node(n.id());
            cut += (n.bedrockYMetres() - end.bedrockYMetres()) * n.areaSquareMetres();
            stock += end.sedimentBulkThicknessMetres() * n.areaSquareMetres() * (1 - n.porosity());
            mobile += end.mobileSolidCubicMetres();
            double localRain = n.areaSquareMetres() * n.rainfallMetresPerYear() * request.durationYears();
            rain += localRain; runoff += localRain * n.runoffFraction();
        }
        double export = history.transfers().stream().filter(t -> t.kind() == TransferKind.BOUNDARY_EXPORT)
                .mapToDouble(t -> t.solidCubicMetres()).sum();
        check(history.transfers().stream().noneMatch(t -> t.kind() == TransferKind.BOUNDARY_IMPORT),
                "expanded scene has no imported solid supply");
        double tolerance = Math.max(1e-6, cut * 1e-8);
        check(Math.abs(cut - stock - mobile - export) <= tolerance
                && Math.abs(cut - history.solidBalance().detachedBedrockCubicMetres()) <= tolerance
                && Math.abs(stock - history.solidBalance().finalSedimentCubicMetres()) <= tolerance,
                "independent geometric solid stocks and boundary exports close");
        var water = history.waterBalance(); double wetTolerance = Math.max(1e-6, rain * 1e-8);
        check(water.retainedRunoffCubicMetres() == 0 && water.boundaryInflowCubicMetres() == 0
                && Math.abs(rain - water.rainfallCubicMetres()) <= wetTolerance
                && Math.abs(runoff - water.runoffCubicMetres()) <= wetTolerance
                && Math.abs(runoff - water.outletExportCubicMetres()) <= wetTolerance
                && Math.abs((rain - runoff) - water.nonRunoffCubicMetres()) <= wetTolerance,
                "independent forcing integral accounts for all historical runoff and export");
    }

    private static void requireLooseStability(Result history, String a, String b, double distance) {
        var x = history.node(a); var y = history.node(b);
        var donor = x.surfaceYMetres() >= y.surfaceYMetres() ? x : y;
        check(donor.sedimentBulkThicknessMetres() <= 1e-7
                || Math.abs(x.surfaceYMetres() - y.surfaceYMetres()) - .7 * distance <= 1e-7 + 1e-10,
                "final loose sediment is stable on both graph edge families");
    }

    private static int[] requireSnowInventory(V5S1Scene scene) {
        var snow = scene.snow(); int positive = 0, bare = 0;
        check(snow.modelVersion().equals(V5S1SnowSnapshot.SHELTERED_MODEL)
                && snow.forcing().equals(V5S1SnowSnapshot.Forcing.development(scene.request()))
                && snow.cells().size() == 262_144 && snow.workConsumed() <= 40_000_000,
                "expanded sheltered snow remains within the original event admission");
        snow.requireBound(scene.request(), scene.history().fingerprint(), scene.reconstruction().finalField().fingerprint());
        double snowfall = 0, retained = 0, melt = 0, realized = 0, remainder = 0;
        for (int i = 0; i < snow.cells().size(); i++) {
            var c = snow.cells().get(i);
            check(c.x() == i % 512 && c.z() == i / 512 && c.layers() >= 0 && c.layers() <= 8
                    && Math.abs(c.localWaterEquivalentMetres() + c.receivedWaterEquivalentMetres()
                            - c.retainedWaterEquivalentMetres() - c.meltWaterEquivalentMetres()) < 1e-12,
                    "each expanded metre snow stock has a finite local and incoming source");
            if (c.layers() > 0) positive++; else bare++;
            snowfall += c.snowfallWaterEquivalentMetres(); retained += c.retainedWaterEquivalentMetres();
            melt += c.meltWaterEquivalentMetres(); realized += c.layers() / 8.0;
            remainder += c.unrepresentedSnowDepthMetres();
        }
        check(positive > 0 && bare > 0, "expanded snow and exposed ground both have actual witnesses");
        double p = snow.forcing().precipitationWaterEquivalentMetres() * snow.cells().size();
        double tolerance = Math.max(1e-9, p * 1e-9); var ledger = snow.ledger();
        check(Math.abs(ledger.precipitationWaterEquivalentCubicMetres() - p) <= tolerance
                && Math.abs(ledger.rainWaterEquivalentCubicMetres() - p + snowfall) <= tolerance
                && Math.abs(ledger.retainedWaterEquivalentCubicMetres() - retained) <= tolerance
                && Math.abs(ledger.meltWaterEquivalentCubicMetres() - melt) <= tolerance
                && Math.abs(ledger.realizedSnowCubicMetres() - realized) <= tolerance
                && Math.abs(ledger.unrepresentedSnowCubicMetres() - remainder) <= tolerance
                && Math.abs(retained * 1000 / snow.forcing().snowDensityKilogramsPerCubicMetre() - realized - remainder) <= tolerance
                && Math.abs(p - ledger.rainWaterEquivalentCubicMetres() - melt - retained
                        - ledger.boundaryWindExportWaterEquivalentCubicMetres() - ledger.suspendedWaterEquivalentCubicMetres()) <= tolerance,
                "expanded storm, retained water and integer snow geometry close independently");
        return new int[]{positive, bare};
    }

    private static void requireBoundaryAndSpawn(V5S1Scene scene) {
        // Reuse the frozen v2 continuation's existing <=2 m continuous/integer
        // seam contract. Its edge anchor is quantized to whole metres.
        var ring = new java.util.LinkedHashMap<String, int[]>();
        for (int t = -256; t <= 256; t++) {
            ring.put(t + ":-256", new int[]{t, -256, 0, -1});
            ring.put(t + ":256", new int[]{t, 256, 0, 1});
            ring.put("-256:" + t, new int[]{-256, t, -1, 0});
            ring.put("256:" + t, new int[]{256, t, 1, 0});
        }
        double maximumContinuousJump = 0;
        int maximumIntegerJump = 0;
        for (int[] edge : ring.values()) {
            var column = V5S1BlockMapper.worldColumn(scene, edge[0], edge[1]).orElseThrow();
            check(V5S1PlayableContinuation.column(scene, edge[0], edge[1]).equals(column),
                    "expanded finite field remains authoritative at each actual domain edge");
            int x = edge[0] + edge[2];
            int z = edge[1] + edge[3];
            check(V5S1BlockMapper.worldColumn(scene, x, z).isEmpty(), "first exterior metre is outside the science field");
            var outer = V5S1PlayableContinuation.column(scene, x, z);
            double innerHeight = column.surfaceY() + column.surfaceQuantizationMetres();
            double outerHeight = outer.surfaceY() + outer.surfaceQuantizationMetres();
            double jump = Math.abs(innerHeight - outerHeight);
            int integerJump = Math.abs(column.surfaceY() - outer.surfaceY());
            check(jump <= 2 && integerJump <= 2,
                    "expanded seam retains the existing continuous and integer v2 continuation bounds");
            maximumContinuousJump = Math.max(maximumContinuousJump, jump);
            maximumIntegerJump = Math.max(maximumIntegerJump, integerJump);
        }
        System.out.println("V36_BOUNDARY columns=" + ring.size() + " max_continuous_jump_m="
                + maximumContinuousJump + " max_integer_jump=" + maximumIntegerJump + " inherited_limit_m=2");
        boolean spawn = false;
        for (int radius = 0; radius <= 32 && !spawn; radius++) for (int z = -radius; z <= radius && !spawn; z++)
            for (int x = -radius; x <= radius; x++) {
                if (Math.max(Math.abs(x), Math.abs(z)) != radius) continue;
                var column = V5S1BlockMapper.worldColumn(scene, x, z).orElseThrow();
                if (column.snowLayers() == 0) { spawn = true; break; }
            }
        check(spawn, "unchanged central 32 m spawn search has a bare-ground candidate");
    }

    private static void requireSameScene(V5S1Scene expected, V5S1Scene actual) {
        check(expected.fingerprint().equals(actual.fingerprint())
                && expected.history().fingerprint().equals(actual.history().fingerprint())
                && expected.columns().equals(actual.columns()) && expected.snow().cells().equals(actual.snow().cells())
                && expected.snow().fingerprint().equals(actual.snow().fingerprint()),
                "expanded history, final terrain and sheltered snow reconstruct exactly");
    }

    private static byte[] encoded(V5S1Scene scene, V5S1SceneRequest r) throws IOException {
        var bytes = new ByteArrayOutputStream();
        try (var out = new DataOutputStream(bytes)) {
            out.writeInt(0x47563531); out.writeUTF(scene.history().context().parentId());
            out.writeLong(r.seed()); out.writeInt(r.width()); out.writeInt(r.depth()); out.writeDouble(r.cellSizeMetres());
            out.writeDouble(r.baseElevationMetres()); out.writeDouble(r.rainfallMetresPerYear()); out.writeDouble(r.durationYears());
            out.writeInt(r.outletX()); out.writeInt(r.outletZ()); out.writeUTF(scene.fingerprint());
        }
        return bytes.toByteArray();
    }

    private static void exportSection(V5S1Scene scene, Path output) throws IOException {
        try (var writer = Files.newBufferedWriter(output)) {
            writer.write("x_m\tz_m\tbedrock_m\tsurface_m\tsnow_layers\n");
            for (int x = 0; x <= 512; x++) {
                var p = scene.reconstruction().finalField().sample(x, 256);
                writer.write(x + "\t256\t" + p.bedrockYMetres() + "\t" + p.surfaceYMetres()
                        + "\t" + scene.snow().layers(x, 256) + "\n");
            }
        }
    }

    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }
    private static void rejects(CheckedAction action, String reason) throws Exception {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException | IOException expected) { checks++; return; }
        throw new AssertionError("v36 rejection missing: " + reason);
    }
    private static void cancelled(CheckedAction action, String reason) throws Exception {
        try { action.run(); } catch (PlanningCancellation.Cancelled expected) { checks++; return; }
        throw new AssertionError("v36 cancellation missing: " + reason);
    }
    private static void check(boolean condition, String reason) {
        checks++;
        if (!condition) throw new AssertionError("v36 NO_GO: " + reason);
    }
}
