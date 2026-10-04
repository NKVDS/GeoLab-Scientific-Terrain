package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/** Physical consequences are public typed state, not arbitrary extension maps. */
public record EffectBundle(List<ColumnDelta> geometryDelta, List<MaterialBody> materialBodies,
        List<Transfer> transportLedger, Map<String,BasinHydro> hydroChanges,
        Map<Cell,String> localDrainage, Set<String> affectedParentPorts,
        Support supportBounds, Epoch epoch, Provenance provenance, Set<StateKey> invalidations,
        HydroCoverage hydroCoverage, List<BedrockCredit> bedrockCredits, List<MaterialEdit> materialEdits) {
    public static final String PHYSICAL_CONTRACT_VERSION = "solid-bulk-linked-basin-coverage/1";
    public static final String MATERIAL_VOLUME_BASIS = "bulk-column-unit-area/solid-porosity-1";
    public EffectBundle(List<ColumnDelta> geometryDelta, List<MaterialBody> materialBodies,
            List<Transfer> transportLedger, Map<String,BasinHydro> hydroChanges,
            Map<Cell,String> localDrainage, Set<String> affectedParentPorts,
            Support supportBounds, Epoch epoch, Provenance provenance, Set<StateKey> invalidations) {
        this(geometryDelta, materialBodies, transportLedger, hydroChanges, localDrainage, affectedParentPorts,
                supportBounds, epoch, provenance, invalidations, HydroCoverage.unknown(), List.of(), List.of());
    }
    public EffectBundle(List<ColumnDelta> geometryDelta, List<MaterialBody> materialBodies,
            List<Transfer> transportLedger, Map<String,BasinHydro> hydroChanges,
            Map<Cell,String> localDrainage, Set<String> affectedParentPorts,
            Support supportBounds, Epoch epoch, Provenance provenance, Set<StateKey> invalidations,
            HydroCoverage hydroCoverage) {
        this(geometryDelta, materialBodies, transportLedger, hydroChanges, localDrainage, affectedParentPorts,
                supportBounds, epoch, provenance, invalidations, hydroCoverage, List.of(), List.of());
    }
    public EffectBundle {
        geometryDelta = List.copyOf(geometryDelta); materialBodies = List.copyOf(materialBodies);
        transportLedger = List.copyOf(transportLedger); hydroChanges = Map.copyOf(hydroChanges);
        localDrainage = Map.copyOf(localDrainage); affectedParentPorts = Set.copyOf(affectedParentPorts);
        Objects.requireNonNull(supportBounds); Objects.requireNonNull(epoch); Objects.requireNonNull(provenance);
        invalidations = Set.copyOf(invalidations); Objects.requireNonNull(hydroCoverage);
        bedrockCredits = List.copyOf(bedrockCredits); materialEdits = List.copyOf(materialEdits);
        if (hydroCoverage.completeSupport() && (hydroChanges.isEmpty()
                || !hydroChanges.keySet().equals(hydroCoverage.basinIds())))
            throw new IllegalArgumentException("Full hydrology coverage must enumerate exactly all recomputed basins");
        Set<Cell> seen = new HashSet<>();
        for (ColumnDelta delta : geometryDelta) {
            if (!supportBounds.contains(delta.cell) || !seen.add(delta.cell))
                throw new IllegalArgumentException("Geometry outside support or duplicated column");
        }
        for (MaterialBody body : materialBodies) {
            if (!supportBounds.contains(body.support)) throw new IllegalArgumentException("Material outside support");
        }
        Set<String> sources = new HashSet<>(); Set<Cell> creditedCells = new HashSet<>();
        for (BedrockCredit credit : bedrockCredits) {
            if (!sources.add(credit.sourceId())) throw new IllegalArgumentException("Duplicate bedrock credit source");
            for (Cell cell : credit.removals().keySet())
                if (!supportBounds.contains(cell) || !creditedCells.add(cell))
                    throw new IllegalArgumentException("Bedrock credit outside support or overlapping source accounts");
        }
        Set<String> bodies = new HashSet<>();
        for (MaterialBody body : materialBodies)
            if (!bodies.add(body.bodyId())) throw new IllegalArgumentException("Duplicate material body " + body.bodyId());
        for (MaterialEdit edit : materialEdits) {
            if (!bodies.add(edit.expected().bodyId())) throw new IllegalArgumentException("Duplicate edited/new material body");
            if (!supportBounds.contains(edit.expected().support()) || (edit.replacement() != null
                    && !supportBounds.contains(edit.replacement().support())))
                throw new IllegalArgumentException("Material edit outside support");
        }
        for (Cell cell : localDrainage.keySet()) if (!supportBounds.contains(cell))
            throw new IllegalArgumentException("Drainage outside support");
        for (String port : affectedParentPorts) ExtensionTypes.text(port, "affected parent port");
        if (!geometryDelta.isEmpty() && (!invalidations.contains(StateKey.BASIN)
                || !invalidations.contains(StateKey.HYDROLOGY)))
            throw new IllegalArgumentException("Geometry must invalidate dependent basin/hydrology");
        if ((!materialBodies.isEmpty() || !materialEdits.isEmpty()) && !invalidations.contains(StateKey.HYDROLOGY))
            throw new IllegalArgumentException("Material must invalidate dependent hydrology");
    }
    public record Span(double bottom, double top) {
        public Span {
            if (!Double.isFinite(bottom) || !Double.isFinite(top) || bottom >= top)
                throw new IllegalArgumentException("Invalid vertical void span");
        }
    }
    public record ColumnDelta(Cell cell, double bedrockDelta, double sedimentDelta, List<Span> voids) {
        public ColumnDelta {
            Objects.requireNonNull(cell); voids = List.copyOf(voids);
            if (!Double.isFinite(bedrockDelta) || !Double.isFinite(sedimentDelta))
                throw new IllegalArgumentException("Nonfinite geometry delta");
            double previous = Double.NEGATIVE_INFINITY;
            for (Span span : voids) {
                if (span.bottom < previous) throw new IllegalArgumentException("Overlapping/unordered void spans");
                previous = span.top;
            }
        }
    }
    /** The amount is derived from actual whole voxels, never supplied by the caller. */
    public record BedrockCredit(String sourceId, Map<Cell,RockRemoval> removals) {
        public BedrockCredit {
            ExtensionTypes.text(sourceId, "measured bedrock source"); removals = Map.copyOf(removals);
            if (removals.isEmpty()) throw new IllegalArgumentException("Empty bedrock credit");
        }
    }
    public record RockRemoval(double beforeBedrockY, double afterBedrockY) {
        public RockRemoval {
            if (!Double.isFinite(beforeBedrockY) || !Double.isFinite(afterBedrockY)
                    || beforeBedrockY <= afterBedrockY)
                throw new IllegalArgumentException("Invalid measured bedrock removal");
        }
    }
    /** Exact prior body evidence; released solids retain their recorded transport origins. */
    public record MaterialEdit(MaterialBody expected, MaterialBody replacement, Map<String,Double> releasedSolid) {
        public MaterialEdit {
            Objects.requireNonNull(expected); releasedSolid = Map.copyOf(releasedSolid);
            if (replacement != null && (!expected.bodyId().equals(replacement.bodyId())
                    || !expected.semanticMaterial().equals(replacement.semanticMaterial())))
                throw new IllegalArgumentException("Replacement must retain body identity and semantic material");
            releasedSolid.forEach((source, amount) -> {
                ExtensionTypes.text(source, "released solid source");
                ExtensionTypes.nonNegative(amount, "released solid volume");
            });
        }
    }
    public record MaterialBody(String bodyId, Id semanticMaterial, Support support,
            Map<Cell,Double> thickness, double porosity, double conductivity, String physicalBasis) {
        public MaterialBody {
            ExtensionTypes.text(bodyId, "material body id"); Objects.requireNonNull(semanticMaterial);
            Objects.requireNonNull(support); thickness = Map.copyOf(thickness);
            if (!Double.isFinite(porosity) || porosity < 0 || porosity >= 1)
                throw new IllegalArgumentException("Invalid material porosity");
            ExtensionTypes.nonNegative(conductivity, "material conductivity");
            ExtensionTypes.text(physicalBasis, "material property basis");
            thickness.forEach((cell, value) -> {
                if (!support.contains(cell)) throw new IllegalArgumentException("Material thickness outside support");
                ExtensionTypes.nonNegative(value, "material thickness");
            });
            ExtensionTypes.nonNegative(thickness.values().stream().mapToDouble(Double::doubleValue).sum(), "bulk material volume");
        }
        /** Geometric bulk volume: each column cell has one square model metre of area. */
        public double volume() { return thickness.values().stream().mapToDouble(Double::doubleValue).sum(); }
        public double solidVolume() { return volume() * (1 - porosity); }
        public String volumeBasisVersion() { return MATERIAL_VOLUME_BASIS; }
    }
    /** All amounts are solid volume; stored material must link to its actual bulk body. */
    public record Transfer(String sourceId, String materialBodyId, double inputSolidVolume,
            double outputSolidVolume, double storageSolidVolume) {
        public Transfer(String sourceId, double inputSolidVolume, double outputSolidVolume, double storageSolidVolume) {
            this(sourceId, null, inputSolidVolume, outputSolidVolume, storageSolidVolume);
        }
        public Transfer {
            ExtensionTypes.text(sourceId, "source budget identity");
            if (materialBodyId != null) ExtensionTypes.text(materialBodyId, "transfer material body identity");
            ExtensionTypes.nonNegative(inputSolidVolume, "transfer solid input");
            ExtensionTypes.nonNegative(outputSolidVolume, "transfer solid output");
            ExtensionTypes.nonNegative(storageSolidVolume, "transfer solid storage");
            if (storageSolidVolume > 0 && materialBodyId == null)
                throw new IllegalArgumentException("Stored solid volume requires explicit material body linkage");
            if (Math.abs(inputSolidVolume - outputSolidVolume - storageSolidVolume) > 1e-8 * Math.max(1, inputSolidVolume))
                throw new IllegalArgumentException("Unbalanced transport ledger");
        }
        public double inputVolume() { return inputSolidVolume; }
        public double outputVolume() { return outputSolidVolume; }
        public double storageVolume() { return storageSolidVolume; }
    }
    /** Empty IDs mean unknown dependencies, not an assertion that no basin was affected. */
    public record HydroCoverage(Set<String> basinIds, boolean completeSupport) {
        public HydroCoverage {
            basinIds = Set.copyOf(basinIds);
            basinIds.forEach(basin -> ExtensionTypes.text(basin, "hydrology basin identity"));
            if (completeSupport && basinIds.isEmpty())
                throw new IllegalArgumentException("Complete hydro coverage needs explicit basin identities");
        }
        public static HydroCoverage unknown() { return new HydroCoverage(Set.of(), false); }
        public static HydroCoverage affected(Set<String> basinIds) { return new HydroCoverage(basinIds, false); }
        public static HydroCoverage recomputed(Set<String> basinIds) { return new HydroCoverage(basinIds, true); }
    }
    public record BasinHydro(double waterLevel, double capacity, double outletY, double conductance,
            boolean hasWater) {
        public BasinHydro {
            if (!Double.isFinite(waterLevel) || !Double.isFinite(outletY))
                throw new IllegalArgumentException("Nonfinite basin elevation");
            ExtensionTypes.nonNegative(capacity, "basin capacity");
            ExtensionTypes.nonNegative(conductance, "basin conductance");
            if (hasWater && capacity == 0) throw new IllegalArgumentException("Water without accommodation");
            if (hasWater && waterLevel > outletY + 1e-8)
                throw new IllegalArgumentException("Standing water above the declared lowest outlet");
        }
    }
    public record Provenance(String eventId, Id moduleId, String moduleVersion, Id operatorId,
            String operatorVersion, String stableOwnerId, List<String> evidenceRefs) {
        public Provenance {
            ExtensionTypes.text(eventId, "event id"); Objects.requireNonNull(moduleId);
            ExtensionTypes.text(moduleVersion, "module version"); Objects.requireNonNull(operatorId);
            ExtensionTypes.text(operatorVersion, "operator version");
            ExtensionTypes.text(stableOwnerId, "owner id"); evidenceRefs = List.copyOf(evidenceRefs);
        }
    }
    public Set<Capability> neededCapabilities() {
        Set<Capability> result = new HashSet<>();
        if (!geometryDelta.isEmpty() || !bedrockCredits.isEmpty()) result.add(Capability.GEOMETRY);
        if (geometryDelta.stream().anyMatch(delta -> !delta.voids.isEmpty())) result.add(Capability.MULTI_SPAN_3D);
        if (!materialBodies.isEmpty() || !materialEdits.isEmpty()) result.add(Capability.MATERIAL);
        if (!transportLedger.isEmpty() || !bedrockCredits.isEmpty()
                || materialEdits.stream().anyMatch(edit -> edit.releasedSolid().values().stream().anyMatch(value -> value > 0)))
            result.add(Capability.TRANSPORT);
        if (!hydroChanges.isEmpty()) result.add(Capability.HYDROLOGY);
        if (!localDrainage.isEmpty() || !affectedParentPorts.isEmpty()) result.add(Capability.TOPOLOGY);
        return Set.copyOf(result);
    }
    public Set<StateKey> writtenState() {
        Set<StateKey> result = new HashSet<>();
        if (!geometryDelta.isEmpty() || !bedrockCredits.isEmpty()) result.add(StateKey.GEOMETRY);
        if (!materialBodies.isEmpty() || !materialEdits.isEmpty()) result.add(StateKey.MATERIAL);
        if (!transportLedger.isEmpty() || !bedrockCredits.isEmpty()
                || materialEdits.stream().anyMatch(edit -> edit.releasedSolid().values().stream().anyMatch(value -> value > 0)))
            result.add(StateKey.INVENTORY);
        if (!hydroChanges.isEmpty()) { result.add(StateKey.BASIN); result.add(StateKey.HYDROLOGY); }
        if (!localDrainage.isEmpty() || !affectedParentPorts.isEmpty()) result.add(StateKey.TOPOLOGY);
        result.addAll(invalidations);
        return Set.copyOf(result);
    }
    public void validateCapabilities(Set<Capability> declared, Set<Capability> consumers) {
        Set<Capability> needed = neededCapabilities();
        if (!declared.containsAll(needed) || !consumers.containsAll(needed))
            throw new IllegalArgumentException("Unsupported/undeclared effect capability: " + needed);
    }
    public static EffectBundle empty(Support support, Epoch epoch, Provenance provenance) {
        return new EffectBundle(List.of(), List.of(), List.of(), Map.of(), Map.of(), Set.of(),
                support, epoch, provenance, Set.of());
    }
}
