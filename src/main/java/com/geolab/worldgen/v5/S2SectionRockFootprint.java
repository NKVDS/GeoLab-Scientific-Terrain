package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Geometric bridge for the existing unit-along-flow-width section diagnostic.
 * Assumes constant bed slope and uniform mean erosion within each bed-edge strip.
 * Maps horizontal overlap, not 3D fracture volumes, glacier existence or headwall retreat. */
public final class S2SectionRockFootprint {
    public static final String VERSION = "s2-section-rock-footprint-v1";
    public static final int CELL_METRES = 4, MAX_CANDIDATE_CELLS = 16_384;
    private static final double WORLD_LIMIT = 30_000_000, AREA_TOLERANCE = 1e-10;
    private S2SectionRockFootprint() {}

    /** Cell supports are [4*x,4*(x+1)) by [4*z,4*(z+1)); boundary lines have zero area. */
    public record Coverage(S2SharedRockLedger.Cell cell, double projectedAreaSquareMetres, double fraction) {}
    public record EdgeFootprint(int bedEdgeIndex, double projectedAreaSquareMetres,
                                List<Coverage> coverage) {
        public EdgeFootprint { coverage = List.copyOf(coverage); }
    }
    public record Footprint(String sourceIdentity, String profileFingerprint, String meshFingerprint,
                            List<EdgeFootprint> edges, int candidateCellVisits, String fingerprint) {
        public Footprint { edges = List.copyOf(edges); }
        public List<S2SharedRockLedger.Assignment> assignments() {
            var result = new ArrayList<S2SharedRockLedger.Assignment>();
            for (var edge : edges) for (var coverage : edge.coverage())
                result.add(new S2SharedRockLedger.Assignment(edge.bedEdgeIndex(), coverage.cell(), coverage.fraction()));
            return List.copyOf(result);
        }
    }
    public record LocatedSection(String id, S2IceSectionProfile.SampledSection source,
                                 S2GlacialSectionScenario.Result scenario, S2IceErosionLedger.Inputs erosion) {}
    public record MappedSection(String id, Footprint footprint) {}
    public record Result(String sourceIdentity, List<MappedSection> sections, S2SharedRockLedger.Result ledger) {
        public Result { sections = List.copyOf(sections); }
    }
    private record Point(double x, double z) {}
    private record SectionLine(String sourceIdentity, long ax, long az, long bx, long bz) {}

    /** Consistency-only geometry entry: source identity is not authenticated here. */
    public static Footprint compile(S2IceSectionProfile.SampledSection source,
                                    S2IceSectionMesh.Profile profile, BooleanSupplier cancelled) {
        Objects.requireNonNull(source); Objects.requireNonNull(profile); Objects.requireNonNull(cancelled);
        poll(cancelled); validateSnapshot(source, cancelled);
        require(source.lateralMetres().equals(profile.lateralMetres()) && source.bedMetres().equals(profile.bedMetres()));
        var mesh = S2IceSectionMesh.build(profile);
        var request = source.coordinates();
        double norm = StrictMath.hypot(request.flowX(), request.flowZ());
        double fx = request.flowX() / norm, fz = request.flowZ() / norm;
        double lx = -fz, lz = fx;
        var output = new ArrayList<EdgeFootprint>();
        int visits = 0, assignments = 0;
        var digest = digest();
        for (String value : List.of(VERSION, source.sourceIdentity(), source.fingerprint(), mesh.geometryFingerprint())) hash(digest, value);
        for (int edgeIndex = 0; edgeIndex < mesh.bedEdges().size(); edgeIndex++) {
            poll(cancelled);
            var edge = mesh.bedEdges().get(edgeIndex);
            double a = mesh.vertices().get(edge.a()).yMetres();
            double b = mesh.vertices().get(edge.b()).yMetres();
            require(b > a);
            // Coordinates stay relative to the section centre, avoiding world-sized area products.
            var strip = List.of(new Point(lx * a - fx * .5, lz * a - fz * .5),
                    new Point(lx * b - fx * .5, lz * b - fz * .5),
                    new Point(lx * b + fx * .5, lz * b + fz * .5),
                    new Point(lx * a + fx * .5, lz * a + fz * .5));
            double minX = Double.POSITIVE_INFINITY, minZ = Double.POSITIVE_INFINITY;
            double maxX = Double.NEGATIVE_INFINITY, maxZ = Double.NEGATIVE_INFINITY;
            for (Point point : strip) {
                double x = request.centreX() + point.x(), z = request.centreZ() + point.z();
                require(Double.isFinite(x) && Double.isFinite(z) && Math.abs(x) <= WORLD_LIMIT && Math.abs(z) <= WORLD_LIMIT);
                minX = Math.min(minX, x); maxX = Math.max(maxX, x);
                minZ = Math.min(minZ, z); maxZ = Math.max(maxZ, z);
            }
            int x0 = grid(minX), x1 = grid(maxX), z0 = grid(minZ), z1 = grid(maxZ);
            long candidates = ((long) x1 - x0 + 1) * ((long) z1 - z0 + 1);
            require(candidates > 0 && candidates <= MAX_CANDIDATE_CELLS - visits);
            visits += (int) candidates;
            double projectedArea = b - a; // Along-flow width is exactly one metre.
            nearArea(area(strip), projectedArea);
            var pieces = new ArrayList<Coverage>();
            double covered = 0;
            for (int gz = z0; gz <= z1; gz++) for (int gx = x0; gx <= x1; gx++) {
                poll(cancelled);
                double left = gx * 4.0 - request.centreX(), bottom = gz * 4.0 - request.centreZ();
                var polygon = clip(strip, 0, left, true);
                polygon = clip(polygon, 0, left + 4, false);
                polygon = clip(polygon, 1, bottom, true);
                polygon = clip(polygon, 1, bottom + 4, false);
                double overlap = area(polygon);
                require(Double.isFinite(overlap) && overlap >= 0 && overlap <= 16 + AREA_TOLERANCE * 16);
                if (overlap == 0) continue;
                require(++assignments <= S2SharedRockLedger.MAX_ASSIGNMENTS);
                pieces.add(new Coverage(new S2SharedRockLedger.Cell(gx, gz), overlap, 0));
                covered += overlap;
            }
            require(!pieces.isEmpty()); nearArea(covered, projectedArea);
            var normalized = new ArrayList<Coverage>();
            for (Coverage piece : pieces) {
                poll(cancelled);
                // Only area roundoff is normalized; incomplete supports were rejected above.
                double fraction = piece.projectedAreaSquareMetres() / covered;
                require(Double.isFinite(fraction) && fraction > 0 && fraction <= 1);
                var item = new Coverage(piece.cell(), piece.projectedAreaSquareMetres(), fraction);
                normalized.add(item); hash(digest, edgeIndex + ":" + item);
            }
            output.add(new EdgeFootprint(edgeIndex, projectedArea, normalized));
        }
        poll(cancelled);
        return new Footprint(source.sourceIdentity(), source.fingerprint(), mesh.geometryFingerprint(),
                output, visits, HexFormat.of().formatHex(digest.digest()));
    }

    /** Resample the exact inherited field before mapping; hypothetical ice is still not authenticated. */
    public static Footprint compileInherited(long seed, S2IceSectionProfile.SampledSection source,
                                             S2IceSectionMesh.Profile profile, BooleanSupplier cancelled) {
        Objects.requireNonNull(source); Objects.requireNonNull(cancelled); poll(cancelled);
        String identity = S2InheritedRelief.VERSION + "/seed=" + seed;
        require(identity.equals(source.sourceIdentity())
                || (identity + "/uncalibrated-pre-ice-hypothesis").equals(source.sourceIdentity()));
        var relief = new S2InheritedRelief(seed);
        var measured = new S2IceSectionProfile((x, z) -> { poll(cancelled); return relief.elevation(x, z); },
                source.sourceIdentity()).sample(source.coordinates());
        require(measured.equals(source));
        return compile(source, profile, cancelled);
    }

    /** Direct assembly with computed assignments; never accepts a caller-supplied mapping table.
     * Inventories and ice/erosion scenarios remain explicit, uncalibrated caller inputs. */
    public static Result evaluateInherited(long seed, String epochId, double durationYears,
                                           List<S2SharedRockLedger.Stock> stocks, List<LocatedSection> sections,
                                           BooleanSupplier cancelled) {
        Objects.requireNonNull(cancelled); Objects.requireNonNull(stocks); Objects.requireNonNull(sections);
        poll(cancelled);
        require(!sections.isEmpty() && sections.size() <= S2SharedRockLedger.MAX_SECTIONS
                && !stocks.isEmpty() && stocks.size() <= S2SharedRockLedger.MAX_CELLS);
        var ordered = new ArrayList<>(sections);
        for (LocatedSection section : ordered) {
            poll(cancelled); Objects.requireNonNull(section);
            require(section.id() != null && !section.id().isBlank() && section.id().length() <= 4096);
            require(section.scenario() != null && section.scenario().status() == S2GlacialSectionScenario.Status.COMPLETE);
        }
        ordered.sort(Comparator.comparing(LocatedSection::id));
        var mapped = new ArrayList<MappedSection>();
        var prepared = new ArrayList<S2SharedRockLedger.Section>();
        var digest = digest(); hash(digest, VERSION);
        int assignmentCount = 0;
        String previousId = null;
        String sourceIdentity = ordered.getFirst().source().sourceIdentity();
        String baseIdentity = S2InheritedRelief.VERSION + "/seed=" + seed;
        require(baseIdentity.equals(sourceIdentity)
                || (baseIdentity + "/uncalibrated-pre-ice-hypothesis").equals(sourceIdentity));
        var physicalSections = new HashSet<SectionLine>();
        for (LocatedSection section : ordered) {
            poll(cancelled); require(!section.id().equals(previousId)); previousId = section.id();
            require(sourceIdentity.equals(section.source().sourceIdentity())
                    && physicalSections.add(sectionLine(section.source())));
            var footprint = compileInherited(seed, section.source(), section.scenario().profile(), cancelled);
            var assignments = footprint.assignments();
            assignmentCount = Math.addExact(assignmentCount, assignments.size());
            require(assignmentCount <= S2SharedRockLedger.MAX_ASSIGNMENTS);
            prepared.add(new S2SharedRockLedger.Section(section.id(), section.scenario(), section.erosion(), assignments));
            mapped.add(new MappedSection(section.id(), footprint));
            hash(digest, section.id()); hash(digest, footprint.fingerprint());
        }
        String evidence = VERSION + "/computed-unit-width-footprints/" + HexFormat.of().formatHex(digest.digest());
        var ledger = S2SharedRockLedger.evaluate(new S2SharedRockLedger.Epoch(sourceIdentity, epochId, durationYears,
                evidence, stocks, prepared), cancelled);
        poll(cancelled); return new Result(sourceIdentity, mapped, ledger);
    }

    private static SectionLine sectionLine(S2IceSectionProfile.SampledSection source) {
        var request = Objects.requireNonNull(source).coordinates();
        Objects.requireNonNull(request);
        double norm = StrictMath.hypot(request.flowX(), request.flowZ());
        double dx = -request.flowZ() / norm, dz = request.flowX() / norm;
        double ax = canonicalZero(request.centreX() - dx * request.halfWidthMetres());
        double az = canonicalZero(request.centreZ() - dz * request.halfWidthMetres());
        double bx = canonicalZero(request.centreX() + dx * request.halfWidthMetres());
        double bz = canonicalZero(request.centreZ() + dz * request.halfWidthMetres());
        if (Double.compare(ax, bx) > 0 || (ax == bx && Double.compare(az, bz) > 0)) {
            double swap = ax; ax = bx; bx = swap;
            swap = az; az = bz; bz = swap;
        }
        return new SectionLine(source.sourceIdentity(), Double.doubleToLongBits(ax),
                Double.doubleToLongBits(az), Double.doubleToLongBits(bx), Double.doubleToLongBits(bz));
    }
    private static double canonicalZero(double value) { return value == 0 ? 0 : value; }

    private static void validateSnapshot(S2IceSectionProfile.SampledSection source, BooleanSupplier cancelled) {
        require(source.coordinates() != null && source.sourceIdentity() != null && !source.sourceIdentity().isBlank()
                && source.sourceIdentity().length() <= 4096);
        var r = source.coordinates();
        require(source.lateralMetres().size() == r.sampleCount() && source.bedMetres().size() == r.sampleCount());
        var digest = digest();
        digest.update((S2IceSectionProfile.VERSION + "\n" + source.sourceIdentity() + "\n").getBytes(StandardCharsets.UTF_8));
        digest.update(ByteBuffer.allocate(40).putDouble(r.centreX()).putDouble(r.centreZ())
                .putInt(r.flowX()).putInt(r.flowZ()).putDouble(r.halfWidthMetres()).putDouble(r.spacingMetres()).array());
        for (int i = 0; i < r.sampleCount(); i++) {
            poll(cancelled);
            double lateral = source.lateralMetres().get(i), bed = source.bedMetres().get(i);
            require(lateral == (i - r.sampleCount() / 2) * r.spacingMetres() && Double.isFinite(bed));
            digest.update(ByteBuffer.allocate(16).putDouble(lateral).putDouble(bed).array());
        }
        require(HexFormat.of().formatHex(digest.digest()).equals(source.fingerprint()));
    }

    // Same convex half-plane clipping construction used by GlobalFinalHydrology,
    // kept local to avoid pulling the hydrology/world-generation graph into S2 geometry.
    private static List<Point> clip(List<Point> input, int axis, double boundary, boolean keepGreater) {
        if (input.isEmpty()) return input;
        var output = new ArrayList<Point>(); Point before = input.getLast();
        double old = coordinate(before, axis);
        boolean oldInside = keepGreater ? old >= boundary : old <= boundary;
        for (Point point : input) {
            double current = coordinate(point, axis);
            boolean inside = keepGreater ? current >= boundary : current <= boundary;
            if (inside != oldInside) {
                double t = (boundary - old) / (current - old);
                output.add(new Point(axis == 0 ? boundary : before.x() + t * (point.x() - before.x()),
                        axis == 1 ? boundary : before.z() + t * (point.z() - before.z())));
            }
            if (inside) output.add(point);
            before = point; old = current; oldInside = inside;
        }
        return output;
    }
    private static double coordinate(Point point, int axis) { return axis == 0 ? point.x() : point.z(); }
    private static double area(List<Point> polygon) {
        if (polygon.size() < 3) return 0;
        double twice = 0; Point a = polygon.getFirst();
        for (int i = 1; i + 1 < polygon.size(); i++) {
            Point b = polygon.get(i), c = polygon.get(i + 1);
            twice += Math.abs((b.x() - a.x()) * (c.z() - a.z()) - (b.z() - a.z()) * (c.x() - a.x()));
        }
        return twice / 2;
    }
    private static int grid(double coordinate) { return (int) StrictMath.floor(coordinate / CELL_METRES); }
    private static void nearArea(double actual, double expected) {
        require(Double.isFinite(actual) && Double.isFinite(expected) && expected > 0
                && Math.abs(actual - expected) <= Math.max(AREA_TOLERANCE * expected, 32 * Math.ulp(expected)));
    }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Invalid or unsupported unit-width section footprint"); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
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
