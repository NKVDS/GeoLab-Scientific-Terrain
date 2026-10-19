package com.geolab.worldgen.natural;

import com.geolab.worldgen.NativeRockBlockStates;
import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import net.minecraft.world.level.block.state.BlockState;

/**
 * QA-only state projection for a compiled geological section. The plan retains
 * interval provenance and orientation while resolving the visual/native state;
 * it has no authority to mutate a LevelChunkSection or publish light/status.
 */
public final class StratifiedNativeSectionStatePlan {
    public static final String VERSION = "stratified-native-section-state-plan-v1";

    @FunctionalInterface
    public interface Resolver {
        BlockState resolve(GeologicalMaterial rock);
    }

    public record MappedInterval(StratifiedNativeSectionCompiler.Interval source,
                                 BlockState state) {
        public MappedInterval {
            Objects.requireNonNull(source);
            Objects.requireNonNull(state);
        }
    }

    public record MappedColumn(int x, int z, String nodeId,
                               List<MappedInterval> intervals, String fingerprint) {
        public MappedColumn {
            intervals = List.copyOf(intervals);
            if (intervals.isEmpty() || nodeId == null || nodeId.isBlank()
                    || fingerprint == null || fingerprint.isBlank())
                throw new IllegalArgumentException("Incomplete mapped native column");
            for (int i = 1; i < intervals.size(); i++) {
                var previous = intervals.get(i - 1).source();
                var current = intervals.get(i).source();
                if (previous.maxYExclusive() != current.minY())
                    throw new IllegalArgumentException("Mapped column lost interval continuity");
            }
        }
    }

    public record Plan(int sectionX, int sectionY, int sectionZ, int minY,
                       int maxYExclusive, List<MappedColumn> columns,
                       String sourceFingerprint, String fingerprint) {
        public Plan {
            columns = List.copyOf(columns);
            if (columns.size() != 256 || minY >= maxYExclusive
                    || maxYExclusive - minY != 16 || sourceFingerprint == null
                    || sourceFingerprint.isBlank() || fingerprint == null
                    || fingerprint.isBlank())
                throw new IllegalArgumentException("Incomplete mapped native section");
        }
    }

    private StratifiedNativeSectionStatePlan() { }

    /** Uses the existing vanilla proxy palette; dedicated registry mapping is injected explicitly. */
    public static Plan map(StratifiedNativeSectionCompiler.Section section) {
        return map(section, NativeRockBlockStates::state);
    }

    public static Plan map(StratifiedNativeSectionCompiler.Section section, Resolver resolver) {
        Objects.requireNonNull(section);
        Objects.requireNonNull(resolver);
        var columns = new ArrayList<MappedColumn>(256);
        for (var column : section.columns()) {
            PlanningCancellation.checkpoint();
            var intervals = new ArrayList<MappedInterval>(column.intervals().size());
            for (var interval : column.intervals()) {
                var state = resolver.resolve(interval.rock());
                if (state == null) throw new IllegalArgumentException("Resolver returned null state");
                intervals.add(new MappedInterval(interval, state));
            }
            String fingerprint = NaturalDigests.digest(VERSION, section.binding().fingerprint(),
                    column.fingerprint(), intervals.toString());
            columns.add(new MappedColumn(column.x(), column.z(), column.nodeId(), intervals, fingerprint));
        }
        String fingerprint = NaturalDigests.digest(VERSION, section.fingerprint(), columns.toString());
        PlanningCancellation.checkpoint();
        return new Plan(section.sectionX(), section.sectionY(), section.sectionZ(),
                section.minY(), section.maxYExclusive(), columns,
                section.fingerprint(), fingerprint);
    }
}
