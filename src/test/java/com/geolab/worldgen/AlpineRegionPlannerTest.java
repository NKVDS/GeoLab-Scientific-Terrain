package com.geolab.worldgen;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;

import static com.geolab.worldgen.AlpineRegionPlanner.*;

/** Dependency-free test entry point; every assertion runs regardless of JVM -ea. */
public final class AlpineRegionPlannerTest {
    private static int assertions;
    public static void main(String[] args) throws Exception {
        long start = System.nanoTime();
        String[] profiles = {"typical_landscape", "horn_peak", "u_valley", "talus_rock_glacier", "ridge_labyrinth", "cirque_lake"};
        EnumSet<Variant> observed = EnumSet.noneOf(Variant.class);
        long rejections = 0, repairs = 0;
        for (String profile : profiles) {
            AlpineRegionPlanner p = new AlpineRegionPlanner(19870423L, profile, 32);
            for (int x = -20; x < 20; x++) for (int z = -15; z < 15; z++) {
                Plan plan = p.plan(x, z);
                check(validate(plan).isEmpty(), "invalid " + profile + " " + plan.key() + " " + validate(plan));
                check(family(profile) == null || plan.variant().family() == family(profile), "profile escaped family");
                check(plan.attempts() <= MAX_CANDIDATES, "unbounded speculation");
                observed.add(plan.variant());
            }
            check(p.stats().cached() == 32, "cache unbounded");
            rejections += p.stats().rejected(); repairs += p.stats().repaired();
            Plan a = p.plan(-10, 13);
            p.plan(100, 100);
            Plan b = new AlpineRegionPlanner(19870423L, profile).plan(-10, 13);
            check(a.equals(b), "order-dependent plan");
            check(!a.equals(new AlpineRegionPlanner(19870424L, profile).plan(-10, 13)), "seed ignored");
            for (int gx = -8; gx <= 8; gx++) for (int gz = -8; gz <= 8; gz++) {
                int extremes = 0;
                for (int dx = 0; dx < 5; dx++) for (int dz = 0; dz < 2; dz++) if (p.isExtreme(gx * 5 + dx, gz * 2 + dz)) extremes++;
                check(extremes == 4, "ratio drift");
            }
        }
        check(observed.size() == Variant.values().length, "unreachable variants " + EnumSet.complementOf(observed));
        check(rejections > 0, "candidate rejection not exercised");
        check(repairs > 0, "repair path not exercised");
        AlpineRegionPlanner p = new AlpineRegionPlanner(42, "typical_landscape", 8);
        check(p.atBlock(-1, -1).key().equals(new Key(-1, -1)), "negative floor division");
        check(p.atBlock(-768, 0).key().equals(new Key(-1, 0)), "negative edge");
        Plan expected = p.plan(0, 0);
        try (var pool = Executors.newFixedThreadPool(8)) {
            List<Callable<Plan>> tasks = new ArrayList<>();
            for (int i = 0; i < 128; i++) tasks.add(() -> p.plan(0, 0));
            for (var task : pool.invokeAll(tasks)) check(task.get().equals(expected), "concurrent mismatch");
        }
        Plan lake = new AlpineRegionPlanner(51, "cirque_lake").plan(0, 0);
        List<Event> broken = new ArrayList<>(lake.events());
        Event first = lake.events(Kind.LAKE_BASIN).getFirst();
        broken.set(first.id(), new Event(first.id(), first.kind(), List.of(999), first.start(), first.end(), first.width(), first.depth()));
        check(!validate(copy(lake, broken)).isEmpty(), "dangling cause accepted");
        broken = new ArrayList<>(lake.events());
        Event route = lake.events(Kind.SEEPAGE_LINK).getFirst();
        broken.set(route.id(), new Event(route.id(), route.kind(), route.causes(), route.end(), route.start(), route.width(), route.depth()));
        check(!validate(copy(lake, broken)).isEmpty(), "uphill water accepted");
        broken = new ArrayList<>(lake.events());
        for (Event basin : lake.events(Kind.LAKE_BASIN)) {
            broken.set(basin.id(), new Event(basin.id(), basin.kind(), basin.causes(), basin.start(), basin.end(), 200, 150));
        }
        Plan collision = copy(lake, broken);
        check(!validate(collision).isEmpty(), "overlapping lake levels accepted");
        check(validate(repair(collision)).isEmpty(), "deterministic lake repair failed");
        System.out.printf("REGION_TEST_OK assertions=%d variants=%d rejected=%d repaired=%d elapsed_ms=%.1f%n",
            assertions, observed.size(), rejections, repairs, (System.nanoTime() - start) / 1e6);
    }

    private static Plan copy(Plan p, List<Event> events) {
        return new Plan(p.key(), p.variant(), p.extreme(), p.latents(), p.heading(), events, p.attempts(), p.repaired());
    }
    private static void check(boolean ok, String message) {
        assertions++;
        if (!ok) throw new AssertionError(message);
    }
}
