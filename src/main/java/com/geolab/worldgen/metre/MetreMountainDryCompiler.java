package com.geolab.worldgen.metre;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** S09-S11 / S13-S16 native dry-process composition entry point. Uses already
 * frozen rectangular or actual-mask catchments; does not discover/approve a
 * whole world or certify the seven groups. Water and materials must be compiled
 * on the returned final dry patch, rather than moved from an earlier valley. */
public final class MetreMountainDryCompiler {
    private MetreMountainDryCompiler() {}
    public record Request(StagedMetrePatch.Bounds support, Map<String, MetreValleyGrade> grades,
                          Map<String, MetreValleySection> sections, List<MetreCirquePlacement.Proposal> cirques,
                          int maximumColumns, int maximumCirques, long maximumObservationVisits) {
        public Request {
            java.util.Objects.requireNonNull(support);
            grades = Map.copyOf(grades); sections = Map.copyOf(sections); cirques = List.copyOf(cirques);
            if (maximumColumns < 1 || maximumCirques < 1 || maximumObservationVisits < 0)
                throw new IllegalArgumentException("Missing native dry-process budget");
            long columns = (long) support.width() * support.depth();
            if (columns > maximumColumns || cirques.size() > maximumCirques
                    || !cirques.isEmpty() && columns > maximumObservationVisits / cirques.size())
                throw new IllegalArgumentException("Native dry-process request exceeds its frozen budgets");
        }
    }
    public record Result(String frozenParentEvidence, MetreValleyNetwork network,
                         StagedMetrePatch valley, MetreCirquePlacement.Result cirques) {
        public StagedMetrePatch dry() { return cirques.dry(); }
        public MetreErosionInventory.Source erosionSource(String sourceId) {
            return new MetreErosionInventory.Source(sourceId, dry());
        }
        public MetrePeakRidgeCompiler.Result peakRidges(MetrePeakRidgeCompiler.Request request) {
            return MetrePeakRidgeCompiler.compile(this, request);
        }
        /** Existing native candidate path. Explicit witnesses must bind this final patch. */
        public SpatialMetrePlanCompiler.Geometry candidate(String slotId, String alternativeId,
                SpatialMetreMaterialLedger materials, StagedMetreHydrology water) {
            if (materials == null || !materials.binds(dry()))
                throw new IllegalArgumentException("Materials must be measured on the final composed native patch");
            if (water != null && !water.witness().dryFingerprint().equals(dry().witness().patchFingerprint()))
                throw new IllegalArgumentException("Water must be re-solved on the final composed native patch");
            return new SpatialMetrePlanCompiler.Geometry(slotId, alternativeId, dry(), water, materials);
        }
    }
    public static Result compile(MetreCatchmentCompiler.Compiled parent, Request request) {
        java.util.Objects.requireNonNull(parent); java.util.Objects.requireNonNull(request);
        var shaped = parent.withMorphology(merged(parent.network().grades(), request.grades()),
                merged(parent.network().sections(), request.sections()));
        return finish(parent.evidence().fingerprint(), shaped.network(), shaped.stage(request.support(), request.maximumColumns()), request);
    }
    public static Result compile(MetreCatchmentCompiler.MaskedCompiled parent, Request request) {
        java.util.Objects.requireNonNull(parent); java.util.Objects.requireNonNull(request);
        var shaped = parent.withMorphology(merged(parent.network().grades(), request.grades()),
                merged(parent.network().sections(), request.sections()));
        return finish(parent.evidence().drainage().fingerprint(), shaped.network(), shaped.stage(request.support(), request.maximumColumns()), request);
    }
    private static Result finish(String evidence, MetreValleyNetwork network, StagedMetrePatch valley, Request request) {
        return new Result(evidence, network, valley, MetreCirquePlacement.compose(network, evidence, valley,
                request.cirques(), request.maximumCirques(), request.maximumColumns(), request.maximumObservationVisits()));
    }
    private static <T> Map<String, T> merged(Map<String, T> inherited, Map<String, T> overrides) {
        Map<String, T> result = new TreeMap<>(inherited); result.putAll(overrides); return Map.copyOf(result);
    }
}
