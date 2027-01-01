// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.carrier.V6ObservationSearch;
import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.spi.V6ColumnProfile;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import com.geolab.worldgen.v6.survey.SurveyPalette;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Locale;

import static com.geolab.worldgen.v6.modules.alpine.GlaciatedAlpineModule.*;

public final class V6HydrographyTest {
    private static final long MONSOON=4293595612900914243L, OCEAN=-3788939384591287680L;
    private static final String RANGE="DEEPLY_INCISED_RANGE", PLATEAU="ELEVATED_ALPINE_PLATEAU";
    private static final V6ModuleRegistry MODULES=new V6ModuleRegistry().register(new GlaciatedAlpineModule());

    private static V6PipelineEngine world(long seed,String climate,double latitude,String water,String season,String skeleton) {
        var draft=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",ID,climate,latitude,water,season,skeleton);
        return new V6PipelineEngine(draft.resolveIdentity(seed,MODULES,16),MODULES);
    }

    private static void check(boolean b,String why) { if (!b) throw new AssertionError(why); }

    private record Point(int x,int z) {
        Point[] neighbors() {
            return new Point[]{new Point(x-1,z),new Point(x+1,z),new Point(x,z-1),new Point(x,z+1)};
        }
    }

    private static void community(V6PipelineEngine e,String key,int x,int z,boolean wet) {
        int radius=32;
        var result=V6ObservationSearch.searchSituation(e,key,x+0.5,z+0.5,radius,
                new V6ObservationSearch.Bounds(x-radius,z-radius,x+radius,z+radius),()->false);
        var hit=result.match().orElseThrow(()->new AssertionError("Missing "+key));
        var c=e.projectColumn(hit.targetX(),hit.targetZ());
        check(c.situationId().endsWith("/"+key) && c.hasSurfaceWater()==wet, "Wrong surface for "+key);
        System.out.println("HYDRO_SITE "+key+" "+c.worldX()+" "+c.worldZ()+" "+c.topY());
    }

    // Use full columns. A dotted centreline or a disconnected ornamental pool cannot pass.
    private static void stream(V6PipelineEngine e) {
        var first=new Point(75,-695);
        var downstream=new Point(60,-625);
        var work=new ArrayDeque<Point>();
        var seen=new HashSet<Point>();
        work.add(first);
        seen.add(first);
        int moving=0, wide=0, deep=0, highest=0, maxSnow=0;
        while (!work.isEmpty()) {
            var p=work.remove();
            var v=e.projectColumn(p.x,p.z);
            check(v.hasFlowingWater(),"dry thalweg at "+p);
            if (v.flowLevel()>0) moving++;
            if (v.waterSurfaceY()-v.solidOrIceTopY()>1) deep++;
            int hi=v.waterSurfaceY(),lo=Integer.MAX_VALUE,side=0;
            for (var q:p.neighbors()) {
                var n=e.projectColumn(q.x,q.z);
                if (n.hasSurfaceWater()) {
                    hi=Math.max(hi,n.waterSurfaceY());
                    if (n.hasFlowingWater()) {
                        side++;
                        if (n.waterSurfaceY()<=v.waterSurfaceY() && seen.add(q)) work.add(q);
                    }
                } else {
                    lo=Math.min(lo,n.solidOrIceTopY());
                    maxSnow=Math.max(maxSnow,n.snowBlocks()*8+n.snowLayers());
                }
            }
            check(lo>=hi,"open bank "+p);
            highest=Math.max(highest,hi);
            if (side>=3) wide++;
            check(seen.size()<4096,"runaway connected search");
        }
        check(seen.contains(new Point(61,-641)) && seen.contains(downstream),"creek blocked by the gravel lip");
        var bank=e.projectColumn(61,-637);
        check(!bank.hasSurfaceWater() && bank.depositThicknessBlocks()>=3,"breached thick gravel bank");
        check(moving>10 && wide>20 && deep>0 && maxSnow<=8 && highest>e.projectColumn(downstream.x,downstream.z).topY(),
                "uniform or snow-walled trench "+moving+"/"+wide+"/"+maxSnow);
        var head=e.projectColumn(75,-695);
        e.invalidateCaches();
        check(head.equals(e.projectColumn(75,-695)),"channel depended on cache order");
        System.out.printf(Locale.ROOT,"CREEK_OK reachable=%d widened=%d moving=%d deep=%d snow_eighths=%d%n",
                seen.size(),wide,moving,deep,maxSnow);
    }

    private static void crest(V6PipelineEngine e) {
        int bare=0, high=0;
        for (int z=-848;z<=-784;z+=2) for (int x=288;x<=352;x+=2) {
            var c=e.projectColumn(x,z);
            if (!c.situationId().endsWith("knife_edged_arete") && !c.situationId().endsWith("_horn")) continue;
            check(c.groundCover()==V6ColumnProfile.Cover.NONE, "vegetated exposed ridge");
            bare++;
            high=Math.max(high,c.topY());
        }
        var v=e.projectColumn(335,-814);
        check(v.situationId().endsWith("knife_edged_arete") && v.groundCover()==V6ColumnProfile.Cover.NONE
                && bare>0 && high>2700,"wrong peak");
        var ablation=e.projectColumn(3552,-2720);
        check(ablation.situationId().endsWith("ablating_cirque") && ablation.iceThicknessBlocks()>0
                && AlpineIceLedger.account(e,ablation).changeMm()<0,"unsupplied firn");
        System.out.println("BARE_CREST_OK exposed="+bare+" crest_y="+v.topY()+" ablation_ice="+ablation.iceThicknessBlocks());
    }

    private static void balance(V6PipelineEngine e) {
        int sinks=0, crossed=0, recharge=0;
        for (int i=-5;i<5;i++) for (int j=-10;j<4;j++) {
            int x=i*128+64,z=j*128+64;
            var r=runoffAt(e.situationDomainForBlock(x,z),x,z);
            var n=r.local().node();
            check(Math.abs(r.error())<1e-6 && Math.abs(r.groundwaterError())<1e-6
                    && Math.abs(r.local().error())<1e-6 && Math.abs(r.sedimentError())<1e-6,"ledger imbalance");
            if (r.local().lakeRecharge()>0) recharge++;
            check(r.local().diffuseOverflow()<=r.local().lakeOverflow()+1e-8,"double spill");
            if (n.sink()) {
                sinks++;
                check(r.outgoing()==0 && r.groundwaterOut()==0,"storage exported into stream");
                check(Math.abs(r.retained()-r.aquiferStorage()-r.surfaceSupply())<1e-6,"lost sink water");
                check(!e.projectColumn(x,z).hasFlowingWater(),"terminal grid spring");
            } else {
                check(Math.abs(r.surfaceSupply()-r.outgoing())<1e-6,"added water from storage");
                if (Math.floorDiv(i,4)!=Math.floorDiv(n.nextX(),4) || Math.floorDiv(j,4)!=Math.floorDiv(n.nextZ(),4))
                    crossed++;
            }
        }
        check(sinks>0 && crossed>0 && recharge>0,"missing groundwater control");
        System.out.println("RECHARGE_OK sinks="+sinks+" cross_domain="+crossed+" lake_cells="+recharge);
    }

    private static void pondContact(V6PipelineEngine e) {
        int pool=0, creek=0, contacts=0;
        for (int x=607;x<=631;x++) for (int z=1241;z<=1265;z++) {
            var c=e.projectColumn(x,z);
            if (!c.hasSurfaceWater()) continue;
            if (c.situationId().endsWith("valley_pool")) pool++;
            if (c.hasFlowingWater()) creek++;
            int head=c.waterSurfaceY(), bank=Integer.MAX_VALUE;
            for (var q:new Point(x,z).neighbors()) {
                var side=e.projectColumn(q.x,q.z);
                if (side.hasSurfaceWater()) {
                    if (c.hasStandingWater() && side.hasFlowingWater()) contacts++;
                    head=Math.max(head,side.waterSurfaceY());
                } else bank=Math.min(bank,side.solidOrIceTopY());
            }
            check(head<=bank,"breached pond bank at "+x+","+z+" head="+head+" bank="+bank);
        }
        check(pool>0 && creek>0 && contacts>0,"lost pond inflow");
        System.out.println("POND_BANK_OK pool="+pool+" creek="+creek+" contacts="+contacts);
    }

    private static void oceanic() {
        var e=world(OCEAN,"Do",45,"Im-A","f",RANGE);
        pondContact(e);
        var head=e.projectColumn(-716,724);
        var alternate=e.projectColumn(-717,724);
        check(head.hasFlowingWater() && alternate.hasFlowingWater()
                && Math.min(head.flowLevel(),alternate.flowLevel())==0,"headwater has no native source");
        check(e.projectColumn(-348,302).groundCover()==V6ColumnProfile.Cover.MEADOW,"lost stable meadow");
        var c=e.projectColumn(668,-805);
        int y=c.groundwaterY();
        check(y!=V6ColumnProfile.NO_WATER && y<=c.bedrockTopY()-2 && !c.hasSurfaceWater(),"unconfined groundwater");
        var fields=e.fieldBusForBlock(668,-805);
        check(c.materialAt(y,fields,SurveyPalette.NAMES).equals("water")
                && !c.materialAt(y+1,fields,SurveyPalette.NAMES).equals("water")
                && !c.materialAt(y-1,fields,SurveyPalette.NAMES).equals("water"),"fracture layers");
        check(AlpineInterpretation.inspect(e,c,y).layer().contains("地下水"),"missing water readout");
        community(e,"underflow",668,-805,false);
        community(e,"spring",-726,-588,true);
        community(e,"valley_pool",-602,-838,true);
        var b=basinAt(e.situationDomainForBlock(2116,3893),2116,3893).orElseThrow();
        check(b.report().belowSill() && !b.surfaceOutlet() && b.report().annualOverflowM3()==0,"leaking low stage");
        int wet=0,volume=0,silt=0;
        for (int dz=-82;dz<=82;dz++) for (int dx=-82;dx<=82;dx++) {
            int x=2116+dx,z=3893+dz;
            if (!b.footprintAt(x,z)) continue;
            var v=e.projectColumn(x,z);
            silt+=b.siltAt(x,z);
            check(b.wetAt(x,z)==v.hasStandingWater(),"mismatched shoreline");
            if (b.wetAt(x,z)) {
                check(v.waterSurfaceY()==b.report().waterY(),"sloping still water");
                volume+=v.waterSurfaceY()-v.solidOrIceTopY();
                wet++;
            }
        }
        check(wet==b.report().wetAreaM2() && volume==b.report().waterM3()
                && silt==b.report().retainedSiltM3(),"lost lake material");
        System.out.println("SUBSILL_OK wet="+wet+" retained_silt="+silt+" volume="+volume);
    }

    private static void snowFootprint() {
        int step=AlpineSlopeTransfers.STEP;
        double integral=0;
        for (int i=-step;i<step;i++) for (int j=-step;j<step;j++) {
            double u=Math.floorMod(i,step)/(double)step, v=Math.floorMod(j,step)/(double)step;
            double sum=0;
            for (int a=0;a<=1;a++) for (int b=0;b<=1;b++)
                sum+=AlpineSlopeTransfers.weight(a,b,u,v);
            check(Math.abs(sum-1)<1e-12,"uniform cover changed");
            integral+=AlpineSlopeTransfers.weight(i<0?1:0,j<0?1:0,u,v);
        }
        check(Math.abs(integral-step*step)<1e-8,"snow volume changed by interpolation");
        check(AlpineSlopeTransfers.weight(0,0,0.85,0.85)==0,"square snow patch");
        System.out.printf(Locale.ROOT,"SNOW_FOOTPRINT_OK area=%.2f%n",integral);
    }

    public static void main(String[] args) {
        snowFootprint();
        var e=world(MONSOON,"C",28,"Im-A","w",PLATEAU);
        stream(e);
        var inflow=e.projectColumn(49,-1151);
        check(inflow.hasFlowingWater() && inflow.waterSurfaceY()==e.projectColumn(49,-1152).waterSurfaceY()
                && e.projectColumn(49,-1152).hasStandingWater(),"disconnected pond backwater");
        var side=e.projectColumn(48,-1151);
        check(!side.hasSurfaceWater() || side.waterSurfaceY()<=inflow.waterSurfaceY(),"stranded side channel");
        crest(e);
        balance(e);
        community(e,"mountain_stream",69,-670,true);
        community(e,"step_pool",-40,-1869,true);
        community(e,"seep",-27,-1884,false);
        community(e,"lake_outlet",293,-641,true);
        oceanic();
        community(world(73,"Dc",43,"Im-C","w",RANGE),"moraine_lake",-592,809,true);
        community(world(73,"B",29,"Im-D_E","w","FAULT_BLOCK_ESCARPMENT"),"ephemeral_bed",-472,-163,false);
        System.out.println("V6_HYDROGRAPHY_OK");
    }
}
