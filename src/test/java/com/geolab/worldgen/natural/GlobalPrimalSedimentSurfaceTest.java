package com.geolab.worldgen.natural;

import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.math.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;
import static com.geolab.worldgen.natural.GlobalPrimalSedimentSurface.*;

/** Independent exact full-star and uniform-slab oracles; actual evolving,
 * mixed-density sources also exercise partial source integrals. No engine
 * stand-ins, generated meshes or synthetic source approvals. */
public final class GlobalPrimalSedimentSurfaceTest {
    private static int checks;
    private static final Limits LIMITS = new Limits(1000, 100000, 8192, 50_000_000);
    private static final QueryLimits QUERY = new QueryLimits(100000,8192,50_000_000,1e-8,1e-4,16,256);
    private static final GlobalPrimalNaturalHistory.Limits HISTORY = new GlobalPrimalNaturalHistory.Limits(30000,800000,180000,100_000_000,30000,120000);
    private static final GlobalPrimalSourceTrace.Limits TRACE = new GlobalPrimalSourceTrace.Limits(1000000,8192);
    private static NodeKey key(long x,long z,NodeKind kind) { return new NodeKey(x,z,kind); }
    private static List<NodeKey> support(List<Square> squares) {
        var result = new TreeSet<NodeKey>();
        for(var s:squares) {
            result.add(key(s.x(),s.z(),NodeKind.CENTRE));
            for(long x=s.x();x<=s.x()+1;x++)for(long z=s.z();z<=s.z()+1;z++)result.add(key(x,z,NodeKind.CORNER));
        }
        return List.copyOf(result);
    }
    private static GlobalPrimalNaturalHistory fixture(int spacing, boolean uniform, boolean known) {
        var source = new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint() {return "exact-source-slab-fixture/"+spacing+"/"+uniform+"/"+known;}
            public String hostFingerprint() {return "explicit-flat-geological-host";}
            public NaturalSparseParentPlan.NodeData node(NodeKey n) {
                double h=uniform?.75:n.x()==0&&n.z()==0?(n.kind()==NodeKind.CENTRE?1.3:.7):0;
                return new NaturalSparseParentPlan.NodeData(100,h,.25,0,0,new SparseLandscapeEvolution.Parameters(0,0,0,0));
            }
            public List<GlobalPrimalNaturalHistory.SourcePacket> initialSedimentSources(NodeKey n,double solid,java.util.function.LongConsumer work) {
                work.accept(2);
                return List.of(new GlobalPrimalNaturalHistory.SourcePacket("a/"+n.id(),"density-2000",solid/3,solid*.25,
                                known?OptionalDouble.of(solid*.25*2000):OptionalDouble.empty()),
                        new GlobalPrimalNaturalHistory.SourcePacket("b/"+n.id(),"density-4000",solid,solid*.75,
                                known?OptionalDouble.of(solid*.75*4000):OptionalDouble.empty()));
            }
        };
        var recipe = new GlobalPrimalNaturalHistory.Recipe("inert-exact-source-control",spacing,
                List.of(new GlobalPrimalNaturalHistory.Epoch("no-transport",.25,0,false,false)),.25,0,0,.25,.25,10,.2,1e-9);
        return new GlobalPrimalNaturalHistory(new NaturalSparseParentPlan.Identity(17,"spatial-source-test","explicit-fixture",source.hostFingerprint(),1),source,recipe);
    }
    public static void main(String[] args) throws Exception {
        var stars = List.of(new Square(-1,-1),new Square(-1,0),new Square(0,-1),new Square(0,0));
        var engine=fixture(8,false,true); var history=engine.evaluateWithSources(support(stars),HISTORY,TRACE);
        var compiled=compile(history,engine.recipe(),stars,LIMITS); var program=compiled.requireComplete();
        var whole=new Window(-8,-8,8,8,0,200);
        var observation=program.observe(whole,QUERY).requireComplete();
        var expected=new TreeMap<GlobalPrimalSourceTrace.Origin,Pair>();
        for(var stock:history.sourceTrace().orElseThrow().finalStocks().values())for(var share:stock.shares())
            expected.merge(share.origin(),new Pair(q(share.solidM3()),q(share.massKg().orElseThrow())),Pair::add);
        check(expected.size()==4,"Corner and centre independent two-source inventories required");
        compareExact(observation,expected);
        check(program.nodeGeometry().values().stream().anyMatch(n->!n.stockRoofMinusExecutedRoofMetres().isZero()),
                "Exact full-star reconstruction concealed floating routing roof residual");
        check(!program.publicationAuthorized()&&!program.waterSurfaceAuthorized()&&!observation.publicationAuthorized(),
                "Source interpolation became hydraulic or world authority");
        var order=new ArrayList<>(stars); Collections.reverse(order);
        check(compile(history,engine.recipe(),order,LIMITS).requireComplete().fingerprint().equals(program.fingerprint()),"Support order changed identity");
        refused(compile(engine.evaluate(support(stars),HISTORY),engine.recipe(),stars,LIMITS),"COMPLETE_NATURAL_SOURCE_HISTORY_REQUIRED");
        refused(compile(history,fixture(6,false,true).recipe(),stars,LIMITS),"FOREIGN_HISTORY_RECIPE");
        refused(compile(history,engine.recipe(),List.of(new Square(20,20)),LIMITS),"MISSING_ORIGINAL_TRIANGLE_SUPPORT");
        refused(compile(history,engine.recipe(),stars,new Limits(15,100000,8192,50_000_000)),"TRIANGLE_ALLOWANCE");
        refused(compile(history,engine.recipe(),stars,new Limits(1000,1,8192,50_000_000)),"SOURCE_ENTRY_LIMIT");
        refused(compile(history,engine.recipe(),stars,new Limits(1000,100000,8192,compiled.workConsumed()-1)),"WORK_EXHAUSTED");
        check(compile(history,engine.recipe(),stars,new Limits(1000,100000,8192,compiled.workConsumed())).requireComplete().fingerprint().equals(program.fingerprint()),"Compile exact budget failed");
        refused(program.observe(new Window(-9,-8,8,8,0,200),QUERY),"OUTSIDE_SPATIAL_SUPPORT");
        refused(program.observe(new Window(-8,-8,Math.nextUp(8.0),8,0,200),QUERY),"OUTSIDE_SPATIAL_SUPPORT");
        refused(program.observe(new Window(Math.nextDown(-8.0),-8,8,8,0,200),QUERY),"OUTSIDE_SPATIAL_SUPPORT");
        var query=program.observe(whole,QUERY);
        refused(program.observe(whole,new QueryLimits(100000,8192,query.workConsumed()-1,1e-8,1e-4,16,256)),"WORK_EXHAUSTED");
        check(program.observe(whole,new QueryLimits(100000,8192,query.workConsumed(),1e-8,1e-4,16,256)).requireComplete().equals(observation),"Exact query budget changed result");
        uniformSlab(); evolvingSources(); unknownMass();
        var count=new AtomicInteger(); boolean cancelled=false;
        try {PlanningCancellation.run(()->count.incrementAndGet()>100,()->program.observe(whole,QUERY));}
        catch(PlanningCancellation.Cancelled expectedCancellation){cancelled=true;}
        check(cancelled&&program.observe(whole,QUERY).requireComplete().equals(observation),"Cancelled observer altered immutable source owner");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->program.observe(whole,QUERY).requireComplete());
            var b=pool.submit(()->program.observe(whole,QUERY).requireComplete());
            check(a.get().equals(observation)&&b.get().equals(observation),"Concurrent observations share mutable arithmetic");
        }
        System.out.println("GLOBAL_PRIMAL_SEDIMENT_SURFACE_OK checks="+checks+" exact_full_star=true partial_volume=true actual_evolving_sources=true mass_unknown_preserved=true water=false native=false publication=false");
    }
    private static void uniformSlab() {
        var squares=List.of(new Square(0,0)); var engine=fixture(6,true,true);
        var history=engine.evaluateWithSources(support(squares),HISTORY,TRACE);
        var program=compile(history,engine.recipe(),squares,LIMITS).requireComplete();
        // Independent box arithmetic: 3x2 footprint, one quarter metre of a
        // .75m layer at .25 porosity. Source fractions .25/.75, real densities.
        var partial=program.observe(new Window(1,2,4,4,100.125,100.375),QUERY).requireComplete();
        check(q(partial.bulkM3()).equals(of(1.5)),"Analytic partial-box bulk volume differs");
        Q solid=ZERO,mass=ZERO;
        for(var source:partial.sources()) {
            check(source.solidM3().lower().equals(source.solidM3().upper()),"Uniform analytic integral unnecessarily widened");
            check(source.massKg().orElseThrow().lower().equals(source.massKg().orElseThrow().upper()),"Uniform analytic mass integral widened");
            solid=solid.add(q(source.solidM3().lower()));mass=mass.add(q(source.massKg().orElseThrow().lower()));
        }
        check(solid.equals(of(1.125))&&mass.equals(of(3937.5)),"Independent uniform two-density source oracle differs");
        check(program.observe(new Window(0,0,6,6,200,201),QUERY).requireComplete().bulkM3().isZero(),"Above-roof window manufactured stock");
    }
    private static void evolvingSources() {
        var engine=GlobalPrimalSourceTraceTest.engine(GlobalPrimalSourceTraceTest.source(true,false));
        var squares=List.of(new Square(0,0));var history=engine.evaluateWithSources(support(squares),HISTORY,TRACE);
        var program=compile(history,engine.recipe(),squares,LIMITS).requireComplete();
        var full=program.observe(new Window(0,0,8,8,0,200),QUERY).requireComplete();
        var expected=new TreeMap<GlobalPrimalSourceTrace.Origin,Pair>();
        for(var entry:history.sourceTrace().orElseThrow().finalStocks().entrySet()) {
            // One square owns a centre's full star and one quarter of each
            // corner's full star. This is not the engine's floating CV area.
            Q fraction=entry.getKey().kind()==NodeKind.CENTRE?ONE:new Q(BigInteger.ONE,BigInteger.valueOf(4));
            for(var share:entry.getValue().shares())expected.merge(share.origin(),new Pair(q(share.solidM3()).mul(fraction),
                    q(share.massKg().orElseThrow()).mul(fraction)),Pair::add);
        }
        compareExact(full,expected);
        check(history.executedRockWithdrawals().stream().anyMatch(w->w.solidCubicMetres()>0),"Evolving fixture has no actual rock input");
        var lower=program.observe(new Window(0,0,8,8,0,101),QUERY).requireComplete();
        var upper=program.observe(new Window(0,0,8,8,101,200),QUERY).requireComplete();
        check(!lower.sources().isEmpty()&&!upper.sources().isEmpty(),"Vertical split did not cut real evolving sediment");
        var bounds=new TreeMap<GlobalPrimalSourceTrace.Origin,Q[]>();
        for(var observation:List.of(lower,upper))for(var source:observation.sources()) {
            Q[] b=bounds.computeIfAbsent(source.origin(),k->new Q[]{ZERO,ZERO,ZERO,ZERO});
            b[0]=b[0].add(q(source.solidM3().lower()));b[1]=b[1].add(q(source.solidM3().upper()));
            b[2]=b[2].add(q(source.massKg().orElseThrow().lower()));b[3]=b[3].add(q(source.massKg().orElseThrow().upper()));
        }
        for(var entry:expected.entrySet()) {
            var b=bounds.get(entry.getKey());check(b!=null,"Partial windows lost a source");
            check(b[0].compareTo(entry.getValue().solid())<=0&&b[1].compareTo(entry.getValue().solid())>=0,"Partial source solid bounds do not enclose parent");
            check(b[2].compareTo(entry.getValue().mass())<=0&&b[3].compareTo(entry.getValue().mass())>=0,"Partial source mass bounds do not enclose parent");
        }
        var shared=key(0,0,NodeKind.CORNER);var smaller=engine.evaluateWithSources(List.of(shared),HISTORY,TRACE);
        check(smaller.sourceTrace().orElseThrow().finalStocks().get(shared).shares()
                .equals(history.sourceTrace().orElseThrow().finalStocks().get(shared).shares()),"Spatial account changed true external ancestry");
    }
    private static void unknownMass() {
        var squares=List.of(new Square(0,0)); var engine=fixture(6,true,false);
        var history=engine.evaluateWithSources(support(squares),HISTORY,TRACE);
        var observation=compile(history,engine.recipe(),squares,LIMITS).requireComplete()
                .observe(new Window(0,0,6,6,0,200),QUERY).requireComplete();
        check(!observation.sources().isEmpty()&&observation.sources().stream().allMatch(s->s.massKg().isEmpty()),"Unknown density was converted into zero mass");
    }
    private static void compareExact(Observation observation,Map<GlobalPrimalSourceTrace.Origin,Pair> expected) {
        check(observation.sources().size()==expected.size(),"Source cardinality differs from independent ledger");
        for(var source:observation.sources()) {
            var value=expected.get(source.origin());check(value!=null,"Invented source origin");
            check(q(source.solidM3().lower()).equals(value.solid())&&q(source.solidM3().upper()).equals(value.solid()),"Exact source full-star integral differs");
            check(q(source.massKg().orElseThrow().lower()).equals(value.mass())&&q(source.massKg().orElseThrow().upper()).equals(value.mass()),"Exact mass full-star integral differs");
        }
    }
    private record Pair(Q solid,Q mass){Pair add(Pair other){return new Pair(solid.add(other.solid),mass.add(other.mass));}}
    private record Q(BigInteger n,BigInteger d) implements Comparable<Q> {
        Q {var gcd=n.gcd(d);n=n.divide(gcd);d=d.divide(gcd);if(d.signum()<0){n=n.negate();d=d.negate();}}
        Q add(Q b){return new Q(n.multiply(b.d).add(b.n.multiply(d)),d.multiply(b.d));}
        Q mul(Q b){return new Q(n.multiply(b.n),d.multiply(b.d));}
        public int compareTo(Q b){return n.multiply(b.d).compareTo(b.n.multiply(d));}
    }
    private static final Q ZERO=new Q(BigInteger.ZERO,BigInteger.ONE),ONE=new Q(BigInteger.ONE,BigInteger.ONE);
    private static Q q(ExactRational value){return new Q(value.numerator(),value.denominator());}
    private static Q of(double value){var b=new BigDecimal(value);return b.scale()>=0?new Q(b.unscaledValue(),BigInteger.TEN.pow(b.scale())):
            new Q(b.unscaledValue().multiply(BigInteger.TEN.pow(-b.scale())),BigInteger.ONE);}
    private static void refused(Outcome<?> outcome,String reason){check(outcome.value().isEmpty()&&outcome.reason().equals(reason),"Refusal lost prefix isolation/reason: "+outcome.reason());}
    private static void check(boolean condition,String message){if(!condition)throw new AssertionError(message);checks++;}
}
