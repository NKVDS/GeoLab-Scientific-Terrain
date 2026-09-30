package com.geolab.worldgen;

import com.geolab.GeoLab;
import com.geolab.GeoLabCommands;
import com.geolab.worldgen.v3.ScientificTerrainV3;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/** Actual packaged V3 block audit; opt-in and restricted to disposable QA worlds. */
public final class ScientificRuntimeAudit {
    private record Probe(ServerLevel level,BlockPos pos,boolean ice){}
    private static final List<Probe> WATER=new ArrayList<>();
    private record UndergroundProbe(ServerLevel level,BlockPos pos,boolean wet){}
    private record ForcedChunk(ServerLevel level,int x,int z){}
    private static final List<UndergroundProbe> UNDERGROUND=new ArrayList<>();
    private record MaterialProbe(ServerLevel level,BlockPos pos,net.minecraft.world.level.block.state.BlockState expected){}
    private static final List<MaterialProbe> MATERIALS=new ArrayList<>();
    private static final List<MaterialProbe> SNOW=new ArrayList<>();
    private static final Set<ForcedChunk> UNDERGROUND_CHUNKS=new java.util.HashSet<>();
    private static MinecraftServer active;
    private static int ticks;
    private static boolean aborted;
    private ScientificRuntimeAudit(){}
    public static void onStarted(ServerStartedEvent event){
        if(!Boolean.getBoolean("geolab.scientificAudit"))return;
        if(!event.getServer().getWorldData().getLevelName().startsWith("geolab-v3-validation-")){
            GeoLab.LOGGER.error("GEOLAB_V3_AUDIT_REFUSED not_an_isolated_world no_world_changes=true");return;
        }
        try{
            WATER.clear();UNDERGROUND.clear();MATERIALS.clear();SNOW.clear();UNDERGROUND_CHUNKS.clear();ticks=0;aborted=false;
            require(event.getServer().getWorldData().getLevelName().startsWith("geolab-v3-validation-"),"Not an isolated V3 QA world");
            String source=GeoLab.class.getProtectionDomain().getCodeSource().getLocation().toString();
            require(source.contains(".jar"),"Audit must load the actual JAR");
            GeoLab.LOGGER.info("GEOLAB_V3_CODE_SOURCE {}",source);
            auditTillContract();
            int profiles=0;
            for(ServerLevel level:event.getServer().getAllLevels()){
                HornPeakDensityFunction density=GeoLabCommands.density(level);
                if(density==null||density.scientific()==null)continue;
                ScientificTerrainV3 model=density.scientific();profiles++;
                require(model.seed()==level.getSeed(),"Actual world seed not bound");
                int rock=0,lake=0,dry=0,moraine=0;
                Set<String> targets=new java.util.HashSet<>();
                for(int rz=-1;rz<=0;rz++)for(int rx=-1;rx<=0;rx++){
                    var site=model.site(rx,rz);
                    for(var target:model.targets(rx,rz)){
                        targets.addAll(target.labels());
                        int x=(int)Math.floor(target.x()),z=(int)Math.floor(target.z());
                        var col=density.column(x,z);
                        level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                        BlockPos bed=new BlockPos(x,(int)Math.floor(col.surface())-1,z);
                        if(col.density(bed.getY())>0)require(!level.getBlockState(bed).isAir(),"Missing terrain under target "+target.id());
                        require(level.getBlockState(new BlockPos(x,-64,z)).is(Blocks.BEDROCK),"Surface Feature not active");
                        if(target.labels().contains("geolab:roche_moutonnee")||target.labels().contains("geolab:erratic"))rock++;
                        if(target.labels().contains("geolab:moraine"))moraine++;
                    }
                    for(var b:model.lakes(rx,rz)){
                        int x=(int)Math.round(b.x()),z=(int)Math.round(b.z());
                        var col=density.column(x,z);
                        require(Math.abs(col.surface()-model.dryHeight(x,z))<1e-8,"Water changed dry host (artificial bank)");
                        if(!col.hasWater()){dry++;continue;}
                        level.getChunk(Math.floorDiv(x,16),Math.floorDiv(z,16));
                        BlockPos water=new BlockPos(x,(int)Math.floor(col.waterLevel())-1,z);
                        var actual=level.getBlockState(water);
                        require(actual.is(Blocks.WATER)||(col.shoreIce()&&actual.is(Blocks.ICE)),"Missing expected lake water at "+water+" actual="+actual);
                        require(col.waterLevel()<=b.spill(),"Water above natural exit");
                        level.setChunkForced(Math.floorDiv(x,16),Math.floorDiv(z,16),true);
                        WATER.add(new Probe(level,water,col.shoreIce()));lake++;
                    }
                }
                require(rock>0&&moraine>0,"Recommended microforms absent");
                require(lake>0&&dry>0,"Wet/dry counterexample sampling incomplete");
                if(model.profile().equals("typical_landscape")||model.profile().equals("talus_rock_glacier"))auditMaterials(level,density);
                if(model.profile().equals("typical_landscape")){
                    ScientificMoraineRuntimeAudit.run(level,density);
                    auditSnow(level,density);
                    auditSubsurface(level,density);
                    auditCommands(level,density);
                }
                if(model.profile().equals("cirque_lake")){auditFloorSlots(level,density);auditBasinMorphology(level,density);auditOverdeepenings(level,density);}
                if(model.profile().equals("u_valley")){auditValleyProfiles(level,density);auditBroadTroughs(level,density);}
                if(model.profile().equals("u_valley")||model.profile().equals("cirque_lake"))auditInfill(level,density);
                if(model.profile().equals("ridge_labyrinth"))auditRidges(level,density);
                if(model.profile().equals("horn_peak")){auditPeaks(level,density);auditCollapse(level,density);}
                if(model.profile().equals("talus_rock_glacier")){auditTalus(level,density);auditRelicts(level,density);}
                GeoLab.LOGGER.info("GEOLAB_V3_PROFILE_OK profile={} seed={} wet={} dry={} small_rocks={} moraines={} target_labels={}",model.profile(),model.seed(),lake,dry,rock,moraine,targets);
            }
            require(profiles==6,"All six V3 profiles required");
            active=event.getServer();active.setWeatherParameters(0,6000,true,false);
            GeoLab.LOGGER.info("GEOLAB_V3_STATIC_OK profiles={} water_probes={}",profiles,WATER.size());
        }catch(Throwable failure){
            GeoLab.LOGGER.error("GEOLAB_V3_AUDIT_FAILED",failure);
            // Abort remains failure. Release on a normal tick, then allow queued
            // chunk work to drain before stopping this disposable server.
            aborted=true;active=event.getServer();ticks=0;
        }
    }
    public static void onTick(ServerTickEvent.Post event){
        if(event.getServer()!=active)return;
        ticks++;
        if(aborted){
            if(ticks==1){releaseWaterChunks();releaseUndergroundChunks();}
            if(ticks>=40){GeoLab.LOGGER.info("GEOLAB_V3_AUDIT_ABORTED ticks={} success=false",ticks);active=null;event.getServer().halt(false);}
            return;
        }
        if(ticks<240)return;
        try{
            for(Probe p:WATER){for(int i=0;i<50;i++)p.level.tickPrecipitation(p.pos);
                var state=p.level.getBlockState(p.pos);
                require(state.is(Blocks.WATER)||(p.ice&&state.is(Blocks.ICE)),"Lake changed after ticks "+p.pos+" actual="+state);
            }
            int undergroundWater=0,undergroundAir=0;
            for(UndergroundProbe p:UNDERGROUND){
                var state=p.level.getBlockState(p.pos);
                if(p.wet){require(state.is(Blocks.WATER),"Underground water lost/frozen after ticks at "+p.pos+" actual="+state);undergroundWater++;}
                else{require(state.isAir(),"Dry fracture flooded/filled after ticks at "+p.pos+" actual="+state);undergroundAir++;}
            }
            GeoLab.LOGGER.info("GEOLAB_V3_SUBSURFACE_LIVE_OK ticks={} water={} intentional_air={}",ticks,undergroundWater,undergroundAir);
            for(MaterialProbe p:MATERIALS)require(p.level.getBlockState(p.pos).equals(p.expected),"Material moved after generation at "+p.pos);
            GeoLab.LOGGER.info("GEOLAB_V3_MATERIAL_LIVE_OK ticks={} voxels={}",ticks,MATERIALS.size());
            for(MaterialProbe p:SNOW){
                for(int i=0;i<50;i++)p.level.tickPrecipitation(p.pos);
                require(p.level.getBlockState(p.pos).equals(p.expected),"Planned snow or bare control changed at "+p.pos);
            }
            GeoLab.LOGGER.info("GEOLAB_V3_SNOW_LIVE_OK ticks={} probes={}",ticks,SNOW.size());
            GeoLab.LOGGER.info("GEOLAB_V3_AUDIT_OK profiles=6 ticks={} water_probes={}",ticks,WATER.size());
        }catch(Throwable failure){GeoLab.LOGGER.error("GEOLAB_V3_AUDIT_FAILED",failure);}
        finally{releaseWaterChunks();releaseUndergroundChunks();active=null;event.getServer().halt(false);}
    }
    private static void require(boolean v,String m){if(!v)throw new IllegalStateException(m);}

    private static void auditValleyProfiles(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();int hanging=0,steps=0,erased=0;int[] columns={0};
        for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++)for(var route:model.site(rx,rz).outlets()){
            if(route.grade()==null)continue;
            var intended=com.geolab.worldgen.v3.ValleyLongProfile.measure(route,model::dryHeight);
            if(!intended.visible()){erased++;continue;}
            boolean stair=route.grade().kind()==com.geolab.worldgen.v3.ValleyLongProfile.Kind.ROCK_BAR_STEPS;
            if(stair?steps>=2:hanging>=2)continue;
            var realized=com.geolab.worldgen.v3.ValleyLongProfile.measure(route,(px,pz)->{
                int x=(int)Math.round(px),z=(int)Math.round(pz);var col=density.column(x,z);
                var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
                if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
                int expected=(int)Math.floor(col.surface()),actual=Integer.MIN_VALUE;
                for(int y=expected+2;y>=expected-2;y--){
                    var state=level.getBlockState(new BlockPos(x,y,z));
                    if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){actual=y;break;}
                }
                require(actual!=Integer.MIN_VALUE&&Math.abs(actual-col.surface())<=1.01,"Valley profile did not reach actual solid surface at "+x+","+z);
                columns[0]++;return actual;
            });
            require(realized.visible(),"Valley variant erased by block realization: "+route.grade().id()+" measured="+realized);
            require(model.targets(rx,rz).stream().anyMatch(t->t.id().equals(route.grade().id())&&t.labels().contains(route.grade().label())),"Measured valley omitted from nearest index");
            GeoLab.LOGGER.info("GEOLAB_V3_VALLEY_VARIANT_OK kind={} id={} relief={} visible_steps={} anchor={},{}",route.grade().kind(),route.grade().id(),realized.relief(),realized.visibleSteps(),realized.x(),realized.z());
            if(stair)steps++;else hanging++;
        }
        require(hanging>0&&steps>0&&erased>0,"Need both realized valley variants and erased-intent counterexamples");
        GeoLab.LOGGER.info("GEOLAB_V3_VALLEY_PROFILES_OK hanging={} stairs={} erased_intents={} solid_columns={}",hanging,steps,erased,columns[0]);
    }

    private static void auditOverdeepenings(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();var kinds=java.util.EnumSet.noneOf(com.geolab.worldgen.v3.Overdeepening.Kind.class);
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        int columns=0,exposed=0,negative=0,buried=0;
        for(int rz=-3;rz<=3&&(kinds.size()<3||negative==0);rz++)for(int rx=-3;rx<=3&&(kinds.size()<3||negative==0);rx++){
            var targets=model.targets(rx,rz);
            for(var basin:model.overdeepenings(rx,rz).basins()){
                var s=basin.shape();if(kinds.contains(s.kind()))continue;
                var lake=model.lakes(rx,rz).stream().filter(l->l.id().equals(s.parent().id())).findFirst().orElseThrow();
                if(!lake.hasBlockWater()||!lake.morphology().overdeepened())continue;
                var target=targets.stream().filter(t->t.id().equals(lake.id()+"/basin")&&t.labels().contains("geolab:overdeepened_basin")).findFirst().orElseThrow();
                int count=0,low=0,coveredLow=0;double relief=0;
                for(var p:basin.candidate().columns()){
                    if(Math.floorMod(p.x(),4)!=0||Math.floorMod(p.z(),4)!=0)continue;
                    // Sample the accepted spatial field, not the old analytic
                    // proposal: withdrawn excavation is not actual ice erosion.
                    double removal=basin.removal(p.x(),p.z());if(removal<2)continue;
                    int actual=auditBasinSolid(level,density,p.x(),p.z());columns++;count++;
                    require(actual==(int)Math.floor(model.dryHeight(p.x(),p.z())),"Overdeepened floor failed final block realization");
                    relief=Math.max(relief,p.host()-actual);
                    int substrate=(int)Math.floor(model.bedrock(p.x(),p.z()));
                    if(substrate<=s.outlet().h1()-2){
                        if(actual==substrate){low++;exposed++;}
                        else if(actual>substrate){
                            var subpos=new BlockPos(p.x(),substrate,p.z());var rockState=level.getBlockState(subpos);
                            require(rockState.is(Blocks.STONE)||rockState.is(Blocks.ANDESITE),"Buried overdeepened substrate is not actual rock");
                            require(model.materialLayers(p.x(),p.z()).stream().anyMatch(l->l.minY()<=substrate+1&&l.maxY()>=substrate+1),"No material provenance over buried low");
                            MATERIALS.add(new MaterialProbe(level,subpos,rockState));coveredLow++;
                        }
                    }
                    var col=density.column(p.x(),p.z());
                    if(col.hasWater()){
                        var pos=new BlockPos(p.x(),(int)col.waterLevel()-1,p.z());var state=level.getBlockState(pos);
                        require(state.is(Blocks.WATER)||(col.shoreIce()&&state.is(Blocks.ICE)),"Overdeepened lake water missing");
                        WATER.add(new Probe(level,pos,col.shoreIce()));
                    }
                }
                require(count>=16&&low+coveredLow>=3,"No actual broad below-reference substrate");
                if(low<3||relief<10){
                    require(coveredLow>=3,"Missing exposure is not explained by later infill");buried++;
                    GeoLab.LOGGER.info("GEOLAB_V3_OVERDEEPENING_BURIED_OK kind={} owner={},{} actual_covered_low={} exposed_low={} relief={}",s.kind(),rx,rz,coveredLow,low,relief);
                    continue; // A valid filled structure does not replace a required exposed shape.
                }
                kinds.add(s.kind());verified.putIfAbsent("overdeepened_basin",target);
                GeoLab.LOGGER.info("GEOLAB_V3_OVERDEEPENING_SAMPLE kind={} owner={},{} columns={} exposed_low={} relief={} removal_volume={} reference={}",
                        s.kind(),rx,rz,count,low,relief,basin.removedVolume(),s.outlet().h1());
            }
            if(negative==0)for(var lake:model.lakes(rx,rz))if(lake.hasBlockWater()&&!lake.morphology().overdeepened()){
                var a=lake.waterAnchor();var floor=auditWetBasinAnchor(level,density,a.x(),a.z());columns++;
                var waterPos=new BlockPos(a.x(),(int)lake.level()-1,a.z());var waterState=level.getBlockState(waterPos);
                var anchorColumn=density.column(a.x(),a.z());
                require(waterState.is(Blocks.WATER)||(anchorColumn.shoreIce()&&waterState.is(Blocks.ICE)),"Ordinary lake counterexample has no actual water");
                WATER.add(new Probe(level,waterPos,anchorColumn.shoreIce()));
                var target=targets.stream().filter(t->t.id().equals(lake.id()+"/basin")).findFirst().orElseThrow();
                require(!target.labels().contains("geolab:overdeepened_basin"),"Ordinary lake acquired overdeepened label");
                negative++;GeoLab.LOGGER.info("GEOLAB_V3_OVERDEEPENING_COUNTEREXAMPLE_OK owner={},{} x={} z={} profile={} nominal_floor={} actual_support={} nominal_water_depth={} local_water_depth={} passage_voxels={}",rx,rz,a.x(),a.z(),model.profile(),floor.nominalY(),floor.supportY(),lake.level()-floor.nominalY(),lake.level()-floor.supportY(),floor.waterVoxels());break;
            }
        }
        require(kinds.size()==3&&negative>0&&buried>0,"All three exposed shapes, filled substrate and ordinary lake required");
        GeoLab.LOGGER.info("GEOLAB_V3_OVERDEEPENING_STATIC_OK kinds={} solid_columns={} exposed_low={} counterexamples={} buried={}",kinds,columns,exposed,negative,buried);
        auditVariantTeleports(level,density,verified,"OVERDEEPENING",1);
    }

    private static void auditBasinMorphology(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();int positive=0,negative=0,columns=0,water=0;
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        for(int rz=-2;rz<=2&&(positive==0||negative==0);rz++)for(int rx=-2;rx<=2&&(positive==0||negative==0);rx++)
            for(var basin:model.lakes(rx,rz)){
                if(!basin.hasBlockWater())continue;
                var o=basin.morphology();boolean tarn=o.bedrockTarn();
                if(tarn&&positive>0||!tarn&&negative>0)continue;
                var target=model.targets(rx,rz).stream().filter(t->t.id().equals(basin.id()+"/basin")).findFirst().orElseThrow();
                require(target.labels().contains("geolab:bedrock_tarn")==tarn,"Basin label disagrees with substrate/control observation");
                int sampled=0,exposed=0,covered=0;
                var footprint=basin.waterCells();
                var probes=com.geolab.worldgen.v3.BasinWaterFootprint.sample(footprint,32);
                for(var probe:probes){
                    int x=probe.x(),z=probe.z();
                    var col=density.column(x,z);require(col.hasWater(),"Solved block-water footprint disappeared at "+probe);
                    auditWetBasinAnchor(level,density,x,z);columns++;sampled++;
                    int surface=(int)Math.floor(col.surface()),rock=(int)Math.floor(model.bedrock(x,z));
                    if(surface==rock){
                        var state=level.getBlockState(new BlockPos(x,surface,z));
                        require(state.is(Blocks.STONE)||state.is(Blocks.ANDESITE),"Exposed lake bed is not native bedrock");exposed++;
                    }else covered++;
                    var pos=new BlockPos(x,(int)col.waterLevel()-1,z);var state=level.getBlockState(pos);
                    require(state.is(Blocks.WATER)||(col.shoreIce()&&state.is(Blocks.ICE)),"No actual water over observed basin floor");
                    WATER.add(new Probe(level,pos,col.shoreIce()));water++;
                }
                require(sampled>=8,"Insufficient basin footprint samples id="+basin.id()+" actual_footprint="+footprint.size()+" sampled="+sampled);
                GeoLab.LOGGER.info("GEOLAB_V3_BASIN_FOOTPRINT_OK id={} available={} sampled={} full_census={} selection=solved_water_cells",
                        basin.id(),footprint.size(),sampled,sampled==footprint.size());
                if(tarn)require(exposed>0,"No actual exposed-rock sample in bedrock tarn");
                int actualSpill=Integer.MIN_VALUE;
                // Every point of this already-solved escape, not only the lake
                // anchor. This checks the path's actual maximum without raising
                // banks. It is not an exhaustive search of all voxel routes.
                for(var p:basin.outletPath()){
                    actualSpill=Math.max(actualSpill,auditBasinSolid(level,density,p.x(),p.z()));columns++;
                }
                require(actualSpill==(int)Math.floor(basin.spill()),"Actual escape differs from solved natural spill");
                if(tarn){positive++;verified.put("bedrock_tarn",target);}else negative++;
                GeoLab.LOGGER.info("GEOLAB_V3_BASIN_MORPHOLOGY_SAMPLE owner={},{} bedrock_tarn={} overdeepened={} wet_columns={} exposed={} covered={} rock_spill={} surface_spill={} actual_escape={} reference={}",
                        rx,rz,tarn,o.overdeepened(),sampled,exposed,covered,o.bedrockSpill(),o.surfaceSpill(),actualSpill,o.history()==null?"unknown":o.history().fluvialBase());
            }
        require(positive==1&&negative==1,"Need actual bedrock lake and wet non-tarn counterexample");
        GeoLab.LOGGER.info("GEOLAB_V3_BASIN_CLASSIFICATION_OK bedrock_tarns={} wet_counterexamples={} solid_columns={} water_probes={} overdeepening_positive_required=false",positive,negative,columns,water);
        auditVariantTeleports(level,density,verified,"BASIN",1);
    }

    private static com.geolab.worldgen.v3.BasinFloorAudit.Floor auditWetBasinAnchor(ServerLevel level,HornPeakDensityFunction density,int x,int z){
        var col=density.column(x,z);
        var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
        if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
        var openings=col.passages().stream().map(s->new com.geolab.worldgen.v3.BasinFloorAudit.Opening(s.minY(),s.maxY(),s.fill()==SeepageNetwork.Fill.WATER)).toList();
        var floor=com.geolab.worldgen.v3.BasinFloorAudit.verify((int)Math.floor(col.surface()),-60,openings,y->{
            var pos=new BlockPos(x,y,z);boolean water=level.getBlockState(pos).is(Blocks.WATER);
            if(water)UNDERGROUND.add(new UndergroundProbe(level,pos,true));return water;
        },y->{var state=level.getBlockState(new BlockPos(x,y,z));return state.isSolid()&&!state.is(Blocks.ICE)&&!state.is(Blocks.SNOW);});
        auditBasinSolidAt(level,density,x,z,floor.supportY());
        if(floor.waterVoxels()>0)GeoLab.LOGGER.info("GEOLAB_V3_BASIN_OPENING_OK x={} z={} nominal={} support={} profile={}",x,z,floor.nominalY(),floor.supportY(),density.scientific().profile());
        return floor;
    }

    private static int auditBasinSolid(ServerLevel level,HornPeakDensityFunction density,int x,int z){
        return auditBasinSolidAt(level,density,x,z,(int)Math.floor(density.column(x,z).surface()));
    }

    private static int auditBasinSolidAt(ServerLevel level,HornPeakDensityFunction density,int x,int z,int top){
        var col=density.column(x,z);var model=density.scientific();
        require(Math.abs(col.surface()-model.dryHeight(x,z))<1e-8,"Lake water raised the host");
        var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
        if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
        var pos=new BlockPos(x,top,z);var state=level.getBlockState(pos);
        require(state.isSolid()&&!state.is(Blocks.ICE)&&!state.is(Blocks.SNOW),"Missing actual solid lake/outlet bed at "+pos+" actual="+state);
        for(var layer:density.materials(x,z))if(top>=layer.minY()&&top<=layer.maxY()){
            boolean valid=switch(layer.cover()){
                case TILL -> tillMatches(level,pos,layer,state);
                case ERRATIC -> state.is(Blocks.GRANITE);
                case SEDIMENT -> state.is(Blocks.CLAY);
                case SCREE -> state.is(Blocks.GRAVEL)||state.is(Blocks.ANDESITE);
                case BLOCKS,RELICT -> state.is(Blocks.COBBLESTONE)||state.is(Blocks.ANDESITE);
                case ROCK -> state.is(Blocks.STONE);
            };
            require(valid,"Lake substrate disagrees with actual deposition layer");
        }
        MATERIALS.add(new MaterialProbe(level,pos,state));return top;
    }

    private static void auditBroadTroughs(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();java.util.Map<Long,Double> solids=new java.util.HashMap<>();
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        com.geolab.worldgen.v3.BroadTroughObservation.Heights actual=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);Double cached=solids.get(key);if(cached!=null)return cached;
            var col=density.column(x,z);var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            int expected=(int)Math.floor(col.surface()),height=Integer.MIN_VALUE;
            for(int y=expected+2;y>=expected-2;y--){var state=level.getBlockState(new BlockPos(x,y,z));if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){height=y;break;}}
            require(height==expected,"Trough actual surface differs from predicted geometry at "+x+","+z);
            var pos=new BlockPos(x,height,z);MATERIALS.add(new MaterialProbe(level,pos,level.getBlockState(pos)));
            solids.put(key,(double)height);return height;
        };
        int rejected=0;
        for(int rz=-3;rz<=3&&(verified.isEmpty()||rejected==0);rz++)for(int rx=-3;rx<=3&&(verified.isEmpty()||rejected==0);rx++){
            var site=model.site(rx,rz);var cell=new com.geolab.worldgen.v3.HierarchicalDrainage.Cell(3,site.key());
            for(var path:model.drainage().paths(cell)){
                var route=com.geolab.worldgen.v3.BroadTroughObservation.Route.from(path,site.conditions().ancientIce());
                var predicted=com.geolab.worldgen.v3.BroadTroughObservation.observe(route,model::dryHeight);
                if(predicted.visible()&&!verified.isEmpty() || !predicted.visible()&&(rejected>0||!predicted.reason().equals("no_surviving_continuous_trough")))continue;
                int before=solids.size();var observed=com.geolab.worldgen.v3.BroadTroughObservation.observe(route,actual);
                require(observed.equals(predicted),"Trough classifier differs on actual block surfaces");
                String id="geolab:broad_trough/"+rx+"/"+rz+"/"+path.id();
                var targets=model.targets(rx,rz).stream().filter(t->t.id().equals(id)).toList();
                require(predicted.visible()==!targets.isEmpty(),"Trough nearest index does not match final geometry");
                if(observed.visible()){
                    verified.put("broad_trough",targets.getFirst());
                    GeoLab.LOGGER.info("GEOLAB_V3_TROUGH_SAMPLE owner={},{} sections={} floor_width={} wall_relief={} length={} solid_columns={}",rx,rz,observed.sections(),observed.floorWidth(),observed.wallRelief(),observed.continuousLength(),solids.size()-before);
                }else{
                    require(solids.size()>before,"Negative trough example did not inspect actual blocks");rejected++;
                    GeoLab.LOGGER.info("GEOLAB_V3_TROUGH_COUNTEREXAMPLE_OK owner={},{} reason={} solid_columns={}",rx,rz,observed.reason(),solids.size()-before);
                }
            }
        }
        require(verified.size()==1&&rejected>0,"Need actual broad trough and surviving negative example");
        GeoLab.LOGGER.info("GEOLAB_V3_TROUGH_STATIC_OK variants={} counterexamples={} solid_columns={}",verified.size(),rejected,solids.size());
        auditVariantTeleports(level,density,verified,"TROUGH",1);
    }

    private static void auditRelicts(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();java.util.Map<Long,Double> solids=new java.util.HashMap<>();
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        com.geolab.worldgen.v3.RelictTongue.Heights actual=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);Double cached=solids.get(key);if(cached!=null)return cached;
            var col=density.column(x,z);var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            int expected=(int)Math.floor(col.surface()),height=Integer.MIN_VALUE;
            for(int y=expected+2;y>=expected-2;y--){var state=level.getBlockState(new BlockPos(x,y,z));if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){height=y;break;}}
            require(height==expected,"Relict actual surface differs from predicted geometry at "+x+","+z);solids.put(key,(double)height);
            var pos=new BlockPos(x,height,z);MATERIALS.add(new MaterialProbe(level,pos,level.getBlockState(pos)));return height;
        };
        int negative=0,materialBlocks=0,sourceAir=0;
        for(int rz=-5;rz<=5&&(verified.isEmpty()||negative==0);rz++)for(int rx=-5;rx<=5&&(verified.isEmpty()||negative==0);rx++){
            var plan=model.materials(rx,rz);
            if(negative==0)for(var talus:plan.talus()){
                var predicted=com.geolab.worldgen.v3.TalusAccumulation.observe(talus,model::glacialBed,model::bedrock,model::dryHeight);if(!predicted.visible())continue;
                var observed=com.geolab.worldgen.v3.TalusAccumulation.observe(talus,model::glacialBed,model::bedrock,actual::at);
                require(observed.equals(predicted),"Ordinary talus counterexample not physically present");
                require(model.targets(rx,rz).stream().filter(t->t.id().equals(talus.id())).noneMatch(t->t.labels().contains("geolab:relict_tongue")),"Ordinary talus was mislabeled as a creep relic");
                negative++;GeoLab.LOGGER.info("GEOLAB_V3_RELICT_COUNTEREXAMPLE_OK owner={},{} kind={} no_creep_history=true solid_columns={}",rx,rz,talus.kind(),solids.size());break;
            }
            if(!verified.isEmpty())continue;
            for(var a:plan.relicts()){
                var predicted=com.geolab.worldgen.v3.RelictTongue.observe(a,model::glacialBed,model::bedrock,model::dryHeight);if(!predicted.visible())continue;
                var observed=com.geolab.worldgen.v3.RelictTongue.observe(a,model::glacialBed,model::bedrock,actual);require(observed.equals(predicted),"Relict source/front/sides did not reach actual blocks");
                require(a.currentIce()==0&&a.historicalIceLost()>0&&a.history().displacement()>=16,"Missing independent frozen/creep/thawed history");
                var source=a.feeder().source();int sx=(int)Math.round(source.x()),sz=(int)Math.round(source.z()),after=(int)actual.at(sx,sz),before=(int)Math.floor(model.glacialBed(sx,sz));
                for(int y=after+2;y<=before;y++){var pos=new BlockPos(sx,y,sz);var state=level.getBlockState(pos);require(state.isAir(),"Relict source removal not realized");MATERIALS.add(new MaterialProbe(level,pos,state));sourceAir++;}
                var b=a.body();double r=Math.hypot(b.length(),b.width());int beforeCount=materialBlocks;
                for(int z=(int)Math.floor(b.z()-r);z<=Math.ceil(b.z()+r);z+=8)for(int x=(int)Math.floor(b.x()-r);x<=Math.ceil(b.x()+r);x+=8){
                    var layer=model.materialLayers(x,z).stream().filter(l->l.sourceId().equals(b.id())).findFirst().orElse(null);if(layer==null)continue;actual.at(x,z);
                    for(int y=layer.minY();y<=layer.maxY();y++){
                        var pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                        require(state.is(Blocks.COBBLESTONE)||state.is(Blocks.ANDESITE),"Thawed tongue has wrong, missing, or ice material");
                        MATERIALS.add(new MaterialProbe(level,pos,state));materialBlocks++;
                    }
                }
                // The earlier frozen reservoir is provenance, not a second present heap.
                var root=a.history().frozen().mixture();int hx=(int)Math.round(root.x()-Math.cos(root.axis())*root.length()*.7),hz=(int)Math.round(root.z()-Math.sin(root.axis())*root.length()*.7);
                require(model.materialLayers(hx,hz).isEmpty()&&Math.floor(model.bedrock(hx,hz))==(int)actual.at(hx,hz),"Historical root leaked into present geometry");
                require(materialBlocks>beforeCount,"No actual relict volume blocks");
                verified.put("relict_tongue",model.targets(rx,rz).stream().filter(t->t.id().equals(a.id())&&t.labels().contains("geolab:relict_tongue")).findFirst().orElseThrow());
                GeoLab.LOGGER.info("GEOLAB_V3_RELICT_SAMPLE owner={},{} visible_columns={} landmarks={} solid={} bulk={} historic_ice_lost={} current_ice={} displacement={} material_blocks={}",rx,rz,observed.exposed(),observed.landmarks(),a.solid(),a.bulk(),a.historicalIceLost(),a.currentIce(),a.history().displacement(),materialBlocks-beforeCount);
                break;
            }
        }
        require(verified.size()==1&&negative>0&&sourceAir>0,"Need actual tongue, source and non-relict counterexample");
        GeoLab.LOGGER.info("GEOLAB_V3_RELICT_STATIC_OK variants={} counterexamples={} solid_columns={} material_blocks={} source_air={}",verified.size(),negative,solids.size(),materialBlocks,sourceAir);
        auditVariantTeleports(level,density,verified,"RELICT",1);
    }

    private static void auditTalus(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();java.util.Map<Long,Double> solids=new java.util.HashMap<>();
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        com.geolab.worldgen.v3.TalusAccumulation.Heights actual=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);Double cached=solids.get(key);if(cached!=null)return cached;
            var col=density.column(x,z);var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            int expected=(int)Math.floor(col.surface()),height=Integer.MIN_VALUE;
            for(int y=expected+2;y>=expected-2;y--){var state=level.getBlockState(new BlockPos(x,y,z));if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){height=y;break;}}
            require(height==expected,"Talus actual surface differs from predicted geometry at "+x+","+z);solids.put(key,(double)height);return height;
        };
        int materialBlocks=0,scarAir=0;
        for(int rz=-5;rz<=5&&verified.size()<2;rz++)for(int rx=-5;rx<=5&&verified.size()<2;rx++)for(var p:model.materials(rx,rz).talus()){
            String label=p.kind()==com.geolab.worldgen.v3.TalusAccumulation.Kind.CONE?"debris_cone":"scree_apron";
            if(verified.containsKey(label))continue;
            var predicted=com.geolab.worldgen.v3.TalusAccumulation.observe(p,model::glacialBed,model::bedrock,model::dryHeight);
            if(!predicted.visible())continue;
            var observed=com.geolab.worldgen.v3.TalusAccumulation.observe(p,model::glacialBed,model::bedrock,actual);
            require(observed.equals(predicted),"Actual talus shape or all feeder scars not visible");
            for(var feeder:p.feeders()){
                var s=feeder.source();int x=(int)Math.round(s.x()),z=(int)Math.round(s.z());
                int after=(int)actual.at(x,z),before=(int)Math.floor(model.glacialBed(x,z));
                for(int y=after+2;y<=before;y++){
                    var pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);require(state.isAir(),"Talus source rock was not removed");
                    MATERIALS.add(new MaterialProbe(level,pos,state));scarAir++;
                }
            }
            var body=p.body();double extent=Math.hypot(body.length(),body.width());
            int countBefore=materialBlocks;
            for(int z=(int)Math.floor(body.z()-extent);z<=Math.ceil(body.z()+extent);z+=3)for(int x=(int)Math.floor(body.x()-extent);x<=Math.ceil(body.x()+extent);x+=3){
                for(var layer:model.materialLayers(x,z))if(layer.sourceId().equals(body.id())){
                    actual.at(x,z);
                    for(int y=layer.minY();y<=layer.maxY();y++){
                        var pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                        require(state.is(Blocks.GRAVEL)||state.is(Blocks.ANDESITE),"Talus has wrong native material");
                        if(state.is(Blocks.GRAVEL))require(!net.minecraft.world.level.block.FallingBlock.isFree(level.getBlockState(pos.below())),"Talus gravel lacks support");
                        MATERIALS.add(new MaterialProbe(level,pos,state));materialBlocks++;
                    }
                }
            }
            require(materialBlocks>countBefore,"No actual talus volume material");
            verified.put(label,model.targets(rx,rz).stream().filter(t->t.id().equals(p.id())&&t.labels().contains("geolab:"+label)).findFirst().orElseThrow());
            GeoLab.LOGGER.info("GEOLAB_V3_TALUS_SAMPLE target={} owner={},{} feeders={} visible_columns={} lanes={} material_blocks={} solid={} bulk={}",label,rx,rz,p.feeders().size(),observed.visibleColumns(),observed.transverseLanes(),materialBlocks-countBefore,p.solid(),p.bulk());
        }
        require(verified.size()==2&&scarAir>0,"Both routed cone and distributed apron need actual blocks and source scars");
        GeoLab.LOGGER.info("GEOLAB_V3_TALUS_STATIC_OK variants={} solid_columns={} material_blocks={} source_air={}",verified.size(),solids.size(),materialBlocks,scarAir);
        auditVariantTeleports(level,density,verified,"TALUS",2);
    }

    private static void auditCollapse(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();java.util.Map<Long,Double> solids=new java.util.HashMap<>();
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        com.geolab.worldgen.v3.ShoulderCollapse.Heights actual=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);Double cached=solids.get(key);if(cached!=null)return cached;
            var col=density.column(x,z);var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            int expected=(int)Math.floor(col.surface()),height=Integer.MIN_VALUE;
            for(int y=expected+2;y>=expected-2;y--){var state=level.getBlockState(new BlockPos(x,y,z));if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){height=y;break;}}
            require(height==expected,"Collapse solid surface differs from accepted geometry at "+x+","+z);solids.put(key,(double)height);return height;
        };
        int pairs=0,materialBlocks=0,scarAir=0;
        for(int rz=-4;rz<=4&&pairs<1;rz++)for(int rx=-4;rx<=4&&pairs<1;rx++)for(var collapse:model.materials(rx,rz).collapses()){
            var predicted=com.geolab.worldgen.v3.ShoulderCollapse.observe(collapse,model::glacialBed,model::bedrock,model::dryHeight);
            if(!predicted.shoulder()||!predicted.blockfall())continue;
            var observed=com.geolab.worldgen.v3.ShoulderCollapse.observe(collapse,model::glacialBed,model::bedrock,actual);
            require(observed.equals(predicted),"Actual source/deposit pair differs from predicted observation");
            var source=collapse.source();int sx=(int)Math.round(source.x()),sz=(int)Math.round(source.z());
            int after=(int)actual.at(sx,sz),before=(int)Math.floor(model.glacialBed(sx,sz));
            for(int y=after+2;y<=before;y++){
                var pos=new BlockPos(sx,y,sz);var state=level.getBlockState(pos);require(state.isAir(),"Detached shoulder rock still occupies its source column");
                MATERIALS.add(new MaterialProbe(level,pos,state));scarAir++;
            }
            for(var body:collapse.bodies()){
                double extent=Math.hypot(body.length(),body.width());
                // Two-block interior sampling, while material intervals themselves remain per block.
                for(int z=(int)Math.floor(body.z()-extent);z<=Math.ceil(body.z()+extent);z+=2)for(int x=(int)Math.floor(body.x()-extent);x<=Math.ceil(body.x()+extent);x+=2){
                    actual.at(x,z);
                    for(var layer:model.materialLayers(x,z))if(layer.sourceId().equals(body.id()))for(int y=layer.minY();y<=layer.maxY();y++){
                        var pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                        require(state.is(Blocks.ANDESITE)||state.is(Blocks.COBBLESTONE),"Collapse matrix/fragment has wrong native volume material");
                        MATERIALS.add(new MaterialProbe(level,pos,state));materialBlocks++;
                    }
                }
            }
            var targets=model.targets(rx,rz);
            verified.put("collapsed_shoulder",targets.stream().filter(t->t.id().equals(collapse.id()+"/shoulder")).findFirst().orElseThrow());
            verified.put("blockfall",targets.stream().filter(t->t.id().equals(collapse.id()+"/blockfall")).findFirst().orElseThrow());
            require(targets.stream().filter(t->t.id().endsWith("/peak")).noneMatch(t->t.labels().contains("geolab:intact_horn")),"Damaged shoulder still advertised as intact horn");
            require(observed.exposedBlocks()>=3&&observed.removal()>=6,"Missing observed paired landforms");pairs++;
            GeoLab.LOGGER.info("GEOLAB_V3_COLLAPSE_SAMPLE id={} solid={} bulk={} source_removed={} exposed_fragments={}",collapse.id(),collapse.solidVolume(),collapse.bulkVolume(),observed.removal(),observed.exposedBlocks());
            if(pairs>=1)break;
        }
        require(pairs>0&&materialBlocks>0&&scarAir>0,"Need actual paired shoulder/blockfall geometry and native blocks");
        GeoLab.LOGGER.info("GEOLAB_V3_COLLAPSE_STATIC_OK pairs={} material_blocks={} source_air={} solid_columns={}",pairs,materialBlocks,scarAir,solids.size());
        auditVariantTeleports(level,density,verified,"COLLAPSE",2);
    }

    private static void auditPeaks(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();int horns=0,asymmetric=0,toothed=0,rejected=0;
        java.util.Map<Long,Double> solids=new java.util.HashMap<>();
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verified=new java.util.LinkedHashMap<>();
        com.geolab.worldgen.v3.PeakCrown.Heights actual=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);
            Double cached=solids.get(key);if(cached!=null)return cached;
            var col=density.column(x,z);var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            var support=com.geolab.worldgen.v3.FinalSolidSurface.resolve((int)Math.floor(col.surface()),-60,
                    col.passages().stream().map(p->new com.geolab.worldgen.v3.FinalSolidSurface.Opening(p.minY(),p.maxY())).toList());
            int expected=support.supportY(),height=Integer.MIN_VALUE,water=0,air=0;
            for(int y=support.nominalY()+2;y>=expected;y--){var state=level.getBlockState(new BlockPos(x,y,z));
                if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){height=y;break;}}
            require(height==expected,"Peak actual solid surface differs at "+x+","+z+" nominal="+support.nominalY()+" expected_support="+expected+" actual="+height);
            for(int y=expected+1;y<=support.nominalY();y++){
                var state=level.getBlockState(new BlockPos(x,y,z));
                if(col.networkWaterAt(y)){require(state.is(Blocks.WATER),"Peak observation lost declared opening water");water++;}
                else{require(state.isAir(),"Peak observation filled declared dry opening");air++;}
            }
            if(support.lowered())GeoLab.LOGGER.info("GEOLAB_V3_PEAK_OPENING_OK x={} z={} nominal={} support={} water={} air={} measured_support=true",x,z,support.nominalY(),expected,water,air);
            solids.put(key,(double)height);return height;
        };
        for(int rz=-2;rz<=2&&(horns<2||asymmetric<1||toothed<1||rejected<1);rz++)for(int rx=-2;rx<=2&&(horns<2||asymmetric<1||toothed<1||rejected<1);rx++){
            var plan=model.peaks(rx,rz);var predicted=model.observePeak(rx,rz);
            if(!predicted.horn()&&rejected>=1)continue;
            if(predicted.horn()&&horns>=2&&(!predicted.asymmetric()||asymmetric>=1)&&(!predicted.toothed()||toothed>=1))continue;
            var measured=com.geolab.worldgen.v3.PeakCrown.measure(plan,actual);
            require(measured.equals(predicted),"Peak observation changes when actual blocks replace the predicted solid surface: "+plan.support().id());
            if(!measured.horn()){
                require(model.targets(rx,rz).stream().filter(t->t.id().endsWith("/peak")).noneMatch(t->t.labels().contains("geolab:horn")),"Rejected actual crown leaked into horn index");
                rejected++;
                GeoLab.LOGGER.info("GEOLAB_V3_PEAK_COUNTEREXAMPLE_OK id={} closed={} faces={}",plan.support().id(),measured.closed(),measured.effectiveFaces());
                continue;
            }
            var target=model.targets(rx,rz).stream().filter(t->t.id().endsWith("/peak")).findFirst().orElseThrow();
            require(target.labels().contains("geolab:horn"),"Measured multi-sided summit absent from index");horns++;
            if(measured.asymmetric()){asymmetric++;require(target.labels().contains("geolab:asymmetric_horn"),"Asymmetric summit absent from index");verified.putIfAbsent("asymmetric_horn",target);}
            if(measured.toothed()){toothed++;require(target.labels().contains("geolab:toothed_summit"),"Toothed summit absent from index");verified.putIfAbsent("toothed_summit",target);}
            GeoLab.LOGGER.info("GEOLAB_V3_PEAK_SAMPLE id={} faces={} radius={}..{} teeth={} asymmetric={} toothed={}",plan.support().id(),measured.effectiveFaces(),measured.minRadius(),measured.maxRadius(),measured.teeth().size(),measured.asymmetric(),measured.toothed());
        }
        require(horns>=2&&asymmetric>=1&&toothed>=1&&rejected>0,"Need actual horn variants plus rejected-crown counterexamples");
        GeoLab.LOGGER.info("GEOLAB_V3_PEAK_STATIC_OK horns={} asymmetric={} toothed={} rejected={} solid_columns={}",horns,asymmetric,toothed,rejected,solids.size());
        auditVariantTeleports(level,density,verified,"PEAK",2);
    }

    private static void auditRidges(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();int aretes=0,cols=0,breaches=0,branches=0;java.util.Map<Long,Double> solids=new java.util.HashMap<>();
        java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> verifiedTargets=new java.util.LinkedHashMap<>();
        com.geolab.worldgen.v3.ResidualRidgeNetwork.Heights actual=(px,pz)->{
            int x=(int)Math.round(px),z=(int)Math.round(pz);long key=((long)x<<32)^(z&0xffffffffL);Double cached=solids.get(key);if(cached!=null)return cached;
            var col=density.column(x,z);var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            int expected=(int)Math.floor(col.surface()),height=Integer.MIN_VALUE;
            for(int y=expected+2;y>=expected-2;y--){var state=level.getBlockState(new BlockPos(x,y,z));
                if(state.isSolid()&&!state.is(Blocks.SNOW)&&!state.is(Blocks.ICE)){height=y;break;}}
            require(height!=Integer.MIN_VALUE&&Math.abs(height-col.surface())<=1.01,"Ridge solid surface differs from accepted terrain at "+x+","+z);
            solids.put(key,(double)height);return height;
        };
        for(int rz=-1;rz<=1&&(aretes<2||cols<1||breaches<1||branches<1);rz++)for(int rx=-1;rx<=1&&(aretes<2||cols<1||breaches<1||branches<1);rx++){
            var plan=model.ridges(rx,rz);var intended=new ArrayList<com.geolab.worldgen.v3.ResidualRidgeNetwork.Observation>();
            for(var arm:plan.arms())intended.add(com.geolab.worldgen.v3.ResidualRidgeNetwork.measure(arm,model::dryHeight));
            boolean wantedBranch=branches<1&&com.geolab.worldgen.v3.ResidualRidgeNetwork.branching(plan,intended,model::dryHeight);
            var realized=new ArrayList<com.geolab.worldgen.v3.ResidualRidgeNetwork.Observation>();
            for(int i=0;i<plan.arms().size();i++){
                var arm=plan.arms().get(i);var expected=intended.get(i);
                boolean wantedArete=aretes<2&&expected.narrow().size()>=6,wantedCols=cols<1&&expected.cols().size()>=2,wantedBreach=breaches<1&&!expected.breaches().isEmpty();
                if(!wantedBranch&&!wantedArete&&!wantedCols&&!wantedBreach)continue;
                var measured=com.geolab.worldgen.v3.ResidualRidgeNetwork.measure(arm,actual);realized.add(measured);
                if(wantedArete){require(measured.narrow().size()>=6,"Actual ridge no longer has a continuous narrow crest "+arm.crest().id());aretes++;}
                if(wantedCols){require(measured.cols().size()>=2,"Saddle chain does not survive block realization "+arm.crest().id());cols++;}
                if(wantedBreach){require(!measured.breaches().isEmpty(),"Breach does not survive block realization "+arm.crest().id());breaches++;}
                var labels=model.targets(rx,rz);
                if(wantedArete)require(labels.stream().anyMatch(t->t.id().equals(arm.crest().id()+"/arete")&&t.labels().contains("geolab:narrow_arete")),"Arete missing from index");
                if(wantedCols)require(labels.stream().anyMatch(t->t.id().equals(arm.crest().id()+"/cols")&&t.labels().contains("geolab:saddle_chain")),"Saddle chain missing from index");
                if(wantedBreach)require(labels.stream().anyMatch(t->t.id().equals(arm.crest().id()+"/breach")&&t.labels().contains("geolab:breached_crest")),"Breach missing from index");
                if(wantedArete)verifiedTargets.putIfAbsent("narrow_arete",labels.stream().filter(t->t.id().equals(arm.crest().id()+"/arete")).findFirst().orElseThrow());
                if(wantedCols)verifiedTargets.putIfAbsent("saddle_chain",labels.stream().filter(t->t.id().equals(arm.crest().id()+"/cols")).findFirst().orElseThrow());
                if(wantedBreach)verifiedTargets.putIfAbsent("breached_crest",labels.stream().filter(t->t.id().equals(arm.crest().id()+"/breach")).findFirst().orElseThrow());
                GeoLab.LOGGER.info("GEOLAB_V3_RIDGE_SAMPLE id={} narrow_sections={} cols={} breaches={} connected={}",arm.crest().id(),measured.narrow().size(),measured.cols().size(),measured.breaches().size(),measured.connected());
            }
            if(wantedBranch){require(com.geolab.worldgen.v3.ResidualRidgeNetwork.branching(plan,realized,actual),"Three-way ridge connection does not survive real blocks");
                require(model.targets(rx,rz).stream().anyMatch(t->t.id().equals(plan.id()+"/junction")&&t.labels().contains("geolab:branching_crest")),"Branching ridge missing from index");
                verifiedTargets.putIfAbsent("branching_crest",model.targets(rx,rz).stream().filter(t->t.id().equals(plan.id()+"/junction")).findFirst().orElseThrow());branches++;}
        }
        require(aretes>=2&&cols>=1&&breaches>=1&&branches>=1,"Actual ridge-family coverage incomplete");
        GeoLab.LOGGER.info("GEOLAB_V3_RIDGE_STATIC_OK aretes={} saddle_chains={} breaches={} junctions={} solid_columns={}",aretes,cols,breaches,branches,solids.size());
        auditVariantTeleports(level,density,verifiedTargets,"RIDGE",4);
    }

    private static void auditVariantTeleports(ServerLevel level,HornPeakDensityFunction density,java.util.Map<String,com.geolab.worldgen.v3.NearestLandformSearch.Target> targets,String family,int expected){
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.fromString("940dd041-b581-4153-a2cf-9521ff8aa1d3"),"GeoLabRidgeQA");
        var player=new net.minecraft.server.level.ServerPlayer(level.getServer(),level,profile,net.minecraft.server.level.ClientInformation.createDefault());
        AuditConnection connection=new AuditConnection();player.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(level.getServer(),connection,player,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false));
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);player.setPos(0,300,0);int teleports=0;
        for(var entry:targets.entrySet()){
            var anchor=entry.getValue();var found=GeoLabCommands.find(density,anchor.x(),anchor.z(),entry.getKey(),256,new java.util.concurrent.atomic.AtomicBoolean());
            require(found.status()==com.geolab.worldgen.v3.NearestLandformSearch.Status.FOUND&&found.distance()<.001,"Nearest search lost the verified ridge anchor "+entry.getKey());
            var moved=GeoLabCommands.teleportToTarget(player,found.target().orElseThrow());
            require(moved.moved(),"Ridge TP has no safe landing: "+entry.getKey()+" "+moved.message());
            require(Math.abs(player.getX()-moved.x())<.01&&Math.abs(player.getY()-moved.y())<.01,"Ridge TP did not update entity position");
            require(player.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.SURVIVAL&&level.noCollision(player),"Ridge TP changed mode or collided");
            require(level.getBlockState(player.blockPosition().below()).isFaceSturdy(level,player.blockPosition().below(),net.minecraft.core.Direction.UP),"Ridge TP left player unsupported");
            require(connection.teleportPackets>teleports,"Missing ridge position packet");teleports++;
            GeoLab.LOGGER.info("GEOLAB_V3_{}_TP_OK target={} actual_pos={} nearest_distance={}",family,entry.getKey(),player.position(),found.distance());
        }
        require(teleports==expected,"Missing "+family+" teleport paths");
        GeoLab.LOGGER.info("GEOLAB_V3_{}_COMMAND_OK teleports={} position_packets={} client_network_tested=false",family,teleports,connection.teleportPackets);
    }

    private static void auditInfill(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();boolean basin=model.profile().equals("cirque_lake");int found=0,blocks=0,rejected=0;
        for(int rz=-3;rz<=3&&found<2;rz++)for(int rx=-3;rx<=3&&found<2;rx++){
            for(var fill:model.materials(rx,rz).fills()){
                if((fill.body().kind()==com.geolab.worldgen.v3.AccommodationFill.Kind.BASIN)!=basin)continue;
                var observed=model.observeInfill(fill);
                var target=model.targets(rx,rz).stream().filter(t->t.id().equals(fill.body().id()+"/observed")).findFirst();
                require(target.isPresent()==observed.qualified(),"Infill requested but unmeasured variant leaked into index");
                if(!observed.qualified()){rejected++;continue;}
                int x=observed.x(),z=observed.z();var col=density.column(x,z);
                var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
                if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
                int floor=(int)Math.floor(col.surface());boolean clay=false;
                for(var layer:density.materials(x,z))if(layer.sourceId().equals(fill.body().id()))for(int y=layer.minY();y<=layer.maxY();y++){
                    if(col.density(y)<=0)continue;
                    BlockPos pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                    require(state.is(Blocks.CLAY),"Infill volume missing its native matrix at "+pos+" actual="+state);
                    MATERIALS.add(new MaterialProbe(level,pos,state));clay=true;blocks++;
                }
                require(clay,"Infill observation has no actual matrix blocks");
                if(basin){
                    require(col.hasWater()&&col.waterLevel()-col.surface()>=1&&col.waterLevel()-col.surface()<=8,"Shallow infill not shallow after actual density composition");
                    for(int y=floor+1;y<col.waterLevel();y++){
                        BlockPos pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                        require(state.is(Blocks.WATER)||state.is(Blocks.ICE),"Missing actual water over infill "+pos);
                        MATERIALS.add(new MaterialProbe(level,pos,state));blocks++;
                    }
                    require(observed.shallowColumns()>=.5*observed.wetColumns(),"Deep lake mislabeled shallow");
                }else require(!col.hasWater(),"Trough fill is not exposed");
                GeoLab.LOGGER.info("GEOLAB_V3_INFILL_SAMPLE profile={} x={} z={} depth={} sediment={} visible={} shallow={} wet={}",model.profile(),x,z,observed.waterDepth(),observed.thickness(),observed.visibleColumns(),observed.shallowColumns(),observed.wetColumns());
                found++;if(found>=2)break;
            }
        }
        require(found>0,"No actual accepted infill variant in bounded world audit: "+model.profile());
        GeoLab.LOGGER.info("GEOLAB_V3_INFILL_STATIC_OK profile={} variants={} blocks={} rejected={}",model.profile(),found,blocks,rejected);
    }

    private static void auditSnow(ServerLevel level,HornPeakDensityFunction density){
        var model=density.scientific();List<BlockPos> anchors=new ArrayList<>();int sampled=0,bare=0;
        for(int rz=-1;rz<=0;rz++)for(int rx=-1;rx<=0;rx++){
            var site=model.site(rx,rz);
            for(int dz=-96;dz<=96;dz+=8)for(int dx=-96;dx<=96;dx+=8){
                int x=(int)site.x()+dx,z=(int)site.z()+dz;
                int layers=model.snow().layers(x,z,model.dryHeight(x,z),false);sampled++;
                if(layers==0)bare++;
                else if(anchors.size()<16)anchors.add(new BlockPos(x,0,z));
            }
        }
        require(bare>.8*sampled&&!anchors.isEmpty(),"Snow must remain sparse but observable in sampled alpine terrain");
        Set<BlockPos> checked=new java.util.HashSet<>();int snow=0,controls=0,maxLayers=0;
        for(var anchor:anchors)for(int dz=-4;dz<=4;dz++)for(int dx=-4;dx<=4;dx++){
            int x=anchor.getX()+dx,z=anchor.getZ()+dz;var col=density.column(x,z);
            if(col.hasWater())continue;
            var pos=new BlockPos(x,(int)Math.floor(col.surface())+1,z);
            if(!checked.add(pos))continue;
            var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
            if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
            var state=level.getBlockState(pos);
            if(col.snow()>0){
                require(state.is(Blocks.SNOW),"Accepted snow not realized at "+pos+" actual="+state);
                int layers=state.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS);
                require(layers==(int)col.snow(),"Wrong generated layer count at "+pos);
                require(state.canSurvive(level,pos),"Generated snow lacks stable native support");
                snow++;maxLayers=Math.max(maxLayers,layers);
            }else{
                require(state.isAir(),"Bare control unexpectedly covered at "+pos+" actual="+state);controls++;
            }
            SNOW.add(new MaterialProbe(level,pos,state));
        }
        require(snow>0&&controls>0,"Need actual snow and neighboring bare controls");
        GeoLab.LOGGER.info("GEOLAB_V3_SNOW_STATIC_OK sampled={} bare={} snow_voxels={} bare_controls={} max_layers={}",sampled,bare,snow,controls,maxLayers);
    }

    /** Independent oracle for the current source-conditioned till realization.
     * This must not accept any member of a broad palette at an arbitrary cell. */
    static boolean tillMatches(ServerLevel level,BlockPos pos,ScientificTerrainV3.MaterialLayer layer,
                                       net.minecraft.world.level.block.state.BlockState actual){
        require(layer.tillFabric()!=null,"Till audit has no credited source recipe");
        var grain=com.geolab.worldgen.v3.TillFabric.grain(layer.tillFabric(),pos.getX(),pos.getY(),pos.getZ());
        boolean freeBelow=net.minecraft.world.level.block.FallingBlock.isFree(level.getBlockState(pos.below()));
        return actual.is(expectedTill(grain,freeBelow));
    }

    private static net.minecraft.world.level.block.Block expectedTill(com.geolab.worldgen.v3.TillFabric.Grain grain,boolean freeBelow){
        return switch(grain){
            case MATRIX -> Blocks.COARSE_DIRT;
            case GRAVEL -> freeBelow?Blocks.COBBLESTONE:Blocks.GRAVEL;
            case HOST_CLAST -> Blocks.STONE;
            case BROKEN_CLAST -> Blocks.COBBLESTONE;
        };
    }

    /** Runs inside the opt-in packaged server, where vanilla registries exist.
     * Covers all recipe outcomes and explicitly rejects the obsolete whitelist. */
    private static void auditTillContract(){
        var grains=com.geolab.worldgen.v3.TillFabric.Grain.values();
        var supported=List.of(Blocks.COARSE_DIRT,Blocks.GRAVEL,Blocks.STONE,Blocks.COBBLESTONE);
        var unsupported=List.of(Blocks.COARSE_DIRT,Blocks.COBBLESTONE,Blocks.STONE,Blocks.COBBLESTONE);
        var candidates=List.of(Blocks.COARSE_DIRT,Blocks.GRAVEL,Blocks.STONE,Blocks.COBBLESTONE,Blocks.ANDESITE,Blocks.GRANITE);
        int checks=0;
        for(int i=0;i<grains.length;i++)for(boolean free:List.of(false,true))for(var block:candidates){
            boolean wanted=block==(free?unsupported:supported).get(i);
            require(block.defaultBlockState().is(expectedTill(grains[i],free))==wanted,"Till material oracle regression");checks++;
        }
        GeoLab.LOGGER.info("GEOLAB_V3_TILL_CONTRACT_OK checks={} exact_recipe=true unsupported_gravel=stable_clast",checks);
    }

    private static void auditMaterials(ServerLevel level,HornPeakDensityFunction density){
        int till=0,erratic=0,scree=0,interior=0;
        Set<BlockPos> checked=new java.util.HashSet<>();
        var model=density.scientific();
        for(int rz=-1;rz<=0;rz++)for(int rx=-1;rx<=0;rx++){
            var plan=model.materials(rx,rz);List<int[]> anchors=new ArrayList<>();
            for(var d:plan.deposits())anchors.add(new int[]{(int)Math.floor(d.x()),(int)Math.floor(d.z())});
            for(var r:plan.erratics())anchors.add(new int[]{(int)Math.floor(r.x()),(int)Math.floor(r.z())});
            for(int[] anchor:anchors)for(int offset=-2;offset<=2;offset+=2){
                int x=anchor[0]+offset,z=anchor[1];
                ForcedChunk chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
                if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
                var column=density.column(x,z);var layers=density.materials(x,z);
                require(layers.equals(model.materialLayers(x,z)),"Cached material column differs from accepted plan");
                for(var layer:layers)for(int y=layer.minY();y<=layer.maxY();y++){
                    if(column.density(y)<=0)continue;
                    BlockPos pos=new BlockPos(x,y,z);if(!checked.add(pos))continue;
                    var state=level.getBlockState(pos);
                    boolean valid=switch(layer.cover()){
                        case TILL -> tillMatches(level,pos,layer,state);
                        case ERRATIC -> state.is(Blocks.GRANITE);
                        case SEDIMENT -> state.is(Blocks.CLAY);
                        case SCREE -> state.is(Blocks.GRAVEL)||state.is(Blocks.ANDESITE);
                        case BLOCKS,RELICT -> state.is(Blocks.COBBLESTONE)||state.is(Blocks.ANDESITE);
                        case ROCK -> state.is(Blocks.STONE);
                    };
                    require(valid,"Wrong volume material "+layer.cover()+" at "+pos+" actual="+state);
                    if(state.is(Blocks.GRAVEL))require(!net.minecraft.world.level.block.FallingBlock.isFree(level.getBlockState(pos.below())),"Unsupported generated gravel "+pos);
                    MATERIALS.add(new MaterialProbe(level,pos,state));
                    if(y<layer.maxY()-1)interior++;
                    switch(layer.cover()){case TILL->till++;case ERRATIC->erratic++;case SCREE->scree++;default->{}}
                }
            }
        }
        require(till>0&&erratic>0&&interior>0,"Missing actual interior till/erratic blocks");
        if(model.profile().equals("talus_rock_glacier"))require(scree>0,"Missing actual scree volume");
        GeoLab.LOGGER.info("GEOLAB_V3_MATERIAL_STATIC_OK profile={} till={} erratic={} scree={} interior={}",model.profile(),till,erratic,scree,interior);
    }

    /** Shared ownership: new audit probes are retained and released by this isolated run. */
    static void retainAuditChunk(ServerLevel level,int x,int z){
        var chunk=new ForcedChunk(level,Math.floorDiv(x,16),Math.floorDiv(z,16));
        if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
    }
    static void retainAuditMaterial(ServerLevel level,BlockPos pos){
        MATERIALS.add(new MaterialProbe(level,pos,level.getBlockState(pos)));
    }

    private static void auditSubsurface(ServerLevel level,HornPeakDensityFunction density){
        int wetNetworks=0,dryNetworks=0,water=0,air=0;
        for(int rz=-2;rz<=2;rz++)for(int rx=-2;rx<=2;rx++)for(var basin:density.scientific().lakes(rx,rz)){
            var network=basin.underground();if(network==null||network.voxels().isEmpty())continue;
            if(network.wet())wetNetworks++;else dryNetworks++;
            require(network.flux()<=basin.recharge()+1e-7,"Network consumes unbudgeted water");
            for(var entry:network.voxels().entrySet()){
                var v=entry.getKey();BlockPos pos=new BlockPos(v.x(),v.y(),v.z());
                ForcedChunk chunk=new ForcedChunk(level,Math.floorDiv(v.x(),16),Math.floorDiv(v.z(),16));
                if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
                boolean wet=entry.getValue()==com.geolab.worldgen.v3.StaticFractureNetwork.Fill.WATER;
                var column=density.column(v.x(),v.z());
                require(column.density(v.y())<0,"Underground voxel was not carved by the actual DensityFunction");
                var state=level.getBlockState(pos);
                require(wet?state.is(Blocks.WATER):state.isAir(),"Wrong underground block "+pos+" expected="+entry.getValue()+" actual="+state);
                UNDERGROUND.add(new UndergroundProbe(level,pos,wet));if(wet)water++;else air++;
            }
        }
        require(wetNetworks>0&&dryNetworks>0&&water>0&&air>0,"Missing actual wet/dry underground content");
        GeoLab.LOGGER.info("GEOLAB_V3_SUBSURFACE_STATIC_OK wet_networks={} dry_networks={} water={} intentional_air={}",wetNetworks,dryNetworks,water,air);
    }

    private static void auditFloorSlots(ServerLevel level,HornPeakDensityFunction density){
        int slots=0,water=0;var model=density.scientific();
        for(int rz=-1;rz<=1;rz++)for(int rx=-1;rx<=1;rx++)for(var target:model.targets(rx,rz)){
            if(!target.labels().contains("geolab:deep_slot"))continue;
            var slot=model.site(rx,rz).slots().stream().filter(s->s.id().equals(target.id())).findFirst().orElseThrow();
            int x=(int)target.x(),z=(int)target.z();var center=density.column(x,z);
            int floor=(int)Math.floor(center.surface());
            for(int sign:new int[]{-1,0,1}){
                int px=x+(int)Math.round(sign*Math.sin(slot.axis())*slot.width()*1.3);
                int pz=z-(int)Math.round(sign*Math.cos(slot.axis())*slot.width()*1.3);
                ForcedChunk chunk=new ForcedChunk(level,Math.floorDiv(px,16),Math.floorDiv(pz,16));
                if(UNDERGROUND_CHUNKS.add(chunk)){level.getChunk(chunk.x,chunk.z);level.setChunkForced(chunk.x,chunk.z,true);}
                var col=density.column(px,pz);int top=(int)Math.floor(col.surface());
                require(level.getBlockState(new BlockPos(px,top-1,pz)).isSolid(),"Missing actual slot bed/shoulder");
                if(sign!=0)require(top-floor>=4,"Deep-slot shoulder not visible after block quantization");
            }
            for(int y=floor+1;y<(int)center.waterLevel();y++){
                BlockPos pos=new BlockPos(x,y,z);var state=level.getBlockState(pos);
                boolean ice=y==(int)center.waterLevel()-1&&center.shoreIce();
                require(ice?state.is(Blocks.ICE):state.is(Blocks.WATER),"Slot not filled to solved water level at "+pos+" actual="+state);
                WATER.add(new Probe(level,pos,ice));water++;
            }
            slots++;
        }
        require(slots>0&&water>0,"No actual deep-slot variant in lake profile");
        GeoLab.LOGGER.info("GEOLAB_V3_FLOOR_SLOT_STATIC_OK slots={} water_voxels={}",slots,water);
    }

    private static void releaseUndergroundChunks(){
        for(ForcedChunk chunk:UNDERGROUND_CHUNKS)chunk.level.setChunkForced(chunk.x,chunk.z,false);
        UNDERGROUND_CHUNKS.clear();UNDERGROUND.clear();MATERIALS.clear();SNOW.clear();
    }
    private static void releaseWaterChunks(){
        for(Probe p:WATER)p.level.setChunkForced(Math.floorDiv(p.pos.getX(),16),Math.floorDiv(p.pos.getZ(),16),false);
        WATER.clear();
    }

    private static void auditCommands(ServerLevel level,HornPeakDensityFunction density)throws Exception{
        var server=level.getServer();var dispatcher=server.getCommands().getDispatcher();
        var root=dispatcher.getRoot().getChild("geolab");require(root!=null,"GeoLab command not registered");
        var source=server.createCommandSourceStack();
        require(!root.canUse(source.withPermission(net.minecraft.server.permissions.PermissionSet.NO_PERMISSIONS)),"Unprivileged TP exposed");
        require(root.canUse(source),"Admin cannot use GeoLab commands");
        require(dispatcher.execute("geolab list",source)>0,"List command does not execute");
        var locate=root.getChild("locate").getChild("target");var tp=root.getChild("tp").getChild("target");
        require(locate.getCommand()!=tp.getCommand(),"locate and tp builder callbacks accidentally shared");
        // NeoForge FakePlayer's network listener intentionally implements
        // teleport(...) as a no-op. Use the real vanilla player/listener stack
        // and capture only outbound packets, rather than weakening position QA.
        var profile=new com.mojang.authlib.GameProfile(java.util.UUID.fromString("dfcb507b-8f41-4b41-b1db-8f0328f3d6ca"),"GeoLabTeleportQA");
        var fake=new net.minecraft.server.level.ServerPlayer(server,level,profile,net.minecraft.server.level.ClientInformation.createDefault());
        AuditConnection connection=new AuditConnection();
        fake.connection=new net.minecraft.server.network.ServerGamePacketListenerImpl(server,connection,fake,
                net.minecraft.server.network.CommonListenerCookie.createInitial(profile,false));
        fake.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        fake.setPos(0,300,0);
        int teleports=0;
        for(String name:List.of("horn","lake","erratic","dry_cirque","deep_slot")){
            long start=System.nanoTime();
            var found=GeoLabCommands.find(density,0,0,name,2048,new java.util.concurrent.atomic.AtomicBoolean());
            require(found.status()==com.geolab.worldgen.v3.NearestLandformSearch.Status.FOUND,"Could not locate "+name+" status="+found.status());
            var result=GeoLabCommands.teleportToTarget(fake,found.target().orElseThrow());
            require(result.moved(),"Unsafe/failed target TP "+name+": "+result.message());
            require(Math.abs(fake.getX()-result.x())<.01&&Math.abs(fake.getY()-result.y())<.01,"Server player's actual position was not updated");
            require(fake.gameMode.getGameModeForPlayer()==net.minecraft.world.level.GameType.SURVIVAL,"TP changed game mode");
            require(level.getBlockState(fake.blockPosition().below()).isFaceSturdy(level,fake.blockPosition().below(),net.minecraft.core.Direction.UP),"TP left player falling above empty space");
            require(level.noCollision(fake),"TP left player inside rock");
            require(connection.teleportPackets>teleports,"Vanilla position packet was not emitted");
            GeoLab.LOGGER.info("GEOLAB_V3_TP_OK target={} visited_cells={} distance={} actual_pos={} elapsed_ms={}",name,found.visitedCells(),found.distance(),fake.position(),(System.nanoTime()-start)/1e6);
            teleports++;
        }
        GeoLab.LOGGER.info("GEOLAB_V3_COMMAND_AUDIT_OK registered=true permissions=true server_player_teleports={} position_packets={} client_network_tested=false",teleports,connection.teleportPackets);
    }

    private static final class AuditConnection extends net.minecraft.network.Connection {
        private int teleportPackets;
        AuditConnection(){super(net.minecraft.network.protocol.PacketFlow.SERVERBOUND);}
        @Override public void send(net.minecraft.network.protocol.Packet<?> packet,io.netty.channel.ChannelFutureListener listener,boolean flush){
            if(packet instanceof net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket)teleportPackets++;
        }
    }
}
