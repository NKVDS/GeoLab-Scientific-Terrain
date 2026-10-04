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

    public enum Mode { EXHIBIT_40_PERCENT, PRODUCTION_NATURAL }
    /** Changes natural ordering, optimization and recipe identity without changing legacy exhibit bytes. */
    public static final String NATURAL_SELECTION_VERSION = "natural-complete-plan-soft-target/v1";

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

    public record Domain(String id, List<String> planIds, Mode mode) {
        public Domain(String id, List<String> planIds) { this(id, planIds, Mode.EXHIBIT_40_PERCENT); }
        public Domain {
            if (blank(id) || planIds == null || planIds.isEmpty() || mode == null
                    || (mode == Mode.EXHIBIT_40_PERCENT && planIds.size() % 5 != 0)
                    || planIds.stream().anyMatch(ExhibitSelection::blank)
                    || Set.copyOf(planIds).size() != planIds.size())
                throw new IllegalArgumentException("Accounting domain requires distinct plans; exhibits require 5k");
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
                           Map<Resource, Long> supplies, int minSpecialFamilies, Mode mode) {
        public Contract(Recipe recipe, List<Domain> domains, Map<String, List<Candidate>> candidates,
                        Map<Resource, Long> supplies, int minSpecialFamilies) {
            this(recipe, domains, candidates, supplies, minSpecialFamilies, Mode.EXHIBIT_40_PERCENT);
        }
        public Contract {
            if (recipe == null || domains == null || domains.isEmpty() || candidates == null || supplies == null
                    || minSpecialFamilies < 0 || mode == null) throw new IllegalArgumentException("Invalid contract");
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
    public enum TargetStatus { NOT_APPLICABLE, TARGET_REACHED, CLOSEST_FOR_POOL, SEARCH_EXHAUSTED_UNKNOWN }
    public record Result(Status status, Map<String, Candidate> selected, String selectionDigest,
                         int visited, String detail, TargetStatus targetStatus) {
        public Result(Status status, Map<String, Candidate> selected, String selectionDigest, int visited, String detail) {
            this(status, selected, selectionDigest, visited, detail, TargetStatus.NOT_APPLICABLE);
        }
        public Result { selected = Map.copyOf(selected); }
        public int specialCount() { return (int) selected.values().stream().filter(c -> c.outcome().special()).count(); }
        public int normalCount() { return selected.size() - specialCount(); }
        /** Exact signed deviation: (special/complete - 2/5) = numerator/(5*complete). */
        public long targetDeviationNumerator() { return 5L * specialCount() - 2L * selected.size(); }
        public double specialFraction() { return selected.isEmpty() ? Double.NaN : (double) specialCount() / selected.size(); }
    }

    public static Result solve(Contract contract) {
        List<Domain> domains = contract.domains().stream().sorted(Comparator.comparing(Domain::id)).toList();
        if (contract.mode() == Mode.EXHIBIT_40_PERCENT && domains.stream().anyMatch(d -> d.planIds().size() % 5 != 0))
            return invalid("Exhibit accounting domains require 5k plans");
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
        if (contract.mode() == Mode.PRODUCTION_NATURAL) {
            Map<String, String> ranks = new HashMap<>();
            for (String id : plans) ranks.put(id, new Digest().add(NATURAL_SELECTION_VERSION).add(fingerprint).add(id).finish());
            plans = plans.stream().sorted(Comparator.comparing((String id) -> ranks.get(id))
                    .thenComparing(Comparator.naturalOrder())).toList();
        }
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
        private Map<String, Candidate> best;
        private long bestDeviation = Long.MAX_VALUE;
        private final int[] suffixMinSpecial, suffixMaxSpecial;
        private final Map<String, String> naturalCandidateRanks = new HashMap<>();

        private Search(Contract contract, List<Domain> domains, Map<String, Integer> owners,
                       Map<String, List<Candidate>> candidates, List<String> plans) {
            this.contract = contract;
            this.domains = domains;
            this.owners = owners;
            this.candidates = candidates;
            this.plans = plans;
            specialCounts = new int[domains.size()];
            remaining = domains.stream().mapToInt(d -> d.planIds().size()).toArray();
            suffixMinSpecial = new int[plans.size() + 1];
            suffixMaxSpecial = new int[plans.size() + 1];
            for (int i = plans.size() - 1; i >= 0; i--) {
                List<Candidate> pool = candidates.get(plans.get(i));
                suffixMinSpecial[i] = suffixMinSpecial[i + 1] + (pool.stream().allMatch(c -> c.outcome().special()) ? 1 : 0);
                suffixMaxSpecial[i] = suffixMaxSpecial[i + 1] + (pool.stream().anyMatch(c -> c.outcome().special()) ? 1 : 0);
                if (contract.mode() == Mode.PRODUCTION_NATURAL)
                    for (Candidate candidate : pool) naturalCandidateRanks.put(candidate.id(), new Digest()
                            .add(NATURAL_SELECTION_VERSION).add(contract.recipe().fingerprint()).add(candidate.id()).finish());
            }
        }

        private Result run(String fingerprint) {
            if (contract.mode() == Mode.PRODUCTION_NATURAL) return runNatural(fingerprint);
            if (walk(0)) return new Result(Status.FEASIBLE_FOR_POOL, selected, digest(fingerprint), visited, "Finite observed signatures satisfy the contract");
            return new Result(exhausted ? Status.SEARCH_EXHAUSTED_UNKNOWN : Status.INFEASIBLE_FOR_POOL,
                    Map.of(), null, visited, exhausted ? "Fixed work budget exhausted" : "No valid combination in finite pool; continuous domain not disproved");
        }

        private Result runNatural(String fingerprint) {
            walkNatural(0, 0);
            if (best == null)
                return new Result(exhausted ? Status.SEARCH_EXHAUSTED_UNKNOWN : Status.INFEASIBLE_FOR_POOL,
                        Map.of(), null, visited, exhausted ? "Fixed work budget exhausted before a complete feasible plan"
                        : "No valid combination in finite pool; continuous domain not disproved",
                        exhausted ? TargetStatus.SEARCH_EXHAUSTED_UNKNOWN : TargetStatus.NOT_APPLICABLE);
            selected.clear(); selected.putAll(best);
            long specials = selected.values().stream().filter(c -> c.outcome().special()).count();
            TargetStatus target = exhausted ? TargetStatus.SEARCH_EXHAUSTED_UNKNOWN
                    : bestDeviation == minimumDeviation(0, plans.size()) ? TargetStatus.TARGET_REACHED
                    : TargetStatus.CLOSEST_FOR_POOL;
            String detail = "Complete observed candidate plans: normal=" + (plans.size() - specials) + ", special=" + specials
                    + ", total=" + plans.size() + "; target special=2/5; signed deviation numerator="
                    + (5 * specials - 2L * plans.size()) + " over " + (5L * plans.size())
                    + "; " + (exhausted ? "fixed work budget exhausted; closer feasible combinations remain unknown"
                    : "closest achievable count for the finite pool");
            return new Result(Status.FEASIBLE_FOR_POOL, selected, digest(fingerprint), visited, detail, target);
        }

        /** Optimize only observed candidate signatures; feasibility, history and resources stay hard constraints. */
        private boolean walkNatural(int index, int specials) {
            if (minimumDeviation(specials + suffixMinSpecial[index], specials + suffixMaxSpecial[index]) >= bestDeviation)
                return false;
            if (index == plans.size()) {
                if (selected.values().stream().filter(c -> c.outcome().special())
                        .map(c -> c.outcome().primaryFamily()).distinct().count() < contract.minSpecialFamilies()) return false;
                bestDeviation = Math.abs(5L * specials - 2L * plans.size());
                best = Map.copyOf(selected);
                return bestDeviation == minimumDeviation(0, plans.size());
            }
            String planId = plans.get(index);
            List<Candidate> ordered = candidates.get(planId).stream().sorted(Comparator
                    .comparingLong((Candidate c) -> minimumDeviation(specials + (c.outcome().special() ? 1 : 0)
                                    + suffixMinSpecial[index + 1], specials + (c.outcome().special() ? 1 : 0)
                                    + suffixMaxSpecial[index + 1]))
                    .thenComparing(c -> naturalCandidateRanks.get(c.id()))
                    .thenComparing(Candidate::id)).toList();
            for (Candidate candidate : ordered) {
                if (visited >= contract.recipe().workLimit()) { exhausted = true; return false; }
                visited++;
                Outcome outcome = candidate.outcome();
                if (conflicts(candidate) || !fits(outcome)) continue;
                selected.put(planId, candidate);
                if (outcome.special()) witnessIds.add(outcome.witnessId());
                outcome.demand().forEach((key, value) -> used.merge(key, value, Long::sum));
                boolean optimum = walkNatural(index + 1, specials + (outcome.special() ? 1 : 0));
                outcome.demand().forEach((key, value) -> used.merge(key, -value, Long::sum));
                if (outcome.special()) witnessIds.remove(outcome.witnessId());
                selected.remove(planId);
                if (optimum || exhausted) return optimum;
            }
            return false;
        }

        private long minimumDeviation(int min, int max) {
            int floor = (int) (2L * plans.size() / 5);
            int low = Math.max(min, Math.min(max, floor));
            int high = Math.max(min, Math.min(max, floor + 1));
            return Math.min(Math.abs(5L * low - 2L * plans.size()), Math.abs(5L * high - 2L * plans.size()));
        }

        private boolean walk(int index) {
            if (index == plans.size()) {
                if (contract.mode() == Mode.EXHIBIT_40_PERCENT)
                    for (int i = 0; i < domains.size(); i++)
                        if (specialCounts[i] != domains.get(i).specialQuota()) return false;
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
                if ((contract.mode() == Mode.EXHIBIT_40_PERCENT
                        && (count > quota || count + remaining[owner] - 1 < quota))
                        || conflicts(candidate) || !fits(outcome)) continue;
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
            Digest digest = new Digest().add(fingerprint).add(contract.mode().name());
            if (contract.mode() == Mode.PRODUCTION_NATURAL) digest.add(NATURAL_SELECTION_VERSION);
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
