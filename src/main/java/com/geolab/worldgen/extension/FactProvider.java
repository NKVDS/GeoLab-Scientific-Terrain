package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.List;
import java.util.Objects;

/** A deterministic, finite, local producer. Each output key has a selected authority. */
public record FactProvider<T>(Id id, String implementationVersion, FactDefinition<T> provides,
        List<FactDefinition.Requirement<?>> requires, int evaluationStage, int halo,
        WorkBudget budget, List<String> evidenceRefs, Evaluator<T> evaluator) {
    public FactProvider {
        Objects.requireNonNull(id); ExtensionTypes.text(implementationVersion, "provider version");
        Objects.requireNonNull(provides); requires = List.copyOf(requires);
        Objects.requireNonNull(budget); evidenceRefs = List.copyOf(evidenceRefs);
        Objects.requireNonNull(evaluator);
        if (halo < 0 || evaluationStage < provides.epoch().stage())
            throw new IllegalArgumentException("Invalid provider support/stage");
    }
    public String signature() {
        return id + "/" + implementationVersion + "/" + provides.signature() + "/"
                + requires.stream().map(r -> r.definition().signature() + ":" + r.allowUncertain()).sorted().toList()
                + "/" + evaluationStage + "/" + halo + "/" + budget;
    }
    @FunctionalInterface public interface Evaluator<T> { FactValue<T> evaluate(Context context); }
    public interface Context extends FactDefinition.Reader {
        Support support();
        void consumeWork(long units);
    }
}
