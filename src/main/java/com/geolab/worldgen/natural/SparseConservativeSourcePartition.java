package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Disjoint stock-roof observations. One parent and its implicit unit slabs
 * share the SAME footprint and pool heads. No stock mutation or native credit. */
public final class SparseConservativeSourcePartition {
    public static final String MODEL="same-stock-roof-contiguous-source-pool-partition-v1";
    private SparseConservativeSourcePartition() { }

    public record Limits(int maximumCells,int maximumComponents,long maximumWork) {
        public Limits {
            if(maximumCells<1||maximumCells>65535||maximumComponents<1||maximumWork<1)
                throw new IllegalArgumentException("Bounded conservative partition required");
        }
    }
    public record Interval(ExactRational lower,ExactRational upper) { }
    /** Enclosures of ONE common amount; residual width is uncertainty, not
     * permission to spend parent/allocated endpoints independently. */
    public record Balance(Interval parent,Interval allocated,Interval residual,Interval common) { }
    public record SourceBalance(SparseSpatialSedimentStratigraphy.Event event,String sourceId,
            GeologicalMaterial sourceRock,Balance solidM3,Balance massKg) { }
    public record LayerBalance(SparseSpatialSedimentStratigraphy.Event event,ExactRational bulkM3) { }
    public record PoolBalance(SparseConservativeBasinPhaseFootprint.PoolObservation pool,Interval windowWaterM3,
            Interval allocatedWaterM3,Interval outsideWindowM3) {
        public boolean endpointsIndependentlySpendable(){return false;}
        public boolean originalForcingSourcePartitionResolved(){return false;}
    }
    public record PhaseAmounts(ExactRational substrateM3,ExactRational sedimentM3,ExactRational openM3,
            ExactRational lowerWaterM3,ExactRational upperWaterM3,ExactRational lowerAirM3,ExactRational upperAirM3,
            ExactRational totalM3) { }

    public static final class Partition {
        private final String fingerprint;
        private final int firstY;
        private final SparseSpatialSedimentStratigraphy.IntegrationPolicy policy;
        private final SparseConservativeBasinPhaseFootprint.Batch observations;
        private final List<SourceBalance> sources;
        private final List<LayerBalance> layers;
        private final List<PoolBalance> pools;
        private final Balance solid,mass;
        private final PhaseAmounts allocatedPhases;
        private Partition(int firstY,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,
                SparseConservativeBasinPhaseFootprint.Batch observations,List<SourceBalance> sources,List<LayerBalance> layers,
                List<PoolBalance> pools,Balance solid,Balance mass,PhaseAmounts allocatedPhases) {
            this.firstY=firstY;this.policy=policy;this.observations=observations;this.sources=List.copyOf(sources);
            this.layers=List.copyOf(layers);this.pools=List.copyOf(pools);this.solid=solid;this.mass=mass;this.allocatedPhases=allocatedPhases;
            fingerprint=NaturalDigests.digest(MODEL,observations.observerFingerprint(),Integer.toString(firstY),
                    Integer.toString(observations.slices().size()-1),policy.toString());
        }
        public String fingerprint(){return fingerprint;}
        public int firstY(){return firstY;}
        public SparseSpatialSedimentStratigraphy.IntegrationPolicy aggregatePolicy(){return policy;}
        public SparseConservativeBasinPhaseFootprint.Batch observations(){return observations;}
        public SparseConservativeBasinPhaseFootprint.Slice parent(){return observations.slices().getFirst();}
        public List<SparseConservativeBasinPhaseFootprint.Slice> cells(){return observations.slices().subList(1,observations.slices().size());}
        public List<SourceBalance> sources(){return sources;}
        public List<LayerBalance> layers(){return layers;}
        public List<PoolBalance> pools(){return pools;}
        public Balance sedimentSolidM3(){return solid;}
        public Balance sedimentMassKg(){return mass;}
        public PhaseAmounts allocatedPhases(){return allocatedPhases;}
        public boolean disjointWindowSourcePartitionProved(){return true;}
        public boolean correlatedPoolGeometryPartitionProved(){return true;}
        public boolean spatialWaterForcingSourcePartitionResolved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean intactRockSourcePartitionResolved(){return false;}
        public boolean nativeQuantizationPerformed(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Partition> partition,String reason,long workConsumed) {
        public Partition requireComplete(){return partition.orElseThrow(()->new IllegalStateException("UNKNOWN conservative partition: "+reason));}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used==maximum)throw new Refusal("WORK_EXHAUSTED");return maximum-used;}
    }
    private record Key(int event,String source) implements Comparable<Key> {
        public int compareTo(Key other){int c=Integer.compare(event,other.event);return c==0?source.compareTo(other.source):c;}
    }
    private static final class Amount {
        final SparseSpatialSedimentStratigraphy.Event event;final String id;final GeologicalMaterial rock;
        Bound solid=Bound.zero(),mass=Bound.zero();
        Amount(SparseSpatialSedimentStratigraphy.Event event,String id,GeologicalMaterial rock){this.event=event;this.id=id;this.rock=rock;}
    }
    /** The trusted bound owner supplies observations; arbitrary public Slice
     * records cannot be upgraded into a partition by this entry point. */
    public static Outcome compile(SparseConservativeBasinPhaseFootprint.Bound owner,int firstY,int count,Limits limits,
            SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        Objects.requireNonNull(owner);Objects.requireNonNull(limits);Objects.requireNonNull(policy);PlanningCancellation.checkpoint();
        var work=new Work(limits.maximumWork());
        try {
            if(count<1||count>limits.maximumCells())throw new Refusal("CELL_LIMIT");
            long end=(long)firstY+count;if(end>Integer.MAX_VALUE)throw new Refusal("COORDINATE_LIMIT");
            work.add(1L+count);var slabs=new ArrayList<SparseConservativeSedimentStratigraphy.Slab>(count+1);
            slabs.add(new SparseConservativeSedimentStratigraphy.Slab(firstY,end));
            for(int i=0;i<count;i++){work.add(1);slabs.add(new SparseConservativeSedimentStratigraphy.Slab((long)firstY+i,(long)firstY+i+1));}
            var measured=owner.measureSedimentSourcesScaledSharedMoments(slabs,count+1,work.remaining());
            work.add(measured.workConsumed());if(measured.batch().isEmpty())throw new Refusal("SOURCE_"+measured.reason());
            var batch=measured.requireComplete();var parent=batch.slices().getFirst();var cells=batch.slices().subList(1,count+1);
            var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
            var parentSources=new TreeMap<Key,Amount>();var allocated=new TreeMap<Key,Amount>();
            var parentLayers=new TreeMap<Integer,SparseSpatialSedimentStratigraphy.ExactLayerGeometry>();
            var layerSums=new TreeMap<Integer,Q>();var poolSums=new TreeMap<String,Bound>();
            var ps=parent.sedimentSources().orElseThrow();
            for(var layer:ps.layers()){work.add(1);if(parentLayers.put(layer.event().firstAcceptedTransfer(),layer)!=null)throw new Refusal("DUPLICATE_LAYER_IDENTITY");}
            accumulate(ps,parentSources,limits.maximumComponents(),work,a);
            Bound solid=Bound.zero(),mass=Bound.zero();Q[] phases={ZERO,ZERO,ZERO,ZERO,ZERO,ZERO,ZERO,ZERO};
            for(var cell:cells) {
                work.add(1);var s=cell.sedimentSources().orElseThrow();
                if(!cell.geometry().footprintFingerprint().equals(parent.geometry().footprintFingerprint())
                        ||!cell.open().headCorrelationFingerprint().equals(parent.open().headCorrelationFingerprint()))throw new Refusal("PARTITION_OWNER_MISMATCH");
                var facts=phase(cell);for(int i=0;i<phases.length;i++)phases[i]=a.add(phases[i],checked(facts.get(i),a,policy));
                solid=solid.plus(bound(s.sources().solidM3(),a),a);mass=mass.plus(bound(s.sources().massKg(),a),a);
                accumulate(s,allocated,limits.maximumComponents(),work,a);
                for(var layer:s.layers()) {
                    work.add(1);int id=layer.event().firstAcceptedTransfer();var expected=parentLayers.get(id);
                    if(expected==null||!expected.event().equals(layer.event()))throw new Refusal("LAYER_IDENTITY_MISMATCH");
                    layerSums.put(id,a.add(layerSums.getOrDefault(id,ZERO),checked(layer.bulkM3(),a,policy)));
                }
                for(var entry:cell.waterByPool().entrySet()) {
                    work.add(1);var expected=batch.observedPools().get(entry.getKey());
                    if(expected==null||!expected.headCorrelationFingerprint().equals(entry.getValue().headCorrelationFingerprint()))throw new Refusal("POOL_IDENTITY_MISMATCH");
                    var v=entry.getValue();var b=new Bound(checked(v.lowerWaterM3(),a,policy),checked(v.upperWaterM3(),a,policy));
                    poolSums.put(entry.getKey(),poolSums.getOrDefault(entry.getKey(),Bound.zero()).plus(b,a));
                }
            }
            var parentPhase=phase(parent);
            for(int i=0;i<phases.length;i++)if(!phases[i].equals(checked(parentPhase.get(i),a,policy)))throw new Refusal("PHASE_PARTITION_MISMATCH");
            var layers=new ArrayList<LayerBalance>();
            for(var layer:parentLayers.values()) {
                work.add(1);if(!checked(layer.bulkM3(),a,policy).equals(layerSums.getOrDefault(layer.event().firstAcceptedTransfer(),ZERO)))throw new Refusal("LAYER_PARTITION_MISMATCH");
                layers.add(new LayerBalance(layer.event(),layer.bulkM3()));
            }
            Q solidWidth=a.of(policy.maximumSolidWidthM3()),massWidth=a.of(policy.maximumMassWidthKg());
            var sources=new ArrayList<SourceBalance>();
            for(var key:allocated.keySet()){work.add(1);if(!parentSources.containsKey(key))throw new Refusal("SOURCE_IDENTITY_MISMATCH");}
            for(var entry:parentSources.entrySet()) {
                work.add(1);var p=entry.getValue();var c=allocated.get(entry.getKey());
                if(c!=null&&(!p.event.equals(c.event)||!p.rock.equals(c.rock)))throw new Refusal("SOURCE_IDENTITY_MISMATCH");
                sources.add(new SourceBalance(p.event,p.id,p.rock,balance(p.solid,c==null?Bound.zero():c.solid,solidWidth,a),
                        balance(p.mass,c==null?Bound.zero():c.mass,massWidth,a)));
            }
            var pools=new ArrayList<PoolBalance>();Q poolLower=ZERO,poolUpper=ZERO;
            for(String id:poolSums.keySet()){work.add(1);if(!parent.waterByPool().containsKey(id))throw new Refusal("POOL_IDENTITY_MISMATCH");}
            for(var entry:parent.waterByPool().entrySet()) {
                work.add(1);var v=entry.getValue();var meta=batch.observedPools().get(entry.getKey());
                if(meta==null||!meta.headCorrelationFingerprint().equals(v.headCorrelationFingerprint()))throw new Refusal("POOL_IDENTITY_MISMATCH");
                var p=new Bound(checked(v.lowerWaterM3(),a,policy),checked(v.upperWaterM3(),a,policy));
                var c=poolSums.getOrDefault(entry.getKey(),Bound.zero());
                if(!p.equals(c))throw new Refusal("CORRELATED_POOL_PARTITION_MISMATCH");
                Q stock=checked(meta.originalPoolWaterM3(),a,policy);
                if(p.lower().compareTo(stock)>0)throw new Refusal("POOL_LOWER_EXCEEDS_STOCK");
                // A high head may over-enclose the finite stock. Do not clamp
                // or relabel this correlated uncertainty as negative water.
                var outside=new Bound(a.sub(stock,p.upper()),a.sub(stock,p.lower()));
                pools.add(new PoolBalance(meta,interval(p),interval(c),interval(outside)));
                poolLower=a.add(poolLower,p.lower());poolUpper=a.add(poolUpper,p.upper());
            }
            if(!poolLower.equals(phases[3])||!poolUpper.equals(phases[4]))throw new Refusal("POOL_PHASE_MISMATCH");
            var sb=balance(bound(ps.sources().solidM3(),a),solid,solidWidth,a);
            var mb=balance(bound(ps.sources().massKg(),a),mass,massWidth,a);
            work.add(2L+count+sources.size()+layers.size()+pools.size());PlanningCancellation.checkpoint();
            var partition=new Partition(firstY,policy,batch,sources,layers,pools,sb,mb,
                    new PhaseAmounts(exact(phases[0]),exact(phases[1]),exact(phases[2]),exact(phases[3]),exact(phases[4]),exact(phases[5]),exact(phases[6]),exact(phases[7])));
            work.add(1);PlanningCancellation.checkpoint();return new Outcome(Optional.of(partition),"NONE",work.used);
        } catch(Refusal failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
    private static List<ExactRational> phase(SparseConservativeBasinPhaseFootprint.Slice s) {
        var g=s.geometry();var o=s.open();
        return List.of(g.substrateBulkM3(),g.sedimentBulkM3(),g.unclassifiedOpenM3(),o.lowerWaterM3(),o.upperWaterM3(),o.lowerAirM3(),o.upperAirM3(),g.totalM3());
    }
    private static void accumulate(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice slice,TreeMap<Key,Amount> target,
            int maximum,Work work,Arithmetic a) {
        for(var layer:slice.sources().layers())for(var source:layer.sources()) {
            work.add(1);var key=new Key(layer.event().firstAcceptedTransfer(),source.id());var amount=target.get(key);
            if(amount==null) {
                if(target.size()==maximum)throw new Refusal("SOURCE_COMPONENT_LIMIT");
                amount=new Amount(layer.event(),source.id(),source.sourceRock());target.put(key,amount);
            }else if(!amount.event.equals(layer.event())||!amount.rock.equals(source.sourceRock()))throw new Refusal("SOURCE_IDENTITY_MISMATCH");
            amount.solid=amount.solid.plus(bound(source.solidM3(),a),a);amount.mass=amount.mass.plus(bound(source.massKg(),a),a);
        }
    }
    private static Balance balance(Bound parent,Bound allocated,Q width,Arithmetic a) {
        var residual=new Bound(a.sub(parent.lower(),allocated.upper()),a.sub(parent.upper(),allocated.lower()));
        if(residual.lower().signum()>0||residual.upper().signum()<0)throw new Refusal("SOURCE_PARTITION_BALANCE_MISMATCH");
        if(a.sub(residual.upper(),residual.lower()).compareTo(width)>0)throw new Refusal("PARTITION_PRECISION_UNRESOLVED");
        var common=new Bound(a.max(parent.lower(),allocated.lower()),a.min(parent.upper(),allocated.upper()));
        return new Balance(interval(parent),interval(allocated),interval(residual),interval(common));
    }
    private static Q checked(ExactRational value,Arithmetic a,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        a.charge(1L+(value.numerator().bitLength()+(long)value.denominator().bitLength())/64);
        if(value.numerator().bitLength()>policy.maximumRationalBits()||value.denominator().bitLength()>policy.maximumRationalBits())throw new Refusal("RATIONAL_BITS_EXHAUSTED");
        return new Q(value.numerator(),value.denominator());
    }
    private static Bound bound(SparseSpatialSedimentStratigraphy.Enclosure v,Arithmetic a){return new Bound(a.of(v.lower()),a.of(v.upper()));}
    private static ExactRational exact(Q q){return new ExactRational(q.n(),q.d());}
    private static Interval interval(Bound b){return new Interval(exact(b.lower()),exact(b.upper()));}
}
