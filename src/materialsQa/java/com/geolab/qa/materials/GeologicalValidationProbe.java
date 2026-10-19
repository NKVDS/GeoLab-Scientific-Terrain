package com.geolab.qa.materials;

import com.geolab.worldgen.AlpineSurfaceFeature;
import com.geolab.worldgen.geology.GeologicalHistory;
import com.geolab.worldgen.geology.GeologicalField;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import java.util.List;
import java.util.OptionalInt;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.chunk.*;

/** The product validator reads actual palette states, not a remembered native-fill marker. */
public final class GeologicalValidationProbe {
    public static void verify(PalettedContainerFactory factory) throws Exception {
        var chunk = new ProtoChunk(new ChunkPos(0, 0), UpgradeData.EMPTY, LevelHeightAccessor.create(-16, 32), factory, null);
        for (int y = -16; y <= 0; y++) chunk.setBlockState(new BlockPos(0, y, 0), Blocks.GRANITE.defaultBlockState(), 2);
        var level = (WorldGenLevel) java.lang.reflect.Proxy.newProxyInstance(WorldGenLevel.class.getClassLoader(),
                new Class<?>[]{WorldGenLevel.class}, (proxy, method, args) -> switch (method.getName()) {
                    case "getMinY" -> -16;
                    case "getBlockState" -> chunk.getBlockState((BlockPos) args[0]);
                    case "getChunk" -> chunk;
                    default -> throw new AssertionError("Unexpected validation access: " + method.getName());
                });
        var granite = new GeologicalField(73, GeologicalField.Mode.MINIMAL_CROSS_SECTION)
                .history(2048, 2048).intrusions().getFirst().rock();
        var column = new NativeMetreColumnSource.Column(0, 0, OptionalInt.empty(), "plan", "approval", 0, List.of(), 0,
                List.of(new GeologicalHistory.RockInterval(-16, 0, granite)));
        var validate = AlpineSurfaceFeature.class.getDeclaredMethod("validateNativeGeology", WorldGenLevel.class,
                int.class, int.class, NativeMetreColumnSource.Column.class);
        validate.setAccessible(true);
        if (!(boolean) validate.invoke(null, level, 0, 0, column)) throw new AssertionError("Exact native geology not recognized");
        chunk.setBlockState(new BlockPos(0, -10, 0), Blocks.STONE.defaultBlockState(), 2);
        if ((boolean) validate.invoke(null, level, 0, 0, column)) throw new AssertionError("Placeholder requires actual realization");
        chunk.setBlockState(new BlockPos(0, -10, 0), Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
        try { validate.invoke(null, level, 0, 0, column); throw new AssertionError("Unrelated edit was approved for overwrite"); }
        catch (java.lang.reflect.InvocationTargetException failure) {
            if (!(failure.getCause() instanceof IllegalStateException)) throw failure;
        }
        var dedicatedValidate = AlpineSurfaceFeature.class.getDeclaredMethod("validateNativeGeology", WorldGenLevel.class,
                int.class, int.class, NativeMetreColumnSource.Column.class, boolean.class);
        dedicatedValidate.setAccessible(true);
        int dedicatedChecks = 0;
        for (var rock : com.geolab.worldgen.geology.ScientificRockType.values()) {
            var material = new com.geolab.worldgen.geology.GeologicalMaterial("qa/" + rock.path(), rock.lithology(), "QA fixture",
                    granite.properties(), new com.geolab.worldgen.geology.GeologicalMaterial.Structure(0, 1, 0, rock.oriented(), 0, "QA normal"), "unchanged");
            var dedicatedColumn = new NativeMetreColumnSource.Column(0, 0, OptionalInt.empty(), "plan", "approval", 0, List.of(), 0,
                    List.of(new GeologicalHistory.RockInterval(-16, 0, material)));
            var expected = com.geolab.worldgen.DedicatedRockBlockStates.state(material);
            for (int y = -16; y <= 0; y++) chunk.setBlockState(new BlockPos(0, y, 0), expected, 2);
            if (!(boolean) dedicatedValidate.invoke(null, level, 0, 0, dedicatedColumn, true))
                throw new AssertionError("Dedicated geological interval not recognized");
            var oldProxy = com.geolab.worldgen.NativeRockBlockStates.state(material);
            if (!oldProxy.is(Blocks.STONE)) {
                chunk.setBlockState(new BlockPos(0, -10, 0), oldProxy, 2);
                try { dedicatedValidate.invoke(null, level, 0, 0, dedicatedColumn, true); throw new AssertionError("Wrong v2 palette authorized overwrite"); }
                catch (java.lang.reflect.InvocationTargetException failure) { if (!(failure.getCause() instanceof IllegalStateException)) throw failure; }
                dedicatedChecks++;
            }
            chunk.setBlockState(new BlockPos(0, -10, 0), Blocks.STONE.defaultBlockState(), 2);
            if ((boolean) dedicatedValidate.invoke(null, level, 0, 0, dedicatedColumn, true))
                throw new AssertionError("Dedicated placeholder requires realization");
            chunk.setBlockState(new BlockPos(0, -10, 0), Blocks.DIAMOND_BLOCK.defaultBlockState(), 2);
            try { dedicatedValidate.invoke(null, level, 0, 0, dedicatedColumn, true); throw new AssertionError("Dedicated unrelated edit approved"); }
            catch (java.lang.reflect.InvocationTargetException failure) { if (!(failure.getCause() instanceof IllegalStateException)) throw failure; }
            dedicatedChecks += 3;
            for (var section : chunk.getSections()) {
                section.acquire();
                try {
                    @SuppressWarnings("unchecked")
                    var palette = (com.geolab.worldgen.ScientificUniformPaletteAccess<net.minecraft.world.level.block.state.BlockState>)(Object)section.getStates();
                    palette.geolab$fillUniformUnchecked(expected);
                    section.recalcBlockCounts();
                } finally { section.release(); }
            }
            if (!(boolean) dedicatedValidate.invoke(null, level, 0, 0, dedicatedColumn, true))
                throw new AssertionError("Actual zero-bit interval not recognized");
            chunk.setBlockState(new BlockPos(0,-10,0), Blocks.DIAMOND_BLOCK.defaultBlockState(),2);
            try { dedicatedValidate.invoke(null, level, 0, 0, dedicatedColumn, true); throw new AssertionError("Edit after uniform fill missed"); }
            catch (java.lang.reflect.InvocationTargetException failure) { if (!(failure.getCause() instanceof IllegalStateException)) throw failure; }
            dedicatedChecks += 2;
        }
        com.geolab.GeoLab.LOGGER.info("GEOLOGICAL_VALIDATION_PROBE_OK checks={} actual_palette=true actual_world=false materials_v3=true unrelated_edits_rejected=true", 3 + dedicatedChecks);
    }
}
