package com.geolab.worldgen.v5.dag.ops;

import java.util.Arrays;
import java.util.BitSet;

final class CirqueDrainageBasinsTest {
    private static final int SIDE = 31, CENTRE = SIDE / 2;
    private static final int OUTLET = node(0, 4);

    public static void main(String[] args) { verify(); }

    static void verify() {
        for (boolean lip : new boolean[]{false, true}) {
            var bed = terrain(4, lip);
            var drainage = new CirqueDrainageBasins(SIDE, 24, bed);
            var basin = drainage.measure(OUTLET);
            require(basin != null && basin.floor().get(node(0, 0))
                    && basin.floor().get(node(-3, -3)) && basin.floor().get(node(3, -3)),
                    "the opening must drain a broad floor bounded by two walls and a headwall, lip=" + lip);
            require(drainage.measure(node(3, -3)) == null, "a point within the floor is not an opening");
            var ice = new BitSet();
            ice.set(node(0, 0));
            ice.set(node(0, 1));
            ice.set(node(3, -3));
            require(!drainage.occupiedFloorBelow(node(0, 0), basin, ice),
                    "two points and a disconnected ice patch are insufficient");
            ice.set(node(0, 2));
            require(drainage.occupiedFloorBelow(node(0, 0), basin, ice),
                    "three connected transported-ice nodes do support a wall foot");
            require(drainage.routingElevation(node(0, 0)) >= bed[node(0, 0)], "routing is unmodified or across a sill");
            if (lip) require(drainage.routingElevation(node(0, 0)) == bed[OUTLET] && bed[node(0, 0)] == 100,
                    "route across an actual lip without raising the input floor");
            int i = node(0, 0);
            for (int count = 0; i != OUTLET && count < bed.length; count++) {
                i = drainage.downstream(i);
                if (i < 0) break;
            }
            require(i == OUTLET, "the floor drains through the observed opening");
            verifyPhaseFlow(drainage, basin);
        }
        require(new CirqueDrainageBasins(SIDE, 24, terrain(0, false)).measure(OUTLET) == null,
                "a narrow fluvial gully with steep sides is not a broad cirque floor");
        verifyIndependentSources();
        System.out.println("CIRQUE_DRAINAGE_BASINS_OK open=1 lipped=1 gully_rejected=1 independent_sources=4 phase_flow=1");
    }

    private static void verifyPhaseFlow(CirqueDrainageBasins drainage, CirqueDrainageBasins.Basin basin) {
        int toe = node(0, 0), sideStep = node(1, 0), deep = node(1, -1), stage = 7;
        require(basin.floor().get(toe) && basin.floor().get(sideStep) && basin.floor().get(deep),
                "phase test requires three cells on the same broad floor");
        require(drainage.downstream(sideStep) != deep, "test ice link must differ from dry bed drainage");
        var evidence = new CirqueFlowEvidence(SIDE * SIDE);
        evidence.wallStages()[8 * toe + 6] = (byte) (1 << stage);
        evidence.flow()[toe] = 1 << (4 * stage);
        evidence.flow()[sideStep] = 1 << (4 * stage + 3);
        int wallStages = evidence.wallStages(toe, 0, -1);
        require(drainage.reachedByIce(toe, basin, wallStages, evidence.flow()),
                "directional ice path on the cirque floor need not follow water drainage");
        require(!drainage.reachedByIce(toe, basin, 1, evidence.flow()),
                "ice from an unrelated phase cannot explain the wall");
        evidence.flow()[sideStep] = 1 << (4 * (stage - 1) + 3);
        require(!drainage.reachedByIce(toe, basin, wallStages, evidence.flow()),
                "directions in separate phases cannot be stitched into a path");
        evidence.flow()[deep] = 1 << (4 * stage + 1);
        require(!drainage.reachedByIce(toe, basin, wallStages, evidence.flow()),
                "a reverse edge is not flow from the wall into the floor");
    }

    private static void verifyIndependentSources() {
        int radius = CirqueSummitSources.supportRadius(CirqueSummitSources.SourceMode.DRAINAGE_BASINS);
        int side = 2 * radius + 1, centre = radius * (side + 1), count = side * side;
        double[] surface = new double[count], flow = new double[count], cuts = new double[count];
        double[] empty = new double[count], receipts = new double[count * 8];
        var evidence = new CirqueFlowEvidence(count);
        Arrays.fill(surface, 30);
        for (int z = -radius; z <= radius; z++) for (int x = -radius; x <= radius; x++) {
            int out = Math.max(Math.abs(x), Math.abs(z)), cross = Math.min(Math.abs(x), Math.abs(z));
            int node = centre + z * side + x;
            if (out < 15) {
                surface[node] = 100 - .7 * (out - 11)
                        + 22 * (Math.max(0, cross - 4) + Math.max(0, 6 - out));
                if (out >= 6 && cross <= 4) flow[node] = 10;
            } else if (cross <= 9) {
                surface[node] = (out == 15 ? 96 : 90 - 2 * (out - 16)) + 22 * cross;
            }
        }
        surface[centre] += 100;
        int[] steps = {1, side, -1, -side}, back = {4, 6, 0, 2};
        for (int i = 0; i < steps.length; i++) {
            int step = steps[i], across = (i % 2 == 0 ? side : 1);
            for (int offset : new int[]{0, across}) {
                receipts[8 * (centre + 6 * step + offset) + back[i]] = 2;
                cuts[centre + 5 * step + offset] = 2;
                evidence.wallStages()[8 * (centre + 6 * step + offset) + back[i]] = 1;
                for (int k = 6; k < 10; k++) evidence.flow()[centre + k * step + offset] |= 1 << i;
            }
        }
        var input = new CirqueWallHistory.Input(side, surface, empty, empty, empty, empty, empty, null);
        var result = new CirqueWallHistory.Result(cuts, empty, empty, empty, flow, empty, empty,
                receipts, new int[count], new int[count], empty, empty, evidence);
        var window = new SeededCirqueHistory.Window(-radius, -radius, input, result);
        var walls = CirqueSummitSources.basinWalls(window, radius, radius);
        require(walls.size() == 4 && CirqueSummitSources.enclosingFaces(walls).size() == 4,
                "eight credited faces of four cirques must count as four enclosing sources, got " + walls);
        var phaseWalls = CirqueSummitSources.faces(window, radius, radius, CirqueSummitSources.SourceMode.PHASE_FLOW_BASINS);
        require(phaseWalls.equals(walls), "same-phase ice links must also recover four independent sources, got " + phaseWalls);
        var fine = new CirquePeakAnchors.Anchor(0,0,-8,4,surface[centre] + 7);
        var fineWalls = CirqueSummitSources.finePeakFaces(window, fine, null);
        require(fineWalls.size() == 4 && CirqueSummitSources.enclosingFaces(fineWalls).size() == 4,
                "an off-grid peak must be enclosed by the same four independent sources");
        for (var face : fineWalls) require(face.angle() == Math.atan2(face.toeZ() - 4, face.toeX() + 8),
                "source azimuth must use the fine crest, not its process cell");
        Arrays.fill(evidence.wallStages(), (byte) 2);
        require(CirqueSummitSources.faces(window, radius, radius, CirqueSummitSources.SourceMode.PHASE_FLOW_BASINS).isEmpty(),
                "geometric proximity and ice from a different phase cannot replace wall evidence");
        require(CirqueSummitSources.finePeakFaces(window, fine, null).isEmpty(),
                "fine crest selection must not bypass the same-phase evidence gate");
        Arrays.fill(flow, 0);
        require(CirqueSummitSources.basinWalls(window, radius, radius).isEmpty(),
                "the same geometry without ice flow cannot be classified as a glacial source");
    }

    private static double[] terrain(int halfWidth, boolean lip) {
        double[] surface = new double[SIDE * SIDE];
        for (int z = -CENTRE; z <= CENTRE; z++) for (int x = -CENTRE; x <= CENTRE; x++) {
            double y;
            if (z < -10 || Math.abs(x) > 9) y = 30;
            else if (z >= 4)
                y = (z == 4 ? (lip ? 104 : 96) : 90 - 2 * (z - 5)) + 22 * Math.abs(x);
            else y = (lip ? 100 : 100 - .7 * z)
                    + 22 * (Math.max(0, Math.abs(x) - halfWidth) + Math.max(0, -5 - z));
            surface[node(x, z)] = y;
        }
        return surface;
    }

    private static int node(int x, int z) { return (z + CENTRE) * SIDE + x + CENTRE; }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
