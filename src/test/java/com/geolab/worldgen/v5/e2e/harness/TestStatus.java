package com.geolab.worldgen.v5.e2e.harness;

/**
 * Execution status for E2E test cases across all tiers.
 */
public enum TestStatus {
    PASSED("PASS", "PASSED"),
    FAILED("FAIL", "FAILED"),
    PENDING_IMPLEMENTATION("PEND", "PENDING_IMPLEMENTATION"),
    SKIPPED("SKIP", "SKIPPED");

    private final String shortCode;
    private final String displayName;

    TestStatus(String shortCode, String displayName) {
        this.shortCode = shortCode;
        this.displayName = displayName;
    }

    public String shortCode() {
        return shortCode;
    }

    public String displayName() {
        return displayName;
    }

    public boolean isSuccess() {
        return this == PASSED;
    }

    public boolean isFailure() {
        return this == FAILED;
    }

    public boolean isPending() {
        return this == PENDING_IMPLEMENTATION;
    }

    public boolean isSkipped() {
        return this == SKIPPED;
    }
}
