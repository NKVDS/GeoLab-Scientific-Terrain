// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.core.*;
import com.geolab.worldgen.v6.prebatch.*;
import com.geolab.worldgen.v6.spi.*;
import com.geolab.worldgen.v6.survey.SurveyPalette;
import java.util.*;

/** Walk successive transverse sections using face adjacency, including across negative domains. */
public final class V6RangeNetworkTest {
    static final V6ModuleRegistry MODULES=new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    static final String DEEP="DEEPLY_INCISED_RANGE";
    static V6PipelineEngine world(long id,String c,double lat,String im,String season,String style,int version) {
        var spec=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,c,lat,im,season,style);
        return new V6PipelineEngine(spec.resolveIdentity(id,MODULES,version),MODULES);
    }

    static void require(boolean pass,String msg) { if (!pass) throw new AssertionError(msg); }

    public static void main(String[] args) {
        verifyCausalControls();
        var engine=world(-3788939384591287680L,"Do",45,"Im-A","f",DEEP,17);
        var fields=engine.fieldBusForBlock(0,0);
        var ranges=RegionalLandscape.from(fields).ranges();
        var a=ranges.axis(0,0);
        System.out.println("axis="+a+" fork="+ranges.junction(0,0));
        int dist=Math.abs(a.low()-a.divide());
        int distance=args.length==0 ? Math.min(1152,dist-250) : Math.min(Integer.parseInt(args[0]),dist-250);
        int direction=Integer.signum(a.low()-a.divide());
        int start=distance<dist-250 ? a.low()-distance*direction : a.divide()+250*direction;
        int missing=0, gaps=0, cliffs=0, uphill=0, changes=0;
        int min=100, max=0, previous=Integer.MAX_VALUE, samples=0;
        Set<Integer> wet=new HashSet<>();
        Set<Integer> reachable=new HashSet<>();
        Map<V6ColumnProfile.Plant,Integer> plants=new EnumMap<>(V6ColumnProfile.Plant.class);
        Map<Integer,V6ColumnProfile> prev=Map.of();
        int bank=0;
        long timer=System.nanoTime();
        for (int i=0;i<=distance;i++) {
            int s=start+i*direction;
            var axis=ranges.axis(0,s);
            int t=(int)Math.round(axis.centre());
            Set<Integer> next=new HashSet<>();
            Map<Integer,V6ColumnProfile> row=new HashMap<>();
            int level=Integer.MAX_VALUE;
            for (int n=t-14;n<=t+14;n++) {
                int x=ranges.x(s,n),z=ranges.z(s,n);
                var c=engine.projectColumn(x,z);
                samples++;
                row.put(n,c);
                if (c.plant()!=V6ColumnProfile.Plant.NONE) {
                    if (plants.putIfAbsent(c.plant(),0)==null)
                        System.out.println(c.plant()+" at "+x+","+z+" soil="+c.groundCover());
                    plants.merge(c.plant(),1,Integer::sum);
                    require(c.materialAt(c.topY(),fields,SurveyPalette.NAMES).equals(c.plant().name()),"lost plant");
                }
                for (int k=0;k<2;k++) {
                    var p=k==0 ? row.get(n-1) : prev.get(n);
                    if (p==null) continue;
                    if (Math.abs(p.bedrockTopY()-c.bedrockTopY())>5) cliffs++;
                    if (c.hasSurfaceWater()==p.hasSurfaceWater()) continue;
                    var water=c.hasSurfaceWater()?c:p;
                    var land=c.hasSurfaceWater()?p:c;
                    if (water.waterSurfaceY()>land.solidOrIceTopY() && bank++<4)
                        System.out.println("bank "+x+","+z+" stage="+water.waterSurfaceY()+" floor="+land.solidOrIceTopY());
                }
                if (!c.hasSurfaceWater() || !c.subsystemId().equals("MOUNTAIN_VALLEY")) continue;
                next.add(n);
                if (!c.situationId().endsWith("valley_tributary")) level=Math.min(level,c.waterSurfaceY());
            }
            // Separate side pools cannot bridge gaps. A witness must stay on face-connected,
            // level or descending water at every station, including laterally within a row.
            var entered=new HashSet<Integer>();
            for (int n:next) if (i==0 || reachable.contains(n)
                    && prev.get(n).waterSurfaceY()>=row.get(n).waterSurfaceY()) entered.add(n);
            var pending=new ArrayDeque<>(entered);
            while (!pending.isEmpty()) {
                int n=pending.removeFirst();
                for (int neighbor:new int[]{n-1,n+1}) if (next.contains(neighbor)
                        && row.get(n).waterSurfaceY()>=row.get(neighbor).waterSurfaceY()
                        && entered.add(neighbor)) pending.add(neighbor);
            }
            reachable=entered;
            require(!reachable.isEmpty(),"no downhill water path at "+s+" previous="+wet+" next="+next);
            if (level==Integer.MAX_VALUE && !next.isEmpty()) level=row.get(reachable.iterator().next()).waterSurfaceY();
            if (next.isEmpty() && missing++<4) System.out.println("dry at "+s+" "+t);
            if (i>0 && Collections.disjoint(wet,next) && gaps++<4) System.out.println("gap "+s+" "+wet+" "+next);
            if (level>previous && uphill++<4) System.out.println("uphill "+s+" "+previous+" -> "+level);
            if (level<previous) changes++;
            previous=level;
            wet=next;
            prev=row;
            min=Math.min(min,wet.size());
            max=Math.max(max,wet.size());
        }
        System.out.printf("sections=%d samples=%d dry=%d gaps=%d bank=%d cliffs=%d uphill=%d steps=%d width=%d..%d plants=%s ms=%d%n",
                distance+1,samples,missing,gaps,bank,cliffs,uphill,changes,min,max,plants,(System.nanoTime()-timer)/1000000);
        require(missing+gaps+bank+cliffs+uphill==0,"broken longitudinal contact");
        require(min>1 && max-min>3 && changes>0,"uniform reach");
        require(plants.containsKey(V6ColumnProfile.Plant.SHRUB)
                && plants.containsKey(V6ColumnProfile.Plant.GRASS)
                && plants.containsKey(V6ColumnProfile.Plant.FERN),"missing riparian strata");
        var ref=engine.projectColumn(3075,-726);
        engine.invalidateCaches();
        require(ref.equals(engine.projectColumn(3075,-726)),"cover changed after eviction");
        System.out.println("V6_RANGE_NETWORK_OK");
    }

    private static AlpineLakeTree.Stage lake(double k,double moisture,double summer,int donations) {
        var f=new AlpineCirqueBasin.Forcing(9,120,k,false,0.8,summer-10,10,moisture,3500);
        var bed=new AlpineLakeTree.Patch[8];
        for (int i=0;i<8;i++) bed[i]=new AlpineLakeTree.Patch(i,f,0,0);
        var catchment=new AlpineCirqueBasin.Budget(0,0,0,0,donations,0,0);
        return AlpineLakeTree.byEvidence(bed,8,0,catchment,false);
    }

    private static void verifyCausalControls() {
        var full=lake(-16,40,12,12);
        var loss=lake(-11,40,12,12);
        var drought=lake(-16,-12,12,12);
        var drained=lake(-11,40,12,1);
        require(full.spills() && full.waterY()==8 && full.waterVolume()==36,"sealed lake");
        require(loss.control()==AlpineLakeTree.Control.SEEPAGE && !loss.spills() && loss.waterY()<8
                && loss.waterVolume()>0 && loss.floodedArea()<8,"no seepage response");
        require(drought.control()==AlpineLakeTree.Control.EVAPORATION && !drought.spills()
                && drought.waterVolume()>0,"evaporation eliminated the lake");
        require(!drained.spills() && drained.waterVolume()==0,"leaky basin retained a full lake");
        var frozen=new AlpineSurface.Soil(AlpineSurface.Ground.LIKELY_PERMAFROST,-3,1,1.23,0.21,0);
        var cover=new AlpineSlopeTransfers.Cover(0,0,0,null,0,0,0,0,0,0,240,120,0.21,0,0);
        var silt=com.geolab.worldgen.geology.ScientificDepositType.ALLUVIAL_SILT;
        require(AlpineHabitat.groundIce(cover,frozen,silt,3,0.1)==2,"ice above active layer");
        require(AlpineHabitat.groundIce(cover,frozen,silt,2,0.1)==0,"ice replaces bedrock");
        require(AlpineRunoff.Supply.BROOK.merge(AlpineRunoff.Supply.BROOK)==AlpineRunoff.Supply.STREAM
                && AlpineRunoff.Supply.STREAM.merge(AlpineRunoff.Supply.DRY)==AlpineRunoff.Supply.STREAM,
                "confluence grade");
    }
}
