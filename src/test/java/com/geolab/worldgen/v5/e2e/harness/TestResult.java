package com.geolab.worldgen.v5.e2e.harness;

import java.util.Objects;

/**
 * Immutable outcome of an individual E2E test execution.
 *
 * @param id             unique test identifier (e.g. "T1_F01_001")
 * @param name           human-readable test name
 * @param featureId      target feature identifier (e.g. "F1" .. "F31")
 * @param tier           execution tier (1 = Feature, 2 = Boundary, 3 = Pairwise, 4 = Scenario)
 * @param status         test execution status
 * @param durationNanos  execution duration in nanoseconds
 * @param failureDetails details or stack trace if test failed or pending
 */
public record TestResult(
        String id,
        String name,
        String featureId,
        int tier,
        TestStatus status,
        long durationNanos,
        String failureDetails
) {
    public TestResult {
        Objects.requireNonNull(id, "Test id must not be null");
        Objects.requireNonNull(name, "Test name must not be null");
        Objects.requireNonNull(featureId, "Feature id must not be null");
        Objects.requireNonNull(status, "Status must not be null");
    }

    public boolean isSuccess() {
        return status == TestStatus.PASSED;
    }

    public boolean isFailure() {
        return status == TestStatus.FAILED;
    }

    public boolean isPending() {
        return status == TestStatus.PENDING_IMPLEMENTATION;
    }

    public boolean isSkipped() {
        return status == TestStatus.SKIPPED;
    }

    public double durationMillis() {
        return durationNanos / 1_000_000.0;
    }

    public static TestResult passed(String id, String name, String featureId, int tier, long durationNanos) {
        return new TestResult(id, name, featureId, tier, TestStatus.PASSED, durationNanos, null);
    }

    public static TestResult failed(String id, String name, String featureId, int tier, long durationNanos, String failureDetails) {
        return new TestResult(id, name, featureId, tier, TestStatus.FAILED, durationNanos, failureDetails);
    }

    public static TestResult pending(String id, String name, String featureId, int tier, long durationNanos, String failureDetails) {
        return new TestResult(id, name, featureId, tier, TestStatus.PENDING_IMPLEMENTATION, durationNanos, failureDetails);
    }

    public static TestResult skipped(String id, String name, String featureId, int tier, long durationNanos, String reason) {
        return new TestResult(id, name, featureId, tier, TestStatus.SKIPPED, durationNanos, reason);
    }
}
