package com.geolab.qa.materials;

import com.geolab.GeoLab;
import com.geolab.GeoLabRockBlocks;
import com.geolab.worldgen.ScientificSingletonPackAccess;
import com.geolab.worldgen.ScientificSingletonPackPolicy;
import com.geolab.worldgen.ScientificSingletonPackStrategyAccess;
import com.geolab.worldgen.geology.ScientificRockType;
import com.mojang.serialization.Codec;
import com.mojang.serialization.JsonOps;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.Semaphore;
import java.util.function.Supplier;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.util.BitStorage;
import net.minecraft.util.ZeroBitStorage;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.Palette;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.PalettedContainerRO;
import net.minecraft.world.level.chunk.SingleValuePalette;
import net.minecraft.world.level.chunk.Strategy;

/** Isolated FML section/NBT differential; never opens a world or a save. */
public final class SingletonPackProbe {
    private static int checks;

    private SingletonPackProbe() {}

    public static void verify(PalettedContainerFactory factory) throws Exception {
        if (!Boolean.getBoolean("geolab.materialsSectionVerification"))
            throw new IllegalStateException("Singleton pack probe requires the isolated materials launch");
        check(factory.blockStatesStrategy() instanceof ScientificSingletonPackStrategyAccess, "Strategy mixin is not installed");
        check(factory.createForBlockStates() instanceof ScientificSingletonPackAccess, "Pack mixin is not installed");
        var states = new ArrayList<BlockState>(List.of(Blocks.AIR.defaultBlockState(), Blocks.STONE.defaultBlockState(),
                Blocks.WATER.defaultBlockState(), Blocks.LAVA.defaultBlockState(), Blocks.OAK_LEAVES.defaultBlockState(),
                Blocks.DIAMOND_BLOCK.defaultBlockState()));
        for (var type : ScientificRockType.values())
            states.addAll(GeoLabRockBlocks.block(type).getStateDefinition().getPossibleStates());
        for (var state : states) {
            var container = new PalettedContainer<>(state, factory.blockStatesStrategy());
            differentialPack(container, factory.blockStatesStrategy(), true);
            differentialCodec(container, factory.blockStatesStrategy(), factory.blockStatesContainerCodec());
        }

        var biome = factory.createForBiomes();
        differentialPack(biome, factory.biomeStrategy(), true);
        differentialCodec((PalettedContainerRO<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>) biome,
                factory.biomeStrategy(), factory.biomeContainerCodec());
        var mixedBiome = factory.createForBiomes();
        for (var other : factory.biomeStrategy().globalMap()) if (other != factory.defaultBiome()) {
            mixedBiome.set(0, 0, 0, other);
            break;
        }
        check(mixedBiome.bitsPerEntry() != 0, "Fixture must contain two actual biomes");
        differentialPack(mixedBiome, factory.biomeStrategy(), false);
        differentialCodec((PalettedContainerRO<net.minecraft.core.Holder<net.minecraft.world.level.biome.Biome>>) mixedBiome,
                factory.biomeStrategy(), factory.biomeContainerCodec());
        var mixed = factory.createForBlockStates();
        mixed.set(0, 0, 0, Blocks.STONE.defaultBlockState());
        mixed.set(15, 15, 15, Blocks.DIAMOND_BLOCK.defaultBlockState());
        differentialPack(mixed, factory.blockStatesStrategy(), false);
        differentialCodec(mixed, factory.blockStatesStrategy(), factory.blockStatesContainerCodec());

        var edited = new PalettedContainer<>(states.getLast(), factory.blockStatesStrategy());
        differentialPack(edited, factory.blockStatesStrategy(), true);
        edited.set(3, 7, 11, Blocks.DIAMOND_BLOCK.defaultBlockState());
        differentialPack(edited, factory.blockStatesStrategy(), false);
        differentialCodec(edited, factory.blockStatesStrategy(), factory.blockStatesContainerCodec());
        edited.set(3, 7, 11, states.getLast());
        check(edited.bitsPerEntry() != 0, "Fixture must retain unused entries in nonzero storage");
        differentialPack(edited, factory.blockStatesStrategy(), false);
        differentialCodec(edited, factory.blockStatesStrategy(), factory.blockStatesContainerCodec());

        var singleton = factory.createForBlockStates();
        differentialPack(singleton, Strategy.createForBlockStates(factory.blockStatesStrategy().globalMap()), false);
        differentialPack(singleton, Strategy.createForBiomes(factory.blockStatesStrategy().globalMap()), false);
        differentialPack(biome, Strategy.createForBlockStates(factory.biomeStrategy().globalMap()), false);

        // Reflection is confined to QA: malformed domains must use the engine's
        // existing behavior, rather than a newly guessed packing result.
        for (int size : new int[]{0, 1, 64, 4095}) {
            var malformed = factory.createForBlockStates();
            replaceStorage(malformed, new ZeroBitStorage(size), null);
            differentialPack(malformed, factory.blockStatesStrategy(), false);
        }
        var unknownStorage = factory.createForBlockStates();
        replaceStorage(unknownStorage, new ZeroBitStorage(4096) {}, null);
        differentialPack(unknownStorage, factory.blockStatesStrategy(), false);
        var broken = factory.createForBlockStates();
        replaceStorage(broken, null, new SingleValuePalette<BlockState>(List.of()));
        differentialFailure(broken, factory.blockStatesStrategy());
        GeoLab.LOGGER.info("SINGLETON_PACK_PROBE_OK checks={} actual_engine=true zero_bits=true mixed_fallback=true edits=true original_lock=true json_codec=true binary_nbt_restore=true world_started=false", checks);
    }

    private static <T> void differentialPack(PalettedContainer<T> container, Strategy<T> strategy, boolean eligible) throws Exception {
        Object detector = field(container, "threadingDetector");
        Object data = field(container, "data");
        long before = calls(container);
        var reference = with(false, () -> snapshot(container.pack(strategy)));
        check(calls(container) == before, "Reference path must not count a fast call");
        var actual = with(true, () -> snapshot(container.pack(strategy)));
        check(reference.same(actual), "PackedData changed: entries, bits, storage presence or long values");
        check(calls(container) - before == (eligible ? 1 : 0), "Fast branch did not match actual storage eligibility");
        check(field(container, "data") == data, "Pack mutated the source Data");
        check(field(container, "threadingDetector") == detector, "Pack replaced the detector");
        check(permits(container) == 1, "Pack leaked or released the engine lock twice");
        container.acquire();
        try { check(permits(container) == 0, "Engine acquire no longer owns the detector"); }
        finally { container.release(); }
        check(permits(container) == 1, "Engine lock cannot be acquired/released after pack");
    }

    private static <T, C extends PalettedContainerRO<T>> void differentialCodec(C container, Strategy<T> strategy,
            Codec<C> codec) throws Exception {
        var referenceJson = with(false, () -> codec.encodeStart(JsonOps.INSTANCE, container).getOrThrow());
        var actualJson = with(true, () -> codec.encodeStart(JsonOps.INSTANCE, container).getOrThrow());
        check(referenceJson.equals(actualJson), "JSON codec changed palette order or storage");
        CompoundTag referenceNbt = (CompoundTag) with(false, () -> codec.encodeStart(NbtOps.INSTANCE, container).getOrThrow());
        CompoundTag actualNbt = (CompoundTag) with(true, () -> codec.encodeStart(NbtOps.INSTANCE, container).getOrThrow());
        check(referenceNbt.equals(actualNbt), "NBT codec changed");
        byte[] referenceBytes = bytes(referenceNbt), actualBytes = bytes(actualNbt);
        check(Arrays.equals(referenceBytes, actualBytes), "Binary NBT changed");
        CompoundTag read = NbtIo.read(new DataInputStream(new ByteArrayInputStream(actualBytes)));
        var restored = codec.parse(NbtOps.INSTANCE, read).getOrThrow();
        int side = strategy.entryCount() == 4096 ? 16 : 4;
        for (int y = 0; y < side; y++) for (int z = 0; z < side; z++) for (int x = 0; x < side; x++)
            check(container.get(x, y, z).equals(restored.get(x, y, z)), "Binary NBT restoration changed actual contents");
        check(permits(container) == 1, "Codec path leaked or doubled the lock");
    }

    private static <T> void differentialFailure(PalettedContainer<T> container, Strategy<T> strategy) throws Exception {
        Throwable reference = failure(() -> with(false, () -> container.pack(strategy)));
        check(permits(container) == 1, "Original failure did not release");
        Throwable actual = failure(() -> with(true, () -> container.pack(strategy)));
        check(reference.getClass() == actual.getClass() && java.util.Objects.equals(reference.getMessage(), actual.getMessage()),
                "Malformed palette changed the exception contract");
        check(permits(container) == 1, "Optimized failure did not preserve finally release");
        container.acquire(); container.release();
    }

    private static Throwable failure(Runnable work) {
        try { work.run(); }
        catch (RuntimeException expected) { return expected; }
        throw new AssertionError("Malformed singleton was accepted");
    }

    private static <T> T with(boolean enabled, Supplier<T> work) {
        String old = System.getProperty(ScientificSingletonPackPolicy.PROPERTY);
        System.setProperty(ScientificSingletonPackPolicy.PROPERTY, Boolean.toString(enabled));
        try { return work.get(); }
        finally {
            if (old == null) System.clearProperty(ScientificSingletonPackPolicy.PROPERTY);
            else System.setProperty(ScientificSingletonPackPolicy.PROPERTY, old);
        }
    }

    private record Snapshot(List<?> entries, int bits, boolean stored, long[] values) {
        boolean same(Snapshot other) {
            return entries.equals(other.entries) && bits == other.bits && stored == other.stored && Arrays.equals(values, other.values);
        }
    }

    private static Snapshot snapshot(PalettedContainerRO.PackedData<?> data) {
        Optional<java.util.stream.LongStream> storage = data.storage();
        return new Snapshot(List.copyOf(data.paletteEntries()), data.bitsPerEntry(), storage.isPresent(),
                storage.map(java.util.stream.LongStream::toArray).orElseGet(() -> new long[0]));
    }

    private static byte[] bytes(CompoundTag tag) throws Exception {
        var output = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(output));
        return output.toByteArray();
    }

    private static long calls(Object container) {
        return ((ScientificSingletonPackAccess) container).geolab$singletonPackCalls();
    }

    private static int permits(Object container) throws Exception {
        Object detector = field(container, "threadingDetector");
        Field lock = detector.getClass().getDeclaredField("lock");
        lock.setAccessible(true);
        return ((Semaphore) lock.get(detector)).availablePermits();
    }

    private static Object field(Object container, String name) throws Exception {
        Field field = PalettedContainer.class.getDeclaredField(name);
        field.setAccessible(true);
        return field.get(container);
    }

    private static void replaceStorage(PalettedContainer<?> container, BitStorage storage, Palette<?> palette) throws Exception {
        Field dataField = PalettedContainer.class.getDeclaredField("data"); dataField.setAccessible(true);
        Object old = dataField.get(container);
        var type = old.getClass();
        var configuration = type.getDeclaredMethod("configuration"); configuration.setAccessible(true);
        var storageAccessor = type.getDeclaredMethod("storage"); storageAccessor.setAccessible(true);
        var paletteAccessor = type.getDeclaredMethod("palette"); paletteAccessor.setAccessible(true);
        var constructor = type.getDeclaredConstructors()[0]; constructor.setAccessible(true);
        dataField.set(container, constructor.newInstance(configuration.invoke(old),
                storage == null ? storageAccessor.invoke(old) : storage,
                palette == null ? paletteAccessor.invoke(old) : palette));
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
