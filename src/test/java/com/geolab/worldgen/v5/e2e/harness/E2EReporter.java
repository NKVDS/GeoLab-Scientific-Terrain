package com.geolab.worldgen.v5.e2e.harness;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Formats console diagnostics and generates persistent Markdown reports for E2E suites.
 */
public final class E2EReporter {
    public static final String DEFAULT_REPORT_PATH =
            ".agents/teamwork/orch_e2e_testing/reports/E2E_TEST_REPORT.md";

    private static final String ANSI_RESET = "\u001B[0m";
    private static final String ANSI_RED = "\u001B[31m";
    private static final String ANSI_GREEN = "\u001B[32m";
    private static final String ANSI_YELLOW = "\u001B[33m";
    private static final String ANSI_BLUE = "\u001B[34m";
    private static final String ANSI_CYAN = "\u001B[36m";
    private static final String ANSI_BOLD = "\u001B[1m";

    private static final Map<String, String> FEATURE_NAMES = new LinkedHashMap<>();

    static {
        FEATURE_NAMES.put("F1", "Pole Distance Metric Lock (90,000m)");
        FEATURE_NAMES.put("F2", "Equator Coordinate Locking (Zeq)");
        FEATURE_NAMES.put("F3", "Base Latitude Analytic Mapping");
        FEATURE_NAMES.put("F4", "Rossby Wave Meander Perturbation");
        FEATURE_NAMES.put("F5", "Effective Latitude Formulation");
        FEATURE_NAMES.put("F6", "Tri-Cell Atmospheric Wind Field");
        FEATURE_NAMES.put("F7", "Thermal & Moisture Background Fields");
        FEATURE_NAMES.put("F8", "Tropospheric Lapse Rate Projection");
        FEATURE_NAMES.put("F9", "Removal of Tanh Compression");
        FEATURE_NAMES.put("F10", "Section 4 Elevation Mapping Matrix");
        FEATURE_NAMES.put("F11", "Rock Mass Weakness Decoupling");
        FEATURE_NAMES.put("F12", "Weathering & C1 Bounds Upgrade");
        FEATURE_NAMES.put("F13", "Snow History Climate Wiring");
        FEATURE_NAMES.put("F14", "Region Skeleton Height Alignment");
        FEATURE_NAMES.put("F15", "Material-Aware Runoff Incision");
        FEATURE_NAMES.put("F16", "PHI = 35° Rock Avalanche Trigger");
        FEATURE_NAMES.put("F17", "4-Page Wizard Structure");
        FEATURE_NAMES.put("F18", "Preset Editor Event Binding");
        FEATURE_NAMES.put("F19", "C1 Scientific Consistency Pruning");
        FEATURE_NAMES.put("F20", "Opening Choreography Animation (1.35s)");
        FEATURE_NAMES.put("F21", "4-Act Camera Morph Animation (0.42s)");
        FEATURE_NAMES.put("F22", "Damped Physics Hover Ghost Preview (0.28s)");
        FEATURE_NAMES.put("F23", "Dual-Layer Text Copy System");
        FEATURE_NAMES.put("F24", "Decision State Persistence in NBT");
        FEATURE_NAMES.put("F25", "UI-to-Pipeline Parameter Wiring");
        FEATURE_NAMES.put("F26", "C1 Enforcement Gate on World Creation");
        FEATURE_NAMES.put("F27", "Server Login Positioning Broadcast");
        FEATURE_NAMES.put("F28", "40-Second Frosted Glass HUD Banner");
        FEATURE_NAMES.put("F29", "Coordinate & Elevation Display Rules");
        FEATURE_NAMES.put("F30", "Review Command & Keybind");
        FEATURE_NAMES.put("F31", "Future Earth Extensibility Provider");
    }

    private E2EReporter() {
    }

    public static String getFeatureName(String featureId) {
        return FEATURE_NAMES.getOrDefault(featureId, "Feature " + featureId);
    }

    /**
     * Print summary console report with colors and ASCII borders.
     */
    public static void printConsoleReport(List<TestResult> results, long totalDurationNanos) {
        int total = results.size();
        long passed = results.stream().filter(TestResult::isSuccess).count();
        long failed = results.stream().filter(TestResult::isFailure).count();
        long pending = results.stream().filter(TestResult::isPending).count();
        long skipped = results.stream().filter(TestResult::isSkipped).count();
        double passRate = total > 0 ? (passed * 100.0) / total : 0.0;
        double durationMs = totalDurationNanos / 1_000_000.0;

        StringBuilder sb = new StringBuilder();
        sb.append("\n");
        sb.append(ANSI_CYAN).append("╔════════════════════════════════════════════════════════════════════════════════════════════╗\n");
        sb.append("║                   GEOLAB V5 BATCH 3 E2E TEST SUITE EXECUTION REPORT                        ║\n");
        sb.append("╚════════════════════════════════════════════════════════════════════════════════════════════╝\n").append(ANSI_RESET);

        sb.append(String.format("  Total: %d | %sPassed: %d%s | %sFailed: %d%s | %sPending: %d%s | %sSkipped: %d%s | Rate: %.1f%% | Duration: %.2f ms\n\n",
                total,
                ANSI_GREEN, passed, ANSI_RESET,
                (failed > 0 ? ANSI_RED : ANSI_RESET), failed, ANSI_RESET,
                (pending > 0 ? ANSI_YELLOW : ANSI_RESET), pending, ANSI_RESET,
                ANSI_RESET, skipped, ANSI_RESET,
                passRate, durationMs));

        // Tier Breakdown Table
        sb.append(ANSI_BOLD).append("--- TIER BREAKDOWN ---\n").append(ANSI_RESET);
        sb.append("+--------+--------+--------+--------+---------+---------+------------+-------------+\n");
        sb.append("| Tier   | Total  | Passed | Failed | Pending | Skipped | Pass Rate  | Time (ms)   |\n");
        sb.append("+--------+--------+--------+--------+---------+---------+------------+-------------+\n");

        for (int tier = 1; tier <= 4; tier++) {
            final int t = tier;
            List<TestResult> tierResults = results.stream().filter(r -> r.tier() == t).toList();
            if (tierResults.isEmpty()) continue;
            long tPass = tierResults.stream().filter(TestResult::isSuccess).count();
            long tFail = tierResults.stream().filter(TestResult::isFailure).count();
            long tPend = tierResults.stream().filter(TestResult::isPending).count();
            long tSkip = tierResults.stream().filter(TestResult::isSkipped).count();
            double tRate = (tPass * 100.0) / tierResults.size();
            double tTime = tierResults.stream().mapToLong(TestResult::durationNanos).sum() / 1_000_000.0;

            String tierLabel = switch (tier) {
                case 1 -> "Tier 1 ";
                case 2 -> "Tier 2 ";
                case 3 -> "Tier 3 ";
                case 4 -> "Tier 4 ";
                default -> "Tier " + tier;
            };

            sb.append(String.format("| %-6s | %-6d | %-6d | %-6d | %-7d | %-7d | %9.1f%% | %11.2f |\n",
                    tierLabel, tierResults.size(), tPass, tFail, tPend, tSkip, tRate, tTime));
        }
        sb.append("+--------+--------+--------+--------+---------+---------+------------+-------------+\n\n");

        // Failure Details if any
        if (failed > 0) {
            sb.append(ANSI_RED).append("--- FAILURES (").append(failed).append(") ---\n").append(ANSI_RESET);
            results.stream().filter(TestResult::isFailure).forEach(r -> {
                sb.append(String.format("  [%s] Tier %d | %s (%s): %s\n",
                        r.id(), r.tier(), r.name(), r.featureId(), r.failureDetails()));
            });
            sb.append("\n");
        }

        // Pending Implementation Details if any
        if (pending > 0) {
            sb.append(ANSI_YELLOW).append("--- PENDING IMPLEMENTATION (").append(pending).append(") ---\n").append(ANSI_RESET);
            results.stream().filter(TestResult::isPending).limit(10).forEach(r -> {
                sb.append(String.format("  [%s] Tier %d | %s (%s): %s\n",
                        r.id(), r.tier(), r.name(), r.featureId(),
                        r.failureDetails() != null ? r.failureDetails() : "Awaiting implementation component"));
            });
            if (pending > 10) {
                sb.append(String.format("  ... and %d more pending tests\n", pending - 10));
            }
            sb.append("\n");
        }

        System.out.println(sb);
    }

    /**
     * Generate markdown report to target file path.
     */
    public static void writeMarkdownReport(List<TestResult> results, long totalDurationNanos, String outputPathStr) throws IOException {
        Path outputPath = Paths.get(outputPathStr);
        if (outputPath.getParent() != null) {
            Files.createDirectories(outputPath.getParent());
        }

        int total = results.size();
        long passed = results.stream().filter(TestResult::isSuccess).count();
        long failed = results.stream().filter(TestResult::isFailure).count();
        long pending = results.stream().filter(TestResult::isPending).count();
        long skipped = results.stream().filter(TestResult::isSkipped).count();
        double passRate = total > 0 ? (passed * 100.0) / total : 0.0;
        double durationMs = totalDurationNanos / 1_000_000.0;

        String timestamp = DateTimeFormatter.ISO_INSTANT.format(Instant.now().atOffset(ZoneOffset.UTC));

        StringBuilder sb = new StringBuilder();
        sb.append("# E2E Test Suite Execution Report\n\n");
        sb.append("- **Generated**: `").append(timestamp).append("`\n");
        sb.append("- **Framework**: Geolab V5 Batch 3 Headless E2E Harness\n");
        sb.append("- **Target Requirements**: R1-R4 (`ORIGINAL_REQUEST.md`)\n");
        sb.append("- **Assertions Evaluated**: `").append(E2EAssert.getAssertionCount()).append("`\n\n");

        sb.append("## Executive Summary\n\n");
        sb.append("| Metric | Count | Percentage |\n");
        sb.append("|---|:---:|:---:|\n");
        sb.append(String.format("| **Total Executed Tests** | `%d` | 100.0%% |\n", total));
        sb.append(String.format("| **Passed** | `%d` | %.1f%% |\n", passed, passRate));
        sb.append(String.format("| **Failed** | `%d` | %.1f%% |\n", failed, total > 0 ? (failed * 100.0) / total : 0.0));
        sb.append(String.format("| **Pending Implementation** | `%d` | %.1f%% |\n", pending, total > 0 ? (pending * 100.0) / total : 0.0));
        sb.append(String.format("| **Skipped** | `%d` | %.1f%% |\n", skipped, total > 0 ? (skipped * 100.0) / total : 0.0));
        sb.append(String.format("| **Total Wall Clock Time** | `%.2f ms` | - |\n\n", durationMs));

        sb.append("## Tier Breakdown\n\n");
        sb.append("| Tier | Name | Total | Passed | Failed | Pending | Skipped | Pass Rate | Duration |\n");
        sb.append("|---|---|:---:|:---:|:---:|:---:|:---:|:---:|:---:|\n");

        for (int tier = 1; tier <= 4; tier++) {
            final int t = tier;
            List<TestResult> tierResults = results.stream().filter(r -> r.tier() == t).toList();
            if (tierResults.isEmpty()) continue;
            long tPass = tierResults.stream().filter(TestResult::isSuccess).count();
            long tFail = tierResults.stream().filter(TestResult::isFailure).count();
            long tPend = tierResults.stream().filter(TestResult::isPending).count();
            long tSkip = tierResults.stream().filter(TestResult::isSkipped).count();
            double tRate = (tPass * 100.0) / tierResults.size();
            double tTime = tierResults.stream().mapToLong(TestResult::durationNanos).sum() / 1_000_000.0;

            String tierName = switch (tier) {
                case 1 -> "Feature Isolation";
                case 2 -> "Boundary & Corner Cases";
                case 3 -> "Pairwise Combinatorial";
                case 4 -> "Real-World Scenarios";
                default -> "Tier " + tier;
            };

            sb.append(String.format("| Tier %d | %s | %d | %d | %d | %d | %d | %.1f%% | %.2f ms |\n",
                    tier, tierName, tierResults.size(), tPass, tFail, tPend, tSkip, tRate, tTime));
        }
        sb.append("\n");

        // Feature Breakdown
        sb.append("## Feature Breakdown (F1–F31)\n\n");
        sb.append("| Feature | Name | Total | Passed | Failed | Pending | Skipped |\n");
        sb.append("|---|---|:---:|:---:|:---:|:---:|:---:|\n");

        Map<String, List<TestResult>> byFeature = results.stream()
                .collect(Collectors.groupingBy(TestResult::featureId, LinkedHashMap::new, Collectors.toList()));

        // Ensure all registered features appear in order
        Set<String> allFeatureKeys = new LinkedHashSet<>(FEATURE_NAMES.keySet());
        allFeatureKeys.addAll(byFeature.keySet());

        for (String fid : allFeatureKeys) {
            List<TestResult> fResults = byFeature.getOrDefault(fid, Collections.emptyList());
            long fPass = fResults.stream().filter(TestResult::isSuccess).count();
            long fFail = fResults.stream().filter(TestResult::isFailure).count();
            long fPend = fResults.stream().filter(TestResult::isPending).count();
            long fSkip = fResults.stream().filter(TestResult::isSkipped).count();

            sb.append(String.format("| `%s` | %s | %d | %d | %d | %d | %d |\n",
                    fid, getFeatureName(fid), fResults.size(), fPass, fFail, fPend, fSkip));
        }
        sb.append("\n");

        // Failures
        if (failed > 0) {
            sb.append("## Failed Tests Detail\n\n");
            for (TestResult r : results.stream().filter(TestResult::isFailure).toList()) {
                sb.append("### `").append(r.id()).append("` — ").append(r.name()).append("\n\n");
                sb.append("- **Feature**: `").append(r.featureId()).append("` (").append(getFeatureName(r.featureId())).append(")\n");
                sb.append("- **Tier**: Tier ").append(r.tier()).append("\n");
                sb.append("- **Duration**: `").append(String.format("%.3f ms", r.durationMillis())).append("`\n");
                sb.append("- **Failure Diagnostics**:\n```text\n").append(r.failureDetails()).append("\n```\n\n");
            }
        }

        // Pending
        if (pending > 0) {
            sb.append("## Pending Implementation Detail\n\n");
            for (TestResult r : results.stream().filter(TestResult::isPending).toList()) {
                sb.append("- `").append(r.id()).append("` (Tier ").append(r.tier()).append(", ").append(r.featureId())
                        .append("): ").append(r.name()).append(" — *")
                        .append(r.failureDetails() != null ? r.failureDetails() : "Awaiting implementation component")
                        .append("*\n");
            }
            sb.append("\n");
        }

        Files.writeString(outputPath, sb.toString(), StandardCharsets.UTF_8);
    }
}
