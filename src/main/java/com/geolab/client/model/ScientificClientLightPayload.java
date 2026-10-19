package com.geolab.client.model;

import java.util.BitSet;
import java.util.List;
import net.minecraft.core.SectionPos;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.lighting.LevelLightEngine;

/** Private queued snapshot: never retains the packet, its lists, masks or byte arrays. */
public final class ScientificClientLightPayload {
    private final BitSet skyMask;
    private final BitSet emptySkyMask;
    private final BitSet blockMask;
    private final BitSet emptyBlockMask;
    private final DataLayer[] skyUpdates;
    private final DataLayer[] blockUpdates;

    private ScientificClientLightPayload(ClientboundLightUpdatePacketData packet) {
        skyMask = (BitSet) packet.getSkyYMask().clone();
        emptySkyMask = (BitSet) packet.getEmptySkyYMask().clone();
        blockMask = (BitSet) packet.getBlockYMask().clone();
        emptyBlockMask = (BitSet) packet.getEmptyBlockYMask().clone();
        skyUpdates = captureUpdates(packet.getSkyUpdates());
        blockUpdates = captureUpdates(packet.getBlockUpdates());
    }

    /** Unusual/malformed inputs retain native deferred validation through the caller's fallback. */
    public static ScientificClientLightPayload capture(ClientboundLightUpdatePacketData packet) {
        if (!valid(packet.getSkyYMask(), packet.getSkyUpdates())
                || !valid(packet.getBlockYMask(), packet.getBlockUpdates())) return null;
        return new ScientificClientLightPayload(packet);
    }

    private static boolean valid(BitSet mask, List<byte[]> updates) {
        if (mask.cardinality() != updates.size()) return false;
        for (byte[] update : updates) if (update == null || update.length != 2048) return false;
        return true;
    }

    private static DataLayer[] captureUpdates(List<byte[]> updates) {
        DataLayer[] layers = new DataLayer[updates.size()];
        for (int i = 0; i < layers.length; i++) {
            byte[] bytes = updates.get(i);
            layers[i] = ScientificClientLightData.compactFullBrightness(bytes, true)
                    ? new DataLayer(15) : new DataLayer(bytes.clone());
        }
        return layers;
    }

    @FunctionalInterface
    public interface Rebuild {
        void mark(int x, int y, int z);
    }

    /** Rehydrate only while draining, so native listeners observe the exact packet shape. */
    public ClientboundLightUpdatePacketData nativeData(int x, int z, LevelLightEngine engine) {
        var none = new BitSet();
        var data = new ClientboundLightUpdatePacketData(new ChunkPos(x, z), engine, none, none);
        data.getSkyYMask().or(skyMask);
        data.getEmptySkyYMask().or(emptySkyMask);
        data.getBlockYMask().or(blockMask);
        data.getEmptyBlockYMask().or(emptyBlockMask);
        for (var layer : skyUpdates) data.getSkyUpdates().add(layer.copy().getData());
        for (var layer : blockUpdates) data.getBlockUpdates().add(layer.copy().getData());
        return data;
    }

    public void apply(int x, int z, LevelLightEngine engine, boolean scheduleRebuild, Rebuild rebuild) {
        applySections(x, z, engine, LightLayer.SKY, skyMask, emptySkyMask, skyUpdates, scheduleRebuild, rebuild);
        applySections(x, z, engine, LightLayer.BLOCK, blockMask, emptyBlockMask, blockUpdates, scheduleRebuild, rebuild);
        engine.setLightEnabled(new ChunkPos(x, z), true);
    }

    private static void applySections(int x, int z, LevelLightEngine engine, LightLayer layer,
            BitSet mask, BitSet emptyMask, DataLayer[] updates, boolean scheduleRebuild, Rebuild rebuild) {
        int updateIndex = 0;
        for (int sectionIndex = 0; sectionIndex < engine.getLightSectionCount(); sectionIndex++) {
            int sectionY = engine.getMinLightSection() + sectionIndex;
            boolean haveData = mask.get(sectionIndex);
            boolean haveEmpty = emptyMask.get(sectionIndex);
            if (haveData || haveEmpty) {
                // Keep the snapshot private even if engine code later mutates its queued layer.
                DataLayer data = haveData ? updates[updateIndex++].copy() : new DataLayer();
                engine.queueSectionData(layer, SectionPos.of(x, sectionY, z), data);
                if (scheduleRebuild) rebuild.mark(x, sectionY, z);
            }
        }
    }
}
