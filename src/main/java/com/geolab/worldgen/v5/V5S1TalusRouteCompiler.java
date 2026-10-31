package com.geolab.worldgen.v5;

import com.geolab.worldgen.geology.GeologicalHistory;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.TreeMap;

/** Compiles receipt-bound directed TALUS events into topology evidence, not material routes. */
public final class V5S1TalusRouteCompiler {
    public static final String VERSION = "v5-s1-talus-route-evidence-v1";

    public record Event(int transferIndex, String epochId, int step, String fromNodeId, String toNodeId,
                        double historicalTransferCubicMetres, String receiptFingerprint) {
        public Event {
            if (transferIndex < 0 || epochId == null || epochId.isBlank() || step < 0
                    || fromNodeId == null || fromNodeId.isBlank()
                    || toNodeId == null || toNodeId.isBlank() || fromNodeId.equals(toNodeId)
                    || !Double.isFinite(historicalTransferCubicMetres) || historicalTransferCubicMetres <= 0
                    || receiptFingerprint == null || receiptFingerprint.isBlank())
                throw new IllegalArgumentException("Invalid TALUS route-evidence event");
        }
    }

    public record DirectedArc(String fromNodeId, String toNodeId, List<Event> events) {
        public DirectedArc {
            events = List.copyOf(events);
            if (fromNodeId == null || fromNodeId.isBlank() || toNodeId == null || toNodeId.isBlank()
                    || fromNodeId.equals(toNodeId) || events.isEmpty()
                    || events.stream().anyMatch(event -> !event.fromNodeId().equals(fromNodeId)
                    || !event.toNodeId().equals(toNodeId)))
                throw new IllegalArgumentException("Invalid directed TALUS topology arc");
        }
    }

    public record Result(String sceneFingerprint, String historyFingerprint, String meshFingerprint,
                         String talusFingerprint, String witnessFingerprint, List<Event> events,
                         List<DirectedArc> directedArcs, String fingerprint) {
        public Result {
            Objects.requireNonNull(sceneFingerprint);
            Objects.requireNonNull(historyFingerprint);
            Objects.requireNonNull(meshFingerprint);
            Objects.requireNonNull(talusFingerprint);
            Objects.requireNonNull(witnessFingerprint);
            events = List.copyOf(events);
            directedArcs = List.copyOf(directedArcs);
            if (sceneFingerprint.isBlank() || historyFingerprint.isBlank() || meshFingerprint.isBlank()
                    || talusFingerprint.isBlank() || witnessFingerprint.isBlank()
                    || events.isEmpty() || directedArcs.isEmpty() || fingerprint == null || fingerprint.isBlank())
                throw new IllegalArgumentException("Incomplete TALUS route-evidence result");
            int previousIndex = -1;
            for (Event event : events) {
                if (event.transferIndex() <= previousIndex)
                    throw new IllegalArgumentException("TALUS route-evidence events must be uniquely ordered");
                previousIndex = event.transferIndex();
            }
            var compiledReceipts = directedArcs.stream().flatMap(arc -> arc.events().stream())
                    .map(Event::receiptFingerprint).sorted().toList();
            var sourceReceipts = events.stream().map(Event::receiptFingerprint).sorted().toList();
            if (!compiledReceipts.equals(sourceReceipts))
                throw new IllegalArgumentException("Directed topology must retain every receipt exactly once");
        }

        /** Historical transfer measurements are not new stock and are never authorized for replay. */
        public boolean replayAuthorized() { return false; }
        /** Event adjacency does not establish which source's material reached a later receiver. */
        public boolean sourceLineageResolved() { return false; }
        /** This compilation contains no finite receiver-accommodation proof. */
        public boolean receiverCapacityProven() { return false; }
    }

    private record ArcKey(String from, String to) implements Comparable<ArcKey> {
        @Override public int compareTo(ArcKey other) {
            int fromOrder = from.compareTo(other.from);
            return fromOrder != 0 ? fromOrder : to.compareTo(other.to);
        }
    }

    private V5S1TalusRouteCompiler() {}

    public static Result compile(V5S1DebrisFeatureWitness witness) {
        Objects.requireNonNull(witness);
        var receipts = witness.talusTransferReceipts();
        if (receipts.isEmpty()) throw new IllegalArgumentException("TALUS route evidence requires receipts");

        var events = new ArrayList<Event>(receipts.size());
        var arcs = new TreeMap<ArcKey, List<Event>>();
        int previousIndex = -1;
        for (var receipt : receipts) {
            if (!receipt.sceneFingerprint().equals(witness.sceneFingerprint())
                    || !receipt.historyFingerprint().equals(witness.historyFingerprint())
                    || !receipt.meshFingerprint().equals(witness.meshFingerprint())
                    || !receipt.talusFingerprint().equals(witness.talusFingerprint()))
                throw new IllegalArgumentException("Foreign TALUS route-evidence receipt");
            if (receipt.transferIndex() <= previousIndex)
                throw new IllegalArgumentException("TALUS route-evidence receipt order is invalid");
            previousIndex = receipt.transferIndex();
            var event = new Event(receipt.transferIndex(), receipt.epochId(), receipt.step(),
                    receipt.fromNodeId(), receipt.toNodeId(), receipt.solidCubicMetres(), receipt.fingerprint());
            events.add(event);
            arcs.computeIfAbsent(new ArcKey(event.fromNodeId(), event.toNodeId()), ignored -> new ArrayList<>())
                    .add(event);
        }

        var directedArcs = arcs.entrySet().stream()
                .map(entry -> new DirectedArc(entry.getKey().from(), entry.getKey().to(), entry.getValue())).toList();
        String fingerprint = GeologicalHistory.digest(VERSION, witness.sceneFingerprint(),
                witness.historyFingerprint(), witness.meshFingerprint(), witness.talusFingerprint(),
                witness.fingerprint(), events.toString(), directedArcs.toString());
        return new Result(witness.sceneFingerprint(), witness.historyFingerprint(), witness.meshFingerprint(),
                witness.talusFingerprint(), witness.fingerprint(), events, directedArcs, fingerprint);
    }
}
