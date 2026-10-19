package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.performance.SectionWritePermitsTest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

/** Model/write-loop regression, not proof of an actual chunk, mixin, light or game runtime. */
public final class ScientificNativeChunkFillTest {
    private static int assertions;

    public static void main(String[] args) {
        experimentalOptIn();
        exactNoiseSemantics();
        supportedCapabilities();
        compareEveryVoxelAndHeightmap();
        airOutputPreservesExistingStates();
        complete512Sections();
        absentSupportFailsBeforeWriting();
        revokedSnapshotsAndExceptionsDoNotComplete();
        storagePermitsInsideApprovalLeases();
        SectionWritePermitsTest.verify();
        multiLayerCannotUseHeightfieldWriter();
        System.out.println("SCIENTIFIC_NATIVE_CHUNK_FILL_OK assertions=" + assertions
                + " scope=approved_synthetic_snapshot_and_section_loop_not_actual_chunk_or_runtime");
    }


    private static void experimentalOptIn() {
        check(!ScientificNativeFillExperiment.parseEnabled(null), "unset experiment defaults off");
        check(!ScientificNativeFillExperiment.parseEnabled("false"), "explicit false disables experiment");
        check(ScientificNativeFillExperiment.parseEnabled("true"), "only explicit true enables experiment");
        for (String invalid : List.of("", "TRUE", "False", "1", "yes", " true", "true ", "\ntrue"))
            blocked("must be exactly true or false", () -> ScientificNativeFillExperiment.parseEnabled(invalid));

        String property = ScientificNativeFillExperiment.PROPERTY;
        String previous = System.getProperty(property);
        try {
            System.clearProperty(property);
            check(!ScientificNativeFillExperiment.enabled(), "runtime reads an unset opt-in as disabled");
            check(ScientificNativeFillExperiment.enabled(java.util.Optional.of(true)), "world option works without JVM property");
            check(!ScientificNativeChunkFill.fillIfApplicable(null, null, null, null, null, 0, 0),
                    "default path returns without touching generator, bridge or chunk");
            System.setProperty(property, "false");
            check(!ScientificNativeFillExperiment.enabled(), "runtime reads explicit false as disabled");
            check(!ScientificNativeChunkFill.fillIfApplicable(null, null, null, null, null, 0, 0),
                    "explicit false retains vanilla noise without experimental capability checks");
            System.setProperty(property, "true");
            check(ScientificNativeFillExperiment.enabled(), "runtime reads explicit true as enabled");
            check(!ScientificNativeFillExperiment.enabled(java.util.Optional.of(false)), "saved off overrides legacy JVM true");
            blocked("unsupported", () -> ScientificNativeChunkFill.requireSupported(capability("aquifers")));
            System.setProperty(property, "yes");
            check(ScientificNativeFillExperiment.enabled(java.util.Optional.of(true)), "explicit saved choice ignores malformed legacy property");
            check(!ScientificNativeFillExperiment.enabled(java.util.Optional.of(false)), "saved off ignores malformed legacy property");
            blocked("must be exactly true or false", ScientificNativeFillExperiment::enabled);
            blocked("must be exactly true or false",
                    () -> ScientificNativeChunkFill.fillIfApplicable(null, null, null, null, null, 0, 0));
        } finally {
            if (previous == null) System.clearProperty(property);
            else System.setProperty(property, previous);
        }
        check(java.util.Objects.equals(System.getProperty(property), previous), "test restores caller property");
    }

    private static void exactNoiseSemantics() {
        var source = new ExhibitSelection.Resource("fixture-rock", ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        var deposit = new SpatialMetreMaterialLedger.DepositLayer(5, 6,
                SpatialMetreMaterialLedger.DepositMaterial.CLAY, source, "fixture-deposit", "fixture-geometry");
        var column = new NativeMetreColumnSource.Column(6.75, 6, OptionalInt.of(10),
                "fixture", "fixture-approval", 4, List.of(deposit));
        check(column.density(6) > 0 && column.density(7) < 0, "exact integral density sign");
        check(ScientificNativeChunkFill.noiseMaterial(column.solidTopY(), 6, -1024)
                == ScientificNativeChunkFill.NoiseMaterial.STONE, "deposits remain stone at NOISE stage");
        check(column.waterAt(7) && ScientificNativeChunkFill.noiseMaterial(column.solidTopY(), 7, -1024)
                == ScientificNativeChunkFill.NoiseMaterial.AIR, "approved standing water is deferred to the feature stage");
        check(ScientificNativeChunkFill.noiseMaterial(-1500, -1500, -1024)
                == ScientificNativeChunkFill.NoiseMaterial.STONE, "negative-Y top remains solid");
        check(ScientificNativeChunkFill.noiseMaterial(-1500, -1499, -1024)
                == ScientificNativeChunkFill.NoiseMaterial.LAVA, "disabled aquifer preserves vanilla deep global lava");
        check(ScientificNativeChunkFill.noiseMaterial(-1500, -1025, -1024)
                == ScientificNativeChunkFill.NoiseMaterial.LAVA, "last global lava voxel below scientific sea");
        check(ScientificNativeChunkFill.noiseMaterial(-1500, -1024, -1024)
                == ScientificNativeChunkFill.NoiseMaterial.AIR, "scientific sea level itself is first air");
        check(ScientificNativeChunkFill.noiseMaterial(-100, -55, 63)
                == ScientificNativeChunkFill.NoiseMaterial.LAVA, "global fluid picker switches below -54");
        check(ScientificNativeChunkFill.noiseMaterial(-100, -54, 63)
                == ScientificNativeChunkFill.NoiseMaterial.WATER, "ordinary sea fluid begins at -54");
        check(ScientificNativeChunkFill.noiseMaterial(-100, 62, 63)
                == ScientificNativeChunkFill.NoiseMaterial.WATER, "global water is below its first-air level");
        check(ScientificNativeChunkFill.noiseMaterial(-100, 63, 63)
                == ScientificNativeChunkFill.NoiseMaterial.AIR, "global water excludes sea first-air voxel");
    }

    private static void supportedCapabilities() {
        ScientificNativeChunkFill.requireSupported(capability("supported"));
        check(ScientificNativeChunkFill.admitCapabilities(capability("supported"), true), "compatible saved world uses native fill");
        for (String changed : List.of("density", "minY", "height", "cellWidth", "cellHeight", "sea", "stone", "water", "aquifers",
                "ore", "blend", "structure", "debug")) {
            check(!ScientificNativeChunkFill.admitCapabilities(capability(changed), true), "saved world incompatibility returns before writes: " + changed);
            blocked("unsupported", () -> ScientificNativeChunkFill.requireSupported(capability(changed)));
            blocked("unsupported", () -> ScientificNativeChunkFill.admitCapabilities(capability(changed), false));
        }
        check(TallWorldSpec.HEIGHT / 16 == 512 && TallWorldSpec.MIN_Y == -2048
                && TallWorldSpec.MAX_BLOCK_Y == 6143, "storage remains 8192 blocks in 512 sections");
    }

    private static ScientificNativeChunkFill.Capabilities capability(String changed) {
        return new ScientificNativeChunkFill.Capabilities(!changed.equals("density"), changed.equals("minY") ? -2032 : -2048,
                changed.equals("height") ? 4096 : 8192, changed.equals("cellWidth") ? 8 : 4, changed.equals("cellHeight") ? 4 : 8,
                changed.equals("sea") ? 0 : -1024, !changed.equals("stone"), !changed.equals("water"),
                changed.equals("aquifers"), changed.equals("ore"), changed.equals("blend"),
                changed.equals("structure"), changed.equals("debug"));
    }

    private static void compareEveryVoxelAndHeightmap() {
        Fixture fixture = fixture(-48, -32, 3000, 16);
        ChunkColumnSnapshot snapshot = fixture.source().chunkSnapshot(-3, -2);
        var recording = new RecordingWriter();
        ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                writes -> recording.lease(snapshot, writes), recording);
        check(snapshot.chunkX() == -3 && snapshot.chunkZ() == -2 && snapshot.contains(-48, -32)
                && snapshot.contains(-33, -17) && !snapshot.contains(-32, -32), "negative chunk coordinates use floor division");
        int highest = Integer.MIN_VALUE;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int top = snapshot.column(x, z).solidTopY();
            highest = Math.max(highest, top);
            for (int y = -2048; y < 6144; y++) {
                var expected = referenceNoise(top, y, -1024);
                if (recording.at(x, y, z) != expected)
                    throw new AssertionError("NOISE voxel differs at " + x + "," + y + "," + z);
            }
            check(recording.worldSurface[z * 16 + x] == top + 1
                    && recording.oceanFloor[z * 16 + x] == top + 1, "exact WG heightmap tops");
        }
        check(recording.leases == (Math.floorDiv(highest, 16) - Math.floorDiv(-2048, 16) + 1),
                "only proven AIR output sections are skipped");
        check(recording.maxWritesInLease <= 4096 && recording.minSectionY == -2048
                && recording.maxSectionY < 6144, "all mutation batches remain one section");

        Fixture deep = fixture(-16, -16, -1500, 16);
        var deepSnapshot = deep.source().chunkSnapshot(-1, -1);
        var fluids = new RecordingWriter();
        ScientificNativeChunkFill.writeHeightfield(deepSnapshot, -1024,
                writes -> fluids.lease(deepSnapshot, writes), fluids);
        for (int y = -2048; y < 6144; y++)
            check(fluids.at(0, y, 0) == referenceNoise(-1500, y, -1024), "deep negative-Y noise occupancy");
        check(fluids.oceanFloor[0] == -1499 && fluids.worldSurface[0] == -1024,
                "ocean-floor excludes fluid while world-surface includes it");
    }

    private static ScientificNativeChunkFill.NoiseMaterial referenceNoise(int solidTopY, int y, int sea) {
        double density = solidTopY + .5 - y;
        if (density > 0) return ScientificNativeChunkFill.NoiseMaterial.STONE;
        int pickedLevel = y < Math.min(-54, sea) ? -54 : sea;
        if (y >= pickedLevel) return ScientificNativeChunkFill.NoiseMaterial.AIR;
        return y < Math.min(-54, sea) ? ScientificNativeChunkFill.NoiseMaterial.LAVA
                : ScientificNativeChunkFill.NoiseMaterial.WATER;
    }

    private static void airOutputPreservesExistingStates() {
        Fixture fixture = fixture(-16, 0, 3000, 16);
        ChunkColumnSnapshot snapshot = fixture.source().chunkSnapshot(-1, 0);
        var recording = new RecordingWriter();
        recording.seedFixture(0, 6143, 0, ScientificNativeChunkFill.NoiseMaterial.STONE);
        recording.seedFixture(1, 3007, 0, ScientificNativeChunkFill.NoiseMaterial.WATER);
        ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                writes -> recording.lease(snapshot, writes), recording);
        check(recording.at(0, 6143, 0) == ScientificNativeChunkFill.NoiseMaterial.STONE
                && recording.at(1, 3007, 0) == ScientificNativeChunkFill.NoiseMaterial.WATER,
                "AIR skips preserve states in skipped sections and partially occupied sections");
        check(recording.worldSurface[0] == 6144 && recording.oceanFloor[0] == 6144
                && recording.worldSurface[1] == 3008 && recording.oceanFloor[1] == 3000,
                "AIR skips never reset pre-existing WG heightmap tops");
    }

    private static void complete512Sections() {
        Fixture fixture = fixture(-16, 0, 6143, 16);
        ChunkColumnSnapshot snapshot = fixture.source().chunkSnapshot(-1, 0);
        var recording = new RecordingWriter();
        ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                writes -> recording.lease(snapshot, writes), recording);
        check(recording.leases == 512 && recording.minSectionY == -2048 && recording.maxSectionY == 6128,
                "all 512 sections are reachable without a shortened height envelope");
        check(recording.maxWritesInLease == ScientificNativeChunkFill.SECTION_VOLUME,
                "largest lease performs exactly 4096 block mutations");
        check(recording.at(0, 6143, 0) == ScientificNativeChunkFill.NoiseMaterial.STONE
                && recording.worldSurface[0] == 6144, "exclusive ceiling is represented exactly");
    }

    private static void absentSupportFailsBeforeWriting() {
        Fixture fixture = fixture(-16, -16, 3000, 15);
        ChunkColumnSnapshot snapshot = fixture.source().chunkSnapshot(-1, -1);
        var recording = new RecordingWriter();
        check(snapshot.isVoid(15, 0), "fixture has genuinely absent finite support");
        blocked("Outside", () -> ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                writes -> recording.lease(snapshot, writes), recording));
        check(recording.leases == 0 && recording.writes == 0, "missing support cannot become authorized air or a partial fill");
    }

    private static void revokedSnapshotsAndExceptionsDoNotComplete() {
        Fixture before = fixture(-16, 0, 3000, 16);
        ChunkColumnSnapshot stale = before.source().chunkSnapshot(-1, 0);
        before.revoke();
        var noWrites = new RecordingWriter();
        blocked("FAILED", () -> ScientificNativeChunkFill.writeHeightfield(stale, -1024,
                writes -> noWrites.lease(stale, writes), noWrites));
        check(noWrites.writes == 0 && noWrites.leases == 0, "revocation before fill performs no mutation");

        Fixture between = fixture(-16, 0, 3000, 16);
        ChunkColumnSnapshot snapshot = between.source().chunkSnapshot(-1, 0);
        var partial = new RecordingWriter();
        blocked("FAILED", () -> ScientificNativeChunkFill.writeHeightfield(snapshot, -1024, writes -> {
            partial.lease(snapshot, writes);
            between.revoke();
        }, partial));
        check(partial.leases == 1 && partial.writes > 0 && partial.writes <= 4096,
                "revocation between sections stops a partially filled chunk before successful return");

        Fixture after = fixture(-16, 0, -2033, 16);
        ChunkColumnSnapshot lastSnapshot = after.source().chunkSnapshot(-1, 0);
        var last = new RecordingWriter();
        blocked("FAILED", () -> ScientificNativeChunkFill.writeHeightfield(lastSnapshot, -1024, writes -> {
            last.lease(lastSnapshot, writes);
            if (last.minSectionY == -2048) after.revoke();
        }, last));
        check(last.minSectionY == -2048 && last.writes > 0, "revocation after the last write still prevents completion");

        Fixture failure = fixture(-16, 0, 3000, 16);
        ChunkColumnSnapshot failedSnapshot = failure.source().chunkSnapshot(-1, 0);
        var failed = new RecordingWriter();
        failed.failAtWrite = 17;
        blocked("injected write failure", () -> ScientificNativeChunkFill.writeHeightfield(failedSnapshot, -1024,
                writes -> failed.lease(failedSnapshot, writes), failed));
        check(!failed.inLease && failed.leases == 1 && failed.writes == 17,
                "write exceptions propagate and unwind the bounded lease");
        failure.revoke();
        blocked("FAILED", failedSnapshot::requireLive);
    }

    private static void multiLayerCannotUseHeightfieldWriter() {
        var spans = List.of(new ChunkColumnSnapshot.Interval(-2048, -1001,
                        ChunkColumnSnapshot.Occupancy.SUBSTRATE, null),
                new ChunkColumnSnapshot.Interval(-1000, -900, ChunkColumnSnapshot.Occupancy.AIR, null),
                new ChunkColumnSnapshot.Interval(-899, 0, ChunkColumnSnapshot.Occupancy.SUBSTRATE, null),
                new ChunkColumnSnapshot.Interval(1, 6143, ChunkColumnSnapshot.Occupancy.AIR, null));
        var model = ChunkColumnSnapshot.immutableIntervals(-1, -1, -2048, 6144,
                java.util.Collections.nCopies(256, spans));
        var recording = new RecordingWriter();
        blocked("Multi-layer", () -> ScientificNativeChunkFill.writeHeightfield(model, -1024,
                writes -> recording.lease(model, writes), recording));
        check(recording.leases == 0 && recording.writes == 0, "cavities cannot silently flatten through the heightfield path");
    }

    private static void storagePermitsInsideApprovalLeases() {
        Fixture fixture = fixture(-16, 0, -2033, 16);
        ChunkColumnSnapshot snapshot = fixture.source().chunkSnapshot(-1, 0);
        Object storage = new Object();
        CountDownLatch entered = new CountDownLatch(1), release = new CountDownLatch(1);
        AtomicReference<Throwable> failure = new AtomicReference<>();
        var holder = new CountingWriter(storage) {
            @Override public void beginSection(int firstY) {
                super.beginSection(firstY);
                if (sections.get() == 1) { entered.countDown(); await(release); }
            }
        };
        Thread first = new Thread(() -> {
            try { ScientificNativeChunkFill.writeHeightfield(snapshot, -1024, snapshot::withWriteLease, holder); }
            catch (Throwable error) { failure.set(error); }
        }, "native-fill-same-storage-holder");
        first.start();
        try {
            await(entered);
            var rejected = new CountingWriter(storage);
            blocked("active writer", () -> ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                    snapshot::withWriteLease, rejected));
            check(rejected.sections.get() == 0 && rejected.writes.get() == 0,
                    "same chunk owner rejects before selecting a section or updating shared heightmaps");
            var independent = new CountingWriter(new Object());
            ScientificNativeChunkFill.writeHeightfield(snapshot, -1024, snapshot::withWriteLease, independent);
            check(independent.writes.get() > 0 && first.isAlive(),
                    "different storage owner completes while another native callback holds its permit");
        } finally { release.countDown(); join(first); }
        check(failure.get() == null && holder.writes.get() > 0, "original fill finishes after contention");

        var fails = new CountingWriter(storage) {
            @Override public void write(int x, int y, int z, ScientificNativeChunkFill.NoiseMaterial material) {
                throw new IllegalStateException("injected storage failure");
            }
        };
        blocked("injected storage failure", () -> ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                snapshot::withWriteLease, fails));
        var recovered = new CountingWriter(storage);
        ScientificNativeChunkFill.writeHeightfield(snapshot, -1024, snapshot::withWriteLease, recovered);
        check(recovered.writes.get() > 0, "writer exception releases permit for same storage owner");

        var upgrade = new CountingWriter(storage) {
            @Override public void beginSection(int firstY) { fixture.revoke(); }
        };
        blocked("Cannot revoke approval", () -> ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                snapshot::withWriteLease, upgrade));
        check(upgrade.writes.get() == 0, "permit runs inside approval lease and cannot upgrade it to revocation");
        fixture.revoke();
        var expired = new CountingWriter(storage);
        blocked("FAILED", () -> ScientificNativeChunkFill.writeHeightfield(snapshot, -1024,
                snapshot::withWriteLease, expired));
        check(expired.sections.get() == 0 && expired.writes.get() == 0,
                "expired authority never acquires storage or performs writes");
    }

    private static class CountingWriter implements ScientificNativeChunkFill.SectionWriter {
        final Object storage;
        final AtomicInteger sections = new AtomicInteger(), writes = new AtomicInteger();
        CountingWriter(Object storage) { this.storage = storage; }
        @Override public Object storageOwner() { return storage; }
        @Override public void beginSection(int firstY) { sections.incrementAndGet(); }
        @Override public void write(int x, int y, int z, ScientificNativeChunkFill.NoiseMaterial material) {
            writes.incrementAndGet();
        }
    }

    private static void await(CountDownLatch latch) {
        try { if (!latch.await(10, TimeUnit.SECONDS)) throw new AssertionError("native permit latch timed out"); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new AssertionError(error); }
    }

    private static void join(Thread thread) {
        try { thread.join(10000); if (thread.isAlive()) throw new AssertionError("native permit writer did not finish"); }
        catch (InterruptedException error) { Thread.currentThread().interrupt(); throw new AssertionError(error); }
    }

    private static final class RecordingWriter implements ScientificNativeChunkFill.SectionWriter {
        final byte[] voxels = new byte[8192 * 256];
        final int[] oceanFloor = new int[256], worldSurface = new int[256];
        boolean inLease;
        int leases, writes, writesInLease, maxWritesInLease, failAtWrite = -1;
        int currentSectionY, minSectionY = Integer.MAX_VALUE, maxSectionY = Integer.MIN_VALUE;

        RecordingWriter() {
            java.util.Arrays.fill(oceanFloor, -2048);
            java.util.Arrays.fill(worldSurface, -2048);
        }
        void lease(ChunkColumnSnapshot snapshot, Runnable callback) {
            snapshot.withWriteLease(() -> {
                check(!inLease, "section leases do not nest");
                inLease = true; leases++; writesInLease = 0;
                try { callback.run(); }
                finally {
                    inLease = false;
                    maxWritesInLease = Math.max(maxWritesInLease, writesInLease);
                    check(writesInLease <= 4096, "bounded lease has at most 4096 mutations");
                }
            });
        }
        @Override public void beginSection(int firstY) {
            check(inLease && firstY % 16 == 0, "section/heightmap selection happens inside a lease");
            currentSectionY = firstY;
            minSectionY = Math.min(minSectionY, firstY); maxSectionY = Math.max(maxSectionY, firstY);
        }
        @Override public void write(int x, int y, int z, ScientificNativeChunkFill.NoiseMaterial material) {
            if (!inLease || y < currentSectionY || y >= currentSectionY + 16)
                throw new AssertionError("Unleased/out-of-section write");
            if (material == ScientificNativeChunkFill.NoiseMaterial.AIR)
                throw new AssertionError("Vanilla NOISE must not write AIR");
            writes++; writesInLease++;
            if (writes == failAtWrite) throw new IllegalStateException("injected write failure");
            seedFixture(x, y, z, material);
        }
        void seedFixture(int x, int y, int z, ScientificNativeChunkFill.NoiseMaterial material) {
            voxels[(y + 2048) * 256 + z * 16 + x] = (byte) (material.ordinal() + 1);
            int column = z * 16 + x;
            worldSurface[column] = Math.max(worldSurface[column], y + 1);
            if (material == ScientificNativeChunkFill.NoiseMaterial.STONE)
                oceanFloor[column] = Math.max(oceanFloor[column], y + 1);
        }
        ScientificNativeChunkFill.NoiseMaterial at(int x, int y, int z) {
            byte encoded = voxels[(y + 2048) * 256 + z * 16 + x];
            return encoded == 0 ? ScientificNativeChunkFill.NoiseMaterial.AIR
                    : ScientificNativeChunkFill.NoiseMaterial.values()[encoded - 1];
        }
    }

    private record Fixture(WorldRecipe world, ExhibitSelection.Contract contract,
                           ApprovedPlanProvider provider, NativeMetreColumnSource source) {
        void revoke() {
            provider.publishFailure(world, contract, new ExhibitSelection.Result(
                    ExhibitSelection.Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "fixture revoked"), "fixture revocation");
        }
    }

    private static Fixture fixture(int minX, int minZ, int maximumTop, int width) {
        var world = new WorldRecipe(1, 19L, "native-chunk-fill-fixture", "deps", "criteria",
                "fixture-only", "fixture-parents", -2048, 6144, 1, 1_000_000, 1000,
                List.of(new WorldRecipe.DomainSpec("synthetic-reader-fixture", 5)));
        var ids = world.accountingDomains().getFirst().planIds();
        var bindings = new ArrayList<NativeMetreColumnSource.Binding>();
        Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
        Map<String, String> witnesses = new HashMap<>();
        for (int i = 0; i < ids.size(); i++) {
            final int originX = minX + i * 32;
            var dry = StagedMetrePatch.sampleFinalDry((x, z) -> {
                int top = Math.max(-2048, maximumTop - Math.floorMod(x - originX + z - minZ, 17));
                return new StagedMetrePatch.DryColumn(top + .25, top + .25);
            }, "native-fill-fixture/" + originX + "/" + minZ + "/" + maximumTop,
                    new StagedMetrePatch.Bounds(originX, minZ, width, 16), 256);
            var binding = new NativeMetreColumnSource.Binding(ids.get(i), dry);
            bindings.add(binding);
            var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), i < 2,
                    "fixture", i < 2 ? "fixture-witness/" + binding.planId() : null,
                    Map.of(), Set.of(dry.geometryRelation()));
            pools.put(binding.planId(), List.of(new ExhibitSelection.Candidate(
                    "fixture-candidate/" + binding.planId(), binding.planId(), outcome, Set.of())));
            witnesses.put(binding.planId(), dry.witness().toString());
        }
        var contract = world.selectionContract(pools, Map.of(), 1);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", witnesses);
        return new Fixture(world, contract, provider, NativeMetreColumnSource.bind(world, contract, provider, bindings));
    }

    private static void blocked(String detail, Runnable action) {
        try { action.run(); throw new AssertionError("Expected rejection containing " + detail); }
        catch (IllegalArgumentException | IllegalStateException | UnsupportedOperationException expected) {
            check(expected.getMessage() != null && expected.getMessage().contains(detail), "expected rejection: " + expected);
        }
    }

    private static void check(boolean condition, String detail) {
        assertions++;
        if (!condition) throw new AssertionError(detail);
    }
}
