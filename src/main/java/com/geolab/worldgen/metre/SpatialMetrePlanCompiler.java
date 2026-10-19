package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ApprovedPlan;
import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.natural.NaturalLandformWitness;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;

/** Stage-only spatial substrate/water prototype, not all-landform or world-block certification. */
public final class SpatialMetrePlanCompiler {
    public static final String VERSION = "spatial-metre-prototype-v2";

    /** A stable named spatial slot, not a content group or preassigned exhibit role. */
    public record Slot(String id, StagedMetrePatch.Bounds support) {
        public Slot { text(id); Objects.requireNonNull(support); }
    }
    /**
     * Scientific validity of the complete catchment and recharge remains an external obligation.
     * These are evidence identities, not water quantities or automatic scientific certification.
     */
    public record Parent(String id, StagedMetrePatch.Bounds support,
                         String completeCatchmentEvidence, String rechargeEvidence, List<Slot> slots,
                         ExhibitSelection.Mode mode) {
        public Parent(String id, StagedMetrePatch.Bounds support, String completeCatchmentEvidence,
                      String rechargeEvidence, List<Slot> slots) {
            this(id, support, completeCatchmentEvidence, rechargeEvidence, slots,
                    ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
        }
        public Parent {
            text(id); Objects.requireNonNull(support); text(completeCatchmentEvidence); text(rechargeEvidence);
            Objects.requireNonNull(mode);
            slots = List.copyOf(slots);
            // N = 5 * k, k positive; "5k" is not the number five thousand.
            // A release recipe may impose a larger declared minimum independently.
            if (slots.isEmpty() || (mode == ExhibitSelection.Mode.EXHIBIT_40_PERCENT && slots.size() % 5 != 0))
                throw new IllegalArgumentException("Domain needs distinct spatial slots; strict exhibits require a positive multiple of five");
            Set<String> ids = new HashSet<>(); long area = 0;
            List<Slot> byX = new ArrayList<>(slots);
            byX.sort(Comparator.comparingInt((Slot s) -> s.support().minX()).thenComparing(Slot::id));
            List<Slot> active = new ArrayList<>();
            for (Slot s : byX) {
                if (!ids.add(s.id()) || !contains(support, s.support())) throw new IllegalArgumentException("Missing/duplicate/outside slot support");
                area = Math.addExact(area, area(s.support()));
                active.removeIf(previous -> (long) previous.support().minX() + previous.support().width() <= s.support().minX());
                if (active.stream().anyMatch(previous -> overlaps(s.support(), previous.support())))
                    throw new IllegalArgumentException("Overlapping slot supports");
                active.add(s);
            }
            if (area != area(support)) throw new IllegalArgumentException("Incomplete closed-domain spatial support");
            slots = slots.stream().sorted(Comparator.comparing(Slot::id)).toList();
        }
    }
    /** Declared before enumeration; relief/wet-column criteria are a narrow observable prototype only. */
    public record Criteria(double reliefMetres, long standingWaterColumns) {
        public Criteria {
            if (!Double.isFinite(reliefMetres) || reliefMetres <= 0 || standingWaterColumns < 1)
                throw new IllegalArgumentException("Invalid fixed prototype criteria");
        }
    }
    public enum FinalRole { ORDINARY, SPECIAL, UNKNOWN }
    /** For SPECIAL, evidence names the canonical physical focus: all windows
     * observing that same focus must return the same identity. The slot or a
     * generation intention cannot mint a second special history. */
    public record FinalClassification(FinalRole role,String family,String evidence,String scope) {
        public FinalClassification {Objects.requireNonNull(role);text(family);text(evidence);text(scope);}
    }
    /** Versioned independent final-column classification; never a caller role
     * boolean, host relief threshold, strip assignment, or quota-shaped tag. */
    public interface FinalGeometryClassifier {
        String version();
        FinalClassification observe(Geometry geometry,int maximumColumns);
    }
    public static final class NaturalValidationFailure extends IllegalStateException {
        public NaturalValidationFailure(String detail){super("SEARCH_EXHAUSTED_UNKNOWN: "+detail);}
    }
    /** Exactly one alternative's final geometry for a named slot; no caller ordinary/special boolean. */
    public record Geometry(String slotId, String alternativeId, StagedMetrePatch dry, StagedMetreHydrology water,
                           SpatialMetreMaterialLedger materials, MetreGenerationEvents.Lineage lineage,
                           NaturalLandformWitness witness) {
        public Geometry(String slotId,String alternativeId,StagedMetrePatch dry,StagedMetreHydrology water,SpatialMetreMaterialLedger materials) {
            this(slotId,alternativeId,dry,water,materials,MetreGenerationEvents.candidate(dry,materials,water,slotId+"/"+alternativeId,null),null);
        }
        public Geometry(String slotId,String alternativeId,StagedMetrePatch dry,StagedMetreHydrology water,
                        SpatialMetreMaterialLedger materials,MetreGenerationEvents.Lineage lineage) {
            this(slotId,alternativeId,dry,water,materials,lineage,null);
        }
        /** Legacy four-argument construction remains representable, but compile rejects it
         * until an explicit bounded material witness is attached. */
        public Geometry(String slotId, String alternativeId, StagedMetrePatch dry, StagedMetreHydrology water) {
            this(slotId, alternativeId, dry, water, null);
        }
        public Geometry {
            text(slotId); text(alternativeId); Objects.requireNonNull(dry);
            if(dry.lineage().isPresent()&&(lineage==null||lineage.current().stage()!=MetreGenerationEvents.Stage.CANDIDATE
                    ||!dry.lineage().orElseThrow().environment().fingerprint().equals(lineage.environment().fingerprint())))
                throw new IllegalArgumentException("Candidate lost or mixed its shared V4 event context");
            if(dry.lineage().isEmpty()&&lineage!=null)throw new IllegalArgumentException("Untracked geometry cannot acquire an unrelated event tree");
            if(witness!=null){
                if(lineage==null||!lineage.fingerprint().equals(witness.lineage().fingerprint()))
                    throw new IllegalArgumentException("Landform witness does not bind the candidate lineage");
                if(materials==null||!witness.geometryFingerprint().equals(NaturalLandformWitness.geometryFingerprint(dry,water,materials)))
                    throw new IllegalArgumentException("Landform witness does not bind final geometry");
            }
        }
        /** Attach a measured witness from this exact candidate; producer is provenance only. */
        public Geometry withLandformWitness(String producerId) {
            if(materials==null||lineage==null)throw new IllegalStateException("A witnessed candidate needs final materials and lineage");
            return new Geometry(slotId,alternativeId,dry,water,materials,lineage,
                    NaturalLandformWitness.capture(producerId,dry,water,materials,lineage));
        }
    }

    /** Freeze identities/supports before passing any candidate geometries. Seed never creates geometry or roles. */
    public static Frozen freeze(long seed, int minY, int maxYExclusive, int workLimit,
                                String dependencyDigest, Criteria criteria, List<Parent> parents) {
        return new Frozen(seed, minY, maxYExclusive, workLimit, dependencyDigest, criteria, parents, List.of(),
                ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
    }

    /** Transport supply is frozen independently, before any candidate's deposit demand is seen. */
    public static Frozen freeze(long seed, int minY, int maxYExclusive, int workLimit,
                                String dependencyDigest, Criteria criteria, List<Parent> parents,
                                MetreErosionInventory erosion) {
        return new Frozen(seed, minY, maxYExclusive, workLimit, dependencyDigest, criteria, parents,
                Objects.requireNonNull(erosion, "measured erosion inventory").sources(),
                ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
    }

    /** Canonical shared-datum V4 freeze, before demand or role selection. */
    public static Frozen freeze(MetreRegionalEnvironment common,int workLimit,String dependencies,Criteria criteria,List<Parent> parents,MetreErosionInventory erosion) {
        return freeze(common, workLimit, dependencies, criteria, parents, erosion, ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
    }

    /** Production entry point: ordinary/special roles follow candidate validity, not an exhibit quota. */
    public static Frozen freezeProductionNatural(MetreRegionalEnvironment common,int workLimit,String dependencies,
            Criteria criteria,List<Parent> parents,MetreErosionInventory erosion) {
        return freeze(common, workLimit, dependencies, criteria, parents, erosion, ExhibitSelection.Mode.PRODUCTION_NATURAL);
    }
    /** A region with no accepted erosion has exactly zero available transport stock. */
    public static Frozen freezeProductionNatural(MetreRegionalEnvironment common,int workLimit,String dependencies,
            Criteria criteria,List<Parent> parents) {
        Objects.requireNonNull(common);
        for (var parent : parents) common.requireSupport(parent.support());
        var spec = common.reference().world();
        var frozen = new Frozen(common.seed(), spec.minY(), spec.maxYExclusive(), workLimit,
                digest(dependencies, common.fingerprint()), criteria, parents, List.of(),
                ExhibitSelection.Mode.PRODUCTION_NATURAL);
        frozen.common = common;
        return frozen;
    }

    /** New-model strict path. Exactly 3:2 remains a solver obligation after
     * independently observing the selected final material/water/native geometry.
     * Old prototype freezes and their recipe bytes are unchanged. */
    public static Frozen freezeNaturalValidated(MetreRegionalEnvironment common,int workLimit,String dependencies,
            Criteria criteria,List<Parent> parents,List<MetreErosionInventory.Source> sources,FinalGeometryClassifier classifier){
        return freezeNaturalValidated(common,workLimit,dependencies,criteria,parents,sources,classifier,VERSION);
    }
    public static Frozen freezeNaturalValidated(MetreRegionalEnvironment common,int workLimit,String dependencies,
            Criteria criteria,List<Parent> parents,List<MetreErosionInventory.Source> sources,FinalGeometryClassifier classifier,String modelId){
        return freezeNaturalValidated(common, workLimit, dependencies, criteria, parents, sources, classifier,
                modelId, ExhibitSelection.Mode.EXHIBIT_40_PERCENT);
    }

    /** Natural coverage is optimized only among completely observed, funded candidates. */
    public static Frozen freezeNaturalSoftTarget(MetreRegionalEnvironment common,int workLimit,String dependencies,
            Criteria criteria,List<Parent> parents,List<MetreErosionInventory.Source> sources,
            FinalGeometryClassifier classifier,String modelId) {
        return freezeNaturalValidated(common, workLimit, dependencies, criteria, parents, sources, classifier,
                modelId, ExhibitSelection.Mode.PRODUCTION_NATURAL);
    }

    private static Frozen freezeNaturalValidated(MetreRegionalEnvironment common,int workLimit,String dependencies,
            Criteria criteria,List<Parent> parents,List<MetreErosionInventory.Source> sources,
            FinalGeometryClassifier classifier,String modelId,ExhibitSelection.Mode mode) {
        Objects.requireNonNull(common);Objects.requireNonNull(classifier);text(classifier.version());
        text(modelId);
        for(var parent:parents)common.requireSupport(parent.support());
        var spec=common.reference().world();
        var frozen=new Frozen(common.seed(),spec.minY(),spec.maxYExclusive(),workLimit,
                digest(dependencies,common.fingerprint(),classifier.version()),criteria,parents,List.copyOf(sources),
                mode,modelId);
        for(var source:sources)if(source.patch().lineage().isEmpty()
                ||!common.fingerprint().equals(source.patch().lineage().orElseThrow().environment().fingerprint()))
            throw new IllegalArgumentException("Measured source belongs to another common environment");
        frozen.common=common;frozen.finalClassifier=classifier;return frozen;
    }

    private static Frozen freeze(MetreRegionalEnvironment common,int workLimit,String dependencies,Criteria criteria,
            List<Parent> parents,MetreErosionInventory erosion, ExhibitSelection.Mode mode) {
        Objects.requireNonNull(common);var spec=common.reference().world();
        for(var p:parents)common.requireSupport(p.support());
        var frozen=new Frozen(common.seed(),spec.minY(),spec.maxYExclusive(),workLimit,
                digest(dependencies,common.fingerprint()),criteria,parents,erosion.sources(),mode);
        for(var source:erosion.sources())if(source.patch().lineage().isEmpty()
                ||!common.fingerprint().equals(source.patch().lineage().orElseThrow().environment().fingerprint()))
            throw new IllegalArgumentException("Measured source belongs to another common environment");
        frozen.common=common;return frozen;
    }

    public static final class Frozen {
        private MetreRegionalEnvironment common;
        private final List<Parent> parents;
        private final Map<String, Slot> slots;
        private final Map<String, String> planIds;
        private final WorldRecipe world;
        private final Criteria criteria;
        private final String dependencyDigest;
        private final List<MetreErosionInventory.Source> erosionSources;
        private final Map<ExhibitSelection.Resource, Long> supplies;
        private FinalGeometryClassifier finalClassifier;

        private Frozen(long seed, int minY, int maxY, int workLimit, String deps, Criteria criteria, List<Parent> input,
                       List<MetreErosionInventory.Source> erosionSources, ExhibitSelection.Mode selectionMode) {
            this(seed,minY,maxY,workLimit,deps,criteria,input,erosionSources,selectionMode,VERSION);
        }
        private Frozen(long seed, int minY, int maxY, int workLimit, String deps, Criteria criteria, List<Parent> input,
                       List<MetreErosionInventory.Source> erosionSources, ExhibitSelection.Mode selectionMode,String algorithmVersion) {
            Objects.requireNonNull(selectionMode);
            text(deps); this.dependencyDigest = deps; this.criteria = Objects.requireNonNull(criteria);
            parents = List.copyOf(input).stream().sorted(Comparator.comparing(Parent::id)).toList();
            if (parents.isEmpty()) throw new IllegalArgumentException("Missing parents");
            Map<String, Slot> named = new TreeMap<>(); Set<String> ids = new HashSet<>();
            List<String> fingerprint = new ArrayList<>(List.of(VERSION));
            for (int i = 0; i < parents.size(); i++) {
                Parent p = parents.get(i);
                if (selectionMode == ExhibitSelection.Mode.EXHIBIT_40_PERCENT && p.slots().size() % 5 != 0)
                    throw new IllegalArgumentException("Strict exhibit freeze requires complete 5k accounting domains");
                if (!ids.add(p.id())) throw new IllegalArgumentException("Duplicate parent identity");
                for (int j = 0; j < i; j++) if (overlaps(p.support(), parents.get(j).support()))
                    throw new IllegalArgumentException("Overlapping parent domains");
                fingerprint.add(p.id()); fingerprint.add(p.support().toString());
                fingerprint.add(p.completeCatchmentEvidence()); fingerprint.add(p.rechargeEvidence());
                for (Slot s : p.slots()) {
                    if (named.put(s.id(), s) != null) throw new IllegalArgumentException("Duplicate spatial plan identity");
                    fingerprint.add(s.id()); fingerprint.add(s.support().toString());
                }
            }
            slots = Map.copyOf(named);
            this.erosionSources = List.copyOf(erosionSources);
            this.supplies = erosionSources.isEmpty() ? Map.of() : new MetreErosionInventory(erosionSources).supplies();
            for (var source : this.erosionSources) {
                if (parents.stream().noneMatch(p -> contains(p.support(), source.patch().bounds())))
                    throw new IllegalArgumentException("Erosion stock is outside the frozen closed domain");
                fingerprint.add(source.resource().sourceId()); fingerprint.add(source.geometryRelation());
                fingerprint.add(Long.toString(source.solidCubicMetres()));
            }
            world = new WorldRecipe(1, seed, algorithmVersion, deps, digest(criteria.toString()), VERSION,
                    digest(fingerprint.toArray(String[]::new)), minY, maxY, 1, 1_000_000, workLimit,
                    parents.stream().map(p -> new WorldRecipe.DomainSpec(p.id(), p.slots().size(), selectionMode)).toList(),
                    selectionMode);
            Map<String, String> bound = new TreeMap<>();
            for (ExhibitSelection.Domain d : world.accountingDomains()) {
                Parent p = parents.stream().filter(v -> v.id().equals(d.id())).findFirst().orElseThrow();
                for (int i = 0; i < p.slots().size(); i++) bound.put(p.slots().get(i).id(), d.planIds().get(i));
            }
            planIds = Map.copyOf(bound);
        }
        public WorldRecipe world() { return world; }
        public List<Parent> parents() { return parents; }
        public Map<String, String> planIds() { return planIds; }
        public Map<ExhibitSelection.Resource, Long> supplies() { return supplies; }
        public java.util.Optional<MetreRegionalEnvironment> commonEnvironment(){return java.util.Optional.ofNullable(common);}
        public java.util.Optional<String> finalClassifierVersion(){return java.util.Optional.ofNullable(finalClassifier).map(FinalGeometryClassifier::version);}

        public Compilation compile(List<Geometry> staged) {
            com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            Map<String, List<ExhibitSelection.Candidate>> pools = new HashMap<>();
            Map<String, Geometry> geometryByCandidate = new HashMap<>();
            Map<String, String> summaries = new HashMap<>();
            for (Geometry g : List.copyOf(staged)) {
                com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
                if(common==null&&g.lineage()!=null)throw new IllegalArgumentException("Tracked V4 content requires a common-environment spatial freeze");
                if(common!=null&&(g.lineage()==null||!common.fingerprint().equals(g.lineage().environment().fingerprint())))
                    throw new IllegalArgumentException("Spatial V4 candidate belongs to another common environment");
                Slot s = slots.get(g.slotId());
                if (s == null || !s.support().equals(g.dry().bounds()))
                    throw new IllegalArgumentException("Unknown identity or incomplete candidate support: " + g.slotId());
                if (g.materials() == null || !g.materials().binds(g.dry()))
                    throw new IllegalArgumentException("Missing or mismatched bounded material witness: " + g.slotId());
                if (!supplies.keySet().containsAll(g.materials().demand().keySet()))
                    throw new IllegalArgumentException("Deposit names unmeasured transport stock: " + g.slotId());
                if (g.materials().deposits().stream().anyMatch(d -> d.maxSurfaceY() >= world.selectionRecipe().maxYExclusive()))
                    throw new IllegalArgumentException("Measured deposit exceeds the metre envelope");
                // Frozen source removals may not be silently replaced by a candidate's different substrate.
                for (var source : erosionSources) if (overlaps(source.patch().bounds(), s.support())) {
                    var b = source.patch().bounds();
                    boolean executedIncrement=source.patch().lineage().isPresent()&&g.lineage()!=null
                            &&source.patch().lineage().orElseThrow().current().stage()==MetreGenerationEvents.Stage.DETACHMENT
                            &&g.lineage().nodes().stream().anyMatch(node->node.id().equals(source.patch().lineage().orElseThrow().focus()));
                    if (b.equals(s.support()) && !source.patch().witness().patchFingerprint().equals(g.dry().witness().patchFingerprint())&&!executedIncrement)
                        throw new IllegalArgumentException("Candidate replaced the frozen erosion source witness");
                    int minX = Math.max(b.minX(), s.support().minX()), minZ = Math.max(b.minZ(), s.support().minZ());
                    long endX = Math.min((long) b.minX() + b.width(), (long) s.support().minX() + s.support().width());
                    long endZ = Math.min((long) b.minZ() + b.depth(), (long) s.support().minZ() + s.support().depth());
                    for (int z = minZ; z < endZ; z++) for (int x = minX; x < endX; x++)
                        if (Double.compare(source.patch().stagedHeight(x, z), g.dry().stagedHeight(x, z)) != 0)
                            throw new IllegalArgumentException("Candidate changed independently measured erosion support");
                }
                double min = Double.POSITIVE_INFINITY, max = Double.NEGATIVE_INFINITY; long wet = 0;
                if (g.water() != null && (!g.water().dry().bounds().equals(s.support())
                        || !g.water().witness().dryFingerprint().equals(g.dry().witness().patchFingerprint())))
                    throw new IllegalArgumentException("Water does not bind the exact selected dry support");
                if(g.water()!=null)g.water().requireMaterials(g.materials());
                for (int dz = 0; dz < s.support().depth(); dz++) for (int dx = 0; dx < s.support().width(); dx++) {
                    if(dx==0)com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
                    int x = s.support().minX() + dx, z = s.support().minZ() + dz;
                    double h = g.materials().finalSurfaceY(g.dry(), x, z);
                    if (!Double.isFinite(h) || h < world.selectionRecipe().minY() || h >= world.selectionRecipe().maxYExclusive())
                        throw new IllegalArgumentException("Candidate surface outside metre envelope");
                    min = Math.min(min, h); max = Math.max(max, h);
                    if (g.water() != null && g.water().stagedColumn(x, z).waterFirstAirY().isPresent()) {
                        int air = g.water().stagedColumn(x, z).waterFirstAirY().orElseThrow();
                        if (air > world.selectionRecipe().maxYExclusive()) throw new IllegalArgumentException("Water exceeds envelope");
                        wet++;
                    }
                }
                boolean relief = max - min >= criteria.reliefMetres(), standing = wet >= criteria.standingWaterColumns();
                boolean special = relief || standing;
                FinalClassification classification=finalClassifier==null?null:finalClassifier.observe(g,Math.toIntExact(area(s.support())));
                if(classification!=null){
                    if(classification.role()==FinalRole.UNKNOWN)throw new NaturalValidationFailure(classification.family()+": "+classification.scope());
                    special=classification.role()==FinalRole.SPECIAL;
                }
                String plan = planIds.get(s.id());
                // Seed affects only the surrounding recipe/tie order, never candidate geometry, support, or role.
                String geometryId = digest(s.id(), g.alternativeId(), g.dry().witness().patchFingerprint(),
                        g.materials().fingerprint(), g.water() == null ? "" : g.water().witness().fingerprint());
                String candidateId = "candidate/" + (g.lineage()==null?geometryId:digest(geometryId,g.lineage().fingerprint()));
                if (geometryByCandidate.put(candidateId, g) != null) throw new IllegalArgumentException("Duplicate candidate identity");
                Set<String> relations = new HashSet<>(Set.of(g.dry().geometryRelation(), "spatial-support/" + digest(s.id(), s.support().toString())));
                if (g.water() != null) relations.add(g.water().geometryRelation());
                relations.add(g.materials().geometryRelation());
                g.materials().geology().ifPresent(geology->relations.add(geology.geometryRelation()));
                g.materials().deposits().forEach(deposit -> relations.add(deposit.geometryRelation()));
                erosionSources.forEach(source -> relations.add(source.geometryRelation()));
                if(classification!=null)relations.add("final-classification/"+digest(finalClassifier.version(),classification.toString(),geometryId));
                // The existing metre readers intentionally require their own
                // exact witness summary.  Material evidence is bound through
                // the candidate identity and relation above, rather than
                // corrupting that established staged-reader contract.
                String summary = g.water() == null ? g.dry().witness().toString() : g.water().witness().toString();
                summaries.put(candidateId, summary);
                String family = standing ? "prototype:standing-water" : relief ? "prototype:relief" : "prototype:ordinary";
                if(classification!=null)family=classification.family();
                String focusWitness = !special ? null : classification == null
                        ? "witness/" + digest(plan, summary, g.materials().fingerprint())
                        : "witness/" + digest(finalClassifier.version(), classification.evidence());
                var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), special, family,
                        focusWitness, g.materials().demand(), relations);
                pools.computeIfAbsent(plan, ignored -> new ArrayList<>()).add(new ExhibitSelection.Candidate(candidateId, plan, outcome, Set.of()));
            }
            if (!pools.keySet().equals(new HashSet<>(planIds.values()))) throw new IllegalArgumentException("Missing spatial plan identities; denominator cannot shrink");
            ExhibitSelection.Contract contract = world.selectionContract(pools, supplies, 0);
            ExhibitSelection.Result result = ExhibitSelection.solve(contract);
            ApprovedPlanProvider provider;
            if (result.status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL) {
                Map<String, String> witnesses = new HashMap<>();
                result.selected().forEach((plan, candidate) -> witnesses.put(plan, summaries.get(candidate.id())));
                provider = new ApprovedPlanProvider(ApprovedPlan.approve(world, contract, result, dependencyDigest, witnesses));
            } else {
                provider = new ApprovedPlanProvider();
                provider.publishFailure(world, contract, result, result.detail());
            }
            return new Compilation(this, contract, result, provider, Map.copyOf(geometryByCandidate));
        }
    }

    /** Failure keeps the entire immutable domain and candidate pool, and exposes no selected reader. */
    public static final class Compilation {
        private final Frozen frozen;
        private final ExhibitSelection.Contract contract;
        private final ExhibitSelection.Result result;
        private final ApprovedPlanProvider provider;
        private final Map<String, Geometry> geometries;
        private Compilation(Frozen f, ExhibitSelection.Contract c, ExhibitSelection.Result r, ApprovedPlanProvider p, Map<String, Geometry> g) {
            frozen = f; contract = c; result = r; provider = p; geometries = g;
        }
        /** Executed selected candidates only; failed approval creates no selection node. */
        public java.util.Optional<MetreGenerationEvents.Lineage> eventTree() {
            if(frozen.common==null||result.status()!=ExhibitSelection.Status.FEASIBLE_FOR_POOL)return java.util.Optional.empty();
            var selected=result.selected().values().stream().map(c->geometries.get(c.id()).lineage()).toList();
            var read=provider.consume(frozen.world,contract);
            if(read.status()!=ApprovedPlanProvider.ReadStatus.APPROVED)throw new IllegalStateException("Selected event tree approval revoked");
            return java.util.Optional.of(MetreGenerationEvents.append(selected.get(0),MetreGenerationEvents.Stage.SELECTION,
                    read.plan().orElseThrow().approvalFingerprint(),selected.subList(1,selected.size()).toArray(MetreGenerationEvents.Lineage[]::new)));
        }
        public ExhibitSelection.Contract contract() { return contract; }
        public ExhibitSelection.Result result() { return result; }
        public ApprovedPlanProvider provider() { return provider; }
        /** The frozen recipe used by this compilation; callers must not substitute a V3 recipe. */
        public WorldRecipe world() { return frozen.world; }

        /**
         * Return the exact selected dry/wet supports in approval order. This is
         * the only supported bridge from compilation to a native-metre reader;
         * callers cannot manufacture a support from a plan id alone.
         */
        public List<NativeMetreColumnSource.Binding> bindings() {
            return provider.withApprovalRead(() -> {
                var read = provider.consume(frozen.world, contract);
                if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED)
                    throw new IllegalStateException("Spatial planning blocked: " + read.status() + " " + read.detail());
                var approved = read.plan().orElseThrow();
                List<NativeMetreColumnSource.Binding> result = new ArrayList<>();
                for (var entry : approved.selected().entrySet()) {
                    Geometry geometry = geometries.get(entry.getValue().id());
                    if (geometry == null) throw new IllegalStateException("Selected geometry identity missing");
                    result.add(new NativeMetreColumnSource.Binding(entry.getKey(), geometry.dry(), geometry.water(), geometry.materials(), frozen.erosionSources));
                }
                return List.copyOf(result);
            });
        }
        /** Exact support lookup; no coordinate hashing, extrapolation, or V3 fallback. */
        public StagedMetreHydrology.Column column(int x, int z) {
            return provider.withApprovalRead(() -> {
                var read = provider.consume(frozen.world, contract);
                if (read.status() != ApprovedPlanProvider.ReadStatus.APPROVED) throw new IllegalStateException("Spatial planning blocked: " + read.status());
                Slot slot = frozen.slots.values().stream().filter(s -> inside(s.support(), x, z)).findFirst()
                        .orElseThrow(() -> new IllegalArgumentException("Outside selected spatial support"));
                String planId = frozen.planIds.get(slot.id());
                var selected = read.plan().orElseThrow().candidateFor(planId);
                Geometry g = geometries.get(selected.id());
                if (g == null) throw new IllegalStateException("Selected geometry identity missing");
                if (g.materials() == null || !selected.outcome().relations().contains(g.materials().geometryRelation()))
                    throw new IllegalStateException("Approved candidate has no matching material witness");
                OptionalInt water = OptionalInt.empty();
                if (g.water() != null) water = g.water().approvedReader(frozen.world, contract, provider, planId).column(x, z).waterFirstAirY();
                else g.dry().approvedReader(frozen.world, contract, provider, planId).height(x, z);
                double h = g.materials().finalSurfaceY(g.dry(), x, z);
                return new StagedMetreHydrology.Column(Math.toIntExact((long) Math.floor(h)), water);
            });
        }
    }
    private static long area(StagedMetrePatch.Bounds b) { return (long) b.width() * b.depth(); }
    private static boolean inside(StagedMetrePatch.Bounds b, int x, int z) {
        return x >= b.minX() && z >= b.minZ() && x < (long) b.minX() + b.width() && z < (long) b.minZ() + b.depth();
    }
    private static boolean contains(StagedMetrePatch.Bounds o, StagedMetrePatch.Bounds i) {
        return i.minX() >= o.minX() && i.minZ() >= o.minZ() && (long) i.minX() + i.width() <= (long) o.minX() + o.width()
                && (long) i.minZ() + i.depth() <= (long) o.minZ() + o.depth();
    }
    private static boolean overlaps(StagedMetrePatch.Bounds a, StagedMetrePatch.Bounds b) {
        return a.minX() < (long) b.minX() + b.width() && b.minX() < (long) a.minX() + a.width()
                && a.minZ() < (long) b.minZ() + b.depth() && b.minZ() < (long) a.minZ() + a.depth();
    }
    private static void text(String s) { if (s == null || s.isBlank()) throw new IllegalArgumentException("Missing evidence or identity"); }
    private static String digest(String... values) {
        try {
            MessageDigest h = MessageDigest.getInstance("SHA-256");
            for (String s : values) { byte[] b = s.getBytes(StandardCharsets.UTF_8); h.update(ByteBuffer.allocate(4).putInt(b.length).array()); h.update(b); }
            return HexFormat.of().formatHex(h.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
}
