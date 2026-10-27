package com.geolab.worldgen.natural;

import java.util.Collections;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;

/**
 * Cover-limited mechanical regolith production: P=P0 exp(-H/H*), where P is
 * compact bedrock loss in m/year and H is porous bulk cover in metres.
 * Assumes conserved solid volume and expansion 1/(1-porosity), with no solute
 * loss. This is not a calibrated frost-cracking, rockfall or glacier model.
 * See Landlab ExponentialWeathererIntegrated for the analytic integration.
 */
public final class SparseRegolithProduction {
    public static final String VERSION = "sparse-cover-limited-regolith-production-v1";

    public record Parameters(double bareRockRateMetresPerYear, double coverDecayDepthMetres) {
        public Parameters {
            if (!Double.isFinite(bareRockRateMetresPerYear) || bareRockRateMetresPerYear < 0
                    || !Double.isFinite(coverDecayDepthMetres) || coverDecayDepthMetres <= 0)
                throw new IllegalArgumentException("Invalid regolith production parameters");
        }
        double bedrockLoss(double bulkCover, double porosity, double years) {
            if (bareRockRateMetresPerYear == 0) return 0;
            double solidDecay = (1 - porosity) * coverDecayDepthMetres;
            // log(1+exp(x)) avoids overflow for long intervals or thick covers.
            double x = Math.log(bareRockRateMetresPerYear) + Math.log(years)
                    - Math.log(solidDecay) - bulkCover / coverDecayDepthMetres;
            return solidDecay * (Math.max(x, 0) + Math.log1p(Math.exp(-Math.abs(x))));
        }
    }

    private final String meshFingerprint, evidence, fingerprint;
    private final Map<String, Parameters> byNode;
    private final double maximumOmittedRateMetresPerYear;

    public SparseRegolithProduction(SparseLandscapeEvolution.Mesh mesh, Map<String, Parameters> byNode,
                                    String parameterEvidence) {
        this(mesh, byNode, parameterEvidence, 0);
    }
    /** Optional explicit rate truncation; each node's omitted depth is bounded by rate * total years. */
    public SparseRegolithProduction(SparseLandscapeEvolution.Mesh mesh, Map<String, Parameters> byNode,
                                    String parameterEvidence, double maximumOmittedRateMetresPerYear) {
        Objects.requireNonNull(mesh); Objects.requireNonNull(byNode);
        if (!Double.isFinite(maximumOmittedRateMetresPerYear) || maximumOmittedRateMetresPerYear < 0)
            throw new IllegalArgumentException("Invalid explicit production truncation bound");
        this.maximumOmittedRateMetresPerYear = maximumOmittedRateMetresPerYear;
        if (parameterEvidence == null || parameterEvidence.isBlank())
            throw new IllegalArgumentException("Regolith parameters require an explicit evidence/assumption record");
        var copy = new TreeMap<String, Parameters>();
        byNode.forEach((id, p) -> copy.put(Objects.requireNonNull(id), Objects.requireNonNull(p)));
        var ids = new java.util.TreeSet<String>(); mesh.nodes().forEach(n -> ids.add(n.id()));
        if (!ids.equals(copy.keySet())) throw new IllegalArgumentException("Regolith parameters must cover exactly this mesh");
        this.byNode = Collections.unmodifiableMap(copy); evidence = parameterEvidence;
        meshFingerprint = mesh.fingerprint();
        String original = NaturalDigests.digest(VERSION, meshFingerprint, copy.toString(), evidence);
        fingerprint = maximumOmittedRateMetresPerYear == 0 ? original : NaturalDigests.digest(
                "regolith-explicit-rate-truncation-v1", original, Double.toHexString(maximumOmittedRateMetresPerYear));
    }
    public Parameters parameters(String nodeId) { return Objects.requireNonNull(byNode.get(nodeId), "Unknown regolith node"); }
    public String parameterEvidence() { return evidence; }
    public String fingerprint() { return fingerprint; }
    public double maximumOmittedRateMetresPerYear() { return maximumOmittedRateMetresPerYear; }
    boolean isProductionTruncated(String nodeId, double bulkCoverMetres) {
        var p = parameters(nodeId);
        return maximumOmittedRateMetresPerYear > 0 && p.bareRockRateMetresPerYear() > 0
                && Math.log(p.bareRockRateMetresPerYear()) - bulkCoverMetres / p.coverDecayDepthMetres()
                <= Math.log(maximumOmittedRateMetresPerYear);
    }
    public void requireMesh(SparseLandscapeEvolution.Mesh mesh) {
        if (!meshFingerprint.equals(mesh.fingerprint()))
            throw new IllegalArgumentException("Regolith model belongs to a different initial mesh");
    }
}
