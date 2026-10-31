package com.geolab.worldgen.height;

public final class TallWorldAdmissionTest {
    private static int assertions;

    public static void main(String[] args) {
        TallWorldSpec spec = TallWorldSpec.scientificBareRock();
        TallWorldCapabilities pending = TallWorldCapabilities.contractOnly();

        check(TallWorldCapabilities.requirements().size() == 9,
                "the H1b checklist has nine release-blocking requirements");
        check(TallWorldCapabilities.requirements().stream()
                        .map(TallWorldCapabilities.Requirement::id)
                        .distinct().count() == 9,
                "each H1b requirement has a stable unique identifier");
        check(TallWorldProductionAdmission.REPORT_VERSION == 1
                        && TallWorldProductionAdmission.evidenceIds().keySet().containsAll(TallWorldCapabilities.requirements())
                        && !TallWorldProductionAdmission.capabilities().h1bReady(),
                "historical evidence remains closed until runtime publication is installed");
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        spec, TallWorldProductionAdmission.capabilities(), false),
                "unbound runtime publication cannot commit a fresh world");
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        spec, pending, false),
                "contract-only evidence cannot commit a world");
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        spec, null, false),
                "missing capability report cannot commit a world");
        rejects(() -> TallWorldAdmission.requireCommit(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, null, false));
        for (TallWorldCapabilities.Requirement missing : TallWorldCapabilities.requirements()) {
            TallWorldCapabilities partial = withOnlyOneMissing(missing);
            TallWorldEngineGate.Decision decision = TallWorldAdmission.evaluate(
                    TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, partial, false);
            check(decision.status() == TallWorldEngineGate.Status.H1B_ENGINE_ADAPTER_PENDING
                            && decision.missingCapabilities().equals(java.util.List.of(missing.id())),
                    "each single missing requirement blocks admission: " + missing.id());
            check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, partial, false),
                    "each single missing requirement blocks commit: " + missing.id());
            rejects(() -> TallWorldAdmission.requireCommit(
                    TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, partial, false));
        }
        check(TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        spec, allEnabledForTest(), false),
                "complete evidence can commit a new scientific world");
        check(!TallWorldAdmission.canCommit("minecraft:normal", spec,
                        allEnabledForTest(), false),
                "ordinary worlds cannot commit the tall-world recipe");
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        spec, allEnabledForTest(), true),
                "existing worlds cannot be migrated by the admission boundary");
        rejects(() -> TallWorldAdmission.requireCommit(
                TallWorldSpec.SCIENTIFIC_REGION_PRESET, spec, pending, false));
        TallWorldSpec unapprovedCapacity = new TallWorldSpec(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                -1536, 6144, 6144, -1500, 4000, 607);
        check(!TallWorldAdmission.canCommit(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        unapprovedCapacity, allEnabledForTest(), false),
                "a different capacity cannot borrow the same preset's evidence");
        check(TallWorldAdmission.evaluate(TallWorldSpec.SCIENTIFIC_REGION_PRESET,
                        unapprovedCapacity, allEnabledForTest(), false).missingCapabilities()
                        .equals(java.util.List.of("recipe_mismatch")),
                "recipe identity mismatch is explicitly reported");
        System.out.println("TALL_WORLD_ADMISSION_OK assertions=" + assertions);
    }

    private static void rejects(Runnable action) {
        try {
            action.run();
        } catch (IllegalStateException expected) {
            assertions++;
            return;
        }
        throw new AssertionError("Expected scientific tall-world commit to be rejected");
    }

    private static void check(boolean condition, String label) {
        assertions++;
        if (!condition) throw new AssertionError(label);
    }

    private static TallWorldCapabilities allEnabledForTest() {
        return new TallWorldCapabilities(true, true, true, true, true, true, true, true, true);
    }

    private static TallWorldCapabilities withOnlyOneMissing(TallWorldCapabilities.Requirement missing) {
        return new TallWorldCapabilities(
                missing != TallWorldCapabilities.Requirement.FULL_BLOCK_COORDINATES,
                missing != TallWorldCapabilities.Requirement.WIDE_POSITION_NETWORK,
                missing != TallWorldCapabilities.Requirement.WIDE_SECTION_STORAGE,
                missing != TallWorldCapabilities.Requirement.DIMENSION_BOUNDS,
                missing != TallWorldCapabilities.Requirement.LIGHTING_QUEUES,
                missing != TallWorldCapabilities.Requirement.COLLISION_AND_RAYCAST,
                missing != TallWorldCapabilities.Requirement.CLIENT_VIEW_AREA,
                missing != TallWorldCapabilities.Requirement.SAVE_RELOAD,
                missing != TallWorldCapabilities.Requirement.OLD_WORLD_ISOLATION);
    }
}
