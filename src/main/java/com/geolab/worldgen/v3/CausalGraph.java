package com.geolab.worldgen.v3;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.Set;

/**
 * A bounded, static, typed event compiler. No game state, ticks, mutable RNG,
 * block access or implicit module ordering. This is the generation contract;
 * individual scientific operators and their geometry must be independently tested.
 */
public final class CausalGraph {
    public static final int MAX_EVENTS = 512;
    public static final int MAX_TOTAL_WORK = 1_000_000;
    public enum Scale { WORLD, RANGE, MASSIF, LANDFORM, LOCAL }
    public enum Kind { FACT, PROCESS, OBSERVATION, PRESENTATION, WATER }
    public enum Unit { NONE, RATIO, BLOCK_LENGTH, BLOCK_AREA, BLOCK_VOLUME, RADIANS, MODEL_FLUX }
    public enum Channel { BEDROCK, SEDIMENT, MATERIAL, WATER, VOID, TRANSPORT }

    /** Supported fact values are immutable numbers, text and immutable domain records. */
    public record Key<T>(String id, Class<T> type, Unit unit) {
        public Key {
            identifier(id);
            if (type == null || unit == null) throw new IllegalArgumentException("Incomplete fact key");
        }
        private void check(Object value) {
            if (!type.isInstance(value)) throw new IllegalArgumentException("Wrong value type for " + id);
            if (value instanceof Number n && !Double.isFinite(n.doubleValue())) throw new IllegalArgumentException("Non-finite fact " + id);
            if (unit == Unit.RATIO && value instanceof Number n && (n.doubleValue() < 0 || n.doubleValue() > 1))
                throw new IllegalArgumentException("Ratio outside [0,1]: " + id);
        }
    }

    public record Parameter(Unit unit, double minimum, double maximum) {
        public Parameter {
            if (unit == null || !Double.isFinite(minimum) || !Double.isFinite(maximum) || minimum > maximum)
                throw new IllegalArgumentException("Invalid private parameter range");
            if (unit == Unit.RATIO && (minimum < 0 || maximum > 1))
                throw new IllegalArgumentException("Invalid ratio parameter range");
        }
        private void check(double value) {
            if (!Double.isFinite(value) || value < minimum || value > maximum)
                throw new IllegalArgumentException("Private parameter outside schema: " + value);
        }
    }

    public record Bounds(double minX, double minY, double minZ, double maxX, double maxY, double maxZ) {
        public Bounds {
            for (double d : new double[]{minX, minY, minZ, maxX, maxY, maxZ})
                if (!Double.isFinite(d)) throw new IllegalArgumentException("Non-finite support bounds");
            if (minX > maxX || minY > maxY || minZ > maxZ) throw new IllegalArgumentException("Reversed support");
        }
        public boolean contains(Bounds b) {
            return minX <= b.minX && minY <= b.minY && minZ <= b.minZ
                    && maxX >= b.maxX && maxY >= b.maxY && maxZ >= b.maxZ;
        }
    }

    /** Effects carry an audit quantity; actual shape/material values use typed output facts. */
    public record Effect(Channel channel, Bounds support, double amount) {
        public Effect {
            if (channel == null || support == null || !Double.isFinite(amount))
                throw new IllegalArgumentException("Invalid event effect");
        }
    }

    @FunctionalInterface public interface Operator { Outcome evaluate(Context context); }

    public record Spec(String id, Scale scale, Kind kind, int phase,
                       Map<String, Key<?>> inputs, Map<String, Key<?>> outputs,
                       Map<String, Parameter> parameters, Set<Channel> writes,
                       int maxWork, Operator operator) {
        public Spec {
            identifier(id);
            if (scale == null || kind == null || phase < 0 || maxWork < 1
                    || maxWork > MAX_TOTAL_WORK || operator == null)
                throw new IllegalArgumentException("Incomplete event spec " + id);
            inputs = Map.copyOf(inputs);
            outputs = Map.copyOf(outputs);
            parameters = Map.copyOf(parameters);
            writes = Set.copyOf(writes);
            for (String port : inputs.keySet()) port(port);
            for (String port : outputs.keySet()) port(port);
            for (String parameter : parameters.keySet()) port(parameter);
            if ((kind == Kind.FACT || kind == Kind.OBSERVATION) && !writes.isEmpty())
                throw new IllegalArgumentException("Fact/observation may not alter physical state");
            if (kind == Kind.WATER && !Set.of(Channel.WATER).containsAll(writes))
                throw new IllegalArgumentException("Water solver may not build banks or carve bedrock");
            if (kind == Kind.PRESENTATION && !Set.of(Channel.MATERIAL, Channel.WATER).containsAll(writes))
                throw new IllegalArgumentException("Presentation may not change approved terrain");
        }
    }

    public record Ref(String eventId, String port) {
        public Ref {
            identifier(eventId);
            CausalGraph.port(port);
        }
    }
    public record External(Key<?> key, Object value) {
        public External { key.check(value); }
    }

    public record Event(String id, String specId, String ownerId, Map<String, Ref> inputs,
                        Map<String, Double> parameters, Bounds support, int randomRevision) {
        public Event {
            identifier(id); identifier(specId); identifier(ownerId);
            if (support == null || randomRevision < 0) throw new IllegalArgumentException("Invalid event identity");
            inputs = Map.copyOf(inputs);
            parameters = Map.copyOf(parameters);
        }
    }

    public sealed interface Outcome permits Accepted, Absent { int work(); }
    public record Accepted(Map<String, Object> facts, List<Effect> effects, int work) implements Outcome {
        public Accepted { facts = Map.copyOf(facts); effects = List.copyOf(effects); }
    }
    public record Absent(String reason, int work) implements Outcome {
        public Absent {
            if (reason == null || reason.isBlank()) throw new IllegalArgumentException("Absence requires a reason");
        }
    }
    public record Evaluated(Event event, Outcome outcome) {}
    public record Result(List<Evaluated> events, Map<Ref, External> facts, int totalWork) {
        public Result { events = List.copyOf(events); facts = Map.copyOf(facts); }
    }

    /** The operator can read only its declared ports and parameters. */
    public static final class Context {
        private final Spec spec;
        private final Event event;
        private final long worldSeed;
        private final int coreRandomRevision;
        private final int availableWork;
        private final Map<String, Object> values;
        private final Set<String> usedInputs = new HashSet<>(), usedParameters = new HashSet<>();
        private int charged;

        private Context(Spec spec, Event event, Map<String, Object> values, long seed, int coreRevision, int remainingWork) {
            this.spec = spec; this.event = event; this.values = Map.copyOf(values);
            worldSeed = seed; coreRandomRevision = coreRevision;
            availableWork = Math.min(spec.maxWork, remainingWork);
        }
        public <T> T read(String role, Class<T> type) {
            Key<?> key = spec.inputs.get(role);
            if (key == null || !key.type.equals(type)) throw new IllegalArgumentException("Undeclared or mistyped read " + role);
            usedInputs.add(role);
            return type.cast(values.get(role));
        }
        public double parameter(String name) {
            if (!spec.parameters.containsKey(name)) throw new IllegalArgumentException("Undeclared parameter " + name);
            usedParameters.add(name);
            return event.parameters.get(name);
        }
        public Bounds support() { return event.support; }
        public String ownerId() { return event.ownerId; }
        public String eventId() { return event.id; }
        public double random(String parameterSalt, int attempt) {
            return eventRandom(worldSeed,coreRandomRevision,event.ownerId,spec.id,event.id,event.randomRevision,parameterSalt,attempt);
        }
        /** Operators must charge iterative work before performing it. No wall-clock fallback. */
        public void charge(int units) {
            if (units < 0 || (long) charged + units > availableWork)
                throw new IllegalStateException("Event work budget exceeded: " + event.id);
            charged += units;
        }
    }

    private final Map<String, Spec> registry;

    /** Same draw for cheap eligibility and expensive compilation; no second lottery. */
    public static double eventRandom(long worldSeed,int coreRevision,String ownerId,String specId,String eventId,int randomRevision,String salt,int attempt){
        port(salt);
        if(attempt<0||attempt>1024)throw new IllegalArgumentException("Invalid deterministic attempt");
        long seed=mix(worldSeed^coreRevision);
        for(String part:List.of(ownerId,specId,eventId,salt))seed=mix(seed^textHash(part));
        return (mix(seed^((long)randomRevision<<32)^attempt)>>>11)*0x1.0p-53;
    }

    public CausalGraph(List<Spec> specs) {
        Map<String, Spec> result = new HashMap<>();
        Map<String, Key<?>> factTypes = new HashMap<>();
        for (Spec spec : specs) {
            if (result.put(spec.id, spec) != null) throw new IllegalArgumentException("Duplicate spec " + spec.id);
            for (Key<?> key : concat(spec.inputs.values(), spec.outputs.values())) {
                Key<?> previous = factTypes.putIfAbsent(key.id, key);
                if (previous != null && !previous.equals(key)) throw new IllegalArgumentException("Conflicting fact definition " + key.id);
            }
        }
        registry = Map.copyOf(result);
    }

    public Result evaluate(long seed, int coreRandomRevision, List<Event> events, Map<Ref, External> external) {
        if (events.size() > MAX_EVENTS || coreRandomRevision < 0)
            throw new IllegalArgumentException("Invalid graph budget/revision");
        Map<String, Event> byId = new HashMap<>();
        for (Event e : events) {
            if (byId.put(e.id, e) != null) throw new IllegalArgumentException("Duplicate event " + e.id);
            Spec spec = spec(e.specId);
            if (!spec.inputs.keySet().equals(e.inputs.keySet()) || !spec.parameters.keySet().equals(e.parameters.keySet()))
                throw new IllegalArgumentException("Incomplete/unknown input or parameter in " + e.id);
            e.parameters.forEach((name, value) -> spec.parameters.get(name).check(value));
        }
        for (Ref ref : external.keySet()) if (byId.containsKey(ref.eventId))
            throw new IllegalArgumentException("External fact shadows an event: " + ref);

        Map<String, Set<String>> dependencies = new HashMap<>(), children = new HashMap<>();
        for (Event event : events) {
            Spec consumer = spec(event.specId);
            Set<String> parents = new HashSet<>();
            for (var binding : event.inputs.entrySet()) {
                Ref ref = binding.getValue();
                Key<?> expected = consumer.inputs.get(binding.getKey());
                Key<?> actual;
                if (byId.containsKey(ref.eventId)) {
                    Spec producer = spec(byId.get(ref.eventId).specId);
                    if (producer.phase > consumer.phase || producer.scale.ordinal() > consumer.scale.ordinal())
                        throw new IllegalArgumentException("Backward phase/scale dependency " + event.id);
                    actual = producer.outputs.get(ref.port);
                    parents.add(ref.eventId);
                } else {
                    External supplied = external.get(ref);
                    if (supplied == null) throw new IllegalArgumentException("Missing fact provider " + ref);
                    actual = supplied.key;
                }
                if (!expected.equals(actual)) throw new IllegalArgumentException("Fact type/unit/meaning mismatch " + ref);
            }
            dependencies.put(event.id, parents);
            for (String parent : parents) children.computeIfAbsent(parent, ignored -> new HashSet<>()).add(event.id);
        }

        PriorityQueue<String> ready = new PriorityQueue<>();
        dependencies.forEach((id, parents) -> { if (parents.isEmpty()) ready.add(id); });
        List<Event> ordered = new ArrayList<>();
        while (!ready.isEmpty()) {
            String id = ready.remove();
            ordered.add(byId.get(id));
            for (String child : children.getOrDefault(id, Set.of())) {
                Set<String> parents = dependencies.get(child);
                parents.remove(id);
                if (parents.isEmpty()) ready.add(child);
            }
        }
        // Validate the whole graph before evaluating any operator.
        if (ordered.size() != events.size()) throw new IllegalArgumentException("Cyclic causal graph");

        Map<Ref, External> facts = new HashMap<>(external);
        Map<String, String> absences = new HashMap<>();
        List<Evaluated> evaluated = new ArrayList<>();
        int work = 0;
        for (Event event : ordered) {
            Spec spec = spec(event.specId);
            String absentParent = event.inputs.values().stream().map(Ref::eventId)
                    .filter(absences::containsKey).sorted().findFirst().orElse(null);
            Outcome outcome;
            if (absentParent != null) {
                outcome = new Absent("parent_not_applicable:" + absentParent + ":" + absences.get(absentParent), 0);
            } else {
                Map<String, Object> values = new HashMap<>();
                event.inputs.forEach((role, ref) -> values.put(role, facts.get(ref).value));
                Context context = new Context(spec, event, values, seed, coreRandomRevision, MAX_TOTAL_WORK - work);
                outcome = spec.operator.evaluate(context);
                if (outcome == null || outcome.work() < context.charged || outcome.work() < 0 || outcome.work() > context.availableWork)
                    throw new IllegalStateException("Invalid work accounting: " + event.id);
                if (outcome instanceof Accepted accepted) {
                    if (!context.usedInputs.equals(spec.inputs.keySet()) || !context.usedParameters.equals(spec.parameters.keySet()))
                        throw new IllegalStateException("Unconsumed declared input/parameter: " + event.id);
                    if (!accepted.facts.keySet().equals(spec.outputs.keySet()))
                        throw new IllegalStateException("Missing/undeclared output fact: " + event.id);
                    if (spec.kind == Kind.PROCESS && accepted.effects.isEmpty())
                        throw new IllegalStateException("Physical process with no physical effects: " + event.id);
                    for (Effect effect : accepted.effects) {
                        if (!spec.writes.contains(effect.channel) || !event.support.contains(effect.support))
                            throw new IllegalStateException("Undeclared write or out-of-support effect: " + event.id);
                    }
                    accepted.facts.forEach((port, value) -> {
                        Key<?> key = spec.outputs.get(port);
                        key.check(value);
                        facts.put(new Ref(event.id, port), new External(key, value));
                    });
                }
            }
            if ((long) work + outcome.work() > MAX_TOTAL_WORK) throw new IllegalStateException("Graph work budget exceeded");
            work += outcome.work();
            if (outcome instanceof Absent absent) absences.put(event.id, absent.reason);
            evaluated.add(new Evaluated(event, outcome));
        }
        return new Result(evaluated, facts, work);
    }

    private Spec spec(String id) {
        Spec spec = registry.get(id);
        if (spec == null) throw new IllegalArgumentException("Missing event executor " + id);
        return spec;
    }
    private static List<Key<?>> concat(java.util.Collection<Key<?>> a, java.util.Collection<Key<?>> b) {
        List<Key<?>> result = new ArrayList<>(a); result.addAll(b); return result;
    }
    private static void identifier(String value) {
        if (value == null || !value.matches("[a-z0-9_.-]+:[a-z0-9_./-]+"))
            throw new IllegalArgumentException("Invalid namespaced identity: " + value);
    }
    private static void port(String value) {
        if (value == null || !value.matches("[a-z][a-z0-9_]*")) throw new IllegalArgumentException("Invalid port: " + value);
    }
    private static long textHash(String text) {
        long hash = 0xcbf29ce484222325L;
        for (byte b : text.getBytes(StandardCharsets.UTF_8)) hash = (hash ^ (b & 255)) * 0x100000001b3L;
        return hash;
    }
    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xbf58476d1ce4e5b9L;
        value = (value ^ (value >>> 27)) * 0x94d049bb133111ebL;
        return value ^ (value >>> 31);
    }
}
