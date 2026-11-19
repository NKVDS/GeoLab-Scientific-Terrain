package com.geolab.worldgen.v5.e2e;

import java.util.Objects;

/**
 * Executable test definition with metadata.
 */
public record E2ETestCase(
        String id,
        String name,
        String featureId,
        int tier,
        E2ETestAction action
) {
    public E2ETestCase {
        Objects.requireNonNull(id, "Test id cannot be null");
        Objects.requireNonNull(name, "Test name cannot be null");
        Objects.requireNonNull(featureId, "Feature id cannot be null");
        Objects.requireNonNull(action, "Test action cannot be null");
    }

    @FunctionalInterface
    public interface E2ETestAction {
        void execute() throws Throwable;
    }
}
