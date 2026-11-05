package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.RecordComponent;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Provenance accounting for transported snow. Donor snow is explicitly treated as
 * homogeneously mixed: every transfer and snow melt withdraws each resident origin
 * cohort in proportion to its water stock. This is not physical snow stratigraphy.
 */
public final class S2TransportedSnowLayerHistory {
    private S2TransportedSnowLayerHistory() {}
    public static final String VERSION = "s2-transported-snow-layer-history-v1";
    public static final String MIXING_POLICY = "homogeneous-proportional-withdrawal-v1";
    public static final String NON_PHYSICAL_INTERPRETATION =
            "mass provenance only; not physical layer order, compaction, firn, ice, or age inference";
    public static final String RECEIPT_CONVENTION = MIXING_POLICY + "; " + NON_PHYSICAL_INTERPRETATION;
    public static final long MAXIMUM_PROVENANCE_OPERATIONS = 1_048_576;

    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }
    public enum OriginKind { INITIAL_UNKNOWN_AGE, DIRECT_CELL_SNOWFALL, EXTERNAL_BOUNDARY_UNKNOWN_PRIOR_AGE }

    public record Plan(S2SpatialSnowSourceHistory.Plan sourcePlan, long maximumProvenanceOperations) {}

    /** Null epoch/event fields distinguish undated initial stock without inventing an age. */
    public record CohortKey(OriginKind kind, int originGridX, int originGridZ,
            String birthEpochId, String boundaryEventId) {}

    /** Global source receipt. Transport never changes this origin identity. */
    public record Cohort(CohortKey key, String initialEvidence, double admittedSnowWater,
            double finalSnowWater, double cumulativeMeltedSnowWater,
            double cumulativeExportedSnowWater, int observedAblationSeasonEnds) {}

    public record CohortAmount(CohortKey cohort, double snowWater) {}
    public record TransferReceipt(String eventId, String epochId, String accountingConvention,
            S2SpatialSnowSourceHistory.Endpoint donor, S2SpatialSnowSourceHistory.Endpoint receiver,
            List<CohortAmount> provenance) {
        public TransferReceipt { provenance = List.copyOf(provenance); }
    }
    public record MeltReceipt(int gridX, int gridZ, String epochId, String accountingConvention,
            List<CohortAmount> provenance) {
        public MeltReceipt { provenance = List.copyOf(provenance); }
    }
    public record CellStock(int gridX, int gridZ, List<CohortAmount> cohorts) {
        public CellStock { cohorts = List.copyOf(cohorts); }
    }

    public record Result(Status status, S2SpatialSnowSourceHistory.Result sourceHistory,
            List<TransferReceipt> transfers, List<MeltReceipt> melts, List<CellStock> finalStocks,
            List<Cohort> cohorts, long provenanceOperations, String fingerprint) {
        public Result {
            transfers = List.copyOf(transfers); melts = List.copyOf(melts);
            finalStocks = List.copyOf(finalStocks); cohorts = List.copyOf(cohorts);
            require(status != null && (status == Status.COMPLETE
                    ? sourceHistory != null && sourceHistory.status() == S2SpatialSnowSourceHistory.Status.COMPLETE
                        && !finalStocks.isEmpty() && provenanceOperations >= 0
                        && provenanceOperations <= MAXIMUM_PROVENANCE_OPERATIONS
                        && fingerprint != null && !fingerprint.isBlank()
                    : sourceHistory == null && transfers.isEmpty() && melts.isEmpty()
                        && finalStocks.isEmpty() && cohorts.isEmpty()
                        && provenanceOperations == 0 && fingerprint == null));
        }
    }

    private static final Comparator<CohortKey> COHORT_ORDER = Comparator
            .comparing(CohortKey::kind)
            .thenComparingInt(CohortKey::originGridX).thenComparingInt(CohortKey::originGridZ)
            .thenComparing(CohortKey::birthEpochId, Comparator.nullsFirst(String::compareTo))
            .thenComparing(CohortKey::boundaryEventId, Comparator.nullsFirst(String::compareTo));

    private static final class BudgetExceeded extends RuntimeException {}
    private static final class Counter {
        final long limit; long used;
        Counter(long limit) { this.limit = limit; }
        void visit() { if (used >= limit) throw new BudgetExceeded(); used++; }
    }
    private static final class CohortState {
        final CohortKey key; final String evidence; final double admitted;
        double remaining; double melted; double exported; int observedEnds;
        CohortState(CohortKey key, String evidence, double admitted) {
            this.key = key; this.evidence = evidence; this.admitted = admitted; this.remaining = admitted;
        }
    }
    private static final class CellState {
        final int x, z; final TreeMap<CohortKey, Double> stock = new TreeMap<>(COHORT_ORDER);
        double total;
        CellState(int x, int z) { this.x = x; this.z = z; }
        void add(CohortKey key, double water) {
            positive(water); stock.merge(key, water, S2TransportedSnowLayerHistory::add);
            total = S2TransportedSnowLayerHistory.add(total, water);
        }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(plan != null && cancelled != null && plan.sourcePlan() != null);
            require(plan.maximumProvenanceOperations() >= 1
                    && plan.maximumProvenanceOperations() <= MAXIMUM_PROVENANCE_OPERATIONS);
            var source = S2SpatialSnowSourceHistory.evaluate(plan.sourcePlan(), cancelled);
            poll(cancelled);
            if (source.status() != S2SpatialSnowSourceHistory.Status.COMPLETE)
                return failure(Status.valueOf(source.status().name()));

            var counter = new Counter(plan.maximumProvenanceOperations());
            var cells = new TreeMap<S2SpatialSnowSourceHistory.Endpoint, CellState>(Comparator
                    .comparing(S2SpatialSnowSourceHistory.Endpoint::kind)
                    .thenComparingInt(S2SpatialSnowSourceHistory.Endpoint::gridX)
                    .thenComparingInt(S2SpatialSnowSourceHistory.Endpoint::gridZ));
            var inputs = new HashMap<S2SpatialSnowSourceHistory.Endpoint, S2SpatialSeasonalSnowIceHistory.Cell>();
            for (var cell : plan.sourcePlan().climatePlan().cells())
                inputs.put(S2SpatialSnowSourceHistory.Endpoint.cell(cell.gridX(), cell.gridZ()), cell);
            var states = new TreeMap<CohortKey, CohortState>(COHORT_ORDER);
            for (var report : source.cells()) {
                poll(cancelled);
                var endpoint = S2SpatialSnowSourceHistory.Endpoint.cell(report.gridX(), report.gridZ());
                var input = inputs.get(endpoint); require(input != null);
                var cell = new CellState(report.gridX(), report.gridZ()); cells.put(endpoint, cell);
                if (input.initialSnowWaterCubicMetres() > 0) {
                    counter.visit();
                    var key = new CohortKey(OriginKind.INITIAL_UNKNOWN_AGE, cell.x, cell.z, null, null);
                    admit(states, cell, key, input.initialEvidence(), input.initialSnowWaterCubicMetres());
                }
            }

            var transfers = new ArrayList<TransferReceipt>();
            var melts = new ArrayList<MeltReceipt>();
            int nextEvent = 0;
            for (int e = 0; e < source.totals().size(); e++) {
                poll(cancelled);
                String epochId = source.totals().get(e).epochId();
                boolean ablationEnd = inputs.get(S2SpatialSnowSourceHistory.Endpoint.cell(
                        source.cells().get(0).gridX(), source.cells().get(0).gridZ())).epochs().get(e).ablationSeasonEnd();
                for (var report : source.cells()) {
                    poll(cancelled);
                    var endpoint = S2SpatialSnowSourceHistory.Endpoint.cell(report.gridX(), report.gridZ());
                    var forcing = inputs.get(endpoint).epochs().get(e);
                    require(forcing.ablationSeasonEnd() == ablationEnd);
                    double snowfall = report.epochs().get(e).directSnowfallWater();
                    if (snowfall > 0) {
                        counter.visit();
                        var key = new CohortKey(OriginKind.DIRECT_CELL_SNOWFALL,
                                report.gridX(), report.gridZ(), epochId, null);
                        admit(states, cells.get(endpoint), key, forcing.evidence(), snowfall);
                    }
                }
                while (nextEvent < plan.sourcePlan().events().size()
                        && plan.sourcePlan().events().get(nextEvent).epochId().equals(epochId)) {
                    poll(cancelled);
                    counter.visit();
                    var event = plan.sourcePlan().events().get(nextEvent++);
                    CellState donor = cells.get(event.donor()), receiver = cells.get(event.receiver());
                    List<CohortAmount> portions;
                    if (donor == null) {
                        counter.visit();
                        var key = new CohortKey(OriginKind.EXTERNAL_BOUNDARY_UNKNOWN_PRIOR_AGE,
                                receiver.x, receiver.z, null, event.id());
                        admit(states, receiver, key, event.evidence(), event.snowWaterCubicMetres());
                        portions = List.of(new CohortAmount(key, event.snowWaterCubicMetres()));
                    } else {
                        portions = withdraw(donor, event.snowWaterCubicMetres(), counter, cancelled);
                        if (receiver == null) {
                            for (var portion : portions) {
                                var state = states.get(portion.cohort());
                                state.exported = add(state.exported, portion.snowWater());
                                state.remaining = subtract(state.remaining, portion.snowWater());
                            }
                        } else {
                            for (var portion : portions) receiver.add(portion.cohort(), portion.snowWater());
                        }
                    }
                    transfers.add(new TransferReceipt(event.id(), epochId, RECEIPT_CONVENTION,
                            event.donor(), event.receiver(), portions));
                }
                for (var report : source.cells()) {
                    poll(cancelled);
                    counter.visit();
                    var cell = cells.get(S2SpatialSnowSourceHistory.Endpoint.cell(report.gridX(), report.gridZ()));
                    double amount = report.epochs().get(e).meltedSnowWater();
                    if (amount > 0) {
                        var portions = withdraw(cell, amount, counter, cancelled);
                        for (var portion : portions) {
                            var state = states.get(portion.cohort());
                            state.melted = add(state.melted, portion.snowWater());
                            state.remaining = subtract(state.remaining, portion.snowWater());
                        }
                        melts.add(new MeltReceipt(cell.x, cell.z, epochId, RECEIPT_CONVENTION, portions));
                    }
                    near(cell.total, report.epochs().get(e).finalSnowWater());
                }
                if (ablationEnd) {
                    for (var state : states.values()) {
                        poll(cancelled); counter.visit();
                        if (state.remaining > 0) state.observedEnds++;
                    }
                }
            }
            require(nextEvent == plan.sourcePlan().events().size());

            var finalStocks = new ArrayList<CellStock>();
            var stockTotals = new TreeMap<CohortKey, Double>(COHORT_ORDER);
            for (var cell : cells.values()) {
                var stock = new ArrayList<CohortAmount>();
                for (var entry : cell.stock.entrySet()) {
                    poll(cancelled); counter.visit();
                    if (entry.getValue() > 0) {
                        stock.add(new CohortAmount(entry.getKey(), entry.getValue()));
                        stockTotals.merge(entry.getKey(), entry.getValue(), S2TransportedSnowLayerHistory::add);
                    }
                }
                finalStocks.add(new CellStock(cell.x, cell.z, stock));
            }
            var cohorts = new ArrayList<Cohort>();
            for (var state : states.values()) {
                poll(cancelled); counter.visit();
                near(state.remaining, stockTotals.getOrDefault(state.key, 0.0));
                near(state.admitted, add(state.remaining, add(state.melted, state.exported)));
                cohorts.add(new Cohort(state.key, state.evidence, state.admitted, state.remaining,
                        state.melted, state.exported, state.observedEnds));
            }
            poll(cancelled);
            String fingerprint = fingerprint(List.of(VERSION, MIXING_POLICY, NON_PHYSICAL_INTERPRETATION,
                    RECEIPT_CONVENTION, source.fingerprint(),
                    plan.maximumProvenanceOperations(), transfers, melts, finalStocks, cohorts, counter.used), cancelled);
            poll(cancelled);
            return new Result(Status.COMPLETE, source, transfers, melts, finalStocks, cohorts, counter.used, fingerprint);
        } catch (BudgetExceeded failure) { return failure(Status.WORK_BUDGET);
        } catch (CancellationException failure) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) { return failure(Status.REJECTED); }
    }

    private static void admit(TreeMap<CohortKey, CohortState> states, CellState cell,
            CohortKey key, String evidence, double amount) {
        text(evidence); require(key.kind() != null && !states.containsKey(key)); positive(amount);
        require(switch (key.kind()) {
            case INITIAL_UNKNOWN_AGE -> key.birthEpochId() == null && key.boundaryEventId() == null;
            case DIRECT_CELL_SNOWFALL -> key.birthEpochId() != null && !key.birthEpochId().isBlank()
                    && key.boundaryEventId() == null;
            case EXTERNAL_BOUNDARY_UNKNOWN_PRIOR_AGE -> key.birthEpochId() == null
                    && key.boundaryEventId() != null && !key.boundaryEventId().isBlank();
        });
        states.put(key, new CohortState(key, evidence, amount)); cell.add(key, amount);
    }

    private static List<CohortAmount> withdraw(CellState cell, double amount, Counter counter,
            BooleanSupplier cancelled) {
        positive(amount); require(cell.total >= amount); double before = cell.total;
        var positive = new ArrayList<CohortKey>();
        for (var entry : cell.stock.entrySet()) {
            poll(cancelled); counter.visit(); if (entry.getValue() > 0) positive.add(entry.getKey());
        }
        require(!positive.isEmpty());
        double fraction = amount / before;
        require(Double.isFinite(fraction) && fraction >= 0 && fraction <= 1);
        var result = new ArrayList<CohortAmount>(); double assigned = 0;
        for (int i = 0; i < positive.size(); i++) {
            poll(cancelled); counter.visit(); var key = positive.get(i); double held = cell.stock.get(key);
            double part = i == positive.size() - 1 ? amount - assigned : held * fraction;
            part = Math.min(part, held); nonnegative(part);
            if (part > 0) {
                double left = held - part;
                if (left == 0) cell.stock.remove(key); else cell.stock.put(key, left);
                result.add(new CohortAmount(key, part)); assigned += part;
            }
        }
        near(assigned, amount); cell.total = before - amount; nonnegative(cell.total);
        return List.copyOf(result);
    }

    private static String fingerprint(Object value, BooleanSupplier cancelled) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            write(out, value, cancelled); out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | ReflectiveOperationException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
    private static void write(DataOutputStream out, Object value, BooleanSupplier cancelled)
            throws IOException, ReflectiveOperationException {
        poll(cancelled);
        if (value == null) out.writeByte(0);
        else if (value instanceof List<?> list) { out.writeByte(1); out.writeInt(list.size()); for (var x : list) write(out, x, cancelled); }
        else if (value instanceof Record record) { out.writeByte(2); for (RecordComponent c : record.getClass().getRecordComponents()) write(out, c.getAccessor().invoke(record), cancelled); }
        else if (value instanceof Double x) { out.writeByte(3); out.writeDouble(x); }
        else if (value instanceof Integer x) { out.writeByte(4); out.writeInt(x); }
        else if (value instanceof Long x) { out.writeByte(5); out.writeLong(x); }
        else if (value instanceof String || value instanceof Enum<?>) { out.writeByte(6); byte[] b = (value instanceof Enum<?> e ? e.name() : (String) value).getBytes(StandardCharsets.UTF_8); out.writeInt(b.length); out.write(b); }
        else throw new IllegalArgumentException("Unsupported fingerprint field");
    }
    private static void near(double actual, double expected) {
        require(close(actual, expected));
    }
    private static boolean close(double actual, double expected) {
        nonnegative(actual); nonnegative(expected); double difference = Math.abs(actual - expected);
        double scale = Math.max(actual, expected);
        return difference == 0 || difference <= 16 * Math.ulp(scale)
                || (scale > 0 && difference / scale <= 1e-10);
    }
    private static double add(double a, double b) { nonnegative(a); nonnegative(b); double x = a + b; nonnegative(x); return x; }
    private static double subtract(double a, double b) {
        nonnegative(a); nonnegative(b); double x = a - b;
        require(x >= 0 || Math.abs(x) <= 16 * Math.ulp(Math.max(a, b))
                || (Math.max(a, b) > 0 && Math.abs(x) / Math.max(a, b) <= 1e-10));
        return Math.max(0, x);
    }
    private static void positive(double x) { require(Double.isFinite(x) && x > 0); }
    private static void nonnegative(double x) { require(Double.isFinite(x) && x >= 0); }
    private static void text(String x) { require(x != null && !x.isBlank()); }
    private static void require(boolean condition) { if (!condition) throw new IllegalArgumentException("Invalid transported snow provenance contract"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean())) throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, null, List.of(), List.of(), List.of(), List.of(), 0, null); }
}
