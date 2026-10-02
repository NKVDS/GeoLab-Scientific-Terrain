package com.geolab.worldgen.metre;

import java.util.*;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.*;

/** Frozen simplified ancient ice envelopes, independently cut source stock and
 * ice-potential transport. AncientIce field alone is never a placement permit.
 * Ice can carry debris across a bedrock rise, but only inside a supplied ice
 * envelope down its frozen surface potential. No glacier dynamics are solved. */
public final class MetreAncientIceHistory {
    private MetreAncientIceHistory(){}
    public record Epoch(String id,double yearsBeforePresent,List<MetreDepositProfiles.Section> axis,String evidence){
        public Epoch {MetreGenerationEvents.text(id);MetreGenerationEvents.text(evidence);axis=List.copyOf(axis);MetreDepositProfiles.finite(yearsBeforePresent);if(yearsBeforePresent<=0)throw new IllegalArgumentException("Ancient epoch required");MetreDepositProfiles.validate(axis);for(int i=1;i<axis.size();i++)if(axis.get(i).value()>axis.get(i-1).value())throw new IllegalArgumentException("Ice flow potential rises downstream");}
    }
    /** Independently surveyed or upstream-compiled source columns. This
     * compiler neither invents a plucking pit nor fits removal to demand. */
    public record Removal(Point point,double beforeY,double afterY){
        public Removal {Objects.requireNonNull(point);MetreDepositProfiles.finite(beforeY,afterY);if(afterY>=beforeY)throw new IllegalArgumentException("Source column needs positive independent removal");}
    }
    public record SourceProposal(String id,String epochId,List<Removal> columns,SpatialMetreMaterialLedger.DepositMaterial lithology,String evidence){
        public SourceProposal {MetreGenerationEvents.text(id);MetreGenerationEvents.text(epochId);MetreGenerationEvents.text(evidence);Objects.requireNonNull(lithology);columns=List.copyOf(columns).stream().sorted(Comparator.comparingInt((Removal r)->r.point().z()).thenComparingInt(r->r.point().x())).toList();if(columns.isEmpty())throw new IllegalArgumentException("Missing source survey");var positions=new HashSet<Point>();for(var column:columns)if(!positions.add(column.point()))throw new IllegalArgumentException("Duplicate surveyed source column");}
        public StagedMetrePatch.Bounds bounds(){long minX=Long.MAX_VALUE,minZ=Long.MAX_VALUE,maxX=Long.MIN_VALUE,maxZ=Long.MIN_VALUE;for(var c:columns){minX=Math.min(minX,c.point().x());maxX=Math.max(maxX,c.point().x());minZ=Math.min(minZ,c.point().z());maxZ=Math.max(maxZ,c.point().z());}return new StagedMetrePatch.Bounds((int)minX,(int)minZ,Math.toIntExact(maxX-minX+1),Math.toIntExact(maxZ-minZ+1));}
    }
    public record Source(SourceProposal proposal,MetreErosionInventory.Source measured,Point start){}
    public record IceCell(double surfaceY,double along,double lateralDistance,double halfWidth,boolean occupied){}
    public record Route(List<Point> points,long examinedEdges,String fingerprint){public Route {points=List.copyOf(points);}}
    public static final class Frozen {
        private final StagedMetrePatch before,dry;private final List<Epoch> epochs;private final List<Source> sources;
        private final Map<String,IceCell[]> cells;private final String fingerprint;private final MetreErosionInventory inventory;
        private Frozen(StagedMetrePatch before,StagedMetrePatch dry,List<Epoch> epochs,List<Source> sources,Map<String,IceCell[]> cells,String fp){this.before=before;this.dry=dry;this.epochs=List.copyOf(epochs);this.sources=List.copyOf(sources);this.cells=Map.copyOf(cells);this.fingerprint=fp;this.inventory=new MetreErosionInventory(sources.stream().map(Source::measured).toList());}
        public StagedMetrePatch dry(){return dry;}public StagedMetrePatch before(){return before;}public List<Epoch> epochs(){return epochs;}
        public List<Source> sources(){return sources;}public String fingerprint(){return fingerprint;}public MetreErosionInventory inventory(){return inventory;}
        public Source source(String id){return sources.stream().filter(s->s.measured().id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown glacial source"));}
        public Epoch epoch(String id){return epochs.stream().filter(e->e.id().equals(id)).findFirst().orElseThrow(()->new IllegalArgumentException("Unknown ancient epoch"));}
        public IceCell cell(String epoch,Point p){var c=cells.get(epoch);if(c==null)throw new IllegalArgumentException("Unknown ice envelope");return c[index(dry.bounds(),p)];}
        public Route route(String epoch,Point start,Point end,int maximumSteps,long maximumEdges){
            epoch(epoch);index(dry.bounds(),start);index(dry.bounds(),end);if(maximumSteps<1||maximumEdges<1||!cell(epoch,start).occupied()||!cell(epoch,end).occupied())throw new IllegalArgumentException("Ice transport endpoints need occupied ancient ice");
            var queue=new ArrayDeque<Point>();var prior=new HashMap<Point,Point>();var steps=new HashMap<Point,Integer>();queue.add(start);steps.put(start,0);long work=0;boolean limited=false;
            while(!queue.isEmpty()){var p=queue.remove();if(p.equals(end)){var path=new ArrayList<Point>();for(Point at=p;at!=null;at=prior.get(at))path.add(at);Collections.reverse(path);return new Route(path,work,MetreGenerationEvents.digest(fingerprint,epoch,path.toString()));}
                if(steps.get(p)>=maximumSteps){limited=true;continue;}for(var q:neighbours(dry.bounds(),p)){if(++work>maximumEdges)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: ancient transport edges");var a=cell(epoch,p);var b=cell(epoch,q);if(steps.containsKey(q)||!b.occupied()||b.surfaceY()>a.surfaceY()+1e-9||b.along()+1e-9<a.along())continue;prior.put(q,p);steps.put(q,steps.get(p)+1);queue.add(q);}}
            throw new IllegalStateException(limited?"SEARCH_EXHAUSTED_UNKNOWN: ancient route steps":"NO_ANCIENT_ICE_TRANSPORT_ROUTE");
        }
    }
    public static Frozen freeze(StagedMetrePatch base,List<Epoch> input,List<SourceProposal> sourceInput,
            int maximumColumns,int maximumEpochs,int maximumSources,long maximumVisits){
        var common=base.lineage().orElseThrow().environment();var bounds=base.bounds();int count=Math.multiplyExact(bounds.width(),bounds.depth());
        if(maximumColumns<count||maximumEpochs<1||input.isEmpty()||input.size()>maximumEpochs||maximumEpochs>32||maximumSources<1||sourceInput.isEmpty()||sourceInput.size()>maximumSources||maximumVisits<1)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete ancient history");
        var epochs=input.stream().sorted(Comparator.comparingDouble(Epoch::yearsBeforePresent).reversed().thenComparing(Epoch::id)).toList();var cells=new TreeMap<String,IceCell[]>();long visits=0;IceCell[] older=null;
        for(var epoch:epochs){if(cells.containsKey(epoch.id())||older!=null&&epoch.yearsBeforePresent()>=epochs.get(cells.size()-1).yearsBeforePresent())throw new IllegalArgumentException("Duplicate or unordered glacial history");IceCell[] field=new IceCell[count];
            for(int z=bounds.minZ();z<bounds.minZ()+bounds.depth();z++)for(int x=bounds.minX();x<bounds.minX()+bounds.width();x++){
                visits=Math.addExact(visits,epoch.axis().size());if(visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: ancient envelope survey");var s=MetreDepositProfiles.sample(epoch.axis(),x,z);var first=epoch.axis().get(0).centre();var second=epoch.axis().get(1).centre();var last=epoch.axis().get(epoch.axis().size()-1).centre();var penultimate=epoch.axis().get(epoch.axis().size()-2).centre();
                boolean beyondStart=(x-(double)first.x())*(second.x()-(double)first.x())+(z-(double)first.z())*(second.z()-(double)first.z())<0;
                boolean beyondEnd=(x-(double)last.x())*(last.x()-(double)penultimate.x())+(z-(double)last.z())*(last.z()-(double)penultimate.z())>0;
                boolean inside=!beyondStart&&!beyondEnd&&s.distance()<s.halfWidth()&&s.value()>base.stagedHeight(x,z);
                if(inside){common.requireNatural(s.value());if(common.sample(x,z).ancientIce()<=0)throw new IllegalArgumentException("Ancient envelope contradicts common ice history");}
                int i=index(bounds,new Point(x,z));if(older!=null&&inside&&!older[i].occupied())throw new IllegalArgumentException("Retreat envelope expands beyond previous ice extent");field[i]=new IceCell(s.value(),s.along(),s.distance(),s.halfWidth(),inside);
            }cells.put(epoch.id(),field);older=field;
        }
        var sourceProposals=sourceInput.stream().sorted(Comparator.comparing(SourceProposal::id)).toList();var sourceIds=new HashSet<String>();var surveyed=new HashMap<Point,Removal>();
        for(int k=0;k<sourceProposals.size();k++){
            var source=sourceProposals.get(k);var field=cells.get(source.epochId());var sourceBounds=source.bounds();
            if(!sourceIds.add(source.id())||field==null||!contains(bounds,sourceBounds)||sourceBounds.equals(bounds))throw new IllegalArgumentException("Duplicate, incomplete or unbound independent glacial source");
            for(int j=0;j<k;j++)if(overlaps(sourceBounds,sourceProposals.get(j).bounds()))throw new IllegalArgumentException("Overlapping glacial source credit supports");
            visits=Math.addExact(visits,(long)sourceBounds.width()*sourceBounds.depth());if(visits>maximumVisits)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: source survey");
            for(var column:source.columns()){
                if(!field[index(bounds,column.point())].occupied()||Double.compare(base.stagedHeight(column.point().x(),column.point().z()),column.beforeY())!=0)throw new IllegalArgumentException("Surveyed source has another host or lies outside ancient ice");
                common.requireNatural(column.afterY());if(surveyed.putIfAbsent(column.point(),column)!=null)throw new IllegalArgumentException("Repeated source removal");
            }
        }
        String fp=MetreGenerationEvents.digest("ancient-ice-history-v1",base.witness().patchFingerprint(),epochs.toString(),sourceProposals.toString());
        var history=MetreGenerationEvents.append(base.lineage().orElseThrow(),MetreGenerationEvents.Stage.ANCIENT_ICE_EXECUTION,fp);
        var raw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(base.stagedHostHeight(x,z),surveyed.containsKey(new Point(x,z))?surveyed.get(new Point(x,z)).afterY():base.stagedHeight(x,z)),fp,bounds,maximumColumns);
        MetreGenerationEvents.derive(base,raw,MetreGenerationEvents.Stage.GLACIAL_EROSION,fp);
        var dry=common.adopt(raw,history,MetreGenerationEvents.Stage.GLACIAL_EROSION,fp,false);var sources=new ArrayList<Source>();
        for(int k=0;k<sourceProposals.size();k++){var p=sourceProposals.get(k);var measuredRaw=StagedMetrePatch.sampleFinalDry((x,z)->new StagedMetrePatch.DryColumn(base.stagedHeight(x,z),dry.stagedHeight(x,z)),fp+"/"+p.id(),p.bounds(),maximumColumns);
            MetreGenerationEvents.incrementalSource(base,measuredRaw);var measured=common.adopt(measuredRaw,dry.lineage().orElseThrow(),MetreGenerationEvents.Stage.DETACHMENT,p.evidence(),false);Point startPoint=null;double lowest=Double.POSITIVE_INFINITY;for(var c:p.columns())if(Math.floor(c.beforeY())>Math.floor(c.afterY())&&c.afterY()<lowest){startPoint=c.point();lowest=c.afterY();}if(startPoint==null)throw new IllegalArgumentException("Surveyed glacial source is below voxel resolution");sources.add(new Source(p,new MetreErosionInventory.Source(p.id(),measured),startPoint));}
        return new Frozen(base,dry,epochs,sources,cells,fp);
    }
    static int index(StagedMetrePatch.Bounds b,Point p){if(!contains(b,p))throw new IllegalArgumentException("Outside ancient support");return (p.z()-b.minZ())*b.width()+p.x()-b.minX();}
    static List<Point> neighbours(StagedMetrePatch.Bounds b,Point p){var out=new ArrayList<Point>();for(int[] d:new int[][]{{-1,0},{0,-1},{0,1},{1,0}}){long x=(long)p.x()+d[0],z=(long)p.z()+d[1];if(x>=b.minX()&&z>=b.minZ()&&x<(long)b.minX()+b.width()&&z<(long)b.minZ()+b.depth())out.add(new Point((int)x,(int)z));}return out;}
}
