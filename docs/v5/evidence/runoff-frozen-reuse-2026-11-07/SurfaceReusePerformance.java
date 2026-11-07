package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

/** Sequential fresh-sampler comparison; compile against each version separately. */
public final class SurfaceReusePerformance {
    private static void putLong(MessageDigest digest, long value) {
        for (int shift = 56; shift >= 0; shift -= 8) digest.update((byte) (value >>> shift));
    }

    public static long surface(String phase) throws Exception {
        var field = new S2InheritedRelief(73);
        var material = new S2InheritedRockMass(73);
        var talus = new S2TalusRedistribution(new S2DrySlabHistory(field,
                new S2RunoffHistory(new S2RockfallHistory(field)), material));
        var incision = new S2BedrockRunoffHistory(talus, field, material, true);
        var snow = new S2AlpineSnowHistory(73, incision::sampleSupport);
        var columns = new S2AlpineSnowHistory.Column[2304];
        int i = 0;
        long start = System.nanoTime();
        for (int cz = 0; cz < 3; cz++) for (int cx = 0; cx < 3; cx++)
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                columns[i++] = snow.sample(-128 + cx * 16 + x, cz * 16 + z);
        long nanos = System.nanoTime() - start;
        var digest = MessageDigest.getInstance("SHA-256");
        long checksum = 0;
        for (var column : columns) {
            putLong(digest, Double.doubleToLongBits(column.terrain().bedrockY()));
            putLong(digest, Double.doubleToLongBits(column.terrain().coverMetres()));
            putLong(digest, Double.doubleToLongBits(column.snowWaterDepth()));
            checksum += column.topY();
        }
        if (checksum != 490614) throw new AssertionError("v13 surface checksum changed");
        System.out.println(phase + " cold_9_chunks_ms=" + nanos / 1e6
                + " checksum=" + checksum + " column_bits_sha256=" + HexFormat.of().formatHex(digest.digest()));
        return nanos;
    }

    private static void frozenCalls() throws Exception {
        int[] calls = {0, 0};
        S2BedrockRunoffHistory.Source source = (x, z) -> {
            calls[0]++;
            if (x >= -16 && x <= 16 && z >= -16 && z <= 16) calls[1]++;
            double bed = 200 - (x - .23) * (x - .23) - 1.7 * (z + .37) * (z + .37) + .11 * x * z;
            return new S2BedrockRunoffHistory.Frozen(new S2RockfallHistory.Column(bed, .1), bed - 2);
        };
        var patch = S2DistributedRunoff.evolve(source, -4, -4, 9, 9, () -> false);
        var digest = MessageDigest.getInstance("SHA-256");
        digest.update(patch.toString().getBytes(StandardCharsets.UTF_8));
        System.out.println("hill source_calls=" + calls[0] + " in_rectangle_calls=" + calls[1]
                + " materialized_cells=1089 full_patch_sha256=" + HexFormat.of().formatHex(digest.digest()));
    }

    public static void main(String[] args) throws Exception {
        frozenCalls();
        surface("warmup_excluded");
        surface("measured_1");
        surface("measured_2");
    }
}
