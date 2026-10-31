package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseGlacialHistory;
import com.geolab.worldgen.natural.SparseHistoryReconstruction;
import java.util.ArrayDeque;
import java.util.BitSet;

/**
 * Measures whether the executed S2 glacier continuation survives one-metre
 * sampling. This is a feasibility probe, not an integration or calibration claim.
 */
public final class V5S2PaleoGlacierNativeResolutionTest {
    private static final double BALANCE_TOLERANCE = 1e-6;

    private V5S2PaleoGlacierNativeResolutionTest() {}

    public static void main(String[] args) {
        var first = V5S2PaleoGlacierScene.generate(73);
        var repeated = V5S2PaleoGlacierScene.generate(73);
        V5S2PaleoGlacierChecks.requireC1(first);
        require(first.fingerprint().equals(repeated.fingerprint()), "S2 process and frozen result are deterministic");

        var control = SparseHistoryReconstruction.freeze(first.mesh(), first.landscapePlan(), first.landscape(),
                V5S1SceneGenerator.triangles(first.request()));
        var reference = control.finalField();
        var glacier = first.reconstruction().finalField();
        require(reference.vertexIds().equals(glacier.vertexIds()), "control and glacier fields share exact PL vertices");
        require(reference.triangles().equals(glacier.triangles()), "control and glacier fields share exact PL triangles");

        double maxXMetres = (first.request().width() - 1) * first.request().cellSizeMetres();
        double maxZMetres = (first.request().depth() - 1) * first.request().cellSizeMetres();
        require(maxXMetres == Math.rint(maxXMetres) && maxZMetres == Math.rint(maxZMetres),
                "native probe requires integer-metre physical bounds");
        int width = Math.toIntExact((long) maxXMetres);
        int depth = Math.toIntExact((long) maxZMetres);
        int count = Math.multiplyExact(width, depth);
        var beforeSamples = reference.sampleNativeFootprints(0, 0, width, depth);
        var afterSamples = glacier.sampleNativeFootprints(0, 0, width, depth);
        require(beforeSamples.supportMask().equals(afterSamples.supportMask())
                        && beforeSamples.supportMask().size() == count,
                "unit footprints cover exactly the shared PL support");

        BitSet bedrockCrossings = new BitSet(count);
        BitSet surfaceCrossings = new BitSet(count);
        BitSet bedrockAtLeastOneMetre = new BitSet(count);
        BitSet surfaceAtLeastOneMetre = new BitSet(count);
        int depositedColumns = 0;
        double sampledPositiveBulkDeposit = 0;
        double sampledPositiveSolidDeposit = 0;
        double minBedrockDelta = Double.POSITIVE_INFINITY;
        double maxBedrockDelta = Double.NEGATIVE_INFINITY;
        double minSurfaceDelta = Double.POSITIVE_INFINITY;
        double maxSurfaceDelta = Double.NEGATIVE_INFINITY;

        for (int z = 0; z < depth; z++) for (int x = 0; x < width; x++) {
            int index = z * width + x;
            var before = beforeSamples.at(x, z).column();
            var after = afterSamples.at(x, z).column();
            double bedrockDelta = after.bedrockYMetres() - before.bedrockYMetres();
            double surfaceDelta = after.surfaceYMetres() - before.surfaceYMetres();
            minBedrockDelta = Math.min(minBedrockDelta, bedrockDelta);
            maxBedrockDelta = Math.max(maxBedrockDelta, bedrockDelta);
            minSurfaceDelta = Math.min(minSurfaceDelta, surfaceDelta);
            maxSurfaceDelta = Math.max(maxSurfaceDelta, surfaceDelta);

            if (floor(after.bedrockYMetres()) != floor(before.bedrockYMetres())) bedrockCrossings.set(index);
            if (floor(after.surfaceYMetres()) != floor(before.surfaceYMetres())) surfaceCrossings.set(index);
            if (Math.abs(bedrockDelta) >= 1) bedrockAtLeastOneMetre.set(index);
            if (Math.abs(surfaceDelta) >= 1) surfaceAtLeastOneMetre.set(index);

            double depositedBulk = after.bulkSedimentThicknessMetres() - before.bulkSedimentThicknessMetres();
            double depositedSolid = after.solidPerAreaMetres() - before.solidPerAreaMetres();
            if (depositedSolid > 1e-12) {
                depositedColumns++;
                sampledPositiveBulkDeposit += depositedBulk;
                sampledPositiveSolidDeposit += depositedSolid;
            }
        }

        var ledger = first.glacier().solidBalance();
        double transferDeposit = first.glacier().transfers().stream()
                .filter(t -> t.kind() == SparseGlacialHistory.TransferKind.DEBRIS_DEPOSITION)
                .mapToDouble(SparseGlacialHistory.Transfer::solidCubicMetres).sum();
        require(ledger.detachedRockCubicMetres() > 0, "executed glacier detached actual bedrock");
        require(ledger.depositedCubicMetres() > 0, "retreat deposited funded glacier debris");
        require(close(ledger.depositedCubicMetres(), transferDeposit),
                "deposition transfer ledger equals the executed solid balance");
        require(Math.abs(ledger.residualCubicMetres()) <= BALANCE_TOLERANCE,
                "glacial solid ledger closes");

        Components bedrockCrossingComponents = components(bedrockCrossings, width, depth);
        Components surfaceCrossingComponents = components(surfaceCrossings, width, depth);
        Components meaningfulBedrockComponents = components(bedrockAtLeastOneMetre, width, depth);
        Components meaningfulSurfaceComponents = components(surfaceAtLeastOneMetre, width, depth);

        // A native integration is a GO only when at least one connected one-metre
        // physical bedrock change survives quantization. Sub-metre floor crossings
        // are reported separately and are not promoted to a meaningful landform.
        boolean nativeIntegrationGo = !bedrockAtLeastOneMetre.isEmpty()
                && meaningfulBedrockComponents.largest() >= 2;
        System.out.println("V5_S2_NATIVE_RESOLUTION"
                + " fingerprint=" + first.fingerprint()
                + " support=" + width + "x" + depth
                + " samples=" + count
                + " bedrock_delta_m=[" + minBedrockDelta + "," + maxBedrockDelta + "]"
                + " surface_delta_m=[" + minSurfaceDelta + "," + maxSurfaceDelta + "]"
                + " bedrock_floor_crossings=" + bedrockCrossings.cardinality()
                + " bedrock_ge1m=" + bedrockAtLeastOneMetre.cardinality()
                + " bedrock_components_4n=" + bedrockCrossingComponents.count()
                + " bedrock_largest_4n=" + bedrockCrossingComponents.largest()
                + " bedrock_ge1m_components_4n=" + meaningfulBedrockComponents.count()
                + " bedrock_ge1m_largest_4n=" + meaningfulBedrockComponents.largest()
                + " surface_floor_crossings=" + surfaceCrossings.cardinality()
                + " surface_ge1m=" + surfaceAtLeastOneMetre.cardinality()
                + " surface_components_4n=" + surfaceCrossingComponents.count()
                + " surface_largest_4n=" + surfaceCrossingComponents.largest()
                + " surface_ge1m_components_4n=" + meaningfulSurfaceComponents.count()
                + " surface_ge1m_largest_4n=" + meaningfulSurfaceComponents.largest()
                + " deposited_columns=" + depositedColumns
                + " sampled_positive_bulk_deposit_m3=" + sampledPositiveBulkDeposit
                + " sampled_positive_solid_deposit_m3=" + sampledPositiveSolidDeposit
                + " funded_deposited_solid_m3=" + ledger.depositedCubicMetres()
                + " detached_bedrock_solid_m3=" + ledger.detachedRockCubicMetres()
                + " solid_residual_m3=" + ledger.residualCubicMetres()
                + " native_integration=" + (nativeIntegrationGo ? "GO" : "NO_GO"));
    }

    private static Components components(BitSet cells, int width, int depth) {
        BitSet remaining = (BitSet) cells.clone();
        int largest = 0;
        int count = 0;
        var queue = new ArrayDeque<Integer>();
        while (!remaining.isEmpty()) {
            count++;
            int start = remaining.nextSetBit(0);
            remaining.clear(start);
            queue.addLast(start);
            int size = 0;
            while (!queue.isEmpty()) {
                int cell = queue.removeFirst();
                size++;
                int x = cell % width;
                int z = cell / width;
                visit(cell - 1, x > 0, remaining, queue);
                visit(cell + 1, x + 1 < width, remaining, queue);
                visit(cell - width, z > 0, remaining, queue);
                visit(cell + width, z + 1 < depth, remaining, queue);
            }
            largest = Math.max(largest, size);
        }
        return new Components(count, largest);
    }

    private record Components(int count, int largest) {}

    private static void visit(int candidate, boolean inBounds, BitSet remaining, ArrayDeque<Integer> queue) {
        if (inBounds && remaining.get(candidate)) {
            remaining.clear(candidate);
            queue.addLast(candidate);
        }
    }

    private static long floor(double value) { return (long) Math.floor(value); }
    private static boolean close(double actual, double expected) {
        return Math.abs(actual - expected) <= BALANCE_TOLERANCE
                + 1e-10 * Math.max(Math.abs(actual), Math.abs(expected));
    }
    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
