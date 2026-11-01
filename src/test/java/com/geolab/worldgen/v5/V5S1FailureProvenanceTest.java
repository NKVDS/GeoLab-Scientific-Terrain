package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Independent passive-source accounting checks; no particle or native-world claim. */
public final class V5S1FailureProvenanceTest {
    private static int checks;

    private V5S1FailureProvenanceTest() {}

    public static void main(String[] args) {
        syntheticSplitMergeAndReentrainment();
        var request = V5S1SceneRequest.defaultScene(73);
        var scene = V5S1SceneGenerator.generateHeterogeneousSnow(request);
        String before = scene.fingerprint();
        var result = V5S1FailureProvenance.compile(scene);
        check(result.sceneFingerprint().equals(before)
                && result.historyFingerprint().equals(scene.history().fingerprint()), "result owns the actual scene/history");
        check(!result.releasedBySource().isEmpty() && !result.moves().isEmpty(), "v35 has actual failure-source evidence");
        var released = new TreeMap<String, Double>();
        for (var transfer : scene.history().transfers()) if (transfer.kind() == TransferKind.BEDROCK_SLOPE_FAILURE)
            released.merge(transfer.fromId(), transfer.solidCubicMetres(), Double::sum);
        requireAmounts(result.releasedBySource(), released, "release independently read from executed failure events");
        requireTaggedFlow(result);
        requireOriginClosure(result);
        for (var node : scene.history().nodes()) {
            check(sum(result.retainedByNode().get(node.id())) <= node.sedimentSolidCubicMetres() + tolerance(node.sedimentSolidCubicMetres()),
                    "origin sediment cannot exceed physical final sediment at " + node.id());
            check(sum(result.mobileByNode().get(node.id())) <= node.mobileSolidCubicMetres() + tolerance(node.mobileSolidCubicMetres()),
                    "origin mobile inventory cannot exceed physical mobile stock at " + node.id());
        }
        int previous = -1;
        for (var move : result.moves()) {
            check(move.transferIndex() > previous, "actual transfer indices are strictly ordered");
            previous = move.transferIndex();
            var transfer = scene.history().transfers().get(move.transferIndex());
            check(move.kind() == transfer.kind(), "receipt preserves the executed process");
            check(sum(move.sourceSolidCubicMetres()) <= transfer.solidCubicMetres() + tolerance(transfer.solidCubicMetres()),
                    "traced share does not exceed the actual event volume");
        }
        var repeated = V5S1FailureProvenance.compile(scene);
        check(result.fingerprint().equals(repeated.fingerprint()) && result.moves().equals(repeated.moves()),
                "identical immutable history yields deterministic provenance");
        immutable(() -> result.releasedBySource().clear(), "released map is immutable");
        immutable(() -> result.retainedByNode().clear(), "outer retained map is immutable");
        var retained = result.retainedByNode().values().stream().filter(m -> !m.isEmpty()).findFirst().orElseThrow();
        immutable(retained::clear, "nested source map is immutable");
        immutable(() -> result.moves().getFirst().sourceSolidCubicMetres().clear(), "move origin amounts are immutable");
        immutable(() -> result.moves().clear(), "move list is immutable");
        cancelled(() -> PlanningCancellation.run(() -> true, () -> V5S1FailureProvenance.compile(scene)),
                "entry cancellation publishes no partial tracer");
        rejects(() -> V5S1FailureProvenance.compile(scene, new V5S1FailureProvenance.Limits(0, 0, 1)),
                "actual history cannot bypass a transfer bound");
        var foreign = V5S1SceneGenerator.generateShelteredSnow(request);
        rejects(() -> V5S1FailureProvenance.compile(new V5S1Scene(request, scene.columns(), scene.history(),
                scene.reconstruction(), foreign.snow())), "foreign final snow cannot certify this scene");
        check(before.equals(scene.fingerprint()) && before.equals(
                "7201a6c69dd954c6ccd19868d4174125261997df44358cb73c6f7876dc90699a"),
                "observation does not change the v35 scientific identity");

        String model = V5S1SceneGenerator.EXPANDED_DRAINING_MODEL_VERSION;
        var expanded = V5S1SceneGenerator.generateExpandedDrainingSnow(V5S1SceneGenerator.defaultRequestForModel(model, 73));
        var empty = V5S1FailureProvenance.compile(expanded);
        check(empty.releasedBySource().isEmpty() && empty.exportedBySource().isEmpty() && empty.moves().isEmpty()
                && empty.retainedByNode().values().stream().allMatch(Map::isEmpty)
                && empty.mobileByNode().values().stream().allMatch(Map::isEmpty),
                "v36 zero failure is a valid empty provenance result");
        check(expanded.fingerprint().equals("a3cf00d45e443a3735d8f37659a36f807bbe4fcc6811279f77da95f80ba60d69"),
                "v36 identity remains unchanged");
        System.out.println("V5_FAILURE_PROVENANCE_OK checks=" + checks + " sources=" + result.releasedBySource().size()
                + " tagged_moves=" + result.moves().size() + " released_m3=" + sum(result.releasedBySource())
                + " actual_world=false client=false particle_trajectories=false");
    }

    private static void syntheticSplitMergeAndReentrainment() {
        List<NodeState> initial = List.of(node("A", 100, 0, 0), node("B", 100, 4, 0), node("C", 100, 0, 0),
                node("D", 100, 0, 0), node("E", 100, 0, 0));
        List<Transfer> events = List.of(
                event(0, TransferKind.BEDROCK_SLOPE_FAILURE, "A", "B", 6),
                event(1, TransferKind.TALUS, "B", "C", 5),
                event(2, TransferKind.BEDROCK_SLOPE_FAILURE, "D", "C", 2),
                event(3, TransferKind.SEDIMENT_ENTRAINMENT, "C", "C/mobile", 7),
                event(4, TransferKind.STREAM_TRANSPORT, "C", "E", 7),
                event(5, TransferKind.DEPOSITION, "E/mobile", "E", 6),
                event(6, TransferKind.BOUNDARY_EXPORT, "E", "outlet", 1),
                event(7, TransferKind.REGOLITH_PRODUCTION, "E/bedrock", "E", 1),
                event(8, TransferKind.HILLSLOPE, "E", "B", 3.5),
                event(9, TransferKind.BEDROCK_DETACHMENT, "E", "E/mobile", 1));
        List<NodeState> end = List.of(node("A", 94, 0, 0), node("B", 100, 8.5, 0), node("C", 100, 0, 0),
                node("D", 98, 0, 0), node("E", 98, 3.5, 1));
        var result = replay(initial, events, end, V5S1FailureProvenance.Limits.development());
        near(result.releasedBySource().get("A"), 6, "first exact source release");
        near(result.releasedBySource().get("D"), 2, "second exact source release");
        near(result.retainedByNode().get("B").get("A"), 30.0 / 7, "background-diluted split returns the first origin to B");
        near(result.retainedByNode().get("B").get("D"), 6.0 / 7, "merged second origin reaches B through diffusion");
        near(result.retainedByNode().get("E").get("A"), 9.0 / 7, "post-deposition first-origin remainder");
        near(result.retainedByNode().get("E").get("D"), 6.0 / 7, "post-deposition second-origin remainder");
        near(result.exportedBySource().get("A"), 3.0 / 7, "re-entrained first origin exports through mobile stock");
        near(result.exportedBySource().get("D"), 2.0 / 7, "re-entrained second origin exports through mobile stock");
        check(result.mobileByNode().get("E").isEmpty(), "new bedrock detachment remains untagged background");
        check(result.moves().size() == 8, "untagged regolith and bedrock-detachment events do not invent tagged flow");
        var talus = result.moves().stream().filter(m -> m.transferIndex() == 1).findFirst().orElseThrow();
        near(talus.sourceSolidCubicMetres().get("A"), 3, "six tagged units in ten-unit sediment move proportionally");
        check(talus.fromAccount().equals("B/sediment") && talus.toAccount().equals("C/sediment"),
                "physical reservoirs are distinguished from mobile accounts");
        requireTaggedFlow(result); requireOriginClosure(result);
        var noOrigin = replay(initial, List.of(), initial, V5S1FailureProvenance.Limits.development());
        check(noOrigin.releasedBySource().isEmpty() && noOrigin.moves().isEmpty(), "unlabelled initial stock creates no failure origin");
        rejects(() -> replay(initial, events, end, new V5S1FailureProvenance.Limits(events.size() - 1, 100, 10000)),
                "transfer exhaustion refuses the whole result");
        rejects(() -> replay(initial, events, end, new V5S1FailureProvenance.Limits(events.size(), 0, 10000)),
                "tagged-move exhaustion refuses the whole result");
        rejects(() -> replay(initial, events, end, new V5S1FailureProvenance.Limits(events.size(), 100, 1)),
                "work exhaustion refuses the whole result");
        rejects(() -> replay(initial, List.of(event(0, TransferKind.TALUS, "B", "C", 5)), end,
                V5S1FailureProvenance.Limits.development()), "sediment cannot be overdrawn");
        rejects(() -> replay(initial, List.of(event(0, TransferKind.BOUNDARY_IMPORT, "outside", "B", 1)), initial,
                V5S1FailureProvenance.Limits.development()), "external imports are unsupported rather than silently unlabelled");
        rejects(() -> replay(initial, List.of(event(0, TransferKind.SEDIMENT_ENTRAINMENT, "B", "C/mobile", 1)), initial,
                V5S1FailureProvenance.Limits.development()), "entrainment cannot jump to a foreign mobile account");
        rejects(() -> replay(initial, List.of(event(0, TransferKind.TALUS, "missing", "C", 1)), initial,
                V5S1FailureProvenance.Limits.development()), "unknown node accounts cannot receive or donate");
        rejects(() -> replay(initial, events, initial, V5S1FailureProvenance.Limits.development()),
                "final physical stock must match the replay instead of merely closing origin totals");
        cancelled(() -> PlanningCancellation.run(() -> true,
                () -> replay(initial, events, end, V5S1FailureProvenance.Limits.development())),
                "synthetic replay cancellation yields no result");
    }

    private static V5S1FailureProvenance.Result replay(List<NodeState> initial, List<Transfer> events,
                                                       List<NodeState> end, V5S1FailureProvenance.Limits limits) {
        return V5S1FailureProvenance.replay("accounting-fixture", "ordered-history-fixture", initial, events, end, limits);
    }

    private static NodeState node(String id, double rock, double sediment, double mobile) {
        return new NodeState(id, 0, 0, 1, rock, sediment, 0, mobile, 0);
    }

    private static Transfer event(int index, TransferKind kind, String from, String to, double amount) {
        return new Transfer("fixture", index, kind, from, to, amount);
    }

    /** Independent account-level flow replay from emitted receipts, without the production mixing routine. */
    private static void requireTaggedFlow(V5S1FailureProvenance.Result result) {
        var accounts = new HashMap<String, Map<String, Double>>();
        for (var move : result.moves()) {
            for (var origin : move.sourceSolidCubicMetres().entrySet()) {
                if (move.kind() != TransferKind.BEDROCK_SLOPE_FAILURE) {
                    var stock = accounts.computeIfAbsent(move.fromAccount(), ignored -> new HashMap<>());
                    double available = stock.getOrDefault(origin.getKey(), 0.0);
                    check(available + tolerance(available) >= origin.getValue(), "emitted source flow never overdraws its own account");
                    stock.put(origin.getKey(), available - origin.getValue());
                } else check(move.fromAccount().equals(origin.getKey() + "/bedrock"), "source label matches its physical rock donor");
                accounts.computeIfAbsent(move.toAccount(), ignored -> new HashMap<>()).merge(origin.getKey(), origin.getValue(), Double::sum);
            }
        }
        for (var node : result.retainedByNode().entrySet())
            requireAmounts(accounts.getOrDefault(node.getKey() + "/sediment", Map.of()), node.getValue(), "retained receipt account");
        for (var node : result.mobileByNode().entrySet())
            requireAmounts(accounts.getOrDefault(node.getKey() + "/mobile", Map.of()), node.getValue(), "mobile receipt account");
        var exports = new HashMap<String, Double>();
        accounts.forEach((account, amounts) -> { if (account.endsWith("/export")) amounts.forEach((origin, v) -> exports.merge(origin, v, Double::sum)); });
        requireAmounts(exports, result.exportedBySource(), "export receipt accounts");
    }

    private static void requireOriginClosure(V5S1FailureProvenance.Result result) {
        for (var release : result.releasedBySource().entrySet()) {
            double retained = result.retainedByNode().values().stream().mapToDouble(m -> m.getOrDefault(release.getKey(), 0.0)).sum();
            double moving = result.mobileByNode().values().stream().mapToDouble(m -> m.getOrDefault(release.getKey(), 0.0)).sum();
            near(retained + moving + result.exportedBySource().getOrDefault(release.getKey(), 0.0), release.getValue(),
                    "each physical failure origin closes independently");
        }
    }

    private static void requireAmounts(Map<String, Double> actual, Map<String, Double> expected, String message) {
        var keys = new java.util.HashSet<>(actual.keySet()); keys.addAll(expected.keySet());
        for (String key : keys) near(actual.getOrDefault(key, 0.0), expected.getOrDefault(key, 0.0), message + " " + key);
    }

    private static double sum(Map<String, Double> map) { return map.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private static double tolerance(double value) { return 1e-7 + Math.abs(value) * 1e-9; }
    private static void near(double actual, double expected, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= tolerance(expected), message + ": " + actual + " versus " + expected);
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
    @FunctionalInterface private interface Action { void run(); }
    private static void rejects(Action action, String message) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { checks++; return; }
        throw new AssertionError(message);
    }
    private static void immutable(Action action, String message) {
        try { action.run(); } catch (UnsupportedOperationException expected) { checks++; return; }
        throw new AssertionError(message);
    }
    private static void cancelled(Action action, String message) {
        try { action.run(); } catch (PlanningCancellation.Cancelled expected) { checks++; return; }
        throw new AssertionError(message);
    }
}
