package com.geolab.worldgen.extension;

import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Legacy V4 adapters are explicit executors, not fictitious extension terrain implementations. */
public final class BuiltInModules {
    private BuiltInModules() {}
    public record NoParameters() {}
    public static Id id(Module module) { return new Id("geolab:" + module.name().toLowerCase(java.util.Locale.ROOT)); }
    public static Id operatorId(Module module) { return new Id(id(module) + "/native_v4"); }
    public static ExtensionRegistry registry() {
        ExtensionRegistry registry = new ExtensionRegistry();
        for (Module module : Module.values()) {
            Set<Capability> capabilities = capabilities(module);
            registry.registerModule(new ModuleSpec<>(id(module), "native-v4/1", 1,
                    "native-v4-" + module.name().toLowerCase(java.util.Locale.ROOT), Set.of(), Set.of(),
                    new ParameterSchema<>(1, NoParameters.class, Map.of(), "none/1",
                            input -> new NoParameters(), parameters -> true),
                    List.of(), List.of(operatorId(module)), capabilities, AbsencePolicy.SKIP_WITH_REASON, "native-effects/1",
                    observation -> new ModuleSpec.Detection(observation.effects().stream()
                            .anyMatch(effect -> !effect.neededCapabilities().isEmpty()), Set.of(), Map.of(),
                            "Native adapter must publish actual observed effects"), List.of("V4_NATIVE_ADAPTER")));
        }
        return registry;
    }
    public static ExtensionRegistry registerAdapter(ExtensionRegistry registry, Module module,
            ProcessOperator.Executor executor) {
        return registry.registerOperator(new ProcessOperator(operatorId(module), "native-v4/1", module.ordinal(),
                List.of(), Set.of(StateKey.GEOMETRY, StateKey.MATERIAL, StateKey.INVENTORY,
                        StateKey.BASIN, StateKey.HYDROLOGY, StateKey.TOPOLOGY),
                EnumSet.allOf(StateKey.class), Set.of(), 0, new WorkBudget(1_048_576, 4_194_304),
                capabilities(module), executor));
    }
    private static Set<Capability> capabilities(Module module) {
        return switch (module) {
            case PEAK_RIDGE, MOUNTAIN -> Set.of(Capability.GEOMETRY, Capability.TOPOLOGY);
            case REGIONAL, LAKES -> Set.of(Capability.GEOMETRY, Capability.HYDROLOGY, Capability.TOPOLOGY);
            case DEBRIS, ANCIENT_ICE, RELICT_TONGUE, FLUVIAL -> Set.of(Capability.GEOMETRY,
                    Capability.MATERIAL, Capability.TRANSPORT, Capability.HYDROLOGY, Capability.TOPOLOGY);
        };
    }
}
