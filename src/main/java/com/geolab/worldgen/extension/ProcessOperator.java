package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.List;
import java.util.Objects;
import java.util.Set;

public record ProcessOperator(Id id, String implementationVersion, int evaluationStage,
        List<FactDefinition.Requirement<?>> requires, Set<StateKey> reads, Set<StateKey> writes,
        Set<Id> after, int halo, WorkBudget budget, Set<Capability> capabilities, Executor executor) {
    public ProcessOperator {
        Objects.requireNonNull(id); ExtensionTypes.text(implementationVersion, "operator version");
        requires = List.copyOf(requires); reads = Set.copyOf(reads); writes = Set.copyOf(writes);
        after = Set.copyOf(after); Objects.requireNonNull(budget); capabilities = Set.copyOf(capabilities);
        Objects.requireNonNull(executor);
        if (evaluationStage < 0 || halo < 0 || after.contains(id))
            throw new IllegalArgumentException("Invalid operator stage/support/dependency");
    }
    public String signature() {
        return id + "/" + implementationVersion + "/" + evaluationStage + "/"
                + requires.stream().map(r -> r.definition().signature() + ":" + r.allowUncertain()).sorted().toList()
                + "/" + reads.stream().sorted().toList() + "/" + writes.stream().sorted().toList()
                + "/" + after.stream().sorted().toList() + "/" + halo + "/" + budget
                + "/" + capabilities.stream().sorted().toList();
    }
    @FunctionalInterface public interface Executor { EffectBundle execute(Context context); }
    public interface Context extends FactDefinition.Reader {
        Support support();
        Epoch epoch();
        Object parameters();
        default <P> P parameters(Class<P> type) { return type.cast(parameters()); }
        ModuleRandom random();
        EffectBundle.Provenance provenance();
        PhysicalState.Column column(Cell cell);
        double sourceVolume(String sourceId);
        double conductivity(Cell cell);
        EffectBundle.BasinHydro basin(String basinId);
        void consumeWork(long units);
    }
}
