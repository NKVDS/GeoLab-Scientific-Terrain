package com.geolab.worldgen.v3;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Generation-only retained-snow snapshot. Terrain/wind/radiation responses are
 * educational proxies, not calibrated snow transport or an energy balance. */
public final class StaticSnowPlan {
    public static final int STEP=8;
    public record Surface(double height,double gradientX,double gradientZ,double convexity,double upwindRise) {
        public Surface { finite(height,gradientX,gradientZ,convexity,upwindRise); }
    }
    public record Climate(double supply,double referenceElevation,double windAxis) {
        public Climate {
            finite(supply,referenceElevation,windAxis);
            if(supply<0||supply>1)throw new IllegalArgumentException("Invalid snow supply");
        }
    }
    public record SurfacePatch(List<Surface> corners) {
        public SurfacePatch { corners=List.copyOf(corners);if(corners.size()!=4)throw new IllegalArgumentException("Four corners required"); }
    }
    public record ClimatePatch(List<Climate> corners) {
        public ClimatePatch { corners=List.copyOf(corners);if(corners.size()!=4)throw new IllegalArgumentException("Four corners required"); }
    }
    public record BudgetPatch(List<WindSnowTransport.Settlement> corners) {
        public BudgetPatch { corners=List.copyOf(corners);if(corners.size()!=4)throw new IllegalArgumentException("Four snow budgets required"); }
    }
    public static final CausalGraph.Key<SurfacePatch> SURFACE=new CausalGraph.Key<>("geolab:snow_surface_support",SurfacePatch.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<ClimatePatch> CLIMATE=new CausalGraph.Key<>("geolab:snow_snapshot_climate",ClimatePatch.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<BudgetPatch> BUDGET=new CausalGraph.Key<>("geolab:snow_budget_patch",BudgetPatch.class,CausalGraph.Unit.NONE);
    public static final CausalGraph.Key<Patch> PATCH=new CausalGraph.Key<>("geolab:retained_snow_patch",Patch.class,CausalGraph.Unit.NONE);
    public record Patch(String id,int minX,int minZ,SurfacePatch surface,List<Double> retained,int maxLayers) {
        public Patch {
            java.util.Objects.requireNonNull(id);java.util.Objects.requireNonNull(surface);retained=List.copyOf(retained);
            if(retained.size()!=4||maxLayers<1||maxLayers>8||Math.floorMod(minX,STEP)!=0||Math.floorMod(minZ,STEP)!=0)
                throw new IllegalArgumentException("Invalid snow patch envelope");
            for(double amount:retained)if(!Double.isFinite(amount)||amount<0||amount>maxLayers)
                throw new IllegalArgumentException("Invalid retained snow amount");
        }
        public double potential(double x,double z) {
            double u=(x-minX)/STEP,v=(z-minZ)/STEP;
            if(u<0||u>1||v<0||v>1)return 0;
            return interpolate(retained,u,v);
        }
        public double referenceHeight(double x,double z) {
            double u=(x-minX)/STEP,v=(z-minZ)/STEP;
            var h=surface.corners;
            return lerp(lerp(h.get(0).height,h.get(1).height,u),lerp(h.get(2).height,h.get(3).height,u),v);
        }
    }
    public record Compiled(Patch patch,CausalGraph.Result causal) {}
    @FunctionalInterface public interface Heights { double height(double x,double z); }
    @FunctionalInterface public interface Climates { Climate at(double x,double z); }
    @FunctionalInterface public interface WetMask { boolean wet(int x,int z,double height); }
    private record Node(Surface surface,Climate climate,boolean wet) {}
    private record Key(int x,int z) {}
    private static final CausalGraph COMPILER=new CausalGraph(List.of(spec()));
    private final long seed;
    private final Heights heights;
    private final Climates climates;
    private final Object lock;
    private final WetMask wetMask;
    private final WindSnowTransport transport;
    private final LinkedHashMap<Key,Node> nodes=new LinkedHashMap<>(128,.75f,true);
    private final LinkedHashMap<Key,Compiled> patches=new LinkedHashMap<>(128,.75f,true);

    public StaticSnowPlan(long seed,Heights heights,Climates climates) {
        this(seed,heights,climates,(x,z,h)->false,WindSnowTransport.Settings.sparseAlpine(),new Object());
    }
    StaticSnowPlan(long seed,Heights heights,Climates climates,WetMask wetMask,WindSnowTransport.Settings settings,Object lock) {
        this.seed=seed;this.heights=java.util.Objects.requireNonNull(heights);this.climates=java.util.Objects.requireNonNull(climates);
        this.lock=java.util.Objects.requireNonNull(lock);
        this.wetMask=java.util.Objects.requireNonNull(wetMask);
        transport=new WindSnowTransport(seed,k->{Node n=node(k.x(),k.z());return new WindSnowTransport.Node(k,n.surface,n.climate,n.wet);},settings,lock);
    }
    public WindSnowTransport transport(){return transport;}

    public static Climate climate(long seed,double x,double z,double supply) {
        // Regional wind is independent of the rock/joint axis. This scenario's
        // solar exposure axis is fixed in retention(), not Minecraft time.
        double axis=.65+1.2*(noise(seed,x/24576,z/24576,641)-.5);
        return new Climate(supply,220-75*supply,axis);
    }

    public Compiled compile(int x,int z) {
        synchronized(lock){return compileLocked(x,z);}
    }
    private Compiled compileLocked(int x,int z) {
        Key key=new Key(Math.floorDiv(x,STEP),Math.floorDiv(z,STEP));
        Compiled cached=patches.get(key);if(cached!=null)return cached;
        int minX=key.x*STEP,minZ=key.z*STEP;
        List<Surface> terrain=new ArrayList<>();List<Climate> climate=new ArrayList<>();List<WindSnowTransport.Settlement> budget=new ArrayList<>();
        for(int dz=0;dz<=1;dz++)for(int dx=0;dx<=1;dx++) {
            Node node=node(key.x+dx,key.z+dz);terrain.add(node.surface);climate.add(node.climate);
            budget.add(transport.settle(new WindSnowTransport.Key(key.x+dx,key.z+dz)));
        }
        String owner="geolab:snow/"+key.x+"/"+key.z;
        var event=new CausalGraph.Event(owner+"/retention","geolab:retained_snow",owner,
                Map.of("surface",new CausalGraph.Ref(owner,"surface"),"climate",new CausalGraph.Ref(owner,"climate"),"budget",new CausalGraph.Ref(owner,"budget")),
                Map.of("retention_scale",1.0,"max_layers",(double)transport.settings().maxLayers()),new CausalGraph.Bounds(minX,-64,minZ,minX+STEP,320,minZ+STEP),1);
        var facts=Map.of(new CausalGraph.Ref(owner,"surface"),new CausalGraph.External(SURFACE,new SurfacePatch(terrain)),
                new CausalGraph.Ref(owner,"climate"),new CausalGraph.External(CLIMATE,new ClimatePatch(climate)),
                new CausalGraph.Ref(owner,"budget"),new CausalGraph.External(BUDGET,new BudgetPatch(budget)));
        var result=COMPILER.evaluate(seed,1,List.of(event),facts);
        var accepted=(CausalGraph.Accepted)result.events().getFirst().outcome();
        Compiled compiled=new Compiled((Patch)accepted.facts().get("patch"),result);
        patches.put(key,compiled);if(patches.size()>2048)patches.remove(patches.keySet().iterator().next());return compiled;
    }

    public int layers(int x,int z,double actualHeight,boolean wet) {
        finite(actualHeight);if(wet)return 0;
        Patch patch=compile(x,z).patch;
        // Local protrusions/abrupt cliffs unresolved by the 8-block stencil do
        // not receive thick interpolated snow. No modification to the host.
        double fidelity=clamp(1-Math.abs(actualHeight-patch.referenceHeight(x,z))/4);
        double texture=.7+.3*noise(seed,x/13.0,z/13.0,643);
        double amount=patch.potential(x,z)*fidelity*texture;
        return Math.min(patch.maxLayers,(int)Math.floor(amount));
    }

    private Node node(int nx,int nz) {
        Key key=new Key(nx,nz);Node cached=nodes.get(key);if(cached!=null)return cached;
        double x=(double)nx*STEP,z=(double)nz*STEP,h=heights.height(x,z);
        Climate c=climates.at(x,z);
        double gx=(heights.height(x+4,z)-heights.height(x-4,z))/8,
                gz=(heights.height(x,z+4)-heights.height(x,z-4))/8;
        double surround=(heights.height(x-32,z)+heights.height(x+32,z)+heights.height(x,z-32)+heights.height(x,z+32))/4;
        double upwind=heights.height(x-Math.cos(c.windAxis)*32,z-Math.sin(c.windAxis)*32)-h;
        Node value=new Node(new Surface(h,gx,gz,h-surround,upwind),c,wetMask.wet((int)x,(int)z,h));
        nodes.put(key,value);if(nodes.size()>16384)nodes.remove(nodes.keySet().iterator().next());return value;
    }

    public static double retention(Surface s,Climate c,double scale,int maxLayers) {
        if(!Double.isFinite(scale)||scale<0||scale>2||maxLayers<1||maxLayers>8)throw new IllegalArgumentException("Invalid snow parameters");
        double gradient=Math.hypot(s.gradientX,s.gradientZ);
        double stable=1-smooth(clamp((gradient-.45)/.65));
        double altitude=clamp((s.height-c.referenceElevation+55)/110);
        double shelter=clamp(s.upwindRise/24);
        double exposure=clamp(s.convexity/14+Math.max(0,s.gradientX*Math.cos(c.windAxis)+s.gradientZ*Math.sin(c.windAxis))*.7);
        double shade=1-clamp((.8-.6*s.gradientZ)/Math.sqrt(1+gradient*gradient));
        return clamp(scale*altitude*stable*(.7+.2*shelter+.1*shade)*(1-.85*exposure));
    }

    public static CausalGraph.Spec spec() {
        return new CausalGraph.Spec("geolab:retained_snow",CausalGraph.Scale.LOCAL,CausalGraph.Kind.PRESENTATION,8,
                Map.of("surface",SURFACE,"climate",CLIMATE,"budget",BUDGET),Map.of("patch",PATCH),
                Map.of("retention_scale",new CausalGraph.Parameter(CausalGraph.Unit.NONE,0,2),
                       "max_layers",new CausalGraph.Parameter(CausalGraph.Unit.NONE,1,8)),Set.of(CausalGraph.Channel.MATERIAL),8,c->{
            SurfacePatch surface=c.read("surface",SurfacePatch.class);ClimatePatch climate=c.read("climate",ClimatePatch.class);
            BudgetPatch budget=c.read("budget",BudgetPatch.class);
            double scale=c.parameter("retention_scale"),maximum=c.parameter("max_layers");
            if(maximum!=Math.rint(maximum))throw new IllegalArgumentException("Snow layer limit must be integral");
            if(c.support().maxX()-c.support().minX()!=STEP||c.support().maxZ()-c.support().minZ()!=STEP)
                throw new IllegalArgumentException("Snow patch must match its finite stencil support");
            double nx=c.support().minX()/STEP,nz=c.support().minZ()/STEP;
            if(nx!=Math.rint(nx)||nz!=Math.rint(nz))throw new IllegalArgumentException("Snow support must use the global lattice");
            for(int i=0;i<4;i++)if(!budget.corners.get(i).key().equals(new WindSnowTransport.Key((int)nx+i%2,(int)nz+i/2)))
                throw new IllegalArgumentException("Snow budget belongs to a different corner");
            List<Double> retained=new ArrayList<>();
            for(int i=0;i<4;i++)retained.add(Math.min(maximum,budget.corners.get(i).retained()*retention(surface.corners.get(i),climate.corners.get(i),scale,(int)maximum)));
            Patch patch=new Patch(c.eventId(),(int)c.support().minX(),(int)c.support().minZ(),surface,retained,(int)maximum);
            // Volume after bounded donor/gather accounting and preservation,
            // before water masking, local fidelity and downward voxel rounding.
            double capacity=retained.stream().mapToDouble(Double::doubleValue).average().orElseThrow()*STEP*STEP/8;
            return new CausalGraph.Accepted(Map.of("patch",patch),List.of(new CausalGraph.Effect(CausalGraph.Channel.MATERIAL,c.support(),capacity)),4);
        });
    }
    private static double interpolate(List<Double> p,double u,double v){return lerp(lerp(p.get(0),p.get(1),u),lerp(p.get(2),p.get(3),u),v);}
    private static double clamp(double v){return Math.max(0,Math.min(1,v));}
    private static double smooth(double t){return t*t*(3-2*t);}
    private static double lerp(double a,double b,double t){return a+(b-a)*t;}
    private static void finite(double... values){for(double v:values)if(!Double.isFinite(v))throw new IllegalArgumentException("Non-finite snow input");}
    private static double noise(long seed,double x,double z,long salt){int ix=(int)Math.floor(x),iz=(int)Math.floor(z);double u=smooth(x-ix),v=smooth(z-iz);
        return lerp(lerp(unit(seed,ix,iz,salt),unit(seed,ix+1,iz,salt),u),lerp(unit(seed,ix,iz+1,salt),unit(seed,ix+1,iz+1,salt),u),v);}
    private static double unit(long seed,int x,int z,long salt){long h=seed^((long)x<<32)^(z&0xffffffffL)^salt;h=(h^(h>>>30))*0xbf58476d1ce4e5b9L;h=(h^(h>>>27))*0x94d049bb133111ebL;return((h^(h>>>31))>>>11)*0x1.0p-53;}
}
