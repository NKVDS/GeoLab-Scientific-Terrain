package com.geolab.worldgen.natural;

import com.geolab.worldgen.performance.PlanningCancellation;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeMap;
import java.util.function.Function;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.BoundaryMode;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Limits;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Mesh;
import com.geolab.worldgen.natural.SparseLandscapeEvolution.Node;

/**
 * Executed, conservative glacier history on supplied disjoint sparse volumes.
 * Sources: https://docs.oggm.org/en/stable/ice-dynamics.html (n=3 Glen/SIA,
 * u_d=2A/5 H tau^3, u_b=f_s tau^3/H, tau=rho g H |grad s|);
 * https://docs.oggm.org/en/stable/mass-balance-monthly.html (temperature-index
 * snowfall/melt, here with constant climate within each explicit epoch); and
 * https://doi.org/10.1038/s41467-020-14583-8 (empirical E=K |u_b|, l=1).
 * The linear erosion rule is a caller-calibrated approximation, NOT a universal
 * law or a mechanistic abrasion/quarrying solver. Deformation never substitutes
 * for basal sliding in erosion. A/f_s are prescribed isothermal/grounded-bed
 * parameters, not an inferred thermal/hydrological solution.
 *
 * Each supplied face uses donor thickness and its own surface gradient; this
 * bounded network discretization is not a full 2-D stress solver. Applicability
 * evidence and small slope/aspect bounds are mandatory. No calving, avalanches,
 * uplift, ice-free erosion, subglacial drainage or sediment entrainment is
 * invented. Existing ground/mobile sediment and runoff are inherited unchanged,
 * except for deposits of genuinely detached rock. Generated debris is assumed
 * mixed in ice, advects conservatively and settles locally in proportion to
 * ablation. That closure requires explicit caller evidence. Actual geometry
 * debits fund every rock increment; no PhysicalState credit is created here.
 * Snow precipitation is water-equivalent and converted by supplied densities;
 * surveyed ice and boundary inventories are ice volumes, never river inflow.
 * A COMPLETE result proves only these operators/ledgers, not horns or aretes,
 * reconstruction accuracy, Minecraft execution or publication permission.
 */
public final class SparseGlacialHistory {
    public static final String VERSION = "sparse-glacial-history-v1";
    public static final double SECONDS_PER_YEAR = SparseLandscapeEvolution.SECONDS_PER_YEAR;
    private SparseGlacialHistory() {}

    /** A is Pa^-3 s^-1; f_s is m^2 Pa^-3 s^-1; K is dimensionless (l=1). */
    public record Parameters(double glenPascalsToMinus3PerSecond,
                             double slidingSquareMetresPascalsToMinus3PerSecond,
                             double bedrockErosionFraction) {
        public Parameters { nonnegative(glenPascalsToMinus3PerSecond,
                slidingSquareMetresPascalsToMinus3PerSecond, bedrockErosionFraction); }
    }
    /** Every seed/removable thickness is bound to InitialConditions.sourceFingerprint. */
    public record Cell(String nodeId, double surveyedIceThicknessMetres,
                       double surveyedErodibleBedrockThicknessMetres,
                       Parameters parameters, String supportEvidence) {
        public Cell {
            text(nodeId); Objects.requireNonNull(parameters);
            nonnegative(surveyedIceThicknessMetres, surveyedErodibleBedrockThicknessMetres);
            supportEvidence = emptyIfNull(supportEvidence);
        }
    }
    public record InitialConditions(String sourceFingerprint, String surveyEvidence, List<Cell> cells) {
        public InitialConditions {
            text(sourceFingerprint); surveyEvidence = emptyIfNull(surveyEvidence);
            cells = sortedUnique(cells, Cell::nodeId);
        }
    }
    /** Caller-supported densities, grounded/isothermal state and debris closure. */
    public record Physics(double iceDensityKilogramsPerCubicMetre,
                          double waterDensityKilogramsPerCubicMetre,
                          double gravityMetresPerSecondSquared,
                          double maximumSurfaceSlope, double maximumThicknessDistanceRatio,
                          String applicabilityEvidence, String debrisClosureEvidence) {
        public Physics {
            finite(iceDensityKilogramsPerCubicMetre, waterDensityKilogramsPerCubicMetre,
                    gravityMetresPerSecondSquared, maximumSurfaceSlope, maximumThicknessDistanceRatio);
            if (iceDensityKilogramsPerCubicMetre <= 0 || waterDensityKilogramsPerCubicMetre <= 0
                    || gravityMetresPerSecondSquared <= 0 || maximumSurfaceSlope <= 0
                    || maximumSurfaceSlope > .3 || maximumThicknessDistanceRatio <= 0
                    || maximumThicknessDistanceRatio > .1)
                throw new IllegalArgumentException("Unsupported shallow-ice parameter bounds");
            finite(waterDensityKilogramsPerCubicMetre / iceDensityKilogramsPerCubicMetre,
                    iceDensityKilogramsPerCubicMetre / waterDensityKilogramsPerCubicMetre);
            applicabilityEvidence = emptyIfNull(applicabilityEvidence);
            debrisClosureEvidence = emptyIfNull(debrisClosureEvidence);
        }
        double waterToIce() { return waterDensityKilogramsPerCubicMetre / iceDensityKilogramsPerCubicMetre; }
    }
    /** Temperature in Celsius, lapse in K/m, precipitation multiplier dimensionless. */
    public record Climate(double referenceTemperatureCelsius, double referenceElevationMetres,
                          double lapseKelvinPerMetre, double precipitationMultiplier,
                          double allSnowTemperatureCelsius, double allRainTemperatureCelsius,
                          double meltThresholdCelsius,
                          double meltWaterEquivalentMetresPerKelvinYear, String supportEvidence) {
        public Climate {
            finite(referenceTemperatureCelsius, referenceElevationMetres, lapseKelvinPerMetre,
                    allSnowTemperatureCelsius, allRainTemperatureCelsius, meltThresholdCelsius);
            nonnegative(precipitationMultiplier, meltWaterEquivalentMetresPerKelvinYear);
            if (allSnowTemperatureCelsius >= allRainTemperatureCelsius)
                throw new IllegalArgumentException("Snow/rain transition needs distinct temperatures");
            finite(allRainTemperatureCelsius - allSnowTemperatureCelsius);
            supportEvidence = emptyIfNull(supportEvidence);
        }
        double temperature(double surface) {
            return referenceTemperatureCelsius + lapseKelvinPerMetre * (surface - referenceElevationMetres);
        }
    }
    public record Epoch(String id, double durationYears, Climate climate) {
        public Epoch {
            text(id); finite(durationYears); Objects.requireNonNull(climate);
            if (durationYears <= 0) throw new IllegalArgumentException("Empty glacier epoch");
        }
    }
    public enum IceBoundaryMode {
        SUPPORTED, ICE_FREE_MARGIN, NO_FLUX, UNKNOWN, ICE_FREE_LAND_MARGIN;

        public boolean isIceFreeMargin() {
            return this == ICE_FREE_MARGIN || this == ICE_FREE_LAND_MARGIN;
        }
    }
    /**
     * A separate ice-specific condition on an inherited canonical mesh port.
     * NO_FLUX requires real ice-divide/boundary evidence, not a sample rectangle.
     * ICE_FREE_MARGIN fixes zero ice at the outside bare-bed datum and permits
     * accounted downhill export; it is not a divide. SUPPORTED carries the
     * caller's frozen external ice datum and may expose only finite ice stock.
     * ICE_FREE_LAND_MARGIN additionally treats exterior bare rock at or above
     * the current inside ice surface as a blocking land obstacle. It retains
     * the same shallow-ice checks on thickness and exposed downhill faces.
     * This face rule follows the high-bed margin principle described in
     * https://www.pism.io/doxygen/classpism_1_1stressbalance_1_1SIAFD_a3e0e04a6002fa5b15fa167f0f006486c.html
     * but is not PISM's full staggered-grid Haseloff discretization or a wall stress solution.
     * Export authorizes ice and its actual advected debris.
     */
    public record IceBoundary(String portId, IceBoundaryMode mode, String supportEvidence,
                              double exteriorIceSurfaceYMetres, double faceWidthMetres,
                              double sourceIceCubicMetres, double deliveryIceCubicMetresPerYear,
                              boolean allowIceAndDebrisExport) {
        public IceBoundary {
            text(portId); Objects.requireNonNull(mode); supportEvidence = emptyIfNull(supportEvidence);
            finite(exteriorIceSurfaceYMetres); nonnegative(faceWidthMetres,
                    sourceIceCubicMetres, deliveryIceCubicMetresPerYear);
            if (mode != IceBoundaryMode.UNKNOWN && faceWidthMetres <= 0)
                throw new IllegalArgumentException("Every resolved ice face needs measured width");
            if (mode != IceBoundaryMode.SUPPORTED && (sourceIceCubicMetres != 0
                    || deliveryIceCubicMetresPerYear != 0
                    || (allowIceAndDebrisExport && !mode.isIceFreeMargin())))
                throw new IllegalArgumentException("Unresolved/no-flux ice boundary cannot supply/export");
            if (mode.isIceFreeMargin() && !allowIceAndDebrisExport)
                throw new IllegalArgumentException("An ice-free margin must allow downhill ice/debris export");
            if ((sourceIceCubicMetres == 0) != (deliveryIceCubicMetresPerYear == 0))
                throw new IllegalArgumentException("Ice source requires inventory and delivery rate");
        }
        public static IceBoundary noFlux(String portId, double faceWidthMetres, String iceDivideEvidence) {
            return new IceBoundary(portId, IceBoundaryMode.NO_FLUX, iceDivideEvidence, 0, faceWidthMetres, 0, 0, false);
        }
        /** A conditional zero-ice exterior datum with downhill export and no ice import. */
        public static IceBoundary iceFreeMargin(String portId, double exteriorIceSurfaceYMetres,
                                                double faceWidthMetres, String marginEvidence) {
            return new IceBoundary(portId, IceBoundaryMode.ICE_FREE_MARGIN, marginEvidence,
                    exteriorIceSurfaceYMetres, faceWidthMetres, 0, 0, true);
        }
        /** Zero exterior ice with a current-surface-aware blocking land obstacle. */
        public static IceBoundary iceFreeLandMargin(String portId, double exteriorBareBedYMetres,
                                                    double faceWidthMetres, String marginEvidence) {
            return new IceBoundary(portId, IceBoundaryMode.ICE_FREE_LAND_MARGIN, marginEvidence,
                    exteriorBareBedYMetres, faceWidthMetres, 0, 0, true);
        }
    }
    public record Plan(InitialConditions initialConditions, Physics physics, List<IceBoundary> boundaries,
                       List<Epoch> epochs, Limits limits) {
        public Plan {
            Objects.requireNonNull(initialConditions); Objects.requireNonNull(physics); Objects.requireNonNull(limits);
            boundaries = sortedUnique(boundaries, IceBoundary::portId); epochs = List.copyOf(epochs);
            if (epochs.isEmpty() || epochs.size() > 4096
                    || epochs.stream().map(Epoch::id).distinct().count() != epochs.size())
                throw new IllegalArgumentException("Missing/duplicate bounded glacier epochs");
            double duration = 0;
            for (Epoch epoch : epochs) { duration += epoch.durationYears(); finite(duration); }
        }
        public String fingerprint() { return NaturalDigests.digest(VERSION, initialConditions.toString(),
                physics.toString(), boundaries.toString(), epochs.toString(), limits.toString()); }
    }
    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason {
        NONE, PHYSICAL_SUPPORT_UNKNOWN, WORK_EXHAUSTED, STEP_EXHAUSTED,
        TIME_STEP_UNRESOLVED, SHALLOW_ICE_SUPPORT_EXCEEDED, ENVELOPE_EXCEEDED, NONFINITE_OR_UNBALANCED
    }
    public enum TransferKind { ACCUMULATION, ABLATION, ICE_IMPORT, ICE_FLOW, ICE_EXPORT,
        BEDROCK_DETACHMENT, DEBRIS_FLOW, DEBRIS_DEPOSITION, DEBRIS_EXPORT }
    /** Ice and solid fields have separate units/ledgers; exactly one is nonzero. */
    public record Transfer(String epochId, int step, TransferKind kind, String fromId, String toId,
                           double iceCubicMetres, double solidCubicMetres) {}
    public record NodeState(String id, double xMetres, double zMetres, double areaSquareMetres,
                            double bedrockYMetres, double sedimentBulkThicknessMetres, double porosity,
                            double iceThicknessMetres, double debrisSolidCubicMetres,
                            double inheritedMobileSolidCubicMetres, double inheritedRunoffCubicMetres,
                            double remainingErodibleRockCubicMetres) {
        public double groundYMetres() { return bedrockYMetres + sedimentBulkThicknessMetres; }
        public double iceSurfaceYMetres() { return groundYMetres() + iceThicknessMetres; }
        public double iceCubicMetres() { return iceThicknessMetres * areaSquareMetres; }
        public double sedimentSolidCubicMetres() {
            return sedimentBulkThicknessMetres * areaSquareMetres * (1 - porosity);
        }
    }
    public record IceBalance(double initialIceCubicMetres, double accumulatedIceCubicMetres,
                             double suppliedIceCubicMetres, double remainingSourceIceCubicMetres,
                             double ablatedIceCubicMetres, double exportedIceCubicMetres,
                             double finalIceCubicMetres, double residualIceCubicMetres) {}
    public record WaterEquivalentBalance(double precipitationCubicMetres, double snowfallCubicMetres,
                                         double liquidPrecipitationCubicMetres, double meltwaterCubicMetres,
                                         double precipitationResidualCubicMetres,
                                         double iceDensityKilogramsPerCubicMetre,
                                         double waterDensityKilogramsPerCubicMetre) {}
    public record LiquidWaterBalance(double initialCubicMetres, double liquidPrecipitationCubicMetres,
                                     double meltwaterCubicMetres, double finalStoredCubicMetres, double residualCubicMetres) {}
    public record SolidBalance(double initialSedimentAndMobileCubicMetres, double detachedRockCubicMetres,
                               double remainingErodibleRockCubicMetres, double depositedCubicMetres,
                               double exportedCubicMetres, double finalSedimentAndMobileCubicMetres,
                               double debrisStorageCubicMetres, double residualCubicMetres) {}
    public record EpochHistory(String epochId, String beforeFingerprint, String afterFingerprint,
                               List<NodeState> before, List<NodeState> after,
                               Map<String, Double> sourcesBefore, Map<String, Double> sourcesAfter,
                               double executedYears, int acceptedSteps, long cumulativeWork, boolean complete) {
        public EpochHistory {
            before = List.copyOf(before); after = List.copyOf(after);
            sourcesBefore = immutableMap(sourcesBefore); sourcesAfter = immutableMap(sourcesAfter);
        }
    }
    public static final class Result {
        private final Mesh mesh;
        private final Plan plan;
        private final SparseProcessChronology.Checkpoint previousCheckpoint;
        private final String planFingerprint, sourceFingerprint, fingerprint, detail;
        private final Status status;
        private final UnknownReason reason;
        private final List<NodeState> initialNodes, nodes;
        private final Map<String, NodeState> byId;
        private final Map<String, Double> remainingIceSources;
        private final List<Transfer> transfers;
        private final List<EpochHistory> history;
        private final IceBalance iceBalance;
        private final SolidBalance solidBalance;
        private final WaterEquivalentBalance waterBalance;
        private final LiquidWaterBalance liquidWaterBalance;
        private final Map<String, Double> liquidWaterByNode;
        private final Map<String, Double> sedimentSolidByNode, iceByNode;
        private final long workConsumed;
        private final int acceptedSteps;
        private final double inheritedUnspentLandscapeSourceSolidCubicMetres;
        private Result(Mesh mesh, Plan plan, State initial, State state, String source,
                       double unspentLandscapeSource, List<Transfer> transfers, List<EpochHistory> history,
                       Work work, int steps, UnknownReason reason, String detail) {
            this.mesh = mesh; this.plan = plan; previousCheckpoint = state.previousCheckpoint;
            planFingerprint = plan.fingerprint(); sourceFingerprint = source;
            status = reason == UnknownReason.NONE ? Status.COMPLETE : Status.UNKNOWN;
            this.reason = reason; this.detail = detail;
            initialNodes = snapshot(mesh, initial); nodes = snapshot(mesh, state);
            var index = new TreeMap<String, NodeState>(); nodes.forEach(n -> index.put(n.id(), n));
            byId = Collections.unmodifiableMap(index); remainingIceSources = sources(plan, state);
            this.transfers = List.copyOf(transfers); this.history = List.copyOf(history);
            iceBalance = SparseGlacialHistory.iceBalance(initial, state);
            solidBalance = SparseGlacialHistory.solidBalance(initial, state);
            waterBalance = waterBalance(plan, state); workConsumed = work.used; acceptedSteps = steps;
            liquidWaterBalance = SparseGlacialHistory.liquidWaterBalance(plan, initial, state);
            var storedWater = new TreeMap<String, Double>();
            for (int i = 0; i < mesh.nodes().size(); i++) storedWater.put(mesh.nodes().get(i).id(), state.storedWater[i]);
            liquidWaterByNode = Collections.unmodifiableMap(storedWater);
            var sediment = new TreeMap<String, Double>(); var ice = new TreeMap<String, Double>();
            for (int i = 0; i < mesh.nodes().size(); i++) {
                sediment.put(mesh.nodes().get(i).id(), state.sediment[i]); ice.put(mesh.nodes().get(i).id(), state.ice[i]);
            }
            sedimentSolidByNode = Collections.unmodifiableMap(sediment); iceByNode = Collections.unmodifiableMap(ice);
            inheritedUnspentLandscapeSourceSolidCubicMetres = unspentLandscapeSource;
            String independentFingerprint = NaturalDigests.digest(VERSION, mesh.fingerprint(), planFingerprint, sourceFingerprint,
                    status.name(), reason.name(), initialNodes.toString(), nodes.toString(), remainingIceSources.toString(),
                    this.transfers.toString(), this.history.toString(), iceBalance.toString(), solidBalance.toString(),
                    waterBalance.toString(), Double.toHexString(unspentLandscapeSource), Long.toString(work.used), Integer.toString(steps));
            fingerprint = previousCheckpoint == null ? independentFingerprint : NaturalDigests.digest("sparse-glacial-continuation-v1",
                    independentFingerprint, liquidWaterByNode.toString(), sedimentSolidByNode.toString(), iceByNode.toString(), liquidWaterBalance.toString());
        }
        public SparseLandscapeEvolution.Context context() { return mesh.context(); }
        public String meshFingerprint() { return mesh.fingerprint(); }
        public String planFingerprint() { return planFingerprint; }
        public String sourceFingerprint() { return sourceFingerprint; }
        public String fingerprint() { return fingerprint; }
        public Status status() { return status; }
        public UnknownReason unknownReason() { return reason; }
        public String detail() { return detail; }
        public List<NodeState> initialNodes() { return initialNodes; }
        public List<NodeState> nodes() { return nodes; }
        public NodeState node(String id) { return Objects.requireNonNull(byId.get(id), "Unknown glacier node"); }
        public Map<String, Double> remainingIceSources() { return remainingIceSources; }
        public List<Transfer> transfers() { return transfers; }
        public List<EpochHistory> history() { return history; }
        public IceBalance iceBalance() { return iceBalance; }
        public SolidBalance solidBalance() { return solidBalance; }
        public WaterEquivalentBalance waterEquivalentBalance() { return waterBalance; }
        public LiquidWaterBalance liquidWaterBalance() { return liquidWaterBalance; }
        public Map<String, Double> liquidWaterCubicMetresByNode() { return liquidWaterByNode; }
        public double liquidWaterCubicMetres(String id) { return Objects.requireNonNull(liquidWaterByNode.get(id), "Unknown liquid-water node"); }
        public double sedimentSolidCubicMetres(String id) { return Objects.requireNonNull(sedimentSolidByNode.get(id), "Unknown solid node"); }
        public double iceCubicMetres(String id) { return Objects.requireNonNull(iceByNode.get(id), "Unknown ice node"); }
        public SparseProcessChronology.Checkpoint checkpoint() { return SparseProcessChronology.afterGlacier(mesh, plan, this); }
        SparseProcessChronology.Checkpoint previousCheckpoint() { return previousCheckpoint; }
        public long workConsumed() { return workConsumed; }
        public int acceptedSteps() { return acceptedSteps; }
        public double inheritedUnspentLandscapeSourceSolidCubicMetres() { return inheritedUnspentLandscapeSourceSolidCubicMetres; }
        public void requireComplete() {
            if (status != Status.COMPLETE) throw new IllegalArgumentException("Unresolved glacier history: " + reason);
        }
        public void requireContext(SparseLandscapeEvolution.Context expected) {
            if (!context().equals(expected)) throw new IllegalArgumentException("Glacier history context mismatch");
        }
    }

    public static Result evolve(Mesh mesh, Plan plan) {
        PlanningCancellation.checkpoint();
        return execute(mesh, null, null, plan, mesh.fingerprint(), 0);
    }
    /** An established glacier survey is inherited, never reseeded on restart. */
    public static Result evolve(Mesh mesh, SparseProcessChronology.Checkpoint previous, Plan plan) {
        PlanningCancellation.checkpoint();
        Objects.requireNonNull(previous); Objects.requireNonNull(plan);
        previous.requireMesh(mesh, plan.initialConditions().sourceFingerprint());
        if (previous.glacialInventoryEstablished()) {
            if (previous.iceToWaterRatio() != 1 / plan.physics().waterToIce())
                throw new IllegalArgumentException("Continuation cannot reinterpret established ice mass using new densities");
            for (Cell cell : plan.initialConditions().cells()) {
                var n = previous.node(cell.nodeId());
                if (cell.surveyedIceThicknessMetres() != n.iceThicknessMetres()
                        || cell.surveyedErodibleBedrockThicknessMetres() != n.remainingErodibleThicknessMetres())
                    throw new IllegalArgumentException("Restart attempted to reset established ice/erodible-rock survey");
            }
            var originals = new TreeMap<String, Double>();
            for (IceBoundary b : plan.boundaries()) originals.put(b.portId(), b.sourceIceCubicMetres());
            if (!originals.equals(previous.originalIceSources())) throw new IllegalArgumentException("Restart attempted to reset/change established finite ice sources");
        }
        return execute(mesh, null, previous, plan, previous.fingerprint(),
                previous.remainingSolidSources().values().stream().mapToDouble(Double::doubleValue).sum());
    }
    /** Prior landscape plan, exact mesh and completed consecutive history are checked, not trusted labels. */
    public static Result evolve(Mesh mesh, SparseLandscapeEvolution.Result prior,
                                SparseLandscapeEvolution.Plan priorPlan, Plan plan) {
        PlanningCancellation.checkpoint();
        Objects.requireNonNull(prior); Objects.requireNonNull(priorPlan); prior.requireComplete();
        if (prior.previousCheckpoint() != null)
            throw new IllegalArgumentException("An existing chronology must continue from its exact checkpoint, not a new survey");
        prior.requireContext(mesh.context());
        if (!prior.meshFingerprint().equals(mesh.fingerprint()) || !prior.planFingerprint().equals(priorPlan.fingerprint())
                || prior.history().size() != priorPlan.epochs().size())
            throw new IllegalArgumentException("Prior landscape source/plan/history mismatch");
        var previous = prior.initialNodes(); int steps = 0; long work = 0;
        for (int i = 0; i < prior.history().size(); i++) {
            var h = prior.history().get(i); var epoch = priorPlan.epochs().get(i);
            if (!h.complete() || !h.epochId().equals(epoch.id()) || h.executedYears() != epoch.durationYears()
                    || !h.before().equals(previous) || h.acceptedSteps() <= 0 || h.cumulativeWork() < work
                    || (i > 0 && !prior.history().get(i - 1).afterFingerprint().equals(h.beforeFingerprint())))
                throw new IllegalArgumentException("Prior landscape history is not an executed consecutive chain");
            previous = h.after(); steps += h.acceptedSteps(); work = h.cumulativeWork();
        }
        if (!previous.equals(prior.nodes()) || steps != prior.acceptedSteps() || work != prior.workConsumed()
                || !balanced(prior.solidBalance().residualCubicMetres(),
                    prior.solidBalance().initialSedimentCubicMetres() + prior.solidBalance().detachedBedrockCubicMetres()
                        + prior.solidBalance().suppliedSourceCubicMetres(), priorPlan.limits().relativeBalanceTolerance())
                || !balanced(prior.waterBalance().residualCubicMetres(),
                    prior.waterBalance().rainfallCubicMetres() + prior.waterBalance().boundaryInflowCubicMetres(),
                    priorPlan.limits().relativeBalanceTolerance()))
            throw new IllegalArgumentException("Prior landscape geometry/accounting mismatch");
        return execute(mesh, prior.nodes(), prior.checkpoint(), plan, prior.fingerprint(), prior.solidBalance().remainingSourceCubicMetres());
    }

    private static Result execute(Mesh mesh, List<SparseLandscapeEvolution.NodeState> prior,
                                  SparseProcessChronology.Checkpoint previous, Plan plan,
                                  String sourceFingerprint, double unspentSource) {
        PlanningCancellation.checkpoint();
        Objects.requireNonNull(mesh); Objects.requireNonNull(plan);
        if (!plan.initialConditions().sourceFingerprint().equals(sourceFingerprint))
            throw new IllegalArgumentException("Ice survey is not bound to this exact source version");
        validateIdentities(mesh, plan);
        State initial = new State(mesh, prior, previous, plan), state = new State(initial);
        Work work = new Work(plan.limits().maximumWork()); int steps = 0;
        var transfers = new ArrayList<Transfer>(); var histories = new ArrayList<EpochHistory>();
        if (!closed(mesh, plan)) return new Result(mesh, plan, initial, state, sourceFingerprint, unspentSource,
                transfers, histories, work, steps, UnknownReason.PHYSICAL_SUPPORT_UNKNOWN,
                "Missing inherited support or separate surveyed ice/climate/boundary evidence");
        if (mesh.nodes().size() > plan.limits().maximumNodes()
                || (long) mesh.edges().size() + mesh.ports().size() > plan.limits().maximumEdges())
            return new Result(mesh, plan, initial, state, sourceFingerprint, unspentSource, transfers, histories,
                    work, steps, UnknownReason.WORK_EXHAUSTED, "Sparse support exceeds declared node/face limit");
        Topology topology = new Topology(mesh, plan);
        for (Epoch epoch : plan.epochs()) {
            PlanningCancellation.checkpoint();
            var before = snapshot(mesh, state); var sourcesBefore = sources(plan, state);
            int startSteps = steps; double time = 0;
            try {
                if (histories.isEmpty()) {
                    validateState(mesh, plan, initial, state, work);
                    flow(mesh, plan, topology, state, work);
                }
                while (time < epoch.durationYears()) {
                    if (steps == plan.limits().maximumSteps()) throw new Halt(UnknownReason.STEP_EXHAUSTED, "Global glacier step budget exhausted");
                    double remaining = epoch.durationYears() - time;
                    double dt = Math.min(remaining, plan.limits().maximumStepYears());
                    State accepted = null; List<Transfer> acceptedTransfers = null;
                    for (int trial = 0; trial < 32; trial++) {
                        PlanningCancellation.checkpoint();
                        if (!(dt > 0) || time + dt == time || (dt < remaining && time + dt >= epoch.durationYears())
                                || (dt < plan.limits().minimumStepYears() && dt < remaining))
                            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "No supported representable glacier timestep");
                        State next = new State(state); var additions = new ArrayList<Transfer>();
                        climate(mesh, plan, epoch, next, dt, steps, additions, work);
                        supply(mesh, plan, topology, next, dt, epoch.id(), steps, additions, work);
                        Flow flow = flow(mesh, plan, topology, next, work);
                        double stable = stableStep(mesh, plan, next, flow, work);
                        if (dt > stable) { dt = stable; continue; }
                        erode(mesh, plan, next, flow, dt, epoch.id(), steps, additions, work);
                        transport(mesh, plan, next, flow, dt, epoch.id(), steps, additions, work);
                        validateState(mesh, plan, initial, next, work);
                        flow(mesh, plan, topology, next, work);
                        accepted = next; acceptedTransfers = additions; break;
                    }
                    if (accepted == null) throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Glacier trial iteration did not converge");
                    state = accepted; transfers.addAll(acceptedTransfers); steps++;
                    time = dt == remaining ? epoch.durationYears() : time + dt;
                }
                histories.add(history(mesh, plan, epoch, before, sourcesBefore, state, time, steps - startSteps, work.used, true));
            } catch (Halt halt) {
                histories.add(history(mesh, plan, epoch, before, sourcesBefore, state, time, steps - startSteps, work.used, false));
                return new Result(mesh, plan, initial, state, sourceFingerprint, unspentSource, transfers, histories,
                        work, steps, halt.reason, halt.getMessage());
            }
        }
        PlanningCancellation.checkpoint();
        return new Result(mesh, plan, initial, state, sourceFingerprint, unspentSource, transfers, histories, work,
                steps, UnknownReason.NONE, "Executed supported shallow glacier operators only; no landform/publication claim");
    }

    private static void validateIdentities(Mesh mesh, Plan plan) {
        if (!mesh.nodes().stream().map(Node::id).toList()
                .equals(plan.initialConditions().cells().stream().map(Cell::nodeId).toList()))
            throw new IllegalArgumentException("Ice survey needs exactly the inherited node identities");
        var ports = new HashMap<String, SparseLandscapeEvolution.BoundaryPort>();
        mesh.ports().forEach(p -> ports.put(p.id(), p));
        for (IceBoundary b : plan.boundaries()) {
            var port = ports.get(b.portId());
            if (port == null) throw new IllegalArgumentException("Ice boundary is not an inherited canonical port");
            if (b.mode().isIceFreeMargin()
                    && Double.doubleToLongBits(b.exteriorIceSurfaceYMetres())
                        != Double.doubleToLongBits(port.externalSurfaceYMetres()))
                throw new IllegalArgumentException("Ice-free margin datum must equal its inherited outside bare-bed elevation");
        }
    }
    private static boolean closed(Mesh mesh, Plan plan) {
        if (!mesh.completeExteriorSupport() || mesh.ports().stream().anyMatch(p -> p.mode() == BoundaryMode.UNKNOWN)
                || plan.initialConditions().surveyEvidence().isBlank() || plan.physics().applicabilityEvidence().isBlank()
                || plan.physics().debrisClosureEvidence().isBlank()
                || plan.initialConditions().cells().stream().anyMatch(c -> c.supportEvidence().isBlank())
                || plan.epochs().stream().anyMatch(e -> e.climate().supportEvidence().isBlank())
                || plan.boundaries().size() != mesh.ports().size()
                || plan.boundaries().stream().anyMatch(b -> b.mode() == IceBoundaryMode.UNKNOWN || b.supportEvidence().isBlank())) return false;
        var supplied = new HashSet<String>(); mesh.ports().forEach(p -> supplied.add(p.inside().nodeId()));
        return supplied.containsAll(mesh.boundaryNodeIds());
    }
    private static final class Topology {
        final int[] a, b, localPort;
        Topology(Mesh mesh, Plan plan) {
            var nodes = new HashMap<String, Integer>(); var ports = new HashMap<String, Integer>();
            for (int i = 0; i < mesh.nodes().size(); i++) nodes.put(mesh.nodes().get(i).id(), i);
            for (int i = 0; i < mesh.ports().size(); i++) ports.put(mesh.ports().get(i).id(), i);
            a = new int[mesh.edges().size()]; b = new int[a.length]; localPort = new int[plan.boundaries().size()];
            for (int i = 0; i < a.length; i++) { a[i] = nodes.get(mesh.edges().get(i).a()); b[i] = nodes.get(mesh.edges().get(i).b()); }
            for (int i = 0; i < localPort.length; i++) localPort[i] = nodes.get(mesh.ports().get(ports.get(plan.boundaries().get(i).portId())).inside().nodeId());
        }
    }
    private static final class State {
        final double[] rock, sediment, parkedMobile, parkedWater, storedWater, ice, debris, rockSource, iceSource;
        final SparseProcessChronology.Checkpoint previousCheckpoint;
        double accumulated, supplied, ablated, iceExported, detached, deposited, solidExported;
        double precipitationWater, snowWater, liquidWater;
        State(Mesh mesh, List<SparseLandscapeEvolution.NodeState> prior, SparseProcessChronology.Checkpoint previous, Plan plan) {
            previousCheckpoint = previous;
            int n = mesh.nodes().size(); rock = new double[n]; sediment = new double[n]; parkedMobile = new double[n];
            parkedWater = new double[n]; storedWater = new double[n]; ice = new double[n]; debris = new double[n]; rockSource = new double[n];
            iceSource = new double[plan.boundaries().size()];
            for (int i = 0; i < n; i++) {
                Node node = mesh.nodes().get(i); Cell cell = plan.initialConditions().cells().get(i);
                rock[i] = prior == null ? node.bedrockYMetres() : prior.get(i).bedrockYMetres();
                sediment[i] = prior == null ? node.sedimentSolidCubicMetres() : prior.get(i).sedimentSolidCubicMetres();
                parkedMobile[i] = prior == null ? 0 : prior.get(i).mobileSolidCubicMetres();
                parkedWater[i] = prior == null ? 0 : prior.get(i).retainedRunoffCubicMetres();
                ice[i] = initialVolume(cell.surveyedIceThicknessMetres(), node.areaSquareMetres());
                rockSource[i] = initialVolume(cell.surveyedErodibleBedrockThicknessMetres(), node.areaSquareMetres());
                if (previous != null) {
                    var q = previous.node(node.id()); rock[i] = q.bedrockYMetres(); sediment[i] = q.sedimentSolidCubicMetres();
                    parkedMobile[i] = q.mobileSolidCubicMetres(); parkedWater[i] = q.liquidWaterCubicMetres();
                    debris[i] = q.iceDebrisSolidCubicMetres();
                    if (previous.glacialInventoryEstablished()) { ice[i] = q.iceCubicMetres(); rockSource[i] = q.remainingErodibleRockCubicMetres(); }
                }
                storedWater[i] = parkedWater[i];
                finite(rock[i], sediment[i], parkedMobile[i], parkedWater[i], ice[i], rockSource[i]);
            }
            for (int i = 0; i < iceSource.length; i++) iceSource[i] = previous != null && previous.glacialInventoryEstablished()
                    ? previous.remainingIceSources().get(plan.boundaries().get(i).portId()) : plan.boundaries().get(i).sourceIceCubicMetres();
            finite(sum(ice), sum(rockSource), sum(iceSource), sum(sediment), sum(parkedMobile));
        }
        State(State s) {
            previousCheckpoint = s.previousCheckpoint;
            rock = s.rock.clone(); sediment = s.sediment.clone(); parkedMobile = s.parkedMobile.clone();
            parkedWater = s.parkedWater.clone(); storedWater = s.storedWater.clone(); ice = s.ice.clone(); debris = s.debris.clone();
            rockSource = s.rockSource.clone(); iceSource = s.iceSource.clone();
            accumulated = s.accumulated; supplied = s.supplied; ablated = s.ablated; iceExported = s.iceExported;
            detached = s.detached; deposited = s.deposited; solidExported = s.solidExported;
            precipitationWater = s.precipitationWater; snowWater = s.snowWater; liquidWater = s.liquidWater;
        }
        double thickness(Mesh mesh, int i) { return ice[i] / mesh.nodes().get(i).areaSquareMetres(); }
        double ground(Mesh mesh, int i) { return rock[i] + sediment[i] / solidArea(mesh.nodes().get(i)); }
        double surface(Mesh mesh, int i) { return ground(mesh, i) + thickness(mesh, i); }
    }
    private record Face(int from, int to, String destinationId, double iceRateCubicMetresPerYear) {}
    private record Flow(List<Face> faces, double[] outgoing, double[] slidingMetresPerYear) {}
    private static final class Work {
        final long maximum; long used;
        Work(long maximum) { this.maximum = maximum; }
        void tick() {
            if ((used & 1023) == 0) PlanningCancellation.checkpoint();
            if (used == maximum) throw new Halt(UnknownReason.WORK_EXHAUSTED, "Global glacier node/face visit budget exhausted");
            used++;
        }
    }
    private static final class Halt extends RuntimeException {
        final UnknownReason reason;
        Halt(UnknownReason reason, String detail) { super(detail); this.reason = reason; }
    }

    private static void climate(Mesh mesh, Plan plan, Epoch epoch, State s, double dt, int step,
                                List<Transfer> transfers, Work work) {
        Climate c = epoch.climate(); double ratio = plan.physics().waterToIce();
        for (int i = 0; i < mesh.nodes().size(); i++) {
            work.tick(); Node n = mesh.nodes().get(i); double temperature = c.temperature(s.surface(mesh, i));
            double snowFraction = temperature <= c.allSnowTemperatureCelsius() ? 1
                    : temperature >= c.allRainTemperatureCelsius() ? 0
                    : (c.allRainTemperatureCelsius() - temperature)
                        / (c.allRainTemperatureCelsius() - c.allSnowTemperatureCelsius());
            double precipitation = product(n.rainfallMetresPerYear(), c.precipitationMultiplier(), dt, n.areaSquareMetres());
            double snow = product(precipitation, snowFraction), accumulation = product(snow, ratio);
            computed(temperature, precipitation, accumulation);
            s.ice[i] = add(s.ice[i], accumulation);
            s.precipitationWater = add(s.precipitationWater, precipitation); s.snowWater = add(s.snowWater, snow);
            s.liquidWater = add(s.liquidWater, precipitation - snow); s.accumulated = add(s.accumulated, accumulation);
            s.storedWater[i] = add(s.storedWater[i], precipitation - snow);
            transfer(transfers, epoch.id(), step, TransferKind.ACCUMULATION, "climate", n.id(), accumulation, 0);
            double oldIce = s.ice[i];
            double requestedMelt = product(c.meltWaterEquivalentMetresPerKelvinYear(),
                    Math.max(0, temperature - c.meltThresholdCelsius()), dt, n.areaSquareMetres(), ratio);
            double melt = Math.min(oldIce, requestedMelt);
            if (melt > 0) {
                s.ice[i] = subtract(oldIce, melt); s.ablated = add(s.ablated, melt);
                s.storedWater[i] = add(s.storedWater[i], quotient(melt, ratio));
                transfer(transfers, epoch.id(), step, TransferKind.ABLATION, n.id(), "meltwater", melt, 0);
                double deposit = s.ice[i] == 0 ? s.debris[i] : product(s.debris[i], quotient(melt, oldIce));
                s.debris[i] = subtract(s.debris[i], deposit); s.sediment[i] = add(s.sediment[i], deposit);
                s.deposited = add(s.deposited, deposit);
                transfer(transfers, epoch.id(), step, TransferKind.DEBRIS_DEPOSITION, n.id(), n.id(), 0, deposit);
            }
        }
    }
    private static void supply(Mesh mesh, Plan plan, Topology t, State s, double dt, String epoch, int step,
                               List<Transfer> transfers, Work work) {
        for (int k = 0; k < plan.boundaries().size(); k++) {
            work.tick(); IceBoundary b = plan.boundaries().get(k);
            double requested = product(b.deliveryIceCubicMetresPerYear(), dt);
            double volume = Math.min(s.iceSource[k], requested);
            s.iceSource[k] = subtract(s.iceSource[k], volume); s.ice[t.localPort[k]] = add(s.ice[t.localPort[k]], volume);
            s.supplied = add(s.supplied, volume);
            transfer(transfers, epoch, step, TransferKind.ICE_IMPORT, b.portId(), mesh.nodes().get(t.localPort[k]).id(), volume, 0);
        }
    }
    private static Flow flow(Mesh mesh, Plan plan, Topology t, State s, Work work) {
        var faces = new ArrayList<Face>(); double[] outgoing = new double[s.ice.length], sliding = new double[s.ice.length];
        for (int k = 0; k < t.a.length; k++) {
            work.tick(); var e = mesh.edges().get(k); int a = t.a[k], b = t.b[k];
            double delta = s.surface(mesh, a) - s.surface(mesh, b);
            if (s.ice[a] > 0 || s.ice[b] > 0) applicability(plan, Math.abs(delta) / e.distanceMetres(),
                    Math.max(s.thickness(mesh, a), s.thickness(mesh, b)) / e.distanceMetres());
            if (delta != 0) {
                int from = delta > 0 ? a : b, to = delta > 0 ? b : a;
                face(mesh, plan, s, faces, outgoing, sliding, from, to, mesh.nodes().get(to).id(),
                        Math.abs(delta) / e.distanceMetres(), e.faceWidthMetres());
            }
        }
        var inherited = new HashMap<String, SparseLandscapeEvolution.BoundaryPort>();
        mesh.ports().forEach(p -> inherited.put(p.id(), p));
        for (int k = 0; k < plan.boundaries().size(); k++) {
            work.tick(); IceBoundary b = plan.boundaries().get(k); int from = t.localPort[k];
            var p = inherited.get(b.portId());
            double distance = Math.hypot(p.inside().xMetres() - p.outside().xMetres(), p.inside().zMetres() - p.outside().zMetres());
            if (s.ice[from] > 0) applicability(plan, 0, s.thickness(mesh, from) / distance);
            if ((b.mode() != IceBoundaryMode.SUPPORTED && !b.mode().isIceFreeMargin())
                    || !b.allowIceAndDebrisExport()) continue;
            double slope = (s.surface(mesh, from) - b.exteriorIceSurfaceYMetres()) / distance;
            // Re-evaluate after climate/erosion: rising ice can overtop the frozen bare-bed datum.
            if (b.mode() == IceBoundaryMode.ICE_FREE_LAND_MARGIN && slope <= 0) continue;
            if (s.ice[from] > 0) applicability(plan, Math.abs(slope), s.thickness(mesh, from) / distance);
            if (slope > 0) face(mesh, plan, s, faces, outgoing, sliding, from, -1, b.portId(), slope, b.faceWidthMetres());
        }
        return new Flow(List.copyOf(faces), outgoing, sliding);
    }
    private static void face(Mesh mesh, Plan plan, State s, List<Face> faces, double[] outgoing, double[] sliding,
                             int from, int to, String destination, double slope, double width) {
        double h = s.thickness(mesh, from); if (h == 0) return;
        Parameters p = plan.initialConditions().cells().get(from).parameters(); Physics physics = plan.physics();
        double tau = physics.iceDensityKilogramsPerCubicMetre() * physics.gravityMetresPerSecondSquared() * h * slope;
        double tauCubed = tau * tau * tau;
        double ub = p.slidingSquareMetresPascalsToMinus3PerSecond() * tauCubed / h * SECONDS_PER_YEAR;
        double ud = .4 * p.glenPascalsToMinus3PerSecond() * h * tauCubed * SECONDS_PER_YEAR;
        double rate = width * h * (ub + ud); computed(tau, ub, ud, rate);
        if (slope > 0 && ((p.slidingSquareMetresPascalsToMinus3PerSecond() > 0 && ub == 0)
                || (p.glenPascalsToMinus3PerSecond() > 0 && ud == 0) || ((ub > 0 || ud > 0) && rate == 0)))
            throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive ice dynamics are below representable resolution");
        if (rate > 0) { faces.add(new Face(from, to, destination, rate)); outgoing[from] = add(outgoing[from], rate); }
        sliding[from] = Math.max(sliding[from], ub); computed(outgoing[from]);
    }
    private static double stableStep(Mesh mesh, Plan plan, State s, Flow flow, Work work) {
        double dt = plan.limits().maximumStepYears();
        for (int i = 0; i < s.ice.length; i++) {
            work.tick(); double fraction = plan.limits().cflFraction();
            if (flow.outgoing()[i] > 0) dt = Math.min(dt, fraction * s.ice[i] / flow.outgoing()[i]);
            double erosion = erosionRate(plan, s, flow, i);
            if (erosion > 0) dt = Math.min(dt, fraction * s.thickness(mesh, i) / erosion);
        }
        computed(dt); return dt;
    }
    private static double erosionRate(Plan plan, State s, Flow flow, int i) {
        if (s.ice[i] == 0 || s.sediment[i] > 0 || s.rockSource[i] == 0) return 0;
        return product(plan.initialConditions().cells().get(i).parameters().bedrockErosionFraction(), flow.slidingMetresPerYear()[i]);
    }
    private static void erode(Mesh mesh, Plan plan, State s, Flow flow, double dt, String epoch, int step,
                              List<Transfer> transfers, Work work) {
        for (int i = 0; i < s.ice.length; i++) {
            work.tick(); Node n = mesh.nodes().get(i);
            double rate = erosionRate(plan, s, flow, i);
            double demand = product(rate, dt, n.areaSquareMetres());
            double requested = Math.min(s.rockSource[i], demand); if (requested == 0) continue;
            double newRock = subtract(s.rock[i], quotient(requested, n.areaSquareMetres()));
            double actual = product(s.rock[i] - newRock, n.areaSquareMetres());
            if (actual > s.rockSource[i]) throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Representable bedrock debit exceeds surveyed inventory");
            s.rock[i] = newRock; s.rockSource[i] = subtract(s.rockSource[i], actual);
            s.debris[i] = add(s.debris[i], actual); s.detached = add(s.detached, actual);
            transfer(transfers, epoch, step, TransferKind.BEDROCK_DETACHMENT, n.id(), n.id(), 0, actual);
        }
    }
    private static void transport(Mesh mesh, Plan plan, State s, Flow flow, double dt, String epoch, int step,
                                  List<Transfer> transfers, Work work) {
        double[] iceChange = new double[s.ice.length], debrisChange = new double[s.ice.length];
        for (Face face : flow.faces()) {
            work.tick(); int from = face.from(); double ice = product(face.iceRateCubicMetresPerYear(), dt);
            double debris = product(s.debris[from], quotient(ice, s.ice[from]));
            iceChange[from] = subtract(iceChange[from], ice); debrisChange[from] = subtract(debrisChange[from], debris);
            String donor = mesh.nodes().get(from).id();
            if (face.to() >= 0) {
                iceChange[face.to()] = add(iceChange[face.to()], ice); debrisChange[face.to()] = add(debrisChange[face.to()], debris);
                transfer(transfers, epoch, step, TransferKind.ICE_FLOW, donor, face.destinationId(), ice, 0);
                transfer(transfers, epoch, step, TransferKind.DEBRIS_FLOW, donor, face.destinationId(), 0, debris);
            } else {
                s.iceExported = add(s.iceExported, ice); s.solidExported = add(s.solidExported, debris);
                transfer(transfers, epoch, step, TransferKind.ICE_EXPORT, donor, face.destinationId(), ice, 0);
                transfer(transfers, epoch, step, TransferKind.DEBRIS_EXPORT, donor, face.destinationId(), 0, debris);
            }
        }
        for (int i = 0; i < s.ice.length; i++) {
            work.tick(); s.ice[i] = add(s.ice[i], iceChange[i]); s.debris[i] = add(s.debris[i], debrisChange[i]);
        }
    }
    private static void validateState(Mesh mesh, Plan plan, State initial, State s, Work work) {
        double geometricRockDebit = 0;
        for (int i = 0; i < s.ice.length; i++) {
            work.tick(); computed(s.rock[i], s.sediment[i], s.ice[i], s.debris[i], s.rockSource[i], s.storedWater[i], s.surface(mesh, i));
            if (s.ice[i] < 0 || s.sediment[i] < 0 || s.debris[i] < 0 || s.rockSource[i] < 0 || s.storedWater[i] < 0)
                throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Overdrawn glacier/solid inventory");
            if (s.rock[i] < mesh.context().world().naturalMinY() || s.surface(mesh, i) > mesh.context().world().naturalMaxY())
                throw new Halt(UnknownReason.ENVELOPE_EXCEEDED, "Actual glacier geometry exceeded scientific envelope");
            geometricRockDebit += (initial.rock[i] - s.rock[i]) * mesh.nodes().get(i).areaSquareMetres();
        }
        for (int i = 0; i < s.iceSource.length; i++) {
            double source = s.iceSource[i]; IceBoundary b = plan.boundaries().get(i);
            work.tick(); computed(source); if (source < 0) throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Overdrawn finite ice source");
            if ((b.mode() == IceBoundaryMode.SUPPORTED || b.mode().isIceFreeMargin())
                    && (b.exteriorIceSurfaceYMetres() < mesh.context().world().naturalMinY()
                    || b.exteriorIceSurfaceYMetres() > mesh.context().world().naturalMaxY()))
                throw new Halt(UnknownReason.ENVELOPE_EXCEEDED, "Surveyed exterior ice surface exceeded scientific envelope");
        }
        IceBalance ice = iceBalance(initial, s); SolidBalance solid = solidBalance(initial, s);
        WaterEquivalentBalance water = waterBalance(plan, s); double tolerance = plan.limits().relativeBalanceTolerance();
        LiquidWaterBalance liquid = liquidWaterBalance(plan, initial, s);
        if (!balanced(ice.residualIceCubicMetres(), ice.initialIceCubicMetres() + s.accumulated + s.supplied, tolerance)
                || !balanced(solid.residualCubicMetres(), solid.initialSedimentAndMobileCubicMetres() + s.detached, tolerance)
                || !balanced(water.precipitationResidualCubicMetres(), s.precipitationWater, tolerance)
                || !balanced(liquid.residualCubicMetres(), liquid.initialCubicMetres() + liquid.liquidPrecipitationCubicMetres() + liquid.meltwaterCubicMetres(), tolerance)
                || !balanced(geometricRockDebit - s.detached, s.detached, tolerance)
                || !balanced(sum(initial.iceSource) - s.supplied - sum(s.iceSource), sum(initial.iceSource), tolerance)
                || !balanced(sum(initial.rockSource) - s.detached - sum(s.rockSource), sum(initial.rockSource), tolerance))
            throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Glacier ice/solid/source mass balance did not close");
    }
    private static void applicability(Plan plan, double slope, double aspect) {
        computed(slope, aspect);
        if (slope > plan.physics().maximumSurfaceSlope() || aspect > plan.physics().maximumThicknessDistanceRatio())
            throw new Halt(UnknownReason.SHALLOW_ICE_SUPPORT_EXCEEDED, "Supplied face no longer supports the declared shallow-ice approximation");
    }
    private static IceBalance iceBalance(State initial, State s) {
        double start = sum(initial.ice), end = sum(s.ice);
        return new IceBalance(start, s.accumulated, s.supplied, sum(s.iceSource), s.ablated, s.iceExported, end,
                start + s.accumulated + s.supplied - s.ablated - s.iceExported - end);
    }
    private static SolidBalance solidBalance(State initial, State s) {
        double start = sum(initial.sediment) + sum(initial.parkedMobile) + sum(initial.debris);
        double end = sum(s.sediment) + sum(s.parkedMobile), debris = sum(s.debris);
        return new SolidBalance(start, s.detached, sum(s.rockSource), s.deposited, s.solidExported, end, debris,
                start + s.detached - end - debris - s.solidExported);
    }
    private static WaterEquivalentBalance waterBalance(Plan plan, State s) {
        return new WaterEquivalentBalance(s.precipitationWater, s.snowWater, s.liquidWater,
                s.ablated / plan.physics().waterToIce(), s.precipitationWater - s.snowWater - s.liquidWater,
                plan.physics().iceDensityKilogramsPerCubicMetre(), plan.physics().waterDensityKilogramsPerCubicMetre());
    }
    private static LiquidWaterBalance liquidWaterBalance(Plan plan, State initial, State s) {
        double start = sum(initial.storedWater), melt = s.ablated / plan.physics().waterToIce(), end = sum(s.storedWater);
        return new LiquidWaterBalance(start, s.liquidWater, melt, end, start + s.liquidWater + melt - end);
    }
    private static List<NodeState> snapshot(Mesh mesh, State s) {
        var nodes = new ArrayList<NodeState>();
        for (int i = 0; i < s.ice.length; i++) {
            Node n = mesh.nodes().get(i);
            nodes.add(new NodeState(n.id(), n.xMetres(), n.zMetres(), n.areaSquareMetres(), s.rock[i],
                    s.sediment[i] / solidArea(n), n.porosity(), s.thickness(mesh, i), s.debris[i],
                    s.parkedMobile[i], s.parkedWater[i], s.rockSource[i]));
        }
        return List.copyOf(nodes);
    }
    private static Map<String, Double> sources(Plan plan, State s) {
        var sources = new TreeMap<String, Double>();
        for (int i = 0; i < s.iceSource.length; i++) sources.put(plan.boundaries().get(i).portId(), s.iceSource[i]);
        return Collections.unmodifiableMap(sources);
    }
    private static EpochHistory history(Mesh mesh, Plan plan, Epoch epoch, List<NodeState> before,
                                         Map<String, Double> sourcesBefore, State s,
                                         double time, int steps, long work, boolean complete) {
        var after = snapshot(mesh, s); var sourcesAfter = sources(plan, s);
        return new EpochHistory(epoch.id(), stateFingerprint(mesh, before, sourcesBefore), stateFingerprint(mesh, after, sourcesAfter),
                before, after, sourcesBefore, sourcesAfter, time, steps, work, complete);
    }
    private static String stateFingerprint(Mesh mesh, List<NodeState> nodes, Map<String, Double> sources) {
        return NaturalDigests.digest(VERSION, mesh.context().fingerprint(), nodes.toString(), sources.toString());
    }
    private static void transfer(List<Transfer> transfers, String epoch, int step, TransferKind kind,
                                  String from, String to, double ice, double solid) {
        if (ice > 0 || solid > 0) transfers.add(new Transfer(epoch, step, kind, from, to, ice, solid));
    }
    private static double solidArea(Node n) { return n.areaSquareMetres() * (1 - n.porosity()); }
    private static double sum(double[] values) { double total = 0; for (double value : values) total += value; return total; }
    private static double initialVolume(double thickness, double area) {
        double volume = thickness * area; finite(volume);
        if (thickness > 0 && volume == 0) throw new IllegalArgumentException("Surveyed physical inventory is below representable resolution");
        return volume;
    }
    private static double product(double... factors) {
        computed(factors);
        for (double factor : factors) if (factor == 0) return 0;
        double value = 1;
        for (double factor : factors) {
            value *= factor; computed(value);
            if (value == 0) throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive physical product is below representable resolution");
        }
        return value;
    }
    private static double quotient(double numerator, double denominator) {
        double value = numerator / denominator; computed(value);
        if (numerator > 0 && value == 0) throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Positive physical ratio is below representable resolution");
        return value;
    }
    private static double add(double base, double delta) {
        double value = base + delta; computed(value);
        if (delta != 0 && value == base) throw new Halt(UnknownReason.TIME_STEP_UNRESOLVED, "Physical inventory change is below representable resolution");
        return value;
    }
    private static double subtract(double base, double debit) { return add(base, -debit); }
    private static boolean balanced(double residual, double scale, double tolerance) {
        return Double.isFinite(residual) && Double.isFinite(scale) && Math.abs(residual) <= 1e-9 + tolerance * Math.max(1, scale);
    }
    private static void computed(double... values) {
        for (double value : values) if (!Double.isFinite(value)) throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Nonfinite computed glacier quantity");
    }
    private static void finite(double... values) {
        for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite glacier input");
    }
    private static void nonnegative(double... values) {
        finite(values); for (double value : values) if (value < 0) throw new IllegalArgumentException("Negative glacier input");
    }
    private static void text(String value) {
        if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing stable glacier identity");
    }
    private static String emptyIfNull(String value) { return value == null ? "" : value; }
    private static <T> Map<String, T> immutableMap(Map<String, T> input) {
        return Collections.unmodifiableMap(new TreeMap<>(input));
    }
    private static <T> List<T> sortedUnique(List<T> input, Function<T, String> key) {
        var sorted = new TreeMap<String, T>();
        for (T value : input) if (sorted.putIfAbsent(key.apply(Objects.requireNonNull(value)), value) != null)
            throw new IllegalArgumentException("Duplicate glacier physical identity");
        return List.copyOf(sorted.values());
    }
}
