package com.geolab.worldgen.v5;

import com.geolab.worldgen.v3.NearestLandformSearch;
import java.util.Comparator;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;

/** Finite receiver-site search; actual native state and reopen belong to the world probe. */
public final class V5S1DebrisObservationTest {
    private static final String LABEL = "geolab:debris_receiver";
    private static int checks;
    private V5S1DebrisObservationTest() {}

    public static void main(String[] args) {
        var scene = V5S1SceneGenerator.generate(V5S1SceneRequest.defaultScene(73));
        var witness = V5S1DebrisFeatureWitness.compile(scene);
        var sites = witness.projectionSites();
        check(!sites.isEmpty(), "executed TALUS has discrete receiver observation sites");
        var bounds = new V5S1ObservationSearch.Bounds(-128, -128, 128, 128);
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
