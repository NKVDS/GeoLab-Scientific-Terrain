package com.geolab.worldgen.v5;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Bounded, uncalibrated, unit-along-flow-width diagnostic; never changes terrain or infers ice. */
public final class S2IceErosionLedger {
    private S2IceErosionLedger() {}

    public record Inputs(List<Double> erodibleRockCubicMetresByBedEdge,
                         double erosionMetresPerSpeedPerYear, double durationYears,
                         double depositionFraction, double exportFraction, String evidence) {
        public Inputs {
            erodibleRockCubicMetresByBedEdge = List.copyOf(erodibleRockCubicMetresByBedEdge);
            erodibleRockCubicMetresByBedEdge.forEach(S2IceErosionLedger::nonnegative);
            nonnegative(erosionMetresPerSpeedPerYear); nonnegative(durationYears);
            nonnegative(depositionFraction); nonnegative(exportFraction);
            if (depositionFraction > 1 || exportFraction > 1
                    || Math.abs(depositionFraction + exportFraction - 1) > 1e-12
                    || evidence == null || evidence.isBlank())
                throw new IllegalArgumentException("Explicit partition summing to one and evidence required");
        }
    }

    public record EdgeBalance(int bedEdgeIndex, double bedLengthMetres,
                              double meanSpeedMetresPerSecond, double requestedDetachedCubicMetres,
                              double initialCubicMetres, double detachedCubicMetres,
                              double depositedCubicMetres, double exportedCubicMetres,
                              double remainingCubicMetres) {}

    public record SolidBalance(double initialCubicMetres, double detachedCubicMetres,
                               double depositedCubicMetres, double exportedCubicMetres,
                               double remainingCubicMetres) {}

    public record Result(List<EdgeBalance> edges, SolidBalance solidBalance,
                         String geometryFingerprint, String speedDigest, String fingerprint) {
        public Result { edges = List.copyOf(edges); }
    }

    /** Caller retains provenance pairing; COMPLETE alone is not independent authentication. */
    public record LedgerInput(S2IceSectionMesh.MeshPlan mesh, S2IceSectionFlow.Plan flowPlan,
                              S2IceSectionFlow.Result flow, Inputs inputs, String flowEvidence) {
        public LedgerInput {
            Objects.requireNonNull(mesh); Objects.requireNonNull(flowPlan); Objects.requireNonNull(flow);
            Objects.requireNonNull(inputs);
            if (flowEvidence == null || flowEvidence.isBlank())
                throw new IllegalArgumentException("Explicit paired flow evidence required");
        }
    }

    public static Result evaluate(LedgerInput input, BooleanSupplier cancelled) {
        Objects.requireNonNull(input); Objects.requireNonNull(cancelled);
        var mesh = input.mesh(); var flowPlan = input.flowPlan();
        var flow = input.flow(); var inputs = input.inputs();
        checkCancelled(cancelled);
        if (flow.status() != S2IceSectionFlow.Status.COMPLETE
                || !mesh.vertices().equals(flowPlan.vertices())
                || !mesh.triangles().equals(flowPlan.triangles())
                || !mesh.bedEdges().equals(flowPlan.bedEdges())
                || mesh.bedEdges().isEmpty()
                || inputs.erodibleRockCubicMetresByBedEdge().size() != mesh.bedEdges().size()
                || flow.speedMetresPerSecond().size() != mesh.vertices().size())
            throw new IllegalArgumentException("Complete matching flow, geometry and every bed inventory required");
        flow.speedMetresPerSecond().forEach(S2IceErosionLedger::nonnegative);
        nonnegative(mesh.estimatedIceArea());
        nonnegative(flow.drivingNewtonsPerMetre()); nonnegative(flow.slidingResistanceNewtonsPerMetre());
        nonnegative(flow.lockedResistanceNewtonsPerMetre()); nonnegative(flow.relativeLocalResidual());
        nonnegative(flow.relativeForceImbalance());
        if (mesh.estimatedIceArea() == 0 || flow.sweeps() < 0 || flow.elementVisits() < 0)
            throw new IllegalArgumentException("Invalid geometry area or flow counters");
        if (mesh.geometryFingerprint() == null || mesh.geometryFingerprint().isBlank())
            throw new IllegalArgumentException("Geometry fingerprint required");
        var boundaryCounts = new java.util.HashMap<Long, Integer>();
        for (var t : mesh.triangles()) {
            checkCancelled(cancelled);
            int[] nodes = {t.a(), t.b(), t.c()};
            for (int j = 0; j < 3; j++) {
                int a = nodes[j], b = nodes[(j + 1) % 3];
                if (a < 0 || b < 0 || a >= mesh.vertices().size() || b >= mesh.vertices().size() || a == b)
                    throw new IllegalArgumentException("Invalid triangle indices");
                boundaryCounts.merge(edgeKey(a, b), 1, Integer::sum);
            }
        }
        var seen = new java.util.HashSet<Long>();
        for (var edge : mesh.bedEdges()) {
            long key = edgeKey(edge.a(), edge.b());
            if (boundaryCounts.getOrDefault(key, 0) != 1 || !seen.add(key))
                throw new IllegalArgumentException("Unique real boundary bed edges required");
        }

        var edges = new ArrayList<EdgeBalance>();
        double initial = 0, detached = 0, deposited = 0, exported = 0, remaining = 0;
        for (int i = 0; i < mesh.bedEdges().size(); i++) {
            checkCancelled(cancelled);
            var edge = mesh.bedEdges().get(i);
            var a = mesh.vertices().get(edge.a()); var b = mesh.vertices().get(edge.b());
            double length = Math.hypot(b.yMetres() - a.yMetres(), b.zMetres() - a.zMetres());
            double speed = flow.speedMetresPerSecond().get(edge.a()) / 2
                    + flow.speedMetresPerSecond().get(edge.b()) / 2;
            double requested = inputs.erosionMetresPerSpeedPerYear() * speed * inputs.durationYears() * length;
            nonnegative(length); nonnegative(requested);
            if (length == 0) throw new IllegalArgumentException("Degenerate bed edge");
            double stock = inputs.erodibleRockCubicMetresByBedEdge().get(i);
            double take = Math.min(stock, requested);
            double deposit = take * inputs.depositionFraction();
            double export = take - deposit;
            double rest = stock - take;
            edges.add(new EdgeBalance(i, length, speed, requested, stock, take, deposit, export, rest));
            initial += stock; detached += take; deposited += deposit; exported += export; remaining += rest;
            nonnegative(initial); nonnegative(detached); nonnegative(deposited);
            nonnegative(exported); nonnegative(remaining);
        }
        var balance = new SolidBalance(initial, detached, deposited, exported, remaining);
        String identity = "S2IceErosionLedger-v1|unit-along-flow-width|" + mesh + "|" + flowPlan
                + "|" + flow + "|" + inputs + "|" + input.flowEvidence() + "|" + edges + "|" + balance;
        checkCancelled(cancelled);
        return new Result(edges, balance, mesh.geometryFingerprint(),
                fingerprint(flow.speedMetresPerSecond().toString()), fingerprint(identity));
    }

    private static long edgeKey(int a, int b) {
        return ((long) Math.min(a, b) << 32) | (Math.max(a, b) & 0xffffffffL);
    }

    private static void nonnegative(double value) {
        if (!Double.isFinite(value) || value < 0)
            throw new IllegalArgumentException("Finite nonnegative quantity required");
    }

    private static void checkCancelled(BooleanSupplier cancelled) {
        if (cancelled.getAsBoolean() || Thread.currentThread().isInterrupted()) throw new CancellationException();
    }

    private static String fingerprint(String identity) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256")
                    .digest(identity.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException impossible) {
            throw new IllegalStateException(impossible);
        }
    }
}
