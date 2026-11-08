package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One dry shallow-slab release on the actual frozen v7 surface, before seasonal snow.
 * Infinite-slope effective-strength approximation for the declared shallow weakened layer.
 * No pore pressure, fracture mechanics, full landslide equilibrium or runout is inferred. */
public final class S2DrySlabHistory {
    public static final String VERSION = "s2-dry-shallow-slab-history-v9";
    public static final int SPACING = 4;
    private static final double AREA = 16, SOLID_AREA = AREA * .65, PHI = Math.toRadians(35);
    private static final int[] DX = {-1, 0, 1, -1, 1, -1, 0, 1};
    private static final int[] DZ = {-1, -1, -1, 0, 0, 1, 1, 1};
    @FunctionalInterface public interface Source { Frozen sample(int gridX, int gridZ); }
    public record Frozen(S2RockfallHistory.Column terrain, double rockFloorY, double cohesionPa) {
        public Frozen(S2RockfallHistory.Column terrain, double rockFloorY) { this(terrain,rockFloorY,10_000); }
        public Frozen {
            Objects.requireNonNull(terrain);
            if (!Double.isFinite(terrain.bedrockY()) || !Double.isFinite(terrain.coverMetres())
                    || terrain.coverMetres() < 0 || !Double.isFinite(rockFloorY)
                    || !Double.isFinite(cohesionPa) || cohesionPa < 0)
                throw new IllegalArgumentException("Invalid frozen slab source");
        }
        public double bedrockY() { return terrain.bedrockY(); }
        public double coverMetres() { return terrain.coverMetres(); }
    }
    /** Coordinates are global integer GRID coordinates, not world metres. */
    public record Event(int sourceGridX, int sourceGridZ, int receiverGridX, int receiverGridZ,
                        double betaRadians, double factorOfSafety, double endYear,
                        double releaseDepthMetres, double bedrockSolidCubicMetres,
                        double strippedCoverSolidCubicMetres) {}
    public record Ledger(double originalCoverSolid, double outgoingRockSolid, double outgoingCoverSolid,
                         double incomingRockSolid, double incomingCoverSolid, double finalCoverSolid) {}
    public record Node(Frozen frozen, double bedrockY, double coverMetres,
                       Event outgoing, List<Event> incoming, Ledger ledger) {
        public Node { incoming = List.copyOf(incoming); }
    }
    public record Patch(int minGridX, int minGridZ, int width, int depth, List<Node> nodes) {
        public Patch { nodes = List.copyOf(nodes); }
        public Node node(int gridX, int gridZ) {
            long x = (long) gridX - minGridX, z = (long) gridZ - minGridZ;
            if (x < 0 || z < 0 || x >= width || z >= depth)
                throw new IllegalArgumentException("Outside published patch");
            return nodes.get((int) z * width + (int) x);
        }
    }
    private record Key(int x, int z) {}
    private static final class SurfacePatch {
        private final int minGridX, minGridZ, width, depth;
        private final double[] initialY, bedrockY, coverMetres;

        private SurfacePatch(Patch patch) {
            minGridX = patch.minGridX();
            minGridZ = patch.minGridZ();
            width = patch.width();
            depth = patch.depth();
            int size = Math.multiplyExact(width, depth);
            initialY = new double[size];
            bedrockY = new double[size];
            coverMetres = new double[size];
            for (int i = 0; i < size; i++) {
                Node node = patch.nodes().get(i);
                initialY[i] = node.frozen().bedrockY();
                bedrockY[i] = node.bedrockY();
                coverMetres[i] = node.coverMetres();
            }
        }

        private int index(int gridX, int gridZ) {
            long x = (long) gridX - minGridX, z = (long) gridZ - minGridZ;
            if (x < 0 || z < 0 || x >= width || z >= depth)
                throw new IllegalArgumentException("Outside published surface patch");
            return (int) z * width + (int) x;
        }

        private double initialY(int index) { return initialY[index]; }
        private double bedrockY(int index) { return bedrockY[index]; }
        private double coverMetres(int index) { return coverMetres[index]; }
    }
    private record Proposal(int receiver, double depth, double cover, double beta, double factor) {}
    private final S2InheritedRelief inherited;
    private final S2RunoffHistory frozen;
    private final S2InheritedRockMass materials;
    private final S2BoundedPatchCache<Key, SurfacePatch> patches = new S2BoundedPatchCache<>(256);
    public S2DrySlabHistory(S2InheritedRelief inherited, S2RunoffHistory frozen) {
        this(inherited,frozen,null);
    }
    public S2DrySlabHistory(S2InheritedRelief inherited, S2RunoffHistory frozen, S2InheritedRockMass materials) {
        this.inherited = Objects.requireNonNull(inherited); this.frozen = Objects.requireNonNull(frozen);
        this.materials = materials;
    }
    public S2RockfallHistory.Column sample(int x, int z) {
        return sample(x, z, () -> Thread.currentThread().isInterrupted());
    }
    public S2RockfallHistory.Column sample(int x, int z, BooleanSupplier cancelled) {
        check(cancelled);
        return sampleColumn(x, z, frozen.sample(x, z, cancelled), cancelled);
    }
    S2RockfallHistory.Column sampleSupport(int x, int z, BooleanSupplier cancelled) {
        check(cancelled);
        return sampleColumn(x, z, frozen.sampleSupport(x, z, cancelled), cancelled);
    }
    private S2RockfallHistory.Column sampleColumn(int x, int z, S2RockfallHistory.Column base,
                                                 BooleanSupplier cancelled) {
        int gx = Math.floorDiv(x, 4), gz = Math.floorDiv(z, 4);
        SurfacePatch patch = patch(new Key(Math.floorDiv(gx, 16), Math.floorDiv(gz, 16)), cancelled);
        double tx = Math.floorMod(x, 4) / 4.0, tz = Math.floorMod(z, 4) / 4.0, cut = 0, cover = 0;
        for (int iz = 0; iz < 2; iz++) for (int ix = 0; ix < 2; ix++) {
            int index = patch.index(gx + ix, gz + iz);
            double weight = (ix == 0 ? 1 - tx : tx) * (iz == 0 ? 1 - tz : tz);
            cut += weight * (patch.initialY(index) - patch.bedrockY(index));
            cover += weight * patch.coverMetres(index);
        }
        check(cancelled);
        return new S2RockfallHistory.Column(base.bedrockY() - cut, cover);
    }
    private SurfacePatch patch(Key key, BooleanSupplier cancelled) {
        return patches.get(key, cancelled, () -> new SurfacePatch(evolve(
                (x, z) -> frozenSource(x,z,cancelled),
                key.x() * 16, key.z() * 16, 17, 17, cancelled)));
    }
    private Frozen frozenSource(int x,int z,BooleanSupplier cancelled) {
        var terrain=frozen.sampleSupport(Math.multiplyExact(x,4),Math.multiplyExact(z,4),cancelled);
        var properties=materials==null ? new S2InheritedRockMass.Properties(2,10_000)
                : materials.sampleSupport(x*4.,z*4.);
        return new Frozen(terrain,inherited.supportElevation(x*4.,z*4.)-properties.verticalThicknessMetres(),
                properties.cohesionPa());
    }
    public static Patch evolve(Source source, int gx, int gz,
                               int width, int depth, BooleanSupplier cancelled) {
        return evolveInternal(source, gx, gz, width, depth, null, 17, 1100, cancelled);
    }
    static Patch evolve(Source source, int gx, int gz,
                        int width, int depth, double cohesionPa, BooleanSupplier cancelled) {
        return evolveInternal(source,gx,gz,width,depth,cohesionPa,17,1100,cancelled);
    }
    static Patch evolveAtYear(Source source, int gx, int gz,
                             int width, int depth, double endYear, BooleanSupplier cancelled) {
        return evolveInternal(source, gx, gz, width, depth, null, 19, endYear, cancelled);
    }
    private static Patch evolveInternal(Source source, int gx, int gz,
                        int width, int depth, Double cohesionOverride, int maxExtent,
                        double endYear, BooleanSupplier cancelled) {
        if (source == null || cancelled == null || width < 1 || depth < 1 || width > maxExtent || depth > maxExtent
                || !Double.isFinite(endYear) || endYear < 0
                || (cohesionOverride != null && (!Double.isFinite(cohesionOverride) || cohesionOverride < 0))
                || gx < Integer.MIN_VALUE + 64 || gz < Integer.MIN_VALUE + 64
                || gx > Integer.MAX_VALUE - 64 || gz > Integer.MAX_VALUE - 64)
            throw new IllegalArgumentException("Unsupported dry release budget");
        check(cancelled);
        // Raw proposal: one ring; active source: two; receiver allocation: three; outgoing: four.
        // Incoming events use this receiver's allocation, so they also fit within four rings.
        int w = width + 8, h = depth + 8;
        int n = w * h;
        var frozen = new ArrayList<Frozen>(n);
        for (int z = 0; z < h; z++) for (int x = 0; x < w; x++) {
            check(cancelled);
            frozen.add(Objects.requireNonNull(source.sample(gx - 4 + x, gz - 4 + z)));
        }
        double[] surface = new double[n], stock = new double[n], scale = new double[n];
        Proposal[] proposals = new Proposal[n];
        Event[] events = new Event[n];
        for (int i = 0; i < n; i++) {
            var node = frozen.get(i);
            stock[i] = node.coverMetres() * SOLID_AREA;
            surface[i] = node.bedrockY() + node.coverMetres();
        }
        for (int z = 1; z < h - 1; z++) for (int x = 1; x < w - 1; x++) {
            check(cancelled);
            int i = z * w + x, receiver = -1;
            double grade = 0;
            for (int d = 0; d < 8; d++) {
                int other = (z + DZ[d]) * w + x + DX[d];
                double drop = surface[i] - surface[other];
                double slope = drop / (4 * Math.hypot(DX[d], DZ[d]));
                if (slope > grade) { grade = slope; receiver = other; }
            }
            var node = frozen.get(i);
            double release = Math.max(0, node.bedrockY() - node.rockFloorY());
            double beta = Math.atan(grade);
            double safety = factorOfSafety(grade, release, cohesionOverride == null ? node.cohesionPa() : cohesionOverride);
            if (receiver < 0 || !(release > 0) || !(safety < 1)) continue;
            double cover = Math.min(stock[i], release * SOLID_AREA);
            proposals[i] = new Proposal(receiver, release, cover, beta, safety);
        }
        boolean[] receivesRaw = new boolean[n], active = new boolean[n];
        for (Proposal proposal : proposals)
            if (proposal != null) receivesRaw[proposal.receiver()] = true;
        // Conservatively suppress any raw receiver's own release, even when its raw inflow
        // is later suppressed or has zero capacity. This keeps sources and receivers disjoint
        // without an iterative dependency that would expand the fixed four-ring halo.
        for (int i = 0; i < n; i++) active[i] = proposals[i] != null && !receivesRaw[i];
        for (int z = 2; z < h - 2; z++) for (int x = 2; x < w - 2; x++) {
            int i = z * w + x;
            double total = 0, minimum = Double.POSITIVE_INFINITY;
            for (int d = 0; d < 8; d++) {
                int donor = (z + DZ[d]) * w + x + DX[d];
                Proposal p = proposals[donor];
                if (!active[donor] || p.receiver() != i) continue;
                total += p.depth() * AREA + p.cover();
                minimum = Math.min(minimum, surface[donor] - p.depth() - p.cover() / SOLID_AREA);
            }
            if (total == 0) continue;
            // Reserve floating-point headroom for eight rounded debits and accumulated credits.
            double reserve = 128 * Math.ulp(Math.max(Math.abs(minimum), Math.abs(surface[i])));
            // A full proposal whose donor would end below this receiver has zero capacity;
            // conservatively suppress that receiving group instead of iterating to equilibrium.
            double capacity = Math.max(0, minimum - surface[i] - reserve) * SOLID_AREA;
            scale[i] = Math.min(1, capacity / total);
        }
        for (int z = 3; z < h - 3; z++) for (int x = 3; x < w - 3; x++) {
            check(cancelled);
            int i = z * w + x;
            Proposal p = proposals[i];
            if (!active[i] || !(scale[p.receiver()] > 0)) continue;
            double fraction = scale[p.receiver()], requested = p.depth() * fraction;
            double before = frozen.get(i).bedrockY(), after = before - requested;
            double actual = before - after;
            if (!(actual > 0)) continue;
            if (Math.abs(actual - requested) > 4 * Math.ulp(Math.max(Math.abs(before), Math.abs(after))))
                throw new ArithmeticException("Unrepresentable dry rock debit");
            // Scale the FULL proposal, not a new cover-strip minimum at the accepted depth.
            double requestedCover = p.cover() * fraction;
            double cover = stock[i] - (stock[i] - requestedCover);
            int receiverX = p.receiver() % w, receiverZ = p.receiver() / w;
            events[i] = new Event(gx - 4 + x, gz - 4 + z, gx - 4 + receiverX, gz - 4 + receiverZ,
                    p.beta(), p.factor(), endYear, actual, actual * AREA, cover);
        }
        var nodes = new ArrayList<Node>(width * depth);
        for (int z = 4; z < h - 4; z++) for (int x = 4; x < w - 4; x++) {
            int i = z * w + x;
            Event out = events[i];
            var incoming = new ArrayList<Event>();
            double inRock = 0, inCover = 0;
            for (int d = 0; d < 8; d++) {
                Event event = events[(z + DZ[d]) * w + x + DX[d]];
                if (event != null && event.receiverGridX() == gx - 4 + x && event.receiverGridZ() == gz - 4 + z) {
                    incoming.add(event); inRock += event.bedrockSolidCubicMetres();
                    inCover += event.strippedCoverSolidCubicMetres();
                }
            }
            double outRock = out == null ? 0 : out.bedrockSolidCubicMetres();
            double outCover = out == null ? 0 : out.strippedCoverSolidCubicMetres();
            double finalStock = stock[i] - outCover + inRock + inCover;
            var base = frozen.get(i);
            nodes.add(new Node(base, base.bedrockY() - outRock / AREA, finalStock / SOLID_AREA, out, incoming,
                    new Ledger(stock[i], outRock, outCover, inRock, inCover, finalStock)));
        }
        check(cancelled);
        return new Patch(gx, gz, width, depth, nodes);
    }
    /** Vertical layer thickness h; tau=rho*g*h*sin(beta)*cos(beta),
     * sigma=rho*g*h*cos(beta)^2; dry resistance=c+sigma*tan(phi). */
    public static double factorOfSafety(double grade, double verticalThickness, double cohesionPa) {
        if (!Double.isFinite(grade) || grade < 0 || !Double.isFinite(verticalThickness)
                || verticalThickness < 0 || !Double.isFinite(cohesionPa) || cohesionPa < 0)
            throw new IllegalArgumentException("Invalid dry slope stress input");
        if (grade == 0 || verticalThickness == 0) return Double.POSITIVE_INFINITY;
        double normal = 2700 * 9.81 * verticalThickness / (1 + grade * grade);
        double shear = normal * grade;
        if (!(shear > 0) || !Double.isFinite(shear)) return Double.POSITIVE_INFINITY;
        return (cohesionPa + normal * Math.tan(PHI)) / shear;
    }
    private static void check(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException("S2 dry release cancelled");
    }
}
