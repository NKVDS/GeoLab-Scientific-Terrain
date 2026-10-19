package com.geolab.worldgen.natural;

import com.geolab.worldgen.geology.GeologicalMaterial;
import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/** New constitutive model: finite, vertically stratified geological prisms at
 * control volumes. Grain density and bedrock pores are distinct from loose
 * receiver sediment packing. This is not an exact spatial integration of a
 * continuous 3D geological field over an arbitrary control-volume polygon. */
public final class SparseRockModel {
    public static final String VERSION = "sparse-layered-geological-rock-v1";
    public record Segment(double lowY, double highY, GeologicalMaterial rock) {
        public Segment {
            Objects.requireNonNull(rock);
            if (!Double.isFinite(lowY) || !Double.isFinite(highY) || lowY >= highY)
                throw new IllegalArgumentException("Empty/nonfinite rock support");
        }
    }
    public record Profile(String nodeId, List<Segment> segments) {
        public Profile {
            text(nodeId); segments = List.copyOf(segments);
            if (segments.isEmpty()) throw new IllegalArgumentException("Missing geological column");
            for (int i = 1; i < segments.size(); i++)
                if (segments.get(i - 1).highY() != segments.get(i).lowY())
                    throw new IllegalArgumentException("Rock profile has a gap, overlap or reversed order");
        }
    }
    public record Particle(String componentId, GeologicalMaterial rock, double bulkM3, double solidM3, double massKg) { }
    public record Withdrawal(String epoch, int step, String nodeId, double beforeY, double afterY,
                             List<Particle> particles, double bulkM3, double solidM3, double massKg) {
        public Withdrawal { particles = List.copyOf(particles); }
    }
    static final class Link {
        final Link previous;
        final Withdrawal withdrawal;
        Link(Link previous, Withdrawal withdrawal) { this.previous = previous; this.withdrawal = withdrawal; }
    }
    static List<Withdrawal> freeze(Link head) {
        var values = new ArrayList<Withdrawal>();
        for (var link = head; link != null; link = link.previous) {
            if ((values.size() & 1023) == 0) PlanningCancellation.checkpoint();
            values.add(link.withdrawal);
        }
        Collections.reverse(values); return List.copyOf(values);
    }

    private final String meshFingerprint, geologyFingerprint, fingerprint;
    private final Map<String, Profile> profiles;
    private final Map<String, Double> areas;
    /** Invocation-local scratch, bounded by this model's admitted segment rocks.
     * Only positive withdrawals populate it; never retained by model/results. */
    static final class IdentitySession {
        private final SparseRockModel owner;
        private IdentityHashMap<GeologicalMaterial,String> components;
        IdentitySession(SparseRockModel owner) { this.owner = Objects.requireNonNull(owner); }
        private String component(GeologicalMaterial rock) {
            if (components == null) components = new IdentityHashMap<>();
            String id = components.get(rock);
            if (id == null) {
                id = NaturalDigests.digest(VERSION, owner.geologyFingerprint, rock.toString());
                components.put(rock,id);
            }
            return id;
        }
        int size() { return components == null ? 0 : components.size(); }
    }
    public SparseRockModel(SparseLandscapeEvolution.Mesh mesh, String geologyFingerprint,
                           List<Profile> input, int maximumSegments) {
        Objects.requireNonNull(mesh); text(geologyFingerprint); Objects.requireNonNull(input);
        if (maximumSegments < 1 || input.size() > maximumSegments)
            throw new IllegalArgumentException("Geological profile ownership exceeds fixed segment allowance");
        var p = new TreeMap<String, Profile>(); var a = new TreeMap<String, Double>(); long count = 0;
        for (var profile : input) {
            PlanningCancellation.checkpoint();
            count = Math.addExact(count, profile.segments().size());
            if (count > maximumSegments || p.putIfAbsent(profile.nodeId(), profile) != null)
                throw new IllegalArgumentException("Duplicate/over-budget geological profile");
        }
        for (var node : mesh.nodes()) {
            var profile = p.get(node.id());
            if (profile == null || node.bedrockYMetres() <= profile.segments().getFirst().lowY()
                    || node.bedrockYMetres() > profile.segments().getLast().highY())
                throw new IllegalArgumentException("Initial rock bed lacks finite geological support");
            if (node.sedimentSolidCubicMetres() != 0)
                throw new IllegalArgumentException("Initial sediment needs independent geological provenance");
            a.put(node.id(), node.areaSquareMetres());
        }
        if (!a.keySet().equals(p.keySet())) throw new IllegalArgumentException("Foreign/unexecuted geological node");
        if (mesh.ports().stream().anyMatch(port -> port.sourceSolidCubicMetres() != 0))
            throw new IllegalArgumentException("Imported solids need independent geological provenance");
        meshFingerprint = mesh.fingerprint(); this.geologyFingerprint = geologyFingerprint;
        profiles = Collections.unmodifiableMap(p); areas = Collections.unmodifiableMap(a);
        fingerprint = NaturalDigests.digest(VERSION, meshFingerprint, geologyFingerprint, profiles.toString());
    }
    public String fingerprint() { return fingerprint; }
    public String meshFingerprint() { return meshFingerprint; }
    public String geologyFingerprint() { return geologyFingerprint; }
    public Map<String, Profile> profiles() { return profiles; }
    public void requireMesh(SparseLandscapeEvolution.Mesh mesh) {
        if (!meshFingerprint.equals(mesh.fingerprint())) throw new IllegalArgumentException("Foreign rock constitutive mesh");
    }

    public Withdrawal withdraw(String epoch, int step, String nodeId, double beforeY, double afterY) {
        return withdraw(epoch, step, nodeId, beforeY, afterY, () -> {});
    }
    Withdrawal withdraw(String epoch, int step, String nodeId, double beforeY, double afterY, Runnable visit) {
        return withdraw(epoch,step,nodeId,beforeY,afterY,visit,null);
    }
    Withdrawal withdraw(String epoch, int step, String nodeId, double beforeY, double afterY, Runnable visit, IdentitySession identities) {
        PlanningCancellation.checkpoint(); text(epoch);
        if (identities != null && identities.owner != this) throw new IllegalArgumentException("Foreign withdrawal identity owner");
        var profile = profiles.get(nodeId);
        if (profile == null || !Double.isFinite(beforeY) || !Double.isFinite(afterY) || step < 0 || afterY > beforeY
                || afterY < profile.segments().getFirst().lowY() || beforeY > profile.segments().getLast().highY())
            throw new IllegalArgumentException("Withdrawal exceeds sourced geological support");
        var particles = new ArrayList<Particle>(); double bulk = 0, solid = 0, mass = 0;
        for (var segment : profile.segments()) {
            visit.run(); PlanningCancellation.checkpoint();
            double depth = Math.min(beforeY, segment.highY()) - Math.max(afterY, segment.lowY());
            if (depth <= 0) continue;
            double b = depth * areas.get(nodeId), s = b * (1 - segment.rock().properties().porosity());
            double m = s * segment.rock().properties().grainDensityKgM3();
            if (!Double.isFinite(b) || !Double.isFinite(s) || !Double.isFinite(m) || s <= 0 || m <= 0)
                throw new IllegalArgumentException("Nonrepresentable positive geological withdrawal");
            String component = identities == null ? NaturalDigests.digest(VERSION, geologyFingerprint, segment.rock().toString())
                    : identities.component(segment.rock());
            particles.add(new Particle(component, segment.rock(), b, s, m)); bulk += b; solid += s; mass += m;
        }
        if (!Double.isFinite(bulk) || !Double.isFinite(solid) || !Double.isFinite(mass)
                || beforeY > afterY && particles.isEmpty())
            throw new IllegalArgumentException("Unclosed geological withdrawal");
        return new Withdrawal(epoch, step, nodeId, beforeY, afterY, particles, bulk, solid, mass);
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing geological source identity");
    }
}
