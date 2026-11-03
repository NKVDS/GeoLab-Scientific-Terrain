package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;

/** A bounded, conforming section mesh of an explicitly supplied piecewise-linear bed. */
public final class S2IceSectionMesh {
    private S2IceSectionMesh() {}

    public record Profile(List<Double> lateralMetres, List<Double> bedMetres,
                          double iceSurfaceMetres, boolean lockSideWalls,
                          double beta, String evidence, int verticalLayers) {
        public Profile {
            lateralMetres = List.copyOf(lateralMetres);
            bedMetres = List.copyOf(bedMetres);
            if (lateralMetres.size() != bedMetres.size() || lateralMetres.size() < 3
                    || lateralMetres.size() > 256 || verticalLayers < 1 || verticalLayers > 32
                    || !Double.isFinite(iceSurfaceMetres) || !Double.isFinite(beta) || beta < 0
                    || evidence == null || evidence.isBlank())
                throw new IllegalArgumentException("Unsupported sampled ice section");
            for (int i = 0; i < lateralMetres.size(); i++) {
                if (!Double.isFinite(lateralMetres.get(i)) || !Double.isFinite(bedMetres.get(i))
                        || (i > 0 && !(lateralMetres.get(i) > lateralMetres.get(i - 1))))
                    throw new IllegalArgumentException("Section coordinates must be finite and ordered");
            }
        }

        public Profile(List<Double> lateralMetres, List<Double> bedMetres,
                       double iceSurfaceMetres, boolean lockSideWalls, double beta, String evidence) {
            this(lateralMetres, bedMetres, iceSurfaceMetres, lockSideWalls, beta, evidence, 4);
        }
    }

    public record MeshPlan(List<S2IceSectionFlow.Vertex> vertices,
                           List<S2IceSectionFlow.Triangle> triangles,
                           List<S2IceSectionFlow.BedEdge> bedEdges,
                           double estimatedIceArea, String geometryFingerprint) {
        public MeshPlan {
            vertices = List.copyOf(vertices);
            triangles = List.copyOf(triangles);
            bedEdges = List.copyOf(bedEdges);
        }
    }

    public static MeshPlan build(Profile profile) {
        Objects.requireNonNull(profile);
        int count = profile.bedMetres().size();
        double surface = profile.iceSurfaceMetres();
        if (profile.bedMetres().get(0) < surface || profile.bedMetres().get(count - 1) < surface)
            throw new IllegalArgumentException("Section must include both dry banks");
        int first = -1, last = -1;
        for (int i = 0; i < count; i++) {
            if (profile.bedMetres().get(i) < surface) {
                if (first < 0) first = i;
                last = i;
            }
        }
        if (first < 0) throw new IllegalArgumentException("Section contains no ice");
        for (int i = first; i <= last; i++) {
            if (!(profile.bedMetres().get(i) < surface))
                throw new IllegalArgumentException("Disconnected ice section");
        }
        int layers = profile.verticalLayers();
        long vertexCount = 2L + (long) (last - first + 1) * (layers + 1);
        long triangleCount = 2L * layers * (last - first + 1);
        if (vertexCount > 256 || triangleCount > 512)
            throw new IllegalArgumentException("Section exceeds bounded flow mesh budget");

        var vertices = new ArrayList<S2IceSectionFlow.Vertex>();
        var triangles = new ArrayList<S2IceSectionFlow.Triangle>();
        var beds = new ArrayList<S2IceSectionFlow.BedEdge>();
        var columns = new ArrayList<int[]>();
        double left = crossing(profile, first - 1, first);
        double right = crossing(profile, last + 1, last);
        vertices.add(new S2IceSectionFlow.Vertex(left, surface, profile.lockSideWalls()));
        columns.add(new int[] {0});
        for (int i = first; i <= last; i++) {
            int[] ids = new int[layers + 1];
            double bed = profile.bedMetres().get(i);
            double thickness = surface - bed;
            if (!Double.isFinite(thickness) || !(thickness > 0))
                throw new IllegalArgumentException("Unrepresentable ice thickness");
            for (int k = 0; k <= layers; k++) {
                ids[k] = vertices.size();
                double z = k == layers ? surface : bed + thickness * ((double) k / layers);
                if (k > 0 && !(z > vertices.get(ids[k - 1]).zMetres()))
                    throw new IllegalArgumentException("Ice layers are too thin to represent");
                vertices.add(new S2IceSectionFlow.Vertex(profile.lateralMetres().get(i), z, false));
            }
            columns.add(ids);
        }
        columns.add(new int[] {vertices.size()});
        vertices.add(new S2IceSectionFlow.Vertex(right, surface, profile.lockSideWalls()));
        double area = 0;
        for (int i = 0; i < columns.size() - 1; i++) {
            int[] a = columns.get(i), b = columns.get(i + 1);
            beds.add(new S2IceSectionFlow.BedEdge(a[0], b[0], profile.beta()));
            for (int k = 0; k < layers; k++) {
                if (a.length == 1) {
                    area += triangle(vertices, triangles, a[0], b[k], b[k + 1]);
                } else if (b.length == 1) {
                    area += triangle(vertices, triangles, a[k], b[0], a[k + 1]);
                } else {
                    area += triangle(vertices, triangles, a[k], b[k], b[k + 1]);
                    area += triangle(vertices, triangles, a[k], b[k + 1], a[k + 1]);
                }
            }
        }
        if (!Double.isFinite(area) || !(area > 0))
            throw new IllegalArgumentException("Unrepresentable ice area");
        if (!profile.lockSideWalls() && profile.beta() == 0)
            throw new IllegalArgumentException("Section has no resistance anchor");
        return new MeshPlan(vertices, triangles, beds, area, fingerprint(vertices, triangles));
    }

    private static double crossing(Profile p, int dry, int wet) {
        double dryBed = p.bedMetres().get(dry), wetBed = p.bedMetres().get(wet);
        double span = dryBed - wetBed;
        double fraction = (dryBed - p.iceSurfaceMetres()) / span;
        double y = p.lateralMetres().get(dry)
                + fraction * (p.lateralMetres().get(wet) - p.lateralMetres().get(dry));
        if (!Double.isFinite(span) || !Double.isFinite(y)
                || (dry < wet ? !(y < p.lateralMetres().get(wet)) : !(y > p.lateralMetres().get(wet))))
            throw new IllegalArgumentException("Unrepresentable bank crossing");
        return y;
    }

    private static double triangle(List<S2IceSectionFlow.Vertex> vertices,
                                   List<S2IceSectionFlow.Triangle> triangles, int a, int b, int c) {
        var va = vertices.get(a); var vb = vertices.get(b); var vc = vertices.get(c);
        double determinant = (vb.yMetres() - va.yMetres()) * (vc.zMetres() - va.zMetres())
                - (vc.yMetres() - va.yMetres()) * (vb.zMetres() - va.zMetres());
        double area = determinant / 2;
        if (!Double.isFinite(area) || !(area > 0))
            throw new IllegalArgumentException("Degenerate section triangle");
        triangles.add(new S2IceSectionFlow.Triangle(a, b, c));
        return area;
    }

    private static String fingerprint(List<S2IceSectionFlow.Vertex> vertices,
                                      List<S2IceSectionFlow.Triangle> triangles) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            digest.update("S2IceSectionMesh-v1".getBytes(StandardCharsets.US_ASCII));
            for (var vertex : vertices) {
                digest.update(ByteBuffer.allocate(17).putDouble(vertex.yMetres())
                        .putDouble(vertex.zMetres()).put((byte) (vertex.locked() ? 1 : 0)).array());
            }
            for (var triangle : triangles) {
                digest.update(ByteBuffer.allocate(12).putInt(triangle.a())
                        .putInt(triangle.b()).putInt(triangle.c()).array());
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException("SHA-256 unavailable", impossible);
        }
    }
}
