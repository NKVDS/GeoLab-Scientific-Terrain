package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v5.S2SnowLayerHistory.*;

/** Hypothetical arithmetic fixtures, not calibrated snow ages or firn evidence. */
public final class S2SnowLayerHistoryTest {
    private static int checks;

    public static void main(String[] args) {
        var seasons = List.of(epoch("winter1", -5, 1, 0, false),
                epoch("summer1", 2, 0, .1, true), epoch("winter2", -5, 1, 0, false),
                epoch("summer2", 2, 0, .1, true));
        var p = plan(0, 100, seasons, 100);
        var result = complete(p);
        check(result.epochs().size() == 4 && result.layers().size() == 2, "two winters and summers");
        var old = result.layers().get(0);
        var fresh = result.layers().get(1);
        check(old.source() == Source.EPOCH_SNOWFALL && old.sourceEpochId().equals("winter1"), "old provenance");
        check(fresh.sourceEpochId().equals("winter2"), "fresh provenance");
        check(old.evidence().equals("hypothetical forcing"), "source evidence retained");
        near(old.initialSnowWater(), 100); near(old.finalSnowWater(), 80);
        near(fresh.initialSnowWater(), 100); near(fresh.finalSnowWater(), 80);
        check(old.ablationSeasonEndsSurvived() == 2, "old survives two explicit ends");
        check(fresh.ablationSeasonEndsSurvived() == 1, "new survives one explicit end");
        var last = result.epochs().get(3);
        check(last.surfaceMeltByLayer().size() == 1, "only surface layer melts");
        check(last.surfaceMeltByLayer().get(0).layerId().equals(fresh.id()), "new snow melts first");
        near(last.surfaceMeltByLayer().get(0).snowWaterMelted(), 20);
        near(last.finalSnowWater(), 160);

        var deeperSeasons = new ArrayList<>(seasons);
        deeperSeasons.set(3, epoch("summer2", 2, 0, .6, true));
        var deeper = complete(plan(0, 100, deeperSeasons, 100));
        var melts = deeper.epochs().get(3).surfaceMeltByLayer();
        check(melts.size() == 2, "melt penetrates older snow");
        check(melts.get(0).layerId().equals(deeper.layers().get(1).id()), "new layer exhausted first");
        check(melts.get(1).layerId().equals(deeper.layers().get(0).id()), "old layer reached second");
        near(melts.get(0).snowWaterMelted(), 100); near(melts.get(1).snowWaterMelted(), 20);
        near(deeper.layers().get(0).finalSnowWater(), 60);
        near(deeper.layers().get(1).finalSnowWater(), 0);
        check(deeper.layers().get(1).ablationSeasonEndsSurvived() == 0, "exhausted layer misses summer end");
        check(deeper.layers().get(0).ablationSeasonEndsSurvived() == 2, "surviving old layer counts end");

        var exhausted = complete(plan(10, 100, List.of(epoch("exhaust", 2, 0, .5, true)), 100));
        check(exhausted.layers().size() == 1, "ice never becomes a snow layer");
        var undated = exhausted.layers().get(0);
        check(undated.source() == Source.INITIAL_UNDATED_STOCK, "initial snow explicitly undated");
        check(undated.sourceEpochId() == null, "no fabricated initial epoch");
        check(undated.evidence().equals("declared initial stocks"), "initial evidence retained");
        near(undated.initialSnowWater(), 10); near(undated.finalSnowWater(), 0);
        near(undated.cumulativeMeltWater(), 10);
        check(undated.ablationSeasonEndsSurvived() == 0, "exhausted initial stock has no survived end");
        near(exhausted.epochs().get(0).surfaceMeltByLayer().get(0).snowWaterMelted(), 10);
        var iceOnly = complete(plan(0, 100, List.of(epoch("ice-only", 2, 0, .5, true)), 100));
        check(iceOnly.layers().isEmpty(), "melting bare ice produces no snow cohorts");
        check(iceOnly.epochs().get(0).surfaceMeltByLayer().isEmpty(), "ice melt omitted from snow receipts");
        var initial = complete(plan(30, 0, List.of(epoch("cold", -5, 0, 0, false),
                epoch("end", -5, 0, 0, true)), 100));
        near(initial.layers().get(0).finalSnowWater(), 30);
        check(initial.layers().get(0).ablationSeasonEndsSurvived() == 1, "only explicit ends count");

        conserved(p, result);
        conserved(plan(0, 100, deeperSeasons, 100), deeper);
        conserved(plan(10, 100, List.of(epoch("exhaust", 2, 0, .5, true)), 100), exhausted);
        check(result.equals(complete(p)), "deterministic chronology and fingerprint");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "SHA-256 fingerprint");
        var otherBudget = complete(new Plan(p.seasonalPlan(), 101));
        check(!result.fingerprint().equals(otherBudget.fingerprint()), "layer budget affects fingerprint");
        check(result.seasonalFingerprint().equals(otherBudget.seasonalFingerprint()), "layer budget leaves ledger identity unchanged");
        check(!result.fingerprint().equals(deeper.fingerprint()), "changed forcing affects fingerprint");
        var noEnd = new ArrayList<>(seasons);
        noEnd.set(3, epoch("summer2", 2, 0, .1, false));
        check(!result.fingerprint().equals(complete(plan(0, 100, noEnd, 100)).fingerprint()), "boundary affects fingerprint");
        var evidence = new ArrayList<>(seasons);
        var first = seasons.get(0);
        evidence.set(0, new S2SeasonalSnowIceHistory.Epoch(first.id(), 1, 0, -5, 0, 0, 1,
                0, 2, 0, 0, false, "different source evidence"));
        check(!result.fingerprint().equals(complete(plan(0, 100, evidence, 100)).fingerprint()), "evidence affects fingerprint");

        immutable(() -> result.layers().clear());
        immutable(() -> result.epochs().clear());
        immutable(() -> last.surfaceMeltByLayer().clear());
        var mutableMelts = new ArrayList<>(last.surfaceMeltByLayer());
        var copiedEpoch = new EpochLayers(last.epochId(), last.ablationSeasonEnd(), last.initialSnowWater(),
                last.snowfallWater(), last.meltedSnowWater(), last.finalSnowWater(), last.newLayerId(), mutableMelts);
        mutableMelts.clear();
        check(copiedEpoch.surfaceMeltByLayer().size() == 1, "epoch constructor copies mutable receipts");
        var mutableEpochs = new ArrayList<>(result.epochs());
        var mutableLayers = new ArrayList<>(result.layers());
        var copiedResult = new Result(Status.COMPLETE, result.seasonalFingerprint(), mutableEpochs,
                mutableLayers, result.fingerprint());
        mutableEpochs.clear(); mutableLayers.clear();
        check(copiedResult.equals(result), "result constructor copies mutable lists");

        complete(new Plan(p.seasonalPlan(), 15));
        failed(evaluate(new Plan(p.seasonalPlan(), 14), () -> false), Status.WORK_BUDGET);
        failed(evaluate(new Plan(p.seasonalPlan(), 1), () -> false), Status.WORK_BUDGET);
        var limitedLedger = new S2SeasonalSnowIceHistory.Plan(p.seasonalPlan().site(), 900, 1000, seasons, 1);
        failed(evaluate(new Plan(limitedLedger, 100), () -> false), Status.WORK_BUDGET);
        failed(evaluate(new Plan(p.seasonalPlan(), 0), () -> false), Status.REJECTED);
        failed(evaluate(new Plan(p.seasonalPlan(), MAXIMUM_LAYER_OPERATIONS + 1), () -> false), Status.REJECTED);
        failed(evaluate(new Plan(null, 100), () -> false), Status.REJECTED);
        failed(evaluate(null, () -> false), Status.REJECTED);
        failed(evaluate(p, null), Status.REJECTED);
        failed(evaluate(p, () -> true), Status.CANCELLED);
        int[] ledgerPolls = {0};
        S2SeasonalSnowIceHistory.evaluate(p.seasonalPlan(), () -> { ledgerPolls[0]++; return false; });
        int[] polls = {0};
        failed(evaluate(p, () -> ++polls[0] > ledgerPolls[0] + 4), Status.CANCELLED);
        check(polls[0] > ledgerPolls[0] + 4, "cancellation reached layer tracing");
        Thread.currentThread().interrupt();
        try {
            failed(evaluate(p, () -> false), Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interrupt flag retained");
        } finally { Thread.interrupted(); }
        complete(p);
        System.out.println("S2SnowLayerHistoryTest passed: " + checks + " checks");
    }

    private static void conserved(Plan plan, Result result) {
        var ledger = S2SeasonalSnowIceHistory.evaluate(plan.seasonalPlan(), () -> false);
        check(result.seasonalFingerprint().equals(ledger.fingerprint()), "linked ledger fingerprint");
        double remaining = 0;
        for (var layer : result.layers()) {
            near(layer.initialSnowWater(), layer.finalSnowWater() + layer.cumulativeMeltWater());
            double receiptTotal = result.epochs().stream().flatMap(e -> e.surfaceMeltByLayer().stream())
                    .filter(m -> m.layerId().equals(layer.id())).mapToDouble(LayerMelt::snowWaterMelted).sum();
            near(receiptTotal, layer.cumulativeMeltWater());
            remaining += layer.finalSnowWater();
        }
        near(remaining, ledger.steps().get(ledger.steps().size() - 1).finalSnowWater());
        for (int i = 0; i < result.epochs().size(); i++) {
            var epoch = result.epochs().get(i);
            var step = ledger.steps().get(i);
            near(epoch.initialSnowWater() + epoch.snowfallWater(), epoch.finalSnowWater() + epoch.meltedSnowWater());
            near(epoch.meltedSnowWater(), epoch.surfaceMeltByLayer().stream().mapToDouble(LayerMelt::snowWaterMelted).sum());
            near(epoch.finalSnowWater(), step.finalSnowWater());
            for (var melt : epoch.surfaceMeltByLayer()) check(melt.epochId().equals(epoch.epochId()), "melt provenance");
        }
    }

    private static S2SeasonalSnowIceHistory.Epoch epoch(String id, double temperature,
            double precipitation, double melt, boolean end) {
        return new S2SeasonalSnowIceHistory.Epoch(id, 1, 0, temperature, 0, 0, precipitation,
                0, 2, 0, melt, end, "hypothetical forcing");
    }
    private static Plan plan(double snow, double ice, List<S2SeasonalSnowIceHistory.Epoch> epochs, long budget) {
        var site = new S2SeasonalSnowIceHistory.Site("hypothetical source", "fixed planimetric support",
                100, snow, ice, "declared initial stocks");
        return new Plan(new S2SeasonalSnowIceHistory.Plan(site, 900, 1000, epochs, 10), budget);
    }
    private static Result complete(Plan plan) {
        var result = evaluate(plan, () -> false);
        check(result.status() == Status.COMPLETE, "complete");
        return result;
    }
    private static void failed(Result result, Status status) {
        check(result.status() == status, "failure status");
        check(result.epochs().isEmpty() && result.layers().isEmpty(), "atomic history");
        check(result.seasonalFingerprint() == null && result.fingerprint() == null, "atomic fingerprints");
    }
    private static void immutable(Runnable mutation) {
        try { mutation.run(); throw new AssertionError("mutable output"); }
        catch (UnsupportedOperationException expected) { checks++; }
    }
    private static void near(double actual, double expected) {
        check(Math.abs(actual - expected) <= 1e-9 * Math.max(1, Math.abs(expected)), "arithmetic " + actual + " != " + expected);
    }
    private static void check(boolean value, String message) {
        checks++;
        if (!value) throw new AssertionError(message);
    }
}
