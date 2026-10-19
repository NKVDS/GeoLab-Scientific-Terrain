package com.geolab.worldgen;

import com.geolab.worldgen.metre.*;
import java.util.ArrayList;
import java.util.List;

/**
 * The production V4 seed adapter.  The compiler APIs deliberately consume
 * measured proposals, so this class is the deterministic proposal layer that
 * turns a world seed and the saved module recipe into those proposals.
 *
 * Each region is compiled at its own global coordinates. Shared controls use
 * one global seed function, so neighbouring regions sample the same host field.
 */
public final class SeededV4PlanSource implements ScientificSpatialPublicationFactory.PlanSource {
    public static final String VERSION = "seeded-v4-regions-v2";
    public static final StagedMetrePatch.Bounds SUPPORT = new StagedMetrePatch.Bounds(-1024, -512, 2048, 1024);
    private static final int SLOT_COUNT = 10;
    private final ScientificGenerationOptions options;
    private ScientificSpatialPublicationFactory.Prepared cached;
    private long cachedSeed = Long.MIN_VALUE;

    public SeededV4PlanSource() { this(ScientificGenerationOptions.defaultOptions()); }
    public SeededV4PlanSource(ScientificGenerationOptions options) {
        this.options = options == null ? ScientificGenerationOptions.defaultOptions() : options;
        if (this.options.revision() != 4) throw new IllegalArgumentException("Seeded V4 source requires revision 4");
    }
    public ScientificGenerationOptions options() { return options; }
    @Override public boolean routesSavedProfiles() { return true; }
    @Override public java.util.Optional<ScientificGenerationBridge.RegionalPlanSource> regionalSource() {
        return java.util.Optional.of(this::prepare);
    }
    public static boolean contains(int x, int z) { return x >= SUPPORT.minX() && z >= SUPPORT.minZ()
            && x < SUPPORT.minX() + SUPPORT.width() && z < SUPPORT.minZ() + SUPPORT.depth(); }
    public record RegionKey(int x, int z) {}
    public static RegionKey regionAt(int x, int z) {
        return new RegionKey(Math.toIntExact(Math.floorDiv((long)x - SUPPORT.minX(), SUPPORT.width())),
                Math.toIntExact(Math.floorDiv((long)z - SUPPORT.minZ(), SUPPORT.depth())));
    }
    public static StagedMetrePatch.Bounds support(RegionKey key) {
        return new StagedMetrePatch.Bounds(Math.toIntExact((long)SUPPORT.minX() + (long)key.x() * SUPPORT.width()),
                Math.toIntExact((long)SUPPORT.minZ() + (long)key.z() * SUPPORT.depth()), SUPPORT.width(), SUPPORT.depth());
    }

    @Override public synchronized ScientificSpatialPublicationFactory.Prepared prepare(long seed) {
        if (cached != null && cachedSeed == seed) return cached;
        cached = prepare(seed, new RegionKey(0, 0));
        cachedSeed = seed;
        return cached;
    }
    public ScientificSpatialPublicationFactory.Prepared prepare(long seed, RegionKey region) {
        var support = support(region);
        var reference = MetreRegionalEnvironment.Reference.scientific();
        var grid = new MetreRegionalEnvironment.Grid(support.minX() - 16, support.minZ() - 16,
                131, 67, 16);
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for (int iz = 0; iz < grid.depth(); iz++) for (int ix = 0; ix < grid.width(); ix++) {
            double x = grid.minX() + ix * 16, z = grid.minZ() + iz * 16;
            double y = options.enabled(ScientificGenerationOptions.Module.REGIONAL) ? 700 + 1800 * ridge(seed, x, z) : 700;
            controls.add(new MetreRegionalEnvironment.Control(reference.altitude(y), .7, .4, .2,
                    .3, 0, .8, 18, .0065, 1e-7, .2, 0));
        }
        String recipeVersion = VERSION + "/" + options.encode() + "/region/" + region.x() + "/" + region.z();
        var common = MetreRegionalEnvironment.freeze(seed, recipeVersion, reference, grid, controls, 4096);
        var slots = new ArrayList<SpatialMetrePlanCompiler.Slot>();
        var candidates = new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        var sources = new ArrayList<MetreErosionInventory.Source>();
        var peaks = new ArrayList<MetrePeakRidgeCompiler.Result>();
        var compiledModules = new java.util.EnumMap<ScientificGenerationOptions.Module, Integer>(ScientificGenerationOptions.Module.class);
        for (int i = 0; i < SLOT_COUNT; i++) {
            int start = i * support.width() / SLOT_COUNT;
            int end = (i + 1) * support.width() / SLOT_COUNT;
            var bounds = new StagedMetrePatch.Bounds(support.minX() + start, support.minZ(), end - start, support.depth());
            int slotColumns = bounds.width() * bounds.depth();
            String id = recipeVersion + "/support/" + i;
            slots.add(new SpatialMetrePlanCompiler.Slot(id, bounds));
            var dry = common.hostPatch(bounds, slotColumns);
            var mountain = SeededV4MountainAssembler.assemble(common, dry, options, seed);
            dry = mountain.dry();
            if (!bounds.equals(dry.bounds())) throw new IllegalStateException("Mountain proposal lost complete slot support");
            if (mountain.mountain().isPresent()) compiledModules.merge(ScientificGenerationOptions.Module.MOUNTAIN, 1, Integer::sum);
            if (mountain.peakRidge().isPresent()) compiledModules.merge(ScientificGenerationOptions.Module.PEAK_RIDGE, 1, Integer::sum);
            var solid = SeededV4SolidAssembler.assemble(common, dry, options, seed);
            sources.addAll(solid.sources());
            if (solid.debris().isPresent()) compiledModules.merge(ScientificGenerationOptions.Module.DEBRIS, 1, Integer::sum);
            if (solid.ancientIce().isPresent()) compiledModules.merge(ScientificGenerationOptions.Module.ANCIENT_ICE, 1, Integer::sum);
            if (solid.relictTongue().isPresent()) compiledModules.merge(ScientificGenerationOptions.Module.RELICT_TONGUE, 1, Integer::sum);
            var wet = SeededV4WetAssembler.assemble(common, solid.dry(), options, seed, id, "seeded",
                    solid.materials(), solid.sources(), solid.eventLineage().orElseThrow());
            sources.addAll(wet.additionalSources());
            if (wet.selectedFinalGeometry().water() != null
                    && wet.selectedFinalGeometry().water().witness().quantizedWaterBlocks() > 0)
                compiledModules.merge(ScientificGenerationOptions.Module.LAKES, 1, Integer::sum);
            if (wet.fluvialFlow().isPresent()) compiledModules.merge(ScientificGenerationOptions.Module.FLUVIAL, 1, Integer::sum);
            candidates.add(wet.selectedFinalGeometry());
            var finalDry = wet.selectedFinalGeometry().dry();
            mountain.peakRidge().map(p -> p.withFinalDry(finalDry)).ifPresent(peaks::add);
            com.geolab.GeoLab.LOGGER.debug("V4 proposal region={} slot={} mountainRejected={} solidRejected={} wetRejected={}",
                    region, i, mountain.rejectedProposals(), solid.rejectedProposals(), wet.withheldReasons());
            if (Boolean.getBoolean("geolab.seededV4Diagnostics"))
                com.geolab.GeoLab.LOGGER.info("V4 DIAGNOSTIC slot={} mountain={} solid={} wet={}",
                        i, mountain.rejectedProposals(), solid.rejectedProposals(), wet.withheldReasons());
        }
        var parent = new SpatialMetrePlanCompiler.Parent(recipeVersion, support,
                "bounded regional dry support; independent catchment evidence belongs to accepted water proposals",
                "regional climate model; only accepted basin parents credit recharge", slots);
        var frozen = sources.isEmpty()
                ? SpatialMetrePlanCompiler.freezeProductionNatural(common, 20000, recipeVersion,
                        new SpatialMetrePlanCompiler.Criteria(20, 1), List.of(parent))
                : SpatialMetrePlanCompiler.freezeProductionNatural(common, 20000, recipeVersion,
                        new SpatialMetrePlanCompiler.Criteria(20, 1), List.of(parent), new MetreErosionInventory(sources));
        com.geolab.GeoLab.LOGGER.info("V4 seeded region={} seed={} compiledModules={} candidates={}", region, seed, compiledModules, candidates.size());
        return new ScientificSpatialPublicationFactory.Prepared(frozen, candidates,
                new ApprovedMetreCatalogue.Settings(16, support.width() * support.depth(), 64), peaks);
    }

    private static double ridge(long seed, double x, double z) {
        long ix = (long)Math.floor(x / 128), iz = (long)Math.floor(z / 128);
        double tx = x / 128 - ix, tz = z / 128 - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = noise(seed, ix, iz) * (1 - tx) + noise(seed, ix + 1, iz) * tx;
        double b = noise(seed, ix, iz + 1) * (1 - tx) + noise(seed, ix + 1, iz + 1) * tx;
        return a * (1 - tz) + b * tz;
    }
    private static double noise(long seed, long x, long z) {
        long h = seed ^ x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL;
        h ^= h >>> 33; h *= 0xff51afd7ed558ccdl; h ^= h >>> 33;
        return (h >>> 11) * 0x1.0p-53;
    }
}
