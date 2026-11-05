package com.geolab.worldgen.v5;

import com.geolab.worldgen.v5.S2DrainageSurvey.Limits;
import com.geolab.worldgen.v5.S2DrainageSurvey.Network;
import com.geolab.worldgen.v5.S2InheritedValleyAxis.Axis;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Searches a bounded window of the actual inherited field; success is geometry only, not a horn. */
public final class S2SharedSummitApproachesTest {
    private static final long SEED = 73;
    private static final long WORK = 20_000_000;
    private static final double MAX_DISTANCE = 512;
    private static final double MIN_SEPARATION = 30;
    private static final int MAX_EVALUATIONS = 32;
    private static final int SEARCH_EVALUATIONS = MAX_EVALUATIONS - 5;
    private static final int PEAK_SEARCH_LIMIT = 8;
    private static final int PEAK_SEPARATION_GRID = 32;
    private static final int MAX_SURVEYS = PEAK_SEARCH_LIMIT * 8;
    private static final long DEADLINE_NANOS = 120_000_000_000L;
    private static final int[][] OBSERVATIONS = {
        {0, -1, 64}, {1, -1, 128}, {1, 0, 64}, {1, 1, 128},
        {0, 1, 64}, {-1, 1, 128}, {-1, 0, 64}, {-1, -1, 128}
    };
    private record Candidate(Network network, Axis axis) {}
    private record Geometry(Candidate candidate, String headKey, double distance, double bearing) {}
    private record Peak(int x, int z, double y) {}

    private S2SharedSummitApproachesTest() {}

    public static void main(String[] args) {
        long deadline = System.nanoTime() + DEADLINE_NANOS;
        BooleanSupplier deadlineReached = () -> System.nanoTime() - deadline >= 0;
        var relief = new S2InheritedRelief(SEED);
        var peaks = new ArrayList<Peak>();
        for (int gz = 128; gz <= 256; gz++) for (int gx = 128; gx <= 256; gx++) {
            double y = relief.elevation(gx * 4.0, gz * 4.0);
            boolean maximum = true;
            for (int dz = -1; dz <= 1 && maximum; dz++) for (int dx = -1; dx <= 1; dx++) {
                if ((dx != 0 || dz != 0)
                        && y <= relief.elevation((gx + dx) * 4.0, (gz + dz) * 4.0)) {
                    maximum = false;
                    break;
                }
            }
            if (maximum) peaks.add(new Peak(gx, gz, y));
        }
        peaks.sort(Comparator.comparingDouble(Peak::y).reversed());

        var survey = new S2DrainageSurvey(point -> relief.elevation(point.gridX() * 4.0,
                point.gridZ() * 4.0), S2InheritedRelief.VERSION + "/seed=" + SEED);

        var searchPeaks = separatedPeaks(peaks, PEAK_SEARCH_LIMIT, PEAK_SEPARATION_GRID);
        S2SharedSummitApproaches.Result accepted = null;
        List<S2SharedSummitApproaches.ApproachRequest> acceptedRequests = null;
        Peak acceptedPeak = null;
        int[] evaluations = {0};
        int surveys = 0;
        var diagnostics = new ArrayList<String>();
        var pairRejections = new ArrayList<String>();
        var tripleRejections = new ArrayList<String>();
        var evaluatorDiagnostics = new ArrayList<String>();
        for (int peakIndex = 0; peakIndex < searchPeaks.size() && accepted == null; peakIndex++) {
            Peak peak = searchPeaks.get(peakIndex);
            if (deadlineReached.getAsBoolean())
                throw deadlineFailure("starting summit-centred surveys", 0, 0, evaluations[0]);
            var networks = new HashMap<String, Network>();
            var candidates = new ArrayList<Candidate>();
            Set<String> seenNetworks = new HashSet<>();
            int peakSurveys = 0;
            surveys:
            for (int[] observation : OBSERVATIONS) {
                check(surveys < MAX_SURVEYS, "survey cap exhausted before highest peak completed");
                surveys++;
                peakSurveys++;
                int radiusGrid = observation[2] / S2DrainageSurvey.SPACING;
                double directionLength = StrictMath.hypot(observation[0], observation[1]);
                int offsetX = (int) Math.round(radiusGrid * observation[0] / directionLength);
                int offsetZ = (int) Math.round(radiusGrid * observation[1] / directionLength);
                try {
                    Network network = survey.upstreamOf(new S2DrainageSurvey.Point(
                            peak.x() + offsetX, peak.z() + offsetZ), new Limits(8192, 2048), deadlineReached);
                    if (!seenNetworks.add(network.fingerprint())) continue;
                    var compiled = S2InheritedValleyAxis.compile(network, 2_000_000, deadlineReached);
                    if (compiled.status() == S2InheritedValleyAxis.Status.CANCELLED)
                        throw deadlineFailure("compiling inherited axes", networks.size(), candidates.size(),
                                evaluations[0]);
                    if (compiled.status() != S2InheritedValleyAxis.Status.COMPLETE) continue;
                    networks.put(network.fingerprint(), network);
                    for (Axis axis : compiled.axes())
                        if (axis.headToTerminal().size() >= 9) candidates.add(new Candidate(network, axis));
                    if (networks.size() >= S2SharedSummitApproaches.MAX_NETWORKS) break surveys;
                } catch (S2DrainageSurvey.Incomplete expected) {
                    // Incomplete observation windows are not evidence and are skipped.
                } catch (CancellationException expired) {
                    throw deadlineFailure("surveying inherited drainage", networks.size(), candidates.size(),
                            evaluations[0]);
                }
            }
            candidates.sort(Comparator.comparingDouble(c -> c.axis().headToTerminal().getFirst().y()));
            var nearby = new ArrayList<Geometry>();
            Set<String> heads = new HashSet<>();
            for (Candidate candidate : candidates) {
                Geometry geometry = geometry(peak, candidate);
                if (geometry != null && heads.add(geometry.headKey())) nearby.add(geometry);
            }
            nearby.sort(Comparator.comparingDouble(Geometry::distance));
            if (nearby.size() > 64) nearby.subList(64, nearby.size()).clear();
            diagnostics.add("summit_grid=(" + peak.x() + "," + peak.z() + "), surveys=" + peakSurveys
                    + ", networks=" + networks.size() + ", axes=" + candidates.size()
                    + ", distinct_prefiltered_heads=" + nearby.size() + ", heads="
                    + nearby.stream().map(S2SharedSummitApproachesTest::geometryDiagnostic).toList());
            for (int i = 0; i < nearby.size(); i++) for (int j = i + 1; j < nearby.size(); j++) {
                double gap = angularGap(nearby.get(i).bearing(), nearby.get(j).bearing());
                if (!pairCompatible(nearby.get(i), nearby.get(j)))
                    pairRejections.add(pairLabel(i, j) + ": angular_gap=" + gap + " < " + MIN_SEPARATION);
            }
            for (int i = 0; i < nearby.size() && i < 64 && accepted == null
                    && evaluations[0] < SEARCH_EVALUATIONS; i++)
                for (int j = i + 1; j < nearby.size() && j < 64 && accepted == null
                        && evaluations[0] < SEARCH_EVALUATIONS; j++) {
                    if (!pairCompatible(nearby.get(i), nearby.get(j))) continue;
                    for (int k = j + 1; k < nearby.size() && k < 64 && accepted == null; k++) {
                        if (!pairCompatible(nearby.get(i), nearby.get(k))
                                || !pairCompatible(nearby.get(j), nearby.get(k))) continue;
                        if (!surroundSummit(nearby.get(i), nearby.get(j), nearby.get(k))) {
                            tripleRejections.add(tripleLabel(i, j, k) + ": maximum_gap="
                                    + maximumGap(nearby.get(i), nearby.get(j), nearby.get(k)) + " >= 180.0");
                            continue;
                        }
                        var requests = List.of(request(nearby.get(i).candidate()),
                                request(nearby.get(j).candidate()), request(nearby.get(k).candidate()));
                        var result = evaluate(peak, requests, WORK, deadlineReached, evaluations);
                        if (result.status() == S2SharedSummitApproaches.Status.CANCELLED)
                            throw deadlineFailure("evaluating summit approaches", networks.size(),
                                    candidates.size(), evaluations[0]);
                        if (result.status() == S2SharedSummitApproaches.Status.COMPLETE) {
                            accepted = result;
                            acceptedRequests = requests;
                            acceptedPeak = peak;
                        } else evaluatorDiagnostics.add(tripleLabel(i, j, k) + ": " + result.status()
                                + " sources=" + requests.stream().map(request -> request.network().terminal()
                                        + "/" + request.axisId()).toList());
                        if (evaluations[0] >= SEARCH_EVALUATIONS) break;
                    }
                }
        }
        if (accepted == null)
            throw new AssertionError("No three-way inherited drainage approach found in seed 73 summit-centred "
                    + "search; local_maxima=" + peaks.size() + ", surveys=" + surveys + "/" + MAX_SURVEYS
                    + ", evaluator_calls=" + evaluations[0] + "/" + SEARCH_EVALUATIONS
                    + ", attempted=[" + String.join("; ", diagnostics) + "], pair_rejections=" + pairRejections
                    + ", half_plane_rejections=" + tripleRejections
                    + ", evaluator_diagnostics=" + evaluatorDiagnostics);

        var repeat = evaluate(acceptedPeak, acceptedRequests, WORK, deadlineReached, evaluations);
        check(accepted.equals(repeat), "real-field result changed on repeat");
        var lowerBudget = evaluate(acceptedPeak, acceptedRequests, WORK / 2, deadlineReached, evaluations);
        check(accepted.equals(lowerBudget), "successful result changed with a different sufficient budget");
        check(accepted.approaches().size() == 3, "wrong approach count");
        check(accepted.minimumAngularSeparationDegrees() >= MIN_SEPARATION, "approaches too clustered");
        check(accepted.maximumAzimuthGapDegrees() < 180, "approaches occupy one half-plane");
        check(accepted.summitElevationMetres() > accepted.approaches().stream()
                .mapToDouble(a -> relief.elevation(a.centre().x(), a.centre().z())).max().orElseThrow(),
                "candidate summit does not rise above approach heads");
        for (var approach : accepted.approaches()) {
            check(approach.profile().bedMetres().size() == 65, "incomplete real section");
            for (int i = 0; i < approach.profile().bedMetres().size(); i++) {
                double lateral = approach.profile().lateralMetres().get(i);
                double length = StrictMath.hypot(approach.tangentGridX(), approach.tangentGridZ());
                double x = approach.centre().x() - approach.tangentGridZ() / length * lateral;
                double z = approach.centre().z() + approach.tangentGridX() / length * lateral;
                check(approach.profile().bedMetres().get(i) == relief.elevation(x, z),
                        "section is not sampled from the actual inherited field");
            }
        }
        var duplicateAxis = List.of(acceptedRequests.getFirst(), acceptedRequests.getFirst(), acceptedRequests.getLast());
        checkAtomic(evaluate(acceptedPeak, duplicateAxis, WORK, deadlineReached, evaluations),
                S2SharedSummitApproaches.Status.REJECTED, "same axis was counted as multiple approaches");
        checkAtomic(evaluate(acceptedPeak, acceptedRequests, WORK, () -> true, evaluations),
                S2SharedSummitApproaches.Status.CANCELLED, "cancellation was not atomic");
        checkAtomic(evaluate(acceptedPeak, acceptedRequests, 1, deadlineReached, evaluations),
                S2SharedSummitApproaches.Status.WORK_BUDGET, "insufficient budget was not atomic");
        check(evaluations[0] <= MAX_EVALUATIONS, "evaluator call cap exceeded: " + evaluations[0]);
        System.out.println("S2SharedSummitApproachesTest seed=" + SEED + " summit=" + accepted.summit()
                + " approaches=" + accepted.approaches().stream().map(a -> a.axisId() + "@" + a.centre()).toList()
                + " sources=" + acceptedRequests.stream()
                        .map(request -> request.network().terminal() + "/" + request.axisId()).toList()
                + " surveys=" + surveys
                + " min_separation=" + accepted.minimumAngularSeparationDegrees()
                + " max_gap=" + accepted.maximumAzimuthGapDegrees()
                + " evaluator_calls=" + evaluations[0] + " fingerprint=" + accepted.fingerprint()
                + "; geometry only, not a horn");
    }

    private static S2SharedSummitApproaches.ApproachRequest request(Candidate candidate) {
        return new S2SharedSummitApproaches.ApproachRequest(candidate.network(), candidate.axis().id(), 0);
    }

    private static List<Peak> separatedPeaks(List<Peak> peaks, int limit, int minimumGridDistance) {
        var selected = new ArrayList<Peak>();
        long minimumSquared = (long) minimumGridDistance * minimumGridDistance;
        for (Peak candidate : peaks) {
            boolean separated = selected.stream().allMatch(existing -> {
                long dx = (long) candidate.x() - existing.x();
                long dz = (long) candidate.z() - existing.z();
                return dx * dx + dz * dz >= minimumSquared;
            });
            if (separated) selected.add(candidate);
            if (selected.size() == limit) break;
        }
        return List.copyOf(selected);
    }

    private static Geometry geometry(Peak peak, Candidate candidate) {
        var path = candidate.axis().headToTerminal();
        var head = path.getFirst();
        double dx = head.x() - peak.x() * 4.0;
        double dz = head.z() - peak.z() * 4.0;
        double distance = StrictMath.hypot(dx, dz);
        if (!(distance > 0 && distance <= MAX_DISTANCE) || !(head.y() < peak.y())) return null;
        var chordEnd = path.get(Math.min(8, path.size() - 1));
        long tx = Math.round((chordEnd.x() - head.x()) / 4.0);
        long tz = Math.round((chordEnd.z() - head.z()) / 4.0);
        double chord = StrictMath.hypot(tx, tz);
        double outward = dx * tx + dz * tz;
        if (!(chord > 0) || !Double.isFinite(outward) || outward < distance * chord * .5) return null;
        double bearing = normalizeBearing(StrictMath.toDegrees(StrictMath.atan2(dx, dz)));
        return new Geometry(candidate, Double.toHexString(head.x()) + "/" + Double.toHexString(head.z()),
                distance, bearing);
    }

    private static boolean pairCompatible(Geometry first, Geometry second) {
        return !first.headKey().equals(second.headKey())
                && angularGap(first.bearing(), second.bearing()) >= MIN_SEPARATION;
    }

    private static boolean surroundSummit(Geometry first, Geometry second, Geometry third) {
        return maximumGap(first, second, third) < 180;
    }

    private static double maximumGap(Geometry first, Geometry second, Geometry third) {
        var bearings = new ArrayList<>(List.of(first.bearing(), second.bearing(), third.bearing()));
        bearings.sort(Double::compare);
        double maximumGap = 0;
        for (int i = 0; i < bearings.size(); i++) {
            double next = i + 1 == bearings.size() ? bearings.getFirst() + 360 : bearings.get(i + 1);
            maximumGap = Math.max(maximumGap, next - bearings.get(i));
        }
        return maximumGap;
    }

    private static String geometryDiagnostic(Geometry geometry) {
        var head = geometry.candidate().axis().headToTerminal().getFirst();
        return geometry.candidate().network().terminal() + "/" + geometry.candidate().axis().id()
                + " head=(" + head.x() + "," + head.z() + ") distance=" + geometry.distance()
                + " bearing=" + geometry.bearing();
    }

    private static String pairLabel(int first, int second) {
        return "heads[" + first + "," + second + "]";
    }

    private static String tripleLabel(int first, int second, int third) {
        return "heads[" + first + "," + second + "," + third + "]";
    }

    private static double angularGap(double first, double second) {
        double gap = StrictMath.abs(first - second);
        return Math.min(gap, 360 - gap);
    }

    private static double normalizeBearing(double degrees) {
        double result = degrees % 360;
        return result < 0 ? result + 360 : result;
    }

    private static S2SharedSummitApproaches.Result evaluate(Peak peak,
            List<S2SharedSummitApproaches.ApproachRequest> requests, long work, BooleanSupplier cancelled,
            int[] evaluations) {
        check(evaluations[0] < MAX_EVALUATIONS, "evaluator call cap exhausted");
        evaluations[0]++;
        return S2SharedSummitApproaches.evaluate(SEED, peak.x(), peak.z(), requests, MAX_DISTANCE,
                MIN_SEPARATION, 128, 4, 8, work, cancelled);
    }

    private static void checkAtomic(S2SharedSummitApproaches.Result result,
            S2SharedSummitApproaches.Status expected, String message) {
        check(result.status() == expected, message + ": " + result.status());
        check(result.seed() == 0 && result.summit() == null && result.summitElevationMetres() == 0
                && result.sourceIdentity() == null && result.networkFingerprints().isEmpty()
                && result.minimumAngularSeparationDegrees() == 0 && result.maximumAzimuthGapDegrees() == 0
                && result.approaches().isEmpty() && result.fingerprint() == null,
                message + ": partial evidence escaped");
    }

    private static AssertionError deadlineFailure(String phase, int networks, int axes, int evaluations) {
        return new AssertionError("60 s cooperative deadline reached while " + phase + "; networks="
                + networks + ", axes=" + axes + ", evaluator_calls=" + evaluations);
    }

    private static void check(boolean valid, String message) {
        if (!valid) throw new AssertionError(message);
    }
}
