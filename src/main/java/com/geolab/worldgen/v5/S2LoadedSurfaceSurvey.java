package com.geolab.worldgen.v5;

import java.util.EnumMap;
import java.util.List;
import java.util.Objects;
import java.util.function.IntFunction;

/** Bounded observations, not terrain generation, walkability or landform classification. */
public final class S2LoadedSurfaceSurvey {
    public static final int RADIUS = 32, SPACING = 8, MAX_SAMPLES = 81;
    public enum Kind { ROCK, DEBRIS, SNOW, OTHER, EMPTY }
    public record Surface(int y, Kind kind) { public Surface { Objects.requireNonNull(kind); } }
    public record Point(int x, int y, int z, Kind kind, long horizontalDistanceSquared) {}
    public record Result(List<Point> points, int loaded, int unavailable, int other, int empty) {
        public Result { points = List.copyOf(points); }
    }
    /** Null means unavailable: implementations must never load a chunk to answer. */
    @FunctionalInterface public interface LoadedReader { Surface read(int x, int z); }
    private S2LoadedSurfaceSurvey() {}

    public static Result survey(int originX, int originZ, LoadedReader reader) {
        Objects.requireNonNull(reader);
        if (Math.abs((long) originX) > 30_000_000 - RADIUS
                || Math.abs((long) originZ) > 30_000_000 - RADIUS)
            throw new IllegalArgumentException("Survey exceeds world support");
        var nearest = new EnumMap<Kind, Point>(Kind.class);
        int loaded = 0, unavailable = 0, other = 0, empty = 0;
        // Fixed ordering breaks equal-distance ties independently of hash-map order.
        for (int dz = -RADIUS; dz <= RADIUS; dz += SPACING)
            for (int dx = -RADIUS; dx <= RADIUS; dx += SPACING) {
                int x = originX + dx, z = originZ + dz;
                var surface = reader.read(x, z);
                if (surface == null) { unavailable++; continue; }
                loaded++;
                if (surface.kind() == Kind.OTHER) { other++; continue; }
                if (surface.kind() == Kind.EMPTY) { empty++; continue; }
                long distance = (long) dx * dx + (long) dz * dz;
                var old = nearest.get(surface.kind());
                if (old == null || distance < old.horizontalDistanceSquared())
                    nearest.put(surface.kind(), new Point(x, surface.y(), z, surface.kind(), distance));
            }
        return new Result(List.copyOf(nearest.values()), loaded, unavailable, other, empty);
    }

    /** Read the highest non-air block, so player structures/water never expose hidden rock. */
    public static Surface top(int minY, int maxY, IntFunction<Kind> block) {
        Objects.requireNonNull(block);
        long height = (long) maxY - minY + 1;
        if (height < 1 || height > 384) throw new IllegalArgumentException("Unsupported S2 survey height");
        for (int offset = (int) height - 1; offset >= 0; offset--) {
            int y = minY + offset;
            Kind kind = Objects.requireNonNull(block.apply(y));
            if (kind != Kind.EMPTY) return new Surface(y, kind);
        }
        return new Surface(minY, Kind.EMPTY);
    }
}
