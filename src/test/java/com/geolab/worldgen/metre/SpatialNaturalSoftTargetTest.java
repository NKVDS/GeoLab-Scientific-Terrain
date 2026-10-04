package com.geolab.worldgen.metre;

import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.natural.NaturalFinalGeometryClassifier;
import com.geolab.worldgen.natural.NaturalMetrePlanSource;
import com.geolab.worldgen.natural.NaturalTerrainField;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Synthetic finite supports, independent final survey -> actual approval ->
 * native columns. Does not certify global drainage or a scientific scar model. */
public final class SpatialNaturalSoftTargetTest {
    private static int assertions;
    private static final int N = 7;
    private static final int COLUMNS = 4;
    private record Fixture(MetreRegionalEnvironment common, SpatialMetrePlanCompiler.Parent parent,
                           List<SpatialMetrePlanCompiler.Geometry> candidates) {}

    public static void main(String[] args) {
        ordinaryFallbackKeepsCompleteDomain();
        actualFinalClassificationAndNativeRead();
        onePhysicalFocusCannotCountTwice();
        unknownAndStrictBoundariesStayHard();
        System.out.println("SPATIAL_NATURAL_SOFT_TARGET_OK assertions=" + assertions
                + " synthetic_support=true actual_chunks=false");
    }

    private static Fixture fixture(boolean alternatives) {
        long seed = 440088799599254137L;
        var field = new NaturalTerrainField(seed);
        var reference = MetreRegionalEnvironment.Reference.scientific();
        var grid = new MetreRegionalEnvironment.Grid(-4, -4, 24, 8, 1);
        var controls = new ArrayList<MetreRegionalEnvironment.Control>();
        for (int z = 0; z < grid.depth(); z++) for (int x = 0; x < grid.width(); x++)
            controls.add(field.at(grid.minX() + x * grid.stepMetres(), grid.minZ() + z * grid.stepMetres()));
        var common = MetreRegionalEnvironment.freezeContinuous(seed, "soft-target-finite-fixture",
                field.fingerprint(), reference, grid, controls, 256, field);
        var slots = new ArrayList<SpatialMetrePlanCompiler.Slot>();
        var candidates = new ArrayList<SpatialMetrePlanCompiler.Geometry>();
        for (int i = 0; i < N; i++) {
            String id = "observed-slot/" + i;
            var bounds = new StagedMetrePatch.Bounds(i * 2, 0, 2, 2);
            slots.add(new SpatialMetrePlanCompiler.Slot(id, bounds));
            var host = common.hostPatch(bounds, COLUMNS);
            // Names deliberately contradict the result. Intention cannot classify it.
            candidates.add(geometry(id, "special-intent", host));
            if (alternatives) {
                var cut = common.stageContinuousProcess((x, z) -> new StagedMetrePatch.DryColumn(
                        common.height(x, z), common.height(x, z) - (z == 0 ? 2 : 0)),
                        "executed-synthetic-cut/" + id, bounds, COLUMNS, MetreGenerationEvents.Stage.GEOMORPHIC_DRY);
                candidates.add(geometry(id, "ordinary-intent", cut));
            }
        }
        var parent = new SpatialMetrePlanCompiler.Parent("complete-finite-domain",
                new StagedMetrePatch.Bounds(0, 0, N * 2, 2), "finite supplied support; no global basin claim",
                "dry fixture; no water credited", slots, ExhibitSelection.Mode.PRODUCTION_NATURAL);
        return new Fixture(common, parent, List.copyOf(candidates));
    }

    private static SpatialMetrePlanCompiler.Geometry geometry(String id, String alternative, StagedMetrePatch dry) {
        return new SpatialMetrePlanCompiler.Geometry(id, alternative, dry, null,
                SpatialMetreMaterialLedger.forPatch(dry, List.of(new SpatialMetreMaterialLedger.Entry(
                        "minecraft:stone", "observed rock/" + id, COLUMNS, COLUMNS))));
    }

    private static SpatialMetrePlanCompiler.Frozen freeze(Fixture fixture,
            SpatialMetrePlanCompiler.FinalGeometryClassifier classifier) {
        return SpatialMetrePlanCompiler.freezeNaturalSoftTarget(fixture.common(), 100_000,
                "fixed-test-dependencies", new SpatialMetrePlanCompiler.Criteria(20, 32),
                List.of(fixture.parent()), List.of(), classifier, NaturalMetrePlanSource.MODEL_ID);
    }

    private static void ordinaryFallbackKeepsCompleteDomain() {
        var fixture = fixture(false);
        var frozen = freeze(fixture, new NaturalFinalGeometryClassifier(List.of()));
        var compiled = frozen.compile(fixture.candidates());
        check(compiled.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL,
                "legitimate all-ordinary final pool publishes without fabricated specials");
        check(compiled.result().normalCount() == N && compiled.result().specialCount() == 0
                        && compiled.result().targetStatus() == ExhibitSelection.TargetStatus.CLOSEST_FOR_POOL,
                "actual deviation remains disclosed with the complete seven-plan denominator");
        check(compiled.world().selectionMode() == ExhibitSelection.Mode.PRODUCTION_NATURAL
                        && compiled.world().algorithmVersion().equals(NaturalMetrePlanSource.MODEL_ID),
                "saved recipe preserves natural mode and separate algorithm identity");
        check(compiled.bindings().size() == N && compiled.eventTree().orElseThrow()
                .contains(MetreGenerationEvents.Stage.SELECTION), "real approval consumes every selected witnessed support");
        var nativeSource = NativeMetreColumnSource.bind(compiled.world(), compiled.contract(),
                compiled.provider(), compiled.bindings());
        for (int x = 0; x < N * 2; x++) for (int z = 0; z < 2; z++)
            check(nativeSource.column(x, z).solidTopY() == (int) Math.floor(fixture.common().height(x, z)),
                    "complete ordinary support reaches exact continuous native read");
    }

    private static SpatialMetrePlanCompiler.FinalGeometryClassifier detector(boolean sharedFocus) {
        return new SpatialMetrePlanCompiler.FinalGeometryClassifier() {
            @Override public String version() { return "test:finite-incision-observation/1"; }
            @Override public SpatialMetrePlanCompiler.FinalClassification observe(
                    SpatialMetrePlanCompiler.Geometry g, int maximumColumns) {
                if (maximumColumns < COLUMNS) throw new AssertionError("incomplete survey");
                boolean scar = g.dry().witness().removedCubicMetres() == 4
                        && g.lineage().contains(MetreGenerationEvents.Stage.GEOMORPHIC_DRY)
                        && Math.abs(g.materials().finalSurfaceY(g.dry(), g.dry().bounds().minX(), 0)
                                - (g.dry().stagedHostHeight(g.dry().bounds().minX(), 0) - 2)) < 1e-9
                        && Math.abs(g.materials().finalSurfaceY(g.dry(), g.dry().bounds().minX(), 1)
                                - g.dry().stagedHostHeight(g.dry().bounds().minX(), 1)) < 1e-9;
                return new SpatialMetrePlanCompiler.FinalClassification(scar
                        ? SpatialMetrePlanCompiler.FinalRole.SPECIAL : SpatialMetrePlanCompiler.FinalRole.ORDINARY,
                        scar ? "test:measured-scar" : "test:ordinary",
                        scar && sharedFocus ? "one-canonical-physical-focus" : g.dry().witness().patchFingerprint(),
                        "Independent actual-column and executed-stage fixture survey, not a scientific world claim");
            }
        };
    }

    private static void actualFinalClassificationAndNativeRead() {
        var fixture = fixture(true);
        var frozen = freeze(fixture, detector(false));
        var compiled = frozen.compile(fixture.candidates());
        check(compiled.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL
                && compiled.result().specialCount() == 3 && compiled.result().normalCount() == 4,
                "nearest feasible integer 4:3 is selected among observed seven-plan histories");
        var source = NativeMetreColumnSource.bind(compiled.world(), compiled.contract(), compiled.provider(), compiled.bindings());
        for (var binding : compiled.bindings()) {
            int x = binding.dry().bounds().minX();
            check(source.column(x, 0).surfaceY() == binding.dry().stagedHeight(x, 0)
                    && source.column(x, 1).surfaceY() == binding.dry().stagedHeight(x, 1),
                    "selected final classification agrees with actual native solid geometry");
        }
        var reversed = new ArrayList<>(fixture.candidates()); Collections.reverse(reversed);
        var replay = frozen.compile(reversed);
        check(replay.result().equals(compiled.result())
                && replay.eventTree().orElseThrow().fingerprint().equals(compiled.eventTree().orElseThrow().fingerprint()),
                "candidate enumeration order preserves selection and executed-history identity");
        compiled.provider().publishFailure(compiled.world(), compiled.contract(), new ExhibitSelection.Result(
                ExhibitSelection.Status.INFEASIBLE_FOR_POOL, java.util.Map.of(), null, 0, "fixture revoked"), "fixture revoked");
        rejects(() -> source.column(0, 0), "revoked selection cannot serve the old native columns");
    }

    private static void onePhysicalFocusCannotCountTwice() {
        var fixture = fixture(true);
        var compiled = freeze(fixture, detector(true)).compile(fixture.candidates());
        check(compiled.result().status() == ExhibitSelection.Status.FEASIBLE_FOR_POOL
                        && compiled.result().specialCount() == 1
                        && compiled.result().targetStatus() == ExhibitSelection.TargetStatus.CLOSEST_FOR_POOL,
                "different slot identities do not mint copies of one canonical special witness");
    }

    private static void unknownAndStrictBoundariesStayHard() {
        var fixture = fixture(false);
        rejects(() -> freeze(fixture, new NaturalFinalGeometryClassifier(List.of("missing final detector")))
                .compile(fixture.candidates()), "soft ratio never overrides unknown final evidence");
        rejects(() -> new SpatialMetrePlanCompiler.Parent("strict", fixture.parent().support(), "support", "water",
                fixture.parent().slots()), "legacy strict parent keeps its positive-five-multiple requirement");
        rejects(() -> SpatialMetrePlanCompiler.freezeNaturalValidated(fixture.common(), 10000, "strict",
                new SpatialMetrePlanCompiler.Criteria(20, 32), List.of(fixture.parent()), List.of(),
                new NaturalFinalGeometryClassifier(List.of())), "strict freeze cannot be weakened by a natural parent");
    }

    private static void check(boolean value, String message) {
        assertions++; if (!value) throw new AssertionError(message);
    }
    private static void rejects(Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); }
        catch (IllegalArgumentException | IllegalStateException expected) { assertions++; }
    }
}
