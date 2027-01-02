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

    private final boolean hydrography;

    record Cut(int y, AlpineSituation type, boolean still, int floor, int level, int snowLimit, int aquifer) {
        Cut(int y, AlpineSituation type, boolean still) {
            this(y,type,still,still ? V6ColumnProfile.NO_WATER : y - 1,0,0,V6ColumnProfile.NO_WATER);
        }
        boolean wet() { return y != V6ColumnProfile.NO_WATER; }
        int priority() {
            if (still) return 5;
            if (wet()) return 4;
            return type == STREAM_BANK ? 1 : type == EPHEMERAL_BED ? 2 : 3;
        }
    }
    // Keep only an immutable, spatially bounded index in each frozen domain.
    // A normal column is far outside most surrounding plans.
    private static final class Plan {
        final int i,j;
        final long[] points;
        final Cut[] data;
        final int x0,x1,z0,z1;

        Plan(int i, int j, Map<Long,Cut> cells) {
            this.i=i;
            this.j=j;
            points=new long[cells.size()];
            data=new Cut[points.length];
            int left=Integer.MAX_VALUE, right=Integer.MIN_VALUE;
            int back=Integer.MAX_VALUE, front=Integer.MIN_VALUE;
            int n=0;
            for (long key:cells.keySet()) {
                int x=(int)(key>>32), z=(int)key;
                left=Math.min(left,x);
                right=Math.max(right,x);
                back=Math.min(back,z);
                front=Math.max(front,z);
                points[n++]=key;
            }
            x0=left; x1=right; z0=back; z1=front;
            java.util.Arrays.sort(points);
            for (int k=0;k<points.length;k++) data[k]=cells.get(points[k]);
        }

        Cut get(int x,int z) {
            if (x<x0 || x>x1 || z<z0 || z>z1) return null;
            int index=java.util.Arrays.binarySearch(points,key(x,z));
            return index>=0 ? data[index] : null;
        }
    }
    static long key(int x, int z) { return ((long)x << 32) | (z & 0xffffffffL); }

    AlpineWaterways(FoundationFieldBus bus, AlpineWatershed.Surface base, AlpineWatershed drainage, boolean hydrography) {
        this.hydrography = hydrography;
        this.bus = bus;
        this.base = base;
        this.drainage = drainage;
    }

    boolean adjacent(int x,int z) {
        for (int d=0;d<4;d++) {
            var c = at(x+DX[d],z+DZ[d]);
            if (c != null && c.wet()) return true;
        }
        return false;
    }

    private static final Cut INTACT_BANK = new Cut(V6ColumnProfile.NO_WATER,STREAM_BANK,false,
            V6ColumnProfile.NO_WATER,0,1,V6ColumnProfile.NO_WATER);

    Cut at(int x, int z) {
        var cut=rawAt(x,z);
        if (!hydrography || cut==null || cut.still()) return cut;
        cut=fitContact(x,z,cut);
        if (!cut.wet()) return cut;
        boolean connected=false, fed=false;
        for (int d=0;d<4;d++) {
            int nx=x+DX[d], nz=z+DZ[d];
            var n=rawAt(nx,nz);
            if (n==null || !n.wet()) continue;
            n=fitContact(nx,nz,n);
            if (!n.wet()) continue;
            connected=true;
            if (n.y()>cut.y() || n.y()==cut.y() && n.level()==0) fed=true;
        }
        if (!connected) {
            for (int d=0;d<4;d++)
                if (base.at(x+DX[d],z+DZ[d]).hasSurfaceWater()) return cut;
            return INTACT_BANK;
        }
        // Two equal, thin headwater cells must not depend on one another for supply.
        if (cut.level()!=0 && !fed)
            return new Cut(cut.y(),cut.type(),false,cut.floor(),0,cut.snowLimit(),cut.aquifer());
        return cut;
    }

    // Plans are independent. Resolve contacts against raw plans only, so this
    // check never depends on projection order or on a neighbouring chunk.
    private Cut fitContact(int x,int z,Cut cut) {
        if (cut.still() || !cut.wet() && cut.type()!=EPHEMERAL_BED) return cut;
        int backwater=cut.y();
        for (int d=0;d<4;d++) {
            var n=rawAt(x+DX[d],z+DZ[d]);
            if (n==null || !n.wet()) continue;
            if (!cut.wet()) return INTACT_BANK;
            if (n.still()) backwater=Math.max(backwater,n.y());
        }
        if (backwater==cut.y()) return cut;
        if (backwater>cut.y()+1 || !holds(x,z,backwater)) return INTACT_BANK;
        for (int d=0;d<4;d++) {
            int nx=x+DX[d], nz=z+DZ[d];
            var n=rawAt(nx,nz);
            if (n!=null && n.wet() && n.y()<backwater && !holds(nx,nz,backwater)) return INTACT_BANK;
        }
        int floor=backwater-(cut.type()==STEP_POOL ? 2 : 1);
        return new Cut(backwater,cut.type(),false,floor,0,0,V6ColumnProfile.NO_WATER);
    }

    private boolean holds(int x,int z,int head) {
        for (int d=0;d<4;d++) {
            int nx=x+DX[d], nz=z+DZ[d];
            var n=rawAt(nx,nz);
            if (n!=null && n.wet()) continue;
            var bank=base.at(nx,nz);
            if (!bank.hasSurfaceWater() && bank.solidOrIceTopY()<head) return false;
        }
        return true;
    }

    private Cut rawAt(int x,int z) {
        var plan=owner(x,z);
        return plan==null ? null : plan.get(x,z);
    }

    AlpineWatershed.Reach supplyingReach(int x,int z) {
        var plan=owner(x,z);
        if (plan==null || !plan.get(x,z).wet()) return drainage.at(x,z);
        return drainage.at(plan.i*CELL_STEP_M+CELL_STEP_M/2,plan.j*CELL_STEP_M+CELL_STEP_M/2);
    }

    private Plan owner(int x,int z) {
        int i = Math.floorDiv(x,CELL_STEP_M), j = Math.floorDiv(z,CELL_STEP_M);
        Cut found = null;
        Plan owner = null;
        for (int b=j-1;b<=j+1;b++) for (int a=i-1;a<=i+1;a++) {
            int dx = a*CELL_STEP_M+CELL_STEP_M/2-x;
            int dz = b*CELL_STEP_M+CELL_STEP_M/2-z;
            if (Math.max(Math.abs(dx),Math.abs(dz)) > (hydrography ? AlpineStreamSurvey.RADIUS : LIMIT+24)) continue;
            var candidate = plan(a,b);
            var value = candidate.get(x,z);
            if (value == null) continue;
            if (found == null || value.priority() > found.priority()
                    || hydrography && value.priority() == found.priority()
                    && ((value.still() ? value.y > found.y : value.y < found.y)
                    || value.y == found.y && value.snowLimit < found.snowLimit)) {
                found=value;
                owner=candidate;
            }
        }
        return owner;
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
            for (int i=Math.floorDiv(x,CELL_STEP_M)-1; i<=Math.floorDiv(x+size-1,CELL_STEP_M)+1; i++) {
                var p = plan(i,j);
                for (int k=0;k<p.points.length;k++) {
                    long key=p.points[k];
                    int px=(int)(key>>32), pz=(int)key;
                    if (p.data[k].type.situationId().equals(id) && px>=x && pz>=z && px<x+size && pz<z+size)
                        points.add(key);
                }
            }
    }

    private Plan survey(int i, int j) {
        var network = RegionalLandscape.from(bus).network();
        var n = network.node(i,j);
        var empty = new Plan(i,j,Map.of());
        var catchments=RegionalLandscape.from(bus).relief();
        if (catchments!=null) {
            var valley=catchments.at(n.worldX(),n.worldZ());
            if (valley!=null && valley.floor()) return empty;
            var reach=network.reach(i,j);
            if (!n.sink() && reach.inletCount()==0 && reach.localAreaCells()<3) return empty;
            if (!n.sink() && reach.inletCount()<2) {
                var supply=drainage.route(n);
                if (!supply.spring() && (reach.tributaryCells()==0 || !supply.supply().sustained())) return empty;
            }
        } else if (!n.sink() && network.reach(i,j).localAreaCells()<2) return empty;
        var climate = bus.climateAt(n.worldX(),n.worldZ());
        if (!hydrography && climate.moistureIndexIm() < -25) return empty;
        if (hydrography) {
            var survey = new AlpineStreamSurvey(bus,base,this,n,climate);
            return new Plan(i,j,survey.map());
        }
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
        return new Plan(i,j,cells);
    }

    private static boolean open(V6ColumnProfile c) {
        return !c.hasSurfaceWater() && c.iceThicknessBlocks()==0 && c.erraticClastBlocks()==0
                && c.localSlopeTan()<0.95 && c.solidOrIceTopY()>-480
                && !c.situationId().contains("cirque") && !c.situationId().endsWith("gravel_bar")
                && !c.situationId().endsWith("exposed_shore") && !c.situationId().endsWith("infilled_basin");
    }

    // Inventory the unmodified floor and the entire closed bank. Reject a survey
    // touching its spatial bound. A genuine sediment barrier must block a lower bedrock passage.
    boolean pond(V6ColumnProfile low, int cx, int cz, Map<Long,Cut> cells, double flow) {
        return pond(low,cx,cz,cells,flow,null);
    }

    boolean pond(V6ColumnProfile low, int cx, int cz, Map<Long,Cut> cells, double flow, AlpineRunoff.Route route) {
        if (route!=null && !route.supply().sustained()) return false;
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
            int porous=0;
            for (int k=0;k<q.size() && valid;k++) {
                var p=q.get(k);
                int x=p.worldX(), z=p.worldZ();
                var bed=bus.lithologyAt(x,V6WorldIdentity.toTrueElevationMetres(p.bedrockTopY()),z);
                if (route==null) leak+=AlpineLakeTree.loss(bed.permeabilityLog10(),y-p.solidOrIceTopY());
                else if (bed.permeabilityLog10()>-12.6) porous++;
                for (int d=0;d<4;d++) {
                    int nx=x+DX[d], nz=z+DZ[d];
                    if (!visited.add(key(nx,nz))) continue;
                    if (Math.max(Math.abs(nx-cx),Math.abs(nz-cz))>(hydrography ? AlpineStreamSurvey.RADIUS-4 : LIMIT+24)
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
            double evaporation = 0.4;
            if (hydrography) {
                var climate = bus.climateAt(low.worldX(),low.worldZ());
                double mean = climate.meanSeaLevelTempC() - climate.lapseRateCPerM()
                        * V6WorldIdentity.toTrueElevationMetres(y);
                evaporation = Math.clamp(0.28 + 0.032 * (mean + 0.4 * climate.seasonalAmpC()), 0.08, 1.4);
            }
            if (!valid) break;
            if (route==null ? leak + q.size() * evaporation > flow :
                    porous*3>q.size() && (head>1 || route.supply()==AlpineRunoff.Supply.BROOK)
                    || evaporation>0.9 && head>2 && !route.confluence()) break;
            if (q.size() < (hydrography ? 5 : 16)) continue;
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
