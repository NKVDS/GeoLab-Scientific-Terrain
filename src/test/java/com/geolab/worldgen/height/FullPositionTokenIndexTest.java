package com.geolab.worldgen.height;

import net.minecraft.core.BlockPos;

/** Data-structure coverage only; does not claim a client renderer/prediction runtime. */
public final class FullPositionTokenIndexTest {
    private static int assertions;
    public static void main(String[] args) {
        FullPositionTokenIndex index = new FullPositionTokenIndex();
        BlockPos a = new BlockPos(-29_999_999, 0, 29_999_999), b = a.above(4096);
        check(a.asLong() == b.asLong(), "native alias fixture");
        long ka = index.retain(a), kb = index.retain(b);
        check(ka != kb && index.size() == 2, "distinct XYZ slots");
        check(index.resolve(ka).equals(a) && index.resolve(kb).equals(b), "lossless reverse lookup");
        check(index.retain(a) == ka && index.size() == 2, "multiple owners share a stable position token");
        for (int y : new int[] {-2048, -1, 2047, 2048, 6143}) {
            BlockPos pos = new BlockPos(-17, y, 31);
            check(index.resolve(index.retain(pos)).equals(pos), "height boundary round trip");
        }
        int before = index.size();
        check(index.find(new BlockPos(7, 7, 7)) == FullPositionTokenIndex.ABSENT && index.size() == before,
                "unknown lookups do not allocate");
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos(1, 2, 3);
        long km = index.retain(mutable);
        mutable.setY(4098);
        check(index.resolve(km).equals(new BlockPos(1, 2, 3)), "stored key is immutable");
        check(index.remove(ka).equals(a) && index.find(a) == FullPositionTokenIndex.ABSENT, "remove both directions");
        check(index.resolve(kb).equals(b), "removing low position leaves high sibling intact");
        long replacement = index.retain(a);
        check(replacement != ka, "retired tokens never resolve to a later position");
        index.release(a);
        index.release(a);
        check(index.find(a) == FullPositionTokenIndex.ABSENT, "release is idempotent");
        try { index.resolve(ka); throw new AssertionError("stale token accepted"); }
        catch (IllegalStateException expected) { assertions++; }
        System.out.println("FULL_POSITION_TOKEN_INDEX_OK assertions=" + assertions + " scope=data_structure_only client_runtime=unverified");
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); assertions++; }
}
