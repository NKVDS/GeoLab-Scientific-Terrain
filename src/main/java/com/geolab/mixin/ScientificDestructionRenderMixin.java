package com.geolab.mixin;

import com.geolab.client.ScientificDestructionPositions;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.extract.LevelExtractor;
import net.minecraft.core.BlockPos;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;

@Mixin(LevelExtractor.class)
abstract class ScientificDestructionRenderMixin {
    @Shadow private ClientLevel level;

    @WrapOperation(method = "extractVisibleBlockEntities(Lnet/minecraft/client/Camera;FLnet/minecraft/client/renderer/state/level/LevelRenderState;Lnet/minecraft/client/renderer/culling/Frustum;)V",
            at = @At(value = "INVOKE", target = "Lnet/minecraft/core/BlockPos;asLong()J"))
    private long geolab$fullBlockEntityOverlayPosition(BlockPos pos, Operation<Long> original) {
        return level instanceof ScientificDestructionPositions access ? access.geolab$destructionKey(pos) : original.call(pos);
    }

    @WrapOperation(method = "extractBlockDestroyAnimation", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/core/BlockPos;of(J)Lnet/minecraft/core/BlockPos;"))
    private BlockPos geolab$fullDestructionPosition(long key, Operation<BlockPos> original) {
        return level instanceof ScientificDestructionPositions access ? access.geolab$destructionPosition(key) : original.call(key);
    }
}
