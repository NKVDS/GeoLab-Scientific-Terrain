package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.*;
import java.util.Arrays;

/** Same mountain/rock, different cold supply; no changes to solver or observation gates. */
public final class AsymmetricHornTest {
    static void require(boolean condition,String message) { if(!condition) throw new AssertionError(message); }
    public static void main(String[] args) {
        CirqueWallHistoryTest.main(args);
        CirqueSourceProfileTest.verify();
        CirqueDrainageBasinsTest.verify();
        CirqueIceTransportTest.verifyTransientMargin();
        CirqueIceHeatTest.verify();
        CirqueIceDebrisTest.verify();
        S01HornFamilyTest.main(args);
        FixedHornContours.verifyBand();
        LocalPeakCrownTest.verify();
        for(long seed:new long[]{73,74}) {
            var e=archivedHorn(seed);
            int sx=seed==73?0:-240, sz=720, m=CirqueWallHistory.SPACING, half=CirqueWallHistory.CATCHMENT_HALO+10;
            int n=half*2+1, minX=sx/m-half,minZ=sz/m-half;
            var in=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(e.inheritedRelief(),e.worldIdentity(),
                    e.lithologyField(),minX,minZ,n,()->{}),e.worldIdentity());
            var full=CirqueWallHistory.evolveOccupation(in,()->{});
            var candidates=CirqueSummitSources.find(new SeededCirqueHistory.Window(minX,minZ,in,full),half,half,1,1);
            require(candidates.size()==1,"natural summit missing "+seed);
            var face=candidates.getFirst().walls().getFirst();
            double[] normal=in.coldIce().clone();
            int tx=face.toeX()/m-minX,tz=face.toeZ()/m-minZ;
            // Suppress cold supply on the occupied hollow and its entire 3-link feeder support.
            for(int z=tz-4;z<=tz+4;z++) for(int x=tx-4;x<=tx+4;x++) in.coldIce()[z*n+x]*=.01;
            var weak=CirqueWallHistory.evolveOccupation(in,()->{});
            int dx=(face.wallX()-face.toeX())/m,dz=(face.wallZ()-face.toeZ())/m;
            double loss=weak.wallFromToe(tz*n+tx,dx,dz);
            require(loss<face.loss(),"suppressing occupied side did not reduce wall retreat "+seed);
            int w=(tz+dz)*n+tx+dx;
            double maxResponse=0,sectorResponse=0;
            for(int z=tz-4;z<=tz+4;z++) for(int x=tx-4;x<=tx+4;x++) {
                double delta=full.wallCut()[z*n+x]-weak.wallCut()[z*n+x];
                maxResponse=Math.max(maxResponse,delta);
                sectorResponse+=delta*m*m;
            }
            System.out.printf("WEAK_WALL seed=%d source_cut=%.4f->%.4f wall_change=%.4f side_max_m=%.4f side_volume_m3=%.2f%n",
                    seed,face.loss(),loss,full.wallCut()[w]-weak.wallCut()[w],maxResponse,sectorResponse);
            // Shielding and rerouting need not make *all* walls in a square move monotonically.
            // Removing the selected toe's complete feeder support must remove its specific demand.
            for(int z=tz-4;z<=tz+4;z++) for(int x=tx-4;x<=tx+4;x++) in.coldIce()[z*n+x]=0;
            var isolated=CirqueWallHistory.evolveOccupation(in,()->{});
            require(isolated.wallFromToe(tz*n+tx,dx,dz)==0 && full.wallCut()[w]-isolated.wallCut()[w]>=1,
                    "removing one ice source did not resolve its physical wall");
            Arrays.fill(in.coldIce(),0);
            var dry=CirqueWallHistory.evolveOccupation(in,()->{});
            require(Arrays.stream(dry.wallCut()).sum()==0 && Arrays.stream(dry.depositedSolid()).sum()==0,"dry transport");
            require(CirqueSummitSources.find(new SeededCirqueHistory.Window(minX,minZ,in,dry),half,half,1,1).isEmpty(),"dry horn");
            System.arraycopy(normal,0,in.coldIce(),0,normal.length);
            double detached=Arrays.stream(full.wallCut()).sum()+Arrays.stream(full.bedCut()).sum();
            require(Math.abs(detached-Arrays.stream(full.depositedSolid()).sum())<1e-9*detached,"rock mass balance");
            var match=e.horns().orElseThrow().within(sx-8,sz-8,sx+8,sz+8,()->false);
            require(match.size()==1,"locatable natural example");
            var actual = match.getFirst();
            String expected = seed==73 ? "residual_polyhedral_peak" : "horn_asymmetric";
            String excluded = seed==73 ? "horn_asymmetric" : "residual_polyhedral_peak";
            require(actual.sides().size() == (seed==73 ? 4 : 3), "natural effective face count "+seed);
            require(e.horns().orElseThrow().within(actual.summitX(),actual.summitZ(),actual.summitX(),
                    actual.summitZ(),expected,()->false).equals(match), "typed summit query missed "+seed);
            require(e.horns().orElseThrow().within(actual.summitX(),actual.summitZ(),actual.summitX(),
                    actual.summitZ(),excluded,()->false).isEmpty(), "wrong face class "+seed);
            int ax = actual.summitX(), az = actual.summitZ();
            var exact = new S2ObservationSearch.Bounds(ax,az,ax,az);
            var located = S2ObservationSearch.searchLandform(e,expected,ax+.5,az+.5,1,exact,()->false)
                    .match().orElseThrow();
            require(located.targetX() == ax && located.targetZ() == az, "bounded player locator missed the summit");
            System.out.printf("PEAK_WITNESS seed=%d key=%s x=%d z=%d faces=%d%n",
                    seed,expected,actual.summitX(),actual.summitZ(),actual.sides().size());
            var crownLine = S2CommandDiagnostics.buildExplainReport(e,actual.summitX(),actual.summitZ())
                    .lines().stream().filter(line->line.startsWith("· S02 ")).findFirst();
            require(seed==73 ? crownLine.orElse("").contains("同冠双峰") : crownLine.isEmpty(),
                    "unexpected closed crown at control point "+seed);
            if(seed==73) {
                var bounds=new S2ObservationSearch.Bounds(-80,650,100,790);
                var doublePeak=S2ObservationSearch.searchLandform(e,"double_peak",8.5,712.5,32,bounds,()->false);
                var target=doublePeak.match().orElseThrow();
                require(target.targetX()==-8 && target.targetZ()==713 &&
                        target.detailSummary().contains("同冠双峰"), "cross-patch crown locator "+target);
                require(S2ObservationSearch.searchLandform(e,"double_peak",8.5,712.5,12,bounds,()->false)
                        .match().isEmpty(),"crown outside search radius");
                require(S2ObservationSearch.searchLandform(e,"main_secondary_peak",-7.5,713.5,1,bounds,()->false)
                        .match().isEmpty(),"equal summit incorrectly ranked");
                System.out.printf("DOUBLE_PEAK_LOCATE seed=73 x=%d z=%d distance=%.2f%n",
                        target.targetX(),target.targetZ(),target.distanceMetres());
            }
            System.out.printf("CROWN_EXPLAIN seed=%d closed=%b details=%s%n",
                    seed,crownLine.isPresent(),crownLine.orElse("unresolved"));
            System.out.printf("HORN_CONTROL seed=%d source=%d,%d full=%.3f weak=%.3f dry=0 %s%n",
                    seed,face.toeX(),face.toeZ(),face.loss(),loss,match.getFirst().describe());
        }
        var ordinary=archivedHorn(73).horns().orElseThrow().within(-1570,685,-1550,705,
                "horn_asymmetric",()->false);
        require(ordinary.isEmpty(),"near-symmetric natural peak was classified as asymmetric");
        require(!S2ObservationSearch.landformLabels(S2MacroPatchEngine.RETREAT_VERSION).containsKey("asymmetric_horn"),
                "v18 advertised new observation");
        for(int round=0;round<4;round++) {
            String a=S2MacroPatchEngine.HORN_FAMILY_VERSION,b=S2MacroPatchEngine.RETREAT_VERSION;
            for(String model:round%2==0?new String[]{b,a}:new String[]{a,b}) {
                var e=new S2MacroPatchEngine(73,S2WorldNbt.prepare(73,model,S2WorldNbt.generationIdentity(model)));
                long start=System.nanoTime();
                for(int z=-2;z<2;z++) for(int x=-2;x<2;x++) e.projectChunkColumns(x,z);
                System.out.printf("HORN_BENCH model=%s round=%d chunks=16 ms=%.1f%n",model,round,(System.nanoTime()-start)/1e6);
            }
        }
        System.out.println("ASYMMETRIC_HORN_OK");
    }

    private static S2MacroPatchEngine archivedHorn(long seed) {
        String model = S2MacroPatchEngine.HORN_FAMILY_VERSION;
        return new S2MacroPatchEngine(seed,S2WorldNbt.prepare(seed,model,S2WorldNbt.generationIdentity(model)));
    }
}
