// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.v6.core.*;
import com.geolab.worldgen.v6.mainbatch.V6FluvialGate;
import com.geolab.worldgen.v6.prebatch.*;
import com.geolab.worldgen.v6.spi.*;
import com.geolab.worldgen.v6.survey.SurveyPalette;
import java.util.*;

public final class V6CatchmentJudgmentTest {
    private static final V6ModuleRegistry MODULES=new V6ModuleRegistry().register(new GlaciatedAlpineModule());
    private static final long SEED=-5468045178781649767L;
    private static void check(boolean value,String why) {
        if (!value) throw new AssertionError(why);
    }

    private static void realisedContacts() {
        // Two different inlet slopes previously gained one block just before joining.
        long[] seed={SEED,SEED,3,121};
        int[] x={801,1912,2968,-5749},z={-1239,-1874,3877,10609};
        for (int i=0;i<seed.length;i++) {
            var e=world(seed[i],"Do","Im-A");
            var frame=RegionalLandscape.from(e.fieldBusForBlock(x[i],z[i])).relief();
            var j=frame.at(x[i],z[i]).inlet();
            int d=(int)Math.ceil(j.width()+j.mouth().widthM());
            int s=(int)Math.round(j.station(d));
            int t=(int)Math.round(j.mouth().centre())+d*j.side();
            var donor=e.projectColumn(frame.x(s,t),frame.z(s,t));
            check(donor.hasFlowingWater(),"missing inlet at "+s+","+t);
            check(V6FluvialGate.junction(e::projectColumn,frame,j)==null,"disconnected mouth "+seed[i]);
            e.projectChunkColumns(Math.floorDiv(x[i],16),Math.floorDiv(z[i],16));
        }
    }

    private static void riverAndIce() {
        var engine=world(SEED,"Do","Im-A");
        var frame=RegionalLandscape.from(engine.fieldBusForBlock(0,0)).relief();
        var fold=frame.foldAt(0,0);
        var first=frame.inlet(fold,801);
        var last=frame.inlet(fold,4968);
        for (var j:List.of(first,last)) {
            int from=j==first?2474:1630;
            int to=j==first?2442:1608;
            int s=(int)Math.round(j.station(from)),t=(int)Math.round(j.mouth().centre()+j.side()*from);
            var upper=engine.projectColumn(frame.x(s,t),frame.z(s,t));
            int u=(int)Math.round(j.station(to)),v=(int)Math.round(j.mouth().centre()+j.side()*to);
            var lower=engine.projectColumn(frame.x(u,v),frame.z(u,v));
            check(V6FluvialGate.reaches(engine::projectColumn,upper,lower,(int)Math.ceil(j.width())),
                    "unsupported ice isolated the upper meltwater reach");
        }
        var head=frame.inlet(fold,1912);
        int ice=0,iceRows=0;
        int span=(int)Math.ceil(head.width())+2;
        for (int i=0;i<80;i++) {
            double r=Math.ceil(head.reach())-i;
            int s=(int)Math.round(head.station(r)),t=(int)Math.round(head.mouth().centre()+head.side()*r);
            int before=ice;
            boolean wet=false;
            for (int n=-span;n<=span;n++) {
                var c=engine.projectColumn(frame.x(s+n,t),frame.z(s+n,t));
                if (c.hasSurfaceWater()) wet=true;
                if (c.iceThicknessBlocks()>c.subglacialCavityBlocks()) ice++;
            }
            if (!wet && ice>before) iceRows++;
        }
        System.out.printf("headwall ice columns=%d sections=%d%n",ice,iceRows);
        check(iceRows>0,"headwater flanks lost their ice");
    }

    private static void otherWaterPhases() {
        var warm=world(73,"Do","Im-A");
        int x=-676,z=-860;
        var c=warm.projectColumn(x,z);
        var fields=warm.fieldBusForBlock(x,z);
        int y=c.groundwaterY();
        check(!c.hasSurfaceWater() && y!=V6ColumnProfile.NO_WATER && y<=c.bedrockTopY()-2,
                "unconfined fracture water");
        check("water".equals(c.materialAt(y,fields,SurveyPalette.NAMES))
                && !"water".equals(c.materialAt(y+1,fields,SurveyPalette.NAMES))
                && !"water".equals(c.materialAt(y-1,fields,SurveyPalette.NAMES)),"incorrect fracture section");
        for (int d=0;d<4;d++) {
            var wall=warm.projectColumn(x+(d<2?1-2*d:0),z+(d>=2?5-2*d:0));
            check(wall.bedrockTopY()>y,"fracture water exposed to a cliff");
        }
        var polar=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,
                "F",71,"Im-B","f","FAULT_BLOCK_ESCARPMENT");
        var cold=new V6PipelineEngine(polar.resolveIdentity(73,MODULES,18),MODULES);
        x=-370;
        z=-1719;
        var ice=cold.projectColumn(x,z);
        var basin=GlaciatedAlpineModule.basinAt(cold.situationDomainForBlock(x,z),x,z).orElseThrow();
        check(ice.surfaceWaterKind()==V6ColumnProfile.SurfaceWaterKind.ICE_COVERED
                && basin.report().iceCovered() && basin.wetAt(x,z) && !basin.surfaceOutlet()
                && ice.materialAt(ice.waterSurfaceY(),cold.fieldBusForBlock(x,z),SurveyPalette.NAMES).equals("ice"),
                "cold closed lake lost its ice or acquired a surface outlet");
        System.out.printf("fracture_y=%d ice_covered_area=%d volume=%d%n",y,
                basin.report().wetAreaM2(),basin.report().waterM3());
    }

    private static void sourceBanks() {
        var draft=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,
                "Dc",43,"Im-C","w","FAULT_BLOCK_ESCARPMENT");
        var engine=new V6PipelineEngine(draft.resolveIdentity(53184,MODULES,18),MODULES);
        int active=0,dry=0;
        var frame=RegionalLandscape.from(engine.fieldBusForBlock(90,-143)).relief();
        var fold=frame.foldAt(90,-143);
        var axis=frame.axis(fold,frame.station(90,-143));
        int step=Integer.signum(axis.low()-axis.divide());
        int first=-1;
        for (int distance=0;distance<Math.min(axis.profile().span(axis.s()),1024);distance++) {
            int s=axis.divide()+distance*step;
            int centre=(int)Math.round(frame.centre(fold,s));
            for (int offset=-10;offset<=10;offset++) {
            int x=frame.x(s,centre+offset),z=frame.z(s,centre+offset);
                var c=engine.projectColumn(x,z);
                if (!c.hasFlowingWater()) {
                    if (c.situationId().endsWith("ephemeral_bed")) dry++;
                    continue;
                }
                if (first<0) first=distance;
                active++;
                for (int d=0;d<4;d++) {
                    var n=engine.projectColumn(x+(d<2?1-2*d:0),z+(d>=2?5-2*d:0));
                    check(n.hasSurfaceWater() || n.solidOrIceTopY()>=c.waterSurfaceY(),"uncontained source at "+x+","+z);
                }
            }
        }
        System.out.println("first exposed section at "+first+" metres below divide");
        System.out.printf("source=53184 flowing=%d dry=%d%n",active,dry);
        check(active>0 && dry>0,"same-bed wet and dry controls missing");
    }
    private static V6PipelineEngine world(long seed,String belt,String moisture) {
        var draft=new V6ClimateDraftSpec("DESIGNATED_SYSTEM",GlaciatedAlpineModule.ID,belt,
                belt.equals("Do")?45:43,moisture,"f","DEEPLY_INCISED_RANGE");
        return new V6PipelineEngine(draft.resolveIdentity(seed,MODULES,18),MODULES);
    }
    private static void structure() {
        var spans=new HashSet<Integer>();
        var reaches=new HashSet<Integer>();
        int missing=0,left=0,right=0;
        for (long seed:new long[]{SEED,73,51338,50001,3,121,300,202612}) {
            var e=world(seed,"Do","Im-A");
            var r=RegionalLandscape.from(e.fieldBusForBlock(0,0)).relief();
            var fold=r.foldAt(0,0);
            var a=r.axis(fold,0);
            spans.add(Math.abs(a.low()-a.divide()));
            int step=Integer.signum(a.low()-a.divide());
            double prior=Double.POSITIVE_INFINITY;
            for (int s=a.divide();s!=a.low();s+=step) {
                var p=r.axis(fold,s);
                check(p.elevationM()<=prior,"uphill receiver "+seed+"/"+s);
                prior=p.elevationM();
            }
            for (int s=-6000;s<6000;s=r.saddle(fold,s).right()) {
                var j=r.inlet(fold,s);
                if (j==null) { missing++; continue; }
                if (j.side()<0) left++; else right++;
                reaches.add((int)j.reach());
                check(j.station(0)==j.mouth().s() && j.climb(0)==0 && j.rise()>0,"unanchored tributary");
            }
        }
        check(spans.size()>4 && reaches.size()>10 && left>0 && right>0 && missing>0,"regular valley layout");
        System.out.printf("divide spans=%s tributaries=%d/%d absent=%d lengths=%d%n",spans,left,right,missing,reaches.size());
    }

    private static AlpineLakeTree.Stage level(int[] heights,int porousFrom,int contributing) {
        var patches=new AlpineLakeTree.Patch[heights.length];
        for (int i=0;i<heights.length;i++) {
            var f=new AlpineCirqueBasin.Forcing(2,110,heights[i]>=porousFrom ? -11.1 : -16,
                    heights[i]>=porousFrom,1.2,6,8,12,4200);
            patches[i]=new AlpineLakeTree.Patch(heights[i],f,0,0);
        }
        return AlpineLakeTree.fromShorelines(patches,8,0,new AlpineCirqueBasin.Budget(0,0,0,0,contributing,0,0),false);
    }

    private static void lakes() {
        int[] bed={0,0,1,1,3,3,3,3,6,6,6,6,6,6,6,6,6};
        var full=level(bed,9,22);
        var shallow=level(bed,3,22);
        var deep=level(bed,6,22);
        var dry=level(bed,0,0);
        check(full.spills() && full.waterY()==8,"sealed sill missed");
        check(shallow.waterY()==3 && deep.waterY()==6 && !deep.spills() && !shallow.spills(),
                "leaking shelf ignored");
        check(shallow.waterVolume()==10 && deep.floodedArea()==8,"water outside the measured floor");
        check(dry.waterVolume()==0 && !dry.spills(),"unsupported permanent water");
        var sealed=new AlpineCirqueBasin.Forcing(2,110,-16,false,1.2,6,8,12,4200);
        var fracture=new AlpineCirqueBasin.Forcing(2,110,-11,true,1.2,6,8,12,4200);
        var isolated=new AlpineLakeTree.Patch[] {
                new AlpineLakeTree.Patch(0,sealed,0,0), new AlpineLakeTree.Patch(1,sealed,0,0,4),
                new AlpineLakeTree.Patch(4,sealed,0,0), new AlpineLakeTree.Patch(2,fracture,0,0)
        };
        var low=AlpineLakeTree.fromShorelines(isolated,6,0,AlpineCirqueBasin.Budget.EMPTY,false);
        check(low.waterY()==2 && low.floodedArea()==1 && low.waterVolume()==2,
                "water crossed a dry saddle");
        isolated[3]=new AlpineLakeTree.Patch(2,sealed,0,0);
        var connected=AlpineLakeTree.fromShorelines(isolated,6,0,AlpineCirqueBasin.Budget.EMPTY,false);
        check(connected.waterY()==6 && connected.waterVolume()==17 && connected.floodedArea()==4,
                "submerged saddle lost the second hollow");
    }

    private static V6ColumnProfile column(V6ColumnProfile ref,int dx,int bed,int deposit,int water,AlpineSituation site) {
        return new V6ColumnProfile(ref.worldX()+dx,ref.worldZ(),ref.moduleId(),site.subsystemId(),
                site.situationId(),bed,ref.basalBedrock(),ref.surfaceBedrock(),
                deposit==0?null:ScientificDepositType.ALLUVIAL_SILT,deposit,null,0,
                V6ColumnProfile.IcePhase.NONE,0,0,water,0,0,ref.provenance(),0.05,ref.geothermalFluxMwM2(),
                water==V6ColumnProfile.NO_WATER ? V6ColumnProfile.SurfaceWaterKind.NONE
                        : V6ColumnProfile.SurfaceWaterKind.FLOWING);
    }

    private static void omittedContact() {
        var engine=world(SEED,"Do","Im-A");
        var ref=engine.projectColumn(-256,1222);
        var frame=RegionalLandscape.from(engine.fieldBusForBlock(-256,1222)).relief();
        var start=column(ref,0,950,0,951,AlpineSituation.MOUNTAIN_STREAM);
        var artificial=column(ref,1,950,2,V6ColumnProfile.NO_WATER,AlpineSituation.FLOOD_PLAIN);
        var lower=column(ref,2,949,0,950,AlpineSituation.RANGE_RIVER);
        var rock=column(ref,1,952,0,V6ColumnProfile.NO_WATER,AlpineSituation.VALLEY_ROCK);
        var failure=V6FluvialGate.inspect(start,(x,z)->x==ref.worldX()+1 ? artificial :
                x==ref.worldX()+2 ? lower : rock,frame);
        check(failure!=null && failure.ruleCode().equals("MC-06-BLOCKED-RECEIVER"),"unreported dam passed MC");
        check(V6FluvialGate.inspect(start,(x,z)->x==ref.worldX()+2 ? lower : rock,frame)==null,"natural sill rejected");
        var cliff=column(ref,0,950,0,V6ColumnProfile.NO_WATER,AlpineSituation.FLOOD_PLAIN);
        check(V6FluvialGate.inspect(cliff,(x,z)->rock,frame)!=null,"bedrock labelled floodplain");
        var flat=column(ref,1,949,0,951,AlpineSituation.MOUNTAIN_STREAM);
        var high=column(ref,1,951,0,952,AlpineSituation.MOUNTAIN_STREAM);
        check(V6FluvialGate.reaches((x,z)->x==flat.worldX()?flat:lower,start,lower,0),
                "a flat approach to a lower receiver must connect");
        check(!V6FluvialGate.reaches((x,z)->x==high.worldX()?high:lower,start,lower,0),
                "an uphill step cannot supply the downstream bed");
        check(!V6FluvialGate.reaches((x,z)->x==rock.worldX()?rock:lower,start,lower,0),
                "dry barrier counted as water");
    }

    public static void main(String[] args) {
        structure();
        lakes();
        omittedContact();
        realisedContacts();
        riverAndIce();
        otherWaterPhases();
        sourceBanks();
        System.out.println("V6_CATCHMENT_JUDGMENT_OK");
    }
}
