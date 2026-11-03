package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.*;
import java.util.function.BooleanSupplier;
import com.geolab.worldgen.v5.S2DrainageSurvey.*;

/** Unsmoothed candidate axes, not evidence of real valleys or paleoglaciers.
 * Validates inherited snapshot consistency, not source authenticity. */
public final class S2InheritedValleyAxis {
    public static final String VERSION = "s2-inherited-valley-axis-v1";
    public static final long MAX_WORK = 20_000_000;
    private static final int MAX_SAMPLES = 262_144;
    private static final Comparator<Point> ORDER = Comparator.comparingInt(Point::gridZ).thenComparingInt(Point::gridX);
    public enum Status { COMPLETE, REJECTED, CANCELLED, WORK_BUDGET }
    public record Point3(double x, double y, double z) {}
    public record Axis(String id, String parentAxisId, Point3 junctionPoint, List<Point3> headToTerminal) {
        public Axis { headToTerminal = List.copyOf(headToTerminal); }
        public String joinsAxisId() { return parentAxisId; }
    }
    public record Result(Status status, String sourceIdentity, String networkFingerprint, Point terminal,
                         Point downstream, Terminal terminalKind, List<Axis> axes, String fingerprint) {
        public Result { axes = List.copyOf(axes); }
    }
    private record Pending(Point start, String parent, Point junction) {}
    private static final class Halt extends RuntimeException {
        final Status status;
        Halt(Status status) { this.status = status; }
    }
    private static final class Work {
        long remaining;
        final BooleanSupplier cancelled;
        Work(long limit, BooleanSupplier cancelled) { remaining = limit; this.cancelled = cancelled; }
        void step() {
            if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new Halt(Status.CANCELLED);
            if (remaining-- <= 0) throw new Halt(Status.WORK_BUDGET);
        }
    }
    private S2InheritedValleyAxis() {}
    /** Requests above MAX_WORK are rejected atomically with WORK_BUDGET, not silently clamped. */
    public static Result compile(Network network, long maxWork, BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled);
            if (maxWork > MAX_WORK) throw new Halt(Status.WORK_BUDGET);
            Work work = new Work(maxWork, cancelled);
            work.step();
            Map<Point, Node> nodes = validate(network, work);
            Map<Point, Point3> geometry = new HashMap<>();
            for (Node n : network.nodes()) { work.step(); geometry.put(n.point(), new Point3(n.point().gridX() * 4.0, n.surfaceY(), n.point().gridZ() * 4.0)); }
            List<Axis> axes = new ArrayList<>();
            ArrayDeque<Pending> pending = new ArrayDeque<>();
            pending.add(new Pending(network.terminal(), null, null));
            while (!pending.isEmpty()) {
                work.step(); Pending task = pending.removeFirst();
                List<Point3> path = new ArrayList<>();
                List<Pending> branches = new ArrayList<>();
                Point at = task.start(), head = at;
                while (at != null) {
                    work.step(); Node n = nodes.get(at); path.add(geometry.get(at)); head = at;
                    List<Point> donors = new ArrayList<>(n.donors());
                    donors.sort((a,b) -> { work.step(); return ORDER.compare(a,b); });
                    for (Point donor : donors) { work.step(); if (!donor.equals(n.mainDonor())) branches.add(new Pending(donor, null, at)); }
                    at = n.mainDonor();
                }
                for (int left = 0, right = path.size() - 1; left < right; left++, right--) { work.step(); Collections.swap(path, left, right); }
                String id = task.junction() == null ? "root:" + coordinate(network.terminal())
                        : "branch:" + coordinate(head) + "->" + coordinate(task.junction());
                for (Pending branch : branches) { work.step(); pending.addLast(new Pending(branch.start(), id, branch.junction())); }
                if (task.junction() != null) path.add(geometry.get(task.junction()));
                axes.add(new Axis(id, task.parent(), geometry.get(task.junction()), path));
            }
            MessageDigest digest = digest();
            for (String value : List.of(VERSION, network.sourceIdentity(), network.fingerprint(), network.terminal().toString(), network.terminalKind().toString())) hash(digest, value);
            for (Axis axis : axes) { work.step(); hash(digest, axis.id()); hash(digest, String.valueOf(axis.parentAxisId())); for (Point3 p : axis.headToTerminal()) { work.step(); hash(digest, p.toString()); } }
            work.step();
            return new Result(Status.COMPLETE, network.sourceIdentity(), network.fingerprint(), network.terminal(), network.downstream(), network.terminalKind(), axes, HexFormat.of().formatHex(digest.digest()));
        } catch (Halt halt) { return empty(halt.status); }
        catch (IllegalArgumentException | NullPointerException | ArithmeticException invalid) { return empty(Status.REJECTED); }
    }
    private static Result empty(Status status) { return new Result(status, null, null, null, null, null, List.of(), null); }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Inconsistent drainage snapshot"); }
    private static Map<Point, Node> validate(Network net, Work w) {
        require(net != null && net.sourceIdentity() != null && !net.sourceIdentity().isBlank() && net.fingerprint() != null && !net.fingerprint().isBlank());
        require(net.nodes().size() <= MAX_SAMPLES && net.sampledPoints() >= net.nodes().size()
                && net.sampledPoints() <= MAX_SAMPLES && net.boundary().size() <= 8L * net.nodes().size());
        String prefix = S2InheritedRelief.VERSION + "/seed=";
        require(net.sourceIdentity().startsWith(prefix));
        String seed = net.sourceIdentity().substring(prefix.length());
        require(seed.length() <= 20 && seed.matches("[+-]?[0-9]+"));
        long parsedSeed = Long.parseLong(seed);
        require(net.sourceIdentity().equals(prefix + Long.toString(parsedSeed)));
        require(inWorld(net.terminal()) && (net.downstream() == null || inWorld(net.downstream())));
        Map<Point, Node> nodes = new HashMap<>();
        for (Node n : net.nodes()) { w.step(); require(n != null && inWorld(n.point()) && Double.isFinite(n.surfaceY()) && nodes.put(n.point(), n) == null); }
        Node terminal = nodes.get(net.terminal());
        require(terminal != null && net.terminalKind() != null && Objects.equals(terminal.receiver(), net.downstream()));
        require((net.terminalKind() == Terminal.CLOSED_TOPOGRAPHIC_SINK) == (net.downstream() == null));
        require(net.downstream() == null || (!nodes.containsKey(net.downstream()) && adjacent(net.terminal(), net.downstream())));
        require(net.sampledPoints() >= nodes.size());
        Map<Point, List<Point>> actual = new HashMap<>();
        for (Point p : nodes.keySet()) { w.step(); actual.put(p, new ArrayList<>()); }
        for (Node n : nodes.values()) {
            w.step();
            if (n.point().equals(net.terminal())) continue;
            Node receiver = nodes.get(n.receiver());
            require(receiver != null && adjacent(n.point(), receiver.point()) && n.surfaceY() > receiver.surfaceY());
            actual.get(receiver.point()).add(n.point());
        }
        // Leaf-to-terminal Kahn traversal independently checks topology, areas and Strahler orders.
        Map<Point, Integer> remaining = new HashMap<>();
        ArrayDeque<Point> queue = new ArrayDeque<>();
        for (Node n : nodes.values()) {
            w.step(); List<Point> donors = actual.get(n.point());
            require(n.donors().size() <= 8);
            Set<Point> declared = new HashSet<>();
            for (Point donor : n.donors()) { w.step(); require(declared.add(donor) && nodes.containsKey(donor)); }
            require(declared.equals(new HashSet<>(donors)));
            remaining.put(n.point(), donors.size()); if (donors.isEmpty()) queue.add(n.point());
        }
        int visited = 0;
        while (!queue.isEmpty()) {
            w.step(); Node n = nodes.get(queue.removeFirst()); visited++;
            long area = 16; int order = 0, count = 0; Point main = null;
            for (Point p : actual.get(n.point())) {
                w.step(); Node d = nodes.get(p); area = Math.addExact(area, d.contributingAreaSquareMetres());
                if (d.strahlerOrder() > order) { order = d.strahlerOrder(); count = 1; } else if (d.strahlerOrder() == order) count++;
                if (main == null || d.contributingAreaSquareMetres() > nodes.get(main).contributingAreaSquareMetres() || (d.contributingAreaSquareMetres() == nodes.get(main).contributingAreaSquareMetres() && ORDER.compare(p, main) < 0)) main = p;
            }
            require(area == n.contributingAreaSquareMetres() && n.strahlerOrder() == (order == 0 ? 1 : order + (count > 1 ? 1 : 0)) && Objects.equals(main, n.mainDonor()));
            if (!n.point().equals(net.terminal())) { int left = remaining.merge(n.receiver(), -1, Integer::sum); if (left == 0) queue.addLast(n.receiver()); }
        }
        require(visited == nodes.size() && terminal.contributingAreaSquareMetres() == nodes.size() * 16L);
        Set<Boundary> expected = new HashSet<>();
        for (Point p : nodes.keySet()) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            w.step(); if (dx == 0 && dz == 0) continue;
            Point other = new Point(Math.addExact(p.gridX(), dx), Math.addExact(p.gridZ(), dz));
            if (!nodes.containsKey(other)) expected.add(new Boundary(p, other, p.equals(net.terminal()) && other.equals(net.downstream())));
        }
        Set<Boundary> supplied = new HashSet<>();
        for (Boundary b : net.boundary()) { w.step(); require(b != null && inWorld(b.inside()) && inWorld(b.outside()) && supplied.add(b) && expected.contains(b)); }
        require(supplied.equals(expected));
        MessageDigest receipt = digest();
        for (String value : List.of(S2DrainageSurvey.VERSION, net.sourceIdentity(), net.terminal().toString(), net.terminalKind().toString(), "nodes=" + net.nodes().size())) hash(receipt, value);
        for (Node n : net.nodes()) { w.step(); hash(receipt, n.toString()); }
        hash(receipt, "boundary=" + net.boundary().size());
        for (Boundary b : net.boundary()) { w.step(); hash(receipt, b.toString()); }
        require(HexFormat.of().formatHex(receipt.digest()).equals(net.fingerprint()));
        return nodes;
    }
    private static boolean inWorld(Point p) { return p != null && Math.abs((long)p.gridX()) <= 7_500_000 && Math.abs((long)p.gridZ()) <= 7_500_000; }
    private static boolean adjacent(Point a, Point b) { long dx = Math.abs((long)a.gridX() - b.gridX()), dz = Math.abs((long)a.gridZ() - b.gridZ()); return dx <= 1 && dz <= 1 && dx + dz > 0; }
    private static String coordinate(Point p) { return p.gridX() * 4L + "," + p.gridZ() * 4L; }
    private static MessageDigest digest() { try { return MessageDigest.getInstance("SHA-256"); } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); } }
    private static void hash(MessageDigest digest, String value) { byte[] bytes = value.getBytes(StandardCharsets.UTF_8); digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes); }
}
