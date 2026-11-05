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

/** One bounded finite-volume step over ordered cells with independently supplied transverse beds.
 * This does not infer valley cause, junctions, climate support or natural open boundaries. */
public final class S2VariableIceReachTransport {
    public static final String VERSION = "s2-variable-ice-reach-transport-v1";
    private S2VariableIceReachTransport() {}

    public enum Status { COMPLETE, REJECTED, UNSUPPORTED_RANGE, FRACTIONAL_TRANSFER_LIMIT,
                         WORK_BUDGET, SWEEP_BUDGET, CANCELLED }

    public record Section(String sourceFingerprint, List<Double> lateralMetres,
                          List<Double> bedMetres, int axisIndex) {
        public Section {
            if (lateralMetres != null) lateralMetres = List.copyOf(lateralMetres);
            if (bedMetres != null) bedMetres = List.copyOf(bedMetres);
        }
    }
    /** Horizontal centre coordinates define slope distance; length is the prismatic storage width. */
    public record Cell(String id, double centreXMetres, double centreZMetres, double lengthMetres,
                       double iceCubicMetres, Section section) {}
    public record Plan(String sourceIdentity, String reachIdentity, List<Cell> cells,
                       double durationSeconds, double iceDensity, double gravity, double glenA,
                       double beta, boolean lockSideWalls, int verticalLayers, int maximumSweeps,
                       long maximumElementVisits, double forceTolerance, String boundaryEvidence) {
        public Plan { if (cells != null) cells = List.copyOf(cells); }
    }
    public record CellState(String id, double initialIce, double finalIce,
                            S2IceSectionStorage.Geometry before, S2IceSectionStorage.Geometry after) {}
    public record Face(int index, int donorIndex, double centreDistanceMetres,
                       double forcingNewtonsPerCubicMetre, double signedDischargeCubicMetresPerSecond,
                       double signedTransferCubicMetres, S2IceSectionMesh.MeshPlan mesh,
                       S2IceSectionFlow.Result flow) {}
    public record Result(Status status, List<CellState> cells, List<Face> faces,
                         double initialTotal, double finalTotal, String fingerprint) {
        public Result {
            cells = List.copyOf(cells); faces = List.copyOf(faces);
            if (status == null || (status != Status.COMPLETE && (!cells.isEmpty() || !faces.isEmpty()
                    || initialTotal != 0 || finalTotal != 0 || fingerprint != null)))
                throw new IllegalArgumentException("Atomic variable-reach result required");
        }
    }
    private static final class Halt extends RuntimeException {
        final Status status;
        Halt(Status status) { this.status = status; }
    }

    public static Result advance(Plan plan, BooleanSupplier cancelled) {
        try {
            require(cancelled != null); poll(cancelled); validate(plan);
            int count = plan.cells().size();
            var before = new ArrayList<S2IceSectionStorage.Geometry>();
            double[] outgoing = new double[count], incoming = new double[count];
            double initialTotal = 0;
            for (int i = 0; i < count; i++) {
                poll(cancelled);
                var cell = plan.cells().get(i);
                before.add(storage(plan, cell, cell.iceCubicMetres(), i, cancelled));
                initialTotal = sum(initialTotal, cell.iceCubicMetres());
            }
            var faces = new ArrayList<Face>();
            long visits = 0;
            for (int i = 0; i < count - 1; i++) {
                poll(cancelled);
                var upstream = plan.cells().get(i); var downstream = plan.cells().get(i + 1);
                double distance = Math.hypot(downstream.centreXMetres() - upstream.centreXMetres(),
                        downstream.centreZMetres() - upstream.centreZMetres());
                positive(distance);
                double difference = level(upstream, before.get(i)) - level(downstream, before.get(i + 1));
                finite(difference);
                if (difference == 0) {
                    faces.add(new Face(i, -1, distance, 0, 0, 0, null, null)); continue;
                }
                int donor = difference > 0 ? i : i + 1;
                int receiver = difference > 0 ? i + 1 : i;
                var donorCell = plan.cells().get(donor);
                var donorGeometry = before.get(donor);
                if (donorGeometry == null) {
                    faces.add(new Face(i, -1, distance, 0, 0, 0, null, null)); continue;
                }
                double forcing = plan.iceDensity() * plan.gravity() * (Math.abs(difference) / distance);
                positive(forcing);
                var section = donorCell.section();
                var profile = new S2IceSectionMesh.Profile(section.lateralMetres(), section.bedMetres(),
                        donorGeometry.surfaceMetres(), plan.lockSideWalls(), plan.beta(),
                        plan.boundaryEvidence(), plan.verticalLayers());
                int wetSamples = 0;
                for (double bed : section.bedMetres()) {
                    poll(cancelled);
                    if (bed < donorGeometry.surfaceMetres()) wetSamples++;
                }
                if (2L + (long) wetSamples * (plan.verticalLayers() + 1) > 256
                        || 2L * plan.verticalLayers() * wetSamples > 512)
                    throw new Halt(Status.UNSUPPORTED_RANGE);
                var mesh = S2IceSectionMesh.build(profile);
                long remaining = plan.maximumElementVisits() - visits;
                if (remaining < 1) throw new Halt(Status.WORK_BUDGET);
                var flow = S2IceSectionFlow.solve(new S2IceSectionFlow.Plan(mesh.vertices(), mesh.triangles(),
                        mesh.bedEdges(), plan.glenA(), forcing, plan.maximumSweeps(), remaining,
                        plan.forceTolerance(), plan.boundaryEvidence()), cancelled);
                if (flow.status() != S2IceSectionFlow.Status.COMPLETE)
                    throw new Halt(Status.valueOf(flow.status().name()));
                visits += flow.elementVisits();
                double discharge = discharge(mesh, flow, plan, visits, cancelled);
                visits += mesh.triangles().size();
                double transferred = discharge * plan.durationSeconds(); positive(transferred);
                outgoing[donor] = sum(outgoing[donor], transferred);
                incoming[receiver] = sum(incoming[receiver], transferred);
                double sign = difference > 0 ? 1 : -1;
                faces.add(new Face(i, donor, distance, forcing, sign * discharge, sign * transferred, mesh, flow));
            }
            var states = new ArrayList<CellState>();
            double finalTotal = 0;
            for (int i = 0; i < count; i++) {
                poll(cancelled);
                var cell = plan.cells().get(i);
                if (outgoing[i] > .25 * cell.iceCubicMetres())
                    throw new Halt(Status.FRACTIONAL_TRANSFER_LIMIT);
                double next = cell.iceCubicMetres() - outgoing[i] + incoming[i]; nonnegative(next);
                if (outgoing[i] != incoming[i] && next == cell.iceCubicMetres())
                    throw new Halt(Status.UNSUPPORTED_RANGE);
                var after = storage(plan, cell, next, i, cancelled);
                states.add(new CellState(cell.id(), cell.iceCubicMetres(), next, before.get(i), after));
                finalTotal = sum(finalTotal, next);
            }
            for (int i = 0; i < count - 1; i++) {
                poll(cancelled);
                double q = faces.get(i).signedDischargeCubicMetresPerSecond();
                double nextDifference = level(plan.cells().get(i), states.get(i).after())
                        - level(plan.cells().get(i + 1), states.get(i + 1).after());
                if ((q > 0 && nextDifference < 0) || (q < 0 && nextDifference > 0))
                    throw new Halt(Status.FRACTIONAL_TRANSFER_LIMIT);
            }
            require(initialTotal == finalTotal || (initialTotal > 0
                    && Math.abs(initialTotal - finalTotal) / initialTotal <= 1e-12));
            String fingerprint = fingerprint(plan, states, faces, cancelled);
            poll(cancelled);
            return new Result(Status.COMPLETE, states, faces, initialTotal, finalTotal, fingerprint);
        } catch (Halt halt) { return failure(halt.status); }
        catch (CancellationException stop) { return failure(Status.CANCELLED); }
        catch (IllegalArgumentException | NullPointerException invalid) { return failure(Status.REJECTED); }
    }

    private static double discharge(S2IceSectionMesh.MeshPlan mesh, S2IceSectionFlow.Result flow,
                                    Plan plan, long priorVisits, BooleanSupplier cancelled) {
        double result = 0; long visits = priorVisits;
        for (var triangle : mesh.triangles()) {
            poll(cancelled);
            if (++visits > plan.maximumElementVisits()) throw new Halt(Status.WORK_BUDGET);
            var a = mesh.vertices().get(triangle.a()); var b = mesh.vertices().get(triangle.b());
            var c = mesh.vertices().get(triangle.c());
            double area = ((b.yMetres() - a.yMetres()) * (c.zMetres() - a.zMetres())
                    - (c.yMetres() - a.yMetres()) * (b.zMetres() - a.zMetres())) * .5;
            positive(area);
            double ua = flow.speedMetresPerSecond().get(triangle.a());
            double ub = flow.speedMetresPerSecond().get(triangle.b());
            double uc = flow.speedMetresPerSecond().get(triangle.c());
            nonnegative(ua); nonnegative(ub); nonnegative(uc);
            result += area * (ua / 3 + ub / 3 + uc / 3); nonnegative(result);
        }
        positive(result); return result;
    }

    private static void validate(Plan plan) {
        require(plan != null && text(plan.sourceIdentity()) && text(plan.reachIdentity())
                && text(plan.boundaryEvidence()) && plan.cells() != null
                && plan.cells().size() >= 2 && plan.cells().size() <= 32);
        var ids = new HashSet<String>();
        double previousY = Double.POSITIVE_INFINITY;
        for (var cell : plan.cells()) {
            require(cell != null && text(cell.id()) && ids.add(cell.id()) && cell.section() != null);
            finite(cell.centreXMetres()); finite(cell.centreZMetres());
            positive(cell.lengthMetres()); nonnegative(cell.iceCubicMetres());
            var section = cell.section();
            require(text(section.sourceFingerprint()));
            int n = section.lateralMetres().size();
            require(n >= 3 && n <= 255 && section.bedMetres().size() == n
                    && section.axisIndex() > 0 && section.axisIndex() < n - 1);
            double axisBed = section.bedMetres().get(section.axisIndex()); finite(axisBed);
            require(axisBed < previousY); previousY = axisBed;
            for (int i = 0; i < n; i++) {
                finite(section.lateralMetres().get(i)); finite(section.bedMetres().get(i));
                if (i > 0) positive(section.lateralMetres().get(i) - section.lateralMetres().get(i - 1));
            }
        }
        positive(plan.durationSeconds()); positive(plan.iceDensity()); positive(plan.gravity()); positive(plan.glenA());
        nonnegative(plan.beta()); require(plan.lockSideWalls() || plan.beta() > 0);
        require(plan.verticalLayers() >= 1 && plan.verticalLayers() <= 32 && plan.maximumSweeps() >= 1
                && plan.maximumSweeps() <= 10_000 && plan.maximumElementVisits() >= 1
                && plan.maximumElementVisits() <= 200_000_000L);
        positive(plan.forceTolerance()); require(plan.forceTolerance() <= .01);
    }

    private static S2IceSectionStorage.Geometry storage(Plan plan, Cell cell, double volume, int index,
                                                         BooleanSupplier cancelled) {
        var section = cell.section();
        var result = S2IceSectionStorage.solve(new S2IceSectionStorage.Input(plan.sourceIdentity(),
                plan.reachIdentity() + "/cell=" + index + "/id=" + cell.id(), section.lateralMetres(),
                section.bedMetres(), section.axisIndex(), cell.lengthMetres(), volume, plan.boundaryEvidence()),
                128, cancelled);
        return switch (result.status()) {
            case COMPLETE -> result.geometry();
            case EMPTY -> null;
            case CANCELLED -> throw new Halt(Status.CANCELLED);
            case REJECTED -> throw new Halt(Status.REJECTED);
            case UNSUPPORTED_RANGE, ITERATION_BUDGET -> throw new Halt(Status.UNSUPPORTED_RANGE);
        };
    }

    private static double level(Cell cell, S2IceSectionStorage.Geometry geometry) {
        return geometry == null ? cell.section().bedMetres().get(cell.section().axisIndex())
                : geometry.surfaceMetres();
    }

    private static String fingerprint(Plan plan, List<CellState> states, List<Face> faces,
                                      BooleanSupplier cancelled) {
        MessageDigest hash = digest(); string(hash, VERSION); string(hash, plan.sourceIdentity());
        string(hash, plan.reachIdentity()); string(hash, plan.boundaryEvidence());
        for (double value : new double[] {plan.durationSeconds(), plan.iceDensity(), plan.gravity(), plan.glenA(),
                plan.beta(), plan.forceTolerance()}) number(hash, value);
        hash.update(ByteBuffer.allocate(12).putInt(plan.lockSideWalls() ? 1 : 0)
                .putInt(plan.verticalLayers()).putInt(plan.maximumSweeps()).array());
        for (int i = 0; i < plan.cells().size(); i++) {
            poll(cancelled); var cell = plan.cells().get(i); var section = cell.section();
            string(hash, cell.id()); number(hash, cell.centreXMetres()); number(hash, cell.centreZMetres());
            number(hash, cell.lengthMetres()); number(hash, cell.iceCubicMetres());
            hash.update(ByteBuffer.allocate(4).putInt(section.axisIndex()).array());
            string(hash, section.sourceFingerprint());
            for (int j = 0; j < section.lateralMetres().size(); j++) {
                poll(cancelled); number(hash, section.lateralMetres().get(j)); number(hash, section.bedMetres().get(j));
            }
            geometry(hash, states.get(i).before()); geometry(hash, states.get(i).after());
        }
        for (var face : faces) {
            poll(cancelled); hash.update(ByteBuffer.allocate(8).putInt(face.index()).putInt(face.donorIndex()).array());
            for (double value : new double[] {face.centreDistanceMetres(), face.forcingNewtonsPerCubicMetre(),
                    face.signedDischargeCubicMetresPerSecond(), face.signedTransferCubicMetres()}) number(hash, value);
            if (face.mesh() == null) string(hash, "no-flow");
            else {
                string(hash, face.mesh().geometryFingerprint());
                number(hash, face.flow().relativeLocalResidual()); number(hash, face.flow().relativeForceImbalance());
                for (double speed : face.flow().speedMetresPerSecond()) { poll(cancelled); number(hash, speed); }
            }
        }
        return HexFormat.of().formatHex(hash.digest());
    }

    private static void geometry(MessageDigest hash, S2IceSectionStorage.Geometry geometry) {
        if (geometry == null) { string(hash, "empty"); return; }
        for (double value : new double[] {geometry.surfaceMetres(), geometry.areaSquareMetres(),
                geometry.leftMetres(), geometry.rightMetres(), geometry.representedIceCubicMetres(),
                geometry.volumeResidualCubicMetres()}) number(hash, value);
    }
    private static void string(MessageDigest hash, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); hash.update(bytes);
    }
    private static void number(MessageDigest hash, double value) { hash.update(ByteBuffer.allocate(8).putDouble(value).array()); }
    private static MessageDigest digest() {
        try { return MessageDigest.getInstance("SHA-256"); }
        catch (NoSuchAlgorithmException impossible) { throw new AssertionError(impossible); }
    }
    private static Result failure(Status status) { return new Result(status, List.of(), List.of(), 0, 0, null); }
    private static double sum(double a, double b) { double v = a + b; nonnegative(v); return v; }
    private static boolean text(String value) { return value != null && !value.isBlank(); }
    private static void require(boolean valid) { if (!valid) throw new IllegalArgumentException("Invalid variable reach"); }
    private static void finite(double value) { require(Double.isFinite(value)); }
    private static void nonnegative(double value) { require(Double.isFinite(value) && value >= 0); }
    private static void positive(double value) { require(Double.isFinite(value) && value > 0); }
    private static void poll(BooleanSupplier cancelled) {
        if (Thread.currentThread().isInterrupted() || cancelled.getAsBoolean()) throw new CancellationException();
    }
}
