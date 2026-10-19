package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.*;
import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalMaterialQueryProgram;
import com.geolab.worldgen.geology.GeologicalCubeMaterialQuery;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;

/** Real dependency-selected joint stages, not an opaque complete-planner node.
 * Product selection is not permission to omit any historical physical process. */
public final class CausalJointCapabilityCompiler {
    public static final String MODEL="causal-joint-dependency-selected-stock-products-v1";
    public static final String EXECUTOR="actual-joint-stock-roof-water-capability-graph-v1";
    public static final String ROCK_EXECUTOR="joint-history-bound-intact-rock-capability-v1";
    public static final String MATERIAL="intact-material",ROCK="intact-rock";
    public static final String SUPPORT="joint-support",HISTORY="joint-history",NODAL="nodal-stocks",SPATIAL="spatial-stocks",
            ROOF="conservative-roof",DOMAIN="hydraulic-domain",TOPOLOGY="hydraulic-topology",STORAGE="basin-storage",WATER="finite-water";
    private CausalJointCapabilityCompiler() { }
    public enum Products { EVOLVED_SURFACE, EVOLVED_SURFACE_AND_FINITE_WATER }
    public record Declaration(Products products,ActivationProfile activation) {
        public Declaration {Objects.requireNonNull(products);Objects.requireNonNull(activation);}
        public boolean requiresWater(){return products==Products.EVOLVED_SURFACE_AND_FINITE_WATER;}
    }
    public record Limits(CausalJointGeologicalCompiler.Limits scientific,PlanningWorkGraph.Limits graph) {
        public Limits {Objects.requireNonNull(scientific);Objects.requireNonNull(graph);}
    }
    public record IntactRockLimits(long maximumMaterialWork,long maximumCubePreparationWork) {
        public IntactRockLimits {
            if(maximumMaterialWork<1||maximumCubePreparationWork<1)throw new IllegalArgumentException("Positive intact-rock stage allowances required");
        }
    }
    public record Outcome(Optional<Program> program,String reason,long workConsumed,List<PlanningWorkGraph.TraceEntry> trace,
                          PlanningWorkGraph.Counts counts) {
        public Outcome {Objects.requireNonNull(program);Objects.requireNonNull(reason);trace=List.copyOf(trace);Objects.requireNonNull(counts);}
        public Program requireComplete(){return program.orElseThrow(()->new IllegalStateException("UNKNOWN joint capability graph: "+reason));}
    }
    record CompilationAttempt(Outcome outcome,List<NaturalJointGeologicalSupport.Tile> supportTiles,
                              Optional<SparseBasinBoundaryFeedback.Feedback> boundaryFeedback) {
        CompilationAttempt {supportTiles=List.copyOf(supportTiles);Objects.requireNonNull(boundaryFeedback);}
    }
    public static ResolvedRecipe recipe(CausalRockComponentCompiler.Manifest manifest,CausalJointGeologicalCompiler.Exterior exterior,
                                        Declaration declaration,Limits limits) {
        Objects.requireNonNull(manifest);Objects.requireNonNull(exterior);Objects.requireNonNull(declaration);Objects.requireNonNull(limits);
        var l=limits.scientific();var base=manifest.geology().approval().recipe();
        var original=manifest.spatialStockRecipe(exterior.fingerprint(),l.nodal(),l.spatial());
        var modules=new TreeMap<>(base.modules());
        modules.put(SUPPORT,NaturalJointGeologicalSupport.MODEL);modules.put("continuous-rock-source",GeologicalContinuousProfile.VERSION);
        modules.put("nodal-geological-prisms",SparseRockModel.VERSION);modules.put("finite-stream-power-proxy",SparseLandscapeEvolution.VERSION);
        modules.put("surface-routing",SparseLandscapeEvolution.PRIMAL_ROUTING);modules.put(NODAL,SparseSedimentStratigraphy.STOCK_EXECUTOR);
        modules.put(SPATIAL,SparseSpatialSedimentStratigraphy.MODEL+"/"+SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR);
        modules.put("metered-reconstruction",SparseHistoryReconstruction.METERED_PREPARATION_VERSION);
        modules.put(ROOF,SparseConservativeSedimentStratigraphy.MODEL+"/"+SparseConservativeSedimentStratigraphy.EXECUTOR);
        modules.put("capability-graph",EXECUTOR);
        if(declaration.requiresWater()) {
            modules.put(DOMAIN,SparseConservativeHydraulicDomain.EXECUTOR);modules.put(TOPOLOGY,SparseExactHydraulicTopology.EXECUTOR);
            modules.put(STORAGE,SparseExactBasinStorage.EXECUTOR);modules.put(WATER,SparseConservativeBasinWater.MODEL+"/"+SparseConservativeBasinWater.EXECUTOR);
            modules.put("water-snapshot",CausalConservativeWaterCompiler.EXECUTOR);
        }
        var options=new TreeMap<>(original.options());options.remove("final-water");
        options.put("joint-support-limits",l.support().toString());options.put("joint-maximum-expansions",Integer.toString(l.maximumExpansions()));
        options.put("sediment-roof-limits",l.water().sediment().toString());
        if(declaration.requiresWater())options.put("conservative-water-limits",l.water().toString());
        options.put("products",declaration.products().name());options.put("activation-profile",declaration.activation().declaredProfile());
        options.put("activation-scope",declaration.activation().scope().id());options.put("activation-layers",declaration.activation().layers().toString());
        options.put("graph-admission",limits.graph().toString());
        return ResolvedRecipe.resolve(base.scope(),base.seed(),MODEL,"qa-only/"+EXECUTOR,modules,options);
    }
    public static ResolvedRecipe recipeWithIntactRock(CausalRockComponentCompiler.Manifest manifest,CausalJointGeologicalCompiler.Exterior exterior,
                                                      Declaration declaration,Limits limits,IntactRockLimits rockLimits) {
        return withIntactRockRecipe(recipe(manifest,exterior,declaration,limits),rockLimits);
    }
    static ResolvedRecipe withIntactRockRecipe(ResolvedRecipe base,IntactRockLimits limits) {
        Objects.requireNonNull(limits);var modules=new TreeMap<>(base.modules());var options=new TreeMap<>(base.options());
        modules.put(MATERIAL,GeologicalMaterialQueryProgram.VERSION);modules.put(ROCK,ROCK_EXECUTOR);
        modules.put("whole-cube-source-properties",GeologicalCubeMaterialQuery.VERSION);
        modules.put("remaining-rock-query",CausalRockEvolutionCompiler.ROCK_QUERY_VERSION);
        modules.put("remaining-rock-column",CausalRockEvolutionCompiler.ROCK_COLUMN_VERSION);
        options.put("intact-rock-limits",limits.toString());
        return ResolvedRecipe.resolve(base.scope(),base.seed(),base.algorithmVersion()+"/"+ROCK_EXECUTOR,"qa-only/"+ROCK_EXECUTOR,modules,options);
    }
    private static final class Stop extends RuntimeException {Stop(String reason){super(reason);}}
    private static final class Work {
        final long maximum;long used;String failure;
        final Map<String,Long> charges=new TreeMap<>(),water=new TreeMap<>();
        NaturalJointGeologicalSupport.Expansion support;
        Optional<SparseBasinBoundaryFeedback.Feedback> feedback=Optional.empty();
        Work(long maximum){this.maximum=maximum;}
        void fail(String reason){if(failure==null)failure=reason;throw new Stop(reason);}
        void charge(String id,long amount) {
            PlanningCancellation.checkpoint();if(amount<0||amount>maximum-used)fail(id+"_WORK_EXHAUSTED");
            used+=amount;charges.merge(id,amount,Math::addExact);
        }
        long remaining(String stage){if(used>=maximum)fail(stage+"_WORK_EXHAUSTED");return maximum-used;}
        void water(String id,long amount){charge(id,amount);water.put(id,amount);}
    }
    private static PlanningWorkGraph.Component component(String id,PlanningLayer layer,List<String> dependencies,PlanningWorkGraph.Work body,Work work) {
        return new PlanningWorkGraph.Component(id,layer,DetectorPhase.D4_EXACT,dependencies,LayerAvailability.ACTIVE,1,values->{
            work.charge("graph-dispatch",1);return body.run(values);
        });
    }
    private static <T>T value(Map<String,Object> values,String id,Class<T> type){return type.cast(values.get(id));}
    public static Outcome compile(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                  CausalJointGeologicalCompiler.Exterior exterior,Declaration declaration,Limits limits) {
        return compileAttempt(manifest,requested,exterior,declaration,limits,recipe(manifest,exterior,declaration,limits),
                manifest.maximumCombinedWork(),false).outcome();
    }
    public static Outcome compileWithIntactRock(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                                CausalJointGeologicalCompiler.Exterior exterior,Declaration declaration,Limits limits,IntactRockLimits rockLimits) {
        return compileAttempt(manifest,requested,exterior,declaration,limits,recipeWithIntactRock(manifest,exterior,declaration,limits,rockLimits),
                manifest.maximumCombinedWork(),false,Optional.of(rockLimits)).outcome();
    }
    static CompilationAttempt compileAttempt(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                  CausalJointGeologicalCompiler.Exterior exterior,Declaration declaration,Limits limits,
                                  ResolvedRecipe selected,long remainingWork,boolean boundaryDiagnostics) {
        return compileAttempt(manifest,requested,exterior,declaration,limits,selected,remainingWork,boundaryDiagnostics,Optional.empty());
    }
    static CompilationAttempt compileAttempt(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                  CausalJointGeologicalCompiler.Exterior exterior,Declaration declaration,Limits limits,
                                  ResolvedRecipe selected,long remainingWork,boolean boundaryDiagnostics,Optional<IntactRockLimits> rockLimits) {
        Objects.requireNonNull(requested);PlanningCancellation.checkpoint();
        if(remainingWork<0)throw new IllegalArgumentException("Negative remaining capability work");
        Objects.requireNonNull(rockLimits);
        var work=new Work(Math.min(manifest.maximumCombinedWork(),remainingWork));var l=limits.scientific();var components=new ArrayList<PlanningWorkGraph.Component>();
        String root=declaration.requiresWater()?WATER:ROOF;
        components.add(component(SUPPORT,PlanningLayer.L5,List.of(),values->{
            if(requested.isEmpty()||requested.size()>l.support().maximumTiles())work.fail("SUPPORT_TILE_LIMIT");
            var expansion=CausalJointGeologicalCompiler.prepareSupport(manifest,requested,exterior,l,selected,work.remaining(SUPPORT));
            work.support=expansion;
            work.charge(SUPPORT,expansion.outcome().workConsumed());
            if(expansion.outcome().prepared().isEmpty())work.fail("SUPPORT_"+expansion.outcome().reason());return expansion;
        },work));
        components.add(component(HISTORY,PlanningLayer.L4,List.of(SUPPORT),values->{
            var prepared=value(values,SUPPORT,NaturalJointGeologicalSupport.Expansion.class).outcome().requireComplete();
            var result=prepared.execute(work.remaining(HISTORY));work.charge(HISTORY,result.workConsumed()-prepared.preparationWork());
            if(result.value().isEmpty())work.fail(result.reason());return result.requireComplete();
        },work));
        components.add(component(NODAL,PlanningLayer.L1,List.of(HISTORY),values->{
            var joint=value(values,HISTORY,NaturalJointGeologicalSupport.Executed.class);var n=l.nodal();
            var result=SparseSedimentStratigraphy.compileStocks(joint.history(),joint.executedPlan(),new SparseSedimentStratigraphy.Limits(
                    n.maximumNodes(),n.maximumLayers(),n.maximumComponents(),Math.min(n.maximumWork(),work.remaining(NODAL))));
            work.charge(NODAL,result.workConsumed());if(result.program().isEmpty())work.fail("NODAL_"+result.reason());return result.requireComplete();
        },work));
        components.add(component(SPATIAL,PlanningLayer.L1,List.of(HISTORY,NODAL),values->{
            var joint=value(values,HISTORY,NaturalJointGeologicalSupport.Executed.class);var n=l.spatial();
            var result=SparseSpatialSedimentStratigraphy.compileJointStocks(joint,value(values,NODAL,SparseSedimentStratigraphy.StockProgram.class),
                    new SparseSpatialSedimentStratigraphy.Limits(n.maximumNodes(),n.maximumLayers(),n.maximumEntries(),Math.min(n.maximumWork(),work.remaining(SPATIAL))));
            work.charge(SPATIAL,result.workConsumed());if(result.value().isEmpty())work.fail("SPATIAL_"+result.reason());return result.requireComplete();
        },work));
        components.add(component(ROOF,PlanningLayer.L1,List.of(SPATIAL,NODAL),values->{
            var n=l.water().sediment();var result=value(values,SPATIAL,SparseSpatialSedimentStratigraphy.Program.class).reconstructConservativeStocks(
                    value(values,NODAL,SparseSedimentStratigraphy.StockProgram.class),new SparseSedimentStockProjection.Limits(n.maximumTriangles(),n.maximumNodes(),
                            n.maximumLayers(),n.maximumEntries(),n.maximumRationalBits(),Math.min(n.maximumWork(),work.remaining(ROOF))));
            work.water("sediment",result.workConsumed());if(result.program().isEmpty())work.fail("SEDIMENT_"+result.reason());return result.requireComplete();
        },work));
        components.add(component(DOMAIN,PlanningLayer.L3,List.of(ROOF,HISTORY),values->{
            var n=l.water().domain();var result=value(values,ROOF,SparseConservativeSedimentStratigraphy.Program.class).prepareHydraulicDomain(
                    value(values,HISTORY,NaturalJointGeologicalSupport.Executed.class).history(),new SparseConservativeHydraulicDomain.Limits(
                            n.maximumNodes(),n.maximumTriangles(),n.maximumRationalBits(),Math.min(n.maximumWork(),work.remaining(DOMAIN))));
            work.water("domain",result.workConsumed());if(result.domain().isEmpty())work.fail("DOMAIN_"+result.reason());return result.requireComplete();
        },work));
        components.add(component(TOPOLOGY,PlanningLayer.L3,List.of(DOMAIN),values->{
            var n=l.water().topology();var result=value(values,DOMAIN,SparseConservativeHydraulicDomain.Domain.class).prepareTopology(
                    new SparseExactHydraulicTopology.Limits(n.maximumBasins(),Math.min(n.maximumWork(),work.remaining(TOPOLOGY))));
            work.water("topology",result.workConsumed());if(result.forest().isEmpty())work.fail("TOPOLOGY_"+result.reason());return result.requireComplete();
        },work));
        components.add(component(STORAGE,PlanningLayer.L2,List.of(DOMAIN,TOPOLOGY),values->{
            var n=l.water().storage();var result=SparseExactBasinStorage.compile(value(values,DOMAIN,SparseConservativeHydraulicDomain.Domain.class),
                    value(values,TOPOLOGY,SparseExactHydraulicTopology.Forest.class),new SparseExactBasinStorage.Limits(n.maximumBasins(),n.maximumTriangles(),
                            Math.min(n.maximumWork(),work.remaining(STORAGE))));
            work.water("storage",result.workConsumed());if(result.program().isEmpty())work.fail("STORAGE_"+result.reason());return result.requireComplete();
        },work));
        components.add(component(WATER,PlanningLayer.L2,List.of(ROOF,DOMAIN,TOPOLOGY,STORAGE),values->{
            var n=l.water().allocation();var result=SparseConservativeBasinWater.solve(value(values,STORAGE,SparseExactBasinStorage.Program.class),
                    new SparseConservativeBasinWater.Limits(n.maximumBasins(),n.maximumPools(),n.maximumRefinements(),Math.min(n.maximumWork(),work.remaining(WATER))));
            work.water("allocation",result.workConsumed());
            if(result.allocation().isEmpty()) {
                if(boundaryDiagnostics&&result.boundaryContact().isPresent()) {
                    var feedback=SparseBasinBoundaryFeedback.locate(value(values,DOMAIN,SparseConservativeHydraulicDomain.Domain.class),
                            value(values,TOPOLOGY,SparseExactHydraulicTopology.Forest.class),value(values,STORAGE,SparseExactBasinStorage.Program.class),
                            result.boundaryContact().orElseThrow(),work.remaining("BOUNDARY_FEEDBACK"));
                    work.charge("boundary-feedback",feedback.workConsumed());
                    if(feedback.feedback().isEmpty())work.fail("BOUNDARY_FEEDBACK_"+feedback.reason());
                    work.feedback=feedback.feedback();
                }
                work.fail("ALLOCATION_"+result.reason());
            }
            long owner=1L+work.water.size();work.water("water-snapshot",owner);
            var charges=new TreeMap<>(work.water);charges.put("snapshot",charges.remove("water-snapshot"));
            return CausalConservativeWaterCompiler.freezeCompleted(value(values,ROOF,SparseConservativeSedimentStratigraphy.Program.class),
                    value(values,DOMAIN,SparseConservativeHydraulicDomain.Domain.class),value(values,TOPOLOGY,SparseExactHydraulicTopology.Forest.class),
                    result.requireComplete(),charges,charges.values().stream().mapToLong(Long::longValue).reduce(0,Math::addExact));
        },work));
        if(rockLimits.isPresent()) {
            var r=rockLimits.orElseThrow();
            // Failed hydraulic retries must not prepare material/thermal queries.
            components.add(component(MATERIAL,PlanningLayer.L1,List.of(root),values->{
                var material=GeologicalMaterialQueryProgram.compile(manifest.geology().declaration().history(),
                        Math.min(r.maximumMaterialWork(),work.remaining(MATERIAL)));
                work.charge(MATERIAL,material.workConsumed());if(material.program().isEmpty())work.fail("MATERIAL_WORK_EXHAUSTED");
                return material.requireComplete();
            },work));
            components.add(component(ROCK,PlanningLayer.L1,List.of(MATERIAL,HISTORY),values->{
                var material=value(values,MATERIAL,GeologicalMaterialQueryProgram.class);
                var cubes=GeologicalCubeMaterialQuery.compile(material,Math.min(r.maximumCubePreparationWork(),work.remaining(ROCK)));
                work.charge(ROCK,cubes.workConsumed());if(cubes.program().isEmpty())work.fail("ROCK_"+cubes.reason());
                work.charge("intact-rock-snapshot",1);
                return CausalRockEvolutionCompiler.freezeRockQuery(material,cubes.requireComplete(),
                        value(values,HISTORY,NaturalJointGeologicalSupport.Executed.class).reconstruction().finalField(),manifest.minimumSourcedY());
            },work));
        }
        // Regional selections never activate these placeholders. A full-world
        // declaration cannot pass by treating missing L6/L7 as computed facts.
        components.add(new PlanningWorkGraph.Component("world-frame",PlanningLayer.L7,DetectorPhase.D1_COARSE,List.of(),LayerAvailability.UNAVAILABLE,0,null));
        components.add(new PlanningWorkGraph.Component("macro-coordination",PlanningLayer.L6,DetectorPhase.D2_TOPOLOGY,List.of("world-frame"),LayerAvailability.UNAVAILABLE,0,null));
        var roots=rockLimits.isPresent()?List.of(root,ROCK):List.of(root);
        var gates=List.of(new PlanningWorkGraph.Gate("declared-inputs",DetectorPhase.D0_BUDGET,values->{
            if(declaration.activation().scope()!=selected.scope())return PlanningWorkGraph.Verdict.unknown("Activation scope differs from actual manifest");
            if(declaration.requiresWater()&&manifest.finalWater().isPresent())return PlanningWorkGraph.Verdict.unknown("Distinct final-water laws cannot be selected together");
            return PlanningWorkGraph.Verdict.pass();
        }),new PlanningWorkGraph.Gate("selected-product-integrity",DetectorPhase.D4_EXACT,roots,values->{
            work.charge("product-gate",1);
            if(!value(values,ROOF,SparseConservativeSedimentStratigraphy.Program.class).wholeSupportStockConserved())return PlanningWorkGraph.Verdict.reject("Incomplete stock-roof owner");
            if(rockLimits.isPresent()) {
                var rock=value(values,ROCK,CausalRockEvolutionCompiler.RockQuery.class);
                if(!rock.sourceHistoryFingerprint().equals(manifest.geology().declaration().history().fingerprint())
                        ||!rock.finalGeometryFingerprint().equals(value(values,HISTORY,NaturalJointGeologicalSupport.Executed.class).reconstruction().finalField().fingerprint()))
                    return PlanningWorkGraph.Verdict.reject("Foreign remaining-rock source or final bed");
            }
            return PlanningWorkGraph.Verdict.pass();
        }));
        var graph=new PlanningWorkGraph(components,gates);
        var activation=declaration.activation().scope()==WorldScope.GLOBAL?graph.activateFull(declaration.activation(),limits.graph())
                :graph.activate(declaration.activation(),roots,limits.graph());
        var execution=graph.execute(activation);
        if(execution.verdict().outcome()!=PlanningWorkGraph.Outcome.PASS)
            return attempt(new Outcome(Optional.empty(),work.failure==null?String.join("; ",execution.verdict().reasons()):work.failure,work.used,execution.trace(),execution.counts()),work);
        try {
            work.charge("snapshot",1L+work.charges.size()+execution.trace().size());
            var joint=value(execution.values(),HISTORY,NaturalJointGeologicalSupport.Executed.class);
            var source=value(execution.values(),ROOF,SparseConservativeSedimentStratigraphy.Program.class);
            var water=declaration.requiresWater()?Optional.of(value(execution.values(),WATER,CausalConservativeWaterCompiler.Program.class))
                    :Optional.<CausalConservativeWaterCompiler.Program>empty();
            PlanningCancellation.checkpoint();
            return attempt(new Outcome(Optional.of(new Program(selected,source,water,joint.history().fingerprint(),joint.reconstruction().fingerprint(),
                    work.charges,work.used,execution.trace(),execution.counts(),rockLimits.isPresent()
                            ?Optional.of(value(execution.values(),ROCK,CausalRockEvolutionCompiler.RockQuery.class)):Optional.empty())),"NONE",work.used,execution.trace(),execution.counts()),work);
        }catch(Stop failure){return attempt(new Outcome(Optional.empty(),work.failure,work.used,execution.trace(),execution.counts()),work);}
    }
    private static CompilationAttempt attempt(Outcome outcome,Work work) {
        return new CompilationAttempt(outcome,work.support==null?List.of():work.support.supportTiles(),work.feedback);
    }
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final SparseConservativeSedimentStratigraphy.Program surface;
        private final Optional<CausalConservativeWaterCompiler.Program> water;
        private final String history,reconstruction,fingerprint;
        private final Map<String,Long> stageWork;
        private final long work;
        private final List<PlanningWorkGraph.TraceEntry> trace;
        private final PlanningWorkGraph.Counts counts;
        private final Optional<CausalRockEvolutionCompiler.RockQuery> intactRock;
        private Program(ResolvedRecipe recipe,SparseConservativeSedimentStratigraphy.Program surface,Optional<CausalConservativeWaterCompiler.Program> water,
                        String history,String reconstruction,Map<String,Long> charges,long work,List<PlanningWorkGraph.TraceEntry> trace,PlanningWorkGraph.Counts counts,
                        Optional<CausalRockEvolutionCompiler.RockQuery> intactRock) {
            this.recipe=recipe;this.surface=surface;this.water=water;this.history=history;this.reconstruction=reconstruction;
            stageWork=Collections.unmodifiableMap(new TreeMap<>(charges));this.work=work;this.trace=List.copyOf(trace);this.counts=counts;
            this.intactRock=intactRock;
            String original=GeologicalHistory.digest(EXECUTOR,recipe.fingerprint().hex(),surface.fingerprint(),water.map(CausalConservativeWaterCompiler.Program::fingerprint).orElse("UNAVAILABLE"),history,reconstruction);
            fingerprint=intactRock.map(r->GeologicalHistory.digest(ROCK_EXECUTOR,original,r.fingerprint())).orElse(original);
        }
        public ResolvedRecipe recipe(){return recipe;}
        public SparseConservativeSedimentStratigraphy.Program surface(){return surface;}
        public Optional<CausalConservativeWaterCompiler.Program> finiteWater(){return water;}
        public CausalConservativeWaterCompiler.Program requireWater(){return water.orElseThrow(()->new IllegalStateException("Finite-water capability not selected"));}
        public String historyFingerprint(){return history;}
        public String reconstructionFingerprint(){return reconstruction;}
        public String fingerprint(){return fingerprint;}
        public Map<String,Long> stageWork(){return stageWork;}
        public long workConsumed(){return work;}
        public List<PlanningWorkGraph.TraceEntry> trace(){return trace;}
        public PlanningWorkGraph.Counts counts(){return counts;}
        public Optional<CausalRockEvolutionCompiler.RockQuery> intactRock(){return intactRock;}
        public CausalRockEvolutionCompiler.RockQuery requireIntactRock(){return intactRock.orElseThrow(()->new IllegalStateException("Intact-rock capability not selected"));}
        public CausalConservativeJointColumnQuery.Outcome conservativeJointCells(int x,int z,List<Integer> requested,
                                                                                CausalConservativeJointColumnQuery.Limits limits) {
            return CausalConservativeJointColumnQuery.query(this,x,z,requested,limits);
        }
        public CausalConservativeJointColumnQuery.Outcome conservativeJointCellsWithIntactPortions(int x,int z,List<Integer> requested,
                                                                                                  CausalConservativeJointColumnQuery.Limits limits) {
            return CausalConservativeJointColumnQuery.queryWithIntactPortions(this,x,z,requested,limits);
        }
        public CausalConservativeJointColumnQuery.Outcome conservativeJointCellsWithPartitionedRock(int x,int z,List<Integer> requested,
                CausalConservativeJointColumnQuery.Limits limits,CausalConservativeJointColumnQuery.SourceRefinement refinement) {
            return CausalConservativeJointColumnQuery.queryWithPartitionedRock(this,x,z,requested,limits,refinement);
        }
        public CausalConservativeColumnPartition.Outcome conservativeSourcePartition(int x,int z,int firstY,int count,
                                                                                     CausalConservativeJointColumnQuery.Limits limits) {
            return CausalConservativeColumnPartition.compile(this,x,z,firstY,count,limits);
        }
        public SparseConservativeStockOwnership.OpenOutcome createSedimentOwnershipSession(SparseConservativeStockOwnership.Limits limits) {
            return SparseConservativeStockOwnership.open(surface,limits);
        }
        public CausalConservativeColumnPartition.OwnedOutcome claimConservativeSourceWindow(SparseConservativeStockOwnership.Session session,
                int x,int z,int firstY,int count,CausalConservativeJointColumnQuery.Limits limits) {
            return CausalConservativeColumnPartition.claim(this,session,x,z,firstY,count,limits);
        }
        public boolean wholeHistoryRockMassClosureProved(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
}
