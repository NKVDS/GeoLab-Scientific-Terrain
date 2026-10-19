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
        asyncNoiseScope();
        unboundSourceKeepsFinitePublicationRoute();
        System.out.println("SCIENTIFIC_GENERATION_BRIDGE_CACHE_EPOCH_OK");
    }

    private static void singleFlight() throws Exception {
        Fixture fixture = fixture();
        PreparedHolder prepared = new PreparedHolder();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicInteger calls = new AtomicInteger();
        Thread submitter = Thread.currentThread();
        fixture.bridge.bindRegions((seed, region) -> {
            check(Thread.currentThread() != submitter, "regional planner does not run on chunk submitter");
            calls.incrementAndGet(); entered.countDown(); await(release);
            return prepared.value(seed, region);
        });
        check(fixture.bridge.regionPlanState(REGION) == ScientificGenerationBridge.RegionPlanState.PENDING,
                "missing region is PENDING");
        expectPending(fixture.bridge);
        check(calls.get() == 0 && fixture.bridge.regionCacheMetrics().active() == 0,
                "status and synchronous consumption do not initiate planning");
        try {
            var futures = java.util.stream.IntStream.range(0, 4)
                    .mapToObj(i -> fixture.bridge.chunkSnapshotAsync(REGION_CHUNK_X, 0)).toList();
            check(entered.await(30, TimeUnit.SECONDS), "regional loader entered");
            check(fixture.bridge.regionPlanState(REGION) == ScientificGenerationBridge.RegionPlanState.PENDING,
                    "in-flight region remains PENDING");
            expectPending(fixture.bridge);
            check(futures.stream().noneMatch(Future::isDone), "chunk futures wait without blocking submitter");
            release.countDown();
            for (Future<ChunkColumnSnapshot> future : futures) check(future.get(60, TimeUnit.SECONDS) != null,
                    "single-flight request returned a snapshot");
            check(calls.get() == 1, "same region used one preparation flight");
            check(fixture.bridge.regionPlanState(REGION) == ScientificGenerationBridge.RegionPlanState.READY,
                    "committed regional publication is READY");
            var asynchronous = futures.getFirst().join();
            var synchronous = fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0);
            synchronous.requireWorldOwner(fixture.bridge);
            asynchronous.requireWorldOwner(fixture.bridge);
            check(synchronous.recipeFingerprint().equals(asynchronous.recipeFingerprint())
                            && synchronous.approvalEpoch() == asynchronous.approvalEpoch(),
                    "READY consumption retains exact recipe and approval authority");
            // Root authority wrappers are per read; the cached frozen geometry is shared.
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
                check(synchronous.column(x, z) == asynchronous.column(x, z)
                                && synchronous.intervals(x, z) == asynchronous.intervals(x, z),
                        "synchronous READY consumption reuses the cached approved geometry");
            check(calls.get() == 1, "synchronous READY consumption does not initiate regional planning");
        } finally { release.countDown(); }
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
        try {
            Future<ChunkColumnSnapshot> stale = fixture.bridge.chunkSnapshotAsync(REGION_CHUNK_X, 0);
            check(entered.await(30, TimeUnit.SECONDS), "regional loader entered before invalidation");
            fixture.bridge.invalidateDerivedCaches();
            check(activePreparations(fixture.bridge) == 1, "revoked loader keeps its work slot until exit");
            release.countDown();
            expectInvalidated(stale);
            long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(60);
            while (activePreparations(fixture.bridge) != 0 && System.nanoTime() < deadline) Thread.sleep(10);
            check(activePreparations(fixture.bridge) == 0, "revoked loader releases slot on exit");
            check(fixture.bridge.regionPlanState(REGION) == ScientificGenerationBridge.RegionPlanState.PENDING,
                    "invalidated regional publication returns to PENDING");
            expectPending(fixture.bridge);
            check(fixture.bridge.chunkSnapshotAsync(REGION_CHUNK_X, 0).get(60, TimeUnit.SECONDS) != null,
                    "new generation prepares successfully");
            check(calls.get() == 2, "new generation does not reuse stale regional result");
        } finally { release.countDown(); }
    }

    private static void cacheOnlyInvalidationKeepsIdentity() {
        Fixture fixture = fixture();
        fixture.bridge.bindRegions((seed, region) -> fixture.regional.value(seed, region));
        ChunkColumnSnapshot before = fixture.bridge.chunkSnapshotAsync(REGION_CHUNK_X, 0).join();
        String recipe = fixture.bridge.approvalFingerprint();
        long epoch = before.approvalEpoch();
        int height = before.column(0, 0).solidTopY();
        fixture.bridge.invalidateDerivedCaches();
        expectPending(fixture.bridge);
        ChunkColumnSnapshot after = fixture.bridge.chunkSnapshotAsync(REGION_CHUNK_X, 0).join();
        check(recipe.equals(fixture.bridge.approvalFingerprint()), "cache invalidation keeps approval identity");
        check(before.recipeFingerprint().equals(after.recipeFingerprint()), "cache invalidation keeps recipe identity");
        check(epoch == after.approvalEpoch(), "cache invalidation keeps approval epoch");
        check(height == after.column(0, 0).solidTopY(), "cache invalidation keeps exact geometry");
    }

    private static void revocationRejectsSnapshotsAndWrites() throws Exception {
        Fixture fixture = fixture();
        fixture.bridge.bindRegions((seed, region) -> fixture.regional.value(seed, region));
        ChunkColumnSnapshot snapshot = fixture.bridge.chunkSnapshotAsync(REGION_CHUNK_X, 0).join();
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
        expectIllegal(() -> fixture.bridge.regionPlanState(REGION));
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

    private static void asyncNoiseScope() throws Exception {
        Fixture fixture = fixture();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var calls = new AtomicInteger();
        fixture.bridge.bindRegions((seed, region) -> {
            calls.incrementAndGet(); entered.countDown(); await(release);
            return fixture.regional.value(seed, region);
        });
        var first = fixture.bridge.prepareNoiseSnapshots(REGION_CHUNK_X, 0);
        try {
            check(entered.await(30, TimeUnit.SECONDS), "async regional loader entered");
            check(!first.isDone(), "NOISE preparation returns without blocking submitter");
            var other = fixture.bridge.prepareNoiseSnapshots(REGION_CHUNK_X, 0);
            first.cancel(false);
            release.countDown();
            var snapshots = other.get(60, TimeUnit.SECONDS);
            check(calls.get() == 1 && snapshots.size() == 4, "four halo snapshots share one regional flight");
            fixture.bridge.invalidateDerivedCaches();
            fixture.bridge.withNoiseSnapshots(snapshots, () -> {
                for (int z = 0; z <= 1; z++) for (int x = 0; x <= 1; x++)
                    check(fixture.bridge.chunkSnapshot(REGION_CHUNK_X + x, z) == snapshots.get(z * 2 + x),
                            "pinned halo survives LRU/cache eviction without regional wait");
                for (int i = 0; i < 1000; i++)
                    check(fixture.bridge.chunkSnapshot(REGION_CHUNK_X + 1, 1) == snapshots.get(3),
                            "scope-local last chunk reuses exact approved snapshot");
                expectIllegal(() -> fixture.bridge.chunkSnapshot(REGION_CHUNK_X + 2, 0));
                expectIllegal(() -> fixture.bridge.withNoiseSnapshots(snapshots, () -> null));
                return null;
            });
            expectPending(fixture.bridge);
            expectIllegal(() -> fixture.bridge.withNoiseSnapshots(snapshots, () -> {
                fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0);
                throw new IllegalStateException("fixture failed NOISE");
            }));
            expectPending(fixture.bridge);
            check(fixture.bridge.withNoiseSnapshots(snapshots,
                    () -> fixture.bridge.chunkSnapshot(REGION_CHUNK_X, 0)) == snapshots.getFirst(),
                    "failed scope releases locality and permits the next task");
            expectPending(fixture.bridge);
            check(calls.get() == 1, "no reprepare inside scoped NOISE reads");
            fixture.provider.publishFailure(fixture.world, fixture.contract,
                    new com.geolab.worldgen.exhibit.ExhibitSelection.Result(
                            com.geolab.worldgen.exhibit.ExhibitSelection.Status.INFEASIBLE_FOR_POOL,
                            java.util.Map.of(), null, 0, "async fixture revoked"), "async revocation");
            expectIllegal(() -> fixture.bridge.withNoiseSnapshots(snapshots, () -> null));
        } finally { release.countDown(); }
    }

    private record Fixture(ScientificGenerationBridge bridge, ApprovedPlanProvider provider,
            com.geolab.worldgen.exhibit.WorldRecipe world,
            com.geolab.worldgen.exhibit.ExhibitSelection.Contract contract,
            PreparedHolder regional) {}

    private static void unboundSourceKeepsFinitePublicationRoute() {
        Fixture fixture = fixture();
        check(fixture.bridge.regionPlanState(REGION) == ScientificGenerationBridge.RegionPlanState.READY,
                "finite/legacy publication has no regional preparation dependency");
        check(fixture.bridge.chunkSnapshot(0, 0) != null, "unbound publication still consumes synchronous snapshots");
        check(fixture.bridge.regionCacheMetrics().loads() == 0, "unbound publication never starts regional planning");
    }

    private static void expectPending(ScientificGenerationBridge bridge) {
        try { bridge.chunkSnapshot(REGION_CHUNK_X, 0); throw new AssertionError("missing regional plan consumed"); }
        catch (ScientificGenerationBridge.RegionalPlanPendingException expected) {
            check(expected.region().equals(REGION), "pending diagnostic identifies the missing region");
        }
    }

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
