package com.geolab.worldgen.v5.dag.ops;

import com.geolab.worldgen.metre.MetreSummitTopology;
import com.geolab.worldgen.metre.MetreSummitTopology.Extent;
import com.geolab.worldgen.metre.MetreSummitTopology.Point;
import com.geolab.worldgen.metre.MetreSummitTopology.RankedPair;
import com.geolab.worldgen.metre.MetreSummitTopology.Summit;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.v5.dag.FrozenMacroPatch;
import com.geolab.worldgen.v5.dag.MacroPatchSolver;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v5.dag.S2ObservationSearch;
import com.geolab.worldgen.v5.dag.FieldKey;
import com.geolab.worldgen.v5.dag.GeoOperator;
import com.geolab.worldgen.v5.dag.GeoStateWindow;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.client.ClimateTerrainDecisionDraft;
import com.geolab.worldgen.v5.climate.L7ClimateFields;
import com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;

/** Repeatable bounded search using the player locator, not candidates injected by the test. */
public final class PeakStructureSurvey {
    public static void main(String[] args) throws java.io.IOException {
        String key=args.length==0 ? "main_secondary_peak" : args[0];
        if (key.equals("saved_peak_surface") || key.equals("saved_peak_boulders") || key.equals("saved_peak_sources") || key.equals("saved_peak_duration")
                || key.equals("saved_peak_snow_surface")) {
            if (args.length != 4) throw new IllegalArgumentException(key + " requires save directory, x, z");
            var data = net.minecraft.nbt.NbtIo.readCompressed(java.nio.file.Path.of(args[1], "level.dat"),
                    net.minecraft.nbt.NbtAccounter.create(16 * 1024 * 1024)).getCompound("Data").orElseThrow();
            var id = S2WorldNbt.read(data).orElseThrow();
            var terrain = new S2MacroPatchEngine(id.seed(), id);
            if (key.equals("saved_peak_boulders")) {
                reportSavedBoulders(terrain, args[2], args[3]);
                return;
            }
            int x = Integer.parseInt(args[2]), z = Integer.parseInt(args[3]);
            if (key.equals("saved_peak_snow_surface")) {
                surveySnowSurface(terrain,x,z);
                return;
            }
            if (key.equals("saved_peak_duration")) {
                surveySavedDuration(terrain, x, z);
                return;
            }
            if (key.equals("saved_peak_sources")) {
                System.out.println("SAVED_PEAK_IDENTITY " + id);
                surveySiteClimate(terrain, x, z, List.of(new ClimateTrial(id.seasonCode(), 6)));
                return;
            }
            var control = terrain.withoutCirqueOccupation();
            var output = java.nio.file.Path.of("build", id.model() + "-saved-peak-" + id.seed() + "-"
                    + id.seasonCode() + "-" + x + "-" + z + ".csv");
            System.out.println("SAVED_PEAK_IDENTITY " + id);
            try (var out = java.nio.file.Files.newBufferedWriter(output)) {
                out.write("x,z,surface_y,bedrock_y,control_bedrock_y\n");
                for (int cz = (z-200)>>4; cz <= (z+200)>>4; cz++) {
                    for (int cx = (x-200)>>4; cx <= (x+200)>>4; cx++) {
                        var columns = terrain.projectChunkColumns(cx,cz);
                        var bare = control.projectChunkColumns(cx,cz);
                        for (int i = 0; i < 256; i++) {
                            int wx = cx*16+(i&15), wz = cz*16+(i>>4);
                            if (Math.abs(wx-x)>200 || Math.abs(wz-z)>200 || ((wx-x|wz-z)&1)!=0) continue;
                            out.write(wx+","+wz+","+columns[i].top()+","+columns[i].bedrockTop()+","+bare[i].bedrockTop()+"\n");
                        }
                    }
                }
            }
            System.out.println("SAVED_PEAK_GRID " + output);
            return;
        }
        String model = args.length>1 ? args[1] : S2MacroPatchEngine.VERSION;
        if (key.equals("verify_wall_face_projection")) {
            PeakRidgeStageSurvey.verifyProjection();
            return;
        }
        if (key.equals("verify_wall_contact")) {
            PeakRidgeStageSurvey.verifyContact();
            return;
        }
        if (key.equals("wall_contact_source") || key.equals("wall_contact_layers")) {
            if (args.length != 5 || !S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(model))
                throw new IllegalArgumentException("requires v76 model, seed, x and z (recommended Dc)");
            int seed = Integer.parseInt(args[2]);
            var id = recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            WallContactSurvey.report(new S2MacroPatchEngine(seed,id),Integer.parseInt(args[3]),Integer.parseInt(args[4]),
                    key.equals("wall_contact_layers"));
            return;
        }
        if (key.equals("face_projection_witnesses") || key.equals("layered_talus_witnesses")) {
            surveyFaceProjectionWitnesses(args.length > 1 ? Integer.parseInt(args[1]) : null,
                    key.equals("layered_talus_witnesses") ? S2MacroPatchEngine.LAYERED_RETREAT_TALUS_VERSION
                            : S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION);
            return;
        }
        if (key.equals("face_fixed_contours")) {
            var zone = ClimateTerrainDecisionDraft.ThermalZone.Dc;
            int seed = 106;
            var base = new S2MacroPatchEngine(seed, recommendedWorld(zone, seed, S2MacroPatchEngine.SHARED_EXPOSURE_VERSION));
            var trial = new S2MacroPatchEngine(seed, recommendedWorld(zone, seed, S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION));
            FixedHornContours.report(base.withoutCirqueOccupation(), trial.withoutCirqueOccupation(), base, trial,
                    -448, 436, new int[][]{{-528, 432}, {-408, 408}, {-360, 504}});
            return;
        }
        if (key.equals("verify_horn_contour_band")) {
            FixedHornContours.verifyBand();
            return;
        }
        if (key.equals("verify_rounded_cap_survey")) {
            RoundedHornCapSurvey.verify();
            return;
        }
        if (List.of("rounded_cap", "rounded_cap_c", "rounded_cap_ice", "rounded_cap_ice_c", "rounded_cap_ice_duration_c").contains(key)) {
            if (args.length != 5) throw new IllegalArgumentException("requires model, seed, x and z");
            int seed = Integer.parseInt(args[2]);
            var zone = key.endsWith("_c") ? ClimateTerrainDecisionDraft.ThermalZone.C : ClimateTerrainDecisionDraft.ThermalZone.Dc;
            var engine = new S2MacroPatchEngine(seed, recommendedWorld(zone, seed, model));
            int x = Integer.parseInt(args[3]), z = Integer.parseInt(args[4]);
            if (key.startsWith("rounded_cap_ice")) {
                if (!S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(model))
                    throw new IllegalArgumentException("ice support audit requires v76");
                if (key.contains("duration")) RoundedHornCapSurvey.reportIceDuration(engine,x,z);
                else RoundedHornCapSurvey.reportIceSupport(engine,x,z);
            } else {
                RoundedHornCapSurvey.report(engine, x, z);
            }
            return;
        }
        if (List.of("verify_wall_face_borders", "verify_wall_face_bounded_borders", "verify_wall_face_connected_borders",
                "verify_wall_contact_borders").contains(key)) {
            verifyWallFaceBorders(key.contains("connected") ? WallFaceProjection.Mode.TOE_CONNECTED
                    : key.contains("bounded") ? WallFaceProjection.Mode.BOUNDED : WallFaceProjection.Mode.GRADED,
                    key.contains("contact"));
            return;
        }
        if (key.equals("verify_layered_talus_surface")) {
            if (args.length != 5 || !S2MacroPatchEngine.hasLayeredRetreatTalus(model))
                throw new IllegalArgumentException("requires v77, seed, x and z with a prior layered trial export");
            int seed = Integer.parseInt(args[2]);
            var id = recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            PeakRidgeStageSurvey.verifyLayeredSurface(new S2MacroPatchEngine(seed,id),
                    Integer.parseInt(args[3]),Integer.parseInt(args[4]));
            return;
        }
        if (key.equals("ridge_face_connected_grid") || key.equals("ridge_talus_layers_grid")) {
            if (args.length != 5 || !S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(model))
                throw new IllegalArgumentException("requires v76 model, seed, x and z (recommended Dc)");
            int seed = Integer.parseInt(args[2]);
            var id = recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc, seed, model);
            PeakRidgeStageSurvey.reportGrid(new S2MacroPatchEngine(seed,id), Integer.parseInt(args[3]),
                    Integer.parseInt(args[4]), key.equals("ridge_talus_layers_grid"));
            return;
        }
        if (key.equals("ridge_basin_support")) {
            if (args.length != 6 || !S2MacroPatchEngine.hasSharedFaceExposure(model))
                throw new IllegalArgumentException("requires v75 or later, seed, x, z and summit_y,22_bearings");
            int seed = Integer.parseInt(args[2]), x = Integer.parseInt(args[3]), z = Integer.parseInt(args[4]);
            String[] tracks = args[5].split(";", -1);
            List<int[]> bearings = new ArrayList<>();
            int summitY = 0;
            for (String path : tracks) {
                int[] track = java.util.Arrays.stream(path.split(",", -1)).mapToInt(Integer::parseInt).toArray();
                if (track.length != 23 || !bearings.isEmpty() && track[0] != summitY)
                    throw new IllegalArgumentException("Expected one summit Y and 22 bearings per track");
                summitY = track[0];
                bearings.add(java.util.Arrays.copyOfRange(track,1,track.length));
            }
            var id = recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var terrain = new S2MacroPatchEngine(seed,id);
            RidgeBasinSupport.verify();
            RidgeBasinSupport.report(terrain,x,summitY,z,bearings,false);
            if (S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(model))
                RidgeBasinSupport.report(terrain,x,summitY,z,bearings,true);
            return;
        }
        if (List.of("ridge_stage_profile", "ridge_stage_profile_c", "ridge_face_aligned", "ridge_face_aligned_c",
                "ridge_face_bounded", "ridge_face_bounded_c", "ridge_face_connected", "ridge_face_connected_c",
                "ridge_face_contact", "ridge_face_contact_c").contains(key)) {
            if (args.length != 6) throw new IllegalArgumentException("requires model, seed, x, z and 22 bearings");
            int seed = Integer.parseInt(args[2]);
            var id = recommendedWorld(key.endsWith("_c") ? ClimateTerrainDecisionDraft.ThermalZone.C
                    : ClimateTerrainDecisionDraft.ThermalZone.Dc, seed, model);
            int[] bearings = java.util.Arrays.stream(args[5].split(",", -1)).mapToInt(Integer::parseInt).toArray();
            var projection = key.startsWith("ridge_face_connected") ? WallFaceProjection.Mode.TOE_CONNECTED
                    : key.startsWith("ridge_face_bounded") ? WallFaceProjection.Mode.BOUNDED
                    : key.startsWith("ridge_face_aligned") ? WallFaceProjection.Mode.GRADED : null;
            PeakRidgeStageSurvey.report(new S2MacroPatchEngine(seed, id), Integer.parseInt(args[3]),
                    Integer.parseInt(args[4]), bearings, projection, key.startsWith("ridge_face_contact"));
            return;
        }
        if (key.equals("verify_convex_weather_pipeline")) {
            verifyConvexWeatherPipeline();
            return;
        }
        if(key.equals("verify_convex_weather")) {
            var id=recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,85,S2MacroPatchEngine.SHARED_EXPOSURE_VERSION);
            var op=new HillslopeWeatheringCreepOperator(true,.04);
            int halo=op.causalHaloRings4m();
            var flat=new GeoStateWindow(0,0,halo);
            var bump=new GeoStateWindow(0,0,halo);
            int side=bump.side(),centre=(halo+16)*side+halo+16;
            for(var w:List.of(flat,bump)) {
                java.util.Arrays.fill(w.channel(FieldKey.Z_BEDROCK),2500);
                java.util.Arrays.fill(w.channel(FieldKey.Z_ROCK_FLOOR),2498);
                java.util.Arrays.fill(w.channel(FieldKey.ERODIBILITY),1);
                if(w==bump) w.channel(FieldKey.Z_BEDROCK)[centre]+=2;
                op.apply(w,new GeoOperator.Context(85,id,()->false));
                if(w.activeInset4m()!=halo) throw new AssertionError("incorrect causal halo");
            }
            double[] flatRock=flat.channel(FieldKey.Z_BEDROCK),rock=bump.channel(FieldKey.Z_BEDROCK);
            double[] flatCover=flat.channel(FieldKey.H_REGOLITH),cover=bump.channel(FieldKey.H_REGOLITH);
            double centreLoss=2+flatRock[centre]-rock[centre],netRock=2*GeoStateWindow.CELL_AREA_M2,netCover=0;
            for(int dz=0;dz<33;dz++) for(int dx=0;dx<33;dx++) {
                int i=(halo+dz)*side+halo+dx;
                netRock-=(rock[i]-flatRock[i])*GeoStateWindow.CELL_AREA_M2;
                netCover+=(cover[i]-flatCover[i])*GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE;
                if(rock[i]<2498 || cover[i]<0) throw new AssertionError("rock or cover overdraw");
            }
            if(centreLoss<=0 || cover[centre+1]<=flatCover[centre+1] || Math.abs(netRock-netCover)>1e-7)
                throw new AssertionError("convex weather transfer does not close: "+centreLoss+" / "+(netRock-netCover));
            var west=new GeoStateWindow(-1,0,halo);
            // Different spare halos must not change the overlap's evolved bed or cover.
            var east=new GeoStateWindow(0,0,halo+4);
            for(var w:List.of(west,east)) {
                for(int v=0;v<w.side();v++) for(int u=0;u<w.side();u++) {
                    int i=w.index(u,v),x=w.worldMetreX(u),z=w.worldMetreZ(v);
                    double h=2450+3*StrictMath.cos(x/8.0)+2*StrictMath.sin(z/12.0);
                    w.channel(FieldKey.Z_BEDROCK)[i]=h;
                    w.channel(FieldKey.Z_ROCK_FLOOR)[i]=h-2;
                    w.channel(FieldKey.ERODIBILITY)[i]=1;
                    w.channel(FieldKey.H_REGOLITH)[i]=(Math.floorMod(x+z,28))/100.0;
                }
                op.apply(w,new GeoOperator.Context(85,id,()->false));
            }
            for(int v=0;v<GeoStateWindow.CORE_NODES_SIDE;v++) {
                int a=west.index(halo+32,halo+v),b=east.index(halo+4,halo+4+v);
                for(var field:List.of(FieldKey.Z_BEDROCK,FieldKey.H_REGOLITH))
                    if(west.channel(field)[a]!=east.channel(field)[b]) throw new AssertionError("convex weather seam "+field+" at "+v);
            }
            System.out.printf(java.util.Locale.ROOT,"CONVEX_WEATHER_TEST_OK centre_loss_m=%.6f residual_m3=%.9f%n",centreLoss,netRock-netCover);
            System.out.println("CONVEX_WEATHER_BORDER_OK nodes=33 fields=2");
            return;
        }
        if(key.equals("verify_support_margin")) {
            var points=new java.util.TreeSet<SupportPoint>(java.util.Comparator.comparingInt(SupportPoint::x2)
                    .thenComparingInt(SupportPoint::z2));
            if(!Double.isNaN(supportMargin(points,0,0))) throw new AssertionError("absent support");
            points.addAll(List.of(new SupportPoint(0,0),new SupportPoint(4,0),new SupportPoint(0,4),new SupportPoint(2,2)));
            for(double[] sample:new double[][]{{.5,.5,.5},{1,1,0},{1.25,1.25,-.5/Math.sqrt(2)}})
                if(Math.abs(supportMargin(points,sample[0],sample[1])-sample[2])>1e-12)
                    throw new AssertionError("support margin differs");
            System.out.println("SUPPORT_MARGIN_OK");return;
        }
        if(key.equals("verify_alternative_faces")) {
            java.util.function.IntBinaryOperator old=(x,z)->100-Math.abs(x);
            java.util.function.IntBinaryOperator lower=(x,z)->Math.min(96,old.applyAsInt(x,z));
            if(CirqueCrownProfile.radiusAt(old,0,0,40,0,100,80)!=20
                    || CirqueCrownProfile.radiusAt(lower,0,0,40,0,96,80)!=20
                    || CirqueCrownProfile.radiusAt(old,0,0,10,0,100,80)!=-1)
                throw new AssertionError("A lowered summit alone must not move the same-elevation slope contour");
            var f=new CirqueSummitSources.Wall(40,0,20,0,3,0);
            var weak=new CirqueCrownProfile.Side(f,20,16,2,20,19);
            var stable=new CirqueCrownProfile.Side(f,40,40,2,40,40);
            var middle=new CirqueCrownProfile.Side(f,30,30,2,30,30);
            if(new CirqueCrownProfile.Profile(0,0,List.of(weak,stable,middle)).asymmetricHorn()
                    || !new CirqueCrownProfile.Profile(0,0,List.of(new CirqueCrownProfile.Side(f,20,16,2,22,18),
                            stable,middle)).asymmetricHorn())
                throw new AssertionError("Common-datum retreat and relative cap shape must both be resolved");
            var walls=new ArrayList<CirqueSummitSources.Wall>();
            for(int[] toe:new int[][]{{40,0},{-20,36},{-20,-36},{20,36}}) {
                walls.add(new CirqueSummitSources.Wall(toe[0],toe[1],toe[0]/2,toe[1]/2,3,
                        Math.atan2(toe[1],toe[0])));
            }
            java.util.function.IntBinaryOperator rock=(x,z)->100-(int)Math.round(Math.hypot(x,z));
            java.util.function.IntBinaryOperator before=(x,z)->rock.applyAsInt(x,z)+(x==10&&z==18?0:2);
            var c=new CirqueSummitSources.Candidate(0,0,walls);
            var actual=CirqueCrownProfile.measureWithSteepHeadwalls(c,before,rock,true,true,()->{}).orElseThrow();
            if(actual.sides().size()!=3 || !actual.variantKeys().contains("horn_symmetric")
                    || actual.variantKeys().contains("residual_polyhedral_peak")) throw new AssertionError(actual);
            if(CirqueCrownProfile.measureWithSteepHeadwalls(c,rock,rock,true,true,()->{}).isPresent())
                throw new AssertionError("Inherited cone with no lowering");
            var oneSide=new CirqueSummitSources.Candidate(0,0,List.of(walls.get(0),walls.get(1),walls.get(3)));
            if(CirqueCrownProfile.measureWithSteepHeadwalls(oneSide,(x,z)->rock.applyAsInt(x,z)+2,rock,true,true,()->{}).isPresent())
                throw new AssertionError("Unenclosed refined summit");
            System.out.println("ALTERNATIVE_FACES_OK");
            return;
        }
        if(key.equals("verify_tied_cap")) {
            var walls=new ArrayList<CirqueSummitSources.Wall>();
            for(int[] toe:new int[][]{{60,0},{-36,48},{-36,-48}})
                walls.add(new CirqueSummitSources.Wall(toe[0],toe[1],toe[0]/2,toe[1]/2,4,Math.atan2(toe[1],toe[0])));
            var c=new CirqueSummitSources.Candidate(0,0,walls);
            java.util.function.IntBinaryOperator surface=(x,z)->100-Math.max(0,(int)Math.ceil(Math.hypot(x-3,z))-10);
            java.util.function.IntBinaryOperator old=(x,z)->surface.applyAsInt(x,z)
                    +Math.max(0,5-Math.abs(x-3)-Math.abs(z))+(Math.hypot(x,z)>18?2:0);
            var valid=CirqueCrownProfile.measureWithSteepHeadwalls(c,old,surface,true,true,()->{}).orElseThrow();
            if(valid.summitX()!=3 || valid.summitZ()!=0 || valid.bluntedCapLoss()!=5 || !valid.variantKeys().contains("blunted_top_horn"))
                throw new AssertionError("missed eroded apex on connected flat: "+valid);
            java.util.function.IntBinaryOperator trench=(x,z)->surface.applyAsInt(x,z)-(x==1?1:0);
            var disconnected=CirqueCrownProfile.measureWithSteepHeadwalls(c,old,trench,true,true,()->{});
            if(disconnected.filter(p->p.bluntedCapLoss()!=0 || p.summitX()!=0).isPresent())
                throw new AssertionError("crossed a notch to steal a different summit");
            System.out.println("TIED_CAP_OK");return;
        }
        if(key.equals("natural_alternative_faces")) {
            for(int[] site:new int[][]{{80,-36,-156},{86,-628,-312}}) {
                var id=recommendedWorld(site[0]==80?ClimateTerrainDecisionDraft.ThermalZone.C:
                        ClimateTerrainDecisionDraft.ThermalZone.Dc,site[0],model);
                var e=new S2MacroPatchEngine(site[0],id);
                var profiles=e.horns().orElseThrow().within(site[1]-24,site[2]-24,site[1]+24,site[2]+24,()->false);
                System.out.printf("NATURAL_ALTERNATIVES seed=%d matches=%d%n",site[0],profiles.size());
                for(var p:profiles) surveyVariants(e,p.summitX(),p.summitZ(),8,p.variantKeys());
                if(site[0]==86 && profiles.stream().noneMatch(p->p.summitX()==-628 && p.summitZ()==-312
                        && p.variantKeys().containsAll(List.of("residual_polyhedral_peak","low_stocky_peak"))))
                    throw new AssertionError("Lost native stocky witness");
            }
            return;
        }
        if (key.equals("implicit_ice")) {
            CirqueIceTransportTest.verifySplitImplicit();
            return;
        }
        if (key.equals("cirque_climates")) {
            surveyClimates(model);
            return;
        }
        if (key.equals("cirque_cold_stages")) {
            surveyColdStages(model,false);
            return;
        }
        if (key.equals("cirque_degree_day_melt")) {
            surveyColdStages(model,true);
            return;
        }
        if (key.equals("cirque_ice_flow")) {
            CirqueIceFlowProbe.verify();
            for (int seed : new int[]{73,74})
                for (double cooling : new double[]{0,6})
                    surveyIceFlow(engine(seed, model), seed == 73 ? 0 : -10, 24, cooling);
            return;
        }
        if (key.equals("cirque_ice_steps")) {
            surveyIceSteps(model);
            return;
        }
        if (key.equals("cirque_transport_steps")) {
            surveyTransportSteps(model);
            return;
        }
        if (key.equals("cirque_valley_flow")) {
            surveyValleyFlow(model);
            return;
        }
        if (key.equals("observed_crowns")) {
            surveyObservedCrowns();
            return;
        }
        if (key.equals("observed_shoulders")) {
            surveyObservedShoulders();
            return;
        }
        if (key.equals("observed_peak_anchors")) {
            surveyObservedPeakAnchors();
            return;
        }
        if (key.equals("observed_cirques")) {
            PeakCirqueReferenceSurvey.report(java.nio.file.Path.of("build/cirque-reference"));
            return;
        }
        if (key.equals("observed_cirque_basins")) {
            PeakCirqueReferenceSurvey.reportBasins(java.nio.file.Path.of("build/cirque-reference"));
            return;
        }
        if (key.equals("cirque_geometry_audit")) {
            if (args.length < 2) model = S2MacroPatchEngine.RETREAT_TALUS_VERSION;
            PeakCirqueGeometryAudit.report(java.nio.file.Path.of("build"), model);
            return;
        }
        if (key.equals("summit_basin_scale")) {
            if (args.length < 2) model = S2MacroPatchEngine.CIRQUE_DRAINAGE_BASIN_VERSION;
            if (!S2MacroPatchEngine.hasCirqueDrainageBasins(model)) throw new IllegalArgumentException("requires basin history");
            PeakCirqueScaleSurvey.report(engine(73, model), new int[][]{{72, 744}, {0, 600}, {-288, 912}});
            PeakCirqueScaleSurvey.report(engine(74, model), new int[][]{{-120, 816}, {-192, 576}, {-288, 840}});
            return;
        }
        if (key.equals("cirque_duration_sweep")) {
            surveyDuration(model);
            return;
        }
        if (key.equals("reference_evolution")) {
            exportEvolution(model);
            return;
        }
        if (key.equals("site_evolution")) {
            if (args.length != 5) throw new IllegalArgumentException("site_evolution requires model, seed, x, z");
            exportEvolution(model, Integer.parseInt(args[2]), Integer.parseInt(args[3]), Integer.parseInt(args[4]));
            return;
        }
        if (key.equals("reference_inherited")) {
            exportInherited(model);
            return;
        }
        if (key.equals("inherited_peak_population")) {
            surveyInheritedPeaks(model, false);
            return;
        }
        if (key.equals("inherited_peak_morphometry")) {
            surveyInheritedPeaks(model, true);
            return;
        }
        if (key.equals("peak_stage_profile")) {
            PeakBedrockStages.survey(engine(73, model), 60, 720);
            PeakBedrockStages.survey(engine(74, model), -145, 792);
            return;
        }
        if (key.equals("reference_candidates")) {
            surveyReferenceCandidates(model);
            return;
        }
        if (key.equals("variant_climates")) {
            surveyVariantClimates(model);
            return;
        }
        if (key.equals("archived_peak_sites")) {
            surveyVariants(engine(73, model), -2, 720, 72, List.of("double_peak", "residual_polyhedral_peak"));
            surveyVariants(engine(74, model), -1536, 1216, 160, List.of("main_secondary_peak", "toothed_peak"));
            surveyVariants(engine(74, model), -240, 720, 72, List.of("horn_asymmetric"));
            return;
        }
        if (key.equals("regional_peak_variants")) {
            surveyRegionalVariants(model);
            return;
        }
        if (key.equals("host_morphometry")) {
            surveyHostMorphometry(model);
            return;
        }
        if (key.equals("cirque_climate_screen")) {
            screenCirqueClimates(model);
            return;
        }
        if (List.of("regional_retreat_horns","heldout_triplets","stocky_hosts","cap_hosts","cap_change_hosts","cap_final_hosts","cap_contact_hosts","cap_basal_hosts","cap_warm_hosts","cap_volume_hosts","asymmetric_hosts","rounded_cap_hosts").contains(key)) {
            surveyRetreatHorns(model,key);
            return;
        }
        if(List.of("cap_patch_census","cap_patch_census_c","cap_window_census","cap_window_census_c",
                "cap_family_overlap","cap_family_overlap_c").contains(key)) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var e=new S2MacroPatchEngine(seed,id);
            int size=128,x0=Math.floorDiv(x,size)*size,z0=Math.floorDiv(z,size)*size;
            boolean overlap=key.startsWith("cap_family_overlap");
            boolean centred=key.startsWith("cap_window") || overlap;
            final int originX=centred?(x>>4)*16-64:x0,originZ=centred?(z>>4)*16-64:z0;
            int[] after=new int[size*size];
            for(int cz=0;cz<8;cz++) for(int cx=0;cx<8;cx++) {
                var chunk=e.projectChunkColumns((originX>>4)+cx,(originZ>>4)+cz);
                for(int i=0;i<256;i++) after[(cz*16+i/16)*size+cx*16+i%16]=chunk[i].bedrockTop();
            }
            var old=capWindowReader(e.withoutCirqueOccupation(),originX,originZ);
            if(overlap) {
                surveyCapFamilyOverlap(e,originX,originZ,after,old);
                return;
            }
            int flat=0,lowered=0,sharp=0,hosts=0;
            for(int v=8;v<size-8;v++) for(int u=8;u<size-8;u++) {
                int top=after[v*size+u];boolean eligible=true;
                for(int dz=-8;dz<=8 && eligible;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int drop=top-after[(v+dz)*size+u+dx];
                    if(drop<0 || drop>1) {eligible=false;break;}
                }
                if(!eligible) continue;
                flat++;
                if(old.applyAsInt(u,v)<=top) continue;
                lowered++;
                int loss=CirqueCrownProfile.bluntedCapLoss(u,v,old,(a,b)->after[b*size+a],()->{});
                int previous=old.applyAsInt(u,v),oldMin=previous,oldMax=previous;
                int[] drops=new int[4];
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int h=old.applyAsInt(u+dx,v+dz);
                    oldMin=Math.min(oldMin,h);oldMax=Math.max(oldMax,h);
                    if(dx!=0 && dz!=0) {
                        int q=(dx>0?2:0)+(dz>0?1:0);
                        drops[q]=Math.max(drops[q],previous-h);
                    }
                }
                System.out.printf("LOWERED_PATCH_CAP x=%d z=%d lowering=%d old_range=%d old_higher_by=%d old_quadrant_drops=%s%n",
                        originX+u,originZ+v,previous-top,oldMax-oldMin,oldMax-previous,java.util.Arrays.toString(drops));
                if(loss==0) continue;
                sharp++;
                int wx=originX+u,wz=originZ+v;
                var profiles=e.horns().orElseThrow().within(wx,wz,wx,wz,"blunted_top_horn",()->false);
                hosts+=profiles.size();
                System.out.printf("PAIRED_PATCH_CAP x=%d y=%d z=%d lowering=%d hosts=%d%n",wx,top,wz,loss,profiles.size());
            }
            System.out.printf("CAP_PATCH_CENSUS seed=%d thermal=%s origin=%d,%d tested=%d flat=%d lowered=%d formerly_sharp=%d verified_hosts=%d%n",
                    seed,id.climateThermalCode(),originX,originZ,(size-16)*(size-16),flat,lowered,sharp,hosts);
            if(centred) {
                int u=x-originX,v=z-originZ,top=after[v*size+u],lo=top,hi=top;
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int h=after[(v+dz)*size+u+dx];lo=Math.min(lo,h);hi=Math.max(hi,h);
                }
                System.out.printf("CAP_WINDOW_REFERENCE x=%d z=%d range=%d centre_loss=%d%n",x,z,hi-lo,old.applyAsInt(u,v)-top);
            }
            return;
        }
        if(List.of("cap_stage_attribution","cap_stage_attribution_c","cap_convex_weather","cap_convex_weather_c").contains(key)) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var e=new S2MacroPatchEngine(seed,id);
            var engines=List.of(e.withoutCirqueOccupation(),e);
            boolean experimental=key.startsWith("cap_convex_weather");
            var traces=new ArrayList<java.util.Map<String,int[]>>();
            for(var active:engines) {
                var trace=new java.util.LinkedHashMap<String,int[]>();traces.add(trace);
                var stages=new ArrayList<>(active.solver().operators());
                if(experimental) stages.replaceAll(op->op instanceof HillslopeWeatheringCreepOperator
                        ? new HillslopeWeatheringCreepOperator(true,.04):op);
                int halo=stages.stream().mapToInt(GeoOperator::causalHaloRings4m).sum();
                for(int pz=(z-8)>>7;pz<=(z+8)>>7;pz++) for(int px=(x-8)>>7;px<=(x+8)>>7;px++) {
                    var w=new GeoStateWindow(px,pz,halo);
                    var ctx=new GeoOperator.Context(seed,id,()->false);
                    for(var op:stages) {
                        if(op instanceof CascadingExnerRunoffOperator) {
                            var nodes=new ArrayList<Integer>();
                            var initial=new ArrayList<double[]>();
                            for(int v=z-8;v<=z+8;v++) for(int u=x-8;u<=x+8;u++) {
                                if(u%4!=0 || v%4!=0 || u>>7!=px || v>>7!=pz || Math.hypot(u-x,v-z)>8) continue;
                                int i=(v/4-w.windowMinGridZ())*w.side()+u/4-w.windowMinGridX();
                                double grade=0;
                                for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) if(dx!=0 || dz!=0)
                                    grade=Math.max(grade,(w.groundSurfaceY(i)-w.groundSurfaceY(i+dz*w.side()+dx))/(4*Math.hypot(dx,dz)));
                                double lat=PlanetaryCoordinateSystem.effectiveLatitude(u,v,id.equatorZ(),id.planetWaveSeed());
                                double local=GeoStateWindow.CELL_AREA_M2*(.25+1.35*L7ClimateFields.calculateMoisturePotential(lat,id.moistureClass()));
                                nodes.add(i); initial.add(new double[]{u,v,w.channel(FieldKey.Z_BEDROCK)[i],local,grade,
                                        w.totalCoverMetres(i),w.channel(FieldKey.H_GLACIAL_TILL)[i],w.channel(FieldKey.Z_ROCK_FLOOR)[i]});
                            }
                            op.apply(w,ctx);
                            for(int n=0;n<nodes.size();n++) {
                                int i=nodes.get(n);double[] a=initial.get(n);
                                System.out.printf(java.util.Locale.ROOT,"CAP_RUNOFF ice=%b x=%.0f z=%.0f local=%.4f upstream=%.4f grade=%.4f cover_m=%.5f till_m=%.5f available_m=%.5f cut_m=%.5f till_pulse_shear_pa=%.5f%n",
                                        active==e,a[0],a[1],a[3],w.channel(FieldKey.Q_DISCHARGE)[i]-a[3],a[4],a[5],a[6],a[2]-a[7],
                                        a[2]-w.channel(FieldKey.Z_BEDROCK)[i],CascadingExnerRunoffOperator.tillPulseShearPa(w.channel(FieldKey.Q_DISCHARGE)[i],a[4]));
                            }
                        } else op.apply(w,ctx);
                        var patch=com.geolab.worldgen.v5.dag.FrozenMacroPatch.captureFromWindow(w,
                                new byte[com.geolab.worldgen.v5.dag.FrozenMacroPatch.CORE_AREA],List.of());
                        int[] map=trace.computeIfAbsent(op.id(),ignored->new int[289]);
                        for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) {
                            int u=x+dx,v=z+dz;
                            if(dx*dx+dz*dz>64 || u>>7!=px || v>>7!=pz) continue;
                            var h=active.inheritedRelief().spectralSplitElevation1m(u,v);
                            var rock=active.lithologyField().sampleColumn(u,v,h);
                            map[(dz+8)*17+dx+8]=patch.projectColumn(u,v,h,rock.rock(),rock.axis()).bedrockTop();
                        }
                    }
                }
                var last=trace.lastEntry().getValue();
                int min=last[144],max=min,oldMin=Integer.MAX_VALUE,oldMax=Integer.MIN_VALUE,cut=0,raise=0;
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int h=last[(dz+8)*17+dx+8],old=active.projectColumn(x+dx,z+dz).bedrockTop();
                    if(!experimental && h!=old) throw new AssertionError("stage replay mismatch");
                    min=Math.min(min,h);max=Math.max(max,h);oldMin=Math.min(oldMin,old);oldMax=Math.max(oldMax,old);
                    cut+=Math.max(0,old-h);raise+=Math.max(0,h-old);
                }
                if(experimental) System.out.printf("CONVEX_CAP ice=%b production_range_m=%d trial_range_m=%d centre_loss_m=%d lower_m3=%d higher_m3=%d%n",
                        active==e,oldMax-oldMin,max-min,active.projectColumn(x,z).bedrockTop()-last[144],cut,raise);
            }
            int[] reference=null;
            for(var entry:traces.get(1).entrySet()) {
                if(traces.get(0).containsKey(entry.getKey())) reference=traces.get(0).get(entry.getKey());
                if(reference==null) throw new AssertionError("missing upstream reference");
                int[] before=reference,after=entry.getValue();
                int lower=0,higher=0,bottom=after[144],top=bottom,oldBottom=before[144],oldTop=oldBottom;
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int i=(dz+8)*17+dx+8,d=after[i]-before[i];
                    higher+=Math.max(0,d);lower+=Math.max(0,-d);
                    bottom=Math.min(bottom,after[i]);top=Math.max(top,after[i]);
                    oldBottom=Math.min(oldBottom,before[i]);oldTop=Math.max(oldTop,before[i]);
                }
                int capLoss=CirqueCrownProfile.bluntedCapLoss(0,0,
                        (u,v)->before[(v+8)*17+u+8],(u,v)->after[(v+8)*17+u+8],()->{});
                System.out.printf("CAP_STAGE_CONTRAST stage=%s lower_m3=%d higher_m3=%d centre_delta_m=%d control_range_m=%d active_range_m=%d control_above_centre_m=%d active_above_centre_m=%d cap_loss_m=%d%n",
                        entry.getKey(),lower,higher,after[144]-before[144],oldTop-oldBottom,top-bottom,oldTop-before[144],top-after[144],capLoss);
            }
            System.out.println(experimental?"CAP_CONVEX_WEATHER_OK":"CAP_STAGE_PRODUCTION_OK");return;
        }
        if(key.equals("paired_cap_budget") || key.equals("paired_cap_budget_c") || key.equals("cap_moisture_host")) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var terrain=new S2MacroPatchEngine(seed,id);
            reportPairedCap(terrain,new TripletSite(id,x,z,Double.NaN,Double.NaN,Double.NaN,Double.NaN));
            if(key.equals("cap_moisture_host")) {
                var profiles=terrain.horns().orElseThrow().hostsWithin(x-24,z-24,x+24,z+24,()->false);
                System.out.printf("MOISTURE_HOST moisture=%s latitude=%.1f season=%s envelope=%d..%d count=%d%n",
                        id.moistureClass(),id.spawnLatitudeDeg(),id.seasonCode(),id.regionalMinY(),id.regionalMaxY(),profiles.size());
                for(var p:profiles) System.out.printf("MOISTURE_FACES x=%d z=%d lowering=%s labels=%s%n",p.summitX(),p.summitZ(),
                        p.sides().stream().map(CirqueCrownProfile.Side::wallLowering).toList(),p.variantKeys());
            }
            return;
        }
        if(key.equals("cap_projection_samples")) {
            if(!S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(model)) throw new IllegalArgumentException("requires v75");
            var samples=new java.util.ArrayList<String>();
            samples.add("seed,x,z,dx,dz,inherited_y");
            for(int[] site:new int[][]{{77,-395,808},{83,-376,-16},{85,-472,-8},{86,-628,-312},{106,-448,436},{91,-244,-676},{118,436,-108}}) {
                var zone=site[0]==83 || site[0]==118?ClimateTerrainDecisionDraft.ThermalZone.C:ClimateTerrainDecisionDraft.ThermalZone.Dc;
                var sk=site[0]==91?ClimateTerrainDecisionDraft.MountainSkeleton.ELEVATED_ALPINE_PLATEAU:
                        ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE;
                var id=recommendedWorld(zone,site[0],model,sk);
                var relief=new S2MacroPatchEngine(site[0],id).inheritedRelief();
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64)
                    samples.add(site[0]+","+site[1]+","+site[2]+","+dx+","+dz+","+relief.spectralSplitElevation1m(site[1]+dx,site[2]+dz));
            }
            java.nio.file.Files.write(java.nio.file.Path.of("build","horn-projection-samples.csv"),samples);
            return;
        }
        if(key.equals("compare_horn_skeletons")) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            for(var zone:List.of(ClimateTerrainDecisionDraft.ThermalZone.C,ClimateTerrainDecisionDraft.ThermalZone.Dc)) {
                double[] ref=null;
                for(var sk:ClimateTerrainDecisionDraft.MountainSkeleton.values()) {
                    var id=recommendedWorld(zone,seed,model,sk);
                    var relief=new S2MacroPatchEngine(seed,id).inheritedRelief();
                    double[] h=new double[49*49];double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
                    double minDelta=lo,maxDelta=hi;
                    for(int i=0;i<h.length;i++) {
                        h[i]=relief.spectralSplitElevation1m(x+i%49-24,z+i/49-24);
                        lo=Math.min(lo,h[i]);hi=Math.max(hi,h[i]);
                        double delta=ref==null?0:h[i]-ref[i];
                        minDelta=Math.min(minDelta,delta);maxDelta=Math.max(maxDelta,delta);
                    }
                    if(ref==null) ref=h;
                    System.out.printf(java.util.Locale.ROOT,"SKELETON_SURFACE thermal=%s skeleton=%s regional_y=%d..%d centre_y=%.3f range_m=%.3f delta_from_deep_m=%.3f..%.3f%n",
                            zone,sk,id.regionalMinY(),id.regionalMaxY(),h[h.length/2],hi-lo,minDelta,maxDelta);
                }
            }
            return;
        }
        if(key.equals("verify_summit_reader")) {
            var id=recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,106,model);
            var e=new S2MacroPatchEngine(106,id);
            int x=-448,z=436;
            int[] reference=new int[2401];
            for(int dz=-24;dz<=24;dz+=8) for(int dx=-24;dx<=24;dx+=8) e.projectColumn(x+dx,z+dz);
            long start=System.nanoTime();
            for(int i=0;i<reference.length;i++) reference[i]=e.projectColumn(x+i%49-24,z+i/49-24).bedrockTop();
            long scalar=System.nanoTime()-start;
            var reader=CirqueHornObservations.summitReader(e,x,z);
            start=System.nanoTime();
            for(int i=0;i<reference.length;i++) if(reference[i]!=reader.applyAsInt(x+i%49-24,z+i/49-24))
                throw new AssertionError("bedrock differs at "+i);
            long batch=System.nanoTime()-start;
            for(int[] q:new int[][]{{-504,408},{-528,432},{-432,432},{-408,408},{-360,480},{-360,504}})
                if(reader.applyAsInt(q[0],q[1])!=e.projectColumn(q[0],q[1]).bedrockTop()) throw new AssertionError("wall/toe mismatch");
            var p=e.horns().orElseThrow().within(x,z,x,z,"horn_asymmetric",()->false).getFirst();
            if(!p.variantKeys().equals(List.of("horn_asymmetric","tall_narrow_peak"))
                    || !p.sides().stream().map(s->List.of(s.oldRadius(),s.radius(),s.oldContourRadius(),s.contourRadius(),s.wallLowering())).toList()
                    .equals(List.of(List.of(18,19,20,19,12),List.of(8,7,10,7,11),List.of(18,18,19,18,4))))
                throw new AssertionError("seed 106 profile differs: "+p);
            System.out.printf(java.util.Locale.ROOT,"SUMMIT_READER_OK columns=2401 scalar_warm_ms=%.3f batch_warm_ms=%.3f labels=%s%n",
                    scalar/1e6,batch/1e6,p.variantKeys());
            return;
        }
        if(List.of("cap_joint_volume","cap_joint_volume_c","horn_cap_joint_volume","horn_cap_joint_volume_c").contains(key)) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var e=new S2MacroPatchEngine(seed,id);
            var profiles=e.horns().orElseThrow().hostsWithin(x-24,z-24,x+24,z+24,()->false);
            for(var p:profiles) System.out.printf("JOINT_HOST summit=%d,%d faces=%d variants=%s%n",
                    p.summitX(),p.summitZ(),p.sides().size(),p.variantKeys());
            System.out.printf("JOINT_HOST_COUNT matches=%d%n",profiles.size());
            if(key.startsWith("horn_") && profiles.stream().noneMatch(p->p.summitX()==x && p.summitZ()==z)) {
                System.out.println("JOINT_SKIPPED no_verified_host_at_requested_summit");return;
            }
            int side=65,area=side*side,mid=side/2,centre=area/2;
            int[] surface=new int[area];
            var lith=e.lithologyField();
            var columns=new com.geolab.worldgen.v5.dag.S2BedrockLithologyField.Column[area];
            for(int i=0;i<area;i++) {
                int u=x+i%side-mid,v=z+i/side-mid;
                surface[i]=e.projectColumn(u,v).bedrockTop();
                columns[i]=lith.prepareColumn(u,v);
            }
            int y=surface[centre],base=y-48,flag=lith.structuralSides(x,z,y);
            var host=columns[centre].sampleAt(y).rock();
            int levels=java.util.Arrays.stream(surface).max().orElseThrow()-base+1;
            int[] deltas={-1,1,-side,side,-area,area};
            for(boolean contact:new boolean[]{false,true}) {
                int[] queue=new int[levels*area]; boolean[] seen=new boolean[queue.length];
                int head=0,tail=1,start=(y-base)*area+centre;
                queue[0]=start;seen[start]=true;
                boolean sideExit=false,baseExit=false;
                while(head<tail) {
                    int i=queue[head++],col=i%area,lx=col%side,lz=col/side;
                    sideExit|=lx==0 || lz==0 || lx==side-1 || lz==side-1;
                    baseExit|=i<area;
                    for(int d:deltas) {
                        int j=i+d;
                        if(j<0 || j>=seen.length || (Math.abs(d)<area && j/area!=i/area)
                                || (Math.abs(d)==1 && j/side!=i/side) || seen[j]) continue;
                        int c=j%area,h=base+j/area;
                        if(h>surface[c] || lith.structuralSides(x+c%side-mid,z+c/side-mid,h)!=flag
                                || contact && columns[c].sampleAt(h).rock()!=host) continue;
                        seen[j]=true;queue[tail++]=j;
                    }
                }
                int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE,roofCut=0;
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int c=centre+dz*side+dx,h=surface[c];
                    while(h>=base && seen[(h-base)*area+c]) h--;
                    roofCut+=surface[c]-h;low=Math.min(low,h);high=Math.max(high,h);
                }
                System.out.printf("JOINT_VOLUME seed=%d site=%d,%d,%d rock=%s split_at_contact=%b side_censored=%b base_censored=%b window_volume_m3=%d roof_loss_in_disc_m3=%d hypothetical_range_m=%s%n",
                        seed,x,y,z,host,contact,sideExit,baseExit,tail,roofCut,sideExit||baseExit?"unresolved":Integer.toString(high-low));
                if(!sideExit && !baseExit) {
                    double mx=0,mz=0;
                    var bottomFaces=new ArrayList<Integer>();
                    for(int n=0;n<tail;n++) {
                        int i=queue[n],c=i%area;
                        mx+=c%side-mid;mz+=c/side-mid;
                        if(!seen[i-area]) bottomFaces.add(i);
                    }
                    mx/=tail;mz/=tail;
                    for(boolean ignoreWeak:new boolean[]{false,true}) {
                        int support=0;
                        var corners=new java.util.TreeSet<SupportPoint>(java.util.Comparator.comparingInt(SupportPoint::x2)
                                .thenComparingInt(SupportPoint::z2));
                        for(int i:bottomFaces) {
                            int c=i%area,dx=c%side-mid,dz=c/side-mid;
                            if(ignoreWeak && lith.weaknessBandMask(x+dx,z+dz,base+i/area-1)!=0) continue;
                            support++;
                            for(int u:new int[]{-1,1}) for(int v:new int[]{-1,1}) corners.add(new SupportPoint(2*dx+u,2*dz+v));
                        }
                        System.out.printf(java.util.Locale.ROOT,"JOINT_SUPPORT ignore_weak=%b supported_faces=%d mass_centre_offset=%.3f,%.3f hull_margin_m=%.3f%n",
                                ignoreWeak,support,mx,mz,supportMargin(corners,mx,mz));
                    }
                    int[] post=surface.clone();
                    for(int c=0;c<area;c++) while(post[c]>=base && seen[(post[c]-base)*area+c]) post[c]--;
                    int best=centre,dist=0;
                    for(int dz=-24;dz<=24;dz++) for(int dx=-24;dx<=24;dx++) {
                        int c=centre+dz*side+dx,d=dx*dx+dz*dz;
                        if(post[c]>post[best] || post[c]==post[best] && d<dist) {best=c;dist=d;}
                    }
                    int bx=best%side-mid,bz=best/side-mid,minimum=post[best];
                    for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64)
                        minimum=Math.min(minimum,post[best+dz*side+dx]);
                    boolean censored=Math.max(Math.abs(bx),Math.abs(bz))==24;
                    int migratedLoss=censored?0:CirqueCrownProfile.bluntedCapLoss(x+bx,z+bz,
                            (u,v)->surface[centre+(v-z)*side+u-x],
                            (u,v)->post[centre+(v-z)*side+u-x],()->{});
                    System.out.printf("JOINT_POST_SUMMIT x=%d z=%d offset_m=%.3f censored=%b range_m=%d cap_loss_m=%d%n",
                            x+bx,z+bz,Math.sqrt(dist),censored,post[best]-minimum,migratedLoss);
                    int capLoss=CirqueCrownProfile.bluntedCapLoss(x,z,
                            (u,v)->surface[centre+(v-z)*side+u-x],
                            (u,v)->post[centre+(v-z)*side+u-x],()->{});
                    System.out.printf("JOINT_COUNTERFACTUAL fixed_cap_loss_m=%d%n",capLoss);
                    // Discrete endpoint clearance only: not a swept path or a stability test.
                    for(int down=0;down<=1;down++) {
                        int bestOverlap=Integer.MAX_VALUE,clear=0;
                        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) if(dx!=0 || dz!=0) {
                            int overlap=0;
                            for(int n=0;n<tail;n++) {
                                int i=queue[n],c=i%area+dz*side+dx,h=base+i/area-down;
                                if(h<=surface[c] && !seen[(h-base)*area+c]) overlap++;
                            }
                            bestOverlap=Math.min(bestOverlap,overlap);
                            if(overlap==0) clear++;
                        }
                        System.out.printf("JOINT_TRANSLATION down_m=%d clear_directions=%d/8 least_bedrock_overlap_m3=%d%n",
                                down,clear,bestOverlap);
                    }
                }
            }
            return;
        }
        if(key.equals("cap_rock_sections")) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var engine=new S2MacroPatchEngine(seed,id);
            var engines=List.of(engine.withoutCirqueOccupation(),engine);
            int side=65,mid=side/2,centre=mid*side+mid;
            int[][] heights=new int[2][side*side];
            for(int k=0;k<2;k++) for(int i=0;i<side*side;i++)
                heights[k][i]=engines.get(k).projectColumn(x+i%side-mid,z+i/side-mid).bedrockTop();
            int capLow=Integer.MAX_VALUE,capHigh=Integer.MIN_VALUE;
            for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                int h=heights[1][centre+dz*side+dx];
                capLow=Math.min(capLow,h);capHigh=Math.max(capHigh,h);
            }
            int minRemoval=0,affected=0;
            for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                int loss=Math.max(0,heights[1][centre+dz*side+dx]-capLow-1);
                minRemoval+=loss;
                if(loss>0) affected++;
            }
            System.out.printf("FIXED_CAP_REMOVAL_BOUND range_m=%d changed_columns_min=%d rock_m3_min=%d%n",
                    capHigh-capLow,affected,minRemoval);
            int common=Math.min(heights[0][centre],heights[1][centre]);
            for(int depth:new int[]{2,4,8,16}) {
                int level=common-depth;
                var old=crownSection(heights[0],side,level);
                var now=crownSection(heights[1],side,level);
                int lost=0,gained=0,oldArea=0,nowArea=0,weak=0,volume=0;
                boolean open=false;
                for(int i=0;i<side*side;i++) {
                    if(!old[i] && !now[i]) continue;
                    int dx=i%side-mid,dz=i/side-mid;
                    if(Math.abs(dx)==mid || Math.abs(dz)==mid) open=true;
                    if(old[i]) oldArea++;
                    if(now[i]) {
                        nowArea++;volume+=heights[1][i]-level+1;
                        if(engine.lithologyField().weaknessBandMask(x+dx,z+dz,level)!=0) weak++;
                    }
                    if(old[i] && !now[i]) lost++;
                    if(now[i] && !old[i]) gained++;
                }
                System.out.printf("ROCK_SECTION x=%d z=%d y=%d depth=%d truncated=%b old_area_m2=%d new_area_m2=%d lost_m2=%d gained_m2=%d new_weak_area_m2=%d new_volume_above_inclusive_m3=%d%n",
                        x,z,level,depth,open,oldArea,nowArea,lost,gained,weak,volume);
            }
            return;
        }
        if(List.of("cap_slab_overlap","cap_slab_overlap_c","cap_slab_cascade","cap_slab_cascade_c").contains(key)) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var engine=new S2MacroPatchEngine(seed,id);
            var ctx=new GeoOperator.Context(seed,id,()->false);
            int passes=key.contains("cascade")?5:1;
            int[][] heights=new int[passes+1][289];
            int[] old=heights[0];int low=Integer.MAX_VALUE;
            double[] source=new double[passes+1],crossed=new double[passes+1];
            int[] fresh=new int[passes+1];var donors=new HashSet<Long>();
            for(int pz=(z-8)>>7;pz<=(z+8)>>7;pz++) for(int px=(x-8)>>7;px<=(x+8)>>7;px++) {
                var w=new GeoStateWindow(px,pz,engine.solver().totalHalo4m());
                for(var op:engine.solver().operators()) {
                    if(!(op instanceof ShallowSlabFailureOperator)) {op.apply(w,ctx);continue;}
                    if(w.activeInset4m()+passes*op.causalHaloRings4m()>w.totalHalo4m())
                        throw new IllegalStateException("insufficient production halo for diagnostic passes");
                    int previousEvents=0;
                    for(int k=0;k<=passes;k++) {
                        if(k>0) op.apply(w,ctx);
                        var patch=com.geolab.worldgen.v5.dag.FrozenMacroPatch.captureFromWindow(w,
                                new byte[com.geolab.worldgen.v5.dag.FrozenMacroPatch.CORE_AREA],List.of());
                        if(k>0) for(var t:patch.slabTransfers().subList(previousEvents,patch.slabTransfers().size())) {
                            if(Math.hypot(t.sourceX()-x,t.sourceZ()-z)>8 || t.rockSolidM3()<=0) continue;
                            source[k]+=t.rockSolidM3();
                            if(donors.add(((long)t.sourceX()<<32)|Integer.toUnsignedLong(t.sourceZ()))) fresh[k]++;
                            if(Math.hypot(t.receiverX()-x,t.receiverZ()-z)>8) crossed[k]+=t.rockSolidM3();
                        }
                        previousEvents=patch.slabTransfers().size();
                        for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) {
                            int u=x+dx,v=z+dz;
                            if(dx*dx+dz*dz>64 || u>>7!=px || v>>7!=pz) continue;
                            double initial=engine.inheritedRelief().spectralSplitElevation1m(u,v);
                            var rock=engine.lithologyField().sampleColumn(u,v,initial);
                            int h=patch.projectColumn(u,v,initial,rock.rock(),rock.axis()).bedrockTop();
                            heights[k][(dz+8)*17+dx+8]=h;
                            if(k==0) low=Math.min(low,h);
                        }
                    }
                    break;
                }
            }
            for(int k=1;k<=passes;k++) {
            int[] now=heights[k];int needed=0,removed=0,onHigh=0,newLow=Integer.MAX_VALUE,newHigh=Integer.MIN_VALUE,oldHigh=low;
            for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                int i=(dz+8)*17+dx+8,need=Math.max(0,old[i]-low-1),cut=old[i]-now[i];
                if(cut<0) throw new AssertionError("slab raised bedrock");
                needed+=need;removed+=cut;onHigh+=Math.min(need,cut);
                oldHigh=Math.max(oldHigh,old[i]);newLow=Math.min(newLow,now[i]);newHigh=Math.max(newHigh,now[i]);
            }
            System.out.printf(java.util.Locale.ROOT,"CAP_SLAB_OVERLAP site=%d,%d pass=%d pre_range=%d post_range=%d centre_loss=%d minimum_required_m3=%d projected_removed_m3=%d overlapping_required_m3=%d new_donors=%d source_solid_m3=%.3f exported_source_m3=%.3f%n",
                    x,z,k,oldHigh-low,newHigh-newLow,old[144]-now[144],needed,removed,onHigh,fresh[k],source[k],crossed[k]);
            }
            return;
        }
        if(key.equals("cap_weather_budget")) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, grid-aligned x, z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            int px=Math.floorDiv(x,128),pz=Math.floorDiv(z,128);
            if(x%4!=0 || z%4!=0 || Math.floorMod(x,128)<8 || Math.floorMod(x,128)>120
                    || Math.floorMod(z,128)<8 || Math.floorMod(z,128)>120)
                throw new IllegalArgumentException("disc must fit one solved core and centre on a 4 m node");
            var id=recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var engine=new S2MacroPatchEngine(seed,id);
            int halo=engine.solver().totalHalo4m();
            var w=new GeoStateWindow(px,pz,halo);
            int centre=(Math.floorMod(z,128)/4+halo)*w.side()+Math.floorMod(x,128)/4+halo;
            var ctx=new GeoOperator.Context(seed,id,()->false);
            double[] bed=w.channel(FieldKey.Z_BEDROCK),cut=w.channel(FieldKey.CUT_GLACIAL),reg=w.channel(FieldKey.H_REGOLITH);
            for(var op:engine.solver().operators()) {
                double before=bed[centre],ice=cut[centre],rockSum=0,regSum=0,iceSum=0;
                for(int dz=-2;dz<=2;dz++) for(int dx=-2;dx<=2;dx++) if(dx*dx+dz*dz<=4) {
                    int i=centre+dz*w.side()+dx;rockSum+=bed[i];regSum+=reg[i];iceSum+=cut[i];
                }
                op.apply(w,ctx);
                double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
                for(int dz=-2;dz<=2;dz++) for(int dx=-2;dx<=2;dx++) if(dx*dx+dz*dz<=4) {
                    int i=centre+dz*w.side()+dx;rockSum-=bed[i];regSum-=reg[i];iceSum-=cut[i];
                    lo=Math.min(lo,bed[i]);hi=Math.max(hi,bed[i]);
                }
                if(op instanceof HillslopeWeatheringCreepOperator || op instanceof RetreatGroundOperator) {
                    double produced=(rockSum+iceSum)*GeoStateWindow.CELL_AREA_M2;
                    double retained=-regSum*GeoStateWindow.SOLID_VOLUME_PER_BULK_METRE;
                    System.out.printf(java.util.Locale.ROOT,"WEATHER_BUDGET stage=%s centre_weather_m=%.6f produced_m3=%.6f regolith_stock_change_m3=%.6f net_out_m3=%.6f%n",
                            op.id(),before-bed[centre]-(cut[centre]-ice),produced,retained,produced-retained);
                }
                System.out.printf(java.util.Locale.ROOT,"CAP_NODE stage=%s centre_y=%.4f centre_cover_m=%.4f rock_range_m=%.4f%n",
                        op.id(),bed[centre],w.totalCoverMetres(centre),hi-lo);
            }
            var patch=engine.macroPatch(px,pz);
            for(int dz=-2;dz<=2;dz++) for(int dx=-2;dx<=2;dx++) if(dx*dx+dz*dz<=4) {
                int i=centre+dz*w.side()+dx,j=patch.nodeIndex(x/4+dx,z/4+dz);
                if((float)bed[i]!=patch.zBedrock(j) || (float)reg[i]!=patch.hRegolith(j))
                    throw new AssertionError("stage trace differs from production patch at "+dx+","+dz);
            }
            System.out.println("CAP_WEATHER_PRODUCTION_OK");
            int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE,columns=0;
            double maxBudget=0;
            double[] erosion=w.channel(FieldKey.ERODIBILITY);
            for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                int u=x+dx,v=z+dz;
                int y=engine.projectColumn(u,v).bedrockTop();
                low=Math.min(low,y);high=Math.max(high,y);columns++;
                int node=centre+Math.floorDiv(dx,4)+w.side()*Math.floorDiv(dz,4);
                double fx=Math.floorMod(dx,4)*.25,fz=Math.floorMod(dz,4)*.25,loss=0;
                for(int b=0;b<2;b++) for(int a=0;a<2;a++)
                    loss+=(a==0?1-fx:fx)*(b==0?1-fz:fz)*RetreatGroundOperator.immediateExportWeatherBound(erosion[node+a+b*w.side()]);
                maxBudget=Math.max(maxBudget,loss);
            }
            // Even granting a whole extra interval only to the highest columns cannot reduce the
            // rounded range by more than ceil(maxBudget), when other processes are held fixed.
            System.out.printf(java.util.Locale.ROOT,"WEATHER_ENVELOPE columns=%d final_range_m=%d extra_bare_loss_max_m=%.6f minimum_new_range_m=%d%n",
                    columns,high-low,maxBudget,Math.max(0,high-low-(int)Math.ceil(maxBudget)));
            return;
        }
        if(key.equals("cap_reoccupation") || key.equals("cap_reoccupation_c")) {
            if(args.length!=5 || !S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(model))
                throw new IllegalArgumentException("requires v75 model, seed, x and z");
            int seed=Integer.parseInt(args[2]),x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var terrain=new S2MacroPatchEngine(seed,id);
            var relief=terrain.inheritedRelief();
            var rock=terrain.lithologyField();
            int half=SeededCirqueHistory.historyHalo(model)+8,m=CirqueWallHistory.SPACING;
            int nx=Math.floorDiv(x,m)-half,nz=Math.floorDiv(z,m)-half,side=2*half+1;
            var initial=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(relief,id,rock,nx,nz,side,()->{},
                    new AntecedentValleyOperator(relief,rock,id)),id);
            var next=initial;
            var windows=new ArrayList<SeededCirqueHistory.Window>();
            for(int cycle=1;cycle<=2;cycle++) {
                var r=SeededCirqueHistory.evolve(next,id,rock,nx,nz,()->{});
                windows.add(new SeededCirqueHistory.Window(nx,nz,next,r));
                double[] bed=next.bed().clone(),cover=next.initialAlluvialSolid().clone();
                double loss=0,stored=0,initialCover=0,localLoss=0;
                for(int i=0;i<bed.length;i++) {
                    double cut=r.wallCut()[i]+r.bedCut()[i];
                    loss+=cut;
                    bed[i]-=cut;
                    initialCover+=cover[i];
                    cover[i]=r.remainingAlluvialSolid()[i]+r.depositedSolid()[i];
                    stored+=cover[i];
                    if(Math.hypot((nx+i%side)*m-x,(nz+i/side)*m-z)<=128) localLoss+=cut;
                }
                double residual=initialCover+loss-stored;
                if(Math.abs(residual)>1e-7*Math.max(1,initialCover+loss)) throw new AssertionError("reoccupation ledger "+residual);
                double area=m*m;
                System.out.printf(java.util.Locale.ROOT,"CAP_CYCLE cycle=%d local_cut_m3=%.3f solid_before_m3=%.3f solid_after_m3=%.3f bed_loss_m3=%.3f residual_m3=%.6f%n",
                        cycle,localLoss*area,initialCover*area,stored*area,loss*area,residual*area);
                reportCycleCap(terrain,x,z,"cycle_"+cycle,windows);
                if(cycle==1) {
                    // Final cargo has settled; the prescribed ice-free interval carries no ice or heat.
                    next=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sampleSurface(id,rock,nx,nz,side,()->{},bed,cover,6,
                            RetreatGroundOperator::annualSnowMeltFromPositiveDegreeDays),id);
                }
            }
            var continuous=SeededCirqueHistory.evolve(initial,id,rock,nx,nz,()->{},6,8);
            reportCycleCap(terrain,x,z,"continuous_640_years",List.of(new SeededCirqueHistory.Window(nx,nz,initial,continuous)));
            return;
        }
        if(key.equals("cap_pulse_profile") || key.equals("cap_pulse_profile_c")) {
            if(args.length!=5 || !S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(model))
                throw new IllegalArgumentException("requires v75 model, seed, x and z");
            int x=Integer.parseInt(args[3]),z=Integer.parseInt(args[4]),seed=Integer.parseInt(args[2]);
            var id=recommendedWorld(key.endsWith("_c")?ClimateTerrainDecisionDraft.ThermalZone.C:
                    ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model);
            var terrain=new S2MacroPatchEngine(seed,id);
            var rock=terrain.lithologyField();
            int half=SeededCirqueHistory.historyHalo(model)+4,spacing=CirqueWallHistory.SPACING;
            int nx=Math.floorDiv(x,spacing)-half,nz=Math.floorDiv(z,spacing)-half;
            var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),id,rock,
                    nx,nz,2*half+1,()->{},new AntecedentValleyOperator(terrain.inheritedRelief(),rock,id)),id);
            double[] last={0}; int[] count={0};
            double[][] limits=new double[3][input.side()*input.side()];
            var result=SeededCirqueHistory.evolve(input,id,rock,nx,nz,()->{},6,0,CirqueIceTransport.STEP_YEARS,
                    new CirqueWallHistory.IcePulseObserver() {
                        public void observe(int pulse,double[] previous,CirqueIceTransport.Result ice) {}
                        public void wallLimits(int pulse,double[] requested,double[] demand,double[] basalLoad,double[] scale) {
                            for(int gz=Math.floorDiv(z,spacing);gz<=-Math.floorDiv(-z,spacing);gz++)
                                for(int gx=Math.floorDiv(x,spacing);gx<=-Math.floorDiv(-x,spacing);gx++) {
                                    int i=(gz-nz)*input.side()+gx-nx;
                                    double exposed=demand[i]-basalLoad[i];
                                    limits[0][i]+=requested[i];limits[1][i]+=exposed;limits[2][i]+=exposed*scale[i];
                                }
                        }
                        public void afterRock(int pulse,CirqueWallHistory.Result history) {
                            var w=new SeededCirqueHistory.Window(nx,nz,input,history);
                            double low=Double.POSITIVE_INFINITY,high=Double.NEGATIVE_INFINITY,oldLow=low,oldHigh=high;
                            double edge=0; int edges=0;
                            for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) {
                                int d=dx*dx+dz*dz;
                                if(d>64) continue;
                                double old=terrain.inheritedRelief().spectralSplitElevation1m(x+dx,z+dz);
                                double loss=screenCut(w,x+dx,z+dz,id.model()),now=old-loss;
                                oldLow=Math.min(oldLow,old);oldHigh=Math.max(oldHigh,old);
                                low=Math.min(low,now);high=Math.max(high,now);
                                if(d>=49) {edge+=loss;edges++;}
                            }
                            last[0]=screenCut(w,x,z,id.model());
                            System.out.printf(java.util.Locale.ROOT,"CAP_PULSE stage=%d centre_cut_m=%.5f rim_mean_cut_m=%.5f inherited_range_m=%.5f phase_range_m=%.5f%n",
                                    pulse+1,last[0],edge/edges,oldHigh-oldLow,high-low);
                            count[0]++;
                        }
                    });
            if(count[0]!=8 || last[0]!=screenCut(new SeededCirqueHistory.Window(nx,nz,input,result),x,z,model))
                throw new AssertionError("pulse count or terminal centre cut mismatch");
            // Report the bracketing process nodes themselves, not a fictitious metre-scale ice path.
            for(int gz=Math.floorDiv(z,spacing);gz<=-Math.floorDiv(-z,spacing);gz++)
                for(int gx=Math.floorDiv(x,spacing);gx<=-Math.floorDiv(-x,spacing);gx++) {
                    int i=(gz-nz)*input.side()+gx-nx;
                    System.out.printf(java.util.Locale.ROOT,"SUMMIT_SUPPORT x=%d z=%d peak_ice_m=%.3f warm_stages=%d basal_cut_m=%.6f wall_cut_m=%.6f%n",
                            gx*spacing,gz*spacing,result.peakIce()[i],result.temperateStages()[i],result.bedCut()[i],result.wallCut()[i]);
                    double actual=result.wallCut()[i];
                    if(limits[0][i]+1e-8<limits[1][i] || limits[1][i]+1e-8<limits[2][i] || limits[2][i]+1e-8<actual)
                        throw new AssertionError("nonmonotone wall admission");
                    System.out.printf(java.util.Locale.ROOT,"WALL_LIMITS x=%d z=%d floor_stock_m=%.3f requested_m=%.6f exposed_m=%.6f stock_granted_m=%.6f final_m=%.6f%n",
                            gx*spacing,gz*spacing,input.bed()[i]-input.floor()[i],limits[0][i],limits[1][i],limits[2][i],actual);
                }
            System.out.println("CAP_PULSE_FINAL_OK");
            return;
        }
        if (key.equals("summit_slab_factorial")) {
            if(args.length>2 && args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=args.length==5?Integer.parseInt(args[2]):93;
            surveySummitSlab(recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,seed,model),
                    args.length==5?Integer.parseInt(args[3]):140,args.length==5?Integer.parseInt(args[4]):1020);
            return;
        }
        if (key.equals("horn_contact_survey") || key.equals("horn_contact_exits")) {
            // Reference world-surface elevations from the five v75 native receipts.
            for(int[] site:new int[][]{{77,-395,3038,808},{83,-376,2732,-16},{85,-472,2498,-8},
                    {86,-628,2618,-312},{106,-448,2603,436}}) {
                if(key.equals("horn_contact_exits") && args.length==5 && (site[0]!=Integer.parseInt(args[2])
                        || site[1]!=Integer.parseInt(args[3]) || site[3]!=Integer.parseInt(args[4]))) continue;
                var id=recommendedWorld(site[0]==83?ClimateTerrainDecisionDraft.ThermalZone.C:
                        ClimateTerrainDecisionDraft.ThermalZone.Dc,site[0],model);
                var terrain=new S2MacroPatchEngine(site[0],id);
                var rock=terrain.lithologyField();
                int x=site[1],y=site[2],z=site[3],contact=0;
                var centre=rock.prepareColumn(x,z);
                var upper=centre.sampleAt(y).rock();
                for(int d=1;d<=32;d++) if(centre.sampleAt(y-d).rock()!=upper) { contact=d; break; }
                if(contact==0) {
                    System.out.printf("HORN_CONTACT seed=%d rock=%s no_change_within_32m=true%n",site[0],upper);
                    continue;
                }
                var lower=centre.sampleAt(y-contact).rock();
                int observed=0,total=0,min=Integer.MAX_VALUE,max=Integer.MIN_VALUE;
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    total++;
                    var c=rock.prepareColumn(x+dx,z+dz);
                    for(int h=y+8;h>=y-40;h--) if(c.sampleAt(h+1).rock()==upper && c.sampleAt(h).rock()==lower) {
                        min=Math.min(min,h);max=Math.max(max,h);observed++;break;
                    }
                }
                System.out.printf("HORN_CONTACT seed=%d upper=%s lower=%s depth_from_reference_y=%d columns=%d/%d horizon_y=%d..%d%n",
                        site[0],upper,lower,contact,observed,total,min,max);
                if(key.equals("horn_contact_exits")) {
                    var control=terrain.withoutCirqueOccupation();
                    for(var e:List.of(control,terrain)) for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
                        if(dx==0 && dz==0) continue;
                        int h=y-contact,exit=0; boolean continuous=true;
                        for(int step=1;step*Math.hypot(dx,dz)<=40;step++) {
                            int u=x+step*dx,v=z+step*dz;
                            var c=rock.prepareColumn(u,v);
                            int next=Integer.MIN_VALUE;
                            // Do not jump across an unresolved contact to another rock band.
                            for(int offset:new int[]{0,-1,1,-2,2}) if(c.sampleAt(h+offset+1).rock()==upper
                                    && c.sampleAt(h+offset).rock()==lower) { next=h+offset;break; }
                            if(next==Integer.MIN_VALUE) {continuous=false;break;}
                            h=next;
                            if(e.projectColumn(u,v).top()<h+1) {exit=step;break;}
                        }
                        System.out.printf(java.util.Locale.ROOT,"CONTACT_EXIT seed=%d ice=%b direction=%d,%d resolved=%b exit_distance_m=%.2f drop_to_exit_m=%d%n",
                                site[0],e==terrain,dx,dz,continuous,exit==0?-1:exit*Math.hypot(dx,dz),exit==0?0:y-contact-h);
                    }
                }
            }
            return;
        }
        if (key.equals("retreat_fracture_control")) {
            var id=recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,78,model);
            var terrain=new S2MacroPatchEngine(78,id);
            int x=-392,z=1132;
            for(boolean damage:new boolean[]{true,false}) {
                var ice=damage?terrain:terrain.withoutFractureDamage();
                for(boolean occupied:new boolean[]{true,false}) {
                    var e=occupied?ice:ice.withoutCirqueOccupation();
                    int top=e.projectColumn(x,z).bedrockTop();
                    int[] radii=new int[3],walls=new int[3];
                    int k=0;
                    for(int[] site:new int[][]{{-504,1152,-480,1176},{-336,1152,-360,1128},{-216,1080,-240,1080}}) {
                        int dx=site[0]-x,dz=site[1]-z;
                        double run=Math.hypot(dx,dz);
                        radii[k]=-1;
                        for(int r=1;r<=Math.ceil(run);r++){
                            int h=e.projectColumn(x+(int)Math.round(r*dx/run),z+(int)Math.round(r*dz/run)).bedrockTop();
                            if(h>top) break;
                            if(top-h>=16){radii[k]=r;break;}
                        }
                        walls[k++]=e.projectColumn(site[2],site[3]).bedrockTop();
                    }
                    System.out.printf("FRACTURE_HOST damage=%b cirques=%b fixed_top=%d radii=%s walls=%s%n",
                            damage,occupied,top,java.util.Arrays.toString(radii),java.util.Arrays.toString(walls));
                }
            }
            return;
        }
        if (key.equals("retreat_wall_footprints")) {
            for(int[] site:new int[][]{{75,1032,936,912,1032,1032,912},
                    {78,-1152,840,-1176,696,-1056,864,-480,1176,-360,1128,-240,1080}}) {
                var id=recommendedWorld(site[0]==75?ClimateTerrainDecisionDraft.ThermalZone.C:
                        ClimateTerrainDecisionDraft.ThermalZone.Dc,site[0],model);
                var terrain=new S2MacroPatchEngine(site[0],id);
                var control=terrain.withoutCirqueOccupation();
                for(int k=1;k<site.length;k+=2) {
                    int x=site[k],z=site[k+1],spacing=CirqueWallHistory.SPACING;
                    int[] delta=new int[spacing*spacing];
                    for(int j=0;j<delta.length;j++){
                        int wx=x-spacing/2+j%spacing,wz=z-spacing/2+j/spacing;
                        delta[j]=control.projectColumn(wx,wz).bedrockTop()-terrain.projectColumn(wx,wz).bedrockTop();
                    }
                    java.util.Arrays.sort(delta);
                    var stats=java.util.Arrays.stream(delta).summaryStatistics();
                    System.out.printf(java.util.Locale.ROOT,"WALL_FOOTPRINT seed=%d centre=%d,%d samples=%d mean=%.3f median=%.1f lowered=%d raised=%d min=%d max=%d%n",
                            site[0],x,z,delta.length,stats.getAverage(),.5*(delta[delta.length/2-1]+delta[delta.length/2]),
                            java.util.Arrays.stream(delta).filter(v->v>0).count(),java.util.Arrays.stream(delta).filter(v->v<0).count(),
                            stats.getMin(),stats.getMax());
                }
            }
            return;
        }
        if (key.equals("retreat_wall_stages")) {
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, wall x, z (recommended Dc)");
            var id=recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc,Long.parseLong(args[2]),model);
            PeakBedrockStages.wallTransect(new S2MacroPatchEngine(id.seed(),id),Integer.parseInt(args[3]),Integer.parseInt(args[4]));
            return;
        }
        if (key.equals("retreat_host_profile") || key.equals("retreat_host_profile_c")) {
            if (S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(model)) verifySharedDepth();
            if (S2MacroPatchEngine.DIRECTED_WALL_PROJECTION_VERSION.equals(model)) verifyDirectedWallProjection();
            if(args.length!=5) throw new IllegalArgumentException("requires model, seed, x, z");
            int seed=Integer.parseInt(args[2]), x=Integer.parseInt(args[3]), z=Integer.parseInt(args[4]);
            var zone=key.endsWith("_c") ? ClimateTerrainDecisionDraft.ThermalZone.C : ClimateTerrainDecisionDraft.ThermalZone.Dc;
            var id=recommendedWorld(zone,seed,model);
            System.out.println("FULL_HOST_IDENTITY "+id);
            var terrain=new S2MacroPatchEngine(seed,id);
            int spacing=CirqueWallHistory.SPACING,cx=Math.floorDiv(x+spacing/2,spacing),cz=Math.floorDiv(z+spacing/2,spacing);
            int radius=CirqueSummitSources.WIDE_BASIN_RADIUS, half=SeededCirqueHistory.historyHalo(model)+radius;
            var rock=terrain.lithologyField();
            var valleys=new AntecedentValleyOperator(terrain.inheritedRelief(),rock,id);
            var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),id,
                    rock,cx-half,cz-half,2*half+1,()->{},valleys),id);
            var window=new SeededCirqueHistory.Window(cx-half,cz-half,input,SeededCirqueHistory.evolve(input,id,rock,cx-half,cz-half,()->{}));
            var control=terrain.withoutCirqueOccupation();
            java.util.function.IntBinaryOperator before=(u,v)->control.projectColumn(u,v).bedrockTop();
            java.util.function.IntBinaryOperator after=(u,v)->terrain.projectColumn(u,v).bedrockTop();
            for(var a:CirquePeakAnchors.find(window,half,half,1,1,terrain.inheritedRelief(),()->{})) {
                var faces=CirqueSummitSources.finePeakFaces(window,a,null,radius,CirqueSummitSources.RADIUS);
                var enclosing=CirqueSummitSources.enclosingFaces(faces);
                System.out.printf("FULL_RETREAT_HOST anchor=%d,%d basins=%d enclosing=%d%n",a.worldX(),a.worldZ(),faces.size(),enclosing.size());
                if(enclosing.isEmpty()) continue;
                var sampled=S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(model)?faces:enclosing;
                var candidate=new CirqueSummitSources.Candidate(a.worldX(),a.worldZ(),sampled);
                for(var f:sampled) System.out.printf(java.util.Locale.ROOT,"FULL_WALL toe=%d,%d wall=%d,%d receipt=%.3f grade=%.3f lowering=%d%n",
                        f.toeX(),f.toeZ(),f.wallX(),f.wallZ(),f.loss(),(after.applyAsInt(f.wallX(),f.wallZ())-after.applyAsInt(f.toeX(),f.toeZ()))/
                        Math.hypot(f.wallX()-f.toeX(),f.wallZ()-f.toeZ()),before.applyAsInt(f.wallX(),f.wallZ())-after.applyAsInt(f.wallX(),f.wallZ()));
                var profile=CirqueCrownProfile.measureWithSteepHeadwalls(candidate,before,after,true,
                        S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(model),()->{});
                System.out.println("FULL_PROFILE "+profile);
                if(profile.isPresent() && profile.get().hornFamily()) {
                    var p=profile.get();
                    surveyVariants(terrain,p.summitX(),p.summitZ(),8,p.variantKeys());
                }
                if (profile.isPresent()) {
                    var p=profile.get();
                    var refined=p.sides().stream().map(CirqueCrownProfile.Side::source)
                            .map(f->new CirqueSummitSources.Wall(f.toeX(),f.toeZ(),f.wallX(),f.wallZ(),f.loss(),
                                    Math.atan2(f.toeZ()-p.summitZ(),f.toeX()-p.summitX()))).toList();
                    profileToToes(new CirqueSummitSources.Candidate(p.summitX(),p.summitZ(),refined),before,after);
                } else {
                    int sx=a.worldX(),sz=a.worldZ(),h=after.applyAsInt(sx,sz),distance=0;
                    for(int dz=-24;dz<=24;dz++) for(int dx=-24;dx<=24;dx++) {
                        int v=after.applyAsInt(a.worldX()+dx,a.worldZ()+dz),d=dx*dx+dz*dz;
                        if(v>h || v==h && d<distance){sx=a.worldX()+dx;sz=a.worldZ()+dz;h=v;distance=d;}
                    }
                    var actual=new ArrayList<CirqueSummitSources.Wall>();
                    for(var f:sampled) actual.add(new CirqueSummitSources.Wall(f.toeX(),f.toeZ(),f.wallX(),f.wallZ(),f.loss(),
                            Math.atan2(f.toeZ()-sz,f.toeX()-sx)));
                    boolean edge=Math.max(Math.abs(sx-a.worldX()),Math.abs(sz-a.worldZ()))==24;
                    System.out.printf("NO_REFINED_PROFILE high=%d,%d y=%d censored=%b enclosing_at_high=%d%n",
                            sx,sz,h,edge,CirqueSummitSources.enclosingFaces(actual).size());
                    if(!edge) profileToToes(new CirqueSummitSources.Candidate(sx,sz,actual),before,after);
                }
            }
            return;
        }
        if (key.equals("screened_peak_sites")) {
            surveyScreenedPeakSites(model);
            return;
        }
        if (key.equals("summit_source_diagnostic") || key.equals("summit_profile_funnel")) {
            surveySummitSources(model, key.equals("summit_profile_funnel"), null, false);
            return;
        }
        if (key.equals("site_source_funnel") || key.equals("site_basin_scale")) {
            if (args.length != 5) throw new IllegalArgumentException(key + " requires model, seed, x, z");
            surveySummitSources(model, true, new int[]{Integer.parseInt(args[2]), Integer.parseInt(args[3]),
                    Integer.parseInt(args[4])}, key.equals("site_basin_scale"));
            return;
        }
        if (key.equals("site_joined_basin")) {
            if (args.length != 5) throw new IllegalArgumentException(key + " requires model, seed, x, z");
            surveyJoinedBasin(model,Integer.parseInt(args[2]),Integer.parseInt(args[3]),Integer.parseInt(args[4]));
            return;
        }
        if (key.equals("site_cold_sensitivity") || key.equals("site_season_sensitivity")
                || key.equals("site_present_season_sensitivity")) {
            if (args.length != 5) throw new IllegalArgumentException(key + " requires model, seed, x, z");
            surveySiteClimate(model, Integer.parseInt(args[2]), Integer.parseInt(args[3]), Integer.parseInt(args[4]),
                    !key.equals("site_cold_sensitivity"), key.equals("site_present_season_sensitivity") ? 0 : 6);
            return;
        }
        if (key.equals("host_valleys")) {
            surveyHostValleys(model);
            return;
        }
        if (key.equals("cirque_budget") || key.equals("cirque_budget_unit_melt")) {
            surveyCirqueBudget(model, key.equals("cirque_budget_unit_melt"));
            return;
        }
        if (key.equals("reference_surfaces") || key.equals("reference_without_cirques")) {
            for (int seed : new int[]{73,74}) {
                var terrain=engine(seed, model);
                boolean withoutCirques = key.equals("reference_without_cirques");
                if (withoutCirques) terrain = terrain.withoutCirqueOccupation();
                int centreX = seed==73 ? -2 : -240;
                String surface = withoutCirques ? "-without-cirques-peak-" : "-peak-";
                var output=java.nio.file.Path.of("build",model+surface+seed+".csv");
                try(var writer=java.nio.file.Files.newBufferedWriter(output)) {
                    for(int north=200;north>=-200;north-=2) {
                        for(int east=-200;east<=200;east+=2) {
                            if(east>-200) writer.write(",");
                            writer.write(Integer.toString(terrain.projectColumn(centreX+east,720-north).bedrockTop()));
                        }
                        writer.newLine();
                    }
                }
            }
            return;
        }
        if(key.equals("massif_teeth")) { surveyMassifs(model); return; }
        int searches=0;
        for (int seed : new int[]{73,74,75,76}) {
            var engine=engine(seed,model);
            var seen=new HashSet<Point>();
            int[] count=new int[3];
            for(int[] origin:origins(engine)) {
                int x=origin[0],z=origin[1],r=origin[2];
                var bounds=new S2ObservationSearch.Bounds(x-r,z-r,x+r,z+r);
                var result=S2ObservationSearch.searchLandform(engine,key,x,z,r,bounds,()->false,
                        key.equals("toothed_peak") ? crown->{
                            if(!seen.add(crown.summits().getFirst().summit())) return;
                            count[0]++;
                            if(crown.summits().size()>=3) count[1]++;
                            if(ToothedCrown.hasToothRow(crown)) count[2]++;
                        } : null);
                searches++;
                System.out.printf("CROWN_SURVEY seed=%d from=%d,%d status=%s cold=%d%n",seed,x,z,
                        result.status(),result.coldPatchesComputed());
                if(result.match().isEmpty()) continue;
                var m=result.match().orElseThrow();
                System.out.printf("STRUCTURE_WITNESS key=%s seed=%d anchor=%d,%d %s%n",key,seed,m.targetX(),m.targetZ(),m.detailSummary());
                return;
            }
            if(key.equals("toothed_peak"))
                System.out.printf("GEOMETRY_COUNTS seed=%d closed=%d three_or_more=%d elongated=%d%n",
                        seed,count[0],count[1],count[2]);
        }
        System.out.printf("NO_WITNESS key=%s searches=%d%n",key,searches);
    }

    private static void reportSavedBoulders(S2MacroPatchEngine engine, String xCoordinates, String zCoordinates) {
        int[] xs = java.util.Arrays.stream(xCoordinates.split(",", -1)).mapToInt(Integer::parseInt).toArray();
        int[] zs = java.util.Arrays.stream(zCoordinates.split(",", -1)).mapToInt(Integer::parseInt).toArray();
        if (xs.length != zs.length) throw new IllegalArgumentException("Expected paired X and Z coordinates");
        for (int i = 0; i < xs.length; i++) {
            int x = xs[i], z = zs[i], cx = x >> 4, cz = z >> 4, px = x >> 7, pz = z >> 7;
            var column = engine.projectColumn(x, z);
            int ground = column.siltTop();
            var patch = engine.macroPatch(px, pz);
            String material = "none";
            var anchors = new ArrayList<String>();
            if (!patch.isSpillwayKeepout(x >> 2, z >> 2)) {
                for (int oz = cz % 8 == 0 ? -1 : 0; oz <= (Math.floorMod(cz, 8) == 7 ? 1 : 0); oz++)
                    for (int ox = cx % 8 == 0 ? -1 : 0; ox <= (Math.floorMod(cx, 8) == 7 ? 1 : 0); ox++)
                        for (var mf : engine.macroPatch(px + ox, pz + oz).microforms()) {
                            if (mf.kind() != FrozenMacroPatch.PlannedMicroform.Kind.ROCKFALL_BOULDER
                                    || Math.abs(x - mf.anchorBlockX()) > mf.radiusX()
                                    || Math.abs(z - mf.anchorBlockZ()) > mf.radiusZ()
                                    || ground < mf.baseGroundY() - 6) continue;
                            double dx = (x - mf.anchorBlockX()) / (mf.radiusX() + .35);
                            double dz = (z - mf.anchorBlockZ()) / (mf.radiusZ() + .35);
                            if (dx*dx + dz*dz > 1) continue;
                            int top = Math.min(com.geolab.worldgen.height.TallWorldSpec.NATURAL_MAX_Y - 1,
                                    (int) StrictMath.floor(ground + (mf.radiusY() + .35) * StrictMath.sqrt(1 - dx*dx - dz*dz)));
                            if (top < ground) continue;
                            ground = top;
                            material = mf.clastRock().blockId();
                            anchors.add(mf.anchorBlockX() + ":" + mf.anchorBlockZ());
                        }
            }
            System.out.printf("SAVED_PEAK_BOULDER x=%d z=%d base_surface=%d planned_surface=%d material=%s anchors=%s%n",
                    x, z, column.top(), Math.max(column.top(), ground), material, anchors);
        }
    }

    private static void surveyFaceProjectionWitnesses(Integer onlySeed, String model) {
        record Witness(int seed, int x, int z, List<String> keys) {}
        int missing = 0, checked = 0;
        for (var s : List.of(new Witness(77, -395, 808, List.of("residual_polyhedral_peak")),
                new Witness(83, -376, -16, List.of("horn_symmetric")),
                new Witness(85, -472, -8, List.of("horn_symmetric", "tall_narrow_peak")),
                new Witness(86, -628, -312, List.of("low_stocky_peak", "residual_polyhedral_peak")),
                new Witness(106, -448, 436, List.of("horn_asymmetric", "tall_narrow_peak")))) {
            if (onlySeed != null && onlySeed != s.seed()) continue;
            var zone = s.seed() == 83 ? ClimateTerrainDecisionDraft.ThermalZone.C : ClimateTerrainDecisionDraft.ThermalZone.Dc;
            var id = recommendedWorld(zone, s.seed(), model);
            var engine = new S2MacroPatchEngine(s.seed(), id);
            var bounds = new S2ObservationSearch.Bounds(s.x() - 16, s.z() - 16, s.x() + 16, s.z() + 16);
            for (String key : s.keys()) {
                var result = S2ObservationSearch.searchLandform(engine, key, s.x() + .5, s.z() + .5, 16, bounds, () -> false);
                checked++;
                if (result.match().isPresent()) {
                    var m = result.match().orElseThrow();
                    System.out.printf("FACE_WITNESS seed=%d key=%s target=%d,%d,%d%n",
                            s.seed(), key, m.targetX(), m.targetY(), m.targetZ());
                } else {
                    missing++;
                    System.out.printf("FACE_NO_WITNESS seed=%d key=%s status=%s%n", s.seed(), key, result.status());
                }
            }
            for (var p : engine.horns().orElseThrow().within(bounds.minX(), bounds.minZ(), bounds.maxX(), bounds.maxZ(), () -> false)) {
                System.out.printf("FACE_PROFILE seed=%d x=%d z=%d labels=%s%n", s.seed(), p.summitX(), p.summitZ(), p.variantKeys());
                if (p.contourBand() != null) System.out.printf("FACE_CONTOUR_BAND seed=%d %s%n", s.seed(), p.contourBand());
                for (var side : p.sides()) {
                    var wall = side.source();
                    System.out.printf(java.util.Locale.ROOT,
                            "FACE_SIDE wall=%d,%d toe=%d,%d threshold_radius=%d->%d common_contour=%d->%d final_net_wall_loss=%d receipt_m=%.3f%n",
                            wall.wallX(), wall.wallZ(), wall.toeX(), wall.toeZ(), side.oldRadius(), side.radius(),
                            side.oldContourRadius(), side.contourRadius(), side.wallLowering(), wall.loss());
                }
            }
        }
        if (checked == 0) throw new IllegalArgumentException("No such acceptance seed: " + onlySeed);
        System.out.printf("FACE_WITNESS_SURVEY observations=%d missing=%d%n", checked, missing);
        if (S2MacroPatchEngine.hasLayeredRetreatTalus(model) && missing != 0)
            throw new AssertionError("Missing expected horn variants in the layered talus model: " + missing);
    }

    private static void verifyWallFaceBorders(WallFaceProjection.Mode mode, boolean contact) {
        int seed = 85;
        var id = recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc, seed,
                contact ? S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION : S2MacroPatchEngine.SHARED_EXPOSURE_VERSION);
        var engine = new S2MacroPatchEngine(seed, id);
        var solver = engine.solver();
        var original = solver.operators().stream().filter(CirquePatchOperator.class::isInstance)
                .map(CirquePatchOperator.class::cast).findFirst().orElseThrow();
        var cirques = contact ? original.contactTrial() : original;
        var ctx = new GeoOperator.Context(seed, id, () -> false);
        var patches = new ArrayList<FrozenMacroPatch>();
        // (-512, 0) crosses an ordinary macro boundary and a cirque tile boundary.
        for (int[] p : new int[][]{{-4, 0}, {-5, 0}, {-4, -1}}) {
            var w = new GeoStateWindow(p[0], p[1], solver.totalHalo4m());
            for (var stage : solver.operators()) {
                if (stage == original) {
                    if (contact) cirques.apply(w,ctx);
                    else cirques.applyFaceAlignedTrial(w,ctx,mode);
                }
                else stage.apply(w, ctx);
            }
            patches.add(FrozenMacroPatch.captureFromWindow(w, new byte[FrozenMacroPatch.CORE_AREA], List.of()));
        }
        var centre = patches.getFirst();
        var reference = engine.macroPatch(-4, 0);
        int changed = 0;
        for (int i = 0; i < FrozenMacroPatch.CORE_SIDE; i++) {
            int x = centre.minGridX(), z = centre.minGridZ();
            verifySharedSurface(centre, patches.get(1), x, z + i);
            verifySharedSurface(centre, patches.get(2), x + i, z);
            int index = centre.nodeIndex(x + i, z);
            if (centre.cutGlacial(index) != reference.cutGlacial(index)) changed++;
        }
        if (changed == 0) throw new AssertionError("No changed ice cut on the cirque tile border");
        var northStencil = cirques.faceCorrectionAtTile(-1, -1, () -> {}, mode);
        var southStencil = cirques.faceCorrectionAtTile(-1, 0, () -> {}, mode);
        int overlap = 0;
        for (int z = -15; z <= 15; z++) for (int x = -128; x <= -96; x++) {
            if (Double.doubleToLongBits(northStencil.rock(x, z)) != Double.doubleToLongBits(southStencil.rock(x, z)))
                throw new AssertionError("Locator projection depends on the ice tile at " + x + "," + z);
            overlap++;
        }
        System.out.printf("WALL_FACE_BORDERS_OK mode=%s seed=%d edges=2 nodes_per_edge=%d fields=10 changed_ice_border=%d locator_overlap=%d%n",
                contact ? "CONTACT" : mode, seed, FrozenMacroPatch.CORE_SIDE, changed, overlap);
    }

    private static void verifyConvexWeatherPipeline() {
        int seed = 86;
        var id = recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone.Dc, seed,
                S2MacroPatchEngine.SHARED_EXPOSURE_VERSION);
        var engine = new S2MacroPatchEngine(seed, id);
        var stages = new ArrayList<>(engine.solver().operators());
        stages.replaceAll(op -> op instanceof HillslopeWeatheringCreepOperator
                ? new HillslopeWeatheringCreepOperator(true, .04) : op);
        var solver = new MacroPatchSolver(stages);
        var ctx = new GeoOperator.Context(seed, id, () -> false);
        // Meeting point (-640, -384), next to a native stocky horn witness.
        var east = solver.solve(-5, -3, ctx, engine.inheritedRelief(), engine.lithologyField());
        var west = solver.solve(-6, -3, ctx, engine.inheritedRelief(), engine.lithologyField());
        var north = solver.solve(-5, -4, ctx, engine.inheritedRelief(), engine.lithologyField());
        int changed = 0;
        var control = engine.macroPatch(-5, -3);
        for (int i = 0; i < FrozenMacroPatch.CORE_SIDE; i++) {
            int gx = east.minGridX(), gz = east.minGridZ();
            verifySharedSurface(east, west, gx, gz + i);
            verifySharedSurface(east, north, gx + i, gz);
            if (!java.util.Arrays.equals(surfaceFields(east, east.nodeIndex(gx, gz + i)),
                    surfaceFields(control, control.nodeIndex(gx, gz + i)))) changed++;
        }
        if (changed == 0) throw new AssertionError("convex weather must affect the comparison border");
        System.out.printf("CONVEX_WEATHER_PIPELINE_BORDER_OK seed=%d edges=2 nodes_per_edge=%d fields=10 changed_west_edge=%d halo=%d%n",
                seed, FrozenMacroPatch.CORE_SIDE, changed, solver.totalHalo4m());
    }

    private static void verifySharedSurface(FrozenMacroPatch a, FrozenMacroPatch b, int gx, int gz) {
        float[] left = surfaceFields(a, a.nodeIndex(gx, gz));
        float[] right = surfaceFields(b, b.nodeIndex(gx, gz));
        if (!java.util.Arrays.equals(left, right))
            throw new AssertionError("different published surface at shared grid " + gx + "," + gz
                    + ": " + java.util.Arrays.toString(left) + " vs " + java.util.Arrays.toString(right));
    }

    private static float[] surfaceFields(FrozenMacroPatch patch, int i) {
        return new float[]{patch.zInitial(i), patch.zBedrock(i), patch.hRegolith(i), patch.hTalus(i),
                patch.hGlacialTill(i), patch.hAlluvialGravel(i), patch.hAlluvialSilt(i), patch.wSnow(i),
                patch.cutGlacial(i), patch.qDischarge(i)};
    }

    private static S2MacroPatchEngine engine(long seed, String model) {
        if (!S2MacroPatchEngine.hasCirques(model)) throw new IllegalArgumentException("requires peak history");
        return new S2MacroPatchEngine(seed,S2WorldNbt.prepare(seed,model,S2WorldNbt.generationIdentity(model)));
    }

    private static void surveyValleyFlow(String model) {
        CirqueIceFlowProbe.verify();
        surveyIceFlow(engine(74, model), -10, 72, 6);
        surveyIceFlow(engine(73, model), 0, 72, 6);
        var baseline = engine(73, model).worldIdentity();
        for (var climate : ClimateTerrainDecisionDraft.ThermalZone.values()) {
            if (climate == ClimateTerrainDecisionDraft.ThermalZone.AUTO) continue;
            for (var skeleton : ClimateTerrainDecisionDraft.MountainSkeleton.values()) {
                var draft = new ClimateTerrainDecisionDraft();
                draft.applyThermalZoneWithFallback(climate);
                draft.setSpawnLatitudeDeg(climate.recommendedLatitude());
                draft.setMoisture(climate.recommendedMoisture());
                draft.setSeasonality(climate.recommendedSeasonality());
                draft.setMountainSkeleton(skeleton);
                var identity = draft.toIdentity(baseline.seed(), model, baseline.generationIdentity(),
                        baseline.minY(), baseline.height());
                surveyIceFlow(new S2MacroPatchEngine(identity.seed(), identity), 0, 72, 6);
            }
        }
    }

    private static void surveyIceFlow(S2MacroPatchEngine terrain, int centreX, int radius, double cooling) {
        var identity = terrain.worldIdentity();
        if (!S2MacroPatchEngine.hasBasalThermalGate(identity.model()))
            throw new IllegalArgumentException("requires cold-stage temperature sampling");
        var valleys = new AntecedentValleyOperator(terrain.inheritedRelief(), terrain.lithologyField(), identity);
        int side = 2 * radius + 1, minX = centreX - radius, minZ = 30 - radius;
        int spacing = CirqueWallHistory.SPACING;
        int inset = 16;
        var input = SeededCirqueHistory.sample(terrain.inheritedRelief(), identity, terrain.lithologyField(),
                minX, minZ, side, () -> {}, valleys, cooling, RetreatGroundOperator::annualSnowMeltFromPositiveDegreeDays);
        double[] bed = input.bed().clone(), balance = new double[bed.length];
        int positive = 0, negative = 0;
        for (int z = 0; z < side; z++) {
            for (int x = 0; x < side; x++) {
                int i = z * side + x;
                double latitude = PlanetaryCoordinateSystem.effectiveLatitude((minX + x) * spacing, (minZ + z) * spacing,
                        identity.equatorZ(), identity.planetWaveSeed());
                double mean = input.coldMeanAtInitialBedC()[i];
                double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
                double moisture = L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass());
                balance[i] = RetreatGroundOperator.annualColdIceBalance(mean, amplitude, moisture);
                if (input.initialAlluvialSolid() != null)
                    bed[i] += input.initialAlluvialSolid()[i] / CirqueWallHistory.SOLID_FRACTION;
                if (x < inset || z < inset || x >= side - inset || z >= side - inset) continue;
                if (balance[i] > 0) positive++;
                if (balance[i] < 0) negative++;
            }
        }
        for (boolean transport : new boolean[]{false,true}) {
            var result = CirqueIceFlowProbe.evolve(side, bed, balance, transport);
            int ablationIce = 0, ablationMelt = 0, temperate = 0, borderIce = 0;
            double maxIce = 0, maxAblationIce = 0, maxMargin = Double.NEGATIVE_INFINITY, interiorMelt = 0;
            for (int z = 0; z < side; z++) {
                for (int x = 0; x < side; x++) {
                    int i = z * side + x;
                    double thickness = result.ice()[i];
                    if (thickness >= 1 && (x == 0 || z == 0 || x == side - 1 || z == side - 1)) borderIce++;
                    if (x < inset || z < inset || x >= side - inset || z >= side - inset) continue;
                    if (result.cumulativeMelt()[i] > 0) ablationMelt++;
                    interiorMelt += result.cumulativeMelt()[i];
                    if (thickness < 1) continue;
                    double rise = bed[i] - input.bed()[i] + thickness;
                    double margin = CirqueWallHistory.basalMarginC(input.coldMeanAtInitialBedC()[i], rise, thickness);
                    maxMargin = Math.max(maxMargin, margin);
                    maxIce = Math.max(maxIce, thickness);
                    if (margin >= 0) temperate++;
                    if (balance[i] < 0) {
                        ablationIce++;
                        maxAblationIce = Math.max(maxAblationIce, thickness);
                    }
                }
            }
            System.out.printf(java.util.Locale.ROOT,
                    "CIRQUE_ICE_FLOW seed=%d climate=%s skeleton=%s radius_m=%d cooling_c=%.0f flow=%b"
                            + " latitude_deg=%.1f moisture=%s accumulation_nodes=%d negative_balance_nodes=%d"
                            + " max_ice_m=%.2f ablation_ice_nodes=%d"
                            + " max_ablation_ice_m=%.2f ice_melt_nodes=%d ice_melt_m3=%.2f"
                            + " temperate_nodes=%d max_basal_margin_c=%.2f border_ice_nodes=%d%n",
                    identity.seed(), identity.climateThermalCode(), identity.landformSkeleton(), radius * spacing,
                    cooling, transport, identity.spawnLatitudeDeg(), identity.moistureClass(),
                    positive, negative, maxIce, ablationIce, maxAblationIce, ablationMelt,
                    interiorMelt * spacing * spacing, temperate, maxMargin, borderIce);
        }
    }

    private static void surveyColdStages(String model, boolean degreeDay) {
        if (!S2MacroPatchEngine.STRATIGRAPHIC_HEADWALL_VERSION.equals(model)
                && !S2MacroPatchEngine.hasDegreeDaySnow(model))
            throw new IllegalArgumentException("requires stratigraphic headwalls");
        for (int seed : new int[]{73,74}) {
            var terrain = engine(seed,model);
            var identity = terrain.worldIdentity();
            var relief = terrain.inheritedRelief();
            var rock = terrain.lithologyField();
            var valleys = new AntecedentValleyOperator(relief,rock,identity);
            int radius = 8, half = SeededCirqueHistory.historyHalo(model)+radius, side = 2*half+1;
            int minX = (seed==73 ? 0 : -10)-half, minZ = 30-half;
            for (double cooling : new double[]{0,3,6,9}) {
                var forcing = SeededCirqueHistory.sample(relief,identity,rock,minX,minZ,side,()->{},valleys,cooling,
                        degreeDay ? RetreatGroundOperator::annualSnowMeltFromPositiveDegreeDays : null);
                var input = SeededCirqueHistory.occupationStock(forcing,identity);
                var result = SeededCirqueHistory.evolve(input,identity,rock,minX,minZ,()->{});
                int occupied = 0, temperate = 0;
                double thickest = 0, margin = Double.NEGATIVE_INFINITY, maxWall = 0, maxBasal = 0;
                for (int z=half-radius; z<=half+radius; z++) {
                    for (int x=half-radius; x<=half+radius; x++) {
                        int i = z*side+x;
                        if (result.occupiedStages()[i] > 0) {
                            occupied++;
                            margin = Math.max(margin,result.maxBasalMarginC()[i]);
                        }
                        if (result.temperateStages()[i] > 0) temperate++;
                        thickest = Math.max(thickest,result.peakIce()[i]);
                        maxWall = Math.max(maxWall,result.wallCut()[i]);
                        maxBasal = Math.max(maxBasal,result.bedCut()[i]);
                    }
                }
                System.out.printf(java.util.Locale.ROOT,
                        "COLD_STAGE seed=%d melt=%s cooling_c=%.0f occupied=%d warm_bed=%d max_ice_m=%.2f"
                                + " max_basal_margin_c=%.2f max_wall_cut_m=%.2f max_bed_cut_m=%.2f%n",
                        seed,degreeDay ? "degree_day" : "summer_peak",cooling,occupied,temperate,thickest,margin,maxWall,maxBasal);
            }
        }
    }

    private static void surveyObservedCrowns() throws java.io.IOException {
        for (String name : List.of("matterhorn","dent-blanche")) {
            double[][] height = readObservedGrid(name);
            java.util.function.IntBinaryOperator rock = (x,z) -> {
                double u = 100+x*.5, v = 100+z*.5;
                int col = (int)Math.floor(u), row = (int)Math.floor(v);
                double east = u-col, south = v-row;
                return (int)Math.round((1-south)*((1-east)*height[row][col]+east*height[row][col+1])
                        + south*((1-east)*height[row+1][col]+east*height[row+1][col+1]));
            };
            var crown = LocalPeakCrown.at(0,0,rock,()->{});
            System.out.printf("OBSERVED_CROWN name=%s classified=%s summits=%d%n",
                    name,crown.isPresent(),crown.map(value->value.summits().size()).orElse(0));
            crown.ifPresent(value->value.summits().forEach(summit->System.out.printf("DEMSUMMIT %s %s%n",
                    summit.summit(),summit.mergeSaddle())));
        }
    }

    private static void surveyObservedShoulders() throws java.io.IOException {
        for (String name : List.of("matterhorn", "dent-blanche")) {
            double[][] height = readObservedGrid(name);
            java.util.function.IntBinaryOperator rock = (x,z) -> {
                double u = 100 + x * .5, v = 100 + z * .5;
                int col = (int) Math.floor(u), row = (int) Math.floor(v);
                double east = u - col, south = v - row;
                return (int) Math.round((1-south)*((1-east)*height[row][col]+east*height[row][col+1])
                        + south*((1-east)*height[row+1][col]+east*height[row+1][col+1]));
            };
            int hits = 0, steepHits = 0, trials = 0;
            try (var writer = java.nio.file.Files.newBufferedWriter(java.nio.file.Path.of("build", "shoulder-observed-" + name + ".csv"))) {
                writer.write("azimuth_deg,distance_m,x,z,central_drop12_m\n");
                for (int azimuth = 0; azimuth < 360; azimuth += 5) {
                    double ux = Math.sin(Math.toRadians(azimuth)), uz = -Math.cos(Math.toRadians(azimuth));
                    for (int distance = 24; distance <= 144; distance += 4) {
                        int x = (int) Math.round(ux * distance), z = (int) Math.round(uz * distance);
                        trials++;
                        if (HornShoulder.measure(x,z,ux,uz,rock,rock,List.of()).isEmpty()) continue;
                        int drop = rock.applyAsInt(x-(int)Math.round(ux*6), z-(int)Math.round(uz*6))
                                - rock.applyAsInt(x+(int)Math.round(ux*6), z+(int)Math.round(uz*6));
                        hits++;
                        if (drop > 8) steepHits++;
                        writer.write(String.format(java.util.Locale.ROOT, "%d,%d,%d,%d,%d%n", azimuth,distance,x,z,drop));
                    }
                }
            }
            System.out.printf("OBSERVED_CONVEX_TRANSITIONS name=%s trials=%d five_lane_candidates=%d central_drop_over_8m=%d%n",
                    name,trials,hits,steepHits);
        }
    }

    private static double[][] readObservedGrid(String name) throws java.io.IOException {
        var rows = java.nio.file.Files.readAllLines(java.nio.file.Path.of("build", "summit-observed-" + name + ".csv"));
        double[][] height = new double[201][];
        if (rows.size() != height.length) throw new IllegalArgumentException("requires 400 m extent at 2 m");
        for (int i = 0; i < height.length; i++) {
            height[i] = java.util.Arrays.stream(rows.get(i).split(",")).mapToDouble(Double::parseDouble).toArray();
            if (height[i].length != 201) throw new IllegalArgumentException("requires 201 samples per row");
        }
        return height;
    }

    private static void surveyObservedPeakAnchors() throws java.io.IOException {
        int spacing = CirqueWallHistory.SPACING;
        for (String name : List.of("matterhorn", "dent-blanche")) {
            double[][] height = readObservedGrid(name);
            double summit = height[100][100];
            double[] maxError = new double[2], totalError = new double[2], maxOffset = new double[2];
            int[] offCell = new int[2];
            int phases = 0;
            for (int oz = -10; oz <= 12; oz += 2) for (int ox = -10; ox <= 12; ox += 2) {
                phases++;
                int coarseX = 0, coarseZ = 0;
                double coarseY = height[100 + oz/2][100 + ox/2];
                for (int z = -2; z <= 2; z++) for (int x = -2; x <= 2; x++) {
                    double y = height[100 + (oz + spacing*z)/2][100 + (ox + spacing*x)/2];
                    if (y > coarseY) { coarseX = x; coarseZ = z; coarseY = y; }
                }
                int col = 100 + ox/2, row = 100 + oz/2;
                var fine = CirquePeakAnchors.select(-2,-2,5,5,
                        (x4,z4) -> height[row + 2*z4][col + 2*x4], () -> {}).stream()
                        .max(java.util.Comparator.comparingDouble(CirquePeakAnchors.Anchor::rockY)).orElseThrow();
                double[] tops = {coarseY, fine.rockY()};
                double[] offset = {Math.hypot(ox + spacing*coarseX, oz + spacing*coarseZ),
                        Math.hypot(ox + fine.worldX(), oz + fine.worldZ())};
                if (coarseX != 0 || coarseZ != 0) offCell[0]++;
                if (fine.nodeX() != 0 || fine.nodeZ() != 0) offCell[1]++;
                for (int i = 0; i < tops.length; i++) {
                    double error = summit - tops[i];
                    totalError[i] += error;
                    maxError[i] = Math.max(maxError[i], error);
                    maxOffset[i] = Math.max(maxOffset[i], offset[i]);
                }
            }
            System.out.printf(java.util.Locale.ROOT,
                    "OBSERVED_PEAK_ANCHORS name=%s phases=%d mean_top_loss_m=%.3f->%.3f max_top_loss_m=%.3f->%.3f"
                            + " max_offset_m=%.3f->%.3f different_owner=%d->%d%n",
                    name, phases, totalError[0]/phases, totalError[1]/phases, maxError[0], maxError[1],
                    maxOffset[0], maxOffset[1], offCell[0], offCell[1]);
        }
    }

    private static void surveySummitSources(String model, boolean funnel, int[] site, boolean basinScale) {
        int radius = site == null ? 12 : 0;
        var mode = CirqueSummitSources.modeFor(model);
        boolean compareFine = site != null && mode == CirqueSummitSources.SourceMode.PHASE_FLOW_BASINS;
        if (basinScale && !compareFine) throw new IllegalArgumentException("site_basin_scale requires phase flow");
        int history = SeededCirqueHistory.historyHalo(model), support = CirqueSummitSources.supportRadius(mode);
        int maxBasin = Math.min(42, (CirqueWallHistory.MAX_SIDE - 1) / 2 - history - 2);
        if (basinScale && maxBasin <= support) throw new IllegalArgumentException("no wider supported basin window");
        int half = history + (compareFine ? 2 : radius)
                + (basinScale ? maxBasin : Math.max(support,
                        CirqueSummitSources.supportRadius(CirqueSummitSources.SourceMode.CIRQUE_PROFILES)));
        int side = 2 * half + 1;
        int spacing = CirqueWallHistory.SPACING;
        for (int seed : site == null ? new int[]{73, 74} : new int[]{site[0]}) {
            var terrain = engine(seed, model);
            var identity = terrain.worldIdentity();
            var valleys = new AntecedentValleyOperator(terrain.inheritedRelief(), terrain.lithologyField(), identity);
            int[] near = {seed == 73 ? 0 : -10, 30};
            int[][] centres = site != null
                    ? new int[][]{{(int)Math.round(site[1] / (double)spacing), (int)Math.round(site[2] / (double)spacing)}}
                    : funnel ? new int[][]{near} : new int[][]{near, {32, -32}};
            for (int[] centre : centres) {
                int minX = centre[0] - half, minZ = centre[1] - half;
                var input = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(
                        terrain.inheritedRelief(), identity, terrain.lithologyField(), minX, minZ, side,
                        () -> {}, valleys), identity);
                var result = SeededCirqueHistory.evolve(input, identity, terrain.lithologyField(), minX, minZ, () -> {});
                var window = new SeededCirqueHistory.Window(minX, minZ, input, result);
                if (compareFine) {
                    var selected = CirquePeakAnchors.find(window,half-2,half-2,5,5,terrain.inheritedRelief(),()->{});
                    if (selected.isEmpty()) System.out.println("SUMMIT_SOURCE_FINE no interior 4m anchor");
                    for (var anchor : selected) {
                        reportFineSources(window,site,anchor,support,CirqueSummitSources.RADIUS);
                        if (basinScale) {
                            reportFineSources(window,site,anchor,maxBasin,CirqueSummitSources.RADIUS);
                            reportFineSources(window,site,anchor,maxBasin,16);
                        }
                    }
                }
                int summits = 0, withWall = 0, threeSectors = 0, candidates = 0, unresolved = 0;
                for (int z = half - radius; z <= half + radius; z++) {
                    for (int x = half - radius; x <= half + radius; x++) {
                        int centreIndex = z * side + x;
                        boolean summit = true;
                        for (int dz = -2; dz <= 2 && summit; dz++) for (int dx = -2; dx <= 2; dx++) {
                            if ((dx != 0 || dz != 0) && input.bed()[centreIndex + dz * side + dx] >= input.bed()[centreIndex])
                                summit = false;
                        }
                        if (!summit && site == null) continue;
                        if (summit) summits++;
                        if (site != null)
                            System.out.printf("SUMMIT_SOURCE_SITE anchor=%d,%d process_node=%d,%d local_maximum=%b%n",
                                    site[1], site[2], centre[0] * spacing, centre[1] * spacing, summit);
                        if (funnel) PeakCirqueFunnel.report(window, seed, x, z);
                        int sectors = 0;
                        for (int dz = -CirqueSummitSources.RADIUS; dz <= CirqueSummitSources.RADIUS; dz++) {
                            for (int dx = -CirqueSummitSources.RADIUS; dx <= CirqueSummitSources.RADIUS; dx++) {
                                if (dx * dx + dz * dz > CirqueSummitSources.RADIUS * CirqueSummitSources.RADIUS) continue;
                                int toe = centreIndex + dz * side + dx;
                                if (result.transportedIce()[toe] <= 0 || input.bed()[toe] >= input.bed()[centreIndex]) continue;
                                for (int vz = -1; vz <= 1; vz++) for (int ux = -1; ux <= 1; ux++) {
                                    if (ux == 0 && vz == 0 || dx * ux + dz * vz >= 0) continue;
                                    int wx = dx + ux, wz = dz + vz;
                                    if (wx * wx + wz * wz > CirqueSummitSources.RADIUS * CirqueSummitSources.RADIUS
                                            || input.bed()[centreIndex + wz * side + wx] >= input.bed()[centreIndex]
                                            || result.wallFromToe(toe, ux, vz) < 1) continue;
                                    double angle = Math.atan2(dz, dx) + Math.PI;
                                    int sector = Math.min(7, (int) (angle * 4 / Math.PI));
                                    sectors |= 1 << sector;
                                }
                            }
                        }
                        int sectorCount = Integer.bitCount(sectors);
                        if (sectorCount > 0) withWall++;
                        if (sectorCount >= 3) threeSectors++;
                        var found = CirqueSummitSources.find(window, x, z, 1, 1, mode);
                        var legacy = CirqueSummitSources.attachedWalls(window, x, z);
                        var profiles = CirqueSummitSources.profiledWalls(window, x, z);
                        var outlets = CirqueSummitSources.drainedWalls(window, x, z);
                        var faces = switch (mode) {
                            case CONNECTED_ICE -> legacy;
                            case LOCAL_OUTLETS -> outlets;
                            case CIRQUE_PROFILES -> profiles;
                            case DRAINAGE_BASINS, PHASE_FLOW_BASINS -> CirqueSummitSources.faces(window, x, z, mode);
                        };
                        if (!found.isEmpty()) candidates++;
                        if (sectorCount >= 3 && found.isEmpty()) unresolved++;
                        System.out.printf("SUMMIT_SOURCE seed=%d x=%d z=%d wall_sectors=%d ice_components=%d local_outlets=%d measured_profiles=%d selected_basins=%d angles=%s candidate=%b%n",
                                seed, (minX + x) * spacing, (minZ + z) * spacing, sectorCount, legacy.size(), outlets.size(), profiles.size(),
                                S2MacroPatchEngine.hasCirqueDrainageBasins(model) ? faces.size() : 0,
                                faces.stream().map(face -> Math.round(Math.toDegrees(face.angle()))).toList(), !found.isEmpty());
                        if (funnel) continue;
                        for (int dz = -CirqueSummitSources.RADIUS; dz <= CirqueSummitSources.RADIUS; dz++) {
                            var row = new StringBuilder();
                            for (int dx = -CirqueSummitSources.RADIUS; dx <= CirqueSummitSources.RADIUS; dx++) {
                                int i = centreIndex + dz * side + dx;
                                double height = input.bed()[i] - result.wallCut()[i] - result.bedCut()[i];
                                row.append(String.format(java.util.Locale.ROOT, " %+.0f/%.0f/%.1f",
                                        height - input.bed()[centreIndex], result.peakIce()[i], result.wallCut()[i]));
                            }
                            System.out.printf("SUMMIT_GRID seed=%d x=%d z=%d dz=%d height_delta/peak_ice/wall_cut=%s%n",
                                    seed, (minX + x) * spacing, (minZ + z) * spacing, dz, row);
                        }
                        compareIceWindows(input, result, x, z, seed, (minX + x) * spacing, (minZ + z) * spacing);
                    }
                }
                System.out.printf("SUMMIT_SOURCE_TOTAL seed=%d centre=%d,%d summits=%d wall=%d three_sectors=%d candidates=%d unresolved=%d%n",
                        seed, centre[0] * spacing, centre[1] * spacing, summits, withWall, threeSectors, candidates, unresolved);
            }
        }
    }

    private static void surveyJoinedBasin(String model, int seed, int x, int z) {
        var terrain = engine(seed,model);
        var identity = terrain.worldIdentity();
        var relief = terrain.inheritedRelief();
        var rock = terrain.lithologyField();
        var valleys = new AntecedentValleyOperator(relief,rock,identity);
        var operator = new CirquePatchOperator(relief,identity,rock,valleys);
        int spacing = CirqueWallHistory.SPACING;
        int gx = Math.floorDiv(x + spacing / 2,spacing), gz = Math.floorDiv(z + spacing / 2,spacing);
        int margin = SeededCirqueHistory.historyHalo(model) + CirqueSummitSources.WIDE_BASIN_RADIUS;
        int side = margin * 2 + 1;
        var input = SeededCirqueHistory.occupationStock(
                SeededCirqueHistory.sample(relief,identity,rock,gx-margin,gz-margin,side,()->{},valleys),identity);
        var result = SeededCirqueHistory.evolve(input,identity,rock,gx-margin,gz-margin,()->{});
        var direct = new SeededCirqueHistory.Window(gx-margin,gz-margin,input,result);
        var anchor = CirquePeakAnchors.find(direct,margin,margin,1,1,relief,()->{}).stream()
                .filter(p -> p.worldX() == x && p.worldZ() == z).findFirst().orElseThrow();
        var expected = CirqueSummitSources.finePeakFaces(direct,anchor,null,
                CirqueSummitSources.WIDE_BASIN_RADIUS,CirqueSummitSources.RADIUS);
        System.out.printf("JOINED_BASIN_DIRECT seed=%d x=%d z=%d sources=%s%n",seed,x,z,expected);
        var observation = operator.observeAroundPeak(anchor,()->{});
        int radius = CirqueSummitSources.WIDE_BASIN_RADIUS;
        var reference = CirqueObservationGrid.crop(direct,gx-radius,gz-radius,2*radius+1).window();
        var actual = CirqueObservationGrid.crop(observation,gx-radius,gz-radius,2*radius+1).window();
        var expectedFields = List.of(reference.input().bed(), reference.result().wallCut(),
                reference.result().bedCut(), reference.result().depositedSolid(),
                reference.result().remainingAlluvialSolid(), reference.result().transportedIce(),
                reference.result().wallByToeDirection());
        var actualFields = List.of(actual.input().bed(), actual.result().wallCut(), actual.result().bedCut(),
                actual.result().depositedSolid(), actual.result().remainingAlluvialSolid(),
                actual.result().transportedIce(), actual.result().wallByToeDirection());
        for (int field = 0; field < expectedFields.size(); field++)
            if (!java.util.Arrays.equals(expectedFields.get(field),actualFields.get(field)))
                throw new AssertionError("joined process field differs from independent solve: " + field);
        if (!java.util.Arrays.equals(reference.result().flowEvidence().flow(),actual.result().flowEvidence().flow())
                || !java.util.Arrays.equals(reference.result().flowEvidence().wallStages(),actual.result().flowEvidence().wallStages()))
            throw new AssertionError("joined process phase differs from independent solve");
        var joined = CirqueSummitSources.finePeakFaces(observation,anchor,null,radius,CirqueSummitSources.RADIUS);
        if (!expected.equals(joined)) throw new AssertionError("joined observation differs from independent solve: " + joined);
        if (seed == 74 && x == 172 && z == 68 && joined.size() != 1)
            throw new AssertionError("expected one joined cirque at the measured comparison site");
        long start = System.nanoTime();
        int ownerX = gx*spacing, ownerZ = gz*spacing;
        var candidates = operator.candidatesAt(ownerX,ownerZ,x-24,z-24,x+24,z+24,()->{});
        long millis = (System.nanoTime()-start)/1_000_000;
        start = System.nanoTime();
        if (!operator.candidatesAt(ownerX,ownerZ,x-24,z-24,x+24,z+24,()->{}).equals(candidates))
            throw new AssertionError("cached candidate query changed its result");
        long cachedMicros = (System.nanoTime()-start)/1_000;
        try {
            operator.candidatesAt(x,z,() -> { throw new java.util.concurrent.CancellationException(); });
            throw new AssertionError("cached candidate query ignored cancellation");
        } catch (java.util.concurrent.CancellationException expectedCancellation) {
            // Cancellation must also be honoured when the candidates are cached.
        }
        if (CirqueSummitSources.enclosingFaces(joined).isEmpty()
                && candidates.stream().anyMatch(p -> p.x()==x && p.z()==z))
            throw new AssertionError("one basin must not produce an enclosing horn");
        System.out.printf("JOINED_BASIN_OK seed=%d x=%d z=%d independent=%d enclosing=%d cells=%d fields=23"
                        + " tile_candidates=%d query_ms=%d cached_us=%d cancellation=true%n",
                seed,x,z,joined.size(),CirqueSummitSources.enclosingFaces(joined).size(),(2*radius+1)*(2*radius+1),
                candidates.size(),millis,cachedMicros);
    }

    private record ClimateTrial(String season, double cooling) {}

    private static void verifySharedDepth() {
        int[] offsets={1,6,5,4,-1,-6,-5,-4};
        for(int shallow:new int[]{0,4}) {
            int deep=(shallow+4)%8, a=8*(12-offsets[shallow])+shallow,b=8*(12-offsets[deep])+deep;
            double[] exposure=new double[200],edges=new double[200],wall=new double[25],demand=new double[25],load=new double[25];
            exposure[a]=1; exposure[b]=4; edges[a]=1; edges[b]=4; wall[12]=5;load[12]=.5;
            CirqueWallHistory.limitByFaceDepth(exposure,wall,demand,load,edges,offsets);
            if(Math.abs(edges[a]-.2)>1e-12 || Math.abs(edges[b]-3.8)>1e-12 || demand[12]!=4.5)
                throw new AssertionError("shared wall stock budget or competing-face order");
        }
        System.out.println("SHARED_DEPTH_OK");
    }

    private static void verifyDirectedWallProjection() {
        for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) {
            int norm=Math.abs(dx)+Math.abs(dz);
            if(norm==0) continue;
            double[] vx=new double[9],vz=new double[9];
            vx[4]=(double)dx/norm; vz[4]=(double)dz/norm;
            double sum=0, moment=0;
            for(int z=-6;z<6;z++) for(int x=-6;x<6;x++) {
                int j=3*(1+Math.floorDiv(z,6))+1+Math.floorDiv(x,6);
                double base=(1-Math.abs(x)/6.0)*(1-Math.abs(z)/6.0);
                double correction=CirquePatchOperator.directedCorrection(vx,vz,j,3,
                        Math.floorMod(x,6)/6.0,Math.floorMod(z,6)/6.0);
                if(base+correction < -1e-14 || x==0 && z==0 && correction!=0)
                    throw new AssertionError("invalid projected wall loss");
                sum+=base+correction;
                moment+=correction*(dx*x+dz*z);
            }
            if(Math.abs(sum-36)>1e-12 || moment<=0) throw new AssertionError("wall projection budget/direction");
        }
        System.out.println("DIRECTED_WALL_PROJECTION_OK directions=8 fine_area_cells=36");
    }

    private static void profileToToes(CirqueSummitSources.Candidate c, java.util.function.IntBinaryOperator before,
                                      java.util.function.IntBinaryOperator after) {
        int commonY=Math.min(before.applyAsInt(c.x(),c.z()),after.applyAsInt(c.x(),c.z()))-16;
        for (var f:c.walls()) for (var surface:List.of(before,after)) {
            int top=surface.applyAsInt(c.x(),c.z());
            for (boolean viaWall:new boolean[]{false,true}) {
                int[] xs=viaWall ? new int[]{c.x(),f.wallX(),f.toeX()} : new int[]{c.x(),f.toeX()};
                int[] zs=viaWall ? new int[]{c.z(),f.wallZ(),f.toeZ()} : new int[]{c.z(),f.toeZ()};
                double walked=0, crossing=Double.NaN, fixed=Double.NaN, wallDistance=Math.hypot(f.wallX()-c.x(),f.wallZ()-c.z());
                boolean higherBeforeCrossing=false;
                for(int j=1;j<xs.length;j++){
                    int dx=xs[j]-xs[j-1],dz=zs[j]-zs[j-1];
                    double length=Math.hypot(dx,dz);
                    int steps=(int)Math.ceil(length);
                    for(int i=1;i<=steps;i++){
                        double t=i/(double)steps;
                        int h=surface.applyAsInt(xs[j-1]+(int)Math.round(t*dx),zs[j-1]+(int)Math.round(t*dz));
                        if(Double.isNaN(fixed) && h<=commonY) fixed=walked+t*length;
                        if(Double.isNaN(crossing)){
                            higherBeforeCrossing|=h>top;
                            if(top-h>=16) crossing=walked+t*length;
                        }
                    }
                    walked+=length;
                }
                System.out.printf(java.util.Locale.ROOT,"TOE_PROFILE surface=%s toe=%d,%d via_wall=%b wall_distance=%.2f cutoff_path_m=%.2f higher_before=%b wall_drop=%d toe_drop=%d common_y=%d common_path_m=%.2f%n",
                        surface==after?"evolved":"control",f.toeX(),f.toeZ(),viaWall,wallDistance,crossing,
                        higherBeforeCrossing,top-surface.applyAsInt(f.wallX(),f.wallZ()),top-surface.applyAsInt(f.toeX(),f.toeZ()),commonY,fixed);
            }
        }
        var walls=c.walls().stream().sorted(java.util.Comparator.comparingDouble(CirqueSummitSources.Wall::angle)).toList();
        for(int j=0;j<walls.size();j++) {
            double start=walls.get(j).angle(),end=walls.get((j+1)%walls.size()).angle();
            if(end<=start) end+=2*Math.PI;
            for(int r:new int[]{16,32,64}) {
                int n=(int)Math.ceil((end-start)*r), first=0,last=0,high=Integer.MIN_VALUE,bx=0,bz=0;
                for(int i=0;i<=n;i++){
                    double ang=start+(end-start)*i/n;
                    int x=c.x()+(int)Math.round(r*Math.cos(ang)), z=c.z()+(int)Math.round(r*Math.sin(ang));
                    int h=after.applyAsInt(x,z);
                    if(i==0) first=h;
                    if(i==n) last=h;
                    if(h>high){ high=h;bx=x;bz=z; }
                }
                System.out.printf("INTERFACE_SECTION from_toe=%d,%d to_toe=%d,%d r=%d highest=%d,%d above_flanks=%d,%d%n",
                        walls.get(j).toeX(),walls.get(j).toeZ(),walls.get((j+1)%walls.size()).toeX(),
                        walls.get((j+1)%walls.size()).toeZ(),r,bx,bz,high-first,high-last);
            }
        }
    }

    private static void surveySnowSurface(S2MacroPatchEngine terrain,int x,int z) {
        var id=terrain.worldIdentity();
        var rock=terrain.lithologyField();
        var valleys=new AntecedentValleyOperator(terrain.inheritedRelief(),rock,id);
        int spacing=CirqueWallHistory.SPACING, cx=(int)Math.round(x/(double)spacing),cz=(int)Math.round(z/(double)spacing);
        for(int half:new int[]{64,96}) {
            int side=2*half+1,centre=half*side+half;
            var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),id,
                    rock,cx-half,cz-half,side,()->{},valleys),id);
            for(boolean surface:new boolean[]{false,true}) {
                CirqueWallHistory.IcePulseObserver observer=(pulse,before,r)-> {
                    if (pulse!=0 && pulse!=7) return;
                    double e=0;
                    for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64)
                        for(int d=0;d<8;d++) e+=r.exposedFaceMetreYears()[8*(centre+dz*side+dx)+d];
                    System.out.printf(java.util.Locale.ROOT,"SNOW_SURFACE half=%d ice_surface=%b year=%d crest_node_ice_m=%.3f retained_last_substep_mwe_per_year=%.4f wall_exposure_m_years=%.1f%n",
                            half,surface,(pulse+1)*40,r.ice()[centre],r.snow().retainedWater()[centre],e);
                };
                var result=SeededCirqueHistory.evolve(input,id,rock,cx-half,cz-half,()->{},6,0,5,observer,surface);
                var window=new SeededCirqueHistory.Window(cx-half,cz-half,input,result);
                for(var anchor:CirquePeakAnchors.find(window,half-2,half-2,5,5,terrain.inheritedRelief(),()->{})) {
                    var faces=CirqueSummitSources.finePeakFaces(window,anchor,null,CirqueSummitSources.WIDE_BASIN_RADIUS,CirqueSummitSources.RADIUS);
                    System.out.printf("SNOW_SURFACE_BASINS anchor=%d,%d half=%d ice_surface=%b toes=%s enclosing=%d%n",
                            anchor.worldX(),anchor.worldZ(),half,surface,faces.stream().map(f->f.toeX()+","+f.toeZ()).toList(),CirqueSummitSources.enclosingFaces(faces).size());
                }
            }
        }
    }

    private static void surveySavedDuration(S2MacroPatchEngine terrain, int x, int z) {
        var id = terrain.worldIdentity();
        int spacing = CirqueWallHistory.SPACING;
        int cx = (int)Math.round(x/(double)spacing), cz = (int)Math.round(z/(double)spacing);
        var rock = terrain.lithologyField();
        var valleys = new AntecedentValleyOperator(terrain.inheritedRelief(), rock, id);
        for (int half : new int[]{64,96}) {
            int side = 2*half+1;
            var in = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(), id,
                    rock, cx-half, cz-half, side, ()->{}, valleys), id);
            for (int extra : new int[]{0,16,56}) for (double dt : new double[]{5,2.5}) {
                CirqueWallHistory.IcePulseObserver observer = half == 96 && extra == 56
                        ? (pulse, before, after) -> reportRegionalBudget(side, half, pulse, dt, before, after) : null;
                var r = SeededCirqueHistory.evolve(in,id,rock,cx-half,cz-half,()->{},6,extra,dt,observer);
                if ((extra == 0) != (r.flowEvidence() != null)) throw new AssertionError("phase receipts");
                int warm = 0, n = 0;
                double wall = 0, basal = 0, peakIce = 0, west = 0;
                for (int dz=-16; dz<=16; dz++) for (int dx=-16; dx<=16; dx++) {
                    if (dx*dx+dz*dz>256) continue;
                    int i=(half+dz)*side+half+dx;
                    wall+=r.wallCut()[i]; basal+=r.bedCut()[i];
                    if (dx<0) west+=r.wallCut()[i];
                    if (r.temperateStages()[i]>0) warm++;
                    peakIce=Math.max(peakIce,r.peakIce()[i]); n++;
                }
                if (!Double.isFinite(wall+basal+peakIce)) throw new AssertionError("non-finite duration survey");
                System.out.printf(java.util.Locale.ROOT,
                        "BOUNDED_DURATION seed=%d centre=%d,%d half_m=%d years=%d ice_step_years=%.1f nodes=%d warm=%d peak_ice_m=%.3f wall_m3=%.1f western_wall_m3=%.1f bed_m3=%.1f%n",
                        id.seed(),x,z,half*spacing,(8+extra)*40,dt,n,warm,peakIce,wall*spacing*spacing,
                        west*spacing*spacing,basal*spacing*spacing);
            }
        }
    }

    private static void reportRegionalBudget(int side, int half, int pulse, double dt, double[] before,
                                             CirqueIceTransport.Result result) {
        if (pulse != 0 && pulse != 7 && pulse != 23 && pulse != 59 && pulse != 63) return;
        int[] east = {1,0,-1,0}, south = {0,1,0,-1};
        double stored = 0, change = 0, incoming = 0, outgoing = 0, exposed = 0;
        int exposedToes = 0;
        for (int z=-16; z<=16; z++) for (int x=-16; x<=16; x++) {
            if (x*x+z*z > 256) continue;
            int node = (half+z)*side+half+x;
            stored += result.ice()[node];
            change += result.ice()[node]-before[node];
            boolean any = false;
            for (int d=0; d<8; d++) {
                double e = result.exposedFaceMetreYears()[8*node+d];
                any |= e > 0;
                exposed += e;
            }
            if (any) exposedToes++;
            for (int d=0; d<4; d++) {
                int xx=x+east[d], zz=z+south[d];
                if (xx*xx+zz*zz <= 256) continue;
                outgoing+=result.outgoing()[4*node+d];
                int other=(half+zz)*side+half+xx;
                incoming+=result.outgoing()[4*other+(d+2)%4];
            }
        }
        double area=CirqueWallHistory.SPACING*CirqueWallHistory.SPACING;
        System.out.printf(java.util.Locale.ROOT,"PEAK_ICE_BUDGET years_end=%d dt=%.1f stored_m3=%.0f change_m3=%.0f in_m3=%.0f out_m3=%.0f inferred_surface_net_m3=%.0f exposed_toes=%d exposure_m_years=%.1f%n",
                (pulse+1)*40,dt,stored*area,change*area,incoming*area,outgoing*area,(change+outgoing-incoming)*area,exposedToes,exposed);
    }

    private static void surveySiteClimate(String model, int seed, int x, int z, boolean compareSeasons, double seasonCooling) {
        if (!S2MacroPatchEngine.hasFineInheritedRidges(model))
            throw new IllegalArgumentException("requires fine peak observations");
        if (compareSeasons && !S2MacroPatchEngine.hasSeasonalCirqueSnow(model))
            throw new IllegalArgumentException("requires seasonal snowfall");
        var terrain = engine(seed, model);
        var trials = compareSeasons ? List.of(new ClimateTrial("w", seasonCooling), new ClimateTrial("f", seasonCooling),
                new ClimateTrial("s", seasonCooling))
                : List.of(new ClimateTrial("f", 6), new ClimateTrial("f", 3), new ClimateTrial("f", 0));
        surveySiteClimate(terrain, x, z, trials);
    }

    private static void surveySiteClimate(S2MacroPatchEngine terrain, int x, int z, List<ClimateTrial> trials) {
        var rock = terrain.lithologyField();
        var baseline = terrain.worldIdentity();
        String model = baseline.model();
        long seed = baseline.seed();
        // The antecedent valley forcing reads annual moisture, not snowfall seasonality.
        var valleys = new AntecedentValleyOperator(terrain.inheritedRelief(), rock, baseline);
        int spacing = CirqueWallHistory.SPACING, radius = CirqueSummitSources.WIDE_BASIN_RADIUS;
        int nodeX = (int) Math.round(x / (double) spacing), nodeZ = (int) Math.round(z / (double) spacing);
        int half = SeededCirqueHistory.historyHalo(model) + radius + 3;
        int minX = nodeX - half, minZ = nodeZ - half, side = 2 * half + 1;
        Runnable checkpoint = () -> {};
        for (var trial : trials) {
            double cooling = trial.cooling();
            var identity = S2WorldNbt.prepare(seed, model, baseline.generationIdentity(), baseline.poleDistanceMetres(),
                    baseline.spawnLatitudeDeg(), baseline.equatorZ(), baseline.planetWaveSeed(), baseline.climateThermalCode(),
                    baseline.moistureClass(), trial.season(), baseline.terrainBelt(), baseline.landformSkeleton(),
                    baseline.regionalMinY(), baseline.regionalMaxY());
            var input = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),
                    identity, rock, minX, minZ, side, checkpoint, valleys, cooling,
                    RetreatGroundOperator::annualSnowMeltFromPositiveDegreeDays), identity);
            var result = SeededCirqueHistory.evolve(input, identity, rock, minX, minZ, checkpoint, cooling);
            int nodes = 0, occupied = 0, warm = 0, bedCut = 0;
            double maxIce = 0, maxWall = 0, maxBed = 0, maxMargin = Double.NEGATIVE_INFINITY, peakIceSum = 0;
            for (int dz = -16; dz <= 16; dz++) for (int dx = -16; dx <= 16; dx++) {
                if (dx * dx + dz * dz > 16 * 16) continue;
                nodes++;
                int i = (half + dz) * side + half + dx;
                if (result.occupiedStages()[i] > 0) {
                    occupied++;
                    maxMargin = Math.max(maxMargin, result.maxBasalMarginC()[i]);
                }
                if (result.temperateStages()[i] > 0) warm++;
                if (result.bedCut()[i] > 0) bedCut++;
                maxIce = Math.max(maxIce, result.peakIce()[i]);
                peakIceSum += result.peakIce()[i];
                maxWall = Math.max(maxWall, result.wallCut()[i]);
                maxBed = Math.max(maxBed, result.bedCut()[i]);
            }
            System.out.printf(java.util.Locale.ROOT, "SITE_CLIMATE_SENSITIVITY model=%s seed=%d x=%d z=%d season=%s cooling_c=%.1f"
                    + " years=320 radius_m=384 occupied=%d warm=%d basal_cut_nodes=%d max_ice_m=%.3f mean_peak_ice_m=%.3f"
                    + " max_wall_m=%.6f max_bed_m=%.6f max_basal_margin_c=%.5f%n", model, seed, x, z,
                    trial.season(), cooling, occupied, warm, bedCut, maxIce, peakIceSum / nodes, maxWall, maxBed, maxMargin);
            var window = new SeededCirqueHistory.Window(minX, minZ, input, result);
            var anchors = CirquePeakAnchors.find(window, half - 2, half - 2, 5, 5, terrain.inheritedRelief(), checkpoint);
            if (anchors.isEmpty()) System.out.println("SITE_CLIMATE_SENSITIVITY no interior fine summit");
            for (var anchor : anchors) {
                reportFineSources(window, seed, x, z, anchor, radius, CirqueSummitSources.RADIUS);
                reportFineSources(window, seed, x, z, anchor, radius, 16);
            }
        }
    }

    private static void reportFineSources(SeededCirqueHistory.Window window, int[] site,
                                          CirquePeakAnchors.Anchor anchor, int basin, int toes) {
        reportFineSources(window, site[0], site[1], site[2], anchor, basin, toes);
    }

    private static void reportFineSources(SeededCirqueHistory.Window window, long seed, int x, int z,
                                          CirquePeakAnchors.Anchor anchor, int basin, int toes) {
        int spacing = CirqueWallHistory.SPACING;
        var probe = new CirqueSummitSources.BasinProbe();
        var faces = CirqueSummitSources.finePeakFaces(window,anchor,probe,basin,toes);
        System.out.printf(java.util.Locale.ROOT,
                "SUMMIT_SOURCE_FINE seed=%d anchor=%d,%d fine=%d,%d rock_y=%.2f"
                        + " basin_m=%d toe_m=%d steep_receipts=%d basin_outlets=%d"
                        + " independent=%d enclosing=%d rejected=%s%n",
                seed,x,z,anchor.worldX(),anchor.worldZ(),anchor.rockY(),
                spacing*basin,spacing*toes,probe.steepCreditedFaces,probe.geometryOutlets,faces.size(),
                CirqueSummitSources.enclosingFaces(faces).size(),probe.rejected);
        System.out.printf("WALL_SECTORS order=E,SE,S,SW,W,NW,N,NE steep=%s supported=%s independent=%s disconnected_pairs=%d%n",
                java.util.Arrays.toString(probe.steepBySector), java.util.Arrays.toString(probe.supportedBySector),
                faces.stream().map(f -> f.toeX()+","+f.toeZ()+":"+CirqueSummitSources.BasinProbe.sector(f)).toList(),
                probe.disconnectedFaceOutletPairs);
        if (toes == CirqueSummitSources.RADIUS && basin == CirqueSummitSources.WIDE_BASIN_RADIUS)
            compareOutletRoutes(window, anchor, basin, toes);
    }

    private static void compareOutletRoutes(SeededCirqueHistory.Window w, CirquePeakAnchors.Anchor anchor,
                                            int radius, int toes) {
        int side = radius * 2 + 1, spacing = CirqueWallHistory.SPACING;
        int minX = anchor.nodeX() - radius, minZ = anchor.nodeZ() - radius;
        var walls = CirqueSummitSources.finePeakFaces(w, anchor, null, radius, toes, true);
        var input = w.input();
        var out = w.result();
        for (boolean evolved : new boolean[]{false, true}) {
            double[] surface = new double[side*side];
            for (int i = 0; i < surface.length; i++) {
                int j = (minZ+i/side-w.minNodeZ())*input.side()+minX+i%side-w.minNodeX();
                double initialSolid = input.initialAlluvialSolid() == null ? 0 : input.initialAlluvialSolid()[j];
                surface[i] = evolved ? input.bed()[j]-out.wallCut()[j]-out.bedCut()[j]
                        +(out.remainingAlluvialSolid()[j]+out.depositedSolid()[j])/CirqueWallHistory.SOLID_FRACTION
                        : input.bed()[j]+initialSolid/CirqueWallHistory.SOLID_FRACTION;
            }
            var drainage = new CirqueDrainageBasins(side, spacing, surface);
            var seen = new HashSet<Integer>();
            for (var wall : walls) {
                int toe = (Math.floorDiv(wall.toeZ(),spacing)-minZ)*side+Math.floorDiv(wall.toeX(),spacing)-minX;
                if (!seen.add(toe)) continue;
                var rejects = new java.util.EnumMap<CirqueDrainageBasins.Rejection,Integer>(CirqueDrainageBasins.Rejection.class);
                int valid = 0, maxGentle = 0;
                double maxFill = 0;
                int deepest = toe;
                for (int m = drainage.downstream(toe); m >= 0; m = drainage.downstream(m)) {
                    double fill = drainage.routingElevation(m)-surface[m];
                    if (fill > maxFill) {
                        maxFill = fill;
                        deepest = m;
                    }
                    if ((wall.toeX()-anchor.worldX())*(m%side-toe%side)
                            +(wall.toeZ()-anchor.worldZ())*(m/side-toe/side) <= 0) continue;
                    var measured = drainage.measure(m, null, reason -> rejects.merge(reason,1,Integer::sum));
                    if (measured != null) {
                        valid++;
                        maxGentle = Math.max(maxGentle, measured.floor().cardinality());
                    }
                }
                System.out.printf(java.util.Locale.ROOT, "TOE_ROUTE state=%s toe=%d,%d sector=%d geometry_outlets=%d max_valid_floor_cells=%d max_route_fill_m=%.2f deepest=%d,%d rejects=%s%n",
                        evolved ? "evolved" : "initial",wall.toeX(),wall.toeZ(),
                        CirqueSummitSources.BasinProbe.sector(wall),valid,maxGentle,maxFill,
                        (minX+deepest%side)*spacing,(minZ+deepest/side)*spacing,rejects);
            }
        }
    }

    private static void compareIceWindows(CirqueWallHistory.Input input, CirqueWallHistory.Result formal,
                                          int x, int z, int seed, int worldX, int worldZ) {
        int[] radii = {16, 24};
        CirqueIceFlowProbe.Result[] runs = new CirqueIceFlowProbe.Result[radii.length];
        for (int run = 0; run < radii.length; run++) {
            int radius = radii[run], side = 2 * radius + 1;
            double[] bed = new double[side * side], balance = new double[bed.length];
            for (int dz = -radius; dz <= radius; dz++) for (int dx = -radius; dx <= radius; dx++) {
                int from = (z + dz) * input.side() + x + dx;
                int to = (dz + radius) * side + dx + radius;
                bed[to] = input.bed()[from] + input.initialAlluvialSolid()[from] / CirqueWallHistory.SOLID_FRACTION;
                balance[to] = (input.coldIce()[from] - input.coldAblation()[from]) / RetreatGroundOperator.COLD_PULSE_YEARS;
            }
            runs[run] = CirqueIceFlowProbe.evolve(side, bed, balance, true);
        }
        double maxDifference = 0, maxProbe = 0, maxFormal = 0;
        int warmProbe = 0;
        for (int dz = -8; dz <= 8; dz++) for (int dx = -8; dx <= 8; dx++) {
            int i = (z + dz) * input.side() + x + dx;
            double small = runs[0].ice()[(dz + radii[0]) * (2 * radii[0] + 1) + dx + radii[0]];
            double large = runs[1].ice()[(dz + radii[1]) * (2 * radii[1] + 1) + dx + radii[1]];
            maxDifference = Math.max(maxDifference, Math.abs(small - large));
            maxProbe = Math.max(maxProbe, large);
            maxFormal = Math.max(maxFormal, formal.peakIce()[i]);
            double rise = input.initialAlluvialSolid()[i] / CirqueWallHistory.SOLID_FRACTION + large;
            if (large > 0 && CirqueWallHistory.basalMarginC(input.coldMeanAtInitialBedC()[i], rise, large) >= 0)
                warmProbe++;
        }
        System.out.printf(java.util.Locale.ROOT,
                "SUMMIT_ICE_WINDOWS seed=%d x=%d z=%d inner_nodes=289 radii_m=384,576 max_delta_m=%.6f probe_max_m=%.2f formal_peak_max_m=%.2f probe_warm_nodes=%d residual_small=%.9f residual_large=%.9f%n",
                seed, worldX, worldZ, maxDifference, maxProbe, maxFormal, warmProbe,
                runs[0].residual(), runs[1].residual());
    }

    private static void surveyIceSteps(String model) {
        for (int seed : new int[]{73,74}) {
            var terrain = engine(seed, model);
            var identity = terrain.worldIdentity();
            int side = 49;
            var input = SeededCirqueHistory.sample(terrain.inheritedRelief(), identity, terrain.lithologyField(),
                    (seed == 73 ? 0 : -10) - 24, 30 - 24, side, () -> {});
            double[] balance = new double[side * side];
            for (int i = 0; i < balance.length; i++)
                balance[i] = (input.coldIce()[i] - input.coldAblation()[i]) / RetreatGroundOperator.COLD_PULSE_YEARS;
            var reference = CirqueIceFlowProbe.evolve(side, input.bed(), balance, true, .125);
            for (double step : new double[]{5,2.5,1.25,.625,.25}) {
                var run = CirqueIceFlowProbe.evolve(side, input.bed(), balance, true, step);
                double maxDelta = 0;
                for (int z = 16; z <= 32; z++) for (int x = 16; x <= 32; x++) {
                    int i = z * side + x;
                    maxDelta = Math.max(maxDelta, Math.abs(run.ice()[i] - reference.ice()[i]));
                }
                System.out.printf(java.util.Locale.ROOT,
                        "ICE_STEP seed=%d years=%.3f max_delta_m=%.9f max_ice_m=%.3f residual=%.9f%n",
                        seed, step, maxDelta, java.util.Arrays.stream(run.ice()).max().orElse(0), run.residual());
            }
        }
    }

    private static void surveyTransportSteps(String model) {
        for (int seed : new int[]{73,74}) {
            var terrain = engine(seed, model);
            var identity = terrain.worldIdentity();
            var valleys = S2MacroPatchEngine.hasAntecedentValleys(model)
                    ? new AntecedentValleyOperator(terrain.inheritedRelief(), terrain.lithologyField(), identity) : null;
            // Each split step reads up to three nodes per axis, including the
            // transverse gradient. Add the snow-routing halo and central radius.
            int half = 8 + 3 * 64 + CirqueSnowRedistribution.HALO + 1, side = 2 * half + 1;
            int minX = (seed == 73 ? 0 : -10) - half, minZ = 30 - half;
            var input = SeededCirqueHistory.sample(terrain.inheritedRelief(), identity, terrain.lithologyField(),
                    minX, minZ, side, () -> {}, valleys);
            input = SeededCirqueHistory.occupationStock(input, identity);
            double[] surface = input.bed().clone();
            for (int i = 0; i < surface.length; i++)
                surface[i] += input.initialAlluvialSolid()[i] / CirqueWallHistory.SOLID_FRACTION;
            var reference = productionIceStage(input, surface, identity, minX, minZ, .625);
            for (double step : new double[]{5,2.5,1.25}) {
                var run = productionIceStage(input, surface, identity, minX, minZ, step);
                double maxDelta = 0, maxIce = 0, maxMargin = Double.NEGATIVE_INFINITY;
                int warm = 0;
                for (int z = half - 8; z <= half + 8; z++) for (int x = half - 8; x <= half + 8; x++) {
                    int i = z * side + x;
                    maxDelta = Math.max(maxDelta, Math.abs(run.ice()[i] - reference.ice()[i]));
                    maxIce = Math.max(maxIce, run.peakIce()[i]);
                    if (!Double.isNaN(run.maxBasalMarginC()[i]))
                        maxMargin = Math.max(maxMargin, run.maxBasalMarginC()[i]);
                    if (run.maxBasalMarginC()[i] >= 0) warm++;
                }
                System.out.printf(java.util.Locale.ROOT,
                        "TRANSPORT_STEP model=%s stage=0 duration_years=40 seed=%d years=%.3f max_delta_m=%.6f max_ice_m=%.3f"
                                + " warm_nodes=%d max_basal_margin_c=%.3f limited_fraction=%.6f residual=%.9g%n",
                        model, seed, step, maxDelta, maxIce, warm, maxMargin, run.limitedFraction(), run.residual());
            }
        }
    }

    private static CirqueIceTransport.Result productionIceStage(CirqueWallHistory.Input input, double[] surface,
            S2WorldNbt.Identity identity, int minX, int minZ, double stepYears) {
        int n = surface.length;
        String model = identity.model();
        double[] ice = new double[n];
        var climate = S2MacroPatchEngine.hasTransientCirqueClimate(model)
                ? SeededCirqueHistory.stageClimate(input, identity, minX, minZ, () -> {}) : null;
        var stage = climate == null ? input : climate.beginStage(0, input.bed(), surface, ice);
        var heat = S2MacroPatchEngine.hasIceHeatHistory(model)
                ? new CirqueIceHeat(n, S2MacroPatchEngine.hasIceStrainHeating(model),
                        S2MacroPatchEngine.hasThermalIceFlow(model)) : null;
        if (heat != null) heat.beginPhase();
        var debris = S2MacroPatchEngine.hasIceCargo(model) ? new CirqueIceDebris(n) : null;
        var basalWork = S2MacroPatchEngine.hasCausalBasalAbrasion(model)
                ? new CirqueBasalWork(input.side(), input.floor(), input.initialAlluvialSolid().clone(),
                        new double[n], new double[n], new double[n], 2.4) : null;
        if (basalWork != null) basalWork.beginStage();
        return CirqueIceTransport.evolveSplitMobility(stage, surface, ice, stepYears, minX, minZ,
                input.bed(), S2MacroPatchEngine.hasVectorIceFlux(model),
                S2MacroPatchEngine.hasTransientMargins(model), heat, debris,
                climate != null && climate.updatesEachIceStep() ? climate : null, 0, basalWork, () -> {});
    }

    private static void surveyReferenceCandidates(String model) {
        for (int seed : new int[]{73,74})
            surveyVariants(engine(seed,model), seed == 73 ? -2 : -240, 720, 96);
    }

    private static void surveyVariantClimates(String model) {
        for (var climate : List.of(ClimateTerrainDecisionDraft.ThermalZone.Do,
                ClimateTerrainDecisionDraft.ThermalZone.B)) {
            for (var skeleton : List.of(ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE,
                    ClimateTerrainDecisionDraft.MountainSkeleton.FAULT_BLOCK_ESCARPMENT)) {
                var draft = new ClimateTerrainDecisionDraft();
                draft.applyThermalZoneWithFallback(climate);
                draft.setSpawnLatitudeDeg(climate.recommendedLatitude());
                draft.setMoisture(climate.recommendedMoisture());
                draft.setSeasonality(climate.recommendedSeasonality());
                draft.setMountainSkeleton(skeleton);
                int seed = 73;
                var identity = draft.toIdentity(seed, model, S2WorldNbt.generationIdentity(model),
                        com.geolab.worldgen.v5.S2SeededPipeline.MIN_Y, com.geolab.worldgen.v5.S2SeededPipeline.HEIGHT);
                surveyVariants(new S2MacroPatchEngine(seed, identity), -2, 720, 96);
            }
        }
    }

    private record HostSummit(int x, int z, double elevation, double medianDrop, double coldBalance) {}

    private record TripletSite(S2WorldNbt.Identity id,int x,int z,double weakest,double ratio,double inheritedCapRange,double differential) {}

    private static void surveyRetreatHorns(String model,String key) {
        boolean finalCaps=key.equals("cap_final_hosts");
        boolean roundedCaps=key.equals("rounded_cap_hosts");
        boolean warmCaps=key.equals("cap_warm_hosts");
        if (warmCaps && !S2MacroPatchEngine.FACE_ALIGNED_WALL_VERSION.equals(model))
            throw new IllegalArgumentException("warm-cap survey requires v76");
        boolean heldout=!key.equals("regional_retreat_horns"), stocky=key.equals("stocky_hosts"), cap=key.startsWith("cap_"),
                change=key.equals("cap_change_hosts") || finalCaps, asymmetric=key.equals("asymmetric_hosts"), contacts=key.equals("cap_contact_hosts"),
                basal=key.equals("cap_basal_hosts"), volume=key.equals("cap_volume_hosts");
        int half=96, side=2*half+1, radius=CirqueSummitSources.WIDE_BASIN_RADIUS, margin=radius+5;
        int m=CirqueWallHistory.SPACING;
        int wx=Integer.parseInt(System.getProperty("hornSurveyCentreX","0")),wz=Integer.parseInt(System.getProperty("hornSurveyCentreZ","0"));
        if(Math.abs((long)wx)>29990000 || Math.abs((long)wz)>29990000 || wx%m!=0 || wz%m!=0)
            throw new IllegalArgumentException("survey centre must be a process node inside the world envelope");
        int nx=wx/m-half,nz=wz/m-half;
        System.out.printf("SURVEY_WINDOW centre=%d,%d min_node=%d,%d side=%d%n",wx,wz,nx,nz,side);
        var sites=new ArrayList<TripletSite>();
        var warmSites = new HashMap<TripletSite, RoundedHornCapSurvey.IceSupport>();
        var zones = java.util.Arrays.stream(System.getProperty("hornSurveyZones", warmCaps ? "Do,E,C" : "C,Dc").split(",", -1))
                .map(code -> ClimateTerrainDecisionDraft.ThermalZone.fromCode(code).filter(zone -> zone != ClimateTerrainDecisionDraft.ThermalZone.AUTO)
                        .orElseThrow(() -> new IllegalArgumentException("unknown survey thermal zone: " + code)))
                .distinct().toList();
        int first=Integer.parseInt(System.getProperty("hornSurveyFirstSeed",roundedCaps?"139":asymmetric?"95":cap?"87":heldout?"79":"75"));
        int last=Integer.parseInt(System.getProperty("hornSurveyLastSeed",roundedCaps?"142":asymmetric?"110":cap?"94":heldout?"86":"78"));
        int verifyCount=Integer.parseInt(System.getProperty("hornSurveyVerifyCount","2"));
        if(last<first || last==Integer.MAX_VALUE || verifyCount<0) throw new IllegalArgumentException("invalid survey bounds");
        for (int seed=first;seed<=last;seed++) for (var zone : zones) {
            var id=recommendedWorld(zone,seed,model);
            var terrain=new S2MacroPatchEngine(seed,id);
            var rock=terrain.lithologyField();
            var valleys=new AntecedentValleyOperator(terrain.inheritedRelief(),rock,id);
            var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),
                    id,rock,nx,nz,side,()->{},valleys),id);
            var finalIce=new double[side*side];
            var audit = warmCaps ? new RoundedHornCapSurvey.CapIceAudit(finalIce.length) : null;
            var result=SeededCirqueHistory.evolve(input,id,rock,nx,nz,()->{},6,0,5,
                    (pulse,before,r)->{
                        if(audit!=null) audit.observe(pulse,before,r);
                        if(pulse==CirqueWallHistory.STAGES-1) System.arraycopy(r.ice(),0,finalIce,0,finalIce.length);
                    });
            var w=new SeededCirqueHistory.Window(nx,nz,input,result);
            var anchors=CirquePeakAnchors.find(w,margin,margin,side-2*margin,side-2*margin,
                    terrain.inheritedRelief(),()->{});
            int retreat=0, surrounds=0, best=0, geometry=0;
            int thawedAnchors=0, slidingAnchors=0, erodedAnchors=0, slidingHosts=0;
            double warmestHost=Double.NEGATIVE_INFINITY, largestHostCut=0;
            for (var a:anchors) {
                var support = audit == null ? null : audit.support(w,a.worldX(),a.worldZ());
                if (support != null) {
                    if (support.thawed() > 0) thawedAnchors++;
                    if (support.maxSlip() > 0) slidingAnchors++;
                    if (support.maxCut() > 0) erodedAnchors++;
                }
                int centre=(a.nodeZ()-nz)*side+a.nodeX()-nx, bare=0;
                for(int z=-8;z<=8;z++) for(int x=-8;x<=8;x++) if(x*x+z*z<=64) {
                    int i=centre+z*side+x;
                    if(result.peakIce()[i]>=1 && finalIce[i]<1) bare++;
                }
                if(bare==0) continue;
                retreat++;
                var faces=CirqueSummitSources.finePeakFaces(w,a,null,radius,CirqueSummitSources.RADIUS);
                var enclosure=CirqueSummitSources.enclosingFaces(faces);
                if(faces.size()>best || !enclosure.isEmpty()) {
                    best=Math.max(best,faces.size());
                    System.out.printf("RETREAT_HOST seed=%d zone=%s x=%d z=%d uncovered=%d basins=%d enclosing=%d%n",
                            seed,zone,a.worldX(),a.worldZ(),bare,faces.size(),enclosure.size());
                }
                if(faces.size()>=3) geometry++;
                if(!enclosure.isEmpty()) {
                    surrounds++;
                    if (support != null) {
                        if (!Double.isNaN(support.maxMargin())) warmestHost=Math.max(warmestHost,support.maxMargin());
                        largestHostCut=Math.max(largestHostCut,support.maxCut());
                        if (support.maxSlip() == 0) continue;
                        slidingHosts++;
                    }
                    if(heldout) {
                        if(enclosure.size()==3 || stocky || cap || roundedCaps) {
                            double drop=0, diameter=0;
                            for(var face:enclosure) {
                                int node=(w.minNodeZ()*-1+Math.floorDiv(face.toeZ(),CirqueWallHistory.SPACING))*side
                                        +Math.floorDiv(face.toeX(),CirqueWallHistory.SPACING)-w.minNodeX();
                                drop+=a.rockY()-(input.bed()[node]-result.wallCut()[node]-result.bedCut()[node]);
                                diameter+=2*Math.hypot(a.worldX()-face.toeX(),a.worldZ()-face.toeZ());
                            }
                            double lo=Double.POSITIVE_INFINITY,hi=Double.NEGATIVE_INFINITY;
                            if(cap) for(int z=-8;z<=8;z+=2) for(int x=-8;x<=8;x+=2) if(x*x+z*z<=64) {
                                double h=terrain.inheritedRelief().spectralSplitElevation1m(a.worldX()+x,a.worldZ()+z);
                                lo=Math.min(lo,h); hi=Math.max(hi,h);
                            }
                            double differential=0;
                            if(change || volume) {
                                differential=capShapeMargin(terrain,w,a,model,volume);
                                if(volume && !Double.isFinite(differential)) continue;
                            }
                            if(asymmetric) differential=asymmetryMargin(terrain,w,a,enclosure,model);
                            if (roundedCaps) differential=roundedCapPriority(terrain,w,a,model);
                            if(contacts) differential=capContactMargin(terrain,w,a,model);
                            if(basal) {
                                // Upper bound over all nodes supporting the inherited anchor disc.
                                for(int gz=Math.floorDiv(a.worldZ()-8,m);gz<=-Math.floorDiv(-a.worldZ()-8,m);gz++)
                                    for(int gx=Math.floorDiv(a.worldX()-8,m);gx<=-Math.floorDiv(-a.worldX()-8,m);gx++)
                                        differential=Math.max(differential,result.bedCut()[(gz-w.minNodeZ())*side+gx-w.minNodeX()]);
                            }
                            var site = new TripletSite(id,a.worldX(),a.worldZ(),
                                    enclosure.stream().mapToDouble(CirqueSummitSources.Wall::loss).min().orElseThrow(),drop/diameter,cap?hi-lo:0,differential);
                            sites.add(site);
                            if (support != null) warmSites.put(site,support);
                        }
                        continue;
                    }
                    var verified=terrain.horns().orElseThrow().within(a.worldX()-24,a.worldZ()-24,a.worldX()+24,a.worldZ()+24,()->false);
                    for(var profile:verified) System.out.printf("PRODUCTION_RETREAT_HORN seed=%d zone=%s summit=%d,%d variants=%s%n",
                            seed,zone,profile.summitX(),profile.summitZ(),profile.variantKeys());
                }
            }
            System.out.printf("RETREAT_REGION seed=%d zone=%s anchors=%d near_retreat=%d three_basins=%d enclosing=%d best=%d%n",
                    seed,zone,anchors.size(),retreat,geometry,surrounds,best);
            if (warmCaps) System.out.printf(java.util.Locale.ROOT,"CAP_WARM_REGION seed=%d zone=%s lat=%.2f moisture=%s season=%s thawed_anchors=%d "
                            + "sliding_anchors=%d eroded_anchors=%d sliding_hosts=%d warmest_host_c=%.6f max_host_bed_cut_m=%.9f%n",
                    seed,zone,id.spawnLatitudeDeg(),id.moistureClass(),id.seasonCode(),thawedAnchors,slidingAnchors,erodedAnchors,slidingHosts,
                    warmestHost==Double.NEGATIVE_INFINITY?Double.NaN:warmestHost,largestHostCut);
        }
        sites.sort(warmCaps ? java.util.Comparator.comparingDouble((TripletSite site)->warmSites.get(site).maxCut())
                .thenComparingDouble(site->warmSites.get(site).maxSlip()).reversed()
                : change || volume || asymmetric || contacts || basal || roundedCaps?java.util.Comparator.comparingDouble(TripletSite::differential).reversed():cap?java.util.Comparator.comparingDouble(TripletSite::inheritedCapRange):stocky?java.util.Comparator.comparingDouble(TripletSite::ratio):
                java.util.Comparator.comparingDouble(TripletSite::weakest).reversed());
        var finalRanking=new ArrayList<FinalCap>();
        for (int rank=0;rank<sites.size();rank++) {
            var s=sites.get(rank);
            System.out.printf(java.util.Locale.ROOT,"HORN_SHORTLIST rank=%d seed=%d zone=%s x=%d z=%d weakest_cut_m=%.3f coarse_ratio=%.3f%n",
                    rank+1,s.id.seed(),s.id.climateThermalCode(),s.x,s.z,s.weakest,s.ratio);
            if(change) System.out.printf(java.util.Locale.ROOT,"CAP_CHANGE rank=%d paired_shape_margin_m=%.4f%n",rank+1,s.differential);
            if(contacts) System.out.printf("CAP_CONTACT rank=%d ideal_exposed_margin_m=%s%n",rank+1,s.differential);
            if(basal) System.out.printf(java.util.Locale.ROOT,"CAP_BASAL rank=%d support_max_m=%.9f%n",rank+1,s.differential);
            if(volume) System.out.printf(java.util.Locale.ROOT,"CAP_VOLUME rank=%d estimated_required_m3=%.2f%n",rank+1,-s.differential);
            if(asymmetric) System.out.printf(java.util.Locale.ROOT,"ASYM_SCREEN rank=%d min_margin_m=%.2f%n",rank+1,s.differential);
            if(roundedCaps) System.out.printf(java.util.Locale.ROOT,"ROUNDED_CAP_SCREEN rank=%d priority=%.3f%n",rank+1,s.differential);
            if (warmCaps) {
                var support = warmSites.get(s);
                System.out.printf(java.util.Locale.ROOT,"CAP_WARM_SHORTLIST rank=%d thawed=%d/%d slip_m=%.9f bed_cut_m=%.9f%n",
                        rank+1,support.thawed(),support.nodes(),support.maxSlip(),support.maxCut());
            }
            if(rank>=verifyCount) continue;
            var terrain=new S2MacroPatchEngine(s.id.seed(),s.id);
            if (roundedCaps || warmCaps) {
                var shape = RoundedHornCapSurvey.report(terrain, s.x, s.z);
                if (shape != null && (shape.rounded() || warmCaps)) {
                    var crown = shape.summit();
                    if (warmCaps) {
                        var support = RoundedHornCapSurvey.reportIceSupport(terrain,crown.x(),crown.z());
                        System.out.printf(java.util.Locale.ROOT,"CAP_WARM_REPLAY rank=%d rounded=%b flat_loss=%d slip_m=%.9f bed_cut_m=%.9f%n",
                                rank+1,shape.rounded(),shape.flatLoss(),support.maxSlip(),support.maxCut());
                        if (support.maxSlip() == 0) continue;
                    }
                    var profiles = terrain.horns().orElseThrow().hostsWithin(crown.x()-4,crown.z()-4,crown.x()+4,crown.z()+4,()->false);
                    for (var p : profiles) System.out.printf("ROUNDED_CAP_HOST seed=%d x=%d z=%d faces=%d labels=%s%n",
                            s.id.seed(), p.summitX(), p.summitZ(), p.sides().size(), p.variantKeys());
                    System.out.printf("ROUNDED_CAP_HOSTS seed=%d count=%d%n", s.id.seed(), profiles.size());
                }
                continue;
            }
            if(finalCaps) {
                var capResult=measureFinalCap(terrain,s,rank+1);
                if(capResult!=null) finalRanking.add(capResult);
                continue;
            }
            if(cap) reportPairedCap(terrain,s);
            var verified=terrain.horns().orElseThrow().within(s.x-24,s.z-24,s.x+24,s.z+24,()->false);
            System.out.printf("TRIPLET_VERIFIED rank=%d matches=%d%n",rank+1,verified.size());
            for(var p:verified) surveyVariants(terrain,p.summitX(),p.summitZ(),8,p.variantKeys());
        }
        finalRanking.sort(java.util.Comparator.comparingInt(FinalCap::margin).reversed().thenComparingInt(FinalCap::coarseRank));
        for(int i=0;i<finalRanking.size();i++) {
            var result=finalRanking.get(i);
            System.out.printf("FINAL_CAP_RANK rank=%d coarse_rank=%d seed=%d thermal=%s x=%d z=%d margin_m=%d range_m=%d centre_loss_m=%d paired_passes=%d located=%d%n",
                    i+1,result.coarseRank,result.seed,result.climate,result.x,result.z,result.margin,result.range,result.loss,result.paired,result.located);
        }
    }

    private static double roundedCapPriority(S2MacroPatchEngine terrain, SeededCirqueHistory.Window history,
                                               CirquePeakAnchors.Anchor anchor, String model) {
        int[] peak = screenSummit(terrain, history, anchor, model);
        if (peak == null) return Double.NEGATIVE_INFINITY;
        RoundedHornCapSurvey.Surface old = (x,z) -> terrain.inheritedRelief().spectralSplitElevation1m((int)Math.round(x),(int)Math.round(z));
        RoundedHornCapSurvey.Surface after = (x,z) -> old.at(x,z)-screenCut(history,(int)Math.round(x),(int)Math.round(z),model);
        var shape = RoundedHornCapSurvey.shape(old, after, peak[0], peak[1]);
        // Approximate ranking only: no downstream evolution, exact face projection or locator is implied.
        return shape.both() + .25*shape.quadrants() + .1*Math.min(shape.centreLoss(), 10);
    }

    // Coordinates are local to a chunk-aligned 128 m survey window.
    private static java.util.function.IntBinaryOperator capWindowReader(S2MacroPatchEngine engine,int x,int z) {
        int[][] chunks=new int[64][];
        return (u,v)->{
            int cx=u/16,cz=v/16,t=cz*8+cx;
            if(chunks[t]==null) {
                var chunk=engine.projectChunkColumns((x>>4)+cx,(z>>4)+cz);
                int[] heights=new int[256];
                for(int i=0;i<256;i++) heights[i]=chunk[i].bedrockTop();
                chunks[t]=heights;
            }
            return chunks[t][(v&15)*16+(u&15)];
        };
    }

    private static void surveyCapFamilyOverlap(S2MacroPatchEngine terrain,int x,int z,int[] after,
                                               java.util.function.IntBinaryOperator noCirque) {
        var noSlab=capWindowReader(terrain.withoutShallowSlabFailure(),x,z);
        java.util.function.IntBinaryOperator active=(u,v)->u>=0 && u<128 && v>=0 && v<128
                ? after[v*128+u] : terrain.projectColumn(x+u,z+v).bedrockTop();
        int flat1=0,flat2=0,s01Shape=0,s01=0,iceShape=0,slabShape=0,s04=0,both=0;
        for(int v=8;v<120;v++) for(int u=8;u<120;u++) {
            int top=active.applyAsInt(u,v),range=0;
            for(int dz=-8;dz<=8 && range<=2;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                int drop=top-active.applyAsInt(u+dx,v+dz);
                range=drop<0?3:Math.max(range,drop);
            }
            if(range>2) continue;
            flat2++;
            if(range<=1) flat1++;
            boolean hornShape=range<=1 && CirqueCrownProfile.bluntedCapLoss(u,v,noCirque,active,()->{})>0;
            // Supply unit direct cut only for the morphology screen. Exact search checks actual process receipts.
            boolean ice=ErodedSummit.cap(u,v,noCirque,active,1,()->{}).isPresent();
            boolean slab=ErodedSummit.slabCap(u,v,noSlab,active,1,()->{}).isPresent();
            if(!hornShape && !ice && !slab) continue;
            if(hornShape) s01Shape++;
            if(ice) iceShape++;
            if(slab) slabShape++;
            int wx=x+u,wz=z+v;
            var bounds=new S2ObservationSearch.Bounds(wx,wz,wx,wz);
            var hits=new ArrayList<String>();
            for(String variant:List.of("blunted_top_horn",ErodedSummit.BLUNT,ErodedSummit.TRUNCATED)) {
                if(variant.equals("blunted_top_horn")?!hornShape:!ice&&!slab) continue;
                var result=S2ObservationSearch.searchLandform(terrain,variant,wx+.5,wz+.5,1,bounds,()->false);
                if(result.match().isPresent()) hits.add(variant);
                else if(result.status()!=com.geolab.worldgen.v3.NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS)
                    throw new AssertionError("inconclusive exact cap search: "+result.status());
            }
            boolean horn=hits.contains("blunted_top_horn"),eroded=hits.contains(ErodedSummit.BLUNT)||hits.contains(ErodedSummit.TRUNCATED);
            if(horn) s01++;
            if(eroded) s04++;
            if(horn && eroded) both++;
            System.out.printf("CAP_FAMILY_SITE x=%d y=%d z=%d range_m=%d horn_shape=%b ice_shape=%b slab_shape=%b located=%s%n",
                    wx,top,wz,range,hornShape,ice,slab,hits);
        }
        System.out.printf("CAP_FAMILY_OVERLAP seed=%d thermal=%s origin=%d,%d centres=12544 flat1=%d flat2=%d s01_shape=%d s04_ice_shape=%d s04_slab_shape=%d s01_located=%d s04_located=%d overlap=%d%n",
                terrain.worldIdentity().seed(),terrain.worldIdentity().climateThermalCode(),x,z,flat1,flat2,s01Shape,iceShape,slabShape,s01,s04,both);
    }

    private record FinalCap(int coarseRank,long seed,String climate,int x,int z,int margin,int range,int loss,int paired,int located) {}
    private static FinalCap measureFinalCap(S2MacroPatchEngine terrain,TripletSite site,int rank) {
        var after=CirqueHornObservations.summitReader(terrain,site.x,site.z);
        var before=CirqueHornObservations.summitReader(terrain.withoutCirqueOccupation(),site.x,site.z);
        int top=Integer.MIN_VALUE;
        for(int dz=-24;dz<=24;dz++) for(int dx=-24;dx<=24;dx++)
            top=Math.max(top,after.applyAsInt(site.x+dx,site.z+dz));
        int best=Integer.MIN_VALUE,bx=site.x,bz=site.z,br=0,bl=0,paired=0,located=0,checked=0,edges=0;
        for(int dz=-24;dz<=24;dz++) for(int dx=-24;dx<=24;dx++) {
            int x=site.x+dx,z=site.z+dz;
            if(after.applyAsInt(x,z)!=top) continue;
            if(Math.max(Math.abs(dx),Math.abs(dz))>16) {edges++;continue;}
            checked++;
            int old=before.applyAsInt(x,z),loss=old-top,range=0,above=0;
            int[] drops=new int[4];
            for(int v=-8;v<=8;v++) for(int u=-8;u<=8;u++) if(u*u+v*v<=64) {
                range=Math.max(range,top-after.applyAsInt(x+u,z+v));
                int d=old-before.applyAsInt(x+u,z+v);
                above=Math.max(above,-d);
                if(u!=0 && v!=0) {
                    int q=(u>0?2:0)+(v>0?1:0);
                    drops[q]=Math.max(drops[q],d);
                }
            }
            java.util.Arrays.sort(drops);
            int margin=Math.min(Math.min(1-range,loss-1),Math.min(-above,drops[1]-3));
            if(margin>best) {best=margin;bx=x;bz=z;br=range;bl=loss;}
            if(margin>=0) {
                if(CirqueCrownProfile.bluntedCapLoss(x,z,before,after,()->{})!=loss)
                    throw new AssertionError("final cap score differs from production criterion");
                paired++;
            }
        }
        if(paired>0) {
            var profiles=terrain.horns().orElseThrow().within(site.x-16,site.z-16,site.x+16,site.z+16,"blunted_top_horn",()->false);
            located=profiles.size();
            for(var p:profiles) System.out.printf("FINAL_CAP_LOCATED seed=%d x=%d z=%d cap_loss_m=%d faces=%d%n",
                    site.id.seed(),p.summitX(),p.summitZ(),p.bluntedCapLoss(),p.sides().size());
        }
        System.out.printf("FINAL_CAP_CHECK coarse_rank=%d seed=%d thermal=%s checked_tops=%d incomplete_discs=%d paired_passes=%d located=%d%n",
                rank,site.id.seed(),site.id.climateThermalCode(),checked,edges,paired,located);
        return checked==0?null:new FinalCap(rank,site.id.seed(),site.id.climateThermalCode(),bx,bz,best,br,bl,paired,located);
    }

    // Counterfactual full removal above the first lithological contact; no failure or deposition is implied.
    private static double capContactMargin(S2MacroPatchEngine terrain,SeededCirqueHistory.Window w,
                                           CirquePeakAnchors.Anchor peak,String model) {
        int[] summit=screenSummit(terrain,w,peak,model);
        if(summit==null) return Double.NEGATIVE_INFINITY;
        int x=summit[0],z=summit[1];
        int y=(int)Math.floor(terrain.inheritedRelief().spectralSplitElevation1m(x,z)-screenCut(w,x,z,model));
        var lith=terrain.lithologyField();
        var centre=lith.prepareColumn(x,z);
        var upper=centre.sampleAt(y).rock();
        int h=y;
        while(h>=y-32 && centre.sampleAt(h).rock()==upper) h--;
        if(h<y-32) return Double.NEGATIVE_INFINITY;
        var lower=centre.sampleAt(h).rock();
        int bottom=h,top=h,zones=0;
        for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
            var col=lith.prepareColumn(x+dx,z+dz);
            int contact=h+8;
            while(contact>=h-8 && (col.sampleAt(contact+1).rock()!=upper || col.sampleAt(contact).rock()!=lower)) contact--;
            if(contact<h-8) return Double.NEGATIVE_INFINITY;
            int surface=(int)Math.floor(terrain.inheritedRelief().spectralSplitElevation1m(x+dx,z+dz)
                    -screenCut(w,x+dx,z+dz,model));
            if(surface>y) return Double.NEGATIVE_INFINITY;
            if(dx!=0 && dz!=0 && y-surface>=3) zones|=1<<((dx>0?2:0)+(dz>0?1:0));
            int exposed=Math.min(surface,contact);
            top=Math.max(top,exposed); bottom=Math.min(bottom,exposed);
        }
        if(Integer.bitCount(zones)<3 || top!=h) return Double.NEGATIVE_INFINITY;
        System.out.printf("CONTACT_SHAPE seed=%d climate=%s anchor=%d,%d refined=%d,%d roof_y=%d base_y=%d exposed_range_m=%d%n",
                terrain.worldIdentity().seed(),terrain.worldIdentity().climateThermalCode(),peak.worldX(),peak.worldZ(),x,z,y,h,top-bottom);
        return 1-(top-bottom);
    }

    private record SupportPoint(int x2,int z2) {}
    private static double supportMargin(java.util.NavigableSet<SupportPoint> corners,double mx,double mz) {
        if(corners.isEmpty()) return Double.NaN;
        var hull=new ArrayList<SupportPoint>();
        for(var order:List.of(corners,corners.descendingSet())) {
            int start=hull.size();
            for(var p:order) {
                while(hull.size()>=start+2) {
                    var a=hull.get(hull.size()-2);var b=hull.getLast();
                    if((b.x2-a.x2)*(p.z2-a.z2)>(b.z2-a.z2)*(p.x2-a.x2)) break;
                    hull.removeLast();
                }
                hull.add(p);
            }
            hull.removeLast();
        }
        double margin=Double.POSITIVE_INFINITY;
        for(int i=0;i<hull.size();i++) {
            var a=hull.get(i);var b=hull.get((i+1)%hull.size());
            int dx=b.x2-a.x2,dz=b.z2-a.z2;
            margin=Math.min(margin,(dx*(mz-.5*a.z2)-dz*(mx-.5*a.x2))/Math.hypot(dx,dz));
        }
        return margin;
    }

    private static boolean[] crownSection(int[] heights,int side,int level) {
        int centre=heights.length/2;
        boolean[] seen=new boolean[heights.length];
        if(heights[centre]<level) return seen;
        int[] queue=new int[heights.length];int head=0,tail=1;
        queue[0]=centre;seen[centre]=true;
        while(head<tail) {
            int i=queue[head++];
            for(int d:new int[]{-side,side,-1,1}) {
                int j=i+d;
                if(j<0 || j>=seen.length || (Math.abs(d)==1 && i/side!=j/side)
                        || seen[j] || heights[j]<level) continue;
                seen[j]=true;queue[tail++]=j;
            }
        }
        return seen;
    }

    private static double capShapeMargin(S2MacroPatchEngine terrain,SeededCirqueHistory.Window w,
                                         CirquePeakAnchors.Anchor peak,String model,boolean volume) {
        int[] summit=screenSummit(terrain,w,peak,model);
        if(summit==null) return Double.NEGATIVE_INFINITY;
        int x=summit[0],z=summit[1];
        double top=terrain.inheritedRelief().spectralSplitElevation1m(x,z),cut=screenCut(w,x,z,model),range=0;
        double[] oldDrops=new double[4];
        double[] drops=volume?new double[197]:null; int n=0;
        for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
            double oldDrop=top-terrain.inheritedRelief().spectralSplitElevation1m(x+dx,z+dz);
            double newDrop=oldDrop+screenCut(w,x+dx,z+dz,model)-cut;
            if(oldDrop<0 || newDrop<0) return Double.NEGATIVE_INFINITY;
            range=Math.max(range,newDrop);
            if(volume) drops[n++]=newDrop;
            if(dx!=0 && dz!=0) {
                int q=(dx>0?2:0)+(dz>0?1:0);
                oldDrops[q]=Math.max(oldDrops[q],oldDrop);
            }
        }
        java.util.Arrays.sort(oldDrops);
        if(volume) {
            if(oldDrops[1]<3) return Double.NEGATIVE_INFINITY;
            double need=0;
            for(double d:drops) need+=Math.max(0,range-d-1);
            return -need;
        }
        return Math.min(Math.min(cut-1,oldDrops[1]-3),1-range);
    }

    // Evaluate the 4 m cirque operator first, then interpolate to metre columns.
    // This is a process-only estimate, not a substitute for paired final substrates.
    private static int[] screenSummit(S2MacroPatchEngine terrain,SeededCirqueHistory.Window w,
                                      CirquePeakAnchors.Anchor peak,String model) {
        int x=peak.worldX(),z=peak.worldZ();
        int bestX=x,bestZ=z,nearest=0;
        double best=terrain.inheritedRelief().spectralSplitElevation1m(x,z)-screenCut(w,x,z,model);
        for(int dz=-24;dz<=24;dz++) for(int dx=-24;dx<=24;dx++) {
            int u=x+dx,v=z+dz,d=dx*dx+dz*dz;
            double h=terrain.inheritedRelief().spectralSplitElevation1m(u,v)-screenCut(w,u,v,model);
            if(h>best || h==best && d<nearest) { best=h;bestX=u;bestZ=v;nearest=d; }
        }
        return Math.max(Math.abs(bestX-x),Math.abs(bestZ-z))==24 ? null : new int[]{bestX,bestZ};
    }

    private static double asymmetryMargin(S2MacroPatchEngine terrain,SeededCirqueHistory.Window w,CirquePeakAnchors.Anchor peak,
                                          List<CirqueSummitSources.Wall> faces,String model) {
        int[] summit=screenSummit(terrain,w,peak,model);
        if(summit==null) return Double.NEGATIVE_INFINITY;
        int x=summit[0],z=summit[1];
        var radial=new ArrayList<CirqueSummitSources.Wall>();
        for(var f:faces) radial.add(new CirqueSummitSources.Wall(f.toeX(),f.toeZ(),f.wallX(),f.wallZ(),f.loss(),
                Math.atan2(f.toeZ()-z,f.toeX()-x)));
        if(CirqueSummitSources.enclosingFaces(radial).size()!=3) return Double.NEGATIVE_INFINITY;
        double top=terrain.inheritedRelief().spectralSplitElevation1m(x,z),cut=screenCut(w,x,z,model);
        int lo=999,hi=0,oldLo=999,oldHi=0,minMove=999,maxMove=-999;
        for(var f:faces) {
            double dx=f.toeX()-x,dz=f.toeZ()-z,len=Math.hypot(dx,dz);
            int old=0,now=0,oldCommon=0,nowCommon=0;
            double oldDepth=16+Math.max(0,cut),newDepth=16+Math.max(0,-cut);
            for(int r=1;r<=Math.ceil(len) && (oldCommon==0||nowCommon==0);r++) {
                int u=x+(int)Math.round(dx*r/len),v=z+(int)Math.round(dz*r/len);
                double drop=top-terrain.inheritedRelief().spectralSplitElevation1m(u,v);
                double evolved=drop+screenCut(w,u,v,model)-cut;
                if(oldCommon==0 && drop<0 || nowCommon==0 && evolved<0) return Double.NEGATIVE_INFINITY;
                if(old==0 && drop>=16) old=r;
                if(now==0 && evolved>=16) now=r;
                if(oldCommon==0 && drop>=oldDepth) oldCommon=r;
                if(nowCommon==0 && evolved>=newDepth) nowCommon=r;
            }
            if(oldCommon==0 || nowCommon==0) return Double.NEGATIVE_INFINITY;
            lo=Math.min(lo,now);hi=Math.max(hi,now);oldLo=Math.min(oldLo,old);oldHi=Math.max(oldHi,old);
            minMove=Math.min(minMove,oldCommon-nowCommon);maxMove=Math.max(maxMove,oldCommon-nowCommon);
        }
        return Math.min(Math.min(hi-1.7*lo,hi-lo-12),Math.min(hi-lo-(oldHi-oldLo)-2,Math.min(maxMove-2,maxMove-minMove-2)));
    }

    private static void reportCycleCap(S2MacroPatchEngine terrain,int x,int z,String name,List<SeededCirqueHistory.Window> history) {
        java.util.function.IntBinaryOperator before=(u,v)->(int)Math.round(terrain.inheritedRelief().spectralSplitElevation1m(u,v));
        java.util.function.IntBinaryOperator after=(u,v)->{
            double h=terrain.inheritedRelief().spectralSplitElevation1m(u,v);
            for(var window:history) h-=screenCut(window,u,v,terrain.worldIdentity().model());
            return (int)Math.round(h);
        };
        int centre=after.applyAsInt(x,z),high=centre,low=centre;
        for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
            int height=after.applyAsInt(x+dx,z+dz);high=Math.max(high,height);low=Math.min(low,height);
        }
        System.out.printf("CAP_CYCLE_SHAPE history=%s range_m=%d centre_loss_m=%d above_centre_m=%d paired_cap_loss_m=%d%n",
                name,high-low,before.applyAsInt(x,z)-centre,high-centre,
                CirqueCrownProfile.bluntedCapLoss(x,z,before,after,()->{}));
    }

    private static double screenCut(SeededCirqueHistory.Window w,int x,int z,String model) {
        double sum=0;
        for(int v=0;v<2;v++) for(int u=0;u<2;u++) {
            int wx=(Math.floorDiv(x,4)+u)*4,wz=(Math.floorDiv(z,4)+v)*4,m=CirqueWallHistory.SPACING;
            int side=w.input().side(),j=(Math.floorDiv(wz,m)-w.minNodeZ())*side+Math.floorDiv(wx,m)-w.minNodeX();
            double fx=Math.floorMod(wx,m)/(double)m,fz=Math.floorMod(wz,m)/(double)m,loss=0;
            for(int b=0;b<2;b++) for(int a=0;a<2;a++) {
                int i=j+a+b*side;
                double cut=w.result().wallCut()[i]+w.result().bedCut()[i];
                if(S2MacroPatchEngine.hasDirectedWallProjection(model)) {
                    for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++) if(dx!=0 || dz!=0)
                        cut+=w.result().wallFromToe(i+dz*side+dx,-dx,-dz)
                                *((fx-a)*dx+(fz-b)*dz)/(Math.abs(dx)+Math.abs(dz));
                }
                loss+=(a==0?1-fx:fx)*(b==0?1-fz:fz)*cut;
            }
            double tx=Math.floorMod(x,4)*.25,tz=Math.floorMod(z,4)*.25;
            sum+=(u==0?1-tx:tx)*(v==0?1-tz:tz)*Math.max(0,loss);
        }
        return sum;
    }

    private static void surveySummitSlab(S2WorldNbt.Identity id,int x,int z) {
        var terrain=new S2MacroPatchEngine(id.seed(),id);
        for(boolean ice:new boolean[]{false,true}) {
            var active=ice?terrain:terrain.withoutCirqueOccupation();
            var control=active.withoutShallowSlabFailure();
            for(var e:List.of(control,active)) {
                int[] heights=new int[49*49];
                int best=-1,dist=Integer.MAX_VALUE;
                for(int i=0;i<heights.length;i++) {
                    int dx=i%49-24,dz=i/49-24;
                    heights[i]=e.projectColumn(x+dx,z+dz).bedrockTop();
                    if(best<0 || heights[i]>heights[best] || heights[i]==heights[best] && dx*dx+dz*dz<dist) {
                        best=i; dist=dx*dx+dz*dz;
                    }
                }
                int bx=x+best%49-24,bz=z+best/49-24,range=0;
                if(Math.abs(bx-x)>16 || Math.abs(bz-z)>16) throw new IllegalStateException("cap reaches study boundary");
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64)
                    range=Math.max(range,heights[best]-heights[best+dz*49+dx]);
                double rock=0,exported=0; int events=0;
                for(int pz=(bz-8)>>7;pz<=(bz+8)>>7;pz++) for(int px=(bx-8)>>7;px<=(bx+8)>>7;px++)
                    for(var event:e.macroPatch(px,pz).slabTransfers()) {
                        if(Math.hypot(event.sourceX()-bx,event.sourceZ()-bz)>8 || event.rockSolidM3()<=0) continue;
                        events++;rock+=event.rockSolidM3();
                        if(Math.hypot(event.receiverX()-bx,event.receiverZ()-bz)>8) exported+=event.rockSolidM3();
                    }
                System.out.printf(java.util.Locale.ROOT,"SLAB_CAP ice=%b slab=%b fixed_y=%d summit=%d,%d,%d cap_range=%d source_events=%d removed_m3=%.2f crossing_m3=%.2f%n",
                        ice,e==active,heights[24*49+24],bx,heights[best],bz,range,events,rock,exported);
                int low=Integer.MAX_VALUE,high=Integer.MIN_VALUE;
                for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
                    int h=heights[(24+dz)*49+24+dx];
                    low=Math.min(low,h); high=Math.max(high,h);
                }
                double out=0,in=0,internal=0;
                // D8 receivers are one 4 m cell away, including across patch boundaries.
                for(int pz=(z-12)>>7;pz<=(z+12)>>7;pz++) for(int px=(x-12)>>7;px<=(x+12)>>7;px++)
                    for(var t:e.macroPatch(px,pz).slabTransfers()) {
                        boolean src=Math.hypot(t.sourceX()-x,t.sourceZ()-z)<=8;
                        boolean dst=Math.hypot(t.receiverX()-x,t.receiverZ()-z)<=8;
                        if(src && dst) internal+=t.rockSolidM3();
                        else if(src) out+=t.rockSolidM3();
                        else if(dst) in+=t.rockSolidM3();
                    }
                System.out.printf(java.util.Locale.ROOT,"FIXED_CAP ice=%b slab=%b centre=%d,%d range=%d outward_rock_m3=%.2f inward_rock_m3=%.2f internal_rock_m3=%.2f%n",
                        ice,e==active,x,z,high-low,out,in,internal);
            }
        }
    }

    private static void reportPairedCap(S2MacroPatchEngine terrain,TripletSite site) {
        int[][] maps=new int[2][49*49];
        var engines=List.of(terrain.withoutCirqueOccupation(),terrain);
        int[] peak=new int[2], top={Integer.MIN_VALUE,Integer.MIN_VALUE};
        for(int k=0;k<2;k++) {
            int bestDist=Integer.MAX_VALUE;
            for(int z=-24;z<=24;z++) for(int x=-24;x<=24;x++) {
                int i=(z+24)*49+x+24,h=engines.get(k).projectColumn(site.x+x,site.z+z).bedrockTop();
                maps[k][i]=h;
                if(h>top[k] || h==top[k] && x*x+z*z<bestDist) {
                    top[k]=h;peak[k]=i;bestDist=x*x+z*z;
                }
            }
        }
        int dx=peak[1]%49-24,dz=peak[1]/49-24;
        if(Math.abs(dx)>16 || Math.abs(dz)>16 || Math.abs(peak[0]%49-24)==24 || Math.abs(peak[0]/49-24)==24) {
            System.out.println("PAIRED_CAP censored=true"); return;
        }
        int range=0,oldLow=Integer.MAX_VALUE,oldHigh=Integer.MIN_VALUE;
        for(int z=-8;z<=8;z++) for(int x=-8;x<=8;x++) if(x*x+z*z<=64) {
            int i=peak[1]+49*z+x;
            range=Math.max(range,top[1]-maps[1][i]);
            oldLow=Math.min(oldLow,maps[0][i]);oldHigh=Math.max(oldHigh,maps[0][i]);
        }
        int need=0,lower=0,raise=0,onTarget=0;
        for(int z=-8;z<=8;z++) for(int x=-8;x<=8;x++) if(x*x+z*z<=64) {
            int i=peak[1]+49*z+x,cut=maps[0][i]-maps[1][i],target=Math.max(0,maps[0][i]-oldLow-1);
            need+=target;lower+=Math.max(0,cut);raise+=Math.max(0,-cut);
            onTarget+=Math.min(target,Math.max(0,cut));
        }
        System.out.printf("PAIRED_CAP_BUDGET skeleton=%s former_range_m=%d min_removal_m3=%d lower_m3=%d higher_m3=%d on_target_m3=%d%n",
                site.id.landformSkeleton(),oldHigh-oldLow,need,lower,raise,onTarget);
        int loss=CirqueCrownProfile.bluntedCapLoss(dx,dz,(x,z)->maps[0][(z+24)*49+x+24],(x,z)->maps[1][(z+24)*49+x+24],()->{});
        System.out.printf(java.util.Locale.ROOT,"PAIRED_CAP seed=%d thermal=%s x=%d z=%d inherited_range=%.2f final_range=%d old_site_loss=%d peak_height_loss=%d peak_offset_m=%.2f cap_loss=%d%n",
                site.id.seed(),site.id.climateThermalCode(),site.x+dx,site.z+dz,site.inheritedCapRange,range,
                top[0]-maps[1][peak[0]],top[0]-top[1],Math.hypot(peak[0]%49-peak[1]%49,peak[0]/49-peak[1]/49),loss);
    }

    private static void surveyScreenedPeakSites(String model) {
        int hits = 0;
        var climates = List.of(ClimateTerrainDecisionDraft.ThermalZone.A,
                ClimateTerrainDecisionDraft.ThermalZone.C, ClimateTerrainDecisionDraft.ThermalZone.E);
        for (var zone : climates) {
            var identity = recommendedWorld(zone, 76, model);
            hits += surveyVariants(new S2MacroPatchEngine(identity.seed(), identity), -1728, 1800, 128);
        }
        System.out.printf("SCREENED_PEAK_SUMMARY model=%s sites=%d matching_queries=%d%n", model, climates.size(), hits);
    }

    private static S2WorldNbt.Identity recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone zone, long seed, String model) {
        return recommendedWorld(zone,seed,model,ClimateTerrainDecisionDraft.MountainSkeleton.valueOf(
                System.getProperty("hornSurveySkeleton","DEEPLY_INCISED_RANGE")));
    }
    private static S2WorldNbt.Identity recommendedWorld(ClimateTerrainDecisionDraft.ThermalZone zone, long seed,
                                                         String model,ClimateTerrainDecisionDraft.MountainSkeleton skeleton) {
        var draft = new ClimateTerrainDecisionDraft();
        draft.applyThermalZoneWithFallback(zone);
        double latitude = Double.parseDouble(System.getProperty("hornSurveyLatitude", Double.toString(zone.recommendedLatitude())));
        if (!Double.isFinite(latitude) || !zone.isLatitudeWithin(latitude))
            throw new IllegalArgumentException("survey latitude outside " + zone.code());
        draft.setSpawnLatitudeDeg(latitude);
        var moisture=ClimateTerrainDecisionDraft.ThornthwaiteMoisture.fromCode(
                System.getProperty("hornSurveyMoisture",zone.recommendedMoisture().code())).orElseThrow();
        draft.setMoisture(moisture);
        var season = ClimateTerrainDecisionDraft.PrecipitationSeasonality.valueOf(
                System.getProperty("hornSurveySeason", zone.recommendedSeasonality().name()));
        draft.setSeasonality(season);
        draft.setMountainSkeleton(skeleton);
        var id=draft.toClimateDraftSpec().resolveIdentity(seed, model);
        if(!skeleton.code().equals(id.landformSkeleton())) throw new IllegalStateException("survey skeleton mismatch");
        if(!moisture.code().equals(id.moistureClass())) throw new IllegalStateException("survey moisture mismatch");
        if(!zone.code().equals(id.climateThermalCode()) || !season.code().equals(id.seasonCode()))
            throw new IllegalStateException("survey climate mismatch");
        return id;
    }

    private static void screenCirqueClimates(String model) {
        int spacing = CirqueWallHistory.SPACING;
        int hostSide = 161, hostMin = -(hostSide / 2) * spacing;
        int radius = 8;
        int halo = SeededCirqueHistory.historyHalo(model);
        int half = halo + radius, side = 2 * half + 1;
        for (var zone : ClimateTerrainDecisionDraft.ThermalZone.values()) {
            if (zone == ClimateTerrainDecisionDraft.ThermalZone.AUTO) continue;
            var identity = recommendedWorld(zone, 76, model);
            var terrain = new S2MacroPatchEngine(identity.seed(), identity);
            double[] host = new double[hostSide * hostSide];
            terrain.inheritedRelief().fillProcessWindow(hostMin, hostMin, spacing, hostSide, host, () -> {});
            int bestX = 0, bestZ = 0;
            double bestRelief = Double.NEGATIVE_INFINITY;
            for (int z = 4; z < hostSide - 4; z++) for (int x = 4; x < hostSide - 4; x++) {
                int i = z * hostSide + x;
                double relief = host[i] - Math.max(Math.max(host[i - 4], host[i + 4]),
                        Math.max(host[i - 4 * hostSide], host[i + 4 * hostSide]));
                if (relief > bestRelief) {
                    bestRelief = relief;
                    bestX = hostMin / spacing + x;
                    bestZ = hostMin / spacing + z;
                }
            }
            int minX = bestX - half, minZ = bestZ - half;
            var rock = terrain.lithologyField();
            var valleys = S2MacroPatchEngine.hasAntecedentValleys(model)
                    ? new AntecedentValleyOperator(terrain.inheritedRelief(), rock, identity) : null;
            for (double cooling : new double[]{0, 3, 6}) {
                var input = SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),
                        identity, rock, minX, minZ, side, () -> {}, valleys, cooling,
                        RetreatGroundOperator::annualSnowMeltFromPositiveDegreeDays), identity);
                var result = SeededCirqueHistory.evolve(input, identity, rock, minX, minZ, () -> {}, cooling);
                int occupied = 0, warm = 0, rockMetre = 0;
                double maxIce = 0, maxWall = 0, maxBasal = 0;
                for (int z = half - radius; z <= half + radius; z++) for (int x = half - radius; x <= half + radius; x++) {
                    int i = z * side + x;
                    if (result.occupiedStages()[i] > 0) occupied++;
                    if (result.temperateStages()[i] > 0) warm++;
                    if (result.wallCut()[i] >= 1) rockMetre++;
                    maxIce = Math.max(maxIce, result.peakIce()[i]);
                    maxWall = Math.max(maxWall, result.wallCut()[i]);
                    maxBasal = Math.max(maxBasal, result.bedCut()[i]);
                }
                System.out.printf(java.util.Locale.ROOT,
                        "CIRQUE_CLIMATE_SCREEN model=%s seed=%d climate=%s moisture=%s season=%s skeleton=%s"
                                + " x=%d z=%d radius_m=%d halo_nodes=%d cooling_c=%.0f occupied=%d warm=%d"
                                + " max_ice_m=%.2f wall_m=%.3f basal_m=%.3f wall_cells_at_least_1m=%d%n",
                        model, identity.seed(), zone, identity.moistureClass(), identity.seasonCode(),
                        identity.landformSkeleton(), bestX * spacing, bestZ * spacing, radius * spacing, halo,
                        cooling, occupied, warm,
                        maxIce, maxWall, maxBasal, rockMetre);
            }
        }
    }

    private static void surveyHostMorphometry(String model) {
        int side = 161, spacing = 24, min = -(side / 2) * spacing;
        for (int seed : new int[]{73, 74, 75, 76}) {
            var relief = engine(seed, model).inheritedRelief();
            double[] height = new double[side * side];
            relief.fillProcessWindow(min, min, spacing, side, height, () -> {});
            double[] slope = new double[(side - 2) * (side - 2)];
            int steep = 0, index = 0;
            for (int z = 1; z < side - 1; z++) for (int x = 1; x < side - 1; x++) {
                int i = z * side + x;
                double east = (height[i + 1] - height[i - 1]) / (2 * spacing);
                double south = (height[i + side] - height[i - side]) / (2 * spacing);
                double degrees = Math.toDegrees(Math.atan(Math.hypot(east, south)));
                slope[index++] = degrees;
                if (degrees >= 35) steep++;
            }
            for (int z : new int[]{0, 5, side - 1}) for (int x : new int[]{0, 5, side - 1}) {
                int worldX = min + x * spacing, worldZ = min + z * spacing;
                if (height[z * side + x] != relief.spectralSplitElevation1m(worldX, worldZ))
                    throw new AssertionError("bulk/point inherited bed mismatch at " + worldX + "," + worldZ);
            }
            java.util.Arrays.sort(slope);
            double mean = java.util.Arrays.stream(slope).average().orElseThrow();
            System.out.printf(java.util.Locale.ROOT,
                    "HOST_MORPHOMETRY model=%s seed=%d cells=%d slope_mean_deg=%.2f slope_p50_deg=%.2f slope_p90_deg=%.2f slope_ge35_fraction=%.4f%n",
                    model, seed, slope.length, mean, slope[slope.length / 2], slope[9 * slope.length / 10], (double) steep / slope.length);
        }
    }

    private static void surveyRegionalVariants(String model) {
        int totalSites = 0, totalHits = 0;
        for (var climate : List.of(ClimateTerrainDecisionDraft.ThermalZone.Do, ClimateTerrainDecisionDraft.ThermalZone.Dc)) {
            long seed = climate == ClimateTerrainDecisionDraft.ThermalZone.Do ? 75 : 76;
            var identity = recommendedWorld(climate, seed, model);
            var terrain = new S2MacroPatchEngine(seed, identity);
            double elaY = com.geolab.worldgen.v5.climate.ElevationMappingMatrix.effectiveElaY(
                    identity.climateThermalCode(), identity.moistureClass());
            double bias = RetreatGroundOperator.massBalanceTemperatureBias(identity);
            double airOffset = GlacialClimateForcing.airTemperatureOffset(identity);
            double contrast = GlacialSnowSeason.contrast(identity);
            int side = 161, spacing = 24, min = -(side / 2) * spacing, radius = 4;
            double[] host = new double[side * side];
            terrain.inheritedRelief().fillProcessWindow(min, min, spacing, side, host, () -> {});
            var summits = new ArrayList<HostSummit>();
            for (int z = radius; z < side - radius; z++) for (int x = radius; x < side - radius; x++) {
                int index = z * side + x;
                double top = host[index];
                boolean maximum = true;
                for (int dz = -2; dz <= 2 && maximum; dz++) for (int dx = -2; dx <= 2; dx++)
                    if ((dx != 0 || dz != 0) && host[index + dz * side + dx] >= top) maximum = false;
                if (!maximum) continue;
                double[] drops = new double[8];
                for (int k = 0; k < drops.length; k++) {
                    double angle = k * Math.PI / 4;
                    int dx = (int) Math.round(radius * Math.cos(angle)), dz = (int) Math.round(radius * Math.sin(angle));
                    drops[k] = top - host[index + dz * side + dx];
                }
                java.util.Arrays.sort(drops);
                int worldX = min + x * spacing, worldZ = min + z * spacing;
                double latitude = PlanetaryCoordinateSystem.effectiveLatitude(worldX, worldZ, identity.equatorZ(), identity.planetWaveSeed());
                double mean = L7ClimateFields.calculateSeaLevelTemp(latitude, identity.climateThermalCode()) + airOffset;
                double amplitude = L7ClimateFields.calculateSeasonalAmplitude(latitude, identity.climateThermalCode());
                double moisture = L7ClimateFields.calculateMoisturePotential(latitude, identity.moistureClass());
                double coldAir = mean - L7ClimateFields.LAPSE_RATE * (top - L7ClimateFields.SEA_LEVEL_Y) - 6;
                double meltIndex = coldAir + bias;
                double melt = RetreatGroundOperator.annualSnowMeltFromPositiveDegreeDays(meltIndex, amplitude);
                if (S2MacroPatchEngine.hasAspectMelt(model))
                    melt *= GlacialSolarMelt.factorOnSurface(latitude, host, side, x, z, spacing);
                double balance = Double.isNaN(contrast)
                        ? RetreatGroundOperator.annualColdIceBalance(meltIndex, amplitude, moisture, melt)
                        : RetreatGroundOperator.iceBalanceFromSnow(
                                GlacialSnowSeason.snowWater(coldAir, meltIndex, amplitude, moisture, contrast), melt);
                summits.add(new HostSummit(worldX, worldZ, top, .5 * (drops[3] + drops[4]), balance));
            }
            var visited = new ArrayList<HostSummit>();
            List<java.util.Comparator<HostSummit>> orderings = List.of(
                    java.util.Comparator.comparing((HostSummit s) -> s.coldBalance() <= 0)
                            .thenComparing(java.util.Comparator.comparingDouble(HostSummit::medianDrop).reversed()),
                    java.util.Comparator.comparingDouble(s -> Math.abs(s.coldBalance())),
                    java.util.Comparator.comparingDouble(s -> Math.hypot(s.x(), s.z())));
            for (int i = 0; i < orderings.size(); i++) {
                String stratum = List.of("steep_ice_host", "near_cold_ela", "near_spawn").get(i);
                var site = summits.stream().filter(candidate -> visited.stream().noneMatch(prior ->
                                Math.hypot(prior.x() - candidate.x(), prior.z() - candidate.z()) < 256))
                        .min(orderings.get(i));
                if (site.isEmpty()) continue;
                var hostSummit = site.orElseThrow();
                visited.add(hostSummit);
                System.out.printf(java.util.Locale.ROOT,
                        "REGIONAL_PEAK_SITE model=%s seed=%d climate=%s stratum=%s x=%d z=%d y=%.2f inherited_drop_m=%.2f reference_ela_y=%.0f cold_balance_ice_m_per_year=%.4f%n",
                        model, seed, climate, stratum, hostSummit.x(), hostSummit.z(), hostSummit.elevation(),
                        hostSummit.medianDrop(), elaY, hostSummit.coldBalance());
                totalSites++;
                totalHits += surveyVariants(terrain, hostSummit.x(), hostSummit.z(), 96);
            }
        }
        System.out.printf("REGIONAL_PEAK_SUMMARY model=%s sites=%d matching_queries=%d%n",model,totalSites,totalHits);
    }

    private static int surveyVariants(S2MacroPatchEngine terrain, int x, int z, int radius) {
        var keys = List.of("horn_symmetric", "horn_asymmetric", "residual_polyhedral_peak",
                "tall_narrow_peak", "low_stocky_peak", "blunted_top_horn", "double_peak", "main_secondary_peak",
                "toothed_peak", JointedCrown.KEY, "intact_peak_shoulder", "collapsed_peak_shoulder",
                "remnant_peak_shoulder", "breached_peak_shoulder", "immature_blunt_peak", "blunt_peak",
                "truncated_peak", "breached_peak");
        return surveyVariants(terrain, x, z, radius, keys);
    }

    private static int surveyVariants(S2MacroPatchEngine terrain, int x, int z, int radius, List<String> keys) {
        var identity = terrain.worldIdentity();
        var bounds = new S2ObservationSearch.Bounds(x-radius,z-radius,x+radius,z+radius);
        int hits = 0;
        for (String key : keys) {
            var result = S2ObservationSearch.searchLandform(terrain,key,x+.5,z+.5,radius,bounds,()->false);
            String target = result.match().map(m -> m.targetX()+","+m.targetY()+","+m.targetZ()).orElse("-");
            System.out.printf("REFERENCE_CANDIDATE model=%s seed=%d climate=%s skeleton=%s centre=%d,%d radius_m=%d key=%s status=%s target=%s%n",
                    identity.model(), identity.seed(), identity.climateThermalCode(), identity.landformSkeleton(),
                    x, z, radius, key, result.status(), target);
            result.match().ifPresent(match -> System.out.println("REFERENCE_CANDIDATE_DETAIL " + match.detailSummary()));
            if (result.match().isPresent()) hits++;
        }
        return hits;
    }

    private static void surveyClimates(String model) {
        if (!S2MacroPatchEngine.hasBasalThermalGate(model)) throw new IllegalArgumentException("requires thermal history");
        var baseline = S2WorldNbt.prepare(73,model,S2WorldNbt.generationIdentity(model));
        for (String climate : new String[]{"A","B","C","Do","Dc","E","F"}) {
            for (String skeleton : new String[]{"DEEPLY_INCISED_RANGE","ELEVATED_ALPINE_PLATEAU","FAULT_BLOCK_ESCARPMENT"}) {
                var profile = com.geolab.worldgen.v5.climate.ElevationMappingMatrix.resolve(climate,skeleton,"Im-B");
                var identity = S2WorldNbt.prepare(73,model,baseline.generationIdentity(),90_000,45,45_000,
                        baseline.planetWaveSeed(),climate,"Im-B","f","ALPINE_HIGH_MOUNTAIN",skeleton,
                        profile.regionalMinY(),profile.regionalMaxY());
                var terrain = new S2MacroPatchEngine(73, identity);
                var relief = terrain.inheritedRelief();
                var rock = terrain.lithologyField();
                var valleys = new AntecedentValleyOperator(relief, rock, identity);
                int half=SeededCirqueHistory.historyHalo(model)+8, side=2*half+1;
                var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(relief,identity,rock,
                        -half,30-half,side,()->{},valleys),identity);
                var r=SeededCirqueHistory.evolve(input,identity,rock,-half,30-half,()->{});
                int occupied=0,temperate=0;
                double maxIce=0,maxMargin=Double.NEGATIVE_INFINITY,maxWall=0,maxBasal=0;
                for(int z=half-8;z<=half+8;z++) for(int x=half-8;x<=half+8;x++) {
                    int i=z*side+x;
                    if(r.occupiedStages()[i]>0) occupied++;
                    if(r.temperateStages()[i]>0) temperate++;
                    maxIce=Math.max(maxIce,r.peakIce()[i]);
                    if(Double.isFinite(r.maxBasalMarginC()[i])) maxMargin=Math.max(maxMargin,r.maxBasalMarginC()[i]);
                    maxWall=Math.max(maxWall,r.wallCut()[i]);
                    maxBasal=Math.max(maxBasal,r.bedCut()[i]);
                }
                System.out.printf(java.util.Locale.ROOT,
                        "CLIMATE_CIRQUE thermal=%s skeleton=%s occupied=%d temperate=%d ice_max_m=%.2f basal_margin_max_c=%.2f wall_max_m=%.2f basal_max_m=%.2f%n",
                        climate,skeleton,occupied,temperate,maxIce,maxMargin,maxWall,maxBasal);
            }
        }
    }

    private static void surveyHostValleys(String model) throws java.io.IOException {
        for (int seed : new int[]{73,74}) {
            var terrain=engine(seed,model);
            int cx=seed==73 ? 0 : -10, cz=30, radius=16;
            int halo=AntecedentValleyOperator.historyHalo(model);
            int half=radius+halo, side=2*half+1;
            double[] bed=new double[side*side], water=new double[bed.length];
            var identity=terrain.worldIdentity();
            terrain.inheritedRelief().fillProcessWindow((cx-half)*24, (cz-half)*24, 24, side, bed, () -> {});
            for(int z=0;z<side;z++) for(int x=0;x<side;x++) {
                int wx=(cx-half+x)*CirqueWallHistory.SPACING,wz=(cz-half+z)*CirqueWallHistory.SPACING,i=z*side+x;
                double lat=com.geolab.worldgen.v5.climate.PlanetaryCoordinateSystem.effectiveLatitude(wx,wz,
                        identity.equatorZ(),identity.planetWaveSeed());
                water[i]=com.geolab.worldgen.v5.climate.L7ClimateFields.calculateMoisturePotential(lat,identity.moistureClass());
            }
            var valleys=AntecedentValleyOperator.evolveHistory(identity,terrain.lithologyField(),
                    cx-half,cz-half,side,bed,water,()->{});
            try(var writer=java.nio.file.Files.newBufferedWriter(java.nio.file.Path.of("build",model+"-host-valleys-"+seed+".csv"))) {
                writer.write("x,z,initial_bed_m,channel_cut_m,flank_cut_m,downstream_x,downstream_z,runoff_area_m2,open_path,deposited_solid_m\n");
                for(int z=half-radius;z<=half+radius;z++) for(int x=half-radius;x<=half+radius;x++) {
                    int i=z*side+x,j=valleys.route()[i];
                    writer.write(String.format(java.util.Locale.ROOT,"%d,%d,%.6f,%.6f,%.6f,%d,%d,%.6f,%b,%.6f%n",
                            (cx-half+x)*24,(cz-half+z)*24,bed[i],valleys.channelCut()[i],valleys.flankCut()[i],
                            (cx-half+j%side)*24,(cz-half+j/side)*24,valleys.runoffArea()[i],valleys.openPath()[i],valleys.depositedSolid()[i]));
                }
            }
            for (int x=cx-5; x<=cx+5; x++) {
                int i=half*side+x-cx+half;
                System.out.printf(java.util.Locale.ROOT,"HOST_SECTION seed=%d x=%d z=%d bed=%.2f channel=%.2f flank=%.2f%n",
                        seed,x*24,cz*24,bed[i],valleys.channelCut()[i],valleys.flankCut()[i]);
            }
        }
    }

    private static void surveyInheritedPeaks(String model, boolean exportCrowns) throws java.io.IOException {
        int side = 161, spacing = 24, min = -(side / 2) * spacing;
        var output = java.nio.file.Path.of("build", model + "-inherited-peak-population.csv");
        var crownDirectory = java.nio.file.Path.of("build", model + "-inherited-crowns");
        if (exportCrowns) java.nio.file.Files.createDirectories(crownDirectory);
        try (var writer = java.nio.file.Files.newBufferedWriter(output)) {
            writer.write("seed,x,z,height_m,drop25_m,drop50_m,drop100_m,drop150_m,higher_fraction150\n");
            for (int seed : new int[]{1, 2, 3, 4, 73, 74, 75, 76}) {
                var relief = engine(seed, model).inheritedRelief();
                double[] height = new double[side * side];
                relief.fillProcessWindow(min, min, spacing, side, height, () -> {});
                var peaks = new ArrayList<Integer>();
                for (int z = 8; z < side - 8; z++) for (int x = 8; x < side - 8; x++) {
                    int i = z * side + x;
                    boolean maximum = true;
                    for (int dz = -2; dz <= 2 && maximum; dz++) for (int dx = -2; dx <= 2; dx++) {
                        int j = i + dz * side + dx;
                        if (j != i && (height[j] > height[i] || height[j] == height[i] && j < i))
                            maximum = false;
                    }
                    if (maximum) peaks.add(i);
                }
                peaks.sort(java.util.Comparator.<Integer>comparingDouble(i -> height[i]).reversed());
                var selected = new ArrayList<Point>();
                double sum100 = 0, sum150 = 0;
                for (int i : peaks) {
                    int anchorX = min + i % side * spacing, anchorZ = min + i / side * spacing;
                    if (selected.stream().anyMatch(p -> Math.hypot(p.x() - anchorX, p.z() - anchorZ) < 192))
                        continue;
                    int cx = anchorX, cz = anchorZ;
                    double top = relief.spectralSplitElevation1m(cx, cz);
                    for (int dz = -24; dz <= 24; dz++) for (int dx = -24; dx <= 24; dx++) {
                        double y = relief.spectralSplitElevation1m(anchorX + dx, anchorZ + dz);
                        if (y > top) {
                            cx = anchorX + dx;
                            cz = anchorZ + dz;
                            top = y;
                        }
                    }
                    // A maximum on the refinement boundary is an unresolved flank.
                    if (Math.abs(cx - anchorX) == 24 || Math.abs(cz - anchorZ) == 24) continue;
                    selected.add(new Point(cx, cz, (int)Math.round(top)));
                    double[] medians = new double[4];
                    int higher = 0;
                    for (int r = 0; r < medians.length; r++) {
                        int radius = new int[]{25, 50, 100, 150}[r];
                        double[] drops = new double[72];
                        for (int azimuth = 0; azimuth < drops.length; azimuth++) {
                            double angle = Math.toRadians(5 * azimuth);
                            // Match the measured DEM comparison's bilinear 2 m grid.
                            double gx = radius * Math.sin(angle) / 2, gz = -radius * Math.cos(angle) / 2;
                            int ix = (int) Math.floor(gx), iz = (int) Math.floor(gz);
                            double fx = gx - ix, fz = gz - iz, ring = 0;
                            for (int dz = 0; dz < 2; dz++) for (int dx = 0; dx < 2; dx++)
                                ring += (dx == 0 ? 1 - fx : fx) * (dz == 0 ? 1 - fz : fz)
                                        * relief.spectralSplitElevation1m(cx + 2 * (ix + dx), cz + 2 * (iz + dz));
                            drops[azimuth] = top - ring;
                            if (r == 3 && drops[azimuth] < 0) higher++;
                        }
                        java.util.Arrays.sort(drops);
                        medians[r] = .5 * (drops[35] + drops[36]);
                    }
                    writer.write(String.format(java.util.Locale.ROOT,
                            "%d,%d,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.5f%n", seed, cx, cz, top,
                            medians[0], medians[1], medians[2], medians[3], higher / 72.0));
                    if (exportCrowns) {
                        var crown = crownDirectory.resolve(seed + "-" + cx + "-" + cz + ".csv");
                        try (var grid = java.nio.file.Files.newBufferedWriter(crown)) {
                            for (int z = -200; z <= 200; z += 4) {
                                for (int x = -200; x <= 200; x += 4) {
                                    if (x > -200) grid.write(",");
                                    grid.write(Double.toString(relief.spectralSplitElevation1m(cx + x, cz + z)));
                                }
                                grid.newLine();
                            }
                        }
                    }
                    sum100 += medians[2];
                    sum150 += medians[3];
                    if (selected.size() == 8) break;
                }
                System.out.printf(java.util.Locale.ROOT,
                        "INHERITED_PEAK_POPULATION model=%s seed=%d peaks=%d mean_drop100_m=%.2f mean_drop150_m=%.2f%n",
                        model, seed, selected.size(), sum100 / Math.max(1, selected.size()), sum150 / Math.max(1, selected.size()));
            }
        }
        System.out.println("INHERITED_PEAK_POPULATION_FILE " + output);
    }

    private static void exportInherited(String model) throws java.io.IOException {
        for (int seed : new int[]{73, 74}) {
            var relief = engine(seed, model).inheritedRelief();
            int anchorX = seed == 73 ? -2 : -240, anchorZ = 720;
            int radius = 128, centreX = anchorX, centreZ = anchorZ;
            double top = relief.spectralSplitElevation1m(centreX, centreZ);
            int distance = 0;
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dx = -radius; dx <= radius; dx++) {
                    double y = relief.spectralSplitElevation1m(anchorX + dx, anchorZ + dz);
                    int d = dx * dx + dz * dz;
                    if (y > top || y == top && d < distance) {
                        top = y;
                        centreX = anchorX + dx;
                        centreZ = anchorZ + dz;
                        distance = d;
                    }
                }
            }
            var output = java.nio.file.Path.of("build", model + "-inherited-relocated-peak-" + seed + ".csv");
            try (var writer = java.nio.file.Files.newBufferedWriter(output)) {
                for (int north = 200; north >= -200; north -= 2) {
                    for (int east = -200; east <= 200; east += 2) {
                        if (east > -200) writer.write(",");
                        writer.write(Double.toString(relief.spectralSplitElevation1m(centreX + east, centreZ - north)));
                    }
                    writer.newLine();
                }
            }
            System.out.printf(java.util.Locale.ROOT,
                    "PEAK_SURFACE model=%s seed=%d state=inherited positioning=relocated centre=%d,%d top=%.3f censored=%b file=%s%n",
                    model, seed, centreX, centreZ, top,
                    Math.abs(centreX - anchorX) == radius || Math.abs(centreZ - anchorZ) == radius, output);
        }
    }

    private static void exportEvolution(String model) throws java.io.IOException {
        for (int seed : new int[]{73,74}) {
            exportEvolution(model, seed, seed == 73 ? -2 : -240, 720);
        }
    }

    private static void exportEvolution(String model, int seed, int anchorX, int anchorZ) throws java.io.IOException {
        var after = engine(seed,model);
        var before = after.withoutCirqueOccupation();
        int searchRadius = 128;
        for (var terrain : new S2MacroPatchEngine[]{before,after}) {
            String state = terrain==before ? "without-cirques" : "evolved";
            for (boolean relocated : new boolean[]{false,true}) {
                int cx = anchorX, cz = anchorZ, top = terrain.projectColumn(cx,cz).bedrockTop(), distance = 0;
                if (relocated) {
                    for (int dz=-searchRadius; dz<=searchRadius; dz++) for (int dx=-searchRadius; dx<=searchRadius; dx++) {
                        int y = terrain.projectColumn(anchorX+dx,anchorZ+dz).bedrockTop();
                        int d = dx*dx+dz*dz;
                        if (y>top || y==top && d<distance) {
                            top=y; cx=anchorX+dx; cz=anchorZ+dz; distance=d;
                        }
                    }
                }
                String positioning = relocated ? "relocated" : "fixed";
                var output=java.nio.file.Path.of("build",model+"-"+state+"-"+positioning+"-peak-"+seed+".csv");
                try(var writer=java.nio.file.Files.newBufferedWriter(output)) {
                    for(int north=200; north>=-200; north-=2) {
                        for(int east=-200; east<=200; east+=2) {
                            if(east>-200) writer.write(",");
                            writer.write(Integer.toString(terrain.projectColumn(cx+east,cz-north).bedrockTop()));
                        }
                        writer.newLine();
                    }
                }
                System.out.printf("PEAK_SURFACE model=%s seed=%d state=%s positioning=%s centre=%d,%d top=%d censored=%b file=%s%n",
                        model,seed,state,positioning,cx,cz,top,
                        relocated && (Math.abs(cx-anchorX)==searchRadius || Math.abs(cz-anchorZ)==searchRadius),output);
                var metadata = new com.google.gson.JsonObject();
                metadata.addProperty("model", model);
                metadata.addProperty("seed", seed);
                metadata.addProperty("state", state);
                metadata.addProperty("centre_x", cx);
                metadata.addProperty("centre_z", cz);
                metadata.addProperty("top_m", top);
                metadata.addProperty("censored", relocated && (Math.abs(cx-anchorX)==searchRadius || Math.abs(cz-anchorZ)==searchRadius));
                java.nio.file.Files.writeString(java.nio.file.Path.of(output + ".json"), metadata.toString());
            }
        }
    }

    private static void surveyDuration(String model) {
        if (!S2MacroPatchEngine.BASAL_SEDIMENT_VERSION.equals(model))
            throw new IllegalArgumentException("duration control requires the v29 baseline");
        for (int seed : new int[]{73,74}) {
            var terrain = engine(seed,model);
            var identity = terrain.worldIdentity();
            var valleys = new AntecedentValleyOperator(terrain.inheritedRelief(),terrain.lithologyField(),identity);
            int halo = SeededCirqueHistory.historyHalo(model);
            int cx=seed==73 ? 0 : -10, cz=30, half=halo+8, side=2*half+1;
            var input=SeededCirqueHistory.occupationStock(SeededCirqueHistory.sample(terrain.inheritedRelief(),identity,
                    terrain.lithologyField(),cx-half,cz-half,side,()->{},valleys),identity);
            for (int years : new int[]{5_000,20_000,80_000,160_000,400_000}) {
                var r = CirqueWallHistory.evolveThermalBasalSediment(input,()->{},years);
                int centre=half*side+half;
                double[] drops=new double[72];
                for (int d=0; d<drops.length; d++) {
                    double angle=Math.toRadians(5*d), x=half+100*Math.sin(angle)/CirqueWallHistory.SPACING,
                            z=half-100*Math.cos(angle)/CirqueWallHistory.SPACING;
                    int ix=(int)Math.floor(x), iz=(int)Math.floor(z);
                    double fx=x-ix, fz=z-iz, ring=0;
                    for (int dz=0;dz<2;dz++) for (int dx=0;dx<2;dx++) {
                        int i=(iz+dz)*side+ix+dx;
                        ring += (dx==0 ? 1-fx : fx)*(dz==0 ? 1-fz : fz)
                                *(input.bed()[i]-r.wallCut()[i]-r.bedCut()[i]);
                    }
                    drops[d]=input.bed()[centre]-r.wallCut()[centre]-r.bedCut()[centre]-ring;
                }
                java.util.Arrays.sort(drops);
                double cut=java.util.Arrays.stream(r.wallCut()).sum()+java.util.Arrays.stream(r.bedCut()).sum();
                double solid=java.util.Arrays.stream(r.depositedSolid()).sum();
                double initialAlluvium = input.initialAlluvialSolid() == null ? 0
                        : java.util.Arrays.stream(input.initialAlluvialSolid()).sum();
                double remainingAlluvium = java.util.Arrays.stream(r.remainingAlluvialSolid()).sum();
                if (Math.abs(cut+initialAlluvium-solid-remainingAlluvium)>1e-9*Math.max(1,cut+initialAlluvium))
                    throw new AssertionError("duration sweep mineral closure");
                // Only the supported interior contributes to reported process maxima.
                double maxWall = 0, maxBasal = 0;
                for (int z = half-8; z <= half+8; z++) for (int x = half-8; x <= half+8; x++) {
                    int i = z*side+x;
                    maxWall = Math.max(maxWall,r.wallCut()[i]);
                    maxBasal = Math.max(maxBasal,r.bedCut()[i]);
                }
                System.out.printf(java.util.Locale.ROOT,
                        "DURATION_SENSITIVITY seed=%d effective_years=%d coarse_fixed_100m_drop_median=%.3f wall_max=%.3f basal_max=%.3f%n",
                        seed,years,(drops[35]+drops[36])/2,maxWall,maxBasal);
            }
        }
    }

    private static void surveyCirqueBudget(String model, boolean unitMeltControl) throws java.io.IOException {
        boolean thermal = S2MacroPatchEngine.hasBasalThermalGate(model);
        if (unitMeltControl && (!S2MacroPatchEngine.hasSliding(model) || thermal))
            throw new IllegalArgumentException("unit melt control requires a legacy melt-season candidate");
        for (int seed : new int[]{73,74}) {
            var terrain = engine(seed,model);
            var identity = terrain.worldIdentity();
            var valleys = S2MacroPatchEngine.hasAntecedentValleys(model)
                    ? new AntecedentValleyOperator(terrain.inheritedRelief(),terrain.lithologyField(),identity) : null;
            int centreX = seed==73 ? 0 : -10;
            int centreZ = 30, radius = 8;
            int halo = SeededCirqueHistory.historyHalo(model);
            int half = radius+halo, side = 2*half+1;
            var input = SeededCirqueHistory.sample(terrain.inheritedRelief(),identity,
                    terrain.lithologyField(),centreX-half,centreZ-half,side,()->{},valleys);
            input = SeededCirqueHistory.occupationStock(input,identity);
            var snow = input.annualSnowWater() == null ? null : CirqueSnowRedistribution.redistribute(
                    side, input.bed(), input.annualSnowWater(), () -> {});
            // Diagnostic intervention on one proxy, with the same bed, ice and rock inputs.
            // A value of one does not establish a temperate bed or a valid thermal solution.
            if (unitMeltControl) {
                double[] melt = new double[input.meltSeason().length];
                java.util.Arrays.fill(melt, 1);
                input = new CirqueWallHistory.Input(input.side(),input.bed(),input.floor(),
                        input.fractureDepth(),input.coldIce(),input.frostActivity(),melt);
            }
            long started = System.nanoTime();
            var result = SeededCirqueHistory.evolve(input,identity,terrain.lithologyField(),centreX-half,centreZ-half,()->{});
            double elapsedSeconds = (System.nanoTime() - started) / 1e9;
            double beforeSolid=input.initialAlluvialSolid()==null ? 0 : java.util.Arrays.stream(input.initialAlluvialSolid()).sum();
            double removed=java.util.Arrays.stream(result.wallCut()).sum()+java.util.Arrays.stream(result.bedCut()).sum();
            double stored=java.util.Arrays.stream(result.depositedSolid()).sum()+java.util.Arrays.stream(result.remainingAlluvialSolid()).sum();
            if(Math.abs(beforeSolid+removed-stored)>1e-9*Math.max(1,beforeSolid+removed))
                throw new AssertionError("cirque and antecedent alluvium mineral closure");
            String control = unitMeltControl ? "unit-melt" : "native";
            String suffix = unitMeltControl ? "-unit-melt" : "";
            var output = java.nio.file.Path.of("build",model+"-cirque-budget-"+seed+suffix+".csv");
            double wall=0,basal=0,deposit=0,maxWall=0,maxBasal=0;
            int occupied=0, occupiedZeroMelt=0, temperateNodes=0, temperateStages=0, occupiedStages=0;
            double maxIce=0, maxMargin=Double.NEGATIVE_INFINITY;
            int snowDonors = 0;
            int coldFlowPhases = 0, stableIcePhases = 0, stableHeatPhases = 0, sustainedPhases = 0;
            double maxSnowChange = 0;
            try (var writer = java.nio.file.Files.newBufferedWriter(output)) {
                writer.write("x,z,initial_bed_m,cold_supply_m,frost_fraction,melt_fraction,peak_ice_m,throughput_m,wall_cut_m,basal_cut_m,deposited_solid_m,cold_initial_bed_mean_c,occupied_stages,temperate_stages,max_basal_margin_c,initial_annual_snow_water_m,initial_retained_snow_water_m,initial_snow_export_water_m,cold_flow_phases,stable_ice_cold_phases,stable_heat_cold_phases,sustained_phases\n");
                for (int z=half-radius;z<=half+radius;z++) {
                    for (int x=half-radius;x<=half+radius;x++) {
                        int i=z*side+x;
                        var evidence = result.flowEvidence();
                        int cold = evidence == null ? 0 : evidence.phasesWith(i, CirqueFlowEvidence.COLD);
                        int stableIce = evidence == null ? 0 : evidence.phasesWith(i, CirqueFlowEvidence.COLD | CirqueFlowEvidence.ICE_STABLE);
                        int stableHeat = evidence == null ? 0 : evidence.phasesWith(i, CirqueFlowEvidence.COLD | CirqueFlowEvidence.HEAT_STABLE);
                        int sustained = evidence == null ? 0 : evidence.phasesWith(i, CirqueFlowEvidence.SUSTAINED);
                        coldFlowPhases += cold;
                        stableIcePhases += stableIce;
                        stableHeatPhases += stableHeat;
                        sustainedPhases += sustained;
                        wall+=result.wallCut()[i]; basal+=result.bedCut()[i];
                        deposit+=result.depositedSolid()[i];
                        maxWall=Math.max(maxWall,result.wallCut()[i]);
                        maxBasal=Math.max(maxBasal,result.bedCut()[i]);
                        maxIce=Math.max(maxIce,result.peakIce()[i]);
                        if (snow != null) {
                            if (snow.exportedWater()[i] > 0) snowDonors++;
                            maxSnowChange = Math.max(maxSnowChange,
                                    Math.abs(snow.retainedWater()[i] - input.annualSnowWater()[i]));
                        }
                        if(result.peakIce()[i]>0) {
                            occupied++;
                            if(!thermal && input.meltSeason()[i]==0) occupiedZeroMelt++;
                        }
                        if (thermal) {
                            if (result.temperateStages()[i] > 0) temperateNodes++;
                            temperateStages += result.temperateStages()[i];
                            occupiedStages += result.occupiedStages()[i];
                            if (result.occupiedStages()[i] > 0) maxMargin = Math.max(maxMargin, result.maxBasalMarginC()[i]);
                        }
                        writer.write(String.format(java.util.Locale.ROOT,
                                "%d,%d,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%.6f,%d,%d,%.6f,%.9f,%.9f,%.9f,%d,%d,%d,%d%n",
                                (centreX-half+x)*CirqueWallHistory.SPACING,
                                (centreZ-half+z)*CirqueWallHistory.SPACING,input.bed()[i],
                                input.coldIce()[i],input.frostActivity()[i],thermal ? Double.NaN : input.meltSeason()[i],
                                result.peakIce()[i],result.transportedIce()[i],result.wallCut()[i],
                                result.bedCut()[i],result.depositedSolid()[i],
                                thermal ? input.coldMeanAtInitialBedC()[i] : Double.NaN,
                                result.occupiedStages()[i],result.temperateStages()[i],result.maxBasalMarginC()[i],
                                snow == null ? Double.NaN : input.annualSnowWater()[i],
                                snow == null ? Double.NaN : snow.retainedWater()[i],
                                snow == null ? Double.NaN : snow.exportedWater()[i], cold, stableIce, stableHeat, sustained));
                    }
                }
            }
            int nodes=(2*radius+1)*(2*radius+1);
            System.out.printf(java.util.Locale.ROOT,
                    "CIRQUE_BUDGET model=%s control=%s seed=%d nodes=%d occupied=%d occupied_zero_melt=%d wall_mean=%.4f wall_max=%.4f basal_mean=%.4f basal_max=%.4f deposit_mean=%.4f max_ice=%.4f file=%s%n",
                    model,control,seed,nodes,occupied,thermal ? -1 : occupiedZeroMelt,wall/nodes,maxWall,
                    basal/nodes,maxBasal,deposit/nodes,maxIce,output);
            if (thermal) System.out.printf(java.util.Locale.ROOT,
                    "BASAL_THERMAL seed=%d temperate_nodes=%d temperate_node_stages=%d occupied_node_stages=%d max_basal_margin_c=%.4f%n",
                    seed,temperateNodes,temperateStages,occupiedStages,maxMargin);
            if (result.flowEvidence() != null) System.out.printf(java.util.Locale.ROOT,
                    "CIRQUE_OCCUPATION seed=%d cold_flow_phases=%d stable_ice_cold_phases=%d stable_heat_cold_phases=%d sustained_phases=%d%n",
                    seed, coldFlowPhases, stableIcePhases, stableHeatPhases, sustainedPhases);
            if (snow != null) System.out.printf(java.util.Locale.ROOT,
                    "INITIAL_SNOW_BUDGET seed=%d interior_donors=%d max_local_change_water_m=%.9f full_window_truncated_fraction=%.9g residual_water_m=%.9g side=%d history_seconds=%.3f%n",
                    seed, snowDonors, maxSnowChange, snow.truncatedWater() / snow.snowfallWater(),
                    snow.residualWater(), side, elapsedSeconds);
        }
    }

    private static void surveyMassifs(String model) {
        int groups=0,rows=0,caused=0;
        for(int seed:new int[]{73,74,75,76}) {
            var engine=engine(seed,model);
            for(int[] origin:origins(engine).stream().skip(4).toList()) {
                int width=384,x0=origin[0]-width/2,z0=origin[1]-width/2;
                int[] heights=new int[width*width];
                for(int cz=z0>>4;cz<=(z0+width-1)>>4;cz++)
                    for(int cx=x0>>4;cx<=(x0+width-1)>>4;cx++) {
                        var columns=engine.projectChunkColumns(cx,cz);
                        for(int z=Math.max(z0,cz*16);z<Math.min(z0+width,cz*16+16);z++)
                            for(int x=Math.max(x0,cx*16);x<Math.min(x0+width,cx*16+16);x++)
                                heights[(z-z0)*width+x-x0]=columns[(z&15)*16+(x&15)].bedrockTop();
                    }
                var parents=new HashMap<Point,List<RankedPair>>();
                MetreSummitTopology.observeFinalSurface(
                        new StagedMetrePatch.Bounds(x0,z0,width,width),
                        "s2-massif-survey",(x,z)->heights[(z-z0)*width+x-x0],3,heights.length,
                        pair->parents.computeIfAbsent(pair.higher(),p->new ArrayList<>()).add(pair));
                for(var entry:parents.entrySet()) {
                    if(entry.getValue().size()<2) continue;
                    groups++;
                    var tops=new ArrayList<Summit>();
                    tops.add(new Summit(entry.getKey(),Optional.empty(),0,Extent.BOUNDARY_CENSORED));
                    for(var pair:entry.getValue())
                        tops.add(new Summit(pair.secondary(),Optional.of(pair.saddle()),
                                pair.secondary().solidTopY()-pair.saddle().solidTopY(),
                                Extent.CLOSED_IN_SUPPORT));
                    var m=new LocalPeakCrown.Measurement(tops);
                    if(!ToothedCrown.hasToothRow(m)) continue;
                    rows++;
                    var proof=ToothedCrown.measure(m,(x,z)->x>=x0 && z>=z0 && x-x0<width && z-z0<width
                            ? heights[(z-z0)*width+x-x0] : Integer.MIN_VALUE,(x,z)->(int)Math.round(
                            engine.inheritedRelief().spectralSplitElevation1m(x,z)),()->{});
                    if(proof.isPresent()) caused++;
                    System.out.printf("MASSIF_ROW seed=%d root=%s teeth=%d caused=%s%n",
                            seed,entry.getKey(),tops.size(),proof.isPresent());
                }
                System.out.printf("MASSIF_SCAN seed=%d origin=%d,%d cumulative_groups=%d rows=%d caused=%d%n",
                        seed,origin[0],origin[1],groups,rows,caused);
            }
        }
        System.out.printf("MASSIF_RESULT groups=%d rows=%d caused=%d%n",groups,rows,caused);
    }

    private static java.util.List<int[]> origins(S2MacroPatchEngine engine) {
        var sites=new java.util.ArrayList<int[]>(java.util.List.of(new int[]{0,720,256},
                new int[]{-512,512,256},new int[]{512,-512,256},new int[]{0,0,256}));
        int side=129, spacing=32;
        double[] bed=new double[side*side];
        for(int z=0;z<side;z++) for(int x=0;x<side;x++)
            bed[z*side+x]=engine.inheritedRelief().spectralSplitElevation1m((x-side/2)*spacing,(z-side/2)*spacing);
        var peaks=new java.util.ArrayList<int[]>();
        for(int z=1;z<side-1;z++) for(int x=1;x<side-1;x++) {
            int i=z*side+x;
            boolean high=true;
            for(int dz=-1;dz<=1;dz++) for(int dx=-1;dx<=1;dx++)
                if((dz!=0 || dx!=0) && bed[i+dz*side+dx]>=bed[i]) high=false;
            if(high) peaks.add(new int[]{(x-side/2)*spacing,(z-side/2)*spacing,72,(int)Math.round(bed[i])});
        }
        peaks.sort(java.util.Comparator.<int[]>comparingInt(p->p[3]).reversed());
        sites.addAll(peaks.stream().limit(24).toList());
        return sites;
    }
}
