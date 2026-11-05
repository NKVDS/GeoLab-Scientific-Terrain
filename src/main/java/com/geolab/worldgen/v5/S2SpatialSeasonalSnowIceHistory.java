package com.geolab.worldgen.v5;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Caller-selected seasonal snow and ice histories on a global square lattice with fixed planimetric area.
 * Each cell uses a midpoint spatial approximation: its inherited bed sample is neither
 * the minimum nor the maximum bed elevation of the cell. The caller prescribes every
 * ice/snow surface elevation; neither thickness nor occupancy is inferred from volume,
 * cold temperature or altitude. There is no transport, erosion or evolving geometry,
 * and a completed ledger is not proof of an actual glacier or calibrated climate.
 * Unique keys prove disjointness only within this equal-cell-size plan, never across plans.
 * Selected cells are scenario supports, not a glacier mask or contributing drainage area.
 * Snow remains water equivalent: no firn/ice conversion or transport between cells.
 * Source and evidence strings declare identity, not authentication.
 */
public final class S2SpatialSeasonalSnowIceHistory {
    private S2SpatialSeasonalSnowIceHistory() {}
    public static final String VERSION = "s2-spatial-seasonal-snow-ice-history-v1";
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }

    public record Cell(int gridX, int gridZ, double initialSnowWaterCubicMetres, double initialIceCubicMetres,
                       String initialEvidence, List<S2SeasonalSnowIceHistory.Epoch> epochs) {
        public Cell {
            if (epochs != null) epochs = Collections.unmodifiableList(new ArrayList<>(epochs));
        }
    }
    public record Plan(long seed, double cellSizeMetres, double iceDensity,
                       double waterDensity, List<Cell> cells, long maximumCellEpochVisits) {
        public Plan {
            if (cells != null) cells = Collections.unmodifiableList(new ArrayList<>(cells));
        }
    }
    public record CellReport(int gridX, int gridZ, double centreX, double centreZ,
                             double bedElevationMetres, double areaSquareMetres,
                             S2SeasonalSnowIceHistory.Result history) {}
    /** Ice and water totals are volumes in cubic metres, for the matching caller interval. */
    public record EpochTotal(String epochId, double durationYears, boolean ablationSeasonEnd,
                             double initialSnowWater, double initialIce, double precipitationWater,
                             double snowfallWater, double rainWater, double meltedSnowWater,
                             double meltedIce, double meltWater, double finalSnowWater, double finalIce,
                             double waterResidual) {}
    public record Result(Status status, List<CellReport> cells, List<EpochTotal> totals,
                         String fingerprint) {
        public Result {
            cells = List.copyOf(cells);
            totals = List.copyOf(totals);
            if (status == null || (status == Status.COMPLETE
                    ? cells.isEmpty() || totals.isEmpty() || fingerprint == null || fingerprint.isBlank()
                    : !cells.isEmpty() || !totals.isEmpty() || fingerprint != null))
                throw new IllegalArgumentException("Atomic result required");
        }
    }
    private record Key(int x, int z) {}
    private record Support(double centreX, double centreZ, double area) {}

    public static Result evaluate(Plan plan, BooleanSupplier cancelled) {
        try {
            poll(cancelled);
            require(cancelled != null && plan != null && plan.cells() != null);
            require(!plan.cells().isEmpty() && plan.cells().size() <= 256);
            require(plan.maximumCellEpochVisits() >= 1 && plan.maximumCellEpochVisits() <= 262144);
            positive(plan.cellSizeMetres()); positive(plan.iceDensity()); positive(plan.waterDensity());
            require(plan.iceDensity() <= plan.waterDensity());
            double area = plan.cellSizeMetres() * plan.cellSizeMetres(); positive(area);
            var keys = new HashSet<Key>();
            List<S2SeasonalSnowIceHistory.Epoch> sequence = null;
            for (var cell : plan.cells()) {
                poll(cancelled);
                require(cell != null && cell.epochs() != null);
                require(keys.add(new Key(cell.gridX(), cell.gridZ())));
                require(!cell.epochs().isEmpty() && cell.epochs().size() <= 1024);
                support(cell, plan.cellSizeMetres(), area);
                if (sequence == null) {
                    sequence = cell.epochs();
                    if ((long) plan.cells().size() * sequence.size() > plan.maximumCellEpochVisits())
                        return failure(Status.WORK_BUDGET);
                }
                require(cell.epochs().size() == sequence.size());
                for (int i = 0; i < sequence.size(); i++) {
                    poll(cancelled);
                    var epoch = cell.epochs().get(i);
                    var reference = sequence.get(i);
                    require(epoch != null && reference != null);
                    text(epoch.id()); positive(epoch.durationYears());
                    require(epoch.id().equals(reference.id())
                            && epoch.durationYears() == reference.durationYears()
                            && epoch.ablationSeasonEnd() == reference.ablationSeasonEnd());
                }
            }
            var sorted = new ArrayList<>(plan.cells());
            sorted.sort(Comparator.comparingInt(Cell::gridX).thenComparingInt(Cell::gridZ));
            var relief = new S2InheritedRelief(plan.seed());
            var reports = new ArrayList<CellReport>();
            var totals = new ArrayList<EpochTotal>();
            for (var epoch : sequence)
                totals.add(new EpochTotal(epoch.id(), epoch.durationYears(), epoch.ablationSeasonEnd(),
                        0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0));
            long visits = 0;
            for (var cell : sorted) {
                poll(cancelled);
                var support = support(cell, plan.cellSizeMetres(), area);
                double bed = relief.elevation(support.centreX(), support.centreZ());
                finite(bed);
                poll(cancelled);
                for (var epoch : cell.epochs()) {
                    poll(cancelled);
                    finite(epoch.surfaceElevationMetres());
                    require(epoch.surfaceElevationMetres() >= bed);
                }
                long remaining = plan.maximumCellEpochVisits() - visits;
                if (remaining < cell.epochs().size()) return failure(Status.WORK_BUDGET);
                var history = S2SeasonalSnowIceHistory.evaluate(seasonalPlan(plan, cell), cancelled);
                poll(cancelled);
                if (history.status() != S2SeasonalSnowIceHistory.Status.COMPLETE)
                    return failure(Status.valueOf(history.status().name()));
                visits += history.steps().size();
                require(visits <= plan.maximumCellEpochVisits());
                reports.add(new CellReport(cell.gridX(), cell.gridZ(), support.centreX(), support.centreZ(),
                        bed, area, history));
                for (int i = 0; i < totals.size(); i++) {
                    poll(cancelled);
                    var previous = totals.get(i);
                    var step = history.steps().get(i);
                    totals.set(i, new EpochTotal(previous.epochId(), previous.durationYears(),
                            previous.ablationSeasonEnd(),
                            sum(previous.initialSnowWater(), step.initialSnowWater()),
                            sum(previous.initialIce(), step.initialIce()),
                            sum(previous.precipitationWater(), step.precipitationWater()),
                            sum(previous.snowfallWater(), step.snowfallWater()),
                            sum(previous.rainWater(), step.rainWater()),
                            sum(previous.meltedSnowWater(), step.meltedSnowWater()),
                            sum(previous.meltedIce(), step.meltedIce()),
                            sum(previous.meltWater(), step.meltWater()),
                            sum(previous.finalSnowWater(), step.finalSnowWater()),
                            sum(previous.finalIce(), step.finalIce()), 0));
                }
            }
            double waterPerIce = plan.iceDensity() / plan.waterDensity(); positive(waterPerIce);
            for (int i = 0; i < totals.size(); i++) {
                poll(cancelled);
                var total = totals.get(i);
                double availableSnow = sum(total.initialSnowWater(), total.snowfallWater());
                require(balanced(availableSnow - total.meltedSnowWater() - total.finalSnowWater(), availableSnow));
                require(balanced(total.initialIce() - total.meltedIce() - total.finalIce(), total.initialIce()));
                require(balanced(total.precipitationWater() - total.snowfallWater() - total.rainWater(),
                        total.precipitationWater()));
                double initialWater = total.initialIce() * waterPerIce; nonnegative(initialWater);
                double finalWater = total.finalIce() * waterPerIce; nonnegative(finalWater);
                double waterInput = sum(sum(total.initialSnowWater(), initialWater), total.precipitationWater());
                double waterOutput = sum(sum(total.rainWater(), total.meltWater()),
                        sum(total.finalSnowWater(), finalWater));
                double residual = waterInput - waterOutput;
                require(balanced(residual, Math.max(waterInput, waterOutput)));
                totals.set(i, new EpochTotal(total.epochId(), total.durationYears(), total.ablationSeasonEnd(),
                        total.initialSnowWater(), total.initialIce(), total.precipitationWater(),
                        total.snowfallWater(), total.rainWater(), total.meltedSnowWater(),
                        total.meltedIce(), total.meltWater(), total.finalSnowWater(), total.finalIce(), residual));
            }
            poll(cancelled);
            String fingerprint = fingerprint(plan, reports, totals);
            poll(cancelled);
            return new Result(Status.COMPLETE, reports, totals, fingerprint);
        } catch (CancellationException failure) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) { return failure(Status.REJECTED); }
    }

    /** Shared construction preserves the exact per-cell source identity for chronology adapters. */
    static S2SeasonalSnowIceHistory.Plan seasonalPlan(Plan plan, Cell cell) {
        var site = new S2SeasonalSnowIceHistory.Site(S2InheritedRelief.VERSION + "/seed=" + plan.seed(),
                "lattice/size=" + Double.toHexString(plan.cellSizeMetres())
                        + "/gx=" + cell.gridX() + "/gz=" + cell.gridZ(),
                plan.cellSizeMetres() * plan.cellSizeMetres(), cell.initialSnowWaterCubicMetres(),
                cell.initialIceCubicMetres(), cell.initialEvidence());
        return new S2SeasonalSnowIceHistory.Plan(site, plan.iceDensity(), plan.waterDensity(),
                cell.epochs(), cell.epochs().size());
    }

    /** The half-open support is [gx*s,(gx+1)*s) by [gz*s,(gz+1)*s). */
    private static Support support(Cell cell, double size, double area) {
        double lowX = (double) cell.gridX() * size, highX = ((double) cell.gridX() + 1) * size;
        double lowZ = (double) cell.gridZ() * size, highZ = ((double) cell.gridZ() + 1) * size;
        double centreX = ((double) cell.gridX() + .5) * size;
        double centreZ = ((double) cell.gridZ() + .5) * size;
        for (double corner : new double[] {lowX, highX, lowZ, highZ})
            require(Double.isFinite(corner) && Math.abs(corner) <= 30_000_000);
        require(centreX > lowX && centreX < highX && centreZ > lowZ && centreZ < highZ);
        return new Support(centreX, centreZ, area);
    }

    private static String fingerprint(Plan plan, List<CellReport> reports, List<EpochTotal> totals) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            writeString(out, VERSION); out.writeLong(plan.seed()); out.writeDouble(plan.cellSizeMetres());
            out.writeDouble(plan.iceDensity()); out.writeDouble(plan.waterDensity());
            writeString(out, Status.COMPLETE.name()); out.writeInt(reports.size());
            for (var report : reports) {
                out.writeInt(report.gridX()); out.writeInt(report.gridZ());
                out.writeDouble(report.centreX()); out.writeDouble(report.centreZ());
                out.writeDouble(report.bedElevationMetres()); out.writeDouble(report.areaSquareMetres());
                writeString(out, report.history().fingerprint());
            }
            out.writeInt(totals.size());
            for (var total : totals) {
                writeString(out, total.epochId()); out.writeDouble(total.durationYears());
                out.writeBoolean(total.ablationSeasonEnd());
                out.writeDouble(total.initialSnowWater()); out.writeDouble(total.initialIce());
                out.writeDouble(total.precipitationWater()); out.writeDouble(total.snowfallWater());
                out.writeDouble(total.meltedSnowWater());
                out.writeDouble(total.meltedIce()); out.writeDouble(total.rainWater());
                out.writeDouble(total.meltWater()); out.writeDouble(total.finalSnowWater());
                out.writeDouble(total.finalIce()); out.writeDouble(total.waterResidual());
            }
            out.flush();
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8); out.writeInt(bytes.length); out.write(bytes);
    }
    private static double sum(double a, double b) {
        nonnegative(a); nonnegative(b); double result = a + b; nonnegative(result); return result;
    }
    private static boolean balanced(double residual, double scale) {
        finite(residual); nonnegative(scale);
        return residual == 0 || (scale > 0 && Math.abs(residual) / scale <= 1e-10);
    }
    private static void require(boolean condition) {
        if (!condition) throw new IllegalArgumentException("Invalid spatial seasonal history contract");
    }
    private static void finite(double value) { require(Double.isFinite(value)); }
    private static void nonnegative(double value) { require(Double.isFinite(value) && value >= 0); }
    private static void positive(double value) { require(Double.isFinite(value) && value > 0); }
    private static void text(String value) { require(value != null && !value.isBlank()); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || (cancelled != null && cancelled.getAsBoolean()))
            throw new CancellationException();
    }
    private static Result failure(Status status) { return new Result(status, List.of(), List.of(), null); }
}
