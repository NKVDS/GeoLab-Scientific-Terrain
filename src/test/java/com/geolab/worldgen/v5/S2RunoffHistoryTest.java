package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

public final class S2RunoffHistoryTest {
    private static final double SOLID_AREA = 16 * .65;
    private static int checks;
    private static final S2RunoffHistory.FrozenSource HILL = (x, z) -> {
        double surface = 200 - (x - .23) * (x - .23)
                - 1.7 * (z + .37) * (z + .37) + .11 * x * z;
        double cover = 2 + .03 * Math.floorMod(x + 3 * z, 7);
        return new S2RockfallHistory.Column(surface - cover, cover);
    };

    public static void main(String[] args) {
        var patch = evolve(HILL, -4, -4, 9, 9);
        var larger = evolve(HILL, -8, -8, 17, 17);
        int certified = 0, events = 0, changed = 0, tributaryMerges = 0;
        for (int z = -4; z <= 4; z++) for (int x = -4; x <= 4; x++) {
            var node = patch.node(x, z);
            check(node.equals(larger.node(x, z)), "translated window changed full node record at " + x + "," + z);
            check(node.frozen().equals(HILL.sample(x, z)), "source callback did not use grid coordinates");
            accounting(node);
            check(java.util.Objects.equals(node.receiver(), receiver(HILL, x, z)), "D8 receiver mismatch");
            if (node.upstreamComplete()) {
                certified++;
                near(node.observedAreaSquareMetres(), 16 * upstreamCount(HILL, x, z, 0), 0,
                        "certified area differs from independent reverse routing");
                double sum = 16;
                int donors = 0;
                boolean hasTributary = false;
                for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                    if (dx == 0 && dz == 0) continue;
                    int sx = x + dx, sz = z + dz;
                    if (!new S2RunoffHistory.Point(x, z).equals(receiver(HILL, sx, sz))) continue;
                    var donor = larger.node(sx, sz);
                    check(donor.upstreamComplete(), "certified receiver has an uncertified donor");
                    sum += donor.observedAreaSquareMetres();
                    donors++;
                    hasTributary |= donor.observedAreaSquareMetres() > 16;
                }
                near(node.observedAreaSquareMetres(), sum, 0, "main/tributary merge lost area");
                if (donors >= 2 && hasTributary) tributaryMerges++;
            }
            if (node.outgoing() != null) {
                events++;
                var event = node.outgoing();
                check(event.source().equals(new S2RunoffHistory.Point(x, z)), "wrong event source");
                check(event.receiver().equals(node.receiver()), "wrong event receiver");
                var target = larger.node(event.receiver().gridX(), event.receiver().gridZ());
                check(surface(node) >= surface(target), "active transfer reversed final surface edge");
                check(target.incoming().contains(event), "receiver lost source event");
            }
            if (node.finalCoverMetres() != node.frozen().coverMetres()) changed++;
        }
        check(certified > 0 && events > 0 && changed > 0, "asymmetric hill lacks certified real transport");
        tributaryMerges += tributaryMerge();
        check(tributaryMerges > 0, "fixtures lack a main/tributary merge");
        boundaryBalance(patch);

        S2RunoffHistory.FrozenSource infiniteSlope = (x, z) ->
                new S2RockfallHistory.Column(100 - x - .123456789 * z, 2);
        for (var node : evolve(infiniteSlope, -2, -2, 5, 5).nodes()) {
            check(!node.upstreamComplete(), "infinite upstream slope falsely certified");
            check(node.observedAreaSquareMetres() >= 16, "missing observed local area");
            check(node.outgoing() == null, "unknown infinite upstream generated a transfer");
        }
        for (var node : evolve((x, z) -> new S2RockfallHistory.Column(100, 2), -2, -2, 5, 5).nodes()) {
            check(!node.upstreamComplete() && node.receiver() == null, "flat invented a resolved spillway");
            check(node.outgoing() == null && node.incoming().isEmpty(), "flat transported cover");
            near(node.finalCoverMetres(), 2, 0, "flat changed stock");
        }
        for (var node : evolve((x, z) -> new S2RockfallHistory.Column(
                HILL.sample(x, z).bedrockY() + HILL.sample(x, z).coverMetres(), 0), -4, -4, 9, 9).nodes()) {
            check(node.outgoing() == null && node.incoming().isEmpty(), "bare bedrock transported solids");
            near(node.finalCoverMetres(), 0, 0, "bare bedrock grew cover");
        }
        var dry = S2RunoffHistory.evolve(HILL, -4, -4, 9, 9, 0, () -> false);
        for (var node : dry.nodes()) {
            check(node.outgoing() == null && node.incoming().isEmpty(), "zero runoff transported cover");
            near(node.finalCoverMetres(), node.frozen().coverMetres(), 1e-15, "zero runoff changed cover");
        }
        immutable(() -> patch.nodes().clear());
        var receiving = patch.nodes().stream().filter(n -> !n.incoming().isEmpty()).findFirst().orElseThrow();
        immutable(() -> receiving.incoming().clear());

        final int[] calls = {0};
        try {
            S2RunoffHistory.evolve(HILL, -2, -2, 5, 5, () -> ++calls[0] > 900);
            throw new AssertionError("late evolution cancellation ignored");
        } catch (CancellationException expected) { checks++; }
        check(calls[0] > 29 * 29, "cancellation fixture did not reach post-sampling work");
        check(evolve(HILL, -2, -2, 5, 5).equals(evolve(HILL, -2, -2, 5, 5)),
                "retry after cancelled evolution changed result");
        productionSeed73();
        System.out.println("S2RunoffHistoryTest checks=" + checks + ", synthetic certified=" + certified
                + ", events=" + events + ", cover changes=" + changed + ", tributary merges=" + tributaryMerges);
    }

    private static int tributaryMerge() {
        // Finite side ridges feed a central valley; the along-valley divide closes its headwaters.
        S2RunoffHistory.FrozenSource valley = (x, z) -> {
            double u = x - .23;
            double surface = 200 - .02 * u * u * u * u + .8 * u * u
                    - 1.7 * (z + .37) * (z + .37) + .11 * x * z;
            double cover = 2 + .03 * Math.floorMod(x + 3 * z, 7);
            return new S2RockfallHistory.Column(surface - cover, cover);
        };
        var patch = evolve(valley, -8, -8, 17, 17);
        int merges = 0;
        for (int z = -6; z <= 6; z++) for (int x = -6; x <= 6; x++) {
            var node = patch.node(x, z);
            if (!node.upstreamComplete()) continue;
            near(node.observedAreaSquareMetres(), 16 * upstreamCount(valley, x, z, 0), 0,
                    "certified valley area differs from independent reverse routing");
            check(java.util.Objects.equals(node.receiver(), receiver(valley, x, z)),
                    "valley D8 receiver mismatch");
            int donors = 0;
            double sum = 16;
            boolean tributary = false;
            var point = new S2RunoffHistory.Point(x, z);
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                var donor = patch.node(x + dx, z + dz);
                if (!point.equals(donor.receiver())) continue;
                check(donor.upstreamComplete(), "certified valley receiver has an uncertified donor");
                donors++;
                sum += donor.observedAreaSquareMetres();
                tributary |= donor.observedAreaSquareMetres() > 16;
            }
            if (donors >= 2 && tributary) {
                merges++;
                near(node.observedAreaSquareMetres(), sum, 0, "valley main/tributary area sum");
            }
            accounting(node);
        }
        check(merges > 0, "convergent valley fixture lacks a main/tributary merge");
        boundaryBalance(patch);
        return merges;
    }

    private static void productionSeed73() {
        var frozen = new S2RockfallHistory(new S2InheritedRelief(73));
        S2RunoffHistory.FrozenSource source = (x, z) -> frozen.sampleSupport(x * 4, z * 4, () -> false);
        var patch = evolve(source, 99, 99, 3, 3);
        int events = 0, roundedChanges = 0, coverChanges = 0;
        for (var node : patch.nodes()) {
            accounting(node);
            if (node.outgoing() != null) events++;
            var result = new S2RockfallHistory.Column(node.frozen().bedrockY(), node.finalCoverMetres());
            near(result.bedrockY(), node.frozen().bedrockY(), 0, "seed 73 bedrock changed");
            if (result.surfaceTop() != node.frozen().surfaceTop()) roundedChanges++;
            if (result.coverMetres() != node.frozen().coverMetres()) coverChanges++;
        }
        boundaryBalance(patch);
        var service = new S2RunoffHistory(frozen);
        final int[] calls = {0};
        try {
            service.sample(400, 400, () -> ++calls[0] > 20);
            throw new AssertionError("service cancellation ignored");
        } catch (CancellationException expected) { checks++; }
        var result = service.sample(400, 400);
        near(result.bedrockY(), frozen.sample(400, 400).bedrockY(), 0, "sample changed continuous bedrock");
        near(result.coverMetres(), patch.node(100, 100).finalCoverMetres(), 0, "cancelled cache/retry differs from independent patch");
        check(result.equals(service.sample(400, 400)), "cached sample changed");
        System.out.println("S2 v7 seed 73 grid [99..101]^2: events=" + events
                + ", cover changes=" + coverChanges + ", rounded surface-column changes=" + roundedChanges
                + "; bedrock preserved; sample=(400,400)");
    }

    // Follow every actual reverse edge to its headwaters, without the production round budget.
    private static long upstreamCount(S2RunoffHistory.FrozenSource source, int x, int z, int depth) {
        check(depth < 128 && Math.abs(x) < 64 && Math.abs(z) < 64, "independent upstream traversal escaped bound");
        long count = 1;
        var target = new S2RunoffHistory.Point(x, z);
        for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
            if ((dx != 0 || dz != 0) && target.equals(receiver(source, x + dx, z + dz)))
                count += upstreamCount(source, x + dx, z + dz, depth + 1);
        }
        return count;
    }

    private static S2RunoffHistory.Point receiver(S2RunoffHistory.FrozenSource source, int x, int z) {
        var column = source.sample(x, z);
        double height = column.bedrockY() + column.coverMetres(), steepest = 0;
        S2RunoffHistory.Point best = null;
        for (int nz = z - 1; nz <= z + 1; nz++) for (int nx = x - 1; nx <= x + 1; nx++) {
            if (nx == x && nz == z) continue;
            var neighbour = source.sample(nx, nz);
            double slope = (height - neighbour.bedrockY() - neighbour.coverMetres())
                    / (4 * StrictMath.sqrt((nx - x) * (nx - x) + (nz - z) * (nz - z)));
            if (slope > steepest) {
                steepest = slope;
                best = new S2RunoffHistory.Point(nx, nz);
            }
        }
        return best;
    }

    private static void accounting(S2RunoffHistory.Node node) {
        check(Double.isFinite(node.finalCoverMetres()) && node.finalCoverMetres() >= 0, "invalid final cover");
        check(node.outgoingSolid() <= node.frozen().coverMetres() * SOLID_AREA, "finite stock overdraw");
        near(node.finalCoverMetres() * SOLID_AREA,
                node.frozen().coverMetres() * SOLID_AREA - node.outgoingSolid() + node.incomingSolid(),
                1e-12, "per-node solid mass balance");
        if (node.outgoing() != null) {
            var event = node.outgoing();
            check(node.upstreamComplete(), "uncertified node emitted");
            check(event.solidCubicMetres() > 0 && event.slope() > 0, "nonpositive transfer");
            near(event.contributingAreaSquareMetres(), node.observedAreaSquareMetres(), 0, "event area");
            near(event.runoffCubicMetresPerYear(), .5 * node.observedAreaSquareMetres(), 0, "prescribed discharge");
            near(event.startYear(), 1000, 0, "event start");
            near(event.endYear(), 1100, 0, "event end");
        }
    }

    private static void boundaryBalance(S2RunoffHistory.Patch patch) {
        double initial = 0, result = 0, exported = 0, imported = 0;
        for (var node : patch.nodes()) {
            initial += node.frozen().coverMetres() * SOLID_AREA;
            result += node.finalCoverMetres() * SOLID_AREA;
            if (node.outgoing() != null && !inside(patch, node.outgoing().receiver())) exported += node.outgoingSolid();
            for (var event : node.incoming()) if (!inside(patch, event.source())) imported += event.solidCubicMetres();
        }
        near(result, initial - exported + imported, 1e-9, "bounded patch boundary flux balance");
    }
    private static boolean inside(S2RunoffHistory.Patch patch, S2RunoffHistory.Point p) {
        return p.gridX() >= patch.minGridX() && p.gridX() < patch.minGridX() + patch.width()
                && p.gridZ() >= patch.minGridZ() && p.gridZ() < patch.minGridZ() + patch.depth();
    }
    private static double surface(S2RunoffHistory.Node node) { return node.frozen().bedrockY() + node.finalCoverMetres(); }
    private static S2RunoffHistory.Patch evolve(S2RunoffHistory.FrozenSource source, int x, int z, int w, int h) {
        return S2RunoffHistory.evolve(source, x, z, w, h, () -> false);
    }
    private static void immutable(Runnable mutation) {
        try { mutation.run(); throw new AssertionError("mutable history list"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }
    private static void near(double actual, double expected, double tolerance, String message) {
        check(Math.abs(actual - expected) <= tolerance, message + ": " + actual + " != " + expected);
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
