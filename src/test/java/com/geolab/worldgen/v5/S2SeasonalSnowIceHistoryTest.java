package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static com.geolab.worldgen.v5.S2SeasonalSnowIceHistory.*;

/** Bounded hypothetical arithmetic fixtures; no calibrated climate or terrain claims. */
public final class S2SeasonalSnowIceHistoryTest {
    private static int checks;
    public static void main(String[] args) {
        var cold = epoch("cold", -5, 1, 1, false);
        var warm = epoch("warm", 2, 0, .1, true);
        var result = complete(plan(0, 100, List.of(cold, warm), 10));
        var first = result.steps().get(0); var last = result.steps().get(1);
        near(first.finalSnowWater(), 100); near(first.finalIce(), 100);
        near(last.meltedSnowWater(), 20); near(last.meltedIce(), 0); near(last.finalSnowWater(), 80);
        check(last.ablationSeasonEnd(), "caller boundary retained");
        var exhausted = complete(plan(10, 100, List.of(epoch("exhaust", 2, 0, .5, true)), 10)).steps().get(0);
        near(exhausted.meltedSnowWater(), 10); near(exhausted.meltedIce(), 100);
        near(exhausted.meltWater(), 100); near(exhausted.finalIce(), 0);
        var seasons = List.of(cold, warm, epoch("cold2", -5, 1, 1, false), epoch("warm2", 2, 0, .1, true));
        var carried = complete(plan(0, 100, seasons, 10));
        near(carried.steps().get(2).initialSnowWater(), 80);
        near(carried.steps().get(3).finalSnowWater(), 160); near(carried.steps().get(3).finalIce(), 100);
        var reversed = complete(plan(0, 100, List.of(warm, cold), 10));
        check(reversed.steps().get(1).finalIce() < last.finalIce(), "ordering controls exposed ice melt");
        near(complete(plan(0, 0, List.of(epoch("mixed", 1, 1, 0, false)), 10)).steps().get(0).snowfallWater(), 50);
        near(complete(plan(0, 0, List.of(epoch("rain", 2, 1, 0, false)), 10)).steps().get(0).rainWater(), 100);
        for (int i = 0; i < 24; i++) {
            var p = plan(i, 100, List.of(epoch("case" + i, i / 4. - 2, .2, .03, i % 2 == 0)), 10);
            var r = complete(p); var s = r.steps().get(0);
            near(s.initialSnowWater() + s.initialIce() * .9 + s.precipitationWater(),
                    s.finalSnowWater() + s.finalIce() * .9 + s.rainWater() + s.meltWater());
            near(s.precipitationWater(), s.snowfallWater() + s.rainWater());
            near(s.meltWater(), s.meltedSnowWater() + s.meltedIce() * .9);
            near(s.waterResidual(), 0);
            check(r.equals(complete(p)), "deterministic result");
        }
        check(!result.fingerprint().equals(reversed.fingerprint()), "ordered input fingerprint");
        check(!result.fingerprint().equals(complete(plan(0, 100, List.of(cold, warm), 11)).fingerprint()), "budget fingerprint");
        check(!result.fingerprint().equals(complete(plan(1, 100, List.of(cold, warm), 10)).fingerprint()), "stock fingerprint");
        var changedEvidence = new Epoch(cold.id(), 1, 0, -5, 0, 0, 1, 0, 2, 0, 1, false, "changed evidence");
        check(!result.fingerprint().equals(complete(plan(0, 100, List.of(changedEvidence, warm), 10)).fingerprint()), "evidence fingerprint");
        var changedBoundary = epoch("warm", 2, 0, .1, false);
        check(!result.fingerprint().equals(complete(plan(0, 100, List.of(cold, changedBoundary), 10)).fingerprint()), "boundary fingerprint");
        var mutable = new ArrayList<>(List.of(cold)); var copied = plan(0, 0, mutable, 10); mutable.clear();
        check(copied.epochs().size() == 1, "input defensive copy");
        try { copied.epochs().clear(); throw new AssertionError(); } catch (UnsupportedOperationException expected) { checks++; }
        try { result.steps().clear(); throw new AssertionError(); } catch (UnsupportedOperationException expected) { checks++; }
        failed(evaluate(plan(0, 100, seasons, 1), () -> false), Status.WORK_BUDGET);
        failed(evaluate(plan(0, 0, Arrays.asList(cold, null), 10), () -> false), Status.REJECTED);
        failed(evaluate(plan(-1, 0, List.of(cold), 10), () -> false), Status.REJECTED);
        failed(evaluate(plan(0, 0, List.of(cold, cold), 10), () -> false), Status.REJECTED);
        failed(evaluate(plan(0, 0, List.of(), 10), () -> false), Status.REJECTED);
        failed(evaluate(plan(0, 0, List.of(cold), 0), () -> false), Status.REJECTED);
        failed(evaluate(null, () -> false), Status.REJECTED);
        failed(evaluate(copied, null), Status.REJECTED);
        failed(evaluate(copied, () -> true), Status.CANCELLED);
        int[] polls = {0}; failed(evaluate(plan(0, 100, seasons, 10), () -> ++polls[0] > 2), Status.CANCELLED);
        Thread.currentThread().interrupt();
        try { failed(evaluate(copied, () -> false), Status.CANCELLED); check(Thread.currentThread().isInterrupted(), "flag retained"); }
        finally { Thread.interrupted(); }
        complete(copied);
        check(checks >= 100, "bounded assertion floor");
        System.out.println("S2SeasonalSnowIceHistoryTest passed: " + checks + " checks");
    }
    private static Epoch epoch(String id, double temperature, double precipitation, double melt, boolean end) {
        return new Epoch(id, 1, 0, temperature, 0, 0, precipitation, 0, 2, 0, melt, end, "hypothetical forcing");
    }
    private static Plan plan(double snow, double ice, List<Epoch> epochs, long budget) {
        return new Plan(new Site("hypothetical source", "fixed planimetric support", 100, snow, ice,
                "declared initial stocks"), 900, 1000, epochs, budget);
    }
    private static Result complete(Plan plan) {
        var result = evaluate(plan, () -> false); check(result.status() == Status.COMPLETE, "complete"); return result;
    }
    private static void failed(Result result, Status status) {
        check(result.status() == status, "failure status"); check(result.steps().isEmpty(), "atomic steps");
        check(result.fingerprint() == null, "atomic fingerprint");
    }
    private static void near(double actual, double expected) { check(Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)), "arithmetic " + actual + " != " + expected); }
    private static void check(boolean value, String message) { checks++; if (!value) throw new AssertionError(message); }
}
