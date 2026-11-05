package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import static com.geolab.worldgen.v5.S2SpatialGravitationalSnowRedistribution.*;

/** Production-v7 surface adapter checks; synthetic snow forcing is not calibration evidence. */
public final class S2RunoffGravitationalSnowRedistributionTest {
    private static int checks;

    public static void main(String[] args) {
        var plan = plan(73, 10, 0, 0);
        var actual = S2RunoffGravitationalSnowRedistribution.evaluate(plan, () -> false);
        complete(actual);
        check(actual.equals(S2RunoffGravitationalSnowRedistribution.evaluate(plan, () -> false)),
                "v7 adapter deterministic");

        var v7 = new S2RunoffHistory(new S2RockfallHistory(new S2InheritedRelief(73)));
        boolean observedFractional = false;
        for (var cell : actual.cells()) {
            var column = v7.sample((int) cell.centreX(), (int) cell.centreZ(), () -> false);
            check(cell.bedElevationMetres() == column.bedrockY() + column.coverMetres(),
                    "not the exact continuous v7 final surface");
            observedFractional |= cell.bedElevationMetres() != column.surfaceTop();
        }
        check(observedFractional, "continuous v7 samples collapsed to rounded native tops");
        String identity = S2RunoffHistory.VERSION + "/"
                + S2RunoffGravitationalSnowRedistribution.VERSION + "/seed=73";
        var direct = evaluateOnSurface(plan, (x, z) -> {
            var column = v7.sample((int) x, (int) z, () -> false);
            return column.bedrockY() + column.coverMetres();
        }, identity, () -> false);
        check(actual.equals(direct), "v7 samples or exact surface identity differ");

        rejected(S2RunoffGravitationalSnowRedistribution.evaluate(plan(73, 9, 0, 0), () -> false));
        rejected(S2RunoffGravitationalSnowRedistribution.evaluate(plan(73, Double.NaN, 0, 0), () -> false));
        rejected(S2RunoffGravitationalSnowRedistribution.evaluate(
                plan(73, 10, 2_999_997, 0), () -> false));
        rejected(S2RunoffGravitationalSnowRedistribution.evaluate(null, () -> false));
        rejected(S2RunoffGravitationalSnowRedistribution.evaluate(plan, null));
        failed(S2RunoffGravitationalSnowRedistribution.evaluate(plan, () -> true), Status.CANCELLED);
        System.out.println("S2RunoffGravitationalSnowRedistributionTest passed: " + checks + " checks");
    }

    private static Plan plan(long seed, double size, int startX, int startZ) {
        var epochs = List.of(new S2SeasonalSnowIceHistory.Epoch("e0", 1, 1000, -5,
                0, 0, 1, 0, 2, 0, 0, false, "test-only artificial climate input"));
        var cells = new ArrayList<S2SpatialSeasonalSnowIceHistory.Cell>();
        for (int z = startZ; z < startZ + 3; z++) for (int x = startX; x < startX + 3; x++)
            cells.add(new S2SpatialSeasonalSnowIceHistory.Cell(x, z, 0, 5,
                    "test-only initial inventory", epochs));
        var climate = new S2SpatialSeasonalSnowIceHistory.Plan(seed, size, 900, 1000,
                cells, cells.size());
        return new Plan(climate, .1, .02, .005, .08, 10_000);
    }

    private static void complete(Result result) {
        check(result.status() == Status.COMPLETE, "complete, got " + result.status());
        check(result.fingerprint() != null && result.fingerprint().matches("[0-9a-f]{64}"),
                "complete fingerprint");
    }

    private static void rejected(Result result) {
        failed(result, Status.REJECTED);
    }

    private static void failed(Result result, Status status) {
        check(result.status() == status, status + ", got " + result.status());
        check(result.cells().isEmpty() && result.generatedEvents().isEmpty()
                && result.eventReceipts().isEmpty() && result.snowSourceHistory() == null
                && result.operations() == 0 && result.fingerprint() == null, "atomic failure");
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
