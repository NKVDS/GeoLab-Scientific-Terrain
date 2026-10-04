package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CompletableFuture;

public final class GlobalHistoryObservationTest {
    private static int checks;
    private static final GlobalHistoryObservation.Limits OBSERVATION = GlobalHistoryObservation.Limits.conservative();
    private static final GlobalNaturalHistory.Limits EXECUTION = new GlobalNaturalHistory.Limits(20_000, 500_000, 100_000, 8_000_000, 20_000, 60_000);

    public static void main(String[] args) {
        executedHistory(); partitions(); dimensionedTolerances(); samplingReuse(); farCoordinates(); rejection();
        System.out.println("GLOBAL_HISTORY_OBSERVATION_OK checks=" + checks);
    }
    private static GlobalNaturalHistory.NodeKey key(long x, long z) { return new GlobalNaturalHistory.NodeKey(x, z); }
    private static GlobalNaturalHistory.Recipe recipe() {
        return new GlobalNaturalHistory.Recipe("observation-fixed-history", 8,
                List.of(new GlobalNaturalHistory.Epoch("wet", 2, 1, true, true),
                        new GlobalNaturalHistory.Epoch("drier", 1, .5, true, true)),
                1, .02, .08, .1, .4, 100, .2, 1e-9);
    }
    private static GlobalNaturalHistory.Source bowl() {
        return new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "observation-bowl-v1"; }
            @Override public String hostFingerprint() { return "observation-bowl-host-v1"; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey n) {
                double radius = (double) n.x() * n.x() + (double) n.z() * n.z();
                double bed = 100 + Math.min(64, radius) + (radius < 64 ? .01 * (n.x() + n.z()) : 0);
                double porosity = .1 + .1 * Math.floorMod(n.x() + 2 * n.z(), 4);
                return new NaturalSparseParentPlan.NodeData(bed, radius <= 9 ? .3 : 0, porosity,
                        radius < 49 ? 1 : 0, .5, new SparseLandscapeEvolution.Parameters(.02, .08, .003, 0));
            }
            @Override public double initialStoredWaterCubicMetres(GlobalNaturalHistory.NodeKey n) {
                return n.x() == 0 && n.z() == 0 ? 7 : 0;
            }
        };
    }
    private static GlobalNaturalHistory engine(GlobalNaturalHistory.Source source, GlobalNaturalHistory.Recipe recipe) {
        return new GlobalNaturalHistory(new NaturalSparseParentPlan.Identity(1, "observation-model", "observation-recipe", source.hostFingerprint(), 1), source, recipe);
    }
    private static void executedHistory() {
        var bounds = new StagedMetrePatch.Bounds(-10, -7, 21, 17); var recipe = recipe(); var model = engine(bowl(), recipe);
        var domain = new TreeSet<>(GlobalHistoryObservation.requiredNodes(bounds, 8, OBSERVATION));
        domain.add(key(6, 6)); domain.add(key(7, 6));
        var parent = model.evaluate(domain, EXECUTION); complete(parent);
        var observed = SparseHistoryReconstruction.freezeObservation(parent, recipe, bounds, OBSERVATION);
        check(!observed.publicationAuthorized(), "Reconstruction authorizes world publication");
        check(observed.history().size() == 3, "History clock not preserved");
        check(observed.work().parentLogicalWork() == parent.work().logicalWork(), "Parent work omitted");
        check(observed.work().combinedLogicalWork() == observed.work().parentLogicalWork() + observed.work().reservedObservationLogicalWork(), "Work account does not close");
        close(sum(observed.requestedNodeAreasSquareMetres()), 357, "Requested area includes covering halo");
        check(sum(observed.coveringNodeAreasSquareMetres()) > 357, "Fixture does not distinguish R from O");
        check(observed.outsideCoveringNodeAreasSquareMetres().get(key(6, 6)) == 64, "Irregular B inventory lost");
        for (var n : domain) close(observed.requestedNodeAreasSquareMetres().getOrDefault(n, 0.0)
                + observed.coveringComplementNodeAreasSquareMetres().get(n) + observed.outsideCoveringNodeAreasSquareMetres().get(n), 64, "B/O/R area partition");
        verifyNative(observed);
        var left = GlobalHistoryObservation.freeze(parent, recipe, new StagedMetrePatch.Bounds(-10, -7, 9, 17), OBSERVATION);
        var right = GlobalHistoryObservation.freeze(parent, recipe, new StagedMetrePatch.Bounds(-1, -7, 12, 17), OBSERVATION);
        additive(observed, left, right);
        var low = GlobalHistoryObservation.freeze(parent, recipe, new StagedMetrePatch.Bounds(-10, -7, 21, 8), OBSERVATION);
        var high = GlobalHistoryObservation.freeze(parent, recipe, new StagedMetrePatch.Bounds(-10, 1, 21, 9), OBSERVATION);
        additive(observed, low, high);
        var nativeAll = observed.sampleFinalNative();
        var nativeLeft = left.sampleFinalNative(); var nativeRight = right.sampleFinalNative();
        for (var sample : nativeAll.samples()) {
            var split = sample.x() < -1 ? nativeLeft.at(sample.x(), sample.z()) : nativeRight.at(sample.x(), sample.z());
            close(sample.column().bedrockYMetres(), split.column().bedrockYMetres(), "Rectangle split changes bedrock");
            close(sample.column().solidPerAreaMetres(), split.column().solidPerAreaMetres(), "Rectangle split changes solid");
            close(sample.column().bulkSedimentThicknessMetres(), split.column().bulkSedimentThicknessMetres(), "Rectangle split changes bulk");
        }
        var reverse = new ArrayList<>(domain); Collections.reverse(reverse);
        var repeat = GlobalHistoryObservation.freeze(model.evaluate(reverse, EXECUTION), recipe, bounds, OBSERVATION);
        check(observed.fingerprint().equals(repeat.fingerprint()), "Account query order changes frozen observation");
        var smallerDomain = GlobalHistoryObservation.requiredNodes(bounds, 8, OBSERVATION);
        var smaller = GlobalHistoryObservation.freeze(model.evaluate(smallerDomain, EXECUTION), recipe, bounds, OBSERVATION);
        var nativeSmaller = smaller.sampleFinalNative();
        for (var sample : nativeAll.samples()) close(sample.column().surfaceYMetres(), nativeSmaller.at(sample.x(), sample.z()).column().surfaceYMetres(), "Unrelated account changes terrain");
        unsupported(() -> observed.requestedNodeAreasSquareMetres().clear(), "Mutable observation areas");
        unsupported(() -> observed.history().clear(), "Mutable observed history");
        unsupported(() -> observed.history().getFirst().transfers().clear(), "Mutable receipt partition");
        unsupported(() -> nativeAll.samples().clear(), "Mutable native footprints");
        System.out.println("GLOBAL_OBSERVATION_EXECUTED_HISTORY_OK parent=" + parent.fingerprint() + " observation=" + observed.fingerprint());
    }
    private static void verifyNative(GlobalHistoryObservation observed) {
        var a = observed.sampleInitialNative(); var b = observed.sampleFinalNative();
        check(a.samples().size() == observed.requested().width() * observed.requested().depth(), "Missing native columns");
        close(a.sampledSolidVolumeCubicMetres(), observed.requestedAccount().before().sedimentSolidCubicMetres(), "Initial footprint solid integral");
        close(b.sampledSolidVolumeCubicMetres(), observed.requestedAccount().after().sedimentSolidCubicMetres(), "Final footprint solid integral");
        close(a.sampledRetainedRunoffCubicMetres(), observed.requestedAccount().before().storedWaterCubicMetres(), "Initial footprint water integral");
        close(b.sampledRetainedRunoffCubicMetres(), observed.requestedAccount().after().storedWaterCubicMetres(), "Final footprint water integral");
        double bulk0 = 0, bulk1 = 0;
        for (var sample : a.samples()) { check(sample.supported(), "Incomplete initial footprint"); bulk0 += sample.column().bulkSedimentThicknessMetres(); }
        for (var sample : b.samples()) { check(sample.supported(), "Incomplete final footprint"); bulk1 += sample.column().bulkSedimentThicknessMetres(); }
        close(bulk0, observed.requestedAccount().before().sedimentBulkCubicMetres(), "Initial porosity-independent bulk integral");
        close(bulk1, observed.requestedAccount().after().sedimentBulkCubicMetres(), "Final porosity-independent bulk integral");
        for (var step : observed.history()) {
            conserved(step.requested().solid(), "Per-step requested solid conservation");
            conserved(step.complement().solid(), "Per-step complementary solid conservation");
            conserved(step.requested().water(), "Per-step requested water conservation");
            conserved(step.complement().water(), "Per-step complementary water conservation");
            for (var receipt : step.transfers()) {
                check(receipt.receipt().id() != null, "Partition dropped executed receipt identity");
                close(receipt.requestedDebit() + receipt.complementDebit(),
                        receipt.requestedExternalImport() + receipt.complementExternalImport() > 0 ? 0 : receipt.receipt().cubicMetres(), "Partition donor debit");
            }
        }
    }
    private static void additive(GlobalHistoryObservation all, GlobalHistoryObservation a, GlobalHistoryObservation b) {
        for (var entry : all.requestedNodeAreasSquareMetres().entrySet()) close(a.requestedNodeAreasSquareMetres().getOrDefault(entry.getKey(), 0.0)
                + b.requestedNodeAreasSquareMetres().getOrDefault(entry.getKey(), 0.0), entry.getValue(), "Clipped basis split");
        close(a.requestedAccount().before().sedimentSolidCubicMetres() + b.requestedAccount().before().sedimentSolidCubicMetres(), all.requestedAccount().before().sedimentSolidCubicMetres(), "Split initial sediment");
        close(a.requestedAccount().after().sedimentSolidCubicMetres() + b.requestedAccount().after().sedimentSolidCubicMetres(), all.requestedAccount().after().sedimentSolidCubicMetres(), "Split final sediment");
        close(a.requestedAccount().solid().netToOtherAccountCubicMetres() + b.requestedAccount().solid().netToOtherAccountCubicMetres(), all.requestedAccount().solid().netToOtherAccountCubicMetres(), "Split signed solid exchange");
        close(a.requestedAccount().water().netToOtherAccountCubicMetres() + b.requestedAccount().water().netToOtherAccountCubicMetres(), all.requestedAccount().water().netToOtherAccountCubicMetres(), "Split signed water exchange");
        close(a.requestedAccount().after().storedWaterCubicMetres() + b.requestedAccount().after().storedWaterCubicMetres(), all.requestedAccount().after().storedWaterCubicMetres(), "Split final water");
    }
    private static void partitions() {
        var a = key(0, 0); var b = key(1, 0); var fractions = Map.of(a, .75, b, .25); var face = GlobalNaturalHistory.FaceKey.between(a, b);
        var transfer = receipt(face, 4);
        var forward = GlobalHistoryObservation.partitionTransfer(transfer, Set.of(a, b), fractions);
        close(forward.requestedDebit(), 3, ".75 donor share"); close(forward.requestedCredit(), 1, ".25 receiver share");
        close(forward.requestedToComplement(), 2, ".75 -> .25 signed exchange");
        var reverse = GlobalHistoryObservation.partitionTransfer(receipt(face, -4), Set.of(a, b), fractions);
        close(reverse.requestedToComplement(), -2, ".25 -> .75 signed exchange");
        var imported = GlobalHistoryObservation.partitionTransfer(transfer, Set.of(b), fractions);
        close(imported.requestedExternalImport(), 1, "Quarter-volume external import"); close(imported.complementExternalImport(), 3, "Remaining external import");
        close(imported.requestedToComplement(), 0, "External import mislabelled complementary stock");
        var exported = GlobalHistoryObservation.partitionTransfer(transfer, Set.of(a), fractions);
        close(exported.requestedExternalExport(), 3, "Three-quarter-volume external export"); close(exported.complementExternalExport(), 1, "Remaining external export");
        close(exported.requestedToComplement(), 0, "External export mislabelled complementary stock");
    }
    private static GlobalNaturalHistory.FaceTransfer receipt(GlobalNaturalHistory.FaceKey face, double signed) {
        String id = NaturalDigests.digest(GlobalNaturalHistory.VERSION, "synthetic-partition-only", "recipe", "epoch", "0", "ROUTED_WATER", face.id());
        return new GlobalNaturalHistory.FaceTransfer(id, "synthetic-partition-only", "recipe", "epoch", 0, GlobalNaturalHistory.TransferKind.ROUTED_WATER, face, signed);
    }
    private static GlobalNaturalHistory.Source flat(int spacing) {
        return new GlobalNaturalHistory.Source() {
            @Override public String fingerprint() { return "flat-spatial-porosity/" + spacing; }
            @Override public String hostFingerprint() { return "flat-host"; }
            @Override public int spacingMetres() { return spacing; }
            @Override public NaturalSparseParentPlan.NodeData node(GlobalNaturalHistory.NodeKey key) {
                return new NaturalSparseParentPlan.NodeData(100, 2, Math.floorMod(key.x() + key.z(), 2) == 0 ? .2 : .5,
                        .2, .5, new SparseLandscapeEvolution.Parameters(0, 0, 0, 0));
            }
            @Override public double initialStoredWaterCubicMetres(GlobalNaturalHistory.NodeKey key) { return 7; }
        };
    }
    private static void dimensionedTolerances() {
        var zeroInventory = new GlobalHistoryObservation.Inventory(0, 0, 0);
        var zeroSolid = new GlobalHistoryObservation.SolidAccount(0, 0, 0, 0, 0, 0, 0, 0, 0);
        var zeroWater = new GlobalHistoryObservation.WaterAccount(0, 0, 0, 0, 0, 0, 0, 0);
        var empty = new GlobalHistoryObservation.Account(zeroInventory, zeroInventory, zeroSolid, zeroWater);
        var parentSolid = new GlobalNaturalHistory.SolidBalance(0, 0, 0, 0, 0, 0, 0, 0);
        var heavyRain = new GlobalNaturalHistory.WaterBalance(0, 1e15, 0, 1e15, 0, 0, 0);
        var erroneousSolid = new GlobalHistoryObservation.SolidAccount(0, 0, 0, 0, 0, 0, 0, .001, 0);
        var rainAccount = new GlobalHistoryObservation.WaterAccount(0, 1e15, 0, 1e15, 0, 0, 0, 0);
        var wet = new GlobalHistoryObservation.Account(zeroInventory, zeroInventory, erroneousSolid, rainAccount);
        rejected(() -> GlobalHistoryObservation.verifyParent(wet, empty, parentSolid, heavyRain, recipe()),
                GlobalHistoryObservation.RejectionReason.INVALID_EVIDENCE);

        var heavySolid = new GlobalNaturalHistory.SolidBalance(0, 1e15, 0, 1e15, 0, 0, 0, 0);
        var solidAccount = new GlobalHistoryObservation.SolidAccount(0, 1e15, 0, 1e15, 0, 0, 0, 0, 0);
        var erroneousWater = new GlobalHistoryObservation.WaterAccount(0, 0, 0, .001, 0, 0, 0, 0);
        var dry = new GlobalHistoryObservation.Account(zeroInventory,
                new GlobalHistoryObservation.Inventory(1e15, 1e15, 0), solidAccount, erroneousWater);
        rejected(() -> GlobalHistoryObservation.verifyParent(dry, empty, heavySolid,
                new GlobalNaturalHistory.WaterBalance(0, 0, 0, 0, 0, 0, 0), recipe()),
                GlobalHistoryObservation.RejectionReason.INVALID_EVIDENCE);
    }
    private static void samplingReuse() {
        var bounds = new StagedMetrePatch.Bounds(-10, -7, 21, 17); var recipe = recipe();
        var parent = engine(bowl(), recipe).evaluate(GlobalHistoryObservation.requiredNodes(bounds, 8, OBSERVATION), EXECUTION);
        complete(parent);
        var observed = GlobalHistoryObservation.freeze(parent, recipe, bounds, OBSERVATION);
        var before = new ArrayList<CompletableFuture<SparseHistoryReconstruction.NativeSamples>>();
        var after = new ArrayList<CompletableFuture<SparseHistoryReconstruction.NativeSamples>>();
        for (int i = 0; i < 8; i++) {
            before.add(CompletableFuture.supplyAsync(observed::sampleInitialNative));
            after.add(CompletableFuture.supplyAsync(observed::sampleFinalNative));
        }
        var initial = before.getFirst().join(); var end = after.getFirst().join();
        for (var sample : before) check(sample.join() == initial, "Concurrent initial reads do not share one snapshot");
        for (var sample : after) check(sample.join() == end, "Concurrent final reads do not share one snapshot");
        check(initial != end, "Initial and final snapshots share the same epoch");
        for (int i = 0; i < 8; i++) {
            check(observed.sampleInitialNative() == initial, "Repeated initial read recomputes its reserved snapshot");
            check(observed.sampleFinalNative() == end, "Repeated final read recomputes its reserved snapshot");
        }
        verifyNative(observed);
        System.out.println("GLOBAL_OBSERVATION_CACHED_NATIVE_READS_OK");
    }
    private static GlobalNaturalHistory.Recipe flatRecipe(int spacing) {
        return new GlobalNaturalHistory.Recipe("flat-fixed", spacing, List.of(new GlobalNaturalHistory.Epoch("flat", 1, 1, false, false)),
                1, 0, 0, .2, .5, 100, .2, 1e-9);
    }
    private static void farCoordinates() {
        for (int spacing : new int[] {7, 8, 65_536}) for (int sign : new int[] {-1, 1}) {
            var bounds = new StagedMetrePatch.Bounds(sign * 29_999_970, -sign * 29_999_850, 19, 23);
            var recipe = flatRecipe(spacing); var required = GlobalHistoryObservation.requiredNodes(bounds, spacing, OBSERVATION);
            var parent = engine(flat(spacing), recipe).evaluate(required, EXECUTION); complete(parent);
            var observed = GlobalHistoryObservation.freeze(parent, recipe, bounds, OBSERVATION); verifyNative(observed);
            close(sum(observed.requestedNodeAreasSquareMetres()), 437, "Large-coordinate clipped area");
            for (var sample : observed.sampleFinalNative().samples()) close(sample.column().bedrockYMetres(), 100, "Large-coordinate bedrock");
        }
        var negative = GlobalHistoryObservation.requiredNodes(new StagedMetrePatch.Bounds(-1, -1, 1, 1), 8, OBSERVATION);
        check(negative.equals(Set.of(key(-1, -1), key(-1, 0), key(0, -1), key(0, 0))), "Negative centre-ring floor/ceil");
    }
    private static void rejection() {
        var bounds = new StagedMetrePatch.Bounds(-10, -7, 21, 17); var recipe = recipe(); var model = engine(bowl(), recipe);
        var required = GlobalHistoryObservation.requiredNodes(bounds, 8, OBSERVATION); var parent = model.evaluate(required, EXECUTION); complete(parent);
        var incomplete = model.evaluate(required, new GlobalNaturalHistory.Limits(1, 1, 1, 1, 1, 60_000));
        rejected(() -> GlobalHistoryObservation.freeze(incomplete, recipe, bounds, OBSERVATION), GlobalHistoryObservation.RejectionReason.INCOMPLETE_HISTORY);
        var missing = new TreeSet<>(required); missing.remove(missing.first()); var missingParent = model.evaluate(missing, EXECUTION); complete(missingParent);
        check(missingParent.work().globalNodes() > missing.size(), "Missing account fixture has no evaluated dependency halo");
        rejected(() -> GlobalHistoryObservation.freeze(missingParent, recipe, bounds, OBSERVATION), GlobalHistoryObservation.RejectionReason.MISSING_ACCOUNT);
        var foreign = new GlobalNaturalHistory.Recipe("foreign", 8, recipe.epochs(), 1, .02, .08, .1, .4, 100, .2, 1e-9);
        rejected(() -> GlobalHistoryObservation.freeze(parent, foreign, bounds, OBSERVATION), GlobalHistoryObservation.RejectionReason.RECIPE_MISMATCH);
        rejected(() -> GlobalHistoryObservation.freeze(parent, recipe, bounds,
                new GlobalHistoryObservation.Limits(100, 100, 1000, parent.work().logicalWork())), GlobalHistoryObservation.RejectionReason.WORK_EXHAUSTED);
        rejected(() -> GlobalHistoryObservation.requiredNodes(new StagedMetrePatch.Bounds(0, 0, 1_000_000, 1_000_000), 8, OBSERVATION), GlobalHistoryObservation.RejectionReason.WORK_EXHAUSTED);
        rejected(() -> GlobalHistoryObservation.requiredNodes(bounds, 8, new GlobalHistoryObservation.Limits(4, 2, 1000, 1_000_000)), GlobalHistoryObservation.RejectionReason.WORK_EXHAUSTED);
        var field = GlobalHistoryObservation.freeze(parent, recipe, bounds, OBSERVATION).finalField();
        boolean unsupported = false;
        try { field.integrateFootprint(100_000, 100_000); } catch (IllegalArgumentException expected) { unsupported = true; }
        check(unsupported, "Missing footprint support silently extrapolates");
    }
    private static double sum(Map<?, Double> values) { double sum = 0; for (double value : values.values()) sum += value; return sum; }
    private static void conserved(GlobalHistoryObservation.SolidAccount a, String detail) {
        closeResidual(a.residualCubicMetres(), detail, a.initialSedimentCubicMetres(), a.detachedBedrockCubicMetres(),
                a.externalImportCubicMetres(), a.finalSedimentCubicMetres(), a.externalExportCubicMetres(), a.netToOtherAccountCubicMetres());
    }
    private static void conserved(GlobalHistoryObservation.WaterAccount a, String detail) {
        closeResidual(a.residualCubicMetres(), detail, a.initialStoredCubicMetres(), a.rainfallCubicMetres(),
                a.externalImportCubicMetres(), a.nonRunoffCubicMetres(), a.finalStoredCubicMetres(),
                a.externalExportCubicMetres(), a.netToOtherAccountCubicMetres());
    }
    private static void closeResidual(double residual, String detail, double... stocks) {
        double scale = 1;
        for (double stock : stocks) { check(Double.isFinite(stock), detail + " has a nonfinite stock"); scale = Math.max(scale, Math.abs(stock)); }
        check(Double.isFinite(residual) && Math.abs(residual) <= 1e-8 + 1e-9 * scale, detail + ": " + residual);
    }
    private static void rejected(Runnable operation, GlobalHistoryObservation.RejectionReason reason) {
        boolean rejected = false;
        try { operation.run(); } catch (GlobalHistoryObservation.Rejected expected) { rejected = expected.reason() == reason; }
        check(rejected, "Missing explicit rejection: " + reason);
    }
    private static void unsupported(Runnable operation, String detail) {
        boolean rejected = false; try { operation.run(); } catch (UnsupportedOperationException expected) { rejected = true; } check(rejected, detail);
    }
    private static void complete(GlobalNaturalHistory.Result result) { check(result.status() == GlobalNaturalHistory.Status.COMPLETE, "Incomplete fixture: " + result.reason() + ": " + result.detail()); }
    private static void close(double a, double b, String detail) { check(Double.isFinite(a) && Double.isFinite(b) && Math.abs(a - b) <= 1e-7 + 1e-9 * Math.max(Math.abs(a), Math.abs(b)), detail + ": " + a + " != " + b); }
    private static void check(boolean value, String detail) { checks++; if (!value) throw new AssertionError(detail); }
}
