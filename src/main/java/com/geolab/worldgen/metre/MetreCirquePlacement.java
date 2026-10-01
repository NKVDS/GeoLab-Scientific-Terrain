package com.geolab.worldgen.metre;

import com.geolab.worldgen.v3.CirqueMorphology;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** Native receiving-reach placement and bounded final dry-cut observations.
 * Location is a proposal supported by parent geometry, not a certificate of
 * the surviving cirque. Ice-history validity remains the upstream obligation;
 * no climate, water, deposit or exhibit quota is manufactured here. */
public final class MetreCirquePlacement {
    private MetreCirquePlacement() {}
    public enum Location { VALLEY_HEAD, VALLEY_SIDE, HIGH_SIDE }
    public record Proposal(String id, String parentEvidence, String iceHistoryEvidence,
                           String receivingReach, Location location, double alongFraction,
                           double lateralOffsetMetres, double headSetbackMetres,
                           double floorDropMetres, double minimumHighClearanceMetres,
                           double radiusMetres, double ellipticity, double slope, CirqueMorphology.Shape shape) {
        public Proposal {
            text(id); text(parentEvidence); text(iceHistoryEvidence); text(receivingReach);
            java.util.Objects.requireNonNull(location); java.util.Objects.requireNonNull(shape);
            for (double v : new double[]{alongFraction, lateralOffsetMetres, headSetbackMetres, floorDropMetres,
                    minimumHighClearanceMetres, radiusMetres, ellipticity, slope})
                if (!Double.isFinite(v)) throw new IllegalArgumentException("Nonfinite native cirque placement");
            if (alongFraction < 0 || alongFraction > 1 || floorDropMetres <= 0 || radiusMetres <= 0
                    || ellipticity <= 0 || slope <= 0 || minimumHighClearanceMetres < 0)
                throw new IllegalArgumentException("Invalid native cirque placement dimensions");
            if (location == Location.VALLEY_HEAD) {
                if (alongFraction != 0 || lateralOffsetMetres != 0 || headSetbackMetres <= 0
                        || minimumHighClearanceMetres != 0)
                    throw new IllegalArgumentException("Head cirque requires a real headwater and upstream setback");
            } else if (lateralOffsetMetres == 0 || headSetbackMetres != 0 || alongFraction <= 0 || alongFraction >= 1
                    || location == Location.HIGH_SIDE && minimumHighClearanceMetres <= 0
                    || location == Location.VALLEY_SIDE && minimumHighClearanceMetres != 0) {
                throw new IllegalArgumentException("Side cirque requires a lateral host and an interior receiving port");
            }
        }
    }
    public record Placed(Proposal proposal, MetreCirqueDryAdapter.Cut cut,
                         MetreValleyNetwork.Point receivingPort, double receivingBedY, double floorClearanceMetres) {}
    /** Marginal removal relative to the frozen valley. Overlapping cuts have one deterministic owner per column. */
    public record Observation(String id, Location proposedLocation, long changedColumns, long addedRemovalCubicMetres,
                              double finalAnchorY, double proposedFloorClearanceMetres, double finalAnchorClearanceMetres,
                              boolean anchorCutSurvives, Optional<FacingPath> facingPath) {}
    /** Exact raster columns on the straight facing axis to the real receiving port.
     * This records a surviving lip/opening proxy, not every possible drainage
     * route, a water approval or a player traversal certificate. Empty means
     * the receiving port is outside this observation support. */
    public record FacingPath(int sampledColumns, double receivingSurfaceY, double highestSurfaceY,
                             double maximumRiseAboveAnchorMetres) {}
    private static final class PathSurvey {
        final Set<Long> cells;
        final long receiving;
        double highest = Double.NEGATIVE_INFINITY, receivingY = Double.NaN;
        int observed;
        PathSurvey(Set<Long> cells, long receiving) { this.cells = cells; this.receiving = receiving; }
        void sample(long key, double y) {
            if (cells.contains(key)) { observed++; highest = Math.max(highest, y); if (key == receiving) receivingY = y; }
        }
        Optional<FacingPath> freeze(double anchorY) {
            if (cells.isEmpty()) return Optional.empty();
            if (observed != cells.size() || !Double.isFinite(receivingY)) throw new AssertionError("Incomplete bounded facing-axis survey");
            return Optional.of(new FacingPath(observed, receivingY, highest, Math.max(0, highest - anchorY)));
        }
    }
    public record Result(StagedMetrePatch dry, List<Placed> placements, List<Observation> observations) {
        public Result { placements = List.copyOf(placements); observations = List.copyOf(observations); }
        public long addedRemovalCubicMetres() { return observations.stream().mapToLong(Observation::addedRemovalCubicMetres).sum(); }
    }

    public static Result compose(MetreValleyNetwork network, String parentEvidence, StagedMetrePatch valley,
                                 List<Proposal> input, int maximumCirques, int maximumColumns, long maximumObservationVisits) {
        java.util.Objects.requireNonNull(network); java.util.Objects.requireNonNull(valley); text(parentEvidence);
        input = List.copyOf(input);
        long columns = (long) valley.bounds().width() * valley.bounds().depth();
        if (maximumCirques < 1 || input.size() > maximumCirques || maximumColumns < 1 || columns > maximumColumns
                || maximumObservationVisits < 0 || !input.isEmpty() && columns > maximumObservationVisits / input.size())
            throw new IllegalArgumentException("Native cirque composition/observation budget exhausted; no dropped proposals");
        if (input.isEmpty()) return new Result(valley, List.of(), List.of());
        List<Placed> placements = new ArrayList<>();
        HashSet<String> ids = new HashSet<>();
        for (Proposal p : input.stream().sorted(Comparator.comparing(Proposal::id)).toList()) {
            if(valley.lineage().isPresent()&&!p.iceHistoryEvidence().equals(valley.lineage().orElseThrow().environment().ancientIceEvidence()))
                throw new IllegalArgumentException("Cirque proposal must consume the shared ancient-ice event");
            if (!ids.add(p.id()) || !p.parentEvidence().equals(parentEvidence))
                throw new IllegalArgumentException("Duplicate cirque identity or unrelated frozen parent");
            var reach = network.reaches().get(p.receivingReach());
            if (reach == null) throw new IllegalArgumentException("Unknown native receiving reach");
            if (p.location() == Location.VALLEY_HEAD && network.reaches().values().stream()
                    .anyMatch(r -> r.downstream().equals(reach.upstream())))
                throw new IllegalArgumentException("Valley-head proposal is not on a headwater");
            var up = network.nodes().get(reach.upstream());
            var down = network.nodes().get(reach.downstream());
            if (up.historicalIceWork() * (1 - p.alongFraction()) + down.historicalIceWork() * p.alongFraction() <= 0)
                throw new IllegalArgumentException("Native parent has no inherited ice work at this receiving reach");
            var frame = network.frame(reach.id(), p.alongFraction());
            double x = frame.position().x() - frame.tangentZ() * p.lateralOffsetMetres() - frame.tangentX() * p.headSetbackMetres();
            double z = frame.position().z() + frame.tangentX() * p.lateralOffsetMetres() - frame.tangentZ() * p.headSetbackMetres();
            int ax = nativeColumn(x), az = nativeColumn(z);
            double floor = valley.stagedHeight(ax, az) - p.floorDropMetres();
            double receivingBed = network.section(reach.id(), p.alongFraction()).bedY();
            double clearance = floor - receivingBed;
            if (p.location() == Location.HIGH_SIDE && clearance < p.minimumHighClearanceMetres())
                throw new IllegalArgumentException("Proposed high cirque floor is not above its real receiving bed");
            double axis = Math.atan2(frame.position().z() - z, frame.position().x() - x);
            var cut = new MetreCirqueDryAdapter.Cut(p.id(), x, z, floor, p.radiusMetres(), axis,
                    p.ellipticity(), p.slope(), p.shape());
            placements.add(new Placed(p, cut, frame.position(), receivingBed, clearance));
        }
        var dry = MetreCirqueDryAdapter.onFrozenSubstrate(valley,
                parentEvidence + "/placements/" + placements, placements.stream().map(Placed::cut).toList()).stage(maximumColumns);
        long[] counts = new long[placements.size()], volumes = new long[placements.size()];
        var b = valley.bounds();
        List<PathSurvey> paths = placements.stream().map(p -> facingCells(p, b)).toList();
        for (int dz = 0; dz < b.depth(); dz++) for (int dx = 0; dx < b.width(); dx++) {
            int x = b.minX() + dx, z = b.minZ() + dz;
            double before = valley.stagedHeight(x, z), after = dry.stagedHeight(x, z);
            long key = columnKey(x, z);
            for (PathSurvey path : paths) path.sample(key, after);
            if (after >= before) continue;
            for (int i = 0; i < placements.size(); i++) if (Double.compare(placements.get(i).cut().height(x, z), after) == 0) {
                counts[i]++;
                volumes[i] = Math.addExact(volumes[i], (long) Math.floor(before) - (long) Math.floor(after));
                break;
            }
        }
        List<Observation> observations = new ArrayList<>();
        for (int i = 0; i < placements.size(); i++) {
            var p = placements.get(i);
            int x = nativeColumn(p.cut().xMetres()), z = nativeColumn(p.cut().zMetres());
            double after = dry.stagedHeight(x, z);
            observations.add(new Observation(p.proposal().id(), p.proposal().location(), counts[i], volumes[i], after,
                    p.floorClearanceMetres(), after - p.receivingBedY(), after < valley.stagedHeight(x, z)
                    && Double.compare(p.cut().height(x, z), after) == 0, paths.get(i).freeze(after)));
        }
        return new Result(dry, placements, observations);
    }
    private static PathSurvey facingCells(Placed p, StagedMetrePatch.Bounds b) {
        int x = nativeColumn(p.cut().xMetres()), z = nativeColumn(p.cut().zMetres());
        int endX = nativeColumn(p.receivingPort().x()), endZ = nativeColumn(p.receivingPort().z());
        if (endX < b.minX() || endX >= (long)b.minX() + b.width()
                || endZ < b.minZ() || endZ >= (long)b.minZ() + b.depth())
            return new PathSurvey(Set.of(), columnKey(endX, endZ));
        // Bresenham visits at most max(width, depth) unique native columns.
        // Reads occur inside the already-budgeted complete dry-column survey.
        Set<Long> cells = new HashSet<>();
        long dx = Math.abs((long)endX - x), dz = -Math.abs((long)endZ - z), error = dx + dz;
        int sx = x < endX ? 1 : -1, sz = z < endZ ? 1 : -1;
        while (true) {
            cells.add(columnKey(x, z)); if (x == endX && z == endZ) break;
            long twice = 2 * error;
            if (twice >= dz) { error += dz; x += sx; }
            if (twice <= dx) { error += dx; z += sz; }
        }
        return new PathSurvey(Set.copyOf(cells), columnKey(endX, endZ));
    }
    private static long columnKey(int x, int z) { return ((long)x << 32) ^ (z & 0xffffffffL); }
    private static int nativeColumn(double value) {
        long rounded = Math.round(value);
        if (!Double.isFinite(value) || rounded < Integer.MIN_VALUE || rounded > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Native cirque anchor outside integer world");
        return (int) rounded;
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing native placement evidence");
    }
}
