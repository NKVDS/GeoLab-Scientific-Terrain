package com.geolab.worldgen.v5;

import java.lang.reflect.Field;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Bounded diagnostic timing probe. This is deliberately not a pass/fail performance test. */
public final class S2GenerationCostProbe {
    private static final long SEED = 73;
    private static final int DEFAULT_SIDE = 3, DEFAULT_BASE_CHUNK = 25, DEFAULT_CACHE_LIMIT = 16;
    private static final int MAX_SIDE = 4, MAX_COLUMNS = 4096, MAX_CACHE_LIMIT = 256;
    private static final long TIME_LIMIT_NANOS = 60_000_000_000L;

    private S2GenerationCostProbe() {}

    public static void main(String[] args) throws Exception {
        if (args.length < 1 || args.length > 4)
            throw usage("Expected 1 to 4 arguments");
        String mode = args[0];
        if (!mode.equals("v7") && !mode.equals("v8") && !mode.equals("snow-flat"))
            throw usage("Unknown mode: " + mode);
        int side = argument(args, 1, DEFAULT_SIDE, "sideChunks");
        int baseChunk = argument(args, 2, DEFAULT_BASE_CHUNK, "baseChunk");
        int cacheLimit = argument(args, 3, DEFAULT_CACHE_LIMIT, "cacheLimit");
        if (side < 1 || side > MAX_SIDE) throw usage("sideChunks must be in [1, " + MAX_SIDE + "]");
        if (cacheLimit < 0 || cacheLimit > MAX_CACHE_LIMIT)
            throw usage("cacheLimit must be in [0, " + MAX_CACHE_LIMIT + "]");
        int chunks = Math.multiplyExact(side, side);
        int columns = Math.multiplyExact(chunks, 16 * 16);
        if (columns > MAX_COLUMNS) throw usage("columns per pass exceed " + MAX_COLUMNS);
        validateWorldRange(baseChunk, side);

        var probes = new ArrayList<CacheProbe>();
        ColumnSampler sampler;
        if (mode.equals("snow-flat")) {
            S2AlpineSnowHistory snow = new S2AlpineSnowHistory(SEED,
                    (x, z, cancelled) -> new S2RockfallHistory.Column(128, 0));
            if (cacheLimit != 0) probes.add(instrument("snow", snow, cacheLimit));
            sampler = (x, z, cancelled, digest) -> hash(digest, x, z, snow.sample(x, z, cancelled));
        } else {
            var inherited = new S2InheritedRelief(SEED);
            var rockfall = new S2RockfallHistory(inherited);
            var runoff = new S2RunoffHistory(rockfall);
            if (cacheLimit != 0) {
                probes.add(instrument("rockfall", rockfall, cacheLimit));
                probes.add(instrument("runoff", runoff, cacheLimit));
            }
            if (mode.equals("v7")) {
                sampler = (x, z, cancelled, digest) -> hash(digest, x, z, runoff.sample(x, z, cancelled));
            } else {
                var snow = new S2AlpineSnowHistory(SEED, runoff);
                if (cacheLimit != 0) probes.add(instrument("snow", snow, cacheLimit));
                sampler = (x, z, cancelled, digest) -> hash(digest, x, z, snow.sample(x, z, cancelled));
            }
        }

        System.out.printf(Locale.ROOT,
                "S2_GENERATION_COST_PROBE mode=%s seed=%d side_chunks=%d chunks=%d columns_per_pass=%d base_chunk_xz=%d cache_capacity=%d%n",
                mode, SEED, side, chunks, columns, baseChunk, cacheLimit);
        if (cacheLimit == 0)
            System.out.println("CAVEAT production caches are untouched and cache counters are omitted");
        else
            System.out.println("CAVEAT test-only reflection replaces fresh patch maps; owner synchronized methods still own all cache access");
        System.out.println("CAVEAT inherited cells are intentionally uncounted; elapsed time includes traversal and SHA-256, plus JVM/GC noise");
        System.out.println("CAVEAT cache_capacity values other than 0 or 16 are diagnostic counterfactuals");

        var deadline = new Deadline();
        Pass cold = run("cold", sampler, probes, side, baseChunk, chunks, deadline);
        Pass warm = run("warm", sampler, probes, side, baseChunk, chunks, deadline);
        if (!cold.sha256().equals(warm.sha256()))
            throw new AssertionError("Warm repeat changed deterministic column SHA: cold="
                    + cold.sha256() + " warm=" + warm.sha256());
        System.out.println("REPEAT_SHA_MATCH true");
    }

    private static Pass run(String phase, ColumnSampler sampler, List<CacheProbe> probes,
                            int side, int baseChunk, int chunks, BooleanSupplier cancelled) throws Exception {
        List<Counts> before = probes.stream().map(CacheProbe::counts).toList();
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long started = System.nanoTime();
        for (int chunkZ = 0; chunkZ < side; chunkZ++) {
            for (int chunkX = 0; chunkX < side; chunkX++) {
                int originX = Math.toIntExact(((long) baseChunk + chunkX) * 16);
                int originZ = Math.toIntExact(((long) baseChunk + chunkZ) * 16);
                for (int localZ = 0; localZ < 16; localZ++) {
                    for (int localX = 0; localX < 16; localX++) {
                        sampler.sample(originX + localX, originZ + localZ, cancelled, digest);
                    }
                }
            }
        }
        cancelled.getAsBoolean();
        long elapsed = System.nanoTime() - started;
        String sha = HexFormat.of().formatHex(digest.digest());
        System.out.printf(Locale.ROOT,
                "PASS phase=%s elapsed_total_ms=%.3f elapsed_per_chunk_ms=%.3f column_sha256=%s%n",
                phase, elapsed / 1_000_000.0, elapsed / 1_000_000.0 / chunks, sha);
        for (int i = 0; i < probes.size(); i++) {
            CacheProbe probe = probes.get(i);
            Counts after = probe.counts();
            Counts delta = after.minus(before.get(i));
            System.out.printf(Locale.ROOT,
                    "CACHE phase=%s name=%s capacity=%d hit=%d miss=%d build=%d eviction=%d size=%d%n",
                    phase, probe.name(), probe.map().limit, delta.hits(), delta.misses(), delta.builds(),
                    delta.evictions(), after.size());
        }
        return new Pass(elapsed, sha);
    }

    private static CacheProbe instrument(String name, Object owner, int limit) throws ReflectiveOperationException {
        Field field = owner.getClass().getDeclaredField("patches");
        field.setAccessible(true);
        Object previous = field.get(owner);
        if (!(previous instanceof Map<?, ?> map) || !map.isEmpty())
            throw new IllegalStateException("Expected a fresh patches map on " + owner.getClass().getName());
        var replacement = new CountingMap<Object, Object>(limit);
        field.set(owner, replacement);
        if (field.get(owner) != replacement)
            throw new IllegalStateException("Patch cache substitution did not persist on " + owner.getClass().getName());
        return new CacheProbe(name, replacement);
    }

    private static void hash(MessageDigest digest, int x, int z, S2RockfallHistory.Column column) {
        putInt(digest, x);
        putInt(digest, z);
        putLong(digest, Double.doubleToLongBits(column.bedrockY()));
        putLong(digest, Double.doubleToLongBits(column.coverMetres()));
    }

    private static void hash(MessageDigest digest, int x, int z, S2AlpineSnowHistory.Column column) {
        hash(digest, x, z, column.terrain());
        putLong(digest, Double.doubleToLongBits(column.snowWaterDepth()));
    }

    private static void putInt(MessageDigest digest, int value) {
        for (int shift = 24; shift >= 0; shift -= 8) digest.update((byte) (value >>> shift));
    }

    private static void putLong(MessageDigest digest, long value) {
        for (int shift = 56; shift >= 0; shift -= 8) digest.update((byte) (value >>> shift));
    }

    private static int argument(String[] args, int index, int fallback, String name) {
        if (args.length <= index) return fallback;
        try {
            return Integer.parseInt(args[index]);
        } catch (NumberFormatException exception) {
            throw usage(name + " must be a decimal integer");
        }
    }

    private static void validateWorldRange(int baseChunk, int side) {
        long first = (long) baseChunk * 16;
        long last = ((long) baseChunk + side) * 16 - 1;
        if (first < -30_000_000 || last > 30_000_000)
            throw usage("Requested chunks leave the playable world domain");
    }

    private static IllegalArgumentException usage(String problem) {
        return new IllegalArgumentException(problem
                + "; usage: S2GenerationCostProbe <v7|v8|snow-flat> [sideChunks=3] [baseChunk=25] [cacheLimit=16]");
    }

    @FunctionalInterface
    private interface ColumnSampler {
        void sample(int x, int z, BooleanSupplier cancelled, MessageDigest digest);
    }

    private static final class Deadline implements BooleanSupplier {
        private final long started = System.nanoTime();

        @Override public boolean getAsBoolean() {
            if (System.nanoTime() - started >= TIME_LIMIT_NANOS)
                throw new CancellationException("S2 cost probe exceeded its 60 second total deadline");
            return false;
        }
    }

    private static final class CountingMap<K, V> extends LinkedHashMap<K, V> {
        private final int limit;
        private long hits, misses, builds, evictions;

        private CountingMap(int limit) {
            super(16, .75f, true);
            this.limit = limit;
        }

        @Override public V get(Object key) {
            V value = super.get(key);
            if (value == null) misses++;
            else hits++;
            return value;
        }

        @Override public V put(K key, V value) {
            builds++;
            return super.put(key, value);
        }

        @Override protected boolean removeEldestEntry(Map.Entry<K, V> eldest) {
            boolean remove = size() > limit;
            if (remove) evictions++;
            return remove;
        }

        private Counts counts() {
            return new Counts(hits, misses, builds, evictions, size());
        }
    }

    private record CacheProbe(String name, CountingMap<Object, Object> map) {
        Counts counts() { return map.counts(); }
    }

    private record Counts(long hits, long misses, long builds, long evictions, int size) {
        Counts minus(Counts other) {
            return new Counts(hits - other.hits, misses - other.misses, builds - other.builds,
                    evictions - other.evictions, size);
        }
    }

    private record Pass(long elapsedNanos, String sha256) {}
}
