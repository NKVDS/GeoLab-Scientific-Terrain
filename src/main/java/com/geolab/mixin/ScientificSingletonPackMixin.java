package com.geolab.mixin;

import com.geolab.worldgen.ScientificSingletonPackAccess;
import com.geolab.worldgen.ScientificSingletonPackPolicy;
import com.geolab.worldgen.ScientificSingletonPackStrategyAccess;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import net.minecraft.util.BitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.chunk.HashMapPalette;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PaletteResize;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.SingleValuePalette;
import net.minecraft.world.level.chunk.Strategy;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;

/** The original pack lock, result construction and finally remain in the engine. */
@Mixin(PalettedContainer.class)
abstract class ScientificSingletonPackMixin<T> implements ScientificSingletonPackAccess {
    @Shadow @Final private Strategy<T> strategy;
    @Unique private long geolab$singletonPackCalls;
    @Unique private static final int[] geolab$emptySingletonContents = new int[0];

    @WrapOperation(method = "pack", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/chunk/PalettedContainer;reencodeContents(Lnet/minecraft/util/BitStorage;Lnet/minecraft/world/level/chunk/Palette;Lnet/minecraft/world/level/chunk/Palette;)[I"),
            require = 1, expect = 1, allow = 1)
    private int[] geolab$packActualSingleton(BitStorage storage, Palette<T> palette, Palette<T> output,
            Operation<int[]> original, @Local(argsOnly = true) Strategy<T> packingStrategy) {
        if (!ScientificSingletonPackPolicy.enabled(System.getProperty(ScientificSingletonPackPolicy.PROPERTY))
                || packingStrategy != strategy
                || storage.getClass() != ZeroBitStorage.class || storage.getBits() != 0
                || palette.getClass() != SingleValuePalette.class
                || output.getClass() != HashMapPalette.class || output.getSize() != 0
                || !ScientificSingletonPackPolicy.compatibleSize(storage.getSize(), packingStrategy.entryCount())
                || !(packingStrategy instanceof ScientificSingletonPackStrategyAccess access)
                || access.geolab$singletonPackConfiguration(1).bitsInStorage() != 0)
            return original.call(storage, palette, output);

        // Positive-sized ZeroBitStorage visits id 0 exactly once in the original
        // reencoder. Preserve its real palette lookup and first insertion.
        output.idFor(palette.valueFor(0), PaletteResize.noResizeExpected());
        geolab$singletonPackCalls++;
        // The original disk configuration is zero bits, so pack never reads
        // this array. Mixed and different-strategy calls retain the real array.
        return geolab$emptySingletonContents;
    }

    @Override
    public long geolab$singletonPackCalls() {
        return geolab$singletonPackCalls;
    }
}
