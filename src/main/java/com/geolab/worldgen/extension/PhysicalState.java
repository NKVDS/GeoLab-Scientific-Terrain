package com.geolab.worldgen.extension;

import com.geolab.worldgen.extension.ExtensionTypes.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Small pure-model state/transaction adapter. Minecraft realization is a separate consumer. */
public final class PhysicalState {
    public record InvalidationScope(Support support, Set<String> basinIds) {
        public InvalidationScope { java.util.Objects.requireNonNull(support); basinIds = Set.copyOf(basinIds); }
    }
    public record Column(double bedrockY, double sedimentThickness, List<EffectBundle.Span> voids) {
        public Column {
            if (!Double.isFinite(bedrockY)) throw new IllegalArgumentException("Nonfinite bedrock");
            ExtensionTypes.nonNegative(sedimentThickness, "sediment thickness"); voids = List.copyOf(voids);
        }
        public double surface() { return bedrockY + sedimentThickness; }
    }
    public record Snapshot(Map<Cell,Column> columns, Map<String,Double> inventory,
            Map<String,EffectBundle.MaterialBody> materials, Map<String,EffectBundle.BasinHydro> basins,
            Map<Cell,String> drainage, Set<String> affectedParentPorts, Set<StateKey> invalidations,
            Set<String> appliedEvents, Map<StateKey,List<InvalidationScope>> dependencyInvalidations,
            Map<String,Support> basinSupports, Map<String,Map<String,Double>> materialOrigins) {
        public Snapshot(Map<Cell,Column> columns, Map<String,Double> inventory,
                Map<String,EffectBundle.MaterialBody> materials, Map<String,EffectBundle.BasinHydro> basins,
                Map<Cell,String> drainage, Set<String> affectedParentPorts, Set<StateKey> invalidations,
                Set<String> appliedEvents, Map<StateKey,List<InvalidationScope>> dependencyInvalidations,
                Map<String,Support> basinSupports) {
            this(columns, inventory, materials, basins, drainage, affectedParentPorts, invalidations,
                    appliedEvents, dependencyInvalidations, basinSupports, Map.of());
        }
        public Snapshot {
            columns = Map.copyOf(columns); inventory = Map.copyOf(inventory); materials = Map.copyOf(materials);
            basins = Map.copyOf(basins); drainage = Map.copyOf(drainage);
            affectedParentPorts = Set.copyOf(affectedParentPorts); invalidations = Set.copyOf(invalidations);
            appliedEvents = Set.copyOf(appliedEvents);
            Map<StateKey,List<InvalidationScope>> scopes = new HashMap<>();
            dependencyInvalidations.forEach((key, values) -> scopes.put(key, List.copyOf(values)));
            dependencyInvalidations = Map.copyOf(scopes); basinSupports = Map.copyOf(basinSupports);
            Map<String,Map<String,Double>> origins = new HashMap<>();
            materialOrigins.forEach((body, values) -> origins.put(body, Map.copyOf(values)));
            materialOrigins = Map.copyOf(origins);
        }
        public Column column(Cell cell) {
            Column column = columns.get(cell);
            if (column == null) throw new IllegalArgumentException("Unplanned/unloaded column " + cell);
            return column;
        }
        public double conductivity(Cell cell) {
            return materials.values().stream().filter(body -> body.thickness().getOrDefault(cell, 0.0) > 0)
                    .mapToDouble(EffectBundle.MaterialBody::conductivity).sum();
        }
        public boolean invalidated(StateKey key, Support support) {
            return dependencyInvalidations.getOrDefault(key, List.of()).stream().anyMatch(scope -> overlaps(scope.support, support));
        }
        public boolean invalidated(StateKey key, String basinId, Support support) {
            return dependencyInvalidations.getOrDefault(key, List.of()).stream().anyMatch(scope ->
                    overlaps(scope.support, support) && (scope.basinIds.isEmpty() || scope.basinIds.contains(basinId)));
        }
        public Map<StateKey,List<Support>> invalidationScopes() {
            Map<StateKey,List<Support>> result = new HashMap<>();
            dependencyInvalidations.forEach((key, scopes) -> result.put(key, scopes.stream().map(InvalidationScope::support).toList()));
            return Map.copyOf(result);
        }
    }
    private Map<Cell,Column> columns;
    private Map<String,Double> inventory;
    private Map<String,EffectBundle.MaterialBody> materials = new HashMap<>();
    private Map<String,Map<String,Double>> materialOrigins = new HashMap<>();
    private Map<Cell,List<EffectBundle.Span>> removedRock = new HashMap<>();
    private Map<String,EffectBundle.BasinHydro> basins;
    private Map<Cell,String> drainage = new HashMap<>();
    private Set<String> parentPorts = new HashSet<>();
    private Set<StateKey> invalidations = new HashSet<>();
    private Map<StateKey,List<InvalidationScope>> invalidationScopes = new HashMap<>();
    private Map<String,Support> basinSupports = new HashMap<>();
    private Set<String> appliedEvents = new HashSet<>();
    private final Map<String,EffectBundle> committed = new HashMap<>();
    private String recipeBinding;

    public PhysicalState(Map<Cell,Column> columns, Map<String,Double> inventory,
            Map<String,EffectBundle.BasinHydro> basins) {
        this.columns = new TreeMap<>(columns); this.inventory = new HashMap<>(inventory);
        inventory.forEach((key, value) -> { ExtensionTypes.text(key, "inventory source");
            ExtensionTypes.nonNegative(value, "inventory volume"); });
        this.basins = new HashMap<>(basins);
    }
    public synchronized Snapshot snapshot() {
        return new Snapshot(columns, inventory, materials, basins, drainage, parentPorts, invalidations, appliedEvents,
                invalidationScopes, basinSupports, materialOrigins);
    }
    public synchronized boolean hasEvent(String eventId) { return appliedEvents.contains(eventId); }
    public synchronized EffectBundle committedEffect(String eventId) { return committed.get(eventId); }
    public synchronized PhysicalState copy() {
        PhysicalState result = new PhysicalState(columns, inventory, basins);
        result.materials = new HashMap<>(materials); result.drainage = new HashMap<>(drainage);
        result.materialOrigins = new HashMap<>(materialOrigins);
        removedRock.forEach((cell, spans) -> result.removedRock.put(cell, new ArrayList<>(spans)));
        result.parentPorts = new HashSet<>(parentPorts); result.invalidations = new HashSet<>(invalidations);
        invalidationScopes.forEach((key, scopes) -> result.invalidationScopes.put(key, new ArrayList<>(scopes)));
        result.basinSupports = new HashMap<>(basinSupports);
        result.appliedEvents = new HashSet<>(appliedEvents); result.committed.putAll(committed);
        result.recipeBinding = recipeBinding;
        return result;
    }
    synchronized void replaceWith(PhysicalState source) {
        Snapshot snap = source.snapshot();
        columns = new TreeMap<>(snap.columns); inventory = new HashMap<>(snap.inventory);
        materials = new HashMap<>(snap.materials); basins = new HashMap<>(snap.basins);
        materialOrigins = new HashMap<>(snap.materialOrigins);
        removedRock = new HashMap<>(); source.removedRock.forEach((cell, spans) ->
                removedRock.put(cell, new ArrayList<>(spans)));
        drainage = new HashMap<>(snap.drainage); parentPorts = new HashSet<>(snap.affectedParentPorts);
        invalidations = new HashSet<>(snap.invalidations); appliedEvents = new HashSet<>(snap.appliedEvents);
        invalidationScopes = new HashMap<>(); snap.dependencyInvalidations.forEach((key, scopes) ->
                invalidationScopes.put(key, new ArrayList<>(scopes)));
        basinSupports = new HashMap<>(snap.basinSupports);
        committed.clear(); committed.putAll(source.committed);
        recipeBinding = source.recipeBinding;
    }
    synchronized void bindRecipe(String signature) {
        if (recipeBinding != null && !recipeBinding.equals(signature))
            throw new IllegalArgumentException("Existing physical state belongs to a different frozen recipe");
        recipeBinding = signature;
    }
    /** Validate the entire effect before committing anything, including a shared source debit. */
    public synchronized boolean apply(EffectBundle effect) {
        String event = effect.provenance().eventId();
        if (appliedEvents.contains(event)) {
            if (!effect.equals(committed.get(event))) throw new IllegalArgumentException("Changed replay for " + event);
            return false;
        }
        Map<Cell,EffectBundle.ColumnDelta> geometry = new HashMap<>();
        effect.geometryDelta().forEach(delta -> geometry.put(delta.cell(), delta));
        Map<String,Double> nextInventory = new HashMap<>(inventory);
        for (EffectBundle.BedrockCredit credit : effect.bedrockCredits()) {
            if (nextInventory.containsKey(credit.sourceId()))
                throw new IllegalArgumentException("Measured source already exists: " + credit.sourceId());
            long stock = 0;
            for (var entry : credit.removals().entrySet()) {
                Cell cell = entry.getKey(); var removal = entry.getValue();
                Column before = columns.get(cell); var delta = geometry.get(cell);
                if (before == null || delta == null || delta.bedrockDelta() >= 0
                        || Double.compare(before.bedrockY(), removal.beforeBedrockY()) != 0
                        || Double.compare(before.bedrockY() + delta.bedrockDelta(), removal.afterBedrockY()) != 0)
                    throw new IllegalArgumentException("Bedrock credit is not the exact current cut at " + cell);
                if (before.sedimentThickness() != 0 || !delta.voids().isEmpty())
                    throw new IllegalArgumentException("Measured cut requires bare rock without new voids");
                long top = voxelHeight(removal.beforeBedrockY()), bottom = voxelHeight(removal.afterBedrockY());
                long volume;
                try { volume = Math.subtractExact(top, bottom); stock = Math.addExact(stock, volume); }
                catch (ArithmeticException overflow) { throw new IllegalArgumentException("Measured stock overflows", overflow); }
                if (volume <= 0 || stock > (1L << 53))
                    throw new IllegalArgumentException("Measured stock has no whole voxels or exceeds exact inventory range");
                for (EffectBundle.Span span : before.voids())
                    if (intersects(bottom, top, span)
                            || intersects(removal.afterBedrockY(), removal.beforeBedrockY(), span))
                        throw new IllegalArgumentException("Measured cut includes voids");
                for (EffectBundle.Span span : removedRock.getOrDefault(cell, List.of()))
                    if (intersects(bottom, top, span)) throw new IllegalArgumentException("Rock voxels already removed at " + cell);
            }
            nextInventory.put(credit.sourceId(), (double) stock);
        }
        Map<String,EffectBundle.MaterialBody> nextMaterials = new HashMap<>(materials);
        Map<String,Map<String,Double>> nextOrigins = new HashMap<>(materialOrigins);
        Map<Cell,Double> materialByCell = new HashMap<>();
        for (EffectBundle.MaterialEdit edit : effect.materialEdits()) {
            var expected = edit.expected(); String id = expected.bodyId();
            if (!expected.equals(materials.get(id))) throw new IllegalArgumentException("Stale/missing material edit " + id);
            Map<String,Double> origins = materialOrigins.get(id);
            if (origins == null || !near(sum(origins), expected.solidVolume()))
                throw new IllegalArgumentException("Material has no conserved transport provenance " + id);
            Map<String,Double> remaining = new HashMap<>(origins);
            for (var release : edit.releasedSolid().entrySet()) {
                Double stock = origins.get(release.getKey());
                if (stock == null || release.getValue() > stock)
                    throw new IllegalArgumentException("Release exceeds this body's source stock " + id);
                double retained = stock - release.getValue();
                if (retained == 0) remaining.remove(release.getKey()); else remaining.put(release.getKey(), retained);
                nextInventory.merge(release.getKey(), release.getValue(), PhysicalState::addSolid);
            }
            double released = sum(edit.releasedSolid());
            var replacement = edit.replacement();
            double remainingSolid = replacement == null ? 0 : replacement.solidVolume();
            if (!near(expected.solidVolume(), addSolid(remainingSolid, released))
                    || !near(sum(remaining), remainingSolid)
                    || remainingSolid > expected.solidVolume()
                    || released > 0 && remainingSolid == expected.solidVolume())
                throw new IllegalArgumentException("Material edit must conserve the old solid stock " + id);
            if (replacement == null) {
                if (!remaining.isEmpty()) throw new IllegalArgumentException("Full body removal must release all recorded stock " + id);
                nextMaterials.remove(id); nextOrigins.remove(id);
            } else {
                nextMaterials.put(id, replacement); nextOrigins.put(id, Map.copyOf(remaining));
                accumulateThickness(materialByCell, replacement, 1);
            }
            accumulateThickness(materialByCell, expected, -1);
        }
        for (EffectBundle.Transfer transfer : effect.transportLedger()) {
            double available = nextInventory.getOrDefault(transfer.sourceId(), 0.0);
            if (transfer.inputSolidVolume() > available)
                throw new IllegalArgumentException("Shared source exhausted: " + transfer.sourceId());
            nextInventory.put(transfer.sourceId(), available - transfer.inputSolidVolume());
        }
        Map<String,EffectBundle.MaterialBody> depositedBodies = new HashMap<>();
        for (EffectBundle.MaterialBody body : effect.materialBodies()) if (depositedBodies.putIfAbsent(body.bodyId(), body) != null)
            throw new IllegalArgumentException("Duplicate material body " + body.bodyId());
        Map<String,Double> storageByBody = new HashMap<>();
        Map<String,Map<String,Double>> depositedOrigins = new HashMap<>();
        depositedBodies.keySet().forEach(id -> depositedOrigins.put(id, new HashMap<>()));
        for (EffectBundle.Transfer transfer : effect.transportLedger()) if (transfer.materialBodyId() != null) {
            if (!depositedBodies.containsKey(transfer.materialBodyId()))
                throw new IllegalArgumentException("Transport links to absent material body " + transfer.materialBodyId());
            storageByBody.merge(transfer.materialBodyId(), transfer.storageSolidVolume(), PhysicalState::addSolid);
            if (transfer.storageSolidVolume() > 0)
                depositedOrigins.get(transfer.materialBodyId()).merge(transfer.sourceId(), transfer.storageSolidVolume(), PhysicalState::addSolid);
        }
        for (EffectBundle.MaterialBody body : depositedBodies.values())
            if (Math.abs(storageByBody.getOrDefault(body.bodyId(), 0.0) - body.solidVolume())
                    > 1e-8 * Math.max(1, body.solidVolume()))
                throw new IllegalArgumentException("Linked solid storage disagrees with porous material body " + body.bodyId());
        effect.materialBodies().forEach(body -> accumulateThickness(materialByCell, body, 1));
        Map<Cell,Double> depositionByCell = new HashMap<>();
        effect.geometryDelta().forEach(delta -> depositionByCell.put(delta.cell(), delta.sedimentDelta()));
        Set<Cell> deposits = new HashSet<>(materialByCell.keySet()); deposits.addAll(depositionByCell.keySet());
        for (Cell cell : deposits) {
            double material = materialByCell.getOrDefault(cell, 0.0), sediment = depositionByCell.getOrDefault(cell, 0.0);
            if (sediment < 0 && material >= 0 || Math.abs(material - sediment) > 1e-8)
                throw new IllegalArgumentException("Material and deposition disagree at " + cell);
        }
        for (String basin : effect.hydroChanges().keySet()) {
            Support previous = basinSupports.get(basin);
            if (previous != null && !effect.supportBounds().contains(previous))
                throw new IllegalArgumentException("Hydrology recompute narrows existing basin support");
        }
        Map<Cell,Column> nextColumns = new TreeMap<>(columns);
        Map<Cell,List<EffectBundle.Span>> nextRemovedRock = new HashMap<>(removedRock);
        for (EffectBundle.ColumnDelta delta : effect.geometryDelta()) {
            Column before = nextColumns.get(delta.cell());
            if (before == null) throw new IllegalArgumentException("Effect requires complete support state");
            List<EffectBundle.Span> voids = new ArrayList<>(before.voids()); voids.addAll(delta.voids());
            voids.sort(java.util.Comparator.comparingDouble(EffectBundle.Span::bottom));
            double previous = Double.NEGATIVE_INFINITY;
            for (EffectBundle.Span span : voids) {
                if (span.bottom() < previous) throw new IllegalArgumentException("Conflicting accumulated void spans");
                previous = span.top();
            }
            double bedrock = before.bedrockY() + delta.bedrockDelta();
            nextColumns.put(delta.cell(), new Column(bedrock, before.sedimentThickness() + delta.sedimentDelta(), voids));
            double top = Math.floor(before.bedrockY()), bottom = Math.floor(bedrock);
            if (bottom < top) {
                List<EffectBundle.Span> removals = new ArrayList<>(nextRemovedRock.getOrDefault(delta.cell(), List.of()));
                removals.add(new EffectBundle.Span(bottom, top)); nextRemovedRock.put(delta.cell(), List.copyOf(removals));
            }
        }
        for (EffectBundle.MaterialBody body : effect.materialBodies()) {
            if (nextMaterials.putIfAbsent(body.bodyId(), body) != null)
                throw new IllegalArgumentException("Duplicate material body " + body.bodyId());
            nextOrigins.put(body.bodyId(), Map.copyOf(depositedOrigins.get(body.bodyId())));
        }
        columns = nextColumns; inventory = nextInventory; materials = nextMaterials;
        materialOrigins = nextOrigins; removedRock = nextRemovedRock;
        basins.putAll(effect.hydroChanges()); drainage.putAll(effect.localDrainage());
        parentPorts.addAll(effect.affectedParentPorts()); invalidations.addAll(effect.invalidations());
        for (StateKey key : effect.invalidations()) {
            List<InvalidationScope> scopes = invalidationScopes.computeIfAbsent(key, unused -> new ArrayList<>());
            InvalidationScope scope = new InvalidationScope(effect.supportBounds(), effect.hydroCoverage().basinIds());
            if (!scopes.contains(scope)) scopes.add(scope);
        }
        if (!effect.hydroChanges().isEmpty()) {
            effect.hydroChanges().keySet().forEach(basin -> basinSupports.put(basin, effect.supportBounds()));
            for (StateKey key : List.of(StateKey.BASIN, StateKey.HYDROLOGY)) {
                List<InvalidationScope> scopes = invalidationScopes.get(key);
                if (scopes != null && effect.hydroCoverage().completeSupport()) {
                    for (int index = scopes.size() - 1; index >= 0; index--) {
                        InvalidationScope scope = scopes.get(index);
                        if (scope.basinIds.isEmpty() || !effect.supportBounds().contains(scope.support)) continue;
                        Set<String> remaining = new HashSet<>(scope.basinIds);
                        remaining.removeAll(effect.hydroCoverage().basinIds());
                        if (remaining.isEmpty()) scopes.remove(index);
                        else scopes.set(index, new InvalidationScope(scope.support, remaining));
                    }
                }
                if (scopes == null || scopes.isEmpty()) { invalidationScopes.remove(key); invalidations.remove(key); }
            }
        }
        appliedEvents.add(event); committed.put(event, effect);
        return true;
    }
    private static long voxelHeight(double height) {
        double floor = Math.floor(height);
        if (floor < -0x1.0p63 || floor >= 0x1.0p63)
            throw new IllegalArgumentException("Measured bedrock height exceeds whole-voxel range");
        return (long) floor;
    }
    private static boolean intersects(double bottom, double top, EffectBundle.Span span) {
        return bottom < span.top() && span.bottom() < top;
    }
    private static double addSolid(double left, double right) {
        return ExtensionTypes.nonNegative(left + right, "accumulated solid volume");
    }
    private static double sum(Map<String,Double> values) {
        double result = 0;
        for (double value : values.values()) result = addSolid(result, value);
        return result;
    }
    private static boolean near(double left, double right) {
        return Math.abs(left - right) <= 1e-8 * Math.max(1, Math.max(Math.abs(left), Math.abs(right)));
    }
    private static void accumulateThickness(Map<Cell,Double> result, EffectBundle.MaterialBody body, int sign) {
        body.thickness().forEach((cell, thickness) -> result.merge(cell, sign * thickness, (left, right) -> {
            double total = left + right;
            if (!Double.isFinite(total)) throw new IllegalArgumentException("Accumulated material thickness overflows");
            return total;
        }));
    }
    private static boolean overlaps(Support left, Support right) {
        return left.minX() <= right.maxX() && right.minX() <= left.maxX()
                && left.minZ() <= right.maxZ() && right.minZ() <= left.maxZ();
    }
}
