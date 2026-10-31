package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Allocates the net terminal foot-slope deposit into finite metre columns.
 *
 * <p>This is a preconditioned projection contract, not a worldgen adapter. It
 * consumes only the net positive receiver balances of a settled transaction;
 * material that merely passes through an intermediate node is not duplicated.
 * Every unallocated cubic metre remains explicit in the omission ledger.</p>
 */
public final class SparseFootSlopeColumnAllocation {
    public static final String VERSION = "sparse-foot-slope-column-allocation-v1";

    public record Column(String id, String receiverId, double solidAreaSquareMetres,
                         double availableHeightMetres) {
        public Column {
            if (id == null || id.isBlank() || receiverId == null || receiverId.isBlank()
                    || !Double.isFinite(solidAreaSquareMetres) || solidAreaSquareMetres <= 0
                    || !Double.isFinite(availableHeightMetres) || availableHeightMetres < 0)
                throw new IllegalArgumentException("Invalid finite foot-slope column");
            double capacity = solidAreaSquareMetres * availableHeightMetres;
            if (!Double.isFinite(capacity) || capacity < 0)
                throw new IllegalArgumentException("Finite foot-slope column capacity overflowed");
        }

        public double capacityCubicMetres() {
            return solidAreaSquareMetres * availableHeightMetres;
        }
    }

    public record Deposit(String receiverId, String columnId, double solidCubicMetres,
                          double heightMetres) {
        public Deposit {
            if (receiverId == null || receiverId.isBlank() || columnId == null || columnId.isBlank()
                    || !Double.isFinite(solidCubicMetres) || solidCubicMetres <= 0
                    || !Double.isFinite(heightMetres) || heightMetres <= 0)
                throw new IllegalArgumentException("Invalid finite foot-slope deposit");
        }
    }

    public record Omission(String receiverId, double solidCubicMetres, String reason) {
        public Omission {
            if (receiverId == null || receiverId.isBlank() || !Double.isFinite(solidCubicMetres)
                    || solidCubicMetres <= 0 || reason == null || reason.isBlank())
                throw new IllegalArgumentException("Invalid finite foot-slope omission");
        }
    }

    public record Result(Map<String, Double> netTerminalSolidByReceiver,
                         Map<String, List<String>> columnIdsByReceiver,
                         List<Deposit> deposits, List<Omission> omissions,
                         String fingerprint) {
        public Result(Map<String, Double> netTerminalSolidByReceiver,
                      List<Deposit> deposits, List<Omission> omissions,
                      String fingerprint) {
            this(netTerminalSolidByReceiver, emptyColumns(netTerminalSolidByReceiver), deposits,
                    omissions, fingerprint);
        }

        public Result {
            netTerminalSolidByReceiver = immutable(netTerminalSolidByReceiver);
            columnIdsByReceiver = immutableColumns(columnIdsByReceiver, netTerminalSolidByReceiver.keySet());
            deposits = List.copyOf(deposits);
            omissions = List.copyOf(omissions);
            if (fingerprint == null || fingerprint.isBlank())
                throw new IllegalArgumentException("Missing finite column allocation identity");
            var seenColumns = new HashSet<String>();
            double requested = finiteSum(netTerminalSolidByReceiver.values(), "terminal receiver balance");
            double deposited = 0;
            for (Deposit deposit : deposits) {
                if (!netTerminalSolidByReceiver.containsKey(deposit.receiverId()))
                    throw new IllegalArgumentException("Deposit references a foreign receiver: " + deposit.receiverId());
                if (!columnIdsByReceiver.get(deposit.receiverId()).contains(deposit.columnId()))
                    throw new IllegalArgumentException("Deposit references a foreign column: " + deposit.columnId());
                if (!seenColumns.add(deposit.receiverId() + "\u0000" + deposit.columnId()))
                    throw new IllegalArgumentException("Finite receiver column was allocated more than once");
                deposited += deposit.solidCubicMetres();
            }
            double omitted = 0;
            for (Omission omission : omissions) {
                if (!netTerminalSolidByReceiver.containsKey(omission.receiverId()))
                    throw new IllegalArgumentException("Omission references a foreign receiver: " + omission.receiverId());
                omitted += omission.solidCubicMetres();
            }
            double accounted = deposited + omitted;
            if (!Double.isFinite(deposited) || !Double.isFinite(omitted) || !Double.isFinite(accounted)
                    || !nearlyEqual(requested, accounted))
                throw new IllegalArgumentException("Finite column allocation is not conserved");
        }

        public double requestedSolidCubicMetres() {
            return finiteSum(netTerminalSolidByReceiver.values(), "terminal receiver balance");
        }

        public double depositedSolidCubicMetres() {
            return finiteSum(deposits.stream().map(Deposit::solidCubicMetres).toList(), "deposited solid volume");
        }

        public double omittedSolidCubicMetres() {
            return finiteSum(omissions.stream().map(Omission::solidCubicMetres).toList(), "omitted solid volume");
        }

        private static Map<String, Double> immutable(Map<String, Double> source) {
            Objects.requireNonNull(source, "terminal receiver balances");
            var copy = new TreeMap<String, Double>();
            source.forEach((id, value) -> {
                if (id == null || id.isBlank() || value == null || !Double.isFinite(value) || value <= 0)
                    throw new IllegalArgumentException("Invalid terminal receiver balance");
                copy.put(id, value);
            });
            return Collections.unmodifiableMap(copy);
        }

        private static Map<String, List<String>> immutableColumns(Map<String, List<String>> source,
                                                                    Set<String> receivers) {
            Objects.requireNonNull(source, "finite receiver columns");
            var copy = new TreeMap<String, List<String>>();
            source.forEach((receiverId, ids) -> {
                if (receiverId == null || receiverId.isBlank() || !receivers.contains(receiverId)
                        || ids == null)
                    throw new IllegalArgumentException("Finite columns reference a foreign receiver");
                var ordered = ids.stream().map(id -> {
                    if (id == null || id.isBlank())
                        throw new IllegalArgumentException("Finite column identity is missing");
                    return id;
                }).sorted().toList();
                if (ordered.stream().distinct().count() != ordered.size())
                    throw new IllegalArgumentException("Finite receiver columns must have unique ids");
                copy.put(receiverId, List.copyOf(ordered));
            });
            receivers.forEach(receiverId -> copy.putIfAbsent(receiverId, List.of()));
            return Collections.unmodifiableMap(copy);
        }

        private static Map<String, List<String>> emptyColumns(Map<String, Double> net) {
            Objects.requireNonNull(net, "terminal receiver balances");
            var result = new TreeMap<String, List<String>>();
            net.keySet().forEach(id -> result.put(id, List.of()));
            return result;
        }

        private static double finiteSum(Iterable<Double> values, String label) {
            double sum = 0;
            for (double value : values) {
                sum += value;
                if (!Double.isFinite(sum)) throw new IllegalArgumentException("Overflowed " + label);
            }
            return sum;
        }

        private static boolean nearlyEqual(double left, double right) {
            double scale = Math.max(Math.abs(left), Math.abs(right));
            return Math.abs(left - right) <= Math.max(1e-9, Math.ulp(scale) * 8);
        }
    }

    private SparseFootSlopeColumnAllocation() {}

    public static Result allocate(SparseFootSlopeAccumulation.Result transaction,
                                   Map<String, List<Column>> columnsByReceiver,
                                   double volumeToleranceCubicMetres) {
        Objects.requireNonNull(transaction);
        Objects.requireNonNull(columnsByReceiver);
        if (!Double.isFinite(volumeToleranceCubicMetres) || volumeToleranceCubicMetres <= 0)
            throw new IllegalArgumentException("Finite column allocation needs a positive tolerance");

        var net = terminalBalances(transaction);
        columnsByReceiver.keySet().forEach(receiverId -> {
            if (receiverId == null || !net.containsKey(receiverId))
                throw new IllegalArgumentException("Finite columns reference a foreign receiver: " + receiverId);
        });
        var deposits = new ArrayList<Deposit>();
        var omissions = new ArrayList<Omission>();
        var canonicalColumnIds = new TreeMap<String, List<String>>();
        var globalColumnIds = new HashSet<String>();
        var receiverIds = new TreeMap<>(net).keySet();
        for (String receiverId : receiverIds) {
            double remaining = net.get(receiverId);
            List<Column> columns = columnsByReceiver.get(receiverId);
            if (columns == null || columns.isEmpty()) {
                canonicalColumnIds.put(receiverId, List.of());
                omissions.add(new Omission(receiverId, remaining, "NO_FINITE_RECEIVER_COLUMNS"));
                continue;
            }
            if (columns.stream().anyMatch(Objects::isNull))
                throw new IllegalArgumentException("Finite receiver columns cannot contain null entries");
            var ordered = columns.stream().sorted(java.util.Comparator.comparing(Column::id)).toList();
            if (ordered.stream().map(Column::id).distinct().count() != ordered.size())
                throw new IllegalArgumentException("Finite receiver columns must have unique ids");
            for (Column column : ordered) {
                if (!column.receiverId().equals(receiverId))
                    throw new IllegalArgumentException("Finite column is owned by a foreign receiver: " + column.id());
                if (!globalColumnIds.add(column.id()))
                    throw new IllegalArgumentException("Finite column ids must be globally unique: " + column.id());
            }
            canonicalColumnIds.put(receiverId, ordered.stream().map(Column::id).toList());
            for (Column column : ordered) {
                if (!(remaining > 0)) break;
                double accepted = Math.min(remaining, column.capacityCubicMetres());
                if (!(accepted > 0)) continue;
                double height = accepted / column.solidAreaSquareMetres();
                if (!Double.isFinite(height) || height <= 0)
                    throw new IllegalArgumentException("Finite foot-slope deposit height overflowed: " + column.id());
                deposits.add(new Deposit(receiverId, column.id(), accepted, height));
                remaining = Math.max(0, remaining - accepted);
            }
            if (remaining > 0) {
                String reason = remaining <= volumeToleranceCubicMetres
                        ? "BELOW_VOLUME_TOLERANCE_REMAINDER"
                        : "FINITE_RECEIVER_CAPACITY_EXHAUSTED";
                omissions.add(new Omission(receiverId, remaining, reason));
            }
        }
        String fingerprint = NaturalDigests.digest(VERSION, transaction.fingerprint(), canonicalBalances(net),
                canonicalColumns(columnsByReceiver, net.keySet()), Double.toHexString(volumeToleranceCubicMetres),
                canonicalDeposits(deposits), canonicalOmissions(omissions));
        return new Result(net, canonicalColumnIds, deposits, omissions, fingerprint);
    }

    private static String canonicalBalances(Map<String, Double> values) {
        var text = new StringBuilder();
        values.forEach((id, value) -> text.append(id).append('=').append(Double.toHexString(value)).append(';'));
        return text.toString();
    }

    private static String canonicalColumns(Map<String, List<Column>> values, Set<String> receivers) {
        var text = new StringBuilder();
        var canonical = new TreeMap<String, List<Column>>();
        receivers.forEach(receiverId -> canonical.put(receiverId, values.getOrDefault(receiverId, List.of())));
        canonical.forEach((receiverId, columns) -> {
            text.append(receiverId).append('[');
            columns.stream().sorted(java.util.Comparator.comparing(Column::id)).forEach(column -> text
                    .append(column.id()).append(':').append(column.receiverId()).append(':')
                    .append(Double.toHexString(column.solidAreaSquareMetres())).append(':')
                    .append(Double.toHexString(column.availableHeightMetres())).append(';'));
            text.append(']');
        });
        return text.toString();
    }

    private static String canonicalDeposits(List<Deposit> values) {
        return values.stream().map(value -> value.receiverId() + ':' + value.columnId() + ':'
                + Double.toHexString(value.solidCubicMetres()) + ':' + Double.toHexString(value.heightMetres())).toList().toString();
    }

    private static String canonicalOmissions(List<Omission> values) {
        return values.stream().map(value -> value.receiverId() + ':' + Double.toHexString(value.solidCubicMetres())
                + ':' + value.reason()).toList().toString();
    }

    private static Map<String, Double> terminalBalances(SparseFootSlopeAccumulation.Result transaction) {
        var balance = new TreeMap<String, Double>();
        transaction.initialSolidByNode().forEach((id, initial) ->
                balance.put(id, transaction.finalSolidByNode().get(id) - initial));
        balance.entrySet().removeIf(entry -> entry.getValue() <= 0);
        return balance;
    }
}
