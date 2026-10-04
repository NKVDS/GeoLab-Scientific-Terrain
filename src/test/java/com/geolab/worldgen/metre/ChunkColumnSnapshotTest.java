package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.concurrent.atomic.AtomicInteger;

/** Exact tall snapshots and live authority; synthetic approval is stage-only evidence. */
public final class ChunkColumnSnapshotTest {
    private record Fixture(WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, NativeMetreColumnSource source,
            ScientificMetrePublication publication, List<NativeMetreColumnSource.Binding> bindings) {}
    private static int assertions;

    public static void main(String[] args) throws Exception {
        var fixture = fixture("snapshot-fixture");
        exactTallDensityAndIntervals(fixture);
        concurrentAndIsolatedCaches(fixture);
        concurrentIndependentWriteLeases(fixture);
        lazyDirectory(fixture);
        multiLayerModel();
        reentrantRevocationIsRejected();
        leaseSurvivesSnapshotEviction();
        revocationBoundary(fixture);
        System.out.println("CHUNK_COLUMN_SNAPSHOT_OK assertions=" + assertions + " height=8192 stage_only=true");
    }

    private static void exactTallDensityAndIntervals(Fixture fixture) {
        long direct = 1, cached = 1;
        for (int chunkX : new int[] {-2, 0}) {
            var snapshot = fixture.source().chunkSnapshot(chunkX, -1);
            check(snapshot.representation() == ChunkColumnSnapshot.Representation.HEIGHTFIELD,
                    "source snapshot is an exact heightfield");
            check(snapshot.minY() == -2048 && snapshot.maxYExclusive() == 6144, "full scientific height is retained");
            for (int z = -16; z < 0; z++) for (int x = chunkX * 16; x < chunkX * 16 + 16; x++) {
                var column = fixture.source().column(x, z);
                check(snapshot.columnAt(x, z).equals(column), "negative/full coordinates match approved direct columns");
                var intervals = snapshot.intervals(Math.floorMod(x, 16), Math.floorMod(z, 16));
                int next = snapshot.minY();
                for (var interval : intervals) {
                    check(interval.minY() == next, "occupancy intervals are contiguous");
                    next = interval.maxY() + 1;
                }
                check(next == snapshot.maxYExclusive(), "intervals exactly cover the tall envelope");
                for (int y = snapshot.minY(); y < snapshot.maxYExclusive(); y++) {
                    direct = direct * 31 + Double.doubleToLongBits(column.density(y));
                    cached = cached * 31 + Double.doubleToLongBits(snapshot.density(x, y, z));
                }
                for (var interval : intervals) {
                    if (interval.occupancy() == ChunkColumnSnapshot.Occupancy.WATER) {
                        check(column.waterAt(interval.minY()) && column.waterAt(interval.maxY())
                                && !column.waterAt(interval.minY() - 1) && !column.waterAt(interval.maxY() + 1),
                                "water interval matches exact frozen occupancy boundaries");
                    } else if (interval.occupancy() == ChunkColumnSnapshot.Occupancy.DEPOSIT) {
                        check(column.deposits().stream().anyMatch(layer -> layer.minY() == interval.minY()
                                        && layer.maxY() == interval.maxY() && layer.material() == interval.material()),
                                "deposit interval retains approved material and boundaries");
                    }
                }
            }
            check(snapshot.hasOccupiedY(-2048, -2032) && !snapshot.hasOccupiedY(6000, 6016),
                    "occupied and high AIR-only sections are distinguished exactly");
            check(!snapshot.isVoid(0, 0), "source support is not void");
        }
        check(direct == cached, "8192-layer density checksum equals the former per-column path");
        var wet = fixture.source().chunkSnapshot(-2, -1).column(4, 4);
        check(wet.waterFirstAirY().isPresent(), "fixture exercises standing water");
        var deposit = fixture.source().chunkSnapshot(0, -1).column(4, 4);
        check(deposit.deposits().size() == 1 && deposit.solidTopY() == deposit.substrateTopY() + 2,
                "fixture exercises funded solid deposit occupancy");
        var empty = fixture.source().chunkSnapshot(-3, -1);
        check(empty.isVoid(0, 0) && empty.highestOccupiedY() == -2049
                        && !empty.hasOccupiedY(-2048, 6144), "unsupported chunk is proven empty without fabricated terrain");
        check(empty.density(-48, 0, -16) < 0, "void density is empty");
        blocked("Outside", () -> empty.column(0, 0));
        blocked("another chunk", () -> fixture.source().chunkSnapshot(-2, -1).columnAt(-16, -16));
    }

    private static void concurrentAndIsolatedCaches(Fixture fixture) throws Exception {
        try (var executor = Executors.newFixedThreadPool(12)) {
            var readers = new ArrayList<java.util.concurrent.Future<ChunkColumnSnapshot>>();
            for (int i = 0; i < 24; i++) readers.add(executor.submit(() -> fixture.source().chunkSnapshot(2, -1)));
            var expected = readers.getFirst().get(5, TimeUnit.SECONDS);
            for (var reader : readers) check(reader.get(5, TimeUnit.SECONDS) == expected, "concurrent chunk readers share one snapshot");
            check(fixture.source().cachedChunkBytes() <= NativeMetreColumnSource.CHUNK_CACHE_BYTES,
                    "retained chunk weight stays within budget");
            var other = fixture("snapshot-fixture");
            var equalGeometry = other.source().chunkSnapshot(2, -1);
            check(equalGeometry != expected && equalGeometry.column(0, 0).equals(expected.column(0, 0)),
                    "same seed and geometry do not share source/cache ownership");
            blocked("another source", () -> fixture.source().requireOwnSnapshot(equalGeometry));
            var differentWorld = fixture("other-snapshot-world");
            check(!differentWorld.source().chunkSnapshot(2, -1).recipeFingerprint().equals(expected.recipeFingerprint()),
                    "different world recipe cannot collide in snapshot scope");
            var worldOwner = new Object();
            var tagged = fixture.publication().chunkSnapshotForWorld(2, -1, worldOwner);
            tagged.requireWorldOwner(worldOwner);
            blocked("another world", () -> tagged.requireWorldOwner(new Object()));
            blocked("another source", () -> other.publication().withChunkWriteLease(tagged, () -> {}));
        }
    }

    private static void concurrentIndependentWriteLeases(Fixture fixture) throws Exception {
        var first = fixture.publication().chunkSnapshot(-2, -1);
        var second = fixture.publication().chunkSnapshot(0, -1);
        var writing = new CountDownLatch(2);
        var release = new CountDownLatch(1);
        var writes = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(2)) {
            try {
                var firstWriter = executor.submit(() -> fixture.publication().withChunkWriteLease(first, () -> {
                    writing.countDown(); await(release); first.column(4, 4); writes.incrementAndGet();
                }));
                var secondWriter = executor.submit(() -> fixture.publication().withChunkWriteLease(second, () -> {
                    writing.countDown(); await(release); second.column(4, 4); writes.incrementAndGet();
                }));
                await(writing);
                check(writes.get() == 0, "independent chunk callbacks both enter before either completes");
                release.countDown();
                firstWriter.get(5, TimeUnit.SECONDS); secondWriter.get(5, TimeUnit.SECONDS);
                check(writes.get() == 2, "shared approval does not serialize independent chunk callbacks");
            } finally { release.countDown(); }
        }
    }

    private static void lazyDirectory(Fixture fixture) throws Exception {
        var index = new ObservationIndex(fixture.publication(), fixture.source().approvalFingerprint(),
                new ApprovedMetreCatalogue.Settings(1, 1280, 16), List.of(), fixture.bindings());
        check(!index.isPrepared() && index.retainedBytes() == 0, "directory construction is lazy");
        index.requireSearchLabel("geolab:standing_water");
        check(!index.isPrepared(), "label validation does not scan terrain");
        blocked("no observation criterion", () -> index.requireSearchLabel("unknown"));
        try (var executor = Executors.newFixedThreadPool(4)) {
            var readers = new ArrayList<java.util.concurrent.Future<ApprovedMetreCatalogue>>();
            for (int i = 0; i < 4; i++) readers.add(executor.submit(index::catalogue));
            var catalogue = readers.getFirst().get(5, TimeUnit.SECONDS);
            for (var reader : readers) check(reader.get(5, TimeUnit.SECONDS) == catalogue, "directory is prepared once and shared");
            check(index.isPrepared() && index.retainedBytes() > 0, "prepared exact directory is accounted");
            check(catalogue.observations().stream().anyMatch(observation -> observation.target().labels().contains("geolab:standing_water")),
                    "lazy catalogue retains actual approved water observations");
        }
        blocked("observation budget", () -> new ObservationIndex(fixture.publication(), fixture.source().approvalFingerprint(),
                new ApprovedMetreCatalogue.Settings(1, 1279, 16), List.of(), fixture.bindings()));
    }

    private static void multiLayerModel() {
        var columns = new ArrayList<List<ChunkColumnSnapshot.Interval>>();
        for (int i = 0; i < 256; i++) columns.add(List.of());
        columns.set(0, List.of(span(-32, -17, ChunkColumnSnapshot.Occupancy.SUBSTRATE),
                span(-16, -1, ChunkColumnSnapshot.Occupancy.AIR),
                span(0, 15, ChunkColumnSnapshot.Occupancy.SUBSTRATE),
                span(16, 31, ChunkColumnSnapshot.Occupancy.AIR)));
        columns.set(1, List.of(span(-32, -17, ChunkColumnSnapshot.Occupancy.SUBSTRATE),
                span(-16, -1, ChunkColumnSnapshot.Occupancy.WATER),
                span(0, 15, ChunkColumnSnapshot.Occupancy.SUBSTRATE),
                span(16, 31, ChunkColumnSnapshot.Occupancy.AIR)));
        var snapshot = ChunkColumnSnapshot.immutableIntervals(-1, -1, -32, 32, columns);
        columns.clear();
        check(snapshot.representation() == ChunkColumnSnapshot.Representation.MULTI_LAYER, "multi-layer model is not silently relabelled");
        check(snapshot.density(-16, -8, -16) < 0 && snapshot.density(-16, 4, -16) > 0,
                "cavity below a solid roof has negative density");
        check(snapshot.density(-15, -8, -16) < 0 && snapshot.density(-15, 4, -16) > 0,
                "water below a solid roof is not solid density");
        check(snapshot.hasOccupiedY(-16, 0) && !snapshot.hasOccupiedY(16, 32)
                        && snapshot.highestOccupiedY() == 15, "water occupancy and exact empty top sections are retained");
        check(snapshot.isVoid(2, 0) && !snapshot.isVoid(0, 0), "empty multi-layer columns remain void");
        try { snapshot.requireHeightfield(); throw new AssertionError("Expected heightfield dispatch rejection"); }
        catch (UnsupportedOperationException expected) { check(expected.getMessage().contains("Multi-layer"), "unsupported dispatch is explicit"); }
        blocked("Unapproved", () -> snapshot.withWriteLease(() -> { throw new AssertionError("World writes must not run"); }));
    }

    private static ChunkColumnSnapshot.Interval span(int min, int max, ChunkColumnSnapshot.Occupancy kind) {
        return new ChunkColumnSnapshot.Interval(min, max, kind, null);
    }

    private static void revocationBoundary(Fixture fixture) throws Exception {
        var snapshot = fixture.publication().chunkSnapshot(-2, -1);
        var index = new ObservationIndex(fixture.publication(), fixture.source().approvalFingerprint(),
                new ApprovedMetreCatalogue.Settings(1, 1280, 16), List.of(), fixture.bindings());
        var catalogue = index.catalogue();
        var writing = new CountDownLatch(1);
        var release = new CountDownLatch(1);
        var revoking = new CountDownLatch(1);
        var writes = new AtomicInteger();
        try (var executor = Executors.newFixedThreadPool(2)) {
            var writer = executor.submit(() -> fixture.publication().withChunkWriteLease(snapshot, () -> {
                writing.countDown(); await(release); snapshot.column(4, 4); writes.incrementAndGet();
            }));
            await(writing);
            var revoker = executor.submit(() -> {
                revoking.countDown();
                fixture.provider().publishFailure(fixture.world(), fixture.contract(),
                        new ExhibitSelection.Result(ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "revoked fixture"),
                        "revoked fixture");
            });
            await(revoking);
            try { revoker.get(100, TimeUnit.MILLISECONDS); throw new AssertionError("Revocation passed an active write lease"); }
            catch (TimeoutException expected) { check(true, "revocation waits for the actual writes boundary"); }
            release.countDown();
            writer.get(5, TimeUnit.SECONDS); revoker.get(5, TimeUnit.SECONDS);
            check(writes.get() == 1, "accepted writer completes before revocation");
            blocked("FAILED", () -> snapshot.column(4, 4));
            blocked("FAILED", () -> fixture.source().chunkSnapshot(-2, -1));
            blocked("FAILED", () -> fixture.publication().withChunkWriteLease(snapshot, writes::incrementAndGet));
            blocked("FAILED", () -> snapshot.withWriteLease(writes::incrementAndGet));
            blocked("FAILED", index::catalogue);
            blocked("same live approval", catalogue::observations);
            check(writes.get() == 1, "cached stale snapshots never permit later writes");
        } finally { release.countDown(); }
    }

    private static void reentrantRevocationIsRejected() {
        var fixture = fixture("reentrant-lease-fixture");
        var snapshot = fixture.publication().chunkSnapshot(-2, -1);
        fixture.publication().withChunkWriteLease(snapshot, () -> {
            blocked("active write lease", () -> revoke(fixture));
            snapshot.column(4, 4);
        });
        blocked("callback failure", () -> snapshot.withWriteLease(() -> { throw new IllegalStateException("callback failure"); }));
        revoke(fixture);
        blocked("FAILED", snapshot::requireLive);
    }

    private static void leaseSurvivesSnapshotEviction() {
        var fixture = fixture("eviction-lease-fixture");
        var retained = fixture.publication().chunkSnapshot(-2, -1);
        for (int x = 20; x < 2220; x++) fixture.publication().chunkSnapshot(x, -1);
        check(fixture.publication().chunkSnapshot(-2, -1) != retained,
                "source LRU actually evicts the old chunk snapshot");
        var writes = new AtomicInteger();
        fixture.publication().withChunkWriteLease(retained, writes::incrementAndGet);
        check(writes.get() == 1, "evicted snapshot retains its exact live source authority");
        revoke(fixture);
        blocked("FAILED", () -> retained.withWriteLease(writes::incrementAndGet));
        check(writes.get() == 1, "evicted retained source authority still rejects revocation");
    }

    private static void revoke(Fixture fixture) {
        fixture.provider().publishFailure(fixture.world(), fixture.contract(),
                new ExhibitSelection.Result(ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "revoked fixture"),
                "revoked fixture");
    }

    private static Fixture fixture(String id) {
        var world = new WorldRecipe(1, 19L, id, "deps", "criteria", "fixture-only", "fixture-parents",
                -2048, 6144, 1, 1_000_000, 1000, List.of(new WorldRecipe.DomainSpec("fixture", 5)));
        var ids = world.accountingDomains().getFirst().planIds();
        var bindings = new ArrayList<NativeMetreColumnSource.Binding>();
        for (int i = 0; i < 5; i++) {
            int minX = -32 + i * 32;
            var dry = StagedMetrePatch.sampleFinalDry((x, z) -> {
                int localX = x - minX, localZ = z + 16;
                double surface = localZ == 4 && localX >= 7 ? 3005
                        : localX >= 2 && localX <= 6 && localZ >= 2 && localZ <= 6 ? 3000 : 3012;
                return new StagedMetrePatch.DryColumn(surface + 20, surface);
            }, "snapshot-dry/" + minX, new StagedMetrePatch.Bounds(minX, -16, 16, 16), 256);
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
            pools.put(binding.planId(), List.of(new ExhibitSelection.Candidate("candidate/" + binding.planId(), binding.planId(), outcome, java.util.Set.of())));
            witnesses.put(binding.planId(), binding.hydrology() == null ? binding.dry().witness().toString() : binding.hydrology().witness().toString());
        }
        var contract = world.selectionContract(pools, new MetreErosionInventory(sources).supplies(), 1);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", witnesses);
        var source = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        var publication = ScientificMetrePublication.bind(TallWorldWorldMetadata.from(TallWorldSpec.scientificBareRock()),
                ScientificPlanningLifecycle.approved(world.fingerprint(), source.approvalFingerprint()), world, contract, provider, bindings);
        return new Fixture(world, contract, provider, source, publication, List.copyOf(bindings));
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(5, TimeUnit.SECONDS)) throw new AssertionError("Timed out waiting for test rendezvous"); }
        catch (InterruptedException failure) { Thread.currentThread().interrupt(); throw new AssertionError(failure); }
    }
    private static void blocked(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection: " + detail); }
        catch (IllegalArgumentException | IllegalStateException expected) { check(expected.getMessage().contains(detail), expected.toString()); }
    }
    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
