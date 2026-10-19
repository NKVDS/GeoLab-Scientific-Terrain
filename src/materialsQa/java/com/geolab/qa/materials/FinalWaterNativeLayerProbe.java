package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterNativeLayer;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Actual source-fluid palette/count/codec tests. Water-only detached layer;
 * NOT a terrain overlay, full wet chunk or scientific fluid-tick claim. */
final class FinalWaterNativeLayerProbe {
    private static int checks;
    static void verify(PalettedContainerFactory factory) throws Exception {
        checks = 0;
        for (int baseY : new int[]{-32, 1600}) {
            var water = fixture(baseY);
            var plan = compile(water, new StagedMetrePatch.Bounds(-16, -16, 16, 16));
            check(plan.accounting().fullUnitVoxelCubes() == 5120, "whole physical footprint quantizes once");
            check(Math.abs(plan.accounting().observedContinuousWaterCubicMetres() - 5248) < 1e-6, "actual finite historical rain5248m3");
            check(Math.abs(plan.accounting().unrepresentedContinuousWaterCubicMetres() - 128) < 1e-6, "unrepresented finite water remains explicit");
            int first = Math.floorDiv(baseY, 16);
            for (int sectionY : new int[]{first - 1, first, first + 1, 383}) {
                var result = SparseFinalWaterNativeLayer.realize(plan, sectionY, factory);
                check(result.chunkX() == -1 && result.chunkZ() == -1 && result.sectionY() == sectionY
                        && result.planFingerprint().equals(plan.fingerprint()), "absolute negative chunk/high-Y/source binding");
                int expected = sectionY == first ? 4096 : sectionY == first + 1 ? 1024 : 0;
                check(result.voxelCubes() == expected, "section is an observation slice, never another5120m3 account");
                verifyStates(result.section(), sectionY, baseY);
                counts(result.section(), expected);
                binaryRoundtrip(result.section(), factory, sectionY, baseY, expected);
                var repeat = SparseFinalWaterNativeLayer.realize(plan, sectionY, factory);
                var before = repeat.section().getBlockState(0, 0, 0);
                result.section().setBlockState(0, 0, 0, before.isEmpty() ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState());
                check(repeat.section().getBlockState(0, 0, 0) == before, "exclusive mutable native layer ownership");
                check(!result.publicationAuthorized() && !result.nativeSolidCompatibilityProved() && !result.fluidDynamicsVolumeConserved(), "no terrain/world or fluid-mass authority");
            }
            rejects(IllegalArgumentException.class, () -> SparseFinalWaterNativeLayer.realize(plan, -129, factory), "below envelope");
            rejects(IllegalArgumentException.class, () -> SparseFinalWaterNativeLayer.realize(plan, 384, factory), "above envelope");
            rejects(IllegalArgumentException.class, () -> SparseFinalWaterNativeLayer.realize(plan, Integer.MAX_VALUE, factory), "overflow section coordinate");
            rejects(IllegalArgumentException.class, () -> SparseFinalWaterNativeLayer.realize(plan, Integer.MIN_VALUE, factory), "negative overflow section coordinate");
            var partial = compile(water, new StagedMetrePatch.Bounds(-16, -16, 8, 16));
            rejects(IllegalArgumentException.class, () -> SparseFinalWaterNativeLayer.realize(partial, first, factory), "partial footprint cannot authorize a full native section");
            var shifted = compile(water, new StagedMetrePatch.Bounds(-15, -16, 15, 16));
            rejects(IllegalArgumentException.class, () -> SparseFinalWaterNativeLayer.realize(shifted, first, factory), "nonaligned footprint cannot authorize native section coordinates");
            var sites = new AtomicInteger();
            PlanningCancellation.run(() -> { sites.incrementAndGet(); return false; }, () -> SparseFinalWaterNativeLayer.realize(plan, first, factory));
            int count = sites.get(); check(count > 4096, "observed actual native water write checkpoints");
            for (int at : new int[]{1, count / 2, count - 2}) {
                var polls = new AtomicInteger();
                rejects(PlanningCancellation.Cancelled.class, () -> PlanningCancellation.run(() -> polls.incrementAndGet() >= at,
                        () -> SparseFinalWaterNativeLayer.realize(plan, first, factory)), "no cancelled partial native layer escapes");
            }
            var retry = SparseFinalWaterNativeLayer.realize(plan, first, factory);
            check(retry.voxelCubes() == 4096, "clean retry after actual partial writes"); retry.section().acquire(); retry.section().release();
        }
        GeoLab.LOGGER.info("FINAL_WATER_NATIVE_LAYER_OK checks={} columns=256 sections=8 negative_coordinates=true high_y=true actual_source_fluid=true native_counts=true binary_nbt=true cancellation=true detached_layer_only=true terrain_overlay=false light=false full=false world_reopen=false fluid_mass_conservation=false visible_chunks_per_second=UNMEASURED", checks);
    }
    private static SparseFinalHydrology.Result fixture(int base) {
        var inert = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        var nodes = new ArrayList<SparseLandscapeEvolution.Node>(); var endpoints = new TreeMap<String, SparseLandscapeEvolution.Endpoint>();
        String[] ids = {"a", "b", "c", "d", "o"};
        int[][] positions = {{-16, -16}, {0, -16}, {0, 0}, {-16, 0}, {-8, -8}};
        for (int i = 0; i < 5; i++) {
            var node = new SparseLandscapeEvolution.Node(ids[i], positions[i][0], positions[i][1], i == 4 ? 256.0 / 3 : 256.0 / 6,
                    base, 0, .2, 20.5, 1, inert); nodes.add(node); endpoints.put(node.id(), node.endpoint());
        }
        var edges = new ArrayList<SparseLandscapeEvolution.Edge>(); var ports = new ArrayList<SparseLandscapeEvolution.BoundaryPort>();
        var triangles = new ArrayList<SparseHistoryReconstruction.Triangle>();
        for (int i = 0; i < 4; i++) {
            edges.add(new SparseLandscapeEvolution.Edge("edge/" + ids[i], ids[i], "o", Math.sqrt(128), Math.sqrt(128)));
            var in = endpoints.get(ids[i]);
            ports.add(SparseLandscapeEvolution.BoundaryPort.noFlux("port/" + ids[i], "finite-water-native-laboratory", in,
                    new SparseLandscapeEvolution.Endpoint("outside/" + ids[i], in.xMetres() + Math.signum(in.xMetres() + 8),
                            in.zMetres() + Math.signum(in.zMetres() + 8))));
            triangles.add(new SparseHistoryReconstruction.Triangle("triangle/" + i, ids[i], ids[(i + 1) % 4], "o"));
        }
        var context = new SparseLandscapeEvolution.Context("native-water-layer-lab", "native-water-bed", "one-epoch", "finite-water-native-laboratory", TallWorldSpec.scientificBareRock());
        var mesh = new SparseLandscapeEvolution.Mesh(context, nodes, edges, Set.of("a", "b", "c", "d"), ports,
                "Actual256m2 laboratory floor", true, "Prescribed historical enclosure, not natural terrain closure");
        var plan = new SparseLandscapeEvolution.Plan(List.of(new SparseLandscapeEvolution.Epoch("finite-rain", 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION))), new SparseLandscapeEvolution.Limits(100, 100, 16, 100_000, 1, 1e-8, .2, 1e-8));
        var execution = SparseLandscapeEvolution.evolve(mesh, plan); execution.requireComplete();
        var frozen = SparseHistoryReconstruction.freeze(mesh, plan, execution, triangles);
        String parent = GeologicalHistory.digest("native-water-layer", mesh.fingerprint(), execution.fingerprint(), frozen.fingerprint());
        var walls = new ArrayList<SparseFinalHydrology.BoundarySupport>();
        for (int i = 0; i < 4; i++) walls.add(new SparseFinalHydrology.BoundarySupport(ids[i], ids[(i + 1) % 4], parent,
                frozen.finalField().fingerprint(), SparseFinalHydrology.BoundaryKind.CONTAINED_THROUGH_HEAD, base + 40, "", "Declared finite laboratory enclosure"));
        var water = SparseFinalHydrology.solveBound(parent, mesh, plan, execution, frozen, List.of(), walls,
                new SparseFinalHydrology.Limits(100, 100, 1_000_000, 96, 1e-10, Math.max(100, base + 100)));
        water.requireComplete();
        return water;
    }
    private static SparseFinalWaterVoxelPlan.Plan compile(SparseFinalHydrology.Result water, StagedMetrePatch.Bounds bounds) {
        return SparseFinalWaterVoxelPlan.compile(water, bounds, new SparseFinalWaterVoxelPlan.Limits(256, 100_000, 1_000_000)).requireComplete();
    }
    private static void verifyStates(LevelChunkSection section, int sectionY, int base) {
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
            int worldY = sectionY * 16 + y; boolean wet = worldY >= base && worldY < base + 20;
            var state = section.getBlockState(x, y, z);
            check(state == (wet ? Blocks.WATER.defaultBlockState() : Blocks.AIR.defaultBlockState()), "native state differs from source-bound full cube");
            check(state.getFluidState().isEmpty() == !wet, "native fluid state differs from water intent");
            if (wet) check(state.getFluidState().isSource() && state.getFluidState().getAmount() == 8, "actual vanilla source fluid, not a solid proxy");
        }
    }
    private static void counts(LevelChunkSection section, int expected) {
        check(section.hasOnlyAir() == (expected == 0) && section.hasFluid() == (expected > 0), "native water occupancy/fluid counters");
        section.recalcBlockCounts();
        check(section.hasOnlyAir() == (expected == 0) && section.hasFluid() == (expected > 0), "native water recount parity");
    }
    private static void binaryRoundtrip(LevelChunkSection section, PalettedContainerFactory factory, int sectionY, int base, int expected) throws Exception {
        var codec = factory.blockStatesContainerCodec();
        CompoundTag tag = (CompoundTag) codec.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow();
        var bytes = new ByteArrayOutputStream(); NbtIo.write(tag, new DataOutputStream(bytes));
        var read = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var restored = new LevelChunkSection(codec.parse(NbtOps.INSTANCE, read).getOrThrow(), section.getBiomes());
        verifyStates(restored, sectionY, base); counts(restored, expected);
    }
    private static void rejects(Class<? extends Throwable> type, Runnable action, String message) {
        try { action.run(); } catch (Throwable failure) { check(type.isInstance(failure), message + ": " + failure); return; }
        throw new AssertionError(message);
    }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
