package com.geolab.worldgen.v5.dag;

import com.geolab.worldgen.v5.S2WorldNbt;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/**
 * Pure declarative geomorphic/hydrological/cryospheric operator in the V5 Layered Field DAG.
 *
 * <p>Operators never hold references to upstream operator classes; they declare their bounded
 * 4m-grid causal halo radius and read/write {@link FieldKey} sets, achieving O(1) modular
 * composition complexity.</p>
 */
public interface GeoOperator {

    /** Stable scientific operator identifier for provenance ledgers and world identity hashes. */
    String id();

    /**
     * Exact upper bound of 4m-grid halo rings consumed by this operator.
     * Upon completion, {@link GeoStateWindow#consumeHaloRings(int)} advances the valid interior
     * inset by this amount.
     */
    int causalHaloRings4m();

    /** Declared input channels read by this operator. */
    Set<FieldKey> reads();

    /** Declared output/mutated channels written by this operator. */
    Set<FieldKey> writes();

    /** Executes the operator in-place on the current valid region of {@code window}. */
    void apply(GeoStateWindow window, Context context);

    record Context(
            long seed,
            S2WorldNbt.Identity worldIdentity,
            BooleanSupplier cancelled
    ) {
        public void checkCancelled() {
            if ((cancelled != null && cancelled.getAsBoolean()) || Thread.currentThread().isInterrupted()) {
                throw new CancellationException("GeoOperator cancelled");
            }
        }
    }
}
