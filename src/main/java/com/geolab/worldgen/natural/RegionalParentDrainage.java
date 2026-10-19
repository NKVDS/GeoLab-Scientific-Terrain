package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import com.geolab.worldgen.natural.NaturalSparseParentPlan.NodeData;
import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Frozen local parent, not a world-history executor. Globally addressed D4
 * square cells accumulate declared steady warm-season runoff. Full upstream
 * closure is discovered without publication rectangles. This is a 128m lumped
 * rainfall model, NOT a measured or exact one-metre drainage divide.
 * Native channels are independently surveyed at one metre before admission. */
public final class RegionalParentDrainage {
    public static final String VERSION="regional-parent-runoff-128m-v1";
    public static final int SPACING=128;
    public static final double WARM_SEASON_OFFSET_C=15;
    private static final double CHANNEL_CUT=2, BANK_SLOPE=.7, RADIUS=64;
    private static final int MAXIMUM_NODES=40_000;
    private static final long MAXIMUM_WORK=2_000_000;
    private record Cell(int x,int z) {}
    public record Transfer(String id,String basinFingerprint,NodeKey upstream,NodeKey downstream,
                           double localRunoff,double upstreamDischarge,double downstreamDischarge,
                           int upstreamCells,String upstreamFingerprint) {}
    /** One-hour event account. A terminal parent's retained inventory is not
     * an invented native lake, a marine outlet or whole-world water approval. */
    public record NodeBudget(NodeKey node,double localRunoff,double incoming,double forwarded,double retainedCubicMetres) {}
    private record Segment(Transfer transfer,double ax,double az,double bx,double bz,double ah,double bh) {}
    private final long seed;
    private final boolean channelsAllowed;
    private final NaturalTerrainField host;
    private final InitialDrainageGraph.Result graph;
    private final Map<String,Transfer> transfers;
    private final Map<NodeKey,NodeBudget> budgets;
    private final Map<Cell,List<Segment>> index;
    private final String fingerprint;
    private final Map<String,List<Point>> surveyedRoutes=new LinkedHashMap<>();
    private RegionalParentDrainage(long seed,NaturalTerrainField host,InitialDrainageGraph.Result graph,boolean channelsAllowed) {
        this(seed,host,graph,channelsAllowed,Map.of(),Map.of(),"",null);
    }
    private RegionalParentDrainage(long seed,NaturalTerrainField host,InitialDrainageGraph.Result graph,boolean channelsAllowed,
            Map<NodeKey,Double> withdrawals,Map<NodeKey,Double> returns,String lakeReceipts,RegionalParentDrainage baseline) {
        this.seed=seed;this.host=host;this.graph=graph;this.channelsAllowed=channelsAllowed;graph.requireComplete();
        var output=new TreeMap<String,Transfer>();var spatial=new HashMap<Cell,List<Segment>>();var accounts=new TreeMap<NodeKey,NodeBudget>();
        var priorTransfers=new HashMap<NodeKey,Transfer>();if(baseline!=null)baseline.transfers().values().forEach(t->priorTransfers.put(t.upstream(),t));
        for(var basin:graph.basins().values()) {
            var q=new TreeMap<NodeKey,Double>();var counts=new TreeMap<NodeKey,Integer>();var ancestry=new TreeMap<NodeKey,String>();
            // Strict descent is a DAG. Accumulate each disjoint parent square
            // once in a canonical upstream-to-downstream order.
            var ordered=basin.nodes().values().stream().sorted(Comparator.comparingDouble((InitialDrainageGraph.BasinNode n)->n.data().surfaceYMetres()).reversed().thenComparing(InitialDrainageGraph.BasinNode::key)).toList();
            var incoming=new HashMap<NodeKey,List<NodeKey>>();
            for(var n:ordered)if(!n.receiver().isSink())incoming.computeIfAbsent(n.receiver().target(),k->new ArrayList<>()).add(n.key());
            for(var n:ordered) {
                double original=runoff(n.data()),debit=withdrawals.getOrDefault(n.key(),0d);
                if(debit<0||debit>original)throw new IllegalArgumentException("Lake rainfall exceeds frozen parent-cell credit: "+n.key());
                double local=original-debit;double total=local+returns.getOrDefault(n.key(),0d);int count=1;var parents=new TreeMap<NodeKey,String>();
                for(var key:incoming.getOrDefault(n.key(),List.of()).stream().sorted().toList()) {
                    total+=q.get(key);count=Math.addExact(count,counts.get(key));parents.put(key,ancestry.get(key));
                }
                // A completed surface/ground drain rejoins the same inherited
                // parent basin. Restore exact original q and ancestry after
                // the changed interval, including floating-point roundoff.
                var prior=baseline==null?null:baseline.budgets().get(n.key());
                double originalTotal=prior==null?0:priorTransfers.containsKey(n.key())?priorTransfers.get(n.key()).upstreamDischarge():prior.localRunoff()+prior.incoming();
                boolean restored=prior!=null&&Math.abs(total-originalTotal)<=1e-12*Math.max(1e-12,total);
                if(restored)total=originalTotal;
                q.put(n.key(),total);counts.put(n.key(),count);
                ancestry.put(n.key(),restored&&priorTransfers.containsKey(n.key())?priorTransfers.get(n.key()).upstreamFingerprint():lakeReceipts.isEmpty()?NaturalDigests.digest(VERSION,n.key().id(),n.data().toString(),parents.toString())
                        :NaturalDigests.digest(VERSION,n.key().id(),n.data().toString(),parents.toString(),lakeReceipts));
            }
            for(var n:ordered) {
                double local=runoff(n.data())-withdrawals.getOrDefault(n.key(),0d),total=q.get(n.key());
                accounts.put(n.key(),new NodeBudget(n.key(),local,total-local,n.receiver().isSink()?0:total,n.receiver().isSink()?total*3600:0));
                if(n.receiver().isSink())continue;var to=n.receiver().target();
                String id="regional/channel/"+n.key().id()+"->"+to.id();
                var transfer=new Transfer(id,basin.fingerprint(),n.key(),to,local,q.get(n.key()),q.get(to),counts.get(n.key()),ancestry.get(n.key()));
                output.put(id,transfer);
                var down=basin.nodes().get(to);var s=new Segment(transfer,n.key().xMetres(SPACING),n.key().zMetres(SPACING),to.xMetres(SPACING),to.zMetres(SPACING),n.data().surfaceYMetres()-CHANNEL_CUT,down.data().surfaceYMetres()-CHANNEL_CUT);
                double halo=host.remediation()?39:RADIUS;
                for(int z=cell(Math.min(s.az,s.bz)-halo);z<=cell(Math.max(s.az,s.bz)+halo);z++)
                    for(int x=cell(Math.min(s.ax,s.bx)-halo);x<=cell(Math.max(s.ax,s.bx)+halo);x++)spatial.computeIfAbsent(new Cell(x,z),k->new ArrayList<>()).add(s);
            }
        }
        transfers=Collections.unmodifiableMap(output);budgets=Collections.unmodifiableMap(accounts);var frozen=new HashMap<Cell,List<Segment>>();
        spatial.forEach((k,v)->frozen.put(k,v.stream().sorted(Comparator.comparing(s->s.transfer.id())).toList()));index=Map.copyOf(frozen);
        String legacyFingerprint=NaturalDigests.digest(VERSION,host.fingerprint(),graph.fingerprint(),transfers.toString(),budgets.toString(),"channels-allowed="+channelsAllowed,"cut=2;bank=.7;radius=64;warm-season-offset=15;duration=3600;uncalibrated-parent-input");
        fingerprint=host.remediation()?NaturalDigests.digest(legacyFingerprint,"natural-bed-descent-no-carve-v1;route-halo=39;columns<=16384;steps<=385"):legacyFingerprint;
    }
    /** Refinement of the existing lumped rainfall account. Native closed
     * catchments own their rain once. Surface spill and the declared local
     * Darcy drain emerge at the observed lower open-air receiver and rejoin
     * that downstream parent cell, with separate phase receipts. This is an
     * open-drain teaching boundary, not a world aquifer/pressure solution. */
    public RegionalParentDrainage rebudget(List<RegionalLakeClosure.Receipt> receipts) {
        if(receipts.isEmpty())return this;
        var withdrawals=new TreeMap<NodeKey,Double>();var returns=new TreeMap<NodeKey,Double>();var cells=new HashSet<Long>();
        for(var r:receipts.stream().sorted(Comparator.comparing(RegionalLakeClosure.Receipt::fingerprint)).toList()) {
            r.requireParent(this);
            for(var rain:r.rain()) {
                long key=((long)rain.x()<<32)^(rain.z()&0xffffffffL);
                if(!cells.add(key))throw new IllegalArgumentException("Rainfall column owned by two lakes");
                var node=new NodeKey(Math.floorDiv(rain.x(),SPACING),Math.floorDiv(rain.z(),SPACING));
                if(!budgets.containsKey(node))throw new IllegalArgumentException("Lake rain leaves complete parent graph");
                withdrawals.merge(node,rain.discharge(),Double::sum);
            }
            if(r.surfaceDischarge()+r.groundwaterDischarge()>0) {
                if(!budgets.containsKey(r.surfaceReceiver()))throw new IllegalArgumentException("Lake receiver leaves complete parent graph");
                returns.merge(r.surfaceReceiver(),r.rain().stream().mapToDouble(RegionalLakeClosure.Rain::discharge).sum(),Double::sum);
            }
        }
        return new RegionalParentDrainage(seed,host,graph,channelsAllowed,withdrawals,returns,
                receipts.stream().map(RegionalLakeClosure.Receipt::fingerprint).sorted().toList().toString(),this);
    }
    public static RegionalParentDrainage discover(long seed,StagedMetrePatch.Bounds observation) {
        return discover(seed,observation,true);
    }
    public static RegionalParentDrainage discover(long seed,StagedMetrePatch.Bounds observation,boolean channelsAllowed) {
        return discover(seed,observation,channelsAllowed,false);
    }
    public static RegionalParentDrainage discover(long seed,StagedMetrePatch.Bounds observation,boolean channelsAllowed,boolean remediation) {
        var host=new NaturalTerrainField(seed,true,remediation);var fields=new RegionalAlpineEnvironment(seed,null,remediation);
        var source=new GlobalNaturalHistory.Source() {
            public String fingerprint(){return NaturalDigests.digest(VERSION,fields.fingerprint(),"runoff=.7*(1-.5*permeability);parent-square-area=16384;liquid-warm-season=15C-offset");}
            public String hostFingerprint(){return host.fingerprint();}
            public int spacingMetres(){return SPACING;}
            public NodeData node(NodeKey key) {
                var c=fields.at(key.xMetres(SPACING),key.zMetres(SPACING));
                double temperature=c.temperatureAtSeaLevelC()-c.lapseCPerMetre()*c.groundAltitudeMetres()+WARM_SEASON_OFFSET_C;
                // Frozen cells supply no liquid runoff in this declared snapshot.
                double fraction=temperature>0?.7*(1-.5*c.permeability()):0;
                return new NodeData(host.height(key.xMetres(SPACING),key.zMetres(SPACING)),0,.25,c.precipitationMetresPerSecond()*SparseLandscapeEvolution.SECONDS_PER_YEAR,fraction,new SparseLandscapeEvolution.Parameters(0,0,0,0));
            }
        };
        var seeds=new TreeSet<NodeKey>();
        // Halo is for the compact 64m inherited channel kernel, not a guessed
        // hydrological divide. discover() still follows all global upstreams.
        long x0=Math.floorDiv((long)observation.minX()-SPACING,SPACING),z0=Math.floorDiv((long)observation.minZ()-SPACING,SPACING);
        long x1=Math.floorDiv((long)observation.minX()+observation.width()+SPACING,SPACING),z1=Math.floorDiv((long)observation.minZ()+observation.depth()+SPACING,SPACING);
        for(long z=z0;z<=z1;z++)for(long x=x0;x<=x1;x++)seeds.add(new NodeKey(x,z));
        var identity=new NaturalSparseParentPlan.Identity(seed,remediation?com.geolab.worldgen.ScientificGenerationOptions.REGIONAL_ALPINE_REMEDIATION_MODEL:ScientificModel(),source.fingerprint(),host.fingerprint(),0);
        var result=InitialDrainageGraph.discover(identity,seeds,source,new InitialDrainageGraph.Limits(SPACING,MAXIMUM_NODES,MAXIMUM_WORK,4096));
        if(result.status()!=InitialDrainageGraph.Status.COMPLETE)throw new IllegalStateException("UNKNOWN regional parent: "+result.reason()+": "+result.detail());
        return new RegionalParentDrainage(seed,host,result,channelsAllowed);
    }
    private static String ScientificModel(){return com.geolab.worldgen.ScientificGenerationOptions.REGIONAL_ALPINE_WATER_MODEL;}
    private static double runoff(NodeData n){return n.rainfallMetresPerYear()/SparseLandscapeEvolution.SECONDS_PER_YEAR*n.runoffFraction()*SPACING*SPACING;}
    private static int cell(double x){return Math.toIntExact((long)Math.floor(x/SPACING));}
    public long seed(){return seed;}public String fingerprint(){return fingerprint;}
    public boolean remediation(){return host.remediation();}
    public InitialDrainageGraph.Result graph(){return graph;}public Map<String,Transfer> transfers(){return transfers;}
    public Map<NodeKey,NodeBudget> budgets(){return budgets;}
    public double height(double x,double z) {
        return heightFromHost(x,z,host.height(x,z));
    }
    /** Same absolute host already evaluated by the shared environment. */
    double heightFromHost(double x,double z,double hostY) {
        double surface=hostY;
        // A rainfall-account edge is not evidence for excavating a channel.
        // The new model surveys natural confinement before admitting water.
        if(!channelsAllowed||remediation())return (hostY+1024)-1024;
        for(var s:index.getOrDefault(new Cell(cell(x),cell(z)),List.of())) {
            double dx=s.bx-s.ax,dz=s.bz-s.az,t=Math.max(0,Math.min(1,((x-s.ax)*dx+(z-s.az)*dz)/(dx*dx+dz*dz)));
            double distance=Math.hypot(x-(s.ax+t*dx),z-(s.az+t*dz));if(distance>=RADIUS)continue;
            double bed=s.ah+(s.bh-s.ah)*t;
            double proposed=bed+BANK_SLOPE*(Math.hypot(distance,.5)-.5);
            // Compact smooth process support, independent of publication edges.
            double taper=distance<=RADIUS/2?1:.5*(1+Math.cos(Math.PI*(distance-RADIUS/2)/(RADIUS/2)));
            surface=Math.min(surface,hostY-Math.max(0,hostY-proposed)*taper);
        }
        // Match the shared environment's altitude/datum conversion exactly;
        // never turn round-off into a false changed-bed receipt.
        return (surface+1024)-1024;
    }
    public List<Transfer> intersecting(StagedMetrePatch.Bounds b) {
        var found=new TreeMap<String,Transfer>();
        for(int z=cell(b.minZ());z<=cell((long)b.minZ()+b.depth()-1);z++)for(int x=cell(b.minX());x<=cell((long)b.minX()+b.width()-1);x++)
            for(var s:index.getOrDefault(new Cell(x,z),List.of())) {
                int halo=remediation()?39:6;
                if(Math.max(s.ax,s.bx)+halo>=b.minX()&&Math.min(s.ax,s.bx)-halo<(long)b.minX()+b.width()&&Math.max(s.az,s.bz)+halo>=b.minZ()&&Math.min(s.az,s.bz)-halo<(long)b.minZ()+b.depth())found.put(s.transfer.id(),s.transfer);
            }
        return List.copyOf(found.values());
    }
    public StagedMetrePatch.Bounds physicalSupport(Transfer t) {
        int ax=Math.toIntExact((long)t.upstream().xMetres(SPACING)),az=Math.toIntExact((long)t.upstream().zMetres(SPACING));
        int bx=Math.toIntExact((long)t.downstream().xMetres(SPACING)),bz=Math.toIntExact((long)t.downstream().zMetres(SPACING));
        int halo=remediation()?39:7;
        return new StagedMetrePatch.Bounds(Math.subtractExact(Math.min(ax,bx),halo),Math.subtractExact(Math.min(az,bz),halo),Math.abs(ax-bx)+2*halo+1,Math.abs(az-bz)+2*halo+1);
    }
    public List<Point> route(Transfer t) {
        int ax=(int)t.upstream().xMetres(SPACING),az=(int)t.upstream().zMetres(SPACING),bx=(int)t.downstream().xMetres(SPACING),bz=(int)t.downstream().zMetres(SPACING);
        if(remediation()) {
            requireTransfer(t);
            if(!(t.upstreamDischarge()>0))throw new IllegalStateException("UNKNOWN: no liquid runoff for a physical route");
            synchronized(surveyedRoutes){var cached=surveyedRoutes.get(t.id());if(cached!=null)return cached;}
            var surveyed=DownhillMetreRoute.survey(physicalSupport(t),new Point(ax,az),new Point(bx,bz),p->height(p.x(),p.z()));
            if(surveyed.size()>3*SPACING+1)throw new IllegalStateException("UNKNOWN: fine route exceeds declared parent-interval length budget");
            synchronized(surveyedRoutes){
                if(surveyedRoutes.size()>=128)surveyedRoutes.remove(surveyedRoutes.keySet().iterator().next());
                surveyedRoutes.put(t.id(),surveyed);
            }
            return surveyed;
        }
        var route=new ArrayList<Point>();int dx=Integer.compare(bx,ax),dz=Integer.compare(bz,az);
        for(int k=0;k<=SPACING;k++)route.add(new Point(ax+k*dx,az+k*dz));return List.copyOf(route);
    }
    /** Complete native solve runs on the physical transfer before any crop.
     * Unsupported junctions/sections remain UNKNOWN rather than overlapping q. */
    public MetreSurfaceFlowCompiler.Result compile(Transfer t) {
        if(!channelsAllowed)throw new IllegalStateException("User disabled fluvial channels");
        requireTransfer(t);var route=route(t);var support=physicalSupport(t);
        var common=new RegionalAlpineEnvironment(seed,this).freeze(seed,support,t.id()+"/"+fingerprint);
        // Keep host revalidation; immutable integer fields are reused only for this transfer.
        try(var memo=PlanningIntegerFieldMemo.riverEnabled()?PlanningIntegerFieldMemo.open(common,support):null) {
        int n=Math.multiplyExact(support.width(),support.depth());var dry=common.hostPatch(support,n);
        var material=SpatialMetreMaterialLedger.forPatch(dry,List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone",fingerprint,n,n)));
        for(var p:route)if(common.sample(p.x(),p.z()).temperatureC()+WARM_SEASON_OFFSET_C<=0)throw new IllegalStateException("UNKNOWN liquid phase in declared warm-season snapshot");
        var supply=new MetreSurfaceFlowCompiler.Supply(t.id(),MetreSurfaceFlowCompiler.Origin.PARENT_RUNOFF,route.get(0),null,t.upstreamDischarge(),t.upstreamFingerprint(),common.fingerprint());
        return MetreSurfaceFlowCompiler.ownParentInterval(MetreSurfaceFlowCompiler.compileRouted(dry,material,null,List.of(supply),new MetreSurfaceFlowCompiler.Parameters(.04,0,8,.2,1,6),new MetreSurfaceFlowCompiler.Limits(n,1,route.size(),2_000_000),Map.of(t.id(),route)));
        }
    }
    public void requireTransfer(Transfer t){if(t==null||!t.equals(transfers.get(t.id())))throw new IllegalArgumentException("Foreign or altered parent transfer");}
    public boolean verifies(MetreSurfaceFlowCompiler.Result flow) {
        for(var r:flow.reaches()) {
            var t=transfers.get(r.supply().id());if(t==null||r.supply().origin()!=MetreSurfaceFlowCompiler.Origin.PARENT_RUNOFF||!r.supply().catchmentEvidence().equals(t.upstreamFingerprint())||Math.abs(r.input()-t.upstreamDischarge())>1e-10*Math.max(1e-12,t.upstreamDischarge())||r.end()!=MetreSurfaceFlowCompiler.End.PARENT_RECEIVER)return false;
            if(r.samples().size()!=route(t).size())return false;
            var path=route(t);for(int k=0;k<path.size();k++) {
                var s=r.samples().get(k);if(!s.point().equals(path.get(k))||Double.compare(s.bedY(),height(s.point().x(),s.point().z()))!=0||s.outflow()<0||Math.abs(s.inflow()-s.outflow()-s.loss())>1e-10)return false;
            }
            if(Math.abs(r.input()-r.lost()-r.delivered())>1e-10)return false;
        }
        return !flow.reaches().isEmpty();
    }
}
