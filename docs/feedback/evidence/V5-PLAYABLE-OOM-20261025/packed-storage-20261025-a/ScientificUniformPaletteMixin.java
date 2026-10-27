package com.geolab.mixin;

import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.geolab.worldgen.ScientificPackedStorage;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;

@Mixin(PalettedContainer.class)
abstract class ScientificUniformPaletteMixin<T> implements ScientificUniformPaletteAccess<T> {
    @Shadow private volatile PalettedContainer.Data<T> data;
    @Shadow @Final private Strategy<T> strategy;

    @Shadow
    private PalettedContainer.Data<T> createOrReuseData(PalettedContainer.Data<T> old, int bits) {
        throw new AssertionError();
    }

    @Override
    @Unique
    @SuppressWarnings("unchecked")
    public void geolab$fillUniformUnchecked(T value) {
        java.util.Objects.requireNonNull(value);
        var next = createOrReuseData(null, 0);
        next.palette().idFor(value, (PaletteResize<T>) (Object) this);
        data = next;
    }

    @Override
    @Unique
    public void geolab$shareStorageUnchecked(ScientificPackedStorage.Pool pool) {
        var current = data;
        var storage = pool.share(current.storage());
        if (storage != current.storage())
            data = new PalettedContainer.Data<>(current.configuration(), storage, current.palette());
    }
}
