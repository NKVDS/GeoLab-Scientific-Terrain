package com.geolab.worldgen.v6.spi;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Orthogonal rule registry for PreChecker (PC) and MainChecker (MC).
 *
 * <p>Separates universal physical invariants (potential conservation, port compatibility,
 * provenance conservation, carrier height bounds) from module-contributed invariants so
 * adding new landform modules requires zero edits to existing checker logic.</p>
 */
public final class CheckerRuleRegistry {

    public enum AdjustmentDirective {
        NONE,
        CLAMP_ENVELOPE_AND_RECHECK,
        RELAX_RELIEF_AMPLITUDE,
        FORCE_THERMAL_ABLATION_REGIME,
        REPLACE_WITH_COMPATIBLE_TRANSITION,
        FATAL_UNRECOVERABLE
    }

    public record Violation(
            String ruleCode,
            String targetId,
            int worldX,
            int worldZ,
            String detail,
            AdjustmentDirective directive
    ) {
        public Violation {
            Objects.requireNonNull(ruleCode, "ruleCode");
            Objects.requireNonNull(targetId, "targetId");
            Objects.requireNonNull(detail, "detail");
            Objects.requireNonNull(directive, "directive");
        }
    }

    public record AuditReport(
            String stage,
            int attempt,
            boolean passed,
            List<Violation> violations
    ) {
        public AuditReport {
            violations = List.copyOf(violations);
        }

        public static AuditReport pass(String stage, int attempt) {
            return new AuditReport(stage, attempt, true, List.of());
        }

        public static AuditReport fail(String stage, int attempt, List<Violation> violations) {
            return new AuditReport(stage, attempt, false, violations);
        }
    }

    @FunctionalInterface
    public interface PreCheckRule<T> {
        void audit(T preBatchCandidate, List<Violation> sink);
    }

    @FunctionalInterface
    public interface MainCheckRule<D> {
        void audit(D mainBatchCandidate, List<Violation> sink);
    }

    private CheckerRuleRegistry() {}

    public static <T> AuditReport runPreChecks(int attempt, T candidate, List<PreCheckRule<T>> rules) {
        List<Violation> violations = new ArrayList<>();
        for (PreCheckRule<T> rule : rules) {
            rule.audit(candidate, violations);
        }
        return violations.isEmpty()
                ? AuditReport.pass("PRE_CHECKER", attempt)
                : AuditReport.fail("PRE_CHECKER", attempt, Collections.unmodifiableList(violations));
    }

    public static <D> AuditReport runMainChecks(int attempt, D candidate, List<MainCheckRule<D>> rules) {
        List<Violation> violations = new ArrayList<>();
        for (MainCheckRule<D> rule : rules) {
            rule.audit(candidate, violations);
        }
        return violations.isEmpty()
                ? AuditReport.pass("MAIN_CHECKER", attempt)
                : AuditReport.fail("MAIN_CHECKER", attempt, Collections.unmodifiableList(violations));
    }
}
