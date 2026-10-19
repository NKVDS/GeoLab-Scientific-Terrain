package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact triangle hypsometry. Precompiled analytic integration, NOT sampled
 * storage, a lake allocation, or a spatial phase/source receipt. */
public final class SparseExactRoofStorageProfile {
    public static final String EXECUTOR="exact-original-roof-piecewise-cubic-storage-v1";
    private SparseExactRoofStorageProfile() { }
    public record Outcome(Optional<Profile> profile,String reason,long workConsumed) {
        public Profile requireComplete(){return profile.orElseThrow(()->new IllegalStateException("UNKNOWN exact roof profile: "+reason));}
    }
    public record Storage(String profileFingerprint,String domainFingerprint,ExactRational headY,ExactRational volumeM3) {
        public boolean waterAllocated(){return false;}
        public boolean spatialDistributionResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record StorageOutcome(Optional<Storage> storage,String reason,long workConsumed) {
        public Storage requireComplete(){return storage.orElseThrow(()->new IllegalStateException("UNKNOWN exact profile storage: "+reason));}
    }
    private record Triangle(Q low,Q middle,Q high,Q area,Q mean,Q lowerCoefficient,Q upperCoefficient) { }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
    }
    static Outcome compile(String domain,Map<String,SparseConservativeHydraulicDomain.Node> nodes,
            List<SparseConservativeHydraulicDomain.Face> faces,int bits,long maximumWork) {
        if(maximumWork<1)throw new IllegalArgumentException("Positive profile work required");
        PlanningCancellation.checkpoint();var work=new Work(maximumWork);
        try {
            work.add(1L+faces.size());var a=new Arithmetic(bits,work::add,true,false,true);
            var triangles=new ArrayList<Triangle>();var seen=new HashSet<String>();
            for(var face:faces) {
                work.add(1);if(!seen.add(face.id()))throw new Refusal("DUPLICATE_FACE");
                if(face.nodes().size()!=3)throw new Refusal("GEOMETRY_UNRESOLVED");
                var x=new Q[3];var z=new Q[3];var h=new Q[3];
                for(int i=0;i<3;i++) {
                    work.add(1);var n=nodes.get(face.nodes().get(i));if(n==null)throw new Refusal("FOREIGN_FACE");
                    x[i]=admit(n.x(),bits,work);z[i]=admit(n.z(),bits,work);h[i]=admit(n.roofY(),bits,work);
                }
                Q area=a.div(a.sub(a.mul(a.sub(x[1],x[0]),a.sub(z[2],z[0])),a.mul(a.sub(z[1],z[0]),a.sub(x[2],x[0]))),a.of(2));
                if(area.signum()<0)area=a.sub(ZERO,area);if(area.signum()==0)throw new Refusal("DEGENERATE_FACE");
                Arrays.sort(h,(left,right)->{work.add(1);return left.compareTo(right);});
                Q mean=a.div(a.add(a.add(h[0],h[1]),h[2]),a.of(3)),low=ZERO,high=ZERO;
                if(!h[0].equals(h[1]))low=a.div(area,a.mul(a.of(3),a.mul(a.sub(h[1],h[0]),a.sub(h[2],h[0]))));
                if(!h[1].equals(h[2]))high=a.div(area,a.mul(a.of(3),a.mul(a.sub(h[2],h[0]),a.sub(h[2],h[1]))));
                work.add(1);triangles.add(new Triangle(h[0],h[1],h[2],area,mean,low,high));
            }
            work.add(1L+triangles.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Profile(domain,bits,triangles)),"NONE",work.used);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
    }
    public static final class Profile {
        private final String domain,fingerprint;
        private final int bits;
        private final List<Triangle> triangles;
        private Profile(String domain,int bits,List<Triangle> triangles) {
            this.domain=domain;this.bits=bits;this.triangles=List.copyOf(triangles);
            fingerprint=NaturalDigests.digest(EXECUTOR,domain,Integer.toString(bits));
        }
        public String fingerprint(){return fingerprint;}
        public String domainFingerprint(){return domain;}
        public int triangleCount(){return triangles.size();}
        public boolean waterAllocated(){return false;}
        public boolean publicationAuthorized(){return false;}
        public StorageOutcome storageAt(ExactRational head,long maximumWork) {
            Objects.requireNonNull(head);if(maximumWork<1)throw new IllegalArgumentException("Positive query work required");
            PlanningCancellation.checkpoint();var work=new Work(maximumWork);
            try {
                Q h=admit(head,bits,work),volume=ZERO;var a=new Arithmetic(bits,work::add,true,false,true);
                for(var t:triangles) {
                    work.add(1);Q value;
                    if(h.compareTo(t.low)<=0)continue;
                    if(h.compareTo(t.high)>=0)value=a.mul(t.area,a.sub(h,t.mean));
                    else if(h.compareTo(t.middle)<=0)value=a.mul(t.lowerCoefficient,cube(a.sub(h,t.low),a));
                    else value=a.add(a.mul(t.area,a.sub(h,t.mean)),a.mul(t.upperCoefficient,cube(a.sub(t.high,h),a)));
                    if(value.signum()<0)throw new Refusal("NUMERICAL_UNRESOLVED");volume=a.add(volume,value);
                }
                work.add(1);PlanningCancellation.checkpoint();
                return new StorageOutcome(Optional.of(new Storage(fingerprint,domain,head,exact(volume))),"NONE",work.used);
            }catch(Refusal refusal){return new StorageOutcome(Optional.empty(),refusal.reason,work.used);}
        }
    }
    private static Q cube(Q value,Arithmetic a){return a.mul(a.mul(value,value),value);}
    private static Q admit(ExactRational value,int bits,Work work) {
        work.add(1L+(value.numerator().bitLength()+(long)value.denominator().bitLength())/64);
        if(value.numerator().bitLength()>bits||value.denominator().bitLength()>bits)throw new Refusal("RATIONAL_BITS_EXHAUSTED");
        return new Q(value.numerator(),value.denominator());
    }
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
