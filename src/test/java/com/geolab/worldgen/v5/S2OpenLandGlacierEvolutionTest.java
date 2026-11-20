package com.geolab.worldgen.v5;

import com.geolab.worldgen.natural.SparseGlacialHistory.Climate;
import com.geolab.worldgen.natural.SparseGlacialHistory.Epoch;
import com.geolab.worldgen.natural.SparseGlacialHistory.IceBoundary;
import com.geolab.worldgen.natural.SparseGlacialHistory.IceBoundaryMode;
import com.geolab.worldgen.natural.SparseGlacialHistory.Parameters;
import com.geolab.worldgen.natural.SparseGlacialHistory.Physics;
import com.geolab.worldgen.natural.SparseGlacialHistory.TransferKind;
import com.geolab.worldgen.natural.SparseLandscapeEvolution;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryMode;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.BedSurvey;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Domain;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Request;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Result;
import com.geolab.worldgen.v5.S2InheritedGlacierEvolution.Status;
import com.geolab.worldgen.v5.climate.ElevationMappingMatrix;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

/** Fixed-window conditional open-land experiment; no Minecraft or voxel-publication acceptance. */
public final class S2OpenLandGlacierEvolutionTest {
    private static final Domain WINDOW = new Domain(73, -64, 96, 16, 16, 16);
    private static final IceBoundaryMode LAND = IceBoundaryMode.ICE_FREE_LAND_MARGIN;
    private static final String EVIDENCE = "hypothesis-only:explicit-open-land-margin;not-real-field-evidence";
    private static final Parameters PARAMETERS = new Parameters(2.4e-24, 1e-17, .01);
    private static final Physics PHYSICS = new Physics(917, 1000, 9.81, .3, .1,
            "hypothesis-only:grounded-isothermal-shallow-ice", "hypothesis-only:mixed-ablation-settlement");
    private static final Limits LIMITS = new Limits(9, 24, 128, 200000, .25, 1e-8, .2, 1e-10);
    private static int checks;

    public static void main(String[] args) {
        Domain selected = survey();
        Request request = request(selected, boundaries(selected));
        Result reference = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        completedGeometryAndBudgets(request, reference);
        regionalHosts(reference);
        seasonalGlacierClimate(request);
        reconstructedGround(reference);
        postRetreatWeathering(reference);
        rainReworksTill(request, reference);
        interiorValleyFill();
        causalControls(request);
        refusalsAndReplay(request, reference);
        System.out.println("S2_OPEN_LAND_GLACIER_EVOLUTION_OK checks=" + checks + " minecraft_tested=false");
    }

    private static Domain survey() {
        BedSurvey strict = S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3,
                IceBoundaryMode.ICE_FREE_MARGIN, () -> false);
        check(strict.status() == Status.UNSUPPORTED && strict.selected() == null,
                "strict exterior absolute slopes cannot fit unchanged .3 threshold");
        check(close(strict.maximumBedSlope(), .3406293823663873), "strict best score remains measured");
        BedSurvey land = S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3, LAND, () -> false);
        check(land.status() == Status.COMPLETE && land.selected().equals(new Domain(73, -63, 101, 3, 3, 16)),
                "land survey selects fixed outward-supported bed: " + land);
        check(close(land.maximumBedSlope(), .2705791422035304), "land best score remains measured");
        check(strict.sampledCells() == 256 && land.sampledCells() == 256
                && strict.faceVisits() == 3456 && land.faceVisits() == 3456,
                "both surveys include exactly bounded internal and exterior work");
        assertBruteForceMinimum(strict, IceBoundaryMode.ICE_FREE_MARGIN);
        assertBruteForceMinimum(land, LAND);
        BedSurvey old = S2InheritedGlacierEvolution.surveyBed(WINDOW, 3, 3, .2, () -> false);
        check(old.selected().equals(new Domain(73, -52, 108, 3, 3, 16))
                        && close(old.maximumBedSlope(), .16945770365626345) && old.faceVisits() == 1728,
                "internal-only survey remains unchanged");
        Result oldDomain = S2InheritedGlacierEvolution.evaluate(request(old.selected(), boundaries(old.selected())), () -> false);
        atomic(oldDomain, Status.UNSUPPORTED, "new land condition cannot bypass old patch's steep outward exits");
        check(oldDomain.detail().contains("SHALLOW_ICE_SUPPORT_EXCEEDED") && oldDomain.acceptedSteps() == 0,
                "unsupported outward face stops before an accepted step");
        for (IceBoundaryMode mode : IceBoundaryMode.values()) if (!mode.isIceFreeMargin()) {
            BedSurvey invalid = S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3, mode, () -> false);
            check(invalid.status() == Status.REJECTED && invalid.selected() == null,
                    "non-margin mode rejects: " + mode);
        }
        check(S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3, null, () -> false)
                .status() == Status.REJECTED, "null mode rejects");
        for (double threshold : new double[] {0, -.1, .300001, Double.NaN, Double.POSITIVE_INFINITY})
            check(S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, threshold, LAND, () -> false)
                    .status() == Status.REJECTED, "invalid threshold rejects without relaxing physics");
        check(S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 16, 16, .3, LAND, () -> false)
                .status() == Status.REJECTED, "candidate and exterior halo must fit");
        BedSurvey noSuitable = S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .1, LAND, () -> false);
        check(noSuitable.status() == Status.UNSUPPORTED && noSuitable.selected() == null,
                "fixed window is not enlarged when no patch meets threshold");
        check(S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3, LAND, () -> true)
                .status() == Status.CANCELLED, "survey pre-cancellation is atomic");
        AtomicInteger visits = new AtomicInteger();
        BedSurvey cancelled = S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3, LAND,
                () -> visits.incrementAndGet() >= 20);
        check(cancelled.status() == Status.CANCELLED && cancelled.selected() == null && visits.get() == 20,
                "mid-survey cancellation cannot publish its current best candidate");
        check(land.equals(S2InheritedGlacierEvolution.surveyIceFreeMarginBed(WINDOW, 3, 3, .3, LAND, () -> false)),
                "cancelled survey scratch state cannot perturb retry");
        System.out.println("S2_MARGIN_SURVEY old_internal_filter_threshold=.2 new_margin_rank_threshold=.3"
                + " unchanged_physical_slope_cap=.3 old=" + old + " strict=" + strict + " land=" + land);
        return land.selected();
    }

    private static void assertBruteForceMinimum(BedSurvey survey, IceBoundaryMode mode) {
        double best = Double.POSITIVE_INFINITY;
        Domain bestDomain = null;
        // Query the relief independently at global centres, without the survey's sampled-array indexing.
        for (int z = WINDOW.minGridZ() + 1; z < WINDOW.minGridZ() + WINDOW.depth() - 3; z++)
            for (int x = WINDOW.minGridX() + 1; x < WINDOW.minGridX() + WINDOW.width() - 3; x++) {
                Domain candidate = new Domain(73, x, z, 3, 3, 16);
                double score = score(candidate, mode);
                if (score < best) { best = score; bestDomain = candidate; }
                if (survey.selected() != null)
                    check(score >= survey.maximumBedSlope(), "no eligible fixed-window candidate has lower measured score");
            }
        bits(survey.maximumBedSlope(), best, "independent exhaustive minimum uses every required face");
        if (survey.selected() != null) check(survey.selected().equals(bestDomain), "canonical first minimum wins ties");
    }

    private static double score(Domain d, IceBoundaryMode mode) {
        var relief = d.inheritedRelief();
        double maximum = 0;
        for (int z = d.minGridZ(); z < d.minGridZ() + d.depth(); z++)
            for (int x = d.minGridX(); x < d.minGridX() + d.width(); x++)
                for (var side : S2InheritedGlacierEvolution.Side.values()) {
                    int ox = x + side.dx, oz = z + side.dz;
                    boolean inside = inside(d, ox, oz);
                    if (inside && (side.dx < 0 || side.dz < 0)) continue;
                    double difference = bed(relief, d, x, z) - bed(relief, d, ox, oz);
                    maximum = Math.max(maximum, (inside || mode == IceBoundaryMode.ICE_FREE_MARGIN
                            ? Math.abs(difference) : Math.max(0, difference)) / d.cellSizeMetres());
                }
        return maximum;
    }

    private static void completedGeometryAndBudgets(Request request, Result result) {
        complete(result);
        Domain d = request.domain();
        var mesh = result.completed().inheritedMesh();
        var history = result.completed().history();
        var relief = d.inheritedRelief();
        check(mesh.nodes().size() == 9 && mesh.edges().size() == 12 && mesh.ports().size() == 12,
                "3x3 physical support contains all 12 internal and 12 exterior faces");
        var expectedPorts = new HashSet<String>();
        var faceCounts = new HashMap<String, Integer>();
        for (int z = d.minGridZ(); z < d.minGridZ() + 3; z++) for (int x = d.minGridX(); x < d.minGridX() + 3; x++)
            for (var side : S2InheritedGlacierEvolution.Side.values()) if (!inside(d, x + side.dx, z + side.dz)) {
                String id = S2InheritedGlacierEvolution.portId(x, z, side);
                check(expectedPorts.add(id), "canonical exterior identity is unique");
                faceCounts.merge(x + ":" + z, 1, Integer::sum);
                IceBoundary boundary = request.boundaries().stream().filter(b -> b.portId().equals(id)).findFirst().orElseThrow();
                var port = mesh.ports().stream().filter(p -> p.id().equals(id)).findFirst().orElseThrow();
                double outsideBed = bed(relief, d, x + side.dx, z + side.dz);
                bits(boundary.exteriorIceSurfaceYMetres(), outsideBed, "explicit boundary inherits exact outside bare bed");
                bits(port.externalSurfaceYMetres(), outsideBed, "canonical mesh port inherits same datum");
                check(boundary.mode() == LAND && boundary.faceWidthMetres() == 16
                                && boundary.sourceIceCubicMetres() == 0 && boundary.deliveryIceCubicMetresPerYear() == 0,
                        "every exterior face is explicit, measured-width, finite no-import land condition");
                check(port.mode() == BoundaryMode.NO_FLUX && !port.allowWaterExport() && !port.allowSolidExport(),
                        "ice export does not authenticate an unrelated ground or water outlet");
            }
        check(expectedPorts.size() == 12 && faceCounts.size() == 8
                        && faceCounts.values().stream().filter(n -> n == 2).count() == 4,
                "four corners retain two faces and four other perimeter cells retain one");
        for (var node : mesh.nodes()) {
            bits(node.bedrockYMetres(), relief.elevation(node.xMetres(), node.zMetres()),
                    "initial bed is exact unflattened inherited midpoint source");
            check(node.areaSquareMetres() == 256, "numeric support uses declared square-cell area");
        }
        check(history.initialNodes().stream().allMatch(n -> n.iceThicknessMetres() == 0
                        && n.sedimentSolidCubicMetres() == 0), "initial ice and sediments are zero, never surveyed in by the filter");
        check(history.iceBalance().accumulatedIceCubicMetres() > 0 && history.iceBalance().exportedIceCubicMetres() > 0
                && history.iceBalance().finalIceCubicMetres() == 0, "cold ice accumulates and exports, warm retreat exhausts it");
        check(history.transfers().stream().noneMatch(t -> t.kind() == TransferKind.ICE_IMPORT && t.iceCubicMetres() > 0),
                "no prescribed imported ice funds the result");
        check(history.history().size() == 2 && history.history().stream().allMatch(h -> h.complete() && h.executedYears() == 4),
                "both four-year epochs execute fully");
        var first = history.history().get(0);
        var second = history.history().get(1);
        check(first.after().equals(second.before()) && first.afterFingerprint().equals(second.beforeFingerprint())
                && first.sourcesAfter().equals(second.sourcesBefore()), "epochs inherit exact numeric state and source inventories");
        double cut = 0, deposit = 0, maxCut = 0, maxDeposit = 0;
        int changedIntegerMidpoints = 0;
        for (var initial : history.initialNodes()) {
            var end = history.node(initial.id());
            double lowering = initial.bedrockYMetres() - end.bedrockYMetres();
            check(lowering >= 0 && lowering <= 1 && end.remainingErodibleRockCubicMetres() >= 0,
                    "measured cell cut respects its finite one-metre rock inventory");
            cut += lowering * initial.areaSquareMetres();
            deposit += end.sedimentSolidCubicMetres();
            maxCut = Math.max(maxCut, lowering);
            maxDeposit = Math.max(maxDeposit, end.sedimentBulkThicknessMetres());
            if (Math.floor(initial.groundYMetres()) != Math.floor(end.groundYMetres())) changedIntegerMidpoints++;
        }
        var ice = history.iceBalance();
        var solid = history.solidBalance();
        check(cut > 0 && deposit > 0 && solid.exportedCubicMetres() > 0 && solid.debrisStorageCubicMetres() == 0,
                "actual rock debit funds both exported debris and positive retreat deposits");
        check(close(cut, solid.detachedRockCubicMetres()) && close(deposit, solid.depositedCubicMetres())
                && close(cut, deposit + solid.exportedCubicMetres()), "open solid budget includes exported rock, not deposit-only equality");
        check(close(ice.initialIceCubicMetres() + ice.accumulatedIceCubicMetres() + ice.suppliedIceCubicMetres(),
                ice.finalIceCubicMetres() + ice.ablatedIceCubicMetres() + ice.exportedIceCubicMetres()), "open ice budget closes explicitly");
        check(close(ice.residualIceCubicMetres(), 0) && close(solid.residualCubicMetres(), 0)
                && close(history.waterEquivalentBalance().precipitationResidualCubicMetres(), 0)
                && close(history.liquidWaterBalance().residualCubicMetres(), 0), "ice, solid and both water ledgers close");
        double debrisExport = history.transfers().stream().filter(t -> t.kind() == TransferKind.DEBRIS_EXPORT)
                .mapToDouble(t -> t.solidCubicMetres()).sum();
        check(close(debrisExport, solid.exportedCubicMetres()) && history.transfers().stream()
                        .filter(t -> t.kind() == TransferKind.ICE_EXPORT || t.kind() == TransferKind.DEBRIS_EXPORT)
                        .allMatch(t -> expectedPorts.contains(t.toId())), "actual exports retain exhaustive canonical destination identities");
        System.out.printf(java.util.Locale.ROOT,
                "S2_OPEN_LAND domain=%s ice_export_m3=%.12g cut_m3=%.12g deposit_m3=%.12g debris_export_m3=%.12g max_bed_lowering_m=%.12g max_deposit_thickness_m=%.12g changed_integer_ground_midpoints=%d midpoint_diagnostic_only=true work=%d steps=%d%n",
                d, ice.exportedIceCubicMetres(), cut, deposit, debrisExport, maxCut, maxDeposit,
                changedIntegerMidpoints, result.workConsumed(), result.acceptedSteps());
    }

    private static void regionalHosts(Result reference) {
        var profiles = List.of(ElevationMappingMatrix.defaultProfile(),
                ElevationMappingMatrix.resolve("A", "ELEVATED_ALPINE_PLATEAU"),
                ElevationMappingMatrix.resolve("F", "FAULT_BLOCK_ESCARPMENT"));
        double[] expectedCut = {59.491226115380414, 7.986915157758631, 1.7407021960971178};
        for (int i = 0; i < profiles.size(); i++) {
            var profile = profiles.get(i);
            var window = new Domain(WINDOW.seed(), WINDOW.minGridX(), WINDOW.minGridZ(), WINDOW.width(),
                    WINDOW.depth(), WINDOW.cellSizeMetres(), profile);
            var survey = S2InheritedGlacierEvolution.surveyIceFreeMarginBed(window, 3, 3, .3, LAND, () -> false);
            var d = survey.selected();
            check(d != null && d.regionalProfile().equals(profile), "survey preserves the selected regional host");
            var run = S2InheritedGlacierEvolution.evaluate(request(d, boundaries(d)), () -> false);
            complete(run);
            var completed = run.completed();
            var ground = completed.reconstructRetreatedGround();
            var oracle = new S2InheritedRelief(d.seed(), profile);
            for (var node : completed.inheritedMesh().nodes()) {
                bits(node.bedrockYMetres(), oracle.elevation(node.xMetres(), node.zMetres()), "G1 samples the chosen skeleton");
                double x = node.xMetres() + .5, z = node.zMetres() + .5;
                bits(ground.sample(x, z).inheritedBedY(), oracle.elevation(x, z), "metre reconstruction uses the same host");
            }
            check(close(completed.history().solidBalance().detachedRockCubicMetres(), expectedCut[i]),
                    "same prescribed cold and warm epochs respond to the actual regional bed");
            if (i == 0) {
                check(d.equals(reference.completed().domain()) && completed.fingerprint().equals(reference.completed().fingerprint()),
                        "explicit original profile replays the original ice history");
            } else {
                check(!completed.sourceIdentity().equals(reference.completed().sourceIdentity())
                        && !completed.fingerprint().equals(reference.completed().fingerprint()), "different hosts have distinct identities");
                var wrong = new Domain(d.seed(), d.minGridX(), d.minGridZ(), d.width(), d.depth(), d.cellSizeMetres());
                atomic(S2InheritedGlacierEvolution.evaluate(request(d, boundaries(wrong)), () -> false),
                        Status.REJECTED, "exterior ice measurements from a different regional bed cannot be reused");
            }
        }
    }

    private static void seasonalGlacierClimate(Request base) {
        var d = base.domain();
        long waveSeed = (d.seed() ^ 0x5A5A_5A5AL) * 6364136223846793005L + 1442695040888963407L;
        var climate = new S2GlacierClimate(d.seed(), 45000, waveSeed, d.regionalProfile(), "Im-B", "f");
        var fields = com.geolab.worldgen.v5.climate.L7ClimateFields.sampleFields(-984, 1640, 45000,
                waveSeed, "DC", "Im-B", "f");
        for (double[] forcing : new double[][] {{0, 1}, {40, 1}, {-40, 1}, {-40, 0}}) {
            var years = climate.year(d, "reference", forcing[0], forcing[1]);
            var cold = years.getFirst().climate();
            check(cold.referenceElevationMetres() == -1024 && cold.lapseKelvinPerMetre() == -fields.lapseRate(),
                    "lapse is applied to true elevation at the evolving surface");
            check(close(cold.referenceTemperatureCelsius(), fields.seaLevelTempC() - fields.seasonalAmplitudeC() + forcing[0])
                    && close(years.getLast().climate().referenceTemperatureCelsius(),
                            fields.seaLevelTempC() + fields.seasonalAmplitudeC() + forcing[0]), "seasonal temperatures from L7");
            var request = new Request(d, base.precipitationWaterMetresPerYear(), base.removableRockThicknessMetres(),
                    base.depositPorosity(), base.parameters(), base.physics(), base.boundaries(), years, base.limits(), EVIDENCE);
            var result = S2InheritedGlacierEvolution.evaluate(request, () -> false);
            complete(result);
            var balance = result.completed().history().waterEquivalentBalance();
            double expected = 48 * 48 * base.precipitationWaterMetresPerYear() * fields.moisturePotential() * forcing[1];
            check(close(balance.precipitationCubicMetres(), expected) && close(balance.precipitationResidualCubicMetres(), 0),
                    "two half-year precipitation shares integrate to the prescribed annual water input");
            if (forcing[0] == 40 || forcing[1] == 0) bits(balance.snowfallCubicMetres(), 0, "warm or dry control cannot build ice");
            if (forcing[0] == -40) check(close(balance.snowfallCubicMetres(), expected), "cold supply falls as snow");
            System.out.printf(java.util.Locale.ROOT, "S2_L7_GLACIER anomaly_C=%.0f wet_scale=%.0f precipitation_m3=%.6f snow_m3=%.6f%n",
                    forcing[0], forcing[1], balance.precipitationCubicMetres(), balance.snowfallCubicMetres());
        }
        try {
            climate.year(new Domain(d.seed() + 1, d.minGridX(), d.minGridZ(), d.width(), d.depth(), d.cellSizeMetres()),
                    "wrong-seed", 0, 1);
            throw new AssertionError("foreign regional climate accepted");
        } catch (IllegalArgumentException expected) { check(true, "climate cannot silently move between worlds"); }
    }

    private static void reconstructedGround(Result result) {
        var completed = result.completed();
        var ground = completed.reconstructRetreatedGround();
        var d = completed.domain();
        var relief = d.inheritedRelief();
        check(ground.historyFingerprint().equals(completed.fingerprint()), "ground binds the actual history");
        int size = d.cellSizeMetres();
        int changed = 0;
        int tillBlocks = 0;
        for (var start : completed.history().initialNodes()) {
            int minX = (int) start.xMetres() - size / 2;
            int minZ = (int) start.zMetres() - size / 2;
            var end = completed.history().node(start.id());
            double cut = 0, sediment = 0, remaining = 0;
            for (int z = minZ; z < minZ + size; z++) for (int x = minX; x < minX + size; x++) {
                var c = ground.metreColumn(x, z);
                bits(c.inheritedBedY(), relief.elevation(x + .5, z + .5), "preserves inherited metre relief");
                check(c.rockCutMetres() >= 0 && c.remainingRockMetres() >= 0 && c.tillBulkMetres() >= 0,
                        "cut, till and residual stock stay nonnegative");
                cut += c.rockCutMetres();
                sediment += c.tillBulkMetres() * (1 - end.porosity());
                remaining += c.remainingRockMetres();
                if (Math.round(c.groundY()) != Math.round(c.inheritedBedY())) changed++;
                tillBlocks += (int) (Math.round(c.groundY()) - Math.round(c.bedrockY()));
            }
            check(close(cut, (start.bedrockYMetres() - end.bedrockYMetres()) * start.areaSquareMetres()),
                    "integrated cut equals independently measured cell bed lowering");
            check(close(sediment, end.sedimentSolidCubicMetres()), "all one-metre till shares close per cell");
            check(close(remaining, end.remainingErodibleRockCubicMetres()), "finite residual rock closes per cell");
            if (minX > d.minGridX() * size) {
                var left = ground.sample(minX - 1e-8, minZ + .3 * size);
                var right = ground.sample(minX, minZ + .3 * size);
                check(close(left.rockCutMetres(), right.rockCutMetres())
                        && close(left.tillBulkMetres(), right.tillBulkMetres()), "continuous internal X face");
            }
            if (minZ > d.minGridZ() * size) {
                var north = ground.sample(minX + .7 * size, minZ - 1e-8);
                var south = ground.sample(minX + .7 * size, minZ);
                check(close(north.rockCutMetres(), south.rockCutMetres())
                        && close(north.tillBulkMetres(), south.tillBulkMetres()), "continuous internal Z face");
            }
        }
        for (double x : new double[] {d.minGridX() * size - .5, (d.minGridX() + d.width()) * size, Double.NaN}) {
            try {
                ground.sample(x, d.minGridZ() * size);
                throw new AssertionError("query outside the supported footprint");
            } catch (IllegalArgumentException expected) {
                check(true, "exterior has no inferred deglaciated ground");
            }
        }
        check(changed > 0 && tillBlocks > 0, "fixed positive control has metre-scale quantization witnesses");
        System.out.println("S2_DEGLACIATED_GROUND columns=" + d.width() * d.depth() * size * size
                + " changed_rounded_ground=" + changed + " rounded_till_blocks=" + tillBlocks);
    }

    private static void postRetreatWeathering(Result result) {
        var ground = result.completed().reconstructRetreatedGround();
        var d = ground.domain();
        double weathered = 0, produced = 0, tillBefore = 0, tillAfter = 0;
        double bareLoss = S2WeatheringHistory.evolve(1000, S2WeatheringHistory.RATE, 1000, 4,
                () -> false).history().getLast().retainedSolidMetres();
        int size = d.cellSizeMetres();
        for (int z = d.minGridZ() * size; z < (d.minGridZ() + d.depth()) * size; z++)
            for (int x = d.minGridX() * size; x < (d.minGridX() + d.width()) * size; x++) {
                var start = ground.metreColumn(x, z);
                bits(ground.weatheredMetreColumn(x, z, 0).groundY(), start.groundY(), "zero-duration identity");
                var end = ground.weatheredMetreColumn(x, z, 1000);
                check(end.weatheredRockMetres() > 0 && end.weatheredRockMetres() < bareLoss,
                        "supported ice till attenuates post-retreat production");
                check(close(start.remainingRockMetres(), end.weatheredRockMetres() + end.remainingRockMetres())
                        && close(start.bedrockY() - end.bedrockY(), end.weatheredRockMetres()),
                        "post-retreat debit and residual share the same finite rock column");
                weathered += end.weatheredRockMetres();
                produced += (end.regolithTopY() - end.bedrockY()) * (1 - S2WeatheringHistory.POROSITY);
                tillBefore += start.tillBulkMetres();
                tillAfter += end.groundY() - end.regolithTopY();
            }
        check(close(weathered, produced) && close(tillBefore, tillAfter),
                "regolith is funded by new rock debit and surviving till retains its full bulk");
        System.out.printf(java.util.Locale.ROOT, "S2_POST_RETREAT weathered_solid_m3=%.9f regolith_solid_m3=%.9f"
                + " till_bulk_m3=%.9f%n", weathered, produced, tillAfter);
    }

    private static void rainReworksTill(Request request, Result reference) {
        Result prepared = S2InheritedGlacierEvolution.preparePostRetreatRunoff(request, () -> false);
        complete(prepared);
        var ice = prepared.completed();
        check(ice.history().nodes().equals(reference.completed().history().nodes())
                && ice.history().transfers().equals(reference.completed().history().transfers()),
                "binding later runoff physics preserves the actual glacial evolution");
        var before = ice.history().checkpoint();
        var rainCover = ice.reconstructRainReworkedGround(36.525);
        var pulse = rainCover.runoff();
        check(rainCover.valleyFloorFills().isEmpty(), "closed boundary deposition cannot qualify as interior throughflow fill");
        var after = pulse.checkpoint();
        check(pulse.sourceFingerprint().equals(before.fingerprint()) && after.stages().size() == 2,
                "same mesh and executed ice inventory fund the landscape continuation");
        var solid = pulse.solidBalance();
        var water = pulse.waterBalance();
        int losses = 0, gains = 0;
        double redistributed = 0;
        for (var initial : before.nodes()) {
            var end = after.node(initial.id());
            bits(initial.bedrockYMetres(), end.bedrockYMetres(), "rain erodes cover only");
            bits(initial.remainingErodibleRockCubicMetres(), end.remainingErodibleRockCubicMetres(),
                    "underlying rock stock survives the storm");
            check(end.sedimentSolidCubicMetres() >= 0 && end.liquidWaterCubicMetres() >= initial.liquidWaterCubicMetres(),
                    "nonnegative cover and individually parked old water");
            double delta = end.sedimentSolidCubicMetres() - initial.sedimentSolidCubicMetres();
            if (delta < 0) losses++;
            if (delta > 0) { gains++; redistributed += delta; }
        }
        check(losses > 0 && gains > 0 && redistributed > 0, "paired net erosion and downstream deposits");
        check(pulse.transfers().stream().anyMatch(t -> t.kind() == SparseLandscapeEvolution.TransferKind.STREAM_TRANSPORT
                && t.solidCubicMetres() > 0), "solid traverses an actual mesh edge");
        check(solid.detachedBedrockCubicMetres() == 0 && solid.exportedCubicMetres() == 0
                && close(solid.initialSedimentCubicMetres(), solid.finalSedimentCubicMetres())
                && close(solid.entrainedSedimentCubicMetres(), solid.depositedCubicMetres())
                && close(after.materialBalance().residualCubicMetres(), 0), "whole chronology closes the sediment budget");
        double area = before.nodes().stream().mapToDouble(n -> n.areaSquareMetres()).sum();
        check(close(water.rainfallCubicMetres(), area * .02) && close(water.runoffCubicMetres(), area * .02 * .65)
                && water.outletExportCubicMetres() == 0 && close(after.waterBalance().residualCubicMetres(), 0),
                "20 mm storm with no open water boundary closes independently");
        var dryCover = ice.reconstructRainReworkedGround(0);
        var dry = dryCover.runoff();
        projectedRainCover(ice.domain(), rainCover, dryCover);
        check(dry.transfers().isEmpty() && dry.waterBalance().rainfallCubicMetres() == 0
                && dry.checkpoint().nodes().equals(before.nodes()), "no rain leaves the stored meltwater and sediment parked");
        check(ice.reworkTillByRain(36.525).fingerprint().equals(pulse.fingerprint()), "pulse replay is deterministic");
        openRainOutlet(request, ice, pulse);
        var noStockRequest = new Request(request.domain(), .2, 0, .35, PARAMETERS, PHYSICS,
                request.boundaries(), request.epochs(), LIMITS, EVIDENCE);
        var noStock = S2InheritedGlacierEvolution.preparePostRetreatRunoff(noStockRequest, () -> false);
        complete(noStock);
        var bare = noStock.completed().reworkTillByRain(36.525);
        check(bare.waterBalance().runoffCubicMetres() > 0 && bare.transfers().isEmpty()
                && bare.solidBalance().detachedBedrockCubicMetres() == 0, "runoff on an unmantled bed cannot supply till");
        System.out.printf(java.util.Locale.ROOT,
                "S2_POST_RETREAT_RAIN rain_m3=%.9f runoff_m3=%.9f entrained_m3=%.9f net_relocated_m3=%.9f"
                        + " sources=%d receivers=%d steps=%d%n",
                water.rainfallCubicMetres(), water.runoffCubicMetres(), solid.entrainedSedimentCubicMetres(),
                redistributed, losses, gains, pulse.acceptedSteps());
    }

    private static void openRainOutlet(Request request, S2InheritedGlacierEvolution.Completed closed,
                                       SparseLandscapeEvolution.Result closedPulse) {
        var outlet = new S2InheritedGlacierEvolution.RainOutlet(-63, 101, S2InheritedGlacierEvolution.Side.WEST);
        var prepared = S2InheritedGlacierEvolution.preparePostRetreatRunoff(request, outlet, () -> false);
        complete(prepared);
        var open = prepared.completed();
        check(open.history().nodes().equals(closed.history().nodes()) && open.history().transfers().equals(closed.history().transfers()),
                "changing the later rain outlet does not release water or ice during the glacial stage");
        var cover = open.reconstructRainReworkedGround(36.525);
        var pulse = cover.runoff();
        var checkpoint = pulse.checkpoint();
        var solid = pulse.solidBalance();
        var water = pulse.waterBalance();
        check(water.outletExportCubicMetres() > 0 && close(water.outletExportCubicMetres(), water.runoffCubicMetres())
                && solid.exportedCubicMetres() > 0, "supported lower reach exports actual water and sediment");
        check(close(solid.initialSedimentCubicMetres(), solid.finalSedimentCubicMetres() + solid.exportedCubicMetres())
                && close(checkpoint.waterBalance().residualCubicMetres(), 0)
                && close(checkpoint.materialBalance().residualCubicMetres(), 0), "both open chronology budgets close");
        var dryCover = open.reconstructRainReworkedGround(0);
        check(dryCover.runoff().waterBalance().outletExportCubicMetres() == 0
                && dryCover.runoff().transfers().isEmpty(), "opening the face alone cannot export parked meltwater or till");
        projectedRainCover(open.domain(), cover, dryCover);
        var outletId = S2InheritedGlacierEvolution.portId(outlet.gridX(), outlet.gridZ(), outlet.side());
        check(pulse.transfers().stream().filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.BOUNDARY_EXPORT)
                        .allMatch(t -> t.toId().equals(outletId)), "all exports leave at the nominated face");
        check(solid.finalSedimentCubicMetres() < closedPulse.solidBalance().finalSedimentCubicMetres(),
                "closed terminal loading is not imposed on the open valley slope");
        var uphill = new S2InheritedGlacierEvolution.RainOutlet(-61, 101, S2InheritedGlacierEvolution.Side.EAST);
        atomic(S2InheritedGlacierEvolution.preparePostRetreatRunoff(request, uphill, () -> false),
                Status.REJECTED, "uphill exterior cannot serve as the rain outlet");
        var internal = new S2InheritedGlacierEvolution.RainOutlet(-62, 102, S2InheritedGlacierEvolution.Side.WEST);
        atomic(S2InheritedGlacierEvolution.preparePostRetreatRunoff(request, internal, () -> false),
                Status.REJECTED, "an interior face cannot export from the finite domain");
        System.out.printf(java.util.Locale.ROOT, "S2_OPEN_RAIN_OUTLET water_export_m3=%.9f solid_export_m3=%.9f settled_m3=%.9f%n",
                water.outletExportCubicMetres(), solid.exportedCubicMetres(), solid.depositedCubicMetres());
    }

    private static void interiorValleyFill() {
        Domain domain = new Domain(17, 83, -75, 3, 3, 16);
        var outlet = new S2InheritedGlacierEvolution.RainOutlet(84, -73, S2InheritedGlacierEvolution.Side.SOUTH);
        var prepared = S2InheritedGlacierEvolution.preparePostRetreatRunoff(request(domain, boundaries(domain)), outlet, () -> false);
        complete(prepared);
        var wet = prepared.completed().reconstructRainReworkedGround(36.525);
        var dry = prepared.completed().reconstructRainReworkedGround(0);
        projectedRainCover(domain, wet, dry);
        check(dry.valleyFloorFills().isEmpty(), "the same trough with no runoff produces no new valley fill");
        var fills = wet.valleyFloorFills();
        check(fills.size() == 1, "one interior alluvial fill on the throughgoing reach");
        var fill = fills.getFirst();
        check(fill.gridX() == 84 && fill.gridZ() == -74 && fill.downstreamGridX() == 84 && fill.downstreamGridZ() == -73,
                "fill lies on the interior reach, one face upstream of the outlet");
        check(close(fill.incomingSolidM3(), .007378752836179017) && close(fill.outgoingSolidM3(), .0038944792866753416)
                && close(fill.retainedGainM3(), .0034842735495036747), "receiver gain independently matches both incoming edges less downstream flux");
        check(close(wet.runoff().solidBalance().exportedCubicMetres(), .010208307355545163), "the same storm exports solid farther downstream");
        System.out.printf(java.util.Locale.ROOT, "S2_INTERIOR_FILL %s export_m3=%.9f%n", fill, wet.runoff().solidBalance().exportedCubicMetres());
    }

    private static void projectedRainCover(Domain domain, S2DeglaciatedGround.RainCover wet,
                                           S2DeglaciatedGround.RainCover dry) {
        int size = domain.cellSizeMetres();
        var pulse = wet.runoff();
        int changedRoundedColumns = 0;
        double maxSettledThickness = 0;
        check(pulse.acceptedSteps() == 1, "single-step control allows direct independent deposition census");
        for (var end : pulse.nodes()) {
            double expectedDeposit = pulse.transfers().stream()
                    .filter(t -> t.kind() == SparseLandscapeEvolution.TransferKind.DEPOSITION && t.toId().equals(end.id()))
                    .mapToDouble(SparseLandscapeEvolution.Transfer::solidCubicMetres).sum();
            int x0 = (int) end.xMetres() - size / 2;
            int z0 = (int) end.zMetres() - size / 2;
            double surviving = 0, deposited = 0;
            for (int z = z0; z < z0 + size; z++) for (int x = x0; x < x0 + size; x++) {
                var w = wet.metreColumn(x, z);
                var d = dry.metreColumn(x, z);
                bits(d.redepositedMetres(), 0, "dry control gains no rain-laid cover");
                check(close(d.survivingTillMetres(), d.retreat().tillBulkMetres()), "dry projection recovers ice till");
                bits(d.retreat().bedrockY(), w.retreat().bedrockY(), "storm preserves the subcell bedrock");
                check(w.survivingTillMetres() >= 0 && w.redepositedMetres() >= 0
                        && w.tillTopY() >= w.retreat().bedrockY() && w.groundY() >= w.tillTopY(),
                        "both materials are ordered and nonnegative in every column");
                if (Math.round(w.groundY()) != Math.round(d.groundY())) changedRoundedColumns++;
                maxSettledThickness = Math.max(maxSettledThickness, w.redepositedMetres());
                if (expectedDeposit == 0) bits(w.redepositedMetres(), 0, "no coating in an unfunded control volume");
                surviving += w.survivingTillMetres() * (1 - end.porosity());
                deposited += w.redepositedMetres() * (1 - end.porosity());
            }
            check(close(deposited, expectedDeposit) && close(surviving + deposited, pulse.sedimentSolidCubicMetres(end.id())),
                    "independent metre quadrature closes each of the two material stocks");
            if (x0 > domain.minGridX() * size)
                seam(wet.sample(x0 - 1e-8, z0 + size * .3), wet.sample(x0, z0 + size * .3));
            if (z0 > domain.minGridZ() * size)
                seam(wet.sample(x0 + size * .7, z0 - 1e-8), wet.sample(x0 + size * .7, z0));
        }
        System.out.printf(java.util.Locale.ROOT, "S2_RAIN_COVER max_settled_m=%.9f changed_rounded_ground=%d%n",
                maxSettledThickness, changedRoundedColumns);
    }

    private static void seam(S2DeglaciatedGround.RainColumn left, S2DeglaciatedGround.RainColumn right) {
        check(close(left.survivingTillMetres(), right.survivingTillMetres())
                && close(left.redepositedMetres(), right.redepositedMetres()), "both rain-cover contacts join across the face");
    }

    private static void refusalsAndReplay(Request request, Result reference) {
        var wrong = new ArrayList<>(request.boundaries());
        IceBoundary first = wrong.get(0);
        wrong.set(0, IceBoundary.iceFreeLandMargin(first.portId(), Math.nextUp(first.exteriorIceSurfaceYMetres()), 16, EVIDENCE));
        atomic(S2InheritedGlacierEvolution.evaluate(request(request.domain(), wrong), () -> false), Status.REJECTED,
                "noncanonical outside datum rejects atomically");
        var missing = new ArrayList<>(request.boundaries());
        missing.remove(0);
        atomic(S2InheritedGlacierEvolution.evaluate(request(request.domain(), missing), () -> false), Status.REJECTED,
                "every exterior face is mandatory");
        atomic(S2InheritedGlacierEvolution.evaluate(request, () -> true), Status.CANCELLED, "pre-run cancellation");
        AtomicInteger census = new AtomicInteger();
        Result counted = S2InheritedGlacierEvolution.evaluate(request, () -> { census.incrementAndGet(); return false; });
        complete(counted);
        int middle = Math.max(2, census.get() / 2);
        AtomicInteger visits = new AtomicInteger();
        atomic(S2InheritedGlacierEvolution.evaluate(request, () -> visits.incrementAndGet() >= middle),
                Status.CANCELLED, "mid-run cancellation exposes no partial terrain");
        check(visits.get() == middle, "cancelled execution stops at observed checkpoint");
        Result retry = S2InheritedGlacierEvolution.evaluate(request, () -> false);
        same(reference, retry, "clean retry after cancelled scratch state");
        var reverse = new ArrayList<>(request.boundaries());
        Collections.reverse(reverse);
        same(reference, S2InheritedGlacierEvolution.evaluate(request(request.domain(), reverse), () -> false),
                "boundary order cannot affect the executed result");
    }

    private static void causalControls(Request base) {
        Request dry = new Request(base.domain(), 0, 1, .35, PARAMETERS, PHYSICS,
                base.boundaries(), base.epochs(), LIMITS, EVIDENCE);
        Result dryResult = S2InheritedGlacierEvolution.evaluate(dry, () -> false);
        complete(dryResult);
        var dryHistory = dryResult.completed().history();
        check(dryHistory.iceBalance().accumulatedIceCubicMetres() == 0
                        && dryHistory.iceBalance().exportedIceCubicMetres() == 0
                        && dryHistory.solidBalance().detachedRockCubicMetres() == 0
                        && dryHistory.nodes().equals(dryHistory.initialNodes()),
                "zero precipitation control creates no ice, export or erosion");

        Request noRock = new Request(base.domain(), .2, 0, .35, PARAMETERS, PHYSICS,
                base.boundaries(), base.epochs(), LIMITS, EVIDENCE);
        Result noRockResult = S2InheritedGlacierEvolution.evaluate(noRock, () -> false);
        complete(noRockResult);
        var bare = noRockResult.completed().reconstructRetreatedGround();
        var control = bare.metreColumn(base.domain().minGridX() * base.domain().cellSizeMetres(),
                base.domain().minGridZ() * base.domain().cellSizeMetres());
        bits(control.groundY(), control.inheritedBedY(), "zero rock stock preserves the inherited column");
        var exhausted = bare.weatheredMetreColumn(base.domain().minGridX() * base.domain().cellSizeMetres(),
                base.domain().minGridZ() * base.domain().cellSizeMetres(), 1000);
        bits(exhausted.weatheredRockMetres(), 0, "later weathering cannot replenish absent rock stock");
        var noRockHistory = noRockResult.completed().history();
        check(noRockHistory.iceBalance().exportedIceCubicMetres() > 0
                        && noRockHistory.solidBalance().detachedRockCubicMetres() == 0
                        && noRockHistory.solidBalance().exportedCubicMetres() == 0
                        && noRockHistory.solidBalance().depositedCubicMetres() == 0,
                "zero erodible stock permits ice export but cannot fund debris or deposits");

        Request still = new Request(base.domain(), .2, 1, .35, new Parameters(0, 0, .01), PHYSICS,
                base.boundaries(), base.epochs(), LIMITS, EVIDENCE);
        Result stillResult = S2InheritedGlacierEvolution.evaluate(still, () -> false);
        complete(stillResult);
        var stillHistory = stillResult.completed().history();
        check(stillHistory.history().get(0).after().stream().anyMatch(n -> n.iceThicknessMetres() > 0)
                        && stillHistory.iceBalance().exportedIceCubicMetres() == 0
                        && stillHistory.solidBalance().detachedRockCubicMetres() == 0,
                "disabled deformation and sliding still accumulate cold ice but cannot erode or export it");
    }

    private static List<IceBoundary> boundaries(Domain d) {
        var result = new ArrayList<IceBoundary>();
        var relief = d.inheritedRelief();
        for (int z = d.minGridZ(); z < d.minGridZ() + d.depth(); z++)
            for (int x = d.minGridX(); x < d.minGridX() + d.width(); x++)
                for (var side : S2InheritedGlacierEvolution.Side.values()) if (!inside(d, x + side.dx, z + side.dz))
                    result.add(IceBoundary.iceFreeLandMargin(S2InheritedGlacierEvolution.portId(x, z, side),
                            bed(relief, d, x + side.dx, z + side.dz), d.cellSizeMetres(), EVIDENCE));
        return List.copyOf(result);
    }

    private static Request request(Domain d, List<IceBoundary> boundaries) {
        return new Request(d, .2, 1, .35, PARAMETERS, PHYSICS, boundaries,
                List.of(epoch("cold", -5), epoch("warm-retreat", 10)), LIMITS, EVIDENCE);
    }

    private static Epoch epoch(String id, double temperature) {
        return new Epoch(id, 4, new Climate(temperature, 128, 0, 1, 0, 2, 0, .8, EVIDENCE));
    }

    private static boolean inside(Domain d, int x, int z) {
        return x >= d.minGridX() && x < d.minGridX() + d.width()
                && z >= d.minGridZ() && z < d.minGridZ() + d.depth();
    }

    private static double bed(S2InheritedRelief relief, Domain d, int x, int z) {
        return relief.elevation((x + .5) * d.cellSizeMetres(), (z + .5) * d.cellSizeMetres());
    }

    private static void same(Result reference, Result actual, String message) {
        complete(actual);
        check(reference.completed().fingerprint().equals(actual.completed().fingerprint())
                        && reference.completed().history().nodes().equals(actual.completed().history().nodes())
                        && reference.completed().history().transfers().equals(actual.completed().history().transfers())
                        && reference.workConsumed() == actual.workConsumed() && reference.acceptedSteps() == actual.acceptedSteps(), message);
    }

    private static void complete(Result result) {
        check(result.status() == Status.COMPLETE && result.completed() != null,
                "expected complete, got " + result.status() + ": " + result.detail());
    }

    private static void atomic(Result result, Status status, String message) {
        check(result.status() == status && result.completed() == null,
                message + ": " + result.status() + " " + result.detail());
    }

    private static void bits(double actual, double expected, String message) {
        check(Double.doubleToLongBits(actual) == Double.doubleToLongBits(expected), message);
    }

    private static boolean close(double a, double b) {
        return Math.abs(a - b) <= 1e-8 + 1e-10 * Math.max(Math.abs(a), Math.abs(b));
    }

    private static void check(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }
}
