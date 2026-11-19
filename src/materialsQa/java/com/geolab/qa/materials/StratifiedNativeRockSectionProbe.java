package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.natural.SparseRockModel;
import com.geolab.worldgen.natural.StratifiedNativeRockSection;
import com.geolab.worldgen.natural.StratifiedNativeSectionCompiler;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.util.ArrayList;
import java.util.TreeMap;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Actual detached palettes and binary NBT; no chunk, light, world or renderer. */
final class StratifiedNativeRockSectionProbe {
    private static int checks;

    static void verify(PalettedContainerFactory factory) throws Exception {
        if (!Boolean.getBoolean("geolab.materialsSectionVerification"))
            throw new IllegalStateException("Rock section probe requires the isolated materials launch");
        checks = 0;
        var rocks = ScientificRockType.values();
        check(rocks.length == 16, "Fixture must exercise all sixteen Batch-1 registered rocks");
        var catalog = new TreeMap<String, SparseRockModel.Profile>();
        var columns = new ArrayList<StratifiedNativeSectionCompiler.ColumnInput>();
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            String node = "rock-" + x + "-" + z;
            var segments = new ArrayList<SparseRockModel.Segment>();
            for (int s = 0; s < 15; s++)
                segments.add(new SparseRockModel.Segment(s <= 7 ? -16 + s * 2 : -14 + s * 2,
                        s < 7 ? -14 + s * 2 : -12 + s * 2,
                        material(rocks[Math.floorMod(s + x + z, rocks.length)], (x + z) % 3)));
            var profile = new SparseRockModel.Profile(node, segments);
            catalog.put(node, profile);
            columns.add(new StratifiedNativeSectionCompiler.ColumnInput(x - 16, z - 32, node, -16, 16, profile));
        }
        var binding = StratifiedNativeSectionCompiler.Binding.of("rock-qa-execution", "rock-qa-model", "rock-qa-provenance");
        var nativeSections = new ArrayList<LevelChunkSection>();
        for (int sectionY : new int[]{-1, 0}) {
            var source = StratifiedNativeSectionCompiler.compile(binding, catalog, columns, -1, sectionY, -2);
            var dedicated = StratifiedNativeRockSection.realize(source,
                    StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory);
            var legacy = StratifiedNativeRockSection.realize(source,
                    StratifiedNativeRockSection.Palette.LEGACY_PROXY, factory);
            check(!dedicated.statePlan().fingerprint().equals(legacy.statePlan().fingerprint()),
                    "Dedicated and proxy mappings must retain distinct state identities");
            check(dedicated.statePlan().sourceFingerprint().equals(source.fingerprint()), "Source binding lost");
            var expectedStates = new java.util.HashSet<BlockState>();
            for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) for (int y = 0; y < 16; y++) {
                int worldY = sectionY * 16 + y;
                int segment = worldY < -2 ? (worldY + 16) / 2 : worldY < 2 ? 7 : (worldY + 14) / 2;
                var type = rocks[(segment + x + z) % rocks.length];
                var expected = GeoLabRockBlocks.block(type).defaultBlockState();
                var axis = axis((x + z) % 3);
                if (type.oriented()) expected = expected.setValue(RotatedPillarBlock.AXIS, axis);
                expectedStates.add(expected);
                check(dedicated.section().getBlockState(x, y, z) == expected,
                        "Native voxel disagrees with independent rock/axis oracle");
            }
            check(expectedStates.size() == 24, "Sixteen rocks and all four oriented rocks on all three axes must appear");
            verifyCounts(dedicated.section());
            verifyBinaryNbt(dedicated.section(), factory);
            verifyBinaryNbt(legacy.section(), factory);
            var repeat = StratifiedNativeRockSection.realize(source,
                    StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory);
            check(repeat.section() != dedicated.section(), "Native results must have independent ownership");
            dedicated.section().setBlockState(0, 0, 0, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState());
            check(!repeat.section().getBlockState(0, 0, 0).isEmpty(), "Native result mutation leaked into another realization");
            nativeSections.add(repeat.section());
        }
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            check(nativeSections.get(0).getBlockState(x, 15, z) == nativeSections.get(1).getBlockState(x, 0, z),
                    "Fixture spans the same rock and axis across Y=0");
        }
        // Partial substrate cannot authorize air in a region whose cover/water is unresolved.
        var partial = new ArrayList<StratifiedNativeSectionCompiler.ColumnInput>();
        for (var column : columns) partial.add(new StratifiedNativeSectionCompiler.ColumnInput(
                column.x(), column.z(), column.nodeId(), -16, 8, column.profile()));
        var partialSection = StratifiedNativeSectionCompiler.compile(binding, catalog, partial, -1, 0, -2);
        refuse(() -> StratifiedNativeRockSection.realize(partialSection,
                StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory));
        var valid = StratifiedNativeSectionCompiler.compile(binding, catalog, columns, -1, -1, -2);
        var duplicate = new ArrayList<>(valid.columns());
        duplicate.set(1, duplicate.getFirst());
        refuse(() -> StratifiedNativeRockSection.realize(new StratifiedNativeSectionCompiler.Section(
                -1, -1, -2, -16, 0, duplicate, binding, valid.fingerprint()),
                StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory));
        refuse(() -> StratifiedNativeRockSection.realize(new StratifiedNativeSectionCompiler.Section(
                -1, 0, -2, -16, 0, valid.columns(), binding, valid.fingerprint()),
                StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory));
        refuse(() -> StratifiedNativeRockSection.realize(new StratifiedNativeSectionCompiler.Section(
                Integer.MAX_VALUE, -1, -2, -16, 0, valid.columns(), binding, valid.fingerprint()),
                StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory));
        verifyCancellation(valid, factory);
        GeoLab.LOGGER.info("STRATIFIED_NATIVE_ROCK_SECTION_OK checks={} sections=2 rocks=16 states=24 negative_coordinates=true binary_nbt=true detached_ownership=true cancellation=true production=false light=false full=false save_reopen=false client_rendered=false", checks);
    }

    private static GeologicalMaterial material(ScientificRockType type, int normalAxis) {
        return new GeologicalMaterial("stratified-qa/" + type.path(), type.lithology(), "qa-not-calibration",
                new GeologicalMaterial.Properties(2700, .02, 1e-9, .7, .1, "qa"),
                new GeologicalMaterial.Structure(normalAxis == 0 ? 1 : 0, normalAxis == 1 ? 1 : 0,
                        normalAxis == 2 ? 1 : 0, type.oriented(), 0, "qa"), "unmodified");
    }

    private static Direction.Axis axis(int value) {
        return switch (value) { case 0 -> Direction.Axis.X; case 1 -> Direction.Axis.Y; default -> Direction.Axis.Z; };
    }

    private static void verifyCounts(LevelChunkSection section) {
        check(!section.hasOnlyAir() && !section.hasFluid() && !section.isRandomlyTicking(),
                "Section counters disagree with dry non-ticking rock occupancy");
        var before = new ArrayList<BlockState>();
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            before.add(section.getBlockState(x, y, z));
        section.recalcBlockCounts();
        check(!section.hasOnlyAir() && !section.hasFluid() && !section.isRandomlyTicking(),
                "Recalculation changed native section occupancy semantics");
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            check(before.get(y * 256 + z * 16 + x) == section.getBlockState(x, y, z), "Recount mutated palette");
    }

    private static void verifyBinaryNbt(LevelChunkSection section, PalettedContainerFactory factory) throws Exception {
        var codec = factory.blockStatesContainerCodec();
        CompoundTag tag = (CompoundTag) codec.encodeStart(NbtOps.INSTANCE, section.getStates()).getOrThrow();
        var bytes = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(bytes));
        var read = NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
        var restored = new LevelChunkSection(codec.parse(NbtOps.INSTANCE, read).getOrThrow(), section.getBiomes());
        check(!restored.hasOnlyAir() && !restored.hasFluid() && !restored.isRandomlyTicking(), "NBT restore lost counts");
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            check(section.getBlockState(x, y, z) == restored.getBlockState(x, y, z), "Binary NBT changed actual rock state");
    }

    private static void refuse(Runnable work) {
        try { work.run(); }
        catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError("Unsupported native section was admitted");
    }

    private static void verifyCancellation(StratifiedNativeSectionCompiler.Section source,
                                           PalettedContainerFactory factory) {
        String fingerprint = source.fingerprint();
        for (int allowance : new int[]{1, 32, 300, 600, 800, 1000}) {
            var checkpoints = new AtomicInteger();
            boolean cancelled = false;
            try {
                PlanningCancellation.run(() -> checkpoints.incrementAndGet() > allowance,
                        () -> StratifiedNativeRockSection.realize(source,
                                StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory));
            } catch (PlanningCancellation.Cancelled expected) {
                cancelled = true;
            }
            check(cancelled, "Bounded cancellation must not return a partial native result");
            check(source.fingerprint().equals(fingerprint), "Cancellation mutated the immutable source");
            check(!PlanningCancellation.capture().getAsBoolean(), "Cancellation scope leaked into later work");
        }
        var after = StratifiedNativeRockSection.realize(source,
                StratifiedNativeRockSection.Palette.DEDICATED_ROCKS, factory);
        verifyCounts(after.section());
    }

    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
