package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Collections;
import java.util.concurrent.Executors;
import java.util.concurrent.CancellationException;
import java.util.concurrent.atomic.AtomicBoolean;

/** Dependency-free deterministic S2 slice checks. */
public final class S2SeededAlpineRegionTest {
    public static void main(String[] args) throws Exception {
        check(S2SeededAlpineRegion.regionAt(-1, -1).equals(new S2SeededAlpineRegion.RegionKey(-1, -1)), "negative mapping");
        check(S2SeededAlpineRegion.regionAt(255, 255).equals(new S2SeededAlpineRegion.RegionKey(0, 0)), "positive half-open upper edge");
        check(S2SeededAlpineRegion.regionAt(256, 256).equals(new S2SeededAlpineRegion.RegionKey(1, 1)), "positive adjacent region");
        check(S2SeededAlpineRegion.regionAt(-256, -256).equals(new S2SeededAlpineRegion.RegionKey(-1, -1)), "negative adjacent region");
        var a = S2SeededAlpineRegion.prepare(73, new S2SeededAlpineRegion.RegionKey(0, 0));
        var east = S2SeededAlpineRegion.prepare(73, new S2SeededAlpineRegion.RegionKey(1, 0));
        var south = S2SeededAlpineRegion.prepare(73, new S2SeededAlpineRegion.RegionKey(0, 1));
        check(java.util.Arrays.equals(a.boundary().east(), east.boundary().west()), "east boundary mismatch");
        check(java.util.Arrays.equals(a.boundary().south(), south.boundary().north()), "south boundary mismatch");
        long originalEdge = a.boundary().east()[0];
        long[] mutableCopy = a.boundary().east();
        mutableCopy[0] ^= 1L;
        check(a.boundary().east()[0] == originalEdge, "boundary snapshot leaked mutable array");
        check(a.skeleton().peakElevation() == S2SeededAlpineRegion.sampleHeight(73, a.skeleton().peakX(), a.skeleton().peakZ()), "invented peak");
        check(a.skeleton().valleyElevation() == S2SeededAlpineRegion.sampleHeight(73, a.skeleton().valleyX(), a.skeleton().valleyZ()), "invented valley");
        for (int z = 0; z < 256; z += 8) for (int x = 0; x < 256; x += 8) {
            int h = S2SeededAlpineRegion.sampleHeight(73, x, z);
            check(h <= a.skeleton().peakElevation() && h >= a.skeleton().valleyElevation(), "survey extrema mismatch");
        }
        check(a.skeleton().peakRelief() == a.skeleton().peakElevation() - a.skeleton().valleyElevation(), "peak relief mismatch");
        check(a.skeleton().ridgeRelief() == a.skeleton().ridgeElevation() - a.skeleton().valleyElevation(), "ridge relief mismatch");
        check(S2SeededAlpineRegion.sampleHeight(73, 31, 47) == S2SeededAlpineRegion.sampleHeight(73, 31, 47), "sample not deterministic");
        check(S2SeededAlpineRegion.sampleHeight(73, 256, 37) == S2SeededAlpineRegion.sampleHeight(73, 256, 37), "east edge sample changed");
        check(Math.abs(S2SeededAlpineRegion.sampleHeight(73, 255, 37) - S2SeededAlpineRegion.sampleHeight(73, 256, 37)) < 40, "edge discontinuity");
        check(Math.abs(S2SeededAlpineRegion.sampleHeight(73, 70, 70) - S2SeededAlpineRegion.sampleHeight(73, 90, 90)) > 5, "relief lacks visible variation");
        var cancelled = new AtomicBoolean(true);
        try { S2SeededAlpineRegion.prepare(73, a.region(), cancelled::get); throw new AssertionError("cancellation ignored"); }
        catch (CancellationException expected) { }
        check(a.fingerprint().equals(S2SeededAlpineRegion.prepare(73, a.region()).fingerprint()), "cancelled retry changed baseline");
        var keys = new ArrayList<S2SeededAlpineRegion.RegionKey>();
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) keys.add(new S2SeededAlpineRegion.RegionKey(x, z));
        var baseline = new java.util.HashMap<S2SeededAlpineRegion.RegionKey, String>();
        for (var k : keys) baseline.put(k, S2SeededAlpineRegion.fingerprint(S2SeededAlpineRegion.prepare(73, k)));
        Collections.shuffle(keys, new java.util.Random(9));
        for (var k : keys) check(baseline.get(k).equals(S2SeededAlpineRegion.fingerprint(S2SeededAlpineRegion.prepare(73, k))), "order changed");
        try (var pool = Executors.newFixedThreadPool(8)) {
            var futures = keys.stream().map(k -> pool.submit(() -> S2SeededAlpineRegion.prepare(73, k).fingerprint())).toList();
            for (var f : futures) check(baseline.containsValue(f.get()), "concurrent fingerprint mismatch");
        }
        check(!a.fingerprint().equals(S2SeededAlpineRegion.prepare(74, a.region()).fingerprint()), "seed ignored");
        System.out.println("S2_SEEDED_ALPINE_REGION_OK");
    }
    private static void check(boolean ok, String message) { if (!ok) throw new AssertionError(message); }
}
