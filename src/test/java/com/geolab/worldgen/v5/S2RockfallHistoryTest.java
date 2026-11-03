package com.geolab.worldgen.v5;

import java.util.concurrent.CancellationException;

public final class S2RockfallHistoryTest {
    private static int checks;
    private static S2RockfallHistory.Patch run(S2HillslopeHistory.HeightSource source,
                                              int x, int z, int w, int h) {
        var patch = S2RockfallHistory.evolve(source, x, z, w, h, () -> false);
        downhillEdges(source, patch);
        return patch;
    }
    public static void main(String[] args) {
        S2HillslopeHistory.HeightSource cliff = (x, z) -> x < 0 ? 100 : 0;
        var patch = run(cliff, -4, -4, 9, 9);
        int events = 0;
        double initial = 0, result = 0, boundary = 0;
        for (var node : patch.nodes()) {
            accounting(node);
            initial += node.frozen().bedrockY() * 16 + node.ledger().originalCoverSolid();
            result += node.bedrockY() * 16 + node.ledger().finalCoverSolid();
            var out = node.outgoing();
            if (out != null) {
                events++;
                check(node.bedrockY() < node.frozen().bedrockY(), "missing real scar");
                check(out.bedrockSolidCubicMetres() > 0, "missing deposit funding");
                if (out.receiverGridX() < -4 || out.receiverGridX() > 4
                        || out.receiverGridZ() < -4 || out.receiverGridZ() > 4)
                    boundary += out.bedrockSolidCubicMetres() + out.strippedCoverSolidCubicMetres();
            }
            for (var in : node.incoming()) {
                if (in.sourceGridX() < -4 || in.sourceGridX() > 4
                        || in.sourceGridZ() < -4 || in.sourceGridZ() > 4)
                    boundary -= in.bedrockSolidCubicMetres() + in.strippedCoverSolidCubicMetres();
            }
        }
        check(events > 0, "analytic cliff did not release");
        check(patch.node(0, 0).ledger().incomingRockSolid() > 0, "missing positive destination");
        near(initial - boundary, result, 1e-8, "open patch conservation");
        var scar = patch.node(-1, 0);
        var deposit = patch.node(0, 0);
        check(new S2RockfallHistory.Column(scar.bedrockY(), scar.coverMetres()).rockTop()
                < new S2RockfallHistory.Column(scar.frozen().bedrockY(), scar.frozen().coverMetres()).rockTop(),
                "analytic scar did not change rounded rock column");
        check(new S2RockfallHistory.Column(deposit.bedrockY(), deposit.coverMetres()).surfaceTop()
                > new S2RockfallHistory.Column(deposit.frozen().bedrockY(), deposit.frozen().coverMetres()).surfaceTop(),
                "analytic deposition did not change rounded surface column");
        for (int z = -4; z <= 4; z++) for (int x = -4; x <= 4; x++) {
            var donor = patch.node(x, z);
            var event = donor.outgoing();
            if (event != null && event.receiverGridX() >= -4 && event.receiverGridX() <= 4
                    && event.receiverGridZ() >= -4 && event.receiverGridZ() <= 4) {
                var target = patch.node(event.receiverGridX(), event.receiverGridZ());
                check(donor.bedrockY() + donor.coverMetres() >= target.bedrockY() + target.coverMetres(),
                        "final cliff edge reversed");
            }
        }
        for (var node : run((x, z) -> 100, -2, -2, 5, 5).nodes())
            check(node.outgoing() == null, "flat release");
        for (var node : S2RockfallHistory.evolve(cliff, -2, -2, 5, 5, 1e9, () -> false).nodes())
            check(node.outgoing() == null, "high strength release");
        // Defaults weather only a fraction of 2 m; exercise the exhausted-layer proposal gate directly.
        near(S2RockfallHistory.maximumReleaseDepth(100, 98, 100), 0, 0, "exhausted release proposal");
        near(S2RockfallHistory.maximumReleaseDepth(100, 97, 100), 0, 0, "weathered below base proposal");
        near(S2RockfallHistory.maximumReleaseDepth(100, 98.25, 100), .25, 0, "weathering depleted layer");

        // The middle step has a valid raw release, but must only receive in this terminal pass.
        S2HillslopeHistory.HeightSource chain = (x, z) -> x < 0 ? 100 : x < 4 ? 50 : 0;
        var downhillChain = run(chain, -3, -3, 7, 7);
        var middle = downhillChain.node(0, 0);
        var lower = downhillChain.node(1, 0);
        double middleRelief = middle.frozen().bedrockY() + middle.frozen().coverMetres()
                - lower.frozen().bedrockY() - lower.frozen().coverMetres();
        double middleBeta = Math.atan2(middleRelief, 4), phi = Math.toRadians(35);
        double middleCritical = (4 * 10_000 / (2700 * 9.81)) * Math.sin(middleBeta) * Math.cos(phi)
                / (1 - Math.cos(middleBeta - phi));
        check(middleBeta > phi && middleRelief >= middleCritical
                        && S2RockfallHistory.maximumReleaseDepth(middle.initialY(),
                        middle.frozen().bedrockY(), middleRelief) > 0,
                "chain middle lacks a valid raw downstream proposal");
        check(middle.outgoing() == null, "raw receiver also emitted its own release");
        check(!middle.incoming().isEmpty(), "chain suppression removed the accepted upstream release");
        check(downhillChain.node(-1, 0).outgoing() != null
                        && downhillChain.node(-1, 0).outgoing().receiverGridX() == 0,
                "chain upstream release did not reach the middle step");
        for (var node : downhillChain.nodes()) accounting(node);

        // Three tall donors must not lift a common receiver above its smaller fourth donor.
        S2HillslopeHistory.HeightSource unequal = (x, z) -> {
            if (x == 0 && z == 0) return 0;
            // A low plateau prevents raw inflow from suppressing the smaller donor.
            if (x < 0) return 11;
            return 100;
        };
        var multiple = run(unequal, -3, -3, 7, 7);
        var receiver = multiple.node(0, 0);
        check(receiver.incoming().size() == 4, "unequal donor fixture failed: " + receiver.incoming());
        var smallDonor = multiple.node(-1, 0);
        double smallRelief = smallDonor.frozen().bedrockY() + smallDonor.frozen().coverMetres()
                - receiver.frozen().bedrockY() - receiver.frozen().coverMetres();
        double fullProposal = S2RockfallHistory.maximumReleaseDepth(smallDonor.initialY(),
                smallDonor.frozen().bedrockY(), smallRelief);
        check(smallDonor.outgoing() != null && smallDonor.outgoing().releaseDepthMetres() < .9 * fullProposal,
                "receiver capacity did not materially scale the unequal donor: " + smallDonor.outgoing()
                        + ", full proposal=" + fullProposal);
        check(smallDonor.outgoing().releaseDepthMetres() < 1.951239,
                "unequal donor was not scaled below the full finite-layer depth");
        for (var event : receiver.incoming()) {
            var donor = multiple.node(event.sourceGridX(), event.sourceGridZ());
            check(donor.bedrockY() + donor.coverMetres() >= receiver.bedrockY() + receiver.coverMetres(),
                    "simultaneous deposits reversed a donor edge");
        }
        for (var node : multiple.nodes()) accounting(node);
        var overlap = run(unequal, -5, -4, 11, 10);
        for (int z = -3; z <= 3; z++) for (int x = -3; x <= 3; x++)
            check(multiple.node(x, z).equals(overlap.node(x, z)), "overlap changed events or histories");
        try { patch.nodes().clear(); throw new AssertionError("mutable patch"); }
        catch (UnsupportedOperationException expected) { checks++; }
        try { receiver.incoming().clear(); throw new AssertionError("mutable incoming history"); }
        catch (UnsupportedOperationException expected) { checks++; }
        try { receiver.frozen().history().clear(); throw new AssertionError("mutable frozen history"); }
        catch (UnsupportedOperationException expected) { checks++; }
        rejects(() -> run(cliff, 0, 0, 18, 1));
        rejects(() -> run((x, z) -> Double.NaN, 0, 0, 1, 1));
        rejects(() -> S2RockfallHistory.evolve(cliff, 0, 0, 1, 1, Double.NaN, () -> false));
        rejects(() -> S2RockfallHistory.evolve(null, 0, 0, 1, 1, () -> false));
        rejects(() -> S2RockfallHistory.evolve(cliff, 0, 0, 1, 1, null));

        var field = new S2InheritedRelief(73);
        var service = new S2RockfallHistory(field);
        final int[] calls = {0};
        try {
            service.sample(400, 400, () -> ++calls[0] > 8);
            throw new AssertionError("late cancellation ignored");
        } catch (CancellationException expected) { checks++; }
        check(service.sample(400, 400).equals(new S2RockfallHistory(field).sample(400, 400)),
                "cancelled cache retained partial history");
        for (int wx : new int[]{-65, -64, -63, 63, 64, 65}) {
            int wz = -1, gx = Math.floorDiv(wx, 4), gz = Math.floorDiv(wz, 4);
            var exact = run(field::elevation, gx, gz, 2, 2);
            double tx = Math.floorMod(wx, 4) / 4.0, tz = Math.floorMod(wz, 4) / 4.0;
            double cut = 0, cover = 0;
            for (int iz = 0; iz < 2; iz++) for (int ix = 0; ix < 2; ix++) {
                var node = exact.node(gx + ix, gz + iz);
                double weight = (ix == 0 ? 1 - tx : tx) * (iz == 0 ? 1 - tz : tz);
                cut += weight * (node.initialY() - node.bedrockY());
                cover += weight * node.coverMetres();
            }
            var sample = service.sample(wx, wz);
            near(sample.bedrockY(), field.elevation(wx, wz) - cut, 0, "sample rock reconstruction");
            near(sample.coverMetres(), cover, 0, "sample cover reconstruction");
        }
        for (long seed : new long[]{73, 74, 0}) {
            var seeded = new S2InheritedRelief(seed);
            var small = run(seeded::elevation, -2, -2, 5, 5);
            long count = small.nodes().stream().filter(node -> node.outgoing() != null).count();
            for (var node : small.nodes()) accounting(node);
            System.out.println("S2 v6 seed " + seed + " small-patch release events=" + count);
        }
        System.out.println("S2RockfallHistoryTest checks=" + checks);
    }
    private static void accounting(S2RockfallHistory.Node node) {
        check(node.outgoing() == null || node.incoming().isEmpty(), "node both received and released");
        var ledger = node.ledger();
        check(ledger.originalCoverSolid() >= 0 && ledger.outgoingRockSolid() >= 0
                && ledger.outgoingCoverSolid() >= 0 && ledger.incomingRockSolid() >= 0
                && ledger.incomingCoverSolid() >= 0 && ledger.finalCoverSolid() >= 0,
                "negative ledger mass or stock");
        near(node.frozen().bedrockY() - node.bedrockY(), ledger.outgoingRockSolid() / 16,
                1e-12, "actual rock debit");
        near(ledger.originalCoverSolid() - ledger.outgoingCoverSolid() + ledger.incomingRockSolid()
                + ledger.incomingCoverSolid(), ledger.finalCoverSolid(), 1e-12, "local solid ledger");
        near(node.coverMetres() * 16 * .65, ledger.finalCoverSolid(), 1e-12, "cover reconstruction");
        check(node.bedrockY() >= node.initialY() - 2, "finite layer overdraw");
        check(node.coverMetres() >= 0, "negative cover");
        double rock = 0, cover = 0;
        for (var event : node.incoming()) {
            rock += event.bedrockSolidCubicMetres(); cover += event.strippedCoverSolidCubicMetres();
        }
        near(rock, ledger.incomingRockSolid(), 0, "incoming rock events");
        near(cover, ledger.incomingCoverSolid(), 0, "incoming cover events");
        if (node.outgoing() != null) {
            var event = node.outgoing();
            check(event.bedrockSolidCubicMetres() > 0 && event.strippedCoverSolidCubicMetres() >= 0,
                    "nonpositive credited rock or negative cover mass");
            near(event.releaseDepthMetres() * 16, event.bedrockSolidCubicMetres(), 0, "event mass");
            near(event.strippedCoverSolidCubicMetres(), ledger.outgoingCoverSolid(), 0, "cover debit event");
            check(event.endYear() == 1000 && event.betaRadians() > Math.toRadians(35), "event screen/time");
            check(event.strippedCoverSolidCubicMetres() <= ledger.originalCoverSolid(), "cover overdraw");
        }
    }
    private static void downhillEdges(S2HillslopeHistory.HeightSource source, S2RockfallHistory.Patch patch) {
        for (var node : patch.nodes()) {
            if (node.outgoing() != null) downhillEdge(source, patch, node.outgoing());
            for (var event : node.incoming()) downhillEdge(source, patch, event);
        }
    }
    private static void downhillEdge(S2HillslopeHistory.HeightSource source, S2RockfallHistory.Patch patch,
                                     S2RockfallHistory.Event event) {
        var donor = finalNode(source, patch, event.sourceGridX(), event.sourceGridZ());
        var receiver = finalNode(source, patch, event.receiverGridX(), event.receiverGridZ());
        check(donor.bedrockY() + donor.coverMetres() >= receiver.bedrockY() + receiver.coverMetres(),
                "accepted event reversed a final surface edge: " + event);
    }
    private static S2RockfallHistory.Node finalNode(S2HillslopeHistory.HeightSource source,
                                                   S2RockfallHistory.Patch patch, int x, int z) {
        if (x >= patch.minGridX() && x < patch.minGridX() + patch.width()
                && z >= patch.minGridZ() && z < patch.minGridZ() + patch.depth())
            return patch.node(x, z);
        // Reconstruct a boundary endpoint with the same four-ring dependencies and all its flows.
        return S2RockfallHistory.evolve(source, x, z, 1, 1, () -> false).node(x, z);
    }
    private static void rejects(Runnable work) {
        try { work.run(); throw new AssertionError("invalid input accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    private static void near(double actual, double expected, double tolerance, String message) {
        check(Math.abs(actual - expected) <= tolerance, message + ": " + actual + " != " + expected);
    }
    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
