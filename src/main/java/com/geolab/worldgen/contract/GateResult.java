package com.geolab.worldgen.contract;

import java.util.List;
import java.util.Objects;

/** Approval is bound to the exact immutable candidate snapshot. */
public record GateResult(String candidateId, RecipeFingerprint candidateFingerprint,
                         RecipeFingerprint recipeFingerprint, Outcome outcome, List<String> reasons) {
    public enum Outcome { PASS, REJECT, UNKNOWN }

    public GateResult {
        candidateId = ContractValues.text(candidateId, "candidateId");
        Objects.requireNonNull(candidateFingerprint, "candidateFingerprint");
        Objects.requireNonNull(recipeFingerprint, "recipeFingerprint");
        Objects.requireNonNull(outcome, "outcome");
        reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
        reasons.forEach(reason -> ContractValues.text(reason, "reason"));
        if (outcome != Outcome.PASS && reasons.isEmpty()) throw new IllegalArgumentException("Non-pass gate needs a reason");
    }

    public static GateResult forCandidate(Candidate candidate, Outcome outcome, List<String> reasons) {
        Objects.requireNonNull(candidate, "candidate");
        return new GateResult(candidate.id(), candidate.fingerprint(), candidate.recipeFingerprint(), outcome, reasons);
    }

    public boolean passed() { return outcome == Outcome.PASS; }
}
