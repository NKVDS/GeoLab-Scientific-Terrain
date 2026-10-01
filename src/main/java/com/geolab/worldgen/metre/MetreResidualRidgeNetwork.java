package com.geolab.worldgen.metre;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import static com.geolab.worldgen.metre.MetrePeakCrown.*;

/** Derives curved native crests from the actual post-crown host. Widest-path
 * routing is a finite static proxy, not a glacier/tectonic model. Sculpting only
 * removes rock; all graph crests survive flank erosion. Explicit interior joint
 * or opposed-erosion cuts may subsequently break a crest and are reobserved. */
public final class MetreResidualRidgeNetwork {
    private MetreResidualRidgeNetwork() {}
    public enum Cause { OPPOSED_EROSION, FRACTURE_COLLAPSE }
    public record Node(String id,Point anchor,int searchRadiusMetres) {
        public Node {text(id);java.util.Objects.requireNonNull(anchor);if(searchRadiusMetres<0)throw new IllegalArgumentException("Invalid crown-node search");}
    }
    public record Station(double fraction,double crestHalfWidthMetres,double outerWidthMetres,
                          double leftSlope,double rightSlope,double maximumCutMetres) {
        public Station {
            finite(fraction,crestHalfWidthMetres,outerWidthMetres,leftSlope,rightSlope,maximumCutMetres);
            if(fraction<0||fraction>1||crestHalfWidthMetres<.5||outerWidthMetres<=crestHalfWidthMetres
                    ||leftSlope<0||rightSlope<0||maximumCutMetres<0)throw new IllegalArgumentException("Invalid native crest section");
        }
    }
    public record Notch(String id,Cause cause,Kind geometry,double fraction,double halfLengthMetres,
                        double halfWidthMetres,double depthMetres,double protectedFloorY,String evidence) {
        public Notch {
            text(id);text(evidence);java.util.Objects.requireNonNull(cause);java.util.Objects.requireNonNull(geometry);
            finite(fraction,halfLengthMetres,halfWidthMetres,depthMetres,protectedFloorY);
            if(fraction<=0||fraction>=1||halfLengthMetres<=0||halfWidthMetres<=0||depthMetres<=0
                    ||geometry==Kind.TRUNCATION||geometry==Kind.FLANK)
                throw new IllegalArgumentException("Invalid native crest interruption");
        }
    }
    public record Edge(String id,String from,String to,StagedMetrePatch.Bounds corridor,
                       double minimumCrestY,List<Station> stations,List<Notch> notches,String evidence) {
        public Edge {
            text(id);text(from);text(to);text(evidence);java.util.Objects.requireNonNull(corridor);finite(minimumCrestY);
            stations=List.copyOf(stations);notches=notches.stream().sorted(Comparator.comparing(Notch::id)).toList();
            if(from.equals(to)||stations.size()<2||stations.size()>64||notches.size()>64
                    ||stations.get(0).fraction()!=0||stations.get(stations.size()-1).fraction()!=1
                    ||stations.get(0).maximumCutMetres()!=0||stations.get(stations.size()-1).maximumCutMetres()!=0)
                throw new IllegalArgumentException("Native edge requires distinct nodes and protected complete ports");
            for(int i=1;i<stations.size();i++)if(stations.get(i).fraction()<=stations.get(i-1).fraction())throw new IllegalArgumentException("Unordered crest stations");
        }
    }
    public record Request(String parentDryFingerprint,List<Node> nodes,List<Edge> edges,int maximumColumns,
                          int maximumNodes,int maximumEdges,long maximumRouteVisits,long maximumProjectionVisits,
                          int maximumRouteSteps) {
        public Request {
            text(parentDryFingerprint);nodes=nodes.stream().sorted(Comparator.comparing(Node::id)).toList();edges=edges.stream().sorted(Comparator.comparing(Edge::id)).toList();
            if(maximumColumns<1||maximumNodes<1||maximumEdges<1||nodes.size()>maximumNodes||edges.size()>maximumEdges
                    ||maximumRouteVisits<1||maximumProjectionVisits<0||maximumRouteSteps<1)
                throw new IllegalArgumentException("Invalid frozen native crest budgets");
        }
    }
    public record Vertex(String id,Point point,double height) {}
    public record Frame(double x,double z,double height,double alongMetres,double distanceMetres,double signedSideMetres,double tx,double tz) {}
    public static final class Crest {
        private final Edge edge;
        private final List<Point> points;
        private final double[] distance,height;
        private final List<Cut> cuts;
        private Crest(Edge edge,List<Point> points,StagedMetrePatch host){
            this(edge,points,host,null);
        }
        private Crest(Edge edge,List<Point> points,StagedMetrePatch host,List<Cut> inheritedCuts){
            this.edge=edge;this.points=List.copyOf(points);distance=new double[points.size()];height=new double[points.size()];
            for(int i=0;i<points.size();i++){
                var p=points.get(i);height[i]=host.stagedHeight(p.x(),p.z());
                if(i>0){var q=points.get(i-1);distance[i]=distance[i-1]+Math.hypot((double)p.x()-q.x(),(double)p.z()-q.z());}
            }
            cuts=inheritedCuts==null?edge.notches().stream().map(n->notchCut(n,at(lengthMetres()*n.fraction()))).toList():List.copyOf(inheritedCuts);
        }
        public Edge edge(){return edge;}public List<Point> points(){return points;}public double lengthMetres(){return distance[distance.length-1];}
        public List<Cut> cuts(){return cuts;}
        public Frame at(double along){
            finite(along);if(along<0||along>lengthMetres())throw new IllegalArgumentException("Outside inherited crest arc length");
            int i=Arrays.binarySearch(distance,along);if(i<0)i=-i-1;i=Math.max(1,Math.min(points.size()-1,i));
            var a=points.get(i-1);var b=points.get(i);double len=distance[i]-distance[i-1],t=(along-distance[i-1])/len;
            return new Frame(a.x()+(b.x()-a.x())*t,a.z()+(b.z()-a.z())*t,height[i-1]+(height[i]-height[i-1])*t,along,0,0,(b.x()-a.x())/len,(b.z()-a.z())/len);
        }
        public Frame nearest(int x,int z){
            double best=Double.POSITIVE_INFINITY;Frame found=null;
            for(int i=1;i<points.size();i++){
                var a=points.get(i-1);var b=points.get(i);double dx=(double)b.x()-a.x(),dz=(double)b.z()-a.z(),len=distance[i]-distance[i-1];
                double t=Math.max(0,Math.min(1,(((double)x-a.x())*dx+((double)z-a.z())*dz)/(len*len)));
                double px=a.x()+t*dx,pz=a.z()+t*dz,d=Math.hypot(x-px,z-pz);
                if(d<best){best=d;found=new Frame(px,pz,height[i-1]+t*(height[i]-height[i-1]),distance[i-1]+t*len,d,(-dz*(x-px)+dx*(z-pz))/len,dx/len,dz/len);}
            }
            return found;
        }
        public Station section(double fraction){
            var stations=edge.stations();int i=1;while(i<stations.size()-1&&stations.get(i).fraction()<fraction)i++;
            var a=stations.get(i-1);var b=stations.get(i);double t=smooth((fraction-a.fraction())/(b.fraction()-a.fraction()));
            return new Station(fraction,lerp(a.crestHalfWidthMetres(),b.crestHalfWidthMetres(),t),lerp(a.outerWidthMetres(),b.outerWidthMetres(),t),
                    lerp(a.leftSlope(),b.leftSlope(),t),lerp(a.rightSlope(),b.rightSlope(),t),lerp(a.maximumCutMetres(),b.maximumCutMetres(),t));
        }
        public double stationDistance(int i){return distance[i];}
    }
    public record Result(StagedMetrePatch dry,Map<String,Vertex> nodes,List<Crest> crests,long routeVisits,long addedSolidCubicMetres) {
        public Result {nodes=Map.copyOf(nodes);crests=List.copyOf(crests);}
    }
    private record QueueCell(int index,double bottleneck,double length) {}
    public static Result compile(StagedMetrePatch base,Request request){
        if(!request.parentDryFingerprint().equals(base.witness().patchFingerprint())||base.witness().columns()>request.maximumColumns())
            throw new IllegalArgumentException("Wrong frozen crest host or incomplete support budget");
        Map<String,Vertex> nodes=new TreeMap<>();long[] work={0};
        for(var node:request.nodes()){
            long x0=(long)node.anchor().x()-node.searchRadiusMetres(),z0=(long)node.anchor().z()-node.searchRadiusMetres();
            long x1=(long)node.anchor().x()+node.searchRadiusMetres(),z1=(long)node.anchor().z()+node.searchRadiusMetres();
            if(x0<Integer.MIN_VALUE||z0<Integer.MIN_VALUE||x1>=Integer.MAX_VALUE||z1>=Integer.MAX_VALUE
                    ||!contains(base.bounds(),(int)x0,(int)z0)||!contains(base.bounds(),(int)x1,(int)z1))throw new IllegalArgumentException("Incomplete actual crown-node survey");
            Point best=null;double high=Double.NEGATIVE_INFINITY;
            for(long z=z0;z<=z1;z++)for(long x=x0;x<=x1;x++){
                charge(work,request.maximumRouteVisits());double y=base.stagedHeight((int)x,(int)z);
                if(y>high){high=y;best=new Point((int)x,(int)z);}
            }
            if(nodes.putIfAbsent(node.id(),new Vertex(node.id(),best,high))!=null)throw new IllegalArgumentException("Duplicate crest node");
        }
        Set<Long> locations=new HashSet<>();for(var v:nodes.values())if(!locations.add(key(v.point().x(),v.point().z())))throw new IllegalArgumentException("Distinct graph nodes resolve to one physical crown");
        List<Crest> crests=new ArrayList<>();Set<String> ids=new HashSet<>(),pairs=new HashSet<>(),processes=new HashSet<>();
        long projections=0;
        for(var edge:request.edges()){
            var a=nodes.get(edge.from());var b=nodes.get(edge.to());String pair=edge.from().compareTo(edge.to())<0?edge.from()+"/"+edge.to():edge.to()+"/"+edge.from();
            if(!ids.add(edge.id())||!pairs.add(pair)||a==null||b==null||!contains(base.bounds(),edge.corridor())
                    ||!contains(edge.corridor(),a.point().x(),a.point().z())||!contains(edge.corridor(),b.point().x(),b.point().z()))
                throw new IllegalArgumentException("Invalid, duplicate or incomplete native crest graph");
            var points=widest(base,edge,a.point(),b.point(),request,work);var crest=new Crest(edge,points,base);
            projections=Math.addExact(projections,Math.multiplyExact(base.witness().columns(),points.size()-1L+edge.notches().size()));
            if(projections>request.maximumProjectionVisits())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: complete native crest projection");
            for(var notch:edge.notches()){
                if(!processes.add(notch.id()))throw new IllegalArgumentException("Crest interruption counted twice");
                double along=crest.lengthMetres()*notch.fraction();
                if(along-notch.halfLengthMetres()<=0||along+notch.halfLengthMetres()>=crest.lengthMetres())throw new IllegalArgumentException("Interruption removes a shared crest port");
                var frame=crest.at(along);double radius=Math.hypot(notch.halfLengthMetres(),notch.halfWidthMetres());
                for(var node:nodes.values())if(Math.hypot(frame.x()-node.point().x(),frame.z()-node.point().z())<=radius)throw new IllegalArgumentException("Interruption reaches a shared crown junction");
                var cut=notchCut(notch,frame);
                if(!contains(base.bounds(),cut.bounds()))throw new IllegalArgumentException("Incomplete crest-interruption support");
            }
            double maximumWidth=edge.stations().stream().mapToDouble(Station::outerWidthMetres).max().orElseThrow();
            for(var p:points)if(!contains(base.bounds(),checked((double)p.x()-maximumWidth),checked((double)p.z()-maximumWidth))
                    ||!contains(base.bounds(),checked((double)p.x()+maximumWidth),checked((double)p.z()+maximumWidth)))
                throw new IllegalArgumentException("Crest flank leaves complete native support");
            crests.add(crest);
        }
        if(crests.isEmpty())return new Result(base,nodes,List.of(),work[0],0);
        Set<Long> protectedCrest=new HashSet<>();
        for(var c:crests)for(int i=0;i<c.points().size();i++){
            var p=c.points().get(i);protectedCrest.add(key(p.x(),p.z()));
            if(i>0){var q=c.points().get(i-1);if(p.x()!=q.x()&&p.z()!=q.z()){
                protectedCrest.add(key(q.x(),p.z()));protectedCrest.add(key(p.x(),q.z()));
            }}
        }
        String identity="native-residual-crest-v1/"+base.witness().patchFingerprint()+"/"+request.nodes()+"/"+request.edges();
        var dry=StagedMetrePatch.sampleFinalDry((x,z)->{
            double before=base.stagedHeight(x,z),removal=0;
            for(var crest:crests){
                var frame=crest.nearest(x,z);var section=crest.section(frame.alongMetres()/crest.lengthMetres());
                if(!protectedCrest.contains(key(x,z))&&frame.distanceMetres()>section.crestHalfWidthMetres()&&frame.distanceMetres()<section.outerWidthMetres()){
                    double slope=frame.signedSideMetres()>=0?section.leftSlope():section.rightSlope();
                    double cap=frame.height()-(frame.distanceMetres()-section.crestHalfWidthMetres())*slope;
                    double taper=smooth(Math.min(1,(section.outerWidthMetres()-frame.distanceMetres())/Math.max(1,section.outerWidthMetres()*.25)));
                    removal=Math.max(removal,Math.min(section.maximumCutMetres(),Math.max(0,before-cap))*taper);
                }
                for(int i=0;i<crest.edge().notches().size();i++){
                    var notch=crest.edge().notches().get(i);var cut=crest.cuts().get(i);
                    removal=Math.max(removal,Math.min(cut.removal(x,z,before),Math.max(0,before-notch.protectedFloorY())));
                }
            }
            return new StagedMetrePatch.DryColumn(base.stagedHostHeight(x,z),before-removal);
        },identity,base.bounds(),request.maximumColumns());
        dry=MetreGenerationEvents.derive(base,dry,MetreGenerationEvents.Stage.RIDGE,dry.witness().patchFingerprint());
        // A shallow notch can leave a different high rock route. Re-search the
        // final surface before calling it interrupted; do not carry stale arms.
        List<Crest> finalCrests=new ArrayList<>();
        for(var crest:crests){
            var edge=crest.edge();
            try {
                var path=widest(dry,edge,nodes.get(edge.from()).point(),nodes.get(edge.to()).point(),request,work);
                finalCrests.add(new Crest(edge,path,base,crest.cuts()));
            } catch(IllegalStateException noRoute) {
                if(!noRoute.getMessage().startsWith("NO_CREST_IN_SUPPORT"))throw noRoute;
                finalCrests.add(crest); // retain original trace to locate the proven interruption
            }
        }
        return new Result(dry,nodes,finalCrests,work[0],dry.witness().removedCubicMetres()-base.witness().removedCubicMetres());
    }
    private static List<Point> widest(StagedMetrePatch base,Edge edge,Point start,Point end,Request request,long[] work){
        var b=edge.corridor();int n=Math.toIntExact((long)b.width()*b.depth());
        double[] capacity=new double[n],length=new double[n];int[] previous=new int[n];
        Arrays.fill(capacity,Double.NEGATIVE_INFINITY);Arrays.fill(length,Double.POSITIVE_INFINITY);Arrays.fill(previous,-1);
        int first=index(b,start.x(),start.z()),last=index(b,end.x(),end.z());double h=Math.floor(base.stagedHeight(start.x(),start.z()));
        if(h<edge.minimumCrestY()||Math.floor(base.stagedHeight(end.x(),end.z()))<edge.minimumCrestY())throw new IllegalArgumentException("Crest endpoint has been eroded below its declared surviving level");
        capacity[first]=h;length[first]=0;
        PriorityQueue<QueueCell> queue=new PriorityQueue<>(Comparator.comparingDouble(QueueCell::bottleneck).reversed().thenComparingDouble(QueueCell::length).thenComparingInt(QueueCell::index));
        queue.add(new QueueCell(first,h,0));
        while(!queue.isEmpty()){
            var item=queue.remove();int i=item.index();if(item.bottleneck()!=capacity[i]||item.length()!=length[i])continue;
            if(i==last){
                // A lexicographic bottleneck/length prefix is not isotonic:
                // a long high prefix can discard a short lower prefix before
                // both encounter the same low saddle. Freeze the maximum
                // bottleneck first, then route inside that admissible surface.
                return highRoute(base,edge,start,end,capacity[last],request,work);
            }
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;charge(work,request.maximumRouteVisits());
                long nx=(long)x+dx,nz=(long)z+dz;
                if(nx<Integer.MIN_VALUE||nx>=Integer.MAX_VALUE||nz<Integer.MIN_VALUE||nz>=Integer.MAX_VALUE||!contains(b,(int)nx,(int)nz))continue;
                double low=Math.floor(base.stagedHeight((int)nx,(int)nz));
                if(dx!=0&&dz!=0)low=Math.min(low,Math.min(Math.floor(base.stagedHeight(x+dx,z)),Math.floor(base.stagedHeight(x,z+dz))));
                double next=Math.min(capacity[i],low),d=length[i]+Math.hypot(dx,dz);int j=index(b,(int)nx,(int)nz);
                if(next<edge.minimumCrestY()||next<capacity[j]||next==capacity[j]&&d>=length[j])continue;
                capacity[j]=next;length[j]=d;previous[j]=i;queue.add(new QueueCell(j,next,d));
            }
        }
        throw new IllegalStateException("NO_CREST_IN_SUPPORT: no surviving high corridor; no additive ridge");
    }
    private static List<Point> highRoute(StagedMetrePatch base,Edge edge,Point start,Point end,double bottleneck,Request request,long[] work){
        var b=edge.corridor();int n=Math.toIntExact((long)b.width()*b.depth()),first=index(b,start.x(),start.z()),last=index(b,end.x(),end.z());
        double[] cost=new double[n];int[] previous=new int[n];Arrays.fill(cost,Double.POSITIVE_INFINITY);Arrays.fill(previous,-1);cost[first]=0;
        double reference=Math.max(Math.floor(base.stagedHeight(start.x(),start.z())),Math.floor(base.stagedHeight(end.x(),end.z()))),scale=Math.max(1,reference-bottleneck);
        PriorityQueue<QueueCell> queue=new PriorityQueue<>(Comparator.comparingDouble(QueueCell::length).thenComparingInt(QueueCell::index));queue.add(new QueueCell(first,0,0));
        while(!queue.isEmpty()){
            var item=queue.remove();int i=item.index();if(item.length()!=cost[i])continue;
            if(i==last){
                List<Point> points=new ArrayList<>();for(int p=last;p>=0;p=previous[p])points.add(new Point(b.minX()+p%b.width(),b.minZ()+p/b.width()));java.util.Collections.reverse(points);
                if(points.size()-1>request.maximumRouteSteps())throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: native crest route length");return points;
            }
            int x=b.minX()+i%b.width(),z=b.minZ()+i/b.width();
            for(int dz=-1;dz<=1;dz++)for(int dx=-1;dx<=1;dx++){
                if(dx==0&&dz==0)continue;charge(work,request.maximumRouteVisits());long nx=(long)x+dx,nz=(long)z+dz;
                if(nx<Integer.MIN_VALUE||nx>=Integer.MAX_VALUE||nz<Integer.MIN_VALUE||nz>=Integer.MAX_VALUE||!contains(b,(int)nx,(int)nz))continue;
                double ground=Math.floor(base.stagedHeight((int)nx,(int)nz)),low=ground;
                if(dx!=0&&dz!=0)low=Math.min(low,Math.min(Math.floor(base.stagedHeight(x+dx,z)),Math.floor(base.stagedHeight(x,z+dz))));
                if(low<bottleneck)continue;
                double next=cost[i]+Math.hypot(dx,dz)*(1+Math.max(0,reference-ground)/scale);int j=index(b,(int)nx,(int)nz);
                if(next>=cost[j])continue;cost[j]=next;previous[j]=i;queue.add(new QueueCell(j,0,next));
            }
        }
        throw new AssertionError("Frozen widest-path bottleneck lost its complete route");
    }
    private static Cut notchCut(Notch notch,Frame frame){return new Cut(notch.id(),notch.geometry(),new Point(checked(frame.x()),checked(frame.z())),Math.atan2(frame.tz(),frame.tx()),notch.halfLengthMetres(),notch.halfWidthMetres(),notch.depthMetres(),java.util.OptionalDouble.empty(),notch.evidence());}
    private static int checked(double v){long n=Math.round(v);if(!Double.isFinite(v)||n<Integer.MIN_VALUE||n>=Integer.MAX_VALUE)throw new IllegalArgumentException("Native crest outside integer world");return (int)n;}
    private static int index(StagedMetrePatch.Bounds b,int x,int z){return (z-b.minZ())*b.width()+x-b.minX();}
    private static void charge(long[] work,long limit){if(work[0]>=limit)throw new IllegalStateException("SEARCH_EXHAUSTED_UNKNOWN: native crest discovery");work[0]++;}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
}
