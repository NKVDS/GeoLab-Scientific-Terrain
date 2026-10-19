package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalSourcePartition;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Source boxes intersected with the actual substrate, not source fractions
 * multiplied by the total cut volume. Unproved OCCUPIED volume stays unknown. */
public final class SparseOccupiedRockMeasure {
    public static final String MODEL="partitioned-source-exact-substrate-intersection-v1";
    private SparseOccupiedRockMeasure(){ }
    public record Portion(GeologicalSourcePartition.Portion source,SparseHomogeneousRockMeasure.Measure measure){ }
    public record Unresolved(GeologicalSourcePartition.Unresolved source,ExactRational occupiedBulkM3){ }
    public static final class Measure {
        private final GeologicalSourcePartition.Partition partition;
        private final String footprint;
        private final List<Portion> portions;
        private final List<Unresolved> unresolved;
        private final SparseHomogeneousRockMeasure.Measure resolved;
        private final ExactRational unknown,total;
        private Measure(GeologicalSourcePartition.Partition partition,String footprint,List<Portion> portions,
                        List<Unresolved> unresolved,SparseHomogeneousRockMeasure.Measure resolved,ExactRational unknown,ExactRational total){
            this.partition=partition;this.footprint=footprint;this.portions=List.copyOf(portions);this.unresolved=List.copyOf(unresolved);
            this.resolved=resolved;this.unknown=unknown;this.total=total;
        }
        public GeologicalSourcePartition.Partition partition(){return partition;}
        public String footprintFingerprint(){return footprint;}
        public List<Portion> portions(){return portions;}
        public List<Unresolved> unresolved(){return unresolved;}
        public SparseHomogeneousRockMeasure.Measure resolved(){return resolved;}
        public ExactRational unresolvedOccupiedBulkM3(){return unknown;}
        public ExactRational substrateBulkM3(){return total;}
        public boolean allOccupiedSourcesResolved(){return unknown.isZero();}
        public boolean globalStockSpent(){return false;}
        public boolean nativeQuantizationPerformed(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Measure> measure,String reason,long workConsumed){
        public Measure requireComplete(){return measure.orElseThrow(()->new IllegalStateException("UNKNOWN occupied rock: "+reason));}
    }
    public static Outcome measure(GeologicalSourcePartition.Partition partition,SparseConservativeSedimentStratigraphy.Footprint footprint,
                                  int maximumPortions,int maximumBits,long maximumWork){
        Objects.requireNonNull(partition);Objects.requireNonNull(footprint);PlanningCancellation.checkpoint();
        if(maximumPortions<1||maximumPortions>1_000_000||maximumBits<64||maximumBits>65536||maximumWork<1)
            throw new IllegalArgumentException("Bounded occupied source arithmetic required");
        int count=partition.portions().size()+partition.unresolved().size();
        if(count>maximumPortions)return new Outcome(Optional.empty(),"STRUCTURE_LIMIT",0);
        long[] used={0};java.util.function.LongConsumer work=n->{
            PlanningCancellation.checkpoint();if(n<0||n>maximumWork-used[0])throw new Refusal("WORK_EXHAUSTED");used[0]+=n;
        };
        try {
            work.accept(1L+count);
            var boxes=new ArrayList<GeologicalHistory.Box>(count+1);
            boxes.add(new GeologicalHistory.Box(partition.x(),partition.x()+1d,partition.y(),partition.y()+1d,partition.z(),partition.z()+1d));
            for(var p:partition.portions())boxes.add(p.properties().box());
            for(var p:partition.unresolved())boxes.add(p.box());
            if(used[0]>=maximumWork)throw new Refusal("WORK_EXHAUSTED");
            var clipped=footprint.measureSubstrateBoxes(boxes,maximumPortions+1,maximumWork-used[0]);
            work.accept(clipped.workConsumed());if(clipped.boxes().isEmpty())throw new Refusal(clipped.reason());
            var volumes=clipped.requireComplete();var a=new Arithmetic(maximumBits,work,true,false,true);
            var total=checked(volumes.getFirst().substrateBulkM3(),maximumBits,work);
            Q bulk=ZERO,solid=ZERO,pore=ZERO,mass=ZERO,unknown=ZERO;
            var portions=new ArrayList<Portion>();var unresolved=new ArrayList<Unresolved>();int index=1;
            for(var source:partition.portions()) {
                work.accept(1);var clip=volumes.get(index++);
                Q b=checked(clip.substrateBulkM3(),maximumBits,work),limit=checked(source.bulkM3(),maximumBits,work);
                if(b.signum()<0||b.compareTo(limit)>0)throw new Refusal("SOURCE_BOX_INTERSECTION_MISMATCH");
                var properties=source.properties().referenceMaterial().properties();
                Q phi=a.of(properties.porosity()),density=a.of(properties.grainDensityKgM3());
                Q s=a.mul(b,a.sub(ONE,phi)),p=a.mul(b,phi),m=a.mul(s,density);
                if(!a.add(s,p).equals(b))throw new Refusal("CONSTITUTIVE_BALANCE_UNRESOLVED");
                bulk=a.add(bulk,b);solid=a.add(solid,s);pore=a.add(pore,p);mass=a.add(mass,m);
                work.accept(5);portions.add(new Portion(source,new SparseHomogeneousRockMeasure.Measure(exact(b),exact(s),exact(p),exact(m))));
            }
            for(var source:partition.unresolved()) {
                work.accept(1);Q b=checked(volumes.get(index++).substrateBulkM3(),maximumBits,work);
                Q limit=checked(source.bulkM3(),maximumBits,work);
                if(b.signum()<0||b.compareTo(limit)>0)throw new Refusal("SOURCE_BOX_INTERSECTION_MISMATCH");
                unknown=a.add(unknown,b);work.accept(2);unresolved.add(new Unresolved(source,exact(b)));
            }
            if(!a.add(bulk,unknown).equals(total)||!a.add(solid,pore).equals(bulk))throw new Refusal("OCCUPIED_SOURCE_BALANCE_UNRESOLVED");
            work.accept(6L+portions.size()+unresolved.size());
            var result=new Measure(partition,footprint.fingerprint(),portions,unresolved,
                    new SparseHomogeneousRockMeasure.Measure(exact(bulk),exact(solid),exact(pore),exact(mass)),exact(unknown),exact(total));
            PlanningCancellation.checkpoint();return new Outcome(Optional.of(result),"NONE",used[0]);
        }catch(Refusal failure){return new Outcome(Optional.empty(),failure.reason,used[0]);}
    }
    private static Q checked(ExactRational value,int bits,java.util.function.LongConsumer work){
        if(value.numerator().bitLength()>bits||value.denominator().bitLength()>bits)throw new Refusal("RATIONAL_BITS_EXHAUSTED");
        work.accept(1L+(value.numerator().bitLength()+(long)value.denominator().bitLength())/64);
        return new Q(value.numerator(),value.denominator());
    }
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
