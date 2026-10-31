package com.geolab.worldgen.v5;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** One finite storm, directional redistribution, then temperature-index melt.
 * No avalanches, energy-balance solution, compaction or ongoing weather.
 * Temperature-index/SWE sources and uncalibrated wind closure: docs/v5/S1-SNOW-MODEL.md. */
public final class V5S1SnowSnapshot {
    public static final String MODEL = "v5-s1-finite-storm-snow-v2-solar-horizon";
    public static final String SHELTERED_MODEL = "v5-s1-finite-storm-snow-v3-upwind-shelter";
    private V5S1SnowSnapshot() {}

    public record Forcing(double precipitationWaterEquivalentMetres, double stormTemperatureCelsius,
                          double thawTemperatureCelsius, double referenceElevationMetres,
                          double lapseKelvinPerMetre, double thawDays,
                          double meltWaterEquivalentMetresPerKelvinDay,
                          double snowDensityKilogramsPerCubicMetre,
                          double windAzimuthRadians, double mobileFraction, int fetchMetres,
                          double solarAzimuthRadians, double solarElevationRadians, int horizonDistanceMetres) {
        public Forcing {
            for (double v : new double[]{precipitationWaterEquivalentMetres, stormTemperatureCelsius,
                    thawTemperatureCelsius, referenceElevationMetres, lapseKelvinPerMetre, thawDays,
                    meltWaterEquivalentMetresPerKelvinDay, snowDensityKilogramsPerCubicMetre,
                    windAzimuthRadians, mobileFraction, solarAzimuthRadians, solarElevationRadians})
                if (!Double.isFinite(v)) throw new IllegalArgumentException("Nonfinite snow forcing");
            if (precipitationWaterEquivalentMetres < 0 || precipitationWaterEquivalentMetres > 1
                    || Math.abs(stormTemperatureCelsius) > 50 || Math.abs(thawTemperatureCelsius) > 50
                    || lapseKelvinPerMetre > 0 || lapseKelvinPerMetre < -.02
                    || thawDays < 0 || thawDays > 90 || meltWaterEquivalentMetresPerKelvinDay < 0
                    || meltWaterEquivalentMetresPerKelvinDay > .02
                    || snowDensityKilogramsPerCubicMetre < 50 || snowDensityKilogramsPerCubicMetre > 600
                    || mobileFraction < 0 || mobileFraction > 1 || fetchMetres < 1 || fetchMetres > 32
                    || solarElevationRadians <= 0 || solarElevationRadians > Math.PI / 2
                    || horizonDistanceMetres < 1 || horizonDistanceMetres > 32)
                throw new IllegalArgumentException("Snow forcing exceeds the finite event model");
        }
        public Forcing(double precipitationWaterEquivalentMetres, double stormTemperatureCelsius,
                       double thawTemperatureCelsius, double referenceElevationMetres, double lapseKelvinPerMetre,
                       double thawDays, double meltWaterEquivalentMetresPerKelvinDay,
                       double snowDensityKilogramsPerCubicMetre, double windAzimuthRadians,
                       double mobileFraction, int fetchMetres) {
            this(precipitationWaterEquivalentMetres, stormTemperatureCelsius, thawTemperatureCelsius,
                    referenceElevationMetres, lapseKelvinPerMetre, thawDays,
                    meltWaterEquivalentMetresPerKelvinDay, snowDensityKilogramsPerCubicMetre,
                    windAzimuthRadians, mobileFraction, fetchMetres, Math.PI / 4, Math.toRadians(35), 24);
        }
        public static Forcing development(V5S1SceneRequest request) {
            return new Forcing(.06, -4, -2, request.baseElevationMetres(), -.0065,
                    2, .003, 300, Math.PI / 2, .6, 16, Math.PI / 4, Math.toRadians(35), 24);
        }
    }
    public record Limits(int maximumCells, long maximumWork) {
        public Limits {
            if (maximumCells < 1 || maximumCells > 1_048_576 || maximumWork < 1)
                throw new IllegalArgumentException("Invalid snow admission");
        }
        public static Limits development() { return new Limits(1_048_576, 40_000_000); }
    }
    public record Cell(int x, int z, double snowfallWaterEquivalentMetres,
                       double localWaterEquivalentMetres, double receivedWaterEquivalentMetres,
                       double meltWaterEquivalentMetres, double retainedWaterEquivalentMetres,
                       int layers, double unrepresentedSnowDepthMetres, double solarExposure) {}
    public record Ledger(double precipitationWaterEquivalentCubicMetres,
                         double rainWaterEquivalentCubicMetres, double meltWaterEquivalentCubicMetres,
                         double boundaryWindExportWaterEquivalentCubicMetres,
                         double suspendedWaterEquivalentCubicMetres, double retainedWaterEquivalentCubicMetres,
                         double realizedSnowCubicMetres, double unrepresentedSnowCubicMetres,
                         double residualWaterEquivalentCubicMetres) {}

    public static final class Result {
        private final String parent, geometry, fingerprint, modelVersion;
        private final Forcing forcing;
        private final int width, depth;
        private final List<Cell> cells;
        private final Ledger ledger;
        private final long work;
        private final double[] shelter;
        private Result(String parent, SparseHistoryReconstruction.FrozenField field, Forcing forcing,
                       int width, int depth, List<Cell> cells, Ledger ledger, long work, double[] shelter) {
            this.parent = parent; geometry = field.fingerprint(); this.forcing = forcing;
            this.width = width; this.depth = depth; this.cells = List.copyOf(cells); this.ledger = ledger; this.work = work;
            this.shelter = shelter == null ? null : shelter.clone();
            modelVersion = shelter == null ? MODEL : SHELTERED_MODEL;
            fingerprint = shelter == null ? GeologicalHistory.digest(MODEL, parent, geometry, forcing.toString(),
                    width + "/" + depth, cellFingerprint(this.cells), ledger.toString())
                    : GeologicalHistory.digest(SHELTERED_MODEL, parent, geometry, forcing.toString(),
                    width + "/" + depth, cellFingerprint(this.cells), ledger.toString(), shelterFingerprint(this.shelter));
        }
        public String fingerprint() { return fingerprint; }
        public String modelVersion() { return modelVersion; }
        public double shelterRadians(int x, int z) {
            if (shelter == null) throw new IllegalStateException("Shelter is not computed by the legacy model");
            if (x < 0 || z < 0 || x >= width || z >= depth) throw new IllegalArgumentException("Shelter query outside finite support");
            return shelter[z * width + x];
        }
        public String parentFingerprint() { return parent; }
        public String finalGeometryFingerprint() { return geometry; }
        public Forcing forcing() { return forcing; }
        public List<Cell> cells() { return cells; }
        public Ledger ledger() { return ledger; }
        public long workConsumed() { return work; }
        public int layers(int x, int z) {
            if (x < 0 || z < 0 || x > width || z > depth) throw new IllegalArgumentException("Snow query outside finite support");
            // The last solid node has no unit footprint extending beyond the hull.
            return x == width || z == depth ? 0 : cells.get(z * width + x).layers();
        }
        public void requireBound(V5S1SceneRequest request, String history, String finalGeometry) {
            if (!parent.equals(history) || !geometry.equals(finalGeometry)
                    || width != (request.width() - 1) * request.cellSizeMetres()
                    || depth != (request.depth() - 1) * request.cellSizeMetres())
                throw new IllegalStateException("Snow snapshot belongs to a different history/geometry/domain");
            double scale = Math.max(1, ledger.precipitationWaterEquivalentCubicMetres());
            if (Math.abs(ledger.residualWaterEquivalentCubicMetres()) > scale * 1e-9
                    || ledger.realizedSnowCubicMetres() < 0 || ledger.unrepresentedSnowCubicMetres() < 0)
                throw new IllegalStateException("Snow snapshot ledger is not closed");
        }
    }
    private static String shelterFingerprint(double[] values) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            var bytes = java.nio.ByteBuffer.allocate(Double.BYTES);
            for (double value : values) {
                PlanningCancellation.checkpoint(); bytes.clear(); bytes.putDouble(value); digest.update(bytes.array());
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static String cellFingerprint(List<Cell> cells) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
        var bytes = java.nio.ByteBuffer.allocate(72);
            for (var c : cells) {
                PlanningCancellation.checkpoint(); bytes.clear();
                bytes.putInt(c.x()).putInt(c.z()).putDouble(c.snowfallWaterEquivalentMetres())
                        .putDouble(c.localWaterEquivalentMetres()).putDouble(c.receivedWaterEquivalentMetres())
                        .putDouble(c.meltWaterEquivalentMetres()).putDouble(c.retainedWaterEquivalentMetres())
                        .putInt(c.layers()).putDouble(c.unrepresentedSnowDepthMetres()).putDouble(c.solarExposure());
                digest.update(bytes.array(), 0, bytes.position());
            }
            return java.util.HexFormat.of().formatHex(digest.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }

    private static final class Work {
        private final long maximum;
        private long used;
        private Work(long maximum) { this.maximum = maximum; }
        private void add(long amount) {
            PlanningCancellation.checkpoint();
            if (amount < 0 || amount > maximum - used) throw new IllegalStateException("Finite snow event work exhausted");
            used += amount;
        }
    }

    public static Result compile(V5S1SceneRequest request, String history,
                                 SparseHistoryReconstruction.FrozenField field, Forcing forcing, Limits limits) {
        return compileEvent(request, history, field, forcing, limits, false);
    }

    public static Result compileSheltered(V5S1SceneRequest request, String history,
                                 SparseHistoryReconstruction.FrozenField field, Forcing forcing, Limits limits) {
        return compileEvent(request, history, field, forcing, limits, true);
    }

    private static Result compileEvent(V5S1SceneRequest request, String history,
                                 SparseHistoryReconstruction.FrozenField field, Forcing forcing, Limits limits,
                                 boolean sheltered) {
        Objects.requireNonNull(request); Objects.requireNonNull(field); Objects.requireNonNull(forcing); Objects.requireNonNull(limits);
        if (history == null || history.isBlank()) throw new IllegalArgumentException("Missing snow parent identity");
        var work = new Work(limits.maximumWork()); work.add(1);
        double spanX = (request.width() - 1) * request.cellSizeMetres();
        double spanZ = (request.depth() - 1) * request.cellSizeMetres();
        if (spanX != Math.rint(spanX) || spanZ != Math.rint(spanZ)
                || spanX * spanZ > limits.maximumCells()
                || spanX * spanZ * (6L + forcing.fetchMetres() + forcing.horizonDistanceMetres()
                        + (sheltered ? 2L + forcing.fetchMetres() : 0)) > limits.maximumWork() - work.used)
            throw new IllegalArgumentException("Snow unit-cell domain exceeds admission or lacks whole-metre support");
        int width = (int) spanX, depth = (int) spanZ, count = Math.multiplyExact(width, depth);
        var heights = new double[count]; var local = new double[count]; var incoming = new double[count];
        var snowfall = new double[count]; var windSlope = new double[count]; var slope = new double[count];
        var gxValues = new double[count]; var gzValues = new double[count]; var solarExposure = new double[count];
        double rain = 0, boundary = 0, suspended = 0;
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            work.add(1); heights[z * width + x] = field.sample(x + .5, z + .5).surfaceYMetres();
        }
        double wx = Math.cos(forcing.windAzimuthRadians()), wz = Math.sin(forcing.windAzimuthRadians());
        double[] shelter = sheltered ? new double[count] : null;
        if (sheltered) for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            work.add(1); int i = z * width + x, previous = i;
            double maximum = Double.NEGATIVE_INFINITY;
            for (int distance = 1; distance <= forcing.fetchMetres(); distance++) {
                work.add(1);
                int hx = x - (int) Math.round(wx * distance), hz = z - (int) Math.round(wz * distance);
                if (Math.hypot(hx - x, hz - z) > forcing.fetchMetres()) continue;
                if (hx < 0 || hz < 0 || hx >= width || hz >= depth) break;
                int next = hz * width + hx;
                if (next == previous) continue;
                previous = next;
                maximum = Math.max(maximum, Math.atan2(heights[next] - heights[i], Math.hypot(hx - x, hz - z)));
            }
            shelter[i] = maximum == Double.NEGATIVE_INFINITY ? 0 : maximum;
        }
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            work.add(1); int i = z * width + x;
            int left = Math.max(0, x - 1), right = Math.min(width - 1, x + 1);
            int north = Math.max(0, z - 1), south = Math.min(depth - 1, z + 1);
            double gx = (heights[z * width + right] - heights[z * width + left]) / (right - left);
            double gz = (heights[south * width + x] - heights[north * width + x]) / (south - north);
            gxValues[i] = gx; gzValues[i] = gz;
            windSlope[i] = gx * wx + gz * wz; slope[i] = Math.hypot(gx, gz);
            double temperature = forcing.stormTemperatureCelsius()
                    + forcing.lapseKelvinPerMetre() * (heights[i] - forcing.referenceElevationMetres());
            double fraction = clamp((2 - temperature) / 2);
            snowfall[i] = forcing.precipitationWaterEquivalentMetres() * fraction;
            rain += forcing.precipitationWaterEquivalentMetres() - snowfall[i];
        }
        double sx = Math.cos(forcing.solarAzimuthRadians()), sz = Math.sin(forcing.solarAzimuthRadians());
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            work.add(1); int i = z * width + x;
            double sinElevation = Math.sin(forcing.solarElevationRadians());
            double cosElevation = Math.cos(forcing.solarElevationRadians());
            double incidence = Math.max(0, (sinElevation - cosElevation * (gxValues[i] * sx + gzValues[i] * sz))
                    / (sinElevation * Math.sqrt(1 + gxValues[i] * gxValues[i] + gzValues[i] * gzValues[i])));
            double horizon = Double.NEGATIVE_INFINITY;
            int previous = i;
            for (int distance = 1; distance <= forcing.horizonDistanceMetres(); distance++) {
                work.add(1);
                int hx = x + (int) Math.round(sx * distance), hz = z + (int) Math.round(sz * distance);
                if (hx < 0 || hz < 0 || hx >= width || hz >= depth) break;
                int hi = hz * width + hx;
                if (hi == previous) continue;
                previous = hi;
                horizon = Math.max(horizon, Math.atan2(heights[hi] - heights[i], distance));
            }
            double direct = horizon >= forcing.solarElevationRadians() ? .15 : 1;
            solarExposure[i] = Math.min(1, incidence) * direct;
        }
        // Single finite event: donors spend their own snowfall once; received snow is not re-donated.
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            work.add(1); int i = z * width + x;
            double mobility = forcing.mobileFraction() * clamp(.5 + windSlope[i] + slope[i] / 2);
            if (sheltered) mobility *= 1 - clamp(Math.max(shelter[i], 0) / Math.atan(.5));
            double mobile = snowfall[i] * mobility;
            local[i] = snowfall[i] - mobile;
            if (mobile == 0) continue;
            boolean resolved = false; int previous = i;
            for (int step = 1; step <= forcing.fetchMetres(); step++) {
                work.add(1);
                int nx = x + (int) Math.round(wx * step), nz = z + (int) Math.round(wz * step);
                if (sheltered && Math.hypot(nx - x, nz - z) > forcing.fetchMetres()) continue;
                if (nx < 0 || nz < 0 || nx >= width || nz >= depth) {
                    boundary += mobile; resolved = true; break;
                }
                int next = nz * width + nx;
                if (next == previous) continue;
                previous = next;
                if ((sheltered ? shelter[next] > Math.atan(.05) : windSlope[next] < -.05)
                        && slope[next] < .7 && heights[i] - heights[next] > .25) {
                    incoming[next] += mobile; resolved = true; break;
                }
            }
            if (!resolved) suspended += mobile;
        }
        var cells = new ArrayList<Cell>(count);
        double melted = 0, retained = 0, cubes = 0, remainder = 0;
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            work.add(1); int i = z * width + x;
            double temperature = forcing.thawTemperatureCelsius()
                    + forcing.lapseKelvinPerMetre() * (heights[i] - forcing.referenceElevationMetres());
            double available = local[i] + incoming[i];
            double melt = Math.min(available, Math.max(0, temperature) * forcing.thawDays()
                    * forcing.meltWaterEquivalentMetresPerKelvinDay() * solarExposure[i]);
            double stock = available - melt, snowDepth = stock * 1000 / forcing.snowDensityKilogramsPerCubicMetre();
            int layers = (int) Math.floor(Math.min(8, snowDepth * 8));
            double left = snowDepth - layers / 8.0;
            if (!Double.isFinite(left) || left < 0) throw new IllegalStateException("Invalid conservative snow quantization");
            cells.add(new Cell(x, z, snowfall[i], local[i], incoming[i], melt, stock, layers, left, solarExposure[i]));
            melted += melt; retained += stock; cubes += layers / 8.0; remainder += left;
        }
        work.add(count);
        double precipitation = count * forcing.precipitationWaterEquivalentMetres();
        double residual = precipitation - rain - melted - boundary - suspended - retained;
        if (!Double.isFinite(residual) || Math.abs(residual) > Math.max(1, precipitation) * 1e-9
                || Math.abs((cubes + remainder) * forcing.snowDensityKilogramsPerCubicMetre() / 1000 - retained)
                    > Math.max(1, precipitation) * 1e-9)
            throw new IllegalStateException("Finite snow precipitation/transport/melt/native accounting does not close");
        var ledger = new Ledger(precipitation, rain, melted, boundary, suspended, retained, cubes, remainder, residual);
        if (sheltered) work.add(count);
        var result = new Result(history, field, forcing, width, depth, cells, ledger, work.used, shelter);
        PlanningCancellation.checkpoint(); return result;
    }
    private static double clamp(double v) { return Math.max(0, Math.min(1, v)); }
}
