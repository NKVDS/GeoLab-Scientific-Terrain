package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;

/** Actual disk identity/reopen contracts. This is not a Minecraft save/reopen
 * test and does not turn the archived scientific inputs into approved output. */
public final class CausalWorldManifestTest {
    private static final long WORK = 16_000_000;
    private static int checks;

    static CausalWorldManifest fixture() {
        var m = CausalRockComponentCompiler.Manifest.from(CausalSedimentStockTraceTest.declaration(), Optional.empty());
        var water = new CausalConservativeWaterCompiler.Limits(CausalSedimentStockProjectionTest.limits(WORK),
                new SparseConservativeHydraulicDomain.Limits(4000, 10000, 8192, WORK),
                new SparseExactHydraulicTopology.Limits(4000, WORK),
                new SparseExactBasinStorage.Limits(4000, 10000, WORK),
                new SparseConservativeBasinWater.Limits(4000, 4000, 16, WORK));
        var limits = new CausalJointCapabilityCompiler.Limits(new CausalJointGeologicalCompiler.Limits(
                new NaturalJointGeologicalSupport.Limits(100, 1000, 4000, 10000, WORK), 2,
                new SparseSedimentStratigraphy.Limits(1000, 100000, 4000, WORK),
                new SparseSpatialSedimentStratigraphy.Limits(1000, 10000, 200000, WORK), water),
                new PlanningWorkGraph.Limits(20, 20));
        var declaration = new CausalJointCapabilityCompiler.Declaration(
                CausalJointCapabilityCompiler.Products.EVOLVED_SURFACE_AND_FINITE_WATER,
                ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE));
        var input = CausalRockManifestArchive.Inputs.jointCapabilitiesWithIntactRock(m, declaration,
                limits, new CausalJointCapabilityCompiler.IntactRockLimits(100_000, 100_000));
        var clock = new GlobalPrimalNaturalHistory.Recipe("explicit-disk-test-clock-v1",
                m.parentLimits().spacingMetres(),
                List.of(new GlobalPrimalNaturalHistory.Epoch("first", 1e-8, 1, true, true),
                        new GlobalPrimalNaturalHistory.Epoch("second", 2e-8, .5, true, true)),
                1e-8, 1, 1000, 0, .6, 1000, .2, 1e-9);
        return CausalWorldManifest.create(input, clock,
                new GlobalPrimalNaturalHistory.Limits(4096, 200000, 40000, WORK, 10000, 120000),
                new CausalNativeRepresentation.Declaration(CausalNativeRepresentation.VERSION,
                        CausalNativeRepresentation.SedimentDeclaration.unsortedProxy(
                                "explicit-unsorted-visual-test-v1", "minecraft:cobblestone")),
                new GlobalPrimalSourceTrace.Limits(1_000_000, 8192),
                new GlobalPrimalSedimentSurface.Policy(new GlobalPrimalSedimentSurface.Limits(1000, 200000, 8192, WORK),
                        new GlobalPrimalSedimentSurface.QueryLimits(200000, 8192, WORK, 1e-8, 1e-4, 16, 256)));
    }

    public static void main(String[] args) throws Exception {
        Files.createDirectories(Path.of("work", "causal-migration-tests"));
        var original = fixture(); byte[] bytes = original.write();
        var decoded = CausalWorldManifest.read(bytes);
        check(Arrays.equals(bytes, decoded.write()), "canonical complete input round trip");
        check(original.fingerprint().equals(decoded.fingerprint()) && original.seed() == decoded.seed(), "saved execution identity");
        check(original.clock().equals(decoded.clock()) && original.dependencies().equals(decoded.dependencies())
                && original.representation().equals(decoded.representation()) && original.spatialPolicy().equals(decoded.spatialPolicy())
                && original.sourceTraceLimits().equals(decoded.sourceTraceLimits()), "physical clock, source/spatial policies, dependency caps and explicit appearance persisted");
        check(Arrays.equals(CausalRockManifestArchive.write(original.inputs()), CausalRockManifestArchive.write(decoded.inputs())),
                "old input archive unchanged inside new world envelope");
        byte[] mutable = original.write(); mutable[0] ^= 1;
        check(Arrays.equals(bytes, original.write()), "encoded storage does not escape");
        for (int cut = 0; cut < bytes.length; cut++) {
            int length = cut;
            rejects(IllegalArgumentException.class, () -> CausalWorldManifest.read(Arrays.copyOf(bytes, length)));
        }
        byte[] trailing = Arrays.copyOf(bytes, bytes.length + 1);
        rejects(IllegalArgumentException.class, () -> CausalWorldManifest.read(trailing));
        byte[] unsupported = bytes.clone(); ByteBuffer.wrap(unsupported).putInt(4, 1);
        rejects(IllegalArgumentException.class, () -> CausalWorldManifest.read(unsupported));
        byte[] previousScratch = bytes.clone(); ByteBuffer.wrap(previousScratch).putInt(4, 2);
        rejects(IllegalArgumentException.class, () -> CausalWorldManifest.read(previousScratch));
        rejects(IllegalArgumentException.class, () -> CausalWorldManifest.read(new byte[CausalWorldManifest.MAX_BYTES + 1]));
        var changed = CausalWorldManifest.create(original.inputs(),
                new GlobalPrimalNaturalHistory.Recipe("different-saved-clock", original.clock().spacingMetres(),
                        original.clock().epochs(), original.clock().maximumStepYears(), original.clock().maximumDiffusivity(),
                        original.clock().maximumStreamErodibility(), original.clock().minimumPorosity(), original.clock().maximumPorosity(),
                        original.clock().dischargeCeilingCubicMetresPerSecond(), original.clock().cflFraction(), original.clock().relativeBalanceTolerance()),
                original.dependencies(), original.representation(), original.sourceTraceLimits(), original.spatialPolicy());
        check(!original.fingerprint().equals(changed.fingerprint()), "clock selection cannot silently change an existing world");
        var policy = original.spatialPolicy(); var observed = policy.observation();
        var changedPrecision = new GlobalPrimalSedimentSurface.Policy(policy.reconstruction(),
                new GlobalPrimalSedimentSurface.QueryLimits(observed.maximumSourceEntries(), observed.maximumRationalBits(),
                        observed.maximumWork(), observed.absoluteSolidErrorM3()/2, observed.absoluteMassErrorKg(),
                        observed.maximumDepth(), observed.maximumTerms()));
        check(!original.fingerprint().equals(CausalWorldManifest.create(original.inputs(), original.clock(), original.dependencies(),
                original.representation(), original.sourceTraceLimits(), changedPrecision).fingerprint()),
                "Source geometry precision cannot silently change a saved world");
        disk(original, changed); cancellation(original);
        System.out.println("CAUSAL_WORLD_MANIFEST_OK checks=" + checks
                + " explicit_model=true disk_reopen=true legacy_world_unchanged=true minecraft_reopen=false publication=false");
    }

    private static void disk(CausalWorldManifest manifest, CausalWorldManifest changed) throws Exception {
        Path root = Files.createTempDirectory(Path.of("work", "causal-migration-tests"), "causal-world-manifest-");
        Path world = root.resolve("new-isolated-world");
        try (var lease = CausalWorldManifestStore.createNewWorld(world, manifest)) {
            lease.requireMatches(manifest);
            check(Arrays.equals(Files.readAllBytes(world.resolve(CausalWorldManifestStore.FILE)), manifest.write()), "actual disk payload");
            rejects(IOException.class, () -> CausalWorldManifestStore.openExistingWorld(world));
            rejects(IOException.class, () -> CausalWorldManifestStore.createNewWorld(world, manifest));
            rejects(IllegalArgumentException.class, () -> lease.requireMatches(changed));
        }
        var closed = CausalWorldManifestStore.openExistingWorld(world, manifest); closed.close(); closed.close();
        rejects(IllegalStateException.class, closed::manifest);
        // A player edit/save payload is deliberately opaque to this store.
        byte[] player = {3, 7, 11, 13}; Files.write(world.resolve("level.dat"), player);
        try (var reopened = CausalWorldManifestStore.openExistingWorld(world)) {
            check(reopened.manifest().fingerprint().equals(manifest.fingerprint()), "reopen uses saved inputs, no UI defaults");
            check(Arrays.equals(player, Files.readAllBytes(world.resolve("level.dat"))), "opaque native save remains untouched");
        }
        rejects(IllegalArgumentException.class, () -> CausalWorldManifestStore.openExistingWorld(world, changed));
        try (var reopened = CausalWorldManifestStore.openExistingWorld(world, manifest)) { reopened.requireOpen(); }
        rejects(IOException.class, () -> CausalWorldManifestStore.createNewWorld(world, manifest));
        Path legacy = root.resolve("legacy-world"); Files.createDirectory(legacy); Files.write(legacy.resolve("level.dat"), player);
        rejects(IOException.class, () -> CausalWorldManifestStore.createNewWorld(legacy, manifest));
        rejects(IOException.class, () -> CausalWorldManifestStore.openExistingWorld(legacy));
        check(!Files.exists(legacy.resolve(CausalWorldManifestStore.FILE))
                && Arrays.equals(player, Files.readAllBytes(legacy.resolve("level.dat"))), "legacy world cannot be silently promoted");
        Path corrupt = root.resolve("corrupt-world");
        try (var lease = CausalWorldManifestStore.createNewWorld(corrupt, manifest)) { lease.requireOpen(); }
        Files.write(corrupt.resolve(CausalWorldManifestStore.FILE), new byte[]{1, 2, 3});
        rejects(IOException.class, () -> CausalWorldManifestStore.openExistingWorld(corrupt));
        Files.write(corrupt.resolve(CausalWorldManifestStore.FILE), manifest.write());
        try (var recovered = CausalWorldManifestStore.openExistingWorld(corrupt, manifest)) { recovered.requireOpen(); }
    }
    private static void cancellation(CausalWorldManifest manifest) throws Exception {
        Path directory = Files.createTempDirectory(Path.of("work", "causal-migration-tests"), "causal-cancel-").resolve("new");
        var seen = new AtomicInteger();
        rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(
                () -> seen.incrementAndGet() > 1, () -> {
                    try { CausalWorldManifestStore.createNewWorld(directory, manifest).close(); }
                    catch (IOException failure) { throw new RuntimeException(failure); }
                    return null;
                }));
        check(!Files.exists(directory.resolve(CausalWorldManifestStore.FILE)), "precommit cancellation leaves no saved executor");
        try (var retried = CausalWorldManifestStore.createNewWorld(directory, manifest)) { retried.requireOpen(); }
    }
    @FunctionalInterface private interface Checked { void run() throws Exception; }
    private static void rejects(Class<? extends Throwable> expected, Checked body) throws Exception {
        try { body.run(); throw new AssertionError("Expected " + expected.getSimpleName()); }
        catch (Throwable failure) {
            if (!expected.isInstance(failure)) throw new AssertionError("Unexpected failure", failure);
            checks++;
        }
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message); checks++;
    }
}
