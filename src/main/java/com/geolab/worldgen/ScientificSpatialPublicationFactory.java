package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.metre.ApprovedMetreCatalogue;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.MetrePeakRidgeCompiler;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import com.geolab.worldgen.natural.NaturalMetrePlanSource;
import com.geolab.worldgen.natural.RegionalAlpinePlanSource;
import java.util.List;
import java.util.Objects;
import net.minecraft.server.level.ServerLevel;

/** Actual preparation -> immutable recipe -> ChunkMap publication seam.
 * The upstream source must supply real frozen spatial parents and complete
 * candidate geometries. This class supplies no fixed valleys, invented
 * recharge, role booleans or demand-sized material stock, and is not installed
 * until that source exists. No chunkSource access during ChunkMap construction. */
public final class ScientificSpatialPublicationFactory implements ScientificChunkMapRuntimeBinder.PublicationFactory {
    public record Prepared(SpatialMetrePlanCompiler.Frozen frozen,
                           List<SpatialMetrePlanCompiler.Geometry> candidates,
                           ApprovedMetreCatalogue.Settings observations,
                           List<MetrePeakRidgeCompiler.Result> peakRidges) {
        public Prepared(SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> candidates,
                        ApprovedMetreCatalogue.Settings observations) {
            this(frozen, candidates, observations, List.of());
        }
        public Prepared {
            Objects.requireNonNull(frozen, "native spatial parents");
            frozen.commonEnvironment().orElseThrow(() -> new IllegalArgumentException("Production V4 preparation requires the shared regional datum and event context"));
            Objects.requireNonNull(observations, "bounded final observations");
            candidates = List.copyOf(candidates);
            peakRidges = List.copyOf(peakRidges);
            if (candidates.isEmpty()) throw new IllegalArgumentException("Missing native candidate geometries");
            for(var candidate:candidates)if(candidate.lineage()==null||!candidate.lineage().environment().fingerprint()
                    .equals(frozen.commonEnvironment().orElseThrow().fingerprint()))
                throw new IllegalArgumentException("Prepared V4 candidate lacks the frozen common environment");
            for (var context : peakRidges) if (candidates.stream().noneMatch(c -> c.dry().bounds().equals(context.dry().bounds())
                    && c.dry().witness().patchFingerprint().equals(context.dry().witness().patchFingerprint())))
                throw new IllegalArgumentException("Peak/ridge process context is absent from the prepared candidate pool");
        }
    }
    @FunctionalInterface public interface PlanSource {
        /** Deterministic preparation from real native parent evidence; must not consume a live level. */
        Prepared prepare(long seed);
    }
    private final PlanSource source;
    private final java.util.Map<String, PlanSource> selectedProfiles = new java.util.LinkedHashMap<>(4, .75f, true);
    public ScientificSpatialPublicationFactory(PlanSource source) { this.source = Objects.requireNonNull(source); }

    @Override public void requireDensityProfile(String profile) {
        ScientificGenerationOptions options = decodeProfile(profile);
        if (options.revision() != 4)
            throw new IllegalStateException("Seeded V4 publication requires a V4 generation profile");
        if (options.isNatural()) NaturalExtensionRegistry.requireDefinitions(options, NaturalExtensionRegistry.registry());
    }

    private synchronized PlanSource resolve(String profile) {
        ScientificGenerationOptions options = decodeProfile(profile);
        requireDensityProfile(profile);
        if (!(source instanceof SeededV4PlanSource) && !(source instanceof NaturalMetrePlanSource)
                && !(source instanceof RegionalAlpinePlanSource)) {
            if (options.isNatural()) throw new IllegalStateException("This publication source cannot execute the natural model");
            return source;
        }
        var selected = selectedProfiles.computeIfAbsent(profile, ignored -> options.isRegionalAlpine()
                ? new RegionalAlpinePlanSource(options) : options.isNatural()
                ? new NaturalMetrePlanSource(options) : new SeededV4PlanSource(options));
        if (selectedProfiles.size() > 4) selectedProfiles.remove(selectedProfiles.keySet().iterator().next());
        return selected;
    }

    private static void bindRegions(ScientificGenerationBridge bridge, PlanSource selected) {
        if (selected instanceof SeededV4PlanSource seeded) bridge.bindSeededRegions(seeded);
        else if (selected instanceof NaturalMetrePlanSource natural) bridge.bindRegions((seed, region) ->
                natural.prepare(seed, new NaturalMetrePlanSource.RegionKey(region.x(), region.z())));
        else if (selected instanceof RegionalAlpinePlanSource alpine) bridge.bindRegions((seed, region) ->
                alpine.prepare(seed, new NaturalMetrePlanSource.RegionKey(region.x(), region.z())));
    }

    private static ScientificGenerationOptions decodeProfile(String profile) {
        ScientificGenerationOptions options = ScientificGenerationOptions.fromProfile(profile);
        if (!options.profile().equals(profile))
            throw new IllegalArgumentException("Generation profile is not canonically encoded");
        return options;
    }

    // Keep one immutable initial region, shared by preview, identity attachment and ChunkMap.
    // Failure is never cached; the key includes the exact profile and seed.
    private long preparedSeed;
    private String preparedProfile;
    private Prepared prepared;
    private synchronized Prepared prepare(long seed, String profile) {
        requireDensityProfile(profile);
        if (prepared != null && preparedSeed == seed && profile.equals(preparedProfile)) return prepared;
        Prepared plan = Objects.requireNonNull(resolve(profile).prepare(seed), "native spatial preparation");
        if (plan.frozen().world().selectionRecipe().seed() != seed)
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        preparedSeed = seed;
        preparedProfile = profile;
        prepared = plan;
        return plan;
    }
    @Override public void preflightNewWorld(long seed, String profile) {
        var plan = prepare(seed, profile);
        var compilation = plan.frozen().compile(plan.candidates());
        if (compilation.result().status() != com.geolab.worldgen.exhibit.ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new IllegalStateException("Regional planning blocked: " + compilation.result().status() + " " + compilation.result().detail());
    }
    @Override public WorldRecipe recipeForFreshWorld(long seed) {
        return recipeForFreshWorld(seed, ScientificGenerationOptions.defaultOptions().profile());
    }
    @Override public WorldRecipe recipeForFreshWorld(long seed, String profile) {
        return prepare(seed, profile).frozen().world();
    }

    @Override public void approveFreshPlanning(ScientificPlanningAccess access, long seed) {
        approveFreshPlanning(access, seed, ScientificGenerationOptions.defaultOptions().profile());
    }

    @Override public void approveFreshPlanning(ScientificPlanningAccess access, long seed, String profile) {
        if (!(access instanceof TallWorldIdentityAccess identity))
            throw new IllegalStateException("Fresh native approval requires actual tall-world identity");
        var before = access.geolab$scientificPlanningLifecycle().orElseThrow();
        PlanSource selectedSource = resolve(profile);
        Prepared plan = prepare(seed, profile);
        if (plan.frozen().world().selectionRecipe().seed() != seed)
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        var bridge = ScientificPublicationBootstrap.preparePublication(seed,
                identity.geolab$tallIdentity().orElseThrow(), before, plan.frozen(), plan.candidates(),
                plan.observations(), plan.peakRidges());
        bindRegions(bridge, selectedSource);
        if (!before.equals(access.geolab$scientificPlanningLifecycle().orElse(null)))
            throw new IllegalStateException("Planning changed during fresh native compilation");
        access.geolab$approveScientificPlanning(plan.frozen().world().fingerprint(), bridge.approvalFingerprint());
    }

    @Override public ScientificGenerationBridge create(ServerLevel level) {
        return create(level, ScientificGenerationOptions.defaultOptions().profile());
    }

    @Override public ScientificGenerationBridge create(ServerLevel level, String profile) {
        if (level == null) throw new IllegalArgumentException("Missing native server level");
        Object data = level.getLevelData();
        if (!(data instanceof TallWorldIdentityAccess identity) || !(data instanceof ScientificPlanningAccess planning))
            throw new IllegalStateException("Native publication requires the actual level-data contracts");
        PlanSource selectedSource = resolve(profile);
        Prepared plan = prepare(level.getSeed(), profile);
        if (plan.frozen().world().selectionRecipe().seed() != level.getSeed())
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        var bridge = ScientificPublicationBootstrap.compilePublication(level, planning,
                identity.geolab$tallIdentity().orElseThrow(), plan.frozen(), plan.candidates(), plan.observations(), plan.peakRidges());
        bindRegions(bridge, selectedSource);
        return bridge;
    }
}
