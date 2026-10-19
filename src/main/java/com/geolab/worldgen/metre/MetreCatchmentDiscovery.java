package com.geolab.worldgen.metre;

import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.BitSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/**
 * Bounded D8 discovery on actual one-metre host samples. Search rectangles are
 * observation windows, NEVER asserted catchments. A sampled one-metre halo
 * supports boundary routing. Upstream intersection with the search boundary
 * remains unknown. Greatest drop/distance selects D8 receivers; index breaks
 * ties. Observed flats drain via shortest equal-height paths to actual lower
 * neighbours. Edge-connected flats remain unknown, undrained pits remain sinks.
 * No height filling, prescribed outlets, interpolation or scaled coordinates.
 * This discrete single-flow model is NOT hydraulic balance, groundwater/ice
 * simulation or continuum ridge proof. Context: https://doc.esri.com/en/arcgis-pro/
 * latest/tool-reference/spatial-analyst/how-flow-direction-works.html
 */
public final class MetreCatchmentDiscovery {
    public static final String VERSION = "native-metre-d8-discovery-v1";
    private static final int SINK = -1, UNKNOWN = -2;
    private MetreCatchmentDiscovery() {}
    public record Point(int x, int z) {}
    public record Search(int minX, int minZ, int width, int depth) {
        public Search {
            if (width < 3 || depth < 3 || (width + 2L) * (depth + 2L) > 4_194_304
                    || minX == Integer.MIN_VALUE || minZ == Integer.MIN_VALUE
                    || (long) minX + width > Integer.MAX_VALUE
                    || (long) minZ + depth > Integer.MAX_VALUE)
                throw new IllegalArgumentException("Invalid bounded metre search with halo");
        }
    }
    /**
     * Numeric observations, not eligibility strings. Recharge is effective
     * supply per square-metre cell. Dry observations have NaN water surface
     * and zero discharge. Positive depth AND independently supplied flux are
     * needed for wet evidence. Caller must substantiate sampler provenance;
     * invented values cannot become actual measurements here.
     */
    public record Sample(double hostY, double rechargeMetresPerSecond,
                         double waterSurfaceY, double observedDischargeCubicMetresPerSecond) {
        public Sample {
            if (!Double.isFinite(hostY) || !Double.isFinite(rechargeMetresPerSecond)
                    || rechargeMetresPerSecond < 0
                    || !Double.isFinite(observedDischargeCubicMetresPerSecond)
                    || observedDischargeCubicMetresPerSecond < 0
                    || (!Double.isNaN(waterSurfaceY)
                    && (!Double.isFinite(waterSurfaceY) || waterSurfaceY < hostY))
                    || (Double.isNaN(waterSurfaceY) && observedDischargeCubicMetresPerSecond != 0))
                throw new IllegalArgumentException("Invalid numerical host/recharge/water sample");
        }
        public static Sample dry(double y, double recharge) { return new Sample(y, recharge, Double.NaN, 0); }
        public boolean flowingWater() { return waterSurfaceY > hostY && observedDischargeCubicMetresPerSecond > 0; }
    }
    @FunctionalInterface public interface Host { Sample sample(int x, int z); }
    /** Geometry alone: no water/recharge threshold and no hydrology authority. */
    public record TopographicSettings(int maximumSamples, long maximumWorkUnits, int minimumContributingCells) {
        public TopographicSettings {
            if (maximumSamples < 1 || maximumWorkUnits < 1 || minimumContributingCells < 2)
                throw new IllegalArgumentException("Missing bounded topographic search settings");
        }
    }
    public enum DiscoveryKind { OBSERVED_WATER, TOPOGRAPHIC_ONLY }
    public enum RoutingStatus { DOWNHILL, RESOLVED_FLAT, SINK, UNKNOWN }
    public record RoutingObservation(Point cell, Sample sample, java.util.Optional<Point> receiver, RoutingStatus status) {}
    public record Settings(int maximumSamples, long maximumWorkUnits,
                           int minimumContributingCells, double minimumRechargeCubicMetresPerSecond) {
        public Settings {
            if (maximumSamples < 1 || maximumWorkUnits < 1 || minimumContributingCells < 2
                    || !Double.isFinite(minimumRechargeCubicMetresPerSecond)
                    || minimumRechargeCubicMetresPerSecond <= 0)
                throw new IllegalArgumentException("Missing budget or numeric recharge threshold");
        }
    }
    public enum Failure {
        SEARCH_EXHAUSTED_UNKNOWN, NO_OBSERVED_OUTLET, OPEN_BOUNDARY_UNKNOWN,
        NO_SUPPORTED_CATCHMENT, INVALID_SAMPLE, NO_GEOMETRIC_OUTLET
    }
    public static final class DiscoveryFailure extends IllegalStateException {
        private final Failure reason;
        private DiscoveryFailure(Failure reason, String detail) { super(reason + ": " + detail); this.reason = reason; }
        public Failure reason() { return reason; }
    }
    public record Outlet(Point cell, Point downstream, double hostY, double downstreamHostY,
                         double waterSurfaceY, double downstreamWaterSurfaceY,
                         double observedDischarge, double downstreamObservedDischarge) {}
    public enum EdgeKind { D8_DIVIDE, OUTLET }
    /** Eight-neighbour membership crossings, not polygon perimeter length. */
    public record BoundaryEdge(Point inside, Point outside, EdgeKind kind) {}
    public record Evidence(String fingerprint, int sampledCells, long workUnits,
                           int contributingCells, double areaSquareMetres,
                           double integratedRechargeCubicMetresPerSecond,
                           int boundaryCrossings, int resolvedFlatCells, String closureModel,
                           DiscoveryKind kind, String rechargeProvenance) {
        /** Even observed local flow is not an approved end-to-end water budget. */
        public boolean authorizesWaterBudget() { return false; }
    }

    public static final class Discovered {
        private final Search search;
        private final int width;
        private final Sample[] samples;
        private final int[] downstream;
        private final BitSet members;
        private final Outlet outlet;
        private final List<BoundaryEdge> boundary;
        private final Evidence evidence;
        private Discovered(Search search, Sample[] samples, int[] downstream, BitSet members,
                           Outlet outlet, List<BoundaryEdge> boundary, Evidence evidence) {
            this.search = search; this.width = search.width + 2; this.samples = samples.clone();
            this.downstream = downstream.clone(); this.members = (BitSet) members.clone();
            this.outlet = outlet; this.boundary = List.copyOf(boundary); this.evidence = evidence;
        }
        public Search search() { return search; }
        public Outlet outlet() { return outlet; }
        public Evidence evidence() { return evidence; }
        public List<BoundaryEdge> boundary() { return boundary; }
        public DiscoveryKind kind() { return evidence.kind; }
        /** Frozen original observations including boundary neighbours / halo. */
        public RoutingObservation observation(int x, int z) {
            long col = (long) x - search.minX + 1, row = (long) z - search.minZ + 1;
            if (col < 0 || col >= width || row < 0 || row >= search.depth + 2)
                throw new IllegalArgumentException("Outside frozen sampled search + halo");
            int i = (int) row * width + (int) col, d = downstream[i];
            RoutingStatus status = d == SINK ? RoutingStatus.SINK : d == UNKNOWN ? RoutingStatus.UNKNOWN
                    : samples[i].hostY > samples[d].hostY ? RoutingStatus.DOWNHILL : RoutingStatus.RESOLVED_FLAT;
            return new RoutingObservation(new Point(x,z), samples[i], d < 0 ? java.util.Optional.empty()
                    : java.util.Optional.of(point(search,d)), status);
        }
        public boolean contains(int x, int z) {
            long col = (long) x - search.minX + 1, row = (long) z - search.minZ + 1;
            return col >= 1 && col <= search.width && row >= 1 && row <= search.depth
                    && members.get((int) row * width + (int) col);
        }
        public List<Point> cells() {
            var result = new ArrayList<Point>(members.cardinality());
            for (int i = members.nextSetBit(0); i >= 0; i = members.nextSetBit(i + 1)) result.add(point(search, i));
            return List.copyOf(result);
        }
        public Sample sample(int x, int z) { return samples[memberIndex(x, z)]; }
        /** At the outlet this is the sampled cell OUTSIDE the catchment. */
        public Point downstream(int x, int z) { return point(search, downstream[memberIndex(x, z)]); }
        private int memberIndex(int x, int z) {
            if (!contains(x, z)) throw new IllegalArgumentException("Outside discovered upstream mask");
            return (z - search.minZ + 1) * width + x - search.minX + 1;
        }
    }

    /** Largest closed, numerically supported upstream mask; ties use raster order. */
    public static Discovered discover(Search search, Host host, Settings settings) {
        Objects.requireNonNull(settings);
        requireLocalSearch(search);
        return discoverInternal(search, host, settings, DiscoveryKind.OBSERVED_WATER);
    }
    /**
     * Complete discrete upstream mask at a discovered downhill geometric port.
     * This is a topographic SUBcatchment, not proof of a wet river/lake, an
     * ultimate watershed terminal, or measured recharge. A dry positive-area
     * basin is legitimate; open/unknown boundaries are still rejected.
     */
    public static Discovered discoverTopographic(Search search, Host host, TopographicSettings settings) {
        Objects.requireNonNull(settings);
        requireLocalSearch(search);
        return discoverInternal(search, host, new Settings(settings.maximumSamples, settings.maximumWorkUnits,
                settings.minimumContributingCells, Double.MIN_VALUE), DiscoveryKind.TOPOGRAPHIC_ONLY);
    }
    /** Bounded regional one-metre scan with one shared routing domain. Work
     * tiles change sampling order only: they are not divides or catchments.
     * The full arrays remain in memory; this is not an out-of-core solver.
     * All original flat/outer-edge uncertainty and dry-water authority rules
     * apply. At most 4,194,304 samples INCLUDING the one-metre outer halo. */
    public static Discovered discoverRegionalTopographic(Search search, Host host,
                                                         TopographicSettings settings, int sampleTileSide) {
        Objects.requireNonNull(settings);
        if (sampleTileSide < 1 || sampleTileSide > 510)
            throw new IllegalArgumentException("Invalid regional sampling tile side");
        return discoverInternal(search, host, new Settings(settings.maximumSamples, settings.maximumWorkUnits,
                settings.minimumContributingCells, Double.MIN_VALUE), DiscoveryKind.TOPOGRAPHIC_ONLY, sampleTileSide);
    }
    private static void requireLocalSearch(Search search) {
        Objects.requireNonNull(search);
        if ((search.width + 2L) * (search.depth + 2L) > 262_144)
            throw new IllegalArgumentException("Local discovery requires <=262144 samples; use explicit regional discovery");
    }
    private static Discovered discoverInternal(Search search, Host host, Settings settings, DiscoveryKind kind) {
        return discoverInternal(search, host, settings, kind, 510);
    }
    private static Discovered discoverInternal(Search search, Host host, Settings settings, DiscoveryKind kind, int sampleTileSide) {
        Objects.requireNonNull(search); Objects.requireNonNull(host); Objects.requireNonNull(settings);
        int w = search.width + 2, h = search.depth + 2, n = w * h;
        if (n > settings.maximumSamples)
            throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN, "required host + halo samples=" + n);
        Budget budget = new Budget(settings.maximumWorkUnits);
        Sample[] samples = new Sample[n];
        for (int tileZ = 0; tileZ < h; tileZ += sampleTileSide)
            for (int tileX = 0; tileX < w; tileX += sampleTileSide)
                for (int z = tileZ; z < Math.min(h, tileZ + sampleTileSide); z++)
                    for (int x = tileX; x < Math.min(w, tileX + sampleTileSide); x++) {
                        int i = z * w + x; budget.use(); Point p = point(search, i);
                        try { samples[i] = Objects.requireNonNull(host.sample(p.x, p.z)); }
                        catch (RuntimeException e) {
                            com.geolab.worldgen.performance.PlanningCancellation.rethrowIfCancelled(e);
                            throw fail(Failure.INVALID_SAMPLE, "at " + p + ": " + e.getMessage());
                        }
                    }
        int[] route = new int[n]; Arrays.fill(route, SINK);
        for (int i = 0; i < n; i++) {
            if (edge(i, w, h)) { route[i] = UNKNOWN; continue; }
            double bestGrade = 0;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                budget.use(); int j = i + dz * w + dx;
                double drop = samples[i].hostY - samples[j].hostY;
                if (!Double.isFinite(drop)) throw fail(Failure.INVALID_SAMPLE, "nonfinite host gradient");
                double grade = drop / (dx != 0 && dz != 0 ? Math.sqrt(2) : 1);
                if (grade > bestGrade || (grade > 0 && grade == bestGrade && j < route[i])) {
                    bestGrade = grade; route[i] = j;
                }
            }
        }
        int resolvedFlats = resolveFlats(samples, route, w, h, budget);
        // Each sampled square metre is accumulated once along the routing DAG.
        int[] indegree = new int[n], count = new int[n];
        double[] recharge = new double[n]; boolean[] uncertain = new boolean[n];
        for (int i = 0; i < n; i++) {
            budget.use(); count[i] = 1; recharge[i] = samples[i].rechargeMetresPerSecond;
            uncertain[i] = route[i] == UNKNOWN || searchEdge(i, w, h);
            // Carry unresolved divide adjacency downstream too. Otherwise the
            // highest-area candidate could hide a missing flat contribution
            // and prevent selection of another genuinely closed candidate.
            if (!edge(i, w, h)) {
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    budget.use();
                    if (route[i + dz * w + dx] == UNKNOWN) uncertain[i] = true;
                }
            }
            if (route[i] >= 0) indegree[route[i]]++;
        }
        ArrayDeque<Integer> ready = new ArrayDeque<>();
        for (int i = 0; i < n; i++) if (indegree[i] == 0) ready.add(i);
        int visited = 0;
        while (!ready.isEmpty()) {
            budget.use(); int i = ready.remove(), j = route[i]; visited++;
            if (j < 0) continue;
            count[j] += count[i]; recharge[j] += recharge[i]; uncertain[j] |= uncertain[i];
            if (!Double.isFinite(recharge[j])) throw fail(Failure.INVALID_SAMPLE, "recharge integral overflow");
            if (--indegree[j] == 0) ready.add(j);
        }
        if (visited != n) throw new AssertionError("Non-descending flat routing cycle");
        return choose(search, settings, samples, route, count, recharge, uncertain, resolvedFlats, budget, kind);
    }
    private static Discovered choose(Search search, Settings settings, Sample[] samples, int[] route,
                                     int[] count, double[] recharge, boolean[] uncertain,
                                     int resolvedFlats, Budget budget, DiscoveryKind kind) {
        int w = search.width + 2, h = search.depth + 2, n = samples.length;
        int chosen = -1, observed = 0, open = 0;
        for (int i = 0; i < n; i++) {
            budget.use(); int j = route[i];
            if (searchEdge(i, w, h) || edge(i, w, h) || j < 0) continue;
            // Observed wet cells, independently supplied positive flux, and
            // declining bed AND water surface, not an invented boundary label.
            if (!(samples[i].hostY > samples[j].hostY)
                    || route[j] < 0 || !(samples[j].hostY > samples[route[j]].hostY)) continue;
            if (kind == DiscoveryKind.OBSERVED_WATER && (!samples[i].flowingWater() || !samples[j].flowingWater()
                    || !(samples[i].waterSurfaceY > samples[j].waterSurfaceY))) continue;
            observed++;
            if (uncertain[i]) { open++; continue; }
            if (count[i] < settings.minimumContributingCells
                    || kind == DiscoveryKind.OBSERVED_WATER && recharge[i] < settings.minimumRechargeCubicMetresPerSecond) continue;
            if (chosen < 0 || count[i] > count[chosen]) chosen = i;
        }
        if (chosen < 0) throw fail(observed == 0 ? (kind == DiscoveryKind.OBSERVED_WATER
                ? Failure.NO_OBSERVED_OUTLET : Failure.NO_GEOMETRIC_OUTLET)
                : open > 0 ? Failure.OPEN_BOUNDARY_UNKNOWN : Failure.NO_SUPPORTED_CATCHMENT,
                "observed outlets=" + observed + ", boundary-unknown=" + open);
        // One reverse extraction, not a repeated flood for each possible outlet.
        int[] head = new int[n], next = new int[n]; Arrays.fill(head, -1);
        for (int i = 0; i < n; i++) if (route[i] >= 0) {
            budget.use(); next[i] = head[route[i]]; head[route[i]] = i;
        }
        ArrayDeque<Integer> ready = new ArrayDeque<>();
        BitSet members = new BitSet(n); members.set(chosen); ready.add(chosen);
        while (!ready.isEmpty()) {
            budget.use(); int i = ready.remove();
            for (int j = head[i]; j >= 0; j = next[j]) {
                budget.use(); members.set(j); ready.add(j);
            }
        }
        List<BoundaryEdge> boundary = new ArrayList<>(); int outletCrossings = 0;
        for (int i = members.nextSetBit(0); i >= 0; i = members.nextSetBit(i + 1)) {
            if (edge(i, w, h) || searchEdge(i, w, h))
                throw fail(Failure.OPEN_BOUNDARY_UNKNOWN, "upstream mask reaches observation boundary");
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                budget.use(); int j = i + dz * w + dx;
                if (members.get(j)) continue;
                if (route[j] == i || route[j] == UNKNOWN
                        || samples[j].hostY == samples[i].hostY && route[j] == SINK)
                    throw fail(Failure.OPEN_BOUNDARY_UNKNOWN, "unresolved cross-divide neighbour");
                boolean out = i == chosen && route[i] == j;
                if (route[i] == j && !out) throw new AssertionError("Non-outlet mask leak");
                if (out) outletCrossings++;
                boundary.add(new BoundaryEdge(point(search, i), point(search, j), out ? EdgeKind.OUTLET : EdgeKind.D8_DIVIDE));
            }
        }
        if (members.cardinality() != count[chosen] || outletCrossings != 1)
            throw new AssertionError("Upstream area / single outlet closure mismatch");
        int j = route[chosen]; Sample a = samples[chosen], b = samples[j];
        Outlet outlet = new Outlet(point(search, chosen), point(search, j), a.hostY, b.hostY,
                a.waterSurfaceY, b.waterSurfaceY, a.observedDischargeCubicMetresPerSecond,
                b.observedDischargeCubicMetresPerSecond);
        Evidence evidence = new Evidence(fingerprint(search, settings, samples, route, members, kind), n, budget.used,
                count[chosen], count[chosen], recharge[chosen], boundary.size(), resolvedFlats,
                kind == DiscoveryKind.OBSERVED_WATER ? "closed_sampled_D8_mask_with_one_observed_downhill_water_outlet_not_rectangle"
                        : "closed_sampled_D8_topographic_subcatchment_no_water_authority",
                kind, "UNVERIFIED_CALLER_NUMERIC_SUPPLY_NOT_A_WATER_APPROVAL");
        return new Discovered(search, samples, route, members, outlet, boundary, evidence);
    }
    private static int resolveFlats(Sample[] s, int[] route, int w, int h, Budget budget) {
        BitSet seen = new BitSet(s.length); ArrayDeque<Integer> queue = new ArrayDeque<>();
        int[] distance = new int[s.length]; Arrays.fill(distance, -1); int resolved = 0;
        for (int start = 0; start < s.length; start++) {
            budget.use(); if (seen.get(start)) continue;
            var plateau = new ArrayList<Integer>(); boolean touchesEdge = false;
            seen.set(start); queue.add(start);
            while (!queue.isEmpty()) {
                budget.use(); int i = queue.remove(); plateau.add(i); touchesEdge |= edge(i, w, h);
                int col = i % w, row = i / w;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0 || col + dx < 0 || col + dx >= w || row + dz < 0 || row + dz >= h) continue;
                    budget.use(); int j = i + dz * w + dx;
                    if (!seen.get(j) && s[j].hostY == s[start].hostY) { seen.set(j); queue.add(j); }
                }
            }
            if (touchesEdge) {
                // Edge-connected flats could receive unseen water or have an
                // unseen competing spillway, even with a locally lower exit.
                for (int i : plateau) route[i] = UNKNOWN;
                continue;
            }
            for (int i : plateau) if (route[i] >= 0) { distance[i] = 0; queue.add(i); }
            while (!queue.isEmpty()) {
                budget.use(); int i = queue.remove();
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    budget.use(); int j = i + dz * w + dx;
                    if (s[j].hostY != s[i].hostY || distance[j] == 0) continue;
                    int d = distance[i] + 1;
                    if (distance[j] < 0) {
                        distance[j] = d; route[j] = i; queue.add(j); resolved++;
                    } else if (distance[j] == d && i < route[j]) route[j] = i;
                }
            }
        }
        return resolved;
    }
    private static boolean edge(int i, int w, int h) {
        return i % w == 0 || i % w == w - 1 || i / w == 0 || i / w == h - 1;
    }
    private static boolean searchEdge(int i, int w, int h) {
        return i % w == 1 || i % w == w - 2 || i / w == 1 || i / w == h - 2;
    }
    private static Point point(Search s, int i) {
        return new Point(s.minX - 1 + i % (s.width + 2), s.minZ - 1 + i / (s.width + 2));
    }
    private static String fingerprint(Search search, Settings settings, Sample[] samples, int[] route, BitSet mask, DiscoveryKind kind) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update((VERSION + "\n" + kind + "\n" + search + "\n" + settings + "\n").getBytes(java.nio.charset.StandardCharsets.UTF_8));
            ByteBuffer bytes = ByteBuffer.allocate(37);
            for (int i = 0; i < samples.length; i++) {
                Sample s = samples[i]; bytes.clear(); bytes.putDouble(s.hostY).putDouble(s.rechargeMetresPerSecond)
                        .putDouble(s.waterSurfaceY).putDouble(s.observedDischargeCubicMetresPerSecond)
                        .putInt(route[i]).put((byte) (mask.get(i) ? 1 : 0)); digest.update(bytes.array());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) { throw new AssertionError(e); }
    }
    private static final class Budget {
        private final long maximum; private long used;
        private Budget(long maximum) { this.maximum = maximum; }
        private void use() {
            if (used >= maximum) throw fail(Failure.SEARCH_EXHAUSTED_UNKNOWN, "fixed work budget=" + maximum);
            used++;
        }
    }
    private static DiscoveryFailure fail(Failure reason, String detail) { return new DiscoveryFailure(reason, detail); }
}
