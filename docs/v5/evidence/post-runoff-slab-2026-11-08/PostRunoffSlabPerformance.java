package com.geolab.worldgen.v5;

import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Cold-sampler comparison; JVM-only, not Minecraft timing. */
public final class PostRunoffSlabPerformance {
    private static final long DEADLINE_NANOS = 60_000_000_000L;
    private static final int COLUMNS = 2304;

    private record Result(long nanos, long checksum, String digest) {}

    private static BooleanSupplier deadline(long end) {
        return () -> System.nanoTime() >= end;
    }

    private static Result run(boolean candidate, String phase) throws Exception {
        var field = new S2InheritedRelief(73);
        var material = new S2InheritedRockMass(73);
        var talus = new S2TalusRedistribution(new S2DrySlabHistory(field,
                new S2RunoffHistory(new S2RockfallHistory(field)), material));
        BooleanSupplier cancelled = deadline(System.nanoTime() + DEADLINE_NANOS);
        S2AlpineSnowHistory.SurfaceSource surface;
        if (candidate) {
            var slab = new S2PostRunoffSlabHistory(talus, field, material);
            surface = slab::sampleSupport;
        } else {
            var runoff = new S2MaterialAwareRunoffHistory(talus, field, material);
            surface = runoff::sampleSupport;
        }
        var snow = new S2AlpineSnowHistory(73, surface);
        var columns = new S2AlpineSnowHistory.Column[COLUMNS];
        int i = 0;
        long start = System.nanoTime();
        try {
            for (int cz = 0; cz < 3; cz++) for (int cx = 0; cx < 3; cx++)
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                    if (cancelled.getAsBoolean()) throw new CancellationException("Performance workload exceeded 60 seconds");
                    columns[i++] = snow.sample(-128 + cx * 16 + x, cz * 16 + z, cancelled);
                }
        } catch (CancellationException timeout) {
            throw new IllegalStateException(phase + " " + (candidate ? "candidate" : "v15")
                    + " exceeded 60 seconds", timeout);
        }
        long nanos = System.nanoTime() - start;
        var digest = MessageDigest.getInstance("SHA-256");
        long checksum = 0;
        for (var column : columns) {
            digest.update(longBytes(Double.doubleToLongBits(column.terrain().bedrockY())));
            digest.update(longBytes(Double.doubleToLongBits(column.terrain().coverMetres())));
            digest.update(longBytes(Double.doubleToLongBits(column.snowWaterDepth())));
            checksum += column.topY();
        }
        var result = new Result(nanos, checksum, HexFormat.of().formatHex(digest.digest()));
        System.out.println(phase + " model=" + (candidate ? "candidate" : "v15")
                + " cold_9_chunks_ms=" + nanos / 1e6 + " checksum=" + checksum
                + " column_bits_sha256=" + result.digest());
        return result;
    }

    private static byte[] longBytes(long value) {
        byte[] bytes = new byte[Long.BYTES];
        for (int i = 0; i < bytes.length; i++) bytes[i] = (byte)(value >>> (56 - i * 8));
        return bytes;
    }

    public static void main(String[] args) throws Exception {
        System.out.println("paired warmup, excluded:");
        run(false, "warmup");
        run(true, "warmup");
        System.out.println("measured fresh samplers; alternate order:");
        run(false, "measured_1");
        run(true, "measured_1");
        run(true, "measured_2");
        run(false, "measured_2");
    }
}
