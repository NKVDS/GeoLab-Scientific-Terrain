package com.geolab.worldgen.causal;

import com.geolab.worldgen.natural.GlobalPrimalNaturalHistory;
import com.geolab.worldgen.natural.GlobalPrimalSedimentSurface;
import java.nio.file.*;

/** Saved world -> actual geological producer -> fixed natural dependency
 * history -> exact source owner. Native registration/publication is separate. */
public final class CausalWorldParentExecutorTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        var manifest = CausalPrimalGeologicalSourceTest.flatFixture();
        Files.createDirectories(Path.of("work", "causal-migration-tests"));
        var root = Files.createTempDirectory(Path.of("work", "causal-migration-tests"), "parent-world-");
        GlobalPrimalNaturalHistory.Result first;
        CausalWorldParentExecutor closed;
        try (var owner = CausalWorldManifestStore.createNewWorld(root, manifest)) {
            var executor = CausalWorldParentExecutor.open(owner); closed = executor;
            var execution = executor.historyForChunk(0, 0); first = execution.history();
            check(first.status() == GlobalPrimalNaturalHistory.Status.COMPLETE, "Actual parent history refused: " + first.detail());
            check(first.sourceTrace().isPresent(), "Saved source trace policy not executed");
            check(first.finalNodes().values().stream().allMatch(n -> n.bedrockYMetres() == 2000), "Saved geological roof lost");
            check(execution.totalWork() == execution.supportAdmissionWork() + first.work().logicalWork()
                    && execution.totalWork() <= Math.min(manifest.dependencies().maximumLogicalWork(), manifest.inputs().maximumCombinedWork()),
                    "Support preparation omitted from total or exceeds combined work");
            var adjacent = executor.historyForChunk(-1, 0).history();
            check(adjacent.status() == GlobalPrimalNaturalHistory.Status.COMPLETE, "Adjacent negative-coordinate demand failed");
            int common = 0;
            for (var entry : first.finalNodes().entrySet()) if (adjacent.finalNodes().containsKey(entry.getKey())) {
                check(adjacent.finalNodes().get(entry.getKey()).equals(entry.getValue()), "Adjacent request changed shared physical node"); common++;
            }
            check(common > 0, "Original boundary nodes not shared");
            var outside = executor.historyForChunk(100, 0).history();
            check(outside.status() == GlobalPrimalNaturalHistory.Status.UNKNOWN && outside.finalNodes().isEmpty()
                    && outside.sourceTrace().isEmpty(), "Missing geological support became a boundary wall, fallback or partial result");
            check(executor.historyForChunk(0, 0).history().fingerprint().equals(first.fingerprint()), "Failed demand altered A-B-A history");
            check(!executor.nativeWorldPublicationAuthorized(), "Parent dependency closure became native installation authority");
            check(executor.manifestFingerprint().equals(manifest.fingerprint()), "Executor selected current UI defaults");
            var spatial = executor.sedimentForChunk(0,0);
            var program = spatial.surface().requireComplete();
            check(spatial.totalWork() == spatial.parent().totalWork() + spatial.supportPreparationWork() + spatial.surface().workConsumed()
                    && spatial.totalWork() <= Math.min(manifest.dependencies().maximumLogicalWork(), manifest.inputs().maximumCombinedWork()),
                    "Spatial stage reset or omitted combined request allowance");
            var observed = program.observe(new GlobalPrimalSedimentSurface.Window(0,0,16,16,1999,2001),
                    manifest.spatialPolicy().observation()).requireComplete();
            check(observed.bulkM3().isZero() && observed.sources().isEmpty(), "Dry flat control manufactured sediment");
            var failedSpatial = executor.sedimentForChunk(100,0);
            check(failedSpatial.surface().value().isEmpty() && failedSpatial.surface().reason().startsWith("PARENT_"),
                    "Spatial consumer accepted incomplete natural history");
        }
        boolean rejected = false;
        try { closed.historyForChunk(0, 0); } catch (IllegalStateException expected) { rejected = true; }
        check(rejected, "Closed world still executed demand");
        try (var owner = CausalWorldManifestStore.openExistingWorld(root)) {
            var reopened = CausalWorldParentExecutor.open(owner).historyForChunk(0, 0).history();
            check(reopened.fingerprint().equals(first.fingerprint()), "Disk reopen selected a different parent history");
            check(CausalWorldParentExecutor.open(owner).sedimentForChunk(0,0).surface().requireComplete().nodeGeometry().size() > 0,
                    "Disk reopen lost original source-roof reconstruction");
        }
        System.out.println("CAUSAL_WORLD_PARENT_EXECUTOR_OK checks=" + checks
                + " saved_geological_source=true exact_source_trace=true original_boundaries=true disk_reopen=true minecraft_reopen=false publication=false");
    }
    private static void check(boolean condition, String message) { if (!condition) throw new AssertionError(message); checks++; }
}
