package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import static com.geolab.worldgen.natural.SparseGlacialHistory.*;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryMode;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryPort;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Context;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Endpoint;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;

/** Isolated face-condition checks; no lateral stress or moving-domain claim. */
public final class SparseGlacialLandMarginTest {
    private static final String EVIDENCE = "hypothesis-only:explicit-land-obstacle-test";
    private static final Physics PHYSICS = physics(.3);
    private static final Parameters PARAMETERS = new Parameters(2.4e-24, 1e-17, 0);
    private static int checks;

    public static void main(String[] args) {
        contract();
        blockingAndUnchangedBounds();
        evolvingOvertopping();
        gentleFaceCompatibility();
        System.out.println("SPARSE_GLACIAL_LAND_MARGIN_OK checks=" + checks);
    }

    private static void contract() {
        IceBoundary boundary = IceBoundary.iceFreeLandMargin("west", 150, 100, EVIDENCE);
        check(boundary.mode() == IceBoundaryMode.ICE_FREE_LAND_MARGIN
                        && boundary.allowIceAndDebrisExport(), "explicit mode authorizes accounted export");
        check(boundary.sourceIceCubicMetres() == 0 && boundary.deliveryIceCubicMetresPerYear() == 0,
                "land margin has no imported stock or delivery");
        rejects(() -> IceBoundary.iceFreeLandMargin("west", 150, 0, EVIDENCE), "positive width required");
        rejects(() -> new IceBoundary("west", IceBoundaryMode.ICE_FREE_LAND_MARGIN,
                EVIDENCE, 150, 100, 1, 1, true), "import cannot be enabled");
        rejects(() -> new IceBoundary("west", IceBoundaryMode.ICE_FREE_LAND_MARGIN,
                EVIDENCE, 150, 100, 0, 0, false), "defining downhill export cannot be disabled");
        Mesh mesh = mesh(150, 0);
        var wrong = new ArrayList<>(boundaries(mesh, IceBoundaryMode.ICE_FREE_LAND_MARGIN));
        IceBoundary first = wrong.get(0);
        wrong.set(0, IceBoundary.iceFreeLandMargin(first.portId(), Math.nextUp(150.0), 100, EVIDENCE));
        rejects(() -> evolve(mesh, plan(mesh, 1, PHYSICS, wrong, List.of(epoch("cold", .25)))),
                "even one ULP of exterior bare-bed mismatch rejects");
    }

    private static void blockingAndUnchangedBounds() {
        Mesh high = mesh(150, 0);
        Result blocked = run(high, 1, PHYSICS, IceBoundaryMode.ICE_FREE_LAND_MARGIN, List.of(epoch("cold", 1)));
        complete(blocked);
        check(blocked.nodes().equals(blocked.initialNodes()) && blocked.transfers().isEmpty(),
                "all four high exterior rock faces block without invented motion or import");
        refused(run(high, 1, PHYSICS, IceBoundaryMode.ICE_FREE_MARGIN, List.of(epoch("cold", 1))),
                "legacy strict mode still rejects the high absolute exterior slope");
        refused(run(mesh(50, 0), 1, PHYSICS, IceBoundaryMode.ICE_FREE_LAND_MARGIN,
                List.of(epoch("cold", 1))), "outward downhill slope still obeys .3 bound");
        refused(run(high, 10.01, PHYSICS, IceBoundaryMode.ICE_FREE_LAND_MARGIN,
                List.of(epoch("cold", 1))), "blocked high rock cannot bypass .1 thickness/distance bound");
        Result equal = run(mesh(101, 0), 1, PHYSICS, IceBoundaryMode.ICE_FREE_LAND_MARGIN,
                List.of(epoch("cold", .25)));
        complete(equal);
        check(equal.iceBalance().exportedIceCubicMetres() == 0,
                "exterior bed exactly at current ice surface is blocking");
    }

    private static void evolvingOvertopping() {
        Mesh accumulating = mesh(100.5, .2);
        List<Epoch> epochs = List.of(epoch("below-rock", 2), epoch("overtop", 2));
        Result result = run(accumulating, 0, PHYSICS, IceBoundaryMode.ICE_FREE_LAND_MARGIN, epochs);
        complete(result);
        check(result.history().get(0).after().get(0).iceSurfaceYMetres() < 100.5,
                "first cold interval leaves the rock obstacle above ice");
        check(result.transfers().stream().noneMatch(t -> t.epochId().equals("below-rock")
                        && t.kind() == TransferKind.ICE_EXPORT), "still-blocked interval exports no ice");
        check(result.transfers().stream().anyMatch(t -> t.epochId().equals("overtop")
                        && t.kind() == TransferKind.ICE_EXPORT && t.iceCubicMetres() > 0),
                "accumulation exposes downhill export through the same frozen bare-bed datum");
        check(result.node("cell").iceSurfaceYMetres() > 100.5, "actual current ice overtops static exterior rock");
        // A stricter supported slope isolates post-overtopping slope validation from the aspect bound.
        Result restricted = run(accumulating, 0, physics(.001), IceBoundaryMode.ICE_FREE_LAND_MARGIN, epochs);
        refused(restricted, "newly exposed evolving face is checked against its declared slope limit");
        check(restricted.acceptedSteps() > 0 && restricted.node("cell").iceThicknessMetres() < 10,
                "failure occurs after supported accumulation, before the unchanged aspect limit");
    }

    private static void gentleFaceCompatibility() {
        Mesh mesh = mesh(95, 0);
        List<Epoch> epochs = List.of(epoch("gentle", 1));
        Result strict = run(mesh, 1, PHYSICS, IceBoundaryMode.ICE_FREE_MARGIN, epochs);
        Result land = run(mesh, 1, PHYSICS, IceBoundaryMode.ICE_FREE_LAND_MARGIN, epochs);
        complete(strict); complete(land);
        check(strict.iceBalance().exportedIceCubicMetres() > 0, "gentle outward faces actually execute export");
        check(strict.nodes().equals(land.nodes()) && strict.transfers().equals(land.transfers())
                        && strict.iceBalance().equals(land.iceBalance())
                        && strict.solidBalance().equals(land.solidBalance()),
                "supported downhill case retains identical numeric state and transfers");
        check(!strict.fingerprint().equals(land.fingerprint()), "different physical hypotheses retain distinct fingerprints");
    }

    private static Mesh mesh(double outsideBed, double precipitation) {
        var inert = new SparseLandscapeEvolution.Parameters(0, 0, 0, 0);
        Node node = new Node("cell", 0, 0, 10000, 100, 0, .35, precipitation, 0, inert);
        var ports = new ArrayList<BoundaryPort>();
        String[] ids = {"west", "east", "north", "south"};
        int[][] offsets = {{-100, 0}, {100, 0}, {0, -100}, {0, 100}};
        for (int i = 0; i < ids.length; i++)
            ports.add(new BoundaryPort(ids[i], "contract", EVIDENCE, node.endpoint(),
                    new Endpoint("outside-" + ids[i], offsets[i][0], offsets[i][1]),
                    BoundaryMode.NO_FLUX, outsideBed, 0, false, false, 0, 0, 0));
        return new Mesh(new Context("parent", "host", "history", "contract", TallWorldSpec.scientificBareRock()),
                List.of(node), List.of(), Set.of("cell"), ports, "surveyed-disjoint-cell", true,
                "all-four-exterior-faces-explicit");
    }

    private static List<IceBoundary> boundaries(Mesh mesh, IceBoundaryMode mode) {
        return mesh.ports().stream().map(p -> mode == IceBoundaryMode.ICE_FREE_LAND_MARGIN
                ? IceBoundary.iceFreeLandMargin(p.id(), p.externalSurfaceYMetres(), 100, EVIDENCE)
                : IceBoundary.iceFreeMargin(p.id(), p.externalSurfaceYMetres(), 100, EVIDENCE)).toList();
    }

    private static Result run(Mesh mesh, double ice, Physics physics, IceBoundaryMode mode, List<Epoch> epochs) {
        return evolve(mesh, plan(mesh, ice, physics, boundaries(mesh, mode), epochs));
    }

    private static Plan plan(Mesh mesh, double ice, Physics physics, List<IceBoundary> boundaries, List<Epoch> epochs) {
        return new Plan(new InitialConditions(mesh.fingerprint(), EVIDENCE,
                List.of(new Cell("cell", ice, 1, PARAMETERS, EVIDENCE))), physics, boundaries, epochs,
                new Limits(1, 4, 64, 10000, .25, 1e-8, .2, 1e-10));
    }

    private static Physics physics(double slope) {
        return new Physics(917, 1000, 9.81, slope, .1,
                "hypothesis-only:grounded-isothermal-small-aspect", "hypothesis-only:ablation-settlement");
    }

    private static Epoch epoch(String id, double years) {
        return new Epoch(id, years, new Climate(-5, 100, 0, 1, 0, 2, 0, .8, EVIDENCE));
    }

    private static void complete(Result result) {
        check(result.status() == Status.COMPLETE, "expected complete: " + result.detail());
        check(Math.abs(result.iceBalance().residualIceCubicMetres()) < 1e-7, "ice budget closes");
    }

    private static void refused(Result result, String message) {
        check(result.status() == Status.UNKNOWN
                && result.unknownReason() == UnknownReason.SHALLOW_ICE_SUPPORT_EXCEEDED,
                message + ": " + result.status() + " " + result.detail());
    }

    private static void rejects(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError(message);
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
