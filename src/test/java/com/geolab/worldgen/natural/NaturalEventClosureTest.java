package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.MetreRegionalEnvironment;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;
import com.geolab.worldgen.height.TallWorldSpec;

import java.util.ArrayList;
import java.util.List;

/** Contract tests for the executable event/history aggregation. */
public final class NaturalEventClosureTest {
    private static int checks;

    public static void main(String[] args) {
        completeEvidenceAndSoftRatio();
        unknownRoleNeverBecomesOrdinary();
        missingHistoryAndDisabledModulesRemainVisible();
        duplicateIdentityIsInvalid();
        System.out.println("NATURAL_EVENT_CLOSURE_OK checks=" + checks);
    }

    private static void completeEvidenceAndSoftRatio() {
        var lineage = completeLineage();
        var special = observation("r/0", "p0", "c-special", SpatialMetrePlanCompiler.FinalRole.SPECIAL, true, lineage);
        var ordinary = observation("r/0", "p1", "c-ordinary", SpatialMetrePlanCompiler.FinalRole.ORDINARY, true, lineage);
        var report = NaturalEventClosure.aggregate(ScientificGenerationOptions.defaultOptions(), special, ordinary);
        check(report.status() == NaturalEventClosure.Status.COMPLETE, "all enabled module histories are evidenced");
        check(report.ratio().selected() == 2 && report.ratio().special() == 1 && report.ratio().ordinary() == 1,
                "ratio counts selected final observations only");
        check(report.ratio().status() == NaturalEventClosure.RatioStatus.CLOSEST_KNOWN,
                "3:2 is reported as a soft closest-known result");
        check(report.ratio().deviationNumerator() == 1, "ratio deviation is derived, not quota-shaped");
        for (Module module : Module.values())
            check(report.modules().get(module).status() == NaturalEventClosure.ModuleStatus.EVIDENCED,
                    "history evidence is present for " + module);
    }

    private static void unknownRoleNeverBecomesOrdinary() {
        var unknown = observation("r/1", "p2", "c-unknown", SpatialMetrePlanCompiler.FinalRole.UNKNOWN, true,
                completeLineage());
        var report = NaturalEventClosure.aggregate(ScientificGenerationOptions.defaultOptions(), unknown);
        check(report.status() == NaturalEventClosure.Status.UNKNOWN, "unknown final morphology blocks closure");
        check(report.ratio().unknown() == 1 && report.ratio().known() == 0,
                "unknown is excluded from the known denominator");
        check(report.ratio().status() == NaturalEventClosure.RatioStatus.UNKNOWN,
                "3:2 is unknown while a selected role is unknown");
        check(report.unknownReasons().stream().anyMatch(s -> s.contains("c-unknown") && s.contains("UNKNOWN")),
                "unknown candidate identity remains in the evidence report");
    }

    private static void missingHistoryAndDisabledModulesRemainVisible() {
        var options = ScientificGenerationOptions.natural(
                java.util.Map.of("geolab:regional", ScientificGenerationOptions.ModuleSelection.defaults()),
                "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef");
        var report = NaturalEventClosure.aggregate(options,
                observation("r/2", "p3", "c-regional", SpatialMetrePlanCompiler.FinalRole.ORDINARY, true,
                        minimalLineage()));
        check(report.status() == NaturalEventClosure.Status.UNKNOWN, "selected module with absent history is unknown");
        check(report.modules().get(Module.REGIONAL).status() == NaturalEventClosure.ModuleStatus.UNKNOWN,
                "missing regional history is explicit");
        check(report.modules().get(Module.MOUNTAIN).status() == NaturalEventClosure.ModuleStatus.DISABLED,
                "disabled module is distinguished from missing evidence");
        check(report.unknownReasons().stream().anyMatch(s -> s.startsWith("REGIONAL:")),
                "missing stage reason names the enabled module");
    }

    private static void duplicateIdentityIsInvalid() {
        var lineage = completeLineage();
        var a = observation("same", "p", "candidate", SpatialMetrePlanCompiler.FinalRole.ORDINARY, false, lineage);
        var b = observation("same", "other-plan", "candidate", SpatialMetrePlanCompiler.FinalRole.SPECIAL, false, lineage);
        var report = NaturalEventClosure.aggregate(ScientificGenerationOptions.defaultOptions(), a, b);
        check(report.status() == NaturalEventClosure.Status.INVALID, "duplicate physical candidate identity is invalid");
        check(report.unknownReasons().getFirst().contains("Duplicate observed candidate identity"),
                "duplicate reason remains inspectable");
    }

    private static NaturalEventClosure.Observation observation(String scope, String plan, String id,
            SpatialMetrePlanCompiler.FinalRole role, boolean selected, MetreGenerationEvents.Lineage lineage) {
        var classification = new SpatialMetrePlanCompiler.FinalClassification(role, "test:observed-family",
                "observed-final-geometry/" + id, "test-final-column-survey");
        return new NaturalEventClosure.Observation(scope, plan, id, classification, lineage, selected);
    }

    private static MetreGenerationEvents.Lineage minimalLineage() {
        return environment().lineage();
    }

    private static MetreGenerationEvents.Lineage completeLineage() {
        var lineage = environment().lineage();
        var stages = List.of(
                MetreGenerationEvents.Stage.REGIONAL_ORGANISATION,
                MetreGenerationEvents.Stage.CATCHMENT,
                MetreGenerationEvents.Stage.VALLEY,
                MetreGenerationEvents.Stage.CROWN,
                MetreGenerationEvents.Stage.RIDGE,
                MetreGenerationEvents.Stage.FINAL_DRY,
                MetreGenerationEvents.Stage.ANCIENT_ICE_EXECUTION,
                MetreGenerationEvents.Stage.GLACIAL_EROSION,
                MetreGenerationEvents.Stage.FLUVIAL_DRIVER,
                MetreGenerationEvents.Stage.FLUVIAL_DRY,
                MetreGenerationEvents.Stage.BASIN_DRY,
                MetreGenerationEvents.Stage.BASIN_WATER_DIAGNOSTIC,
                MetreGenerationEvents.Stage.DETACHMENT,
                MetreGenerationEvents.Stage.TRANSPORT,
                MetreGenerationEvents.Stage.GLACIAL_TRANSPORT,
                MetreGenerationEvents.Stage.PERMAFROST_CREEP_HISTORY,
                MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT,
                MetreGenerationEvents.Stage.WATER,
                MetreGenerationEvents.Stage.SURFACE_FLOW,
                MetreGenerationEvents.Stage.OBSERVATION,
                MetreGenerationEvents.Stage.LAKE_HISTORY);
        MetreGenerationEvents.Lineage materialEvidence = null;
        for (var stage : stages) {
            lineage = MetreGenerationEvents.append(lineage, stage, "observed/" + stage.name());
            if (stage == MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT) materialEvidence = lineage;
        }
        // Candidate construction joins the surveyed history with its settled-material input.
        return MetreGenerationEvents.append(lineage, MetreGenerationEvents.Stage.CANDIDATE,
                "observed/CANDIDATE", java.util.Objects.requireNonNull(materialEvidence));
    }

    private static MetreRegionalEnvironment environment() {
        var c = new MetreRegionalEnvironment.Control(1000, .5, .2, 0, .5, 0, .2,
                10, .0065, .001, .2, 0);
        return MetreRegionalEnvironment.freeze(7L, "event-closure-test", MetreRegionalEnvironment.Reference.scientific(),
                new MetreRegionalEnvironment.Grid(0, 0, 2, 2, 16), List.of(c, c, c, c), 64);
    }

    private static void check(boolean value, String detail) { checks++; if (!value) throw new AssertionError(detail); }
}
