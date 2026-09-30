package com.geolab.worldgen.height.lighting;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.Objects;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LightChunk;
import net.minecraft.world.level.chunk.LightChunkGetter;
import net.minecraft.world.level.lighting.LightEngine;
import net.minecraft.world.phys.shapes.Shapes;

/** Scientific block-light consumer, through checks, decreases, increases and section storage. */
public final class ScientificBlockLightPipeline {
    @FunctionalInterface public interface StateSource { BlockState state(BlockPos pos); }
    @FunctionalInterface public interface EmissionSource { int emission(BlockPos pos, BlockState state); }

    private final TallBlockLightNodes nodes = new TallBlockLightNodes(TallWorldSpec.scientificBareRock());
    private final ScientificBlockLightStorage storage;
    private final StateSource states;
    private final EmissionSource emissions;

    public ScientificBlockLightPipeline(ScientificBlockLightStorage storage, StateSource states, EmissionSource emissions) {
        this.storage = Objects.requireNonNull(storage);
        this.states = Objects.requireNonNull(states);
        this.emissions = Objects.requireNonNull(emissions);
    }

    /** Deliberately requires the overworld and the registered scientific dimension type and exact bounds. */
    public static boolean scientific(BlockGetter level) {
        return level instanceof Level world
                && world.dimension().equals(Level.OVERWORLD)
                && world.dimensionTypeRegistration().is(ResourceKey.create(Registries.DIMENSION_TYPE,
                        Identifier.fromNamespaceAndPath("geolab", "scientific_tall_overworld")))
                && world.getMinY() == TallWorldSpec.MIN_Y
                && world.getHeight() == TallWorldSpec.HEIGHT;
    }

    public static boolean scientific(LightChunkGetter source) {
        BlockGetter level = source.getLevel();
        if (scientific(level)) return true;
        // An artificial LightChunkGetter is allowed only in the dedicated packaged-JAR
        // probe. It cannot redirect a real Level, and cannot open a tall save.
        return Boolean.getBoolean("geolab.tallRegistryProbe")
                && source instanceof ScientificBlockLightProbeSource
                && !(level instanceof Level)
                && level.getMinY() == TallWorldSpec.MIN_Y
                && level.getHeight() == TallWorldSpec.HEIGHT;
    }

    public static ScientificBlockLightPipeline forChunkSource(LightChunkGetter source, ScientificBlockLightStorage storage) {
        return new ScientificBlockLightPipeline(storage,
                pos -> {
                    LightChunk chunk = source.getChunkForLighting(pos.getX() >> 4, pos.getZ() >> 4);
                    return chunk == null ? Blocks.BEDROCK.defaultBlockState() : chunk.getBlockState(pos);
                },
                (pos, state) -> state.getLightEmission(source.getLevel(), pos));
    }

    public void check(BlockPos pos) {
        if (nodes.containsY(pos.getY())) nodes.check(pos);
    }
    public int visible(BlockPos pos) {
        return nodes.containsY(pos.getY()) ? storage.geolab$visible(nodes.node(pos)) : 0;
    }
    public boolean hasWork() { return nodes.hasWork() || storage.geolab$inconsistent(); }

    public void sources(LightChunk chunk) {
        if (chunk == null) return;
        chunk.findBlockLightSources((pos, state) -> {
            int emission = emissions.emission(pos, state);
            nodes.increase(nodes.node(pos), LightEngine.QueueEntry.increaseLightFromEmission(emission, empty(state)));
        });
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
            int current = storage.geolab$stored(from);
            int target = LightEngine.QueueEntry.getFromLevel(entry);
            if (LightEngine.QueueEntry.isIncreaseFromEmission(entry) && current < target) {
                storage.geolab$set(from, target);
                current = target;
            }
            if (current == target) increase(from, entry, current);
            count++;
        }
        storage.geolab$flush(engine);
        return count;
    }

    private void checkNode(TallBlockLightNodes.Node node) {
        if (!storage.geolab$stores(node)) return;
        BlockPos pos = node.blockPos();
        BlockState state = states.state(pos);
        int emitted = emission(node, pos, state);
        int old = storage.geolab$stored(node);
        if (emitted < old) {
            storage.geolab$set(node, 0);
            nodes.decrease(node, LightEngine.QueueEntry.decreaseAllDirections(old));
        } else {
            nodes.decrease(node, LightEngine.QueueEntry.decreaseAllDirections(1));
        }
        if (emitted > 0)
            nodes.increase(node, LightEngine.QueueEntry.increaseLightFromEmission(emitted, empty(state)));
    }

    private void increase(TallBlockLightNodes.Node from, long entry, int fromLevel) {
        BlockState fromState = null;
        for (Direction direction : Direction.values()) {
            if (!LightEngine.QueueEntry.shouldPropagateInDirection(entry, direction)) continue;
            TallBlockLightNodes.Node to = neighbor(from, direction);
            if (to == null || !storage.geolab$stores(to)) continue;
            int old = storage.geolab$stored(to);
            if (fromLevel - 1 <= old) continue;
            BlockState toState = states.state(to.blockPos());
            int newLevel = fromLevel - Math.max(1, toState.getLightDampening());
            if (newLevel <= old) continue;
            if (fromState == null)
                fromState = LightEngine.QueueEntry.isFromEmptyShape(entry)
                        ? Blocks.AIR.defaultBlockState() : states.state(from.blockPos());
            if (Shapes.faceShapeOccludes(LightEngine.getOcclusionShape(fromState, direction),
                    LightEngine.getOcclusionShape(toState, direction.getOpposite()))) continue;
            storage.geolab$set(to, newLevel);
            if (newLevel > 1)
                nodes.increase(to, LightEngine.QueueEntry.increaseSkipOneDirection(
                        newLevel, empty(toState), direction.getOpposite()));
        }
    }

    private void decrease(TallBlockLightNodes.Node from, long entry) {
        int oldFrom = LightEngine.QueueEntry.getFromLevel(entry);
        for (Direction direction : Direction.values()) {
            if (!LightEngine.QueueEntry.shouldPropagateInDirection(entry, direction)) continue;
            TallBlockLightNodes.Node to = neighbor(from, direction);
            if (to == null || !storage.geolab$stores(to)) continue;
            int old = storage.geolab$stored(to);
            if (old == 0) continue;
            if (old <= oldFrom - 1) {
                BlockPos pos = to.blockPos();
                BlockState state = states.state(pos);
                int emitted = emission(to, pos, state);
                storage.geolab$set(to, 0);
                if (emitted < old)
                    nodes.decrease(to, LightEngine.QueueEntry.decreaseSkipOneDirection(old, direction.getOpposite()));
                if (emitted > 0)
                    nodes.increase(to, LightEngine.QueueEntry.increaseLightFromEmission(emitted, empty(state)));
            } else {
                nodes.increase(to, LightEngine.QueueEntry.increaseOnlyOneDirection(old, false, direction.getOpposite()));
            }
        }
    }

    private int emission(TallBlockLightNodes.Node node, BlockPos pos, BlockState state) {
        int value = emissions.emission(pos, state);
        return value > 0 && storage.geolab$lightOn(node) ? value : 0;
    }

    private TallBlockLightNodes.Node neighbor(TallBlockLightNodes.Node from, Direction direction) {
        int y = from.y() + direction.getStepY();
        if (!nodes.containsY(y)) return null; // light-only halo at both build boundaries
        return nodes.offset(from, direction);
    }

    private static boolean empty(BlockState state) {
        return !state.canOcclude() || !state.useShapeForLightOcclusion();
    }
}
