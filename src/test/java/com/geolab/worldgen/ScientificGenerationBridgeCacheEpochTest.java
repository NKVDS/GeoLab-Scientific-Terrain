package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import java.lang.reflect.Field;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/** Focused executable checks for regional single-flight and approval epochs. */
public final class ScientificGenerationBridgeCacheEpochTest {
    private static final long SEED = 41L;
    private static final SeededV4PlanSource.RegionKey REGION = new SeededV4PlanSource.RegionKey(1, 0);
    private static final int REGION_CHUNK_X = 64;

    public static void main(String[] args) throws Exception {
        singleFlight();
        invalidationDuringPreparation();
        cacheOnlyInvalidationKeepsIdentity();
        revocationRejectsSnapshotsAndWrites();
        System.out.println("SCIENTIFIC_GENERATION_BRIDGE_CACHE_EPOCH_OK");
    }

    private static void singleFlight() throws Exception {
        Fixture fixture = fixture();
        PreparedHolder prepared = new PreparedHolder();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        fixture.bridge.bindRegions((seed, region) -> {
            calls.incrementAndGet(); entered.countDown(); await(release);
            return prepared.value(seed, region);
        });
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            List<Future<ChunkColumnSnapshot>> futures = java.util.stream.IntStream.range(0, 4)
                    .mapToObj(i -> pool.submit(() -> fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0))).toList();
            check(entered.await(30, TimeUnit.SECONDS), "regional loader entered");
            release.countDown();
            for (Future<ChunkColumnSnapshot> future : futures) check(future.get(60, TimeUnit.SECONDS) != null,
                    "single-flight request returned a snapshot");
            check(calls.get() == 1, "same region used one preparation flight");
        } finally { pool.shutdownNow(); }
    }

    private static void invalidationDuringPreparation() throws Exception {
        Fixture fixture = fixture();
        PreparedHolder prepared = new PreparedHolder();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        fixture.bridge.bindRegions((seed, region) -> {
            int call = calls.incrementAndGet();
            if (call == 1) { entered.countDown(); await(release); }
            return prepared.value(seed, region);
        });
        ExecutorService pool = Executors.newSingleThreadExecutor();
        try {
            Future<ChunkColumnSnapshot> stale = pool.submit(() -> fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0));
            check(entered.await(30, TimeUnit.SECONDS), "regional loader entered before invalidation");
            fixture.bridge.invalidateDerivedCaches();
            check(activePreparations(fixture.bridge) == 1, "revoked loader keeps its work slot until exit");
            release.countDown();
            expectInvalidated(stale);
            check(activePreparations(fixture.bridge) == 0, "revoked loader releases slot on exit");
            check(fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0) != null, "new generation prepares successfully");
            check(calls.get() == 2, "new generation does not reuse stale regional result");
        } finally { pool.shutdownNow(); }
    }

    private static void cacheOnlyInvalidationKeepsIdentity() {
        Fixture fixture = fixture();
        fixture.bridge.bindRegions((seed, region) -> fixture.regional.value(seed, region));
        ChunkColumnSnapshot before = fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0);
        String recipe = fixture.bridge.approvalFingerprint();
        long epoch = before.approvalEpoch();
        int height = before.column(0, 0).solidTopY();
        fixture.bridge.invalidateDerivedCaches();
        ChunkColumnSnapshot after = fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0);
        check(recipe.equals(fixture.bridge.approvalFingerprint()), "cache invalidation keeps approval identity");
        check(before.recipeFingerprint().equals(after.recipeFingerprint()), "cache invalidation keeps recipe identity");
        check(epoch == after.approvalEpoch(), "cache invalidation keeps approval epoch");
        check(height == after.column(0, 0).solidTopY(), "cache invalidation keeps exact geometry");
    }

    private static void revocationRejectsSnapshotsAndWrites() throws Exception {
        Fixture fixture = fixture();
        fixture.bridge.bindRegions((seed, region) -> fixture.regional.value(seed, region));
        ChunkColumnSnapshot snapshot = fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0);
        CountDownLatch writing = new CountDownLatch(1), release = new CountDownLatch(1), revoking = new CountDownLatch(1);
        AtomicInteger writes = new AtomicInteger();
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            Future<?> writer = pool.submit(() -> snapshot.withWriteLease(() -> {
                writing.countDown(); await(release); snapshot.column(0, 0); writes.incrementAndGet();
            }));
            check(writing.await(30, TimeUnit.SECONDS), "child snapshot started a bounded write");
            Future<?> revoker = pool.submit(() -> {
                revoking.countDown();
                fixture.provider.publishFailure(fixture.world, fixture.contract,
                        new com.geolab.worldgen.exhibit.ExhibitSelection.Result(
                                com.geolab.worldgen.exhibit.ExhibitSelection.Status.INFEASIBLE_FOR_POOL,
                                java.util.Map.of(), null, 0, "fixture revoked"), "fixture revocation");
            });
            check(revoking.await(30, TimeUnit.SECONDS), "root approval revocation entered");
            try { revoker.get(100, TimeUnit.MILLISECONDS); throw new AssertionError("root revoked during child writes"); }
            catch (TimeoutException expected) { }
            release.countDown();
            writer.get(30, TimeUnit.SECONDS); revoker.get(30, TimeUnit.SECONDS);
            check(writes.get() == 1, "accepted child writes finish before root revocation");
        } finally { release.countDown(); pool.shutdownNow(); }
        expectIllegal(snapshot::requireLive);
        expectIllegal(() -> snapshot.column(0, 0));
        expectIllegal(() -> snapshot.density(1024, 0, 0));
        expectIllegal(() -> snapshot.intervals(0, 0));
        expectIllegal(() -> snapshot.withWriteLease(writes::incrementAndGet));
        expectIllegal(() -> fixture.bridge.column(1024, 0));
        expectIllegal(() -> fixture.bridge.withChunkWriteLease(snapshot, writes::incrementAndGet));
        check(writes.get() == 1, "retained child snapshot cannot write after root revocation");
    }

    private static Fixture fixture() {
        SeededV4PlanSource source = new SeededV4PlanSource();
        var originPrepared = source.prepare(SEED, new SeededV4PlanSource.RegionKey(0, 0));
        SpatialMetrePlanCompiler.Frozen origin = originPrepared.frozen();
        var candidates = originPrepared.candidates();
        var compilation = origin.compile(candidates);
        check(compilation.result().status() == com.geolab.worldgen.exhibit.ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "origin fixture compiles");
        var provider = compilation.provider();
        var world = compilation.world();
        var approval = provider.plan().approvalFingerprint();
        var lifecycle = ScientificPlanningLifecycle.approved(world.fingerprint(), approval);
        TallWorldWorldMetadata identity = TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock());
        var bridge = ScientificGenerationBridge.bind(identity, lifecycle, world, compilation.contract(), provider,
                compilation.bindings());
        return new Fixture(bridge, provider, world, compilation.contract(),
                new PreparedHolder());
    }

    private record Fixture(ScientificGenerationBridge bridge, ApprovedPlanProvider provider,
            com.geolab.worldgen.exhibit.WorldRecipe world,
            com.geolab.worldgen.exhibit.ExhibitSelection.Contract contract,
            PreparedHolder regional) {}

    private static final class PreparedHolder {
        private final SeededV4PlanSource source = new SeededV4PlanSource();
        private volatile ScientificSpatialPublicationFactory.Prepared prepared;
        synchronized ScientificSpatialPublicationFactory.Prepared value(long seed,
                SeededV4PlanSource.RegionKey region) {
            if (prepared == null) prepared = source.prepare(seed, region);
            return prepared;
        }
    }

    private static int activePreparations(ScientificGenerationBridge bridge) throws Exception {
        Field regions = ScientificGenerationBridge.class.getDeclaredField("regions");
        regions.setAccessible(true);
        Object cache = regions.get(bridge);
        var method = cache.getClass().getDeclaredMethod("activePreparations");
        method.setAccessible(true);
        return (int) method.invoke(cache);
    }

    private static void expectInvalidated(Future<?> future) throws Exception {
        try { future.get(60, TimeUnit.SECONDS); throw new AssertionError("stale preparation was delivered"); }
        catch (java.util.concurrent.ExecutionException failure) {
            Throwable cause = failure.getCause();
            while (cause != null && !(cause instanceof IllegalStateException)) cause = cause.getCause();
            check(cause != null && cause.getMessage().contains("invalidated"), "stale preparation was revoked");
        }
    }
    private static void expectIllegal(Runnable action) {
        try { action.run(); throw new AssertionError("revoked operation succeeded"); }
        catch (IllegalStateException expected) { }
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(60, TimeUnit.SECONDS)) throw new AssertionError("fixture latch timeout"); }
        catch (InterruptedException interrupted) { Thread.currentThread().interrupt(); throw new AssertionError(interrupted); }
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
