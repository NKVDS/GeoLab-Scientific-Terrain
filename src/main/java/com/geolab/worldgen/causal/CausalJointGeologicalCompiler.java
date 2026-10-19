package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.ResolvedRecipe;
import com.geolab.worldgen.geology.GeologicalContinuousProfile;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;

/** Intrinsic geology -> unsolved joint support -> one history -> stock-roof
 * water. Staging only: no exterior discovery, archive/world or native authority. */
public final class CausalJointGeologicalCompiler {
    public static final String MODEL="causal-joint-original-primal-geological-stock-water-v1";
    public static final String EXECUTOR="causal-joint-geological-stock-water-compiler-v1";
    private CausalJointGeologicalCompiler() { }
    public interface Exterior extends CausalWetCompiler.Exterior {
        NaturalSparseParentPlan.BoundaryWitness routingWitness(NaturalJointGeologicalSupport.RoutingBoundaryQuery query);
    }
    public record Limits(NaturalJointGeologicalSupport.Limits support,int maximumExpansions,
                         SparseSedimentStratigraphy.Limits nodal,SparseSpatialSedimentStratigraphy.Limits spatial,
                         CausalConservativeWaterCompiler.Limits water) {
        public Limits {
            Objects.requireNonNull(support);Objects.requireNonNull(nodal);Objects.requireNonNull(spatial);Objects.requireNonNull(water);
            if(maximumExpansions<0)throw new IllegalArgumentException("Negative joint expansion allowance");
        }
    }
    public record Outcome(Optional<Program> program,String reason,long workConsumed,
                          List<NaturalJointGeologicalSupport.Tile> supportTiles,
                          Optional<SparseBasinBoundaryFeedback.Feedback> boundaryFeedback) {
        public Outcome {Objects.requireNonNull(program);Objects.requireNonNull(reason);supportTiles=List.copyOf(supportTiles);Objects.requireNonNull(boundaryFeedback);}
        public Outcome(Optional<Program> program,String reason,long workConsumed){this(program,reason,workConsumed,List.of(),Optional.empty());}
        public Program requireComplete(){return program.orElseThrow(()->new IllegalStateException("UNKNOWN joint geological chain: "+reason));}
    }
    public static ResolvedRecipe recipe(CausalRockComponentCompiler.Manifest manifest,Exterior exterior,Limits limits) {
        Objects.requireNonNull(manifest);Objects.requireNonNull(exterior);Objects.requireNonNull(limits);
        // Reuse intrinsic option encoding, but declare only actually executed modules.
        var original=manifest.conservativeWaterRecipe(exterior.fingerprint(),limits.nodal(),limits.spatial(),limits.water());
        var base=manifest.geology().approval().recipe();var modules=new TreeMap<>(base.modules());
        modules.put("joint-original-support",NaturalJointGeologicalSupport.MODEL);
        modules.put("continuous-rock-source",GeologicalContinuousProfile.VERSION);
        modules.put("nodal-geological-prisms",SparseRockModel.VERSION);
        modules.put("finite-stream-power-proxy",SparseLandscapeEvolution.VERSION);
        modules.put("surface-routing",SparseLandscapeEvolution.PRIMAL_ROUTING);
        modules.put("sediment-stock-trace",SparseSedimentStratigraphy.STOCK_EXECUTOR);
        modules.put("spatial-sediment-stratigraphy",SparseSpatialSedimentStratigraphy.MODEL+"/"+SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR);
        modules.put("metered-reconstruction",SparseHistoryReconstruction.METERED_PREPARATION_VERSION);
        modules.put("joint-compiler",EXECUTOR);
        for(int i=0;i<CausalConservativeWaterCompiler.VERSIONS.size();i++)modules.put("conservative-water/"+i,CausalConservativeWaterCompiler.VERSIONS.get(i));
        var options=new TreeMap<>(original.options());options.put("joint-support-limits",limits.support().toString());
        options.put("joint-maximum-expansions",Integer.toString(limits.maximumExpansions()));
        return ResolvedRecipe.resolve(base.scope(),base.seed(),MODEL,"qa-only/"+EXECUTOR,modules,options);
    }
    public static Outcome compile(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                  Exterior exterior,Limits limits) {
        return compileAttempt(manifest,requested,exterior,limits,recipe(manifest,exterior,limits),manifest.maximumCombinedWork(),false);
    }
    static NaturalJointGeologicalSupport.Expansion prepareSupport(CausalRockComponentCompiler.Manifest manifest,
                                  List<NaturalJointGeologicalSupport.Tile> requested,Exterior exterior,Limits limits,
                                  ResolvedRecipe recipe,long remainingWork) {
        PlanningCancellation.checkpoint();Objects.requireNonNull(requested);
        long maximum=Math.min(manifest.maximumCombinedWork(),remainingWork);
        if(maximum<1)throw new IllegalArgumentException("Positive remaining support work required");
        int spacing=manifest.parentLimits().spacingMetres();var history=manifest.geology().declaration().history();
        String exteriorIdentity=recipe.options().get("exterior");
        var source=new NaturalJointGeologicalSupport.Source() {
            public String fingerprint(){
                if(!exteriorIdentity.equals(exterior.fingerprint()))throw new IllegalArgumentException("Exterior identity changed during joint compilation");
                return recipe.fingerprint().hex();
            }
            public String hostFingerprint(){return manifest.geology().fingerprint();}
            public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key,java.util.function.LongConsumer work) {
                PlanningCancellation.checkpoint();work.accept(1L+history.frame().changes().size());
                return new NaturalSparseParentPlan.NodeData(manifest.geology().surfaceY(key.xMetres(spacing),key.zMetres(spacing)),0,
                        manifest.forcing().sedimentPorosity(),manifest.forcing().rainfallMetresPerYear(),manifest.forcing().runoffFraction(),manifest.forcing().parameters());
            }
            public SparseRockModel.Profile rockProfile(SparseLandscapeEvolution.Node node,int allowance,java.util.function.LongConsumer work) {
                GeologicalContinuousProfile.Profile p;
                try {p=GeologicalContinuousProfile.compile(history,node.xMetres(),node.zMetres(),manifest.minimumSourcedY(),node.bedrockYMetres(),Math.min(allowance,manifest.maximumSegments()),work);}
                catch(GeologicalContinuousProfile.IntervalLimitExceeded exhausted){throw new NaturalSparseParentPlan.SourceAllowanceExhausted(exhausted.getMessage());}
                work.accept(p.intervals().size());
                return new SparseRockModel.Profile(node.id(),p.intervals().stream().map(i->new SparseRockModel.Segment(i.lowY(),i.highY(),i.rock())).toList());
            }
            public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery q){PlanningCancellation.checkpoint();return exterior.witness(q);}
            public NaturalSparseParentPlan.BoundaryWitness routingBoundary(NaturalJointGeologicalSupport.RoutingBoundaryQuery q){PlanningCancellation.checkpoint();return exterior.routingWitness(q);}
        };
        var declared=limits.support();var bounded=new NaturalJointGeologicalSupport.Limits(declared.maximumTiles(),declared.maximumSquares(),
                Math.min(declared.maximumNodes(),manifest.parentLimits().maximumNodes()),Math.min(declared.maximumSegments(),manifest.maximumSegments()),
                Math.min(maximum,Math.min(declared.maximumWork(),manifest.parentLimits().maximumWork())));
        var identity=new NaturalSparseParentPlan.Identity(recipe.seed(),recipe.algorithmVersion(),recipe.fingerprint().hex(),manifest.geology().fingerprint(),manifest.approvalEpoch());
        return NaturalJointGeologicalSupport.prepareExpanded(identity,source,manifest.evolution(),spacing,requested,bounded,limits.maximumExpansions());
    }
    static Outcome compileAttempt(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                  Exterior exterior,Limits limits,ResolvedRecipe recipe,long remainingWork,boolean boundaryDiagnostics) {
        PlanningCancellation.checkpoint();Objects.requireNonNull(requested);
        long maximum=Math.min(manifest.maximumCombinedWork(),remainingWork);
        if(maximum<1)return new Outcome(Optional.empty(),"SUPPORT_WORK_EXHAUSTED",0);
        var expansion=prepareSupport(manifest,requested,exterior,limits,recipe,maximum);
        var prepared=expansion.outcome();long used=prepared.workConsumed();var charges=new TreeMap<String,Long>();charges.put("support",used);
        if(prepared.prepared().isEmpty())return new Outcome(Optional.empty(),"SUPPORT_"+prepared.reason(),used);
        var executed=prepared.requireComplete().execute();charges.put("history-and-reconstruction",executed.workConsumed()-used);used=executed.workConsumed();
        if(executed.value().isEmpty())return new Outcome(Optional.empty(),executed.reason(),used);
        if(used>=maximum)return new Outcome(Optional.empty(),"NODAL_WORK_EXHAUSTED",used);
        var joint=executed.requireComplete();var n=limits.nodal();
        var nodal=SparseSedimentStratigraphy.compileStocks(joint.history(),joint.executedPlan(),new SparseSedimentStratigraphy.Limits(
                n.maximumNodes(),n.maximumLayers(),n.maximumComponents(),Math.min(maximum-used,n.maximumWork())));
        used=Math.addExact(used,nodal.workConsumed());charges.put("nodal",nodal.workConsumed());
        if(nodal.program().isEmpty())return new Outcome(Optional.empty(),"NODAL_"+nodal.reason(),used);
        if(used>=maximum)return new Outcome(Optional.empty(),"SPATIAL_WORK_EXHAUSTED",used);
        var s=limits.spatial();var spatial=SparseSpatialSedimentStratigraphy.compileJointStocks(joint,nodal.requireComplete(),
                new SparseSpatialSedimentStratigraphy.Limits(s.maximumNodes(),s.maximumLayers(),s.maximumEntries(),Math.min(maximum-used,s.maximumWork())));
        used=Math.addExact(used,spatial.workConsumed());charges.put("spatial",spatial.workConsumed());
        if(spatial.value().isEmpty())return new Outcome(Optional.empty(),"SPATIAL_"+spatial.reason(),used);
        if(used>=maximum)return new Outcome(Optional.empty(),"WATER_WORK_EXHAUSTED",used);
        var water=CausalConservativeWaterCompiler.compile(spatial.requireComplete(),nodal.requireComplete(),joint.history(),limits.water(),maximum-used,boundaryDiagnostics);
        used=Math.addExact(used,water.workConsumed());charges.put("water",water.workConsumed());
        if(water.program().isEmpty())return new Outcome(Optional.empty(),"WATER_"+water.reason(),used,expansion.supportTiles(),water.boundaryFeedback());
        PlanningCancellation.checkpoint();long owner=1L+charges.size();
        if(owner>maximum-used)return new Outcome(Optional.empty(),"SNAPSHOT_WORK_EXHAUSTED",used);
        used+=owner;charges.put("snapshot",owner);
        return new Outcome(Optional.of(new Program(recipe,water.requireComplete(),joint.history().fingerprint(),joint.reconstruction().fingerprint(),charges,used)),"NONE",used,
                expansion.supportTiles(),Optional.empty());
    }
    /** No solver/parent/source/mesh ownership. Still not a complete rock/native component. */
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final CausalConservativeWaterCompiler.Program water;
        private final String historyFingerprint,reconstructionFingerprint,fingerprint;
        private final Map<String,Long> stageWork;
        private final long work;
        private Program(ResolvedRecipe recipe,CausalConservativeWaterCompiler.Program water,String history,String reconstruction,Map<String,Long> charges,long work) {
            this.recipe=recipe;this.water=water;historyFingerprint=history;reconstructionFingerprint=reconstruction;
            stageWork=Collections.unmodifiableMap(new TreeMap<>(charges));this.work=work;
            // Administrative tiling affects admission work, not physical identity.
            fingerprint=GeologicalHistory.digest(EXECUTOR,recipe.fingerprint().hex(),water.fingerprint(),history,reconstruction);
        }
        public ResolvedRecipe recipe(){return recipe;}
        public CausalConservativeWaterCompiler.Program conservativeWater(){return water;}
        public String historyFingerprint(){return historyFingerprint;}
        public String reconstructionFingerprint(){return reconstructionFingerprint;}
        public String fingerprint(){return fingerprint;}
        public Map<String,Long> stageWork(){return stageWork;}
        public long workConsumed(){return work;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
}
