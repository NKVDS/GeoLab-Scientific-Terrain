package com.geolab.mixin;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Iterator;
import java.util.NoSuchElementException;
import net.minecraft.client.RotatingSectionStorage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Pinned 26.2 RotatingSectionStorage.iterator().hasNext uses length - 1,
 * omitting the last render value. Keep its next()/order but cover all values
 * for our exact scientific section span. Ordinary worlds stay native.
 */
@Mixin(RotatingSectionStorage.class)
abstract class ScientificClientSectionIteratorMixin<T extends RotatingSectionStorage.Value> {
    @Inject(method = "iterator", at = @At("RETURN"), cancellable = true)
    private void geolab$completeScientificIterator(CallbackInfoReturnable<Iterator<T>> callback) {
        RotatingSectionStorage<?> storage = (RotatingSectionStorage<?>) (Object) this;
        if (storage.minY() != (TallWorldSpec.MIN_Y >> 4)
                || storage.maxY() != (TallWorldSpec.MAX_BLOCK_Y >> 4)) return;
        Iterator<T> original = callback.getReturnValue();
        int size = storage.size();
        callback.setReturnValue(new Iterator<>() {
            private int remaining = size;
            @Override public boolean hasNext() { return remaining > 0; }
            @Override public T next() {
                if (!hasNext()) throw new NoSuchElementException();
                T value = original.next();
                remaining--;
                return value;
            }
        });
    }
}
