package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;

/** Describes hypothetical inherited bare-rock geometry; infers no glacier or valley origin.
 * Exact field agreement checks consistency, not geological provenance authentication. */
public final class S2InheritedAxisSections {
    public static final String VERSION = "s2-inherited-axis-sections-v1";
    public static final int MAX_NODES = 262_144;
    public static final int MAX_SECTIONS = 128;
    public static final int MAX_SAMPLES = 32_640;
    public static final long MAX_WORK = 20_000_000;
    public enum Status { COMPLETE, REJECTED, CANCELLED, WORK_BUDGET }
    /** Tangent and junction interpretation belong to the selected axis, including its endpoints. */
    public record Section(String axisId, int stationIndex, S2InheritedValleyAxis.Point3 centre,
                          int tangentGridX, int tangentGridZ, S2IceSectionProfile.SampledSection profile) {}
    public record Result(Status status, String sourceIdentity, String networkFingerprint,
                         String axisFingerprint, String axisId, int tangentRadiusNodes,
                         List<Section> sections, String fingerprint) {
        public Result { sections = List.copyOf(sections); }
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
    private S2InheritedAxisSections() {}

    public static Result sample(S2DrainageSurvey.Network network, long seed, String axisId,
                                List<Integer> stationIndices, double halfWidthMetres, double spacingMetres,
                                int tangentRadiusNodes, long maxWork, BooleanSupplier cancelled) {
        try {
            Objects.requireNonNull(cancelled);
            if (maxWork < 1 || maxWork > MAX_WORK) throw new Halt(Status.WORK_BUDGET);
            Work work = new Work(maxWork, cancelled);
            work.step();
            String identity = S2InheritedRelief.VERSION + "/seed=" + seed;
            require(network != null && identity.equals(network.sourceIdentity()) && network.nodes().size() <= MAX_NODES);
            require(axisId != null && stationIndices != null && !stationIndices.isEmpty()
                    && stationIndices.size() <= MAX_SECTIONS && tangentRadiusNodes > 0 && tangentRadiusNodes <= MAX_NODES);
            stationIndices = List.copyOf(stationIndices);
            var axes = S2InheritedValleyAxis.compile(network, work.remaining, () -> { work.step(); return false; });
            if (axes.status() != S2InheritedValleyAxis.Status.COMPLETE)
                throw new Halt(Status.valueOf(axes.status().name()));
            var relief = new S2InheritedRelief(seed);
            for (var node : network.nodes()) {
                work.step();
                require(node.surfaceY() == relief.elevation(node.point().gridX() * 4.0, node.point().gridZ() * 4.0));
            }
            S2InheritedValleyAxis.Axis selected = null;
            for (var axis : axes.axes()) { work.step(); if (axis.id().equals(axisId)) selected = axis; }
            require(selected != null);
            var points = selected.headToTerminal();
            var requests = new ArrayList<S2IceSectionProfile.Request>();
            var seen = new HashSet<Integer>();
            long samples = 0;
            for (Integer index : stationIndices) {
                work.step();
                require(index != null && index >= 0 && index < points.size() && seen.add(index));
                var centre = points.get(index);
                var a = points.get(Math.max(0, index - tangentRadiusNodes));
                var b = points.get((int) Math.min(points.size() - 1L, (long) index + tangentRadiusNodes));
                int tx = Math.toIntExact(Math.round((b.x() - a.x()) / 4));
                int tz = Math.toIntExact(Math.round((b.z() - a.z()) / 4));
                var request = new S2IceSectionProfile.Request(centre.x(), centre.z(), tx, tz, halfWidthMetres, spacingMetres);
                samples += request.sampleCount();
                require(samples <= MAX_SAMPLES);
                requests.add(request);
            }
            var sampler = new S2IceSectionProfile((x, z) -> { work.step(); return relief.elevation(x, z); }, identity);
            var sections = new ArrayList<Section>();
            MessageDigest digest = digest();
            for (String value : List.of(VERSION, identity, network.fingerprint(), axes.fingerprint(), axisId,
                    "radius=" + tangentRadiusNodes)) hash(digest, value);
            for (int i = 0; i < requests.size(); i++) {
                work.step();
                var request = requests.get(i);
                int index = stationIndices.get(i);
                var section = new Section(axisId, index, points.get(index), request.flowX(), request.flowZ(), sampler.sample(request));
                sections.add(section);
                hash(digest, section.axisId()); hash(digest, Integer.toString(index));
                hash(digest, section.centre().toString()); hash(digest, request.toString());
                hash(digest, section.profile().fingerprint());
            }
            work.step();
            return new Result(Status.COMPLETE, identity, network.fingerprint(), axes.fingerprint(), axisId,
                    tangentRadiusNodes, sections, HexFormat.of().formatHex(digest.digest()));
        } catch (Halt halt) { return empty(halt.status); }
        catch (IllegalArgumentException | NullPointerException | ArithmeticException invalid) { return empty(Status.REJECTED); }
    }
    private static void require(boolean value) { if (!value) throw new IllegalArgumentException("Invalid inherited section request"); }
    private static Result empty(Status status) { return new Result(status, null, null, null, null, 0, List.of(), null); }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void hash(MessageDigest digest, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        digest.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); digest.update(bytes);
    }
}
