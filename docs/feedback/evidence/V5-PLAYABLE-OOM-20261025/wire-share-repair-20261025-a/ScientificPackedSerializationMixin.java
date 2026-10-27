package com.geolab.mixin;

import com.geolab.worldgen.ScientificPackedStorage;
import net.minecraft.core.IdMap;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Preserve native packet order, palette encoding and enclosing container lock. */
@Mixin(PalettedContainer.Data.class)
abstract class ScientificPackedSerializationMixin<T> {
    @Shadow @Final private BitStorage storage;
    @Shadow @Final private Palette<T> palette;

    @Inject(method = "getSerializedSize", at = @At("HEAD"), cancellable = true)
    private void geolab$sharedSize(IdMap<T> globalMap, CallbackInfoReturnable<Integer> cir) {
        if (ScientificPackedStorage.isManaged(storage))
            cir.setReturnValue(1 + palette.getSerializedSize(globalMap)
                    + ScientificPackedStorage.serializedPayloadBytes(storage));
    }

    @Inject(method = "write", at = @At("HEAD"), cancellable = true)
    private void geolab$sharedWrite(FriendlyByteBuf buffer, IdMap<T> globalMap, CallbackInfo ci) {
        if (!ScientificPackedStorage.isManaged(storage)) return;
        buffer.writeByte(storage.getBits());
        palette.write(buffer, globalMap);
        ScientificPackedStorage.writePayload(storage, buffer);
        ci.cancel();
    }
}
