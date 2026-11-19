package com.geolab;

import com.geolab.worldgen.geology.ScientificDepositType;
import com.geolab.worldgen.geology.ScientificRockType;
import java.util.EnumMap;
import java.util.Objects;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.ColorRGBA;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ColoredFallingBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * Registry of GeoLab Batch-1 proprietary consolidated rocks ({@link ScientificRockType}) and
 * provenance-separated unconsolidated deposits ({@link ScientificDepositType}).
 * Registering these assets does not alter any saved v2 world palette.
 */
public final class GeoLabRockBlocks {
    private static final EnumMap<ScientificRockType, Block> ROCK_BLOCKS = new EnumMap<>(ScientificRockType.class);
    private static final EnumMap<ScientificDepositType, Block> DEPOSIT_BLOCKS = new EnumMap<>(ScientificDepositType.class);

    private GeoLabRockBlocks() {}

    public static void register(RegisterEvent event) {
        if (event.getRegistryKey().equals(Registries.BLOCK)) {
            event.register(Registries.BLOCK, helper -> {
                for (var rock : ScientificRockType.values()) {
                    var id = Identifier.fromNamespaceAndPath(GeoLab.MODID, rock.path());
                    var properties = BlockBehaviour.Properties.of()
                            .setId(ResourceKey.create(Registries.BLOCK, id))
                            .mapColor(rockMapColor(rock.mapTone()))
                            .strength(rock.destroyTime(), rock.explosionResistance())
                            .sound(rockSound(rock.acousticProfile()))
                            .requiresCorrectToolForDrops();
                    Block block = rock.oriented() ? new RotatedPillarBlock(properties) : new Block(properties);
                    helper.register(id, block);
                    ROCK_BLOCKS.put(rock, block);
                }
                for (var deposit : ScientificDepositType.values()) {
                    var id = Identifier.fromNamespaceAndPath(GeoLab.MODID, deposit.path());
                    var properties = BlockBehaviour.Properties.of()
                            .setId(ResourceKey.create(Registries.BLOCK, id))
                            .mapColor(depositMapColor(deposit.mapTone()))
                            .strength(deposit.destroyTime(), deposit.explosionResistance())
                            .speedFactor(deposit.speedFactor())
                            .sound(depositSound(deposit.acousticProfile()));
                    Block block = deposit.gravityFalling()
                            ? new ColoredFallingBlock(new ColorRGBA(deposit.dustColorRgba()), properties)
                            : new Block(properties);
                    helper.register(id, block);
                    DEPOSIT_BLOCKS.put(deposit, block);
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
                for (var deposit : ScientificDepositType.values()) {
                    var id = Identifier.fromNamespaceAndPath(GeoLab.MODID, deposit.path());
                    helper.register(id, new BlockItem(depositBlock(deposit), new Item.Properties()
                            .setId(ResourceKey.create(Registries.ITEM, id)).useBlockDescriptionPrefix()));
                }
            });
        }
    }

    public static Block block(ScientificRockType rock) {
        var block = ROCK_BLOCKS.get(Objects.requireNonNull(rock));
        if (block == null) throw new IllegalStateException("Scientific rock registry not ready: " + rock.blockId());
        return block;
    }

    public static Block depositBlock(ScientificDepositType deposit) {
        var block = DEPOSIT_BLOCKS.get(Objects.requireNonNull(deposit));
        if (block == null) throw new IllegalStateException("Scientific deposit registry not ready: " + deposit.blockId());
        return block;
    }

    private static SoundType rockSound(ScientificRockType.AcousticProfile profile) {
        return switch (profile) {
            case STONE -> SoundType.STONE;
            case DEEPSLATE -> SoundType.DEEPSLATE;
            case CALCITE -> SoundType.CALCITE;
            case BASALT -> SoundType.BASALT;
            case TUFF -> SoundType.TUFF;
        };
    }

    private static MapColor rockMapColor(ScientificRockType.MapTone tone) {
        return switch (tone) {
            case NEUTRAL_STONE -> MapColor.STONE;
            case SAND_BUFF -> MapColor.SAND;
            case CLAY_SLATE -> MapColor.CLAY;
            case PALE_CARBONATE -> MapColor.TERRACOTTA_WHITE;
            case QUARTZ_LIGHT -> MapColor.QUARTZ;
            case WARM_GRANITE -> MapColor.DIRT;
            case DARK_MAFIC -> MapColor.DEEPSLATE;
            case CHARCOAL_BASALT -> MapColor.COLOR_BLACK;
            case ASH_TUFF -> MapColor.TERRACOTTA_LIGHT_GRAY;
        };
    }

    private static SoundType depositSound(ScientificDepositType.AcousticProfile profile) {
        return switch (profile) {
            case GRAVEL -> SoundType.GRAVEL;
            case PACKED_MUD -> SoundType.PACKED_MUD;
            case MUD -> SoundType.MUD;
        };
    }

    private static MapColor depositMapColor(ScientificDepositType.MapTone tone) {
        return switch (tone) {
            case EARTHY_REGOLITH -> MapColor.DIRT;
            case ANGULAR_SCREE -> MapColor.STONE;
            case TILL_DIAMICTON -> MapColor.CLAY;
            case RIVER_GRAVEL -> MapColor.SAND;
            case DAMP_SILT -> MapColor.COLOR_BROWN;
        };
    }
}
