package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Bounded closed-headwater cover transport, not a complete watershed or hydraulic solver. */
public final class S2RunoffHistory {
    public static final String VERSION = "s2-closed-headwater-runoff-v7";
    public static final int SPACING = 4, UPSTREAM_ROUNDS = 8;
    public static final double RUNOFF_METRES_PER_YEAR = .5, START_YEAR = 1000, END_YEAR = 1100;
    public static final double TRANSPORT_EFFICIENCY = .001;
    private static final double AREA = 16, SOLID_AREA = AREA * .65;
    // Eight upstream rounds plus receiver allocation and incoming-event dependencies.
    private static final int HALO = UPSTREAM_ROUNDS + 4;
    @FunctionalInterface public interface FrozenSource {
        S2RockfallHistory.Column sample(int gridX, int gridZ);
    }
    public record Point(int gridX, int gridZ) {}
    public record Event(Point source, Point receiver, double contributingAreaSquareMetres,
                        double runoffCubicMetresPerYear, double slope,
                        double startYear, double endYear, double solidCubicMetres,
                        double detachedRockCubicMetres) {
        public Event(Point source, Point receiver, double area, double runoff, double slope,
                     double start, double end, double solid) {
            this(source, receiver, area, runoff, slope, start, end, solid, 0);
        }
    }
    /** Optional detachment capacity in vertical metres, evaluated only on certified drainage. */
    @FunctionalInterface interface Detachment {
        double depth(int gridX, int gridZ, S2RockfallHistory.Column base, double runoff, double slope);
    }
    public record Node(S2RockfallHistory.Column frozen, Point receiver,
                       double observedAreaSquareMetres, boolean upstreamComplete,
                       Event outgoing, List<Event> incoming, double finalCoverMetres) {
        public Node { incoming = List.copyOf(incoming); }
        public double incomingSolid() { return incoming.stream().mapToDouble(Event::solidCubicMetres).sum(); }
        public double outgoingSolid() { return outgoing == null ? 0 : outgoing.solidCubicMetres(); }
        public double detachedRock() { return outgoing == null ? 0 : outgoing.detachedRockCubicMetres(); }
        public double bedrockY() { return frozen.bedrockY() - detachedRock() / AREA; }
    }
    public record Patch(int minGridX, int minGridZ, int width, int depth, List<Node> nodes) {
        public Patch { nodes = List.copyOf(nodes); }
        public Node node(int gridX, int gridZ) {
            long x = (long) gridX - minGridX, z = (long) gridZ - minGridZ;
            if (x < 0 || z < 0 || x >= width || z >= depth)
                throw new IllegalArgumentException("Outside runoff patch");
            return nodes.get((int) z * width + (int) x);
        }
    }
    private record Key(int x, int z) {}
    private static final class SurfacePatch {
        private final int minGridX, minGridZ, width, depth;
        private final double[] finalCoverMetres;

        private SurfacePatch(Patch patch) {
            minGridX = patch.minGridX();
            minGridZ = patch.minGridZ();
            width = patch.width();
            depth = patch.depth();
            int size = Math.multiplyExact(width, depth);
            finalCoverMetres = new double[size];
            for (int i = 0; i < size; i++)
                finalCoverMetres[i] = patch.nodes().get(i).finalCoverMetres();
        }

        private double finalCoverMetres(int gridX, int gridZ) {
            long x = (long) gridX - minGridX, z = (long) gridZ - minGridZ;
            if (x < 0 || z < 0 || x >= width || z >= depth)
                throw new IllegalArgumentException("Outside runoff surface patch");
            return finalCoverMetres[(int) z * width + (int) x];
        }
    }
    private final S2RockfallHistory frozen;
    private final S2BoundedPatchCache<Key, SurfacePatch> patches = new S2BoundedPatchCache<>(256);
    public S2RunoffHistory(S2RockfallHistory frozen) { this.frozen = Objects.requireNonNull(frozen); }
    public S2RockfallHistory.Column sample(int x, int z) {
        return sample(x, z, () -> Thread.currentThread().isInterrupted());
    }
    public S2RockfallHistory.Column sample(int x, int z, BooleanSupplier cancelled) {
        check(cancelled);
        var base = frozen.sample(x, z, cancelled);
        return evolvedColumn(x, z, base, cancelled);
    }
    /** Same surface in the bounded support halo needed by later local histories. */
    S2RockfallHistory.Column sampleSupport(int x, int z, BooleanSupplier cancelled) {
        check(cancelled);
        return evolvedColumn(x, z, frozen.sampleSupport(x, z, cancelled), cancelled);
    }
    private S2RockfallHistory.Column evolvedColumn(int x, int z, S2RockfallHistory.Column base,
                                                  BooleanSupplier cancelled) {
        int gx = Math.floorDiv(x, SPACING), gz = Math.floorDiv(z, SPACING);
        SurfacePatch patch = patch(new Key(Math.floorDiv(gx, 16), Math.floorDiv(gz, 16)), cancelled);
        double tx = Math.floorMod(x, SPACING) / 4.0, tz = Math.floorMod(z, SPACING) / 4.0;
        double cover = 0;
        // v6 cover already uses this bilinear grid. Replace it with the evolved cover;
        // preserve the actual continuous v6 bedrock, not an interpolated rock template.
        for (int iz = 0; iz < 2; iz++) for (int ix = 0; ix < 2; ix++) {
            double weight = (ix == 0 ? 1 - tx : tx) * (iz == 0 ? 1 - tz : tz);
            cover += weight * patch.finalCoverMetres(gx + ix, gz + iz);
        }
        check(cancelled);
        return new S2RockfallHistory.Column(base.bedrockY(), cover);
    }
    private SurfacePatch patch(Key key, BooleanSupplier cancelled) {
        return patches.get(key, cancelled, () -> new SurfacePatch(evolve(
                (x, z) -> frozen.sampleSupport(Math.multiplyExact(x, 4),
                        Math.multiplyExact(z, 4), cancelled),
                key.x() * 16, key.z() * 16, 17, 17, cancelled)));
    }

    public static Patch evolve(FrozenSource source, int gx, int gz, int width, int depth,
                               BooleanSupplier cancelled) {
        return evolve(source, gx, gz, width, depth, RUNOFF_METRES_PER_YEAR, cancelled);
    }
    static Patch evolve(FrozenSource source, int gx, int gz, int width, int depth,
                        double runoffMetresPerYear, BooleanSupplier cancelled) {
        return evolve(source, gx, gz, width, depth, runoffMetresPerYear, START_YEAR, END_YEAR, null, cancelled);
    }
    static Patch evolve(FrozenSource source, int gx, int gz, int width, int depth,
                        double runoffMetresPerYear, double startYear, double endYear,
                        Detachment detachment, BooleanSupplier cancelled) {
        if (!Double.isFinite(startYear) || !Double.isFinite(endYear) || endYear <= startYear)
            throw new IllegalArgumentException("Invalid runoff interval");
        if (source == null || cancelled == null || width < 1 || depth < 1 || width > 17 || depth > 17
                || gx < Integer.MIN_VALUE + 64 || gz < Integer.MIN_VALUE + 64
                || gx > Integer.MAX_VALUE - 64 || gz > Integer.MAX_VALUE - 64
                || !Double.isFinite(runoffMetresPerYear) || runoffMetresPerYear < 0)
            throw new IllegalArgumentException("Unsupported headwater transport budget");
        int w = width + 2 * HALO, h = depth + 2 * HALO, n = w * h;
        var base = new S2RockfallHistory.Column[n];
        double[] surface = new double[n], grade = new double[n];
        int[] receiver = new int[n];
        Arrays.fill(receiver, -1);
        boolean[] resolved = new boolean[n];
        for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {
            check(cancelled);
            int i = z * w + x;
            base[i] = Objects.requireNonNull(source.sample(gx - HALO + x, gz - HALO + z));
            surface[i] = base[i].bedrockY() + base[i].coverMetres();
            if (!Double.isFinite(base[i].bedrockY()) || !Double.isFinite(base[i].coverMetres())
                    || base[i].coverMetres() < 0 || !Double.isFinite(surface[i]))
                throw new IllegalArgumentException("Invalid frozen surface");
        }
        // Strict downhill D8; lexicographic global z/x order breaks exact slope ties.
        // Equal-height neighbours remain unresolved: no invented flat spillway or pit filling.
        for (int z = 1; z < h - 1; z++) for (int x = 1; x < w - 1; x++) {
            int i = z * w + x;
            resolved[i] = true;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                int j = i + dz * w + dx;
                double drop = surface[i] - surface[j];
                if (!Double.isFinite(drop)) throw new IllegalArgumentException("Nonfinite grade");
                if (drop == 0) resolved[i] = false;
                double slope = drop / (SPACING * (dx != 0 && dz != 0 ? StrictMath.sqrt(2) : 1));
                if (slope > grade[i]) { grade[i] = slope; receiver[i] = j; }
            }
        }
        double[] area = new double[n]; Arrays.fill(area, AREA);
        boolean[] complete = new boolean[n];
        for (int round = 0; round < UPSTREAM_ROUNDS; round++) {
            check(cancelled);
            double[] next = new double[n]; Arrays.fill(next, AREA);
            boolean[] closed = new boolean[n];
            for (int z = 1; z < h - 1; z++) for (int x = 1; x < w - 1; x++) {
                int i = z * w + x;
                closed[i] = resolved[i];
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int donor = i + dz * w + dx;
                    // An unresolved neighbour might contribute through an unobserved flat.
                    closed[i] &= resolved[donor];
                    if (receiver[donor] == i) {
                        next[i] += area[donor]; closed[i] &= complete[donor];
                    }
                }
            }
            area = next; complete = closed;
        }
        double[] proposal = new double[n], scale = new double[n], rock = new double[n];
        for (int i = 0; i < n; i++) {
            if (!complete[i] || receiver[i] < 0) continue;
            // Q is prescribed effective runoff, NOT observed water. Dimensionless efficiency
            // times Q times slope times duration is an uncalibrated solid-volume capacity.
            if (detachment != null) {
                double cut = detachment.depth(gx - HALO + i % w, gz - HALO + i / w, base[i],
                        runoffMetresPerYear * area[i], grade[i]);
                if (!Double.isFinite(cut) || cut < 0) throw new IllegalArgumentException("Invalid detachment capacity");
                rock[i] = cut * AREA;
            }
            double potential = TRANSPORT_EFFICIENCY * runoffMetresPerYear * area[i] * grade[i]
                    * (endYear - startYear);
            double headroom = .25 * (surface[i] - surface[receiver[i]]) * SOLID_AREA;
            proposal[i] = Math.min(base[i].coverMetres() * SOLID_AREA + rock[i], Math.min(potential, headroom));
        }
        for (int z = 1; z < h - 1; z++) for (int x = 1; x < w - 1; x++) {
            int i = z * w + x;
            double total = 0, minimum = Double.POSITIVE_INFINITY;
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                int donor = i + dz * w + dx;
                if (receiver[donor] != i || !(proposal[donor] > 0)) continue;
                total += proposal[donor];
                minimum = Math.min(minimum, surface[donor] - proposal[donor] / SOLID_AREA);
            }
            if (!(total > 0)) continue;
            double reserve = 128 * Math.ulp(Math.max(Math.abs(minimum), Math.abs(surface[i])));
            scale[i] = Math.min(1, Math.max(0, minimum - surface[i] - reserve) * SOLID_AREA / total);
        }
        Event[] events = new Event[n];
        for (int i = 0; i < n; i++) {
            check(cancelled);
            int j = receiver[i];
            if (j < 0 || !(proposal[i] > 0) || !(scale[j] > 0)) continue;
            double stock = base[i].coverMetres() * SOLID_AREA;
            double requested = proposal[i] * scale[j];
            double cover = stock - (stock - Math.min(stock, requested));
            double detached = 0;
            if (detachment != null && requested > stock) {
                // Quantize to an actual representable bed lowering; never create sediment
                // for a sub-ULP cut, or round the cut above its stock/capacity budget.
                double limit = Math.min(rock[i], requested - stock) / AREA;
                double bed = base[i].bedrockY() - limit;
                if (base[i].bedrockY() - bed > limit) bed = Math.nextUp(bed);
                detached = Math.max(0, base[i].bedrockY() - bed) * AREA;
            }
            double actual = cover + detached;
            if (!(actual > 0)) continue;
            events[i] = new Event(point(i, w, gx, gz), point(j, w, gx, gz), area[i],
                    runoffMetresPerYear * area[i], grade[i], startYear, endYear, actual, detached);
        }
        var nodes = new ArrayList<Node>(width * depth);
        for (int z = HALO; z < h - HALO; z++) for (int x = HALO; x < w - HALO; x++) {
            int i = z * w + x;
            var incoming = new ArrayList<Event>();
            double stock = base[i].coverMetres() * SOLID_AREA;
            if (events[i] != null) {
                // Cover is entrained first. Bedrock becomes porous cover only at the receiver.
                stock -= Math.min(stock, events[i].solidCubicMetres() - events[i].detachedRockCubicMetres());
            }
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                int donor = i + dz * w + dx;
                if (receiver[donor] == i && events[donor] != null) {
                    incoming.add(events[donor]); stock += events[donor].solidCubicMetres();
                }
            }
            nodes.add(new Node(base[i], receiver[i] < 0 ? null : point(receiver[i], w, gx, gz),
                    area[i], complete[i], events[i], incoming, stock / SOLID_AREA));
        }
        check(cancelled);
        return new Patch(gx, gz, width, depth, nodes);
    }
    private static Point point(int i, int w, int gx, int gz) {
        return new Point(gx - HALO + i % w, gz - HALO + i / w);
    }
    private static void check(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if (cancelled.getAsBoolean()) throw new CancellationException("S2 runoff cancelled");
    }
}
