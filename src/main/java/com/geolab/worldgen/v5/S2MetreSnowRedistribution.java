package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * One frozen-donor gravity-settling event after the existing seasonal snow history.
 * Uses the final continuous ground at one-metre columns, without re-running climate,
 * changing rock/cover, adding precipitation, or moving arriving snow a second time.
 * The inherited slope-retention law is an uncalibrated hypothesis, not an avalanche
 * solver, equilibrium slope, glacier, or fine-scale climate reconstruction.
 */
public final class S2MetreSnowRedistribution {
    public static final String VERSION = "s2-metre-snow-redistribution-v17";
    public static final int PATCH_SIDE = 16, HALO = 2, CACHE_LIMIT = 32;
    private static final int WORLD_LIMIT = 30_000_000;
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};

    @FunctionalInterface public interface SurfaceSnowSource {
        S2AlpineSnowHistory.Column sample(int x, int z, BooleanSupplier cancelled);
    }

    /** A funded transfer of water-equivalent volume across a one-square-metre column. */
    public record Flux(int deltaX, int deltaZ, double waterCubicMetres) {}
    public record Cell(int x, int z, S2AlpineSnowHistory.Column column,
                       double originalSnowWater, double outgoingSnowWater,
                       double incomingSnowWater, double finalSnowWater, List<Flux> outgoing) {
        public Cell { outgoing = List.copyOf(outgoing); }
        public double residual() {
            return originalSnowWater + incomingSnowWater - outgoingSnowWater - finalSnowWater;
        }
    }
    public record Patch(int minX, int minZ, int width, int depth, List<Cell> cells) {
        public Patch { cells = List.copyOf(cells); }
        public Cell cell(int x, int z) {
            long ix = (long) x - minX, iz = (long) z - minZ;
            if (ix < 0 || iz < 0 || ix >= width || iz >= depth)
                throw new IllegalArgumentException("Outside metre snow patch");
            return cells.get((int) iz * width + (int) ix);
        }
    }
    private record Key(int x, int z) {}
    private final SurfaceSnowSource source;
    private final S2BoundedPatchCache<Key, Patch> patches = new S2BoundedPatchCache<>(CACHE_LIMIT);

    public S2MetreSnowRedistribution(SurfaceSnowSource source) {
        this.source = Objects.requireNonNull(source);
    }
    public S2AlpineSnowHistory.Column sample(int x, int z) {
        return sample(x, z, () -> Thread.currentThread().isInterrupted());
    }
    public S2AlpineSnowHistory.Column sample(int x, int z, BooleanSupplier cancelled) {
        return cell(x, z, cancelled).column();
    }
    public Cell cell(int x, int z, BooleanSupplier cancelled) {
        poll(cancelled);
        requirePublishable(x, z);
        var key = new Key(Math.floorDiv(x, PATCH_SIDE), Math.floorDiv(z, PATCH_SIDE));
        Patch patch = patches.get(key, cancelled, () -> {
            // Reject only the two columns lacking input support at the hard world edge.
            // Clip a cache patch there; never invent exterior snow or clamp coordinates.
            int minX = Math.max(-WORLD_LIMIT + HALO, key.x() * PATCH_SIDE);
            int minZ = Math.max(-WORLD_LIMIT + HALO, key.z() * PATCH_SIDE);
            int maxX = Math.min(WORLD_LIMIT - HALO, key.x() * PATCH_SIDE + PATCH_SIDE - 1);
            int maxZ = Math.min(WORLD_LIMIT - HALO, key.z() * PATCH_SIDE + PATCH_SIDE - 1);
            return evolve(source, minX, minZ, maxX - minX + 1, maxZ - minZ + 1, cancelled);
        });
        poll(cancelled);
        return patch.cell(x, z);
    }

    /**
     * Bounded G1 event on a half-open owned window. Two terrain rings close all
     * receiver/donor slope dependencies; one snow ring funds incoming transfers.
     * This implementation reads both through the joint source, at most 400 columns.
     * List order is fixed locally, so overlapping windows give bit-identical cells.
     */
    public static Patch evolve(SurfaceSnowSource source, int minX, int minZ,
                               int width, int depth, BooleanSupplier cancelled) {
        poll(cancelled);
        Objects.requireNonNull(source);
        if (width < 1 || depth < 1 || width > PATCH_SIDE || depth > PATCH_SIDE)
            throw new IllegalArgumentException("Unsupported metre snow window");
        requirePublishable(minX, minZ);
        requirePublishable(Math.addExact(minX, width - 1), Math.addExact(minZ, depth - 1));
        int w = width + 2 * HALO, h = depth + 2 * HALO;
        var columns = new S2AlpineSnowHistory.Column[w * h];
        double[] ground = new double[w * h], outgoing = new double[w * h];
        double[] flux = new double[w * h * 8];
        for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {
            poll(cancelled);
            int i = z * w + x;
            var column = Objects.requireNonNull(source.sample(minX + x - HALO, minZ + z - HALO, cancelled));
            double bed = column.terrain().bedrockY(), cover = column.terrain().coverMetres();
            if (!Double.isFinite(bed) || !Double.isFinite(cover) || cover < 0 || !Double.isFinite(bed + cover))
                throw new IllegalArgumentException("Invalid metre snow ground");
            column.snowEighths(); // refuse an unrepresentable input before publishing anything
            columns[i] = column;
            ground[i] = bed + cover;
        }
        // Donor geometry and inventories remain frozen throughout this event.
        for (int z = 1; z < h - 1; z++) for (int x = 1; x < w - 1; x++) {
            poll(cancelled);
            int i = z * w + x, last = -1;
            double sum = 0, steepest = 0;
            for (int d = 0; d < 8; d++) {
                double slope = Math.max(0, ground[i] - ground[i + DZ[d] * w + DX[d]])
                        / StrictMath.hypot(DX[d], DZ[d]);
                flux[i * 8 + d] = slope;
                sum += slope;
                steepest = Math.max(steepest, slope);
                if (slope > 0) last = d;
            }
            double angle = StrictMath.toDegrees(StrictMath.atan(steepest));
            double capacity = angle <= 20 ? Double.POSITIVE_INFINITY
                    : .03 + .12 * StrictMath.exp(-.08 * (angle - 20));
            outgoing[i] = Math.max(0, columns[i].snowWaterDepth() - capacity);
            double remaining = outgoing[i];
            for (int d = 0; d < 8; d++) {
                double slope = flux[i * 8 + d];
                double amount = slope == 0 ? 0 : d == last ? remaining
                        : Math.min(remaining, outgoing[i] * (slope / sum));
                flux[i * 8 + d] = amount;
                remaining -= amount;
            }
        }
        var cells = new ArrayList<Cell>(width * depth);
        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            poll(cancelled);
            int i = (z + HALO) * w + x + HALO;
            double incoming = 0;
            var transfers = new ArrayList<Flux>();
            for (int d = 0; d < 8; d++) {
                int donor = i + DZ[d] * w + DX[d];
                incoming += flux[donor * 8 + 7 - d];
                if (flux[i * 8 + d] > 0)
                    transfers.add(new Flux(DX[d], DZ[d], flux[i * 8 + d]));
            }
            double original = columns[i].snowWaterDepth();
            double finalWater = (original - outgoing[i]) + incoming;
            var column = new S2AlpineSnowHistory.Column(columns[i].terrain(), finalWater);
            column.snowEighths();
            var cell = new Cell(minX + x, minZ + z, column, original, outgoing[i], incoming, finalWater, transfers);
            if (Math.abs(cell.residual()) > 32 * Math.ulp(Math.max(1, original + incoming)))
                throw new IllegalStateException("Metre snow water closure failed");
            cells.add(cell);
        }
        poll(cancelled);
        return new Patch(minX, minZ, width, depth, cells);
    }
    private static void requirePublishable(int x, int z) {
        if (Math.abs((long) x) > WORLD_LIMIT - HALO || Math.abs((long) z) > WORLD_LIMIT - HALO)
            throw new IllegalArgumentException("Metre snow column lacks complete two-metre world-edge support");
    }
    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())
            throw new CancellationException("Metre snow redistribution cancelled");
    }
}
