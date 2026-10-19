package com.geolab.worldgen.height.lighting;

import java.util.Random;

/** Independent exhaustive predicate oracle; no game, registries or world writes. */
public final class ScientificSkySourceEventsTest {
    private static long checks;

    public static void main(String[] args) {
        for (int min : new int[] {-2048, 0, 4096, 6128}) {
            int[] values = {Integer.MIN_VALUE, min - 1, min, min + 1,
                    min + 7, min + 15, min + 16, Integer.MAX_VALUE};
            for (int low : values) for (int n : values) for (int s : values)
                for (int w : values) for (int e : values) verify(min, low, n, s, w, e);
            Random random = new Random(0x534b59534f555243L + min);
            for (int i = 0; i < 50_000; i++) verify(min,
                    random.nextInt(66) + min - 33, random.nextInt(66) + min - 33,
                    random.nextInt(66) + min - 33, random.nextInt(66) + min - 33,
                    random.nextInt(66) + min - 33);
        }
        System.out.println("SCIENTIFIC_SKY_SOURCE_INTERVAL_OK checks=" + checks
                + " exhaustive_cases=131072 random_cases=200000 extrema=true actual_world=false");
    }

    private static void verify(int min, int low, int n, int s, int w, int e) {
        int max = min + 15;
        int first = ScientificSkyLightPipeline.firstSourceEventY(min, max, low,
                Math.max(Math.max(n, s), Math.max(w, e)));
        for (int y = max; y >= min; y--) {
            boolean expected = y >= low && (y == low || y < n || y < s || y < w || y < e);
            boolean actual = y >= Math.max(min, low) && y <= first;
            checks++;
            if (actual != expected) throw new AssertionError("Interval mismatch at y=" + y
                    + " low=" + low + " neighbors=" + n + "," + s + "," + w + "," + e);
        }
    }
}
