package com.geolab.mixin;

import com.geolab.worldgen.v3.GenerationSeedScope;
import com.llamalad7.mixinextras.injector.wrapmethod.WrapMethod;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import net.minecraft.core.HolderGetter;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.synth.NormalNoise;
import org.spongepowered.asm.mixin.Mixin;

/** Target overload read from the pinned Minecraft 26.2 / NeoForge sources. */
@Mixin(RandomState.class)
abstract class RandomStateSeedMixin {
    @WrapMethod(method="create(Lnet/minecraft/world/level/levelgen/NoiseGeneratorSettings;Lnet/minecraft/core/HolderGetter;J)Lnet/minecraft/world/level/levelgen/RandomState;")
    private static RandomState geolab$worldSeed(NoiseGeneratorSettings settings,HolderGetter<NormalNoise.NoiseParameters> noises,long seed,Operation<RandomState> original){
        return GenerationSeedScope.withSeed(seed,()->original.call(settings,noises,seed));
    }
}
