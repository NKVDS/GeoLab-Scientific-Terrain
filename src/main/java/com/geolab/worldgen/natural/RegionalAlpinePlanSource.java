package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificSpatialPublicationFactory;
import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.metre.*;
import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;

/** Explicit new-world regional route. No global-history bypass for old model IDs.
 * Candidates pass local science and inherited constraints before publication. */
public final class RegionalAlpinePlanSource implements ScientificSpatialPublicationFactory.PlanSource {
    public static final String MODEL_ID = ScientificGenerationOptions.REGIONAL_ALPINE_MODEL;
    private final ScientificGenerationOptions options;
    private final RegionalTerrainValidator validator = new RegionalTerrainValidator();
    private record PreparationKey(long seed, NaturalMetrePlanSource.RegionKey region) {}
    private PreparationKey cachedKey;
    private Diagnostics cached;
    private final Map<PreparationKey,CompletableFuture<Diagnostics>> flights=new HashMap<>();
    public RegionalAlpinePlanSource() { this(NaturalExtensionRegistry.regionalAlpineDefaults()); }
    public RegionalAlpinePlanSource(ScientificGenerationOptions options) {
        this.options = Objects.requireNonNull(options);
        if (!options.isRegionalAlpine()) throw new IllegalArgumentException("Regional source requires its saved model ID");
        NaturalExtensionRegistry.requireDefinitions(options, NaturalExtensionRegistry.registry());
        // Both regional routes consume only native default recipes. Reuse the admission
        // contract, never the global executor or a legacy height fallback.
        var oldIdentity = ScientificGenerationOptions.natural(options.naturalSelections(), options.definitionsFingerprint());
        var unavailable = new NaturalMetrePlanSource(oldIdentity).admissionFailures();
        if (!unavailable.isEmpty()) throw new IllegalArgumentException(String.join("; ", unavailable));
    }
    public ScientificGenerationOptions options() { return options; }
    @Override public boolean routesSavedProfiles() { return true; }
    @Override public java.util.Optional<com.geolab.worldgen.ScientificGenerationBridge.RegionalPlanSource> regionalSource() {
        return java.util.Optional.of((seed, region) -> prepare(seed, new NaturalMetrePlanSource.RegionKey(region.x(), region.z())));
    }
    public record Diagnostics(ScientificSpatialPublicationFactory.Prepared prepared,
                              Map<String, RegionalTerrainValidator.Audit> selectedAudits,
                              RegionalTerrainValidator.Composition composition, List<String> withheld,
                              List<RegionalLakeClosure.Receipt> lakeClosures, RegionalRecipeCompiler.Report planningReport) {
        public Diagnostics(ScientificSpatialPublicationFactory.Prepared p, Map<String, RegionalTerrainValidator.Audit> a,
                RegionalTerrainValidator.Composition c, List<String> w, List<RegionalLakeClosure.Receipt> lakes) {
            this(p,a,c,w,lakes,null);
        }
        public Diagnostics(ScientificSpatialPublicationFactory.Prepared p,Map<String,RegionalTerrainValidator.Audit> a,
                RegionalTerrainValidator.Composition c,List<String> w){this(p,a,c,w,List.of());}
        public Diagnostics { selectedAudits = Map.copyOf(selectedAudits); withheld = List.copyOf(withheld);lakeClosures=List.copyOf(lakeClosures); }
        public Diagnostics withPlanningReport(RegionalRecipeCompiler.Report report) {
            Objects.requireNonNull(report);
            return new Diagnostics(prepared.withContractRecipe(report.recipe()), selectedAudits, composition, withheld, lakeClosures, report);
        }
    }
    private record Checkpoint(SpatialMetrePlanCompiler.Geometry geometry, RegionalTerrainValidator.Evidence evidence) {}
    @Override public ScientificSpatialPublicationFactory.Prepared prepare(long seed) {
        return prepare(seed, new NaturalMetrePlanSource.RegionKey(0, 0));
    }
    public ScientificSpatialPublicationFactory.Prepared prepare(long seed, NaturalMetrePlanSource.RegionKey region) {
        return diagnose(seed, region).prepared();
    }
    public Diagnostics diagnose(long seed, NaturalMetrePlanSource.RegionKey region) {
        Objects.requireNonNull(region);
        var key = new PreparationKey(seed, region); CompletableFuture<Diagnostics> pending; boolean owner;
        synchronized (this) {
            com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            if(key.equals(cachedKey))return cached;
            pending=flights.get(key);owner=pending==null;
            if(owner) {
                if(flights.size()>=16)throw new IllegalStateException("Regional preparation in-flight budget exhausted");
                pending=new CompletableFuture<>();flights.put(key,pending);
            }
        }
        if (!owner) {
            try { return com.geolab.worldgen.performance.RegionalPlanningWork.await(pending); }
            catch (CompletionException failure) {
                if (failure.getCause() instanceof RuntimeException runtime) throw runtime;
                throw failure;
            }
        }
        try (var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.owner(seed,region.x(),region.z(),options.fingerprint(),this)) {
            var result=RegionalRecipeCompiler.prepare(options,seed,region);
            com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            synchronized(this){cachedKey=key;cached=result;flights.remove(key,pending);}
            pending.complete(result);return result;
        }
        catch (RuntimeException|Error failure) {
            pending.completeExceptionally(failure);
            synchronized (this) { flights.remove(key,pending); }
            throw failure;
        }
    }
    // Kept independent of the staged executor as the saved-route parity oracle.
    Diagnostics evaluate(long seed, NaturalMetrePlanSource.RegionKey region) {
        if(options.isRegionalAlpineMaterials())return new RegionalMaterialsPlanSource(options).diagnose(seed,region);
        if(options.isRegionalAlpineLake())return new RegionalLakePlanSource(options).diagnose(seed,region);
        if(options.isRegionalAlpineWater())return new RegionalWaterPlanSource(options).diagnose(seed,region);
        var bounds = NaturalMetrePlanSource.support(region);
        var field = new RegionalAlpineEnvironment(seed);
        var common = field.freeze(seed, bounds, MODEL_ID + "/" + options.fingerprint() + "/" + region);
        var parent = new RegionalTerrainValidator.Parent(RegionalTerrainValidator.Topic.COLD_ALPINE_BARE_ROCK,
                common, 512, List.of());
        var geometries = new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        var sources = new ArrayList<MetreErosionInventory.Source>();
        var evidenceByGeometry = new TreeMap<String, RegionalTerrainValidator.Evidence>();
        var audits = new TreeMap<String, RegionalTerrainValidator.Audit>();
        var slots = new ArrayList<SpatialMetrePlanCompiler.Slot>(); var withheld = new ArrayList<String>();
        for (var window : NaturalMetrePlanSource.observationWindows(region)) {
            String id = window.id(); var support = window.bounds();
            int columns = Math.multiplyExact(support.width(), support.depth());
            slots.add(new SpatialMetrePlanCompiler.Slot(id, support));
            var host = common.hostPatch(support, columns);
            var stone = SpatialMetreMaterialLedger.forPatch(host, List.of(new SpatialMetreMaterialLedger.Entry(
                    "minecraft:stone", common.fingerprint(), columns, columns)));
            var accepted = new Checkpoint(new SpatialMetrePlanCompiler.Geometry(id, "inherited-host", host, null, stone),
                    RegionalTerrainValidator.Evidence.inherited());
            // The parent itself must pass; no child rollback can excuse a parent conflict.
            var acceptedAudit = validator.inspect(parent, accepted.geometry(), accepted.evidence(), columns);
            if (!acceptedAudit.accepted()) throw new NaturalMetrePlanSource.PublicationFailure(
                    ExhibitSelection.Status.SEARCH_EXHAUSTED_UNKNOWN, acceptedAudit.reasons());
            try {
                var mountain = SeededV4MountainAssembler.assemble(common, host, options, seed);
                withheld.addAll(mountain.rejectedProposals()); withheld.addAll(mountain.unavailableEvidence());
                var mountainCheckpoint = new Checkpoint(new SpatialMetrePlanCompiler.Geometry(id, "mountain",
                        mountain.dry(), null, mountain.materials()),
                        new RegionalTerrainValidator.Evidence(mountain, null, null, List.of()));
                var audit = validator.inspect(parent, mountainCheckpoint.geometry(), mountainCheckpoint.evidence(), columns);
                if (audit.accepted()) { accepted = mountainCheckpoint; acceptedAudit = audit; }
                else withheld.add(id + "/mountain: " + audit.reasons());
                // Only a validated checkpoint becomes the substrate of the next process.
                var solid = SeededV4SolidAssembler.assembleEligible(common, accepted.geometry().dry(), options, seed,
                        solidChoice(seed, id));
                withheld.addAll(solid.rejectedProposals()); withheld.addAll(solid.unavailableEvidence());
                var solidCheckpoint = new Checkpoint(new SpatialMetrePlanCompiler.Geometry(id, "solid", solid.dry(), null,
                        solid.materials(), materialCandidate(id, solid)),
                        new RegionalTerrainValidator.Evidence(accepted.evidence().mountain(), solid, null, solid.sources()));
                audit = validator.inspect(parent, solidCheckpoint.geometry(), solidCheckpoint.evidence(), columns);
                if (audit.accepted()) { accepted = solidCheckpoint; acceptedAudit = audit; }
                else withheld.add(id + "/solid: " + audit.reasons());
                var wet = SeededV4WetAssembler.assemble(common, accepted.geometry().dry(), options, seed, id, "regional",
                        accepted.geometry().materials(), accepted.evidence().sources(), materialTrace(accepted));
                withheld.addAll(wet.withheldReasons());
                var wetSources = new ArrayList<>(accepted.evidence().sources()); wetSources.addAll(wet.additionalSources());
                var wetCheckpoint = new Checkpoint(wet.selectedFinalGeometry(), new RegionalTerrainValidator.Evidence(
                        accepted.evidence().mountain(), accepted.evidence().solid(), wet, wetSources));
                audit = validator.inspect(parent, wetCheckpoint.geometry(), wetCheckpoint.evidence(), columns);
                if (audit.accepted()) { accepted = wetCheckpoint; acceptedAudit = audit; }
                else withheld.add(id + "/wet: " + audit.reasons());
            } catch (IllegalArgumentException | IllegalStateException failure) {
                withheld.add(id + "/proposal-withheld: " + failure.getMessage());
            }
            geometries.add(accepted.geometry()); sources.addAll(accepted.evidence().sources());
            evidenceByGeometry.put(key(accepted.geometry()), accepted.evidence()); audits.put(id, acceptedAudit);
        }
        var directory = Map.copyOf(evidenceByGeometry);
        var classifier = new SpatialMetrePlanCompiler.FinalGeometryClassifier() {
            @Override public String version() { return RegionalTerrainValidator.VERSION; }
            @Override public SpatialMetrePlanCompiler.FinalClassification observe(SpatialMetrePlanCompiler.Geometry g, int budget) {
                var evidence = directory.get(key(g));
                if (evidence == null) return new SpatialMetrePlanCompiler.FinalClassification(SpatialMetrePlanCompiler.FinalRole.UNKNOWN,
                        "regional:unwitnessed", key(g), "Exact local receipts absent");
                var audit = validator.inspect(parent, g, evidence, budget);
                // Unclassified rarity remains visible in the separate regional audit.
                // It does not become a fake rare plan to improve the 3:2 objective.
                var role = !audit.accepted() ? SpatialMetrePlanCompiler.FinalRole.UNKNOWN
                        : audit.frequency() == RegionalTerrainValidator.Frequency.RARE ? SpatialMetrePlanCompiler.FinalRole.SPECIAL
                        : SpatialMetrePlanCompiler.FinalRole.ORDINARY;
                return new SpatialMetrePlanCompiler.FinalClassification(role, "regional:" + audit.frequency().name().toLowerCase(Locale.ROOT),
                        key(g), audit.accepted() ? "Local and inherited obligations satisfied; no global-history certification" : audit.reasons().toString());
            }
        };
        var spatialParent = new SpatialMetrePlanCompiler.Parent("regional/alpine/" + region, bounds,
                "inherited-host/" + field.fingerprint(), "independently-audited-local-recharge/" + RegionalTerrainValidator.VERSION,
                slots, ExhibitSelection.Mode.PRODUCTION_NATURAL);
        var frozen = SpatialMetrePlanCompiler.freezeNaturalSoftTarget(common, 100_000,
                NaturalDigests.digest(MODEL_ID, options.fingerprint(), field.fingerprint(), RegionalTerrainValidator.VERSION),
                new SpatialMetrePlanCompiler.Criteria(24, 32), List.of(spatialParent), sources, classifier, MODEL_ID);
        var prepared = new ScientificSpatialPublicationFactory.Prepared(frozen, geometries,
                new ApprovedMetreCatalogue.Settings(16, Math.multiplyExact(bounds.width(), bounds.depth()), 64));
        return new Diagnostics(prepared, audits, RegionalTerrainValidator.composition(audits.values()),
                withheld.stream().distinct().toList());
    }
    private static MetreGenerationEvents.Lineage materialTrace(Checkpoint c) {
        if (c.evidence().solid() != null) return c.evidence().solid().eventLineage().orElseThrow();
        return c.geometry().dry().lineage().orElseThrow();
    }
    private static MetreGenerationEvents.Lineage materialCandidate(String id, SeededV4SolidAssembler.Result solid) {
        // Use the wet adapter with wet modules disabled to join exact material/source
        // events; its native dry path supplies the existing candidate DAG contract.
        var common = solid.dry().lineage().orElseThrow().environment();
        var dryOnly = new ScientificGenerationOptions(4, Set.of());
        return SeededV4WetAssembler.assemble(common, solid.dry(), dryOnly, common.seed(), id, "solid",
                solid.materials(), solid.sources(), solid.eventLineage().orElseThrow()).selectedFinalGeometry().lineage();
    }
    private SeededV4SolidAssembler.SolidModule solidChoice(long seed, String slotId) {
        var choices = new ArrayList<SeededV4SolidAssembler.SolidModule>();
        if (options.enabled(ScientificGenerationOptions.Module.DEBRIS)) choices.add(SeededV4SolidAssembler.SolidModule.DEBRIS);
        if (options.enabled(ScientificGenerationOptions.Module.ANCIENT_ICE)) choices.add(SeededV4SolidAssembler.SolidModule.ANCIENT_ICE);
        if (options.enabled(ScientificGenerationOptions.Module.RELICT_TONGUE)) choices.add(SeededV4SolidAssembler.SolidModule.RELICT_TONGUE);
        if (choices.isEmpty()) return SeededV4SolidAssembler.SolidModule.SUBSTRATE;
        long draw = Long.parseUnsignedLong(NaturalDigests.digest(MODEL_ID, Long.toString(seed), slotId).substring(0, 16), 16);
        return choices.get((int) Long.remainderUnsigned(draw, choices.size()));
    }
    private static String key(SpatialMetrePlanCompiler.Geometry g) {
        return NaturalDigests.digest(g.slotId(), g.alternativeId(), g.lineage().fingerprint(),
                NaturalLandformWitness.geometryFingerprint(g.dry(), g.water(), g.materials()));
    }
}
