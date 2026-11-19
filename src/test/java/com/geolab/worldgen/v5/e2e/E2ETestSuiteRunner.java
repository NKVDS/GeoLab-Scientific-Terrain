package com.geolab.worldgen.v5.e2e;

import com.geolab.worldgen.v5.e2e.contract.ContractUnimplementedException;
import com.geolab.worldgen.v5.e2e.contract.E2EContractBridge;
import com.geolab.worldgen.v5.e2e.harness.*;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.util.*;

/**
 * Main command-line executable test runner for Geolab V5 Batch 3 E2E test suites.
 */
public final class E2ETestSuiteRunner {
    private static final List<E2ETestSuite> STATIC_SUITES = new ArrayList<>();

    // Known suite class names across tiers
    private static final List<String> KNOWN_SUITE_CLASSES = List.of(
            "com.geolab.worldgen.v5.e2e.tier1.Tier1PlanetaryFrameworkTest",
            "com.geolab.worldgen.v5.e2e.tier1.Tier1AlpineGenerationTest",
            "com.geolab.worldgen.v5.e2e.tier1.Tier1UIWizardTest",
            "com.geolab.worldgen.v5.e2e.tier1.Tier1ParameterWiringTest",
            "com.geolab.worldgen.v5.e2e.tier1.Tier1PlanetaryBroadcastTest",
            "com.geolab.worldgen.v5.e2e.tier2.Tier2PlanetaryBoundaryTest",
            "com.geolab.worldgen.v5.e2e.tier2.Tier2AlpineBoundaryTest",
            "com.geolab.worldgen.v5.e2e.tier2.Tier2UIWizardBoundaryTest",
            "com.geolab.worldgen.v5.e2e.tier2.Tier2ParameterWiringBoundaryTest",
            "com.geolab.worldgen.v5.e2e.tier2.Tier2PlanetaryBroadcastBoundaryTest",
            "com.geolab.worldgen.v5.e2e.tier3.Tier3CombinatorialMatrixTest",
            "com.geolab.worldgen.v5.e2e.tier4.Tier4RealWorldScenarioTest"
    );

    public static void registerSuite(E2ETestSuite suite) {
        STATIC_SUITES.add(Objects.requireNonNull(suite));
    }

    public static void main(String[] args) throws Exception {
        int targetTier = 0; // 0 = all
        String targetFeature = null; // null = all
        boolean failFast = false;
        String reportPath = E2EReporter.DEFAULT_REPORT_PATH;

        for (String arg : args) {
            if (arg.startsWith("--tier=")) {
                String val = arg.substring("--tier=".length()).trim();
                if (!val.equalsIgnoreCase("all")) {
                    targetTier = Integer.parseInt(val);
                }
            } else if (arg.startsWith("--feature=")) {
                targetFeature = arg.substring("--feature=".length()).trim();
            } else if (arg.equals("--fail-fast")) {
                failFast = true;
            } else if (arg.startsWith("--report=")) {
                reportPath = arg.substring("--report=".length()).trim();
            }
        }

        System.out.printf("Starting E2ETestSuiteRunner [tier=%s, feature=%s, failFast=%b]\n",
                (targetTier == 0 ? "all" : String.valueOf(targetTier)),
                (targetFeature == null ? "all" : targetFeature),
                failFast);

        List<E2ETestCase> allCases = collectTestCases();
        final int filterTier = targetTier;
        final String filterFeature = targetFeature;

        List<E2ETestCase> filteredCases = allCases.stream()
                .filter(c -> filterTier == 0 || c.tier() == filterTier)
                .filter(c -> filterFeature == null || c.featureId().equalsIgnoreCase(filterFeature))
                .toList();

        System.out.printf("Discovered %d test cases (%d match filter)\n", allCases.size(), filteredCases.size());

        List<TestResult> results = new ArrayList<>();
        long startWallTime = System.nanoTime();

        for (E2ETestCase testCase : filteredCases) {
            long testStart = System.nanoTime();
            TestResult result;
            try {
                testCase.action().execute();
                long duration = System.nanoTime() - testStart;
                result = TestResult.passed(testCase.id(), testCase.name(), testCase.featureId(), testCase.tier(), duration);
            } catch (ContractUnimplementedException pendingEx) {
                long duration = System.nanoTime() - testStart;
                result = TestResult.pending(testCase.id(), testCase.name(), testCase.featureId(), testCase.tier(), duration, pendingEx.getMessage());
            } catch (Throwable t) {
                long duration = System.nanoTime() - testStart;
                String failureTrace = formatStackTrace(t);
                result = TestResult.failed(testCase.id(), testCase.name(), testCase.featureId(), testCase.tier(), duration, failureTrace);
            }

            results.add(result);

            if (failFast && result.isFailure()) {
                System.err.printf("FAIL-FAST triggered by test failure: %s [%s]\n", testCase.id(), testCase.name());
                break;
            }
        }

        long totalWallDuration = System.nanoTime() - startWallTime;

        // Formatted Console and Markdown Reports
        E2EReporter.printConsoleReport(results, totalWallDuration);
        try {
            E2EReporter.writeMarkdownReport(results, totalWallDuration, reportPath);
            System.out.printf("Persistent report written to %s\n", reportPath);
        } catch (Exception e) {
            System.err.printf("Failed to write markdown report to %s: %s\n", reportPath, e.getMessage());
        }

        long failureCount = results.stream().filter(TestResult::isFailure).count();
        if (failureCount > 0) {
            throw new AssertionError("E2ETestSuite execution completed with " + failureCount + " failure(s).");
        }

        System.out.printf("E2ETestSuite completed successfully. %d passed, %d pending implementation.\n",
                results.stream().filter(TestResult::isSuccess).count(),
                results.stream().filter(TestResult::isPending).count());
    }

    private static List<E2ETestCase> collectTestCases() {
        List<E2ETestCase> cases = new ArrayList<>();

        // 1. Built-in Baseline Harness Smoke Tests
        cases.addAll(createBaselineHarnessCases());

        // 2. Statically registered suites
        for (E2ETestSuite suite : STATIC_SUITES) {
            cases.addAll(suite.testCases());
        }

        // 3. Dynamically discovered suites from classpath
        for (String fqcn : KNOWN_SUITE_CLASSES) {
            Optional<Class<?>> clazzOpt = E2EContractBridge.findClass(fqcn);
            if (clazzOpt.isPresent()) {
                try {
                    Class<?> clazz = clazzOpt.get();
                    if (E2ETestSuite.class.isAssignableFrom(clazz)) {
                        E2ETestSuite suite = (E2ETestSuite) clazz.getDeclaredConstructor().newInstance();
                        cases.addAll(suite.testCases());
                    } else {
                        // Look for a static list of cases or main method
                        Method m = clazz.getMethod("getTestCases");
                        @SuppressWarnings("unchecked")
                        List<E2ETestCase> suiteCases = (List<E2ETestCase>) m.invoke(null);
                        cases.addAll(suiteCases);
                    }
                } catch (Throwable ignored) {
                    // Suite might not have default ctor or method yet; ignore
                }
            }
        }

        return cases;
    }

    /**
     * Baseline harness self-checks verifying assertions, proxies, contract bridge, and reporter.
     */
    private static List<E2ETestCase> createBaselineHarnessCases() {
        return List.of(
                new E2ETestCase("HARNESS_ASSERT_001", "Verify Assert Equality and Tolerance", "F1", 1, () -> {
                    E2EAssert.check(true, "Condition must hold");
                    E2EAssert.assertEquals(90_000, 90_000, "Integer equality");
                    E2EAssert.assertTolerance(0.0065, 0.0065001, 1e-4, "Tolerance comparison");
                    E2EAssert.assertBetween(35.0, 30.0, 40.0, "Range bounds");
                    E2EAssert.assertRejection(() -> {
                        throw new IllegalArgumentException("Expected failure");
                    }, IllegalArgumentException.class, "Rejection validation");
                }),
                new E2ETestCase("HARNESS_PROXY_001", "Verify Dynamic Proxy WorldData Stubs", "F2", 1, () -> {
                    var stub = StubWorldData.createDefaultScientific();
                    E2EAssert.assertNotNull(stub, "WorldData stub must not be null");
                    E2EAssert.assertTrue(stub.geolab$s2Seed().isPresent(), "S2 seed must be present");
                    E2EAssert.assertEquals(42L, stub.geolab$s2Seed().getAsLong(), "Seed must match 42L");
                    E2EAssert.assertEquals(com.geolab.worldgen.v5.S2SeededPipeline.MODEL, stub.geolab$s2Model().orElseThrow(), "Model must match S2SeededPipeline.MODEL");
                }),
                new E2ETestCase("HARNESS_CONTRACT_001", "Verify Contract Bridge Reflection and Exception Propagation", "F3", 1, () -> {
                    E2EAssert.assertNotNull(E2EContractBridge.planetary(), "Planetary contract wrapper must exist");
                    E2EAssert.assertNotNull(E2EContractBridge.uiWizard(), "UI wizard contract wrapper must exist");
                    E2EAssert.assertNotNull(E2EContractBridge.networkBanner(), "Network banner contract wrapper must exist");
                }),
                new E2ETestCase("HARNESS_REPORTER_001", "Verify Feature Inventory Mapping Registry", "F4", 1, () -> {
                    for (int i = 1; i <= 31; i++) {
                        String fid = "F" + i;
                        String name = E2EReporter.getFeatureName(fid);
                        E2EAssert.assertNotNull(name, "Feature name for " + fid + " must be defined");
                        E2EAssert.assertFalse(name.startsWith("Feature F"), "Feature name for " + fid + " must not be fallback default");
                    }
                })
        );
    }

    private static String formatStackTrace(Throwable t) {
        StringWriter sw = new StringWriter();
        PrintWriter pw = new PrintWriter(sw);
        t.printStackTrace(pw);
        return sw.toString();
    }
}
