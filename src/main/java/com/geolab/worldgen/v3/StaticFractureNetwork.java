package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.HashSet;

/**
 * Bounded 3-D face-connected paths through a typed dry host. Geometry is planned
 * once, then a common-inlet/equal-elevation-outlet solve supplies static heads. Joint strike,
 * rock joint density, debris thickness and obstruction all affect actual paths.
 * One block is a display proxy, not the measured width of a natural fracture.
 */
public final class StaticFractureNetwork {
    public static final int MAX_EXPANSIONS=8192,MAX_VOXELS=4096,MAX_HORIZONTAL_SPAN=240;
    public enum Status { CONNECTED, NO_ROUTE, SEARCH_BUDGET, INVALID_PORT }
    public enum Fill { AIR, WATER }
    public record Voxel(int x,int y,int z) {}
    public record Column(int x,int z) {}
    public record Span(int minY,int maxY,Fill fill) {}
    public record Host(double surface,double sedimentBottom,double jointStrike,double jointDensity,
                       double sedimentConductivity,boolean obstruction){
        public Host{
            for(double v:new double[]{surface,sedimentBottom,jointStrike,jointDensity,sedimentConductivity})
                if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite underground host");
            if(sedimentBottom>surface+1e-7||jointDensity<0||jointDensity>1||sedimentConductivity<0)
                throw new IllegalArgumentException("Invalid underground material facts");
        }
        double conductivity(int y){
            if(obstruction)return 0;
            if(y>=sedimentBottom&&sedimentConductivity>0)return sedimentConductivity;
            return jointDensity<.06?0:.2+2.8*jointDensity*jointDensity;
        }
    }
    @FunctionalInterface public interface Sampler { Host at(int x,int z); }
    public record Settings(int branches,int maxExpansions,long seed,int outletComplexity){
        public Settings(int branches,int maxExpansions,long seed){this(branches,maxExpansions,seed,branches);}
        public Settings{
            if(branches<1||branches>3||outletComplexity<1||outletComplexity>3||maxExpansions<1||maxExpansions>MAX_EXPANSIONS)
                throw new IllegalArgumentException("Invalid fracture work budget");
        }
    }
    public static final class Geometry {
        private final String id;
        private final Status status;
        private final Voxel source,spring;
        private final List<List<Voxel>> paths;
        private final List<Voxel> nodes;
        private final Map<Voxel,Integer> ids;
        private final StaticHydraulicGraph.Result hydraulic;
        private final int expansions;
        private final SpringOutletPlan.Plan outletPlan;
        private final FractureAperturePlan.Plan aperturePlan;
        private Geometry(String id,Status status,Voxel source,Voxel spring,List<List<Voxel>> paths,
                         List<Voxel> nodes,Map<Voxel,Integer> ids,StaticHydraulicGraph.Result hydraulic,int expansions,SpringOutletPlan.Plan outletPlan,FractureAperturePlan.Plan aperturePlan){
            this.id=id;this.status=status;this.source=source;this.spring=spring;
            this.paths=paths.stream().map(List::copyOf).toList();this.nodes=List.copyOf(nodes);this.ids=Map.copyOf(ids);this.hydraulic=hydraulic;this.expansions=expansions;
            this.outletPlan=outletPlan;
            this.aperturePlan=aperturePlan;
        }
        public String id(){return id;}
        public Status status(){return status;}
        public Voxel source(){return source;}
        public Voxel spring(){return spring;}
        public List<Voxel> springs(){return outletPlan==null?List.of():outletPlan.footprint().ports();}
        public SpringOutletPlan.Plan outletPlan(){return outletPlan;}
        public FractureAperturePlan.Plan aperturePlan(){return aperturePlan;}
        /** Unit-head outward flux, not an independently assigned water source. */
        public double outletConductance(Voxel port){return hydraulic==null||!springs().contains(port)?0:hydraulic.boundaryOutflow(ids.get(port));}
        public List<List<Voxel>> paths(){return paths;}
        public List<Voxel> voxels(){return nodes;}
        public int expansions(){return expansions;}
        public double conductance(){return hydraulic==null?0:hydraulic.conductance();}
        public double receivingHead(){return spring.y+1.0;}
        public double residual(){return hydraulic==null?0:hydraulic.residual();}

        public Filled fill(double sourceHead,double availableFlux){
            if(!Double.isFinite(sourceHead)||!Double.isFinite(availableFlux)||availableFlux<0)
                throw new IllegalArgumentException("Invalid static fracture water state");
            if(status!=Status.CONNECTED)return new Filled(id,Map.of(),0,false);
            boolean wet=availableFlux>0&&sourceHead>source.y&&sourceHead>receivingHead();
            double flux=wet?conductance()*(sourceHead-receivingHead()):0;
            if(flux>availableFlux+1e-7*Math.max(1,availableFlux))throw new IllegalArgumentException("Fracture consumes more water than basin provides");
            Map<Voxel,Fill> cells=new LinkedHashMap<>();
            for(Voxel v:nodes){
                double head=receivingHead()+hydraulic.head(ids.get(v))*(sourceHead-receivingHead());
                if(wet&&v.y>=head-1e-6)throw new IllegalStateException("Path rises above solved hydraulic head: id="+id
                        +" voxel="+v+" head="+head+" sourceHead="+sourceHead);
                cells.put(v,wet?Fill.WATER:Fill.AIR);
            }
            return new Filled(id,cells,flux,wet);
        }
        /** Applicability of the saturated-network approximation, not a new
         * discharge law. A caller that rejects it must re-solve the basin budget. */
        public boolean supportsWetHead(double sourceHead){
            if(!Double.isFinite(sourceHead))throw new IllegalArgumentException("Invalid source head");
            if(status!=Status.CONNECTED||sourceHead<=source.y||sourceHead<=receivingHead())return false;
            double delta=sourceHead-receivingHead();
            for(Voxel v:nodes){
                double head=receivingHead()+hydraulic.head(ids.get(v))*delta;
                if(v.y>=head-1e-6)return false;
            }
            return true;
        }
    }
    public static final class Filled {
        private final String id;
        private final Map<Voxel,Fill> voxels;
        private final Map<Column,List<Span>> columns;
        private final double flux;
        private final boolean wet;
        private Filled(String id,Map<Voxel,Fill> voxels,double flux,boolean wet){
            this.id=id;this.voxels=Collections.unmodifiableMap(new LinkedHashMap<>(voxels));this.flux=flux;this.wet=wet;
            Map<Column,List<Voxel>> byColumn=new HashMap<>();
            for(Voxel v:voxels.keySet())byColumn.computeIfAbsent(new Column(v.x,v.z),ignored->new ArrayList<>()).add(v);
            Map<Column,List<Span>> spans=new HashMap<>();
            byColumn.forEach((key,list)->{
                list.sort(Comparator.comparingInt(Voxel::y));List<Span> result=new ArrayList<>();
                int low=list.getFirst().y,high=low;Fill fill=voxels.get(list.getFirst());
                for(int i=1;i<list.size();i++){Voxel v=list.get(i);Fill next=voxels.get(v);
                    if(v.y==high+1&&next==fill)high=v.y;
                    else{result.add(new Span(low,high,fill));low=high=v.y;fill=next;}
                }
                result.add(new Span(low,high,fill));spans.put(key,List.copyOf(result));
            });
            columns=Map.copyOf(spans);
        }
        public String id(){return id;}
        public Map<Voxel,Fill> voxels(){return voxels;}
        public List<Span> at(int x,int z){return columns.getOrDefault(new Column(x,z),List.of());}
        public boolean wet(){return wet;}
        public double flux(){return flux;}
    }
    private record Visit(Voxel pos,double cost,double priority) {}
    private record Route(List<Voxel> path,int expansions,boolean budget) {}
    private static final Comparator<Voxel> ORDER=Comparator.comparingInt(Voxel::x).thenComparingInt(Voxel::y).thenComparingInt(Voxel::z);
    private StaticFractureNetwork(){}

    public static Geometry plan(String id,Voxel source,Voxel spring,Sampler sampler,Settings settings){
        return plan(id,source,spring,sampler,settings,column->true);
    }
    public static Geometry plan(String id,Voxel source,Voxel spring,Sampler sampler,Settings settings,java.util.function.Predicate<Column> outletAllowed){
        if(id==null||!id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))throw new IllegalArgumentException("Invalid fracture identity");
        if(source.y< -54||spring.y< -54||source.y>310||spring.y>310
                ||source.y<=spring.y||source.y-spring.y>64
                ||Math.abs((long)source.x-spring.x)+Math.abs((long)source.z-spring.z)>MAX_HORIZONTAL_SPAN)
            return absent(id,Status.INVALID_PORT,source,spring,0);
        Map<Column,Host> cache=new HashMap<>();
        Sampler host=(x,z)->cache.computeIfAbsent(new Column(x,z),p->sampler.at(p.x,p.z));
        Host begin=host.at(source.x,source.z),end=host.at(spring.x,spring.z);
        if(source.y!=(int)Math.floor(begin.surface)+1||spring.y!=(int)Math.floor(end.surface)+1)
            return absent(id,Status.INVALID_PORT,source,spring,0);
        if(!outletAllowed.test(new Column(spring.x,spring.z)))return absent(id,Status.INVALID_PORT,source,spring,0);
        List<List<Voxel>> paths=new ArrayList<>();Set<Voxel> used=new HashSet<>();int work=0;boolean budget=false;
        for(int branch=0;branch<settings.branches;branch++){
            Route route=search(source,spring,host,settings,used,branch);work+=route.expansions;budget|=route.budget;
            if(route.path.isEmpty())break;
            if(!paths.isEmpty()){
                long unique=route.path.stream().filter(v->!used.contains(v)).count();
                if(unique<Math.max(3,route.path.size()/8))break;
            }
            paths.add(route.path);used.addAll(route.path);
            if(used.size()>MAX_VOXELS)throw new IllegalStateException("Fracture geometry budget exceeded");
        }
        if(paths.isEmpty())return absent(id,budget?Status.SEARCH_BUDGET:Status.NO_ROUTE,source,spring,work);
        var outletPlan=SpringOutletPlan.observe(id,source,spring,host,settings.outletComplexity,settings.seed,outletAllowed);
        used.addAll(outletPlan.footprint().cells());
        if(used.size()>MAX_VOXELS)throw new IllegalStateException("Fracture outlet geometry exceeds shared budget");
        var aperturePlan=FractureAperturePlan.observe(id,used,source,spring,host,settings.seed,MAX_VOXELS-used.size());
        used.addAll(aperturePlan.additions());
        List<Voxel> nodes=used.stream().sorted(ORDER).toList();Map<Voxel,Integer> ids=new HashMap<>();
        for(int i=0;i<nodes.size();i++)ids.put(nodes.get(i),i);
        Map<Long,StaticHydraulicGraph.Edge> edges=new java.util.TreeMap<>();
        // Every face-connected carved cell communicates, including contacts
        // between branches and the widened outlet. Do not solve only path-list
        // edges when the actually carved voxels also touch sideways.
        for(Voxel a:nodes)for(Voxel b:neighbors(a)){
            if(!ids.containsKey(b))continue;
            int ai=ids.get(a),bi=ids.get(b);
            long key=((long)Math.min(ai,bi)<<32)|Math.max(ai,bi);
            edges.putIfAbsent(key,new StaticHydraulicGraph.Edge(ai,bi,edgeConductance(a,b,host)));
        }
        Set<Integer> outlets=new HashSet<>();for(var port:outletPlan.footprint().ports())outlets.add(ids.get(port));
        var hydraulic=StaticHydraulicGraph.solve(nodes.size(),List.copyOf(edges.values()),ids.get(source),outlets);
        return new Geometry(id,Status.CONNECTED,source,spring,paths,nodes,ids,hydraulic,work,outletPlan,aperturePlan);
    }

    private static Route search(Voxel source,Voxel spring,Sampler host,Settings settings,Set<Voxel> used,int branch){
        int margin=12,minX=Math.min(source.x,spring.x)-margin,maxX=Math.max(source.x,spring.x)+margin;
        int minZ=Math.min(source.z,spring.z)-margin,maxZ=Math.max(source.z,spring.z)+margin;
        int ceiling=Math.min(source.y,spring.y)-3,minY=Math.max(-58,ceiling-12);
        PriorityQueue<Visit> queue=new PriorityQueue<>(Comparator.comparingDouble(Visit::priority).thenComparing(Visit::pos,ORDER));
        Map<Voxel,Double> costs=new HashMap<>();Map<Voxel,Voxel> parent=new HashMap<>();Set<Voxel> settled=new HashSet<>();
        costs.put(source,0.0);queue.add(new Visit(source,0,estimate(source,spring,ceiling,host)));
        while(!queue.isEmpty()){
            Visit visit=queue.remove();Voxel at=visit.pos;
            if(visit.cost!=costs.getOrDefault(at,Double.POSITIVE_INFINITY)||!settled.add(at))continue;
            if(at.equals(spring)){
                List<Voxel> path=new ArrayList<>();Voxel p=spring;
                while(p!=null){path.add(p);p=parent.get(p);if(path.size()>MAX_VOXELS)throw new IllegalStateException("Fracture path exceeds budget");}
                return new Route(path.reversed(),settled.size(),false);
            }
            if(settled.size()>=settings.maxExpansions)return new Route(List.of(),settled.size(),true);
            for(Voxel next:neighbors(at)){
                if(next.x<minX||next.x>maxX||next.z<minZ||next.z>maxZ||next.y<minY||next.y>source.y||settled.contains(next))continue;
                Host h=host.at(next.x,next.z);
                boolean port=(next.x==source.x&&next.z==source.z&&next.y<=source.y)
                        ||(next.x==spring.x&&next.z==spring.z&&next.y<=spring.y);
                if(h.obstruction||(!port&&(next.y>ceiling||next.y+2>h.surface))||h.conductivity(next.y)<=0)continue;
                double g=edgeConductance(at,next,host);
                double avoid=used.contains(next)&&manhattan(next,source)>4&&manhattan(next,spring)>4?4:0;
                long hash=mix(settings.seed^((long)next.x<<32)^next.z^((long)next.y*0x9e3779b97f4a7c15L));
                double texture=.15*((hash>>>11)*0x1.0p-53);
                double cost=visit.cost+1+.3/g+avoid+texture;
                if(cost<costs.getOrDefault(next,Double.POSITIVE_INFINITY)){
                    costs.put(next,cost);parent.put(next,at);
                    // Bounded candidate search; not advertised as the minimum
                    // physical resistance path. Conductance is solved afterward.
                    queue.add(new Visit(next,cost,cost+1.5*estimate(next,spring,ceiling,host)));
                }
            }
        }
        return new Route(List.of(),settled.size(),false);
    }
    /** Respect the required buried corridor and anisotropic cost when ranking
     * candidates. Plain Manhattan distance badly underestimates long, oblique
     * low-conductance paths and floods the expansion budget before approaching
     * the outlet. This is a weighted search heuristic, not an optimality claim. */
    private static double estimate(Voxel at,Voxel spring,int ceiling,Sampler host){
        if(at.x==spring.x&&at.z==spring.z)return Math.abs(at.y-spring.y)*1.1;
        Host h=host.at(at.x,at.z);
        double k=Math.max(.05,h.conductivity(Math.min(at.y,ceiling)));
        double xCost=1+.3*(1+3*(1-Math.abs(Math.cos(h.jointStrike))))/k;
        double zCost=1+.3*(1+3*(1-Math.abs(Math.sin(h.jointStrike))))/k;
        int descend=Math.max(0,at.y-ceiling),rise=Math.abs(spring.y-Math.min(at.y,ceiling));
        return Math.abs(at.x-spring.x)*xCost+Math.abs(at.z-spring.z)*zCost+(descend+rise)*(1+.3/k);
    }
    private static double edgeConductance(Voxel a,Voxel b,Sampler host){
        Host ha=host.at(a.x,a.z),hb=host.at(b.x,b.z);
        double ka=Math.max(.001,ha.conductivity(a.y)),kb=Math.max(.001,hb.conductivity(b.y));
        double k=2*ka*kb/(ka+kb);
        int dx=b.x-a.x,dz=b.z-a.z;
        if(dx!=0||dz!=0){double alignment=.5*(Math.abs(dx*Math.cos(ha.jointStrike)+dz*Math.sin(ha.jointStrike))
                +Math.abs(dx*Math.cos(hb.jointStrike)+dz*Math.sin(hb.jointStrike)));k/=(1+3*(1-alignment));}
        return k;
    }
    private static List<Voxel> neighbors(Voxel v){return List.of(new Voxel(v.x-1,v.y,v.z),new Voxel(v.x+1,v.y,v.z),new Voxel(v.x,v.y-1,v.z),new Voxel(v.x,v.y+1,v.z),new Voxel(v.x,v.y,v.z-1),new Voxel(v.x,v.y,v.z+1));}
    private static int manhattan(Voxel a,Voxel b){return Math.abs(a.x-b.x)+Math.abs(a.y-b.y)+Math.abs(a.z-b.z);}
    private static Geometry absent(String id,Status status,Voxel source,Voxel spring,int work){return new Geometry(id,status,source,spring,List.of(),List.of(),Map.of(),null,work,null,null);}
    private static long mix(long h){h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return h^(h>>>31);}
}
