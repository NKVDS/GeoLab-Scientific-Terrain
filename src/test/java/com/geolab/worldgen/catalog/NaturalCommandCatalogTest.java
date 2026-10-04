package com.geolab.worldgen.catalog;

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

/** Fail-closed directory contract fixtures; no generated morphology is claimed. */
public final class NaturalCommandCatalogTest {
    private static int assertions;
    private static final String MODULE = "fixture:module";
    private static final String VARIANT = "fixture:variant";
    private record Parameters() {}
    private record Directory(String optionsFingerprint, List<NaturalCommandCatalog.Label> labels)
            implements NaturalCommandCatalog.Directory {}

    public static void main(String[] args) {
        ExtensionRegistry registry = registry();
        var options = options(registry, Map.of(MODULE, ModuleSelection.defaults()));
        check(NaturalCommandCatalog.labels(options, registry, new Directory(options.fingerprint(), List.of())).isEmpty(),
                "registered modules alone manufacture no targets");
        var label = new NaturalCommandCatalog.Label("fixture:observed_criterion", MODULE, null, "detector/1", "Measured fixture criterion");
        var advertised = NaturalCommandCatalog.labels(options, registry, new Directory(options.fingerprint(), List.of(label)));
        check(advertised.keySet().equals(Set.of("fixture:observed_criterion")), "criteria are read from bound directory");
        check(!advertised.containsKey(MODULE), "module names are not inferred morphology labels");
        rejects(() -> NaturalCommandCatalog.labels(options, registry, null), "missing bound directory rejected");
        rejects(() -> NaturalCommandCatalog.labels(options, registry, new Directory("other-profile", List.of(label))), "profile mismatch rejected");
        rejects(() -> NaturalCommandCatalog.labels(options, registry, new Directory(options.fingerprint(), List.of(label, label))), "duplicate label rejected");
        rejects(() -> NaturalCommandCatalog.labels(options, registry, new Directory(options.fingerprint(), List.of(
                new NaturalCommandCatalog.Label("fixture:other", MODULE, null, "detector/2", "Changed detector")))), "changed detector rejected");
        rejects(() -> NaturalCommandCatalog.labels(options, registry, new Directory(options.fingerprint(), List.of(
                new NaturalCommandCatalog.Label("fixture:other", "missing:module", null, "detector/1", "Unknown module")))), "unknown module rejected");
        var variantLabel = new NaturalCommandCatalog.Label("fixture:variant_criterion", MODULE, VARIANT, "variant-detector/1", "Variant fixture criterion");
        rejects(() -> NaturalCommandCatalog.labels(options, registry, new Directory(options.fingerprint(), List.of(variantLabel))), "unselected variant rejected");
        var variantOptions = options(registry, Map.of(MODULE, new ModuleSelection(VARIANT, Map.of())));
        check(NaturalCommandCatalog.labels(variantOptions, registry,
                new Directory(variantOptions.fingerprint(), List.of(variantLabel))).size() == 1, "registered selected variant criterion supported");
        var disabled = options(registry, Map.of());
        rejects(() -> NaturalCommandCatalog.labels(disabled, registry, new Directory(disabled.fingerprint(), List.of(label))), "disabled module rejected");
        rejects(() -> NaturalCommandCatalog.labels(options, new ExtensionRegistry(), new Directory(options.fingerprint(), List.of(label))), "missing frozen definitions rejected");
        rejects(() -> NaturalCommandCatalog.labels(ScientificGenerationOptions.defaultOptions(), registry,
                new Directory(options.fingerprint(), List.of(label))), "legacy is not silently routed through natural directory");
        System.out.println("NaturalCommandCatalogTest assertions=" + assertions);
    }
    private static ScientificGenerationOptions options(ExtensionRegistry registry, Map<String, ModuleSelection> selected) {
        var enabled = new java.util.TreeSet<Id>();
        var variants = new java.util.TreeMap<Id, Id>();
        selected.forEach((id, selection) -> {
            Id module = new Id(id);
            enabled.add(module);
            if (selection.variantId() != null) variants.put(module, new Id(selection.variantId()));
        });
        return ScientificGenerationOptions.natural(selected, registry.definitionSignature(enabled, variants));
    }
    private static ExtensionRegistry registry() {
        var registry = new ExtensionRegistry();
        Id operator = new Id("fixture:operator");
        registry.registerModule(new ModuleSpec<>(new Id(MODULE), "1", 1, "test fixture", Set.of(), Set.of(),
                new ParameterSchema<>(1, Parameters.class, Map.of(), "resolver/1", input -> new Parameters(), p -> true),
                List.of(), List.of(operator), Set.of(), AbsencePolicy.SKIP_WITH_REASON, "detector/1",
                observation -> new ModuleSpec.Detection(false, Set.of(), Map.of(), "No generated morphology"), List.of()));
        registry.registerOperator(new ProcessOperator(operator, "1", 0, List.of(), Set.of(), Set.of(), Set.of(), 0,
                new WorkBudget(10, 10), Set.of(), context -> EffectBundle.empty(context.support(), context.epoch(), context.provenance())));
        registry.registerVariant(new VariantSpec<Parameters>(new Id(VARIANT), new Id(MODULE), 1, List.of(),
                (facts, support) -> true, Map.of(), (parameters, facts) -> true, List.of(), Set.of(), Set.of(),
                0, Set.of(), 1, AbsencePolicy.SKIP_WITH_REASON, "variant-detector/1",
                observation -> new ModuleSpec.Detection(false, Set.of(), Map.of(), "No generated morphology"), List.of()));
        return registry;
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
