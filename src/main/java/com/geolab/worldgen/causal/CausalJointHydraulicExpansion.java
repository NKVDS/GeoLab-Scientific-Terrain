package com.geolab.worldgen.causal;

import com.geolab.worldgen.contract.ResolvedRecipe;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;

/** Explicit final-water support feedback. Each retry recomputes ONE whole
 * history; this does not prove evolving natural exterior/source closure. */
public final class CausalJointHydraulicExpansion {
    public static final String MODEL="causal-joint-geological-hydraulic-support-feedback-v1";
    public static final String EXECUTOR="whole-history-retry-at-reached-original-primal-edge-v1";
    private CausalJointHydraulicExpansion() { }
    /** Stage allowances apply per attempt; manifest combined-work bounds ALL
     * attempts, diagnostics, support mapping and final ownership together. */
    public record Limits(CausalJointGeologicalCompiler.Limits perAttempt,int maximumHydraulicExpansions) {
        public Limits {Objects.requireNonNull(perAttempt);if(maximumHydraulicExpansions<0)throw new IllegalArgumentException("Negative hydraulic expansion allowance");}
    }
    public record Attempt(int index,String reason,long workConsumed,int completedSupportTiles,int reachedEdges) { }
    public record Outcome(Optional<Program> program,String reason,long workConsumed,List<Attempt> attempts) {
        public Outcome {Objects.requireNonNull(program);Objects.requireNonNull(reason);attempts=List.copyOf(attempts);}
        public Program requireComplete(){return program.orElseThrow(()->new IllegalStateException("UNKNOWN joint hydraulic expansion: "+reason));}
    }
    public static ResolvedRecipe recipe(CausalRockComponentCompiler.Manifest manifest,CausalJointGeologicalCompiler.Exterior exterior,Limits limits) {
        var base=CausalJointGeologicalCompiler.recipe(manifest,exterior,limits.perAttempt());
        var modules=new TreeMap<>(base.modules());modules.put("hydraulic-support-feedback",EXECUTOR);
        modules.put("hydraulic-boundary-diagnostic",SparseBasinBoundaryFeedback.EXECUTOR);
        var options=new TreeMap<>(base.options());options.put("hydraulic-maximum-expansions",Integer.toString(limits.maximumHydraulicExpansions()));
        return ResolvedRecipe.resolve(base.scope(),base.seed(),MODEL,"qa-only/"+EXECUTOR,modules,options);
    }
    private static final class Stop extends RuntimeException {final String reason;Stop(String reason){this.reason=reason;}}
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Stop("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=maximum)throw new Stop("WORK_EXHAUSTED");return maximum-used;}
    }
    public static Outcome compile(CausalRockComponentCompiler.Manifest manifest,List<NaturalJointGeologicalSupport.Tile> requested,
                                  CausalJointGeologicalCompiler.Exterior exterior,Limits limits) {
        Objects.requireNonNull(manifest);Objects.requireNonNull(requested);Objects.requireNonNull(exterior);Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();var work=new Work(manifest.maximumCombinedWork());var attempts=new ArrayList<Attempt>();
        try {
            work.add(1);var cap=limits.perAttempt().support();
            if(requested.isEmpty()||requested.size()>cap.maximumTiles())throw new Stop("TILE_LIMIT");
            work.add(requested.size());var support=List.copyOf(requested);var recipe=recipe(manifest,exterior,limits);
            long admission=work.used,mapping=0;int expansions=0;
            while(true) {
                PlanningCancellation.checkpoint();
                var attempt=CausalJointGeologicalCompiler.compileAttempt(manifest,support,exterior,limits.perAttempt(),recipe,work.remaining(),true);
                work.add(attempt.workConsumed());
                long receiptWork=1;
                // A refusal cannot donate a program. Only small diagnostic scalars survive a retry.
                work.add(receiptWork);mapping+=receiptWork;
                int edges=attempt.boundaryFeedback().map(f->f.edges().size()).orElse(0);
                attempts.add(new Attempt(attempts.size(),attempt.reason(),attempt.workConsumed(),attempt.supportTiles().size(),edges));
                if(attempt.program().isPresent()) {
                    work.add(1L+attempts.size()+attempt.supportTiles().size());
                    long snapshot=1L+attempts.size()+attempt.supportTiles().size();
                    PlanningCancellation.checkpoint();
                    return new Outcome(Optional.of(new Program(recipe,attempt.requireComplete(),attempt.supportTiles(),attempts,admission,mapping,snapshot,work.used)),
                            "NONE",work.used,attempts);
                }
                if(attempt.boundaryFeedback().isEmpty())return new Outcome(Optional.empty(),attempt.reason(),work.used,attempts);
                if(!attempt.reason().equals("WATER_ALLOCATION_BOUNDARY_UNKNOWN"))throw new Stop("INVALID_BOUNDARY_FEEDBACK");
                if(expansions==limits.maximumHydraulicExpansions())throw new Stop("HYDRAULIC_EXPANSION_LIMIT");
                long before=work.used;
                support=JointHydraulicSupportExpansion.expand(attempt.supportTiles(),attempt.boundaryFeedback().orElseThrow(),manifest.parentLimits().spacingMetres(),cap,work::add);
                mapping+=work.used-before;expansions++;
            }
        }catch(Stop refusal){return new Outcome(Optional.empty(),refusal.reason,work.used,attempts);}
        catch(JointHydraulicSupportExpansion.Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used,attempts);}
        catch(ArithmeticException invalid){return new Outcome(Optional.empty(),"COORDINATE_OR_COUNT_OVERFLOW",work.used,attempts);}
    }
    public static final class Program {
        private final ResolvedRecipe recipe;
        private final CausalJointGeologicalCompiler.Program joint;
        private final List<NaturalJointGeologicalSupport.Tile> support;
        private final List<Attempt> attempts;
        private final long admission,mapping,snapshot,work;
        private final String fingerprint;
        private Program(ResolvedRecipe recipe,CausalJointGeologicalCompiler.Program joint,List<NaturalJointGeologicalSupport.Tile> support,
                        List<Attempt> attempts,long admission,long mapping,long snapshot,long work) {
            this.recipe=recipe;this.joint=joint;this.support=List.copyOf(support);this.attempts=List.copyOf(attempts);
            this.admission=admission;this.mapping=mapping;this.snapshot=snapshot;this.work=work;
            // Retry accounting does not alter the final physical program's identity.
            fingerprint=GeologicalHistory.digest(EXECUTOR,recipe.fingerprint().hex(),joint.fingerprint());
        }
        public ResolvedRecipe recipe(){return recipe;}
        public CausalJointGeologicalCompiler.Program joint(){return joint;}
        public List<NaturalJointGeologicalSupport.Tile> supportTiles(){return support;}
        public List<Attempt> attempts(){return attempts;}
        public long admissionWork(){return admission;}
        public long mappingWork(){return mapping;}
        public long snapshotWork(){return snapshot;}
        public long workConsumed(){return work;}
        public String fingerprint(){return fingerprint;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
}
