package com.geolab.worldgen.natural;

import com.geolab.worldgen.extension.EffectBundle;
import com.geolab.worldgen.extension.ExtensionTypes;
import com.geolab.worldgen.extension.ExtensionTypes.Cell;
import com.geolab.worldgen.extension.ExtensionTypes.Id;
import com.geolab.worldgen.extension.ExtensionTypes.Scale;
import com.geolab.worldgen.extension.ExtensionTypes.StateKey;
import com.geolab.worldgen.extension.ExtensionTypes.Support;
import com.geolab.worldgen.extension.PhysicalState;
import com.geolab.worldgen.metre.MetreErosionInventory;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositDebit;
import com.geolab.worldgen.metre.SpatialMetreMaterialLedger.DepositMaterial;
import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * One finite, supplied parent stage: freeze an integer rock cut, then execute
 * one funded deposit transaction. This is not parent closure, hydrological
 * validity, a natural admission gate, or authorization to write world blocks.
 */
public final class NativeEffectCompiler {
    private NativeEffectCompiler() {}

    /** Only this compiler can mint stock; caller inventory cannot mint a witness. */
    public static final class ErosionWitness {
        private final String parentId, recipeSignature, sourceId;
        private final Support support;
        private final StagedMetrePatch baseline, postCut;
        private final MetreErosionInventory.Source source;
        private final PhysicalState.Snapshot baselineState, postCutState;
        private final EffectBundle cut;
        private final PhysicalState target;
        private boolean consumed;

        private ErosionWitness(String parentId, String recipeSignature, Support support,
                StagedMetrePatch baseline, StagedMetrePatch postCut,
                MetreErosionInventory.Source source, PhysicalState.Snapshot baselineState,
                EffectBundle cut, PhysicalState target) {
            this.parentId = parentId; this.recipeSignature = recipeSignature; this.support = support;
            this.baseline = baseline; this.postCut = postCut; this.source = source;
            this.sourceId = source.resource().sourceId(); this.baselineState = baselineState;
            this.cut = cut; this.target = target; this.postCutState = target.snapshot();
        }
        public String parentId() { return parentId; }
        public String recipeSignature() { return recipeSignature; }
        /** The exact patch-qualified transport resource, not an arbitrary inventory alias. */
        public String sourceId() { return sourceId; }
        public Support support() { return support; }
        public StagedMetrePatch baseline() { return baseline; }
        public StagedMetrePatch postCut() { return postCut; }
        public MetreErosionInventory.Source source() { return source; }
        public PhysicalState.Snapshot baselineState() { return baselineState; }
        public PhysicalState.Snapshot postCutState() { return postCutState; }
        public String erosionEventId() { return cut.provenance().eventId(); }
        public String geometryRelation() { return postCut.geometryRelation(); }
        /** Single witness-owned execution target. Copies are not new transport accounts. */
        public PhysicalState target() { return target; }
    }

    /** Explicit semantic-to-vanilla mapping and the body's independently supplied properties. */
    public record BodyBinding(String bodyId, Id semanticMaterial, DepositMaterial proxy,
            double porosity, double conductivity, String physicalBasis) {
        public BodyBinding {
            ExtensionTypes.text(bodyId, "body identity"); Objects.requireNonNull(semanticMaterial);
            Objects.requireNonNull(proxy); MetreErosionInventory.solidDebit(0, porosity);
            ExtensionTypes.nonNegative(conductivity, "body conductivity");
            ExtensionTypes.text(physicalBasis, "physical property basis");
        }
    }

    public record Realization(ErosionWitness witness, SpatialMetreMaterialLedger materials,
            PhysicalState.Snapshot before, PhysicalState.Snapshot after, EffectBundle effect,
            Map<String,BodyBinding> bodyBindings, double quantizationReserveSolid,
            String finalFingerprint) {
        public Realization { bodyBindings = Map.copyOf(bodyBindings); }
    }

    /** The baseline is read, never mutated. Recipe identity is part of the frozen source. */
    public static ErosionWitness freezeErosion(String parentId, String recipeSignature,
            PhysicalState baseline, EffectBundle cut, StagedMetrePatch.Bounds bounds, int maximumColumns) {
        ExtensionTypes.text(parentId, "parent identity"); ExtensionTypes.text(recipeSignature, "recipe signature");
        Objects.requireNonNull(baseline); Objects.requireNonNull(cut); Objects.requireNonNull(bounds);
        Support support = support(bounds);
        if (support.cells() > maximumColumns || maximumColumns < 1)
            throw new IllegalArgumentException("Erosion sampling budget exhausted");
        PhysicalState unfunded = baseline.copy();
        PhysicalState.Snapshot before = unfunded.snapshot();
        validateBaseline(before, support);
        validateEffect(cut, parentId, support);
        if (!cut.materialBodies().isEmpty() || !cut.transportLedger().isEmpty())
            throw new IllegalArgumentException("Erosion freeze accepts geometry only");
        for (EffectBundle.ColumnDelta delta : cut.geometryDelta())
            if (delta.sedimentDelta() != 0 || delta.bedrockDelta() > 0 || !integer(delta.bedrockDelta()))
                throw new IllegalArgumentException("Only integer rock cuts are measurable stock; no sediment removal");
        unfunded.apply(cut);
        var after = unfunded.snapshot();
        String identity = ExtensionTypes.token(parentId) + ExtensionTypes.token(recipeSignature)
                + ExtensionTypes.token(cut.epoch()) + ExtensionTypes.token(cut.provenance())
                + ExtensionTypes.token(new TreeMap<>(before.columns()));
        StagedMetrePatch dry = StagedMetrePatch.sampleFinalDry((x, z) -> {
            double y = before.column(new Cell(x, z)).surface();
            return new StagedMetrePatch.DryColumn(y, y);
        }, identity + "/baseline", bounds, maximumColumns);
        StagedMetrePatch postCut = StagedMetrePatch.sampleFinalDry((x, z) ->
                new StagedMetrePatch.DryColumn(before.column(new Cell(x, z)).surface(),
                        after.column(new Cell(x, z)).surface()), identity + "/cut", bounds, maximumColumns);
        long stock = postCut.witness().removedCubicMetres();
        if (stock < 1 || stock > (1L << 53))
            throw new IllegalArgumentException("Cut removed no stock or exceeds exact extension inventory range");
        var source = new MetreErosionInventory.Source("native-effect/" + ExtensionTypes.hash(identity), postCut);
        // PhysicalState has no credit transaction: mint only this measured account
        // into a new isolated stage, then replay the exact cut to preserve its event.
        PhysicalState target = new PhysicalState(before.columns(), Map.of(source.resource().sourceId(), (double) stock), Map.of());
        target.apply(cut);
        return new ErosionWitness(parentId, recipeSignature, support, dry, postCut, source, before, cut, target);
    }

    /** Compatibility fixture entry point; production callers should supply a recipe signature. */
    public static ErosionWitness freezeErosion(String parentId, PhysicalState baseline,
            EffectBundle cut, StagedMetrePatch.Bounds bounds, int maximumColumns) {
        return freezeErosion(parentId, "supplied-stage/" + parentId, baseline, cut, bounds, maximumColumns);
    }
    public static ErosionWitness freezeErosion(String parentId, PhysicalState baseline,
            EffectBundle cut, StagedMetrePatch.Bounds bounds) {
        return freezeErosion(parentId, baseline, cut, bounds, Math.toIntExact((long) bounds.width() * bounds.depth()));
    }

    /** Vanilla-semantic compatibility: bind the given physical evidence without a semantic alias. */
    public static Realization realize(ErosionWitness witness, PhysicalState target,
            EffectBundle effect, SpatialMetreMaterialLedger materials) {
        Map<String,BodyBinding> bindings = new HashMap<>();
        for (EffectBundle.MaterialBody body : effect.materialBodies()) {
            DepositMaterial proxy = java.util.Arrays.stream(DepositMaterial.values())
                    .filter(value -> value.blockId().equals(body.semanticMaterial().value())).findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Semantic material requires an explicit proxy binding"));
            if (bindings.put(body.bodyId(), new BodyBinding(body.bodyId(), body.semanticMaterial(), proxy,
                    body.porosity(), body.conductivity(), body.physicalBasis())) != null)
                throw new IllegalArgumentException("Duplicate body binding");
        }
        return realize(witness, target, effect, materials, bindings);
    }

    /**
     * Validate privately, compare the entire final transaction, then atomically
     * apply once. Each transfer debits rounded integer stock, stores the actual
     * porous solid, and names the rounding difference as output. That output is
     * reported as an unplaced quantization reserve, never credited again and
     * never claimed to be a measured boundary export.
     */
    public static Realization realize(ErosionWitness witness, PhysicalState target,
            EffectBundle effect, SpatialMetreMaterialLedger materials, Map<String,BodyBinding> bodyBindings) {
        Objects.requireNonNull(witness); Objects.requireNonNull(target); Objects.requireNonNull(effect);
        Objects.requireNonNull(materials); Map<String,BodyBinding> bindings = Map.copyOf(bodyBindings);
        synchronized (witness) {
            synchronized (target) {
                if (witness.consumed || target != witness.target())
                    throw new IllegalArgumentException("Witness stock is consumed or target is not its owned parent stage");
                if (!target.snapshot().equals(witness.postCutState())
                        || !witness.cut.equals(target.committedEffect(witness.erosionEventId())))
                    throw new IllegalArgumentException("Target differs from the entire frozen post-cut state/events");
                long demand = validateDeposit(witness, effect, materials, bindings);
                var before = target.snapshot();
                PhysicalState candidate = target.copy();
                if (!candidate.apply(effect)) throw new IllegalArgumentException("Deposit event replay is unsupported");
                var after = candidate.snapshot();
                verifyFinal(witness, materials, effect, before, after, demand);
                String fingerprint = finalFingerprint(witness, materials, effect, bindings, after);
                double reserve = effect.transportLedger().stream().mapToDouble(EffectBundle.Transfer::outputSolidVolume).sum();
                if (!target.apply(effect)) throw new IllegalArgumentException("Deposit event changed during realization");
                witness.consumed = true;
                return new Realization(witness, materials, before, after, effect, bindings, reserve, fingerprint);
            }
        }
    }

    private static void validateBaseline(PhysicalState.Snapshot state, Support support) {
        if (state.columns().size() != support.cells() || state.columns().keySet().stream().anyMatch(cell -> !support.contains(cell)))
            throw new IllegalArgumentException("Baseline requires exactly the fully supplied parent support");
        if (!state.inventory().isEmpty() || !state.materials().isEmpty() || !state.basins().isEmpty()
                || !state.drainage().isEmpty() || !state.affectedParentPorts().isEmpty()
                || !state.invalidations().isEmpty() || !state.dependencyInvalidations().isEmpty()
                || !state.basinSupports().isEmpty() || !state.materialOrigins().isEmpty() || !state.appliedEvents().isEmpty())
            throw new IllegalArgumentException("Unsupported external inventory, existing bodies, hydro/topology or baseline events");
        for (var column : state.columns().values())
            if (!column.voids().isEmpty() || column.sedimentThickness() != 0 || !integer(column.bedrockY()))
                throw new IllegalArgumentException("Baseline must be integer bare rock without sediment or voids");
    }

    private static void validateEffect(EffectBundle effect, String parentId, Support support) {
        if (!support.equals(effect.supportBounds()) || !parentId.equals(effect.provenance().stableOwnerId()))
            throw new IllegalArgumentException("Effect has a foreign parent or support");
        // Joint PhysicalState transactions mint credits and release old bodies
        // themselves. This bounded bridge owns exactly one measured account
        // and accepts neither additional credits nor edits of existing stock.
        if (!effect.bedrockCredits().isEmpty() || !effect.materialEdits().isEmpty())
            throw new IllegalArgumentException("Unsupported measured-credit or material-edit transaction");
        if (effect.geometryDelta().stream().anyMatch(delta -> !delta.voids().isEmpty())
                || !effect.hydroChanges().isEmpty() || !effect.localDrainage().isEmpty()
                || !effect.affectedParentPorts().isEmpty() || !effect.hydroCoverage().equals(EffectBundle.HydroCoverage.unknown())
                || !effect.invalidations().equals(Set.of(StateKey.BASIN, StateKey.HYDROLOGY)))
            throw new IllegalArgumentException("Unsupported void, hydro/topology or invalidation transaction");
    }

    private static long validateDeposit(ErosionWitness witness, EffectBundle effect,
            SpatialMetreMaterialLedger ledger, Map<String,BodyBinding> bindings) {
        validateEffect(effect, witness.parentId(), witness.support());
        if (!effect.epoch().equals(witness.cut.epoch()) || effect.provenance().eventId().equals(witness.erosionEventId()))
            throw new IllegalArgumentException("Deposit epoch or event differs from its frozen stage");
        if (!ledger.binds(witness.postCut())) throw new IllegalArgumentException("Deposit ledger belongs to another dry witness");
        Map<String,DepositDebit> debits = new HashMap<>();
        long demand = 0;
        for (DepositDebit debit : ledger.deposits()) {
            if (!debit.source().equals(witness.source().resource()))
                throw new IllegalArgumentException("Deposit ledger names an unmeasured or foreign source");
            debits.put(debit.id(), debit); demand = Math.addExact(demand, debit.solidCubicMetres());
        }
        if (debits.isEmpty() || demand > witness.source().solidCubicMetres()
                || !ledger.demand().equals(Map.of(witness.source().resource(), demand)))
            throw new IllegalArgumentException("Rounded deposit demand exceeds measured stock or has foreign demand");
        Map<Cell,Double> geometry = new HashMap<>();
        for (var delta : effect.geometryDelta()) {
            if (delta.bedrockDelta() != 0 || delta.sedimentDelta() < 0 || !integer(delta.sedimentDelta()))
                throw new IllegalArgumentException("Deposit requires integer sediment-only geometry");
            geometry.put(delta.cell(), delta.sedimentDelta());
        }
        Map<String,Map<Cell,Double>> thickness = new HashMap<>();
        debits.keySet().forEach(id -> thickness.put(id, new HashMap<>()));
        var bounds = witness.postCut().bounds();
        for (int dz = 0; dz < bounds.depth(); dz++) for (int dx = 0; dx < bounds.width(); dx++) {
            int x = bounds.minX() + dx, z = bounds.minZ() + dz;
            double top = ledger.finalSurfaceY(witness.postCut(), x, z);
            if (!integer(top)) throw new IllegalArgumentException("Fractional final deposits are unsupported by integer body contract");
            double added = top - witness.postCut().stagedHeight(x, z);
            if (geometry.getOrDefault(new Cell(x, z), 0.0) != added)
                throw new IllegalArgumentException("Deposit geometry differs from the frozen final surface");
            for (var layer : ledger.layersAt(x, z))
                thickness.get(layer.depositId()).put(new Cell(x, z), (double) ((long) layer.maxY() - layer.minY() + 1));
        }
        Map<String,EffectBundle.MaterialBody> bodies = new HashMap<>();
        for (var body : effect.materialBodies()) {
            if (bodies.put(body.bodyId(), body) != null) throw new IllegalArgumentException("Duplicate body identity");
            DepositDebit debit = debits.get(body.bodyId()); BodyBinding binding = bindings.get(body.bodyId());
            if (debit == null || binding == null || !body.bodyId().equals(binding.bodyId())
                    || !body.support().equals(witness.support()) || !body.semanticMaterial().equals(binding.semanticMaterial())
                    || binding.proxy() != debit.material() || body.porosity() != debit.voidFraction()
                    || body.porosity() != binding.porosity() || body.conductivity() != binding.conductivity()
                    || !body.physicalBasis().equals(binding.physicalBasis()))
                throw new IllegalArgumentException("Body identity, support, proxy or physical properties differ from evidence");
            Map<Cell,Double> positive = new HashMap<>();
            body.thickness().forEach((cell, value) -> { if (value > 0) positive.put(cell, value); });
            if (!positive.equals(thickness.get(body.bodyId())) || body.volume() != debit.bulkCubicMetres()
                    || MetreErosionInventory.solidDebit(debit.bulkCubicMetres(), body.porosity()) != debit.solidCubicMetres())
                throw new IllegalArgumentException("Body bulk geometry differs from its native deposit intervals");
        }
        if (!bodies.keySet().equals(debits.keySet()) || !bindings.keySet().equals(debits.keySet()))
            throw new IllegalArgumentException("Exact ledger/body/binding identity set required");
        Set<String> funded = new HashSet<>();
        for (var transfer : effect.transportLedger()) {
            DepositDebit debit = debits.get(transfer.materialBodyId());
            if (!witness.sourceId().equals(transfer.sourceId()) || debit == null || !funded.add(transfer.materialBodyId()))
                throw new IllegalArgumentException("Foreign or duplicate transfer source/body identity");
            var body = bodies.get(transfer.materialBodyId());
            double solid = body.solidVolume();
            if (transfer.inputSolidVolume() != debit.solidCubicMetres() || !integer(transfer.inputSolidVolume())
                    || !near(transfer.storageSolidVolume(), solid)
                    || !near(transfer.outputSolidVolume(), debit.solidCubicMetres() - solid))
                throw new IllegalArgumentException("Transfer must debit exact rounded stock; only rounding reserve may remain unstored");
        }
        if (!funded.equals(debits.keySet())) throw new IllegalArgumentException("Every exact body needs its measured-source transfer");
        return demand;
    }

    private static void verifyFinal(ErosionWitness witness, SpatialMetreMaterialLedger ledger, EffectBundle effect,
            PhysicalState.Snapshot before, PhysicalState.Snapshot after, long demand) {
        Map<Cell,PhysicalState.Column> columns = new HashMap<>();
        for (var entry : before.columns().entrySet()) {
            Cell cell = entry.getKey(); var column = entry.getValue();
            columns.put(cell, new PhysicalState.Column(column.bedrockY(),
                    ledger.finalSurfaceY(witness.postCut(), cell.x(), cell.z()) - column.bedrockY(), List.of()));
        }
        Map<String,EffectBundle.MaterialBody> bodies = new HashMap<>();
        effect.materialBodies().forEach(body -> bodies.put(body.bodyId(), body));
        // PhysicalState records the source provenance of every stored porous
        // body. Reconstruct that exact nested map in the expected snapshot;
        // the legacy snapshot constructor would otherwise default origins to
        // an empty map and reject every valid funded realization.
        Map<String,Map<String,Double>> materialOrigins = new HashMap<>();
        bodies.keySet().forEach(id -> materialOrigins.put(id, new HashMap<>()));
        for (var transfer : effect.transportLedger()) {
            if (transfer.materialBodyId() != null && transfer.storageSolidVolume() > 0) {
                materialOrigins.get(transfer.materialBodyId())
                        .merge(transfer.sourceId(), transfer.storageSolidVolume(), Double::sum);
            }
        }
        Set<String> events = new HashSet<>(before.appliedEvents()); events.add(effect.provenance().eventId());
        var expected = new PhysicalState.Snapshot(columns,
                Map.of(witness.sourceId(), (double) (witness.source().solidCubicMetres() - demand)), bodies,
                before.basins(), before.drainage(), before.affectedParentPorts(), before.invalidations(), events,
                before.dependencyInvalidations(), before.basinSupports(), materialOrigins);
        if (!after.equals(expected)) throw new IllegalArgumentException("Whole final snapshot differs from frozen dry/body/event accounting");
    }

    private static String finalFingerprint(ErosionWitness witness, SpatialMetreMaterialLedger ledger, EffectBundle effect,
            Map<String,BodyBinding> bindings, PhysicalState.Snapshot after) {
        List<String> values = new ArrayList<>(List.of("native-effect-stage/2", witness.sourceId(), witness.recipeSignature(),
                ledger.fingerprint(), effect.provenance().toString(), effect.epoch().toString(),
                new TreeMap<>(bindings).toString(), new TreeMap<>(after.columns()).toString(),
                new TreeMap<>(after.inventory()).toString(), new TreeSet<>(after.appliedEvents()).toString()));
        new TreeMap<>(after.materials()).forEach((id, body) -> values.add(id + "/" + body.semanticMaterial() + "/"
                + body.support() + "/" + new TreeMap<>(body.thickness()) + "/" + body.porosity() + "/"
                + body.conductivity() + "/" + body.physicalBasis()));
        return ExtensionTypes.hash(values.stream().map(ExtensionTypes::token).collect(java.util.stream.Collectors.joining()));
    }
    private static boolean integer(double value) { return Double.isFinite(value) && value == Math.rint(value); }
    private static boolean near(double a, double b) { return Math.abs(a - b) <= 1e-10 * Math.max(1, Math.abs(b)); }
    private static Support support(StagedMetrePatch.Bounds bounds) {
        return new Support(bounds.minX(), bounds.minZ(), Math.addExact(bounds.minX(), bounds.width() - 1),
                Math.addExact(bounds.minZ(), bounds.depth() - 1), Scale.COLUMN);
    }
}
