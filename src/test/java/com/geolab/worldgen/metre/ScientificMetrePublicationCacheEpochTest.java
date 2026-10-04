package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

/** Deterministic derived-cache lifecycle; artificial native approval is fixture-only. */
public final class ScientificMetrePublicationCacheEpochTest {
    private record Fixture(WorldRecipe world, ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            ScientificMetrePublication publication, NativeMetreColumnSource source,
            List<NativeMetreColumnSource.Binding> bindings) {}
    private static int assertions;

    public static void main(String[] args) throws Exception {
        snapshotsRejectLatePreparation();
        observationsRejectLatePreparation();
        failedAuthorityCancelsObservationPreparation();
        failedAuthorityClearsDerivedCachesAndRejectsOldSnapshots();
        System.out.println("PUBLICATION_CACHE_EPOCH_OK assertions=" + assertions + " stage_only=true");
    }

    private static void snapshotsRejectLatePreparation() throws Exception {
        var f = fixture("snapshot-generation");
        var source = publicationSource(f.publication());
        var cache = chunkCache(source);
        var old = f.publication().chunkSnapshot(0, 0);
        long approvalEpoch = old.approvalEpoch();
        f.publication().invalidateDerivedCaches();
        Object key = chunkKey(source, 0, 0);
        long generation = cache.generation();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var leader = executor.submit(() -> cache.get(key, generation, () -> {
                entered.countDown(); await(release); return old;
            }));
            await(entered);
            var follower = executor.submit(() -> f.publication().chunkSnapshot(0, 0));
            awaitReaders(cache);
            f.publication().invalidateDerivedCaches();
            invalidated(follower);
            check(cache.activePreparations() == 1 && cache.retainedBytes() == 0,
                    "publication cascade revokes source flight without erasing actual work");
            var replacement = f.publication().chunkSnapshot(0, 0);
            check(replacement != old && replacement.approvalEpoch() == approvalEpoch,
                    "cache generation changes without inventing a new source approval epoch");
            blocked("invalidated", () -> cache.get(key, generation, () -> old));
            release.countDown();
            invalidated(leader);
            check(f.publication().chunkSnapshot(0, 0) == replacement && cache.activePreparations() == 0,
                    "late old source preparation cannot overwrite replacement");
            old.requireLive();
            check(old.column(4, 4).equals(replacement.column(4, 4)),
                    "cache eviction alone does not revoke immutable approved geometry");
        } finally { release.countDown(); }
    }

    private static void observationsRejectLatePreparation() throws Exception {
        var f = fixture("directory-generation");
        var index = index(f);
        var old = index.catalogue();
        var cache = directoryCache(index);
        index.invalidateDerivedCaches();
        long generation = cache.generation();
        String approval = f.source().approvalFingerprint();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var leader = executor.submit(() -> cache.get(approval, generation, () -> {
                entered.countDown(); await(release); return old;
            }));
            await(entered);
            var follower = executor.submit(index::catalogue);
            awaitReaders(cache);
            index.invalidateDerivedCaches();
            invalidated(follower);
            check(cache.activePreparations() == 1 && !index.isPrepared() && index.retainedBytes() == 0,
                    "directory invalidation clears ready memory but retains running observation work");
            blocked("Concurrent preparation budget", index::catalogue);
            release.countDown();
            invalidated(leader);
            var replacement = index.catalogue();
            check(replacement != old && index.catalogue() == replacement && cache.activePreparations() == 0,
                    "later directory generation prepares once after revoked work exits");
        } finally { release.countDown(); }
    }

    private static void failedAuthorityClearsDerivedCachesAndRejectsOldSnapshots() throws Exception {
        var f = fixture("failed-authority");
        var source = publicationSource(f.publication());
        var cache = chunkCache(source);
        var old = f.publication().chunkSnapshot(0, 0);
        var index = index(f);
        index.catalogue();
        check(cache.retainedBytes() > 0 && index.retainedBytes() > 0, "fixture populates actual derived caches");
        cache.invalidateAll();
        long generation = cache.generation();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var leader = executor.submit(() -> cache.get(chunkKey(source, 0, 0), generation, () -> {
                entered.countDown(); await(release); return old;
            }));
            await(entered);
            var follower = executor.submit(() -> f.publication().chunkSnapshot(0, 0));
            awaitReaders(cache);
            f.provider().publishFailure(f.world(), f.contract(), new ExhibitSelection.Result(
                    ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revoked"), "fixture revocation");
            blocked("FAILED", () -> f.publication().requireApproval(f.source().approvalFingerprint()));
            invalidated(follower);
            check(cache.activePreparations() == 1 && cache.retainedBytes() == 0,
                    "observed provider failure revokes in-flight source admission");
            blocked("FAILED", index::catalogue);
            check(!index.isPrepared() && index.retainedBytes() == 0,
                    "observed failed authority clears retained directory values");
            release.countDown();
            invalidated(leader);
            blocked("FAILED", old::requireLive);
            blocked("FAILED", () -> old.column(4, 4));
            blocked("FAILED", () -> f.publication().withChunkWriteLease(old,
                    () -> { throw new AssertionError("Revoked snapshot authorized writes"); }));
            blocked("FAILED", () -> f.publication().chunkSnapshot(0, 0));
            check(cache.retainedBytes() == 0 && cache.activePreparations() == 0,
                    "late failed-epoch preparation never resurrects retained geometry");
        } finally { release.countDown(); }
    }

    private static void failedAuthorityCancelsObservationPreparation() throws Exception {
        var f = fixture("directory-failed-authority");
        var index = index(f);
        var old = index.catalogue();
        var cache = directoryCache(index);
        index.invalidateDerivedCaches();
        var entered = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var leader = executor.submit(() -> cache.get(f.source().approvalFingerprint(), cache.generation(), () -> {
                entered.countDown(); await(release); return old;
            }));
            await(entered);
            var follower = executor.submit(index::catalogue);
            awaitReaders(cache);
            f.provider().publishFailure(f.world(), f.contract(), new ExhibitSelection.Result(
                    ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revoked"), "fixture revocation");
            blocked("FAILED", () -> index.requireSearchLabel("geolab:summit"));
            invalidated(follower);
            check(cache.activePreparations() == 1 && index.retainedBytes() == 0,
                    "observed failed directory authority revokes readers without forgetting running scan");
            release.countDown();
            invalidated(leader);
            blocked("FAILED", index::catalogue);
            check(!index.isPrepared() && cache.activePreparations() == 0,
                    "failed epoch cannot admit late catalogue or restart observations");
        } finally { release.countDown(); }
    }

    private static Fixture fixture(String name) {
        var world = new WorldRecipe(1, 19L, name, "deps", "criteria", "fixture-only", "fixture-parents",
                -2048, 6144, 1, 1_000_000, 1000, List.of(new WorldRecipe.DomainSpec("synthetic-reader-fixture", 5)));
        var bindings = new ArrayList<NativeMetreColumnSource.Binding>();
        var ids = world.accountingDomains().getFirst().planIds();
        for (int i = 0; i < ids.size(); i++)
            bindings.add(new NativeMetreColumnSource.Binding(ids.get(i), NativeMetreColumnSourceTest.patch(i * 32)));
        var contract = NativeMetreColumnSourceTest.contract(world, bindings);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", NativeMetreColumnSourceTest.witnesses(bindings));
        var source = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        var publication = ScientificMetrePublication.bind(TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                ScientificPlanningLifecycle.approved(world.fingerprint(), source.approvalFingerprint()), world, contract, provider, bindings);
        return new Fixture(world, contract, provider, publication, source, List.copyOf(bindings));
    }

    private static ObservationIndex index(Fixture f) {
        return new ObservationIndex(f.publication(), f.source().approvalFingerprint(),
                new ApprovedMetreCatalogue.Settings(1, 405, 16), List.of(), f.bindings());
    }

    // Rendezvous on the real private caches avoids introducing arbitrary loader hooks
    // into production approval/read paths. The public entry points join these flights.
    private static NativeMetreColumnSource publicationSource(ScientificMetrePublication publication) throws Exception {
        return (NativeMetreColumnSource) field(publication, "source");
    }
    @SuppressWarnings("unchecked")
    private static ByteBudgetSingleFlightCache<Object, ChunkColumnSnapshot> chunkCache(NativeMetreColumnSource source) throws Exception {
        return (ByteBudgetSingleFlightCache<Object, ChunkColumnSnapshot>) field(source, "chunks");
    }
    @SuppressWarnings("unchecked")
    private static ByteBudgetSingleFlightCache<String, ApprovedMetreCatalogue> directoryCache(ObservationIndex index) throws Exception {
        return (ByteBudgetSingleFlightCache<String, ApprovedMetreCatalogue>) field(index, "directory");
    }
    private static Object chunkKey(NativeMetreColumnSource source, int x, int z) {
        try {
            var handle = (ApprovedPlanProvider.ApprovalHandle) field(source, "approvalHandle");
            var type = Class.forName(NativeMetreColumnSource.class.getName() + "$ChunkKey");
            var constructor = type.getDeclaredConstructor(NativeMetreColumnSource.class, String.class, String.class,
                    String.class, long.class, int.class, int.class);
            constructor.setAccessible(true);
            return constructor.newInstance(source, handle.worldFingerprint(), handle.selectionFingerprint(),
                    handle.contractFingerprint(), handle.epoch(), x, z);
        } catch (ReflectiveOperationException failure) { throw new AssertionError(failure); }
        catch (Exception failure) { throw new AssertionError(failure); }
    }
    private static Object field(Object object, String name) throws Exception {
        var field = object.getClass().getDeclaredField(name);
        field.setAccessible(true);
        return field.get(object);
    }
    private static void awaitReaders(ByteBudgetSingleFlightCache<?, ?> cache) throws Exception {
        var method = ByteBudgetSingleFlightCache.class.getDeclaredMethod("waitingReaders");
        method.setAccessible(true);
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5);
        while ((int) method.invoke(cache) != 1) {
            if (System.nanoTime() >= deadline) throw new AssertionError("Timed out waiting for actual cache follower");
            Thread.onSpinWait();
        }
    }
    private static void invalidated(Future<?> future) throws Exception {
        try { future.get(5, TimeUnit.SECONDS); throw new AssertionError("Expected revoked preparation"); }
        catch (java.util.concurrent.ExecutionException expected) {
            check(expected.getCause() instanceof ByteBudgetSingleFlightCache.InvalidatedPreparationException,
                    "actual derived-cache follower/leader rejects revoked preparation: " + expected.getCause());
        }
    }
    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for preparation"); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
    }
    private static void blocked(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection: " + detail); }
        catch (IllegalStateException expected) { check(expected.getMessage().contains(detail), expected.toString()); }
    }
    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
