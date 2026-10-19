package com.geolab.worldgen.natural;

import com.geolab.worldgen.DedicatedRockBlockStates;
import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.Objects;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.PalettedContainerFactory;

/**
 * Detached rock-only QA realization. Owns a fresh section, never a live chunk;
 * partial substrate, cover, water, light and chunk publication are unsupported.
 */
public final class StratifiedNativeRockSection {
    public enum Palette { LEGACY_PROXY, DEDICATED_ROCKS }

    /** The native section is mutable and exclusively owned by the caller. */
    public record Realization(LevelChunkSection section,
                              StratifiedNativeSectionStatePlan.Plan statePlan,
                              Palette palette) {
        public Realization {
            Objects.requireNonNull(section);
            Objects.requireNonNull(statePlan);
            Objects.requireNonNull(palette);
        }
    }

    private StratifiedNativeRockSection() { }

    public static Realization realize(StratifiedNativeSectionCompiler.Section source,
                                      Palette palette, PalettedContainerFactory factory) {
        Objects.requireNonNull(source);
        Objects.requireNonNull(palette);
        Objects.requireNonNull(factory);
        PlanningCancellation.checkpoint();
        validateCompleteRockSupport(source);
        var plan = StratifiedNativeSectionStatePlan.map(source,
                palette == Palette.DEDICATED_ROCKS ? DedicatedRockBlockStates::state : NativeRockBlockStates::state);
        for (var column : plan.columns()) {
            PlanningCancellation.checkpoint();
            for (var interval : column.intervals()) {
                var state = interval.state();
                if (state.isEmpty() || !state.getFluidState().isEmpty() || state.isRandomlyTicking())
                    throw new IllegalArgumentException("Rock-only section cannot publish empty, fluid or ticking states");
            }
        }
        var section = new LevelChunkSection(factory);
        for (var column : plan.columns()) {
            PlanningCancellation.checkpoint();
            int x = Math.floorMod(column.x(), 16), z = Math.floorMod(column.z(), 16);
            for (var interval : column.intervals()) {
                int low = interval.source().minY() - plan.minY();
                int high = interval.source().maxYExclusive() - plan.minY();
                for (int y = low; y < high; y++) section.setBlockState(x, y, z, interval.state());
            }
        }
        PlanningCancellation.checkpoint();
        return new Realization(section, plan, palette);
    }

    private static void validateCompleteRockSupport(StratifiedNativeSectionCompiler.Section source) {
        if ((long) source.sectionY() * 16 != source.minY()
                || (long) source.minY() + 16 != source.maxYExclusive())
            throw new IllegalArgumentException("Section identity and native bounds differ");
        var seen = new boolean[256];
        for (var column : source.columns()) {
            PlanningCancellation.checkpoint();
            long x = (long) column.x() - (long) source.sectionX() * 16;
            long z = (long) column.z() - (long) source.sectionZ() * 16;
            if (x < 0 || x >= 16 || z < 0 || z >= 16)
                throw new IllegalArgumentException("Rock column is outside the native section");
            int index = (int) (z * 16 + x);
            if (seen[index]) throw new IllegalArgumentException("Duplicate native rock column");
            seen[index] = true;
            int nextY = source.minY();
            for (var interval : column.intervals()) {
                if (interval.minY() != nextY || interval.maxYExclusive() > source.maxYExclusive())
                    throw new IllegalArgumentException("Rock-only adapter requires complete section coverage");
                nextY = interval.maxYExclusive();
            }
            if (nextY != source.maxYExclusive())
                throw new IllegalArgumentException("Partial substrate requires independent cover/air/water evidence");
        }
    }
}
