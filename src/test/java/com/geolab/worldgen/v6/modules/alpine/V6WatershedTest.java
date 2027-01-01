// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.prebatch.RegionalLandscape;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import java.util.ArrayDeque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.Locale;
import static com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.*;

public final class V6WatershedTest {
    private static final long OCEANIC = -3788939384591287680L;
    private static final V6ModuleRegistry MODULES = new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    private static V6PipelineEngine world(long seed, int format) {
        boolean sea=seed==OCEANIC;
        var draft=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",ID,sea?"Do":"Dc",sea?45:43,sea?"Im-A":"Im-C",
                sea?"f":"w","DEEPLY_INCISED_RANGE");
        return new V6PipelineEngine(draft.resolveIdentity(seed,MODULES,format),MODULES);
    }
    private static void check(boolean b,String reason) { if(!b) throw new AssertionError(reason); }
    private static void close(double error) { check(Math.abs(error)<1e-6,"ledger residual "+error); }

    public static void main(String[] args) {
        var old=world(OCEANIC,14);
        var e=world(OCEANIC,15);
        int x=1576,z=4360;
        check(old.projectColumn(x-1,z).topY()-old.projectColumn(x,z).topY()==9,"wrong ice control");
        check(e.projectColumn(x-1,z).topY()>=e.projectColumn(x,z).topY()
                && e.projectColumn(x,z).topY()>=e.projectColumn(x+1,z).topY(),"lithology cut the ice");
        check(!old.projectColumn(2116,3893).hasSurfaceWater(),"missing original dry floor");
        var low=basinAt(e.situationDomainForBlock(2116,3893),2116,3893).orElseThrow();
        var r=low.report();
        check(r.belowSill() && r.annualOverflowM3()==0 && r.wetAreaM2()<r.footprintM2()
                && r.stage().flux().net()>=0,"stage selection");
        int volume=0,water=0;
        for (int i=-82;i<=82;i++) for(int j=-82;j<=82;j++) {
            int px=2116+i, pz=3893+j;
            if(!low.footprintAt(px,pz))continue;
            var c=e.projectColumn(px,pz);
            check(low.wetAt(px,pz)==c.hasStandingWater(),"wet mask disagrees");
            if(c.hasStandingWater()) {
                check(c.waterSurfaceY()==r.waterY(),"uneven lake");
                volume+=c.waterSurfaceY()-c.solidOrIceTopY();
                water++;
            }
        }
        check(water==r.wetAreaM2() && volume==r.waterM3(),"lake volume error");
        System.out.println("STAGE_OK area="+water+" capacity_area="+r.footprintM2()+" volume="+volume+" water_y="+r.waterY());
        for (int[] pt:new int[][]{{2344,4088},{361,946},{604,1146},{746,2738},{2116,3893},{288,1390},{2504,4152}}) {
            var c=e.projectColumn(pt[0],pt[1]);
            check(!c.situationId().endsWith("unresolved_basin"),"unresolved generated feature");
            var read=AlpineInterpretation.inspect(e,c,c.topY());
            check(!(read.host()+read.detail()).matches(".*(未决|待判|未定|候选|潜在泄水).*"),"provisional name");
            System.out.printf("SITE %d %d %s %d%n",pt[0],pt[1],c.situationId(),c.topY());
        }
        check(e.projectColumn(2344,4088).situationId().endsWith("cirque_slope"),"unfounded lake");
        check(basinAt(e.situationDomainForBlock(604,1146),604,1146).orElseThrow().report().footprintM2()>4096,"size cutoff");
        locate(e,"braided_channel",-92,48,80);
        locate(e,"gravel_bar",-92,52,80);
        inspectConfluence(e);
        locate(e,"spring",64,-832,80);
        locate(e,"mountain_stream",700,-960,96);
        locate(e,"valley_pool",-576,-840,80);
        locate(world(73,15),"moraine_lake",64,456,128);
        int active=0;
        for(int[] p:new int[][]{{-745,349},{-518,466},{547,1580},{552,1941},{2422,4122},{2535,3795}}) {
            var b=basinAt(e.situationDomainForBlock(p[0],p[1]),p[0],p[1]).orElseThrow();
            for(var step:b.report().outlet()) {
                if(!b.outflowAt(step.x(),step.z()))continue;
                var c=e.projectColumn(step.x(),step.z());
                check(c.hasFlowingWater() && b.report().annualOverflowM3()>0,"survey line became water");
                active++;
            }
        }
        System.out.println("SPILL_OUTLETS cells="+active);
        check(active>0,"no active overflow");
        inspectNetwork(e);
        var types=new EnumMap<V6ColumnProfile.Cover,Integer>(V6ColumnProfile.Cover.class);
        var positions=new EnumMap<V6ColumnProfile.Cover,String>(V6ColumnProfile.Cover.class);
        for(int j=-900;j<900;j+=16)for(int i=-900;i<900;i+=16) {
            var c=e.projectColumn(i,j);
            var skin=c.groundCover();
            if(skin!=V6ColumnProfile.Cover.NONE) {
                check(c.iceThicknessBlocks()==0 && !c.hasSurfaceWater() && c.depositThicknessBlocks()>0
                        && !c.depositType().gravityFalling(),"soil on unstable ground");
                types.merge(skin,1,Integer::sum);
                positions.putIfAbsent(skin,i+","+j);
            }
        }
        System.out.println("SOILS "+types+" "+positions);
        check(types.size()>=3,"no ecological contrast");
        System.out.println("V6_WATERSHED_OK");
    }

    private static void locate(V6PipelineEngine e,String key,int x,int z,int radius) {
        var hit=V6ObservationSearch.searchSituation(e,key,x+0.5,z+0.5,radius,
                new V6ObservationSearch.Bounds(x-radius,z-radius,x+radius,z+radius),()->false)
                .match().orElseThrow(()->new AssertionError("missing "+key));
        var c=e.projectColumn(hit.targetX(),hit.targetZ());
        check(c.situationId().endsWith("/"+key) && (key.equals("gravel_bar")?!c.hasSurfaceWater():c.hasSurfaceWater()),key);
        System.out.printf("WATER_POINT %s %d %d y=%d%n",key,c.worldX(),c.worldZ(),c.topY());
    }

    // The two arms in the oceanic survey used to stop at the same right-angled corner.
    // Walk only adjacent water columns, never crossing dry bars or climbing a step.
    private static void inspectConfluence(V6PipelineEngine e) {
        record Point(int x, int z) {}
        var junction = new Point(-89, 83);
        var outlet = new Point(-101, 61);
        var west = new Point(-92, 55);
        var east = new Point(-85, 55);
        var north = new Point(-91, 30);
        for (var source : new Point[]{north, new Point(-24, 84), junction}) {
            var seen = new HashSet<Point>();
            var queue = new ArrayDeque<Point>();
            queue.add(source);
            seen.add(source);
            while (!queue.isEmpty()) {
                var p = queue.remove();
                var c = e.projectColumn(p.x, p.z);
                check(c.hasFlowingWater(), "dry reach " + p);
                for (var next : new Point[]{new Point(p.x+1,p.z), new Point(p.x-1,p.z),
                        new Point(p.x,p.z+1), new Point(p.x,p.z-1)}) {
                    if (next.x < -108 || next.x > -18 || next.z < 25 || next.z > 95 || seen.contains(next)) continue;
                    var n = e.projectColumn(next.x, next.z);
                    if (n.hasFlowingWater() && n.waterSurfaceY() <= c.waterSurfaceY()) {
                        seen.add(next);
                        queue.add(next);
                    }
                }
            }
            check(seen.contains(junction) && seen.contains(outlet), "disconnected junction " + source);
            if (source.equals(north)) check(seen.contains(west) && seen.contains(east), "missing braid");
        }
        check(e.projectColumn(outlet.x, outlet.z).waterSurfaceY()
                < e.projectColumn(junction.x, junction.z).waterSurfaceY(), "no lower receiver");
        check(!e.projectColumn(-89, 52).hasSurfaceWater(), "submerged central bar");
        int narrow = 0, wide = 0;
        for (int i = -105; i <= -75; i++) {
            if (e.projectColumn(i, 30).hasFlowingWater()) narrow++;
            if (e.projectColumn(i, 84).hasFlowingWater()) wide++;
        }
        check(narrow > 0 && wide >= 2*narrow, "constant-width trench");
        System.out.println("CONFLUENCE_OK inlet_span=" + narrow + " junction_span=" + wide);
    }

    private static void inspectNetwork(V6PipelineEngine e) {
        var net=RegionalLandscape.from(e.fieldBusForBlock(0,0)).network();
        int edges=0, crossings=0, sinks=0;
        var ids=new HashSet<Long>();
        for(int i=-8;i<=8;i++)for(int j=-8;j<=8;j++) {
            var n=net.node(i,j);
            int x=n.worldX(),z=n.worldZ();
            var q=runoffAt(e.situationDomainForBlock(x,z),x,z);
            close(q.local().error());
            close(q.error());
            close(q.sedimentError());
            check(ids.add(n.id()),"duplicate source");
            if(n.sink()){
                sinks++;
                check(q.outgoing()==0 && q.groundwaterOut()==0,"internal sink exported");
            } else {
                var downstream=net.node(n.nextX(),n.nextZ());
                check(downstream.elevationM()<n.elevationM(),"uphill routing");
                if(Math.floorDiv(x,512)!=Math.floorDiv(downstream.worldX(),512)
                        || Math.floorDiv(z,512)!=Math.floorDiv(downstream.worldZ(),512)) crossings++;
                edges++;
            }
        }
        check(crossings>0 && sinks>0,"no cross-domain or endorheic control");
        System.out.printf(Locale.ROOT,"WATERSHED_BUDGET cells=%d edges=%d crossings=%d sinks=%d%n",ids.size(),edges,crossings,sinks);
    }
}
