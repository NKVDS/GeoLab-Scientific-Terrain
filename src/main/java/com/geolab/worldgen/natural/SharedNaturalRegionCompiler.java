package com.geolab.worldgen.natural;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** One physical parent history, with observation windows that never own stock,
 * water or an independent simulation. COMPLETE is sparse physical evidence,
 * not a native material receipt, lake surface or publication permission. */
public final class SharedNaturalRegionCompiler {
    public static final String VERSION = "shared-natural-region-compiler-v1";
    public static final String GLOBAL_VERSION = "shared-global-natural-region-compiler-v1";

    private SharedNaturalRegionCompiler() {}

    public enum GlobalReason { NONE, HISTORY_UNKNOWN, WORK_EXHAUSTED, OBSERVATION_INVALID }
    public record GlobalWork(long parentLogicalWork, long compilerLogicalWork,
                             long reservedObservationLogicalWork, long combinedLogicalWork) {}

    /** One globally executed parent supplies every observation. A failed
     * request exposes diagnostics, never a partially frozen set of views. */
    public static final class GlobalResult {
        private final GlobalNaturalHistory.Status status;
        private final GlobalReason reason;
        private final String detail, fingerprint;
        private final GlobalNaturalHistory.Result parent;
        private final List<NaturalSparseParentPlan.Window> windows;
        private final Set<GlobalNaturalHistory.NodeKey> accountNodes;
        private final Map<String, GlobalHistoryObservation> views;
        private final GlobalWork work;

        private GlobalResult(GlobalNaturalHistory.Status status, GlobalReason reason, String detail,
                             String planFingerprint, GlobalNaturalHistory.Result parent,
                             List<NaturalSparseParentPlan.Window> windows,
                             Set<GlobalNaturalHistory.NodeKey> accountNodes,
                             Map<String, GlobalHistoryObservation> views, GlobalWork work) {
            this.status = status; this.reason = reason; this.detail = detail; this.parent = parent;
            this.windows = List.copyOf(windows);
            this.accountNodes = java.util.Collections.unmodifiableSet(new TreeSet<>(accountNodes));
            this.views = status == GlobalNaturalHistory.Status.COMPLETE
                    ? java.util.Collections.unmodifiableMap(new TreeMap<>(views)) : Map.of();
            this.work = work;
            var signatures = new TreeMap<String, String>();
            this.views.forEach((id, view) -> signatures.put(id, view.fingerprint()));
            fingerprint = NaturalDigests.digest(GLOBAL_VERSION, planFingerprint, status.name(), reason.name(),
                    parent == null ? "unexecuted" : parent.fingerprint(), signatures.toString(), work.toString());
        }
        public GlobalNaturalHistory.Status status() { return status; }
        public GlobalReason reason() { return reason; }
        public String detail() { return detail; }
        public String fingerprint() { return fingerprint; }
        public List<NaturalSparseParentPlan.Window> windows() { return windows; }
        public Set<GlobalNaturalHistory.NodeKey> requiredAccountNodes() { return accountNodes; }
        public Map<String, GlobalHistoryObservation> views() { return views; }
        public GlobalWork work() { return work; }
        public Optional<GlobalNaturalHistory.Result> diagnosticParent() { return Optional.ofNullable(parent); }
        public boolean publicationAuthorized() { return false; }
        public GlobalNaturalHistory.Result parent() { requireComplete(); return parent; }
        public GlobalHistoryObservation view(String id) {
            requireComplete();
            var view = views.get(id);
            if (view == null) throw new IllegalArgumentException("Unknown global observation window: " + id);
            return view;
        }
        public void requireComplete() {
            if (status != GlobalNaturalHistory.Status.COMPLETE)
                throw new IllegalStateException("Global observation request is UNKNOWN: " + reason + ": " + detail);
        }
    }

    /** Observation rectangles select accounts, not physical process boundaries.
     * Native material, final hydrology, detectors and publication are downstream. */
    public static GlobalResult compileGlobal(NaturalSparseParentPlan.Identity identity,
                                            List<NaturalSparseParentPlan.Window> windows,
                                            GlobalNaturalHistory.Source source,
                                            GlobalNaturalHistory.Recipe recipe,
                                            GlobalNaturalHistory.Limits historyLimits,
                                            GlobalHistoryObservation.Limits observationLimits) {
        Objects.requireNonNull(identity); Objects.requireNonNull(source); Objects.requireNonNull(recipe);
        Objects.requireNonNull(historyLimits); Objects.requireNonNull(observationLimits);
        var ordered = canonicalWindows(windows);
        var engine = new GlobalNaturalHistory(identity, source, recipe);
        String plan = NaturalDigests.digest(GLOBAL_VERSION, engine.parentFingerprint(), ordered.toString());
        var nodes = new TreeSet<GlobalNaturalHistory.NodeKey>();
        long compilerWork = 1;
        try {
            for (var window : ordered) {
                var required = GlobalHistoryObservation.requiredNodes(window.bounds(), recipe.spacingMetres(), observationLimits);
                compilerWork = Math.addExact(compilerWork, Math.addExact(3L, required.size()));
                nodes.addAll(required);
                if (compilerWork > observationLimits.maximumCombinedLogicalWork())
                    return new GlobalResult(GlobalNaturalHistory.Status.UNKNOWN, GlobalReason.WORK_EXHAUSTED,
                            "Combined request allowance exhausted before history execution", plan, null, ordered, nodes,
                            Map.of(), new GlobalWork(0, compilerWork, 0, compilerWork));
            }
        } catch (GlobalHistoryObservation.Rejected failure) {
            return new GlobalResult(GlobalNaturalHistory.Status.UNKNOWN, observationReason(failure), failure.getMessage(),
                    plan, null, ordered, nodes, Map.of(), new GlobalWork(0, compilerWork, 0, compilerWork));
        }
        var parent = engine.evaluate(nodes, historyLimits);
        long combined = Math.addExact(parent.work().logicalWork(), compilerWork), observationWork = 0;
        if (parent.status() != GlobalNaturalHistory.Status.COMPLETE)
            return new GlobalResult(GlobalNaturalHistory.Status.UNKNOWN, GlobalReason.HISTORY_UNKNOWN,
                    parent.reason() + ": " + parent.detail(), plan, parent, ordered, nodes, Map.of(),
                    new GlobalWork(parent.work().logicalWork(), compilerWork, 0, combined));
        if (combined > observationLimits.maximumCombinedLogicalWork())
            return new GlobalResult(GlobalNaturalHistory.Status.UNKNOWN, GlobalReason.WORK_EXHAUSTED,
                    "Parent and compiler exceed the combined request allowance", plan, parent, ordered, nodes, Map.of(),
                    new GlobalWork(parent.work().logicalWork(), compilerWork, 0, combined));
        try {
            // Reserve all observations against one allowance before freezing any.
            for (var window : ordered) {
                var reserved = GlobalHistoryObservation.reserveFor(parent, recipe, window.bounds(), observationLimits);
                long extra = reserved.reservedObservationLogicalWork();
                if (extra > observationLimits.maximumCombinedLogicalWork() - combined)
                    return new GlobalResult(GlobalNaturalHistory.Status.UNKNOWN, GlobalReason.WORK_EXHAUSTED,
                            "Aggregate observation allowance exhausted at " + window.id(), plan, parent, ordered, nodes,
                            Map.of(), new GlobalWork(parent.work().logicalWork(), compilerWork, observationWork, combined));
                observationWork = Math.addExact(observationWork, extra);
                combined = Math.addExact(combined, extra);
            }
            var views = new TreeMap<String, GlobalHistoryObservation>();
            for (var window : ordered)
                views.put(window.id(), GlobalHistoryObservation.freeze(parent, recipe, window.bounds(), observationLimits));
            return new GlobalResult(GlobalNaturalHistory.Status.COMPLETE, GlobalReason.NONE,
                    "One executed global history supplies " + views.size() + " observations; no native publication authority",
                    plan, parent, ordered, nodes, views,
                    new GlobalWork(parent.work().logicalWork(), compilerWork, observationWork, combined));
        } catch (GlobalHistoryObservation.Rejected failure) {
            return new GlobalResult(GlobalNaturalHistory.Status.UNKNOWN, observationReason(failure), failure.getMessage(),
                    plan, parent, ordered, nodes, Map.of(),
                    new GlobalWork(parent.work().logicalWork(), compilerWork, observationWork, combined));
        }
    }

    private static GlobalReason observationReason(GlobalHistoryObservation.Rejected failure) {
        return failure.reason() == GlobalHistoryObservation.RejectionReason.WORK_EXHAUSTED
                ? GlobalReason.WORK_EXHAUSTED : GlobalReason.OBSERVATION_INVALID;
    }

    public static final class Result {
        private final NaturalSparseParentPlan.Result parent;
        private final List<NaturalSparseParentPlan.Window> windows;
        private final Map<String, NaturalSparseParentPlan.WindowView> views;
        private final String fingerprint;

        private Result(NaturalSparseParentPlan.Result parent,
                       List<NaturalSparseParentPlan.Window> windows) {
            this.parent = Objects.requireNonNull(parent);
            this.windows = List.copyOf(windows);
            var observed = new TreeMap<String, NaturalSparseParentPlan.WindowView>();
            if (parent.status() == NaturalSparseParentPlan.Status.COMPLETE) {
                for (var window : windows) observed.put(window.id(), parent.sample(window));
            }
            this.views = java.util.Collections.unmodifiableMap(observed);
            this.fingerprint = NaturalDigests.digest(VERSION, parent.fingerprint(), windows.toString());
        }

        public NaturalSparseParentPlan.Result parent() { return parent; }
        public List<NaturalSparseParentPlan.Window> windows() { return windows; }
        public Map<String, NaturalSparseParentPlan.WindowView> views() { return views; }
        public String fingerprint() { return fingerprint; }

        public NaturalSparseParentPlan.WindowView view(String windowId) {
            requireComplete();
            var view = views.get(windowId);
            if (view == null) throw new IllegalArgumentException("Unknown shared observation window: " + windowId);
            return view;
        }

        public List<SparseLandscapeEvolution.EpochHistory> history() {
            requireComplete();
            return parent.evolution().history();
        }

        public SparseHistoryReconstruction.MaterialLedger materialLedger() {
            requireComplete();
            return parent.reconstruction().materialLedger();
        }

        public SparseHistoryReconstruction.WaterLedger waterLedger() {
            requireComplete();
            return parent.reconstruction().waterLedger();
        }

        private void requireComplete() {
            if (parent.status() != NaturalSparseParentPlan.Status.COMPLETE)
                throw new IllegalStateException("Shared parent is UNKNOWN: " + parent.detail());
        }
    }

    public static Result compile(NaturalSparseParentPlan.Identity identity,
                                 List<NaturalSparseParentPlan.Window> windows,
                                 NaturalSparseParentPlan.Source source,
                                 SparseLandscapeEvolution.Plan history,
                                 NaturalSparseParentPlan.Limits limits) {
        Objects.requireNonNull(identity);
        Objects.requireNonNull(source);
        Objects.requireNonNull(history);
        Objects.requireNonNull(limits);
        var frozenWindows = canonicalWindows(windows);
        var parent = NaturalSparseParentPlan.compile(identity, frozenWindows, source, history, limits);
        return new Result(parent, frozenWindows);
    }

    private static List<NaturalSparseParentPlan.Window> canonicalWindows(List<NaturalSparseParentPlan.Window> windows) {
        var ordered = new TreeMap<String, NaturalSparseParentPlan.Window>();
        for (var window : List.copyOf(windows)) {
            Objects.requireNonNull(window);
            if (ordered.putIfAbsent(window.id(), window) != null)
                throw new IllegalArgumentException("Duplicate shared observation window: " + window.id());
        }
        if (ordered.isEmpty()) throw new IllegalArgumentException("Shared physical parent needs observation windows");
        return List.copyOf(ordered.values());
    }
}
