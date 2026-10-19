package com.geolab.worldgen.metre;

import java.util.Arrays;
import java.util.Objects;

/** Private pure-field reuse; this scope is neither a survey nor write authority. */
public final class PlanningIntegerFieldMemo {
    public static final long DOMAIN_BYTES = 24L * 1024 * 1024;
    public static final long GLOBAL_BYTES = 96L * 1024 * 1024;
    static final long SCOPE_BYTES = 4096;
    // Conservative weights include headers/alignment, not only array payloads.
    static final long TILE_BYTES = 4096;
    static final long DENSE_FIELD_BYTES = 64L * 64 * Long.BYTES + 64;
    static final long PERMEABILITY_TILE_BYTES = 2 * DENSE_FIELD_BYTES + 1024;
    private static final int TILE_SIDE = 64;
    private static final int FIELDS = 13;
    private static final ThreadLocal<Scope> CURRENT = new ThreadLocal<>();
    private static final Budget GLOBAL = new Budget(GLOBAL_BYTES);

    private PlanningIntegerFieldMemo() {}

    /** Exact reuse is on by default; the legacy property remains a diagnostic override. */
    public static boolean enabled() {
        return Boolean.parseBoolean(System.getProperty("geolab.experimentalPlanningIntegerMemo", "true"));
    }

    /** Diagnostic only: same-JAR cold trials did not establish an end-to-end benefit. */
    public static boolean exposureEnabled() {
        return Boolean.parseBoolean(System.getProperty("geolab.planningExposureMemo", "false"));
    }

    public static boolean riverEnabled() {
        return enabled() && Boolean.parseBoolean(System.getProperty("geolab.planningRiverMemo", "false"));
    }

    public static boolean uncachedHeightProjectionEnabled() {
        return Boolean.parseBoolean(System.getProperty("geolab.uncachedHeightProjection", "false"));
    }

    public static boolean permeabilityEnabled() {
        return enabled() && Boolean.parseBoolean(System.getProperty("geolab.planningPermeabilityMemo", "false"));
    }

    public record Statistics(long attempts, long hits, long misses, long foreign,
            long nonInteger, long outside, long byteLimit, long uncached,
            long tiles, long retainedBytes, long peakRetainedBytes, boolean closed,
            long climateHits, long climateFallbacks, long exposureHits, long exposureMisses,
            long exposureFallbacks, long heightHits, long permeabilityHits, long permeabilityMisses,
            long permeabilityFallbacks) {}

    public static Scope open(MetreRegionalEnvironment environment, StagedMetrePatch.Bounds bounds) {
        return open(environment, bounds, DOMAIN_BYTES, GLOBAL);
    }

    static Scope open(MetreRegionalEnvironment environment, StagedMetrePatch.Bounds bounds,
            long maximumBytes, Budget budget) {
        Objects.requireNonNull(environment); Objects.requireNonNull(bounds); Objects.requireNonNull(budget);
        if (!environment.supportsIntegerPlanningMemo())
            throw new IllegalArgumentException("Integer memo requires immutable grid controls or known frozen alpine/geological fields");
        environment.requireSupport(bounds);
        if (maximumBytes < 0 || maximumBytes > DOMAIN_BYTES)
            throw new IllegalArgumentException("Integer memo domain byte limit exceeds the fixed maximum");
        var scope = new Scope(environment, bounds, maximumBytes, budget, CURRENT.get());
        budget.scopeOpened();
        CURRENT.set(scope);
        return scope;
    }

    public static long globalRetainedBytes() { return GLOBAL.retained(); }
    public static long globalPeakRetainedBytes() { return GLOBAL.peak(); }
    public static int globalActiveScopes() { return GLOBAL.activeScopes(); }
    public static int globalPeakParallelScopes() { return GLOBAL.peakScopes(); }

    // Called only after the environment's usual cancellation/coordinate/support checks.
    static MetreRegionalEnvironment.Sample sample(MetreRegionalEnvironment environment, double x, double z) {
        Scope scope = CURRENT.get();
        if (scope == null) return environment.sampleUncached(x, z);
        return scope.sample(environment, x, z);
    }

    static double height(MetreRegionalEnvironment environment, double x, double z) {
        Scope scope = CURRENT.get();
        // Preserve full sample prewarming inside memo scopes. Only uncached
        // height surveys can avoid evaluating unrelated immutable controls.
        if (scope == null && uncachedHeightProjectionEnabled()) return environment.projectedHeightUncached(x, z);
        if (scope != null && scope.environment == environment && integer(x) && integer(z) && scope.tiles != null) {
            long dx = (long) x - scope.bounds.minX(), dz = (long) z - scope.bounds.minZ();
            if (dx >= 0 && dz >= 0 && dx < scope.bounds.width() && dz < scope.bounds.depth()) {
                Tile tile = scope.tiles[(int) ((dz / TILE_SIDE) * scope.tileColumns + dx / TILE_SIDE)];
                int index = (int) (dz % TILE_SIDE * TILE_SIDE + dx % TILE_SIDE);
                if (tile != null && tile.contains(index)) {
                    scope.attempts++; scope.hits++; scope.heightHits++;
                    return tile.number(index, 0);
                }
            }
        }
        return sample(environment, x, z).groundY();
    }

    /** Reuse only immutable exposure inputs at exact voxel centres, never interpolated values. */
    public static com.geolab.worldgen.geology.GeologicalField.ExposureClimate exposureClimate(
            com.geolab.worldgen.geology.GeologicalEnvironment source, double x, double z) {
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        Scope scope = CURRENT.get();
        if (scope != null && scope.exposureTiles != null && halfInteger(x) && halfInteger(z)
                && scope.environment.geology().orElse(null) == source.geology().orElseThrow()) {
            long dx = (long) Math.floor(x) - scope.bounds.minX(), dz = (long) Math.floor(z) - scope.bounds.minZ();
            if (dx >= 0 && dz >= 0 && dx < scope.bounds.width() && dz < scope.bounds.depth()) {
                return scope.exposure(source, x, z, dx, dz);
            }
        }
        if (scope != null) scope.exposureFallbacks++;
        return source.exposureClimateUncached(x, z);
    }

    static void rememberControl(MetreRegionalEnvironment environment, double x, double z,
            MetreRegionalEnvironment.Control control) {
        Scope scope = CURRENT.get();
        if (scope != null && scope.environment == environment) {
            scope.controlX = Double.doubleToRawLongBits(x); scope.controlZ = Double.doubleToRawLongBits(z);
            scope.control = control;
        }
    }

    /** Scalar reuse across candidate patches, keyed by exact mineral height, never by candidate approval. */
    public static double exposedPermeability(MetreRegionalEnvironment environment, int x, double y, int z) {
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        Scope scope = CURRENT.get();
        if (scope != null && scope.permeabilityTiles != null && scope.environment == environment
                && environment.supportsExposedPermeabilityMemo() && Double.isFinite(y)) {
            long dx = (long) x - scope.bounds.minX(), dz = (long) z - scope.bounds.minZ();
            if (dx >= 0 && dz >= 0 && dx < scope.bounds.width() && dz < scope.bounds.depth()) {
                // Preserve the original inherited coordinate/support checks, even on a hit.
                environment.sample(x, z);
                return scope.permeability(environment, x, y, z, dx, dz);
            }
        }
        if (scope != null) scope.permeabilityFallbacks++;
        return environment.sampleAtHeight(x, y, z).permeability();
    }

    record ClimateFields(double seaTemperature, double lapse, double precipitation, double snow) {}

    static ClimateFields climate(MetreRegionalEnvironment environment, double x, double z) {
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
        Scope scope = CURRENT.get();
        if (scope != null && scope.environment == environment && integer(x) && integer(z) && scope.tiles != null) {
            long dx = (long) x - scope.bounds.minX(), dz = (long) z - scope.bounds.minZ();
            if (dx >= 0 && dz >= 0 && dx < scope.bounds.width() && dz < scope.bounds.depth()) {
                Tile tile = scope.tiles[(int) ((dz / TILE_SIDE) * scope.tileColumns + dx / TILE_SIDE)];
                int index = (int) (dz % TILE_SIDE * TILE_SIDE + dx % TILE_SIDE);
                if (tile != null && tile.containsClimate(index)) { scope.climateHits++; return tile.climate(index); }
            }
        }
        if (scope != null) scope.climateFallbacks++;
        var c = environment.climateControlUncached(x, z);
        return new ClimateFields(c.temperatureAtSeaLevelC(), c.lapseCPerMetre(),
                c.precipitationMetresPerSecond(), c.snowSupply());
    }

    static final class Budget {
        private final long maximum;
        private long retained, peak;
        private int scopes, peakScopes;
        Budget(long maximum) {
            if (maximum < 0) throw new IllegalArgumentException("Negative memo budget");
            this.maximum = maximum;
        }
        synchronized boolean reserve(long bytes) {
            if (bytes < 0 || bytes > maximum - retained) return false;
            retained += bytes; peak = Math.max(peak, retained); return true;
        }
        synchronized void release(long bytes) {
            if (bytes < 0 || bytes > retained) throw new IllegalStateException("Memo byte accounting underflow");
            retained -= bytes;
        }
        synchronized long retained() { return retained; }
        synchronized long peak() { return peak; }
        synchronized void scopeOpened() { scopes++; peakScopes = Math.max(peakScopes, scopes); }
        synchronized void scopeClosed() {
            if (scopes <= 0) throw new IllegalStateException("Memo scope accounting underflow");
            scopes--;
        }
        synchronized int activeScopes() { return scopes; }
        synchronized int peakScopes() { return peakScopes; }
    }

    public static final class Scope implements AutoCloseable {
        private final Thread owner = Thread.currentThread();
        private final MetreRegionalEnvironment environment;
        private final String fingerprint;
        private final StagedMetrePatch.Bounds bounds;
        private final long maximum;
        private final Budget budget;
        private final Scope previous;
        private final int tileColumns;
        private Tile[] tiles;
        private ExposureTile[] exposureTiles;
        private PermeabilityTile[] permeabilityTiles;
        private long controlX, controlZ;
        private MetreRegionalEnvironment.Control control;
        private long attempts, hits, misses, foreign, nonInteger, outside, byteLimit, uncached;
        private long createdTiles, retained, peak;
        private long climateHits, climateFallbacks;
        private long exposureHits, exposureMisses, exposureFallbacks, heightHits;
        private long permeabilityHits, permeabilityMisses, permeabilityFallbacks;
        private boolean closed;

        private Scope(MetreRegionalEnvironment environment, StagedMetrePatch.Bounds bounds,
                long maximum, Budget budget, Scope previous) {
            this.environment = environment; this.fingerprint = environment.fingerprint(); this.bounds = bounds;
            this.maximum = maximum; this.budget = budget; this.previous = previous;
            tileColumns = (int) ((bounds.width() + (long) TILE_SIDE - 1) / TILE_SIDE);
            long tileCount = tileColumns * ((bounds.depth() + (long) TILE_SIDE - 1) / TILE_SIDE);
            long indexBytes = Math.max(SCOPE_BYTES, 256 + tileCount * (permeabilityEnabled() ? 3 : 2) * Long.BYTES);
            if (tileCount <= Integer.MAX_VALUE && maximum >= indexBytes && budget.reserve(indexBytes)) {
                retained = peak = indexBytes;
                try {
                    tiles = new Tile[(int) tileCount];
                    if (exposureEnabled()) exposureTiles = new ExposureTile[(int) tileCount];
                    if (permeabilityEnabled()) permeabilityTiles = new PermeabilityTile[(int) tileCount];
                }
                catch (RuntimeException | Error failure) { budget.release(retained); retained = 0; throw failure; }
            }
        }

        private double permeability(MetreRegionalEnvironment requested, int x, double y, int z, long dx, long dz) {
            int key = (int) ((dz / TILE_SIDE) * tileColumns + dx / TILE_SIDE);
            int index = (int) (dz % TILE_SIDE * TILE_SIDE + dx % TILE_SIDE);
            long heightBits = Double.doubleToRawLongBits(y);
            PermeabilityTile tile = permeabilityTiles[key];
            if (tile != null && tile.contains(index) && tile.heights[index] == heightBits) {
                permeabilityHits++;
                return Double.longBitsToDouble(tile.values[index]);
            }
            permeabilityMisses++;
            double value = requested.sampleAtHeight(x, y, z).permeability();
            if (tile == null) {
                if (PERMEABILITY_TILE_BYTES > maximum - retained || !budget.reserve(PERMEABILITY_TILE_BYTES)) {
                    permeabilityFallbacks++; return value;
                }
                try { tile = new PermeabilityTile(); permeabilityTiles[key] = tile; }
                catch (RuntimeException | Error failure) { budget.release(PERMEABILITY_TILE_BYTES); throw failure; }
                retained += PERMEABILITY_TILE_BYTES; peak = Math.max(peak, retained);
            }
            tile.heights[index] = heightBits; tile.values[index] = Double.doubleToRawLongBits(value);
            tile.present[index >>> 6] |= 1L << (index & 63);
            return value;
        }

        private com.geolab.worldgen.geology.GeologicalField.ExposureClimate exposure(
                com.geolab.worldgen.geology.GeologicalEnvironment source, double x, double z, long dx, long dz) {
            int key = (int) ((dz / TILE_SIDE) * tileColumns + dx / TILE_SIDE);
            ExposureTile tile = exposureTiles[key];
            if (tile == null) {
                if (TILE_BYTES > maximum - retained || !budget.reserve(TILE_BYTES)) {
                    exposureFallbacks++; return source.exposureClimateUncached(x, z);
                }
                try { tile = new ExposureTile(); exposureTiles[key] = tile; }
                catch (RuntimeException | Error failure) { budget.release(TILE_BYTES); throw failure; }
                retained += TILE_BYTES; peak = Math.max(peak, retained);
            }
            int index = (int) (dz % TILE_SIDE * TILE_SIDE + dx % TILE_SIDE);
            if (tile.contains(index)) { exposureHits++; return tile.read(index); }
            exposureMisses++;
            var value = source.exposureClimateUncached(x, z);
            int promotions = tile.promotions(value);
            long bytes = Integer.bitCount(promotions) * DENSE_FIELD_BYTES;
            if (bytes > 0) {
                if (bytes > maximum - retained || !budget.reserve(bytes)) { exposureFallbacks++; return value; }
                try { tile.expand(promotions); }
                catch (RuntimeException | Error failure) { budget.release(bytes); throw failure; }
                retained += bytes; peak = Math.max(peak, retained);
            }
            tile.write(index, value);
            return value;
        }

        private MetreRegionalEnvironment.Sample sample(MetreRegionalEnvironment requested, double x, double z) {
            attempts++;
            if (requested != environment || !fingerprint.equals(requested.fingerprint())) {
                foreign++; return uncached(requested, x, z);
            }
            if (!integer(x) || !integer(z)) {
                nonInteger++; return uncached(requested, x, z);
            }
            long dx = (long) x - bounds.minX(), dz = (long) z - bounds.minZ();
            if (dx < 0 || dz < 0 || dx >= bounds.width() || dz >= bounds.depth()) {
                outside++; return uncached(requested, x, z);
            }
            if (tiles == null) { byteLimit++; return uncached(requested, x, z); }
            int key = (int) ((dz / TILE_SIDE) * tileColumns + dx / TILE_SIDE);
            Tile tile = tiles[key];
            if (tile == null) {
                if (TILE_BYTES > maximum - retained || !budget.reserve(TILE_BYTES)) {
                    byteLimit++; return uncached(requested, x, z);
                }
                try { tile = new Tile(); tiles[key] = tile; }
                catch (RuntimeException | Error failure) { budget.release(TILE_BYTES); throw failure; }
                retained += TILE_BYTES; peak = Math.max(peak, retained); createdTiles++;
            }
            int index = (int) (dz % TILE_SIDE * TILE_SIDE + dx % TILE_SIDE);
            if (tile.contains(index)) { hits++; return tile.read(index); }
            misses++;
            control = null;
            var value = uncached(requested, x, z);
            var sampledControl = controlX == Double.doubleToRawLongBits(x) && controlZ == Double.doubleToRawLongBits(z) ? control : null;
            int promotions = tile.promotions(value, sampledControl);
            long bytes = Integer.bitCount(promotions) * DENSE_FIELD_BYTES;
            if (bytes > 0) {
                if (bytes > maximum - retained || !budget.reserve(bytes)) {
                    byteLimit++; return value;
                }
                try { tile.expand(promotions); }
                catch (RuntimeException | Error failure) { budget.release(bytes); throw failure; }
                retained += bytes; peak = Math.max(peak, retained);
            }
            tile.write(index, value, sampledControl);
            return value;
        }

        private MetreRegionalEnvironment.Sample uncached(MetreRegionalEnvironment requested, double x, double z) {
            uncached++; return requested.sampleUncached(x, z);
        }

        public Statistics statistics() {
            requireOwner();
            return new Statistics(attempts, hits, misses, foreign, nonInteger, outside, byteLimit,
                    uncached, createdTiles, retained, peak, closed, climateHits, climateFallbacks,
                    exposureHits, exposureMisses, exposureFallbacks, heightHits,
                    permeabilityHits, permeabilityMisses, permeabilityFallbacks);
        }

        private void requireOwner() {
            if (Thread.currentThread() != owner) throw new IllegalStateException("Memo scope belongs to another thread");
        }

        @Override public void close() {
            requireOwner();
            if (closed) return;
            if (CURRENT.get() != this) throw new IllegalStateException("Memo scopes must close in stack order");
            if (previous == null) CURRENT.remove(); else CURRENT.set(previous);
            tiles = null;
            exposureTiles = null;
            permeabilityTiles = null;
            control = null;
            budget.release(retained); retained = 0; closed = true;
            budget.scopeClosed();
        }
    }

    private static boolean integer(double value) {
        return Double.isFinite(value) && value >= Integer.MIN_VALUE && value <= Integer.MAX_VALUE
                && value == Math.rint(value) && Double.doubleToRawLongBits(value) != Long.MIN_VALUE;
    }

    private static boolean halfInteger(double value) {
        return Double.isFinite(value) && value >= Integer.MIN_VALUE + .5 && value <= Integer.MAX_VALUE + .5
                && value == Math.floor(value) + .5;
    }

    private static final class ExposureTile {
        private final long[][] values = new long[3][];
        private final long[] constants = new long[3];
        private final long[] present = new long[TILE_SIDE * TILE_SIDE / Long.SIZE];
        private boolean initialized;
        boolean contains(int index) { return (present[index >>> 6] & (1L << (index & 63))) != 0; }
        int promotions(com.geolab.worldgen.geology.GeologicalField.ExposureClimate value) {
            if (!initialized) return 0;
            return promotion(0, value.exposedGroundY()) | promotion(1, value.meanTemperatureC())
                    | promotion(2, value.precipitationMPerS());
        }
        private int promotion(int field, double value) {
            return values[field] == null && constants[field] != Double.doubleToRawLongBits(value) ? 1 << field : 0;
        }
        void expand(int mask) {
            try {
                for (int field = 0; field < 3; field++) if ((mask & (1 << field)) != 0) {
                    var expanded = new long[TILE_SIDE * TILE_SIDE];
                    Arrays.fill(expanded, constants[field]); values[field] = expanded;
                }
            } catch (RuntimeException | Error failure) {
                for (int field = 0; field < 3; field++) if ((mask & (1 << field)) != 0) values[field] = null;
                throw failure;
            }
        }
        void write(int index, com.geolab.worldgen.geology.GeologicalField.ExposureClimate value) {
            write(index, 0, value.exposedGroundY()); write(index, 1, value.meanTemperatureC());
            write(index, 2, value.precipitationMPerS()); initialized = true;
            present[index >>> 6] |= 1L << (index & 63);
        }
        private void write(int index, int field, double value) {
            long bits = Double.doubleToRawLongBits(value);
            if (values[field] == null) constants[field] = bits; else values[field][index] = bits;
        }
        private double number(int index, int field) {
            return Double.longBitsToDouble(values[field] == null ? constants[field] : values[field][index]);
        }
        com.geolab.worldgen.geology.GeologicalField.ExposureClimate read(int index) {
            return new com.geolab.worldgen.geology.GeologicalField.ExposureClimate(number(index, 0), number(index, 1), number(index, 2));
        }
    }

    private static final class PermeabilityTile {
        private final long[] heights = new long[TILE_SIDE * TILE_SIDE];
        private final long[] values = new long[TILE_SIDE * TILE_SIDE];
        private final long[] present = new long[TILE_SIDE * TILE_SIDE / Long.SIZE];
        boolean contains(int index) { return (present[index >>> 6] & (1L << (index & 63))) != 0; }
    }

    private static final class Tile {
        private final long[][] values = new long[FIELDS][];
        private final long[] constants = new long[FIELDS];
        private final long[] present = new long[TILE_SIDE * TILE_SIDE / Long.SIZE];
        private final long[] climatePresent = new long[TILE_SIDE * TILE_SIDE / Long.SIZE];
        private boolean initialized;
        private boolean climateInitialized;
        boolean contains(int index) { return (present[index >>> 6] & (1L << (index & 63))) != 0; }
        boolean containsClimate(int index) { return (climatePresent[index >>> 6] & (1L << (index & 63))) != 0; }
        int promotions(MetreRegionalEnvironment.Sample value, MetreRegionalEnvironment.Control control) {
            int mask = promotions(value);
            if (control != null && climateInitialized) mask |= promotion(11, control.temperatureAtSeaLevelC())
                    | promotion(12, control.lapseCPerMetre());
            return mask;
        }
        int promotions(MetreRegionalEnvironment.Sample value) {
            if (!initialized) return 0;
            return promotion(0, value.groundY()) | promotion(1, value.rockResistance())
                    | promotion(2, value.jointDensity()) | promotion(3, value.jointStrike())
                    | promotion(4, value.permeability()) | promotion(5, value.lateralContrast())
                    | promotion(6, value.ancientIce()) | promotion(7, value.temperatureC())
                    | promotion(8, value.precipitationMetresPerSecond()) | promotion(9, value.snowSupply())
                    | promotion(10, value.windAxis());
        }
        private int promotion(int field, double value) {
            return values[field] == null && constants[field] != bits(value) ? 1 << field : 0;
        }
        void expand(int mask) {
            // Promotion preserves all earlier present slots, including signed zero bits.
            try {
                for (int field = 0; field < FIELDS; field++) if ((mask & (1 << field)) != 0) {
                    var expanded = new long[TILE_SIDE * TILE_SIDE];
                    Arrays.fill(expanded, constants[field]);
                    values[field] = expanded;
                }
            } catch (RuntimeException | Error failure) {
                for (int field = 0; field < FIELDS; field++) if ((mask & (1 << field)) != 0) values[field] = null;
                throw failure;
            }
        }
        void write(int index, MetreRegionalEnvironment.Sample value) {
            write(index, 0, value.groundY()); write(index, 1, value.rockResistance());
            write(index, 2, value.jointDensity()); write(index, 3, value.jointStrike());
            write(index, 4, value.permeability()); write(index, 5, value.lateralContrast());
            write(index, 6, value.ancientIce()); write(index, 7, value.temperatureC());
            write(index, 8, value.precipitationMetresPerSecond()); write(index, 9, value.snowSupply());
            write(index, 10, value.windAxis());
            initialized = true;
            present[index >>> 6] |= 1L << (index & 63);
        }
        void write(int index, MetreRegionalEnvironment.Sample value, MetreRegionalEnvironment.Control control) {
            write(index, value);
            if (control != null) {
                write(index, 11, control.temperatureAtSeaLevelC()); write(index, 12, control.lapseCPerMetre());
                climateInitialized = true;
                climatePresent[index >>> 6] |= 1L << (index & 63);
            }
        }
        ClimateFields climate(int index) {
            return new ClimateFields(number(index, 11), number(index, 12), number(index, 8), number(index, 9));
        }
        private void write(int index, int field, double value) {
            if (values[field] == null) constants[field] = bits(value);
            else values[field][index] = bits(value);
        }
        MetreRegionalEnvironment.Sample read(int index) {
            return new MetreRegionalEnvironment.Sample(number(index, 0), number(index, 1), number(index, 2),
                    number(index, 3), number(index, 4), number(index, 5), number(index, 6), number(index, 7),
                    number(index, 8), number(index, 9), number(index, 10));
        }
        private double number(int index, int field) {
            return Double.longBitsToDouble(values[field] == null ? constants[field] : values[field][index]);
        }
        private static long bits(double value) { return Double.doubleToRawLongBits(value); }
    }
}
