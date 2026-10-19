package com.geolab.worldgen;

import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.height.ScientificPlanningAccess;
import com.geolab.worldgen.height.TallWorldIdentityAccess;
import com.geolab.worldgen.metre.ApprovedMetreCatalogue;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.metre.MetrePeakRidgeCompiler;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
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
                           List<MetrePeakRidgeCompiler.Result> peakRidges,
                           com.geolab.worldgen.contract.ResolvedRecipe contractRecipe) {
        public Prepared(SpatialMetrePlanCompiler.Frozen frozen, List<SpatialMetrePlanCompiler.Geometry> candidates,
                        ApprovedMetreCatalogue.Settings observations, List<MetrePeakRidgeCompiler.Result> peakRidges) {
            this(frozen, candidates, observations, peakRidges, null);
        }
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
            if (contractRecipe != null && contractRecipe.seed() != frozen.world().selectionRecipe().seed())
                throw new IllegalArgumentException("Contract recipe belongs to another seed");
            if (candidates.isEmpty()) throw new IllegalArgumentException("Missing native candidate geometries");
            for(var candidate:candidates)if(candidate.lineage()==null||!candidate.lineage().environment().fingerprint()
                    .equals(frozen.commonEnvironment().orElseThrow().fingerprint()))
                throw new IllegalArgumentException("Prepared V4 candidate lacks the frozen common environment");
            for (var context : peakRidges) if (candidates.stream().noneMatch(c -> c.dry().bounds().equals(context.dry().bounds())
                    && c.dry().witness().patchFingerprint().equals(context.dry().witness().patchFingerprint())))
                throw new IllegalArgumentException("Peak/ridge process context is absent from the prepared candidate pool");
        }
        public Prepared withContractRecipe(com.geolab.worldgen.contract.ResolvedRecipe recipe) {
            return new Prepared(frozen, candidates, observations, peakRidges, Objects.requireNonNull(recipe));
        }
    }
    @FunctionalInterface public interface PlanSource {
        /** Deterministic preparation from real native parent evidence; must not consume a live level. */
        Prepared prepare(long seed);
        default boolean routesSavedProfiles() { return false; }
        default java.util.Optional<ScientificGenerationBridge.RegionalPlanSource> regionalSource() {
            return java.util.Optional.empty();
        }
    }
    private final PlanSource source;
    private final ScientificPlanSourceRegistry registry;
    private final java.util.Map<String, PlanSource> selectedProfiles = new java.util.LinkedHashMap<>(4, .75f, true);
    public ScientificSpatialPublicationFactory(PlanSource source) { this(source, ScientificPlanSourceRegistry.builtIns()); }
    public ScientificSpatialPublicationFactory(PlanSource source, ScientificPlanSourceRegistry registry) {
        this.source = Objects.requireNonNull(source);
        this.registry = Objects.requireNonNull(registry);
    }

    @Override public void requireDensityProfile(String profile) {
        ScientificGenerationOptions options = decodeProfile(profile);
        if (options.revision() != 4)
            throw new IllegalStateException("Seeded V4 publication requires a V4 generation profile");
        if (options.isNatural()) NaturalExtensionRegistry.requireDefinitions(options, NaturalExtensionRegistry.registry());
    }

    private synchronized PlanSource resolve(String profile) {
        ScientificGenerationOptions options = decodeProfile(profile);
        requireDensityProfile(profile);
        if (!source.routesSavedProfiles()) {
            if (options.isNatural()) throw new IllegalStateException("This publication source cannot execute the natural model");
            return source;
        }
        var selected = selectedProfiles.computeIfAbsent(profile, ignored -> registry.resolve(options));
        if (selectedProfiles.size() > 4) selectedProfiles.remove(selectedProfiles.keySet().iterator().next());
        return selected;
    }

    private static void bindRegions(ScientificGenerationBridge bridge, PlanSource selected) {
        selected.regionalSource().ifPresent(bridge::bindRegions);
    }

    private static ScientificGenerationOptions decodeProfile(String profile) {
        ScientificGenerationOptions options = ScientificGenerationOptions.fromProfile(profile);
        if (!options.profile().equals(profile))
            throw new IllegalArgumentException("Generation profile is not canonically encoded");
        return options;
    }

    private Prepared prepare(long seed, String profile) {
        Prepared plan = Objects.requireNonNull(resolve(profile).prepare(seed), "native spatial preparation");
        if (plan.frozen().world().selectionRecipe().seed() != seed)
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        return plan;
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
        Prepared plan = Objects.requireNonNull(selectedSource.prepare(seed), "native spatial preparation");
        if (plan.frozen().world().selectionRecipe().seed() != seed)
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        var bridge = ScientificPublicationBootstrap.preparePublication(seed,
                identity.geolab$tallIdentity().orElseThrow(), before, plan.frozen(), plan.candidates(),
                plan.observations(), plan.peakRidges(), plan.contractRecipe());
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
        Prepared plan = Objects.requireNonNull(selectedSource.prepare(level.getSeed()), "native spatial preparation");
        if (plan.frozen().world().selectionRecipe().seed() != level.getSeed())
            throw new IllegalStateException("Prepared native recipe belongs to another seed");
        var bridge = ScientificPublicationBootstrap.compilePublication(level, planning,
                identity.geolab$tallIdentity().orElseThrow(), plan.frozen(), plan.candidates(), plan.observations(), plan.peakRidges(), plan.contractRecipe());
        bindRegions(bridge, selectedSource);
        return bridge;
    }
}
