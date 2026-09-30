package com.geolab.worldgen.height;

import io.netty.buffer.Unpooled;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.lang.reflect.Proxy;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LevelLightEngine;

/**
 * Read-only diagnostic for the pinned Minecraft 26.2 primitives.
 *
 * <p>This is intentionally a blocker probe, not an ENGINE_OK test. A
 * successful run means the known vanilla limits were observed and therefore
 * the H1b gate must remain pending.</p>
 */
public final class TallWorldMinecraftProbe {
    private static int assertions;
    private static int blockers;

    public static void main(String[] args) throws IOException {
        blockPositionAlias();
        friendlyByteBufAlias();
        sectionNbtWidth();
        sectionPositionWidth();
        // NoiseSettings.CODEC initializes DimensionType and the built-in game
        // registries. A plain JavaExec is NOT a NeoForge bootstrap. Do not mock
        // the registry or treat that initialization failure as a height result.
        System.out.println("NOT_RUN: dimension/noise codec requires bootstrapped NeoForge; see H0 source inventory");
        lightHalo();
        if (blockers == 0) throw new AssertionError("Expected at least one vanilla H1b blocker");
        System.out.println("H1B_ENGINE_ADAPTER_PENDING blockers=" + blockers + " assertions=" + assertions);
    }

    private static void blockPositionAlias() {
        long zero = BlockPos.asLong(0, 0, 0);
        long high = BlockPos.asLong(0, 4096, 0);
        long negative = BlockPos.asLong(-29_999_999, -2048, 29_999_999);
        long negativeAlias = BlockPos.asLong(-29_999_999, 2048, 29_999_999);
        check(zero == high, "BlockPos Y=0/4096 aliases");
        check(negative == negativeAlias, "BlockPos negative/far XZ Y alias");
        blocker("BlockPos.asLong uses a 12-bit Y field; full block keys are unsafe for 8192");
    }

    private static void friendlyByteBufAlias() {
        FriendlyByteBuf output = new FriendlyByteBuf(Unpooled.buffer());
        FriendlyByteBuf input = new FriendlyByteBuf(Unpooled.buffer());
        try {
            output.writeBlockPos(new BlockPos(0, 0, 0));
            input.writeBlockPos(new BlockPos(0, 4096, 0));
            check(output.getLong(0) == input.getLong(0), "FriendlyByteBuf writes BlockPos packed long");
            check(input.readBlockPos().equals(new BlockPos(0, 0, 0)), "Y=4096 wire round trip decodes as Y=0");
            check(output.readBlockPos().equals(new BlockPos(0, 0, 0)), "ordinary wire baseline unchanged");
            output.clear();
            BlockPos farOrdinary = new BlockPos(29_999_999, -64, -29_999_999);
            output.writeBlockPos(farOrdinary);
            check(output.readBlockPos().equals(farOrdinary), "ordinary negative Y and far XZ round trip");
            blocker("FriendlyByteBuf.readBlockPos/writeBlockPos delegate to BlockPos packed long");
        } finally {
            output.release();
            input.release();
        }
    }

    private static void sectionNbtWidth() throws IOException {
        CompoundTag byteTag = new CompoundTag();
        byteTag.putByte("Y", (byte) 383);
        CompoundTag intTag = new CompoundTag();
        intTag.putInt("Y", 383);
        check(byteTag.getByteOr("Y", (byte) 0) == (byte) 383, "NBT byte read follows byte semantics");
        check(byteTag.getByteOr("Y", (byte) 0) == 127, "383 narrows to signed byte 127");
        check(intTag.getIntOr("Y", 0) == 383, "NBT int can retain section Y");
        check(nbtRoundTrip(byteTag).getByteOr("Y", (byte) 0) == 127, "serialized byte NBT loses high Y");
        check(nbtRoundTrip(intTag).getIntOr("Y", 0) == 383, "serialized int NBT keeps high Y");
        blocker("SerializableChunkData reads/writes section Y as NBT byte; 383 narrows to 127");
    }

    private static CompoundTag nbtRoundTrip(CompoundTag tag) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        NbtIo.write(tag, new DataOutputStream(bytes));
        return NbtIo.read(new DataInputStream(new ByteArrayInputStream(bytes.toByteArray())));
    }

    private static void sectionPositionWidth() {
        for (int sectionY : new int[] {-129, -128, 383, 384}) {
            long packed = SectionPos.asLong(1_874_999, sectionY, -1_874_999);
            check(SectionPos.y(packed) == sectionY, "SectionPos retains section Y " + sectionY);
            check(SectionPos.x(packed) == 1_874_999 && SectionPos.z(packed) == -1_874_999,
                    "SectionPos retains far XZ");
        }
    }

    private static void lightHalo() {
        LevelHeightAccessor accessor = LevelHeightAccessor.create(-2048, 8192);
        // LightChunkGetter.getLevel returns BlockGetter, not merely its parent
        // LevelHeightAccessor. Supply that precise interface without world IO.
        net.minecraft.world.level.BlockGetter level = (net.minecraft.world.level.BlockGetter) Proxy.newProxyInstance(
                TallWorldMinecraftProbe.class.getClassLoader(),
                new Class<?>[] {net.minecraft.world.level.BlockGetter.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getMinY")) return accessor.getMinY();
                    if (method.getName().equals("getHeight")) return accessor.getHeight();
                    if (method.isDefault()) return java.lang.reflect.InvocationHandler.invokeDefault(proxy, method, args);
                    throw new UnsupportedOperationException(method.toString());
                });
        LightChunkGetter chunks = (LightChunkGetter) Proxy.newProxyInstance(
                TallWorldMinecraftProbe.class.getClassLoader(),
                new Class<?>[] {LightChunkGetter.class},
                (proxy, method, args) -> {
                    if (method.getName().equals("getLevel")) return level;
                    if (method.getName().equals("getChunkForLighting")) return null;
                    if (method.getName().equals("onLightUpdate")) return null;
                    throw new UnsupportedOperationException(method.toString());
                });
        LevelLightEngine engine = new LevelLightEngine(chunks, false, false);
        check(accessor.getMinSectionY() == -128 && accessor.getMaxSectionY() == 383,
                "solid section range is -128..383");
        check(engine.getMinLightSection() == -129 && engine.getLightSectionCount() == 514,
                "light engine adds one section halo on each side");
        check(engine.getMaxLightSection() == 385, "light max is expressed as an exclusive boundary");
        System.out.println("REQUIREMENT: LevelLightEngine keeps light-only halo [-129,384], not extra build space");
    }

    private static void blocker(String message) {
        blockers++;
        System.out.println("BLOCKER: " + message);
    }

    private static void check(boolean condition, String message) {
        assertions++;
        if (!condition) throw new AssertionError(message);
    }
}
