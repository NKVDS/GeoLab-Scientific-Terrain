package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Component storage on the original PL mesh, valid only between a merge's
 * birth and its parent saddle. Local face kernels are compiled exactly once. */
public final class SparseExactBasinStorage {
    public static final String EXECUTOR="exact-lower-star-component-local-face-storage-v1";
    private SparseExactBasinStorage() { }
    public record Limits(int maximumBasins,int maximumTriangles,long maximumWork) {
        public Limits {if(maximumBasins<1||maximumTriangles<1||maximumWork<1)throw new IllegalArgumentException("Positive basin storage limits required");}
    }
    public record Region(String id,ExactRational birthY,List<String> children,Optional<String> parent,
            Optional<ExactRational> parentSaddleY,Optional<ExactRational> firstUnknownExteriorY,
            ExactRational localRetainedM3,int firstLocalGroup,int endLocalGroup) {
        public Region {children=List.copyOf(children);}
    }
    public record Outcome(Optional<Program> program,String reason,long workConsumed) {
        public Program requireComplete(){return program.orElseThrow(()->new IllegalStateException("UNKNOWN basin storage: "+reason));}
    }
    public record Storage(String programFingerprint,String basinId,ExactRational headY,ExactRational volumeM3) {
        public boolean waterAllocated(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record StorageOutcome(Optional<Storage> storage,String reason,long workConsumed) {
        public Storage requireComplete(){return storage.orElseThrow(()->new IllegalStateException("UNKNOWN component storage: "+reason));}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=maximum)throw new Refusal("WORK_EXHAUSTED");return maximum-used;}
    }
    public static Outcome compile(SparseConservativeHydraulicDomain.Domain domain,
            SparseExactHydraulicTopology.Forest forest,Limits limits) {
        Objects.requireNonNull(domain);Objects.requireNonNull(forest);Objects.requireNonNull(limits);
        PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        try {
            work.add(1);
            if(!forest.domainFingerprint().equals(domain.fingerprint()))throw new Refusal("FOREIGN_HYDRAULIC_INPUT");
            if(forest.basins().size()>limits.maximumBasins()||domain.faces().size()>limits.maximumTriangles())throw new Refusal("STRUCTURE_LIMIT");
            work.add(1L+forest.basins().size()+domain.faces().size()+domain.nodes().size());
            var parents=new HashMap<String,String>();var order=new ArrayList<String>();var seen=new HashSet<String>();
            var pending=new ArrayDeque<String>();for(int i=forest.roots().size()-1;i>=0;i--)pending.push(forest.roots().get(i));
            while(!pending.isEmpty()) {
                work.add(1);String id=pending.pop();var b=forest.basins().get(id);
                if(b==null||!seen.add(id))throw new Refusal("FOREST_UNRESOLVED");order.add(id);
                for(int i=b.children().size()-1;i>=0;i--) {
                    work.add(1);String child=b.children().get(i);
                    if(parents.put(child,id)!=null)throw new Refusal("FOREST_UNRESOLVED");pending.push(child);
                }
            }
            if(order.size()!=forest.basins().size())throw new Refusal("FOREST_UNRESOLVED");
            var faces=new HashMap<String,List<SparseConservativeHydraulicDomain.Face>>();
            var exterior=new HashMap<String,Q>();var ends=new HashMap<String,Integer>();
            for(String id:order){work.add(1);faces.put(id,new ArrayList<>());}
            for(var face:domain.faces()) {
                work.add(1);String id=forest.faceBasin().get(face.id());
                if(!faces.containsKey(id))throw new Refusal("FOREIGN_FACE");faces.get(id).add(face);
            }
            for(var gap:domain.boundaryGaps()) {
                work.add(1);var left=domain.nodes().get(gap.a());var right=domain.nodes().get(gap.b());
                if(left==null||right==null)throw new Refusal("FOREIGN_BOUNDARY");
                int c=q(left.roofY()).compareTo(q(right.roofY()));
                var low=c<0||c==0&&left.id().compareTo(right.id())<0?left:right;
                String id=forest.nodeBasin().get(low.id());if(!faces.containsKey(id))throw new Refusal("FOREIGN_BOUNDARY");
                Q h=q(gap.firstContactY()),old=exterior.get(id);if(old==null||h.compareTo(old)<0)exterior.put(id,h);
            }
            var profiles=new ArrayList<SparseExactRoofStorageProfile.Profile>();
            for(int i=0;i<order.size();i++) {
                work.add(1);String id=order.get(i);var local=faces.get(id);
                local.sort((left,right)->{work.add(1);return left.id().compareTo(right.id());});
                String identity=NaturalDigests.digest(EXECUTOR,domain.fingerprint(),forest.fingerprint(),id);
                var compiled=SparseExactRoofStorageProfile.compile(identity,domain.nodes(),local,domain.rationalBits(),work.remaining());
                work.add(compiled.workConsumed());if(compiled.profile().isEmpty())throw new Refusal(compiled.reason());
                profiles.add(compiled.requireComplete());ends.put(id,i+1);
            }
            for(int i=order.size()-1;i>=0;i--) {
                work.add(1);String id=order.get(i),parent=parents.get(id);
                if(parent!=null) {
                    ends.merge(parent,ends.get(id),Math::max);
                    Q h=exterior.get(id),old=exterior.get(parent);if(h!=null&&(old==null||h.compareTo(old)<0))exterior.put(parent,h);
                }
            }
            var regions=new LinkedHashMap<String,Region>();
            for(int i=0;i<order.size();i++) {
                work.add(1);String id=order.get(i),parent=parents.get(id);var b=forest.basins().get(id);
                var saddle=parent==null?Optional.<ExactRational>empty():Optional.of(forest.basins().get(parent).birthY());
                regions.put(id,new Region(id,b.birthY(),b.children(),Optional.ofNullable(parent),saddle,
                        Optional.ofNullable(exterior.get(id)).map(SparseExactBasinStorage::exact),b.localRetainedM3(),i,ends.get(id)));
            }
            work.add(1L+regions.size()+profiles.size()+forest.roots().size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Program(domain.fingerprint(),forest.fingerprint(),domain.rationalBits(),
                    regions,profiles,forest.roots(),domain.retainedM3(),domain.inheritedReductionResidualM3())),"NONE",work.used);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
    }
    public static final class Program {
        private final String domain,forest,fingerprint;
        private final int bits;
        private final Map<String,Region> regions;
        private final List<Region> preorder;
        private final List<SparseExactRoofStorageProfile.Profile> localProfiles;
        private final List<String> roots;
        private final ExactRational retained,residual;
        private Program(String domain,String forest,int bits,Map<String,Region> regions,
                List<SparseExactRoofStorageProfile.Profile> localProfiles,List<String> roots,ExactRational retained,ExactRational residual) {
            this.domain=domain;this.forest=forest;this.bits=bits;this.regions=Collections.unmodifiableMap(new LinkedHashMap<>(regions));
            this.preorder=List.copyOf(regions.values());this.localProfiles=List.copyOf(localProfiles);this.roots=List.copyOf(roots);this.retained=retained;this.residual=residual;
            fingerprint=NaturalDigests.digest(EXECUTOR,domain,forest,Integer.toString(bits));
        }
        public String fingerprint(){return fingerprint;}
        public String domainFingerprint(){return domain;}
        public String forestFingerprint(){return forest;}
        public Map<String,Region> regions(){return regions;}
        public List<Region> preorder(){return preorder;}
        public List<String> roots(){return roots;}
        public ExactRational retainedM3(){return retained;}
        public ExactRational inheritedReductionResidualM3(){return residual;}
        int rationalBits(){return bits;}
        public boolean waterAllocated(){return false;}
        public boolean publicationAuthorized(){return false;}
        public StorageOutcome storageAt(String basinId,ExactRational head,long maximumWork) {
            Objects.requireNonNull(basinId);Objects.requireNonNull(head);if(maximumWork<1)throw new IllegalArgumentException("Positive component work required");
            PlanningCancellation.checkpoint();var work=new Work(maximumWork);
            try {
                work.add(1L+(head.numerator().bitLength()+(long)head.denominator().bitLength())/64);
                if(head.numerator().bitLength()>bits||head.denominator().bitLength()>bits)throw new Refusal("RATIONAL_BITS_EXHAUSTED");
                var r=regions.get(basinId);if(r==null)throw new Refusal("FOREIGN_BASIN");Q h=q(head);
                if(h.compareTo(q(r.birthY()))<0||r.parentSaddleY().isPresent()&&h.compareTo(q(r.parentSaddleY().orElseThrow()))>0)
                    throw new Refusal("OUTSIDE_COMPONENT_HEAD_REGIME");
                var a=new Arithmetic(bits,work::add,true,false,true);Q volume=ZERO;
                for(int i=r.firstLocalGroup();i<r.endLocalGroup();i++) {
                    work.add(1);var part=localProfiles.get(i).storageAt(head,work.remaining());work.add(part.workConsumed());
                    if(part.storage().isEmpty())throw new Refusal(part.reason());volume=a.add(volume,q(part.requireComplete().volumeM3()));
                }
                work.add(1);PlanningCancellation.checkpoint();
                return new StorageOutcome(Optional.of(new Storage(fingerprint,basinId,head,exact(volume))),"NONE",work.used);
            }catch(Refusal refusal){return new StorageOutcome(Optional.empty(),refusal.reason,work.used);}
        }
    }
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
