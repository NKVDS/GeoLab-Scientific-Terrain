package com.geolab.mixin;

import com.geolab.worldgen.height.lighting.ScientificAuxiliaryLightNbt;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.neoforge.common.world.LevelChunkAuxiliaryLightManager;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

/** Owner-scoped auxiliary-light storage only; ordinary native lists are not rewritten. */
@Mixin(value = LevelChunkAuxiliaryLightManager.class, remap = false)
abstract class ScientificAuxiliaryLightNbtMixin {
    @Shadow @Final private LevelChunk owner;
    @Shadow @Final private Map<BlockPos, Byte> lights;

    @WrapMethod(method = "serializeNBT")
    private ListTag geolab$writeFullScientificPositions(Operation<ListTag> original) {
        if (!ScientificBlockLightPipeline.scientific(owner.getLevel())) return original.call();
        return ScientificAuxiliaryLightNbt.encode(lights, owner.getPos());
    }

    @WrapMethod(method = "deserializeNBT")
    private void geolab$readFullScientificPositions(ListTag input, Operation<Void> original) {
        if (!ScientificBlockLightPipeline.scientific(owner.getLevel())) {
            ScientificAuxiliaryLightNbt.rejectScientificFormatInOrdinary(input);
            original.call(input);
            return;
        }
        // Decode and validate everything before mutating this manager. A legacy
        // packed long is ambiguous even when its decoded Y falls in native range.
        Map<BlockPos, Byte> decoded = ScientificAuxiliaryLightNbt.decode(input, owner.getPos());
        lights.clear();
        lights.putAll(decoded);
    }
}
