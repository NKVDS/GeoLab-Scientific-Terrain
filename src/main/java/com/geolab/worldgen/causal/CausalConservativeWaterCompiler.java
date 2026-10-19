package com.geolab.worldgen.causal;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.natural.*;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;

/** Selected stock-roof water compilation. No implicit exterior, debit or native authority. */
public final class CausalConservativeWaterCompiler {
    public static final String EXECUTOR = "selected-conservative-stock-roof-water-compiler-v1";
    public static final List<String> VERSIONS = List.of(EXECUTOR,
            SparseConservativeSedimentStratigraphy.MODEL, SparseConservativeSedimentStratigraphy.EXECUTOR,
            SparseConservativeHydraulicDomain.EXECUTOR, SparseExactHydraulicTopology.EXECUTOR,
            SparseExactBasinStorage.EXECUTOR, SparseConservativeBasinWater.MODEL, SparseConservativeBasinWater.EXECUTOR);
    private CausalConservativeWaterCompiler() { }

    public record Limits(SparseSedimentStockProjection.Limits sediment,
                         SparseConservativeHydraulicDomain.Limits domain,
                         SparseExactHydraulicTopology.Limits topology,
                         SparseExactBasinStorage.Limits storage,
                         SparseConservativeBasinWater.Limits allocation) {
        public Limits {
            Objects.requireNonNull(sediment); Objects.requireNonNull(domain); Objects.requireNonNull(topology);
            Objects.requireNonNull(storage); Objects.requireNonNull(allocation);
        }
    }
    public record Outcome(Optional<Program> program, String reason, long workConsumed,
                          Optional<SparseBasinBoundaryFeedback.Feedback> boundaryFeedback) {
        public Outcome { Objects.requireNonNull(program); Objects.requireNonNull(reason); Objects.requireNonNull(boundaryFeedback); }
        public Outcome(Optional<Program> program,String reason,long workConsumed){this(program,reason,workConsumed,Optional.empty());}
        public Program requireComplete() {
            return program.orElseThrow(() -> new IllegalStateException("UNKNOWN selected conservative water: " + reason));
        }
    }

    static Outcome compile(SparseSpatialSedimentStratigraphy.Program spatial,
                           SparseSedimentStratigraphy.StockProgram stocks, SparseLandscapeEvolution.Result history,
                           Limits limits, long maximumWork) {
        return compile(spatial,stocks,history,limits,maximumWork,false);
    }
    static Outcome compile(SparseSpatialSedimentStratigraphy.Program spatial,
                           SparseSedimentStratigraphy.StockProgram stocks,SparseLandscapeEvolution.Result history,
                           Limits limits,long maximumWork,boolean boundaryDiagnostics) {
        Objects.requireNonNull(spatial); Objects.requireNonNull(stocks); Objects.requireNonNull(history);
        Objects.requireNonNull(limits); PlanningCancellation.checkpoint();
        if (maximumWork < 1) return new Outcome(Optional.empty(), "SEDIMENT_WORK_EXHAUSTED", 0);
        long used = 0;
        var charges = new TreeMap<String,Long>();
        var s = limits.sediment();
        var source = spatial.reconstructConservativeStocks(stocks, new SparseSedimentStockProjection.Limits(
                s.maximumTriangles(), s.maximumNodes(), s.maximumLayers(), s.maximumEntries(), s.maximumRationalBits(),
                Math.min(maximumWork, s.maximumWork())));
        used = Math.addExact(used, source.workConsumed()); charges.put("sediment", source.workConsumed());
        if (source.program().isEmpty()) return new Outcome(Optional.empty(), "SEDIMENT_" + source.reason(), used);
        if (used >= maximumWork) return new Outcome(Optional.empty(), "DOMAIN_WORK_EXHAUSTED", used);
        var d = limits.domain();
        var domain = source.requireComplete().prepareHydraulicDomain(history, new SparseConservativeHydraulicDomain.Limits(
                d.maximumNodes(), d.maximumTriangles(), d.maximumRationalBits(), Math.min(maximumWork-used, d.maximumWork())));
        used = Math.addExact(used, domain.workConsumed()); charges.put("domain", domain.workConsumed());
        if (domain.domain().isEmpty()) return new Outcome(Optional.empty(), "DOMAIN_" + domain.reason(), used);
        if (used >= maximumWork) return new Outcome(Optional.empty(), "TOPOLOGY_WORK_EXHAUSTED", used);
        var t = limits.topology();
        var topology = domain.requireComplete().prepareTopology(new SparseExactHydraulicTopology.Limits(
                t.maximumBasins(), Math.min(maximumWork-used, t.maximumWork())));
        used = Math.addExact(used, topology.workConsumed()); charges.put("topology", topology.workConsumed());
        if (topology.forest().isEmpty()) return new Outcome(Optional.empty(), "TOPOLOGY_" + topology.reason(), used);
        if (used >= maximumWork) return new Outcome(Optional.empty(), "STORAGE_WORK_EXHAUSTED", used);
        var c = limits.storage();
        var storage = SparseExactBasinStorage.compile(domain.requireComplete(), topology.requireComplete(),
                new SparseExactBasinStorage.Limits(c.maximumBasins(), c.maximumTriangles(), Math.min(maximumWork-used, c.maximumWork())));
        used = Math.addExact(used, storage.workConsumed()); charges.put("storage", storage.workConsumed());
        if (storage.program().isEmpty()) return new Outcome(Optional.empty(), "STORAGE_" + storage.reason(), used);
        if (used >= maximumWork) return new Outcome(Optional.empty(), "ALLOCATION_WORK_EXHAUSTED", used);
        var a = limits.allocation();
        var allocation = SparseConservativeBasinWater.solve(storage.requireComplete(), new SparseConservativeBasinWater.Limits(
                a.maximumBasins(), a.maximumPools(), a.maximumRefinements(), Math.min(maximumWork-used, a.maximumWork())));
        used = Math.addExact(used, allocation.workConsumed()); charges.put("allocation", allocation.workConsumed());
        if (allocation.allocation().isEmpty()) {
            if(boundaryDiagnostics&&allocation.boundaryContact().isPresent()) {
                if(used>=maximumWork)return new Outcome(Optional.empty(),"BOUNDARY_FEEDBACK_WORK_EXHAUSTED",used);
                var feedback=SparseBasinBoundaryFeedback.locate(domain.requireComplete(),topology.requireComplete(),storage.requireComplete(),
                        allocation.boundaryContact().orElseThrow(),maximumWork-used);
                used=Math.addExact(used,feedback.workConsumed());
                if(feedback.feedback().isEmpty())return new Outcome(Optional.empty(),"BOUNDARY_FEEDBACK_"+feedback.reason(),used);
                return new Outcome(Optional.empty(),"ALLOCATION_"+allocation.reason(),used,feedback.feedback());
            }
            return new Outcome(Optional.empty(), "ALLOCATION_" + allocation.reason(), used);
        }
        PlanningCancellation.checkpoint();
        long ownershipWork=1L+charges.size();
        if (ownershipWork>maximumWork-used) return new Outcome(Optional.empty(), "SNAPSHOT_WORK_EXHAUSTED", used);
        used=Math.addExact(used,ownershipWork); charges.put("snapshot",ownershipWork);
        // Capacity profiles and solver state die here; completed queries keep only immutable geometry and allocation.
        return new Outcome(Optional.of(new Program(source.requireComplete(), domain.requireComplete(), topology.requireComplete(),
                allocation.requireComplete(), charges, used)), "NONE", used);
    }

    static Program freezeCompleted(SparseConservativeSedimentStratigraphy.Program source,SparseConservativeHydraulicDomain.Domain domain,
                                   SparseExactHydraulicTopology.Forest forest,SparseConservativeBasinWater.Allocation allocation,
                                   Map<String,Long> charges,long work) {
        if(!source.fingerprint().equals(domain.geometryFingerprint())||!domain.fingerprint().equals(forest.domainFingerprint())
                ||!domain.fingerprint().equals(allocation.domainFingerprint())||!forest.fingerprint().equals(allocation.forestFingerprint())
                ||work!=charges.values().stream().mapToLong(Long::longValue).reduce(0,Math::addExact))
            throw new IllegalArgumentException("Foreign or unmetered conservative-water snapshot");
        return new Program(source,domain,forest,allocation,charges,work);
    }
    public static final class Program {
        private final SparseConservativeSedimentStratigraphy.Program source;
        private final SparseConservativeHydraulicDomain.Domain domain;
        private final SparseExactHydraulicTopology.Forest forest;
        private final SparseConservativeBasinWater.Allocation allocation;
        private final Map<String,Long> stageWork;
        private final long work;
        private final String fingerprint;
        private Program(SparseConservativeSedimentStratigraphy.Program source, SparseConservativeHydraulicDomain.Domain domain,
                        SparseExactHydraulicTopology.Forest forest, SparseConservativeBasinWater.Allocation allocation,
                        Map<String,Long> stageWork, long work) {
            this.source=source; this.domain=domain; this.forest=forest; this.allocation=allocation;
            this.stageWork=Collections.unmodifiableMap(new TreeMap<>(stageWork)); this.work=work;
            fingerprint=GeologicalHistory.digest(EXECUTOR, source.fingerprint(), domain.fingerprint(), forest.fingerprint(),
                    allocation.fingerprint(), allocation.observerFingerprint(), this.stageWork.toString());
        }
        public String fingerprint() { return fingerprint; }
        public SparseConservativeSedimentStratigraphy.Program source() { return source; }
        public SparseConservativeHydraulicDomain.Domain domain() { return domain; }
        public SparseExactHydraulicTopology.Forest forest() { return forest; }
        public SparseConservativeBasinWater.Allocation allocation() { return allocation; }
        public Map<String,Long> stageWork() { return stageWork; }
        public long workConsumed() { return work; }
        public boolean naturalPhysicalClosureProved() { return false; }
        public boolean publicationAuthorized() { return false; }
        public SparseConservativeBasinPhaseFootprint.BindOutcome bindFootprint(SparseConservativeSedimentStratigraphy.Footprint footprint,
                                                                            SparseConservativeBasinPhaseFootprint.Limits limits) {
            return SparseConservativeBasinPhaseFootprint.bind(domain, forest, allocation, footprint, limits);
        }
    }
}
