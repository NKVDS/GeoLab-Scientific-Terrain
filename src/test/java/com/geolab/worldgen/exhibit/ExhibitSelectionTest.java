package com.geolab.worldgen.exhibit;

import com.geolab.worldgen.exhibit.ExhibitSelection.Candidate;
import com.geolab.worldgen.exhibit.ExhibitSelection.Contract;
import com.geolab.worldgen.exhibit.ExhibitSelection.Domain;
import com.geolab.worldgen.exhibit.ExhibitSelection.Outcome;
import com.geolab.worldgen.exhibit.ExhibitSelection.Recipe;
import com.geolab.worldgen.exhibit.ExhibitSelection.Resource;
import com.geolab.worldgen.exhibit.ExhibitSelection.Result;
import com.geolab.worldgen.exhibit.ExhibitSelection.Status;
import com.geolab.worldgen.exhibit.ExhibitSelection.Unit;
import io.netty.buffer.Unpooled;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;

public final class ExhibitSelectionTest {
    private static int assertions;
    private static final Resource ROCK = new Resource("source/ridge", Unit.SOLID_ROCK_VOLUME);

    public static void main(String[] args) {
        exactPerDomainAndOrdering();
        rejectsIncompleteAndAliasedAccounting();
        rejectsDoubleSpendAndWitnessReuse();
        productionNaturalKeepsValidityConstraints();
        contextAndBudgetAreBinding();
        vanillaHighYAliasIsAPlatformBlocker();
        System.out.println("EXHIBIT_SELECTION_TEST_OK assertions=" + assertions);
    }

    private static Recipe recipe(int work) { return new Recipe(1, 42L, "modules", "criteria", "parent", -2048, 6144, 1, work); }
    private static Candidate choice(Recipe recipe, String plan, String variant, boolean special,
                                    String family, String witness, long rock) {
        Map<Resource, Long> demand = rock == 0 ? Map.of() : Map.of(ROCK, rock);
        return new Candidate(plan + "/" + variant, plan,
                new Outcome(recipe.fingerprint(), special, family, witness, demand, Set.of("physical/relation")), Set.of());
    }
    private static List<Domain> domains() {
        return List.of(new Domain("west", List.of("w0", "w1", "w2", "w3", "w4")),
                new Domain("east", List.of("e0", "e1", "e2", "e3", "e4")));
    }
    private static Map<String, List<Candidate>> pools(Recipe recipe) {
        Map<String, List<Candidate>> pools = new HashMap<>();
        for (Domain domain : domains()) for (String plan : domain.planIds()) {
            String family = plan.endsWith("0") ? "valley" : "ridge";
            pools.put(plan, List.of(choice(recipe, plan, "normal", false, family, null, 0),
                    choice(recipe, plan, "special", true, family, "focus/" + plan, 1)));
        }
        return pools;
    }
    private static Contract contract(Recipe recipe, List<Domain> domains, Map<String, List<Candidate>> pools,
                                     long rock, int families) {
        return new Contract(recipe, domains, pools, Map.of(ROCK, rock), families);
    }
    private static void exactPerDomainAndOrdering() {
        Recipe recipe = recipe(10000);
        Map<String, List<Candidate>> pools = pools(recipe);
        Result first = ExhibitSelection.solve(contract(recipe, domains(), pools, 4, 2));
        check(first.status() == Status.FEASIBLE_FOR_POOL, "feasible two-domain example");
        for (Domain domain : domains())
            check(domain.planIds().stream().filter(id -> first.selected().get(id).outcome().special()).count() == 2,
                    "exact 3:2 in each closed domain, not global total");
        check(first.selected().size() == 10, "failed plans cannot disappear from denominator");
        Map<String, List<Candidate>> reversed = new HashMap<>();
        pools.forEach((id, values) -> { ArrayList<Candidate> copy = new ArrayList<>(values); Collections.reverse(copy); reversed.put(id, copy); });
        List<Domain> reverseDomains = new ArrayList<>(domains());
        Collections.reverse(reverseDomains);
        Result replay = ExhibitSelection.solve(contract(recipe, reverseDomains, reversed, 4, 2));
        check(first.selectionDigest().equals(replay.selectionDigest()), "input order and hash map order do not change selection");
        check(!recipe.fingerprint().equals(recipe(10001).fingerprint()), "work budget is bound to context");
    }
    private static void rejectsIncompleteAndAliasedAccounting() {
        Recipe recipe = recipe(1000);
        Map<String, List<Candidate>> pools = pools(recipe);
        pools.remove("e4");
        check(ExhibitSelection.solve(contract(recipe, domains(), pools, 4, 0)).status() == Status.MODEL_INVALID,
                "missing plan cannot lower denominator");
        pools = pools(recipe);
        pools.put("e4", List.of());
        check(ExhibitSelection.solve(contract(recipe, domains(), pools, 4, 0)).status() == Status.INFEASIBLE_FOR_POOL,
                "empty candidate pool is not proof of continuous impossibility");
        List<Domain> overlapping = List.of(new Domain("one", List.of("w0", "w1", "w2", "w3", "w4")),
                new Domain("two", List.of("w0", "e1", "e2", "e3", "e4")));
        check(ExhibitSelection.solve(contract(recipe, overlapping, pools(recipe), 4, 0)).status() == Status.MODEL_INVALID,
                "overlapping accounting owners rejected");
        rejects(() -> new Domain("partial", List.of("p0", "p1", "p2", "p3")));
    }
    private static void rejectsDoubleSpendAndWitnessReuse() {
        Recipe recipe = recipe(10000);
        Map<String, List<Candidate>> pools = pools(recipe);
        check(ExhibitSelection.solve(contract(recipe, domains(), pools, 3, 0)).status() == Status.INFEASIBLE_FOR_POOL,
                "two domains jointly reserve four units, not three");
        for (Domain domain : domains()) for (String id : domain.planIds()) {
            Candidate normal = pools.get(id).get(0), old = pools.get(id).get(1);
            pools.put(id, List.of(normal, new Candidate(old.id(), id,
                    new Outcome(recipe.fingerprint(), true, "ridge", "same/physical/focus", Map.of(), Set.of()), Set.of())));
        }
        check(ExhibitSelection.solve(contract(recipe, domains(), pools, 4, 0)).status() == Status.INFEASIBLE_FOR_POOL,
                "same physical special focus cannot count four times");
        Resource bulk = new Resource("source/ridge", Unit.BULK_DEPOSIT_VOLUME);
        check(!bulk.equals(ROCK), "solid rock and bulk deposit are distinct accounts");
    }
    private static void productionNaturalKeepsValidityConstraints() {
        Recipe recipe = recipe(10000);
        Contract legacy = contract(recipe, domains(), pools(recipe), 10, 0);
        check(legacy.mode() == ExhibitSelection.Mode.EXHIBIT_40_PERCENT,
                "legacy contract constructor keeps exhibit mode");

        Map<String, List<Candidate>> allSpecial = new HashMap<>();
        for (Domain domain : domains()) for (String plan : domain.planIds())
            allSpecial.put(plan, List.of(choice(recipe, plan, "special", true,
                    "ridge", "focus/" + plan, 1)));
        Contract natural = new Contract(recipe, domains(), allSpecial, Map.of(ROCK, 10L), 1,
                ExhibitSelection.Mode.PRODUCTION_NATURAL);
        Result accepted = ExhibitSelection.solve(natural);
        check(accepted.status() == Status.FEASIBLE_FOR_POOL && accepted.selected().size() == 10,
                "natural production has no exhibit quota");

        Contract underfunded = new Contract(recipe, domains(), allSpecial, Map.of(ROCK, 9L), 1,
                ExhibitSelection.Mode.PRODUCTION_NATURAL);
        check(ExhibitSelection.solve(underfunded).status() == Status.INFEASIBLE_FOR_POOL,
                "natural production retains the shared material resource ledger");

        String first = domains().get(0).planIds().get(0), second = domains().get(0).planIds().get(1);
        Map<String, List<Candidate>> conflicting = new HashMap<>(allSpecial);
        Candidate a = allSpecial.get(first).get(0), b = allSpecial.get(second).get(0);
        conflicting.put(first, List.of(new Candidate(a.id(), first, a.outcome(), Set.of(b.id()))));
        check(ExhibitSelection.solve(new Contract(recipe, domains(), conflicting, Map.of(ROCK, 10L), 1,
                        ExhibitSelection.Mode.PRODUCTION_NATURAL)).status() == Status.INFEASIBLE_FOR_POOL,
                "natural production retains physical incompatibility checks");
    }
    private static void contextAndBudgetAreBinding() {
        Recipe recipe = recipe(10000);
        Map<String, List<Candidate>> pools = pools(recipe);
        Candidate changed = choice(recipe(10001), "w0", "special", true, "valley", "focus/w0", 1);
        pools.put("w0", List.of(pools.get("w0").get(0), changed));
        check(ExhibitSelection.solve(contract(recipe, domains(), pools, 4, 2)).status() == Status.MODEL_INVALID,
                "different recipe outcome cannot be relabeled as current");
        Recipe small = recipe(1);
        check(ExhibitSelection.solve(contract(small, domains(), pools(small), 4, 2)).status() == Status.SEARCH_EXHAUSTED_UNKNOWN,
                "work exhaustion is unknown, not infeasibility");
    }
    private static void vanillaHighYAliasIsAPlatformBlocker() {
        check(BlockPos.PACKED_Y_LENGTH == 12, "26.2 coordinate packing expectation");
        for (int y : new int[]{-2048, -1536, 0, 4607, 6143}) {
            BlockPos pos = new BlockPos(29_999_984, y, -29_999_984);
            BlockPos decoded = BlockPos.of(pos.asLong());
            if (y <= 2047 && y >= -2048) check(decoded.equals(pos), "in-range BlockPos round trip");
            else check(!decoded.equals(pos), "high Y silently aliases under vanilla packing");
        }
        check(new BlockPos(1, 0, -1).asLong() == new BlockPos(1, 4096, -1).asLong(), "old packed Y aliases at 4096");
        CompoundTag section = new CompoundTag();
        for (int sectionY : new int[]{287, 383}) {
            section.putByte("Y", (byte) sectionY);
            check(section.getByteOr("Y", (byte) 0) != sectionY, "actual section NBT byte aliases high section Y");
        }
        FriendlyByteBuf network = new FriendlyByteBuf(Unpooled.buffer());
        try {
            BlockPos original = new BlockPos(29_999_984, 6143, -29_999_984);
            network.writeBlockPos(original);
            check(!network.readBlockPos().equals(original), "actual block-position wire codec aliases high Y");
        } finally {
            network.release();
        }
    }
    private static void rejects(Runnable action) {
        try { action.run(); } catch (IllegalArgumentException expected) { assertions++; return; }
        throw new AssertionError("Expected invalid input to be rejected");
    }
    private static void check(boolean condition, String label) { assertions++; if (!condition) throw new AssertionError(label); }
}
