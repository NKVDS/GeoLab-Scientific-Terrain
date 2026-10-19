package com.geolab.worldgen.height.lighting;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.ChunkSkyLightSources;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;

/** Scientific-only full-coordinate sky-light producer, queue, propagator and reader. */
public final class ScientificSkyLightPipeline {
    private final TallBlockLightNodes nodes = new TallBlockLightNodes(TallWorldSpec.scientificBareRock());
    private final ScientificSkyLightStorage storage;
    private final LightChunkGetter source;
    private final BlockGetter level;

    public ScientificSkyLightPipeline(ScientificSkyLightStorage storage, LightChunkGetter source) {
        this.storage = Objects.requireNonNull(storage);
        this.source = Objects.requireNonNull(source);
        this.level = source.getLevel();
    }

    public static ScientificSkyLightPipeline forSource(LightChunkGetter source, ScientificSkyLightStorage storage) {
        return new ScientificSkyLightPipeline(storage, source);
    }

    public void check(BlockPos pos) {
        if (nodes.containsY(pos.getY())) nodes.check(pos);
    }

    public int visible(BlockPos pos) {
        return nodes.containsY(pos.getY())
                ? storage.geolab$visibleSky(nodes.node(pos), TallWorldSpec.MAX_BLOCK_Y + 16) : 0;
    }

    public boolean hasWork() { return nodes.hasWork() || storage.geolab$inconsistentSky(); }

    /** Maintains the source column and the horizontal source boundary for one chunk. */
    public void sources(net.minecraft.world.level.ChunkPos pos) {
        sources(pos, false);
    }

    /** Engine entry point: even an absent center retains the original enable side effect. */
    public void enableAndSources(net.minecraft.world.level.ChunkPos pos) {
        sources(pos, true);
    }

    private void sources(net.minecraft.world.level.ChunkPos pos, boolean enableWhenMissing) {
        LightChunk center = source.getChunkForLighting(pos.x(), pos.z());
        if (center == null) {
            if (enableWhenMissing) enable(pos, true);
            return;
        }
        enable(pos, true);
        /*
         * This is intentionally the native SkyLightEngine source pass, but
         * with full-coordinate nodes.  The old maintainColumn shortcut was
         * tempting because it produced the same values for an empty chunk;
         * it was not equivalent for a pre-existing roof, however: it could
         * stop at an already-15 cell and it did not encode the exact DOWN /
         * horizontal source directions.  In particular, that loses lateral
         * ingress when the first source pass sees geometry already present.
         */
        ChunkSkyLightSources sources = center.getSkyLightSources();
        ChunkSkyLightSources northSources = skySources(pos.x(), pos.z() - 1);
        ChunkSkyLightSources southSources = skySources(pos.x(), pos.z() + 1);
        ChunkSkyLightSources westSources = skySources(pos.x() - 1, pos.z());
        ChunkSkyLightSources eastSources = skySources(pos.x() + 1, pos.z());
        // Capture each center column and each outer boundary exactly once.
        int[] heights = new int[256];
        int[] northEdge = new int[16], southEdge = new int[16];
        int[] westEdge = new int[16], eastEdge = new int[16];
        int highest = Integer.MIN_VALUE;
        for (int z = 0; z < 16; z++) for (int x = 0; x < 16; x++) {
            int height = sources.getLowestSourceY(x, z);
            heights[z * 16 + x] = height;
            highest = Math.max(highest, height);
        }
        for (int i = 0; i < 16; i++) {
            northEdge[i] = northSources.getLowestSourceY(i, 15);
            southEdge[i] = southSources.getLowestSourceY(i, 0);
            westEdge[i] = westSources.getLowestSourceY(15, i);
            eastEdge[i] = eastSources.getLowestSourceY(0, i);
        }
        int topSectionY = storage.geolab$topSectionY(
                nodes.node(new BlockPos(pos.getMinBlockX(), TallWorldSpec.MIN_Y, pos.getMinBlockZ())));
        int bottomSectionY = storage.geolab$bottomSectionY();
        int sectionMinX = pos.getMinBlockX();
        int sectionMinZ = pos.getMinBlockZ();
        for (int sectionY = topSectionY - 1; sectionY >= bottomSectionY; sectionY--) {
            int sectionMinY = sectionY << 4;
            // Native source propagation skips an absent layer; it does not
            // mistake an air gap for the end of all lower light data.
            if (!storage.geolab$storesSky(nodes.node(new BlockPos(sectionMinX, sectionMinY, sectionMinZ))))
                continue;
            int sectionMaxY = sectionMinY + 15;
            boolean filled = highest <= sectionMinY && storage.geolab$fillSkySourceSection(
                    net.minecraft.core.SectionPos.asLong(pos.x(), sectionY, pos.z()));
            boolean sourcesBelow = false;
            for (int localZ = 0; localZ < 16; localZ++) {
                for (int localX = 0; localX < 16; localX++) {
                    int index = localZ * 16 + localX;
                    int lowest = heights[index];
                    if (lowest > sectionMaxY) continue;
                    TallBlockLightNodes.Node sectionNode = nodes.node(
                            new BlockPos(sectionMinX + localX, sectionMinY, sectionMinZ + localZ));
                    if (!storage.geolab$storesSky(sectionNode)) continue;
                    int northLowest = localZ == 0
                            ? northEdge[localX] : heights[index - 16];
                    int southLowest = localZ == 15
                            ? southEdge[localX] : heights[index + 16];
                    int westLowest = localX == 0
                            ? westEdge[localZ] : heights[index - 1];
                    int eastLowest = localX == 15
                            ? eastEdge[localZ] : heights[index + 1];
                    int sourceMinY = Math.max(sectionMinY, lowest);
                    // Partial layers keep the original exact voxel write fallback.
                    if (!filled) for (int y = sectionMaxY; y >= sourceMinY; y--) {
                        TallBlockLightNodes.Node node = nodes.node(
                                new BlockPos(sectionMinX + localX, y, sectionMinZ + localZ));
                        if (!storage.geolab$storesSky(node)) continue;
                        storage.geolab$setSky(node, 15);
                    }
                    int neighborLowest = Math.max(Math.max(northLowest, southLowest),
                            Math.max(westLowest, eastLowest));
                    for (int y = firstSourceEventY(sectionMinY, sectionMaxY, lowest, neighborLowest);
                            y >= sourceMinY; y--) {
                        TallBlockLightNodes.Node node = nodes.node(
                                new BlockPos(sectionMinX + localX, y, sectionMinZ + localZ));
                        if (!filled && !storage.geolab$storesSky(node)) continue;
                        nodes.increase(node, LightEngine.QueueEntry.increaseSkySourceInDirections(
                                y == lowest, y < northLowest, y < southLowest,
                                y < westLowest, y < eastLowest));
                    }
                    if (lowest < sectionMinY) sourcesBelow = true;
                }
            }
            if (!sourcesBelow) break;
        }
    }

    // Events are the horizontal ingress interval plus its optional source bottom.
    // Guard before subtracting: NEGATIVE_INFINITY - 1 would wrap to MAX_VALUE.
    static int firstSourceEventY(int sectionMinY, int sectionMaxY, int lowest, int neighborLowest) {
        int sourceMinY = Math.max(sectionMinY, lowest);
        if (sourceMinY > sectionMaxY) return Integer.MIN_VALUE;
        if (neighborLowest > sourceMinY) return Math.min(sectionMaxY, neighborLowest - 1);
        return sourceMinY == lowest ? lowest : Integer.MIN_VALUE;
    }

    private ChunkSkyLightSources skySources(int chunkX, int chunkZ) {
        LightChunk chunk = source.getChunkForLighting(chunkX, chunkZ);
        return chunk == null ? new ChunkSkyLightSources(level) : chunk.getSkyLightSources();
    }

    public void enable(net.minecraft.world.level.ChunkPos pos, boolean enabled) {
        TallBlockLightNodes.Node anchor = nodes.node(new BlockPos(pos.getMinBlockX(), TallWorldSpec.MIN_Y, pos.getMinBlockZ()));
        storage.geolab$enableSky(anchor, enabled);
        if (!enabled) return;
        LightChunk chunk = source.getChunkForLighting(pos.x(), pos.z());
        if (chunk == null) return;
        int highestNonSourceY = chunk.getSkyLightSources().getHighestLowestSourceY() - 1;
        int lowestFullySourceSectionY = Math.floorDiv(highestNonSourceY, 16) + 1;
        int topSectionY = storage.geolab$topSectionY(anchor);
        int bottomSectionY = Math.max(storage.geolab$bottomSectionY(), lowestFullySourceSectionY);
        for (int sectionY = topSectionY - 1; sectionY >= bottomSectionY; sectionY--) {
            storage.geolab$fillSkyIfEmpty(net.minecraft.core.SectionPos.asLong(pos.x(), sectionY, pos.z()));
        }
    }

    public int run(LightEngine<?, ?> engine) {
        TallBlockLightNodes.Node checked;
        while ((checked = nodes.pollCheck()) != null) checkNode(checked);
        int count = 0;
        TallBlockLightNodes.Propagation propagation;
        while ((propagation = nodes.pollDecrease()) != null) {
            decrease(propagation.node(), propagation.entry());
            count++;
        }
        while ((propagation = nodes.pollIncrease()) != null) {
            TallBlockLightNodes.Node from = propagation.node();
            long entry = propagation.entry();
            int current = storage.geolab$storedSky(from);
            int target = LightEngine.QueueEntry.getFromLevel(entry);
            if (LightEngine.QueueEntry.isIncreaseFromEmission(entry) && current < target) {
                storage.geolab$setSky(from, target);
                current = target;
            }
            if (current == target) increase(from, entry, current);
            count++;
        }
        storage.geolab$flushSky(engine);
        return count;
    }

    private void checkNode(TallBlockLightNodes.Node node) {
        int lowest = storage.geolab$lightOnSky(node) ? lowest(node.x(), node.z()) : Integer.MAX_VALUE;
        if (lowest != Integer.MAX_VALUE) maintainColumn(node.x(), node.z(), lowest);
        if (!storage.geolab$storesSky(node)) return;
        int old = storage.geolab$storedSky(node);
        if (node.y() >= lowest) {
            nodes.decrease(node, LightEngine.QueueEntry.decreaseSkipOneDirection(15, Direction.UP));
            nodes.increase(node, LightEngine.QueueEntry.increaseSkipOneDirection(15, false, Direction.UP));
        } else if (old > 0) {
            storage.geolab$setSky(node, 0);
            nodes.decrease(node, LightEngine.QueueEntry.decreaseAllDirections(old));
        } else {
            nodes.decrease(node, LightEngine.QueueEntry.decreaseAllDirections(1));
        }
    }

    private void maintainColumn(int x, int z, int lowest) {
        int bottomSection = storage.geolab$bottomSectionY();
        int bottomY = bottomSection << 4;
        if (lowest > bottomY) {
            int startY = lowest - 1;
            removeSources:
            for (int sectionY = startY >> 4; storage.geolab$hasLightDataAtOrBelow(sectionY); sectionY--) {
                if (sectionY < bottomSection) break;
                int sectionBottom = sectionY << 4;
                int sectionTop = sectionBottom + 15;
                for (int y = Math.min(sectionTop, startY); y >= sectionBottom; y--) {
                    TallBlockLightNodes.Node node = nodes.node(new BlockPos(x, y, z));
                    if (!storage.geolab$storesSky(node)) continue;
                    // Native removeSourcesBelow stops the complete downward
                    // scan at the first non-source cell.  Continuing with a
                    // lower section would erase an unrelated source column
                    // below a pre-existing roof.
                    // Only terminate removal; the separate addSourcesAbove
                    // phase below still has to run, as in native checkNode.
                    if (storage.geolab$storedSky(node) != 15) break removeSources;
                    storage.geolab$setSky(node, 0);
                    nodes.decrease(node, y == lowest - 1
                        ? LightEngine.QueueEntry.decreaseAllDirections(15)
                        : LightEngine.QueueEntry.decreaseSkipOneDirection(15, Direction.UP));
                }
            }
        }
        int sx = x >> 4, sz = z >> 4;
        int north = lowest(x, z - 1, Integer.MIN_VALUE), south = lowest(x, z + 1, Integer.MIN_VALUE);
        int west = lowest(x - 1, z, Integer.MIN_VALUE), east = lowest(x + 1, z, Integer.MIN_VALUE);
        int neighborLowest = Math.max(Math.max(north, south), Math.max(west, east));
        int topSection = storage.geolab$topSectionY(nodes.node(new BlockPos(x, bottomY, z)));
        int startY = Math.max(lowest, bottomY);
        for (int sectionY = Math.floorDiv(startY, 16); sectionY < topSection; sectionY++) {
            long section = net.minecraft.core.SectionPos.asLong(sx, sectionY, sz);
            if (storage.geolab$isAboveData(section)) break;
            int sectionBottom = sectionY << 4;
            int sectionMax = sectionBottom + 15;
            for (int y = Math.max(sectionBottom, startY); y <= sectionMax; y++) {
                TallBlockLightNodes.Node node = nodes.node(new BlockPos(x, y, z));
                if (!storage.geolab$storesSky(node)) continue;
                if (storage.geolab$storedSky(node) == 15) return;
                storage.geolab$setSky(node, 15);
                if (y < neighborLowest || y == lowest) {
                    nodes.increase(node, LightEngine.QueueEntry.increaseSkipOneDirection(15, false, Direction.UP));
                }
            }
        }
    }

    private void increase(TallBlockLightNodes.Node from, long entry, int fromLevel) {
        BlockState fromState = null;
        int emptySectionsBelow = countEmptySectionsBelow(from);
        for (Direction direction : Direction.values()) {
            if (!LightEngine.QueueEntry.shouldPropagateInDirection(entry, direction)) continue;
            TallBlockLightNodes.Node to = neighbor(from, direction);
            if (to == null || !storage.geolab$storesSky(to)) continue;
            int old = storage.geolab$storedSky(to);
            if (fromLevel - 1 <= old) continue;
            BlockState toState = state(to.blockPos());
            int level = fromLevel - Math.max(1, toState.getLightDampening());
            if (level <= old) continue;
            if (fromState == null) fromState = LightEngine.QueueEntry.isFromEmptyShape(entry)
                    ? Blocks.AIR.defaultBlockState() : state(from.blockPos());
            if (Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(fromState, direction),
                    LightEngine.getOcclusionShape(toState, direction.getOpposite()))) continue;
            storage.geolab$setSky(to, level);
            if (level > 1) nodes.increase(to,
                    LightEngine.QueueEntry.increaseSkipOneDirection(level, empty(toState), direction.getOpposite()));
            propagateFromEmptySections(to, direction, level, true, emptySectionsBelow);
        }
    }

    private void decrease(TallBlockLightNodes.Node from, long entry) {
        int oldFrom = LightEngine.QueueEntry.getFromLevel(entry);
        int emptySectionsBelow = countEmptySectionsBelow(from);
        for (Direction direction : Direction.values()) {
            if (!LightEngine.QueueEntry.shouldPropagateInDirection(entry, direction)) continue;
            TallBlockLightNodes.Node to = neighbor(from, direction);
            if (to == null || !storage.geolab$storesSky(to)) continue;
            int old = storage.geolab$storedSky(to);
            if (old == 0) continue;
            if (old <= oldFrom - 1) {
                storage.geolab$setSky(to, 0);
                nodes.decrease(to, LightEngine.QueueEntry.decreaseSkipOneDirection(old, direction.getOpposite()));
                propagateFromEmptySections(to, direction, old, false, emptySectionsBelow);
            } else {
                nodes.increase(to, LightEngine.QueueEntry.increaseOnlyOneDirection(old, false, direction.getOpposite()));
            }
        }
    }

    private int countEmptySectionsBelow(TallBlockLightNodes.Node node) {
        if (node.localY() != 0) return 0;
        if (node.localX() != 0 && node.localX() != 15 && node.localZ() != 0 && node.localZ() != 15) return 0;
        int sectionY = node.y() >> 4;
        int empty = 0;
        while (!storage.geolab$storesSky(new TallBlockLightNodes.Node(node.x(), (sectionY - empty - 1) << 4, node.z()))
                && storage.geolab$hasLightDataAtOrBelow(sectionY - empty - 1)) empty++;
        return empty;
    }

    private void propagateFromEmptySections(TallBlockLightNodes.Node to, Direction direction,
            int level, boolean increasing, int emptySectionsBelow) {
        if (emptySectionsBelow == 0 || !crossedSectionEdge(direction, to.localX(), to.localZ())) return;
        int sectionY = (to.y() >> 4) - 1;
        int bottomSectionY = sectionY - emptySectionsBelow + 1;
        while (sectionY >= bottomSectionY) {
            TallBlockLightNodes.Node probe = new TallBlockLightNodes.Node(to.x(), sectionY << 4, to.z());
            if (!storage.geolab$storesSky(probe)) { sectionY--; continue; }
            int sectionMinY = sectionY << 4;
            for (int localY = 15; localY >= 0; localY--) {
                TallBlockLightNodes.Node node = new TallBlockLightNodes.Node(to.x(), sectionMinY + localY, to.z());
                if (increasing) {
                    storage.geolab$setSky(node, level);
                    if (level > 1) nodes.increase(node,
                            LightEngine.QueueEntry.increaseSkipOneDirection(level, true, direction.getOpposite()));
                } else {
                    storage.geolab$setSky(node, 0);
                    nodes.decrease(node,
                            LightEngine.QueueEntry.decreaseSkipOneDirection(level, direction.getOpposite()));
                }
            }
            sectionY--;
        }
    }

    private static boolean crossedSectionEdge(Direction direction, int localX, int localZ) {
        return switch (direction) {
            case NORTH -> localZ == 15;
            case SOUTH -> localZ == 0;
            case WEST -> localX == 15;
            case EAST -> localX == 0;
            default -> false;
        };
    }

    private BlockState state(BlockPos pos) {
        LightChunk chunk = source.getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
        return chunk == null ? Blocks.BEDROCK.defaultBlockState() : chunk.getBlockState(pos);
    }

    private int lowest(int x, int z) {
        return lowest(x, z, Integer.MAX_VALUE);
    }

    private int lowest(int x, int z, int defaultValue) {
        LightChunk chunk = source.getChunkForLighting(x >> 4, z >> 4);
        if (chunk == null) return defaultValue;
        return chunk.getSkyLightSources().getLowestSourceY(x & 15, z & 15);
    }

    private TallBlockLightNodes.Node neighbor(TallBlockLightNodes.Node from, Direction direction) {
        int y = from.y() + direction.getStepY();
        return nodes.containsY(y) ? nodes.offset(from, direction) : null;
    }

    private static boolean empty(BlockState state) {
        return !state.canOcclude() || !state.useShapeForLightOcclusion();
    }
}
