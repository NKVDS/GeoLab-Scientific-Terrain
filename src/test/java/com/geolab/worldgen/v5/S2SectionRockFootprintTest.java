package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.concurrent.CancellationException;

/** Strictly tests computational unit-width strip overlap under uniform-within-edge erosion.
 * It does not authenticate ice, headwall retreat, horns, or any 3D fracture volume. */
public final class S2SectionRockFootprintTest {
    private static final long SEED = 73;
    private static final double DURATION_YEARS = 2;
    private static final double TOLERANCE = 1e-10;
    private static final Comparator<S2SharedRockLedger.Cell> CELL_ORDER =
            Comparator.comparingInt(S2SharedRockLedger.Cell::gridZ)
                    .thenComparingInt(S2SharedRockLedger.Cell::gridX);
    private static int checks;

    public static void main(String[] args) {
        var source = pinnedBoundedMidpointSection();
        var shiftedSource = shiftedSource(source, .5);
        check(!hasCommonSupportedConnectedLevel(source, shiftedSource),
                "exact seed-73 sections have no common supported connected dry-bank level");
        var profile = highConnectedProfile(source);
        check(profile.lateralMetres().equals(source.lateralMetres())
                        && profile.bedMetres().equals(source.bedMetres()),
                "scenario profile retains the exact seed-73 sampled arrays");
        check(connectedIceWithDryBanks(profile),
                "explicit computational section has one connected local wet interval and dry banks");
        check(!centreIsWet(profile),
                "selected real-field support is a local computational pocket, not axis-centred ice");

        var base = solve(profile);
        var scenario = base.scenario();
        var erosion = base.erosion();
        check(scenario.status() == S2GlacialSectionScenario.Status.COMPLETE,
                "actual bounded section scenario completes: " + scenario.status());
        check(scenario.flowPlan().vertices().size() <= 2 + 2 * source.bedMetres().size()
                        && scenario.flowPlan().triangles().size() <= 2 * source.bedMetres().size(),
                "one-layer actual scenario remains tiny");
        check(scenario.ledger().solidBalance().initialCubicMetres() > 0
                        && Double.isFinite(scenario.ledger().solidBalance().initialCubicMetres()),
                "scenario uses finite positive edge stock");

        var footprint = S2SectionRockFootprint.compileInherited(SEED, source, profile, () -> false);
        verifyFootprint(source, scenario, footprint);
        check(footprint.equals(S2SectionRockFootprint.compileInherited(
                SEED, source, profile, () -> false)), "compileInherited is deterministic");
        provenanceRejections(source, profile);
        compilationCancellationIsAtomic(source, profile, footprint);
        inheritedEvaluationIsSpatialAndStockBounded(source, profile, erosion, scenario, footprint);
        syntheticOverlappingProjectionIsStockBounded();

        System.out.println("S2SectionRockFootprintTest checks=" + checks
                + "; seed=73 computational one-metre strip overlap only"
                + "; uniform-within-edge model; no authentic ice, headwall, horn, or 3D-fracture claim");
    }

    private static S2IceSectionMesh.Profile highConnectedProfile(
            S2IceSectionProfile.SampledSection source) {
        var heights = new ArrayList<>(new HashSet<>(source.bedMetres()));
        heights.sort(Double::compare);
        S2IceSectionMesh.Profile selected = null;
        for (int i = 0; i + 1 < heights.size(); i++) {
            double level = heights.get(i) / 2 + heights.get(i + 1) / 2;
            var candidate = source.toMeshProfile(level, false, 1e11,
                    "TEST-only connected seed-73 cross-section; ice/axis relation not inferred", 1);
            try {
                S2IceSectionMesh.build(candidate);
                if (connectedIceWithDryBanks(candidate)) selected = candidate;
            } catch (IllegalArgumentException unsupportedLevel) {
                // Search the exact sampled bed levels for the highest connected bounded section.
            }
        }
        if (selected == null)
            throw new AssertionError("bounded seed-73 midpoint has no supported connected cross-section");
        return selected;
    }

    /** Checks every union vertex level and every open interval between adjacent levels. */
    private static boolean hasCommonSupportedConnectedLevel(
            S2IceSectionProfile.SampledSection first,
            S2IceSectionProfile.SampledSection second) {
        var heights = new ArrayList<Double>();
        heights.addAll(first.bedMetres());
        heights.addAll(second.bedMetres());
        heights = new ArrayList<>(new HashSet<>(heights));
        heights.sort(Double::compare);
        if (heights.size() > first.bedMetres().size() + second.bedMetres().size())
            throw new AssertionError("union bed-level bound exceeded");
        for (int i = 0; i < heights.size(); i++) {
            if (bothSupportedConnected(first, second, heights.get(i))) return true;
            if (i + 1 < heights.size()) {
                double midpoint = heights.get(i) / 2 + heights.get(i + 1) / 2;
                if (bothSupportedConnected(first, second, midpoint)) return true;
            }
        }
        return false;
    }

    private static boolean bothSupportedConnected(
            S2IceSectionProfile.SampledSection first,
            S2IceSectionProfile.SampledSection second, double level) {
        return supportedConnected(first, level) && supportedConnected(second, level);
    }

    private static boolean supportedConnected(
            S2IceSectionProfile.SampledSection source, double level) {
        var candidate = source.toMeshProfile(level, false, 1e11,
                "TEST-only connected local pocket; ice/axis relation not inferred", 1);
        if (!connectedIceWithDryBanks(candidate)) return false;
        try {
            S2IceSectionMesh.build(candidate);
            return true;
        } catch (IllegalArgumentException unsupportedLevel) {
            return false;
        }
    }

    /** Uses the actual bounded seed-73 midpoint convention pinned by S2InheritedAxisSectionsTest. */
    private static S2IceSectionProfile.SampledSection pinnedBoundedMidpointSection() {
        var network = S2DrainageSurvey.seededInherited(SEED).upstreamOf(
                new S2DrainageSurvey.Point(100, 100),
                new S2DrainageSurvey.Limits(8192, 2048), () -> false);
        var axes = S2InheritedValleyAxis.compile(network, 2_000_000, () -> false);
        if (axes.status() != S2InheritedValleyAxis.Status.COMPLETE || axes.axes().isEmpty())
            throw new AssertionError("pinned seed-73 bounded axis unavailable: " + axes.status());
        var axis = axes.axes().getFirst();
        int station = axis.headToTerminal().size() / 2;
        var request = new S2IceSectionProfile.Request(axis.headToTerminal().get(station).x(),
                axis.headToTerminal().get(station).z(),
                (int) Math.round((axis.headToTerminal().get(station + 1).x()
                        - axis.headToTerminal().get(station - 1).x()) / 4),
                (int) Math.round((axis.headToTerminal().get(station + 1).z()
                        - axis.headToTerminal().get(station - 1).z()) / 4), 252, 4);
        var relief = new S2InheritedRelief(SEED);
        var source = new S2IceSectionProfile((x, z) -> relief.elevation(x, z),
                S2InheritedRelief.VERSION + "/seed=" + SEED).sample(request);
        return source;
    }

    private static S2IceSectionProfile.SampledSection shiftedSource(
            S2IceSectionProfile.SampledSection source, double alongFlowMetres) {
        var original = source.coordinates();
        double length = StrictMath.hypot(original.flowX(), original.flowZ());
        var shifted = new S2IceSectionProfile.Request(
                original.centreX() + alongFlowMetres * original.flowX() / length,
                original.centreZ() + alongFlowMetres * original.flowZ() / length,
                original.flowX(), original.flowZ(), original.halfWidthMetres(), original.spacingMetres());
        var relief = new S2InheritedRelief(SEED);
        return new S2IceSectionProfile((x, z) -> relief.elevation(x, z), source.sourceIdentity()).sample(shifted);
    }

    private static ScenarioCase solve(S2IceSectionMesh.Profile profile) {
        var mesh = S2IceSectionMesh.build(profile);
        var erosion = new S2IceErosionLedger.Inputs(
                Collections.nCopies(mesh.bedEdges().size(), 10.), 1e12, DURATION_YEARS,
                .25, .75, "TEST-only finite uniform-within-edge stock and partition");
        var scenario = S2GlacialSectionScenario.evaluate(profile, 1e-24, 1,
                10_000, 20_000_000, 1e-5, erosion,
                "TEST-only computational strip-overlap flow", () -> false);
        return new ScenarioCase(erosion, scenario);
    }

    private static boolean connectedIceWithDryBanks(S2IceSectionMesh.Profile profile) {
        var bed = profile.bedMetres();
        double level = profile.iceSurfaceMetres();
        if (bed.getFirst() < level || bed.getLast() < level) return false;
        int first = -1, last = -1;
        for (int i = 0; i < bed.size(); i++) {
            if (bed.get(i) < level) {
                if (first < 0) first = i;
                last = i;
            }
        }
        if (first < 0) return false;
        for (int i = first; i <= last; i++) if (!(bed.get(i) < level)) return false;
        return true;
    }

    private static boolean centreIsWet(S2IceSectionMesh.Profile profile) {
        int centre = profile.lateralMetres().indexOf(0.0);
        return centre >= 0 && profile.bedMetres().get(centre) < profile.iceSurfaceMetres();
    }

    private static void verifyFootprint(S2IceSectionProfile.SampledSection source,
                                        S2GlacialSectionScenario.Result scenario,
                                        S2SectionRockFootprint.Footprint footprint) {
        check(footprint.sourceIdentity().equals(source.sourceIdentity())
                        && footprint.profileFingerprint().equals(source.fingerprint())
                        && footprint.meshFingerprint().equals(scenario.meshFingerprint()),
                "footprint binds source snapshot and actual scenario mesh");
        check(footprint.edges().size() == scenario.flowPlan().bedEdges().size(),
                "one footprint is published per actual bed edge");
        int visits = 0;
        for (int edgeIndex = 0; edgeIndex < footprint.edges().size(); edgeIndex++) {
            var edge = footprint.edges().get(edgeIndex);
            check(edge.bedEdgeIndex() == edgeIndex, "bed-edge indices remain contiguous");
            double covered = 0, fractions = 0;
            var actualCells = new HashSet<S2SharedRockLedger.Cell>();
            S2SharedRockLedger.Cell previous = null;
            for (var coverage : edge.coverage()) {
                covered += coverage.projectedAreaSquareMetres();
                fractions += coverage.fraction();
                check(coverage.projectedAreaSquareMetres() > 0
                                && coverage.fraction() > 0 && coverage.fraction() <= 1,
                        "coverage area and normalized fraction are positive");
                check(actualCells.add(coverage.cell()), "an edge never repeats a grid cell");
                check(previous == null || CELL_ORDER.compare(previous, coverage.cell()) < 0,
                        "coverage cells use deterministic grid order");
                previous = coverage.cell();
            }
            near(covered, edge.projectedAreaSquareMetres(), "coverage areas close to projected edge area");
            near(fractions, 1, "coverage fractions form one complete partition");
            check(actualCells.equals(expectedCells(source.coordinates(), scenario.flowPlan(), edgeIndex)),
                    "cell IDs equal the independently intersected computational strip");
            visits += candidateVisits(source.coordinates(), scenario.flowPlan(), edgeIndex);
        }
        check(visits == footprint.candidateCellVisits(), "candidate-cell accounting is exact");
        check(footprint.assignments().size() == footprint.edges().stream()
                        .mapToInt(edge -> edge.coverage().size()).sum(),
                "computed coverage automatically supplies every spatial assignment");
    }

    private static Set<S2SharedRockLedger.Cell> expectedCells(S2IceSectionProfile.Request request,
                                                               S2IceSectionFlow.Plan plan,
                                                               int edgeIndex) {
        var strip = strip(request, plan, edgeIndex);
        double minX = strip.stream().mapToDouble(Point::x).min().orElseThrow();
        double maxX = strip.stream().mapToDouble(Point::x).max().orElseThrow();
        double minZ = strip.stream().mapToDouble(Point::z).min().orElseThrow();
        double maxZ = strip.stream().mapToDouble(Point::z).max().orElseThrow();
        var expected = new HashSet<S2SharedRockLedger.Cell>();
        for (int gz = grid(minZ); gz <= grid(maxZ); gz++) {
            for (int gx = grid(minX); gx <= grid(maxX); gx++) {
                if (positiveAreaIntersection(strip, gx, gz))
                    expected.add(new S2SharedRockLedger.Cell(gx, gz));
            }
        }
        return expected;
    }

    private static int candidateVisits(S2IceSectionProfile.Request request,
                                       S2IceSectionFlow.Plan plan, int edgeIndex) {
        var strip = strip(request, plan, edgeIndex);
        int minX = grid(strip.stream().mapToDouble(Point::x).min().orElseThrow());
        int maxX = grid(strip.stream().mapToDouble(Point::x).max().orElseThrow());
        int minZ = grid(strip.stream().mapToDouble(Point::z).min().orElseThrow());
        int maxZ = grid(strip.stream().mapToDouble(Point::z).max().orElseThrow());
        return (maxX - minX + 1) * (maxZ - minZ + 1);
    }

    private static List<Point> strip(S2IceSectionProfile.Request request,
                                     S2IceSectionFlow.Plan plan, int edgeIndex) {
        var edge = plan.bedEdges().get(edgeIndex);
        double a = plan.vertices().get(edge.a()).yMetres();
        double b = plan.vertices().get(edge.b()).yMetres();
        double norm = StrictMath.hypot(request.flowX(), request.flowZ());
        double fx = request.flowX() / norm, fz = request.flowZ() / norm;
        double lx = -fz, lz = fx;
        return List.of(
                new Point(request.centreX() + lx * a - fx * .5,
                        request.centreZ() + lz * a - fz * .5),
                new Point(request.centreX() + lx * b - fx * .5,
                        request.centreZ() + lz * b - fz * .5),
                new Point(request.centreX() + lx * b + fx * .5,
                        request.centreZ() + lz * b + fz * .5),
                new Point(request.centreX() + lx * a + fx * .5,
                        request.centreZ() + lz * a + fz * .5));
    }

    /** Strict separating-axis overlap: boundary-only contact has zero projected area. */
    private static boolean positiveAreaIntersection(List<Point> strip, int gx, int gz) {
        var cell = List.of(new Point(gx * 4., gz * 4.), new Point((gx + 1) * 4., gz * 4.),
                new Point((gx + 1) * 4., (gz + 1) * 4.), new Point(gx * 4., (gz + 1) * 4.));
        var axes = new ArrayList<Point>();
        axes.add(new Point(1, 0)); axes.add(new Point(0, 1));
        for (int i = 0; i < 2; i++) {
            Point a = strip.get(i), b = strip.get(i + 1);
            axes.add(new Point(-(b.z() - a.z()), b.x() - a.x()));
        }
        for (Point axis : axes) {
            double stripMin = projectionMin(strip, axis), stripMax = projectionMax(strip, axis);
            double cellMin = projectionMin(cell, axis), cellMax = projectionMax(cell, axis);
            if (!(Math.min(stripMax, cellMax) > Math.max(stripMin, cellMin))) return false;
        }
        return true;
    }

    private static double projectionMin(List<Point> points, Point axis) {
        return points.stream().mapToDouble(point -> point.x() * axis.x() + point.z() * axis.z())
                .min().orElseThrow();
    }

    private static double projectionMax(List<Point> points, Point axis) {
        return points.stream().mapToDouble(point -> point.x() * axis.x() + point.z() * axis.z())
                .max().orElseThrow();
    }

    private static void provenanceRejections(S2IceSectionProfile.SampledSection source,
                                             S2IceSectionMesh.Profile profile) {
        var changedBed = new ArrayList<>(source.bedMetres());
        int changedIndex = changedBed.size() / 2;
        changedBed.set(changedIndex, changedBed.get(changedIndex) + .125);
        var rehashedMutation = sampled(source.coordinates(), source.sourceIdentity(),
                source.lateralMetres(), changedBed);
        rejects(() -> S2SectionRockFootprint.compileInherited(
                SEED, rehashedMutation, profile, () -> false),
                "mutated and internally rehashed inherited bed");

        var wrongSource = sampled(source.coordinates(), source.sourceIdentity() + "/wrong-source",
                source.lateralMetres(), source.bedMetres());
        rejects(() -> S2SectionRockFootprint.compileInherited(
                SEED, wrongSource, profile, () -> false), "source identity mismatch");

        var profileBed = new ArrayList<>(profile.bedMetres());
        profileBed.set(changedIndex, profileBed.get(changedIndex) + .25);
        var wrongProfile = new S2IceSectionMesh.Profile(profile.lateralMetres(), profileBed,
                profile.iceSurfaceMetres(), profile.lockSideWalls(), profile.beta(),
                profile.evidence(), profile.verticalLayers());
        rejects(() -> S2SectionRockFootprint.compileInherited(
                SEED, source, wrongProfile, () -> false), "profile/source array mismatch");
    }

    private static void compilationCancellationIsAtomic(S2IceSectionProfile.SampledSection source,
                                                        S2IceSectionMesh.Profile profile,
                                                        S2SectionRockFootprint.Footprint expected) {
        int[] baselinePolls = {0};
        check(expected.equals(S2SectionRockFootprint.compileInherited(
                SEED, source, profile, () -> { baselinePolls[0]++; return false; })),
                "polling does not change deterministic compilation");
        var published = new S2SectionRockFootprint.Footprint[1];
        int stopAt = Math.max(2, baselinePolls[0] / 2);
        int[] polls = {0};
        try {
            published[0] = S2SectionRockFootprint.compileInherited(
                    SEED, source, profile, () -> ++polls[0] >= stopAt);
            throw new AssertionError("cancelled compilation returned a footprint");
        } catch (CancellationException expectedCancellation) {
            check(published[0] == null, "cancelled compilation publishes no partial footprint");
        }
        check(expected.equals(S2SectionRockFootprint.compileInherited(
                SEED, source, profile, () -> false)), "retry after cancellation is deterministic");
    }

    private static void inheritedEvaluationIsSpatialAndStockBounded(
            S2IceSectionProfile.SampledSection source, S2IceSectionMesh.Profile profile,
            S2IceErosionLedger.Inputs erosion, S2GlacialSectionScenario.Result scenario,
            S2SectionRockFootprint.Footprint footprint) {
        var secondSource = shiftedSource(source, .5);
        var secondProfile = highConnectedProfile(secondSource);
        check(connectedIceWithDryBanks(secondProfile),
                "second computational section has a connected local wet interval and dry banks");
        check(!centreIsWet(secondProfile),
                "second real-field support is a local computational pocket, not axis-centred ice");
        var secondCase = solve(secondProfile);
        var secondScenario = secondCase.scenario();
        check(secondScenario.status() == S2GlacialSectionScenario.Status.COMPLETE,
                "shifted real-field local-pocket scenario completes");
        var secondFootprint = S2SectionRockFootprint.compileInherited(
                SEED, secondSource, secondProfile, () -> false);
        check(!source.coordinates().equals(secondSource.coordinates()),
                "the second actual section is spatially distinct");

        Map<S2SharedRockLedger.Cell, Double> totalDemand = new TreeMap<>(CELL_ORDER);
        Map<S2SharedRockLedger.Cell, Double> firstDemand = new TreeMap<>(CELL_ORDER);
        Map<S2SharedRockLedger.Cell, Double> secondDemand = new TreeMap<>(CELL_ORDER);
        for (var edge : footprint.edges()) {
            double detached = scenario.ledger().edges().get(edge.bedEdgeIndex()).detachedCubicMetres();
            for (var coverage : edge.coverage())
                firstDemand.merge(coverage.cell(), detached * coverage.fraction(), Double::sum);
        }
        for (var edge : secondFootprint.edges()) {
            double detached = secondScenario.ledger().edges().get(edge.bedEdgeIndex()).detachedCubicMetres();
            for (var coverage : edge.coverage())
                secondDemand.merge(coverage.cell(), detached * coverage.fraction(), Double::sum);
        }
        firstDemand.forEach((cell, volume) -> totalDemand.merge(cell, volume, Double::sum));
        secondDemand.forEach((cell, volume) -> totalDemand.merge(cell, volume, Double::sum));
        var stocks = new ArrayList<S2SharedRockLedger.Stock>();
        for (var entry : totalDemand.entrySet()) {
            double inventory = entry.getValue() > 0 ? entry.getValue() * .5 : 1;
            stocks.add(new S2SharedRockLedger.Stock(entry.getKey(), inventory));
        }
        var sections = List.of(new S2SectionRockFootprint.LocatedSection(
                        "b", secondSource, secondScenario, secondCase.erosion()),
                new S2SectionRockFootprint.LocatedSection("a", source, scenario, erosion));
        var result = S2SectionRockFootprint.evaluateInherited(SEED, "TEST-only-distinct-local-pockets",
                DURATION_YEARS, stocks, sections, () -> false);

        check(result.sections().size() == 2
                        && result.sourceIdentity().equals(source.sourceIdentity())
                        && result.sections().get(0).id().equals("a")
                        && result.sections().get(1).id().equals("b")
                        && result.sections().get(0).footprint().equals(footprint)
                        && result.sections().get(1).footprint().equals(secondFootprint),
                "distinct physical local-pocket sections are mapped automatically and canonically by id");
        int expectedAllocations = footprint.assignments().size() + secondFootprint.assignments().size();
        check(result.ledger().allocations().size() == expectedAllocations,
                "all computed spatial assignments reach the shared ledger");
        for (var pair : List.of(Map.entry("a", footprint), Map.entry("b", secondFootprint))) {
            for (var assignment : pair.getValue().assignments()) {
                check(result.ledger().allocations().stream().anyMatch(allocation ->
                                allocation.sectionId().equals(pair.getKey())
                                        && allocation.bedEdgeIndex() == assignment.bedEdgeIndex()
                                        && allocation.cell().equals(assignment.cell())
                                        && allocation.fraction() == assignment.fraction()),
                        "automatic assignment is retained for section " + pair.getKey());
            }
        }
        Map<S2SharedRockLedger.Cell, Double> inventory = new LinkedHashMap<>();
        for (var stock : stocks) inventory.put(stock.cell(), stock.solidCubicMetres());
        for (var balance : result.ledger().cells()) {
            check(balance.solid().detachedCubicMetres()
                            <= inventory.get(balance.cell()) + tolerance(inventory.get(balance.cell())),
                    "real-field local pockets never spend more than cell inventory");
            near(balance.solid().initialCubicMetres(), balance.solid().detachedCubicMetres()
                    + balance.solid().remainingCubicMetres(), "cell stock closes");
        }
        var contestedCells = firstDemand.keySet().stream().filter(secondDemand::containsKey).toList();
        check(contestedCells.isEmpty(),
                "separately supported exact-field local pockets map to disjoint canonical cells");

        rejects(() -> S2SectionRockFootprint.evaluateInherited(SEED, "duplicate-section",
                        DURATION_YEARS, stocks, List.of(
                                new S2SectionRockFootprint.LocatedSection("same-a", source, scenario, erosion),
                                new S2SectionRockFootprint.LocatedSection("same-b", source, scenario, erosion)),
                        () -> false), "duplicate physical section under different ids");

        String qualifiedIdentity = source.sourceIdentity() + "/uncalibrated-pre-ice-hypothesis";
        var qualifiedSource = sampled(source.coordinates(), qualifiedIdentity,
                source.lateralMetres(), source.bedMetres());
        var qualified = S2SectionRockFootprint.evaluateInherited(SEED, "qualified-source", DURATION_YEARS,
                stocks, List.of(new S2SectionRockFootprint.LocatedSection(
                        "qualified", qualifiedSource, scenario, erosion)), () -> false);
        check(qualified.sourceIdentity().equals(qualifiedIdentity),
                "hypothetical source qualifier survives the shared-epoch boundary");
        rejects(() -> S2SectionRockFootprint.evaluateInherited(SEED, "mixed-source", DURATION_YEARS,
                        stocks, List.of(new S2SectionRockFootprint.LocatedSection("base", source, scenario, erosion),
                                new S2SectionRockFootprint.LocatedSection("qualified", qualifiedSource, scenario, erosion)),
                        () -> false), "mixed inherited source identities in one epoch");

        var reversedStocks = new ArrayList<>(stocks); Collections.reverse(reversedStocks);
        var reversedSections = new ArrayList<>(sections); Collections.reverse(reversedSections);
        check(result.equals(S2SectionRockFootprint.evaluateInherited(
                        SEED, "TEST-only-distinct-local-pockets",
                        DURATION_YEARS, reversedStocks, reversedSections, () -> false)),
                "stock and located-section permutations retain order and result");

        var published = new S2SectionRockFootprint.Result[1];
        try {
            published[0] = S2SectionRockFootprint.evaluateInherited(
                    SEED, "TEST-only-distinct-local-pockets",
                    DURATION_YEARS, stocks, sections, () -> true);
            throw new AssertionError("cancelled inherited evaluation returned a result");
        } catch (CancellationException expectedCancellation) {
            check(published[0] == null, "cancelled inherited evaluation publishes no partial result");
        }
    }

    /** Synthetic geometry control for overlap accounting; it is not inherited-field evidence. */
    private static void syntheticOverlappingProjectionIsStockBounded() {
        String identity = "SYNTHETIC fixed V profiles for projection-ledger control only";
        var lateral = List.of(-4., 0., 4.);
        var bed = List.of(2., 0., 2.);
        var firstRequest = new S2IceSectionProfile.Request(2, 2, 1, 0, 4, 4);
        var secondRequest = new S2IceSectionProfile.Request(2.5, 2, 1, 0, 4, 4);
        var firstSource = sampled(firstRequest, identity, lateral, bed);
        var secondSource = sampled(secondRequest, identity, lateral, bed);
        var firstProfile = firstSource.toMeshProfile(1, false, 1e11,
                "SYNTHETIC fixed V profile; no inherited-terrain or glacier claim", 1);
        var secondProfile = secondSource.toMeshProfile(1, false, 1e11,
                "SYNTHETIC fixed V profile; no inherited-terrain or glacier claim", 1);
        var firstCase = solve(firstProfile);
        var secondCase = solve(secondProfile);
        check(firstCase.scenario().status() == S2GlacialSectionScenario.Status.COMPLETE
                        && secondCase.scenario().status() == S2GlacialSectionScenario.Status.COMPLETE,
                "fixed synthetic V-profile scenarios complete");

        var firstFootprint = S2SectionRockFootprint.compile(firstSource, firstProfile, () -> false);
        var secondFootprint = S2SectionRockFootprint.compile(secondSource, secondProfile, () -> false);
        check(!firstSource.coordinates().equals(secondSource.coordinates()),
                "synthetic overlap uses distinct fixed section centres");
        Set<S2SharedRockLedger.Cell> firstCells = new HashSet<>();
        Set<S2SharedRockLedger.Cell> secondCells = new HashSet<>();
        firstFootprint.assignments().forEach(assignment -> firstCells.add(assignment.cell()));
        secondFootprint.assignments().forEach(assignment -> secondCells.add(assignment.cell()));
        var contested = firstCells.stream().filter(secondCells::contains).toList();
        check(!contested.isEmpty(),
                "fixed synthetic projected strips share canonical 4 m cells");

        Map<S2SharedRockLedger.Cell, Double> totalDemand = new TreeMap<>(CELL_ORDER);
        addDemand(totalDemand, firstFootprint, firstCase.scenario());
        addDemand(totalDemand, secondFootprint, secondCase.scenario());
        var stocks = new ArrayList<S2SharedRockLedger.Stock>();
        Map<S2SharedRockLedger.Cell, Double> inventory = new LinkedHashMap<>();
        for (var entry : totalDemand.entrySet()) {
            double stock = entry.getValue() * .5;
            check(Double.isFinite(stock) && stock > 0,
                    "synthetic canonical stock is finite and positive");
            stocks.add(new S2SharedRockLedger.Stock(entry.getKey(), stock));
            inventory.put(entry.getKey(), stock);
        }
        var sections = List.of(
                new S2SharedRockLedger.Section("synthetic-a", firstCase.scenario(), firstCase.erosion(),
                        firstFootprint.assignments()),
                new S2SharedRockLedger.Section("synthetic-b", secondCase.scenario(), secondCase.erosion(),
                        secondFootprint.assignments()));
        var result = S2SharedRockLedger.evaluate(new S2SharedRockLedger.Epoch(
                identity, "SYNTHETIC-overlap", DURATION_YEARS,
                "SYNTHETIC compile() footprints; no source authentication", stocks, sections), () -> false);
        check(result.allocations().size()
                        == firstFootprint.assignments().size() + secondFootprint.assignments().size(),
                "every synthetic computed footprint assignment reaches the shared ledger");
        for (var balance : result.cells()) {
            double stock = inventory.get(balance.cell());
            check(balance.solid().detachedCubicMetres() <= stock + tolerance(stock),
                    "synthetic overlap never spends more than canonical cell stock");
            near(balance.solid().initialCubicMetres(), balance.solid().detachedCubicMetres()
                    + balance.solid().remainingCubicMetres(), "synthetic cell stock closes");
        }
        for (var cell : contested) {
            var contributors = result.allocations().stream()
                    .filter(allocation -> allocation.cell().equals(cell)
                            && allocation.detachedCubicMetres() > 0)
                    .map(S2SharedRockLedger.Allocation::sectionId).collect(java.util.stream.Collectors.toSet());
            check(contributors.equals(Set.of("synthetic-a", "synthetic-b")),
                    "both distinct synthetic sections contribute to each contested cell");
            var balance = result.cells().stream().filter(value -> value.cell().equals(cell))
                    .findFirst().orElseThrow().solid();
            near(balance.detachedCubicMetres(), inventory.get(cell),
                    "synthetic contested demand exhausts but never duplicates shared stock");
        }
    }

    private static void addDemand(Map<S2SharedRockLedger.Cell, Double> demand,
                                  S2SectionRockFootprint.Footprint footprint,
                                  S2GlacialSectionScenario.Result scenario) {
        for (var edge : footprint.edges()) {
            double detached = scenario.ledger().edges().get(edge.bedEdgeIndex()).detachedCubicMetres();
            for (var coverage : edge.coverage())
                demand.merge(coverage.cell(), detached * coverage.fraction(), Double::sum);
        }
    }

    private static S2IceSectionProfile.SampledSection sampled(S2IceSectionProfile.Request request,
                                                               String identity, List<Double> lateral,
                                                               List<Double> bed) {
        return new S2IceSectionProfile.SampledSection(
                request, identity, lateral, bed, fingerprint(request, identity, lateral, bed));
    }

    private static String fingerprint(S2IceSectionProfile.Request request, String identity,
                                      List<Double> lateral, List<Double> bed) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update((S2IceSectionProfile.VERSION + "\n" + identity + "\n")
                    .getBytes(StandardCharsets.UTF_8));
            digest.update(ByteBuffer.allocate(40).putDouble(request.centreX()).putDouble(request.centreZ())
                    .putInt(request.flowX()).putInt(request.flowZ()).putDouble(request.halfWidthMetres())
                    .putDouble(request.spacingMetres()).array());
            for (int i = 0; i < lateral.size(); i++)
                digest.update(ByteBuffer.allocate(16).putDouble(lateral.get(i)).putDouble(bed.get(i)).array());
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new AssertionError(impossible);
        }
    }

    private static int grid(double coordinate) {
        return (int) StrictMath.floor(coordinate / S2SectionRockFootprint.CELL_METRES);
    }

    private static void rejects(Runnable action, String message) {
        try {
            action.run();
            throw new AssertionError("accepted " + message);
        } catch (IllegalArgumentException expected) {
            checks++;
        }
    }

    private static double tolerance(double value) {
        return Math.max(TOLERANCE * Math.abs(value), 32 * Math.ulp(value));
    }

    private static void near(double actual, double expected, String message) {
        check(Math.abs(actual - expected) <= Math.max(tolerance(actual), tolerance(expected)),
                message + ": " + actual + " != " + expected);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
        checks++;
    }

    private record Point(double x, double z) {}
    private record ScenarioCase(S2IceErosionLedger.Inputs erosion,
                                S2GlacialSectionScenario.Result scenario) {}
}
