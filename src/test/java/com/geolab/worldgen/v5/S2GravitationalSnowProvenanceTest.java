package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import static com.geolab.worldgen.v5.S2SpatialGravitationalSnowRedistribution.*;
import com.geolab.worldgen.v5.S2SpatialSnowSourceHistory.Kind;
import com.geolab.worldgen.v5.S2TransportedSnowLayerHistory.CohortAmount;

/** Real seed terrain with artificial forcing; provenance is mass accounting, not snow stratigraphy. */
public final class S2GravitationalSnowProvenanceTest {
    private static int checks;

    public static void main(String[] args) {
        Plan plan = plan(false);
        ProvenanceResult result = complete(plan, 100_000);
        var redistribution = result.redistribution();
        var provenance = result.provenance();

        check(redistribution.cells().size() == 9, "real seed-73 3x3 lattice");
        check(redistribution.generatedEvents().stream().anyMatch(e -> e.kind() == Kind.GRAVITATIONAL_RELOCATION),
                "observed internal transfer on real inherited relief");
        check(redistribution.generatedEvents().stream().anyMatch(e -> e.kind() == Kind.BOUNDARY_OUTPUT),
                "observed boundary output on real inherited relief");
        check(provenance.sourceHistory().equals(redistribution.snowSourceHistory()),
                "fresh provenance replay retains exact authoritative source history");
        check(provenance.transfers().size() == redistribution.generatedEvents().size(),
                "one provenance receipt per generated event");

        Map<String, S2TransportedSnowLayerHistory.TransferReceipt> receipts = new HashMap<>();
        for (var receipt : provenance.transfers()) receipts.put(receipt.eventId(), receipt);
        check(receipts.size() == redistribution.generatedEvents().size(), "generated event ids are unique");
        for (var event : redistribution.generatedEvents()) {
            var receipt = receipts.get(event.id());
            check(receipt != null, "provenance receipt for " + event.id());
            near(sum(receipt.provenance()), event.snowWaterCubicMetres());
        }

        double admitted = provenance.cohorts().stream().mapToDouble(
                S2TransportedSnowLayerHistory.Cohort::admittedSnowWater).sum();
        double finalSnow = provenance.cohorts().stream().mapToDouble(
                S2TransportedSnowLayerHistory.Cohort::finalSnowWater).sum();
        double melted = provenance.cohorts().stream().mapToDouble(
                S2TransportedSnowLayerHistory.Cohort::cumulativeMeltedSnowWater).sum();
        double exported = provenance.cohorts().stream().mapToDouble(
                S2TransportedSnowLayerHistory.Cohort::cumulativeExportedSnowWater).sum();
        for (var cohort : provenance.cohorts())
            near(cohort.admittedSnowWater(), cohort.finalSnowWater()
                    + cohort.cumulativeMeltedSnowWater() + cohort.cumulativeExportedSnowWater());
        near(admitted, finalSnow + melted + exported);
        near(finalSnow, lastSnow(provenance.sourceHistory()));
        near(melted, provenance.sourceHistory().totals().stream()
                .mapToDouble(S2SpatialSnowSourceHistory.EpochTotal::meltedSnowWater).sum());
        near(exported, provenance.sourceHistory().totals().stream()
                .mapToDouble(S2SpatialSnowSourceHistory.EpochTotal::boundaryOutput).sum());

        boolean multiHop = false;
        for (int later = 0; later < redistribution.generatedEvents().size(); later++) {
            var outgoing = redistribution.generatedEvents().get(later);
            for (int earlier = 0; earlier < later; earlier++) {
                var incoming = redistribution.generatedEvents().get(earlier);
                if (incoming.receiver().kind() == S2SpatialSnowSourceHistory.EndpointKind.CELL
                        && incoming.receiver().equals(outgoing.donor())) {
                    var priorOrigins = receipts.get(incoming.id()).provenance().stream()
                            .map(CohortAmount::cohort).toList();
                    check(receipts.get(outgoing.id()).provenance().stream()
                            .anyMatch(amount -> priorOrigins.contains(amount.cohort())),
                            "receiver preserves an original cohort through a later hop");
                    multiHop = true;
                    break;
                }
            }
            if (multiHop) break;
        }
        check(multiHop, "observed multi-hop provenance on real inherited relief");

        double originalIce = plan.climatePlan().cells().stream()
                .mapToDouble(S2SpatialSeasonalSnowIceHistory.Cell::initialIceCubicMetres).sum();
        near(lastIce(redistribution.snowSourceHistory()), originalIce);
        near(lastIce(provenance.sourceHistory()), originalIce);
        check(provenance.cohorts().stream().noneMatch(c -> c.initialEvidence().contains("ice")),
                "physical ice remains outside snow provenance");

        check(result.equals(complete(plan, 100_000)), "deterministic wrapper result");
        check(result.equals(complete(plan(true), 100_000)), "caller cell order canonicalized");
        check(result.fingerprint().matches("[0-9a-f]{64}"), "wrapper SHA-256 fingerprint");
        check(!result.fingerprint().equals(redistribution.fingerprint()), "new identity does not replace old fingerprint");
        check(redistribution.equals(evaluate(plan, () -> false)), "existing public evaluator result unchanged");

        complete(plan, provenance.provenanceOperations());
        failure(evaluateWithProvenance(plan, provenance.provenanceOperations() - 1, () -> false),
                Status.WORK_BUDGET);
        failure(evaluateWithProvenance(plan, 0, () -> false), Status.REJECTED);
        failure(evaluateWithProvenance(plan,
                S2TransportedSnowLayerHistory.MAXIMUM_PROVENANCE_OPERATIONS + 1, () -> false), Status.REJECTED);
        failure(evaluateWithProvenance(plan, 100_000, null), Status.REJECTED);
        failure(evaluateWithProvenance(plan, 100_000, () -> true), Status.CANCELLED);
        int[] redistributionPolls = {0};
        evaluate(plan, () -> { redistributionPolls[0]++; return false; });
        int[] polls = {0};
        failure(evaluateWithProvenance(plan, 100_000,
                () -> ++polls[0] > redistributionPolls[0] + 10), Status.CANCELLED);
        check(polls[0] > redistributionPolls[0] + 10, "cancellation reaches independent provenance replay");
        Thread.currentThread().interrupt();
        try {
            failure(evaluateWithProvenance(plan, 100_000, () -> false), Status.CANCELLED);
            check(Thread.currentThread().isInterrupted(), "interrupt retained");
        } finally { Thread.interrupted(); }
        check(result.equals(complete(plan, 100_000)), "atomic retry after failures");
        System.out.println("S2GravitationalSnowProvenanceTest passed: " + checks + " checks");
    }

    private static Plan plan(boolean reverse) {
        var epochs = List.of(epoch("winter-1"), epoch("winter-2"));
        var cells = new ArrayList<S2SpatialSeasonalSnowIceHistory.Cell>();
        for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++)
            cells.add(new S2SpatialSeasonalSnowIceHistory.Cell(x, z, 0, 7,
                    "declared physical ice inventory", epochs));
        if (reverse) java.util.Collections.reverse(cells);
        var climate = new S2SpatialSeasonalSnowIceHistory.Plan(73, 10, 900, 1000,
                cells, (long) cells.size() * epochs.size());
        return new Plan(climate, .1, .02, .005, .08, 100_000);
    }

    private static S2SeasonalSnowIceHistory.Epoch epoch(String id) {
        return new S2SeasonalSnowIceHistory.Epoch(id, 1, 5000, -5, 0, 0, 1,
                0, 2, 0, 0, false, "explicit artificial uncalibrated cold snowfall forcing");
    }

    private static ProvenanceResult complete(Plan plan, long limit) {
        var result = evaluateWithProvenance(plan, limit, () -> false);
        check(result.status() == Status.COMPLETE, "complete provenance: " + result.status());
        return result;
    }
    private static void failure(ProvenanceResult result, Status expected) {
        check(result.status() == expected, "status " + result.status() + " expected " + expected);
        check(result.redistribution() == null && result.provenance() == null && result.fingerprint() == null,
                "atomic provenance failure");
    }
    private static double sum(List<CohortAmount> amounts) {
        return amounts.stream().mapToDouble(CohortAmount::snowWater).sum();
    }
    private static double lastSnow(S2SpatialSnowSourceHistory.Result source) {
        int epoch = source.totals().size() - 1;
        return source.cells().stream().mapToDouble(c -> c.epochs().get(epoch).finalSnowWater()).sum();
    }
    private static double lastIce(S2SpatialSnowSourceHistory.Result source) {
        int epoch = source.totals().size() - 1;
        return source.cells().stream().mapToDouble(c -> c.epochs().get(epoch).finalIce()).sum();
    }
    private static void near(double actual, double expected) {
        check(Double.isFinite(actual) && Math.abs(actual - expected)
                <= 1e-9 * Math.max(1, Math.abs(expected)), actual + " != " + expected);
    }
    private static void check(boolean condition, String message) {
        checks++; if (!condition) throw new AssertionError(message);
    }
}
