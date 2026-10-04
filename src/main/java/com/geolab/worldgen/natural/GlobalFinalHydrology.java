package com.geolab.worldgen.natural;

import com.geolab.worldgen.metre.StagedMetrePatch;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

/** A final standing-water analysis of one genuinely executed global account B.
 * The centre triangulation is geometric support O_B, not the square control
 * volumes that own stocks. All wet stocks need their complete basis support.
 * An observation R only clips the already solved lakes. Missing exterior
 * support is an open question, never a rectangular wall or an invented outlet.
 * No sparse execution result, new water source or publication authority is
 * manufactured by this adapter. */
public final class GlobalFinalHydrology {
    public static final String VERSION = "global-final-finite-standing-water-v1";
    private GlobalFinalHydrology() {}

    public record Limits(int maximumAccountingNodes, int maximumTriangles,
                         long maximumLogicalWork, int maximumHeadIterations,
                         double relativeVolumeTolerance, double maximumHeadMetres,
                         long maximumObservationLogicalWork) {
        public Limits {
            finite(relativeVolumeTolerance, maximumHeadMetres);
            if (maximumAccountingNodes < 4 || maximumTriangles < 2 || maximumLogicalWork < 1
                    || maximumHeadIterations < 1 || maximumHeadIterations > 256
                    || relativeVolumeTolerance <= 0 || relativeVolumeTolerance > 1e-6
                    || maximumHeadMetres < -1500 || maximumHeadMetres > 6143
                    || maximumObservationLogicalWork < 1)
                throw new IllegalArgumentException("Invalid fixed global final-water allowance");
        }
        public static Limits conservative() {
            return new Limits(65_536, 131_072, 12_000_000, 96, 1e-10, 6143, 2_000_000);
        }
    }
    public enum Status { COMPLETE, UNKNOWN }
    public enum UnknownReason {
        NONE, INCOMPLETE_HISTORY, RECIPE_MISMATCH, INVALID_HISTORY, MISSING_GEOMETRY,
        INCOMPLETE_STOCK_SUPPORT, EXTERIOR_UNRESOLVED, ROUTING_AMBIGUOUS,
        WORK_EXHAUSTED, HEAD_UNRESOLVED, NONFINITE_OR_UNBALANCED
    }
    public record Point(double xMetres, double zMetres, double bedYMetres) {
        public Point { finite(xMetres, zMetres, bedYMetres); }
    }
    public record Focus(GlobalNaturalHistory.NodeKey node, double xMetres,
                        double zMetres, double bedYMetres) {}
    public record WetTriangle(String triangleId, String lakeId, double surfaceYMetres,
                              List<Point> shorelinePolygon, double waterCubicMetres) {
        public WetTriangle { shorelinePolygon = List.copyOf(shorelinePolygon); }
    }
    /** This witness binds real final geometry and an inventory owner. It is
     * finite continuous evidence, not a native-water or publication permit. */
    public record BasinWitness(String historyFingerprint, String finalGeometryFingerprint,
                               double firstUnsupportedExteriorYMetres, boolean wetFootprintContained) {}
    public record Lake(String id, Focus focus, double surfaceYMetres, double waterCubicMetres,
                       double nextSaddleYMetres, List<String> triangleIds, BasinWitness witness) {
        public Lake { triangleIds = List.copyOf(triangleIds); }
    }
    public record Ledger(String ownerHistoryFingerprint, double executedFinalStoredCubicMetres,
                         double continuousLakeStorageCubicMetres, double finalExportCubicMetres,
                         double residualCubicMetres) {}
    public record Domains(int accountingNodes, double accountingAreaSquareMetres,
                          double geometricSupportAreaSquareMetres,
                          Map<GlobalNaturalHistory.NodeKey, Double> representedBasisAreasSquareMetres,
                          Map<GlobalNaturalHistory.NodeKey, Double> outsideGeometricSupportAreasSquareMetres) {
        public Domains {
            representedBasisAreasSquareMetres = immutable(representedBasisAreasSquareMetres);
            outsideGeometricSupportAreasSquareMetres = immutable(outsideGeometricSupportAreasSquareMetres);
        }
    }
    public record WaterColumn(double xMetres, double zMetres, double bedYMetres,
                              Optional<String> lakeId, Optional<Double> surfaceYMetres) {
        public double depthMetres() { return surfaceYMetres.map(h -> Math.max(0, h - bedYMetres)).orElse(0.0); }
    }

    /** Read-only R view. Its lake volume need not equal the history stock whose
     * original basis lies in R: equilibration can redistribute that stock. */
    public static final class Observation {
        private final Result owner;
        private final GlobalHistoryObservation history;
        private final List<WetTriangle> triangles;
        private final double lakeVolume;
        private final long logicalWork;
        private final String fingerprint;
        private Observation(Result owner, GlobalHistoryObservation history, List<WetTriangle> triangles,
                            double lakeVolume, long logicalWork) {
            this.owner = owner; this.history = history; this.triangles = List.copyOf(triangles);
            this.lakeVolume = lakeVolume; this.logicalWork = logicalWork;
            fingerprint = NaturalDigests.digest(VERSION, owner.fingerprint(), history.fingerprint(),
                    this.triangles.toString(), Double.toHexString(lakeVolume), Long.toString(logicalWork));
        }
        public StagedMetrePatch.Bounds requested() { return history.requested(); }
        public String fingerprint() { return fingerprint; }
        public String ownerHistoryFingerprint() { return owner.historyFingerprint(); }
        public Ledger parentLedger() { return owner.ledger(); }
        public double requestedLakeWaterCubicMetres() { return lakeVolume; }
        public double complementaryLakeWaterCubicMetres() { return owner.ledger().continuousLakeStorageCubicMetres() - lakeVolume; }
        public double requestedExecutedStoredWaterCubicMetres() { return history.requestedAccount().after().storedWaterCubicMetres(); }
        public List<WetTriangle> wetTriangles() { return triangles; }
        public long logicalWork() { return logicalWork; }
        public boolean ownsAdditionalWater() { return false; }
        public WaterColumn sample(double x, double z) {
            var b = requested();
            if (x < b.minX() || z < b.minZ() || x >= (long) b.minX() + b.width() || z >= (long) b.minZ() + b.depth())
                throw new IllegalArgumentException("Coordinate outside requested final-water observation");
            return owner.sample(x, z);
        }
    }

    public static final class Result {
        private final Status status;
        private final UnknownReason reason;
        private final String detail, parentFingerprint, historyFingerprint, recipeFingerprint, fingerprint;
        private final long logicalWork;
        private final Limits limits;
        private final List<Lake> lakes;
        private final List<WetTriangle> triangles;
        private final Map<String, WetTriangle> wetByTriangle;
        private final SparseHistoryReconstruction.FrozenField field;
        private final Domains domains;
        private final Ledger ledger;
        private Result(GlobalNaturalHistory.Result history, Limits limits, Work work, Status status,
                       UnknownReason reason, String detail, SparseHistoryReconstruction.FrozenField field,
                       Domains domains, Ledger ledger, List<Lake> lakes, List<WetTriangle> triangles) {
            this.status = status; this.reason = reason; this.detail = detail; this.limits = limits;
            parentFingerprint = history.parentFingerprint(); historyFingerprint = history.fingerprint();
            recipeFingerprint = history.recipeFingerprint(); logicalWork = work.used;
            this.field = field; this.domains = domains; this.ledger = ledger;
            this.lakes = List.copyOf(lakes); this.triangles = List.copyOf(triangles);
            var byId = new TreeMap<String, WetTriangle>();
            for (var triangle : triangles) if (byId.putIfAbsent(triangle.triangleId(), triangle) != null)
                throw new IllegalStateException("Overlapping positive-volume final pools");
            wetByTriangle = Collections.unmodifiableMap(byId);
            fingerprint = NaturalDigests.digest(VERSION, parentFingerprint, historyFingerprint, recipeFingerprint,
                    limits.toString(), status.name(), reason.name(), detail, field == null ? "" : field.fingerprint(),
                    String.valueOf(domains), String.valueOf(ledger), this.lakes.toString(), this.triangles.toString(), Long.toString(logicalWork));
        }
        public Status status() { return status; }
        public UnknownReason reason() { return reason; }
        public String detail() { return detail; }
        public String parentFingerprint() { return parentFingerprint; }
        public String historyFingerprint() { return historyFingerprint; }
        public String recipeFingerprint() { return recipeFingerprint; }
        public String fingerprint() { return fingerprint; }
        public long logicalWork() { return logicalWork; }
        public String finalGeometryFingerprint() { requireComplete(); return field.fingerprint(); }
        public SparseHistoryReconstruction.FrozenField finalField() { requireComplete(); return field; }
        public List<Lake> lakes() { requireComplete(); return lakes; }
        public List<WetTriangle> wetTriangles() { requireComplete(); return triangles; }
        public Domains domains() { requireComplete(); return domains; }
        public Ledger ledger() { requireComplete(); return ledger; }
        public boolean publicationAuthorized() { return false; }
        public boolean nativeWaterAuthorized() { return false; }
        public boolean streamDischargeJustified() { return false; }
        public void requireComplete() {
            if (status != Status.COMPLETE) throw new IllegalStateException("UNKNOWN global final water: " + reason + ": " + detail);
        }
        public WaterColumn sample(double x, double z) {
            requireComplete(); var bed = field.sample(x, z); var water = wetByTriangle.get(bed.triangleId());
            boolean wet = water != null && bed.surfaceYMetres() < water.surfaceYMetres();
            return new WaterColumn(x, z, bed.surfaceYMetres(), wet ? Optional.of(water.lakeId()) : Optional.empty(),
                    wet ? Optional.of(water.surfaceYMetres()) : Optional.empty());
        }
        public Observation observe(GlobalHistoryObservation observation) {
            requireComplete(); Objects.requireNonNull(observation);
            if (!historyFingerprint.equals(observation.historyFingerprint()) || !parentFingerprint.equals(observation.parentFingerprint())
                    || !recipeFingerprint.equals(observation.recipeFingerprint()))
                throw new IllegalArgumentException("Observation does not reference this exact executed account B");
            var work = new Work(limits.maximumObservationLogicalWork());
            try {
                work.consume((long) field.triangles().size() + observation.finalField().triangles().size());
                var support = new TreeMap<String, SparseHistoryReconstruction.Triangle>();
                for (var triangle : field.triangles()) support.put(triangle.id(), triangle);
                for (var triangle : observation.finalField().triangles()) if (!triangle.equals(support.get(triangle.id())))
                    throw new IllegalArgumentException("Observation geometry is not part of the accounted final basin support");
                var b = observation.requested();
                // This structured integral proves coverage without extrapolating to R's edges.
                field.integratedNodeAreas(b.minX(), b.minZ(), (long) b.minX() + b.width(), (long) b.minZ() + b.depth());
                var clipped = new ArrayList<WetTriangle>(); double sum = 0;
                for (var triangle : triangles) {
                    work.consume(1); var polygon = clipRectangle(triangle.shorelinePolygon(), b);
                    double volume = polygonVolume(polygon, triangle.surfaceYMetres());
                    if (volume > 0) {
                        sum += volume; clipped.add(new WetTriangle(triangle.triangleId(), triangle.lakeId(), triangle.surfaceYMetres(), polygon, volume));
                    }
                }
                finite(sum);
                if (sum > ledger.continuousLakeStorageCubicMetres() + volumeTolerance(limits, ledger.executedFinalStoredCubicMetres()))
                    throw new IllegalArgumentException("Observation duplicates parent lake storage");
                return new Observation(this, observation, clipped, sum, work.used);
            } catch (Halt halted) {
                throw new IllegalArgumentException("Final-water observation work allowance exhausted", halted);
            }
        }
    }

    public static Result solve(GlobalNaturalHistory.Result history, GlobalNaturalHistory.Recipe recipe, Limits limits) {
        Objects.requireNonNull(history); Objects.requireNonNull(recipe); Objects.requireNonNull(limits);
        var work = new Work(limits.maximumLogicalWork());
        try {
            work.consume(1);
            if (history.status() != GlobalNaturalHistory.Status.COMPLETE)
                throw halt(UnknownReason.INCOMPLETE_HISTORY, history.reason() + ": " + history.detail());
            if (!history.recipeFingerprint().equals(recipe.fingerprint()))
                throw halt(UnknownReason.RECIPE_MISMATCH, "Recipe differs from genuinely executed global history");
            return new Solver(history, recipe, limits, work).run();
        } catch (Halt halted) {
            return unknown(history, limits, work, halted.reason, halted.getMessage());
        } catch (IllegalArgumentException | IllegalStateException | ArithmeticException invalid) {
            return unknown(history, limits, work, UnknownReason.NONFINITE_OR_UNBALANCED, invalid.getMessage());
        }
    }
    public static Result solve(GlobalNaturalHistory.Result history, GlobalNaturalHistory.Recipe recipe) {
        return solve(history, recipe, Limits.conservative());
    }

    private record Edge(int a, int b) implements Comparable<Edge> {
        Edge { if (a > b) { int swap = a; a = b; b = swap; } }
        @Override public int compareTo(Edge other) { int c = Integer.compare(a, other.a); return c == 0 ? Integer.compare(b, other.b) : c; }
    }
    private record Triangle(String id, int a, int b, int c) {}
    private static final class Basin {
        final int ordinal;
        final Focus focus;
        final double birth;
        final List<Basin> children;
        final List<Integer> ownTriangles = new ArrayList<>();
        final List<Double> exteriorHeads = new ArrayList<>();
        Basin parent;
        int[] triangles;
        double stock, escapeWithin = Double.POSITIVE_INFINITY;
        State state;
        Basin(int ordinal, Focus focus, double birth, List<Basin> children) {
            this.ordinal = ordinal; this.focus = focus; this.birth = birth; this.children = List.copyOf(children);
            children.forEach(child -> child.parent = this);
        }
    }
    private record Pool(Basin basin, double head, double volume, double nextSaddle) {}
    private record State(List<Pool> pools, double overflow) {
        State { pools = List.copyOf(pools); }
        double stored() { double sum = 0; for (var pool : pools) sum += pool.volume; return sum; }
    }
    private static final class Work {
        final long limit; long used;
        Work(long limit) { this.limit = limit; }
        void consume(long count) {
            if (count < 0 || count > limit - used) throw halt(UnknownReason.WORK_EXHAUSTED, "Fixed final-water logical allowance exhausted");
            used += count;
        }
    }
    private static final class Halt extends RuntimeException {
        private static final long serialVersionUID = 1L;
        final UnknownReason reason;
        Halt(UnknownReason reason, String detail) { super(detail); this.reason = reason; }
    }
    private static Halt halt(UnknownReason reason, String detail) { return new Halt(reason, detail); }
    private static Result unknown(GlobalNaturalHistory.Result history, Limits limits, Work work, UnknownReason reason, String detail) {
        return new Result(history, limits, work, Status.UNKNOWN, reason, detail, null, null, null, List.of(), List.of());
    }

    private static final class Solver {
        final GlobalNaturalHistory.Result history;
        final GlobalNaturalHistory.Recipe recipe;
        final Limits limits;
        final Work work;
        final List<GlobalNaturalHistory.NodeState> vertices;
        final Map<GlobalNaturalHistory.NodeKey, Integer> indices = new TreeMap<>();
        final List<Triangle> triangles = new ArrayList<>();
        final List<SparseHistoryReconstruction.Triangle> fieldTriangles = new ArrayList<>();
        final Map<Edge, List<Integer>> edgeTriangles = new TreeMap<>();
        final List<List<Integer>> neighbours = new ArrayList<>();
        final List<Basin> basins = new ArrayList<>();
        final Map<GlobalNaturalHistory.NodeKey, Double> basisAreas = new TreeMap<>();
        Basin[] owner;
        Domains domains;
        SparseHistoryReconstruction.FrozenField field;
        double input, tolerance;
        Solver(GlobalNaturalHistory.Result history, GlobalNaturalHistory.Recipe recipe, Limits limits, Work work) {
            this.history = history; this.recipe = recipe; this.limits = limits; this.work = work;
            if (history.accountDomain().size() > limits.maximumAccountingNodes())
                throw halt(UnknownReason.WORK_EXHAUSTED, "Account B exceeds fixed final-water node allowance");
            vertices = List.copyOf(history.finalNodes().values());
        }
        Result run() {
            validateHistory(); geometry(); topology(); inventory(); exterior();
            var roots = new ArrayList<Basin>();
            for (Basin basin : basins) {
                var indices = new TreeSet<Integer>(basin.ownTriangles);
                for (Basin child : basin.children) {
                    for (int t : child.triangles) { work.consume(1); indices.add(t); }
                    basin.escapeWithin = Math.min(basin.escapeWithin, Math.max(basin.birth, child.escapeWithin));
                }
                for (double head : basin.exteriorHeads) basin.escapeWithin = Math.min(basin.escapeWithin, Math.max(basin.birth, head));
                work.consume(indices.size()); basin.triangles = indices.stream().mapToInt(Integer::intValue).toArray();
                basin.state = solveBasin(basin);
                if (basin.parent == null) {
                    if (basin.state.overflow > tolerance)
                        throw halt(UnknownReason.EXTERIOR_UNRESOLVED, "Final finite water exceeds its proved basin support");
                    roots.add(basin);
                }
            }
            var lakes = new ArrayList<Lake>(); var wet = new ArrayList<WetTriangle>(); double stored = 0;
            for (Basin root : roots) for (Pool pool : root.state.pools) {
                if (pool.volume <= 0) continue;
                String id = "global/lake/" + NaturalDigests.digest(VERSION, history.fingerprint(), pool.basin.focus.toString());
                var ids = new ArrayList<String>(); double volume = 0;
                for (int t : pool.basin.triangles) {
                    work.consume(1); var triangle = triangles.get(t); var polygon = wetPolygon(triangle, pool.head);
                    double v = polygonVolume(polygon, pool.head);
                    if (v > 0) { ids.add(triangle.id); volume += v; wet.add(new WetTriangle(triangle.id, id, pool.head, polygon, v)); }
                }
                double escape = escapeHead(pool.basin);
                if (pool.head > escape)
                    throw halt(UnknownReason.EXTERIOR_UNRESOLVED, "Positive-volume lake crosses unexecuted exterior support");
                stored += volume;
                lakes.add(new Lake(id, pool.basin.focus, pool.head, volume, pool.nextSaddle, ids,
                        new BasinWitness(history.fingerprint(), field.fingerprint(), escape, true)));
            }
            lakes.sort(Comparator.comparing(Lake::id)); wet.sort(Comparator.comparing(WetTriangle::triangleId));
            finite(stored); double residual = input - stored;
            if (Math.abs(residual) > volumeTolerance(limits, input))
                throw halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Continuous lakes do not close the sole executed B inventory: " + residual);
            return new Result(history, limits, work, Status.COMPLETE, UnknownReason.NONE,
                    "Finite final inner basins proved from global history; no exterior export or native/world authority",
                    field, domains, new Ledger(history.fingerprint(), input, stored, 0, residual), lakes, wet);
        }
        private void validateHistory() {
            var account = history.accountDomain();
            if (!account.equals(history.initialNodes().keySet()) || account.isEmpty())
                throw halt(UnknownReason.INVALID_HISTORY, "Executed initial/final account B differs");
            var steps = recipe.steps();
            if (history.history().size() != (long) account.size() * steps.size() || history.balances().size() != steps.size())
                throw halt(UnknownReason.INVALID_HISTORY, "Executed chronology is incomplete");
            work.consume((long) history.history().size() + history.initialNodes().size() + history.finalNodes().size() + steps.size());
            var previous = new TreeMap<>(history.initialNodes());
            var seen = new ArrayList<Set<GlobalNaturalHistory.NodeKey>>();
            for (int i = 0; i < steps.size(); i++) seen.add(new TreeSet<>());
            for (var step : history.history()) {
                int t = step.step().index();
                if (t < 0 || t >= steps.size() || !step.step().equals(steps.get(t)) || !seen.get(t).add(step.key())
                        || !step.before().equals(previous.get(step.key())) || !account.contains(step.key()))
                    throw halt(UnknownReason.INVALID_HISTORY, "Chronology replay, reordering or foreign node");
                previous.put(step.key(), step.after());
            }
            for (int t = 0; t < steps.size(); t++) if (!seen.get(t).equals(account) || !history.balances().get(t).step().equals(steps.get(t)))
                throw halt(UnknownReason.INVALID_HISTORY, "Chronology omits an executed stock owner or epoch");
            if (!previous.equals(history.finalNodes())) throw halt(UnknownReason.INVALID_HISTORY, "Chronology final state differs");
            double area = (double) recipe.spacingMetres() * recipe.spacingMetres();
            for (var state : vertices) {
                finite(state.xMetres(), state.zMetres(), state.areaSquareMetres(), state.bedrockYMetres(),
                        state.sedimentSolidCubicMetres(), state.porosity(), state.storedWaterCubicMetres(), state.surfaceYMetres());
                if (state.xMetres() != state.key().xMetres(recipe.spacingMetres()) || state.zMetres() != state.key().zMetres(recipe.spacingMetres())
                        || state.areaSquareMetres() != area || state.sedimentSolidCubicMetres() < 0
                        || state.porosity() < 0 || state.porosity() >= 1 || state.storedWaterCubicMetres() < 0)
                    throw halt(UnknownReason.INVALID_HISTORY, "Noncanonical executed square control volume");
            }
        }
        private void geometry() {
            work.consume((long) vertices.size() * logWork(vertices.size()));
            for (int i = 0; i < vertices.size(); i++) { indices.put(vertices.get(i).key(), i); neighbours.add(new ArrayList<>()); }
            double basis = (double) recipe.spacingMetres() * recipe.spacingMetres() / 6;
            for (var entry : indices.entrySet()) {
                work.consume(1); var sw = entry.getKey();
                if (sw.x() == Long.MAX_VALUE || sw.z() == Long.MAX_VALUE) continue;
                var se = new GlobalNaturalHistory.NodeKey(sw.x() + 1, sw.z());
                var ne = new GlobalNaturalHistory.NodeKey(sw.x() + 1, sw.z() + 1);
                var nw = new GlobalNaturalHistory.NodeKey(sw.x(), sw.z() + 1);
                if (!indices.containsKey(se) || !indices.containsKey(ne) || !indices.containsKey(nw)) continue;
                addTriangle("global/triangle/" + sw.x() + "/" + sw.z() + "/0", sw, se, ne, basis);
                addTriangle("global/triangle/" + sw.x() + "/" + sw.z() + "/1", sw, ne, nw, basis);
            }
            if (triangles.isEmpty()) throw halt(UnknownReason.MISSING_GEOMETRY, "Account B contains no complete final geometric tile");
            for (var entry : edgeTriangles.entrySet()) {
                work.consume(1); var edge = entry.getKey();
                if (entry.getValue().size() > 2) throw halt(UnknownReason.INVALID_HISTORY, "Nonmanifold final global support");
                neighbours.get(edge.a).add(edge.b); neighbours.get(edge.b).add(edge.a);
            }
            double area = (double) recipe.spacingMetres() * recipe.spacingMetres(), represented = 0;
            var outside = new TreeMap<GlobalNaturalHistory.NodeKey, Double>();
            for (var state : vertices) {
                double support = basisAreas.getOrDefault(state.key(), 0.0);
                if (support > area + 1e-9 * area) throw halt(UnknownReason.INVALID_HISTORY, "Duplicated global basis area");
                support = Math.min(support, area); represented += support; basisAreas.put(state.key(), support);
                outside.put(state.key(), Math.max(0, area - support));
            }
            domains = new Domains(vertices.size(), area * vertices.size(), represented, basisAreas, outside);
            work.consume((long) fieldTriangles.size() * logWork(fieldTriangles.size()) + vertices.size());
            field = SparseHistoryReconstruction.globalObservationField(history, recipe, fieldTriangles, true);
        }
        private void addTriangle(String id, GlobalNaturalHistory.NodeKey a, GlobalNaturalHistory.NodeKey b,
                                 GlobalNaturalHistory.NodeKey c, double basis) {
            work.consume(4);
            if (triangles.size() >= limits.maximumTriangles()) throw halt(UnknownReason.WORK_EXHAUSTED, "Final global triangle allowance exhausted");
            var t = new Triangle(id, indices.get(a), indices.get(b), indices.get(c));
            if (!(cross(point(t.a), point(t.b), point(t.c)) > 0))
                throw halt(UnknownReason.MISSING_GEOMETRY, "Final grid triangle has unrepresentable physical area");
            int index = triangles.size(); triangles.add(t); fieldTriangles.add(new SparseHistoryReconstruction.Triangle(id, a.id(), b.id(), c.id()));
            for (var key : List.of(a, b, c)) basisAreas.merge(key, basis, Double::sum);
            for (var edge : List.of(new Edge(t.a, t.b), new Edge(t.b, t.c), new Edge(t.c, t.a)))
                edgeTriangles.computeIfAbsent(edge, unused -> new ArrayList<>()).add(index);
        }
        private Comparator<Integer> order() {
            return Comparator.comparingDouble((Integer i) -> vertices.get(i).surfaceYMetres()).thenComparing(i -> vertices.get(i).key());
        }
        private Focus focus(int i) {
            var v = vertices.get(i); return new Focus(v.key(), v.xMetres(), v.zMetres(), v.surfaceYMetres());
        }
        private void topology() {
            Integer[] sorted = indices.values().stream().filter(i -> !neighbours.get(i).isEmpty()).toArray(Integer[]::new);
            work.consume((long) sorted.length * logWork(sorted.length)); Arrays.sort(sorted, order());
            owner = new Basin[vertices.size()]; int[] union = new int[vertices.size()]; Arrays.fill(union, -1);
            Basin[] active = new Basin[vertices.size()];
            for (int start = 0; start < sorted.length;) {
                int end = start + 1; double height = vertices.get(sorted[start]).surfaceYMetres();
                while (end < sorted.length && Double.compare(vertices.get(sorted[end]).surfaceYMetres(), height) == 0) end++;
                var previous = new TreeMap<Integer, List<Basin>>();
                for (int at = start; at < end; at++) {
                    int i = sorted[at]; var old = new ArrayList<Basin>();
                    for (int n : neighbours.get(i)) { work.consume(1); if (union[n] >= 0) old.add(active[find(union, n)]); }
                    previous.put(i, old);
                }
                for (int at = start; at < end; at++) union[sorted[at]] = sorted[at];
                for (int at = start; at < end; at++) for (int n : neighbours.get(sorted[at])) {
                    work.consume(1); if (union[n] >= 0) join(union, sorted[at], n);
                }
                var groups = new TreeMap<Integer, List<Integer>>();
                for (int at = start; at < end; at++) groups.computeIfAbsent(find(union, sorted[at]), unused -> new ArrayList<>()).add(sorted[at]);
                for (var group : groups.entrySet()) {
                    work.consume(1); var children = new TreeMap<Integer, Basin>();
                    for (int i : group.getValue()) for (Basin basin : previous.get(i)) children.put(basin.ordinal, basin);
                    Basin basin;
                    if (children.size() == 1) basin = children.firstEntry().getValue();
                    else {
                        Focus minimum = focus(group.getValue().stream().min(order()).orElseThrow());
                        if (!children.isEmpty()) minimum = children.values().stream().map(b -> b.focus)
                                .min(Comparator.comparingDouble(Focus::bedYMetres).thenComparing(Focus::node)).orElseThrow();
                        basin = new Basin(basins.size(), minimum, height, List.copyOf(children.values())); basins.add(basin);
                    }
                    active[group.getKey()] = basin; for (int i : group.getValue()) owner[i] = basin;
                }
                start = end;
            }
            for (int i = 0; i < triangles.size(); i++) {
                work.consume(1); var t = triangles.get(i); int low = List.of(t.a, t.b, t.c).stream().min(order()).orElseThrow();
                owner[low].ownTriangles.add(i);
            }
        }
        private void inventory() {
            for (int i = 0; i < vertices.size(); i++) {
                work.consume(1); var v = vertices.get(i); double volume = v.storedWaterCubicMetres(); input += volume;
                if (volume == 0) continue;
                if (Math.abs(basisAreas.get(v.key()) - v.areaSquareMetres()) > 1e-9 * v.areaSquareMetres())
                    throw halt(UnknownReason.INCOMPLETE_STOCK_SUPPORT, "Wet B control volume lacks full final geometric basis: " + v.key().id());
                Basin basin = owner[i];
                if (basin == null) throw halt(UnknownReason.INCOMPLETE_STOCK_SUPPORT, "Wet B owner has no final geometric support");
                if (!basin.children.isEmpty()) throw halt(UnknownReason.ROUTING_AMBIGUOUS,
                        "Parked historical water can reach multiple final basins at " + v.key().id());
                basin.stock += volume; finite(basin.stock);
            }
            finite(input);
            if (!near(input, history.waterBalance().finalStoredCubicMetres(), recipe.relativeBalanceTolerance()))
                throw halt(UnknownReason.INVALID_HISTORY, "Final B stocks differ from genuine executed water ledger");
            tolerance = volumeTolerance(limits, input) / Math.max(8, basins.size() * 8.0);
        }
        private void exterior() {
            for (var entry : edgeTriangles.entrySet()) {
                if (entry.getValue().size() != 1) continue;
                work.consume(1); var edge = entry.getKey(); int low = order().compare(edge.a, edge.b) <= 0 ? edge.a : edge.b;
                double head = vertices.get(low).surfaceYMetres(); Basin basin = owner[low];
                while (basin.parent != null && basin.parent.birth <= head) { work.consume(1); basin = basin.parent; }
                basin.exteriorHeads.add(head);
            }
        }
        private State solveBasin(Basin basin) {
            work.consume(1); double target = basin.parent == null ? limits.maximumHeadMetres() : Math.min(limits.maximumHeadMetres(), basin.parent.birth);
            if (basin.birth > target) throw halt(UnknownReason.EXTERIOR_UNRESOLVED, "Final basin activation exceeds fixed supported head envelope");
            if (basin.children.isEmpty()) return fill(basin, basin.stock, target);
            double overflow = 0, need = 0; var needy = new ArrayList<Basin>();
            for (Basin child : basin.children) {
                work.consume(1); overflow += child.state.overflow;
                double missing = volume(child, basin.birth) - child.state.stored();
                if (missing > tolerance) { need += missing; needy.add(child); }
            }
            if (overflow + tolerance >= need) {
                double stock = Math.max(0, overflow - need);
                for (Basin child : basin.children) stock += volume(child, basin.birth);
                return fill(basin, stock, target);
            }
            if (overflow > tolerance) {
                if (needy.size() != 1 || needy.getFirst().state.pools.size() != 1)
                    throw halt(UnknownReason.ROUTING_AMBIGUOUS, "Partial saddle transfer has no unique finite receiving pool");
                var receiver = needy.getFirst(); var pool = receiver.state.pools.getFirst();
                receiver.state = fill(pool.basin, pool.volume + overflow, basin.birth);
                if (receiver.state.overflow > tolerance) throw halt(UnknownReason.NONFINITE_OR_UNBALANCED, "Partial transfer exceeds real capacity");
            }
            var pools = new ArrayList<Pool>(); for (Basin child : basin.children) pools.addAll(child.state.pools);
            return new State(pools, 0);
        }
        private State fill(Basin basin, double stock, double target) {
            work.consume(1); finite(stock); double firstExterior = Double.POSITIVE_INFINITY;
            for (double exterior : basin.exteriorHeads) { work.consume(1); firstExterior = Math.min(firstExterior, exterior); }
            double ceiling = Math.min(target, firstExterior), capacity = volume(basin, ceiling);
            if (stock > capacity + tolerance) {
                if (firstExterior <= target || basin.parent == null || target < basin.parent.birth)
                    throw halt(UnknownReason.EXTERIOR_UNRESOLVED, "Finite water reaches an unclosed exterior; B or R is not a hydraulic wall");
                return new State(List.of(new Pool(basin, ceiling, capacity, ceiling)), stock - capacity);
            }
            double head = stock <= 0 ? basin.birth : Math.abs(stock - capacity) <= tolerance ? ceiling : invert(basin, stock, basin.birth, ceiling);
            double actual = volume(basin, head);
            if (Math.abs(actual - stock) > tolerance) throw halt(UnknownReason.HEAD_UNRESOLVED, "Continuous lake-volume residual exceeds fixed tolerance");
            return new State(List.of(new Pool(basin, head, actual, ceiling)), 0);
        }
        private double invert(Basin basin, double stock, double low, double high) {
            for (int i = 0; i < limits.maximumHeadIterations(); i++) {
                work.consume(1); double middle = low + (high - low) * .5; double value = volume(basin, middle);
                if (Math.abs(value - stock) <= tolerance) return middle;
                if (value < stock) low = middle; else high = middle;
                if (low == high) break;
            }
            throw halt(UnknownReason.HEAD_UNRESOLVED, "Fixed final head inversion allowance exhausted");
        }
        private double volume(Basin basin, double head) {
            double sum = 0;
            for (int i : basin.triangles) {
                work.consume(1); var t = triangles.get(i);
                sum += SparseFinalHydrology.triangleWaterVolume(sparsePoint(t.a), sparsePoint(t.b), sparsePoint(t.c), head);
            }
            finite(sum); return sum;
        }
        private double escapeHead(Basin basin) {
            double escape = Double.POSITIVE_INFINITY;
            for (Basin at = basin; at != null; at = at.parent) {
                work.consume(1); escape = Math.min(escape, Math.max(at.birth, at.escapeWithin));
            }
            return escape;
        }
        private Point point(int i) { var v = vertices.get(i); return new Point(v.xMetres(), v.zMetres(), v.surfaceYMetres()); }
        private SparseFinalHydrology.Point sparsePoint(int i) {
            var p = point(i); return new SparseFinalHydrology.Point(p.xMetres(), p.zMetres(), p.bedYMetres());
        }
        private List<Point> wetPolygon(Triangle t, double head) {
            return clipPlane(List.of(point(t.a), point(t.b), point(t.c)), 2, head, false);
        }
    }

    private static List<Point> clipRectangle(List<Point> polygon, StagedMetrePatch.Bounds b) {
        var out = clipPlane(polygon, 0, b.minX(), true);
        out = clipPlane(out, 0, (long) b.minX() + b.width(), false);
        out = clipPlane(out, 1, b.minZ(), true);
        return clipPlane(out, 1, (long) b.minZ() + b.depth(), false);
    }
    private static double coordinate(Point p, int axis) { return axis == 0 ? p.xMetres() : axis == 1 ? p.zMetres() : p.bedYMetres(); }
    private static List<Point> clipPlane(List<Point> input, int axis, double boundary, boolean keepGreater) {
        if (input.isEmpty()) return input;
        var out = new ArrayList<Point>(); Point before = input.getLast(); double old = coordinate(before, axis);
        boolean oldInside = keepGreater ? old >= boundary : old <= boundary;
        for (Point now : input) {
            double current = coordinate(now, axis); boolean inside = keepGreater ? current >= boundary : current <= boundary;
            if (oldInside != inside) {
                double t = (boundary - old) / (current - old);
                out.add(new Point(axis == 0 ? boundary : before.xMetres() + t * (now.xMetres() - before.xMetres()),
                        axis == 1 ? boundary : before.zMetres() + t * (now.zMetres() - before.zMetres()),
                        axis == 2 ? boundary : before.bedYMetres() + t * (now.bedYMetres() - before.bedYMetres())));
            }
            if (inside) out.add(now);
            before = now; old = current; oldInside = inside;
        }
        return List.copyOf(out);
    }
    private static double polygonVolume(List<Point> polygon, double head) {
        if (polygon.size() < 3) return 0;
        double volume = 0; Point a = polygon.getFirst();
        for (int i = 1; i + 1 < polygon.size(); i++) {
            Point b = polygon.get(i), c = polygon.get(i + 1);
            volume += Math.abs(cross(a, b, c)) / 6 * ((head - a.bedYMetres()) + (head - b.bedYMetres()) + (head - c.bedYMetres()));
        }
        finite(volume); return volume;
    }
    private static double cross(Point a, Point b, Point c) {
        return (b.xMetres() - a.xMetres()) * (c.zMetres() - a.zMetres()) - (b.zMetres() - a.zMetres()) * (c.xMetres() - a.xMetres());
    }
    private static int find(int[] union, int i) {
        int root = i; while (union[root] != root) root = union[root];
        while (i != root) { int next = union[i]; union[i] = root; i = next; } return root;
    }
    private static void join(int[] union, int a, int b) { int x = find(union, a), y = find(union, b); if (x != y) union[Math.max(x, y)] = Math.min(x, y); }
    private static int logWork(int n) { return 1 + (n <= 1 ? 0 : 32 - Integer.numberOfLeadingZeros(n - 1)); }
    private static double volumeTolerance(Limits limits, double input) { return limits.relativeVolumeTolerance() * Math.max(1, input); }
    private static boolean near(double a, double b, double relative) { return Math.abs(a - b) <= 1e-8 + relative * Math.max(1, Math.max(Math.abs(a), Math.abs(b))); }
    private static <K extends Comparable<? super K>> Map<K, Double> immutable(Map<K, Double> source) {
        return Collections.unmodifiableMap(new TreeMap<>(source));
    }
    private static void finite(double... values) { for (double value : values) if (!Double.isFinite(value)) throw new IllegalArgumentException("Nonfinite final standing-water quantity"); }
}
