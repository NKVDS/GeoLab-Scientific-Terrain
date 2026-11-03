package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Finite straight-valley continuity diagnostic; never evolves geometry or transports rock. */
public final class S2GlacialLongitudinalBalance {
    private S2GlacialLongitudinalBalance() {}
    public static final double SECONDS_PER_YEAR = 365.25 * 86400;
    public enum Status { COMPLETE, REJECTED, WORK_BUDGET, CANCELLED }
    /** Inventory IDs and supports are caller-declared, not independently mapped three-dimensional erosion stock. */
    public record Section(double stationMetres, S2GlacialSectionScenario.Result scenario,
                          String rockInventoryId, double rockInventoryCubicMetres) {}
    public record ControlVolume(double lengthMetres, double initialIceVolumeCubicMetres,
            double finalIceVolumeCubicMetres, double accumulationRateCubicMetresPerSecond,
            double ablationRateCubicMetresPerSecond, double lateralInflowRate,
            double lateralOutflowRate) {}
    public record Boundary(double upstreamFlux, double downstreamFlux, String evidence) {}
    public record SectionFlux(double stationMetres, double areaSquareMetres,
                              double dischargeCubicMetresPerSecond, String rockInventoryId,
                              double rockInventoryCubicMetres) {}
    public record SegmentBalance(double actualDeltaCubicMetres, double expectedDeltaCubicMetres,
                                 double residualCubicMetres) {}
    public record Result(Status status, List<SectionFlux> sections, List<SegmentBalance> segments,
                         double totalUniqueRockInventoryCubicMetres, String fingerprint) {
        public Result {
            sections = List.copyOf(sections); segments = List.copyOf(segments);
            if (status == null || (status != Status.COMPLETE && (!sections.isEmpty()
                    || !segments.isEmpty() || totalUniqueRockInventoryCubicMetres != 0 || fingerprint != null)))
                throw new IllegalArgumentException("Atomic result required");
        }
    }
    public static Result evaluate(List<Section> sections, List<ControlVolume> segments,
            Boundary boundary, double iceDensityKilogramsPerCubicMetre, double gravityMetresPerSecondSquared,
            double durationYears, double relativeTolerance, String evidence,
            BooleanSupplier cancelled) {
        return evaluate(sections, segments, boundary, iceDensityKilogramsPerCubicMetre,
                gravityMetresPerSecondSquared, durationYears, relativeTolerance, evidence,
                131072, cancelled);
    }
    public static Result evaluate(List<Section> sections, List<ControlVolume> segments,
            Boundary boundary, double iceDensityKilogramsPerCubicMetre, double gravityMetresPerSecondSquared,
            double durationYears, double relativeTolerance, String evidence,
            long maximumTriangleVisits, BooleanSupplier cancelled) {
        try {
            require(cancelled != null); poll(cancelled);
            require(sections != null && segments != null && boundary != null);
            sections = List.copyOf(sections); segments = List.copyOf(segments);
            require(sections.size() >= 2 && sections.size() <= 256 && segments.size() == sections.size()-1);
            nonnegative(durationYears); nonnegative(relativeTolerance);
            nonnegative(iceDensityKilogramsPerCubicMetre); nonnegative(gravityMetresPerSecondSquared);
            require(iceDensityKilogramsPerCubicMetre > 0 && gravityMetresPerSecondSquared > 0);
            require(durationYears > 0 && relativeTolerance > 0 && relativeTolerance <= .01
                    && maximumTriangleVisits > 0 && maximumTriangleVisits <= 131072);
            text(evidence); text(boundary.evidence());
            nonnegative(boundary.upstreamFlux()); nonnegative(boundary.downstreamFlux());
            double seconds = durationYears * SECONDS_PER_YEAR; nonnegative(seconds);
            var fluxes = new ArrayList<SectionFlux>(); var balances = new ArrayList<SegmentBalance>();
            var ids = new HashSet<String>(); double rock = 0; long visits = 0;
            var reference = sections.get(0).scenario();
            require(reference != null && reference.status() == S2GlacialSectionScenario.Status.COMPLETE);
            for (int i = 0; i < sections.size(); i++) {
                var s = sections.get(i);
                require(s.scenario() != null && s.scenario().status() == S2GlacialSectionScenario.Status.COMPLETE);
                if (i > 0) require(s.stationMetres() > sections.get(i-1).stationMetres()
                        && s.scenario().profile().iceSurfaceMetres() < sections.get(i-1).scenario().profile().iceSurfaceMetres());
            }
            for (int index = 0; index < sections.size(); index++) {
                var section = sections.get(index);
                poll(cancelled); nonnegative(section.stationMetres()); nonnegative(section.rockInventoryCubicMetres());
                text(section.rockInventoryId()); require(ids.add(section.rockInventoryId()));
                rock += section.rockInventoryCubicMetres(); nonnegative(rock);
                var scenario = section.scenario();
                require(scenario != null && scenario.status() == S2GlacialSectionScenario.Status.COMPLETE);
                var p = scenario.profile(); var r = reference.profile();
                int left = Math.max(0, index-1), right = Math.min(sections.size()-1, index+1);
                double slope = (sections.get(left).scenario().profile().iceSurfaceMetres()
                        - sections.get(right).scenario().profile().iceSurfaceMetres())
                        / (sections.get(right).stationMetres()-sections.get(left).stationMetres());
                double forcing = iceDensityKilogramsPerCubicMetre * gravityMetresPerSecondSquared * slope;
                require(close(forcing, scenario.flowPlan().forcingNewtonsPerCubicMetre(), 1e-8)
                        && scenario.flowPlan().glenA() == reference.flowPlan().glenA());
                require(p.lateralMetres().equals(r.lateralMetres()) && p.verticalLayers() == r.verticalLayers()
                        && p.lockSideWalls() == r.lockSideWalls() && p.beta() == r.beta()
                        && scenario.sourceEvidence().equals(reference.sourceEvidence())
                        && scenario.sourceEvidence().equals(p.evidence())
                        && scenario.flowEvidence().equals(reference.flowEvidence()));
                var mesh = S2IceSectionMesh.build(p);
                require(mesh.geometryFingerprint().equals(scenario.meshFingerprint())
                        && mesh.geometryFingerprint().equals(scenario.ledger().geometryFingerprint()));
                var speeds = scenario.flow().speedMetresPerSecond();
                require(speeds.size() == mesh.vertices().size());
                for (double speed : speeds) nonnegative(speed);
                double area = 0, discharge = 0;
                for (var t : mesh.triangles()) {
                    poll(cancelled);
                    if (++visits > maximumTriangleVisits) return failure(Status.WORK_BUDGET);
                    var a = mesh.vertices().get(t.a()); var b = mesh.vertices().get(t.b()); var c = mesh.vertices().get(t.c());
                    double triangleArea = ((b.yMetres()-a.yMetres())*(c.zMetres()-a.zMetres())
                            -(c.yMetres()-a.yMetres())*(b.zMetres()-a.zMetres()))/2;
                    require(triangleArea > 0); area += triangleArea;
                    discharge += triangleArea * (speeds.get(t.a())/3 + speeds.get(t.b())/3 + speeds.get(t.c())/3);
                }
                nonnegative(area); nonnegative(discharge);
                fluxes.add(new SectionFlux(section.stationMetres(), area, discharge,
                        section.rockInventoryId(), section.rockInventoryCubicMetres()));
            }
            require(close(fluxes.get(0).dischargeCubicMetresPerSecond(), boundary.upstreamFlux(), relativeTolerance)
                    && close(fluxes.get(fluxes.size()-1).dischargeCubicMetresPerSecond(), boundary.downstreamFlux(), relativeTolerance));
            for (int i = 0; i < segments.size(); i++) {
                poll(cancelled); var s = segments.get(i);
                nonnegative(s.lengthMetres()); require(s.lengthMetres() > 0
                        && sections.get(i+1).stationMetres()-sections.get(i).stationMetres() == s.lengthMetres());
                nonnegative(s.initialIceVolumeCubicMetres()); nonnegative(s.finalIceVolumeCubicMetres());
                nonnegative(s.accumulationRateCubicMetresPerSecond()); nonnegative(s.ablationRateCubicMetresPerSecond());
                nonnegative(s.lateralInflowRate()); nonnegative(s.lateralOutflowRate());
                double actual = s.finalIceVolumeCubicMetres()-s.initialIceVolumeCubicMetres();
                double expected = (fluxes.get(i).dischargeCubicMetresPerSecond()-fluxes.get(i+1).dischargeCubicMetresPerSecond()
                        + s.accumulationRateCubicMetresPerSecond()-s.ablationRateCubicMetresPerSecond()
                        + s.lateralInflowRate()-s.lateralOutflowRate())*seconds;
                require(close(actual, expected, relativeTolerance));
                balances.add(new SegmentBalance(actual, expected, actual-expected));
            }
            poll(cancelled);
            String fingerprint = fingerprint(sections, segments, boundary, iceDensityKilogramsPerCubicMetre,
                    gravityMetresPerSecondSquared, durationYears, relativeTolerance, evidence);
            poll(cancelled);
            return new Result(Status.COMPLETE, fluxes, balances, rock, fingerprint);
        } catch (CancellationException failure) { return failure(Status.CANCELLED);
        } catch (IllegalArgumentException | NullPointerException failure) { return failure(Status.REJECTED);
        }
    }
    private static String fingerprint(List<Section> sections, List<ControlVolume> segments, Boundary boundary,
            double density, double gravity, double years, double tolerance, String evidence) {
        try {
            var bytes = new ByteArrayOutputStream(); var out = new DataOutputStream(bytes);
            writeString(out, "S2GlacialLongitudinalBalance-v2");
            out.writeDouble(density); out.writeDouble(gravity); out.writeDouble(years); out.writeDouble(tolerance);
            writeString(out, evidence); out.writeDouble(boundary.upstreamFlux()); out.writeDouble(boundary.downstreamFlux());
            writeString(out, boundary.evidence()); out.writeInt(sections.size());
            for (var section : sections) {
                out.writeDouble(section.stationMetres()); writeString(out, section.rockInventoryId());
                out.writeDouble(section.rockInventoryCubicMetres()); var s = section.scenario(); var p = s.profile();
                writeString(out, s.sourceEvidence()); writeString(out, s.flowEvidence()); writeString(out, s.meshFingerprint());
                writeString(out, s.ledger().fingerprint()); out.writeInt(p.lateralMetres().size());
                for (int i = 0; i < p.lateralMetres().size(); i++) { out.writeDouble(p.lateralMetres().get(i)); out.writeDouble(p.bedMetres().get(i)); }
                out.writeDouble(p.iceSurfaceMetres()); out.writeBoolean(p.lockSideWalls()); out.writeDouble(p.beta()); out.writeInt(p.verticalLayers());
                var plan = s.flowPlan(); out.writeDouble(plan.glenA()); out.writeDouble(plan.forcingNewtonsPerCubicMetre());
                out.writeInt(plan.maximumSweeps()); out.writeLong(plan.maximumElementVisits()); out.writeDouble(plan.relativeForceTolerance());
                var f = s.flow(); out.writeInt(f.speedMetresPerSecond().size());
                for (double speed : f.speedMetresPerSecond()) out.writeDouble(speed);
                out.writeInt(f.sweeps()); out.writeLong(f.elementVisits()); out.writeDouble(f.drivingNewtonsPerMetre());
                out.writeDouble(f.slidingResistanceNewtonsPerMetre()); out.writeDouble(f.lockedResistanceNewtonsPerMetre());
                out.writeDouble(f.relativeLocalResidual()); out.writeDouble(f.relativeForceImbalance());
            }
            out.writeInt(segments.size());
            for (var s : segments) {
                out.writeDouble(s.lengthMetres()); out.writeDouble(s.initialIceVolumeCubicMetres()); out.writeDouble(s.finalIceVolumeCubicMetres());
                out.writeDouble(s.accumulationRateCubicMetresPerSecond()); out.writeDouble(s.ablationRateCubicMetresPerSecond());
                out.writeDouble(s.lateralInflowRate()); out.writeDouble(s.lateralOutflowRate());
            }
            out.flush(); return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray()));
        } catch (IOException | NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
    }
    private static void writeString(DataOutputStream out, String value) throws IOException {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8); out.writeInt(bytes.length); out.write(bytes);
    }
    private static boolean close(double a, double b, double tolerance) {
        if (!Double.isFinite(a) || !Double.isFinite(b)) return false;
        double scale = Math.max(Math.abs(a), Math.abs(b));
        return scale == 0 || Math.abs(a/scale-b/scale) <= tolerance;
    }
    private static void require(boolean condition) { if (!condition) throw new IllegalArgumentException("Invalid longitudinal contract"); }
    private static void nonnegative(double value) { require(Double.isFinite(value) && value >= 0); }
    private static void text(String value) { require(value != null && !value.isBlank()); }
    private static void poll(BooleanSupplier cancelled) { if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException(); }
    private static Result failure(Status status) { return new Result(status, List.of(), List.of(), 0, null); }
}
