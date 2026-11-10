package com.geolab.worldgen.v5;

import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Continue the v15 or v16 post-runoff single pass to the same eight-pass numerical
 * relaxation already used before runoff. Existing loose stock alone travels;
 * bedrock, climate and runoff are not rerun or retuned. This is finite dry cover
 * reworking, not calibrated travel time, slope equilibrium or primary valley origin. */
public final class S2PostRunoffRunoutHistory {
    public static final String VERSION = "s2-post-runoff-cover-runout-v18";
    public static final String COUPLED_VERSION = "s2-post-runoff-failure-and-runout-v19";
    public static final int ADDITIONAL_PASSES = S2TalusRedistribution.PASSES - 1;
    private static final int TILE = 16;
    @FunctionalInterface public interface Source {
        S2RockfallHistory.Column sample(int x, int z, BooleanSupplier cancelled);
    }
    private record Key(int x, int z) {}
    private record Surface(double[] cover) {}
    private final Source source;
    private final S2BoundedPatchCache<Key, Surface> patches = new S2BoundedPatchCache<>(128);
    public S2PostRunoffRunoutHistory(Source source) { this.source = Objects.requireNonNull(source); }
    public S2RockfallHistory.Column sample(int x, int z) {
        return sample(x,z,()->Thread.currentThread().isInterrupted());
    }
    public S2RockfallHistory.Column sample(int x, int z, BooleanSupplier cancelled) {
        if (Math.abs((long)x)>30_000_000 || Math.abs((long)z)>30_000_000)
            throw new IllegalArgumentException("Runout column outside world support");
        return sampleSupport(x,z,cancelled);
    }
    public S2RockfallHistory.Column sampleSupport(int x, int z, BooleanSupplier cancelled) {
        poll(cancelled);
        if(Math.abs((long)x)>30_000_512 || Math.abs((long)z)>30_000_512)
            throw new IllegalArgumentException("Runout history support exceeded");
        var base=source.sample(x,z,cancelled);
        int gx=Math.floorDiv(x,4),gz=Math.floorDiv(z,4);
        var key=new Key(Math.floorDiv(gx,TILE),Math.floorDiv(gz,TILE));
        var surface=patches.get(key,cancelled,()-> {
            var patch=evolve(source,key.x()*TILE,key.z()*TILE,TILE+1,TILE+1,cancelled);
            return new Surface(patch.nodes().stream().mapToDouble(S2TalusRedistribution.Node::coverMetres).toArray());
        });
        int lx=Math.floorMod(gx,TILE),lz=Math.floorMod(gz,TILE);
        double tx=Math.floorMod(x,4)/4.,tz=Math.floorMod(z,4)/4.,cover=0;
        for(int dz=0;dz<2;dz++)for(int dx=0;dx<2;dx++)
            cover+=(dx==0?1-tx:tx)*(dz==0?1-tz:tz)*surface.cover()[(lz+dz)*(TILE+1)+lx+dx];
        poll(cancelled);
        return new S2RockfallHistory.Column(base.bedrockY(),cover);
    }
    /** Independent owned-cell balance is checked before the compact surface can be cached. */
    public static S2TalusRedistribution.Patch evolve(Source source,int gx,int gz,int width,int depth,
                                                     BooleanSupplier cancelled) {
        Objects.requireNonNull(source);poll(cancelled);
        var patch=S2TalusRedistribution.evolve((ix,iz)->source.sample(Math.multiplyExact(ix,4),
                Math.multiplyExact(iz,4),cancelled),gx,gz,width,depth,ADDITIONAL_PASSES,cancelled);
        for(var node:patch.nodes()) {
            double initial=node.initial().coverMetres()*10.4;
            double incoming=node.incomingSolidCubicMetres(),outgoing=node.outgoingSolidCubicMetres();
            double remaining=node.coverMetres()*10.4;
            double residual=initial+incoming-outgoing-remaining;
            if(!Double.isFinite(remaining)||remaining<0||Math.abs(residual)>128*Math.ulp(Math.max(1,initial+incoming+outgoing)))
                throw new IllegalStateException("Post-runoff runout stock closure failed");
        }
        poll(cancelled);return patch;
    }
    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())
            throw new java.util.concurrent.CancellationException("Post-runoff runout cancelled");
    }
}
