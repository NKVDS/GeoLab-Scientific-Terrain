package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Binds the pre-production F08 column allocator to a reconstructed native
 * sample window.  The adapter only re-expresses material already present in
 * the supplied transaction and reconstruction; it does not create terrain or
 * alter the v17/v18 production path.
 */
public final class SparseFootSlopeNativeProjection {
    public static final String VERSION = "sparse-foot-slope-native-projection-v1";

    /** A receiver-owned native metre coordinate. */
    public record NativeCoordinate(int x, int z) {}

    /** A coordinate that could not contribute a finite column. */
    public record ProjectionOmission(String receiverId, NativeCoordinate coordinate, String reason) {
        public ProjectionOmission {
            if (receiverId == null || receiverId.isBlank() || coordinate == null
                    || reason == null || reason.isBlank())
                throw new IllegalArgumentException("Invalid native projection omission");
        }
    }

    public record Result(SparseFootSlopeColumnAllocation.Result allocation,
                         List<ProjectionOmission> projectionOmissions,
                         String fingerprint) {
        public Result {
            Objects.requireNonNull(allocation, "finite column allocation");
            projectionOmissions = List.copyOf(projectionOmissions);
            if (fingerprint == null || fingerprint.isBlank())
                throw new IllegalArgumentException("Missing native projection identity");
        }

        public double requestedSolidCubicMetres() { return allocation.requestedSolidCubicMetres(); }
        public double depositedSolidCubicMetres() { return allocation.depositedSolidCubicMetres(); }
        public double omittedSolidCubicMetres() { return allocation.omittedSolidCubicMetres(); }
    }

    private SparseFootSlopeNativeProjection() {}

    /**
     * Projects explicitly owned native coordinates into the existing finite
     * column allocator. Unsupported coordinates are retained as metadata;
     * zero-capacity supported columns are represented by an explicit zero
     * capacity column so the allocator's conservation ledger remains complete.
     */
    public static Result project(SparseFootSlopeAccumulation.Result transaction,
                                 SparseHistoryReconstruction.NativeSamples samples,
                                 Map<String, List<NativeCoordinate>> coordinatesByReceiver,
                                 double volumeToleranceCubicMetres) {
        Objects.requireNonNull(transaction, "foot-slope transaction");
        Objects.requireNonNull(samples, "native samples");
        Objects.requireNonNull(coordinatesByReceiver, "native receiver ownership");
        if (!Double.isFinite(volumeToleranceCubicMetres) || volumeToleranceCubicMetres <= 0)
            throw new IllegalArgumentException("Native projection needs a positive tolerance");

        Map<String, Double> net = terminalBalances(transaction);
        coordinatesByReceiver.keySet().forEach(receiverId -> {
            if (receiverId == null || !net.containsKey(receiverId))
                throw new IllegalArgumentException("Native coordinates reference a foreign receiver: " + receiverId);
        });

        var columnsByReceiver = new TreeMap<String, List<SparseFootSlopeColumnAllocation.Column>>();
        var projectionOmissions = new ArrayList<ProjectionOmission>();
        var ownedCoordinates = new HashSet<Long>();
        for (String receiverId : net.keySet()) {
            List<NativeCoordinate> owned = coordinatesByReceiver.getOrDefault(receiverId, List.of());
            if (owned == null) throw new IllegalArgumentException("Native receiver ownership list is null");
            var ordered = new ArrayList<>(owned);
            if (ordered.stream().anyMatch(Objects::isNull))
                throw new IllegalArgumentException("Native receiver ownership cannot contain null coordinates");
            ordered.sort(java.util.Comparator.comparingInt(NativeCoordinate::x)
                    .thenComparingInt(NativeCoordinate::z));
            var columns = new ArrayList<SparseFootSlopeColumnAllocation.Column>();
            for (NativeCoordinate coordinate : ordered) {
                long key = coordinateKey(coordinate.x(), coordinate.z());
                if (!ownedCoordinates.add(key))
                    throw new IllegalArgumentException("Native coordinate is owned more than once: " + coordinate);
                String columnId = columnId(coordinate);
                SparseHistoryReconstruction.NativeSample sample;
                try {
                    sample = samples.at(coordinate.x(), coordinate.z());
                } catch (IllegalArgumentException outsideWindow) {
                    projectionOmissions.add(new ProjectionOmission(receiverId, coordinate,
                            "UNSUPPORTED_NATIVE_COORDINATE"));
                    continue;
                }
                if (!sample.supported() || sample.column() == null) {
                    projectionOmissions.add(new ProjectionOmission(receiverId, coordinate,
                            "UNSUPPORTED_NATIVE_COORDINATE"));
                    continue;
                }

                var column = sample.column();
                double porosity = column.porosity();
                double bulk = column.bulkSedimentThicknessMetres();
                double solid = column.solidPerAreaMetres();
                if (porosity < -volumeToleranceCubicMetres || porosity > 1 + volumeToleranceCubicMetres)
                    throw new IllegalArgumentException("Native column porosity is outside [0,1]: " + coordinate);
                double solidFraction = clampUnit(1 - porosity, volumeToleranceCubicMetres);
                double expectedSolid = solidFraction * Math.max(0, bulk);
                if (!Double.isFinite(expectedSolid)
                        || Math.abs(expectedSolid - Math.max(0, solid)) > volumeToleranceCubicMetres)
                    throw new IllegalArgumentException("Native solid-per-area disagrees with bulk/porosity: " + coordinate);
                if (!(expectedSolid > volumeToleranceCubicMetres)) {
                    projectionOmissions.add(new ProjectionOmission(receiverId, coordinate,
                            "ZERO_FINITE_COLUMN_CAPACITY"));
                    // Keep the coordinate in the allocator so the zero capacity is explicit.
                    columns.add(new SparseFootSlopeColumnAllocation.Column(columnId, receiverId, 1, 0));
                } else {
                    columns.add(new SparseFootSlopeColumnAllocation.Column(columnId, receiverId,
                            Math.max(volumeToleranceCubicMetres, solidFraction), Math.max(0, bulk)));
                }
            }
            columnsByReceiver.put(receiverId, List.copyOf(columns));
        }

        var allocation = SparseFootSlopeColumnAllocation.allocate(transaction, columnsByReceiver,
                volumeToleranceCubicMetres);
        String fingerprint = NaturalDigests.digest(VERSION, transaction.fingerprint(), samples.fingerprint(),
                canonicalOwnership(coordinatesByReceiver, net.keySet()), allocation.fingerprint(),
                canonicalOmissions(projectionOmissions), Double.toHexString(volumeToleranceCubicMetres));
        return new Result(allocation, projectionOmissions, fingerprint);
    }

    private static Map<String, Double> terminalBalances(SparseFootSlopeAccumulation.Result transaction) {
        var balance = new TreeMap<String, Double>();
        transaction.initialSolidByNode().forEach((id, initial) ->
                balance.put(id, transaction.finalSolidByNode().get(id) - initial));
        balance.entrySet().removeIf(entry -> entry.getValue() <= 0);
        return balance;
    }

    private static double clampUnit(double value, double tolerance) {
        if (value < 0 && value >= -tolerance) return 0;
        if (value > 1 && value <= 1 + tolerance) return 1;
        return value;
    }

    private static String columnId(NativeCoordinate coordinate) {
        return "native/" + coordinate.x() + "," + coordinate.z();
    }

    private static long coordinateKey(int x, int z) {
        return ((long) x << 32) ^ (z & 0xffffffffL);
    }

    private static String canonicalOwnership(Map<String, List<NativeCoordinate>> values,
                                             Set<String> receivers) {
        var text = new StringBuilder();
        for (String receiverId : new java.util.TreeSet<>(receivers)) {
            text.append(receiverId).append('[');
            values.getOrDefault(receiverId, List.of()).stream()
                    .sorted(java.util.Comparator.comparingInt(NativeCoordinate::x)
                            .thenComparingInt(NativeCoordinate::z))
                    .forEach(coordinate -> text.append(coordinate.x()).append(',').append(coordinate.z()).append(';'));
            text.append(']');
        }
        return text.toString();
    }

    private static String canonicalOmissions(List<ProjectionOmission> omissions) {
        return omissions.stream().map(value -> value.receiverId() + ':' + value.coordinate().x() + ','
                + value.coordinate().z() + ':' + value.reason()).toList().toString();
    }
}
