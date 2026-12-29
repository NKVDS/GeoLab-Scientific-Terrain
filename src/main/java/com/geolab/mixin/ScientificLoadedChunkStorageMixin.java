package com.geolab.mixin;

import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.v5.S2SeededAlpineChunkGenerator;
import com.geolab.worldgen.v5.V5S1ChunkGenerator;
import com.geolab.worldgen.v6.carrier.V6ChunkGenerator;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ProtoChunk;
import net.minecraft.world.level.chunk.storage.RegionStorageInfo;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;
import net.minecraft.world.level.dimension.DimensionType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Reestablish per-chunk sharing before a decoded V5 chunk is published. */
@Mixin(SerializableChunkData.class)
abstract class ScientificLoadedChunkStorageMixin {
    @Unique private static final ResourceKey<DimensionType> geolab$packedLoadDimension = ResourceKey.create(
            Registries.DIMENSION_TYPE, Identifier.parse("geolab:scientific_tall_overworld"));

    @Inject(method = "read", at = @At("RETURN"), require = 1)
    private void geolab$compactLoadedChunk(ServerLevel level, PoiManager poiManager,
            RegionStorageInfo regionInfo, ChunkPos pos, CallbackInfoReturnable<ProtoChunk> callback) {
        var generator = level.getChunkSource().getGenerator();
        if ((generator instanceof V5S1ChunkGenerator
                || generator instanceof S2SeededAlpineChunkGenerator
                || generator instanceof V6ChunkGenerator)
                && level.dimensionTypeRegistration().is(geolab$packedLoadDimension))
            // ImposterProtoChunk.getSections() exposes the wrapped full chunk's sections.
            ScientificPackedStorage.compact(callback.getReturnValue());
    }
}
