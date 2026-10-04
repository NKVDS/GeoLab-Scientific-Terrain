package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/** Open namespace registry identity, independent of the legacy core Module enum. */
public record ModuleSpec<P>(Id id, String moduleVersion, int moduleRandomRevision,
        String genesis, Set<String> materialTags, Set<String> shapeTags, ParameterSchema<P> privateParameters,
        List<FactDefinition.Requirement<?>> requires, List<Id> recipe,
        Set<Capability> capabilities, AbsencePolicy absencePolicy, String detectorVersion, Detector detector, List<String> evidenceRefs) {
    public ModuleSpec {
        Objects.requireNonNull(id); ExtensionTypes.text(moduleVersion, "module version");
        if (moduleRandomRevision < 1) throw new IllegalArgumentException("Invalid module random revision");
        ExtensionTypes.text(genesis, "genesis"); materialTags = Set.copyOf(materialTags); shapeTags = Set.copyOf(shapeTags);
        Objects.requireNonNull(privateParameters); requires = List.copyOf(requires); recipe = List.copyOf(recipe);
        if (recipe.isEmpty() || Set.copyOf(recipe).size() != recipe.size())
            throw new IllegalArgumentException("Module needs a nonduplicated executable recipe");
        capabilities = Set.copyOf(capabilities); Objects.requireNonNull(absencePolicy); Objects.requireNonNull(detector);
        ExtensionTypes.text(detectorVersion, "detector version");
        evidenceRefs = List.copyOf(evidenceRefs);
    }
    public String signature() {
        return id + "/" + moduleVersion + "/" + moduleRandomRevision + "/" + privateParameters.signature()
                + "/" + requires.stream().map(r -> r.definition().signature() + ":" + r.allowUncertain()).sorted().toList()
                + "/" + recipe + "/" + capabilities.stream().sorted().toList() + "/" + absencePolicy
                + "/" + ExtensionTypes.token(genesis) + "/" + materialTags.stream().sorted().toList()
                + "/" + shapeTags.stream().sorted().toList() + "/" + detectorVersion;
    }
    @FunctionalInterface public interface Detector { Detection detect(Observation observation); }
    public record Observation(PhysicalState.Snapshot state, Support support, Epoch epoch, List<EffectBundle> effects) {
        public Observation { effects = List.copyOf(effects); }
    }
    public record Detection(boolean matches, Set<String> measuredTags, java.util.Map<String,Double> measurements,
            String reason) {
        public Detection {
            measuredTags = Set.copyOf(measuredTags); measurements = java.util.Map.copyOf(measurements);
            ExtensionTypes.text(reason, "detector result reason");
            if (measurements.values().stream().anyMatch(value -> !Double.isFinite(value)))
                throw new IllegalArgumentException("Invalid measurement");
        }
    }
}
