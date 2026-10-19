package com.geolab.worldgen.contract;

import com.geolab.worldgen.performance.PlanningCancellation;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.CancellationException;
import java.util.concurrent.RejectedExecutionException;

import static com.geolab.worldgen.contract.DetectorPhase.*;
import static com.geolab.worldgen.contract.LayerAvailability.*;
import static com.geolab.worldgen.contract.PlanningLayer.*;
import static com.geolab.worldgen.contract.PlanningWorkGraph.*;

public final class PlanningWorkGraphTest {
    private static int checks;
    private static final Limits LIMITS = new Limits(20, 100);

    public static void main(String[] args) {
        dependencyClosureAvoidsDisabledWork();
        deterministicResolution();
        unavailableRequirementsRemainUnknown();
        finiteAdmissionBeforeWork();
        independentMandatoryGates();
        providerFailureStopsPublication();
        missingGateInputsAvoidExpensiveChecks();
        controlFailuresPropagate();
        scientificCancellationPropagates();
        invalidGraphsAreRejected();
        fullIntentRequiresAllLayers();
        immutableReceipts();
        System.out.println("PLANNING_WORK_GRAPH PASS checks=" + checks + " scenarios=12");
    }

    private static void dependencyClosureAvoidsDisabledWork() {
        AtomicInteger providers = new AtomicInteger();
        AtomicInteger expensive = new AtomicInteger();
        AtomicInteger gates = new AtomicInteger();
        var graph = new PlanningWorkGraph(List.of(
                component("valley", L2, D3_PHYSICS, List.of("river"), ACTIVE, 3, values -> {
                    require(values.get("river").equals("river-value"), "Consumer sees dependency value");
                    providers.incrementAndGet(); return "valley-value";
                }),
                component("river", L4, D2_TOPOLOGY, List.of("rocks"), ACTIVE, 2, values -> {
                    require(values.get("rocks").equals("rocks-value"), "Topology receives regional structure");
                    providers.incrementAndGet(); return "river-value";
                }),
                component("rocks", L5, D1_COARSE, List.of(), ACTIVE, 1, values -> {
                    providers.incrementAndGet(); return "rocks-value";
                }),
                component("global-expensive", L7, D1_COARSE, List.of(), ACTIVE, 90, values -> {
                    expensive.incrementAndGet(); return "global";
                })), List.of(
                new Gate("admission", D0_BUDGET, values -> {
                    require(providers.get() == 0 && values.isEmpty(), "D0 runs before suppliers");
                    gates.incrementAndGet(); return Verdict.pass();
                }),
                new Gate("exact", D4_EXACT, values -> {
                    require(values.containsKey("valley"), "Exact gate receives dependency-closed result");
                    gates.incrementAndGet(); return Verdict.pass();
                })));
        Activation activation = graph.activate(regional(), List.of("valley"), LIMITS);
        require(activation.componentIds().equals(List.of("rocks", "river", "valley")), "Required dependencies included");
        require(activation.counts().plannedWorkUnits() == 6, "Only dependency-closed work admitted");
        Execution result = graph.execute(activation);
        require(result.publishable(), "Selected regional capability passes");
        require(providers.get() == 3 && expensive.get() == 0, "Disabled expensive provider is never called");
        require(gates.get() == 2 && result.counts().checkedGates() == 2, "Every mandatory check runs");
        require(result.counts().activatedNodes() == 3 && result.counts().executedNodes() == 3, "Actual node counts recorded");
        require(result.counts().executedWorkUnits() == 6 && result.counts().registeredNodes() == 4, "Work and catalog counts recorded");
        require(result.trace().get(0).id().equals("admission"), "D0 leads trace");
    }

    private static void deterministicResolution() {
        List<Component> nodes = new ArrayList<>(List.of(
                simple("z-low", L1, D1_COARSE), simple("b-upper", L5, D1_COARSE),
                simple("a-upper", L5, D1_COARSE),
                component("dependent", L4, D1_COARSE, List.of("a-upper"), ACTIVE, 1, values -> "done")));
        var first = new PlanningWorkGraph(nodes, List.of());
        Collections.reverse(nodes);
        var second = new PlanningWorkGraph(nodes, List.of());
        List<String> roots = List.of("dependent", "z-low", "b-upper");
        Activation a = first.activate(regional(), roots, LIMITS);
        Activation b = second.activate(regional(), List.of("b-upper", "z-low", "dependent", "dependent"), LIMITS);
        require(a.componentIds().equals(List.of("a-upper", "b-upper", "dependent", "z-low")), "Layer and ID ordering deterministic");
        require(a.componentIds().equals(b.componentIds()), "Input ordering and duplicate roots do not change activation");
        require(first.execute(a).trace().equals(second.execute(b).trace()), "Execution trace deterministic");
        require(b.counts().requestedRoots() == 3, "Requested roots deduplicated");
    }

    private static void unavailableRequirementsRemainUnknown() {
        AtomicInteger calls = new AtomicInteger();
        AtomicInteger gates = new AtomicInteger();
        var graph = new PlanningWorkGraph(List.of(
                component("feature", L2, D2_TOPOLOGY, List.of("missing-engine"), ACTIVE, 1, values -> { calls.incrementAndGet(); return "feature"; }),
                component("missing-engine", L5, D1_COARSE, List.of(), UNKNOWN, 1, null),
                simple("global", L7, D1_COARSE)), List.of(new Gate("mandatory", D0_BUDGET, values -> {
                    gates.incrementAndGet(); return Verdict.pass();
                })));
        Activation activation = graph.activate(regional(), List.of("feature"), LIMITS);
        require(activation.componentIds().equals(List.of("missing-engine", "feature")), "Unavailable dependencies retained");
        require(activation.verdict().outcome() == Outcome.UNKNOWN, "Missing required provider gives UNKNOWN");
        Execution execution = graph.execute(activation);
        require(!execution.publishable() && calls.get() == 0 && gates.get() == 1, "UNKNOWN blocks suppliers and publication, not checks");
        require(execution.verdict().outcome() == Outcome.UNKNOWN, "PASS gate cannot erase missing capability");
        require(graph.activate(regional(), List.of("absent-feature"), LIMITS).verdict().outcome() == Outcome.UNKNOWN, "Unknown requested ID is not silently skipped");
        require(graph.activate(regional(), List.of("global"), LIMITS).verdict().outcome() == Outcome.UNKNOWN, "Requested disabled layer is not silently skipped");
    }

    private static void finiteAdmissionBeforeWork() {
        AtomicInteger calls = new AtomicInteger();
        AtomicInteger gates = new AtomicInteger();
        var graph = new PlanningWorkGraph(List.of(
                component("one", L5, D1_COARSE, List.of(), ACTIVE, 2, values -> { calls.incrementAndGet(); return "one"; }),
                component("two", L2, D2_TOPOLOGY, List.of("one"), ACTIVE, 3, values -> { calls.incrementAndGet(); return "two"; })),
                List.of(new Gate("required", D0_BUDGET, values -> { gates.incrementAndGet(); return Verdict.pass(); })));
        Execution nodes = graph.execute(graph.activate(regional(), List.of("two"), new Limits(1, 10)));
        Execution work = graph.execute(graph.activate(regional(), List.of("two"), new Limits(2, 4)));
        require(nodes.verdict().outcome() == Outcome.UNKNOWN && work.verdict().outcome() == Outcome.UNKNOWN, "Both limits enforced");
        require(calls.get() == 0 && gates.get() == 2, "Over-budget admission calls no suppliers, still checks");
        require(graph.execute(graph.activate(regional(), List.of("two"), new Limits(2, 5))).publishable(), "Exact bounded admission passes");
        var overflow = new PlanningWorkGraph(List.of(
                component("huge", L5, D1_COARSE, List.of(), ACTIVE, Long.MAX_VALUE, values -> "huge"),
                component("extra", L2, D2_TOPOLOGY, List.of("huge"), ACTIVE, 1, values -> "extra")), List.of());
        require(!overflow.activate(regional(), List.of("extra"), new Limits(2, Long.MAX_VALUE)).admitted(), "Work sum overflow fails closed");
        expectInvalid(() -> new Limits(-1, 0), "Negative node limit rejected");
        expectInvalid(() -> new Limits(0, -1), "Negative work limit rejected");
    }

    private static void independentMandatoryGates() {
        AtomicInteger suppliers = new AtomicInteger();
        AtomicInteger gates = new AtomicInteger();
        var graph = new PlanningWorkGraph(List.of(component("feature", L2, D2_TOPOLOGY, List.of(), ACTIVE, 1,
                values -> { suppliers.incrementAndGet(); return "feature"; })), List.of(
                new Gate("reject", D0_BUDGET, values -> { gates.incrementAndGet(); return Verdict.reject("invalid boundary"); }),
                new Gate("pass", D1_COARSE, values -> { gates.incrementAndGet(); return Verdict.pass(); }),
                new Gate("unknown", D3_PHYSICS, values -> { gates.incrementAndGet(); return Verdict.unknown("physics unavailable"); }),
                new Gate("throwing", D5_FREEZE, values -> { gates.incrementAndGet(); throw new IllegalStateException("unavailable"); })));
        Execution result = graph.execute(graph.activate(regional(), List.of("feature"), LIMITS));
        require(suppliers.get() == 0 && gates.get() == 4, "Rejected D0 stops work while all mandatory gates run");
        require(result.verdict().outcome() == Outcome.REJECT && !result.publishable(), "REJECT takes precedence independently");
        require(result.trace().stream().map(TraceEntry::outcome).toList().equals(List.of(Outcome.REJECT, Outcome.PASS, Outcome.UNKNOWN, Outcome.UNKNOWN)), "Individual gate outcomes preserved");
        require(result.verdict().reasons().size() == 3, "Unknown gate and exception retain evidence");
    }

    private static void providerFailureStopsPublication() {
        AtomicInteger blocked = new AtomicInteger();
        AtomicInteger gates = new AtomicInteger();
        var graph = new PlanningWorkGraph(List.of(
                simple("ready", L5, D1_COARSE),
                component("fails", L4, D2_TOPOLOGY, List.of("ready"), ACTIVE, 1, values -> null),
                component("blocked", L2, D3_PHYSICS, List.of("fails"), ACTIVE, 1, values -> { blocked.incrementAndGet(); return "bad"; })),
                List.of(new Gate("partial-check", D4_EXACT, values -> {
                    gates.incrementAndGet(); require(values.size() == 1 && values.containsKey("ready"), "Mandatory gate sees truthful partial output");
                    return Verdict.pass();
                })));
        Execution result = graph.execute(graph.activate(regional(), List.of("blocked"), LIMITS));
        require(result.verdict().outcome() == Outcome.UNKNOWN && !result.publishable(), "Missing provider result blocks publication");
        require(blocked.get() == 0 && gates.get() == 1, "Failed dependency blocks dependent work but not mandatory gate");
        require(result.counts().executedNodes() == 2 && result.values().size() == 1, "Attempted nodes and successful values distinguished");
        var throwing = new PlanningWorkGraph(List.of(component("throws", L5, D1_COARSE, List.of(), ACTIVE, 1,
                values -> { throw new IllegalStateException("provider"); })), List.of());
        require(throwing.execute(throwing.activate(regional(), List.of("throws"), LIMITS)).verdict().outcome() == Outcome.UNKNOWN, "Provider exception fails closed");
    }

    private static void invalidGraphsAreRejected() {
        expectInvalid(() -> new PlanningWorkGraph(List.of(component("a", L2, D1_COARSE, List.of("absent"), ACTIVE, 1, values -> "a")), List.of()), "Missing dependency rejected");
        expectInvalid(() -> new PlanningWorkGraph(List.of(
                component("a", L2, D1_COARSE, List.of("b"), ACTIVE, 1, values -> "a"),
                component("b", L5, D1_COARSE, List.of("a"), ACTIVE, 1, values -> "b")), List.of()), "Cycle rejected");
        expectInvalid(() -> new PlanningWorkGraph(List.of(
                component("a", L2, D1_COARSE, List.of("b"), ACTIVE, 1, values -> "a"), simple("b", L5, D2_TOPOLOGY)), List.of()), "Dependency scheduled after consumer rejected");
        expectInvalid(() -> new PlanningWorkGraph(List.of(simple("a", L2, D1_COARSE), simple("a", L5, D1_COARSE)), List.of()), "Duplicate node rejected");
        expectInvalid(() -> component("d0", L2, D0_BUDGET, List.of(), ACTIVE, 1, values -> "early"), "D0 supplier rejected");
        expectInvalid(() -> new PlanningWorkGraph(List.of(), List.of(new Gate("a", D0_BUDGET, values -> Verdict.pass()), new Gate("a", D5_FREEZE, values -> Verdict.pass()))), "Duplicate gate rejected");
        var first = new PlanningWorkGraph(List.of(simple("a", L2, D1_COARSE)), List.of());
        var other = new PlanningWorkGraph(List.of(simple("a", L2, D1_COARSE)), List.of());
        expectInvalid(() -> other.execute(first.activate(regional(), List.of("a"), LIMITS)), "Cross-graph activation rejected");
    }

    private static void missingGateInputsAvoidExpensiveChecks() {
        AtomicInteger scans = new AtomicInteger();
        AtomicInteger checks = new AtomicInteger();
        var graph = new PlanningWorkGraph(List.of(simple("optional", L2, D2_TOPOLOGY)), List.of(
                new Gate("required-exact", D4_EXACT, List.of("optional"), values -> { scans.incrementAndGet(); return Verdict.pass(); }),
                new Gate("independent", D5_FREEZE, values -> { checks.incrementAndGet(); return Verdict.pass(); })));
        Execution result = graph.execute(graph.activate(regional(), List.of(), LIMITS));
        require(result.verdict().outcome() == Outcome.UNKNOWN && !result.publishable(), "Missing required gate input cannot pass");
        require(scans.get() == 0 && checks.get() == 1, "Missing prerequisites avoid expensive scan but retain independent mandatory check");
        require(result.counts().checkedGates() == 2 && result.trace().size() == 2, "Uncomputable mandatory gate records explicit UNKNOWN receipt");
        require(graph.execute(graph.activate(regional(), List.of("optional"), LIMITS)).publishable() && scans.get() == 1, "Available prerequisites invoke exact check");
        expectInvalid(() -> new PlanningWorkGraph(List.of(simple("late", L2, D5_FREEZE)),
                List.of(new Gate("early", D4_EXACT, List.of("late"), values -> Verdict.pass()))), "Gate with later prerequisite rejected");
    }

    private static void controlFailuresPropagate() {
        for (RuntimeException control : List.of(new CancellationException("cancelled"), new RejectedExecutionException("capacity"))) {
            var graph = new PlanningWorkGraph(List.of(component("control", L2, D1_COARSE, List.of(), ACTIVE, 1,
                    values -> { throw new IllegalStateException("wrapped", control); })), List.of());
            try {
                graph.execute(graph.activate(regional(), List.of("control"), LIMITS));
                throw new AssertionError("Control failure must propagate");
            } catch (RuntimeException observed) {
                require(observed == control, "Nested cancellation and overload preserve control exception identity");
            }
        }
        var graph = new PlanningWorkGraph(List.of(), List.of(new Gate("cancel-gate", D0_BUDGET, values -> {
            throw new CancellationException("gate cancelled");
        })));
        try {
            graph.execute(graph.activate(regional(), List.of(), LIMITS));
            throw new AssertionError("Gate cancellation must propagate");
        } catch (CancellationException expected) { require(expected.getMessage().equals("gate cancelled"), "Gate control failure propagates"); }
    }

    private static void fullIntentRequiresAllLayers() {
        var partial = new PlanningWorkGraph(List.of(simple("regional", L5, D1_COARSE)), List.of());
        require(!partial.activateFull(ActivationProfile.forScope(WorldScope.GLOBAL), LIMITS).admitted(), "Full intent rejects omitted required layer capabilities");
        List<Component> all = new ArrayList<>();
        AtomicInteger calls = new AtomicInteger();
        for (PlanningLayer layer : PlanningLayer.values()) {
            all.add(component(layer.name(), layer, D1_COARSE, List.of(), ACTIVE, 1, values -> { calls.incrementAndGet(); return layer.name(); }));
        }
        var full = new PlanningWorkGraph(all, List.of());
        require(full.execute(full.activateFull(ActivationProfile.forScope(WorldScope.GLOBAL), LIMITS)).publishable(), "Full intent with all capabilities passes");
        require(calls.get() == 7, "Full intent activates all layers");
        require(!full.execute(full.activateFull(regional(), LIMITS)).publishable() && calls.get() == 7, "Regional scope cannot masquerade as full intent");
    }

    private static void scientificCancellationPropagates() {
        for (boolean gateCase : List.of(false, true)) {
            for (boolean wrapped : List.of(false, true)) {
                AtomicReference<PlanningCancellation.Cancelled> captured = new AtomicReference<>();
                var graph = gateCase
                        ? new PlanningWorkGraph(List.of(), List.of(new Gate("scientific-gate", D0_BUDGET,
                                values -> cancelAtCheckpoint(captured, wrapped))))
                        : new PlanningWorkGraph(List.of(component("scientific-provider", L2, D1_COARSE,
                                List.of(), ACTIVE, 1, values -> cancelAtCheckpoint(captured, wrapped))), List.of());
                try {
                    graph.execute(graph.activate(regional(), gateCase ? List.of() : List.of("scientific-provider"), LIMITS));
                    throw new AssertionError("Scientific cancellation must propagate");
                } catch (PlanningCancellation.Cancelled observed) {
                    require(observed == captured.get(), "Real checkpoint cancellation preserves exact identity for provider and gate");
                }
                PlanningCancellation.checkpoint();
                require(!PlanningCancellation.capture().getAsBoolean(), "Cancelled run restores thread cancellation scope");
            }
        }
    }

    private static <T> T cancelAtCheckpoint(AtomicReference<PlanningCancellation.Cancelled> captured, boolean wrapped) {
        AtomicBoolean cancel = new AtomicBoolean();
        return PlanningCancellation.run(cancel::get, () -> {
            cancel.set(true);
            try {
                PlanningCancellation.checkpoint();
                throw new AssertionError("Requested checkpoint did not cancel");
            } catch (PlanningCancellation.Cancelled failure) {
                captured.set(failure);
                if (wrapped) throw new IllegalStateException("outer", new IllegalArgumentException("inner", failure));
                throw failure;
            }
        });
    }

    private static void immutableReceipts() {
        List<String> dependencies = new ArrayList<>();
        Component node = component("feature", L2, D1_COARSE, dependencies, ACTIVE, 1, values -> {
            expectUnsupported(() -> values.put("injected", "value"), "Provider input immutable"); return "feature";
        });
        dependencies.add("absent");
        var graph = new PlanningWorkGraph(List.of(node), List.of());
        Activation activation = graph.activate(regional(), List.of("feature"), LIMITS);
        Execution result = graph.execute(activation);
        require(result.publishable(), "Caller mutation cannot alter dependencies");
        expectUnsupported(() -> activation.components().clear(), "Activation immutable");
        expectUnsupported(() -> result.values().clear(), "Output map immutable");
        expectUnsupported(() -> result.trace().clear(), "Trace immutable");
        expectUnsupported(() -> result.verdict().reasons().add("changed"), "Verdict reasons immutable");
    }

    private static Component simple(String id, PlanningLayer layer, DetectorPhase phase) {
        return component(id, layer, phase, List.of(), ACTIVE, 1, values -> id);
    }

    private static Component component(String id, PlanningLayer layer, DetectorPhase phase,
                                       List<String> dependencies, LayerAvailability availability,
                                       long work, Work provider) {
        return new Component(id, layer, phase, dependencies, availability, work, provider);
    }

    private static ActivationProfile regional() { return ActivationProfile.forScope(WorldScope.REGIONAL_ALPINE); }

    private static void require(boolean condition, String message) {
        checks++;
        if (!condition) throw new AssertionError(message);
    }

    private static void expectInvalid(Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); }
        catch (IllegalArgumentException expected) { checks++; }
    }

    private static void expectUnsupported(Runnable action, String message) {
        try { action.run(); throw new AssertionError(message); }
        catch (UnsupportedOperationException expected) { checks++; }
    }
}
