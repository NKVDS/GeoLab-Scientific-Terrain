package com.geolab.worldgen.v5;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.Executors;

/** Real field checks; optional CSV exports the same surface called by the chunk generator. */
public final class S2InheritedReliefTest {
    private static int checks;
    public static void main(String[] args) throws Exception {
        S2InheritedRelief field = new S2InheritedRelief(73);
        var positions = new ArrayList<int[]>();
        Random random = new Random(457);
        for (int i = 0; i < 1200; i++) positions.add(new int[]{random.nextInt(16000)-8000, random.nextInt(16000)-8000});
        double[] expected = positions.stream().mapToDouble(p -> field.elevation(p[0], p[1])).toArray();
        var order = new ArrayList<Integer>();
        for (int i = 0; i < positions.size(); i++) order.add(i);
        Collections.shuffle(order, random);
        // Fresh sampler, eviction, reordered requests and per-batch recreation cannot affect terrain.
        var second = new S2InheritedRelief(73);
        for (int i : order) {
            int[] p = positions.get(i);
            equal(expected[i], second.elevation(p[0], p[1]), "order/cache");
        }
        for (int batch : new int[]{16, 97, 256, 513}) {
            for (int start = 0; start < positions.size(); start += batch) {
                var sampler = new S2InheritedRelief(73);
                for (int i = start; i < Math.min(start + batch, positions.size()); i++) {
                    int[] p = positions.get(i);
                    equal(expected[i], sampler.elevation(p[0], p[1]), "batch partition");
                }
            }
        }
        try (var pool = Executors.newFixedThreadPool(4)) {
            var tasks = order.stream().map(i -> pool.submit(() -> {
                var p = positions.get(i);
                return field.elevation(p[0], p[1]);
            })).toList();
            for (int i = 0; i < order.size(); i++) equal(expected[order.get(i)], tasks.get(i).get(), "concurrency");
        }
        for (int scale : new int[]{16, 32, 90, 256, 270, 720}) {
            for (int i = -12; i <= 12; i++) {
                double x = (double) i * scale, z = 113.712 + i * 71;
                double a = field.elevation(x - 1e-4, z), b = field.elevation(x, z), c = field.elevation(x + 1e-4, z);
                check(Math.abs(a - c) < .01, "enumeration seam");
                check(Math.abs((c-b)-(b-a)) < 1e-6, "slope seam");
                a = field.elevation(z, x-1e-4); b = field.elevation(z,x); c = field.elevation(z,x+1e-4);
                check(Math.abs(a - c) < .01 && Math.abs((c-b)-(b-a)) < 1e-6, "z seam");
            }
        }
        int seedDifferences = 0;
        for (int[] p : positions) if (new S2InheritedRelief(Long.MIN_VALUE + 73).surfaceY(p[0],p[1]) != field.surfaceY(p[0],p[1])) seedDifferences++;
        check(seedDifferences > 1100, "high seed bits ignored");
        double xx = 0, zz = 0, cross = 0, min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (long seed : new long[]{0, 1, -1, 73, 74, 981, Long.MIN_VALUE, Long.MAX_VALUE}) {
            var f = new S2InheritedRelief(seed);
            for (int i = 0; i < 512; i++) {
                int x = random.nextInt(50000)-25000, z = random.nextInt(50000)-25000;
                double h = f.elevation(x,z), dx = f.elevation(x+1,z)-h, dz=f.elevation(x,z+1)-h;
                min = Math.min(min,h); max = Math.max(max,h);
                check(h >= -1500 && h <= 4000, "height envelope/clipping");
                xx += dx*dx; zz += dz*dz; cross += dx*dz;
            }
        }
        check(xx/zz > .65 && xx/zz < 1.55, "ensemble axis bias");
        check(Math.abs(cross / Math.sqrt(xx*zz)) < .2, "ensemble diagonal bias");
        check(max-min > 1500, "missing broad relief");
        for (int x : new int[]{-30_000_000, 30_000_000}) for (int z : new int[]{-30_000_000, 30_000_000})
            check(Double.isFinite(field.elevation(x,z)), "world edge");
        for (double bad : new double[]{Double.NaN, Double.POSITIVE_INFINITY, 30_000_001}) {
            try { field.elevation(bad, 0); throw new AssertionError("invalid coordinate accepted"); }
            catch (IllegalArgumentException expectedError) { checks++; }
        }
        verifyRidgedSampling(S2InheritedRelief.HostRelief.LOCAL_RIDGES);
        verifyRidgedSampling(S2InheritedRelief.HostRelief.RANGE_RIDGES);
        verifyRidgedSampling(S2InheritedRelief.HostRelief.RESOLVED_RIDGES);
        verifyRidgedSampling(S2InheritedRelief.HostRelief.INTERSECTING_RIDGES);
        verifyRidgedSampling(S2InheritedRelief.HostRelief.AFFINE_RIDGES);
        verifyAffineElevation();
        verifyCrestResolution();
        System.out.printf(java.util.Locale.ROOT,"S2_INHERITED_RELIEF_OK checks=%d min=%.3f max=%.3f gradient_xz_ratio=%.5f cross=%.5f%n", checks,min,max,xx/zz,cross/Math.sqrt(xx*zz));
        if (args.length == 1) {
            var lines = new ArrayList<String>(); lines.add("x,z,old_y,new_y");
            for (int z = -2048; z <= 2048; z += 16) for (int x=-2048; x<=2048; x+=16)
                lines.add(x+","+z+","+S2SeededAlpineRegion.sampleHeight(73,x,z)+","+field.elevation(x,z));
            Files.write(Path.of(args[0]),lines);
        }
    }
    private static void verifyRidgedSampling(S2InheritedRelief.HostRelief hostRelief) {
        for (String skeleton : List.of("DEEPLY_INCISED_RANGE", "ELEVATED_ALPINE_PLATEAU", "FAULT_BLOCK_ESCARPMENT")) {
            var ridged = new S2InheritedRelief(73, 976, 3576, skeleton, hostRelief);
            var archived = new S2InheritedRelief(73, 976, 3576, skeleton, true);
            var explicitArchived = new S2InheritedRelief(73, 976, 3576, skeleton, true, false);
            for (int[] chunk : new int[][]{{-2, -1}, {-1, 0}, {0, -1}, {3, 46}}) {
                double[] columns = new double[256];
                ridged.fillChunkInitial1m(chunk[0], chunk[1], columns);
                for (int z = 0; z < 16; z++) {
                    for (int x = 0; x < 16; x++) {
                        int wx = chunk[0] * 16 + x, wz = chunk[1] * 16 + z;
                        equal(columns[z * 16 + x], ridged.spectralSplitElevation1m(wx, wz), "ridged chunk/point");
                        equal(archived.spectralSplitElevation1m(wx, wz),
                                explicitArchived.spectralSplitElevation1m(wx, wz), "archived constructor");
                        equal(archived.dimensionlessNoise(wx, wz), ridged.dimensionlessNoise(wx, wz),
                                "ridge mode changed dimensionless forcing");
                    }
                }
            }
            for (int[] origin : new int[][]{{-28, -20}, {4, -12}}) {
                int side = 9;
                double[] window = new double[side * side];
                ridged.fillWindow4m(origin[0], origin[1], side, window);
                for (int z = 0; z < side; z++) {
                    for (int x = 0; x < side; x++) {
                        int wx = (origin[0] + x) * 4, wz = (origin[1] + z) * 4;
                        equal(window[z * side + x], ridged.spectralSplitElevation1m(wx, wz), "ridged 4m/point");
                    }
                }
                ridged.fillProcessWindow(origin[0] * 4, origin[1] * 4, 24, side, window, () -> {});
                for (int z = 0; z < side; z++) {
                    for (int x = 0; x < side; x++) {
                        equal(window[z * side + x], ridged.spectralSplitElevation1m(
                                origin[0] * 4 + x * 24, origin[1] * 4 + z * 24), "ridged process/point");
                    }
                }
            }
        }
    }

    private static void verifyCrestResolution() {
        var coarse = new S2InheritedRelief(73, 976, 3576, "DEEPLY_INCISED_RANGE",
                S2InheritedRelief.HostRelief.RANGE_RIDGES);
        var resolved = new S2InheritedRelief(73, 976, 3576, "DEEPLY_INCISED_RANGE",
                S2InheritedRelief.HostRelief.RESOLVED_RIDGES);
        double coarseError = 0, resolvedError = 0, coarseMax = 0, resolvedMax = 0;
        int samples = 0;
        for (int z = -512; z <= 512; z += 13) for (int x = -512; x <= 512; x += 13) {
            double exact = resolved.elevation(x, z);
            equal(exact, coarse.elevation(x, z), "ridge sampling changed the underlying field");
            double oldError = Math.abs(coarse.spectralSplitElevation1m(x, z) - exact);
            double newError = Math.abs(resolved.spectralSplitElevation1m(x, z) - exact);
            coarseError += oldError;
            resolvedError += newError;
            coarseMax = Math.max(coarseMax, oldError);
            resolvedMax = Math.max(resolvedMax, newError);
            samples++;
        }
        check(resolvedError < coarseError * .5 && resolvedMax < coarseMax * .5,
                "4m inherited ridge sampling must reduce crest reconstruction error");
        System.out.printf(java.util.Locale.ROOT,
                "INHERITED_CREST_RESOLUTION_OK samples=%d mean_error_m=%.5f->%.5f max_error_m=%.5f->%.5f%n",
                samples, coarseError / samples, resolvedError / samples, coarseMax, resolvedMax);
    }

    private static void verifyAffineElevation() {
        Random random = new Random(761);
        double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY;
        for (String skeleton : List.of("DEEPLY_INCISED_RANGE", "ELEVATED_ALPINE_PLATEAU", "FAULT_BLOCK_ESCARPMENT")) {
            for (long seed : new long[]{1, 2, 73, 74, Long.MIN_VALUE, Long.MAX_VALUE}) {
                var low = new S2InheritedRelief(seed, -624, 1576, skeleton, S2InheritedRelief.HostRelief.AFFINE_RIDGES);
                var high = new S2InheritedRelief(seed, 1800, 4000, skeleton, S2InheritedRelief.HostRelief.AFFINE_RIDGES);
                for (int i = 0; i < 256; i++) {
                    int x = random.nextInt(59_999_969) - 29_999_984;
                    int z = random.nextInt(59_999_969) - 29_999_984;
                    double a = low.spectralSplitElevation1m(x, z), b = high.spectralSplitElevation1m(x, z);
                    min = Math.min(min, b);
                    max = Math.max(max, b);
                    check(a >= -624 && a <= 1576 && b >= 1800 && b <= 4000, "affine inherited bounds");
                    check(Math.abs(b - a - 2424) < 1e-9, "affine elevation translation");
                    double da = low.spectralSplitElevation1m(x + 1, z) - a;
                    double db = high.spectralSplitElevation1m(x + 1, z) - b;
                    check(Math.abs(da - db) < 1e-9, "high altitude must preserve inherited slope");
                }
            }
        }
        check(max - min > 1000, "bounded inheritance lost broad relief");
        System.out.printf(java.util.Locale.ROOT,
                "AFFINE_INHERITED_ELEVATION_OK profiles=36 translated_points=4608 range_y=%.3f..%.3f%n", min, max);
    }

    private static void equal(double a, double b, String message) { check(Double.doubleToLongBits(a)==Double.doubleToLongBits(b),message); }
    private static void check(boolean ok, String message) { checks++; if(!ok)throw new AssertionError(message); }
}
