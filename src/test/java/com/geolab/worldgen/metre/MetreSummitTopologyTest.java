package com.geolab.worldgen.metre;

/** Small exact-block topology witnesses, not a production terrain certificate. */
public final class MetreSummitTopologyTest {
    private static int assertions;
    public static void main(String[] args) {
        var bounds = new StagedMetrePatch.Bounds(-10, -4, 7, 3);
        int[] line = {0, 12, 7, 4, 7, 10, 0};
        var dry = patch(bounds, line);
        var e = MetreSummitTopology.observe(dry, 2, 21);
        check(e.sampledColumns() == 21 && e.dryFingerprint().equals(dry.witness().patchFingerprint()), "exact final columns bound");
        check(e.summits().size() == 2, "two observed interior summits, no preset teeth");
        var secondary = e.summits().stream().filter(s -> s.summit().solidTopY() == 10).findFirst().orElseThrow();
        check(secondary.hasClosedSaddle() && secondary.observedReliefMetres() == 6, "actual secondary peak relief above merge col");
        check(secondary.mergeSaddle().orElseThrow().equals(new MetreSummitTopology.Point(-7, -3, 4)), "actual saddle position, including negative coordinates");
        check(e.summits().getFirst().mergeSaddle().isEmpty() && !e.summits().getFirst().hasClosedSaddle(), "highest peak does not invent global key col");
        check(e.equals(MetreSummitTopology.observe(dry, 2, 21)), "repeat observation stable");
        rejects(() -> MetreSummitTopology.observe(dry, 2, 20), "budget exhaustion is not silent downsampling");
        rejects(() -> MetreSummitTopology.observe(dry, 0, 21), "zero-relief labels rejected");

        var plateau = patch(bounds, new int[]{0, 12, 12, 4, 7, 10, 0});
        var p = MetreSummitTopology.observe(plateau, 2, 21);
        check(p.summits().size() == 2, "flat summit plateau is one summit");
        check(p.summits().getFirst().summit().x() == -9, "stable observed plateau representative");
        var flat = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(20, 10), "flat-fixture", bounds, 21);
        check(MetreSummitTopology.observe(flat, 2, 21).summits().isEmpty(), "flat legal counterexample has no invented peaks");
        var highY = new StagedMetrePatch.Bounds(28_000_000, -28_000_000, 7, 3);
        var elevated = StagedMetrePatch.sampleFinalDry((x, z) -> {
            int i = x - highY.minX();
            return new StagedMetrePatch.DryColumn(5000, 4200 + (z == highY.minZ() + 1 ? line[i] : 0));
        }, "above-old-y-key-fixture", highY, 21);
        check(MetreSummitTopology.observe(elevated, 2, 21).summits().stream().anyMatch(s -> s.hasClosedSaddle()
                && s.summit().solidTopY() == 4210 && s.observedReliefMetres() == 6), "native high-Y and original horizontal range");
        System.out.println("METRE_SUMMIT_TOPOLOGY_OK assertions=" + assertions + " block_writes=false");
    }
    private static StagedMetrePatch patch(StagedMetrePatch.Bounds b, int[] line) {
        return StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(20,
                z == b.minZ() + 1 ? line[x - b.minX()] : 0), "topology-fixture", b, 21);
    }
    private static void check(boolean ok, String label) { assertions++; if (!ok) throw new AssertionError(label); }
    private static void rejects(Runnable action, String label) {
        assertions++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError(label);
    }
}
