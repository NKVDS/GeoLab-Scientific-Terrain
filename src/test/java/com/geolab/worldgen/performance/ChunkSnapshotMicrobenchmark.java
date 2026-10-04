package com.geolab.worldgen.performance;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.metre.MetreErosionInventory;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.StagedMetreHydrology;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.lang.management.ManagementFactory;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Bounded synthetic call-path comparison, not an installed-JAR or Minecraft client benchmark. */
public final class ChunkSnapshotMicrobenchmark {
    private static final int MIN_Y = -2048, MAX_Y_EXCLUSIVE = 6144;
    private static final int COLUMNS = 512;
    private static volatile long checksumSink;
    private enum Path { PER_Y_COLUMN, SNAPSHOT }
    private record Fixture(NativeMetreColumnSource source, List<ChunkColumnSnapshot> snapshots) {}
    private record Settings(int warmupPairs, int measurementPairs, int passes) {
        private static Settings parse(String[] args) {
            int warmup = 2, measurement = 5, passes = 1;
            if (args.length % 2 != 0) throw new IllegalArgumentException("Expected option/value pairs");
            for (int i = 0; i < args.length; i += 2) {
                int value = Integer.parseInt(args[i + 1]);
                switch (args[i]) {
                    case "--warmup-pairs" -> warmup = value;
                    case "--measurement-pairs" -> measurement = value;
                    case "--passes" -> passes = value;
                    default -> throw new IllegalArgumentException("Unknown option: " + args[i]);
                }
            }
            if (warmup < 1 || warmup > 3 || measurement < 3 || measurement > 7 || passes < 1 || passes > 2)
                throw new IllegalArgumentException("Bounds: warmup-pairs=1..3 measurement-pairs=3..7 passes=1..2");
            return new Settings(warmup, measurement, passes);
        }
    }
    private record Gc(long count, long millis) {
        private static Gc sample() {
            long count = 0, millis = 0;
            for (var collector : ManagementFactory.getGarbageCollectorMXBeans()) {
                long localCount = collector.getCollectionCount(), localMillis = collector.getCollectionTime();
                if (localCount < 0 || localMillis < 0) return new Gc(-1, -1);
                count += localCount; millis += localMillis;
            }
            return new Gc(count, millis);
        }
    }
    private record Measurement(long nanos, long allocatedBytes, long gcCount, long gcMillis, long checksum) {}

    public static void main(String[] args) {
        var settings = Settings.parse(args);
        var fixture = fixture();
        var allocations = allocationBean();
        long reads = (long) COLUMNS * (MAX_Y_EXCLUSIVE - MIN_Y) * settings.passes();
        print("SYNTHETIC_MICROBENCHMARK not_installed_jar_baseline=true not_client_performance=true");
        print("SETTINGS warmup_pairs=%d measurement_pairs=%d passes=%d columns=%d min_y=%d max_y_exclusive=%d height=%d reads_per_path=%d",
                settings.warmupPairs(), settings.measurementPairs(), settings.passes(), COLUMNS, MIN_Y,
                MAX_Y_EXCLUSIVE, MAX_Y_EXCLUSIVE - MIN_Y, reads);
        print("RUNTIME java=%s max_heap_mib=%.1f thread_allocations_supported=%s allocation_scope=current_thread gc_scope=process",
                Runtime.version(), Runtime.getRuntime().maxMemory() / 1048576.0, allocations != null);
        print("COMPARISON per_y_column=current_source.column(x,z).density(y) snapshot=prebuilt_snapshot.density(x,y,z) preparation_excluded=true");
        print("CAVEAT current_per_y_path_already_uses_cheap_approval_handle=true density_excludes_water_by_contract=true no_forced_gc=true");
        validateGeometry(fixture);
        long expectedChecksum = 0;
        boolean hasExpectedChecksum = false;
        for (int pair = 0; pair < settings.warmupPairs(); pair++) {
            var measurements = pair(fixture, settings, allocations, pair, "WARMUP");
            if (hasExpectedChecksum && measurements[0].checksum() != expectedChecksum)
                throw new AssertionError("Checksum changed between warmup pairs");
            expectedChecksum = measurements[0].checksum(); hasExpectedChecksum = true;
        }
        var old = new Measurement[settings.measurementPairs()];
        var snapshot = new Measurement[settings.measurementPairs()];
        for (int pair = 0; pair < settings.measurementPairs(); pair++) {
            var measurements = pair(fixture, settings, allocations, pair, "MEASURE");
            old[pair] = measurements[0]; snapshot[pair] = measurements[1];
            if (old[pair].checksum() != expectedChecksum)
                throw new AssertionError("Checksum changed between measurement pairs");
        }
        double oldMedian = medianNanos(old), snapshotMedian = medianNanos(snapshot);
        print("SUMMARY checksum_equivalent=true checksum=%016x per_y_median_ms=%.3f snapshot_median_ms=%.3f measured_synthetic_ratio=%.3f",
                expectedChecksum, oldMedian / 1e6, snapshotMedian / 1e6, oldMedian / snapshotMedian);
        print("SUMMARY per_y_median_allocated_bytes=%d snapshot_median_allocated_bytes=%d retained_chunk_weight_bytes=%d",
                medianAllocation(old), medianAllocation(snapshot), fixture.source().cachedChunkBytes());
        print("CAVEAT alternating_pairs_reduce_order_bias=true not_JMH=true no_statistical_or_live_game_acceptance_claim=true checksum_sink=%016x", checksumSink);
    }

    private static Measurement[] pair(Fixture fixture, Settings settings,
            com.sun.management.ThreadMXBean allocations, int pair, String phase) {
        boolean oldFirst = pair % 2 == 0;
        Path first = oldFirst ? Path.PER_Y_COLUMN : Path.SNAPSHOT;
        Path second = oldFirst ? Path.SNAPSHOT : Path.PER_Y_COLUMN;
        var one = measure(fixture, settings.passes(), allocations, first);
        report(phase, pair + 1, 1, first, one);
        var two = measure(fixture, settings.passes(), allocations, second);
        report(phase, pair + 1, 2, second, two);
        if (one.checksum() != two.checksum()) throw new AssertionError("Per-Y and snapshot checksum mismatch");
        return oldFirst ? new Measurement[] {one, two} : new Measurement[] {two, one};
    }

    private static Measurement measure(Fixture fixture, int passes,
            com.sun.management.ThreadMXBean allocations, Path path) {
        Gc beforeGc = Gc.sample();
        long thread = Thread.currentThread().threadId();
        long beforeBytes = allocations == null ? -1 : allocations.getThreadAllocatedBytes(thread);
        long start = System.nanoTime();
        long checksum = path == Path.PER_Y_COLUMN ? perY(fixture, passes) : snapshot(fixture, passes);
        long elapsed = System.nanoTime() - start;
        long afterBytes = allocations == null ? -1 : allocations.getThreadAllocatedBytes(thread);
        Gc afterGc = Gc.sample();
        checksumSink = checksum;
        return new Measurement(elapsed, beforeBytes < 0 || afterBytes < 0 ? -1 : afterBytes - beforeBytes,
                beforeGc.count() < 0 ? -1 : afterGc.count() - beforeGc.count(),
                beforeGc.millis() < 0 ? -1 : afterGc.millis() - beforeGc.millis(), checksum);
    }

    private static long perY(Fixture fixture, int passes) {
        long checksum = 1;
        var source = fixture.source();
        for (int pass = 0; pass < passes; pass++) for (var chunk : fixture.snapshots()) {
            int minX = chunk.chunkX() * 16, minZ = chunk.chunkZ() * 16;
            for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++)
                for (int y = MIN_Y; y < MAX_Y_EXCLUSIVE; y++)
                    checksum = checksum * 31 + Double.doubleToLongBits(source.column(minX + dx, minZ + dz).density(y));
        }
        return checksum;
    }

    private static long snapshot(Fixture fixture, int passes) {
        long checksum = 1;
        for (int pass = 0; pass < passes; pass++) for (var chunk : fixture.snapshots()) {
            int minX = chunk.chunkX() * 16, minZ = chunk.chunkZ() * 16;
            for (int dz = 0; dz < 16; dz++) for (int dx = 0; dx < 16; dx++)
                for (int y = MIN_Y; y < MAX_Y_EXCLUSIVE; y++)
                    checksum = checksum * 31 + Double.doubleToLongBits(chunk.density(minX + dx, y, minZ + dz));
        }
        return checksum;
    }

    private static void validateGeometry(Fixture fixture) {
        long waterColumns = 0, waterBlocks = 0, materialColumns = 0, materialBlocks = 0;
        for (var snapshot : fixture.snapshots()) {
            if (snapshot.minY() != MIN_Y || snapshot.maxYExclusive() != MAX_Y_EXCLUSIVE)
                throw new AssertionError("Benchmark changed the scientific height");
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var column = snapshot.column(x, z);
                int worldX = snapshot.chunkX() * 16 + x, worldZ = snapshot.chunkZ() * 16 + z;
                if (!column.equals(fixture.source().column(worldX, worldZ)))
                    throw new AssertionError("Frozen geometry differs from direct source");
                if (column.waterFirstAirY().isPresent()) {
                    waterColumns++; waterBlocks += column.waterFirstAirY().getAsInt() - column.solidTopY() - 1;
                }
                if (!column.deposits().isEmpty()) materialColumns++;
                for (var deposit : column.deposits()) materialBlocks += (long) deposit.maxY() - deposit.minY() + 1;
            }
        }
        if (waterColumns == 0 || materialColumns == 0) throw new AssertionError("Water/material fixture is not exercised");
        print("GEOMETRY source_approved=true supports=5 measured_chunks=2 water_columns=%d water_blocks=%d material_columns=%d material_blocks=%d density_water_is_non_solid=true",
                waterColumns, waterBlocks, materialColumns, materialBlocks);
    }

    private static com.sun.management.ThreadMXBean allocationBean() {
        var bean = ManagementFactory.getThreadMXBean();
        if (!(bean instanceof com.sun.management.ThreadMXBean allocations) || !allocations.isThreadAllocatedMemorySupported()) return null;
        try {
            if (!allocations.isThreadAllocatedMemoryEnabled()) allocations.setThreadAllocatedMemoryEnabled(true);
            return allocations;
        } catch (SecurityException | UnsupportedOperationException unavailable) {
            print("ALLOCATION_UNAVAILABLE reason=%s", unavailable.getClass().getSimpleName());
            return null;
        }
    }

    private static double medianNanos(Measurement[] measurements) {
        long[] values = Arrays.stream(measurements).mapToLong(Measurement::nanos).sorted().toArray();
        return values.length % 2 == 1 ? values[values.length / 2]
                : values[values.length / 2 - 1] / 2.0 + values[values.length / 2] / 2.0;
    }
    private static long medianAllocation(Measurement[] measurements) {
        if (Arrays.stream(measurements).anyMatch(value -> value.allocatedBytes() < 0)) return -1;
        long[] values = Arrays.stream(measurements).mapToLong(Measurement::allocatedBytes).sorted().toArray();
        return values.length % 2 == 1 ? values[values.length / 2]
                : values[values.length / 2 - 1] / 2 + values[values.length / 2] / 2;
    }
    private static void report(String phase, int pair, int order, Path path, Measurement result) {
        print("%s pair=%d order=%d path=%s elapsed_ms=%.3f allocated_bytes=%d gc_count_delta=%d gc_time_ms_delta=%d checksum=%016x",
                phase, pair, order, path, result.nanos() / 1e6, result.allocatedBytes(), result.gcCount(), result.gcMillis(), result.checksum());
    }
    private static void print(String format, Object... values) { System.out.printf(Locale.ROOT, format + "%n", values); }

    private static Fixture fixture() {
        var world = new WorldRecipe(1, 19L, "synthetic-snapshot-microbenchmark", "deps", "criteria", "fixture-only", "fixture-parents",
                MIN_Y, MAX_Y_EXCLUSIVE, 1, 1_000_000, 1000, List.of(new WorldRecipe.DomainSpec("fixture", 5)));
        var ids = world.accountingDomains().getFirst().planIds();
        var bindings = new ArrayList<NativeMetreColumnSource.Binding>();
        for (int i = 0; i < 5; i++) {
            int minX = -32 + i * 32;
            var dry = StagedMetrePatch.sampleFinalDry((x, z) -> {
                int localX = x - minX, localZ = z + 16;
                double surface = localZ == 4 && localX >= 7 ? 3005
                        : localX >= 2 && localX <= 6 && localZ >= 2 && localZ <= 6 ? 3000 : 3012;
                return new StagedMetrePatch.DryColumn(surface + 20, surface);
            }, "microbenchmark-dry/" + minX, new StagedMetrePatch.Bounds(minX, -16, 16, 16), 256);
            if (i == 0) {
                var water = StagedMetreHydrology.compile(dry, new StagedMetreHydrology.Parent("basin", "budget",
                        dry.witness().patchFingerprint(), minX + 4, -12,
                        List.of(new StagedMetreHydrology.Outlet("out", minX + 15, -12, dry.stagedHeight(minX + 15, -12))),
                        new StaticBasinSolver.WaterBudget(12, 0, 2990)), 256);
                bindings.add(new NativeMetreColumnSource.Binding(ids.get(i), dry, water));
            } else if (i == 1) {
                var donor = new MetreErosionInventory.Source("donor", dry);
                var deposit = SpatialMetreMaterialLedger.sampleDeposit(dry, "clay-deposit", donor.resource(),
                        SpatialMetreMaterialLedger.DepositMaterial.CLAY, .25, (x, z) -> dry.stagedHeight(x, z) + 2, 256);
                var ledger = SpatialMetreMaterialLedger.forPatch(dry,
                        List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone", "fixture", 256, 256)), List.of(deposit));
                bindings.add(new NativeMetreColumnSource.Binding(ids.get(i), dry, null, ledger, List.of(donor)));
            } else bindings.add(new NativeMetreColumnSource.Binding(ids.get(i), dry));
        }
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        Map<String, String> witnesses = new HashMap<>();
        var sources = new ArrayList<MetreErosionInventory.Source>();
        for (int i = 0; i < bindings.size(); i++) {
            var binding = bindings.get(i);
            var relations = new HashSet<String>(); relations.add(binding.dry().geometryRelation());
            if (binding.hydrology() != null) relations.add(binding.hydrology().geometryRelation());
            if (binding.materials() != null) {
                relations.add(binding.materials().geometryRelation());
                binding.materials().deposits().forEach(deposit -> relations.add(deposit.geometryRelation()));
                binding.erosionSources().forEach(source -> relations.add(source.geometryRelation()));
                sources.addAll(binding.erosionSources());
            }
            var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), i < 2, "fixture",
                    i < 2 ? "witness/" + binding.planId() : null,
                    binding.materials() == null ? Map.of() : binding.materials().demand(), relations);
            pools.put(binding.planId(), List.of(new ExhibitSelection.Candidate("candidate/" + binding.planId(), binding.planId(), outcome, Set.of())));
            witnesses.put(binding.planId(), binding.hydrology() == null ? binding.dry().witness().toString() : binding.hydrology().witness().toString());
        }
        var contract = world.selectionContract(pools, new MetreErosionInventory(sources).supplies(), 1);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", witnesses);
        var source = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        return new Fixture(source, List.of(source.chunkSnapshot(-2, -1), source.chunkSnapshot(0, -1)));
    }
}
