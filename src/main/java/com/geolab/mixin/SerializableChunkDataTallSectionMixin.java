package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldSectionNbt;
import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.llamalad7.mixinextras.sugar.Share;
import com.llamalad7.mixinextras.sugar.ref.LocalRef;
import com.mojang.serialization.Codec;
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
    // Two slots live only for this write. Never retain a chunk or alias mutable section tags.
    @WrapOperation(method = "write", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/nbt/CompoundTag;store(Ljava/lang/String;Lcom/mojang/serialization/Codec;Ljava/lang/Object;)V"),
            require = 2, expect = 2, allow = 2)
    private void geolab$storeSectionPalette(CompoundTag section, String key, Codec<?> codec, Object value,
            Operation<Void> original,
            @Share("lastBlockPalette") LocalRef<ScientificUniformPaletteAccess<?>> blockPalette,
            @Share("lastBiomePalette") LocalRef<ScientificUniformPaletteAccess<?>> biomePalette,
            @Share("lastBlockEncoding") LocalRef<CompoundTag> blockEncoding,
            @Share("lastBiomeEncoding") LocalRef<CompoundTag> biomeEncoding) {
        var snapshot = (SerializableChunkData) (Object) this;
        if (snapshot.minSectionY() != TallWorldSpec.MIN_Y / 16
                || snapshot.sectionData().size() < TallWorldSpec.HEIGHT / 16
                || !(value instanceof ScientificUniformPaletteAccess<?> current)
                || !("block_states".equals(key) || "biomes".equals(key))) {
            original.call(section, key, codec, value);
            return;
        }
        boolean blocks = "block_states".equals(key);
        var previous = blocks ? blockPalette : biomePalette;
        var encoded = blocks ? blockEncoding : biomeEncoding;
        if (encoded.get() != null && current.geolab$sameSnapshotContents(previous.get())) {
            section.put(key, encoded.get().copy());
            return;
        }
        original.call(section, key, codec, value);
        previous.set(current);
        encoded.set(section.getCompound(key).orElse(null));
    }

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
