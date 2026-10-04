package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.Id;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.Set;
import java.util.HashSet;

/** Explicit registration: never last-plugin-wins and never automatic fact averaging. */
public final class ExtensionRegistry {
    private final Map<Id,ModuleSpec<?>> modules = new TreeMap<>();
    private final Map<Id,ProcessOperator> operators = new TreeMap<>();
    private final Map<Id,FactProvider<?>> providers = new TreeMap<>();
    private final Map<Id,VariantSpec<?>> variants = new TreeMap<>();
    private final Map<Id,FactDefinition<?>> facts = new TreeMap<>();

    public ExtensionRegistry registerFact(FactDefinition<?> definition) {
        FactDefinition<?> previous = facts.putIfAbsent(definition.key(), definition);
        if (previous != null && !previous.signature().equals(definition.signature()))
            throw new IllegalArgumentException("Conflicting fact definition/unit/time: " + definition.key());
        return this;
    }
    public ExtensionRegistry registerModule(ModuleSpec<?> module) {
        module.requires().forEach(requirement -> registerFact(requirement.definition()));
        if (modules.putIfAbsent(module.id(), module) != null)
            throw new IllegalArgumentException("Duplicate module " + module.id());
        return this;
    }
    public ExtensionRegistry registerOperator(ProcessOperator operator) {
        operator.requires().forEach(requirement -> registerFact(requirement.definition()));
        if (operators.putIfAbsent(operator.id(), operator) != null)
            throw new IllegalArgumentException("Duplicate operator " + operator.id());
        return this;
    }
    public ExtensionRegistry registerProvider(FactProvider<?> provider) {
        registerFact(provider.provides()); provider.requires().forEach(requirement -> registerFact(requirement.definition()));
        if (providers.putIfAbsent(provider.id(), provider) != null)
            throw new IllegalArgumentException("Duplicate provider " + provider.id());
        return this;
    }
    public ExtensionRegistry registerVariant(VariantSpec<?> variant) {
        variant.requiredFacts().forEach(requirement -> registerFact(requirement.definition()));
        if (variants.putIfAbsent(variant.id(), variant) != null)
            throw new IllegalArgumentException("Duplicate variant " + variant.id());
        return this;
    }
    public Map<Id,ModuleSpec<?>> modules() { return Map.copyOf(modules); }
    public Map<Id,ProcessOperator> operators() { return Map.copyOf(operators); }
    public Map<Id,FactProvider<?>> providers() { return Map.copyOf(providers); }
    public Map<Id,VariantSpec<?>> variants() { return Map.copyOf(variants); }
    public Map<Id,FactDefinition<?>> facts() { return Map.copyOf(facts); }
    public List<FactProvider<?>> providersFor(Id key) {
        List<FactProvider<?>> result = new ArrayList<>();
        for (FactProvider<?> provider : providers.values()) if (provider.provides().key().equals(key)) result.add(provider);
        return List.copyOf(result);
    }
    /** Profile identity binds only the enabled closure; variant map is base-module id -> variant id. */
    public String definitionSignature(Set<Id> enabled, Map<Id,Id> selectedVariants) {
        if (!enabled.containsAll(selectedVariants.keySet()))
            throw new IllegalArgumentException("Variant selected for a disabled module");
        List<String> signatures = new ArrayList<>(); Set<Id> visited = new HashSet<>();
        for (Id id : enabled.stream().sorted().toList()) {
            ModuleSpec<?> module = modules.get(id);
            if (module == null) throw new IllegalArgumentException("Unknown module " + id);
            signatures.add(module.signature()); List<Id> recipe = new ArrayList<>(module.recipe());
            for (FactDefinition.Requirement<?> requirement : module.requires())
                definitionClosure(requirement.definition(), signatures, visited, new HashSet<>());
            Id variantId = selectedVariants.get(id);
            if (variantId != null) {
                VariantSpec<?> variant = variants.get(variantId);
                if (variant == null || !variant.baseModuleId().equals(id))
                    throw new IllegalArgumentException("Unknown/incompatible variant " + variantId);
                signatures.add(variant.signature());
                if (!recipe.containsAll(variant.recipeRestrictions())) throw new IllegalArgumentException("Invalid variant restriction");
                recipe.removeAll(variant.recipeRestrictions()); recipe.addAll(variant.recipeAdditions());
                for (FactDefinition.Requirement<?> requirement : variant.requiredFacts())
                    definitionClosure(requirement.definition(), signatures, visited, new HashSet<>());
            }
            for (Id operatorId : recipe) {
                ProcessOperator operator = operators.get(operatorId);
                if (operator == null) throw new IllegalArgumentException("Missing process executor " + operatorId);
                signatures.add(operator.signature());
                for (FactDefinition.Requirement<?> requirement : operator.requires())
                    definitionClosure(requirement.definition(), signatures, visited, new HashSet<>());
            }
        }
        return ExtensionTypes.hash("extension-definitions/2/" + EffectBundle.PHYSICAL_CONTRACT_VERSION + "/" + signatures.stream().distinct().sorted()
                .map(ExtensionTypes::token).toList());
    }
    private void definitionClosure(FactDefinition<?> definition, List<String> signatures, Set<Id> visited, Set<Id> path) {
        if (!path.add(definition.key())) throw new IllegalArgumentException("Cyclic provider definitions");
        if (visited.contains(definition.key())) { path.remove(definition.key()); return; }
        signatures.add(definition.signature()); List<FactProvider<?>> choices = providersFor(definition.key());
        if (choices.size() > 1) throw new IllegalArgumentException("Profile needs an explicit single fact authority");
        if (choices.isEmpty()) signatures.add("external-or-missing:" + definition.signature());
        else {
            FactProvider<?> producer = choices.getFirst(); signatures.add(producer.signature());
            for (FactDefinition.Requirement<?> requirement : producer.requires())
                definitionClosure(requirement.definition(), signatures, visited, path);
        }
        visited.add(definition.key()); path.remove(definition.key());
    }
    public ExtensionRegistry snapshot() {
        ExtensionRegistry copy = new ExtensionRegistry();
        copy.modules.putAll(modules); copy.operators.putAll(operators); copy.providers.putAll(providers);
        copy.variants.putAll(variants); copy.facts.putAll(facts);
        return copy;
    }
}
