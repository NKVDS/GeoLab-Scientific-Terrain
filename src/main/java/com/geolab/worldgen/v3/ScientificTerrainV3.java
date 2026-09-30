package com.geolab.worldgen.v3;


import java.util.ArrayList;
import java.util.BitSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import static com.geolab.worldgen.v3.FiveScaleAtlas.*;
import static com.geolab.worldgen.v3.HierarchicalDrainage.*;

/**
 * Static, coordinate-pure terrain using the five-scale atlas, graded valley
 * skeleton, typed erosion events and solved natural depressions. All geology,
 * transport and recharge values are explicit educational proxies, not a claim
 * to solve ice mechanics or groundwater pressure. No Minecraft dependency.
 */
public final class ScientificTerrainV3 {
    public enum Cover { ROCK, SCREE, BLOCKS, TILL, ERRATIC, RELICT, SEDIMENT }
    public enum DepositShape { ELLIPTIC, ANGULAR_BLOCK, TALUS_FAN, SCREE_APRON, MORAINIC_RIDGE, MORAINE_REMNANT, RELICT_TONGUE, TILL_COVER }
    public record MaterialLayer(String sourceId,int minY,int maxY,Cover cover,TillFabric.Recipe tillFabric) {
        public MaterialLayer(String sourceId,int minY,int maxY,Cover cover){this(sourceId,minY,maxY,cover,null);}
        public MaterialLayer {
            if(sourceId==null||sourceId.isBlank()||minY>maxY||cover==null)throw new IllegalArgumentException("Invalid material layer");
            if(tillFabric!=null&&cover!=Cover.TILL)throw new IllegalArgumentException("Till-private parameters on another medium");
        }
    }
    public record Sample(double surface,double waterLevel,double bottom,Cover cover,int snowLayers,boolean ice,
                         List<StaticFractureNetwork.Span> passages,List<MaterialLayer> materials) {
        public Sample{passages=List.copyOf(passages);materials=List.copyOf(materials);}
        public boolean wet(){return Double.isFinite(waterLevel)&&waterLevel>surface;}
    }
    public record Cut(String id,double x,double z,double floor,double radius,double axis,double ellipticity,double slope,CirqueMorphology.Shape morphology) {
        public Cut(String id,double x,double z,double floor,double radius,double axis,double ellipticity,double slope){
            this(id,x,z,floor,radius,axis,ellipticity,slope,CirqueMorphology.neutral());
        }
        public Cut {
            if(morphology==null||!Double.isFinite(radius)||radius<=0||!Double.isFinite(ellipticity)||ellipticity<=0
                    ||!Double.isFinite(slope)||slope<=0)throw new IllegalArgumentException("Invalid cirque host geometry");
        }
        double value(double px,double pz){
            double dx=px-x,dz=pz-z;
            double u=(Math.cos(axis)*dx+Math.sin(axis)*dz)/radius,v=(-Math.sin(axis)*dx+Math.cos(axis)*dz)/radius;
            return floor+morphology.height(u,v,radius,ellipticity,slope);
        }
    }
    public record Deposit(String id,double x,double z,double axis,double length,double width,double thickness,Cover cover,DepositShape shape,DepositGeometry morphology) {
        public Deposit{
            if(((shape==DepositShape.RELICT_TONGUE||shape==DepositShape.MORAINE_REMNANT||shape==DepositShape.TILL_COVER)&&morphology==null)||(morphology!=null&&morphology.shape()!=shape))
                throw new IllegalArgumentException("Module geometry does not match deposition process");
        }
        public <T extends DepositGeometry> T geometry(Class<T> type){return type.cast(morphology);}
        public Deposit(String id,double x,double z,double axis,double length,double width,double thickness,Cover cover,DepositShape shape){this(id,x,z,axis,length,width,thickness,cover,shape,null);}
        public Deposit(String id,double x,double z,double axis,double length,double width,double thickness,Cover cover){this(id,x,z,axis,length,width,thickness,cover,DepositShape.ELLIPTIC);}
        double addition(double px,double pz){
            double dx=px-x,dz=pz-z,u=(Math.cos(axis)*dx+Math.sin(axis)*dz)/length,
                    v=(-Math.sin(axis)*dx+Math.cos(axis)*dz)/width;
            if(morphology!=null)return thickness*morphology.weight(u,v);
            if(shape==DepositShape.ANGULAR_BLOCK){
                double edge=Math.max(Math.abs(u),Math.abs(v));
                return edge>=1?0:thickness*(1+.12*u-.08*v)*Math.min(1,(1-edge)/.15);
            }
            if(shape==DepositShape.TALUS_FAN||shape==DepositShape.SCREE_APRON){
                if(Math.abs(u)>=1)return 0;
                double spread=shape==DepositShape.TALUS_FAN?.675+.325*u:1;
                double transverse=v/spread;if(Math.abs(transverse)>=1)return 0;
                return thickness*Math.pow(1-u*u,2)*Math.pow(1-transverse*transverse,2);
            }
            if(shape==DepositShape.MORAINIC_RIDGE){
                if(Math.abs(u)>=1||Math.abs(v)>=1)return 0;
                // Compact crest modulation, not an erosion-gap solver.
                // The positive modulation below does not create actual gaps.
                double crest=1.0+.18*Math.sin(3.1*u+1.7*v)+.10*Math.sin(7.0*u-2.4*v);
                double longitudinal=Math.pow(Math.max(0,1-u*u),.85);
                double cross=Math.pow(Math.max(0,1-Math.abs(v)),1.35);
                double gap=1.0+.22*Math.sin(5.3*u+0.8*Math.sin(2*v));
                return thickness*longitudinal*cross*Math.max(0,crest)*Math.max(0,gap);
            }
            double r=u*u+v*v;
            return r>=1?0:thickness*(1-r)*(1-r);
        }
    }
    public record SmallRock(String id,double x,double z,double axis,double length,double width,double height,boolean erratic,GlacialRockAssemblage.Morphology morphology) {
        public SmallRock(String id,double x,double z,double axis,double length,double width,double height,boolean erratic){
            this(id,x,z,axis,length,width,height,erratic,GlacialRockAssemblage.morphology(id));
        }
        double addition(double px,double pz){
            double dx=px-x,dz=pz-z,u=(Math.cos(axis)*dx+Math.sin(axis)*dz)/length,
                    v=(-Math.sin(axis)*dx+Math.cos(axis)*dz)/width;
            return height*morphology.weight(u,v,erratic);
        }
    }
    public record Outlet(String id,double x0,double z0,double x1,double z1,double h0,double h1,double width,ValleyLongProfile.Grade grade){
        public Outlet(String id,double x0,double z0,double x1,double z1,double h0,double h1,double width){this(id,x0,z0,x1,z1,h0,h1,width,null);}
        public double longitudinalHeight(double t){return lerp(h0,h1,grade==null?t:grade.fraction(t));}
        public double[] point(double t){
            double dx=x1-x0,dz=z1-z0,length=Math.hypot(dx,dz),u=1-t;
            double bend=((id.hashCode()&255)/255.0-.5)*length*.35;
            double cx=(x0+x1)*.5-(length<1?0:dz/length*bend),cz=(z0+z1)*.5+(length<1?0:dx/length*bend);
            return new double[]{u*u*x0+2*u*t*cx+t*t*x1,u*u*z0+2*u*t*cz+t*t*z1};
        }
        double value(double x,double z){
            double dx=x1-x0,dz=z1-z0,length=Math.hypot(dx,dz);
            if(length<1)return h0+100*Math.hypot(x-x0,z-z0)/width;
            double bend=((id.hashCode()&255)/255.0-.5)*length*.35;
            double cx=(x0+x1)*.5-dz/length*bend,cz=(z0+z1)*.5+dx/length*bend;
            double previousX=x0,previousZ=z0,best=Double.POSITIVE_INFINITY,nearest=Double.POSITIVE_INFINITY,nearestAlong=0;
            int samples=grade==null?8:24;
            for(int i=1;i<=samples;i++){
                double t=(double)i/samples,u=1-t,qx=u*u*x0+2*u*t*cx+t*t*x1,qz=u*u*z0+2*u*t*cz+t*t*z1;
                double sx=qx-previousX,sz=qz-previousZ,denom=sx*sx+sz*sz;
                double f=denom<1e-10?0:Math.max(0,Math.min(1,((x-previousX)*sx+(z-previousZ)*sz)/denom));
                double along=(i-1+f)/samples,distance=Math.hypot(x-previousX-f*sx,z-previousZ-f*sz);
                if(grade==null){
                    // The ungraded envelope really does compare every height.
                    double d=distance/(width*(.8+.4*along));
                    best=Math.min(best,longitudinalHeight(along)+90*(Math.sqrt(1+d*d)-1));
                }else if(distance<nearest){nearest=distance;nearestAlong=along;}
                previousX=qx;previousZ=qz;
            }
            // A shaped grade chooses by distance, NOT by height. Keep the exact
            // original hypot comparison and first-segment tie break, then evaluate
            // the selected longitudinal height once instead of on all 24 segments.
            if(grade!=null&&nearest<Double.POSITIVE_INFINITY){
                double d=nearest/(width*(.8+.4*nearestAlong));
                best=longitudinalHeight(nearestAlong)+90*(Math.sqrt(1+d*d)-1);
            }
            return best;
        }
    }
    public record Site(Tile key,long id,double x,double z,Conditions conditions,List<Cut> cuts,
                       List<Outlet> outlets,List<Deposit> deposits,List<SmallRock> rocks,List<CirqueFloorIncision.Slot> slots,CausalGraph.Result causal,CausalGraph.Result valleyCausal,List<MoraineHistory.Plan> moraineHistories) {
        public Site {cuts=List.copyOf(cuts);outlets=List.copyOf(outlets);deposits=List.copyOf(deposits);rocks=List.copyOf(rocks);slots=List.copyOf(slots);moraineHistories=List.copyOf(moraineHistories);}
        public Site(Tile key,long id,double x,double z,Conditions conditions,List<Cut> cuts,List<Outlet> outlets,List<Deposit> deposits,List<SmallRock> rocks,List<CirqueFloorIncision.Slot> slots,CausalGraph.Result causal,CausalGraph.Result valleyCausal){
            this(key,id,x,z,conditions,cuts,outlets,deposits,rocks,slots,causal,valleyCausal,List.of());
        }
    }
    public record Scar(String id,Deposit excavation) {
        public double removal(double x,double z){return excavation.addition(x,z);}
    }
    public record MaterialPlan(List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,
                               List<AccommodationFill.Accepted> fills,List<CausalGraph.Result> fillEvents,
                               List<ShoulderCollapse.Accepted> collapses,List<CausalGraph.Result> collapseEvents,
                               List<TalusAccumulation.Accepted> talus,List<CausalGraph.Result> talusEvents,
                               List<RelictTongue.Accepted> relicts,List<CausalGraph.Result> relictEvents,
                               List<LateralMorainePlacement.Plan> lateralMoraines,List<MoraineRemnants.Plan> moraineRemnants,List<TillCover.Plan> tillCovers,List<GlacialBedHistory.Plan> bedHistories,int inheritedDepositCount,TillFabric.Recipe tillFabric,MaterialLedger.Snapshot ledger,int sourceColumns,ErosionChronology.Budget erosion) {
        public MaterialPlan { deposits=List.copyOf(deposits);erratics=List.copyOf(erratics);scars=List.copyOf(scars);fills=List.copyOf(fills);fillEvents=List.copyOf(fillEvents);collapses=List.copyOf(collapses);collapseEvents=List.copyOf(collapseEvents);talus=List.copyOf(talus);talusEvents=List.copyOf(talusEvents);relicts=List.copyOf(relicts);relictEvents=List.copyOf(relictEvents);lateralMoraines=List.copyOf(lateralMoraines);moraineRemnants=List.copyOf(moraineRemnants);tillCovers=List.copyOf(tillCovers);bedHistories=List.copyOf(bedHistories);if(inheritedDepositCount<0||inheritedDepositCount>deposits.size())throw new IllegalArgumentException("Invalid material deposition boundary"); }
    }
    public record InfillObservation(String id,String parent,AccommodationFill.Kind kind,int x,int z,
                                    int visibleColumns,int wetColumns,int shallowColumns,int infilledWetColumns,
                                    double thickness,double waterDepth,boolean qualified) {}

    /** Classifies the composed host, not merely an accepted sediment intent.
     * A shallow lake needs a shallow majority AND a substantial sediment floor. */
    public synchronized InfillObservation observeInfill(AccommodationFill.Accepted fill){
        var b=fill.body();var known=infillObservations.get(b.id());if(known!=null)return known;Lake lake=null;
        int rx=(int)Math.floor(b.x()/SIZE),rz=(int)Math.floor(b.z()/SIZE);
        if(b.kind()==AccommodationFill.Kind.BASIN)lake=lakes(rx,rz).stream().filter(l->l.id.equals(b.parent())).findFirst().orElse(null);
        int visible=0,wet=0,shallow=0,filledWet=0,bestX=0,bestZ=0;double max=0,bestWater=Double.NaN;
        if(lake!=null)for(int iz=0;iz<lake.width;iz++)for(int ix=0;ix<lake.width;ix++){
            int x=lake.minX+ix,z=lake.minZ+iz;if(!lake.contains(x,z))continue;
            double depth=lake.level-dryHeight(x,z);if(depth<1)continue;wet++;if(depth<=8)shallow++;
        }
        var bounds=b.bounds();
        for(int z=(int)bounds.minZ();z<=bounds.maxZ();z++)for(int x=(int)bounds.minX();x<=bounds.maxX();x++){
            double thickness=b.addition(x,z);if(thickness<=0)continue;
            Dry actual=dry(x,z,true,true);
            if(actual.materials.isEmpty()||!actual.materials.getLast().sourceId().equals(b.id()))continue;
            double water=lake!=null&&lake.contains(x,z)?lake.level-actual.height:Double.NaN;
            // Actual sediment-covered lake bed and thick display witnesses
            // are different measurements. A visible thin top layer still
            // belongs to this fill; it cannot itself satisfy the >=2 / 64
            // substantial-column requirement below.
            if(Double.isFinite(water)&&water>=1)filledWet++;
            if(thickness<2)continue;
            visible++;
            boolean suitable=b.kind()==AccommodationFill.Kind.TROUGH?nearestValley(x,z).distance()<=64:water>=1&&water<=8;
            if(suitable&&thickness>max){max=thickness;bestX=x;bestZ=z;bestWater=water;}
        }
        boolean qualified=visible>=64&&max>=2;
        if(b.kind()==AccommodationFill.Kind.BASIN)qualified&=wet>0&&filledWet>=64&&filledWet>=.25*wet&&shallow>=.5*wet;
        if(qualified){Sample actual=sample(bestX,bestZ);
            qualified=b.kind()==AccommodationFill.Kind.TROUGH?!actual.wet():actual.wet()&&actual.waterLevel-actual.surface>=1&&actual.waterLevel-actual.surface<=8;
        }
        var observed=new InfillObservation(b.id(),b.parent(),b.kind(),bestX,bestZ,visible,wet,shallow,filledWet,max,bestWater,qualified);
        infillObservations.put(b.id(),observed);if(infillObservations.size()>512)infillObservations.remove(infillObservations.keySet().iterator().next());
        return observed;
    }
    public static final class Lake {
        private final String id;
        private final int minX,minZ,width;
        private final StaticBasinSolver.Result result;
        private final double level;
        private final BitSet wet;
        private final BitSet ice;
        private final BitSet iceProtected;
        private final LakeIcePlan.Plan icePlan;
        private final double centerX,centerZ;
        private final StaticFractureNetwork.Geometry fractures;
        private final StaticFractureNetwork.Filled underground;
        private final StaticBasinFractures.Decision fractureDecision;
        private final double recharge;
        private final StaticBasinSolver.BlockWater blockWater;
        private final StaticBasinSolver.Cell waterAnchor;
        private final BasinMorphologyObservation.Observation morphology;
        private Lake(String id,int minX,int minZ,int width,StaticBasinSolver.Result result,StaticBasinSolver.Grid grid,double x,double z,
                     StaticFractureNetwork.Geometry fractures,StaticFractureNetwork.Filled underground,double recharge,
                     BasinMorphologyObservation.Observation morphology,LakeIcePlan.Plan icePlan,BitSet iceProtected,StaticBasinFractures.Decision fractureDecision){
            this.id=id;this.minX=minX;this.minZ=minZ;this.width=width;this.result=result;centerX=x;centerZ=z;
            blockWater=StaticBasinSolver.realizeBlocks(grid,result);
            level=blockWater.hasWater()?blockWater.firstAirY():Double.NaN;
            wet=blockWater.columns();
            this.icePlan=icePlan;this.ice=icePlan.snapshot().ice();this.iceProtected=(BitSet)iceProtected.clone();
            waterAnchor=blockWater.hasWater()?grid.position(blockWater.anchor()):null;
            this.fractures=fractures;this.underground=underground;this.recharge=recharge;
            this.fractureDecision=fractureDecision;
            this.morphology=morphology;
        }
        public String id(){return id;}
        public StaticBasinSolver.State state(){return result.state();}
        public double level(){return level;}
        public double x(){return centerX;}
        public double z(){return centerZ;}
        public double spill(){return result.spillLevel();}
        public boolean contains(int x,int z){int dx=x-minX,dz=z-minZ;return dx>=0&&dz>=0&&dx<width&&dz<width&&wet.get(dz*width+dx);}
        public boolean containsIce(int x,int z){int dx=x-minX,dz=z-minZ;return dx>=0&&dz>=0&&dx<width&&dz<width&&ice.get(dz*width+dx);}
        public boolean iceProtected(int x,int z){int dx=x-minX,dz=z-minZ;return dx>=0&&dz>=0&&dx<width&&dz<width&&iceProtected.get(dz*width+dx);}
        public LakeIcePlan.Plan icePlan(){return icePlan;}
        public List<StaticBasinSolver.Cell> iceCells(){
            var cells=new ArrayList<StaticBasinSolver.Cell>();
            for(int i=ice.nextSetBit(0);i>=0;i=ice.nextSetBit(i+1))cells.add(new StaticBasinSolver.Cell(minX+i%width,minZ+i/width));
            return List.copyOf(cells);
        }
        public List<StaticBasinSolver.Cell> outletPath(){return result.outletPath();}
        public int wetCells(){return wet.cardinality();}
        /** Exact immutable block-water footprint; audit sampling must not assume
         * that a narrow or offset remnant intersects a fixed six-block lattice. */
        public List<StaticBasinSolver.Cell> waterCells(){
            var cells=new ArrayList<StaticBasinSolver.Cell>();
            for(int i=wet.nextSetBit(0);i>=0;i=wet.nextSetBit(i+1))cells.add(new StaticBasinSolver.Cell(minX+i%width,minZ+i/width));
            return List.copyOf(cells);
        }
        public StaticFractureNetwork.Geometry fractures(){return fractures;}
        public StaticFractureNetwork.Filled underground(){return underground;}
        public StaticBasinFractures.Decision fractureDecision(){return fractureDecision;}
        public double recharge(){return recharge;}
        public double groundOutflow(){return result.groundwaterOutflow();}
        public double surfaceOutflow(){return result.surfaceOutflow();}
        public boolean hasBlockWater(){return blockWater.hasWater();}
        public long waterBlockCount(){return blockWater.waterBlocks();}
        public double modelWaterLevel(){return result.waterLevel();}
        public StaticBasinSolver.Cell waterAnchor(){return waterAnchor;}
        public BasinMorphologyObservation.Observation morphology(){return morphology;}
    }
    private record Dry(double height,Cover cover,List<MaterialLayer> materials,double bedrockHeight) {}
    private static final CausalGraph.Key<Double> ROCK=new CausalGraph.Key<>("geolab:rock_resistance",Double.class,CausalGraph.Unit.RATIO);
    private static final CausalGraph.Key<Double> ICE=new CausalGraph.Key<>("geolab:ancient_ice",Double.class,CausalGraph.Unit.RATIO);
    private static final CausalGraph.Key<Cut> CUT=new CausalGraph.Key<>("geolab:cirque_cut",Cut.class,CausalGraph.Unit.NONE);
    private static final CausalGraph CIRQUE_COMPILER=createCompiler();
    private final long seed;
    private final String profile;
    private final FiveScaleAtlas atlas;
    private final DrainageGeometry drainage;
    private final StaticSnowPlan snow;
    private final LinkedHashMap<Tile,Site> sites=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Tile,MaterialPlan> materialPlans=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<String,InfillObservation> infillObservations=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Tile,ResidualRidgeNetwork.Plan> ridgePlans=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Tile,PeakCrown.Plan> peakPlans=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Tile,Overdeepening.Plan> overdeepeningPlans=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<CirqueFloorIncision.Slot,CirqueFloorIncision.Realization> floorAbrasionFields=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Tile,List<Lake>> lakes=new LinkedHashMap<>(64,.75f,true);
    private final LinkedHashMap<Tile,List<NearestLandformSearch.Target>> targetCache=new LinkedHashMap<>(64,.75f,true);
    private final LinkedHashMap<String,IcePatchObservation.Observation> iceObservations=new LinkedHashMap<>(64,.75f,true);
    private final LinkedHashMap<Tile,List<MoraineObservation.Compiled>> moraineObservations=new LinkedHashMap<>(64,.75f,true);
    private final LinkedHashMap<Tile,List<TillCoverObservation.Compiled>> tillCoverObservations=new LinkedHashMap<>(64,.75f,true);
    private final LinkedHashMap<Tile,InheritedSpurPlan.Plan> inheritedSpurs=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Tile,List<TruncatedSpur.Compiled>> observedSpurs=new LinkedHashMap<>(64,.75f,true);
    private final LinkedHashMap<Tile,PeakCrown.Observation> observedPeaks=new LinkedHashMap<>(64,.75f,true);
    private static final int SITE_CACHE=512,LAKE_CACHE=128,SIZE=768,LAKE_RADIUS=64;

    public ScientificTerrainV3(long seed,String profile){this(seed,profile,new FiveScaleAtlas(seed,Grid.world()));}
    public ScientificTerrainV3(long seed,String profile,FiveScaleAtlas atlas){
        if(!Set.of("typical_landscape","horn_peak","u_valley","talus_rock_glacier","ridge_labyrinth","cirque_lake").contains(profile))
            throw new IllegalArgumentException("Unknown scientific profile "+profile);
        this.seed=seed;this.profile=profile;this.atlas=atlas;drainage=new DrainageGeometry(atlas);
        snow=new StaticSnowPlan(seed,this::dryHeight,(x,z)->StaticSnowPlan.climate(seed,x,z,atlas.conditions(x,z).modernSnow()),
                this::snowWet,WindSnowTransport.Settings.sparseAlpine(),this);
        if(atlas.grid().tileSize()!=WORLD_CELL)throw new IllegalArgumentException("Production terrain requires 768-block landform scope");
    }
    public FiveScaleAtlas atlas(){return atlas;}
    public DrainageGeometry drainage(){return drainage;}
    public String profile(){return profile;}
    public long seed(){return seed;}
    public StaticSnowPlan snow(){return snow;}

    public synchronized Site site(int rx,int rz){
        Tile key=new Tile(rx,rz);Site cached=sites.get(key);if(cached!=null)return cached;
        long id=hash(rx,rz,73);
        double x=(double)rx*SIZE+65+115*unit(id),z=(double)rz*SIZE+65+115*unit(mix(id));
        Conditions c=atlas.conditions(x,z);
        double base=nearestValley(x,z).bed();
        double angle=c.structuralAxis()+unit(mix(id+17))*.5;
        int count=c.ancientIce()<.35?0:3+(unit(mix(id+2))<.3?1:0);
        // Profile weights affect eligible local recipes, never a new climate world.
        if(profile.equals("horn_peak")||profile.equals("ridge_labyrinth"))count=Math.max(3,count);
        List<CausalGraph.Event> events=new ArrayList<>();
        String owner="geolab:site/"+rx+"/"+rz;
        Map<CausalGraph.Ref,CausalGraph.External> facts=Map.of(
                new CausalGraph.Ref(owner,"rock"),new CausalGraph.External(ROCK,c.rockResistance()),
                new CausalGraph.Ref(owner,"ice"),new CausalGraph.External(ICE,c.ancientIce()),
                new CausalGraph.Ref(owner,"joints"),new CausalGraph.External(CirqueFloorIncision.JOINTS,c.jointDensity()),
                new CausalGraph.Ref(owner,"strike"),new CausalGraph.External(CirqueFloorIncision.STRIKE,c.jointStrike()));
        for(int i=0;i<count;i++){
            long h=mix(id+101*i+7);double a=angle+2*Math.PI*i/count+(unit(h)-.5)*.3;
            double distance=103+25*unit(mix(h)),cx=x+Math.cos(a)*distance,cz=z+Math.sin(a)*distance;
            double floor=Math.min(150,base+22+16*unit(mix(h+2)));
            double radius=32+20*c.ancientIce()+9*unit(mix(h+3));
            var receivingValley=outwardValley(cx,cz,cx-x,cz-z);
            double basinAxis=Math.atan2(receivingValley.z()-cz,receivingValley.x()-cx);
            CausalGraph.Bounds bounds=new CausalGraph.Bounds(cx-300,-60,cz-300,cx+300,320,cz+300);
            events.add(new CausalGraph.Event(owner+"/cut/"+i,"geolab:cirque_excavation",owner,
                    Map.of("rock",new CausalGraph.Ref(owner,"rock"),"ice",new CausalGraph.Ref(owner,"ice"),
                           "joints",new CausalGraph.Ref(owner,"joints"),"strike",new CausalGraph.Ref(owner,"strike")),
                    Map.of("x",cx,"z",cz,"floor",floor,"radius",radius,"axis",basinAxis,"ellipticity",.78+.35*unit(mix(h+4))),bounds,1));
            if(i<2)events.add(new CausalGraph.Event(owner+"/floor_slot/"+i,"geolab:directional_floor_incision",owner,
                    Map.of("parent",new CausalGraph.Ref(owner+"/cut/"+i,"cut"),"ice",new CausalGraph.Ref(owner,"ice"),
                           "joints",new CausalGraph.Ref(owner,"joints"),"strike",new CausalGraph.Ref(owner,"strike")),
                    Map.of("selection_weight",profile.equals("cirque_lake")?.68:.27,"depth_factor",1.0),bounds,1));
        }
        CausalGraph.Result causal=CIRQUE_COMPILER.evaluate(seed,1,events,facts);
        List<Cut> cuts=new ArrayList<>();
        List<CirqueFloorIncision.Slot> slots=new ArrayList<>();
        for(var entry:causal.events())if(entry.outcome() instanceof CausalGraph.Accepted accepted){
            if(accepted.facts().get("cut") instanceof Cut cut)cuts.add(cut);
            if(accepted.facts().get("slot") instanceof CirqueFloorIncision.Slot slot)slots.add(slot);
        }
        List<Deposit> deposits=new ArrayList<>();
        List<SmallRock> rocks=new ArrayList<>();
        List<Outlet> outlets=new ArrayList<>();
        for(int i=0;i<cuts.size();i++){
            Cut cut=cuts.get(i);long h=mix(id+i*311+59);
            DrainageGeometry.Hit valley=outwardValley(cut.x,cut.z,cut.x-x,cut.z-z);
            double direction=Math.atan2(valley.z()-cut.z,valley.x()-cut.x);
            // Differential excavation retains a low rock threshold. This cuts
            // the host toward its parent valley; it never lifts a bank to hold
            // a prescribed lake. The basin solver decides the resulting water.
            outlets.add(new Outlet(owner+"/outlet/"+i,cut.x,cut.z,valley.x(),valley.z(),
                    cut.floor+cut.morphology.sillRise(),valley.bed(),40+16*unit(mix(h+20))));
            // Independent sibling proposals are not gated by a moraine branch.
            // Only the later material compiler may reject unfunded deposits.
            deposits.addAll(CirqueWallDebris.propose(seed,cut,c));
            rocks.addAll(GlacialRockAssemblage.propose(seed,cut.id(),valley,c).all());
        }
        var valleyPlan=ValleyLongProfile.compile(seed,owner,outlets,c,profile.equals("u_valley")?.78:.34);
        List<MoraineHistory.Plan> histories=new ArrayList<>();
        for(int i=0;i<cuts.size();i++){
            final String routeId=owner+"/outlet/"+i;
            var route=valleyPlan.outlets().stream().filter(o->o.id().equals(routeId)).findFirst().orElseThrow();
            var history=MoraineHistory.plan(seed,owner+"/moraine/"+i,cuts.get(i),route,c);
            histories.add(history);history.proposals().forEach(p->deposits.add(p.body()));
        }
        Site result=new Site(key,id,x,z,c,cuts,valleyPlan.outlets(),deposits,rocks,slots,causal,valleyPlan.causal(),histories);
        sites.put(key,result);if(sites.size()>SITE_CACHE)sites.remove(sites.keySet().iterator().next());return result;
    }

    public double foundation(double x,double z){
        // Shared valleys define the interfluves; no almost-flat high slab with
        // isolated bowls stamped into it. Minima of neighboring valley envelopes
        // leave coherent ridges while preserving every accepted valley floor.
        double height=500,nearDistance=1e9;
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-2;dz<=2;dz++)for(int dx=-2;dx<=2;dx++){
            Cell cell=new Cell(3,new Tile(rx+dx,rz+dz));if(!drainage.graph().contains(cell))continue;
            for(var path:drainage.paths(cell)){
                var near=path.nearest(x,z);double d=near.distance()/(path.width()*1.65);
                height=Math.min(height,near.bed()+80*(Math.sqrt(1+d*d)-1));
                nearDistance=Math.min(nearDistance,near.distance());
            }
        }
        double rough=18*(Math.abs(2*noise(x/83,z/83,91)-1)-.5)+9*(noise(x/29,z/29,93)-.5);
        height+=rough*Math.min(1,nearDistance/65);
        return height>270?270+38*Math.tanh((height-270)/38):height;
    }
    public double bedrock(double x,double z){return dry(x,z,false).height;}
    /** Original macro scaffold remains unchanged. Only accepted local antecedent
     * erosion lowers this pre-ice surface; overlaps compose once by maximum. */
    public double inheritedBed(double x,double z){
        double original=foundation(x,z),removed=0;int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(inside(rx+dx,rz+dz))
            for(var accepted:inheritedSpurs(rx+dx,rz+dz).accepted())removed=Math.max(removed,accepted.candidate().removal(x,z));
        return original-removed;
    }
    public synchronized InheritedSpurPlan.Plan inheritedSpurs(int rx,int rz){
        var key=new Tile(rx,rz);var existing=inheritedSpurs.get(key);if(existing!=null)return existing;
        var plan=InheritedSpurPlan.compile(seed,site(rx,rz),this::foundation,this::glacialBedBeforeSpurs);
        inheritedSpurs.put(key,plan);if(inheritedSpurs.size()>SITE_CACHE)inheritedSpurs.remove(inheritedSpurs.keySet().iterator().next());return plan;
    }
    public double glacialBedBeforeSpurs(double x,double z){return retainedRockHost(x,z,null,false);}
    public double dryHeight(double x,double z){return dry(x,z,true).height;}

    /** Bed after ancient ice, before rockfall and sediment. Never asks for
     * material plans, so neighboring source measurement cannot recurse into
     * neighboring material compilation. Bedrock remnants are retained rock,
     * capped by the pre-erosion foundation, not newly deposited rock. */
    public double glacialBed(double x,double z){
        double host=glacialBedBeforeSlots(x,z),removal=0;
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            if(!inside(rx+dx,rz+dz))continue;
            Site s=site(rx+dx,rz+dz);
            // Plans are compiled only near a possible support, not for every
            // remote height query in the owner neighborhood.
            boolean nearby=false;
            for(int i=0;i<Math.min(2,s.cuts.size());i++){
                if(Overdeepening.mayAffect(s.cuts.get(i),x,z)){nearby=true;break;}
            }
            Overdeepening.Plan broad=nearby?overdeepenings(rx+dx,rz+dz):null;
            if(broad!=null)for(var basin:broad.basins())removal=Math.max(removal,basin.removal(x,z));
            for(var slot:s.slots){
                // A selected whole-floor process owns its floor. Do not debit a
                // second narrow excavation into the same broad process footprint.
                if(broad!=null&&broad.basins().stream().anyMatch(b->b.shape().parent().id().equals(slot.parent().id())))continue;
                removal=Math.max(removal,floorIncisionRemoval(slot,x,z));
            }
        }
        return host-Math.min(removal,Math.max(0,host+48));
    }

    /** Same spatial host accommodation as a broad basin, with a local budget.
     * Compilation reads only the pre-excavation bed, never lakes/materials or
     * neighboring abrasion plans. It therefore cannot recursively compile itself. */
    public synchronized double floorIncisionRemoval(CirqueFloorIncision.Slot slot,double x,double z){
        var b=slot.bounds();if(x<b.minX()||x>b.maxX()||z<b.minZ()||z>b.maxZ())return 0;
        return floorIncisionRealization(slot).field().removal(x,z);
    }
    public synchronized CirqueFloorIncision.Realization floorIncisionRealization(CirqueFloorIncision.Slot slot){
        var field=floorAbrasionFields.get(slot);
        if(field==null){field=CirqueFloorIncision.realize(seed,slot,this::glacialBedBeforeSlots);floorAbrasionFields.put(slot,field);
            if(floorAbrasionFields.size()>128)floorAbrasionFields.remove(floorAbrasionFields.keySet().iterator().next());}
        return field;
    }

    public synchronized Overdeepening.Plan overdeepenings(int rx,int rz){
        Tile key=new Tile(rx,rz);var cached=overdeepeningPlans.get(key);if(cached!=null)return cached;
        Site s=site(rx,rz);List<Overdeepening.Candidate> candidates=new ArrayList<>();
        if(s.conditions.ancientIce()>=.45)for(int i=0;i<Math.min(2,s.cuts.size());i++){
            Cut cut=s.cuts.get(i);var parent=s.outlets.stream().filter(o->o.x0==cut.x&&o.z0==cut.z).findFirst().orElse(null);
            if(parent==null)continue;
            // Morphology is a private independent stream. Global terrain and
            // modern snow supply are not rerolled when this module is added.
            long h=hash(rx,rz,503+i*47L);int k=(int)Math.floor(unit(h)*3);
            var kind=Overdeepening.Kind.values()[k];
            Overdeepening.candidateIfApplicable(cut.id+"/overdeepening",cut,parent,kind,
                    s.conditions.ancientIce(),s.conditions.rockResistance(),this::glacialBedBeforeSlots)
                    .ifPresent(candidates::add);
        }
        var plan=Overdeepening.compile(seed,"geolab:site/"+rx+"/"+rz,candidates,profile.equals("cirque_lake")?.72:.28);
        overdeepeningPlans.put(key,plan);if(overdeepeningPlans.size()>128)overdeepeningPlans.remove(overdeepeningPlans.keySet().iterator().next());
        return plan;
    }

    /** Crown first: residual arms must inherit the changed summit, not an erased junction. */
    public double glacialBedBeforeRidges(double x,double z){
        double height=glacialBedBeforePeaks(x,z),removal=0;
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(inside(rx+dx,rz+dz)){
            Site s=site(rx+dx,rz+dz);
            if(Math.abs(s.x-x)<=170&&Math.abs(s.z-z)<=170)
                removal=Math.max(removal,peaks(rx+dx,rz+dz).recipe().removal(x,z,height));
        }
        return height-removal;
    }

    public synchronized PeakCrown.Plan peaks(int rx,int rz){
        Tile key=new Tile(rx,rz);var cached=peakPlans.get(key);if(cached!=null)return cached;
        var plan=PeakCrown.compile(seed,site(rx,rz),this::glacialBedBeforePeaks,profile.equals("horn_peak")?.75:.4);
        peakPlans.put(key,plan);if(peakPlans.size()>SITE_CACHE)peakPlans.remove(peakPlans.keySet().iterator().next());return plan;
    }

    public double glacialBedBeforeSlots(double x,double z){
        double height=glacialBedBeforeRidges(x,z),removal=0;
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(inside(rx+dx,rz+dz))
            for(var arm:ridges(rx+dx,rz+dz).arms())removal=Math.max(removal,arm.removal(x,z,height));
        return height-removal;
    }

    public synchronized ResidualRidgeNetwork.Plan ridges(int rx,int rz){
        Tile key=new Tile(rx,rz);var existing=ridgePlans.get(key);if(existing!=null)return existing;
        var plan=ResidualRidgeNetwork.compile(seed,site(rx,rz),this::glacialBedBeforeRidges,profile.equals("ridge_labyrinth")?.9:profile.equals("typical_landscape")?.55:.42);
        ridgePlans.put(key,plan);if(ridgePlans.size()>SITE_CACHE)ridgePlans.remove(ridgePlans.keySet().iterator().next());return plan;
    }

    /** Unshaped cirque/valley host. Crown compilation cannot query itself or material plans. */
    public double glacialBedBeforePeaks(double x,double z){
        return retainedRockHost(x,z,null);
    }

    private double retainedRockHost(double x,double z,String omitted){
        return retainedRockHost(x,z,omitted,true);
    }
    private double retainedRockHost(double x,double z,String omitted,boolean useInherited){
        double foundation=useInherited?inheritedBed(x,z):foundation(x,z),height=foundation;
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            if(!inside(rx+dx,rz+dz))continue;
            Site s=site(rx+dx,rz+dz);
            for(Cut cut:s.cuts)height=Math.min(height,cut.value(x,z));
            for(Outlet outlet:s.outlets)height=Math.min(height,outlet.value(x,z));
        }
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            if(!inside(rx+dx,rz+dz))continue;Site s=site(rx+dx,rz+dz);
            for(SmallRock rock:s.rocks)if(!rock.erratic&&!rock.id.equals(omitted))height=Math.min(foundation,height+rock.addition(x,z));
        }
        return height;
    }

    public GlacialRockAssemblage.Observation observeRemnant(SmallRock rock){
        return GlacialRockAssemblage.observe(rock,(x,z)->retainedRockHost(x,z,rock.id),this::glacialBedBeforePeaks,
                this::bedrock,this::dryHeight,this::snowWet);
    }

    private Dry dry(double x,double z,boolean sediment){
        return dry(x,z,sediment,false);
    }

    public List<MaterialLayer> materialLayers(int x,int z){return dry(x,z,true,true).materials;}

    private Dry dry(double x,double z,boolean sediment,boolean collectLayers){
        double height=glacialBed(x,z);Cover cover=Cover.ROCK;
        List<MaterialLayer> layers=collectLayers?new ArrayList<>():List.of();
        List<MaterialPlan> neighborhood=new ArrayList<>(9);
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            if(!inside(rx+dx,rz+dz))continue;
            MaterialPlan material=materials(rx+dx,rz+dz);
            neighborhood.add(material);
            for(Scar scar:material.scars)height-=scar.removal(x,z);
        }
        double bedrockHeight=height;
        // Global stage order across owners, not "all stages of owner A then
        // owner B": antecedent material -> accommodation fill -> younger
        // surface processes. This matches the hosts used during planning.
        if(sediment)for(int stage=0;stage<3;stage++)for(MaterialPlan material:neighborhood){
            if(stage==1)for(var fill:material.fills){var b=fill.body();double add=b.addition(x,z);if(add>0){
                double before=height;height+=add;if(Math.floor(height)>Math.floor(before))cover=Cover.SEDIMENT;
                if(collectLayers)appendLayer(layers,b.id(),before,height,Cover.SEDIMENT);
            }}
            if(stage!=1)for(int i=stage==0?0:material.inheritedDepositCount;i<(stage==0?material.inheritedDepositCount:material.deposits.size());i++){
                Deposit d=material.deposits.get(i);double add=d.addition(x,z);if(add>0){
                double before=height;height+=add;
                if(Math.floor(height)>Math.floor(before))cover=d.cover;
                if(collectLayers)appendLayer(layers,d.id,before,height,d.cover,d.cover==Cover.TILL?material.tillFabric:null);
            }}
            if(stage==0)for(SmallRock r:material.erratics){double add=r.addition(x,z);if(add>0){
                double before=height;height+=add;
                if(Math.floor(height)>Math.floor(before))cover=Cover.ERRATIC;
                if(collectLayers)appendLayer(layers,r.id,before,height,Cover.ERRATIC);
            }}
        }
        return new Dry(height,cover,List.copyOf(layers),bedrockHeight);
    }

    static void appendLayer(List<MaterialLayer> layers,String source,double before,double after,Cover cover){
        appendLayer(layers,source,before,after,cover,null);
    }
    static void appendLayer(List<MaterialLayer> layers,String source,double before,double after,Cover cover,TillFabric.Recipe recipe){
        if(!Double.isFinite(before)||!Double.isFinite(after)||after<before)throw new IllegalArgumentException("Invalid material heights");
        int low=(int)Math.floor(before)+1,high=(int)Math.floor(after);
        if(low<=high)layers.add(new MaterialLayer(source,low,high,cover,recipe));
    }

    /** Compiles all material consumers in an owner atomically. Ice credits use
     * disjoint, owner-clipped, one-block columns actually removed by the full
     * neighboring ice geometry, not an event's requested maximum cut volume.
     * Only a conservative subset of the available ice-eroded source is booked.
     * The remaining unbooked erosion is outside this local sediment model. */
    public synchronized MaterialPlan materials(int rx,int rz){
        Tile key=new Tile(rx,rz);MaterialPlan cached=materialPlans.get(key);if(cached!=null)return cached;
        Site s=site(rx,rz);MaterialLedger ledger=new MaterialLedger();
        List<Deposit> deposits=new ArrayList<>();List<SmallRock> erratics=new ArrayList<>();List<Scar> scars=new ArrayList<>();
        String iceSource="geolab:material/"+rx+"/"+rz+"/ice";
        Set<Long> booked=new java.util.HashSet<>();double iceSolid=0,historicalExport=0,totalEroded=0;
        TillFabric.SourceMix tillMix=new TillFabric.SourceMix();
        int ownerX=rx*SIZE,ownerZ=rz*SIZE;
        for(Cut cut:s.cuts){
            int cx=(int)Math.floor(cut.x),cz=(int)Math.floor(cut.z);
            for(int z=Math.max(ownerZ,cz-16);z<=Math.min(ownerZ+SIZE-1,cz+16);z++)
                for(int x=Math.max(ownerX,cx-16);x<=Math.min(ownerX+SIZE-1,cx+16);x++){
                    long column=((long)x<<32)^(z&0xffffffffL);if(!booked.add(column))continue;
                    var chronology=new ErosionChronology.Column(foundation(x,z),inheritedBed(x,z),glacialBed(x,z));
                    double removed=chronology.iceSupply();historicalExport+=chronology.historicalExport();totalEroded+=chronology.total();
                    iceSolid+=removed;
                    if(removed>0){
                        var sourceConditions=atlas.conditions(x,z);
                        tillMix.add(removed,sourceConditions.rockResistance(),sourceConditions.jointDensity(),sourceConditions.ancientIce());
                    }
                }
        }
        ledger.credit(new MaterialLedger.Source(iceSource,"geolab:glacial_excavation",iceSolid));
        TillFabric.Recipe tillFabric=tillMix.finish(seed,iceSource);
        List<LateralMorainePlacement.Plan> lateralMoraines=new ArrayList<>();
        List<MoraineRemnants.Plan> moraineRemnants=new ArrayList<>();
        Map<String,MoraineHistory.Proposal> moraineParents=new LinkedHashMap<>();
        for(var history:s.moraineHistories)for(var proposal:history.proposals())moraineParents.put(proposal.id(),proposal);
        List<Deposit> supported=new ArrayList<>();
        List<TillCover.Plan> tillCovers=new ArrayList<>();
        List<GlacialBedHistory.Plan> bedHistories=new ArrayList<>();
        // Retained bed covers and margin ridges are separate children of the
        // same history. Covers precede ridges in the material stack and compete
        // for the SAME measured ice supply; no new credit or universal blanket.
        if(iceSolid>0)for(var history:s.moraineHistories)if(history.snapshot().isPresent()){
            var plan=TillCover.plan(seed,history.snapshot().orElseThrow(),this::glacialBed);
            tillCovers.add(plan);plan.proposal().ifPresent(p->supported.add(p.body()));
        }
        // A bed cover does not require a reconstructed ice margin or a long
        // potential water route. These independent cut-floor children debit
        // the SAME owner ice source alongside route covers and margin ridges.
        if(iceSolid>0)for(var cut:s.cuts){
            var bed=GlacialBedHistory.plan(seed,cut,s.conditions.ancientIce(),s.conditions.sedimentSupply());
            bedHistories.add(bed);
            if(bed.snapshot().isPresent()){
                var plan=TillCover.plan(seed,bed.snapshot().orElseThrow(),this::glacialBed);
                tillCovers.add(plan);plan.proposal().ifPresent(p->supported.add(p.body()));
            }
        }
        for(Deposit initial:s.deposits){
            Deposit proposed=initial;
            if(LateralMorainePlacement.requested(initial)) {
                var parent=moraineParents.get(initial.id);
                var route=s.outlets.stream().filter(o->parent!=null&&o.id.equals(parent.routeId())).findFirst()
                        .orElseThrow(()->new IllegalStateException("Missing parent route for "+initial.id));
                var placement=LateralMorainePlacement.plan(seed,initial,route,this::glacialBed);
                lateralMoraines.add(placement);
                if(placement.body().isEmpty())continue;
                proposed=placement.body().orElseThrow();
            }
            if(initial.shape==DepositShape.MORAINE_REMNANT) {
                var parent=moraineParents.get(initial.id);
                var route=s.outlets.stream().filter(o->parent!=null&&o.id.equals(parent.routeId())).findFirst()
                        .orElseThrow(()->new IllegalStateException("Missing parent route for "+initial.id));
                var retention=MoraineRemnants.retain(seed,initial,route,this::glacialBed,parent.dissected());
                moraineRemnants.add(retention);
                if(retention.body().isEmpty())continue;
                proposed=retention.body().orElseThrow();
            }
            supported.add(proposed);
        }
        // All supported moraine siblings compete proportionally for the same
        // source. A lexicographically earlier side/history cannot monopolize it.
        double tillDemand=0;
        for(var proposed:supported)if(proposed.cover==Cover.TILL)tillDemand+=sampledVolume(proposed)*(1-.28);
        double tillShare=tillDemand>0?Math.min(1,iceSolid/tillDemand):0;
        for(Deposit proposed:supported){
            double requested=sampledVolume(proposed),accepted;
            if(proposed.cover==Cover.TILL){
                accepted=ledger.allocate(iceSource,proposed.id,requested*tillShare,.28);
            }else{
                Deposit excavation=findRockfallSource(s,proposed,scars);
                if(excavation==null)continue;
                String source=proposed.id+"/source";
                double removed=sampledVolume(excavation);
                double sourceVolume=Math.min(removed,requested*(1-.35));
                ledger.credit(new MaterialLedger.Source(source,"geolab:jointed_rockfall",sourceVolume));
                accepted=ledger.allocate(source,proposed.id,requested,.35);
                if(accepted<=0)continue;
                // Remove exactly the rock actually allocated. Do not leave an
                // oversized unexplained scar when the deposit request is small.
                double allocatedSolid=accepted*(1-.35);
                scars.add(new Scar(source,scaled(excavation,allocatedSolid/removed)));
            }
            if(requested>0&&accepted>0)deposits.add(scaled(proposed,accepted/requested));
        }
        for(SmallRock proposed:s.rocks)if(proposed.erratic){
            boolean overlapsRemnant=false;
            // A neighboring cirque may own the same valley shoulder. Independent
            // proposal streams must not stack transported blocks onto its remnant.
            int px=(int)Math.floor(proposed.x/SIZE),pz=(int)Math.floor(proposed.z/SIZE);
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(inside(px+dx,pz+dz))
                for(SmallRock r:site(px+dx,pz+dz).rocks)if(!r.erratic
                        &&Math.hypot(r.x-proposed.x,r.z-proposed.z)<Math.hypot(r.length,r.width)+Math.hypot(proposed.length,proposed.width)+3)
                    overlapsRemnant=true;
            if(overlapsRemnant)continue;
            double requested=sampledVolume(proposed);
            double accepted=ledger.allocate(iceSource,proposed.id,requested,0);
            if(requested>0&&accepted>0)erratics.add(new SmallRock(proposed.id,proposed.x,proposed.z,proposed.axis,proposed.length,proposed.width,proposed.height*accepted/requested,true,proposed.morphology));
        }
        // Rockfall credit equals actual excavation, not requested capacity.
        // Unallocated ice erosion is retained in the ledger for later transport.
        int inheritedDepositCount=deposits.size();
        List<AccommodationFill.Accepted> fills=new ArrayList<>();List<CausalGraph.Result> fillEvents=new ArrayList<>();
        if(!s.cuts.isEmpty())for(var kind:AccommodationFill.Kind.values())
        for(int parentIndex=0;parentIndex<(kind==AccommodationFill.Kind.BASIN?Math.min(2,s.cuts.size()):1);parentIndex++){
            double selection=kind==AccommodationFill.Kind.BASIN?(profile.equals("cirque_lake")?.8:.3):(profile.equals("u_valley")?.8:.3);
            String fillId="geolab:site/"+s.key.x()+"/"+s.key.z()+"/infill/"+kind.name().toLowerCase(java.util.Locale.ROOT)+(parentIndex==0?"":"/"+parentIndex);
            if(!AccommodationFill.selected(seed,fillId,s.conditions.sedimentSupply(),selection))continue;
            var candidate=infillCandidate(s,kind,s.cuts.get(parentIndex),fillId,deposits,erratics,scars,fills);
            if(candidate==null)continue;
            // Historical completion is private to this depositional event. It
            // does not seek a shallow-water label or guarantee a surviving lake.
            double progress=kind==AccommodationFill.Kind.BASIN?.25+.75*CausalGraph.eventRandom(seed,1,fillId,
                    "geolab:source_limited_infill",fillId+"/settle",1,"depositional_episode",0):1;
            var compiled=AccommodationFill.compile(seed,candidate,s.conditions.sedimentSupply(),selection,progress);fillEvents.add(compiled.causal());
            var fill=compiled.fill();if(fill==null)continue;
            ledger.credit(new MaterialLedger.Source(fill.source().id(),"geolab:reworked_rock_debris",fill.solidVolume()));
            double allocation=ledger.allocate(fill.source().id(),fill.body().id(),fill.bulkVolume(),AccommodationFill.POROSITY);
            if(Math.abs(allocation-fill.bulkVolume())>1e-6)throw new IllegalStateException("Infill source allocation mismatch");
            scars.add(new Scar(fill.source().id(),fill.source()));fills.add(fill);
        }
        List<ShoulderCollapse.Accepted> collapses=new ArrayList<>();List<CausalGraph.Result> collapseEvents=new ArrayList<>();
        double collapseWeight=profile.equals("horn_peak")||profile.equals("talus_rock_glacier")?.72:.3;
        String collapseId="geolab:site/"+rx+"/"+rz+"/shoulder_collapse";
        if(ShoulderCollapse.selected(seed,collapseId,s.conditions.jointDensity(),collapseWeight)){
            var proposal=collapseCandidate(s,collapseId,deposits,erratics,scars,fills);
            if(proposal!=null){
                var compiled=ShoulderCollapse.compile(seed,proposal,s.conditions.jointDensity(),collapseWeight);collapseEvents.add(compiled.causal());
                var accepted=compiled.accepted();
                if(accepted!=null){
                    ledger.credit(new MaterialLedger.Source(accepted.source().id(),"geolab:shoulder_detachment",accepted.solidVolume()));
                    for(var body:accepted.bodies()){
                        double volume=sampledVolume(body),porosity=ShoulderCollapse.porosity(body);
                        double allocated=ledger.allocate(accepted.source().id(),body.id(),volume,porosity);
                        if(Math.abs(allocated-volume)>1e-6)throw new IllegalStateException("Shoulder material debit mismatch");
                        deposits.add(body);
                    }
                    scars.add(new Scar(accepted.source().id(),accepted.source()));collapses.add(accepted);
                }
            }
        }
        List<TalusAccumulation.Accepted> talus=new ArrayList<>();List<CausalGraph.Result> talusEvents=new ArrayList<>();
        String talusId="geolab:site/"+rx+"/"+rz+"/talus_accumulation";
        double talusWeight=profile.equals("talus_rock_glacier")?.85:.45;
        // Local source scars and the settlement budget establish actual supply.
        // A coarse regional supply cutoff must not veto independently funded rock loss.
        if(CausalGraph.eventRandom(seed,1,talusId,"geolab:talus_supply",talusId+"/selection",1,"occupancy",0)<talusWeight){
            var kind=CausalGraph.eventRandom(seed,1,talusId,"geolab:talus_supply",talusId+"/selection",1,"source_distribution",0)<.5?TalusAccumulation.Kind.CONE:TalusAccumulation.Kind.APRON;
            var candidate=talusCandidate(s,talusId,kind,deposits,erratics,scars,fills);
            if(candidate!=null){
                var compiled=TalusAccumulation.compile(seed,candidate);talusEvents.add(compiled.causal());var accepted=compiled.accepted();
                if(Boolean.getBoolean("geolab.talus.diagnostics"))System.out.printf("TALUS_SETTLEMENT id=%s kind=%s accepted=%s outcome=%s%n",
                        talusId,kind,accepted!=null,accepted!=null?"accepted":compiled.causal().events().getLast().outcome());
                if(accepted!=null){
                    // One composite credit retains separately named source components;
                    // components are NOT credited again as new material.
                    String supply=accepted.id()+"/source";
                    Map<String,Double> components=new LinkedHashMap<>();for(var f:accepted.feeders())components.put(f.source().id(),sampledVolume(f.source()));
                    ledger.credit(new MaterialLedger.Source(supply,"geolab:routed_talus_supply",accepted.solid(),components));
                    double allocated=ledger.allocate(supply,accepted.body().id(),accepted.bulk(),TalusAccumulation.POROSITY);
                    if(Math.abs(allocated-accepted.bulk())>1e-6)throw new IllegalStateException("Talus debit mismatch");
                    for(var feeder:accepted.feeders())scars.add(new Scar(feeder.source().id(),feeder.source()));
                    deposits.add(accepted.body());talus.add(accepted);
                }
            }
        }
        List<RelictTongue.Accepted> relicts=new ArrayList<>();List<CausalGraph.Result> relictEvents=new ArrayList<>();
        String relictId="geolab:site/"+rx+"/"+rz+"/relict_tongue";
        if(CausalGraph.eventRandom(seed,1,relictId,"geolab:historical_freezing",relictId,1,"occupancy",0)<(profile.equals("talus_rock_glacier")?.8:.3)){
            var candidate=relictCandidate(s,relictId,deposits,erratics,scars,fills);
            if(candidate!=null){var compiled=RelictTongue.compile(seed,candidate);relictEvents.add(compiled.causal());var accepted=compiled.accepted();
                if(accepted!=null){
                    ledger.credit(new MaterialLedger.Source(accepted.feeder().source().id(),"geolab:historical_creep_supply",accepted.solid()));
                    double allocated=ledger.allocate(accepted.feeder().source().id(),accepted.body().id(),accepted.bulk(),RelictTongue.POROSITY);
                    if(Math.abs(allocated-accepted.bulk())>1e-6)throw new IllegalStateException("Relict material debit mismatch");
                    scars.add(new Scar(accepted.feeder().source().id(),accepted.feeder().source()));deposits.add(accepted.body());relicts.add(accepted);
                }
            }
        }
        MaterialPlan result=new MaterialPlan(deposits,erratics,scars,fills,fillEvents,collapses,collapseEvents,talus,talusEvents,relicts,relictEvents,lateralMoraines,moraineRemnants,tillCovers,bedHistories,inheritedDepositCount,tillFabric,ledger.snapshot(),booked.size(),new ErosionChronology.Budget(booked.size(),historicalExport,iceSolid,totalEroded));
        materialPlans.put(key,result);if(materialPlans.size()>SITE_CACHE)materialPlans.remove(materialPlans.keySet().iterator().next());return result;
    }

    private RelictTongue.Candidate relictCandidate(Site s,String id,List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,List<AccommodationFill.Accepted> fills){
        // Reuse bounded source/path discovery, not the cone's morphology or origin.
        // A route suitable for ordinary talus may fail this consumer's root,
        // history or footprint. Continue the SAME bounded search in that case,
        // rather than allowing its first unsuitable candidate to veto all others.
        RelictTongue.Candidate[] selected={null};
        talusCandidate(s,id,TalusAccumulation.Kind.CONE,deposits,erratics,scars,fills,supply->{
            var candidate=relictFromSupply(s,id,deposits,erratics,scars,fills,supply);
            if(candidate==null||RelictTongue.compile(seed,candidate).accepted()==null)return false;
            selected[0]=candidate;return true;
        });
        return selected[0];
    }

    private RelictTongue.Candidate relictFromSupply(Site s,String id,List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,List<AccommodationFill.Accepted> fills,TalusAccumulation.Candidate supply){
        var feeder=supply.feeders().getFirst();var old=supply.body();var route=feeder.route();if(route.size()<40)return null;
        var rooting=route.get(route.size()-25);
        double random=CausalGraph.eventRandom(seed,1,id,"geolab:historical_creep",id,1,"morphology",0);
        var morphology=new RelictTongue.Morphology(.5+.2*random,random<.5?0:.08,(random*2-1)*Math.PI);
        var body=new Deposit(id+"/body",old.x(),old.z(),old.axis(),32,14,10,Cover.RELICT,DepositShape.RELICT_TONGUE,morphology);
        var root=new Deposit(id+"/frozen_root",rooting.x(),rooting.z(),old.axis(),22,15,24,Cover.BLOCKS);
        List<Deposit> reserved=new ArrayList<>(deposits);for(var scar:scars)reserved.add(scar.excavation());
        List<SmallRock> rocks=new ArrayList<>(erratics);rocks.addAll(s.rocks.stream().filter(r->!r.erratic).toList());List<Cut> basins=new ArrayList<>(s.cuts);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if((dx!=0||dz!=0)&&inside(s.key.x()+dx,s.key.z()+dz)){
            var n=site(s.key.x()+dx,s.key.z()+dz);reserved.addAll(n.deposits);rocks.addAll(n.rocks);basins.addAll(n.cuts);
        }
        double floor=s.cuts.stream().mapToDouble(Cut::floor).max().orElse(90)+16,cap=glacialBed(feeder.source().x(),feeder.source().z());
        if(!collapseFootprint(body,s,reserved,rocks,fills,basins,false,floor,cap)||!collapseFootprint(root,s,reserved,rocks,fills,basins,false,floor,cap))return null;
        return new RelictTongue.Candidate(id,supply.parent(),feeder,root,body,RelictTongue.thermal(seed,root.x(),root.z(),rooting.height()));
    }

    private ShoulderCollapse.Candidate collapseCandidate(Site s,String id,List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,List<AccommodationFill.Accepted> fills){
        var crown=PeakCrown.measure(peaks(s.key.x(),s.key.z()),this::glacialBed);
        if(!crown.closed())return null;
        var summit=crown.summit();List<Deposit> reserved=new ArrayList<>(deposits);for(var scar:scars)reserved.add(scar.excavation);
        List<SmallRock> rocks=new ArrayList<>(erratics);rocks.addAll(s.rocks.stream().filter(r->!r.erratic).toList());
        List<Cut> basins=new ArrayList<>(s.cuts);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if((dx!=0||dz!=0)&&inside(s.key.x()+dx,s.key.z()+dz)){
            var neighbor=site(s.key.x()+dx,s.key.z()+dz);reserved.addAll(neighbor.deposits);rocks.addAll(neighbor.rocks);basins.addAll(neighbor.cuts);
        }
        double protectedFloor=s.cuts.stream().mapToDouble(Cut::floor).max().orElse(90)+16;
        for(int ring=0;ring<4;ring++)for(int direction=0;direction<16;direction++){
            double a=s.conditions.structuralAxis()+direction*Math.PI/8,radius=52+16*ring;
            double sx=Math.rint(summit.x()+radius*Math.cos(a)),sz=Math.rint(summit.z()+radius*Math.sin(a)),sh=glacialBed(sx,sz);
            if(sh>summit.height()-8||sh<summit.height()-85)continue;
            double gx=(glacialBed(sx+4,sz)-glacialBed(sx-4,sz))/8,gz=(glacialBed(sx,sz+4)-glacialBed(sx,sz-4))/8,slope=Math.hypot(gx,gz);
            if(slope<.35||slope>2.8)continue;
            double axis=Math.atan2(-gz,-gx),ux=Math.cos(axis),uz=Math.sin(axis);
            var source=new Deposit(id+"/source",sx,sz,axis,14,10,12+10*s.conditions.jointDensity(),Cover.ROCK);
            if(!collapseFootprint(source,s,reserved,rocks,fills,basins,true,protectedFloor,summit.height()))continue;
            List<ShoulderCollapse.Point> route=new ArrayList<>();route.add(new ShoulderCollapse.Point(sx,sz,sh));double previous=sh;
            for(int step=1;step<=192;step++){
                double x=sx+ux*step,z=sz+uz*step;
                if(x<s.key.x()*SIZE+2||x>(s.key.x()+1)*SIZE-2||z<s.key.z()*SIZE+2||z>(s.key.z()+1)*SIZE-2)break;
                boolean occupied=reserved.stream().anyMatch(d->d.addition(x,z)>0)||rocks.stream().anyMatch(d->d.addition(x,z)>0)||fills.stream().anyMatch(f->f.body().addition(x,z)>0);
                if(occupied)break;
                double h=glacialBed(x,z);if(h>previous+.15)break;
                route.add(new ShoulderCollapse.Point(x,z,h));previous=h;
                if(step<48||step%8!=0||sh-h<20)continue;
                double localSlope=Math.hypot((glacialBed(x+4,z)-glacialBed(x-4,z))/8,(glacialBed(x,z+4)-glacialBed(x,z-4))/8);
                if(localSlope>.9)continue;
                var bodies=ShoulderCollapse.scatterBodies(seed,id,x,z,axis,s.conditions.jointDensity());
                if(bodies.isEmpty())continue;
                boolean valid=true;
                for(var body:bodies){
                    if(Math.hypot(body.x-source.x,body.z-source.z)<=Math.hypot(body.length,body.width)+Math.hypot(source.length,source.width)
                            ||!collapseFootprint(body,s,reserved,rocks,fills,basins,false,protectedFloor,sh)){valid=false;break;}
                }
                if(valid)return new ShoulderCollapse.Candidate(id,peaks(s.key.x(),s.key.z()).support().id(),summit,source,bodies,route);
            }
        }
        return null;
    }

    private boolean collapseFootprint(Deposit body,Site s,List<Deposit> reserved,List<SmallRock> rocks,List<AccommodationFill.Accepted> fills,List<Cut> basins,boolean source,double floor,double cap){
        double extent=Math.hypot(body.length,body.width);
        if(body.x-extent<s.key.x()*SIZE+2||body.x+extent>(s.key.x()+1)*SIZE-2||body.z-extent<s.key.z()*SIZE+2||body.z+extent>(s.key.z()+1)*SIZE-2)return false;
        for(var other:reserved)if(Math.hypot(body.x-other.x,body.z-other.z)<extent+Math.hypot(other.length,other.width))return false;
        for(var other:rocks)if(Math.hypot(body.x-other.x,body.z-other.z)<extent+Math.hypot(other.length,other.width))return false;
        for(var fill:fills)if(intersects(fill.body(),body))return false;
        for(int z=(int)Math.floor(body.z-extent);z<=(int)Math.ceil(body.z+extent);z++)for(int x=(int)Math.floor(body.x-extent);x<=(int)Math.ceil(body.x+extent);x++){
            double change=body.addition(x,z);if(change<=0)continue;
            if(!source)for(var basin:basins)if(Math.abs(x-Math.round(basin.x))<=LAKE_RADIUS+4&&Math.abs(z-Math.round(basin.z))<=LAKE_RADIUS+4)return false;
            var valley=nearestValley(x,z);double bed=glacialBed(x,z);
            if(valley.distance()<12)return false;
            if(source){if(bed-change<Math.max(floor,valley.bed()+12))return false;}
            else if(bed+change>cap-8)return false;
        }
        return true;
    }

    private AccommodationFill.Candidate infillCandidate(Site s,AccommodationFill.Kind kind,Cut cut,String id,List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,List<AccommodationFill.Accepted> fills){
        // Every supported basin receives its own source-limited event. The
        // numerical first cut is not a special geological sediment recipient.
        double x=cut.x,z=cut.z,axis=cut.axis,ceiling,slope=0;
        // Basin sediment spreads over the inherited depression footprint,
        // rather than the same small ellipse for every cirque. Source budget
        // still limits depth; expanding area does not import more sediment.
        double length=kind==AccommodationFill.Kind.BASIN?Math.min(56,cut.radius):52,
                width=kind==AccommodationFill.Kind.BASIN?Math.min(52,cut.radius*cut.ellipticity):24;
        AccommodationFill.Weight allowed=(px,pz)->1;
        if(kind==AccommodationFill.Kind.BASIN){
            int cx=(int)Math.round(x),cz=(int)Math.round(z),n=129;double[] heights=new double[n*n];
            if(cx-66<s.key.x()*SIZE||cx+66>(s.key.x()+1)*SIZE||cz-66<s.key.z()*SIZE||cz+66>(s.key.z()+1)*SIZE)return null;
            for(int iz=0;iz<n;iz++)for(int ix=0;ix<n;ix++){
                int px=cx-64+ix,pz=cz-64+iz;double h=glacialBed(px,pz);
                for(var scar:scars)h-=scar.removal(px,pz);
                heights[iz*n+ix]=h;
            }
            var grid=new StaticBasinSolver.Grid(n,n,cx-64,cz-64,1,heights);
            var basin=StaticBasinSolver.solve(grid,grid.index(64,64),grid.boundaryCells(),new StaticBasinSolver.WaterBudget(1,0,cut.floor-20));
            // A shallow inherited depression can receive sediment too. The old
            // eight-block entrance gate selected only deep template bowls and
            // excluded ordinary shallow basins after the continuous-bed rework.
            // The actual positive accommodation, water clearance, measured
            // volume and source route below decide whether filling is possible.
            if(!basin.hasLake())return null;
            // Accommodation ends at the inherited spill, not an arbitrary
            // universal 3.5-block water display depth. Source capacity and the
            // event's static completion fraction decide the surviving water.
            ceiling=basin.spillLevel();
        }else{
            var valley=outwardValley(x,z,x-s.x,z-s.z);axis=Math.atan2(valley.tangentZ(),valley.tangentX());
            x=valley.x()-valley.tangentZ()*23;z=valley.z()+valley.tangentX()*23;
            ceiling=glacialBed(x,z)+8+8*s.conditions.sedimentSupply();
            slope=(glacialBed(x+Math.cos(axis)*40,z+Math.sin(axis)*40)-glacialBed(x-Math.cos(axis)*40,z-Math.sin(axis)*40))/80;
            // Keep every nearby accepted drainage centerline uncovered; this
            // is partial lateral fill, never a transverse embankment.
            allowed=(px,pz)->smooth(Math.max(0,Math.min(1,(nearestValley(px,pz).distance()-10)/12)));
        }
        double centerX=x,centerZ=z;
        List<Site> neighbors=new ArrayList<>();
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if(inside(s.key.x()+dx,s.key.z()+dz))neighbors.add(site(s.key.x()+dx,s.key.z()+dz));
        var landformMask=allowed;
        AccommodationFill.Weight protectedBasins=(px,pz)->{
            double weight=landformMask.at(px,pz);
            for(var neighbor:neighbors)for(var basin:neighbor.cuts){
                if(kind==AccommodationFill.Kind.BASIN&&basin.id.equals(cut.id))continue;
                // A fill must not raise another basin's lower outlet. Preserve
                // its whole solver support, with a smooth exterior apron.
                double outside=Math.max(Math.abs(px-Math.round(basin.x))-LAKE_RADIUS,Math.abs(pz-Math.round(basin.z))-LAKE_RADIUS);
                weight=Math.min(weight,smooth(Math.max(0,Math.min(1,outside/12))));
            }
            return weight;
        };
        AccommodationFill.Bed baseline=(px,pz)->{
            double h=glacialBed(px,pz);
            // This owner's earlier allocation is already known: never route
            // against an unretained mother ridge or a rejected side intent.
            // Neighbor proposals remain conservative reservations to avoid a
            // recursive material compilation across owners.
            for(var neighbor:neighbors){
                for(var d:neighbor.key.equals(s.key)?deposits:neighbor.deposits)h+=d.addition(px,pz);
                for(var r:neighbor.key.equals(s.key)?erratics:neighbor.rocks)if(r.erratic)h+=r.addition(px,pz);
            }
            for(var f:fills)h+=f.body().addition(px,pz);return h;
        };
        var body=AccommodationFill.proposeWeighted(id,cut.id,kind,x,z,axis,length,width,ceiling,slope,40,baseline,protectedBasins);
        // Complete tapered footprints stay inside their owner. Neighbor owners
        // cannot independently spend the same accommodation or excavate this body.
        if(!body.inside(s.key.x()*SIZE+2,s.key.z()*SIZE+2,(s.key.x()+1)*SIZE-2,(s.key.z()+1)*SIZE-2))return null;
        for(var f:fills)if(body.overlaps(f.body()))return null;
        // Earlier scars must not undercut the new recipient.
        for(var scar:scars)if(intersects(body,scar.excavation))return null;
        if(body.volume()<128)return null;
        for(int trial=0;trial<12;trial++){
            double direction=2*Math.PI*trial/12,reach=100+16*(trial%3),sx=centerX+Math.cos(direction)*reach,sz=centerZ+Math.sin(direction)*reach;
            double extent=42;
            if(sx-extent<s.key.x()*SIZE||sx+extent>(s.key.x()+1)*SIZE||sz-extent<s.key.z()*SIZE||sz+extent>(s.key.z()+1)*SIZE)continue;
            double sourceHeight=glacialBed(sx,sz),targetHeight=glacialBed(centerX,centerZ);
            if(sourceHeight<Math.max(targetHeight+20,ceiling+12))continue;
            var source=new Deposit(id+"/source",sx,sz,direction,34,24,Math.min(28,(sourceHeight-ceiling)*.35),Cover.ROCK);
            boolean overlap=false;
            for(var scar:scars)if(Math.hypot(sx-scar.excavation.x,sz-scar.excavation.z)<42+Math.hypot(scar.excavation.length,scar.excavation.width))overlap=true;
            for(var neighbor:neighbors){
                for(var d:neighbor.key.equals(s.key)?deposits:neighbor.deposits){
                    boolean touches=neighbor.key.equals(s.key)?DepositFootprint.intersects(source,d):Math.hypot(sx-d.x,sz-d.z)<42+Math.hypot(d.length,d.width);
                    if(touches){
                        overlap=true;
                        if(Boolean.getBoolean("geolab.infillDiagnostics"))System.out.println("INFILL_SOURCE_RESERVATION id="+id+" trial="+trial+" deposit="+d.id);
                    }
                }
                for(var r:neighbor.key.equals(s.key)?erratics:neighbor.rocks)if(r.erratic&&Math.hypot(sx-r.x,sz-r.z)<42+Math.hypot(r.length,r.width))overlap=true;
                // Do not cut any provisional lake grid or its sill. This is
                // deliberately conservative until geological source masks exist.
                for(var c:neighbor.cuts)if(Math.abs(sx-c.x)<42+LAKE_RADIUS+2&&Math.abs(sz-c.z)<42+LAKE_RADIUS+2)overlap=true;
            }
            if(overlap){if(Boolean.getBoolean("geolab.infillDiagnostics"))System.out.println("INFILL_REJECT id="+id+" trial="+trial+" reason=source_reservation");continue;}
            if(intersects(body,source))continue;
            for(var f:fills)if(intersects(f.body(),source))overlap=true;
            if(overlap||!supportedSource(source))continue;
            List<AccommodationFill.Point> route=new ArrayList<>();double previous=sourceHeight;
            int segments=(int)Math.ceil(Math.hypot(centerX-sx,centerZ-sz));
            for(int i=0;i<=segments;i++){
                double t=(double)i/segments,px=lerp(sx,centerX,t),pz=lerp(sz,centerZ,t),h=baseline.at(px,pz);
                if(h>previous+.15){
                    if(Boolean.getBoolean("geolab.infillDiagnostics")){
                        System.out.println("INFILL_UPHILL id="+id+" trial="+trial+" step="+i+" x="+px+" z="+pz+" before="+previous+" after="+h+" rock="+glacialBed(px,pz));
                        for(var d:deposits)if(d.addition(px,pz)>0)System.out.println("INFILL_UPHILL_DEPOSIT "+d.id+" addition="+d.addition(px,pz));
                    }
                    route.clear();break;
                }
                route.add(new AccommodationFill.Point(px,pz,h));previous=h;
            }
            if(route.isEmpty()){
                // Reuse the bounded geometric corridor rather than assuming
                // all sediment follows a ruler-straight segment. No uphill
                // tolerance is relaxed and endpoints stay exactly the same.
                var detour=TalusRouting.route(sx,sz,Math.atan2(centerZ-sz,centerX-sx),Math.hypot(centerX-sx,centerZ-sz),
                        12,baseline::at,(px,pz)->px<s.key.x()*SIZE+2||px>(s.key.x()+1)*SIZE-2||pz<s.key.z()*SIZE+2||pz>(s.key.z()+1)*SIZE-2);
                if(detour.isEmpty()){
                    if(Boolean.getBoolean("geolab.infillDiagnostics"))System.out.println("INFILL_REJECT id="+id+" trial="+trial+" reason=no_descending_corridor");
                    continue;
                }
                for(var point:detour)route.add(new AccommodationFill.Point(point.x(),point.z(),point.height()));
                if(Boolean.getBoolean("geolab.infillDiagnostics"))System.out.println("INFILL_ROUTE_DETOUR id="+id+" trial="+trial+" points="+route.size());
            }
            return new AccommodationFill.Candidate(body,source,sampledVolume(source),route);
        }
        return null;
    }

    private static boolean intersects(AccommodationFill.Body body,Deposit source){
        var b=body.bounds();double extent=Math.hypot(source.length,source.width);
        return source.x+extent>b.minX()&&source.x-extent<b.maxX()&&source.z+extent>b.minZ()&&source.z-extent<b.maxZ();
    }

    private TalusAccumulation.Candidate talusCandidate(Site s,String id,TalusAccumulation.Kind kind,List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,List<AccommodationFill.Accepted> fills){
        return talusCandidate(s,id,kind,deposits,erratics,scars,fills,candidate->true);
    }

    private TalusAccumulation.Candidate talusCandidate(Site s,String id,TalusAccumulation.Kind kind,List<Deposit> deposits,List<SmallRock> erratics,List<Scar> scars,List<AccommodationFill.Accepted> fills,java.util.function.Predicate<TalusAccumulation.Candidate> consumer){
        List<Deposit> reserved=new ArrayList<>(deposits);for(var scar:scars)reserved.add(scar.excavation());
        List<SmallRock> rocks=new ArrayList<>(erratics);rocks.addAll(s.rocks.stream().filter(r->!r.erratic).toList());
        List<Cut> basins=new ArrayList<>(s.cuts);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++)if((dx!=0||dz!=0)&&inside(s.key.x()+dx,s.key.z()+dz)){
            var neighbor=site(s.key.x()+dx,s.key.z()+dz);reserved.addAll(neighbor.deposits);rocks.addAll(neighbor.rocks);basins.addAll(neighbor.cuts);
        }
        double floor=s.cuts.stream().mapToDouble(Cut::floor).max().orElse(90)+16;
        boolean apron=kind==TalusAccumulation.Kind.APRON;
        int sourcePassed=0,bodyPassed=0,uphillRoutes=0,blockedRoutes=0,lowReliefRoutes=0;
        for(int ring=0;ring<4;ring++)for(int direction=0;direction<12;direction++){
            double a=s.conditions.structuralAxis()+direction*Math.PI/6,radius=72+28*ring;
            double sx=Math.rint(s.x+radius*Math.cos(a)),sz=Math.rint(s.z+radius*Math.sin(a));
            double gx=(glacialBed(sx+4,sz)-glacialBed(sx-4,sz))/8,gz=(glacialBed(sx,sz+4)-glacialBed(sx,sz-4))/8,slope=Math.hypot(gx,gz);
            if(slope<.35||slope>2.2)continue;
            double axis=Math.atan2(-gz,-gx),ux=Math.cos(axis),uz=Math.sin(axis);
            var sources=new ArrayList<Deposit>();boolean valid=true;double cap=Double.POSITIVE_INFINITY;
            for(int i=0;i<(apron?3:1);i++){
                double lateral=apron?(i-1)*28:0,x=sx-uz*lateral,z=sz+ux*lateral;
                var source=new Deposit(id+"/source/"+i,x,z,axis,apron?10:20,apron?8:14,16+10*s.conditions.jointDensity(),Cover.ROCK);
                if(!collapseFootprint(source,s,reserved,rocks,fills,basins,true,floor,glacialBed(x,z))){valid=false;break;}
                sources.add(source);cap=Math.min(cap,glacialBed(x,z));
            }
            if(!valid)continue;
            sourcePassed++;
            for(int distance=88;distance<=168;distance+=16){
                double x=sx+ux*distance,z=sz+uz*distance;
                double bx=(glacialBed(x+4,z)-glacialBed(x-4,z))/8,bz=(glacialBed(x,z+4)-glacialBed(x,z-4))/8;
                var footprint=apron?TalusFootprint.apron(sources,axis,distance,slope,Math.hypot(bx,bz))
                        :TalusFootprint.cone(sources.getFirst(),distance,slope,Math.max(0,-bx*ux-bz*uz));
                double length=footprint.length(),width=footprint.width();
                var body=new Deposit(id+"/body",x,z,axis,length,width,6+5*s.conditions.sedimentSupply(),Cover.SCREE,
                        apron?DepositShape.SCREE_APRON:DepositShape.TALUS_FAN);
                if(apron)body=new Deposit(body.id(),x,z,axis,length,width,body.thickness(),body.cover(),body.shape(),
                        TalusMorphology.apron(sources,body,distance,this::glacialBed));
                if(!collapseFootprint(body,s,reserved,rocks,fills,basins,false,floor,cap))continue;
                bodyPassed++;
                var feeders=new ArrayList<TalusAccumulation.Feeder>();boolean routed=true;
                for(var source:sources){
                    var route=new ArrayList<TalusAccumulation.Point>();double previous=glacialBed(source.x(),source.z());
                    for(int step=0;step<=distance;step++){
                        double px=source.x()+ux*step,pz=source.z()+uz*step,h=glacialBed(px,pz);
                        if(h>previous+.15||px<s.key.x()*SIZE+2||px>(s.key.x()+1)*SIZE-2||pz<s.key.z()*SIZE+2||pz>(s.key.z()+1)*SIZE-2
                                ||reserved.stream().anyMatch(d->d.addition(px,pz)>0)||rocks.stream().anyMatch(r->r.addition(px,pz)>0)||fills.stream().anyMatch(f->f.body().addition(px,pz)>0)){
                            if(Boolean.getBoolean("geolab.talus.diagnostics"))System.out.printf(java.util.Locale.ROOT,
                                    "TALUS_ROUTE_BLOCK id=%s source=%s body=%.2f,%.2f point=%.2f,%.2f rise=%.3f deposits=%s rocks=%s fills=%s%n",
                                    id,source.id(),body.x(),body.z(),px,pz,h-previous,
                                    reserved.stream().filter(d->d.addition(px,pz)>0).map(Deposit::id).toList(),
                                    rocks.stream().filter(r->r.addition(px,pz)>0).map(SmallRock::id).toList(),
                                    fills.stream().filter(f->f.body().addition(px,pz)>0).map(f->f.body().id()).toList());
                            if(h>previous+.15)uphillRoutes++;else blockedRoutes++;routed=false;break;
                        }
                        route.add(new TalusAccumulation.Point(px,pz,h));previous=h;
                    }
                    if(!routed){
                        // The obstacle remains protected; only the transport
                        // corridor may deflect. No change to source/body gates.
                        var curved=TalusRouting.route(source.x(),source.z(),axis,distance,
                                Math.min(32,source.width()*2),this::glacialBed,
                                (px,pz)->px<s.key.x()*SIZE+2||px>(s.key.x()+1)*SIZE-2
                                        ||pz<s.key.z()*SIZE+2||pz>(s.key.z()+1)*SIZE-2
                                        ||reserved.stream().anyMatch(d->d.addition(px,pz)>0)
                                        ||rocks.stream().anyMatch(r->r.addition(px,pz)>0)
                                        ||fills.stream().anyMatch(f->f.body().addition(px,pz)>0));
                        if(curved.isEmpty())break;
                        route=new ArrayList<>(curved);routed=true;
                    }
                    if(route.getFirst().height()-route.getLast().height()<20){lowReliefRoutes++;routed=false;break;}
                    feeders.add(new TalusAccumulation.Feeder(source,route));
                }
                if(routed){
                    var candidate=new TalusAccumulation.Candidate(id,"geolab:site/"+s.key.x()+"/"+s.key.z(),kind,feeders,body);
                    if(!consumer.test(candidate))continue;
                    if(Boolean.getBoolean("geolab.talus.diagnostics"))System.out.printf("TALUS_SEARCH id=%s kind=%s owner=%s source_pass=%d body_pass=%d uphill=%d blocked=%d low_relief=%d accepted=true%n",id,kind,s.key,sourcePassed,bodyPassed,uphillRoutes,blockedRoutes,lowReliefRoutes);
                    return candidate;
                }
            }
        }
        if(Boolean.getBoolean("geolab.talus.diagnostics"))System.out.printf("TALUS_SEARCH id=%s kind=%s owner=%s source_pass=%d body_pass=%d uphill=%d blocked=%d low_relief=%d accepted=false%n",id,kind,s.key,sourcePassed,bodyPassed,uphillRoutes,blockedRoutes,lowReliefRoutes);
        return null;
    }
    private boolean supportedSource(Deposit source){
        int extent=(int)Math.ceil(Math.hypot(source.length,source.width));
        for(int z=(int)Math.floor(source.z)-extent;z<=(int)Math.ceil(source.z)+extent;z++)for(int x=(int)Math.floor(source.x)-extent;x<=(int)Math.ceil(source.x)+extent;x++){
            double removal=source.addition(x,z);if(removal<=0)continue;
            if(glacialBed(x,z)-removal< -59||nearestValley(x,z).distance()<12)return false;
        }
        return true;
    }

    private Deposit findRockfallSource(Site site,Deposit target,List<Scar> existing){
        // Follow this deposit's wall-normal feed direction, not the shared
        // mountain knot (which forced every deposit onto the peak-facing side).
        double dx=-Math.cos(target.axis),dz=-Math.sin(target.axis);
        double destination=glacialBed(target.x,target.z);
        for(int step=28;step<=124;step+=16){
            double x=target.x+dx*step,z=target.z+dz*step;
            if(x<site.key.x()*SIZE+26||x>site.key.x()*SIZE+SIZE-26||z<site.key.z()*SIZE+26||z>site.key.z()*SIZE+SIZE-26)continue;
            double surface=glacialBed(x,z);
            if(surface<destination+12||target.addition(x,z)>.01)continue;
            boolean overlap=false;for(Scar scar:existing)if(Math.hypot(x-scar.excavation.x,z-scar.excavation.z)<50)overlap=true;
            if(overlap)continue;
            boolean downhill=true;double previous=surface;
            for(int d=4;d<=step;d+=4){
                double route=glacialBed(x-dx*d,z-dz*d);
                if(route>previous+.25){downhill=false;break;}previous=route;
            }
            if(!downhill)continue;
            double depth=4+11*site.conditions.jointDensity();
            Deposit source=new Deposit(target.id+"/scar_shape",x,z,Math.atan2(dz,dx),20,14,depth,Cover.ROCK);
            if(!supportedSource(source))continue;
            return source;
        }
        return null;
    }
    private static Deposit scaled(Deposit d,double scale){return new Deposit(d.id,d.x,d.z,d.axis,d.length,d.width,d.thickness*scale,d.cover,d.shape,d.morphology);}
    /** Lattice-column quadrature in block-volume units, also used by independent
     * terrain difference tests. Analytic integrals are not mixed with this sum. */
    public static double sampledVolume(Deposit d){
        double extent=Math.hypot(d.length,d.width),volume=0;
        for(int z=(int)Math.floor(d.z-extent);z<=(int)Math.ceil(d.z+extent);z++)
            for(int x=(int)Math.floor(d.x-extent);x<=(int)Math.ceil(d.x+extent);x++)volume+=d.addition(x,z);
        return volume;
    }
    public static double sampledVolume(SmallRock r){
        double extent=Math.hypot(r.length,r.width),volume=0;
        for(int z=(int)Math.floor(r.z-extent);z<=(int)Math.ceil(r.z+extent);z++)
            for(int x=(int)Math.floor(r.x-extent);x<=(int)Math.ceil(r.x+extent);x++)volume+=r.addition(x,z);
        return volume;
    }

    public DrainageGeometry.Hit nearestValley(double x,double z){
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);
        DrainageGeometry.Hit best=null;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            Cell cell=new Cell(3,new Tile(rx+dx,rz+dz));if(!drainage.graph().contains(cell))continue;
            for(var path:drainage.paths(cell)){var h=path.nearest(x,z);if(best==null||h.distance()<best.distance())best=h;}
        }
        if(best==null)throw new IllegalArgumentException("No valley support in world");return best;
    }

    private DrainageGeometry.Hit outwardValley(double x,double z,double outwardX,double outwardZ){
        int rx=(int)Math.floor(x/SIZE),rz=(int)Math.floor(z/SIZE);double best=Double.POSITIVE_INFINITY;
        double length=Math.hypot(outwardX,outwardZ);DrainageGeometry.Hit found=null;
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            Cell cell=new Cell(3,new Tile(rx+dx,rz+dz));if(!drainage.graph().contains(cell))continue;
            for(var path:drainage.paths(cell)){
                var h=path.nearest(x,z);double alignment=((h.x()-x)*outwardX+(h.z()-z)*outwardZ)/Math.max(1,h.distance()*length);
                double cost=h.distance()+450*Math.max(0,-alignment);
                if(cost<best){best=cost;found=h;}
            }
        }
        if(found==null)throw new IllegalStateException("Cirque has no parent valley");return found;
    }

    public synchronized List<Lake> lakes(int rx,int rz){
        Tile key=new Tile(rx,rz);List<Lake> known=lakes.get(key);if(known!=null)return known;
        Site site=site(rx,rz);List<Lake> result=new ArrayList<>();
        int i=0;
        for(Cut cut:site.cuts){
            // Independent nearby basins are allowed; no quota forces them wet.
            int cx=(int)Math.round(cut.x),cz=(int)Math.round(cut.z),n=2*LAKE_RADIUS+1;
            double[] bed=new double[n*n],rock=new double[n*n];int minX=cx-LAKE_RADIUS,minZ=cz-LAKE_RADIUS;
            for(int z=0;z<n;z++)for(int x=0;x<n;x++){
                Dry column=dry(minX+x,minZ+z,true);bed[z*n+x]=column.height;rock[z*n+x]=column.bedrockHeight;
            }
            StaticBasinSolver.Grid grid=new StaticBasinSolver.Grid(n,n,minX,minZ,1,bed);
            StaticBasinSolver.Grid rockGrid=new StaticBasinSolver.Grid(n,n,minX,minZ,1,rock);
            int start=grid.index(LAKE_RADIUS,LAKE_RADIUS);
            long h=mix(site.id+71*i++);
            double recharge=unit(h)<.16?0:6+18*site.conditions.modernSnow();
            // Plan the actual medium/path before assigning a groundwater loss.
            // A failed path is not replaced by a fabricated straight tunnel or
            // an unexplained positive leak coefficient.
            var provisional=StaticBasinSolver.solve(grid,start,grid.boundaryCells(),
                    new StaticBasinSolver.WaterBudget(Math.max(1,recharge),0,grid.bed(start)-12));
            StaticFractureNetwork.Geometry fractures=null;
            if(provisional.hasLake())fractures=planFractures(site,cut,grid,provisional,recharge,h);
            var coupled=StaticBasinFractures.solve(grid,start,grid.boundaryCells(),recharge,fractures);
            var solved=coupled.basin();fractures=coupled.geometry();
            var underground=coupled.underground();
            // Reference comes from the existing downstream parent valley, never
            // from the lake head or a label-dependent threshold. A hanging basin
            // above that reference is not automatically an overdeepening.
            Outlet parent=site.outlets.stream().filter(o->o.x0==cut.x&&o.z0==cut.z).findFirst().orElse(null);
            BasinMorphologyObservation.History history=parent==null?null:new BasinMorphologyObservation.History(
                    cut.id,parent.id,site.conditions.ancientIce(),parent.x1,parent.z1,parent.h1);
            BitSet excavation=new BitSet(n*n);
            if(history!=null)for(int cell=0;cell<n*n;cell++)if(rock[cell]<=history.fluvialBase()-2){
                var p=grid.position(cell);double iceFloor=cut.value(p.x(),p.z());
                // Require this accepted cirque to explain the substrate low.
                // Later source scars or narrow joint slots alone cannot qualify.
                if(Math.abs(rock[cell]-iceFloor)<=1&&foundation(p.x(),p.z())>=iceFloor+2)excavation.set(cell);
                for(var basin:overdeepenings(rx,rz).basins())if(basin.shape().parent().id().equals(cut.id)){
                    double host=glacialBedBeforeSlots(p.x(),p.z());double removal=basin.removal(p.x(),p.z());
                    if(removal>=2&&Math.abs(rock[cell]-(host-removal))<=1)excavation.set(cell);
                }
            }
            var morphology=BasinMorphologyObservation.observe(grid,rockGrid,start,grid.boundaryCells(),solved,history,excavation);
            var climate=StaticSnowPlan.climate(seed,cut.x,cut.z,atlas.conditions((int)cut.x,(int)cut.z).modernSnow());
            var iceProtected=new BitSet(grid.size());
            if(solved.surfaceOutflow()>0)for(var p:solved.outletPath())protectIceRoute(iceProtected,grid,p.x(),p.z(),2);
            if(underground!=null&&underground.wet())protectIceRoute(iceProtected,grid,fractures.source().x(),fractures.source().z(),1);
            var ice=LakeIcePlan.plan(seed,cut.id,grid,StaticBasinSolver.realizeBlocks(grid,solved),solved.waterLevel(),climate.windAxis(),atlas.conditions((int)cut.x,(int)cut.z).modernSnow(),iceProtected);
            result.add(new Lake(cut.id,minX,minZ,n,solved,grid,cut.x,cut.z,fractures,underground,recharge,morphology,ice,iceProtected,coupled.decision()));
            if(result.size()==2)break;
        }
        List<Lake> published=List.copyOf(result);lakes.put(key,published);
        if(lakes.size()>LAKE_CACHE)lakes.remove(lakes.keySet().iterator().next());return published;
    }

    public Sample sample(int x,int z){
        return sample(x,z,true);
    }
    private Sample sample(int x,int z,boolean includeSnow){
        Dry d=dry(x,z,true,true);double water=Double.NaN;boolean ice=false,iceForbidden=false;
        List<StaticFractureNetwork.Span> passages=new ArrayList<>();
        int rx=Math.floorDiv(x,SIZE),rz=Math.floorDiv(z,SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            if(!inside(rx+dx,rz+dz))continue;Site s=site(rx+dx,rz+dz);
            int support=LAKE_RADIUS+StaticFractureNetwork.MAX_HORIZONTAL_SPAN+12;
            boolean candidate=s.cuts.stream().limit(2).anyMatch(c->Math.abs(c.x-x)<=support&&Math.abs(c.z-z)<=support);
            if(candidate)for(Lake lake:lakes(rx+dx,rz+dz)){
                if(lake.contains(x,z)&&lake.level>d.height) {
                    if(Double.isNaN(water)||lake.level<water){water=lake.level;ice=lake.containsIce(x,z);iceForbidden=lake.iceProtected(x,z);}
                    else if(lake.level==water){ice|=lake.containsIce(x,z);iceForbidden|=lake.iceProtected(x,z);}
                }
                if(lake.underground!=null)passages.addAll(lake.underground.at(x,z));
            }
        }
        boolean wet=Double.isFinite(water);ice=wet&&ice&&!iceForbidden;
        int snowLayers=includeSnow?snow.layers(x,z,d.height,wet):0;
        return new Sample(d.height,water,d.height,d.cover,snowLayers,ice,passages,d.materials);
    }

    private static void protectIceRoute(BitSet protectedCells,StaticBasinSolver.Grid grid,int x,int z,int radius) {
        var origin=grid.position(0);int cx=x-origin.x(),cz=z-origin.z();
        for(int dz=-radius;dz<=radius;dz++)for(int dx=-radius;dx<=radius;dx++) {
            int px=cx+dx,pz=cz+dz;
            if(px>=0&&pz>=0&&px<grid.width()&&pz<grid.height())protectedCells.set(grid.index(px,pz));
        }
    }

    private boolean snowWet(int x,int z,double height){
        int rx=Math.floorDiv(x,SIZE),rz=Math.floorDiv(z,SIZE);
        for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
            if(!inside(rx+dx,rz+dz))continue;
            boolean candidate=site(rx+dx,rz+dz).cuts.stream().limit(2).anyMatch(c->Math.abs(c.x-x)<=LAKE_RADIUS&&Math.abs(c.z-z)<=LAKE_RADIUS);
            if(candidate)for(Lake lake:lakes(rx+dx,rz+dz))if(lake.contains(x,z)&&lake.level>height)return true;
        }
        return false;
    }

    public synchronized IcePatchObservation.Observation observeLakeIce(Lake lake) {
        var known=iceObservations.get(lake.id);if(known!=null)return known;
        int root=lake.icePlan.snapshot().root();
        if(root<0)return new IcePatchObservation.Observation(IcePatchObservation.Status.NOT_VISIBLE,null,0,0,Double.NaN,0,0);
        int x=lake.minX+root%lake.width,z=lake.minZ+root/lake.width;
        var observed=IcePatchObservation.observe(x,z,(px,pz)->{
            var actual=sample(px,pz);return new IcePatchObservation.Surface(actual.wet(),actual.ice(),actual.waterLevel());
        });
        iceObservations.put(lake.id,observed);
        if(iceObservations.size()>256)iceObservations.remove(iceObservations.keySet().iterator().next());
        return observed;
    }

    /** Final solid substrate provenance, excluding columns opened by passages.
     * Thin surface snow is not sampled: this is a landform/substrate survey. */
    public MoraineObservation.Surface moraineSurface(int x,int z){
        var actual=sample(x,z,false);int top=(int)Math.floor(actual.surface());
        boolean voidAtTop=actual.passages().stream().anyMatch(p->top>=p.minY()&&top<=p.maxY());
        var layers=actual.materials();
        if(voidAtTop||layers.isEmpty())return new MoraineObservation.Surface(null,0,actual.surface(),actual.wet());
        var layer=layers.getLast();
        if(layer.maxY()!=top||layer.cover()!=Cover.TILL)return new MoraineObservation.Surface(null,0,actual.surface(),actual.wet());
        return new MoraineObservation.Surface(layer.sourceId(),layer.maxY()-layer.minY()+1,actual.surface(),actual.wet());
    }
    public synchronized List<TillCoverObservation.Compiled> observeTillCovers(int rx,int rz){
        var key=new Tile(rx,rz);var known=tillCoverObservations.get(key);if(known!=null)return known;
        var material=materials(rx,rz);var accepted=new LinkedHashMap<String,Deposit>();
        for(var body:material.deposits())if(body.shape()==DepositShape.TILL_COVER)accepted.put(body.id(),body);
        var observations=new ArrayList<TillCoverObservation.Compiled>();
        for(var plan:material.tillCovers())if(plan.proposal().isPresent()){
            var proposal=plan.proposal().orElseThrow();var body=accepted.get(proposal.body().id());
            if(body!=null)observations.add(TillCoverObservation.compile(seed,proposal,body,this::moraineSurface));
        }
        var published=List.copyOf(observations);tillCoverObservations.put(key,published);
        if(tillCoverObservations.size()>256)tillCoverObservations.remove(tillCoverObservations.keySet().iterator().next());
        return published;
    }
    public synchronized List<MoraineObservation.Compiled> observeMoraines(int rx,int rz){
        var key=new Tile(rx,rz);var known=moraineObservations.get(key);if(known!=null)return known;
        var accepted=new LinkedHashMap<String,Deposit>();
        for(var body:materials(rx,rz).deposits())if(body.cover()==Cover.TILL)accepted.put(body.id(),body);
        var observations=new ArrayList<MoraineObservation.Compiled>();
        for(var history:site(rx,rz).moraineHistories())for(var proposal:history.proposals()){
            var body=accepted.get(proposal.id());
            if(body!=null)observations.add(MoraineObservation.compile(seed,proposal,body,this::moraineSurface));
        }
        var published=List.copyOf(observations);moraineObservations.put(key,published);
        if(moraineObservations.size()>256)moraineObservations.remove(moraineObservations.keySet().iterator().next());
        return published;
    }
    public synchronized List<TruncatedSpur.Compiled> observeSpurs(int rx,int rz){
        var key=new Tile(rx,rz);var known=observedSpurs.get(key);if(known!=null)return known;
        var result=new ArrayList<TruncatedSpur.Compiled>();
        for(var a:inheritedSpurs(rx,rz).accepted())result.add(TruncatedSpur.compile(seed,a.candidate(),(x,z)->inheritedBed(x,z),(x,z)->{
            var actual=sample(x,z,false);int top=(int)Math.floor(actual.surface());
            return new TruncatedSpur.Surface(bedrock(x,z),actual.surface(),actual.wet(),actual.passages().stream().anyMatch(p->p.minY()<=top&&top<=p.maxY()));
        }));
        var published=List.copyOf(result);observedSpurs.put(key,published);
        if(observedSpurs.size()>256)observedSpurs.remove(observedSpurs.keySet().iterator().next());return published;
    }

    public FinalSolidSurface.Column solidSurface(int x,int z){
        var actual=sample(x,z,false);
        return FinalSolidSurface.resolve((int)Math.floor(actual.surface()),-60,
                actual.passages().stream().map(p->new FinalSolidSurface.Opening(p.minY(),p.maxY())).toList());
    }
    /** Final classification includes intentional openings. Historical erosion
     * planners still measure their earlier host and do not call this method. */
    public synchronized PeakCrown.Observation observePeak(int rx,int rz){
        var key=new Tile(rx,rz);var known=observedPeaks.get(key);if(known!=null)return known;
        var observation=PeakCrown.measure(peaks(rx,rz),(x,z)->solidSurface((int)Math.round(x),(int)Math.round(z)).supportY());
        observedPeaks.put(key,observation);if(observedPeaks.size()>256)observedPeaks.remove(observedPeaks.keySet().iterator().next());
        return observation;
    }

    /** Measured anchors, including legitimate dry/open counterexamples and small features. */
    public synchronized List<NearestLandformSearch.Target> targets(int rx,int rz){
        Tile targetKey=new Tile(rx,rz);
        List<NearestLandformSearch.Target> cached=targetCache.get(targetKey);if(cached!=null)return cached;
        Site s=site(rx,rz);List<NearestLandformSearch.Target> result=new ArrayList<>();
        MaterialPlan material=materials(rx,rz);
        for(var compiled:observeSpurs(rx,rz))for(var observed:compiled.survey().observations())
            result.add(target(observed.id(),Set.of("geolab:truncated_spur"),observed.head().x(),observed.head().z(),observed.height(),s.id));
        Map<String,ShoulderCollapse.Observation> collapsed=new LinkedHashMap<>();
        for(var collapse:material.collapses)collapsed.put(collapse.id(),ShoulderCollapse.observe(collapse,this::glacialBed,this::bedrock,this::dryHeight));
        var crown=observePeak(rx,rz);
        if(crown.closed()){
            Set<String> peakTags=new LinkedHashSet<>();peakTags.add(crown.horn()?"geolab:horn":"geolab:blunt_peak");
            if(crown.horn()&&!crown.toothed()&&collapsed.values().stream().noneMatch(ShoulderCollapse.Observation::shoulder))peakTags.add("geolab:intact_horn");
            if(crown.asymmetric())peakTags.add("geolab:asymmetric_horn");
            if(crown.toothed())peakTags.add("geolab:toothed_summit");
            var p=crown.summit();result.add(target("geolab:site/"+rx+"/"+rz+"/peak",peakTags,p.x(),p.z(),p.height(),s.id));
        }
        var ridgePlan=ridges(rx,rz);List<ResidualRidgeNetwork.Observation> ridgeObservations=new ArrayList<>();
        for(var arm:ridgePlan.arms()){
            var measured=ResidualRidgeNetwork.measure(arm,this::dryHeight);ridgeObservations.add(measured);
            if(measured.narrow().size()>=6){var p=measured.narrow().get(measured.narrow().size()/2);result.add(target(arm.crest().id()+"/arete",Set.of("geolab:ridge","geolab:narrow_arete"),p.x(),p.z(),p.height(),s.id));}
            if(measured.cols().size()>=2){var p=measured.cols().getFirst();result.add(target(arm.crest().id()+"/cols",Set.of("geolab:ridge","geolab:saddle_chain"),p.x(),p.z(),p.height(),s.id));}
            if(!measured.breaches().isEmpty()){var p=measured.breaches().getFirst();result.add(target(arm.crest().id()+"/breach",Set.of("geolab:ridge","geolab:breached_crest"),p.x(),p.z(),p.height(),s.id));}
        }
        if(ResidualRidgeNetwork.branching(ridgePlan,ridgeObservations,this::dryHeight)){
            var p=ridgePlan.junction();result.add(target(ridgePlan.id()+"/junction",Set.of("geolab:ridge","geolab:branching_crest"),p.x(),p.z(),dryHeight(p.x(),p.z()),s.id));
        }
        for(Lake l:lakes(rx,rz)){
            if(l.state()==StaticBasinSolver.State.UNRESOLVED_BOUNDARY)continue; // Unknown is not a dry-cirque counterexample.
            Set<String> labels=new LinkedHashSet<>();labels.add("geolab:cirque");
            double bx=l.hasBlockWater()?l.waterAnchor().x():l.x(),bz=l.hasBlockWater()?l.waterAnchor().z():l.z();
            Sample actual=sample((int)Math.round(bx),(int)Math.round(bz));
            if(l.hasBlockWater()&&actual.wet()){
                labels.add("geolab:lake");
                if(l.morphology.bedrockTarn())labels.add("geolab:bedrock_tarn");
                if(l.morphology.overdeepened())labels.add("geolab:overdeepened_basin");
            }
            else if(l.state()==StaticBasinSolver.State.DRY_BASIN||l.state()==StaticBasinSolver.State.OPEN_DRAINAGE){
                labels.add("geolab:dry_cirque");if(l.state()==StaticBasinSolver.State.OPEN_DRAINAGE)labels.add("geolab:open_cirque");
            }else labels.add("geolab:sub_block_water");
            result.add(target(l.id+"/basin",labels,bx,bz,actual.surface,s.id));
            if(l.icePlan.snapshot().count()>0) {
                var observed=observeLakeIce(l);
                if(observed.visible())result.add(target(l.id+"/ice",Set.of("geolab:lake_ice",
                        observed.kind()==IcePatchObservation.Kind.SHORE_ICE?"geolab:shore_ice":"geolab:lake_ice_patch"),
                        observed.x(),observed.z(),observed.level()-1,s.id));
            }
            if(l.underground!=null&&!l.underground.voxels().isEmpty()){
                var point=l.fractures.voxels().get(l.fractures.voxels().size()/2);
                result.add(target(l.id+"/fracture",Set.of(l.underground.wet()?"geolab:wet_fracture":"geolab:dry_fracture"),point.x(),point.z(),point.y(),s.id));
                if(l.underground.wet()){
                    var spring=l.fractures.spring();
                    result.add(target(l.id+"/spring",Set.of("geolab:spring"),spring.x(),spring.z(),spring.y(),s.id));
                }
            }else if(l.fractures!=null&&l.fractures.status()==StaticFractureNetwork.Status.NO_ROUTE){
                result.add(target(l.id+"/no_connection",Set.of("geolab:no_subsurface_connection"),l.x(),l.z(),actual.surface,s.id));
            }
        }
        for(var fill:material.fills){
            var observed=observeInfill(fill);if(!observed.qualified())continue;
            Set<String> tags=fill.body().kind()==AccommodationFill.Kind.BASIN?Set.of("geolab:shallow_infill","geolab:lake"):Set.of("geolab:infilled_trough","geolab:valley");
            result.add(target(observed.id()+"/observed",tags,observed.x(),observed.z(),dryHeight(observed.x(),observed.z()),s.id));
        }
        for(var outlet:s.outlets)if(outlet.grade()!=null){
            var measured=ValleyLongProfile.measure(outlet,this::dryHeight);
            if(measured.visible())result.add(target(outlet.grade().id(),Set.of("geolab:valley",outlet.grade().label()),measured.x(),measured.z(),measured.height(),s.id));
        }
        for(var slot:s.slots){
            if(overdeepenings(rx,rz).basins().stream().anyMatch(b->b.shape().parent().id().equals(slot.parent().id())))continue;
            int x=(int)Math.round(slot.x()),z=(int)Math.round(slot.z());
            double sideX=Math.sin(slot.axis())*slot.width()*1.3,sideZ=-Math.cos(slot.axis())*slot.width()*1.3;
            Sample center=sample(x,z);
            double left=dryHeight(x+sideX,z+sideZ),right=dryHeight(x-sideX,z-sideZ);
            double removed=glacialBedBeforeSlots(x,z)-glacialBed(x,z);
            if(removed>=5&&Math.min(left,right)-center.surface>=5){
                Set<String> tags=new LinkedHashSet<>();tags.add("geolab:incised_cirque_floor");
                if(center.wet()&&center.waterLevel-center.surface>=6){tags.add("geolab:deep_slot");tags.add("geolab:lake");}
                result.add(target(slot.id(),tags,x,z,center.surface,s.id));
            }
        }
        Set<String> collapseBodies=new LinkedHashSet<>();
        for(var collapse:material.collapses){
            collapse.bodies().forEach(d->collapseBodies.add(d.id()));var observed=collapsed.get(collapse.id());
            if(observed.shoulder()){var source=collapse.source();result.add(target(collapse.id()+"/shoulder",Set.of("geolab:collapsed_shoulder","geolab:collapse_scar"),source.x,source.z,dryHeight(source.x,source.z),s.id));}
            if(observed.blockfall())result.add(target(collapse.id()+"/blockfall",Set.of("geolab:blockfall","geolab:debris"),observed.x(),observed.z(),dryHeight(observed.x(),observed.z()),s.id));
        }
        for(var talus:material.talus){
            collapseBodies.add(talus.body().id());var observed=TalusAccumulation.observe(talus,this::glacialBed,this::bedrock,this::dryHeight);
            if(observed.visible())result.add(target(talus.id(),Set.of("geolab:debris",talus.kind()==TalusAccumulation.Kind.CONE?"geolab:debris_cone":"geolab:scree_apron"),observed.x(),observed.z(),dryHeight(observed.x(),observed.z()),s.id));
        }
        for(var relict:material.relicts){
            collapseBodies.add(relict.body().id());var observed=RelictTongue.observe(relict,this::glacialBed,this::bedrock,this::dryHeight);
            if(observed.visible())result.add(target(relict.id(),Set.of("geolab:debris","geolab:relict_tongue"),observed.x(),observed.z(),dryHeight(observed.x(),observed.z()),s.id));
        }
        for(var compiled:observeTillCovers(rx,rz)){
            var observed=compiled.observation();if(!observed.visible())continue;
            // Includes quantized thin covers even if the requested continuous
            // thickness is below one; no generic moraine-ridge fallback.
            result.add(target(observed.id(),observed.labels(),observed.x(),observed.z(),observed.height(),s.id));
        }
        var observedMoraines=new LinkedHashMap<String,MoraineObservation.Observation>();
        for(var compiled:observeMoraines(rx,rz))observedMoraines.put(compiled.observation().id(),compiled.observation());
        var sequences=MoraineObservation.sequenceMembers(List.copyOf(observedMoraines.values()));
        for(Deposit d:material.deposits)if(d.thickness>=1&&!collapseBodies.contains(d.id)) {
            // S31 publishes only through its independent final census above.
            if(d.shape==DepositShape.TILL_COVER)continue;
            double x=d.x,z=d.z;
            Set<String> labels=new LinkedHashSet<>(d.cover==Cover.TILL?Set.of("geolab:debris","geolab:moraine"):Set.of("geolab:debris"));
            var observed=observedMoraines.get(d.id);
            if(observed!=null&&observed.visible()){
                x=observed.x();z=observed.z();labels.addAll(observed.labels());
                if(sequences.contains(d.id))labels.add("geolab:moraine_sequence");
            }else if(d.shape==DepositShape.MORAINE_REMNANT) {
                var witness=MoraineRemnants.witness(d);
                if(witness==null)continue;
                x=witness.x();z=witness.z();
            }
            if(d.cover==Cover.TILL){
                // Keep the published anchor on exactly the surveyed column;
                // command landing floors coordinates, it does not round them.
                x=Math.round(x);z=Math.round(z);
                var actual=moraineSurface((int)x,(int)z);
                if(actual.submerged()||!d.id.equals(actual.sourceId())||actual.thickness()<1)continue;
            }else {
                var exposed=MaterialExposure.compile(seed,MaterialExposure.Body.of(d),(px,pz)->sample(px,pz,false)).observation();
                if(!exposed.visible())continue;
                x=exposed.x();z=exposed.z();
            }
            result.add(target(d.id,labels,x,z,dryHeight(x,z),s.id));
        }
        for(Scar scar:material.scars){Deposit d=scar.excavation;result.add(target(scar.id,Set.of("geolab:collapse_scar"),d.x,d.z,dryHeight(d.x,d.z),s.id));}
        for(SmallRock r:s.rocks)if(!r.erratic){
            var observed=observeRemnant(r);
            if(observed.visible())result.add(target(r.id,Set.of("geolab:roche_moutonnee"),observed.x(),observed.z(),observed.height(),s.id));
        }
        for(SmallRock r:material.erratics)if(r.height>=1){
            var exposed=MaterialExposure.compile(seed,MaterialExposure.Body.of(r),(px,pz)->sample(px,pz,false)).observation();
            if(exposed.visible())result.add(target(r.id,Set.of("geolab:erratic"),exposed.x(),exposed.z(),exposed.height(),s.id));
        }
        Cell cell=new Cell(3,s.key);Flow flow=drainage.graph().flow(cell);
        result.add(target("geolab:valley/"+rx+"/"+rz,Set.of("geolab:valley"),flow.anchor().x(),flow.anchor().z(),dryHeight(flow.anchor().x(),flow.anchor().z()),s.id));
        for(var path:drainage.paths(cell)) {
            var observed=BroadTroughObservation.observe(BroadTroughObservation.Route.from(path,s.conditions.ancientIce()),this::dryHeight);
            if(observed.visible())result.add(target("geolab:broad_trough/"+rx+"/"+rz+"/"+path.id(),Set.of("geolab:valley","geolab:broad_trough"),observed.x(),observed.z(),observed.height(),s.id));
        }
        result.removeIf(java.util.Objects::isNull);
        List<NearestLandformSearch.Target> published=List.copyOf(result);
        targetCache.put(targetKey,published);if(targetCache.size()>256)targetCache.remove(targetCache.keySet().iterator().next());
        return published;
    }
    private static NearestLandformSearch.Target target(String id,Set<String> labels,double x,double z,double y,long signature){
        if(Math.abs(x)>WORLD_LIMIT||Math.abs(z)>WORLD_LIMIT)return null;
        return new NearestLandformSearch.Target(id,labels,x,y,z,signature);
    }
    public boolean containsSite(int rx,int rz){return inside(rx,rz);}
    private boolean inside(int rx,int rz){return drainage.graph().contains(new Cell(3,new Tile(rx,rz)));}

    private StaticFractureNetwork.Geometry planFractures(Site site,Cut cut,StaticBasinSolver.Grid grid,StaticBasinSolver.Result basin,double recharge,long salt){
        int bottom=basin.bottomCell();var center=grid.position(bottom);
        var source=new StaticFractureNetwork.Voxel(center.x(),(int)Math.floor(grid.bed(bottom))+1,center.z());
        if(Math.floor(basin.waterLevel())<=source.y())return null;
        Outlet outlet=site.outlets.stream().filter(o->o.id.endsWith(cut.id.substring(cut.id.lastIndexOf('/')))).findFirst().orElse(null);
        if(outlet==null)return null;
        double dx=outlet.x1-center.x(),dz=outlet.z1-center.z(),distance=Math.hypot(dx,dz);
        if(distance<10)return null;
        StaticFractureNetwork.Voxel spring=null;
        for(int step=40;step<=200;step+=16){
            double t=Math.min(distance,step)/distance;
            int x=(int)Math.round(center.x()+dx*t),z=(int)Math.round(center.z()+dz*t);
            if(Math.abs(x-source.x())+Math.abs(z-source.z())>StaticFractureNetwork.MAX_HORIZONTAL_SPAN)continue;
            double surface=dryHeight(x,z);int y=(int)Math.floor(surface)+1;
            if(y>=source.y()-2||source.y()-y>64)continue;
            // Do not assume another planned basin is a dry spring surface.
            if(!springSurfaceAllowed(x,z))continue;
            spring=new StaticFractureNetwork.Voxel(x,y,z);break;
        }
        if(spring==null)return null;
        double waterColumn=basin.waterLevel()-source.y();
        return StaticFractureNetwork.plan(cut.id+"/network",source,spring,this::sedimentHost,
                new StaticFractureNetwork.Settings(fractureBranchCount(recharge,site.conditions.jointDensity(),waterColumn),4096,salt,
                        SpringOutletPlan.complexity(recharge,waterColumn)),
                column->springSurfaceAllowed(column.x(),column.z()));
    }

    /** The outlet survey uses only dry host and cut occupancy, never recursively
     * constructs neighboring lake plans to decide its own boundary. */
    private boolean springSurfaceAllowed(int x,int z) {
        for(int rz=Math.floorDiv(z,SIZE)-1;rz<=Math.floorDiv(z,SIZE)+1;rz++)for(int rx=Math.floorDiv(x,SIZE)-1;rx<=Math.floorDiv(x,SIZE)+1;rx++) {
            if(!inside(rx,rz))continue;
            for(Cut other:site(rx,rz).cuts)if(Math.abs(other.x-x)<LAKE_RADIUS&&Math.abs(other.z-z)<LAKE_RADIUS)return false;
        }
        return true;
    }

    /** Bounded display complexity for a real, already-budgeted fracture route.
     * Extra strands require both a sustained source and a sufficiently jointed
     * host; sparse rock or a shallow/low-recharge lake remains a single fissure. */
    static int fractureBranchCount(double recharge,double jointDensity,double waterColumn){
        if(!Double.isFinite(recharge)||!Double.isFinite(jointDensity)||!Double.isFinite(waterColumn)
                ||recharge<0||jointDensity<0||jointDensity>1)return 1;
        if(recharge<10||waterColumn<2||jointDensity<.55)return 1;
        if(recharge>=17&&waterColumn>=4&&jointDensity>=.78)return 3;
        return 2;
    }

    /** Column-series conductivity proxy, not a measured hydraulic coefficient.
     * Fine infill cannot disappear from the host or inherit bedrock permeability. */
    public StaticFractureNetwork.Host sedimentHost(int x,int z){
            double surface=dryHeight(x,z),sediment=0,resistance=0;
            for(int rz=Math.floorDiv(z,SIZE)-1;rz<=Math.floorDiv(z,SIZE)+1;rz++)for(int rx=Math.floorDiv(x,SIZE)-1;rx<=Math.floorDiv(x,SIZE)+1;rx++){
                if(!inside(rx,rz))continue;
                var material=materials(rx,rz);
                for(Deposit dep:material.deposits){double thickness=dep.addition(x,z);sediment+=thickness;
                    resistance+=thickness/(dep.cover==Cover.TILL?.18:1.8);}
                for(var fill:material.fills){double thickness=fill.body().addition(x,z);sediment+=thickness;resistance+=thickness/.03;}
            }
            Conditions c=atlas.conditions(x,z);
            return new StaticFractureNetwork.Host(surface,surface-sediment,c.jointStrike(),c.jointDensity(),resistance>0?sediment/resistance:0,false);
    }

    private static CausalGraph createCompiler(){
        Map<String,CausalGraph.Parameter> params=new LinkedHashMap<>();
        params.put("x",new CausalGraph.Parameter(CausalGraph.Unit.BLOCK_LENGTH,-31_000_000,31_000_000));
        params.put("z",params.get("x"));params.put("floor",new CausalGraph.Parameter(CausalGraph.Unit.BLOCK_LENGTH,-60,260));
        params.put("radius",new CausalGraph.Parameter(CausalGraph.Unit.BLOCK_LENGTH,8,100));
        params.put("axis",new CausalGraph.Parameter(CausalGraph.Unit.RADIANS,-20,20));
        params.put("ellipticity",new CausalGraph.Parameter(CausalGraph.Unit.NONE,.5,1.5));
        var spec=new CausalGraph.Spec("geolab:cirque_excavation",CausalGraph.Scale.LANDFORM,CausalGraph.Kind.PROCESS,2,
                Map.of("rock",ROCK,"ice",ICE,"joints",CirqueFloorIncision.JOINTS,"strike",CirqueFloorIncision.STRIKE),Map.of("cut",CUT),params,Set.of(CausalGraph.Channel.BEDROCK),8,c->{
            double rock=c.read("rock",Double.class),ice=c.read("ice",Double.class);
            if(ice<.25)return new CausalGraph.Absent("no_historical_ice_occupancy",1);
            double x=c.parameter("x"),z=c.parameter("z"),floor=c.parameter("floor"),radius=c.parameter("radius"),axis=c.parameter("axis"),ellipse=c.parameter("ellipticity");
            var shape=CirqueMorphology.inherited(rock,ice,c.read("joints",Double.class),c.read("strike",Double.class)-axis,
                    c.random("basin_length",0),c.random("lateral_erosion",0),c.random("rock_retention",0));
            Cut cut=new Cut(c.eventId(),x,z,floor,radius,axis,ellipse,1.75+.7*rock,shape);
            // Effect quantity is a support-limited excavation capacity proxy;
            // actual removed volume is measured from the combined density later.
            return new CausalGraph.Accepted(Map.of("cut",cut),List.of(new CausalGraph.Effect(CausalGraph.Channel.BEDROCK,c.support(),-Math.PI*radius*radius*(260-floor))),2);
        });
        return new CausalGraph(List.of(spec,CirqueFloorIncision.spec()));
    }
    private long hash(int x,int z,long salt){return mix(seed^((long)x<<32)^(z&0xffffffffL)^salt);}
    private double noise(double x,double z,long salt){int ix=(int)Math.floor(x),iz=(int)Math.floor(z);double u=smooth(x-ix),v=smooth(z-iz);
        return lerp(lerp(unit(hash(ix,iz,salt)),unit(hash(ix+1,iz,salt)),u),lerp(unit(hash(ix,iz+1,salt)),unit(hash(ix+1,iz+1,salt)),u),v);}
    private static double smooth(double t){return t*t*(3-2*t);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
    private static double unit(long h){return(h>>>11)*0x1.0p-53;}
    private static long mix(long h){h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return h^(h>>>31);}
}
