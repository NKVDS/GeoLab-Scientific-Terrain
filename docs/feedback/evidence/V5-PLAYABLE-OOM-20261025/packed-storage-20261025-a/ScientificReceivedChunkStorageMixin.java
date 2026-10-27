package com.geolab.mixin;

import com.geolab.worldgen.ScientificPackedStorage;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Runs after native packet reads, before the received chunk is published by the cache. */
@Mixin(LevelChunk.class)
abstract class ScientificReceivedChunkStorageMixin {
    @Unique private static final ResourceKey<DimensionType> geolab$packedDimension = ResourceKey.create(
            Registries.DIMENSION_TYPE, Identifier.parse("geolab:scientific_tall_overworld"));

    @Inject(method = "replaceWithPacketData", at = @At("RETURN"))
    private void geolab$compactReceivedChunk(CallbackInfo callback) {
        var chunk = (LevelChunk) (Object) this;
        if (chunk.getLevel().dimensionTypeRegistration().is(geolab$packedDimension))
            ScientificPackedStorage.compact(chunk);
    }
}
