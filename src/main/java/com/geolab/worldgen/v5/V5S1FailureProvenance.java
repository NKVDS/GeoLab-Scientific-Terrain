package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Transfer;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.TransferKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Observation-only failure-origin replay using the existing QA assumption of a
 * well-mixed passive scalar in each sediment/mobile reservoir. This does not
 * change G1, resolve particle trajectories, or allocate exclusive-origin voxels.
 */
public final class V5S1FailureProvenance {
    public static final String VERSION = "v5-s1-well-mixed-failure-provenance-v1";

    public record Limits(int maximumTransfers, int maximumTaggedMoves, long maximumWork) {
        public Limits {
            if (maximumTransfers < 0 || maximumTransfers > 1_000_000
                    || maximumTaggedMoves < 0 || maximumTaggedMoves > 1_000_000
                    || maximumWork < 1 || maximumWork > 64_000_000)
                throw new IllegalArgumentException("Invalid bounded failure-provenance limits");
        }
        public static Limits development() { return new Limits(1_000_000, 250_000, 12_000_000); }
    }

    /** One actual history event; amounts depend on the declared mixing assumption. */
    public record Move(int transferIndex, TransferKind kind, String fromAccount, String toAccount,
                       Map<String, Double> sourceSolidCubicMetres) {
        public Move {
            Objects.requireNonNull(kind);
            requireText(fromAccount); requireText(toAccount);
            if (transferIndex < 0 || fromAccount.equals(toAccount))
                throw new IllegalArgumentException("Invalid provenance event endpoints");
            sourceSolidCubicMetres = immutableAmounts(sourceSolidCubicMetres);
            if (sourceSolidCubicMetres.isEmpty())
                throw new IllegalArgumentException("Tagged move must carry a positive origin amount");
        }
    }

    /** Deep immutable, scene-bound observations; no scene, history or field is retained. */
    public static final class Result {
        private final String sceneFingerprint, historyFingerprint, fingerprint;
        private final Map<String, Double> releasedBySource, exportedBySource;
        private final Map<String, Map<String, Double>> retainedByNode, mobileByNode;
        private final List<Move> moves;

        private Result(String sceneFingerprint, String historyFingerprint,
                       Map<String, Double> releasedBySource,
                       Map<String, Map<String, Double>> retainedByNode,
                       Map<String, Map<String, Double>> mobileByNode,
                       Map<String, Double> exportedBySource, List<Move> moves) {
            this.sceneFingerprint = sceneFingerprint;
            this.historyFingerprint = historyFingerprint;
            this.releasedBySource = immutableAmounts(releasedBySource);
            this.retainedByNode = immutableNested(retainedByNode);
            this.mobileByNode = immutableNested(mobileByNode);
            this.exportedBySource = immutableAmounts(exportedBySource);
            this.moves = List.copyOf(moves);
            fingerprint = digest(this);
        }
        public String sceneFingerprint() { return sceneFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        public String fingerprint() { return fingerprint; }
        public Map<String, Double> releasedBySource() { return releasedBySource; }
        public Map<String, Map<String, Double>> retainedByNode() { return retainedByNode; }
        public Map<String, Map<String, Double>> mobileByNode() { return mobileByNode; }
        public Map<String, Double> exportedBySource() { return exportedBySource; }
        public List<Move> moves() { return moves; }
    }

    private V5S1FailureProvenance() {}

    public static Result compile(V5S1Scene scene) { return compile(scene, Limits.development()); }

    public static Result compile(V5S1Scene scene, Limits limits) {
        Objects.requireNonNull(scene); Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();
        if (scene.history().transfers().size() > limits.maximumTransfers())
            throw new IllegalStateException("Failure-provenance transfer budget exceeded");
        V5S1Checks.requireC1(scene);
        return replay(scene.fingerprint(), scene.history().fingerprint(), scene.history().initialNodes(),
                scene.history().transfers(), scene.history().nodes(), limits);
    }

    /** Accounting fixture entry; production compilation first validates the actual scene with C1. */
    static Result replay(String sceneFingerprint, String historyFingerprint, List<NodeState> initial,
                         List<Transfer> transfers, List<NodeState> finalNodes, Limits limits) {
        requireText(sceneFingerprint); requireText(historyFingerprint);
        Objects.requireNonNull(initial); Objects.requireNonNull(transfers); Objects.requireNonNull(finalNodes);
        Objects.requireNonNull(limits);
        var work = new Work(limits.maximumWork()); work.add();
        if (transfers.size() > limits.maximumTransfers())
            throw new IllegalStateException("Failure-provenance transfer budget exceeded");
        var sediment = new TreeMap<String, Reservoir>();
        var mobile = new TreeMap<String, Reservoir>();
        for (NodeState node : initial) {
            work.add(); requireNode(node);
            if (sediment.put(node.id(), new Reservoir(node.sedimentSolidCubicMetres())) != null)
                throw new IllegalArgumentException("Duplicate initial provenance node: " + node.id());
            mobile.put(node.id(), new Reservoir(node.mobileSolidCubicMetres()));
        }
        var released = new TreeMap<String, Double>();
        var exported = new TreeMap<String, Double>();
        var moves = new ArrayList<Move>();
        for (int index = 0; index < transfers.size(); index++) {
            work.add();
            Transfer transfer = Objects.requireNonNull(transfers.get(index));
            requireText(transfer.epochId()); requireText(transfer.fromId()); requireText(transfer.toId());
            if (transfer.step() < 0 || transfer.kind() == null)
                throw new IllegalArgumentException("Invalid provenance history event");
            double volume = amount(transfer.solidCubicMetres());
            String from = transfer.fromId(), to = transfer.toId();
            String fromNode = nodeId(from), toNode = nodeId(to);
            Map<String, Double> tagged = Map.of();
            String fromAccount, toAccount;
            switch (transfer.kind()) {
                case BEDROCK_SLOPE_FAILURE -> {
                    reservoir(sediment, from); var target = reservoir(sediment, to);
                    if (from.equals(to)) throw new IllegalArgumentException("Self failure transfer");
                    target.total = sum(target.total, volume);
                    if (volume > 0) {
                        work.add();
                        target.tags.merge(from, volume, V5S1FailureProvenance::sum);
                        released.merge(from, volume, V5S1FailureProvenance::sum);
                        tagged = Map.of(from, volume);
                    }
                    fromAccount = from + "/bedrock"; toAccount = to + "/sediment";
                }
                case TALUS, HILLSLOPE -> {
                    if (from.equals(to)) throw new IllegalArgumentException("Self sediment transfer");
                    tagged = move(reservoir(sediment, from), reservoir(sediment, to), volume, work);
                    fromAccount = from + "/sediment"; toAccount = to + "/sediment";
                }
                case REGOLITH_PRODUCTION -> {
                    if (!from.equals(to + "/bedrock")) throw new IllegalArgumentException("Foreign regolith endpoint");
                    var target = reservoir(sediment, to); target.total = sum(target.total, volume);
                    fromAccount = from; toAccount = to + "/sediment";
                }
                case BEDROCK_DETACHMENT -> {
                    if (!to.equals(from + "/mobile")) throw new IllegalArgumentException("Foreign detachment endpoint");
                    reservoir(sediment, from); var target = reservoir(mobile, from);
                    target.total = sum(target.total, volume);
                    fromAccount = from + "/bedrock"; toAccount = to;
                }
                case SEDIMENT_ENTRAINMENT -> {
                    if (!to.equals(from + "/mobile")) throw new IllegalArgumentException("Foreign entrainment endpoint");
                    tagged = move(reservoir(sediment, from), reservoir(mobile, from), volume, work);
                    fromAccount = from + "/sediment"; toAccount = to;
                }
                case STREAM_TRANSPORT -> {
                    if (!from.equals(fromNode) || !to.equals(toNode) || from.equals(to))
                        throw new IllegalArgumentException("Foreign mobile transport endpoints");
                    tagged = move(reservoir(mobile, from), reservoir(mobile, to), volume, work);
                    fromAccount = from + "/mobile"; toAccount = to + "/mobile";
                }
                case DEPOSITION -> {
                    if (!from.equals(to + "/mobile")) throw new IllegalArgumentException("Foreign deposition endpoint");
                    tagged = move(reservoir(mobile, to), reservoir(sediment, to), volume, work);
                    fromAccount = from; toAccount = to + "/sediment";
                }
                case BOUNDARY_EXPORT -> {
                    if (!from.equals(fromNode)) throw new IllegalArgumentException("Foreign export donor");
                    tagged = withdraw(reservoir(mobile, from), volume, work);
                    for (var entry : tagged.entrySet()) { work.add(); exported.merge(entry.getKey(), entry.getValue(), V5S1FailureProvenance::sum); }
                    fromAccount = from + "/mobile"; toAccount = to + "/export";
                }
                case BOUNDARY_IMPORT -> throw new IllegalArgumentException("Failure provenance rejects external solid import");
                default -> throw new IllegalArgumentException("Unsupported provenance process");
            }
            if (!tagged.isEmpty()) {
                if (moves.size() >= limits.maximumTaggedMoves())
                    throw new IllegalStateException("Failure-provenance tagged-move budget exceeded");
                moves.add(new Move(index, transfer.kind(), fromAccount, toAccount, tagged));
            }
        }
        var finalById = new TreeMap<String, NodeState>();
        for (NodeState node : finalNodes) {
            work.add(); requireNode(node);
            if (finalById.put(node.id(), node) != null) throw new IllegalArgumentException("Duplicate final provenance node");
        }
        if (!finalById.keySet().equals(sediment.keySet())) throw new IllegalArgumentException("Changed provenance node set");
        var retainedBySource = new TreeMap<String, Double>(); var mobileBySource = new TreeMap<String, Double>();
        for (NodeState node : finalById.values()) {
            work.add();
            validate(reservoir(sediment, node.id()), node.sedimentSolidCubicMetres(), retainedBySource, work);
            validate(reservoir(mobile, node.id()), node.mobileSolidCubicMetres(), mobileBySource, work);
        }
        for (var source : released.entrySet()) {
            work.add();
            double retained = retainedBySource.getOrDefault(source.getKey(), 0.0);
            double moving = mobileBySource.getOrDefault(source.getKey(), 0.0);
            double out = exported.getOrDefault(source.getKey(), 0.0);
            if (Math.abs(source.getValue() - retained - moving - out) > tolerance(source.getValue()))
                throw new IllegalStateException("Failure origin does not close: " + source.getKey());
        }
        Map<String, Map<String, Double>> retained = new TreeMap<>(), moving = new TreeMap<>();
        sediment.forEach((id, stock) -> retained.put(id, stock.tags));
        mobile.forEach((id, stock) -> moving.put(id, stock.tags));
        // Charge result copies and hashing as well as replay; no partial result is published.
        for (var stock : sediment.values()) { work.add(1L + stock.tags.size() * 2L); }
        for (var stock : mobile.values()) { work.add(1L + stock.tags.size() * 2L); }
        for (Move move : moves) work.add(1L + move.sourceSolidCubicMetres().size() * 2L);
        var result = new Result(sceneFingerprint, historyFingerprint, released, retained, moving, exported, moves);
        PlanningCancellation.checkpoint();
        return result;
    }

    private static final class Reservoir {
        private double total;
        private final TreeMap<String, Double> tags = new TreeMap<>();
        private Reservoir(double total) { this.total = amount(total); }
    }

    private static Map<String, Double> move(Reservoir donor, Reservoir receiver, double volume, Work work) {
        var tagged = withdraw(donor, volume, work);
        receiver.total = sum(receiver.total, volume);
        for (var entry : tagged.entrySet()) { work.add(); receiver.tags.merge(entry.getKey(), entry.getValue(), V5S1FailureProvenance::sum); }
        return tagged;
    }

    private static Map<String, Double> withdraw(Reservoir donor, double volume, Work work) {
        double taggedStock = 0;
        for (double tag : donor.tags.values()) { work.add(); taggedStock = sum(taggedStock, amount(tag)); }
        double allowed = tolerance(donor.total);
        if (volume > donor.total + allowed || taggedStock > donor.total + allowed)
            throw new IllegalStateException("Failure provenance overdraws a sediment/mobile reservoir");
        if (donor.total <= 0) {
            if (taggedStock > 0) throw new IllegalStateException("Positive provenance tags in an empty reservoir");
            donor.total = Math.max(0, donor.total - volume);
            return Map.of();
        }
        double fraction = Math.min(1, volume / donor.total);
        var moved = new TreeMap<String, Double>();
        var iterator = donor.tags.entrySet().iterator();
        while (iterator.hasNext()) {
            work.add(); var entry = iterator.next();
            double value = entry.getValue() * fraction;
            if (value > 0) moved.put(entry.getKey(), value);
            double remainder = entry.getValue() - value;
            if (remainder == 0) iterator.remove(); else entry.setValue(amount(remainder));
        }
        donor.total = Math.max(0, donor.total - volume);
        return moved;
    }

    private static void validate(Reservoir stock, double actual, Map<String, Double> bySource, Work work) {
        if (Math.abs(stock.total - actual) > tolerance(actual))
            throw new IllegalStateException("Failure provenance does not reproduce final sediment/mobile stock");
        double tagged = 0;
        for (var entry : stock.tags.entrySet()) {
            work.add(); tagged = sum(tagged, amount(entry.getValue()));
            bySource.merge(entry.getKey(), entry.getValue(), V5S1FailureProvenance::sum);
        }
        if (tagged > actual + tolerance(actual)) throw new IllegalStateException("Failure tags exceed final physical stock");
    }

    private static Reservoir reservoir(Map<String, Reservoir> stocks, String id) {
        var result = stocks.get(id);
        if (result == null) throw new IllegalArgumentException("Unknown provenance reservoir: " + id);
        return result;
    }
    private static void requireNode(NodeState node) {
        Objects.requireNonNull(node); requireText(node.id());
        if (node.id().contains("/") || !Double.isFinite(node.bedrockYMetres()) || !(node.areaSquareMetres() > 0)
                || !Double.isFinite(node.areaSquareMetres()) || !Double.isFinite(node.porosity())
                || node.porosity() < 0 || node.porosity() >= 1)
            throw new IllegalArgumentException("Invalid provenance control volume");
        amount(node.sedimentSolidCubicMetres()); amount(node.mobileSolidCubicMetres());
    }
    private static String nodeId(String endpoint) {
        int slash = endpoint.indexOf('/'); return slash < 0 ? endpoint : endpoint.substring(0, slash);
    }
    private static double amount(double value) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Nonfinite or negative provenance amount");
        return value;
    }
    private static double sum(double a, double b) { return amount(a + b); }
    private static double tolerance(double amount) { return 1e-7 + Math.abs(amount) * 1e-9; }
    private static void requireText(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing provenance identity");
    }
    private static Map<String, Double> immutableAmounts(Map<String, Double> values) {
        var copy = new TreeMap<String, Double>();
        Objects.requireNonNull(values).forEach((id, value) -> {
            requireText(id); amount(Objects.requireNonNull(value));
            if (value > 0) copy.put(id, value);
        });
        return Collections.unmodifiableMap(copy);
    }
    private static Map<String, Map<String, Double>> immutableNested(Map<String, Map<String, Double>> values) {
        var copy = new TreeMap<String, Map<String, Double>>();
        values.forEach((id, value) -> { requireText(id); copy.put(id, immutableAmounts(value)); });
        return Collections.unmodifiableMap(copy);
    }
    private static final class Work {
        private final long maximum; private long used;
        private Work(long maximum) { this.maximum = maximum; }
        private void add() { add(1); }
        private void add(long amount) {
            PlanningCancellation.checkpoint();
            if (amount > maximum - used) throw new IllegalStateException("Failure-provenance work budget exceeded");
            used += amount;
        }
    }
    private static String digest(Result result) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            hash(digest, VERSION); hash(digest, result.sceneFingerprint); hash(digest, result.historyFingerprint);
            hash(digest, result.releasedBySource); hash(digest, result.exportedBySource);
            hash(digest, Integer.toString(result.retainedByNode.size()));
            for (var entry : result.retainedByNode.entrySet()) { PlanningCancellation.checkpoint(); hash(digest, entry.getKey()); hash(digest, entry.getValue()); }
            hash(digest, Integer.toString(result.mobileByNode.size()));
            for (var entry : result.mobileByNode.entrySet()) { PlanningCancellation.checkpoint(); hash(digest, entry.getKey()); hash(digest, entry.getValue()); }
            hash(digest, Integer.toString(result.moves.size()));
            for (Move move : result.moves) {
                PlanningCancellation.checkpoint(); hash(digest, Integer.toString(move.transferIndex()));
                hash(digest, move.kind().name()); hash(digest, move.fromAccount()); hash(digest, move.toAccount());
                hash(digest, move.sourceSolidCubicMetres());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static void hash(MessageDigest digest, Map<String, Double> values) {
        hash(digest, Integer.toString(values.size()));
        values.forEach((id, value) -> { PlanningCancellation.checkpoint(); hash(digest, id); hash(digest, Double.toHexString(value)); });
    }
    private static void hash(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(Integer.BYTES).putInt(bytes.length).array()); digest.update(bytes);
    }
}
