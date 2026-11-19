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
        System.out.printf(java.util.Locale.ROOT,"S2_INHERITED_RELIEF_OK checks=%d min=%.3f max=%.3f gradient_xz_ratio=%.5f cross=%.5f%n", checks,min,max,xx/zz,cross/Math.sqrt(xx*zz));
        if (args.length == 1) {
            var lines = new ArrayList<String>(); lines.add("x,z,old_y,new_y");
            for (int z = -2048; z <= 2048; z += 16) for (int x=-2048; x<=2048; x+=16)
                lines.add(x+","+z+","+S2SeededAlpineRegion.sampleHeight(73,x,z)+","+field.elevation(x,z));
            Files.write(Path.of(args[0]),lines);
        }
    }
    private static void equal(double a, double b, String message) { check(Double.doubleToLongBits(a)==Double.doubleToLongBits(b),message); }
    private static void check(boolean ok, String message) { checks++; if(!ok)throw new AssertionError(message); }
}
