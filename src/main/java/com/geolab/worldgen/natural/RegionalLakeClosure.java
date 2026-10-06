package com.geolab.worldgen.natural;

import com.geolab.worldgen.SeededV4SolidAssembler;
import com.geolab.worldgen.metre.*;
import com.geolab.worldgen.natural.GlobalNaturalHistory.NodeKey;
import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/** Complete local lake, source and receiving accounts. Surface export is a
 * quasi-static topographic transfer into the existing lumped parent cell,
 * not a claimed finite-head weir/channel solve or Minecraft fluid simulation.
 * Sub-block sheet runoff is not inflated into a new metre-deep river. */
public final class RegionalLakeClosure {
    public static final String VERSION="regional-physical-lake-closure-v1";
    public record Rain(int x,int z,double discharge) {}
    public record Receiver(Point boundary,Point outside,double boundaryBed,double receivingHead) {}
    public static final class Receipt {
        private final StagedMetreHydrology water;
        private final RegionalLakeControls.Receipt controls;
        private final List<Rain> rain;
        private final List<Point> escape;
        private final Receiver receiver;
        private final double floorConductance;
        private final String fingerprint;
        private Receipt(StagedMetreHydrology water,RegionalLakeControls.Receipt controls,List<Rain> rain,
                List<Point> escape,Receiver receiver,double floorConductance) {
            this.water=water;this.controls=controls;this.rain=List.copyOf(rain);this.escape=List.copyOf(escape);
            this.receiver=receiver;this.floorConductance=floorConductance;
            fingerprint=NaturalDigests.digest(VERSION,water.parent().toString(),water.dry().witness().patchFingerprint(),water.finalBedMaterials().orElseThrow().fingerprint(),controls.fingerprint(),
                    this.rain.toString(),this.escape.toString(),receiver.toString(),Double.toHexString(floorConductance));
        }
        public List<Rain> rain(){return rain;}
        public List<Point> escape(){return escape;}
        public Receiver receiver(){return receiver;}
        public double floorConductance(){return floorConductance;}
        public double floorHead(){return receiver.receivingHead();}
        public double surfaceDischarge(){return water.witness().surfaceOutflow();}
        public double groundwaterDischarge(){return water.witness().groundwaterOutflow();}
        public double receivedGroundwaterCubicMetres(){return groundwaterDischarge()*3600;}
        public NodeKey surfaceReceiver(){return new NodeKey(Math.floorDiv(receiver.outside().x(),RegionalParentDrainage.SPACING),Math.floorDiv(receiver.outside().z(),RegionalParentDrainage.SPACING));}
        public String fingerprint(){return fingerprint;}
        /** Reuse the independently surveyed immutable catchment. Checking
         * another accounting/stream observation must not flood the same
         * physical domain again. Geometry/material binding is mandatory. */
        public boolean matches(SeededV4WetAssembler.WaterBudgetEvidence budget) {
            var common=water.dry().lineage().orElseThrow().environment();double precipitation=0,runoff=0;
            for(var r:rain){precipitation+=common.sample(r.x(),r.z()).precipitationMetresPerSecond()*budget.modeledSeconds();runoff+=r.discharge()*budget.modeledSeconds();}
            var p=water.parent();return budget.sink().equals(new Point(p.seedX(),p.seedZ()))&&budget.contributingCells()==rain.size()
                    &&close(budget.contributingAreaSquareMetres(),rain.size())&&close(budget.precipitationVolumeCubicMetres(),precipitation)
                    &&close(budget.runoffVolumeCubicMetres(),runoff)&&Double.compare(budget.escapeLevelY(),water.solution().spillLevel())==0;
        }
        public boolean binds(SpatialMetrePlanCompiler.Geometry g){return g.water()!=null&&water.parents().equals(g.water().parents())
                &&water.solutions().getFirst().waterCells().equals(g.water().solutions().getFirst().waterCells())
                &&Double.compare(water.witness().continuousWaterVolume(),g.water().witness().continuousWaterVolume())==0
                &&water.dry().witness().patchFingerprint().equals(g.dry().witness().patchFingerprint())&&water.finalBedMaterials().orElseThrow().fingerprint().equals(g.materials().fingerprint());}
        public void requireParent(RegionalParentDrainage parent) {
            if(parent.seed()!=water.dry().lineage().orElseThrow().environment().seed()
                    ||Double.compare(parent.height(receiver.outside().x(),receiver.outside().z()),receiver.receivingHead())!=0)
                throw new IllegalArgumentException("Foreign final-bed lake receiver");
            // An intercepted native parent river needs a coupled channel/lake
            // solve. Off-channel closed catchments may refine rainfall only.
            for(var t:parent.intersecting(water.dry().bounds()))for(var p:parent.route(t))if(inside(water.dry().bounds(),p)) {
                if(Double.compare(water.finalBedMaterials().orElseThrow().finalSurfaceY(water.dry(),p.x(),p.z()),parent.height(p.x(),p.z()))!=0
                        ||water.solution().wet((p.z()-water.dry().bounds().minZ())*water.dry().bounds().width()+p.x()-water.dry().bounds().minX()))
                    throw new IllegalArgumentException("PARENT_CHANNEL_INTERCEPTION_NEEDS_COUPLED_REPLAN");
            }
        }
        /** Keep the entire changed parent-water interval inside this
         * publication. Otherwise another region needs the same upstream
         * physical receipt before either side can be published. */
        public void requireInternalReturn(RegionalParentDrainage parent,StagedMetrePatch.Bounds publication) {
            var target=surfaceReceiver();var seen=new HashSet<NodeKey>();
            var byNode=new HashMap<NodeKey,RegionalParentDrainage.Transfer>();parent.transfers().values().forEach(t->byNode.put(t.upstream(),t));
            var incoming=new HashMap<NodeKey,List<RegionalParentDrainage.Transfer>>();parent.transfers().values().forEach(t->incoming.computeIfAbsent(t.downstream(),k->new ArrayList<>()).add(t));
            for(var r:rain) {
                var at=new NodeKey(Math.floorDiv(r.x(),RegionalParentDrainage.SPACING),Math.floorDiv(r.z(),RegionalParentDrainage.SPACING));
                while(!at.equals(target)) {
                    if(seen.contains(at))break;seen.add(at);var t=byNode.get(at);
                    if(t==null)throw new IllegalArgumentException("UNKNOWN: lake receiver is not downstream in the inherited parent basin");
                    var b=parent.physicalSupport(t);
                    if(b.minX()<publication.minX()||b.minZ()<publication.minZ()||(long)b.minX()+b.width()>(long)publication.minX()+publication.width()
                            ||(long)b.minZ()+b.depth()>(long)publication.minZ()+publication.depth())
                        throw new IllegalArgumentException("UNKNOWN: cross-publication lake needs shared upstream receiver receipts");
                    for(var inlet:incoming.getOrDefault(at,List.of())) {
                        var ib=parent.physicalSupport(inlet);
                        if(ib.minX()<publication.minX()||ib.minZ()<publication.minZ()||(long)ib.minX()+ib.width()>(long)publication.minX()+publication.width()
                                ||(long)ib.minZ()+ib.depth()>(long)publication.minZ()+publication.depth())
                            throw new IllegalArgumentException("UNKNOWN: changed parent receiving total crosses publication support");
                    }
                    at=t.downstream();
                }
            }
        }
    }
    /** Receiving terrain is frozen outside the physical support too; no sea
     * level is substituted for a local dam toe or perched floor drain. */
    public static Receiver receiver(StagedMetreHydrology water) {
        var common=water.dry().lineage().orElseThrow().environment();var path=water.solution().outletPath();
        if(path.isEmpty())throw new IllegalArgumentException("Lowest escape receiver missing");
        var end=path.getLast();var boundary=new Point(end.x(),end.z());var b=water.dry().bounds();
        Point best=null;double height=Double.POSITIVE_INFINITY;
        for(var d:D4) {
            var p=new Point(boundary.x()+d[0],boundary.z()+d[1]);if(inside(b,p))continue;
            double h=common.height(p.x(),p.z());if(h<height){height=h;best=p;}
        }
        double bed=water.finalBedMaterials().orElseThrow().finalSurfaceY(water.dry(),boundary.x(),boundary.z());
        if(best==null||!(height<bed)||!(height<water.solution().spillLevel()))throw new IllegalArgumentException("UNKNOWN: no lower frozen local receiver");
        return new Receiver(boundary,best,bed,height);
    }
    public static double floorConductance(StagedMetreHydrology water,Receiver receiver) {
        if(water.finalBedMaterials().orElseThrow().geology().isPresent())return GeologicalHydraulics.floor(water,receiver).conductance();
        var p=water.parent();double length=Math.max(1,Math.abs((long)p.seedX()-receiver.outside().x())+Math.abs((long)p.seedZ()-receiver.outside().z()));
        double permeability=water.dry().lineage().orElseThrow().environment().sample(p.seedX(),p.seedZ()).permeability();
        return 1e-10*(.5+permeability)*water.solution().waterCells().cardinality()/length;
    }
    public static Receipt inspect(SpatialMetrePlanCompiler.Geometry g,SeededV4SolidAssembler.Result solid,
            RegionalLakeControls.Receipt controls,double floorConductance,Receiver receiver) {
        var water=Objects.requireNonNull(g.water());water.requireMaterials(g.materials());
        if(water.parents().size()!=1||!controls.complete())throw new IllegalArgumentException("Complete final dam controls required");
        var actual=RegionalLakeControls.observe(water,solid,solid==null?List.of():solid.sources());
        if(!actual.fingerprint().equals(controls.fingerprint()))throw new IllegalArgumentException("Stale final dam controls");
        if(!receiver.equals(receiver(water))||Math.abs(floorConductance-floorConductance(water,receiver))>1e-10*Math.max(1e-12,floorConductance))
            throw new IllegalArgumentException("Stale actual floor receiver/conductance");
        var expected=RegionalLakeControls.budget(controls,water.witness().netRecharge(),floorConductance,receiver.receivingHead());
        if(!expected.equals(water.parent().budget()))throw new IllegalArgumentException("Final dam/floor budget not recomputed");
        var rain=rain(g);double q=rain.stream().mapToDouble(Rain::discharge).sum();
        if(!close(q,water.witness().netRecharge())||!close(q,water.witness().surfaceOutflow()+water.witness().groundwaterOutflow()))
            throw new IllegalArgumentException("Final lake input/output conservation");
        var escape=water.solution().outletPath().stream().map(p->new Point(p.x(),p.z())).toList();
        // Verify the solver's topographic handoff, not a caller's dam name.
        boolean crest=false;double max=Double.NEGATIVE_INFINITY;Point previous=null;
        for(var p:escape) {
            if(previous!=null&&Math.abs((long)p.x()-previous.x())+Math.abs((long)p.z()-previous.z())!=1)throw new IllegalArgumentException("Disconnected spill receiver path");
            double h=g.materials().finalSurfaceY(g.dry(),p.x(),p.z());max=Math.max(max,h);crest|=Double.compare(h,water.solution().spillLevel())==0;previous=p;
        }
        if(!crest||Double.compare(max,water.solution().spillLevel())!=0||!previous.equals(receiver.boundary()))throw new IllegalArgumentException("Final lowest escape/receiver conflict");
        return new Receipt(water,controls,rain,escape,receiver,floorConductance);
    }
    private static List<Rain> rain(SpatialMetrePlanCompiler.Geometry g) {
        var b=g.dry().bounds();int n=Math.multiplyExact(b.width(),b.depth());double[] h=new double[n];long[] tie=new long[n];int[] to=new int[n];byte[] drains=new byte[n];Arrays.fill(to,-1);
        var common=g.dry().lineage().orElseThrow().environment();
        for(int i=0;i<n;i++){int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();h[i]=g.materials().finalSurfaceY(g.dry(),x,z);tie[i]=tie(common.seed(),x,z);}
        for(int i=0;i<n;i++)for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++) {
            int x=i%b.width()+dx,z=i/b.width()+dz;if(dx==0&&dz==0||x<0||z<0||x>=b.width()||z>=b.depth())continue;int j=z*b.width()+x;
            if(lower(h,tie,j,i)&&(to[i]<0||lower(h,tie,j,to[i])))to[i]=j;
        }
        var p=g.water().parent();int sink=(p.seedZ()-b.minZ())*b.width()+p.seedX()-b.minX();
        if(to[sink]>=0)throw new IllegalArgumentException("Lake budget seed is not the final catchment sink");
        drains[sink]=1;var result=new ArrayList<Rain>();var path=new ArrayList<Integer>();
        for(int i=0;i<n;i++) {
            path.clear();int at=i;while(at>=0&&drains[at]==0){path.add(at);at=to[at];}
            byte state=at>=0?drains[at]:(byte)2;for(int cell:path)drains[cell]=state;if(drains[i]!=1)continue;
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();
            if(i%b.width()==0||i/b.width()==0||i%b.width()==b.width()-1||i/b.width()==b.depth()-1)throw new IllegalArgumentException("UNKNOWN: complete lake catchment leaves physical support");
            var c=common.sample(x,z);
            if(g.materials().geology().isPresent()){
                double q=com.geolab.worldgen.geology.MaterialRunoff.discharge(g.dry(),g.materials(),x,z);
                if(q<=0)throw new IllegalArgumentException("Frozen final catchment cannot supply liquid rainfall");
                result.add(new Rain(x,z,q));
            }else{
                if(c.temperatureC()+RegionalParentDrainage.WARM_SEASON_OFFSET_C<=0)throw new IllegalArgumentException("Frozen catchment cannot supply liquid rainfall");
                result.add(new Rain(x,z,c.precipitationMetresPerSecond()*.7*(1-.5*c.permeability())));
            }
        }
        return result;
    }
    private static boolean close(double a,double b){return Double.isFinite(a)&&Double.isFinite(b)&&Math.abs(a-b)<=1e-8*Math.max(1e-12,Math.max(Math.abs(a),Math.abs(b)));}
    private static long tie(long seed,int x,int z){long h=seed^((long)x*0x9E3779B97F4A7C15L)^((long)z*0xC2B2AE3D27D4EB4FL);h^=h>>>33;h*=0xff51afd7ed558ccdL;h^=h>>>33;h*=0xc4ceb9fe1a85ec53L;return h^(h>>>33);}
    private static boolean lower(double[] h,long[] t,int a,int b){int c=Double.compare(h[a],h[b]);return c<0||c==0&&Long.compareUnsigned(t[a],t[b])<0;}
    private static boolean inside(StagedMetrePatch.Bounds b,Point p){return p.x()>=b.minX()&&p.z()>=b.minZ()&&(long)p.x()<(long)b.minX()+b.width()&&(long)p.z()<(long)b.minZ()+b.depth();}
    private static final int[][] D4={{1,0},{-1,0},{0,1},{0,-1}};
    private RegionalLakeClosure(){}
}
