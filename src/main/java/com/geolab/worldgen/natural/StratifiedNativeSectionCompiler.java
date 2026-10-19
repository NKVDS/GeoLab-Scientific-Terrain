package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * QA-only adapter from the geological execution result to metre-aligned native
 * section intervals. It deliberately stops before Minecraft section/light/save
 * mutation. A source interval is never blended with another interval merely to
 * make a section palette smaller.
 */
public final class StratifiedNativeSectionCompiler {
    public static final String VERSION = "stratified-native-section-compiler-v1";

    public record Binding(String executionFingerprint, String rockModelFingerprint,
                          String provenanceFingerprint, String fingerprint) {
        public Binding {
            text(executionFingerprint); text(rockModelFingerprint); text(provenanceFingerprint);
            text(fingerprint);
        }

        public static Binding of(String executionFingerprint, String rockModelFingerprint,
                                 String provenanceFingerprint) {
            text(executionFingerprint); text(rockModelFingerprint); text(provenanceFingerprint);
            return new Binding(executionFingerprint, rockModelFingerprint, provenanceFingerprint,
                    NaturalDigests.digest(VERSION, executionFingerprint, rockModelFingerprint,
                            provenanceFingerprint));
        }

        public static Binding from(SparseLandscapeEvolution.Result execution,
                                   SparseRockProvenance.Evidence provenance) {
            Objects.requireNonNull(execution); Objects.requireNonNull(provenance);
            execution.requireComplete();
            var model = execution.geologicalRockModel().orElseThrow(
                    () -> new IllegalArgumentException("Native strata requires geological execution"));
            if (!execution.fingerprint().equals(provenance.executionFingerprint())
                    || !model.fingerprint().equals(provenance.rockModelFingerprint()))
                throw new IllegalArgumentException("Provenance does not bind the geological execution");
            return of(execution.fingerprint(), model.fingerprint(), provenance.fingerprint());
        }
    }

    /** Final solid geometry for one metre column, expressed as a closed-open Y range. */
    public record ColumnInput(int x, int z, String nodeId, int rockBaseY, int rockTopY,
                              SparseRockModel.Profile profile) {
        public ColumnInput {
            text(nodeId); Objects.requireNonNull(profile);
            if (!nodeId.equals(profile.nodeId()) || rockBaseY >= rockTopY)
                throw new IllegalArgumentException("Column geometry/profile identity is inconsistent");
            if (!contains(profile, rockBaseY) || !contains(profile, rockTopY - 1))
                throw new IllegalArgumentException("Final solid geometry exceeds geological profile support");
        }

        private static boolean contains(SparseRockModel.Profile profile, int y) {
            return y >= profile.segments().getFirst().lowY()
                    && y < profile.segments().getLast().highY();
        }
    }

    public enum SurfaceRole { INTERIOR, TOP_BOUNDARY, BASE_BOUNDARY, TOP_AND_BASE }

    /**
     * One or more complete Minecraft blocks backed by one source segment. The
     * interval remains half-open so adjacent section slices cannot overlap.
     */
    public record Interval(int minY, int maxYExclusive, int sourceSegmentIndex,
                           GeologicalMaterial rock, SurfaceRole role, int dominantNormalAxis,
                           boolean foliated) {
        public Interval {
            if (minY >= maxYExclusive || sourceSegmentIndex < 0) throw new IllegalArgumentException("Empty native rock interval");
            Objects.requireNonNull(rock); Objects.requireNonNull(role);
            if (dominantNormalAxis < 0 || dominantNormalAxis > 2) throw new IllegalArgumentException("Invalid structure axis");
        }
    }

    public record ColumnOutput(int x, int z, String nodeId, List<Interval> intervals, String fingerprint) {
        public ColumnOutput {
            text(nodeId); intervals = List.copyOf(intervals); text(fingerprint);
            if (intervals.isEmpty()) throw new IllegalArgumentException("Native column cannot be empty");
            for (int i = 1; i < intervals.size(); i++)
                if (intervals.get(i - 1).maxYExclusive() != intervals.get(i).minY())
                    throw new IllegalArgumentException("Column intervals are not contiguous");
        }
    }

    public record Section(int sectionX, int sectionY, int sectionZ, int minY, int maxYExclusive,
                          List<ColumnOutput> columns, Binding binding, String fingerprint) {
        public Section {
            if (minY >= maxYExclusive || Math.floorMod(minY, 16) != 0
                    || maxYExclusive - minY != 16) throw new IllegalArgumentException("Native section bounds are not one aligned section");
            columns = List.copyOf(columns); Objects.requireNonNull(binding); text(fingerprint);
            if (columns.size() != 256) throw new IllegalArgumentException("Native section requires exactly 256 columns");
        }
    }

    private StratifiedNativeSectionCompiler() { }

    public static Section compile(Binding binding, Map<String, SparseRockModel.Profile> catalog,
                                  List<ColumnInput> input, int sectionX, int sectionY, int sectionZ) {
        Objects.requireNonNull(binding); Objects.requireNonNull(catalog); Objects.requireNonNull(input);
        int minY = Math.multiplyExact(sectionY, 16), maxY = Math.addExact(minY, 16);
        var byPosition = new TreeMap<String, ColumnInput>();
        for (var column : input) {
            Objects.requireNonNull(column);
            int localX = column.x() - sectionX * 16, localZ = column.z() - sectionZ * 16;
            if (localX < 0 || localX >= 16 || localZ < 0 || localZ >= 16)
                throw new IllegalArgumentException("Column lies outside requested native section");
            if (byPosition.putIfAbsent(localX + "/" + localZ, column) != null)
                throw new IllegalArgumentException("Duplicate native column coordinate");
            var owned = catalog.get(column.nodeId());
            if (owned == null || !owned.equals(column.profile()))
                throw new IllegalArgumentException("Column profile is foreign to geological catalog");
            validateMetreAligned(column.profile());
        }
        if (byPosition.size() != 256) throw new IllegalArgumentException("Incomplete native section support");
        var columns = new ArrayList<ColumnOutput>(256);
        for (var column : byPosition.values()) columns.add(compileColumn(binding, column, minY, maxY));
        String fingerprint = NaturalDigests.digest(VERSION, binding.fingerprint(), columns.toString(),
                Integer.toString(sectionX), Integer.toString(sectionY), Integer.toString(sectionZ));
        return new Section(sectionX, sectionY, sectionZ, minY, maxY, List.copyOf(columns), binding, fingerprint);
    }

    private static ColumnOutput compileColumn(Binding binding, ColumnInput input, int minY, int maxY) {
        var runs = new ArrayList<Interval>();
        var profile = input.profile();
        for (int i = 0; i < profile.segments().size(); i++) {
            var segment = profile.segments().get(i);
            int low = Math.max(minY, input.rockBaseY());
            low = Math.max(low, integral(segment.lowY()));
            int high = Math.min(maxY, input.rockTopY());
            high = Math.min(high, integral(segment.highY()));
            if (low >= high) continue;
            boolean top = high == input.rockTopY();
            boolean base = low == input.rockBaseY();
            SurfaceRole role = top && base ? SurfaceRole.TOP_AND_BASE : top ? SurfaceRole.TOP_BOUNDARY
                    : base ? SurfaceRole.BASE_BOUNDARY : SurfaceRole.INTERIOR;
            var rock = segment.rock();
            runs.add(new Interval(low, high, i, rock, role, dominantNormalAxis(rock), rock.structure().foliated()));
        }
        if (runs.isEmpty()) throw new IllegalArgumentException("Requested section has no geological substrate");
        if (runs.getFirst().minY() != Math.max(minY, input.rockBaseY())
                || runs.getLast().maxYExclusive() != Math.min(maxY, input.rockTopY()))
            throw new IllegalArgumentException("Section slice lost a geological interval boundary");
        String fingerprint = NaturalDigests.digest(VERSION, binding.fingerprint(), input.nodeId(),
                runs.toString());
        return new ColumnOutput(input.x(), input.z(), input.nodeId(), Collections.unmodifiableList(runs), fingerprint);
    }

    private static void validateMetreAligned(SparseRockModel.Profile profile) {
        for (var segment : profile.segments()) {
            integral(segment.lowY()); integral(segment.highY());
        }
    }

    private static int integral(double value) {
        if (!Double.isFinite(value) || value < Integer.MIN_VALUE || value > Integer.MAX_VALUE
                || value != Math.rint(value)) throw new IllegalArgumentException("Geological interval is not metre aligned");
        return (int) value;
    }

    private static int dominantNormalAxis(GeologicalMaterial rock) {
        var normal = rock.structure();
        double x = Math.abs(normal.normalX()), y = Math.abs(normal.normalY()), z = Math.abs(normal.normalZ());
        return y >= x && y >= z ? 1 : x >= z ? 0 : 2;
    }

    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing stable native strata identity");
    }
}
