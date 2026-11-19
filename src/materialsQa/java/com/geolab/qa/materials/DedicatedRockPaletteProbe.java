package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.geology.ScientificRockType;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import javax.imageio.ImageIO;
import net.minecraft.core.Direction;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/** Actual registered states/resources and section codec, not world generation or client rendering. */
final class DedicatedRockPaletteProbe {
    private static int checks;
    private static void check(boolean result, String why) {
        checks++;
        if (!result) throw new AssertionError(why);
    }

    static void verify(PalettedContainerFactory factory, RegistryAccess registries) throws Exception {
        var states = new ArrayList<BlockState>();
        var noise = Class.forName("com.geolab.worldgen.ScientificNativeChunkFill");
        var noiseMaterial = Class.forName("com.geolab.worldgen.ScientificNativeChunkFill$NoiseMaterial");
        var mapNoise = noise.getDeclaredMethod("rockMaterial", GeologicalMaterial.class, boolean.class);
        var noiseState = noise.getDeclaredMethod("noiseState", noiseMaterial);
        mapNoise.setAccessible(true); noiseState.setAccessible(true);
        for (var rock : ScientificRockType.values()) {
            var id = Identifier.fromNamespaceAndPath("geolab", rock.path());
            var block = GeoLabRockBlocks.block(rock);
            check(id.equals(BuiltInRegistries.BLOCK.getKey(block)), "Unregistered block " + id);
            check(BuiltInRegistries.ITEM.getValue(id) instanceof BlockItem item && item.getBlock() == block,
                    "Missing corresponding block item " + id);
            check(block.getDescriptionId().equals("block.geolab." + rock.path()), "Wrong description " + id);
            check(block.getLootTable().orElseThrow().identifier().equals(
                    Identifier.fromNamespaceAndPath("geolab", "blocks/" + rock.path())), "Wrong effective loot table " + id);
            for (var axis : Direction.Axis.values()) {
                var material = material(rock.lithology(), axis);
                var state = DedicatedRockBlockStates.state(material);
                check(noiseState.invoke(null, mapNoise.invoke(null, material, true)).equals(state), "NOISE/FEATURES palette mismatch");
                check(noiseState.invoke(null, mapNoise.invoke(null, material, false)).equals(NativeRockBlockStates.state(material)),
                        "Legacy NOISE/FEATURES palette mismatch");
                check(state.is(block) && !state.is(Blocks.SANDSTONE), "Desert proxy leaked into dedicated palette");
                check(state.getFluidState().isEmpty() && !state.isRandomlyTicking(), "Unexpected rock ticking/fluid");
                if (rock.oriented()) {
                    check(state.getValue(RotatedPillarBlock.AXIS) == axis, "Foliation orientation lost");
                    states.add(state);
                } else if (axis == Direction.Axis.Y) states.add(state);
                if (rock == ScientificRockType.QUARTZITE || rock == ScientificRockType.SANDSTONE)
                    check(NativeRockBlockStates.state(material).is(Blocks.SANDSTONE), "Legacy v2 mapping changed");
            }
            var blockState = json("assets/geolab/blockstates/" + rock.path() + ".json");
            check(blockState.getAsJsonObject("variants").size() == (rock.oriented() ? 3 : 1), "Missing variants");
            var item = json("assets/geolab/items/" + rock.path() + ".json").getAsJsonObject("model");
            check(item.get("model").getAsString().equals("geolab:block/" + rock.path()), "Broken item model link");
            var model = json("assets/geolab/models/block/" + rock.path() + ".json");
            check(model.get("parent").getAsString().equals("minecraft:block/" + (rock.oriented() ? "cube_column" : "cube_all")),
                    "Wrong block geometry");
            for (var entry : model.getAsJsonObject("textures").entrySet()) {
                var reference = entry.getValue().getAsString();
                check(reference.startsWith("geolab:block/"), "Foreign texture reference");
                try (var stream = resource("assets/geolab/textures/" + reference.substring("geolab:".length()) + ".png")) {
                    var image = ImageIO.read(stream);
                    check(image != null && image.getWidth() == 16 && image.getHeight() == 16, "Invalid pixel texture");
                    check(!image.getColorModel().hasAlpha(), "Opaque rock unexpectedly translucent");
                }
            }
            var loot = json("data/geolab/loot_table/blocks/" + rock.path() + ".json");
            check(net.minecraft.world.level.storage.loot.LootTable.DIRECT_CODEC.parse(
                    registries.createSerializationContext(JsonOps.INSTANCE), loot).result().isPresent(), "Engine loot codec rejected " + id);
            var drop = loot.getAsJsonArray("pools").get(0).getAsJsonObject().getAsJsonArray("entries").get(0).getAsJsonObject();
            check(drop.get("name").getAsString().equals(id.toString()), "Wrong self drop");
        }
        for (var lithology : GeologicalMaterial.Lithology.values()) {
            if (ScientificRockType.forLithology(lithology).isEmpty()) {
                var material = material(lithology, Direction.Axis.X);
                check(DedicatedRockBlockStates.state(material).equals(NativeRockBlockStates.state(material)), "Unsupported identity fabricated");
            }
        }
        int expectedRockCount = ScientificRockType.values().length;
        int expectedStateCount = 0;
        for (var r : ScientificRockType.values()) expectedStateCount += r.oriented() ? 3 : 1;
        check(expectedRockCount == 16 && expectedStateCount == 24, "Batch-1 sixteen rocks and twenty-four states expected");
        check(new HashSet<>(states).size() == expectedStateCount, "Sixteen rocks plus directional states expected");
        var section = new LevelChunkSection(factory);
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            section.setBlockState(x, y, z, states.get((y * 256 + z * 16 + x) % states.size()));
        var codec = factory.blockStatesContainerCodec();
        var encoded = codec.encodeStart(JsonOps.INSTANCE, section.getStates()).getOrThrow();
        var restored = new LevelChunkSection(codec.parse(JsonOps.INSTANCE, encoded).getOrThrow(), section.getBiomes());
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++)
            check(restored.getBlockState(x, y, z).equals(section.getBlockState(x, y, z)), "Dedicated codec changed state");
        for (var deposit : com.geolab.worldgen.geology.ScientificDepositType.values()) {
            var did = Identifier.fromNamespaceAndPath("geolab", deposit.path());
            var dblock = GeoLabRockBlocks.depositBlock(deposit);
            check(did.equals(BuiltInRegistries.BLOCK.getKey(dblock)), "Unregistered deposit block " + did);
            check((dblock instanceof net.minecraft.world.level.block.ColoredFallingBlock) == deposit.gravityFalling(),
                    "Deposit gravity physics mismatch " + did);
        }
        GeoLab.LOGGER.info("DEDICATED_ROCK_PALETTE_OK checks={} rocks=16 deposits=5 states=24 codec_restore=true resources=true materials_v3_mapper=true actual_world=false client_rendered=false", checks);
    }

    private static GeologicalMaterial material(GeologicalMaterial.Lithology lithology, Direction.Axis axis) {
        return new GeologicalMaterial("qa/" + lithology.name(), lithology, "QA identity fixture, not a new field",
                new GeologicalMaterial.Properties(2700, .02, 1e-9, .7, .1, "QA fixture, not a calibration"),
                new GeologicalMaterial.Structure(axis == Direction.Axis.X ? 1 : 0, axis == Direction.Axis.Y ? 1 : 0,
                        axis == Direction.Axis.Z ? 1 : 0, lithology == GeologicalMaterial.Lithology.SCHIST_PROXY
                        || lithology == GeologicalMaterial.Lithology.GNEISS_PROXY, 0, "QA unit normal"), "unchanged");
    }

    private static InputStream resource(String path) {
        var stream = DedicatedRockPaletteProbe.class.getClassLoader().getResourceAsStream(path);
        if (stream == null) throw new AssertionError("Missing product resource: " + path);
        return stream;
    }

    private static com.google.gson.JsonObject json(String path) throws Exception {
        try (var stream = resource(path)) {
            return JsonParser.parseString(new String(stream.readAllBytes(), StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }
}
