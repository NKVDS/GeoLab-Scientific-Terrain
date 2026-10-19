package com.geolab.client.model;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.ModuleSelection;
import com.geolab.worldgen.extension.EffectBundle;
import com.geolab.worldgen.extension.ExtensionRegistry;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import com.geolab.worldgen.extension.ModuleSpec;
import com.geolab.worldgen.extension.ParameterSchema;
import com.geolab.worldgen.extension.ProcessOperator;
import com.geolab.worldgen.extension.VariantSpec;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Pure editor-state fixtures, not Minecraft rendering or scientific acceptance. */
public final class ScientificTerrainSelectionModelTest {
    private static int assertions;
    private static final String CUSTOM = "fixture:custom";
    private static final String VARIANT = "fixture:measured_variant";
    private record Parameters(double strength) {}

    public static void main(String[] args) {
        registrationAndPages(); legacyAndPrivateRestoration(); rejectUnknownAndChangedDefinitions();
        regionalIdentityRestoration();
        settingsDrafts();
        dedicatedRockIdentity();
        nativeFillDrafts();
        System.out.println("ScientificTerrainSelectionModelTest assertions=" + assertions);
    }
    private static void nativeFillDrafts() {
        var defaults = com.geolab.worldgen.natural.NaturalExtensionRegistry.defaults();
        var registry = com.geolab.worldgen.natural.NaturalExtensionRegistry.registry();
        var options = ScientificGenerationOptions.regionalAlpineDedicatedRocks(defaults.naturalSelections(), defaults.definitionsFingerprint());
        var model = new ScientificTerrainSelectionModel(options, registry, defaults.naturalSelections());
        check(!model.nativeFillEnabled(), "native fill defaults off");
        var draft = model.copy();
        draft.setNativeFill(true);
        check(draft.nativeFillEnabled() && !model.nativeFillEnabled(), "unaccepted draft does not mutate parent");
        check(draft.options().profile().equals(options.profile()) && draft.options().fingerprint().equals(options.fingerprint()), "execution option cannot alter terrain identity");
        var accepted = draft.copy();
        check(accepted.nativeFillEnabled(), "copy preserves accepted option");
        accepted.setDedicatedRocks(false);
        accepted.setNaturalEnabled("geolab:lakes", false);
        check(accepted.nativeFillEnabled(), "palette/modules preserve execution choice");
        accepted.selectLegacy(4);
        check(!accepted.nativeFillEnabled(), "legacy route cannot use native fill");
        rejects(() -> accepted.setNativeFill(true), "legacy enable rejected");
        accepted.selectRegionalAlpine();
        check(accepted.nativeFillEnabled(), "returning to regional route restores choice");
        var cancelled = accepted.copy();
        cancelled.setNativeFill(false);
        check(accepted.nativeFillEnabled() && !cancelled.nativeFillEnabled(), "cancelled off choice does not alter accepted state");
    }
    private static void registrationAndPages() {
        ExtensionRegistry registry = fixture("1");
        for (int i = 0; i < 37; i++) register(registry, "fixture:extension_" + i, "1");
        var model = new ScientificTerrainSelectionModel(ScientificGenerationOptions.defaultOptions(), registry, Map.of());
        check(!model.options().isNatural(), "default stays legacy");
        check(ScientificGenerationOptions.Module.values().length == 8, "no enum expansion");
        check(model.modules().size() == 38, "every custom registered module appears");
        int pages = ScientificTerrainSelectionModel.pageCount(model.modules().size(), 5);
        var seen = new java.util.HashSet<String>();
        for (int page = 0; page < pages; page++) {
            var entries = ScientificTerrainSelectionModel.page(model.modules(), page, 5);
            check(entries.size() <= 5, "bounded page");
            entries.forEach(module -> check(seen.add(module.id().value()), "no duplicate module on another page"));
        }
        check(seen.size() == 38, "pages cover registry beyond eight entries");
        model.setNaturalEnabled(CUSTOM, true);
        check(model.options().moduleIds().contains(CUSTOM), "custom selection survives without legacy enum identity");
        check(model.options().enabled().isEmpty(), "custom module is not a legacy enum bit");
        check(model.validatedOptions(registry).isNatural(), "custom selection closure validated");
        check(ScientificTerrainSelectionModel.page(List.of(), 0, 3).isEmpty(), "empty registry page is bounded");
        rejects(() -> ScientificTerrainSelectionModel.page(model.modules(), pages, 5), "out-of-range page rejected");
    }
    private static void legacyAndPrivateRestoration() {
        ExtensionRegistry registry = fixture("1");
        var legacy = ScientificGenerationOptions.decode("v3:LAKES,REGIONAL");
        var privateChoice = new ModuleSelection(VARIANT, Map.of("strength", 2.5));
        var model = new ScientificTerrainSelectionModel(legacy, registry, Map.of(CUSTOM, privateChoice));
        check(model.options().encode().equals("v3:LAKES,REGIONAL"), "legacy encoded bytes unchanged");
        model.selectNatural();
        String frozen = model.options().encode();
        model.setNaturalEnabled(CUSTOM, false);
        check(model.options().naturalSelections().isEmpty(), "disabled module omitted from serialized profile");
        check(model.selection(CUSTOM).equals(privateChoice), "disabled controls remain private editor state");
        model.setNaturalEnabled(CUSTOM, true);
        check(model.options().encode().equals(frozen), "reenabling restores exact variant/private parameter profile");
        model.selectLegacy(3);
        check(model.options().encode().equals(legacy.encode()), "switching back restores saved legacy choices");
        model.selectNatural();
        check(model.options().encode().equals(frozen), "natural profile survives model switches byte for byte");
        var restored = new ScientificTerrainSelectionModel(ScientificGenerationOptions.decode(frozen), registry, Map.of());
        check(restored.options().encode().equals(frozen), "restored natural profile is not rewritten");
        restored.setSelection(CUSTOM, new ModuleSelection(null, Map.of("strength", 4.0)));
        restored.setNaturalEnabled(CUSTOM, false);
        restored.setNaturalEnabled(CUSTOM, true);
        check(restored.options().naturalSelections().get(CUSTOM).parameters().get("strength") == 4.0,
                "edited private override survives checkbox toggles");
    }
    private static void rejectUnknownAndChangedDefinitions() {
        ExtensionRegistry registry = fixture("1");
        var model = new ScientificTerrainSelectionModel(ScientificGenerationOptions.defaultOptions(), registry,
                Map.of(CUSTOM, ModuleSelection.defaults()));
        model.selectNatural();
        String original = model.options().encode();
        rejects(() -> model.setNaturalEnabled("missing:module", true), "unknown registration rejected");
        rejects(() -> model.setSelection(CUSTOM, new ModuleSelection("missing:variant", Map.of())), "unknown variant rejected");
        rejects(() -> model.setSelection(CUSTOM, new ModuleSelection(null, Map.of("global_fact", 1.0))), "not a private schema field");
        rejects(() -> model.setSelection(CUSTOM, new ModuleSelection(null, Map.of("strength", 101.0))), "hard private bounds enforced");
        check(model.options().encode().equals(original), "failed edits preserve current saved profile");
        rejects(() -> model.validatedOptions(fixture("2")), "changed enabled definitions rejected at apply");
        rejects(() -> model.validatedOptions(new ExtensionRegistry()), "missing definition rejected at apply");
        var stale = new ScientificTerrainSelectionModel(model.options(), fixture("2"), Map.of());
        rejects(() -> stale.setNaturalEnabled(CUSTOM, false), "a toggle cannot silently migrate a stale profile");
        check(stale.options().encode().equals(original), "stale saved profile remains exact for diagnosis");
    }
    private static ExtensionRegistry fixture(String version) {
        ExtensionRegistry registry = new ExtensionRegistry();
        register(registry, CUSTOM, version);
        registry.registerVariant(new VariantSpec<Parameters>(new Id(VARIANT), new Id(CUSTOM), 1, List.of(),
                (facts, support) -> true, Map.of("strength", 2.0), (parameters, facts) -> true,
                List.of(), Set.of(), Set.of(), 0, Set.of(), 1, AbsencePolicy.SKIP_WITH_REASON,
                "variant-detector/1", observation -> new ModuleSpec.Detection(false, Set.of(), Map.of(), "fixture only"), List.of()));
        return registry;
    }
    private static void regionalIdentityRestoration() {
        var registry = com.geolab.worldgen.natural.NaturalExtensionRegistry.registry();
        var old = com.geolab.worldgen.natural.NaturalExtensionRegistry.defaults();
        var model = new ScientificTerrainSelectionModel(old, registry, old.naturalSelections());
        check(model.options().equals(old), "restored global natural identity unchanged");
        model.selectRegionalAlpine();
        check(model.options().isRegionalAlpine(), "explicit regional topic selection");
        model.setNaturalEnabled("geolab:lakes", false);
        check(model.options().isRegionalAlpine(), "checkbox editing retains regional model");
        var restored = new ScientificTerrainSelectionModel(ScientificGenerationOptions.decode(model.options().encode()), registry, Map.of());
        restored.setNaturalEnabled("geolab:lakes", true);
        check(restored.options().isRegionalAlpine(), "regional saved identity survives restoration and reenabling");
        check(restored.validatedOptions(registry).isRegionalAlpine(), "regional definitions validated at apply");
    }
    private static void settingsDrafts() {
        ExtensionRegistry registry = fixture("1");
        var selected = new ModuleSelection(VARIANT, Map.of("strength", 2.5));
        var original = new ScientificTerrainSelectionModel(ScientificGenerationOptions.defaultOptions(), registry,
                Map.of(CUSTOM, selected));
        original.selectRegionalAlpine();
        original.setNaturalEnabled(CUSTOM, false);
        String before = original.options().profile();
        var draft = original.copy();
        draft.setNaturalEnabled(CUSTOM, true);
        check(draft.selection(CUSTOM).equals(selected), "draft retains disabled parameters and variants");
        draft.setRegionalAlpineMaterials(true);
        check(original.options().profile().equals(before), "cancelled draft cannot change parent profile");
        check(draft.options().isRegionalAlpineMaterials(), "materials checkbox selects experimental model");
        draft.setRegionalAlpineMaterials(false);
        check(draft.options().isRegionalAlpineLake(), "disabling materials selects regional lake model");
        check(draft.options().naturalSelections().get(CUSTOM).equals(selected), "model toggle retains private choices");
        for (var saved : List.of(
                ScientificGenerationOptions.regionalAlpine(Map.of(), registry.definitionSignature(Set.of(), Map.of())),
                ScientificGenerationOptions.regionalAlpineWater(Map.of(), registry.definitionSignature(Set.of(), Map.of())))) {
            var restored = new ScientificTerrainSelectionModel(saved, registry, Map.of()).copy();
            restored.setRegionalAlpineMaterials(false);
            check(restored.options().equals(saved), "opening settings with materials unchecked preserves older regional identity");
        }
    }
    private static void dedicatedRockIdentity() {
        var registry = com.geolab.worldgen.natural.NaturalExtensionRegistry.registry();
        var defaults = com.geolab.worldgen.natural.NaturalExtensionRegistry.defaults();
        var model = new ScientificTerrainSelectionModel(defaults, registry, defaults.naturalSelections());
        model.selectRegionalAlpineMaterials();
        check(!model.options().usesDedicatedRocks(), "existing materials selection remains v2");
        String v2Profile = model.options().profile();
        model.setDedicatedRocks(false);
        check(model.options().profile().equals(v2Profile), "opening unselected palette control rewrote v2");
        model.setDedicatedRocks(true);
        check(model.options().usesDedicatedRocks(), "explicit dedicated selection admitted");
        model.setNaturalEnabled("geolab:lakes", false);
        check(model.options().usesDedicatedRocks(), "module toggle silently downgraded v3");
        var restored = new ScientificTerrainSelectionModel(ScientificGenerationOptions.fromProfile(model.options().profile()), registry, Map.of()).copy();
        restored.setNaturalEnabled("geolab:lakes", true);
        restored.setRegionalAlpineMaterials(true);
        restored.setDedicatedRocks(true);
        check(restored.validatedOptions(registry).usesDedicatedRocks(), "restoration/settings silently rewrote v3");
        check(model.options().usesDedicatedRocks(), "copy altered original selection");
        var cancelled = restored.copy();
        cancelled.setDedicatedRocks(false);
        check(!cancelled.options().usesDedicatedRocks() && cancelled.options().isRegionalAlpineMaterials(), "unchecking palette must select v2, not disable materials");
        check(restored.options().usesDedicatedRocks(), "cancelled draft changed accepted v3");
        cancelled.setDedicatedRocks(true);
        check(cancelled.options().equals(restored.options()), "palette off/on lost modules or private choices");
        var reopened = new ScientificTerrainSelectionModel(ScientificGenerationOptions.fromProfile(restored.options().profile()), registry, Map.of());
        reopened.setDedicatedRocks(true);
        check(reopened.options().equals(restored.options()), "opening selected palette control rewrote v3");
        var ordinary = new ScientificTerrainSelectionModel(ScientificGenerationOptions.defaultOptions(), registry, Map.of());
        String ordinaryProfile = ordinary.options().profile();
        rejects(() -> ordinary.setDedicatedRocks(true), "non-material model cannot enable dedicated palette");
        check(ordinary.options().profile().equals(ordinaryProfile), "rejected palette choice changed default");
    }
    private static void register(ExtensionRegistry registry, String id, String version) {
        Id operator = new Id(id + "_operator");
        var schema = new ParameterSchema<>(1, Parameters.class,
                Map.of("strength", new ParameterSchema.Field(Unit.RATIO, 0, 100, 1, false, "private fixture")),
                "resolver/1", input -> new Parameters(input.value("strength")), parameters -> true);
        registry.registerModule(new ModuleSpec<>(new Id(id), version, 1, "test fixture", Set.of(), Set.of(), schema,
                List.of(), List.of(operator), Set.of(), AbsencePolicy.SKIP_WITH_REASON, "detector/1",
                observation -> new ModuleSpec.Detection(false, Set.of(), Map.of(), "fixture is not morphology"), List.of()));
        registry.registerOperator(new ProcessOperator(operator, "1", 0, List.of(), Set.of(), Set.of(), Set.of(), 0,
                new WorkBudget(10, 10), Set.of(), context -> EffectBundle.empty(context.support(), context.epoch(), context.provenance())));
    }
    private static void check(boolean condition, String reason) {
        assertions++;
        if (!condition) throw new AssertionError(reason);
    }
    private static void rejects(Runnable action, String reason) {
        try { action.run(); } catch (IllegalArgumentException expected) { assertions++; return; }
        throw new AssertionError("Expected rejection: " + reason);
    }
}
