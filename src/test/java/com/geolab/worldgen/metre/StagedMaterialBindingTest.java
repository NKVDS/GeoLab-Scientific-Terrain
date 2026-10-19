package com.geolab.worldgen.metre;

import com.geolab.worldgen.geology.GeologicalField;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

/** Frozen-source binding, stale substrate and generic-witness compatibility. */
public final class StagedMaterialBindingTest {
    private static int checks;
    private static final StagedMetrePatch.Bounds BOUNDS = new StagedMetrePatch.Bounds(-1, -1, 3, 3);
    private static final List<SpatialMetreMaterialLedger.Entry> ENTRIES = List.of(
            new SpatialMetreMaterialLedger.Entry("rock", "measured-substrate", 9, 9));

    private static void check(boolean condition, String why) {
        checks++;
        if (!condition) throw new AssertionError(why);
    }
    private static void reject(Runnable action, String why) {
        try { action.run(); }
        catch (IllegalArgumentException expected) { checks++; return; }
        throw new AssertionError(why);
    }
    private static MetreRegionalEnvironment environment(AtomicReference<GeologicalField> source, double temperature) {
        var control = new MetreRegionalEnvironment.Control(1924, .6, .2, 0, .1, 0, 0, temperature, 0, 1e-8, 1, 0);
        var fields = new MetreRegionalEnvironment.ContinuousFields() {
            public Optional<GeologicalField> geology() { return Optional.ofNullable(source.get()); }
            public MetreRegionalEnvironment.Control at(double x, double z) { return control; }
        };
        var field = source.get();
        return MetreRegionalEnvironment.freezeContinuous(84, "binding-fixture",
                field == null ? "nongeological" : field.fingerprint(), MetreRegionalEnvironment.Reference.scientific(),
                new MetreRegionalEnvironment.Grid(-2, -2, 5, 5, 1), Collections.nCopies(25, control), 100, fields);
    }
    private static void fixture(GeologicalField field, double temperature) {
        var source = new AtomicReference<>(field);
        var common = environment(source, temperature);
        var dry = common.hostPatch(BOUNDS, 9);
        var copy = common.hostPatch(BOUNDS, 9);
        var ledger = SpatialMetreMaterialLedger.forPatch(dry, ENTRIES);
        check(ledger.binds(dry) && ledger.binds(copy), "Same-source reconstruction must bind, without reference equality");
        check(!ledger.binds(null), "Null must not bind");
        check(java.util.Objects.equals(dry.geologicalFingerprint(), field == null ? null : field.fingerprint()),
                "Frozen geological identity");
        var generic = new SpatialMetreMaterialLedger(BOUNDS, dry.witness().patchFingerprint(), ENTRIES);
        check(generic.binds(dry) == (field == null), "Generic witness cannot invent geological evidence");
        var cut = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(900, 899),
                "actual-one-metre-cut", BOUNDS, 9).withLineage(common.lineage());
        check(!ledger.binds(cut), "Old witness must not bind changed substrate");
        reject(() -> ledger.mineralSurfaceY(cut, 0, 0), "Stale mineral surface query");
        reject(() -> ledger.finalSurfaceY(cut, 0, 0), "Stale seasonal surface query");
        reject(() -> ledger.finalSurfaceY(dry, 2, 0), "Out-of-support query");
        var moved = common.hostPatch(new StagedMetrePatch.Bounds(0, -1, 3, 3), 9);
        check(!ledger.binds(moved), "Different support must not bind");
        var rebound = ledger.rebindDry(dry, cut, 9);
        check(rebound.binds(cut) && !rebound.binds(dry), "Explicit cut rebind must replace dry identity");
        if (field != null) {
            var foreign = environment(new AtomicReference<>(new GeologicalField(85, GeologicalField.Mode.SEDIMENTARY_STRUCTURE)), temperature).hostPatch(BOUNDS, 9);
            check(!ledger.binds(foreign), "Foreign geological source must not bind");
        }
        source.set(new GeologicalField(999, GeologicalField.Mode.SEDIMENTARY_STRUCTURE));
        check(ledger.binds(dry), "Mutable provider cannot change the environment's captured geological source");
        for (int z = -1; z <= 1; z++) for (int x = -1; x <= 1; x++) {
            check(Double.doubleToRawLongBits(ledger.mineralSurfaceY(dry, x, z)) == Double.doubleToRawLongBits(900d),
                    "Mineral surface remains independent of seasonal cover");
            double expected = field == null ? 900 : 901 + ledger.snowLayersAt(x, z) / 8d;
            if (field != null && ledger.snowLayersAt(x, z) == 0) expected = 900;
            check(Double.doubleToRawLongBits(ledger.finalSurfaceY(copy, x, z)) == Double.doubleToRawLongBits(expected),
                    "Final surface retains exact frozen seasonal geometry");
        }
    }
    public static void main(String[] args) {
        fixture(null, -20);
        for (var mode : GeologicalField.Mode.values()) for (double temperature : new double[]{-20, 6})
            fixture(new GeologicalField(84, mode), temperature);
        System.out.println("STAGED_MATERIAL_BINDING_OK checks=" + checks + " cached="
                + SpatialMetreMaterialLedger.bindingFingerprintEnabled() + " scientific_recipe_changed=false");
    }
}
