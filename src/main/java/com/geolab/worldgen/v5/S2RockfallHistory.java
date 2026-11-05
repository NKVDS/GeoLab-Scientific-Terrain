package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One terminal dry release after frozen v5 history, not equilibrium or a trajectory model. */
public final class S2RockfallHistory {
    public static final String VERSION = "s2-finite-dry-release-history-v6";
    public static final int SPACING = 4;
    private static final double AREA = 16, SOLID_AREA = AREA * .65, PHI = Math.toRadians(35);
    private static final int[] DX = {-1, 1, 0, 0}, DZ = {0, 0, -1, 1};
    /** Coordinates are global integer GRID coordinates, not world metres. */
    public record Event(int sourceGridX, int sourceGridZ, int receiverGridX, int receiverGridZ,
                        double betaRadians, double criticalHeightMetres, double endYear,
                        double releaseDepthMetres, double bedrockSolidCubicMetres,
                        double strippedCoverSolidCubicMetres) {}
    public record Ledger(double originalCoverSolid, double outgoingRockSolid, double outgoingCoverSolid,
                         double incomingRockSolid, double incomingCoverSolid, double finalCoverSolid) {}
    public record Node(S2HillslopeHistory.Node frozen, double bedrockY, double coverMetres,
                       Event outgoing, List<Event> incoming, Ledger ledger) {
        public Node { incoming = List.copyOf(incoming); }
        public double initialY() { return frozen.initialY(); }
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
    public record Column(double bedrockY, double coverMetres) {
        public int rockTop() { return (int) Math.round(bedrockY); }
        public int surfaceTop() { return (int) Math.round(bedrockY + coverMetres); }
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
                initialY[i] = node.initialY();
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
    private record Proposal(int receiver, double depth, double cover, double beta, double critical) {}
    private final S2InheritedRelief inherited;
    private final Map<Key, SurfacePatch> patches = new LinkedHashMap<>(256, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<Key, SurfacePatch> entry) { return size() > 256; }
    };
    public S2RockfallHistory(S2InheritedRelief inherited) { this.inherited = Objects.requireNonNull(inherited); }
    public Column sample(int x, int z) { return sample(x, z, () -> Thread.currentThread().isInterrupted()); }
    public Column sample(int x, int z, BooleanSupplier cancelled) {
        check(cancelled);
        double initial = inherited.elevation(x, z);
        return sampleColumn(x, z, initial, cancelled);
    }
    /** Same frozen v6 field on the bounded halo beyond the playable world edge. */
    Column sampleSupport(int x, int z, BooleanSupplier cancelled) {
        check(cancelled);
        return sampleColumn(x, z, inherited.supportElevation(x, z), cancelled);
    }
    private Column sampleColumn(int x, int z, double initial, BooleanSupplier cancelled) {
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
        return new Column(initial - cut, cover);
    }
    private synchronized SurfacePatch patch(Key key, BooleanSupplier cancelled) {
        check(cancelled);
        SurfacePatch found = patches.get(key);
        if (found != null) return found;
        SurfacePatch ready = new SurfacePatch(evolve(
                inherited::supportElevation, key.x() * 16, key.z() * 16, 17, 17, cancelled));
        check(cancelled);
        patches.put(key, ready);
        return ready;
    }
    public static Patch evolve(S2HillslopeHistory.HeightSource source, int gx, int gz,
                               int width, int depth, BooleanSupplier cancelled) {
        return evolve(source, gx, gz, width, depth, 10_000, cancelled);
    }
    static Patch evolve(S2HillslopeHistory.HeightSource source, int gx, int gz,
                        int width, int depth, double cohesionPa, BooleanSupplier cancelled) {
        if (source == null || cancelled == null || width < 1 || depth < 1 || width > 17 || depth > 17
                || !Double.isFinite(cohesionPa) || cohesionPa < 0
                || gx < Integer.MIN_VALUE + 64 || gz < Integer.MIN_VALUE + 64
                || gx > Integer.MAX_VALUE - 64 || gz > Integer.MAX_VALUE - 64)
            throw new IllegalArgumentException("Unsupported dry release budget");
        check(cancelled);
        // Raw proposal: one ring; active source: two; receiver allocation: three; outgoing: four.
        // Incoming events use this receiver's allocation, so they also fit within four rings.
        int w = width + 8, h = depth + 8;
        var frozen = S2HillslopeHistory.evolve(source, gx - 4, gz - 4, w, h,
                4, 16, 1000, .015, S2WeatheringHistory.RATE, cancelled);
        int n = w * h;
        double[] surface = new double[n], stock = new double[n], scale = new double[n];
        Proposal[] proposals = new Proposal[n];
        Event[] events = new Event[n];
        for (int i = 0; i < n; i++) {
            var node = frozen.nodes().get(i);
            stock[i] = node.coverMetres() * SOLID_AREA;
            surface[i] = node.bedrockY() + node.coverMetres();
        }
        for (int z = 1; z < h - 1; z++) for (int x = 1; x < w - 1; x++) {
            check(cancelled);
            int i = z * w + x, receiver = -1;
            double relief = 0;
            for (int d = 0; d < 4; d++) {
                int other = (z + DZ[d]) * w + x + DX[d];
                double drop = surface[i] - surface[other];
                if (drop > relief) { relief = drop; receiver = other; }
            }
            var node = frozen.nodes().get(i);
            double release = maximumReleaseDepth(node.initialY(), node.bedrockY(), relief);
            double beta = Math.atan2(relief, 4);
            if (receiver < 0 || !(release > 0) || !(beta > PHI)) continue;
            double critical = (4 * cohesionPa / (2700 * 9.81)) * Math.sin(beta) * Math.cos(PHI)
                    / (1 - Math.cos(beta - PHI));
            if (!Double.isFinite(critical) || relief < critical) continue;
            double cover = Math.min(stock[i], release * SOLID_AREA);
            proposals[i] = new Proposal(receiver, release, cover, beta, critical);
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
            for (int d = 0; d < 4; d++) {
                int donor = (z + DZ[d]) * w + x + DX[d];
                Proposal p = proposals[donor];
                if (!active[donor] || p.receiver() != i) continue;
                total += p.depth() * AREA + p.cover();
                minimum = Math.min(minimum, surface[donor] - p.depth() - p.cover() / SOLID_AREA);
            }
            if (total == 0) continue;
            // Reserve floating-point headroom for four rounded debits and accumulated credits.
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
            double before = frozen.nodes().get(i).bedrockY(), after = before - requested;
            double actual = before - after;
            if (!(actual > 0)) continue;
            if (Math.abs(actual - requested) > 4 * Math.ulp(Math.max(Math.abs(before), Math.abs(after))))
                throw new ArithmeticException("Unrepresentable dry rock debit");
            // Scale the FULL proposal, not a new cover-strip minimum at the accepted depth.
            double requestedCover = p.cover() * fraction;
            double cover = stock[i] - (stock[i] - requestedCover);
            int receiverX = p.receiver() % w, receiverZ = p.receiver() / w;
            events[i] = new Event(gx - 4 + x, gz - 4 + z, gx - 4 + receiverX, gz - 4 + receiverZ,
                    p.beta(), p.critical(), 1000, actual, actual * AREA, cover);
        }
        var nodes = new ArrayList<Node>(width * depth);
        for (int z = 4; z < h - 4; z++) for (int x = 4; x < w - 4; x++) {
            int i = z * w + x;
            Event out = events[i];
            var incoming = new ArrayList<Event>();
            double inRock = 0, inCover = 0;
            for (int d = 0; d < 4; d++) {
                Event event = events[(z + DZ[d]) * w + x + DX[d]];
                if (event != null && event.receiverGridX() == gx - 4 + x && event.receiverGridZ() == gz - 4 + z) {
                    incoming.add(event); inRock += event.bedrockSolidCubicMetres();
                    inCover += event.strippedCoverSolidCubicMetres();
                }
            }
            double outRock = out == null ? 0 : out.bedrockSolidCubicMetres();
            double outCover = out == null ? 0 : out.strippedCoverSolidCubicMetres();
            double finalStock = stock[i] - outCover + inRock + inCover;
            var base = frozen.nodes().get(i);
            nodes.add(new Node(base, base.bedrockY() - outRock / AREA, finalStock / SOLID_AREA, out, incoming,
                    new Ledger(stock[i], outRock, outCover, inRock, inCover, finalStock)));
        }
        check(cancelled);
        return new Patch(gx, gz, width, depth, nodes);
    }
    static double maximumReleaseDepth(double initialY, double bedrockY, double relief) {
        double remaining = Math.max(0, bedrockY - (initialY - 2));
        return Math.min(remaining, .2 * relief);
    }
    private static void check(BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled);
        if (cancelled.getAsBoolean()) throw new CancellationException("S2 dry release cancelled");
    }
}
