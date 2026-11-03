package com.geolab.worldgen.v5;

import java.util.Arrays;
import java.util.List;

/** Hypothetical arithmetic fixtures only; these are not calibrated climate or terrain acceptance. */
public final class S2SurfaceIceHistoryTest {
    private static int checks;

    public static void main(String[] args) {
        var cold = epoch("cold", 1, -5, .9, 1);
        var warm = epoch("warm", 1, 5, .2, 1);
        var plan = plan(List.of(cold, warm));
        var result = complete(plan);
        check(result.steps().size() == 2, "one step per epoch");
        var first = result.steps().get(0);
        near(first.initialIce(), 0, "initially ice free");
        near(first.temperatureCelsius(), -5, "cold temperature");
        near(first.precipitationWater(), 90, "cold precipitation water");
        near(first.snowWater(), 90, "cold snowfall water");
        near(first.rainWater(), 0, "cold rain");
        near(first.accumulatedIce(), 100, "snow water to ice density conversion");
        near(first.requestedMeltIce(), 0, "cold melt demand");
        near(first.finalIce(), 100, "cold final ice");
        var last = result.steps().get(1);
        near(last.initialIce(), 100, "chronological inventory handoff");
        near(last.rainWater(), 20, "warm rain");
        near(last.snowWater(), 0, "warm snowfall");
        near(last.requestedMeltIce(), 500 * 1000. / 900, "interval temperature melt demand");
        near(last.meltedIce(), 100, "melt limited by available ice");
        near(last.meltWater(), 90, "melt ice to water density conversion");
        near(last.finalIce(), 0, "warm inventory exhausted");
        for (var step : result.steps()) {
            near(step.iceResidual(), 0, "ice conservation residual");
            near(step.waterResidual(), 0, "water conservation residual");
            near(step.initialIce() + step.accumulatedIce() - step.meltedIce(),
                    step.finalIce(), "independent ice ledger");
            near(step.snowWater() + step.rainWater(), step.precipitationWater(), "phase partition");
            near(step.accumulatedIce() * 900, step.snowWater() * 1000, "accumulation mass");
            near(step.meltedIce() * 900, step.meltWater() * 1000, "melt mass");
        }

        var mixed = complete(plan(List.of(epoch("mixed", 1, 1, .9, 0)))).steps().get(0);
        near(mixed.accumulatedIce(), 50, "mixed phase ice accumulation");
        near(mixed.rainWater(), 45, "mixed phase rainfall");
        near(mixed.snowWater(), 45, "mixed phase snowfall");
        near(mixed.finalIce(), 50, "mixed phase terminal stock");
        var dry = complete(plan(List.of(epoch("dry cold", 1, -20, 0, 1)))).steps().get(0);
        near(dry.finalIce(), 0, "cold alone does not create ice");
        var lapse = new S2SurfaceIceHistory.Epoch("lapse", 1, 2000, 8, 1000,
                -.006, .9, 0, 2, 0, 0, "hypothetical lapse forcing");
        near(complete(plan(List.of(lapse))).steps().get(0).temperatureCelsius(), 2, "elevation lapse correction");

        check(result.equals(complete(plan)), "deterministic full result");
        check(result.fingerprint() != null && result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 receipt");
        var changed = new S2SurfaceIceHistory.Epoch("cold", 1, 0, -5, 0, 0,
                .9, 0, 2, 0, 1, "different hypothetical evidence");
        check(!result.fingerprint().equals(complete(plan(List.of(changed, warm))).fingerprint()),
                "forcing evidence contributes to receipt");
        var changedSite = new S2SurfaceIceHistory.Site("hypothetical source", "support-a", 100, 0,
                "different initial evidence");
        check(!result.fingerprint().equals(complete(new S2SurfaceIceHistory.Plan(changedSite, 900, 1000,
                List.of(cold, warm), 100)).fingerprint()), "initial evidence contributes to receipt");
        var whole = complete(plan(List.of(epoch("whole", 2, -5, .9, 0))));
        var split = complete(plan(List.of(epoch("part one", 1, -5, .9, 0), epoch("part two", 1, -5, .9, 0))));
        near(whole.steps().get(0).finalIce(), split.steps().get(1).finalIce(), "constant cold split interval invariant");
        try { result.steps().clear(); throw new AssertionError("mutable step receipt"); }
        catch (UnsupportedOperationException expected) { checks++; }

        failed(S2SurfaceIceHistory.evaluate(new S2SurfaceIceHistory.Plan(site(), 900, 1000,
                List.of(cold, warm), 1), () -> false), S2SurfaceIceHistory.Status.WORK_BUDGET);
        failed(S2SurfaceIceHistory.evaluate(plan, () -> true), S2SurfaceIceHistory.Status.CANCELLED);
        int[] polls = {0};
        failed(S2SurfaceIceHistory.evaluate(plan, () -> ++polls[0] > 2), S2SurfaceIceHistory.Status.CANCELLED);
        check(polls[0] > 2, "late cancellation was polled");
        Thread.currentThread().interrupt();
        try {
            failed(S2SurfaceIceHistory.evaluate(plan, () -> false), S2SurfaceIceHistory.Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interruption flag retained");
        } finally { Thread.interrupted(); }

        rejected(null);
        failed(S2SurfaceIceHistory.evaluate(plan, null), S2SurfaceIceHistory.Status.REJECTED);
        rejected(plan(List.of()));
        rejected(plan(Arrays.asList(cold, null)));
        rejected(plan(List.of(cold, cold)));
        rejected(new S2SurfaceIceHistory.Plan(null, 900, 1000, List.of(cold), 100));
        rejected(new S2SurfaceIceHistory.Plan(site(), 900, 1000, null, 100));
        rejected(new S2SurfaceIceHistory.Plan(site(), 900, 1000, List.of(cold), 0));
        rejected(new S2SurfaceIceHistory.Plan(site(), 1100, 1000, List.of(cold), 100));
        for (double bad : new double[] {-1, 0, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejected(new S2SurfaceIceHistory.Plan(site(), bad, 1000, List.of(cold), 100));
            rejected(new S2SurfaceIceHistory.Plan(site(), 900, bad, List.of(cold), 100));
            rejected(new S2SurfaceIceHistory.Plan(new S2SurfaceIceHistory.Site("source", "support", bad, 0,
                    "hypothetical initial state"), 900, 1000, List.of(cold), 100));
        }
        rejected(new S2SurfaceIceHistory.Plan(new S2SurfaceIceHistory.Site(" ", "support", 100, 0, "evidence"),
                900, 1000, List.of(cold), 100));
        rejected(new S2SurfaceIceHistory.Plan(new S2SurfaceIceHistory.Site("source", " ", 100, 0, "evidence"),
                900, 1000, List.of(cold), 100));
        rejected(new S2SurfaceIceHistory.Plan(new S2SurfaceIceHistory.Site("source", "support", 100, 0, " "),
                900, 1000, List.of(cold), 100));
        for (double bad : new double[] {-1, Double.NaN, Double.POSITIVE_INFINITY}) {
            rejected(new S2SurfaceIceHistory.Plan(new S2SurfaceIceHistory.Site("source", "support", 100, bad, "evidence"),
                    900, 1000, List.of(cold), 100));
            rejected(plan(List.of(epoch("invalid duration", bad, -5, .9, 1))));
            rejected(plan(List.of(epoch("invalid precipitation", 1, -5, bad, 1))));
            rejected(plan(List.of(epoch("invalid melt", 1, 5, .9, bad))));
        }
        rejected(plan(List.of(epoch("zero duration", 0, -5, .9, 1))));
        rejected(plan(List.of(epoch(" ", 1, -5, .9, 1))));
        rejected(plan(List.of(epoch("NaN temperature", 1, Double.NaN, .9, 1))));
        rejected(plan(List.of(new S2SurfaceIceHistory.Epoch("evidence", 1, 0, -5, 0, 0,
                .9, 0, 2, 0, 1, " "))));
        rejected(plan(List.of(new S2SurfaceIceHistory.Epoch("phase order", 1, 0, -5, 0, 0,
                .9, 2, 0, 0, 1, "hypothetical forcing"))));
        rejected(plan(List.of(new S2SurfaceIceHistory.Epoch("phase equal", 1, 0, -5, 0, 0,
                .9, 0, 0, 0, 1, "hypothetical forcing"))));
        rejected(plan(List.of(new S2SurfaceIceHistory.Epoch("NaN phase", 1, 0, -5, 0, 0,
                .9, Double.NaN, 2, 0, 1, "hypothetical forcing"))));
        rejected(plan(List.of(new S2SurfaceIceHistory.Epoch("NaN threshold", 1, 0, -5, 0, 0,
                .9, 0, 2, Double.NaN, 1, "hypothetical forcing"))));
        rejected(plan(List.of(epoch("precipitation overflow", Double.MAX_VALUE, -5, Double.MAX_VALUE, 1))));
        rejected(plan(List.of(epoch("melt overflow", 1, Double.MAX_VALUE, .9, Double.MAX_VALUE))));
        rejected(plan(List.of(new S2SurfaceIceHistory.Epoch("lapse overflow", 1, Double.MAX_VALUE,
                0, -Double.MAX_VALUE, -1, .9, 0, 2, 0, 1, "hypothetical forcing"))));
        System.out.println("S2SurfaceIceHistoryTest checks=" + checks);
    }

    private static S2SurfaceIceHistory.Site site() {
        return new S2SurfaceIceHistory.Site("hypothetical source", "support-a", 100, 0, "hypothetical initial state");
    }
    private static S2SurfaceIceHistory.Epoch epoch(String id, double years, double temperature,
            double precipitation, double melt) {
        return new S2SurfaceIceHistory.Epoch(id, years, 0, temperature, 0, 0, precipitation,
                0, 2, 0, melt, "hypothetical forcing");
    }
    private static S2SurfaceIceHistory.Plan plan(List<S2SurfaceIceHistory.Epoch> epochs) {
        return new S2SurfaceIceHistory.Plan(site(), 900, 1000, epochs, 100);
    }
    private static S2SurfaceIceHistory.Result complete(S2SurfaceIceHistory.Plan plan) {
        var result = S2SurfaceIceHistory.evaluate(plan, () -> false);
        check(result.status() == S2SurfaceIceHistory.Status.COMPLETE, "expected COMPLETE got " + result.status());
        return result;
    }
    private static void rejected(S2SurfaceIceHistory.Plan plan) {
        failed(S2SurfaceIceHistory.evaluate(plan, () -> false), S2SurfaceIceHistory.Status.REJECTED);
    }
    private static void failed(S2SurfaceIceHistory.Result result, S2SurfaceIceHistory.Status expected) {
        check(result.status() == expected, "expected " + expected + " got " + result.status());
        check(result.steps().isEmpty() && result.fingerprint() == null, "atomic failure receipt");
    }
    private static void near(double actual, double expected, String message) {
        check(Double.isFinite(actual) && Math.abs(actual - expected) <= 1e-10 * Math.max(1, Math.abs(expected)),
                message + ": expected " + expected + " got " + actual);
    }
    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
