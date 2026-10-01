package com.geolab.worldgen.metre;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

/**
 * Native model-metre valley substrate for P1/H3, independent of the old V3
 * height window. The parent supplies a drainage graph, disjoint local
 * catchment areas and a pre-erosion host. This class does not choose a biome,
 * invent ice history, assign exhibit roles or stamp a repeated valley tile.
 * Width and wall parameters below are explicit teaching proxies, not a
 * calibrated ice-flow solution. No terrain heights are clipped or rescaled.
 */
public final class MetreValleyNetwork {
    public static final String VERSION = "native-metre-valley-v4";

    public record Point(double x, double z) {
        public Point { finite(x, z); }
        double distance(Point b) { return Math.hypot(x - b.x, z - b.z); }
    }

    /** Each local area is credited once, then accumulated downstream. */
    public record Node(String id, Point position, double bedY, double localAreaSquareMetres,
                       double rockResistance, double historicalIceWork, double lateralContrast) {
        public Node {
            text(id); java.util.Objects.requireNonNull(position);
            finite(bedY, localAreaSquareMetres, rockResistance, historicalIceWork, lateralContrast);
            if (localAreaSquareMetres <= 0 || rockResistance < 0 || rockResistance > 1
                    || historicalIceWork < 0 || historicalIceWork > 1 || Math.abs(lateralContrast) > .4)
                throw new IllegalArgumentException("Invalid metre valley parent conditions");
        }
    }

    /** Ordered from upstream to downstream, with the exact shared node at each end. */
    public record Reach(String id, String upstream, String downstream, List<Point> centreline) {
        public Reach {
            text(id); text(upstream); text(downstream); centreline = List.copyOf(centreline);
            if (upstream.equals(downstream) || centreline.size() < 2)
                throw new IllegalArgumentException("Reach needs distinct ends and a centreline");
        }
    }

    public record Settings(double hostMinY, double hostMaxY, double floorWidthCoefficient,
                           double wallSoftnessMetres, int maximumSegments, int maximumIndexEntries) {
        public Settings {
            finite(hostMinY, hostMaxY, floorWidthCoefficient, wallSoftnessMetres);
            if (hostMaxY <= hostMinY || floorWidthCoefficient <= 0 || wallSoftnessMetres <= 0
                    || maximumSegments < 1 || maximumIndexEntries < 1)
                throw new IllegalArgumentException("Invalid valley support budget");
        }
        public static Settings prototype() { return new Settings(600, 4000, .10, 100, 512, 500_000); }
    }

    @FunctionalInterface public interface Host { double height(double x, double z); }
    public record Column(double hostY, double surfaceY, String controllingReach) {
        public double removalMetres() { return hostY - surfaceY; }
    }
    public record Section(double bedY, double floorHalfWidthMetres, double leftSlope,
                          double rightSlope, double contributingAreaSquareMetres) {}
    /** step=1 counts actual quantized columns; coarser steps are estimates, never block evidence. */
    public record ErosionWitness(long sampledColumns, long removedBlockEquivalent, int stepMetres,
                                 boolean exactColumnCount) {}
    /** Analytic centreline observation, not an in-game player/collision/visibility witness. */
    public record RouteWitness(double horizontalMetres, double descentMetres, double ascentMetres,
                               double maximumSampledGradient, int upwardBlockJumps) {}
    private record Cell(int x, int z) {}
    private record Segment(Reach reach, Node up, Node down, Point a, Point b,
                           double startFraction, double endFraction, double upArea, double downArea) {}
    private static final double INDEX_METRES = 512;
    private final Settings settings;
    private final Map<String, Node> nodes;
    private final Map<String, Reach> reaches;
    private final Map<String, Double> areas;
    private final Map<Cell, List<Segment>> index;
    private final String fingerprint;
    private final String hostFingerprint;
    private final Map<String, MetreValleyGrade> grades;
    private final Map<String, MetreValleySection> sections;

    public MetreValleyNetwork(List<Node> inputNodes, List<Reach> inputReaches,
                             Settings settings, String hostFingerprint) {
        this(inputNodes, inputReaches, settings, hostFingerprint, Map.of());
    }

    /** Optional explicitly inherited long profiles; every key must name a real reach. */
    public MetreValleyNetwork(List<Node> inputNodes, List<Reach> inputReaches,
                             Settings settings, String hostFingerprint, Map<String, MetreValleyGrade> grades) {
        this(inputNodes, inputReaches, settings, hostFingerprint, grades, Map.of());
    }

    public MetreValleyNetwork(List<Node> inputNodes, List<Reach> inputReaches,
                             Settings settings, String hostFingerprint, Map<String, MetreValleyGrade> grades,
                             Map<String, MetreValleySection> sections) {
        this.settings = java.util.Objects.requireNonNull(settings);
        this.grades = Map.copyOf(grades);
        this.sections = Map.copyOf(sections);
        text(hostFingerprint); this.hostFingerprint = hostFingerprint;
        var ns = new LinkedHashMap<String, Node>();
        inputNodes.stream().sorted(Comparator.comparing(Node::id)).forEach(n -> {
            if (ns.putIfAbsent(n.id, n) != null) throw new IllegalArgumentException("Duplicate node " + n.id);
            if (n.bedY < settings.hostMinY || n.bedY > settings.hostMaxY)
                throw new IllegalArgumentException("Parent bed lies outside the declared vertical envelope");
        });
        if (ns.size() < 2) throw new IllegalArgumentException("Missing drainage nodes");
        nodes = Map.copyOf(ns);
        var rs = new LinkedHashMap<String, Reach>();
        var outgoing = new HashMap<String, Reach>();
        var incomingCount = new HashMap<String, Integer>();
        ns.keySet().forEach(n -> incomingCount.put(n, 0));
        for (Reach r : inputReaches.stream().sorted(Comparator.comparing(Reach::id)).toList()) {
            Node up = ns.get(r.upstream), down = ns.get(r.downstream);
            if (up == null || down == null || rs.putIfAbsent(r.id, r) != null)
                throw new IllegalArgumentException("Missing/duplicate reach identity");
            if (!r.centreline.getFirst().equals(up.position) || !r.centreline.getLast().equals(down.position))
                throw new IllegalArgumentException("Reach endpoint is not its parent boundary port");
            if (up.bedY <= down.bedY) throw new IllegalArgumentException("Valley must descend downstream");
            if (outgoing.putIfAbsent(up.id, r) != null) throw new IllegalArgumentException("Unmodelled flow split");
            incomingCount.merge(down.id, 1, Integer::sum);
        }
        if (ns.keySet().stream().filter(n -> !outgoing.containsKey(n)).count() != 1)
            throw new IllegalArgumentException("Prototype requires one declared drainage terminal");
        reaches = Map.copyOf(rs);
        if (!reaches.keySet().containsAll(this.grades.keySet())
                || this.grades.values().stream().map(MetreValleyGrade::processId).distinct().count() != this.grades.size())
            throw new IllegalArgumentException("Unknown grade reach or duplicate erosion process identity");
        if (!reaches.keySet().containsAll(this.sections.keySet())
                || this.sections.values().stream().map(MetreValleySection::processId).distinct().count() != this.sections.size()
                || this.sections.values().stream().anyMatch(s -> this.grades.values().stream()
                    .anyMatch(g -> g.processId().equals(s.processId()))))
            throw new IllegalArgumentException("Unknown section reach or duplicate process identity");
        var accumulated = new HashMap<String, Double>();
        ns.values().forEach(n -> accumulated.put(n.id, n.localAreaSquareMetres));
        var ready = new PriorityQueue<String>();
        incomingCount.forEach((id, count) -> { if (count == 0) ready.add(id); });
        int visited = 0;
        while (!ready.isEmpty()) {
            String id = ready.remove(); visited++;
            Reach r = outgoing.get(id);
            if (r != null) {
                accumulated.merge(r.downstream, accumulated.get(id), Double::sum);
                if (!Double.isFinite(accumulated.get(r.downstream))) throw new IllegalArgumentException("Area overflow");
                if (incomingCount.merge(r.downstream, -1, Integer::sum) == 0) ready.add(r.downstream);
            }
        }
        if (visited != ns.size()) throw new IllegalArgumentException("Drainage cycle or unreachable component");
        areas = Map.copyOf(accumulated);
        var segments = new ArrayList<Segment>();
        for (Reach r : rs.values()) {
            double length = length(r), traversed = 0;
            Node up = ns.get(r.upstream), down = ns.get(r.downstream);
            for (int i = 1; i < r.centreline.size(); i++) {
                Point a = r.centreline.get(i - 1), b = r.centreline.get(i);
                double part = a.distance(b);
                if (part <= 0) throw new IllegalArgumentException("Zero-length valley segment");
                if (segments.size() == settings.maximumSegments) throw new IllegalArgumentException("Segment work budget exhausted");
                segments.add(new Segment(r, up, down, a, b, traversed / length, (traversed + part) / length,
                        areas.get(up.id), areas.get(down.id)));
                traversed += part;
            }
        }
        if (segments.isEmpty()) throw new IllegalArgumentException("Empty drainage graph");
        rejectCrossings(segments);
        var mutableIndex = new HashMap<Cell, List<Segment>>();
        int entries = 0;
        for (Segment s : segments) {
            MetreValleySection profile = this.sections.get(s.reach.id);
            // Endpoints alone cannot bound an interior widening or shoulder.
            // Bound all interpolated parent terms independently, conservatively.
            double floor = settings.floorWidthCoefficient * Math.sqrt(Math.max(s.upArea, s.downArea))
                    * Math.max(s.up.historicalIceWork, s.down.historicalIceWork)
                    * (profile == null ? 1 : profile.maximumFloorFactor());
            double minSlope = Math.min(.42 + .4 * s.up.rockResistance, .42 + .4 * s.down.rockResistance)
                    * (1 - Math.max(Math.abs(s.up.lateralContrast), Math.abs(s.down.lateralContrast)))
                    * (profile == null ? 1 : profile.minimumWallFactor());
            // Outside this analytically bounded radius the cut is above every
            // admitted host height. Indexing cannot truncate a valley wall.
            double radius = floor + settings.wallSoftnessMetres
                    + (settings.hostMaxY - Math.min(s.up.bedY, s.down.bedY)
                        + (profile == null ? 0 : profile.maximumShoulderLowering())) / minSlope;
            int minX = cell(Math.min(s.a.x, s.b.x) - radius), maxX = cell(Math.max(s.a.x, s.b.x) + radius);
            int minZ = cell(Math.min(s.a.z, s.b.z) - radius), maxZ = cell(Math.max(s.a.z, s.b.z) + radius);
            long count = ((long) maxX - minX + 1) * ((long) maxZ - minZ + 1);
            if (count > settings.maximumIndexEntries - entries)
                throw new IllegalArgumentException("Spatial work budget exhausted; no reduced-support fallback");
            for (int z = minZ; z <= maxZ; z++) for (int x = minX; x <= maxX; x++) {
                mutableIndex.computeIfAbsent(new Cell(x, z), ignored -> new ArrayList<>()).add(s); entries++;
            }
        }
        var frozen = new HashMap<Cell, List<Segment>>();
        mutableIndex.forEach((key, values) -> frozen.put(key, List.copyOf(values)));
        index = Map.copyOf(frozen);
        fingerprint = digest(ns, rs);
    }

    public String fingerprint() { return fingerprint; }
    public Map<String, Double> contributingAreas() { return areas; }
    public Map<String, Reach> reaches() { return reaches; }
    public Map<String, MetreValleyGrade> grades() { return grades; }
    public Map<String, Node> nodes() { return nodes; }
    public Map<String, MetreValleySection> sections() { return sections; }

    /** Replace longitudinal proposals while preserving every discovered node, area and port. */
    public MetreValleyNetwork withGrades(Map<String, MetreValleyGrade> profiles) {
        return new MetreValleyNetwork(new ArrayList<>(nodes.values()), new ArrayList<>(reaches.values()),
                settings, hostFingerprint, profiles, sections);
    }

    public MetreValleyNetwork withSections(Map<String, MetreValleySection> profiles) {
        return new MetreValleyNetwork(new ArrayList<>(nodes.values()), new ArrayList<>(reaches.values()),
                settings, hostFingerprint, grades, profiles);
    }
    public MetreValleyNetwork withMorphology(Map<String, MetreValleyGrade> longProfiles,
                                            Map<String, MetreValleySection> crossSections) {
        return new MetreValleyNetwork(new ArrayList<>(nodes.values()), new ArrayList<>(reaches.values()),
                settings, hostFingerprint, longProfiles, crossSections);
    }

    /** Actual native centreline/tangent at an arc-length fraction, including curved reaches. */
    public record Frame(Point position, double tangentX, double tangentZ) {}
    public Frame frame(String reachId, double fraction) {
        if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1)
            throw new IllegalArgumentException("Outside native reach");
        Reach r = reaches.get(reachId);
        if (r == null) throw new IllegalArgumentException("Unknown reach");
        double target = fraction * length(r), walked = 0;
        for (int i = 1; i < r.centreline.size(); i++) {
            Point a = r.centreline.get(i - 1), b = r.centreline.get(i);
            double part = a.distance(b);
            if (walked + part >= target || i == r.centreline.size() - 1) {
                double t = Math.max(0, Math.min(1, (target - walked) / part));
                return new Frame(new Point(lerp(a.x, b.x, t), lerp(a.z, b.z, t)),
                        (b.x - a.x) / part, (b.z - a.z) / part);
            }
            walked += part;
        }
        throw new AssertionError("Validated native reach is empty");
    }

    /** A same-fingerprint host must be used for staging, consumers and witnesses. */
    public Column column(double x, double z, Host host, String fingerprintOfHost) {
        finite(x, z);
        if (!hostFingerprint.equals(fingerprintOfHost)) throw new IllegalArgumentException("Host fingerprint changed");
        double hostY = host.height(x, z); finite(hostY);
        if (hostY < settings.hostMinY || hostY > settings.hostMaxY)
            throw new IllegalArgumentException("Host outside declared envelope; clipping is forbidden");
        double surface = hostY;
        String owner = null;
        for (Segment s : index.getOrDefault(new Cell(cell(x), cell(z)), List.of())) {
            double dx = s.b.x - s.a.x, dz = s.b.z - s.a.z, squared = dx * dx + dz * dz;
            double t = Math.max(0, Math.min(1, ((x - s.a.x) * dx + (z - s.a.z) * dz) / squared));
            double px = x - lerp(s.a.x, s.b.x, t), pz = z - lerp(s.a.z, s.b.z, t);
            double distance = Math.hypot(px, pz);
            Section p = section(s, t);
            double beyondFloor = Math.max(0, distance - p.floorHalfWidthMetres);
            double softness = settings.wallSoftnessMetres;
            // A binary left/right choice at a clamped endpoint makes the two
            // halves of its end-cap disagree, causing a radial height seam.
            // Project the contrast by radial direction; it vanishes on the
            // extended axis and uses the actual side slope in an interior
            // section. Radius-independent weights preserve monotone shoulders,
            // including a zero-slope bench, without an end-cap height seam.
            double signedLateral = (dx * pz - dz * px) / Math.sqrt(squared);
            double side = distance == 0 ? 0 : Math.max(-1, Math.min(1, signedLateral / distance));
            double slope = .5 * (p.leftSlope + p.rightSlope)
                    + .5 * (p.leftSlope - p.rightSlope) * side;
            double rise = Math.hypot(beyondFloor, softness) - softness;
            double cut = p.bedY + slope * rise;
            MetreValleySection profile = sections.get(s.reach.id);
            if (profile != null) {
                var station = profile.at(lerp(s.startFraction, s.endFraction, t));
                double left = station.leftShoulder().cutRise(p.leftSlope * rise);
                double right = station.rightShoulder().cutRise(p.rightSlope * rise);
                cut = p.bedY + .5 * (1 + side) * left + .5 * (1 - side) * right;
            }
            // Every process removes rock from the common host. Overlap is a
            // union of cuts, not summed erosion or duplicated material credit.
            if (cut < surface) { surface = cut; owner = s.reach.id; }
        }
        return new Column(hostY, surface, owner);
    }

    public Section section(String reachId, double fraction) {
        if (!Double.isFinite(fraction) || fraction < 0 || fraction > 1) throw new IllegalArgumentException("Bad fraction");
        Reach r = reaches.get(reachId);
        if (r == null) throw new IllegalArgumentException("Unknown reach");
        Node up = nodes.get(r.upstream), down = nodes.get(r.downstream);
        return parameters(up, down, areas.get(up.id), areas.get(down.id), fraction, grades.get(reachId), sections.get(reachId));
    }

    private Section section(Segment s, double t) {
        return parameters(s.up, s.down, s.upArea, s.downArea, lerp(s.startFraction, s.endFraction, t), grades.get(s.reach.id), sections.get(s.reach.id));
    }
    private Section parameters(Node up, Node down, double upArea, double downArea, double t, MetreValleyGrade grade,
                               MetreValleySection profile) {
        double area = lerp(upArea, downArea, t), ice = lerp(up.historicalIceWork, down.historicalIceWork, t);
        double resistance = lerp(up.rockResistance, down.rockResistance, t);
        double contrast = lerp(up.lateralContrast, down.lateralContrast, t);
        double width = settings.floorWidthCoefficient * Math.sqrt(area) * ice;
        double slope = .42 + .4 * resistance;
        var station = profile == null ? MetreValleySection.Station.neutral(t) : profile.at(t);
        return new Section(lerp(up.bedY, down.bedY, grade == null ? t : grade.descentAt(t)), width * station.floorWidthFactor(),
                slope * (1 + contrast) * station.leftWallFactor(), slope * (1 - contrast) * station.rightWallFactor(), area);
    }

    public ErosionWitness measureErosion(int minX, int minZ, int width, int depth, int step,
                                         Host host, String hostId, long columnBudget) {
        if (width < 1 || depth < 1 || step < 1 || width % step != 0 || depth % step != 0
                || (long) minX + width > Integer.MAX_VALUE || (long) minZ + depth > Integer.MAX_VALUE)
            throw new IllegalArgumentException("Invalid measurement support");
        long count = (long) (width / step) * (depth / step);
        if (count > columnBudget) throw new IllegalArgumentException("Witness work exhausted; not an incompatibility");
        long removed = 0;
        for (long z = minZ; z < (long) minZ + depth; z += step) for (long x = minX; x < (long) minX + width; x += step) {
            Column c = column(x, z, host, hostId);
            long cells = (long) Math.floor(c.hostY) - (long) Math.floor(c.surfaceY);
            removed = Math.addExact(removed, Math.multiplyExact(cells, (long) step * step));
        }
        return new ErosionWitness(count, removed, step, step == 1);
    }

    public RouteWitness observeRoute(List<String> orderedReaches, Host host, String hostId, int stepMetres) {
        if (orderedReaches.isEmpty() || stepMetres < 1) throw new IllegalArgumentException("Invalid route observation");
        double length = 0, ascent = 0, descent = 0, gradient = 0;
        int jumps = 0; Point previous = null; double previousY = 0; Reach priorReach = null;
        for (String id : orderedReaches) {
            Reach r = reaches.get(id);
            if (r == null || (priorReach != null && !priorReach.downstream.equals(r.upstream)))
                throw new IllegalArgumentException("Route is not a connected directed valley path");
            for (int segment = 1; segment < r.centreline.size(); segment++) {
                Point a = r.centreline.get(segment - 1), b = r.centreline.get(segment);
                int steps = (int) Math.ceil(a.distance(b) / stepMetres);
                for (int i = 0; i <= steps; i++) {
                    double t = (double) i / steps; Point p = new Point(lerp(a.x, b.x, t), lerp(a.z, b.z, t));
                    double y = column(p.x, p.z, host, hostId).surfaceY;
                    if (previous != null) {
                        double distance = previous.distance(p);
                        if (distance > 0) {
                            double change = y - previousY; length += distance;
                            ascent += Math.max(0, change); descent += Math.max(0, -change);
                            gradient = Math.max(gradient, Math.abs(change) / distance);
                            if (Math.floor(y) - Math.floor(previousY) > 1) jumps++;
                        }
                    }
                    previous = p; previousY = y;
                }
            }
            priorReach = r;
        }
        return new RouteWitness(length, descent, ascent, gradient, jumps);
    }

    private static void rejectCrossings(List<Segment> segments) {
        for (int i = 0; i < segments.size(); i++) for (int j = i + 1; j < segments.size(); j++) {
            Segment a = segments.get(i), b = segments.get(j);
            if (a.a.equals(b.a) || a.a.equals(b.b) || a.b.equals(b.a) || a.b.equals(b.b)) continue;
            double ab = cross(a.a, a.b, b.a), ac = cross(a.a, a.b, b.b);
            double ba = cross(b.a, b.b, a.a), bc = cross(b.a, b.b, a.b);
            if (ab * ac < 0 && ba * bc < 0) throw new IllegalArgumentException("Unjoined valley crossing");
        }
    }
    private String digest(Map<String, Node> ns, Map<String, Reach> rs) {
        try {
            var md = MessageDigest.getInstance("SHA-256");
            // Sorted immutable record values include all geometry and coefficients.
            for (String value : List.of(VERSION, hostFingerprint, settings.toString(), ns.values().toString(), rs.values().toString())) {
                byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
                md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); md.update(bytes);
            }
            for (var entry : new java.util.TreeMap<>(grades).entrySet()) {
                byte[] bytes = (entry.getKey() + "=" + entry.getValue()).getBytes(StandardCharsets.UTF_8);
                md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); md.update(bytes);
            }
            for (var entry : new java.util.TreeMap<>(sections).entrySet()) {
                byte[] bytes = (entry.getKey() + "=" + entry.getValue()).getBytes(StandardCharsets.UTF_8);
                md.update(java.nio.ByteBuffer.allocate(4).putInt(bytes.length).array()); md.update(bytes);
            }
            return HexFormat.of().formatHex(md.digest());
        } catch (java.security.NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static double length(Reach r) {
        double length = 0;
        for (int i = 1; i < r.centreline.size(); i++) length += r.centreline.get(i - 1).distance(r.centreline.get(i));
        if (!Double.isFinite(length) || length <= 0) throw new IllegalArgumentException("Invalid reach length");
        return length;
    }
    private static int cell(double value) {
        double result = Math.floor(value / INDEX_METRES);
        if (!Double.isFinite(result) || result < Integer.MIN_VALUE + 1.0 || result > Integer.MAX_VALUE - 1.0)
            throw new IllegalArgumentException("Position exceeds spatial index");
        return (int) result;
    }
    private static double cross(Point a, Point b, Point p) { return (b.x - a.x) * (p.z - a.z) - (b.z - a.z) * (p.x - a.x); }
    private static double lerp(double a, double b, double t) { return a + (b - a) * t; }
    private static void finite(double... values) { for (double v : values) if (!Double.isFinite(v)) throw new IllegalArgumentException("Non-finite geometry"); }
    private static void text(String text) { if (text == null || text.isBlank()) throw new IllegalArgumentException("Missing identity"); }
}
