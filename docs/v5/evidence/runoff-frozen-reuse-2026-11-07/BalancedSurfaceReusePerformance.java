package com.geolab.worldgen.v5;

import java.net.URLClassLoader;
import java.nio.file.Path;

/** Isolated old/new classes in one JVM; alternate order after warming each version. */
public final class BalancedSurfaceReusePerformance {
    public static void main(String[] args) throws Exception {
        if (args.length != 2) throw new IllegalArgumentException("Expected baseline and optimized class directories");
        System.out.println("java=" + System.getProperty("java.version") + " max_heap_bytes=" + Runtime.getRuntime().maxMemory());
        try (var before = new URLClassLoader(new java.net.URL[]{Path.of(args[0]).toUri().toURL()},
                ClassLoader.getPlatformClassLoader());
             var after = new URLClassLoader(new java.net.URL[]{Path.of(args[1]).toUri().toURL()},
                ClassLoader.getPlatformClassLoader())) {
            String name = "com.geolab.worldgen.v5.SurfaceReusePerformance";
            var oldRun = before.loadClass(name).getMethod("surface", String.class);
            var newRun = after.loadClass(name).getMethod("surface", String.class);
            oldRun.invoke(null, "before_warmup_excluded");
            newRun.invoke(null, "after_warmup_excluded");
            long old1 = (Long) oldRun.invoke(null, "before_measured_1");
            long new1 = (Long) newRun.invoke(null, "after_measured_1");
            long new2 = (Long) newRun.invoke(null, "after_measured_2");
            long old2 = (Long) oldRun.invoke(null, "before_measured_2");
            double oldMean = (old1 + old2) / 2e6, newMean = (new1 + new2) / 2e6;
            System.out.println("before_mean_ms=" + oldMean + " after_mean_ms=" + newMean
                    + " relative_change_percent=" + (newMean / oldMean - 1) * 100);
        }
    }
}
