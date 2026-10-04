package com.geolab.worldgen.natural;

import com.geolab.worldgen.ScientificGenerationOptions;
import com.geolab.worldgen.ScientificGenerationOptions.Module;
import com.geolab.worldgen.metre.MetreGenerationEvents;
import com.geolab.worldgen.metre.SpatialMetrePlanCompiler;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;

/**
 * Aggregates the evidence that was actually executed for a natural region.
 *
 * <p>This is deliberately downstream of the native event graph and final
 * classifier.  It never assigns a role from a module name, slot name, height
 * threshold, or the requested 3:2 ratio.  An UNKNOWN classification remains
 * unknown, and an enabled module whose historical operators are absent remains
 * unknown.  The ratio is therefore a report over observed final outcomes, not
 * a quota that can manufacture a special landform.</p>
 */
public final class NaturalEventClosure {
    public static final String VERSION = "natural-event-closure-v1";

    public enum Status { COMPLETE, UNKNOWN, INVALID }
    public enum ModuleStatus { DISABLED, EVIDENCED, UNKNOWN }
    public enum RatioStatus { TARGET_REACHED, CLOSEST_KNOWN, UNKNOWN }

    /** One actual candidate observation.  The classifier result must be the
     * result obtained from its final geometry; this type has no role setter. */
    public record Observation(String scopeId, String planId, String candidateId,
                              SpatialMetrePlanCompiler.FinalClassification classification,
                              MetreGenerationEvents.Lineage lineage, boolean selected) {
        public Observation {
            text(scopeId); text(planId); text(candidateId);
            Objects.requireNonNull(classification, "final classification");
            Objects.requireNonNull(lineage, "executed event lineage");
        }
    }

    public record ModuleEvidence(Module module, ModuleStatus status,
                                 Set<MetreGenerationEvents.Stage> observed,
                                 Set<MetreGenerationEvents.Stage> required,
                                 Set<MetreGenerationEvents.Stage> missing,
                                 Set<String> lineageFingerprints, String detail) {
        public ModuleEvidence {
            Objects.requireNonNull(module); Objects.requireNonNull(status);
            observed = Set.copyOf(observed); required = Set.copyOf(required);
            missing = Set.copyOf(missing); lineageFingerprints = Set.copyOf(lineageFingerprints);
            text(detail);
            if (status == ModuleStatus.DISABLED && (!observed.isEmpty() || !missing.isEmpty()))
                throw new IllegalArgumentException("Disabled module cannot carry execution evidence");
            if (!required.containsAll(missing)) throw new IllegalArgumentException("Missing stage is not required");
        }
    }

    public record Ratio(int selected, int known, int special, int ordinary, int unknown,
                        long deviationNumerator, RatioStatus status) {
        public Ratio {
            if (selected < 0 || known < 0 || special < 0 || ordinary < 0 || unknown < 0
                    || known != special + ordinary || selected != known + unknown)
                throw new IllegalArgumentException("Invalid observed ratio");
            if (deviationNumerator != 5L * special - 2L * known)
                throw new IllegalArgumentException("Ratio deviation is not derived from observations");
            Objects.requireNonNull(status);
        }
        public double specialFraction() { return known == 0 ? Double.NaN : (double) special / known; }
        public long absoluteDeviationNumerator() { return Math.abs(deviationNumerator); }
    }

    public record Report(String modelId, String optionsFingerprint, Status status,
                         Map<Module, ModuleEvidence> modules, Ratio ratio,
                         List<String> unknownReasons, String fingerprint) {
        public Report {
            text(modelId); text(optionsFingerprint); Objects.requireNonNull(status);
            modules = Map.copyOf(modules); Objects.requireNonNull(ratio);
            unknownReasons = List.copyOf(unknownReasons); text(fingerprint);
        }
        public boolean complete() { return status == Status.COMPLETE; }
    }

    private static final Map<Module, Set<MetreGenerationEvents.Stage>> REQUIRED = requirements();

    private NaturalEventClosure() {}

    /**
     * Aggregate all executed candidates for one or more regions.  Every
     * observation is retained for module evidence; only observations marked
     * selected contribute to the global normal:special report.
     */
    public static Report aggregate(ScientificGenerationOptions options,
                                   Collection<Observation> observations) {
        Objects.requireNonNull(options); Objects.requireNonNull(observations);
        var ordered = new ArrayList<>(observations);
        ordered.sort(Comparator.comparing(Observation::scopeId)
                .thenComparing(Observation::planId).thenComparing(Observation::candidateId));
        var seen = new HashSet<String>();
        for (var observation : ordered)
            if (!seen.add(observation.scopeId() + "\u0000" + observation.candidateId()))
                return invalid(options, "Duplicate observed candidate identity: " + observation.candidateId());

        int selected = 0, known = 0, special = 0, ordinary = 0, unknown = 0;
        var reasons = new ArrayList<String>();
        var moduleEvidence = new EnumMap<Module, ModuleEvidence>(Module.class);
        for (Module module : Module.values()) {
            if (!options.enabled(module)) {
                moduleEvidence.put(module, new ModuleEvidence(module, ModuleStatus.DISABLED,
                        Set.of(), REQUIRED.get(module), Set.of(), Set.of(), "disabled by saved generation options"));
                continue;
            }
            var required = REQUIRED.get(module);
            var observedStages = EnumSet.noneOf(MetreGenerationEvents.Stage.class);
            var lineages = new java.util.TreeSet<String>();
            for (var observation : ordered) {
                var lineage = observation.lineage();
                lineages.add(lineage.fingerprint());
                lineage.nodes().forEach(node -> observedStages.add(node.stage()));
            }
            var missing = EnumSet.copyOf(required);
            missing.removeAll(observedStages);
            ModuleStatus status = missing.isEmpty() && !ordered.isEmpty()
                    ? ModuleStatus.EVIDENCED : ModuleStatus.UNKNOWN;
            String detail = status == ModuleStatus.EVIDENCED
                    ? "all required historical operators observed in executed lineages"
                    : ordered.isEmpty() ? "no executed candidate lineage"
                    : "missing historical stages: " + missing;
            if (status == ModuleStatus.UNKNOWN) reasons.add(module + ": " + detail);
            moduleEvidence.put(module, new ModuleEvidence(module, status, observedStages,
                    required, missing, lineages, detail));
        }
        for (var observation : ordered) {
            if (!observation.selected()) continue;
            selected++;
            var role = observation.classification().role();
            if (role == SpatialMetrePlanCompiler.FinalRole.SPECIAL) { special++; known++; }
            else if (role == SpatialMetrePlanCompiler.FinalRole.ORDINARY) { ordinary++; known++; }
            else { unknown++; reasons.add("candidate " + observation.candidateId() + ": final role UNKNOWN"); }
        }
        RatioStatus ratioStatus = unknown > 0 || selected == 0 ? RatioStatus.UNKNOWN
                : 5L * special == 2L * known ? RatioStatus.TARGET_REACHED : RatioStatus.CLOSEST_KNOWN;
        var ratio = new Ratio(selected, known, special, ordinary, unknown,
                5L * special - 2L * known, ratioStatus);
        boolean moduleUnknown = moduleEvidence.values().stream()
                .anyMatch(e -> e.status() == ModuleStatus.UNKNOWN);
        Status status = reasons.isEmpty() && !ordered.isEmpty() && ratioStatus != RatioStatus.UNKNOWN
                && !moduleUnknown ? Status.COMPLETE : Status.UNKNOWN;
        String fingerprint = fingerprint(options, ordered, moduleEvidence, ratio, status);
        return new Report(options.modelId(), options.fingerprint(), status,
                moduleEvidence, ratio, reasons.stream().distinct().sorted().toList(), fingerprint);
    }

    /** Convenience for a caller that only has actual candidate observations. */
    public static Report aggregate(ScientificGenerationOptions options, Observation... observations) {
        return aggregate(options, List.of(observations));
    }

    private static Report invalid(ScientificGenerationOptions options, String reason) {
        var modules = new EnumMap<Module, ModuleEvidence>(Module.class);
        for (Module module : Module.values()) modules.put(module, new ModuleEvidence(module,
                options.enabled(module) ? ModuleStatus.UNKNOWN : ModuleStatus.DISABLED,
                Set.of(), REQUIRED.get(module), REQUIRED.get(module), Set.of(), reason));
        var ratio = new Ratio(0, 0, 0, 0, 0, 0, RatioStatus.UNKNOWN);
        return new Report(options.modelId(), options.fingerprint(), Status.INVALID, modules, ratio,
                List.of(reason), MetreGenerationEvents.digest(VERSION, reason));
    }

    private static String fingerprint(ScientificGenerationOptions options, List<Observation> observations,
                                      Map<Module, ModuleEvidence> modules, Ratio ratio, Status status) {
        return MetreGenerationEvents.digest(VERSION, options.modelId(), options.fingerprint(), status.name(),
                observations.stream().map(o -> o.scopeId() + "/" + o.planId() + "/" + o.candidateId()
                        + "/" + o.selected() + "/" + o.classification().evidence() + "/" + o.lineage().fingerprint()).toList().toString(),
                modules.toString(), ratio.toString());
    }

    private static Map<Module, Set<MetreGenerationEvents.Stage>> requirements() {
        var result = new EnumMap<Module, Set<MetreGenerationEvents.Stage>>(Module.class);
        result.put(Module.REGIONAL, stages(MetreGenerationEvents.Stage.DATUM, MetreGenerationEvents.Stage.HOST,
                MetreGenerationEvents.Stage.REGIONAL_ORGANISATION));
        result.put(Module.MOUNTAIN, stages(MetreGenerationEvents.Stage.CATCHMENT, MetreGenerationEvents.Stage.VALLEY,
                MetreGenerationEvents.Stage.FINAL_DRY));
        result.put(Module.PEAK_RIDGE, stages(MetreGenerationEvents.Stage.CROWN, MetreGenerationEvents.Stage.RIDGE));
        result.put(Module.DEBRIS, stages(MetreGenerationEvents.Stage.DETACHMENT, MetreGenerationEvents.Stage.TRANSPORT,
                MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT));
        result.put(Module.LAKES, stages(MetreGenerationEvents.Stage.BASIN_DRY, MetreGenerationEvents.Stage.BASIN_WATER_DIAGNOSTIC,
                MetreGenerationEvents.Stage.LAKE_HISTORY, MetreGenerationEvents.Stage.WATER));
        result.put(Module.FLUVIAL, stages(MetreGenerationEvents.Stage.FLUVIAL_DRIVER, MetreGenerationEvents.Stage.FLUVIAL_DRY,
                MetreGenerationEvents.Stage.SURFACE_FLOW));
        result.put(Module.ANCIENT_ICE, stages(MetreGenerationEvents.Stage.ANCIENT_ICE_EXECUTION,
                MetreGenerationEvents.Stage.GLACIAL_EROSION, MetreGenerationEvents.Stage.GLACIAL_TRANSPORT));
        result.put(Module.RELICT_TONGUE, stages(MetreGenerationEvents.Stage.PERMAFROST_CREEP_HISTORY,
                MetreGenerationEvents.Stage.TRANSPORT, MetreGenerationEvents.Stage.MATERIAL_SETTLEMENT));
        return Map.copyOf(result);
    }

    private static Set<MetreGenerationEvents.Stage> stages(MetreGenerationEvents.Stage... stages) {
        return Set.of(stages);
    }
    private static void text(String value) { if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing event identity"); }
}
