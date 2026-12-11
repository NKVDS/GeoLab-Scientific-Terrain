package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** Lazily measured teaching observations. Never invoked from terrain generation. */
public final class CirqueHornObservations {
    private final CirquePatchOperator history;
    private final S2MacroPatchEngine terrain;
    private S2MacroPatchEngine control;
    private S2MacroPatchEngine slabControl;
    private final LinkedHashMap<Long,Optional<CirqueCrownProfile.Profile>> measurements=new LinkedHashMap<>(32,.75f,true);

    public CirqueHornObservations(S2MacroPatchEngine terrain, CirquePatchOperator history) {
        this.terrain=terrain; this.history=history;
    }
    public List<CirqueCrownProfile.Profile> within(int x0,int z0,int x1,int z1,BooleanSupplier cancelled) {
        return within(x0, z0, x1, z1, null, cancelled);
    }
    public List<CirqueCrownProfile.Profile> within(int x0,int z0,int x1,int z1,String variantKey,BooleanSupplier cancelled) {
        return within(x0,z0,x1,z1,variantKey,true,cancelled);
    }
    List<CirqueCrownProfile.Profile> hostsWithin(int x0,int z0,int x1,int z1,BooleanSupplier cancelled) {
        return within(x0,z0,x1,z1,null,false,cancelled);
    }
    private List<CirqueCrownProfile.Profile> within(int x0,int z0,int x1,int z1,String variantKey,
                                                    boolean labelled,BooleanSupplier cancelled) {
        if (x1<x0 || z1<z0 || (long)x1-x0>256 || (long)z1-z0>256) throw new IllegalArgumentException("observation extent");
        int width=CirquePatchOperator.TILE_METRES;
        var out=new ArrayList<CirqueCrownProfile.Profile>();
        // Fine anchors belong to the nearest coarse node, which can lie up
        // to half a process cell outside the original candidate bounds.
        int ownerMargin = 24 + history.candidateOwnershipMargin();
        for(int tz=Math.floorDiv(z0-ownerMargin,width);tz<=Math.floorDiv(z1+ownerMargin,width);tz++)
            for(int tx=Math.floorDiv(x0-ownerMargin,width);tx<=Math.floorDiv(x1+ownerMargin,width);tx++) {
                if(cancelled.getAsBoolean()) return List.of();
                var list=history.candidatesAt(tx*width,tz*width,x0-24,z0-24,x1+24,z1+24,() -> {
                    if (cancelled.getAsBoolean()) throw new java.util.concurrent.CancellationException();
                    com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
                });
                for(var c:list) {
                    if(c.x()<x0-24 || c.x()>x1+24 || c.z()<z0-24 || c.z()>z1+24) continue;
                    if(cancelled.getAsBoolean()) return List.of();
                    measured(c).filter(p->p.summitX()>=x0 && p.summitX()<=x1 && p.summitZ()>=z0 && p.summitZ()<=z1
                            && (!labelled || p.hornFamily()) && (variantKey == null || p.variantKeys().contains(variantKey)))
                            .ifPresent(out::add);
                }
            }
        return List.copyOf(out);
    }
    private synchronized Optional<CirqueCrownProfile.Profile> measured(CirqueSummitSources.Candidate c) {
        long key=((long)c.x()<<32)|Integer.toUnsignedLong(c.z());
        var present=measurements.get(key);
        if(present!=null) return present;
        if(control==null) control=terrain.withoutCirqueOccupation();
        java.util.function.IntBinaryOperator before = (x,z) -> control.projectColumn(x,z).bedrockTop();
        java.util.function.IntBinaryOperator after = summitReader(terrain,c.x(),c.z());
        Runnable checkpoint = com.geolab.worldgen.performance.PlanningCancellation::checkpoint;
        var measured = S2MacroPatchEngine.hasCoupledFluvialSteps(terrain.worldIdentity().model())
                ? CirqueCrownProfile.measureWithSteepHeadwalls(c, before, after,
                        S2MacroPatchEngine.hasSubstepSurfaceBalance(terrain.worldIdentity().model()),
                        S2MacroPatchEngine.hasSharedFaceExposure(terrain.worldIdentity().model()), checkpoint)
                : CirqueCrownProfile.measure(c, before, after, checkpoint);
        var p = measured.filter(CirqueCrownProfile.Profile::validHorn);
        if (S2MacroPatchEngine.hasFaceAlignedWalls(terrain.worldIdentity().model()))
            p = p.map(profile -> profile.withContourBand(continuousReader(control), continuousReader(terrain), checkpoint));
        if(measurements.size()>=128) measurements.pollFirstEntry();
        measurements.put(key,p);
        return p;
    }

    private static HornContourBand.Rock continuousReader(S2MacroPatchEngine engine) {
        var cache = new java.util.HashMap<Long, Double>();
        return (x, z) -> cache.computeIfAbsent(((long) x << 32) | Integer.toUnsignedLong(z),
                ignored -> engine.continuousBedrock(x, z));
    }

    // The refinement window is dense. Do not generate whole chunks for distant, sparse wall probes.
    static java.util.function.IntBinaryOperator summitReader(S2MacroPatchEngine terrain,int x,int z) {
        int minX=(x-24)>>4,minZ=(z-24)>>4;
        int[][] chunks=new int[16][];
        int[] probes=new int[16];
        return (u,v)->{
            if(Math.abs(u-x)>24 || Math.abs(v-z)>24) return terrain.projectColumn(u,v).bedrockTop();
            int cx=u>>4,cz=v>>4,i=(cz-minZ)*4+cx-minX;
            if(chunks[i]==null) {
                if(++probes[i]<8) return terrain.projectColumn(u,v).bedrockTop();
                var columns=terrain.projectChunkColumns(cx,cz);
                int[] heights=new int[256];
                for(int j=0;j<256;j++) heights[j]=columns[j].bedrockTop();
                chunks[i]=heights;
            }
            return chunks[i][(v&15)*16+(u&15)];
        };
    }

    private synchronized S2MacroPatchEngine slabControl() {
        if (slabControl == null) slabControl = terrain.withoutShallowSlabFailure();
        return slabControl;
    }

    public List<HornShoulder.Observation> shoulders(int x0,int z0,int x1,int z1,BooleanSupplier cancelled) {
        var out = new ArrayList<HornShoulder.Observation>();
        // Query nearby parent peaks even when the shoulder belongs to a different patch.
        for (int tz=z0-144; tz<=z1+144; tz+=256) for (int tx=x0-144; tx<=x1+144; tx+=256) {
            for (var profile : within(tx,tz,Math.min(tx+255,x1+144),Math.min(tz+255,z1+144),cancelled)) {
                for (var side : profile.sides()) {
                    double dx = side.source().wallX()-profile.summitX(), dz = side.source().wallZ()-profile.summitZ();
                    double length = Math.hypot(dx,dz);
                    for (int d=24; d<=Math.min(144,length-18); d+=4) {
                        if (cancelled.getAsBoolean()) return List.of();
                        int x=profile.summitX()+(int)Math.round(d*dx/length);
                        int z=profile.summitZ()+(int)Math.round(d*dz/length);
                        if (x<x0 || x>x1 || z<z0 || z>z1) continue;
                        var slides = new ArrayList<com.geolab.worldgen.v5.dag.FrozenMacroPatch.SlabTransfer>();
                        for (int pz=Math.floorDiv(z-13,128); pz<=Math.floorDiv(z+13,128); pz++)
                            for (int px=Math.floorDiv(x-13,128); px<=Math.floorDiv(x+13,128); px++)
                                slides.addAll(terrain.macroPatch(px,pz).slabTransfers());
                        HornShoulder.measure(x,z,dx/length,dz/length,
                                (u,v)->slabControl().projectColumn(u,v).bedrockTop(),
                                (u,v)->terrain.projectColumn(u,v).bedrockTop(),slides).ifPresent(out::add);
                    }
                }
            }
        }
        return List.copyOf(out);
    }
}
