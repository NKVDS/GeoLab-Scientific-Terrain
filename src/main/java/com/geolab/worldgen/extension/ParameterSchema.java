package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.Unit;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Predicate;

/** Only this module's bounded private controls; never a shared-fact override. */
public record ParameterSchema<P>(int version, Class<P> parameterType, Map<String,Field> fields,
        String resolverRevision, Resolver<P> resolver, Predicate<P> jointConstraints) {
    public ParameterSchema {
        if (version < 1) throw new IllegalArgumentException("Invalid parameter schema version");
        Objects.requireNonNull(parameterType); fields = Map.copyOf(fields);
        for (String key : fields.keySet()) ExtensionTypes.text(key, "private parameter name");
        ExtensionTypes.text(resolverRevision, "resolver revision");
        Objects.requireNonNull(resolver); Objects.requireNonNull(jointConstraints);
    }
    public record Field(Unit unit, double minimum, double maximum, double defaultValue,
            boolean randomAllowed, String scope) {
        public Field {
            Objects.requireNonNull(unit); ExtensionTypes.text(scope, "parameter scope");
            if (!Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum > maximum
                    || !Double.isFinite(defaultValue) || defaultValue < minimum || defaultValue > maximum)
                throw new IllegalArgumentException("Unbounded/invalid private control");
        }
        public void validate(double value) {
            if (!Double.isFinite(value) || value < minimum || value > maximum)
                throw new IllegalArgumentException("Private control outside hard bounds");
        }
    }
    @FunctionalInterface public interface Resolver<P> { P resolve(Input input); }
    public record Input(Map<String,Double> values, FactDefinition.Reader facts, ModuleRandom random) {
        public Input { values = Map.copyOf(values); Objects.requireNonNull(facts); Objects.requireNonNull(random); }
        public double value(String key) {
            Double value = values.get(key);
            if (value == null) throw new IllegalArgumentException("Unknown private control " + key);
            return value;
        }
    }
    public record Resolved<P>(P value, Map<String,Double> inputs) {
        public Resolved { Objects.requireNonNull(value); inputs = Map.copyOf(inputs); }
    }
    public Resolved<P> resolve(Map<String,Double> overrides, FactDefinition.Reader facts, ModuleRandom random) {
        Map<String,Double> values = new TreeMap<>();
        fields.forEach((key, field) -> values.put(key, field.defaultValue));
        overrides.forEach((key, value) -> {
            Field field = fields.get(key);
            if (field == null) throw new IllegalArgumentException("Unknown private control " + key);
            field.validate(value); values.put(key, value);
        });
        P value = resolver.resolve(new Input(values, facts, random));
        if (!parameterType.isInstance(value) || !jointConstraints.test(value))
            throw new IllegalArgumentException("Private parameter type/joint constraint failure");
        return new Resolved<>(value, values);
    }
    public String signature() {
        return version + "/" + parameterType.getName() + "/" + new TreeMap<>(fields) + "/" + resolverRevision;
    }
}
