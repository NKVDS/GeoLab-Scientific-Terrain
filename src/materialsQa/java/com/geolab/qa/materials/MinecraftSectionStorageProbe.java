package com.geolab.qa.materials;

import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.AlpineSurfaceFeature;

import com.geolab.worldgen.geology.*;
import com.mojang.serialization.JsonOps;
import com.mojang.serialization.Lifecycle;
import net.minecraft.SharedConstants;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.Bootstrap;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.chunk.*;
import java.util.*;

/** Real Minecraft section palettes/states and codec restoration. This is not
 * a running client, full chunk, fluid-tick or world save/reopen acceptance. */
public final class MinecraftSectionStorageProbe {
    private static int checks;
    private static void check(boolean c,String why){checks++;if(!c)throw new AssertionError(why);}
    @SuppressWarnings("unchecked")
    public static void main(String[] args)throws Exception {
        SharedConstants.tryDetectVersion();Bootstrap.bootStrap();
        Class.forName("net.minecraft.world.level.chunk.status.ChunkStatusTasks");
        Class.forName("net.minecraft.server.level.ChunkMap");
        Class.forName("net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator");
        var lookup=VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        Registry<Biome> biomes=(Registry<Biome>)MappedRegistry.class.getConstructor(ResourceKey.class,Lifecycle.class).newInstance(Registries.BIOME,Lifecycle.stable());
        lookup.listElements().forEach(h->Registry.register(biomes,h.key(),h.value()));biomes.freeze();
        var registries=new ArrayList<Registry<?>>();BuiltInRegistries.REGISTRY.forEach(registries::add);registries.add(biomes);
        var access=(RegistryAccess)Class.forName("net.minecraft.core.RegistryAccess$ImmutableRegistryAccess").getConstructor(List.class).newInstance(registries);
        var factory=PalettedContainerFactory.create(access);var section=new LevelChunkSection(factory);
        NativeFillWorldOptionProbe.verify();
        NativeFillSavedRouterProbe.verify();
        DedicatedRockPaletteProbe.verify(factory,access);
        StratifiedNativeRockSectionProbe.verify(factory);
        CausalDryNativeSectionProbe.verify(factory);
        FinalWaterNativeLayerProbe.verify(factory);
        CausalJointNativeSectionProbe.verify(factory);
        CausalSelectedNativeSectionProbe.verify(factory);
        CausalDryNativeChunkProbe.verify(factory);
        CausalDryNativeLightProbe.verify(factory);
        CausalDryNativeThreadedLightProbe.verify(factory, access);
        UniformSectionStorageProbe.verify(factory);
        SingletonPackProbe.verify(factory);
        NativeFillHeightmapProbe.verify(factory);
        AsyncNoiseEngineProbe.verify(factory);
        GeologicalValidationProbe.verify(factory);
        ScientificSurfaceNoOpProbe.verify();
        var field=new GeologicalField(84,GeologicalField.Mode.MINIMAL_CROSS_SECTION);
        int originX=(int)Math.floor(field.history(2048,2048).intrusions().getFirst().body().minX())-2;var states=new HashSet<net.minecraft.world.level.block.state.BlockState>();
        for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=0;y<16;y++){
            var rock=field.sample(originX+x+.5,y+.5,2048+z+.5);var expected=NativeRockBlockStates.state(rock);
            section.setBlockState(x,y,z,expected);states.add(expected);
        }
        check(states.size()>1,"Section does not cross the real geological contact");
        for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=0;y<16;y++)
            check(section.getBlockState(x,y,z).equals(NativeRockBlockStates.state(field.sample(originX+x+.5,y+.5,2048+z+.5))),"Real palette loses geology");
        for(int layers=1;layers<=7;layers++){var snow=AlpineSurfaceFeature.nativeSnowState(layers);section.setBlockState(layers,15,0,snow);
            check(section.getBlockState(layers,15,0).getValue(SnowLayerBlock.LAYERS)==layers,"Actual vanilla snow layers differ");}
        var codec=factory.blockStatesContainerCodec();var encoded=codec.encodeStart(JsonOps.INSTANCE,section.getStates()).getOrThrow();
        var decoded=codec.parse(JsonOps.INSTANCE,encoded).getOrThrow();var restored=new LevelChunkSection(decoded,section.getBiomes());
        for(int x=0;x<16;x++)for(int z=0;z<16;z++)for(int y=0;y<16;y++)
            check(restored.getBlockState(x,y,z).equals(section.getBlockState(x,y,z)),"Section codec restoration changes actual block state");
        check(section.getBlockState(0,15,15).is(Blocks.GRANITE)||section.getBlockState(0,15,15).is(Blocks.SANDSTONE),"Unexpected contact palette");
        com.geolab.GeoLab.LOGGER.info("MC_SECTION_STORAGE_OK checks={} distinctRocks={} real_section=true codec_restore=true actual_game=false",checks,states.size());
    }
}
