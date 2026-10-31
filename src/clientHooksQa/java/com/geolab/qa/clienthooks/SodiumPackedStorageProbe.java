package com.geolab.qa.clienthooks;

import com.geolab.GeoLab;
import com.geolab.worldgen.ScientificPackedStorage;
import com.geolab.worldgen.ScientificUniformPaletteAccess;
import com.mojang.serialization.Lifecycle;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import net.minecraft.core.MappedRegistry;
import net.minecraft.core.Registry;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.data.registries.VanillaRegistries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.BitStorage;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.neoforged.neoforge.data.event.GatherDataEvent;

/** Calls the loaded Sodium transform on detached native containers, without a client world or GPU. */
public final class SodiumPackedStorageProbe {
    private static int checks;

    private SodiumPackedStorageProbe() {}

    public static void onGather(GatherDataEvent.Client event) {
        try {
            if (!Boolean.getBoolean("geolab.tallClientClassProbe") || !Path.of("").toAbsolutePath().normalize()
                    .getFileName().toString().equals("run-tall-client-class-probe"))
                throw new IllegalStateException("Sodium storage QA requires isolated client datagen");
            Method full;
            try {
                full = PalettedContainer.class.getMethod("sodium$unpack", Object[].class);
            } catch (NoSuchMethodException absent) {
                require(!Boolean.getBoolean("geolab.sodiumExpected"), "Expected Sodium transform is absent");
                GeoLab.LOGGER.info("V5_SODIUM_PACKED_ABSENT_OK sodium_loaded=false game_window=false live_world=false");
                return;
            }
            require(Boolean.getBoolean("geolab.sodiumExpected"), "Unexpected Sodium transform in absent control");
            var extension = Class.forName("net.caffeinemc.mods.sodium.client.world.PalettedContainerROExtension");
            var region = PalettedContainer.class.getMethod("sodium$unpack", Object[].class,
                    int.class, int.class, int.class, int.class, int.class, int.class);
            var factory = factory();
            var first = new LevelChunkSection(factory);
            var peer = new LevelChunkSection(factory);
            BlockState[] expected = new BlockState[4096];
            for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
                var state = switch ((x + 2 * z + 3 * y) % 4) {
                    case 0 -> Blocks.STONE.defaultBlockState();
                    case 1 -> Blocks.GRANITE.defaultBlockState();
                    case 2 -> Blocks.AIR.defaultBlockState();
                    default -> Blocks.WATER.defaultBlockState();
                };
                first.setBlockState(x, y, z, state);
                peer.setBlockState(x, y, z, state);
                expected[index(x, y, z)] = state;
            }
            require(extension.isInstance(first.getStates()), "Native container lacks actual Sodium extension");
            require(!ScientificPackedStorage.isManaged(storage(first)), "Native control was already managed");
            verify(full, region, first, expected);
            var pool = new ScientificPackedStorage.Pool();
            share(first, pool);
            share(peer, pool);
            var copy = first.copy();
            require(ScientificPackedStorage.isManaged(storage(first)), "Mixed native storage was not shared");
            Object canonical = backing(storage(first));
            require(backing(storage(peer)) == canonical && backing(storage(copy)) == canonical,
                    "Peer and copied containers do not retain canonical payload");
            for (int pass = 0; pass < 3; pass++) {
                verify(full, region, first, expected);
                verify(full, region, peer, expected);
                verify(full, region, copy, expected);
                require(backing(storage(first)) == canonical && backing(storage(peer)) == canonical
                        && backing(storage(copy)) == canonical, "Read-only Sodium unpack detached shared payload");
            }
            var changed = expected.clone();
            changed[index(7, 5, 3)] = Blocks.DIAMOND_BLOCK.defaultBlockState();
            copy.setBlockState(7, 5, 3, changed[index(7, 5, 3)]);
            require(backing(storage(copy)) != canonical && backing(storage(first)) == canonical
                    && backing(storage(peer)) == canonical, "Copy edit crossed shared payload ownership");
            verify(full, region, copy, changed);
            verify(full, region, first, expected);
            verify(full, region, peer, expected);
            var resized = expected.clone();
            var states = BuiltInRegistries.BLOCK.stream().map(block -> block.defaultBlockState()).limit(40).toList();
            require(states.size() == 40, "Palette resize fixture needs forty states");
            for (int i = 0; i < states.size(); i++) {
                first.setBlockState(i & 15, 0, i >> 4, states.get(i));
                resized[i] = states.get(i);
            }
            require(storage(first).getBits() > 4, "Mixed palette fixture did not resize");
            verify(full, region, first, resized);
            verify(full, region, peer, expected);
            verify(full, region, copy, changed);
            require(backing(storage(peer)) == canonical, "Palette resize detached untouched peer");
            GeoLab.LOGGER.info("V5_SODIUM_PACKED_COMPAT_OK assertions={} decoded_states=4096 native_control=true managed_shared=true subset_inclusive=true outside_subset_unchanged=true invalid_length=true copy_on_write=true palette_resize=true read_preserves_backing=true actual_loaded_sodium=true game_window=false gpu=false live_world=false", checks);
        } catch (Exception failure) {
            throw new IllegalStateException("V5_SODIUM_PACKED_COMPAT_FAILED", failure);
        }
    }

    private static void verify(Method full, Method region, LevelChunkSection section, BlockState[] expected)
            throws Exception {
        var output = new BlockState[4096];
        full.invoke(section.getStates(), (Object) output);
        require(Arrays.equals(output, expected), "Sodium full unpack changed one of 4096 block states");
        var sentinel = Blocks.BARRIER.defaultBlockState();
        Arrays.fill(output, sentinel);
        region.invoke(section.getStates(), output, 3, 5, 2, 11, 9, 13);
        for (int y = 0; y < 16; y++) for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int i = index(x, y, z);
            boolean selected = x >= 3 && x <= 11 && y >= 5 && y <= 9 && z >= 2 && z <= 13;
            require(output[i] == (selected ? expected[i] : sentinel), "Sodium subset offset/inclusive bounds changed");
        }
        for (int size : new int[]{4095, 4097}) {
            invalidLength(full, section, new Object[]{new BlockState[size]});
            invalidLength(region, section, new Object[]{new BlockState[size], 3, 5, 2, 11, 9, 13});
        }
    }

    private static void invalidLength(Method method, LevelChunkSection section, Object[] args) throws Exception {
        try {
            method.invoke(section.getStates(), args);
        } catch (InvocationTargetException failure) {
            require(failure.getCause() instanceof IllegalArgumentException, "Wrong unpack exception for invalid length");
            return;
        }
        throw new AssertionError("Sodium unpack accepted an invalid output length");
    }

    @SuppressWarnings("unchecked")
    private static PalettedContainerFactory factory() throws Exception {
        var lookup = VanillaRegistries.createLookup().lookupOrThrow(Registries.BIOME);
        Registry<Biome> biomes = (Registry<Biome>) MappedRegistry.class.getConstructor(ResourceKey.class, Lifecycle.class)
                .newInstance(Registries.BIOME, Lifecycle.stable());
        lookup.listElements().forEach(holder -> Registry.register(biomes, holder.key(), holder.value()));
        biomes.freeze();
        var registries = new ArrayList<Registry<?>>();
        BuiltInRegistries.REGISTRY.forEach(registries::add);
        registries.add(biomes);
        var access = (RegistryAccess) Class.forName("net.minecraft.core.RegistryAccess$ImmutableRegistryAccess")
                .getConstructor(List.class).newInstance(registries);
        return PalettedContainerFactory.create(access);
    }

    private static void share(LevelChunkSection section, ScientificPackedStorage.Pool pool) {
        section.acquire();
        try {
            ((ScientificUniformPaletteAccess<?>) (Object) section.getStates()).geolab$shareStorageUnchecked(pool);
        } finally { section.release(); }
    }

    private static BitStorage storage(LevelChunkSection section) throws Exception {
        var field = PalettedContainer.class.getDeclaredField("data");
        field.setAccessible(true);
        return ((PalettedContainer.Data<?>) field.get(section.getStates())).storage();
    }

    private static BitStorage backing(BitStorage storage) throws Exception {
        if (!ScientificPackedStorage.isManaged(storage)) return storage;
        var field = storage.getClass().getDeclaredField("backing");
        field.setAccessible(true);
        return (BitStorage) field.get(storage);
    }

    private static int index(int x, int y, int z) { return (y << 8) | (z << 4) | x; }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
