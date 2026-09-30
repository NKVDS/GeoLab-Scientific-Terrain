package com.geolab.worldgen.height.collision;

import com.geolab.worldgen.height.TallWorldSpec;
import com.geolab.worldgen.height.lighting.ScientificBlockLightPipeline;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;

/**
 * Per-movement visited-set identity, not a replacement BlockPos wire/storage format.
 * The targeted native LongSets only add/clear identifiers, never decode them.
 * Each token is backed by an immutable full XYZ key and dies with the movement.
 */
public final class TallCollisionVisits {
    private record Position(int x, int y, int z) {}
    private static final class Context {
        private final Map<Position, Long> identities = new HashMap<>();
        private long next;
        long key(BlockPos pos) {
            return identities.computeIfAbsent(new Position(pos.getX(), pos.getY(), pos.getZ()), ignored -> ++next);
        }
    }
    private static final ThreadLocal<Context> ACTIVE = new ThreadLocal<>();
    private TallCollisionVisits() {}

    public static boolean scientific(BlockGetter level) {
        return ScientificBlockLightPipeline.scientific(level)
                || Boolean.getBoolean("geolab.tallRegistryProbe") && level instanceof TallCollisionProbeSource
                    && !(level instanceof Level) && level.getMinY() == TallWorldSpec.MIN_Y
                    && level.getHeight() == TallWorldSpec.HEIGHT;
    }

    public static <T> T withLevel(BlockGetter level, Supplier<T> action) {
        Context previous = ACTIVE.get();
        if (scientific(level)) ACTIVE.set(new Context());
        else ACTIVE.remove(); // An ordinary nested callback must not inherit a scientific context.
        try { return action.get(); }
        finally {
            if (previous == null) ACTIVE.remove();
            else ACTIVE.set(previous);
        }
    }

    public static boolean active() { return ACTIVE.get() != null; }

    /** Only call from visited LongSet producers, never where a long is later decoded. */
    public static long identity(BlockPos pos) {
        Context context = ACTIVE.get();
        return context == null ? pos.asLong() : context.key(pos);
    }
}
