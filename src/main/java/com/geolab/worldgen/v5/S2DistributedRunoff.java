package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Triangular-facet hillslope routing with finite rock/cover inventories.
 * The steepest downhill facet splits discharge onto its two bounding grid directions.
 * Barycentric weights preserve the facet descent direction, not hydraulic discharge.
 * No channel initiation threshold or full watershed solution is implied. */
public final class S2DistributedRunoff {
    public static final String VERSION="s2-distributed-headwater-incision-v13";
    private static final int MAX_EXTENT=19;
    private static final int HALO=12;
    private static final int SLOPE_FEEDBACK_HALO=4;
    public static final int MAX_UPSTREAM_DEPTH=128;
    private static final double AREA=16,SOLID_AREA=10.4;
    static final int[] DX={-1,0,1,-1,1,-1,0,1},DZ={-1,-1,-1,0,0,1,1,1};
    public record Event(S2RunoffHistory.Point source,S2RunoffHistory.Point receiver,
                        double waterFraction,double solidCubicMetres,double detachedRockCubicMetres) {}
    public record Node(S2RockfallHistory.Column frozen,double observedAreaSquareMetres,
                       boolean upstreamComplete,double cutMetres,double finalCoverMetres,
                       List<Event> outgoing,List<Event> incoming) {
        public Node {outgoing=List.copyOf(outgoing);incoming=List.copyOf(incoming);}
        public double bedrockY(){return frozen.bedrockY()-cutMetres;}
        public double outgoingSolid(){return outgoing.stream().mapToDouble(Event::solidCubicMetres).sum();}
        public double incomingSolid(){return incoming.stream().mapToDouble(Event::solidCubicMetres).sum();}
    }
    public record Patch(int minGridX,int minGridZ,int width,int depth,List<Node> nodes) {
        public Patch{nodes=List.copyOf(nodes);}
        public Node node(int x,int z){
            long dx=(long)x-minGridX,dz=(long)z-minGridZ;
            if(dx<0||dz<0||dx>=width||dz>=depth)throw new IllegalArgumentException("Outside distributed runoff patch");
            return nodes.get((int)dz*width+(int)dx);
        }
    }
    /** Fit the downhill gradient on each triangular facet and constrain it to the facet.
     * Choose maximum descent. An interior descent is split between the two edges using
     * displacement weights; a boundary descent uses one edge. No angular sector snapping. */
    static double[] fractions(double[] drops) {
        if(drops.length!=8)throw new IllegalArgumentException("Eight neighbour drops required");
        for(double drop:drops)require(Double.isFinite(drop),"Nonfinite drop");
        int[] ring={4,7,6,5,3,0,1,2};
        double[] result=new double[8];double best=0;
        for(int d=0;d<8;d++) {
            double slope=drops[d]/(4*Math.hypot(DX[d],DZ[d]));
            if(slope>best){best=slope;Arrays.fill(result,0);result[d]=1;}
        }
        for(int k=0;k<8;k++) {
            int a=ring[k],b=ring[(k+1)%8];
            if(drops[a]<=0||drops[b]<=0)continue;
            double ax=4*DX[a],az=4*DZ[a],bx=4*DX[b],bz=4*DZ[b],det=ax*bz-az*bx;
            double vx=(drops[a]*bz-drops[b]*az)/det,vz=(ax*drops[b]-bx*drops[a])/det;
            double u=(vx*bz-vz*bx)/det,v=(ax*vz-az*vx)/det;
            if(u<=0||v<=0)continue;
            double slope=Math.hypot(vx,vz);
            if(slope>best){best=slope;Arrays.fill(result,0);result[a]=u/(u+v);result[b]=v/(u+v);}
        }
        return result;
    }
    public static Patch evolve(S2BedrockRunoffHistory.Source source,int gx,int gz,int width,int depth,
                               BooleanSupplier cancelled) {
        return evolveInternal(source,gx,gz,width,depth,MAX_EXTENT,HALO,cancelled);
    }
    static Patch evolveForSlopeFeedback(S2BedrockRunoffHistory.Source source,int gx,int gz,int width,int depth,
                                       BooleanSupplier cancelled) {
        return evolveInternal(source,gx,gz,width,depth,27,SLOPE_FEEDBACK_HALO,cancelled);
    }
    private static Patch evolveInternal(S2BedrockRunoffHistory.Source source,int gx,int gz,int width,int depth,
                                        int maxExtent,int halo,BooleanSupplier cancelled) {
        Objects.requireNonNull(source);poll(cancelled);
        require(width>=1&&depth>=1&&width<=maxExtent&&depth<=maxExtent&&gx>Integer.MIN_VALUE+256&&gz>Integer.MIN_VALUE+256
                &&gx<Integer.MAX_VALUE-256&&gz<Integer.MAX_VALUE-256,"Unsupported distributed runoff extent");
        // Four rings cover published donor/receiver/proposal/height dependencies;
        // Drainage still follows external upstream dependencies dynamically.
        int w=width+2*halo,h=depth+2*halo,n=w*h;
        var base=new S2BedrockRunoffHistory.Frozen[n];
        double[] height=new double[n],area=new double[n];Arrays.fill(area,AREA);
        double[][] flow=new double[n][8],proposal=new double[n][8];
        boolean[] complete=new boolean[n];
        for(int z=0;z<h;z++)for(int x=0;x<w;x++) {
            poll(cancelled);int i=z*w+x;base[i]=Objects.requireNonNull(source.sample(gx-halo+x,gz-halo+z));
            var c=base[i].terrain();height[i]=c.bedrockY()+c.coverMetres();
            require(Double.isFinite(c.bedrockY())&&Double.isFinite(c.coverMetres())&&c.coverMetres()>=0
                    &&Double.isFinite(height[i])&&Double.isFinite(c.coverMetres()*SOLID_AREA),"Invalid distributed runoff surface");
        }
        for(int z=1;z<h-1;z++)for(int x=1;x<w-1;x++) {
            int i=z*w+x;double[] drops=new double[8];
            for(int d=0;d<8;d++){drops[d]=height[i]-height[i+DZ[d]*w+DX[d]];}
            flow[i]=fractions(drops);
        }
        // Follow actual upstream dependencies, rather than treating eight grid hops as
        // the drainage extent. The bounded cache only memoizes exact global field values.
        // The depth ceiling is a failure budget, not a closed watershed boundary.
        var drainage=new Drainage(source,cancelled,height,gx-halo,gz-halo,w,h);
        for(int z=halo-3;z<h-halo+3;z++)for(int x=halo-3;x<w-halo+3;x++) {
            poll(cancelled);int i=z*w+x;
            var result=drainage.close(gx-halo+x,gz-halo+z,MAX_UPSTREAM_DEPTH);
            if(result!=null){area[i]=result.area();complete[i]=true;}
        }
        double[] totalProposal=new double[n],scale=new double[n];
        for(int z=1;z<h-1;z++)for(int x=1;x<w-1;x++) {
            poll(cancelled);int i=z*w+x;if(!complete[i])continue;
            var c=base[i].terrain();double slope=0;
            for(int d=0;d<8;d++)if(flow[i][d]>0)
                slope+=flow[i][d]*(height[i]-height[i+DZ[d]*w+DX[d]])/(4*Math.hypot(DX[d],DZ[d]));
            double q=S2RunoffHistory.RUNOFF_METRES_PER_YEAR*area[i];
            double rock=S2BedrockRunoffHistory.detachmentDepth(c,base[i].rockFloorY(),q,slope,
                    base[i].erodibilityMultiplier())*AREA;
            double potential=S2RunoffHistory.TRANSPORT_EFFICIENCY*q*slope
                    *(S2BedrockRunoffHistory.END_YEAR-S2BedrockRunoffHistory.START_YEAR);
            double budget=Math.min(c.coverMetres()*SOLID_AREA+rock,potential);
            require(Double.isFinite(budget)&&budget>=0,"Invalid transport budget");
            // Apply drop headroom per edge, not a minimum over all edges: a vanishing
            // side slope must not shut off transport on every other downslope branch.
            for(int d=0;d<8;d++)if(flow[i][d]>0) {
                int j=i+DZ[d]*w+DX[d];
                proposal[i][d]=Math.min(budget*flow[i][d],.25*(height[i]-height[j])*SOLID_AREA);
                totalProposal[i]+=proposal[i][d];
            }
            // Rounded fractions must not overdraw the shared source budget.
            if(totalProposal[i]>budget){double r=Math.nextDown(budget/totalProposal[i]);totalProposal[i]=0;
                for(int d=0;d<8;d++){proposal[i][d]*=r;totalProposal[i]+=proposal[i][d];}}
        }
        for(int z=1;z<h-1;z++)for(int x=1;x<w-1;x++) {
            int i=z*w+x;double sum=0,minimum=Double.POSITIVE_INFINITY;
            for(int d=0;d<8;d++) {
                int j=i+DZ[d]*w+DX[d];double v=proposal[j][7-d];
                if(v>0){sum+=v;minimum=Math.min(minimum,height[j]-totalProposal[j]/SOLID_AREA);}
            }
            if(sum>0){double reserve=128*Math.ulp(Math.max(Math.abs(minimum),Math.abs(height[i])));
                scale[i]=Math.min(1,Math.max(0,minimum-height[i]-reserve)*SOLID_AREA/sum);}
        }
        var events=new Event[n][8];double[] cut=new double[n],remainingCover=new double[n];
        for(int i=0;i<n;i++)remainingCover[i]=base[i].terrain().coverMetres();
        for(int z=1;z<h-1;z++)for(int x=1;x<w-1;x++) {
            poll(cancelled);int i=z*w+x;double requested=0;
            for(int d=0;d<8;d++){proposal[i][d]*=scale[i+DZ[d]*w+DX[d]];requested+=proposal[i][d];}
            if(!(requested>0))continue;
            var c=base[i].terrain();double stock=c.coverMetres()*SOLID_AREA;
            double cover=stock-(stock-Math.min(stock,requested));double rock=0;
            if(requested>stock) {
                double limit=Math.min(Math.max(0,c.bedrockY()-base[i].rockFloorY()),(requested-stock)/AREA);
                double bed=c.bedrockY()-limit;if(c.bedrockY()-bed>limit)bed=Math.nextUp(bed);
                cut[i]=Math.max(0,c.bedrockY()-bed);rock=cut[i]*AREA;
            }
            remainingCover[i]=(stock-cover)/SOLID_AREA;
            double actual=cover+rock;
            // Each branch carries the same mixed rock/cover proportion. Roundoff remains
            // at arithmetic precision; no branch or receiver gets an extra stock allocation.
            for(int d=0;d<8;d++)if(proposal[i][d]>0&&actual>0) {
                double share=proposal[i][d]/requested;
                events[i][d]=new Event(point(i,w,gx,gz,halo),point(i+DZ[d]*w+DX[d],w,gx,gz,halo),
                        flow[i][d],actual*share,rock*share);
            }
        }
        var nodes=new ArrayList<Node>(width*depth);
        for(int z=halo;z<h-halo;z++)for(int x=halo;x<w-halo;x++) {
            poll(cancelled);int i=z*w+x;var incoming=new ArrayList<Event>();var outgoing=new ArrayList<Event>();double in=0;
            for(int d=0;d<8;d++) {
                if(events[i][d]!=null)outgoing.add(events[i][d]);
                var e=events[i+DZ[d]*w+DX[d]][7-d];if(e!=null){incoming.add(e);in+=e.solidCubicMetres();}
            }
            nodes.add(new Node(base[i].terrain(),area[i],complete[i],cut[i],remainingCover[i]+in/SOLID_AREA,outgoing,incoming));
        }
        poll(cancelled);return new Patch(gx,gz,width,depth,nodes);
    }
    private record Closure(double area,int depth) {}
    private static final class Flow {
        final double[] fractions;final boolean resolved;
        Closure closed;int failedDepth=-1;
        Flow(double[] fractions,boolean resolved){this.fractions=fractions;this.resolved=resolved;}
    }
    /** A certificate is valid independently of traversal/cache order. A failed search at
     * depth d is reusable only for budgets <= d; it never certifies a truncated basin. */
    private static final class Drainage {
        private final S2BedrockRunoffHistory.Source source;private final BooleanSupplier cancelled;
        private final double[] materializedHeight;private final int materializedX,materializedZ,materializedWidth,materializedDepth;
        private final Map<Long,Flow> flows=new LinkedHashMap<>(256,.75f,true){
            @Override protected boolean removeEldestEntry(Map.Entry<Long,Flow> e){return size()>32768;}
        };
        private final Map<Long,S2BedrockRunoffHistory.Frozen> terrain=new LinkedHashMap<>(256,.75f,true){
            @Override protected boolean removeEldestEntry(Map.Entry<Long,S2BedrockRunoffHistory.Frozen> e){return size()>32768;}
        };
        Drainage(S2BedrockRunoffHistory.Source source,BooleanSupplier cancelled,double[] materializedHeight,
                 int materializedX,int materializedZ,int materializedWidth,int materializedDepth) {
            this.source=source;this.cancelled=cancelled;this.materializedHeight=materializedHeight;
            this.materializedX=materializedX;this.materializedZ=materializedZ;
            this.materializedWidth=materializedWidth;this.materializedDepth=materializedDepth;
        }
        private double height(int x,int z) {
            poll(cancelled);long dx=(long)x-materializedX,dz=(long)z-materializedZ;
            // The frozen, validated surface already exists; only external dependencies need sampling.
            if(dx>=0&&dz>=0&&dx<materializedWidth&&dz<materializedDepth)
                return materializedHeight[(int)dz*materializedWidth+(int)dx];
            long key=key(x,z);var f=terrain.get(key);
            if(f==null){f=Objects.requireNonNull(source.sample(x,z));terrain.put(key,f);}
            var c=f.terrain();double height=c.bedrockY()+c.coverMetres();
            require(Double.isFinite(c.bedrockY())&&Double.isFinite(c.coverMetres())&&c.coverMetres()>=0&&Double.isFinite(height),
                    "Invalid upstream surface");return height;
        }
        private Flow flow(int x,int z) {
            // Reserve the remaining inherited-field halo for the older weathering,
            // slab and talus dependencies. Near the world edge an unsupported upstream
            // continuation is unknown, never a made-up closed divide or an out-of-range read.
            if(Math.abs((long)x)>=7_500_128 || Math.abs((long)z)>=7_500_128)
                return new Flow(new double[8],false);
            long key=key(x,z);var f=flows.get(key);if(f!=null)return f;
            double h=height(x,z);double[] drops=new double[8];boolean resolved=true;
            for(int d=0;d<8;d++){drops[d]=h-height(x+DX[d],z+DZ[d]);if(drops[d]==0)resolved=false;}
            f=new Flow(fractions(drops),resolved);flows.put(key,f);return f;
        }
        Closure close(int x,int z,int remaining) {
            poll(cancelled);var f=flow(x,z);
            if(!f.resolved||remaining<=f.failedDepth)return null;
            if(f.closed!=null)return f.closed.depth()<=remaining?f.closed:null;
            double area=AREA;int depth=0;
            for(int d=0;d<8;d++) {
                int nx=x+DX[d],nz=z+DZ[d];var donor=flow(nx,nz);
                if(!donor.resolved){f.failedDepth=MAX_UPSTREAM_DEPTH;return null;}
                double share=donor.fractions[7-d];if(!(share>0))continue;
                if(remaining==0){f.failedDepth=Math.max(f.failedDepth,remaining);return null;}
                var upstream=close(nx,nz,remaining-1);
                if(upstream==null){f.failedDepth=Math.max(f.failedDepth,remaining);return null;}
                area+=upstream.area()*share;depth=Math.max(depth,upstream.depth()+1);
            }
            require(Double.isFinite(area),"Nonfinite closed upstream area");
            f.closed=new Closure(area,depth);return f.closed;
        }
        private static long key(int x,int z){return ((long)x<<32)^(z&0xffffffffL);}
    }
    private static S2RunoffHistory.Point point(int i,int w,int gx,int gz,int halo){return new S2RunoffHistory.Point(gx-halo+i%w,gz-halo+i/w);}
    private static void require(boolean ok,String why){if(!ok)throw new IllegalArgumentException(why);}
    private static void poll(BooleanSupplier cancelled){Objects.requireNonNull(cancelled);
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())throw new CancellationException("Distributed runoff cancelled");}
}
