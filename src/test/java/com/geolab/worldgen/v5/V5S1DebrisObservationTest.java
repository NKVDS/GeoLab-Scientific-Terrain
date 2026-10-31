package com.geolab.worldgen.v5;

import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

/** Final-history receiver search; actual native state and reopen belong to the world probe. */
public final class V5S1DebrisObservationTest {
    private static final String LABEL = "geolab:debris_receiver";
    private static int checks;
    private V5S1DebrisObservationTest() {}

    public static void main(String[] args) {
        var scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73));
        var witness = V5S1DebrisFeatureWitness.compile(scene);
        var sites = witness.projectionSites();
        check(!sites.isEmpty(), "executed TALUS has discrete receiver observation sites");
        check(sites.stream().allMatch(s -> witness.ledger().get(s.nodeId()).retainedFailureSolidCubicMetres()
                        > witness.toleranceMetres()),
                "all final observation sites retain a conservative failure-debris balance after reworking");
        var bounds = new V5S1ObservationSearch.Bounds(-128, -128, 128, 128);
        check(V5S1ObservationSearch.LABELS.keySet().containsAll(
                        java.util.Set.of("debris_receiver", "debris_uplift", "debris_control")),
                "list and command suggestions include all three debris observation labels");
        var upliftSites = sites.stream().filter(s -> s.profile().integerSurfaceChange() > 0).toList();
        var controlSites = sites.stream().filter(s -> s.profile().integerSurfaceChange() == 0).toList();
        var negativeSites = sites.stream().filter(s -> s.profile().integerSurfaceChange() < 0).toList();
        check(!upliftSites.isEmpty(), "default seed 73 contains integer uplift sites");
        var basis = java.util.List.of(new com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight("a", 1.0),
                new com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight("b", 0.0),
                new com.geolab.worldgen.natural.SparseHistoryReconstruction.BasisWeight("c", 0.0));
        var positiveProfile = new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", basis, 12, 13);
        var positiveSite = new V5S1DebrisFeatureWitness.ProjectionSite(
                "a", 0, 0, 0, 0, 0, 13, 0, positiveProfile);
        check(positiveProfile.integerSurfaceChange() == 1
                        && V5S1ObservationSearch.matchesProfile(positiveSite, "geolab:debris_uplift")
                        && !V5S1ObservationSearch.matchesProfile(positiveSite, "geolab:debris_control"),
                "positive integer surface change is uplift, not unchanged-height control");
        var zeroProfile = new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", basis, 12.2, 12.8);
        var zeroSite = new V5S1DebrisFeatureWitness.ProjectionSite(
                "a", 0, 0, 0, 0, 0, 12, 0, zeroProfile);
        check(zeroProfile.surfaceChangeMetres() > 0 && zeroProfile.integerSurfaceChange() == 0
                        && !V5S1ObservationSearch.matchesProfile(zeroSite, "geolab:debris_uplift")
                        && V5S1ObservationSearch.matchesProfile(zeroSite, "geolab:debris_control"),
                "sub-block positive change with unchanged integer height is control, not uplift");
        var negativeProfile = new V5S1DebrisFeatureWitness.SurfaceProfile("triangle", basis, 12, 11);
        var negativeSite = new V5S1DebrisFeatureWitness.ProjectionSite(
                "a", 0, 0, 0, 0, 0, 11, 0, negativeProfile);
        check(negativeProfile.integerSurfaceChange() == -1
                        && !V5S1ObservationSearch.matchesProfile(negativeSite, "geolab:debris_uplift")
                        && !V5S1ObservationSearch.matchesProfile(negativeSite, "geolab:debris_control"),
                "negative integer surface change is neither uplift nor unchanged-height control");
        for (var candidate : sites) {
            long change = candidate.profile().integerSurfaceChange();
            check(V5S1ObservationSearch.matches(scene, candidate.worldX(), candidate.worldZ(),
                            "geolab:debris_receiver", witness),
                    "receiver preserves every projected site");
            check(V5S1ObservationSearch.matches(scene, candidate.worldX(), candidate.worldZ(),
                            "geolab:debris_uplift", witness) == (change > 0),
                    "uplift predicate selects only positive integer surface change");
            check(V5S1ObservationSearch.matches(scene, candidate.worldX(), candidate.worldZ(),
                            "geolab:debris_control", witness) == (change == 0),
                    "control predicate selects unchanged integer height, not negative change");
            for (String alias : new String[]{"geolab:debris_receiver", "geolab:debris_uplift", "geolab:debris_control"})
                check(!V5S1ObservationSearch.matches(scene, candidate.worldX(), candidate.worldZ(), alias),
                        "live candidate gate refuses missing invocation witness: " + alias);
        }
        check(negativeSites.stream().allMatch(s ->
                        !V5S1ObservationSearch.matches(scene, s.worldX(), s.worldZ(), "geolab:debris_uplift", witness)
                                && !V5S1ObservationSearch.matches(scene, s.worldX(), s.worldZ(),
                                        "geolab:debris_control", witness)),
                "negative integer changes are excluded from uplift and unchanged-height control");
        for (String alias : new String[]{"geolab:debris_receiver", "geolab:debris_uplift", "geolab:debris_control"}) {
            var eligible = switch (alias) {
                case "geolab:debris_uplift" -> upliftSites;
                case "geolab:debris_control" -> controlSites;
                default -> sites;
            };
            var expectedNearest = eligible.stream().min(Comparator
                    .comparingDouble((V5S1DebrisFeatureWitness.ProjectionSite s) -> squared(s, 4.5, 10.5))
                    .thenComparing(V5S1DebrisObservationTest::id));
            var filtered = V5S1ObservationSearch.find(scene,
                    new NearestLandformSearch.Query(4.5, 10.5, 512, alias, 4096), bounds, () -> false, witness);
            if (expectedNearest.isEmpty()) {
                check(filtered.status() == NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS
                                && filtered.target().isEmpty(),
                        "empty eligible subset exposes no target for " + alias);
            } else {
                check(filtered.status() == NearestLandformSearch.Status.FOUND
                                && filtered.target().orElseThrow().id().equals(id(expectedNearest.get()))
                                && filtered.target().orElseThrow().labels().equals(java.util.Set.of(alias)),
                        "bounded nearest search indexes the exact subset for " + alias);
            }
        }
        var site = sites.getFirst();
        var exact = find(scene, site.worldX() + .5, site.worldZ() + .5, 1, bounds, () -> false);
        check(exact.status() == NearestLandformSearch.Status.FOUND && exact.distance() == 0,
                "exact site search has zero distance");
        var target = exact.target().orElseThrow();
        check(target.x() == site.worldX() + .5 && target.z() == site.worldZ() + .5
                        && target.groundY() == site.surfaceY() + (site.snowLayers() > 0 ? 1 : 0)
                        && target.labels().contains(LABEL),
                "target binds receiver world coordinates and actual projected cover height");
        check(V5S1ObservationSearch.matches(scene, site.worldX(), site.worldZ(), LABEL, witness),
                "live final-candidate predicate recognizes the explicit site");
        check(!V5S1ObservationSearch.matches(scene, site.worldX(), site.worldZ(), LABEL),
                "unprepared live predicate refuses debris instead of compiling on the server thread");
        var exactQuery = new NearestLandformSearch.Query(site.worldX() + .5, site.worldZ() + .5, 1, LABEL, 4096);
        check(V5S1ObservationSearch.find(scene, exactQuery, bounds, () -> false, witness).equals(exact),
                "explicit prepared witness returns the same bounded nearest result");
        var foreign = V5S1DebrisFeatureWitness.compile("foreign-scene", scene.history(),
                V5S1SceneGenerator.initialMesh(scene.request()), witness.talusFingerprint(), witness.toleranceMetres());
        rejects(() -> V5S1ObservationSearch.find(scene, exactQuery, bounds, () -> false, foreign),
                "prepared search rejects a foreign scene witness");
        rejects(() -> V5S1ObservationSearch.matches(scene, site.worldX(), site.worldZ(), LABEL, foreign),
                "final live predicate rejects a foreign scene witness");
        var oneCell = new V5S1ObservationSearch.Bounds(site.worldX(), site.worldZ(), site.worldX(), site.worldZ());
        check(find(scene, site.worldX() + .5, site.worldZ() + .5, 1, oneCell, () -> false)
                        .target().orElseThrow().equals(target),
                "world-border bounds filter sites without moving anchors");
        var empty = new V5S1ObservationSearch.Bounds(1000, 1000, 1050, 1050);
        var absent = find(scene, 1024.5, 1024.5, 16, empty, () -> false);
        check(absent.status() == NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS && absent.target().isEmpty(),
                "analytic outer-world gravel cannot become a finite TALUS receiver");
        var absentControl = V5S1ObservationSearch.find(scene,
                new NearestLandformSearch.Query(1024.5, 1024.5, 16, "geolab:debris_control", 4096),
                empty, () -> false, witness);
        check(absentControl.status() == NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS
                        && absentControl.target().isEmpty(),
                "empty bounded unchanged-height subset returns no target even if the scene has controls");
        check(!V5S1ObservationSearch.matches(scene, 129, 0, LABEL)
                        && !V5S1ObservationSearch.matches(scene, 0, -129, LABEL),
                "outside-support final candidates are rejected");
        check(find(scene, 1024.5, 1024.5, 1, bounds, () -> false).status()
                        == NearestLandformSearch.Status.NOT_FOUND_IN_RADIUS,
                "radius does not reveal a distant site");

        var nearest = find(scene, 4.5, 10.5, 512, bounds, () -> false);
        var expected = sites.stream().min(Comparator
                .comparingDouble((V5S1DebrisFeatureWitness.ProjectionSite s) -> squared(s, 4.5, 10.5))
                .thenComparing(s -> id(s))).orElseThrow();
        check(nearest.target().orElseThrow().id().equals(id(expected))
                        && nearest.distance() == Math.sqrt(squared(expected, 4.5, 10.5)),
                "spatial search agrees with independent full-site nearest and stable tie order");
        check(find(scene, 4.5, 10.5, 512, bounds, () -> false).equals(nearest),
                "repeat search retains target, cost receipt and distance");
        var limited = V5S1ObservationSearch.find(scene,
                new NearestLandformSearch.Query(500.5, 500.5, 1024, LABEL, 1), bounds, () -> false);
        check(limited.status() == NearestLandformSearch.Status.BUDGET_EXHAUSTED && limited.target().isEmpty(),
                "budget exhaustion does not expose a provisional receiver");
        var cancelled = find(scene, 4.5, 10.5, 512, bounds, () -> true);
        check(cancelled.status() == NearestLandformSearch.Status.CANCELLED
                        && cancelled.target().isEmpty() && cancelled.visitedCells() == 0,
                "already cancelled search skips compilation and exposes no target");
        var polls = new AtomicInteger();
        var lateCancel = find(scene, 4.5, 10.5, 512, bounds, () -> polls.incrementAndGet() > 1);
        check(lateCancel.status() == NearestLandformSearch.Status.CANCELLED && lateCancel.target().isEmpty(),
                "cancellation during finite witness preparation exposes no target");
        var insideCompile = new AtomicBoolean();
        var compileCancel = find(scene, 4.5, 10.5, 512, bounds, () -> {
            boolean active = StackWalker.getInstance().walk(frames -> frames.anyMatch(frame ->
                    frame.getClassName().equals(V5S1DebrisFeatureWitness.class.getName())
                            && frame.getMethodName().equals("receiverOwnsPoint")));
            if (active) insideCompile.set(true);
            return active;
        });
        check(insideCompile.get() && compileCancel.status() == NearestLandformSearch.Status.CANCELLED
                        && compileCancel.target().isEmpty() && compileCancel.visitedCells() == 0,
                "projection compilation polls the requested cancellation scope before any site is published");
        var indexingPolls = new AtomicInteger();
        var indexingCancel = V5S1ObservationSearch.find(scene, exactQuery, bounds,
                () -> indexingPolls.incrementAndGet() > 2, witness);
        check(indexingCancel.status() == NearestLandformSearch.Status.CANCELLED && indexingCancel.target().isEmpty(),
                "precompiled indexing still honors cancellation");
        rejects(() -> V5S1ObservationSearch.find(scene,
                new NearestLandformSearch.Query(0, 0, 512, "other:debris_receiver", 4096), bounds, () -> false),
                "foreign namespace is not a supported receiver observation");
        rejects(() -> V5S1ObservationSearch.find(scene,
                new NearestLandformSearch.Query(0, 0, 512, "geolab:cone", 4096), bounds, () -> false),
                "receiver candidate does not masquerade as a cone");
        rejects(() -> new NearestLandformSearch.Query(Double.NaN, 0, 512, LABEL, 4096),
                "nonfinite query rejected");
        rejects(() -> new NearestLandformSearch.Query(0, Double.POSITIVE_INFINITY, 512, LABEL, 4096),
                "nonfinite second coordinate rejected");
        for (String label : new String[]{"snow", "bare_rock", "material_contact"}) {
            var ordinary = V5S1ObservationSearch.find(scene,
                    new NearestLandformSearch.Query(4.5, 10.5, 512, "geolab:" + label, 4096), bounds, () -> false);
            check(ordinary.status() == NearestLandformSearch.Status.FOUND
                            && V5S1ObservationSearch.matches(scene, (int) Math.floor(ordinary.target().orElseThrow().x()),
                                    (int) Math.floor(ordinary.target().orElseThrow().z()), "geolab:" + label),
                    "existing observation remains usable: " + label);
        }
        System.out.println("V5_S1_DEBRIS_OBSERVATION_OK checks=" + checks + " sites=" + sites.size()
                + " uplift=" + upliftSites.size() + " control=" + controlSites.size()
                + " negative=" + negativeSites.size()
                + " seed73_uplift=" + upliftSites.stream().map(V5S1DebrisObservationTest::location).findFirst().orElse("none")
                + " seed73_control=" + controlSites.stream().map(V5S1DebrisObservationTest::location).findFirst().orElse("none")
                + " witness=" + witness.fingerprint() + " native_world=false candidate_only=true");
    }

    private static NearestLandformSearch.Result find(V5S1Scene scene, double x, double z, double radius,
                                                      V5S1ObservationSearch.Bounds bounds,
                                                      java.util.function.BooleanSupplier cancelled) {
        return V5S1ObservationSearch.find(scene, new NearestLandformSearch.Query(x, z, radius, LABEL, 4096),
                bounds, cancelled);
    }
    private static String id(V5S1DebrisFeatureWitness.ProjectionSite s) {
        return "geolab:v5_s1/debris_receiver/" + s.componentId() + "/" + s.worldX() + "/" + s.worldZ();
    }
    private static String location(V5S1DebrisFeatureWitness.ProjectionSite s) {
        return s.worldX() + "," + s.worldZ() + ":" + s.profile().beforeSurfaceY() + "->"
                + s.profile().afterSurfaceY() + "(" + s.profile().integerSurfaceChange() + ")";
    }
    private static double squared(V5S1DebrisFeatureWitness.ProjectionSite s, double x, double z) {
        double dx = s.worldX() + .5 - x, dz = s.worldZ() + .5 - z;
        return dx * dx + dz * dz;
    }
    private static void check(boolean value, String label) { checks++; if (!value) throw new AssertionError(label); }
    private static void rejects(Runnable action, String label) {
        checks++; try { action.run(); } catch (IllegalArgumentException expected) { return; }
        throw new AssertionError(label);
    }
}
