package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Conservative, unit-along-flow-width bedrock update from one frozen flow state.
 * Each sloping bed edge is a finite-volume cell with its own horizontal footprint.
 * This is not a continuous remeshed profile, headwall retreat, or a final sediment surface.
 * Ice dynamics must be solved again before another erosion step on the changed bed. */
public final class S2IceBedEvolution {
    public static final String VERSION = "s2-ice-bed-finite-volume-v1";
    private S2IceBedEvolution() {}

    public record Cell(int bedEdgeIndex, double leftMetres, double rightMetres,
                       double initialLeftBedMetres, double initialRightBedMetres,
                       double finalLeftBedMetres, double finalRightBedMetres,
                       double verticalLoweringMetres, double detachedCubicMetres) {
        public double initialMeanBedMetres() {
            return initialLeftBedMetres / 2 + initialRightBedMetres / 2;
        }
        public double finalMeanBedMetres() {
            return finalLeftBedMetres / 2 + finalRightBedMetres / 2;
        }
    }

    /** Cell endpoint limits can differ at shared boundaries; do not average them into nodes.
     * Deposited/exported material remains in the ledger; no deposition site is invented here. */
    public record Result(List<Cell> cells, S2IceErosionLedger.Result ledger,
                         double integratedRemovedCubicMetres) {
        public Result { cells = List.copyOf(cells); Objects.requireNonNull(ledger); }
    }

    public static Result advance(S2IceErosionLedger.LedgerInput input, BooleanSupplier cancelled) {
        Objects.requireNonNull(input); Objects.requireNonNull(cancelled);
        poll(cancelled);
        var mesh = input.mesh();
        // Reuse the completed flow, not the solver. Re-evaluate the ledger to bind stock and speed.
        if (mesh.vertices().size() > 256 || mesh.triangles().size() > 512
                || mesh.bedEdges().isEmpty() || mesh.bedEdges().size() > 255)
            throw new IllegalArgumentException("Unsupported bed update work budget");
        var ledger = S2IceErosionLedger.evaluate(input, cancelled);
        var cells = new ArrayList<Cell>(mesh.bedEdges().size());
        double removed = 0;
        int previousRight = -1;
        for (int i = 0; i < mesh.bedEdges().size(); i++) {
            poll(cancelled);
            var edge = mesh.bedEdges().get(i);
            var a = mesh.vertices().get(edge.a());
            var b = mesh.vertices().get(edge.b());
            int leftId = a.yMetres() < b.yMetres() ? edge.a() : edge.b();
            int rightId = leftId == edge.a() ? edge.b() : edge.a();
            var left = mesh.vertices().get(leftId);
            var right = mesh.vertices().get(rightId);
            double width = right.yMetres() - left.yMetres();
            if (!Double.isFinite(width) || width <= 0 || (i > 0 && previousRight != leftId))
                throw new IllegalArgumentException("Ordered contiguous nonvertical bed required");
            previousRight = rightId;
            double volume = ledger.edges().get(i).detachedCubicMetres();
            // Volume is for one metre along flow: divide by horizontal area, not sloping length.
            double lowering = volume / width;
            double finalLeft = left.zMetres() - lowering;
            double finalRight = right.zMetres() - lowering;
            finite(lowering); finite(finalLeft); finite(finalRight);
            double reconstructed = width * ((left.zMetres() - finalLeft) / 2
                    + (right.zMetres() - finalRight) / 2);
            if (volume > 0 && (!(finalLeft < left.zMetres()) || !(finalRight < right.zMetres())))
                throw new IllegalArgumentException("Bed change below representable height resolution");
            close(volume, reconstructed);
            cells.add(new Cell(i, left.yMetres(), right.yMetres(), left.zMetres(), right.zMetres(),
                    finalLeft, finalRight, lowering, volume));
            removed += reconstructed;
            finite(removed);
        }
        close(ledger.solidBalance().detachedCubicMetres(), removed);
        poll(cancelled);
        return new Result(cells, ledger, removed);
    }

    private static void close(double expected, double actual) {
        finite(expected); finite(actual);
        if (Math.abs(expected - actual) > 1e-9 * Math.max(Math.abs(expected), 1e-12))
            throw new IllegalArgumentException("Bed geometry does not conserve detached rock volume");
    }
    private static void finite(double value) {
        if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite bed evolution");
    }
    private static void poll(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
