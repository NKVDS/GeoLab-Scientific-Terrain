package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.Objects;
import java.util.function.Predicate;

public record FactDefinition<T>(Id key, int schemaVersion, Class<T> valueType, Unit unit,
        String semanticMeaning, Scale spatialScale, Epoch epoch, String validityRevision,
        Predicate<T> validity, Quality quality) {
    public FactDefinition {
        Objects.requireNonNull(key); Objects.requireNonNull(valueType); Objects.requireNonNull(unit);
        Objects.requireNonNull(spatialScale); Objects.requireNonNull(epoch); Objects.requireNonNull(validity);
        Objects.requireNonNull(quality);
        ExtensionTypes.text(semanticMeaning, "fact semantics");
        ExtensionTypes.text(validityRevision, "fact validity revision");
        if (schemaVersion < 1) throw new IllegalArgumentException("Invalid fact schema");
    }
    public String signature() {
        return key + "/" + schemaVersion + "/" + valueType.getName() + "/" + unit + "/"
                + spatialScale + "/" + ExtensionTypes.token(epoch) + "/" + validityRevision + "/"
                + quality + "/" + ExtensionTypes.token(semanticMeaning);
    }
    public void validate(FactValue<?> result) {
        Objects.requireNonNull(result);
        if (result instanceof FactValue.Present<?> present) validateValue(present.value());
        else if (result instanceof FactValue.Uncertain<?> uncertain) {
            validateValue(uncertain.lower()); validateValue(uncertain.upper());
            if (uncertain.lower() instanceof Number low && uncertain.upper() instanceof Number high
                    && low.doubleValue() > high.doubleValue())
                throw new IllegalArgumentException("Inverted uncertainty bounds for " + key);
        } else if (result instanceof FactValue.Invalid<?> invalid)
            throw new IllegalArgumentException("Invalid fact " + key + ": " + invalid.reason());
        else if (result instanceof FactValue.MissingProvider<?> missing && !key.equals(missing.key()))
            throw new IllegalArgumentException("Mismatched missing fact identity");
    }
    private void validateValue(Object value) {
        if (!valueType.isInstance(value) || !validity.test(valueType.cast(value)))
            throw new IllegalArgumentException("Type/range violation for " + key);
    }
    public record Requirement<T>(FactDefinition<T> definition, boolean allowUncertain) {
        public Requirement { Objects.requireNonNull(definition); }
        public Requirement(FactDefinition<T> definition) { this(definition, false); }
    }
    public interface Reader {
        <T> FactValue<T> fact(FactDefinition<T> definition);
        default <T> T present(FactDefinition<T> definition) {
            FactValue<T> result = fact(definition);
            if (result instanceof FactValue.Present<T> present) return present.value();
            throw new IllegalArgumentException("Fact is not present: " + definition.key() + " " + result);
        }
    }
}
