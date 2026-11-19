package com.geolab.worldgen.v5;

import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URLClassLoader;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.Callable;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;

/** Bitwise regression against the preserved pre-cache product JAR. */
public final class S2SurfaceCacheEquivalenceTest {
    private static final long SEED = 73;
    private static final long CURRENT_LIMIT_NANOS = 60_000_000_000L;
    private static final AtomicInteger checks = new AtomicInteger();

    private static final int[][] COLUMN_POINTS = {
            {400, 400}, {401, 400}, {415, 415}, {416, 416},
            {-65, -65}, {-64, -64}, {-63, -63}, {-64, -63}
    };

    private static final double[][] RELIEF_POINTS = {
            {400, 400}, {404, 400}, {400, 404}, {404, 404},
            {396, 400}, {400, 396}, {416, 416}, {415, 415},
            {-65, -65}, {-65, 65}, {-64, -64}, {-64, 64},
            {-1, -1}, {-1, 1}, {0, 0}, {0, -0.0},
            {63, 63}, {63, -63}, {64, 64}, {64, -64},
            {400.25, 400.75}, {415.5, 416.5}, {-65.25, -63.75}, {-64.5, -64.25},
            {-1.5, .5}, {63.125, 64.875}, {.25, -.25}, {63.5, -64.5},
            {30_000_000, 30_000_000}, {-30_000_000, -30_000_000},
            {30_000_000, -30_000_000}, {-30_000_000, 30_000_000}
    };

    private S2SurfaceCacheEquivalenceTest() {}

    public static void main(String[] args) throws Exception {
        if (args.length != 1)
            throw new IllegalArgumentException("usage: S2SurfaceCacheEquivalenceTest <pre-cache-.41-product.jar>");
        Path baselineJar = Path.of(args[0]).toAbsolutePath().normalize();
        if (!Files.isRegularFile(baselineJar))
            throw new IllegalArgumentException("Baseline JAR is not a regular file: " + baselineJar);

        List<ColumnBits> expectedColumns;
        try (var baseline = new URLClassLoader(
                new java.net.URL[] {baselineJar.toUri().toURL()}, ClassLoader.getPlatformClassLoader())) {
            Baseline old = new Baseline(baseline);
            compareRelief(old);
            expectedColumns = new ArrayList<>(COLUMN_POINTS.length);
            for (int[] point : COLUMN_POINTS) expectedColumns.add(old.sample(point[0], point[1]));
        }

        coldNineChunkFootprint();

        Deadline deadline = new Deadline();
        S2InheritedRelief inherited = new S2InheritedRelief(SEED);
        S2RockfallHistory rockfall = new S2RockfallHistory(inherited);
        S2RunoffHistory runoff = new S2RunoffHistory(rockfall);
        S2AlpineSnowHistory snow = new S2AlpineSnowHistory(SEED, runoff);
        for (int i = 0; i < COLUMN_POINTS.length; i++) {
            int[] point = COLUMN_POINTS[i];
            equal(expectedColumns.get(i), bits(snow.sample(point[0], point[1], deadline)),
                    "current column at " + point[0] + "," + point[1]);
        }

        parallelSharedSample(snow, expectedColumns, deadline);
        cancellationThenRetry(expectedColumns.get(0), deadline);
        compactPayloads(inherited, rockfall, runoff);
        deadline.requireOpen();

        System.out.println("S2_SURFACE_CACHE_EQUIVALENCE_OK checks=" + checks
                + " relief_points=" + RELIEF_POINTS.length
                + " column_points=" + COLUMN_POINTS.length);
    }

    private static void coldNineChunkFootprint() throws Exception {
        var inherited = new S2InheritedRelief(SEED);
        var snow = new S2AlpineSnowHistory(SEED,
                new S2RunoffHistory(new S2RockfallHistory(inherited)));
        ColumnBits[][] columns = new ColumnBits[48][48];
        Deadline deadline = new Deadline();
        var tasks = new ArrayList<Callable<Void>>(9);
        for (int chunkZ = 0; chunkZ < 3; chunkZ++) for (int chunkX = 0; chunkX < 3; chunkX++) {
            final int baseX = chunkX * 16, baseZ = chunkZ * 16;
            tasks.add(() -> {
                for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                    columns[baseZ + z][baseX + x] = bits(snow.sample(
                            400 + baseX + x, 400 + baseZ + z, deadline));
                return null;
            });
        }
        long started = System.nanoTime();
        try (var executor = Executors.newFixedThreadPool(4)) {
            for (Future<Void> result : executor.invokeAll(tasks)) result.get();
        }
        long elapsed = System.nanoTime() - started;
        deadline.requireOpen();
        var digest = java.security.MessageDigest.getInstance("SHA-256");
        for (int chunkZ = 0; chunkZ < 3; chunkZ++) for (int chunkX = 0; chunkX < 3; chunkX++)
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int worldX = 400 + chunkX * 16 + x, worldZ = 400 + chunkZ * 16 + z;
                ColumnBits column = columns[chunkZ * 16 + z][chunkX * 16 + x];
                if (column == null) throw new AssertionError("cold chunk sample missing");
                putInt(digest, worldX); putInt(digest, worldZ);
                putLong(digest, column.bedrock()); putLong(digest, column.cover()); putLong(digest, column.snow());
            }
        String actual = java.util.HexFormat.of().formatHex(digest.digest());
        String expected = "d56c404b49797cd43ad28f15b1ae6c7a5a1c3cfd34857dae872b89824a26ff39";
        if (!expected.equals(actual)) throw new AssertionError("cold 9-chunk terrain digest changed: " + actual);
        System.out.printf(java.util.Locale.ROOT,
                "S2_PARALLEL_COLD_9_CHUNKS elapsed_ms=%.3f column_sha256=%s%n", elapsed / 1_000_000.0, actual);
    }

    private static void putInt(java.security.MessageDigest digest, int value) {
        digest.update(java.nio.ByteBuffer.allocate(4).putInt(value).array());
    }

    private static void putLong(java.security.MessageDigest digest, long value) {
        digest.update(java.nio.ByteBuffer.allocate(8).putLong(value).array());
    }

    private static void compareRelief(Baseline old) throws Exception {
        S2InheritedRelief current = new S2InheritedRelief(SEED);
        for (double[] point : RELIEF_POINTS) {
            double expected = old.elevation(point[0], point[1]);
            double actual = current.elevation(point[0], point[1]);
            bits(expected, actual, "inherited relief at " + point[0] + "," + point[1]);
        }
    }

    private static void parallelSharedSample(S2AlpineSnowHistory snow, List<ColumnBits> expected,
                                             BooleanSupplier deadline) throws Exception {
        var executor = Executors.newFixedThreadPool(4);
        try {
            List<Future<Void>> futures = new ArrayList<>(COLUMN_POINTS.length);
            for (int i = 0; i < COLUMN_POINTS.length; i++) {
                final int index = i;
                futures.add(executor.submit(() -> {
                    int[] point = COLUMN_POINTS[index];
                    equal(expected.get(index), bits(snow.sample(point[0], point[1], deadline)),
                            "parallel shared column at " + point[0] + "," + point[1]);
                    return null;
                }));
            }
            for (Future<Void> future : futures) future.get();
        } finally {
            executor.shutdownNow();
        }
    }

    private static void cancellationThenRetry(ColumnBits expected, BooleanSupplier deadline) {
        var inherited = new S2InheritedRelief(SEED);
        var snow = new S2AlpineSnowHistory(SEED,
                new S2RunoffHistory(new S2RockfallHistory(inherited)));
        AtomicInteger polls = new AtomicInteger();
        try {
            snow.sample(400, 400, () -> polls.incrementAndGet() > 20);
            throw new AssertionError("current cold sample ignored cancellation");
        } catch (CancellationException expectedCancellation) {
            checks.incrementAndGet();
        }
        equal(expected, bits(snow.sample(400, 400, deadline)), "cancelled build retry");
    }

    private static void compactPayloads(S2InheritedRelief inherited, S2RockfallHistory rockfall,
                                        S2RunoffHistory runoff) throws ReflectiveOperationException {
        compactMap(inherited, "supportTiles");
        compactMap(rockfall, "patches");
        compactMap(runoff, "patches");
    }

    private static void compactMap(Object owner, String fieldName) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField(fieldName);
        field.setAccessible(true);
        Object raw = field.get(owner);
        if (raw instanceof S2BoundedPatchCache<?, ?> cache) raw = cache.cachedValues();
        if (!(raw instanceof Map<?, ?> map) || map.isEmpty())
            if (!(raw instanceof List<?> list) || list.isEmpty())
                throw new AssertionError(owner.getClass().getSimpleName() + "." + fieldName + " was not populated");
        Iterable<?> values = raw instanceof Map<?, ?> map ? map.values() : (List<?>) raw;
        for (Object value : values) {
            if (value instanceof double[]) continue;
            if (value == null || value.getClass().isRecord())
                throw new AssertionError("cache retained a full record payload: " + value);
            for (Field payload : value.getClass().getDeclaredFields()) {
                if (Modifier.isStatic(payload.getModifiers()) || payload.isSynthetic()) continue;
                Class<?> type = payload.getType();
                if (!type.isPrimitive() && type != double[].class)
                    throw new AssertionError("cache payload retains " + type.getTypeName()
                            + " in " + value.getClass().getName());
            }
        }
        checks.incrementAndGet();
    }

    private static ColumnBits bits(S2AlpineSnowHistory.Column column) {
        return new ColumnBits(raw(column.terrain().bedrockY()), raw(column.terrain().coverMetres()),
                raw(column.snowWaterDepth()));
    }

    private static void bits(double expected, double actual, String context) {
        checks.incrementAndGet();
        if (raw(expected) != raw(actual))
            throw new AssertionError(context + " baseline=" + Double.toHexString(expected)
                    + " current=" + Double.toHexString(actual));
    }

    private static void equal(ColumnBits expected, ColumnBits actual, String context) {
        checks.incrementAndGet();
        if (!expected.equals(actual))
            throw new AssertionError(context + " baseline=" + expected.describe()
                    + " current=" + actual.describe());
    }

    private static long raw(double value) {
        return Double.doubleToRawLongBits(value);
    }

    private record ColumnBits(long bedrock, long cover, long snow) {
        private String describe() {
            return "[bedrock=" + Double.toHexString(Double.longBitsToDouble(bedrock))
                    + ", cover=" + Double.toHexString(Double.longBitsToDouble(cover))
                    + ", snow=" + Double.toHexString(Double.longBitsToDouble(snow)) + "]";
        }
    }

    private static final class Deadline implements BooleanSupplier {
        private final long started = System.nanoTime();

        @Override public boolean getAsBoolean() {
            return System.nanoTime() - started >= CURRENT_LIMIT_NANOS;
        }

        private void requireOpen() {
            if (getAsBoolean()) throw new AssertionError("current implementation exceeded the 60 second deadline");
        }
    }

    private static final class Baseline {
        private static final String ROOT = "com.geolab.worldgen.v5.";
        private final Object relief;
        private final Object snow;
        private final Method elevation;
        private final Method sample;
        private final Method terrain;
        private final Method bedrock;
        private final Method cover;
        private final Method snowWater;

        private Baseline(ClassLoader loader) throws ReflectiveOperationException {
            Class<?> reliefType = own(loader, "S2InheritedRelief");
            Class<?> rockfallType = own(loader, "S2RockfallHistory");
            Class<?> runoffType = own(loader, "S2RunoffHistory");
            Class<?> snowType = own(loader, "S2AlpineSnowHistory");
            relief = reliefType.getConstructor(long.class).newInstance(SEED);
            Object rockfall = rockfallType.getConstructor(reliefType).newInstance(relief);
            Object runoff = runoffType.getConstructor(rockfallType).newInstance(rockfall);
            snow = snowType.getConstructor(long.class, runoffType).newInstance(SEED, runoff);
            elevation = reliefType.getMethod("elevation", double.class, double.class);
            sample = snowType.getMethod("sample", int.class, int.class);
            Class<?> snowColumn = own(loader, "S2AlpineSnowHistory$Column");
            Class<?> terrainColumn = own(loader, "S2RockfallHistory$Column");
            terrain = snowColumn.getMethod("terrain");
            snowWater = snowColumn.getMethod("snowWaterDepth");
            bedrock = terrainColumn.getMethod("bedrockY");
            cover = terrainColumn.getMethod("coverMetres");
        }

        private double elevation(double x, double z) throws Exception {
            return (double) invoke(elevation, relief, x, z);
        }

        private ColumnBits sample(int x, int z) throws Exception {
            Object column = invoke(sample, snow, x, z);
            Object ground = invoke(terrain, column);
            return new ColumnBits(raw((double) invoke(bedrock, ground)), raw((double) invoke(cover, ground)),
                    raw((double) invoke(snowWater, column)));
        }

        private static Class<?> own(ClassLoader loader, String suffix) throws ClassNotFoundException {
            Class<?> type = loader.loadClass(ROOT + suffix);
            if (type.getClassLoader() != loader)
                throw new IllegalStateException("Baseline class escaped isolated JAR loader: " + type.getName());
            return type;
        }

        private static Object invoke(Method method, Object receiver, Object... arguments) throws Exception {
            try {
                return method.invoke(receiver, arguments);
            } catch (InvocationTargetException failure) {
                Throwable cause = failure.getCause();
                if (cause instanceof Exception exception) throw exception;
                if (cause instanceof Error error) throw error;
                throw new AssertionError(cause);
            }
        }
    }
}
