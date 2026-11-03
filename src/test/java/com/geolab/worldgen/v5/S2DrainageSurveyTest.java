package com.geolab.worldgen.v5;

import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.CancellationException;

import com.geolab.worldgen.v5.S2DrainageSurvey.*;

public final class S2DrainageSurveyTest {
    private static int checks;
    private static final Limits LIMITS = new Limits(8192, 1024);
    private static final Comparator<Point> ORDER = Comparator.comparingInt(Point::gridZ).thenComparingInt(Point::gridX);
    private static final Surface HILL = p -> 200 - square(p.gridX() - .23) / 100
            - .017 * square(p.gridZ() + .37) + .000001 * p.gridX() * p.gridZ();
    private static final Surface BRANCHING_HILL = p -> {
        double u = p.gridX() - .23, v = p.gridZ() + .37;
        return 200 - .02 * square(square(u)) + .8 * square(u)
                - 1.7 * square(v) + .11 * p.gridX() * p.gridZ();
    };

    public static void main(String[] args) {
        var survey = new S2DrainageSurvey(HILL, "analytic-elongated-hill");
        // For x=5..20 on z=0, axial descent beats either diagonal: at least 15 links.
        var longNetwork = survey.upstreamOf(new Point(20, 0), LIMITS, () -> false);
        int longest = accounting(longNetwork, HILL);
        check(longest > 8, "fixture did not expose reverse tracing beyond eight links: members="
                + longNetwork.nodes().size() + ", max chain=" + longest);
        oracleAreas(longNetwork, HILL, 30, 30);
        var repeated = survey.upstreamOf(longNetwork.terminal(), new Limits(16384, 2048), () -> false);
        check(longNetwork.fingerprint().equals(repeated.fingerprint()), "budget changed completed fingerprint");
        check(longNetwork.nodes().equals(repeated.nodes()), "budget changed complete nodes");
        nested(survey, longNetwork);

        var branching = new S2DrainageSurvey(BRANCHING_HILL, "analytic-branching-hill");
        var branches = branching.upstreamOf(new Point(-2, -3), LIMITS, () -> false);
        accounting(branches, BRANCHING_HILL);
        oracleAreas(branches, BRANCHING_HILL, 12, 12);
        check(branches.nodes().stream().anyMatch(n -> n.donors().size() > 1 && n.strahlerOrder() > 1),
                "fixture lacks a Strahler merge");
        nested(branching, branches);
        var negative = branching.upstreamOf(new Point(-4, -3), LIMITS, () -> false);
        accounting(negative, BRANCHING_HILL);
        oracleAreas(negative, BRANCHING_HILL, 12, 12);

        Surface bowl = p -> {
            double u = p.gridX() - .23, v = p.gridZ() + .37;
            return square(u) + 1.7 * square(v) - .08 * square(square(u))
                    - .12 * square(square(v)) + .001 * p.gridX() * p.gridZ();
        };
        var basin = new S2DrainageSurvey(bowl, "finite-rimmed-bowl");
        var sink = basin.basinFrom(new Point(1, 1), LIMITS, () -> false);
        accounting(sink, bowl);
        check(sink.terminalKind() == Terminal.CLOSED_TOPOGRAPHIC_SINK && sink.downstream() == null,
                "true sink acquired an invented exit");
        check(sink.fingerprint().equals(basin.upstreamOf(sink.terminal(), LIMITS, () -> false).fingerprint()),
                "basin and sink upstream closure disagree");

        immutable(() -> longNetwork.nodes().clear());
        immutable(() -> longNetwork.boundary().clear());
        immutable(() -> longNetwork.nodes().get(0).donors().clear());
        incomplete(new S2DrainageSurvey(p -> 100, "flat"), new Point(0, 0), LIMITS, Failure.UNRESOLVED_FLAT);
        Surface infinite = p -> -p.gridX() - .123456789 * p.gridZ();
        incomplete(new S2DrainageSurvey(infinite, "infinite-uphill"), new Point(0, 0),
                new Limits(128, 128), Failure.SAMPLE_BUDGET);
        incomplete(survey, new Point(20, 0), new Limits(8192, 2), Failure.MEMBER_BUDGET);
        incomplete(new S2DrainageSurvey(p -> Double.NaN, "invalid"), new Point(0, 0), LIMITS, Failure.INVALID_SURFACE);
        incomplete(survey, new Point(7_500_000, 0), LIMITS, Failure.WORLD_EDGE);
        incomplete(survey, new Point(Integer.MIN_VALUE, 0), LIMITS, Failure.WORLD_EDGE);
        final int[] calls = {0};
        try {
            survey.upstreamOf(new Point(20, 0), LIMITS, () -> ++calls[0] > 120);
            throw new AssertionError("cancellation ignored");
        } catch (CancellationException expected) { checks++; }
        check(survey.upstreamOf(new Point(20, 0), LIMITS, () -> false).equals(longNetwork),
                "cancelled request contaminated retry");
        invalid(() -> new Limits(8, 1));
        invalid(() -> new Limits(9, 10));
        invalid(() -> new S2DrainageSurvey(HILL, " "));
        natural();
        System.out.println("S2DrainageSurveyTest checks=" + checks + ", analytic members=" + longNetwork.nodes().size()
                + ", max chain=" + longest + ", area=" + nodeMap(longNetwork).get(longNetwork.terminal()).contributingAreaSquareMetres());
    }

    private static void natural() {
        try {
            var inherited = S2DrainageSurvey.seededInherited(73).upstreamOf(new Point(100, 100),
                    new Limits(256, 64), () -> false);
            check(inherited.sourceIdentity().equals(S2InheritedRelief.VERSION + "/seed=73"), "wrong inherited snapshot lineage");
            check(!inherited.sourceIdentity().equals(S2RunoffHistory.VERSION + "/seed=73"), "inherited snapshot mislabeled as v7");
            int chain = accounting(inherited, null);
            System.out.println("S2 inherited seed73 upstreamOf(100,100): complete, members=" + inherited.nodes().size()
                    + ", max chain=" + chain + ", lineage=" + inherited.sourceIdentity());
        } catch (Incomplete expected) {
            System.out.println("S2 inherited seed73 upstreamOf(100,100): incomplete, reason=" + expected.getMessage());
        }
        try {
            var network = S2DrainageSurvey.seeded(73).upstreamOf(new Point(100, 100), LIMITS, () -> false);
            check(network.sourceIdentity().equals(S2RunoffHistory.VERSION + "/seed=73"), "wrong v7 snapshot lineage");
            int chain = accounting(network, null);
            System.out.println("S2 v7 seed73 upstreamOf(100,100): complete, members=" + network.nodes().size()
                    + ", max chain=" + chain + ", area=" + nodeMap(network).get(network.terminal()).contributingAreaSquareMetres());
        } catch (Incomplete expected) {
            System.out.println("S2 v7 seed73 upstreamOf(100,100): incomplete, reason=" + expected.getMessage());
        }
    }

    private static void nested(S2DrainageSurvey survey, Network outer) {
        var all = nodeMap(outer);
        var internal = outer.nodes().stream().filter(n -> !n.point().equals(outer.terminal()) && !n.donors().isEmpty())
                .max(Comparator.comparingLong(Node::contributingAreaSquareMetres)).orElseThrow();
        var inner = survey.upstreamOf(internal.point(), LIMITS, () -> false);
        for (var node : inner.nodes()) check(node.equals(all.get(node.point())), "nested upstream changed common node " + node.point());
        check(inner.nodes().size() * 16L == internal.contributingAreaSquareMetres(), "nested area differs");
    }

    private static int accounting(Network network, Surface source) {
        var nodes = nodeMap(network);
        check(nodes.size() == network.nodes().size(), "duplicate node");
        int longest = 0;
        for (var node : network.nodes()) {
            if (source != null) {
                check(node.surfaceY() == source.height(node.point()), "survey altered surface");
                check(Objects.equals(node.receiver(), receiver(source, node.point())), "wrong D8 receiver");
            }
            long area = 16;
            int maxOrder = 0, maxCount = 0;
            Point main = null;
            var sorted = node.donors().stream().sorted(ORDER).toList();
            check(sorted.equals(node.donors()), "unstable donor ordering");
            check(new HashSet<>(node.donors()).size() == node.donors().size(), "duplicate donor");
            for (var donor : node.donors()) {
                var child = nodes.get(donor);
                check(child != null && node.point().equals(child.receiver()), "inconsistent reverse edge");
                check(child.surfaceY() > node.surfaceY(), "non-descending edge");
                area += child.contributingAreaSquareMetres();
                if (child.strahlerOrder() > maxOrder) { maxOrder = child.strahlerOrder(); maxCount = 1; }
                else if (child.strahlerOrder() == maxOrder) maxCount++;
                if (main == null || child.contributingAreaSquareMetres() > nodes.get(main).contributingAreaSquareMetres()) main = donor;
            }
            check(area == node.contributingAreaSquareMetres(), "donor area sum mismatch");
            check(node.strahlerOrder() == (maxOrder == 0 ? 1 : maxOrder + (maxCount > 1 ? 1 : 0)), "Strahler mismatch");
            check(Objects.equals(main, node.mainDonor()), "main donor or tie break mismatch");
            var visited = new HashSet<Point>();
            var at = node;
            while (!at.point().equals(network.terminal())) {
                check(visited.add(at.point()), "cycle");
                var next = nodes.get(at.receiver());
                check(next != null && next.donors().contains(at.point()), "lost forward edge");
                at = next;
            }
            longest = Math.max(longest, visited.size());
        }
        check(nodes.get(network.terminal()).contributingAreaSquareMetres() == nodes.size() * 16L, "terminal area mismatch");
        check(Objects.equals(nodes.get(network.terminal()).receiver(), network.downstream()), "terminal downstream mismatch");
        long exits = network.boundary().stream().filter(Boundary::outlet).count();
        check(exits == (network.downstream() == null ? 0 : 1), "wrong outgoing crossing count");
        check((network.terminalKind() == Terminal.CLOSED_TOPOGRAPHIC_SINK) == (network.downstream() == null), "terminal kind mismatch");
        var crossings = new HashSet<Boundary>();
        for (var boundary : network.boundary()) {
            check(crossings.add(boundary), "duplicate boundary crossing");
            check(nodes.containsKey(boundary.inside()) && !nodes.containsKey(boundary.outside()), "boundary membership mismatch");
            if (boundary.outlet()) check(boundary.inside().equals(network.terminal()) && boundary.outside().equals(network.downstream()), "invented exit");
            if (source != null) check(!boundary.inside().equals(receiver(source, boundary.outside())), "untraced external donor");
        }
        int expectedCrossings = 0;
        for (var node : network.nodes()) for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if (dx == 0 && dz == 0) continue;
            var outside = new Point(node.point().gridX() + dx, node.point().gridZ() + dz);
            if (nodes.containsKey(outside)) continue;
            expectedCrossings++;
            check(crossings.contains(new Boundary(node.point(), outside,
                    node.point().equals(network.terminal()) && outside.equals(network.downstream()))), "missing boundary crossing");
        }
        check(expectedCrossings == crossings.size(), "unexpected boundary crossing");
        return longest;
    }

    // A separate finite forward enumeration counts ancestors, without production reverse traversal.
    // The quadratic hill and quartic valley have terminal superlevel domains strictly inside the box.
    private static void oracleAreas(Network network, Surface source, int extentX, int extentZ) {
        double floor = source.height(network.terminal());
        for (int z = -extentZ; z <= extentZ; z++) for (int x = -extentX; x <= extentX; x++) {
            if (Math.abs(x) == extentX || Math.abs(z) == extentZ)
                check(source.height(new Point(x, z)) < floor, "oracle superlevel domain touches box");
        }
        Map<Point, Long> expected = new HashMap<>();
        for (int z = -extentZ; z <= extentZ; z++) for (int x = -extentX; x <= extentX; x++) {
            Point at = new Point(x, z);
            int steps = 0;
            while (at != null && source.height(at) >= floor) {
                check(++steps < 1024, "oracle failed to terminate");
                expected.merge(at, 16L, Long::sum);
                at = receiver(source, at);
            }
        }
        for (var node : network.nodes()) check(node.contributingAreaSquareMetres() == expected.getOrDefault(node.point(), 0L),
                "independent finite-domain area mismatch at " + node.point());
    }

    private static Point receiver(Surface surface, Point p) {
        double best = 0;
        Point result = null;
        for (int z = p.gridZ() - 1; z <= p.gridZ() + 1; z++) for (int x = p.gridX() - 1; x <= p.gridX() + 1; x++) {
            if (x == p.gridX() && z == p.gridZ()) continue;
            Point candidate = new Point(x, z);
            double grade = (surface.height(p) - surface.height(candidate))
                    / (4 * StrictMath.sqrt(square(x - p.gridX()) + square(z - p.gridZ())));
            if (grade > best) { best = grade; result = candidate; }
        }
        return result;
    }
    private static Map<Point, Node> nodeMap(Network network) {
        Map<Point, Node> result = new HashMap<>();
        for (var node : network.nodes()) result.put(node.point(), node);
        return result;
    }
    private static void incomplete(S2DrainageSurvey survey, Point p, Limits limits, Failure reason) {
        try { survey.upstreamOf(p, limits, () -> false); throw new AssertionError("incomplete survey returned success: " + reason); }
        catch (Incomplete expected) { check(expected.reason() == reason, "wrong incomplete reason: " + expected); }
    }
    private static void immutable(Runnable mutation) {
        try { mutation.run(); throw new AssertionError("mutable survey list"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }
    private static void invalid(Runnable action) {
        try { action.run(); throw new AssertionError("invalid input accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    private static double square(double value) { return value * value; }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
