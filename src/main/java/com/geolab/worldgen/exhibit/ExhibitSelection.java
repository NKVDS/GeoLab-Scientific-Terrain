package com.geolab.worldgen.exhibit;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Finite P0a contract; abstract outcomes are not terrain or block witnesses. */
public final class ExhibitSelection {
    private ExhibitSelection() {}

    public record Recipe(int version, long seed, String moduleDigest, String criteriaDigest,
                         String parentDigest, int minY, int maxYExclusive, int modelMetresPerBlock,
                         int workLimit) {
        public Recipe {
            if (version <= 0 || blank(moduleDigest) || blank(criteriaDigest) || blank(parentDigest)
                    || minY % 16 != 0 || maxYExclusive % 16 != 0 || maxYExclusive <= minY
                    || modelMetresPerBlock <= 0 || workLimit <= 0)
                throw new IllegalArgumentException("Invalid recipe");
        }

        public String fingerprint() {
            return new Digest().add("exhibit-p0a-v1").add(version).add(seed).add(moduleDigest)
                    .add(criteriaDigest).add(parentDigest).add(minY).add(maxYExclusive)
                    .add(modelMetresPerBlock).add(workLimit).finish();
        }
    }

    public record Domain(String id, List<String> planIds) {
        public Domain {
            if (blank(id) || planIds == null || planIds.isEmpty() || planIds.size() % 5 != 0
                    || planIds.stream().anyMatch(ExhibitSelection::blank)
                    || Set.copyOf(planIds).size() != planIds.size())
                throw new IllegalArgumentException("Accounting domain must contain distinct 5k plans");
            planIds = List.copyOf(planIds);
        }
        public int specialQuota() { return planIds.size() * 2 / 5; }
    }

    public enum Unit { SOLID_ROCK_VOLUME, BULK_DEPOSIT_VOLUME, SNOW_WATER_EQUIVALENT, WATER_STORAGE, WATER_FLUX }
    public record Resource(String sourceId, Unit unit) {
        public Resource {
            if (blank(sourceId) || unit == null) throw new IllegalArgumentException("Invalid resource key");
        }
    }

    public record Outcome(String contextFingerprint, boolean special, String primaryFamily,
                          String witnessId, Map<Resource, Long> demand, Set<String> relations) {
        public Outcome {
            if (blank(contextFingerprint) || blank(primaryFamily) || (special && blank(witnessId))
                    || demand == null || relations == null || relations.stream().anyMatch(ExhibitSelection::blank))
                throw new IllegalArgumentException("Incomplete observed outcome");
            for (var entry : demand.entrySet())
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue() < 0)
                    throw new IllegalArgumentException("Invalid typed resource demand");
            demand = Map.copyOf(demand);
            relations = Set.copyOf(relations);
        }
    }

    public record Candidate(String id, String planId, Outcome outcome, Set<String> incompatibleIds) {
        public Candidate {
            if (blank(id) || blank(planId) || outcome == null || incompatibleIds == null
                    || incompatibleIds.stream().anyMatch(ExhibitSelection::blank) || incompatibleIds.contains(id))
                throw new IllegalArgumentException("Invalid candidate");
            incompatibleIds = Set.copyOf(incompatibleIds);
        }
    }

    public record Contract(Recipe recipe, List<Domain> domains, Map<String, List<Candidate>> candidates,
                           Map<Resource, Long> supplies, int minSpecialFamilies) {
        public Contract {
            if (recipe == null || domains == null || domains.isEmpty() || candidates == null || supplies == null
                    || minSpecialFamilies < 0) throw new IllegalArgumentException("Invalid contract");
            domains = List.copyOf(domains);
            Map<String, List<Candidate>> copy = new HashMap<>();
            candidates.forEach((key, value) -> copy.put(key, List.copyOf(value)));
            candidates = Map.copyOf(copy);
            for (var entry : supplies.entrySet())
                if (entry.getKey() == null || entry.getValue() == null || entry.getValue() < 0)
                    throw new IllegalArgumentException("Invalid supply");
            supplies = Map.copyOf(supplies);
        }
    }

    public enum Status { FEASIBLE_FOR_POOL, INFEASIBLE_FOR_POOL, SEARCH_EXHAUSTED_UNKNOWN, MODEL_INVALID }
    public record Result(Status status, Map<String, Candidate> selected, String selectionDigest,
                         int visited, String detail) {
        public Result { selected = Map.copyOf(selected); }
    }

    public static Result solve(Contract contract) {
        List<Domain> domains = contract.domains().stream().sorted(Comparator.comparing(Domain::id)).toList();
        Map<String, Integer> owners = new HashMap<>();
        for (int owner = 0; owner < domains.size(); owner++)
            for (String id : domains.get(owner).planIds())
                if (owners.putIfAbsent(id, owner) != null)
                    return invalid("Plan belongs to multiple accounting domains: " + id);
        if (!owners.keySet().equals(contract.candidates().keySet())) return invalid("Candidate plan set differs from frozen denominator");
        String fingerprint = contract.recipe().fingerprint();
        Set<String> ids = new HashSet<>();
        Map<String, List<Candidate>> sorted = new HashMap<>();
        for (String planId : owners.keySet()) {
            List<Candidate> pool = contract.candidates().get(planId);
            if (pool.isEmpty()) return new Result(Status.INFEASIBLE_FOR_POOL, Map.of(), null, 0, "Empty finite pool: " + planId);
            for (Candidate candidate : pool) {
                if (!planId.equals(candidate.planId()) || !ids.add(candidate.id())
                        || !fingerprint.equals(candidate.outcome().contextFingerprint()))
                    return invalid("Candidate identity or context mismatch: " + candidate.id());
                if (!contract.supplies().keySet().containsAll(candidate.outcome().demand().keySet()))
                    return invalid("Demand lacks declared source: " + candidate.id());
            }
            sorted.put(planId, pool.stream().sorted(Comparator.comparing(Candidate::id)).toList());
        }
        for (List<Candidate> pool : sorted.values())
            for (Candidate candidate : pool)
                if (!ids.containsAll(candidate.incompatibleIds()))
                    return invalid("Unknown conflict reference: " + candidate.id());
        List<String> plans = domains.stream().flatMap(d -> d.planIds().stream().sorted()).toList();
        return new Search(contract, domains, owners, sorted, plans).run(fingerprint);
    }

    private static Result invalid(String detail) { return new Result(Status.MODEL_INVALID, Map.of(), null, 0, detail); }
    private static boolean blank(String text) { return text == null || text.isBlank(); }

    private static final class Search {
        private final Contract contract;
        private final List<Domain> domains;
        private final Map<String, Integer> owners;
        private final Map<String, List<Candidate>> candidates;
        private final List<String> plans;
        private final int[] specialCounts;
        private final int[] remaining;
        private final Map<Resource, Long> used = new HashMap<>();
        private final Map<String, Candidate> selected = new LinkedHashMap<>();
        private final Set<String> witnessIds = new HashSet<>();
        private int visited;
        private boolean exhausted;

        private Search(Contract contract, List<Domain> domains, Map<String, Integer> owners,
                       Map<String, List<Candidate>> candidates, List<String> plans) {
            this.contract = contract;
            this.domains = domains;
            this.owners = owners;
            this.candidates = candidates;
            this.plans = plans;
            specialCounts = new int[domains.size()];
            remaining = domains.stream().mapToInt(d -> d.planIds().size()).toArray();
        }

        private Result run(String fingerprint) {
            if (walk(0)) return new Result(Status.FEASIBLE_FOR_POOL, selected, digest(fingerprint), visited, "Finite observed signatures satisfy the contract");
            return new Result(exhausted ? Status.SEARCH_EXHAUSTED_UNKNOWN : Status.INFEASIBLE_FOR_POOL,
                    Map.of(), null, visited, exhausted ? "Fixed work budget exhausted" : "No valid combination in finite pool; continuous domain not disproved");
        }

        private boolean walk(int index) {
            if (index == plans.size()) {
                for (int i = 0; i < domains.size(); i++) if (specialCounts[i] != domains.get(i).specialQuota()) return false;
                return selected.values().stream().filter(c -> c.outcome().special())
                        .map(c -> c.outcome().primaryFamily()).distinct().count() >= contract.minSpecialFamilies();
            }
            String planId = plans.get(index);
            int owner = owners.get(planId), quota = domains.get(owner).specialQuota();
            for (Candidate candidate : candidates.get(planId)) {
                if (visited >= contract.recipe().workLimit()) { exhausted = true; return false; }
                visited++;
                Outcome outcome = candidate.outcome();
                int count = specialCounts[owner] + (outcome.special() ? 1 : 0);
                if (count > quota || count + remaining[owner] - 1 < quota || conflicts(candidate) || !fits(outcome)) continue;
                selected.put(planId, candidate);
                remaining[owner]--;
                specialCounts[owner] = count;
                if (outcome.special()) witnessIds.add(outcome.witnessId());
                outcome.demand().forEach((key, value) -> used.merge(key, value, Long::sum));
                if (walk(index + 1)) return true;
                outcome.demand().forEach((key, value) -> used.merge(key, -value, Long::sum));
                if (outcome.special()) witnessIds.remove(outcome.witnessId());
                specialCounts[owner] -= outcome.special() ? 1 : 0;
                remaining[owner]++;
                selected.remove(planId);
                if (exhausted) return false;
            }
            return false;
        }

        private boolean conflicts(Candidate candidate) {
            if (candidate.outcome().special() && witnessIds.contains(candidate.outcome().witnessId())) return true;
            for (Candidate prior : selected.values())
                if (candidate.incompatibleIds().contains(prior.id()) || prior.incompatibleIds().contains(candidate.id())) return true;
            return false;
        }

        private boolean fits(Outcome outcome) {
            for (var entry : outcome.demand().entrySet()) {
                long supply = contract.supplies().get(entry.getKey());
                long demand = entry.getValue(), allocated = used.getOrDefault(entry.getKey(), 0L);
                if (demand > supply || allocated > supply - demand) return false;
            }
            return true;
        }

        private String digest(String fingerprint) {
            Digest digest = new Digest().add(fingerprint);
            for (String id : plans) {
                Candidate candidate = selected.get(id);
                Outcome outcome = candidate.outcome();
                digest.add(id).add(candidate.id()).add(outcome.contextFingerprint())
                        .add(outcome.special() ? 1 : 0).add(outcome.primaryFamily())
                        .add(outcome.witnessId() == null ? "" : outcome.witnessId());
                digest.add(outcome.demand().size());
                outcome.demand().entrySet().stream().sorted(Comparator.comparing(e -> e.getKey().sourceId() + ":" + e.getKey().unit()))
                        .forEach(e -> digest.add(e.getKey().sourceId()).add(e.getKey().unit().name()).add(e.getValue()));
                digest.add(outcome.relations().size());
                outcome.relations().stream().sorted().forEach(digest::add);
                digest.add(candidate.incompatibleIds().size());
                candidate.incompatibleIds().stream().sorted().forEach(digest::add);
            }
            return digest.finish();
        }
    }

    private static final class Digest {
        private final MessageDigest hash;
        private Digest() {
            try { hash = MessageDigest.getInstance("SHA-256"); }
            catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
        }
        private Digest add(String value) {
            byte[] bytes = value.getBytes(StandardCharsets.UTF_8);
            hash.update(ByteBuffer.allocate(4).putInt(bytes.length).array());
            hash.update(bytes);
            return this;
        }
        private Digest add(long value) { return add(Long.toString(value)); }
        private String finish() { return java.util.HexFormat.of().formatHex(hash.digest()); }
    }
}
