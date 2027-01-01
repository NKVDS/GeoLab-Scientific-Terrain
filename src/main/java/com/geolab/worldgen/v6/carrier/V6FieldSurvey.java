// SPDX-License-Identifier: AGPL-3.0-only
package com.geolab.worldgen.v6.carrier;

import com.geolab.GeoLab;
import com.geolab.worldgen.v6.core.V6PipelineEngine;
import com.geolab.worldgen.v6.modules.alpine.AlpineInterpretation;
import java.util.Map;
import java.util.WeakHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Optional, read-only player observations. Never request a chunk load on behalf of a client. */
public final class V6FieldSurvey {
    private static final Map<ServerPlayer, Integer> lastTick = new WeakHashMap<>();
    private V6FieldSurvey() {}

    public record Query(int serial, BlockPos ground, BlockPos sight) implements CustomPacketPayload {
        public static final Type<Query> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GeoLab.MODID, "field_query"));
        static final StreamCodec<FriendlyByteBuf, Query> CODEC = CustomPacketPayload.codec(
                (p, b) -> {
                    b.writeInt(p.serial);
                    b.writeNullable(p.ground, (buf, pos) -> buf.writeBlockPos(pos));
                    b.writeNullable(p.sight, (buf, pos) -> buf.writeBlockPos(pos));
                }, b -> new Query(b.readInt(), b.readNullable(buf -> buf.readBlockPos()),
                        b.readNullable(buf -> buf.readBlockPos())));
        @Override public Type<Query> type() { return TYPE; }
    }

    public record Reading(int serial, String ground, String groundInfo, String sight, String sightInfo)
            implements CustomPacketPayload {
        public static final Type<Reading> TYPE = new Type<>(Identifier.fromNamespaceAndPath(GeoLab.MODID, "field_reading"));
        static final StreamCodec<FriendlyByteBuf, Reading> CODEC = CustomPacketPayload.codec(
                (p,b) -> {
                    b.writeInt(p.serial);
                    b.writeUtf(p.ground, 256);
                    b.writeUtf(p.groundInfo, 384);
                    b.writeUtf(p.sight, 256);
                    b.writeUtf(p.sightInfo, 384);
                }, b -> new Reading(b.readInt(), b.readUtf(256), b.readUtf(384), b.readUtf(256), b.readUtf(384)));
        @Override public Type<Reading> type() { return TYPE; }
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToServer(Query.TYPE, Query.CODEC, V6FieldSurvey::observe)
                .playToClient(Reading.TYPE, Reading.CODEC);
    }

    private record Result(String title, String detail) {}

    private static void observe(Query request, IPayloadContext context) {
        if (!(context.player() instanceof ServerPlayer player) || !player.connection.hasChannel(Reading.TYPE)) return;
        if (player.level().dimension() != Level.OVERWORLD
                || !(player.level().getChunkSource().getGenerator() instanceof V6ChunkGenerator generator)) return;
        if (player.tickCount - lastTick.getOrDefault(player, -100) < 3) return;
        lastTick.put(player, player.tickCount);
        var engine = generator.pipelineEngine().orElse(null);
        if (engine == null) return;
        var a = read(player, engine, request.ground);
        var b = read(player, engine, request.sight);
        PacketDistributor.sendToPlayer(player, new Reading(request.serial, a.title, a.detail, b.title, b.detail));
    }

    private static Result read(ServerPlayer player, V6PipelineEngine engine, BlockPos pos) {
        if (pos == null) return new Result("未命中", "");
        var level = player.level();
        var chunk = level.getChunkSource().getChunkNow(pos.getX() >> 4, pos.getZ() >> 4);
        if (chunk == null || !level.isInsideBuildHeight(pos.getY())) return new Result("超出调查范围", "");
        boolean beneath = Math.abs(player.getBlockX() - pos.getX()) <= 1 && Math.abs(player.getBlockZ() - pos.getZ()) <= 1
                && pos.getY() < player.getY() && pos.getY() == chunk.getHeight(
                        net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE, pos.getX() & 15, pos.getZ() & 15);
        if (!beneath && !pos.closerToCenterThan(player.getEyePosition(), 132)) {
            return new Result("超出调查范围", "");
        }
        var state = level.getBlockState(pos);
        if (state.isAir()) return new Result("空气", "");
        int x = pos.getX(), z = pos.getZ(), y = pos.getY();
        var col = engine.projectColumn(x, z);
        var expected = col.materialAt(y, engine.fieldBusForBlock(x, z), V6BlockPalette.INSTANCE);
        var data = AlpineInterpretation.inspect(engine, col, y);
        String layer = state.getBlock() == expected.getBlock() ? data.layer() : "与生成层不同";
        return new Result(data.host() + " · " + layer, data.detail());
    }
}
