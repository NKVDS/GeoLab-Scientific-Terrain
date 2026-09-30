package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldSectionNbt;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve the signed-int section address and light halo in the 8192 recipe. */
@Mixin(SerializableChunkData.class)
abstract class SerializableChunkDataTallSectionMixin {
    // Pinned 26.2 parse: local 30 is the int y immediately following the
    // getByteOr("Y", 0) call. The local's semantic name is captured separately
    // so source drift fails the mixin instead of silently addressing a wrong Y.
    @ModifyVariable(method = "parse", at = @At(value = "STORE"), index = 30)
    private static int geolab$readSectionY(int vanillaY, LevelHeightAccessor height,
                                            @Local(name = "sectionTag") CompoundTag sectionTag) {
        return TallWorldSectionNbt.readY(height, sectionTag, vanillaY);
    }

    @Inject(method = "write", at = @At("RETURN"))
    private void geolab$writeSectionY(CallbackInfoReturnable<CompoundTag> cir) {
        TallWorldSectionNbt.widen((SerializableChunkData) (Object) this, cir.getReturnValue());
    }
}
