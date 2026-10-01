package com.geolab.worldgen.metre;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Connected final water/deposit bodies across the complete selected support.
 * Four-neighbour voxel connectivity is explicit. A censored body is not a
 * closed lake; a block proxy is not a glacial origin or grain-size measurement.
 * Only reads live approved columns, never creates geometry or write permission. */
public final class MetreSurfaceBodyObservation {
    public record Body(MetreSummitTopology.Point anchor, Set<String> labels,
                       MetreSummitTopology.Extent extent, long columns, long blockVolume,
                       String fingerprint, String scope) {
        public Body { labels = Set.copyOf(labels); }
    }
    private record Position(int x, int z) implements Comparable<Position> {
        @Override public int compareTo(Position p) {
            int order = Integer.compare(x, p.x); return order != 0 ? order : Integer.compare(z, p.z);
        }
    }
    private record Member(Position position, NativeMetreColumnSource.Column column) {}
    private static final int[][] SIDES = {{-1, 0}, {1, 0}, {0, -1}, {0, 1}};
    private MetreSurfaceBodyObservation() {}

    public static List<Body> observe(NativeMetreColumnSource source,
            List<StagedMetrePatch.Bounds> supports, int maximumColumns) {
        if (source == null || supports == null || supports.isEmpty() || maximumColumns < 1)
            throw new IllegalArgumentException("Missing approved body observation support");
        long count = 0;
        for (var b : supports) count = Math.addExact(count, (long) b.width() * b.depth());
        if (count > maximumColumns)
            throw new IllegalStateException("Native body observation budget exhausted");
        // Temporary survey only: no persistent duplicate whole-domain column cache.
        Map<Position, NativeMetreColumnSource.Column> survey = new HashMap<>();
        for (var b : supports) for (int dz = 0; dz < b.depth(); dz++) for (int dx = 0; dx < b.width(); dx++) {
            var p = new Position(b.minX() + dx, b.minZ() + dz);
            if (survey.put(p, source.column(p.x(), p.z())) != null)
                throw new IllegalArgumentException("Overlapping observed supports");
        }
        List<Body> result = new ArrayList<>();
        Set<Position> wetSeen = new HashSet<>(), depositSeen = new HashSet<>();
        for (var p : survey.keySet().stream().sorted().toList()) {
            var c = survey.get(p);
            if (c.waterFirstAirY().isPresent() && !wetSeen.contains(p))
                result.add(body(p, survey, wetSeen, true));
            if (!c.deposits().isEmpty() && !depositSeen.contains(p))
                result.add(body(p, survey, depositSeen, false));
        }
        result.sort(Comparator.comparing(Body::fingerprint));
        return List.copyOf(result);
    }

    private static Body body(Position start, Map<Position, NativeMetreColumnSource.Column> survey,
                             Set<Position> seen, boolean water) {
        var first = survey.get(start);
        List<Member> members = new ArrayList<>();
        ArrayDeque<Position> queue = new ArrayDeque<>(); queue.add(start); seen.add(start);
        boolean censored = false, retained = true;
        long volume = 0;
        Member anchor = null;
        while (!queue.isEmpty()) {
            Position p = queue.remove(); var column = survey.get(p); var member = new Member(p, column);
            members.add(member);
            long thickness = water ? (long) column.waterFirstAirY().orElseThrow() - column.solidTopY() - 1
                    : (long) column.solidTopY() - column.substrateTopY();
            volume = Math.addExact(volume, thickness);
            // Deepest/thickest realized column; coordinate order settles ties.
            long best = anchor == null ? -1 : water
                    ? (long) anchor.column().waterFirstAirY().orElseThrow() - anchor.column().solidTopY() - 1
                    : (long) anchor.column().solidTopY() - anchor.column().substrateTopY();
            if (thickness > best || (thickness == best && p.compareTo(anchor.position()) < 0)) anchor = member;
            for (int[] side : SIDES) {
                long nx = (long) p.x() + side[0], nz = (long) p.z() + side[1];
                var other = nx < Integer.MIN_VALUE || nx > Integer.MAX_VALUE || nz < Integer.MIN_VALUE || nz > Integer.MAX_VALUE
                        ? null : new Position((int) nx, (int) nz);
                var adjacent = other == null ? null : survey.get(other);
                if (adjacent == null) { censored = true; continue; }
                if (water && (long) adjacent.solidTopY() < (long) column.waterFirstAirY().orElseThrow() - 1
                        && !sameBody(first, adjacent, true)) retained = false;
                if (sameBody(first, adjacent, water) && seen.add(other)) queue.add(other);
            }
        }
        Set<String> labels = new HashSet<>();
        labels.add(water ? "geolab:standing_water" : "geolab:deposited_body");
        if (water && retained && !censored) {
            labels.add("geolab:enclosed_water");
            if (members.stream().allMatch(m -> m.column().deposits().isEmpty())) labels.add("geolab:bedrock_pool");
        }
        if (!water) labels.add("geolab:deposit_" + first.deposits().get(0).material().name().toLowerCase(java.util.Locale.ROOT));
        var p = anchor.position(); var column = anchor.column();
        return new Body(new MetreSummitTopology.Point(p.x(), p.z(), column.solidTopY()), labels,
                censored ? MetreSummitTopology.Extent.BOUNDARY_CENSORED : MetreSummitTopology.Extent.CLOSED_IN_SUPPORT,
                members.size(), volume, fingerprint(water, members), water
                ? "approved equal-head four-neighbour standing water; voxel retention only, fluid ticks and glacial origin unverified"
                : "approved connected funded deposit intervals; block proxy and source preserved, geomorphic origin unclassified");
    }

    private static boolean sameBody(NativeMetreColumnSource.Column a, NativeMetreColumnSource.Column b, boolean water) {
        if (water) return a.waterFirstAirY().equals(b.waterFirstAirY());
        if (b.deposits().isEmpty()) return false;
        var first = a.deposits().get(0); var other = b.deposits().get(0);
        return first.geometryRelation().equals(other.geometryRelation()) && first.source().equals(other.source())
                && first.material() == other.material() && first.depositId().equals(other.depositId());
    }
    private static String fingerprint(boolean water, List<Member> members) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            add(md, "native-final-body-v1/" + water);
            for (var m : members.stream().sorted(Comparator.comparing(Member::position)).toList()) {
                add(md, m.position().toString()); add(md, m.column().toString());
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static void add(MessageDigest md, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        md.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); md.update(bytes);
    }
}
