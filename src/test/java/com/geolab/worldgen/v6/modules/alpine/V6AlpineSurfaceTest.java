// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.modules.alpine;

import com.geolab.worldgen.v6.core.V6ClimateDraftSpec;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.core.V6WorldIdentity;
import com.geolab.worldgen.v6.prebatch.V6GeophysicalFieldSampler;
import com.geolab.worldgen.v6.spi.V6ModuleRegistry;
import com.geolab.worldgen.v6.carrier.V6CommandDiagnostics;
import java.util.Locale;

public final class V6AlpineSurfaceTest {
    private static final long POLAR = -164967214050149781L;
    private static final String PLATEAU = "ELEVATED_ALPINE_PLATEAU";
    private static final String RANGE = "DEEPLY_INCISED_RANGE";
    private static final GlaciatedAlpineModule MODULE = new GlaciatedAlpineModule();
    private static final V6ModuleRegistry REGISTRY = new V6ModuleRegistry().register(MODULE);

    private static V6WorldIdentity climate(int format, long seed, String belt, double latitude,
                                          String moisture, String season, String style) {
        return new V6ClimateDraftSpec("DESIGNATED_SYSTEM", MODULE.moduleId(),belt,latitude,moisture,season,style)
                .resolveIdentity(seed, REGISTRY, format);
    }

    private static V6PipelineEngine polar(int format) {
        return new V6PipelineEngine(climate(format,POLAR,"F",70,"Im-B","f",PLATEAU),REGISTRY);
    }

    private static V6GeophysicalFieldSampler fields(String season) {
        var id = climate(V6WorldIdentity.FORMAT_VERSION,73,"Dc",42.5,"Im-B",season,RANGE);
        return new V6GeophysicalFieldSampler(id, MODULE.designatedEnvelopeFor("Dc","Im-B",RANGE),0);
    }

    public static void main(String[] args) {
        climateControls();
        transport();
        verifyRockfalls();
        polarContacts();
        waterAndIce();
        System.out.println("V6_ALPINE_SURFACE_OK");
    }

    private static void climateControls() {
        var winter = AlpineSurface.season(fields("s").climateAt(0,0),2800,0,0,0,0);
        var summer = AlpineSurface.season(fields("w").climateAt(0,0),2800,0,0,0,0);
        close(winter.snow()+winter.rain(), summer.snow()+summer.rain(), "annual precipitation");
        check(winter.winterSnow() > summer.winterSnow(), "rain season must change the snow reserve");
        check(AlpineSurface.radiation(50,6,0,-0.5,0) > AlpineSurface.radiation(50,6,0,0.5,0), "north aspect");
        check(AlpineSurface.radiation(-50,12,0,-0.5,0) < AlpineSurface.radiation(-50,12,0,0.5,0), "south aspect");
        check(AlpineSurface.radiation(0,6,0,0.5,0) > AlpineSurface.radiation(0,12,0,0.5,0), "equatorial reversal");
        check(AlpineSurface.radiation(60,4,0,0,4) < AlpineSurface.radiation(60,4,0,0,0), "terrain shadow");
        var cold = AlpineSurface.basal(-14,155,45);
        var warm = AlpineSurface.basal(-0.2,155,45);
        check(!cold.temperate() && cold.meltLimitMm() == 0 && warm.temperate() && warm.meltLimitMm() > 0,
                "heat without pressure and cold content");
        check(warm.pressureMeltingC() < 0 && warm.meltLimitMm() <= AlpineBasalMelt.geothermalIceMmPerYear(155),
                "bed melt budget");
        check(AlpineSurface.debrisMeltFactor(0.02) > 1 && AlpineSurface.debrisMeltFactor(0.55) < 1,
                "debris thermal contrast");
        check(AlpineMicroforms.brokenIceSupport(0.6,1,0.75,22) > 0.9
                && AlpineMicroforms.brokenIceSupport(0.6,1,0.75,3) == 0
                && AlpineMicroforms.brokenIceSupport(0,1,0.75,22) == 0, "unsupported icefall");
        check(AlpineMicroforms.inheritedMoraine(0.82, 0.0, 0.0, 0.75, 0, 0.92) > 0
                && AlpineMicroforms.inheritedMoraine(0.82, 0.0, 0.0, 0.75, 1, 0.92) == 0
                && AlpineMicroforms.inheritedMoraine(0.82, 0.0, 0.0, 0.0, 0, 0.92) == 0, "moraine inventory");
        var coldDry = new AlpineSurface.Season(20,0,15,0,0,0,0.2,-12,0,0);
        var coldGround = AlpineSurface.soil(coldDry,10,-14,0.8);
        check(coldGround.ground() == AlpineSurface.Ground.LIKELY_PERMAFROST
                && coldGround.iceFraction() == 0 && coldGround.cracking() == 0, "dry frozen rock");
        check(Double.isNaN(AlpineSurface.soil(AlpineSurface.season(fields("w").climateAt(0,0),200,0,0,0,0),
                0,-14,0.5).thawDepth()), "active layer outside permafrost");
    }

    private static void transport() {
        var graph = new AlpineSlopeTransfers(fields("w"));
        var reversed = new AlpineSlopeTransfers(fields("w"));
        var opposite = new AlpineSlopeTransfers(fields("w"), -1);
        double source = 0, deposited = 0, wind = 0, slide = 0, lost = 0;
        int donors = 0, switched = 0, routes = 0;
        double windFromHalo = 0, slidesFromHalo = 0, windReceived = 0, slidesReceived = 0;
        for (int j=-10; j<=10; j++) for (int i=-10; i<=10; i++) {
            var c = graph.cell(i,j);
            var s = c.source();
            close(s.season().snow()+c.windInput()+c.slideInput(),
                    c.water().accounted()+s.windSnow()+s.slideSnow(),"snow budget");
            var other = opposite.cell(i,j);
            close(s.season().snow(),other.source().season().snow(),"reversing wind changed snowfall");
            close(other.source().season().snow()+other.windInput()+other.slideInput(),
                    other.water().accounted()+other.source().windSnow()+other.source().slideSnow(),"reverse budget");
            if (s.windSnow()>0 && other.source().windSnow()>0) {
                check(s.windI()+other.source().windI()==2*i && s.windJ()+other.source().windJ()==2*j,
                        "recipient did not reverse");
                check(graph.cell(s.windI(),s.windJ()).windInput()>=s.windSnow(), "wind not received");
                if (Math.abs(c.windInput()-other.windInput())>1) switched++;
            }
            windReceived += c.windInput();
            slidesReceived += c.slideInput();
            lost += c.water().sublimation();
            check(c.water().melt() >= 0 && c.water().residual() >= 0, "negative storage");
            wind += s.windSnow();
            slide += s.slideSnow();
            if (s.slideSnow() > 0 || s.rockDepth() > 0) {
                var end = graph.receiver(s);
                check(end.elevation() < s.elevation(),"uphill transfer");
                var route = graph.route(s);
                if (route.size() >= 4) routes++;
                check(route.getLast().equals(end), "unstable destination");
                for (int k = 1; k < route.size(); k++)
                    check(route.get(k-1).elevation() > route.get(k).elevation(),"uphill intermediate step");
                var sink = graph.cell(end.i(),end.j());
                check(sink.rockInput() >= s.rockDepth(), "lost rock");
                double distributed = 0;
                for (int u=-1;u<=1;u++) for (int v=-1;v<=1;v++) {
                    int x=end.i()+u, z=end.j()+v;
                    double share = graph.fanShare(end,x,z);
                    check(share>=0 && share<=1, "invalid avalanche share");
                    if (share>0 && s.slideSnow()>0) {
                        var receiving=graph.cell(x,z);
                        check(receiving.slideInput()>=s.slideSnow()*share, "missing fan material");
                        check(receiving.source().elevation()<s.elevation(), "fan climbed above source");
                    }
                    distributed += share;
                }
                close(distributed,1,"slide fan does not conserve mass");
                donors++;
            }
            deposited += c.rockInput();
        }
        int extent = 10 + graph.snowRadius();
        for (int j=extent; j>=-extent; j--) for (int i=extent; i>=-extent; i--) {
            var s = reversed.source(i,j);
            var sink = reversed.receiver(s);
            if (Math.abs(s.windI())<=10 && Math.abs(s.windJ())<=10) windFromHalo += s.windSnow();
            if (Math.abs(sink.i())<=10 && Math.abs(sink.j())<=10) source += s.rockDepth();
            for (int u=-1;u<=1;u++) for (int v=-1;v<=1;v++) {
                int x=sink.i()+u,z=sink.j()+v;
                if (Math.abs(x)<=10 && Math.abs(z)<=10)
                    slidesFromHalo += s.slideSnow()*reversed.fanShare(sink,x,z);
            }
            if (Math.abs(i)<=10 && Math.abs(j)<=10)
                check(reversed.cell(i,j).equals(graph.cell(i,j)),"load order changed material");
        }
        close(source,deposited,"rock release and receipt");
        close(windFromHalo,windReceived,"wind transport across window");
        close(slidesFromHalo,slidesReceived,"avalanche transport across window");
        check(switched>0 && routes>0 && lost>0,"missing exposure and long runout controls");
        System.out.printf(Locale.ROOT, "RUNOUT_TEST wind_changed=%d multi_step=%d sublimation_m3we=%.3f%n",
                switched,routes,lost*1.024);
        check(donors>0 && deposited>0 && wind>0 && slide>0,"no source or transfer");
        System.out.printf(Locale.ROOT,"SURFACE_TRANSFERS donors=%d rock_m3=%.2f wind_m3we=%.2f slides_m3we=%.2f%n",
                donors,source*1024,wind*1.024,slide*1.024);
    }

    private static void verifyRockfalls() {
        var e = new V6PipelineEngine(climate(14,73,"Dc",42.5,"Im-B","w",RANGE),REGISTRY);
        int pairs = 0, moved = 0, seams = 0;
        var seen = new java.util.HashSet<AlpineRockfall.Parcel>();
        for (int j=-32; j<32; j++) for (int i=-32; i<32; i++) {
            int cx = AlpineSlopeTransfers.center(i), cz = AlpineSlopeTransfers.center(j);
            var domain = e.situationDomainForBlock(cx,cz);
            var link = AlpineRockfall.link(GlaciatedAlpineModule.transfers(domain),cx,cz);
            if (link == null || link.wallX() != cx || link.wallZ() != cz) continue;
            for (int dx=-8; dx<=8; dx+=4) for (int dz=-8; dz<=8; dz+=4) {
                int x = cx+dx, z = cz+dz;
                var parcel = GlaciatedAlpineModule.rockfallAt(domain,x,z);
                if (parcel == null || !seen.add(parcel)) continue;
                var wall = e.projectColumn(parcel.wallX(),parcel.wallZ());
                var foot = e.projectColumn(parcel.footX(),parcel.footZ());
                var other = e.situationDomainForBlock(parcel.footX(),parcel.footZ());
                check(parcel.equals(GlaciatedAlpineModule.rockfallAt(other,parcel.footX(),parcel.footZ()))
                        && parcel.equals(GlaciatedAlpineModule.rockfallAt(e.situationDomainForBlock(parcel.wallX(),
                        parcel.wallZ()),parcel.wallX(),parcel.wallZ())), "parcel endpoints disagree");
                check(parcel.oldWallY()-wall.bedrockTopY()==parcel.blocks()
                        && foot.solidOrIceTopY()-parcel.oldFootY()==parcel.blocks(), "published rock mismatch");
                check(foot.provenance().fraction(parcel.rock())==1 && (foot.erraticClastBlocks()==0
                        || foot.erraticClastRock()==parcel.rock()), "published lithology mismatch");
                for (int k=0; k<parcel.blocks(); k++) {
                    var litho = e.fieldBusForBlock(wall.worldX(),wall.worldZ()).lithologyAt(wall.worldX(),
                            V6WorldIdentity.toTrueElevationMetres(parcel.oldWallY()-k),wall.worldZ());
                    check(litho.rockType()==parcel.rock(), "foreign wall material");
                }
                if (Math.floorDiv(parcel.wallX(),512)!=Math.floorDiv(parcel.footX(),512)
                        || Math.floorDiv(parcel.wallZ(),512)!=Math.floorDiv(parcel.footZ(),512)) seams++;
                if (pairs++<2) System.out.println("TRANSFER_ROCK " + parcel);
                moved += parcel.blocks();
            }
        }
        check(pairs>0 && moved>=pairs && seams>0, "missing natural or cross-domain rock transfers: " + pairs + "/" + seams);
        System.out.printf("TRANSFER_ROCK pairs=%d across_domains=%d debited_m3=%d credited_m3=%d%n",pairs,seams,moved,moved);
    }

    private static void polarContacts() {
        var old = polar(12);
        var now = polar(V6WorldIdentity.HYDROGRAPHY_VERSION);
        var basin = GlaciatedAlpineModule.basinAt(old.situationDomainForBlock(-3467,-700),-3467,-700).orElseThrow();
        check(basin.spillwayAt(-3467,-700) && basin.report().outlet().size()==70, "lost legacy path");
        int legacy = Math.abs(old.projectColumn(-3467,-700).topY()-old.projectColumn(-3467,-699).topY());
        int corrected = Math.abs(now.projectColumn(-3467,-700).topY()-now.projectColumn(-3467,-699).topY());
        check(legacy==26 && corrected<=5,"deep slot still visible");
        int oldIce=0,newIce=0;
        for (var step : basin.report().outlet()) {
            oldIce += old.projectColumn(step.x(),step.z()).iceThicknessBlocks() > 0 ? 1 : 0;
            newIce += now.projectColumn(step.x(),step.z()).iceThicknessBlocks() > 0 ? 1 : 0;
        }
        check(oldIce==0 && newIce>0, "survey path still removes upper ice");
        for (int[] p : new int[][]{{-3445,-709},{-3558,-1054},{-3600,-295},{-3246,-997}}) {
            var ice = now.projectColumn(p[0],p[1]);
            check(ice.iceThicknessBlocks()>0 && !ice.hasStandingWater(), "open water or bare shaft in occupied cirque");
            var budget = AlpineIceLedger.account(now,ice);
            check(budget.netIceM()>0 && budget.basalLossMm()==0, "cold polar pit");
        }
        for (var engine : new V6PipelineEngine[]{old,polar(14),now}) {
            for (int[] p : new int[][]{{-3742,-1084},{-3031,-1216},{-481,-584}}) {
                int bx=p[0], bz=p[1];
                if (engine.identity().usesAlpineWatersheds()) {
                    var hit=com.geolab.worldgen.v6.carrier.V6ObservationSearch.searchSituation(engine,
                            "gravel_bar",bx+0.5,bz+0.5,20,
                            new com.geolab.worldgen.v6.carrier.V6ObservationSearch.Bounds(bx-20,bz-20,bx+20,bz+20),
                            () -> false).match().orElseThrow();
                    bx=hit.targetX();
                    bz=hit.targetZ();
                }
                var bar = engine.projectColumn(bx,bz);
                var read = AlpineInterpretation.inspect(engine,bar,bar.bedrockTopY()+1);
                check(read.host().contains("心滩") && read.layer().contains("砂砾"),"bar identification");
            }
        }
        check(V6CommandDiagnostics.buildExplainReport(now,-3467,-700).lines().stream()
                .anyMatch(line -> line.contains("压力熔点")),"ice diagnostics");
        System.out.printf("SURFACE_POLAR slot=%d->%d path_ice=%d->%d path_length=70 bars=3%n",legacy,corrected,oldIce,newIce);
    }

    private static void waterAndIce() {
        var e = new V6PipelineEngine(climate(V6WorldIdentity.HYDROGRAPHY_VERSION,73,"Dc",42.5,"Im-B","w",RANGE),REGISTRY);
        var c=e.projectColumn(-195,82);
        check(c.hasStandingWater() && AlpineInterpretation.inspect(e,c,c.waterSurfaceY()).layer().equals("静水"),
                "uncovered tarn lost");
        var ice=e.projectColumn(-144,48);
        check(AlpineIceLedger.account(e,ice).changeMm()<0,"missing ablation control");
        var lake = GlaciatedAlpineModule.basinAt(e.situationDomainForBlock(-195,82),-195,82).orElseThrow();
        check(!lake.report().outlet().isEmpty(), "wet lake missing potential outlet");
        var cold = new V6PipelineEngine(climate(14,73,"Dc",43,"Im-D_E","w",RANGE),REGISTRY);
        var lobe = cold.projectColumn(-288,-672);
        check(lobe.situationId().endsWith("relict_rock_glacier_tongue") && lobe.iceThicknessBlocks()==7
                && !AlpineIceLedger.glacier(lobe), "rock glacier ice conflated with valley glacier");
        check(AlpineInterpretation.inspect(cold,lobe,lobe.topY()).host().equals("含冰石冰川舌"),"unqualified motion");
        var fall = new V6PipelineEngine(climate(V6WorldIdentity.HYDROGRAPHY_VERSION,54012,"F",71,"Im-C","f",RANGE),REGISTRY);
        var frozen = fall.projectColumn(-2423,-4257);
        check(!AlpineIceLedger.glacier(frozen) && AlpineInterpretation.inspect(fall,frozen,frozen.topY())
                .layer().equals("冻结跌水"),"frozen water counted as glacier ice");
    }

    private static void check(boolean ok, String message) {
        if (!ok) throw new AssertionError(message);
    }
    private static void close(double a, double b, String message) {
        check(Math.abs(a-b)<1e-7, message);
    }
}
