package com.geolab.worldgen.natural;

import com.geolab.worldgen.extension.ExtensionTypes.Cell;
import com.geolab.worldgen.extension.ExtensionTypes.Id;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.math.BigDecimal;
import java.util.List;
import java.util.Set;

/** Executed analytical finite-parent fixtures, not player/game/publication evidence. */
public final class SparseNativeRealizationTest {
    private static int checks;
    private static final SparseNativeRealization.Limits LIMITS = new SparseNativeRealization.Limits(4096, 1_000_000, 64);

    public static void main(String[] args) {
        var shared = complete(windows(), new PhysicalSource(0, 0, .25, .5, 100, false, false), 2);
        var result = SparseNativeRealization.compile(shared, evidence(shared.parent(), false, false), LIMITS);
        check(result.status() == SparseNativeRealization.Status.COMPLETE_DRY_ONLY,
                "actual solver output must realize: " + result.reason() + ": " + result.detail());
        check(result.accounting().removedIntegerVoxels() > 0, "executed sparse incision removes measured voxels");
        check(result.accounting().nativeDepositBulk() > 0, "executed sparse sediment becomes actual native material intervals");
        check(shared.history().size() == 2 && shared.history().stream().allMatch(SparseLandscapeEvolution.EpochHistory::complete),
                "whole cumulative executed history, not a partial favorable epoch");
        check(shared.materialLedger().entrainedSedimentCubicMetres() > 0,
                "second epoch actually reworks sediment deposited in first epoch");
        exactAccounting(shared.parent(), result);
        observations(shared, result);
        rejectedEvidence(shared);
        unknownAndUnsupported();
        zeroStock();
        negativeAndNonbinary();
        System.out.println("SPARSE_NATIVE_REALIZATION_OK checks=" + checks
                + " complete_solver=true whole_parent=true cumulative_epochs=2 measured_native_stock="
                + result.accounting().removedIntegerVoxels() + " native_bulk=" + result.accounting().nativeDepositBulk()
                + " dry_only=true publication=false actual_chunks=false");
    }

    private static void exactAccounting(NaturalSparseParentPlan.Result parent, SparseNativeRealization.Result result) {
        var b = result.bounds(); long count = (long) b.width() * b.depth();
        check(count > 8 && result.state().columns().size() == count,
                "native mask covers the whole finite parent including halo, not observer area");
        long measured = 0, bulk = 0;
        BigDecimal sampledCut = BigDecimal.ZERO, sampledSolid = BigDecimal.ZERO, stored = BigDecimal.ZERO;
        for (int dz = 0; dz < b.depth(); dz++) for (int dx = 0; dx < b.width(); dx++) {
            int x = b.minX() + dx, z = b.minZ() + dz;
            var before = parent.initialColumn(x, z); var after = parent.column(x, z);
            long cut = (long) Math.floor(before.bedrockYMetres()) - (long) Math.floor(after.bedrockYMetres());
            long deposit = (long) Math.floor(after.surfaceYMetres()) - (long) Math.floor(after.bedrockYMetres());
            measured += cut; bulk += deposit;
            sampledCut = sampledCut.add(BigDecimal.valueOf(before.bedrockYMetres()).subtract(BigDecimal.valueOf(after.bedrockYMetres())));
            sampledSolid = sampledSolid.add(BigDecimal.valueOf(after.solidPerAreaMetres()));
            check(result.baseline().stagedHeight(x, z) == Math.floor(before.bedrockYMetres()), "integer baseline is measured original rock");
            check(result.postCut().stagedHeight(x, z) == Math.floor(after.bedrockYMetres()), "integer post-cut matches actual cumulative incision");
            check(result.finalSurfaceY(x, z) == Math.floor(after.surfaceYMetres()), "native final surface equals quantized executed surface");
            check(result.state().column(new Cell(x, z)).surface() == result.finalSurfaceY(x, z), "native transaction and frozen material surface agree");
            check(result.substrateEvidence().get(new Cell(x, z)).semanticMaterial().equals(new Id("minecraft:stone")),
                    "every post-cut substrate column has explicit in-place material evidence, never stock credit");
            for (var layer : result.materials().layersAt(x, z))
                check(layer.source().equals(result.source().resource()), "every material interval retains exact patch-qualified measured source");
        }
        for (var body : result.state().materials().values()) {
            stored = stored.add(BigDecimal.valueOf((long) body.volume()).multiply(BigDecimal.ONE.subtract(BigDecimal.valueOf(body.porosity()))));
            check(body.conductivity() == .02 && body.physicalBasis().startsWith("analytic-producer/"),
                    "explicit property producer evidence survives realization");
            check(result.state().materialOrigins().get(body.bodyId()).keySet().equals(Set.of(result.source().resource().sourceId())),
                    "funded body retains true measured transport provenance");
        }
        var a = result.accounting();
        check(a.removedIntegerVoxels() == measured && result.inventory().totalSolidCubicMetres() == measured,
                "whole-parent integer stock measured independently, credited only once");
        check(a.nativeDepositBulk() == bulk && a.sampledBedrockRemoval().compareTo(sampledCut) == 0
                && a.sampledFinalSedimentSolid().compareTo(sampledSolid) == 0, "sample sums and integer volumes remain distinct");
        check(a.nativeStoredSolid().compareTo(stored) == 0, "exact decimal porous stored solid");
        check(BigDecimal.valueOf(a.removedIntegerVoxels()).compareTo(a.nativeStoredSolid()
                .add(a.debitRoundingReserve()).add(BigDecimal.valueOf(a.unallocatedIntegerStock()))) == 0,
                "exact integer stock = stored porous solid + rounding reserve + remaining stock");
        check(a.sampledBedrockRemoval().compareTo(a.continuousDetachedSolid().add(a.sampledMinusContinuousCut())) == 0
                && BigDecimal.valueOf(measured).compareTo(a.sampledBedrockRemoval().add(a.integerMinusSampledCut())) == 0,
                "continuous/sampled/voxel cut differences reconcile without synthetic credit");
        check(a.sampledFinalSedimentSolid().compareTo(a.continuousFinalSedimentSolid().add(a.sampledMinusContinuousSediment())) == 0
                && a.nativeStoredSolid().compareTo(a.sampledFinalSedimentSolid().add(a.nativeMinusSampledSediment())) == 0,
                "continuous/sampled/native sediment differences reported explicitly");
        check(a.integerMinusSampledCut().signum() != 0 && a.sampledMinusContinuousCut().signum() != 0,
                "fixture demonstrates nonzero sampling and integer quantization differences");
        check(a.sampledRetainedRunoff().signum() > 0 && !result.nativeWaterAvailable(),
                "positive retained runoff does not become lake or native water");
        check(result.dryOnly() && !result.publicationAllowed() && result.state().basins().isEmpty(),
                "dry/material completion cannot grant publication or fabricate water basin");
        check(result.state().inventory().get(result.source().resource().sourceId()) == a.unallocatedIntegerStock(),
                "native remaining stock agrees with rounded debit");
    }

    private static void observations(SharedNaturalRegionCompiler.Result shared, SparseNativeRealization.Result result) {
        var left = result.observe(windows().get(0)); var right = result.observe(windows().get(1));
        var crossing = result.observe(new NaturalSparseParentPlan.Window("crossing", new StagedMetrePatch.Bounds(-1, 0, 3, 1)));
        check(left.result() == right.result() && right.result() == crossing.result(), "adjacent observations reference exactly one result");
        check(left.source() == right.source() && right.source() == crossing.source(), "observations cannot duplicate measured source");
        check(left.finalSurfaceY(-1, 0) == crossing.finalSurfaceY(-1, 0)
                && right.finalSurfaceY(0, 0) == crossing.finalSurfaceY(0, 0), "seam observations read the same native realization");
        var repeated = complete(List.of(windows().get(1), windows().get(0)),
                new PhysicalSource(0, 0, .25, .5, 100, false, false), 2);
        var other = SparseNativeRealization.compile(repeated, evidence(repeated.parent(), false, false), LIMITS);
        check(shared.parent().fingerprint().equals(repeated.parent().fingerprint()), "observer order leaves physical history unchanged");
        check(result.fingerprint().equals(other.fingerprint()) && result.source().resource().equals(other.source().resource()),
                "observer load order leaves realization and measured source unchanged");
        check(result.state().equals(other.state()), "load order leaves whole dry/material state unchanged");
        rejects(() -> left.finalSurfaceY(0, 0), "window bounds are not ignored");
        rejects(() -> result.observe(new NaturalSparseParentPlan.Window("foreign", new StagedMetrePatch.Bounds(-100, 0, 1, 1))),
                "foreign observer cannot enlarge realization mask");
    }

    private static void rejectedEvidence(SharedNaturalRegionCompiler.Result shared) {
        unknown(SparseNativeRealization.compile(shared, null, LIMITS), SparseNativeRealization.Reason.MATERIAL_UNSUPPORTED);
        unknown(SparseNativeRealization.compile(shared, evidence(shared.parent(), true, false), LIMITS), SparseNativeRealization.Reason.MATERIAL_UNSUPPORTED);
        unknown(SparseNativeRealization.compile(shared, evidence(shared.parent(), false, true), LIMITS), SparseNativeRealization.Reason.MATERIAL_UNSUPPORTED);
        var observed = evidence(shared.parent(), false, false);
        var noSubstrate = new SparseNativeRealization.MaterialSource() {
            public String parentFingerprint() { return observed.parentFingerprint(); }
            public String fingerprint() { return observed.fingerprint() + "/missing-substrate"; }
            public SparseNativeRealization.MaterialEvidence at(int x, int z, SparseHistoryReconstruction.Column column) {
                return observed.at(x, z, column);
            }
        };
        unknown(SparseNativeRealization.compile(shared, noSubstrate, LIMITS), SparseNativeRealization.Reason.MATERIAL_UNSUPPORTED);
        unknown(SparseNativeRealization.compile(shared, evidence(shared.parent(), false, false),
                new SparseNativeRealization.Limits(8, 1_000_000, 64)), SparseNativeRealization.Reason.WORK_EXHAUSTED);
        unknown(SparseNativeRealization.compile(shared, evidence(shared.parent(), false, false),
                new SparseNativeRealization.Limits(4096, 1, 64)), SparseNativeRealization.Reason.WORK_EXHAUSTED);
        unknown(SparseNativeRealization.compile(shared, observed,
                new SparseNativeRealization.Limits(4096, 1_000_000, 1)), SparseNativeRealization.Reason.WORK_EXHAUSTED);
        var roundedUp = complete(windows(), new PhysicalSource(.99, 0, .5, .05, 0, false, false), 1);
        var overdraw = SparseNativeRealization.compile(roundedUp, evidence(roundedUp.parent(), false, false), LIMITS);
        unknown(overdraw, SparseNativeRealization.Reason.NATIVE_STOCK_OVERDRAW);
        check(overdraw.detail().contains("no top-up or deposit trimming"), "overdraw neither invents stock nor drops material differences");
    }

    private static void unknownAndUnsupported() {
        var missing = completeOrUnknown(windows(), new PhysicalSource(0, 0, .25, .5, 100, true, false), 2);
        unknown(SparseNativeRealization.compile(missing, null, LIMITS), SparseNativeRealization.Reason.PARENT_INCOMPLETE);
        var sediment = complete(windows(), new PhysicalSource(0, 1, .25, 0, 0, false, false), 1);
        unknown(SparseNativeRealization.compile(sediment, evidence(sediment.parent(), false, false), LIMITS),
                SparseNativeRealization.Reason.INITIAL_SEDIMENT_UNSUPPORTED);
        var imported = complete(windows(), new PhysicalSource(0, 0, .25, 0, 0, false, true), 1);
        unknown(SparseNativeRealization.compile(imported, evidence(imported.parent(), false, false), LIMITS),
                SparseNativeRealization.Reason.EXTERNAL_STOCK_UNSUPPORTED);
    }

    private static void zeroStock() {
        var stationary = complete(windows(), new PhysicalSource(0, 0, .25, 0, 0, false, false), 1);
        unknown(SparseNativeRealization.compile(stationary, null, LIMITS), SparseNativeRealization.Reason.MATERIAL_UNSUPPORTED);
        var result = SparseNativeRealization.compile(stationary, evidence(stationary.parent(), false, false), LIMITS);
        check(result.status() == SparseNativeRealization.Status.COMPLETE_DRY_ONLY && result.inventory().totalSolidCubicMetres() == 0,
                "stationary complete parent yields measured zero source, not a fabricated allowance");
        check(result.materials().deposits().isEmpty() && result.state().materials().isEmpty(), "no invented sediment when sparse solver deposits nothing");
    }

    private static void negativeAndNonbinary() {
        var shared = complete(windows(), new PhysicalSource(-200, 0, .3, .5, 100, false, false), 2);
        var result = SparseNativeRealization.compile(shared, evidence(shared.parent(), false, false), LIMITS);
        check(result.status() == SparseNativeRealization.Status.COMPLETE_DRY_ONLY,
                "negative integer elevations/nonbinary porosity must realize: " + result.reason() + ": " + result.detail());
        check(result.postCut().stagedHeight(0, 0) < 0, "negative elevation fixture is exercised");
        exactAccounting(shared.parent(), result);
    }

    private static SparseNativeRealization.MaterialSource evidence(NaturalSparseParentPlan.Result parent, boolean foreign, boolean wrongPorosity) {
        return new SparseNativeRealization.MaterialSource() {
            public String parentFingerprint() { return foreign ? "foreign-parent" : parent.fingerprint(); }
            public String fingerprint() { return "analytic-producer/porous-clay-andesite-v1/" + parent.fingerprint() + "/" + wrongPorosity; }
            public SparseNativeRealization.MaterialEvidence at(int x, int z, SparseHistoryReconstruction.Column column) {
                DepositMaterial proxy = x < 0 ? DepositMaterial.CLAY : DepositMaterial.ANDESITE;
                return new SparseNativeRealization.MaterialEvidence(new Id(proxy.blockId()), proxy,
                        wrongPorosity ? .1 : column.porosity(), .02, "analytic-producer/" + parent.fingerprint() + "/" + proxy);
            }
            public SparseNativeRealization.SubstrateEvidence substrateAt(int x, int z, SparseHistoryReconstruction.Column column) {
                return new SparseNativeRealization.SubstrateEvidence(new Id("minecraft:stone"),
                        "analytic-producer/in-place-rock/" + parent.fingerprint() + "/" + x + "/" + z + "/" + column.bedrockYMetres());
            }
        };
    }

    private static List<NaturalSparseParentPlan.Window> windows() {
        return List.of(new NaturalSparseParentPlan.Window("left", new StagedMetrePatch.Bounds(-2, 0, 2, 2)),
                new NaturalSparseParentPlan.Window("right", new StagedMetrePatch.Bounds(0, 0, 2, 2)));
    }
    private static SharedNaturalRegionCompiler.Result complete(List<NaturalSparseParentPlan.Window> windows, PhysicalSource source, int epochs) {
        var result = completeOrUnknown(windows, source, epochs);
        check(result.parent().status() == NaturalSparseParentPlan.Status.COMPLETE,
                "analytical physical solver must complete: " + result.parent().reason() + ": " + result.parent().detail());
        return result;
    }
    private static SharedNaturalRegionCompiler.Result completeOrUnknown(List<NaturalSparseParentPlan.Window> windows, PhysicalSource source, int epochs) {
        var history = new java.util.ArrayList<SparseLandscapeEvolution.Epoch>();
        for (int i = 0; i < epochs; i++) history.add(new SparseLandscapeEvolution.Epoch("actual-epoch-" + i, 1, 1,
                Set.of(SparseLandscapeEvolution.Process.STREAM_EROSION)));
        var plan = new SparseLandscapeEvolution.Plan(history,
                new SparseLandscapeEvolution.Limits(256, 2048, 4096, 2_000_000, .1, 1e-8, .2, 1e-9));
        return SharedNaturalRegionCompiler.compile(new NaturalSparseParentPlan.Identity(1, "analytic-native-fixture", "recipe/" + source.fingerprint(),
                        source.hostFingerprint(), 0), windows, source, plan,
                new NaturalSparseParentPlan.Limits(2, 256, 3_000_000, 0));
    }
    private record PhysicalSource(double offset, double initialSediment, double porosity, double erodibility,
            double transport, boolean unknown, boolean imported) implements NaturalSparseParentPlan.Source {
        public String fingerprint() { return "analytic-finite-impermeable-laboratory/" + toString(); }
        public String hostFingerprint() { return "analytic-bowl/" + offset + "/" + initialSediment; }
        public NaturalSparseParentPlan.NodeData node(NaturalSparseParentPlan.NodeKey key) {
            double x = key.xMetres(2), z = key.zMetres(2);
            return new NaturalSparseParentPlan.NodeData(100 + offset + x * x + z * z, initialSediment, porosity,
                    10_000_000, 1, new SparseLandscapeEvolution.Parameters(0, erodibility, transport, 0));
        }
        public NaturalSparseParentPlan.BoundaryWitness boundary(NaturalSparseParentPlan.BoundaryQuery query) {
            if (unknown) return NaturalSparseParentPlan.BoundaryWitness.unknown(query, "No exterior evidence");
            return new NaturalSparseParentPlan.BoundaryWitness(NaturalSparseParentPlan.BoundaryKind.SUPPORTED_PORT,
                    query.fingerprint(), "Analytical finite laboratory boundary: supplied fixed exterior datum, zero diffusion coefficient, impermeable water/solid walls for entire named history",
                    true, 0, false, false, imported ? 1 : 0, imported ? 1 : 0, 0);
        }
    }
    private static void unknown(SparseNativeRealization.Result result, SparseNativeRealization.Reason reason) {
        check(result.status() == SparseNativeRealization.Status.UNKNOWN && result.reason() == reason,
                "expected UNKNOWN " + reason + ", got " + result.reason() + ": " + result.detail());
        rejects(result::inventory, "UNKNOWN has no partial native stock");
        rejects(result::postCut, "UNKNOWN has no fabricated dry geometry");
        check(!result.publicationAllowed(), "UNKNOWN cannot publish");
    }
    private static void rejects(Runnable action, String detail) {
        checks++;
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { return; }
        throw new AssertionError(detail);
    }
    private static void check(boolean value, String detail) { checks++; if (!value) throw new AssertionError(detail); }
}
