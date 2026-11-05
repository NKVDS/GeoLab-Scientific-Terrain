package com.geolab.worldgen.v5;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CancellationException;

public final class S2IceBedEvolutionTest {
    private static final double BETA = 1e8;
    private static final double FORCING = 25;
    private static final double TOLERANCE = 1e-5;
    private static int checks;

    public static void main(String[] args) {
        coupledFiniteVolumeUpdate();
        zeroFlowIdentity();
        mirroredSection();
        cancellationRetryAndFrozenSource();
        mismatchedGeometryRejected();
        unrepresentableTinyLoweringRejected();
        scenarioIntegration();
        System.out.println("S2IceBedEvolutionTest checks=" + checks);
    }

    private static void coupledFiniteVolumeUpdate() {
        var fixture = fixture(false);
        var result = S2IceBedEvolution.advance(fixture.input(), () -> false);
        check(result.cells().size() == fixture.mesh().bedEdges().size(), "one cell per real bed edge");
        check(result.nodes().size() == result.cells().size() + 1, "one shared node more than bed cells");
        check(result.ledger().solidBalance().depositedCubicMetres() > 0,
                "detached rock deposition remains explicit in ledger");

        double independentlyIntegrated = 0;
        double sourceTotal = 0;
        boolean redistributedAcrossCellLimits = false;
        double[] expectedDualWidths = new double[result.nodes().size()];
        double[] expectedAssigned = new double[result.nodes().size()];
        for (int i = 0; i < result.cells().size(); i++) {
            var cell = result.cells().get(i);
            var balance = result.ledger().edges().get(i);
            double width = cell.rightMetres() - cell.leftMetres();
            double leftDrop = cell.initialLeftBedMetres() - cell.finalLeftBedMetres();
            double rightDrop = cell.initialRightBedMetres() - cell.finalRightBedMetres();
            check(width > 0, "positive horizontal finite-volume footprint");
            near(cell.meanVerticalLoweringMetres(), (leftDrop + rightDrop) / 2,
                    "cell mean lowering comes from its two shared nodal limits");
            near(cell.sourceDetachedCubicMetres(), balance.detachedCubicMetres(),
                    "cell retains its source ledger volume");
            near(cell.sourceDetachedCubicMetres(), fixture.stocks().get(i),
                    "finite inventory stock-limits each real edge to known volume");
            double reconstructedCell = width * (leftDrop + rightDrop) / 2;
            near(cell.geometryRemovedCubicMetres(), reconstructedCell,
                    "cell geometry independently reconstructs its removed volume");
            independentlyIntegrated += reconstructedCell;
            sourceTotal += cell.sourceDetachedCubicMetres();
            redistributedAcrossCellLimits |= cell.sourceDetachedCubicMetres()
                    != cell.geometryRemovedCubicMetres();
            expectedDualWidths[i] += width / 2;
            expectedDualWidths[i + 1] += width / 2;
            expectedAssigned[i] += cell.sourceDetachedCubicMetres() / 2;
            expectedAssigned[i + 1] += cell.sourceDetachedCubicMetres() / 2;
        }
        double assignedTotal = 0;
        for (int i = 0; i < result.nodes().size(); i++) {
            var node = result.nodes().get(i);
            near(node.dualWidthMetres(), expectedDualWidths[i],
                    "node dual width is the sum of adjacent half-cell widths");
            near(node.assignedDetachedCubicMetres(), expectedAssigned[i],
                    "node receives half of each adjacent source volume");
            near(node.loweringMetres(), expectedAssigned[i] / expectedDualWidths[i],
                    "node lowering is assigned volume divided by lumped dual width");
            near(node.dualWidthMetres() * node.loweringMetres(),
                    node.assignedDetachedCubicMetres(),
                    "node dual integration reconstructs assigned detached volume");
            assignedTotal += node.assignedDetachedCubicMetres();
        }
        check(redistributedAcrossCellLimits,
                "mass lumping may move source volume across individual cell limits");
        near(assignedTotal, sourceTotal, "nodal assignment preserves total source volume");
        near(sourceTotal, independentlyIntegrated,
                "edge source and redistributed geometry totals close globally");
        near(independentlyIntegrated, result.integratedRemovedCubicMetres(),
                "geometry independently integrates removed volume");
        near(independentlyIntegrated, result.ledger().solidBalance().detachedCubicMetres(),
                "geometry closes against detached ledger volume");
        check(independentlyIntegrated > result.ledger().solidBalance().exportedCubicMetres(),
                "deposition is not falsely added back to evolved bed");

        for (int i = 0; i + 1 < result.cells().size(); i++) {
            var left = result.cells().get(i);
            var right = result.cells().get(i + 1);
            near(left.rightMetres(), right.leftMetres(), "cells meet at the original lateral boundary");
            near(left.initialRightBedMetres(), right.initialLeftBedMetres(),
                    "cells share the original bed limit");
            check(left.finalRightBedMetres() == right.finalLeftBedMetres(),
                    "adjacent cells expose the identical shared final node height");
            check(left.finalRightBedMetres() == result.nodes().get(i + 1).finalBedMetres(),
                    "shared cell limit is the reported nodal height");
        }
        double minimumLowering = result.nodes().stream().mapToDouble(S2IceBedEvolution.Node::loweringMetres)
                .min().orElseThrow();
        double maximumLowering = result.nodes().stream().mapToDouble(S2IceBedEvolution.Node::loweringMetres)
                .max().orElseThrow();
        System.out.println("bed evolution removed_m3=" + result.integratedRemovedCubicMetres()
                + " lowering_m_range=" + minimumLowering + ".." + maximumLowering);
    }

    private static void zeroFlowIdentity() {
        var fixture = fixture(false, 0);
        var result = S2IceBedEvolution.advance(fixture.input(), () -> false);
        check(result.integratedRemovedCubicMetres() == 0, "zero flow removes exactly zero volume");
        check(result.ledger().solidBalance().detachedCubicMetres() == 0, "zero flow leaves ledger unchanged");
        for (var node : result.nodes()) {
            check(node.loweringMetres() == 0 && node.assignedDetachedCubicMetres() == 0,
                    "zero flow gives identity nodal update");
        }
        for (var cell : result.cells()) {
            check(cell.meanVerticalLoweringMetres() == 0 && cell.sourceDetachedCubicMetres() == 0
                            && cell.geometryRemovedCubicMetres() == 0,
                    "zero flow gives identity cell update");
            check(cell.initialLeftBedMetres() == cell.finalLeftBedMetres()
                            && cell.initialRightBedMetres() == cell.finalRightBedMetres(),
                    "zero flow preserves both cell limits exactly");
        }
    }

    private static void mirroredSection() {
        var original = S2IceBedEvolution.advance(fixture(false).input(), () -> false);
        var mirrored = S2IceBedEvolution.advance(fixture(true).input(), () -> false);
        int n = original.cells().size();
        check(mirrored.cells().size() == n, "mirror preserves real bed edge count");
        for (int i = 0; i < n; i++) {
            var a = original.cells().get(i);
            var b = mirrored.cells().get(n - 1 - i);
            near(a.leftMetres(), -b.rightMetres(), "mirrored left limit");
            near(a.rightMetres(), -b.leftMetres(), "mirrored right limit");
            near(a.initialLeftBedMetres(), b.initialRightBedMetres(), "mirrored initial left height");
            near(a.initialRightBedMetres(), b.initialLeftBedMetres(), "mirrored initial right height");
            near(a.meanVerticalLoweringMetres(), b.meanVerticalLoweringMetres(), "mirrored lowering");
            near(a.sourceDetachedCubicMetres(), b.sourceDetachedCubicMetres(),
                    "mirrored source detached volume");
            near(a.geometryRemovedCubicMetres(), b.geometryRemovedCubicMetres(),
                    "mirrored geometry removed volume");
        }
        check(mirrored.nodes().size() == original.nodes().size(), "mirror preserves bed node count");
        for (int i = 0; i < original.nodes().size(); i++) {
            var a = original.nodes().get(i);
            var b = mirrored.nodes().get(original.nodes().size() - 1 - i);
            near(a.lateralMetres(), -b.lateralMetres(), "mirrored node lateral position");
            near(a.initialBedMetres(), b.initialBedMetres(), "mirrored node initial height");
            near(a.finalBedMetres(), b.finalBedMetres(), "mirrored node final height");
            near(a.dualWidthMetres(), b.dualWidthMetres(), "mirrored node dual width");
            near(a.assignedDetachedCubicMetres(), b.assignedDetachedCubicMetres(),
                    "mirrored node assigned volume");
        }
        near(original.integratedRemovedCubicMetres(), mirrored.integratedRemovedCubicMetres(),
                "mirror preserves total removed volume");
    }

    private static void cancellationRetryAndFrozenSource() {
        var fixture = fixture(false);
        var vertices = List.copyOf(fixture.mesh().vertices());
        var triangles = List.copyOf(fixture.mesh().triangles());
        var edges = List.copyOf(fixture.mesh().bedEdges());
        var speeds = List.copyOf(fixture.flow().speedMetresPerSecond());
        var stocks = List.copyOf(fixture.inputs().erodibleRockCubicMetresByBedEdge());
        int[] polls = {0};
        try {
            S2IceBedEvolution.advance(fixture.input(), () -> ++polls[0] > 3);
            throw new AssertionError("mid-evolution cancellation returned a result");
        } catch (CancellationException expected) {
            checks++;
        }
        var retried = S2IceBedEvolution.advance(fixture.input(), () -> false);
        var repeated = S2IceBedEvolution.advance(fixture.input(), () -> false);
        check(retried.equals(repeated), "retry is deterministic after cancellation");
        check(fixture.mesh().vertices().equals(vertices) && fixture.mesh().triangles().equals(triangles)
                        && fixture.mesh().bedEdges().equals(edges), "source mesh remains frozen");
        check(fixture.flow().speedMetresPerSecond().equals(speeds), "source flow remains frozen");
        check(fixture.inputs().erodibleRockCubicMetresByBedEdge().equals(stocks),
                "source inventory remains frozen");
    }

    private static void mismatchedGeometryRejected() {
        var fixture = fixture(false);
        var other = S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-6., -2., 1., 6.), List.of(6., 1., -2., 6.), 4,
                false, BETA, "different right bank geometry", 1));
        var mismatched = new S2IceErosionLedger.LedgerInput(other, fixture.plan(), fixture.flow(),
                fixture.inputs(), "deliberately mismatched geometry");
        rejects(() -> S2IceBedEvolution.advance(mismatched, () -> false), "mismatched geometry");
    }

    private static void unrepresentableTinyLoweringRejected() {
        double base = 1e12;
        var mesh = S2IceSectionMesh.build(new S2IceSectionMesh.Profile(
                List.of(-6., -2., 1., 5.), List.of(base + 6, base + 1, base - 2, base + 6),
                base + 4, false, BETA, "large datum precision refusal", 1));
        var plan = plan(mesh, FORCING);
        var flow = S2IceSectionFlow.solve(plan, () -> false);
        check(flow.status() == S2IceSectionFlow.Status.COMPLETE,
                "large-datum real flow solve completes before precision refusal");
        var inputs = new S2IceErosionLedger.Inputs(List.of(1e-12, 1e-12, 1e-12), 100, 1, .4, .6,
                "tiny stock below representable lowering at large datum");
        var input = new S2IceErosionLedger.LedgerInput(mesh, plan, flow, inputs,
                "paired large-datum flow for precision refusal");
        rejects(() -> S2IceBedEvolution.advance(input, () -> false),
                "unrepresentable huge-height tiny erosion");
    }

    private static void scenarioIntegration() {
        var profile = profile(false);
        var fixture = fixture(false);
        var scenario = S2GlacialSectionScenario.evaluate(profile, 1e-24, FORCING, 1000,
                2_000_000, TOLERANCE, fixture.inputs(), "paired scenario flow", () -> false);
        check(scenario.status() == S2GlacialSectionScenario.Status.COMPLETE,
                "positive scenario completes before integrated bed evolution");
        var scenarioMesh = S2IceSectionMesh.build(scenario.profile());
        var direct = S2IceBedEvolution.advance(new S2IceErosionLedger.LedgerInput(
                scenarioMesh, scenario.flowPlan(), scenario.flow(), fixture.inputs(), scenario.flowEvidence()),
                () -> false);
        var integrated = scenario.evolveBed(fixture.inputs(), () -> false);
        check(integrated.equals(direct), "scenario evolveBed matches direct evolution of retained flow");
        check(integrated.ledger().equals(scenario.ledger()),
                "scenario evolution retains exactly the evaluated erosion ledger");

        var changedEvidence = new S2IceErosionLedger.Inputs(
                fixture.inputs().erodibleRockCubicMetresByBedEdge(),
                fixture.inputs().erosionMetresPerSpeedPerYear(), fixture.inputs().durationYears(),
                fixture.inputs().depositionFraction(), fixture.inputs().exportFraction(),
                "same numbers but different erosion evidence");
        rejects(() -> scenario.evolveBed(changedEvidence, () -> false),
                "changed scenario erosion evidence");

        var rejected = S2GlacialSectionScenario.evaluate(profile, 1e-24, 0, 1000,
                2_000_000, TOLERANCE, fixture.inputs(), "rejected scenario flow", () -> false);
        check(rejected.status() == S2GlacialSectionScenario.Status.REJECTED,
                "control scenario is rejected");
        rejects(() -> rejected.evolveBed(fixture.inputs(), () -> false),
                "bed evolution from rejected scenario");
    }

    private static Fixture fixture(boolean mirrored) {
        return fixture(mirrored, FORCING);
    }

    private static Fixture fixture(boolean mirrored, double forcing) {
        var mesh = S2IceSectionMesh.build(profile(mirrored));
        check(mesh.vertices().size() <= 16 && mesh.triangles().size() <= 16,
                "fixture remains far below mesh work budget");
        var plan = plan(mesh, forcing);
        var flow = S2IceSectionFlow.solve(plan, () -> false);
        check(flow.status() == S2IceSectionFlow.Status.COMPLETE,
                "real bounded flow solve completes: " + flow.status());
        List<Double> stocks = mirrored
                ? List.of(3e-5, 2e-5, 1e-5) : List.of(1e-5, 2e-5, 3e-5);
        var inputs = new S2IceErosionLedger.Inputs(stocks, 100, 1, .4, .6,
                "small explicit stock and uncalibrated synthetic erosion coefficient");
        var input = new S2IceErosionLedger.LedgerInput(mesh, plan, flow, inputs,
                "paired real solver result retained by focused test");
        return new Fixture(mesh, plan, flow, inputs, stocks, input);
    }

    private static S2IceSectionMesh.Profile profile(boolean mirrored) {
        List<Double> y = mirrored ? List.of(-5., -1., 2., 6.) : List.of(-6., -2., 1., 5.);
        List<Double> bed = mirrored ? List.of(6., -2., 1., 6.) : List.of(6., 1., -2., 6.);
        return new S2IceSectionMesh.Profile(y, bed, 4, false, BETA,
                "bounded asymmetric synthetic valley", 1);
    }

    private static S2IceSectionFlow.Plan plan(S2IceSectionMesh.MeshPlan mesh, double forcing) {
        return new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(), mesh.bedEdges(),
                1e-24, forcing, 1000, 2_000_000, TOLERANCE,
                "bounded real flow solve for bed evolution test");
    }

    private record Fixture(S2IceSectionMesh.MeshPlan mesh, S2IceSectionFlow.Plan plan,
                           S2IceSectionFlow.Result flow, S2IceErosionLedger.Inputs inputs,
                           List<Double> stocks, S2IceErosionLedger.LedgerInput input) {}

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
        } catch (IllegalArgumentException expected) {
            checks++;
            return;
        }
        throw new AssertionError("accepted " + message);
    }

    private static void near(double actual, double expected, String message) {
        double scale = Math.max(1e-12, Math.max(Math.abs(actual), Math.abs(expected)));
        check(Math.abs(actual - expected) <= 1e-9 * scale, message + ": " + actual + " vs " + expected);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }
}
