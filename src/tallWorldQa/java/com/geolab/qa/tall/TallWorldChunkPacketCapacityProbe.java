package com.geolab.qa.tall;

import io.netty.buffer.ByteBuf;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.List;
import net.minecraft.core.Holder;
import net.minecraft.core.IdMapper;
import net.minecraft.core.RegistryAccess;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.game.ClientboundLevelChunkPacketData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.BiomeSpecialEffects;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainer;
import net.minecraft.world.level.chunk.Strategy;

/**
 * Isolated 26.2 chunk-section wire-capacity diagnostic. This uses the real
 * section palette writer/reader and packet receive guard without a world.
 * It requires an already bootstrapped Minecraft/NeoForge registry context;
 * plain JavaExec is not sufficient. Live chunk samples exercise the native
 * packet constructor too; this is still not a connected-client or release test.
 */
public final class TallWorldChunkPacketCapacityProbe {
    private static final int SECTION_COUNT = 512;
    private static final int RECEIVE_LIMIT = 2_097_152;
    private static final int DISTINCT_STATES = 129;
    private static int assertions;

    public record Result(int assertions, int airBytes, int twoRockBytes, int eightBitBytes,
                         int globalBytes, String liveChunkBytes) {}

    public static Result run(ServerLevel level) {
        assertions = 0;
        check(level.getHeight() == SECTION_COUNT * 16, "capacity fixture needs actual 8192 ServerLevel");
        Holder<Biome> biome = probeBiome();
        IdMapper<Holder<Biome>> biomeIds = new IdMapper<>(1);
        biomeIds.add(biome);
        Strategy<BlockState> blocks = Strategy.createForBlockStates(Block.BLOCK_STATE_REGISTRY);
        Strategy<Holder<Biome>> biomes = Strategy.createForBiomes(biomeIds);

        LevelChunkSection air = section(blocks, biomes, biome);
        check(air.getStates().bitsPerEntry() == 0, "single-value air palette");
        probe512("single_value_air", air, blocks, biomes, biome, true);

        LevelChunkSection twoRockTypes = section(blocks, biomes, biome);
        for (int x = 0; x < 16; x++)
            for (int y = 0; y < 16; y++)
                for (int z = 0; z < 16; z++)
                    twoRockTypes.setBlockState(x, y, z,
                            (x + y + z) % 2 == 0 ? Blocks.STONE.defaultBlockState() : Blocks.ANDESITE.defaultBlockState());
        check(twoRockTypes.getStates().bitsPerEntry() == 4, "local palette uses four bits");
        probe512("two_rock_types", twoRockTypes, blocks, biomes, biome, true);

        // Deliberate palette pressure, not a claim about a typical geological section.
        List<BlockState> distinct = new ArrayList<>(DISTINCT_STATES);
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            distinct.add(state);
            if (distinct.size() == DISTINCT_STATES) break;
        }
        check(distinct.size() == DISTINCT_STATES, "enough registered vanilla block states");
        LevelChunkSection highDiversity = section(blocks, biomes, biome);
        for (int index = 0; index < 4096; index++) {
            highDiversity.setBlockState(index & 15, index >> 8, (index >> 4) & 15,
                    distinct.get(index % DISTINCT_STATES));
        }
        check(highDiversity.getStates().bitsPerEntry() == 8, "129 distinct states require eight-bit local palette");
        probe512("eight_bit_palette", highDiversity, blocks, biomes, biome, false);
        List<BlockState> globalStates = new ArrayList<>();
        for (BlockState state : Block.BLOCK_STATE_REGISTRY) {
            globalStates.add(state);
            if (globalStates.size() == 257) break;
        }
        check(globalStates.size() == 257, "global palette pressure needs 257 states");
        LevelChunkSection global = section(blocks, biomes, biome);
        for (int index = 0; index < 4096; index++)
            global.setBlockState(index & 15, index >> 8, (index >> 4) & 15,
                    globalStates.get(index % globalStates.size()));
        check(global.getStates().bitsPerEntry() > 8, "257 states select registry palette");
        probe512("global_palette", global, blocks, biomes, biome, false);
        probeExactGuardBoundary();
        var claim = com.geolab.worldgen.height.TallWorldHandshake.forSpec(com.geolab.worldgen.height.TallWorldSpec.scientificBareRock());
        var connection = new net.minecraft.network.Connection(net.minecraft.network.protocol.PacketFlow.CLIENTBOUND);
        com.geolab.worldgen.height.TallWorldTransportConnectionState.negotiate(connection, claim, claim);
        try {
            com.geolab.worldgen.height.TallWorldTransportConnectionState.withPacketDecodeChecked(connection,
                    net.minecraft.network.ConnectionProtocol.PLAY, () -> {
                        probe512("eight_bit_scientific", highDiversity, blocks, biomes, biome, true);
                        probe512("global_scientific", global, blocks, biomes, biome, true);
                        probeScientificGuard();
                    });
        } catch (Exception failure) { throw new IllegalStateException("Scientific packet capacity failed", failure); }
        finally { com.geolab.worldgen.height.TallWorldTransportConnectionState.forget(connection); }
        StringBuilder live = new StringBuilder();
        for (int[] position : new int[][] {{0, 0}, {1, 0}, {-1, -1}}) {
            LevelChunk chunk = level.getChunk(position[0], position[1]);
            check(chunk.getSections().length == SECTION_COUNT, "live section count");
            ClientboundLevelChunkPacketData packet = new ClientboundLevelChunkPacketData(chunk);
            FriendlyByteBuf data = packet.getReadBuffer();
            int bytes;
            try {
                bytes = data.readableBytes();
                int calculated = 0;
                for (LevelChunkSection section : chunk.getSections()) calculated += section.getSerializedSize();
                check(bytes == calculated && bytes <= RECEIVE_LIMIT, "native live chunk payload fits");
            } finally { data.release(); }
            RegistryFriendlyByteBuf wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), level.registryAccess());
            try {
                packet.write(wire);
                wire.readerIndex(0);
                ClientboundLevelChunkPacketData decoded = new ClientboundLevelChunkPacketData(wire, position[0], position[1]);
                FriendlyByteBuf decodedData = decoded.getReadBuffer();
                try {
                    check(decodedData.readableBytes() == bytes && wire.readableBytes() == 0,
                            "complete native live chunk packet consumed");
                } finally { decodedData.release(); }
            } finally { wire.release(); }
            if (!live.isEmpty()) live.append(';');
            live.append(position[0]).append(',').append(position[1]).append(',').append(bytes);
        }
        com.geolab.GeoLab.LOGGER.info("TALL_CHUNK_PACKET_CAPACITY_PROBE_OK sections=" + SECTION_COUNT
                + " receiveLimit=" + RECEIVE_LIMIT + " assertions=" + assertions + " live=" + live);
        return new Result(assertions, SECTION_COUNT * air.getSerializedSize(),
                SECTION_COUNT * twoRockTypes.getSerializedSize(), SECTION_COUNT * highDiversity.getSerializedSize(),
                SECTION_COUNT * global.getSerializedSize(), live.toString());
    }

    private static LevelChunkSection section(Strategy<BlockState> blocks,
                                             Strategy<Holder<Biome>> biomes, Holder<Biome> biome) {
        return new LevelChunkSection(new PalettedContainer<>(Blocks.AIR.defaultBlockState(), blocks),
                new PalettedContainer<>(biome, biomes));
    }

    private static Holder<Biome> probeBiome() {
        Biome value = new Biome.BiomeBuilder()
                .temperature(0.0F).downfall(0.0F)
                .specialEffects(new BiomeSpecialEffects.Builder().waterColor(0x3F76E4).build())
                .mobSpawnSettings(MobSpawnSettings.EMPTY)
                .generationSettings(BiomeGenerationSettings.EMPTY).build();
        return Holder.direct(value);
    }

    private static void probe512(String label, LevelChunkSection section,
                                 Strategy<BlockState> blocks, Strategy<Holder<Biome>> biomes,
                                 Holder<Biome> biome, boolean fits) {
        int expected = Math.multiplyExact(SECTION_COUNT, section.getSerializedSize());
        ByteBuf raw = Unpooled.buffer(expected);
        try {
            FriendlyByteBuf out = new FriendlyByteBuf(raw);
            for (int i = 0; i < SECTION_COUNT; i++) section.write(out);
            check(raw.writerIndex() == expected, label + " actual writer length equals native reported size");
            check((expected <= com.geolab.worldgen.height.TallChunkPacketLimits.currentSectionBufferLimit()) == fits,
                    label + " guard classification");
            if (fits) {
                RegistryFriendlyByteBuf wire = wireHeader(expected);
                try {
                    wire.writeBytes(raw, 0, expected);
                    wire.writeVarInt(0); // No block entities.
                    wire.readerIndex(0);
                    ClientboundLevelChunkPacketData packet = new ClientboundLevelChunkPacketData(wire, 0, 0);
                    FriendlyByteBuf sections = packet.getReadBuffer();
                    try {
                        for (int i = 0; i < SECTION_COUNT; i++) {
                            LevelChunkSection read = section(blocks, biomes, biome);
                            read.read(sections);
                            if (i == 0 || i == SECTION_COUNT - 1) {
                                check(read.getBlockState(0, 0, 0) == section.getBlockState(0, 0, 0),
                                        label + " block round-trip section " + i);
                                check(read.getBlockState(15, 15, 15) == section.getBlockState(15, 15, 15),
                                        label + " far-corner round-trip section " + i);
                            }
                        }
                        check(sections.readableBytes() == 0, label + " consumed exactly 512 sections");
                    } finally {
                        sections.release();
                    }
                } finally {
                    wire.release();
                }
            } else {
                // This real palette must independently round-trip; the 512-section packet fails at the guard.
                FriendlyByteBuf one = new FriendlyByteBuf(raw.copy(0, section.getSerializedSize()));
                try {
                    LevelChunkSection decoded = section(blocks, biomes, biome);
                    decoded.read(one);
                    check(decoded.getStates().bitsPerEntry() == section.getStates().bitsPerEntry(),
                            label + " one-section palette round-trip");
                    check(decoded.getBlockState(15, 15, 15) == section.getBlockState(15, 15, 15),
                            label + " one-section state round-trip");
                } finally {
                    one.release();
                }
                RegistryFriendlyByteBuf wire = wireHeader(expected);
                try {
                    wire.readerIndex(0);
                    assertRejected(wire, label + " over-limit declared payload");
                } finally {
                    wire.release();
                }
            }
            com.geolab.GeoLab.LOGGER.info("CHUNK_SECTION_PAYLOAD " + label + " perSection=" + section.getSerializedSize()
                    + " total512=" + expected + " receive=" + (fits ? "accepted" : "rejected"));
        } finally {
            raw.release();
        }
    }

    private static RegistryFriendlyByteBuf wireHeader(int payloadSize) {
        RegistryFriendlyByteBuf wire = new RegistryFriendlyByteBuf(Unpooled.buffer(), RegistryAccess.EMPTY);
        wire.writeVarInt(0); // Empty heightmap map: same length prefix as HEIGHTMAPS_STREAM_CODEC.
        wire.writeVarInt(payloadSize);
        return wire;
    }

    private static void probeExactGuardBoundary() {
        RegistryFriendlyByteBuf wire = wireHeader(RECEIVE_LIMIT);
        try {
            wire.writeZero(RECEIVE_LIMIT);
            wire.writeVarInt(0);
            wire.readerIndex(0);
            ClientboundLevelChunkPacketData packet = new ClientboundLevelChunkPacketData(wire, 0, 0);
            FriendlyByteBuf payload = packet.getReadBuffer();
            try {
                check(payload.readableBytes() == RECEIVE_LIMIT, "exact guard boundary is inclusive");
            } finally {
                payload.release();
            }
        } finally {
            wire.release();
        }
        RegistryFriendlyByteBuf over = wireHeader(RECEIVE_LIMIT + 1);
        try {
            over.readerIndex(0);
            assertRejected(over, "one byte over receive limit");
        } finally {
            over.release();
        }
    }

    private static void probeScientificGuard() {
        int limit = com.geolab.worldgen.height.TallChunkPacketLimits.SCIENTIFIC_SECTION_BUFFER_LIMIT;
        RegistryFriendlyByteBuf exact = wireHeader(limit);
        try {
            exact.writeZero(limit);
            exact.writeVarInt(0);
            exact.readerIndex(0);
            FriendlyByteBuf payload = new ClientboundLevelChunkPacketData(exact, 0, 0).getReadBuffer();
            try { check(payload.readableBytes() == limit, "scientific receive limit inclusive"); }
            finally { payload.release(); }
        } finally { exact.release(); }
        RegistryFriendlyByteBuf over = wireHeader(limit + 1);
        try { over.readerIndex(0); assertRejected(over, "scientific limit plus one"); }
        finally { over.release(); }
        RegistryFriendlyByteBuf negative = wireHeader(-1);
        try {
            negative.readerIndex(0);
            try {
                new ClientboundLevelChunkPacketData(negative, 0, 0);
                throw new AssertionError("negative scientific allocation accepted");
            } catch (IllegalArgumentException rejected) {
                check(rejected.getMessage().startsWith("Negative chunk section"), "negative rejected before allocation");
            }
        } finally { negative.release(); }
    }

    private static void assertRejected(RegistryFriendlyByteBuf wire, String label) {
        try {
            new ClientboundLevelChunkPacketData(wire, 0, 0);
            throw new AssertionError(label + " was accepted");
        } catch (RuntimeException expected) {
            check("Chunk Packet trying to allocate too much memory on read.".equals(expected.getMessage()), label);
        }
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }
}
