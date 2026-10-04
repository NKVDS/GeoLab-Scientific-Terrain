package com.geolab.worldgen.natural;

import com.geolab.worldgen.exhibit.ApprovedPlanProvider;
import com.geolab.worldgen.exhibit.ExhibitSelection;
import com.geolab.worldgen.exhibit.WorldRecipe;
import com.geolab.worldgen.extension.EffectBundle;
import com.geolab.worldgen.extension.ExtensionTypes.Cell;
import com.geolab.worldgen.extension.ExtensionTypes.Scale;
import com.geolab.worldgen.extension.ExtensionTypes.StateKey;
import com.geolab.worldgen.extension.ExtensionTypes.Support;
import com.geolab.worldgen.extension.ExtensionTypes.Epoch;
import com.geolab.worldgen.extension.ExtensionTypes.Id;
import com.geolab.worldgen.extension.PhysicalState;
import com.geolab.worldgen.metre.MetreErosionInventory;
import com.geolab.worldgen.metre.NativeMetreColumnSource;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Supplied synthetic parent fixture; not natural admission, closed hydrology or game chunks. */
public final class NativeEffectCompilerTest {
    private static int assertions;
    private static final Cell A = new Cell(0, 0), B = new Cell(1, 0);
    private static final Support SUPPORT = new Support(0, 0, 1, 0, Scale.COLUMN);
    private static final StagedMetrePatch.Bounds BOUNDS = new StagedMetrePatch.Bounds(0, 0, 2, 1);
    private static final Epoch EPOCH = new Epoch("native", 1);
    private static final String PARENT = "parent-a";

    private record Fixture(NativeEffectCompiler.ErosionWitness witness, PhysicalState baseline,
            SpatialMetreMaterialLedger materials, EffectBundle deposit,
            Map<String,NativeEffectCompiler.BodyBinding> bindings) {}

    public static void main(String[] args) {
        freezeAndIndependentStock();
        porousRealizationAndNativeColumns();
        subsequentNativeEpochRetainsOrigins();
        rejectedDepositsAreAtomic();
        roundingCannotCreateStock();
        unsupportedBaselineAndGeometry();
        System.out.println("NATIVE_EFFECT_COMPILER_OK assertions=" + assertions
                + " synthetic_parent=true approval_native_columns=true actual_chunks=false");
    }

    private static Fixture fixture() { return fixture(3, .35, 1); }
    private static Fixture fixture(int leftBulk, double porosity, int rightBulk) {
        PhysicalState baseline = bareState(Map.of());
        EffectBundle cut = effect("cut", List.of(delta(A, -2, 0), delta(B, -1, 0)), List.of(), List.of());
        var before = baseline.snapshot();
        var witness = NativeEffectCompiler.freezeErosion(PARENT, "fixture-recipe/1", baseline, cut, BOUNDS, 2);
        check(before.equals(baseline.snapshot()), "erosion freeze does not modify its baseline");
        return deposits(witness, baseline, leftBulk, porosity, rightBulk);
    }

    private static Fixture deposits(NativeEffectCompiler.ErosionWitness witness, PhysicalState baseline,
            int leftBulk, double porosity, int rightBulk) {
        var dry = witness.postCut(); var source = witness.source().resource();
        var clay = SpatialMetreMaterialLedger.sampleDeposit(dry, "clay-a", source, DepositMaterial.CLAY,
                porosity, (x, z) -> dry.stagedHeight(x, z) + (x == 0 ? leftBulk : 0), 2);
        var debits = new ArrayList<SpatialMetreMaterialLedger.DepositDebit>(); debits.add(clay);
        var bodies = new ArrayList<EffectBundle.MaterialBody>();
        var transfers = new ArrayList<EffectBundle.Transfer>();
        Map<String,NativeEffectCompiler.BodyBinding> bindings = new HashMap<>();
        var clayBody = body("clay-a", new Id("native:porous_clay"), Map.of(A, (double) leftBulk), porosity, .25, "measured-clay/1");
        bodies.add(clayBody); bindings.put("clay-a", binding(clayBody, DepositMaterial.CLAY));
        transfers.add(transfer(witness, clayBody, clay.solidCubicMetres()));
        if (rightBulk > 0) {
            var rock = SpatialMetreMaterialLedger.sampleDeposit(dry, "rock-b", source, DepositMaterial.ANDESITE,
                    0, (x, z) -> dry.stagedHeight(x, z) + (x == 1 ? rightBulk : 0), 2);
            debits.add(rock);
            var rockBody = body("rock-b", new Id("native:angular_rock"), Map.of(B, (double) rightBulk), 0, .1, "measured-rock/1");
            bodies.add(rockBody); bindings.put("rock-b", binding(rockBody, DepositMaterial.ANDESITE));
            transfers.add(transfer(witness, rockBody, rock.solidCubicMetres()));
        }
        var ledger = SpatialMetreMaterialLedger.forPatch(dry,
                List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone", "in-place-rock-not-stock", 2, 999999)), debits);
        var effect = effect("deposit", List.of(delta(A, 0, leftBulk), delta(B, 0, rightBulk)), bodies, transfers);
        return new Fixture(witness, baseline, ledger, effect, Map.copyOf(bindings));
    }

    private static void freezeAndIndependentStock() {
        Fixture f = fixture(); var w = f.witness();
        check(w.source().solidCubicMetres() == 3 && w.postCut().witness().removedCubicMetres() == 3,
                "actual integer removal, not deposit demand, supplies three solids");
        check(w.baseline().stagedHeight(0, 0) == 100 && w.postCut().stagedHeight(0, 0) == 98,
                "before and independently cut geometry remain available");
        check(w.sourceId().equals(w.source().resource().sourceId())
                && w.sourceId().endsWith(w.postCut().witness().patchFingerprint()), "resource and transport source bind exact patch");
        check(w.target().snapshot().inventory().equals(Map.of(w.sourceId(), 3.0)), "only measured cut mints target stock");
        check(f.materials().ledger().snapshot().sources().isEmpty(), "in-place observations never become mobilized stock");
        var smaller = fixture(1, 0, 0);
        check(smaller.witness().sourceId().equals(w.sourceId()) && smaller.witness().postCut().witness().equals(w.postCut().witness()),
                "deposit demand cannot resize or relabel the measured source");
        var changedRecipe = NativeEffectCompiler.freezeErosion(PARENT, "other-recipe", bareState(Map.of()),
                effect("cut", List.of(delta(A, -2, 0), delta(B, -1, 0)), List.of(), List.of()), BOUNDS, 2);
        check(!changedRecipe.sourceId().equals(w.sourceId()), "different recipes cannot share this transport source identity");
        var otherParent = NativeEffectCompiler.freezeErosion("parent-b", "fixture-recipe/1", bareState(Map.of()),
                new EffectBundle(List.of(delta(A, -2, 0), delta(B, -1, 0)), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                        SUPPORT, EPOCH, provenance("cut", "parent-b"), Set.of(StateKey.BASIN, StateKey.HYDROLOGY)), BOUNDS, 2);
        check(!otherParent.sourceId().equals(w.sourceId()), "different parents cannot share this source");
    }

    private static void porousRealizationAndNativeColumns() {
        Fixture f = fixture(); var w = f.witness(); var before = w.target().snapshot();
        var result = realize(f, f.deposit(), f.bindings());
        check(!before.equals(w.target().snapshot()) && w.target().snapshot().equals(result.after()), "successful deposit actually changes target");
        check(result.after().column(A).surface() == 101 && result.after().column(B).surface() == 100,
                "actual funded final tops include both nonoverlapping bodies");
        check(result.after().column(A).bedrockY() == 98 && result.after().column(A).sedimentThickness() == 3,
                "sediment deposition does not undo the frozen rock cut");
        check(result.after().materials().get("clay-a").equals(f.deposit().materialBodies().getFirst())
                && result.after().conductivity(A) == .25, "body identity and physical conductivity enter actual final state");
        check(result.after().inventory().equals(Map.of(w.sourceId(), 0.0)), "three integer solids spent, never refilled");
        double stored = result.after().materials().values().stream().mapToDouble(EffectBundle.MaterialBody::solidVolume).sum();
        check(Math.abs(stored + result.quantizationReserveSolid() - 3) < 1e-12
                && Math.abs(result.quantizationReserveSolid() - .05) < 1e-12,
                "porous solid storage plus explicitly unplaced rounding reserve conserves measured cut");
        check(result.after().appliedEvents().equals(Set.of("cut", "deposit")), "whole cut/deposit event set preserved");
        check(result.before().materialOrigins().isEmpty() && result.after().materialOrigins().equals(Map.of(
                "clay-a", Map.of(w.sourceId(), f.deposit().materialBodies().getFirst().solidVolume()),
                "rock-b", Map.of(w.sourceId(), 1.0))), "every final body retains exactly its stored porous solid source");
        check(result.after().basinSupports().equals(before.basinSupports())
                && result.after().dependencyInvalidations().equals(before.dependencyInvalidations())
                && result.after().invalidated(StateKey.BASIN, SUPPORT)
                && result.after().invalidated(StateKey.HYDROLOGY, SUPPORT), "deposit preserves unknown basin dependencies and stale water");
        check(w.target().copy().snapshot().equals(result.after()), "copy retains whole final state including body origins");
        check(result.materials().demand().equals(Map.of(w.source().resource(), 3L)), "native approval demand uses exact measured resource");
        Fixture repeated = fixture(); var again = realize(repeated, repeated.deposit(), repeated.bindings());
        check(result.finalFingerprint().equals(again.finalFingerprint()), "repeat supplied stage has canonical final identity");
        nativeColumns(f);
        var finalState = w.target().snapshot();
        rejected("consumed", () -> realize(f, f.deposit(), f.bindings()));
        check(finalState.equals(w.target().snapshot()), "replay cannot consume/refill stock or alter any final state");
    }

    private static void subsequentNativeEpochRetainsOrigins() {
        Fixture f = fixture(3, .35, 0); var prior = realize(f, f.deposit(), f.bindings());
        var target = f.witness().target(); var next = new Epoch("native-later", 2);
        var cut = new EffectBundle(List.of(delta(B, -2, 0)), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                SUPPORT, next, provenance("later-cut", PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY),
                EffectBundle.HydroCoverage.unknown(), List.of(new EffectBundle.BedrockCredit("later-stock",
                        Map.of(B, new EffectBundle.RockRemoval(99, 97)))), List.of());
        check(target.apply(cut), "actual next epoch cuts the current bare column and measures two new solids");
        var laterBody = body("later-body", new Id("native:angular_rock"), Map.of(B, 2.0), 0, .1, "later-measured-rock/1");
        var deposit = new EffectBundle(List.of(delta(B, 0, 2)), List.of(laterBody), List.of(
                new EffectBundle.Transfer(f.witness().sourceId(), laterBody.bodyId(), 1, 0, 1),
                new EffectBundle.Transfer("later-stock", laterBody.bodyId(), 1, 0, 1)), Map.of(), Map.of(), Set.of(),
                SUPPORT, next, provenance("later-deposit", PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        check(target.apply(deposit), "later body uses exact remaining old stock plus actual newly measured stock");
        var after = target.snapshot();
        check(after.materials().get("clay-a").equals(prior.after().materials().get("clay-a"))
                && after.materialOrigins().get("clay-a").equals(prior.after().materialOrigins().get("clay-a")),
                "next epoch preserves exact prior body identity and transport origins");
        check(after.materialOrigins().get("later-body").equals(Map.of(f.witness().sourceId(), 1.0, "later-stock", 1.0))
                && after.inventory().equals(Map.of(f.witness().sourceId(), 0.0, "later-stock", 1.0)),
                "later mixed-source body retains both origins without refilling or losing either inventory account");
        check(after.appliedEvents().equals(Set.of("cut", "deposit", "later-cut", "later-deposit"))
                && target.committedEffect("later-cut").epoch().equals(next)
                && target.committedEffect("later-deposit").epoch().equals(next), "actual consecutive native epoch preserves prior and new event identities");
        check(after.dependencyInvalidations().equals(prior.after().dependencyInvalidations())
                && after.basinSupports().equals(prior.after().basinSupports())
                && after.invalidated(StateKey.HYDROLOGY, SUPPORT), "successive geometry and bodies leave unknown water dependencies stale");
        check(!target.apply(cut) && !target.apply(deposit) && after.equals(target.snapshot()), "multi-epoch replay leaves every account and origin unchanged");
        var changed = new EffectBundle(List.of(delta(B, 0, 2)), List.of(laterBody), deposit.transportLedger(),
                Map.of(), Map.of(), Set.of(), SUPPORT, new Epoch("altered", 3), provenance("later-deposit", PARENT),
                Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        rejected("Changed replay", () -> target.apply(changed));
        check(after.equals(target.snapshot()), "changed epoch replay cannot replace committed history");
    }

    private static void nativeColumns(Fixture fixture) {
        var world = new WorldRecipe(1, 19, "native-effect-fixture", "deps", "criteria", "fixture-only", "supplied-parents",
                0, 256, 1, 1_000_000, 1000, List.of(new WorldRecipe.DomainSpec("synthetic-reader-fixture", 5)));
        var ids = world.accountingDomains().getFirst().planIds();
        List<NativeMetreColumnSource.Binding> bindings = new ArrayList<>();
        var w = fixture.witness();
        bindings.add(new NativeMetreColumnSource.Binding(ids.getFirst(), w.postCut(), null, fixture.materials(), List.of(w.source())));
        for (int i = 1; i < 5; i++) {
            var dry = StagedMetrePatch.sampleFinalDry((x, z) -> new StagedMetrePatch.DryColumn(100, 100),
                    "control/" + i, new StagedMetrePatch.Bounds(i * 10, 0, 2, 1), 2);
            bindings.add(new NativeMetreColumnSource.Binding(ids.get(i), dry));
        }
        Map<String,List<ExhibitSelection.Candidate>> pools = new HashMap<>(); Map<String,String> witnesses = new HashMap<>();
        for (int i = 0; i < 5; i++) {
            var binding = bindings.get(i); Set<String> relations = new java.util.HashSet<>(Set.of(binding.dry().geometryRelation()));
            if (i == 0) {
                relations.add(fixture.materials().geometryRelation());
                fixture.materials().deposits().forEach(debit -> relations.add(debit.geometryRelation()));
            }
            var outcome = new ExhibitSelection.Outcome(world.selectionRecipe().fingerprint(), i < 2, "fixture-only",
                    i < 2 ? "fixture-witness/" + i : null, i == 0 ? fixture.materials().demand() : Map.of(), relations);
            pools.put(binding.planId(), List.of(new ExhibitSelection.Candidate("candidate/" + i, binding.planId(), outcome, Set.of())));
            witnesses.put(binding.planId(), binding.dry().witness().toString());
        }
        var contract = world.selectionContract(pools, new MetreErosionInventory(List.of(w.source())).supplies(), 1);
        var provider = ApprovedPlanProvider.approve(world, contract, "fixture-only", witnesses);
        var reader = NativeMetreColumnSource.bind(world, contract, provider, bindings);
        for (int x = 0; x < 2; x++) {
            var column = reader.column(x, 0);
            check(column.surfaceY() == w.target().snapshot().column(new Cell(x, 0)).surface(), "native approved top matches executed extension final surface");
            check(column.deposits().equals(fixture.materials().layersAt(x, 0)), "native consumer receives exact funded intervals");
            check(column.deposits().getFirst().material() == (x == 0 ? DepositMaterial.CLAY : DepositMaterial.ANDESITE),
                    "explicit semantic-to-vanilla proxies reach native columns");
            check(column.density(column.solidTopY()) > 0 && column.density(column.solidTopY() + 1) < 0,
                    "native occupancy includes funded top but not air above");
        }
    }

    private static void rejectedDepositsAreAtomic() {
        Fixture f = fixture(); var original = f.deposit();
        atomic(f, "geometry", effect("deposit", List.of(delta(A, 0, 4), delta(B, 0, 1)), original.materialBodies(), original.transportLedger()), f.bindings());
        var clay = original.materialBodies().getFirst();
        for (var wrong : List.of(body("wrong-body", clay.semanticMaterial(), clay.thickness(), clay.porosity(), clay.conductivity(), clay.physicalBasis()),
                body(clay.bodyId(), new Id("native:wrong_semantic"), clay.thickness(), clay.porosity(), clay.conductivity(), clay.physicalBasis()),
                body(clay.bodyId(), clay.semanticMaterial(), clay.thickness(), .34, clay.conductivity(), clay.physicalBasis()),
                body(clay.bodyId(), clay.semanticMaterial(), clay.thickness(), clay.porosity(), .5, clay.physicalBasis()),
                body(clay.bodyId(), clay.semanticMaterial(), clay.thickness(), clay.porosity(), clay.conductivity(), "foreign-basis"))) {
            atomic(f, "Body identity", effect("deposit", original.geometryDelta(), List.of(wrong, original.materialBodies().get(1)), original.transportLedger()), f.bindings());
        }
        var wrongSupport = new EffectBundle.MaterialBody(clay.bodyId(), clay.semanticMaterial(), new Support(0, 0, 0, 0, Scale.COLUMN),
                clay.thickness(), clay.porosity(), clay.conductivity(), clay.physicalBasis());
        atomic(f, "Body identity", effect("deposit", original.geometryDelta(), List.of(wrongSupport, original.materialBodies().get(1)), original.transportLedger()), f.bindings());
        var wrongThickness = body(clay.bodyId(), clay.semanticMaterial(), Map.of(A, 2.0), clay.porosity(), clay.conductivity(), clay.physicalBasis());
        atomic(f, "bulk geometry", effect("deposit", original.geometryDelta(), List.of(wrongThickness, original.materialBodies().get(1)), original.transportLedger()), f.bindings());
        var firstTransfer = original.transportLedger().getFirst();
        for (String foreignSource : List.of("invented-stock", f.witness().source().id())) {
            var wrong = new EffectBundle.Transfer(foreignSource, firstTransfer.materialBodyId(), firstTransfer.inputSolidVolume(),
                    firstTransfer.outputSolidVolume(), firstTransfer.storageSolidVolume());
            atomic(f, "Foreign", effect("deposit", original.geometryDelta(), original.materialBodies(), List.of(wrong, original.transportLedger().get(1))), f.bindings());
        }
        var wrongBodyTransfer = new EffectBundle.Transfer(firstTransfer.sourceId(), "foreign-body", 2, .05, 1.95);
        atomic(f, "Foreign", effect("deposit", original.geometryDelta(), original.materialBodies(), List.of(wrongBodyTransfer, original.transportLedger().get(1))), f.bindings());
        var missing = new HashMap<>(f.bindings()); missing.remove("rock-b");
        atomic(f, "Body identity", original, missing);
        var wrongProxy = new HashMap<>(f.bindings()); wrongProxy.put("clay-a", binding(clay, DepositMaterial.COBBLESTONE));
        atomic(f, "Body identity", original, wrongProxy);
        var before = f.witness().target().snapshot();
        rejected("owned parent", () -> NativeEffectCompiler.realize(f.witness(), f.witness().target().copy(), original, f.materials(), f.bindings()));
        check(before.equals(f.witness().target().snapshot()), "copied target does not get a second spending account");
        var foreignTarget = new PhysicalState(before.columns(), Map.of("foreign-credit", 1000.0), Map.of());
        rejected("owned parent", () -> NativeEffectCompiler.realize(f.witness(), foreignTarget, original, f.materials(), f.bindings()));
        check(foreignTarget.snapshot().inventory().equals(Map.of("foreign-credit", 1000.0)), "foreign inventory is not consumed or legitimized");
        var stacked = body("clay-a", clay.semanticMaterial(), Map.of(A, 3.0, B, 1.0), clay.porosity(), clay.conductivity(), clay.physicalBasis());
        atomic(f, "bulk geometry", effect("deposit", original.geometryDelta(), List.of(stacked, original.materialBodies().get(1)), original.transportLedger()), f.bindings());
        var baseline = bareState(Map.of());
        rejected("external inventory", () -> NativeEffectCompiler.freezeErosion(PARENT, bareState(Map.of("free-credit", 999.0)),
                effect("cut", List.of(delta(A, -2, 0)), List.of(), List.of()), BOUNDS));
        var voidEffect = effect("void", List.of(new EffectBundle.ColumnDelta(A, -1, 0, List.of(new EffectBundle.Span(98, 99)))), List.of(), List.of());
        rejected("void", () -> NativeEffectCompiler.freezeErosion(PARENT, baseline, voidEffect, BOUNDS));
        var finalState = f.witness().target().snapshot();
        f.witness().target().apply(effect("foreign-event", List.of(), List.of(), List.of()));
        var changed = f.witness().target().snapshot();
        rejected("entire frozen", () -> realize(f, original, f.bindings()));
        check(changed.equals(f.witness().target().snapshot()) && !finalState.equals(changed), "foreign events block, rather than hide, altered target");
    }

    private static void roundingCannotCreateStock() {
        Fixture f = fixture(3, .35, 0); var clay = f.deposit().materialBodies().getFirst();
        check(f.materials().demand().get(f.witness().source().resource()) == 2 && Math.abs(clay.solidVolume() - 1.95) < 1e-12,
                "current porosity contract rounds 1.95 solid up to two");
        var fractional = new EffectBundle.Transfer(f.witness().sourceId(), "clay-a", clay.solidVolume(), 0, clay.solidVolume());
        atomic(f, "exact rounded", effect("deposit", f.deposit().geometryDelta(), f.deposit().materialBodies(), List.of(fractional)), f.bindings());
        var overspend = fixture(5, .35, 0);
        atomic(overspend, "exceeds measured", overspend.deposit(), overspend.bindings());
        var huge = deposits(f.witness(), f.baseline(), 10, 0, 0);
        check(huge.witness().source().solidCubicMetres() == 3, "requested huge body never manufactures additional credit");
        atomic(huge, "exceeds measured", huge.deposit(), huge.bindings());
        var valid = realize(f, f.deposit(), f.bindings());
        check(valid.after().inventory().get(f.witness().sourceId()) == 1,
                "rounded debit reduces genuine stock by exactly two, keeping only actual remainder");
        var source = new ExhibitSelection.Resource("foreign-unmeasured", ExhibitSelection.Unit.SOLID_ROCK_VOLUME);
        Fixture foreign = fixture(); var dry = foreign.witness().postCut();
        var debit = SpatialMetreMaterialLedger.sampleDeposit(dry, "clay-a", source, DepositMaterial.CLAY, .35,
                (x, z) -> dry.stagedHeight(x, z) + (x == 0 ? 3 : 0), 2);
        var ledger = SpatialMetreMaterialLedger.forPatch(dry,
                List.of(new SpatialMetreMaterialLedger.Entry("minecraft:stone", "material-observation", 2, 9999999)), List.of(debit));
        var before = foreign.witness().target().snapshot();
        rejected("unmeasured", () -> NativeEffectCompiler.realize(foreign.witness(), foreign.witness().target(), foreign.deposit(), ledger, foreign.bindings()));
        check(before.equals(foreign.witness().target().snapshot()), "foreign ledger source cannot top up measured stock");
        var wrongDry = fixture();
        var other = NativeEffectCompiler.freezeErosion(PARENT, "different-native-recipe", bareState(Map.of()),
                effect("cut", List.of(delta(A, -2, 0), delta(B, -1, 0)), List.of(), List.of()), BOUNDS, 2);
        var otherLedger = deposits(other, bareState(Map.of()), 3, .35, 1).materials();
        var unchanged = wrongDry.witness().target().snapshot();
        rejected("another dry witness", () -> NativeEffectCompiler.realize(wrongDry.witness(), wrongDry.witness().target(),
                wrongDry.deposit(), otherLedger, wrongDry.bindings()));
        check(unchanged.equals(wrongDry.witness().target().snapshot()), "foreign dry/recipe witness leaves entire target unchanged");
    }

    private static void unsupportedBaselineAndGeometry() {
        var cut = effect("cut", List.of(delta(A, -1, 0)), List.of(), List.of());
        rejected("integer rock", () -> NativeEffectCompiler.freezeErosion(PARENT, bareState(Map.of()),
                effect("dust", List.of(delta(A, -.1, 0)), List.of(), List.of()), BOUNDS));
        var fractional = new PhysicalState(Map.of(A, new PhysicalState.Column(100.05, 0, List.of()),
                B, new PhysicalState.Column(100, 0, List.of())), Map.of(), Map.of());
        rejected("integer bare", () -> NativeEffectCompiler.freezeErosion(PARENT, fractional,
                effect("cross-integer", List.of(delta(A, -.1, 0)), List.of(), List.of()), BOUNDS));
        var sediment = new PhysicalState(Map.of(A, new PhysicalState.Column(100, 2, List.of()),
                B, new PhysicalState.Column(100, 0, List.of())), Map.of(), Map.of());
        rejected("integer bare", () -> NativeEffectCompiler.freezeErosion(PARENT, sediment, cut, BOUNDS));
        rejected("integer rock", () -> NativeEffectCompiler.freezeErosion(PARENT, bareState(Map.of()),
                effect("remove-sediment", List.of(delta(A, -1, -1)), List.of(), List.of()), BOUNDS));
        rejected("sampling budget", () -> NativeEffectCompiler.freezeErosion(PARENT, bareState(Map.of()), cut, BOUNDS, 1));
        rejected("fully supplied", () -> NativeEffectCompiler.freezeErosion(PARENT,
                new PhysicalState(Map.of(A, new PhysicalState.Column(100, 0, List.of())), Map.of(), Map.of()), cut, BOUNDS));
        rejected("foreign parent", () -> NativeEffectCompiler.freezeErosion("unrelated-parent", bareState(Map.of()), cut, BOUNDS));
        rejected("no stock", () -> NativeEffectCompiler.freezeErosion(PARENT, bareState(Map.of()),
                effect("no-cut", List.of(delta(A, 0, 0)), List.of(), List.of()), BOUNDS));
        var voidBaseline = new PhysicalState(Map.of(A, new PhysicalState.Column(100, 0, List.of(new EffectBundle.Span(90, 91))),
                B, new PhysicalState.Column(100, 0, List.of())), Map.of(), Map.of());
        rejected("integer bare", () -> NativeEffectCompiler.freezeErosion(PARENT, voidBaseline, cut, BOUNDS));
        var wetCut = new EffectBundle(cut.geometryDelta(), List.of(), List.of(),
                Map.of("basin", new EffectBundle.BasinHydro(98, 1, 99, .1, true)), Map.of(), Set.of(), SUPPORT, EPOCH,
                provenance("wet-cut", PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        rejected("hydro/topology", () -> NativeEffectCompiler.freezeErosion(PARENT, bareState(Map.of()), wetCut, BOUNDS));
        var creditBaseline = bareState(Map.of()); var unchangedCreditBaseline = creditBaseline.snapshot();
        var creditCut = new EffectBundle(cut.geometryDelta(), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                SUPPORT, EPOCH, provenance("credit-cut", PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY),
                EffectBundle.HydroCoverage.unknown(), List.of(new EffectBundle.BedrockCredit("second-cut-account",
                        Map.of(A, new EffectBundle.RockRemoval(100, 99)))), List.of());
        rejected("measured-credit", () -> NativeEffectCompiler.freezeErosion(PARENT, creditBaseline, creditCut, BOUNDS));
        check(unchangedCreditBaseline.equals(creditBaseline.snapshot()), "joint credit cannot silently mint a second bridge source or mutate baseline");
        Fixture f = fixture(); var deposition = f.deposit();
        var unexpectedEdit = new EffectBundle(deposition.geometryDelta(), deposition.materialBodies(), deposition.transportLedger(),
                Map.of(), Map.of(), Set.of(), SUPPORT, EPOCH, provenance("edited-deposit", PARENT),
                Set.of(StateKey.BASIN, StateKey.HYDROLOGY), EffectBundle.HydroCoverage.unknown(), List.of(),
                List.of(new EffectBundle.MaterialEdit(body("foreign-prior-body", new Id("native:porous_clay"),
                        Map.of(A, 1.0), .35, .25, "foreign-basis"), null, Map.of("foreign-source", .65))));
        atomic(f, "material-edit", unexpectedEdit, f.bindings());
        var topology = new EffectBundle(deposition.geometryDelta(), deposition.materialBodies(), deposition.transportLedger(),
                Map.of(), Map.of(A, "basin"), Set.of("unproven-parent-port"), SUPPORT, EPOCH,
                provenance("topology-deposit", PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        atomic(f, "hydro/topology", topology, f.bindings());
        var changedEpoch = new EffectBundle(deposition.geometryDelta(), deposition.materialBodies(), deposition.transportLedger(),
                Map.of(), Map.of(), Set.of(), SUPPORT, new Epoch("foreign-stage", 2), provenance("deposit", PARENT),
                Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        atomic(f, "epoch", changedEpoch, f.bindings());
        var replayCut = new EffectBundle(deposition.geometryDelta(), deposition.materialBodies(), deposition.transportLedger(),
                Map.of(), Map.of(), Set.of(), SUPPORT, EPOCH, provenance("cut", PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
        atomic(f, "event", replayCut, f.bindings());
    }

    private static NativeEffectCompiler.Realization realize(Fixture f, EffectBundle effect, Map<String,NativeEffectCompiler.BodyBinding> bindings) {
        return NativeEffectCompiler.realize(f.witness(), f.witness().target(), effect, f.materials(), bindings);
    }
    private static NativeEffectCompiler.BodyBinding binding(EffectBundle.MaterialBody body, DepositMaterial proxy) {
        return new NativeEffectCompiler.BodyBinding(body.bodyId(), body.semanticMaterial(), proxy, body.porosity(), body.conductivity(), body.physicalBasis());
    }
    private static EffectBundle.MaterialBody body(String id, Id material, Map<Cell,Double> thickness, double porosity, double conductivity, String basis) {
        return new EffectBundle.MaterialBody(id, material, SUPPORT, thickness, porosity, conductivity, basis);
    }
    private static EffectBundle.Transfer transfer(NativeEffectCompiler.ErosionWitness witness, EffectBundle.MaterialBody body, long debit) {
        return new EffectBundle.Transfer(witness.sourceId(), body.bodyId(), debit, debit - body.solidVolume(), body.solidVolume());
    }
    private static PhysicalState bareState(Map<String,Double> inventory) {
        return new PhysicalState(Map.of(A, new PhysicalState.Column(100, 0, List.of()),
                B, new PhysicalState.Column(100, 0, List.of())), inventory, Map.of());
    }
    private static EffectBundle.ColumnDelta delta(Cell cell, double rock, double sediment) {
        return new EffectBundle.ColumnDelta(cell, rock, sediment, List.of());
    }
    private static EffectBundle.Provenance provenance(String event, String parent) {
        return new EffectBundle.Provenance(event, new Id("native:module"), "1", new Id("native:operator"), "1", parent, List.of("native-test"));
    }
    private static EffectBundle effect(String event, List<EffectBundle.ColumnDelta> geometry,
            List<EffectBundle.MaterialBody> bodies, List<EffectBundle.Transfer> transfers) {
        return new EffectBundle(geometry, bodies, transfers, Map.of(), Map.of(), Set.of(), SUPPORT, EPOCH,
                provenance(event, PARENT), Set.of(StateKey.BASIN, StateKey.HYDROLOGY));
    }
    private static void atomic(Fixture f, String detail, EffectBundle effect, Map<String,NativeEffectCompiler.BodyBinding> bindings) {
        var before = f.witness().target().snapshot(); rejected(detail, () -> realize(f, effect, bindings));
        check(before.equals(f.witness().target().snapshot()), "failure preserves entire target: " + detail);
    }
    private static void rejected(String detail, Runnable action) {
        assertions++;
        try { action.run(); throw new AssertionError("Expected rejection: " + detail); }
        catch (IllegalArgumentException | IllegalStateException expected) {
            if (expected.getMessage() == null || !expected.getMessage().contains(detail))
                throw new AssertionError("Expected " + detail + ", got " + expected, expected);
        }
    }
    private static void check(boolean value, String message) { assertions++; if (!value) throw new AssertionError(message); }
}
