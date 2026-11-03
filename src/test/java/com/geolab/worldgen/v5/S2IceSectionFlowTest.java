package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;

public final class S2IceSectionFlowTest {
    private static final double A = 2.4e-24;
    private static final double FORCING = 100;
    private static final double TOLERANCE = 1e-5;
    private static int checks;

    public static void main(String[] args) {
        slabRefinement();
        slidingResistance();
        allUnlockedSliding();
        rotatedBoundary();
        zeroForcing();
        boundedRefusals();
        invalidBedEdge();
        System.out.println("S2IceSectionFlowTest checks=" + checks);
    }

    private static void slabRefinement() {
        double reference = S2GlenShear.slab(A, FORCING, 100, 0, 100).totalSpeedMetresPerSecond();
        var coarsePlan = rectangle(1, 4, true, false, 0, FORCING);
        var finePlan = rectangle(1, 8, true, false, 0, FORCING);
        var coarse = S2IceSectionFlow.solve(coarsePlan, () -> false);
        var fine = S2IceSectionFlow.solve(finePlan, () -> false);
        complete(coarsePlan, coarse);
        complete(finePlan, fine);
        double coarseError = Math.abs(topMean(coarse, 1, 4) - reference) / reference;
        double fineError = Math.abs(topMean(fine, 1, 8) - reference) / reference;
        // Natural lateral boundaries model the no-sidewall-drag slab reference.
        // Triangular linear elements approximate the cubic shear gradient.
        check(coarseError < .3, "coarse strip approaches slab: error=" + coarseError);
        check(fineError < .2, "fine strip approaches slab: error=" + fineError);
        check(fineError < coarseError, "vertical refinement reduces slab speed error");
    }

    private static void slidingResistance() {
        var lowPlan = rectangle(4, 4, false, true, 1e11, FORCING);
        var highPlan = rectangle(4, 4, false, true, 1e12, FORCING);
        var low = S2IceSectionFlow.solve(lowPlan, () -> false);
        var high = S2IceSectionFlow.solve(highPlan, () -> false);
        complete(lowPlan, low);
        complete(highPlan, high);
        double lowBasal = 0, highBasal = 0;
        for (int y = 1; y < 4; y++) {
            check(low.speedMetresPerSecond().get(y) > 0, "basal sliding away from locked corners");
            check(high.speedMetresPerSecond().get(y) > 0, "positive basal speed with stronger drag");
            lowBasal += low.speedMetresPerSecond().get(y);
            highBasal += high.speedMetresPerSecond().get(y);
        }
        check(highBasal < lowBasal, "increased beta reduces mean basal speed");
        check(low.slidingResistanceNewtonsPerMetre() > 0, "sliding bed carries resistance");
        check(low.lockedResistanceNewtonsPerMetre() > 0, "locked sidewalls carry resistance");
    }

    private static void zeroForcing() {
        var plan = rectangle(1, 4, true, false, 0, 0);
        var result = S2IceSectionFlow.solve(plan, () -> false);
        complete(plan, result);
        check(result.speedMetresPerSecond().stream().allMatch(u -> u == 0), "zero forcing gives exact zero speed");
        check(result.drivingNewtonsPerMetre() == 0 && result.slidingResistanceNewtonsPerMetre() == 0
                && result.lockedResistanceNewtonsPerMetre() == 0, "zero forcing gives exact zero force totals");
    }

    private static void allUnlockedSliding() {
        var plan = unlockedV(1e11, 1);
        check(plan.vertices().stream().noneMatch(S2IceSectionFlow.Vertex::locked),
                "V section has no locked nodes");
        var result = S2IceSectionFlow.solve(plan, () -> false);
        complete(plan, result);
        double basalSpeed = 25 / (1e11 * Math.sqrt(200));
        double stress = 5.0 / 6;
        double deformation = 5 * 2 * 1e-24 * (2 * stress * stress) * stress;
        double analyticTolerance = Math.max(4 * Math.ulp(basalSpeed), deformation * 1e-4);
        for (int i = 0; i < plan.vertices().size(); i++) {
            var vertex = plan.vertices().get(i);
            boolean top = vertex.zMetres() == 5 && vertex.yMetres() == 0;
            double expected = basalSpeed + (top ? deformation : 0);
            check(Math.abs(result.speedMetresPerSecond().get(i) - expected) <= analyticTolerance,
                    "unlocked V matches independent discrete sliding and deformation solution");
        }
        double bedForce = 0;
        for (var edge : plan.bedEdges()) {
            var a = plan.vertices().get(edge.a());
            var b = plan.vertices().get(edge.b());
            bedForce += Math.hypot(a.yMetres() - b.yMetres(), a.zMetres() - b.zMetres())
                    * edge.betaPascalSecondsPerMetre()
                    * (result.speedMetresPerSecond().get(edge.a())
                    + result.speedMetresPerSecond().get(edge.b())) / 2;
        }
        check(Math.abs(bedForce - 25) <= TOLERANCE * 25,
                "independent V bed traction balances 25 N/m body force");
        check(result.lockedResistanceNewtonsPerMetre() == 0, "unlocked V has no locked resistance");

        var translatedVertices = plan.vertices().stream().map(v -> new S2IceSectionFlow.Vertex(
                v.yMetres() + 1000, v.zMetres() + 2000, v.locked())).toList();
        var translated = new S2IceSectionFlow.Plan(translatedVertices, plan.triangles(), plan.bedEdges(),
                plan.glenA(), plan.forcingNewtonsPerCubicMetre(), plan.maximumSweeps(),
                plan.maximumElementVisits(), plan.relativeForceTolerance(), plan.supportEvidence());
        var translatedResult = S2IceSectionFlow.solve(translated, () -> false);
        complete(translated, translatedResult);

        int n = plan.vertices().size();
        var reversedVertices = new ArrayList<S2IceSectionFlow.Vertex>();
        for (int i = n - 1; i >= 0; i--) reversedVertices.add(plan.vertices().get(i));
        var reversedTriangles = plan.triangles().stream().map(t -> new S2IceSectionFlow.Triangle(
                n - 1 - t.a(), n - 1 - t.b(), n - 1 - t.c())).toList();
        var reversedEdges = plan.bedEdges().stream().map(e -> new S2IceSectionFlow.BedEdge(
                n - 1 - e.a(), n - 1 - e.b(), e.betaPascalSecondsPerMetre())).toList();
        var reversed = new S2IceSectionFlow.Plan(reversedVertices, reversedTriangles, reversedEdges,
                plan.glenA(), plan.forcingNewtonsPerCubicMetre(), plan.maximumSweeps(),
                plan.maximumElementVisits(), plan.relativeForceTolerance(), plan.supportEvidence());
        var reversedResult = S2IceSectionFlow.solve(reversed, () -> false);
        complete(reversed, reversedResult);
        double maxSpeed = result.speedMetresPerSecond().stream()
                .mapToDouble(Double::doubleValue).max().orElseThrow();
        for (int i = 0; i < n; i++) {
            check(Math.abs(result.speedMetresPerSecond().get(i)
                    - translatedResult.speedMetresPerSecond().get(i)) <= TOLERANCE * maxSpeed,
                    "translation preserves unlocked sliding speed");
            check(Math.abs(result.speedMetresPerSecond().get(i)
                    - reversedResult.speedMetresPerSecond().get(n - 1 - i)) <= TOLERANCE * maxSpeed,
                    "vertex reordering preserves unlocked sliding speed");
        }

        var tinyBeta = S2IceSectionFlow.solve(unlockedV(1e-20, 1), () -> false);
        check(tinyBeta.status() == S2IceSectionFlow.Status.UNSUPPORTED_RANGE,
                "tiny beta exceeds retained 1 m/s speed ceiling");
        check(tinyBeta.speedMetresPerSecond().isEmpty(), "unsupported sliding publishes no speeds");
        var zeroPlan = unlockedV(1e11, 0);
        var zero = S2IceSectionFlow.solve(zeroPlan, () -> false);
        complete(zeroPlan, zero);
        check(zero.speedMetresPerSecond().stream().allMatch(u -> u == 0),
                "zero forcing gives exact zero speed with all nodes unlocked");
        check(zero.drivingNewtonsPerMetre() == 0 && zero.slidingResistanceNewtonsPerMetre() == 0
                && zero.lockedResistanceNewtonsPerMetre() == 0,
                "zero forcing gives exact zero force totals with all nodes unlocked");
    }

    private static S2IceSectionFlow.Plan unlockedV(double beta, double forcing) {
        var mesh = S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-10.0, 0.0, 10.0), List.of(10.0, 0.0, 10.0), 5, false, beta,
                "Synthetic V section with explicit all-unlocked sliding bed", 1));
        return new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(), mesh.bedEdges(),
                1e-24, forcing, 10_000, 200_000_000L, TOLERANCE,
                "Synthetic V section with explicit all-unlocked sliding bed");
    }

    private static void rotatedBoundary() {
        var p=rectangle(2,2,false,true,1e11,FORCING);
        double angle=.61,c=Math.cos(angle),s=Math.sin(angle);
        var vertices=p.vertices().stream().map(v -> new S2IceSectionFlow.Vertex(
                c*v.yMetres()-s*v.zMetres(),s*v.yMetres()+c*v.zMetres(),v.locked())).toList();
        var rotated=new S2IceSectionFlow.Plan(vertices,p.triangles(),p.bedEdges(),A,FORCING,
                10000,200_000_000L,TOLERANCE,"Coordinate rotation of same physical section");
        var a=S2IceSectionFlow.solve(p,()->false);
        var b=S2IceSectionFlow.solve(rotated,()->false);
        complete(p,a);complete(rotated,b);
        double max=a.speedMetresPerSecond().stream().mapToDouble(Double::doubleValue).max().orElseThrow();
        for(int i=0;i<vertices.size();i++) check(Math.abs(a.speedMetresPerSecond().get(i)
                -b.speedMetresPerSecond().get(i))<max*1e-4,"rotation preserves flow with inclined bed");
        double bedForce=0;
        for(var e:rotated.bedEdges()) {
            var va=vertices.get(e.a());var vb=vertices.get(e.b());
            double length=Math.hypot(va.yMetres()-vb.yMetres(),va.zMetres()-vb.zMetres());
            bedForce+=length*e.betaPascalSecondsPerMetre()
                    *(b.speedMetresPerSecond().get(e.a())+b.speedMetresPerSecond().get(e.b()))/2;
        }
        check(Math.abs(bedForce-b.slidingResistanceNewtonsPerMetre())<1e-9*Math.max(1,bedForce),
                "bed resistance integrates actual inclined edge length");
        check(Math.abs(bedForce+b.lockedResistanceNewtonsPerMetre()-FORCING*100*100)
                <TOLERANCE*FORCING*100*100,"independent rectangle body-force balance");
        System.out.println("section rotated residual="+b.relativeLocalResidual()
                +" force imbalance="+b.relativeForceImbalance()+" sweeps="+b.sweeps());
    }

    private static void boundedRefusals() {
        var plan = rectangle(1, 4, true, false, 0, FORCING);
        var tiny = new S2IceSectionFlow.Plan(plan.vertices(), plan.triangles(), plan.bedEdges(), A,
                FORCING, 10_000, 1, TOLERANCE, plan.supportEvidence());
        var budget = S2IceSectionFlow.solve(tiny, () -> false);
        check(budget.status() == S2IceSectionFlow.Status.WORK_BUDGET, "work budget is explicit");
        check(budget.speedMetresPerSecond().isEmpty(), "work budget does not publish partial speeds");
        var cancelled = S2IceSectionFlow.solve(plan, () -> true);
        check(cancelled.status() == S2IceSectionFlow.Status.CANCELLED, "cancellation is explicit");
        check(cancelled.speedMetresPerSecond().isEmpty(), "cancellation does not publish partial speeds");
    }

    private static void invalidBedEdge() {
        var plan = rectangle(1, 4, true, false, 0, FORCING);
        // The first rectangle's diagonal is shared by two triangles, not exterior bed.
        var invalid = new S2IceSectionFlow.Plan(plan.vertices(), plan.triangles(),
                List.of(new S2IceSectionFlow.BedEdge(0, 3, 1e11)), A, FORCING,
                10_000, 200_000_000L, TOLERANCE, plan.supportEvidence());
        try {
            S2IceSectionFlow.solve(invalid, () -> false);
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError("interior edge accepted as sliding bed");
    }

    private static S2IceSectionFlow.Plan rectangle(int ny, int nz, boolean lockBottom,
                                                  boolean lockSides, double beta, double forcing) {
        var vertices = new ArrayList<S2IceSectionFlow.Vertex>();
        var triangles = new ArrayList<S2IceSectionFlow.Triangle>();
        var bed = new ArrayList<S2IceSectionFlow.BedEdge>();
        for (int z = 0; z <= nz; z++) {
            for (int y = 0; y <= ny; y++) {
                vertices.add(new S2IceSectionFlow.Vertex(100.0 * y / ny, 100.0 * z / nz,
                        (lockBottom && z == 0) || (lockSides && (y == 0 || y == ny))));
            }
        }
        for (int z = 0; z < nz; z++) {
            for (int y = 0; y < ny; y++) {
                int a = z * (ny + 1) + y, b = a + 1, d = a + ny + 1, c = d + 1;
                triangles.add(new S2IceSectionFlow.Triangle(a, b, c));
                triangles.add(new S2IceSectionFlow.Triangle(a, c, d));
            }
        }
        if (beta > 0) {
            for (int y = 0; y < ny; y++) bed.add(new S2IceSectionFlow.BedEdge(y, y + 1, beta));
        }
        return new S2IceSectionFlow.Plan(vertices, triangles, bed, A, forcing, 10_000,
                200_000_000L, TOLERANCE, "Synthetic 100 m section; explicit geometry and boundary conditions");
    }

    private static void complete(S2IceSectionFlow.Plan plan, S2IceSectionFlow.Result result) {
        check(result.status() == S2IceSectionFlow.Status.COMPLETE, "complete section: " + result.status());
        check(result.speedMetresPerSecond().size() == plan.vertices().size(), "complete speed vector");
        check(result.relativeLocalResidual() <= TOLERANCE, "local force residual");
        check(result.relativeForceImbalance() <= TOLERANCE, "global force balance");
        for (int i = 0; i < plan.vertices().size(); i++) {
            double speed = result.speedMetresPerSecond().get(i);
            check(Double.isFinite(speed) && speed >= 0, "finite nonnegative speed");
            if (plan.vertices().get(i).locked()) check(speed == 0, "locked node is exactly stationary");
        }
    }

    private static double topMean(S2IceSectionFlow.Result result, int ny, int nz) {
        double sum = 0;
        for (int y = 0; y <= ny; y++) sum += result.speedMetresPerSecond().get(nz * (ny + 1) + y);
        return sum / (ny + 1);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
