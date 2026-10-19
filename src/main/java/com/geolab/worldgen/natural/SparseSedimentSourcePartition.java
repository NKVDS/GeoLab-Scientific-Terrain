package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** One disjoint continuous source allocation, not a block or stock mutation.
 * A private-constructed source program supplies all amounts and identities. */
public final class SparseSedimentSourcePartition {
    public static final String MODEL="contiguous-original-pl-source-partition-v1";
    public static final String ALIGNED_MODEL="contiguous-original-pl-source-partition-alignment-v1";
    private SparseSedimentSourcePartition() { }
    public record Limits(int maximumCells,int maximumComponents,SparseSpatialSedimentStratigraphy.QueryLimits query) {
        public Limits {
            Objects.requireNonNull(query);
            if(maximumCells<1||maximumCells>1023||maximumComponents<1)
                throw new IllegalArgumentException("Bounded source partition required");
        }
    }
    public record Interval(ExactRational lower,ExactRational upper) { }
    /** Parent-minus-allocated contains zero; nonzero width is uncertainty,
     * NOT a physically spendable residual or permission to create material. */
    public record Balance(Interval parent,Interval allocated,Interval residual,Interval common) { }
    public record SourceBalance(SparseSpatialSedimentStratigraphy.Event event,String sourceId,
            GeologicalMaterial sourceRock,Balance solidM3,Balance massKg) { }
    public record LayerBalance(SparseSpatialSedimentStratigraphy.Event event,ExactRational bulkM3) { }
    public record Alignment(SparseSpatialSedimentStratigraphy.GeometryAlignment parent,
            List<SparseSpatialSedimentStratigraphy.GeometryAlignment> cells) {
        public Alignment {cells=List.copyOf(cells);}
    }
    public static final class Partition {
        private final String programFingerprint,fingerprint;
        private final int firstY;
        private final SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,cellPolicy;
        private final SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice parent;
        private final List<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> cells;
        private final List<SourceBalance> sources;
        private final List<LayerBalance> layers;
        private final Balance solid,mass;
        private final Optional<Alignment> alignment;
        private Partition(String programFingerprint,int firstY,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,
                SparseSpatialSedimentStratigraphy.IntegrationPolicy cellPolicy,SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice parent,
                List<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> cells,List<SourceBalance> sources,List<LayerBalance> layers,
                Balance solid,Balance mass,Optional<Alignment> alignment) {
            this.programFingerprint=programFingerprint;this.firstY=firstY;this.policy=policy;this.cellPolicy=cellPolicy;this.parent=parent;
            this.cells=List.copyOf(cells);this.sources=List.copyOf(sources);this.layers=List.copyOf(layers);this.solid=solid;this.mass=mass;
            this.alignment=alignment;
            String sourceFingerprint=NaturalDigests.digest(MODEL,programFingerprint,Integer.toString(firstY),Integer.toString(cells.size()),policy.toString(),
                    cellPolicy.toString(),parent.sources().observerFingerprint(),cells.stream().map(c->c.sources().observerFingerprint()).toList().toString());
            fingerprint=alignment.map(v->NaturalDigests.digest(ALIGNED_MODEL,sourceFingerprint,alignmentIdentity(v.parent),
                    v.cells.stream().map(SparseSedimentSourcePartition::alignmentIdentity).toList().toString())).orElse(sourceFingerprint);
        }
        public String model(){return alignment.isPresent()?ALIGNED_MODEL:MODEL;}
        public String programFingerprint(){return programFingerprint;}
        public String fingerprint(){return fingerprint;}
        public int firstY(){return firstY;}
        public SparseSpatialSedimentStratigraphy.IntegrationPolicy policy(){return policy;}
        public SparseSpatialSedimentStratigraphy.IntegrationPolicy cellPolicy(){return cellPolicy;}
        public SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice parent(){return parent;}
        public List<SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice> cells(){return cells;}
        public List<SourceBalance> sources(){return sources;}
        public List<LayerBalance> layers(){return layers;}
        public Balance solidM3(){return solid;}
        public Balance massKg(){return mass;}
        public Optional<Alignment> alignment(){return alignment;}
        public boolean continuousSourcePartitionProved(){return true;}
        public boolean globalStockSpent(){return false;}
        public boolean nativeQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Partition> partition,String reason,long workConsumed) {
        public Partition requireComplete(){return partition.orElseThrow(()->new IllegalStateException("UNKNOWN source partition: "+reason));}
    }
    private static final class Halt extends RuntimeException {
        final String reason;Halt(String reason){super(reason);this.reason=reason;}
    }
    private static final class Work {
        final long maximum;long used;Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used==maximum)throw new Halt("WORK_EXHAUSTED");return maximum-used;}
    }
    private record Key(int event,String id) implements Comparable<Key> {
        public int compareTo(Key k){int c=Integer.compare(event,k.event);return c==0?id.compareTo(k.id):c;}
    }
    private static final class Amount {
        final SparseSpatialSedimentStratigraphy.Event event;final String id;final GeologicalMaterial rock;
        Bound solid=Bound.zero(),mass=Bound.zero();
        Amount(SparseSpatialSedimentStratigraphy.Event event,String id,GeologicalMaterial rock){this.event=event;this.id=id;this.rock=rock;}
    }
    /** The implicit [firstY+i,firstY+i+1) cells cannot overlap or repeat.
     * This receipt allocates one footprint/window only; separate overlapping
     * partitions are NOT independently spendable global stock accounts. */
    public static Outcome compile(SparseSpatialSedimentStratigraphy.Program program,double minX,double minZ,double maxX,double maxZ,
            int firstY,int count,Limits limits,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        return compile(program,minX,minZ,maxX,maxZ,firstY,count,limits,policy,false);
    }
    public static Outcome compileAligned(SparseSpatialSedimentStratigraphy.Program program,int x,int z,int firstY,int count,
            Limits limits,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy) {
        return compile(program,x,z,x+1d,z+1d,firstY,count,limits,policy,true);
    }
    private static Outcome compile(SparseSpatialSedimentStratigraphy.Program program,double minX,double minZ,double maxX,double maxZ,
            int firstY,int count,Limits limits,SparseSpatialSedimentStratigraphy.IntegrationPolicy policy,boolean aligned) {
        Objects.requireNonNull(program);Objects.requireNonNull(limits);Objects.requireNonNull(policy);PlanningCancellation.checkpoint();
        var work=new Work(limits.query.maximumWork());
        try {
            if(count<1||count>limits.maximumCells)throw new Halt("CELL_LIMIT");
            long end=(long)firstY+count;if(end>Integer.MAX_VALUE)throw new Halt("COORDINATE_LIMIT");
            work.add(2);var a=new Arithmetic(policy.maximumRationalBits(),work::add,true,false,true);
            // Strictly smaller per-observation errors reserve the declared
            // aggregate allowance for every cell AND its independent parent.
            double sw=Math.nextDown(policy.maximumSolidWidthM3()/(count+1d));
            double mw=Math.nextDown(policy.maximumMassWidthKg()/(count+1d));
            if(sw<=0||mw<=0)throw new Halt("PARTITION_PRECISION_UNRESOLVED");
            var cellPolicy=new SparseSpatialSedimentStratigraphy.IntegrationPolicy(sw,mw,policy.maximumDepth(),policy.maximumTerms(),policy.maximumRationalBits());
            Q solidWidth=a.of(policy.maximumSolidWidthM3()),massWidth=a.of(policy.maximumMassWidthKg());
            if(a.mul(a.of(sw),a.of(count+1L)).compareTo(solidWidth)>0||a.mul(a.of(mw),a.of(count+1L)).compareTo(massWidth)>0)
                throw new Halt("PARTITION_PRECISION_UNRESOLVED");
            var request=new ArrayList<SparseSpatialSedimentStratigraphy.VerticalSlab>(count+1);
            request.add(new SparseSpatialSedimentStratigraphy.VerticalSlab(firstY,end));
            for(int i=0;i<count;i++){work.add(1);request.add(new SparseSpatialSedimentStratigraphy.VerticalSlab((long)firstY+i,(long)firstY+i+1));}
            var q=limits.query;
            var queryLimits=new SparseSpatialSedimentStratigraphy.SliceBatchLimits(count+1,new SparseSpatialSedimentStratigraphy.QueryLimits(
                    q.maximumCandidates(),q.maximumLayers(),q.maximumEntries(),work.remaining()));
            SparseSpatialSedimentStratigraphy.CertifiedGeometryBatch batch;Optional<Alignment> alignment=Optional.empty();
            if(aligned) {
                var source=program.certifiedFootprintSlicesReducedAlignedGeometry(minX,minZ,maxX,maxZ,request,queryLimits,cellPolicy);
                work.add(source.workConsumed());if(source.value().isEmpty())throw new Halt("SOURCE_"+source.reason());
                var value=source.requireComplete();batch=value.geometry();
                alignment=Optional.of(new Alignment(value.alignment().getFirst(),value.alignment().subList(1,count+1)));
                Q phaseOnly=ZERO,sourceOnly=ZERO;
                for(var cell:alignment.orElseThrow().cells) {
                    work.add(1);phaseOnly=a.add(phaseOnly,q(cell.phaseOnlyM3()));sourceOnly=a.add(sourceOnly,q(cell.sourceOnlyM3()));
                }
                if(!phaseOnly.equals(q(alignment.orElseThrow().parent.phaseOnlyM3()))||!sourceOnly.equals(q(alignment.orElseThrow().parent.sourceOnlyM3())))
                    throw new Halt("SOURCE_PARTITION_ALIGNMENT_MISMATCH");
            } else {
                var source=program.certifiedFootprintSlicesReducedArithmeticGeometry(minX,minZ,maxX,maxZ,request,queryLimits,cellPolicy);
                work.add(source.workConsumed());if(source.value().isEmpty())throw new Halt("SOURCE_"+source.reason());batch=source.requireComplete();
            }
            var parent=batch.slices().getFirst();var cells=batch.slices().subList(1,count+1);
            var parentSources=new TreeMap<Key,Amount>();var allocated=new TreeMap<Key,Amount>();
            var parentLayers=new TreeMap<Integer,SparseSpatialSedimentStratigraphy.ExactLayerGeometry>();var layerSums=new TreeMap<Integer,Q>();
            Q bulk=ZERO;Bound solid=Bound.zero(),mass=Bound.zero();
            for(var layer:parent.layers()){work.add(1);parentLayers.put(layer.event().firstAcceptedTransfer(),layer);}
            accumulate(parent,parentSources,limits.maximumComponents,work,a);
            for(var cell:cells) {
                work.add(1);bulk=a.add(bulk,q(cell.bulkM3()));solid=solid.plus(bound(cell.sources().solidM3(),a),a);mass=mass.plus(bound(cell.sources().massKg(),a),a);
                accumulate(cell,allocated,limits.maximumComponents,work,a);
                for(var layer:cell.layers()) {
                    work.add(1);var expected=parentLayers.get(layer.event().firstAcceptedTransfer());
                    if(expected==null||!expected.event().equals(layer.event()))throw new Halt("SOURCE_PARTITION_IDENTITY_MISMATCH");
                    int key=layer.event().firstAcceptedTransfer();layerSums.put(key,a.add(layerSums.getOrDefault(key,ZERO),q(layer.bulkM3())));
                }
            }
            if(!bulk.equals(q(parent.bulkM3())))throw new Halt("SOURCE_PARTITION_GEOMETRY_MISMATCH");
            var layerBalances=new ArrayList<LayerBalance>();
            for(var layer:parentLayers.values()) {
                work.add(1);if(!q(layer.bulkM3()).equals(layerSums.getOrDefault(layer.event().firstAcceptedTransfer(),ZERO)))throw new Halt("SOURCE_PARTITION_GEOMETRY_MISMATCH");
                layerBalances.add(new LayerBalance(layer.event(),layer.bulkM3()));
            }
            var sourceBalances=new ArrayList<SourceBalance>();
            for(var entry:allocated.entrySet()) {work.add(1);if(!parentSources.containsKey(entry.getKey()))throw new Halt("SOURCE_PARTITION_IDENTITY_MISMATCH");}
            for(var entry:parentSources.entrySet()) {
                work.add(1);var p=entry.getValue();var c=allocated.get(entry.getKey());
                if(c!=null&&(!p.event.equals(c.event)||!p.rock.equals(c.rock)))throw new Halt("SOURCE_PARTITION_IDENTITY_MISMATCH");
                sourceBalances.add(new SourceBalance(p.event,p.id,p.rock,balance(p.solid,c==null?Bound.zero():c.solid,solidWidth,a),
                        balance(p.mass,c==null?Bound.zero():c.mass,massWidth,a)));
            }
            var sb=balance(bound(parent.sources().solidM3(),a),solid,solidWidth,a);var mb=balance(bound(parent.sources().massKg(),a),mass,massWidth,a);
            work.add(2L+count+sourceBalances.size()+layerBalances.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Partition(program.fingerprint(),firstY,policy,cellPolicy,parent,cells,sourceBalances,layerBalances,sb,mb,alignment)),"NONE",work.used);
        } catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
        catch(Refusal failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
    private static void accumulate(SparseSpatialSedimentStratigraphy.CertifiedGeometrySlice slice,TreeMap<Key,Amount> target,
            int maximum,Work work,Arithmetic a) {
        for(var layer:slice.sources().layers())for(var source:layer.sources()) {
            work.add(1);var key=new Key(layer.event().firstAcceptedTransfer(),source.id());var amount=target.get(key);
            if(amount==null) {
                if(target.size()==maximum)throw new Halt("SOURCE_COMPONENT_LIMIT");
                amount=new Amount(layer.event(),source.id(),source.sourceRock());target.put(key,amount);
            } else if(!amount.event.equals(layer.event())||!amount.rock.equals(source.sourceRock()))throw new Halt("SOURCE_PARTITION_IDENTITY_MISMATCH");
            amount.solid=amount.solid.plus(bound(source.solidM3(),a),a);amount.mass=amount.mass.plus(bound(source.massKg(),a),a);
        }
    }
    private static Balance balance(Bound parent,Bound allocated,Q width,Arithmetic a) {
        var residual=new Bound(a.sub(parent.lower(),allocated.upper()),a.sub(parent.upper(),allocated.lower()));
        if(residual.lower().signum()>0||residual.upper().signum()<0)throw new Halt("SOURCE_PARTITION_BALANCE_MISMATCH");
        if(a.sub(residual.upper(),residual.lower()).compareTo(width)>0)throw new Halt("PARTITION_PRECISION_UNRESOLVED");
        var common=new Bound(a.max(parent.lower(),allocated.lower()),a.min(parent.upper(),allocated.upper()));
        return new Balance(interval(parent),interval(allocated),interval(residual),interval(common));
    }
    private static Bound bound(SparseSpatialSedimentStratigraphy.Enclosure e,Arithmetic a){return new Bound(a.of(e.lower()),a.of(e.upper()));}
    private static Q q(ExactRational r){return new Q(r.numerator(),r.denominator());}
    private static ExactRational exact(Q q){return new ExactRational(q.n(),q.d());}
    private static Interval interval(Bound b){return new Interval(exact(b.lower()),exact(b.upper()));}
    private static String alignmentIdentity(SparseSpatialSedimentStratigraphy.GeometryAlignment a){return a.model()+":"+a.phaseOnlyM3()+":"+a.sourceOnlyM3();}
}
