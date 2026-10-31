package com.geolab.mixin;

import com.geolab.worldgen.ScientificPackedStorage;
import java.util.Objects;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Sodium's native-storage cast does not apply to our copy-on-write wrapper. */
@Mixin(value = PalettedContainer.class, priority = 900)
abstract class ScientificSodiumPackedStorageMixin<T> {
    @Shadow private volatile PalettedContainer.Data<T> data;
    @Shadow @Final private Strategy<T> strategy;

    // Lower priority sees Sodium's merged method; absence of Sodium is supported.
    @Inject(method = "sodium$unpack([Ljava/lang/Object;)V", at = @At("HEAD"),
            remap = false, require = 0, cancellable = true)
    private void geolab$unpackSharedStorage(T[] values, CallbackInfo callback) {
        var current = data;
        if (current == null || !ScientificPackedStorage.isManaged(current.storage())) return;
        if (values.length != strategy.entryCount()) throw new IllegalArgumentException("Array is wrong size");
        var storage = current.storage();
        var palette = current.palette();
        for (int i = 0; i < values.length; i++)
            values[i] = Objects.requireNonNull(palette.valueFor(storage.get(i)),
                    "Palette does not contain entry for value in storage");
        callback.cancel();
    }
}
