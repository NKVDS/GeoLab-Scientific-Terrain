package com.geolab.worldgen.v5;

import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.List;

/** Exact dry omission controls; the wet native voxel budget is intentionally unchanged. */
public final class V5S1DryWaterBindingTest {
    private static int checks;
    private V5S1DryWaterBindingTest() {}

    public static void main(String[] args) {
        var legacyRequest = V5S1SceneRequest.defaultScene(73);
        var legacy = V5S1SceneGenerator.generateHeterogeneousSnow(legacyRequest);
        var legacyWater = V5S1FinalWater.solve(legacy);
        check(V5S1FinalWater.isExactlyDry(legacy, legacyWater), "legacy cold scene has an exact empty modern inventory");
        var limits = new SparseFinalWaterVoxelPlan.Limits(100_000, 2_000_000, 12_000_000);
        var oldPlan = SparseFinalWaterVoxelPlan.compile(legacyWater,
                new StagedMetrePatch.Bounds(0, 0, 256, 256), limits).requireComplete();
        check(oldPlan.accounting().fullUnitVoxelCubes() == 0
                        && oldPlan.accounting().observedContinuousWaterCubicMetres() == 0,
                "legacy quantization and exact-dry omission both supply no native water");

        var foreign = V5S1SceneGenerator.generateShelteredSnow(legacyRequest);
        rejects(() -> V5S1FinalWater.isExactlyDry(legacy, V5S1FinalWater.solve(foreign)),
                "foreign scene's complete dry result cannot authorize omission");
        var mesh = V5S1SceneGenerator.initialMeshForModel(legacy.history().context().parentId(), legacyRequest);
        var unknown = SparseFinalHydrology.solveBound(legacy.fingerprint(), mesh,
                V5S1SceneGenerator.plan(legacyRequest), legacy.history(), legacy.reconstruction(), List.of(),
                V5S1FinalWater.boundarySupports(legacy, mesh), new SparseFinalHydrology.Limits(1, 1, 1, 1, 1e-10, 6143));
        check(unknown.status() == SparseFinalHydrology.Status.UNKNOWN, "resource-limited dry solve remains UNKNOWN");
        rejects(() -> V5S1FinalWater.isExactlyDry(legacy, unknown), "UNKNOWN cannot take the dry shortcut");

        var receipt = new SparseFinalHydrology.WaterReceipt("dry-omission-positive-input", "modern/dry-omission-control",
                legacy.fingerprint(), legacy.reconstruction().finalField().fingerprint(),
                "independent-bounded-positive-input", V5S1SceneGenerator.nodeId(16, 8), 1_000_000, 1_000_000,
                "positive outlet stock must not be discarded even if every drop is exported");
        var exported = V5S1FinalWater.solve(legacy, List.of(receipt));
        exported.requireComplete();
        check(exported.ledger().newReceiptInputCubicMetres() == 1_000_000
                        && exported.ledger().finalExportCubicMetres() == 1_000_000
                        && exported.wetTriangles().isEmpty() && exported.lakes().isEmpty(),
                "positive control is complete with no standing water but nonzero input/export");
        check(!V5S1FinalWater.isExactlyDry(legacy, exported), "fully exported positive input is not an exact empty inventory");
        cancelled(() -> PlanningCancellation.run(() -> true, () -> V5S1FinalWater.isExactlyDry(legacy, legacyWater)),
                "dry omission observes cancellation before accepting a result");

        String model = V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION;
        var request = V5S1SceneGenerator.defaultRequestForModel(model, 73);
        check(request.equals(new V5S1SceneRequest(73, 33, 33, 16, 1000, .8, 1000, 32, 16)),
                "expanded canonical request is exact and model-owned");
        check(V5S1SceneGenerator.defaultRequestForModel(V5S1SceneGenerator.HETEROGENEOUS_SNOW_MODEL_VERSION, 73)
                .equals(legacyRequest), "legacy model retains its old canonical request");
        var expanded = V5S1SceneGenerator.generateModel(model, request);
        var expandedWater = V5S1FinalWater.solve(expanded);
        check(V5S1FinalWater.isExactlyDry(expanded, expandedWater), "expanded cold scene has a complete bound zero inventory");
        var oversized = SparseFinalWaterVoxelPlan.compile(expandedWater,
                new StagedMetrePatch.Bounds(0, 0, 512, 512), limits);
        check(oversized.plan().isEmpty() && oversized.reason() == SparseFinalWaterVoxelPlan.Reason.STRUCTURE_LIMIT,
                "the same 100000-column native wet-plan cap still rejects a 512m quantization request");
        rejects(() -> V5S1FinalWater.isExactlyDry(expanded, legacyWater),
                "smaller-domain dry proof cannot be reused for the expanded scene");
        System.out.println("V36_DRY_BINDING_OK checks=" + checks
                + " expanded_columns=262144 wet_column_limit=100000 complete_zero_inventory=true"
                + " actual_world=false client=false");
    }

    @FunctionalInterface private interface Action { void run(); }
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
    private static void rejects(Action action, String message) {
        try { action.run(); } catch (IllegalStateException | IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError(message);
    }
    private static void cancelled(Action action, String message) {
        try { action.run(); } catch (PlanningCancellation.Cancelled expected) { checks++; return; }
        throw new AssertionError(message);
    }
}
