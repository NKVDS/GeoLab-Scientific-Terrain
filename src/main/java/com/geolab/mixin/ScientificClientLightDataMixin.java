package com.geolab.mixin;

import com.geolab.client.model.ScientificClientLightData;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.world.level.chunk.DataLayer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

/** Preserve native masks, payload cloning, queuing and rebuild scheduling. */
@Mixin(ClientPacketListener.class)
abstract class ScientificClientLightDataMixin {
    @Shadow private ClientLevel level;

    @WrapOperation(method = "readSectionList(IILnet/minecraft/world/level/lighting/LevelLightEngine;Lnet/minecraft/world/level/LightLayer;Ljava/util/BitSet;Ljava/util/BitSet;Ljava/util/Iterator;Z)V",
            at = @At(value = "NEW", target = "([B)Lnet/minecraft/world/level/chunk/DataLayer;"),
            require = 1, expect = 1, allow = 1)
    private DataLayer geolab$compactDecodedFullLight(byte[] nativeClone, Operation<DataLayer> original) {
        if (ScientificClientLightData.compactFullBrightness(nativeClone,
                ScientificBlockLightPipeline.scientific(level))) {
            return new DataLayer(15);
        }
        return original.call(nativeClone);
    }
}
