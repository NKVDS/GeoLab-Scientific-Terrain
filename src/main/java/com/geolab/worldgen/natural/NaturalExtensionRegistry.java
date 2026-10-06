package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.extension.*;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

/** Explicit native adapters. An absent measured native result is not a no-op
 * executor or a generated landform; it is a missing typed process input. */
public final class NaturalExtensionRegistry {
    public static final String ADAPTER_VERSION = "natural-native-effects-v1";
    private static final List<Consumer<ExtensionRegistry>> CONTRIBUTIONS = new ArrayList<>();
    private NaturalExtensionRegistry() {}

    public record NativeEffect(List<EffectBundle.ColumnDelta> geometry,
            List<EffectBundle.MaterialBody> materials, List<EffectBundle.Transfer> transfers,
            Map<String,EffectBundle.BasinHydro> hydro, Map<Cell,String> drainage,
            Set<String> ports, Set<StateKey> invalidations, Map<Cell,PhysicalState.Column> before,
            String nativeFingerprint) {
        public NativeEffect {
            geometry=List.copyOf(geometry); materials=List.copyOf(materials); transfers=List.copyOf(transfers);
            hydro=Map.copyOf(hydro); drainage=Map.copyOf(drainage); ports=Set.copyOf(ports);
            invalidations=Set.copyOf(invalidations); before=Map.copyOf(before);
            ExtensionTypes.text(nativeFingerprint,"native process witness");
        }
    }

    public static FactDefinition<NativeEffect> nativeFact(Module module) {
        return new FactDefinition<>(new Id("geolab:native_effect/"+module.name().toLowerCase(java.util.Locale.ROOT)),
                1,NativeEffect.class,Unit.NONE,"Exact independently compiled native physical transaction; no inferred stock",
                Scale.FEATURE,new Epoch("native-"+module.name().toLowerCase(java.util.Locale.ROOT),module.ordinal()),
                ADAPTER_VERSION,effect->effect.nativeFingerprint()!=null,Quality.PROXY);
    }

    public static synchronized void registerContribution(Consumer<ExtensionRegistry> contribution) {
        CONTRIBUTIONS.add(java.util.Objects.requireNonNull(contribution));
    }

    public static synchronized ExtensionRegistry registry() {
        var registry=new ExtensionRegistry();
        BuiltInModules.registry().modules().values().forEach(spec->registry.registerModule(
                spec.id().equals(BuiltInModules.id(Module.REGIONAL))||spec.id().equals(BuiltInModules.id(Module.MOUNTAIN))
                        ? heightOnly(spec):spec));
        for(Module module:Module.values()) {
            var fact=nativeFact(module);
            var capabilities=registry.modules().get(BuiltInModules.id(module)).capabilities();
            registry.registerOperator(new ProcessOperator(BuiltInModules.operatorId(module),ADAPTER_VERSION,module.ordinal(),
                    List.of(new FactDefinition.Requirement<>(fact)),EnumSet.allOf(StateKey.class),
                    EnumSet.allOf(StateKey.class),Set.of(),0,new WorkBudget(1_048_576,4_194_304),capabilities,context->{
                var effect=context.present(fact);
                for(var observed:effect.before().entrySet()) {
                    context.consumeWork(1);
                    if(!context.column(observed.getKey()).equals(observed.getValue()))
                        throw new IllegalArgumentException("Native input changed before process "+module);
                }
                return new EffectBundle(effect.geometry(),effect.materials(),effect.transfers(),effect.hydro(),
                        effect.drainage(),effect.ports(),context.support(),context.epoch(),context.provenance(),effect.invalidations());
            }));
        }
        CONTRIBUTIONS.forEach(contribution->contribution.accept(registry));
        return registry;
    }

    private static <P> ModuleSpec<P> heightOnly(ModuleSpec<P> spec) {
        return new ModuleSpec<>(spec.id(),"natural-height-realization/1",spec.moduleRandomRevision(),spec.genesis(),
                spec.materialTags(),spec.shapeTags(),spec.privateParameters(),spec.requires(),spec.recipe(),
                Set.of(Capability.GEOMETRY),spec.absencePolicy(),spec.detectorVersion(),spec.detector(),spec.evidenceRefs());
    }

    public static ScientificGenerationOptions defaults() {
        var selections=new TreeMap<String,ScientificGenerationOptions.ModuleSelection>();
        for(Module module:Module.values()) selections.put(BuiltInModules.id(module).value(),
                ScientificGenerationOptions.ModuleSelection.defaults());
        return options(selections);
    }

    public static ScientificGenerationOptions options(Map<String,ScientificGenerationOptions.ModuleSelection> selections) {
        var enabled=new java.util.TreeSet<Id>(); var variants=new TreeMap<Id,Id>();
        selections.forEach((id,selection)->{
            var key=new Id(id);enabled.add(key);
            if(selection.variantId()!=null) variants.put(key,new Id(selection.variantId()));
        });
        return ScientificGenerationOptions.natural(selections,registry().definitionSignature(enabled,variants));
    }

    public static ScientificGenerationOptions regionalAlpineDefaults() {
        var defaults=defaults();
        return ScientificGenerationOptions.regionalAlpineWater(defaults.naturalSelections(),defaults.definitionsFingerprint());
    }

    public static ScientificGenerationOptions regionalAlpineOptions(Map<String,ScientificGenerationOptions.ModuleSelection> selections) {
        var natural = options(selections);
        return ScientificGenerationOptions.regionalAlpine(selections, natural.definitionsFingerprint());
    }

    public static void requireDefinitions(ScientificGenerationOptions options,ExtensionRegistry registry) {
        var enabled=new java.util.TreeSet<Id>();var variants=new TreeMap<Id,Id>();
        options.naturalSelections().forEach((id,selection)->{
            var key=new Id(id);enabled.add(key);
            if(selection.variantId()!=null) variants.put(key,new Id(selection.variantId()));
        });
        if(!options.definitionsFingerprint().equals(registry.definitionSignature(enabled,variants)))
            throw new IllegalArgumentException("Saved natural extension definitions have changed");
    }
}
