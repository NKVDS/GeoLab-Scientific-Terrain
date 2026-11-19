package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseGlacialHistory;
import com.geolab.worldgen.natural.SparseGlacialHistory.Climate;
import com.geolab.worldgen.natural.SparseGlacialHistory.Epoch;
import com.geolab.worldgen.natural.SparseGlacialHistory.IceBoundary;
import com.geolab.worldgen.natural.SparseGlacialHistory.IceBoundaryMode;
import com.geolab.worldgen.natural.SparseGlacialHistory.NodeState;
import com.geolab.worldgen.natural.SparseGlacialHistory.Parameters;
import com.geolab.worldgen.natural.SparseGlacialHistory.Physics;
import com.geolab.worldgen.natural.SparseGlacialHistory.TransferKind;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryMode;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Completed;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Domain;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Request;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Result;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Side;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Status;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

/** Pure-Java conditional experiment checks; neither a divide survey nor a Minecraft test. */
public final class S2InheritedGlacierEvolutionTest {
    private static final Domain ORIGINAL = new Domain(73, 0, 0, 5, 5, 16);
    private static Domain DOMAIN;
    private static final Parameters PARAMETERS = new Parameters(2.4e-24, 1e-17, .01);
    private static final Physics PHYSICS = new Physics(917, 1000, 9.81, .3, .1,
            "hypothesis-only:grounded-isothermal-shallow-ice",
            "hypothesis-only:mixed-generated-debris-ablation-settlement");
    private static final Limits LIMITS = new Limits(9, 24, 128, 200_000, .25, 1e-8, .2, 1e-10);
    private static final String HYPOTHESIS =
            "hypothesis-only:rectangular-no-flux-computational-boundary;not-a-real-ice-divide-survey";
    private static final String MARGIN_HYPOTHESIS =
            "hypothesis-only:absorbing-ice-free-exterior-margin;not-real-field-evidence";
    private static int checks;
    private static double measuredMinBed, measuredMaxBed, measuredCut, measuredDeposit;
    private static double measuredMaxSlope, measuredMaxLowering, measuredMaxDeposit;

    public static void main(String[] args) {
        survey();
        Result reference = inheritedColdFlowWarmRetreat();
        System.out.printf(java.util.Locale.ROOT,
                "S2_CONDITIONAL_CONTROL domain=%s bed_min=%.12f bed_max=%.12f max_internal_bed_slope=%.12g cut_m3=%.12g deposit_m3=%.12g max_bed_lowering_m=%.12g max_deposit_thickness_m=%.12g work=%d steps=%d%n",
                DOMAIN, measuredMinBed, measuredMaxBed, measuredMaxSlope, measuredCut, measuredDeposit,
                measuredMaxLowering, measuredMaxDeposit, reference.workConsumed(), reference.acceptedSteps());
        openIceFreeMarginRefusal();
        controls();
        atomicRefusals();
        cancellationAndRetry(reference);
        deterministicBoundaryOrdering(reference);
        resourceCaps();
        System.out.printf(java.util.Locale.ROOT,
                "S2_INHERITED_GLACIER_EVOLUTION_OK checks=%d domain=%s bed_min=%.12f bed_max=%.12f max_internal_bed_slope=%.12g cut_m3=%.12g deposit_m3=%.12g max_bed_lowering_m=%.12g max_deposit_thickness_m=%.12g work=%d steps=%d minecraft_tested=false%n",
                checks, DOMAIN, measuredMinBed, measuredMaxBed, measuredMaxSlope, measuredCut, measuredDeposit,
                measuredMaxLowering, measuredMaxDeposit, reference.workConsumed(), reference.acceptedSteps());
    }

    private static void survey() {
        // The pre-expansion positive control is too steep on the current inherited relief.
        var former = S2InheritedGlacierEvolution.surveyBed(new Domain(73, 20, 20, 16, 16, 16),
                3, 3, .2, () -> false);
        check(former.status() == Status.UNSUPPORTED && former.maximumBedSlope() > .2,
                "former fixture remains unsupported without flattening the current bed");
        Domain window = new Domain(73, -64, 96, 16, 16, 16);
        var survey = S2InheritedGlacierEvolution.surveyBed(window, 3, 3, .2, () -> false);
        check(survey.sampledCells() == 256 && survey.faceVisits() == 1728, "fixed internal-bed survey work is bounded");
        check(survey.equals(S2InheritedGlacierEvolution.surveyBed(window, 3, 3, .2, () -> false)),
                "survey is deterministic");
        check(survey.status() == Status.COMPLETE && survey.selected() != null,
                "fixed window has no suitable 3x3 patch: " + survey);
        DOMAIN = survey.selected();
        check(DOMAIN.minGridX() >= window.minGridX() + 1
                        && DOMAIN.minGridZ() >= window.minGridZ() + 1
                        && DOMAIN.minGridX() + DOMAIN.width() <= window.minGridX() + window.width() - 1
                        && DOMAIN.minGridZ() + DOMAIN.depth() <= window.minGridZ() + window.depth() - 1,
                "selected candidate retains at least one surveyed exterior cell on every edge");
        var relief = new S2InheritedRelief(73);
        double maximum = maximumBedSlope(DOMAIN, relief);
        equalBits(survey.maximumBedSlope(), maximum,
                "independently computed maximum covers every internal bed face");
        check(maximumBedMarginSlope(DOMAIN, relief) > maximum,
                "survey does not mistake potentially ice-free exterior bed faces for existing ice-surface slopes");
        check(maximum <= .2, "selected slope meets fixed threshold");
        var cancelled = S2InheritedGlacierEvolution.surveyBed(window, 3, 3, .2, () -> true);
        check(cancelled.status() == Status.CANCELLED && cancelled.selected() == null, "survey cancellation is atomic");
        var noFit = S2InheritedGlacierEvolution.surveyBed(ORIGINAL, 5, 5, .2, () -> false);
        check(noFit.status() == Status.REJECTED && noFit.selected() == null,
                "candidate cannot fit the required exterior datum halo");
        var invalid = S2InheritedGlacierEvolution.surveyBed(window, 3, 3, .300001, () -> false);
        check(invalid.status() == Status.REJECTED && invalid.selected() == null, "relaxed threshold is rejected");
        Limits originalLimits = new Limits(25, 60, 128, 200_000, .25, 1e-8, .2, 1e-10);
        Request steep = new Request(ORIGINAL, .2, 1, .35, PARAMETERS, PHYSICS,
                boundaries(ORIGINAL, IceBoundaryMode.NO_FLUX),
                List.of(epoch("cold", 4, -5), epoch("warm-retreat", 4, 10)), originalLimits, HYPOTHESIS);
        Result refusal = S2InheritedGlacierEvolution.evaluate(steep, () -> false);
        atomic(refusal, Status.UNSUPPORTED, "original steep terrain is not flattened");
        check(refusal.acceptedSteps() == 0 && refusal.detail().contains("SHALLOW_ICE_SUPPORT_EXCEEDED"),
                "original steep terrain fails shallow-ice support before steps");
    }

    private static Result inheritedColdFlowWarmRetreat() {
        var initialRelief = new S2InheritedRelief(73);
        measuredMinBed = Double.POSITIVE_INFINITY;
        measuredMaxBed = Double.NEGATIVE_INFINITY;
        measuredMaxSlope = maximumBedSlope(DOMAIN, initialRelief);
        for (int z = 0; z < 3; z++) for (int x = 0; x < 3; x++) {
            double bed = initialRelief.elevation((DOMAIN.minGridX() + x + .5) * 16, (DOMAIN.minGridZ() + z + .5) * 16);
            measuredMinBed = Math.min(measuredMinBed, bed);
            measuredMaxBed = Math.max(measuredMaxBed, bed);
        }
        Request request = request(.2, PARAMETERS, PHYSICS, boundaries(IceBoundaryMode.NO_FLUX),
                List.of(epoch("cold", 4, -5), epoch("warm-retreat", 4, 10)), LIMITS);
        Result result = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        complete(result, "specified seed-73 cold/warm experiment");
        Completed completed = result.completed();
        var mesh = completed.inheritedMesh();
        var history = completed.history();

        check(mesh.nodes().size() == 9, "3x3 domain has 9 finite-volume cells");
        check(mesh.edges().size() == 12, "3x3 cardinal grid has 12 internal faces");
        check(mesh.ports().size() == 12, "every rectangular exterior face is enumerated");
        check(mesh.boundaryNodeIds().size() == 8, "square perimeter has 8 distinct boundary cells");
        check(mesh.nodes().stream().allMatch(n -> n.areaSquareMetres() == 256), "square cells use numeric area size^2");
        check(mesh.edges().stream().allMatch(e -> e.distanceMetres() == 16 && e.faceWidthMetres() == 16),
                "internal cardinal faces use the declared square edge length");
        Map<String, Integer> exteriorFaces = new HashMap<>();
        mesh.ports().forEach(p -> exteriorFaces.merge(p.inside().nodeId(), 1, Integer::sum));
        int x0 = DOMAIN.minGridX(), z0 = DOMAIN.minGridZ();
        for (String corner : List.of(x0 + ":" + z0, (x0 + 2) + ":" + z0,
                x0 + ":" + (z0 + 2), (x0 + 2) + ":" + (z0 + 2)))
            check(exteriorFaces.getOrDefault(corner, 0) == 2, "corner enumerates both exterior faces: " + corner);
        check(mesh.ports().stream().allMatch(p -> p.supportEvidence().contains("hypothesis-only")
                        && p.supportEvidence().contains("not-a-real-ice-divide-survey")),
                "rectangular no-flux faces retain non-survey hypothesis qualifiers");
        check(mesh.ports().stream().allMatch(p -> p.mode() == BoundaryMode.NO_FLUX),
                "ice-free margins do not invent a ground/water drainage outlet");
        check(request.boundaries().stream().allMatch(b -> b.mode() == IceBoundaryMode.NO_FLUX
                        && !b.allowIceAndDebrisExport()),
                "conditional control keeps its explicitly hypothetical no-flux ice boundary");

        var relief = new S2InheritedRelief(73);
        measuredMinBed = Double.POSITIVE_INFINITY;
        measuredMaxBed = Double.NEGATIVE_INFINITY;
        for (var node : mesh.nodes()) {
            int x = Integer.parseInt(node.id().substring(0, node.id().indexOf(':')));
            int z = Integer.parseInt(node.id().substring(node.id().indexOf(':') + 1));
            double expected = relief.elevation((x + .5) * 16, (z + .5) * 16);
            equalBits(node.bedrockYMetres(), expected, "mesh bed is the actual inherited midpoint field: " + node.id());
            measuredMinBed = Math.min(measuredMinBed, node.bedrockYMetres());
            measuredMaxBed = Math.max(measuredMaxBed, node.bedrockYMetres());
        }
        check(Double.isFinite(measuredMinBed) && Double.isFinite(measuredMaxBed)
                && measuredMaxBed > measuredMinBed, "inherited midpoint bed is finite and not a flattened substitute");
        check(history.initialNodes().stream().allMatch(n -> n.iceThicknessMetres() == 0),
                "experiment starts with numerically zero ice in every cell");
        check(history.iceBalance().initialIceCubicMetres() == 0, "zero initial-ice ledger is explicit");
        check(history.iceBalance().accumulatedIceCubicMetres() > 0,
                "cold epoch numerically accumulates precipitation-derived ice");
        check(history.transfers().stream().filter(t -> t.kind() == TransferKind.ICE_IMPORT)
                        .allMatch(t -> t.iceCubicMetres() == 0),
                "closed-boundary control contains no positive imported-ice transfer");
        check(history.transfers().stream().anyMatch(t -> t.kind() == TransferKind.ICE_FLOW
                        && t.iceCubicMetres() > 0), "cold accumulated ice numerically flows across an internal face");
        check(history.history().size() == 2, "cold and warm epochs both execute");
        check(history.history().get(0).after().equals(history.history().get(1).before()),
                "warm retreat starts from the exact cold bed/ice/debris state");
        check(history.history().get(0).afterFingerprint().equals(history.history().get(1).beforeFingerprint()),
                "epoch fingerprints form a consecutive history");
        check(history.history().get(0).sourcesAfter().equals(history.history().get(1).sourcesBefore()),
                "boundary inventories remain consecutive across epochs");

        measuredCut = 0;
        measuredDeposit = 0;
        for (NodeState initial : history.initialNodes()) {
            NodeState end = history.node(initial.id());
            double debit = (initial.bedrockYMetres() - end.bedrockYMetres()) * initial.areaSquareMetres();
            check(Double.isFinite(debit) && debit >= 0 && debit <= 256,
                    "finite 1 m rock support bounds numeric cell debit: " + initial.id());
            measuredCut += debit;
            measuredDeposit += end.sedimentSolidCubicMetres();
            measuredMaxLowering = Math.max(measuredMaxLowering, initial.bedrockYMetres() - end.bedrockYMetres());
            measuredMaxDeposit = Math.max(measuredMaxDeposit, end.sedimentBulkThicknessMetres());
        }
        check(measuredCut > 0 && close(measuredCut, history.solidBalance().detachedRockCubicMetres()),
                "actual inherited-bed numeric debit funds detached rock");
        check(measuredDeposit > 0 && close(measuredDeposit, history.solidBalance().depositedCubicMetres()),
                "warm retreat leaves a positive numeric funded deposit");
        check(history.nodes().stream().anyMatch(n -> n.sedimentBulkThicknessMetres() > 0
                        && n.sedimentSolidCubicMetres() > 0), "deposition changes actual cell geometry");
        check(history.solidBalance().debrisStorageCubicMetres() == 0,
                "warm retreat deposits rather than retaining debris in vanished ice");
        if (history.iceBalance().exportedIceCubicMetres() > 0) {
            check(history.transfers().stream()
                            .filter(t -> t.kind() == TransferKind.ICE_EXPORT || t.kind() == TransferKind.DEBRIS_EXPORT)
                            .allMatch(t -> request.boundaries().stream().anyMatch(b -> b.portId().equals(t.toId()))),
                    "observed exterior ice/debris exports retain declared exterior port identities");
        }
        balances(history);
        return result;
    }

    private static void openIceFreeMarginRefusal() {
        Request request = request(.2, PARAMETERS, PHYSICS, boundaries(IceBoundaryMode.ICE_FREE_MARGIN),
                List.of(epoch("cold", 4, -5)), LIMITS);
        Result result = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        atomic(result, Status.UNSUPPORTED,
                "steep inherited exterior faces cannot be passed off as a valid ice-free margin");
        check(result.acceptedSteps() == 0 && result.detail().contains("SHALLOW_ICE_SUPPORT_EXCEEDED"),
                "actual open-margin ice-surface support is checked before publishing any step");
        check(maximumBedMarginSlope(DOMAIN, new S2InheritedRelief(73)) > PHYSICS.maximumSurfaceSlope(),
                "seed-73 candidate has an exterior bed face steeper than the unchanged shallow-ice limit");
    }

    private static void controls() {
        Result dry = S2InheritedGlacierEvolution.evaluate(request(0, PARAMETERS, PHYSICS,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("dry-cold", 4, -5)), LIMITS), () -> false);
        complete(dry, "no-precipitation control");
        check(dry.completed().history().iceBalance().finalIceCubicMetres() == 0
                        && dry.completed().history().solidBalance().detachedRockCubicMetres() == 0,
                "no precipitation and zero initial ice create neither ice nor rock debit");

        Result warm = S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, PHYSICS,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("warm-only", 4, 10)), LIMITS), () -> false);
        complete(warm, "warm-only control");
        check(warm.completed().history().iceBalance().finalIceCubicMetres() == 0
                        && warm.completed().history().solidBalance().detachedRockCubicMetres() == 0,
                "warm-only precipitation remains liquid and cannot invent glacier erosion");
        check(warm.completed().history().waterEquivalentBalance().liquidPrecipitationCubicMetres() > 0,
                "warm-only numeric precipitation is retained on the liquid ledger");

        // An intentionally sub-resolution deformation flux with basal sliding disabled.
        Parameters frozen = new Parameters(2.4e-32, 0, .01);
        Result noSliding = S2InheritedGlacierEvolution.evaluate(request(.2, frozen, PHYSICS,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("frozen-cold", 4, -5)), LIMITS), () -> false);
        atomic(noSliding, Status.UNSUPPORTED, "fine frozen-sliding flux is below representable resolution");
        check(noSliding.detail().contains("TIME_STEP_UNRESOLVED"), "fine flux reports numerical resolution limit");

        Parameters motionDisabled = new Parameters(0, 0, .01);
        Result stationary = S2InheritedGlacierEvolution.evaluate(request(.2, motionDisabled, PHYSICS,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("motion-disabled-cold", 4, -5)), LIMITS), () -> false);
        complete(stationary, "mathematical motion-disabled control");
        check(stationary.completed().history().iceBalance().finalIceCubicMetres() > 0,
                "motion-disabled control accumulates cold ice");
        check(stationary.completed().history().solidBalance().detachedRockCubicMetres() == 0,
                "motion-disabled control has no rock debit");
        balances(stationary.completed().history());
    }

    private static void atomicRefusals() {
        var missing = new ArrayList<>(boundaries(IceBoundaryMode.NO_FLUX));
        missing.remove(missing.size() - 1);
        atomic(S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, PHYSICS, missing,
                List.of(epoch("cold", 4, -5)), LIMITS), () -> false), Status.REJECTED,
                "missing exterior face rejects without output");

        Limits starved = new Limits(25, 60, 128, 1, .25, 1e-8, .2, 1e-10);
        atomic(S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, PHYSICS,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("cold", 4, -5)), starved), () -> false),
                Status.WORK_BUDGET, "exhausted work budget exposes no partial completed terrain");

        var unknown = new ArrayList<>(boundaries(IceBoundaryMode.NO_FLUX));
        IceBoundary face = unknown.get(0);
        unknown.set(0, new IceBoundary(face.portId(), IceBoundaryMode.UNKNOWN, HYPOTHESIS,
                0, 16, 0, 0, false));
        atomic(S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, PHYSICS, unknown,
                List.of(epoch("cold", 4, -5)), LIMITS), () -> false), Status.UNSUPPORTED,
                "unknown exterior ice face remains unsupported and atomic");

        var mismatched = new ArrayList<>(boundaries(IceBoundaryMode.ICE_FREE_MARGIN));
        IceBoundary margin = mismatched.get(0);
        mismatched.set(0, IceBoundary.iceFreeMargin(margin.portId(),
                Math.nextUp(margin.exteriorIceSurfaceYMetres()), margin.faceWidthMetres(), MARGIN_HYPOTHESIS));
        atomic(S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, PHYSICS, mismatched,
                List.of(epoch("cold", 4, -5)), LIMITS), () -> false), Status.REJECTED,
                "ice-free datum mismatch against the canonical outside bare bed rejects atomically");

        Physics shallow = new Physics(917, 1000, 9.81, .3, 1e-5,
                "hypothesis-only:deliberately-shallow-control", PHYSICS.debrisClosureEvidence());
        Result unsupported = S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, shallow,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("cold", 4, -5)), LIMITS), () -> false);
        atomic(unsupported, Status.UNSUPPORTED, "shallow-ice support failure exposes no completed output");
        check(unsupported.detail().contains("SHALLOW_ICE_SUPPORT_EXCEEDED"),
                "shallow refusal reports the measured support category");
    }

    private static void cancellationAndRetry(Result reference) {
        Request request = request(.2, PARAMETERS, PHYSICS, boundaries(IceBoundaryMode.NO_FLUX),
                List.of(epoch("cold", 4, -5), epoch("warm-retreat", 4, 10)), LIMITS);
        atomic(S2InheritedGlacierEvolution.evaluate(request, () -> true), Status.CANCELLED,
                "pre-run cancellation publishes no terrain");

        AtomicInteger observed = new AtomicInteger();
        Result counted = S2InheritedGlacierEvolution.evaluate(request, () -> { observed.incrementAndGet(); return false; });
        complete(counted, "checkpoint census");
        check(observed.get() > DOMAIN.depth() + 4, "actual construction and solver cancellation sites are observed");
        int middle = Math.max(2, observed.get() / 2);
        AtomicInteger visits = new AtomicInteger();
        Result cancelled = S2InheritedGlacierEvolution.evaluate(request, () -> visits.incrementAndGet() >= middle);
        atomic(cancelled, Status.CANCELLED, "mid-run cancellation publishes no partial terrain");
        check(visits.get() == middle, "mid-run cancellation stops at the requested observed checkpoint");

        Result retry = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        complete(retry, "clean retry after cancellation");
        check(retry.completed().fingerprint().equals(reference.completed().fingerprint())
                        && retry.workConsumed() == reference.workConsumed()
                        && retry.acceptedSteps() == reference.acceptedSteps(),
                "cancelled scratch state cannot perturb a deterministic retry");
    }

    private static void deterministicBoundaryOrdering(Result reference) {
        List<IceBoundary> reversed = new ArrayList<>(boundaries(IceBoundaryMode.NO_FLUX));
        Collections.reverse(reversed);
        Request reordered = request(.2, PARAMETERS, PHYSICS, reversed,
                List.of(epoch("cold", 4, -5), epoch("warm-retreat", 4, 10)), LIMITS);
        Result result = S2InheritedGlacierEvolution.evaluate(reordered, () -> false);
        complete(result, "reordered boundary replay");
        check(result.completed().fingerprint().equals(reference.completed().fingerprint()),
                "boundary list order does not change the executed history fingerprint");
        check(result.completed().history().nodes().equals(reference.completed().history().nodes()),
                "boundary list order does not change numeric bed, ice, or deposits");
    }

    private static void resourceCaps() {
        check(DOMAIN.width() * DOMAIN.depth() <= S2InheritedGlacierEvolution.MAX_CELLS,
                "test domain remains inside the hard cell cap");
        check(LIMITS.maximumSteps() <= S2InheritedGlacierEvolution.MAX_STEPS
                        && LIMITS.maximumWork() <= S2InheritedGlacierEvolution.MAX_WORK,
                "test execution remains inside hard CPU visit/step caps");
        long retained = (8L * 25 + 4L * 60) * LIMITS.maximumSteps();
        check(retained == 56_320 && retained <= S2InheritedGlacierEvolution.MAX_TRANSFER_BOUND,
                "retained transfer audit remains inside the hard memory cap");
        Limits tooManySteps = new Limits(25, 60, S2InheritedGlacierEvolution.MAX_STEPS + 1,
                200_000, .25, 1e-8, .2, 1e-10);
        atomic(S2InheritedGlacierEvolution.evaluate(request(.2, PARAMETERS, PHYSICS,
                boundaries(IceBoundaryMode.NO_FLUX), List.of(epoch("cold", 4, -5)), tooManySteps), () -> false),
                Status.REJECTED, "hard step cap rejects before output allocation");
        Domain largest = new Domain(73, 0, 0, 16, 16, 16);
        Limits tooMuchHistory = new Limits(256, 1024, S2InheritedGlacierEvolution.MAX_STEPS,
                200_000, .25, 1e-8, .2, 1e-10);
        Request oversizedAudit = new Request(largest, .2, 1, .35, PARAMETERS, PHYSICS,
                boundaries(largest, IceBoundaryMode.NO_FLUX), List.of(epoch("cold", 4, -5)),
                tooMuchHistory, HYPOTHESIS);
        atomic(S2InheritedGlacierEvolution.evaluate(oversizedAudit, () -> false),
                Status.REJECTED, "hard retained-history cap rejects before output allocation");
    }

    private static Request request(double precipitation, Parameters parameters, Physics physics,
                                   List<IceBoundary> boundaries, List<Epoch> epochs, Limits limits) {
        return new Request(DOMAIN, precipitation, 1, .35, parameters, physics, boundaries, epochs,
                limits, HYPOTHESIS);
    }

    private static List<IceBoundary> boundaries(IceBoundaryMode mode) {
        return boundaries(DOMAIN, mode);
    }

    private static List<IceBoundary> boundaries(Domain domain, IceBoundaryMode mode) {
        var result = new ArrayList<IceBoundary>();
        var relief = new S2InheritedRelief(domain.seed());
        for (int z = domain.minGridZ(); z < domain.minGridZ() + domain.depth(); z++) {
            for (int x = domain.minGridX(); x < domain.minGridX() + domain.width(); x++) {
                for (Side side : Side.values()) {
                    int ox = x + (side == Side.WEST ? -1 : side == Side.EAST ? 1 : 0);
                    int oz = z + (side == Side.NORTH ? -1 : side == Side.SOUTH ? 1 : 0);
                    if (ox >= domain.minGridX() && ox < domain.minGridX() + domain.width()
                            && oz >= domain.minGridZ() && oz < domain.minGridZ() + domain.depth()) continue;
                    String id = S2InheritedGlacierEvolution.portId(x, z, side);
                    if (mode == IceBoundaryMode.ICE_FREE_MARGIN) {
                        double outsideY = relief.elevation((ox + .5) * domain.cellSizeMetres(),
                                (oz + .5) * domain.cellSizeMetres());
                        result.add(IceBoundary.iceFreeMargin(id, outsideY, domain.cellSizeMetres(),
                                MARGIN_HYPOTHESIS));
                    } else if (mode == IceBoundaryMode.NO_FLUX) {
                        result.add(IceBoundary.noFlux(id, domain.cellSizeMetres(), HYPOTHESIS));
                    } else {
                        result.add(new IceBoundary(id, mode, HYPOTHESIS, 0,
                                domain.cellSizeMetres(), 0, 0, false));
                    }
                }
            }
        }
        return List.copyOf(result);
    }

    private static double maximumBedSlope(Domain domain, S2InheritedRelief relief) {
        double maximum = 0;
        int size = domain.cellSizeMetres();
        for (int z = 0; z < domain.depth(); z++) for (int x = 0; x < domain.width(); x++) {
            int gx = domain.minGridX() + x, gz = domain.minGridZ() + z;
            double px = (gx + .5) * size, pz = (gz + .5) * size;
            double bed = relief.elevation(px, pz);
            if (x + 1 < domain.width())
                maximum = Math.max(maximum, Math.abs(bed - relief.elevation(px + size, pz)) / size);
            if (z + 1 < domain.depth())
                maximum = Math.max(maximum, Math.abs(bed - relief.elevation(px, pz + size)) / size);
        }
        return maximum;
    }

    private static double maximumBedMarginSlope(Domain domain, S2InheritedRelief relief) {
        double maximum = 0;
        int size = domain.cellSizeMetres();
        for (int z = 0; z < domain.depth(); z++) for (int x = 0; x < domain.width(); x++) {
            int gx = domain.minGridX() + x, gz = domain.minGridZ() + z;
            double px = (gx + .5) * size, pz = (gz + .5) * size;
            double bed = relief.elevation(px, pz);
            if (x == 0)
                maximum = Math.max(maximum, Math.abs(bed - relief.elevation(px - size, pz)) / size);
            if (x == domain.width() - 1)
                maximum = Math.max(maximum, Math.abs(bed - relief.elevation(px + size, pz)) / size);
            if (z == 0)
                maximum = Math.max(maximum, Math.abs(bed - relief.elevation(px, pz - size)) / size);
            if (z == domain.depth() - 1)
                maximum = Math.max(maximum, Math.abs(bed - relief.elevation(px, pz + size)) / size);
        }
        return maximum;
    }

    private static Epoch epoch(String id, double years, double temperature) {
        return new Epoch(id, years, new Climate(temperature, 128, 0, 1,
                0, 2, 0, .8, "hypothesis-only:constant-climate:" + id));
    }

    private static void complete(Result result, String message) {
        check(result.status() == Status.COMPLETE, message + ": " + result.status() + " " + result.detail()
                + " measured_bed_range=[" + measuredMinBed + "," + measuredMaxBed + "]"
                + " max_cardinal_slope=" + measuredMaxSlope + " work=" + result.workConsumed()
                + " steps=" + result.acceptedSteps());
        check(result.completed() != null, message + " has completed output");
    }

    private static void atomic(Result result, Status expected, String message) {
        check(result.status() == expected, message + ": expected " + expected + " got " + result.status()
                + " detail=" + result.detail());
        check(result.completed() == null, message + ": partial completed output leaked");
    }

    private static void balances(SparseGlacialHistory.Result history) {
        check(close(history.iceBalance().residualIceCubicMetres(), 0), "ice numeric balance closes");
        check(close(history.solidBalance().residualCubicMetres(), 0), "solid numeric balance closes");
        check(close(history.waterEquivalentBalance().precipitationResidualCubicMetres(), 0),
                "water-equivalent numeric balance closes");
    }

    private static void equalBits(double actual, double expected, String message) {
        check(Double.doubleToLongBits(actual) == Double.doubleToLongBits(expected),
                message + " expected=" + expected + " actual=" + actual);
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) <= 1e-8 + 1e-10 * Math.max(Math.abs(a), Math.abs(b));
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
