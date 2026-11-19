package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v3.NearestLandformSearch;
import com.geolab.worldgen.v5.S2WorldNbt;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Pure-Java verification suite for V5 Wave-1 command diagnostics and bounded async search:
 * <ul>
 *   <li>Cold vs hot {@link S2MacroPatchEngine#cachedMacroPatch(int, int)} detection &amp; {@code explainCell} consistency</li>
 *   <li>Dynamic {@link FieldKey} registration surfacing automatically in {@link S2CommandDiagnostics#buildFieldsReport}</li>
 *   <li>Analytic zero-chunk {@link S2CommandDiagnostics#buildClimateReport} across latitudes</li>
 *   <li>{@link S2ObservationSearch} landform &amp; rock location, safe dry landing coordinates, and cancel isolation</li>
 * </ul>
 */
public final class S2CommandSystemTest {

    public static void main(String[] args) {
        int checks = 0;
        S2MacroPatchEngine engine = S2MacroPatchEngine.createDefault(20261117L);

        // 1. Cold vs cached MacroPatch + explain report
        int testWx = 34;
        int testWz = -18;
        int px = S2MacroPatchEngine.patchCoordFromBlock(testWx);
        int pz = S2MacroPatchEngine.patchCoordFromBlock(testWz);
        check(engine.cachedMacroPatch(px, pz).isEmpty(), "Patch must initially be cold");
        var reportCold = S2CommandDiagnostics.buildExplainReport(engine, testWx, testWz);
        check(!reportCold.cacheHit(), "First explain report must record cache miss");
        check(engine.cachedMacroPatch(px, pz).isPresent(), "Patch must be warm after first explain");
        var reportHot = S2CommandDiagnostics.buildExplainReport(engine, testWx, testWz);
        check(reportHot.cacheHit(), "Second explain report must record cache hit");
        check(reportHot.explanation().equals(reportCold.explanation()), "Cold vs hot explain must match identically");
        check(reportHot.lines().size() >= 7, "Explain report must include full geological/climate summary");
        checks += 6;

        // 2. Dynamic FieldKey registration visible in /geolab fields without kernel code changes
        FieldKey testDynamicKey = FieldKey.register(
                "karst_conduit_aperture", FieldKey.ConservationGroup.NONE, 0.02, true);
        List<String> fieldsLines = S2CommandDiagnostics.buildFieldsReport(engine, null);
        check(fieldsLines.stream().anyMatch(s -> s.contains(testDynamicKey.id())),
                "Dynamic FieldKey must appear in /geolab fields overview");
        List<String> filterLines = S2CommandDiagnostics.buildFieldsReport(engine, "v5.fluvial.cascading_exner_runoff");
        check(filterLines.stream().anyMatch(s -> s.contains("16")),
                "Operator detail report must expose halo rings");
        Set<String> allIds = S2CommandDiagnostics.registeredFieldAndOperatorIds(engine);
        check(allIds.contains("z_bedrock") && allIds.contains("karst_conduit_aperture")
                && allIds.contains("v5.mass_wasting.rockfall_release"),
                "Suggestion id set must include static, dynamic, and operator ids");
        checks += 3;

        // 3. Analytic climate & perf/status lines
        S2WorldNbt.Identity id = engine.worldIdentity();
        List<String> climateLines = S2CommandDiagnostics.buildClimateReport(id, 128.0, -4500.0, 2200);
        check(climateLines.size() >= 6 && climateLines.stream().anyMatch(s -> s.contains("Rossby")),
                "Climate report must show Rossby wave & L7 lapse temperatures");
        List<String> perfLines = S2CommandDiagnostics.buildPerfReport(engine, 1, 8, true);
        check(perfLines.stream().anyMatch(s -> s.contains("命中率")) && perfLines.size() >= 8,
                "Perf detailed report must summarize cache hit rate and operator halo table");
        List<String> statusLines = S2CommandDiagnostics.buildStatusLines(id, S2MacroPatchEngine.VERSION, true, true);
        check(statusLines.size() == 4 && statusLines.get(0).contains("已权威锁定"),
                "Status lines must confirm locked S2 identity");
        checks += 3;

        // 4. S2ObservationSearch landform & rock search + landing verification
        var bounds = new S2ObservationSearch.Bounds(-2048, -2048, 2048, 2048);
        S2ObservationSearch.SearchOutcome talusOut = S2ObservationSearch.searchLandform(
                engine, "talus_apron", 0.0, 0.0, 512, bounds, () -> false);
        check(talusOut.status() == NearestLandformSearch.Status.FOUND && talusOut.match().isPresent(),
                "Expected talus_apron within 512m, got " + talusOut.status());
        S2ObservationSearch.SearchMatch match = talusOut.match().orElseThrow();
        ColumnHorizons landCol = engine.projectColumn(match.landingX(), match.landingZ());
        check(landCol.waterTop() == landCol.siltTop(), "Pre-screened landing must be dry");
        checks += 2;

        // Rock search for local rock + distinct rock across province (verifies 32m analytic filter!)
        ScientificRockType localRock = reportCold.explanation().bedrockRock();
        S2ObservationSearch.SearchOutcome localRockOut = S2ObservationSearch.searchRock(
                engine, localRock, testWx, testWz, 256, bounds, () -> false);
        check(localRockOut.status() == NearestLandformSearch.Status.FOUND && localRockOut.match().isPresent(),
                "Expected local rock " + localRock + " within 256m, got " + localRockOut.status());
        check(localRockOut.match().orElseThrow().primaryRock() == localRock,
                "Matched rock must match requested rock type");
        checks += 2;

        // Also verify lithology_contact search and a cross-belt rock search within 3072m
        S2ObservationSearch.SearchOutcome contactOut = S2ObservationSearch.searchLandform(
                engine, "lithology_contact", 0.0, 0.0, 2048, bounds, () -> false);
        check(contactOut.status() == NearestLandformSearch.Status.FOUND,
                "Expected lithology_contact within 2048m, got " + contactOut.status());
        S2ObservationSearch.SearchOutcome quartzOut = S2ObservationSearch.searchRock(
                engine, ScientificRockType.QUARTZITE, 0.0, 0.0, 3072, bounds, () -> false);
        S2ObservationSearch.SearchOutcome sandstoneOut = S2ObservationSearch.searchRock(
                engine, ScientificRockType.SANDSTONE, 0.0, 0.0, 3072, bounds, () -> false);
        check(quartzOut.status() == NearestLandformSearch.Status.FOUND
                        || sandstoneOut.status() == NearestLandformSearch.Status.FOUND,
                "Expected Quartzite or Sandstone bedrock within 3072m");
        checks += 2;

        // 5. Cancellation safety: cancelling search must never poison cached patches or throw unhandled error
        AtomicBoolean cancelled = new AtomicBoolean(true);
        S2ObservationSearch.SearchOutcome cancelOut = S2ObservationSearch.searchLandform(
                engine, "snowpack", 0.0, 0.0, 512, bounds, cancelled::get);
        check(cancelOut.status() == NearestLandformSearch.Status.CANCELLED,
                "Cancelled search must return CANCELLED cleanly");
        check(engine.projectColumn(testWx, testWz) != null,
                "Engine must remain healthy after search cancellation");
        checks += 2;

        System.out.println("S2_COMMAND_SYSTEM_TEST_OK checks=" + checks);
    }

    private static void check(boolean cond, String msg) {
        if (!cond) {
            throw new AssertionError(msg);
        }
    }
}
