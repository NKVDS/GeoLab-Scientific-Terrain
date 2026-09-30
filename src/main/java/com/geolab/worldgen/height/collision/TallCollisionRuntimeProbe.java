package com.geolab.worldgen.height.collision;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** Real BlockGetter traversal with a scoped artificial source; no entity/world creation. */
public final class TallCollisionRuntimeProbe {
    private static final class Fixture implements BlockGetter, TallCollisionProbeSource {
        private final int minY, height;
        private Fixture(int minY, int height) { this.minY = minY; this.height = height; }
        @Override public int getMinY() { return minY; }
        @Override public int getHeight() { return height; }
        @Override public BlockEntity getBlockEntity(BlockPos pos) { return null; }
        @Override public BlockState getBlockState(BlockPos pos) { return Blocks.AIR.defaultBlockState(); }
        @Override public FluidState getFluidState(BlockPos pos) { return getBlockState(pos).getFluidState(); }
    }
    private int assertions;
    private TallCollisionRuntimeProbe() {}

    public static int run() {
        if (!Boolean.getBoolean("geolab.tallRegistryProbe")) throw new IllegalStateException("Collision probe is QA-only");
        TallCollisionRuntimeProbe test = new TallCollisionRuntimeProbe();
        test.verify();
        return test.assertions;
    }

    private void verify() {
        Fixture high = new Fixture(TallWorldSpec.MIN_Y, TallWorldSpec.HEIGHT);
        Fixture ordinary = new Fixture(-64, 384);
        BlockPos low = new BlockPos(-17, 0, -31), upper = low.above(4096);
        check(low.asLong() == upper.asLong(), "Fixture reproduces unmodified vanilla packed-Y alias");
        TallCollisionVisits.withLevel(high, () -> {
            long a = TallCollisionVisits.identity(low), b = TallCollisionVisits.identity(upper);
            check(a != b && a == TallCollisionVisits.identity(low), "Full XYZ tokens are unique and stable within movement");
            BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(-17, 0, -31);
            check(TallCollisionVisits.identity(mutable) == a, "Mutable input is copied into a value key");
            mutable.setY(4096);
            check(TallCollisionVisits.identity(mutable) == b, "Mutating an input does not mutate a stored key");
            TallCollisionVisits.withLevel(ordinary, () -> {
                check(!TallCollisionVisits.active(), "Ordinary nested traversal masks scientific scope");
                check(TallCollisionVisits.identity(low) == low.asLong(), "Ordinary identity remains byte-for-byte vanilla");
                return null;
            });
            check(TallCollisionVisits.identity(low) == a, "Outer movement context is restored");
            return null;
        });
        check(!TallCollisionVisits.active(), "Movement context is cleaned up");
        try {
            TallCollisionVisits.withLevel(high, () -> { throw new IllegalArgumentException("probe"); });
        } catch (IllegalArgumentException expected) { check(!TallCollisionVisits.active(), "Exception also cleans up movement context"); }

        for (int[] range : new int[][] {{0, 4096}, {-2048, 2048}, {2047, 6143}}) {
            Vec3 from = new Vec3(-16.5, range[0] + 0.5, -30.5);
            Vec3 to = new Vec3(-16.5, range[1] + 0.5, -30.5);
            List<BlockPos> legacy = sweep(from, to);
            List<BlockPos> full = TallCollisionVisits.withLevel(high, () -> sweep(from, to));
            BlockPos first = BlockPos.containing(from), last = BlockPos.containing(to);
            check(full.contains(first) && full.contains(last), "Actual sweep keeps both ends 4096 blocks apart");
            check(new HashSet<>(full).size() == full.size(), "Actual traversal still deduplicates identical positions");
            check(full.size() > legacy.size(), "Probe detects the actual native long-key loss rather than just helper behavior");
        }
        Vec3 from = new Vec3(4.5, -31.5, -4.5), to = new Vec3(8.5, 12.5, 3.5);
        List<BlockPos> reference = sweep(from, to);
        check(reference.equals(TallCollisionVisits.withLevel(ordinary, () -> sweep(from, to))), "Ordinary callback order is unchanged");
        check(reference.equals(TallCollisionVisits.withLevel(high, () -> sweep(from, to))), "Scientific path preserves native geometry/order in the old range");
        boolean stopped = TallCollisionVisits.withLevel(high, () -> BlockGetter.forEachBlockIntersectedBetween(
                from, to, box(to), (pos, iteration) -> false));
        check(!stopped, "Visitor early termination remains intact");
    }

    private static List<BlockPos> sweep(Vec3 from, Vec3 to) {
        List<BlockPos> result = new ArrayList<>();
        BlockGetter.forEachBlockIntersectedBetween(from, to, box(to), (pos, iteration) -> {
            result.add(pos.immutable());
            return true;
        });
        return result;
    }
    private static AABB box(Vec3 center) {
        return new AABB(center.x - 0.3, center.y - 0.3, center.z - 0.3,
                center.x + 0.3, center.y + 0.3, center.z + 0.3);
    }
    private void check(boolean value, String message) {
        if (!value) throw new IllegalStateException("Collision probe: " + message);
        assertions++;
    }
}
