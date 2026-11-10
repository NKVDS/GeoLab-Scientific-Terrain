package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseGlacialHistory.*;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Domain;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Request;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** One-metre diagnostic conservation, not native Minecraft/world-publication evidence. */
public final class S2GlacialGroundReconstructionTest {
    private static int checks;
    private static final String EVIDENCE = "explicit-uncalibrated-reconstruction-control";
    public static void main(String[] args) {
        var domain = new Domain(73, 28, 24, 3, 3, 16);
        var complete = history(domain, .2, true);
        var result = S2GlacialGroundReconstruction.reconstruct(complete, 2304, () -> false);
        check(result.status() == S2GlacialGroundReconstruction.Status.COMPLETE, result.detail());
        var ground = result.reconstructed(); var relief = new S2InheritedRelief(73);
        check(ground.columns().size() == 2304 && ground.cells().size() == 9, "entire declared support reconstructed");
        check(ground.faces().size() == 24 && ground.faces().stream().filter(f -> f.exterior()).count() == 12,
                "all internal and exterior faces reported exactly once");
        check(!ground.worldPublicationApproved(), "finite numerical mapping never authorizes world patching");
        check(ground.sourceFingerprint().equals(complete.fingerprint()), "exact completed source identity retained");
        double cut = 0, deposit = 0, remaining = 0;
        int visible = 0;
        for (var c : ground.columns()) {
            bits(c.inheritedY(), relief.elevation(c.x(), c.z()), "fine inherited relief is not replaced by midpoint height");
            check(c.gridX() == Math.floorDiv(c.x(), 16) && c.gridZ() == Math.floorDiv(c.z(), 16), "disjoint source owner");
            check(ground.column(c.x(), c.z()).equals(c), "coordinate lookup returns actual frozen column");
            check(c.bedrockY() >= c.rockFloorY(), "finite inherited floor retained");
            check(Math.abs(c.rockTop() - c.bedrockY()) <= .5 && Math.abs(c.surfaceTop() - c.surfaceY()) <= .5,
                    "separate integer-height rounding bounds");
            var source = complete.cell(c.gridX(), c.gridZ());
            close(c.coverMetres(), source.sedimentBulkThicknessMetres(), "coarse uniform cover approximation is explicit");
            cut += c.inheritedY() - c.bedrockY();
            deposit += c.coverMetres() * (1 - c.porosity());
            remaining += c.remainingRockCubicMetres();
            if (c.surfaceTop() != c.inheritedTop()) visible++;
        }
        var ledger = complete.history().solidBalance();
        close(cut, ledger.detachedRockCubicMetres(), "all metre columns match source rock debit");
        close(deposit, ledger.depositedCubicMetres(), "all metre columns match source deposit solid");
        close(remaining, ledger.remainingErodibleRockCubicMetres(), "remaining stock survives reconstruction");
        close(cut, deposit + ledger.exportedCubicMetres(), "debris export must not be redeposited inside");
        close(ground.summary().unresolvedLiquidCubicMetres(), complete.history().liquidWaterBalance().finalStoredCubicMetres(),
                "meltwater is retained as unresolved stock, not erased or invented as a water depth");
        check(visible == ground.summary().changedGroundColumns(), "integer witness count independently recomputed");
        check(ground.summary().maximumInternalCorrectionJumpMetres() > 0
                && ground.summary().maximumExteriorCorrectionMetres() > 0, "cell seams remain visible diagnostics");
        for (var b : ground.cells()) {
            double actualCut = 0, actualDeposit = 0;
            long blocks = 0, rockBlocks = 0;
            for (int z = b.gridZ() * 16; z < (b.gridZ() + 1) * 16; z++)
                for (int x = b.gridX() * 16; x < (b.gridX() + 1) * 16; x++) {
                    var c = ground.column(x, z);
                    actualCut += c.inheritedY() - c.bedrockY();
                    actualDeposit += c.coverMetres() * (1 - c.porosity());
                    blocks += c.surfaceTop() - c.rockTop();
                    rockBlocks += c.inheritedTop() - c.rockTop();
                }
            close(actualCut, b.cutCubicMetres(), "independent cell-local debit budget");
            close(actualDeposit, b.depositedSolidCubicMetres(), "independent cell-local deposit budget");
            check(blocks == b.voxelCoverBlocks() && rockBlocks == b.voxelRockRemoved(), "voxel counts preserved separately");
            close(blocks * (1 - b.porosity()) - actualDeposit, b.voxelDepositSolidErrorCubicMetres(), "voxel mass error reported");
        }
        expectOutside(ground, 447, 384); expectOutside(ground, 496, 384);
        expectOutside(ground, 448, 383); expectOutside(ground, 448, 432);
        check(S2GlacialGroundReconstruction.reconstruct(complete, 2303, () -> false).status()
                == S2GlacialGroundReconstruction.Status.WORK_BUDGET, "budget refuses before partial output");
        check(S2GlacialGroundReconstruction.reconstruct(complete, 0, () -> false).status()
                == S2GlacialGroundReconstruction.Status.REJECTED, "invalid budget rejects");
        check(S2GlacialGroundReconstruction.reconstruct(null, 2304, () -> false).status()
                == S2GlacialGroundReconstruction.Status.REJECTED, "no uncompleted/absent history accepted");
        var polls = new AtomicInteger();
        var stopped = S2GlacialGroundReconstruction.reconstruct(complete, 2304, () -> polls.incrementAndGet() == 30);
        check(stopped.status() == S2GlacialGroundReconstruction.Status.CANCELLED && stopped.reconstructed() == null,
                "mid-reconstruction cancellation exposes no partial output");
        var retry = S2GlacialGroundReconstruction.reconstruct(complete, 2304, () -> false).reconstructed();
        check(retry.columns().equals(ground.columns()) && retry.cells().equals(ground.cells())
                && retry.faces().equals(ground.faces()), "retry is deterministic");
        var icy = history(domain, .2, false);
        check(S2GlacialGroundReconstruction.reconstruct(icy, 2304, () -> false).status()
                == S2GlacialGroundReconstruction.Status.REJECTED, "unmelted ice must not disappear into ground-only state");
        unchanged(new Domain(73, -4, -3, 2, 2, 16));
        System.out.println("S2_GLACIAL_GROUND_RECONSTRUCTION_OK checks=" + checks + " summary=" + ground.summary()
                + " process_cell_m=16 output_column_m=1 minecraft_tested=false world_publication_approved=false");
    }
    private static void unchanged(Domain d) {
        var source = history(d, 0, true);
        var result = S2GlacialGroundReconstruction.reconstruct(source, 1024, () -> false);
        check(result.status() == S2GlacialGroundReconstruction.Status.COMPLETE, "negative-coordinate dry control completes: " + result.detail());
        var ground = result.reconstructed();
        for (var c : ground.columns()) {
            bits(c.inheritedY(), c.bedrockY(), "no-ice control preserves exact inherited relief");
            check(c.coverMetres() == 0 && c.inheritedTop() == c.surfaceTop(), "no source means no invented deposit or block");
            check(Math.floorDiv(c.x(), 16) == c.gridX() && Math.floorDiv(c.z(), 16) == c.gridZ(), "negative cell ownership");
        }
        check(ground.column(-64, -48).gridX() == -4 && ground.column(-33, -17).gridZ() == -2,
                "negative half-open domain has no truncation-origin seam");
    }
    private static S2InheritedGlacierEvolution.Completed history(Domain d, double precipitation, boolean retreat) {
        var boundaries = new ArrayList<IceBoundary>(); var relief = new S2InheritedRelief(d.seed());
        for (int z = d.minGridZ(); z < d.minGridZ() + d.depth(); z++)
            for (int x = d.minGridX(); x < d.minGridX() + d.width(); x++)
                for (var side : S2InheritedGlacierEvolution.Side.values()) {
                    int nx = x + side.dx, nz = z + side.dz;
                    if (nx >= d.minGridX() && nx < d.minGridX() + d.width()
                            && nz >= d.minGridZ() && nz < d.minGridZ() + d.depth()) continue;
                    boundaries.add(IceBoundary.iceFreeLandMargin(S2InheritedGlacierEvolution.portId(x, z, side),
                            relief.elevation((nx + .5) * d.cellSizeMetres(), (nz + .5) * d.cellSizeMetres()), d.cellSizeMetres(), EVIDENCE));
                }
        var cold = new Epoch("cold", 4, new Climate(-5, 128, 0, 1, 0, 2, 0, .8, EVIDENCE));
        var warm = new Epoch("retreat", 4, new Climate(10, 128, 0, 1, 0, 2, 0, .8, EVIDENCE));
        var request = new Request(d, precipitation, 1, .35, new Parameters(2.4e-24, 1e-17, .01),
                new Physics(917, 1000, 9.81, .3, .1, EVIDENCE, EVIDENCE), boundaries,
                retreat ? List.of(cold, warm) : List.of(cold), new Limits(9, 24, 128, 200000, .25, 1e-8, .2, 1e-10), EVIDENCE);
        var result = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        check(result.status() == S2InheritedGlacierEvolution.Status.COMPLETE, "source completes: " + result.detail());
        return result.completed();
    }
    private static void expectOutside(S2GlacialGroundReconstruction.Reconstructed ground, int x, int z) {
        try { ground.column(x, z); throw new AssertionError("Outside lookup accepted"); }
        catch (IllegalArgumentException expected) { checks++; }
    }
    private static void bits(double a, double b, String text) { check(Double.doubleToLongBits(a) == Double.doubleToLongBits(b), text); }
    private static void close(double a, double b, String text) { check(Math.abs(a - b) <= 1e-8 + 1e-10 * Math.max(Math.abs(a), Math.abs(b)), text + ": " + a + " != " + b); }
    private static void check(boolean value, String detail) { checks++; if (!value) throw new AssertionError(detail); }
}
