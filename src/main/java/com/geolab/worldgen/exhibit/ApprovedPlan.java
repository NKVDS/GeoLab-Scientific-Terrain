package com.geolab.worldgen.exhibit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Immutable P0b publication artifact; not a terrain realization. */
public final class ApprovedPlan {
    public enum State { APPROVED }

    public record WitnessSummary(String planId, String candidateId, String contextFingerprint,
                                  String witnessId, String summary) {
        public WitnessSummary {
            text(planId, "planId"); text(candidateId, "candidateId");
            text(contextFingerprint, "contextFingerprint"); text(summary, "summary");
        }
    }

    private final String worldRecipeFingerprint, selectionFingerprint, selectionDigest;
    private final String dependencyDigest, contractFingerprint, approvalFingerprint;
    private final Map<String, ExhibitSelection.Candidate> decisions;
    private final Map<String, String> witnessSummaries;
    private final Map<String, WitnessSummary> witnessRecords;
    private final State state = State.APPROVED;

    private ApprovedPlan(String worldRecipeFingerprint, String selectionFingerprint,
                         String selectionDigest, String dependencyDigest, String contractFingerprint,
                         Map<String, ExhibitSelection.Candidate> decisions,
                         Map<String, WitnessSummary> witnessRecords) {
        text(worldRecipeFingerprint, "worldRecipeFingerprint"); text(selectionFingerprint, "selectionFingerprint");
        text(selectionDigest, "selectionDigest"); text(dependencyDigest, "dependencyDigest");
        text(contractFingerprint, "contractFingerprint");
        if (decisions == null || decisions.isEmpty() || witnessRecords == null
                || !decisions.keySet().equals(witnessRecords.keySet()))
            throw new IllegalArgumentException("Approval must cover the complete denominator");
        this.worldRecipeFingerprint = worldRecipeFingerprint;
        this.selectionFingerprint = selectionFingerprint;
        this.selectionDigest = selectionDigest;
        this.dependencyDigest = dependencyDigest;
        this.contractFingerprint = contractFingerprint;
        this.decisions = immutableCandidates(decisions);
        this.witnessRecords = immutableWitnesses(witnessRecords);
        Map<String, String> summaries = new LinkedHashMap<>();
        for (Map.Entry<String, WitnessSummary> entry : this.witnessRecords.entrySet())
            summaries.put(entry.getKey(), entry.getValue().summary());
        this.witnessSummaries = Map.copyOf(summaries);
        this.approvalFingerprint = digest(worldRecipeFingerprint, selectionFingerprint, selectionDigest,
                dependencyDigest, contractFingerprint, this.decisions, this.witnessRecords);
    }

    public static ApprovedPlan approve(WorldRecipe world, ExhibitSelection.Contract contract,
                                       ExhibitSelection.Result result, String dependencyDigest,
                                       Map<String, String> summaries) {
        Map<String, ExhibitSelection.Candidate> selected = requireResult(world, contract, result);
        if (summaries == null || !summaries.keySet().equals(selected.keySet()))
            throw new IllegalArgumentException("Witness summaries must match the complete denominator");
        Map<String, WitnessSummary> records = new LinkedHashMap<>();
        for (Map.Entry<String, ExhibitSelection.Candidate> entry : selected.entrySet()) {
            String summary = summaries.get(entry.getKey());
            if (summary == null || summary.isBlank()) throw new IllegalArgumentException("Missing witness summary");
            var candidate = entry.getValue();
            records.put(entry.getKey(), new WitnessSummary(entry.getKey(), candidate.id(),
                    candidate.outcome().contextFingerprint(), candidate.outcome().witnessId(), summary));
        }
        return approveWithWitnessRecords(world, contract, result, dependencyDigest, records);
    }

    public static ApprovedPlan approveWithWitnessRecords(WorldRecipe world,
                                                         ExhibitSelection.Contract contract,
                                                         ExhibitSelection.Result result,
                                                         String dependencyDigest,
                                                         Map<String, WitnessSummary> records) {
        Map<String, ExhibitSelection.Candidate> selected = requireResult(world, contract, result);
        if (records == null || !records.keySet().equals(selected.keySet()))
            throw new IllegalArgumentException("Witness records must match the complete denominator");
        for (Map.Entry<String, ExhibitSelection.Candidate> entry : selected.entrySet()) {
            WitnessSummary witness = records.get(entry.getKey());
            var candidate = entry.getValue();
            if (witness == null || !witness.planId().equals(entry.getKey())
                    || !witness.candidateId().equals(candidate.id())
                    || !witness.contextFingerprint().equals(candidate.outcome().contextFingerprint())
                    || !Objects.equals(witness.witnessId(), candidate.outcome().witnessId()))
                throw new IllegalArgumentException("Witness identity does not match candidate");
        }
        return new ApprovedPlan(world.fingerprint(), contract.recipe().fingerprint(), result.selectionDigest(),
                dependencyDigest, ApprovedPlanProvider.contractFingerprint(contract), selected, records);
    }

    public State state() { return state; }
    public String worldRecipeFingerprint() { return worldRecipeFingerprint; }
    public String recipeFingerprint() { return selectionFingerprint; }
    public String selectionFingerprint() { return selectionFingerprint; }
    public String selectionDigest() { return selectionDigest; }
    public String dependencyDigest() { return dependencyDigest; }
    public String contractFingerprint() { return contractFingerprint; }
    public String approvalFingerprint() { return approvalFingerprint; }
    public Map<String, ExhibitSelection.Candidate> decisions() { return decisions; }
    public Map<String, ExhibitSelection.Candidate> selected() { return decisions; }
    public Map<String, String> witnessSummaries() { return witnessSummaries; }
    public Map<String, WitnessSummary> witnessRecords() { return witnessRecords; }
    public ExhibitSelection.Candidate decision(String planId) { return candidateFor(planId); }
    public ExhibitSelection.Candidate candidateFor(String planId) {
        text(planId, "planId");
        var candidate = decisions.get(planId);
        if (candidate == null) throw new IllegalStateException("Plan has no approved candidate: " + planId);
        return candidate;
    }

    private static Map<String, ExhibitSelection.Candidate> requireResult(WorldRecipe world,
                                                                           ExhibitSelection.Contract contract,
                                                                           ExhibitSelection.Result result) {
        if (contract == null || result == null || result.status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL)
            throw new IllegalArgumentException("Only a feasible result can be approved");
        if (!ApprovedPlanProvider.matchesWorld(world, contract))
            throw new IllegalArgumentException("Selection contract does not belong to the world recipe");
        ExhibitSelection.Result recomputed = ExhibitSelection.solve(contract);
        if (recomputed.status() != ExhibitSelection.Status.FEASIBLE_FOR_POOL
                || !Objects.equals(recomputed.selectionDigest(), result.selectionDigest())
                || !recomputed.selected().equals(result.selected()))
            throw new IllegalArgumentException("Result is not the deterministic feasible result for this contract");
        Set<String> expected = contract.domains().stream().flatMap(domain -> domain.planIds().stream()).collect(java.util.stream.Collectors.toUnmodifiableSet());
        if (!result.selected().keySet().equals(expected))
            throw new IllegalArgumentException("Approved result does not cover the complete denominator");
        for (Map.Entry<String, ExhibitSelection.Candidate> entry : result.selected().entrySet()) {
            var pool = contract.candidates().get(entry.getKey());
            if (pool == null || !pool.contains(entry.getValue()) || !entry.getValue().planId().equals(entry.getKey())
                    || !entry.getValue().outcome().contextFingerprint().equals(contract.recipe().fingerprint()))
                throw new IllegalArgumentException("Approved candidate is not declared by the contract");
        }
        return result.selected();
    }

    private static Map<String, ExhibitSelection.Candidate> immutableCandidates(Map<String, ExhibitSelection.Candidate> input) {
        List<String> ids = new ArrayList<>(input.keySet()); ids.sort(Comparator.naturalOrder());
        Map<String, ExhibitSelection.Candidate> ordered = new LinkedHashMap<>();
        for (String id : ids) {
            var candidate = input.get(id);
            if (id == null || candidate == null || !id.equals(candidate.planId()))
                throw new IllegalArgumentException("Selection key must be its plan ID");
            ordered.put(id, candidate);
        }
        return Map.copyOf(ordered);
    }

    private static Map<String, WitnessSummary> immutableWitnesses(Map<String, WitnessSummary> input) {
        List<String> ids = new ArrayList<>(input.keySet()); ids.sort(Comparator.naturalOrder());
        Map<String, WitnessSummary> ordered = new LinkedHashMap<>();
        for (String id : ids) {
            var witness = input.get(id);
            if (witness == null || !id.equals(witness.planId())) throw new IllegalArgumentException("Invalid witness key");
            ordered.put(id, witness);
        }
        return Map.copyOf(ordered);
    }

    private static String digest(String world, String selection, String result, String dependency,
                                 String contract, Map<String, ExhibitSelection.Candidate> decisions,
                                 Map<String, WitnessSummary> witnesses) {
        try {
            MessageDigest hash = MessageDigest.getInstance("SHA-256");
            put(hash, "geolab/approved-plan/v1");
            for (String value : List.of(world, selection, result, dependency, contract)) put(hash, value);
            put(hash, Integer.toString(decisions.size()));
            for (String id : decisions.keySet().stream().sorted().toList()) {
                put(hash, id); put(hash, decisions.get(id).id());
                var witness = witnesses.get(id);
                put(hash, witness.contextFingerprint());
                put(hash, witness.witnessId() == null ? "absent" : "present");
                if (witness.witnessId() != null) put(hash, witness.witnessId());
                put(hash, witness.summary());
            }
            return java.util.HexFormat.of().formatHex(hash.digest());
        } catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }
    private static void put(MessageDigest hash, String value) {
        byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
        hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array()); hash.update(bytes);
    }
    private static void text(String value, String name) { if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + name); }
}
