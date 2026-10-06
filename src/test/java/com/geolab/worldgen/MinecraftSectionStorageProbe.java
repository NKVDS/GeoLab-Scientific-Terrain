package com.geolab.worldgen;

/** Read-only signatures from the exact linked Minecraft engine, used to bind
 * the storage regression without assuming a constructor from another version. */
public final class MinecraftSectionStorageProbe {
    public static void main(String[] args)throws Exception {
        for(String name:new String[]{"net.minecraft.world.level.chunk.LevelChunkSection","net.minecraft.world.level.chunk.PalettedContainer","net.minecraft.world.level.chunk.PalettedContainerFactory","net.minecraft.core.RegistryAccess","net.minecraft.data.registries.VanillaRegistries"}){
            var type=Class.forName(name,false,MinecraftSectionStorageProbe.class.getClassLoader());
            for(var c:type.getDeclaredConstructors())System.out.println("MC_STORAGE_SIGNATURE "+c.toGenericString());
            for(var m:type.getDeclaredMethods())if(java.lang.reflect.Modifier.isStatic(m.getModifiers())||name.endsWith("Factory"))System.out.println("MC_STORAGE_SIGNATURE "+m.toGenericString());
        }
        System.out.println("MC_STORAGE_SIGNATURES_OK actual_chunk=false");
    }
}
