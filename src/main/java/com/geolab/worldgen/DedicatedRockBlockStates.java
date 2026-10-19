package com.geolab.worldgen;

import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.geology.ScientificRockType;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

/** Explicit materials-v3 visual adapter. Does not change geology, particle stock or physical properties. */
public final class DedicatedRockBlockStates {
    private DedicatedRockBlockStates() {}

    public static boolean enabled(String profile) {
        return profile != null && profile.startsWith(ScientificGenerationOptions.PROFILE_PREFIX)
                && ScientificGenerationOptions.fromProfile(profile).usesDedicatedRocks();
    }

    public static BlockState state(GeologicalMaterial material, boolean dedicated) {
        return dedicated ? state(material) : NativeRockBlockStates.state(material);
    }

    public static BlockState state(GeologicalMaterial material) {
        var type = ScientificRockType.forLithology(material.lithology());
        if (type.isEmpty()) return NativeRockBlockStates.state(material);
        var rock = type.orElseThrow();
        var state = GeoLabRockBlocks.block(rock).defaultBlockState();
        return rock.oriented() ? state.setValue(RotatedPillarBlock.AXIS, NativeRockBlockStates.axis(material)) : state;
    }

    public static BlockState depositState(com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositLayer layer,
            boolean dedicated) {
        var legacy = AlpineSurfaceFeature.nativeDepositState(layer.material());
        var rock = dedicated ? com.geolab.worldgen.geology.IntactClastIdentity.resolve(layer) : java.util.Optional.<GeologicalMaterial>empty();
        return rock.filter(value -> ScientificRockType.forLithology(value.lithology()).isPresent())
                .map(DedicatedRockBlockStates::state).orElse(legacy);
    }
}
