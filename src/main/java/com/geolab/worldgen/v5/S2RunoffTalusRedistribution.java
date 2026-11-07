package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One bounded, uncalibrated dry-cover reworking pass over the post-runoff surface. */
public final class S2RunoffTalusRedistribution {
    public static final String VERSION="s2-post-runoff-talus-redistribution-v14";

    public record Node(S2DistributedRunoff.Node runoff,double finalCoverMetres,
                       double incomingSolidCubicMetres,double outgoingSolidCubicMetres) {}
    public record Patch(int minGridX,int minGridZ,int width,int depth,List<Node> nodes) {
        public Patch { nodes=List.copyOf(nodes); }
        public Node node(int x,int z) {
            long dx=(long)x-minGridX,dz=(long)z-minGridZ;
            if(dx<0||dz<0||dx>=width||dz>=depth)
                throw new IllegalArgumentException("Outside post-runoff talus patch");
            return nodes.get((int)dz*width+(int)dx);
        }
    }

    private S2RunoffTalusRedistribution() {}

    public static Patch evolve(S2BedrockRunoffHistory.Source source,int gx,int gz,int width,int depth,
                               BooleanSupplier cancelled) {
        Objects.requireNonNull(source);poll(cancelled);
        if(width<1||depth<1||width>17||depth>17
                ||gx<Integer.MIN_VALUE+256||gz<Integer.MIN_VALUE+256
                ||gx>Integer.MAX_VALUE-256||gz>Integer.MAX_VALUE-256)
            throw new IllegalArgumentException("Unsupported post-runoff talus extent");

        // The talus pass needs the runoff-modified one-cell halo, so materialize it in
        // the same runoff solve rather than wrapping the history sampler and recomputing.
        var runoff=S2DistributedRunoff.evolve(source,gx-1,gz-1,width+2,depth+2,cancelled);
        var relaxed=S2TalusRedistribution.evolve((x,z)-> {
            var n=runoff.node(x,z);
            return new S2RockfallHistory.Column(n.bedrockY(),n.finalCoverMetres());
        },gx,gz,width,depth,1,cancelled);

        var nodes=new ArrayList<Node>(width*depth);
        for(int z=0;z<depth;z++)for(int x=0;x<width;x++) {
            poll(cancelled);var n=relaxed.nodes().get(z*width+x);
            nodes.add(new Node(runoff.node(gx+x,gz+z),n.coverMetres(),
                    n.incomingSolidCubicMetres(),n.outgoingSolidCubicMetres()));
        }
        poll(cancelled);return new Patch(gx,gz,width,depth,nodes);
    }

    private static void poll(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if(cancelled.getAsBoolean()||Thread.currentThread().isInterrupted())
            throw new CancellationException("Post-runoff talus redistribution cancelled");
    }
}
