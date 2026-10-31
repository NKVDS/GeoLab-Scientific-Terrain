package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseLandscapeEvolution.*;

/** Edge-only schedule and solver rollback fixtures. */
public final class SparseTalusAlternatingScanTest {
    private SparseTalusAlternatingScanTest() {}
    public static void main(String[] args) {
        Mesh mesh = chain(0, 100, 0, 0);
        var model = SparseTalusRelaxation.alternatingEdges(mesh, .7, 1e-7, 256, "closed");
        check(!model.fingerprint().equals(new SparseTalusRelaxation(mesh, .7, 1e-7, 256, "closed").fingerprint()), "identity");
        double[] rock = {0, 0, 0}, solid = {7500, 0, 0}, replay = solid.clone();
        var visits = new java.util.ArrayList<double[]>();
        var moves = model.relax(mesh, rock, solid, () -> visits.add(solid.clone()));
        check(visits.size() >= 4 && java.util.Arrays.equals(visits.get(2), visits.get(3)),
                "second sweep first revisits the already settled bc edge in reverse order");
        double[] legacyStock = {7500, 0, 0};
        var legacyVisits = new java.util.ArrayList<double[]>();
        new SparseTalusRelaxation(mesh, .7, 1e-7, 256, "closed").relax(mesh, rock, legacyStock,
                () -> legacyVisits.add(legacyStock.clone()));
        check(!java.util.Arrays.equals(legacyVisits.get(2), legacyVisits.get(3)),
                "legacy second sweep still begins at ab");
        int[] singleSweepVisits = {0};
        try {
            SparseTalusRelaxation.alternatingEdges(mesh, .7, 1e-7, 1, "closed")
                    .relax(mesh, rock, new double[]{7500, 0, 0}, () -> singleSweepVisits[0]++);
            throw new AssertionError("one sweep must remain unresolved");
        } catch (SparseTalusRelaxation.Exhausted expected) {
            check(singleSweepVisits[0] == 3,
                    "one sweep visits two edges once, then final stability check rejects the first edge");
        }
        for (var move : moves) {
            check(replay[move.donor()] >= move.solidCubicMetres(), "funded move");
            replay[move.donor()] -= move.solidCubicMetres(); replay[move.receiver()] += move.solidCubicMetres();
        }
        for (int i = 0; i < 3; i++) check(solid[i] == replay[i] && solid[i] >= 0 && rock[i] == 0, "replay and rock");
        check(Math.abs(solid[0] + solid[1] + solid[2] - 7500) < 1e-8, "solid conservation");
        Mesh veneer = chain(50, .01, 0, 0);
        double[] thin = {.75, 0, 0};
        SparseTalusRelaxation.alternatingEdges(veneer, .7, 1e-7, 256, "closed").relax(veneer,
                new double[]{50, 0, 0}, thin, () -> {});
        check(thin[0] == 0, "finite donor depletion");
        double[] dust = {75e-8, 0, 0};
        check(SparseTalusRelaxation.alternatingEdges(veneer, .7, 1e-7, 256, "closed")
                .relax(veneer, new double[]{50, 0, 0}, dust, () -> {}).isEmpty() && dust[0] == 75e-8, "veneer retained");
        Plan normal = plan(100000), low = plan(1);
        Result failedWork = evolveWithTalus(mesh, low, model);
        check(failedWork.status() == Status.UNKNOWN && failedWork.unknownReason() == UnknownReason.WORK_EXHAUSTED
                && failedWork.nodes().equals(failedWork.initialNodes()) && failedWork.transfers().isEmpty(), "work rollback");
        Result failedSweep = evolveWithTalus(mesh, normal,
                SparseTalusRelaxation.alternatingEdges(mesh, .7, 1e-7, 1, "closed"));
        check(failedSweep.status() == Status.UNKNOWN && failedSweep.unknownReason() == UnknownReason.STEP_EXHAUSTED
                && failedSweep.nodes().equals(failedSweep.initialNodes()) && failedSweep.transfers().isEmpty(), "sweep rollback");
        System.out.println("ALTERNATING_TALUS_TEST_OK");
    }
    private static Mesh chain(double rock, double sediment, double bSediment, double cSediment) {
        var p = new Parameters(0, 0, 0, 0);
        var nodes = List.of(new Node("a", 0, 0, 100, rock, sediment, .25, 0, 1, p),
                new Node("b", 10, 0, 100, 0, bSediment, .5, 0, 1, p),
                new Node("c", 20, 0, 200, 0, cSediment, .2, 0, 1, p));
        return new Mesh(new Context("parent", "host", "history", "ports", TallWorldSpec.scientificBareRock()), nodes,
                List.of(new Edge("ab", "a", "b", 10, 10), new Edge("bc", "b", "c", 10, 10)),
                Set.of(), List.of(), "areas", true, "closed");
    }
    private static Plan plan(long work) {
        return new Plan(List.of(new Epoch("gravity", 1, 0, Set.of(SparseLandscapeEvolution.Process.TALUS_RELAXATION))),
                new Limits(100, 100, 10, work, 1, 1e-8, .2, 1e-10));
    }
    private static void check(boolean value, String message) { if (!value) throw new AssertionError(message); }
}
