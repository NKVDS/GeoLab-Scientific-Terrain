package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.BitSet;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.IntBinaryOperator;
import static com.geolab.worldgen.metre.MetrePeakCrown.*;

/** Final integer-column observations. Explicit uncalibrated geometric proxies;
 * a cut name does not certify a surviving peak, tooth, saddle or connected arm.
 * The same reader accepts staged, funded-material and approved final tops. */
public final class MetrePeakRidgeObservation {
    private MetrePeakRidgeObservation() {}
    public record Settings(int ringRadiusMetres,int minimumPeakDropMetres,int shapeDropMetres,
                           double asymmetricRadiusRatio,double tallAspectRatio,double stockyAspectRatio,
                           int minimumToothReliefMetres,int minimumToothSeparationMetres,int maximumToothHeightDifferenceMetres,
                           int minimumBlockTopColumns,int ridgeSideDistanceMetres,int minimumRidgeSideDropMetres,
                           int wideSaddleWidthMetres,int saddleNeighbourDistanceMetres,int minimumSaddleReliefMetres,
                           int maximumColumns,long maximumColumnReads) {
        public Settings {
            finite(asymmetricRadiusRatio,tallAspectRatio,stockyAspectRatio);
            if(ringRadiusMetres<2||minimumPeakDropMetres<1||shapeDropMetres<1||asymmetricRadiusRatio<=1
                    ||stockyAspectRatio<=0||tallAspectRatio<=stockyAspectRatio||minimumToothReliefMetres<1
                    ||minimumToothSeparationMetres<1||maximumToothHeightDifferenceMetres<0||minimumBlockTopColumns<2
                    ||ridgeSideDistanceMetres<2||minimumRidgeSideDropMetres<1||wideSaddleWidthMetres<2
                    ||saddleNeighbourDistanceMetres<2||minimumSaddleReliefMetres<1||maximumColumns<1||maximumColumnReads<1)
                throw new IllegalArgumentException("Invalid fixed native peak/ridge observation proxies");
        }
        /** Test/design starting values, NOT scientific calibration or release defaults. */
        public static Settings teaching(int maximumColumns,long maximumReads){return new Settings(48,8,16,1.7,1.3,.55,4,8,28,4,16,8,12,8,4,maximumColumns,maximumReads);}
    }
    public record Peak(String id,Point anchor,int solidTopY,Set<String> labels,int effectiveCirqueFaces,
                       double minimumShapeRadiusMetres,double maximumShapeRadiusMetres,double aspectRatio,
                       List<MetreSummitTopology.Point> crownSummits,MetreSummitTopology.Extent extent) {
        public Peak {labels=Set.copyOf(labels);crownSummits=List.copyOf(crownSummits);}
    }
    public record Section(Point centre,int solidTopY,double alongMetres,int leftDropMetres,int rightDropMetres,
                          int topWidthMetres,boolean bothSidesResolved) {}
    public record Saddle(Point point,int solidTopY,double alongMetres,int topWidthMetres,boolean wide,boolean breach) {}
    public record Ridge(String id,Set<String> labels,List<Section> sections,List<Saddle> saddles,boolean connected) {
        public Ridge {labels=Set.copyOf(labels);sections=List.copyOf(sections);saddles=List.copyOf(saddles);}
    }
    public record Branch(String nodeId,Point point,List<String> survivingArms) {public Branch {survivingArms=List.copyOf(survivingArms);}}
    public record Evidence(String finalSurfaceFingerprint,List<Peak> peaks,List<Ridge> ridges,List<Branch> branches,
                           long sampledColumns,long columnReads,String scope) {
        public Evidence {text(finalSurfaceFingerprint);peaks=List.copyOf(peaks);ridges=List.copyOf(ridges);branches=List.copyOf(branches);}
    }
    private static final class Surface {
        final StagedMetrePatch.Bounds bounds;final IntBinaryOperator reader;final Settings settings;
        final int[] heights;final BitSet sampled=new BitSet();long reads;
        Surface(StagedMetrePatch.Bounds b,IntBinaryOperator reader,Settings s){bounds=b;this.reader=reader;settings=s;heights=new int[Math.toIntExact((long)b.width()*b.depth())];}
        int at(int x,int z){
            if(!contains(bounds,x,z))throw new IllegalArgumentException("Final peak/ridge observation outside complete native support");
            if(reads>=settings.maximumColumnReads())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: final peak/ridge column survey");reads++;
            int i=(z-bounds.minZ())*bounds.width()+x-bounds.minX();
            if(!sampled.get(i)){heights[i]=reader.applyAsInt(x,z);sampled.set(i);}return heights[i];
        }
    }
    public static Evidence observe(StagedMetrePatch original,StagedMetrePatch finalDry,List<MetrePeakCrown.Proposal> proposals,
                                   List<MetreCirqueDryAdapter.Cut> cirques,MetreResidualRidgeNetwork.Result graph,Settings settings){
        return observeFinalSurface(original,finalDry.bounds(),finalDry.witness().patchFingerprint(),
                (x,z)->Math.toIntExact((long)Math.floor(finalDry.stagedHeight(x,z))),proposals,cirques,graph,settings);
    }
    public static Evidence observeFinalSurface(StagedMetrePatch original,StagedMetrePatch.Bounds bounds,String fingerprint,
            IntBinaryOperator solidTop,List<MetrePeakCrown.Proposal> proposals,List<MetreCirqueDryAdapter.Cut> cirques,
            MetreResidualRidgeNetwork.Result graph,Settings settings){
        java.util.Objects.requireNonNull(original);java.util.Objects.requireNonNull(solidTop);java.util.Objects.requireNonNull(graph);text(fingerprint);
        if(!original.bounds().equals(bounds)||original.witness().columns()>settings.maximumColumns())throw new IllegalArgumentException("Incomplete final peak/ridge support budget");
        Map<String,MetreCirqueDryAdapter.Cut> parents=new java.util.TreeMap<>();
        for(var cut:cirques)if(parents.putIfAbsent(cut.id(),cut)!=null)throw new IllegalArgumentException("Duplicate native cirque observation parent");
        Surface surface=new Surface(bounds,solidTop,settings);List<Peak> peaks=new ArrayList<>();
        for(var proposal:proposals.stream().sorted(Comparator.comparing(MetrePeakCrown.Proposal::id)).toList()){
            if(!proposal.parentDryFingerprint().equals(original.witness().patchFingerprint()))throw new IllegalArgumentException("Stale crown observation parent");
            for(String id:proposal.cirqueIds())if(!parents.containsKey(id))throw new IllegalArgumentException("Unknown native cirque face, no fabricated horn enclosure");
            peaks.add(peak(original,surface,fingerprint,proposal,parents));
        }
        List<Ridge> ridges=new ArrayList<>();
        for(var crest:graph.crests())ridges.add(ridge(surface,crest));
        List<Branch> branches=new ArrayList<>();
        for(var node:graph.nodes().values().stream().sorted(Comparator.comparing(MetreResidualRidgeNetwork.Vertex::id)).toList()){
            List<String> arms=new ArrayList<>();List<double[]> directions=new ArrayList<>();
            for(int i=0;i<graph.crests().size();i++){
                var crest=graph.crests().get(i);var edge=crest.edge();if(!ridges.get(i).connected()||!edge.from().equals(node.id())&&!edge.to().equals(node.id()))continue;
                double d=Math.min(settings.saddleNeighbourDistanceMetres()*2,crest.lengthMetres()*.3);
                var p=crest.at(edge.from().equals(node.id())?d:crest.lengthMetres()-d);
                double dx=p.x()-node.point().x(),dz=p.z()-node.point().z(),length=Math.hypot(dx,dz);
                if(length==0)continue;double[] direction={dx/length,dz/length};
                if(directions.stream().anyMatch(a->a[0]*direction[0]+a[1]*direction[1]>.85))continue;
                directions.add(direction);arms.add(edge.id());
            }
            if(arms.size()>=3)branches.add(new Branch(node.id(),node.point(),arms));
        }
        return new Evidence(fingerprint,peaks,ridges,branches,surface.sampled.cardinality(),surface.reads,
                "exact final quantized columns; bounded static geomorphology proxies; no global prominence, dynamic ice, walkability or game-block certification");
    }
    private static Peak peak(StagedMetrePatch original,Surface h,String fingerprint,MetrePeakCrown.Proposal p,Map<String,MetreCirqueDryAdapter.Cut> parents){
        var s=h.settings;var b=p.support();
        var topology=MetreSummitTopology.observeFinalSurface(b,fingerprint+"/crown/"+p.id(),h::at,s.minimumToothReliefMetres(),s.maximumColumns());
        List<MetreSummitTopology.Point> tops=new ArrayList<>();
        for(var summit:topology.summits()){
            var point=summit.summit();
            // Secondary teeth merge into a higher crown inside the ring; their
            // measured closed saddle, rather than isolation from that parent,
            // proves the surviving local top.
            if(summit.hasClosedSaddle()||localClosed(h,point.x(),point.z(),point.solidTopY(),s.ringRadiusMetres(),s.minimumPeakDropMetres()))tops.add(point);
        }
        tops.sort(Comparator.comparingInt(MetreSummitTopology.Point::solidTopY).reversed().thenComparingInt(MetreSummitTopology.Point::x).thenComparingInt(MetreSummitTopology.Point::z));
        Set<String> labels=new HashSet<>();Point anchor=p.anchor();int top=h.at(anchor.x(),anchor.z());
        int originalAnchorTop=Math.toIntExact((long)Math.floor(original.stagedHeight(anchor.x(),anchor.z())));
        if(localClosedOriginal(original,anchor,s.ringRadiusMetres(),s.minimumPeakDropMetres())
                &&!localClosed(h,anchor.x(),anchor.z(),top,s.ringRadiusMetres(),s.minimumPeakDropMetres())
                &&originalAnchorTop-top>=s.minimumPeakDropMetres()
                &&p.cuts().stream().anyMatch(c->c.kind()==Kind.BREACH&&c.removal(p.anchor().x(),p.anchor().z(),originalAnchorTop)>0))
            labels.add("geolab:breached_peak");
        if(tops.isEmpty()){
            return new Peak(p.id(),anchor,top,labels,0,0,0,0,List.of(),MetreSummitTopology.Extent.BOUNDARY_CENSORED);
        }
        var primary=tops.get(0);anchor=new Point(primary.x(),primary.z());top=primary.solidTopY();
        double min=Double.POSITIVE_INFINITY,max=0;boolean radiusClosed=true;List<Double> angles=new ArrayList<>();double maximumParentFloor=Double.NEGATIVE_INFINITY;
        for(int i=0;i<16;i++){
            double angle=i*Math.PI/8;int found=0;
            for(int r=1;r<=s.ringRadiusMetres();r++){
                int x=round(anchor.x()+r*Math.cos(angle)),z=round(anchor.z()+r*Math.sin(angle));
                if(!contains(h.bounds,x,z)){radiusClosed=false;break;}
                if((long)top-h.at(x,z)>=s.shapeDropMetres()){found=r;break;}
            }
            if(found==0){found=s.ringRadiusMetres();radiusClosed=false;}min=Math.min(min,found);max=Math.max(max,found);
        }
        for(String id:p.cirqueIds()){
            var face=parents.get(id);int x=round(face.xMetres()),z=round(face.zMetres());
            int mx=round(anchor.x()+(face.xMetres()-anchor.x())*.6),mz=round(anchor.z()+(face.zMetres()-anchor.z())*.6);
            if(!contains(h.bounds,x,z)||!contains(h.bounds,mx,mz))continue;
            if((long)top-h.at(x,z)>=2L*s.shapeDropMetres()&&(long)top-h.at(mx,mz)>=s.shapeDropMetres()){
                angles.add(Math.atan2(face.zMetres()-anchor.z(),face.xMetres()-anchor.x()));maximumParentFloor=Math.max(maximumParentFloor,h.at(x,z));
            }
        }
        var plateau=plateau(h,anchor,top,p.support());
        boolean horn=radiusClosed&&enclosed(angles)&&plateau.widthMetres()<min;
        labels.add(horn?"geolab:horn":"geolab:blunt_peak");
        if(horn){labels.add(max/min>=s.asymmetricRadiusRatio()?"geolab:horn_asymmetric":"geolab:horn_symmetric");if(angles.size()>=4)labels.add("geolab:residual_polyhedral_peak");}
        double aspect=(top-(Double.isFinite(maximumParentFloor)?maximumParentFloor:lowestRing(h,anchor,s.ringRadiusMetres())))/(2*max);
        if(horn&&aspect>=s.tallAspectRatio())labels.add("geolab:tall_narrow_peak");
        if(horn&&aspect<=s.stockyAspectRatio())labels.add("geolab:low_stocky_peak");
        List<MetreSummitTopology.Point> crown=new ArrayList<>();
        for(var point:tops)if((long)top-point.solidTopY()<=s.maximumToothHeightDifferenceMetres()
                &&crown.stream().noneMatch(q->Math.hypot((double)q.x()-point.x(),(double)q.z()-point.z())<s.minimumToothSeparationMetres()))crown.add(point);
        if(crown.size()==2)labels.add("geolab:double_peak");if(crown.size()>=2)labels.add("geolab:toothed_peak");
        boolean actualBlock=p.cuts().stream().anyMatch(c->c.kind()==Kind.BLOCK_FACE&&removedBy(original,h,c));
        if(plateau.columns()>=s.minimumBlockTopColumns()&&actualBlock)labels.add("geolab:blocky_peak");
        boolean truncated=p.cuts().stream().anyMatch(c->c.kind()==Kind.TRUNCATION&&removedBy(original,h,c)
                &&Math.abs(primary.solidTopY()-Math.floor(c.truncationY().orElseThrow()))<=1);
        if(truncated&&plateau.columns()>=s.minimumBlockTopColumns())labels.add("geolab:truncated_peak");
        int originalTop=Math.toIntExact((long)Math.floor(original.stagedHeight(primary.x(),primary.z())));
        if(originalTop-top>=s.minimumPeakDropMetres())labels.add("geolab:residual_peak");
        return new Peak(p.id(),anchor,top,labels,angles.size(),min,max,aspect,crown,MetreSummitTopology.Extent.CLOSED_IN_SUPPORT);
    }
    private static boolean removedBy(StagedMetrePatch original,Surface h,Cut cut){
        var b=cut.bounds();for(int z=b.minZ();z<(long)b.minZ()+b.depth();z++)for(int x=b.minX();x<(long)b.minX()+b.width();x++)
            if(cut.removal(x,z,original.stagedHeight(x,z))>0&&h.at(x,z)<Math.floor(original.stagedHeight(x,z)))return true;return false;
    }
    private record Plateau(int columns,int widthMetres) {}
    private static Plateau plateau(Surface h,Point point,int top,StagedMetrePatch.Bounds support){
        var queue=new java.util.ArrayDeque<Point>();Set<Long> seen=new HashSet<>();queue.add(point);seen.add(key(point.x(),point.z()));
        int x0=point.x(),x1=x0,z0=point.z(),z1=z0,count=0;
        while(!queue.isEmpty()){
            var p=queue.remove();count++;x0=Math.min(x0,p.x());x1=Math.max(x1,p.x());z0=Math.min(z0,p.z());z1=Math.max(z1,p.z());
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;long x=(long)p.x()+dx,z=(long)p.z()+dz;
                if(x<Integer.MIN_VALUE||x>=Integer.MAX_VALUE||z<Integer.MIN_VALUE||z>=Integer.MAX_VALUE||!contains(support,(int)x,(int)z))continue;
                long key=key((int)x,(int)z);if(seen.add(key)&&h.at((int)x,(int)z)==top)queue.add(new Point((int)x,(int)z));
            }
        }
        return new Plateau(count,Math.max(x1-x0+1,z1-z0+1));
    }
    private static boolean localClosed(Surface h,int x,int z,int top,int radius,int drop){
        for(int i=0;i<16;i++){
            double a=i*Math.PI/8;int px=round(x+radius*Math.cos(a)),pz=round(z+radius*Math.sin(a));
            if(!contains(h.bounds,px,pz)||h.at(px,pz)>(long)top-drop)return false;
        }return true;
    }
    private static boolean localClosedOriginal(StagedMetrePatch h,Point p,int radius,int drop){
        double top=Math.floor(h.stagedHeight(p.x(),p.z()));
        for(int i=0;i<16;i++){double a=i*Math.PI/8;int x=round(p.x()+radius*Math.cos(a)),z=round(p.z()+radius*Math.sin(a));
            if(!contains(h.bounds(),x,z)||Math.floor(h.stagedHeight(x,z))>top-drop)return false;}return true;
    }
    private static int lowestRing(Surface h,Point p,int radius){int low=Integer.MAX_VALUE;for(int i=0;i<16;i++){double a=i*Math.PI/8;low=Math.min(low,h.at(round(p.x()+radius*Math.cos(a)),round(p.z()+radius*Math.sin(a))));}return low;}
    private static boolean enclosed(List<Double> angles){
        if(angles.size()<3)return false;angles.sort(Double::compare);
        for(int i=0;i<angles.size();i++){double gap=(i+1==angles.size()?angles.get(0)+2*Math.PI:angles.get(i+1))-angles.get(i);if(gap>=Math.PI-.05)return false;}return true;
    }
    private static Ridge ridge(Surface h,MetreResidualRidgeNetwork.Crest crest){
        var settings=h.settings;List<Section> sections=new ArrayList<>();List<Saddle> saddles=new ArrayList<>();Set<String> labels=new HashSet<>();boolean connected=true;
        List<Point> points=crest.points();
        for(int i=0;i<points.size();i++){
            var p=points.get(i);double along=crest.stationDistance(i);var frame=crest.at(along);int y=h.at(p.x(),p.z());
            if(y<crest.edge().minimumCrestY())connected=false;
            if(i>0){var q=points.get(i-1);if(q.x()!=p.x()&&q.z()!=p.z()
                    &&(h.at(q.x(),p.z())<crest.edge().minimumCrestY()||h.at(p.x(),q.z())<crest.edge().minimumCrestY()))connected=false;}
            int left=0,right=0,width=0;boolean resolved=true;
            for(int side:new int[]{-1,1}){
                int reach=0;for(int r=1;r<=settings.ridgeSideDistanceMetres();r++){
                    int x=round(p.x()-frame.tz()*r*side),z=round(p.z()+frame.tx()*r*side);
                    if(!contains(h.bounds,x,z)){resolved=false;break;}
                    long drop=(long)y-h.at(x,z);if(r==settings.ridgeSideDistanceMetres()){if(side<0)right=Math.toIntExact(drop);else left=Math.toIntExact(drop);}
                    if(reach==0&&drop>=settings.minimumRidgeSideDropMetres())reach=r;
                }
                if(reach==0){resolved=false;reach=settings.ridgeSideDistanceMetres();}width+=reach;
            }
            sections.add(new Section(p,y,along,left,right,width,resolved));
        }
        boolean one=sections.stream().anyMatch(s->Math.max(s.leftDropMetres(),s.rightDropMetres())>=settings.minimumRidgeSideDropMetres());
        boolean two=sections.stream().anyMatch(s->Math.min(s.leftDropMetres(),s.rightDropMetres())>=settings.minimumRidgeSideDropMetres());
        if(one)labels.add("geolab:ridge");if(two)labels.add("geolab:two_sided_ridge");else if(one)labels.add("geolab:one_sided_ridge");
        if(sections.stream().anyMatch(s->s.bothSidesResolved()&&s.topWidthMetres()<settings.wideSaddleWidthMetres()))labels.add("geolab:narrow_ridge");
        if(sections.stream().anyMatch(s->s.bothSidesResolved()&&s.topWidthMetres()>=settings.wideSaddleWidthMetres()))labels.add("geolab:wide_ridge");
        List<Double> toothPositions=new ArrayList<>();double lastSaddle=Double.NEGATIVE_INFINITY,lastTooth=Double.NEGATIVE_INFINITY;
        for(int i=1;i<sections.size()-1;i++){
            var section=sections.get(i);double along=section.alongMetres(),span=settings.saddleNeighbourDistanceMetres();
            if(along<span||along+span>crest.lengthMetres())continue;
            var before=crest.at(along-span);var after=crest.at(along+span);int a=h.at(round(before.x()),round(before.z())),b=h.at(round(after.x()),round(after.z()));
            if((long)section.solidTopY()-Math.max(a,b)>=settings.minimumSaddleReliefMetres()&&along-lastTooth>=span){toothPositions.add(along);lastTooth=along;}
            if((long)Math.min(a,b)-section.solidTopY()<settings.minimumSaddleReliefMetres()||along-lastSaddle<span)continue;
            boolean breach=section.solidTopY()<crest.edge().minimumCrestY()
                    &&crest.cuts().stream().anyMatch(c->c.removal(section.centre().x(),section.centre().z(),crest.at(along).height())>0);
            if(!breach&&(!section.bothSidesResolved()||Math.min(section.leftDropMetres(),section.rightDropMetres())<settings.minimumSaddleReliefMetres()))continue;
            boolean wide=section.topWidthMetres()>=settings.wideSaddleWidthMetres();
            saddles.add(new Saddle(section.centre(),section.solidTopY(),along,section.topWidthMetres(),wide,breach));lastSaddle=along;
            labels.add(breach?"geolab:ridge_breach":wide?"geolab:wide_col":"geolab:narrow_pass");
        }
        if(saddles.stream().filter(s->!s.breach()).count()>=2)labels.add("geolab:saddle_chain");
        // Broad plateau teeth need not drop inside one short stencil. Count
        // only actual raised rock between two measured low sections as well.
        for(int i=1;i<saddles.size();i++){
            var a=saddles.get(i-1);var b=saddles.get(i);int high=Integer.MIN_VALUE;double position=0;
            for(var section:sections)if(section.alongMetres()>a.alongMetres()&&section.alongMetres()<b.alongMetres()&&section.solidTopY()>high){high=section.solidTopY();position=section.alongMetres();}
            if((long)high-Math.max(a.solidTopY(),b.solidTopY())>=settings.minimumSaddleReliefMetres()
                    &&toothPositions.stream().noneMatch(t->t>a.alongMetres()&&t<b.alongMetres()))toothPositions.add(position);
        }
        if(toothPositions.size()>=2)labels.add("geolab:toothed_ridge");if(!connected)labels.add("geolab:broken_ridge");
        boolean block=crest.cuts().stream().anyMatch(c->c.kind()==Kind.BLOCK_FACE&&sections.stream().anyMatch(s->s.solidTopY()<Math.floor(crest.at(s.alongMetres()).height())&&c.removal(s.centre().x(),s.centre().z(),crest.at(s.alongMetres()).height())>0));
        boolean rounding=crest.cuts().stream().anyMatch(c->c.kind()==Kind.ROUNDING&&sections.stream().anyMatch(s->s.solidTopY()<Math.floor(crest.at(s.alongMetres()).height())&&c.removal(s.centre().x(),s.centre().z(),crest.at(s.alongMetres()).height())>0));
        if(block&&one)labels.add("geolab:blocky_ridge");if(rounding&&one)labels.add("geolab:blunted_ridge");
        return new Ridge(crest.edge().id(),labels,sections,saddles,connected);
    }
    private static int round(double value){long n=Math.round(value);if(!Double.isFinite(value)||n<Integer.MIN_VALUE||n>=Integer.MAX_VALUE)throw new IllegalArgumentException("Native observation outside integer world");return (int)n;}
}
