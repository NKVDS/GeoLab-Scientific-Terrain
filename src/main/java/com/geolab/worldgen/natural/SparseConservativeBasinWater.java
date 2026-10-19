package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Conditional finite-inventory fill-and-merge. An underfilled saddle with
 * unassigned inflow is unresolved, never an invented equal-head child split. */
public final class SparseConservativeBasinWater {
    public static final String MODEL="finite-inventory-determinate-exact-saddle-fill-and-merge-v1";
    public static final String EXECUTOR="local-face-component-capacity-deferred-frontier-bisection-v1";
    private SparseConservativeBasinWater() { }
    public record Limits(int maximumBasins,int maximumPools,int maximumRefinements,long maximumWork) {
        public Limits {if(maximumBasins<1||maximumPools<1||maximumRefinements<0||maximumRefinements>128||maximumWork<1)throw new IllegalArgumentException("Invalid finite basin water limits");}
    }
    public record Pool(String basinId,ExactRational waterM3,ExactRational lowerHeadY,ExactRational upperHeadY,
            ExactRational firstUnsupportedHeadY,boolean upperBoundaryIsUnknownExterior,int refinements) {
        public boolean rationalHeadProved(){return lowerHeadY.equals(upperHeadY);}
        public boolean spatialWaterSourcePartitionResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    /** A solver-issued refusal witness, never caller-supplied expansion authority. */
    public static final class BoundaryContact {
        private final String storage,basin;
        private final ExactRational head;
        private BoundaryContact(SparseExactBasinStorage.Program input,String basin,Q head) {
            storage=input.fingerprint();this.basin=basin;this.head=exact(head);
        }
        public String storageFingerprint(){return storage;}
        public String basinId(){return basin;}
        public ExactRational firstUnsupportedHeadY(){return head;}
    }
    public record Outcome(Optional<Allocation> allocation,String reason,long workConsumed,Optional<BoundaryContact> boundaryContact) {
        public Outcome {Objects.requireNonNull(allocation);Objects.requireNonNull(reason);Objects.requireNonNull(boundaryContact);}
        public Outcome(Optional<Allocation> allocation,String reason,long workConsumed){this(allocation,reason,workConsumed,Optional.empty());}
        public Allocation requireComplete(){return allocation.orElseThrow(()->new IllegalStateException("UNKNOWN finite basin allocation: "+reason));}
    }
    public static final class Allocation {
        private final String domain,forest,program,fingerprint,observer;
        private final Map<String,Pool> pools;
        private final Map<String,String> retainedOwners;
        private final ExactRational retained,residual;
        private Allocation(SparseExactBasinStorage.Program input,Map<String,Pool> pools,Map<String,String> owners,int refinements) {
            domain=input.domainFingerprint();forest=input.forestFingerprint();program=input.fingerprint();this.pools=Collections.unmodifiableMap(new TreeMap<>(pools));
            retainedOwners=Collections.unmodifiableMap(new TreeMap<>(owners));retained=input.retainedM3();residual=input.inheritedReductionResidualM3();
            fingerprint=NaturalDigests.digest(MODEL,EXECUTOR,program);
            observer=NaturalDigests.digest(fingerprint,"exact-component-head-brackets-v1",Integer.toString(refinements));
        }
        public String fingerprint(){return fingerprint;}
        public String observerFingerprint(){return observer;}
        public String domainFingerprint(){return domain;}
        public String forestFingerprint(){return forest;}
        public String storageProgramFingerprint(){return program;}
        public Map<String,Pool> pools(){return pools;}
        /** Every positive original local basin stock belongs to exactly one
         * final pool; this is conditional ownership, NOT a global debit. */
        public Map<String,String> retainedOwners(){return retainedOwners;}
        public ExactRational retainedM3(){return retained;}
        public ExactRational inheritedReductionResidualM3(){return residual;}
        public boolean finiteInventoryEquilibrated(){return true;}
        public boolean unknownExteriorNotReachedByThisInventory(){return true;}
        public boolean partialSaddleRoutingResolved(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    private record State(Q inventory,Q excess,boolean unresolved,Pool pool) { }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
        long remaining(){if(used>=maximum)throw new Refusal("WORK_EXHAUSTED");return maximum-used;}
    }
    public static Outcome solve(SparseExactBasinStorage.Program input,Limits limits) {
        Objects.requireNonNull(input);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        BoundaryContact contact=null;
        try {
            work.add(1);if(input.regions().size()>limits.maximumBasins())throw new Refusal("STRUCTURE_LIMIT");
            work.add(1L+input.regions().size());var states=new HashMap<String,State>();var a=new Arithmetic(input.rationalBits(),work::add,true,false,true);
            for(int i=input.preorder().size()-1;i>=0;i--) {
                work.add(1);var r=input.preorder().get(i);Q local=q(r.localRetainedM3()),stock=local;
                if(local.signum()<0)throw new Refusal("NEGATIVE_WATER_STOCK");
                boolean unresolved=local.signum()>0;
                for(String child:r.children()) {
                    work.add(1);var s=states.get(child);stock=a.add(stock,s.inventory());
                    unresolved|=s.unresolved()||s.excess().signum()>0;
                }
                if(stock.signum()==0){states.put(r.id(),new State(ZERO,ZERO,false,null));continue;}
                Q birth=q(r.birthY()),atBirth=storage(input,r.id(),birth,work);
                if(stock.compareTo(atBirth)<0) {
                    // No connected pool is possible here. Defer this unresolved
                    // routing: a higher, sufficiently filled merge can resolve it.
                    states.put(r.id(),new State(stock,ZERO,unresolved,null));continue;
                }
                Q cap=r.parentSaddleY().map(SparseConservativeBasinWater::q).orElse(null);
                Q exterior=r.firstUnknownExteriorY().map(SparseConservativeBasinWater::q).orElse(null);
                boolean exteriorCap=exterior!=null&&(cap==null||exterior.compareTo(cap)<=0);
                if(exteriorCap)cap=exterior;
                if(cap==null)throw new Refusal("EXTERIOR_GEOMETRY_UNRESOLVED");
                if(cap.compareTo(birth)<=0) {
                    if(exteriorCap)contact=new BoundaryContact(input,r.id(),cap);
                    throw new Refusal("BOUNDARY_UNKNOWN");
                }
                Q capacity=storage(input,r.id(),cap,work);
                if(capacity.compareTo(atBirth)<=0)throw new Refusal("COMPONENT_STORAGE_UNRESOLVED");
                int comparison=stock.compareTo(capacity);
                if(comparison>=0) {
                    if(exteriorCap){contact=new BoundaryContact(input,r.id(),cap);throw new Refusal("BOUNDARY_UNKNOWN");}
                    var pool=new Pool(r.id(),exact(capacity),exact(cap),exact(cap),exact(cap),false,0);
                    states.put(r.id(),new State(stock,a.sub(stock,capacity),false,pool));continue;
                }
                // Capacity decides connectivity without solving discarded child
                // heads. Only surviving pools receive numerical refinement.
                Q high=stock.equals(atBirth)?birth:cap;
                states.put(r.id(),new State(stock,ZERO,false,new Pool(r.id(),exact(stock),exact(birth),exact(high),exact(cap),exteriorCap,0)));
            }
            var pools=new TreeMap<String,Pool>();var owners=new TreeMap<String,String>();var pending=new ArrayDeque<String>(input.roots());Q assigned=ZERO;
            while(!pending.isEmpty()) {
                work.add(1);String id=pending.removeFirst();var s=states.get(id);var r=input.regions().get(id);
                if(s.unresolved()||s.excess().signum()>0)throw new Refusal("SADDLE_RECEIVER_UNRESOLVED");
                if(s.pool()==null){for(String child:r.children()){work.add(1);pending.addLast(child);}continue;}
                if(pools.size()>=limits.maximumPools())throw new Refusal("POOL_LIMIT");
                Pool pool=refine(input,s.pool(),limits.maximumRefinements(),a,work);pools.put(id,pool);assigned=a.add(assigned,q(pool.waterM3()));
                for(int i=r.firstLocalGroup();i<r.endLocalGroup();i++) {
                    work.add(1);var local=input.preorder().get(i);
                    if(!local.localRetainedM3().isZero()&&owners.put(local.id(),id)!=null)throw new Refusal("DUPLICATE_RETAINED_OWNER");
                }
            }
            if(!assigned.equals(q(input.retainedM3())))throw new Refusal("RETAINED_STOCK_MISMATCH");
            work.add(1L+pools.size()+owners.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Allocation(input,pools,owners,limits.maximumRefinements())),"NONE",work.used);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used,
                refusal.reason.equals("BOUNDARY_UNKNOWN")?Optional.ofNullable(contact):Optional.empty());}
    }
    private static Pool refine(SparseExactBasinStorage.Program input,Pool initial,int maximumRefinements,Arithmetic a,Work work) {
        Q low=q(initial.lowerHeadY()),high=q(initial.upperHeadY()),stock=q(initial.waterM3());int refinements=0;
        if(!low.equals(high))for(int step=0;step<maximumRefinements;step++) {
            work.add(1);Q middle=a.div(a.add(low,high),a.of(2));Q volume=storage(input,initial.basinId(),middle,work);refinements++;
            int c=volume.compareTo(stock);if(c==0){low=middle;high=middle;break;}
            if(c<0)low=middle;else high=middle;
        }
        return new Pool(initial.basinId(),initial.waterM3(),exact(low),exact(high),initial.firstUnsupportedHeadY(),initial.upperBoundaryIsUnknownExterior(),refinements);
    }
    private static Q storage(SparseExactBasinStorage.Program input,String id,Q head,Work work) {
        var result=input.storageAt(id,exact(head),work.remaining());work.add(result.workConsumed());
        if(result.storage().isEmpty())throw new Refusal(result.reason());return q(result.requireComplete().volumeM3());
    }
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
