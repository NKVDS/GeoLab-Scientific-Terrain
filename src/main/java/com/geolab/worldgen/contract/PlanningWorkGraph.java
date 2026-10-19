package com.geolab.worldgen.contract;

import com.geolab.worldgen.performance.PlanningCancellation;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.concurrent.CancellationException;
import java.util.concurrent.RejectedExecutionException;

/** Dependency-closed, bounded work admission followed by mandatory phased preflight. */
public final class PlanningWorkGraph {
    public enum Outcome { PASS, REJECT, UNKNOWN }
    public enum TraceKind { COMPONENT, GATE }

    public record Verdict(Outcome outcome, List<String> reasons) {
        public Verdict {
            Objects.requireNonNull(outcome, "outcome");
            reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
            reasons.forEach(reason -> text(reason, "reason"));
            if (outcome != Outcome.PASS && reasons.isEmpty()) {
                throw new IllegalArgumentException("Non-pass verdict needs a reason");
            }
        }
        public static Verdict pass() { return new Verdict(Outcome.PASS, List.of()); }
        public static Verdict unknown(String reason) { return new Verdict(Outcome.UNKNOWN, List.of(reason)); }
        public static Verdict reject(String reason) { return new Verdict(Outcome.REJECT, List.of(reason)); }
    }

    /** Providers must return immutable values; the graph freezes the containers only. */
    @FunctionalInterface public interface Work { Object run(Map<String, Object> completed); }
    @FunctionalInterface public interface Check { Verdict run(Map<String, Object> completed); }

    /** A null provider represents an explicitly unimplemented capability. */
    public record Component(String id, PlanningLayer layer, DetectorPhase phase,
                            List<String> dependencies, LayerAvailability availability,
                            long workUnits, Work provider) {
        public Component {
            id = text(id, "component id");
            Objects.requireNonNull(layer, "layer");
            Objects.requireNonNull(phase, "phase");
            Objects.requireNonNull(availability, "availability");
            dependencies = List.copyOf(new TreeSet<>(Objects.requireNonNull(dependencies, "dependencies")));
            dependencies.forEach(dependency -> text(dependency, "dependency"));
            if (phase.ordinalValue() == 0) throw new IllegalArgumentException("D0 is reserved for admission gates");
            if (workUnits < 0) throw new IllegalArgumentException("Negative work units: " + id);
        }
    }

    /** Missing inputs record UNKNOWN without invoking a computational check body. */
    public record Gate(String id, DetectorPhase phase, List<String> requiredComponents, Check check) {
        public Gate {
            id = text(id, "gate id");
            Objects.requireNonNull(phase, "phase");
            requiredComponents = List.copyOf(new TreeSet<>(Objects.requireNonNull(requiredComponents, "requiredComponents")));
            requiredComponents.forEach(required -> text(required, "gate required component"));
            Objects.requireNonNull(check, "check");
        }
        public Gate(String id, DetectorPhase phase, Check check) { this(id, phase, List.of(), check); }
    }

    public record Limits(int maximumNodes, long maximumWorkUnits) {
        public Limits {
            if (maximumNodes < 0 || maximumWorkUnits < 0) throw new IllegalArgumentException("Negative admission limit");
        }
    }

    public record Counts(int registeredNodes, int requestedRoots, int activatedNodes,
                         long plannedWorkUnits, int executedNodes, long executedWorkUnits,
                         int requiredGates, int checkedGates) { }

    public record TraceEntry(TraceKind kind, String id, PlanningLayer layer,
                             DetectorPhase phase, Outcome outcome, List<String> reasons) {
        public TraceEntry { reasons = List.copyOf(reasons); }
    }

    public static final class Activation {
        private final PlanningWorkGraph graph;
        private final List<Component> components;
        private final Verdict verdict;
        private final Counts counts;

        private Activation(PlanningWorkGraph graph, List<Component> components, Verdict verdict, Counts counts) {
            this.graph = graph;
            this.components = List.copyOf(components);
            this.verdict = verdict;
            this.counts = counts;
        }
        public List<Component> components() { return components; }
        public List<String> componentIds() { return components.stream().map(Component::id).toList(); }
        public Verdict verdict() { return verdict; }
        public Counts counts() { return counts; }
        public boolean admitted() { return verdict.outcome() == Outcome.PASS; }
    }

    public record Execution(Verdict verdict, Map<String, Object> values,
                            List<TraceEntry> trace, Counts counts) {
        public Execution {
            Objects.requireNonNull(verdict, "verdict");
            values = Map.copyOf(values);
            trace = List.copyOf(trace);
            Objects.requireNonNull(counts, "counts");
        }
        public boolean publishable() { return verdict.outcome() == Outcome.PASS; }
    }

    private static final Comparator<Component> ORDER = Comparator
            .comparingInt((Component component) -> component.phase().ordinalValue())
            .thenComparing(Comparator.comparingInt((Component component) -> component.layer().number()).reversed())
            .thenComparing(Component::id);
    private final Map<String, Component> components;
    private final List<Component> ordered;
    private final List<Gate> gates;

    public PlanningWorkGraph(Collection<Component> components, Collection<Gate> gates) {
        TreeMap<String, Component> indexed = new TreeMap<>();
        for (Component component : Objects.requireNonNull(components, "components")) {
            Objects.requireNonNull(component, "component");
            if (indexed.putIfAbsent(component.id(), component) != null) {
                throw new IllegalArgumentException("Duplicate component: " + component.id());
            }
        }
        this.components = Map.copyOf(indexed);
        this.ordered = topologicalOrder(indexed);
        Set<String> gateIds = new LinkedHashSet<>();
        List<Gate> checks = new ArrayList<>(Objects.requireNonNull(gates, "gates"));
        for (Gate gate : checks) {
            Objects.requireNonNull(gate, "gate");
            if (!gateIds.add(gate.id())) throw new IllegalArgumentException("Duplicate gate: " + gate.id());
            for (String required : gate.requiredComponents()) {
                Component component = indexed.get(required);
                if (component != null && component.phase().ordinalValue() > gate.phase().ordinalValue()) {
                    throw new IllegalArgumentException("Gate prerequisite is scheduled after check: " + gate.id());
                }
            }
        }
        checks.sort(Comparator.comparingInt((Gate gate) -> gate.phase().ordinalValue()).thenComparing(Gate::id));
        this.gates = List.copyOf(checks);
    }

    public Activation activate(ActivationProfile profile, Collection<String> requestedFeatures, Limits limits) {
        return activate(profile, requestedFeatures, limits, false);
    }

    /** Full-world intent requires a working selected capability in every layer. */
    public Activation activateFull(ActivationProfile profile, Limits limits) {
        return activate(profile, components.keySet(), limits, true);
    }

    private Activation activate(ActivationProfile profile, Collection<String> requestedFeatures,
                                Limits limits, boolean full) {
        Objects.requireNonNull(profile, "profile");
        Objects.requireNonNull(limits, "limits");
        Set<String> roots = new TreeSet<>(Objects.requireNonNull(requestedFeatures, "requestedFeatures"));
        roots.forEach(root -> text(root, "requested feature"));
        Set<String> selected = new TreeSet<>();
        List<String> pending = new ArrayList<>(roots);
        List<String> reasons = new ArrayList<>();
        for (int index = 0; index < pending.size(); index++) {
            String id = pending.get(index);
            if (!selected.add(id)) continue;
            Component component = components.get(id);
            if (component == null) reasons.add("Missing requested capability: " + id);
            else pending.addAll(component.dependencies());
        }
        List<Component> activated = ordered.stream().filter(component -> selected.contains(component.id())).toList();
        long work = 0;
        for (Component component : activated) {
            if (profile.state(component.layer()) != LayerAvailability.ACTIVE) {
                reasons.add("Required layer " + component.layer() + " is " + profile.state(component.layer()) + ": " + component.id());
            }
            if (component.availability() != LayerAvailability.ACTIVE || component.provider() == null) {
                reasons.add("Required capability is unavailable: " + component.id());
            }
            try { work = Math.addExact(work, component.workUnits()); }
            catch (ArithmeticException overflow) { work = Long.MAX_VALUE; reasons.add("Declared work overflow"); }
        }
        if (full) {
            for (PlanningLayer layer : PlanningLayer.values()) {
                if (!profile.active(layer) || activated.stream().noneMatch(component -> component.layer() == layer
                        && component.availability() == LayerAvailability.ACTIVE && component.provider() != null)) {
                    reasons.add("Full-world intent lacks required layer capability: " + layer);
                }
            }
        }
        if (selected.size() > limits.maximumNodes()) reasons.add("Activated node admission limit exceeded");
        if (work > limits.maximumWorkUnits()) reasons.add("Declared work admission limit exceeded");
        Verdict verdict = reasons.isEmpty() ? Verdict.pass() : new Verdict(Outcome.UNKNOWN, reasons);
        return new Activation(this, activated, verdict,
                new Counts(components.size(), roots.size(), activated.size(), work, 0, 0, gates.size(), 0));
    }

    /** Non-pass results stop suppliers, but never skip the independent mandatory checks. */
    public Execution execute(Activation activation) {
        Objects.requireNonNull(activation, "activation");
        if (activation.graph != this) throw new IllegalArgumentException("Activation belongs to another graph");
        Map<String, Object> values = new LinkedHashMap<>();
        List<TraceEntry> trace = new ArrayList<>();
        List<String> reasons = new ArrayList<>(activation.verdict().reasons());
        Outcome outcome = activation.verdict().outcome();
        int executed = 0;
        long executedWork = 0;
        int checked = 0;
        List<DetectorPhase> phases = List.of(DetectorPhase.values()).stream()
                .sorted(Comparator.comparingInt(DetectorPhase::ordinalValue)).toList();
        for (DetectorPhase phase : phases) {
            for (Component component : activation.components()) {
                if (component.phase() != phase || outcome != Outcome.PASS) continue;
                executed++;
                executedWork += component.workUnits();
                Verdict result = Verdict.pass();
                try {
                    Object value = component.provider().run(Map.copyOf(values));
                    if (value == null) result = Verdict.unknown("Provider returned no value: " + component.id());
                    else values.put(component.id(), value);
                } catch (RuntimeException failure) {
                    rethrowControlFailure(failure);
                    result = Verdict.unknown("Provider failed: " + component.id() + " (" + diagnostic(failure) + ")");
                }
                trace.add(new TraceEntry(TraceKind.COMPONENT, component.id(), component.layer(), phase, result.outcome(), result.reasons()));
                outcome = combine(outcome, result.outcome());
                reasons.addAll(result.reasons());
            }
            for (Gate gate : gates) {
                if (gate.phase() != phase) continue;
                checked++;
                Verdict result;
                List<String> missing = gate.requiredComponents().stream().filter(id -> !values.containsKey(id)).toList();
                if (!missing.isEmpty()) {
                    result = Verdict.unknown("Gate " + gate.id() + " lacks required inputs: " + String.join(", ", missing));
                } else {
                    try { result = Objects.requireNonNull(gate.check().run(Map.copyOf(values)), "gate verdict"); }
                    catch (RuntimeException failure) {
                        rethrowControlFailure(failure);
                        result = Verdict.unknown("Gate failed: " + gate.id() + " (" + diagnostic(failure) + ")");
                    }
                }
                trace.add(new TraceEntry(TraceKind.GATE, gate.id(), null, phase, result.outcome(), result.reasons()));
                outcome = combine(outcome, result.outcome());
                reasons.addAll(result.reasons());
            }
        }
        Counts admitted = activation.counts();
        return new Execution(new Verdict(outcome, reasons), values, trace,
                new Counts(admitted.registeredNodes(), admitted.requestedRoots(), admitted.activatedNodes(),
                        admitted.plannedWorkUnits(), executed, executedWork, gates.size(), checked));
    }

    private static List<Component> topologicalOrder(Map<String, Component> indexed) {
        Map<String, Integer> remaining = new TreeMap<>();
        Map<String, List<String>> dependants = new TreeMap<>();
        for (Component component : indexed.values()) {
            remaining.put(component.id(), component.dependencies().size());
            for (String dependency : component.dependencies()) {
                Component required = indexed.get(dependency);
                if (required == null) throw new IllegalArgumentException("Missing dependency " + dependency + " for " + component.id());
                if (required.phase().ordinalValue() > component.phase().ordinalValue()) {
                    throw new IllegalArgumentException("Dependency is scheduled after consumer: " + component.id());
                }
                dependants.computeIfAbsent(dependency, ignored -> new ArrayList<>()).add(component.id());
            }
        }
        PriorityQueue<Component> ready = new PriorityQueue<>(ORDER);
        indexed.values().stream().filter(component -> remaining.get(component.id()) == 0).forEach(ready::add);
        List<Component> ordered = new ArrayList<>();
        while (!ready.isEmpty()) {
            Component component = ready.remove();
            ordered.add(component);
            for (String dependant : dependants.getOrDefault(component.id(), List.of())) {
                if (remaining.compute(dependant, (id, count) -> count - 1) == 0) ready.add(indexed.get(dependant));
            }
        }
        if (ordered.size() != indexed.size()) throw new IllegalArgumentException("Cyclic component dependencies");
        return List.copyOf(ordered);
    }

    private static Outcome combine(Outcome first, Outcome second) {
        if (first == Outcome.REJECT || second == Outcome.REJECT) return Outcome.REJECT;
        return first == Outcome.UNKNOWN || second == Outcome.UNKNOWN ? Outcome.UNKNOWN : Outcome.PASS;
    }

    private static void rethrowControlFailure(RuntimeException failure) {
        Set<Throwable> seen = Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        for (Throwable cause = failure; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof PlanningCancellation.Cancelled cancellation) throw cancellation;
            if (cause instanceof CancellationException cancellation) throw cancellation;
            if (cause instanceof RejectedExecutionException rejection) throw rejection;
        }
    }

    private static String diagnostic(RuntimeException failure) {
        return failure.getClass().getSimpleName() + (failure.getMessage() == null ? "" : ": " + failure.getMessage());
    }

    private static String text(String value, String field) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing " + field);
        return value;
    }
}
