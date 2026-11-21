package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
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
    private final LinkedHashMap<Long,Optional<CirqueCrownProfile.Profile>> measurements=new LinkedHashMap<>(32,.75f,true);

    public CirqueHornObservations(S2MacroPatchEngine terrain, CirquePatchOperator history) {
        this.terrain=terrain; this.history=history;
    }
    public List<CirqueCrownProfile.Profile> within(int x0,int z0,int x1,int z1,BooleanSupplier cancelled) {
        return within(x0, z0, x1, z1, null, cancelled);
    }
    public List<CirqueCrownProfile.Profile> within(int x0,int z0,int x1,int z1,String variantKey,BooleanSupplier cancelled) {
        if (x1<x0 || z1<z0 || (long)x1-x0>256 || (long)z1-z0>256) throw new IllegalArgumentException("observation extent");
        int width=CirquePatchOperator.TILE_METRES;
        var out=new ArrayList<CirqueCrownProfile.Profile>();
        for(int tz=Math.floorDiv(z0-24,width);tz<=Math.floorDiv(z1+24,width);tz++)
            for(int tx=Math.floorDiv(x0-24,width);tx<=Math.floorDiv(x1+24,width);tx++) {
                if(cancelled.getAsBoolean()) return List.of();
                var list=history.candidatesAt(tx*width,tz*width,
                        com.geolab.worldgen.performance.PlanningCancellation::checkpoint);
                for(var c:list) {
                    if(c.x()<x0-24 || c.x()>x1+24 || c.z()<z0-24 || c.z()>z1+24) continue;
                    if(cancelled.getAsBoolean()) return List.of();
                    measured(c).filter(p->p.summitX()>=x0 && p.summitX()<=x1 && p.summitZ()>=z0 && p.summitZ()<=z1
                            && (variantKey == null || variantKey.equals(p.variantKey())))
                            .ifPresent(out::add);
                }
            }
        return List.copyOf(out);
    }
    private synchronized Optional<CirqueCrownProfile.Profile> measured(CirqueSummitSources.Candidate c) {
        long key=((long)c.x()<<32)|Integer.toUnsignedLong(c.z());
        var present=measurements.get(key);
        if(present!=null) return present;
        if(control==null) {
            var i=terrain.worldIdentity(); String m=S2MacroPatchEngine.RETREAT_VERSION;
            control=new S2MacroPatchEngine(i.seed(),S2WorldNbt.prepare(i.seed(),m,S2WorldNbt.generationIdentity(m),
                    i.poleDistanceMetres(),i.spawnLatitudeDeg(),i.equatorZ(),i.planetWaveSeed(),i.climateThermalCode(),
                    i.moistureClass(),i.seasonCode(),i.terrainBelt(),i.landformSkeleton(),i.regionalMinY(),i.regionalMaxY()));
        }
        var p=CirqueCrownProfile.measure(c,(x,z)->control.projectColumn(x,z).bedrockTop(),
                (x,z)->terrain.projectColumn(x,z).bedrockTop(),com.geolab.worldgen.performance.PlanningCancellation::checkpoint)
                .filter(CirqueCrownProfile.Profile::hornFamily);
        if(measurements.size()>=128) measurements.pollFirstEntry();
        measurements.put(key,p);
        return p;
    }
}
