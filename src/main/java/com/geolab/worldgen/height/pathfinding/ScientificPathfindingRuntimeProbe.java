package com.geolab.worldgen.height.pathfinding;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.CollisionGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.border.WorldBorder;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.pathfinder.Node;
import net.minecraft.world.level.pathfinder.PathType;
import net.minecraft.world.level.pathfinder.PathTypeCache;
import net.minecraft.world.level.pathfinder.PathfindingContext;
import net.minecraft.world.level.pathfinder.FlyNodeEvaluator;
import net.minecraft.world.level.pathfinder.SwimNodeEvaluator;
import net.minecraft.world.level.pathfinder.WalkNodeEvaluator;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jspecify.annotations.Nullable;

/**
 * Disposable server-side probe for the transformed vanilla path classes.
 * It deliberately uses actual PathTypeCache/WalkNodeEvaluator/NodeEvaluator instances,
 * not a copy of their cache logic. Swim/Fly use the same full-coordinate key adapter;
 * their full evaluator traversal remains a follow-up fixture.
 */
public final class ScientificPathfindingRuntimeProbe {
    private ScientificPathfindingRuntimeProbe() {}

    /** Compatibility guard while the registry probe is switched to run(ServerLevel). */
    public static int run() {
        throw new IllegalStateException("Pathfinding probe requires the ordinary QA ServerLevel");
    }

    public static int run(ServerLevel ordinaryLevel) {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe"))
            throw new IllegalStateException("Pathfinding probe is QA-only");
        require(ordinaryLevel != null, "ordinary QA ServerLevel is required");
        require(ordinaryLevel.dimensionType().height() != TallWorldSpec.HEIGHT,
                "probe Mob must come from an ordinary-height ServerLevel");
        Mob mob = EntityTypes.PIG.create(ordinaryLevel, EntitySpawnReason.COMMAND);
        require(mob != null, "ordinary QA ServerLevel created a real Pig Mob");
        Fixture tall = new Fixture(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
        Fixture ordinary = new Fixture(-64, 384);
        BlockPos low = new BlockPos(-17, 0, -31);
        BlockPos high = new BlockPos(-17, 4096, -31);
        require(low.asLong() == high.asLong(), "pinned BlockPos packing reproduces the high-Y alias");

        int assertions = 1;
        PathTypeCache cache = new PathTypeCache();
        tall.put(low, Blocks.STONE.defaultBlockState());
        tall.put(high, Blocks.AIR.defaultBlockState());
        require(cache.getOrCompute(tall, low) == PathType.BLOCKED, "tall low path type"); assertions++;
        require(cache.getOrCompute(tall, high) == PathType.OPEN, "tall high path type is not an alias"); assertions++;
        tall.put(high, Blocks.STONE.defaultBlockState());
        cache.invalidate(high);
        require(cache.getOrCompute(tall, high) == PathType.BLOCKED, "scientific invalidate recomputes high Y"); assertions++;

        ordinary.put(low, Blocks.STONE.defaultBlockState());
        ordinary.put(high, Blocks.AIR.defaultBlockState());
        PathTypeCache vanilla = new PathTypeCache();
        require(vanilla.getOrCompute(ordinary, low) == PathType.BLOCKED, "ordinary low path type"); assertions++;
        require(vanilla.getOrCompute(ordinary, high) == PathType.BLOCKED, "ordinary packed-Y behavior remains vanilla"); assertions++;

        PathfindingContext context = artificialContext(tall, mob);
        ProbeWalk evaluator = new ProbeWalk();
        ScientificNodeEvaluatorAccess access = access(evaluator);
        access.geolab$setPathfindingContext(context);
        access.geolab$setPathfindingMob(mob);
        evaluator.configure();
        Node lowNode = evaluator.node(0, 0, 0);
        Node highNode = evaluator.node(0, 4096, 0);
        require(lowNode != highNode && lowNode.y == 0 && highNode.y == 4096,
                "transformed NodeEvaluator keeps full XYZ node keys"); assertions++;
        evaluator.done();
        access.geolab$setPathfindingContext(artificialContext(ordinary, mob));
        access.geolab$setPathfindingMob(mob);
        require(evaluator.node(0, 0, 0) == evaluator.node(0, 256, 0),
                "ordinary NodeEvaluator retains vanilla Y packing"); assertions++;
        assertions += verifyEvaluatorCaches(tall, ordinary, mob, ordinaryLevel.getPathTypeCache());
        return assertions;
    }

    private static int verifyEvaluatorCaches(Fixture tall, Fixture ordinary, Mob mob, PathTypeCache serverCache) {
        int assertions = 0;
        BlockPos low = new BlockPos(0, 0, 0), high = new BlockPos(0, 4096, 0);
        tall.put(low, Blocks.STONE.defaultBlockState());
        tall.put(high, Blocks.AIR.defaultBlockState());

        ProbeWalk walk = new ProbeWalk();
        configure(walk, artificialContext(tall, mob), mob);
        require(walk.cached(low.getX(), low.getY(), low.getZ()) == PathType.BLOCKED,
                "scientific Walk cache classifies low block"); assertions++;
        require(walk.cached(high.getX(), high.getY(), high.getZ()) == PathType.OPEN,
                "scientific Walk cache separates high Y"); assertions++;
        walk.done();
        tall.put(high, Blocks.STONE.defaultBlockState());
        serverCache.invalidate(high);
        configure(walk, artificialContext(tall, mob), mob);
        require(walk.cached(high.getX(), high.getY(), high.getZ()) == PathType.BLOCKED,
                "Walk cache is cleared by done before next search"); assertions++;

        tall.put(high, Blocks.WATER.defaultBlockState());
        ProbeSwim swim = new ProbeSwim();
        configure(swim, artificialContext(tall, mob), mob);
        require(swim.cached(low.getX(), low.getY(), low.getZ()) == PathType.BLOCKED,
                "scientific Swim cache classifies low block"); assertions++;
        require(swim.cached(high.getX(), high.getY(), high.getZ()) == PathType.WATER,
                "scientific Swim cache separates high Y"); assertions++;
        swim.done();
        tall.put(high, Blocks.STONE.defaultBlockState());
        serverCache.invalidate(high);
        configure(swim, artificialContext(tall, mob), mob);
        require(swim.cached(high.getX(), high.getY(), high.getZ()) == PathType.BLOCKED,
                "Swim cache is cleared by done before next search"); assertions++;

        tall.put(high, Blocks.AIR.defaultBlockState());
        ProbeFly fly = new ProbeFly();
        configure(fly, artificialContext(tall, mob), mob);
        require(fly.cached(low.getX(), low.getY(), low.getZ()) == PathType.BLOCKED,
                "scientific Fly cache classifies low block"); assertions++;
        require(fly.cached(high.getX(), high.getY(), high.getZ()) == PathType.OPEN,
                "scientific Fly cache separates high Y"); assertions++;
        fly.done();
        tall.put(high, Blocks.STONE.defaultBlockState());
        serverCache.invalidate(high);
        configure(fly, artificialContext(tall, mob), mob);
        require(fly.cached(high.getX(), high.getY(), high.getZ()) == PathType.BLOCKED,
                "Fly cache is cleared by done before next search"); assertions++;

        // Ordinary source remains packed-Y vanilla behavior for each consumer.
        require(ordinaryCachedWalk(ordinary, mob, low, high), "ordinary Walk cache keeps packed-Y alias"); assertions++;
        require(ordinaryCachedSwim(ordinary, mob, low, high), "ordinary Swim cache keeps packed-Y alias"); assertions++;
        require(ordinaryCachedFly(ordinary, mob, low, high), "ordinary Fly cache keeps packed-Y alias"); assertions++;
        return assertions;
    }

    private static boolean ordinaryCachedWalk(Fixture level, Mob mob, BlockPos low, BlockPos high) {
        level.put(low, Blocks.STONE.defaultBlockState()); level.put(high, Blocks.AIR.defaultBlockState());
        ProbeWalk evaluator = new ProbeWalk(); configure(evaluator, artificialContext(level, mob), mob);
        return evaluator.cached(low.getX(), low.getY(), low.getZ()) == evaluator.cached(high.getX(), high.getY(), high.getZ());
    }

    private static boolean ordinaryCachedSwim(Fixture level, Mob mob, BlockPos low, BlockPos high) {
        level.put(low, Blocks.STONE.defaultBlockState()); level.put(high, Blocks.WATER.defaultBlockState());
        ProbeSwim evaluator = new ProbeSwim(); configure(evaluator, artificialContext(level, mob), mob);
        return evaluator.cached(low.getX(), low.getY(), low.getZ()) == evaluator.cached(high.getX(), high.getY(), high.getZ());
    }

    private static boolean ordinaryCachedFly(Fixture level, Mob mob, BlockPos low, BlockPos high) {
        level.put(low, Blocks.STONE.defaultBlockState()); level.put(high, Blocks.AIR.defaultBlockState());
        ProbeFly evaluator = new ProbeFly(); configure(evaluator, artificialContext(level, mob), mob);
        return evaluator.cached(low.getX(), low.getY(), low.getZ()) == evaluator.cached(high.getX(), high.getY(), high.getZ());
    }

    private static void configure(Object evaluator, PathfindingContext context, Mob mob) {
        ScientificNodeEvaluatorAccess access = (ScientificNodeEvaluatorAccess) (Object) evaluator;
        access.geolab$setPathfindingContext(context);
        access.geolab$setPathfindingMob(mob);
        if (evaluator instanceof ProbeWalk walk) walk.configure();
        if (evaluator instanceof ProbeSwim swim) swim.configure();
        if (evaluator instanceof ProbeFly fly) fly.configure();
    }

    private static ScientificNodeEvaluatorAccess access(Object evaluator) {
        return (ScientificNodeEvaluatorAccess) (Object) evaluator;
    }

    /** The Mob is real; its ordinary ServerLevel cache is invoked against the artificial source. */
    private static PathfindingContext artificialContext(Fixture level, Mob mob) {
        return new PathfindingContext(level, mob);
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException("Scientific pathfinding probe: " + message);
    }

    private static final class Fixture implements CollisionGetter, ScientificPathfindingProbeSource {
        private final int minY, height;
        private final Map<BlockPos, BlockState> states = new HashMap<>();
        private final WorldBorder border = new WorldBorder();
        private Fixture(int minY, int height) { this.minY = minY; this.height = height; }
        private void put(BlockPos pos, BlockState state) { states.put(pos, state); }
        @Override public WorldBorder getWorldBorder() { return border; }
        @Override public @Nullable BlockGetter getChunkForCollisions(int x, int z) { return this; }
        @Override public List<VoxelShape> getEntityCollisions(@Nullable Entity source, AABB area) { return List.of(); }
        @Override public @Nullable BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return states.getOrDefault(pos, Blocks.AIR.defaultBlockState()); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
        @Override public int getMinY() { return minY; }
        @Override public int getHeight() { return height; }
    }

    private static final class ProbeWalk extends WalkNodeEvaluator {
        private void configure() { entityWidth = entityHeight = entityDepth = 1; }
        private Node node(int x, int y, int z) { return getNode(x, y, z); }
        private PathType cached(int x, int y, int z) { return getCachedPathType(x, y, z); }
    }

    private static final class ProbeSwim extends SwimNodeEvaluator {
        private ProbeSwim() { super(false); }
        private void configure() { entityWidth = entityHeight = entityDepth = 1; }
        private PathType cached(int x, int y, int z) { return getCachedBlockType(x, y, z); }
    }

    private static final class ProbeFly extends FlyNodeEvaluator {
        private void configure() { entityWidth = entityHeight = entityDepth = 1; }
        private PathType cached(int x, int y, int z) { return getCachedPathType(x, y, z); }
    }
}
