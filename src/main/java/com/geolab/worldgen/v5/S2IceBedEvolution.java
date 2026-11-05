package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Conservative, continuous nodal bedrock update from one frozen flow state.
 * Each sloping bed edge is a finite-volume cell. Its detached volume is split between
 * the shared endpoints and lowered over their lumped dual widths. Total volume is
 * conserved, but this does not preserve per-edge erosion or remapped ice volume. */
public final class S2IceBedEvolution {
    public static final String VERSION = "s2-ice-bed-lumped-nodal-v2";
    private S2IceBedEvolution() {}

    public record Node(int vertexIndex, double lateralMetres, double initialBedMetres,
                       double finalBedMetres, double dualWidthMetres,
                       double assignedDetachedCubicMetres) {
        public double loweringMetres() { return initialBedMetres - finalBedMetres; }
    }

    public record Cell(int bedEdgeIndex, double leftMetres, double rightMetres,
                       double initialLeftBedMetres, double initialRightBedMetres,
                       double finalLeftBedMetres, double finalRightBedMetres,
                       double meanVerticalLoweringMetres,
                       double sourceDetachedCubicMetres, double geometryRemovedCubicMetres) {}

    /** No deposition site is invented; deposited/exported material remains in the ledger. */
    public record Result(List<Node> nodes, List<Cell> cells, S2IceErosionLedger.Result ledger,
                         double integratedRemovedCubicMetres) {
        public Result { nodes = List.copyOf(nodes); cells = List.copyOf(cells); Objects.requireNonNull(ledger); }
    }

    public static Result advance(S2IceErosionLedger.LedgerInput input, BooleanSupplier cancelled) {
        Objects.requireNonNull(input); Objects.requireNonNull(cancelled);
        poll(cancelled);
        var mesh = input.mesh();
        if (mesh.vertices().size() > 256 || mesh.triangles().size() > 512
                || mesh.bedEdges().isEmpty() || mesh.bedEdges().size() > 255)
            throw new IllegalArgumentException("Unsupported bed update work budget");
        var ledger = S2IceErosionLedger.evaluate(input, cancelled);
        int count = mesh.bedEdges().size();
        var leftIds = new int[count];
        var rightIds = new int[count];
        var widths = new double[count];
        var sourceVolumes = new double[count];
        var nodeIds = new int[count + 1];
        var dualWidths = new double[count + 1];
        var assigned = new double[count + 1];
        int previousRight = -1;

        for (int i = 0; i < count; i++) {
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
            leftIds[i] = leftId; rightIds[i] = rightId; widths[i] = width; sourceVolumes[i] = volume;
            nodeIds[i] = leftId; nodeIds[i + 1] = rightId;
            dualWidths[i] += width / 2; dualWidths[i + 1] += width / 2;
            assigned[i] += volume / 2; assigned[i + 1] += volume / 2;
            finite(assigned[i]); finite(assigned[i + 1]);
        }

        var nodes = new ArrayList<Node>(count + 1);
        var lowerings = new double[count + 1];
        for (int i = 0; i <= count; i++) {
            poll(cancelled);
            var source = mesh.vertices().get(nodeIds[i]);
            if (!Double.isFinite(dualWidths[i]) || dualWidths[i] <= 0)
                throw new IllegalArgumentException("Bed node has no positive dual support");
            lowerings[i] = assigned[i] / dualWidths[i];
            double finalBed = source.zMetres() - lowerings[i];
            finite(lowerings[i]); finite(finalBed);
            if (assigned[i] > 0 && !(finalBed < source.zMetres()))
                throw new IllegalArgumentException("Bed change below representable height resolution");
            nodes.add(new Node(nodeIds[i], source.yMetres(), source.zMetres(), finalBed,
                    dualWidths[i], assigned[i]));
        }

        var cells = new ArrayList<Cell>(count);
        double removed = 0;
        for (int i = 0; i < count; i++) {
            poll(cancelled);
            var left = mesh.vertices().get(leftIds[i]);
            var right = mesh.vertices().get(rightIds[i]);
            double geometryVolume = widths[i] * (lowerings[i] / 2 + lowerings[i + 1] / 2);
            finite(geometryVolume);
            cells.add(new Cell(i, left.yMetres(), right.yMetres(), left.zMetres(), right.zMetres(),
                    nodes.get(i).finalBedMetres(), nodes.get(i + 1).finalBedMetres(),
                    lowerings[i] / 2 + lowerings[i + 1] / 2, sourceVolumes[i], geometryVolume));
            removed += geometryVolume;
            finite(removed);
        }
        close(ledger.solidBalance().detachedCubicMetres(), removed);
        poll(cancelled);
        return new Result(nodes, cells, ledger, removed);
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
