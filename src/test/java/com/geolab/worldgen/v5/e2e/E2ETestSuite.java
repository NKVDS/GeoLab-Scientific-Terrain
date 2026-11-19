package com.geolab.worldgen.v5.e2e;

import java.util.List;

/**
 * Interface implemented by test suites across tiers 1 through 4.
 */
public interface E2ETestSuite {
    String suiteName();

    int tier();

    List<E2ETestCase> testCases();
}
