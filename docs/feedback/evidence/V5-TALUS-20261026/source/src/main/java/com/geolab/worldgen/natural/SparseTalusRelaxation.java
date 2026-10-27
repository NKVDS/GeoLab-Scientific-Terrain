package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Objects;

/**
 * Quasi-static, inventory-limited dry sediment relaxation on the supplied
 * primal graph. This is not rock detachment, a runout law or a calibrated
 * continuum friction model. No gravity transport crosses the exterior.
 */
public final class SparseTalusRelaxation {
    public static final String VERSION = "sparse-dry-talus-relaxation-v1";
    public record Move(int donor, int receiver, double solidCubicMetres) {}
    record Link(int a, int b, double distance) {}
    static final class Exhausted extends RuntimeException {
        Exhausted() { super("Talus relaxation sweep budget exhausted"); }
    }

    private final String meshFingerprint, evidence, fingerprint;
    private final double criticalSlope, excessDropToleranceMetres;
    private final int maximumSweeps;
    private final List<Link> links;

    public SparseTalusRelaxation(SparseLandscapeEvolution.Mesh mesh, double criticalSlope,
                                 double excessDropToleranceMetres, int maximumSweeps,
                                 String parameterAndClosedExteriorEvidence) {
        Objects.requireNonNull(mesh);
        if (!Double.isFinite(criticalSlope) || criticalSlope <= 0
                || !Double.isFinite(excessDropToleranceMetres) || excessDropToleranceMetres <= 0
                || maximumSweeps < 1 || maximumSweeps > 4096
                || parameterAndClosedExteriorEvidence == null || parameterAndClosedExteriorEvidence.isBlank())
            throw new IllegalArgumentException("Talus needs positive slope/tolerance, bounded sweeps and closed-exterior evidence");
        this.criticalSlope = criticalSlope; this.excessDropToleranceMetres = excessDropToleranceMetres;
        this.maximumSweeps = maximumSweeps; evidence = parameterAndClosedExteriorEvidence;
        meshFingerprint = mesh.fingerprint();
        var indices = new HashMap<String, Integer>();
        for (int i = 0; i < mesh.nodes().size(); i++) indices.put(mesh.nodes().get(i).id(), i);
        // Both lists are canonical in Mesh. Routing-only primal edges also
        // carry gravity transport; finite-volume diffusive face width is unused.
        var graph = new ArrayList<Link>();
        for (var e : mesh.edges()) graph.add(new Link(indices.get(e.a()), indices.get(e.b()), e.distanceMetres()));
        for (var e : mesh.routingOnlyEdges()) graph.add(new Link(indices.get(e.a()), indices.get(e.b()), e.distanceMetres()));
        links = List.copyOf(graph);
        fingerprint = NaturalDigests.digest(VERSION, meshFingerprint, Double.toHexString(criticalSlope),
                Double.toHexString(excessDropToleranceMetres), Integer.toString(maximumSweeps), evidence);
    }

    public String fingerprint() { return fingerprint; }
    public String parameterEvidence() { return evidence; }
    public double criticalSlope() { return criticalSlope; }
    public double excessDropToleranceMetres() { return excessDropToleranceMetres; }
    public void requireMesh(SparseLandscapeEvolution.Mesh mesh) {
        if (!meshFingerprint.equals(mesh.fingerprint())) throw new IllegalArgumentException("Foreign talus mesh");
    }

    /** Mutates only a solver trial. Caller discards it on exhaustion/failure. */
    List<Move> relax(SparseLandscapeEvolution.Mesh mesh, double[] rock, double[] solid, Runnable work) {
        var moves = new ArrayList<Move>();
        for (int sweep = 0; sweep < maximumSweeps; sweep++) {
            boolean changed = false;
            for (var link : links) {
                work.run();
                var a = mesh.nodes().get(link.a()); var b = mesh.nodes().get(link.b());
                double sa = a.areaSquareMetres() * (1 - a.porosity());
                double sb = b.areaSquareMetres() * (1 - b.porosity());
                double drop = rock[link.a()] + solid[link.a()] / sa - rock[link.b()] - solid[link.b()] / sb;
                int donor = drop >= 0 ? link.a() : link.b(), receiver = drop >= 0 ? link.b() : link.a();
                double excess = Math.abs(drop) - criticalSlope * link.distance();
                double donorArea = donor == link.a() ? sa : sb;
                // Keep sub-tolerance veneers in their original inventory. They
                // are not rounded away or spent on unrepresentable transfers.
                if (excess <= excessDropToleranceMetres
                        || solid[donor] / donorArea <= excessDropToleranceMetres) continue;
                // Moving V solid lowers the drop by V*(1/sa+1/sb). Never
                // strip rock or assume equal areas/porosities at the receiver.
                double volume = Math.min(solid[donor], excess / (1 / sa + 1 / sb));
                double remaining = solid[donor] - volume, received = solid[receiver] + volume;
                if (!(Double.isFinite(drop) && Double.isFinite(volume) && volume > 0
                        && Double.isFinite(received) && remaining < solid[donor] && received > solid[receiver]))
                    throw new ArithmeticException("Talus transfer is nonfinite or below representable inventory resolution: donor="
                            + donor + " stock=" + solid[donor] + " receiver=" + solid[receiver]
                            + " volume=" + volume + " excess=" + excess);
                solid[donor] = remaining; solid[receiver] = received;
                moves.add(new Move(donor, receiver, volume)); changed = true;
            }
            if (!changed) return List.copyOf(moves);
        }
        // A final independent stability pass allows the last permitted sweep
        // to finish, but never publishes an unresolved partial relaxation.
        for (var link : links) {
            work.run();
            var a = mesh.nodes().get(link.a()); var b = mesh.nodes().get(link.b());
            double drop = rock[link.a()] + solid[link.a()] / (a.areaSquareMetres() * (1 - a.porosity()))
                    - rock[link.b()] - solid[link.b()] / (b.areaSquareMetres() * (1 - b.porosity()));
            int donor = drop >= 0 ? link.a() : link.b();
            var donorNode = mesh.nodes().get(donor);
            if (solid[donor] / (donorNode.areaSquareMetres() * (1 - donorNode.porosity())) > excessDropToleranceMetres
                    && Math.abs(drop) - criticalSlope * link.distance() > excessDropToleranceMetres)
                throw new Exhausted();
        }
        return List.copyOf(moves);
    }
}
