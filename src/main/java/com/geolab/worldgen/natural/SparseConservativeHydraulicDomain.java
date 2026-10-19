package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Input-bound exact-roof storage oracle, not a lake solver or stock debit. */
public final class SparseConservativeHydraulicDomain {
    public static final String EXECUTOR="conservative-exact-roof-retained-inventory-storage-v1";
    private SparseConservativeHydraulicDomain() { }
    public record Limits(int maximumNodes,int maximumTriangles,int maximumRationalBits,long maximumWork) {
        public Limits {
            if(maximumNodes<1||maximumTriangles<1||maximumRationalBits<128||maximumRationalBits>8192||maximumWork<1)
                throw new IllegalArgumentException("Invalid hydraulic input limits");
        }
    }
    public record Node(String id,ExactRational x,ExactRational z,ExactRational roofY,ExactRational retainedM3) { }
    public record Face(String id,List<String> nodes) { public Face {nodes=List.copyOf(nodes);} }
    /** An exposed mesh edge has no implied wall, outlet, inflow or head. */
    public record BoundaryGap(String a,String b,ExactRational firstContactY) { }
    public record Outcome(Optional<Domain> domain,String reason,long workConsumed) {
        public Domain requireComplete(){return domain.orElseThrow(()->new IllegalStateException("UNKNOWN exact hydraulic domain: "+reason));}
    }
    public record Storage(String domainFingerprint,ExactRational headY,ExactRational volumeM3) {
        public boolean waterAllocated(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record StorageOutcome(Optional<Storage> storage,String reason,long workConsumed) {
        public Storage requireComplete(){return storage.orElseThrow(()->new IllegalStateException("UNKNOWN exact storage: "+reason));}
    }
    private static final class Work {
        final long maximum;long used;
        Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Refusal("WORK_EXHAUSTED");used+=n;}
    }
    private record Edge(String a,String b) implements Comparable<Edge> {
        static Edge of(String a,String b){return a.compareTo(b)<0?new Edge(a,b):new Edge(b,a);}
        public int compareTo(Edge e){int c=a.compareTo(e.a);return c==0?b.compareTo(e.b):c;}
    }
    private record Patch(Face face,ContactField roof) { }
    static Outcome compile(String geometry,String expectedExecution,SparseHistoryReconstruction.FrozenField field,
            Map<String,SparseConservativeSedimentStratigraphy.Column> columns,SparseLandscapeEvolution.Result history,Limits limits) {
        Objects.requireNonNull(history);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();var work=new Work(limits.maximumWork());
        try {
            work.add(1);
            if(history.status()!=SparseLandscapeEvolution.Status.COMPLETE||!expectedExecution.equals(history.fingerprint()))
                throw new Refusal("FOREIGN_OR_INCOMPLETE_HISTORY");
            if(history.nodes().size()>limits.maximumNodes()||history.nodes().size()!=columns.size())throw new Refusal("NODE_LIMIT_OR_MISMATCH");
            var a=new Arithmetic(limits.maximumRationalBits(),work::add,true,false,true);
            var nodes=new TreeMap<String,Node>();Q retained=ZERO;
            double minX=Double.POSITIVE_INFINITY,minZ=minX,maxX=Double.NEGATIVE_INFINITY,maxZ=maxX;
            for(var state:history.nodes()) {
                work.add(1);var column=columns.get(state.id());
                if(column==null||nodes.containsKey(state.id()))throw new Refusal("NODE_IDENTITY_MISMATCH");
                Q water=a.of(state.retainedRunoffCubicMetres());if(water.signum()<0)throw new Refusal("NEGATIVE_WATER_STOCK");
                var node=new Node(state.id(),exact(a.of(state.xMetres())),exact(a.of(state.zMetres())),column.surfaceY(),exact(water));
                admit(node.roofY(),limits.maximumRationalBits(),work);nodes.put(node.id(),node);retained=a.add(retained,water);
                minX=Math.min(minX,state.xMetres());maxX=Math.max(maxX,state.xMetres());minZ=Math.min(minZ,state.zMetres());maxZ=Math.max(maxZ,state.zMetres());
            }
            if(!(minX<maxX&&minZ<maxZ))throw new Refusal("GEOMETRY_UNRESOLVED");
            Q ledger=a.of(history.waterBalance().retainedRunoffCubicMetres());
            if(ledger.signum()<0)throw new Refusal("NEGATIVE_WATER_STOCK");
            Q residual=a.sub(retained,ledger); // Report inherited reduction error; never repair or credit it.
            var triangles=field.originalRectangleTriangles(minX,minZ,maxX,maxZ,work::add,n->{if(n>limits.maximumTriangles())throw new Refusal("TRIANGLE_LIMIT");});
            var patches=new ArrayList<Patch>();var faceIds=new HashSet<String>();var used=new HashSet<String>();var edges=new TreeMap<Edge,Integer>();
            var window=new Window(a.of(minX),a.of(minZ),a.of(maxX),a.of(maxZ),ZERO,ONE);Q area=ZERO;
            for(var triangle:triangles) {
                work.add(1);if(!faceIds.add(triangle.id()))throw new Refusal("DUPLICATE_FACE");
                var vertices=new ArrayList<Vertex>();var roof=new ArrayList<Q>();var ids=new ArrayList<String>();
                for(var v:triangle.nodes()) {
                    work.add(1);var n=nodes.get(v.id());
                    if(n==null||!q(n.x()).equals(a.of(v.x()))||!q(n.z()).equals(a.of(v.z())))throw new Refusal("GEOMETRY_IDENTITY_MISMATCH");
                    ids.add(n.id());used.add(n.id());roof.add(q(n.roofY()));vertices.add(new Vertex(q(n.x()),q(n.z()),ZERO,ZERO,ZERO,ZERO));
                }
                if(new HashSet<>(ids).size()!=3)throw new Refusal("DEGENERATE_FACE");
                var horizontal=prepareHorizontal(vertices,window,a);Q faceArea=horizontalIntegral(horizontal,List.of(ONE,ONE,ONE),a);
                if(faceArea.signum()<=0)throw new Refusal("DEGENERATE_FACE");area=a.add(area,faceArea);
                for(int i=0;i<3;i++){work.add(1);if(edges.merge(Edge.of(ids.get(i),ids.get((i+1)%3)),1,Integer::sum)>2)throw new Refusal("NONMANIFOLD_EDGE");}
                patches.add(new Patch(new Face(triangle.id(),ids),prepareContact(horizontal,roof,a)));
            }
            if(used.size()!=nodes.size()||patches.isEmpty())throw new Refusal("NODE_SUPPORT_UNRESOLVED");
            var gaps=new ArrayList<BoundaryGap>();
            for(var e:edges.entrySet()){work.add(1);if(e.getValue()==1)gaps.add(new BoundaryGap(e.getKey().a,e.getKey().b,exact(a.min(q(nodes.get(e.getKey().a).roofY()),q(nodes.get(e.getKey().b).roofY())))));}
            var order=new ArrayList<>(nodes.keySet());
            order.sort((left,right)->{work.add(1);int c=q(nodes.get(left).roofY()).compareTo(q(nodes.get(right).roofY()));return c==0?left.compareTo(right):c;});
            work.add(1L+nodes.size()+patches.size()+gaps.size()+order.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Domain(geometry,expectedExecution,limits.maximumRationalBits(),nodes,patches,gaps,order,exact(area),exact(retained),exact(ledger),exact(residual))),"NONE",work.used);
        }catch(Refusal refusal){return new Outcome(Optional.empty(),refusal.reason,work.used);}
    }
    /** Retains only immutable nodes/faces/contact polygons, never parent, history,
     * old hydrology, solver, callbacks or per-query arithmetic. */
    public static final class Domain {
        private final String geometry,execution,fingerprint;
        private final int bits;
        private final Map<String,Node> nodes;
        private final List<Patch> patches;
        private final List<Face> faces;
        private final List<BoundaryGap> gaps;
        private final List<String> order;
        private final ExactRational area,retained,ledger,residual;
        private Domain(String geometry,String execution,int bits,Map<String,Node> nodes,List<Patch> patches,List<BoundaryGap> gaps,List<String> order,
                ExactRational area,ExactRational retained,ExactRational ledger,ExactRational residual) {
            this.geometry=geometry;this.execution=execution;this.bits=bits;this.nodes=Collections.unmodifiableMap(new TreeMap<>(nodes));
            this.patches=List.copyOf(patches);this.faces=patches.stream().map(Patch::face).toList();this.gaps=List.copyOf(gaps);this.order=List.copyOf(order);
            this.area=area;this.retained=retained;this.ledger=ledger;this.residual=residual;
            fingerprint=NaturalDigests.digest(EXECUTOR,geometry,execution,Integer.toString(bits));
        }
        public String fingerprint(){return fingerprint;}
        public String geometryFingerprint(){return geometry;}
        public String executionFingerprint(){return execution;}
        public Map<String,Node> nodes(){return nodes;}
        public List<Face> faces(){return faces;}
        public List<BoundaryGap> boundaryGaps(){return gaps;}
        public List<String> exactHeightOrder(){return order;}
        int rationalBits(){return bits;}
        public ExactRational areaM2(){return area;}
        public ExactRational retainedM3(){return retained;}
        public ExactRational inheritedLedgerM3(){return ledger;}
        public ExactRational inheritedReductionResidualM3(){return residual;}
        public boolean waterAllocated(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean globalStockSpent(){return false;}
        public boolean publicationAuthorized(){return false;}
        /** Whole-mesh hypothetical storage, NOT a claim that disconnected basins
         * equilibrate, or that an unsupported exterior can retain this head. */
        public StorageOutcome storageAt(ExactRational head,long maximumWork) {
            Objects.requireNonNull(head);if(maximumWork<1)throw new IllegalArgumentException("Positive work required");
            PlanningCancellation.checkpoint();var work=new Work(maximumWork);
            try {
                Q level=admit(head,bits,work),volume=ZERO;var a=new Arithmetic(bits,work::add,true,false,true);
                for(var patch:patches){work.add(1);volume=a.add(volume,aboveContact(patch.roof,level,a));}
                work.add(1);PlanningCancellation.checkpoint();
                return new StorageOutcome(Optional.of(new Storage(fingerprint,head,exact(volume))),"NONE",work.used);
            }catch(Refusal refusal){return new StorageOutcome(Optional.empty(),refusal.reason,work.used);}
        }
        public SparseExactHydraulicTopology.Outcome prepareTopology(SparseExactHydraulicTopology.Limits limits) {
            return SparseExactHydraulicTopology.compile(fingerprint,nodes,faces,bits,limits);
        }
        public SparseExactRoofStorageProfile.Outcome prepareStorageProfile(long maximumWork) {
            return SparseExactRoofStorageProfile.compile(fingerprint,nodes,faces,bits,maximumWork);
        }
    }
    private static Q admit(ExactRational value,int bits,Work work) {
        work.add(1L+(value.numerator().bitLength()+(long)value.denominator().bitLength())/64);
        if(value.numerator().bitLength()>bits||value.denominator().bitLength()>bits)throw new Refusal("RATIONAL_BITS_EXHAUSTED");
        return q(value);
    }
    private static Q q(ExactRational r){return new Q(r.numerator(),r.denominator());}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
