package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.*;
import static com.geolab.worldgen.natural.SparseSedimentSlabIntegrator.*;

/** Exact accounting of the EXISTING binary areal law over its whole supplied
 * support. Signed conversion/support residuals are not stock or native credit. */
public final class SparseSedimentStockProjection {
    public static final String MODEL="stock-to-original-pl-support-account-v1";
    private SparseSedimentStockProjection() { }
    public record Limits(int maximumTriangles,int maximumNodes,int maximumLayers,int maximumEntries,int maximumRationalBits,long maximumWork) {
        public Limits {
            if(maximumTriangles<1||maximumNodes<1||maximumLayers<1||maximumEntries<1
                    ||maximumRationalBits<128||maximumRationalBits>16384||maximumWork<1)
                throw new IllegalArgumentException("Bounded exact stock projection required");
        }
    }
    public record Balance(ExactRational stock,ExactRational projected,ExactRational arealConversionResidual,
                          ExactRational geometricSupportResidual,ExactRational totalResidual) { }
    public record NodeArea(String nodeId,ExactRational declaredM2,ExactRational basisIntegralM2,ExactRational residualM2) { }
    public record NodeSource(String nodeId,SparseSpatialSedimentStratigraphy.Event event,String sourceId,
                             GeologicalMaterial sourceRock,Balance solidM3,Balance massKg) { }
    public record Source(SparseSpatialSedimentStratigraphy.Event event,String sourceId,GeologicalMaterial sourceRock,
                         Balance solidM3,Balance massKg) { }
    public static final class Projection {
        private final String spatial,stock,fingerprint;
        private final List<NodeArea> areas;
        private final List<NodeSource> nodes;
        private final List<Source> sources;
        private final Balance solid,mass;
        private final boolean exactNodes,exactSources;
        private Projection(String spatial,String stock,List<NodeArea> areas,List<NodeSource> nodes,List<Source> sources,Balance solid,Balance mass) {
            this.spatial=spatial;this.stock=stock;this.areas=List.copyOf(areas);this.nodes=List.copyOf(nodes);this.sources=List.copyOf(sources);
            this.solid=solid;this.mass=mass;
            exactNodes=nodes.stream().allMatch(n->n.solidM3.totalResidual.isZero()&&n.massKg.totalResidual.isZero());
            exactSources=sources.stream().allMatch(s->s.solidM3.totalResidual.isZero()&&s.massKg.totalResidual.isZero());
            fingerprint=NaturalDigests.digest(MODEL,spatial,stock);
        }
        public String model(){return MODEL;}
        public String spatialProgramFingerprint(){return spatial;}
        public String stockProgramFingerprint(){return stock;}
        public String fingerprint(){return fingerprint;}
        public List<NodeArea> nodeAreas(){return areas;}
        public List<NodeSource> nodeSources(){return nodes;}
        public List<Source> sources(){return sources;}
        public Balance solidM3(){return solid;}
        public Balance massKg(){return mass;}
        public boolean exactNodeStocksPreserved(){return exactNodes;}
        public boolean exactEventSourceStocksPreserved(){return exactSources;}
        public boolean globalStockSpent(){return false;}
        public boolean naturalPhysicalClosureProved(){return false;}
        public boolean nativeRepresentationResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record Outcome(Optional<Projection> projection,String reason,long workConsumed) {
        public Projection requireComplete(){return projection.orElseThrow(()->new IllegalStateException("UNKNOWN source stock projection: "+reason));}
    }
    /** A local conservation prerequisite only: no global ownership, spending,
     * geometry/porosity closure, integer allocation or publication authority. */
    public static final class ConservedProjection {
        private final Projection projection;
        private ConservedProjection(Projection projection){this.projection=projection;}
        public Projection projection(){return projection;}
        public boolean globalStockSpent(){return false;}
        public boolean nativeRepresentationResolved(){return false;}
        public boolean publicationAuthorized(){return false;}
    }
    public record ConservationOutcome(Optional<ConservedProjection> conserved,String reason,long workConsumed) {
        public ConservedProjection requireComplete(){return conserved.orElseThrow(()->new IllegalStateException("UNRESOLVED stock conservation: "+reason));}
    }
    static ConservationOutcome conserve(Outcome audit,Limits limits) {
        if(audit.projection().isEmpty())return new ConservationOutcome(Optional.empty(),audit.reason(),audit.workConsumed());
        var work=new Work(limits.maximumWork());work.used=audit.workConsumed();
        try {
            work.add(1);var p=audit.requireComplete();
            if(!p.exactNodeStocksPreserved()||!p.exactEventSourceStocksPreserved())
                throw new Halt("NONCONSERVATIVE_STOCK_PROJECTION");
            PlanningCancellation.checkpoint();
            return new ConservationOutcome(Optional.of(new ConservedProjection(p)),"NONE",work.used);
        }catch(Halt failure){return new ConservationOutcome(Optional.empty(),failure.reason,work.used);}
    }
    private static final class Halt extends RuntimeException {final String reason;Halt(String reason){this.reason=reason;}}
    private static final class Work {
        final long maximum;long used;Work(long maximum){this.maximum=maximum;}
        void add(long n){PlanningCancellation.checkpoint();if(n<0||n>maximum-used)throw new Halt("WORK_EXHAUSTED");used+=n;}
    }
    private record EventKey(String epoch,int step,SparseLandscapeEvolution.TransferKind kind) { }
    private record Key(int event,String source) implements Comparable<Key> {
        public int compareTo(Key k){int c=Integer.compare(event,k.event);return c==0?source.compareTo(k.source):c;}
    }
    private static final class Amount {
        Q stock=ZERO,projected=ZERO,conversion=ZERO,support=ZERO,residual=ZERO;
        void add(Balance b,Arithmetic a){stock=a.add(stock,q(b.stock));projected=a.add(projected,q(b.projected));
            conversion=a.add(conversion,q(b.arealConversionResidual));support=a.add(support,q(b.geometricSupportResidual));residual=a.add(residual,q(b.totalResidual));}
        Balance freeze(Arithmetic a){return balance(stock,projected,conversion,support,residual,a);}
    }
    private static final class SourceSum {
        final SparseSpatialSedimentStratigraphy.Event event;final String id;final GeologicalMaterial rock;
        final Amount solid=new Amount(),mass=new Amount();
        SourceSum(SparseSpatialSedimentStratigraphy.Event event,String id,GeologicalMaterial rock){this.event=event;this.id=id;this.rock=rock;}
    }
    static Outcome compile(SparseSpatialSedimentStratigraphy.Program program,SparseHistoryReconstruction.FrozenField field,
            Map<String,SparseSpatialSedimentStratigraphy.NodeColumn> columns,SparseSedimentStratigraphy.StockProgram stock,Limits limits) {
        Objects.requireNonNull(stock);Objects.requireNonNull(limits);PlanningCancellation.checkpoint();
        var work=new Work(limits.maximumWork());
        try {
            if(!program.executor().equals(SparseSpatialSedimentStratigraphy.STOCK_EXECUTOR)||!program.sourceTraceFingerprint().equals(stock.fingerprint()))
                throw new Halt("FOREIGN_STOCK_TRACE");
            if(columns.size()>limits.maximumNodes||columns.size()!=stock.columns().size())throw new Halt("NODE_LIMIT_OR_MISMATCH");
            var a=new Arithmetic(limits.maximumRationalBits,work::add,true,false,true);
            var weights=basisAreas(field,columns.keySet(),limits,work::add,a);
            var areas=new ArrayList<NodeArea>();var nodeSources=new ArrayList<NodeSource>();var sums=new TreeMap<Key,SourceSum>();
            var allSolid=new Amount();var allMass=new Amount();int layerCount=0,entryCount=0;
            for(var entry:columns.entrySet()) {
                work.add(1);var id=entry.getKey();var column=entry.getValue();var original=stock.columns().get(id);
                if(original==null||!id.equals(original.nodeId())||Double.doubleToLongBits(column.area())!=Double.doubleToLongBits(original.areaSquareMetres())
                        ||Double.doubleToLongBits(column.bedrockY())!=Double.doubleToLongBits(original.bedrockY()))throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                Q declared=a.of(column.area()),basis=weights.getOrDefault(id,ZERO),areaResidual=a.sub(basis,declared);
                if(declared.signum()<=0)throw new Halt("SOURCE_GEOMETRY_MISMATCH");
                areas.add(new NodeArea(id,exact(declared),exact(basis),exact(areaResidual)));
                if(column.layers().size()!=original.layers().size())throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                for(int i=0;i<column.layers().size();i++) {
                    work.add(1);if(++layerCount>limits.maximumLayers)throw new Halt("LAYER_LIMIT");
                    var layer=column.layers().get(i);var old=original.layers().get(i);var arrival=old.arrival();var event=layer.event();
                    if(!new EventKey(event.epoch(),event.step(),event.kind()).equals(new EventKey(arrival.epoch(),arrival.step(),arrival.kind()))
                            ||layer.sources().size()!=old.components().size())throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                    var originals=new TreeMap<String,SparseSedimentStratigraphy.Component>();
                    for(var value:old.components()) {
                        work.add(1);if(++entryCount>limits.maximumEntries)throw new Halt("SOURCE_ENTRY_LIMIT");
                        if(originals.putIfAbsent(value.id(),value)!=null)throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                    }
                    for(var value:layer.sources()) {
                        work.add(1);var before=originals.remove(value.id());
                        if(before==null||!before.sourceRock().equals(value.sourceRock())
                                ||Double.doubleToLongBits(before.solidM3()/column.area())!=Double.doubleToLongBits(value.solidMetres())
                                ||Double.doubleToLongBits(before.massKg()/column.area())!=Double.doubleToLongBits(value.massKgPerSquareMetre()))
                            throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                        var solid=measure(a.of(before.solidM3()),a.of(value.solidMetres()),declared,basis,a);
                        var mass=measure(a.of(before.massKg()),a.of(value.massKgPerSquareMetre()),declared,basis,a);
                        var node=new NodeSource(id,event,value.id(),value.sourceRock(),solid,mass);nodeSources.add(node);
                        var key=new Key(event.firstAcceptedTransfer(),value.id());var sum=sums.get(key);
                        if(sum==null){sum=new SourceSum(event,value.id(),value.sourceRock());sums.put(key,sum);}
                        else if(!sum.event.equals(event)||!sum.rock.equals(value.sourceRock()))throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                        sum.solid.add(solid,a);sum.mass.add(mass,a);allSolid.add(solid,a);allMass.add(mass,a);
                    }
                    if(!originals.isEmpty())throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
                }
            }
            var sources=new ArrayList<Source>();for(var sum:sums.values()) {
                work.add(1);sources.add(new Source(sum.event,sum.id,sum.rock,sum.solid.freeze(a),sum.mass.freeze(a)));
            }
            var solid=allSolid.freeze(a);var mass=allMass.freeze(a);
            work.add(1L+areas.size()+nodeSources.size()+sources.size());PlanningCancellation.checkpoint();
            return new Outcome(Optional.of(new Projection(program.fingerprint(),stock.fingerprint(),areas,nodeSources,sources,solid,mass)),"NONE",work.used);
        }catch(Halt failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
        catch(Refusal failure){return new Outcome(Optional.empty(),failure.reason,work.used);}
    }
    static Map<String,Q> basisAreas(SparseHistoryReconstruction.FrozenField field,Set<String> nodes,Limits limits,
            java.util.function.LongConsumer work,Arithmetic a) {
        var triangles=field.originalSupportTriangles(work,n->{if(n>limits.maximumTriangles)throw new Refusal("TRIANGLE_LIMIT");});
        var weights=new TreeMap<String,Q>();var seenTriangles=new HashSet<String>();
        var supportNodes=new TreeMap<String,SparseHistoryReconstruction.OriginalNode>();
        for(var t:triangles) {
            work.accept(1);if(!seenTriangles.add(t.id())||t.nodes().size()!=3)throw new Refusal("SOURCE_GEOMETRY_MISMATCH");
            var v=t.nodes();var p=v.get(0);var r=v.get(1);var s=v.get(2);
            Q cross=a.sub(a.mul(a.sub(a.of(r.x()),a.of(p.x())),a.sub(a.of(s.z()),a.of(p.z()))),
                    a.mul(a.sub(a.of(r.z()),a.of(p.z())),a.sub(a.of(s.x()),a.of(p.x()))));
            if(cross.signum()<=0)throw new Refusal("SOURCE_GEOMETRY_MISMATCH");
            Q weight=a.div(cross,a.of(6));
            for(var node:v) {
                work.accept(1);if(!nodes.contains(node.id()))throw new Refusal("SOURCE_GEOMETRY_MISMATCH");
                var previous=supportNodes.putIfAbsent(node.id(),node);
                if(previous!=null&&!previous.equals(node))throw new Refusal("SOURCE_GEOMETRY_MISMATCH");
                weights.put(node.id(),a.add(weights.getOrDefault(node.id(),ZERO),weight));
            }
        }
        return weights;
    }
    private static Balance measure(Q stock,Q areal,Q declared,Q basis,Arithmetic a) {
        if(stock.signum()<0||areal.signum()<0)throw new Halt("SOURCE_STOCK_IDENTITY_MISMATCH");
        Q projected=a.mul(areal,basis),conversion=a.sub(a.mul(areal,declared),stock),support=a.mul(areal,a.sub(basis,declared));
        return balance(stock,projected,conversion,support,a.sub(projected,stock),a);
    }
    private static Balance balance(Q stock,Q projected,Q conversion,Q support,Q residual,Arithmetic a) {
        if(!a.sub(projected,stock).equals(residual)||!a.add(conversion,support).equals(residual))throw new Halt("SOURCE_PROJECTION_BALANCE_MISMATCH");
        return new Balance(exact(stock),exact(projected),exact(conversion),exact(support),exact(residual));
    }
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static ExactRational exact(Q value){return new ExactRational(value.n(),value.d());}
}
