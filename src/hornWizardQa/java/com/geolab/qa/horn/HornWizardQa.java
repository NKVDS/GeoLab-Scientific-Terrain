package com.geolab.qa.horn;

import com.geolab.client.ClimateTerrainDecisionDraft;
import com.geolab.client.GeoLabClientEvents;
import com.geolab.client.ScientificTerrainPresetScreen;
import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.S2WorldNbt;
import com.geolab.worldgen.v5.dag.S2MacroPatchEngine;
import com.geolab.worldgen.v5.dag.S2ObservationSearch;
import com.geolab.worldgen.v5.dag.ops.ImmatureSummit;
import com.geolab.worldgen.v5.dag.ops.LocalPeakCrown;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.input.KeyEvent;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.common.NeoForge;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.HashMap;
import java.util.HashSet;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntBinaryOperator;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

@Mod("geolab_horn_wizard_qa")
public final class HornWizardQa {
    private final long started=System.nanoTime();
    private int stage;
    private S2WorldNbt.Identity expected;
    private CompletableFuture<String> liveCheck;
    private static final boolean ARID_SUMMIT = Boolean.getBoolean("geolab.hornWizardAridSummit");
    private static final boolean ICE_HEAT = Boolean.getBoolean("geolab.hornWizardIceHeat");
    private static final boolean ICE_CARGO = Boolean.getBoolean("geolab.hornWizardIceCargo");
    private static final boolean CONVERGENT_HEADWATERS = Boolean.getBoolean("geolab.hornWizardConvergentHeadwaters");
    private static final boolean ICE_STRAIN_HEAT = Boolean.getBoolean("geolab.hornWizardIceStrainHeat");
    private static final boolean DRAINAGE_BASINS = Boolean.getBoolean("geolab.hornWizardDrainageBasins");
    private static final boolean THERMAL_ICE_FLOW = Boolean.getBoolean("geolab.hornWizardThermalIceFlow");
    private static final boolean CIRQUE_FLOW_EVIDENCE = Boolean.getBoolean("geolab.hornWizardCirqueFlowEvidence");
    private static final boolean RETREAT_TALUS = Boolean.getBoolean("geolab.hornWizardRetreatTalus");
    private static final boolean WARM_BED_WORK = Boolean.getBoolean("geolab.hornWizardWarmBedWork");
    private static final boolean ICE_SURFACE_BALANCE = Boolean.getBoolean("geolab.hornWizardIceSurfaceBalance");
    private static final boolean SUBSTEP_SURFACE_BALANCE = Boolean.getBoolean("geolab.hornWizardSubstepSurfaceBalance");
    private static final boolean ELAPSED_ROCK_TIME = Boolean.getBoolean("geolab.hornWizardElapsedRockTime");
    private static final boolean EVOLVING_SURFACE = Boolean.getBoolean("geolab.hornWizardEvolvingSurface");
    private static final boolean TOTAL_DISCHARGE = Boolean.getBoolean("geolab.hornWizardTotalDischarge");
    private static final String REQUESTED_MODEL = System.getProperty("geolab.hornWizardModel", "");
    private static final String REQUESTED_SEASON = System.getProperty("geolab.hornWizardSeason", "");
    private static final int PEAK_X = Integer.getInteger("geolab.hornWizardPeakX", 64);
    private static final int PEAK_Z = Integer.getInteger("geolab.hornWizardPeakZ", 720);
    private static final boolean EXPECT_NO_HORN = Boolean.getBoolean("geolab.hornWizardExpectNoHorn");
    private static final boolean REOPEN = Boolean.getBoolean("geolab.hornWizardReopen");
    private static final boolean POLYHEDRAL = Boolean.getBoolean("geolab.hornWizardPolyhedral");
    private static final boolean TALL_NARROW = Boolean.getBoolean("geolab.hornWizardTallNarrow");
    private static final boolean STOCKY = Boolean.getBoolean("geolab.hornWizardStocky");
    private static final boolean SYMMETRIC = Boolean.getBoolean("geolab.hornWizardSymmetric") || TALL_NARROW;
    private static final boolean ASYMMETRIC = Boolean.getBoolean("geolab.hornWizardAsymmetric");
    private static final String CAP=System.getProperty("geolab.hornWizardCap","");
    private static final String CAP_MOISTURE=System.getProperty("geolab.hornWizardCapMoisture","");
    private static final long SEED = !CAP.isEmpty()?Long.parseLong(System.getProperty("geolab.hornWizardCapSeed")):
            ASYMMETRIC ? 106 : STOCKY ? 86 : TALL_NARROW ? 85 : SYMMETRIC ? 83 : POLYHEDRAL ? 77 : 73;
    private static final String WORLD="HornWizardQA";
    public HornWizardQa() {
        if(!Boolean.getBoolean("geolab.hornWizardQa") || !Path.of("").toAbsolutePath().getParent().endsWith("horn-wizard-qa"))
            throw new IllegalStateException("Requires a fresh isolated wizard client");
        NeoForge.EVENT_BUS.addListener(this::tick);
    }
    private void tick(ClientTickEvent.Post event) {
        var mc=Minecraft.getInstance();
        if(stage<0) return;
        try {
            long maxMinutes = POLYHEDRAL || SYMMETRIC || STOCKY || ASYMMETRIC ? 30 : 8;
            if(System.nanoTime()-started>java.util.concurrent.TimeUnit.MINUTES.toNanos(maxMinutes))
                throw new AssertionError("timeout stage "+stage+" screen="+mc.gui.screen());
            var screen=mc.gui.screen();
            if(stage==0 && screen instanceof TitleScreen) {
                if (REOPEN) {
                    stage = 7;
                    mc.createWorldOpenFlows().openWorld(WORLD, () -> {
                        throw new IllegalStateException("Could not reopen isolated summit world");
                    });
                } else {
                    stage++;
                    CreateWorldScreen.openFresh(mc,mc::stop);
                }
            } else if(stage==1 && screen instanceof CreateWorldScreen create) {
                var state=create.getUiState();
                state.setName(WORLD); state.setSeed(Long.toString(SEED)); state.setGenerateStructures(false);
                state.setWorldType(state.getNormalPresetList().stream().filter(entry->entry.preset().is(GeoLabClientEvents.S2_SEEDED_ALPINE))
                        .findFirst().orElseThrow());
                var wizard=(ScientificTerrainPresetScreen)state.getPresetEditor().createEditScreen(create,state.getSettings());
                var draft = wizard.getDraft();
                if (ARID_SUMMIT || POLYHEDRAL || SYMMETRIC || STOCKY || ASYMMETRIC || !CAP.isEmpty()) {
                    var climate = !CAP.isEmpty()?ClimateTerrainDecisionDraft.ThermalZone.valueOf(System.getProperty("geolab.hornWizardCapZone")):
                            POLYHEDRAL || TALL_NARROW || STOCKY || ASYMMETRIC ? ClimateTerrainDecisionDraft.ThermalZone.Dc
                            : SYMMETRIC ? ClimateTerrainDecisionDraft.ThermalZone.C : ClimateTerrainDecisionDraft.ThermalZone.B;
                    draft.applyThermalZoneWithFallback(climate);
                    draft.setSpawnLatitudeDeg(climate.recommendedLatitude());
                    draft.setMoisture(CAP_MOISTURE.isEmpty()?climate.recommendedMoisture():
                            ClimateTerrainDecisionDraft.ThornthwaiteMoisture.fromCode(CAP_MOISTURE).orElseThrow());
                    draft.setSeasonality(climate.recommendedSeasonality());
                    draft.setMountainSkeleton(CAP.isEmpty()?ClimateTerrainDecisionDraft.MountainSkeleton.DEEPLY_INCISED_RANGE:
                            ClimateTerrainDecisionDraft.MountainSkeleton.valueOf(System.getProperty("geolab.hornWizardCapSkeleton")));
                } else {
                    draft.setThermalZone(ClimateTerrainDecisionDraft.ThermalZone.Dc);
                    draft.setSpawnLatitudeDeg(45);
                    draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.f);
                }
                if (!REQUESTED_SEASON.isEmpty())
                    draft.setSeasonality(ClimateTerrainDecisionDraft.PrecipitationSeasonality.valueOf(REQUESTED_SEASON));
                String model = !REQUESTED_MODEL.isEmpty() ? REQUESTED_MODEL
                        : TOTAL_DISCHARGE ? S2MacroPatchEngine.CIRQUE_TOTAL_DISCHARGE_VERSION
                        : EVOLVING_SURFACE ? S2MacroPatchEngine.EVOLVING_SURFACE_CLIMATE_VERSION
                        : ELAPSED_ROCK_TIME ? S2MacroPatchEngine.ELAPSED_ROCK_TIME_VERSION
                        : SUBSTEP_SURFACE_BALANCE ? S2MacroPatchEngine.SUBSTEP_SURFACE_BALANCE_VERSION
                        : ICE_SURFACE_BALANCE ? S2MacroPatchEngine.ICE_SURFACE_BALANCE_VERSION
                        : WARM_BED_WORK ? S2MacroPatchEngine.WARM_BED_WORK_VERSION
                        : RETREAT_TALUS ? S2MacroPatchEngine.RETREAT_TALUS_VERSION
                        : CIRQUE_FLOW_EVIDENCE ? S2MacroPatchEngine.CIRQUE_FLOW_EVIDENCE_VERSION
                        : THERMAL_ICE_FLOW ? S2MacroPatchEngine.THERMAL_ICE_FLOW_VERSION
                        : DRAINAGE_BASINS ? S2MacroPatchEngine.CIRQUE_DRAINAGE_BASIN_VERSION
                        : ICE_STRAIN_HEAT ? S2MacroPatchEngine.ICE_STRAIN_HEAT_VERSION
                        : CONVERGENT_HEADWATERS ? S2MacroPatchEngine.CONVERGENT_HEADWATER_VERSION
                        : ICE_CARGO ? S2MacroPatchEngine.ICE_CARGO_VERSION
                        : ICE_HEAT ? S2MacroPatchEngine.ICE_HEAT_HISTORY_VERSION
                        : S2SeededAlpineChunkGenerator.MODEL;
                expected=wizard.getDraft().toClimateDraftSpec().resolveIdentity(SEED,model);
                stage++; mc.setScreenAndShow(wizard);
            } else if(stage>=2 && stage<=5 && screen instanceof ScientificTerrainPresetScreen) {
                if (stage == 5) {
                    var process = screen.children().stream().filter(CycleButton.class::isInstance)
                            .map(CycleButton.class::cast)
                            .findFirst().orElseThrow();
                    String defaultVersion = S2SeededAlpineChunkGenerator.MODEL.substring(
                            S2SeededAlpineChunkGenerator.MODEL.lastIndexOf('-') + 1);
                    if (!process.getMessage().getString().contains(defaultVersion))
                        throw new AssertionError("wizard default differs from production model");
                    String version = expected.model().substring(expected.model().lastIndexOf('-') + 1);
                    var visited = new HashSet<String>();
                    while (!process.getMessage().getString().contains(version)) {
                        if (!visited.add(process.getMessage().getString()))
                            throw new AssertionError("model absent from wizard: " + expected.model());
                        process.onPress(new KeyEvent(257,0,0));
                    }
                }
                var b=button(screen,stage==5?"锁定":"下一步"); stage++; b.onPress(new KeyEvent(257,0,0));
            } else if(stage==6 && screen instanceof CreateWorldScreen create) {
                var committed=(S2SeededAlpineChunkGenerator)create.getUiState().getSettings().selectedDimensions().overworld();
                if(!committed.resolveWorldIdentity(SEED).equals(expected)) throw new AssertionError("committed identity");
                stage++;
                var onCreate=CreateWorldScreen.class.getDeclaredMethod("onCreate"); onCreate.setAccessible(true); onCreate.invoke(create);
            } else if (stage==7 && screen instanceof net.minecraft.client.gui.screens.ConfirmScreen confirm) {
                var title=net.minecraft.network.chat.Component.translatable("selectWorld.warning.experimental.title");
                if (!confirm.getTitle().getString().equals(title.getString()))
                    throw new AssertionError("unexpected confirmation: "+confirm.getTitle().getString());
                stage++;
                button(confirm,net.minecraft.network.chat.CommonComponents.GUI_YES.getString()).onPress(new KeyEvent(257,0,0));
            } else if((stage==7 || stage==8) && mc.player!=null && mc.level!=null && mc.getSingleplayerServer()!=null) {
                var server=mc.getSingleplayerServer();
                stage = 9;
                liveCheck=server.submit(()->{
                    var level = server.overworld();
                    var g=(S2SeededAlpineChunkGenerator)level.getChunkSource().getGenerator();
                    var e=g.macroPatchEngine().orElseThrow();
                    if ((!REOPEN && !e.worldIdentity().equals(expected)) || e.horns().isEmpty())
                        throw new AssertionError("live identity");
                    if (!REQUESTED_SEASON.isEmpty() && !REQUESTED_SEASON.equals(e.worldIdentity().seasonCode()))
                        throw new AssertionError("native precipitation season");
                    String nativePeakModel = !REQUESTED_MODEL.isEmpty() ? REQUESTED_MODEL
                            : TOTAL_DISCHARGE ? S2MacroPatchEngine.CIRQUE_TOTAL_DISCHARGE_VERSION
                            : EVOLVING_SURFACE ? S2MacroPatchEngine.EVOLVING_SURFACE_CLIMATE_VERSION
                            : ELAPSED_ROCK_TIME ? S2MacroPatchEngine.ELAPSED_ROCK_TIME_VERSION
                            : S2MacroPatchEngine.hasCausalBasalAbrasion(e.worldIdentity().model())
                                    ? e.worldIdentity().model() : null;
                    if (nativePeakModel != null && !nativePeakModel.equals(e.worldIdentity().model()))
                        throw new AssertionError("native peak model identity");
                    return e.worldIdentity() + (ARID_SUMMIT ? "\n" + inspectAridSummit(level, g) : "")
                            + (RETREAT_TALUS ? "\n" + inspectNativeSurface(level, e, -488, -472, 1172, 1180, true) : "")
                            + (nativePeakModel != null ? "\n" + inspectNativeSurface(level, e,
                                    PEAK_X-8, PEAK_X+8, PEAK_Z-4, PEAK_Z+4, false) : "")
                            + (EXPECT_NO_HORN ? "\n" + inspectNonHorn(e) : "")
                            + (POLYHEDRAL ? "\n" + inspectPolyhedral(level,e) : "")
                            + (!CAP.isEmpty() ? "\n" + inspectHornCap(level,e) : "")
                            + (SYMMETRIC || STOCKY || ASYMMETRIC ? "\n" + inspectVariantFaces(level,e) : "");
                });
            } else if (stage == 9 && liveCheck.isDone()) {
                Path result = Path.of(REOPEN ? "wizard-reopen-result.txt" : "wizard-result.txt");
                Files.writeString(result,"HORN_WIZARD_PLAY_OK\n"+liveCheck.join()+"\n",StandardOpenOption.CREATE_NEW);
                stage=-1; mc.stop();
            }
        } catch(Throwable failure) {
            org.slf4j.LoggerFactory.getLogger(HornWizardQa.class).error("HORN_WIZARD_FAILED stage={}",stage,failure);
            stage=-1; mc.stop();
        }
    }

    private static String inspectNativeSurface(ServerLevel level, S2MacroPatchEngine engine,
                                               int minX, int maxX, int minZ, int maxZ, boolean requireTalus) {
        var crc = new java.util.zip.CRC32();
        int count = 0, talusColumns = 0;
        for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
            var column = engine.projectColumn(x, z);
            var chunk = level.getChunk(x >> 4, z >> 4);
            int top = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, x & 15, z & 15);
            if (top != column.top()) throw new AssertionError("Native surface height differs at " + x + "," + z);
            if (column.talusTop() > column.regolithTop()) talusColumns++;
            var pos = new BlockPos.MutableBlockPos();
            for (int y = top + 1; y >= column.bedrockTop() - 2; y--) {
                var actual = chunk.getBlockState(pos.set(x, y, z));
                if (!actual.equals(column.stateAt(y)))
                    throw new AssertionError("Native surface contact differs at " + pos);
                crc.update((x + "," + y + "," + z + ":" + actual + "\n")
                        .getBytes(java.nio.charset.StandardCharsets.UTF_8));
            }
            count++;
        }
        if (requireTalus && talusColumns == 0) throw new AssertionError("No native talus in the toe transect");
        String marker = requireTalus ? "S2_NATIVE_RETREAT_TALUS_OK" : "S2_NATIVE_PEAK_SURFACE_OK";
        return marker + " columns=" + count + " talus_columns=" + talusColumns
                + " column_crc32=" + Long.toHexString(crc.getValue());
    }

    private static String inspectVariantFaces(ServerLevel level,S2MacroPatchEngine engine) {
        boolean bandWitness = ASYMMETRIC && S2MacroPatchEngine.hasFaceAlignedWalls(engine.worldIdentity().model());
        if(engine.worldIdentity().seed()!=SEED || !(bandWitness || S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(engine.worldIdentity().model())))
            throw new AssertionError("Wrong horn scenario");
        var bounds=new S2ObservationSearch.Bounds(PEAK_X-8,PEAK_Z-8,PEAK_X+8,PEAK_Z+8);
        String key=ASYMMETRIC?"horn_asymmetric":STOCKY?"residual_polyhedral_peak":"horn_symmetric";
        var m=S2ObservationSearch.searchLandform(engine,key,PEAK_X+.5,PEAK_Z+.5,8,bounds,()->false).match().orElseThrow();
        int expectedY = bandWitness ? 2604 : ASYMMETRIC ? 2603 : STOCKY ? 2618 : TALL_NARROW ? 2498 : 2732;
        if(m.targetX()!=(ASYMMETRIC?-448:STOCKY?-628:TALL_NARROW?-472:-376) || m.targetY()!=expectedY || m.targetZ()!=(ASYMMETRIC?436:STOCKY?-312:TALL_NARROW?-8:-16))
            throw new AssertionError("Unexpected summit for "+key);
        var p=engine.horns().orElseThrow().within(PEAK_X,PEAK_Z,PEAK_X,PEAK_Z,key,()->false).getFirst();
        if(p.sides().size()!=(STOCKY?4:3)) throw new AssertionError("Unexpected cirque face count");
        var position=m.targetX()+","+m.targetY()+","+m.targetZ();
        var receipt=new StringBuilder((ASYMMETRIC?"S01_NATIVE_ASYMMETRIC_OK":STOCKY?"S01_NATIVE_POLYHEDRAL_OK":"S01_NATIVE_SYMMETRIC_OK")+" target="+position);
        if (bandWitness) {
            String detail = p.describe(true);
            if (!m.detailSummary().equals(detail) || !detail.contains("同高轮廓："))
                throw new AssertionError("Locator does not report the contour band evidence");
            if (S2MacroPatchEngine.hasLayeredRetreatTalus(engine.worldIdentity().model())
                    && !detail.contains("一侧在 7/9 层内退"))
                throw new AssertionError("Unexpected contour-band evidence for the layered talus witness: " + detail);
            receipt.append("\nS01_NATIVE_CONTOUR_BAND_OK ").append(detail);
        }
        if(TALL_NARROW || STOCKY || ASYMMETRIC) {
            var tall=S2ObservationSearch.searchLandform(engine,STOCKY?"low_stocky_peak":"tall_narrow_peak",PEAK_X+.5,PEAK_Z+.5,8,bounds,()->false).match().orElseThrow();
            if(tall.targetX()!=m.targetX() || tall.targetY()!=m.targetY() || tall.targetZ()!=m.targetZ())
                throw new AssertionError("Tall and symmetric labels refer to different peaks");
            receipt.append(STOCKY?"\nS01_NATIVE_LOW_STOCKY_OK target=":"\nS01_NATIVE_TALL_NARROW_OK target=").append(position);
        }
        for(var side:p.sides()) {
            var f=side.source();
            if(ASYMMETRIC) receipt.append("\nwall=").append(f.wallX()).append(",").append(f.wallZ())
                    .append(" common_radius_m=").append(side.oldContourRadius()).append("->").append(side.contourRadius())
                    .append(" net_lowering_m=").append(side.wallLowering());
            for(int[] q:new int[][]{{f.wallX(),f.wallZ()},{f.toeX(),f.toeZ()}})
                receipt.append("\n").append(q[0]).append(",").append(q[1]).append(" ")
                        .append(inspectNativeSurface(level,engine,q[0]-1,q[0]+1,q[1]-1,q[1]+1,false));
        }
        return receipt.toString();
    }

    private static String inspectPolyhedral(ServerLevel level,S2MacroPatchEngine engine) {
        if (engine.worldIdentity().seed()!=77 || !S2MacroPatchEngine.SHARED_EXPOSURE_VERSION.equals(engine.worldIdentity().model()))
            throw new AssertionError("Wrong polyhedral scenario");
        var result=S2ObservationSearch.searchLandform(engine,"residual_polyhedral_peak",PEAK_X+.5,PEAK_Z+.5,8,
                new S2ObservationSearch.Bounds(PEAK_X-8,PEAK_Z-8,PEAK_X+8,PEAK_Z+8),()->false);
        var m=result.match().orElseThrow();
        if(m.targetX()!=-395 || m.targetZ()!=808 || m.targetY()!=3038)
            throw new AssertionError("unexpected polyhedral peak "+m);
        var receipt=new StringBuilder("S01_NATIVE_POLYHEDRAL_OK target=-395,3038,808");
        for (int[] p:new int[][]{{-240,768},{-216,792},{-528,816},{-552,792},
                                 {-288,768},{-288,744},{-408,816},{-384,840}})
            receipt.append("\n").append(p[0]).append(",").append(p[1]).append(" ")
                    .append(inspectNativeSurface(level,engine,p[0]-1,p[0]+1,p[1]-1,p[1]+1,false));
        return receipt.toString();
    }

    private static String inspectNonHorn(S2MacroPatchEngine engine) {
        var bounds = new S2ObservationSearch.Bounds(PEAK_X,PEAK_Z,PEAK_X,PEAK_Z);
        int checked = 0;
        for (var entry : S2ObservationSearch.landformLabels(engine.worldIdentity().model()).entrySet()) {
            if (!entry.getValue().startsWith("S01 ") || entry.getKey().equals("asymmetric_horn")) continue;
            var result = S2ObservationSearch.searchLandform(engine, entry.getKey(), PEAK_X+.5, PEAK_Z+.5,
                    1, bounds, () -> false);
            if (result.status() != NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS)
                throw new AssertionError("Unexpected S01 negative control result for " + entry.getKey() + ": " + result);
            checked++;
        }
        if (checked != 6) throw new AssertionError("Expected six S01 variants");
        return "S01_NATIVE_NON_HORN_OK x="+PEAK_X+" z="+PEAK_Z+" variants="+checked;
    }

    private static String inspectAridSummit(ServerLevel level, S2SeededAlpineChunkGenerator generator) {
        int x = -5, z = 711;
        var engine = generator.macroPatchEngine().orElseThrow();
        var found = S2ObservationSearch.searchLandform(engine, "immature_blunt_peak", x + .5, z + .5, 1,
                new S2ObservationSearch.Bounds(x,z,x,z), () -> false).match().orElseThrow();
        var chunks = new HashMap<Long, LevelChunk>();
        IntBinaryOperator nativeRock = nativeBedrock(level,chunks);
        var nativeCrown = LocalPeakCrown.at(x,z,nativeRock,() -> {}).orElseThrow();
        var nativeCap = ImmatureSummit.measure(nativeCrown,nativeRock,
                (wx,wz) -> (int) Math.round(engine.inheritedRelief().spectralSplitElevation1m(wx,wz)),
                (gx,gz) -> {
                    var patch = engine.macroPatch(gx >> 5, gz >> 5);
                    return patch.cutGlacial(patch.nodeIndex(gx,gz));
                }, () -> {}).orElseThrow();
        if (!nativeCap.describe().equals(found.detailSummary()) || found.targetX() != x || found.targetZ() != z)
            throw new AssertionError("Native peak differs from S04 locator");
        return "S04_NATIVE_CAP_OK x=" + nativeCap.centreX() + " y=" + nativeCap.topY() + " z=" + nativeCap.centreZ()
                + " largest_ice_cut_m=" + nativeCap.largestIceCut() + " chunks_read=" + chunks.size();
    }
    private static IntBinaryOperator nativeBedrock(ServerLevel level,HashMap<Long,LevelChunk> chunks) {
        var rocks = new HashSet<Block>();
        for (var type : ScientificRockType.values()) rocks.add(GeoLabRockBlocks.block(type));
        return (wx,wz) -> {
            int cx = wx >> 4, cz = wz >> 4;
            long chunkKey = (long) cx << 32 | Integer.toUnsignedLong(cz);
            var chunk = chunks.computeIfAbsent(chunkKey, ignored -> level.getChunk(cx, cz));
            int surface = chunk.getHeight(Heightmap.Types.WORLD_SURFACE, wx & 15, wz & 15);
            var pos = new BlockPos.MutableBlockPos();
            for (int y = surface; y >= level.getMinY(); y--)
                if (rocks.contains(chunk.getBlockState(pos.set(wx,y,wz)).getBlock())) return y;
            throw new AssertionError("Missing summit bedrock at " + wx + "," + wz);
        };
    }
    private static String inspectHornCap(ServerLevel level,S2MacroPatchEngine engine) {
        int x=PEAK_X,z=PEAK_Z;
        if(engine.worldIdentity().seed()!=SEED || !engine.worldIdentity().climateThermalCode().equals(System.getProperty("geolab.hornWizardCapZone"))
                || (!CAP_MOISTURE.isEmpty() && !engine.worldIdentity().moistureClass().equals(CAP_MOISTURE))
                || !engine.worldIdentity().landformSkeleton().equals(System.getProperty("geolab.hornWizardCapSkeleton")))
            throw new AssertionError("Wrong cap identity");
        var rock=nativeBedrock(level,new HashMap<>());
        var control=engine.withoutCirqueOccupation();
        int top=rock.applyAsInt(x,z),oldTop=control.projectColumn(x,z).bedrockTop(),low=top,high=top,oldHigh=oldTop,mask=0,count=0;
        var crc=new java.util.zip.CRC32();
        for(int dz=-8;dz<=8;dz++) for(int dx=-8;dx<=8;dx++) if(dx*dx+dz*dz<=64) {
            int a=rock.applyAsInt(x+dx,z+dz),b=control.projectColumn(x+dx,z+dz).bedrockTop();
            if(a!=engine.projectColumn(x+dx,z+dz).bedrockTop()) throw new AssertionError("Native cap projection differs");
            low=Math.min(low,a);high=Math.max(high,a);oldHigh=Math.max(oldHigh,b);count++;
            if(dx!=0 && dz!=0 && oldTop-b>=3) mask|=1<<((dx>0?2:0)+(dz>0?1:0));
            crc.update((dx+","+dz+":"+a+","+b+"\n").getBytes(java.nio.charset.StandardCharsets.US_ASCII));
        }
        var match=S2ObservationSearch.searchLandform(engine,"blunted_top_horn",x+.5,z+.5,1,
                new S2ObservationSearch.Bounds(x,z,x,z),()->false);
        if(count!=197 || top!=high || high-low>1) throw new AssertionError("Not a native low-relief cap");
        boolean positive=CAP.equals("positive");
        var walls=new StringBuilder();
        if(positive) {
            var m=match.match().orElseThrow();
            if(m.targetX()!=x || m.targetZ()!=z || oldHigh!=oldTop || oldTop<=top || Integer.bitCount(mask)<3)
                throw new AssertionError("Missing positive cap evidence");
            var p=engine.horns().orElseThrow().within(x,z,x,z,"blunted_top_horn",()->false).getFirst();
            if(p.bluntedCapLoss()!=oldTop-top || p.sides().size()<3) throw new AssertionError("Cap profile mismatch");
            for(var side:p.sides()) for(int[] q:new int[][]{{side.source().wallX(),side.source().wallZ()},{side.source().toeX(),side.source().toeZ()}})
                walls.append("\n").append(q[0]).append(",").append(q[1]).append(" ").append(inspectNativeSurface(level,engine,q[0]-1,q[0]+1,q[1]-1,q[1]+1,false));
        } else if(oldTop!=top || match.status()!=NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS)
            throw new AssertionError("Inherited cap incorrectly attributed to erosion");
        String host=System.getProperty("geolab.hornWizardCapHost","");
        if(!host.isEmpty()) {
            var m=S2ObservationSearch.searchLandform(engine,host,x+.5,z+.5,1,
                    new S2ObservationSearch.Bounds(x,z,x,z),()->false).match().orElseThrow();
            if(m.targetX()!=x || m.targetZ()!=z || m.targetY()!=engine.projectColumn(x,z).fluidOrGroundTop())
                throw new AssertionError("Inherited flat belongs to a different horn");
            walls.append("\nS01_NATIVE_CAP_HOST_OK variant=").append(host).append(" target=")
                    .append(x).append(",").append(m.targetY()).append(",").append(z);
        }
        return (positive?"S01_NATIVE_BLUNTED_OK":"S01_NATIVE_INHERITED_CAP_OK")+" x="+x+" z="+z+" columns="+count+
                " bedrock_y="+top+" range="+(high-low)+" centre_loss="+(oldTop-top)+" old_steep_quadrants="+Integer.bitCount(mask)+
                " paired_crc32="+Long.toHexString(crc.getValue())+walls;
    }
    private static Button button(Screen s,String text) {
        return s.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b->b.active && b.getMessage().getString().contains(text)).findFirst().orElseThrow();
    }
}
