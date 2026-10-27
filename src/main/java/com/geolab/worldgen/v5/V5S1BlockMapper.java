package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** G2 reads a frozen field; it never replays G1 per block or chunk. */
public final class V5S1BlockMapper {
    private V5S1BlockMapper() {}

    public static V5S1BlockColumn column(V5S1Scene scene, int blockX, int blockZ) {
        var physical = scene.reconstruction().finalField().sample(blockX, blockZ);
        double rock = physical.bedrockYMetres(), surface = physical.surfaceYMetres();
        int top = (int) Math.floor(surface);
        return new V5S1BlockColumn(blockX, blockZ, (int) Math.floor(rock), top, surface - top,
                scene.snow().layers(blockX, blockZ), V5S1Lithology.at(scene.request().seed(), blockX, blockZ));
    }

    /** Maps the centred Minecraft plane onto the exact finite metre-grid support. */
    public static Optional<V5S1BlockColumn> worldColumn(V5S1Scene scene, int worldX, int worldZ) {
        int maxX = extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int maxZ = extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        int minWorldX = -maxX / 2;
        int minWorldZ = -maxZ / 2;
        int localX = worldX - minWorldX;
        int localZ = worldZ - minWorldZ;
        if (localX < 0 || localX > maxX || localZ < 0 || localZ > maxZ) return Optional.empty();
        return Optional.of(column(scene, localX, localZ));
    }

    static int extentBlocks(int nodeCount, double cellSizeMetres) {
        return (int) ((nodeCount - 1) * cellSizeMetres);
    }

    public static List<V5S1BlockColumn> map(V5S1Scene scene) {
        List<V5S1BlockColumn> result = new ArrayList<>();
        int maxX = extentBlocks(scene.request().width(), scene.request().cellSizeMetres());
        int maxZ = extentBlocks(scene.request().depth(), scene.request().cellSizeMetres());
        for (int z = 0; z <= maxZ; z++) for (int x = 0; x <= maxX; x++) result.add(column(scene, x, z));
        return List.copyOf(result);
    }

}
