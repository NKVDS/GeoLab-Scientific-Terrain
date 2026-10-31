package com.geolab.worldgen.v5;

import java.util.HashSet;

/** Guards that TALUS route compilation preserves events without inferring lineage or replay authority. */
public final class V5S1TalusRouteCompilerTest {
    private static int checks;

    public static void main(String[] args) {
        var scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73));
        var witness = V5S1DebrisFeatureWitness.compile(scene);
        var compiled = V5S1TalusRouteCompiler.compile(witness);
        var repeated = V5S1TalusRouteCompiler.compile(witness);

        check(!compiled.events().isEmpty(), "bound TALUS history produces route-evidence events");
        check(compiled.events().size() == witness.talusTransferReceipts().size(),
                "every receipt remains one event, with no event volume aggregation");
        check(compiled.sceneFingerprint().equals(witness.sceneFingerprint())
                        && compiled.historyFingerprint().equals(witness.historyFingerprint())
                        && compiled.meshFingerprint().equals(witness.meshFingerprint())
                        && compiled.talusFingerprint().equals(witness.talusFingerprint())
                        && compiled.witnessFingerprint().equals(witness.fingerprint()),
                "route evidence remains bound to its complete witness identity");
        check(compiled.fingerprint().equals(repeated.fingerprint()),
                "identical witness compilation has a deterministic fingerprint");
        check(compiled.events().stream().map(V5S1TalusRouteCompiler.Event::transferIndex).distinct().count()
                        == compiled.events().size(),
                "global history transfer indexes remain unique");
        check(compiled.directedArcs().stream().map(arc -> arc.fromNodeId() + "\u0000" + arc.toNodeId())
                        .distinct().count() == compiled.directedArcs().size(),
                "only identical directed pairs are grouped");
        var arcReceipts = compiled.directedArcs().stream().flatMap(arc -> arc.events().stream())
                .map(V5S1TalusRouteCompiler.Event::receiptFingerprint).collect(java.util.stream.Collectors.toSet());
        var sourceReceipts = witness.talusTransferReceipts().stream()
                .map(V5S1DebrisFeatureWitness.TalusTransferReceipt::fingerprint)
                .collect(java.util.stream.Collectors.toSet());
        check(arcReceipts.equals(sourceReceipts)
                        && arcReceipts.size() == compiled.events().size(),
                "directed arcs preserve each original receipt exactly once");
        check(!compiled.replayAuthorized() && !compiled.sourceLineageResolved()
                        && !compiled.receiverCapacityProven(),
                "historical topology proves neither replay stock, source lineage, nor capacity");
        check(new HashSet<>(compiled.events()).size() == compiled.events().size(),
                "event sequence contains no duplicated receipt rows");

        boolean immutableEvents = false;
        try { compiled.events().clear(); } catch (UnsupportedOperationException expected) { immutableEvents = true; }
        check(immutableEvents, "compiled history is immutable");
        System.out.println("V5_S1_TALUS_ROUTE_COMPILER_OK checks=" + checks
                + " events=" + compiled.events().size() + " directed_arcs=" + compiled.directedArcs().size()
                + " replay_authorized=" + compiled.replayAuthorized());
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
