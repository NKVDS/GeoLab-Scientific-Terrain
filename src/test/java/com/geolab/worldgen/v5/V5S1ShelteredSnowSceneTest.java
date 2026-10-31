package com.geolab.worldgen.v5;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;

/** Numeric v33 snow admission, not native-world or client verification. */
public final class V5S1ShelteredSnowSceneTest {
    private V5S1ShelteredSnowSceneTest() {}
    public static void main(String[] args) throws Exception {
        var request = V5S1SceneRequest.defaultScene(73);
        var old = V5S1SceneGenerator.generateExperimentalFiniteSourceFill(request);
        var scene = V5S1SceneGenerator.generateShelteredSnow(request);
        var oldMesh = V5S1SceneGenerator.experimentalFiniteSourceFillInitialMesh(request);
        var mesh = V5S1SceneGenerator.initialMeshForModel(V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION, request);
        check(oldMesh.nodes().equals(mesh.nodes()) && oldMesh.edges().equals(mesh.edges())
                && oldMesh.routingOnlyEdges().equals(mesh.routingOnlyEdges())
                && oldMesh.boundaryNodeIds().equals(mesh.boundaryNodeIds()), "initial physics");
        check(old.history().initialNodes().equals(scene.history().initialNodes())
                && old.history().nodes().equals(scene.history().nodes())
                && old.history().transfers().equals(scene.history().transfers())
                && old.history().waterTransfers().equals(scene.history().waterTransfers())
                && old.history().solidBalance().equals(scene.history().solidBalance())
                && old.history().waterBalance().equals(scene.history().waterBalance())
                && old.history().planFingerprint().equals(scene.history().planFingerprint()), "physical history");
        var independently = V5S1SnowSnapshot.compileSheltered(request, scene.history().fingerprint(),
                scene.reconstruction().finalField(), V5S1SnowSnapshot.Forcing.development(request),
                V5S1SnowSnapshot.Limits.development());
        check(independently.fingerprint().equals(scene.snow().fingerprint())
                && independently.cells().equals(scene.snow().cells()), "independent v3 snow");
        V5S1Checks.requireC1(scene);
        V5S1Checks.requireC1(scene, mesh, V5S1SceneGenerator.plan(request),
                V5S1SceneGenerator.dryFailure(request, mesh, true, true));
        V5S1Checks.requireC2(scene, V5S1BlockMapper.map(scene));
        var reopened = V5S1Archive.read(V5S1Archive.write(scene));
        check(reopened.fingerprint().equals(scene.fingerprint())
                && reopened.snow().fingerprint().equals(scene.snow().fingerprint()), "v33 archive identity");
        var repeat = V5S1SceneGenerator.generateModel(V5S1SceneGenerator.SHELTERED_SNOW_MODEL_VERSION, request);
        check(repeat.fingerprint().equals(scene.fingerprint()), "v33 dispatch repeat");
        check(V5S1SceneGenerator.generateModel(V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION, request)
                .fingerprint().equals(old.fingerprint()), "v26 dispatch identity");
        check(V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.FINITE_BEDROCK_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.VARIABLE_TRIBUTARY_WIDTH_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.SECOND_ORDER_TRIBUTARY_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.CURVED_CENTRAL_TRUNK_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.MAIN_TRUNK_PROFILE_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.HANGING_VALLEY_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.VALLEY_FILL_MODEL_VERSION)
                && V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_FINITE_SOURCE_FILL_MODEL_VERSION)
                && !V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_RIDGE_SADDLE_MODEL_VERSION)
                && !V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_RAISED_RIDGE_SADDLE_MODEL_VERSION)
                && !V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_BUFFERED_RIDGE_SADDLE_MODEL_VERSION)
                && !V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_DRAINAGE_CONSTRAINED_MAIN_PROFILE_MODEL_VERSION)
                && !V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_CONSTRAINED_BUFFERED_RIDGE_SADDLE_MODEL_VERSION)
                && !V5S1SceneGenerator.isSupportedModel(V5S1SceneGenerator.EXPERIMENTAL_ALTERNATING_RIDGE_SADDLE_MODEL_VERSION), "old dispatch support");
        var v2ForNew = V5S1SnowSnapshot.compile(request, scene.history().fingerprint(), scene.reconstruction().finalField(),
                V5S1SnowSnapshot.Forcing.development(request), V5S1SnowSnapshot.Limits.development());
        var v3ForOld = V5S1SnowSnapshot.compileSheltered(request, old.history().fingerprint(), old.reconstruction().finalField(),
                V5S1SnowSnapshot.Forcing.development(request), V5S1SnowSnapshot.Limits.development());
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, scene.columns(), scene.history(), scene.reconstruction(), v2ForNew)), "v2 on v33");
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, old.columns(), old.history(), old.reconstruction(), v3ForOld)), "v3 on v26");
        var foreign = V5S1SnowSnapshot.compileSheltered(request, "foreign", scene.reconstruction().finalField(),
                V5S1SnowSnapshot.Forcing.development(request), V5S1SnowSnapshot.Limits.development());
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, scene.columns(), scene.history(), scene.reconstruction(), foreign)), "foreign snow");
        var forcing = V5S1SnowSnapshot.Forcing.development(request);
        var dryForcing = new V5S1SnowSnapshot.Forcing(0, forcing.stormTemperatureCelsius(),
                forcing.thawTemperatureCelsius(), forcing.referenceElevationMetres(), forcing.lapseKelvinPerMetre(),
                forcing.thawDays(), forcing.meltWaterEquivalentMetresPerKelvinDay(),
                forcing.snowDensityKilogramsPerCubicMetre(), forcing.windAzimuthRadians(), forcing.mobileFraction(),
                forcing.fetchMetres(), forcing.solarAzimuthRadians(), forcing.solarElevationRadians(), forcing.horizonDistanceMetres());
        var drySnow = V5S1SnowSnapshot.compileSheltered(request, scene.history().fingerprint(),
                scene.reconstruction().finalField(), dryForcing, V5S1SnowSnapshot.Limits.development());
        var foreignForcingScene = new V5S1Scene(request, scene.columns(), scene.history(), scene.reconstruction(), drySnow);
        rejects(() -> V5S1Checks.requireC1(foreignForcingScene), "foreign forcing");
        rejects(() -> V5S1Archive.write(foreignForcingScene), "non-reconstructible archive forcing");
        var small = new V5S1SceneRequest(73, 5, 5, 4, 1000, 0, 1, 4, 2);
        var partial = V5S1SnowSnapshot.compileSheltered(small, scene.history().fingerprint(), scene.reconstruction().finalField(),
                V5S1SnowSnapshot.Forcing.development(request), V5S1SnowSnapshot.Limits.development());
        rejects(() -> V5S1Checks.requireC1(new V5S1Scene(request, scene.columns(), scene.history(), scene.reconstruction(), partial)), "partial snow");
        int width = V5S1BlockMapper.extentBlocks(request.width(), request.cellSizeMetres());
        boolean[] increase = new boolean[scene.snow().cells().size()]; int changed = 0;
        for (int i = 0; i < increase.length; i++) {
            int before = old.snow().cells().get(i).layers(), after = scene.snow().cells().get(i).layers();
            if (before != after) changed++;
            increase[i] = after > before;
        }
        var observation = observe(increase, width, scene.snow().cells());
        String witness = "none";
        if (observation.witness() >= 0) {
            int i = observation.witness(), x = i % width, z = i / width;
            int worldX = x - width / 2, worldZ = z - width / 2;
            var column = V5S1BlockMapper.worldColumn(scene, worldX, worldZ).orElseThrow();
            check(column.x() == x && column.z() == z, "world mapping");
            witness = "local=" + x + ":" + z + " world_tp=" + worldX + ":" + (column.surfaceY() + 2)
                    + ":" + worldZ + " layers=" + old.snow().cells().get(i).layers() + "->" + scene.snow().cells().get(i).layers()
                    + " adjacent_control=" + observation.control() % width + ":" + observation.control() / width;
        }
        System.out.println("V33_SNOW model=" + scene.history().context().parentId() + " scene=" + scene.fingerprint()
                + " snow=" + scene.snow().fingerprint() + " changed=" + changed + " largest=" + observation.largest()
                + " witness=" + witness + " old_ledger=" + old.snow().ledger() + " new_ledger=" + scene.snow().ledger());
        check(changed >= 64 && observation.largest() >= 32 && observation.witness() >= 0, "fixed snow evidence");
        System.out.println("V33_NUMERIC_OK actual_world=false client=false calibrated=false");
    }

    private record Observation(int largest, int witness, int control) {}
    private static Observation observe(boolean[] increased, int width, List<V5S1SnowSnapshot.Cell> cells) {
        boolean[] seen = new boolean[increased.length]; int largest = 0, witness = -1, control = -1;
        for (int i = 0; i < increased.length; i++) if (increased[i] && !seen[i]) {
            var queue = new ArrayDeque<Integer>(); var component = new ArrayList<Integer>(); queue.add(i); seen[i] = true;
            while (!queue.isEmpty()) {
                int p = queue.remove(), x = p % width, z = p / width; component.add(p);
                for (int next : neighbours(x, z, width)) if (increased[next] && !seen[next]) { seen[next] = true; queue.add(next); }
            }
            largest = Math.max(largest, component.size());
            if (component.size() < 32 || witness >= 0) continue;
            for (int p : component) {
                int x = p % width, z = p / width;
                if (x < 16 || z < 16 || x >= width - 16 || z >= width - 16) continue;
                for (int n : neighbours(x, z, width)) if (cells.get(n).layers() == 0 && cells.get(n).solarExposure() > .8) {
                    witness = p; control = n; break;
                }
                if (witness >= 0) break;
            }
        }
        return new Observation(largest, witness, control);
    }
    private static List<Integer> neighbours(int x, int z, int width) {
        var values = new ArrayList<Integer>(4);
        if (x > 0) values.add(z * width + x - 1); if (x + 1 < width) values.add(z * width + x + 1);
        if (z > 0) values.add((z - 1) * width + x); if (z + 1 < width) values.add((z + 1) * width + x);
        return values;
    }
    private static void check(boolean ok, String reason) { if (!ok) throw new AssertionError("v33 NO_GO: " + reason); }
    @FunctionalInterface private interface CheckedAction { void run() throws Exception; }
    private static void rejects(CheckedAction action, String reason) throws Exception {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError("v33 NO_GO: " + reason);
    }
}
