package com.geolab.worldgen.metre;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.v3.StaticBasinSolver;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.PriorityQueue;
import static com.geolab.worldgen.metre.MetreDebrisGeometry.Point;

/**
 * Deterministic adapter from a frozen V4 dry patch to the implemented lake
 * and fluvial batch compilers. Rainfall volume is frozen from the seed-bound
 * climate grid and a complete local topographic catchment before the basin
 * compiler is given its budget; it remains an explicit model proxy.
 */
public final class SeededV4WetAssembler {
    private static final int MAXIMUM_BODIES = 16;
    private static final int MAXIMUM_REACHES = 8;
    private static final int MAXIMUM_ROUTE_STEPS = 4096;
    private static final long MAXIMUM_VISITS = 20_000_000L;
    private static final double MODELED_STORM_SECONDS = 3600;
    private static final double RUNOFF_FRACTION = .7;
    private static final double MAXIMUM_ROUTED_LAKE_DISCHARGE = 12;
    private static final double BEDROCK_CONDUCTIVITY_METRES_PER_SECOND = 1e-10;
    private static final double EFFECTIVE_SEEPAGE_LENGTH_METRES = 20;
    private static final String CLIMATE_MODEL = "seeded-coordinate-steady-runoff-bedrock-v2";
    private static final int[][] D8 = {{-1,-1},{0,-1},{1,-1},{-1,0},{1,0},{-1,1},{0,1},{1,1}};
    private static final int[][] D4 = {{-1,0},{1,0},{0,-1},{0,1}};

    private SeededV4WetAssembler() {}

    private record FloodNode(int index, double level) {}
    record LakeWaterModel(StagedMetreHydrology.Parent parent, WaterBudgetEvidence evidence) {}
    private record FlowAttempt(Optional<MetreSurfaceFlowCompiler.Result> flow, String rejection) {}

    public record WaterBudgetEvidence(String modelId, String fingerprint, Point sink,
                                      int contributingCells, double contributingAreaSquareMetres,
                                      double modeledSeconds, double precipitationVolumeCubicMetres,
                                      double runoffVolumeCubicMetres, double escapeLevelY,
                                      double closedReliefMetres) {}

    public record Result(SpatialMetrePlanCompiler.Geometry selectedFinalGeometry,
                         List<MetreErosionInventory.Source> additionalSources,
                         Optional<MetreLakeBatchCompiler.Result> lakeBatchDiagnostic,
                         Optional<WaterBudgetEvidence> lakeWaterBudget,
                         Optional<MetreSurfaceFlowCompiler.Result> fluvialFlow,
                         Optional<MetreFluvialBatchCompiler.Result> fluvialBatchDiagnostic,
                         List<String> withheldReasons) {
        public Result {
            selectedFinalGeometry = java.util.Objects.requireNonNull(selectedFinalGeometry);
            additionalSources = List.copyOf(additionalSources);
            lakeBatchDiagnostic = java.util.Objects.requireNonNull(lakeBatchDiagnostic);
            lakeWaterBudget = java.util.Objects.requireNonNull(lakeWaterBudget);
            fluvialFlow = java.util.Objects.requireNonNull(fluvialFlow);
            fluvialBatchDiagnostic = java.util.Objects.requireNonNull(fluvialBatchDiagnostic);
            withheldReasons = List.copyOf(withheldReasons);
        }
    }

    public static Result assemble(MetreRegionalEnvironment common, StagedMetrePatch dry,
                                  ScientificGenerationOptions options, long seed,
                                  String slotId, String alternative) {
        java.util.Objects.requireNonNull(dry, "final dry patch");
        var columns = Math.toIntExact(Math.multiplyExact((long) dry.bounds().width(), dry.bounds().depth()));
        var materials = SpatialMetreMaterialLedger.forPatch(dry, List.of(
                new SpatialMetreMaterialLedger.Entry("minecraft:stone",
                        dry.lineage().orElseThrow().environment().fingerprint(), columns, columns)));
        var trace = dry.lineage().orElseThrow(() ->
                new IllegalArgumentException("Seeded wet assembly needs tracked dry geometry"));
        return assemble(common, dry, options, seed, slotId, alternative, materials, List.of(), trace);
    }

    public static Result assemble(MetreRegionalEnvironment common, StagedMetrePatch dry,
                                  ScientificGenerationOptions options, long seed,
                                  String slotId, String alternative,
                                  SpatialMetreMaterialLedger initialMaterials,
                                  List<MetreErosionInventory.Source> existingSources) {
        var trace = java.util.Objects.requireNonNull(dry, "final dry patch").lineage().orElseThrow(() ->
                new IllegalArgumentException("Seeded wet assembly needs tracked dry geometry"));
        return assemble(common, dry, options, seed, slotId, alternative,
                initialMaterials, existingSources, trace);
    }

    public static Result assemble(MetreRegionalEnvironment common, StagedMetrePatch dry,
                                  ScientificGenerationOptions options, long seed,
                                  String slotId, String alternative,
                                  SpatialMetreMaterialLedger initialMaterials,
                                  List<MetreErosionInventory.Source> existingSources,
                                  MetreGenerationEvents.Lineage solidEventTrace) {
        return assemble(common,dry,options,seed,slotId,alternative,initialMaterials,existingSources,solidEventTrace,false);
    }
    /** V3 steady local catchment: complete upstream support, positive rates;
     * the legacy one-hour volume threshold remains part of older recipes. */
    public static Result assembleClosedRegional(MetreRegionalEnvironment common,StagedMetrePatch dry,
            ScientificGenerationOptions options,long seed,String slotId,String alternative,
            SpatialMetreMaterialLedger materials,List<MetreErosionInventory.Source> sources,MetreGenerationEvents.Lineage trace) {
        return assemble(common,dry,options,seed,slotId,alternative,materials,sources,trace,true);
    }
    private static Result assemble(MetreRegionalEnvironment common,StagedMetrePatch dry,
            ScientificGenerationOptions options,long seed,String slotId,String alternative,
            SpatialMetreMaterialLedger initialMaterials,List<MetreErosionInventory.Source> existingSources,
            MetreGenerationEvents.Lineage solidEventTrace,boolean closedRegional) {
        java.util.Objects.requireNonNull(common, "common environment");
        java.util.Objects.requireNonNull(dry, "final dry patch");
        java.util.Objects.requireNonNull(options, "generation options");
        java.util.Objects.requireNonNull(initialMaterials, "final material ledger");
        java.util.Objects.requireNonNull(solidEventTrace, "complete solid event lineage");
        existingSources = List.copyOf(existingSources);
        MetreGenerationEvents.text(slotId);
        MetreGenerationEvents.text(alternative);
        if (options.revision() != 4 || common.seed() != seed
                || dry.lineage().isEmpty()
                || !dry.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint())
                || !solidEventTrace.environment().fingerprint().equals(common.fingerprint())
                || solidEventTrace.nodes().stream().noneMatch(node ->
                        node.id().equals(dry.lineage().orElseThrow().focus()))
                || !initialMaterials.binds(dry)) {
            throw new IllegalArgumentException("Seeded wet assembly needs the matching V4 common and dry witnesses");
        }
        requireSources(common, dry, existingSources);
        var bounds = dry.bounds();
        long cellCount = Math.multiplyExact((long) bounds.width(), bounds.depth());
        if (cellCount > com.geolab.worldgen.v3.StaticBasinSolver.MAX_NATIVE_CELLS
                || cellCount > Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Wet assembly exceeds the complete native metre work domain");
        }
        int columns = Math.toIntExact(cellCount);
        var reasons = new ArrayList<String>();
        var additionalSources = new ArrayList<MetreErosionInventory.Source>();
        Optional<MetreLakeBatchCompiler.Result> lakeDiagnostic = Optional.empty();
        Optional<WaterBudgetEvidence> lakeBudget = Optional.empty();
        Optional<StagedMetreHydrology> finalLakeWater = Optional.empty();
        Optional<MetreSurfaceFlowCompiler.Result> finalFlow = Optional.empty();
        Optional<MetreFluvialBatchCompiler.Result> fluvialDiagnostic = Optional.empty();
        SpatialMetrePlanCompiler.Geometry selectedGeometry = null;

        if (options.enabled(ScientificGenerationOptions.Module.LAKES)) {
            var modeled = selectClosedCatchment(common, dry, initialMaterials, seed,closedRegional);
            if (modeled.isEmpty()) {
                reasons.add("lake: no closed depression with a positive frozen climate runoff budget was found");
            } else {
                var model = modeled.orElseThrow();
                lakeBudget = Optional.of(model.evidence());
                try {
                    var stock = zeroStock(dry, columns, "seeded-v4-lake-zero-stock");
                    var batchParent = waterParent(common, dry, model.parent().id(), model.parent().seedX(),
                            model.parent().seedZ(), model.parent().budget(), bareMaterials(dry, columns));
                    var lakeRequest = new MetreLakeBatchCompiler.Request(List.of(), List.of(), List.of(),
                            List.of(batchParent), columns, MAXIMUM_BODIES, MAXIMUM_ROUTE_STEPS,
                            MAXIMUM_VISITS, 1, MAXIMUM_VISITS, MAXIMUM_VISITS);
                    var compiled = MetreLakeBatchCompiler.compile(dry, stock, lakeRequest);
                    lakeDiagnostic = Optional.of(compiled);
                    var materialWater = StagedMetreHydrology.compile(dry, initialMaterials, model.parent(), columns)
                            .withMaterialTrace(materialTrace(dry, initialMaterials, existingSources, solidEventTrace));
                    finalLakeWater = Optional.of(materialWater);
                    if (!hasWater(materialWater)) {
                        reasons.add("lake: surveyed depression and climate budget did not produce quantized wet columns; candidate withheld");
                    }
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    reasons.add("lake: basin proposal rejected; prior dry/material/source state preserved: " + failure.getMessage());
                }
            }
        }

        if (options.enabled(ScientificGenerationOptions.Module.FLUVIAL)) {
            try {
                if (finalLakeWater.isEmpty() || !hasWater(finalLakeWater.orElseThrow())
                        || finalLakeWater.orElseThrow().witness().surfaceOutflow() <= 0) {
                    reasons.add("fluvial: no quantized lake with accepted positive overflow is available for a channel supply");
                } else {
                    var standing = finalLakeWater.orElseThrow();
                    var attempt = lakeOverflowFlow(common, dry, initialMaterials, standing, columns);
                    if (attempt.flow().isEmpty()) {
                        reasons.add("fluvial: " + attempt.rejection());
                    } else {
                        var acceptedFlow = attempt.flow().orElseThrow();
                        if (!initialMaterials.deposits().isEmpty() || !existingSources.isEmpty()) {
                            finalFlow = Optional.of(acceptedFlow);
                            selectedGeometry = candidateGeometry(slotId, alternative + "/fluvial", dry,
                                    standing.withSurfaceFlow(acceptedFlow), initialMaterials, existingSources, solidEventTrace);
                            reasons.add("fluvial incision withheld to preserve existing material/source witnesses; accepted water-only final geometry retained");
                        } else {
                            var limits = new MetreSurfaceFlowCompiler.Limits(columns, MAXIMUM_REACHES,
                                    MAXIMUM_ROUTE_STEPS, MAXIMUM_VISITS);
                            var tools = measuredRelief(common, dry, columns);
                            var abrasive = tools.sources().stream().filter(source -> source.solidCubicMetres() > 0)
                                    .sorted(Comparator.comparingLong(MetreErosionInventory.Source::solidCubicMetres).reversed()
                                            .thenComparing(MetreErosionInventory.Source::id))
                                    .findFirst();
                            if (abrasive.isEmpty()) {
                                finalFlow = Optional.of(acceptedFlow);
                                selectedGeometry = candidateGeometry(slotId, alternative + "/fluvial", dry,
                                        standing.withSurfaceFlow(acceptedFlow), initialMaterials, existingSources, solidEventTrace);
                                reasons.add("fluvial: accepted water route retained, but no positive measured abrasive stock is available for channel incision");
                            } else {
                                var erosion = executeFluvialErosion(acceptedFlow, tools, abrasive.orElseThrow(), limits);
                                if (erosion.isEmpty() || sameHeights(dry, erosion.orElseThrow().dry())) {
                                    finalFlow = Optional.of(acceptedFlow);
                                    selectedGeometry = candidateGeometry(slotId, alternative + "/fluvial", dry,
                                            standing.withSurfaceFlow(acceptedFlow), initialMaterials, existingSources, solidEventTrace);
                                    reasons.add("fluvial: non-empty abrasion driver produced no resolved channel incision; accepted water route retained");
                                } else {
                                    var executed = erosion.orElseThrow();
                                    var postCut = executed.dry();
                                    var cutSource = executed.measuredSource("seeded-v4-fluvial-cut/" + executed.driverFingerprint(),
                                            postCut.bounds(), columns);
                                    var materialSources = new ArrayList<>(existingSources);
                                    if (cutSource.solidCubicMetres() > 0) materialSources.add(cutSource);
                                    var postCutMaterials = SpatialMetreMaterialLedger.forPatch(postCut,initialMaterials.entries());
                                    var originalParent = standing.parents().get(0);
                                    var postCutParent = waterParent(common, postCut, originalParent.id(),
                                            originalParent.seedX(), originalParent.seedZ(), originalParent.budget(), postCutMaterials);
                                    var postCutWater = StagedMetreHydrology.compile(postCut, postCutMaterials,
                                                    postCutParent, columns)
                                            .withMaterialTrace(materialTrace(postCut, postCutMaterials,
                                                    materialSources, solidEventTrace));
                                    if (!hasWater(postCutWater) || postCutWater.witness().surfaceOutflow() <= 0) {
                                        reasons.add("fluvial: incision changed the lake outlet so no positive final overflow remains; prior dry/water/material/source state preserved");
                                    } else {
                                        var postCutAttempt = lakeOverflowFlow(common, postCut, postCutMaterials,
                                                postCutWater, columns);
                                        if (postCutAttempt.flow().isEmpty()) {
                                            reasons.add("fluvial: post-incision lake outlet route rejected; prior dry/water/material/source state preserved: "
                                                    + postCutAttempt.rejection());
                                        } else {
                                            finalFlow = postCutAttempt.flow();
                                            selectedGeometry = candidateGeometry(slotId, alternative + "/fluvial",
                                                    postCut, postCutWater.withSurfaceFlow(finalFlow.orElseThrow()),
                                                    postCutMaterials, materialSources, solidEventTrace);
                                            if (cutSource.solidCubicMetres() > 0) additionalSources.add(cutSource);
                                            try {
                                                var batch = finishBatchDiagnostic(common, dry, postCutMaterials,
                                                        materialSources, solidEventTrace, executed, postCutParent,
                                                        finalFlow.orElseThrow().reaches().get(0).supply(), columns);
                                                fluvialDiagnostic = Optional.of(batch);
                                                selectedGeometry = batch.candidate(slotId, alternative + "/fluvial");
                                            } catch (IllegalArgumentException | IllegalStateException failure) {
                                                reasons.add("fluvial final batch integration rejected; actual post-incision water geometry retained: "
                                                        + failure.getMessage());
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (IllegalArgumentException | IllegalStateException failure) {
                reasons.add("fluvial: compiler rejected the modeled outlet route: " + failure.getMessage());
            }
        }
        if (selectedGeometry == null) {
            if (finalLakeWater.isPresent() && hasWater(finalLakeWater.orElseThrow())) {
                selectedGeometry = candidateGeometry(slotId, alternative + "/lake",
                        dry, finalLakeWater.orElseThrow(), initialMaterials, existingSources, solidEventTrace);
            } else {
                selectedGeometry = candidateGeometry(slotId, alternative + "/dry",
                        dry, null, initialMaterials, existingSources, solidEventTrace);
            }
        }
        return new Result(selectedGeometry, additionalSources, lakeDiagnostic, lakeBudget,
                finalFlow, fluvialDiagnostic, reasons);
    }

    private static MetreErosionInventory measuredRelief(MetreRegionalEnvironment common,
                                                         StagedMetrePatch dry, int columns) {
        var host = common.hostPatch(dry.bounds(), columns);
        var bounds = dry.bounds();
        for (int z = bounds.minZ(); z < bounds.minZ() + bounds.depth(); z++) {
            for (int x = bounds.minX(); x < bounds.minX() + bounds.width(); x++) {
                if (Double.compare(host.stagedHeight(x, z), dry.stagedHostHeight(x, z)) != 0
                        || dry.stagedHeight(x, z) > host.stagedHeight(x, z)) {
                    throw new IllegalArgumentException("Dry patch is not subtractive relief on the shared regional host");
                }
            }
        }
        var raw = StagedMetrePatch.sampleFinalDry((x, z) ->
                        new StagedMetrePatch.DryColumn(host.stagedHeight(x, z), dry.stagedHeight(x, z)),
                MetreGenerationEvents.digest("seeded-v4-measured-relief", Long.toString(common.seed()),
                        dry.witness().patchFingerprint()), bounds, columns);
        var source = new MetreErosionInventory.Source("seeded-v4-measured-relief",
                MetreGenerationEvents.incrementalSource(host, raw));
        return new MetreErosionInventory(List.of(source));
    }

    private static Optional<MetreFluvialErosion.Result> executeFluvialErosion(
            MetreSurfaceFlowCompiler.Result flow, MetreErosionInventory tools,
            MetreErosionInventory.Source abrasive, MetreSurfaceFlowCompiler.Limits limits) {
        double stock = abrasive.solidCubicMetres();
        if (stock <= 0 || flow.reaches().isEmpty()) return Optional.empty();
        var reach = flow.reaches().get(0);
        MetreFluvialErosion.Result unchanged = null;
        for (double seconds : new double[]{3600, 900, 225, 56.25, 14.0625, 3.515625, 1}) {
            double flux = Math.min(.25, stock / seconds);
            if (!(flux > 0) || flux * seconds > stock + 1e-9) continue;
            var driver = new MetreFluvialErosion.Abrasion(reach.supply().id(), abrasive.id(),
                    flux, flux * 2, seconds, 10_000, .05, 0, 4);
            try {
                var result = MetreFluvialErosion.compile(flow, tools, List.of(driver), List.of(), limits);
                if (!sameHeights(result.before(), result.dry())) return Optional.of(result);
                if (unchanged == null) unchanged = result;
            } catch (IllegalArgumentException | IllegalStateException rejected) {
                // Reduce modeled duration on bounded-search or incision-limit rejection.
            }
        }
        return Optional.ofNullable(unchanged);
    }

    private static SpatialMetrePlanCompiler.Geometry candidateGeometry(
            String slotId, String alternativeId, StagedMetrePatch dry,
            StagedMetreHydrology water, SpatialMetreMaterialLedger materials,
            List<MetreErosionInventory.Source> sources,
            MetreGenerationEvents.Lineage solidEventTrace) {
        var trace = materialTrace(dry, materials, sources, solidEventTrace);
        var lineage = MetreGenerationEvents.candidate(dry, materials, water,
                slotId + "/" + alternativeId, trace);
        return new SpatialMetrePlanCompiler.Geometry(slotId, alternativeId, dry, water, materials, lineage);
    }

    private static void requireSources(MetreRegionalEnvironment common, StagedMetrePatch dry,
                                       List<MetreErosionInventory.Source> sources) {
        if (!sources.isEmpty()) new MetreErosionInventory(sources);
        for (var source : sources) {
            var patch = source.patch();
            if (patch.lineage().isEmpty()
                    || !patch.lineage().orElseThrow().environment().fingerprint().equals(common.fingerprint())
                    || !MetrePeakCrown.contains(dry.bounds(), patch.bounds())) {
                throw new IllegalArgumentException("Existing erosion source is outside the selected V4 dry/material domain");
            }
        }
    }

    private static MetreGenerationEvents.Lineage materialTrace(StagedMetrePatch dry,
                                                                SpatialMetreMaterialLedger materials,
                                                                List<MetreErosionInventory.Source> sources,
                                                                MetreGenerationEvents.Lineage solidEventTrace) {
        var siblings = sources.stream().map(source -> source.patch().lineage().orElseThrow())
                .toList();
        var dryTrace = dry.lineage().orElseThrow();
        if (!solidEventTrace.environment().fingerprint().equals(dryTrace.environment().fingerprint())) {
            throw new IllegalArgumentException("Complete solid lineage belongs to another environment");
        }
        var parents = new ArrayList<MetreGenerationEvents.Lineage>();
        parents.add(dryTrace);
        parents.addAll(siblings);
        return MetreGenerationEvents.append(solidEventTrace,
                MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT, materials.fingerprint(),
                parents.toArray(MetreGenerationEvents.Lineage[]::new));
    }

    private static boolean hasWater(StagedMetreHydrology water) {
        return water.witness().quantizedWaterBlocks() > 0;
    }

    private static MetreFluvialBatchCompiler.Result finishBatchDiagnostic(
            MetreRegionalEnvironment common, StagedMetrePatch originalDry,
            SpatialMetreMaterialLedger originalMaterials,
            List<MetreErosionInventory.Source> existingSources,
            MetreGenerationEvents.Lineage solidEventTrace,
            MetreFluvialErosion.Result executedErosion,
            StagedMetreHydrology.Parent originalWaterParent,
            MetreSurfaceFlowCompiler.Supply outletSupply, int columns) {
        if (!executedErosion.before().witness().patchFingerprint().equals(originalDry.witness().patchFingerprint())
                || !originalMaterials.deposits().isEmpty()) {
            throw new IllegalStateException("Fluvial batch needs the exact pre-cut bed and a no-deposit material ledger");
        }
        var diagnosticDry = executedErosion.dry();
        var zero = zeroStock(diagnosticDry, columns, "seeded-v4-fluvial-batch-zero-stock");
        var compiledFloor = MetreLakeFloorCompiler.compile(diagnosticDry, zero, List.of(), List.of(),
                columns, MAXIMUM_BODIES, MAXIMUM_ROUTE_STEPS, MAXIMUM_VISITS, MAXIMUM_VISITS);
        var rebound = SpatialMetreMaterialLedger.forPatch(diagnosticDry,originalMaterials.entries());
        var trace = materialTrace(diagnosticDry, rebound, existingSources, solidEventTrace);
        var floor = new MetreLakeFloorCompiler.Result(diagnosticDry, rebound, compiledFloor.inventory(),
                compiledFloor.settlements(), compiledFloor.exports(), compiledFloor.balances(), trace,
                compiledFloor.protectedChannelColumns());
        var parent = waterParent(common, diagnosticDry, originalWaterParent.id(),
                originalWaterParent.seedX(), originalWaterParent.seedZ(), originalWaterParent.budget(), rebound);
        return MetreFluvialBatchCompiler.finish(executedErosion, floor, List.of(parent), List.of(outletSupply),
                new MetreSurfaceFlowCompiler.Parameters(.04, 0, 8, .2, 1, 6),
                new MetreSurfaceFlowCompiler.Limits(columns, MAXIMUM_REACHES,
                        MAXIMUM_ROUTE_STEPS, MAXIMUM_VISITS), .5, 1, MAXIMUM_VISITS);
    }

    private static boolean sameHeights(StagedMetrePatch a, StagedMetrePatch b) {
        if (!a.bounds().equals(b.bounds())) return false;
        var bounds = a.bounds();
        for (int z = bounds.minZ(); z < bounds.minZ() + bounds.depth(); z++) {
            for (int x = bounds.minX(); x < bounds.minX() + bounds.width(); x++) {
                if (Double.compare(a.stagedHeight(x, z), b.stagedHeight(x, z)) != 0) return false;
            }
        }
        return true;
    }

    private static MetreErosionInventory zeroStock(StagedMetrePatch dry, int columns, String id) {
        var bounds = dry.bounds();
        var raw = StagedMetrePatch.sampleFinalDry((x, z) ->
                        new StagedMetrePatch.DryColumn(dry.stagedHeight(x, z), dry.stagedHeight(x, z)),
                MetreGenerationEvents.digest(id, dry.witness().patchFingerprint()), bounds, columns);
        return new MetreErosionInventory(List.of(new MetreErosionInventory.Source(id,
                MetreGenerationEvents.incrementalSource(dry, raw))));
    }

    private static SpatialMetreMaterialLedger bareMaterials(StagedMetrePatch dry, int columns) {
        var environment = dry.lineage().orElseThrow().environment().fingerprint();
        return SpatialMetreMaterialLedger.forPatch(dry, List.of(
                new SpatialMetreMaterialLedger.Entry("minecraft:stone", environment, columns, columns)));
    }

    private static StagedMetreHydrology.Parent waterParent(MetreRegionalEnvironment common,
                                                            StagedMetrePatch dry, String id,
                                                            int seedX, int seedZ,
                                                            StaticBasinSolver.WaterBudget budget,
                                                            SpatialMetreMaterialLedger materials) {
        var bounds = dry.bounds();
        var outlets = new ArrayList<StagedMetreHydrology.Outlet>(2 * bounds.width() + 2 * bounds.depth());
        for (int x = bounds.minX(); x < bounds.minX() + bounds.width(); x++) {
            addOutlet(outlets, dry, materials, x, bounds.minZ());
            addOutlet(outlets, dry, materials, x, bounds.minZ() + bounds.depth() - 1);
        }
        for (int z = bounds.minZ() + 1; z < bounds.minZ() + bounds.depth() - 1; z++) {
            addOutlet(outlets, dry, materials, bounds.minX(), z);
            addOutlet(outlets, dry, materials, bounds.minX() + bounds.width() - 1, z);
        }
        return new StagedMetreHydrology.Parent(id, common.fingerprint(), dry.witness().patchFingerprint(),
                seedX, seedZ, outlets, budget);
    }

    private static void addOutlet(List<StagedMetreHydrology.Outlet> outlets,
                                  StagedMetrePatch dry, SpatialMetreMaterialLedger materials,
                                  int x, int z) {
        outlets.add(new StagedMetreHydrology.Outlet("boundary/" + x + "/" + z,
                x, z, materials.finalSurfaceY(dry, x, z)));
    }

    private static Optional<LakeWaterModel> selectClosedCatchment(MetreRegionalEnvironment common,
                                                                   StagedMetrePatch dry,
                                                                   SpatialMetreMaterialLedger materials,
                                                                   long seed,boolean closedRegional) {
        return com.geolab.worldgen.performance.RegionalPlanningTrace.call("lake-catchment-survey",
                () -> selectClosedCatchmentUntraced(common,dry,materials,seed,closedRegional));
    }
    private static Optional<LakeWaterModel> selectClosedCatchmentUntraced(MetreRegionalEnvironment common,
            StagedMetrePatch dry,SpatialMetreMaterialLedger materials,long seed,boolean closedRegional) {
        return selectClosedCatchmentUntraced(common,dry,materials,seed,closedRegional,
                lakeTopologyPrefilterEnabled());
    }
    public static boolean lakeTopologyPrefilterEnabled() {
        return Boolean.parseBoolean(System.getProperty("geolab.lakeTopologyPrefilter","false"));
    }
    public static boolean compiledCatchmentTopologyEnabled() {
        return Boolean.parseBoolean(System.getProperty("geolab.compiledCatchmentTopology", "true"));
    }
    static Optional<LakeWaterModel> selectClosedCatchmentUntraced(MetreRegionalEnvironment common,
            StagedMetrePatch dry,SpatialMetreMaterialLedger materials,long seed,boolean closedRegional,
            boolean topologyPrefilter) {
        return compiledCatchmentTopologyEnabled()
                ? selectCompiledCatchment(common,dry,materials,seed,closedRegional,topologyPrefilter)
                : selectLegacyCatchment(common,dry,materials,seed,closedRegional,topologyPrefilter);
    }
    static Optional<LakeWaterModel> selectCompiledCatchment(MetreRegionalEnvironment common,
            StagedMetrePatch dry,SpatialMetreMaterialLedger materials,long seed,boolean closedRegional,
            boolean topologyPrefilter) {
        common.requireSupport(dry.bounds());
        boolean deferred=topologyPrefilter&&common.supportsExposedPermeabilityMemo()
                &&dry.lineage().orElseThrow().environment()==common&&materials.geology().isPresent()
                &&materials.deposits().stream().allMatch(deposit->!deposit.sedimentEvidence().isEmpty());
        var b=dry.bounds();
        var geometry=com.geolab.worldgen.performance.RegionalPlanningTrace.call("catchment-compiled-topology",
                ()->MetreCatchmentTopology.survey(b,seed,(x,z)->materials.finalSurfaceY(dry,x,z),
                        com.geolab.worldgen.v3.StaticBasinSolver.MAX_NATIVE_CELLS));
        if(deferred&&!geometry.hasPotentialSink(1.5))return Optional.empty();
        var topology=com.geolab.worldgen.performance.RegionalPlanningTrace.call("catchment-compiled-order",geometry::compileRoutingOrder);
        var support=deferred?topology.forcingSupport(1.5,3,closedRegional):null;
        if(support!=null&&support.candidateSinks()==0)return Optional.empty();
        var forcing=com.geolab.worldgen.performance.RegionalPlanningTrace.call("catchment-compiled-forcing",()->
                topology.accumulate((x,z)->common.sample(x,z).precipitationMetresPerSecond()*MODELED_STORM_SECONDS,
                        (x,z)-> {
                            if(materials.geology().isPresent())return com.geolab.worldgen.geology.MaterialRunoff.discharge(dry,materials,x,z)*MODELED_STORM_SECONDS;
                            var climate=common.sample(x,z);
                            return climate.precipitationMetresPerSecond()*MODELED_STORM_SECONDS*RUNOFF_FRACTION*(1-.5*climate.permeability());
                        },support));
        int chosen=-1;double bestScore=Double.NEGATIVE_INFINITY;
        for(int z=1;z<b.depth()-1;z++)for(int x=1;x<b.width()-1;x++) {
            int i=z*b.width()+x;double relief=topology.escape(i)-topology.bed(i);
            if(topology.receiver(i)>=0||relief<1.5||forcing.contributors(i)<3
                    ||forcing.runoff(i)<=(closedRegional?0:1)||closedRegional&&forcing.touchesBoundary(i))continue;
            double score=forcing.runoff(i)*Math.min(relief,64);
            if(score>bestScore||score==bestScore&&(chosen<0||Long.compareUnsigned(topology.tie(i),topology.tie(chosen))<0)) {
                chosen=i;bestScore=score;
            }
        }
        if(chosen<0)return Optional.empty();
        return Optional.of(lakeModel(common,dry,materials,seed,closedRegional,
                new Point(b.minX()+chosen%b.width(),b.minZ()+chosen/b.width()),forcing.contributors(chosen),
                forcing.precipitation(chosen),forcing.runoff(chosen),topology.escape(chosen),topology.bed(chosen)));
    }
    static Optional<LakeWaterModel> selectLegacyCatchment(MetreRegionalEnvironment common,
            StagedMetrePatch dry,SpatialMetreMaterialLedger materials,long seed,boolean closedRegional,
            boolean topologyPrefilter) {
        common.requireSupport(dry.bounds());
        boolean deferred=topologyPrefilter&&common.supportsExposedPermeabilityMemo()
                &&dry.lineage().orElseThrow().environment()==common&&materials.geology().isPresent()
                &&materials.deposits().stream().allMatch(deposit->!deposit.sedimentEvidence().isEmpty());
        var b = dry.bounds();
        int n = Math.multiplyExact(b.width(), b.depth());
        double[] bed = new double[n], spill = new double[n], precipitation = new double[n], runoff = new double[n];
        long[] ties = new long[n];
        int[] receiver = new int[n], contributingCells = new int[n];
        boolean[] edgeContributor = new boolean[n];
        Arrays.fill(spill, Double.POSITIVE_INFINITY);
        Arrays.fill(receiver, -1);
        var queue = new PriorityQueue<FloodNode>(Comparator.comparingDouble(FloodNode::level)
                .thenComparingInt(FloodNode::index));
        try(var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.begin(deferred
                ?"catchment-final-bed-grid":"catchment-material-climate-grid")) {
        for (int z = 0; z < b.depth(); z++) for (int x = 0; x < b.width(); x++) {
            int i = z * b.width() + x, ax = b.minX() + x, az = b.minZ() + z;
            bed[i] = materials.finalSurfaceY(dry, ax, az);
            ties[i] = coordinateTie(seed, ax, az);
            if(!deferred) {
                var climate = common.sample(ax, az);
                precipitation[i] = climate.precipitationMetresPerSecond() * MODELED_STORM_SECONDS;
                runoff[i] = materials.geology().isEmpty()?precipitation[i] * RUNOFF_FRACTION * (1 - .5 * climate.permeability()):
                        com.geolab.worldgen.geology.MaterialRunoff.discharge(dry,materials,ax,az)*MODELED_STORM_SECONDS;
            }
            contributingCells[i] = 1;
            if (x == 0 || z == 0 || x == b.width() - 1 || z == b.depth() - 1) {
                edgeContributor[i] = true;
                spill[i] = bed[i];
                queue.add(new FloodNode(i, spill[i]));
            }
        }
        }
        boolean[] settled = new boolean[n];
        int floodVisits=0;
        try(var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.begin("catchment-priority-flood")) {
        while (!queue.isEmpty()) {
            if((floodVisits++&1023)==0)com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
            var node = queue.remove();
            int i = node.index();
            if (settled[i] || Double.compare(node.level(), spill[i]) != 0) continue;
            settled[i] = true;
            int x = i % b.width(), z = i / b.width();
            for (int[] d : D4) {
                int nx = x + d[0], nz = z + d[1];
                if (nx < 0 || nz < 0 || nx >= b.width() || nz >= b.depth()) continue;
                int j = nz * b.width() + nx;
                double candidate = Math.max(spill[i], bed[j]);
                if (candidate < spill[j]) {
                    spill[j] = candidate;
                    queue.add(new FloodNode(j, candidate));
                }
            }
        }
        }
        try(var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.begin("catchment-receivers")) {
        for (int z = 0; z < b.depth(); z++) for (int x = 0; x < b.width(); x++) {
            int i = z * b.width() + x;
            for (int[] d : D8) {
                int nx = x + d[0], nz = z + d[1];
                if (nx < 0 || nz < 0 || nx >= b.width() || nz >= b.depth()) continue;
                int j = nz * b.width() + nx;
                if (lower(bed, ties, j, i) && (receiver[i] < 0 || lower(bed, ties, j, receiver[i]))) receiver[i] = j;
            }
        }
        }
        if(deferred) {
            // Necessary geometry predicate only; surviving candidates still execute
            // the complete original forcing, accumulation and admission path.
            boolean possible=false;
            for(int z=1;z<b.depth()-1&&!possible;z++)for(int x=1;x<b.width()-1;x++) {
                int i=z*b.width()+x;
                if(receiver[i]<0&&!(spill[i]-bed[i]<1.5)){possible=true;break;}
            }
            if(!possible) {
                com.geolab.worldgen.performance.PlanningCancellation.checkpoint();
                return Optional.empty();
            }
            try(var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.begin("catchment-material-climate-grid")) {
                for(int z=0;z<b.depth();z++)for(int x=0;x<b.width();x++) {
                    int i=z*b.width()+x,ax=b.minX()+x,az=b.minZ()+z;
                    var climate=common.sample(ax,az);
                    precipitation[i]=climate.precipitationMetresPerSecond()*MODELED_STORM_SECONDS;
                    runoff[i]=com.geolab.worldgen.geology.MaterialRunoff.discharge(dry,materials,ax,az)*MODELED_STORM_SECONDS;
                }
            }
        }
        Integer[] order = new Integer[n];
        Arrays.setAll(order, i -> i);
        try(var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.begin("catchment-sort")) {
        Arrays.sort(order, (a, c) -> compareDescending(bed, ties, a, c));
        }
        try(var trace=com.geolab.worldgen.performance.RegionalPlanningTrace.begin("catchment-accumulation")) {
        for (int i : order) {
            int downstream = receiver[i];
            if (downstream >= 0) {
                runoff[downstream] += runoff[i];
                precipitation[downstream] += precipitation[i];
                contributingCells[downstream] = Math.addExact(contributingCells[downstream], contributingCells[i]);
                edgeContributor[downstream] |= edgeContributor[i];
            }
        }
        }
        int chosen = -1;
        double bestScore = Double.NEGATIVE_INFINITY;
        for (int z = 1; z < b.depth() - 1; z++) for (int x = 1; x < b.width() - 1; x++) {
            int i = z * b.width() + x;
            double closedRelief = spill[i] - bed[i];
            if (receiver[i] >= 0 || closedRelief < 1.5 || contributingCells[i] < 3
                    || runoff[i] <= (closedRegional?0:1) || closedRegional&&edgeContributor[i]) continue;
            double score = runoff[i] * Math.min(closedRelief, 64);
            if (score > bestScore || score == bestScore && (chosen < 0
                    || Long.compareUnsigned(ties[i], ties[chosen]) < 0)) {
                chosen = i;
                bestScore = score;
            }
        }
        if (chosen < 0) return Optional.empty();
        int sx = b.minX() + chosen % b.width(), sz = b.minZ() + chosen / b.width();
        Point sink = new Point(sx, sz);
        return Optional.of(lakeModel(common,dry,materials,seed,closedRegional,sink,contributingCells[chosen],
                precipitation[chosen],runoff[chosen],spill[chosen],bed[chosen]));
    }

    private static LakeWaterModel lakeModel(MetreRegionalEnvironment common,StagedMetrePatch dry,
            SpatialMetreMaterialLedger materials,long seed,boolean closedRegional,Point sink,
            int contributingCells,double precipitation,double runoff,double spill,double bed) {
        var b=dry.bounds();int sx=sink.x(),sz=sink.z();
        String fingerprint = MetreGenerationEvents.digest(CLIMATE_MODEL, Long.toString(seed),
                common.fingerprint(), dry.witness().patchFingerprint(), b.toString(), sink.toString(),
                Integer.toString(contributingCells), Double.toHexString(precipitation),
                Double.toHexString(runoff), Double.toHexString(MODELED_STORM_SECONDS),
                Double.toHexString(RUNOFF_FRACTION), Double.toHexString(spill),
                Double.toHexString(BEDROCK_CONDUCTIVITY_METRES_PER_SECOND),
                Double.toHexString(EFFECTIVE_SEEPAGE_LENGTH_METRES));
        if(closedRegional) fingerprint=MetreGenerationEvents.digest(fingerprint,"complete-local-steady-rate-v3");
        String modelId = CLIMATE_MODEL + "/" + fingerprint;
        // The solver balances rates, not accumulated storm volumes. Permeability
        // is a dimensionless field factor in this declared bedrock model.
        double leak = BEDROCK_CONDUCTIVITY_METRES_PER_SECOND
                * (.5 + common.sample(sx, sz).permeability()) * contributingCells
                / EFFECTIVE_SEEPAGE_LENGTH_METRES;
        // V3 first solves topology only. Actual local receiving head, wet
        // floor area/path length and dam permeability are settled afterwards.
        // This diagnostic is never sufficient to publish a V3 lake.
        if(closedRegional)leak=0;
        var budget = new StaticBasinSolver.WaterBudget(runoff / MODELED_STORM_SECONDS,
                leak, common.reference().seaLevelY());
        var parent = waterParent(common, dry, "seeded-v4-lake/" + fingerprint, sx, sz, budget, materials);
        var evidence = new WaterBudgetEvidence(modelId, fingerprint, sink, contributingCells,
                contributingCells, MODELED_STORM_SECONDS, precipitation, runoff, spill, spill - bed);
        return new LakeWaterModel(parent, evidence);
    }

    private static boolean lower(double[] bed, long[] ties, int a, int b) {
        int heightOrder = Double.compare(bed[a], bed[b]);
        return heightOrder < 0 || heightOrder == 0 && Long.compareUnsigned(ties[a], ties[b]) < 0;
    }

    private static int compareDescending(double[] bed, long[] ties, int a, int b) {
        int heightOrder = Double.compare(bed[b], bed[a]);
        return heightOrder != 0 ? heightOrder : Long.compareUnsigned(ties[b], ties[a]);
    }

    private static FlowAttempt lakeOverflowFlow(MetreRegionalEnvironment common,
                                                 StagedMetrePatch dry,
                                                 SpatialMetreMaterialLedger materials,
                                                 StagedMetreHydrology water, int columns) {
        double available = water.witness().surfaceOutflow();
        var limits = new MetreSurfaceFlowCompiler.Limits(columns, MAXIMUM_REACHES,
                MAXIMUM_ROUTE_STEPS, MAXIMUM_VISITS);
        var ports = MetreSurfaceFlowCompiler.observePorts(water, 0, limits).stream()
                .filter(MetreSurfaceFlowCompiler.Port::active)
                .filter(port -> downhillToBoundary(dry, materials, port.point(), water, port.basinId()))
                .sorted(Comparator.comparingLong(port -> coordinateTie(common.seed(), port.point().x(), port.point().z())))
                .toList();
        if (ports.isEmpty()) return new FlowAttempt(Optional.empty(),
                "no active accepted-lake sill has a complete downhill route to the frozen support boundary");
        String id = "seeded-v4-lake-overflow/" + water.witness().fingerprint();
        var failures = new ArrayList<String>();
        for (var port : ports) {
            for (double requested : new double[]{MAXIMUM_ROUTED_LAKE_DISCHARGE, 6, 3, 1}) {
                double discharge = Math.min(available, requested);
                var supply = new MetreSurfaceFlowCompiler.Supply(id,
                        MetreSurfaceFlowCompiler.Origin.LAKE_OUTLET, port.point(), port.basinId(), discharge,
                        "accepted-lake-overflow/" + water.witness().fingerprint() + "/routed=" + Double.toHexString(discharge),
                        common.fingerprint());
                try {
                    var flow = MetreSurfaceFlowCompiler.compile(dry, materials, water,
                            List.of(supply), new MetreSurfaceFlowCompiler.Parameters(.04, 0, 8, .2, 1, 6), limits);
                    if (flow.reaches().stream().anyMatch(reach -> reach.input() > 0
                            && reach.samples().stream().anyMatch(sample -> flow.firstAir(sample.point().x(), sample.point().z())
                            > Math.floor(sample.bedY()) + 1))) return new FlowAttempt(Optional.of(flow), "");
                } catch (IllegalArgumentException | IllegalStateException failure) {
                    failures.add(failure.getMessage());
                }
            }
        }
        return new FlowAttempt(Optional.empty(), failures.isEmpty()
                ? "modeled lake overflow did not produce positive channel samples"
                : "modeled overflow routes were rejected: " + failures.get(failures.size() - 1));
    }

    private static boolean downhillToBoundary(StagedMetrePatch dry,
                                               SpatialMetreMaterialLedger materials, Point source,
                                               StagedMetreHydrology water, String basinId) {
        var b = dry.bounds();
        Point at = source;
        var visited = new HashSet<Point>();
        for (int step = 0; step < MAXIMUM_ROUTE_STEPS; step++) {
            if (step > 0 && MetreSurfaceFlowCompiler.boundary(b, at)) return true;
            if (!visited.add(at)) return false;
            Point next = null;
            double lowest = materials.finalSurfaceY(dry, at.x(), at.z());
            for (Point candidate : MetreSurfaceFlowCompiler.neighbours(b, at)) {
                if (MetreSurfaceFlowCompiler.wetBasin(water, candidate) == basinIndex(water, basinId)) continue;
                double height = materials.finalSurfaceY(dry, candidate.x(), candidate.z());
                if (height < lowest) {
                    lowest = height;
                    next = candidate;
                }
            }
            if (next == null) return false;
            at = next;
        }
        return false;
    }

    private static int basinIndex(StagedMetreHydrology water, String id) {
        for (int i = 0; i < water.parents().size(); i++) if (water.parents().get(i).id().equals(id)) return i;
        return -1;
    }

    private static long coordinateTie(long seed, int x, int z) {
        long h = seed ^ ((long) x * 0x9E3779B97F4A7C15L) ^ ((long) z * 0xC2B2AE3D27D4EB4FL);
        h ^= h >>> 33;
        h *= 0xff51afd7ed558ccdL;
        h ^= h >>> 33;
        h *= 0xc4ceb9fe1a85ec53L;
        return h ^ h >>> 33;
    }
}
