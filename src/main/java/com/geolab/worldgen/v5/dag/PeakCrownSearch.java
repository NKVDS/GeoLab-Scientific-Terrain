package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.v5.dag.ops.LocalPeakCrown;
import com.geolab.worldgen.v5.dag.ops.RankedPeakMassif;
import com.geolab.worldgen.v5.dag.ops.ToothedCrown;
import com.geolab.worldgen.v5.dag.ops.ImmatureSummit;
import com.geolab.worldgen.v5.dag.ops.ErodedSummit;
import com.geolab.worldgen.v5.dag.ops.JointedCrown;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Optional;
import java.util.function.BooleanSupplier;

/** A query-local cache of exact rock columns. Plateaux are owned by the topology solver's
 * row-major representative, not by the cell where their erosion or merge saddle occurred. */
final class PeakCrownSearch {
    record Hit(int x,int z,double distance,String description) {}
    static final class Exhausted extends RuntimeException {}
    private final S2MacroPatchEngine engine;
    private final BooleanSupplier cancelled;
    private final HashMap<Long,int[]> chunks=new HashMap<>();
    private final HashSet<Long> charged=new HashSet<>();
    private final HashMap<Long,int[]> controlChunks=new HashMap<>();
    private final HashSet<Long> controlCharged=new HashSet<>();
    private final HashMap<Long,int[]> slabControlChunks = new HashMap<>();
    private final HashSet<Long> slabControlCharged = new HashSet<>();
    private final HashSet<Long> indexedSlabPatches = new HashSet<>();
    private final HashMap<Long,Double> slabCutByNode = new HashMap<>();
    private S2MacroPatchEngine control;
    private S2MacroPatchEngine slabControl;
    private final LocalPeakCrown.Workspace work=new LocalPeakCrown.Workspace();
    PeakCrownSearch(S2MacroPatchEngine engine,BooleanSupplier cancelled) {
        this.engine=engine;
        this.cancelled=cancelled==null ? ()->false : cancelled;
    }
    int coldCount() { return charged.size()+controlCharged.size()+slabControlCharged.size(); }
    private void checkpoint() {
        if (cancelled.getAsBoolean()) throw new java.util.concurrent.CancellationException();
        com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
    }
    private static long key(int x,int z) { return (long)x<<32 | Integer.toUnsignedLong(z); }
    private void charge(S2MacroPatchEngine source, HashSet<Long> budget, int px,int pz) {
        long patch=key(px,pz);
        if (!budget.contains(patch) && source.cachedMacroPatch(px,pz).isEmpty()) {
            if (coldCount()>=S2ObservationSearch.MAX_COLD_PATCH_BUDGET) throw new Exhausted();
            budget.add(patch);
        }
    }
    private int rock(int x,int z) {
        return rock(engine,chunks,charged,x,z);
    }
    private int controlRock(int x,int z) {
        return rock(control(),controlChunks,controlCharged,x,z);
    }
    private S2MacroPatchEngine control() {
        if (control == null) control = engine.withoutCirqueOccupation();
        return control;
    }
    private int rock(S2MacroPatchEngine source, HashMap<Long,int[]> cache, HashSet<Long> budget, int x,int z) {
        int cx=x>>4, cz=z>>4;
        var tile=cache.get(key(cx,cz));
        if (tile==null) {
            checkpoint();
            int px=cx>>3,pz=cz>>3;
            if (chunks.size()+controlChunks.size()+slabControlChunks.size()>=4096) throw new Exhausted();
            charge(source,budget,px,pz);
            var columns=source.projectChunkColumns(cx,cz);
            tile=new int[256];
            for (int i=0;i<tile.length;i++) tile[i]=columns[i].bedrockTop();
            cache.put(key(cx,cz),tile);
        }
        return tile[(z&15)*16+(x&15)];
    }
    Hit nearest(int px,int pz,String target,double ox,double oz,double radiusSq,
                S2ObservationSearch.Bounds b, java.util.function.Consumer<LocalPeakCrown.Measurement> observedCrown) {
        Hit best=null;
        if(target.equals("main_secondary_peak")) {
            for(var p:RankedPeakMassif.inTile(px,pz,this::rock,this::checkpoint)) {
                int x=p.secondary().x(),z=p.secondary().z();
                double d=Math.hypot(x+.5-ox,z+.5-oz);
                if(b.contains(x,z) && d*d<=radiusSq && (best==null || d<best.distance()))
                    best=new Hit(x,z,d,RankedPeakMassif.describe(p));
            }
            return best;
        }
        int x0=px*128,z0=pz*128;
        boolean eroded = ErodedSummit.isKey(target);
        for(int z=Math.max(z0,b.minZ());z<=Math.min(z0+127,b.maxZ());z++) {
            checkpoint();
            for(int x=Math.max(x0,b.minX());x<=Math.min(x0+127,b.maxX());x++) {
                double dx=x+.5-ox,dz=z+.5-oz,d2=dx*dx+dz*dz;
                if(d2>radiusSq || best!=null && d2>=best.distance()*best.distance()) continue;
                if (eroded) {
                    var evidence = erodedAt(x,z,ErodedSummit.BREACHED.equals(target));
                    if (evidence.isPresent() && evidence.get().key().equals(target))
                        best=new Hit(x,z,Math.sqrt(d2),evidence.get().describe());
                    continue;
                }
                if(!possibleRoot(x,z)) continue;
                var m=LocalPeakCrown.at(x,z,this::rock,this::checkpoint,work);
                if(m.isEmpty()) continue;
                var point=m.get().summits().getFirst().summit();
                if(point.x()!=x || point.z()!=z) continue;
                if(observedCrown!=null) observedCrown.accept(m.get());
                if(target.equals("toothed_peak")) {
                    var teeth=teeth(m.get());
                    if(teeth.isPresent()) best=new Hit(x,z,Math.sqrt(d2),teeth.get().describe());
                } else if (JointedCrown.KEY.equals(target)) {
                    var evidence = jointed(x,z);
                    if (evidence.isPresent()) best = new Hit(x,z,Math.sqrt(d2),evidence.get().describe());
                } else if(target.equals("immature_blunt_peak")) {
                    var evidence=immature(m.get());
                    if(evidence.isPresent()) best=new Hit(x,z,Math.sqrt(d2),evidence.get().describe());
                } else if(m.get().matches(target)) best=new Hit(x,z,Math.sqrt(d2),m.get().describe());
            }
        }
        return best;
    }

    java.util.Optional<JointedCrown.Evidence> jointed(int x, int z) {
        if (!S2MacroPatchEngine.hasFractures(engine.worldIdentity().model())) return java.util.Optional.empty();
        var transfers = new ArrayList<FrozenMacroPatch.SlabTransfer>();
        int radius = JointedCrown.RADIUS;
        int minPatchX = S2MacroPatchEngine.patchCoordFromBlock(x-radius);
        int maxPatchX = S2MacroPatchEngine.patchCoordFromBlock(x+radius);
        int minPatchZ = S2MacroPatchEngine.patchCoordFromBlock(z-radius);
        int maxPatchZ = S2MacroPatchEngine.patchCoordFromBlock(z+radius);
        for (int pz = minPatchZ; pz <= maxPatchZ; pz++) {
            for (int px = minPatchX; px <= maxPatchX; px++) {
                checkpoint();
                charge(engine,charged,px,pz);
                transfers.addAll(engine.macroPatch(px,pz).slabTransfers());
            }
        }
        return JointedCrown.measure(x,z,this::rock,transfers,event ->
                engine.lithologyField().weaknessBandMask(event.sourceX(),event.sourceZ(),event.sourceBedrockY()));
    }
    Optional<ErodedSummit.Evidence> erodedAt(int x, int z, boolean breach) {
        if (!breach && !isMaximum(x,z,this::rock)) return Optional.empty();
        var cirque = cirqueErodedAt(x,z,breach);
        if (breach || cirque.isPresent()) return cirque;

        int west = x & ~3, north = z & ~3;
        double eastWeight = (x - west) / 4.0, southWeight = (z - north) / 4.0;
        double directCut = slabCutAtNode(west,north) * (1-eastWeight) * (1-southWeight);
        if (eastWeight > 0) directCut += slabCutAtNode(west+4,north) * eastWeight * (1-southWeight);
        if (southWeight > 0) directCut += slabCutAtNode(west,north+4) * (1-eastWeight) * southWeight;
        if (eastWeight > 0 && southWeight > 0) directCut += slabCutAtNode(west+4,north+4) * eastWeight * southWeight;
        if (directCut < 1) return Optional.empty();
        return ErodedSummit.slabCap(x,z,this::slabControlRock,this::rock,directCut,this::checkpoint);
    }

    private Optional<ErodedSummit.Evidence> cirqueErodedAt(int x, int z, boolean breach) {
        double ice = iceCut(engine,charged,x,z);
        if (ice < (breach ? 2 : 1)) return Optional.empty();
        if (!isMaximum(x,z,this::controlRock)) return Optional.empty();
        double additionalIce = ice-iceCut(control(),controlCharged,x,z);
        return breach ? ErodedSummit.breach(x,z,this::controlRock,this::rock,additionalIce,this::checkpoint)
                : ErodedSummit.cap(x,z,this::controlRock,this::rock,additionalIce,this::checkpoint);
    }

    private int slabControlRock(int x, int z) {
        if (slabControl == null) slabControl = engine.withoutShallowSlabFailure();
        return rock(slabControl,slabControlChunks,slabControlCharged,x,z);
    }

    private double slabCutAtNode(int x, int z) {
        int px = S2MacroPatchEngine.patchCoordFromBlock(x);
        int pz = S2MacroPatchEngine.patchCoordFromBlock(z);
        long patchKey = key(px,pz);
        if (!indexedSlabPatches.contains(patchKey)) {
            checkpoint();
            charge(engine,charged,px,pz);
            // The receipt reports solid cubic metres removed from one 4 m by 4 m support.
            for (var slide : engine.macroPatch(px,pz).slabTransfers()) {
                slabCutByNode.merge(key(slide.sourceX(),slide.sourceZ()), slide.rockSolidM3() / 16.0, Double::sum);
            }
            indexedSlabPatches.add(patchKey);
        }
        return slabCutByNode.getOrDefault(key(x,z),0.0);
    }
    private static boolean isMaximum(int x,int z,java.util.function.IntBinaryOperator surface) {
        int top = surface.applyAsInt(x,z);
        for (int dz=-1; dz<=1; dz++) for (int dx=-1; dx<=1; dx++)
            if (surface.applyAsInt(x+dx,z+dz)>top) return false;
        return true;
    }
    private double iceCut(S2MacroPatchEngine source,HashSet<Long> budget,int x,int z) {
        int gx=x>>2, gz=z>>2, px=gx>>5, pz=gz>>5;
        charge(source,budget,px,pz);
        var patch=source.macroPatch(px,pz);
        double fx=(x&3)*.25,fz=(z&3)*.25;
        double north=patch.cutGlacial(patch.nodeIndex(gx,gz))*(1-fx)+patch.cutGlacial(patch.nodeIndex(gx+1,gz))*fx;
        double south=patch.cutGlacial(patch.nodeIndex(gx,gz+1))*(1-fx)+patch.cutGlacial(patch.nodeIndex(gx+1,gz+1))*fx;
        return north*(1-fz)+south*fz;
    }
    java.util.Optional<ImmatureSummit.Evidence> immature(LocalPeakCrown.Measurement crown) {
        return ImmatureSummit.measure(crown,this::rock,
                (x,z)->(int)Math.round(engine.inheritedRelief().spectralSplitElevation1m(x,z)),(gx,gz)->{
                    int px=gx>>5, pz=gz>>5;
                    charge(engine,charged,px,pz);
                    var patch=engine.macroPatch(px,pz);
                    return patch.cutGlacial(patch.nodeIndex(gx,gz));
                },this::checkpoint);
    }
    java.util.Optional<ToothedCrown.Evidence> teeth(LocalPeakCrown.Measurement crown) {
        return ToothedCrown.measure(crown, this::rock,
                (x,z)->(int)Math.round(engine.inheritedRelief().spectralSplitElevation1m(x,z)), this::checkpoint);
    }
    private boolean possibleRoot(int x,int z) {
        int h=rock(x,z);
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            int other=rock(x+dx,z+dz);
            if(other>h || other==h && (dz<0 || dz==0 && dx<0)) return false;
        }
        return true;
    }
    static java.util.Optional<String> rankedAt(S2MacroPatchEngine engine,int x,int z) {
        // Cheap plateau check before allocating a multi-patch reader for ordinary columns.
        int h=engine.projectColumn(x,z).bedrockTop();
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            int y=engine.projectColumn(x+dx,z+dz).bedrockTop();
            if(y>h || y==h && (dz<0 || dz==0 && dx<0)) return java.util.Optional.empty();
        }
        var reader=new PeakCrownSearch(engine,null);
        return RankedPeakMassif.inTile(x>>7,z>>7,reader::rock,reader::checkpoint).stream()
                .filter(p->p.secondary().x()==x && p.secondary().z()==z)
                .findFirst().map(RankedPeakMassif::describe);
    }
}
