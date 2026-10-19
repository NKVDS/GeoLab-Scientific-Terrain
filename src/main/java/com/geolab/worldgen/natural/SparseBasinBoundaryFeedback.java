package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Locate actual exposed edges behind a solver-issued boundary refusal.
 * This is a support request, not an exterior/source closure certificate. */
public final class SparseBasinBoundaryFeedback {
    public static final String EXECUTOR="exact-refused-basin-exterior-edge-feedback-v1";
    private SparseBasinBoundaryFeedback() { }
    public record Edge(SparseConservativeHydraulicDomain.Node a,SparseConservativeHydraulicDomain.Node b,
                       ExactRational firstContactY) { }
    public static final class Feedback {
        private final String domain,storage,basin;
        private final ExactRational head;
        private final List<Edge> edges;
        private Feedback(String domain,String storage,String basin,ExactRational head,List<Edge> edges) {
            this.domain=domain;this.storage=storage;this.basin=basin;this.head=head;this.edges=List.copyOf(edges);
        }
        public String domainFingerprint(){return domain;}
        public String storageFingerprint(){return storage;}
        public String basinId(){return basin;}
        public ExactRational firstUnsupportedHeadY(){return head;}
        public List<Edge> edges(){return edges;}
        public boolean naturalPhysicalClosureProved(){return false;}
    }
    public record Outcome(Optional<Feedback> feedback,String reason,long workConsumed) {
        public Feedback requireComplete(){return feedback.orElseThrow(()->new IllegalStateException("UNKNOWN boundary feedback: "+reason));}
    }
    public static Outcome locate(SparseConservativeHydraulicDomain.Domain domain,SparseExactHydraulicTopology.Forest forest,
                                 SparseExactBasinStorage.Program storage,SparseConservativeBasinWater.BoundaryContact contact,
                                 long maximumWork) {
        Objects.requireNonNull(domain);Objects.requireNonNull(forest);Objects.requireNonNull(storage);Objects.requireNonNull(contact);
        if(maximumWork<1)throw new IllegalArgumentException("Positive boundary feedback allowance required");
        PlanningCancellation.checkpoint();long[] used={0};
        java.util.function.LongConsumer work=n->{PlanningCancellation.checkpoint();if(n<0||n>maximumWork-used[0])throw new Refusal("WORK_EXHAUSTED");used[0]+=n;};
        try {
            work.accept(1);
            if(!domain.fingerprint().equals(forest.domainFingerprint())||!domain.fingerprint().equals(storage.domainFingerprint())
                    ||!forest.fingerprint().equals(storage.forestFingerprint())||!storage.fingerprint().equals(contact.storageFingerprint()))
                throw new Refusal("FOREIGN_BOUNDARY_INPUT");
            var region=storage.regions().get(contact.basinId());
            if(region==null||!region.firstUnknownExteriorY().equals(Optional.of(contact.firstUnsupportedHeadY())))
                throw new Refusal("FOREIGN_BOUNDARY_CONTACT");
            var a=new Arithmetic(domain.rationalBits(),work,true,false,true);var edges=new ArrayList<Edge>();
            for(var gap:domain.boundaryGaps()) {
                work.accept(1);if(!gap.firstContactY().equals(contact.firstUnsupportedHeadY()))continue;
                var left=domain.nodes().get(gap.a());var right=domain.nodes().get(gap.b());
                if(left==null||right==null)throw new Refusal("FOREIGN_BOUNDARY_EDGE");
                int sign=a.sub(q(left.roofY()),q(right.roofY())).signum();
                var low=sign<0||sign==0&&left.id().compareTo(right.id())<0?left:right;
                var owner=storage.regions().get(forest.nodeBasin().get(low.id()));
                if(owner==null)throw new Refusal("FOREIGN_BOUNDARY_OWNER");
                if(owner.firstLocalGroup()>=region.firstLocalGroup()&&owner.firstLocalGroup()<region.endLocalGroup()) {
                    work.accept(1);edges.add(new Edge(left,right,gap.firstContactY()));
                }
            }
            if(edges.isEmpty())throw new Refusal("BOUNDARY_EDGE_UNRESOLVED");
            work.accept(1L+edges.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Feedback(domain.fingerprint(),storage.fingerprint(),contact.basinId(),contact.firstUnsupportedHeadY(),edges)),"NONE",used[0]);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,used[0]);}
    }
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
}
