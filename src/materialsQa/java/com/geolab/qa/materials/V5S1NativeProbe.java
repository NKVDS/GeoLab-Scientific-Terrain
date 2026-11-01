package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.worldgen.metre.StagedMetrePatch;
import com.geolab.worldgen.natural.SparseFinalHydrology;
import com.geolab.worldgen.natural.SparseFinalWaterNativeLayer;
import com.geolab.worldgen.natural.SparseFinalWaterVoxelPlan;
import com.geolab.worldgen.v5.*;
import com.mojang.serialization.Lifecycle;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.nbt.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;
import net.minecraft.world.level.levelgen.Heightmap;

/** Packaged FML native storage evidence only; no world or player save is opened. */
public final class V5S1NativeProbe {
    private V5S1NativeProbe() {}

    @SuppressWarnings("unchecked")
    public static void run() throws Exception {
        var lookup = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        Registry<Biome> biomes = (Registry<Biome>) MappedRegistry.class.getConstructor(ResourceKey.class, Lifecycle.class)
                .newInstance(Registries.BIOME, Lifecycle.stable());
        lookup.listElements().forEach(h -> Registry.register(biomes, h.key(), h.value()));
        biomes.freeze();
        var registries = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(registries::add); registries.add(biomes);
        var access = (RegistryAccess) Class.forName("net.minecraft.core.RegistryAccess$ImmutableRegistryAccess")
                .getConstructor(java.util.List.class).newInstance(registries);
        var factory = PalettedContainerFactory.create(access);
        verifyWaterSnowOverlap();
        var root = Path.of("v5-s1-evidence");
        Files.createDirectories(root);
        boolean reopen = Boolean.getBoolean("geolab.v5S1Reopen");
        var archivePath = root.resolve("scene.gv5");
        V5S1Scene scene;
        if (reopen) scene = V5S1Archive.read(Files.readAllBytes(archivePath));
        else {
            scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73));
            Files.write(archivePath, V5S1Archive.write(scene), java.nio.file.StandardOpenOption.CREATE_NEW);
        }
        verifyWater(scene, factory, root, reopen);
        long reads = 0, gravelSurfaceColumns = 0, snowColumns = 0, bareColumns = 0;
        long graniteBedrockColumns = 0, sandstoneBedrockColumns = 0;
        var snowChunk = scene.snow().cells().stream().filter(c -> c.layers() > 0)
                .map(c -> new ChunkPos(Math.floorDiv(c.x(), 16), Math.floorDiv(c.z(), 16)))
                .filter(p -> scene.snow().cells().stream().anyMatch(c -> c.layers() == 0
                        && Math.floorDiv(c.x(), 16) == p.x() && Math.floorDiv(c.z(), 16) == p.z()))
                .findFirst().orElseThrow(() -> new AssertionError("No native chunk contains both snow and exposed controls"));
        for (var pos : new ChunkPos[]{snowChunk, new ChunkPos(0, 7), new ChunkPos(15, 8)}) {
            var target = root.resolve("chunk-" + pos.x() + "-" + pos.z() + ".nbt");
            ProtoChunk actual;
            if (!reopen) {
                actual = V5S1NativeChunk.realize(scene, pos, factory);
                reads += V5S1NativeChunk.requireC2(scene, actual);
                var tag = new CompoundTag();
                tag.putString("science", scene.fingerprint()); tag.putString("executor", V5S1NativeChunk.EXECUTOR);
                var sections = new ListTag();
                for (int i = 0; i < actual.getSectionsCount(); i++) {
                    var section = new CompoundTag(); section.putInt("section_y", i - 128);
                    section.put("states", factory.blockStatesContainerCodec().encodeStart(NbtOps.INSTANCE,
                            actual.getSection(i).getStates()).getOrThrow());
                    sections.add(section);
                }
                tag.put("sections", sections);
                try (var out = new java.io.DataOutputStream(Files.newOutputStream(target, java.nio.file.StandardOpenOption.CREATE_NEW))) {
                    NbtIo.write(tag, out);
                }
            } else {
                CompoundTag tag;
                try (var in = new java.io.DataInputStream(Files.newInputStream(target))) { tag = NbtIo.read(in); }
                if (!tag.getString("science").orElseThrow().equals(scene.fingerprint())
                        || !tag.getString("executor").orElseThrow().equals(V5S1NativeChunk.EXECUTOR))
                    throw new AssertionError("Native V5 source identity mismatch");
                actual = new ProtoChunk(pos, UpgradeData.EMPTY, LevelHeightAccessor.create(-2048, 8192), factory, null);
                var sections = (ListTag) tag.get("sections");
                if (sections.size() != 512) throw new AssertionError("Missing V5 sections");
                boolean[] seen = new boolean[512];
                for (var entry : sections) {
                    var section = (CompoundTag) entry;
                    int i = section.getInt("section_y").orElseThrow() + 128;
                    if (i < 0 || i >= 512 || seen[i]) throw new AssertionError("Aliased V5 section address");
                    seen[i] = true;
                    var states = factory.blockStatesContainerCodec().parse(NbtOps.INSTANCE, section.get("states")).getOrThrow();
                    actual.getSections()[i] = new LevelChunkSection(states, actual.getSection(i).getBiomes());
                }
                Heightmap.primeHeightmaps(actual, java.util.EnumSet.of(Heightmap.Types.WORLD_SURFACE_WG, Heightmap.Types.OCEAN_FLOOR_WG));
                reads += V5S1NativeChunk.requireC2(scene, actual);
            }
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                int ax = pos.getMinBlockX() + x, az = pos.getMinBlockZ() + z;
                var surface = V5S1BlockMapper.column(scene, ax, az);
                if (actual.getBlockState(new BlockPos(ax, surface.surfaceY(), az)).is(Blocks.GRAVEL))
                    gravelSurfaceColumns++;
                var bedrock = actual.getBlockState(new BlockPos(ax, surface.bedrockTopY(), az));
                if (bedrock.is(Blocks.GRANITE)) graniteBedrockColumns++;
                if (bedrock.is(Blocks.SANDSTONE)) sandstoneBedrockColumns++;
                if (surface.snowLayers() > 0) {
                    snowColumns++;
                    var snow = actual.getBlockState(new BlockPos(ax, surface.surfaceY() + 1, az));
                    if (!snow.is(Blocks.SNOW) || snow.getValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS) != surface.snowLayers())
                        throw new AssertionError("Native probe lost the planned snow state/depth");
                } else bareColumns++;
            }
            var column = V5S1BlockMapper.column(scene, pos.getMinBlockX(), pos.getMinBlockZ());
            actual.setBlockState(new BlockPos(pos.getMinBlockX(), column.surfaceY(), pos.getMinBlockZ()), Blocks.AIR.defaultBlockState());
            boolean refused = false;
            try { V5S1NativeChunk.requireC2(scene, actual); } catch (IllegalStateException expected) { refused = true; }
            if (!refused) throw new AssertionError("Native C2 accepted removed roof");
        }
        if (snowColumns == 0 || bareColumns == 0 || graniteBedrockColumns == 0 || sandstoneBedrockColumns == 0)
            throw new AssertionError("Native selection did not observe required snow, exposed, granite and sandstone controls");
        GeoLab.LOGGER.info("V5_S1_NATIVE_OK reopen={} fingerprint={} reads={} chunks=3 full_height=8192 gravel_surface_columns={} snow_columns={} bare_columns={} granite_bedrock_columns={} sandstone_bedrock_columns={} source_rebuilt={} native_palette_binary_nbt=true actual_world=false client=false",
                reopen, scene.fingerprint(), reads, gravelSurfaceColumns, snowColumns, bareColumns,
                graniteBedrockColumns, sandstoneBedrockColumns, reopen);
    }

    /** Direct adapter controls; no fabricated hydrology plan or publication authority. */
    private static void verifyWaterSnowOverlap() throws Exception {
        var state = V5S1NativeChunk.class.getDeclaredMethod("state", V5S1BlockColumn.class,
                java.util.Optional.class, int.class);
        state.setAccessible(true);
        var snow = new V5S1BlockColumn(0, 0, 999, 1000, 0, 4);
        var above = java.util.Optional.of(new SparseFinalWaterVoxelPlan.Range(1002, 1004, "adapter-control"));
        if (!state.invoke(null, snow, java.util.Optional.empty(), 1001).equals(V5S1NativeChunk.state(snow, 1001))
                || !state.invoke(null, snow, above, 1001).equals(V5S1NativeChunk.state(snow, 1001))
                || !state.invoke(null, snow, above, 1002).equals(Blocks.WATER.defaultBlockState())
                || !state.invoke(null, snow, above, 1003).equals(Blocks.WATER.defaultBlockState())
                || !state.invoke(null, snow, above, 1004).equals(Blocks.AIR.defaultBlockState()))
            throw new AssertionError("V5 disjoint water must preserve snow and half-open water bounds");
        for (int y : new int[]{999, 1000, 1001}) {
            var overlap = java.util.Optional.of(new SparseFinalWaterVoxelPlan.Range(y, y + 1, "adapter-conflict"));
            try {
                state.invoke(null, snow, overlap, y);
                throw new AssertionError("V5 water accepted overlap with rock, sediment or static snow at " + y);
            } catch (java.lang.reflect.InvocationTargetException expected) {
                if (!(expected.getCause() instanceof IllegalStateException failure)
                        || !failure.getMessage().equals("V5 contained water overlaps solid or static snow"))
                    throw expected;
            }
        }
    }

    private static void verifyWater(V5S1Scene scene, PalettedContainerFactory factory, Path root,
                                    boolean reopen) throws Exception {
        var receiver = scene.history().nodes().stream()
                .min(java.util.Comparator.comparingDouble(com.geolab.worldgen.natural.SparseLandscapeEvolution.NodeState::surfaceYMetres))
                .orElseThrow().id();
        var receipt = new SparseFinalHydrology.WaterReceipt("modern-test-receipt", "modern/test", scene.fingerprint(),
                scene.reconstruction().finalField().fingerprint(), "independent-modern-surface-water-test",
                receiver, 1_000_000, 1_000_000, "bounded test inventory only");
        var suppliedWater = V5S1FinalWater.solve(scene, List.of(receipt));
        if (suppliedWater.status() != SparseFinalHydrology.Status.COMPLETE
                || suppliedWater.ledger().newReceiptInputCubicMetres() != receipt.deliveredCubicMetres()
                || suppliedWater.ledger().finalExportCubicMetres() != receipt.deliveredCubicMetres()
                || suppliedWater.ledger().retainedFiniteVolumeInputCubicMetres() != 0
                || suppliedWater.ledger().continuousTriangleStorageCubicMetres() != 0
                || suppliedWater.ledger().residualCubicMetres() != 0 || !suppliedWater.lakes().isEmpty())
            throw new AssertionError("Finite S1 water must completely export through its physical outlet crossings");
        var suppliedPlan = V5S1FinalWater.compile(scene, List.of(receipt), new StagedMetrePatch.Bounds(0, 112, 16, 16),
                new SparseFinalWaterVoxelPlan.Limits(256, 100_000, 1_000_000)).requireComplete();
        if (suppliedPlan.accounting().observedContinuousWaterCubicMetres() != 0
                || suppliedPlan.accounting().fullUnitVoxelCubes() != 0
                || suppliedPlan.accounting().unrepresentedContinuousWaterCubicMetres() != 0)
            throw new AssertionError("Fully exported finite S1 input fabricated standing-water cubes");
        var replayedWater = V5S1FinalWater.solve(scene, List.of(receipt, receipt));
        if (replayedWater.status() != SparseFinalHydrology.Status.UNKNOWN
                || replayedWater.reason() != SparseFinalHydrology.UnknownReason.REPLAYED_STOCK)
            throw new AssertionError("Replayed finite S1 water source must remain independently unknown");
        var rejectedPlan = SparseFinalWaterVoxelPlan.compile(replayedWater, new StagedMetrePatch.Bounds(0, 112, 16, 16),
                new SparseFinalWaterVoxelPlan.Limits(256, 100_000, 1_000_000));
        if (rejectedPlan.reason() != SparseFinalWaterVoxelPlan.Reason.WATER_UNKNOWN || rejectedPlan.plan().isPresent())
            throw new AssertionError("Unknown replayed S1 source must not publish a water plan");
        var dryWater = V5S1FinalWater.solve(scene);
        dryWater.requireComplete();
        if (!dryWater.lakes().isEmpty() || dryWater.ledger().continuousTriangleStorageCubicMetres() != 0
                || dryWater.ledger().finalExportCubicMetres() != 0)
            throw new AssertionError("Default S1 dry control unexpectedly contains modern water");
        var plan = V5S1FinalWater.compile(scene, List.of(), new StagedMetrePatch.Bounds(0, 112, 16, 16),
                new SparseFinalWaterVoxelPlan.Limits(256, 100_000, 1_000_000)).requireComplete();
        if (plan.accounting().fullUnitVoxelCubes() != 0 || plan.accounting().observedContinuousWaterCubicMetres() != 0
                || plan.accounting().unrepresentedContinuousWaterCubicMetres() != 0)
            throw new AssertionError("Dry S1 control fabricated local native water");
        var path = root.resolve("water-layer.nbt");
        var saved = new CompoundTag();
        var sections = new ListTag();
        int[] addresses = {-128, 62, 383};
        var codec = factory.blockStatesContainerCodec();
        if (reopen) {
            try (var in = new java.io.DataInputStream(Files.newInputStream(path))) { saved = NbtIo.read(in); }
            if (!saved.getString("plan").orElseThrow().equals(plan.fingerprint())
                    || !saved.getString("executor").orElseThrow().equals(SparseFinalWaterNativeLayer.EXECUTOR))
                throw new AssertionError("Saved S1 water layer has foreign source ownership");
            sections = (ListTag) saved.get("sections");
            if (sections == null || sections.size() != addresses.length)
                throw new AssertionError("Missing S1 water layer sections");
        }
        long reads = 0;
        for (int i = 0; i < addresses.length; i++) {
            int sy = addresses[i];
            var actual = SparseFinalWaterNativeLayer.realize(plan, sy, factory);
            if (actual.voxelCubes() != 0 || actual.chunkX() != 0 || actual.chunkZ() != 7
                    || !actual.planFingerprint().equals(plan.fingerprint()) || actual.publicationAuthorized())
                throw new AssertionError("S1 detached water layer source/count contract");
            var section = actual.section();
            if (reopen) {
                var tag = (CompoundTag) sections.get(i);
                if (tag.getInt("section_y").orElseThrow() != sy)
                    throw new AssertionError("S1 water section address mismatch");
                section = new LevelChunkSection(codec.parse(NbtOps.INSTANCE, tag.get("states")).getOrThrow(), section.getBiomes());
            }
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                var state = section.getBlockState(x, y, z);
                if (!state.is(Blocks.AIR) || !state.getFluidState().isEmpty())
                    throw new AssertionError("Exported S1 water was fabricated in native storage");
                reads++;
            }
            section.recalcBlockCounts();
            if (!section.hasOnlyAir() || section.hasFluid()) throw new AssertionError("S1 dry layer counters disagree");
            if (!reopen) {
                var tag = new CompoundTag(); tag.putInt("section_y", sy);
                tag.put("states", codec.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow());
                sections.add(tag);
            }
        }
        if (!reopen) {
            saved.putString("plan", plan.fingerprint()); saved.putString("executor", SparseFinalWaterNativeLayer.EXECUTOR);
            saved.put("sections", sections);
            try (var out = new java.io.DataOutputStream(Files.newOutputStream(path, java.nio.file.StandardOpenOption.CREATE_NEW))) {
                NbtIo.write(saved, out);
            }
        }
        GeoLab.LOGGER.info("V5_S1_WATER_NATIVE_OK reopen={} sections=3 block_reads={} cubes=0 dry_plan={} finite_receipt_status={} finite_receipt_export_m3={} finite_receipt_storage_m3={} replayed_receipt_rejected={} replayed_receipt_reason={} detached_layer_only=true positive_water_fixture=false actual_world=false client=false",
                reopen, reads, plan.fingerprint(), suppliedWater.status(), suppliedWater.ledger().finalExportCubicMetres(),
                suppliedWater.ledger().continuousTriangleStorageCubicMetres(), rejectedPlan.reason(), replayedWater.reason());
    }
}
