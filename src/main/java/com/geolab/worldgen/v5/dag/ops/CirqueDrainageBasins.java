package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;
import java.util.BitSet;
import java.util.Comparator;
import java.util.PriorityQueue;
import java.util.function.Consumer;

/**
 * Terrain-only evidence for a cirque: a broad, low-gradient floor upstream of a
 * drainage opening with steep relief on the head and both flanks. Based on the
 * outlet-first delineation in Li et al., AutoCirque (2022), not a port of it.
 * The routing potential crosses sills without raising the actual surface.
 */
final class CirqueDrainageBasins {
    private static final int MIN_FLOOR_NODES = 9;
    private static final int OUTLET_CHECK = 5;
    // S2's final terrain has one-metre vertical resolution. Sub-block variation
    // in a routing surface (such as LiDAR noise over water) is not an opening.
    private static final double MIN_RESOLVED_DROP_METRES = 1;
    private static final double FLOOR_GRADE = Math.tan(Math.toRadians(15));
    private static final double WALL_GRADE = Math.tan(Math.toRadians(31));
    private static final int[] DX = {1, 1, 0, -1, -1, -1, 0, 1};
    private static final int[] DZ = {0, 1, 1, 1, 0, -1, -1, -1};
    private static final double[] DIST = {1, Math.sqrt(2), 1, Math.sqrt(2), 1, Math.sqrt(2), 1, Math.sqrt(2)};

    record Basin(int outlet, BitSet floor, BitSet upstream, int upstreamCells, double floorWidth, double floorLength,
                 double headRelief, double leftRelief, double rightRelief, double outletDrop) {}
    enum Rejection { SMALL_CATCHMENT, DOWNSTREAM_EDGE, UNRESOLVED_DROP, UPSTREAM_EDGE, TOO_FEW_FLOOR_NODES,
        NARROW_FLOOR, NO_FLOOR_TO_OUTLET_RELIEF, MISSING_WALL_SECTOR }
    private record Frontier(int node, double potential, int arrival) {}
    private final int side;
    private final double spacing;
    private final double[] surface, potential;
    private final int[] downstream, firstUpstream, nextUpstream, contributingCells;

    CirqueDrainageBasins(int side, double spacing, double[] surface) {
        if (side < 3 || (long) side * side != surface.length || !Double.isFinite(spacing) || spacing <= 0)
            throw new IllegalArgumentException("Invalid cirque survey grid");
        this.side = side;
        this.spacing = spacing;
        this.surface = surface.clone();
        int size = surface.length;
        potential = new double[size];
        Arrays.fill(potential, Double.POSITIVE_INFINITY);
        downstream = new int[size];
        Arrays.fill(downstream, -1);
        int[] order = new int[size];
        var frontier = new PriorityQueue<>(Comparator.comparingDouble(Frontier::potential)
                .thenComparingInt(Frontier::arrival));
        int arrival = 0;
        for (int i = 0; i < size; i++) {
            if (!Double.isFinite(surface[i])) throw new IllegalArgumentException("Non-finite cirque terrain");
            if (!edge(i)) continue;
            potential[i] = surface[i];
            frontier.add(new Frontier(i, potential[i], arrival++));
        }
        for (int n = 0; n < size; n++) {
            int node = frontier.remove().node;
            order[n] = node;
            for (int d = 0; d < DX.length; d++) {
                int other = neighbor(node, d);
                if (other < 0 || Double.isFinite(potential[other])) continue;
                potential[other] = Math.max(surface[other], potential[node]);
                downstream[other] = node;
                frontier.add(new Frontier(other, potential[other], arrival++));
            }
        }
        firstUpstream = new int[size];
        nextUpstream = new int[size];
        contributingCells = new int[size];
        Arrays.fill(firstUpstream, -1);
        Arrays.fill(contributingCells, 1);
        for (int n = size - 1; n >= 0; n--) {
            int node = order[n];
            if (edge(node)) continue;
            double best = 0;
            for (int d = 0; d < DX.length; d++) {
                int other = neighbor(node, d);
                double grade = (potential[node] - potential[other]) / DIST[d];
                if (grade <= best) continue;
                best = grade;
                downstream[node] = other;
            }
            int receiver = downstream[node];
            nextUpstream[node] = firstUpstream[receiver];
            firstUpstream[receiver] = node;
            contributingCells[receiver] += contributingCells[node];
        }
    }

    int downstream(int node) { return downstream[node]; }
    double routingElevation(int node) { return potential[node]; }

    Basin measure(int outlet) { return measure(outlet, null); }

    Basin measure(int outlet, Consumer<String> trace) { return measure(outlet, trace, null); }

    Basin measure(int outlet, Consumer<String> trace, Consumer<Rejection> rejected) {
        if (edge(outlet)) return reject(rejected, Rejection.DOWNSTREAM_EDGE);
        if (contributingCells[outlet] < MIN_FLOOR_NODES) return reject(rejected, Rejection.SMALL_CATCHMENT);
        int next = outlet;
        double lower = surface[outlet];
        for (int step = 0; step < OUTLET_CHECK; step++) {
            next = downstream[next];
            if (edge(next)) return reject(rejected, Rejection.DOWNSTREAM_EDGE);
            lower = Math.min(lower, surface[next]);
        }
        double drop = potential[outlet] - potential[next];
        if (drop < MIN_RESOLVED_DROP_METRES) return reject(rejected, Rejection.UNRESOLVED_DROP);

        var upstream = new BitSet(surface.length);
        var floor = new BitSet(surface.length);
        int[] queue = new int[contributingCells[outlet]];
        queue[0] = outlet;
        upstream.set(outlet);
        floor.set(outlet);
        for (int k = 0, tail = 1; k < tail; k++) {
            int node = queue[k];
            // Drainage against the survey edge has no observed divide.
            for (int d = 0; d < DX.length; d++) if (edge(neighbor(node, d))) {
                if (trace != null) trace.accept("upstream reaches sample edge at node " + node);
                return reject(rejected, Rejection.UPSTREAM_EDGE);
            }
            for (int child = firstUpstream[node]; child >= 0; child = nextUpstream[child]) {
                queue[tail++] = child;
                upstream.set(child);
                if (floor.get(node) && Math.abs(surface[child] - surface[node]) <= FLOOR_GRADE * distance(child, node))
                    floor.set(child);
            }
        }
        // Reconnect floor cells across a sill or a narrow channel thalweg by using
        // the basin's widest connected gentle surface, not a one-cell flow path.
        floor = broadestFloor(outlet, upstream, floor);
        int count = floor.cardinality();
        if (trace != null) trace.accept("floor=" + count + " upstream=" + queue.length + " downstream_drop=" + drop);
        if (count < MIN_FLOOR_NODES) return reject(rejected, Rejection.TOO_FEW_FLOOR_NODES);
        double meanX = 0, meanZ = 0, meanY = 0;
        for (int i = floor.nextSetBit(0); i >= 0; i = floor.nextSetBit(i + 1)) {
            meanX += i % side; meanZ += i / side; meanY += surface[i];
        }
        meanX /= count; meanZ /= count; meanY /= count;
        double xx = 0, zz = 0, xz = 0;
        for (int i = floor.nextSetBit(0); i >= 0; i = floor.nextSetBit(i + 1)) {
            double x = i % side - meanX, z = i / side - meanZ;
            xx += x * x; zz += z * z; xz += x * z;
        }
        // Equivalent rectangular widths from the covariance of the floor nodes.
        double spread = Math.hypot(xx - zz, 2 * xz);
        double width = spacing * Math.sqrt(Math.max(0, 6 * (xx + zz - spread) / count));
        double length = spacing * Math.sqrt(6 * (xx + zz + spread) / count);
        if (trace != null) trace.accept("width=" + width + " length=" + length);
        if (width < 2 * spacing || 3 * width < length) return reject(rejected, Rejection.NARROW_FLOOR);
        double ix = meanX - outlet % side, iz = meanZ - outlet / side;
        double axis = Math.hypot(ix, iz);
        if (axis < 1 || lower >= meanY) return reject(rejected, Rejection.NO_FLOOR_TO_OUTLET_RELIEF);
        double head = 0, left = 0, right = 0;
        for (int i = upstream.nextSetBit(0); i >= 0; i = upstream.nextSetBit(i + 1)) {
            if (floor.get(i) || surface[i] <= meanY + spacing) continue;
            int d = directionDown(i, downstream[i]);
            if (d < 0 || !steepWall(surface[i] - surface[downstream[i]], spacing * DIST[d])) continue;
            double x = i % side - meanX, z = i / side - meanZ;
            double along = (ix * x + iz * z) / axis, across = (ix * z - iz * x) / axis;
            if (along > Math.abs(across)) head = Math.max(head, surface[i] - meanY);
            else if (along >= -Math.abs(across)) {
                if (across > 0) left = Math.max(left, surface[i] - meanY);
                else right = Math.max(right, surface[i] - meanY);
            }
        }
        if (trace != null) trace.accept("head=" + head + " left=" + left + " right=" + right);
        return head > 0 && left > 0 && right > 0
                ? new Basin(outlet, floor, upstream, queue.length, width, length, head, left, right, drop)
                : reject(rejected, Rejection.MISSING_WALL_SECTOR);
    }

    private static Basin reject(Consumer<Rejection> rejected, Rejection reason) {
        if (rejected != null) rejected.accept(reason);
        return null;
    }

    static boolean steepWall(double rise, double run) { return rise >= WALL_GRADE * run; }

    boolean occupiedFloorBelow(int toe, Basin basin, BitSet ice) {
        int node = toe;
        // A wall foot can be one or two cells above the broad floor on the same
        // occupied drainage route; a disconnected ice patch is not evidence.
        for (int step = 0; step <= 2 && node >= 0 && ice.get(node); step++, node = downstream[node]) {
            if (!basin.floor.get(node)) continue;
            int first = -1;
            for (int d = 0; d < DX.length; d++) {
                int other = neighbor(node, d);
                if (other < 0 || !ice.get(other) || !basin.floor.get(other)) continue;
                if (first >= 0) return true;
                first = other;
            }
            if (first >= 0) for (int d = 0; d < DX.length; d++) {
                int other = neighbor(first, d);
                if (other >= 0 && other != node && ice.get(other) && basin.floor.get(other)) return true;
            }
        }
        return false;
    }

    boolean reachedByIce(int toe, Basin basin, int wallStages, int[] flow) {
        if (wallStages == 0 || !basin.upstream.get(toe)) return false;
        int[] queue = new int[basin.upstreamCells];
        var seen = new BitSet(surface.length);
        for (int remaining = wallStages; remaining != 0; remaining &= remaining - 1) {
            int phase = Integer.numberOfTrailingZeros(remaining);
            if (((flow[toe] >>> (4 * phase)) & 15) == 0) continue;
            seen.clear();
            seen.set(toe);
            queue[0] = toe;
            int floorCells = 0;
            for (int head = 0, tail = 1; head < tail; head++) {
                int node = queue[head];
                if (basin.floor.get(node) && ++floorCells >= 3) return true;
                int directions = (flow[node] >>> (4 * phase)) & 15;
                for (int bits = directions; bits != 0; bits &= bits - 1) {
                    int other = CirqueFlowEvidence.neighbor(node, Integer.numberOfTrailingZeros(bits), side);
                    if (other < 0 || seen.get(other) || !basin.upstream.get(other)) continue;
                    seen.set(other);
                    queue[tail++] = other;
                }
            }
        }
        return false;
    }

    private BitSet broadestFloor(int outlet, BitSet upstream, BitSet outletFloor) {
        var gentle = new BitSet(surface.length);
        for (int i = upstream.nextSetBit(0); i >= 0; i = upstream.nextSetBit(i + 1)) {
            // A longitudinally gentle but transversely steep gully is not a floor.
            for (int d = 0; d < DX.length; d++) {
                int a = neighbor(i, d), b = neighbor(i, (d + 2) % DX.length);
                if (gentleLink(i, a) && gentleLink(i, b)) {
                    gentle.set(i);
                    break;
                }
            }
        }
        var best = new BitSet(surface.length);
        int[] queue = new int[gentle.cardinality()];
        while (!gentle.isEmpty()) {
            int start = gentle.nextSetBit(0);
            int tail = 1;
            queue[0] = start;
            gentle.clear(start);
            var component = new BitSet(surface.length);
            for (int k = 0; k < tail; k++) {
                int node = queue[k];
                component.set(node);
                for (int d = 0; d < DX.length; d++) {
                    int other = neighbor(node, d);
                    if (!gentle.get(other) || !gentleLink(node, other)) continue;
                    gentle.clear(other);
                    queue[tail++] = other;
                }
            }
            // A separate high terrace does not become the basin floor. Permit a
            // filled depression to connect across its actual drainage saddle.
            boolean drainsGently = component.intersects(outletFloor);
            if (!drainsGently) for (int i = component.nextSetBit(0); i >= 0; i = component.nextSetBit(i + 1)) {
                if (potential[i] > surface[i] && potential[i] == potential[outlet]) {
                    drainsGently = true;
                    break;
                }
            }
            if (drainsGently && tail > best.cardinality()) best = component;
        }
        return best;
    }

    private int directionDown(int from, int to) {
        if (to < 0) return -1;
        int dx = to % side - from % side, dz = to / side - from / side;
        for (int d = 0; d < DX.length; d++) if (DX[d] == dx && DZ[d] == dz) return d;
        return -1;
    }

    private double distance(int a, int b) {
        return spacing * (a % side == b % side || a / side == b / side ? 1 : Math.sqrt(2));
    }

    private boolean gentleLink(int a, int b) {
        return b >= 0 && Math.abs(surface[a] - surface[b]) <= FLOOR_GRADE * distance(a, b);
    }

    private int neighbor(int node, int d) {
        int x = node % side + DX[d], z = node / side + DZ[d];
        return x >= 0 && x < side && z >= 0 && z < side ? z * side + x : -1;
    }

    private boolean edge(int node) {
        return node < 0 || node % side == 0 || node % side == side - 1 || node / side == 0 || node / side == side - 1;
    }
}
