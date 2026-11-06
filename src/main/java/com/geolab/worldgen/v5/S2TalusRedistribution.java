package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Bounded dry-granular relaxation of existing v9 cover; never erodes new bedrock.
 * Excess surface slope over the declared repose angle drives conservative D8 transfers.
 * Eight synchronous passes are a numerical relaxation stage, not a calibrated duration,
 * velocity model, complete runout, or proof of final slope equilibrium. */
public final class S2TalusRedistribution {
    public static final String VERSION = "s2-dry-talus-redistribution-v10";
    public static final int SPACING = 4, PASSES = 8;
    public static final double REPOSE_GRADE = Math.tan(Math.toRadians(35));
    private static final double SOLID_AREA = 16 * .65;
    private static final int[] DX = {-1,0,1,-1,1,-1,0,1};
    private static final int[] DZ = {-1,-1,-1,0,0,1,1,1};
    @FunctionalInterface public interface Source { S2RockfallHistory.Column sample(int gridX, int gridZ); }
    public record Node(S2RockfallHistory.Column initial, double coverMetres,
                       double incomingSolidCubicMetres, double outgoingSolidCubicMetres) {}
    public record Patch(int minGridX, int minGridZ, int width, int depth, List<Node> nodes) {
        public Patch { nodes = List.copyOf(nodes); }
        public Node node(int x, int z) {
            long dx=(long)x-minGridX, dz=(long)z-minGridZ;
            if(dx<0 || dz<0 || dx>=width || dz>=depth) throw new IllegalArgumentException("Outside talus patch");
            return nodes.get((int)dz*width+(int)dx);
        }
    }
    private record Key(int x, int z) {}
    private record Surface(double[] cover) {
        private Surface(Patch p) { this(p.nodes().stream().mapToDouble(Node::coverMetres).toArray()); }
    }
    private final S2DrySlabHistory source;
    private final S2BoundedPatchCache<Key,Surface> patches = new S2BoundedPatchCache<>(256);
    public S2TalusRedistribution(S2DrySlabHistory source) { this.source=Objects.requireNonNull(source); }
    public S2RockfallHistory.Column sample(int x,int z) {
        return sample(x,z,()->Thread.currentThread().isInterrupted());
    }
    public S2RockfallHistory.Column sample(int x,int z,BooleanSupplier cancelled) {
        poll(cancelled);return column(x,z,source.sample(x,z,cancelled),cancelled);
    }
    S2RockfallHistory.Column sampleSupport(int x,int z,BooleanSupplier cancelled) {
        poll(cancelled);return column(x,z,source.sampleSupport(x,z,cancelled),cancelled);
    }
    private S2RockfallHistory.Column column(int x,int z,S2RockfallHistory.Column base,BooleanSupplier cancelled) {
        int gx=Math.floorDiv(x,4),gz=Math.floorDiv(z,4);
        var key=new Key(Math.floorDiv(gx,16),Math.floorDiv(gz,16));
        var patch=patches.get(key,cancelled,()->new Surface(evolve(
                (ix,iz)->source.sampleSupport(Math.multiplyExact(ix,4),Math.multiplyExact(iz,4),cancelled),
                key.x()*16,key.z()*16,17,17,cancelled)));
        int localX=Math.floorMod(gx,16),localZ=Math.floorMod(gz,16);
        double tx=Math.floorMod(x,4)/4.,tz=Math.floorMod(z,4)/4.,cover=0;
        for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++)
            cover+=(dx==0?1-tx:tx)*(dz==0?1-tz:tz)*patch.cover()[(localZ+dz)*17+localX+dx];
        poll(cancelled);return new S2RockfallHistory.Column(base.bedrockY(),cover);
    }
    public static Patch evolve(Source source,int gx,int gz,int width,int depth,BooleanSupplier cancelled) {
        return evolve(source,gx,gz,width,depth,PASSES,cancelled);
    }
    static Patch evolve(Source source,int gx,int gz,int width,int depth,int passes,BooleanSupplier cancelled) {
        Objects.requireNonNull(source);poll(cancelled);
        if(width<1 || depth<1 || width>17 || depth>17 || passes<1 || passes>PASSES
                || gx<Integer.MIN_VALUE+64 || gz<Integer.MIN_VALUE+64
                || gx>Integer.MAX_VALUE-64 || gz>Integer.MAX_VALUE-64)
            throw new IllegalArgumentException("Unsupported talus work extent");
        // Every shared transfer depends only on its two endpoints: one ring per pass.
        int w=width+2*passes,h=depth+2*passes,n=w*h;
        var initial=new S2RockfallHistory.Column[n];
        double[] rock=new double[n],stock=new double[n],next=new double[n];
        double[] incoming=new double[n],outgoing=new double[n];
        for(int z=0;z<h;z++)for(int x=0;x<w;x++) {
            poll(cancelled);int i=z*w+x;
            var c=Objects.requireNonNull(source.sample(gx-passes+x,gz-passes+z));
            require(Double.isFinite(c.bedrockY()) && Double.isFinite(c.coverMetres()) && c.coverMetres()>=0,
                    "Invalid frozen talus terrain");
            initial[i]=c;rock[i]=c.bedrockY();stock[i]=c.coverMetres()*SOLID_AREA;
            require(Double.isFinite(stock[i]) && Double.isFinite(rock[i]+c.coverMetres()),"Nonfinite talus stock/surface");
        }
        for(int pass=0;pass<passes;pass++) {
            int inset=pass+1;
            for(int z=inset;z<h-inset;z++)for(int x=inset;x<w-inset;x++) {
                poll(cancelled);int i=z*w+x;double in=0,out=0;
                for(int d=0;d<8;d++) {
                    int j=(z+DZ[d])*w+x+DX[d];
                    double q=transfer(rock[i],stock[i],rock[j],stock[j],4*Math.hypot(DX[d],DZ[d]));
                    if(q>0)out+=q;else in-=q;
                }
                double retained=stock[i]-out;
                require(retained>=0 && Double.isFinite(retained+in),"Talus donor overdraw/nonfinite transfer");
                next[i]=retained+in;incoming[i]+=in;outgoing[i]+=out;
            }
            double[] swap=stock;stock=next;next=swap;
        }
        var result=new ArrayList<Node>(width*depth);
        for(int z=passes;z<h-passes;z++)for(int x=passes;x<w-passes;x++) {
            poll(cancelled);int i=z*w+x;
            result.add(new Node(initial[i],stock[i]/SOLID_AREA,incoming[i],outgoing[i]));
        }
        poll(cancelled);return new Patch(gx,gz,width,depth,result);
    }
    /** Symmetric shared-edge amount; positive means a -> b. No traversal-order dependence. */
    private static double transfer(double rockA,double stockA,double rockB,double stockB,double distance) {
        double drop=(rockA+stockA/SOLID_AREA)-(rockB+stockB/SOLID_AREA);
        require(Double.isFinite(drop),"Nonfinite talus surface drop");
        double excess=Math.abs(drop)-REPOSE_GRADE*distance;
        if(!(excess>0))return 0;
        double donor=drop>0?stockA:stockB;
        // Each of at most eight neighbours owns at most 1/8 of the frozen stock.
        // Four downward ULPs reserve headroom for eight rounded sums, without fixed epsilon.
        double share=donor/8;
        for(int i=0;i<4 && share>0;i++)share=Math.max(0,Math.nextDown(share));
        double q=Math.min(share,excess*SOLID_AREA/16);
        require(Double.isFinite(q) && q>=0,"Invalid talus flux");
        return drop>0?q:-q;
    }
    private static void require(boolean ok,String message) { if(!ok)throw new IllegalArgumentException(message); }
    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if(cancelled.getAsBoolean() || Thread.currentThread().isInterrupted())throw new CancellationException("Talus relaxation cancelled");
    }
}
