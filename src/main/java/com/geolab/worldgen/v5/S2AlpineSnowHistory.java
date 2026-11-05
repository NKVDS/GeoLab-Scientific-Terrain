package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Finite cold-climate history on a frozen v7 surface, not glacier or avalanche dynamics. */
public final class S2AlpineSnowHistory {
    public static final String VERSION = "s2-finite-seasonal-snow-history-v8";
    public static final int CELL_SIZE = 16, PATCH_SIDE = 4, EPOCHS = 4;
    public static final double WATER_DENSITY = 1000, DISPLAY_SNOW_DENSITY = 350;
    private static final int CACHE_LIMIT = 16;
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};
    @FunctionalInterface public interface SurfaceSource {
        S2RockfallHistory.Column sample(int x, int z, BooleanSupplier cancelled);
    }
    /** Water depths are metres of water per square metre of horizontal support. */
    public record Step(int epoch, double initialSnowWater, double snowfallWater, double rainWater,
                       double outgoingSnowWater, double incomingSnowWater, double meltedSnowWater,
                       double finalSnowWater, double waterResidual) {}
    public record Cell(int gridX, int gridZ, double surfaceElevation, List<Step> history) {
        public Cell { history = List.copyOf(history); }
        public double snowWaterDepth() { return history.getLast().finalSnowWater(); }
    }
    public record Patch(int minGridX, int minGridZ, int width, int depth, List<Cell> cells) {
        public Patch { cells = List.copyOf(cells); }
        public Cell cell(int x, int z) {
            long ix = (long) x - minGridX, iz = (long) z - minGridZ;
            if (ix < 0 || iz < 0 || ix >= width || iz >= depth)
                throw new IllegalArgumentException("Outside snow patch");
            return cells.get((int) iz * width + (int) ix);
        }
    }
    /** Snow depth is a display conversion with prescribed density, not compaction history. */
    public record Column(S2RockfallHistory.Column terrain, double snowWaterDepth) {
        public Column {
            Objects.requireNonNull(terrain);
            nonnegative(snowWaterDepth);
        }
        public double snowDepthMetres() { return snowWaterDepth * WATER_DENSITY / DISPLAY_SNOW_DENSITY; }
        public int snowEighths() {
            double units = StrictMath.floor(snowDepthMetres() * 8);
            if (!Double.isFinite(units) || units > 4096)
                throw new IllegalArgumentException("Snow exceeds native projection budget");
            return (int) units;
        }
        public int snowBlocks() { return snowEighths() / 8; }
        public int snowLayers() { return snowEighths() % 8; }
        public int topY() { return terrain.surfaceTop() + snowBlocks() + (snowLayers() == 0 ? 0 : 1); }
    }
    private record Key(int x, int z) {}
    private final long seed;
    private final SurfaceSource surface;
    private final Map<Key, Patch> patches = new LinkedHashMap<>(CACHE_LIMIT, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, Patch> entry) {
            return size() > CACHE_LIMIT;
        }
    };

    public S2AlpineSnowHistory(long seed, S2RunoffHistory surface) {
        this(seed, Objects.requireNonNull(surface)::sampleSupport);
    }
    S2AlpineSnowHistory(long seed, SurfaceSource surface) {
        this.seed = seed;
        this.surface = Objects.requireNonNull(surface);
    }
    public Column sample(int x, int z) {
        return sample(x, z, () -> Thread.currentThread().isInterrupted());
    }
    public Column sample(int x, int z, BooleanSupplier cancelled) {
        poll(cancelled);
        if (Math.abs((long) x) > 30_000_000 || Math.abs((long) z) > 30_000_000)
            throw new IllegalArgumentException("Snow column outside playable world domain");
        var terrain = surface.sample(x, z, cancelled);
        // Global centre lattice; identical interpolation at positive and negative patch boundaries.
        int gx = Math.floorDiv(x - CELL_SIZE / 2, CELL_SIZE);
        int gz = Math.floorDiv(z - CELL_SIZE / 2, CELL_SIZE);
        double tx = Math.floorMod(x - CELL_SIZE / 2, CELL_SIZE) / (double) CELL_SIZE;
        double tz = Math.floorMod(z - CELL_SIZE / 2, CELL_SIZE) / (double) CELL_SIZE;
        double water = 0;
        for (int iz = 0; iz < 2; iz++) for (int ix = 0; ix < 2; ix++) {
            poll(cancelled);
            int cx = gx + ix, cz = gz + iz;
            double weight = (ix == 0 ? 1 - tx : tx) * (iz == 0 ? 1 - tz : tz);
            if (weight != 0) water += weight * patch(cx, cz, cancelled).cell(cx, cz).snowWaterDepth();
        }
        poll(cancelled);
        return new Column(terrain, water);
    }
    private synchronized Patch patch(int gx, int gz, BooleanSupplier cancelled) {
        poll(cancelled);
        var key = new Key(Math.floorDiv(gx, PATCH_SIDE), Math.floorDiv(gz, PATCH_SIDE));
        Patch found = patches.get(key);
        if (found != null) return found;
        Patch ready = evolve(seed, surface, key.x() * PATCH_SIDE, key.z() * PATCH_SIDE,
                PATCH_SIDE, PATCH_SIDE, cancelled);
        poll(cancelled);
        patches.put(key, ready);
        return ready;
    }

    /** One frozen-donor hop per epoch; EPOCHS halo cells exactly enclose all causal inputs. */
    public static Patch evolve(long seed, SurfaceSource surface, int minX, int minZ,
                               int width, int depth, BooleanSupplier cancelled) {
        poll(cancelled);
        if (surface == null || width < 1 || depth < 1 || width > PATCH_SIDE || depth > PATCH_SIDE
                || Math.abs((long) minX) > 1_875_008 || Math.abs((long) minZ) > 1_875_008)
            throw new IllegalArgumentException("Unsupported snow patch");
        int w = width + 2 * EPOCHS, h = depth + 2 * EPOCHS;
        int originX = minX - EPOCHS, originZ = minZ - EPOCHS;
        // One extra ring supplies the frozen geometry for the first transport step.
        double[] elevation = new double[(w + 2) * (h + 2)];
        for (int z = -1; z <= h; z++) for (int x = -1; x <= w; x++) {
            poll(cancelled);
            int wx = centre(originX + x), wz = centre(originZ + z);
            var column = Objects.requireNonNull(surface.sample(wx, wz, cancelled));
            double y = column.bedrockY() + column.coverMetres();
            if (!Double.isFinite(y) || !Double.isFinite(column.coverMetres()) || column.coverMetres() < 0)
                throw new IllegalArgumentException("Invalid snow support surface");
            elevation[(z + 1) * (w + 2) + x + 1] = y;
        }
        double[] capacity = new double[w * h], weights = new double[w * h * 8];
        for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {
            poll(cancelled);
            int i = z * w + x, centre = (z + 1) * (w + 2) + x + 1;
            double total = 0, steepest = 0;
            for (int d = 0; d < 8; d++) {
                double drop = elevation[centre] - elevation[centre + DZ[d] * (w + 2) + DX[d]];
                double slope = Math.max(0, drop) / (CELL_SIZE * StrictMath.hypot(DX[d], DZ[d]));
                weights[i * 8 + d] = slope;
                total += slope;
                steepest = Math.max(steepest, StrictMath.toDegrees(StrictMath.atan(slope)));
            }
            if (total > 0) for (int d = 0; d < 8; d++) weights[i * 8 + d] /= total;
            capacity[i] = steepest <= 20 ? Double.POSITIVE_INFINITY
                    : .03 + .12 * StrictMath.exp(-.08 * Math.max(0, steepest - 20));
        }
        double[] snow = new double[w * h];
        var histories = new ArrayList<ArrayList<Step>>(width * depth);
        for (int i = 0; i < width * depth; i++) histories.add(new ArrayList<>());
        double offset = temperatureOffset(seed);
        for (int epoch = 0; epoch < EPOCHS; epoch++) {
            poll(cancelled);
            int ring = epoch;
            double[] available = new double[w * h], rain = new double[w * h];
            double[] snowfall = new double[w * h], meltDemand = new double[w * h];
            double[] outgoing = new double[w * h], incoming = new double[w * h];
            for (int z = ring; z < h - ring; z++) for (int x = ring; x < w - ring; x++) {
                poll(cancelled);
                int i = z * w + x;
                double y = elevation[(z + 1) * (w + 2) + x + 1];
                boolean cold = epoch % 2 == 0;
                double temperature = (cold ? -8 : 1.3) + offset - .0065 * (y - 128);
                double precipitation = (cold ? .6 : .3) * .5;
                double fraction = Math.clamp((2 - temperature) / 2, 0, 1);
                snowfall[i] = precipitation * fraction;
                rain[i] = precipitation - snowfall[i];
                available[i] = snow[i] + snowfall[i];
                meltDemand[i] = .5 * Math.max(0, temperature) * .5;
                outgoing[i] = Math.max(0, available[i] - capacity[i]);
            }
            // Frozen inventories: arrivals cannot move again until the next epoch.
            for (int z = ring; z < h - ring; z++) for (int x = ring; x < w - ring; x++) {
                poll(cancelled);
                int i = z * w + x;
                double remaining = outgoing[i];
                int last = -1;
                for (int d = 0; d < 8; d++) if (weights[i * 8 + d] > 0) last = d;
                for (int d = 0; d <= last; d++) if (weights[i * 8 + d] > 0) {
                    double amount = d == last ? remaining : Math.min(remaining, outgoing[i] * weights[i * 8 + d]);
                    remaining -= amount;
                    int nx = x + DX[d], nz = z + DZ[d];
                    if (nx >= 0 && nz >= 0 && nx < w && nz < h) incoming[nz * w + nx] += amount;
                }
            }
            double[] next = new double[w * h];
            for (int z = ring + 1; z < h - ring - 1; z++) for (int x = ring + 1; x < w - ring - 1; x++) {
                poll(cancelled);
                int i = z * w + x;
                double beforeMelt = Math.min(available[i], capacity[i]) + incoming[i];
                double melted = Math.min(beforeMelt, meltDemand[i]);
                next[i] = beforeMelt - melted;
                double residual = snow[i] + snowfall[i] + incoming[i] - outgoing[i] - melted - next[i];
                double scale = Math.max(1, snow[i] + snowfall[i] + incoming[i]);
                if (!Double.isFinite(next[i]) || next[i] < 0 || Math.abs(residual) > 32 * Math.ulp(scale))
                    throw new IllegalStateException("Snow water closure failed");
                int ox = x - EPOCHS, oz = z - EPOCHS;
                if (ox >= 0 && oz >= 0 && ox < width && oz < depth)
                    histories.get(oz * width + ox).add(new Step(epoch, snow[i], snowfall[i], rain[i],
                            outgoing[i], incoming[i], melted, next[i], residual));
            }
            snow = next;
        }
        var result = new ArrayList<Cell>(width * depth);
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            poll(cancelled);
            double y = elevation[(z + EPOCHS + 1) * (w + 2) + x + EPOCHS + 1];
            result.add(new Cell(minX + x, minZ + z, y, histories.get(z * width + x)));
        }
        return new Patch(minX, minZ, width, depth, result);
    }
    public static double temperatureOffset(long seed) {
        long mixed = seed ^ 0x736e6f772d76384cL;
        mixed = (mixed ^ (mixed >>> 30)) * 0xbf58476d1ce4e5b9L;
        mixed = (mixed ^ (mixed >>> 27)) * 0x94d049bb133111ebL;
        mixed ^= mixed >>> 31;
        return ((mixed >>> 11) * 0x1.0p-53 - .5) * .5;
    }
    private static int centre(int grid) {
        long world = (long) grid * CELL_SIZE + CELL_SIZE / 2;
        // v7 histories have a 1024m support halo; leave their internal halo room too.
        if (Math.abs(world) > 30_000_256)
            throw new IllegalArgumentException("Snow geometry outside supported world domain");
        return Math.toIntExact(world);
    }
    private static void nonnegative(double value) {
        if (!Double.isFinite(value) || value < 0) throw new IllegalArgumentException("Invalid snow water depth");
    }
    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean())
            throw new CancellationException("Snow history cancelled");
    }
}
