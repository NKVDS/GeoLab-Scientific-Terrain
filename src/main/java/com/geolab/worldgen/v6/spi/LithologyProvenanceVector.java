package com.geolab.worldgen.v6.spi;

import com.geolab.worldgen.geology.ScientificRockType;
import com.geolab.worldgen.v6.core.V6DeterministicHash;
import java.util.Arrays;
import java.util.Objects;

/**
 * Normalized lithological clast provenance vector across {@link ScientificRockType}.
 *
 * <p>Propagated strictly upstream-to-downstream along ridge-wall -> cirque -> glacier/moraine -> outwash
 * pathways so MainChecker (MC-04) can mathematically reject foreign erratic or moraine blocks whose
 * parent rock never outcropped in the contributing catchment.</p>
 */
public final class LithologyProvenanceVector {
    private static final ScientificRockType[] ALL_ROCKS = ScientificRockType.values();
    private static final int COUNT = ALL_ROCKS.length;

    private final double[] weights;
    private final ScientificRockType dominant;

    private LithologyProvenanceVector(double[] normalizedWeights) {
        this.weights = normalizedWeights;
        int bestIdx = 0;
        double bestVal = -1.0;
        for (int i = 0; i < COUNT; i++) {
            if (normalizedWeights[i] > bestVal) {
                bestVal = normalizedWeights[i];
                bestIdx = i;
            }
        }
        this.dominant = ALL_ROCKS[bestIdx];
    }

    public static LithologyProvenanceVector single(ScientificRockType rock) {
        Objects.requireNonNull(rock, "rock");
        double[] w = new double[COUNT];
        w[rock.ordinal()] = 1.0;
        return new LithologyProvenanceVector(w);
    }

    public static LithologyProvenanceVector fromRawWeights(double[] rawWeights) {
        if (rawWeights == null || rawWeights.length != COUNT) {
            throw new IllegalArgumentException("Expected rawWeights of length " + COUNT);
        }
        double sum = 0.0;
        double[] copy = new double[COUNT];
        for (int i = 0; i < COUNT; i++) {
            if (!Double.isFinite(rawWeights[i])) {
                throw new IllegalArgumentException("Non-finite lithology provenance weight at index " + i);
            }
            double v = Math.max(0.0, rawWeights[i]);
            copy[i] = v;
            sum += v;
        }
        if (!Double.isFinite(sum)) {
            throw new IllegalArgumentException("Lithology provenance weights exceed finite range");
        }
        if (sum <= 1e-12) {
            copy[ScientificRockType.GNEISS.ordinal()] = 1.0;
            return new LithologyProvenanceVector(copy);
        }
        for (int i = 0; i < COUNT; i++) {
            copy[i] /= sum;
        }
        return new LithologyProvenanceVector(copy);
    }

    public static LithologyProvenanceVector blend(LithologyProvenanceVector a, double weightA,
                                                  LithologyProvenanceVector b, double weightB) {
        Objects.requireNonNull(a, "a");
        Objects.requireNonNull(b, "b");
        if (!Double.isFinite(weightA) || !Double.isFinite(weightB)) {
            throw new IllegalArgumentException("Non-finite lithology blend weight");
        }
        double wa = Math.max(0.0, weightA);
        double wb = Math.max(0.0, weightB);
        if (wa + wb <= 1e-12) return a;
        double[] out = new double[COUNT];
        for (int i = 0; i < COUNT; i++) {
            out[i] = a.weights[i] * wa + b.weights[i] * wb;
        }
        return fromRawWeights(out);
    }

    public double fraction(ScientificRockType rock) {
        return weights[rock.ordinal()];
    }

    public ScientificRockType dominantRock() {
        return dominant;
    }

    /** Deterministically samples a clast/erratic rock species according to this provenance distribution. */
    public ScientificRockType sampleClast(long hash) {
        double u = V6DeterministicHash.unitDouble(hash);
        double cdf = 0.0;
        for (int i = 0; i < COUNT; i++) {
            cdf += weights[i];
            if (u < cdf && weights[i] > 0.0) {
                return ALL_ROCKS[i];
            }
        }
        return dominant;
    }

    /**
     * Returns true if this downstream deposit contains any rock species exceeding {@code tolerance}
     * that has zero (or near-zero) presence in {@code upstreamAllowedEnvelope}.
     */
    public boolean hasUnexplainedForeignLithology(LithologyProvenanceVector upstreamAllowedEnvelope, double tolerance) {
        Objects.requireNonNull(upstreamAllowedEnvelope, "upstreamAllowedEnvelope");
        for (int i = 0; i < COUNT; i++) {
            if (this.weights[i] > tolerance && upstreamAllowedEnvelope.weights[i] <= 1e-6) {
                return true;
            }
        }
        return false;
    }

    public String summaryTop3() {
        int[] indices = new int[]{-1, -1, -1};
        for (int slot = 0; slot < 3; slot++) {
            double best = 0.01;
            int bestI = -1;
            for (int i = 0; i < COUNT; i++) {
                if (i == indices[0] || i == indices[1]) continue;
                if (weights[i] > best) {
                    best = weights[i];
                    bestI = i;
                }
            }
            indices[slot] = bestI;
        }
        StringBuilder sb = new StringBuilder();
        for (int idx : indices) {
            if (idx < 0) break;
            if (!sb.isEmpty()) sb.append(", ");
            sb.append(ALL_ROCKS[idx].path()).append('=').append(Math.round(weights[idx] * 100.0)).append('%');
        }
        return sb.toString();
    }

    @Override public boolean equals(Object o) {
        return this == o || (o instanceof LithologyProvenanceVector other && Arrays.equals(weights, other.weights));
    }

    @Override public int hashCode() {
        return Arrays.hashCode(weights);
    }
}
