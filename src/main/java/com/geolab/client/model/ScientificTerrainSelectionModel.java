package com.geolab.client.model;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.ModuleSelection;
import com.geolab.worldgen.extension.ExtensionRegistry;
import com.geolab.worldgen.extension.ExtensionTypes.Id;
import com.geolab.worldgen.extension.ModuleSpec;
import com.geolab.worldgen.extension.VariantSpec;
import com.geolab.worldgen.natural.NaturalExtensionRegistry;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Minecraft-independent editor state; disabled choices remain local and are not serialized. */
public final class ScientificTerrainSelectionModel {
    private final ExtensionRegistry registry;
    private final Map<String, ModuleSelection> remembered = new TreeMap<>();
    private ScientificGenerationOptions legacy;
    private ScientificGenerationOptions natural;
    private ScientificGenerationOptions current;
    private boolean nativeFill;

    public ScientificTerrainSelectionModel(ScientificGenerationOptions restored, ExtensionRegistry registry,
                                          Map<String, ModuleSelection> naturalDefaults) {
        this.registry = java.util.Objects.requireNonNull(registry);
        current = java.util.Objects.requireNonNull(restored);
        legacy = restored.isNatural() ? ScientificGenerationOptions.defaultOptions() : restored;
        natural = restored.isNatural() ? restored : freeze(naturalDefaults);
        remembered.putAll(natural.naturalSelections());
    }

    public ScientificGenerationOptions options() { return current; }
    /** A settings page edits its own state until the user accepts it. */
    public ScientificTerrainSelectionModel copy() {
        var draft = new ScientificTerrainSelectionModel(current, registry, Map.of());
        draft.legacy = legacy;
        draft.natural = natural;
        draft.nativeFill = nativeFill;
        draft.remembered.clear();
        draft.remembered.putAll(remembered);
        return draft;
    }
    public boolean nativeFillEnabled() { return current.isRegionalAlpine() && nativeFill; }
    public void setNativeFill(boolean enabled) {
        if (!current.isRegionalAlpine()) throw new IllegalArgumentException("Native fill requires regional alpine terrain");
        nativeFill = enabled;
    }
    public List<ModuleSpec<?>> modules() {
        return registry.modules().values().stream().sorted(java.util.Comparator.comparing(m -> m.id().value())).toList();
    }
    public List<VariantSpec<?>> variants(String moduleId) {
        requireModule(moduleId);
        return registry.variants().values().stream().filter(v -> v.baseModuleId().value().equals(moduleId))
                .sorted(java.util.Comparator.comparing(v -> v.id().value())).toList();
    }
    public boolean naturalEnabled(String moduleId) { return natural.naturalSelections().containsKey(moduleId); }
    public ModuleSelection selection(String moduleId) {
        requireModule(moduleId);
        return remembered.getOrDefault(moduleId, ModuleSelection.defaults());
    }

    public void selectNatural() { current = natural; }
    /** Explicit new-world choice; restoring/toggling the old model never migrates it. */
    public void selectRegionalAlpine() {
        natural = ScientificGenerationOptions.regionalAlpineLake(natural.naturalSelections(), natural.definitionsFingerprint());
        current = natural;
    }
    public void selectRegionalAlpineMaterials(){
        natural=ScientificGenerationOptions.regionalAlpineMaterials(natural.naturalSelections(),natural.definitionsFingerprint());current=natural;
    }
    public void selectRegionalAlpineDedicatedRocks(){
        natural=ScientificGenerationOptions.regionalAlpineDedicatedRocks(natural.naturalSelections(),natural.definitionsFingerprint());current=natural;
    }
    public void setTerrainRemediation(boolean enabled) {
        if(!current.isRegionalAlpine())throw new IllegalArgumentException("Terrain remediation requires the regional alpine model");
        if(enabled)natural=ScientificGenerationOptions.regionalAlpineRemediation(natural.naturalSelections(),natural.definitionsFingerprint());
        else if(current.isTerrainRemediation())natural=ScientificGenerationOptions.regionalAlpineDedicatedRocks(natural.naturalSelections(),natural.definitionsFingerprint());
        current=natural;
    }
    public void setDedicatedRocks(boolean enabled) {
        if (!current.isRegionalAlpineMaterials()) throw new IllegalArgumentException("Dedicated rocks require scientific materials");
        if (enabled && !current.usesDedicatedRocks()) selectRegionalAlpineDedicatedRocks();
        else if (!enabled && current.usesDedicatedRocks()) selectRegionalAlpineMaterials();
    }
    public void setRegionalAlpineMaterials(boolean enabled) {
        if (!current.isRegionalAlpine()) throw new IllegalArgumentException("Materials require the regional alpine model");
        if (enabled && !current.isRegionalAlpineMaterials()) selectRegionalAlpineMaterials();
        else if (!enabled && current.isRegionalAlpineMaterials()) selectRegionalAlpine();
    }
    public void selectLegacy(int revision) {
        if (revision != legacy.revision()) legacy = new ScientificGenerationOptions(revision, legacy.enabled());
        current = legacy;
    }
    public void setLegacyModule(ScientificGenerationOptions.Module module, boolean enabled) {
        var modules = legacy.enabled().isEmpty() ? EnumSet.noneOf(ScientificGenerationOptions.Module.class)
                : EnumSet.copyOf(legacy.enabled());
        if (enabled) modules.add(module); else modules.remove(module);
        legacy = new ScientificGenerationOptions(legacy.revision(), modules);
        current = legacy;
    }
    public void setNaturalEnabled(String moduleId, boolean enabled) {
        NaturalExtensionRegistry.requireDefinitions(natural, registry);
        requireModule(moduleId);
        var next = new TreeMap<>(natural.naturalSelections());
        if (enabled) next.put(moduleId, selection(moduleId));
        else {
            ModuleSelection previous = next.remove(moduleId);
            if (previous != null) remembered.put(moduleId, previous);
        }
        ScientificGenerationOptions updated = freeze(next);
        natural = updated;
        current = natural;
    }
    public void setSelection(String moduleId, ModuleSelection selection) {
        NaturalExtensionRegistry.requireDefinitions(natural, registry);
        validateSelection(moduleId, selection, registry);
        if (naturalEnabled(moduleId)) {
            var next = new TreeMap<>(natural.naturalSelections());
            next.put(moduleId, selection);
            natural = freeze(next);
            if (current.isNatural()) current = natural;
        }
        remembered.put(moduleId, selection);
    }

    /** Recheck against the live registry immediately before committing a world profile. */
    public ScientificGenerationOptions validatedOptions(ExtensionRegistry liveRegistry) {
        if (current.isNatural()) {
            NaturalExtensionRegistry.requireDefinitions(current, liveRegistry);
            current.naturalSelections().forEach((id, selection) -> validateSelection(id, selection, liveRegistry));
        }
        return current;
    }
    public static int pageCount(int entries, int pageSize) {
        if (entries < 0 || pageSize < 1) throw new IllegalArgumentException("Invalid module page bounds");
        return Math.max(1, (int) (((long) entries + pageSize - 1) / pageSize));
    }
    public static <T> List<T> page(List<T> entries, int pageIndex, int pageSize) {
        if (pageIndex < 0 || pageIndex >= pageCount(entries.size(), pageSize))
            throw new IllegalArgumentException("Unknown module page");
        int start = Math.min(entries.size(), Math.multiplyExact(pageIndex, pageSize));
        return List.copyOf(entries.subList(start, Math.min(entries.size(), start + pageSize)));
    }

    private ModuleSpec<?> requireModule(String moduleId) {
        ModuleSpec<?> module = registry.modules().get(new Id(moduleId));
        if (module == null) throw new IllegalArgumentException("Unknown natural module " + moduleId);
        return module;
    }
    private ScientificGenerationOptions freeze(Map<String, ModuleSelection> selections) {
        var enabled = new java.util.TreeSet<Id>();
        var variants = new TreeMap<Id, Id>();
        selections.forEach((id, selection) -> {
            validateSelection(id, selection, registry);
            var key = new Id(id);
            enabled.add(key);
            if (selection.variantId() != null) variants.put(key, new Id(selection.variantId()));
        });
        String definitions = registry.definitionSignature(enabled, variants);
        return natural != null && natural.isTerrainRemediation()
                ? ScientificGenerationOptions.regionalAlpineRemediation(selections,definitions)
                : natural != null && natural.usesDedicatedRocks()
                ? ScientificGenerationOptions.regionalAlpineDedicatedRocks(selections,definitions)
                : natural != null && natural.isRegionalAlpineMaterials()
                ? ScientificGenerationOptions.regionalAlpineMaterials(selections,definitions)
                : natural != null && natural.isRegionalAlpineLake()
                ? ScientificGenerationOptions.regionalAlpineLake(selections,definitions)
                : natural != null && natural.isRegionalAlpineWater()
                ? ScientificGenerationOptions.regionalAlpineWater(selections,definitions)
                : natural != null && natural.isRegionalAlpine() ? ScientificGenerationOptions.regionalAlpine(selections, definitions)
                : ScientificGenerationOptions.natural(selections, definitions);
    }
    private static void validateSelection(String id, ModuleSelection selection, ExtensionRegistry registry) {
        ModuleSpec<?> module = registry.modules().get(new Id(id));
        if (module == null || selection == null) throw new IllegalArgumentException("Unknown natural module " + id);
        if (selection.variantId() != null) {
            VariantSpec<?> variant = registry.variants().get(new Id(selection.variantId()));
            if (variant == null || !variant.baseModuleId().equals(module.id()))
                throw new IllegalArgumentException("Unknown/incompatible natural variant " + selection.variantId());
        }
        selection.parameters().forEach((key, value) -> {
            var field = module.privateParameters().fields().get(key);
            if (field == null) throw new IllegalArgumentException("Unknown private control " + key + " in " + id);
            field.validate(value);
        });
    }
}
