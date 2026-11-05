package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Snow-cohort chronology on caller-selected, seed-bound lattice supports. This only
 * attaches layer receipts to the existing seasonal ledger: supports are not glacier
 * extent, snow does not become ice, and neither transport nor bed modification occurs.
 * The inherited bed is a midpoint sample; forcing and surface elevations remain prescribed.
 */
public final class S2SpatialSnowLayerHistory {
    private S2SpatialSnowLayerHistory() {}
    public static final String VERSION = "s2-spatial-snow-layer-history-v1";
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }

    public record Plan(S2SpatialSeasonalSnowIceHistory.Plan spatialPlan, long maximumLayerOperations) {}

    public record CellReport(int gridX, int gridZ, double centreX, double centreZ,
            double bedElevationMetres, double areaSquareMetres,
            S2SeasonalSnowIceHistory.Result seasonalHistory, S2SnowLayerHistory.Result history) {}

    public record Result(Status status, String spatialFingerprint, List<CellReport> cells,
            List<S2SpatialSeasonalSnowIceHistory.EpochTotal> totals, long layerOperations,
            String fingerprint) {
        public Result {
            cells = List.copyOf(cells);
            totals = List.copyOf(totals);
            if (status == null || (status == Status.COMPLETE
                    ? cells.isEmpty() || totals.isEmpty() || spatialFingerprint == null
                            || spatialFingerprint.isBlank() || fingerprint == null || fingerprint.isBlank()
                            || layerOperations < 0 || layerOperations > S2SnowLayerHistory.MAXIMUM_LAYER_OPERATIONS
                    : !cells.isEmpty() || !totals.isEmpty() || spatialFingerprint != null
                            || layerOperations != 0 || fingerprint != null))
                throw new IllegalArgumentException("Atomic result required");
        }
    }

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(cancelled != null && plan != null && plan.spatialPlan() != null);
            require(plan.maximumLayerOperations() >= 1
                    && plan.maximumLayerOperations() <= S2SnowLayerHistory.MAXIMUM_LAYER_OPERATIONS);
            var spatial = S2SpatialSeasonalSnowIceHistory.evaluate(plan.spatialPlan(), cancelled);
            poll(cancelled);
            if (spatial.status() != S2SpatialSeasonalSnowIceHistory.Status.COMPLETE)
                return failure(Status.valueOf(spatial.status().name()));

            var sorted = new ArrayList<>(plan.spatialPlan().cells());
            sorted.sort(Comparator.comparingInt(S2SpatialSeasonalSnowIceHistory.Cell::gridX)
                    .thenComparingInt(S2SpatialSeasonalSnowIceHistory.Cell::gridZ));
            var reports = new ArrayList<CellReport>();
            long operations = 0;
            for (int i = 0; i < spatial.cells().size(); i++) {
                poll(cancelled);
                var report = spatial.cells().get(i);
                var cell = sorted.get(i);
                require(cell.gridX() == report.gridX() && cell.gridZ() == report.gridZ());
                long remaining = plan.maximumLayerOperations() - operations;
                var seasonalPlan = S2SpatialSeasonalSnowIceHistory.seasonalPlan(plan.spatialPlan(), cell);
                var attached = S2SnowLayerHistory.attachValidated(
                        new S2SnowLayerHistory.Plan(seasonalPlan, remaining), report.history(), cancelled);
                poll(cancelled);
                if (attached.history().status() != S2SnowLayerHistory.Status.COMPLETE)
                    return failure(Status.valueOf(attached.history().status().name()));
                operations += attached.layerOperations();
                require(operations <= plan.maximumLayerOperations());
                reports.add(new CellReport(report.gridX(), report.gridZ(), report.centreX(), report.centreZ(),
                        report.bedElevationMetres(), report.areaSquareMetres(), report.history(), attached.history()));
            }
            poll(cancelled);
            String fingerprint = fingerprint(plan.maximumLayerOperations(), spatial.fingerprint(), reports, operations);
            poll(cancelled);
            return new Result(Status.COMPLETE, spatial.fingerprint(), reports, spatial.totals(), operations, fingerprint);
        } catch (CancellationException failure) {
            return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) {
            return failure(Status.REJECTED);
        }
    }

    private static String fingerprint(long budget, String spatialFingerprint, List<CellReport> reports, long operations) {
        try {
            var bytes = new ByteArrayOutputStream();
            var out = new DataOutputStream(bytes);
            write(out, VERSION);
            out.writeLong(budget);
            write(out, spatialFingerprint);
            out.writeLong(operations);
            out.writeInt(reports.size());
            for (var report : reports) {
                out.writeInt(report.gridX());
                out.writeInt(report.gridZ());
                write(out, report.history().fingerprint());
            }
            out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }

    private static void write(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        out.writeInt(bytes.length);
        out.write(bytes);
    }
    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid spatial snow layer contract");
    }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean()))
            throw new CancellationException();
    }
    private static Result failure(Status status) {
        return new Result(status, null, List.of(), List.of(), 0, null);
    }
}
