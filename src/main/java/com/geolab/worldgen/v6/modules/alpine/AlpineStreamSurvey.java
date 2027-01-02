// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.modules.alpine.AlpineWaterways.Cut;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.prebatch.ValleyNetwork;
import com.geolab.worldgen.v6.spi.FoundationFieldBus;
import com.geolab.worldgen.v6.spi.FoundationFieldBus.PlanetaryClimateSample;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static com.geolab.worldgen.v6.core.V6DeterministicHash.*;
import static com.geolab.worldgen.v6.modules.alpine.AlpineSituation.*;
import static com.geolab.worldgen.v6.modules.alpine.AlpineWaterways.key;
import static com.geolab.worldgen.v6.spi.V6ColumnProfile.NO_WATER;

/**
 * One finite survey on the pre-channel ground. The coarse receiver supplies a direction
 * and a water budget. Only a connected, supported part of the surveyed bed can hold water.
 */
final class AlpineStreamSurvey {
    // A plan may be requested by the eight neighbouring 128 m cells.
    static final int RADIUS = 184;
    private static final int[] DX = {1, 0, -1, 0}, DZ = {0, 1, 0, -1};
    private final FoundationFieldBus bus;
    private final AlpineWatershed.Surface terrain;
    private final AlpineWaterways rivers;
    private final ValleyNetwork.Node source;
    private final PlanetaryClimateSample climate;
    private final long seed;
    private final AlpineRunoff.Route route;
    private final boolean shared;
    private final Map<Long, V6ColumnProfile> sampled = new HashMap<>();
    private final Map<Long, Cut> cells = new HashMap<>();

    private record Point(int x, int z, int h, int stage) {
        long id() { return key(x,z); }
    }

    AlpineStreamSurvey(FoundationFieldBus bus, AlpineWatershed.Surface terrain, AlpineWaterways rivers,
                       ValleyNetwork.Node source, PlanetaryClimateSample climate) {
        this.bus = bus;
        this.terrain = terrain;
        this.rivers = rivers;
        this.source = source;
        this.climate = climate;
        seed = bus.worldSeed();
        route=RegionalLandscape.from(bus).structural() ? rivers.drainage.route(source) : null;
        shared=RegionalLandscape.from(bus).relief()!=null;
    }

    private V6ColumnProfile at(int x, int z) {
        long k = key(x,z);
        var c = sampled.get(k);
        if (c == null) {
            c = terrain.at(x,z);
            sampled.put(k,c);
        }
        return c;
    }

    private int distance(int x, int z) {
        return Math.max(Math.abs(x - source.worldX()), Math.abs(z - source.worldZ()));
    }

    private boolean open(V6ColumnProfile c) {
        String id = c.situationId();
        return (!c.subsystemId().equals("MOUNTAIN_VALLEY") || shared)
                && !c.hasSurfaceWater() && c.iceThicknessBlocks() == 0 && c.erraticClastBlocks() == 0
                && c.solidOrIceTopY() > -480 && c.localSlopeTan() < 1.08
                && !c.subsystemId().equals("SUMMIT_AND_CREST") && !id.contains("cirque")
                && !id.endsWith("exposed_shore") && !id.endsWith("gravel_bar")
                && !id.endsWith("infilled_basin") && !id.endsWith("seasonal_basin");
    }

    private static boolean gravel(V6ColumnProfile c) {
        return c.depositThicknessBlocks() > 0 && (c.depositType() == ScientificDepositType.ALLUVIAL_GRAVEL
                || c.depositType() == ScientificDepositType.TALUS_BRECCIA);
    }

    // Snap the regional station into a hollow or a contact on the actual slope.
    // All users of the same station see the same anchors, including across domain edges.
    private V6ColumnProfile anchor(ValleyNetwork.Node node) {
        long salt = hashCoords(seed ^ 0x7a47L,node.x(),node.z());
        var center = at(node.worldX(),node.worldZ());
        if (center.hasSurfaceWater()) return center;
        V6ColumnProfile best = null;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int k=0;k<9;k++) {
            double angle = (k + unitDouble(salt)) * (2*Math.PI / 9);
            double r = 5 + 24 * unitDouble(mix64(salt+k));
            int x = node.worldX() + (int)Math.round(Math.cos(angle)*r);
            int z = node.worldZ() + (int)Math.round(Math.sin(angle)*r);
            var c = at(x,z);
            if (c.hasSurfaceWater()) return c;
            if (!open(c) || c.localSlopeTan() > 0.76) continue;
            double drop = center.solidOrIceTopY() - c.solidOrIceTopY();
            double score = Math.min(10,drop) - 9*c.localSlopeTan() + (gravel(c) ? 1.5 : 0);
            if (score > bestScore) {
                bestScore = score;
                best = c;
            }
        }
        return best;
    }

    Map<Long,Cut> map() {
        var initial = at(source.worldX(),source.worldZ());
        if (initial.iceThicknessBlocks() > 0 || initial.hasSurfaceWater()) return Map.of();
        var ref = RegionalLandscape.normal(climate,V6WorldIdentity.toTrueElevationMetres(initial.topY()),
                RegionalLandscape.referenceMonth(climate));
        if (ref.meanC() < 0) return Map.of();
        var flux = route==null ? rivers.drainage.at(source.worldX(),source.worldZ()) : null;
        double water = flux==null ? 0 : flux.surfaceSupply();
        if (route==null ? water<1200 : route.supply()==AlpineRunoff.Supply.DRY || route.frozen()) return Map.of();
        boolean spring=route!=null ? route.spring() : flux.spring()>1000;
        // Terminal storage cannot fund an outgoing river. Search for a closed
        // depression on the uncut floor, or for a groundwater-fed seep.
        if (source.sink()) {
            if (open(initial) && impound(initial, water)) return finish();
            var low = anchor(source);
            if (low != null && open(low)) {
                var floor = descend(low);
                if (!impound(floor,water) && spring && floor.localSlopeTan()<0.3)
                    seep(floor, flux);
            }
            return finish();
        }
        var origin = anchor(source);
        if (origin == null || !open(origin)) return Map.of();
        var net = RegionalLandscape.from(bus).network();
        var receiver = net.node(source.nextX(),source.nextZ());
        var goal = anchor(receiver);
        int tx = goal == null ? receiver.worldX() : goal.worldX();
        int tz = goal == null ? receiver.worldZ() : goal.worldZ();
        var line = trace(origin,tx,tz,water);
        if (line.size() < 6 && (!shared || line.size()<2 || !receivingWater(line.getLast()))) {
            if (cells.isEmpty() && spring && origin.localSlopeTan()<0.32) seep(origin,flux);
            return finish();
        }

        // Annual volume is never a discharge in m3/s. The seasonal fraction and the
        // event supply are separate proxies for wetted width and the larger bed.
        double through=0;
        boolean perennial;
        if (route!=null) {
            perennial=route.supply().sustained();
            if (shared) {
                var end=line.getLast();
                var low=at(end.x,end.z);
                boolean drainsIntoBed=drains(low) && route.infiltration();
                boolean joins=receivingWater(end);
                // A spring or an upstream confluence can establish the supply,
                // but neither proves the downstream fate of this reach.
                if (!joins && !drainsIntoBed) perennial=false;
            }
        } else {
            double summer = ref.precipitationMm() * 12 / Math.max(1,climate.annualPrecipMm());
            double contribution = Math.min(water, flux.spring() + flux.local().iceLoss());
            through = contribution + (water - contribution) * Math.min(1, summer)
                    * smoothRamp(-48, 25, climate.moistureIndexIm());
            perennial = through >= 10000 && (climate.moistureIndexIm() > -22
                    || contribution > 6000 || flux.local().lakeOverflow() > flux.local().diffuseOverflow());
        }
        if (!perennial) {
            for (var p:line) {
                var c=at(p.x,p.z);
                if (!gravel(c) && (route!=null ? !route.sediment() : flux.local().mobileDebris()<=0)) continue;
                traceBed(p,EPHEMERAL_BED,NO_WATER);
                for (int d=0;d<4;d++) {
                    var side=at(p.x+DX[d],p.z+DZ[d]);
                    if (side.depositThicknessBlocks()==0 || side.localSlopeTan()>0.42
                            || Math.abs(side.solidOrIceTopY()-p.h)>1) continue;
                    traceBed(new Point(side.worldX(),side.worldZ(),side.solidOrIceTopY(),NO_WATER),
                            EPHEMERAL_BED,NO_WATER);
                }
            }
            return finish();
        }
        layChannel(line,flux,through);
        return finish();
    }

    private boolean impound(V6ColumnProfile c, double water) {
        if (!open(c) || distance(c.worldX(),c.worldZ()) > RADIUS-28) return false;
        return rivers.pond(c,source.worldX(),source.worldZ(),cells,water,route);
    }

    private V6ColumnProfile descend(V6ColumnProfile here) {
        for (int i=0;i<34;i++) {
            var next = here;
            for (int d=0;d<4;d++) {
                var c = at(here.worldX()+DX[d],here.worldZ()+DZ[d]);
                if (open(c) && c.solidOrIceTopY()<next.solidOrIceTopY()) next=c;
            }
            if (next==here) break;
            here=next;
        }
        return here;
    }

    private List<Point> trace(V6ColumnProfile here, int tx, int tz, double water) {
        var path = new ArrayList<Point>();
        Set<Long> seen = new HashSet<>();
        var bypass=new java.util.ArrayDeque<V6ColumnProfile>();
        int previous = Integer.MAX_VALUE;
        double errorX=0, errorZ=0;
        for (int k=0;k<288;k++) {
            int x=here.worldX(), z=here.worldZ(), h=here.solidOrIceTopY();
            if (distance(x,z)>RADIUS-9 || !seen.add(key(x,z))) break;
            double goal = Math.max(1,Math.hypot(tx-x,tz-z));
            // Retain sub-metre cross-slope drift instead of snapping a nearly
            // diagonal valley axis to the same cardinal direction at every step.
            double fallX=(at(x-5,z).solidOrIceTopY()-at(x+5,z).solidOrIceTopY())/10.0;
            double fallZ=(at(x,z-5).solidOrIceTopY()-at(x,z+5).solidOrIceTopY())/10.0;
            double gx=(tx-x)/goal + 2.4*fallX;
            double gz=(tz-z)/goal + 2.4*fallZ;
            double steer=1.7*gradientNoise2D(seed^0x5531L,x/13.0,z/13.0)
                    + 0.62*gradientNoise2D(seed^0x8a1fL,x/5.0,z/5.0);
            double vx=gx-steer*gz, vz=gz+steer*gx;
            double scale=Math.max(0.01,Math.abs(vx)+Math.abs(vz));
            errorX=Math.clamp(errorX+vx/scale,-1.3,1.3);
            errorZ=Math.clamp(errorZ+vz/scale,-1.3,1.3);
            int stage = Math.min(previous,h);
            V6ColumnProfile next = null;
            double score = Double.NEGATIVE_INFINITY;
            boolean joins = false;
            for (int d=0;d<4;d++) {
                int px=x+DX[d], pz=z+DZ[d];
                var c = at(px,pz);
                if (c.hasSurfaceWater()) {
                    if (c.waterSurfaceY() <= h && c.waterSurfaceY() >= h-1) {
                        joins = true;
                        stage = Math.min(stage,c.waterSurfaceY());
                    } else stage = Integer.MIN_VALUE;
                    continue;
                }
                stage = Math.min(stage,c.solidOrIceTopY());
                if (seen.contains(key(px,pz)) || !open(c)) continue;
                int drop = h-c.solidOrIceTopY();
                if (drop<0 || drop>1) continue;
                double value = errorX*DX[d]+errorZ*DZ[d]+0.21*drop
                        +0.12*(fallX*DX[d]+fallZ*DZ[d]);
                if (value>score) { score=value; next=c; }
            }
            if (stage < h-1 || previous!=Integer.MAX_VALUE && previous-stage>1) break;
            if (shared && !joins && bypass.isEmpty() && (goal<=1 || next==null || score<=0))
                findReceiver(here,seen,bypass);
            if (!joins && !bypass.isEmpty()) {
                next=bypass.removeFirst();
                if (shared) goal=Double.POSITIVE_INFINITY;
            } else if (!joins && (next==null || score<=0 || goal<=1)) {
                if (impound(here,water)) break;
                if (goal>1 && score<=0) {
                    if (next!=null) next=exitFlat(here,seen);
                    else if (stage==h && (route!=null ? competent() : water>=65000)) {
                        gravelOutlet(here,seen,bypass);
                        next=bypass.pollFirst();
                    }
                    if (next!=null) { errorX=0; errorZ=0; }
                }
            }
            path.add(new Point(x,z,h,stage));
            if (joins || next==null || goal<=1) break;
            errorX-=next.worldX()-x;
            errorZ-=next.worldZ()-z;
            previous=stage;
            here=next;
        }
        return path;
    }

    private boolean receivingWater(Point p) {
        for (int d=0;d<4;d++) {
            int x=p.x+DX[d],z=p.z+DZ[d];
            var c=at(x,z);
            if (c.hasSurfaceWater() && c.waterSurfaceY()<=p.stage && c.waterSurfaceY()>=p.stage-1) return true;
            var pool=cells.get(key(x,z));
            if (pool!=null && pool.wet() && pool.y()<=p.stage && pool.y()>=p.stage-1) return true;
        }
        return false;
    }

    // Search the actual receiving cross-section. Follow face contacts across a
    // flood bench. Only gravelOutlet may rework a lip with a confirmed lower bed.
    private void findReceiver(V6ColumnProfile start,Set<Long> visited,java.util.ArrayDeque<V6ColumnProfile> path) {
        var p=RegionalLandscape.from(bus).relief().at(start.worldX(),start.worldZ());
        if (p==null || p.weight()<0.90 || p.edge()>p.width() || !route.supply().sustained()) return;
        record Visit(V6ColumnProfile column,int level,Visit parent,double order) {}
        var openSet=new java.util.PriorityQueue<Visit>(java.util.Comparator.comparingDouble(Visit::order)
                .thenComparingInt(v->v.column.worldX()).thenComparingInt(v->v.column.worldZ()));
        var seen=new HashSet<Long>();
        openSet.add(new Visit(start,start.solidOrIceTopY(),null,0));
        for (int i=0;i<192 && !openSet.isEmpty();i++) {
            Visit from=openSet.remove();
            for (int d=0;d<4;d++) {
                int x=from.column.worldX()+DX[d],z=from.column.worldZ()+DZ[d];
                long k=key(x,z);
                if (distance(x,z)>RADIUS-9 || visited.contains(k) || !seen.add(k)) continue;
                var c=at(x,z);
                if (c.hasSurfaceWater()) {
                    if (from.level<c.waterSurfaceY() || from.level>c.waterSurfaceY()+1) continue;
                    for (Visit v=from;v.parent!=null;v=v.parent) path.addFirst(v.column);
                    return;
                }
                if (!open(c)) continue;
                int height=c.solidOrIceTopY();
                if (height>from.level || height<from.level-1) continue;
                var target=RegionalLandscape.from(bus).relief().at(x,z);
                if (target==null || target.thalweg()>p.thalweg()+p.radius()) continue;
                openSet.add(new Visit(c,height,from,target.thalweg()+0.5*(height-start.solidOrIceTopY())));
            }
        }
    }

    // Only rework a single loose gravel lip after proving a lower outlet
    // beyond it. Keep the entire route, so the next local bend cannot strand it.
    private void gravelOutlet(V6ColumnProfile start, Set<Long> visited,
                              java.util.ArrayDeque<V6ColumnProfile> route) {
        record Step(V6ColumnProfile point, Step previous, int distance) {}
        int head=start.solidOrIceTopY();
        var todo=new ArrayList<Step>();
        var seen=new HashSet<Long>();
        todo.add(new Step(start,null,0));
        for (int i=0;i<todo.size() && i<96;i++) {
            var from=todo.get(i);
            if (from.distance>=14) break;
            for (int d=0;d<4;d++) {
                int x=from.point.worldX()+DX[d], z=from.point.worldZ()+DZ[d];
                long k=key(x,z);
                if (visited.contains(k) || !seen.add(k) || distance(x,z)>RADIUS-9) continue;
                var c=at(x,z);
                if (!open(c)) continue;
                if (from.previous==null) {
                    if (c.depositType()!=ScientificDepositType.ALLUVIAL_GRAVEL
                            || c.bedrockTopY()!=head || c.depositThicknessBlocks()!=1) continue;
                } else if (c.solidOrIceTopY()==head-1 && from.point.solidOrIceTopY()==head) {
                    route.addFirst(c);
                    for (Step p=from;p.previous!=null;p=p.previous) route.addFirst(p.point);
                    return;
                } else if (c.solidOrIceTopY()!=head) continue;
                todo.add(new Step(c,from,from.distance+1));
            }
        }
    }

    // A flat terrace can hide a nearby descent behind a bend.
    private V6ColumnProfile exitFlat(V6ColumnProfile here,Set<Long> visited) {
        record Step(V6ColumnProfile p, V6ColumnProfile first) {}
        var todo=new ArrayList<Step>();
        var seen=new HashSet<Long>();
        todo.add(new Step(here,null));
        int h=here.solidOrIceTopY();
        for (int i=0;i<todo.size() && i<32;i++) {
            var from=todo.get(i);
            for (int d=0;d<4;d++) {
                int x=from.p.worldX()+DX[d], z=from.p.worldZ()+DZ[d];
                long k=key(x,z);
                if (visited.contains(k) || !seen.add(k) || distance(x,z)>RADIUS-9) continue;
                var c=at(x,z);
                if (!open(c)) continue;
                var first=from.first==null ? c : from.first;
                if (c.solidOrIceTopY()==h-1) return first;
                if (c.solidOrIceTopY()==h) todo.add(new Step(c,first));
            }
        }
        return null;
    }

    private double permeability(V6ColumnProfile c) {
        return bus.lithologyAt(c.worldX(),V6WorldIdentity.toTrueElevationMetres(c.bedrockTopY()),
                c.worldZ()).permeabilityLog10();
    }

    private boolean drains(V6ColumnProfile c) {
        return gravel(c) || permeability(c) > -12.9;
    }

    private void traceBed(Point p, AlpineSituation type, int waterTable) {
        if (!open(at(p.x,p.z))) return;
        cells.putIfAbsent(p.id(), new Cut(NO_WATER,type,false,NO_WATER,0,2,waterTable));
    }

    // Most recharge remains pore water. Resolve a water-filled fracture only
    // where joints, hydraulic supply and an intact rock roof coexist.
    private void wetContact(V6ColumnProfile floor,AlpineWatershed.Reach flux) {
        // Constrain discharge to a connected low bench at the aquifer contact.
        var work=new ArrayDeque<V6ColumnProfile>();
        var seen=new HashSet<Long>();
        work.add(floor);
        int level=floor.solidOrIceTopY();
        double loss=smoothRamp(-16,-11,permeability(floor));
        double spread=Math.sqrt(RegionalLandscape.from(bus).network().reach(source.x(),source.z()).localAreaCells())
                *(1-loss*0.65)/(0.3+floor.localSlopeTan());
        while (!work.isEmpty() && seen.size()<128) {
            var c=work.removeFirst();
            int x=c.worldX(),z=c.worldZ();
            if (!seen.add(key(x,z)) || !open(c) || distance(x,z)>=RADIUS-1) continue;
            double dist=Math.hypot(x-floor.worldX(),z-floor.worldZ());
            if (dist>spread || c.localSlopeTan()>0.38 || Math.abs(c.solidOrIceTopY()-level)>1) continue;
            if (dist>0 && !gravel(c) && c.depositThicknessBlocks()==0 && permeability(c)<-14) continue;
            traceBed(new Point(x,z,c.solidOrIceTopY(),NO_WATER),SEEP,fissure(c,flux));
            for (int d=0;d<4;d++) work.add(at(x+DX[d],z+DZ[d]));
        }
    }

    private int fissure(V6ColumnProfile c, AlpineWatershed.Reach flux) {
        int x=c.worldX(), z=c.worldZ();
        if ((route!=null ? !route.infiltration() && !route.spring() : flux.groundwaterIn()+flux.local().recharge()<1800) || permeability(c)<-14
                || bus.stressAt(x,z).shearProximity()<0.35) return NO_WATER;
        double limited=route!=null ? (competent()?0:1)
                : 1-smoothRamp(1800,18000,flux.groundwaterIn()+flux.local().recharge());
        int depth=3+(int)Math.round(2*smoothRamp(0.10,0.50,c.localSlopeTan())
                + 2*limited);
        int y=c.bedrockTopY()-depth;
        for (int d=0;d<4;d++) {
            var near=at(x+DX[d],z+DZ[d]);
            if (near.bedrockTopY()<=y+1 || near.iceThicknessBlocks()>0) return NO_WATER;
        }
        return y;
    }

    private void seep(V6ColumnProfile floor, AlpineWatershed.Reach flux) {
        if (shared) { wetContact(floor,flux); return; }
        int x=floor.worldX(), z=floor.worldZ();
        for (int i=-2;i<=2;i++) for (int j=-2;j<=2;j++) {
            if (i*i+j*j>5) continue;
            var c=at(x+i,z+j);
            if (!open(c) || c.localSlopeTan()>0.38 || Math.abs(c.solidOrIceTopY()-floor.solidOrIceTopY())>1) continue;
            traceBed(new Point(x+i,z+j,c.solidOrIceTopY(),NO_WATER), SEEP, fissure(c,flux));
        }
    }

    private boolean competent() {
        return route.supply()==AlpineRunoff.Supply.STREAM || route.supply()==AlpineRunoff.Supply.RIVER;
    }

    private void layChannel(List<Point> line, AlpineWatershed.Reach flux, double through) {
        int loss=-1, gain=-1;
        if (route!=null ? route.infiltration() && !competent() : flux.channelLoss()+flux.local().recharge()>1500 && flux.groundwaterOut()>0) {
            for (int i=4;i<line.size()-4;i++) {
                var p=line.get(i);
                var c=at(p.x,p.z);
                if (drains(c)) {
                    if (loss<0) loss=i;
                    continue;
                }
                if (loss>=0 && i-loss>=3 && p.h<line.get(loss).h && c.localSlopeTan()<0.48) {
                    gain=i;
                    break;
                }
                loss=-1;
            }
        }
        // Estimated wetted envelope for a high-flow season, capped by valley confinement.
        var basin=shared ? RegionalLandscape.from(bus).network().reach(source.x(),source.z()) : null;
        double radius;
        if (shared) {
            double area=Math.sqrt(basin.localAreaCells())+Math.sqrt(basin.tributaryCells());
            double slope=(line.getFirst().stage-line.getLast().stage)/(double)line.size();
            double capture=Math.sqrt(area)*(1+smoothRamp(-25,55,climate.moistureIndexIm()));
            radius=capture/(1+Math.max(0,slope))/(route.infiltration()?1.4:1);
        } else {
            radius = route==null ? Math.clamp(1.12 + 1.13*Math.sqrt(through/130000.0),0.85,3.8)
                    : switch (route.supply()) { case RIVER -> 3.65; case STREAM -> 2.55; default -> 1.62; };
        }
        var last=line.getLast();
        boolean joins=false;
        for (int d=0;d<4;d++) {
            int x=last.x+DX[d], z=last.z+DZ[d];
            if (at(x,z).hasSurfaceWater() || cells.containsKey(key(x,z))) joins=true;
        }
        int n=line.size();
        for (int i=0;i<n;i++) {
            var p=line.get(i);
            var c=at(p.x,p.z);
            if (gain>=0 && i>=loss && i<gain) {
                traceBed(p,UNDERFLOW,fissure(c,flux));
                continue;
            }
            boolean returning = i==gain || i==0 && (route!=null ? route.spring() : flux.spring()>500) && c.localSlopeTan() < 0.5;
            boolean sinking = i+1==loss && gain>=0 || i==n-1 && !joins && drains(c)
                    && (!shared || route.infiltration());
            int drop = i>0 ? line.get(i-1).stage-p.stage : 0;
            boolean scour = drop>0 && i+1<n && line.get(i+1).stage==p.stage
                    && (gravel(c) || c.localSlopeTan()<0.48) && (route!=null ? competent() : through>65000);
            var type = returning ? SPRING : sinking ? LOSING_STREAM : scour ? STEP_POOL : MOUNTAIN_STREAM;
            cells.putIfAbsent(p.id(), new Cut(p.stage,type,false,p.stage-(type==STEP_POOL?2:1),
                    0,0,NO_WATER));
        }

        // Fill from the thalweg outwards. Every additional strip is face-connected
        // and supported at the highest adjoining stage. No fill across a dry sill.
        var sides = new HashMap<Long,Cut>();
        for (int i=0;i<n;i++) {
            var p=line.get(i);
            var cut=cells.get(p.id());
            if (!cut.wet() || cut.still()) continue;
            var c=at(p.x,p.z);
            int after = i+1<n ? line.get(i+1).stage : p.stage;
            double bar = gradientNoise2D(seed^0x736bcL,p.x/9.0,p.z/9.0);
            double bank = (gravel(c) ? 0.42 : 0) - 0.72*Math.min(1,c.localSlopeTan());
            double width = radius + bank + 1.6*bar + (cut.type()==STEP_POOL ? 0.65 : 0);
            if (shared) {
                double head=route.spring() ? 1 : Math.sqrt((i+1)/(double)n);
                double taper=!joins && route.infiltration() ? Math.sqrt((n-i)/(double)n) : 1;
                width=Math.max(0,width)*head*taper;
            } else if (i<3 || i>=n-3 && !joins) width*=0.75;
            int limit = (int)Math.min(4, Math.floor(width+0.4));
            for (int d=0;d<4;d++) for (int side=1; side<=limit; side++) {
                int px=p.x+DX[d]*side, pz=p.z+DZ[d]*side;
                long k=key(px,pz);
                if (cells.containsKey(k)) break;
                var q=at(px,pz);
                int h=q.solidOrIceTopY();
                if (!open(q) || h<p.stage || h>p.stage+1 || side>1 && h!=p.stage
                        || q.localSlopeTan()>0.92 || side>width+0.4*gradientNoise2D(seed^0xe924L,px/5.0,pz/5.0)) break;
                boolean safe=true;
                for (int a=0;a<4;a++) {
                    var b=at(px+DX[a],pz+DZ[a]);
                    var existing=cells.get(key(b.worldX(),b.worldZ()));
                    if (existing!=null && existing.wet()) {
                        if (Math.abs(existing.y()-p.stage)>1) safe=false;
                    } else if (b.hasSurfaceWater() || b.iceThicknessBlocks()>0 || b.solidOrIceTopY()<p.stage) {
                        safe=false;
                    }
                }
                if (!safe || after<p.stage && side>1) break;
                sides.putIfAbsent(k,new Cut(p.stage,MOUNTAIN_STREAM,false));
            }
        }
        cells.putAll(sides);
        fitBanks(line);
        var head=line.getFirst();
        if (cells.get(head.id()).type()==SPRING) seep(at(head.x,head.z),flux);
        if (gain>=0) {
            var returnPoint=line.get(gain);
            seep(at(returnPoint.x,returnPoint.z),flux);
        }
        if (!joins) {
            var c=at(last.x,last.z);
            if (drains(c) && (route!=null ? route.infiltration() : flux.local().recharge()+flux.channelLoss()>0)) {
                for (int d=0;d<4;d++) {
                    var neighbor=at(last.x+DX[d],last.z+DZ[d]);
                    if (neighbor.solidOrIceTopY()<=last.h && drains(neighbor)) {
                        traceBed(new Point(neighbor.worldX(),neighbor.worldZ(),neighbor.solidOrIceTopY(),NO_WATER),UNDERFLOW,fissure(neighbor,flux));
                    }
                }
            }
            if (shared ? route.infiltration() && drains(c) : drains(c) || c.localSlopeTan()<0.25) seep(c,flux);
        }
    }

    private int rim(int x,int z) {
        int low=Integer.MAX_VALUE;
        for (int d=0;d<4;d++) {
            int px=x+DX[d], pz=z+DZ[d];
            var other=cells.get(key(px,pz));
            if (other!=null && other.wet()) continue;
            var base=at(px,pz);
            if (!base.hasSurfaceWater()) low=Math.min(low,base.solidOrIceTopY());
        }
        return low;
    }

    // Water can fall *onto* a lower wetted column before spreading to a bank.
    // Fit each stage to the two adjacent cross sections, then enforce a
    // non-rising thalweg. Neither operation raises the surrounding hillside.
    private void fitBanks(List<Point> line) {
        for (var item:cells.entrySet()) {
            var c=item.getValue();
            if (!c.wet() || c.still()) continue;
            int x=(int)(item.getKey()>>32), z=item.getKey().intValue();
            int limit=rim(x,z);
            for (int d=0;d<4;d++) {
                var n=cells.get(key(x+DX[d],z+DZ[d]));
                if (n!=null && n.wet()) limit=Math.min(limit,rim(x+DX[d],z+DZ[d]));
            }
            if (c.y()>limit) item.setValue(lower(c,limit));
        }
        int head=Integer.MAX_VALUE;
        for (Point p:line) {
            var c=cells.get(p.id());
            if (c==null || !c.wet() || c.still()) continue;
            head=Math.min(head,c.y());
            if (c.y()>head) cells.put(p.id(),lower(c,head));
        }
    }

    private static Cut lower(Cut cut,int stage) {
        var type = cut.type()==STEP_POOL ? MOUNTAIN_STREAM : cut.type();
        return new Cut(stage,type,false);
    }

    private Map<Long,Cut> finish() {
        if (cells.isEmpty()) return Map.of();
        var margins = new HashMap<Long,Cut>();
        for (var item:cells.entrySet()) {
            var c = item.getValue();
            if (!c.wet()) continue;
            int x=(int)(item.getKey()>>32), z=item.getKey().intValue();
            int feeds=0, step=0;
            for (int d=0;d<4;d++) {
                var neighbor=cells.get(key(x+DX[d],z+DZ[d]));
                if (neighbor!=null && neighbor.wet()) {
                    if (neighbor.y()>=c.y()) feeds++;
                    if (neighbor.y()>c.y()) step++;
                }
            }
            // A single upstream head can sustain a native flowing cell. Two
            // adjacent sources recreate a full source when Minecraft updates.
            if (!c.still() && c.type()!=SPRING && c.type()!=STEP_POOL && (feeds==1 || step>0))
                item.setValue(new Cut(c.y(),c.type(),false,c.floor(),1,0,NO_WATER));
            for (int dx=-3;dx<=3;dx++) for (int dz=-3;dz<=3;dz++) {
                int dist=dx*dx+dz*dz;
                if (dist>9 || dist==0) continue;
                long k=key(x+dx,z+dz);
                if (cells.containsKey(k)) continue;
                int snow = dist<=2 ? 1 : dist<=5 ? 6 : 16;
                var old=margins.get(k);
                if (old==null || old.snowLimit()>snow)
                    margins.put(k,new Cut(NO_WATER,STREAM_BANK,false,NO_WATER,0,snow,NO_WATER));
            }
        }
        cells.putAll(margins);
        return cells;
    }
}
