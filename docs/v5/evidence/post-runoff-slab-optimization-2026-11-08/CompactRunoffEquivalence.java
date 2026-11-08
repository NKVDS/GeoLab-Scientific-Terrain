package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicInteger;

/** Standalone before/after evidence probe; not a timing benchmark. */
public final class CompactRunoffEquivalence {
    private static final S2PostRunoffSlabHistory.Source HILL = (x, z) -> {
        double bed = 200 - (x - .23) * (x - .23)
                - 1.7 * (z + .37) * (z + .37) + .11 * x * z;
        return frozen(bed, bed - 2, 0);
    };
    private static final S2PostRunoffSlabHistory.Source WEAK = (x, z) -> {
        double bed = 100 - 1.5 * Math.max(0, Math.min(40, x * 4.));
        return frozen(bed, bed - 2, 0);
    };

    public static void main(String[] args) throws Exception {
        var large = run("hill-negative-9", HILL, -4, -4, 9, 9);
        var overlap = run("hill-asymmetric-3x7", HILL, -2, -3, 3, 7);
        for (int z = -3; z < 4; z++) for (int x = -2; x < 1; x++) {
            if (!large.node(x, z).equals(overlap.node(x, z)))
                throw new AssertionError("Unequal overlap at " + x + "," + z);
        }
        run("hill-positive-17", HILL, 2, 3, 17, 17);
        run("hill-negative-1", HILL, -7, -5, 1, 1);
        var weak = run("finite-steep-weak-9", WEAK, -3, -3, 9, 9);
        run("flat-positive-1", (x, z) -> frozen(100, 98, 0), 4, 6, 1, 1);
        run("infinite-plane-3x7", (x, z) -> {
            double bed = 100 - 6.0 * x - .4 * z;
            return frozen(bed, bed - 2, 0);
        }, -2, 3, 3, 7);
        run("long-headwater-9", (x, z) -> {
            double bed = 1000 - .05 * (x - .23) * (x - .23)
                    - .001 * (z + .37) * (z + .37);
            return frozen(bed, bed - 2, 0);
        }, 2, 100, 9, 9);
        run("strong-control-9", (x, z) -> {
            var f = WEAK.sample(x, z);
            return frozen(f.terrain().bedrockY(), f.rockFloorY(), 1e9);
        }, -3, -3, 9, 9);
        run("exhausted-control-9", (x, z) -> {
            double bed = WEAK.sample(x, z).terrain().bedrockY();
            return frozen(bed, bed, 0);
        }, -3, -3, 9, 9);

        var polls = new AtomicInteger();
        try {
            S2PostRunoffSlabHistory.evolve(WEAK, -3, -3, 9, 9,
                    () -> polls.incrementAndGet() > 200);
            throw new AssertionError("Cancellation ignored");
        } catch (CancellationException expected) {
            System.out.println("cancellation=observed polls=" + polls.get());
        }
        var retry = run("finite-steep-weak-retry", WEAK, -3, -3, 9, 9);
        if (!weak.equals(retry)) throw new AssertionError("Retry differs after cancellation");
        System.out.println("overlap=equal retry=equal cases=10 status=PASS");
    }

    private static S2PostRunoffSlabHistory.Frozen frozen(double bed, double floor, double cohesion) {
        return new S2PostRunoffSlabHistory.Frozen(
                new S2RockfallHistory.Column(bed, .1), floor, cohesion, 1);
    }

    private static S2PostRunoffSlabHistory.Patch run(String name,
            S2PostRunoffSlabHistory.Source source, int x, int z, int width, int depth)
            throws Exception {
        long[] calls = {0};
        Set<Long> coordinates = new HashSet<>();
        var patch = S2PostRunoffSlabHistory.evolve((gx, gz) -> {
            calls[0]++;
            coordinates.add(((long) gx << 32) ^ (gz & 0xffffffffL));
            return source.sample(gx, gz);
        }, x, z, width, depth, () -> false);
        String digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                .digest(patch.toString().getBytes(StandardCharsets.UTF_8)));
        System.out.println(name + " origin=" + x + "," + z + " extent=" + width + "x" + depth
                + " sha256=" + digest + " calls=" + calls[0] + " unique=" + coordinates.size());
        return patch;
    }
}
