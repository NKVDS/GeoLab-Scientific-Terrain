package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.CoverLimitedWeathering;
import com.geolab.worldgen.natural.SedimentDiffusionFlux;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Finite-time weathering + inventory-limited creep. Not rockfall, a talus cone or slope equilibrium. */
public final class S2HillslopeHistory {
    public static final String VERSION = "s2-weathering-hillslope-history-v4";
    public static final String REFINED_VERSION = "s2-refined-hillslope-history-v5";
    private final int spacing, tileCells, steps;
    private static final double DURATION = 1000, DIFFUSIVITY = .015, SOLID_FRACTION = .65;
    private static final int[] DX = {-1,1,0,0}, DZ = {0,0,-1,1};
    @FunctionalInterface public interface HeightSource { double elevation(double x, double z); }
    /** Fluxes are signed OUT of this cell in solid m3; adjacent cells have opposite values. */
    public record Step(double endYear, double producedSolid, double west, double east, double north,
                       double south, double retainedSolid, double bedrockY) {
        public double netOutward() { return west + east + north + south; }
    }
    public record Node(double initialY, double bedrockY, double coverMetres, List<Step> history) {
        public Node { history = List.copyOf(history); }
    }
    public record Column(double bedrockY, double coverMetres) {
        public int rockTop() { return (int)Math.round(bedrockY); }
        public int surfaceTop() { return (int)Math.round(bedrockY + coverMetres); }
    }
    public record Patch(int minGridX, int minGridZ, int width, int depth, int spacing, List<Node> nodes) {
        public Patch { nodes = List.copyOf(nodes); }
        public Node node(int gridX, int gridZ) {
            int x=gridX-minGridX,z=gridZ-minGridZ;
            if(x<0||z<0||x>=width||z>=depth)throw new IllegalArgumentException("Outside published patch");
            return nodes.get(z*width+x);
        }
    }
    private record Key(int x,int z) {}
    private final S2InheritedRelief inherited;
    private final Map<Key,Patch> patches = new LinkedHashMap<>(16,.75f,true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key,Patch> e) { return size()>16; }
    };
    /** Frozen v4 defaults. */
    public S2HillslopeHistory(S2InheritedRelief inherited) { this(inherited,8,8,8); }
    public static S2HillslopeHistory refined(S2InheritedRelief inherited) {
        return new S2HillslopeHistory(inherited,4,16,16);
    }
    private S2HillslopeHistory(S2InheritedRelief inherited,int spacing,int tileCells,int steps) {
        this.inherited=java.util.Objects.requireNonNull(inherited);
        this.spacing=spacing;this.tileCells=tileCells;this.steps=steps;
    }
    public Column sample(int x,int z) { return sample(x,z,()->Thread.currentThread().isInterrupted()); }
    public Column sample(int x,int z,BooleanSupplier cancelled) {
        check(cancelled);
        // The requested column must be in the original domain; support may extend beyond it.
        double initial=inherited.elevation(x,z);
        int gx=Math.floorDiv(x,spacing),gz=Math.floorDiv(z,spacing);
        Key key=new Key(Math.floorDiv(gx,tileCells),Math.floorDiv(gz,tileCells));
        Patch patch=patch(key,cancelled);
        double tx=Math.floorMod(x,spacing)/(double)spacing,tz=Math.floorMod(z,spacing)/(double)spacing;
        double cut=0,cover=0;
        for(int iz=0;iz<2;iz++)for(int ix=0;ix<2;ix++) {
            Node n=patch.node(gx+ix,gz+iz);
            double weight=(ix==0?1-tx:tx)*(iz==0?1-tz:tz);
            cut+=weight*(n.initialY()-n.bedrockY()); cover+=weight*n.coverMetres();
        }
        check(cancelled);
        // Reconstruct only process deltas; never replace the inherited surface with a coarse grid.
        return new Column(initial-cut,cover);
    }
    private synchronized Patch patch(Key key,BooleanSupplier cancelled) {
        check(cancelled);
        Patch found=patches.get(key);
        if(found!=null)return found;
        Patch ready=evolve(inherited::supportElevation,key.x()*tileCells,key.z()*tileCells,
                tileCells+1,tileCells+1,spacing,steps,DURATION,DIFFUSIVITY,S2WeatheringHistory.RATE,cancelled);
        check(cancelled);patches.put(key,ready);return ready;
    }
    /** Each funded transfer depends on a donor's four requests, hence two grid rings per step. */
    public static Patch evolve(HeightSource source,int gx,int gz,int width,int depth,int spacing,int steps,
                               double years,double diffusivity,double rate,BooleanSupplier cancelled) {
        return evolveBounded(source,gx,gz,width,depth,spacing,steps,years,diffusivity,rate,cancelled,false);
    }
    /** Bounded numerical reference only; does not alter the v4 generator's resolution or work limits. */
    static Patch reference(HeightSource source,int gx,int gz,int width,int depth,int spacing,int steps,
                           double years,double diffusivity,double rate,BooleanSupplier cancelled) {
        return evolveBounded(source,gx,gz,width,depth,spacing,steps,years,diffusivity,rate,cancelled,true);
    }
    private static Patch evolveBounded(HeightSource source,int gx,int gz,int width,int depth,int spacing,int steps,
                               double years,double diffusivity,double rate,BooleanSupplier cancelled,boolean reference) {
        if(source==null||cancelled==null||width<1||depth<1||width>(reference?65:33)||depth>(reference?65:33)
                ||spacing<(reference?2:4)||spacing>32||steps<1||steps>(reference?64:16)
                ||!Double.isFinite(years)||years<=0||years>2000
                ||!Double.isFinite(diffusivity)||diffusivity<0||diffusivity>.045
                ||!Double.isFinite(rate)||rate<0||rate>.0001
                ||diffusivity*(years/steps)/(spacing*(double)spacing)>.2)
            throw new IllegalArgumentException("Unsupported hillslope budget or explicit diffusion time step");
        int halo=2*steps,w=width+2*halo,h=depth+2*halo,n=w*h;
        double area=spacing*(double)spacing,dt=years/steps;
        double[] initial=new double[n],rock=new double[n],solid=new double[n];
        var histories=new ArrayList<ArrayList<Step>>(width*depth);
        for(int i=0;i<width*depth;i++)histories.add(new ArrayList<>());
        for(int z=0;z<h;z++) {
            check(cancelled);
            for(int x=0;x<w;x++) {
                int i=z*w+x;double y=source.elevation(((long)gx+x-halo)*spacing,((long)gz+z-halo)*spacing);
                if(!Double.isFinite(y)||y<-10000||y>10000)throw new IllegalArgumentException("Invalid inherited height");
                initial[i]=rock[i]=y;
            }
        }
        for(int step=0;step<steps;step++) {
            check(cancelled);
            // Weathering, donor requests and funded updates need successive 0/1/2 rings.
            int inset=reference?0:2*step,requestInset=reference?0:inset+1,updateInset=reference?0:inset+2;
            double[] produced=new double[n],surface=new double[n],scale=new double[n];
            double[][] request=new double[4][n];
            for(int z=inset;z<h-inset;z++)for(int x=inset;x<w-inset;x++) {
                int i=z*w+x;
                double loss=CoverLimitedWeathering.bedrockLoss(rate,.5,solid[i]/(area*SOLID_FRACTION),.35,dt);
                produced[i]=loss*area;rock[i]-=loss;solid[i]+=produced[i];
                surface[i]=rock[i]+solid[i]/(area*SOLID_FRACTION);
            }
            for(int z=requestInset;z<h-requestInset;z++)for(int x=requestInset;x<w-requestInset;x++) {
                int i=z*w+x;double outgoing=0;
                for(int d=0;d<4;d++) {
                    int xx=x+DX[d],zz=z+DZ[d];if(xx<0||zz<0||xx>=w||zz>=h)continue;
                    double q=SedimentDiffusionFlux.requestedSolid(diffusivity,spacing,
                            surface[i]-surface[zz*w+xx],spacing,dt,.35);
                    // Depth-dependent mobility tends to zero on bare rock. H*=0.5 m is an
                    // explicit uncalibrated transport-layer scale, not a grain-size claim.
                    double cover=solid[i]/(area*SOLID_FRACTION);
                    request[d][i]=Math.max(0,q)*(cover/(cover+.5));outgoing+=request[d][i];
                }
                scale[i]=outgoing>0?Math.min(1,solid[i]/outgoing):1;
            }
            double[] next=new double[n],flux=new double[4];
            for(int z=updateInset;z<h-updateInset;z++) {
                check(cancelled);
                for(int x=updateInset;x<w-updateInset;x++) {
                int i=z*w+x;java.util.Arrays.fill(flux,0);double outgoing=0,incoming=0;
                for(int d=0;d<4;d++) {
                    int xx=x+DX[d],zz=z+DZ[d];if(xx<0||zz<0||xx>=w||zz>=h)continue;
                    int other=zz*w+xx;
                    double out=request[d][i]*scale[i],in=request[d^1][other]*scale[other];
                    outgoing+=out;incoming+=in;flux[d]=out-in;
                }
                double remaining=solid[i]-outgoing;
                if(remaining< -1e-12)throw new IllegalStateException("Unfunded sediment transfer");
                next[i]=Math.max(0,remaining)+incoming;
                if(x>=halo&&x<halo+width&&z>=halo&&z<halo+depth)
                    histories.get((z-halo)*width+x-halo).add(new Step((step+1)*dt,produced[i],
                            flux[0],flux[1],flux[2],flux[3],next[i],rock[i]));
            }
            }
            solid=next;
        }
        var nodes=new ArrayList<Node>(width*depth);
        for(int z=0;z<depth;z++)for(int x=0;x<width;x++) {
            int i=(z+halo)*w+x+halo;
            nodes.add(new Node(initial[i],rock[i],solid[i]/(area*SOLID_FRACTION),histories.get(z*width+x)));
        }
        check(cancelled);return new Patch(gx,gz,width,depth,spacing,nodes);
    }
    private static void check(BooleanSupplier cancelled) {
        if(cancelled.getAsBoolean())throw new CancellationException("S2 hillslope cancelled");
    }
}
