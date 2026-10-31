package com.geolab.worldgen.natural;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;

/**
 * Immutable continuation receipts minted only from COMPLETE executed solvers.
 * Every inventory is spatial or bound to one original canonical source port.
 * Liquid water is a volume, never a lake elevation or inferred discharge.
 * Reusing a receipt intentionally branches a deterministic history; it does
 * not claim two branches can spend their common stocks in one merged history.
 * No generic caller-supplied state or material-credit constructor is exposed.
 */
public final class SparseProcessChronology {
    public static final String VERSION = "sparse-process-chronology-v1";
    private SparseProcessChronology() {}

    public enum Process { LANDSCAPE, GLACIER }
    public record NodeInventory(String id, double xMetres, double zMetres, double areaSquareMetres,
                                double porosity, double bedrockYMetres, double sedimentSolidCubicMetres,
                                double mobileSolidCubicMetres, double iceDebrisSolidCubicMetres,
                                double liquidWaterCubicMetres, double iceCubicMetres,
                                double remainingErodibleRockCubicMetres) {
        public double groundYMetres() { return bedrockYMetres + sedimentSolidCubicMetres / (areaSquareMetres * (1 - porosity)); }
        public double iceThicknessMetres() { return iceCubicMetres / areaSquareMetres; }
        public double remainingErodibleThicknessMetres() { return remainingErodibleRockCubicMetres / areaSquareMetres; }
    }
    public record Stage(Process process, String sourceFingerprint, String resultFingerprint, String planFingerprint,
                        long workConsumed, int acceptedSteps, double executedYears) {}
    public record MaterialBalance(double initialStoredAndSourcesCubicMetres, double detachedBedrockCubicMetres,
                                   double exportedCubicMetres, double finalStoredAndSourcesCubicMetres,
                                   double residualCubicMetres) {}
    public record WaterBalance(double initialWaterEquivalentAndSourcesCubicMetres,
                               double surveyedIceWaterEquivalentCubicMetres, double precipitationCubicMetres,
                               double boundaryLiquidInflowCubicMetres, double nonRunoffCubicMetres,
                               double exportedWaterEquivalentCubicMetres, double finalWaterEquivalentAndSourcesCubicMetres,
                               double residualCubicMetres) {}

    public static final class Checkpoint {
        private final Mesh mesh;
        private final List<NodeInventory> nodes;
        private final Map<String, NodeInventory> byId;
        private final Map<String, Double> solidSources, iceSources, originalIceSources;
        private final List<Stage> stages;
        private final boolean glacialInventoryEstablished;
        private final double iceToWaterRatio;
        private final MaterialBalance materialBalance;
        private final WaterBalance waterBalance;
        private final String fingerprint, lastResultFingerprint;
        private Checkpoint(Mesh mesh, List<NodeInventory> nodes, Map<String, Double> solidSources,
                           Map<String, Double> iceSources, Map<String, Double> originalIceSources,
                           List<Stage> stages, boolean established, double iceToWaterRatio,
                           double initialSolid, double detached, double exportedSolid,
                           double initialWater, double surveyedWater, double precipitation,
                           double liquidInflow, double nonRunoff, double exportedWater) {
            this.mesh = mesh; this.nodes = List.copyOf(nodes); this.solidSources = freeze(solidSources);
            this.iceSources = freeze(iceSources); this.originalIceSources = freeze(originalIceSources);
            this.stages = List.copyOf(stages); glacialInventoryEstablished = established; this.iceToWaterRatio = iceToWaterRatio;
            var index = new TreeMap<String, NodeInventory>();
            for (var n : nodes) {
                if (index.put(n.id(), n) != null) throw new IllegalArgumentException("Duplicate continuation node");
                nonnegative(n.sedimentSolidCubicMetres(), n.mobileSolidCubicMetres(), n.iceDebrisSolidCubicMetres(),
                        n.liquidWaterCubicMetres(), n.iceCubicMetres(), n.remainingErodibleRockCubicMetres());
            }
            byId = Collections.unmodifiableMap(index);
            double finalSolid = solid(nodes, solidSources), finalWater = water(nodes, iceSources, iceToWaterRatio);
            materialBalance = new MaterialBalance(initialSolid, detached, exportedSolid, finalSolid,
                    initialSolid + detached - exportedSolid - finalSolid);
            waterBalance = new WaterBalance(initialWater, surveyedWater, precipitation, liquidInflow, nonRunoff,
                    exportedWater, finalWater, initialWater + surveyedWater + precipitation + liquidInflow - nonRunoff - exportedWater - finalWater);
            requireBalance(materialBalance.residualCubicMetres(), initialSolid + detached);
            requireBalance(waterBalance.residualCubicMetres(), initialWater + surveyedWater + precipitation + liquidInflow);
            lastResultFingerprint = stages.get(stages.size() - 1).resultFingerprint();
            fingerprint = NaturalDigests.digest(VERSION, mesh.fingerprint(), nodes.toString(), this.solidSources.toString(),
                    this.iceSources.toString(), this.originalIceSources.toString(), stages.toString(), Boolean.toString(established),
                    Double.toHexString(iceToWaterRatio), materialBalance.toString(), waterBalance.toString());
        }
        public SparseLandscapeEvolution.Context context() { return mesh.context(); }
        public String meshFingerprint() { return mesh.fingerprint(); }
        public String fingerprint() { return fingerprint; }
        public String lastResultFingerprint() { return lastResultFingerprint; }
        public List<NodeInventory> nodes() { return nodes; }
        public NodeInventory node(String id) {
            NodeInventory node = byId.get(id);
            if (node == null) throw new IllegalArgumentException("Unknown continuation node");
            return node;
        }
        public Map<String, Double> remainingSolidSources() { return solidSources; }
        public Map<String, Double> remainingIceSources() { return iceSources; }
        public Map<String, Double> originalIceSources() { return originalIceSources; }
        public List<Stage> stages() { return stages; }
        public long totalWorkConsumed() { return stages.stream().mapToLong(Stage::workConsumed).sum(); }
        public long totalAcceptedSteps() { return stages.stream().mapToLong(Stage::acceptedSteps).sum(); }
        public double executedYears() { return stages.stream().mapToDouble(Stage::executedYears).sum(); }
        public boolean glacialInventoryEstablished() { return glacialInventoryEstablished; }
        public double iceToWaterRatio() { return iceToWaterRatio; }
        public MaterialBalance materialBalance() { return materialBalance; }
        public WaterBalance waterBalance() { return waterBalance; }
        public void requireMesh(Mesh expected, String expectedFingerprint) {
            if (!context().equals(expected.context()) || !meshFingerprint().equals(expected.fingerprint())
                    || !fingerprint.equals(expectedFingerprint))
                throw new IllegalArgumentException("Foreign/stale continuation mesh, context or exact source version");
        }
    }

    static Checkpoint afterLandscape(Mesh mesh, SparseLandscapeEvolution.Plan plan, SparseLandscapeEvolution.Result result) {
        if (result.talusModel().isPresent())
            throw new IllegalArgumentException("Talus constitutive identity is not supported by the legacy continuation checkpoint");
        if (result.geologicalRockModel().isPresent())
            throw new IllegalArgumentException("Geological rock/provenance is not supported by the legacy continuation checkpoint");
        if (result.regolithModel().isPresent())
            throw new IllegalArgumentException("Regolith constitutive identity is not supported by the legacy continuation checkpoint");
        if (result.dryBedrockFailureModel().isPresent())
            throw new IllegalArgumentException("Dry bedrock failure identity is not supported by the legacy continuation checkpoint");
        result.requireComplete(); result.requireContext(mesh.context());
        requireBinding(mesh, result.meshFingerprint(), plan.fingerprint(), result.planFingerprint());
        var previous = result.previousCheckpoint(); var nodes = new ArrayList<NodeInventory>();
        for (var n : result.nodes()) {
            var prior = previous == null ? null : previous.node(n.id());
            double erodible = prior == null ? 0 : Math.max(0, prior.remainingErodibleRockCubicMetres()
                    - (prior.bedrockYMetres() - n.bedrockYMetres()) * n.areaSquareMetres());
            nodes.add(new NodeInventory(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), n.porosity(), n.bedrockYMetres(),
                    result.sedimentSolidCubicMetres(n.id()), n.mobileSolidCubicMetres(), 0, n.retainedRunoffCubicMetres(), 0, erodible));
        }
        var stages = prefix(previous);
        stages.add(new Stage(Process.LANDSCAPE, result.sourceFingerprint(), result.fingerprint(), plan.fingerprint(),
                result.workConsumed(), result.acceptedSteps(), result.history().stream().mapToDouble(h -> h.executedYears()).sum()));
        var s = result.solidBalance(); var w = result.waterBalance();
        return new Checkpoint(mesh, nodes, result.remainingSolidSources(), previous == null ? Map.of() : previous.remainingIceSources(),
                previous == null ? Map.of() : previous.originalIceSources(), stages, previous != null && previous.glacialInventoryEstablished(),
                previous == null ? 1 : previous.iceToWaterRatio(),
                previous == null ? initialSolid(mesh) : previous.materialBalance().initialStoredAndSourcesCubicMetres(),
                (previous == null ? 0 : previous.materialBalance().detachedBedrockCubicMetres()) + s.detachedBedrockCubicMetres(),
                (previous == null ? 0 : previous.materialBalance().exportedCubicMetres()) + s.exportedCubicMetres(),
                previous == null ? 0 : previous.waterBalance().initialWaterEquivalentAndSourcesCubicMetres(),
                previous == null ? 0 : previous.waterBalance().surveyedIceWaterEquivalentCubicMetres(),
                (previous == null ? 0 : previous.waterBalance().precipitationCubicMetres()) + w.rainfallCubicMetres(),
                (previous == null ? 0 : previous.waterBalance().boundaryLiquidInflowCubicMetres()) + w.boundaryInflowCubicMetres(),
                (previous == null ? 0 : previous.waterBalance().nonRunoffCubicMetres()) + w.nonRunoffCubicMetres(),
                (previous == null ? 0 : previous.waterBalance().exportedWaterEquivalentCubicMetres()) + w.outletExportCubicMetres());
    }

    static Checkpoint afterGlacier(Mesh mesh, SparseGlacialHistory.Plan plan, SparseGlacialHistory.Result result) {
        result.requireComplete(); result.requireContext(mesh.context());
        requireBinding(mesh, result.meshFingerprint(), plan.fingerprint(), result.planFingerprint());
        var previous = result.previousCheckpoint(); var nodes = new ArrayList<NodeInventory>();
        if (!result.sourceFingerprint().equals(previous == null ? mesh.fingerprint() : previous.fingerprint()))
            throw new IllegalArgumentException("Legacy one-way glacier result has no shared process prefix; continue from an explicit landscape checkpoint");
        for (var n : result.nodes()) nodes.add(new NodeInventory(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), n.porosity(),
                n.bedrockYMetres(), result.sedimentSolidCubicMetres(n.id()), n.inheritedMobileSolidCubicMetres(), n.debrisSolidCubicMetres(),
                result.liquidWaterCubicMetres(n.id()), result.iceCubicMetres(n.id()), n.remainingErodibleRockCubicMetres()));
        var stages = prefix(previous); stages.add(new Stage(Process.GLACIER, result.sourceFingerprint(), result.fingerprint(), plan.fingerprint(),
                result.workConsumed(), result.acceptedSteps(), result.history().stream().mapToDouble(h -> h.executedYears()).sum()));
        double ratio = 1 / plan.physics().waterToIce();
        boolean first = previous == null || !previous.glacialInventoryEstablished();
        var originals = new TreeMap<String, Double>();
        if (first) plan.boundaries().forEach(b -> originals.put(b.portId(), b.sourceIceCubicMetres()));
        else originals.putAll(previous.originalIceSources());
        var solidSources = previous == null ? originalSolidSources(mesh) : previous.remainingSolidSources();
        double surveyed = first ? (result.iceBalance().initialIceCubicMetres() + sum(originals)) * ratio : 0;
        var s = result.solidBalance(); var w = result.waterEquivalentBalance();
        return new Checkpoint(mesh, nodes, solidSources, result.remainingIceSources(), originals, stages, true, ratio,
                previous == null ? initialSolid(mesh) : previous.materialBalance().initialStoredAndSourcesCubicMetres(),
                (previous == null ? 0 : previous.materialBalance().detachedBedrockCubicMetres()) + s.detachedRockCubicMetres(),
                (previous == null ? 0 : previous.materialBalance().exportedCubicMetres()) + s.exportedCubicMetres(),
                previous == null ? 0 : previous.waterBalance().initialWaterEquivalentAndSourcesCubicMetres(),
                (previous == null ? 0 : previous.waterBalance().surveyedIceWaterEquivalentCubicMetres()) + surveyed,
                (previous == null ? 0 : previous.waterBalance().precipitationCubicMetres()) + w.precipitationCubicMetres(),
                previous == null ? 0 : previous.waterBalance().boundaryLiquidInflowCubicMetres(),
                previous == null ? 0 : previous.waterBalance().nonRunoffCubicMetres(),
                (previous == null ? 0 : previous.waterBalance().exportedWaterEquivalentCubicMetres()) + result.iceBalance().exportedIceCubicMetres() * ratio);
    }

    private static ArrayList<Stage> prefix(Checkpoint previous) { return new ArrayList<>(previous == null ? List.of() : previous.stages()); }
    private static void requireBinding(Mesh mesh, String actualMesh, String expectedPlan, String actualPlan) {
        if (!mesh.fingerprint().equals(actualMesh) || !expectedPlan.equals(actualPlan)) throw new IllegalArgumentException("Unbound executed continuation source");
    }
    private static Map<String, Double> originalSolidSources(Mesh mesh) {
        var sources = new TreeMap<String, Double>(); mesh.ports().forEach(p -> sources.put(p.id(), p.sourceSolidCubicMetres())); return sources;
    }
    private static double initialSolid(Mesh mesh) { return mesh.nodes().stream().mapToDouble(n -> n.sedimentSolidCubicMetres()).sum() + sum(originalSolidSources(mesh)); }
    private static double solid(List<NodeInventory> nodes, Map<String, Double> sources) {
        return sum(sources) + nodes.stream().mapToDouble(n -> n.sedimentSolidCubicMetres() + n.mobileSolidCubicMetres() + n.iceDebrisSolidCubicMetres()).sum();
    }
    private static double water(List<NodeInventory> nodes, Map<String, Double> sources, double ratio) {
        return sum(sources) * ratio + nodes.stream().mapToDouble(n -> n.liquidWaterCubicMetres() + n.iceCubicMetres() * ratio).sum();
    }
    private static double sum(Map<String, Double> values) { return values.values().stream().mapToDouble(Double::doubleValue).sum(); }
    private static Map<String, Double> freeze(Map<String, Double> values) { return Collections.unmodifiableMap(new TreeMap<>(values)); }
    private static void nonnegative(double... values) {
        for (double v : values) if (!Double.isFinite(v) || v < 0) throw new IllegalArgumentException("Invalid checkpoint inventory");
    }
    private static void requireBalance(double residual, double scale) {
        if (!Double.isFinite(residual) || !Double.isFinite(scale) || Math.abs(residual) > 1e-8 + 1e-6 * Math.max(1, scale))
            throw new IllegalStateException("Executed continuation ledger does not close");
    }
}
