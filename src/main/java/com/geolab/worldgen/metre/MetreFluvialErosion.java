package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;
import static com.geolab.worldgen.metre.MetreSurfaceFlowCompiler.*;

/** Energy-limited synthetic bedrock abrasion, with supplied tools and cover.
 * Pool support comes from a brink trajectory and an equivalent spreading jet,
 * not a chosen decorative bowl. Coefficients require external calibration;
 * this is not the full Scheingross/Lamb sediment-concentration model. */
public final class MetreFluvialErosion {
    private MetreFluvialErosion() {}
    public record Abrasion(String reachId,String sedimentSourceId,double solidFlux,double transportCapacity,
                           double durationSeconds,double specificEnergyJoulesPerCubicMetre,
                           double channelEfficiency,double thresholdWattsPerSquareMetre,double maximumIncision) {
        public Abrasion {MetreGenerationEvents.text(reachId);MetreGenerationEvents.text(sedimentSourceId);finite(solidFlux,transportCapacity,durationSeconds,specificEnergyJoulesPerCubicMetre,channelEfficiency,thresholdWattsPerSquareMetre,maximumIncision);
            if(solidFlux<0||transportCapacity<=0||durationSeconds<=0||specificEnergyJoulesPerCubicMetre<=0||channelEfficiency<0||channelEfficiency>1||thresholdWattsPerSquareMetre<0||maximumIncision<=0)throw new IllegalArgumentException("Invalid abrasion model");}
    }
    public record Plunge(String reachId,int sampleIndex,double sedimentDensity,double impactEfficiency,
                         double spreadingHalfAngle,double settlingVelocity,double maximumRadius,double maximumIncision,int iterations) {
        public Plunge {MetreGenerationEvents.text(reachId);finite(sedimentDensity,impactEfficiency,spreadingHalfAngle,settlingVelocity,maximumRadius,maximumIncision);
            if(sampleIndex<0||sedimentDensity<=0||impactEfficiency<0||impactEfficiency>1||spreadingHalfAngle<0||spreadingHalfAngle>=Math.PI/4||settlingVelocity<0||maximumRadius<=0||maximumIncision<=0||iterations<1||iterations>256)throw new IllegalArgumentException("Invalid impact model");}
    }
    public enum PoolState { NO_WATER, NO_ABRASIVE_TOOLS, COVERED, BELOW_RASTER_SUPPORT, MODEL_LIMIT_REACHED, ERODED }
    public record Pool(String reachId,int sampleIndex,double impactX,double impactZ,double fallToReceiver,
                       double impactVelocity,double jetRadius,double removedContinuousVolume,long removedBlocks,PoolState state) {}
    public record Result(StagedMetrePatch before,StagedMetrePatch dry,List<Pool> pools,long incrementalRemovedBlocks,String driverFingerprint) {
        public Result {pools=List.copyOf(pools);}
        public MetreErosionInventory.Source measuredSource(String id,StagedMetrePatch.Bounds support,int maximumColumns){
            var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(before.stagedHeight(x,z),dry.stagedHeight(x,z)),driverFingerprint+"/increment",support,maximumColumns);
            return new MetreErosionInventory.Source(id,MetreGenerationEvents.incrementalSource(before,raw));
        }
    }
    public static Result compile(MetreSurfaceFlowCompiler.Result diagnostic,MetreErosionInventory tools,List<Abrasion> abrasion,List<Plunge> plunges,Limits limits){
        var before=diagnostic.dry();var e=before.lineage().orElseThrow().environment();var b=before.bounds();int n=Math.multiplyExact(b.width(),b.depth());
        if(n>limits.maximumColumns()||abrasion.size()>limits.maximumReaches()||plunges.size()>limits.maximumReaches())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: erosion support");
        if(!diagnostic.materials().deposits().isEmpty())throw new IllegalArgumentException("Deposit stripping needs a separate measured balance");
        var sources=new HashMap<String,MetreErosionInventory.Source>();for(var s:tools.sources()){if(!s.patch().lineage().orElseThrow().environment().fingerprint().equals(e.fingerprint()))throw new IllegalArgumentException("Foreign abrasive stock");sources.put(s.id(),s);}
        var drivers=new TreeMap<String,Abrasion>();var used=new HashMap<String,Double>();
        for(var a:abrasion){if(drivers.putIfAbsent(a.reachId(),a)!=null||!sources.containsKey(a.sedimentSourceId())||diagnostic.reaches().stream().noneMatch(r->r.supply().id().equals(a.reachId())))throw new IllegalArgumentException("Unknown or repeated abrasion driver");double v=used.merge(a.sedimentSourceId(),a.solidFlux()*a.durationSeconds(),Double::sum);if(v>sources.get(a.sedimentSourceId()).solidCubicMetres()+1e-9)throw new IllegalArgumentException("Unfunded abrasive tools");}
        var poolKeys=new HashSet<String>();for(var p:plunges)if(!poolKeys.add(p.reachId()+"/"+p.sampleIndex())||!drivers.containsKey(p.reachId()))throw new IllegalArgumentException("Duplicate or unbound plunge");
        var ordered=plunges.stream().sorted(Comparator.comparing(Plunge::reachId).thenComparingInt(Plunge::sampleIndex)).toList();
        String evidence=MetreGenerationEvents.digest("fluvial-driver-v1",diagnostic.fingerprint(),drivers.toString(),ordered.toString(),tools.sources().stream().map(s->s.id()+"/"+s.patch().witness().patchFingerprint()).sorted().toList().toString());
        var siblings=tools.sources().stream().map(s->s.patch().lineage().orElseThrow()).toArray(MetreGenerationEvents.Lineage[]::new);
        var trace=MetreGenerationEvents.append(before.lineage().orElseThrow(),MetreGenerationEvents.Stage.FLUVIAL_DRIVER,evidence,siblings);
        double[] cuts=new double[n];var work=new Work(limits.maximumVisits());
        for(var reach:diagnostic.reaches()){var a=drivers.get(reach.supply().id());if(a==null)continue;double ratio=Math.min(1,a.solidFlux()/a.transportCapacity());
            for(var s:reach.samples()){work.tick();if(s.outflow()<=0||s.next()==null||s.regime()==Regime.OVERFALL_CRITICAL_PROXY||ratio==0||ratio==1)continue;
                var cells=wetSection(before,diagnostic,s,work);if(cells.isEmpty())continue;
                double power=Math.max(0,1000*G*s.outflow()*s.drop()-a.thresholdWattsPerSquareMetre()*cells.size());
                double energy=power*a.durationSeconds()*a.channelEfficiency()*ratio*(1-ratio)/cells.size();
                for(Point p:cells){int i=index(b,p);double add=incision(e,p,before.stagedHeight(p.x(),p.z())-cuts[i],energy,a.specificEnergyJoulesPerCubicMetre(),a.maximumIncision()-cuts[i]);if(cuts[i]+add>a.maximumIncision())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: channel incision");e.requireNatural(before.stagedHeight(p.x(),p.z())-cuts[i]-add);cuts[i]+=add;}
            }
        }
        var pools=new ArrayList<Pool>();var poolOwners=new HashSet<Integer>();
        for(var p:ordered){var r=diagnostic.reaches().stream().filter(v->v.supply().id().equals(p.reachId())).findFirst().orElseThrow();if(p.sampleIndex()>=r.samples().size())throw new IllegalArgumentException("Unknown overfall sample");var s=r.samples().get(p.sampleIndex());var a=drivers.get(p.reachId());
            if(s.next()==null||s.drop()<=0||(s.regime()!=Regime.OVERFALL_CRITICAL_PROXY&&s.regime()!=Regime.DRY))throw new IllegalArgumentException("Plunge requires an actual drop");
            if(s.outflow()==0){pools.add(empty(p,PoolState.NO_WATER));continue;}if(a.solidFlux()==0){pools.add(empty(p,PoolState.NO_ABRASIVE_TOOLS));continue;}double ratio=Math.min(1,a.solidFlux()/a.transportCapacity());if(ratio==1){pools.add(empty(p,PoolState.COVERED));continue;}
            int dx=s.next().x()-s.point().x(),dz=s.next().z()-s.point().z();double launchX=s.point().x()+.5*dx,launchZ=s.point().z()+.5*dz;
            double fall=s.drop(),x=launchX,z=launchZ;Point centre=null;boolean converged=false;
            for(int k=0;k<24;k++){work.tick();double time=Math.sqrt(2*fall/G);x=launchX+s.velocity()*time*dx;z=launchZ+s.velocity()*time*dz;Point next=new Point((int)Math.round(x),(int)Math.round(z));index(b,next);double actual=s.bedY()-before.stagedHeight(next.x(),next.z());if(actual<=0)throw new IllegalStateException("UNRESOLVED_JET_OBSTRUCTION");if(next.equals(centre)){fall=actual;converged=true;break;}centre=next;fall=actual;}
            if(!converged)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: jet receiver");double velocity=Math.hypot(s.velocity(),Math.sqrt(2*G*fall));double radius=Math.sqrt(s.outflow()/(Math.PI*velocity));
            Point lip=new Point(centre.x()+dx,centre.z()+dz);index(b,lip);double initial=before.stagedHeight(centre.x(),centre.z()),lipHeight=before.stagedHeight(lip.x(),lip.z());double floorLimit=Math.max(initial,lipHeight);double removed=0;long blocks=0;PoolState state=PoolState.BELOW_RASTER_SUPPORT;var ownedHere=new HashSet<Integer>();
            for(int iteration=0;iteration<p.iterations();iteration++){work.tick();double depth=Math.max(0,lipHeight-initial+cuts[index(b,centre)]);double spread=radius+depth*Math.tan(p.spreadingHalfAngle());if(spread>p.maximumRadius()){state=PoolState.MODEL_LIMIT_REACHED;break;}
                double impact=Math.max(0,velocity*radius/Math.max(radius,spread)-p.settlingVelocity());double energy=.5*p.sedimentDensity()*a.solidFlux()*impact*impact*(1-ratio)*p.impactEfficiency()*a.durationSeconds()/p.iterations();
                var cells=new ArrayList<Point>();for(int iz=(int)Math.floor(z-spread);iz<=(int)Math.ceil(z+spread);iz++)for(int ix=(int)Math.floor(x-spread);ix<=(int)Math.ceil(x+spread);ix++){work.tick();if(Math.hypot(ix-x,iz-z)>spread)continue;Point v=new Point(ix,iz);index(b,v);double h=before.stagedHeight(ix,iz);if(h<=floorLimit&&h<s.bedY()&&(ix-launchX)*dx+(iz-launchZ)*dz>0)cells.add(v);}
                if(cells.isEmpty()||energy==0)continue;double[] additions=new double[cells.size()];for(int k=0;k<cells.size();k++){Point v=cells.get(k);int i=index(b,v);if(poolOwners.contains(i)&&!ownedHere.contains(i))throw new IllegalStateException("UNRESOLVED_INTERACTING_JETS");double add=incision(e,v,before.stagedHeight(v.x(),v.z())-cuts[i],energy/cells.size(),a.specificEnergyJoulesPerCubicMetre(),p.maximumIncision()-cuts[i]);if(cuts[i]+add>p.maximumIncision())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: pool incision");e.requireNatural(before.stagedHeight(v.x(),v.z())-cuts[i]-add);additions[k]=add;}
                for(int k=0;k<cells.size();k++){Point v=cells.get(k);int i=index(b,v);double h=before.stagedHeight(v.x(),v.z())-cuts[i];cuts[i]+=additions[k];removed+=additions[k];blocks+=(long)Math.floor(h)-(long)Math.floor(h-additions[k]);poolOwners.add(i);ownedHere.add(i);}state=PoolState.ERODED;
            }
            pools.add(new Pool(p.reachId(),p.sampleIndex(),x,z,fall,velocity,radius,removed,blocks,state));
        }
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(before.stagedHostHeight(x,z),before.stagedHeight(x,z)-cuts[index(b,new Point(x,z))]),evidence,b,limits.maximumColumns());
        MetreGenerationEvents.derive(before,raw,MetreGenerationEvents.Stage.FLUVIAL_DRY,evidence); // validate original host and monotonic cut
        var dry=e.adopt(raw,trace,MetreGenerationEvents.Stage.FLUVIAL_DRY,evidence,false);
        long removed=0;for(int z=b.minZ();z<b.minZ()+b.depth();z++)for(int x=b.minX();x<b.minX()+b.width();x++)removed+=(long)Math.floor(before.stagedHeight(x,z))-(long)Math.floor(dry.stagedHeight(x,z));
        return new Result(before,dry,pools,removed,evidence);
    }
    private static double incision(MetreRegionalEnvironment e,Point p,double y,double energy,double specific,double limit){
        if(e.geology().isEmpty())return energy/(specific*(1+e.sample(p.x(),p.z()).rockResistance()));
        if(limit<=0&&energy>0)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: geological incision limit");
        var cut=com.geolab.worldgen.geology.GeologicalErosion.spend(e,p.x(),p.z(),y,energy,specific,Math.max(1e-9,limit));
        if(cut.unspentJPerM2()>1e-8*Math.max(1,energy))throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: geological incision work limit");
        return cut.depthMetres();
    }
    private static Pool empty(Plunge p,PoolState state){return new Pool(p.reachId(),p.sampleIndex(),0,0,0,0,0,0,0,state);}
    private static List<Point> wetSection(StagedMetrePatch dry,MetreSurfaceFlowCompiler.Result flow,Sample s,Work work){var out=new ArrayList<Point>();if(s.headY()<=s.bedY())return out;out.add(s.point());int dx=s.next().x()-s.point().x(),dz=s.next().z()-s.point().z();for(int sign:new int[]{-1,1})for(int k=1;k<=128;k++){work.tick();Point p=new Point(s.point().x()+sign*k*dz,s.point().z()-sign*k*dx);index(dry.bounds(),p);if(dry.stagedHeight(p.x(),p.z())>=s.headY()||Double.isNaN(flow.head(p)))break;out.add(p);}return out;}
}
