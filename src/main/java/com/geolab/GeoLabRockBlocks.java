package com.geolab;

import com.geolab.worldgen.geology.ScientificRockType;
import java.util.EnumMap;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.RegisterEvent;

/** Registry-only rock assets; registering these does not change any saved v2 palette. */
public final class GeoLabRockBlocks {
    private static final EnumMap<ScientificRockType, Block> BLOCKS = new EnumMap<>(ScientificRockType.class);
    private GeoLabRockBlocks() {}

    public static void register(RegisterEvent event) {
        // https://docs.neoforged.net/docs/blocks/#basic-blocks (26.2 signatures checked locally).
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            event.register(Registries.BLOCK, helper -> {
                for (var rock : ScientificRockType.values()) {
                    var id = Identifier.fromNamespaceAndPath(GeoLab.MODID, rock.path());
                    // Gameplay values are stone-like; geological physics remain in GeologicalMaterial.
                    var properties = BlockBehaviour.Properties.of().setId(ResourceKey.create(Registries.BLOCK, id))
                            .mapColor(MapColor.STONE).strength(1.5F, 6.0F).sound(SoundType.STONE)
                            .requiresCorrectToolForDrops();
                    Block block = rock.oriented() ? new RotatedPillarBlock(properties) : new Block(properties);
                    helper.register(id, block);
                    BLOCKS.put(rock, block);
                }
            });
        }
        if (event.getRegistryKey().equals(Registries.ITEM)) {
            event.register(Registries.ITEM, helper -> {
                for (var rock : ScientificRockType.values()) {
                    var id = Identifier.fromNamespaceAndPath(GeoLab.MODID, rock.path());
                    helper.register(id, new BlockItem(block(rock), new Item.Properties()
                            .setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
                }
            });
        }
    }

    public static Block block(ScientificRockType rock) {
        var block = BLOCKS.get(java.util.Objects.requireNonNull(rock));
        if (block == null) throw new IllegalStateException("Scientific rock registry not ready: " + rock.blockId());
        return block;
    }
}
