package com.geolab.worldgen.v3;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static com.geolab.worldgen.v3.CausalGraph.*;

public final class CausalGraphTest {
    private static int assertions;
    private static final Key<Double> SUPPLY = new Key<>("geolab:debris_supply", Double.class, Unit.BLOCK_VOLUME);
    private static final Key<Double> SNOW = new Key<>("geolab:snow_persistence", Double.class, Unit.RATIO);
    private static final Key<Double> DEPOSIT = new Key<>("geolab:deposit_volume", Double.class, Unit.BLOCK_VOLUME);
    private static final Key<Double> RANDOM = new Key<>("geolab:sample", Double.class, Unit.RATIO);
    private static final Key<String> SHAPE = new Key<>("geolab:measured_shape", String.class, Unit.NONE);
    private static final Bounds SUPPORT = new Bounds(-15, 20, -10, 15, 70, 10);

    public static void main(String[] args) throws Exception {
        independentParameterAndFacts();
        missingVersusInapplicable();
        invalidContracts();
        randomAndOrdering();
        System.out.println("CAUSAL_GRAPH_TEST_OK assertions=" + assertions);
    }

    private static Spec rampart() {
        return new Spec("geolab:rampart", Scale.LANDFORM, Kind.PROCESS, 2,
                Map.of("supply", SUPPLY, "snow", SNOW), Map.of("deposit", DEPOSIT),
                Map.of("efficiency", new Parameter(Unit.RATIO, 0, 1)), Set.of(Channel.SEDIMENT), 100,
                c -> {
                    double supply = c.read("supply", Double.class), snow = c.read("snow", Double.class);
                    if (snow < .4) return new Absent("no_persistent_snowbed", 1);
                    double volume = supply * c.parameter("efficiency") * snow;
                    c.charge(2);
                    return new Accepted(Map.of("deposit", volume),
                            List.of(new Effect(Channel.SEDIMENT, c.support(), volume)), 2);
                });
    }
    private static Spec observer() {
        return new Spec("geolab:classify_deposit", Scale.LOCAL, Kind.OBSERVATION, 3,
                Map.of("volume", DEPOSIT), Map.of("shape", SHAPE), Map.of(), Set.of(), 10,
                c -> new Accepted(Map.of("shape", c.read("volume", Double.class) > 20 ? "ridge" : "patch"), List.of(), 1));
    }
    private static Event deposit(double efficiency) {
        return new Event("geolab:deposit/42", "geolab:rampart", "geolab:region/-1/0",
                Map.of("supply", new Ref("geolab:root", "supply"), "snow", new Ref("geolab:root", "snow")),
                Map.of("efficiency", efficiency), SUPPORT, 1);
    }
    private static Event observed() {
        return new Event("geolab:observation/99", "geolab:classify_deposit", "geolab:region/-1/0",
                Map.of("volume", new Ref("geolab:deposit/42", "deposit")), Map.of(), SUPPORT, 1);
    }
    private static Map<Ref, External> facts(double snow) {
        return Map.of(new Ref("geolab:root", "supply"), new External(SUPPLY, 100.0),
                new Ref("geolab:root", "snow"), new External(SNOW, snow));
    }

    private static void independentParameterAndFacts() {
        CausalGraph graph = new CausalGraph(List.of(rampart(), observer()));
        Result r = graph.evaluate(3, 1, List.of(observed(), deposit(.5)), facts(.8));
        check(r.events().getFirst().event().id().equals("geolab:deposit/42"), "dependency precedes observation regardless of list index");
        check(r.facts().get(new Ref("geolab:deposit/42", "deposit")).value().equals(40.0), "private parameter and shared snow consumed");
        check(r.facts().get(new Ref("geolab:observation/99", "shape")).value().equals("ridge"), "consumer reads standard output, not private parameters");
        Result changed = graph.evaluate(3, 1, List.of(deposit(.1), observed()), facts(.8));
        check(changed.facts().get(new Ref("geolab:observation/99", "shape")).value().equals("patch"), "parameter intervention changes measured outcome");
        check(r.totalWork() == 3, "work accounted");
    }

    private static void missingVersusInapplicable() {
        CausalGraph graph = new CausalGraph(List.of(rampart(), observer()));
        Result r = graph.evaluate(4, 1, List.of(observed(), deposit(.5)), facts(.1));
        check(r.events().getFirst().outcome() instanceof Absent a && a.reason().equals("no_persistent_snowbed"), "known absence is not missing provider");
        check(r.events().getLast().outcome() instanceof Absent a && a.reason().startsWith("parent_not_applicable:"), "descendant not fabricated");
        check(!r.facts().containsKey(new Ref("geolab:deposit/42", "deposit")), "absence not a fake zero fact");
        rejects(() -> graph.evaluate(4, 1, List.of(deposit(.5)), Map.of()), "missing provider");
        rejects(() -> graph.evaluate(4, 1, List.of(deposit(.5)), Map.of(
                new Ref("geolab:root", "supply"), new External(new Key<>("geolab:debris_supply", Double.class, Unit.RATIO), .5),
                new Ref("geolab:root", "snow"), new External(SNOW, .8))), "same numeric type different unit");
    }

    private static void invalidContracts() {
        rejects(() -> new Spec("geolab:fake_water", Scale.LOCAL, Kind.WATER, 4, Map.of(), Map.of(), Map.of(),
                Set.of(Channel.BEDROCK), 1, c -> new Accepted(Map.of(), List.of(), 0)), "water cannot request bank raising");
        rejects(() -> new Spec("geolab:fake_decoration", Scale.LOCAL, Kind.PRESENTATION, 4, Map.of(), Map.of(), Map.of(),
                Set.of(Channel.SEDIMENT), 1, c -> new Accepted(Map.of(), List.of(), 0)), "decorator cannot alter sediment geometry");
        rejects(() -> new External(SNOW, Double.NaN), "nonfinite fact");
        rejects(() -> new External(SNOW, 1.1), "ratio range");
        CausalGraph graph = new CausalGraph(List.of(rampart()));
        rejects(() -> graph.evaluate(1, 1, List.of(deposit(2)), facts(.8)), "private parameter range");
        rejects(() -> graph.evaluate(1, 1, List.of(deposit(.5), deposit(.5)), facts(.8)), "duplicate event identity");
        rejects(() -> new CausalGraph(List.of(rampart(), rampart())), "duplicate module");

        Spec forgotten = new Spec("geolab:unconsumed", Scale.LOCAL, Kind.FACT, 0,
                Map.of("snow", SNOW), Map.of("sample", RANDOM), Map.of(), Set.of(), 2,
                c -> new Accepted(Map.of("sample", .5), List.of(), 1));
        Event forgottenEvent = new Event("geolab:forgotten", forgotten.id(), "geolab:owner",
                Map.of("snow", new Ref("geolab:root", "snow")), Map.of(), SUPPORT, 0);
        rejects(() -> new CausalGraph(List.of(forgotten)).evaluate(1, 0, List.of(forgottenEvent), facts(.8)), "unused jointing-style input");

        Spec leakingWrites = new Spec("geolab:bad_effect", Scale.LOCAL, Kind.WATER, 0,
                Map.of(), Map.of(), Map.of(), Set.of(Channel.WATER), 1,
                c -> new Accepted(Map.of(), List.of(new Effect(Channel.BEDROCK, c.support(), 3)), 1));
        Event bad = new Event("geolab:bad", leakingWrites.id(), "geolab:owner", Map.of(), Map.of(), SUPPORT, 0);
        rejects(() -> new CausalGraph(List.of(leakingWrites)).evaluate(1, 0, List.of(bad), Map.of()), "undeclared actual bank write");

        Spec excessSupport = new Spec("geolab:too_wide", Scale.LOCAL, Kind.PROCESS, 0,
                Map.of(), Map.of(), Map.of(), Set.of(Channel.BEDROCK), 1,
                c -> new Accepted(Map.of(), List.of(new Effect(Channel.BEDROCK,
                        new Bounds(-16, 20, -10, 15, 70, 10), -2)), 1));
        Event wide = new Event("geolab:wide", excessSupport.id(), "geolab:owner", Map.of(), Map.of(), SUPPORT, 0);
        rejects(() -> new CausalGraph(List.of(excessSupport)).evaluate(1, 0, List.of(wide), Map.of()), "real support exceeds declared bounds");

        Spec cycle = new Spec("geolab:cycle", Scale.LOCAL, Kind.FACT, 0, Map.of("in", RANDOM), Map.of("out", RANDOM), Map.of(), Set.of(), 1,
                c -> { throw new AssertionError("Cyclic operators must not execute"); });
        Event a = new Event("geolab:a", cycle.id(), "geolab:owner", Map.of("in", new Ref("geolab:b", "out")), Map.of(), SUPPORT, 0);
        Event b = new Event("geolab:b", cycle.id(), "geolab:owner", Map.of("in", new Ref("geolab:a", "out")), Map.of(), SUPPORT, 0);
        rejects(() -> new CausalGraph(List.of(cycle)).evaluate(1, 0, List.of(a, b), Map.of()), "causal cycle");

        Spec budget = new Spec("geolab:budget", Scale.LOCAL, Kind.FACT, 0, Map.of(), Map.of(), Map.of(), Set.of(), 4,
                c -> { c.charge(5); return new Accepted(Map.of(), List.of(), 5); });
        Event over = new Event("geolab:over", budget.id(), "geolab:owner", Map.of(), Map.of(), SUPPORT, 0);
        rejects(() -> new CausalGraph(List.of(budget)).evaluate(1, 0, List.of(over), Map.of()), "work charge bound");
    }

    private static void randomAndOrdering() throws Exception {
        Spec sample = new Spec("geolab:random", Scale.WORLD, Kind.FACT, 0, Map.of(), Map.of("sample", RANDOM), Map.of(), Set.of(), 1,
                c -> new Accepted(Map.of("sample", c.random("shape", 0)), List.of(), 1));
        CausalGraph graph = new CausalGraph(List.of(sample));
        Event a = new Event("geolab:sample/a", sample.id(), "geolab:owner/-1/2", Map.of(), Map.of(), SUPPORT, 2);
        Event b = new Event("geolab:sample/b", sample.id(), "geolab:owner/2/-1", Map.of(), Map.of(), SUPPORT, 2);
        Ref ref = new Ref(a.id(), "sample");
        Result alone = graph.evaluate(987, 1, List.of(a), Map.of());
        Result inserted = graph.evaluate(987, 1, List.of(b, a), Map.of());
        check(alone.facts().get(ref).equals(inserted.facts().get(ref)), "unrelated event does not advance shared RNG");
        check(inserted.equals(graph.evaluate(987, 1, List.of(a, b), Map.of())), "list order invariant");
        check(!alone.facts().get(ref).equals(graph.evaluate(988, 1, List.of(a), Map.of()).facts().get(ref)), "world seed changes sample");
        Event changedRevision = new Event(a.id(), a.specId(), a.ownerId(), a.inputs(), a.parameters(), SUPPORT, 3);
        check(!alone.facts().get(ref).equals(graph.evaluate(987, 1, List.of(changedRevision), Map.of()).facts().get(ref)), "module random revision isolated");
        try (var executor = Executors.newFixedThreadPool(8)) {
            List<Callable<Result>> jobs = java.util.stream.IntStream.range(0, 128)
                    .<Callable<Result>>mapToObj(i -> () -> graph.evaluate(987, 1, i % 2 == 0 ? List.of(a, b) : List.of(b, a), Map.of())).toList();
            for (var future : executor.invokeAll(jobs)) check(future.get().equals(inserted), "parallel immutable compilation");
        }
    }

    private static void rejects(Runnable action, String message) {
        try { action.run(); } catch (IllegalArgumentException | IllegalStateException expected) { assertions++; return; }
        throw new AssertionError("Did not reject: " + message);
    }
    private static void check(boolean value, String message) { assertions++; if (!value) throw new AssertionError(message); }
}
