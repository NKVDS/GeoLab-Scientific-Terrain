package com.geolab.worldgen.natural;

import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeKind;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

/** Independently assembled triangles and materialized split evolution. No
 * prescribed exterior witness is supplied to the globally addressed executor. */
public final class GlobalPrimalNaturalHistoryTest {
    private static int checks;
    private static final int SPACING = 8;
    private static final double POROSITY = .2;
    private static final SparseLandscapeEvolution.Parameters PARAMETERS = new SparseLandscapeEvolution.Parameters(.02,.08,.003,0);
    private static final GlobalPrimalNaturalHistory.Limits LIMITS = new GlobalPrimalNaturalHistory.Limits(30_000,800_000,180_000,15_000_000,30_000,60_000);

    public static void main(String[] args) throws Exception {
        geometry(); cardinalRouting(); coupledHistory(); heterogeneousHistory(); porousConstitutive(); refusals(); sourceWork(); overflow();
        System.out.println("GLOBAL_PRIMAL_NATURAL_HISTORY_TEST_OK checks="+checks);
    }
    private static NodeKey corner(long x,long z) { return new NodeKey(x,z,NodeKind.CORNER); }
    private static NodeKey centre(long x,long z) { return new NodeKey(x,z,NodeKind.CENTRE); }
    private static GlobalPrimalNaturalHistory.Recipe recipe() {
        return new GlobalPrimalNaturalHistory.Recipe("primal-reference",SPACING,
                List.of(new GlobalPrimalNaturalHistory.Epoch("wet-evolution",2,1,true,true)),1,.02,.08,POROSITY,POROSITY,100,.2,1e-9);
    }
    private static GlobalPrimalNaturalHistory.Source bowl(long changedX,double extraRain) {
        return new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint() { return "primal-bowl/"+changedX+"/"+Double.toHexString(extraRain); }
            public String hostFingerprint() { return "primal-bowl-host"; }
            public int spacingMetres() { return SPACING; }
            public NaturalSparseParentPlan.NodeData node(NodeKey n) {
                double x=n.x()+(n.kind()==NodeKind.CENTRE?.5:0),z=n.z()+(n.kind()==NodeKind.CENTRE?.5:0);
                double r=x*x+z*z,rock=100+Math.min(25,r)+(r<25?.013*x+.007*z:0);
                double soil=r<=4?.15:0,rain=r<16?1:0;
                if(n.equals(corner(changedX,0)))rain+=extraRain;
                return new NaturalSparseParentPlan.NodeData(rock,soil,POROSITY,rain,.5,PARAMETERS);
            }
        };
    }
    private static GlobalPrimalNaturalHistory engine(GlobalPrimalNaturalHistory.Source source,GlobalPrimalNaturalHistory.Recipe recipe) {
        return new GlobalPrimalNaturalHistory(new NaturalSparseParentPlan.Identity(7,"primal-test","fixed",source.hostFingerprint(),1),source,recipe);
    }
    private static List<NodeKey> account() {
        var out=new ArrayList<NodeKey>();
        for(int x=-1;x<=1;x++)for(int z=-1;z<=1;z++) {out.add(corner(x,z));out.add(centre(x,z));}
        return out;
    }
    private static void geometry() {
        var mesh=new ReferenceMesh(3);
        for(NodeKey n:List.of(corner(0,0),centre(0,0),corner(-1,-2),centre(-1,-2))) {
            close(GlobalPrimalNaturalHistory.fullControlArea(n,SPACING),mesh.area.get(n),1e-13,"Independent triangle-third area");
            var diffuse=new TreeSet<NodeKey>();var route=new TreeSet<NodeKey>();
            for(var e:mesh.edges.entrySet())if(e.getKey().a.equals(n)||e.getKey().b.equals(n)) {
                NodeKey other=e.getKey().a.equals(n)?e.getKey().b:e.getKey().a;route.add(other);
                if(e.getValue().weight>0)diffuse.add(other);
                var face=GlobalPrimalNaturalHistory.FaceKey.between(n,other);
                close(GlobalPrimalNaturalHistory.routingDistance(face,SPACING),e.getValue().length,1e-14,"Independent primal edge length");
                close(GlobalPrimalNaturalHistory.cotangentWeight(face),e.getValue().weight,1e-14,"Independent cotangent weight");
            }
            equal(new TreeSet<>(GlobalPrimalNaturalHistory.diffusionNeighbours(n)),diffuse,"Diffusion stencil");
            equal(new TreeSet<>(GlobalPrimalNaturalHistory.routingNeighbours(n)),route,"Original primal routing stencil");
        }
        close(GlobalPrimalNaturalHistory.fullControlArea(corner(0,0),SPACING),2d*SPACING*SPACING/3,1e-13,"Full corner area");
        close(GlobalPrimalNaturalHistory.fullControlArea(centre(0,0),SPACING),(double)SPACING*SPACING/3,1e-13,"Full centre area");
        close(centre(-1,-1).xMetres(SPACING),-4,0,"Negative centre coordinate");
    }
    private static void cardinalRouting() {
        var p=new SparseLandscapeEvolution.Parameters(0,0,0,0);
        var source=new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "cardinal-proof";}
            public String hostFingerprint(){return "cardinal-host";}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){return new NaturalSparseParentPlan.NodeData(n.equals(corner(1,0))?90:n.kind()==NodeKind.CENTRE?99:100,
                    0,0,n.equals(corner(0,0))?1:0,.5,p);}
        };
        var recipe=new GlobalPrimalNaturalHistory.Recipe("cardinal-flow",SPACING,List.of(new GlobalPrimalNaturalHistory.Epoch("rain",1,1,false,false)),1,0,0,0,0,100,.2,1e-9);
        var result=engine(source,recipe).evaluate(List.of(corner(0,0)),LIMITS);complete(result);
        equal(result.history().getFirst().receiverFinal(),corner(1,0),"Cardinal primal edge excluded from steepest routing");
        var face=GlobalPrimalNaturalHistory.FaceKey.between(corner(0,0),corner(1,0));
        close(GlobalPrimalNaturalHistory.cotangentWeight(face),0,0,"Cardinal edge should have zero cotangent conductance");
        var water=result.transfers().stream().filter(t->t.face().equals(face)&&t.kind()==GlobalPrimalNaturalHistory.TransferKind.ROUTED_WATER).findFirst().orElseThrow();
        close(water.cubicMetres(),GlobalPrimalNaturalHistory.fullControlArea(corner(0,0),SPACING)*.5,1e-12,"Actual cardinal transfer");
        check(result.solidBalance().detachedBedrockCubicMetres()==0,"Inactive erosion executed");
    }
    private static void coupledHistory() throws Exception {
        var source=bowl(999,0);var engine=engine(source,recipe());var account=account();
        var full=engine.evaluate(account,LIMITS);complete(full);
        check(full.solidBalance().detachedBedrockCubicMetres()>0,"Positive incision absent");
        check(full.solidBalance().depositedCubicMetres()>0,"Funded deposition absent");
        check(full.transfers().stream().anyMatch(t->t.kind()==GlobalPrimalNaturalHistory.TransferKind.HILLSLOPE_SOLID),"Positive diffusion absent");
        check(full.transfers().stream().anyMatch(t->t.kind()==GlobalPrimalNaturalHistory.TransferKind.STREAM_SOLID),"Positive solid transport absent");
        check(full.waterBalance().importedCubicMetres()>0,"Actual outside-upstream rain missing");
        close(full.solidBalance().residualCubicMetres(),0,1e-8,"Whole-history solid balance");
        close(full.waterBalance().residualCubicMetres(),0,1e-8,"Whole-history water balance");
        independentReference(source,recipe(),full);
        var reverse=new ArrayList<>(account);Collections.reverse(reverse);reverse.add(account.getFirst());
        equal(engine.evaluate(reverse,LIMITS).fingerprint(),full.fingerprint(),"Request order/duplicates change history");
        var part=engine.evaluate(List.of(corner(0,0)),LIMITS);complete(part);
        equal(part.finalNodes().get(corner(0,0)),full.finalNodes().get(corner(0,0)),"Account rectangle changes shared state");
        var receipts=new TreeMap<String,GlobalPrimalNaturalHistory.FaceTransfer>();full.transfers().forEach(t->receipts.put(t.id(),t));
        for(var t:part.transfers())if(receipts.containsKey(t.id()))equal(t,receipts.get(t.id()),"Shared face receipt differs");
        var locals=new TreeMap<String,GlobalPrimalNaturalHistory.LocalStepReceipt>();full.localStepReceipts().forEach(t->check(locals.put(t.id(),t)==null,"Duplicate local receipt"));
        for(var t:part.localStepReceipts())equal(t,locals.get(t.id()),"Source step identity differs across account ownership");
        var executed=new TreeMap<String,GlobalPrimalNaturalHistory.RockWithdrawalReceipt>();
        full.executedRockWithdrawals().forEach(w->check(executed.put(w.fingerprint(),w)==null,"Duplicate executed dependency withdrawal"));
        for(var w:full.rockWithdrawals())equal(executed.get(w.fingerprint()),w,"Account incision missing from executed source catalog");
        check(full.executedRockWithdrawals().stream().anyMatch(w->!full.accountDomain().contains(w.node())&&w.geometricBulkCubicMetres()>0),"Real external positive source event was discarded");
        var changed=engine(bowl(3,4),recipe()).evaluate(account,LIMITS);complete(changed);
        check(changed.waterBalance().finalStoredCubicMetres()>full.waterBalance().finalStoredCubicMetres(),"Actual upstream perturbation has no response");
        var far=engine(bowl(999,2),recipe()).evaluate(account,LIMITS);complete(far);
        for(var n:account) {
            var a=full.finalNodes().get(n);var b=far.finalNodes().get(n);
            close(a.bedrockYMetres(),b.bedrockYMetres(),0,"Outside dependency perturbation changes rock");
            close(a.sedimentSolidCubicMetres(),b.sedimentSolidCubicMetres(),0,"Outside dependency perturbation changes sediment");
            close(a.storedWaterCubicMetres(),b.storedWaterCubicMetres(),0,"Outside dependency perturbation changes water");
        }
        var exactly=new GlobalPrimalNaturalHistory.Limits(LIMITS.maximumGlobalNodes(),LIMITS.maximumStageKeys(),LIMITS.maximumFaces(),full.work().logicalWork(),LIMITS.maximumStackDepth(),60_000);
        equal(engine.evaluate(account,exactly).fingerprint(),full.fingerprint(),"Exact logical budget does not complete same output");
        refused(engine.evaluate(account,new GlobalPrimalNaturalHistory.Limits(LIMITS.maximumGlobalNodes(),LIMITS.maximumStageKeys(),LIMITS.maximumFaces(),full.work().logicalWork()-1,LIMITS.maximumStackDepth(),60_000)));
        var counter=new AtomicInteger();boolean cancelled=false;
        try{PlanningCancellation.run(()->counter.incrementAndGet()>100,()->engine.evaluate(account,LIMITS));}catch(PlanningCancellation.Cancelled expected){cancelled=true;}
        check(cancelled,"Mid-evaluation cancellation swallowed");
        equal(engine.evaluate(account,LIMITS).fingerprint(),full.fingerprint(),"Cancelled request poisoned retry");
        try(var pool=Executors.newFixedThreadPool(2)) {
            var a=pool.submit(()->engine.evaluate(account,LIMITS));var b=pool.submit(()->engine.evaluate(reverse,LIMITS));
            equal(a.get().fingerprint(),full.fingerprint(),"Concurrent request A changed result");equal(b.get().fingerprint(),full.fingerprint(),"Concurrent request B changed result");
        }
        boolean immutable=false;try{full.finalNodes().clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"Mutable final owner");
        check(!full.publicationAuthorized()&&!full.geologicalSourceMassResolved()&&full.finiteDiscreteDependencyClosureProved(),"Scalar history overstated authority");
        check(full.rockWithdrawals().stream().filter(w->w.geometricBulkCubicMetres()>0).allMatch(w->w.massKg().isEmpty()),"Scalar rock invented a known mass");
        System.out.println("GLOBAL_PRIMAL_COUPLED_FIXTURE nodes="+full.work().globalNodes()+" keys="+full.work().stageKeys()+" work="+full.work().logicalWork()+" fingerprint="+full.fingerprint());
    }
    private static void refusals() {
        var model=engine(bowl(999,0),recipe());
        for(var limits:List.of(new GlobalPrimalNaturalHistory.Limits(1,800_000,180_000,15_000_000,30_000,60_000),
                new GlobalPrimalNaturalHistory.Limits(30_000,1,180_000,15_000_000,30_000,60_000),
                new GlobalPrimalNaturalHistory.Limits(30_000,800_000,1,15_000_000,30_000,60_000),
                new GlobalPrimalNaturalHistory.Limits(30_000,800_000,180_000,1,30_000,60_000),
                new GlobalPrimalNaturalHistory.Limits(30_000,800_000,180_000,15_000_000,1,60_000)))refused(model.evaluate(List.of(corner(0,0)),limits));
        refused(model.evaluate(List.of(corner(Long.MAX_VALUE,0)),LIMITS));
        var calls=new AtomicInteger();var moving=new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "moving/"+calls.get();}
            public String hostFingerprint(){return "moving-host";}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){calls.incrementAndGet();return bowl(999,0).node(n);}
        };
        var changed=engine(moving,recipe()).evaluate(List.of(corner(0,0)),LIMITS);refused(changed);
        equal(changed.reason(),GlobalPrimalNaturalHistory.UnknownReason.SOURCE_IDENTITY_CHANGED,"Source mutation not distinguished");
        var r=recipe();var low=new GlobalPrimalNaturalHistory.Recipe("qcap",r.spacingMetres(),r.epochs(),r.maximumStepYears(),r.maximumDiffusivity(),r.maximumStreamErodibility(),r.minimumPorosity(),r.maximumPorosity(),1e-12,r.cflFraction(),r.relativeBalanceTolerance());
        var limited=engine(bowl(999,0),low).evaluate(List.of(corner(0,0)),LIMITS);refused(limited);
        equal(limited.reason(),GlobalPrimalNaturalHistory.UnknownReason.APPLICABILITY_EXCEEDED,"Actual upstream Qcap bypassed");
        boolean unstable=false;try{new GlobalPrimalNaturalHistory.Recipe("unstable",8,List.of(new GlobalPrimalNaturalHistory.Epoch("e",1000,1,true,true)),1000,.02,.08,POROSITY,POROSITY,100,.2,1e-9);}catch(IllegalArgumentException expected){unstable=true;}
        check(unstable,"Full primal minimum area/distance did not constrain fixed clock");
    }
    private static void heterogeneousHistory() {
        var original=bowl(999,0);var source=new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "heterogeneous-primal-fields";}
            public String hostFingerprint(){return original.hostFingerprint();}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){var d=original.node(n);boolean odd=Math.floorMod(n.x()+n.z(),2)==1;
                return new NaturalSparseParentPlan.NodeData(d.bedrockYMetres(),d.sedimentBulkThicknessMetres(),odd?.3:.15,d.rainfallMetresPerYear(),odd?.4:.6,
                        new SparseLandscapeEvolution.Parameters(odd?.01:.02,odd?.04:.08,odd?.001:.003,0));}
        };
        var r=recipe();var selected=new GlobalPrimalNaturalHistory.Recipe("heterogeneous-primal",SPACING,r.epochs(),r.maximumStepYears(),.02,.08,.15,.3,100,.2,1e-9);
        var actual=engine(source,selected).evaluate(account(),LIMITS);complete(actual);independentReference(source,selected,actual);
    }
    private static GlobalPrimalNaturalHistory.Source porousSource(boolean reverse,boolean omit,boolean wrongGeometry) {
        var original=bowl(999,0);
        return new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "porous-two-source/"+omit+"/"+wrongGeometry;}
            public String hostFingerprint(){return original.hostFingerprint();}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){return original.node(n);}
            public String rockConstitutiveIdentity(){return "two-real-constitutive-packets-test-v1";}
            public GlobalPrimalNaturalHistory.RockWithdrawal rockWithdrawal(NodeKey n,double oldBed,double newBed,double area,java.util.function.LongConsumer work) {
                work.accept(3);if(omit)return new GlobalPrimalNaturalHistory.RockWithdrawal(List.of());
                double bulk=(oldBed-newBed)*area*(wrongGeometry?.5:1),a=.6*bulk,b=.4*bulk;
                var p=new GlobalPrimalNaturalHistory.SourcePacket("source-a/"+n.id(),"rock-a:p=.25:grain=2800",a,a*.75,java.util.OptionalDouble.of(a*.75*2800));
                var q=new GlobalPrimalNaturalHistory.SourcePacket("source-b/"+n.id(),"rock-b:p=.5:grain=2400",b,b*.5,java.util.OptionalDouble.of(b*.5*2400));
                return new GlobalPrimalNaturalHistory.RockWithdrawal(reverse?List.of(q,p):List.of(p,q));
            }
        };
    }
    private static void porousConstitutive() {
        var source=porousSource(false,false,false);var actual=engine(source,recipe()).evaluate(account(),LIMITS);complete(actual);
        independentReference(source,recipe(),actual,v->v*.65);
        double geometric=0,solid=0;
        for(var withdrawal:actual.rockWithdrawals()) {
            double bulk=withdrawal.geometricBulkCubicMetres();geometric+=bulk;solid+=withdrawal.solidCubicMetres();
            close(bulk,(withdrawal.oldBedrockYMetres()-withdrawal.newBedrockYMetres())*withdrawal.fullControlAreaSquareMetres(),0,"Receipt geometry changed");
            close(withdrawal.solidCubicMetres(),.65*bulk,1e-13,"Porous actual solid ignored");
            check(withdrawal.massKg().isPresent(),"Known constitutive mass discarded");
            close(withdrawal.massKg().orElseThrow(),(.6*.75*2800+.4*.5*2400)*bulk,1e-9,"Constitututive source mass wrong");
            if(bulk>0){equal(withdrawal.sources().size(),2,"Missing positive source packet");check(withdrawal.sources().getFirst().sourceId().startsWith("source-a/"),"Packet order not canonical");}
        }
        check(geometric>solid&&solid>0,"Porous constitutive fixture has no positive geometry-solid distinction");
        close(actual.solidBalance().detachedBedrockCubicMetres(),solid,1e-10,"Solid ledger credited geometric rock bulk");
        var reversed=engine(porousSource(true,false,false),recipe()).evaluate(account(),LIMITS);complete(reversed);
        equal(reversed.fingerprint(),actual.fingerprint(),"Constitutive packet order changes executed identity");
        refused(engine(porousSource(false,true,false),recipe()).evaluate(account(),LIMITS));
        refused(engine(porousSource(false,false,true),recipe()).evaluate(account(),LIMITS));
        boolean bad=false;try{new GlobalPrimalNaturalHistory.SourcePacket("s","m",1,2,java.util.OptionalDouble.of(1));}catch(IllegalArgumentException expected){bad=true;}check(bad,"Packet solid exceeds bulk");
        bad=false;try{new GlobalPrimalNaturalHistory.SourcePacket("s","m",1,.5,java.util.OptionalDouble.of(Double.NaN));}catch(IllegalArgumentException expected){bad=true;}check(bad,"Packet nonfinite mass allowed");
        boolean immutable=false;try{actual.rockWithdrawals().clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable,"Mutable withdrawal receipt view");
    }
    private static void sourceWork() {
        var calls=new AtomicInteger();var original=bowl(999,0);
        var source=new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "metered-primal-source";}
            public String hostFingerprint(){return original.hostFingerprint();}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){throw new AssertionError("Metered source invoked unmetered lookup");}
            public NaturalSparseParentPlan.NodeData node(NodeKey n,java.util.function.LongConsumer consume){consume.accept(10_000_000);calls.incrementAndGet();return original.node(n);}
        };
        var tiny=new GlobalPrimalNaturalHistory.Limits(100,1000,1000,1000,100,60_000);
        var refused=engine(source,recipe()).evaluate(List.of(corner(0,0)),tiny);refused(refused);
        equal(calls.get(),0,"Source operation ran after its charge refused");
        check(refused.work().logicalWork()<=tiny.maximumLogicalWork(),"Source overspent allowance");
        var poison=new java.util.AbstractCollection<NodeKey>() {
            public int size(){return 1000;}
            public java.util.Iterator<NodeKey> iterator(){throw new AssertionError("Oversized account was iterated");}
        };
        refused(engine(original,recipe()).evaluate(poison,tiny));
        var missing=new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "missing-primal-source";}
            public String hostFingerprint(){return "missing-primal-host";}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){return null;}
        };
        refused(engine(missing,recipe()).evaluate(List.of(corner(0,0)),LIMITS));
    }
    private static void overflow() {
        var source=new GlobalPrimalNaturalHistory.Source() {
            public String fingerprint(){return "primal-empty-donor-overflow";}
            public String hostFingerprint(){return "primal-empty-donor-host";}
            public NaturalSparseParentPlan.NodeData node(NodeKey n){return new NaturalSparseParentPlan.NodeData(n.equals(corner(0,0))?3000:1000,0,0,0,0,
                    new SparseLandscapeEvolution.Parameters(1e305,0,0,0));}
        };
        var r=new GlobalPrimalNaturalHistory.Recipe("empty-donor-overflow",512,List.of(new GlobalPrimalNaturalHistory.Epoch("e",1e-302,0,true,false)),1e-302,1e305,0,0,0,1,.2,1e-9);
        var result=engine(source,r).evaluate(List.of(corner(0,0)),LIMITS);refused(result);
        equal(result.reason(),GlobalPrimalNaturalHistory.UnknownReason.NONFINITE_OR_UNBALANCED,"Empty donor concealed nonfinite raw face operand");
    }

    private record Edge(NodeKey a,NodeKey b) implements Comparable<Edge> {
        static Edge of(NodeKey a,NodeKey b){return a.compareTo(b)<0?new Edge(a,b):new Edge(b,a);}
        public int compareTo(Edge o){int c=a.compareTo(o.a);return c==0?b.compareTo(o.b):c;}
    }
    private record EdgeData(double length,double weight) {}
    private static final class ReferenceMesh {
        final Map<NodeKey,Double> area=new TreeMap<>();final Map<Edge,EdgeData> edges=new TreeMap<>();
        final Map<NodeKey,TreeSet<NodeKey>> adjacent=new TreeMap<>();
        ReferenceMesh(int radius) {
            for(int x=-radius;x<radius;x++)for(int z=-radius;z<radius;z++) {
                var a=corner(x,z);var b=corner(x+1,z);var c=corner(x+1,z+1);var d=corner(x,z+1);var m=centre(x,z);
                triangle(a,b,m);triangle(b,c,m);triangle(c,d,m);triangle(d,a,m);
            }
            for(var e:edges.keySet()){adjacent.computeIfAbsent(e.a,k->new TreeSet<>()).add(e.b);adjacent.computeIfAbsent(e.b,k->new TreeSet<>()).add(e.a);}
        }
        void triangle(NodeKey a,NodeKey b,NodeKey c) {
            double ax=a.xMetres(SPACING),az=a.zMetres(SPACING),bx=b.xMetres(SPACING),bz=b.zMetres(SPACING),cx=c.xMetres(SPACING),cz=c.zMetres(SPACING);
            double determinant=(bx-ax)*(cz-az)-(bz-az)*(cx-ax);
            for(var n:List.of(a,b,c))area.merge(n,Math.abs(determinant)/6,Double::sum);
            edge(a,b,c);edge(b,c,a);edge(c,a,b);
        }
        void edge(NodeKey a,NodeKey b,NodeKey opposite) {
            double ax=a.xMetres(SPACING)-opposite.xMetres(SPACING),az=a.zMetres(SPACING)-opposite.zMetres(SPACING);
            double bx=b.xMetres(SPACING)-opposite.xMetres(SPACING),bz=b.zMetres(SPACING)-opposite.zMetres(SPACING);
            double weight=.5*(ax*bx+az*bz)/Math.abs(ax*bz-az*bx),length=Math.hypot(a.xMetres(SPACING)-b.xMetres(SPACING),a.zMetres(SPACING)-b.zMetres(SPACING));
            Edge e=Edge.of(a,b);edges.merge(e,new EdgeData(length,weight),(u,v)->new EdgeData(u.length,u.weight+v.weight));
        }
    }
    private static void independentReference(GlobalPrimalNaturalHistory.Source source,GlobalPrimalNaturalHistory.Recipe recipe,GlobalPrimalNaturalHistory.Result actual) {
        independentReference(source,recipe,actual,v->v);
    }
    private static void independentReference(GlobalPrimalNaturalHistory.Source source,GlobalPrimalNaturalHistory.Recipe recipe,GlobalPrimalNaturalHistory.Result actual,
            java.util.function.DoubleUnaryOperator withdrawnSolid) {
        var mesh=new ReferenceMesh(12);var nodes=new ArrayList<>(mesh.area.keySet());
        var input=new TreeMap<NodeKey,NaturalSparseParentPlan.NodeData>();var rock=new TreeMap<NodeKey,Double>();var sediment=new TreeMap<NodeKey,Double>();var water=new TreeMap<NodeKey,Double>();
        for(var n:nodes){var d=source.node(n);input.put(n,d);rock.put(n,d.bedrockYMetres());sediment.put(n,d.sedimentBulkThicknessMetres()*mesh.area.get(n)*(1-d.porosity()));water.put(n,source.initialStoredWaterCubicMetres(n));}
        var expected=new TreeMap<String,Double>();var actualHistory=new TreeMap<String,GlobalPrimalNaturalHistory.NodeStep>();for(var h:actual.history())actualHistory.put(h.step().index()+"/"+h.key().id(),h);
        for(var step:recipe.steps()) {
            var raw=new TreeMap<Edge,Double>();var outgoing=new TreeMap<NodeKey,Double>();
            for(var n:nodes){double total=0;for(var other:mesh.adjacent.get(n)) {
                double drop=height(n,rock,sediment,input,mesh)-height(other,rock,sediment,input,mesh),d=harmonic(input.get(n).parameters().diffusivitySquareMetresPerYear(),input.get(other).parameters().diffusivitySquareMetresPerYear());
                if(drop>0)total+=d*mesh.edges.get(Edge.of(n,other)).weight*drop*step.durationYears()*(1-input.get(n).porosity());
            }outgoing.put(n,total);}
            for(var e:mesh.edges.entrySet())if(e.getValue().weight>0){var k=e.getKey();double drop=height(k.a,rock,sediment,input,mesh)-height(k.b,rock,sediment,input,mesh);var donor=drop>=0?k.a:k.b;
                double volume=harmonic(input.get(k.a).parameters().diffusivitySquareMetresPerYear(),input.get(k.b).parameters().diffusivitySquareMetresPerYear())*e.getValue().weight*drop*step.durationYears()*(1-input.get(donor).porosity());
                double limited=volume*(outgoing.get(donor)>0?Math.min(1,sediment.get(donor)/outgoing.get(donor)):1);raw.put(k,limited);
                expectedTransfer(expected,actual,step.index(),GlobalPrimalNaturalHistory.TransferKind.HILLSLOPE_SOLID,k,limited);
            }
            var nextSediment=new TreeMap<NodeKey,Double>();for(var n:nodes){double s=sediment.get(n);for(var other:mesh.adjacent.get(n)){var e=Edge.of(n,other);Double f=raw.get(e);if(f!=null)s+=n.equals(e.a)?-f:f;}nextSediment.put(n,s);}sediment=nextSediment;
            var r0=routes(nodes,rock,sediment,input,mesh);var q0=discharge(nodes,r0,rock,sediment,input,mesh,step.rainfallMultiplier());
            var cutRock=new TreeMap<NodeKey,Double>();var cutSed=new TreeMap<NodeKey,Double>();var mobile=new TreeMap<NodeKey,Double>();var detached=new TreeMap<NodeKey,Double>();var entrained=new TreeMap<NodeKey,Double>();
            for(var n:nodes){var to=r0.get(n);double slope=to==null?0:(height(n,rock,sediment,input,mesh)-height(to,rock,sediment,input,mesh))/mesh.edges.get(Edge.of(n,to)).length;
                var p=input.get(n).parameters();double depth=q0.get(n)>p.minimumChannelDischargeCubicMetresPerSecond()?p.streamErodibility()*Math.sqrt(q0.get(n))*slope*step.durationYears():0;
                double area=mesh.area.get(n),soilDepth=Math.min(depth,sediment.get(n)/(area*(1-input.get(n).porosity()))),soil=sediment.get(n)-Math.min(sediment.get(n),soilDepth*area*(1-input.get(n).porosity()));
                double newRock=rock.get(n)-(depth-soilDepth),detach=withdrawnSolid.applyAsDouble((rock.get(n)-newRock)*area),entrain=sediment.get(n)-soil;
                cutRock.put(n,newRock);cutSed.put(n,soil);detached.put(n,detach);entrained.put(n,entrain);mobile.put(n,detach+entrain);
            }
            rock=cutRock;sediment=cutSed;var r1=routes(nodes,rock,sediment,input,mesh);var q1=discharge(nodes,r1,rock,sediment,input,mesh,step.rainfallMultiplier());
            var passed=new TreeMap<NodeKey,Double>();var deposited=new TreeMap<NodeKey,Double>();
            for(var n:ordered(nodes,rock,sediment,input,mesh)){double available=mobile.get(n);for(var a:mesh.adjacent.get(n))if(n.equals(r1.get(a)))available+=passed.get(a);
                var to=r1.get(n);double slope=to==null?0:(height(n,rock,sediment,input,mesh)-height(to,rock,sediment,input,mesh))/mesh.edges.get(Edge.of(n,to)).length;
                double moved=Math.min(available,input.get(n).parameters().transportConcentration()*q1.get(n)*slope*step.durationYears()*SparseLandscapeEvolution.SECONDS_PER_YEAR);passed.put(n,moved);deposited.put(n,available-moved);
                if(to!=null)expectedTransfer(expected,actual,step.index(),GlobalPrimalNaturalHistory.TransferKind.STREAM_SOLID,Edge.of(n,to),n.compareTo(to)<0?moved:-moved);
            }
            for(var n:nodes)sediment.put(n,sediment.get(n)+deposited.get(n));
            var r2=routes(nodes,rock,sediment,input,mesh);var q2=discharge(nodes,r2,rock,sediment,input,mesh,step.rainfallMultiplier());
            for(var n:nodes){var to=r2.get(n);double amount=q2.get(n)*step.durationYears()*SparseLandscapeEvolution.SECONDS_PER_YEAR;if(to==null)water.put(n,water.get(n)+amount);else expectedTransfer(expected,actual,step.index(),GlobalPrimalNaturalHistory.TransferKind.ROUTED_WATER,Edge.of(n,to),n.compareTo(to)<0?amount:-amount);
                if(!actual.accountDomain().contains(n))continue;var h=actualHistory.get(step.index()+"/"+n.id());
                equal(h.receiverBeforeCut(),r0.get(n),"Dense oracle r0");equal(h.receiverAfterCut(),r1.get(n),"Dense oracle r1");equal(h.receiverFinal(),r2.get(n),"Dense oracle r2");
                close(h.dischargeBeforeCut(),q0.get(n),1e-17,"Dense oracle q0");close(h.dischargeAfterCut(),q1.get(n),1e-17,"Dense oracle q1");close(h.dischargeFinal(),q2.get(n),1e-17,"Dense oracle q2");
                close(h.after().bedrockYMetres(),rock.get(n),1e-11,"Dense oracle rock");close(h.after().sedimentSolidCubicMetres(),sediment.get(n),1e-9,"Dense oracle sediment");close(h.after().storedWaterCubicMetres(),water.get(n),1e-9,"Dense oracle water");
                close(h.detachedBedrockCubicMetres(),detached.get(n),1e-9,"Dense oracle incision");close(h.entrainedSedimentCubicMetres(),entrained.get(n),1e-9,"Dense oracle entrainment");close(h.depositedSolidCubicMetres(),deposited.get(n),1e-9,"Dense oracle deposition");
                close(h.rainfallCubicMetres(),input.get(n).rainfallMetresPerYear()*step.rainfallMultiplier()*mesh.area.get(n)*step.durationYears(),1e-12,"Dense oracle full-area rain");
            }
        }
        var observed=new TreeMap<String,Double>();for(var t:actual.transfers())check(observed.put(transferKey(t.step(),t.kind(),Edge.of(t.face().first(),t.face().second())),t.signedCubicMetres())==null,"Duplicate executed face receipt");
        equal(observed.keySet(),expected.keySet(),"Dense oracle face set");for(var e:expected.entrySet())close(observed.get(e.getKey()),e.getValue(),1e-8,"Dense oracle signed face transfer");
    }
    private static double harmonic(double a,double b){return a==0||b==0?0:2*Math.min(a,b)/(1+Math.min(a,b)/Math.max(a,b));}
    private static double height(NodeKey n,Map<NodeKey,Double> rock,Map<NodeKey,Double> sediment,Map<NodeKey,NaturalSparseParentPlan.NodeData> input,ReferenceMesh mesh){return rock.get(n)+sediment.get(n)/(mesh.area.get(n)*(1-input.get(n).porosity()));}
    private static List<NodeKey> ordered(List<NodeKey> nodes,Map<NodeKey,Double> rock,Map<NodeKey,Double> sediment,Map<NodeKey,NaturalSparseParentPlan.NodeData> input,ReferenceMesh mesh){var out=new ArrayList<>(nodes);out.sort((a,b)->{int c=Double.compare(height(b,rock,sediment,input,mesh),height(a,rock,sediment,input,mesh));return c==0?a.compareTo(b):c;});return out;}
    private static Map<NodeKey,NodeKey> routes(List<NodeKey> nodes,Map<NodeKey,Double> rock,Map<NodeKey,Double> sediment,Map<NodeKey,NaturalSparseParentPlan.NodeData> input,ReferenceMesh mesh){var out=new TreeMap<NodeKey,NodeKey>();for(var n:nodes){double best=0;NodeKey to=null;for(var a:mesh.adjacent.get(n)){double slope=(height(n,rock,sediment,input,mesh)-height(a,rock,sediment,input,mesh))/mesh.edges.get(Edge.of(n,a)).length;if(slope>best){best=slope;to=a;}}out.put(n,to);}return out;}
    private static Map<NodeKey,Double> discharge(List<NodeKey> nodes,Map<NodeKey,NodeKey> routes,Map<NodeKey,Double> rock,Map<NodeKey,Double> sediment,Map<NodeKey,NaturalSparseParentPlan.NodeData> input,ReferenceMesh mesh,double multiplier){var q=new TreeMap<NodeKey,Double>();for(var n:ordered(nodes,rock,sediment,input,mesh)){var d=input.get(n);double value=d.rainfallMetresPerYear()*multiplier*mesh.area.get(n)*d.runoffFraction()/SparseLandscapeEvolution.SECONDS_PER_YEAR;for(var a:mesh.adjacent.get(n))if(n.equals(routes.get(a)))value+=q.get(a);q.put(n,value);}return q;}
    private static String transferKey(int step,GlobalPrimalNaturalHistory.TransferKind kind,Edge e){return step+"/"+kind+"/"+e.a.id()+"/"+e.b.id();}
    private static void expectedTransfer(Map<String,Double> out,GlobalPrimalNaturalHistory.Result actual,int step,GlobalPrimalNaturalHistory.TransferKind kind,Edge e,double volume){if(volume!=0&&(actual.accountDomain().contains(e.a)||actual.accountDomain().contains(e.b)))check(out.put(transferKey(step,kind,e),volume)==null,"Dense oracle duplicate face");}
    private static void complete(GlobalPrimalNaturalHistory.Result r){check(r.status()==GlobalPrimalNaturalHistory.Status.COMPLETE,"Expected complete: "+r.reason()+" "+r.detail());}
    private static void refused(GlobalPrimalNaturalHistory.Result r){check(r.status()==GlobalPrimalNaturalHistory.Status.UNKNOWN,"Expected unknown");check(r.initialNodes().isEmpty()&&r.finalNodes().isEmpty()&&r.history().isEmpty()&&r.transfers().isEmpty()&&r.localStepReceipts().isEmpty()&&r.rockWithdrawals().isEmpty()&&r.executedRockWithdrawals().isEmpty(),"Unknown leaked partial owner");check(!r.finiteDiscreteDependencyClosureProved(),"Unknown claimed closure");}
    private static void equal(Object a,Object b,String label){check(Objects.equals(a,b),label+" actual="+a+" expected="+b);}
    private static void close(double a,double b,double tolerance,String label){check(Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=tolerance,label+" actual="+a+" expected="+b);}
    private static void check(boolean condition,String message){checks++;if(!condition)throw new AssertionError(message);}
}
