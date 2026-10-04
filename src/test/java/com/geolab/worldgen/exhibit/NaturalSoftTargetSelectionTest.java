package com.geolab.worldgen.exhibit;

import java.util.*;
import com.geolab.worldgen.exhibit.ExhibitSelection.*;

/** Complete observed histories are the denominator; no block-area or probability-draw quota. */
public final class NaturalSoftTargetSelectionTest {
    private static int assertions;
    private static final Resource ROCK = new Resource("measured/source", Unit.SOLID_ROCK_VOLUME);
    public static void main(String[] args) {
        legacyBytes();
        nearestIntegerAndGlobalDenominator();
        truthfulFallbacksAndHardConstraints();
        finitePoolOracle();
        workExhaustionHasASeparateMeaning();
        permutationAndApprovalReplay();
        System.out.println("NATURAL_SOFT_TARGET_TEST_OK assertions=" + assertions);
    }
    private static Recipe recipe(int work) { return new Recipe(1, 42L, "modules", "criteria", "parent", -2048, 6144, 1, work); }
    private static Candidate candidate(Recipe r, String id, boolean special, long demand, String witness) {
        return new Candidate(id + (special ? "/special" : "/normal"), id,
                new Outcome(r.fingerprint(), special, "ridge", witness,
                        demand == 0 ? Map.of() : Map.of(ROCK, demand),
                        Set.of(special ? "history/special" : "history/normal")), Set.of());
    }
    private static Map<String, List<Candidate>> pools(Recipe r, int size) {
        Map<String, List<Candidate>> pools = new HashMap<>();
        for (int i = 0; i < size; i++) {
            String id = "p" + i;
            pools.put(id, List.of(candidate(r, id, false, 0, null), candidate(r, id, true, 0, "focus/" + id)));
        }
        return pools;
    }
    private static void legacyBytes() {
        Recipe r = recipe(10000);
        Result result = ExhibitSelection.solve(new Contract(r,
                List.of(new Domain("A", List.of("p0", "p1", "p2", "p3", "p4"))), pools(r, 5), Map.of(), 0));
        WorldRecipe world = new WorldRecipe(1, 9812345L, "p0a/1", "modules-sha256", "criteria/1",
                "partition-and-order/1", "parent-sha256", -2048, 6144, 1, 125000, 10000,
                List.of(new WorldRecipe.DomainSpec("A", 5)));
        check(result.selectionDigest().equals("3767109251ebb4bca36a0859ae622dd746e6640c91f0c6c854931af99149c9b2"),
                "legacy strict selection bytes remain those of the pre-change compiled implementation");
        check(world.fingerprint().equals("d815a76551392f4bff31979498ce7c0b040037122cb015fb3e127a8c3d422449"),
                "legacy recipe fingerprint remains unchanged");
    }
    private static Domain domain(String name, Collection<String> ids) {
        return new Domain(name, new ArrayList<>(ids), Mode.PRODUCTION_NATURAL);
    }
    private static Contract natural(Recipe r, Map<String, List<Candidate>> pools, long supply, int minFamilies) {
        return new Contract(r, List.of(domain("A", pools.keySet())), pools, Map.of(ROCK, supply), minFamilies,
                Mode.PRODUCTION_NATURAL);
    }
    private static void nearestIntegerAndGlobalDenominator() {
        for (int n : new int[]{1, 2, 3, 4, 6, 7, 11, 40}) {
            Recipe r = recipe(10000);
            var declared = pools(r, n);
            Result result = ExhibitSelection.solve(natural(r, declared, 0, 0));
            check(result.status() == Status.FEASIBLE_FOR_POOL && result.selected().size() == n, "complete non-5 denominator " + n);
            check(result.specialCount() == Math.round(2.0 * n / 5), "nearest feasible integer count " + n);
            check(result.normalCount() + result.specialCount() == n && result.targetStatus() == TargetStatus.TARGET_REACHED,
                    "nearest integer is optimal without claiming a fractional plan");
            check(result.targetDeviationNumerator() == 5L * result.specialCount() - 2L * n,
                    "actual signed deviation is reported exactly");
            check(result.selected().entrySet().stream().allMatch(e -> declared.get(e.getKey()).contains(e.getValue())),
                    "selected roles and histories are declared observed candidates");
        }
        Recipe r = recipe(1000);
        var declared = pools(r, 5);
        Contract c = new Contract(r, List.of(domain("A", List.of("p0", "p1")), domain("B", List.of("p2", "p3", "p4"))),
                declared, Map.of(), 0, Mode.PRODUCTION_NATURAL);
        check(ExhibitSelection.solve(c).specialCount() == 2, "target is over complete plans globally, not local rounded quotas");
        check(ExhibitSelection.solve(new Contract(r, c.domains(), declared, Map.of(), 0)).status() == Status.MODEL_INVALID,
                "natural odd domains cannot weaken the strict exhibit contract");
    }
    private static void truthfulFallbacksAndHardConstraints() {
        Recipe r = recipe(100000);
        var onlyOrdinary = pools(r, 7);
        onlyOrdinary.replaceAll((id, pool) -> List.of(pool.get(0)));
        var result = ExhibitSelection.solve(natural(r, onlyOrdinary, 0, 0));
        check(result.status() == Status.FEASIBLE_FOR_POOL && result.specialCount() == 0
                && result.targetStatus() == TargetStatus.CLOSEST_FOR_POOL, "no special history: accept ordinary and report proven deviation");
        check(result.detail().contains("normal=7, special=0, total=7"), "fallback counts remain visible");
        check(ExhibitSelection.solve(natural(r, onlyOrdinary, 0, 1)).status() == Status.INFEASIBLE_FOR_POOL,
                "a hard minimum-family requirement is never silently relaxed");
        var costly = pools(r, 7);
        costly.replaceAll((id, pool) -> List.of(pool.get(0), candidate(r, id, true, 1, "focus/" + id)));
        result = ExhibitSelection.solve(natural(r, costly, 1, 0));
        check(result.specialCount() == 1 && result.targetStatus() == TargetStatus.CLOSEST_FOR_POOL,
                "scarce measured stock limits specials instead of fabricating sediment");
        check(result.selected().values().stream().mapToLong(c -> c.outcome().demand().getOrDefault(ROCK, 0L)).sum() <= 1,
                "shared resource ledger is not overspent");
        var sharedFocus = pools(r, 5);
        sharedFocus.replaceAll((id, pool) -> List.of(pool.get(0), candidate(r, id, true, 0, "one/history/focus")));
        result = ExhibitSelection.solve(natural(r, sharedFocus, 0, 0));
        check(result.specialCount() == 1, "one physical special witness cannot masquerade as several histories");
        var allSpecial = pools(r, 4);
        allSpecial.replaceAll((id, pool) -> List.of(pool.get(1)));
        result = ExhibitSelection.solve(natural(r, allSpecial, 0, 0));
        check(result.specialCount() == 4 && result.targetStatus() == TargetStatus.CLOSEST_FOR_POOL,
                "valid special-only histories are not relabeled ordinary to meet a target");
        var conflict = pools(r, 5);
        conflict.replaceAll((id, pool) -> {
            Set<String> rivals = new HashSet<>();
            for (int i = 0; i < 5; i++) if (!("p" + i).equals(id)) rivals.add("p" + i + "/special");
            Candidate special = pool.get(1);
            return List.of(pool.get(0), new Candidate(special.id(), id, special.outcome(), rivals));
        });
        check(ExhibitSelection.solve(natural(r, conflict, 0, 0)).specialCount() == 1,
                "special target never overrides explicit physical incompatibilities");
        var impossible = pools(r, 4);
        impossible.replaceAll((id, pool) -> List.of(candidate(r, id, true, 1, "focus/" + id)));
        check(ExhibitSelection.solve(natural(r, impossible, 3, 0)).status() == Status.INFEASIBLE_FOR_POOL,
                "fully explored infeasible pool is distinct from exhausted search");
    }
    private static void permutationAndApprovalReplay() {
        WorldRecipe world = new WorldRecipe(1, 42L, "natural/1", "modules", "criteria", "partition", "parent",
                -2048, 6144, 1, 125000, 10000, List.of(new WorldRecipe.DomainSpec("A", 7, Mode.PRODUCTION_NATURAL)),
                Mode.PRODUCTION_NATURAL);
        Recipe r = world.selectionRecipe();
        Map<String, List<Candidate>> declared = new LinkedHashMap<>();
        for (String id : world.accountingDomains().get(0).planIds())
            declared.put(id, List.of(candidate(r, id, false, 0, null), candidate(r, id, true, 0, "focus/" + id)));
        var contract = world.selectionContract(declared, Map.of(), 0);
        Result original = ExhibitSelection.solve(contract);
        Map<String, List<Candidate>> reverse = new LinkedHashMap<>();
        declared.keySet().stream().sorted(Comparator.reverseOrder()).forEach(id -> {
            var list = new ArrayList<>(declared.get(id)); Collections.reverse(list); reverse.put(id, list);
        });
        List<String> ids = new ArrayList<>(world.accountingDomains().get(0).planIds()); Collections.reverse(ids);
        var permuted = new Contract(r, List.of(domain("A", ids)), reverse, Map.of(), 0, Mode.PRODUCTION_NATURAL);
        Result replay = ExhibitSelection.solve(permuted);
        check(original.selectionDigest().equals(replay.selectionDigest()) && original.selected().equals(replay.selected())
                && original.visited() == replay.visited(), "input permutations replay exact bounded selection");
        Map<String, String> witnesses = new HashMap<>();
        original.selected().forEach((id, candidate) -> witnesses.put(id, "Observed final history: " + candidate.outcome().relations()));
        ApprovedPlan approval = ApprovedPlan.approve(world, contract, original, "dependencies", witnesses);
        check(approval.selected().equals(replay.selected()), "approval recomputation preserves the deterministic complete plan");
        check(ApprovedPlanProvider.approve(world, permuted, "dependencies", witnesses).require(permuted).selected().equals(original.selected()),
                "canonical world matching supports non-5 natural domains");
    }
    private static void finitePoolOracle() {
        Random random = new Random(19);
        for (int trial = 0; trial < 48; trial++) {
            int n = 4 + random.nextInt(5);
            Recipe r = recipe(100000);
            Map<String, List<Candidate>> declared = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                String id = "p" + i;
                List<Candidate> pool = new ArrayList<>();
                if (random.nextBoolean()) pool.add(candidate(r, id, false, random.nextInt(2), null));
                Candidate special = candidate(r, id, true, random.nextInt(3), "shared-focus/" + random.nextInt(n));
                Set<String> conflicts = new HashSet<>();
                if (i > 0 && random.nextBoolean()) conflicts.add("p" + (i - 1) + "/special");
                pool.add(new Candidate(special.id(), id, special.outcome(), conflicts));
                declared.put(id, pool);
            }
            int supply = random.nextInt(n + 2);
            long closest = Long.MAX_VALUE;
            for (int mask = 0; mask < (1 << n); mask++) {
                long demand = 0; int specials = 0; boolean valid = true;
                Set<String> witnesses = new HashSet<>(); Set<String> selectedIds = new HashSet<>();
                List<Candidate> choices = new ArrayList<>();
                for (int i = 0; i < n; i++) {
                    boolean special = (mask & (1 << i)) != 0;
                    Candidate choice = declared.get("p" + i).stream().filter(c -> c.outcome().special() == special).findFirst().orElse(null);
                    if (choice == null) { valid = false; break; }
                    choices.add(choice); selectedIds.add(choice.id());
                    demand += choice.outcome().demand().getOrDefault(ROCK, 0L);
                    if (special) { specials++; if (!witnesses.add(choice.outcome().witnessId())) valid = false; }
                }
                if (!valid || demand > supply || choices.stream().anyMatch(c -> c.incompatibleIds().stream().anyMatch(selectedIds::contains)))
                    continue;
                closest = Math.min(closest, Math.abs(5L * specials - 2L * n));
            }
            Result result = ExhibitSelection.solve(natural(r, declared, supply, 0));
            check(closest == Long.MAX_VALUE ? result.status() == Status.INFEASIBLE_FOR_POOL
                    : result.status() == Status.FEASIBLE_FOR_POOL && Math.abs(result.targetDeviationNumerator()) == closest,
                    "bounded optimizer agrees with independent exhaustive finite-pool oracle " + trial);
            check(result.targetStatus() != TargetStatus.SEARCH_EXHAUSTED_UNKNOWN,
                    "sufficient budget completes small oracle pool " + trial);
        }
    }
    private static void workExhaustionHasASeparateMeaning() {
        Recipe tiny = recipe(1);
        Result beforeFeasible = ExhibitSelection.solve(natural(tiny, pools(tiny, 6), 0, 0));
        check(beforeFeasible.status() == Status.SEARCH_EXHAUSTED_UNKNOWN && beforeFeasible.selected().isEmpty(),
                "no complete incumbent after budget exhaustion proves nothing infeasible");
        boolean checkedIncumbent = false;
        for (int work = 6; work < 100 && !checkedIncumbent; work++) {
            Recipe r = recipe(work);
            var declared = pools(r, 6);
            declared.replaceAll((id, pool) -> List.of(pool.get(0), candidate(r, id, true, 1, "focus/" + id)));
            Contract contract = natural(r, declared, 1, 0);
            Result result = ExhibitSelection.solve(contract);
            if (result.status() == Status.FEASIBLE_FOR_POOL && result.targetStatus() == TargetStatus.SEARCH_EXHAUSTED_UNKNOWN) {
                check(result.selected().size() == 6 && result.specialCount() <= 1 && result.visited() == work,
                        "budget-limited best incumbent stays complete and physically funded");
                check(result.detail().contains("closer feasible combinations remain unknown"),
                        "optimization exhaustion is disclosed even when the incumbent is feasible");
                Result replay = ExhibitSelection.solve(contract);
                check(replay.equals(result), "exhausted optimization is still deterministic for approval verification");
                checkedIncumbent = true;
            }
        }
        check(checkedIncumbent, "exercise budget exhaustion after finding a valid incumbent");
    }
    private static void check(boolean value, String detail) { assertions++; if (!value) throw new AssertionError(detail); }
}
