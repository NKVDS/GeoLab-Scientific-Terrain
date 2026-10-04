package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.EffectBundle.*;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/** Pure-model transaction fixtures; not a Minecraft runtime or scientific calibration test. */
public final class JointPhysicalStateTest {
    private static final Cell A = new Cell(0, 0), B = new Cell(1, 0);
    private static final Support SUPPORT = new Support(0, 0, 1, 0, Scale.FEATURE);
    private static final Id TILL = new Id("test:till");
    private static final Epoch EPOCH = new Epoch("joint-stage", 1);
    private static final Set<StateKey> STALE = Set.of(StateKey.BASIN, StateKey.HYDROLOGY);
    private static int assertions;

    public static void main(String[] args) {
        measuredWholeVoxelsAndCompatibility();
        fundedDepositsAndOrigins();
        transferLossIsNotBodyStock();
        reworkAndCompactionConserveStock();
        materialMoveAndFullRemoval();
        deeperCutsAndHistoricalRemoval();
        creditRejectionsAreAtomic();
        materialAndTransportRejectionsAreAtomic();
        replayCapabilitiesCopiesAndHydrology();
        System.out.println("JointPhysicalStateTest assertions=" + assertions);
    }

    private static PhysicalState bare() {
        return new PhysicalState(Map.of(A, new PhysicalState.Column(10, 0, List.of()),
                B, new PhysicalState.Column(10, 0, List.of())), Map.of(), Map.of());
    }

    private static MaterialBody body(String id, Map<Cell,Double> thickness, double porosity) {
        return new MaterialBody(id, TILL, SUPPORT, thickness, porosity, .2, "measured-fixture/1");
    }

    private static ColumnDelta delta(Cell cell, double rock, double sediment) {
        return new ColumnDelta(cell, rock, sediment, List.of());
    }

    private static Provenance provenance(String event) {
        return new Provenance(event, new Id("test:joint"), "1", new Id("test:joint_op"), "1",
                "joint-parent", List.of("direct-column-and-transfer-evidence"));
    }

    private static EffectBundle effect(String event, List<ColumnDelta> geometry, List<MaterialBody> bodies,
            List<Transfer> transfers, List<BedrockCredit> credits, List<MaterialEdit> edits) {
        return new EffectBundle(geometry, bodies, transfers, Map.of(), Map.of(), Set.of(), SUPPORT, EPOCH,
                provenance(event), STALE, HydroCoverage.affected(Set.of("basin/A")), credits, edits);
    }

    private static BedrockCredit credit(String source, Cell cell, double before, double after) {
        return new BedrockCredit(source, Map.of(cell, new RockRemoval(before, after)));
    }

    private static EffectBundle cut(String event, String source, Cell cell, double before, double after) {
        return effect(event, List.of(delta(cell, after - before, 0)), List.of(), List.of(),
                List.of(credit(source, cell, before, after)), List.of());
    }

    private static PhysicalState deposited() {
        PhysicalState state = bare();
        state.apply(effect("initial-cut", List.of(delta(A, -4, 0), delta(B, -6, 0)), List.of(), List.of(),
                List.of(credit("rock/A", A, 10, 6), credit("rock/B", B, 10, 4)), List.of()));
        MaterialBody first = body("body/first", Map.of(A, 10.0), .5);
        MaterialBody second = body("body/second", Map.of(A, 2.0), .5);
        state.apply(effect("two-deposits", List.of(delta(A, 0, 12)), List.of(first, second), List.of(
                new Transfer("rock/A", first.bodyId(), 2, 0, 2),
                new Transfer("rock/B", first.bodyId(), 3, 0, 3),
                new Transfer("rock/A", second.bodyId(), 1, 0, 1)), List.of(), List.of()));
        return state;
    }

    private static void measuredWholeVoxelsAndCompatibility() {
        PhysicalState fractional = new PhysicalState(Map.of(A, new PhysicalState.Column(10.9, 0, List.of()),
                B, new PhysicalState.Column(10, 0, List.of())), Map.of(), Map.of());
        fractional.apply(cut("fractional-cut", "measured/fractional", A, 10.9, 8.2));
        check(fractional.snapshot().inventory().equals(Map.of("measured/fractional", 2.0)),
                "credits independently counted floor(before)-floor(after) whole voxels");
        PhysicalState legacy = bare();
        EffectBundle ten = new EffectBundle(List.of(delta(A, -2, 0)), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                SUPPORT, EPOCH, provenance("legacy-cut"), STALE);
        check(ten.bedrockCredits().isEmpty() && ten.materialEdits().isEmpty(), "ten-argument constructor defaults new fields");
        legacy.apply(ten);
        check(legacy.snapshot().column(A).bedrockY() == 8 && legacy.snapshot().inventory().isEmpty(),
                "legacy geometry-only cut remains unfunded");
        EffectBundle eleven = new EffectBundle(List.of(), List.of(), List.of(), Map.of(), Map.of(), Set.of(), SUPPORT,
                EPOCH, provenance("legacy-empty"), Set.of(), HydroCoverage.unknown());
        check(eleven.bedrockCredits().isEmpty() && eleven.materialEdits().isEmpty(), "eleven-argument constructor defaults new fields");
        var snap = legacy.snapshot();
        var compatible = new PhysicalState.Snapshot(snap.columns(), snap.inventory(), snap.materials(), snap.basins(),
                snap.drainage(), snap.affectedParentPorts(), snap.invalidations(), snap.appliedEvents(),
                snap.dependencyInvalidations(), snap.basinSupports());
        check(compatible.materialOrigins().isEmpty(), "old Snapshot constructor remains available");
    }

    private static void fundedDepositsAndOrigins() {
        var snap = deposited().snapshot();
        check(snap.materials().size() == 2 && snap.column(A).sedimentThickness() == 12,
                "two separately funded bodies may occupy the same cell");
        check(snap.inventory().equals(Map.of("rock/A", 1.0, "rock/B", 3.0)), "both transfers debit measured origins once");
        check(snap.materialOrigins().get("body/first").equals(Map.of("rock/A", 2.0, "rock/B", 3.0)),
                "body records both linked Transfer storage contributions");
        check(snap.materialOrigins().get("body/second").equals(Map.of("rock/A", 1.0)), "second body owns only its stored solid");
        expect(UnsupportedOperationException.class, () -> snap.materialOrigins().get("body/first").put("alias", 1.0),
                "snapshot origins are deeply immutable");
        expect(UnsupportedOperationException.class, () -> snap.materialOrigins().put("alias", Map.of()),
                "snapshot origin index is immutable");
    }

    private static void reworkAndCompactionConserveStock() {
        PhysicalState reworked = deposited();
        MaterialBody original = reworked.snapshot().materials().get("body/first");
        MaterialBody retained = body(original.bodyId(), Map.of(A, 8.0), .5);
        reworked.apply(effect("rework", List.of(delta(A, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, retained, Map.of("rock/A", .4, "rock/B", .6)))));
        var after = reworked.snapshot();
        check(after.materials().get(original.bodyId()).equals(retained) && after.column(A).sedimentThickness() == 10,
                "evidenced rework replaces the old body and exact bulk geometry");
        check(close(after.materialOrigins().get(original.bodyId()).get("rock/A"), 1.6)
                && close(after.materialOrigins().get(original.bodyId()).get("rock/B"), 2.4),
                "proportional release preserves each remaining measured origin");
        check(close(after.inventory().get("rock/A"), 1.4) && close(after.inventory().get("rock/B"), 3.6),
                "released stock returns only to its actual source accounts");

        PhysicalState compacted = deposited(); var before = compacted.snapshot();
        MaterialBody compact = body(original.bodyId(), Map.of(A, 5.0), 0);
        compacted.apply(effect("compaction", List.of(delta(A, 0, -5)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, compact, Map.of()))));
        var compactAfter = compacted.snapshot();
        check(compact.solidVolume() == original.solidVolume() && compactAfter.column(A).sedimentThickness() == 7,
                "compaction changes bulk thickness but fixes solid stock");
        check(compactAfter.inventory().equals(before.inventory()) && compactAfter.materialOrigins().equals(before.materialOrigins()),
                "compaction neither mints rock nor changes stored source ownership");
        check(compactAfter.invalidated(StateKey.HYDROLOGY, "basin/A", SUPPORT), "compaction invalidates dependent hydrology");

        PhysicalState explicit = deposited();
        explicit.apply(effect("explicit-release", List.of(delta(A, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, retained, Map.of("rock/A", 1.0)))));
        check(explicit.snapshot().materialOrigins().get(original.bodyId()).equals(Map.of("rock/A", 1.0, "rock/B", 3.0)),
                "explicit release allocation is validated against each origin rather than inventing proportional stock");
    }

    private static void transferLossIsNotBodyStock() {
        PhysicalState state = bare();
        state.apply(cut("loss-cut", "rock/loss", A, 10, 6));
        MaterialBody stored = body("body/loss", Map.of(B, 6.0), .5);
        state.apply(effect("loss-deposit", List.of(delta(B, 0, 6)), List.of(stored),
                List.of(new Transfer("rock/loss", stored.bodyId(), 4, 1, 3)), List.of(), List.of()));
        check(state.snapshot().materialOrigins().get(stored.bodyId()).equals(Map.of("rock/loss", 3.0)),
                "input/export difference is never attributed to stored body stock");
        state.apply(effect("loss-remove", List.of(delta(B, 0, -6)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(stored, null, Map.of("rock/loss", 3.0)))));
        check(state.snapshot().inventory().get("rock/loss") == 3,
                "old-body removal cannot recover previously unstored transfer loss");
    }

    private static void materialMoveAndFullRemoval() {
        PhysicalState moved = deposited(); var before = moved.snapshot();
        MaterialBody original = before.materials().get("body/first");
        MaterialBody elsewhere = body(original.bodyId(), Map.of(B, 10.0), .5);
        moved.apply(effect("move", List.of(delta(A, 0, -10), delta(B, 0, 10)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, elsewhere, Map.of()))));
        var after = moved.snapshot();
        check(after.column(A).sedimentThickness() == 2 && after.column(B).sedimentThickness() == 10,
                "old material can move between cells with exact signed sediment geometry");
        check(after.inventory().equals(before.inventory()) && after.materialOrigins().equals(before.materialOrigins()),
                "material move creates no rock credit or new origin");

        PhysicalState removed = deposited();
        removed.apply(effect("full-removal", List.of(delta(A, 0, -10)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, null, Map.of("rock/A", 2.0, "rock/B", 3.0)))));
        check(!removed.snapshot().materials().containsKey(original.bodyId())
                && !removed.snapshot().materialOrigins().containsKey(original.bodyId()), "full removal deletes body and origins together");
        check(removed.snapshot().inventory().equals(Map.of("rock/A", 3.0, "rock/B", 6.0)),
                "full removal releases every actual source contribution");
        rejectAtomic(removed, () -> cut("covered-cut", "rock/covered", A, 6, 4), "cannot cut bedrock beneath remaining sediment");
        MaterialBody second = removed.snapshot().materials().get("body/second");
        removed.apply(effect("remove-second", List.of(delta(A, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(second, null, Map.of("rock/A", 1.0)))));
        removed.apply(cut("fresh-deeper-cut", "rock/deeper", A, 6, 3));
        check(removed.snapshot().inventory().get("rock/deeper") == 3 && removed.snapshot().column(A).bedrockY() == 3,
                "genuine deeper bare-rock cut receives a new measured origin");

        PhysicalState redistributed = deposited();
        MaterialBody newBody = body("body/mobilized", Map.of(B, 4.0), .5);
        MaterialBody retained = body(original.bodyId(), Map.of(A, 6.0), .5);
        redistributed.apply(effect("release-and-deposit", List.of(delta(A, 0, -4), delta(B, 0, 4)), List.of(newBody),
                List.of(new Transfer("rock/A", newBody.bodyId(), 2, 0, 2)), List.of(),
                List.of(new MaterialEdit(original, retained, Map.of("rock/A", 2.0)))));
        check(redistributed.snapshot().materialOrigins().get(newBody.bodyId()).equals(Map.of("rock/A", 2.0)),
                "a separately funded new body can reuse released solid without rock credit");
    }

    private static void deeperCutsAndHistoricalRemoval() {
        PhysicalState state = bare();
        state.apply(cut("cut-one", "rock/one", A, 10, 7));
        state.apply(cut("cut-two", "rock/two", A, 7, 5));
        check(state.snapshot().inventory().equals(Map.of("rock/one", 3.0, "rock/two", 2.0)),
                "adjacent deeper cuts are independently measured once");
        rejectAtomic(state, () -> cut("repeat-old", "rock/old-alias", A, 10, 7), "prior removal is not current column evidence");
        rejectAtomic(state, () -> cut("source-alias", "rock/one", A, 5, 4), "new cut cannot alias an existing source");
        state.apply(effect("uplift", List.of(delta(A, 5, 0)), List.of(), List.of(), List.of(), List.of()));
        rejectAtomic(state, () -> cut("recredit-uplift", "rock/recredit", A, 10, 7),
                "uplift does not make historically removed voxels creditable again");
        PhysicalState legacy = bare();
        legacy.apply(effect("legacy-removal", List.of(delta(A, -2, 0)), List.of(), List.of(), List.of(), List.of()));
        legacy.apply(effect("legacy-uplift", List.of(delta(A, 2, 0)), List.of(), List.of(), List.of(), List.of()));
        rejectAtomic(legacy, () -> cut("legacy-recredit", "rock/legacy-alias", A, 10, 8),
                "legacy uncredited removals cannot later be recredited through uplift");
    }

    private static void creditRejectionsAreAtomic() {
        PhysicalState state = bare();
        rejectAtomic(state, () -> effect("no-cut", List.of(), List.of(), List.of(),
                List.of(credit("rock/no-cut", A, 10, 9)), List.of()), "credit requires actual geometry cut");
        rejectAtomic(state, () -> effect("wrong-after", List.of(delta(A, -1, 0)), List.of(), List.of(),
                List.of(credit("rock/wrong-after", A, 10, 8)), List.of()), "after height must exactly match geometry");
        rejectAtomic(state, () -> effect("wrong-before", List.of(delta(A, -1, 0)), List.of(), List.of(),
                List.of(credit("rock/wrong-before", A, Math.nextUp(10.0), 9)), List.of()), "before height must exactly match current column");
        rejectAtomic(state, () -> effect("overlap-accounts", List.of(delta(A, -1, 0)), List.of(), List.of(),
                List.of(credit("rock/first", A, 10, 9), credit("rock/second", A, 10, 9)), List.of()),
                "credit accounts cannot overlap column removals");
        rejectAtomic(state, () -> effect("duplicate-source", List.of(delta(A, -1, 0), delta(B, -1, 0)), List.of(), List.of(),
                List.of(credit("rock/same", A, 10, 9), credit("rock/same", B, 10, 9)), List.of()), "credit sources cannot be repeated");
        rejectAtomic(state, () -> effect("new-void", List.of(new ColumnDelta(A, -2, 0, List.of(new Span(3, 4)))),
                List.of(), List.of(), List.of(credit("rock/void", A, 10, 8)), List.of()), "covered credit delta cannot add voids");
        PhysicalState cave = new PhysicalState(Map.of(A, new PhysicalState.Column(10, 0, List.of(new Span(8, 9))),
                B, new PhysicalState.Column(10, 0, List.of())), Map.of(), Map.of());
        rejectAtomic(cave, () -> cut("existing-void", "rock/void", A, 10, 8), "credited voxels cannot contain an existing void");
        PhysicalState fractional = new PhysicalState(Map.of(A, new PhysicalState.Column(10.9, 0, List.of()),
                B, new PhysicalState.Column(10, 0, List.of())), Map.of(), Map.of());
        rejectAtomic(fractional, () -> cut("sub-voxel", "rock/tiny", A, 10.9, 10.1), "sub-voxel cut cannot claim whole-voxel stock");
        PhysicalState enormous = new PhysicalState(Map.of(A, new PhysicalState.Column(0x1.0p63, 0, List.of())), Map.of(), Map.of());
        rejectAtomic(enormous, () -> cut("overflow-height", "rock/overflow", A, 0x1.0p63, 0), "voxel heights cannot overflow long range");
        PhysicalState inexact = new PhysicalState(Map.of(A, new PhysicalState.Column(0x1.0p54, 0, List.of())), Map.of(), Map.of());
        rejectAtomic(inexact, () -> cut("overflow-exact-volume", "rock/inexact", A, 0x1.0p54, 0),
                "stock exceeding exact double-integer volume is rejected");
    }

    private static void materialAndTransportRejectionsAreAtomic() {
        PhysicalState state = deposited(); MaterialBody original = state.snapshot().materials().get("body/first");
        MaterialBody reduced = body(original.bodyId(), Map.of(A, 8.0), .5);
        rejectAtomic(state, () -> effect("stale-edit", List.of(delta(A, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(body(original.bodyId(), Map.of(A, 9.0), .5), reduced, Map.of("rock/A", .5)))),
                "expected body binds exact existing equality");
        rejectAtomic(state, () -> effect("release-alias", List.of(delta(A, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, reduced, Map.of("alias/source", 1.0)))), "release cannot change origin identity");
        rejectAtomic(state, () -> effect("release-overspend", List.of(delta(A, 0, -6)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, body(original.bodyId(), Map.of(A, 4.0), .5), Map.of("rock/A", 3.0)))),
                "body cannot release more than its source contribution");
        rejectAtomic(state, () -> effect("unbalanced-edit", List.of(delta(A, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, reduced, Map.of("rock/A", 2.0)))), "old solid equals remaining solid plus release");
        rejectAtomic(state, () -> effect("added-solid", List.of(delta(A, 0, 2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, body(original.bodyId(), Map.of(A, 12.0), .5), Map.of()))),
                "replacement cannot add unfunded solid");
        rejectAtomic(state, () -> effect("unchanged-solid-release", List.of(), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, original, Map.of("rock/A", 1e-12)))),
                "unchanged solid cannot release even tolerance-sized inventory");
        rejectAtomic(state, () -> effect("incomplete-removal", List.of(delta(A, 0, -10)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, null, Map.of("rock/A", 2.0, "rock/B", Math.nextDown(3.0))))),
                "full removal must release even the last recorded fraction");
        rejectAtomic(state, () -> effect("missing-edit", List.of(delta(A, 0, -.000000001)), List.of(), List.of(), List.of(), List.of()),
                "negative sediment always needs evidenced old material edit");
        rejectAtomic(state, () -> effect("wrong-cell-geometry", List.of(delta(B, 0, -2)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, reduced, Map.of("rock/A", 1.0)))), "signed sediment must match actual edited cells");
        rejectAtomic(state, () -> effect("duplicate-edit", List.of(delta(A, 0, -4)), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, reduced, Map.of("rock/A", 1.0)),
                        new MaterialEdit(original, reduced, Map.of("rock/A", 1.0)))), "one body cannot be edited twice");
        rejectAtomic(state, () -> effect("edit-and-new", List.of(delta(A, 0, 8)), List.of(original), List.of(), List.of(),
                List.of(new MaterialEdit(original, reduced, Map.of("rock/A", 1.0)))), "body cannot be both new and edited");
        MaterialBody newBody = body("body/overspend", Map.of(B, 4.0), .5);
        rejectAtomic(state, () -> effect("overspent-source", List.of(delta(B, 0, 4)), List.of(newBody),
                List.of(new Transfer("rock/A", newBody.bodyId(), 2, 0, 2)), List.of(), List.of()), "shared inventory overspend is rejected atomically");
        rejectAtomic(state, () -> effect("tiny-overspend", List.of(), List.of(),
                List.of(new Transfer("rock/A", Math.nextUp(1.0), Math.nextUp(1.0), 0)), List.of(), List.of()),
                "even a fractional source overspend cannot be clamped away");
        rejectAtomic(state, () -> effect("linked-stock-mismatch", List.of(delta(B, 0, 4)), List.of(newBody),
                List.of(new Transfer("rock/B", newBody.bodyId(), 1, 0, 1)), List.of(), List.of()), "body storage must equal its porous solid volume");
        rejectAtomic(state, () -> effect("absent-body-link", List.of(), List.of(),
                List.of(new Transfer("rock/A", "body/missing", 1, 0, 1)), List.of(), List.of()), "transfer cannot fund an absent body");
    }

    private static void replayCapabilitiesCopiesAndHydrology() {
        PhysicalState state = deposited(); var before = state.snapshot();
        EffectBundle existing = state.committedEffect("two-deposits");
        check(!state.apply(existing) && state.snapshot().equals(before), "identical event replay remains a no-op");
        rejectAtomic(state, () -> effect("two-deposits", List.of(), List.of(), List.of(), List.of(), List.of()),
                "changed-effect event replay remains forbidden");
        EffectBundle credit = cut("capabilities", "rock/caps", B, 4, 3);
        check(credit.neededCapabilities().containsAll(Set.of(Capability.GEOMETRY, Capability.TRANSPORT))
                && credit.writtenState().contains(StateKey.INVENTORY), "measured credit advertises geometry and transport inventory");
        MaterialBody original = before.materials().get("body/first");
        EffectBundle edit = effect("property-edit", List.of(), List.of(), List.of(), List.of(),
                List.of(new MaterialEdit(original, new MaterialBody(original.bodyId(), TILL, SUPPORT,
                        original.thickness(), original.porosity(), .4, "property-evidence/2"), Map.of())));
        check(edit.neededCapabilities().contains(Capability.MATERIAL) && edit.writtenState().contains(StateKey.MATERIAL),
                "material edit advertises material state");
        PhysicalState copy = state.copy();
        check(copy.snapshot().equals(before) && copy.committedEffect("two-deposits").equals(existing), "copy preserves state and committed replay contract");
        copy.apply(edit);
        check(state.snapshot().equals(before), "editing a copy does not mutate original material origins or state");
        PhysicalState replaced = bare(); replaced.replaceWith(copy);
        check(replaced.snapshot().equals(copy.snapshot()) && replaced.committedEffect("property-edit").equals(edit),
                "replaceWith retains origins, scopes, materials and event history");
        check(replaced.snapshot().invalidated(StateKey.HYDROLOGY, "basin/A", SUPPORT), "property-only edit retains hydrology invalidation");
        var unrelatedHydro = new EffectBundle(List.of(), List.of(), List.of(), Map.of("basin/B", new BasinHydro(5, 1, 6, .1, true)),
                Map.of(), Set.of(), SUPPORT, EPOCH, provenance("unrelated-solve"), Set.of(), HydroCoverage.recomputed(Set.of("basin/B")));
        replaced.apply(unrelatedHydro);
        check(replaced.snapshot().invalidated(StateKey.HYDROLOGY, "basin/A", SUPPORT), "unrelated basin solve cannot erase edited-body invalidation");
        PhysicalState rockCopy = bare(); rockCopy.apply(cut("copy-cut", "rock/copy", A, 10, 8));
        PhysicalState rockReplaced = bare(); rockReplaced.replaceWith(rockCopy.copy());
        rockReplaced.apply(effect("copy-uplift", List.of(delta(A, 2, 0)), List.of(), List.of(), List.of(), List.of()));
        rejectAtomic(rockReplaced, () -> cut("copied-recredit", "rock/copied-alias", A, 10, 8), "copy and replaceWith retain removed-rock evidence");
        expect(IllegalArgumentException.class, () -> new EffectBundle(List.of(), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                SUPPORT, EPOCH, provenance("no-invalidation"), Set.of(), HydroCoverage.unknown(), List.of(), edit.materialEdits()),
                "even property-only edits must declare dependent hydrology invalidation");
    }

    private static boolean close(double left, double right) { return Math.abs(left - right) < 1e-10; }

    private static void rejectAtomic(PhysicalState state, Supplier<EffectBundle> effect, String message) {
        var before = state.snapshot();
        expect(IllegalArgumentException.class, () -> state.apply(effect.get()), message);
        check(state.snapshot().equals(before), message + " leaves columns, inventory, bodies, origins, events and invalidations unchanged");
    }

    private static void expect(Class<? extends RuntimeException> type, Runnable action, String message) {
        try { action.run(); }
        catch (RuntimeException rejected) { check(type.isInstance(rejected), message + " uses expected rejection type"); return; }
        throw new AssertionError("Expected rejection: " + message);
    }

    private static void check(boolean accepted, String message) {
        assertions++;
        if (!accepted) throw new AssertionError(message);
    }
}
