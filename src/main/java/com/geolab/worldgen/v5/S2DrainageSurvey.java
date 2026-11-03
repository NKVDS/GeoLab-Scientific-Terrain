package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Exact upstream closure within a bounded 4 m D8 survey, not a valley or ice-flow generator. */
public final class S2DrainageSurvey {
    public static final String VERSION = "s2-connected-drainage-survey-v1";
    public static final int SPACING = 4;
    private static final int WORLD_GRID_LIMIT = 7_500_000;
    private static final Comparator<Point> ORDER = Comparator.comparingInt(Point::gridZ).thenComparingInt(Point::gridX);
    public record Point(int gridX, int gridZ) {}
    @FunctionalInterface public interface Surface {
        double height(Point point);
        default double height(Point point, BooleanSupplier cancelled) { return height(point); }
    }
    public record Limits(int maximumSamples, int maximumMembers) {
        public Limits {
            if (maximumSamples < 9 || maximumSamples > 262_144 || maximumMembers < 1
                    || maximumMembers > maximumSamples)
                throw new IllegalArgumentException("Invalid drainage survey budget");
        }
    }
    public enum Failure { SAMPLE_BUDGET, MEMBER_BUDGET, WORLD_EDGE, UNRESOLVED_FLAT, INVALID_SURFACE }
    public static final class Incomplete extends IllegalStateException {
        private final Failure reason;
        private Incomplete(Failure reason, Point at) { super(reason + " at " + at); this.reason = reason; }
        public Failure reason() { return reason; }
    }
    public enum Terminal { DOWNHILL_OBSERVATION_PORT, CLOSED_TOPOGRAPHIC_SINK }
    public record Node(Point point, double surfaceY, Point receiver, List<Point> donors,
                       long contributingAreaSquareMetres, int strahlerOrder, Point mainDonor) {
        public Node { donors = List.copyOf(donors); }
    }
    /** All adjacent membership crossings; only outlet=true marks actual outward drainage. */
    public record Boundary(Point inside, Point outside, boolean outlet) {}
    public record Network(String sourceIdentity, Point terminal, Point downstream, Terminal terminalKind,
                          List<Node> nodes, List<Boundary> boundary, int sampledPoints, String fingerprint) {
        public Network { nodes = List.copyOf(nodes); boundary = List.copyOf(boundary); }
    }
    private record Route(double height, Point receiver, boolean flat) {}
    private final Surface source;
    private final String sourceIdentity;
    public S2DrainageSurvey(Surface source, String sourceIdentity) {
        this.source = Objects.requireNonNull(source);
        if (sourceIdentity == null || sourceIdentity.isBlank()) throw new IllegalArgumentException("Missing frozen source identity");
        this.sourceIdentity = sourceIdentity;
    }
    /** Pre-process inherited host only; not evidence that any glacier existed on it. */
    public static S2DrainageSurvey seededInherited(long seed) {
        var surface = new S2InheritedRelief(seed);
        return new S2DrainageSurvey(p -> surface.elevation((double) p.gridX() * SPACING,
                (double) p.gridZ() * SPACING), S2InheritedRelief.VERSION + "/seed=" + seed);
    }
    /** Reads the actual v7 continuous surface; never invents an ice surface or wet discharge. */
    public static S2DrainageSurvey seeded(long seed) {
        var surface = new S2RunoffHistory(new S2RockfallHistory(new S2InheritedRelief(seed)));
        return new S2DrainageSurvey(new Surface() {
            @Override public double height(Point p) { return height(p, () -> Thread.currentThread().isInterrupted()); }
            @Override public double height(Point p, BooleanSupplier cancelled) {
                var column = surface.sample(Math.multiplyExact(p.gridX(), SPACING), Math.multiplyExact(p.gridZ(), SPACING), cancelled);
                return column.bedrockY() + column.coverMetres();
            }
        }, S2RunoffHistory.VERSION + "/seed=" + seed);
    }
    /** The observation point is not imposed on the terrain and is not an ultimate basin outlet. */
    public Network upstreamOf(Point observation, Limits limits, BooleanSupplier cancelled) {
        return new Survey(limits, cancelled).extract(observation);
    }
    /** Follow the existing surface to its actual sink, then trace every donor back to its divide. */
    public Network basinFrom(Point start, Limits limits, BooleanSupplier cancelled) {
        Survey survey = new Survey(limits, cancelled);
        Point at = Objects.requireNonNull(start);
        while (true) {
            Route route = survey.resolved(at);
            if (route.receiver() == null) return survey.extract(at);
            at = route.receiver();
        }
    }
    private final class Survey {
        private final Limits limits;
        private final BooleanSupplier cancelled;
        private final Map<Point, Double> samples = new HashMap<>();
        private final Map<Point, Route> routes = new HashMap<>();
        private Survey(Limits limits, BooleanSupplier cancelled) {
            this.limits = Objects.requireNonNull(limits); this.cancelled = Objects.requireNonNull(cancelled);
        }
        private void check() { if (cancelled.getAsBoolean()) throw new CancellationException("S2 drainage survey cancelled"); }
        private double height(Point p) {
            check();
            if (Math.abs((long) p.gridX()) > WORLD_GRID_LIMIT || Math.abs((long) p.gridZ()) > WORLD_GRID_LIMIT)
                throw new Incomplete(Failure.WORLD_EDGE, p);
            Double known = samples.get(p);
            if (known != null) return known;
            if (samples.size() == limits.maximumSamples()) throw new Incomplete(Failure.SAMPLE_BUDGET, p);
            double value = source.height(p, cancelled);
            if (!Double.isFinite(value)) throw new Incomplete(Failure.INVALID_SURFACE, p);
            samples.put(p, value); return value;
        }
        private Route route(Point p) {
            check();
            Route known = routes.get(p);
            if (known != null) return known;
            double y = height(p), best = 0;
            Point receiver = null;
            boolean flat = false;
            for (Point neighbour : neighbours(p)) {
                double drop = y - height(neighbour);
                if (!Double.isFinite(drop)) throw new Incomplete(Failure.INVALID_SURFACE, p);
                flat |= drop == 0;
                double distance = SPACING * (neighbour.gridX() != p.gridX() && neighbour.gridZ() != p.gridZ()
                        ? StrictMath.sqrt(2) : 1);
                double grade = drop / distance;
                if (grade > best) { best = grade; receiver = neighbour; }
            }
            Route result = new Route(y, receiver, flat);
            routes.put(p, result); return result;
        }
        private Route resolved(Point p) {
            Route result = route(p);
            if (result.flat()) throw new Incomplete(Failure.UNRESOLVED_FLAT, p);
            return result;
        }
        private Network extract(Point terminal) {
            Objects.requireNonNull(terminal);
            Route end = resolved(terminal);
            var members = new HashSet<Point>();
            var pending = new ArrayDeque<Point>();
            members.add(terminal); pending.add(terminal);
            while (!pending.isEmpty()) {
                check(); Point p = pending.remove();
                // Inspect all external neighbours as well: a plateau cannot silently lose supply.
                for (Point neighbour : neighbours(p)) {
                    Route donor = resolved(neighbour);
                    if (p.equals(donor.receiver()) && !members.contains(neighbour)) {
                        if (members.size() == limits.maximumMembers()) throw new Incomplete(Failure.MEMBER_BUDGET, neighbour);
                        members.add(neighbour); pending.add(neighbour);
                    }
                }
            }
            var donors = new HashMap<Point, List<Point>>();
            for (Point p : members) { check(); donors.put(p, new ArrayList<>()); }
            for (Point p : members) {
                check();
                Point receiver = resolved(p).receiver();
                if (members.contains(receiver)) donors.get(receiver).add(p);
                else if (!p.equals(terminal)) throw new AssertionError("Nonterminal drainage escape");
            }
            donors.values().forEach(list -> list.sort(ORDER));
            var accumulated = new HashMap<Point, Node>();
            var highFirst = new ArrayList<>(members);
            highFirst.sort((a, b) -> {
                check();
                int comparison = Double.compare(routes.get(b).height(), routes.get(a).height());
                return comparison == 0 ? ORDER.compare(a, b) : comparison;
            });
            for (Point p : highFirst) {
                check();
                long area = SPACING * SPACING;
                int order = 0, maximumCount = 0;
                Point main = null;
                for (Point donor : donors.get(p)) {
                    Node child = accumulated.get(donor);
                    area = Math.addExact(area, child.contributingAreaSquareMetres());
                    if (child.strahlerOrder() > order) { order = child.strahlerOrder(); maximumCount = 1; }
                    else if (child.strahlerOrder() == order) maximumCount++;
                    if (main == null || child.contributingAreaSquareMetres() > accumulated.get(main).contributingAreaSquareMetres())
                        main = donor;
                }
                order = order == 0 ? 1 : order + (maximumCount > 1 ? 1 : 0);
                Route r = routes.get(p);
                accumulated.put(p, new Node(p, r.height(), r.receiver(), donors.get(p), area, order, main));
            }
            highFirst.sort((a, b) -> { check(); return ORDER.compare(a, b); });
            var nodes = new ArrayList<Node>(members.size());
            for (Point p : highFirst) { check(); nodes.add(accumulated.get(p)); }
            var boundary = new ArrayList<Boundary>();
            long outlets = 0;
            for (Node node : nodes) {
                check();
                for (Point neighbour : neighbours(node.point())) {
                    if (!members.contains(neighbour)) {
                        boolean outlet = node.point().equals(terminal) && neighbour.equals(end.receiver());
                        boundary.add(new Boundary(node.point(), neighbour, outlet));
                        if (outlet) outlets++;
                    }
                }
            }
            if (outlets != (end.receiver() == null ? 0 : 1)
                    || accumulated.get(terminal).contributingAreaSquareMetres() != (long) members.size() * 16)
                throw new AssertionError("Drainage closure mismatch");
            check();
            Terminal kind = end.receiver() == null ? Terminal.CLOSED_TOPOGRAPHIC_SINK : Terminal.DOWNHILL_OBSERVATION_PORT;
            String fingerprint = digest(sourceIdentity, terminal, kind, nodes, boundary, this::check);
            Network result = new Network(sourceIdentity, terminal, end.receiver(), kind, nodes, boundary, samples.size(), fingerprint);
            check();
            return result;
        }
    }
    private static List<Point> neighbours(Point p) {
        var result = new ArrayList<Point>(8);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++)
            if (dx != 0 || dz != 0) result.add(new Point(Math.addExact(p.gridX(), dx), Math.addExact(p.gridZ(), dz)));
        return result;
    }
    private static String digest(String source, Point terminal, Terminal kind, List<Node> nodes, List<Boundary> boundary,
                                 Runnable check) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String value : List.of(VERSION, source, terminal.toString(), kind.toString(), "nodes=" + nodes.size()))
                hashValue(digest, value);
            for (Node node : nodes) { check.run(); hashValue(digest, node.toString()); }
            hashValue(digest, "boundary=" + boundary.size());
            for (Boundary edge : boundary) { check.run(); hashValue(digest, edge.toString()); }
            check.run();
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hashValue(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
}
