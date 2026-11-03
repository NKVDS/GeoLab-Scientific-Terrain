package com.geolab.worldgen.v5;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** One explicit finite-volume step in a straight, constant-bed-section reach with closed ends.
 * Face mobility is evaluated on the higher-surface (donor) section. Transverse shear and
 * basal drag use S2IceSectionFlow; longitudinal stresses, bends, junctions, climate and
 * erosion are absent. This is an uncalibrated reduced model, not a general alpine solver. */
public final class S2IceReachTransport {
    public static final String VERSION = "s2-ice-reach-transport-v1";
    private S2IceReachTransport() {}
    public enum Status { COMPLETE, REJECTED, UNSUPPORTED_RANGE, FRACTIONAL_TRANSFER_LIMIT,
                         WORK_BUDGET, SWEEP_BUDGET, CANCELLED }
    public record Cell(String id, double lengthMetres, double iceCubicMetres) {}
    public record Plan(String sourceIdentity, String supportId, List<Double> lateralMetres,
                       List<Double> bedMetres, int axisIndex, List<Cell> cells,
                       double durationSeconds, double iceDensity, double gravity, double glenA,
                       double beta, boolean lockSideWalls, int verticalLayers,
                       int maximumSweeps, long maximumElementVisits, double forceTolerance,
                       String closedBoundaryEvidence) {
        public Plan {
            lateralMetres = List.copyOf(lateralMetres); bedMetres = List.copyOf(bedMetres);
            cells = List.copyOf(cells);
        }
    }
    public record CellState(String id, double initialIce, double finalIce,
                            S2IceSectionStorage.Geometry before, S2IceSectionStorage.Geometry after) {}
    /** Positive transport is from cell i to i+1. One shared flux debits and credits both sides. */
    public record Face(int index, int donorIndex, double forcingNewtonsPerCubicMetre,
                       double signedDischargeCubicMetresPerSecond,
                       double signedTransferCubicMetres, S2IceSectionMesh.MeshPlan mesh,
                       S2IceSectionFlow.Result flow) {}
    public record Result(Status status, List<CellState> cells, List<Face> faces,
                         double initialTotal, double finalTotal, String fingerprint) {
        public Result {
            cells = List.copyOf(cells); faces = List.copyOf(faces);
            if (status == null || (status != Status.COMPLETE && (!cells.isEmpty()
                    || !faces.isEmpty() || initialTotal != 0 || finalTotal != 0 || fingerprint != null)))
                throw new IllegalArgumentException("Atomic transport result required");
        }
    }
    private static final class Halt extends RuntimeException {
        final Status status;
        Halt(Status status) { this.status = status; }
    }

    public static Result advance(Plan p, BooleanSupplier cancelled) {
        try {
            require(cancelled != null); poll(cancelled); validate(p);
            int n = p.cells().size();
            var before = new ArrayList<S2IceSectionStorage.Geometry>();
            double[] outgoing = new double[n], incoming = new double[n];
            double initialTotal = 0;
            for (int i = 0; i < n; i++) {
                poll(cancelled);
                before.add(geometry(p, i, p.cells().get(i).iceCubicMetres(), cancelled));
                initialTotal += p.cells().get(i).iceCubicMetres(); nonnegative(initialTotal);
            }
            var faces = new ArrayList<Face>();
            long visits = 0;
            for (int i = 0; i < n - 1; i++) {
                poll(cancelled);
                double difference = level(p, before.get(i)) - level(p, before.get(i + 1)); finite(difference);
                if (difference == 0) {
                    faces.add(new Face(i, -1, 0, 0, 0, null, null)); continue;
                }
                int donor = difference > 0 ? i : i + 1, receiver = difference > 0 ? i + 1 : i;
                if (before.get(donor) == null) {
                    // A dry reach cannot source ice merely because its bed is higher.
                    faces.add(new Face(i, -1, 0, 0, 0, null, null)); continue;
                }
                double distance = .5 * p.cells().get(i).lengthMetres() + .5 * p.cells().get(i + 1).lengthMetres();
                positive(distance);
                double forcing = p.iceDensity() * p.gravity() * (Math.abs(difference) / distance); positive(forcing);
                var profile = new S2IceSectionMesh.Profile(p.lateralMetres(), p.bedMetres(),
                        before.get(donor).surfaceMetres(), p.lockSideWalls(), p.beta(),
                        p.closedBoundaryEvidence(), p.verticalLayers());
                int wetSamples = 0;
                for (double bed : p.bedMetres()) {
                    poll(cancelled);
                    if (bed < before.get(donor).surfaceMetres()) wetSamples++;
                }
                if (2L + (long) wetSamples * (p.verticalLayers() + 1) > 256
                        || 2L * p.verticalLayers() * wetSamples > 512)
                    throw new Halt(Status.UNSUPPORTED_RANGE);
                var mesh = S2IceSectionMesh.build(profile);
                long remaining = p.maximumElementVisits() - visits;
                if (remaining < 1) throw new Halt(Status.WORK_BUDGET);
                var flow = S2IceSectionFlow.solve(new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(),
                        mesh.bedEdges(), p.glenA(), forcing, p.maximumSweeps(), remaining,
                        p.forceTolerance(), p.closedBoundaryEvidence()), cancelled);
                if (flow.status() != S2IceSectionFlow.Status.COMPLETE)
                    throw new Halt(Status.valueOf(flow.status().name()));
                visits += flow.elementVisits();
                double discharge = 0;
                for (var triangle : mesh.triangles()) {
                    poll(cancelled);
                    if (++visits > p.maximumElementVisits()) throw new Halt(Status.WORK_BUDGET);
                    var a = mesh.vertices().get(triangle.a()); var b = mesh.vertices().get(triangle.b());
                    var c = mesh.vertices().get(triangle.c());
                    double area = ((b.yMetres() - a.yMetres()) * (c.zMetres() - a.zMetres())
                            - (c.yMetres() - a.yMetres()) * (b.zMetres() - a.zMetres())) * .5;
                    positive(area);
                    double ua = flow.speedMetresPerSecond().get(triangle.a());
                    double ub = flow.speedMetresPerSecond().get(triangle.b());
                    double uc = flow.speedMetresPerSecond().get(triangle.c());
                    nonnegative(ua); nonnegative(ub); nonnegative(uc);
                    discharge += area * (ua / 3 + ub / 3 + uc / 3); nonnegative(discharge);
                }
                positive(discharge);
                double transferred = discharge * p.durationSeconds(); positive(transferred);
                outgoing[donor] += transferred; incoming[receiver] += transferred;
                nonnegative(outgoing[donor]); nonnegative(incoming[receiver]);
                double sign = difference > 0 ? 1 : -1;
                faces.add(new Face(i, donor, forcing, sign * discharge, sign * transferred, mesh, flow));
            }
            var states = new ArrayList<CellState>();
            double finalTotal = 0;
            for (int i = 0; i < n; i++) {
                poll(cancelled);
                var cell = p.cells().get(i);
                // Conservative fractional-stock guard; not a proof of nonlinear stability.
                if (outgoing[i] > .25 * cell.iceCubicMetres())
                    throw new Halt(Status.FRACTIONAL_TRANSFER_LIMIT);
                double next = cell.iceCubicMetres() - outgoing[i] + incoming[i]; nonnegative(next);
                if (outgoing[i] != incoming[i] && next == cell.iceCubicMetres())
                    throw new Halt(Status.UNSUPPORTED_RANGE);
                var after = geometry(p, i, next, cancelled);
                states.add(new CellState(cell.id(), cell.iceCubicMetres(), next, before.get(i), after));
                finalTotal += next; nonnegative(finalTotal);
            }
            for (int i = 0; i < n - 1; i++) {
                poll(cancelled);
                double q = faces.get(i).signedDischargeCubicMetresPerSecond();
                double nextDifference = level(p, states.get(i).after()) - level(p, states.get(i + 1).after());
                if ((q > 0 && nextDifference < 0) || (q < 0 && nextDifference > 0))
                    throw new Halt(Status.FRACTIONAL_TRANSFER_LIMIT);
            }
            require(initialTotal == finalTotal || (initialTotal > 0
                    && Math.abs(initialTotal - finalTotal) / initialTotal <= 1e-12));
            String fingerprint = fingerprint(p, states, faces, cancelled);
            poll(cancelled);
            return new Result(Status.COMPLETE, states, faces, initialTotal, finalTotal, fingerprint);
        } catch (Halt halt) { return failure(halt.status); }
        catch (CancellationException stop) { return failure(Status.CANCELLED); }
        catch (IllegalArgumentException | NullPointerException invalid) { return failure(Status.REJECTED); }
    }

    private static void validate(Plan p) {
        require(p != null && text(p.sourceIdentity()) && text(p.supportId()) && text(p.closedBoundaryEvidence()));
        require(p.cells().size() >= 2 && p.cells().size() <= 32);
        require(p.bedMetres().size() >= 3 && p.bedMetres().size() <= 255
                && p.lateralMetres().size() == p.bedMetres().size()
                && p.axisIndex() > 0 && p.axisIndex() < p.bedMetres().size() - 1);
        double bottom = p.bedMetres().get(p.axisIndex()); finite(bottom);
        for (int i = 0; i < p.bedMetres().size(); i++) {
            double bed = p.bedMetres().get(i); finite(bed); require(bed >= bottom);
            finite(p.lateralMetres().get(i));
            if (i > 0) positive(p.lateralMetres().get(i) - p.lateralMetres().get(i - 1));
        }
        var ids = new HashSet<String>();
        for (var c : p.cells()) {
            require(c != null && text(c.id()) && ids.add(c.id())); positive(c.lengthMetres()); nonnegative(c.iceCubicMetres());
        }
        positive(p.durationSeconds()); positive(p.iceDensity()); positive(p.gravity()); positive(p.glenA());
        nonnegative(p.beta()); require(p.lockSideWalls() || p.beta() > 0);
        require(p.verticalLayers() >= 1 && p.verticalLayers() <= 32 && p.maximumSweeps() >= 1
                && p.maximumSweeps() <= 10000 && p.maximumElementVisits() >= 1
                && p.maximumElementVisits() <= 200_000_000L);
        positive(p.forceTolerance()); require(p.forceTolerance() <= .01);
    }
    private static S2IceSectionStorage.Geometry geometry(Plan p, int i, double volume, BooleanSupplier cancelled) {
        var c = p.cells().get(i);
        var result = S2IceSectionStorage.solve(new S2IceSectionStorage.Input(p.sourceIdentity(),
                p.supportId() + "/cell=" + i + "/id=" + c.id(), p.lateralMetres(), p.bedMetres(),
                p.axisIndex(), c.lengthMetres(), volume, p.closedBoundaryEvidence()), 128, cancelled);
        return switch (result.status()) {
            case COMPLETE -> result.geometry();
            case EMPTY -> null;
            case CANCELLED -> throw new Halt(Status.CANCELLED);
            case REJECTED -> throw new Halt(Status.REJECTED);
            default -> throw new Halt(Status.UNSUPPORTED_RANGE);
        };
    }
    private static double level(Plan p, S2IceSectionStorage.Geometry geometry) {
        return geometry == null ? p.bedMetres().get(p.axisIndex()) : geometry.surfaceMetres();
    }
    private static String fingerprint(Plan p, List<CellState> states, List<Face> faces, BooleanSupplier cancelled) {
        var hash = digest();
        for (String s : new String[] {VERSION, p.sourceIdentity(), p.supportId(), p.closedBoundaryEvidence()}) string(hash, s);
        hash.update(ByteBuffer.allocate(12).putInt(p.axisIndex()).putInt(p.verticalLayers())
                .putInt(p.lockSideWalls() ? 1 : 0).array());
        for (double d : new double[] {p.durationSeconds(), p.iceDensity(), p.gravity(), p.glenA(), p.beta(), p.forceTolerance()}) number(hash, d);
        number(hash, p.bedMetres().size());
        for (int i = 0; i < p.bedMetres().size(); i++) {
            poll(cancelled); number(hash, p.lateralMetres().get(i)); number(hash, p.bedMetres().get(i));
        }
        number(hash, states.size());
        for (int i = 0; i < states.size(); i++) {
            poll(cancelled); var s = states.get(i); string(hash, s.id()); number(hash, p.cells().get(i).lengthMetres());
            number(hash, s.initialIce()); number(hash, s.finalIce());
            string(hash, String.valueOf(s.before())); string(hash, String.valueOf(s.after()));
        }
        for (var f : faces) {
            poll(cancelled); number(hash, f.index()); number(hash, f.donorIndex());
            number(hash, f.forcingNewtonsPerCubicMetre());
            number(hash, f.signedDischargeCubicMetresPerSecond()); number(hash, f.signedTransferCubicMetres());
            string(hash, f.mesh() == null ? "no-flow" : f.mesh().geometryFingerprint());
            if (f.flow() != null) {
                number(hash, f.flow().speedMetresPerSecond().size());
                for (double speed : f.flow().speedMetresPerSecond()) { poll(cancelled); number(hash, speed); }
                number(hash, f.flow().sweeps()); number(hash, f.flow().elementVisits());
                number(hash, f.flow().drivingNewtonsPerMetre());
                number(hash, f.flow().slidingResistanceNewtonsPerMetre());
                number(hash, f.flow().lockedResistanceNewtonsPerMetre());
                number(hash, f.flow().relativeLocalResidual()); number(hash, f.flow().relativeForceImbalance());
            }
        }
        return HexFormat.of().formatHex(hash.digest());
    }
    private static void string(MessageDigest hash, String s) {
        byte[] bytes = s.getBytes(StandardCharsets.UTF_8); hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); hash.update(bytes);
    }
    private static void number(MessageDigest hash, double x) { hash.update(ByteBuffer.allocate(8).putDouble(x).array()); }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static Result failure(Status status) { return new Result(status, List.of(), List.of(), 0, 0, null); }
    private static boolean text(String s) { return s != null && !s.isBlank(); }
    private static void require(boolean condition) { if (!condition) throw new IllegalArgumentException("Invalid straight reach transport"); }
    private static void finite(double x) { require(Double.isFinite(x)); }
    private static void nonnegative(double x) { require(Double.isFinite(x) && x >= 0); }
    private static void positive(double x) { require(Double.isFinite(x) && x > 0); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
    }
}
