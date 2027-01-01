// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReferenceArray;
import static com.geolab.worldgen.v6.modules.alpine.AlpineSituation.*;
import static com.geolab.worldgen.v6.prebatch.FrozenPreBatchTile.CELL_STEP_M;

/** Follows the actual surface at metre resolution. A route is owned by its source,
 * including the part extending into a neighbouring domain. */
final class AlpineWaterways {
    private static final int[] DX = {1,0,-1,0}, DZ = {0,1,0,-1};
    private static final int LIMIT = 96;
    private final FoundationFieldBus bus;
    private final AlpineWatershed.Surface base;
    final AlpineWatershed drainage;
    private final AtomicReferenceArray<Plan> plans = new AtomicReferenceArray<>(64);

    record Cut(int y, AlpineSituation type, boolean still) {}
    private record Plan(int i, int j, Map<Long,Cut> cells) {}
    private static long key(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }

    AlpineWaterways(FoundationFieldBus bus, AlpineWatershed.Surface base, AlpineWatershed drainage) {
        this.bus = bus;
        this.base = base;
        this.drainage = drainage;
    }

    boolean adjacent(int x,int z) {
        for (int d=0;d<4;d++) if (at(x+DX[d],z+DZ[d])!=null) return true;
        return false;
    }

    Cut at(int x, int z) {
        int i = Math.floorDiv(x,CELL_STEP_M), j = Math.floorDiv(z,CELL_STEP_M);
        Cut found = null;
        for (int b=j-1;b<=j+1;b++) for (int a=i-1;a<=i+1;a++) {
            int dx = a*CELL_STEP_M+CELL_STEP_M/2-x;
            int dz = b*CELL_STEP_M+CELL_STEP_M/2-z;
            if (Math.max(Math.abs(dx),Math.abs(dz)) > LIMIT+24) continue;
            var value = plan(a,b).cells.get(key(x,z));
            if (value!=null && (found==null || value.still && !found.still)) found=value;
        }
        return found;
    }

    private Plan plan(int a, int b) {
        int slot = (a&7)+((b&7)<<3);
        Plan plan = plans.get(slot);
        if (plan==null || plan.i!=a || plan.j!=b) {
            plan = survey(a,b);
            plans.set(slot,plan);
        }
        return plan;
    }

    void collect(int x, int z, int size, String id, java.util.Set<Long> points) {
        for (int j=Math.floorDiv(z,CELL_STEP_M)-1; j<=Math.floorDiv(z+size-1,CELL_STEP_M)+1; j++)
            for (int i=Math.floorDiv(x,CELL_STEP_M)-1; i<=Math.floorDiv(x+size-1,CELL_STEP_M)+1; i++)
                plan(i,j).cells.forEach((key,value) -> {
                    int px=(int)(key>>32), pz=key.intValue();
                    if (value.type.situationId().equals(id) && px>=x && pz>=z && px<x+size && pz<z+size)
                        points.add(key);
                });
    }

    private Plan survey(int i, int j) {
        var network = RegionalLandscape.from(bus).network();
        var n = network.node(i,j);
        var empty = new Plan(i,j,Map.of());
        if (!n.sink() && network.reach(i,j).localAreaCells()<2) return empty;
        var climate = bus.climateAt(n.worldX(),n.worldZ());
        if (climate.moistureIndexIm() < -25) return empty;
        var start = base.at(n.worldX(),n.worldZ());
        if (start.hasSurfaceWater() || start.iceThicknessBlocks()>0 || start.localSlopeTan()>0.78) return empty;
        if (RegionalLandscape.normal(climate,V6WorldIdentity.toTrueElevationMetres(start.topY()),
                RegionalLandscape.referenceMonth(climate)).meanC() < 0) return empty;
        var flux = drainage.at(n.worldX(),n.worldZ());
        double flow = flux.outgoing()+flux.retained();
        if (flow < 4_000) return empty;
        var path = new ArrayList<V6ColumnProfile>();
        var seen = new HashSet<Long>();
        var cells = new HashMap<Long,Cut>();
        var here = start;
        for (int k=0;k<LIMIT;k++) {
            int x=here.worldX(), z=here.worldZ();
            if (!seen.add(key(x,z)) || !open(here)) break;
            int h=here.solidOrIceTopY();
            V6ColumnProfile next = null;
            int fall = 0;
            boolean protectedBank = true;
            double best = -Double.MAX_VALUE;
            for (int d=0;d<4;d++) {
                int nx=x+DX[d], nz=z+DZ[d];
                var c=base.at(nx,nz);
                int drop=h-c.solidOrIceTopY();
                if (drop>1 || c.hasSurfaceWater() || c.iceThicknessBlocks()>0) protectedBank=false;
                if (seen.contains(key(nx,nz)) || drop<0 || !open(c)) continue;
                double score=drop*4.0 + (n.nextX()-i)*DX[d] + (n.nextZ()-j)*DZ[d];
                if (score>best) { best=score; next=c; fall=drop; }
            }
            if (fall==0 && (next==null || best<=0) && pond(here,n.worldX(),n.worldZ(),cells,flow)) break;
            if (!protectedBank) break;
            path.add(here);
            if (next==null) break;
            here=next;
        }
        if (path.size()>=10) {
            int losing=-1, returning=-1;
            // Only expose a losing reach if a lower, less permeable spring lip exists.
            if (flux.groundwaterIn()+flux.local().recharge()>900) {
                for (int k=3;k<path.size()-3;k++) {
                    var p=path.get(k);
                    var porous=p.depositType()==ScientificDepositType.ALLUVIAL_GRAVEL
                            || p.depositType()==ScientificDepositType.TALUS_BRECCIA;
                    if (porous && losing<0) losing=k;
                    if (!porous && losing>=0 && p.solidOrIceTopY()<path.get(losing).solidOrIceTopY()
                            && k-losing>=3) { returning=k; break; }
                }
            }
            for (int k=0;k<path.size();k++) {
                var p=path.get(k);
                if (returning>=0 && k>=losing && k<returning) continue;
                var type=k==returning || k==0 && flux.spring()>500 ? SPRING : MOUNTAIN_STREAM;
                cells.putIfAbsent(key(p.worldX(),p.worldZ()),new Cut(p.solidOrIceTopY()-1,type,false));
            }
        }
        return new Plan(i,j,Map.copyOf(cells));
    }

    private static boolean open(V6ColumnProfile c) {
        return !c.hasSurfaceWater() && c.iceThicknessBlocks()==0 && c.erraticClastBlocks()==0
                && c.localSlopeTan()<0.95 && c.solidOrIceTopY()>-480
                && !c.situationId().contains("cirque") && !c.situationId().endsWith("gravel_bar")
                && !c.situationId().endsWith("exposed_shore") && !c.situationId().endsWith("infilled_basin");
    }

    // Inventory the unmodified floor and the entire closed bank. Reject a survey
    // touching its spatial bound. A genuine sediment barrier must block a lower bedrock passage.
    private boolean pond(V6ColumnProfile low, int cx, int cz, Map<Long,Cut> cells, double flow) {
        int floor=low.solidOrIceTopY();
        for (int head=1;head<=4;head++) {
            int y=floor+head;
            var q=new ArrayList<V6ColumnProfile>();
            var visited=new HashSet<Long>();
            q.add(low);
            visited.add(key(low.worldX(),low.worldZ()));
            var barriers = new ArrayList<V6ColumnProfile>();
            boolean valid=true;
            double leak=0;
            for (int k=0;k<q.size() && valid;k++) {
                var p=q.get(k);
                int x=p.worldX(), z=p.worldZ();
                var bed=bus.lithologyAt(x,V6WorldIdentity.toTrueElevationMetres(p.bedrockTopY()),z);
                leak+=AlpineLakeTree.loss(bed.permeabilityLog10(),y-p.solidOrIceTopY());
                for (int d=0;d<4;d++) {
                    int nx=x+DX[d], nz=z+DZ[d];
                    if (!visited.add(key(nx,nz))) continue;
                    if (Math.max(Math.abs(nx-cx),Math.abs(nz-cz))>LIMIT+24
                            || Math.max(Math.abs(nx-low.worldX()),Math.abs(nz-low.worldZ()))>23) { valid=false; break; }
                    var near=base.at(nx,nz);
                    if (near.hasSurfaceWater() || near.iceThicknessBlocks()>0 || near.situationId().contains("cirque")) {
                        valid=false;
                        break;
                    }
                    if (near.solidOrIceTopY() < y) {
                        if (!open(near) || near.solidOrIceTopY()<floor || q.size()>=720) { valid=false; break; }
                        q.add(near);
                    } else if (near.bedrockTopY()<y && near.depositThicknessBlocks()>0) {
                        barriers.add(near);
                    }
                }
            }
            if (!valid || leak+q.size()*0.4>flow) break;
            if (q.size()<16) continue;
            var type = barrierType(q,barriers,y);
            for (var c:q) cells.put(key(c.worldX(),c.worldZ()),new Cut(y,type,true));
        }
        return !cells.isEmpty();
    }

    // Removing just one deposit family must open a lower path through the rim.
    private AlpineSituation barrierType(List<V6ColumnProfile> lake, List<V6ColumnProfile> rim, int y) {
        var inside = new HashSet<Long>();
        for (var p : lake) inside.add(key(p.worldX(),p.worldZ()));
        for (var material : List.of(ScientificDepositType.GLACIAL_TILL,ScientificDepositType.TALUS_BRECCIA)) {
            var seen = new HashSet<>(inside);
            var queue = new ArrayList<V6ColumnProfile>();
            for (var p : rim) if (p.depositType()==material) {
                queue.add(p);
                seen.add(key(p.worldX(),p.worldZ()));
            }
            for (int k=0;k<queue.size() && k<96;k++) {
                var p=queue.get(k);
                for (int d=0;d<4;d++) {
                    int x=p.worldX()+DX[d], z=p.worldZ()+DZ[d];
                    if (!seen.add(key(x,z))) continue;
                    var n=base.at(x,z);
                    if (n.solidOrIceTopY()<y)
                        return material==ScientificDepositType.GLACIAL_TILL ? MORAINE_LAKE : ROCKFALL_LAKE;
                    if (n.depositType()==material && n.bedrockTopY()<y && n.iceThicknessBlocks()==0)
                        queue.add(n);
                }
            }
        }
        return VALLEY_POOL;
    }
}
