package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/** Samples post-dry-release bedrock, without asserting ice or glacial erosion. */
public final class S2IceSectionProfile {
    public static final String VERSION = "s2-ice-section-profile-v1";
    public static final int MAX_SAMPLES = 255;
    private static final double WORLD_LIMIT = 30_000_000;
    private final S2RockfallHistory history;
    private final String sourceIdentity;

    public S2IceSectionProfile(long seed) {
        this(new S2RockfallHistory(new S2InheritedRelief(seed)),
                S2InheritedRelief.VERSION + "/seed=" + seed + "/" + S2RockfallHistory.VERSION);
    }

    /** The injected history's identity is supplied by its owner, not verified by this adapter. */
    public S2IceSectionProfile(S2RockfallHistory history, String sourceIdentity) {
        this.history = Objects.requireNonNull(history);
        if (sourceIdentity == null || sourceIdentity.isBlank())
            throw new IllegalArgumentException("Explicit source identity required");
        this.sourceIdentity = sourceIdentity;
    }

    public record Request(double centreX, double centreZ, int flowX, int flowZ,
                          double halfWidthMetres, double spacingMetres) {
        public Request {
            coordinate(centreX); coordinate(centreZ);
            if ((flowX == 0 && flowZ == 0) || !Double.isFinite(halfWidthMetres)
                    || !Double.isFinite(spacingMetres) || halfWidthMetres <= 0 || spacingMetres <= 0)
                throw new IllegalArgumentException("Invalid section direction or sampling dimensions");
            double intervals = 2 * halfWidthMetres / spacingMetres;
            if (!Double.isFinite(intervals) || intervals != StrictMath.rint(intervals)
                    || intervals < 2 || intervals > MAX_SAMPLES - 1 || ((long) intervals & 1) != 0)
                throw new IllegalArgumentException("Section needs 3..255 odd samples with exact spacing");
            double length = StrictMath.hypot(flowX, flowZ);
            double dx = -flowZ / length, dz = flowX / length;
            coordinate(centreX - dx * halfWidthMetres); coordinate(centreZ - dz * halfWidthMetres);
            coordinate(centreX + dx * halfWidthMetres); coordinate(centreZ + dz * halfWidthMetres);
            // Reject sub-ULP samples before any potentially expensive history sampling.
            for (int i = 0; i < (int) intervals; i++) {
                double a = (i - intervals / 2) * spacingMetres;
                double b = (i + 1 - intervals / 2) * spacingMetres;
                if (!(b > a) || (centreX + dx * a == centreX + dx * b
                        && centreZ + dz * a == centreZ + dz * b))
                    throw new IllegalArgumentException("Section coordinates collapse at this precision");
            }
        }
        public int sampleCount() { return (int) StrictMath.rint(2 * halfWidthMetres / spacingMetres) + 1; }
    }

    public record SampledSection(Request coordinates, String sourceIdentity,
                                 List<Double> lateralMetres, List<Double> bedMetres,
                                 String fingerprint) {
        public SampledSection {
            lateralMetres = List.copyOf(lateralMetres);
            bedMetres = List.copyOf(bedMetres);
        }
        public S2IceSectionMesh.Profile toMeshProfile(double iceSurface, boolean lockSideWalls,
                                                     double beta, String evidence, int layers) {
            return new S2IceSectionMesh.Profile(lateralMetres, bedMetres, iceSurface,
                    lockSideWalls, beta, evidence, layers);
        }
    }

    public SampledSection sample(Request request) {
        Objects.requireNonNull(request);
        int count = request.sampleCount();
        double length = StrictMath.hypot(request.flowX(), request.flowZ());
        double dx = -request.flowZ() / length, dz = request.flowX() / length;
        var lateral = new ArrayList<Double>(count);
        var bed = new ArrayList<Double>(count);
        for (int i = 0; i < count; i++) {
            double offset = (i - count / 2) * request.spacingMetres();
            lateral.add(offset);
            bed.add(bedrock(request.centreX() + dx * offset, request.centreZ() + dz * offset));
        }
        return new SampledSection(request, sourceIdentity, lateral, bed,
                fingerprint(request, lateral, bed));
    }

    /** Bilinear interpolation of integer-world bedrockY only; never rounded rockTop or cover. */
    private double bedrock(double x, double z) {
        int x0 = (int) StrictMath.floor(x), z0 = (int) StrictMath.floor(z);
        int x1 = (int) StrictMath.ceil(x), z1 = (int) StrictMath.ceil(z);
        double tx = x - x0, tz = z - z0;
        double a = history.sample(x0, z0).bedrockY();
        double b = x0 == x1 ? a : history.sample(x1, z0).bedrockY();
        double c = z0 == z1 ? a : history.sample(x0, z1).bedrockY();
        double d = z0 == z1 ? b : x0 == x1 ? c : history.sample(x1, z1).bedrockY();
        return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
    }

    private String fingerprint(Request r, List<Double> lateral, List<Double> bed) {
        try {
            var digest = MessageDigest.getInstance("SHA-256");
            digest.update((VERSION + "\n" + sourceIdentity + "\n").getBytes(StandardCharsets.UTF_8));
            digest.update(ByteBuffer.allocate(40).putDouble(r.centreX()).putDouble(r.centreZ())
                    .putInt(r.flowX()).putInt(r.flowZ()).putDouble(r.halfWidthMetres())
                    .putDouble(r.spacingMetres()).array());
            for (int i = 0; i < lateral.size(); i++)
                digest.update(ByteBuffer.allocate(16).putDouble(lateral.get(i)).putDouble(bed.get(i)).array());
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }

    private static void coordinate(double value) {
        if (!Double.isFinite(value) || Math.abs(value) > WORLD_LIMIT)
            throw new IllegalArgumentException("Section outside world coordinate envelope");
    }
}
