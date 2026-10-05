package com.geolab.worldgen.natural;

import com.geolab.worldgen.height.TallWorldSpec;
import java.nio.ByteBuffer;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** Globally addressed, fixed-clock finite-volume fluvial history. Request
 * boundaries only select accounts; all physical neighbours and contemporary
 * upstreams are evaluated. COMPLETE does not certify lakes, ice or native blocks.
 * Discharge is steady within each split stage, without water travel-time or
 * stored-water feedback. Cotangent diffusion uses the declared W/L=1 stencil. */
public final class GlobalNaturalHistory {
    /** Dependency-execution revision: irrelevant downhill route competitors
     * are no longer demanded or diagnosed. The physical recipe is unchanged. */
    public static final String VERSION = "global-natural-square-cv-fluvial-v1-demand-minimal-3";
    private static final double SECONDS_PER_YEAR = SparseLandscapeEvolution.SECONDS_PER_YEAR;
    private static final int MAXIMUM_FIXED_STEPS = 1_000_000;

    public record NodeKey(long x, long z) implements Comparable<NodeKey> {
        public String id() { return "global/cell/" + x + "/" + z; }
        public double xMetres(int spacing) { return (x + .5) * spacing; }
        public double zMetres(int spacing) { return (z + .5) * spacing; }
        @Override public int compareTo(NodeKey other) {
            int c = Long.compare(x, other.x); return c == 0 ? Long.compare(z, other.z) : c;
        }
    }

    /** The default initial water inventory is explicitly dry, not a boundary
     * condition. A wet source must override it and include it in fingerprint. */
    public interface Source {
        String fingerprint();
        String hostFingerprint();
        NaturalSparseParentPlan.NodeData node(NodeKey key);
        /** Zero denotes scale-independent fixture inputs. */
        default int spacingMetres() { return 0; }
        default double initialStoredWaterCubicMetres(NodeKey key) { return 0; }
    }

    public record Epoch(String id, double durationYears, double rainfallMultiplier,
                        boolean diffusion, boolean streamErosion) {
        public Epoch {
            text(id); finite(durationYears, rainfallMultiplier);
            if (durationYears <= 0 || rainfallMultiplier < 0) throw new IllegalArgumentException("Invalid global epoch");
        }
    }
    public record Step(String epochId, int epochIndex, int index, double durationYears,
                       double elapsedYears, double rainfallMultiplier, boolean diffusion, boolean streamErosion) {}

    /** Parameter/discharge ceilings are applicability limits, never clips.
     * The clock is frozen when the recipe is constructed, not per observation. */
    public record Recipe(String id, int spacingMetres, List<Epoch> epochs, double maximumStepYears,
                         double maximumDiffusivity, double maximumStreamErodibility,
                         double minimumPorosity, double maximumPorosity,
                         double dischargeCeilingCubicMetresPerSecond, double cflFraction,
                         double relativeBalanceTolerance) {
        public Recipe {
            text(id); epochs = List.copyOf(epochs); finite(maximumStepYears, maximumDiffusivity,
                    maximumStreamErodibility, minimumPorosity, maximumPorosity,
                    dischargeCeilingCubicMetresPerSecond, cflFraction, relativeBalanceTolerance);
            if (spacingMetres < 2 || spacingMetres > 65_536 || epochs.isEmpty() || maximumStepYears <= 0
                    || maximumDiffusivity < 0 || maximumStreamErodibility < 0 || minimumPorosity < 0
                    || maximumPorosity < minimumPorosity || maximumPorosity >= 1
                    || dischargeCeilingCubicMetresPerSecond <= 0 || cflFraction <= 0 || cflFraction > .5
                    || relativeBalanceTolerance <= 0 || relativeBalanceTolerance > 1e-5)
                throw new IllegalArgumentException("Invalid globally fixed recipe");
            var ids = new HashSet<String>();
            for (Epoch e : epochs) if (!ids.add(e.id())) throw new IllegalArgumentException("Repeated epoch identity");
            double diffusionBound = maximumDiffusivity == 0 ? Double.POSITIVE_INFINITY
                    : cflFraction * (double) spacingMetres * spacingMetres * (1 - maximumPorosity)
                    / (4 * maximumDiffusivity * (1 - minimumPorosity));
            double streamBound = maximumStreamErodibility == 0 ? Double.POSITIVE_INFINITY
                    : cflFraction * spacingMetres / (maximumStreamErodibility * Math.sqrt(dischargeCeilingCubicMetresPerSecond));
            long totalSteps = 0; double totalYears = 0;
            for (Epoch e : epochs) {
                double dt = Math.min(maximumStepYears, e.durationYears());
                if (e.diffusion() && dt > diffusionBound || e.streamErosion() && dt > streamBound)
                    throw new IllegalArgumentException("Fixed recipe clock violates its declared global CFL bounds");
                double count = Math.ceil(e.durationYears() / maximumStepYears);
                if (count > MAXIMUM_FIXED_STEPS || (totalSteps += (long) count) > MAXIMUM_FIXED_STEPS)
                    throw new IllegalArgumentException("Unbounded fixed global clock");
                totalYears += e.durationYears();
                if (!Double.isFinite(totalYears)) throw new IllegalArgumentException("Unrepresentable global clock");
            }
        }
        public String fingerprint() { return NaturalDigests.digest(VERSION, toString()); }
        public List<Step> steps() {
            var result = new ArrayList<Step>(); double elapsed = 0;
            for (int e = 0; e < epochs.size(); e++) {
                Epoch epoch = epochs.get(e); int count = (int) Math.ceil(epoch.durationYears() / maximumStepYears);
                for (int i = 0; i < count; i++) {
                    double dt = i == count - 1 ? epoch.durationYears() - maximumStepYears * i : maximumStepYears;
                    if (!(dt > 0) || !Double.isFinite(elapsed + dt) || elapsed + dt == elapsed)
                        throw new IllegalArgumentException("Unrepresentable global clock");
                    elapsed += dt;
                    result.add(new Step(epoch.id(), e, result.size(), dt, elapsed, epoch.rainfallMultiplier(), epoch.diffusion(), epoch.streamErosion()));
                }
            }
            return List.copyOf(result);
        }
        public static Recipe production(int spacingMetres) {
            return new Recipe("natural-fluvial-proposal-fixed-10000yr-v1", spacingMetres,
                    List.of(new Epoch("natural-erosion-proposal-unvalidated-v1", 10_000, 1, true, true)),
                    200, .03, 2e-7, 0, 0, 10_000, .2, 1e-9);
        }
    }

    public record Limits(int maximumGlobalNodes, int maximumStageKeys, int maximumFaces,
                         long maximumLogicalWork, int maximumStackDepth, long maximumElapsedMillis) {
        public Limits {
            if (maximumGlobalNodes < 1 || maximumStageKeys < 1 || maximumFaces < 1 || maximumLogicalWork < 1
                    || maximumStackDepth < 1 || maximumElapsedMillis < 1) throw new IllegalArgumentException("Invalid global history allowance");
        }
        public static Limits production() { return new Limits(65_536, 2_000_000, 262_144, 40_000_000, 262_144, 120_000); }
    }
    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason { NONE, WORK_EXHAUSTED, TIME_EXHAUSTED, INVALID_SOURCE,
        CYCLIC_DEPENDENCY, APPLICABILITY_EXCEEDED, NONFINITE_OR_UNBALANCED, ENVELOPE_EXCEEDED }
    public enum TransferKind { HILLSLOPE_SOLID, STREAM_SOLID, ROUTED_WATER }
    /** Local stock exchanges are distinct from signed inter-cell faces. */
    public enum LocalProcess { BEDROCK_DETACHMENT, SEDIMENT_ENTRAINMENT, SOLID_DEPOSITION, RAINFALL_INPUT, NON_RUNOFF_LOSS }
    private static final LocalProcess[] LOCAL_PROCESSES = LocalProcess.values();
    public record LocalStepReceipt(String id, String parentFingerprint, String recipeFingerprint, String epochId,
                                   int step, NodeKey node, LocalProcess kind, double cubicMetres) {
        public LocalStepReceipt {
            text(id); text(parentFingerprint); text(recipeFingerprint); text(epochId);
            Objects.requireNonNull(node); Objects.requireNonNull(kind); finite(cubicMetres);
            if (step < 0 || cubicMetres < 0 || !id.equals(localReceiptId(parentFingerprint, recipeFingerprint, epochId, step, node, kind)))
                throw new IllegalArgumentException("Unbound global executed local-step receipt");
        }
    }
    public record FaceKey(NodeKey first, NodeKey second) implements Comparable<FaceKey> {
        public FaceKey {
            Objects.requireNonNull(first); Objects.requireNonNull(second);
            boolean adjacent = first.x() == second.x() && first.z() != Long.MAX_VALUE && first.z() + 1 == second.z()
                    || first.z() == second.z() && first.x() != Long.MAX_VALUE && first.x() + 1 == second.x();
            if (first.compareTo(second) >= 0 || !adjacent)
                throw new IllegalArgumentException("Noncanonical global face");
        }
        public static FaceKey between(NodeKey a, NodeKey b) { return a.compareTo(b) < 0 ? new FaceKey(a, b) : new FaceKey(b, a); }
        public String id() { return "face/" + first.id() + "|" + second.id(); }
        @Override public int compareTo(FaceKey other) { int c = first.compareTo(other.first); return c == 0 ? second.compareTo(other.second) : c; }
    }
    /** Positive signed volume flows first -> second. Both accounts reference
     * this single recipe/time/face identity, not duplicated neighbour supply. */
    public record FaceTransfer(String id, String parentFingerprint, String recipeFingerprint, String epochId,
                               int step, TransferKind kind, FaceKey face, double signedCubicMetres) {
        public FaceTransfer {
            text(id); text(parentFingerprint); text(recipeFingerprint); text(epochId);
            Objects.requireNonNull(kind); Objects.requireNonNull(face); finite(signedCubicMetres);
            if (step < 0 || signedCubicMetres == 0 || !id.equals(NaturalDigests.digest(VERSION, parentFingerprint, recipeFingerprint,
                    epochId, Integer.toString(step), kind.name(), face.id()))) throw new IllegalArgumentException("Unbound global executed face receipt");
        }
        public NodeKey from() { return signedCubicMetres >= 0 ? face.first() : face.second(); }
        public NodeKey to() { return signedCubicMetres >= 0 ? face.second() : face.first(); }
        public double cubicMetres() { return Math.abs(signedCubicMetres); }
    }
    public record NodeState(NodeKey key, double xMetres, double zMetres, double areaSquareMetres,
                            double bedrockYMetres, double sedimentSolidCubicMetres, double porosity,
                            double storedWaterCubicMetres, String fingerprint) {
        public double sedimentBulkThicknessMetres() { return sedimentSolidCubicMetres / (areaSquareMetres * (1 - porosity)); }
        public double surfaceYMetres() { return bedrockYMetres + sedimentBulkThicknessMetres(); }
        public SparseLandscapeEvolution.NodeState sparseState() {
            return new SparseLandscapeEvolution.NodeState(key.id(), xMetres, zMetres, areaSquareMetres, bedrockYMetres,
                    sedimentBulkThicknessMetres(), porosity, 0, storedWaterCubicMetres);
        }
    }
    public record NodeStep(NodeKey key, Step step, NodeState before, NodeState after, NodeKey receiverBeforeCut,
                           NodeKey receiverAfterCut, NodeKey receiverFinal, double dischargeBeforeCut,
                           double dischargeAfterCut, double dischargeFinal, double detachedBedrockCubicMetres,
                           double entrainedSedimentCubicMetres, double depositedSolidCubicMetres,
                           double rainfallCubicMetres, double nonRunoffCubicMetres) {
        public LocalStepReceipt localStepReceipt(String parentFingerprint, String recipeFingerprint, LocalProcess kind) {
            double volume = switch (Objects.requireNonNull(kind)) {
                case BEDROCK_DETACHMENT -> detachedBedrockCubicMetres;
                case SEDIMENT_ENTRAINMENT -> entrainedSedimentCubicMetres;
                case SOLID_DEPOSITION -> depositedSolidCubicMetres;
                case RAINFALL_INPUT -> rainfallCubicMetres;
                case NON_RUNOFF_LOSS -> nonRunoffCubicMetres;
            };
            return new LocalStepReceipt(localReceiptId(parentFingerprint, recipeFingerprint, step.epochId(), step.index(), key, kind),
                    parentFingerprint, recipeFingerprint, step.epochId(), step.index(), key, kind, volume);
        }
    }
    public record SolidBalance(double initialSedimentCubicMetres, double detachedBedrockCubicMetres,
                               double importedCubicMetres, double finalSedimentCubicMetres,
                               double exportedCubicMetres, double entrainedSedimentCubicMetres,
                               double depositedCubicMetres, double residualCubicMetres) {}
    public record WaterBalance(double initialStoredCubicMetres, double rainfallCubicMetres,
                               double importedCubicMetres, double nonRunoffCubicMetres,
                               double finalStoredCubicMetres, double exportedCubicMetres, double residualCubicMetres) {}
    public record StepBalance(Step step, SolidBalance solid, WaterBalance water) {}
    public record WorkManifest(int globalNodes, int stageKeys, int faces, long logicalWork,
                               int maximumStackDepth, long elapsedMillis, String fingerprint) {}

    public static final class Result {
        private final Status status; private final UnknownReason reason; private final String detail, parentFingerprint, recipeFingerprint, fingerprint;
        private final Map<NodeKey, NodeState> initial, finalNodes;
        private final List<NodeStep> history; private final List<FaceTransfer> transfers;
        private final List<LocalStepReceipt> localStepReceipts;
        private final List<StepBalance> balances; private final SolidBalance solid; private final WaterBalance water;
        private final WorkManifest work;
        private Result(Status status, UnknownReason reason, String detail, String parent, String recipe,
                       Map<NodeKey, NodeState> initial, Map<NodeKey, NodeState> finalNodes, List<NodeStep> history,
                       List<FaceTransfer> transfers, List<StepBalance> balances, SolidBalance solid, WaterBalance water, WorkManifest work) {
            this.status = status; this.reason = reason; this.detail = detail; parentFingerprint = parent; recipeFingerprint = recipe;
            this.initial = Collections.unmodifiableMap(new TreeMap<>(initial)); this.finalNodes = Collections.unmodifiableMap(new TreeMap<>(finalNodes));
            this.history = List.copyOf(history); this.transfers = List.copyOf(transfers); this.balances = List.copyOf(balances);
            int localCount = Math.multiplyExact(this.history.size(), LOCAL_PROCESSES.length);
            localStepReceipts = Collections.unmodifiableList(new java.util.AbstractList<LocalStepReceipt>() {
                @Override public LocalStepReceipt get(int index) {
                    Objects.checkIndex(index, localCount);
                    return Result.this.history.get(index / LOCAL_PROCESSES.length)
                            .localStepReceipt(parent, recipe, LOCAL_PROCESSES[index % LOCAL_PROCESSES.length]);
                }
                @Override public int size() { return localCount; }
            });
            this.solid = solid; this.water = water; this.work = work;
            fingerprint = NaturalDigests.digest(VERSION, parent, recipe, status.name(), reason.name(), this.initial.toString(),
                    this.finalNodes.toString(), this.history.toString(), this.transfers.toString(), this.balances.toString());
        }
        public Status status() { return status; }
        public UnknownReason reason() { return reason; }
        public String detail() { return detail; }
        public String parentFingerprint() { return parentFingerprint; }
        public String recipeFingerprint() { return recipeFingerprint; }
        public String fingerprint() { return fingerprint; }
        public Map<NodeKey, NodeState> initialNodes() { return initial; }
        public Map<NodeKey, NodeState> finalNodes() { return finalNodes; }
        public Set<NodeKey> accountDomain() { return finalNodes.keySet(); }
        public String historyFingerprint() { return fingerprint; }
        public List<NodeStep> history() { return history; }
        public List<FaceTransfer> transfers() { return transfers; }
        /** Immutable O(1)-storage view, ordered by history then process. Each
         * access derives one receipt; enumeration is consumer work, not solver
         * work. Includes executed zeros; UNKNOWN exposes an empty view. */
        public List<LocalStepReceipt> localStepReceipts() { return localStepReceipts; }
        public List<StepBalance> balances() { return balances; }
        public SolidBalance solidBalance() { requireComplete(); return solid; }
        public WaterBalance waterBalance() { requireComplete(); return water; }
        public WorkManifest work() { return work; }
        public void requireComplete() { if (status != Status.COMPLETE) throw new IllegalStateException(reason + ": " + detail); }
    }

    private final NaturalSparseParentPlan.Identity identity;
    private final Source source; private final Recipe recipe; private final List<Step> steps;
    private final String parentFingerprint;

    public GlobalNaturalHistory(NaturalSparseParentPlan.Identity identity, Source source, Recipe recipe) {
        this.identity = Objects.requireNonNull(identity); this.source = Objects.requireNonNull(source); this.recipe = Objects.requireNonNull(recipe);
        text(source.fingerprint()); text(source.hostFingerprint());
        if (!identity.hostFingerprint().equals(source.hostFingerprint())) throw new IllegalArgumentException("Global source host identity mismatch");
        if (source.spacingMetres() != 0 && source.spacingMetres() != recipe.spacingMetres())
            throw new IllegalArgumentException("Global source spacing differs from fixed history grid");
        steps = recipe.steps();
        parentFingerprint = NaturalDigests.digest(VERSION, identity.fingerprint(), source.fingerprint(), recipe.fingerprint());
    }
    public String parentFingerprint() { return parentFingerprint; }
    public Recipe recipe() { return recipe; }
    public List<Step> steps() { return steps; }
    public static List<NodeKey> neighbours(NodeKey n) {
        return List.of(new NodeKey(Math.subtractExact(n.x(), 1), n.z()), new NodeKey(n.x(), Math.subtractExact(n.z(), 1)),
                new NodeKey(n.x(), Math.addExact(n.z(), 1)), new NodeKey(Math.addExact(n.x(), 1), n.z()));
    }
    public static Source naturalSource(NaturalTerrainField field, int spacingMetres,
                                       SparseLandscapeEvolution.Parameters parameters, double runoffFraction) {
        Objects.requireNonNull(field); Objects.requireNonNull(parameters);
        if (spacingMetres < 2 || spacingMetres > 65_536 || !Double.isFinite(runoffFraction) || runoffFraction < 0 || runoffFraction > 1)
            throw new IllegalArgumentException("Invalid global source parameters");
        return new Source() {
            private final String fingerprint = NaturalDigests.digest(VERSION, field.fingerprint(), Integer.toString(spacingMetres),
                    parameters.toString(), Double.toHexString(runoffFraction), "initial-bare-rock-dry-square-cv");
            @Override public String fingerprint() { return fingerprint; }
            @Override public String hostFingerprint() { return field.fingerprint(); }
            @Override public int spacingMetres() { return spacingMetres; }
            @Override public NaturalSparseParentPlan.NodeData node(NodeKey key) {
                double x = key.xMetres(spacingMetres), z = key.zMetres(spacingMetres); var control = field.at(x, z);
                return new NaturalSparseParentPlan.NodeData(field.height(x, z), 0, 0,
                        control.precipitationMetresPerSecond() * SECONDS_PER_YEAR, runoffFraction, parameters);
            }
        };
    }

    private enum Op { INITIAL, DIFFUSED, ROUTE0, Q0, CUT, ROUTE1, Q1, PASS, FINAL, ROUTE2, Q2, WATER, DIFFUSION_X, DIFFUSION_Z }
    private enum DemandRole { PHYSICAL, ACCOUNT_DIAGNOSTIC, FACE_RECEIPT }
    private record Key(int step, Op op, NodeKey node) {}
    private record State(double rock, double sediment, double surfaceY) {}
    private record Route(NodeKey receiver, double drop, double slope) {}
    private record Cut(State state, double detached, double entrained, double mobile) {}
    private record Pass(double outgoing, double deposited) {}
    private enum Phase { INITIAL, CANDIDATE_ROUTES, ACTUAL_UPSTREAMS, COMPUTE }
    private static final class Frame {
        final Key key; List<Key> dependencies; int cursor, zeroDiffusionMask; Phase phase = Phase.INITIAL; double available;
        final double[] zeroDiffusionFluxes = new double[4];
        Frame(Key key) { this.key = key; }
    }
    private static final class Halt extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final UnknownReason reason;
        Halt(UnknownReason reason, String detail) { super(detail); this.reason = reason; }
    }
    /** Stage values do not retain a hash-map entry and lattice key per scalar.
     * Sparse per-node time slots preserve exactly the same logical key space. */
    private final class ValueStore {
        final Map<NodeKey, Map<Integer, Object[]>> byNode = new HashMap<>();
        int count;
        int size() { return count; }
        Object get(Key key) {
            Map<Integer, Object[]> time = byNode.get(key.node());
            if (time == null) return null;
            Object[] stage = time.get(key.step());
            return stage == null ? null : stage[key.op().ordinal()];
        }
        boolean containsKey(Key key) { return get(key) != null; }
        void put(Key key, Object value) {
            Map<Integer, Object[]> time = byNode.computeIfAbsent(key.node(), ignored -> new HashMap<>());
            Object[] stage = time.computeIfAbsent(key.step(), ignored -> new Object[Op.values().length]);
            if (stage[key.op().ordinal()] != null) throw new IllegalStateException("Global substage computed twice");
            stage[key.op().ordinal()] = Objects.requireNonNull(value); count++;
        }
    }
    private final class Evaluation {
        final Limits limits; final long started = System.nanoTime();
        final ValueStore values = new ValueStore();
        final Map<NodeKey, NaturalSparseParentPlan.NodeData> inputs = new HashMap<>();
        final Map<NodeKey, Double> initialWater = new HashMap<>();
        final Map<NodeKey, NodeKey> nodes = new HashMap<>(); final Set<FaceKey> faces = new HashSet<>();
        final Set<Key> active = new HashSet<>();
        long work, zeroSupplyWitnesses, positiveSupplyWitnesses, zeroDiffusionWitnesses, activeDiffusionWitnesses; int stackMaximum;
        final long[] visits = new long[DemandRole.values().length];
        final int[] registered = new int[DemandRole.values().length];
        DemandRole role = DemandRole.PHYSICAL;
        Evaluation(Limits limits) { this.limits = limits; }
        void tick() {
            visits[role.ordinal()]++;
            if (++work > limits.maximumLogicalWork()) throw new Halt(UnknownReason.WORK_EXHAUSTED, "Fixed global logical-work allowance exhausted");
            if ((work & 1023) == 0 && elapsed() > limits.maximumElapsedMillis()) throw new Halt(UnknownReason.TIME_EXHAUSTED, "Fixed global elapsed-time allowance exhausted");
        }
        long elapsed() { return (System.nanoTime() - started) / 1_000_000; }
        void register(Key key, int depth) {
            tick();
            if (values.size() + active.size() >= limits.maximumStageKeys()
                    || depth > limits.maximumStackDepth()) throw new Halt(UnknownReason.WORK_EXHAUSTED, "Fixed global node/stage-key/stack allowance exhausted");
            active.add(key); stackMaximum = Math.max(stackMaximum, depth);
            registered[role.ordinal()]++;
        }
        NodeKey canonical(NodeKey n) {
            NodeKey old = nodes.putIfAbsent(n, n);
            if (nodes.size() > limits.maximumGlobalNodes()) throw new Halt(UnknownReason.WORK_EXHAUSTED, "Fixed global node allowance exhausted");
            return old == null ? n : old;
        }
        Key canonical(Key key) { NodeKey n = canonical(key.node()); return n == key.node() ? key : new Key(key.step(), key.op(), n); }
        void face(NodeKey a, NodeKey b) {
            tick(); if (faces.add(FaceKey.between(canonical(a), canonical(b))) && faces.size() > limits.maximumFaces())
                throw new Halt(UnknownReason.WORK_EXHAUSTED, "Fixed global face allowance exhausted");
        }
        NaturalSparseParentPlan.NodeData input(NodeKey n) {
            tick(); var data = inputs.get(n); if (data != null) return data;
            data = Objects.requireNonNull(source.node(n), "Missing global physical input");
            if (data.parameters().diffusivitySquareMetresPerYear() > recipe.maximumDiffusivity()
                    || data.parameters().streamErodibility() > recipe.maximumStreamErodibility()
                    || data.porosity() < recipe.minimumPorosity() || data.porosity() > recipe.maximumPorosity())
                throw new Halt(UnknownReason.APPLICABILITY_EXCEEDED, "Global physical input exceeds frozen recipe parameter bounds at " + n.id());
            envelope(data.bedrockYMetres(), data.surfaceYMetres());
            double water = source.initialStoredWaterCubicMetres(n);
            if (!Double.isFinite(water) || water < 0) throw new Halt(UnknownReason.INVALID_SOURCE, "Invalid globally owned initial stored water");
            initialWater.put(n, water);
            inputs.put(n, data); return data;
        }
        Object evaluate(Key requested) {
            tick(); if (values.containsKey(requested)) return values.get(requested);
            requested = canonical(requested);
            var stack = new ArrayDeque<Frame>(); register(requested, 1); stack.push(new Frame(requested));
            while (!stack.isEmpty()) {
                Frame f = stack.peek();
                if (f.dependencies == null) f.dependencies = dependencies(f.key);
                if (f.cursor < f.dependencies.size()) {
                    Key dependency = f.dependencies.get(f.cursor++); tick();
                    if (values.containsKey(dependency)) continue;
                    dependency = canonical(dependency);
                    if (active.contains(dependency)) throw new Halt(UnknownReason.CYCLIC_DEPENDENCY, "Cyclic executed space-time dependency at " + dependency);
                    register(dependency, stack.size() + 1); stack.push(new Frame(dependency)); continue;
                }
                if (f.phase == Phase.INITIAL && (isDischarge(f.key.op()) || f.key.op() == Op.PASS)) {
                    f.phase = Phase.CANDIDATE_ROUTES;
                    f.dependencies = candidateRouteDependencies(f.key);
                    f.cursor = 0; continue;
                }
                if (f.phase == Phase.INITIAL && (isDiffusionFace(f.key.op()) || f.key.op() == Op.CUT)) {
                    f.phase = Phase.COMPUTE;
                    f.dependencies = isDiffusionFace(f.key.op()) ? diffusionDependencies(f.key) : cutDependencies(f.key);
                    f.cursor = 0; continue;
                }
                if (f.phase == Phase.INITIAL && f.key.op() == Op.DIFFUSED) {
                    f.phase = Phase.COMPUTE;
                    f.dependencies = activeDiffusionDependencies(f);
                    f.cursor = 0; continue;
                }
                if (f.phase == Phase.INITIAL && f.key.op() == Op.WATER) {
                    f.phase = Phase.COMPUTE;
                    f.dependencies = getRoute(f.key.step(), Op.ROUTE2, f.key.node()).receiver() == null
                            ? List.of(new Key(f.key.step(), Op.Q2, f.key.node())) : List.of();
                    f.cursor = 0; continue;
                }
                if (f.phase == Phase.CANDIDATE_ROUTES) {
                    f.phase = Phase.ACTUAL_UPSTREAMS; f.dependencies = upstreamDependencies(f.key);
                    f.cursor = 0; continue;
                }
                if (f.phase == Phase.ACTUAL_UPSTREAMS) {
                    f.phase = Phase.COMPUTE;
                    if (f.key.op() == Op.PASS) {
                        f.available = availableSolid(f.key);
                        if (f.available == 0) zeroSupplyWitnesses++; else positiveSupplyWitnesses++;
                        f.dependencies = f.available > 0 && needsTransportDischarge(f.key.step(), f.key.node())
                                ? List.of(new Key(f.key.step(), Op.Q1, f.key.node())) : List.of();
                        f.cursor = 0; continue;
                    }
                }
                tick(); Object value = compute(f.key, f.available, f.zeroDiffusionMask, f.zeroDiffusionFluxes);
                values.put(f.key, value); active.remove(f.key); stack.pop();
            }
            return values.get(requested);
        }
        Object evaluate(Key requested, DemandRole demandRole) {
            DemandRole prior = role; role = demandRole;
            try { return evaluate(requested); } finally { role = prior; }
        }
        double evaluateDiffusionFace(int t, FaceKey face) {
            return (Double) evaluate(diffusionKey(t, face), DemandRole.FACE_RECEIPT);
        }
        String diagnostics() {
            return "demand-first-registration physical=" + registered[0] + ",diagnostic=" + registered[1] + ",receipt=" + registered[2]
                    + "; visits physical=" + visits[0] + ",diagnostic=" + visits[1] + ",receipt=" + visits[2]
                    + "; supply zero=" + zeroSupplyWitnesses + ",positive=" + positiveSupplyWitnesses
                    + "; diffusion zero=" + zeroDiffusionWitnesses + ",active=" + activeDiffusionWitnesses;
        }
        List<Key> dependencies(Key key) {
            var result = new ArrayList<Key>(); int t = key.step(); NodeKey n = key.node();
            switch (key.op()) {
                case INITIAL -> {}
                case DIFFUSED -> {
                    result.add(previous(t, n));
                    if (steps.get(t).diffusion()) for (NodeKey a : neighbours(n)) {
                        face(n, a); result.add(previous(t, a));
                    }
                }
                case DIFFUSION_X, DIFFUSION_Z -> {
                    FaceKey face = diffusionFace(key); face(face.first(), face.second());
                    result.add(previous(t, face.first())); result.add(previous(t, face.second()));
                }
                case ROUTE0, ROUTE1, ROUTE2 -> {
                    Op geometry = geometry(key.op()); result.add(new Key(t, geometry, n));
                    for (NodeKey a : neighbours(n)) { face(n, a); result.add(new Key(t, geometry, a)); }
                }
                case Q0, Q1, Q2 -> {
                    result.add(new Key(t, route(key.op()), n));
                }
                case CUT -> { result.add(new Key(t, Op.DIFFUSED, n)); result.add(new Key(t, Op.ROUTE0, n)); }
                case PASS -> {
                    result.add(new Key(t, Op.CUT, n)); result.add(new Key(t, Op.ROUTE1, n));
                }
                case FINAL -> { result.add(new Key(t, Op.CUT, n)); result.add(new Key(t, Op.PASS, n)); }
                case WATER -> {
                    result.add(new Key(t, Op.FINAL, n)); result.add(new Key(t, Op.ROUTE2, n));
                    if (t > 0) result.add(new Key(t - 1, Op.WATER, n));
                }
            }
            return result;
        }
        Op upstreamRoute(Key key) { return key.op() == Op.PASS ? Op.ROUTE1 : route(key.op()); }
        /** Strictly downhill D4 routing excludes an adjacent equal/lower
         * contemporary surface before its unrelated route stencil is demanded.
         * Own ROUTE has already evaluated these five geometry values. */
        List<NodeKey> uphillCandidates(Key key) {
            Op geometry = geometry(upstreamRoute(key)); int t = key.step(); NodeKey n = key.node();
            double height = surface(n, getGeometry(t, geometry, n));
            var result = new ArrayList<NodeKey>();
            for (NodeKey a : neighbours(n)) if (surface(a, getGeometry(t, geometry, a)) > height) result.add(a);
            return result;
        }
        List<Key> candidateRouteDependencies(Key key) {
            var result = new ArrayList<Key>(); Op g = geometry(upstreamRoute(key)); int t = key.step();
            for (NodeKey a : uphillCandidates(key)) {
                result.add(new Key(t, g, a));
                for (NodeKey other : neighbours(a)) {
                    face(a, other); result.add(new Key(t, g, other));
                }
            }
            return result;
        }
        List<Key> upstreamDependencies(Key key) {
            var result = new ArrayList<Key>(); Op r = upstreamRoute(key);
            for (NodeKey a : uphillCandidates(key)) if (key.node().equals(routeFromGeometry(key.step(), r, a).receiver()))
                result.add(new Key(key.step(), key.op(), a));
            return result;
        }
        double availableSolid(Key key) {
            double available = ((Cut) values.get(new Key(key.step(), Op.CUT, key.node()))).mobile();
            for (Key upstream : upstreamDependencies(key)) available += ((Pass) values.get(upstream)).outgoing();
            calculated(available);
            if (available < 0) throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Negative actual contemporary solid supply");
            return available;
        }
        List<Key> cutDependencies(Key key) {
            return needsCutDischarge(key.step(), key.node()) ? List.of(new Key(key.step(), Op.Q0, key.node())) : List.of();
        }
        List<Key> activeDiffusionDependencies(Frame frame) {
            int t = frame.key.step(); NodeKey n = frame.key.node();
            if (!steps.get(t).diffusion()) return List.of();
            var result = new ArrayList<Key>(); int index = 0;
            for (NodeKey a : neighbours(n)) {
                FaceKey face = FaceKey.between(n, a);
                double raw = rawDiffusionFromKnownInputs(t, face);
                NodeKey donor = diffusionDonor(t, face);
                if (raw == 0 || getState(previous(t, donor)).sediment() == 0) {
                    frame.zeroDiffusionMask |= 1 << index;
                    frame.zeroDiffusionFluxes[index] = Math.copySign(0, raw);
                    zeroDiffusionWitnesses++;
                } else {
                    result.add(diffusionKey(t, face));
                }
                index++;
            }
            return result;
        }
        boolean needsCutDischarge(int t, NodeKey n) {
            return steps.get(t).streamErosion() && input(n).parameters().streamErodibility() != 0
                    && getRoute(t, Op.ROUTE0, n).slope() != 0;
        }
        boolean needsTransportDischarge(int t, NodeKey n) {
            return steps.get(t).streamErosion() && input(n).parameters().transportConcentration() != 0
                    && getRoute(t, Op.ROUTE1, n).receiver() != null;
        }
        List<Key> diffusionDependencies(Key key) {
            int t = key.step(); FaceKey face = diffusionFace(key); NodeKey a = face.first(), b = face.second();
            double drop = surface(a, getState(previous(t, a))) - surface(b, getState(previous(t, b)));
            NodeKey donor = drop >= 0 ? a : b;
            double raw = diffusivity(a, b) * drop * steps.get(t).durationYears() * (1 - input(donor).porosity());
            calculated(raw);
            if (raw == 0 || getState(previous(t, donor)).sediment() == 0) { zeroDiffusionWitnesses++; return List.of(); }
            activeDiffusionWitnesses++;
            var support = new TreeSet<NodeKey>();
            for (NodeKey other : neighbours(donor)) { face(donor, other); support.add(other); }
            var result = new ArrayList<Key>(); for (NodeKey supportNode : support) result.add(previous(t, supportNode)); return result;
        }
        Object compute(Key key, double available, int zeroDiffusionMask, double[] zeroDiffusionFluxes) {
            int t = key.step(); NodeKey n = key.node(); var data = input(n); double area = area();
            if (key.op() == Op.INITIAL) {
                double sediment = data.sedimentBulkThicknessMetres() * area * (1 - data.porosity());
                double height = data.bedrockYMetres() + sediment / (area * (1 - data.porosity()));
                calculated(sediment, height); return new State(data.bedrockYMetres(), sediment, height);
            }
            Step step = steps.get(t); double dt = step.durationYears();
            switch (key.op()) {
                case DIFFUSED -> {
                    State prior = getState(previous(t, n)); if (!step.diffusion()) return prior;
                    double sediment = prior.sediment();
                    int index = 0;
                    for (NodeKey a : neighbours(n)) {
                        double flux = (zeroDiffusionMask & (1 << index)) != 0 ? zeroDiffusionFluxes[index]
                                : (Double) values.get(diffusionKey(t, FaceKey.between(n, a)));
                        sediment += n.compareTo(a) < 0 ? -flux : flux;
                        index++;
                    }
                    return checkedState(n, prior.rock(), nonnegative(sediment));
                }
                case DIFFUSION_X, DIFFUSION_Z -> { return diffusion(t, diffusionFace(key)); }
                case ROUTE0, ROUTE1, ROUTE2 -> { return routeFromGeometry(t, key.op(), n); }
                case Q0, Q1, Q2 -> {
                    double q = data.rainfallMetresPerYear() * step.rainfallMultiplier() * area * data.runoffFraction() / SECONDS_PER_YEAR;
                    for (Key upstream : upstreamDependencies(key)) q += (Double) values.get(upstream);
                    calculated(q);
                    if (q > recipe.dischargeCeilingCubicMetresPerSecond())
                        throw new Halt(UnknownReason.APPLICABILITY_EXCEEDED, "Actual complete upstream discharge exceeds frozen Qcap at " + n.id());
                    return q;
                }
                case CUT -> {
                    State prior = getState(new Key(t, Op.DIFFUSED, n)); Route flow = getRoute(t, Op.ROUTE0, n);
                    boolean activeCut = needsCutDischarge(t, n); double q = activeCut ? getQ(t, Op.Q0, n) : 0;
                    double depth = activeCut && q > data.parameters().minimumChannelDischargeCubicMetresPerSecond()
                            ? data.parameters().streamErodibility() * Math.sqrt(q) * flow.slope() * dt : 0;
                    calculated(depth);
                    if (depth > recipe.cflFraction() * flow.drop() + 1e-12)
                        throw new Halt(UnknownReason.APPLICABILITY_EXCEEDED, "Actual stream CFL exceeds fixed clock at " + n.id());
                    double soilDepth = Math.min(depth, prior.sediment() / (area * (1 - data.porosity())));
                    double soil = prior.sediment() - Math.min(prior.sediment(), soilDepth * area * (1 - data.porosity()));
                    double entrained = prior.sediment() - soil, rock = prior.rock() - (depth - soilDepth), detached = (prior.rock() - rock) * area;
                    return new Cut(checkedState(n, rock, soil), detached, entrained, detached + entrained);
                }
                case PASS -> {
                    Route flow = getRoute(t, Op.ROUTE1, n);
                    double capacity = available > 0 && needsTransportDischarge(t, n)
                            ? data.parameters().transportConcentration() * getQ(t, Op.Q1, n) * flow.slope() * dt * SECONDS_PER_YEAR : 0;
                    calculated(available, capacity); double moved = Math.min(available, capacity);
                    return new Pass(moved, available - moved);
                }
                case FINAL -> {
                    Cut cut = (Cut) values.get(new Key(t, Op.CUT, n)); Pass pass = (Pass) values.get(new Key(t, Op.PASS, n));
                    return checkedState(n, cut.state().rock(), cut.state().sediment() + pass.deposited());
                }
                case WATER -> {
                    double old = t == 0 ? initialWater.get(n) : (Double) values.get(new Key(t - 1, Op.WATER, n));
                    if (!Double.isFinite(old) || old < 0) throw new Halt(UnknownReason.INVALID_SOURCE, "Invalid globally owned initial stored water");
                    double added = getRoute(t, Op.ROUTE2, n).receiver() == null ? getQ(t, Op.Q2, n) * dt * SECONDS_PER_YEAR : 0;
                    calculated(old + added); return old + added;
                }
                default -> throw new IllegalStateException("Unimplemented global substage");
            }
        }
        Route routeFromGeometry(int t, Op routeOp, NodeKey n) {
            double surface = surface(n, getGeometry(t, geometry(routeOp), n)); NodeKey receiver = null; double best = 0, drop = 0;
            for (NodeKey a : neighbours(n)) {
                double d = surface - surface(a, getGeometry(t, geometry(routeOp), a)); double slope = d / recipe.spacingMetres();
                if (slope > best || slope > 0 && slope == best && (receiver == null || a.compareTo(receiver) < 0)) {
                    receiver = a; best = slope; drop = d;
                }
            }
            return new Route(receiver, drop, best);
        }
        double diffusion(int t, FaceKey face) {
            double raw = rawDiffusion(t, face); NodeKey donor = diffusionDonor(t, face);
            State stock = getState(previous(t, donor));
            if (raw == 0 || stock.sediment() == 0) return Math.copySign(0, raw);
            double outgoing = 0; double h = surface(donor, stock);
            for (NodeKey other : neighbours(donor)) {
                double d = h - surface(other, getState(previous(t, other)));
                if (d > 0) outgoing += diffusivity(donor, other) * d * steps.get(t).durationYears() * (1 - input(donor).porosity());
            }
            calculated(raw, outgoing); return raw * (outgoing > 0 ? Math.min(1, stock.sediment() / outgoing) : 1);
        }
        double rawDiffusion(int t, FaceKey face) {
            NodeKey a = face.first(), b = face.second(); State sa = getState(previous(t, a)), sb = getState(previous(t, b));
            double drop = surface(a, sa) - surface(b, sb); NodeKey donor = drop >= 0 ? a : b;
            double raw = diffusivity(a, b) * drop * steps.get(t).durationYears() * (1 - input(donor).porosity());
            calculated(raw); return raw;
        }
        double rawDiffusionFromKnownInputs(int t, FaceKey face) {
            NodeKey a = face.first(), b = face.second(); State sa = getState(previous(t, a)), sb = getState(previous(t, b));
            double drop = surface(a, sa) - surface(b, sb); NodeKey donor = drop >= 0 ? a : b;
            NaturalSparseParentPlan.NodeData da = Objects.requireNonNull(inputs.get(a));
            NaturalSparseParentPlan.NodeData db = Objects.requireNonNull(inputs.get(b));
            NaturalSparseParentPlan.NodeData dd = Objects.requireNonNull(inputs.get(donor));
            double x = da.parameters().diffusivitySquareMetresPerYear();
            double y = db.parameters().diffusivitySquareMetresPerYear();
            double d = x == 0 || y == 0 ? 0 : 2 * Math.min(x, y) / (1 + Math.min(x, y) / Math.max(x, y));
            double raw = d * drop * steps.get(t).durationYears() * (1 - dd.porosity());
            calculated(raw); return raw;
        }
        NodeKey diffusionDonor(int t, FaceKey face) {
            NodeKey a = face.first(), b = face.second();
            return surface(a, getState(previous(t, a))) - surface(b, getState(previous(t, b))) >= 0 ? a : b;
        }
        double diffusivity(NodeKey a, NodeKey b) {
            double x = input(a).parameters().diffusivitySquareMetresPerYear(), y = input(b).parameters().diffusivitySquareMetresPerYear();
            return x == 0 || y == 0 ? 0 : 2 * Math.min(x, y) / (1 + Math.min(x, y) / Math.max(x, y));
        }
        State checkedState(NodeKey n, double rock, double sediment) {
            calculated(rock, sediment); sediment = nonnegative(sediment);
            double height = rock + sediment / (area() * (1 - input(n).porosity()));
            calculated(height); envelope(rock, height);
            return new State(rock, sediment, height);
        }
        State getState(Key key) {
            Object value = values.get(key);
            if (value == null) throw new IllegalStateException("Unevaluated physical dependency " + key);
            return (State) value;
        }
        State getGeometry(int t, Op op, NodeKey n) { Object value = values.get(new Key(t, op, n)); return value instanceof Cut cut ? cut.state() : (State) value; }
        Route getRoute(int t, Op op, NodeKey n) { return (Route) values.get(new Key(t, op, n)); }
        double getQ(int t, Op op, NodeKey n) { return (Double) values.get(new Key(t, op, n)); }
        /** Immutable geometry keeps the original stock-to-height operation
         * order; a route certificate never substitutes source.surfaceYMetres. */
        double surface(NodeKey n, State s) { return s.surfaceY(); }
        NodeState state(NodeKey n, int t) {
            State s = (State) evaluate(t < 0 ? new Key(-1, Op.INITIAL, n) : new Key(t, Op.FINAL, n));
            double water = t < 0 ? initialWater.get(n) : (Double) evaluate(new Key(t, Op.WATER, n));
            double porosity = input(n).porosity(); calculated(water);
            if (water < 0) throw new Halt(UnknownReason.INVALID_SOURCE, "Negative initial water inventory");
            String signature = NaturalDigests.digest(VERSION, parentFingerprint, recipe.fingerprint(), n.id(), Integer.toString(t),
                    Double.toHexString(s.rock()), Double.toHexString(s.sediment()), Double.toHexString(porosity), Double.toHexString(water));
            return new NodeState(n, n.xMetres(recipe.spacingMetres()), n.zMetres(recipe.spacingMetres()), area(), s.rock(), s.sediment(), porosity, water, signature);
        }
        WorkManifest manifest() {
            var sorted = new TreeSet<NodeKey>(values.byNode.keySet());
            try {
                MessageDigest hash = MessageDigest.getInstance("SHA-256"); var bytes = ByteBuffer.allocate(24);
                for (NodeKey node : sorted) {
                    Map<Integer, Object[]> time = values.byNode.get(node);
                    for (int t : new TreeSet<Integer>(time.keySet())) for (int op = 0; op < time.get(t).length; op++) if (time.get(t)[op] != null) {
                        bytes.clear(); bytes.putInt(t).putInt(op).putLong(node.x()).putLong(node.z()); hash.update(bytes.array());
                    }
                }
                var pending = new ArrayList<Key>(active);
                pending.sort(java.util.Comparator.comparing(Key::node).thenComparingInt(Key::step).thenComparing(Key::op));
                for (Key key : pending) { bytes.clear(); bytes.putInt(key.step()).putInt(key.op().ordinal()).putLong(key.node().x()).putLong(key.node().z()); hash.update(bytes.array()); }
                return new WorkManifest(nodes.size(), values.size(), faces.size(), work, stackMaximum, elapsed(), HexFormat.of().formatHex(hash.digest()));
            } catch (NoSuchAlgorithmException impossible) { throw new IllegalStateException(impossible); }
        }
    }

    /** Transactional: UNKNOWN has diagnostics only, no partial stocks or receipts. */
    public Result evaluate(Collection<NodeKey> accountDomain, Limits limits) {
        Objects.requireNonNull(accountDomain); Objects.requireNonNull(limits);
        var account = new TreeSet<NodeKey>(); for (NodeKey n : accountDomain) account.add(Objects.requireNonNull(n));
        if (account.isEmpty()) throw new IllegalArgumentException("Empty global account domain");
        var evaluation = new Evaluation(limits);
        try {
            var initial = new TreeMap<NodeKey, NodeState>(); var finalNodes = new TreeMap<NodeKey, NodeState>();
            var history = new ArrayList<NodeStep>(); var transfers = new ArrayList<FaceTransfer>(); var balances = new ArrayList<StepBalance>();
            for (NodeKey n : account) initial.put(n, evaluation.state(n, -1));
            for (Step step : steps) {
                int t = step.index();
                var before = new TreeMap<NodeKey, NodeState>(); var after = new TreeMap<NodeKey, NodeState>();
                for (NodeKey n : account) {
                    NodeState old = t == 0 ? initial.get(n) : finalNodes.get(n), now = evaluation.state(n, t);
                    before.put(n, old); after.put(n, now);
                    var cut = (Cut) evaluation.evaluate(new Key(t, Op.CUT, n)); var pass = (Pass) evaluation.evaluate(new Key(t, Op.PASS, n));
                    var r0 = (Route) evaluation.evaluate(new Key(t, Op.ROUTE0, n)); var r1 = (Route) evaluation.evaluate(new Key(t, Op.ROUTE1, n));
                    var r2 = (Route) evaluation.evaluate(new Key(t, Op.ROUTE2, n));
                    double q0 = (Double) evaluation.evaluate(new Key(t, Op.Q0, n), DemandRole.ACCOUNT_DIAGNOSTIC);
                    double q1 = (Double) evaluation.evaluate(new Key(t, Op.Q1, n), DemandRole.ACCOUNT_DIAGNOSTIC);
                    double q2 = (Double) evaluation.evaluate(new Key(t, Op.Q2, n), DemandRole.ACCOUNT_DIAGNOSTIC);
                    var input = evaluation.input(n); double rain = input.rainfallMetresPerYear() * step.rainfallMultiplier() * area() * step.durationYears();
                    history.add(new NodeStep(n, step, old, now, r0.receiver(), r1.receiver(), r2.receiver(),
                            q0, q1, q2,
                            cut.detached(), cut.entrained(), pass.deposited(), rain, rain * (1 - input.runoffFraction())));
                }
                int firstTransfer = transfers.size();
                var accountFaces = new TreeSet<FaceKey>(); for (NodeKey n : account) for (NodeKey a : neighbours(n)) accountFaces.add(FaceKey.between(n, a));
                for (FaceKey face : accountFaces) {
                    evaluation.face(face.first(), face.second());
                    if (step.diffusion()) {
                        addTransfer(transfers, step, TransferKind.HILLSLOPE_SOLID, face, evaluation.evaluateDiffusionFace(t, face));
                    }
                    for (TransferKind kind : List.of(TransferKind.STREAM_SOLID, TransferKind.ROUTED_WATER)) {
                        Op route = kind == TransferKind.STREAM_SOLID ? Op.ROUTE1 : Op.ROUTE2;
                        Route a = (Route) evaluation.evaluate(new Key(t, route, face.first()), DemandRole.FACE_RECEIPT);
                        Route b = (Route) evaluation.evaluate(new Key(t, route, face.second()), DemandRole.FACE_RECEIPT);
                        double signed = 0;
                        if (face.second().equals(a.receiver())) signed = faceVolume(evaluation, t, kind, face.first());
                        else if (face.first().equals(b.receiver())) signed = -faceVolume(evaluation, t, kind, face.second());
                        addTransfer(transfers, step, kind, face, signed);
                    }
                }
                List<NodeStep> current = history.subList(history.size() - account.size(), history.size());
                balances.add(balance(step, account, before, after, current, transfers.subList(firstTransfer, transfers.size())));
                finalNodes.clear(); finalNodes.putAll(after);
            }
            StepBalance total = totalBalance(initial, finalNodes, history, balances);
            if (evaluation.elapsed() > limits.maximumElapsedMillis()) throw new Halt(UnknownReason.TIME_EXHAUSTED, "Fixed global elapsed-time allowance exhausted");
            return new Result(Status.COMPLETE, UnknownReason.NONE, "Executed fixed global fluvial history; no lake/ice/native approval; " + evaluation.diagnostics(),
                    parentFingerprint, recipe.fingerprint(), initial, finalNodes, history, transfers, balances, total.solid(), total.water(), evaluation.manifest());
        } catch (Halt halt) {
            return unknown(halt.reason, halt.getMessage(), evaluation);
        } catch (IllegalArgumentException | IllegalStateException | NullPointerException | ArithmeticException invalid) {
            return unknown(UnknownReason.INVALID_SOURCE, invalid.getMessage(), evaluation);
        }
    }
    private Result unknown(UnknownReason reason, String detail, Evaluation evaluation) {
        return new Result(Status.UNKNOWN, reason, detail + "; " + evaluation.diagnostics(), parentFingerprint, recipe.fingerprint(), Map.of(), Map.of(), List.of(), List.of(), List.of(), null, null, evaluation.manifest());
    }
    private double faceVolume(Evaluation e, int t, TransferKind kind, NodeKey donor) {
        return kind == TransferKind.STREAM_SOLID ? ((Pass) e.evaluate(new Key(t, Op.PASS, donor), DemandRole.FACE_RECEIPT)).outgoing()
                : (Double) e.evaluate(new Key(t, Op.Q2, donor), DemandRole.FACE_RECEIPT) * steps.get(t).durationYears() * SECONDS_PER_YEAR;
    }
    private void addTransfer(List<FaceTransfer> transfers, Step step, TransferKind kind, FaceKey face, double signed) {
        calculated(signed); if (signed == 0) return;
        String id = NaturalDigests.digest(VERSION, parentFingerprint, recipe.fingerprint(), step.epochId(), Integer.toString(step.index()), kind.name(), face.id());
        transfers.add(new FaceTransfer(id, parentFingerprint, recipe.fingerprint(), step.epochId(), step.index(), kind, face, signed));
    }
    private StepBalance balance(Step step, Set<NodeKey> account, Map<NodeKey, NodeState> before, Map<NodeKey, NodeState> after,
                                List<NodeStep> history, List<FaceTransfer> transfers) {
        double initial = 0, sediment = 0, detached = 0, entrained = 0, deposited = 0, rain = 0, nonRunoff = 0, water0 = 0, water1 = 0;
        for (NodeStep h : history) {
            initial += before.get(h.key()).sedimentSolidCubicMetres(); sediment += after.get(h.key()).sedimentSolidCubicMetres();
            water0 += before.get(h.key()).storedWaterCubicMetres(); water1 += after.get(h.key()).storedWaterCubicMetres();
            detached += h.detachedBedrockCubicMetres(); entrained += h.entrainedSedimentCubicMetres(); deposited += h.depositedSolidCubicMetres();
            rain += h.rainfallCubicMetres(); nonRunoff += h.nonRunoffCubicMetres();
        }
        double imported = 0, exported = 0, waterIn = 0, waterOut = 0;
        for (FaceTransfer transfer : transfers) {
            boolean from = account.contains(transfer.from()), to = account.contains(transfer.to());
            if (from == to) continue;
            if (transfer.kind() == TransferKind.ROUTED_WATER) { if (to) waterIn += transfer.cubicMetres(); else waterOut += transfer.cubicMetres(); }
            else { if (to) imported += transfer.cubicMetres(); else exported += transfer.cubicMetres(); }
        }
        SolidBalance solid = new SolidBalance(initial, detached, imported, sediment, exported, entrained, deposited, initial + detached + imported - sediment - exported);
        WaterBalance water = new WaterBalance(water0, rain, waterIn, nonRunoff, water1, waterOut, water0 + rain + waterIn - nonRunoff - water1 - waterOut);
        validateBalance(solid, water); return new StepBalance(step, solid, water);
    }
    private StepBalance totalBalance(Map<NodeKey, NodeState> initial, Map<NodeKey, NodeState> finalNodes,
                                     List<NodeStep> history, List<StepBalance> balances) {
        double s0 = 0, s1 = 0, w0 = 0, w1 = 0, detached = 0, entrained = 0, deposited = 0, rain = 0, nonRunoff = 0, imported = 0, exported = 0, wi = 0, wo = 0;
        for (NodeState n : initial.values()) { s0 += n.sedimentSolidCubicMetres(); w0 += n.storedWaterCubicMetres(); }
        for (NodeState n : finalNodes.values()) { s1 += n.sedimentSolidCubicMetres(); w1 += n.storedWaterCubicMetres(); }
        for (NodeStep n : history) { detached += n.detachedBedrockCubicMetres(); entrained += n.entrainedSedimentCubicMetres(); deposited += n.depositedSolidCubicMetres(); rain += n.rainfallCubicMetres(); nonRunoff += n.nonRunoffCubicMetres(); }
        for (StepBalance b : balances) { imported += b.solid().importedCubicMetres(); exported += b.solid().exportedCubicMetres(); wi += b.water().importedCubicMetres(); wo += b.water().exportedCubicMetres(); }
        SolidBalance solid = new SolidBalance(s0, detached, imported, s1, exported, entrained, deposited, s0 + detached + imported - s1 - exported);
        WaterBalance water = new WaterBalance(w0, rain, wi, nonRunoff, w1, wo, w0 + rain + wi - nonRunoff - w1 - wo);
        validateBalance(solid, water); return new StepBalance(steps.get(steps.size() - 1), solid, water);
    }
    private void validateBalance(SolidBalance solid, WaterBalance water) {
        calculated(solid.residualCubicMetres(), water.residualCubicMetres());
        double solidScale = Math.max(solid.initialSedimentCubicMetres() + solid.detachedBedrockCubicMetres() + solid.importedCubicMetres(), solid.finalSedimentCubicMetres() + solid.exportedCubicMetres());
        double waterScale = water.initialStoredCubicMetres() + water.rainfallCubicMetres() + water.importedCubicMetres();
        if (Math.abs(solid.residualCubicMetres()) > 1e-8 + recipe.relativeBalanceTolerance() * Math.max(1, solidScale)
                || Math.abs(water.residualCubicMetres()) > 1e-8 + recipe.relativeBalanceTolerance() * Math.max(1, waterScale))
            throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Executed global node/face inventories do not close");
    }
    private double area() { return (double) recipe.spacingMetres() * recipe.spacingMetres(); }
    private static String localReceiptId(String parent, String recipe, String epoch, int step, NodeKey node, LocalProcess kind) {
        return NaturalDigests.digest(VERSION, "executed-local-step", parent, recipe, epoch, Integer.toString(step), node.id(), kind.name());
    }
    private static Key previous(int t, NodeKey n) { return t == 0 ? new Key(-1, Op.INITIAL, n) : new Key(t - 1, Op.FINAL, n); }
    private static boolean isDiffusionFace(Op op) { return op == Op.DIFFUSION_X || op == Op.DIFFUSION_Z; }
    private static Key diffusionKey(int t, FaceKey face) {
        return new Key(t, face.first().x() == face.second().x() ? Op.DIFFUSION_Z : Op.DIFFUSION_X, face.first());
    }
    private static FaceKey diffusionFace(Key key) {
        NodeKey first = key.node();
        return new FaceKey(first, key.op() == Op.DIFFUSION_X ? new NodeKey(Math.addExact(first.x(), 1), first.z())
                : new NodeKey(first.x(), Math.addExact(first.z(), 1)));
    }
    private static boolean isDischarge(Op op) { return op == Op.Q0 || op == Op.Q1 || op == Op.Q2; }
    private static Op route(Op op) { return switch (op) { case Q0 -> Op.ROUTE0; case Q1 -> Op.ROUTE1; case Q2 -> Op.ROUTE2; default -> throw new IllegalArgumentException("Not a discharge stage"); }; }
    private static Op geometry(Op op) { return switch (op) { case ROUTE0 -> Op.DIFFUSED; case ROUTE1 -> Op.CUT; case ROUTE2 -> Op.FINAL; default -> throw new IllegalArgumentException("Not a route stage"); }; }
    private static double nonnegative(double value) { if (value >= 0) return value; if (value >= -1e-10) return 0; throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Negative solid inventory beyond roundoff"); }
    private static void envelope(double rock, double surface) {
        TallWorldSpec world = TallWorldSpec.scientificBareRock();
        if (rock < world.naturalMinY() || surface > world.naturalMaxY()) throw new Halt(UnknownReason.ENVELOPE_EXCEEDED, "Executed global surface outside fixed scientific envelope");
    }
    private static void calculated(double... values) { for (double v : values) if (!Double.isFinite(v)) throw new Halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Nonfinite executed global quantity"); }
    private static void finite(double... values) { for (double v : values) if (!Double.isFinite(v)) throw new IllegalArgumentException("Nonfinite global recipe input"); }
    private static void text(String value) { if (value == null || value.isBlank()) throw new IllegalArgumentException("Missing global physical identity"); }
}
