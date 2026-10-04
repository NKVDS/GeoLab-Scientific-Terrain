package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningLifecycle;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.TallWorldWorldMetadata;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.ScientificMetrePublication;
import com.geolab.worldgen.metre.ApprovedMetreCatalogue;
import com.geolab.worldgen.metre.MetrePeakRidgeCompiler;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.ChunkColumnSnapshot;
import com.geolab.worldgen.metre.ObservationIndex;
import com.geolab.worldgen.performance.ByteBudgetSingleFlightCache;
import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.function.BooleanSupplier;
import java.util.List;
import com.geolab.worldgen.height.ScientificPlanningBootstrap;
import net.minecraft.world.level.WorldGenLevel;

/**
 * Revision-4, native-metre generation hand-off. Never derives coverage from
 * legacy site occupancy or auto-approves a legacy bare-rock plan. Only exact
 * finite staged supports in a live complete publication authorize columns.
 * Substrate, funded typed deposit intervals and standing water come from exact
 * approved frozen witnesses; this bridge never invents deposits, fractures, ice or snow.
 */
public final class ScientificGenerationBridge {
    public static final int GENERATION_REVISION = 4;
    private final TallWorldWorldMetadata identity;
    private final ScientificPlanningLifecycle lifecycle;
    private final WorldRecipe world;
    private final String approval;

    public String approvalFingerprint() {
        requireCurrentApproval();
        return approval;
    }
    private final ScientificMetrePublication publication;
    private final ObservationIndex observationIndex;
    private MetreGenerationEvents.Lineage events;
    private volatile MetreGenerationEvents.Lineage publicationEvents;
    @FunctionalInterface
    public interface RegionalPlanSource {
        ScientificSpatialPublicationFactory.Prepared prepare(long seed, SeededV4PlanSource.RegionKey region);
    }
    private volatile RegionalPlanSource seededSource;
    private record RegionCacheKey(ScientificGenerationBridge owner, String recipe, String approval,
                                 SeededV4PlanSource.RegionKey region) {}
    public static final long REGION_CACHE_BYTES = 768L * 1024 * 1024;
    private final ByteBudgetSingleFlightCache<RegionCacheKey, ScientificGenerationBridge> regions =
            new ByteBudgetSingleFlightCache<>(REGION_CACHE_BYTES, 16, true, ScientificGenerationBridge::retainedBytesEstimate);

    void bindSeededRegions(SeededV4PlanSource source) {
        bindRegions(java.util.Objects.requireNonNull(source)::prepare);
    }
    void bindRegions(RegionalPlanSource source) {
        if (seededSource != null) throw new IllegalStateException("Native regional source already bound");
        seededSource = java.util.Objects.requireNonNull(source);
    }

    /** Seeded generation has no finite preview boundary. */
    public boolean isVoid(int x, int z) {
        requireCurrentApproval();
        return false;
    }

    /** Package-local preparation, before this bridge is exposed to world consumers. */
    void bindEvents(MetreGenerationEvents.Lineage selected) {
        if(events!=null)throw new IllegalStateException("Native publication events already bound");
        events=java.util.Objects.requireNonNull(selected);
    }
    public java.util.Optional<MetreGenerationEvents.Lineage> eventTree() {
        requireCurrentApproval();
        if (events == null) return java.util.Optional.empty();
        var ready = publicationEvents;
        if (ready == null) {
            var observed = observationIndex == null ? null : catalogue().eventTree().orElseThrow();
            ready = MetreGenerationEvents.publication(events, observed, approval);
            publicationEvents = ready;
        }
        requireCurrentApproval();
        return java.util.Optional.of(ready);
    }

    private ScientificGenerationBridge(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            String approval, ScientificMetrePublication publication, ObservationIndex observationIndex) {
        this.identity = identity; this.lifecycle = lifecycle; this.world = world;
        this.approval = approval; this.publication = publication;
        this.observationIndex = observationIndex;
    }

    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings) {
        return bind(identity, lifecycle, world, contract, provider, bindings, null);
    }

    /** Validate final source/provenance now; survey its exact final surface on first directory use. */
    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings, ApprovedMetreCatalogue.Settings observationSettings) {
        return bind(identity, lifecycle, world, contract, provider, bindings, observationSettings, List.of());
    }
    public static ScientificGenerationBridge bind(TallWorldWorldMetadata identity,
            ScientificPlanningLifecycle lifecycle, WorldRecipe world,
            ExhibitSelection.Contract contract, ApprovedPlanProvider provider,
            List<NativeMetreColumnSource.Binding> bindings, ApprovedMetreCatalogue.Settings observationSettings,
            List<MetrePeakRidgeCompiler.Result> peakRidges) {
        String environment = null;
        for (var binding : bindings) {
            var common = binding.dry().lineage().orElseThrow(() ->
                    new IllegalArgumentException("World V4 bindings require the shared regional datum"));
            if (common.environment().seed() != world.selectionRecipe().seed()
                    || (environment != null && !environment.equals(common.environment().fingerprint())))
                throw new IllegalArgumentException("World V4 bindings mix regional identities or seeds");
            environment = common.environment().fingerprint();
        }
        ScientificMetrePublication publication = ScientificMetrePublication.bind(
                identity, lifecycle, world, contract, provider, bindings);
        if (observationSettings == null && !peakRidges.isEmpty())
            throw new IllegalArgumentException("Native peak/ridge contexts need a bounded observation directory");
        ObservationIndex observationIndex = observationSettings == null ? null : new ObservationIndex(publication,
                lifecycle.approvalFingerprint(), observationSettings, peakRidges, bindings);
        return new ScientificGenerationBridge(identity, lifecycle, world,
                lifecycle.approvalFingerprint(), publication, observationIndex);
    }

    /** Bind from the actual server world and its saved provenance markers. */
    public static ScientificGenerationBridge bindForWorld(WorldGenLevel level,
            WorldRecipe world, ExhibitSelection.Contract contract,
            ApprovedPlanProvider provider, List<NativeMetreColumnSource.Binding> bindings) {
        if (level == null) throw new IllegalArgumentException("Missing scientific generation world");
        WorldContext context = worldContext(level);
        ScientificGenerationBridge bridge = bind(context.identity(), context.lifecycle(),
                world, contract, provider, bindings);
        bridge.requireSeed(level.getSeed());
        return bridge;
    }

    /** Attach this already-validated publication to the revision-4 density. */
    public void bindDensity(HornPeakDensityFunction density) {
        if (density == null) throw new IllegalArgumentException("Missing scientific density");
        density.bindScientificPublication(this);
    }

    public void requireSeed(long seed) {
        if (world.selectionRecipe().seed() != seed)
            throw new IllegalStateException("Scientific publication belongs to another world seed");
    }

    /** A publication cannot authorize material writes into an ordinary or old save. */
    public void requireWorld(TallWorldWorldMetadata actualIdentity,
                             ScientificPlanningLifecycle actualLifecycle) {
        if (actualIdentity == null || !identity.equals(actualIdentity))
            throw new IllegalStateException("Scientific generation requires the exact saved tall-world identity");
        actualIdentity.requireMatches(TallWorldSpec.scientificBareRock());
        if (actualLifecycle == null || !lifecycle.equals(actualLifecycle))
            throw new IllegalStateException("Scientific generation requires the active saved planning lifecycle");
        actualLifecycle.requireUsable(world.fingerprint(), approval);
    }

    /** Validate the live save markers immediately before a worldgen read. */
    public void requireWorld(WorldGenLevel level) {
        if (level == null) throw new IllegalStateException("Scientific generation world is missing");
        WorldContext context = worldContext(level);
        requireWorld(context.identity(), context.lifecycle());
        requireSeed(level.getSeed());
    }

    /** Bound chunk snapshots retain exact geometry; every read still checks the live epoch. */
    public NativeMetreColumnSource.Column column(int x, int z) {
        return chunkSnapshot(Math.floorDiv(x, 16), Math.floorDiv(z, 16)).columnAt(x, z);
    }

    public ChunkColumnSnapshot chunkSnapshot(int chunkX, int chunkZ) {
        requireCurrentApproval();
        int x = Math.toIntExact((long) chunkX * 16), z = Math.toIntExact((long) chunkZ * 16);
        ScientificGenerationBridge owner = seededSource != null && !SeededV4PlanSource.contains(x, z)
                ? region(SeededV4PlanSource.regionAt(x, z)) : this;
        var snapshot = owner.publication.chunkSnapshotForWorld(chunkX, chunkZ, this,
                this::requireCurrentApproval, publication::withWriteLease);
        requireCurrentApproval();
        return snapshot;
    }

    /** Wrap the actual writes, normally one section; never use this as a pre-write check. */
    public void withChunkWriteLease(ChunkColumnSnapshot snapshot, Runnable writes) {
        if (snapshot == null || writes == null) throw new IllegalArgumentException("Missing chunk writes/snapshot");
        snapshot.requireWorldOwner(this);
        // The snapshot retains its exact source epoch, even after LRU eviction.
        // Acquire anchor authority before child authority; neither protects a shared section palette.
        // Do not reprepare a region or await another future while holding a lease.
        try { publication.withWriteLease(() -> snapshot.withWriteLease(writes)); }
        catch (IllegalStateException failure) {
            // A callback failure is not proof of revoked authority.
            requireCurrentApproval();
            throw failure;
        }
    }

    /** Each cache entry owns its finite approval; the saved anchor never authorizes its columns. */
    private ScientificGenerationBridge region(SeededV4PlanSource.RegionKey key) {
        long generation = regions.generation();
        requireCurrentApproval();
        if (key.equals(new SeededV4PlanSource.RegionKey(0, 0))) return this;
        var cacheKey = new RegionCacheKey(this, world.fingerprint(), approval, key);
        ScientificGenerationBridge ready = regions.get(cacheKey, generation, () -> {
          try {
            long seed = world.selectionRecipe().seed();
            var plan = seededSource.prepare(seed, key);
            var local = ScientificPlanningLifecycle.planning(plan.frozen().world().fingerprint(),
                    ScientificPlanningBootstrap.pendingApproval(plan.frozen().world()));
            var child = ScientificPublicationBootstrap.preparePublication(seed, identity, local,
                    plan.frozen(), plan.candidates(), plan.observations(), plan.peakRidges());
            requireCurrentApproval();
            return child;
        } catch (RuntimeException rejected) {
            throw new IllegalStateException("Seeded V4 region blocked at " + key, rejected);
          }
        });
        requireCurrentApproval();
        try { ready.requireCurrentApproval(); }
        catch (IllegalStateException revokedChild) {
            regions.invalidate(cacheKey);
            throw revokedChild;
        }
        return ready;
    }

    public NearestLandformSearch.Result search(NearestLandformSearch.Query query, BooleanSupplier cancelled) {
        if (observationIndex == null)
            throw new IllegalStateException("Native publication has no bounded observation directory; no legacy search fallback");
        requireCurrentApproval();
        observationIndex.requireSearchLabel(query.label());
        if (seededSource != null) {
            var first = SeededV4PlanSource.regionAt((int)Math.floor(query.x() - query.radius()), (int)Math.floor(query.z() - query.radius()));
            var last = SeededV4PlanSource.regionAt((int)Math.floor(query.x() + query.radius()), (int)Math.floor(query.z() + query.radius()));
            long count = (long)(last.x() - first.x() + 1) * (last.z() - first.z() + 1);
            if (count > 6 || count > query.cellBudget())
                return new NearestLandformSearch.Result(NearestLandformSearch.Status.BUDGET_EXHAUSTED,
                        java.util.Optional.empty(), Double.NaN, 0);
            var directories = new java.util.ArrayList<ApprovedMetreCatalogue>();
            for (int rz = first.z(); rz <= last.z(); rz++) for (int rx = first.x(); rx <= last.x(); rx++) {
                if (cancelled.getAsBoolean())
                    return new NearestLandformSearch.Result(NearestLandformSearch.Status.CANCELLED,
                            java.util.Optional.empty(), Double.NaN, directories.size());
                var child = region(new SeededV4PlanSource.RegionKey(rx, rz));
                var directory = child.catalogue();
                directory.requireApproval(child.approval);
                directory.requireSearchLabel(query.label());
                directories.add(directory);
            }
            return new NearestLandformSearch(64).search(query, cell -> {
                var targets = new java.util.ArrayList<NearestLandformSearch.Target>();
                for (var directory : directories) targets.addAll(directory.targets(cell));
                return targets;
            }, cancelled);
        }
        return catalogue().search(query, cancelled);
    }

    public int defaultSearchRadius(double x, double z, int maximumRadius) {
        return defaultSearchRadius(x,z,maximumRadius,"geolab:summit");
    }
    public int defaultSearchRadius(double x, double z, int maximumRadius, String label) {
        if (observationIndex == null) throw new IllegalStateException("Native publication has no observation directory");
        requireCurrentApproval();
        if (seededSource != null) {
            requireSearchLabel(label);
            return Math.min(maximumRadius, 512);
        }
        return catalogue().defaultRadius(x, z, maximumRadius, label);
    }

    public void requireSearchLabel(String label) {
        if (observationIndex == null) throw new IllegalStateException("Native publication has no observation directory");
        observationIndex.requireSearchLabel(label);
    }

    public List<ApprovedMetreCatalogue.Observation> observations() {
        return catalogue().observations();
    }

    private ApprovedMetreCatalogue catalogue() {
        if (observationIndex == null) throw new IllegalStateException("Native publication has no observation directory");
        requireCurrentApproval();
        var ready = observationIndex.catalogue();
        requireCurrentApproval();
        return ready;
    }
    private void requireCurrentApproval() {
        try { publication.requireApproval(approval); }
        catch (IllegalStateException revoked) {
            invalidateDerivedCaches();
            throw revoked;
        }
    }
    /** Called outside approval write-lock callbacks. A captured old regional
     * flight cannot commit after this cascade; running work keeps its slot. */
    public void invalidateDerivedCaches() {
        regions.invalidateAll();
        publication.invalidateDerivedCaches();
        if (observationIndex != null) observationIndex.invalidateDerivedCaches();
        publicationEvents = null;
    }
    public boolean observationIndexPrepared() { return observationIndex != null && observationIndex.isPrepared(); }
    public long cachedRegionBytes() { return regions.retainedBytes(); }
    private long retainedBytesEstimate() {
        // Reserve bounded observation capacity before the directory is built, so
        // its later materialization cannot silently exceed the region cache weight.
        long directoryReserve = observationIndex == null ? 0 : ObservationIndex.DIRECTORY_CACHE_BYTES;
        return Math.addExact(publication.retainedBytesEstimate(), directoryReserve);
    }

    private static WorldContext worldContext(WorldGenLevel level) {
        Object data = level.getLevel().getLevelData();
        if (!(data instanceof TallWorldIdentityAccess identityAccess)
                || !(data instanceof ScientificPlanningAccess planningAccess))
            throw new IllegalStateException("Scientific generation requires the saved tall-world identity and planning lifecycle");
        TallWorldWorldMetadata identity = identityAccess.geolab$tallIdentity().orElseThrow(
                () -> new IllegalStateException("Scientific generation requires a saved tall-world identity"));
        ScientificPlanningLifecycle lifecycle = planningAccess.geolab$scientificPlanningLifecycle().orElseThrow(
                () -> new IllegalStateException("Scientific generation requires a saved planning lifecycle"));
        return new WorldContext(identity, lifecycle);
    }

    private record WorldContext(TallWorldWorldMetadata identity,
                                ScientificPlanningLifecycle lifecycle) {}
}
