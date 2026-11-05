package com.geolab.worldgen.v5;

import com.geolab.worldgen.v5.S2DrainageSurvey.Network;
import com.geolab.worldgen.v5.S2InheritedValleyAxis.Axis;
import com.geolab.worldgen.v5.S2InheritedValleyAxis.Point3;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.BooleanSupplier;

/** Bounded inherited drainage geometry around a strict 4 m local maximum.
 * Does not identify a prominent mountain, valley, cirque, paleoglacier or horn. */
public final class S2SharedSummitApproaches {
    public static final String VERSION = "s2-shared-summit-approaches-v1";
    public static final int MIN_APPROACHES = 3, MAX_APPROACHES = 8;
    public static final int MAX_NETWORKS = 8, MAX_TOTAL_NODES = 65_536;
    public static final int MAX_SAMPLES = MAX_APPROACHES * S2IceSectionProfile.MAX_SAMPLES;
    public static final double MAX_HEAD_DISTANCE_METRES = 512;
    public static final long MAX_WORK = 20_000_000;

    public enum Status { COMPLETE, REJECTED, CANCELLED, WORK_BUDGET }
    public record ApproachRequest(Network network, String axisId, int stationIndex) {}
    public record Approach(String networkFingerprint, String axisId, int stationIndex, Point3 centre,
                           double distanceFromSummitMetres, int tangentGridX, int tangentGridZ,
                           double headBearingDegrees, double flowBearingDegrees,
                           S2IceSectionProfile.SampledSection profile) {}
    public record Result(Status status, long seed, Point3 summit, double summitElevationMetres,
                         String sourceIdentity, List<String> networkFingerprints,
                         double minimumAngularSeparationDegrees, double maximumAzimuthGapDegrees,
                         List<Approach> approaches, String fingerprint) {
        public Result { networkFingerprints = List.copyOf(networkFingerprints); approaches = List.copyOf(approaches); }
    }

    private static final class Halt extends RuntimeException {
        final Status status;
        Halt(Status status) { this.status = status; }
    }
    private static final class Work {
        long remaining;
        final BooleanSupplier cancelled;
        Work(long remaining, BooleanSupplier cancelled) { this.remaining = remaining; this.cancelled = cancelled; }
        void step() {
            if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new Halt(Status.CANCELLED);
            if (remaining-- <= 0) throw new Halt(Status.WORK_BUDGET);
        }
    }
    private record Compiled(Network network, S2InheritedValleyAxis.Result axes) {}
    private record Measured(ApproachRequest request, String networkFingerprint, Point3 centre,
                           double distance, int tangentX, int tangentZ,
                           double headBearing, double flowBearing) {}

    private S2SharedSummitApproaches() {}

    public static Result evaluate(long seed, int summitGridX, int summitGridZ,
                                  List<ApproachRequest> requests, double maximumHeadDistanceMetres,
                                  double minimumAngularSeparationDegrees, double halfWidthMetres,
                                  double spacingMetres, int tangentRadiusNodes, long maxWork,
                                  BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled);
            if (maxWork < 1 || maxWork > MAX_WORK) throw new Halt(Status.WORK_BUDGET);
            Work work = new Work(maxWork, cancelled);
            work.step();
            require(requests != null && requests.size() >= MIN_APPROACHES && requests.size() <= MAX_APPROACHES);
            require(Double.isFinite(maximumHeadDistanceMetres) && maximumHeadDistanceMetres > 0
                    && maximumHeadDistanceMetres <= MAX_HEAD_DISTANCE_METRES);
            require(Double.isFinite(minimumAngularSeparationDegrees)
                    && minimumAngularSeparationDegrees > 0 && minimumAngularSeparationDegrees <= 120);
            require(tangentRadiusNodes > 0 && tangentRadiusNodes <= 4096);
            requests = List.copyOf(requests);

            String identity = S2InheritedRelief.VERSION + "/seed=" + seed;
            var relief = new S2InheritedRelief(seed);
            double summitX = Math.multiplyExact((long) summitGridX, 4L);
            double summitZ = Math.multiplyExact((long) summitGridZ, 4L);
            double summitY = relief.elevation(summitX, summitZ);
            for (int dz = -1; dz <= 1; dz++) for (int dx = -1; dx <= 1; dx++) {
                work.step();
                if (dx == 0 && dz == 0) continue;
                require(summitY > relief.elevation(summitX + dx * 4.0, summitZ + dz * 4.0));
            }
            Point3 summit = new Point3(summitX, summitY, summitZ);

            Map<String, Compiled> compiled = new HashMap<>();
            int totalNodes = 0;
            for (ApproachRequest request : requests) {
                work.step();
                require(request != null && request.network() != null && identity.equals(request.network().sourceIdentity())
                        && request.axisId() != null && !request.axisId().isBlank());
                String fingerprint = request.network().fingerprint();
                Compiled previous = compiled.get(fingerprint);
                if (previous != null) {
                    require(previous.network().equals(request.network()));
                    continue;
                }
                totalNodes = Math.addExact(totalNodes, request.network().nodes().size());
                require(compiled.size() < MAX_NETWORKS && totalNodes <= MAX_TOTAL_NODES);
                var axes = S2InheritedValleyAxis.compile(request.network(), work.remaining,
                        () -> { work.step(); return false; });
                if (axes.status() != S2InheritedValleyAxis.Status.COMPLETE)
                    throw new Halt(Status.valueOf(axes.status().name()));
                // A self-consistent public snapshot need not follow the actual steepest descent.
                var survey = new S2DrainageSurvey(p -> {
                    work.step();
                    return relief.elevation(p.gridX() * 4.0, p.gridZ() * 4.0);
                }, identity);
                var measured = survey.upstreamOf(request.network().terminal(),
                        new S2DrainageSurvey.Limits(Math.max(9, request.network().sampledPoints()),
                                request.network().nodes().size()),
                        () -> { work.step(); return false; });
                require(measured.fingerprint().equals(fingerprint)
                        && measured.nodes().equals(request.network().nodes())
                        && measured.boundary().equals(request.network().boundary())
                        && Objects.equals(measured.downstream(), request.network().downstream())
                        && measured.terminalKind() == request.network().terminalKind());
                compiled.put(fingerprint, new Compiled(request.network(), axes));
            }

            var selected = new ArrayList<Measured>(requests.size());
            Set<String> axisKeys = new HashSet<>();
            Set<String> centreKeys = new HashSet<>();
            Set<String> nearHeadEdges = new HashSet<>();
            long profileSamples = 0;
            for (ApproachRequest request : requests) {
                work.step();
                Compiled owner = compiled.get(request.network().fingerprint());
                Axis axis = null;
                for (Axis candidate : owner.axes().axes()) {
                    work.step();
                    if (candidate.id().equals(request.axisId())) axis = candidate;
                }
                require(axis != null);
                var path = axis.headToTerminal();
                require(request.stationIndex() == 0 && path.size() > tangentRadiusNodes);
                String axisKey = owner.axes().networkFingerprint() + "/" + axis.id();
                require(axisKeys.add(axisKey));
                for (int i = 0; i < Math.min(tangentRadiusNodes, path.size() - 1); i++) {
                    work.step();
                    require(nearHeadEdges.add(edgeKey(path.get(i), path.get(i + 1))));
                }
                Point3 centre = path.get(request.stationIndex());
                String centreKey = Double.toHexString(centre.x()) + "/" + Double.toHexString(centre.z());
                require(centreKeys.add(centreKey));
                double distance = StrictMath.hypot(centre.x() - summitX, centre.z() - summitZ);
                require(Double.isFinite(distance) && distance > 0 && distance <= maximumHeadDistanceMetres);
                require(summitY > centre.y());
                int before = Math.max(0, request.stationIndex() - tangentRadiusNodes);
                int after = (int) Math.min(path.size() - 1L, (long) request.stationIndex() + tangentRadiusNodes);
                Point3 a = path.get(before), b = path.get(after);
                int tx = Math.toIntExact(Math.round((b.x() - a.x()) / 4.0));
                int tz = Math.toIntExact(Math.round((b.z() - a.z()) / 4.0));
                require(tx != 0 || tz != 0);
                double headX = centre.x() - summitX, headZ = centre.z() - summitZ;
                double outward = headX * tx + headZ * tz;
                double alignmentScale = StrictMath.hypot(headX, headZ) * StrictMath.hypot(tx, tz);
                require(Double.isFinite(outward) && Double.isFinite(alignmentScale)
                        && alignmentScale > 0 && outward >= alignmentScale * .5);
                double headBearing = normalizeBearing(StrictMath.toDegrees(StrictMath.atan2(headX, headZ)));
                double flowBearing = normalizeBearing(StrictMath.toDegrees(StrictMath.atan2(tx, tz)));
                var section = new S2IceSectionProfile.Request(centre.x(), centre.z(), tx, tz,
                        halfWidthMetres, spacingMetres);
                profileSamples = Math.addExact(profileSamples, section.sampleCount());
                require(profileSamples <= MAX_SAMPLES);
                selected.add(new Measured(request, owner.axes().networkFingerprint(), centre,
                        distance, tx, tz, headBearing, flowBearing));
            }

            double minimumSeparation = 180;
            var bearings = selected.stream().map(Measured::headBearing).sorted().toList();
            double maximumGap = 0;
            for (int i = 0; i < bearings.size(); i++) {
                work.step();
                double next = i + 1 == bearings.size() ? bearings.getFirst() + 360 : bearings.get(i + 1);
                maximumGap = Math.max(maximumGap, next - bearings.get(i));
                for (int j = i + 1; j < bearings.size(); j++) {
                    work.step();
                    double gap = Math.abs(bearings.get(i) - bearings.get(j));
                    minimumSeparation = Math.min(minimumSeparation, Math.min(gap, 360 - gap));
                }
            }
            require(minimumSeparation >= minimumAngularSeparationDegrees && maximumGap < 180);

            var profiles = new ArrayList<Approach>(selected.size());
            var networkFingerprints = compiled.keySet().stream().sorted().toList();
            MessageDigest digest = digest();
            for (String value : List.of(VERSION, identity, summit.toString(),
                    Double.toHexString(maximumHeadDistanceMetres),
                    Double.toHexString(minimumAngularSeparationDegrees),
                    Double.toHexString(halfWidthMetres), Double.toHexString(spacingMetres),
                    "tangentRadius=" + tangentRadiusNodes)) hash(digest, value);
            for (String fingerprint : networkFingerprints) hash(digest, fingerprint);
            for (Measured item : selected) {
                work.step();
                var sectionRequest = new S2IceSectionProfile.Request(item.centre().x(), item.centre().z(),
                        item.tangentX(), item.tangentZ(), halfWidthMetres, spacingMetres);
                var source = new S2IceSectionProfile((x, z) -> { work.step(); return relief.elevation(x, z); }, identity);
                var profile = source.sample(sectionRequest);
                var approach = new Approach(item.networkFingerprint(), item.request().axisId(),
                        item.request().stationIndex(), item.centre(), item.distance(), item.tangentX(),
                        item.tangentZ(), item.headBearing(), item.flowBearing(), profile);
                profiles.add(approach);
                hash(digest, approach.networkFingerprint()); hash(digest, approach.axisId());
                hash(digest, Integer.toString(approach.stationIndex())); hash(digest, approach.centre().toString());
                hash(digest, Double.toHexString(approach.distanceFromSummitMetres()));
                hash(digest, approach.tangentGridX() + "," + approach.tangentGridZ());
                hash(digest, Double.toHexString(approach.headBearingDegrees()));
                hash(digest, Double.toHexString(approach.flowBearingDegrees())); hash(digest, profile.fingerprint());
            }
            work.step();
            return new Result(Status.COMPLETE, seed, summit, summitY, identity, networkFingerprints,
                    minimumSeparation, maximumGap, profiles, HexFormat.of().formatHex(digest.digest()));
        } catch (Halt halt) { return empty(halt.status); }
        catch (S2DrainageSurvey.Incomplete invalid) { return empty(Status.REJECTED); }
        catch (IllegalArgumentException | NullPointerException | ArithmeticException invalid) {
            return empty(Status.REJECTED);
        }
    }

    private static Result empty(Status status) {
        return new Result(status, 0, null, 0, null, List.of(), 0, 0, List.of(), null);
    }
    private static void require(boolean valid) {
        if (!valid) throw new IllegalArgumentException("Invalid shared-summit approach evidence");
    }
    private static double normalizeBearing(double degrees) {
        double result = degrees % 360;
        return result < 0 ? result + 360 : result;
    }
    private static String edgeKey(Point3 a, Point3 b) {
        String first = Double.toHexString(a.x()) + "/" + Double.toHexString(a.z());
        String second = Double.toHexString(b.x()) + "/" + Double.toHexString(b.z());
        return first.compareTo(second) < 0 ? first + "-" + second : second + "-" + first;
    }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hash(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
}
